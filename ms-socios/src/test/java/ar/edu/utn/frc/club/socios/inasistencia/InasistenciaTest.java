package ar.edu.utn.frc.club.socios.inasistencia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.Instant;

import org.junit.jupiter.api.Test;

import ar.edu.utn.frc.club.socios.socio.CategoriaSocio;
import ar.edu.utn.frc.club.socios.socio.EstadoSocio;
import ar.edu.utn.frc.club.socios.socio.Socio;
import ar.edu.utn.frc.club.socios.suspension.Suspension;

/**
 * Decisión 0016, punto 1: la ventana va de 90 días antes a 90 días después de la nueva, con los dos bordes incluidos,
 * y solo cuentan las que todavía no generaron una suspensión. Fechas de los ejemplos del contrato de socios.
 */
class InasistenciaTest {

    /** La fecha de inasistencia-pedido. */
    private static final Instant NUEVA = Instant.parse("2026-11-15T02:00:00Z");
    private static final Duration VENTANA = Duration.ofDays(90);
    private static final Duration UN_DIA = Duration.ofDays(1);

    private static final Socio PLENO = new Socio("22222222-2222-2222-2222-222222222222", "Socio Pleno",
            CategoriaSocio.PLENO, EstadoSocio.ACTIVO, true);

    private static Inasistencia conFecha(Instant fecha) {
        return new Inasistencia(PLENO, 40L, fecha, MotivoInasistencia.NO_ASISTIO, 1);
    }

    private static Suspension suspension() {
        return new Suspension(PLENO, NUEVA, NUEVA.plus(Duration.ofDays(30)));
    }

    private static boolean cuenta(Instant fecha) {
        return conFecha(fecha).cuentaEnVentanaDe(NUEVA, VENTANA);
    }

    // Borde de abajo (0012, punto 1, sin cambios)

    /** Ejemplo inasistencia-ventana-dia-90: 2026-08-17T02:00:00Z. */
    @Test
    void exactamenteNoventaDiasAntesCuenta() {
        assertThat(cuenta(NUEVA.minus(VENTANA))).isTrue();
        assertThat(NUEVA.minus(VENTANA)).isEqualTo(Instant.parse("2026-08-17T02:00:00Z"));
    }

    @Test
    void unNanosegundoAntesDelBordeDeAbajoNoCuenta() {
        assertThat(cuenta(NUEVA.minus(VENTANA).minusNanos(1))).isFalse();
    }

    /** Ejemplo inasistencia-ventana-dia-91: 2026-08-16T02:00:00Z. */
    @Test
    void noventaYUnDiasAntesNoCuenta() {
        assertThat(cuenta(NUEVA.minus(VENTANA).minus(UN_DIA))).isFalse();
    }

    // Borde de arriba (0016, punto 1)

    /** Ejemplo inasistencia-tercera-desordenada: la reserva 44 es 4 h posterior a la nueva y cuenta. */
    @Test
    void unaPosteriorAUnasHorasCuenta() {
        assertThat(cuenta(NUEVA.plus(Duration.ofHours(4)))).isTrue();
    }

    @Test
    void exactamenteNoventaDiasDespuesCuenta() {
        assertThat(cuenta(NUEVA.plus(VENTANA))).isTrue();
    }

    @Test
    void unNanosegundoDespuesDelBordeDeArribaNoCuenta() {
        assertThat(cuenta(NUEVA.plus(VENTANA).plusNanos(1))).isFalse();
    }

    @Test
    void noventaYUnDiasDespuesNoCuenta() {
        assertThat(cuenta(NUEVA.plus(VENTANA).plus(UN_DIA))).isFalse();
    }

    @Test
    void enElMismoInstanteCuenta() {
        assertThat(cuenta(NUEVA)).isTrue();
    }

    // Consumidas (0012, punto 4)

    @Test
    void unaConsumidaNoCuentaAunqueEsteEnLaVentana() {
        Inasistencia consumida = conFecha(NUEVA.minus(UN_DIA));
        consumida.consumirPor(suspension());

        assertThat(consumida.cuentaEnVentanaDe(NUEVA, VENTANA)).isFalse();
    }

    @Test
    void consumirlaGuardaLaSuspensionQueGenero() {
        Inasistencia inasistencia = conFecha(NUEVA);
        Suspension generada = suspension();

        assertThat(inasistencia.estaConsumida()).isFalse();
        inasistencia.consumirPor(generada);

        assertThat(inasistencia.estaConsumida()).isTrue();
        assertThat(inasistencia.getSuspension()).isSameAs(generada);
    }

    /** Una inasistencia genera como mucho una suspensión: consumirla dos veces es un error del código. */
    @Test
    void consumirUnaYaConsumidaLanzaIllegalStateException() {
        Inasistencia inasistencia = conFecha(NUEVA);
        Suspension primera = suspension();
        inasistencia.consumirPor(primera);

        assertThatThrownBy(() -> inasistencia.consumirPor(suspension()))
                .isInstanceOf(IllegalStateException.class);
        assertThat(inasistencia.getSuspension()).isSameAs(primera);
    }
}
