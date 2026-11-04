package ar.edu.utn.frc.club.socios.config;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springdoc.core.customizers.OperationCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.access.prepost.PreAuthorize;

import io.swagger.v3.oas.annotations.enums.SecuritySchemeType;
import io.swagger.v3.oas.annotations.security.SecurityScheme;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;

/**
 * Documentación de Swagger (plan 2.1; etapa 11 de 8.2). Declara el token JWT, para que la interfaz muestre "Authorize",
 * y escribe en cada endpoint qué roles lo pueden usar. El personalizador de roles es una copia del de ms-equipamiento
 * (documento 04 de B, sección 6): no está en commons, porque commons tendría que depender de springdoc solo para esto.
 */
@Configuration
@SecurityScheme(name = SwaggerConfig.ESQUEMA, type = SecuritySchemeType.HTTP, scheme = "bearer", bearerFormat = "JWT")
public class SwaggerConfig {

    static final String ESQUEMA = "bearer-jwt";
    static final String AUTENTICADO = "Cualquier usuario autenticado";

    /** La expresión entera es hasRole(...) o hasAnyRole(...), sin nada antes ni después. */
    private static final Pattern SOLO_ROLES = Pattern.compile("has(Any)?Role\\(([^()]*)\\)");

    /** Lo que está entre comillas simples: 'SOCIO' → SOCIO. */
    private static final Pattern ENTRE_COMILLAS = Pattern.compile("'([^']+)'");

    @Bean
    public OpenAPI documentacion() {
        return new OpenAPI()
                .info(new Info().title("ms-socios").version("1.0.0")
                        .description("Socios, cuota, categoría, habilitaciones, inasistencias y suspensiones "
                                + "(dominio v4: R1, R3, R4 y el cupo de R2)."))
                // Todas las operaciones piden el token: las rutas públicas (health, Swagger) no son controllers
                .addSecurityItem(new SecurityRequirement().addList(ESQUEMA));
    }

    /**
     * Agrega a la descripción de cada endpoint los roles de su @PreAuthorize. Sale de la misma anotación que aplica el
     * permiso, así que la documentación no puede quedar distinta del código. springdoc lo llama una vez por cada método
     * de controller mientras arma la documentación.
     */
    @Bean
    public OperationCustomizer rolesEnLaDescripcion() {
        return (operacion, metodo) -> {
            PreAuthorize permiso = metodo.getMethodAnnotation(PreAuthorize.class);
            String roles = describirPermiso(permiso == null ? null : permiso.value());
            String descripcion = operacion.getDescription();
            operacion.setDescription(descripcion == null ? roles : descripcion + "\n\n" + roles);
            return operacion;
        };
    }

    /**
     * Pasa la expresión de @PreAuthorize a texto:
     * - sin @PreAuthorize o "isAuthenticated()" → "Cualquier usuario autenticado" (SeguridadConfig ya exige el token);
     * - si la expresión entera es "hasRole('X')" o "hasAnyRole('X', 'Y')" → "Roles: X, Y": se toma cada texto entre
     *   comillas simples;
     * - cualquier otra expresión (por ejemplo, un rol combinado con "SOCIO si es él") se muestra tal cual, para no
     *   esconder una parte del permiso.
     */
    static String describirPermiso(String expresion) {
        if (expresion == null || expresion.equals("isAuthenticated()")) {
            return AUTENTICADO;
        }
        Matcher soloRoles = SOLO_ROLES.matcher(expresion);
        if (!soloRoles.matches()) {
            return "Permiso: " + expresion;
        }
        List<String> roles = new ArrayList<>();
        Matcher rol = ENTRE_COMILLAS.matcher(soloRoles.group(2));
        while (rol.find()) {
            roles.add(rol.group(1));
        }
        return "Roles: " + String.join(", ", roles);
    }
}
