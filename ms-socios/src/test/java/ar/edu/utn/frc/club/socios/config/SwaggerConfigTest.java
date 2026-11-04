package ar.edu.utn.frc.club.socios.config;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** La traducción de @PreAuthorize a texto: los mismos casos que el SwaggerConfigTest de ms-equipamiento. */
class SwaggerConfigTest {

    @Test
    void hasRoleDaUnSoloRol() {
        assertThat(SwaggerConfig.describirPermiso("hasRole('COMISION')")).isEqualTo("Roles: COMISION");
    }

    @Test
    void hasAnyRoleDaLosRolesEnElMismoOrden() {
        assertThat(SwaggerConfig.describirPermiso("hasAnyRole('COMISION', 'INSTRUCTOR')"))
                .isEqualTo("Roles: COMISION, INSTRUCTOR");
    }

    @Test
    void isAuthenticatedYSinAnotacionSonCualquierUsuarioAutenticado() {
        assertThat(SwaggerConfig.describirPermiso("isAuthenticated()")).isEqualTo("Cualquier usuario autenticado");
        assertThat(SwaggerConfig.describirPermiso(null)).isEqualTo("Cualquier usuario autenticado");
    }

    /** "SOCIO si es él" no se reduce a "Roles: INSTRUCTOR, COMISION, SOCIO": se escondería la condición. */
    @Test
    void otraExpresionSeMuestraTalCualSinEsconderNada() {
        String propio = "hasAnyRole('INSTRUCTOR', 'COMISION') or (hasRole('SOCIO') and #id == authentication.name)";

        assertThat(SwaggerConfig.describirPermiso(propio)).isEqualTo("Permiso: " + propio);
    }
}
