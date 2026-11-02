package ar.edu.utn.frc.club.observaciones.cierre;

import org.springframework.http.HttpStatus;

import ar.edu.utn.frc.club.commons.error.ClubException;
import ar.edu.utn.frc.club.commons.error.CodigosError;

/**
 * 400 VALIDACION sobre horasUso: superan la duración del turno. No sale del paquete: commons no tiene una excepción
 * que lleve los errores por campo, y los agrega el @ExceptionHandler de CierreController (decisión 0015, punto 8).
 */
class HorasUsoInvalidasException extends ClubException {

    static final String CAMPO = "horasUso";

    HorasUsoInvalidasException(String mensaje) {
        super(HttpStatus.BAD_REQUEST, CodigosError.VALIDACION, mensaje, null);
    }
}
