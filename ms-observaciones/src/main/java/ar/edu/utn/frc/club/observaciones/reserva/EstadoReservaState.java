package ar.edu.utn.frc.club.observaciones.reserva;

import ar.edu.utn.frc.club.commons.error.ConflictoException;

/**
 * Patrón State de la reserva (dominio §11; Anexo A.6). Cada estado decide qué operaciones acepta y
 * devuelve el estado siguiente; Reserva lo guarda. No cambia datos ni tiene campos: solo decide.
 * Por defecto todas las operaciones lanzan el 409 TRANSICION_INVALIDA; cada clase sobrescribe solo
 * las filas de la tabla de §11 que le corresponden. Lo que no está en la tabla queda en el default.
 */
public interface EstadoReservaState {

    /** Código del 409 (Anexo A.4). */
    String TRANSICION_INVALIDA = "TRANSICION_INVALIDA";

    /** El valor del enum que se guarda en la base y va en el JSON. */
    EstadoReserva valor();

    default EstadoReserva confirmar() {
        throw transicionInvalida("confirmar", valor());
    }

    default EstadoReserva dejarCondicional() {
        throw transicionInvalida("dejar condicional", valor());
    }

    /** No cambia el estado, pero solo se acepta en algunos: devuelve el mismo. */
    default EstadoReserva modificar() {
        throw transicionInvalida("modificar", valor());
    }

    /** No cambia el estado, pero solo se acepta en algunos: devuelve el mismo. */
    default EstadoReserva registrarEvaluacion() {
        throw transicionInvalida("registrar una evaluación", valor());
    }

    default EstadoReserva pasarAReacomodo() {
        throw transicionInvalida("pasar a reacomodo", valor());
    }

    /** anterior: el estado que tenía al pasar a reacomodo. */
    default EstadoReserva reasignar(EstadoReserva anterior) {
        throw transicionInvalida("reasignar", valor());
    }

    default EstadoReserva cancelar(MotivoCancelacion motivo) {
        throw transicionInvalida("cancelar", valor());
    }

    default EstadoReserva finalizar() {
        throw transicionInvalida("finalizar", valor());
    }

    default EstadoReserva finalizarAutomaticamente() {
        throw transicionInvalida("finalizar automáticamente", valor());
    }

    /** 409 con ProblemDetail: lo arma el manejador global de commons (decisión 0002). */
    static ConflictoException transicionInvalida(String operacion, EstadoReserva estado) {
        return new ConflictoException(TRANSICION_INVALIDA,
                "No se puede " + operacion + ": la reserva está " + estado);
    }
}
