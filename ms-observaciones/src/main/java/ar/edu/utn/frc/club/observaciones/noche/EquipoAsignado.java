package ar.edu.utn.frc.club.observaciones.noche;

import java.util.Objects;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

/**
 * Un equipo de una noche pública con el instructor que lo tiene a cargo (R18). Es un valor sin identidad propia:
 * no tiene id ni repositorio, existe solo dentro de su noche. El sub y el nombre se guardan tal como los carga quien
 * crea la noche, sin validarlos contra Keycloak (dominio §4).
 */
@Embeddable
public record EquipoAsignado(
        // Solo ids de otro servicio y el sub del JWT, sin claves foráneas (plan 2.1)
        @Column(nullable = false) Long equipoId,
        @Column(nullable = false) String instructorSub,
        @Column(nullable = false) String instructorNombre) {

    public EquipoAsignado {
        Objects.requireNonNull(equipoId, "equipoId");
        Objects.requireNonNull(instructorSub, "instructorSub");
        Objects.requireNonNull(instructorNombre, "instructorNombre");
    }
}
