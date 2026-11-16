package ar.edu.utn.frc.club.socios.inasistencia;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import ar.edu.utn.frc.club.socios.inasistencia.InasistenciaService.Resultado;
import ar.edu.utn.frc.club.socios.inasistencia.dto.InasistenciaPedido;
import ar.edu.utn.frc.club.socios.inasistencia.dto.InasistenciaRespuestaDTO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

/**
 * Endpoint que usan B (cierre de sesión) y D (cancelación tardía) desde ms-observaciones (Anexo A.3; contrato de
 * socios). El Gateway no enruta /internal/** (plan 2.2), y además se exige el rol SERVICIO.
 * Orden de los controles del contrato, sin código extra: 401 (filtro de seguridad) → 400 (Spring lee y valida el
 * cuerpo antes de llamar al método) → 403 (@PreAuthorize, al llamarlo) → 404 (el servicio no encuentra al socio).
 */
@RestController
@Tag(name = "Internos: socios", description = "Solo entre servicios: el Gateway no enruta /internal (Anexo A.3)")
@RequestMapping("/internal/socios")
public class InasistenciaInternoController {

    private final InasistenciaService servicio;

    public InasistenciaInternoController(InasistenciaService servicio) {
        this.servicio = servicio;
    }

    /**
     * Plan 2.2: registrar una inasistencia es una acción del sistema, solo con el token de servicio. 201 si es nueva,
     * 200 si esa reservaId ya estaba registrada (A.3). Sin Location: no hay un GET de una inasistencia sola, y
     * SociosClient.registrarInasistencia devuelve void (decisión 0023, punto 8).
     */
    @PostMapping("/{sub}/inasistencias")
    @PreAuthorize("hasRole('SERVICIO')")
    @Operation(summary = "Registrar una inasistencia",
            description = "La registra el cierre de sesión o la cancelación tardía, y aplica R4. "
                    + "Idempotente por reservaId")
    @ApiResponse(responseCode = "201", description = "Inasistencia nueva, con R4 aplicada")
    @ApiResponse(responseCode = "200", description = "Esa reservaId ya estaba registrada: no se crea nada (idempotencia)")
    public ResponseEntity<InasistenciaRespuestaDTO> registrar(@PathVariable String sub,
                                                              @Valid @RequestBody InasistenciaPedido pedido) {
        Resultado resultado = servicio.registrar(sub, pedido);
        return ResponseEntity.status(resultado.nueva() ? HttpStatus.CREATED : HttpStatus.OK).body(resultado.respuesta());
    }
}
