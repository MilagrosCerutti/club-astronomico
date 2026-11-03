package ar.edu.utn.frc.club.observaciones.reserva;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import ar.edu.utn.frc.club.commons.error.ReglaNegocioException;
import ar.edu.utn.frc.club.commons.error.ServicioNoDisponibleException;
import ar.edu.utn.frc.club.commons.tiempo.FranjaHoraria;
import ar.edu.utn.frc.club.observaciones.PostgresDePrueba;
import ar.edu.utn.frc.club.observaciones.aviso.AvisoService;
import ar.edu.utn.frc.club.observaciones.cliente.equipamiento.EquipamientoClient;
import ar.edu.utn.frc.club.observaciones.cliente.socios.MotivoInasistencia;
import ar.edu.utn.frc.club.observaciones.cliente.socios.SociosClient;
import ar.edu.utn.frc.club.observaciones.factibilidad.Advertencia;
import ar.edu.utn.frc.club.observaciones.factibilidad.EvaluadorFactibilidad;
import ar.edu.utn.frc.club.observaciones.factibilidad.ResultadoEvaluacion;
import ar.edu.utn.frc.club.observaciones.factibilidad.Veredicto;
import ar.edu.utn.frc.club.observaciones.reserva.dto.ReservaDTO;
import ar.edu.utn.frc.club.observaciones.reserva.dto.ReservaPedido;

/**
 * Lo que Mockito no puede probar: las transacciones de verdad contra PostgreSQL, y que las llamadas remotas corren sin
 * ninguna abierta (decisión 0020). El test no abre ninguna transacción, así que cada llamada al servicio confirma o
 * deshace la suya, y lo que se verifica se vuelve a leer de la base.
 * Sin red ni clima real: con el perfil fake, las clases que hacen HTTP ni se crean. El evaluador es un mock para
 * elegir el veredicto, y AvisoService es el real salvo cuando un test lo hace fallar.
 */
@SpringBootTest(properties = "reevaluacion.cron=-")
@ActiveProfiles("fake")
@Import({ PostgresDePrueba.class, ReservaServiceTransaccionTest.RelojFijo.class })
class ReservaServiceTransaccionTest {

    private static final Instant AHORA = ReservasDePrueba.AHORA;
    private static final String SOCIO_PLENO = ReservasDePrueba.SOCIO_PLENO;
    /** Plan 2.8: cupo 1, para probar que al modificar no se cuenta a sí misma. */
    private static final String SOCIO_INICIAL = "11111111-1111-1111-1111-111111111111";
    private static final FranjaHoraria FRANJA = ReservasDePrueba.FRANJA;
    private static final ReservaPedido PEDIDO = new ReservaPedido(3L, 6L, 1L, FRANJA.inicio(), FRANJA.fin());
    private static final String CONFIRMADA = "Tu reserva quedó confirmada";

    @TestConfiguration(proxyBeanMethods = false)
    static class RelojFijo {

        @Bean
        @Primary
        Clock relojFijo() {
            return Clock.fixed(AHORA, ZoneOffset.UTC);
        }
    }

    @MockitoBean
    private EvaluadorFactibilidad evaluador;

    @MockitoSpyBean
    private AvisoService avisos;

    /** El FakeSociosClient real, salvo cuando un test lo hace fallar. */
    @MockitoSpyBean
    private SociosClient socios;

    /** El FakeEquipamientoClient real, espiado para ver si cada llamada corre con una transacción abierta. */
    @MockitoSpyBean
    private EquipamientoClient equipamiento;

    @Autowired
    private ReservaService servicio;

    @Autowired
    private ReservaRepository repositorio;

    @BeforeEach
    void todoEsFactible() {
        when(evaluador.evaluar(any())).thenReturn(ReservasDePrueba.factible());
    }

    /** Acá se confirma de verdad: sin esto, las reservas de un test chocarían con las del siguiente. */
    @AfterEach
    void borrarReservas() {
        repositorio.deleteAll();
    }

    private Reserva enLaBase(Long id) {
        return repositorio.findById(id).orElseThrow();
    }

