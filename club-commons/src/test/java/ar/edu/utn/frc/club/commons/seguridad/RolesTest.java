package ar.edu.utn.frc.club.commons.seguridad;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.authorization.AuthorityAuthorizationManager;

class RolesTest {

    /** Si alguien renombra una constante, deja de coincidir con el realm y falla acá. */
    @Test
    void losCincoRolesTienenElNombreDelRealm() {
        assertThat(new String[] { Roles.SOCIO, Roles.INSTRUCTOR, Roles.COMISION, Roles.VISITANTE, Roles.SERVICIO })
                .containsExactly("SOCIO", "INSTRUCTOR", "COMISION", "VISITANTE", "SERVICIO");
    }

    /** El prefijo es el que espera hasRole de Spring: con otro, ningún @PreAuthorize pasaría. */
    @Test
    void hasRoleReconoceUnaAutoridadConElPrefijo() {
        TestingAuthenticationToken socio = new TestingAuthenticationToken("sub", null, Roles.PREFIJO + Roles.SOCIO);

        assertThat(AuthorityAuthorizationManager.hasRole(Roles.SOCIO).authorize(() -> socio, new Object()).isGranted())
                .isTrue();
    }
}
