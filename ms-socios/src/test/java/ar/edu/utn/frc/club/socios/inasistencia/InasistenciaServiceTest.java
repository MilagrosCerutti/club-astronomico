package ar.edu.utn.frc.club.socios.inasistencia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.PlatformTransactionManager;

import ar.edu.utn.frc.club.commons.error.RecursoNoEncontradoException;
import ar.edu.utn.frc.club.socios.inasistencia.InasistenciaService.Resultado;
import ar.edu.utn.frc.club.socios.inasistencia.dto.InasistenciaDTO;
import ar.edu.utn.frc.club.socios.inasistencia.dto.InasistenciaPedido;
import ar.edu.utn.frc.club.socios.inasistencia.dto.InasistenciaRespuestaDTO;
import ar.edu.utn.frc.club.socios.socio.CategoriaSocio;
import ar.edu.utn.frc.club.socios.socio.EstadoSocio;
import ar.edu.utn.frc.club.socios.socio.Socio;
import ar.edu.utn.frc.club.socios.socio.SocioNoEncontradoException;
import ar.edu.utn.frc.club.socios.socio.SocioRepository;
import ar.edu.utn.frc.club.socios.suspension.Suspension;
import ar.edu.utn.frc.club.socios.suspension.SuspensionProperties;
import ar.edu.utn.frc.club.socios.suspension.SuspensionRepository;
import ar.edu.utn.frc.club.socios.suspension.VigenciaSuspensiones;

/**
 * R4 con un Clock fijo (decisiones 0012 y 0016). Cada test de ejemplo nombra el del contrato de socios que reproduce y
 * comprueba, además de la respuesta, lo que quedó guardado: la suspensión creada y qué inasistencias consumió.
 * Los repositorios son mocks que guardan en listas, como si fueran la base. El TransactionTemplate usa un
 * PlatformTransactionManager simulado: acá no se prueban las transacciones, sino las reglas.
 */
@ExtendWith({ MockitoExtension.class, OutputCaptureExtension.class })
class InasistenciaServiceTest {

    private static final String INICIAL = "11111111-1111-1111-1111-111111111111";
    private static final String PLENO = "22222222-2222-2222-2222-222222222222";
    private static final String INVESTIGADOR = "33333333-3333-3333-3333-333333333333";
    private static final String INACTIVO = "aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa";
    /** El instructor: no es socio. */
    private static final String NO_SOCIO = "66666666-6666-6666-6666-666666666666";

    /** La fecha y el reloj de inasistencia-pedido e inasistencia-primera. */
    private static final Instant FECHA = Instant.parse("2026-11-15T02:00:00Z");
    private static final Instant CIERRE = Instant.parse("2026-11-15T05:00:00Z");
    private static final Instant FIN_DE_LA_SUSPENSION = Instant.parse("2026-12-15T02:00:00Z");

    private static final MotivoInasistencia NO_ASISTIO = MotivoInasistencia.NO_ASISTIO;
    private static final MotivoInasistencia CANCELACION_TARDIA = MotivoInasistencia.CANCELACION_TARDIA;

    @Mock
    private SocioRepository socios;

    @Mock
    private InasistenciaRepository inasistencias;

    @Mock
    private SuspensionRepository suspensiones;

    @Mock
    private PlatformTransactionManager administrador;

    // "La base": lo que guardaron los repositorios simulados
    private final Map<String, Socio> sociosGuardados = new HashMap<>();
    private final List<Inasistencia> inasistenciasGuardadas = new ArrayList<>();
    private final List<Suspension> suspensionesGuardadas = new ArrayList<>();

