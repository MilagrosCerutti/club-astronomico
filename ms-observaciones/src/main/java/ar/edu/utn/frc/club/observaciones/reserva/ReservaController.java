package ar.edu.utn.frc.club.observaciones.reserva;

import java.net.URI;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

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
@Tag(name = "Reservas", description = "Crear y modificar reservas (proceso A)")
public class ReservaController {

    private final ReservaService servicio;

    public ReservaController(ReservaService servicio) {
        this.servicio = servicio;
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
}
