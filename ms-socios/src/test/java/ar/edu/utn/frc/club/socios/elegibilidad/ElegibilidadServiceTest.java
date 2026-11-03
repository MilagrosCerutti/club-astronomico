package ar.edu.utn.frc.club.socios.elegibilidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import ar.edu.utn.frc.club.commons.error.RecursoNoEncontradoException;
import ar.edu.utn.frc.club.socios.elegibilidad.dto.ElegibilidadDTO;
import ar.edu.utn.frc.club.socios.habilitacion.Habilitacion;
import ar.edu.utn.frc.club.socios.habilitacion.HabilitacionRepository;
import ar.edu.utn.frc.club.socios.habilitacion.TipoHabilitacion;
import ar.edu.utn.frc.club.socios.socio.CategoriaSocio;
import ar.edu.utn.frc.club.socios.socio.CupoProperties;
import ar.edu.utn.frc.club.socios.socio.EstadoSocio;
import ar.edu.utn.frc.club.socios.socio.Socio;
import ar.edu.utn.frc.club.socios.socio.SocioRepository;
import ar.edu.utn.frc.club.socios.suspension.Suspension;
import ar.edu.utn.frc.club.socios.suspension.SuspensionRepository;
import ar.edu.utn.frc.club.socios.suspension.VigenciaSuspensiones;

/**
 * Valores de la elegibilidad con un Clock fijo. Cada test de ejemplo nombra el del contrato de socios
 * (docs/contratos/socios.md) que reproduce. Socios y sub de la sección 2.8 del plan.
 */
@ExtendWith(MockitoExtension.class)
class ElegibilidadServiceTest {

    /** El reloj del ejemplo elegibilidad-suspendido. */
    private static final Instant AHORA = Instant.parse("2026-11-01T12:00:00Z");
    private static final Duration UN_DIA = Duration.ofDays(1);

    private static final String INICIAL = "11111111-1111-1111-1111-111111111111";
    private static final String PLENO = "22222222-2222-2222-2222-222222222222";
    private static final String INVESTIGADOR = "33333333-3333-3333-3333-333333333333";
    private static final String MOROSO = "44444444-4444-4444-4444-444444444444";
    private static final String SUSPENDIDO = "55555555-5555-5555-5555-555555555555";
    private static final String INACTIVO = "aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa";
    /** El instructor no es socio. */
    private static final String NO_SOCIO = "66666666-6666-6666-6666-666666666666";

    @Mock
    private SocioRepository socios;

    @Mock
    private HabilitacionRepository habilitaciones;

    @Mock
    private SuspensionRepository suspensiones;

    private ElegibilidadService servicio;

    @BeforeEach
    void crearServicio() {
        servicio = new ElegibilidadService(socios, habilitaciones, new VigenciaSuspensiones(suspensiones),
                new CupoProperties(1, 2, 4), Clock.fixed(AHORA, ZoneOffset.UTC));
    }

    private Socio existe(String sub, CategoriaSocio categoria, EstadoSocio estado, boolean cuotaAlDia) {
        Socio socio = new Socio(sub, "Socio de prueba", categoria, estado, cuotaAlDia);
        when(socios.findById(sub)).thenReturn(Optional.of(socio));
        return socio;
    }

    private Socio existePlenoAlDia(String sub) {
        return existe(sub, CategoriaSocio.PLENO, EstadoSocio.ACTIVO, true);
    }

    private void conHabilitaciones(Socio socio, TipoHabilitacion... tipos) {
        List<Habilitacion> lista = List.of(tipos).stream()
                .map(tipo -> new Habilitacion(socio, tipo, AHORA.minus(UN_DIA.multipliedBy(100))))
                .toList();
        when(habilitaciones.findBySocioId(socio.getId())).thenReturn(lista);
    }

    private void conSuspensiones(Socio socio, Suspension... lista) {
        when(suspensiones.findBySocioId(socio.getId())).thenReturn(List.of(lista));
    }

    // Ejemplos del contrato

    @Test
    void elegibilidadPleno() {
        existePlenoAlDia(PLENO);

        assertThat(servicio.consultar(PLENO, null))
                .isEqualTo(new ElegibilidadDTO(PLENO, true, true, null, true, CategoriaSocio.PLENO, 2));
    }

