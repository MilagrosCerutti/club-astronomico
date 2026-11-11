package ar.edu.utn.frc.club.observaciones.reasignacion;

import static ar.edu.utn.frc.club.observaciones.reasignacion.ReasignacionDePrueba.AHORA;
import static ar.edu.utn.frc.club.observaciones.reasignacion.ReasignacionDePrueba.DOBSON_A_ROTO;
import static ar.edu.utn.frc.club.observaciones.reasignacion.ReasignacionDePrueba.DOBSON_B;
import static ar.edu.utn.frc.club.observaciones.reasignacion.ReasignacionDePrueba.DOBSON_B_ID;
import static ar.edu.utn.frc.club.observaciones.reasignacion.ReasignacionDePrueba.ROTO;
import static ar.edu.utn.frc.club.observaciones.reasignacion.ReasignacionDePrueba.SOCIO;
import static ar.edu.utn.frc.club.observaciones.reasignacion.ReasignacionDePrueba.TURNO;
import static ar.edu.utn.frc.club.observaciones.reasignacion.ReasignacionDePrueba.enEstado;
import static ar.edu.utn.frc.club.observaciones.reasignacion.ReasignacionDePrueba.habilitado;
import static ar.edu.utn.frc.club.observaciones.reasignacion.ReasignacionDePrueba.turnoSiguiente;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNoException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.ZoneOffset;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.NoSuchBeanDefinitionException;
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

import ar.edu.utn.frc.club.commons.error.ServicioNoDisponibleException;
import ar.edu.utn.frc.club.observaciones.PostgresDePrueba;
import ar.edu.utn.frc.club.observaciones.aviso.Aviso;
import ar.edu.utn.frc.club.observaciones.cliente.equipamiento.Aptitud;
import ar.edu.utn.frc.club.observaciones.cliente.equipamiento.EquipamientoClient;
import ar.edu.utn.frc.club.observaciones.cliente.equipamiento.TipoEquipo;
import ar.edu.utn.frc.club.observaciones.cliente.socios.SociosClient;
import ar.edu.utn.frc.club.observaciones.cliente.socios.TipoHabilitacion;
import ar.edu.utn.frc.club.observaciones.noche.NocheConsultas;
import ar.edu.utn.frc.club.observaciones.noche.NochePublicaService;
import ar.edu.utn.frc.club.observaciones.reserva.EstadoReserva;
import ar.edu.utn.frc.club.observaciones.reserva.MotivoCancelacion;
import ar.edu.utn.frc.club.observaciones.reserva.Reserva;
import ar.edu.utn.frc.club.observaciones.reserva.ReservaComandos;
import ar.edu.utn.frc.club.observaciones.reserva.ReservaRepository;

/**
 * Lo que Mockito no puede probar: las transacciones reales contra PostgreSQL. El test no abre ninguna transacción, y lo
 * que verifica lo vuelve a leer de la base. Son reales el servicio, el selector, el catálogo (M42 es el objeto 6),
 * AvisoService y las consultas. Los clientes y las noches son mocks: los fakes nunca tienen un equipo roto ni una noche.
 */
@SpringBootTest(properties = "reevaluacion.cron=-")
@ActiveProfiles("fake")
@ExtendWith(OutputCaptureExtension.class)
@Import({ PostgresDePrueba.class, ReasignacionPersistenciaTest.RelojFijo.class })
class ReasignacionPersistenciaTest {

    @TestConfiguration(proxyBeanMethods = false)
    static class RelojFijo {

        @Bean
        @Primary
        Clock relojFijo() {
            return Clock.fixed(AHORA, ZoneOffset.UTC);
        }
    }

    @Autowired
    private ReasignacionService servicio;

    @Autowired
    private ReservaRepository repositorio;

    @MockitoBean
    private EquipamientoClient equipamiento;
    @MockitoBean
    private SociosClient socios;
    @MockitoBean
    private NocheConsultas noches;
    @MockitoBean
    private NochePublicaService nochesPublicas;
    @MockitoSpyBean
    private ReservaComandos comandos;

