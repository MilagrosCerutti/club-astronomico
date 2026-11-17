package ar.edu.utn.frc.club.equipamiento;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import ar.edu.utn.frc.club.equipamiento.config.SeguridadConfig;
import ar.edu.utn.frc.club.equipamiento.danio.DanioInternoController;
import ar.edu.utn.frc.club.equipamiento.danio.DanioService;
import ar.edu.utn.frc.club.equipamiento.danio.ResultadoDanio;
import ar.edu.utn.frc.club.equipamiento.danio.dto.DanioRegistradoDTO;
import ar.edu.utn.frc.club.equipamiento.equipo.Aptitud;
import ar.edu.utn.frc.club.equipamiento.equipo.EquipoInternoController;
import ar.edu.utn.frc.club.equipamiento.equipo.EquipoService;
import ar.edu.utn.frc.club.equipamiento.equipo.EstadoEquipo;
import ar.edu.utn.frc.club.equipamiento.equipo.TipoEquipo;
import ar.edu.utn.frc.club.equipamiento.equipo.TipoHabilitacion;
import ar.edu.utn.frc.club.equipamiento.equipo.dto.EquipoDTO;
import ar.edu.utn.frc.club.equipamiento.equipo.dto.HorasRegistradasDTO;

/**
 * Contrato del proveedor (plan 8.1): /internal/equipos responde los JSON del Anexo A.3, y las acciones
 * del sistema exigen SERVICIO (plan 2.2; etapa 10 de 8.2: token de SOCIO en un endpoint de sistema → 403).
 */
@WebMvcTest({EquipoInternoController.class, DanioInternoController.class})
@Import(SeguridadConfig.class)
class EndpointsInternosTest {

    private static final EquipoDTO DOBSON_A = new EquipoDTO(3L, "Dobson 200 mm A", TipoEquipo.TELESCOPIO,
            EstadoEquipo.OPERATIVO, Aptitud.CIELO_PROFUNDO, TipoHabilitacion.BASICA, 20.0, 12.5, 40.0);

    private static final String HORAS = "{ \"reservaId\": 42, \"horas\": 2.5 }";
    private static final String DANIO = """
            { "reservaId": 42, "reportadoPor": "22222222-2222-2222-2222-222222222222",
              "descripcion": "El enfocador quedó trabado" }
            """;

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private EquipoService equipos;

    @MockitoBean
    private DanioService danios;

    private ResultActions postear(String ruta, String cuerpo, JwtRequestPostProcessor token) throws Exception {
        return mvc.perform(post(ruta).contentType(MediaType.APPLICATION_JSON).content(cuerpo).with(token));
    }

    @Test
    void obtenerRespondeElEquipoDTODeA3ConElTokenDeLaUsuariaODeServicio() throws Exception {
        when(equipos.obtener(3L)).thenReturn(DOBSON_A);

        for (JwtRequestPostProcessor token : List.of(Tokens.socio(), Tokens.visitante(), Tokens.servicio())) {
            mvc.perform(get("/internal/equipos/3").with(token))
                    .andExpect(status().isOk())
                    .andExpect(content().json("""
                            { "id": 3, "nombre": "Dobson 200 mm A", "tipo": "TELESCOPIO", "estado": "OPERATIVO",
                              "aptitud": "CIELO_PROFUNDO", "habilitacionRequerida": "BASICA",
                              "umbralVientoKmh": 20.0, "horasUso": 12.5, "horasMantenimiento": 40.0 }
                            """, true));
        }
    }

