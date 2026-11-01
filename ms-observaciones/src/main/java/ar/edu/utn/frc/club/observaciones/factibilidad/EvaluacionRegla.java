package ar.edu.utn.frc.club.observaciones.factibilidad;

/** Salida de una Strategy; el enum conserva el estado y este record agrega trazabilidad y motivo. */
public record EvaluacionRegla(ResultadoRegla estado, String regla, String codigo, String motivo) {
}