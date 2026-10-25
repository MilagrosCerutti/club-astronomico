package ar.edu.utn.frc.club.commons.servicioprueba;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.annotation.ImportCandidates;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureWebMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.ApplicationContext;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import ar.edu.utn.frc.club.commons.error.ErroresAutoConfiguration;
import ar.edu.utn.frc.club.commons.error.ManejadorGlobalErrores;

/**
 * Decisión 0004: un @WebMvcTest de un servicio recibe el manejador de commons sin importarlo a mano.
 * Está escrito como lo escribiría un servicio: @WebMvcTest de su controller, sin @ImportAutoConfiguration.
 * Si se borra la línea de AutoConfigureWebMvc.imports, los cuatro tests fallan.
 */
@WebMvcTest(ControladorDelServicio.class)
@WithMockUser
class ManejadorEnWebMvcTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ApplicationContext contexto;

    @Test
    void elArchivoDeAutoConfigureWebMvcListaLaAutoconfiguracionDeErrores() {
        // Mismo método con el que Spring Boot arma la lista del slice de @WebMvcTest
        assertThat(ImportCandidates.load(AutoConfigureWebMvc.class, getClass().getClassLoader()))
                .contains(ErroresAutoConfiguration.class.getName());
    }

    @Test
    void elManejadorLlegaPorLaAutoconfiguracion() {
        assertThat(contexto.getBeansOfType(ErroresAutoConfiguration.class)).hasSize(1);
        assertThat(contexto.getBeansOfType(ManejadorGlobalErrores.class)).hasSize(1);
    }

    @Test
    void unErrorSaleConElProblemDetailDeCommons() throws Exception {
        mvc.perform(get("/servicio/regla"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.type").value("https://club-astronomico.local/errores/regla-negocio"))
                .andExpect(jsonPath("$.codigo").value("R8_ALTURA_MINIMA"))
                .andExpect(jsonPath("$.regla").value("R8"))
                .andExpect(jsonPath("$.instance").value("/servicio/regla"));
    }

    @Test
    void elAccessDeniedTambienSaleConElFormatoDeCommons() throws Exception {
        mvc.perform(get("/servicio/acceso"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.codigo").value("PROHIBIDO"));
    }
}
