package ar.edu.utn.frc.club.observaciones.aviso;

import ar.edu.utn.frc.club.observaciones.noche.Inscripcion;
import ar.edu.utn.frc.club.observaciones.reserva.Reserva;

/**
 * Avisar = guardar el aviso en la reserva o en la inscripción y registrarlo en el log (dominio §4, Anexo A.6).
 * No guarda la entidad: quien llama la guarda en su propia transacción (decisión 0005, punto 5).
 */
public interface AvisoService {

    void avisarSocio(Reserva reserva, String mensaje);

    void avisarVisitante(Inscripcion inscripcion, String mensaje);
}
