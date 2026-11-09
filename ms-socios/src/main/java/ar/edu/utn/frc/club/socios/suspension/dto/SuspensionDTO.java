package ar.edu.utn.frc.club.socios.suspension.dto;

import java.time.Instant;

import ar.edu.utn.frc.club.socios.suspension.Suspension;

/**
 * Una suspensión en los endpoints públicos (decisión 0023, punto 4). levantadaEn es cuándo la levantó COMISION, o null
 * (punto 6). vigente se calcula con el "ahora" del pedido, con el mismo criterio que la elegibilidad
 * (Suspension.estaVigente; decisión 0012, punto 5, completado por la 0023).
 */
public record SuspensionDTO(Long id, Instant desde, Instant hasta, Instant levantadaEn, boolean vigente) {

    public static SuspensionDTO de(Suspension suspension, Instant ahora) {
        return new SuspensionDTO(suspension.getId(), suspension.getDesde(), suspension.getHasta(),
                suspension.getLevantadaEn(), suspension.estaVigente(ahora));
    }
}
