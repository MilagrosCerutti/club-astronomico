package ar.edu.utn.frc.club.observaciones.cierre;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;

import ar.edu.utn.frc.club.commons.error.ProhibidoException;
import ar.edu.utn.frc.club.commons.error.RecursoNoEncontradoException;
import ar.edu.utn.frc.club.commons.error.ReglaNegocioException;
import ar.edu.utn.frc.club.commons.tiempo.FranjaHoraria;
import ar.edu.utn.frc.club.observaciones.cierre.dto.CierrePedido;
import ar.edu.utn.frc.club.observaciones.cliente.equipamiento.EquipamientoClient;
import ar.edu.utn.frc.club.observaciones.cliente.socios.MotivoInasistencia;
import ar.edu.utn.frc.club.observaciones.cliente.socios.SociosClient;
import ar.edu.utn.frc.club.observaciones.reserva.Reserva;
import ar.edu.utn.frc.club.observaciones.reserva.ReservaComandos;
import ar.edu.utn.frc.club.observaciones.reserva.ReservaConsultas;
import ar.edu.utn.frc.club.observaciones.reserva.dto.ReservaDTO;

/**
 * Proceso C, pasos 1 a 4, y R15. Sin @Transactional: la reserva queda FINALIZADA solo en memoria hasta el guardado
 * final, así que si algo falla antes, en la base no cambió nada, y no se retiene una conexión durante las llamadas
 * remotas (decisión 0015, punto 6). No llama a la reasignación: llega por el evento de ms-equipamiento (punto 13).
 */
@Service
public class CierreSesionService {

    private final ReservaConsultas consultas;
    private final ReservaComandos comandos;
    private final EquipamientoClient equipamiento;
    private final SociosClient socios;
    private final CierreProperties parametros;
    private final Clock reloj;

    public CierreSesionService(ReservaConsultas consultas, ReservaComandos comandos, EquipamientoClient equipamiento,
                               // TODO A: quitar @Lazy al integrar SociosClient real (decisión 0015, punto 4). Hoy solo
                               // tiene fake, y sin ese perfil una dependencia normal no dejaría arrancar el servicio.
                               @Lazy SociosClient socios, CierreProperties parametros, Clock reloj) {
        this.consultas = consultas;
        this.comandos = comandos;
        this.equipamiento = equipamiento;
        this.socios = socios;
        this.parametros = parametros;
        this.reloj = reloj;
    }

    /**
     * Los controles van en el orden de la decisión 0015, punto 5: el primero que falla define el error. El rol y el
     * cuerpo ya los controló el controller. sub es el del JWT, y esInstructor lo calcula el controller con sus roles.
     */
    public ReservaDTO cerrar(Long reservaId, String sub, boolean esInstructor, CierrePedido pedido) {
        Reserva reserva = consultas.buscarPorId(reservaId).orElseThrow(() -> new RecursoNoEncontradoException(
                "RESERVA_NO_ENCONTRADA", "No existe la reserva " + reservaId));
        if (!esInstructor && !reserva.getSocioId().equals(sub)) {
            throw new ProhibidoException("Solo podés cerrar tus propias reservas");
        }
        boolean asistio = pedido.asistio();
        if (!asistio && !esInstructor) {
            throw new ProhibidoException("Solo un instructor puede indicar que el socio no asistió");
        }
        FranjaHoraria turno = reserva.getFranja();
        if (asistio) {
            controlarTopeDeHoras(pedido.horasUso(), turno);
        }
        // Primero el estado: pide la transición antes de cambiar datos, y lanza el 409 sin tocar nada (decisión 0008)
        reserva.finalizar(asistio, asistio ? pedido.horasUso() : 0);
        controlarVentana(turno);

        if (asistio) {
            equipamiento.registrarHoras(reserva.getEquipoId(), reservaId, pedido.horasUso());
        } else {
            socios.registrarInasistencia(reserva.getSocioId(), reservaId, turno.inicio(), MotivoInasistencia.NO_ASISTIO);
        }
        if (pedido.danio() != null) {
            equipamiento.reportarDanio(reserva.getEquipoId(), reservaId, sub, pedido.danio().descripcion());
        }
        return ReservaDTO.desde(comandos.guardar(reserva));
    }

    /** toSeconds y no toHours: un turno de 1 h 30 min dura 1,5 h, no 1 h. */
    private static void controlarTopeDeHoras(double horasUso, FranjaHoraria turno) {
        double duracion = turno.duracion().toSeconds() / 3600.0;
        if (horasUso > duracion) {
            throw new HorasUsoInvalidasException("Las horas de uso no pueden superar la duración del turno (" + duracion + " h)");
        }
    }

    /** C.3 y C.9: inclusiva en los dos extremos. El cierre automático empieza justo después del último instante. */
    private void controlarVentana(FranjaHoraria turno) {
        Instant ahora = reloj.instant();
        Instant limite = turno.fin().plus(Duration.ofHours(parametros.cierreAutomaticoHoras()));
        if (ahora.isBefore(turno.inicio()) || ahora.isAfter(limite)) {
            throw new ReglaNegocioException("R15", "R15_FUERA_DE_PLAZO",
                    "La sesión se cierra desde el inicio del turno hasta " + parametros.cierreAutomaticoHoras()
                            + " h después del fin");
        }
    }
}
