package ar.edu.utn.frc.club.observaciones.noche;

import java.util.List;

import ar.edu.utn.frc.club.commons.tiempo.FranjaHoraria;

/** Arma una noche en cualquier estado pasando por las transiciones reales. Ya no hay un constructor que reciba el estado. */
final class NochesDePrueba {

    private NochesDePrueba() {
    }

    static NochePublica enEstado(EstadoNoche estado, FranjaHoraria franja, List<EquipoAsignado> equipos, int visitantes) {
        NochePublica noche = new NochePublica(franja, equipos, visitantes);
        switch (estado) {
            case PROGRAMADA -> { }
            case CHARLA -> noche.pasarACharla();
            case FINALIZADA -> noche.finalizar();
        }
        return noche;
    }
}