    /** lenient: algunos tests (el 404) no llegan a usar todos los repositorios. */
    @BeforeEach
    void simularLaBase() {
        lenient().when(socios.buscarParaActualizar(anyString()))
                .thenAnswer(pedido -> Optional.ofNullable(sociosGuardados.get(pedido.<String>getArgument(0))));
        lenient().when(inasistencias.findByReservaId(anyLong())).thenAnswer(pedido -> inasistenciasGuardadas.stream()
                .filter(inasistencia -> inasistencia.getReservaId().equals(pedido.getArgument(0)))
                .findFirst());
        lenient().when(inasistencias.findBySocioId(anyString())).thenAnswer(pedido -> inasistenciasGuardadas.stream()
                .filter(inasistencia -> inasistencia.getSocio().getId().equals(pedido.getArgument(0)))
                .toList());
        lenient().when(inasistencias.saveAndFlush(any(Inasistencia.class))).thenAnswer(pedido -> {
            inasistenciasGuardadas.add(pedido.getArgument(0));
            return pedido.getArgument(0);
        });
        lenient().when(suspensiones.save(any(Suspension.class))).thenAnswer(pedido -> {
            suspensionesGuardadas.add(pedido.getArgument(0));
            return pedido.getArgument(0);
        });
        lenient().when(suspensiones.findBySocioId(anyString())).thenAnswer(pedido -> suspensionesGuardadas.stream()
                .filter(suspension -> suspension.getSocio().getId().equals(pedido.getArgument(0)))
                .toList());
    }

    // Ayudas

    private InasistenciaService servicioCon(Instant reloj) {
        return new InasistenciaService(socios, inasistencias, suspensiones, new VigenciaSuspensiones(suspensiones),
                new InasistenciasProperties(Duration.ofDays(90), 3), new SuspensionProperties(Duration.ofDays(30)),
                Clock.fixed(reloj, ZoneOffset.UTC), administrador);
    }

    private Socio existe(String sub, CategoriaSocio categoria, EstadoSocio estado) {
        Socio socio = new Socio(sub, "Socio de prueba", categoria, estado, true);
        sociosGuardados.put(sub, socio);
        return socio;
    }

    private Socio existePleno() {
        return existe(PLENO, CategoriaSocio.PLENO, EstadoSocio.ACTIVO);
    }

    /** Una inasistencia ya registrada y sin consumir, como las "previas" de los ejemplos. */
    private void previa(Socio socio, long reservaId, String fecha, MotivoInasistencia motivo, int cuenta) {
        inasistenciasGuardadas.add(new Inasistencia(socio, reservaId, Instant.parse(fecha), motivo, cuenta));
    }

    private Resultado registrar(Instant reloj, String sub, long reservaId, Instant fecha, MotivoInasistencia motivo) {
        return servicioCon(reloj).registrar(sub, new InasistenciaPedido(reservaId, fecha, motivo));
    }

    /** inasistencia-pedido: reserva 42, FECHA, NO_ASISTIO. */
    private Resultado registrarPedido(Instant reloj, String sub) {
        return registrar(reloj, sub, 42L, FECHA, NO_ASISTIO);
    }

    private Inasistencia guardada(long reservaId) {
        return inasistenciasGuardadas.stream().filter(i -> i.getReservaId() == reservaId).findFirst().orElseThrow();
    }

    private static void esNueva(Resultado resultado, int cuenta, Instant suspendidoHasta) {
        assertThat(resultado.nueva()).isTrue();
        assertThat(resultado.respuesta()).isEqualTo(InasistenciaRespuestaDTO.de(cuenta, suspendidoHasta));
    }

    private static void esRepeticion(Resultado resultado, int cuenta, Instant suspendidoHasta) {
        assertThat(resultado.nueva()).isFalse();
        assertThat(resultado.respuesta()).isEqualTo(InasistenciaRespuestaDTO.de(cuenta, suspendidoHasta));
    }

    /** La única suspensión guardada, con su desde y su hasta. */
    private Suspension unicaSuspension(Instant desde, Instant hasta) {
        assertThat(suspensionesGuardadas).hasSize(1);
        Suspension suspension = suspensionesGuardadas.get(0);
        assertThat(suspension.getDesde()).isEqualTo(desde);
        assertThat(suspension.getHasta()).isEqualTo(hasta);
        return suspension;
    }

    private void consumidasPor(Suspension suspension, long... reservas) {
        for (long reserva : reservas) {
            assertThat(guardada(reserva).getSuspension()).as("reserva %d", reserva).isSameAs(suspension);
        }
    }

