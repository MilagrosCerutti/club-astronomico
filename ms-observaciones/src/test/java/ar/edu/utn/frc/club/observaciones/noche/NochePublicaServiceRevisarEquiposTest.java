package ar.edu.utn.frc.club.observaciones.noche;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.List;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import ar.edu.utn.frc.club.commons.error.RecursoNoEncontradoException;
import ar.edu.utn.frc.club.commons.error.ServicioNoDisponibleException;
import ar.edu.utn.frc.club.commons.tiempo.FranjaHoraria;
import ar.edu.utn.frc.club.observaciones.PostgresDePrueba;
import ar.edu.utn.frc.club.observaciones.aviso.AvisoServiceImpl;
import ar.edu.utn.frc.club.observaciones.cliente.equipamiento.EquipamientoClient;
import ar.edu.utn.frc.club.observaciones.factibilidad.EvaluadorFactibilidad;
import ar.edu.utn.frc.club.observaciones.cliente.equipamiento.EstadoEquipo;

/**
 * La revisión de equipos del proceso B, paso 7, contra PostgreSQL real (0028-noches-r19-r20.md, puntos 1, 3, 4 y 10).
 * ms-equipamiento es un mock. Reloj fijo (reglas del equipo, regla 8): ahora es el 20/11/2026 a las 23:00 UTC.
 */
@DataJpaTest
@Import({ PostgresDePrueba.class, NochePublicaServiceImpl.class, AvisoServiceImpl.class,
        NochePublicaServiceRevisarEquiposTest.RelojFijo.class })
class NochePublicaServiceRevisarEquiposTest {

    private static final Instant AHORA = Instant.parse("2026-11-20T23:00:00Z");
    private static final int VISITANTES = 8;
    private static final double VIENTO = 20.0;
    private static final FranjaHoraria FUTURA = new FranjaHoraria(Instant.parse("2026-11-22T22:00:00Z"),
            Instant.parse("2026-11-23T01:00:00Z"));
    private static final FranjaHoraria OTRA_FUTURA = new FranjaHoraria(Instant.parse("2026-11-24T22:00:00Z"),
            Instant.parse("2026-11-25T01:00:00Z"));

    @TestConfiguration(proxyBeanMethods = false)
    @EnableConfigurationProperties({ NochesProperties.class, SitioNochesProperties.class })
    static class RelojFijo {

        @Bean
        Clock reloj() {
            return Clock.fixed(AHORA, ZoneOffset.UTC);
        }
    }

    @MockitoBean
    private EquipamientoClient equipamiento;

    @MockitoBean
    private EvaluadorFactibilidad evaluador;

    @Autowired
    private NochePublicaService servicio;

    @Autowired
    private NochePublicaRepository noches;

    @Autowired
    private InscripcionRepository inscripciones;

    @Autowired
    private TestEntityManager em;

    /** Las noches de estos tests están a más de 24 h: la pasada solo revisa los equipos, sin evaluar el clima. */
    private void pasada() {
        servicio.evaluarNochesProximas();
    }

    private void elEquipoEsta(Long id, EstadoEquipo estado) {
        when(equipamiento.obtenerEquipo(id)).thenReturn(NochesDePrueba.equipo(id, estado, VIENTO));
    }

    private static EquipoAsignado equipo(long id) {
        return new EquipoAsignado(id, "instructor-" + id, "Instructor " + id);
    }

    private Long noche(EstadoNoche estado, FranjaHoraria franja, Long... equipos) {
        List<EquipoAsignado> asignados = Arrays.stream(equipos).map(NochePublicaServiceRevisarEquiposTest::equipo).toList();
        return noches.saveAndFlush(NochesDePrueba.enEstado(estado, franja, asignados, VISITANTES)).getId();
    }

    private void inscribirConfirmadas(Long nocheId, int cantidad) {
        IntStream.rangeClosed(1, cantidad)
                .forEach(orden -> inscripciones.save(Inscripcion.confirmada(nocheId, "visitante-" + orden, orden)));
        inscripciones.flush();
    }

    private NochePublica releida(Long id) {
        em.flush();
        em.clear();
        return noches.findById(id).orElseThrow();
    }

    private List<Integer> ordenes(Long nocheId, EstadoInscripcion estado) {
        em.flush();
        em.clear();
        return inscripciones.findByNocheIdAndEstadoOrderByOrdenAsc(nocheId, estado).stream().map(Inscripcion::getOrden).toList();
    }

    private static List<Long> idsDeEquipos(NochePublica noche) {
        return noche.getEquipos().stream().map(EquipoAsignado::equipoId).toList();
    }

    private static List<Integer> deA(int desde, int hasta) {
        return IntStream.rangeClosed(desde, hasta).boxed().toList();
    }

    static Stream<RuntimeException> fallasDeMsEquipamiento() {
        return Stream.of(new ServicioNoDisponibleException("ms-equipamiento no está disponible", null),
                new RecursoNoEncontradoException("EQUIPO_NO_ENCONTRADO", "No existe el equipo 1"));
    }

    // Se aplica R20

    @ParameterizedTest
    @EnumSource(value = EstadoEquipo.class, names = { "EN_MANTENIMIENTO", "FUERA_DE_SERVICIO" })
    void unEquipoQueNoEstaOperativoAplicaR20(EstadoEquipo estado) {
        Long nocheId = noche(EstadoNoche.PROGRAMADA, FUTURA, 1L, 2L);
        inscribirConfirmadas(nocheId, 16);
        elEquipoEsta(1L, EstadoEquipo.OPERATIVO);
        elEquipoEsta(2L, estado);

        pasada();

        NochePublica leida = releida(nocheId);
        assertThat(leida.getCupo()).isEqualTo(8);
        assertThat(idsDeEquipos(leida)).containsExactly(1L);
        assertThat(ordenes(nocheId, EstadoInscripcion.CONFIRMADA)).isEqualTo(deA(1, 8));
        assertThat(ordenes(nocheId, EstadoInscripcion.EN_ESPERA)).isEqualTo(deA(9, 16));
    }

