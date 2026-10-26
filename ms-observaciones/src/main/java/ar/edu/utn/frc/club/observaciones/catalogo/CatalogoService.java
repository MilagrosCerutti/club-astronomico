package ar.edu.utn.frc.club.observaciones.catalogo;

import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ar.edu.utn.frc.club.commons.error.RecursoNoEncontradoException;
import ar.edu.utn.frc.club.observaciones.catalogo.dto.ObjetoDTO;
import ar.edu.utn.frc.club.observaciones.catalogo.dto.ObjetoPedido;
import ar.edu.utn.frc.club.observaciones.catalogo.dto.SitioDTO;
import ar.edu.utn.frc.club.observaciones.catalogo.dto.SitioPedido;

/** Casos de uso del catálogo; convierte entidades a DTO dentro de la transacción. */
@Service
public class CatalogoService {
    private final ObjetoCelesteRepository objetos;
    private final SitioObservacionRepository sitios;

    public CatalogoService(ObjetoCelesteRepository objetos, SitioObservacionRepository sitios) {
        this.objetos = objetos;
        this.sitios = sitios;
    }

    @Transactional(readOnly = true)
    public List<ObjetoDTO> listarObjetos() {
        return objetos.findAllByOrderByIdAsc().stream().map(ObjetoDTO::desde).toList();
    }

    @Transactional(readOnly = true)
    public ObjetoDTO obtenerObjeto(Long id) {
        return ObjetoDTO.desde(buscarObjeto(id));
    }

    @Transactional
    public ObjetoDTO crearObjeto(ObjetoPedido pedido) {
        ObjetoCeleste objeto = new ObjetoCeleste(pedido.nombre(), pedido.fuente(), pedido.categoria(),
                pedido.horizonsId(), pedido.ascensionRectaGrados(), pedido.declinacionGrados());
        return ObjetoDTO.desde(objetos.save(objeto));
    }

    @Transactional
    public ObjetoDTO modificarObjeto(Long id, ObjetoPedido pedido) {
        ObjetoCeleste objeto = buscarObjeto(id);
        objeto.modificar(pedido.nombre(), pedido.fuente(), pedido.categoria(), pedido.horizonsId(),
                pedido.ascensionRectaGrados(), pedido.declinacionGrados());
        return ObjetoDTO.desde(objeto);
    }

    @Transactional(readOnly = true)
    public List<SitioDTO> listarSitios() {
        return sitios.findAllByOrderByIdAsc().stream().map(SitioDTO::desde).toList();
    }

    @Transactional
    public SitioDTO crearSitio(SitioPedido pedido) {
        SitioObservacion sitio = new SitioObservacion(pedido.nombre(), pedido.latitud(),
                pedido.longitud(), pedido.altitudMetros());
        return SitioDTO.desde(sitios.save(sitio));
    }

    /** También lo podrán usar reservas y factibilidad sin duplicar la búsqueda. */
    public ObjetoCeleste buscarObjeto(Long id) {
        return objetos.findById(id).orElseThrow(() -> new RecursoNoEncontradoException(
                "OBJETO_NO_ENCONTRADO", "No existe el objeto " + id));
    }

    public SitioObservacion buscarSitio(Long id) {
        return sitios.findById(id).orElseThrow(() -> new RecursoNoEncontradoException(
                "SITIO_NO_ENCONTRADO", "No existe el sitio " + id));
    }
}
