package ar.edu.utn.frc.club.observaciones.reserva.dto;

import java.time.Instant;
import java.util.List;

import ar.edu.utn.frc.club.commons.tiempo.FranjaHoraria;
import ar.edu.utn.frc.club.observaciones.aviso.Aviso;
import ar.edu.utn.frc.club.observaciones.cliente.socios.CategoriaSocio;
import ar.edu.utn.frc.club.observaciones.factibilidad.Advertencia;
import ar.edu.utn.frc.club.observaciones.reserva.EstadoReserva;
import ar.edu.utn.frc.club.observaciones.reserva.MotivoCancelacion;
import ar.edu.utn.frc.club.observaciones.reserva.Reserva;
import ar.edu.utn.frc.club.observaciones.reserva.UltimaEvaluacion;

/**
 * Respuesta de las reservas (Anexo A.5). UltimaEvaluacion y Aviso ya son exactamente los dos objetos anidados
 * del JSON, así que se reusan. Las advertencias van en el orden del enum, el que da getAdvertencias().
 */
public record ReservaDTO(Long id, String socioId, CategoriaSocio categoriaSocio, Long equipoId, Long objetoId,
                         Long sitioId, Instant inicio, Instant fin, EstadoReserva estado,
                         List<Advertencia> advertencias, MotivoCancelacion motivoCancelacion,
                         boolean cierreAutomatico, Boolean asistio, Double horasUso,
                         UltimaEvaluacion ultimaEvaluacion, Aviso ultimoAviso, Instant creadaEn) {

    public static ReservaDTO desde(Reserva reserva) {
        FranjaHoraria franja = reserva.getFranja();
        return new ReservaDTO(reserva.getId(), reserva.getSocioId(), reserva.getCategoriaSocio(),
                reserva.getEquipoId(), reserva.getObjetoId(), reserva.getSitioId(), franja.inicio(), franja.fin(),
                reserva.getEstado(), List.copyOf(reserva.getAdvertencias()), reserva.getMotivoCancelacion(),
                reserva.isCierreAutomatico(), reserva.getAsistio(), reserva.getHorasUso(),
                reserva.getUltimaEvaluacion(), reserva.getUltimoAviso(), reserva.getCreadaEn());
    }
}