    private void sinConsumir(long... reservas) {
        for (long reserva : reservas) {
            assertThat(guardada(reserva).estaConsumida()).as("reserva %d", reserva).isFalse();
        }
    }

    // Ejemplos del contrato

    @Test
    void inasistenciaPrimera() {
        Socio pleno = existePleno();

        esNueva(registrarPedido(CIERRE, PLENO), 1, null);

        assertThat(suspensionesGuardadas).isEmpty();
        Inasistencia nueva = guardada(42);
        assertThat(nueva.getSocio()).isSameAs(pleno);
        assertThat(nueva.getFecha()).isEqualTo(FECHA);
        assertThat(nueva.getMotivo()).isEqualTo(NO_ASISTIO);
        assertThat(nueva.getInasistenciasEnVentana()).isEqualTo(1);
        sinConsumir(42);
    }

    @Test
    void inasistenciaRepetida() {
        existePleno();
        registrarPedido(CIERRE, PLENO);

        esRepeticion(registrarPedido(CIERRE, PLENO), 1, null);

        assertThat(inasistenciasGuardadas).hasSize(1);
        assertThat(suspensionesGuardadas).isEmpty();
        sinConsumir(42);
    }

    /** Responde con los datos de socio.pleno, el de la inasistencia guardada, y lo deja en el log. */
    @Test
    void inasistenciaMismaReservaOtroSocio(CapturedOutput salida) {
        Socio pleno = existePleno();
        existe(INICIAL, CategoriaSocio.INICIAL, EstadoSocio.ACTIVO);
        registrarPedido(CIERRE, PLENO);

        esRepeticion(registrarPedido(CIERRE, INICIAL), 1, null);

        assertThat(inasistenciasGuardadas).hasSize(1);
        assertThat(guardada(42).getSocio()).isSameAs(pleno);
        assertThat(suspensionesGuardadas).isEmpty();
        assertThat(salida.getOut()).contains("WARN", "La reserva 42", PLENO, INICIAL);
    }

    @Test
    void inasistenciaTercera() {
        Socio pleno = existePleno();
        previa(pleno, 40, "2026-10-01T02:00:00Z", NO_ASISTIO, 1);
        previa(pleno, 41, "2026-10-20T02:00:00Z", NO_ASISTIO, 2);

        esNueva(registrarPedido(CIERRE, PLENO), 3, FIN_DE_LA_SUSPENSION);

        Suspension suspension = unicaSuspension(FECHA, FIN_DE_LA_SUSPENSION);
        assertThat(suspension.getSocio()).isSameAs(pleno);
        consumidasPor(suspension, 40, 41, 42);
        assertThat(guardada(42).getInasistenciasEnVentana()).isEqualTo(3);
    }

    @Test
    void inasistenciaTerceraRepetida() {
        Socio pleno = existePleno();
        previa(pleno, 40, "2026-10-01T02:00:00Z", NO_ASISTIO, 1);
        previa(pleno, 41, "2026-10-20T02:00:00Z", NO_ASISTIO, 2);
        registrarPedido(CIERRE, PLENO);

        esRepeticion(registrarPedido(Instant.parse("2026-11-15T05:05:00Z"), PLENO), 3, FIN_DE_LA_SUSPENSION);

        assertThat(inasistenciasGuardadas).hasSize(3);
        consumidasPor(unicaSuspension(FECHA, FIN_DE_LA_SUSPENSION), 40, 41, 42);
    }

    /** El turno es dentro de 2 h: la suspensión empieza en el reloj, no en la fecha (0012, punto 3). */
    @Test
    void inasistenciaTerceraCancelacionTardia() {
        Socio pleno = existePleno();
        previa(pleno, 40, "2026-10-01T02:00:00Z", NO_ASISTIO, 1);
        previa(pleno, 41, "2026-10-20T02:00:00Z", NO_ASISTIO, 2);
        Instant reloj = Instant.parse("2026-11-15T00:00:00Z");

        esNueva(registrar(reloj, PLENO, 42L, FECHA, CANCELACION_TARDIA), 3, FIN_DE_LA_SUSPENSION);

        consumidasPor(unicaSuspension(reloj, FIN_DE_LA_SUSPENSION), 40, 41, 42);
    }

