package ar.edu.utn.frc.club.equipamiento.equipo.dto;

/** Respuesta del ping (decisión 0003): usuario = sub del token. */
public record PingDTO(String servicio, String usuario) {
}
