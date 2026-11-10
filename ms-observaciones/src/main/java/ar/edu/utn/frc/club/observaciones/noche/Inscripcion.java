package ar.edu.utn.frc.club.observaciones.noche;

import java.util.Objects;

import ar.edu.utn.frc.club.commons.error.ConflictoException;
import ar.edu.utn.frc.club.observaciones.aviso.Aviso;
import jakarta.persistence.AttributeOverride;
import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

/**
 * Inscripción de una persona a una noche pública (dominio §4 y R18). Sin setters y sin patrón State: tiene pocos
 * estados y transiciones simples (dominio §6, proceso D, último párrafo). Los controles que necesitan la noche, el
 * cupo o el Clock son de InscripcionService.
 * <p>
 * La restricción única es la última defensa del orden: con el bloqueo sobre la noche no debería saltar nunca
 * (decisión 0026, punto 3). Su índice empieza por noche_id, así que también sirve para buscar por noche.
 */
@Entity
@Table(uniqueConstraints = @UniqueConstraint(name = "uk_inscripcion_noche_orden", columnNames = { "noche_id", "orden" }))
public class Inscripcion {

    private static final String TRANSICION_INVALIDA = "TRANSICION_INVALIDA";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Un Long y no una relación: se usa solo como identificador (decisión 0026, punto 12). */
    @Column(name = "noche_id", nullable = false)
    private Long nocheId;

    /** El sub del JWT: la persona sale siempre del token, nunca del cuerpo del pedido. */
    @Column(nullable = false)
    private String visitanteSub;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private EstadoInscripcion estado;

    /** Número creciente por noche (Anexo C.7). Lo calcula InscripcionService y ninguna transición lo cambia. */
    @Column(nullable = false)
    private int orden;

    @Embedded
    @AttributeOverride(name = "mensaje", column = @Column(name = "aviso_mensaje"))
    @AttributeOverride(name = "fecha", column = @Column(name = "aviso_fecha"))
    private Aviso ultimoAviso;

    /** Solo para JPA. */
    protected Inscripcion() {
    }

    private Inscripcion(Long nocheId, String visitanteSub, EstadoInscripcion estado, int orden) {
        Objects.requireNonNull(nocheId, "nocheId");
        Objects.requireNonNull(visitanteSub, "visitanteSub");
        if (orden <= 0) {
            throw new IllegalArgumentException("El orden tiene que ser positivo: " + orden);
        }
        this.nocheId = nocheId;
        this.visitanteSub = visitanteSub;
        this.estado = estado;
        this.orden = orden;
    }

    /** Con lugar en la noche (proceso D, paso 2). Dos fábricas y no un parámetro: una inscripción no nace CANCELADA. */
    public static Inscripcion confirmada(Long nocheId, String visitanteSub, int orden) {
        return new Inscripcion(nocheId, visitanteSub, EstadoInscripcion.CONFIRMADA, orden);
    }

    /** Sin lugar en la noche: queda en la lista de espera (proceso D, paso 2). */
    public static Inscripcion enEspera(Long nocheId, String visitanteSub, int orden) {
        return new Inscripcion(nocheId, visitanteSub, EstadoInscripcion.EN_ESPERA, orden);
    }

    /**
     * Una ya cancelada es 409 (decisión 0026, punto 5). Pregunta lo mismo que cancelar(), sin cambiar nada: el servicio
     * la llama antes de mirar la hora, porque el estado va primero.
     */
    public void verificarCancelable() {
        if (estado == EstadoInscripcion.CANCELADA) {
            throw transicionInvalida("cancelar");
        }
    }

    /** Desde CONFIRMADA o EN_ESPERA. El orden se conserva: el nuevo número lo recibe la fila de la reinscripción. */
    public void cancelar() {
        verificarCancelable();
        estado = EstadoInscripcion.CANCELADA;
    }

    /** Proceso D, paso 3. Solo desde EN_ESPERA, y sin cambiar el orden: R20 lo necesita así (Anexo C.7). */
    public void promover() {
        if (estado != EstadoInscripcion.EN_ESPERA) {
            throw transicionInvalida("promover");
        }
        estado = EstadoInscripcion.CONFIRMADA;
    }

    /**
     * R20 y Anexo C.7 (0027-noches-r19-r20.md, punto 8). Solo desde CONFIRMADA, y sin cambiar el orden: así queda delante
     * de las que ya esperaban.
     */
    public void volverAEspera() {
        if (estado != EstadoInscripcion.CONFIRMADA) {
            throw transicionInvalida("volver a la lista de espera");
        }
        estado = EstadoInscripcion.EN_ESPERA;
    }

    /** 409 con ProblemDetail, con el mismo armado que la noche: lo responde el manejador global de commons. */
    private ConflictoException transicionInvalida(String operacion) {
        return new ConflictoException(TRANSICION_INVALIDA, "No se puede " + operacion + ": la inscripción está " + estado);
    }

    /** Reemplaza el último aviso (dominio §4: se ve al consultar la inscripción). Lo llama AvisoService. */
    public void registrarAviso(Aviso aviso) {
        this.ultimoAviso = Objects.requireNonNull(aviso, "aviso");
    }

    public Long getId() {
        return id;
    }

    public Long getNocheId() {
        return nocheId;
    }

    public String getVisitanteSub() {
        return visitanteSub;
    }

    public EstadoInscripcion getEstado() {
        return estado;
    }

    public int getOrden() {
        return orden;
    }

    public Aviso getUltimoAviso() {
        return ultimoAviso;
    }
}
