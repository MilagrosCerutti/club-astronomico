package ar.edu.utn.frc.club.observaciones.aviso;

import java.time.Instant;

import jakarta.persistence.Embeddable;

/**
 * Un aviso al socio o al visitante (dominio §4; decisión 0005, punto 5): el ultimoAviso { mensaje, fecha }
 * de ReservaDTO e InscripcionDTO (Anexo A.5). @Embeddable: cuando Reserva e Inscripcion sean entidades,
 * sus dos campos se guardan como columnas de la tabla de cada una.
 */
@Embeddable
public record Aviso(String mensaje, Instant fecha) {
}
