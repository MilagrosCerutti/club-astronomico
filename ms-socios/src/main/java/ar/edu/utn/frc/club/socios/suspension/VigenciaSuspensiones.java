package ar.edu.utn.frc.club.socios.suspension;

import java.time.Instant;
import java.util.Comparator;

import org.springframework.stereotype.Component;

/**
 * Hasta cuándo está suspendido un socio (decisión 0012, punto 5). La usan la elegibilidad y la respuesta de las
 * inasistencias, así el criterio está en un solo lugar. Recibe el "ahora" en lugar de leer el Clock: quien la llama
 * usa el mismo instante para todo su pedido.
 */
@Component
public class VigenciaSuspensiones {

    private final SuspensionRepository suspensiones;

    public VigenciaSuspensiones(SuspensionRepository suspensiones) {
        this.suspensiones = suspensiones;
    }

    /** El fin más lejano entre las suspensiones vigentes en ese instante, o null si no hay ninguna. */
    public Instant suspendidoHasta(String socioId, Instant ahora) {
        return suspensiones.findBySocioId(socioId).stream()
                .filter(suspension -> suspension.estaVigente(ahora))
                .map(Suspension::getHasta)
                .max(Comparator.naturalOrder())
                .orElse(null);
    }
}
