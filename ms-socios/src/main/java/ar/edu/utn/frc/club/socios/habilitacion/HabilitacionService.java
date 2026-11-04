package ar.edu.utn.frc.club.socios.habilitacion;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import ar.edu.utn.frc.club.socios.habilitacion.dto.HabilitacionDTO;
import ar.edu.utn.frc.club.socios.socio.SocioNoEncontradoException;
import ar.edu.utn.frc.club.socios.socio.SocioRepository;

/**
 * Habilitaciones de un socio (Anexo A.5; decisión 0023). El permiso (rol, o el sub propio) ya lo controló el
 * @PreAuthorize del controller.
 */
@Service
public class HabilitacionService {

    private final SocioRepository socios;
    private final HabilitacionRepository habilitaciones;

    public HabilitacionService(SocioRepository socios, HabilitacionRepository habilitaciones) {
        this.socios = socios;
        this.habilitaciones = habilitaciones;
    }

    /**
     * Ordenadas por id (decisión 0023, punto 4). Un socio que no existe es 404, aunque no tuviera habilitaciones: sin
     * la pregunta, respondería una lista vacía.
     */
    @Transactional(readOnly = true)
    public List<HabilitacionDTO> listarDe(String socioId) {
        if (!socios.existsById(socioId)) {
            throw new SocioNoEncontradoException(socioId);
        }
        return habilitaciones.findBySocioIdOrderByIdAsc(socioId).stream().map(HabilitacionDTO::de).toList();
    }
}
