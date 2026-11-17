package ar.edu.utn.frc.club.observaciones.reserva;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import ar.edu.utn.frc.club.commons.error.ConflictoException;
import ar.edu.utn.frc.club.commons.error.ProhibidoException;
import ar.edu.utn.frc.club.commons.error.RecursoNoEncontradoException;
import ar.edu.utn.frc.club.commons.error.ReglaNegocioException;
import ar.edu.utn.frc.club.commons.tiempo.FranjaHoraria;
import ar.edu.utn.frc.club.observaciones.aviso.AvisoService;
import ar.edu.utn.frc.club.observaciones.catalogo.CatalogoService;
import ar.edu.utn.frc.club.observaciones.catalogo.CategoriaObservacion;
import ar.edu.utn.frc.club.observaciones.cliente.equipamiento.Aptitud;
import ar.edu.utn.frc.club.observaciones.cliente.equipamiento.EquipamientoClient;
import ar.edu.utn.frc.club.observaciones.cliente.equipamiento.EstadoEquipo;
import ar.edu.utn.frc.club.observaciones.cliente.equipamiento.Equipo;
import ar.edu.utn.frc.club.observaciones.cliente.equipamiento.TipoEquipo;
import ar.edu.utn.frc.club.observaciones.cliente.socios.Elegibilidad;
import ar.edu.utn.frc.club.observaciones.cliente.socios.MotivoInasistencia;
import ar.edu.utn.frc.club.observaciones.cliente.socios.SociosClient;
import ar.edu.utn.frc.club.observaciones.factibilidad.Advertencia;
import ar.edu.utn.frc.club.observaciones.factibilidad.ContextoEvaluacion;
import ar.edu.utn.frc.club.observaciones.factibilidad.EvaluadorFactibilidad;
import ar.edu.utn.frc.club.observaciones.factibilidad.ResultadoEvaluacion;
import ar.edu.utn.frc.club.observaciones.noche.NocheConsultas;
import ar.edu.utn.frc.club.observaciones.reserva.dto.ReservaDTO;
import ar.edu.utn.frc.club.observaciones.reserva.dto.ReservaPedido;

/**
 * Proceso A (dominio §6): orquesta los controles y aplica el resultado. Depende solo de las flechas del grafo del
 * plan 1, más la del catálogo (decisión 0013, punto 2), y programa contra las interfaces, nunca contra los fakes.
 * Ninguna llamada a otro servicio ni al evaluador corre con una transacción abierta: la reserva se guarda al final, en
 * una transacción corta, y @Version rechaza el guardado si otro pedido la cambió mientras tanto (decisión 0020).
 */
@Service
public class ReservaService {

    private static final String AVISO_CONFIRMADA = "Tu reserva quedó confirmada";
    private static final String AVISO_CONDICIONAL =
            "Tu reserva quedó condicional hasta que se pueda verificar el cielo y el clima";

    private final ReservaRepository repositorio;
    private final ReservaConsultas consultas;
    private final ValidadorTurno validador;
    private final ReservasProperties parametros;
    private final CatalogoService catalogo;
    private final EquipamientoClient equipamiento;
    private final EvaluadorFactibilidad evaluador;
    private final AvisoService avisos;
    private final Clock reloj;
    private final SociosClient socios;
    private final NocheConsultas noches;
    private final TransactionTemplate transaccion;

    public ReservaService(ReservaRepository repositorio, ReservaConsultas consultas, ValidadorTurno validador,
                          ReservasProperties parametros, CatalogoService catalogo,
                          EquipamientoClient equipamiento, EvaluadorFactibilidad evaluador,
                          AvisoService avisos, Clock reloj,
                          SociosClient socios, NocheConsultas noches, TransactionTemplate transaccion) {
        this.repositorio = repositorio;
        this.consultas = consultas;
        this.validador = validador;
        this.parametros = parametros;
        this.catalogo = catalogo;
        this.equipamiento = equipamiento;
        this.evaluador = evaluador;
        this.avisos = avisos;
        this.reloj = reloj;
        this.socios = socios;
        this.noches = noches;
        this.transaccion = transaccion;
    }

