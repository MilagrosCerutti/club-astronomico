package ar.edu.utn.frc.club.socios.socio.dto;

import ar.edu.utn.frc.club.socios.socio.CategoriaSocio;
import ar.edu.utn.frc.club.socios.socio.EstadoSocio;
import ar.edu.utn.frc.club.socios.socio.Socio;

/** Un socio en los endpoints públicos (decisión 0022, punto 4). Nunca se expone la entidad (plan 2.1). */
public record SocioDTO(String id, String nombre, CategoriaSocio categoria, EstadoSocio estado, boolean cuotaAlDia) {

    public static SocioDTO de(Socio socio) {
        return new SocioDTO(socio.getId(), socio.getNombre(), socio.getCategoria(), socio.getEstado(),
                socio.isCuotaAlDia());
    }
}
