package ar.edu.utn.frc.club.commons.seguridad;

import java.util.Collection;
import java.util.List;
import java.util.Map;

import org.springframework.core.convert.converter.Converter;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

/**
 * Convierte el JWT de Keycloak en la autenticación de Spring (plan 2.2; decisión 0011, punto 3).
 * Keycloak pone los roles del realm en realm_access.roles, pero Spring, por defecto, solo lee el claim scope
 * (autoridades SCOPE_*): sin este conversor ningún hasRole funciona. A cada rol le antepone ROLE_ sin cambiarlo
 * (decisión 0007, punto 7). El nombre de la autenticación es el sub, que los servicios comparan con el dueño
 * de una reserva o de una inscripción (R15).
 * Cada servicio lo conecta en su SeguridadConfig: jwtAuthenticationConverter(new RolesRealmConverter()).
 */
public class RolesRealmConverter implements Converter<Jwt, AbstractAuthenticationToken> {

    @Override
    public AbstractAuthenticationToken convert(Jwt jwt) {
        return new JwtAuthenticationToken(jwt, roles(jwt), jwt.getSubject());
    }

    private static Collection<GrantedAuthority> roles(Jwt jwt) {
        Map<String, Object> realmAccess = jwt.getClaimAsMap("realm_access");
        if (realmAccess == null || !(realmAccess.get("roles") instanceof Collection<?> roles)) {
            return List.of();
        }
        return roles.stream()
                .map(rol -> (GrantedAuthority) new SimpleGrantedAuthority(Roles.PREFIJO + rol))
                .toList();
    }
}
