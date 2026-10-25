package ar.edu.utn.frc.club.observaciones.cliente.equipamiento;

import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import ar.edu.utn.frc.club.commons.error.RecursoNoEncontradoException;
import ar.edu.utn.frc.club.observaciones.cliente.socios.TipoHabilitacion;

/**
 * FALSA (plan 2.5; decisión 0005, punto 6): los cinco equipos de la sección 2.8 del plan, todos operativos
 * y sin horas de uso. Se borra cuando B escriba la real con @Profile("!fake").
 */
@Component
@Profile("fake")
public class FakeEquipamientoClient implements EquipamientoClient {

    private static final Logger log = LoggerFactory.getLogger(FakeEquipamientoClient.class);

    /** Plan 2.8, ordenados por id. horasUso = 0 porque 2.8 no lo da. */
    private static final List<Equipo> EQUIPOS = List.of(
            new Equipo(1L, "Telescopio principal 300 mm", TipoEquipo.TELESCOPIO, EstadoEquipo.OPERATIVO,
                    Aptitud.AMBAS, TipoHabilitacion.AVANZADA, 25.0, 0.0, 40.0),
            new Equipo(2L, "Refractor 80 mm", TipoEquipo.TELESCOPIO, EstadoEquipo.OPERATIVO,
                    Aptitud.PLANETARIA, TipoHabilitacion.BASICA, 30.0, 0.0, 60.0),
            new Equipo(3L, "Dobson 200 mm A", TipoEquipo.TELESCOPIO, EstadoEquipo.OPERATIVO,
                    Aptitud.CIELO_PROFUNDO, TipoHabilitacion.BASICA, 20.0, 0.0, 40.0),
            new Equipo(4L, "Dobson 200 mm B", TipoEquipo.TELESCOPIO, EstadoEquipo.OPERATIVO,
                    Aptitud.CIELO_PROFUNDO, TipoHabilitacion.BASICA, 20.0, 0.0, 40.0),
            new Equipo(5L, "Cámara de astrofotografía (montada en su telescopio)", TipoEquipo.CAMARA,
                    EstadoEquipo.OPERATIVO, Aptitud.CIELO_PROFUNDO, TipoHabilitacion.AVANZADA, 20.0, 0.0, 80.0));

    @Override
    public Equipo obtenerEquipo(Long id) {
        return EQUIPOS.stream()
                .filter(e -> e.id().equals(id))
                .findFirst()
                .orElseThrow(() -> new RecursoNoEncontradoException("EQUIPO_NO_ENCONTRADO", "No existe el equipo " + id));
    }

    /**
     * Como GET /internal/equipos?tipo=&aptitud=&estado=OPERATIVO (A.3): PLANETARIA o CIELO_PROFUNDO también
     * devuelven los AMBAS; un parámetro null no filtra (en el endpoint son opcionales).
     */
    @Override
    public List<Equipo> buscarOperativos(TipoEquipo tipo, Aptitud aptitud) {
        return EQUIPOS.stream()
                .filter(e -> e.estado() == EstadoEquipo.OPERATIVO)
                .filter(e -> tipo == null || e.tipo() == tipo)
                .filter(e -> aptitud == null || e.aptitud() == aptitud
                        || (aptitud != Aptitud.AMBAS && e.aptitud() == Aptitud.AMBAS))
                .toList();
    }

    @Override
    public void registrarHoras(Long equipoId, Long reservaId, double horas) {
        log.info("[fake] {} h de uso del equipo {} por la reserva {}", horas, equipoId, reservaId);
    }

    @Override
    public void reportarDanio(Long equipoId, Long reservaId, String reportadoPor, String descripcion) {
        log.info("[fake] Daño del equipo {} en la reserva {}, reportado por {}: {}", equipoId, reservaId,
                reportadoPor, descripcion);
    }
}
