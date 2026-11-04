package ar.edu.utn.frc.club.socios.socio;

import java.net.URI;
import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import ar.edu.utn.frc.club.socios.socio.dto.CategoriaPedido;
import ar.edu.utn.frc.club.socios.socio.dto.CuotaPedido;
import ar.edu.utn.frc.club.socios.socio.dto.SocioAltaPedido;
import ar.edu.utn.frc.club.socios.socio.dto.SocioDTO;
import ar.edu.utn.frc.club.socios.socio.dto.SocioModificacionPedido;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

/**
 * Endpoints públicos de socios (Anexo A.5; decisión 0023). Orden de los controles, sin código extra (0023, punto 9):
 * 401 (filtro de seguridad) → 400 (Spring valida @IdSocio y el cuerpo antes de llamar al método) → 403
 * (@PreAuthorize, al llamarlo) → 404 (el servicio no encuentra al socio) → 409 (alta repetida). Sin @Validated en la
 * clase: Spring 6.1 valida los parámetros solo, y un proxy más haría que el orden entre el 400 y el 403 dependiera de
 * cuál se aplica primero.
 */
@RestController
@Tag(name = "Socios", description = "Consulta y gestión de socios (Anexo A.5)")
@RequestMapping("/api/socios")
public class SocioController {

    private final SocioService servicio;

    public SocioController(SocioService servicio) {
        this.servicio = servicio;
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('COMISION', 'INSTRUCTOR')")
    @Operation(summary = "Listar socios", description = "Todos, ordenados por id")
    public List<SocioDTO> listar() {
        return servicio.listar();
    }

    /** Ruta literal: Spring la prefiere antes que /{id}, así "yo" nunca llega como id. */
    @GetMapping("/yo")
    @PreAuthorize("hasRole('SOCIO')")
    @Operation(summary = "Consultar el socio propio", description = "El socio del sub del token")
    public SocioDTO yo(@AuthenticationPrincipal Jwt jwt) {
        return servicio.obtener(jwt.getSubject());
    }

    /** A.5: un SOCIO no usa esta ruta, ni para sí mismo (recibe 403): para eso está /yo. */
    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('COMISION', 'INSTRUCTOR')")
    @Operation(summary = "Consultar un socio")
    public SocioDTO obtener(@PathVariable @IdSocio String id) {
        return servicio.obtener(id);
    }

    /**
     * Location relativo, como en ms-equipamiento y ms-observaciones: la ruta pública es la misma que la del servicio,
     * y el Gateway no lo cambia. Armarlo con la URL del pedido mostraría el host interno (http://ms-socios:8081).
     */
    @PostMapping
    @PreAuthorize("hasRole('COMISION')")
    @Operation(summary = "Dar de alta un socio",
            description = "El id es el sub del usuario que el administrador ya creó en Keycloak. Nace ACTIVO")
    @ApiResponse(responseCode = "201", description = "Socio creado; Location con su URL")
    public ResponseEntity<SocioDTO> crear(@Valid @RequestBody SocioAltaPedido pedido) {
        SocioDTO creado = servicio.crear(pedido);
        return ResponseEntity.created(URI.create("/api/socios/" + creado.id())).body(creado);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('COMISION')")
    @Operation(summary = "Modificar un socio", description = "Nombre y estado. La baja es estado INACTIVO")
    public SocioDTO modificar(@PathVariable @IdSocio String id, @Valid @RequestBody SocioModificacionPedido pedido) {
        return servicio.modificar(id, pedido);
    }

    @PatchMapping("/{id}/cuota")
    @PreAuthorize("hasRole('COMISION')")
    @Operation(summary = "Cambiar la cuota de un socio")
    public SocioDTO cambiarCuota(@PathVariable @IdSocio String id, @Valid @RequestBody CuotaPedido pedido) {
        return servicio.cambiarCuota(id, pedido);
    }

    @PatchMapping("/{id}/categoria")
    @PreAuthorize("hasRole('COMISION')")
    @Operation(summary = "Cambiar la categoría de un socio")
    public SocioDTO cambiarCategoria(@PathVariable @IdSocio String id, @Valid @RequestBody CategoriaPedido pedido) {
        return servicio.cambiarCategoria(id, pedido);
    }
}
