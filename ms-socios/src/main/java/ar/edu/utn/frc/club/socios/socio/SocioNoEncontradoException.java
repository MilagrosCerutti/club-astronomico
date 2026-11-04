package ar.edu.utn.frc.club.socios.socio;

import ar.edu.utn.frc.club.commons.error.RecursoNoEncontradoException;

/**
 * 404 SOCIO_NO_ENCONTRADO (Anexo A.4): el sub no es de un socio. El codigo y el texto quedan en un solo lugar para
 * todos los servicios de ms-socios. El manejador de commons la atiende como cualquier RecursoNoEncontradoException.
 */
public class SocioNoEncontradoException extends RecursoNoEncontradoException {

    public static final String CODIGO = "SOCIO_NO_ENCONTRADO";

    public SocioNoEncontradoException(String sub) {
        super(CODIGO, "No existe el socio " + sub);
    }
}
