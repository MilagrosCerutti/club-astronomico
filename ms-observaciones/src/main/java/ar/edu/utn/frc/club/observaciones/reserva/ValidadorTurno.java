package ar.edu.utn.frc.club.observaciones.reserva;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

import org.springframework.stereotype.Component;

import ar.edu.utn.frc.club.commons.error.ReglaNegocioException;
import ar.edu.utn.frc.club.commons.tiempo.FranjaHoraria;

/**
 * R13: anticipación y duración del turno, el primer control del proceso A (Anexo C.2). Está aparte de
 * ReservaService porque lo usan crear y modificar, y así se prueba con un reloj fijo, sin mocks.
 */
@Component
public class ValidadorTurno {

    private static final String REGLA = "R13";
    private static final String ANTICIPACION = "R13_ANTICIPACION";
    private static final String DURACION = "R13_DURACION";

    private final Clock reloj;
    private final ReservasProperties parametros;

    public ValidadorTurno(Clock reloj, ReservasProperties parametros) {
        this.reloj = reloj;
        this.parametros = parametros;
    }

    /** Primero la anticipación y después la duración: si fallan las dos, el error es el de la anticipación. */
    public void validar(FranjaHoraria franja) {
        validarAnticipacion(franja.inicio());
        validarDuracion(franja.duracion());
    }

    /**
     * R13 y Anexo C.1: para modificar, el inicio actual también tiene que estar a 2 h o más. El código es de R15,
     * haya empezado o no el turno (decisión 0013, punto 6).
     */
    public void validarPlazoParaModificar(Instant inicioActual) {
        int minHoras = parametros.anticipacion().minHoras();
        if (Duration.between(reloj.instant(), inicioActual).compareTo(Duration.ofHours(minHoras)) < 0) {
            throw new ReglaNegocioException("R15", "R15_FUERA_DE_PLAZO",
                    "Una reserva se puede modificar hasta " + minHoras + " horas antes de que empiece");
        }
    }

    /** R15: se cancela solo antes de que empiece. En el inicio exacto ya no (decisión 0014, punto 7). */
    public void validarPlazoParaCancelar(Instant inicio) {
        if (!reloj.instant().isBefore(inicio)) {
            throw new ReglaNegocioException("R15", "R15_FUERA_DE_PLAZO",
                    "Una reserva se puede cancelar solo antes de que empiece");
        }
    }

    /** R15: "menos de 3 h", estricto: a 3 h exactas no es tardía (decisión 0014, punto 8). */
    public boolean esCancelacionTardia(Instant inicio) {
        Duration anticipacion = Duration.between(reloj.instant(), inicio);
        return anticipacion.compareTo(Duration.ofHours(parametros.cancelacionTardiaHoras())) < 0;
    }

    /** Límites inclusivos (dominio §5: "en 2 h pasa"). Un inicio en el pasado da una anticipación negativa. */
    private void validarAnticipacion(Instant inicio) {
        Duration anticipacion = Duration.between(reloj.instant(), inicio);
        int minHoras = parametros.anticipacion().minHoras();
        int maxDias = parametros.anticipacion().maxDias();
        if (anticipacion.compareTo(Duration.ofHours(minHoras)) < 0
                || anticipacion.compareTo(Duration.ofDays(maxDias)) > 0) {
            throw new ReglaNegocioException(REGLA, ANTICIPACION, "El turno tiene que empezar con entre "
                    + minHoras + " horas y " + maxDias + " días de anticipación");
        }
    }

    /** El múltiplo se calcula último: en nanosegundos, una duración sin límite podría desbordar toNanos(). */
    private void validarDuracion(Duration duracion) {
        int minMinutos = parametros.turno().minMinutos();
        int maxHoras = parametros.turno().maxHoras();
        int multiploMinutos = parametros.turno().multiploMinutos();
        if (duracion.compareTo(Duration.ofMinutes(minMinutos)) < 0
                || duracion.compareTo(Duration.ofHours(maxHoras)) > 0
                || duracion.toNanos() % Duration.ofMinutes(multiploMinutos).toNanos() != 0) {
            throw new ReglaNegocioException(REGLA, DURACION, "El turno tiene que durar entre " + minMinutos
                    + " minutos y " + maxHoras + " horas, en múltiplos de " + multiploMinutos + " minutos");
        }
    }
}
