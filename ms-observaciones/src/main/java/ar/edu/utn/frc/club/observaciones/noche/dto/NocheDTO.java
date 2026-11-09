package ar.edu.utn.frc.club.observaciones.noche.dto;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;

import ar.edu.utn.frc.club.commons.tiempo.FranjaHoraria;
import ar.edu.utn.frc.club.observaciones.noche.EquipoAsignado;
import ar.edu.utn.frc.club.observaciones.noche.EstadoNoche;
import ar.edu.utn.frc.club.observaciones.noche.NochePublica;

/** Respuesta de los endpoints de noches (Anexo A.5). */
public record NocheDTO(Long id, Instant inicio, Instant fin, EstadoNoche estado, int cupo, int confirmadas,
                       int enEspera, List<EquipoNocheDTO> equipos) {

    /** Los equipos van por equipoId, para que la respuesta sea siempre igual (decisión 0024, punto 9). */
    public static NocheDTO desde(NochePublica noche, int confirmadas, int enEspera) {
        FranjaHoraria franja = noche.getFranja();
        List<EquipoNocheDTO> equipos = noche.getEquipos().stream()
                .sorted(Comparator.comparing(EquipoAsignado::equipoId))
                .map(e -> new EquipoNocheDTO(e.equipoId(), e.instructorSub(), e.instructorNombre()))
                .toList();
        return new NocheDTO(noche.getId(), franja.inicio(), franja.fin(), noche.getEstado(), noche.getCupo(),
                confirmadas, enEspera, equipos);
    }
}
