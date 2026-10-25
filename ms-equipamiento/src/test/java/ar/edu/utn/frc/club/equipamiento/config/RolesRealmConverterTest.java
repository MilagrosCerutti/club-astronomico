package ar.edu.utn.frc.club.equipamiento.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;

class RolesRealmConverterTest {

    private final RolesRealmConverter conversor = new RolesRealmConverter();

    private static Jwt.Builder token() {
        return Jwt.withTokenValue("token")
                .header("alg", "RS256")
                .subject("66666666-6666-6666-6666-666666666666")
                .issuedAt(Instant.parse("2026-10-25T12:00:00Z"))
                .expiresAt(Instant.parse("2026-10-25T12:05:00Z"));
    }

    @Test
    void convierteLosRolesDelRealmEnRoleConPrefijo() {
        Jwt jwt = token().claim("realm_access", Map.of("roles", List.of("INSTRUCTOR", "VISITANTE"))).build();

        AbstractAuthenticationToken autenticacion = conversor.convert(jwt);

        assertThat(autenticacion.getAuthorities()).extracting(GrantedAuthority::getAuthority)
                .containsExactlyInAnyOrder("ROLE_INSTRUCTOR", "ROLE_VISITANTE");
    }

    @Test
    void elNombreDeLaAutenticacionEsElSub() {
        Jwt jwt = token().claim("realm_access", Map.of("roles", List.of("SOCIO"))).build();

        assertThat(conversor.convert(jwt).getName()).isEqualTo("66666666-6666-6666-6666-666666666666");
    }

    @Test
    void sinRealmAccessNoHayRoles() {
        assertThat(conversor.convert(token().claim("scope", "openid").build()).getAuthorities()).isEmpty();
    }

    @Test
    void realmAccessSinRolesNoHayRoles() {
        Jwt jwt = token().claim("realm_access", Map.of("otro", "x")).build();

        assertThat(conversor.convert(jwt).getAuthorities()).isEmpty();
    }
}
