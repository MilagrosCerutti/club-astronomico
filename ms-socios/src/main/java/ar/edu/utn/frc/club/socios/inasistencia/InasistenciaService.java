package ar.edu.utn.frc.club.socios.inasistencia;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import ar.edu.utn.frc.club.commons.error.RecursoNoEncontradoException;
import ar.edu.utn.frc.club.socios.inasistencia.dto.InasistenciaDTO;
import ar.edu.utn.frc.club.socios.inasistencia.dto.InasistenciaPedido;
import ar.edu.utn.frc.club.socios.inasistencia.dto.InasistenciaRespuestaDTO;
import ar.edu.utn.frc.club.socios.socio.Socio;
import ar.edu.utn.frc.club.socios.socio.SocioNoEncontradoException;
import ar.edu.utn.frc.club.socios.socio.SocioRepository;
import ar.edu.utn.frc.club.socios.suspension.Suspension;
import ar.edu.utn.frc.club.socios.suspension.SuspensionProperties;
import ar.edu.utn.frc.club.socios.suspension.SuspensionRepository;
import ar.edu.utn.frc.club.socios.suspension.VigenciaSuspensiones;

/**
 * Registra una inasistencia y aplica R4 (decisiones 0012 y 0016; contrato de socios). Idempotente por reservaId.
 * No es @Transactional a propósito (documento 05, 4.3): si choca con la restricción única, esa transacción queda
 * inválida, y la búsqueda de la inasistencia guardada tiene que ir en otra. Por eso cada intento abre la suya con un
 * TransactionTemplate.
 */
@Service
public class InasistenciaService {

    static final String SOCIO_NO_ENCONTRADO = "SOCIO_NO_ENCONTRADO";

    private static final Logger log = LoggerFactory.getLogger(InasistenciaService.class);

    /** Lo que responde el endpoint: nueva decide entre 201 y 200 (A.3). */
    public record Resultado(InasistenciaRespuestaDTO respuesta, boolean nueva) {
    }

    private final SocioRepository socios;
    private final InasistenciaRepository inasistencias;
    private final SuspensionRepository suspensiones;
    private final VigenciaSuspensiones vigencia;
    private final InasistenciasProperties parametros;
    private final SuspensionProperties suspension;
    private final Clock clock;
    private final TransactionTemplate transacciones;
    private final TransactionTemplate lecturas;

    public InasistenciaService(SocioRepository socios, InasistenciaRepository inasistencias,
                               SuspensionRepository suspensiones, VigenciaSuspensiones vigencia,
                               InasistenciasProperties parametros, SuspensionProperties suspension, Clock clock,
                               PlatformTransactionManager administrador) {
        this.socios = socios;
        this.inasistencias = inasistencias;
        this.suspensiones = suspensiones;
        this.vigencia = vigencia;
        this.parametros = parametros;
        this.suspension = suspension;
        this.clock = clock;
        this.transacciones = new TransactionTemplate(administrador);
        this.lecturas = new TransactionTemplate(administrador);
        this.lecturas.setReadOnly(true);
    }

    /**
     * Un solo "ahora" para todo el pedido. Si la restricción única salta (la misma reservaId llegó a la vez con otro
     * sub), se busca la guardada en otra transacción y se responde como una repetición. Si no está, el choque no era
     * por la reservaId y se deja pasar.
     */
    public Resultado registrar(String sub, InasistenciaPedido pedido) {
        Instant ahora = clock.instant();
        try {
            return transacciones.execute(estado -> registrarEnTransaccion(sub, pedido, ahora));
        } catch (DataIntegrityViolationException choque) {
            return lecturas.execute(estado -> inasistencias.findByReservaId(pedido.reservaId())
                            .map(guardada -> repeticion(sub, guardada, ahora)))
                    .orElseThrow(() -> choque);
        }
    }

    /**
     * GET /api/socios/{id}/inasistencias (decisión 0023, punto 4): ordenadas por id. Usa la transacción de solo lectura
     * que ya tiene la clase, en lugar de @Transactional, para que InasistenciaService siga sin proxy (ver arriba). Un
     * socio que no existe es 404, aunque no tuviera inasistencias: sin la pregunta, respondería una lista vacía.
     */
    public List<InasistenciaDTO> listarDe(String socioId) {
        return lecturas.execute(estado -> {
            if (!socios.existsById(socioId)) {
                throw new SocioNoEncontradoException(socioId);
            }
            return inasistencias.findBySocioIdOrderByIdAsc(socioId).stream().map(InasistenciaDTO::de).toList();
        });
    }

    /**
     * Primero el bloqueo del socio (404 antes de mirar la reservaId, como pide el contrato), después la idempotencia
     * y por último R4. saveAndFlush hace que un choque con la restricción salga acá, antes de crear la suspensión.
     */
    private Resultado registrarEnTransaccion(String sub, InasistenciaPedido pedido, Instant ahora) {
        Socio socio = socios.buscarParaActualizar(sub).orElseThrow(() ->
                new RecursoNoEncontradoException(SOCIO_NO_ENCONTRADO, "No existe el socio " + sub));

        Optional<Inasistencia> guardada = inasistencias.findByReservaId(pedido.reservaId());
        if (guardada.isPresent()) {
            return repeticion(sub, guardada.get(), ahora);
        }

        List<Inasistencia> enVentana = inasistencias.findBySocioId(sub).stream()
                .filter(previa -> previa.cuentaEnVentanaDe(pedido.fecha(), parametros.ventanaDias()))
                .toList();
        int cuenta = enVentana.size() + 1;
        Inasistencia nueva = inasistencias.saveAndFlush(
                new Inasistencia(socio, pedido.reservaId(), pedido.fecha(), pedido.motivo(), cuenta));

        // Decisión 0016, punto 2: con el límite o más se suspende y se consumen todas las que contó, incluida la nueva
        if (cuenta >= parametros.limite()) {
            Suspension generada = suspensiones.save(
                    Suspension.porInasistencias(socio, pedido.fecha(), ahora, suspension.dias()));
            enVentana.forEach(previa -> previa.consumirPor(generada));
            nueva.consumirPor(generada);
        }
        return new Resultado(InasistenciaRespuestaDTO.de(cuenta, vigencia.suspendidoHasta(sub, ahora)), true);
    }

    /**
     * Contrato, idempotencia: el número guardado y la vigencia calculada ahora, del socio de la inasistencia guardada.
     * Si llegó con otro sub es un error de quien llama: no se corrige, pero queda en el log.
     */
    private Resultado repeticion(String sub, Inasistencia guardada, Instant ahora) {
        String socioGuardado = guardada.getSocio().getId();
        if (!socioGuardado.equals(sub)) {
            log.warn("La reserva {} ya tiene una inasistencia del socio {}; llegó otra vez para el socio {}",
                    guardada.getReservaId(), socioGuardado, sub);
        }
        return new Resultado(InasistenciaRespuestaDTO.de(guardada.getInasistenciasEnVentana(),
                vigencia.suspendidoHasta(socioGuardado, ahora)), false);
    }
}