    /**
     * socioId es el sub del JWT. Los controles y las llamadas remotas van sin transacción, y al final se guarda y se
     * avisa en una transacción corta (decisión 0020, punto 4). Primero se guarda, así el log del aviso lleva el id
     * (decisión 0013, punto 9); si el aviso falla, el rollback borra la fila.
     */
    public ReservaDTO crear(String socioId, ReservaPedido pedido) {
        FranjaHoraria franja = new FranjaHoraria(pedido.inicio(), pedido.fin());
        Long sitioId = sitioDe(pedido);
        Verificacion verificacion = verificar(socioId, pedido.equipoId(), pedido.objetoId(), sitioId, franja, null);

        Reserva reserva = new Reserva(socioId, verificacion.elegibilidad().categoria(), pedido.equipoId(),
                pedido.objetoId(), sitioId, franja, reloj.instant());
        aplicar(verificacion, reserva);
        return ReservaDTO.desde(guardarYAvisar(reserva, mensajeDe(verificacion)));
    }

    /**
     * Anexo C.1, en el orden de la decisión 0013, punto 3: 404, 403, 409, R15 y después los controles de crear, sin
     * contar a la reserva misma. Sin transacción mientras se consulta a ms-equipamiento, a ms-socios y al evaluador
     * (decisión 0020, punto 3): la reserva leída es una copia que JPA no sigue, y la base no cambia hasta el save, así
     * que cualquier falla la deja exactamente como estaba. Si otro pedido la cambió mientras tanto, @Version hace fallar
     * el save antes de avisar, y ConcurrenciaAdvice responde 409 MODIFICACION_CONCURRENTE.
     */
    public ReservaDTO modificar(Long reservaId, String socioId, ReservaPedido pedido) {
        Reserva reserva = buscar(reservaId);
        if (!reserva.getSocioId().equals(socioId)) {
            throw new ProhibidoException("Solo podés modificar tus propias reservas");
        }
        reserva.verificarModificable();
        validador.validarPlazoParaModificar(reserva.getFranja().inicio());

        FranjaHoraria franja = new FranjaHoraria(pedido.inicio(), pedido.fin());
        Long sitioId = sitioDe(pedido);
        Verificacion verificacion = verificar(socioId, pedido.equipoId(), pedido.objetoId(), sitioId, franja, reservaId);

        reserva.modificar(pedido.equipoId(), pedido.objetoId(), sitioId, franja);
        aplicar(verificacion, reserva);
        return ReservaDTO.desde(guardarYAvisar(reserva, mensajeDe(verificacion)));
    }

    /** R15: veTodas lo calcula el controller con los roles del token (decisión 0014, puntos 4 y 10). */
    @Transactional(readOnly = true)
    public List<ReservaDTO> listar(String socioId, boolean veTodas) {
        List<Reserva> reservas = veTodas ? repositorio.findAllByOrderByIdAsc()
                : repositorio.findBySocioIdOrderByIdAsc(socioId);
        return reservas.stream().map(ReservaDTO::desde).toList();
    }

    /** 404 y después 403, como al modificar: para saber de quién es la reserva hay que leerla (decisión 0014, punto 9). */
    @Transactional(readOnly = true)
    public ReservaDTO consultar(Long reservaId, String socioId, boolean veTodas) {
        Reserva reserva = buscar(reservaId);
        if (!veTodas && !reserva.getSocioId().equals(socioId)) {
            throw new ProhibidoException("Solo podés consultar tus propias reservas");
        }
        return ReservaDTO.desde(reserva);
    }

    /**
     * R15 y Anexo C.3, en el orden de la decisión 0014, punto 1: 404, 403, 409, plazo, inasistencia y cambio local.
     * La llamada a ms-socios va antes de cancelar y sin transacción (decisión 0020, punto 3): si falla, la reserva queda
     * como estaba. Si responde y después el save choca con otro cambio, 409 MODIFICACION_CONCURRENTE; reintentar es
     * seguro, porque la inasistencia es idempotente por reservaId. Sin aviso (decisión 0014, punto 6).
     */
    public ReservaDTO cancelar(Long reservaId, String socioId) {
        Reserva reserva = buscar(reservaId);
        if (!reserva.getSocioId().equals(socioId)) {
            throw new ProhibidoException("Solo podés cancelar tus propias reservas");
        }
        reserva.verificarCancelable(MotivoCancelacion.SOCIO);
        Instant inicio = reserva.getFranja().inicio();
        validador.validarPlazoParaCancelar(inicio);

        if (cuentaComoInasistencia(reserva)) {
            socios.registrarInasistencia(socioId, reservaId, inicio, MotivoInasistencia.CANCELACION_TARDIA);
        }
        reserva.cancelar(MotivoCancelacion.SOCIO);
        return ReservaDTO.desde(repositorio.save(reserva));
    }

