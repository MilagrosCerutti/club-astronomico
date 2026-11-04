package ar.edu.utn.frc.club.observaciones.cliente.equipamiento;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.client.ExpectedCount.once;
import static org.springframework.test.web.client.ExpectedCount.times;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withBadRequest;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withResourceNotFound;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServiceUnavailable;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.net.SocketTimeoutException;
import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.autoconfigure.aop.AopAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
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
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import ar.edu.utn.frc.club.commons.error.RecursoNoEncontradoException;
import ar.edu.utn.frc.club.commons.error.ServicioNoDisponibleException;
import ar.edu.utn.frc.club.observaciones.cliente.socios.TipoHabilitacion;
import ar.edu.utn.frc.club.observaciones.config.ClientesHttpConfig;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.github.resilience4j.springboot3.circuitbreaker.autoconfigure.CircuitBreakerAutoConfiguration;
import io.github.resilience4j.springboot3.retry.autoconfigure.RetryAutoConfiguration;

/**
 * EquipamientoClient real contra un ms-equipamiento simulado, con los JSON de A.3 y Resilience4j activo con la
 * configuración de clientes.yml. Solo se acorta la espera entre intentos (los valores de A.7 los prueba
 * ClientesHttpConfigTest): 4 intentos siguen siendo 4.
 */
@SpringBootTest(classes = { EquipamientoClientImpl.class, EquipamientoHttp.class,
        EquipamientoClientImplTest.EquipamientoSimulado.class },
        webEnvironment = SpringBootTest.WebEnvironment.NONE,
        properties = "resilience4j.retry.configs.clientes.wait-duration=10ms")
@ImportAutoConfiguration({ AopAutoConfiguration.class, RetryAutoConfiguration.class,
        CircuitBreakerAutoConfiguration.class })
class EquipamientoClientImplTest {

    private static final String URL = "http://ms-equipamiento:8082";

    private static final String DOBSON_A = """
            { "id": 3, "nombre": "Dobson 200 mm A", "tipo": "TELESCOPIO", "estado": "OPERATIVO",
              "aptitud": "CIELO_PROFUNDO", "habilitacionRequerida": "BASICA", "umbralVientoKmh": 20.0,
              "horasUso": 12.5, "horasMantenimiento": 40.0 }""";

    private static final String PRINCIPAL = """
            { "id": 1, "nombre": "Telescopio principal 300 mm", "tipo": "TELESCOPIO", "estado": "OPERATIVO",
              "aptitud": "AMBAS", "habilitacionRequerida": "AVANZADA", "umbralVientoKmh": 25.0,
              "horasUso": 0.0, "horasMantenimiento": 40.0 }""";

    /** RestClient con la misma configuración que el bean clienteEquipamiento, enganchado a un servidor simulado. */
    @TestConfiguration(proxyBeanMethods = false)
    static class EquipamientoSimulado {

        @Bean
        OAuth2AuthorizedClientManager gestor() {
            return mock(OAuth2AuthorizedClientManager.class);
        }

        @Bean
        RestClient.Builder builderEquipamiento(OAuth2AuthorizedClientManager gestor) {
            return ClientesHttpConfig.configurar(RestClient.builder(), gestor, URL);
        }

        @Bean
        MockRestServiceServer servidor(RestClient.Builder builderEquipamiento) {
            return MockRestServiceServer.bindTo(builderEquipamiento).build();
        }

        /** Depende del servidor para construirse después de bindTo (que cambia la fábrica de pedidos del builder). */
        @Bean
        RestClient clienteEquipamiento(RestClient.Builder builderEquipamiento, MockRestServiceServer servidor) {
            return builderEquipamiento.build();
        }
    }

    @Autowired
    private EquipamientoClient cliente;

    @Autowired
    private MockRestServiceServer servidor;

    @Autowired
    private OAuth2AuthorizedClientManager gestor;

    @Autowired
    private CircuitBreakerRegistry circuitos;

    @BeforeEach
    void prepararTokenYCircuito() {
        reset(gestor);
        when(gestor.authorize(any())).thenReturn(tokenDeServicio());
        circuitos.circuitBreaker("equipamiento").reset();
    }

    @AfterEach
    void verificarYLimpiar() {
        servidor.verify();
        servidor.reset();
    }

    // --- Respuestas correctas (JSON de A.3) ---

    @Test
    void obtenerEquipoLeeElEquipoDTO() {
        servidor.expect(once(), requestTo(URL + "/internal/equipos/3")).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(DOBSON_A, MediaType.APPLICATION_JSON));

