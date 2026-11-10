package ar.edu.utn.frc.club.observaciones.aviso;

import java.time.Clock;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import ar.edu.utn.frc.club.observaciones.noche.Inscripcion;
import ar.edu.utn.frc.club.observaciones.reserva.Reserva;

/**
 * Solo depende del Clock: ningún repositorio ni otro servicio, así no arma ciclos (plan 1).
 * Sin fake ni perfil: es el único bean de AvisoService, con y sin el perfil fake.
 */
@Service
public class AvisoServiceImpl implements AvisoService {

    private static final Logger log = LoggerFactory.getLogger(AvisoServiceImpl.class);

    private final Clock reloj;

    public AvisoServiceImpl(Clock reloj) {
        this.reloj = reloj;
    }

    /** El id es null si la reserva todavía no se guardó: quien llama decide si avisa antes o después de guardar. */
    @Override
    public void avisarSocio(Reserva reserva, String mensaje) {
        reserva.registrarAviso(new Aviso(mensaje, reloj.instant()));
        log.info("Aviso al socio {} sobre la reserva {}: {}", reserva.getSocioId(), reserva.getId(), mensaje);
    }

    /** El id es null si la inscripción todavía no se guardó: InscripcionService guarda antes de avisar (0026-noches-inscripciones.md, punto 8). */
    @Override
    public void avisarVisitante(Inscripcion inscripcion, String mensaje) {
        inscripcion.registrarAviso(new Aviso(mensaje, reloj.instant()));
        log.info("Aviso al visitante {} sobre la inscripción {} de la noche {}: {}", inscripcion.getVisitanteSub(),
                inscripcion.getId(), inscripcion.getNocheId(), mensaje);
    }
}