    private void sigueComoAlCrearla(Long id) {
        Reserva guardada = enLaBase(id);
        assertThat(guardada.getEquipoId()).isEqualTo(3L);
        assertThat(guardada.getObjetoId()).isEqualTo(6L);
        assertThat(guardada.getFranja()).isEqualTo(FRANJA);
        assertThat(guardada.getEstado()).isEqualTo(EstadoReserva.CONFIRMADA);
        assertThat(guardada.getAdvertencias()).isEmpty();
        assertThat(guardada.getUltimaEvaluacion().veredicto()).isEqualTo(Veredicto.FACTIBLE);
        assertThat(guardada.getUltimoAviso().mensaje()).isEqualTo(CONFIRMADA);
    }

    private static ReservaPedido otroTurno() {
        return new ReservaPedido(4L, 7L, 1L, Instant.parse("2026-11-13T02:00:00Z"), Instant.parse("2026-11-13T04:00:00Z"));
    }

    /** Un turno a 2 h 30 min: R13 deja crearlo y, al cancelarlo, es tardío. */
    private static Instant inicioTardio() {
        return AHORA.plus(Duration.ofMinutes(150));
    }

    private Long reservaConTurnoTardio() {
        return servicio.crear(SOCIO_PLENO,
                new ReservaPedido(3L, 6L, 1L, inicioTardio(), inicioTardio().plus(Duration.ofHours(1)))).id();
    }

    private void msSociosFalla() {
        doThrow(new ServicioNoDisponibleException("ms-socios no está disponible", new RuntimeException()))
                .when(socios).registrarInasistencia(any(), any(), any(), any());
    }

    /** Las llamadas remotas de un test, en orden, y cuáles corrieron con una transacción abierta. */
    private final List<String> llamadas = new ArrayList<>();
    private final List<String> conTransaccion = new ArrayList<>();

    private void anotar(String llamada) {
        llamadas.add(llamada);
        if (TransactionSynchronizationManager.isActualTransactionActive()) {
            conTransaccion.add(llamada);
        }
    }

    /** Decisión 0020, punto 3: cada llamada remota se anota, y también si había una transacción abierta. */
    private void anotarLasLlamadasRemotas() {
        doAnswer(llamada -> {
            anotar("ms-equipamiento");
            return llamada.callRealMethod();
        }).when(equipamiento).obtenerEquipo(any());
        doAnswer(llamada -> {
            anotar("ms-socios");
            return llamada.callRealMethod();
        }).when(socios).consultarElegibilidad(any(), any());
        doAnswer(llamada -> {
            anotar("ms-socios");
            return llamada.callRealMethod();
        }).when(socios).registrarInasistencia(any(), any(), any(), any());
        when(evaluador.evaluar(any())).thenAnswer(llamada -> {
            anotar("evaluador");
            return ReservasDePrueba.factible();
        });
    }

    @Test
    void alCrearNingunaLlamadaRemotaCorreConUnaTransaccionAbierta() {
        anotarLasLlamadasRemotas();

        servicio.crear(SOCIO_PLENO, PEDIDO);

        assertThat(llamadas).containsExactly("ms-equipamiento", "ms-socios", "evaluador");
        assertThat(conTransaccion).isEmpty();
    }

    @Test
    void alModificarNingunaLlamadaRemotaCorreConUnaTransaccionAbierta() {
        Long id = servicio.crear(SOCIO_PLENO, PEDIDO).id();
        anotarLasLlamadasRemotas();

        servicio.modificar(id, SOCIO_PLENO, otroTurno());

        assertThat(llamadas).containsExactly("ms-equipamiento", "ms-socios", "evaluador");
        assertThat(conTransaccion).isEmpty();
    }

    @Test
    void alCancelarTardeLaLlamadaAMsSociosCorreSinTransaccion() {
        Long id = reservaConTurnoTardio();
        anotarLasLlamadasRemotas();

        servicio.cancelar(id, SOCIO_PLENO);

        assertThat(llamadas).containsExactly("ms-socios");
        assertThat(conTransaccion).isEmpty();
    }

