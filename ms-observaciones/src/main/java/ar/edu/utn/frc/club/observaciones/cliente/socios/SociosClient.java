package ar.edu.utn.frc.club.observaciones.cliente.socios;

import java.time.Instant;

/**
 * Cliente de ms-socios (Anexo A.6, dueña A). Contrato creado por D en la Fase 1 (plan 2.5).
 * <p>
 * Si ms-socios responde 404, lanza SocioNoEncontradoException (404 SOCIO_NO_ENCONTRADO), sin reintentar; si no
 * responde, ServicioNoDisponibleException (503). El cliente no traduce el 404 porque no sabe quién lo llama: cada
 * llamadora decide qué hacer (dominio §8):
 * <ul>
 *   <li>al reservar y al modificar, ReservaService lo traduce a 422 R1_SOCIO_NO_HABILITADO (decisión 0013, punto 5);</li>
 *   <li>al cancelar, ReservaService lo deja en 404 y la reserva no se cancela (decisión 0014, punto 5);</li>
 *   <li>en el cierre, CierreSesionService lo deja en 404 y no guarda nada (decisión 0015, punto 7);</li>
 *   <li>en la reasignación, SelectorEquivalente no lo atrapa y la reserva queda en REACOMODO_PENDIENTE, como ante
 *       cualquier falla de consulta (decisión 0018, punto 4).</li>
 * </ul>
 */
public interface SociosClient {

    /** @throws SocioNoEncontradoException si ms-socios responde 404 para ese sub (decisión 0013, punto 5) */
    Elegibilidad consultarElegibilidad(String socioId, TipoHabilitacion habilitacion);

    /** @throws SocioNoEncontradoException si ms-socios responde 404 para ese sub (decisión 0014, punto 5) */
    void registrarInasistencia(String socioId, Long reservaId, Instant fecha, MotivoInasistencia motivo);
}
