package ar.edu.utn.frc.club.equipamiento.config;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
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

        @PostMapping("/internal/equipos/3/horas")
        void horas() {
            throw new ObjectOptimisticLockingFailureException(Equipo.class, 3L);
        }
    }

    /** Con los dos advices, como en la aplicación: el de commons solo daría 500. */
    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new ControladorQueChoca())
            .setControllerAdvice(new ManejadorGlobalErrores(), new ConcurrenciaAdvice())
            .build();

    @Test
    void elConflictoDeVersionEs409ConElFormatoDeCommons() throws Exception {
        mvc.perform(post("/internal/equipos/3/horas"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.type").value("https://club-astronomico.local/errores/conflicto"))
                .andExpect(jsonPath("$.codigo").value("MODIFICACION_CONCURRENTE"))
                .andExpect(jsonPath("$.instance").value("/internal/equipos/3/horas"))
                .andExpect(jsonPath("$.regla").doesNotExist());
    }
}
