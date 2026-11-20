package ar.edu.utn.frc.club.observaciones.catalogo;

import java.net.URI;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import ar.edu.utn.frc.club.observaciones.catalogo.dto.ObjetoDTO;
import ar.edu.utn.frc.club.observaciones.catalogo.dto.ObjetoPedido;
import ar.edu.utn.frc.club.observaciones.catalogo.dto.SitioDTO;
import ar.edu.utn.frc.club.observaciones.catalogo.dto.SitioPedido;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

/** Las seis rutas y los roles están fijados por el Anexo A.5. */
@RestController
@RequestMapping("/api/catalogo")
@Tag(name = "Catálogo", description = "Objetos celestes y sitios de observación")
public class CatalogoController {
    private final CatalogoService servicio;

    public CatalogoController(CatalogoService servicio) {
        this.servicio = servicio;
    }

    @GetMapping("/objetos")
    @PreAuthorize("hasAnyRole('SOCIO', 'INSTRUCTOR', 'COMISION')")
    @Operation(summary = "Listar objetos celestes", description = "Roles: SOCIO, INSTRUCTOR, COMISION")
    public ResponseEntity<List<ObjetoDTO>> listarObjetos() {
        return ResponseEntity.ok(servicio.listarObjetos());
    }

    @GetMapping("/objetos/{id}")
    @PreAuthorize("hasAnyRole('SOCIO', 'INSTRUCTOR', 'COMISION')")
    @Operation(summary = "Obtener un objeto celeste", description = "Roles: SOCIO, INSTRUCTOR, COMISION")
    public ResponseEntity<ObjetoDTO> obtenerObjeto(@PathVariable Long id) {
        return ResponseEntity.ok(servicio.obtenerObjeto(id));
    }

    @PostMapping("/objetos")
    @PreAuthorize("hasRole('INSTRUCTOR')")
    @Operation(summary = "Agregar un objeto celeste", description = "Roles: INSTRUCTOR")
    @ApiResponse(responseCode = "201", description = "Objeto creado; Location con su URL")
    public ResponseEntity<ObjetoDTO> crearObjeto(@Valid @RequestBody ObjetoPedido pedido) {
        ObjetoDTO creado = servicio.crearObjeto(pedido);
        return ResponseEntity.created(URI.create("/api/catalogo/objetos/" + creado.id())).body(creado);
    }

    @PutMapping("/objetos/{id}")
    @PreAuthorize("hasRole('INSTRUCTOR')")
    @Operation(summary = "Modificar un objeto celeste", description = "Roles: INSTRUCTOR")
    public ResponseEntity<ObjetoDTO> modificarObjeto(@PathVariable Long id,
            @Valid @RequestBody ObjetoPedido pedido) {
        return ResponseEntity.ok(servicio.modificarObjeto(id, pedido));
    }

    @GetMapping("/sitios")
    @PreAuthorize("hasAnyRole('SOCIO', 'INSTRUCTOR', 'COMISION')")
    @Operation(summary = "Listar sitios de observación", description = "Roles: SOCIO, INSTRUCTOR, COMISION")
    public ResponseEntity<List<SitioDTO>> listarSitios() {
        return ResponseEntity.ok(servicio.listarSitios());
    }

    @PostMapping("/sitios")
    @PreAuthorize("hasRole('INSTRUCTOR')")
    @Operation(summary = "Agregar un sitio de observación", description = "Roles: INSTRUCTOR")
    @ApiResponse(responseCode = "201", description = "Sitio creado; Location con su URL")
    public ResponseEntity<SitioDTO> crearSitio(@Valid @RequestBody SitioPedido pedido) {
        SitioDTO creado = servicio.crearSitio(pedido);
        return ResponseEntity.created(URI.create("/api/catalogo/sitios/" + creado.id())).body(creado);
    }
}
