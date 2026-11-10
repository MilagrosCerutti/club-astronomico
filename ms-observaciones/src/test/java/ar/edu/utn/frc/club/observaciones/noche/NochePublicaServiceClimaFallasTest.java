package ar.edu.utn.frc.club.observaciones.noche;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import ar.edu.utn.frc.club.commons.tiempo.FranjaHoraria;
import ar.edu.utn.frc.club.observaciones.aviso.AvisoService;
import ar.edu.utn.frc.club.observaciones.cliente.equipamiento.EquipamientoClient;
import ar.edu.utn.frc.club.observaciones.cliente.equipamiento.EstadoEquipo;
import ar.edu.utn.frc.club.observaciones.factibilidad.EvaluadorFactibilidad;
import ar.edu.utn.frc.club.observaciones.factibilidad.ResultadoEvaluacion;
import ar.edu.utn.frc.club.observaciones.factibilidad.Veredicto;

/**
 * Lo que la base no permite provocar: que la noche cambie mientras se consulta el clima, y que falle una sola
 * (0028-noches-r19-r20.md, puntos 6, 7 y 11). La noche leída y la bloqueada son dos objetos, como en producción.
 */
@ExtendWith({ MockitoExtension.class, OutputCaptureExtension.class })
@MockitoSettings(strictness = Strictness.LENIENT)
class NochePublicaServiceClimaFallasTest {

    private static final Instant AHORA = Instant.parse("2026-11-20T12:00:00Z");
    private static final FranjaHoraria PROXIMA = new FranjaHoraria(AHORA.plus(Duration.ofHours(12)),
            AHORA.plus(Duration.ofHours(15)));
    private static final Long NOCHE = 7L;

    @Mock
    private NochePublicaRepository repositorio;

    @Mock
    private InscripcionRepository inscripciones;

    @Mock
    private AvisoService avisos;

    @Mock
    private EquipamientoClient equipamiento;

    @Mock
    private EvaluadorFactibilidad evaluador;

    @Mock
    private PlatformTransactionManager transacciones;

    private NochePublicaService servicio() {
        return new NochePublicaServiceImpl(repositorio, inscripciones, avisos, equipamiento, evaluador,
                new NochesProperties(48, 8, 24), NochesDePrueba.sitioPorDefecto(), new TransactionTemplate(transacciones),
                Clock.fixed(AHORA, ZoneOffset.UTC));
    }

    private static NochePublica noche(Long id, Long... equipos) {
        List<EquipoAsignado> asignados = Arrays.stream(equipos)
                .map(equipo -> new EquipoAsignado(equipo, "instructor-" + equipo, "Instructor " + equipo)).toList();
        NochePublica noche = new NochePublica(PROXIMA, asignados, 8);
        ReflectionTestUtils.setField(noche, "id", id);
        return noche;
    }

    private void lasNochesLeidasSon(NochePublica... noches) {
        when(repositorio.findByEstadoAndFinAfterOrderByIdAsc(EstadoNoche.PROGRAMADA, AHORA)).thenReturn(List.of(noches));
    }

    private void elClimaDa(Veredicto veredicto) {
        when(evaluador.evaluarClima(any())).thenReturn(resultado(veredicto));
    }

    private static ResultadoEvaluacion resultado(Veredicto veredicto) {
        return new ResultadoEvaluacion(veredicto, null, null, null, List.of(), false, false, AHORA);
    }

    @BeforeEach
    void losEquiposFuncionan() {
        when(equipamiento.obtenerEquipo(any())).thenAnswer(llamada -> NochesDePrueba.equipo(llamada.getArgument(0),
                EstadoEquipo.OPERATIVO, 20.0));
    }

    // Relectura con el bloqueo (0028-noches-r19-r20.md, punto 7)

    @Test
    void siPasoACharlaMientrasSeConsultabaElClimaNoHaceNada() {
        NochePublica enCharla = noche(NOCHE, 1L);
        enCharla.pasarACharla();
        lasNochesLeidasSon(noche(NOCHE, 1L));
        when(repositorio.buscarBloqueada(NOCHE)).thenReturn(Optional.of(enCharla));
        elClimaDa(Veredicto.NO_FACTIBLE);

        assertThatCode(() -> servicio().evaluarNochesProximas()).doesNotThrowAnyException();

        assertThat(enCharla.isClimaEvaluado()).isFalse();
        verifyNoInteractions(avisos);
    }

    @Test
    void siYaQuedoEvaluadaMientrasSeConsultabaElClimaNoHaceNada() {
        NochePublica yaEvaluada = noche(NOCHE, 1L);
        yaEvaluada.registrarClimaFavorable();
        lasNochesLeidasSon(noche(NOCHE, 1L));
        when(repositorio.buscarBloqueada(NOCHE)).thenReturn(Optional.of(yaEvaluada));
        elClimaDa(Veredicto.NO_FACTIBLE);

        servicio().evaluarNochesProximas();

        assertThat(yaEvaluada.getEstado()).isEqualTo(EstadoNoche.PROGRAMADA);
        verifyNoInteractions(avisos);
    }

    /** Con un umbral viejo, un NO_FACTIBLE la pasaría a CHARLA por error: la pasada siguiente la evalúa de nuevo. */
    @Test
    void siCambiaronLosEquiposMientrasSeConsultabaElClimaNoHaceNada() {
        NochePublica conOtrosEquipos = noche(NOCHE, 1L);
        lasNochesLeidasSon(noche(NOCHE, 1L, 2L));
        when(repositorio.buscarBloqueada(NOCHE)).thenReturn(Optional.of(conOtrosEquipos));
        elClimaDa(Veredicto.NO_FACTIBLE);

        servicio().evaluarNochesProximas();

        assertThat(conOtrosEquipos.getEstado()).isEqualTo(EstadoNoche.PROGRAMADA);
        assertThat(conOtrosEquipos.isClimaEvaluado()).isFalse();
        verifyNoInteractions(avisos);
    }

    // Veredictos no previstos (0028-noches-r19-r20.md, punto 6)

    @Test
    void unVeredictoNoPrevistoSeTrataComoFaltaDeDatos() {
        NochePublica bloqueada = noche(NOCHE, 1L);
        lasNochesLeidasSon(noche(NOCHE, 1L));
        when(repositorio.buscarBloqueada(NOCHE)).thenReturn(Optional.of(bloqueada));
        elClimaDa(Veredicto.CIELO_SIN_VERIFICAR);

        servicio().evaluarNochesProximas();

        assertThat(bloqueada.getEstado()).isEqualTo(EstadoNoche.PROGRAMADA);
        assertThat(bloqueada.isClimaEvaluado()).isFalse();
        assertThat(bloqueada.isAvisoClimaNoConfirmado()).isTrue();
    }

    // Fallas por noche (0028-noches-r19-r20.md, punto 11)

    @Test
    void siElEvaluadorFallaEnUnaNocheLaOtraSeEvaluaIgual(CapturedOutput salida) {
        NochePublica sigue = noche(2L, 2L);
        lasNochesLeidasSon(noche(1L, 1L), noche(2L, 2L));
        when(repositorio.buscarBloqueada(2L)).thenReturn(Optional.of(sigue));
        when(evaluador.evaluarClima(any()))
                .thenThrow(new IllegalStateException("se cayó el evaluador"))
                .thenReturn(resultado(Veredicto.FACTIBLE));

        assertThatCode(() -> servicio().evaluarNochesProximas()).doesNotThrowAnyException();

        assertThat(sigue.isClimaEvaluado()).isTrue();
        assertThat(salida).contains("La noche 1 queda como estaba");
    }
}
