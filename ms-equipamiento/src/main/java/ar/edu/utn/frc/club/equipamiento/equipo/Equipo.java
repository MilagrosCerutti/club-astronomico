package ar.edu.utn.frc.club.equipamiento.equipo;

import ar.edu.utn.frc.club.commons.error.ConflictoException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Version;

/**
 * Un equipo del club (dominio, sección 4). Sin setters de estado ni de horas: cambian solo por
 * los métodos que aplican R6, R7 y las transiciones de C.8.
 * El umbral de viento y las horas de mantenimiento son de cada equipo, no parámetros globales (A.7).
 * Los métodos que pueden sacar al equipo de OPERATIVO devuelven si lo hicieron: solo ese paso
 * genera un evento pendiente (C.8).
 */
@Entity
public class Equipo {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /**
     * Bloqueo optimista: Hibernate actualiza con "where version = ?" y la incrementa. Si otro pedido
     * cambió el equipo en el medio, no actualiza ninguna fila y lanza un conflicto en lugar de pisarlo.
     */
    @Version
    private long version;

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

    /**
     * PUT /api/equipos/{id}. No toca estado ni horasUso. Si baja horasMantenimiento hasta las horas
     * ya usadas, aplica R6 (decisión 0003). Devuelve si dejó de estar operativo.
     */
    public boolean modificar(String nombre, TipoEquipo tipo, Aptitud aptitud,
                             TipoHabilitacion habilitacionRequerida, double umbralVientoKmh,
                             double horasMantenimiento) {
        this.nombre = nombre;
        this.tipo = tipo;
        this.aptitud = aptitud;
        this.habilitacionRequerida = habilitacionRequerida;
        this.umbralVientoKmh = umbralVientoKmh;
        this.horasMantenimiento = horasMantenimiento;
        return pasarAMantenimientoSiCumplioHoras();
    }

    /**
     * R6: suma las horas de una sesión. Si estaba OPERATIVO y llega al límite, pasa a EN_MANTENIMIENTO.
     * En un equipo no operativo las suma sin cambiar el estado (decisión 0003).
     * Devuelve si dejó de estar operativo.
     */
    public boolean registrarHoras(double horas) {
        if (horas <= 0) {
            throw new IllegalArgumentException("Las horas de uso tienen que ser positivas: " + horas);
        }
        horasUso += horas;
        return pasarAMantenimientoSiCumplioHoras();
    }

    /**
     * R7: un daño lo deja FUERA_DE_SERVICIO desde cualquier estado. Devuelve true solo si estaba
     * OPERATIVO: un daño sobre un equipo EN_MANTENIMIENTO o ya roto no genera aviso (C.8).
     */
    public boolean reportarDanio() {
        boolean estabaOperativo = estado == EstadoEquipo.OPERATIVO;
        estado = EstadoEquipo.FUERA_DE_SERVICIO;
        return estabaOperativo;
    }

    /** Mantenimiento a mano: solo desde OPERATIVO. Siempre deja de estar operativo, así que siempre genera aviso. */
    public void iniciarMantenimiento() {
        exigirEstado(EstadoEquipo.OPERATIVO, "iniciar el mantenimiento");
        estado = EstadoEquipo.EN_MANTENIMIENTO;
    }

    /** C.8: EN_MANTENIMIENTO → OPERATIVO y reinicia las horas. */
    public void finalizarMantenimiento() {
        exigirEstado(EstadoEquipo.EN_MANTENIMIENTO, "finalizar el mantenimiento");
        estado = EstadoEquipo.OPERATIVO;
        horasUso = 0;
    }

    /**
     * C.8: FUERA_DE_SERVICIO → OPERATIVO sin reiniciar horas. Si ya tiene las horas de mantenimiento
     * cumplidas, pasa a EN_MANTENIMIENTO (R6, decisión 0003). Nunca genera aviso: no estaba operativo.
     */
    public void reparar() {
        exigirEstado(EstadoEquipo.FUERA_DE_SERVICIO, "reparar");
        estado = cumplioHorasDeMantenimiento() ? EstadoEquipo.EN_MANTENIMIENTO : EstadoEquipo.OPERATIVO;
    }

    private boolean pasarAMantenimientoSiCumplioHoras() {
        if (estado == EstadoEquipo.OPERATIVO && cumplioHorasDeMantenimiento()) {
            estado = EstadoEquipo.EN_MANTENIMIENTO;
            return true;
        }
        return false;
    }

    /** R6 con >=: 39,5 de 40 no llega; 40 de 40 sí (plan, sección 3). */
    private boolean cumplioHorasDeMantenimiento() {
        return horasUso >= horasMantenimiento;
    }

    private void exigirEstado(EstadoEquipo esperado, String accion) {
        if (estado != esperado) {
            throw new ConflictoException("TRANSICION_INVALIDA",
                    "Equipo " + id + ": no se puede " + accion + " porque está " + estado
                            + " (tiene que estar " + esperado + ")");
        }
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
