package ar.edu.utn.frc.club.observaciones.noche;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

import ar.edu.utn.frc.club.commons.tiempo.FranjaHoraria;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;

/**
 * Noche pública (dominio §4: franja, estado y equipos asignados con su instructor). MÍNIMA: tiene solo lo que
 * necesitan NocheConsultas y quitarEquipo. El cupo, las inscripciones y las transiciones de estado llegan con la
 * tarea de noches (plan 3, proceso D). No tiene setters.
 */
@Entity
public class NochePublica {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // La FranjaHoraria de commons no es JPA (plan 2.1): se guardan sus dos extremos y getFranja() la arma
    @Column(nullable = false)
    private Instant inicio;

    @Column(nullable = false)
    private Instant fin;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private EstadoNoche estado;

    /**
     * @ElementCollection porque EquipoAsignado es un valor sin identidad: vive y se borra con su noche.
     * LAZY (por defecto): las consultas filtran por equipo en la base y no necesitan cargarlos.
     */
    @ElementCollection
    @CollectionTable(name = "noche_equipo", joinColumns = @JoinColumn(name = "noche_id"))
    private List<EquipoAsignado> equipos = new ArrayList<>();

    /** Solo para JPA. */
    protected NochePublica() {
    }

    /** Nace PROGRAMADA (dominio §11). Los controles de R18 son del servicio que la crea, en la tarea de noches. */
    public NochePublica(FranjaHoraria franja, List<EquipoAsignado> equipos) {
        this(franja, equipos, EstadoNoche.PROGRAMADA);
    }

    /**
     * Solo para los tests de este paquete: arma una noche en CHARLA o FINALIZADA mientras no existan los métodos
     * que la hacen cambiar de estado (tarea de noches). Ningún código de producción lo usa.
     * <p>
     * Recibe la FranjaHoraria ya armada, como Reserva: un inicio igual o posterior al fin falla al armarla, antes
     * de llegar acá. Un equipo repetido se rechaza acá porque el constructor es la única forma de asignar equipos.
     */
    NochePublica(FranjaHoraria franja, List<EquipoAsignado> equipos, EstadoNoche estado) {
        Objects.requireNonNull(franja, "franja");
        Objects.requireNonNull(equipos, "equipos");
        if (equipos.stream().map(EquipoAsignado::equipoId).distinct().count() != equipos.size()) {
            throw new IllegalArgumentException("Un equipo no puede estar dos veces en la misma noche: " + equipos);
        }
        this.inicio = franja.inicio();
        this.fin = franja.fin();
        this.equipos = new ArrayList<>(equipos);
        this.estado = Objects.requireNonNull(estado, "estado");
    }

    public Long getId() {
        return id;
    }

    /** Arma la FranjaHoraria con las columnas inicio y fin, como Reserva. */
    public FranjaHoraria getFranja() {
        return new FranjaHoraria(inicio, fin);
    }

    public EstadoNoche getEstado() {
        return estado;
    }

    /** Copia que no se puede modificar: los equipos cambian solo por los métodos de la entidad (R20, más adelante). */
    public List<EquipoAsignado> getEquipos() {
        return Collections.unmodifiableList(new ArrayList<>(equipos));
    }
}
