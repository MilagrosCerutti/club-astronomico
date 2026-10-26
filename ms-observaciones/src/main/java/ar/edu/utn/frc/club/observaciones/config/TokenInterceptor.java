package ar.edu.utn.frc.club.observaciones.config;

import java.io.IOException;

import org.springframework.http.HttpMethod;
import org.springframework.http.HttpRequest;
import org.springframework.http.client.ClientHttpRequestExecution;
import org.springframework.http.client.ClientHttpRequestInterceptor;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientManager;
import org.springframework.security.oauth2.client.web.client.OAuth2ClientHttpRequestInterceptor;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

/**
 * Elige el token de cada llamada a ms-socios y ms-equipamiento (plan 2.2; decisión 0006).
 * En A.3 las consultas son exactamente los GET y las acciones del sistema, exactamente los POST:
 * <ul>
 *   <li>GET con una persona autenticada en el pedido actual: se reenvía su JWT.</li>
 *   <li>GET sin persona (tarea programada) y cualquier otro método: token de club-servicio.</li>
 * </ul>
 */
class TokenInterceptor implements ClientHttpRequestInterceptor {

    static final String REGISTRO = "club-servicio";

    /**
     * Dueño fijo del token de servicio. Por defecto Spring lo guarda a nombre de quien esté autenticado,
     * y como un registrarHoras ocurre dentro del pedido de una socia, habría un token de servicio por persona.
     */
    static final Authentication SERVICIO = new AnonymousAuthenticationToken("ms-observaciones", "ms-observaciones",
            AuthorityUtils.createAuthorityList("ROLE_ANONYMOUS"));

    private final OAuth2ClientHttpRequestInterceptor tokenServicio;

    TokenInterceptor(OAuth2AuthorizedClientManager gestor) {
        // Pide (o reutiliza hasta que vence) el token de club-servicio y lo agrega como "Authorization: Bearer ..."
        tokenServicio = new OAuth2ClientHttpRequestInterceptor(gestor);
        tokenServicio.setClientRegistrationIdResolver(pedido -> REGISTRO);
        tokenServicio.setPrincipalResolver(pedido -> SERVICIO);
    }

    @Override
    public ClientHttpResponse intercept(HttpRequest pedido, byte[] cuerpo, ClientHttpRequestExecution ejecucion)
            throws IOException {
        // RestClient es síncrono: la llamada corre en el hilo del pedido, donde está el contexto de seguridad
        if (HttpMethod.GET.equals(pedido.getMethod())
                && SecurityContextHolder.getContext().getAuthentication() instanceof JwtAuthenticationToken persona) {
            pedido.getHeaders().setBearerAuth(persona.getToken().getTokenValue());
            return ejecucion.execute(pedido, cuerpo);
        }
        return tokenServicio.intercept(pedido, cuerpo, ejecucion);
    }
}
