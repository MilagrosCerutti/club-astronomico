package ar.edu.utn.frc.club.observaciones.externo.openmeteo;

/** Open-Meteo respondió, pero la respuesta no contiene horas utilizables. */
public class ErrorPronosticoExterno extends RuntimeException {
    public ErrorPronosticoExterno(String mensaje) { super(mensaje); }
    public ErrorPronosticoExterno(String mensaje, Throwable causa) { super(mensaje, causa); }
}