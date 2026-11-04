package ar.edu.utn.frc.club.socios.suspension;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import ar.edu.utn.frc.club.socios.socio.IdSocio;
import ar.edu.utn.frc.club.socios.suspension.dto.SuspensionDTO;
import ar.edu.utn.frc.club.socios.suspension.dto.SuspensionPedido;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

/**
 * Suspensiones de un socio (Anexo A.5; decisión 0023, punto 1: también INSTRUCTOR consulta, como dice el dominio, §9).
 * Orden de los controles: 401 → 400 (@IdSocio, el cuerpo y la franja) → 403 (@PreAuthorize, sin tocar la base) → 404
 * del socio → 404 de la suspensión.
 */
@RestController
@Tag(name = "Suspensiones", description = "Suspensiones de un socio (R4 y sanciones de COMISION)")
@RequestMapping("/api/socios/{id}/suspensiones")
public class SuspensionController {

    private final SuspensionService servicio;

    public SuspensionController(SuspensionService servicio) {
        this.servicio = servicio;
    }

    /**
     * authentication.name es el sub (decisión 0011, punto 3). Un SOCIO recibe el mismo 403 si el id ajeno existe y si
     * no: no puede averiguar qué socios hay.
     */
    @GetMapping
    @PreAuthorize("hasAnyRole('INSTRUCTOR', 'COMISION') or (hasRole('SOCIO') and #id == authentication.name)")
    @Operation(summary = "Listar las suspensiones de un socio", description = "Ordenadas por id, con su vigencia ahora")
    public List<SuspensionDTO> listar(@PathVariable @IdSocio String id) {
        return servicio.listarDe(id);
    }

    /** Sin Location: no hay un GET de una suspensión sola (decisión 0023, punto 8). */
    @PostMapping
    @PreAuthorize("hasRole('COMISION')")
    @Operation(summary = "Suspender a un socio", description = "Una sanción de COMISION, con desde anterior a hasta")
    @ApiResponse(responseCode = "201", description = "Suspensión creada")
    public ResponseEntity<SuspensionDTO> suspender(@PathVariable @IdSocio String id,
                                                   @Valid @RequestBody SuspensionPedido pedido) {
        return ResponseEntity.status(HttpStatus.CREATED).body(servicio.suspender(id, pedido));
    }

    /** La levanta, no la borra (decisión 0023, punto 6). 204 también si ya venció o ya estaba levantada. */
    @DeleteMapping("/{sid}")
    @PreAuthorize("hasRole('COMISION')")
    @Operation(summary = "Levantar una suspensión",
            description = "Deja de estar vigente desde ahora; sus inasistencias siguen consumidas")
    @ApiResponse(responseCode = "204", description = "Suspensión levantada, o ya vencida o levantada")
    public ResponseEntity<Void> levantar(@PathVariable @IdSocio String id, @PathVariable Long sid) {
        servicio.levantar(id, sid);
        return ResponseEntity.noContent().build();
    }
}
