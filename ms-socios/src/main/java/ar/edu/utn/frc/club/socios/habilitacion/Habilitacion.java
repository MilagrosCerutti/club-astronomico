package ar.edu.utn.frc.club.socios.habilitacion;

import java.time.Instant;

import ar.edu.utn.frc.club.socios.socio.Socio;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;

/**
 * Una habilitación de un socio (dominio, sección 4). Un socio puede tener más de una (por ejemplo,
 * BASICA y después AVANZADA): para R3 alcanza con que alguna incluya la que pide el equipo.
 */
@Entity
public class Habilitacion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // Mismo esquema: clave foránea real hacia socio. Sin colección del otro lado (documento 04, 4.1).
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "socio_id")
    private Socio socio;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private TipoHabilitacion tipo;

    /** Cuándo se otorgó. */
    @Column(nullable = false)
    private Instant fecha;

    /** Para JPA. */
    protected Habilitacion() {
    }

    public Habilitacion(Socio socio, TipoHabilitacion tipo, Instant fecha) {
        this.socio = socio;
        this.tipo = tipo;
        this.fecha = fecha;
    }

    public Long getId() {
        return id;
    }

    public Socio getSocio() {
        return socio;
    }

    public TipoHabilitacion getTipo() {
        return tipo;
    }

    public Instant getFecha() {
        return fecha;
    }
}
