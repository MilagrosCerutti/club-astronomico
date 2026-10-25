package ar.edu.utn.frc.club.equipamiento.config;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.sql.SQLException;

import org.hibernate.exception.ConstraintViolationException;
import org.hibernate.exception.ConstraintViolationException.ConstraintKind;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

import ar.edu.utn.frc.club.commons.error.ManejadorGlobalErrores;
import ar.edu.utn.frc.club.equipamiento.equipo.Equipo;

class ConcurrenciaAdviceTest {

    @RestController
    static class ControladorQueChoca {

        @PostMapping("/version")
        void version() {
            throw new ObjectOptimisticLockingFailureException(Equipo.class, 3L);
        }

        @PostMapping("/unicidad")
        void unicidad() {
            throw new DataIntegrityViolationException("duplicado", new ConstraintViolationException(
                    "duplicado", new SQLException("duplicado", "23505"), ConstraintKind.OTHER, "uk_reserva_id"));
        }

        @PostMapping("/clave-foranea")
        void claveForanea() {
            throw new DataIntegrityViolationException("sin equipo", new ConstraintViolationException(
                    "sin equipo", new SQLException("sin equipo", "23503"), ConstraintKind.OTHER, "fk_equipo"));
        }
    }

    /** Con los dos advices, como en la aplicación: el de commons solo daría 500. */
    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new ControladorQueChoca())
            .setControllerAdvice(new ManejadorGlobalErrores(), new ConcurrenciaAdvice())
            .build();

    @Test
    void elConflictoDeVersionEs409ConElFormatoDeCommons() throws Exception {
        mvc.perform(post("/version"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.type").value("https://club-astronomico.local/errores/conflicto"))
                .andExpect(jsonPath("$.codigo").value("MODIFICACION_CONCURRENTE"))
                .andExpect(jsonPath("$.instance").value("/version"))
                .andExpect(jsonPath("$.regla").doesNotExist());
    }

    @Test
    void laMismaReservaDosVecesALaVezTambienEs409() throws Exception {
        mvc.perform(post("/unicidad"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("MODIFICACION_CONCURRENTE"));
    }

    @Test
    void otraViolacionDeIntegridadNoEsConcurrenciaYEs500ConProblemDetail() throws Exception {
        mvc.perform(post("/clave-foranea"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.codigo").value("ERROR_INTERNO"))
                .andExpect(jsonPath("$.detail").value("Ocurrió un error inesperado"));
    }
}
