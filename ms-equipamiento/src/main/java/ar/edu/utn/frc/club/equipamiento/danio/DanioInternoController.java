package ar.edu.utn.frc.club.equipamiento.danio;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import ar.edu.utn.frc.club.equipamiento.danio.dto.DanioInternoPedido;
import ar.edu.utn.frc.club.equipamiento.danio.dto.DanioRegistradoDTO;
import jakarta.validation.Valid;

/** El daño informado en un cierre (Anexo A.3). Acción del sistema: solo el token de servicio. */
@RestController
public class DanioInternoController {

    private final DanioService servicio;

    public DanioInternoController(DanioService servicio) {
        this.servicio = servicio;
    }

    /** 201 la primera vez; 200 con el mismo daño si llega otra vez con la misma reservaId. */
    @PostMapping("/internal/equipos/{id}/danios")
    @PreAuthorize("hasRole('SERVICIO')")
    public ResponseEntity<DanioRegistradoDTO> reportar(@PathVariable Long id,
                                                       @Valid @RequestBody DanioInternoPedido pedido) {
        ResultadoDanio resultado = servicio.reportarEnCierre(id, pedido.reservaId(), pedido.reportadoPor(),
                pedido.descripcion());
        return ResponseEntity.status(resultado.nuevo() ? HttpStatus.CREATED : HttpStatus.OK).body(resultado.danio());
    }
}
