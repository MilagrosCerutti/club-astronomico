package ar.edu.utn.frc.club.observaciones.reevaluacion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import ar.edu.utn.frc.club.commons.error.ServicioNoDisponibleException;
import ar.edu.utn.frc.club.commons.tiempo.FranjaHoraria;
import ar.edu.utn.frc.club.observaciones.PostgresDePrueba;
import ar.edu.utn.frc.club.observaciones.aviso.AvisoService;
import ar.edu.utn.frc.club.observaciones.cierre.CierreService;
import ar.edu.utn.frc.club.observaciones.cliente.equipamiento.Aptitud;
import ar.edu.utn.frc.club.observaciones.cliente.equipamiento.EquipamientoClient;
import ar.edu.utn.frc.club.observaciones.cliente.equipamiento.Equipo;
import ar.edu.utn.frc.club.observaciones.cliente.equipamiento.EstadoEquipo;
import ar.edu.utn.frc.club.observaciones.cliente.equipamiento.TipoEquipo;
import ar.edu.utn.frc.club.observaciones.cliente.socios.SociosClient;
import ar.edu.utn.frc.club.observaciones.cliente.socios.TipoHabilitacion;
import ar.edu.utn.frc.club.observaciones.factibilidad.Advertencia;
import ar.edu.utn.frc.club.observaciones.factibilidad.EvaluadorFactibilidad;
import ar.edu.utn.frc.club.observaciones.factibilidad.ResultadoEvaluacion;
import ar.edu.utn.frc.club.observaciones.factibilidad.Veredicto;
import ar.edu.utn.frc.club.observaciones.noche.NochePublicaService;
import ar.edu.utn.frc.club.observaciones.reasignacion.ReasignacionService;
import ar.edu.utn.frc.club.observaciones.reserva.EstadoReserva;
import ar.edu.utn.frc.club.observaciones.reserva.MotivoCancelacion;
import ar.edu.utn.frc.club.observaciones.reserva.Reserva;
import ar.edu.utn.frc.club.observaciones.reserva.ReservaRepository;
import ar.edu.utn.frc.club.observaciones.reserva.ReservaService;
import ar.edu.utn.frc.club.observaciones.reserva.ReservasDePrueba;
import ar.edu.utn.frc.club.observaciones.reserva.UltimaEvaluacion;

/**
 * Lo que Mockito no puede probar: una transacción corta por reserva, de verdad, contra PostgreSQL; que el evaluador
 * corre sin ninguna abierta (decisión 0020); y varias pasadas seguidas con un reloj que avanza. El test no abre ninguna
 * transacción, y lo que verifica lo vuelve a leer de la base. Sin red
 * ni clima real: el evaluador es un mock. El cierre automático es el real de B, y lo demás son los fakes, salvo cuando
 * un test los hace responder otra cosa.
 */
@SpringBootTest(properties = "reevaluacion.cron=-")
@ExtendWith(OutputCaptureExtension.class)
@ActiveProfiles("fake")
@Import({ PostgresDePrueba.class, ReevaluacionTransaccionTest.ConfiguracionDelReloj.class })
class ReevaluacionTransaccionTest {

    private static final Instant AHORA = ReservasDePrueba.AHORA;
    private static final Instant EVALUADO = AHORA.plusSeconds(60);
    private static final Long DOBSON_A = 3L;
    private static final Long DOBSON_B = 4L;
    /** Plan 2.8: 25 km/h, distinto de los 20 km/h de los Dobson. */
    private static final Long TELESCOPIO_PRINCIPAL = 1L;

    /** Fijo mientras un test no lo adelanta (reglas del equipo, regla 8). */
    static final class RelojQueAvanza extends Clock {

        private volatile Instant ahora = AHORA;

        void poner(Instant instante) {
            ahora = instante;
        }

        @Override
        public Instant instant() {
            return ahora;
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zona) {
            return this;
        }
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class ConfiguracionDelReloj {

        @Bean
        @Primary
        RelojQueAvanza relojQueAvanza() {
            return new RelojQueAvanza();
        }
    }

    @MockitoBean
    private EvaluadorFactibilidad evaluador;

    @MockitoSpyBean
    private EquipamientoClient equipamiento;
    @MockitoSpyBean
    private AvisoService avisos;
    @MockitoSpyBean
    private ReasignacionService reasignacion;
    @MockitoSpyBean
    private CierreService cierre;
    @MockitoSpyBean
    private NochePublicaService noches;
    @MockitoSpyBean
    private SociosClient socios;

