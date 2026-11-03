package ar.edu.utn.frc.club.observaciones.reasignacion;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import ar.edu.utn.frc.club.observaciones.reasignacion.dto.EventoEquipoPedido;
import io.swagger.v3.oas.annotations.Operation;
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

    private final ReasignacionService servicio;

    public EventoEquipoController(ReasignacionService servicio) {
        this.servicio = servicio;
    }

    @PostMapping("/internal/eventos/equipos-no-operativos")
    @PreAuthorize("hasRole('SERVICIO')")
    @ResponseStatus(HttpStatus.ACCEPTED)
    @Operation(summary = "Avisar que un equipo dejó de estar operativo",
            description = "Reasigna sus reservas futuras y aplica R20, y recién después responde 202. Repetirlo es seguro")
    public void equipoNoOperativo(@Valid @RequestBody EventoEquipoPedido evento) {
        servicio.procesarEquipoNoOperativo(evento.equipoId());
    }
}