    /**
     * La única escritura de crear y modificar, en una transacción corta (decisión 0020, punto 4). El aviso va después
     * del save y sobre la entidad que devuelve: si @Version rechaza el save, no se avisa de algo que no se guardó, y si
     * el aviso falla, el rollback deshace el save. Con TransactionTemplate porque un método @Transactional de esta misma
     * clase no pasaría por el proxy.
     */
    private Reserva guardarYAvisar(Reserva reserva, String mensaje) {
        return transaccion.execute(estado -> {
            Reserva guardada = repositorio.save(reserva);
            avisos.avisarSocio(guardada, mensaje);
            return guardada;
        });
    }

    /** R15: tardía, salvo sus dos excepciones. Se lee antes de cancelar: después el estado cambió (decisión 0014, punto 11). */
    private boolean cuentaComoInasistencia(Reserva reserva) {
        return validador.esCancelacionTardia(reserva.getFranja().inicio())
                && reserva.getEstado() != EstadoReserva.REACOMODO_PENDIENTE
                && !reserva.getAdvertencias().contains(Advertencia.CLIMA_DESFAVORABLE);
    }

    private Reserva buscar(Long reservaId) {
        return repositorio.findById(reservaId).orElseThrow(() -> new RecursoNoEncontradoException(
                "RESERVA_NO_ENCONTRADA", "No existe la reserva " + reservaId));
    }

    /** Lo que los controles averiguaron. confirmar es false si la reserva queda CONDICIONAL. */
    private record Verificacion(Elegibilidad elegibilidad, ResultadoEvaluacion evaluacion, boolean confirmar) {
    }

    /** Anexo A.5: sin sitioId, el sitio por defecto, también en un PUT (decisión 0013, punto 8). */
    private Long sitioDe(ReservaPedido pedido) {
        return pedido.sitioId() != null ? pedido.sitioId() : parametros.sitioPorDefecto();
    }

    private static void aplicar(Verificacion verificacion, Reserva reserva) {
        if (verificacion.confirmar()) {
            reserva.confirmar(verificacion.evaluacion());
        } else {
            reserva.dejarCondicional(verificacion.evaluacion());
        }
    }

    private static String mensajeDe(Verificacion verificacion) {
        return verificacion.confirmar() ? AVISO_CONFIRMADA : AVISO_CONDICIONAL;
    }

    /**
     * Los controles del proceso A, en el orden del Anexo C.2 con los 404 de la decisión 0013, punto 2: el primero
     * que falla define el error. No toca ninguna reserva, así que un error deja todo como estaba.
     */
    private Verificacion verificar(String socioId, Long equipoId, Long objetoId, Long sitioId, FranjaHoraria franja,
                                   Long excluirReservaId) {
        validador.validar(franja);
        controlarSolapamiento(equipoId, franja, excluirReservaId);

        // Antes de la primera llamada remota, para no hacerla en vano
        CategoriaObservacion categoria = catalogo.buscarObjeto(objetoId).getCategoria();
        catalogo.buscarSitio(sitioId);

        Equipo equipo = equipamiento.obtenerEquipo(equipoId);
        controlarEquipo(equipo, categoria);

        Elegibilidad elegibilidad = consultarElegibilidad(socioId, equipo);
        controlarSocio(elegibilidad, socioId, franja, excluirReservaId);

        ResultadoEvaluacion evaluacion = evaluador.evaluar(
                new ContextoEvaluacion(objetoId, sitioId, franja, equipo.umbralVientoKmh()));
        // Un switch como expresión: si alguien agrega un valor a Veredicto, no compila hasta decidir qué hace
        boolean confirmar = switch (evaluacion.veredicto()) {
            case FACTIBLE -> true;
            case CLIMA_FUERA_DE_ALCANCE, CLIMA_SIN_VERIFICAR, CIELO_SIN_VERIFICAR -> false;
            case NO_FACTIBLE -> throw new ReglaNegocioException(evaluacion.regla(), evaluacion.codigo(), evaluacion.motivo());
        };
        return new Verificacion(elegibilidad, evaluacion, confirmar);
    }

