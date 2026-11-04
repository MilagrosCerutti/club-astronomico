package ar.edu.utn.frc.club.socios.socio;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import jakarta.validation.ReportAsSingleViolation;
import jakarta.validation.constraints.Pattern;

/**
 * El id de un socio (decisión 0022, punto 2): el sub de Keycloak, un UUID en minúsculas. Junta el @Pattern con su
 * mensaje para no copiarlos en cada ruta y cada cuerpo. Se usa sobre un String, no un UUID, para que
 * "#id == authentication.name" compare dos textos. No exige la versión del UUID: los sub de prueba (plan 2.8) no
 * son versión 4. Como @Pattern, deja pasar null: en un cuerpo va junto con @NotBlank.
 */
@Pattern(regexp = IdSocio.PATRON)
@ReportAsSingleViolation
@Constraint(validatedBy = {})
@Target({ElementType.FIELD, ElementType.PARAMETER})
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface IdSocio {

    String PATRON = "^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$";

    /** Con @ReportAsSingleViolation se informa este mensaje, no el del @Pattern de adentro. */
    String message() default "El id tiene que ser un UUID en minúsculas";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
