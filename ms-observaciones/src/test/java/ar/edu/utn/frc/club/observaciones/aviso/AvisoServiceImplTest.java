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
import org.springframework.test.util.ReflectionTestUtils;

import ar.edu.utn.frc.club.commons.tiempo.FranjaHoraria;
import ar.edu.utn.frc.club.observaciones.cliente.socios.CategoriaSocio;
import ar.edu.utn.frc.club.observaciones.noche.Inscripcion;
import ar.edu.utn.frc.club.observaciones.reserva.Reserva;

/**
 * Dominio §4: avisar = guardar el aviso en la reserva o en la inscripción y registrarlo en el log.
 * Reloj fijo (reglas del equipo, regla 8); OutputCaptureExtension captura la consola para revisar el log.
 */
@ExtendWith(OutputCaptureExtension.class)
class AvisoServiceImplTest {

    private static final Instant AHORA = Instant.parse("2026-11-10T21:00:00Z");

    private static final String SOCIO_PLENO = "22222222-2222-2222-2222-222222222222";

    private final AvisoServiceImpl avisos = new AvisoServiceImpl(Clock.fixed(AHORA, ZoneOffset.UTC));

    /** Una reserva sin guardar (sin id) del socio pleno de la sección 2.8 del plan. */
    private static Reserva reserva() {
        FranjaHoraria franja = new FranjaHoraria(Instant.parse("2026-11-15T02:00:00Z"),
                Instant.parse("2026-11-15T04:00:00Z"));
        return new Reserva(SOCIO_PLENO, CategoriaSocio.PLENO, 3L, 6L, 1L, franja, AHORA);
    }

    @Test
    void avisarSocioDejaElMensajeYLaFechaDelRelojEnLaReserva() {
        Reserva reserva = reserva();

        avisos.avisarSocio(reserva, "Tu reserva quedó confirmada");

        assertThat(reserva.getUltimoAviso()).isEqualTo(new Aviso("Tu reserva quedó confirmada", AHORA));
    }

    @Test
    void unSegundoAvisoReemplazaAlPrimero() {
        Reserva reserva = reserva();

        avisos.avisarSocio(reserva, "Tu reserva quedó confirmada");
        avisos.avisarSocio(reserva, "El pronóstico es desfavorable");

        assertThat(reserva.getUltimoAviso().mensaje()).isEqualTo("El pronóstico es desfavorable");
    }

    @Test
    void avisarVisitanteDejaElMensajeYLaFechaDelRelojEnLaInscripcion() {
        Inscripcion inscripcion = Inscripcion.confirmada(1L, "visitante-1", 1);

        avisos.avisarVisitante(inscripcion, "Pasaste de la lista de espera a confirmada");

        assertThat(inscripcion.getUltimoAviso())
                .isEqualTo(new Aviso("Pasaste de la lista de espera a confirmada", AHORA));
    }

    /** Plan 8.4: la línea dice a qué socio se avisó y el mensaje (el id de la reserva, cuando está guardada). */
    @Test
    void elAvisoAlSocioQuedaEnElLogConElSocio(CapturedOutput salida) {
        avisos.avisarSocio(reserva(), "Tu reserva quedó confirmada");

        assertThat(salida).contains("Aviso al socio " + SOCIO_PLENO + " sobre la reserva")
                .contains("Tu reserva quedó confirmada");
    }

    /** Plan 8.4: la línea dice a qué visitante se avisó, sobre qué inscripción y de qué noche, y el mensaje. */
    @Test
    void elAvisoAlVisitanteQuedaEnElLogConLaInscripcionLaNocheYElVisitante(CapturedOutput salida) {
        Inscripcion inscripcion = Inscripcion.confirmada(7L, "visitante-1", 1);
        ReflectionTestUtils.setField(inscripcion, "id", 11L);

        avisos.avisarVisitante(inscripcion, "Pasaste de la lista de espera a confirmada");

        assertThat(salida).contains(
                "Aviso al visitante visitante-1 sobre la inscripción 11 de la noche 7: Pasaste de la lista de espera a confirmada");
    }

    /** Nadie puede borrar el último aviso pasando null. */
    @Test
    void registrarAvisoRechazaNull() {
        assertThatNullPointerException().isThrownBy(() -> reserva().registrarAviso(null));
        assertThatNullPointerException().isThrownBy(() -> Inscripcion.confirmada(1L, "visitante-1", 1).registrarAviso(null));
    }
}
