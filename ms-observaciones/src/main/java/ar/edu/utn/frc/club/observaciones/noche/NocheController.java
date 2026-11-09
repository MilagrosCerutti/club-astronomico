package ar.edu.utn.frc.club.observaciones.noche;

import java.net.URI;
import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import ar.edu.utn.frc.club.observaciones.noche.dto.NocheDTO;
import ar.edu.utn.frc.club.observaciones.noche.dto.NochePedido;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

/**
 * Rutas y roles del Anexo A.5 para las noches públicas. Acá se controla solo el rol: las reglas son de NocheService.
 * Los errores los traduce commons.
 */
@RestController
@RequestMapping("/api/noches")
@Tag(name = "Noches", description = "Crear y consultar noches públicas, y pasarlas a charla (proceso D)")
public class NocheController {

    private final NocheService servicio;

    public NocheController(NocheService servicio) {
        this.servicio = servicio;
    }

    @GetMapping
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Listar las noches públicas",
            description = "Todas, en cualquier estado, ordenadas por id. Cualquier usuario autenticado")
    public List<NocheDTO> listar() {
        return servicio.listar();
    }

    @GetMapping("/{id}")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Consultar una noche pública", description = "Cualquier usuario autenticado")
    public NocheDTO consultar(@PathVariable Long id) {
        return servicio.consultar(id);
    }

    @PostMapping
    @PreAuthorize("hasRole('INSTRUCTOR')")
    @Operation(summary = "Crear una noche pública",
            description = "Con al menos 48 h de anticipación y equipos operativos y libres. Queda PROGRAMADA. Roles: INSTRUCTOR")
    @ApiResponse(responseCode = "201", description = "Noche creada; Location con su URL")
    public ResponseEntity<NocheDTO> crear(@Valid @RequestBody NochePedido pedido) {
        NocheDTO creada = servicio.crear(pedido);
        return ResponseEntity.created(URI.create("/api/noches/" + creada.id())).body(creada);
    }

    @PostMapping("/{id}/charla")
    @PreAuthorize("hasRole('INSTRUCTOR')")
    @Operation(summary = "Pasar una noche a charla",
            description = "Solo una noche PROGRAMADA y antes de que empiece. Roles: INSTRUCTOR")
    public NocheDTO pasarACharla(@PathVariable Long id) {
        return servicio.pasarACharla(id);
    }
}