    @Test
    void buscarPasaLosFiltrosDeLaUrl() throws Exception {
        when(equipos.buscar(TipoEquipo.TELESCOPIO, Aptitud.CIELO_PROFUNDO, EstadoEquipo.OPERATIVO))
                .thenReturn(List.of(DOBSON_A));

        mvc.perform(get("/internal/equipos?tipo=TELESCOPIO&aptitud=CIELO_PROFUNDO&estado=OPERATIVO")
                        .with(Tokens.servicio()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(3));
    }

    @Test
    void buscarSinFiltrosLosPasaComoNulos() throws Exception {
        when(equipos.buscar(null, null, null)).thenReturn(List.of());

        mvc.perform(get("/internal/equipos").with(Tokens.servicio()))
                .andExpect(status().isOk())
                .andExpect(content().json("[]"));
    }

    @Test
    void unaAptitudQueNoExisteEs400() throws Exception {
        mvc.perform(get("/internal/equipos?aptitud=GALACTICA").with(Tokens.servicio()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("VALIDACION"))
                .andExpect(jsonPath("$.errores.length()").value(1))
                .andExpect(jsonPath("$.errores[0].campo").value("aptitud"))
                .andExpect(jsonPath("$.errores[0].mensaje").value("No tiene el tipo esperado"));
        verifyNoInteractions(equipos);
    }

    @Test
    void unIdQueNoEsUnNumeroEs400ConElCampoId() throws Exception {
        mvc.perform(get("/internal/equipos/abc").with(Tokens.servicio()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("VALIDACION"))
                .andExpect(jsonPath("$.errores.length()").value(1))
                .andExpect(jsonPath("$.errores[0].campo").value("id"))
                .andExpect(jsonPath("$.errores[0].mensaje").value("No tiene el tipo esperado"));
        verifyNoInteractions(equipos);
    }

    @Test
    void sinTokenEs401AunqueSeaInterno() throws Exception {
        mvc.perform(get("/internal/equipos/3"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.codigo").value("NO_AUTENTICADO"));
        verify(equipos, never()).obtener(anyLong());
    }

    @Test
    void horasRespondeElJsonDeA3() throws Exception {
        when(equipos.registrarHoras(3L, 42L, 2.5))
                .thenReturn(new HorasRegistradasDTO(3L, 40.0, EstadoEquipo.EN_MANTENIMIENTO));

        postear("/internal/equipos/3/horas", HORAS, Tokens.servicio())
                .andExpect(status().isOk())
                .andExpect(content().json("""
                        { "equipoId": 3, "horasUso": 40.0, "estado": "EN_MANTENIMIENTO" }
                        """, true));
    }

    @Test
    void unSocioNoPuedeSumarleHorasAUnEquipo() throws Exception {
        for (JwtRequestPostProcessor token : List.of(Tokens.socio(), Tokens.instructor())) {
            postear("/internal/equipos/3/horas", HORAS, token)
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.codigo").value("PROHIBIDO"));
        }
        verify(equipos, never()).registrarHoras(anyLong(), anyLong(), anyDouble());
    }

    @Test
    void horasSinReservaOCeroEs400() throws Exception {
        postear("/internal/equipos/3/horas", "{ \"horas\": 0 }", Tokens.servicio())
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("VALIDACION"))
                .andExpect(jsonPath("$.errores.length()").value(2))
                .andExpect(jsonPath("$.errores[0].campo").value("horas"))
                .andExpect(jsonPath("$.errores[0].mensaje").value("tiene que ser mayor que 0"))
                .andExpect(jsonPath("$.errores[1].campo").value("reservaId"))
                .andExpect(jsonPath("$.errores[1].mensaje").value("es obligatorio"));
    }

    @Test
    void elPrimerDanioDeUnaReservaEs201ConElJsonDeA3() throws Exception {
        when(danios.reportarEnCierre(3L, 42L, Tokens.SOCIO, "El enfocador quedó trabado"))
                .thenReturn(new ResultadoDanio(new DanioRegistradoDTO(9L, 3L, EstadoEquipo.FUERA_DE_SERVICIO), true));

        postear("/internal/equipos/3/danios", DANIO, Tokens.servicio())
                .andExpect(status().isCreated())
                .andExpect(content().json("""
                        { "danioId": 9, "equipoId": 3, "estado": "FUERA_DE_SERVICIO" }
                        """, true));
    }

    @Test
    void elMismoDanioOtraVezEs200ConElMismoDanio() throws Exception {
        when(danios.reportarEnCierre(3L, 42L, Tokens.SOCIO, "El enfocador quedó trabado"))
                .thenReturn(new ResultadoDanio(new DanioRegistradoDTO(9L, 3L, EstadoEquipo.FUERA_DE_SERVICIO), false));

        postear("/internal/equipos/3/danios", DANIO, Tokens.servicio())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.danioId").value(9));
    }

    @Test
    void unReportadoPorDeMasDe255CaracteresEs400YNoLlegaALaBase() throws Exception {
        String cuerpo = """
                { "reservaId": 42, "reportadoPor": "%s", "descripcion": "El enfocador quedó trabado" }
                """.formatted("x".repeat(256));

        postear("/internal/equipos/3/danios", cuerpo, Tokens.servicio())
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("VALIDACION"))
                .andExpect(jsonPath("$.errores[0].campo").value("reportadoPor"))
                .andExpect(jsonPath("$.errores[0].mensaje").value("admite hasta 255 caracteres"));
        verify(danios, never()).reportarEnCierre(any(), any(), any(), any());
    }

    @Test
    void unReportadoPorDe255CaracteresSeAcepta() throws Exception {
        String reportadoPor = "x".repeat(255);
        when(danios.reportarEnCierre(3L, 42L, reportadoPor, "El enfocador quedó trabado"))
                .thenReturn(new ResultadoDanio(new DanioRegistradoDTO(9L, 3L, EstadoEquipo.FUERA_DE_SERVICIO), true));

        postear("/internal/equipos/3/danios", """
                { "reservaId": 42, "reportadoPor": "%s", "descripcion": "El enfocador quedó trabado" }
                """.formatted(reportadoPor), Tokens.servicio())
                .andExpect(status().isCreated());
    }

    @Test
    void elDanioInternoEsSoloDelServicio() throws Exception {
        postear("/internal/equipos/3/danios", DANIO, Tokens.instructor())
                .andExpect(status().isForbidden());
        verify(danios, never()).reportarEnCierre(any(), any(), any(), any());
    }
}
