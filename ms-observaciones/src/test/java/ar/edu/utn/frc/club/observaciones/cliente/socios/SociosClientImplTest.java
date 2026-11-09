package ar.edu.utn.frc.club.observaciones.cliente.socios;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.client.ExpectedCount.once;
import static org.springframework.test.web.client.ExpectedCount.times;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServiceUnavailable;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.net.SocketTimeoutException;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Consumer;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.autoconfigure.aop.AopAutoConfiguration;
import org.springframework.boot.autoconfigure.http.HttpMessageConvertersAutoConfiguration;
import org.springframework.boot.autoconfigure.jackson.JacksonAutoConfiguration;
import org.springframework.boot.autoconfigure.web.client.RestClientAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClient;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientManager;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.OAuth2AccessToken;
import org.springframework.security.oauth2.core.OAuth2AuthorizationException;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.client.ResponseCreator;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import ar.edu.utn.frc.club.commons.error.ServicioNoDisponibleException;
import ar.edu.utn.frc.club.observaciones.config.ClientesHttpConfig;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.github.resilience4j.springboot3.circuitbreaker.autoconfigure.CircuitBreakerAutoConfiguration;
import io.github.resilience4j.springboot3.retry.autoconfigure.RetryAutoConfiguration;

/**
 * SociosClient real contra un ms-socios simulado, con los JSON de docs/contratos/socios.md (cada test nombra su
 * ejemplo) y Resilience4j activo con la configuración de clientes.yml. Solo se acorta la espera entre intentos (los
 * valores de A.7 los prueba ClientesHttpConfigTest): 4 intentos siguen siendo 4.
 * <p>
 * A diferencia de EquipamientoClientImplTest, el cliente se arma con el RestClient.Builder de Spring Boot, el mismo
 * bean que recibe ClientesHttpConfig.clienteSocios, con sus conversores de Jackson: la inasistencia lleva un Instant,
 * y así el test lo escribe igual que el servicio real. Por eso este test no declara ningún RestClient.Builder: si lo
 * hiciera, Spring Boot no crearía el suyo (@ConditionalOnMissingBean).
 */
@SpringBootTest(classes = { SociosClientImpl.class, SociosHttp.class, SociosClientImplTest.SociosSimulado.class },
        webEnvironment = SpringBootTest.WebEnvironment.NONE,
        properties = "resilience4j.retry.configs.clientes.wait-duration=10ms")
@ImportAutoConfiguration({ JacksonAutoConfiguration.class, HttpMessageConvertersAutoConfiguration.class,
        RestClientAutoConfiguration.class, AopAutoConfiguration.class, RetryAutoConfiguration.class,
        CircuitBreakerAutoConfiguration.class })
class SociosClientImplTest {

    private static final String URL = "http://ms-socios:8081";
    private static final String PLENO = "22222222-2222-2222-2222-222222222222";
    private static final String MOROSO = "44444444-4444-4444-4444-444444444444";
    private static final String SUSPENDIDO = "55555555-5555-5555-5555-555555555555";
    private static final String INACTIVO = "aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa";
    private static final String NO_SOCIO = "66666666-6666-6666-6666-666666666666";
    private static final Instant TURNO = Instant.parse("2026-11-15T02:00:00Z");

    private static final String ELEGIBILIDAD_PLENO = """
            { "socioId": "22222222-2222-2222-2222-222222222222", "activo": true, "cuotaAlDia": true,
              "suspendidoHasta": null, "habilitado": true, "categoria": "PLENO", "cupoSemanal": 2 }""";

    private static final String ELEGIBILIDAD_PLENO_AVANZADA = """
            { "socioId": "22222222-2222-2222-2222-222222222222", "activo": true, "cuotaAlDia": true,
              "suspendidoHasta": null, "habilitado": false, "categoria": "PLENO", "cupoSemanal": 2 }""";

    private static final String ELEGIBILIDAD_MOROSO = """
            { "socioId": "44444444-4444-4444-4444-444444444444", "activo": true, "cuotaAlDia": false,
              "suspendidoHasta": null, "habilitado": true, "categoria": "PLENO", "cupoSemanal": 2 }""";

    private static final String ELEGIBILIDAD_SUSPENDIDO = """
            { "socioId": "55555555-5555-5555-5555-555555555555", "activo": true, "cuotaAlDia": true,
              "suspendidoHasta": "2026-12-01T12:00:00Z", "habilitado": true, "categoria": "PLENO", "cupoSemanal": 2 }""";

