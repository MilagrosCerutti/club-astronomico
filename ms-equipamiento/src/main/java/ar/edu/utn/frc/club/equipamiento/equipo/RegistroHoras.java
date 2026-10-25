package ar.edu.utn.frc.club.equipamiento.equipo;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;

/**
 * Horas que sumó una reserva (decisión 0003, punto 3). Existe para que POST /internal/equipos/{id}/horas
 * sea idempotente por reservaId (Anexo A.3): si la reserva ya está registrada, no se vuelve a sumar.
 */
@Entity
public class RegistroHoras {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "equipo_id")
    private Equipo equipo;

    @Column(nullable = false, unique = true)
    private Long reservaId;

    @Column(nullable = false)
    private double horas;

    @Column(nullable = false)
    private Instant registradoEn;

    protected RegistroHoras() {
    }

    public RegistroHoras(Equipo equipo, Long reservaId, double horas, Instant registradoEn) {
        this.equipo = equipo;
        this.reservaId = reservaId;
        this.horas = horas;
        this.registradoEn = registradoEn;
    }

    public Equipo getEquipo() {
        return equipo;
    }

    public Long getReservaId() {
        return reservaId;
    }

    public double getHoras() {
        return horas;
    }
}