    @Autowired
    private RelojQueAvanza reloj;
    @Autowired
    private ReevaluacionService servicio;
    @Autowired
    private ReservaService reservas;
    @Autowired
    private ReservaRepository repositorio;

    @BeforeEach
    void volverElRelojAlPrincipio() {
        reloj.poner(AHORA);
    }

    /** Acá se confirma de verdad: sin esto, las reservas de un test las vería la pasada del siguiente. */
    @AfterEach
    void borrarReservas() {
        repositorio.deleteAll();
    }

    /** Un turno de una hora, con esa anticipación respecto de AHORA. Una CONDICIONAL arranca con CIELO_SIN_VERIFICAR. */
    private Reserva guardada(EstadoReserva estado, Long equipo, Duration anticipacion, Advertencia... advertencias) {
        Reserva reserva = ReservasDePrueba.enEstado(estado, equipo, franja(anticipacion));
        if (advertencias.length > 0) {
            reserva.registrarEvaluacion(ReservasDePrueba.factible(advertencias));
        }
        return repositorio.save(reserva);
    }

    private Reserva condicionalConElCieloVerificado(Long equipo, Duration anticipacion) {
        Reserva reserva = ReservasDePrueba.enEstado(EstadoReserva.CONDICIONAL, equipo, franja(anticipacion));
        reserva.registrarEvaluacion(climaFueraDeAlcance());
        return repositorio.save(reserva);
    }

    /** Se llega como en el código real: primero CONDICIONAL o CONFIRMADA, y después al reacomodo. */
    private Reserva enReacomodoDesde(EstadoReserva anterior, Duration anticipacion) {
        Reserva reserva = ReservasDePrueba.enEstado(anterior, DOBSON_A, franja(anticipacion));
        reserva.pasarAReacomodo();
        return repositorio.save(reserva);
    }

    private static FranjaHoraria franja(Duration anticipacion) {
        Instant inicio = AHORA.plus(anticipacion);
        return new FranjaHoraria(inicio, inicio.plus(Duration.ofHours(1)));
    }

    private Reserva enLaBase(Reserva reserva) {
        return repositorio.findById(reserva.getId()).orElseThrow();
    }

    private void elClimaDa(ResultadoEvaluacion resultado) {
        when(evaluador.evaluarClima(any())).thenReturn(resultado);
    }

    /** doReturn, y no when: con when, preparar este caso invocaría al que ya lanza una excepción. */
    private void elClimaDeEsteTurnoDa(Reserva reserva, ResultadoEvaluacion resultado) {
        FranjaHoraria franja = reserva.getFranja();
        doReturn(resultado).when(evaluador)
                .evaluarClima(argThat(contexto -> contexto != null && franja.equals(contexto.franja())));
    }

    /**
     * Hace lo mismo que la reasignación real de B, sin elegir el equipo: relee la reserva por id, la reasigna y la
     * guarda. reintentar la recibe fuera de toda transacción, así que cambiar el objeto recibido no llegaría a la base.
     */
    private void laReasignacionLaPasaA(Long equipoId) {
        doAnswer(llamada -> {
            Reserva releida = repositorio.findById(llamada.<Reserva>getArgument(0).getId()).orElseThrow();
            releida.reasignar(equipoId);
            repositorio.save(releida);
            return null;
        }).when(reasignacion).reintentar(any());
    }

    private void elAvisoFallaPara(Reserva reserva) {
        doThrow(new IllegalStateException("Falla de prueba")).when(avisos)
                .avisarSocio(argThat(otra -> otra != null && reserva.getId().equals(otra.getId())), any());
    }

    private static ResultadoEvaluacion climaFactible(Advertencia... advertencias) {
        return new ResultadoEvaluacion(Veredicto.FACTIBLE, null, null, null, List.of(advertencias), false, true, EVALUADO);
    }

    private static ResultadoEvaluacion climaNoCumple() {
        return new ResultadoEvaluacion(Veredicto.NO_FACTIBLE, "R11", "R11_CLIMA_DESFAVORABLE", "Nubosidad de 80%",
                List.of(), false, true, EVALUADO);
    }

    private static ResultadoEvaluacion climaFueraDeAlcance() {
        return new ResultadoEvaluacion(Veredicto.CLIMA_FUERA_DE_ALCANCE, null, null, null, List.of(), false, false, EVALUADO);
    }

    private static ResultadoEvaluacion openMeteoCaido() {
        return new ResultadoEvaluacion(Veredicto.CLIMA_SIN_VERIFICAR, null, null, null,
                List.of(Advertencia.CLIMA_SIN_VERIFICAR), false, false, EVALUADO);
    }

