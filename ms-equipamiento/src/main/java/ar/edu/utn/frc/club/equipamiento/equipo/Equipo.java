package ar.edu.utn.frc.club.equipamiento.equipo;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;

/**
 * Un equipo del club (dominio, sección 4). Sin setters de estado ni de horas: cambian solo por
 * los métodos que aplican R6, R7 y las transiciones de C.8.
 * El umbral de viento y las horas de mantenimiento son de cada equipo, no parámetros globales (A.7).
 */
@Entity
public class Equipo {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String nombre;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private TipoEquipo tipo;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Aptitud aptitud;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private TipoHabilitacion habilitacionRequerida;

    @Column(nullable = false)
    private double umbralVientoKmh;

    @Column(nullable = false)
    private double horasUso;

    @Column(nullable = false)
    private double horasMantenimiento;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private EstadoEquipo estado;

    /** Para JPA. */
    protected Equipo() {
    }

    /** Alta (POST /api/equipos): nace OPERATIVO y sin horas de uso. */
    public Equipo(String nombre, TipoEquipo tipo, Aptitud aptitud, TipoHabilitacion habilitacionRequerida,
                  double umbralVientoKmh, double horasMantenimiento) {
        this.nombre = nombre;
        this.tipo = tipo;
        this.aptitud = aptitud;
        this.habilitacionRequerida = habilitacionRequerida;
        this.umbralVientoKmh = umbralVientoKmh;
        this.horasMantenimiento = horasMantenimiento;
        this.horasUso = 0;
        this.estado = EstadoEquipo.OPERATIVO;
    }

    public Long getId() {
        return id;
    }

    public String getNombre() {
        return nombre;
    }

    public TipoEquipo getTipo() {
        return tipo;
    }

    public Aptitud getAptitud() {
        return aptitud;
    }

    public TipoHabilitacion getHabilitacionRequerida() {
        return habilitacionRequerida;
    }

    public double getUmbralVientoKmh() {
        return umbralVientoKmh;
    }

    public double getHorasUso() {
        return horasUso;
    }

    public double getHorasMantenimiento() {
        return horasMantenimiento;
    }

    public EstadoEquipo getEstado() {
        return estado;
    }
}