    /**
     * El conflicto real, sin hilos: el evaluador, dentro de su propia llamada, cancela la misma reserva como lo haría
     * otro pedido del socio. Esa cancelación se confirma, y el save de modificar falla por versión en lugar de pisarla.
     * Como el aviso va después del save, el socio no queda avisado de una modificación que no se guardó.
     */
    @Test
    void siElSocioCancelaMientrasSeModificaElSaveFallaYLaReservaQuedaCanceladaSinAvisoNuevo() {
        Long id = servicio.crear(SOCIO_PLENO, PEDIDO).id();
        clearInvocations(avisos);
        when(evaluador.evaluar(any())).thenAnswer(llamada -> {
            servicio.cancelar(id, SOCIO_PLENO);
            return ReservasDePrueba.factible();
        });

        assertThatThrownBy(() -> servicio.modificar(id, SOCIO_PLENO, otroTurno()))
                .isInstanceOf(ObjectOptimisticLockingFailureException.class);

        Reserva guardada = enLaBase(id);
        assertThat(guardada.getEstado()).isEqualTo(EstadoReserva.CANCELADA);
        assertThat(guardada.getMotivoCancelacion()).isEqualTo(MotivoCancelacion.SOCIO);
        assertThat(guardada.getEquipoId()).isEqualTo(3L);
        assertThat(guardada.getFranja()).isEqualTo(FRANJA);
        assertThat(guardada.getUltimoAviso().mensaje()).isEqualTo(CONFIRMADA);
        verify(avisos, never()).avisarSocio(any(), any());
    }

    /**
     * El conflicto al cancelar, sin hilos: mientras ms-socios registra la inasistencia, otro pedido (como la
     * reevaluación) le agrega una advertencia a la misma reserva. El save del socio falla y no pisa ese cambio. El
     * reintento cancela, y la inasistencia se vuelve a mandar, que es seguro porque es idempotente por reservaId (C.3).
     */
    @Test
    void siOtroPedidoCambiaLaReservaMientrasSeRegistraLaInasistenciaElSaveFallaYElReintentoCancela() {
        Long id = reservaConTurnoTardio();
        doAnswer(llamada -> {
            Reserva otra = enLaBase(id);
            otra.registrarEvaluacion(ReservasDePrueba.factible(Advertencia.RIESGO_ROCIO));
            repositorio.save(otra);
            return null;
        }).doCallRealMethod().when(socios).registrarInasistencia(any(), any(), any(), any());

        assertThatThrownBy(() -> servicio.cancelar(id, SOCIO_PLENO))
                .isInstanceOf(ObjectOptimisticLockingFailureException.class);
        Reserva cambiada = enLaBase(id);
        assertThat(cambiada.getEstado()).isEqualTo(EstadoReserva.CONFIRMADA);
        assertThat(cambiada.getAdvertencias()).containsExactly(Advertencia.RIESGO_ROCIO);

        servicio.cancelar(id, SOCIO_PLENO);

        assertThat(enLaBase(id).getEstado()).isEqualTo(EstadoReserva.CANCELADA);
        verify(socios, times(2)).registrarInasistencia(SOCIO_PLENO, id, inicioTardio(), MotivoInasistencia.CANCELACION_TARDIA);
    }

    /** Un solo save al final, después de las llamadas remotas (decisión 0020, punto 3). */
    @Test
    void alCancelarElCambioQuedaEnLaBase() {
        Long id = servicio.crear(SOCIO_PLENO, PEDIDO).id();

        servicio.cancelar(id, SOCIO_PLENO);

        Reserva guardada = enLaBase(id);
        assertThat(guardada.getEstado()).isEqualTo(EstadoReserva.CANCELADA);
        assertThat(guardada.getMotivoCancelacion()).isEqualTo(MotivoCancelacion.SOCIO);
        assertThat(guardada.getUltimoAviso().mensaje()).isEqualTo(CONFIRMADA);
        verify(socios, never()).registrarInasistencia(any(), any(), any(), any());
    }

    /** Dominio §8: ms-socios no responde en una cancelación tardía, 503 y la reserva queda como estaba. */
    @Test
    void siMsSociosNoRespondeLaFilaQuedaComoEstaba() {
        Long id = reservaConTurnoTardio();
        msSociosFalla();

        assertThatThrownBy(() -> servicio.cancelar(id, SOCIO_PLENO)).isInstanceOf(ServicioNoDisponibleException.class);

        Reserva guardada = enLaBase(id);
        assertThat(guardada.getEstado()).isEqualTo(EstadoReserva.CONFIRMADA);
        assertThat(guardada.getMotivoCancelacion()).isNull();
    }

