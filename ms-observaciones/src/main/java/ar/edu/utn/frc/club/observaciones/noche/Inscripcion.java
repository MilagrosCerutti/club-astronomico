package ar.edu.utn.frc.club.observaciones.noche;

import java.util.Objects;

import ar.edu.utn.frc.club.observaciones.aviso.Aviso;

/**
 * PROVISORIA (decisión 0005, punto 5; dueña A): existe para que compile AvisoService.avisarVisitante (Anexo A.6)
 * y tiene solo lo del aviso. A la convierte en la entidad de su tarea de noches y conserva estos dos métodos.
 */
public class Inscripcion {

    private Aviso ultimoAviso;

    /** Reemplaza el último aviso (dominio §4: se ve al consultar la inscripción). Lo llama AvisoService. */
    public void registrarAviso(Aviso aviso) {
        this.ultimoAviso = Objects.requireNonNull(aviso, "aviso");
    }

    public Aviso getUltimoAviso() {
        return ultimoAviso;
    }
}