    /** R17: ni otra reserva activa del equipo ni una noche pública programada que lo use. */
    private void controlarSolapamiento(Long equipoId, FranjaHoraria franja, Long excluirReservaId) {
        if (consultas.equipoTieneReservaActiva(equipoId, franja, excluirReservaId)) {
            throw new ConflictoException("SOLAPAMIENTO", "El equipo ya tiene otra reserva activa en esa franja");
        }
        if (noches.equipoComprometido(equipoId, franja)) {
            throw new ConflictoException("SOLAPAMIENTO", "El equipo está asignado a una noche pública en esa franja");
        }
    }

    /** R5. Un ACCESORIO no se reserva solo (dominio §4). */
    private static void controlarEquipo(Equipo equipo, CategoriaObservacion categoria) {
        if (equipo.estado() != EstadoEquipo.OPERATIVO) {
            throw new ReglaNegocioException("R5", "R5_EQUIPO_NO_OPERATIVO", "El equipo no está operativo");
        }
        if (equipo.tipo() == TipoEquipo.ACCESORIO || !esApto(equipo.aptitud(), categoria)) {
            throw new ReglaNegocioException("R5", "R5_EQUIPO_NO_APTO", "El equipo no es apto para ese objeto");
        }
    }

    /** Anexo A.2: la aptitud coincide con la categoría del objeto (BRILLANTE con PLANETARIA) o es AMBAS. */
    private static boolean esApto(Aptitud aptitud, CategoriaObservacion categoria) {
        return switch (aptitud) {
            case AMBAS -> true;
            case PLANETARIA -> categoria == CategoriaObservacion.BRILLANTE;
            case CIELO_PROFUNDO -> categoria == CategoriaObservacion.CIELO_PROFUNDO;
        };
    }

    /** Anexo A.4: un 404 para el sub de un token con rol SOCIO es que no es socio activo (decisión 0013, punto 5). */
    private Elegibilidad consultarElegibilidad(String socioId, Equipo equipo) {
        try {
            return socios.consultarElegibilidad(socioId, equipo.habilitacionRequerida());
        } catch (RecursoNoEncontradoException e) {
            throw new ReglaNegocioException("R1", "R1_SOCIO_NO_HABILITADO", "No sos socio activo del club");
        }
    }

    /** En el orden del proceso A: R1, R3 y R2, así cada error indica la primera regla que falla. */
    private void controlarSocio(Elegibilidad elegibilidad, String socioId, FranjaHoraria franja, Long excluirReservaId) {
        if (!elegibilidad.activo() || !elegibilidad.cuotaAlDia() || elegibilidad.suspendidoHasta() != null) {
            throw new ReglaNegocioException("R1", "R1_SOCIO_NO_HABILITADO",
                    "Para reservar hay que ser socio activo, con la cuota al día y sin suspensión");
        }
        if (!elegibilidad.habilitado()) {
            throw new ReglaNegocioException("R3", "R3_SIN_HABILITACION", "No tenés la habilitación que pide el equipo");
        }
        FranjaHoraria semana = SemanaCupo.semanaQueContiene(franja.inicio());
        long activas = repositorio.contarDeSocioEnSemana(socioId, ReservaConsultasImpl.ACTIVAS, semana.inicio(),
                semana.fin(), excluirReservaId);
        if (activas >= elegibilidad.cupoSemanal()) {
            throw new ReglaNegocioException("R2", "R2_CUPO_AGOTADO", detalleCupoCompleto(elegibilidad.cupoSemanal()));
        }
    }

    /**
     * Dice el cupo y no cuántas activas tiene: pueden ser más si el cupo bajó. "La semana de ese turno" porque R2 toma
     * la semana que contiene el inicio del turno, que puede no ser la actual (dominio, R2; SemanaCupo).
     */
    private static String detalleCupoCompleto(int cupo) {
        String reservas = cupo == 1 ? "1 reserva activa" : cupo + " reservas activas";
        return "Tu cupo es de " + reservas + " por semana y ya está completo en la semana de ese turno";
    }
}
