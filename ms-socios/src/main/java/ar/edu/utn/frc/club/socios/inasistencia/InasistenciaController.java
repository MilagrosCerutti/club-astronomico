package ar.edu.utn.frc.club.socios.inasistencia;

import java.util.List;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import ar.edu.utn.frc.club.socios.inasistencia.dto.InasistenciaDTO;
import ar.edu.utn.frc.club.socios.socio.IdSocio;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

/**
 * Inasistencias de un socio (Anexo A.5; decisión 0022, punto 1: también INSTRUCTOR, como dice el dominio, §9).
 * Orden de los controles: 401 → 400 (@IdSocio) → 403 (@PreAuthorize, sin tocar la base) → 404.
 */
@RestController
@Tag(name = "Inasistencias", description = "Inasistencias de un socio (R4)")
public class InasistenciaController {

    private final InasistenciaService servicio;

    public InasistenciaController(InasistenciaService servicio) {
        this.servicio = servicio;
    }

    /**
     * authentication.name es el sub (decisión 0011, punto 3). Un SOCIO recibe el mismo 403 si el id ajeno existe y si
     * no: no puede averiguar qué socios hay.
     */
    @GetMapping("/api/socios/{id}/inasistencias")
    @PreAuthorize("hasAnyRole('INSTRUCTOR', 'COMISION') or (hasRole('SOCIO') and #id == authentication.name)")
    @Operation(summary = "Listar las inasistencias de un socio", description = "Ordenadas por id")
    public List<InasistenciaDTO> listar(@PathVariable @IdSocio String id) {
        return servicio.listarDe(id);
    }
}
