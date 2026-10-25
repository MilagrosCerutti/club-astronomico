package ar.edu.utn.frc.club.equipamiento.equipo;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import ar.edu.utn.frc.club.equipamiento.equipo.dto.PingDTO;

/** Esqueleto que camina (plan 8.2, etapa 2): con token 200, sin token 401. */
@RestController
public class PingController {

    @GetMapping("/api/equipos/ping")
    public PingDTO ping(@AuthenticationPrincipal Jwt jwt) {
        return new PingDTO("ms-equipamiento", jwt.getSubject());
    }
}
