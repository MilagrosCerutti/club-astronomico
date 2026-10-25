package ar.edu.utn.frc.club.equipamiento.equipo;

import java.net.URI;
import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import ar.edu.utn.frc.club.equipamiento.equipo.dto.EquipoDTO;
import ar.edu.utn.frc.club.equipamiento.equipo.dto.EquipoPedido;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

/** Endpoints públicos de equipos (Anexo A.5; dominio, sección 9). */
@RestController
@Tag(name = "Equipos", description = "Consulta y gestión de equipos (Anexo A.5)")
@RequestMapping("/api/equipos")
public class EquipoController {

    private final EquipoService servicio;

    public EquipoController(EquipoService servicio) {
        this.servicio = servicio;
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('SOCIO', 'INSTRUCTOR', 'COMISION')")
    public List<EquipoDTO> listar() {
        return servicio.listar();
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('SOCIO', 'INSTRUCTOR', 'COMISION')")
    public EquipoDTO obtener(@PathVariable Long id) {
        return servicio.obtener(id);
    }

    @ApiResponse(responseCode = "201", description = "Equipo creado OPERATIVO y sin horas; Location con su URL")
    @PostMapping
    @PreAuthorize("hasRole('INSTRUCTOR')")
    public ResponseEntity<EquipoDTO> crear(@Valid @RequestBody EquipoPedido pedido) {
        EquipoDTO creado = servicio.crear(pedido);
        return ResponseEntity.created(URI.create("/api/equipos/" + creado.id())).body(creado);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('INSTRUCTOR')")
    public EquipoDTO modificar(@PathVariable Long id, @Valid @RequestBody EquipoPedido pedido) {
        return servicio.modificar(id, pedido);
    }

    @PostMapping("/{id}/mantenimiento/inicio")
    @PreAuthorize("hasRole('INSTRUCTOR')")
    public EquipoDTO iniciarMantenimiento(@PathVariable Long id) {
        return servicio.iniciarMantenimiento(id);
    }

    /** Vuelve a OPERATIVO y reinicia las horas (C.8). */
    @PostMapping("/{id}/mantenimiento/fin")
    @PreAuthorize("hasRole('INSTRUCTOR')")
    public EquipoDTO finalizarMantenimiento(@PathVariable Long id) {
        return servicio.finalizarMantenimiento(id);
    }

    /** Vuelve a OPERATIVO sin reiniciar las horas (C.8), o a EN_MANTENIMIENTO si ya las cumplió (decisión 0003). */
    @PostMapping("/{id}/reparacion")
    @PreAuthorize("hasRole('INSTRUCTOR')")
    public EquipoDTO reparar(@PathVariable Long id) {
        return servicio.reparar(id);
    }
}
