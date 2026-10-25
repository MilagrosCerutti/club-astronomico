package ar.edu.utn.frc.club.equipamiento.config;

import org.hibernate.exception.ConstraintViolationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import ar.edu.utn.frc.club.commons.error.CodigosError;
import ar.edu.utn.frc.club.commons.error.ConflictoException;
import ar.edu.utn.frc.club.commons.error.Problemas;
import jakarta.servlet.http.HttpServletRequest;

/**
 * Dos pedidos cambiaron lo mismo a la vez (decisión 0003, punto 7). Spring lo informa al confirmar la
 * transacción, ya fuera del service; sin este advice el manejador de commons daría 500.
 * Va antes que el de commons (que tiene la menor prioridad) y arma la respuesta con sus mismas piezas.
 */
@RestControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE)
public class ConcurrenciaAdvice {

    private static final Logger log = LoggerFactory.getLogger(ConcurrenciaAdvice.class);

    static final String CODIGO = "MODIFICACION_CONCURRENTE";

    /**
     * SQLState estándar de una violación de unicidad. Se usa este y no ConstraintKind de Hibernate,
     * porque en Hibernate 6.6 el dialecto de PostgreSQL lo deja siempre en OTHER (ReservaRepetidaTest).
     */
    static final String VIOLACION_DE_UNICIDAD = "23505";

    /** @Version rechazó al segundo pedido que modificaba el mismo equipo. */
    @ExceptionHandler(OptimisticLockingFailureException.class)
    public ResponseEntity<ProblemDetail> conflictoDeVersion(OptimisticLockingFailureException ex,
                                                            HttpServletRequest pedido) {
        return conflicto(pedido);
    }

    /**
     * Dos pedidos con la misma reservaId llegaron juntos: los dos vieron que no estaba registrada y el
     * segundo choca con la restricción única. Es el mismo caso que el de arriba, así que el mismo 409:
     * el reintento encuentra el registro y responde como idempotente. Cualquier otra violación de
     * integridad no es concurrencia: 500 como el de commons. No se puede volver a lanzar la excepción,
     * porque Spring no le da otra oportunidad al manejador de commons.
     */
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ProblemDetail> conflictoDeUnicidad(DataIntegrityViolationException ex,
                                                             HttpServletRequest pedido) {
        if (ex.getCause() instanceof ConstraintViolationException violacion
                && VIOLACION_DE_UNICIDAD.equals(violacion.getSQLState())) {
            return conflicto(pedido);
        }
        log.error("500 en {} {}", pedido.getMethod(), pedido.getRequestURI(), ex);
        return ResponseEntity.internalServerError().body(Problemas.crear(HttpStatus.INTERNAL_SERVER_ERROR,
                CodigosError.ERROR_INTERNO, "Ocurrió un error inesperado", pedido.getRequestURI()));
    }

    private static ResponseEntity<ProblemDetail> conflicto(HttpServletRequest pedido) {
        ConflictoException conflicto = new ConflictoException(CODIGO,
                "Otro pedido cambió el mismo dato mientras se procesaba este; se puede reintentar");
        return ResponseEntity.status(conflicto.getEstado())
                .body(Problemas.desde(conflicto, pedido.getRequestURI()));
    }
}
