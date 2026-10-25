package ar.edu.utn.frc.club.equipamiento.equipo;

import java.time.Clock;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import ar.edu.utn.frc.club.commons.error.RecursoNoEncontradoException;
import ar.edu.utn.frc.club.equipamiento.equipo.dto.EquipoDTO;
import ar.edu.utn.frc.club.equipamiento.equipo.dto.EquipoPedido;
import ar.edu.utn.frc.club.equipamiento.equipo.dto.HorasRegistradasDTO;
import ar.edu.utn.frc.club.equipamiento.evento.EventoService;
import ar.edu.utn.frc.club.equipamiento.evento.MotivoEventoEquipo;

/**
 * Casos de uso de los equipos. Las reglas están en Equipo; acá se busca, se guarda y se traduce a DTO
 * dentro de la transacción (open-in-view desactivado). Si el equipo deja de estar operativo, el evento
 * pendiente se crea en la misma transacción (C.8).
 */
@Service
public class EquipoService {

    static final String EQUIPO_NO_ENCONTRADO = "EQUIPO_NO_ENCONTRADO";

    private final EquipoRepository equipos;
    private final RegistroHorasRepository registrosHoras;
    private final EventoService eventos;
    private final Clock clock;

    public EquipoService(EquipoRepository equipos, RegistroHorasRepository registrosHoras, EventoService eventos,
                         Clock clock) {
        this.equipos = equipos;
        this.registrosHoras = registrosHoras;
        this.eventos = eventos;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<EquipoDTO> listar() {
        return equipos.findAllByOrderByIdAsc().stream().map(EquipoDTO::desde).toList();
    }

    /**
     * GET /internal/equipos (Anexo A.3). Todos los filtros son opcionales; con aptitud PLANETARIA o
     * CIELO_PROFUNDO vienen también los AMBAS (R5). Ordenados por id (C.4).
     */
    @Transactional(readOnly = true)
    public List<EquipoDTO> buscar(TipoEquipo tipo, Aptitud aptitud, EstadoEquipo estado) {
        Set<Aptitud> aptitudes = aptitud == null ? EnumSet.allOf(Aptitud.class) : aptitud.compatibles();
        return equipos.buscar(tipo, aptitudes, estado).stream().map(EquipoDTO::desde).toList();
    }

    /**
     * R6 desde un cierre (proceso C, paso 2). Idempotente por reservaId (Anexo A.3): si esa reserva ya
     * sumó horas, devuelve el estado actual sin volver a sumar. El registro y la suma se confirman juntos.
     */
    @Transactional
    public HorasRegistradasDTO registrarHoras(Long equipoId, Long reservaId, double horas) {
        Optional<RegistroHoras> yaRegistrado = registrosHoras.findByReservaId(reservaId);
        if (yaRegistrado.isPresent()) {
            return HorasRegistradasDTO.desde(yaRegistrado.get().getEquipo());
        }
        Equipo equipo = buscarEquipo(equipoId);
        if (equipo.registrarHoras(horas)) {
            eventos.registrar(equipo, MotivoEventoEquipo.MANTENIMIENTO);
        }
        registrosHoras.save(new RegistroHoras(equipo, reservaId, horas, clock.instant()));
        return HorasRegistradasDTO.desde(equipo);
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
        boolean dejoDeEstarOperativo = equipo.modificar(pedido.nombre(), pedido.tipo(), pedido.aptitud(),
                pedido.habilitacionRequerida(), pedido.umbralVientoKmh(), pedido.horasMantenimiento());
        // Decisión 0003: bajar el límite hasta las horas usadas lo pasa a mantenimiento y avisa
        if (dejoDeEstarOperativo) {
            eventos.registrar(equipo, MotivoEventoEquipo.MANTENIMIENTO);
        }
        return EquipoDTO.desde(equipo);
    }

    @Transactional
    public EquipoDTO iniciarMantenimiento(Long id) {
        Equipo equipo = buscarEquipo(id);
        equipo.iniciarMantenimiento();
        eventos.registrar(equipo, MotivoEventoEquipo.MANTENIMIENTO);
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
        // Nunca avisa, aunque quede EN_MANTENIMIENTO: ya no estaba operativo (decisión 0003)
        equipo.reparar();
        return EquipoDTO.desde(equipo);
    }

    /** 404 EQUIPO_NO_ENCONTRADO (Anexo A.4). Lo usan también los daños, dentro de su transacción. */
    public Equipo buscarEquipo(Long id) {
        return equipos.findById(id).orElseThrow(() ->
                new RecursoNoEncontradoException(EQUIPO_NO_ENCONTRADO, "No existe el equipo " + id));
    }
}
