package ar.edu.utn.frc.club.socios.socio;

import java.util.List;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import ar.edu.utn.frc.club.socios.socio.dto.SocioDTO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

/**
 * Endpoints públicos de socios (Anexo A.5; decisión 0022). Orden de los controles, sin código extra (0022, punto 9):
 * 401 (filtro de seguridad) → 400 (Spring valida @IdSocio antes de llamar al método) → 403 (@PreAuthorize, al
 * llamarlo) → 404 (el servicio no encuentra al socio). Sin @Validated en la clase: Spring 6.1 valida los parámetros
 * solo, y un proxy más haría que el orden entre el 400 y el 403 dependiera de cuál se aplica primero.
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
}