    /** La reserva 44 tiene fecha posterior a la nueva y cuenta igual (0016, punto 1). */
    @Test
    void inasistenciaTerceraDesordenada() {
        Socio pleno = existePleno();
        previa(pleno, 40, "2026-10-20T02:00:00Z", NO_ASISTIO, 1);
        previa(pleno, 44, "2026-11-15T06:00:00Z", CANCELACION_TARDIA, 2);

        esNueva(registrarPedido(CIERRE, PLENO), 3, FIN_DE_LA_SUSPENSION);

        consumidasPor(unicaSuspension(FECHA, FIN_DE_LA_SUSPENSION), 40, 44, 42);
    }

    /** Las tres anteriores ya generaron la suspensión: solo cuenta la nueva, y no se crea otra (0012, punto 4). */
    @Test
    void inasistenciaCuarta() {
        Socio pleno = existePleno();
        previa(pleno, 40, "2026-10-01T02:00:00Z", NO_ASISTIO, 1);
        previa(pleno, 41, "2026-10-20T02:00:00Z", NO_ASISTIO, 2);
        registrarPedido(CIERRE, PLENO);

        esNueva(registrar(Instant.parse("2026-11-22T05:00:00Z"), PLENO, 43L, Instant.parse("2026-11-22T02:00:00Z"),
                NO_ASISTIO), 1, FIN_DE_LA_SUSPENSION);

        Suspension vieja = unicaSuspension(FECHA, FIN_DE_LA_SUSPENSION);
        consumidasPor(vieja, 40, 41, 42);
        sinConsumir(43);
        assertThat(guardada(43).getInasistenciasEnVentana()).isEqualTo(1);
    }

    /** La de exactamente 90 días antes cuenta. */
    @Test
    void inasistenciaVentanaDia90() {
        Socio pleno = existePleno();
        previa(pleno, 40, "2026-08-17T02:00:00Z", NO_ASISTIO, 1);
        previa(pleno, 41, "2026-10-20T02:00:00Z", NO_ASISTIO, 2);

        esNueva(registrarPedido(CIERRE, PLENO), 3, FIN_DE_LA_SUSPENSION);

        consumidasPor(unicaSuspension(FECHA, FIN_DE_LA_SUSPENSION), 40, 41, 42);
    }

    /** La de 91 días antes no cuenta: 2, sin suspensión. */
    @Test
    void inasistenciaVentanaDia91() {
        Socio pleno = existePleno();
        previa(pleno, 40, "2026-08-16T02:00:00Z", NO_ASISTIO, 1);
        previa(pleno, 41, "2026-10-20T02:00:00Z", NO_ASISTIO, 2);

        esNueva(registrarPedido(CIERRE, PLENO), 2, null);

        assertThat(suspensionesGuardadas).isEmpty();
        sinConsumir(40, 41, 42);
        assertThat(guardada(42).getInasistenciasEnVentana()).isEqualTo(2);
    }

    /** Decisión 0016, punto 2: cuenta 4, se suspende y se consumen las cuatro con la misma suspensión. */
    @Test
    void inasistenciaMasDelLimite() {
        Socio investigador = existe(INVESTIGADOR, CategoriaSocio.INVESTIGADOR, EstadoSocio.ACTIVO);
        previa(investigador, 50, "2026-08-17T02:00:00Z", NO_ASISTIO, 1);
        previa(investigador, 51, "2026-11-15T03:00:00Z", CANCELACION_TARDIA, 1);
        previa(investigador, 52, "2026-11-15T04:00:00Z", CANCELACION_TARDIA, 2);

        esNueva(registrar(CIERRE, INVESTIGADOR, 53L, FECHA, NO_ASISTIO), 4, FIN_DE_LA_SUSPENSION);

        consumidasPor(unicaSuspension(FECHA, FIN_DE_LA_SUSPENSION), 50, 51, 52, 53);
        assertThat(guardada(53).getInasistenciasEnVentana()).isEqualTo(4);
    }

