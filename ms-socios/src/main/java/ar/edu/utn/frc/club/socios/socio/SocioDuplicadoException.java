package ar.edu.utn.frc.club.socios.socio;

import ar.edu.utn.frc.club.commons.error.ConflictoException;

/**
 * 409 SOCIO_DUPLICADO (decisión 0023, punto 5; se suma a los 409 de A.4): ya hay un socio con ese id. El manejador
 * de commons la atiende como cualquier ConflictoException.
 */
public class SocioDuplicadoException extends ConflictoException {

    public static final String CODIGO = "SOCIO_DUPLICADO";

    public SocioDuplicadoException(String id) {
        super(CODIGO, "Ya existe el socio " + id);
    }
}
