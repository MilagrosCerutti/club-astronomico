package ar.edu.utn.frc.club.equipamiento.danio;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.hamcrest.Matchers.nullValue;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import ar.edu.utn.frc.club.equipamiento.Tokens;
import ar.edu.utn.frc.club.equipamiento.config.SeguridadConfig;
import ar.edu.utn.frc.club.equipamiento.danio.dto.DanioRegistradoDTO;
import ar.edu.utn.frc.club.equipamiento.danio.dto.RegistroDanioDTO;
import ar.edu.utn.frc.club.equipamiento.equipo.EstadoEquipo;

@WebMvcTest(DanioController.class)
@Import(SeguridadConfig.class)
class DanioControllerTest {

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private DanioService servicio;

    private ResultActions reportar(String cuerpo, JwtRequestPostProcessor token) throws Exception {
        return mvc.perform(post("/api/equipos/3/danios").contentType(MediaType.APPLICATION_JSON).content(cuerpo)
                .with(token));
    }

    @Test
    void elInstructorReportaYElDanioQuedaASuNombre() throws Exception {
        when(servicio.reportarPorInstructor(3L, Tokens.INSTRUCTOR, "El enfocador quedó trabado"))
                .thenReturn(new DanioRegistradoDTO(9L, 3L, EstadoEquipo.FUERA_DE_SERVICIO));

        // reportadoPor en el cuerpo se ignora: sale del token (Anexo A.3)
        reportar("""
                { "descripcion": "El enfocador quedó trabado", "reportadoPor": "otro" }
                """, Tokens.instructor())
                .andExpect(status().isCreated())
                .andExpect(content().json("""
                        { "danioId": 9, "equipoId": 3, "estado": "FUERA_DE_SERVICIO" }
                        """, true));
        verify(servicio).reportarPorInstructor(3L, Tokens.INSTRUCTOR, "El enfocador quedó trabado");
    }

    @Test
    void reportarDaniosFueraDeUnaSesionEsSoloDelInstructor() throws Exception {
        for (var token : List.of(Tokens.socio(), Tokens.comision(), Tokens.visitante())) {
            reportar("{ \"descripcion\": \"x\" }", token)
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.codigo").value("PROHIBIDO"));
        }
        verify(servicio, never()).reportarPorInstructor(anyLong(), anyString(), anyString());
    }

    @Test
    void sinDescripcionEs400() throws Exception {
        reportar("{ \"descripcion\": \"\" }", Tokens.instructor())
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("VALIDACION"))
                .andExpect(jsonPath("$.errores.length()").value(1))
                .andExpect(jsonPath("$.errores[0].campo").value("descripcion"))
                .andExpect(jsonPath("$.errores[0].mensaje").value("es obligatoria"));
        verify(servicio, never()).reportarPorInstructor(any(), any(), any());
    }

    @Test
    void consultarLosDaniosConUnIdQueNoEsUnNumeroEs400() throws Exception {
        mvc.perform(get("/api/equipos/abc/danios").with(Tokens.instructor()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("VALIDACION"))
                .andExpect(jsonPath("$.errores.length()").value(1))
                .andExpect(jsonPath("$.errores[0].campo").value("id"))
                .andExpect(jsonPath("$.errores[0].mensaje").value("No tiene el tipo esperado"));
        verifyNoInteractions(servicio);
    }

    @Test
    void consultarDaniosLoPuedenInstructorYComision() throws Exception {
        when(servicio.listar(3L)).thenReturn(List.of(new RegistroDanioDTO(9L, 3L, null, Tokens.INSTRUCTOR,
                "El enfocador quedó trabado", Instant.parse("2026-10-30T23:40:00Z"))));

        for (var token : List.of(Tokens.instructor(), Tokens.comision())) {
            mvc.perform(get("/api/equipos/3/danios").with(token))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$[0].reservaId").value(nullValue()))
                    .andExpect(jsonPath("$[0].reportadoPor").value(Tokens.INSTRUCTOR))
                    .andExpect(jsonPath("$[0].fecha").value("2026-10-30T23:40:00Z"));
        }
    }

    @Test
    void unSocioNoConsultaDanios() throws Exception {
        mvc.perform(get("/api/equipos/3/danios").with(Tokens.socio()))
                .andExpect(status().isForbidden());
    }
}
