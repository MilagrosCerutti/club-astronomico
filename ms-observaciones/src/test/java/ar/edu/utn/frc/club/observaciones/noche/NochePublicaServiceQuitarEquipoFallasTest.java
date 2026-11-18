package ar.edu.utn.frc.club.observaciones.noche;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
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

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import ar.edu.utn.frc.club.commons.tiempo.FranjaHoraria;
import ar.edu.utn.frc.club.observaciones.aviso.AvisoService;
import ar.edu.utn.frc.club.observaciones.cliente.equipamiento.EquipamientoClient;
import ar.edu.utn.frc.club.observaciones.cliente.equipamiento.EstadoEquipo;
import ar.edu.utn.frc.club.observaciones.factibilidad.EvaluadorFactibilidad;

/**
 * Lo que la base no permite provocar: que la noche cambie entre la consulta y el bloqueo, y que falle una sola
 * (0028-noches-r19-r20.md, puntos 2 y 11).
 */
@ExtendWith({ MockitoExtension.class, OutputCaptureExtension.class })
class NochePublicaServiceQuitarEquipoFallasTest {

    private static final Instant AHORA = Instant.parse("2026-11-20T23:00:00Z");
    private static final Long ROTO = 1L;
    private static final FranjaHoraria FUTURA = new FranjaHoraria(AHORA.plus(Duration.ofDays(2)),
            AHORA.plus(Duration.ofDays(2)).plus(Duration.ofHours(3)));
    private static final EquipoAsignado EQUIPO_ROTO = new EquipoAsignado(ROTO, "instructor-1", "Instructor Uno");
    private static final EquipoAsignado OTRO_EQUIPO = new EquipoAsignado(2L, "instructor-2", "Instructor Dos");

    @Mock
    private NochePublicaRepository repositorio;

    @Mock
    private InscripcionRepository inscripciones;

    @Mock
    private AvisoService avisos;

    @Mock
    private EquipamientoClient equipamiento;

    @Mock
    private PlatformTransactionManager transacciones;

    private NochePublicaService servicio() {
        return new NochePublicaServiceImpl(repositorio, inscripciones, avisos, equipamiento, mock(EvaluadorFactibilidad.class),
                new NochesProperties(48, 8, 24), NochesDePrueba.sitioPorDefecto(), new TransactionTemplate(transacciones), Clock.fixed(AHORA, ZoneOffset.UTC));
    }

    private static NochePublica noche(EstadoNoche estado) {
        return NochesDePrueba.enEstado(estado, FUTURA, List.of(EQUIPO_ROTO, OTRO_EQUIPO), 8);
    }

    /** Cada noche en su transacción. La excepción sale al final, para que ms-equipamiento reintente. */
    @Test
    void siFallaUnaNocheLaOtraSeProcesaYAlFinalLanza(CapturedOutput salida) {
        NochePublica sigue = noche(EstadoNoche.PROGRAMADA);
        when(repositorio.idsSinTerminarConEquipo(ROTO, EstadoNoche.PROGRAMADA, AHORA)).thenReturn(List.of(1L, 2L));
        when(repositorio.buscarBloqueada(1L)).thenThrow(new IllegalStateException("se cayó la base"));
        when(repositorio.buscarBloqueada(2L)).thenReturn(Optional.of(sigue));

        assertThatThrownBy(() -> servicio().quitarEquipo(ROTO))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("equipo 1");

        assertThat(sigue.getEquipos()).containsExactly(OTRO_EQUIPO);
        verify(transacciones).rollback(any());
        verify(transacciones).commit(any());
        assertThat(salida).contains("No se pudo quitar el equipo 1 de la noche 1");
    }

