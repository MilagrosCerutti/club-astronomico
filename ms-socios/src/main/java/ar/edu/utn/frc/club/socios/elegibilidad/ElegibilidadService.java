package ar.edu.utn.frc.club.socios.elegibilidad;

import java.time.Clock;
import java.time.Instant;
import java.util.Comparator;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import ar.edu.utn.frc.club.commons.error.RecursoNoEncontradoException;
import ar.edu.utn.frc.club.socios.elegibilidad.dto.ElegibilidadDTO;
import ar.edu.utn.frc.club.socios.habilitacion.HabilitacionRepository;
import ar.edu.utn.frc.club.socios.habilitacion.TipoHabilitacion;
import ar.edu.utn.frc.club.socios.socio.CupoProperties;
import ar.edu.utn.frc.club.socios.socio.Socio;
import ar.edu.utn.frc.club.socios.socio.SocioRepository;
import ar.edu.utn.frc.club.socios.suspension.Suspension;
import ar.edu.utn.frc.club.socios.suspension.SuspensionRepository;

/**
 * Elegibilidad de un socio (Anexo A.3; contrato de socios). Informa los datos y no decide: R1, R3 y el
 * cupo de R2 los aplica ms-observaciones. Las reglas están en las entidades (Socio.estaActivo,
 * TipoHabilitacion.incluye, Suspension.estaVigente); acá se buscan y se arma la respuesta.
 * El permiso (rol o sub propio) ya lo controló el @PreAuthorize del controller, antes de llegar acá.
 */
@Service
public class ElegibilidadService {

    static final String SOCIO_NO_ENCONTRADO = "SOCIO_NO_ENCONTRADO";

    private final SocioRepository socios;
    private final HabilitacionRepository habilitaciones;
    private final SuspensionRepository suspensiones;
    private final CupoProperties cupos;
    private final Clock clock;

    public ElegibilidadService(SocioRepository socios, HabilitacionRepository habilitaciones,
                               SuspensionRepository suspensiones, CupoProperties cupos, Clock clock) {
        this.socios = socios;
        this.habilitaciones = habilitaciones;
        this.suspensiones = suspensiones;
        this.cupos = cupos;
        this.clock = clock;
    }

    /**
     * habilitacion es opcional (null si no vino el parámetro). Un socio INACTIVO responde con activo false;
     * el 404 SOCIO_NO_ENCONTRADO es solo para un sub que no es socio.
     */
    @Transactional(readOnly = true)
    public ElegibilidadDTO consultar(String sub, TipoHabilitacion habilitacion) {
        Socio socio = socios.findById(sub).orElseThrow(() ->
                new RecursoNoEncontradoException(SOCIO_NO_ENCONTRADO, "No existe el socio " + sub));
        return new ElegibilidadDTO(socio.getId(), socio.estaActivo(), socio.isCuotaAlDia(), suspendidoHasta(sub),
                habilitado(sub, habilitacion), socio.getCategoria(), cupos.cupoDe(socio.getCategoria()));
    }

    /** Decisión 0012, punto 5: el fin más lejano entre las suspensiones vigentes ahora, o null si no hay ninguna. */
    private Instant suspendidoHasta(String sub) {
        Instant ahora = clock.instant();
        return suspensiones.findBySocioId(sub).stream()
                .filter(suspension -> suspension.estaVigente(ahora))
                .map(Suspension::getHasta)
                .max(Comparator.naturalOrder())
                .orElse(null);
    }

    /** A.3: sin habilitación pedida, true (no se consulta la base). Si no, alguna del socio tiene que incluirla (A.2). */
    private boolean habilitado(String sub, TipoHabilitacion pedida) {
        if (pedida == null) {
            return true;
        }
        return habilitaciones.findBySocioId(sub).stream()
                .anyMatch(habilitacion -> habilitacion.getTipo().incluye(pedida));
    }
}
