package ar.edu.utn.frc.club.observaciones.externo.horizons;

/** Horizons respondió, pero el cuerpo no contiene una tabla de posiciones utilizable. */
public class ErrorRespuestaExterna extends RuntimeException {
    public ErrorRespuestaExterna(String mensaje) {
        super(mensaje);
    }

    public ErrorRespuestaExterna(String mensaje, Throwable causa) {
        super(mensaje, causa);
    }
}
