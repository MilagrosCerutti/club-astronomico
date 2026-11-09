package ar.edu.utn.frc.club.socios.habilitacion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.hamcrest.Matchers;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.fasterxml.jackson.databind.ObjectMapper;

import ar.edu.utn.frc.club.socios.PostgresDePrueba;
import ar.edu.utn.frc.club.socios.Tokens;
import ar.edu.utn.frc.club.socios.socio.CategoriaSocio;
import ar.edu.utn.frc.club.socios.socio.EstadoSocio;
import ar.edu.utn.frc.club.socios.socio.Socio;
import ar.edu.utn.frc.club.socios.socio.SocioRepository;

/**
 * Otorgar habilitaciones, por HTTP y contra PostgreSQL (decisión 0023, punto 7; R3): el POST del INSTRUCTOR se ve en la
 * elegibilidad que usa ms-observaciones (A.3), y repetirlo no crea otra fila. Misma configuración que ArranqueTest, así
 * comparten el contexto y el contenedor: la fecha sale del reloj real, así que acá solo se comprueba que esté (su valor
 * lo prueba HabilitacionServiceTest con un Clock fijo). El @AfterEach borra solo las filas de los socios de este test.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(PostgresDePrueba.class)
class HabilitacionIntegracionTest {

    private static final String NUEVO = "0123abcd-0000-0000-0000-000000000002";
    private static final String INACTIVO = "0123abcd-0000-0000-0000-000000000003";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private SocioRepository socios;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private ObjectMapper json;

    @AfterEach
    void borrarLasFilasDeEsteTest() {
        jdbc.update("DELETE FROM habilitacion WHERE socio_id IN (?, ?)", NUEVO, INACTIVO);
        jdbc.update("DELETE FROM socio WHERE id IN (?, ?)", NUEVO, INACTIVO);
    }

    private void existe(String id, EstadoSocio estado) {
        socios.save(new Socio(id, "Socio de prueba", CategoriaSocio.PLENO, estado, true));
    }

    private ResultActions otorgar(String socioId, String tipo) throws Exception {
        return mvc.perform(post("/api/habilitaciones").with(Tokens.instructor())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{ \"socioId\": \"%s\", \"tipo\": \"%s\" }".formatted(socioId, tipo)));
    }

    private long idDe(ResultActions resultado) throws Exception {
        return json.readTree(resultado.andReturn().getResponse().getContentAsString()).path("id").asLong();
    }

    private ResultActions elegibilidadPara(String habilitacion) throws Exception {
        return mvc.perform(get("/internal/socios/{sub}/elegibilidad", NUEVO).param("habilitacion", habilitacion)
                .with(Tokens.servicio())).andExpect(status().isOk());
    }

    private int filas(String socioId) {
        return jdbc.queryForObject("SELECT count(*) FROM habilitacion WHERE socio_id = ?", Integer.class, socioId);
    }

    /** R3 de punta a punta: sin habilitaciones no está habilitado; después del POST, sí. */
    @Test
    void otorgarBasicaLaGuardaYLaElegibilidadPasaAHabilitado() throws Exception {
        existe(NUEVO, EstadoSocio.ACTIVO);
        elegibilidadPara("BASICA").andExpect(jsonPath("$.habilitado").value(false));

        otorgar(NUEVO, "BASICA").andExpect(status().isCreated())
                .andExpect(jsonPath("$.socioId").value(NUEVO))
                .andExpect(jsonPath("$.tipo").value("BASICA"))
                .andExpect(jsonPath("$.fecha").value(Matchers.notNullValue()));

        elegibilidadPara("BASICA").andExpect(jsonPath("$.habilitado").value(true));
        elegibilidadPara("AVANZADA").andExpect(jsonPath("$.habilitado").value(false));
    }

    /** Repetir el pedido responde 200 con la misma y sigue habiendo una sola fila. */
    @Test
    void otorgarLaMismaDosVecesDejaUnaSolaFila() throws Exception {
        existe(NUEVO, EstadoSocio.ACTIVO);
        long primera = idDe(otorgar(NUEVO, "BASICA").andExpect(status().isCreated()));

        otorgar(NUEVO, "BASICA").andExpect(status().isOk()).andExpect(jsonPath("$.id").value(primera));

        assertThat(filas(NUEVO)).isEqualTo(1);
    }

    /**
     * AVANZADA sobre BASICA crea otra fila; después, pedir BASICA responde la primera por id, que es la BASICA. Con las
     * dos, la elegibilidad queda habilitada para AVANZADA.
     */
    @Test
    void avanzadaSobreBasicaCreaOtraFilaYBasicaDespuesRespondeLaExistente() throws Exception {
        existe(NUEVO, EstadoSocio.ACTIVO);
        long basica = idDe(otorgar(NUEVO, "BASICA").andExpect(status().isCreated()));

        otorgar(NUEVO, "AVANZADA").andExpect(status().isCreated()).andExpect(jsonPath("$.tipo").value("AVANZADA"));
        otorgar(NUEVO, "BASICA").andExpect(status().isOk()).andExpect(jsonPath("$.id").value(basica));

        assertThat(filas(NUEVO)).isEqualTo(2);
        elegibilidadPara("AVANZADA").andExpect(jsonPath("$.habilitado").value(true));
    }

    /** AVANZADA incluye a BASICA: pedir BASICA a quien solo tiene AVANZADA no crea nada. */
    @Test
    void basicaAQuienTieneAvanzadaRespondeLaAvanzadaSinCrearOtra() throws Exception {
        existe(NUEVO, EstadoSocio.ACTIVO);
        long avanzada = idDe(otorgar(NUEVO, "AVANZADA").andExpect(status().isCreated()));

        otorgar(NUEVO, "BASICA").andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(avanzada))
                .andExpect(jsonPath("$.tipo").value("AVANZADA"));

        assertThat(filas(NUEVO)).isEqualTo(1);
    }

    @Test
    void aUnSocioInactivoTambienSeLeOtorga() throws Exception {
        existe(INACTIVO, EstadoSocio.INACTIVO);

        otorgar(INACTIVO, "BASICA").andExpect(status().isCreated());

        assertThat(filas(INACTIVO)).isEqualTo(1);
    }

    @Test
    void otorgarAUnoQueNoEsSocioResponde404() throws Exception {
        otorgar(NUEVO, "BASICA").andExpect(status().isNotFound())
                .andExpect(jsonPath("$.codigo").value("SOCIO_NO_ENCONTRADO"));
    }
}
