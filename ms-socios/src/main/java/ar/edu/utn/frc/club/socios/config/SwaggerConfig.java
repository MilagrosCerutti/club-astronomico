package ar.edu.utn.frc.club.socios.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import io.swagger.v3.oas.annotations.enums.SecuritySchemeType;
import io.swagger.v3.oas.annotations.security.SecurityScheme;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;

/**
 * Documentación de Swagger (plan 2.1; etapa 11 de 8.2). Declara el token JWT para que la interfaz
 * muestre "Authorize" y se pueda probar con token.
 */
@Configuration
@SecurityScheme(name = SwaggerConfig.ESQUEMA, type = SecuritySchemeType.HTTP, scheme = "bearer", bearerFormat = "JWT")
public class SwaggerConfig {

    static final String ESQUEMA = "bearer-jwt";

    @Bean
    public OpenAPI documentacion() {
        return new OpenAPI()
                .info(new Info().title("ms-socios").version("1.0.0")
                        .description("Socios, cuota, categoría, habilitaciones, inasistencias y suspensiones "
                                + "(dominio v4: R1, R3, R4 y el cupo de R2)."))
                // Todas las operaciones piden el token: las rutas públicas (health, Swagger) no son controllers
                .addSecurityItem(new SecurityRequirement().addList(ESQUEMA));
    }
}
