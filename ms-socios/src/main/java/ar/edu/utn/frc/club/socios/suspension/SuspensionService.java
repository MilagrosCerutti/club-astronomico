package ar.edu.utn.frc.club.socios.suspension;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import ar.edu.utn.frc.club.socios.socio.SocioNoEncontradoException;
import ar.edu.utn.frc.club.socios.socio.SocioRepository;
import ar.edu.utn.frc.club.socios.suspension.dto.SuspensionDTO;

/**
 * Suspensiones de un socio (Anexo A.5; decisión 0022). El permiso (rol, o el sub propio) ya lo controló el
 * @PreAuthorize del controller.
 */
@Service
public class SuspensionService {

    private final SocioRepository socios;
    private final SuspensionRepository suspensiones;
    private final Clock clock;

    public SuspensionService(SocioRepository socios, SuspensionRepository suspensiones, Clock clock) {
        this.socios = socios;
        this.suspensiones = suspensiones;
        this.clock = clock;
    }

    /**
     * Ordenadas por id (decisión 0022, punto 4), con vigente calculado con un solo "ahora" para todo el pedido. Un
     * socio que no existe es 404, aunque no tuviera suspensiones: sin la pregunta, respondería una lista vacía.
     */
    @Transactional(readOnly = true)
    public List<SuspensionDTO> listarDe(String socioId) {
        if (!socios.existsById(socioId)) {
            throw new SocioNoEncontradoException(socioId);
        }
        Instant ahora = clock.instant();
        return suspensiones.findBySocioIdOrderByIdAsc(socioId).stream()
                .map(suspension -> SuspensionDTO.de(suspension, ahora))
                .toList();
    }
}