    private static ResultadoEvaluacion cieloVerificado() {
        return new ResultadoEvaluacion(Veredicto.FACTIBLE, null, null, null, List.of(), true, false, EVALUADO);
    }

    private static ResultadoEvaluacion horizonsCaido() {
        return new ResultadoEvaluacion(Veredicto.CIELO_SIN_VERIFICAR, null, null, null,
                List.of(Advertencia.CIELO_SIN_VERIFICAR), false, false, EVALUADO);
    }

    private static Equipo equipoFueraDeServicio(Long id) {
        return new Equipo(id, "Roto", TipoEquipo.TELESCOPIO, EstadoEquipo.FUERA_DE_SERVICIO, Aptitud.CIELO_PROFUNDO,
                TipoHabilitacion.BASICA, 20.0, 0.0, 40.0);
    }

    // --- Una transacción corta por reserva (decisiones 0017, punto 1, y 0020, punto 5) -------------

    /** Un guardado por reserva, después de evaluar, y todo llega a la base. */
    @Test
    void losCambiosDeUnaPasadaLleganALaBase() {
        Reserva reserva = guardada(EstadoReserva.CONDICIONAL, DOBSON_A, Duration.ofDays(5));
        when(evaluador.evaluarCielo(any())).thenReturn(cieloVerificado());
        elClimaDa(climaFactible(Advertencia.RIESGO_ROCIO));

        servicio.ejecutar();

        Reserva guardada = enLaBase(reserva);
        assertThat(guardada.getEstado()).isEqualTo(EstadoReserva.CONFIRMADA);
        assertThat(guardada.getAdvertencias()).containsExactly(Advertencia.RIESGO_ROCIO);
        assertThat(guardada.getUltimaEvaluacion().veredicto()).isEqualTo(Veredicto.FACTIBLE);
        assertThat(guardada.getUltimaEvaluacion().evaluadoEn()).isEqualTo(EVALUADO);
        assertThat(guardada.getUltimoAviso().mensaje()).isEqualTo(ReevaluadorReserva.AVISO_CONFIRMADA);
        assertThat(guardada.getUltimoAviso().fecha()).isEqualTo(AHORA);
    }

    /** El aviso falla después del guardado, dentro de la transacción corta: el rollback lo deshace. */
    @Test
    void siFallaUnaReservaSoloEsaHaceRollbackYLasDemasSeGuardan() {
        Reserva falla = guardada(EstadoReserva.CONFIRMADA, DOBSON_A, Duration.ofHours(20));
        Reserva sigue = guardada(EstadoReserva.CONFIRMADA, DOBSON_B, Duration.ofHours(21));
        elClimaDa(climaNoCumple());
        elAvisoFallaPara(falla);

        servicio.ejecutar();

        Reserva sinCambios = enLaBase(falla);
        assertThat(sinCambios.getEstado()).isEqualTo(EstadoReserva.CONFIRMADA);
        assertThat(sinCambios.getMotivoCancelacion()).isNull();
        assertThat(sinCambios.getAdvertencias()).isEmpty();
        assertThat(sinCambios.getUltimaEvaluacion().veredicto()).isEqualTo(Veredicto.FACTIBLE);

        assertThat(enLaBase(sigue).getEstado()).isEqualTo(EstadoReserva.CANCELADA);
        assertThat(enLaBase(sigue).getMotivoCancelacion()).isEqualTo(MotivoCancelacion.CLIMA);
    }

    @Test
    void siFallaUnReacomodoVencidoHaceRollbackYLosDemasSeCancelan() {
        Reserva falla = enReacomodoDesde(EstadoReserva.CONFIRMADA, Duration.ofMinutes(-10));
        Reserva sigue = enReacomodoDesde(EstadoReserva.CONFIRMADA, Duration.ofMinutes(-5));
        elAvisoFallaPara(falla);

        servicio.ejecutar();

        assertThat(enLaBase(falla).getEstado()).isEqualTo(EstadoReserva.REACOMODO_PENDIENTE);
        assertThat(enLaBase(falla).getMotivoCancelacion()).isNull();
        assertThat(enLaBase(sigue).getEstado()).isEqualTo(EstadoReserva.CANCELADA);
    }

