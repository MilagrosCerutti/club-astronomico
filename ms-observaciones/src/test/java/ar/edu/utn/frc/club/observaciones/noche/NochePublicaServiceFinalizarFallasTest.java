package ar.edu.utn.frc.club.observaciones.noche;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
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
import ar.edu.utn.frc.club.observaciones.factibilidad.EvaluadorFactibilidad;

/**
 * Lo que la base no permite provocar: que la noche cambie entre la consulta y el bloqueo, y que falle una sola
 * (0028-noches-r19-r20.md, puntos 2 y 11).
 */
@ExtendWith({ MockitoExtension.class, OutputCaptureExtension.class })
class NochePublicaServiceFinalizarFallasTest {

    private static final Instant AHORA = Instant.parse("2026-11-20T23:00:00Z");
    private static final FranjaHoraria TERMINADA = new FranjaHoraria(AHORA.minus(Duration.ofHours(4)),
            AHORA.minus(Duration.ofHours(1)));

    @Mock
    private NochePublicaRepository repositorio;

    @Mock
    private PlatformTransactionManager transacciones;

    private NochePublicaService servicio() {
        return new NochePublicaServiceImpl(repositorio, mock(InscripcionRepository.class), mock(AvisoService.class),
                mock(EquipamientoClient.class), mock(EvaluadorFactibilidad.class), new NochesProperties(48, 8, 24), NochesDePrueba.sitioPorDefecto(),
                new TransactionTemplate(transacciones),
                Clock.fixed(AHORA, ZoneOffset.UTC));
    }

    private static NochePublica noche(EstadoNoche estado) {
        return NochesDePrueba.enEstado(estado, TERMINADA,
                List.of(new EquipoAsignado(1L, "instructor-1", "Instructor Uno")), 8);
    }

    @Test
    void siYaQuedoFinalizadaEntreLaConsultaYElBloqueoNoLanza() {
        NochePublica yaFinalizada = noche(EstadoNoche.FINALIZADA);
        when(repositorio.idsTerminadas(anyCollection(), eq(AHORA))).thenReturn(List.of(1L));
        when(repositorio.buscarBloqueada(1L)).thenReturn(Optional.of(yaFinalizada));

        assertThatCode(() -> servicio().finalizarNochesTerminadas()).doesNotThrowAnyException();

        assertThat(yaFinalizada.getEstado()).isEqualTo(EstadoNoche.FINALIZADA);
    }

    /** Cada noche en su transacción: la que falla hace rollback, la otra confirma, y queda el WARN con el id. */
    @Test
    void siFallaUnaNocheLaOtraSeFinalizaIgual(CapturedOutput salida) {
        NochePublica sigue = noche(EstadoNoche.PROGRAMADA);
        when(repositorio.idsTerminadas(anyCollection(), eq(AHORA))).thenReturn(List.of(1L, 2L));
        when(repositorio.buscarBloqueada(1L)).thenThrow(new IllegalStateException("se cayó la base"));
        when(repositorio.buscarBloqueada(2L)).thenReturn(Optional.of(sigue));

        assertThatCode(() -> servicio().finalizarNochesTerminadas()).doesNotThrowAnyException();

        assertThat(sigue.getEstado()).isEqualTo(EstadoNoche.FINALIZADA);
        verify(transacciones).rollback(any());
        verify(transacciones).commit(any());
        assertThat(salida).contains("La noche 1 queda como estaba");
    }
}
