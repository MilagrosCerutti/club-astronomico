package ar.edu.utn.frc.club.socios.suspension;

import ar.edu.utn.frc.club.commons.error.RecursoNoEncontradoException;

/**
 * 404 SUSPENSION_NO_ENCONTRADA (decisión 0023, punto 6; se suma a los 404 de A.4): la suspensión no existe o es de
 * otro socio. El manejador de commons la atiende como cualquier RecursoNoEncontradoException.
 */
public class SuspensionNoEncontradaException extends RecursoNoEncontradoException {

    public static final String CODIGO = "SUSPENSION_NO_ENCONTRADA";

    public SuspensionNoEncontradaException(String socioId, Long suspensionId) {
        super(CODIGO, "El socio " + socioId + " no tiene la suspensión " + suspensionId);
    }
}
