package ar.edu.utn.frc.club.commons.seguridad.servicioprueba;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** Dos endpoints: uno protegido con @PreAuthorize, como en los servicios, y otro con una regla por URL del filtro. */
@RestController
class ControladorSeguridadPrueba {

    @GetMapping("/prueba/socio")
    @PreAuthorize("hasRole('SOCIO')")
    String socio(Authentication autenticacion) {
        return autenticacion.getName();
    }

    @GetMapping("/prueba/instructor-por-url")
    String instructorPorUrl() {
        return "ok";
    }
}