    private static final String ELEGIBILIDAD_INACTIVO = """
            { "socioId": "aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa", "activo": false, "cuotaAlDia": true,
              "suspendidoHasta": null, "habilitado": true, "categoria": "PLENO", "cupoSemanal": 2 }""";

    private static final String INASISTENCIA_PEDIDO = """
            { "reservaId": 42, "fecha": "2026-11-15T02:00:00Z", "motivo": "NO_ASISTIO" }""";

    private static final String INASISTENCIA_PRIMERA = """
            { "inasistenciasEnVentana": 1, "suspendido": false, "suspendidoHasta": null }""";

    private static final String ERROR_ELEGIBILIDAD_NO_SOCIO = """
            { "type": "https://club-astronomico.local/errores/no-encontrado", "title": "Recurso no encontrado",
              "status": 404, "detail": "No existe el socio 66666666-6666-6666-6666-666666666666",
              "instance": "/internal/socios/66666666-6666-6666-6666-666666666666/elegibilidad",
              "codigo": "SOCIO_NO_ENCONTRADO" }""";

    private static final String ERROR_INASISTENCIA_NO_SOCIO = """
            { "type": "https://club-astronomico.local/errores/no-encontrado", "title": "Recurso no encontrado",
              "status": 404, "detail": "No existe el socio 66666666-6666-6666-6666-666666666666",
              "instance": "/internal/socios/66666666-6666-6666-6666-666666666666/inasistencias",
              "codigo": "SOCIO_NO_ENCONTRADO" }""";

    private static final String ERROR_INASISTENCIA_CUERPO_INVALIDO = """
            { "type": "https://club-astronomico.local/errores/validacion", "title": "Datos de entrada inválidos",
              "status": 400, "detail": "Hay datos inválidos en el pedido",
              "instance": "/internal/socios/22222222-2222-2222-2222-222222222222/inasistencias",
              "codigo": "VALIDACION", "errores": [ { "campo": "motivo", "mensaje": "El motivo es obligatorio" } ] }""";

    private static final String ERROR_INASISTENCIA_SIN_SERVICIO = """
            { "type": "https://club-astronomico.local/errores/prohibido", "title": "Acceso prohibido",
              "status": 403, "detail": "No tiene permiso para realizar esta operación",
              "instance": "/internal/socios/22222222-2222-2222-2222-222222222222/inasistencias",
              "codigo": "PROHIBIDO" }""";

    /**
     * El RestClient.Builder de Spring Boot con la misma configuración que el bean clienteSocios, enganchado a un
     * servidor simulado. Se configura en el constructor para que el servidor y el cliente usen el mismo builder.
     */
    @TestConfiguration(proxyBeanMethods = false)
    static class SociosSimulado {

        private final RestClient.Builder builder;

        SociosSimulado(RestClient.Builder builder, OAuth2AuthorizedClientManager gestor) {
            this.builder = ClientesHttpConfig.configurar(builder, gestor, URL);
        }

        @Bean
        MockRestServiceServer servidor() {
            return MockRestServiceServer.bindTo(builder).build();
        }

        /** Depende del servidor para construirse después de bindTo (que cambia la fábrica de pedidos del builder). */
        @Bean
        RestClient clienteSocios(MockRestServiceServer servidor) {
            return builder.build();
        }
    }

    @MockitoBean
    private OAuth2AuthorizedClientManager gestor;

    @Autowired
    private SociosClient cliente;

    @Autowired
    private MockRestServiceServer servidor;

    @Autowired
    private CircuitBreakerRegistry circuitos;

    @BeforeEach
    void prepararTokenYCircuito() {
        when(gestor.authorize(any())).thenReturn(tokenDeServicio());
        circuitos.circuitBreaker("socios").reset();
    }

    @AfterEach
    void verificarYLimpiar() {
        servidor.verify();
        servidor.reset();
    }

    // --- Elegibilidad: los JSON del contrato llegan como Elegibilidad ---

