package ar.edu.utn.frc.club.equipamiento.danio;

import static ar.edu.utn.frc.club.equipamiento.config.ErroresDocumentados.CONCURRENCIA;
import static ar.edu.utn.frc.club.equipamiento.config.ErroresDocumentados.CUERPO_INVALIDO;
import static ar.edu.utn.frc.club.equipamiento.config.ErroresDocumentados.EQUIPO_NO_ENCONTRADO;
import static ar.edu.utn.frc.club.equipamiento.config.ErroresDocumentados.ID_INVALIDO;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import ar.edu.utn.frc.club.equipamiento.danio.dto.DanioPedido;
import ar.edu.utn.frc.club.equipamiento.danio.dto.DanioRegistradoDTO;
import ar.edu.utn.frc.club.equipamiento.danio.dto.RegistroDanioDTO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

/** Daños de un equipo por la API pública (Anexo A.5; dominio, sección 9). */
@RestController
@Tag(name = "Daños", description = "Daños de un equipo (Anexo A.5)")
@RequestMapping("/api/equipos/{id}/danios")
public class DanioController {

    private final DanioService servicio;

    public DanioController(DanioService servicio) {
        this.servicio = servicio;
    }

    /** reportadoPor es el sub del token del instructor, nunca un campo del cuerpo (Anexo A.3). */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('INSTRUCTOR')")
    @Operation(summary = "Reportar un daño", description = "R7: el equipo queda FUERA_DE_SERVICIO. reportadoPor es el sub "
            + "del token; si el cuerpo lo trae, se ignora")
    @ApiResponse(responseCode = "201", description = "Daño registrado; el equipo quedó FUERA_DE_SERVICIO")
    @ApiResponse(responseCode = "400", description = CUERPO_INVALIDO + ", o " + ID_INVALIDO)
    @ApiResponse(responseCode = "404", description = EQUIPO_NO_ENCONTRADO)
    @ApiResponse(responseCode = "409", description = CONCURRENCIA)
    public DanioRegistradoDTO reportar(@PathVariable Long id, @Valid @RequestBody DanioPedido pedido,
                                       @AuthenticationPrincipal Jwt jwt) {
        return servicio.reportarPorInstructor(id, jwt.getSubject(), pedido.descripcion());
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('INSTRUCTOR', 'COMISION')")
    @Operation(summary = "Listar los daños de un equipo", description = "Por fecha, del más viejo al más nuevo")
    @ApiResponse(responseCode = "200", description = "Los daños del equipo")
    @ApiResponse(responseCode = "400", description = ID_INVALIDO)
    @ApiResponse(responseCode = "404", description = EQUIPO_NO_ENCONTRADO)
    public List<RegistroDanioDTO> listar(@PathVariable Long id) {
        return servicio.listar(id);
    }
}
