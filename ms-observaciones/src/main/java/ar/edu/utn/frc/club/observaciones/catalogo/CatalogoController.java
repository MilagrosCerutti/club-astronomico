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
    @Operation(summary = "Listar objetos celestes")
    public List<ObjetoDTO> listarObjetos() {
        return servicio.listarObjetos();
    }

    @GetMapping("/objetos/{id}")
    @PreAuthorize("hasAnyRole('SOCIO', 'INSTRUCTOR', 'COMISION')")
    @Operation(summary = "Obtener un objeto celeste")
    public ObjetoDTO obtenerObjeto(@PathVariable Long id) {
        return servicio.obtenerObjeto(id);
    }

    @PostMapping("/objetos")
    @PreAuthorize("hasRole('INSTRUCTOR')")
    @Operation(summary = "Agregar un objeto celeste")
    public ResponseEntity<ObjetoDTO> crearObjeto(@Valid @RequestBody ObjetoPedido pedido) {
        ObjetoDTO creado = servicio.crearObjeto(pedido);
        return ResponseEntity.created(URI.create("/api/catalogo/objetos/" + creado.id())).body(creado);
    }

    @PutMapping("/objetos/{id}")
    @PreAuthorize("hasRole('INSTRUCTOR')")
    @Operation(summary = "Modificar un objeto celeste")
    public ObjetoDTO modificarObjeto(@PathVariable Long id, @Valid @RequestBody ObjetoPedido pedido) {
        return servicio.modificarObjeto(id, pedido);
    }

    @GetMapping("/sitios")
    @PreAuthorize("hasAnyRole('SOCIO', 'INSTRUCTOR', 'COMISION')")
    @Operation(summary = "Listar sitios de observación")
    public List<SitioDTO> listarSitios() {
        return servicio.listarSitios();
    }

    @PostMapping("/sitios")
    @PreAuthorize("hasRole('INSTRUCTOR')")
    @Operation(summary = "Agregar un sitio de observación")
    public ResponseEntity<SitioDTO> crearSitio(@Valid @RequestBody SitioPedido pedido) {
        SitioDTO creado = servicio.crearSitio(pedido);
        return ResponseEntity.created(URI.create("/api/catalogo/sitios/" + creado.id())).body(creado);
    }
}