    /** Dominio §8: cada reserva se reasigna en su transacción, así que B no puede recibir una abierta por D. */
    @Test
    void procesarEquipoNoOperativoCorreSinTransaccion() {
        guardada(EstadoReserva.CONFIRMADA, DOBSON_A, Duration.ofDays(5));
        doReturn(equipoFueraDeServicio(DOBSON_A)).when(equipamiento).obtenerEquipo(DOBSON_A);
        boolean[] transaccionAbierta = new boolean[1];
        doAnswer(llamada -> {
            transaccionAbierta[0] = TransactionSynchronizationManager.isActualTransactionActive();
            return null;
        }).when(reasignacion).procesarEquipoNoOperativo(DOBSON_A);

        servicio.ejecutar();

        verify(reasignacion).procesarEquipoNoOperativo(DOBSON_A);
        assertThat(transaccionAbierta[0]).isFalse();
    }

    /**
     * Decisión 0018, punto 6: B relee la reserva en su propia transacción para ver si cambió mientras consultaba. Dentro
     * de una transacción de D, la relectura le devolvería el mismo objeto que JPA ya tiene en memoria.
     */
    @Test
    void reintentarCorreSinTransaccion() {
        enReacomodoDesde(EstadoReserva.CONFIRMADA, Duration.ofDays(6));
        boolean[] transaccionAbierta = new boolean[1];
        doAnswer(llamada -> {
            transaccionAbierta[0] = TransactionSynchronizationManager.isActualTransactionActive();
            return null;
        }).when(reasignacion).reintentar(any());

        servicio.ejecutar();

        verify(reasignacion).reintentar(any());
        assertThat(transaccionAbierta[0]).isFalse();
    }

    // --- Ventana de 24 h (R14 y C.9) --------------------------------------------------------------

    /** La misma reserva en dos pasadas: a 25 h solo advierte, y a 24 h exactas ya cancela. */
    @Test
    void elMismoClimaAdvierteA25HorasYCancelaA24Exactas() {
        Reserva reserva = guardada(EstadoReserva.CONFIRMADA, DOBSON_A, Duration.ofHours(25));
        elClimaDa(climaNoCumple());

        servicio.ejecutar();

        assertThat(enLaBase(reserva).getEstado()).isEqualTo(EstadoReserva.CONFIRMADA);
        assertThat(enLaBase(reserva).getAdvertencias()).containsExactly(Advertencia.CLIMA_DESFAVORABLE);

        reloj.poner(AHORA.plus(Duration.ofHours(1)));
        servicio.ejecutar();

        assertThat(enLaBase(reserva).getEstado()).isEqualTo(EstadoReserva.CANCELADA);
        assertThat(enLaBase(reserva).getMotivoCancelacion()).isEqualTo(MotivoCancelacion.CLIMA);
        assertThat(enLaBase(reserva).getUltimaEvaluacion().codigo()).isEqualTo("R11_CLIMA_DESFAVORABLE");
        assertThat(enLaBase(reserva).getUltimoAviso().mensaje()).isEqualTo(ReevaluadorReserva.AVISO_CLIMA);
    }

    @Test
    void unSegundoAntesDeLas24HorasTodaviaSoloAdvierte() {
        Reserva reserva = guardada(EstadoReserva.CONFIRMADA, DOBSON_A, Duration.ofHours(24).plusSeconds(1));
        elClimaDa(climaNoCumple());

        servicio.ejecutar();

        assertThat(enLaBase(reserva).getEstado()).isEqualTo(EstadoReserva.CONFIRMADA);
    }

    /**
     * R15 con datos reales, que el documento 04 tenía pendiente: la advertencia la asigna la reevaluación, llega a la
     * base y exime al socio. Entre la pasada y la cancelación no hay otra pasada, que la habría cancelado por clima.
     */
    @Test
    void laAdvertenciaDeLaReevaluacionEximeDeLaCancelacionTardia() {
        Reserva reserva = guardada(EstadoReserva.CONFIRMADA, DOBSON_A, Duration.ofDays(2));
        elClimaDa(climaNoCumple());
        servicio.ejecutar();

        reloj.poner(reserva.getFranja().inicio().minus(Duration.ofHours(2).plusMinutes(59)));
        reservas.cancelar(reserva.getId(), ReservasDePrueba.SOCIO_PLENO);

        assertThat(enLaBase(reserva).getEstado()).isEqualTo(EstadoReserva.CANCELADA);
        assertThat(enLaBase(reserva).getMotivoCancelacion()).isEqualTo(MotivoCancelacion.SOCIO);
        verify(socios, never()).registrarInasistencia(any(), any(), any(), any());
    }

    // --- Reasignación: vuelve al estado anterior (dominio §11) ------------------------------------

