package ar.edu.utn.frc.club.equipamiento.config;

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
 * Dos pedidos cambiaron el mismo equipo a la vez y @Version rechazó al segundo (decisión 0003).
 * Spring lo informa con OptimisticLockingFailureException al confirmar la transacción, ya fuera del
 * service. Sin este advice el manejador de commons lo trataría como error inesperado (500).
 * Va antes que el de commons (que tiene la menor prioridad) y arma la respuesta con sus mismas piezas.
 */
@RestControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE)
public class ConcurrenciaAdvice {

    static final String CODIGO = "MODIFICACION_CONCURRENTE";

    @ExceptionHandler(OptimisticLockingFailureException.class)
    public ResponseEntity<ProblemDetail> conflictoDeVersion(OptimisticLockingFailureException ex,
                                                            HttpServletRequest pedido) {
        ConflictoException conflicto = new ConflictoException(CODIGO,
                "El equipo cambió mientras se procesaba el pedido; se puede reintentar");
        return ResponseEntity.status(conflicto.getEstado())
                .body(Problemas.desde(conflicto, pedido.getRequestURI()));
    }
}
