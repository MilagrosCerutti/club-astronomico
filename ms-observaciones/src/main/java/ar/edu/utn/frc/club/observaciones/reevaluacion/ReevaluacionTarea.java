package ar.edu.utn.frc.club.observaciones.reevaluacion;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Dispara el proceso B: reevaluacion.cron es cada hora, y cada minuto en el perfil demo (Anexo A.7). Sin pedido HTTP,
 * así que las consultas a ms-equipamiento usan el token de servicio (decisión 0006, punto 2).
 */
@Component
public class ReevaluacionTarea {

    private final ReevaluacionService servicio;

    public ReevaluacionTarea(ReevaluacionService servicio) {
        this.servicio = servicio;
    }

    @Scheduled(cron = "${reevaluacion.cron}")
    public void ejecutar() {
        servicio.ejecutar();
    }
}
