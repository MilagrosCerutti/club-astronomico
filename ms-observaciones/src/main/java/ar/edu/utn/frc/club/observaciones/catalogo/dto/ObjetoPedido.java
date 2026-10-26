package ar.edu.utn.frc.club.observaciones.catalogo.dto;

import ar.edu.utn.frc.club.observaciones.catalogo.CategoriaObservacion;
import ar.edu.utn.frc.club.observaciones.catalogo.FuenteObjeto;
import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Cuerpo de POST y PUT: la fuente determina qué dato de posición se necesita. */
public record ObjetoPedido(
        @NotBlank @Size(max = 120) String nombre,
        @NotNull FuenteObjeto fuente,
        @NotNull CategoriaObservacion categoria,
        String horizonsId,
        @DecimalMin("0.0") @DecimalMax(value = "360.0", inclusive = false) Double ascensionRectaGrados,
        @DecimalMin("-90.0") @DecimalMax("90.0") Double declinacionGrados) {

    @JsonIgnore
    @AssertTrue(message = "HORIZONS requiere horizonsId y no admite coordenadas; CATALOGO requiere ambas coordenadas y no admite horizonsId")
    public boolean isDatosSegunFuenteValidos() {
        if (fuente == null) {
            return true; // @NotNull informa el campo fuente.
        }
        return switch (fuente) {
            case HORIZONS -> horizonsId != null && !horizonsId.isBlank()
                    && ascensionRectaGrados == null && declinacionGrados == null;
            case CATALOGO -> horizonsId == null
                    && ascensionRectaGrados != null && declinacionGrados != null;
        };
    }
}
