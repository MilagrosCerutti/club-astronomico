package ar.edu.utn.frc.club.commons.error;

/**
 * Códigos genéricos del campo "codigo" (Anexo A.4 y decisión 0002).
 * Los de 404, 409 y 422 son de cada servicio y no van acá.
 */
public final class CodigosError {

    public static final String VALIDACION = "VALIDACION";
    public static final String NO_AUTENTICADO = "NO_AUTENTICADO";
    public static final String PROHIBIDO = "PROHIBIDO";
    public static final String RUTA_NO_ENCONTRADA = "RUTA_NO_ENCONTRADA";
    public static final String METODO_NO_PERMITIDO = "METODO_NO_PERMITIDO";
    public static final String TIPO_NO_SOPORTADO = "TIPO_NO_SOPORTADO";
    public static final String SOLICITUD_NO_SOPORTADA = "SOLICITUD_NO_SOPORTADA";
    public static final String ERROR_INTERNO = "ERROR_INTERNO";
    public static final String SERVICIO_NO_DISPONIBLE = "SERVICIO_NO_DISPONIBLE";

    private CodigosError() {
    }
}
