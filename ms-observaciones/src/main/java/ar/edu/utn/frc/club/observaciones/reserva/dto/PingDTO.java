package ar.edu.utn.frc.club.observaciones.reserva.dto;

/** Respuesta del ping (decisión 0005, punto 3; igual que ms-equipamiento): usuario = sub del token. */
public record PingDTO(String servicio, String usuario) {
}
