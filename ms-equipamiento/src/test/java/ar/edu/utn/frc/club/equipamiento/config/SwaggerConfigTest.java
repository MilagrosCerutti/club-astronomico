package ar.edu.utn.frc.club.equipamiento.config;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** La traducción de @PreAuthorize a texto (documento 04, sección 6). */
class SwaggerConfigTest {

    @Test
    void hasRoleDaUnSoloRol() {
        assertThat(SwaggerConfig.describirPermiso("hasRole('INSTRUCTOR')")).isEqualTo("Roles: INSTRUCTOR");
    }

    @Test
    void hasAnyRoleDaLosRolesEnElMismoOrden() {
        assertThat(SwaggerConfig.describirPermiso("hasAnyRole('SOCIO', 'INSTRUCTOR', 'COMISION')"))
                .isEqualTo("Roles: SOCIO, INSTRUCTOR, COMISION");
    }

    @Test
    void isAuthenticatedYSinAnotacionSonCualquierUsuarioAutenticado() {
        assertThat(SwaggerConfig.describirPermiso("isAuthenticated()")).isEqualTo("Cualquier usuario autenticado");
        assertThat(SwaggerConfig.describirPermiso(null)).isEqualTo("Cualquier usuario autenticado");
    }

    /** Un rol con una condición de propiedad no se reduce a "Roles: SOCIO": se escondería la condición. */
    @Test
    void otraExpresionSeMuestraTalCualSinEsconderNada() {
        assertThat(SwaggerConfig.describirPermiso("hasRole('SOCIO') and #id == authentication.name"))
                .isEqualTo("Permiso: hasRole('SOCIO') and #id == authentication.name");
        assertThat(SwaggerConfig.describirPermiso("@propiedad.esDueno(#id)"))
                .isEqualTo("Permiso: @propiedad.esDueno(#id)");
    }

    /** El 403 se documenta solo si el permiso pide algo más que el token (documento 14, sección 4.4). */
    @Test
    void pideUnRolSoloSiHayAlgoMasQueElToken() {
        assertThat(SwaggerConfig.pideUnRol("hasRole('INSTRUCTOR')")).isTrue();
        assertThat(SwaggerConfig.pideUnRol("hasRole('SOCIO') and #id == authentication.name")).isTrue();
        assertThat(SwaggerConfig.pideUnRol("isAuthenticated()")).isFalse();
        assertThat(SwaggerConfig.pideUnRol(null)).isFalse();
    }
}
