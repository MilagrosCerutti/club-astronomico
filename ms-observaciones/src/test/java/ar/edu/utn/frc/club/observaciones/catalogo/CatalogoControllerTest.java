package ar.edu.utn.frc.club.observaciones.catalogo;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import ar.edu.utn.frc.club.commons.error.RecursoNoEncontradoException;
import ar.edu.utn.frc.club.observaciones.catalogo.dto.ObjetoDTO;
import ar.edu.utn.frc.club.observaciones.catalogo.dto.ObjetoPedido;
import ar.edu.utn.frc.club.observaciones.catalogo.dto.SitioDTO;
import ar.edu.utn.frc.club.observaciones.config.SeguridadConfig;

@WebMvcTest(CatalogoController.class)
@Import(SeguridadConfig.class)
class CatalogoControllerTest {
    private static final String MARTE = """
            {"nombre":"Marte", "fuente":"HORIZONS", "categoria":"BRILLANTE", "horizonsId":"499"}
            """;
    private static final String SITIO = """
            {"nombre":"Sitio del club", "latitud":-34.6037, "longitud":-58.3816, "altitudMetros":0}
            """;

    @Autowired MockMvc mvc;
    @MockitoBean CatalogoService servicio;

    private static JwtRequestPostProcessor rol(String rol) {
        return jwt().authorities(new SimpleGrantedAuthority("ROLE_" + rol));
    }

    @Test
    void losTresRolesConsultanYElVisitanteNo() throws Exception {
        when(servicio.listarObjetos()).thenReturn(List.of(new ObjetoDTO(2L, "Marte", FuenteObjeto.HORIZONS,
                CategoriaObservacion.BRILLANTE, "499", null, null)));
        when(servicio.listarSitios()).thenReturn(List.of(new SitioDTO(1L, "Sitio del club", -34.6037, -58.3816, 0)));
        for (String rol : List.of("SOCIO", "INSTRUCTOR", "COMISION")) {
            mvc.perform(get("/api/catalogo/objetos").with(rol(rol)))
                    .andExpect(status().isOk()).andExpect(jsonPath("$[0].horizonsId").value("499"));
            mvc.perform(get("/api/catalogo/sitios").with(rol(rol)))
                    .andExpect(status().isOk()).andExpect(jsonPath("$[0].latitud").value(-34.6037));
        }
        mvc.perform(get("/api/catalogo/objetos").with(rol("VISITANTE")))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.codigo").value("PROHIBIDO"));
        mvc.perform(get("/api/catalogo/objetos")).andExpect(status().isUnauthorized());
    }

