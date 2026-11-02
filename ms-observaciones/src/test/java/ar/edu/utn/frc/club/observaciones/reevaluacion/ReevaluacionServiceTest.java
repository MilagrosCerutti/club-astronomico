package ar.edu.utn.frc.club.observaciones.reevaluacion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

import ar.edu.utn.frc.club.commons.error.ServicioNoDisponibleException;
import ar.edu.utn.frc.club.observaciones.cliente.equipamiento.Aptitud;
import ar.edu.utn.frc.club.observaciones.cliente.equipamiento.EquipamientoClient;
import ar.edu.utn.frc.club.observaciones.cliente.equipamiento.Equipo;
import ar.edu.utn.frc.club.observaciones.cliente.equipamiento.EstadoEquipo;
import ar.edu.utn.frc.club.observaciones.cliente.equipamiento.TipoEquipo;
import ar.edu.utn.frc.club.observaciones.cliente.socios.TipoHabilitacion;
import ar.edu.utn.frc.club.observaciones.reasignacion.ReasignacionService;
import ar.edu.utn.frc.club.observaciones.reserva.ReservaConsultas;
import ar.edu.utn.frc.club.observaciones.reserva.ReservasDePrueba;

/** La orquestación de una pasada: una consulta por equipo, el orden, y que un error no corte a las demás. */
@ExtendWith({ MockitoExtension.class, OutputCaptureExtension.class })
class ReevaluacionServiceTest {

    private static final Instant AHORA = ReservasDePrueba.AHORA;

    @Mock
    private ReservaConsultas consultas;
    @Mock
    private EquipamientoClient equipamiento;
    @Mock
    private ReevaluadorReserva reevaluador;
    @Mock
    private ReasignacionService reasignacion;
    @Captor
    private ArgumentCaptor<Map<Long, Equipo>> operativos;

    private ReevaluacionService servicio;

    @BeforeEach
    void crearServicio() {
        servicio = new ReevaluacionService(consultas, equipamiento, reevaluador, reasignacion);
    }

    private static Equipo equipo(Long id, EstadoEquipo estado) {
        return new Equipo(id, "Equipo " + id, TipoEquipo.TELESCOPIO, estado, Aptitud.AMBAS, TipoHabilitacion.BASICA, 20.0, 0.0, 40.0);
    }

    private static ServicioNoDisponibleException caido() {
        return new ServicioNoDisponibleException("ms-equipamiento no está disponible", new RuntimeException());
    }

    private void hay(List<Long> equipos, List<Long> reservas) {
        when(consultas.equiposConReservasFuturas(AHORA)).thenReturn(equipos);
        when(consultas.futurasActivas(AHORA)).thenReturn(reservas);
    }

    @Test
    void cadaReservaSeReevaluaConLosEquiposOperativosYElMismoAhora() {
        hay(List.of(3L), List.of(10L, 11L));
        Equipo operativo = equipo(3L, EstadoEquipo.OPERATIVO);
        when(equipamiento.obtenerEquipo(3L)).thenReturn(operativo);

        servicio.reevaluarReservasFuturas(AHORA);

        verify(reevaluador).reevaluar(10L, Map.of(3L, operativo), AHORA);
        verify(reevaluador).reevaluar(11L, Map.of(3L, operativo), AHORA);
        verify(reasignacion, never()).procesarEquipoNoOperativo(any());
    }

    /** consultas devuelve cada equipo una sola vez: dos reservas del mismo equipo hacen una sola llamada remota. */
    @Test
    void consultaUnaSolaVezPorEquipo() {
        hay(List.of(3L, 4L), List.of(10L, 11L, 12L));
        when(equipamiento.obtenerEquipo(3L)).thenReturn(equipo(3L, EstadoEquipo.OPERATIVO));
        when(equipamiento.obtenerEquipo(4L)).thenReturn(equipo(4L, EstadoEquipo.OPERATIVO));

        servicio.reevaluarReservasFuturas(AHORA);

        verify(equipamiento, times(1)).obtenerEquipo(3L);
        verify(equipamiento, times(1)).obtenerEquipo(4L);
    }

