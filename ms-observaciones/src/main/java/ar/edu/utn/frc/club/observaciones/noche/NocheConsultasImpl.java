package ar.edu.utn.frc.club.observaciones.noche;

import java.util.List;
import java.util.Objects;
import java.util.Set;

import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import ar.edu.utn.frc.club.commons.tiempo.FranjaHoraria;

/**
 * Lecturas de noches públicas para reservas (D) y reasignación (B). Solo depende del repositorio: no arma ciclos
 * (plan 1). La superposición es la de FranjaHoraria (semiabierta: una noche y un turno contiguos no chocan).
 * Con @Profile("!fake") y el fake se mantiene, como EquipamientoClient (decisión 0006, punto 7).
 */
@Component
@Profile("!fake")
public class NocheConsultasImpl implements NocheConsultas {

    /** R17 y R19: en CHARLA los equipos quedan libres, y FINALIZADA ya terminó. */
    static final Set<EstadoNoche> COMPROMETEN_EQUIPO = Set.of(EstadoNoche.PROGRAMADA);

    /** R18: una noche en CHARLA también cuenta para la superposición de instructores. */
    static final Set<EstadoNoche> COMPROMETEN_INSTRUCTOR = Set.of(EstadoNoche.PROGRAMADA, EstadoNoche.CHARLA);

    private final NochePublicaRepository repositorio;

    public NocheConsultasImpl(NochePublicaRepository repositorio) {
        this.repositorio = repositorio;
    }

    @Override
    public boolean equipoComprometido(Long equipoId, FranjaHoraria franja) {
        Objects.requireNonNull(equipoId, "equipoId");
        Objects.requireNonNull(franja, "franja");
        return algunaSeSuperpone(repositorio.buscarConEquipo(equipoId, COMPROMETEN_EQUIPO), franja);
    }

    @Override
    public boolean instructorComprometido(String instructorSub, FranjaHoraria franja) {
        Objects.requireNonNull(instructorSub, "instructorSub");
        Objects.requireNonNull(franja, "franja");
        return algunaSeSuperpone(repositorio.buscarConInstructor(instructorSub, COMPROMETEN_INSTRUCTOR), franja);
    }

    private static boolean algunaSeSuperpone(List<NochePublica> noches, FranjaHoraria franja) {
        return noches.stream().anyMatch(noche -> noche.getFranja().seSuperpone(franja));
    }
}
