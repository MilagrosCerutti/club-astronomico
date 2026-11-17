package ar.edu.utn.frc.club.observaciones.noche;

import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

import ar.edu.utn.frc.club.commons.error.ConflictoException;
import ar.edu.utn.frc.club.commons.error.RecursoNoEncontradoException;
import ar.edu.utn.frc.club.commons.error.ReglaNegocioException;
import ar.edu.utn.frc.club.commons.error.ServicioNoDisponibleException;
import ar.edu.utn.frc.club.commons.tiempo.FranjaHorariaInvalidaException;
import ar.edu.utn.frc.club.observaciones.config.SeguridadConfig;
import ar.edu.utn.frc.club.observaciones.noche.dto.EquipoNocheDTO;
import ar.edu.utn.frc.club.observaciones.noche.dto.EquipoNochePedido;
import ar.edu.utn.frc.club.observaciones.noche.dto.NocheDTO;
import ar.edu.utn.frc.club.observaciones.noche.dto.NochePedido;

/**
 * Rutas, roles, validación y formato de los errores (Anexo A.4 y Anexo A.5), con el servicio simulado. El 401 lo
 * responde RespuestasSeguridad de commons desde el filtro, y el 403 por rol, el manejador global, porque @PreAuthorize
 * falla dentro del controller (decisión 0011, punto 6).
 */
@WebMvcTest(NocheController.class)
@Import(SeguridadConfig.class)
class NocheControllerTest {

    private static final String INSTRUCTOR_UNO = "66666666-6666-6666-6666-666666666666";
    private static final String INSTRUCTOR_DOS = "88888888-8888-8888-8888-888888888888";
    private static final Instant INICIO = Instant.parse("2026-11-20T00:00:00Z");
    private static final Instant FIN = Instant.parse("2026-11-20T03:00:00Z");
    private static final String CHARLA = "/api/noches/7/charla";

    /** El ejemplo del Anexo A.5. */
    private static final String PEDIDO = """
            {
              "inicio": "2026-11-20T00:00:00Z",
              "fin": "2026-11-20T03:00:00Z",
              "equipos": [
                { "equipoId": 3, "instructorSub": "66666666-6666-6666-6666-666666666666", "instructorNombre": "Instructor Uno" },
                { "equipoId": 4, "instructorSub": "88888888-8888-8888-8888-888888888888", "instructorNombre": "Instructor Dos" }
              ]
            }
            """;
    private static final NochePedido PEDIDO_LEIDO = new NochePedido(INICIO, FIN, List.of(
            new EquipoNochePedido(3L, INSTRUCTOR_UNO, "Instructor Uno"),
            new EquipoNochePedido(4L, INSTRUCTOR_DOS, "Instructor Dos")));
    private static final NocheDTO NOCHE = new NocheDTO(7L, INICIO, FIN, EstadoNoche.PROGRAMADA, 16, 0, 0, List.of(
            new EquipoNocheDTO(3L, INSTRUCTOR_UNO, "Instructor Uno"),
            new EquipoNocheDTO(4L, INSTRUCTOR_DOS, "Instructor Dos")));

    private final ObjectMapper json = new ObjectMapper();

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private NocheService servicio;

    private static JwtRequestPostProcessor conRol(String rol) {
        return jwt().jwt(j -> j.subject(INSTRUCTOR_UNO)).authorities(new SimpleGrantedAuthority("ROLE_" + rol));
    }

    private ResultActions crear(String cuerpo) throws Exception {
        return mvc.perform(post("/api/noches").with(conRol("INSTRUCTOR"))
                .contentType(MediaType.APPLICATION_JSON).content(cuerpo));
    }

    private ObjectNode pedidoEditable() throws Exception {
        return (ObjectNode) json.readTree(PEDIDO);
    }

    private static ObjectNode primerEquipo(JsonNode pedido) {
        return (ObjectNode) pedido.get("equipos").get(0);
    }

    // --- POST: éxito -----------------------------------------------------------------------------

