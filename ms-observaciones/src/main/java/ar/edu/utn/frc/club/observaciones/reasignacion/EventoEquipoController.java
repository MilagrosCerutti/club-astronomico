package ar.edu.utn.frc.club.observaciones.reasignacion;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import ar.edu.utn.frc.club.observaciones.reasignacion.dto.EventoEquipoPedido;
import ar.edu.utn.frc.club.observaciones.config.ProblemaDocumentado;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

/**
 * Lo llama ms-equipamiento desde ReintentoEventosTarea (Anexo A.3; docs/contratos/eventos.md). El Gateway no enruta
 * /internal/**. El 202 sale después de procesar, y si sale una excepción, commons responde 5xx y ms-equipamiento
 * reintenta. Una reserva que queda en REACOMODO_PENDIENTE no es un fallo (decisión 0018, punto 10).
 */
@RestController
@Tag(name = "Internos: eventos", description = "Solo entre servicios: el Gateway no enruta /internal (Anexo A.3)")
public class EventoEquipoController {

    /** Todos los errores son el ProblemDetail de commons; los roles van a mano, como en el resto del servicio (0005, punto 10). */
    private static final String PROBLEMA = "application/problem+json";

    private final ReasignacionService servicio;

    public EventoEquipoController(ReasignacionService servicio) {
        this.servicio = servicio;
    }

    @PostMapping("/internal/eventos/equipos-no-operativos")
    @PreAuthorize("hasRole('SERVICIO')")
    @ResponseStatus(HttpStatus.ACCEPTED)
    @Operation(summary = "Avisar que un equipo dejó de estar operativo",
            description = "Reasigna sus reservas futuras y aplica R20, y recién después responde 202. Repetirlo es seguro."
                    + "\n\nRoles: SERVICIO")
    @ApiResponse(responseCode = "202", description = "Procesado: reservas reasignadas, pendientes o canceladas, y R20 si el "
            + "equipo sigue sin estar operativo")
    @ApiResponse(responseCode = "400", description = "Cuerpo inválido o ilegible (VALIDACION, con un error por campo)",
            content = @Content(mediaType = PROBLEMA, schema = @Schema(implementation = ProblemaDocumentado.class)))
    @ApiResponse(responseCode = "401", description = "Sin token, o con un token vencido o inválido (NO_AUTENTICADO)",
            content = @Content(mediaType = PROBLEMA, schema = @Schema(implementation = ProblemaDocumentado.class)))
    @ApiResponse(responseCode = "403", description = "El token no es el de servicio (PROHIBIDO)",
            content = @Content(mediaType = PROBLEMA, schema = @Schema(implementation = ProblemaDocumentado.class)))
    @ApiResponse(responseCode = "404", description = "ms-equipamiento no conoce el equipo (EQUIPO_NO_ENCONTRADO): no se toca ninguna noche, y "
            + "ms-equipamiento reintenta (decisión 0029)",
            content = @Content(mediaType = PROBLEMA, schema = @Schema(implementation = ProblemaDocumentado.class)))
    @ApiResponse(responseCode = "500", description = "Falló una reserva o quitarEquipo en una noche (ERROR_INTERNO): ms-equipamiento reintenta el evento",
            content = @Content(mediaType = PROBLEMA, schema = @Schema(implementation = ProblemaDocumentado.class)))
    @ApiResponse(responseCode = "503", description = "ms-equipamiento no responde en la consulta del final (SERVICIO_NO_DISPONIBLE): ms-equipamiento "
            + "reintenta el evento",
            content = @Content(mediaType = PROBLEMA, schema = @Schema(implementation = ProblemaDocumentado.class)))
    public void equipoNoOperativo(@Valid @RequestBody EventoEquipoPedido evento) {
        servicio.procesarEquipoNoOperativo(evento.equipoId());
    }
}
