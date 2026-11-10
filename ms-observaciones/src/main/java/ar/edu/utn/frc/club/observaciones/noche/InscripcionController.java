package ar.edu.utn.frc.club.observaciones.noche;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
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
@Tag(name = "Inscripciones", description = "Inscribirse en una noche pública, cancelar y consultar las inscripciones (proceso D)")
public class InscripcionController {

    private final InscripcionService servicio;

    public InscripcionController(InscripcionService servicio) {
        this.servicio = servicio;
    }

    /** Decisión 0026, punto 11. Sin colisión con /{id}/inscripciones: acá el segundo tramo es "mias". */
    @GetMapping("/inscripciones/mias")
    @PreAuthorize("hasRole('VISITANTE')")
    @Operation(summary = "Listar mis inscripciones",
            description = "Todas las propias, también las canceladas, ordenadas por id. Roles: VISITANTE")
    public List<InscripcionDTO> listarPropias(@AuthenticationPrincipal Jwt jwt) {
        return servicio.listarPropias(jwt.getSubject());
    }

    /** Dominio §9: consultar los inscriptos de una noche es de INSTRUCTOR y COMISION. */
    @GetMapping("/{id}/inscripciones")
    @PreAuthorize("hasAnyRole('INSTRUCTOR', 'COMISION')")
    @Operation(summary = "Listar los inscriptos de una noche",
            description = "Todas las inscripciones, también las canceladas, ordenadas por orden. Roles: INSTRUCTOR, COMISION")
    public List<InscripcionDTO> listarDeNoche(@PathVariable Long id) {
        return servicio.listarDeNoche(id);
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
