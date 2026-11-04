package ar.edu.utn.frc.club.socios.suspension;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import ar.edu.utn.frc.club.commons.tiempo.FranjaHoraria;
import ar.edu.utn.frc.club.socios.socio.Socio;
import ar.edu.utn.frc.club.socios.socio.SocioNoEncontradoException;
import ar.edu.utn.frc.club.socios.socio.SocioRepository;
import ar.edu.utn.frc.club.socios.suspension.dto.SuspensionDTO;
import ar.edu.utn.frc.club.socios.suspension.dto.SuspensionPedido;

/**
 * Suspensiones de un socio (Anexo A.5; decisión 0023). El permiso (rol, o el sub propio) ya lo controló el
 * @PreAuthorize del controller. Sin bloqueo del socio: ni R4 ni la elegibilidad cambian una suspensión que ya existe.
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
     * Ordenadas por id (decisión 0023, punto 4), con vigente calculado con un solo "ahora" para todo el pedido. Un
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

    /**
     * Suspensión manual de COMISION (decisión 0023, punto 4). desde >= hasta ya lo rechaza SuspensionPedido antes del
     * @PreAuthorize (400 antes que 403). La franja igual se arma acá, antes de buscar al socio, como red de seguridad si
     * alguien llama al servicio sin pasar por el controller: FranjaHoraria responde 400, y el 400 va antes que el 404
     * (0023, punto 9).
     */
    @Transactional
    public SuspensionDTO suspender(String socioId, SuspensionPedido pedido) {
        FranjaHoraria franja = new FranjaHoraria(pedido.desde(), pedido.hasta());
        Socio socio = socios.findById(socioId).orElseThrow(() -> new SocioNoEncontradoException(socioId));
        Suspension guardada = suspensiones.save(new Suspension(socio, franja.inicio(), franja.fin()));
        return SuspensionDTO.de(guardada, clock.instant());
    }

    /**
     * DELETE (decisión 0023, punto 6): primero el socio y después su suspensión, cada uno con su 404. Hibernate guarda
     * el cambio al confirmar, sin save(): la suspensión leída está administrada. Dos DELETE a la vez: gana el último,
     * con unos milisegundos de diferencia en levantadaEn.
     */
    @Transactional
    public void levantar(String socioId, Long suspensionId) {
        if (!socios.existsById(socioId)) {
            throw new SocioNoEncontradoException(socioId);
        }
        suspensiones.findByIdAndSocioId(suspensionId, socioId)
                .orElseThrow(() -> new SuspensionNoEncontradaException(socioId, suspensionId))
                .levantar(clock.instant());
    }
}
