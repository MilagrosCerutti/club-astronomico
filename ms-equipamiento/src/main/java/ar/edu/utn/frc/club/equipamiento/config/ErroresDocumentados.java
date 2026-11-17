package ar.edu.utn.frc.club.equipamiento.config;

/**
 * Las descripciones de los errores que cada controller documenta con @ApiResponse (etapa 11 de 8.2). Son constantes
 * porque una anotación solo acepta valores fijos, y así el mismo error se describe igual en todos los endpoints.
 * El 401 y el 403 no están acá: los agrega SwaggerConfig desde el @PreAuthorize.
 */
public final class ErroresDocumentados {

    public static final String ID_INVALIDO = "El id de la ruta no es un número (VALIDACION, errores: [{id, …}])";
    public static final String CUERPO_INVALIDO = "Cuerpo inválido o ilegible (VALIDACION, con un error por campo)";
    public static final String PARAMETRO_INVALIDO = "Un parámetro no es un valor del enum (VALIDACION, errores: [{parámetro, …}])";
    public static final String EQUIPO_NO_ENCONTRADO = "El equipo no existe (EQUIPO_NO_ENCONTRADO)";
    public static final String CONCURRENCIA = "Otro pedido cambió el mismo equipo a la vez; se puede reintentar (MODIFICACION_CONCURRENTE)";
    public static final String TRANSICION_O_CONCURRENCIA = "El estado del equipo no permite el cambio (TRANSICION_INVALIDA), "
            + "u otro pedido lo cambió a la vez (MODIFICACION_CONCURRENTE)";
    public static final String CONCURRENCIA_POR_RESERVA = "Llegó a la vez otro pedido con la misma reservaId, o cambió el "
            + "mismo equipo; se puede reintentar (MODIFICACION_CONCURRENTE)";

    private ErroresDocumentados() {
    }
}
