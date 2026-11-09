package ar.edu.utn.frc.club.observaciones.noche;

import java.time.Clock;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import ar.edu.utn.frc.club.commons.error.ConflictoException;
import ar.edu.utn.frc.club.commons.error.RecursoNoEncontradoException;
import ar.edu.utn.frc.club.commons.error.ReglaNegocioException;
import ar.edu.utn.frc.club.observaciones.aviso.AvisoService;
import ar.edu.utn.frc.club.observaciones.noche.dto.InscripcionDTO;

/**
 * Inscripciones y lista de espera (proceso D, pasos 2 y 3, y R18). Clase aparte de NochePublicaService, que es un
 * contrato que usan D y B (decisión 0024, punto 1).
 * <p>
 * No inyecta ningún cliente, y tiene que seguir así: mientras dura la transacción la noche está bloqueada, y una
 * llamada remota haría esperar a todos los pedidos de esa noche (decisión 0026, punto 1 y "Costos").
 */
@Service
public class InscripcionService {

    private static final String REGLA = "R18";
    private static final String NOCHE_INICIADA = "R18_NOCHE_INICIADA";
    private static final String NOCHE_NO_ENCONTRADA = "NOCHE_NO_ENCONTRADA";
    private static final String INSCRIPCION_DUPLICADA = "INSCRIPCION_DUPLICADA";

    private final InscripcionRepository inscripciones;
    private final NochePublicaRepository noches;
    private final AvisoService avisos;
    private final Clock reloj;

    public InscripcionService(InscripcionRepository inscripciones, NochePublicaRepository noches, AvisoService avisos,
                              Clock reloj) {
        this.inscripciones = inscripciones;
        this.noches = noches;
        this.avisos = avisos;
        this.reloj = reloj;
    }

    /**
     * Proceso D, paso 2, en el orden de la decisión 0026, punto 4. Primero el bloqueo: todo lo que se lee después ya
     * incluye lo que guardó el pedido anterior. Se guarda antes de avisar, para que el log pueda llevar el id; la
     * entidad queda administrada y el aviso se escribe al confirmar (decisión 0026, punto 8).
     */
    @Transactional
    public InscripcionDTO inscribir(Long nocheId, String visitanteSub) {
        NochePublica noche = buscarBloqueada(nocheId);
        controlarQueNoEmpezo(noche);
        if (inscripciones.existsByNocheIdAndVisitanteSubAndEstadoNot(nocheId, visitanteSub, EstadoInscripcion.CANCELADA)) {
            throw new ConflictoException(INSCRIPCION_DUPLICADA, "Ya tenés una inscripción en la noche " + nocheId);
        }

        int orden = inscripciones.ultimoOrden(nocheId) + 1;
        boolean hayLugar = inscripciones.countByNocheIdAndEstado(nocheId, EstadoInscripcion.CONFIRMADA) < noche.getCupo();
        Inscripcion guardada = inscripciones.save(hayLugar
                ? Inscripcion.confirmada(nocheId, visitanteSub, orden)
                : Inscripcion.enEspera(nocheId, visitanteSub, orden));

        avisos.avisarVisitante(guardada, hayLugar
                ? "Tu inscripción quedó confirmada"
                : "No hay lugar: quedaste en la lista de espera con el número " + orden);
        return InscripcionDTO.desde(guardada);
    }

    private NochePublica buscarBloqueada(Long nocheId) {
        return noches.buscarBloqueada(nocheId).orElseThrow(
                () -> new RecursoNoEncontradoException(NOCHE_NO_ENCONTRADA, "No existe la noche " + nocheId));
    }

    /** R18 y decisión 0026, punto 6: a la hora exacta del inicio ya empezó, y una FINALIZADA siempre se rechaza. */
    private void controlarQueNoEmpezo(NochePublica noche) {
        if (noche.getEstado() == EstadoNoche.FINALIZADA || !reloj.instant().isBefore(noche.getFranja().inicio())) {
            throw new ReglaNegocioException(REGLA, NOCHE_INICIADA, "La noche ya empezó: no se puede inscribir ni cancelar");
        }
    }
}
