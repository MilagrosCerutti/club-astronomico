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
        Equipo equipo = equipos.buscarEquipo(equipoId);
        equipo.reportarDanio();
        RegistroDanio danio = danios.save(new RegistroDanio(equipo, null, instructorSub, descripcion, clock.instant()));
        return DanioRegistradoDTO.desde(danio);
    }

    @Transactional(readOnly = true)
    public List<RegistroDanioDTO> listar(Long equipoId) {
        equipos.buscarEquipo(equipoId);
        return danios.findByEquipoIdOrderByFechaAscIdAsc(equipoId).stream().map(RegistroDanioDTO::desde).toList();
    }
}
