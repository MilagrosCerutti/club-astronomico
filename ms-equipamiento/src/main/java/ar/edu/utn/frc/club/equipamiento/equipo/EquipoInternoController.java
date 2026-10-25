package ar.edu.utn.frc.club.equipamiento.equipo;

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
    public EquipoDTO obtener(@PathVariable Long id) {
        return servicio.obtener(id);
    }

    @GetMapping
    @PreAuthorize("isAuthenticated()")
    public List<EquipoDTO> buscar(@RequestParam(required = false) TipoEquipo tipo,
                                  @RequestParam(required = false) Aptitud aptitud,
                                  @RequestParam(required = false) EstadoEquipo estado) {
        return servicio.buscar(tipo, aptitud, estado);
    }

    /** Acción del sistema: un socio no puede sumarle horas a un equipo (dominio, sección 9). */
    @PostMapping("/{id}/horas")
    @PreAuthorize("hasRole('SERVICIO')")
    public HorasRegistradasDTO registrarHoras(@PathVariable Long id, @Valid @RequestBody HorasPedido pedido) {
        return servicio.registrarHoras(id, pedido.reservaId(), pedido.horas());
    }
}