    /** Anexo C.3: se puede reintentar, con los mismos datos, porque ms-socios es idempotente por reservaId. */
    @Test
    void despuesDeUn503ReintentarCancela() {
        Long id = reservaConTurnoTardio();
        msSociosFalla();
        assertThatThrownBy(() -> servicio.cancelar(id, SOCIO_PLENO)).isInstanceOf(ServicioNoDisponibleException.class);
        doNothing().when(socios).registrarInasistencia(any(), any(), any(), any());

        servicio.cancelar(id, SOCIO_PLENO);

        assertThat(enLaBase(id).getEstado()).isEqualTo(EstadoReserva.CANCELADA);
        verify(socios, times(2)).registrarInasistencia(SOCIO_PLENO, id, inicioTardio(), MotivoInasistencia.CANCELACION_TARDIA);
    }

    /** Guardar y avisar en una transacción corta, después de las llamadas remotas (decisión 0020, punto 4). */
    @Test
    void alModificarLosCambiosQuedanEnLaBase() {
        Long id = servicio.crear(SOCIO_PLENO, PEDIDO).id();
        when(evaluador.evaluar(any())).thenReturn(ReservasDePrueba.cieloSinVerificar());

        servicio.modificar(id, SOCIO_PLENO, otroTurno());

        Reserva guardada = enLaBase(id);
        assertThat(guardada.getEquipoId()).isEqualTo(4L);
        assertThat(guardada.getObjetoId()).isEqualTo(7L);
        assertThat(guardada.getFranja()).isEqualTo(new FranjaHoraria(otroTurno().inicio(), otroTurno().fin()));
        assertThat(guardada.getEstado()).isEqualTo(EstadoReserva.CONDICIONAL);
        assertThat(guardada.getAdvertencias()).containsExactly(Advertencia.CIELO_SIN_VERIFICAR);
        assertThat(guardada.getUltimaEvaluacion().veredicto()).isEqualTo(Veredicto.CIELO_SIN_VERIFICAR);
        assertThat(guardada.getUltimoAviso().mensaje()).contains("condicional");
    }

    @Test
    void siNoEsFactibleLaFilaQuedaComoEstaba() {
        Long id = servicio.crear(SOCIO_PLENO, PEDIDO).id();
        when(evaluador.evaluar(any())).thenReturn(new ResultadoEvaluacion(Veredicto.NO_FACTIBLE, "R8", "R8_ALTURA_MINIMA",
                "El objeto queda bajo", List.of(), true, true, AHORA));

        assertThatThrownBy(() -> servicio.modificar(id, SOCIO_PLENO, otroTurno()))
                .isInstanceOf(ReglaNegocioException.class);

        sigueComoAlCrearla(id);
    }

    /** El aviso falla después del save, dentro de la transacción corta: el rollback deshace el save. */
    @Test
    void siFallaDespuesDeModificarElRollbackDeshaceLosCambios() {
        Long id = servicio.crear(SOCIO_PLENO, PEDIDO).id();
        doThrow(new IllegalStateException("Falla de prueba")).when(avisos).avisarSocio(any(), any());

        assertThatThrownBy(() -> servicio.modificar(id, SOCIO_PLENO, otroTurno()))
                .isInstanceOf(IllegalStateException.class);

        sigueComoAlCrearla(id);
    }

    /** El aviso falla después del save, que con IDENTITY ya insertó la fila: el rollback de la transacción corta la borra. */
    @Test
    void siFallaDespuesDeGuardarAlCrearNoQuedaNingunaFila() {
        doThrow(new IllegalStateException("Falla de prueba")).when(avisos).avisarSocio(any(), any());

        assertThatThrownBy(() -> servicio.crear(SOCIO_PLENO, PEDIDO)).isInstanceOf(IllegalStateException.class);

        assertThat(repositorio.count()).isZero();
    }

    /**
     * Con las consultas reales: el turno nuevo se superpone con el actual en el mismo equipo (R17) y cae en la misma
     * semana con cupo 1 (R2). Solo pasa porque las dos excluyen a la propia reserva.
     */
    @Test
    void alModificarNoChocaConsigoMismaNiGastaSuCupo() {
        Long id = servicio.crear(SOCIO_INICIAL, PEDIDO).id();
        FranjaHoraria corrida = new FranjaHoraria(FRANJA.inicio().plusSeconds(3600), FRANJA.fin().plusSeconds(3600));

        ReservaDTO modificada = servicio.modificar(id, SOCIO_INICIAL,
                new ReservaPedido(3L, 6L, 1L, corrida.inicio(), corrida.fin()));

        assertThat(modificada.estado()).isEqualTo(EstadoReserva.CONFIRMADA);
        assertThat(enLaBase(id).getFranja()).isEqualTo(corrida);
    }
}
