package ar.edu.utn.frc.club.commons.error;

import org.springframework.http.HttpStatus;

/** 409: choca con el estado actual. Ejemplo: codigo "SOLAPAMIENTO" o "TRANSICION_INVALIDA" (Anexo A.4). */
public class ConflictoException extends ClubException {

    public ConflictoException(String codigo, String mensaje) {
        super(HttpStatus.CONFLICT, codigo, mensaje, null);
    }
}
