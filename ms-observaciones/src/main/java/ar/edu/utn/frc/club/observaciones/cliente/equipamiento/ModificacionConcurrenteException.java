package ar.edu.utn.frc.club.observaciones.cliente.equipamiento;

import org.springframework.web.client.HttpClientErrorException;

/**
 * 409 MODIFICACION_CONCURRENTE de ms-equipamiento (decisión 0003, punto 7): otro pedido cambió el mismo equipo
 * a la vez. No hereda de HttpClientErrorException, así no entra en el ignore-exceptions del retry y Resilience4j
 * la reintenta con los valores de A.7. Es segura de reintentar: horas y daño son idempotentes por reservaId.
 * No sale del paquete: EquipamientoClientImpl la traduce a 503 si se agotan los intentos.
 */
class ModificacionConcurrenteException extends RuntimeException {

    ModificacionConcurrenteException(HttpClientErrorException causa) {
        super("ms-equipamiento respondió 409 MODIFICACION_CONCURRENTE", causa);
    }
}