    @Test
    void elegibilidadPlenoAvanzada() {
        Socio pleno = existePlenoAlDia(PLENO);
        conHabilitaciones(pleno, TipoHabilitacion.BASICA);

        assertThat(servicio.consultar(PLENO, TipoHabilitacion.AVANZADA))
                .isEqualTo(new ElegibilidadDTO(PLENO, true, true, null, false, CategoriaSocio.PLENO, 2));
    }

    @Test
    void elegibilidadInvestigadorAvanzada() {
        Socio investigador = existe(INVESTIGADOR, CategoriaSocio.INVESTIGADOR, EstadoSocio.ACTIVO, true);
        conHabilitaciones(investigador, TipoHabilitacion.AVANZADA);

        assertThat(servicio.consultar(INVESTIGADOR, TipoHabilitacion.AVANZADA))
                .isEqualTo(new ElegibilidadDTO(INVESTIGADOR, true, true, null, true, CategoriaSocio.INVESTIGADOR, 4));
    }

    @Test
    void elegibilidadInicialBasica() {
        Socio inicial = existe(INICIAL, CategoriaSocio.INICIAL, EstadoSocio.ACTIVO, true);
        conHabilitaciones(inicial, TipoHabilitacion.BASICA);

        assertThat(servicio.consultar(INICIAL, TipoHabilitacion.BASICA))
                .isEqualTo(new ElegibilidadDTO(INICIAL, true, true, null, true, CategoriaSocio.INICIAL, 1));
    }

    @Test
    void elegibilidadMoroso() {
        existe(MOROSO, CategoriaSocio.PLENO, EstadoSocio.ACTIVO, false);

        assertThat(servicio.consultar(MOROSO, null))
                .isEqualTo(new ElegibilidadDTO(MOROSO, true, false, null, true, CategoriaSocio.PLENO, 2));
    }

    /** La suspensión empieza justo en el reloj: el desde cuenta (0012, punto 5). */
    @Test
    void elegibilidadSuspendido() {
        Socio suspendido = existePlenoAlDia(SUSPENDIDO);
        conSuspensiones(suspendido, new Suspension(suspendido, AHORA, Instant.parse("2026-12-01T12:00:00Z")));

        assertThat(servicio.consultar(SUSPENDIDO, null)).isEqualTo(new ElegibilidadDTO(SUSPENDIDO, true, true,
                Instant.parse("2026-12-01T12:00:00Z"), true, CategoriaSocio.PLENO, 2));
    }

    /** 200 con activo false, no 404: el socio existe. */
    @Test
    void elegibilidadInactivo() {
        existe(INACTIVO, CategoriaSocio.PLENO, EstadoSocio.INACTIVO, true);

        assertThat(servicio.consultar(INACTIVO, null))
                .isEqualTo(new ElegibilidadDTO(INACTIVO, false, true, null, true, CategoriaSocio.PLENO, 2));
    }

    // Bordes de la suspensión vigente (0012, punto 5)

    @Test
    void conElRelojEnElHastaYaNoEstaSuspendido() {
        Socio socio = existePlenoAlDia(SUSPENDIDO);
        conSuspensiones(socio, new Suspension(socio, AHORA.minus(UN_DIA.multipliedBy(30)), AHORA));

        assertThat(servicio.consultar(SUSPENDIDO, null).suspendidoHasta()).isNull();
    }

    @Test
    void unNanosegundoAntesDelHastaSigueSuspendido() {
        Socio socio = existePlenoAlDia(SUSPENDIDO);
        Instant hasta = AHORA.plusNanos(1);
        conSuspensiones(socio, new Suspension(socio, AHORA.minus(UN_DIA.multipliedBy(30)), hasta));

        assertThat(servicio.consultar(SUSPENDIDO, null).suspendidoHasta()).isEqualTo(hasta);
    }

    @Test
    void unaSuspensionQueTodaviaNoEmpezoNoCuenta() {
        Socio socio = existePlenoAlDia(SUSPENDIDO);
        conSuspensiones(socio, new Suspension(socio, AHORA.plus(UN_DIA), AHORA.plus(UN_DIA.multipliedBy(31))));

        assertThat(servicio.consultar(SUSPENDIDO, null).suspendidoHasta()).isNull();
    }

