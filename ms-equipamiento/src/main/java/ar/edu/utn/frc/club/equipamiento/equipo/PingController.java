package ar.edu.utn.frc.club.equipamiento.equipo;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import ar.edu.utn.frc.club.equipamiento.equipo.dto.PingDTO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

/** Esqueleto que camina (plan 8.2, etapa 2): con token 200, sin token 401. */
@RestController
@Tag(name = "Ping", description = "Esqueleto que camina (plan 8.2, etapa 2)")
public class PingController {

    @GetMapping("/api/equipos/ping")
    @Operation(summary = "Ping con token", description = "Devuelve el servicio y el sub del token")
    public PingDTO ping(@AuthenticationPrincipal Jwt jwt) {
        return new PingDTO("ms-equipamiento", jwt.getSubject());
    }
}
