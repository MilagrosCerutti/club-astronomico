package ar.edu.utn.frc.club.equipamiento.evento;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClient;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientManager;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.OAuth2AccessToken;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.RestClient;

import ar.edu.utn.frc.club.equipamiento.config.ClienteObservacionesConfig;
import ar.edu.utn.frc.club.equipamiento.equipo.EstadoEquipo;

/** Plan 3: con ms-observaciones detenido el evento sigue pendiente; al volver, se entrega y se marca. */
class ReintentoEventosTareaTest {

    private static final Instant AHORA = Instant.parse("2026-10-30T23:41:00Z");

    private final EventoPendienteRepository repositorio = mock(EventoPendienteRepository.class);
    private final ObservacionesClient observaciones = mock(ObservacionesClient.class);
    private final ReintentoEventosTarea tarea =
            new ReintentoEventosTarea(repositorio, observaciones, Clock.fixed(AHORA, ZoneOffset.UTC));

    private static EventoPendiente evento(Long equipoId) {
        return new EventoPendiente(UUID.randomUUID(), equipoId, EstadoEquipo.FUERA_DE_SERVICIO,
                MotivoEventoEquipo.DANIO, Instant.parse("2026-10-30T23:40:00Z"));
    }

    @Test
    void conRespuesta2xxElEventoQuedaEntregado() {
        EventoPendiente evento = evento(3L);
        when(repositorio.findByEntregadoFalseOrderByIdAsc()).thenReturn(List.of(evento));

        tarea.entregarPendientes();

        assertThat(evento.isEntregado()).isTrue();
        assertThat(evento.getEntregadoEn()).isEqualTo(AHORA);
        assertThat(evento.getIntentos()).isEqualTo(1);
        verify(repositorio).save(evento);
    }

    @Test
    void conUn5xxSiguePendienteConElIntentoYElError() {
        EventoPendiente evento = evento(3L);
        when(repositorio.findByEntregadoFalseOrderByIdAsc()).thenReturn(List.of(evento));
        doThrow(new HttpServerErrorException(HttpStatus.SERVICE_UNAVAILABLE)).when(observaciones).avisar(evento);

        tarea.entregarPendientes();

        assertThat(evento.isEntregado()).isFalse();
        assertThat(evento.getIntentos()).isEqualTo(1);
        assertThat(evento.getUltimoError()).isEqualTo("ms-observaciones respondió 503");
        verify(repositorio).save(evento);
    }

    @Test
    void siUnoFallaSeSigueConLosDemas() {
        EventoPendiente rechazado = evento(3L);
        EventoPendiente siguiente = evento(4L);
        when(repositorio.findByEntregadoFalseOrderByIdAsc()).thenReturn(List.of(rechazado, siguiente));
        doThrow(new HttpServerErrorException(HttpStatus.INTERNAL_SERVER_ERROR)).when(observaciones).avisar(rechazado);
        doNothing().when(observaciones).avisar(siguiente);

        tarea.entregarPendientes();

        assertThat(rechazado.isEntregado()).isFalse();
        assertThat(siguiente.isEntregado()).isTrue();
    }

    @Test
    void sinPendientesNoLlamaAMsObservaciones() {
        when(repositorio.findByEntregadoFalseOrderByIdAsc()).thenReturn(List.of());

        tarea.entregarPendientes();

        verify(observaciones, never()).avisar(any());
    }

    /**
     * ms-observaciones detenido de verdad: el cliente real apunta a un puerto donde no escucha nadie, así
     * que la conexión se rechaza (ResourceAccessException). El evento sigue pendiente y se reintenta;
     * cuando vuelve a responder, se entrega.
     */
    @Test
    void conMsObservacionesDetenidoSiguePendienteYSeEntregaAlVolver() {
        EventoPendiente evento = evento(3L);
        when(repositorio.findByEntregadoFalseOrderByIdAsc()).thenReturn(List.of(evento));
        ObservacionesClient clienteReal = new ObservacionesClient(ClienteObservacionesConfig
                .configurar(RestClient.builder(), gestorConToken(), "http://localhost:1").build());

        new ReintentoEventosTarea(repositorio, clienteReal, Clock.fixed(AHORA, ZoneOffset.UTC)).entregarPendientes();
        new ReintentoEventosTarea(repositorio, clienteReal, Clock.fixed(AHORA, ZoneOffset.UTC)).entregarPendientes();

        assertThat(evento.isEntregado()).isFalse();
        assertThat(evento.getIntentos()).isEqualTo(2);
        assertThat(evento.getUltimoError()).startsWith("ResourceAccessException");

        // ms-observaciones vuelve
        tarea.entregarPendientes();

        assertThat(evento.isEntregado()).isTrue();
        assertThat(evento.getIntentos()).isEqualTo(3);
        assertThat(evento.getUltimoError()).isNull();
    }

    private static OAuth2AuthorizedClientManager gestorConToken() {
        OAuth2AuthorizedClientManager gestor = mock(OAuth2AuthorizedClientManager.class);
        ClientRegistration registro = ClientRegistration.withRegistrationId("club-servicio")
                .clientId("club-servicio")
                .authorizationGrantType(AuthorizationGrantType.CLIENT_CREDENTIALS)
                .tokenUri("http://keycloak:8080/realms/club/protocol/openid-connect/token")
                .build();
        OAuth2AccessToken token = new OAuth2AccessToken(OAuth2AccessToken.TokenType.BEARER, "token-de-servicio",
                Instant.parse("2026-10-30T23:40:00Z"), Instant.parse("2026-10-30T23:45:00Z"));
        when(gestor.authorize(any())).thenReturn(new OAuth2AuthorizedClient(registro, "club-servicio", token));
        return gestor;
    }
}
