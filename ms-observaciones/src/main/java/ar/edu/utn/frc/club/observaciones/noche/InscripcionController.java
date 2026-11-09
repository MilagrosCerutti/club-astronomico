package ar.edu.utn.frc.club.observaciones.noche;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import ar.edu.utn.frc.club.observaciones.noche.dto.InscripcionDTO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

/**
 * Rutas y roles de las inscripciones (Anexo A.5). Acá se controla solo el rol: las reglas y la propiedad son de
 * InscripcionService. La persona es siempre el sub del token: ningún endpoint lee un cuerpo.
 */
@RestController
@RequestMapping("/api/noches")
@Tag(name = "Inscripciones", description = "Inscribirse en una noche pública y cancelar la inscripción (proceso D)")
public class InscripcionController {

    private final InscripcionService servicio;

    public InscripcionController(InscripcionService servicio) {
        this.servicio = servicio;
    }

    /** 201 sin Location: el Anexo A.5 no tiene un GET de una inscripción (decisión 0026, punto 10). */
    @PostMapping("/{id}/inscripciones")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('VISITANTE')")
    @Operation(summary = "Inscribirse en una noche pública",
            description = "Hasta que la noche empieza. Con lugar queda CONFIRMADA; sin lugar, EN_ESPERA. Roles: VISITANTE")
    public InscripcionDTO inscribir(@PathVariable Long id, @AuthenticationPrincipal Jwt jwt) {
        return servicio.inscribir(id, jwt.getSubject());
    }

    /** 200 con el recurso cambiado, como la cancelación de una reserva (decisión 0026, punto 10). */
    @PostMapping("/{id}/inscripciones/{iid}/cancelacion")
    @PreAuthorize("hasRole('VISITANTE')")
    @Operation(summary = "Cancelar la inscripción propia",
            description = "Hasta que la noche empieza. Si estaba CONFIRMADA, se promueve a la primera en espera. Si es ajena, 403. Roles: VISITANTE")
    public InscripcionDTO cancelar(@PathVariable Long id, @PathVariable Long iid, @AuthenticationPrincipal Jwt jwt) {
        return servicio.cancelar(id, iid, jwt.getSubject());
    }
}
