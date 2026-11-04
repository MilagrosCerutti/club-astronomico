package ar.edu.utn.frc.club.socios.habilitacion;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import ar.edu.utn.frc.club.socios.habilitacion.HabilitacionService.Resultado;
import ar.edu.utn.frc.club.socios.habilitacion.dto.HabilitacionDTO;
import ar.edu.utn.frc.club.socios.habilitacion.dto.HabilitacionPedido;
import ar.edu.utn.frc.club.socios.socio.IdSocio;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

/**
 * Habilitaciones de los socios (Anexo A.5; decisión 0023). Orden de los controles: 401 → 400 (@IdSocio y el cuerpo)
 * → 403 (@PreAuthorize, sin tocar la base) → 404.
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

    /**
     * Otorgar es del INSTRUCTOR (dominio, §2 y §9). 201 si es nueva; 200 con la existente si el socio ya tiene una que
     * la incluye (decisión 0023, punto 7). Sin Location: no hay un GET de una habilitación sola (0023, punto 8).
     */
    @PostMapping("/api/habilitaciones")
    @PreAuthorize("hasRole('INSTRUCTOR')")
    @Operation(summary = "Otorgar una habilitación",
            description = "Si el socio ya tiene una que la incluye (AVANZADA incluye a BASICA), responde esa")
    @ApiResponse(responseCode = "201", description = "Habilitación otorgada")
    @ApiResponse(responseCode = "200", description = "El socio ya tenía una que la incluye: es esa")
    public ResponseEntity<HabilitacionDTO> otorgar(@Valid @RequestBody HabilitacionPedido pedido) {
        Resultado resultado = servicio.otorgar(pedido);
        return ResponseEntity.status(resultado.nueva() ? HttpStatus.CREATED : HttpStatus.OK).body(resultado.respuesta());
    }
}
