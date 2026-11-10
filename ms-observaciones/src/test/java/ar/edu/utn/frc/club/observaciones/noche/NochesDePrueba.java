package ar.edu.utn.frc.club.observaciones.noche;

import java.util.List;

import ar.edu.utn.frc.club.commons.tiempo.FranjaHoraria;
import ar.edu.utn.frc.club.observaciones.cliente.equipamiento.Aptitud;
import ar.edu.utn.frc.club.observaciones.cliente.equipamiento.Equipo;
import ar.edu.utn.frc.club.observaciones.cliente.equipamiento.EstadoEquipo;
import ar.edu.utn.frc.club.observaciones.cliente.equipamiento.TipoEquipo;
import ar.edu.utn.frc.club.observaciones.cliente.socios.TipoHabilitacion;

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

    /** Un equipo tal como lo informaría ms-equipamiento: a las noches les importan el estado y el umbral de viento. */
    static Equipo equipo(Long id, EstadoEquipo estado, double umbralVientoKmh) {
        return new Equipo(id, "Equipo " + id, TipoEquipo.TELESCOPIO, estado, Aptitud.AMBAS, TipoHabilitacion.BASICA,
                umbralVientoKmh, 0.0, 40.0);
    }

    /** El sitio para armar NochePublicaServiceImpl sin Spring. En un @DataJpaTest sale del reservas.yml real. */
    static SitioNochesProperties sitioPorDefecto() {
        return new SitioNochesProperties(1L);
    }
}
