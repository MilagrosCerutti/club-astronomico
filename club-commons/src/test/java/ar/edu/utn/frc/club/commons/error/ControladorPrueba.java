package ar.edu.utn.frc.club.commons.error;

import java.io.IOException;
import java.time.Instant;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import ar.edu.utn.frc.club.commons.tiempo.FranjaHoraria;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Valid;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

/** Controller que solo existe en los tests: cada ruta provoca un error distinto. */
@RestController
@RequestMapping("/prueba")
class ControladorPrueba {

    record PedidoPrueba(@NotNull @Positive Long equipoId, @NotBlank String nombre) {
    }

    private final Validator validador = Validation.buildDefaultValidatorFactory().getValidator();

    @GetMapping("/regla")
    String regla() {
        throw new ReglaNegocioException("R8", "R8_ALTURA_MINIMA",
                "Marte queda por debajo de 25° entre las 04:30 y las 05:00 UTC");
    }

    @GetMapping("/no-encontrado")
    String noEncontrado() {
        throw new RecursoNoEncontradoException("EQUIPO_NO_ENCONTRADO", "No existe el equipo 99");
    }

    @GetMapping("/conflicto")
    String conflicto() {
        throw new ConflictoException("SOLAPAMIENTO", "El equipo ya está reservado en esa franja");
    }

    @GetMapping("/prohibido")
    String prohibido() {
        throw new ProhibidoException("La reserva es de otro socio");
    }

    @GetMapping("/servicio")
    String servicio() {
        throw new ServicioNoDisponibleException("ms-socios no responde", new IOException("Read timed out"));
    }

    @GetMapping("/franja")
    String franja() {
        new FranjaHoraria(Instant.parse("2026-11-15T04:00:00Z"), Instant.parse("2026-11-15T02:00:00Z"));
        return "no llega";
    }

    @GetMapping("/acceso")
    String acceso() {
        throw new AccessDeniedException("Access Denied");
    }

    @GetMapping("/inesperado")
    String inesperado() {
        throw new IllegalStateException("SELECT * FROM socios.socio falló");
    }

    @PostMapping("/cuerpo")
    String cuerpo(@Valid @RequestBody PedidoPrueba pedido) {
        return "ok";
    }

    @GetMapping("/parametro/{id}")
    String parametro(@PathVariable @Positive Long id) {
        return "ok";
    }

    @GetMapping("/tipo")
    String tipo(@RequestParam Long numero) {
        return "ok";
    }

    @GetMapping("/restricciones")
    String restricciones() {
        throw new ConstraintViolationException(validador.validate(new PedidoPrueba(null, " ")));
    }
}
