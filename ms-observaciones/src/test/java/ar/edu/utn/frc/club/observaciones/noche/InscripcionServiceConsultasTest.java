package ar.edu.utn.frc.club.observaciones.noche;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

import ar.edu.utn.frc.club.commons.error.RecursoNoEncontradoException;
import ar.edu.utn.frc.club.commons.tiempo.FranjaHoraria;
import ar.edu.utn.frc.club.observaciones.PostgresDePrueba;
import ar.edu.utn.frc.club.observaciones.aviso.AvisoServiceImpl;
import ar.edu.utn.frc.club.observaciones.noche.dto.InscripcionDTO;

/** Los dos listados de inscripciones (Anexo A.5 y decisión 0026, punto 11) contra PostgreSQL real. */
@DataJpaTest
@Import({ PostgresDePrueba.class, InscripcionService.class, AvisoServiceImpl.class, InscripcionServiceConsultasTest.Configuracion.class })
class InscripcionServiceConsultasTest {

    private static final Instant AHORA = Instant.parse("2026-11-20T12:00:00Z");
    private static final FranjaHoraria FRANJA = new FranjaHoraria(AHORA.plus(Duration.ofHours(72)),
            AHORA.plus(Duration.ofHours(75)));
    private static final String VISITANTE = "99999999-9999-9999-9999-999999999999";
    private static final String OTRA = "aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa";

    @TestConfiguration(proxyBeanMethods = false)
    static class Configuracion {

        @Bean
        Clock reloj() {
            return Clock.fixed(AHORA, ZoneOffset.UTC);
        }
    }

    @Autowired
    private InscripcionService servicio;

    @Autowired
    private InscripcionRepository inscripciones;

    @Autowired
    private NochePublicaRepository noches;

    private Long noche() {
        return noches.saveAndFlush(new NochePublica(FRANJA,
                List.of(new EquipoAsignado(1L, "instructor-1", "Instructor Uno")), 8)).getId();
    }

    private Long confirmada(Long nocheId, String visitante, int orden) {
        return inscripciones.saveAndFlush(Inscripcion.confirmada(nocheId, visitante, orden)).getId();
    }

    private Long cancelada(Long nocheId, String visitante, int orden) {
        Inscripcion inscripcion = Inscripcion.confirmada(nocheId, visitante, orden);
        inscripcion.cancelar();
        return inscripciones.saveAndFlush(inscripcion).getId();
    }

    // Inscriptos de una noche

    /** La de orden 3 se guarda primero: se ordena por orden, no por id. */
    @Test
    void losInscriptosIncluyenLasCanceladasYVanPorOrden() {
        Long nocheId = noche();
        confirmada(nocheId, "tercera", 3);
        cancelada(nocheId, VISITANTE, 1);
        inscripciones.saveAndFlush(Inscripcion.enEspera(nocheId, OTRA, 2));

        List<InscripcionDTO> resultado = servicio.listarDeNoche(nocheId);

        assertThat(resultado).extracting(InscripcionDTO::orden).containsExactly(1, 2, 3);
        assertThat(resultado).extracting(InscripcionDTO::estado).containsExactly(
                EstadoInscripcion.CANCELADA, EstadoInscripcion.EN_ESPERA, EstadoInscripcion.CONFIRMADA);
    }

    @Test
    void losInscriptosSonSoloLosDeEsaNoche() {
        Long nocheId = noche();
        Long id = confirmada(nocheId, VISITANTE, 1);
        confirmada(noche(), OTRA, 1);

        assertThat(servicio.listarDeNoche(nocheId)).extracting(InscripcionDTO::id).containsExactly(id);
    }

    @Test
    void unaNocheSinInscripcionesDaUnaListaVacia() {
        assertThat(servicio.listarDeNoche(noche())).isEmpty();
    }

    @Test
    void losInscriptosDeUnaNocheInexistenteSon404() {
        assertThatThrownBy(() -> servicio.listarDeNoche(999_999L))
                .isInstanceOf(RecursoNoEncontradoException.class)
                .extracting("codigo").isEqualTo("NOCHE_NO_ENCONTRADA");
    }

    // Mis inscripciones

    /** De varias noches y por id: la primera guardada tiene un orden mayor a propósito. */
    @Test
    void misInscripcionesIncluyenLasCanceladasYVanPorId() {
        Long primera = confirmada(noche(), VISITANTE, 5);
        Long segunda = cancelada(noche(), VISITANTE, 1);

        List<InscripcionDTO> resultado = servicio.listarPropias(VISITANTE);

        assertThat(resultado).extracting(InscripcionDTO::id).containsExactly(primera, segunda);
        assertThat(resultado).extracting(InscripcionDTO::estado)
                .containsExactly(EstadoInscripcion.CONFIRMADA, EstadoInscripcion.CANCELADA);
    }

    @Test
    void misInscripcionesNoTraenLasDeOtraPersona() {
        Long nocheId = noche();
        Long mia = confirmada(nocheId, VISITANTE, 1);
        confirmada(nocheId, OTRA, 2);

        assertThat(servicio.listarPropias(VISITANTE)).extracting(InscripcionDTO::id).containsExactly(mia);
    }

    @Test
    void sinInscripcionesDaUnaListaVacia() {
        assertThat(servicio.listarPropias(VISITANTE)).isEmpty();
    }
}
