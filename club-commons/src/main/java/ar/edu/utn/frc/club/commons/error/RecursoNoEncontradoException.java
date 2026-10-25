package ar.edu.utn.frc.club.commons.error;

import org.springframework.http.HttpStatus;

/** 404: el recurso no existe. Ejemplo: codigo "EQUIPO_NO_ENCONTRADO" (Anexo A.4). */
public class RecursoNoEncontradoException extends ClubException {

    public RecursoNoEncontradoException(String codigo, String mensaje) {
        super(HttpStatus.NOT_FOUND, codigo, mensaje, null);
    }
}
