package ar.edu.utn.frc.club.observaciones.noche;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import ar.edu.utn.frc.club.commons.error.ConflictoException;
import ar.edu.utn.frc.club.commons.error.RecursoNoEncontradoException;
import ar.edu.utn.frc.club.commons.error.ReglaNegocioException;
import ar.edu.utn.frc.club.commons.tiempo.FranjaHoraria;
import ar.edu.utn.frc.club.observaciones.cliente.equipamiento.EquipamientoClient;
import ar.edu.utn.frc.club.observaciones.cliente.equipamiento.EstadoEquipo;
import ar.edu.utn.frc.club.observaciones.noche.dto.NocheDTO;
import ar.edu.utn.frc.club.observaciones.noche.dto.NochePedido;
import ar.edu.utn.frc.club.observaciones.reserva.ReservaConsultas;

/**
 * Lógica de los endpoints de noches (Anexo A.5). Va aparte de NochePublicaService, que es el contrato del Anexo A.6
 * que usan D y B (decisión 0024, punto 1). Inyecta solo las flechas del grafo del plan 1, y nunca ReservaService.
 */
@Service
public class NocheService {

    private static final String REGLA = "R18";
    private static final String NOCHE_INVALIDA = "R18_NOCHE_INVALIDA";
    private static final String SOLAPAMIENTO = "SOLAPAMIENTO";
    private static final String NOCHE_NO_ENCONTRADA = "NOCHE_NO_ENCONTRADA";
    private static final String NOCHE_INICIADA = "R18_NOCHE_INICIADA";

    private final NochePublicaRepository repositorio;
    private final EquipamientoClient equipamiento;
    private final ReservaConsultas reservas;
    private final NocheConsultas noches;
    private final NochesProperties parametros;
    private final Clock reloj;

    public NocheService(NochePublicaRepository repositorio, EquipamientoClient equipamiento, ReservaConsultas reservas,
                        NocheConsultas noches, NochesProperties parametros, Clock reloj) {
        this.repositorio = repositorio;
        this.equipamiento = equipamiento;
        this.reservas = reservas;
        this.noches = noches;
        this.parametros = parametros;
        this.reloj = reloj;
    }

    /**
     * Proceso D, paso 1, en el orden de la decisión 0024, punto 2: el primer control que falla define el error. Sin
     * transacción mientras se consulta a ms-equipamiento (0020, punto 3): la base no cambia hasta el único save.
     * Todo va antes de guardar porque NocheConsultas no puede excluir una noche y se encontraría a sí misma.
     */
    public NocheDTO crear(NochePedido pedido) {
        FranjaHoraria franja = new FranjaHoraria(pedido.inicio(), pedido.fin());
        controlarAnticipacion(franja);
        List<EquipoAsignado> equipos = pedido.equipos().stream()
                .map(e -> new EquipoAsignado(e.equipoId(), e.instructorSub(), e.instructorNombre()))
                .toList();
        controlarLista(equipos);
        equipos.forEach(equipo -> controlarOperativo(equipo.equipoId()));
        equipos.forEach(equipo -> controlarEquipoLibre(equipo.equipoId(), franja));
        equipos.forEach(equipo -> controlarInstructorLibre(equipo.instructorSub(), franja));

        return aDTO(repositorio.save(new NochePublica(franja, equipos, parametros.visitantesPorEquipo())));
    }

    /**
     * readOnly: Hibernate no hace dirty checking ni flush en una consulta que solo lee, igual que en consultar.
     * Acá los equipos los trae el @EntityGraph; en consultar son LAZY y, con open-in-view apagado, necesitan la
     * transacción.
     */
    @Transactional(readOnly = true)
    public List<NocheDTO> listar() {
        return repositorio.findAllByOrderByIdAsc().stream().map(NocheService::aDTO).toList();
    }

    @Transactional(readOnly = true)
    public NocheDTO consultar(Long id) {
        return aDTO(buscar(id));
    }