    /** elegibilidad-pleno: sin habilitación, el parámetro no viaja. */
    @Test
    void sinHabilitacionNoMandaElParametroYLeeLaElegibilidad() {
        servidor.expect(once(), requestTo(URL + "/internal/socios/" + PLENO + "/elegibilidad"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(ELEGIBILIDAD_PLENO, MediaType.APPLICATION_JSON));

        assertThat(cliente.consultarElegibilidad(PLENO, null))
                .isEqualTo(new Elegibilidad(PLENO, true, true, null, true, CategoriaSocio.PLENO, 2));
    }

    /** elegibilidad-pleno-avanzada: la habilitación viaja como parámetro y habilitado llega en false. */
    @Test
    void conHabilitacionMandaElParametroYLeeHabilitadoFalse() {
        servidor.expect(once(), requestTo(URL + "/internal/socios/" + PLENO + "/elegibilidad?habilitacion=AVANZADA"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(ELEGIBILIDAD_PLENO_AVANZADA, MediaType.APPLICATION_JSON));

        assertThat(cliente.consultarElegibilidad(PLENO, TipoHabilitacion.AVANZADA).habilitado()).isFalse();
    }

    /** elegibilidad-suspendido: suspendidoHasta llega como Instant (R1 lo usa). */
    @Test
    void laSuspensionLlegaComoInstant() {
        servidor.expect(once(), requestTo(URL + "/internal/socios/" + SUSPENDIDO + "/elegibilidad"))
                .andRespond(withSuccess(ELEGIBILIDAD_SUSPENDIDO, MediaType.APPLICATION_JSON));

        assertThat(cliente.consultarElegibilidad(SUSPENDIDO, null).suspendidoHasta())
                .isEqualTo(Instant.parse("2026-12-01T12:00:00Z"));
    }

    /** elegibilidad-inactivo: un socio inactivo es 200 con activo en false, no un 404. */
    @Test
    void unSocioInactivoLlegaConActivoFalse() {
        servidor.expect(once(), requestTo(URL + "/internal/socios/" + INACTIVO + "/elegibilidad"))
                .andRespond(withSuccess(ELEGIBILIDAD_INACTIVO, MediaType.APPLICATION_JSON));

        assertThat(cliente.consultarElegibilidad(INACTIVO, null).activo()).isFalse();
    }

    /** elegibilidad-moroso: cuotaAlDia llega en false (R1). Compara el objeto entero porque el mapeo es a mano. */
    @Test
    void unSocioMorosoLlegaConCuotaAlDiaFalse() {
        servidor.expect(once(), requestTo(URL + "/internal/socios/" + MOROSO + "/elegibilidad"))
                .andRespond(withSuccess(ELEGIBILIDAD_MOROSO, MediaType.APPLICATION_JSON));

        assertThat(cliente.consultarElegibilidad(MOROSO, null))
                .isEqualTo(new Elegibilidad(MOROSO, true, false, null, true, CategoriaSocio.PLENO, 2));
    }

    // --- Respuesta incompleta (decisión 0022, punto 2): como cualquier otra falla, 4 intentos y 503 ---

    /** Sin el DTO, un boolean ausente sería false y un int ausente sería 0: un R1, R2 o R3 que no es el real. */
    @ParameterizedTest(name = "sin {0}")
    @ValueSource(strings = { "socioId", "activo", "cuotaAlDia", "habilitado", "categoria", "cupoSemanal" })
    void unCampoObligatorioQueFaltaEsServicioNoDisponible(String campo) {
        servidor.expect(times(4), requestTo(URL + "/internal/socios/" + PLENO + "/elegibilidad"))
                .andRespond(withSuccess(elegibilidadPleno(campos -> campos.remove(campo)), MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> cliente.consultarElegibilidad(PLENO, null))
                .isInstanceOf(ServicioNoDisponibleException.class)
                .cause().isInstanceOf(RestClientException.class)
                .hasMessage("ms-socios respondió la elegibilidad sin " + campo);
    }

    @ParameterizedTest(name = "{0} en null")
    @ValueSource(strings = { "socioId", "activo", "cuotaAlDia", "habilitado", "categoria", "cupoSemanal" })
    void unCampoObligatorioEnNullTambienEsServicioNoDisponible(String campo) {
        servidor.expect(times(4), requestTo(URL + "/internal/socios/" + PLENO + "/elegibilidad"))
                .andRespond(withSuccess(elegibilidadPleno(campos -> campos.put(campo, null)), MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> cliente.consultarElegibilidad(PLENO, null))
                .isInstanceOf(ServicioNoDisponibleException.class)
                .cause().isInstanceOf(RestClientException.class)
                .hasMessage("ms-socios respondió la elegibilidad sin " + campo);
    }

    /** suspendidoHasta es el único que puede faltar: sin suspensión vigente es null (elegibilidad-pleno lo trae en null). */
    @Test
    void sinSuspendidoHastaEsUnSocioSinSuspension() {
        servidor.expect(once(), requestTo(URL + "/internal/socios/" + PLENO + "/elegibilidad"))
                .andRespond(withSuccess(elegibilidadPleno(campos -> campos.remove("suspendidoHasta")),
                        MediaType.APPLICATION_JSON));

        assertThat(cliente.consultarElegibilidad(PLENO, null))
                .isEqualTo(new Elegibilidad(PLENO, true, true, null, true, CategoriaSocio.PLENO, 2));
    }

    /** Valor límite: un 0 escrito en el JSON es un dato, no un campo ausente. Qué hace R2 con él lo decide D. */
    @Test
    void unCupoCeroQueLlegaEnElJsonSeRespeta() {
        servidor.expect(once(), requestTo(URL + "/internal/socios/" + PLENO + "/elegibilidad"))
                .andRespond(withSuccess(elegibilidadPleno(campos -> campos.put("cupoSemanal", 0)),
                        MediaType.APPLICATION_JSON));

        assertThat(cliente.consultarElegibilidad(PLENO, null).cupoSemanal()).isZero();
    }

    @Test
    void unaRespuestaSinCuerpoEsServicioNoDisponible() {
        servidor.expect(times(4), requestTo(URL + "/internal/socios/" + PLENO + "/elegibilidad"))
                .andRespond(withSuccess());

        assertThatThrownBy(() -> cliente.consultarElegibilidad(PLENO, null))
                .isInstanceOf(ServicioNoDisponibleException.class)
                .cause().isInstanceOf(RestClientException.class)
                .hasMessage("ms-socios respondió sin cuerpo la elegibilidad");
    }

    // --- Inasistencias: el cuerpo de A.3, con la fecha en ISO-8601 ---

    /**
     * inasistencia-pedido, con la respuesta 201 de inasistencia-primera. Comparación estricta: si la fecha viajara
     * como número, falla. Es POST, así que lleva el token de servicio (decisión 0006, punto 2).
     */
    @Test
    void registrarInasistenciaMandaElCuerpoDelContratoConLaFechaIso() {
        servidor.expect(once(), requestTo(URL + "/internal/socios/" + PLENO + "/inasistencias"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer token-servicio"))
                .andExpect(content().json(INASISTENCIA_PEDIDO, true))
                .andRespond(withStatus(HttpStatus.CREATED).contentType(MediaType.APPLICATION_JSON)
                        .body(INASISTENCIA_PRIMERA));

        cliente.registrarInasistencia(PLENO, 42L, TURNO, MotivoInasistencia.NO_ASISTIO);
    }

    /** inasistencia-repetida: el 200 de una reservaId ya registrada tampoco es un error. */
    @Test
    void unaInasistenciaRepetidaNoEsError() {
        servidor.expect(once(), requestTo(URL + "/internal/socios/" + PLENO + "/inasistencias"))
                .andRespond(withSuccess(INASISTENCIA_PRIMERA, MediaType.APPLICATION_JSON));

        cliente.registrarInasistencia(PLENO, 42L, TURNO, MotivoInasistencia.NO_ASISTIO);
    }

    // --- 404: SOCIO_NO_ENCONTRADO, sin reintentar (decisiones 0013 y 0014, punto 5) ---

    /** error-elegibilidad-no-socio. */
    @Test
    void un404EnLaElegibilidadEsSocioNoEncontradoEnUnSoloIntento() {
        servidor.expect(once(), requestTo(URL + "/internal/socios/" + NO_SOCIO + "/elegibilidad"))
                .andRespond(problema(HttpStatus.NOT_FOUND, ERROR_ELEGIBILIDAD_NO_SOCIO));

        assertThatThrownBy(() -> cliente.consultarElegibilidad(NO_SOCIO, null))
                .isInstanceOf(SocioNoEncontradoException.class)
                .hasMessage("No existe el socio " + NO_SOCIO)
                .extracting("codigo").isEqualTo("SOCIO_NO_ENCONTRADO");
    }

    /** error-inasistencia-no-socio. */
    @Test
    void un404AlRegistrarLaInasistenciaEsSocioNoEncontradoEnUnSoloIntento() {
        servidor.expect(once(), requestTo(URL + "/internal/socios/" + NO_SOCIO + "/inasistencias"))
                .andRespond(problema(HttpStatus.NOT_FOUND, ERROR_INASISTENCIA_NO_SOCIO));

        assertThatThrownBy(() -> cliente.registrarInasistencia(NO_SOCIO, 42L, TURNO, MotivoInasistencia.NO_ASISTIO))
                .isInstanceOf(SocioNoEncontradoException.class)
                .hasMessage("No existe el socio " + NO_SOCIO);
    }

    // --- Caídas: 4 intentos y 503 ---

    @Test
    void un503SeReintentaCuatroVecesYTerminaEnServicioNoDisponible() {
        servidor.expect(times(4), requestTo(URL + "/internal/socios/" + PLENO + "/elegibilidad"))
                .andRespond(withServiceUnavailable());

        assertThatThrownBy(() -> cliente.consultarElegibilidad(PLENO, null))
                .isInstanceOf(ServicioNoDisponibleException.class)
                .extracting("codigo").isEqualTo("SERVICIO_NO_DISPONIBLE");
    }

    @Test
    void unTimeoutAlRegistrarSeReintentaCuatroVecesYTerminaEnServicioNoDisponible() {
        servidor.expect(times(4), requestTo(URL + "/internal/socios/" + PLENO + "/inasistencias"))
                .andRespond(withException(new SocketTimeoutException("Read timed out")));

        assertThatThrownBy(() -> cliente.registrarInasistencia(PLENO, 42L, TURNO, MotivoInasistencia.NO_ASISTIO))
                .isInstanceOf(ServicioNoDisponibleException.class)
                .hasCauseInstanceOf(ResourceAccessException.class);
    }

    @Test
    void unaCaidaQueSeRecuperaEnElTercerIntentoNoEsError() {
        servidor.expect(times(2), requestTo(URL + "/internal/socios/" + PLENO + "/elegibilidad"))
                .andRespond(withServiceUnavailable());
        servidor.expect(once(), requestTo(URL + "/internal/socios/" + PLENO + "/elegibilidad"))
                .andRespond(withSuccess(ELEGIBILIDAD_PLENO, MediaType.APPLICATION_JSON));

        assertThat(cliente.consultarElegibilidad(PLENO, null).socioId()).isEqualTo(PLENO);
    }

    /** Keycloak caído: no se puede obtener el token de servicio del POST. También es un 503, no un 500. */
    @Test
    void sinTokenDeServicioEsServicioNoDisponible() {
        when(gestor.authorize(any())).thenThrow(new OAuth2AuthorizationException(new OAuth2Error("server_error")));

        assertThatThrownBy(() -> cliente.registrarInasistencia(PLENO, 42L, TURNO, MotivoInasistencia.NO_ASISTIO))
                .isInstanceOf(ServicioNoDisponibleException.class)
                .hasCauseInstanceOf(OAuth2AuthorizationException.class);
    }

    // --- Otros 4xx: un solo intento y sin traducir (500 en el manejador, decisión 0006, punto 5) ---

    /** error-inasistencia-cuerpo-invalido. */
    @Test
    void un400NoSeReintentaNiSeTraduce() {
        servidor.expect(once(), requestTo(URL + "/internal/socios/" + PLENO + "/inasistencias"))
                .andRespond(problema(HttpStatus.BAD_REQUEST, ERROR_INASISTENCIA_CUERPO_INVALIDO));

        assertThatThrownBy(() -> cliente.registrarInasistencia(PLENO, 42L, TURNO, null))
                .isInstanceOf(HttpClientErrorException.BadRequest.class);
    }

    /** error-inasistencia-sin-servicio. */
    @Test
    void un403NoSeReintentaNiSeTraduce() {
        servidor.expect(once(), requestTo(URL + "/internal/socios/" + PLENO + "/inasistencias"))
                .andRespond(problema(HttpStatus.FORBIDDEN, ERROR_INASISTENCIA_SIN_SERVICIO));

        assertThatThrownBy(() -> cliente.registrarInasistencia(PLENO, 42L, TURNO, MotivoInasistencia.NO_ASISTIO))
                .isInstanceOf(HttpClientErrorException.Forbidden.class);
    }

    // --- Circuit breaker ---

    /** Con el circuito abierto no se llama a ms-socios: 503 enseguida (el servidor no espera ningún pedido). */
    @Test
    void conElCircuitoAbiertoEsServicioNoDisponibleSinLlamar() {
        circuitos.circuitBreaker("socios").transitionToOpenState();

        assertThatThrownBy(() -> cliente.consultarElegibilidad(PLENO, null))
                .isInstanceOf(ServicioNoDisponibleException.class)
                .hasCauseInstanceOf(CallNotPermittedException.class);
    }

    /** Decisión 0006: diez 404 seguidos no abren el circuito; un sub inexistente no deja a todas sin servicio. */
    @Test
    void diezSociosInexistentesNoAbrenElCircuito() {
        servidor.expect(times(10), requestTo(URL + "/internal/socios/" + NO_SOCIO + "/elegibilidad"))
                .andRespond(problema(HttpStatus.NOT_FOUND, ERROR_ELEGIBILIDAD_NO_SOCIO));

        for (int i = 0; i < 10; i++) {
            assertThatThrownBy(() -> cliente.consultarElegibilidad(NO_SOCIO, null))
                    .isInstanceOf(SocioNoEncontradoException.class);
        }

        assertThat(circuitos.circuitBreaker("socios").getState()).isEqualTo(CircuitBreaker.State.CLOSED);
    }

    /** Cada intento fallido cuenta: tres pedidos con 4 intentos caídos abren el circuito en el décimo intento. */
    @Test
    void lasCaidasAbrenElCircuito() {
        servidor.expect(times(10), requestTo(URL + "/internal/socios/" + PLENO + "/elegibilidad"))
                .andRespond(withServiceUnavailable());

        for (int i = 0; i < 3; i++) {
            assertThatThrownBy(() -> cliente.consultarElegibilidad(PLENO, null))
                    .isInstanceOf(ServicioNoDisponibleException.class);
        }

        assertThat(circuitos.circuitBreaker("socios").getState()).isEqualTo(CircuitBreaker.State.OPEN);
    }

    /** Igual que lasCaidasAbrenElCircuito, pero con un 200 incompleto: la conversión está dentro del @CircuitBreaker. */
    @Test
    void lasElegibilidadesIncompletasAbrenElCircuito() {
        servidor.expect(times(10), requestTo(URL + "/internal/socios/" + PLENO + "/elegibilidad"))
                .andRespond(withSuccess(elegibilidadPleno(campos -> campos.remove("cupoSemanal")),
                        MediaType.APPLICATION_JSON));

        for (int i = 0; i < 3; i++) {
            assertThatThrownBy(() -> cliente.consultarElegibilidad(PLENO, null))
                    .isInstanceOf(ServicioNoDisponibleException.class);
        }

        assertThat(circuitos.circuitBreaker("socios").getState()).isEqualTo(CircuitBreaker.State.OPEN);
    }

    /**
     * Los campos de elegibilidad-pleno en un mapa, para sacar uno o ponerlo en null sin tocar el texto del JSON (un
     * replace sobre el texto se rompe con las comas). El orden es el del contrato.
     */
    private static String elegibilidadPleno(Consumer<Map<String, Object>> cambio) {
        Map<String, Object> campos = new LinkedHashMap<>();
        campos.put("socioId", PLENO);
        campos.put("activo", true);
        campos.put("cuotaAlDia", true);
        campos.put("suspendidoHasta", null);
        campos.put("habilitado", true);
        campos.put("categoria", "PLENO");
        campos.put("cupoSemanal", 2);
        cambio.accept(campos);
        try {
            return new ObjectMapper().writeValueAsString(campos);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }

    private static ResponseCreator problema(HttpStatus estado, String cuerpo) {
        return withStatus(estado).contentType(MediaType.APPLICATION_PROBLEM_JSON).body(cuerpo);
    }

    private static OAuth2AuthorizedClient tokenDeServicio() {
        ClientRegistration registro = ClientRegistration.withRegistrationId("club-servicio")
                .clientId("club-servicio")
                .authorizationGrantType(AuthorizationGrantType.CLIENT_CREDENTIALS)
                .tokenUri("http://keycloak:8080/realms/club/protocol/openid-connect/token")
                .build();
        Instant emitido = Instant.parse("2026-11-10T21:00:00Z");
        return new OAuth2AuthorizedClient(registro, "ms-observaciones", new OAuth2AccessToken(
                OAuth2AccessToken.TokenType.BEARER, "token-servicio", emitido, emitido.plusSeconds(300)));
    }
}
