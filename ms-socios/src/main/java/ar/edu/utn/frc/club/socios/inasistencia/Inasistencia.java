package ar.edu.utn.frc.club.socios.inasistencia;

import java.time.Duration;
import java.time.Instant;
import java.util.Objects;

import ar.edu.utn.frc.club.socios.socio.Socio;
import ar.edu.utn.frc.club.socios.suspension.Suspension;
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
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

/**
 * Una inasistencia de un socio (dominio, sección 4): no asistió a un turno o lo canceló tarde (R4, R15).
 * La restricción única en reserva_id hace que una reserva tenga como mucho una inasistencia, aunque lleguen dos
 * pedidos iguales al mismo tiempo (documento 05, 4.3).
 */
@Entity
@Table(uniqueConstraints = @UniqueConstraint(name = "uk_inasistencia_reserva", columnNames = "reserva_id"))
public class Inasistencia {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // Mismo esquema: clave foránea real hacia socio. Sin colección del otro lado (documento 04, 4.1).
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "socio_id", nullable = false)
    private Socio socio;

    /** Solo la clave de la idempotencia: la reserva vive en ms-observaciones y ms-socios no la conoce. */
    @Column(name = "reserva_id", nullable = false)
    private Long reservaId;

    /** El inicio del turno (R4). */
    @Column(nullable = false)
    private Instant fecha;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private MotivoInasistencia motivo;

    /** El número con el que entró: es lo que responde un pedido repetido (contrato de socios, idempotencia). */
    @Column(name = "inasistencias_en_ventana", nullable = false)
    private int inasistenciasEnVentana;

    /** La suspensión que generó, o null si todavía cuenta para R4 (decisión 0012, punto 4). */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "suspension_id")
    private Suspension suspension;

    /** Para JPA. */
    protected Inasistencia() {
    }

    public Inasistencia(Socio socio, Long reservaId, Instant fecha, MotivoInasistencia motivo,
                        int inasistenciasEnVentana) {
        this.socio = socio;
        this.reservaId = reservaId;
        this.fecha = fecha;
        this.motivo = motivo;
        this.inasistenciasEnVentana = inasistenciasEnVentana;
    }

    /**
     * Decisión 0016, punto 1: cuenta para una inasistencia nueva si todavía no generó una suspensión y su fecha está
     * entre fechaNueva − ventana y fechaNueva + ventana, con los dos bordes incluidos. El orden de llegada no importa.
     */
    public boolean cuentaEnVentanaDe(Instant fechaNueva, Duration ventana) {
        return !estaConsumida()
                && !fecha.isBefore(fechaNueva.minus(ventana))
                && !fecha.isAfter(fechaNueva.plus(ventana));
    }

    /** Decisión 0012, punto 4: una inasistencia genera como mucho una suspensión. */
    public void consumirPor(Suspension suspension) {
        Objects.requireNonNull(suspension, "suspension");
        if (estaConsumida()) {
            throw new IllegalStateException("La inasistencia de la reserva " + reservaId + " ya generó una suspensión");
        }
        this.suspension = suspension;
    }

    public boolean estaConsumida() {
        return suspension != null;
    }

    public Long getId() {
        return id;
    }

    public Socio getSocio() {
        return socio;
    }

    public Long getReservaId() {
        return reservaId;
    }

    public Instant getFecha() {
        return fecha;
    }

    public MotivoInasistencia getMotivo() {
        return motivo;
    }

    public int getInasistenciasEnVentana() {
        return inasistenciasEnVentana;
    }

    public Suspension getSuspension() {
        return suspension;
    }
}
