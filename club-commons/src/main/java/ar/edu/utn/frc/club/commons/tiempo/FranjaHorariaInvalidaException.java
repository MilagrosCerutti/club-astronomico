package ar.edu.utn.frc.club.commons.tiempo;

/**
 * Se lanza al crear una {@link FranjaHoraria} sin inicio o fin, o con el inicio no anterior al fin.
 * El manejador global de commons la responde como 400 VALIDACION (decisión 0002).
 */
public class FranjaHorariaInvalidaException extends IllegalArgumentException {

    public FranjaHorariaInvalidaException(String mensaje) {
        super(mensaje);
    }
}