    /**
     * Plan 9.2: una CONDICIONAL reasignada no queda CONFIRMADA, porque seguía faltando verificar algo. El umbral del
     * equipo nuevo se usa en la pasada siguiente (proceso C, paso 6).
     */
    @Test
    void unaCondicionalReasignadaVuelveACondicionalYElVientoSeRevisaEnLaPasadaSiguiente() {
        Reserva reserva = enReacomodoDesde(EstadoReserva.CONDICIONAL, Duration.ofDays(5));
        laReasignacionLaPasaA(TELESCOPIO_PRINCIPAL);

        servicio.ejecutar();

        Reserva reasignada = enLaBase(reserva);
        assertThat(reasignada.getEstado()).isEqualTo(EstadoReserva.CONDICIONAL);
        assertThat(reasignada.getEquipoId()).isEqualTo(TELESCOPIO_PRINCIPAL);
        assertThat(reasignada.getAdvertencias()).containsExactly(Advertencia.CIELO_SIN_VERIFICAR);
        verifyNoInteractions(evaluador);

        when(evaluador.evaluarCielo(any())).thenReturn(cieloVerificado());
        elClimaDa(climaFactible());

        servicio.ejecutar();

        verify(evaluador).evaluarClima(argThat(contexto -> contexto.umbralVientoKmh() == 25.0));
        assertThat(enLaBase(reserva).getEstado()).isEqualTo(EstadoReserva.CONFIRMADA);
    }

    @Test
    void unaConfirmadaReasignadaVuelveAConfirmada() {
        Reserva reserva = enReacomodoDesde(EstadoReserva.CONFIRMADA, Duration.ofDays(5));
        laReasignacionLaPasaA(DOBSON_B);

        servicio.ejecutar();

        assertThat(enLaBase(reserva).getEstado()).isEqualTo(EstadoReserva.CONFIRMADA);
        assertThat(enLaBase(reserva).getEquipoId()).isEqualTo(DOBSON_B);
    }

    /** ms-socios caído durante una reasignación: B lanza o la deja igual, y sigue en REACOMODO_PENDIENTE (dominio §8). */
    @Test
    void siFallaElReintentoSigueEnReacomodoYLasDemasSiguen() {
        Reserva falla = enReacomodoDesde(EstadoReserva.CONFIRMADA, Duration.ofDays(5));
        Reserva sigue = guardada(EstadoReserva.CONFIRMADA, DOBSON_B, Duration.ofDays(6));
        doThrow(new ServicioNoDisponibleException("ms-socios no está disponible", new RuntimeException()))
                .when(reasignacion).reintentar(any());
        elClimaDa(climaFactible(Advertencia.RIESGO_ROCIO));

        servicio.ejecutar();

        assertThat(enLaBase(falla).getEstado()).isEqualTo(EstadoReserva.REACOMODO_PENDIENTE);
        assertThat(enLaBase(sigue).getAdvertencias()).containsExactly(Advertencia.RIESGO_ROCIO);
    }

    // --- Reacomodo al llegar el turno (R16) -------------------------------------------------------

    /** Plan 9.2: en la primera pasada se reintenta, y justo en el inicio se cancela sin penalidad. */
    @Test
    void unReacomodoSinReasignarSeCancelaAlLlegarElInicioDelTurno() {
        Reserva reserva = enReacomodoDesde(EstadoReserva.CONFIRMADA, Duration.ofHours(1));
        // Sin equivalente: la real de B reasignaría al Dobson A, que el fake de equipamiento informa OPERATIVO
        doNothing().when(reasignacion).reintentar(any());

        servicio.ejecutar();

        verify(reasignacion, times(1)).reintentar(any());
        assertThat(enLaBase(reserva).getEstado()).isEqualTo(EstadoReserva.REACOMODO_PENDIENTE);

        reloj.poner(reserva.getFranja().inicio());
        servicio.ejecutar();

        Reserva cancelada = enLaBase(reserva);
        assertThat(cancelada.getEstado()).isEqualTo(EstadoReserva.CANCELADA);
        assertThat(cancelada.getMotivoCancelacion()).isEqualTo(MotivoCancelacion.EQUIPO_NO_DISPONIBLE);
        assertThat(cancelada.getUltimoAviso().mensaje()).isEqualTo(ReevaluadorReserva.AVISO_EQUIPO_NO_DISPONIBLE);
        verify(reasignacion, times(1)).reintentar(any());
        verifyNoInteractions(evaluador);
        verify(socios, never()).registrarInasistencia(any(), any(), any(), any());
    }