    @BeforeEach
    void elDobsonAEstaRotoYElBEsElEquivalente() {
        when(equipamiento.obtenerEquipo(ROTO)).thenReturn(DOBSON_A_ROTO);
        when(equipamiento.buscarOperativos(TipoEquipo.TELESCOPIO, Aptitud.CIELO_PROFUNDO)).thenReturn(List.of(DOBSON_B));
        when(socios.consultarElegibilidad(SOCIO, TipoHabilitacion.BASICA)).thenReturn(habilitado());
    }

    @AfterEach
    void limpiar() {
        repositorio.deleteAll();
    }

    private Long guardada(EstadoReserva estado) {
        return repositorio.save(enEstado(estado)).getId();
    }

    private Reserva leida(Long id) {
        return repositorio.findById(id).orElseThrow();
    }

    @Test
    void conEquivalenteQuedaGuardadaEnElEquipoNuevoConElEstadoAnteriorYElAviso() {
        Long id = guardada(EstadoReserva.CONDICIONAL);

        servicio.procesarEquipoNoOperativo(ROTO);

        Reserva reserva = leida(id);
        assertThat(reserva.getEstado()).isEqualTo(EstadoReserva.CONDICIONAL);
        assertThat(reserva.getEquipoId()).isEqualTo(DOBSON_B_ID);
        assertThat(reserva.getUltimoAviso().mensaje()).isEqualTo("Tu reserva se reasignó al equipo Dobson 200 mm B");
        assertThat(reserva.getUltimoAviso().fecha()).isEqualTo(AHORA);
    }

    /** Decisión 0008, punto 5: pasarAReacomodo y cancelar en la misma transacción, y el aviso con ellos. */
    @Test
    void sinEquivalenteQuedaCanceladaConElMotivoYElAviso() {
        Long id = guardada(EstadoReserva.CONFIRMADA);
        when(equipamiento.buscarOperativos(any(), any())).thenReturn(List.of());

        servicio.procesarEquipoNoOperativo(ROTO);

        Reserva reserva = leida(id);
        assertThat(reserva.getEstado()).isEqualTo(EstadoReserva.CANCELADA);
        assertThat(reserva.getMotivoCancelacion()).isEqualTo(MotivoCancelacion.EQUIPO_NO_DISPONIBLE);
        assertThat(reserva.getEquipoId()).isEqualTo(ROTO);
        assertThat(reserva.getUltimoAviso().mensaje()).isEqualTo(ReasignacionServiceImpl.AVISO_CANCELADA);
    }

    /** El caso que el fake no permite, de punta a punta: sin otro equivalente, se cancela. */
    @Test
    void siElUnicoEquivalenteEstaEnUnaNocheSeCancela() {
        Long id = guardada(EstadoReserva.CONFIRMADA);
        when(noches.equipoComprometido(DOBSON_B_ID, TURNO)).thenReturn(true);

        servicio.procesarEquipoNoOperativo(ROTO);

        assertThat(leida(id).getEstado()).isEqualTo(EstadoReserva.CANCELADA);
    }

    /** R17 con una reserva real del equivalente en la misma franja. */
    @Test
    void siElEquivalenteTieneOtraReservaEnEsaFranjaSeCancela() {
        Long id = guardada(EstadoReserva.CONFIRMADA);
        repositorio.save(enEstado(EstadoReserva.CONFIRMADA, DOBSON_B_ID, TURNO));

        servicio.procesarEquipoNoOperativo(ROTO);

        assertThat(leida(id).getEstado()).isEqualTo(EstadoReserva.CANCELADA);
    }

    /** Dominio §8: ms-socios caído. Queda pendiente y guardada; al reintentar vuelve al estado que tenía. */
    @Test
    void siMsSociosNoRespondeQuedaPendienteYReintentarLaResuelve() {
        Long id = guardada(EstadoReserva.CONDICIONAL);
        when(socios.consultarElegibilidad(any(), any()))
                .thenThrow(new ServicioNoDisponibleException("ms-socios no está disponible", null));

        servicio.procesarEquipoNoOperativo(ROTO);

        Reserva pendiente = leida(id);
        assertThat(pendiente.getEstado()).isEqualTo(EstadoReserva.REACOMODO_PENDIENTE);
        assertThat(pendiente.getEstadoAnterior()).isEqualTo(EstadoReserva.CONDICIONAL);
        assertThat(pendiente.getEquipoId()).isEqualTo(ROTO);
        assertThat(pendiente.getUltimoAviso()).isNull();

        reset(socios);
        when(socios.consultarElegibilidad(SOCIO, TipoHabilitacion.BASICA)).thenReturn(habilitado());
        servicio.reintentar(pendiente);

        assertThat(leida(id).getEstado()).isEqualTo(EstadoReserva.CONDICIONAL);
        assertThat(leida(id).getEquipoId()).isEqualTo(DOBSON_B_ID);
    }

