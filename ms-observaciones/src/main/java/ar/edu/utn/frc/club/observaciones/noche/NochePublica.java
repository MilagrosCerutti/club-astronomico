package ar.edu.utn.frc.club.observaciones.noche;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

import org.hibernate.annotations.ColumnDefault;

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
 * Noche pública (dominio §4: franja, estado, cupo, equipos asignados con su instructor e indicadores de clima).
 * No tiene setters.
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

    /** Se guarda y no se calcula: si cambia el parámetro, las noches ya creadas conservan su cupo (dominio §4). */
    @Column(nullable = false)
    private int cupo;

    /** Anexo C.7. Sin uso hasta R19 (tarea A.3). El default completa las filas que ya existan al agregar la columna. */
    @Column(nullable = false)
    @ColumnDefault("false")
    private boolean climaEvaluado;

    @Column(nullable = false)
    @ColumnDefault("false")
    private boolean avisoClimaNoConfirmado;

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

    /** Nace PROGRAMADA (dominio §11). Los controles de R18 son de NocheService, antes de llegar acá. */
    public NochePublica(FranjaHoraria franja, List<EquipoAsignado> equipos, int visitantesPorEquipo) {
        this(franja, equipos, visitantesPorEquipo, EstadoNoche.PROGRAMADA);
    }

    /**
     * Solo para los tests de este paquete: arma una noche en CHARLA o FINALIZADA mientras no existan los métodos
     * que la hacen cambiar de estado (tarea de noches). Ningún código de producción lo usa.
     * <p>
     * Recibe la FranjaHoraria ya armada, como Reserva: un inicio igual o posterior al fin falla al armarla, antes
     * de llegar acá. Un equipo repetido se rechaza acá porque el constructor es la única forma de asignar equipos.
     */
    NochePublica(FranjaHoraria franja, List<EquipoAsignado> equipos, int visitantesPorEquipo, EstadoNoche estado) {
        Objects.requireNonNull(franja, "franja");
        Objects.requireNonNull(equipos, "equipos");
        if (equipos.isEmpty()) {
            throw new IllegalArgumentException("Una noche necesita al menos un equipo");
        }
        if (visitantesPorEquipo <= 0) {
            throw new IllegalArgumentException("Los visitantes por equipo tienen que ser positivos: " + visitantesPorEquipo);
        }
        if (equipos.stream().map(EquipoAsignado::equipoId).distinct().count() != equipos.size()) {
            throw new IllegalArgumentException("Un equipo no puede estar dos veces en la misma noche: " + equipos);
        }
        this.inicio = franja.inicio();
        this.fin = franja.fin();
        this.equipos = new ArrayList<>(equipos);
        this.estado = Objects.requireNonNull(estado, "estado");
        this.cupo = equipos.size() * visitantesPorEquipo;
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

    public int getCupo() {
        return cupo;
    }

    public boolean isClimaEvaluado() {
        return climaEvaluado;
    }

    public boolean isAvisoClimaNoConfirmado() {
        return avisoClimaNoConfirmado;
    }

    /** Copia que no se puede modificar: los equipos cambian solo por los métodos de la entidad (R20, más adelante). */
    public List<EquipoAsignado> getEquipos() {
        return Collections.unmodifiableList(new ArrayList<>(equipos));
    }
}
