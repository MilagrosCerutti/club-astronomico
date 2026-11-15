package ar.edu.utn.frc.club.observaciones.cierre;

import java.util.List;

import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import ar.edu.utn.frc.club.commons.error.ErrorCampo;
import ar.edu.utn.frc.club.commons.error.Problemas;
import ar.edu.utn.frc.club.commons.seguridad.Roles;
import ar.edu.utn.frc.club.observaciones.cierre.dto.CierrePedido;
import ar.edu.utn.frc.club.observaciones.reserva.dto.ReservaDTO;
import ar.edu.utn.frc.club.observaciones.config.ProblemaDocumentado;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;

/**
 * Ruta y rol del Anexo A.5. Acá se controla solo el rol: que la reserva sea del socio lo controla CierreSesionService,
 * que es quien la lee. Los errores los traduce commons, salvo el tope de horas (decisión 0015, punto 8).
 */
@RestController
@Tag(name = "Cierre de sesión", description = "Cerrar una reserva indicando asistencia, horas de uso y daño (proceso C)")
public class CierreController {

    private static final String AUTORIDAD_INSTRUCTOR = Roles.PREFIJO + Roles.INSTRUCTOR;

    /** Todos los errores son el ProblemDetail de commons; los roles van a mano, como en el resto del servicio (0005, punto 10). */
    private static final String PROBLEMA = "application/problem+json";

    private final CierreSesionService servicio;

    public CierreController(CierreSesionService servicio) {
        this.servicio = servicio;
    }

    @PostMapping("/api/reservas/{id}/cierre")
    @PreAuthorize("hasAnyRole('SOCIO', 'INSTRUCTOR')")
    @Operation(summary = "Cerrar una sesión",
            description = "El socio dueño o un instructor, desde el inicio del turno hasta 24 h después del fin. "
                    + "Solo un instructor puede indicar que el socio no asistió. Si otro servicio no responde, 503 y "
                    + "queda como estaba.\n\nRoles: SOCIO, INSTRUCTOR")
    @ApiResponse(responseCode = "200", description = "La reserva FINALIZADA")
    @ApiResponse(responseCode = "400", description = "Cuerpo inválido o ilegible, id que no es un número, o horasUso mayores que el turno (VALIDACION, "
            + "con un error por campo)",
            content = @Content(mediaType = PROBLEMA, schema = @Schema(implementation = ProblemaDocumentado.class)))
    @ApiResponse(responseCode = "401", description = "Sin token, o con un token vencido o inválido (NO_AUTENTICADO)",
            content = @Content(mediaType = PROBLEMA, schema = @Schema(implementation = ProblemaDocumentado.class)))
    @ApiResponse(responseCode = "403", description = "Sin el rol, una reserva ajena, o asistio false sin ser instructor (PROHIBIDO)",
            content = @Content(mediaType = PROBLEMA, schema = @Schema(implementation = ProblemaDocumentado.class)))
    @ApiResponse(responseCode = "404", description = "La reserva no existe (RESERVA_NO_ENCONTRADA), o ms-equipamiento o ms-socios no conocen el equipo o "
            + "el socio (EQUIPO_NO_ENCONTRADO, SOCIO_NO_ENCONTRADO)",
            content = @Content(mediaType = PROBLEMA, schema = @Schema(implementation = ProblemaDocumentado.class)))
    @ApiResponse(responseCode = "409", description = "La reserva no está CONFIRMADA ni CONDICIONAL (TRANSICION_INVALIDA), u otro cambio la guardó mientras "
            + "se cerraba (MODIFICACION_CONCURRENTE)",
            content = @Content(mediaType = PROBLEMA, schema = @Schema(implementation = ProblemaDocumentado.class)))
    @ApiResponse(responseCode = "422", description = "Fuera de la ventana: antes del inicio del turno o más de 24 h después del fin (R15_FUERA_DE_PLAZO)",
            content = @Content(mediaType = PROBLEMA, schema = @Schema(implementation = ProblemaDocumentado.class)))
    @ApiResponse(responseCode = "503", description = "ms-equipamiento o ms-socios no responden: la reserva queda como estaba (SERVICIO_NO_DISPONIBLE)",
            content = @Content(mediaType = PROBLEMA, schema = @Schema(implementation = ProblemaDocumentado.class)))
    public ReservaDTO cerrar(@PathVariable Long id, @AuthenticationPrincipal Jwt jwt, Authentication autenticacion,
                             @Valid @RequestBody CierrePedido pedido) {
        return servicio.cerrar(id, jwt.getSubject(), esInstructor(autenticacion), pedido);
    }

    /** Se calcula acá para que el servicio no dependa de Spring Security (decisión 0015, punto 12). */
    private static boolean esInstructor(Authentication autenticacion) {
        return autenticacion.getAuthorities().stream()
                .anyMatch(autoridad -> AUTORIDAD_INSTRUCTOR.equals(autoridad.getAuthority()));
    }

    /** El mismo formato de todos los 400: commons no tiene una excepción de servicio que lleve "errores". */
    @ExceptionHandler(HorasUsoInvalidasException.class)
    ResponseEntity<ProblemDetail> horasUsoInvalidas(HorasUsoInvalidasException ex, HttpServletRequest pedido) {
        List<ErrorCampo> errores = List.of(new ErrorCampo(HorasUsoInvalidasException.CAMPO, ex.getMessage()));
        return ResponseEntity.badRequest().body(Problemas.validacion(ex.getMessage(), errores, pedido.getRequestURI()));
    }
}