    @Test
    void siFaltaElBeanDeNochesQuedaPendiente() {
        Long id = guardada(EstadoReserva.CONFIRMADA);
        when(noches.equipoComprometido(any(), any())).thenThrow(new NoSuchBeanDefinitionException(NocheConsultas.class));

        servicio.procesarEquipoNoOperativo(ROTO);

        assertThat(leida(id).getEstado()).isEqualTo(EstadoReserva.REACOMODO_PENDIENTE);
    }

    /** A.3: repetir es seguro. La segunda vuelta no encuentra nada en este equipo, y no cambia lo que ya estaba. */
    @Test
    void repetirElEventoNoVuelveAProcesarNiAAvisar() {
        Long id = guardada(EstadoReserva.CONFIRMADA);

        servicio.procesarEquipoNoOperativo(ROTO);
        servicio.procesarEquipoNoOperativo(ROTO);

        assertThat(leida(id).getEquipoId()).isEqualTo(DOBSON_B_ID);
        verify(comandos, times(1)).guardar(any());
        verify(equipamiento, times(1)).buscarOperativos(any(), any());
    }

    /** Lo ya procesado queda guardado, y el evento se puede repetir (decisión 0018, punto 9). */
    @Test
    void siFallaQuitarEquipoLasReservasYaProcesadasQuedanGuardadas() {
        Long id = guardada(EstadoReserva.CONFIRMADA);
        doThrow(new IllegalStateException("falla simulada de quitarEquipo")).when(nochesPublicas).quitarEquipo(ROTO);

        assertThatThrownBy(() -> servicio.procesarEquipoNoOperativo(ROTO)).hasMessage("falla simulada de quitarEquipo");

        assertThat(leida(id).getEquipoId()).isEqualTo(DOBSON_B_ID);
        assertThat(leida(id).getEstado()).isEqualTo(EstadoReserva.CONFIRMADA);
    }

    /** Dominio §8: cada reserva en su propia transacción. El aviso y el pase a reacomodo de la que falla se deshacen. */
    @Test
    void siFallaElGuardadoDeUnaSeDeshaceEsaYLaOtraQuedaGuardada() {
        Long falla = guardada(EstadoReserva.CONFIRMADA);
        Long otra = repositorio.save(enEstado(EstadoReserva.CONFIRMADA, turnoSiguiente(TURNO))).getId();
        doThrow(new IllegalStateException("Se cayó la base")).when(comandos)
                .guardar(argThat(reserva -> falla.equals(reserva.getId())));

        assertThatThrownBy(() -> servicio.procesarEquipoNoOperativo(ROTO)).isInstanceOf(IllegalStateException.class);

        Reserva sinCambios = leida(falla);
        assertThat(sinCambios.getEstado()).isEqualTo(EstadoReserva.CONFIRMADA);
        assertThat(sinCambios.getEquipoId()).isEqualTo(ROTO);
        assertThat(sinCambios.getUltimoAviso()).isNull();
        assertThat(leida(otra).getEquipoId()).isEqualTo(DOBSON_B_ID);
        verify(nochesPublicas).quitarEquipo(ROTO);
    }

    /** Punto 6: el socio cancela mientras se consulta. La relectura lo ve, y no se pisa. */
    @Test
    void unaCancelacionMientrasSeConsultaNoSePisa() {
        Long id = guardada(EstadoReserva.CONFIRMADA);
        doAnswer(invocacion -> {
            Reserva reserva = leida(id);
            reserva.cancelar(MotivoCancelacion.SOCIO);
            repositorio.save(reserva);
            return List.of(DOBSON_B);
        }).when(equipamiento).buscarOperativos(any(), any());

        servicio.procesarEquipoNoOperativo(ROTO);

        Reserva reserva = leida(id);
        assertThat(reserva.getEstado()).isEqualTo(EstadoReserva.CANCELADA);
        assertThat(reserva.getMotivoCancelacion()).isEqualTo(MotivoCancelacion.SOCIO);
        assertThat(reserva.getEquipoId()).isEqualTo(ROTO);
        assertThat(reserva.getUltimoAviso()).isNull();
    }

