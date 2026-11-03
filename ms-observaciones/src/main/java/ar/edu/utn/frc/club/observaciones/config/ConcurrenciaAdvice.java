package ar.edu.utn.frc.club.observaciones.config;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import ar.edu.utn.frc.club.commons.error.ConflictoException;
import ar.edu.utn.frc.club.commons.error.Problemas;
import jakarta.servlet.http.HttpServletRequest;

/**
 * Dos pedidos cambiaron el mismo recurso a la vez y @Version rechazó al segundo (decisión 0020, punto 2). Hoy solo
 * Reserva tiene versión, pero el advice vale para cualquier entidad de ms-observaciones que la agregue. Sin él, el
 * manejador de commons respondería 500. Usa el mismo código y las mismas piezas de commons que el ConcurrenciaAdvice
 * de ms-equipamiento (decisión 0003, punto 7), sin cambiar commons: va antes que el de commons, que tiene la menor
 * prioridad. Vale para todo el servicio, también para el cierre de B, que guarda por ReservaComandos.
 */
@RestControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE)
public class ConcurrenciaAdvice {

    static final String CODIGO = "MODIFICACION_CONCURRENTE";

    @ExceptionHandler(OptimisticLockingFailureException.class)
    public ResponseEntity<ProblemDetail> conflictoDeVersion(OptimisticLockingFailureException ex,
                                                            HttpServletRequest pedido) {
        ConflictoException conflicto = new ConflictoException(CODIGO,
                "Otro pedido cambió el mismo recurso mientras se procesaba este; se puede reintentar");
        return ResponseEntity.status(conflicto.getEstado()).body(Problemas.desde(conflicto, pedido.getRequestURI()));
    }
}