        Equipo equipo = cliente.obtenerEquipo(3L);

        assertThat(equipo).isEqualTo(new Equipo(3L, "Dobson 200 mm A", TipoEquipo.TELESCOPIO, EstadoEquipo.OPERATIVO,
                Aptitud.CIELO_PROFUNDO, TipoHabilitacion.BASICA, 20.0, 12.5, 40.0));
    }

    @Test
    void buscarOperativosMandaLosTresParametrosYDevuelveLaListaEnOrden() {
        servidor.expect(once(), requestTo(URL + "/internal/equipos?tipo=TELESCOPIO&aptitud=CIELO_PROFUNDO&estado=OPERATIVO"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("[" + PRINCIPAL + "," + DOBSON_A + "]", MediaType.APPLICATION_JSON));

        List<Equipo> equipos = cliente.buscarOperativos(TipoEquipo.TELESCOPIO, Aptitud.CIELO_PROFUNDO);

        assertThat(equipos).extracting(Equipo::id).containsExactly(1L, 3L);
    }

    @Test
    void buscarOperativosNoMandaLosParametrosNulos() {
        servidor.expect(once(), requestTo(URL + "/internal/equipos?estado=OPERATIVO"))
                .andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));

        assertThat(cliente.buscarOperativos(null, null)).isEmpty();
    }

    @Test
    void registrarHorasMandaElCuerpoDeA3() {
        servidor.expect(once(), requestTo(URL + "/internal/equipos/3/horas")).andExpect(method(HttpMethod.POST))
                .andExpect(content().json("{ \"reservaId\": 42, \"horas\": 2.5 }", true))
                .andRespond(withSuccess("{ \"equipoId\": 3, \"horasUso\": 40.0, \"estado\": \"EN_MANTENIMIENTO\" }",
                        MediaType.APPLICATION_JSON));

        cliente.registrarHoras(3L, 42L, 2.5);
    }

    @Test
    void reportarDanioMandaElCuerpoDeA3() {
        servidor.expect(once(), requestTo(URL + "/internal/equipos/3/danios")).andExpect(method(HttpMethod.POST))
                .andExpect(content().json("""
                        { "reservaId": 42, "reportadoPor": "22222222-2222-2222-2222-222222222222",
                          "descripcion": "El enfocador quedó trabado" }""", true))
                .andRespond(withStatus(HttpStatus.CREATED).contentType(MediaType.APPLICATION_JSON)
                        .body("{ \"danioId\": 9, \"equipoId\": 3, \"estado\": \"FUERA_DE_SERVICIO\" }"));

        cliente.reportarDanio(3L, 42L, "22222222-2222-2222-2222-222222222222", "El enfocador quedó trabado");
    }

    // --- 404: EQUIPO_NO_ENCONTRADO, sin reintentar ---

    @Test
    void un404EsEquipoNoEncontradoEnUnSoloIntento() {
        servidor.expect(once(), requestTo(URL + "/internal/equipos/99")).andRespond(withResourceNotFound());

        assertThatThrownBy(() -> cliente.obtenerEquipo(99L))
                .isInstanceOf(RecursoNoEncontradoException.class)
                .extracting("codigo").isEqualTo("EQUIPO_NO_ENCONTRADO");
    }

    @Test
    void un404AlRegistrarHorasTambienEsEquipoNoEncontrado() {
        servidor.expect(once(), requestTo(URL + "/internal/equipos/99/horas")).andRespond(withResourceNotFound());

        assertThatThrownBy(() -> cliente.registrarHoras(99L, 42L, 2.0))
                .isInstanceOf(RecursoNoEncontradoException.class)
                .extracting("codigo").isEqualTo("EQUIPO_NO_ENCONTRADO");
    }

    // --- Caídas: 4 intentos y 503 ---

    @Test
    void un503SeReintentaCuatroVecesYTerminaEnServicioNoDisponible() {
        servidor.expect(times(4), requestTo(URL + "/internal/equipos/3")).andRespond(withServiceUnavailable());

        assertThatThrownBy(() -> cliente.obtenerEquipo(3L))
                .isInstanceOf(ServicioNoDisponibleException.class)
                .extracting("codigo").isEqualTo("SERVICIO_NO_DISPONIBLE");
    }

    @Test
    void unTimeoutSeReintentaCuatroVecesYTerminaEnServicioNoDisponible() {
        servidor.expect(times(4), requestTo(URL + "/internal/equipos/3"))
                .andRespond(withException(new SocketTimeoutException("Read timed out")));

        assertThatThrownBy(() -> cliente.obtenerEquipo(3L))
                .isInstanceOf(ServicioNoDisponibleException.class)
                .hasCauseInstanceOf(ResourceAccessException.class);
    }

    @Test
    void unaCaidaQueSeRecuperaEnElTercerIntentoNoEsError() {
        servidor.expect(times(2), requestTo(URL + "/internal/equipos/3")).andRespond(withServiceUnavailable());
        servidor.expect(once(), requestTo(URL + "/internal/equipos/3"))
                .andRespond(withSuccess(DOBSON_A, MediaType.APPLICATION_JSON));

        assertThat(cliente.obtenerEquipo(3L).id()).isEqualTo(3L);
    }

    // --- Respuesta incompleta (decisión 0022): como cualquier otra falla, 4 intentos y 503 ---

    @Test
    void unNumeroQueFaltaNoSeLeeComoCeroSinoComoServicioNoDisponible() {
        servidor.expect(times(4), requestTo(URL + "/internal/equipos/3"))
                .andRespond(withSuccess(DOBSON_A.replace("\"umbralVientoKmh\": 20.0,", ""),
                        MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> cliente.obtenerEquipo(3L))
                .isInstanceOf(ServicioNoDisponibleException.class)
                .cause().isInstanceOf(RestClientException.class).hasMessageContaining("umbralVientoKmh");
    }

    @Test
    void unNumeroEnNullTambienEsServicioNoDisponible() {
        servidor.expect(times(4), requestTo(URL + "/internal/equipos/3"))
                .andRespond(withSuccess(DOBSON_A.replace("\"horasUso\": 12.5", "\"horasUso\": null"),
                        MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> cliente.obtenerEquipo(3L))
                .isInstanceOf(ServicioNoDisponibleException.class)
                .cause().hasMessageContaining("horasUso");
    }

    @Test
    void unCampoQueNoEsNumeroTambienEsObligatorio() {
        servidor.expect(times(4), requestTo(URL + "/internal/equipos/3"))
                .andRespond(withSuccess(DOBSON_A.replace("\"estado\": \"OPERATIVO\",", ""),
                        MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> cliente.obtenerEquipo(3L))
                .isInstanceOf(ServicioNoDisponibleException.class)
                .cause().hasMessageContaining("estado");
    }

    @Test
    void unEquipoIncompletoEnLaListaHaceFallarLaBusqueda() {
        servidor.expect(times(4), requestTo(URL + "/internal/equipos?estado=OPERATIVO"))
                .andRespond(withSuccess("[" + PRINCIPAL.replace("\"horasMantenimiento\": 40.0", "\"x\": 1") + ","
                        + DOBSON_A + "]", MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> cliente.buscarOperativos(null, null))
                .isInstanceOf(ServicioNoDisponibleException.class)
                .cause().hasMessageContaining("horasMantenimiento");
    }

    @Test
    void unCeroQueLlegaEnElJsonSeRespeta() {
        servidor.expect(once(), requestTo(URL + "/internal/equipos/1"))
                .andRespond(withSuccess(PRINCIPAL, MediaType.APPLICATION_JSON));

        assertThat(cliente.obtenerEquipo(1L).horasUso()).isZero();
    }

    /** Keycloak caído: no se puede obtener el token de servicio. También es un 503, no un 500. */
    @Test
    void sinTokenDeServicioEsServicioNoDisponible() {
        when(gestor.authorize(any())).thenThrow(new OAuth2AuthorizationException(new OAuth2Error("server_error")));

        assertThatThrownBy(() -> cliente.registrarHoras(3L, 42L, 2.0))
                .isInstanceOf(ServicioNoDisponibleException.class)
                .hasCauseInstanceOf(OAuth2AuthorizationException.class);
    }

    // --- 409 MODIFICACION_CONCURRENTE (decisión 0003, punto 7) ---

    @Test
    void elConflictoConcurrenteSeReintentaYElSegundoIntentoPasa() {
        servidor.expect(once(), requestTo(URL + "/internal/equipos/3/horas")).andRespond(conflicto("MODIFICACION_CONCURRENTE"));
        servidor.expect(once(), requestTo(URL + "/internal/equipos/3/horas"))
                .andRespond(withSuccess("{ \"equipoId\": 3, \"horasUso\": 14.5, \"estado\": \"OPERATIVO\" }",
                        MediaType.APPLICATION_JSON));

        cliente.registrarHoras(3L, 42L, 2.0);
    }

    @Test
    void elConflictoConcurrenteEnUnDanioTambienSeReintenta() {
        servidor.expect(once(), requestTo(URL + "/internal/equipos/3/danios")).andRespond(conflicto("MODIFICACION_CONCURRENTE"));
        servidor.expect(once(), requestTo(URL + "/internal/equipos/3/danios"))
                .andRespond(withStatus(HttpStatus.CREATED).contentType(MediaType.APPLICATION_JSON)
                        .body("{ \"danioId\": 9, \"equipoId\": 3, \"estado\": \"FUERA_DE_SERVICIO\" }"));

        cliente.reportarDanio(3L, 42L, "22222222-2222-2222-2222-222222222222", "El enfocador quedó trabado");
    }

    /** Decisión 0006: agotados los intentos, para quien cierra es lo mismo que una caída. */
    @Test
    void elConflictoConcurrenteCuatroVecesTerminaEnServicioNoDisponible() {
        servidor.expect(times(4), requestTo(URL + "/internal/equipos/3/horas")).andRespond(conflicto("MODIFICACION_CONCURRENTE"));

        assertThatThrownBy(() -> cliente.registrarHoras(3L, 42L, 2.0))
                .isInstanceOf(ServicioNoDisponibleException.class)
                .hasCauseInstanceOf(ModificacionConcurrenteException.class);
    }

    // --- Otros 4xx: un solo intento y sin traducir (500 en el manejador, decisión 0006) ---

    @Test
    void otro409NoSeReintentaNiSeTraduce() {
        servidor.expect(once(), requestTo(URL + "/internal/equipos/3/horas")).andRespond(conflicto("TRANSICION_INVALIDA"));

        assertThatThrownBy(() -> cliente.registrarHoras(3L, 42L, 2.0))
                .isInstanceOf(HttpClientErrorException.Conflict.class);
    }

    @Test
    void un400NoSeReintentaNiSeTraduce() {
        servidor.expect(once(), requestTo(URL + "/internal/equipos/3/horas")).andRespond(withBadRequest());

        assertThatThrownBy(() -> cliente.registrarHoras(3L, 42L, -1.0))
                .isInstanceOf(HttpClientErrorException.BadRequest.class);
    }

    // --- Circuit breaker ---

    /** Con el circuito abierto no se llama a ms-equipamiento: 503 enseguida (el servidor no espera ningún pedido). */
    @Test
    void conElCircuitoAbiertoEsServicioNoDisponibleSinLlamar() {
        circuitos.circuitBreaker("equipamiento").transitionToOpenState();

        assertThatThrownBy(() -> cliente.obtenerEquipo(3L))
                .isInstanceOf(ServicioNoDisponibleException.class)
                .hasCauseInstanceOf(CallNotPermittedException.class);
    }

    /** Decisión 0006: diez 404 seguidos no abren el circuito; un equipo inexistente no deja a todas sin servicio. */
    @Test
    void diezEquiposInexistentesNoAbrenElCircuito() {
        servidor.expect(times(10), requestTo(URL + "/internal/equipos/99")).andRespond(withResourceNotFound());

        for (int i = 0; i < 10; i++) {
            assertThatThrownBy(() -> cliente.obtenerEquipo(99L)).isInstanceOf(RecursoNoEncontradoException.class);
        }

        assertThat(circuitos.circuitBreaker("equipamiento").getState()).isEqualTo(CircuitBreaker.State.CLOSED);
    }

    /** Cada intento fallido cuenta: tres pedidos con 4 intentos caídos (12 fallas) abren el circuito. */
    @Test
    void lasCaidasAbrenElCircuito() {
        servidor.expect(times(10), requestTo(URL + "/internal/equipos/3")).andRespond(withServiceUnavailable());

        for (int i = 0; i < 3; i++) {
            assertThatThrownBy(() -> cliente.obtenerEquipo(3L)).isInstanceOf(ServicioNoDisponibleException.class);
        }

        assertThat(circuitos.circuitBreaker("equipamiento").getState()).isEqualTo(CircuitBreaker.State.OPEN);
    }

    private static org.springframework.test.web.client.ResponseCreator conflicto(String codigo) {
        return withStatus(HttpStatus.CONFLICT).contentType(MediaType.APPLICATION_PROBLEM_JSON).body("""
                { "type": "about:blank", "title": "Conflicto", "status": 409, "detail": "El equipo cambió",
                  "instance": "/internal/equipos/3/horas", "codigo": "%s" }""".formatted(codigo));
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
