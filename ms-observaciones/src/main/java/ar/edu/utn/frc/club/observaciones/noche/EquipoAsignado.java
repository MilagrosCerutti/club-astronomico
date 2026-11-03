package ar.edu.utn.frc.club.observaciones.noche;

import java.util.Objects;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

/**
 * Un equipo de una noche pública con el instructor que lo tiene a cargo (R18). Es un valor sin identidad propia:
 * no tiene id ni repositorio, existe solo dentro de su noche. MÍNIMO: falta instructorNombre (R18), que llega con
 * la tarea de noches.
 */
@Embeddable
public record EquipoAsignado(
        // Solo ids de otro servicio y el sub del JWT, sin claves foráneas (plan 2.1)
        @Column(nullable = false) Long equipoId,
        @Column(nullable = false) String instructorSub) {

    public EquipoAsignado {
        Objects.requireNonNull(equipoId, "equipoId");
        Objects.requireNonNull(instructorSub, "instructorSub");
    }
}
