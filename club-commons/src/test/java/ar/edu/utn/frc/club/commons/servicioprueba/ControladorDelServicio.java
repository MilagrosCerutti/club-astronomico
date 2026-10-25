package ar.edu.utn.frc.club.commons.servicioprueba;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import ar.edu.utn.frc.club.commons.error.ReglaNegocioException;

/** Un controller cualquiera de un servicio, que lanza las excepciones de commons. */
@RestController
class ControladorDelServicio {

    @GetMapping("/servicio/regla")
    String regla() {
        throw new ReglaNegocioException("R8", "R8_ALTURA_MINIMA", "Marte queda por debajo de 25°");
    }

    @GetMapping("/servicio/acceso")
    String acceso() {
        throw new AccessDeniedException("Access Denied");
    }
}
