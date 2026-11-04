package ar.edu.utn.frc.club.commons.error;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@ExtendWith(OutputCaptureExtension.class)
class ManejadorGlobalErroresTest {

    private static final String TIPO = Problemas.BASE_TIPO;

    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new ControladorPrueba())
            .setControllerAdvice(new ManejadorGlobalErrores())
            .build();

    @Test
    void reglaNegocioEs422ConCodigoYRegla() throws Exception {
        mvc.perform(get("/prueba/regla"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.type").value(TIPO + "regla-negocio"))
                .andExpect(jsonPath("$.title").value("Regla de negocio violada"))
                .andExpect(jsonPath("$.status").value(422))
                .andExpect(jsonPath("$.detail").value("Marte queda por debajo de 25° entre las 04:30 y las 05:00 UTC"))
                .andExpect(jsonPath("$.instance").value("/prueba/regla"))
                .andExpect(jsonPath("$.codigo").value("R8_ALTURA_MINIMA"))
                .andExpect(jsonPath("$.regla").value("R8"));
    }

    @Test
    void noEncontradoEs404ConElCodigoDelServicioYSinRegla() throws Exception {
        mvc.perform(get("/prueba/no-encontrado"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.codigo").value("EQUIPO_NO_ENCONTRADO"))
                .andExpect(jsonPath("$.regla").doesNotExist());
    }

    @Test
    void conflictoEs409() throws Exception {
        mvc.perform(get("/prueba/conflicto"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.type").value(TIPO + "conflicto"))
                .andExpect(jsonPath("$.codigo").value("SOLAPAMIENTO"));
    }

    @Test
    void prohibidoEs403() throws Exception {
        mvc.perform(get("/prueba/prohibido"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.codigo").value("PROHIBIDO"))
                .andExpect(jsonPath("$.detail").value("La reserva es de otro socio"));
    }

    @Test
    void servicioNoDisponibleEs503YLaCausaVaAlLog(CapturedOutput salida) throws Exception {
        mvc.perform(get("/prueba/servicio"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.codigo").value("SERVICIO_NO_DISPONIBLE"))
                .andExpect(jsonPath("$.detail").value("ms-socios no responde"));

        assertThat(salida).contains("Read timed out");
    }

    @Test
    void franjaInvalidaEs400ValidacionYNo500() throws Exception {
        mvc.perform(get("/prueba/franja"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("VALIDACION"))
                .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.containsString("anterior al fin")))
                .andExpect(jsonPath("$.errores", hasSize(0)));
    }

    @Test
    void accessDeniedEs403ProhibidoYNo500() throws Exception {
        mvc.perform(get("/prueba/acceso"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.type").value(TIPO + "prohibido"))
                .andExpect(jsonPath("$.codigo").value("PROHIBIDO"))
                .andExpect(jsonPath("$.detail").value(ManejadorGlobalErrores.DETALLE_PROHIBIDO));
    }

    @Test
    void inesperadoEs500SinElMensajeInternoQueSoloVaAlLog(CapturedOutput salida) throws Exception {
        String cuerpo = mvc.perform(get("/prueba/inesperado"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.type").value(TIPO + "error-interno"))
                .andExpect(jsonPath("$.codigo").value("ERROR_INTERNO"))
                .andExpect(jsonPath("$.detail").value(ManejadorGlobalErrores.DETALLE_INTERNO))
                .andReturn().getResponse().getContentAsString();

        assertThat(cuerpo).doesNotContain("SELECT").doesNotContain("IllegalStateException");
        assertThat(salida).contains("SELECT * FROM socios.socio falló").contains("IllegalStateException");
    }

    @Test
    void cuerpoInvalidoEs400ConErroresPorCampoOrdenados() throws Exception {
        mvc.perform(post("/prueba/cuerpo").contentType(MediaType.APPLICATION_JSON)
                        .content("{ \"equipoId\": -3, \"nombre\": \"\" }"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.type").value(TIPO + "validacion"))
                .andExpect(jsonPath("$.codigo").value("VALIDACION"))
                .andExpect(jsonPath("$.instance").value("/prueba/cuerpo"))
                .andExpect(jsonPath("$.errores", hasSize(2)))
                .andExpect(jsonPath("$.errores[0].campo").value("equipoId"))
                .andExpect(jsonPath("$.errores[0].mensaje").isNotEmpty())
                .andExpect(jsonPath("$.errores[1].campo").value("nombre"));
    }

    @Test
    void parametroDeRutaInvalidoEs400ConElNombreDelParametro() throws Exception {
        mvc.perform(get("/prueba/parametro/0"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("VALIDACION"))
                .andExpect(jsonPath("$.errores[0].campo").value("id"));
    }

    @Test
    void constraintViolationEs400ConErroresPorCampo() throws Exception {
        mvc.perform(get("/prueba/restricciones"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("VALIDACION"))
                .andExpect(jsonPath("$.errores", hasSize(2)))
                .andExpect(jsonPath("$.errores[0].campo").value("equipoId"))
                .andExpect(jsonPath("$.errores[1].campo").value("nombre"));
    }

    /** Decisión 0022: todo 400 lleva errores (A.4), vacío si no hay campo, y el detail en español. */
    @Test
    void jsonMalFormadoEs400ValidacionConErroresVaciosYDetalleEnEspanol() throws Exception {
        mvc.perform(post("/prueba/cuerpo").contentType(MediaType.APPLICATION_JSON).content("{ \"equipoId\": "))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.type").value(TIPO + "validacion"))
                .andExpect(jsonPath("$.codigo").value("VALIDACION"))
                .andExpect(jsonPath("$.instance").value("/prueba/cuerpo"))
                .andExpect(jsonPath("$.detail").value(ManejadorGlobalErrores.DETALLE_CUERPO_ILEGIBLE))
                .andExpect(jsonPath("$.errores", hasSize(0)));
    }

    @Test
    void cuerpoVacioEs400ConElMismoDetalle() throws Exception {
        mvc.perform(post("/prueba/cuerpo").contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value(ManejadorGlobalErrores.DETALLE_CUERPO_ILEGIBLE))
                .andExpect(jsonPath("$.errores", hasSize(0)));
    }

    @Test
    void parametroFaltanteEs400ConElParametroEnErrores() throws Exception {
        mvc.perform(get("/prueba/tipo"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("VALIDACION"))
                .andExpect(jsonPath("$.detail").value(ManejadorGlobalErrores.DETALLE_VALIDACION))
                .andExpect(jsonPath("$.errores", hasSize(1)))
                .andExpect(jsonPath("$.errores[0].campo").value("numero"))
                .andExpect(jsonPath("$.errores[0].mensaje").value(ManejadorGlobalErrores.MENSAJE_PARAMETRO_FALTANTE));
    }

    @Test
    void parametroDeTipoIncorrectoEs400ConElParametroEnErrores() throws Exception {
        mvc.perform(get("/prueba/tipo").param("numero", "abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("VALIDACION"))
                .andExpect(jsonPath("$.detail").value(ManejadorGlobalErrores.DETALLE_VALIDACION))
                .andExpect(jsonPath("$.errores", hasSize(1)))
                .andExpect(jsonPath("$.errores[0].campo").value("numero"))
                .andExpect(jsonPath("$.errores[0].mensaje").value(ManejadorGlobalErrores.MENSAJE_TIPO_INCORRECTO));
    }

    @Test
    void rutaInexistenteEs404RutaNoEncontrada() throws Exception {
        mvc.perform(get("/prueba/no-existe"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.type").value(TIPO + "no-encontrado"))
                .andExpect(jsonPath("$.codigo").value("RUTA_NO_ENCONTRADA"))
                .andExpect(jsonPath("$.instance").value("/prueba/no-existe"));
    }

    @Test
    void metodoNoPermitidoEs405YConservaElHeaderAllow() throws Exception {
        mvc.perform(post("/prueba/regla"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(header().exists("Allow"))
                .andExpect(jsonPath("$.type").value(TIPO + "metodo-no-permitido"))
                .andExpect(jsonPath("$.codigo").value("METODO_NO_PERMITIDO"));
    }

    @Test
    void contentTypeNoSoportadoEs415() throws Exception {
        mvc.perform(post("/prueba/cuerpo").contentType(MediaType.TEXT_PLAIN).content("hola"))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(jsonPath("$.type").value(TIPO + "tipo-no-soportado"))
                .andExpect(jsonPath("$.codigo").value("TIPO_NO_SOPORTADO"));
    }

    @Test
    void codigoGenericoPorEstado() {
        assertThat(ManejadorGlobalErrores.codigoGenerico(HttpStatus.BAD_REQUEST)).isEqualTo("VALIDACION");
        assertThat(ManejadorGlobalErrores.codigoGenerico(HttpStatus.NOT_ACCEPTABLE)).isEqualTo("SOLICITUD_NO_SOPORTADA");
        assertThat(ManejadorGlobalErrores.codigoGenerico(HttpStatus.PAYLOAD_TOO_LARGE))
                .isEqualTo("SOLICITUD_NO_SOPORTADA");
        assertThat(ManejadorGlobalErrores.codigoGenerico(HttpStatus.SERVICE_UNAVAILABLE)).isEqualTo("ERROR_INTERNO");
    }

    /** Un advice propio de un servicio se consulta antes que el de commons. */
    @Test
    void unAdviceDelServicioTienePrioridad() throws Exception {
        MockMvc conAdvicePropio = MockMvcBuilders.standaloneSetup(new ControladorPrueba())
                .setControllerAdvice(new ManejadorGlobalErrores(), new AdviceDelServicio())
                .build();

        conAdvicePropio.perform(get("/prueba/conflicto"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("DEL_SERVICIO"));
        conAdvicePropio.perform(get("/prueba/no-encontrado"))
                .andExpect(jsonPath("$.codigo").value("EQUIPO_NO_ENCONTRADO"));
    }

    @RestControllerAdvice
    @Order(Ordered.HIGHEST_PRECEDENCE)
    static class AdviceDelServicio {

        @ExceptionHandler(ConflictoException.class)
        ProblemDetail conflicto(ConflictoException ex) {
            return Problemas.crear(HttpStatus.CONFLICT, "DEL_SERVICIO", ex.getMessage(), null);
        }
    }
}
