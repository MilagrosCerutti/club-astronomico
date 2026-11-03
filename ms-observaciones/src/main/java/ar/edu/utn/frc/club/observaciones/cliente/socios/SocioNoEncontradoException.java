package ar.edu.utn.frc.club.observaciones.cliente.socios;

import ar.edu.utn.frc.club.commons.error.RecursoNoEncontradoException;

/**
 * ms-socios respondió 404 para ese sub (Anexo A.4). Hereda de RecursoNoEncontradoException, así que es 404, y al
 * reservar ReservaService la traduce a R1 (decisión 0013, punto 5). Al cancelar no se traduce (decisión 0014, punto 5).
 * El mensaje es el mismo de ms-socios, para que el detail del 404 sea igual en los dos servicios.
 */
public class SocioNoEncontradoException extends RecursoNoEncontradoException {

    public SocioNoEncontradoException(String socioId) {
        super("SOCIO_NO_ENCONTRADO", "No existe el socio " + socioId);
    }
}
