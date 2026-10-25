package ar.edu.utn.frc.club.equipamiento.danio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import ar.edu.utn.frc.club.commons.error.RecursoNoEncontradoException;
import ar.edu.utn.frc.club.equipamiento.Tokens;
import ar.edu.utn.frc.club.equipamiento.danio.dto.DanioRegistradoDTO;
import ar.edu.utn.frc.club.equipamiento.equipo.Aptitud;
import ar.edu.utn.frc.club.equipamiento.equipo.EstadoEquipo;
import ar.edu.utn.frc.club.equipamiento.equipo.Equipo;
import ar.edu.utn.frc.club.equipamiento.equipo.EquipoService;
import ar.edu.utn.frc.club.equipamiento.equipo.TipoEquipo;
import ar.edu.utn.frc.club.equipamiento.equipo.TipoHabilitacion;
import ar.edu.utn.frc.club.equipamiento.evento.EventoService;

@ExtendWith(MockitoExtension.class)
class DanioServiceTest {

    private static final Instant AHORA = Instant.parse("2026-10-30T23:40:00Z");

    @Mock
    private EquipoService equipos;

    @Mock
    private RegistroDanioRepository danios;

    @Mock
    private EventoService eventos;

    private DanioService servicio;

    @BeforeEach
    void crearServicio() {
        servicio = new DanioService(equipos, danios, eventos, Clock.fixed(AHORA, ZoneOffset.UTC));
    }

    @Test
    void reportarDejaElEquipoFueraDeServicioYGuardaQuienYCuando() {
        Equipo dobson = new Equipo("Dobson 200 mm A", TipoEquipo.TELESCOPIO, Aptitud.CIELO_PROFUNDO,
                TipoHabilitacion.BASICA, 20, 40);
        when(equipos.buscarEquipo(3L)).thenReturn(dobson);
        when(danios.save(any(RegistroDanio.class))).thenAnswer(invocacion -> invocacion.getArgument(0));

        DanioRegistradoDTO respuesta = servicio.reportarPorInstructor(3L, Tokens.INSTRUCTOR, "Espejo rayado");

        ArgumentCaptor<RegistroDanio> guardado = ArgumentCaptor.forClass(RegistroDanio.class);
        verify(danios).save(guardado.capture());
        assertThat(guardado.getValue().getReportadoPor()).isEqualTo(Tokens.INSTRUCTOR);
        assertThat(guardado.getValue().getDescripcion()).isEqualTo("Espejo rayado");
        assertThat(guardado.getValue().getReservaId()).isNull();
        assertThat(guardado.getValue().getFecha()).isEqualTo(AHORA);
        assertThat(respuesta.estado()).isEqualTo(EstadoEquipo.FUERA_DE_SERVICIO);
    }

    @Test
    void reportarSobreUnEquipoInexistenteEs404YNoGuardaNada() {
        when(equipos.buscarEquipo(99L)).thenThrow(
                new RecursoNoEncontradoException("EQUIPO_NO_ENCONTRADO", "No existe el equipo 99"));

        assertThatThrownBy(() -> servicio.reportarPorInstructor(99L, Tokens.INSTRUCTOR, "x"))
                .isInstanceOf(RecursoNoEncontradoException.class);
        verify(danios, never()).save(any());
    }

    @Test
    void listarDeUnEquipoInexistenteEs404() {
        when(equipos.buscarEquipo(99L)).thenThrow(
                new RecursoNoEncontradoException("EQUIPO_NO_ENCONTRADO", "No existe el equipo 99"));

        assertThatThrownBy(() -> servicio.listar(99L)).isInstanceOf(RecursoNoEncontradoException.class);
    }
}