    /** R12: la falta de datos nunca cancela. Una CONDICIONAL que llega al turno ya no se toca, y se cierra normalmente. */
    @Test
    void unaCondicionalQueLlegaAlTurnoNoSeCancelaNiSeEvalua() {
        Reserva reserva = guardada(EstadoReserva.CONDICIONAL, DOBSON_A, Duration.ofMinutes(-5));

        servicio.ejecutar();

        assertThat(enLaBase(reserva).getEstado()).isEqualTo(EstadoReserva.CONDICIONAL);
        verifyNoInteractions(evaluador);
    }

    // --- Avisos (C.5) -----------------------------------------------------------------------------

    /** Tres pasadas: la segunda no cambia nada y no avisa, la tercera sí. */
    @Test
    void soloSeAvisaCuandoCambiaElConjuntoDeAdvertencias() {
        Reserva reserva = guardada(EstadoReserva.CONFIRMADA, DOBSON_A, Duration.ofDays(5));
        elClimaDa(climaFactible(Advertencia.RIESGO_ROCIO));

        servicio.ejecutar();
        var primerAviso = enLaBase(reserva).getUltimoAviso();
        assertThat(primerAviso.mensaje()).isEqualTo("Cambiaron las advertencias de tu reserva: riesgo de rocío por la humedad");

        reloj.poner(AHORA.plus(Duration.ofHours(1)));
        servicio.ejecutar();
        assertThat(enLaBase(reserva).getUltimoAviso()).isEqualTo(primerAviso);
        verify(avisos, times(1)).avisarSocio(any(), any());

        reloj.poner(AHORA.plus(Duration.ofHours(2)));
        elClimaDa(climaFactible());
        servicio.ejecutar();
        assertThat(enLaBase(reserva).getAdvertencias()).isEmpty();
        assertThat(enLaBase(reserva).getUltimoAviso().mensaje()).isEqualTo("Tu reserva ya no tiene advertencias");
        verify(avisos, times(2)).avisarSocio(any(), any());
    }

    // --- Fallas de los externos -------------------------------------------------------------------

    /** Dominio §8: se sigue con el último estado conocido, y la tarea sigue con las demás. */
    @Test
    void conMsEquipamientoCaidoPorUnEquipoEsaReservaQuedaIgualYLasDemasSiguen() {
        Reserva sinDatos = guardada(EstadoReserva.CONFIRMADA, DOBSON_A, Duration.ofHours(20));
        UltimaEvaluacion ultima = sinDatos.getUltimaEvaluacion();
        Reserva sigue = guardada(EstadoReserva.CONFIRMADA, DOBSON_B, Duration.ofHours(21));
        doThrow(new ServicioNoDisponibleException("ms-equipamiento no está disponible", new RuntimeException()))
                .when(equipamiento).obtenerEquipo(DOBSON_A);
        elClimaDa(climaNoCumple());

        servicio.ejecutar();

        assertThat(enLaBase(sinDatos).getEstado()).isEqualTo(EstadoReserva.CONFIRMADA);
        assertThat(enLaBase(sinDatos).getUltimaEvaluacion()).isEqualTo(ultima);
        assertThat(enLaBase(sinDatos).getAdvertencias()).isEmpty();
        verify(reasignacion, never()).procesarEquipoNoOperativo(any());
        assertThat(enLaBase(sigue).getEstado()).isEqualTo(EstadoReserva.CANCELADA);
    }

    /** Dominio §8, a menos de 24 h: nunca cancela. Y cuando vuelve, la advertencia se quita. */
    @Test
    void conOpenMeteoCaidoNoCancelaYCuandoVuelveSeQuitaLaAdvertencia() {
        Reserva reserva = guardada(EstadoReserva.CONFIRMADA, DOBSON_A, Duration.ofHours(20));
        UltimaEvaluacion ultima = reserva.getUltimaEvaluacion();
        elClimaDa(openMeteoCaido());

        servicio.ejecutar();

        Reserva sinPronostico = enLaBase(reserva);
        assertThat(sinPronostico.getEstado()).isEqualTo(EstadoReserva.CONFIRMADA);
        assertThat(sinPronostico.getAdvertencias()).containsExactly(Advertencia.ESTADO_NO_CONFIRMADO);
        assertThat(sinPronostico.getUltimaEvaluacion()).isEqualTo(ultima);
        assertThat(sinPronostico.getUltimoAviso().mensaje())
                .isEqualTo("Cambiaron las advertencias de tu reserva: no se pudo actualizar el pronóstico");

        elClimaDa(climaFactible());
        reloj.poner(AHORA.plus(Duration.ofHours(1)));
        servicio.ejecutar();

        assertThat(enLaBase(reserva).getAdvertencias()).isEmpty();
        assertThat(enLaBase(reserva).getEstado()).isEqualTo(EstadoReserva.CONFIRMADA);
    }

