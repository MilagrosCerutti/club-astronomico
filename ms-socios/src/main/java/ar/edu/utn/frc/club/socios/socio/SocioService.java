package ar.edu.utn.frc.club.socios.socio;

import java.util.List;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import ar.edu.utn.frc.club.socios.socio.dto.CategoriaPedido;
import ar.edu.utn.frc.club.socios.socio.dto.CuotaPedido;
import ar.edu.utn.frc.club.socios.socio.dto.SocioAltaPedido;
import ar.edu.utn.frc.club.socios.socio.dto.SocioDTO;
import ar.edu.utn.frc.club.socios.socio.dto.SocioModificacionPedido;

/**
 * Consulta y gestión de socios (Anexo A.5; decisión 0022, punto 4). El permiso ya lo controló el @PreAuthorize del
 * controller.
 */
@Service
public class SocioService {

    private final SocioRepository socios;
    private final TransactionTemplate transacciones;
    private final TransactionTemplate lecturas;

    public SocioService(SocioRepository socios, PlatformTransactionManager administrador) {
        this.socios = socios;
        this.transacciones = new TransactionTemplate(administrador);
        this.lecturas = new TransactionTemplate(administrador);
        this.lecturas.setReadOnly(true);
    }

    /** Todos, ordenados por id, sin filtros ni paginación (decisión 0022, punto 4). */
    @Transactional(readOnly = true)
    public List<SocioDTO> listar() {
        return socios.findAll(Sort.by("id")).stream().map(SocioDTO::de).toList();
    }

    /** Un socio INACTIVO se devuelve igual: el 404 es solo para un sub que no es socio. */
    @Transactional(readOnly = true)
    public SocioDTO obtener(String id) {
        return SocioDTO.de(socios.findById(id).orElseThrow(() -> new SocioNoEncontradoException(id)));
    }

    /**
     * Decisión 0022, punto 5. No es @Transactional a propósito, como InasistenciaService (documento 05, 4.3): el INSERT
     * sale en el saveAndFlush, dentro de su transacción; si la clave primaria lo rechaza, esa transacción se deshace y
     * la sesión de Hibernate ya no sirve, así que la pregunta de si el socio existe va en otra transacción, de solo
     * lectura. Si no existe, el choque no era por el id y se deja pasar (500).
     */
    public SocioDTO crear(SocioAltaPedido pedido) {
        try {
            return transacciones.execute(estado -> SocioDTO.de(socios.saveAndFlush(
                    Socio.alta(pedido.id(), pedido.nombre(), pedido.categoria(), pedido.cuotaAlDia()))));
        } catch (DataIntegrityViolationException choque) {
            if (Boolean.TRUE.equals(lecturas.execute(estado -> socios.existsById(pedido.id())))) {
                throw new SocioDuplicadoException(pedido.id());
            }
            throw choque;
        }
    }

    @Transactional
    public SocioDTO modificar(String id, SocioModificacionPedido pedido) {
        Socio socio = paraActualizar(id);
        socio.modificar(pedido.nombre(), pedido.estado());
        return SocioDTO.de(socio);
    }

    @Transactional
    public SocioDTO cambiarCuota(String id, CuotaPedido pedido) {
        Socio socio = paraActualizar(id);
        socio.cambiarCuota(pedido.cuotaAlDia());
        return SocioDTO.de(socio);
    }

    @Transactional
    public SocioDTO cambiarCategoria(String id, CategoriaPedido pedido) {
        Socio socio = paraActualizar(id);
        socio.cambiarCategoria(pedido.categoria());
        return SocioDTO.de(socio);
    }

    /**
     * SELECT ... FOR UPDATE (el mismo bloqueo que usan las inasistencias). Hibernate escribe todas las columnas en cada
     * UPDATE: sin el bloqueo, un PATCH de cuota y otro de categoría al mismo tiempo leerían el mismo socio, y el
     * segundo volvería a escribir el valor viejo del campo que cambió el primero. Con el bloqueo, el segundo espera y
     * lee el socio ya cambiado. La elegibilidad no espera: sus lecturas no piden el bloqueo. El cambio se guarda al
     * confirmar la transacción, sin save(): el socio leído está administrado por Hibernate.
     */
    private Socio paraActualizar(String id) {
        return socios.buscarParaActualizar(id).orElseThrow(() -> new SocioNoEncontradoException(id));
    }
}
