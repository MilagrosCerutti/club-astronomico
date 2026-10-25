package ar.edu.utn.frc.club.commons.error;

import org.springframework.http.HttpStatus;

/** 403 PROHIBIDO: la reserva o la inscripción es de otra persona (plan 2.1). */
public class ProhibidoException extends ClubException {

    public ProhibidoException(String mensaje) {
        super(HttpStatus.FORBIDDEN, CodigosError.PROHIBIDO, mensaje, null);
    }
}
