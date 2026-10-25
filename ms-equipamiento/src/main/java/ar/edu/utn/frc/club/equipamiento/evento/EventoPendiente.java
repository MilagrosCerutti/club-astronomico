package ar.edu.utn.frc.club.equipamiento.evento;

import java.time.Instant;
import java.util.UUID;

import ar.edu.utn.frc.club.equipamiento.equipo.EstadoEquipo;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;

/**
 * Aviso a ms-observaciones de que un equipo dejó de estar operativo (proceso C, paso 5; dominio,
 * sección 8). Se guarda en la misma transacción que el cambio de estado y queda pendiente hasta que
 * la tarea programada lo entrega con un 2xx (decisión 0003, punto 2).
 * Los campos del aviso son los del JSON de A.3: eventoId, equipoId, estadoNuevo, motivo, ocurridoEn.
 */
@Entity
public class EventoPendiente {

    /** Orden de ocurrencia: la tarea los entrega por id. */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private UUID eventoId;

    /** Solo el id: el aviso es un mensaje, no una relación con el equipo. */
    @Column(nullable = false)
    private Long equipoId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private EstadoEquipo estadoNuevo;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private MotivoEventoEquipo motivo;

    @Column(nullable = false)
    private Instant ocurridoEn;

    @Column(nullable = false)
    private boolean entregado;

    private Instant entregadoEn;

    @Column(nullable = false)
    private int intentos;

    @Column(length = 1000)
    private String ultimoError;

    protected EventoPendiente() {
    }

    public EventoPendiente(UUID eventoId, Long equipoId, EstadoEquipo estadoNuevo, MotivoEventoEquipo motivo,
                           Instant ocurridoEn) {
        this.eventoId = eventoId;
        this.equipoId = equipoId;
        this.estadoNuevo = estadoNuevo;
        this.motivo = motivo;
        this.ocurridoEn = ocurridoEn;
        this.entregado = false;
        this.intentos = 0;
    }

    /** ms-observaciones respondió 2xx: no se vuelve a mandar (Anexo A.3). */
    public void marcarEntregado(Instant ahora) {
        entregado = true;
        entregadoEn = ahora;
        intentos++;
        ultimoError = null;
    }

    /** No se pudo entregar: sigue pendiente y la tarea lo vuelve a intentar en la próxima vuelta. */
    public void registrarFallo(String error) {
        intentos++;
        ultimoError = error.length() > 1000 ? error.substring(0, 1000) : error;
    }

    public Long getId() {
        return id;
    }

    public UUID getEventoId() {
        return eventoId;
    }

    public Long getEquipoId() {
        return equipoId;
    }

    public EstadoEquipo getEstadoNuevo() {
        return estadoNuevo;
    }

    public MotivoEventoEquipo getMotivo() {
        return motivo;
    }

    public Instant getOcurridoEn() {
        return ocurridoEn;
    }

    public boolean isEntregado() {
        return entregado;
    }

    public Instant getEntregadoEn() {
        return entregadoEn;
    }

    public int getIntentos() {
        return intentos;
    }

    public String getUltimoError() {
        return ultimoError;
    }
}