    @Test
    void crearResponde201ConLocationYElJsonDelAnexoA5() throws Exception {
        when(servicio.crear(PEDIDO_LEIDO)).thenReturn(NOCHE);

        crear(PEDIDO)
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "/api/noches/7"))
                .andExpect(jsonPath("$.id").value(7))
                .andExpect(jsonPath("$.inicio").value("2026-11-20T00:00:00Z"))
                .andExpect(jsonPath("$.fin").value("2026-11-20T03:00:00Z"))
                .andExpect(jsonPath("$.estado").value("PROGRAMADA"))
                .andExpect(jsonPath("$.cupo").value(16))
                .andExpect(jsonPath("$.confirmadas").value(0))
                .andExpect(jsonPath("$.enEspera").value(0))
                .andExpect(jsonPath("$.equipos.length()").value(2))
                .andExpect(jsonPath("$.equipos[0].equipoId").value(3))
                .andExpect(jsonPath("$.equipos[0].instructorSub").value(INSTRUCTOR_UNO))
                .andExpect(jsonPath("$.equipos[0].instructorNombre").value("Instructor Uno"));
    }

    // --- POST: rol y token -----------------------------------------------------------------------

    /** Dominio §9: crear noches es solo del rol INSTRUCTOR. */
    @ParameterizedTest
    @ValueSource(strings = { "SOCIO", "COMISION", "VISITANTE" })
    void conOtroRolCrearEs403(String rol) throws Exception {
        mvc.perform(post("/api/noches").with(conRol(rol)).contentType(MediaType.APPLICATION_JSON).content(PEDIDO))
                .andExpect(status().isForbidden())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.codigo").value("PROHIBIDO"))
                .andExpect(jsonPath("$.instance").value("/api/noches"));
        verifyNoInteractions(servicio);
    }

    @Test
    void sinTokenCrearEs401() throws Exception {
        mvc.perform(post("/api/noches").contentType(MediaType.APPLICATION_JSON).content(PEDIDO))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.codigo").value("NO_AUTENTICADO"));
        verifyNoInteractions(servicio);
    }

    /** Spring valida el cuerpo al armar los argumentos, antes del método donde actúa @PreAuthorize. */
    @Test
    void elCuerpoInvalidoSeControlaAntesQueElRol() throws Exception {
        mvc.perform(post("/api/noches").with(conRol("SOCIO")).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("VALIDACION"));
        verifyNoInteractions(servicio);
    }

    // --- POST: 400 -------------------------------------------------------------------------------

    @ParameterizedTest(name = "sin {0}")
    @ValueSource(strings = { "inicio", "fin", "equipos" })
    void siFaltaUnCampoEs400ConElCampo(String campo) throws Exception {
        ObjectNode cuerpo = pedidoEditable();
        cuerpo.remove(campo);

        crear(cuerpo.toString())
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("VALIDACION"))
                .andExpect(jsonPath("$.instance").value("/api/noches"))
                .andExpect(jsonPath("$.errores[0].campo").value(campo));
        verifyNoInteractions(servicio);
    }

    @ParameterizedTest(name = "sin {0}")
    @ValueSource(strings = { "equipoId", "instructorSub", "instructorNombre" })
    void unEquipoIncompletoEs400ConElCampo(String campo) throws Exception {
        ObjectNode cuerpo = pedidoEditable();
        primerEquipo(cuerpo).remove(campo);

        crear(cuerpo.toString())
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("VALIDACION"))
                .andExpect(jsonPath("$.errores[0].campo").value("equipos[0]." + campo));
        verifyNoInteractions(servicio);
    }

    /** Decisión 0024, punto 12: el límite de la columna se controla acá, y no termina en un 500 al guardar. */
    @Test
    void unInstructorDeMasDe255CaracteresEs400() throws Exception {
        ObjectNode cuerpo = pedidoEditable();
        primerEquipo(cuerpo).put("instructorNombre", "x".repeat(256));

        crear(cuerpo.toString())
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errores[0].campo").value("equipos[0].instructorNombre"));
        verifyNoInteractions(servicio);
    }

    /** Decisión 0024-noches-crear.md, punto 12: el mismo límite de columna que el nombre. */
    @Test
    void unInstructorSubDeMasDe255CaracteresEs400() throws Exception {
        ObjectNode cuerpo = pedidoEditable();
        primerEquipo(cuerpo).put("instructorSub", "x".repeat(256));

        crear(cuerpo.toString())
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("VALIDACION"))
                .andExpect(jsonPath("$.errores[0].campo").value("equipos[0].instructorSub"));
        verifyNoInteractions(servicio);
    }

    /** Decisión 0024-noches-crear.md, punto 12: @NotBlank rechaza también el vacío y los espacios, no solo el campo ausente. */
    @ParameterizedTest(name = "{0} con [{1}]")
    @CsvSource({
            "instructorSub, ''",
            "instructorSub, '   '",
            "instructorNombre, ''",
            "instructorNombre, '   '"
    })
    void unInstructorEnBlancoEs400ConElCampo(String campo, String valor) throws Exception {
        ObjectNode cuerpo = pedidoEditable();
        primerEquipo(cuerpo).put(campo, valor);

        crear(cuerpo.toString())
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("VALIDACION"))
                .andExpect(jsonPath("$.errores[0].campo").value("equipos[0]." + campo));
        verifyNoInteractions(servicio);
    }

    /** Decisión 0024, punto 3: el pedido está bien formado, así que llega al servicio, que aplica R18. */
    @Test
    void unaListaVaciaNoEs400() throws Exception {
        when(servicio.crear(any())).thenThrow(
                new ReglaNegocioException("R18", "R18_NOCHE_INVALIDA", "La noche necesita al menos un equipo"));

        crear("""
                { "inicio": "2026-11-20T00:00:00Z", "fin": "2026-11-20T03:00:00Z", "equipos": [] }
                """)
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("R18_NOCHE_INVALIDA"))
                .andExpect(jsonPath("$.regla").value("R18"));
        verify(servicio).crear(new NochePedido(INICIO, FIN, List.of()));
    }

    @Test
    void unJsonMalFormadoEs400() throws Exception {
        crear("{ esto no es JSON")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("VALIDACION"));
        verifyNoInteractions(servicio);
    }

    /**
     * Segunda defensa (decisión 0030, que modifica la 0024, punto 5): si una franja inválida llegara igual al servicio,
     * FranjaHoraria la rechaza y commons la traduce a 400 con errores vacío (0022, punto 4). Con el cuerpo de la API no
     * pasa, porque NochePedido la rechaza antes: por eso acá el servicio está simulado.
     */
    @Test
    void unFinAnteriorAlInicioEs400() throws Exception {
        when(servicio.crear(any())).thenThrow(new FranjaHorariaInvalidaException("El inicio tiene que ser anterior al fin"));

        crear(PEDIDO)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("VALIDACION"))
                .andExpect(jsonPath("$.errores.length()").value(0));
    }

    // --- POST: franja invertida en el cuerpo (decisión 0030) ---------------------------------------

    /** Inicio igual al fin (el valor límite de la franja semiabierta) e inicio después del fin. */
    @ParameterizedTest(name = "fin = {0}")
    @ValueSource(strings = { "2026-11-20T00:00:00Z", "2026-11-19T23:00:00Z" })
    void unaFranjaInvertidaEs400ConElCampoSinLlamarAlServicio(String fin) throws Exception {
        ObjectNode cuerpo = pedidoEditable();
        cuerpo.put("fin", fin);

        crear(cuerpo.toString())
                .andExpect(status().isBadRequest())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.codigo").value("VALIDACION"))
                .andExpect(jsonPath("$.instance").value("/api/noches"))
                .andExpect(jsonPath("$.errores.length()").value(1))
                .andExpect(jsonPath("$.errores[0].campo").value("inicioAnteriorAlFin"))
                .andExpect(jsonPath("$.errores[0].mensaje").value("El inicio tiene que ser anterior al fin"));
        verifyNoInteractions(servicio);
    }

    /** Decisión 0030: antes era 403, porque el cuerpo pasaba @Valid y frenaba @PreAuthorize. Ahora el 400 sale antes. */
    @ParameterizedTest
    @ValueSource(strings = { "SOCIO", "COMISION", "VISITANTE" })
    void conOtroRolUnaFranjaInvertidaEs400AntesQueEl403(String rol) throws Exception {
        ObjectNode cuerpo = pedidoEditable();
        cuerpo.put("fin", "2026-11-19T23:00:00Z");

        mvc.perform(post("/api/noches").with(conRol(rol)).contentType(MediaType.APPLICATION_JSON).content(cuerpo.toString()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("VALIDACION"))
                .andExpect(jsonPath("$.errores[0].campo").value("inicioAnteriorAlFin"));
        verifyNoInteractions(servicio);
    }

    /** Decisión 0030: con la franja invertida y otro campo inválido, salen los dos. Antes salía solo el otro. */
    @Test
    void unaFranjaInvertidaSinEquiposInformaLosDosCampos() throws Exception {
        ObjectNode cuerpo = pedidoEditable();
        cuerpo.put("fin", "2026-11-19T23:00:00Z");
        cuerpo.remove("equipos");

        crear(cuerpo.toString())
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errores.length()").value(2))
                .andExpect(jsonPath("$.errores[*].campo", containsInAnyOrder("inicioAnteriorAlFin", "equipos")));
        verifyNoInteractions(servicio);
    }

    // --- POST: errores del servicio, con el formato del Anexo A.4 ---------------------------------

    @Test
    void equipoInexistenteEs404() throws Exception {
        when(servicio.crear(any())).thenThrow(new RecursoNoEncontradoException("EQUIPO_NO_ENCONTRADO", "No existe el equipo 3"));

        crear(PEDIDO)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.codigo").value("EQUIPO_NO_ENCONTRADO"));
    }

    @Test
    void solapamientoEs409() throws Exception {
        when(servicio.crear(any())).thenThrow(new ConflictoException("SOLAPAMIENTO", "El equipo 3 tiene una reserva activa"));

        crear(PEDIDO)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("SOLAPAMIENTO"));
    }

    @Test
    void equipamientoCaidoEs503() throws Exception {
        when(servicio.crear(any())).thenThrow(
                new ServicioNoDisponibleException("ms-equipamiento no está disponible", new RuntimeException()));

        crear(PEDIDO)
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.codigo").value("SERVICIO_NO_DISPONIBLE"));
    }

    // --- GET: la lista -----------------------------------------------------------------------------

    @Test
    void listarResponde200ConElJsonDelAnexoA5() throws Exception {
        when(servicio.listar()).thenReturn(List.of(NOCHE));

        mvc.perform(get("/api/noches").with(conRol("VISITANTE")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(7))
                .andExpect(jsonPath("$[0].inicio").value("2026-11-20T00:00:00Z"))
                .andExpect(jsonPath("$[0].fin").value("2026-11-20T03:00:00Z"))
                .andExpect(jsonPath("$[0].estado").value("PROGRAMADA"))
                .andExpect(jsonPath("$[0].cupo").value(16))
                .andExpect(jsonPath("$[0].confirmadas").value(0))
                .andExpect(jsonPath("$[0].enEspera").value(0))
                .andExpect(jsonPath("$[0].equipos[1].equipoId").value(4))
                .andExpect(jsonPath("$[0].equipos[1].instructorSub").value(INSTRUCTOR_DOS))
                .andExpect(jsonPath("$[0].equipos[1].instructorNombre").value("Instructor Dos"));
    }

    /** Anexo A.5: autenticado, cualquier rol. */
    @ParameterizedTest
    @ValueSource(strings = { "SOCIO", "INSTRUCTOR", "COMISION", "VISITANTE", "SERVICIO" })
    void cualquierRolPuedeListar(String rol) throws Exception {
        when(servicio.listar()).thenReturn(List.of(NOCHE));

        mvc.perform(get("/api/noches").with(conRol(rol))).andExpect(status().isOk());
    }

    @Test
    void sinTokenListarEs401() throws Exception {
        mvc.perform(get("/api/noches"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.codigo").value("NO_AUTENTICADO"));
        verifyNoInteractions(servicio);
    }

    // --- GET: una noche ----------------------------------------------------------------------------

    @Test
    void consultarResponde200() throws Exception {
        when(servicio.consultar(7L)).thenReturn(NOCHE);

        mvc.perform(get("/api/noches/7").with(conRol("VISITANTE")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(7))
                .andExpect(jsonPath("$.estado").value("PROGRAMADA"))
                .andExpect(jsonPath("$.cupo").value(16));
    }

    @ParameterizedTest
    @ValueSource(strings = { "SOCIO", "INSTRUCTOR", "COMISION", "VISITANTE", "SERVICIO" })
    void cualquierRolPuedeConsultar(String rol) throws Exception {
        when(servicio.consultar(7L)).thenReturn(NOCHE);

        mvc.perform(get("/api/noches/7").with(conRol(rol))).andExpect(status().isOk());
    }

    @Test
    void sinTokenConsultarEs401() throws Exception {
        mvc.perform(get("/api/noches/7"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.codigo").value("NO_AUTENTICADO"));
        verifyNoInteractions(servicio);
    }

    @Test
    void consultarUnaNocheInexistenteEs404() throws Exception {
        when(servicio.consultar(7L)).thenThrow(new RecursoNoEncontradoException("NOCHE_NO_ENCONTRADA", "No existe la noche 7"));

        mvc.perform(get("/api/noches/7").with(conRol("VISITANTE")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.codigo").value("NOCHE_NO_ENCONTRADA"))
                .andExpect(jsonPath("$.instance").value("/api/noches/7"));
    }

    @Test
    void unIdQueNoEsNumeroEs400() throws Exception {
        mvc.perform(get("/api/noches/abc").with(conRol("VISITANTE")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("VALIDACION"))
                .andExpect(jsonPath("$.errores[0].campo").value("id"));
        verifyNoInteractions(servicio);
    }

    // --- POST: pasar a CHARLA ----------------------------------------------------------------------

    private ResultActions pasarACharla() throws Exception {
        return mvc.perform(post(CHARLA).with(conRol("INSTRUCTOR")));
    }

    @Test
    void charlaResponde200ConElDTO() throws Exception {
        when(servicio.pasarACharla(7L)).thenReturn(new NocheDTO(7L, INICIO, FIN, EstadoNoche.CHARLA, 16, 0, 0, NOCHE.equipos()));

        pasarACharla()
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(7))
                .andExpect(jsonPath("$.estado").value("CHARLA"));
    }

    /** Dominio §9: pasar una noche a CHARLA a mano es solo del rol INSTRUCTOR. */
    @ParameterizedTest
    @ValueSource(strings = { "SOCIO", "COMISION", "VISITANTE" })
    void conOtroRolCharlaEs403(String rol) throws Exception {
        mvc.perform(post(CHARLA).with(conRol(rol)))
                .andExpect(status().isForbidden())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.codigo").value("PROHIBIDO"))
                .andExpect(jsonPath("$.instance").value(CHARLA));
        verifyNoInteractions(servicio);
    }

    @Test
    void sinTokenCharlaEs401() throws Exception {
        mvc.perform(post(CHARLA))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.codigo").value("NO_AUTENTICADO"));
        verifyNoInteractions(servicio);
    }

    @Test
    void charlaConUnIdNoNumericoEs400() throws Exception {
        mvc.perform(post("/api/noches/abc/charla").with(conRol("INSTRUCTOR")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("VALIDACION"))
                .andExpect(jsonPath("$.instance").value("/api/noches/abc/charla"))
                .andExpect(jsonPath("$.errores[0].campo").value("id"));
        verifyNoInteractions(servicio);
    }

    @Test
    void charlaDeUnaNocheInexistenteEs404() throws Exception {
        when(servicio.pasarACharla(7L)).thenThrow(new RecursoNoEncontradoException("NOCHE_NO_ENCONTRADA", "No existe la noche 7"));

        pasarACharla()
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.codigo").value("NOCHE_NO_ENCONTRADA"));
    }

    @Test
    void charlaDeUnaNocheYaEmpezadaEs422() throws Exception {
        when(servicio.pasarACharla(7L)).thenThrow(
                new ReglaNegocioException("R18", "R18_NOCHE_INICIADA", "La noche ya empezó: no se puede pasar a charla"));

        pasarACharla()
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("R18_NOCHE_INICIADA"))
                .andExpect(jsonPath("$.regla").value("R18"));
    }

    @Test
    void charlaEnUnEstadoInvalidoEs409() throws Exception {
        when(servicio.pasarACharla(7L)).thenThrow(
                new ConflictoException("TRANSICION_INVALIDA", "No se puede pasar a CHARLA: la noche está FINALIZADA"));

        pasarACharla()
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("TRANSICION_INVALIDA"));
    }
}
