package ar.edu.utn.frc.club.equipamiento.evento.dto;

import java.time.Instant;
import java.util.UUID;

import com.fasterxml.jackson.annotation.JsonFormat;

import ar.edu.utn.frc.club.equipamiento.equipo.EstadoEquipo;
import ar.edu.utn.frc.club.equipamiento.evento.EventoPendiente;
import ar.edu.utn.frc.club.equipamiento.evento.MotivoEventoEquipo;

/**
 * Cuerpo de POST /internal/eventos/equipos-no-operativos (Anexo A.3).
 * ocurridoEn con formato explícito: "2026-10-30T23:40:00Z" (ISO-8601 con Z) es contrato, y así no
 * depende de cómo esté configurado el ObjectMapper del RestClient (sin Spring Boot saldría un número).
 */
public record EventoEquipoDTO(UUID eventoId, Long equipoId, EstadoEquipo estadoNuevo, MotivoEventoEquipo motivo,
                              @JsonFormat(shape = JsonFormat.Shape.STRING) Instant ocurridoEn) {

    public static EventoEquipoDTO desde(EventoPendiente evento) {
        return new EventoEquipoDTO(evento.getEventoId(), evento.getEquipoId(), evento.getEstadoNuevo(),
                evento.getMotivo(), evento.getOcurridoEn());
    }
}