    /** Decisión 0016, punto 1: la del día 0 no llega a las de los días 100 y 101, que siguen sin consumir. */
    @Test
    void inasistenciaRegistroTardio() {
        Socio pleno = existePleno();
        previa(pleno, 60, "2026-11-09T02:00:00Z", NO_ASISTIO, 1);
        previa(pleno, 61, "2026-11-10T02:00:00Z", NO_ASISTIO, 2);

        esNueva(registrar(Instant.parse("2026-11-12T12:00:00Z"), PLENO, 62L, Instant.parse("2026-08-01T02:00:00Z"),
                NO_ASISTIO), 1, null);

        assertThat(suspensionesGuardadas).isEmpty();
        sinConsumir(60, 61, 62);
    }

    // Otros casos

    /** Decisión 0012, punto 6. */
    @ParameterizedTest
    @EnumSource(MotivoInasistencia.class)
    void losDosMotivosCuentanIgual(MotivoInasistencia motivo) {
        Socio pleno = existePleno();
        previa(pleno, 40, "2026-10-01T02:00:00Z", motivo, 1);
        previa(pleno, 41, "2026-10-20T02:00:00Z", motivo, 2);

        esNueva(registrar(CIERRE, PLENO, 42L, FECHA, motivo), 3, FIN_DE_LA_SUSPENSION);

        consumidasPor(unicaSuspension(FECHA, FIN_DE_LA_SUSPENSION), 40, 41, 42);
    }

    /** Contrato: un socio INACTIVO recibe inasistencias igual que uno activo. */
    @Test
    void unSocioInactivoRecibeLaInasistencia() {
        existe(INACTIVO, CategoriaSocio.PLENO, EstadoSocio.INACTIVO);

        esNueva(registrarPedido(CIERRE, INACTIVO), 1, null);

        assertThat(guardada(42).getSocio().getId()).isEqualTo(INACTIVO);
    }

    /**
     * Decisión 0012, puntos 4 y 5: con una suspensión manual más larga ya vigente, se crea igual la de R4, y la
     * respuesta muestra la de fin más lejano.
     */
    @Test
    void conUnaSuspensionManualMasLargaSeCreaLaDeR4YValeLaMasLejana() {
        Socio pleno = existePleno();
        Suspension manual = new Suspension(pleno, Instant.parse("2026-11-01T00:00:00Z"),
                Instant.parse("2027-01-10T00:00:00Z"));
        suspensionesGuardadas.add(manual);
        previa(pleno, 40, "2026-10-01T02:00:00Z", NO_ASISTIO, 1);
        previa(pleno, 41, "2026-10-20T02:00:00Z", NO_ASISTIO, 2);

        esNueva(registrarPedido(CIERRE, PLENO), 3, manual.getHasta());

        assertThat(suspensionesGuardadas).hasSize(2);
        Suspension deR4 = suspensionesGuardadas.get(1);
        assertThat(deR4.getDesde()).isEqualTo(FECHA);
        assertThat(deR4.getHasta()).isEqualTo(FIN_DE_LA_SUSPENSION);
        consumidasPor(deR4, 40, 41, 42);
    }

    // 404

    /** Ejemplo error-inasistencia-no-socio. No se toca nada más. */
    @Test
    void unSubQueNoEsSocioDa404SocioNoEncontrado() {
        assertThatThrownBy(() -> registrarPedido(CIERRE, NO_SOCIO))
                .isInstanceOfSatisfying(RecursoNoEncontradoException.class, e -> {
                    assertThat(e.getCodigo()).isEqualTo("SOCIO_NO_ENCONTRADO");
                    assertThat(e.getMessage()).isEqualTo("No existe el socio " + NO_SOCIO);
                });
        verifyNoInteractions(inasistencias, suspensiones);
    }

    /** Contrato: el socio se busca antes que la reservaId. Una reserva ya registrada con un sub que no es socio da 404. */
    @Test
    void el404VaAntesQueLaReservaId() {
        existePleno();
        registrarPedido(CIERRE, PLENO);
        clearInvocations(inasistencias);

        assertThatThrownBy(() -> registrarPedido(CIERRE, NO_SOCIO)).isInstanceOf(RecursoNoEncontradoException.class);

        verify(inasistencias, never()).findByReservaId(anyLong());
    }

