package ar.edu.utn.frc.club.socios.suspension;

import java.time.Duration;
import java.time.Instant;

import ar.edu.utn.frc.club.commons.tiempo.FranjaHoraria;
import ar.edu.utn.frc.club.socios.socio.Socio;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;

/**
 * Una suspensión de un socio (dominio, sección 4): manual de COMISION o automática por R4.
 * Guarda desde y hasta como columnas y expone el intervalo como FranjaHoraria de commons (plan 2.1;
 * dominio, sección 10: una suspensión y un turno son rangos de tiempo con las mismas operaciones).
 * Nunca se borra: el DELETE de COMISION la levanta (decisión 0023, punto 6), así sus inasistencias siguen consumidas
 * y queda el historial.
 */
@Entity
public class Suspension {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // Mismo esquema: clave foránea real hacia socio. Sin colección del otro lado (documento 04, 4.1).
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "socio_id")
    private Socio socio;

    @Column(nullable = false)
    private Instant desde;

    @Column(nullable = false)
    private Instant hasta;

    /**
     * Cuándo la levantó COMISION, o null (decisión 0023, punto 6). Desde ese instante deja de estar vigente; desde y
     * hasta no cambian. Acortar hasta no sirve: si desde fuera justo ahora, FranjaHoraria rechazaría desde == hasta.
     */
    @Column(name = "levantada_en")
    private Instant levantadaEn;

    /** Para JPA. */
    protected Suspension() {
    }

    /** FranjaHoraria valida los dos instantes: tienen que estar y desde tiene que ser anterior a hasta. */
    public Suspension(Socio socio, Instant desde, Instant hasta) {
        FranjaHoraria franja = new FranjaHoraria(desde, hasta);
        this.socio = socio;
        this.desde = franja.inicio();
        this.hasta = franja.fin();
    }

    /**
     * Decisión 0012, punto 3: la suspensión automática de R4 va desde min(fecha, ahora) hasta fecha + duracion,
     * donde fecha es la de la inasistencia que la provoca. Con una cancelación tardía (fecha futura) empieza ahora,
     * así está vigente desde que se crea. Usa el constructor, así FranjaHoraria sigue validando.
     */
    public static Suspension porInasistencias(Socio socio, Instant fecha, Instant ahora, Duration duracion) {
        Instant desde = fecha.isBefore(ahora) ? fecha : ahora;
        return new Suspension(socio, desde, fecha.plus(duracion));
    }

    public FranjaHoraria getFranja() {
        return new FranjaHoraria(desde, hasta);
    }

    /**
     * Decisión 0012, punto 5, completado por la 0023 (punto 6): vigente si desde <= ahora < hasta y, además, no está
     * levantada antes de ahora. El hasta ya no cuenta, y el instante en que se levantó tampoco.
     */
    public boolean estaVigente(Instant ahora) {
        return getFranja().contiene(ahora) && (levantadaEn == null || ahora.isBefore(levantadaEn));
    }

    /**
     * DELETE /api/socios/{id}/suspensiones/{sid} (decisión 0023, punto 6). Si está vigente o todavía no empezó, queda
     * levantada desde ahora: la que no empezó nunca llega a estar vigente. Si ya venció o ya estaba levantada, no cambia
     * nada (el primer instante se conserva).
     */
    public void levantar(Instant ahora) {
        if (levantadaEn != null || !ahora.isBefore(hasta)) {
            return;
        }
        this.levantadaEn = ahora;
    }

    public Long getId() {
        return id;
    }

    public Socio getSocio() {
        return socio;
    }

    public Instant getDesde() {
        return desde;
    }

    public Instant getHasta() {
        return hasta;
    }

    public Instant getLevantadaEn() {
        return levantadaEn;
    }
}
