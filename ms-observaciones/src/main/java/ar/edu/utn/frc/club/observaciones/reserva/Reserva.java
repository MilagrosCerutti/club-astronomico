package ar.edu.utn.frc.club.observaciones.reserva;

import java.time.Instant;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.Objects;
import java.util.Set;

import ar.edu.utn.frc.club.commons.tiempo.FranjaHoraria;
import ar.edu.utn.frc.club.observaciones.aviso.Aviso;
import ar.edu.utn.frc.club.observaciones.cliente.socios.CategoriaSocio;
import ar.edu.utn.frc.club.observaciones.factibilidad.Advertencia;
import jakarta.persistence.AttributeOverride;
import jakarta.persistence.Column;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;

/**
 * Reserva de un equipo por un socio (dominio §4; ReservaDTO del Anexo A.5). No tiene setters: los datos
 * cambian solo por los métodos del Anexo A.6, y el estado solo por el patrón State (dominio §11).
 * Nunca sale de un controller: se mapea a un DTO.
 */
@Entity
public class Reserva {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** sub del JWT del socio (plan 2.1). */
    @Column(nullable = false)
    private String socioId;

    /** Copia de la categoría al momento de reservar (A.5): si después cambia, la reserva no. */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private CategoriaSocio categoriaSocio;

    // Solo ids de otros servicios o paquetes, sin claves foráneas (plan 2.1)
    @Column(nullable = false)
    private Long equipoId;

    @Column(nullable = false)
    private Long objetoId;

    @Column(nullable = false)
    private Long sitioId;

    // La FranjaHoraria de commons no es JPA (plan 2.1): se guardan sus dos extremos y getFranja() la arma
    @Column(nullable = false)
    private Instant inicio;

    @Column(nullable = false)
    private Instant fin;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private EstadoReserva estado;

    /** El estado que tenía al pasar a REACOMODO_PENDIENTE; reasignar vuelve a él. */
    @Enumerated(EnumType.STRING)
    private EstadoReserva estadoAnterior;

    /** Un Set porque C.5 compara el "conjunto" de advertencias; EAGER porque son a lo sumo cinco y van siempre al DTO. */
    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "reserva_advertencia", joinColumns = @JoinColumn(name = "reserva_id"))
    @Enumerated(EnumType.STRING)
    @Column(name = "advertencia", nullable = false)
    private Set<Advertencia> advertencias = new HashSet<>();

    @Enumerated(EnumType.STRING)
    private MotivoCancelacion motivoCancelacion;

    /** true si la finalizó el cierre automático (proceso B, paso 6). */
    @Column(nullable = false)
    private boolean cierreAutomatico;

    /** null hasta el cierre. */
    private Boolean asistio;

    /** null hasta el cierre, y también si el socio no asistió (A.5: las horas se ignoran). */
    private Double horasUso;

    @Embedded
    @AttributeOverride(name = "veredicto", column = @Column(name = "evaluacion_veredicto"))
    @AttributeOverride(name = "regla", column = @Column(name = "evaluacion_regla"))
    @AttributeOverride(name = "codigo", column = @Column(name = "evaluacion_codigo"))
    @AttributeOverride(name = "motivo", column = @Column(name = "evaluacion_motivo"))
    @AttributeOverride(name = "evaluadoEn", column = @Column(name = "evaluacion_evaluado_en"))
    private UltimaEvaluacion ultimaEvaluacion;

    @Embedded
    @AttributeOverride(name = "mensaje", column = @Column(name = "aviso_mensaje"))
    @AttributeOverride(name = "fecha", column = @Column(name = "aviso_fecha"))
    private Aviso ultimoAviso;

    @Column(nullable = false)
    private Instant creadaEn;

    /** Solo para JPA. */
    protected Reserva() {
    }

    /**
     * Nace CONDICIONAL, sin advertencias ni evaluación (decisión 0008, punto 1): el proceso A decide enseguida
     * si queda CONFIRMADA o CONDICIONAL. creadaEn la toma del Clock quien crea la reserva (la entidad no tiene reloj).
     */
    public Reserva(String socioId, CategoriaSocio categoriaSocio, Long equipoId, Long objetoId, Long sitioId,
                   FranjaHoraria franja, Instant creadaEn) {
        this.socioId = Objects.requireNonNull(socioId, "socioId");
        this.categoriaSocio = Objects.requireNonNull(categoriaSocio, "categoriaSocio");
        this.equipoId = Objects.requireNonNull(equipoId, "equipoId");
        this.objetoId = Objects.requireNonNull(objetoId, "objetoId");
        this.sitioId = Objects.requireNonNull(sitioId, "sitioId");
        Objects.requireNonNull(franja, "franja");
        this.inicio = franja.inicio();
        this.fin = franja.fin();
        this.creadaEn = Objects.requireNonNull(creadaEn, "creadaEn");
        this.estado = EstadoReserva.CONDICIONAL;
    }

    /** Reemplaza el último aviso (dominio §4: se ve al consultar la reserva). Lo llama AvisoService. */
    public void registrarAviso(Aviso aviso) {
        this.ultimoAviso = Objects.requireNonNull(aviso, "aviso");
    }

    public FranjaHoraria getFranja() {
        return new FranjaHoraria(inicio, fin);
    }

    /** Copia que no se puede modificar, en el orden del enum: las advertencias cambian solo por los métodos de A.6. */
    public Set<Advertencia> getAdvertencias() {
        Set<Advertencia> copia = EnumSet.noneOf(Advertencia.class);
        copia.addAll(advertencias);
        return Collections.unmodifiableSet(copia);
    }

    public Long getId() {
        return id;
    }

    public String getSocioId() {
        return socioId;
    }

    public CategoriaSocio getCategoriaSocio() {
        return categoriaSocio;
    }

    public Long getEquipoId() {
        return equipoId;
    }

    public Long getObjetoId() {
        return objetoId;
    }

    public Long getSitioId() {
        return sitioId;
    }

    public EstadoReserva getEstado() {
        return estado;
    }

    public EstadoReserva getEstadoAnterior() {
        return estadoAnterior;
    }

    public MotivoCancelacion getMotivoCancelacion() {
        return motivoCancelacion;
    }

    public boolean isCierreAutomatico() {
        return cierreAutomatico;
    }

    public Boolean getAsistio() {
        return asistio;
    }

    public Double getHorasUso() {
        return horasUso;
    }

    public UltimaEvaluacion getUltimaEvaluacion() {
        return ultimaEvaluacion;
    }

    public Aviso getUltimoAviso() {
        return ultimoAviso;
    }

    public Instant getCreadaEn() {
        return creadaEn;
    }
}
