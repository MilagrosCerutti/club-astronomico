package ar.edu.utn.frc.club.observaciones.config;

import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Solo para Swagger (documento 14 de B): la forma del ProblemDetail que arma commons (decisión 0002). El ProblemDetail de
 * Spring agrega codigo, regla y errores en tiempo de ejecución, así que springdoc no los puede ver; este record los
 * describe. Ningún controller lo devuelve: lo nombran los @ApiResponse de error del cierre y del evento (B).
 */
@Schema(name = "ProblemDetail", description = "Error de commons (decisión 0002; plan, Anexo A.4)")
public record ProblemaDocumentado(
        @Schema(example = "https://club-astronomico.local/errores/validacion") String type,
        @Schema(example = "Datos de entrada inválidos") String title,
        @Schema(example = "400") Integer status,
        @Schema(example = "Hay datos inválidos en el pedido") String detail,
        @Schema(example = "/api/reservas/42/cierre") String instance,
        @Schema(example = "VALIDACION") String codigo,
        @Schema(description = "Solo en los 422") String regla,
        @Schema(description = "Solo en los 400") List<ErrorDeCampo> errores) {

    @Schema(name = "ErrorDeCampo")
    public record ErrorDeCampo(@Schema(example = "asistio") String campo,
                               @Schema(example = "La asistencia es obligatoria") String mensaje) {
    }
}
