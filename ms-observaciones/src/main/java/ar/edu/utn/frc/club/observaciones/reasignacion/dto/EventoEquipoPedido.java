package ar.edu.utn.frc.club.observaciones.reasignacion.dto;

import java.time.Instant;
import java.util.UUID;

import ar.edu.utn.frc.club.observaciones.cliente.equipamiento.EstadoEquipo;
import ar.edu.utn.frc.club.observaciones.cliente.equipamiento.MotivoEventoEquipo;
import jakarta.validation.constraints.NotNull;

/**
 * Cuerpo de POST /internal/eventos/equipos-no-operativos (Anexo A.3). La reasignación usa solo equipoId: eventoId no se
 * guarda, y el estado del equipo se vuelve a preguntar (decisión 0017, puntos 7 y 10). Los demás se validan porque son
 * el contrato: un cuerpo sin ellos es un error de quien lo manda.
 */
public record EventoEquipoPedido(
        @NotNull(message = "El id del evento es obligatorio") UUID eventoId,
        @NotNull(message = "El equipo es obligatorio") Long equipoId,
        @NotNull(message = "El estado nuevo es obligatorio") EstadoEquipo estadoNuevo,
        @NotNull(message = "El motivo es obligatorio") MotivoEventoEquipo motivo,
        @NotNull(message = "La fecha es obligatoria") Instant ocurridoEn) {
}