    /** Red de seguridad del proceso C: tanto FUERA_DE_SERVICIO como EN_MANTENIMIENTO. */
    @Test
    void unEquipoNoOperativoDisparaLaReasignacionYNoQuedaEntreLosOperativos() {
        hay(List.of(3L, 4L), List.of(10L));
        when(equipamiento.obtenerEquipo(3L)).thenReturn(equipo(3L, EstadoEquipo.FUERA_DE_SERVICIO));
        when(equipamiento.obtenerEquipo(4L)).thenReturn(equipo(4L, EstadoEquipo.EN_MANTENIMIENTO));

        servicio.reevaluarReservasFuturas(AHORA);

        verify(reasignacion).procesarEquipoNoOperativo(3L);
        verify(reasignacion).procesarEquipoNoOperativo(4L);
        verify(reevaluador).reevaluar(eq(10L), operativos.capture(), eq(AHORA));
        assertThat(operativos.getValue()).isEmpty();
    }

    /** Las reservas se listan después de reasignar, para reevaluarlas como quedaron. */
    @Test
    void primeroLaReasignacionYDespuesLasReservas() {
        hay(List.of(3L), List.of(10L));
        when(equipamiento.obtenerEquipo(3L)).thenReturn(equipo(3L, EstadoEquipo.FUERA_DE_SERVICIO));

        servicio.reevaluarReservasFuturas(AHORA);

        InOrder orden = inOrder(reasignacion, consultas, reevaluador);
        orden.verify(reasignacion).procesarEquipoNoOperativo(3L);
        orden.verify(consultas).futurasActivas(AHORA);
        orden.verify(reevaluador).reevaluar(eq(10L), any(), eq(AHORA));
    }

    /** Dominio §8: se sigue con el último estado conocido, sin reasignar, y la tarea sigue con los demás. */
    @Test
    void siMsEquipamientoNoRespondePorUnEquipoNoReasignaYSigueConLosDemas(CapturedOutput salida) {
        hay(List.of(3L, 4L), List.of(10L));
        Equipo otro = equipo(4L, EstadoEquipo.OPERATIVO);
        when(equipamiento.obtenerEquipo(3L)).thenThrow(caido());
        when(equipamiento.obtenerEquipo(4L)).thenReturn(otro);

        servicio.reevaluarReservasFuturas(AHORA);

        verify(reasignacion, never()).procesarEquipoNoOperativo(any());
        verify(reevaluador).reevaluar(10L, Map.of(4L, otro), AHORA);
        assertThat(salida).contains("No se pudo revisar el equipo 3");
    }

    @Test
    void unaFallaDeLaReasignacionNoCortaLaPasada(CapturedOutput salida) {
        hay(List.of(3L, 4L), List.of(10L));
        Equipo otro = equipo(4L, EstadoEquipo.OPERATIVO);
        when(equipamiento.obtenerEquipo(3L)).thenReturn(equipo(3L, EstadoEquipo.FUERA_DE_SERVICIO));
        when(equipamiento.obtenerEquipo(4L)).thenReturn(otro);
        doThrow(new IllegalStateException("Falla de prueba")).when(reasignacion).procesarEquipoNoOperativo(3L);

        servicio.reevaluarReservasFuturas(AHORA);

        verify(reevaluador).reevaluar(10L, Map.of(4L, otro), AHORA);
        assertThat(salida).contains("No se pudo revisar el equipo 3");
    }

    /** Un error en una reserva no puede cortar toda la pasada, y queda en el log. */
    @Test
    void unErrorEnUnaReservaNoCortaLasDemas(CapturedOutput salida) {
        hay(List.of(), List.of(10L, 11L, 12L));
        doThrow(new IllegalStateException("Falla de prueba")).when(reevaluador).reevaluar(eq(11L), any(), any());

        servicio.reevaluarReservasFuturas(AHORA);

        verify(reevaluador).reevaluar(eq(10L), any(), eq(AHORA));
        verify(reevaluador).reevaluar(eq(12L), any(), eq(AHORA));
        assertThat(salida).contains("La reserva 11 queda como estaba").contains("Falla de prueba");
    }

    @Test
    void sinReservasFuturasNoLlamaANadie() {
        hay(List.of(), List.of());

        servicio.reevaluarReservasFuturas(AHORA);

        verify(equipamiento, never()).obtenerEquipo(any());
        verify(reevaluador, never()).reevaluar(any(), any(), any());
    }
}
