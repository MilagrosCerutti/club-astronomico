package ar.edu.utn.frc.club.socios.elegibilidad;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import ar.edu.utn.frc.club.socios.elegibilidad.dto.ElegibilidadDTO;
import ar.edu.utn.frc.club.socios.habilitacion.TipoHabilitacion;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

/**
 * Endpoint que usa ms-observaciones (Anexo A.3; docs/contratos/socios.md). El Gateway no enruta /internal/**
 * (plan 2.2), pero igual se exige el JWT: el del socio que reserva o el de servicio.
 * Orden de los controles del contrato, sin código extra: 401 (filtro de seguridad) → 400 (Spring no puede
 * convertir habilitacion antes de llamar al método) → 403 (@PreAuthorize, al llamarlo, sin tocar la base)
 * → 404 (el servicio no encuentra al socio).
 */
@RestController
@Tag(name = "Internos: socios", description = "Solo entre servicios: el Gateway no enruta /internal (Anexo A.3)")
@RequestMapping("/internal/socios")
public class ElegibilidadInternoController {

    private final ElegibilidadService servicio;

    public ElegibilidadInternoController(ElegibilidadService servicio) {
        this.servicio = servicio;
    }

    /**
     * A.3: SERVICIO, INSTRUCTOR o COMISION, o SOCIO si el sub es el suyo. authentication.name es el sub, porque así
     * lo arma el conversor de commons (decisión 0011, punto 3). Un SOCIO recibe el mismo 403 si el sub ajeno
     * existe y si no: no puede averiguar qué socios hay.
     */
    @GetMapping("/{sub}/elegibilidad")
    @PreAuthorize("hasAnyRole('SERVICIO', 'INSTRUCTOR', 'COMISION') or (hasRole('SOCIO') and #sub == authentication.name)")
    @Operation(summary = "Consultar la elegibilidad de un socio",
            description = "Para R1, R2 y R3 al reservar. habilitacion es opcional: si no viene, habilitado es true")
    public ElegibilidadDTO consultar(@PathVariable String sub,
                                     @RequestParam(required = false) TipoHabilitacion habilitacion) {
        return servicio.consultar(sub, habilitacion);
    }
}
