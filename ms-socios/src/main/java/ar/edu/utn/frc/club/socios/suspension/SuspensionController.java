package ar.edu.utn.frc.club.socios.suspension;

import java.util.List;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import ar.edu.utn.frc.club.socios.socio.IdSocio;
import ar.edu.utn.frc.club.socios.suspension.dto.SuspensionDTO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

/**
 * Suspensiones de un socio (Anexo A.5; decisión 0022, punto 1: también INSTRUCTOR, como dice el dominio, §9).
 * Orden de los controles: 401 → 400 (@IdSocio) → 403 (@PreAuthorize, sin tocar la base) → 404.
 */
@RestController
@Tag(name = "Suspensiones", description = "Suspensiones de un socio (R4 y sanciones de COMISION)")
public class SuspensionController {

    private final SuspensionService servicio;

    public SuspensionController(SuspensionService servicio) {
        this.servicio = servicio;
    }

    /**
     * authentication.name es el sub (decisión 0011, punto 3). Un SOCIO recibe el mismo 403 si el id ajeno existe y si
     * no: no puede averiguar qué socios hay.
     */
    @GetMapping("/api/socios/{id}/suspensiones")
    @PreAuthorize("hasAnyRole('INSTRUCTOR', 'COMISION') or (hasRole('SOCIO') and #id == authentication.name)")
    @Operation(summary = "Listar las suspensiones de un socio", description = "Ordenadas por id, con su vigencia ahora")
    public List<SuspensionDTO> listar(@PathVariable @IdSocio String id) {
        return servicio.listarDe(id);
    }
}
