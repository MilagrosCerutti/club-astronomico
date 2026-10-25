package ar.edu.utn.frc.club.equipamiento.danio;

import java.time.Clock;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import ar.edu.utn.frc.club.equipamiento.danio.dto.DanioRegistradoDTO;
import ar.edu.utn.frc.club.equipamiento.danio.dto.RegistroDanioDTO;
import ar.edu.utn.frc.club.equipamiento.equipo.Equipo;
import ar.edu.utn.frc.club.equipamiento.equipo.EquipoService;

/** R7: registrar un daño y dejar el equipo FUERA_DE_SERVICIO, en la misma transacción. */
@Service
public class DanioService {

    private final EquipoService equipos;
    private final RegistroDanioRepository danios;
    private final Clock clock;

    public DanioService(EquipoService equipos, RegistroDanioRepository danios, Clock clock) {
        this.equipos = equipos;
        this.danios = danios;
        this.clock = clock;
    }

    /** Un instructor reporta un daño fuera de una sesión (proceso C, paso 4): sin reservaId. */
    @Transactional
    public DanioRegistradoDTO reportarPorInstructor(Long equipoId, String instructorSub, String descripcion) {
        return DanioRegistradoDTO.desde(registrar(equipoId, null, instructorSub, descripcion));
    }

    /**
     * Daño informado en un cierre (proceso C, paso 4), por /internal. Idempotente por reservaId (Anexo A.3):
     * si esa reserva ya reportó un daño, devuelve el mismo sin registrar otro. nuevo = false → 200 en vez de 201.
     */
    @Transactional
    public ResultadoDanio reportarEnCierre(Long equipoId, Long reservaId, String reportadoPor, String descripcion) {
        return danios.findByReservaId(reservaId)
                .map(existente -> new ResultadoDanio(DanioRegistradoDTO.desde(existente), false))
                .orElseGet(() -> new ResultadoDanio(
                        DanioRegistradoDTO.desde(registrar(equipoId, reservaId, reportadoPor, descripcion)), true));
    }

    /** R7: el equipo queda FUERA_DE_SERVICIO y el daño registrado, en la misma transacción. */
    private RegistroDanio registrar(Long equipoId, Long reservaId, String reportadoPor, String descripcion) {
        Equipo equipo = equipos.buscarEquipo(equipoId);
        equipo.reportarDanio();
        return danios.save(new RegistroDanio(equipo, reservaId, reportadoPor, descripcion, clock.instant()));
    }

    @Transactional(readOnly = true)
    public List<RegistroDanioDTO> listar(Long equipoId) {
        equipos.buscarEquipo(equipoId);
        return danios.findByEquipoIdOrderByFechaAscIdAsc(equipoId).stream().map(RegistroDanioDTO::desde).toList();
    }
}
