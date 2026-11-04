package ar.edu.utn.frc.club.observaciones.cliente.socios;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/**
 * FALSA (plan 2.5; decisión 0005, punto 6): los seis socios de la sección 2.8 del plan.
 * Se mantiene junto a la real, SociosClientImpl con @Profile("!fake"), igual que FakeEquipamientoClient (decisión 0021).
 */
@Component
@Profile("fake")
public class FakeSociosClient implements SociosClient {

    private static final Logger log = LoggerFactory.getLogger(FakeSociosClient.class);

    /** Lo que ms-socios sabe de cada socio de prueba. */
    private record Socio(CategoriaSocio categoria, boolean activo, boolean cuotaAlDia, boolean suspendido,
                         TipoHabilitacion habilitacion) {
    }

    /** Plan 2.8. Instructor, comisión y visitante no son socios. */
    private static final Map<String, Socio> SOCIOS = Map.of(
            "11111111-1111-1111-1111-111111111111", new Socio(CategoriaSocio.INICIAL, true, true, false, TipoHabilitacion.BASICA),
            "22222222-2222-2222-2222-222222222222", new Socio(CategoriaSocio.PLENO, true, true, false, TipoHabilitacion.BASICA),
            "33333333-3333-3333-3333-333333333333", new Socio(CategoriaSocio.INVESTIGADOR, true, true, false, TipoHabilitacion.AVANZADA),
            "44444444-4444-4444-4444-444444444444", new Socio(CategoriaSocio.PLENO, true, false, false, TipoHabilitacion.BASICA),
            "55555555-5555-5555-5555-555555555555", new Socio(CategoriaSocio.PLENO, true, true, true, TipoHabilitacion.BASICA),
            "aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa", new Socio(CategoriaSocio.PLENO, false, true, false, TipoHabilitacion.BASICA));

    /** Cupo semanal por categoría: los valores de socios.cupo.* de ms-socios (Anexo A.7). */
    private static final Map<CategoriaSocio, Integer> CUPOS = Map.of(
            CategoriaSocio.INICIAL, 1, CategoriaSocio.PLENO, 2, CategoriaSocio.INVESTIGADOR, 4);

    /** Plan 2.8: la suspensión de socio.suspendido dura 30 días desde ahora. */
    private static final Duration SUSPENSION = Duration.ofDays(30);

    private final Clock reloj;

    public FakeSociosClient(Clock reloj) {
        this.reloj = reloj;
    }

    @Override
    public Elegibilidad consultarElegibilidad(String socioId, TipoHabilitacion habilitacion) {
        Socio socio = buscar(socioId);
        Instant suspendidoHasta = socio.suspendido() ? reloj.instant().plus(SUSPENSION) : null;
        // A.3: sin habilitación pedida, habilitado. A.2: AVANZADA incluye a BASICA.
        boolean habilitado = habilitacion == null
                || socio.habilitacion() == TipoHabilitacion.AVANZADA
                || socio.habilitacion() == habilitacion;
        return new Elegibilidad(socioId, socio.activo(), socio.cuotaAlDia(), suspendidoHasta, habilitado,
                socio.categoria(), CUPOS.get(socio.categoria()));
    }

    @Override
    public void registrarInasistencia(String socioId, Long reservaId, Instant fecha, MotivoInasistencia motivo) {
        buscar(socioId);
        log.info("[fake] Inasistencia del socio {} por la reserva {} ({}, {})", socioId, reservaId, fecha, motivo);
    }

    /** Como el 404 de los dos endpoints de ms-socios (Anexo A.3). */
    private static Socio buscar(String socioId) {
        Socio socio = socioId == null ? null : SOCIOS.get(socioId);
        if (socio == null) {
            throw new SocioNoEncontradoException(socioId);
        }
        return socio;
    }
}
