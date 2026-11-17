package ar.edu.utn.frc.club.equipamiento.equipo;

import static ar.edu.utn.frc.club.equipamiento.config.ErroresDocumentados.CONCURRENCIA;
import static ar.edu.utn.frc.club.equipamiento.config.ErroresDocumentados.CUERPO_INVALIDO;
import static ar.edu.utn.frc.club.equipamiento.config.ErroresDocumentados.EQUIPO_NO_ENCONTRADO;
import static ar.edu.utn.frc.club.equipamiento.config.ErroresDocumentados.ID_INVALIDO;
import static ar.edu.utn.frc.club.equipamiento.config.ErroresDocumentados.TRANSICION_O_CONCURRENCIA;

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
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

/**
 * Endpoints públicos de equipos (Anexo A.5; dominio, sección 9). Cada @ApiResponse es un error que el endpoint de
 * verdad devuelve; el 401 y el 403 los agrega SwaggerConfig desde el @PreAuthorize.
 */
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
    @Operation(summary = "Listar los equipos")
    public List<EquipoDTO> listar() {
        return servicio.listar();
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('SOCIO', 'INSTRUCTOR', 'COMISION')")
    @Operation(summary = "Consultar un equipo")
    @ApiResponse(responseCode = "200", description = "El equipo")
    @ApiResponse(responseCode = "400", description = ID_INVALIDO)
    @ApiResponse(responseCode = "404", description = EQUIPO_NO_ENCONTRADO)
    public EquipoDTO obtener(@PathVariable Long id) {
        return servicio.obtener(id);
    }

    @PostMapping
    @PreAuthorize("hasRole('INSTRUCTOR')")
    @Operation(summary = "Dar de alta un equipo")
    @ApiResponse(responseCode = "201", description = "Equipo creado OPERATIVO y sin horas; Location con su URL")
    @ApiResponse(responseCode = "400", description = CUERPO_INVALIDO)
    public ResponseEntity<EquipoDTO> crear(@Valid @RequestBody EquipoPedido pedido) {
        EquipoDTO creado = servicio.crear(pedido);
        return ResponseEntity.created(URI.create("/api/equipos/" + creado.id())).body(creado);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('INSTRUCTOR')")
    @Operation(summary = "Modificar un equipo", description = "Sin estado ni horas: cambian por mantenimiento, reparación, horas y daños")
    @ApiResponse(responseCode = "200", description = "El equipo modificado")
    @ApiResponse(responseCode = "400", description = CUERPO_INVALIDO + ", o " + ID_INVALIDO)
    @ApiResponse(responseCode = "404", description = EQUIPO_NO_ENCONTRADO)
    @ApiResponse(responseCode = "409", description = CONCURRENCIA)
    public EquipoDTO modificar(@PathVariable Long id, @Valid @RequestBody EquipoPedido pedido) {
        return servicio.modificar(id, pedido);
    }

    @PostMapping("/{id}/mantenimiento/inicio")
    @PreAuthorize("hasRole('INSTRUCTOR')")
    @Operation(summary = "Iniciar el mantenimiento", description = "Solo desde OPERATIVO: pasa a EN_MANTENIMIENTO")
    @ApiResponse(responseCode = "200", description = "El equipo EN_MANTENIMIENTO")
    @ApiResponse(responseCode = "400", description = ID_INVALIDO)
    @ApiResponse(responseCode = "404", description = EQUIPO_NO_ENCONTRADO)
    @ApiResponse(responseCode = "409", description = TRANSICION_O_CONCURRENCIA)
    public EquipoDTO iniciarMantenimiento(@PathVariable Long id) {
        return servicio.iniciarMantenimiento(id);
    }

    /** Vuelve a OPERATIVO y reinicia las horas (C.8). */
    @PostMapping("/{id}/mantenimiento/fin")
    @PreAuthorize("hasRole('INSTRUCTOR')")
    @Operation(summary = "Terminar el mantenimiento", description = "Solo desde EN_MANTENIMIENTO: vuelve a OPERATIVO y reinicia las horas")
    @ApiResponse(responseCode = "200", description = "El equipo OPERATIVO, con 0 horas")
    @ApiResponse(responseCode = "400", description = ID_INVALIDO)
    @ApiResponse(responseCode = "404", description = EQUIPO_NO_ENCONTRADO)
    @ApiResponse(responseCode = "409", description = TRANSICION_O_CONCURRENCIA)
    public EquipoDTO finalizarMantenimiento(@PathVariable Long id) {
        return servicio.finalizarMantenimiento(id);
    }

    /** Vuelve a OPERATIVO sin reiniciar las horas (C.8), o a EN_MANTENIMIENTO si ya las cumplió (decisión 0003). */
    @PostMapping("/{id}/reparacion")
    @PreAuthorize("hasRole('INSTRUCTOR')")
    @Operation(summary = "Reparar un equipo", description = "Solo desde FUERA_DE_SERVICIO: vuelve a OPERATIVO sin "
            + "reiniciar las horas, o a EN_MANTENIMIENTO si ya cumplió las de mantenimiento")
    @ApiResponse(responseCode = "200", description = "El equipo reparado")
    @ApiResponse(responseCode = "400", description = ID_INVALIDO)
    @ApiResponse(responseCode = "404", description = EQUIPO_NO_ENCONTRADO)
    @ApiResponse(responseCode = "409", description = TRANSICION_O_CONCURRENCIA)
    public EquipoDTO reparar(@PathVariable Long id) {
        return servicio.reparar(id);
    }
}
