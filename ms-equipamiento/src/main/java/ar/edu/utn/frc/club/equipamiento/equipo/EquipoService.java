package ar.edu.utn.frc.club.equipamiento.equipo;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import ar.edu.utn.frc.club.commons.error.RecursoNoEncontradoException;
import ar.edu.utn.frc.club.equipamiento.equipo.dto.EquipoDTO;
import ar.edu.utn.frc.club.equipamiento.equipo.dto.EquipoPedido;

/**
 * Casos de uso de los equipos. Las reglas están en Equipo; acá se busca, se guarda y se traduce a DTO
 * dentro de la transacción (open-in-view desactivado).
 */
@Service
public class EquipoService {

    static final String EQUIPO_NO_ENCONTRADO = "EQUIPO_NO_ENCONTRADO";

    private final EquipoRepository equipos;

    public EquipoService(EquipoRepository equipos) {
        this.equipos = equipos;
    }

    @Transactional(readOnly = true)
    public List<EquipoDTO> listar() {
        return equipos.findAllByOrderByIdAsc().stream().map(EquipoDTO::desde).toList();
    }

    @Transactional(readOnly = true)
    public EquipoDTO obtener(Long id) {
        return EquipoDTO.desde(buscarEquipo(id));
    }

    @Transactional
    public EquipoDTO crear(EquipoPedido pedido) {
        Equipo equipo = new Equipo(pedido.nombre(), pedido.tipo(), pedido.aptitud(),
                pedido.habilitacionRequerida(), pedido.umbralVientoKmh(), pedido.horasMantenimiento());
        return EquipoDTO.desde(equipos.save(equipo));
    }

    @Transactional
    public EquipoDTO modificar(Long id, EquipoPedido pedido) {
        Equipo equipo = buscarEquipo(id);
        equipo.modificar(pedido.nombre(), pedido.tipo(), pedido.aptitud(), pedido.habilitacionRequerida(),
                pedido.umbralVientoKmh(), pedido.horasMantenimiento());
        return EquipoDTO.desde(equipo);
    }

    @Transactional
    public EquipoDTO iniciarMantenimiento(Long id) {
        Equipo equipo = buscarEquipo(id);
        equipo.iniciarMantenimiento();
        return EquipoDTO.desde(equipo);
    }

    @Transactional
    public EquipoDTO finalizarMantenimiento(Long id) {
        Equipo equipo = buscarEquipo(id);
        equipo.finalizarMantenimiento();
        return EquipoDTO.desde(equipo);
    }

    @Transactional
    public EquipoDTO reparar(Long id) {
        Equipo equipo = buscarEquipo(id);
        equipo.reparar();
        return EquipoDTO.desde(equipo);
    }

    /** 404 EQUIPO_NO_ENCONTRADO (Anexo A.4). Lo usan también los daños, dentro de su transacción. */
    public Equipo buscarEquipo(Long id) {
        return equipos.findById(id).orElseThrow(() ->
                new RecursoNoEncontradoException(EQUIPO_NO_ENCONTRADO, "No existe el equipo " + id));
    }
}
