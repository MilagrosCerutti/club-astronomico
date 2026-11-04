package ar.edu.utn.frc.club.observaciones.cliente.equipamiento.dto;

import org.springframework.web.client.RestClientException;

import ar.edu.utn.frc.club.observaciones.cliente.equipamiento.Aptitud;
import ar.edu.utn.frc.club.observaciones.cliente.equipamiento.EstadoEquipo;
import ar.edu.utn.frc.club.observaciones.cliente.equipamiento.Equipo;
import ar.edu.utn.frc.club.observaciones.cliente.equipamiento.TipoEquipo;
import ar.edu.utn.frc.club.observaciones.cliente.socios.TipoHabilitacion;

/**
 * EquipoDTO de A.3 tal como llega de ms-equipamiento, con tipos que admiten null (decisión 0022). Leído directo
 * en Equipo, un número ausente o null quedaría en 0: un umbral de viento de 0 km/h, o horas que no son las reales.
 * Acá se lee primero y se pasa a Equipo a mano; los nueve campos son obligatorios (en ms-equipamiento son NOT NULL).
 */
public record EquipoRespuesta(Long id, String nombre, TipoEquipo tipo, EstadoEquipo estado, Aptitud aptitud,
                              TipoHabilitacion habilitacionRequerida, Double umbralVientoKmh, Double horasUso,
                              Double horasMantenimiento) {

    /**
     * Un campo faltante es una respuesta inesperada de ms-equipamiento: se lanza la misma excepción que un JSON
     * mal formado, así se reintenta, cuenta en el circuito y termina en 503, como el resto de sus fallas (0006).
     */
    public Equipo aEquipo() {
        return new Equipo(obligatorio(id, "id"), obligatorio(nombre, "nombre"), obligatorio(tipo, "tipo"),
                obligatorio(estado, "estado"), obligatorio(aptitud, "aptitud"),
                obligatorio(habilitacionRequerida, "habilitacionRequerida"),
                obligatorio(umbralVientoKmh, "umbralVientoKmh"), obligatorio(horasUso, "horasUso"),
                obligatorio(horasMantenimiento, "horasMantenimiento"));
    }

    private <T> T obligatorio(T valor, String campo) {
        if (valor == null) {
            throw new RestClientException("ms-equipamiento respondió el equipo " + id + " sin " + campo);
        }
        return valor;
    }
}
