package ar.edu.utn.frc.club.observaciones.catalogo.dto;

import ar.edu.utn.frc.club.observaciones.catalogo.CategoriaObservacion;
import ar.edu.utn.frc.club.observaciones.catalogo.FuenteObjeto;
import ar.edu.utn.frc.club.observaciones.catalogo.ObjetoCeleste;

public record ObjetoDTO(Long id, String nombre, FuenteObjeto fuente, CategoriaObservacion categoria,
                        String horizonsId, Double ascensionRectaGrados, Double declinacionGrados) {
    public static ObjetoDTO desde(ObjetoCeleste objeto) {
        return new ObjetoDTO(objeto.getId(), objeto.getNombre(), objeto.getFuente(), objeto.getCategoria(),
                objeto.getHorizonsId(), objeto.getAscensionRectaGrados(), objeto.getDeclinacionGrados());
    }
}
