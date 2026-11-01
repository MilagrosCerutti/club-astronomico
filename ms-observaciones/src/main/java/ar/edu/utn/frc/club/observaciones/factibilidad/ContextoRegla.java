package ar.edu.utn.frc.club.observaciones.factibilidad;

import java.util.List;
import ar.edu.utn.frc.club.commons.tiempo.FranjaHoraria;
import ar.edu.utn.frc.club.observaciones.catalogo.ObjetoCeleste;
import ar.edu.utn.frc.club.observaciones.catalogo.SitioObservacion;
import ar.edu.utn.frc.club.observaciones.externo.horizons.Posicion;
import ar.edu.utn.frc.club.observaciones.externo.openmeteo.MuestraClima;

/** Datos ya consultados para que cada Strategy evalúe una regla sin llamar APIs externas. */
public record ContextoRegla(ObjetoCeleste objeto, SitioObservacion sitio, FranjaHoraria franja,
                            double umbralVientoKmh, List<Posicion> posicionesObjeto,
                            List<Posicion> posicionesSol, List<Posicion> posicionesLuna,
                            List<MuestraClima> muestrasClima) {
    public ContextoRegla {
        posicionesObjeto = List.copyOf(posicionesObjeto);
        posicionesSol = List.copyOf(posicionesSol);
        posicionesLuna = List.copyOf(posicionesLuna);
        muestrasClima = List.copyOf(muestrasClima);
    }
}