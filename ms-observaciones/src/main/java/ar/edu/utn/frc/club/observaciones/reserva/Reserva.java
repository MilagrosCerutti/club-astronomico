package ar.edu.utn.frc.club.observaciones.reserva;

import java.time.Instant;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.Objects;
import java.util.Set;

import org.hibernate.annotations.ColumnDefault;

import ar.edu.utn.frc.club.commons.tiempo.FranjaHoraria;
import ar.edu.utn.frc.club.observaciones.aviso.Aviso;
import ar.edu.utn.frc.club.observaciones.cliente.socios.CategoriaSocio;
import ar.edu.utn.frc.club.observaciones.factibilidad.Advertencia;
import ar.edu.utn.frc.club.observaciones.factibilidad.ResultadoEvaluacion;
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
import jakarta.persistence.Version;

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

    /**
     * Bloqueo optimista (decisión 0020, punto 1): Hibernate agrega "and version = ?" a cada UPDATE y, si otro guardado
     * la cambió en el medio, falla en lugar de pisarlo. Primitivo, como en Equipo: con un Long en null Spring Data la
     * trataría como nueva. El valor por defecto completa con 0 las filas que ya existían cuando ddl-auto agrega la columna.
     */
    @Version
    @ColumnDefault("0")
    private long version;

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

    // Métodos del Anexo A.6. Cada uno pide primero al estado actual el estado siguiente (que lanza el 409
    // TRANSICION_INVALIDA si no corresponde) y recién después cambia datos: si la transición es inválida,
    // la reserva queda exactamente como estaba. Es el único lugar donde se asigna this.estado.

    /** Desde CONDICIONAL (al crear o en la reevaluación), o desde CONFIRMADA/CONDICIONAL al modificar. */
    public void confirmar(ResultadoEvaluacion evaluacion) {
        Objects.requireNonNull(evaluacion, "evaluacion");
        this.estado = estadoActual().confirmar();
        guardarEvaluacion(evaluacion);
    }

    /** Al crear, o desde CONFIRMADA/CONDICIONAL al modificar. La reevaluación no la llama sobre una CONFIRMADA. */
    public void dejarCondicional(ResultadoEvaluacion evaluacion) {
        Objects.requireNonNull(evaluacion, "evaluacion");
        this.estado = estadoActual().dejarCondicional();
        guardarEvaluacion(evaluacion);
    }

    /** Solo CONFIRMADA o CONDICIONAL. Después, quien llama confirma o la deja condicional con la evaluación nueva. */
    public void modificar(Long equipoId, Long objetoId, Long sitioId, FranjaHoraria franja) {
        Objects.requireNonNull(equipoId, "equipoId");
        Objects.requireNonNull(objetoId, "objetoId");
        Objects.requireNonNull(sitioId, "sitioId");
        Objects.requireNonNull(franja, "franja");
        this.estado = estadoActual().modificar();
        this.equipoId = equipoId;
        this.objetoId = objetoId;
        this.sitioId = sitioId;
        this.inicio = franja.inicio();
        this.fin = franja.fin();
    }

    /**
     * Pregunta lo mismo que modificar, sin cambiar nada: lanza el 409 si el estado no lo permite. Existe porque al
     * modificar las llamadas remotas van antes de tocar la entidad, y el 409 tiene que salir antes (decisión 0013, punto 3).
     */
    public void verificarModificable() {
        estadoActual().modificar();
    }

    /**
     * Pregunta lo mismo que cancelar, sin cambiar nada: lanza el 409 si el estado no lo permite. Existe porque al
     * cancelar la llamada a ms-socios va antes de tocar la entidad, y el 409 tiene que salir antes (decisión 0014, punto 1).
     */
    public void verificarCancelable(MotivoCancelacion motivo) {
        Objects.requireNonNull(motivo, "motivo");
        estadoActual().cancelar(motivo);
    }

    /** Sin cambiar el estado: guarda la evaluación y reemplaza las advertencias (decisión 0008, punto 8). */
    public void registrarEvaluacion(ResultadoEvaluacion evaluacion) {
        Objects.requireNonNull(evaluacion, "evaluacion");
        this.estado = estadoActual().registrarEvaluacion();
        guardarEvaluacion(evaluacion);
    }

    /** Guarda el estado que tenía, para volver a él al reasignar. */
    public void pasarAReacomodo() {
        EstadoReserva siguiente = estadoActual().pasarAReacomodo();
        this.estadoAnterior = this.estado;
        this.estado = siguiente;
    }

    /** Vuelve al estado anterior con el equipo nuevo (que puede ser el original, C.4). */
    public void reasignar(Long nuevoEquipoId) {
        Objects.requireNonNull(nuevoEquipoId, "nuevoEquipoId");
        this.estado = estadoActual().reasignar(estadoAnterior);
        this.equipoId = nuevoEquipoId;
    }

    /** El motivo aceptado depende del estado (decisión 0008, punto 5). */
    public void cancelar(MotivoCancelacion motivo) {
        Objects.requireNonNull(motivo, "motivo");
        this.estado = estadoActual().cancelar(motivo);
        this.motivoCancelacion = motivo;
    }

    /** Cierre de sesión. Si no asistió, las horas se ignoran (A.5; decisión 0008, punto 7). */
    public void finalizar(boolean asistio, double horasUso) {
        this.estado = estadoActual().finalizar();
        this.asistio = asistio;
        this.horasUso = asistio ? horasUso : null;
    }

    /** Cierre automático: sin horas ni inasistencia (proceso B, paso 6). */
    public void finalizarAutomaticamente() {
        this.estado = estadoActual().finalizarAutomaticamente();
        this.cierreAutomatico = true;
    }

    /** Reemplaza el último aviso (dominio §4: se ve al consultar la reserva). Lo llama AvisoService. */
    public void registrarAviso(Aviso aviso) {
        this.ultimoAviso = Objects.requireNonNull(aviso, "aviso");
    }

    /** El enum es lo que se guarda; el objeto de estado se obtiene en el momento (no guarda datos). */
    private EstadoReservaState estadoActual() {
        return switch (estado) {
            case CONFIRMADA -> new EstadoConfirmada();
            case CONDICIONAL -> new EstadoCondicional();
            case REACOMODO_PENDIENTE -> new EstadoReacomodoPendiente();
            case CANCELADA -> new EstadoCancelada();
            case FINALIZADA -> new EstadoFinalizada();
        };
    }

    private void guardarEvaluacion(ResultadoEvaluacion evaluacion) {
        this.ultimaEvaluacion = UltimaEvaluacion.desde(evaluacion);
        this.advertencias.clear();
        this.advertencias.addAll(evaluacion.advertencias());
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

    /** Solo para los tests del paquete: no va al DTO, porque A.5 no la tiene. */
    long getVersion() {
        return version;
    }
}
