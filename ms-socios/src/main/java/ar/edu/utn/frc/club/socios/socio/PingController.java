package ar.edu.utn.frc.club.socios.socio;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import ar.edu.utn.frc.club.socios.socio.dto.PingDTO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

/**
 * Esqueleto que camina (plan 8.2, etapa 2): con token 200, sin token 401.
 * Sin @PreAuthorize: A.5 pide "autenticado, cualquier rol", y eso ya lo exige SeguridadConfig.
 */
@RestController
@Tag(name = "Ping", description = "Esqueleto que camina (plan 8.2, etapa 2)")
public class PingController {

    @GetMapping("/api/socios/ping")
    @Operation(summary = "Probar el servicio", description = "Responde el nombre del servicio y el sub del token")
    public PingDTO ping(@AuthenticationPrincipal Jwt jwt) {
        return new PingDTO("ms-socios", jwt.getSubject());
    }
}
