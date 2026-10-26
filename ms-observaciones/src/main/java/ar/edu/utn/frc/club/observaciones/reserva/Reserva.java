package ar.edu.utn.frc.club.observaciones.reserva;

import java.util.Objects;

import ar.edu.utn.frc.club.observaciones.aviso.Aviso;

/**
 * PROVISORIA (decisión 0005, punto 5): existe para que compilen las firmas del Anexo A.6
 * (ReservaConsultas, ReservaComandos, ReasignacionService, AvisoService) y tiene solo lo del aviso.
 * La tarea 2 de D la convierte en la entidad con sus campos y el patrón State, sin cambiar lo del aviso.
 */
public class Reserva {

    private Aviso ultimoAviso;

    /** Reemplaza el último aviso (dominio §4: se ve al consultar la reserva). Lo llama AvisoService. */
    public void registrarAviso(Aviso aviso) {
        this.ultimoAviso = Objects.requireNonNull(aviso, "aviso");
    }

    public Aviso getUltimoAviso() {
        return ultimoAviso;
    }
}
