package ar.edu.utn.frc.club.observaciones.reserva;

import java.net.URI;
import java.util.List;
import java.util.Set;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import ar.edu.utn.frc.club.commons.seguridad.Roles;
import ar.edu.utn.frc.club.observaciones.reserva.dto.ReservaDTO;
import ar.edu.utn.frc.club.observaciones.reserva.dto.ReservaPedido;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

/**
 * Rutas y rol del Anexo A.5. El socio es siempre el sub del token (proceso A, paso 1). Acá se controla solo el rol:
 * que la reserva sea del socio lo controla ReservaService, que es quien la lee (R15). Los errores los traduce commons.
 */
@RestController
@RequestMapping("/api/reservas")
@Tag(name = "Reservas", description = "Crear y modificar reservas (proceso A), y consultarlas y cancelarlas (R15)")
public class ReservaController {

    /** Decisión 0014, punto 4: con cualquiera de estos dos roles ve todas, aunque también tenga SOCIO. */
    private static final Set<String> AUTORIDADES_QUE_VEN_TODAS =
            Set.of(Roles.PREFIJO + Roles.INSTRUCTOR, Roles.PREFIJO + Roles.COMISION);

    private final ReservaService servicio;

    public ReservaController(ReservaService servicio) {
        this.servicio = servicio;
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('SOCIO', 'INSTRUCTOR', 'COMISION')")
    @Operation(summary = "Listar reservas",
            description = "SOCIO ve las propias; INSTRUCTOR y COMISION, todas. Ordenadas por id")
    public List<ReservaDTO> listar(@AuthenticationPrincipal Jwt jwt, Authentication autenticacion) {
        return servicio.listar(jwt.getSubject(), veTodas(autenticacion));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('SOCIO', 'INSTRUCTOR', 'COMISION')")
    @Operation(summary = "Consultar una reserva",
            description = "SOCIO solo la propia: si es ajena, 403. INSTRUCTOR y COMISION, cualquiera")
    public ReservaDTO consultar(@PathVariable Long id, @AuthenticationPrincipal Jwt jwt,
                                Authentication autenticacion) {
        return servicio.consultar(id, jwt.getSubject(), veTodas(autenticacion));
    }

    /** Se calcula acá para que el servicio no dependa de Spring Security (decisión 0014, punto 10). */
    private static boolean veTodas(Authentication autenticacion) {
        return autenticacion.getAuthorities().stream()
                .anyMatch(autoridad -> AUTORIDADES_QUE_VEN_TODAS.contains(autoridad.getAuthority()));
    }

    @PostMapping
    @PreAuthorize("hasRole('SOCIO')")
    @Operation(summary = "Crear una reserva",
            description = "Queda CONFIRMADA o CONDICIONAL, o se rechaza con la regla que no se cumple")
    public ResponseEntity<ReservaDTO> crear(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody ReservaPedido pedido) {
        ReservaDTO creada = servicio.crear(jwt.getSubject(), pedido);
        return ResponseEntity.created(URI.create("/api/reservas/" + creada.id())).body(creada);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('SOCIO')")
    @Operation(summary = "Modificar una reserva propia",
            description = "Solo CONFIRMADA o CONDICIONAL, con el inicio actual y el nuevo a 2 h o más. Si falla, queda como estaba")
    public ReservaDTO modificar(@PathVariable Long id, @AuthenticationPrincipal Jwt jwt,
                                @Valid @RequestBody ReservaPedido pedido) {
        return servicio.modificar(id, jwt.getSubject(), pedido);
    }

    /**
     * Sin cuerpo: el motivo es siempre SOCIO (decisión 0014, punto 2). No recibe los roles: cancelar es solo del SOCIO
     * dueño, sin importar qué otros roles tenga (punto 4).
     */
    @PostMapping("/{id}/cancelacion")
    @PreAuthorize("hasRole('SOCIO')")
    @Operation(summary = "Cancelar una reserva propia",
            description = "Solo antes de que empiece. Con menos de 3 h cuenta como inasistencia, salvo con la "
                    + "advertencia CLIMA_DESFAVORABLE o en REACOMODO_PENDIENTE")
    public ReservaDTO cancelar(@PathVariable Long id, @AuthenticationPrincipal Jwt jwt) {
        return servicio.cancelar(id, jwt.getSubject());
    }
}