    @Test
    void soloElInstructorPuedeCrearOModificar() throws Exception {
        when(servicio.crearObjeto(any())).thenReturn(new ObjetoDTO(10L, "Marte", FuenteObjeto.HORIZONS,
                CategoriaObservacion.BRILLANTE, "499", null, null));
        when(servicio.crearSitio(any())).thenReturn(new SitioDTO(2L, "Sitio del club", -34.6037, -58.3816, 0));
        when(servicio.modificarObjeto(eq(2L), any())).thenReturn(new ObjetoDTO(2L, "Marte",
                FuenteObjeto.HORIZONS, CategoriaObservacion.BRILLANTE, "499", null, null));

        mvc.perform(post("/api/catalogo/objetos").with(rol("INSTRUCTOR"))
                        .contentType(MediaType.APPLICATION_JSON).content(MARTE))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "/api/catalogo/objetos/10"));
        mvc.perform(post("/api/catalogo/sitios").with(rol("INSTRUCTOR"))
                        .contentType(MediaType.APPLICATION_JSON).content(SITIO))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "/api/catalogo/sitios/2"));
        mvc.perform(put("/api/catalogo/objetos/2").with(rol("INSTRUCTOR"))
                        .contentType(MediaType.APPLICATION_JSON).content(MARTE))
                .andExpect(status().isOk()).andExpect(jsonPath("$.horizonsId").value("499"));
        for (String rol : List.of("SOCIO", "COMISION", "VISITANTE")) {
            mvc.perform(post("/api/catalogo/objetos").with(rol(rol))
                            .contentType(MediaType.APPLICATION_JSON).content(MARTE))
                    .andExpect(status().isForbidden());
            mvc.perform(put("/api/catalogo/objetos/2").with(rol(rol))
                            .contentType(MediaType.APPLICATION_JSON).content(MARTE))
                    .andExpect(status().isForbidden());
            mvc.perform(post("/api/catalogo/sitios").with(rol(rol))
                            .contentType(MediaType.APPLICATION_JSON).content(SITIO))
                    .andExpect(status().isForbidden());
        }
    }

    @Test
    void faltanDatosDeHorizonsODeCatalogoYResponde400() throws Exception {
        for (String cuerpo : List.of(
                MARTE.replace("\"horizonsId\":\"499\"", "\"horizonsId\":null"),
                """
                {"nombre":"M31", "fuente":"CATALOGO", "categoria":"CIELO_PROFUNDO",
                 "ascensionRectaGrados":10.68}
                """)) {
            mvc.perform(post("/api/catalogo/objetos").with(rol("INSTRUCTOR"))
                            .contentType(MediaType.APPLICATION_JSON).content(cuerpo))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.codigo").value("VALIDACION"))
                    .andExpect(jsonPath("$.errores[0].campo").value("datosSegunFuenteValidos"));
        }
        verify(servicio, never()).crearObjeto(any(ObjetoPedido.class));
    }

    @Test
    void coordenadasFueraDeRangoYUnSitioSinLatitudSon400() throws Exception {
        mvc.perform(post("/api/catalogo/objetos").with(rol("INSTRUCTOR"))
                        .contentType(MediaType.APPLICATION_JSON).content("""
                        {"nombre":"M31", "fuente":"CATALOGO", "categoria":"CIELO_PROFUNDO",
                         "ascensionRectaGrados":361, "declinacionGrados":41}
                        """))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.codigo").value("VALIDACION"))
                .andExpect(jsonPath("$.errores[0].campo").value("ascensionRectaGrados"));
        mvc.perform(post("/api/catalogo/sitios").with(rol("INSTRUCTOR"))
                        .contentType(MediaType.APPLICATION_JSON).content(SITIO.replace("-34.6037", "null")))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.codigo").value("VALIDACION"))
                .andExpect(jsonPath("$.errores[0].campo").value("latitud"));
        verify(servicio, never()).crearObjeto(any(ObjetoPedido.class));
        verify(servicio, never()).crearSitio(any());
    }

    @Test
    void consultarUnIdNoNumericoEs400() throws Exception {
        mvc.perform(get("/api/catalogo/objetos/abc").with(rol("SOCIO")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("VALIDACION"))
                .andExpect(jsonPath("$.errores[0].campo").value("id"));
        verify(servicio, never()).obtenerObjeto(any());
    }

    @Test
    void modificarConIdNoNumericoOCuerpoInvalidoEs400() throws Exception {
        mvc.perform(put("/api/catalogo/objetos/abc").with(rol("INSTRUCTOR"))
                        .contentType(MediaType.APPLICATION_JSON).content(MARTE))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("VALIDACION"))
                .andExpect(jsonPath("$.errores[0].campo").value("id"));
        mvc.perform(put("/api/catalogo/objetos/2").with(rol("INSTRUCTOR"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(MARTE.replace("\"horizonsId\":\"499\"", "\"horizonsId\":null")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("VALIDACION"))
                .andExpect(jsonPath("$.errores[0].campo").value("datosSegunFuenteValidos"));
        verify(servicio, never()).modificarObjeto(any(), any());
    }

    @Test
    void objetoInexistenteDevuelve404() throws Exception {
        when(servicio.obtenerObjeto(99L)).thenThrow(new RecursoNoEncontradoException(
                "OBJETO_NO_ENCONTRADO", "No existe el objeto 99"));
        mvc.perform(get("/api/catalogo/objetos/99").with(rol("SOCIO")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.codigo").value("OBJETO_NO_ENCONTRADO"));
    }
}