    /**
     * Proceso D, paso 4, en el orden de la decisión 0024, punto 7: primero el estado y después la hora. La hora se mira
     * solo si está PROGRAMADA; si no, pasarACharla responde el 409, también en una noche que ya empezó. Sin llamadas
     * remotas, así que la transacción es corta y no hace falta save: la entidad está administrada.
     */
    @Transactional
    public NocheDTO pasarACharla(Long id) {
        NochePublica noche = buscar(id);
        if (noche.getEstado() == EstadoNoche.PROGRAMADA && !reloj.instant().isBefore(noche.getFranja().inicio())) {
            throw new ReglaNegocioException(REGLA, NOCHE_INICIADA, "La noche ya empezó: no se puede pasar a charla");
        }
        noche.pasarACharla();
        return aDTO(noche);
    }

    private NochePublica buscar(Long id) {
        return repositorio.findById(id).orElseThrow(
                () -> new RecursoNoEncontradoException(NOCHE_NO_ENCONTRADA, "No existe la noche " + id));
    }

    /** R18: 48 h exactas pasan; un instante menos, no. */
    private void controlarAnticipacion(FranjaHoraria franja) {
        Instant limite = reloj.instant().plus(Duration.ofHours(parametros.anticipacionMinHoras()));
        if (franja.inicio().isBefore(limite)) {
            throw noValida("La noche se crea con al menos " + parametros.anticipacionMinHoras() + " h de anticipación");
        }
    }

    /** Decisión 0024, puntos 3 y 4, y Anexo C.7. */
    private static void controlarLista(List<EquipoAsignado> equipos) {
        if (equipos.isEmpty()) {
            throw noValida("La noche necesita al menos un equipo");
        }
        if (equipos.stream().map(EquipoAsignado::equipoId).distinct().count() != equipos.size()) {
            throw noValida("Un equipo no puede estar dos veces en la misma noche");
        }
        if (equipos.stream().map(EquipoAsignado::instructorSub).distinct().count() != equipos.size()) {
            throw noValida("Un instructor tiene a cargo un solo equipo por noche");
        }
    }

    /** obtenerEquipo lanza el 404 EQUIPO_NO_ENCONTRADO y el 503, que no se traducen: no se crea la noche (dominio §8). */
    private void controlarOperativo(Long equipoId) {
        if (equipamiento.obtenerEquipo(equipoId).estado() != EstadoEquipo.OPERATIVO) {
            throw noValida("El equipo " + equipoId + " no está operativo");
        }
    }

    /** R17: ni reservas activas ni otra noche PROGRAMADA en esa franja. */
    private void controlarEquipoLibre(Long equipoId, FranjaHoraria franja) {
        if (reservas.equipoTieneReservaActiva(equipoId, franja, null)) {
            throw new ConflictoException(SOLAPAMIENTO, "El equipo " + equipoId + " tiene una reserva activa en esa franja");
        }
        if (noches.equipoComprometido(equipoId, franja)) {
            throw new ConflictoException(SOLAPAMIENTO, "El equipo " + equipoId + " está en otra noche pública en esa franja");
        }
    }

    /** R18: instructorComprometido cuenta también las noches en CHARLA. */
    private void controlarInstructorLibre(String instructorSub, FranjaHoraria franja) {
        if (noches.instructorComprometido(instructorSub, franja)) {
            throw new ConflictoException(SOLAPAMIENTO, "El instructor ya está en otra noche que se superpone con esa franja");
        }
    }

    private static ReglaNegocioException noValida(String mensaje) {
        return new ReglaNegocioException(REGLA, NOCHE_INVALIDA, mensaje);
    }

    /** Todavía no hay inscripciones (tarea A.2): 0 es el valor real. */
    private static NocheDTO aDTO(NochePublica noche) {
        return NocheDTO.desde(noche, 0, 0);
    }
}
