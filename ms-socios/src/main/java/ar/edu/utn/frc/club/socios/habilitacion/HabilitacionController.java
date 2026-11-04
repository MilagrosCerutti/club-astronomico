package ar.edu.utn.frc.club.socios.habilitacion;

import java.util.List;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import ar.edu.utn.frc.club.socios.habilitacion.dto.HabilitacionDTO;
import ar.edu.utn.frc.club.socios.socio.IdSocio;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

/**
 * Habilitaciones de un socio (Anexo A.5). Orden de los controles: 401 → 400 (@IdSocio) → 403 (@PreAuthorize, sin tocar
 * la base) → 404.
 */
@RestController
@Tag(name = "Habilitaciones", description = "Habilitaciones de los socios (R3)")
public class HabilitacionController {

    private final HabilitacionService servicio;

    public HabilitacionController(HabilitacionService servicio) {
        this.servicio = servicio;
    }

    /**
     * authentication.name es el sub (decisión 0011, punto 3). Un SOCIO recibe el mismo 403 si el id ajeno existe y si
     * no: no puede averiguar qué socios hay.
     */
    @GetMapping("/api/socios/{id}/habilitaciones")
    @PreAuthorize("hasAnyRole('INSTRUCTOR', 'COMISION') or (hasRole('SOCIO') and #id == authentication.name)")
    @Operation(summary = "Listar las habilitaciones de un socio", description = "Ordenadas por id")
    public List<HabilitacionDTO> listar(@PathVariable @IdSocio String id) {
        return servicio.listarDe(id);
    }
}
