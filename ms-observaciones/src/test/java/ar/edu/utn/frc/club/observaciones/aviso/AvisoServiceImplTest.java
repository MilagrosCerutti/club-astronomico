package ar.edu.utn.frc.club.observaciones.aviso;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

import ar.edu.utn.frc.club.observaciones.noche.Inscripcion;
import ar.edu.utn.frc.club.observaciones.reserva.Reserva;

/**
 * Dominio §4: avisar = guardar el aviso en la reserva o en la inscripción y registrarlo en el log.
 * Reloj fijo (CLAUDE.md, regla 8); OutputCaptureExtension captura la consola para revisar el log.
 */
@ExtendWith(OutputCaptureExtension.class)
class AvisoServiceImplTest {

    private static final Instant AHORA = Instant.parse("2026-11-10T21:00:00Z");

    private final AvisoServiceImpl avisos = new AvisoServiceImpl(Clock.fixed(AHORA, ZoneOffset.UTC));

    @Test
    void avisarSocioDejaElMensajeYLaFechaDelRelojEnLaReserva() {
        Reserva reserva = new Reserva();

        avisos.avisarSocio(reserva, "Tu reserva quedó confirmada");

        assertThat(reserva.getUltimoAviso()).isEqualTo(new Aviso("Tu reserva quedó confirmada", AHORA));
    }

    @Test
    void unSegundoAvisoReemplazaAlPrimero() {
        Reserva reserva = new Reserva();

        avisos.avisarSocio(reserva, "Tu reserva quedó confirmada");
        avisos.avisarSocio(reserva, "El pronóstico es desfavorable");

        assertThat(reserva.getUltimoAviso().mensaje()).isEqualTo("El pronóstico es desfavorable");
    }

    @Test
    void avisarVisitanteDejaElMensajeYLaFechaDelRelojEnLaInscripcion() {
        Inscripcion inscripcion = new Inscripcion();

        avisos.avisarVisitante(inscripcion, "Pasaste de la lista de espera a confirmada");

        assertThat(inscripcion.getUltimoAviso())
                .isEqualTo(new Aviso("Pasaste de la lista de espera a confirmada", AHORA));
    }

    @Test
    void elAvisoAlSocioQuedaEnElLog(CapturedOutput salida) {
        avisos.avisarSocio(new Reserva(), "Tu reserva quedó confirmada");

        assertThat(salida).contains("Aviso al socio: Tu reserva quedó confirmada");
    }

    @Test
    void elAvisoAlVisitanteQuedaEnElLog(CapturedOutput salida) {
        avisos.avisarVisitante(new Inscripcion(), "Pasaste de la lista de espera a confirmada");

        assertThat(salida).contains("Aviso al visitante: Pasaste de la lista de espera a confirmada");
    }

    /** Nadie puede borrar el último aviso pasando null. */
    @Test
    void registrarAvisoRechazaNull() {
        assertThatNullPointerException().isThrownBy(() -> new Reserva().registrarAviso(null));
        assertThatNullPointerException().isThrownBy(() -> new Inscripcion().registrarAviso(null));
    }
}
