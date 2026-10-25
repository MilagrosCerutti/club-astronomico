package ar.edu.utn.frc.club.equipamiento.danio;

import java.time.Instant;

import ar.edu.utn.frc.club.equipamiento.equipo.Equipo;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;

/**
 * Un daño reportado (dominio, sección 4). Lo reporta un instructor directamente (reservaId null) o
 * llega en un cierre por /internal (con reservaId). reservaId es único: es lo que hace idempotente el
 * reporte interno (Anexo A.3). PostgreSQL admite varios null en una columna única.
 */
@Entity
public class RegistroDanio {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // Mismo esquema: clave foránea real. Con otros servicios solo se guardan ids (reservaId).
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "equipo_id")
    private Equipo equipo;

    @Column(unique = true)
    private Long reservaId;

    /** sub del JWT de quien lo reportó: el instructor, o el socio del cierre. */
    @Column(nullable = false)
    private String reportadoPor;

    @Column(nullable = false, length = 1000)
    private String descripcion;

    @Column(nullable = false)
    private Instant fecha;

    protected RegistroDanio() {
    }

    public RegistroDanio(Equipo equipo, Long reservaId, String reportadoPor, String descripcion, Instant fecha) {
        this.equipo = equipo;
        this.reservaId = reservaId;
        this.reportadoPor = reportadoPor;
        this.descripcion = descripcion;
        this.fecha = fecha;
    }

    public Long getId() {
        return id;
    }

    public Equipo getEquipo() {
        return equipo;
    }

    public Long getReservaId() {
        return reservaId;
    }

    public String getReportadoPor() {
        return reportadoPor;
    }

    public String getDescripcion() {
        return descripcion;
    }

    public Instant getFecha() {
        return fecha;
    }
}
