package ar.edu.utn.frc.club.socios.suspension.dto;

import java.time.Instant;

import ar.edu.utn.frc.club.socios.suspension.Suspension;

/**
 * Una suspensión en GET /api/socios/{id}/suspensiones (decisión 0022, punto 4). vigente se calcula con el "ahora" del
 * pedido, con el mismo criterio que la elegibilidad (Suspension.estaVigente; decisión 0012, punto 5).
 */
public record SuspensionDTO(Long id, Instant desde, Instant hasta, boolean vigente) {

    public static SuspensionDTO de(Suspension suspension, Instant ahora) {
        return new SuspensionDTO(suspension.getId(), suspension.getDesde(), suspension.getHasta(),
                suspension.estaVigente(ahora));
    }
}
