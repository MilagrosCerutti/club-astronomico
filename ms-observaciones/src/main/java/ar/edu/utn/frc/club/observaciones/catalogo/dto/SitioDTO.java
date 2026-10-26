package ar.edu.utn.frc.club.observaciones.catalogo.dto;

import ar.edu.utn.frc.club.observaciones.catalogo.SitioObservacion;

public record SitioDTO(Long id, String nombre, double latitud, double longitud, double altitudMetros) {
    public static SitioDTO desde(SitioObservacion sitio) {
        return new SitioDTO(sitio.getId(), sitio.getNombre(), sitio.getLatitud(),
                sitio.getLongitud(), sitio.getAltitudMetros());
    }
}
