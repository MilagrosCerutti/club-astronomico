package ar.edu.utn.frc.club.observaciones.cierre;

import java.time.Duration;
import java.time.Instant;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import ar.edu.utn.frc.club.commons.error.ConflictoException;
import ar.edu.utn.frc.club.observaciones.reserva.Reserva;
import ar.edu.utn.frc.club.observaciones.reserva.ReservaComandos;
import ar.edu.utn.frc.club.observaciones.reserva.ReservaConsultas;

/**
 * Proceso B, paso 6: las reservas que nadie cerró pasan a FINALIZADA con el indicador, sin horas ni inasistencia,
 * porque la omisión fue del cierre y no del socio. Sin @Profile y sin fake: depende solo de beans que existen con y
 * sin el perfil fake (decisión 0015, punto 3). Lo llama la reevaluación de D.
 */
@Service
public class CierreServiceImpl implements CierreService {

    private static final Logger log = LoggerFactory.getLogger(CierreServiceImpl.class);

    private final ReservaConsultas consultas;
    private final ReservaComandos comandos;
    private final CierreProperties parametros;
    private final TransactionTemplate transaccion;

    public CierreServiceImpl(ReservaConsultas consultas, ReservaComandos comandos, CierreProperties parametros,
                             TransactionTemplate transaccion) {
        this.consultas = consultas;
        this.comandos = comandos;
        this.parametros = parametros;
        this.transaccion = transaccion;
    }

    /**
     * Una transacción por reserva: si una falla, las demás se cierran igual. Con TransactionTemplate y no con
     * @Transactional, porque un método de esta misma clase no pasaría por el proxy (decisión 0015, punto 11).
     */
    @Override
    public void cerrarAutomaticamente(Instant ahora) {
        Instant finAnteriorA = ahora.minus(Duration.ofHours(parametros.cierreAutomaticoHoras()));
        for (Reserva pendiente : consultas.pendientesDeCierre(finAnteriorA)) {
            Long id = pendiente.getId();
            try {
                transaccion.executeWithoutResult(estado -> cerrar(id));
            } catch (ConflictoException e) {
                // No es un error: la cerraron a mano o cambió de estado después de la consulta, y queda como está
                log.info("La reserva {} ya no está pendiente de cierre", id);
            } catch (OptimisticLockingFailureException e) {
                // Tampoco es un error: otro cambio (por ejemplo, un cierre manual) llegó primero (decisión 0020, punto 6)
                log.info("La reserva {} cambió mientras se cerraba automáticamente: si sigue pendiente, se cierra en la "
                        + "vuelta siguiente", id);
            } catch (RuntimeException e) {
                // Sigue pendiente, así que vuelve a aparecer en la vuelta siguiente
                log.warn("No se pudo cerrar automáticamente la reserva {}", id, e);
            }
        }
    }

    /**
     * Relee la reserva: la de la consulta pudo cambiar mientras se cerraban las anteriores. El State verifica que siga
     * CONFIRMADA o CONDICIONAL: en cualquier otro estado, finalizarAutomaticamente lanza el 409 sin cambiar nada.
     */
    private void cerrar(Long id) {
        consultas.buscarPorId(id).ifPresent(reserva -> {
            reserva.finalizarAutomaticamente();
            comandos.guardar(reserva);
        });
    }
}