    /** Horizons sigue caído: la reserva queda CONDICIONAL con su advertencia, y la del turno siguiente se evalúa igual. */
    @Test
    void conHorizonsCaidoLaCondicionalSigueIgualYLaOtraSeConfirma() {
        Reserva sinCielo = guardada(EstadoReserva.CONDICIONAL, DOBSON_A, Duration.ofDays(5));
        Reserva sigue = condicionalConElCieloVerificado(DOBSON_B, Duration.ofDays(6));
        when(evaluador.evaluarCielo(any())).thenReturn(horizonsCaido());
        elClimaDa(climaFactible());

        servicio.ejecutar();

        assertThat(enLaBase(sinCielo).getEstado()).isEqualTo(EstadoReserva.CONDICIONAL);
        assertThat(enLaBase(sinCielo).getAdvertencias()).containsExactly(Advertencia.CIELO_SIN_VERIFICAR);
        assertThat(enLaBase(sigue).getEstado()).isEqualTo(EstadoReserva.CONFIRMADA);
    }

    /** Un error que el evaluador no traduce a un veredicto: la reserva queda como estaba, y la pasada no se corta. */
    @Test
    void siElEvaluadorLanzaUnErrorEsaReservaQuedaIgualYLasDemasSiguen() {
        Reserva conError = guardada(EstadoReserva.CONFIRMADA, DOBSON_A, Duration.ofHours(20));
        Reserva sigue = guardada(EstadoReserva.CONFIRMADA, DOBSON_B, Duration.ofHours(21));
        when(evaluador.evaluarClima(any())).thenThrow(new IllegalStateException("Falla de prueba"));
        elClimaDeEsteTurnoDa(sigue, climaFactible(Advertencia.RIESGO_ROCIO));

        servicio.ejecutar();

        assertThat(enLaBase(conError).getEstado()).isEqualTo(EstadoReserva.CONFIRMADA);
        assertThat(enLaBase(conError).getAdvertencias()).isEmpty();
        assertThat(enLaBase(sigue).getAdvertencias()).containsExactly(Advertencia.RIESGO_ROCIO);
    }

    /** Decisión 0020, punto 5: Horizons y Open-Meteo se consultan sin ninguna transacción abierta. */
    @Test
    void elEvaluadorCorreSinTransaccion() {
        guardada(EstadoReserva.CONDICIONAL, DOBSON_A, Duration.ofHours(20));
        List<String> conTransaccion = new ArrayList<>();
        when(evaluador.evaluarCielo(any())).thenAnswer(llamada -> {
            if (TransactionSynchronizationManager.isActualTransactionActive()) {
                conTransaccion.add("cielo");
            }
            return cieloVerificado();
        });
        when(evaluador.evaluarClima(any())).thenAnswer(llamada -> {
            if (TransactionSynchronizationManager.isActualTransactionActive()) {
                conTransaccion.add("clima");
            }
            return climaFactible();
        });

        servicio.ejecutar();

        verify(evaluador).evaluarCielo(any());
        verify(evaluador).evaluarClima(any());
        assertThat(conTransaccion).isEmpty();
    }

    /**
     * El caso de la decisión 0017, sin hilos: el evaluador, dentro de su propia llamada, hace que el socio cancele la
     * misma reserva por ReservaService, como un pedido que llega en ese momento. La cancelación se confirma, el guardado
     * de la reevaluación falla por versión, y la reserva no vuelve a quedar activa ni recibe el aviso de confirmación.
     * La pasada sigue con la otra.
     */
    @Test
    void siElSocioCancelaMientrasSeEvaluaElClimaQuedaCanceladaSinAvisoYLaPasadaSigue() {
        Reserva reserva = condicionalConElCieloVerificado(DOBSON_A, Duration.ofDays(5));
        Reserva otra = guardada(EstadoReserva.CONFIRMADA, DOBSON_B, Duration.ofDays(6));
        elClimaDeEsteTurnoDa(otra, climaFactible(Advertencia.RIESGO_ROCIO));
        doAnswer(llamada -> {
            reservas.cancelar(reserva.getId(), reserva.getSocioId());
            return climaFactible();
        }).when(evaluador).evaluarClima(argThat(contexto -> contexto != null && reserva.getFranja().equals(contexto.franja())));

        servicio.ejecutar();

        Reserva cancelada = enLaBase(reserva);
        assertThat(cancelada.getEstado()).isEqualTo(EstadoReserva.CANCELADA);
        assertThat(cancelada.getMotivoCancelacion()).isEqualTo(MotivoCancelacion.SOCIO);
        assertThat(cancelada.getUltimoAviso()).isNull();
        verify(avisos, never()).avisarSocio(argThat(otraReserva -> otraReserva != null
                && reserva.getId().equals(otraReserva.getId())), any());
        assertThat(enLaBase(otra).getAdvertencias()).containsExactly(Advertencia.RIESGO_ROCIO);
    }

