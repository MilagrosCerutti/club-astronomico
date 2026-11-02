package ar.edu.utn.frc.club.socios.socio.dto;

/** Respuesta del ping (decisiones 0003 y 0005): usuario = sub del token. */
public record PingDTO(String servicio, String usuario) {
}
