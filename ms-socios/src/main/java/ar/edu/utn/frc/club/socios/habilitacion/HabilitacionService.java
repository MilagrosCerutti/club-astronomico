package ar.edu.utn.frc.club.socios.habilitacion;

import java.time.Clock;
import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import ar.edu.utn.frc.club.socios.habilitacion.dto.HabilitacionDTO;
import ar.edu.utn.frc.club.socios.habilitacion.dto.HabilitacionPedido;
import ar.edu.utn.frc.club.socios.socio.Socio;
import ar.edu.utn.frc.club.socios.socio.SocioNoEncontradoException;
import ar.edu.utn.frc.club.socios.socio.SocioRepository;

/**
 * Habilitaciones de un socio (Anexo A.5; decisión 0023). El permiso (rol, o el sub propio) ya lo controló el
 * @PreAuthorize del controller.
 */
@Service
public class HabilitacionService {

    /** Lo que responde el POST: nueva decide entre 201 y 200 (decisión 0023, punto 7). */
    public record Resultado(HabilitacionDTO respuesta, boolean nueva) {
    }

    private final SocioRepository socios;
    private final HabilitacionRepository habilitaciones;
    private final Clock clock;

    public HabilitacionService(SocioRepository socios, HabilitacionRepository habilitaciones, Clock clock) {
        this.socios = socios;
        this.habilitaciones = habilitaciones;
        this.clock = clock;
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

    /**
     * POST /api/habilitaciones (decisión 0023, punto 7). Si alguna habilitación del socio ya incluye la pedida
     * (AVANZADA incluye a BASICA, A.2), responde 200 con la primera por id y no crea otra; si no, la guarda con la
     * fecha del Clock y responde 201. A un socio INACTIVO también se le otorga: R1 se controla al reservar.
     * El socio se lee con buscarParaActualizar (SELECT ... FOR UPDATE): dos pedidos iguales a la vez verían los dos que
     * falta y crearían dos filas; con el bloqueo, el segundo espera y encuentra la del primero. No sirve una
     * restricción única sobre (socio, tipo): no sabe que AVANZADA incluye a BASICA.
     */
    @Transactional
    public Resultado otorgar(HabilitacionPedido pedido) {
        Socio socio = socios.buscarParaActualizar(pedido.socioId())
                .orElseThrow(() -> new SocioNoEncontradoException(pedido.socioId()));

        Optional<Habilitacion> queLaIncluye = habilitaciones.findBySocioIdOrderByIdAsc(socio.getId()).stream()
                .filter(habilitacion -> habilitacion.getTipo().incluye(pedido.tipo()))
                .findFirst();
        if (queLaIncluye.isPresent()) {
            return new Resultado(HabilitacionDTO.de(queLaIncluye.get()), false);
        }
        Habilitacion nueva = habilitaciones.save(new Habilitacion(socio, pedido.tipo(), clock.instant()));
        return new Resultado(HabilitacionDTO.de(nueva), true);
    }
}
