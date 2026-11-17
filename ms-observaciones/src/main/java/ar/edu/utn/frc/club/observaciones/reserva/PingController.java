package ar.edu.utn.frc.club.observaciones.reserva;

import static org.springframework.http.MediaType.APPLICATION_JSON_VALUE;
import static org.springframework.http.MediaType.APPLICATION_PROBLEM_JSON_VALUE;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import ar.edu.utn.frc.club.observaciones.reserva.dto.PingDTO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;

/**
 * Esqueleto que camina (plan 8.2, etapa 2): con token 200, sin token 401.
 * Sin @PreAuthorize: A.5 pide "autenticado, cualquier rol", y eso ya lo exige SeguridadConfig.
 * No tiene 400: no recibe parámetros ni cuerpo (documento 17 de D, sección 4.1).
 */
@RestController
@Tag(name = "Ping", description = "Esqueleto que camina (plan 8.2, etapa 2)")
public class PingController {

    @GetMapping("/api/reservas/ping")
    @Operation(summary = "Ping de ms-observaciones",
            description = "Responde el nombre del servicio y el sub del token.\n\nRoles: cualquier rol autenticado")
    @ApiResponse(responseCode = "200", description = "El servicio responde, con el sub del token",
            content = @Content(mediaType = APPLICATION_JSON_VALUE, schema = @Schema(implementation = PingDTO.class)))
    @ApiResponse(responseCode = "401", description = ReservaController.NO_AUTENTICADO,
            content = @Content(mediaType = APPLICATION_PROBLEM_JSON_VALUE))
    public PingDTO ping(@AuthenticationPrincipal Jwt jwt) {
        return new PingDTO("ms-observaciones", jwt.getSubject());
    }
}