    // Red de la restricción única (documento 05, 4.3)

    /**
     * La misma reservaId llegó a la vez con otro sub: la búsqueda no la vio, el guardado choca con la restricción y la
     * segunda búsqueda, en otra transacción, la encuentra. Responde como una repetición.
     */
    @Test
    void siChocaConLaRestriccionYLaEncuentraRespondeComoRepeticion() {
        Socio pleno = existePleno();
        Inasistencia deOtroPedido = new Inasistencia(pleno, 42L, FECHA, NO_ASISTIO, 1);
        doReturn(Optional.empty(), Optional.of(deOtroPedido)).when(inasistencias).findByReservaId(42L);
        doThrow(new DataIntegrityViolationException("uk_inasistencia_reserva"))
                .when(inasistencias).saveAndFlush(any(Inasistencia.class));

        Resultado resultado = registrarPedido(CIERRE, PLENO);

        esRepeticion(resultado, 1, null);
        assertThat(resultado.nueva()).isFalse();
        assertThat(suspensionesGuardadas).isEmpty();
    }

    /** Si la segunda búsqueda no la encuentra, el choque no era por la reservaId: se deja pasar el error. */
    @Test
    void siChocaYNoLaEncuentraDejaPasarElError() {
        existePleno();
        DataIntegrityViolationException choque = new DataIntegrityViolationException("otra restricción");
        doThrow(choque).when(inasistencias).saveAndFlush(any(Inasistencia.class));

        assertThatThrownBy(() -> registrarPedido(CIERRE, PLENO)).isSameAs(choque);
    }

    // GET /api/socios/{id}/inasistencias (decisión 0022, punto 4)

    /**
     * Devuelve lo que trae el repositorio, en su orden (el ORDER BY id lo prueba ConsultasDeSocioIntegracionTest),
     * con el número guardado y la suspensión que generó cada una, o null si todavía cuenta.
     */
    @Test
    void listarDeMapeaCadaInasistenciaConSuSuspensionONull() {
        Socio pleno = existePleno();
        Suspension suspension = new Suspension(pleno, FECHA, FIN_DE_LA_SUSPENSION);
        ReflectionTestUtils.setField(suspension, "id", 9L);
        Inasistencia consumida = new Inasistencia(pleno, 40L, FECHA, NO_ASISTIO, 3);
        ReflectionTestUtils.setField(consumida, "id", 1L);
        consumida.consumirPor(suspension);
        Inasistencia sinConsumir = new Inasistencia(pleno, 41L, CIERRE, CANCELACION_TARDIA, 1);
        ReflectionTestUtils.setField(sinConsumir, "id", 2L);
        given(socios.existsById(PLENO)).willReturn(true);
        given(inasistencias.findBySocioIdOrderByIdAsc(PLENO)).willReturn(List.of(consumida, sinConsumir));

        assertThat(servicioCon(CIERRE).listarDe(PLENO)).containsExactly(
                new InasistenciaDTO(1L, 40L, FECHA, NO_ASISTIO, 3, 9L),
                new InasistenciaDTO(2L, 41L, CIERRE, CANCELACION_TARDIA, 1, null));
    }

    @Test
    void listarDeUnSocioSinInasistenciasDevuelveUnaListaVacia() {
        given(socios.existsById(PLENO)).willReturn(true);
        given(inasistencias.findBySocioIdOrderByIdAsc(PLENO)).willReturn(List.of());

        assertThat(servicioCon(CIERRE).listarDe(PLENO)).isEmpty();
    }

    /** Sin la pregunta por el socio, un sub que no es socio respondería una lista vacía en lugar de 404. */
    @Test
    void listarDeUnoQueNoEsSocioLanza404SinBuscarSusInasistencias() {
        given(socios.existsById(NO_SOCIO)).willReturn(false);

        assertThatThrownBy(() -> servicioCon(CIERRE).listarDe(NO_SOCIO))
                .isInstanceOf(SocioNoEncontradoException.class)
                .hasMessage("No existe el socio " + NO_SOCIO);
        verify(inasistencias, never()).findBySocioIdOrderByIdAsc(any());
    }
}
