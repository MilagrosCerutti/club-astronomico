package ar.edu.utn.frc.club.observaciones.noche;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

import org.hibernate.annotations.ColumnDefault;

import ar.edu.utn.frc.club.commons.error.ConflictoException;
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

    private static final String TRANSICION_INVALIDA = "TRANSICION_INVALIDA";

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

    /** Se marca al aplicar R19 (Anexo C.7). El default completa las filas que ya existan al agregar la columna. */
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

    /**
     * Nace PROGRAMADA (dominio §11). Los controles de R18 son de NocheService, antes de llegar acá.
     * <p>
     * Recibe la FranjaHoraria ya armada, como Reserva: un inicio igual o posterior al fin falla al armarla, antes
     * de llegar acá. Un equipo repetido se rechaza acá porque el constructor es la única forma de asignar equipos.
     */
    public NochePublica(FranjaHoraria franja, List<EquipoAsignado> equipos, int visitantesPorEquipo) {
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
        this.estado = EstadoNoche.PROGRAMADA;
        this.cupo = equipos.size() * visitantesPorEquipo;
    }

    /**
     * Proceso D, paso 4, y R19. Solo desde PROGRAMADA. No mira la hora, porque R19 y R20 no la necesitan: el límite
     * "antes de que empiece" del pase manual lo controla NocheService. No marca climaEvaluado: nadie evaluó el clima.
     */
    public void pasarACharla() {
        exigirProgramada("pasar a CHARLA");
        estado = EstadoNoche.CHARLA;
    }

    /** Proceso D, paso 6. Desde PROGRAMADA o CHARLA (decisión 0024, punto 10). */
    public void finalizar() {
        if (estado == EstadoNoche.FINALIZADA) {
            throw transicionInvalida("finalizar");
        }
        estado = EstadoNoche.FINALIZADA;
    }

    /**
     * R20. Si es el último equipo, queda registrado en la noche, que pasa a CHARLA sin bajar el cupo (Anexo C.7). Si no,
     * sale y el cupo baja lo que ese equipo aportó al crear la noche, aunque el parámetro haya cambiado (decisión 0024,
     * punto 10). Si el equipo no está en la noche, no hace nada.
     */
    public void quitarEquipo(Long equipoId) {
        Objects.requireNonNull(equipoId, "equipoId");
        exigirProgramada("quitar un equipo");
        if (equipos.stream().noneMatch(equipo -> equipo.equipoId().equals(equipoId))) {
            return;
        }
        if (equipos.size() == 1) {
            pasarACharla();
            return;
        }
        cupo -= cupo / equipos.size();
        equipos.removeIf(equipo -> equipo.equipoId().equals(equipoId));
    }

    /** R19, el clima cumple (0027-noches-r19-r20.md, punto 6): sigue PROGRAMADA y no se vuelve a evaluar. */
    public void registrarClimaFavorable() {
        exigirProgramada("registrar el clima");
        climaEvaluado = true;
    }

    /** R19, el clima no cumple (0027-noches-r19-r20.md, punto 6, y Anexo C.7): pasa a CHARLA y queda evaluada. */
    public void registrarClimaDesfavorable() {
        pasarACharla();
        climaEvaluado = true;
    }

    /**
     * R19 sin datos (0027-noches-r19-r20.md, punto 6): el aviso salió una vez y no se repite. climaEvaluado no se marca,
     * porque se reintenta en cada pasada.
     */
    public void registrarAvisoClimaNoConfirmado() {
        exigirProgramada("registrar el aviso de clima");
        avisoClimaNoConfirmado = true;
    }

    private void exigirProgramada(String operacion) {
        if (estado != EstadoNoche.PROGRAMADA) {
            throw transicionInvalida(operacion);
        }
    }

    /** 409 con ProblemDetail, con el mismo armado que la reserva: lo responde el manejador global de commons. */
    private ConflictoException transicionInvalida(String operacion) {
        return new ConflictoException(TRANSICION_INVALIDA, "No se puede " + operacion + ": la noche está " + estado);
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

    /** Copia que no se puede modificar: los equipos cambian solo por los métodos de la entidad (quitarEquipo, R20). */
    public List<EquipoAsignado> getEquipos() {
        return Collections.unmodifiableList(new ArrayList<>(equipos));
    }
}
