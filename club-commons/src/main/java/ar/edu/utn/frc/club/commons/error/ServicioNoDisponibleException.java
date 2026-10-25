package ar.edu.utn.frc.club.commons.error;

import org.springframework.http.HttpStatus;

/**
 * 503 SERVICIO_NO_DISPONIBLE: ms-socios o ms-equipamiento no respondieron (Anexo A.6, dominio sección 8).
 * La causa queda para el log; la respuesta solo muestra el mensaje.
 */
public class ServicioNoDisponibleException extends ClubException {

    public ServicioNoDisponibleException(String mensaje, Throwable causa) {
        super(HttpStatus.SERVICE_UNAVAILABLE, CodigosError.SERVICIO_NO_DISPONIBLE, mensaje, causa);
    }
}
