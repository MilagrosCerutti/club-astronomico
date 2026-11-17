package ar.edu.utn.frc.club.observaciones.catalogo;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;

import ar.edu.utn.frc.club.observaciones.PostgresDePrueba;

/**
 * Los roles están escritos a mano en cada @Operation de CatalogoController: este test los fija a los de A.5. Tiene las
 * mismas anotaciones que ArranqueTest para reusar su contexto.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(PostgresDePrueba.class)
class CatalogoSwaggerTest {

    @Autowired
    private MockMvc mvc;

    @Test
    void swaggerMuestraElCatalogoConSusRoles() throws Exception {
        String objetos = "$.paths['/api/catalogo/objetos']";
        String objeto = "$.paths['/api/catalogo/objetos/{id}']";
        String sitios = "$.paths['/api/catalogo/sitios']";
        String consulta = "Roles: SOCIO, INSTRUCTOR, COMISION";
        String instructor = "Roles: INSTRUCTOR";
        mvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath(objetos + ".get.description").value(containsString(consulta)))
                .andExpect(jsonPath(objetos + ".post.description").value(containsString(instructor)))
                .andExpect(jsonPath(objetos + ".post.responses['201']").exists())
                .andExpect(jsonPath(objetos + ".post.requestBody").exists())
                .andExpect(jsonPath(objeto + ".get.description").value(containsString(consulta)))
                .andExpect(jsonPath(objeto + ".put.description").value(containsString(instructor)))
                .andExpect(jsonPath(objeto + ".put.requestBody").exists())
                .andExpect(jsonPath(objeto + ".delete").doesNotExist())
                .andExpect(jsonPath(sitios + ".get.description").value(containsString(consulta)))
                .andExpect(jsonPath(sitios + ".post.description").value(containsString(instructor)))
                .andExpect(jsonPath(sitios + ".post.responses['201']").exists())
                .andExpect(jsonPath(sitios + ".post.requestBody").exists())
                .andExpect(jsonPath("$.paths['/api/catalogo/sitios/{id}']").doesNotExist())
                .andExpect(jsonPath("$.components.schemas.ObjetoPedido.properties.horizonsId").exists())
                .andExpect(jsonPath("$.components.schemas.ObjetoPedido.properties.ascensionRectaGrados").exists())
                .andExpect(jsonPath("$.components.schemas.ObjetoPedido.properties.declinacionGrados").exists())
                .andExpect(jsonPath("$.components.schemas.ObjetoPedido.properties.datosSegunFuenteValidos").doesNotExist())
                .andExpect(jsonPath("$.components.schemas.SitioPedido.properties.latitud").exists())
                .andExpect(jsonPath("$.components.schemas.SitioPedido.properties.longitud").exists())
                .andExpect(jsonPath("$.components.schemas.SitioPedido.properties.altitudMetros").exists());
    }
}