    // --- Pasada completa --------------------------------------------------------------------------

    /**
     * Decisión 0015, punto 11: con una transacción abierta, un fallo la marcaría para deshacerla entera. Con el
     * CierreServiceImpl real, y una reserva que terminó hace 25 h: queda FINALIZADA, sin horas ni inasistencia.
     */
    @Test
    void cerrarAutomaticamenteCorreSinTransaccionYCierraLaReservaVencida() {
        Reserva vencida = guardada(EstadoReserva.CONFIRMADA, DOBSON_A, Duration.ofHours(-26));
        boolean[] transaccionAbierta = new boolean[1];
        doAnswer(llamada -> {
            transaccionAbierta[0] = TransactionSynchronizationManager.isActualTransactionActive();
            return llamada.callRealMethod();
        }).when(cierre).cerrarAutomaticamente(any());

        servicio.ejecutar();

        verify(cierre).cerrarAutomaticamente(AHORA);
        assertThat(transaccionAbierta[0]).isFalse();
        Reserva cerrada = enLaBase(vencida);
        assertThat(cerrada.getEstado()).isEqualTo(EstadoReserva.FINALIZADA);
        assertThat(cerrada.isCierreAutomatico()).isTrue();
        assertThat(cerrada.getAsistio()).isNull();
        assertThat(cerrada.getHorasUso()).isNull();
        verify(socios, never()).registrarInasistencia(any(), any(), any(), any());
    }

    /**
     * Criterio V7 (documento 10, 4.4), con el CierreServiceImpl real y los ids de la base: la reserva que terminó hace
     * 25 h queda en el log como cerrada; la que terminó hace 23 h se relee, sigue CONFIRMADA y no aparece.
     */
    @Test
    void laReservaQueCerroElCierreAutomaticoQuedaEnElLogConSuId(CapturedOutput salida) {
        Reserva vencida = guardada(EstadoReserva.CONFIRMADA, DOBSON_A, Duration.ofHours(-26));
        Reserva reciente = guardada(EstadoReserva.CONFIRMADA, DOBSON_B, Duration.ofHours(-24));

        servicio.ejecutar();

        assertThat(salida).contains("Reserva " + vencida.getId() + " cerrada automáticamente, sin horas ni inasistencia");
        assertThat(salida.getOut()).doesNotContain("Reserva " + reciente.getId() + " cerrada automáticamente");
        assertThat(enLaBase(reciente).getEstado()).isEqualTo(EstadoReserva.CONFIRMADA);
    }

    /** La pasada llega al cierre automático y a las noches, con el ahora del reloj. */
    @Test
    void unaPasadaInvocaElCierreYLasNochesConElAhoraDelReloj() {
        reloj.poner(AHORA.plus(Duration.ofHours(3)));

        servicio.ejecutar();

        verify(cierre).cerrarAutomaticamente(AHORA.plus(Duration.ofHours(3)));
        verify(noches).evaluarNochesProximas();
        verify(noches).finalizarNochesTerminadas();
    }

    /** Una reserva que el fake no reasignó no se evalúa: su equipo no está operativo (proceso B, paso 1). */
    @Test
    void conElEquipoFueraDeServicioNoSeEvaluaLaReserva() {
        Reserva reserva = guardada(EstadoReserva.CONFIRMADA, DOBSON_A, Duration.ofHours(20));
        doReturn(equipoFueraDeServicio(DOBSON_A)).when(equipamiento).obtenerEquipo(DOBSON_A);

        servicio.ejecutar();

        verify(reasignacion).procesarEquipoNoOperativo(DOBSON_A);
        verifyNoInteractions(evaluador);
        assertThat(enLaBase(reserva).getEstado()).isEqualTo(EstadoReserva.CONFIRMADA);
    }
}