    @Test
    void siSeRompeElUltimoEquipoLaNochePasaACharla() {
        Long nocheId = noche(EstadoNoche.PROGRAMADA, FUTURA, 2L);
        elEquipoEsta(2L, EstadoEquipo.FUERA_DE_SERVICIO);

        pasada();

        assertThat(releida(nocheId).getEstado()).isEqualTo(EstadoNoche.CHARLA);
    }

    /** Proceso B, paso 7: la revisión no se limita a las noches que todavía no tienen el clima evaluado. */
    @Test
    void tambienSeRevisaUnaNocheConElClimaYaEvaluado() {
        NochePublica evaluada = new NochePublica(FUTURA, List.of(equipo(1L), equipo(2L)), VISITANTES);
        evaluada.registrarClimaFavorable();
        Long nocheId = noches.saveAndFlush(evaluada).getId();
        elEquipoEsta(1L, EstadoEquipo.OPERATIVO);
        elEquipoEsta(2L, EstadoEquipo.FUERA_DE_SERVICIO);

        pasada();

        assertThat(releida(nocheId).getCupo()).isEqualTo(8);
    }

    // No se toca nada

    @Test
    void conTodosLosEquiposOperativosNoCambiaNada() {
        Long nocheId = noche(EstadoNoche.PROGRAMADA, FUTURA, 1L, 2L);
        inscribirConfirmadas(nocheId, 16);
        elEquipoEsta(1L, EstadoEquipo.OPERATIVO);
        elEquipoEsta(2L, EstadoEquipo.OPERATIVO);

        pasada();

        NochePublica leida = releida(nocheId);
        assertThat(leida.getCupo()).isEqualTo(16);
        assertThat(idsDeEquipos(leida)).containsExactlyInAnyOrder(1L, 2L);
        assertThat(ordenes(nocheId, EstadoInscripcion.CONFIRMADA)).isEqualTo(deA(1, 16));
    }

    /** 0028-noches-r19-r20.md, punto 4: no se asume que se rompió, y un equipo que falla no corta la revisión de los demás. */
    @ParameterizedTest
    @MethodSource("fallasDeMsEquipamiento")
    void siUnEquipoNoRespondeEsaNocheNoCambiaYElSiguienteSeRevisa(RuntimeException falla) {
        Long sinRespuesta = noche(EstadoNoche.PROGRAMADA, FUTURA, 1L, 3L);
        Long conEquipoRoto = noche(EstadoNoche.PROGRAMADA, OTRA_FUTURA, 2L, 4L);
        when(equipamiento.obtenerEquipo(1L)).thenThrow(falla);
        elEquipoEsta(2L, EstadoEquipo.FUERA_DE_SERVICIO);
        elEquipoEsta(3L, EstadoEquipo.OPERATIVO);
        elEquipoEsta(4L, EstadoEquipo.OPERATIVO);

        pasada();

        assertThat(releida(sinRespuesta).getCupo()).isEqualTo(16);
        assertThat(idsDeEquipos(releida(sinRespuesta))).containsExactlyInAnyOrder(1L, 3L);
        assertThat(releida(conEquipoRoto).getCupo()).isEqualTo(8);
    }

    // A quién se consulta

    @Test
    void unEquipoEnDosNochesSeConsultaUnaSolaVez() {
        noche(EstadoNoche.PROGRAMADA, FUTURA, 1L);
        noche(EstadoNoche.PROGRAMADA, OTRA_FUTURA, 1L);
        elEquipoEsta(1L, EstadoEquipo.OPERATIVO);

        pasada();

        verify(equipamiento, times(1)).obtenerEquipo(1L);
    }

    @ParameterizedTest
    @EnumSource(value = EstadoNoche.class, names = { "CHARLA", "FINALIZADA" })
    void noSeConsultanLosEquiposDeUnaNocheQueNoEstaProgramada(EstadoNoche estado) {
        noche(estado, FUTURA, 1L);

        pasada();

        verify(equipamiento, never()).obtenerEquipo(1L);
    }

    /** Borde: una noche que termina justo ahora ya terminó (0028-noches-r19-r20.md, punto 10). */
    @Test
    void noSeConsultanLosEquiposDeUnaNocheQueTerminaJustoAhora() {
        noche(EstadoNoche.PROGRAMADA, new FranjaHoraria(AHORA.minusSeconds(3 * 3600), AHORA), 1L);

        pasada();

        verify(equipamiento, never()).obtenerEquipo(1L);
    }

    /** Borde: ya empezó y termina un minuto después de ahora (0028-noches-r19-r20.md, punto 10). */
    @Test
    void seConsultanLosEquiposDeUnaNocheEnCurso() {
        noche(EstadoNoche.PROGRAMADA, new FranjaHoraria(AHORA.minusSeconds(3 * 3600), AHORA.plusSeconds(60)), 1L);
        elEquipoEsta(1L, EstadoEquipo.OPERATIVO);

        pasada();

        verify(equipamiento).obtenerEquipo(1L);
    }

    @Test
    void sinNochesNoConsultaNada() {
        pasada();

        verifyNoInteractions(equipamiento);
    }
}
