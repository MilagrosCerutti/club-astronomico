package ar.edu.utn.frc.club.commons.error;

/** Un elemento de "errores" en el 400 VALIDACION (Anexo A.4). */
public record ErrorCampo(String campo, String mensaje) {
}
