package ar.edu.utn.frc.club.equipamiento.config;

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
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.media.ArraySchema;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.IntegerSchema;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.ObjectSchema;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.media.StringSchema;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.responses.ApiResponses;
import io.swagger.v3.oas.models.security.SecurityRequirement;

/**
 * Documentación de Swagger (plan 2.1; etapa 11 de 8.2). Declara el token JWT, para que la interfaz
 * muestre el botón "Authorize", y escribe en cada endpoint qué roles lo pueden usar y qué errores devuelve.
 */
@Configuration
@SecurityScheme(name = SwaggerConfig.ESQUEMA, type = SecuritySchemeType.HTTP, scheme = "bearer", bearerFormat = "JWT")
public class SwaggerConfig {

    static final String ESQUEMA = "bearer-jwt";
    static final String AUTENTICADO = "Cualquier usuario autenticado";

    /** El esquema de todos los errores: el ProblemDetail de commons (decisión 0002), con sus campos propios. */
    static final String PROBLEMA = "ProblemDetail";
    static final String TIPO_PROBLEMA = "application/problem+json";
    static final String SIN_TOKEN = "Sin token, o con un token vencido o inválido (NO_AUTENTICADO)";
    static final String SIN_ROL = "El token no tiene el rol que pide el endpoint (PROHIBIDO)";

    /** La expresión entera es hasRole(...) o hasAnyRole(...), sin nada antes ni después. */
    private static final Pattern SOLO_ROLES = Pattern.compile("has(Any)?Role\\(([^()]*)\\)");

    /** Lo que está entre comillas simples: 'SOCIO' → SOCIO. */
    private static final Pattern ENTRE_COMILLAS = Pattern.compile("'([^']+)'");

    @Bean
    public OpenAPI documentacion() {
        return new OpenAPI()
                .info(new Info().title("ms-equipamiento").version("1.0.0")
                        .description("Equipos, mantenimiento, daños y avisos a ms-observaciones (dominio v4: R5, R6, R7)."))
                // Todas las operaciones piden el token: la única ruta pública documentable (health) no es un controller
                .addSecurityItem(new SecurityRequirement().addList(ESQUEMA))
                .components(new Components().addSchemas(PROBLEMA, esquemaDelProblema()));
    }

    /**
     * Agrega a la descripción de cada endpoint los roles de su @PreAuthorize. Sale de la misma anotación
     * que aplica el permiso, así que la documentación no puede quedar distinta del código.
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
     * Los errores que dependen del permiso salen de la misma anotación que lo aplica: todas las operaciones piden
     * el token (401), y las que piden un rol también pueden responder 403. Los demás errores (400, 404, 409) dependen
     * de lo que hace cada endpoint y van en su @ApiResponse. Al final, todo error lleva el esquema ProblemDetail.
     */
    @Bean
    public OperationCustomizer erroresDelPermiso() {
        return (operacion, metodo) -> {
            PreAuthorize permiso = metodo.getMethodAnnotation(PreAuthorize.class);
            ApiResponses respuestas = operacion.getResponses();
            respuestas.computeIfAbsent("401", codigo -> new ApiResponse().description(SIN_TOKEN));
            if (pideUnRol(permiso == null ? null : permiso.value())) {
                respuestas.computeIfAbsent("403", codigo -> new ApiResponse().description(SIN_ROL));
            }
            respuestas.forEach((codigo, respuesta) -> {
                if (codigo.startsWith("4") || codigo.startsWith("5")) {
                    respuesta.setContent(new Content().addMediaType(TIPO_PROBLEMA,
                            new MediaType().schema(new Schema<>().$ref("#/components/schemas/" + PROBLEMA))));
                }
            });
            return operacion;
        };
    }

    /**
     * Pasa la expresión de @PreAuthorize a texto:
     * - sin @PreAuthorize o "isAuthenticated()" → "Cualquier usuario autenticado" (SeguridadConfig ya exige el token);
     * - si la expresión entera es "hasRole('X')" o "hasAnyRole('X', 'Y')" → "Roles: X, Y": se toma cada
     *   texto entre comillas simples;
     * - cualquier otra expresión (por ejemplo, un rol combinado con una condición de propiedad) se muestra
     *   tal cual, para no esconder una parte del permiso.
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

    /** Sin @PreAuthorize o con isAuthenticated() alcanza con el token, así que no hay 403. Cualquier otra expresión pide algo más. */
    static boolean pideUnRol(String expresion) {
        return expresion != null && !expresion.equals("isAuthenticated()");
    }

    /** Los campos que arma Problemas de commons: los cinco de RFC 9457 más codigo, regla (en los 422) y errores (en los 400). */
    private static Schema<?> esquemaDelProblema() {
        Schema<?> errorDeCampo = new ObjectSchema()
                .addProperty("campo", new StringSchema().example("descripcion"))
                .addProperty("mensaje", new StringSchema().example("es obligatoria"));
        return new ObjectSchema()
                .description("Error de commons (decisión 0002; plan, Anexo A.4)")
                .addProperty("type", new StringSchema().example("https://club-astronomico.local/errores/validacion"))
                .addProperty("title", new StringSchema().example("Datos de entrada inválidos"))
                .addProperty("status", new IntegerSchema().example(400))
                .addProperty("detail", new StringSchema().example("Hay datos inválidos en el pedido"))
                .addProperty("instance", new StringSchema().example("/api/equipos"))
                .addProperty("codigo", new StringSchema().example("VALIDACION"))
                .addProperty("regla", new StringSchema().description("Solo en los 422"))
                .addProperty("errores", new ArraySchema().items(errorDeCampo).description("Solo en los 400"));
    }
}