    /** Por ejemplo, una manual de COMISION y una automática por R4. La más lejana va primera en la lista. */
    @Test
    void conVariasVigentesValeLaDeFinMasLejano() {
        Socio socio = existePlenoAlDia(SUSPENDIDO);
        Instant lejana = AHORA.plus(UN_DIA.multipliedBy(30));
        conSuspensiones(socio,
                new Suspension(socio, AHORA.minus(UN_DIA), lejana),
                new Suspension(socio, AHORA.minus(UN_DIA.multipliedBy(5)), AHORA.plus(UN_DIA.multipliedBy(10))));

        assertThat(servicio.consultar(SUSPENDIDO, null).suspendidoHasta()).isEqualTo(lejana);
    }

    /** La futura termina más tarde que la vigente, pero no cuenta porque todavía no empezó. */
    @Test
    void soloCuentanLasVigentesNiLaVencidaNiLaFutura() {
        Socio socio = existePlenoAlDia(SUSPENDIDO);
        Instant finDeLaVigente = AHORA.plus(UN_DIA.multipliedBy(5));
        conSuspensiones(socio,
                new Suspension(socio, AHORA.minus(UN_DIA.multipliedBy(40)), AHORA.minus(UN_DIA.multipliedBy(10))),
                new Suspension(socio, AHORA.minus(UN_DIA), finDeLaVigente),
                new Suspension(socio, AHORA.plus(UN_DIA.multipliedBy(10)), AHORA.plus(UN_DIA.multipliedBy(60))));

        assertThat(servicio.consultar(SUSPENDIDO, null).suspendidoHasta()).isEqualTo(finDeLaVigente);
    }

    // R3

    /** A.3: sin el parámetro, true. Ni siquiera se consultan las habilitaciones. */
    @Test
    void sinHabilitacionPedidaEstaHabilitadoAunqueNoTengaNinguna() {
        existePlenoAlDia(PLENO);

        assertThat(servicio.consultar(PLENO, null).habilitado()).isTrue();
        verify(habilitaciones, never()).findBySocioId(PLENO);
    }

    @Test
    void conBasicaYAvanzadaEstaHabilitadoParaLasDos() {
        Socio socio = existePlenoAlDia(PLENO);
        conHabilitaciones(socio, TipoHabilitacion.BASICA, TipoHabilitacion.AVANZADA);

        assertThat(servicio.consultar(PLENO, TipoHabilitacion.BASICA).habilitado()).isTrue();
        assertThat(servicio.consultar(PLENO, TipoHabilitacion.AVANZADA).habilitado()).isTrue();
    }

    /** A.2: AVANZADA incluye a BASICA, así que un socio con solo AVANZADA puede usar un equipo BASICA. */
    @Test
    void conSoloAvanzadaEstaHabilitadoParaBasica() {
        Socio socio = existe(INVESTIGADOR, CategoriaSocio.INVESTIGADOR, EstadoSocio.ACTIVO, true);
        conHabilitaciones(socio, TipoHabilitacion.AVANZADA);

        assertThat(servicio.consultar(INVESTIGADOR, TipoHabilitacion.BASICA).habilitado()).isTrue();
    }

    @Test
    void sinHabilitacionesYConBasicaPedidaNoEstaHabilitado() {
        Socio socio = existePlenoAlDia(PLENO);
        conHabilitaciones(socio);

        assertThat(servicio.consultar(PLENO, TipoHabilitacion.BASICA).habilitado()).isFalse();
    }

    // 404

    /** Ejemplo error-elegibilidad-no-socio: el instructor no es socio. No se consulta nada más. */
    @Test
    void unSubQueNoEsSocioDa404SocioNoEncontrado() {
        when(socios.findById(NO_SOCIO)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> servicio.consultar(NO_SOCIO, TipoHabilitacion.BASICA))
                .isInstanceOfSatisfying(RecursoNoEncontradoException.class, e -> {
                    assertThat(e.getEstado()).isEqualTo(HttpStatus.NOT_FOUND);
                    assertThat(e.getCodigo()).isEqualTo("SOCIO_NO_ENCONTRADO");
                    assertThat(e.getMessage()).isEqualTo("No existe el socio " + NO_SOCIO);
                });
        verifyNoInteractions(habilitaciones, suspensiones);
    }
}
