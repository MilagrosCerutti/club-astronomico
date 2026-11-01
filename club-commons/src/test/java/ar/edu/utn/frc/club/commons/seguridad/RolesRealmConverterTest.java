package ar.edu.utn.frc.club.commons.seguridad;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.authorization.AuthorityAuthorizationManager;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

/**
 * El Jwt se arma a mano con los claims que pone Keycloak, sub y realm_access.roles (documento 01, secciones 6 y 13):
 * no hace falta un Keycloak real.
 */
class RolesRealmConverterTest {

    private static final String SUB_SOCIO_PLENO = "22222222-2222-2222-2222-222222222222";

    private final RolesRealmConverter conversor = new RolesRealmConverter();

    private static Jwt.Builder token() {
        return Jwt.withTokenValue("token")
                .header("alg", "RS256")
                .subject(SUB_SOCIO_PLENO)
                .issuedAt(Instant.parse("2026-10-25T12:00:00Z"))
                .expiresAt(Instant.parse("2026-10-25T12:05:00Z"));
    }

    private static Jwt conRoles(String... roles) {
        return token().claim("realm_access", Map.of("roles", List.of(roles))).build();
    }

    private static List<String> autoridades(AbstractAuthenticationToken autenticacion) {
        return autenticacion.getAuthorities().stream().map(GrantedAuthority::getAuthority).toList();
    }

    /** Los roles de un socio de prueba: el suyo, VISITANTE y los que agrega Keycloak (decisión 0007, punto 7). */
    @Test
    void anteponeRoleACadaRolSinCambiarloNiFiltrarlo() {
        Jwt jwt = conRoles("SOCIO", "VISITANTE", "offline_access", "uma_authorization", "default-roles-club");

        assertThat(autoridades(conversor.convert(jwt))).containsExactlyInAnyOrder(
                "ROLE_SOCIO", "ROLE_VISITANTE", "ROLE_offline_access", "ROLE_uma_authorization",
                "ROLE_default-roles-club");
    }

    /** El token de club-servicio trae solo SERVICIO (decisión 0007, punto 3). */
    @Test
    void elTokenDeServicioTieneSoloRoleServicio() {
        assertThat(autoridades(conversor.convert(conRoles("SERVICIO")))).containsExactly("ROLE_SERVICIO");
    }

    /** R15: los servicios comparan este nombre con el dueño de la reserva o de la inscripción. */
    @Test
    void elNombreDeLaAutenticacionEsElSub() {
        assertThat(conversor.convert(conRoles("SOCIO")).getName()).isEqualTo(SUB_SOCIO_PLENO);
    }

    @Test
    void laAutenticacionGuardaElTokenYQuedaAutenticada() {
        Jwt jwt = conRoles("SOCIO");

        AbstractAuthenticationToken autenticacion = conversor.convert(jwt);

        assertThat(autenticacion).isInstanceOf(JwtAuthenticationToken.class);
        assertThat(((JwtAuthenticationToken) autenticacion).getToken()).isSameAs(jwt);
        assertThat(autenticacion.isAuthenticated()).isTrue();
    }

    /** Con el conversor por defecto de Spring saldrían SCOPE_openid, SCOPE_profile...: este no los agrega. */
    @Test
    void ignoraElClaimScope() {
        Jwt jwt = token().claim("scope", "openid profile email")
                .claim("realm_access", Map.of("roles", List.of("SOCIO"))).build();

        assertThat(autoridades(conversor.convert(jwt))).containsExactly("ROLE_SOCIO");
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

    @Test
    void conLaListaDeRolesVaciaNoHayRoles() {
        assertThat(conversor.convert(conRoles()).getAuthorities()).isEmpty();
    }

    /** Lo que importa al final: con el token convertido, hasRole('SOCIO') pasa y hasRole('INSTRUCTOR') no. */
    @Test
    void hasRoleFuncionaConLosRolesConvertidos() {
        AbstractAuthenticationToken socio = conversor.convert(conRoles("SOCIO", "VISITANTE"));

        assertThat(AuthorityAuthorizationManager.hasRole("SOCIO").authorize(() -> socio, new Object()).isGranted())
                .isTrue();
        assertThat(AuthorityAuthorizationManager.hasRole("INSTRUCTOR").authorize(() -> socio, new Object()).isGranted())
                .isFalse();
    }
}