    /** 0028-noches-r19-r20.md, punto 11: la excepción de quitarEquipo no corta la revisión, y la pasada siguiente lo reintenta. */
    @Test
    void siFallaQuitarUnEquipoDuranteLaRevisionSeRevisaElSiguiente(CapturedOutput salida) {
        when(repositorio.findByEstadoAndFinAfterOrderByIdAsc(EstadoNoche.PROGRAMADA, AHORA))
                .thenReturn(List.of(noche(EstadoNoche.PROGRAMADA)));
        when(equipamiento.obtenerEquipo(ROTO)).thenReturn(NochesDePrueba.equipo(ROTO, EstadoEquipo.FUERA_DE_SERVICIO, 20.0));
        when(equipamiento.obtenerEquipo(2L)).thenReturn(NochesDePrueba.equipo(2L, EstadoEquipo.OPERATIVO, 20.0));
        when(repositorio.idsSinTerminarConEquipo(ROTO, EstadoNoche.PROGRAMADA, AHORA)).thenReturn(List.of(1L));
        when(repositorio.buscarBloqueada(1L)).thenThrow(new IllegalStateException("se cayó la base"));

        assertThatCode(() -> servicio().evaluarNochesProximas()).doesNotThrowAnyException();

        verify(equipamiento).obtenerEquipo(2L);
        assertThat(lineaCon(salida, "No se terminó de quitar el equipo 1")).contains("WARN")
                .contains("No se terminó de quitar el equipo 1 de sus noches: las que ya se guardaron quedan así, "
                        + "y las demás se vuelven a revisar en las pasadas siguientes");
        assertThat(salida).contains("se cayó la base")
                .contains("No se pudo quitar el equipo 1 de todas sus noches")
                .doesNotContain("quedan como estaban");
    }

    /** 0028-noches-r19-r20.md, punto 4: si ms-equipamiento no responde por un equipo, no se toca ninguna de sus noches. */
    @Test
    void siNoSePuedeConsultarUnEquipoSusNochesQuedanComoEstabanYSeRevisaElSiguiente(CapturedOutput salida) {
        when(repositorio.findByEstadoAndFinAfterOrderByIdAsc(EstadoNoche.PROGRAMADA, AHORA))
                .thenReturn(List.of(noche(EstadoNoche.PROGRAMADA)));
        when(equipamiento.obtenerEquipo(ROTO)).thenThrow(new IllegalStateException("ms-equipamiento no responde"));
        when(equipamiento.obtenerEquipo(2L)).thenReturn(NochesDePrueba.equipo(2L, EstadoEquipo.OPERATIVO, 20.0));

        assertThatCode(() -> servicio().evaluarNochesProximas()).doesNotThrowAnyException();

        verify(equipamiento).obtenerEquipo(2L);
        verify(repositorio, never()).idsSinTerminarConEquipo(any(), any(), any());
        assertThat(lineaCon(salida, "No se pudo revisar el equipo 1")).contains("WARN")
                .contains("No se pudo revisar el equipo 1: sus noches quedan como estaban en esta pasada");
        assertThat(salida).contains("ms-equipamiento no responde")
                .doesNotContain("No se terminó de quitar el equipo");
    }

    private static String lineaCon(CapturedOutput salida, String texto) {
        return salida.getOut().lines().filter(linea -> linea.contains(texto)).findFirst().orElseThrow();
    }

    /** Sin esto, NochePublica.quitarEquipo respondería el 409 de 0024-noches-crear.md, punto 10. */
    @Test
    void siPasoACharlaEntreLaConsultaYElBloqueoNoLanzaNiAvisa() {
        NochePublica enCharla = noche(EstadoNoche.CHARLA);
        when(repositorio.idsSinTerminarConEquipo(ROTO, EstadoNoche.PROGRAMADA, AHORA)).thenReturn(List.of(1L));
        when(repositorio.buscarBloqueada(1L)).thenReturn(Optional.of(enCharla));

        assertThatCode(() -> servicio().quitarEquipo(ROTO)).doesNotThrowAnyException();

        assertThat(enCharla.getEquipos()).containsExactly(EQUIPO_ROTO, OTRO_EQUIPO);
        assertThat(enCharla.getCupo()).isEqualTo(16);
        verifyNoInteractions(avisos);
    }
}
