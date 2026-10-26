package ar.edu.utn.frc.club.observaciones.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import io.swagger.v3.oas.annotations.enums.SecuritySchemeType;
import io.swagger.v3.oas.annotations.security.SecurityScheme;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;

/**
 * Documentación de Swagger (plan 2.1). Declara el token JWT para que la interfaz muestre "Authorize".
 * Es la única de ms-observaciones: las demás documentan con @Tag y @Operation en sus controllers (decisión 0005, punto 10).
 */
@Configuration
@SecurityScheme(name = SwaggerConfig.ESQUEMA, type = SecuritySchemeType.HTTP, scheme = "bearer", bearerFormat = "JWT")
public class SwaggerConfig {

    static final String ESQUEMA = "bearer-jwt";

    @Bean
    public OpenAPI documentacion() {
        return new OpenAPI()
                .info(new Info().title("ms-observaciones").version("1.0.0")
                        .description("Catálogo, reservas, factibilidad, cierre, reasignación y noches públicas (dominio v4)."))
                // Todas las operaciones piden el token: las rutas públicas (health, Swagger) no son controllers
                .addSecurityItem(new SecurityRequirement().addList(ESQUEMA));
    }
}
