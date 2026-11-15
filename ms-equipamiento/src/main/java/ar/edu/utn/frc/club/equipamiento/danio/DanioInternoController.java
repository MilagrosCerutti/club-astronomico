package ar.edu.utn.frc.club.equipamiento.danio;

import static ar.edu.utn.frc.club.equipamiento.config.ErroresDocumentados.CONCURRENCIA_POR_RESERVA;
import static ar.edu.utn.frc.club.equipamiento.config.ErroresDocumentados.CUERPO_INVALIDO;
import static ar.edu.utn.frc.club.equipamiento.config.ErroresDocumentados.EQUIPO_NO_ENCONTRADO;
import static ar.edu.utn.frc.club.equipamiento.config.ErroresDocumentados.ID_INVALIDO;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import ar.edu.utn.frc.club.equipamiento.danio.dto.DanioInternoPedido;
import ar.edu.utn.frc.club.equipamiento.danio.dto.DanioRegistradoDTO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

/** El daño informado en un cierre (Anexo A.3). Acción del sistema: solo el token de servicio. */
@RestController
@Tag(name = "Internos: daños", description = "Solo entre servicios: el Gateway no enruta /internal (Anexo A.3)")
public class DanioInternoController {

    private final DanioService servicio;

    public DanioInternoController(DanioService servicio) {
        this.servicio = servicio;
    }

    /** 201 la primera vez; 200 con el mismo daño si llega otra vez con la misma reservaId. */
    @Operation(summary = "Registrar el daño informado en un cierre", description = "R7. reportadoPor viene en el "
            + "cuerpo: el token es el de servicio. Idempotente por reservaId")
    @ApiResponse(responseCode = "201", description = "Daño registrado; el equipo quedó FUERA_DE_SERVICIO")
    @ApiResponse(responseCode = "200", description = "Esa reservaId ya había reportado un daño: devuelve el mismo (idempotente)")
    @ApiResponse(responseCode = "400", description = CUERPO_INVALIDO + ", o " + ID_INVALIDO)
    @ApiResponse(responseCode = "404", description = EQUIPO_NO_ENCONTRADO)
    @ApiResponse(responseCode = "409", description = CONCURRENCIA_POR_RESERVA)
    @PostMapping("/internal/equipos/{id}/danios")
    @PreAuthorize("hasRole('SERVICIO')")
    public ResponseEntity<DanioRegistradoDTO> reportar(@PathVariable Long id,
                                                       @Valid @RequestBody DanioInternoPedido pedido) {
        ResultadoDanio resultado = servicio.reportarEnCierre(id, pedido.reservaId(), pedido.reportadoPor(),
                pedido.descripcion());
        return ResponseEntity.status(resultado.nuevo() ? HttpStatus.CREATED : HttpStatus.OK).body(resultado.danio());
    }
}
