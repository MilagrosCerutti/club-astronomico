package ar.edu.utn.frc.club.equipamiento.equipo;

import static ar.edu.utn.frc.club.equipamiento.config.ErroresDocumentados.CONCURRENCIA_POR_RESERVA;
import static ar.edu.utn.frc.club.equipamiento.config.ErroresDocumentados.CUERPO_INVALIDO;
import static ar.edu.utn.frc.club.equipamiento.config.ErroresDocumentados.EQUIPO_NO_ENCONTRADO;
import static ar.edu.utn.frc.club.equipamiento.config.ErroresDocumentados.ID_INVALIDO;
import static ar.edu.utn.frc.club.equipamiento.config.ErroresDocumentados.PARAMETRO_INVALIDO;

import java.util.List;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import ar.edu.utn.frc.club.equipamiento.equipo.dto.EquipoDTO;
import ar.edu.utn.frc.club.equipamiento.equipo.dto.HorasPedido;
import ar.edu.utn.frc.club.equipamiento.equipo.dto.HorasRegistradasDTO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

/**
 * Endpoints que usa ms-observaciones (Anexo A.3). El Gateway no enruta /internal/** (plan 2.2), pero
 * igual se exige el JWT: las consultas aceptan el de la usuaria o el de servicio; las acciones del
 * sistema, solo el de servicio.
 */
@RestController
@Tag(name = "Internos: equipos", description = "Solo entre servicios: el Gateway no enruta /internal (Anexo A.3)")
@RequestMapping("/internal/equipos")
public class EquipoInternoController {

    private final EquipoService servicio;

    public EquipoInternoController(EquipoService servicio) {
        this.servicio = servicio;
    }

    @GetMapping("/{id}")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Consultar un equipo", description = "Con el token de la usuaria o el de servicio")
    @ApiResponse(responseCode = "200", description = "El equipo")
    @ApiResponse(responseCode = "400", description = ID_INVALIDO)
    @ApiResponse(responseCode = "404", description = EQUIPO_NO_ENCONTRADO)
    public EquipoDTO obtener(@PathVariable Long id) {
        return servicio.obtener(id);
    }

    @GetMapping
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Buscar equipos por tipo, aptitud y estado", description = "Los tres parámetros son opcionales. "
            + "PLANETARIA o CIELO_PROFUNDO devuelven también los AMBAS. Con el token de la usuaria o el de servicio")
    @ApiResponse(responseCode = "200", description = "Los equipos que cumplen, por id")
    @ApiResponse(responseCode = "400", description = PARAMETRO_INVALIDO)
    public List<EquipoDTO> buscar(@RequestParam(required = false) TipoEquipo tipo,
                                  @RequestParam(required = false) Aptitud aptitud,
                                  @RequestParam(required = false) EstadoEquipo estado) {
        return servicio.buscar(tipo, aptitud, estado);
    }

    /** Acción del sistema: un socio no puede sumarle horas a un equipo (dominio, sección 9). */
    @PostMapping("/{id}/horas")
    @PreAuthorize("hasRole('SERVICIO')")
    @Operation(summary = "Sumar las horas de uso de una reserva", description = "R6: al llegar a las de mantenimiento pasa a "
            + "EN_MANTENIMIENTO. Idempotente por reservaId: la segunda vez devuelve el equipo sin sumar")
    @ApiResponse(responseCode = "200", description = "El equipo con sus horas y su estado")
    @ApiResponse(responseCode = "400", description = CUERPO_INVALIDO + ", o " + ID_INVALIDO)
    @ApiResponse(responseCode = "404", description = EQUIPO_NO_ENCONTRADO)
    @ApiResponse(responseCode = "409", description = CONCURRENCIA_POR_RESERVA)
    public HorasRegistradasDTO registrarHoras(@PathVariable Long id, @Valid @RequestBody HorasPedido pedido) {
        return servicio.registrarHoras(id, pedido.reservaId(), pedido.horas());
    }
}
