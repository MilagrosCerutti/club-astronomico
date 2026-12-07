package ar.edu.utn.frc.club.observaciones.noche;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import ar.edu.utn.frc.club.commons.tiempo.FranjaHoraria;
import ar.edu.utn.frc.club.observaciones.PostgresDePrueba;
import ar.edu.utn.frc.club.observaciones.aviso.Aviso;
import ar.edu.utn.frc.club.observaciones.aviso.AvisoServiceImpl;
import ar.edu.utn.frc.club.observaciones.cliente.equipamiento.EquipamientoClient;
import ar.edu.utn.frc.club.observaciones.factibilidad.EvaluadorFactibilidad;
import jakarta.persistence.LockModeType;

/**
 * Proceso D, paso 6, contra PostgreSQL real, con el borde de 0028-noches-r19-r20.md, punto 10. Reloj fijo (reglas del equipo,
 * regla 8). Sin save, el cambio tiene que quedar guardado igual: lo que se compara se relee con flush y clear.
 */
@DataJpaTest
@Import({ PostgresDePrueba.class, NochePublicaServiceImpl.class, AvisoServiceImpl.class, NochePublicaServiceFinalizarTest.RelojFijo.class })
class NochePublicaServiceFinalizarTest {

    private static final Instant AHORA = Instant.parse("2026-11-20T23:00:00Z");
    private static final Instant TERMINO = AHORA.minus(Duration.ofHours(1));
    private static final Instant TODAVIA_NO = AHORA.plus(Duration.ofHours(1));
    private static final EquipoAsignado EQUIPO = new EquipoAsignado(1L, "instructor-1", "Instructor Uno");
    private static final int VISITANTES = 8;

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

    /** Una noche de 3 horas que termina en ese instante. */
    private Long guardada(EstadoNoche estado, Instant fin) {
        FranjaHoraria franja = new FranjaHoraria(fin.minus(Duration.ofHours(3)), fin);
        return noches.saveAndFlush(NochesDePrueba.enEstado(estado, franja, List.of(EQUIPO), VISITANTES)).getId();
    }

    private NochePublica releida(Long id) {
        em.flush();
        em.clear();
        return noches.findById(id).orElseThrow();
    }

    /** Proceso D, paso 6, y proceso B, paso 7: también las que quedaron en CHARLA. */
    @ParameterizedTest
    @EnumSource(value = EstadoNoche.class, names = { "PROGRAMADA", "CHARLA" })
    void unaNocheTerminadaPasaAFinalizada(EstadoNoche estado) {
        Long id = guardada(estado, TERMINO);

        servicio.finalizarNochesTerminadas();

        assertThat(releida(id).getEstado()).isEqualTo(EstadoNoche.FINALIZADA);
    }

    /** Borde: la franja es semiabierta, así que una noche que termina justo ahora ya terminó. */
    @ParameterizedTest
    @ValueSource(longs = { 0, 1 })
    void conFinIgualOAnteriorAAhoraFinaliza(long segundosAntes) {
        Long id = guardada(EstadoNoche.PROGRAMADA, AHORA.minusSeconds(segundosAntes));

        servicio.finalizarNochesTerminadas();

        assertThat(releida(id).getEstado()).isEqualTo(EstadoNoche.FINALIZADA);
    }

    @ParameterizedTest
    @EnumSource(value = EstadoNoche.class, names = { "PROGRAMADA", "CHARLA" })
    void conFinUnSegundoDespuesDeAhoraNoFinaliza(EstadoNoche estado) {
        Long id = guardada(estado, AHORA.plusSeconds(1));

        servicio.finalizarNochesTerminadas();

        assertThat(releida(id).getEstado()).isEqualTo(estado);
    }

    @Test
    void finalizaLasTerminadasYDejaLasDemas() {
        Long terminada = guardada(EstadoNoche.PROGRAMADA, TERMINO);
        Long otraTerminada = guardada(EstadoNoche.CHARLA, TERMINO);
        Long sinTerminar = guardada(EstadoNoche.PROGRAMADA, TODAVIA_NO);

        servicio.finalizarNochesTerminadas();

        assertThat(releida(terminada).getEstado()).isEqualTo(EstadoNoche.FINALIZADA);
        assertThat(releida(otraTerminada).getEstado()).isEqualTo(EstadoNoche.FINALIZADA);
        assertThat(releida(sinTerminar).getEstado()).isEqualTo(EstadoNoche.PROGRAMADA);
    }

    /** La consulta no la trae: finalizar dos veces daría 409. */
    @Test
    void unaNocheYaFinalizadaQuedaIgualYNoLanza() {
        Long id = guardada(EstadoNoche.FINALIZADA, TERMINO);

        assertThatCode(() -> servicio.finalizarNochesTerminadas()).doesNotThrowAnyException();

        assertThat(releida(id).getEstado()).isEqualTo(EstadoNoche.FINALIZADA);
    }

    /** 0028-noches-r19-r20.md, punto 10: el dominio no define ningún estado para eso, y no se avisa. */
    @Test
    void lasInscripcionesYSuAvisoNoCambian() {
        Long nocheId = guardada(EstadoNoche.PROGRAMADA, TERMINO);
        Aviso aviso = new Aviso("Tu inscripción quedó confirmada", AHORA.minus(Duration.ofDays(1)));
        Inscripcion confirmada = Inscripcion.confirmada(nocheId, "una", 1);
        confirmada.registrarAviso(aviso);
        Long confirmadaId = inscripciones.saveAndFlush(confirmada).getId();
        Long enEsperaId = inscripciones.saveAndFlush(Inscripcion.enEspera(nocheId, "dos", 2)).getId();

        servicio.finalizarNochesTerminadas();

        em.flush();
        em.clear();
        assertThat(inscripciones.findById(confirmadaId).orElseThrow().getEstado()).isEqualTo(EstadoInscripcion.CONFIRMADA);
        assertThat(inscripciones.findById(confirmadaId).orElseThrow().getUltimoAviso()).isEqualTo(aviso);
        assertThat(inscripciones.findById(enEsperaId).orElseThrow().getEstado()).isEqualTo(EstadoInscripcion.EN_ESPERA);
        assertThat(inscripciones.findById(enEsperaId).orElseThrow().getUltimoAviso()).isNull();
    }

    /** 0026-noches-inscripciones.md, punto 2. */
    @Test
    void finalizarTomaElBloqueoDeLaNoche() {
        Long id = guardada(EstadoNoche.PROGRAMADA, TERMINO);
        em.clear();

        servicio.finalizarNochesTerminadas();

        NochePublica cargada = em.find(NochePublica.class, id);
        assertThat(em.getEntityManager().getLockMode(cargada)).isEqualTo(LockModeType.PESSIMISTIC_WRITE);
    }
}