    // --- Dos corridas sobre la misma reserva (decisión 0027) ---------------------------------------

    /**
     * Antes del primer guardado, en otro hilo y con su propia transacción, corre lo que se le pida y espera a que
     * confirme. Así la otra corrida confirma entre la relectura de aplicar y el flush, que es la ventana de la carrera.
     * Los guardados que vienen después (incluidos los de la otra corrida) no hacen nada extra.
     */
    private AtomicReference<Throwable> otraCorridaAntesDelPrimerGuardado(Runnable otraCorrida) {
        AtomicBoolean primera = new AtomicBoolean(true);
        AtomicReference<Throwable> falloDeLaOtra = new AtomicReference<>();
        doAnswer(invocacion -> {
            if (primera.compareAndSet(true, false)) {
                Thread hilo = new Thread(otraCorrida);
                hilo.setUncaughtExceptionHandler((h, e) -> falloDeLaOtra.set(e));
                hilo.start();
                hilo.join();
            }
            return invocacion.callRealMethod();
        }).when(comandos).guardar(any());
        return falloDeLaOtra;
    }

    private static long lineasDeAviso(CapturedOutput salida, Long reservaId) {
        return salida.getOut().lines().filter(linea -> linea.contains("sobre la reserva " + reservaId + ":")).count();
    }

    /**
     * El caso del documento 08, sección 17, con dos corridas reales: la reevaluación y el evento procesan el mismo
     * equipo a la vez. Gana la que confirma primero, y la otra choca por @Version, relee, ve la reserva en el Dobson B y
     * termina sin excepción (el evento respondería 202). Queda una sola línea de aviso: la del aviso que se guardó.
     */
    @Test
    void dosCorridasALaVezGanaUnaYLaOtraTerminaSinFalla(CapturedOutput salida) {
        Long id = guardada(EstadoReserva.CONFIRMADA);
        AtomicReference<Throwable> falloDeLaOtra =
                otraCorridaAntesDelPrimerGuardado(() -> servicio.procesarEquipoNoOperativo(ROTO));

        assertThatNoException().isThrownBy(() -> servicio.procesarEquipoNoOperativo(ROTO));

        assertThat(falloDeLaOtra.get()).isNull();
        Reserva reserva = leida(id);
        assertThat(reserva.getEstado()).isEqualTo(EstadoReserva.CONFIRMADA);
        assertThat(reserva.getEquipoId()).isEqualTo(DOBSON_B_ID);
        assertThat(reserva.getUltimoAviso().mensaje()).isEqualTo("Tu reserva se reasignó al equipo Dobson 200 mm B");
        assertThat(lineasDeAviso(salida, id)).isEqualTo(1);
        assertThat(salida.getOut()).contains("La reserva " + id + " ya la resolvió otra corrida");
    }

    /**
     * Lo que cambió la reserva no la resolvió: sigue CONFIRMADA en el equipo roto. El flush choca antes del aviso, así
     * que no hay aviso ni línea en el log, y sale la excepción para que ms-equipamiento reintente (0018, punto 9).
     */
    @Test
    void siOtroCambioLaDejaEnElEquipoRotoSigueSiendoUnaFallaYNoQuedaLineaDeAviso(CapturedOutput salida) {
        Long id = guardada(EstadoReserva.CONFIRMADA);
        otraCorridaAntesDelPrimerGuardado(() -> {
            Reserva otra = leida(id);
            otra.registrarAviso(new Aviso("Otro cambio de la reserva", AHORA));
            repositorio.save(otra);
        });

        assertThatThrownBy(() -> servicio.procesarEquipoNoOperativo(ROTO)).isInstanceOf(IllegalStateException.class);

        Reserva reserva = leida(id);
        assertThat(reserva.getEquipoId()).isEqualTo(ROTO);
        assertThat(reserva.getEstado()).isEqualTo(EstadoReserva.CONFIRMADA);
        assertThat(reserva.getUltimoAviso().mensaje()).isEqualTo("Otro cambio de la reserva");
        assertThat(lineasDeAviso(salida, id)).isZero();
        verify(nochesPublicas).quitarEquipo(ROTO);
    }
}
