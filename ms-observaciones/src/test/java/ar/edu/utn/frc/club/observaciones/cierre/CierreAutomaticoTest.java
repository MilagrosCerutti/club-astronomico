package ar.edu.utn.frc.club.observaciones.cierre;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import ar.edu.utn.frc.club.commons.tiempo.FranjaHoraria;
import ar.edu.utn.frc.club.observaciones.PostgresDePrueba;
import ar.edu.utn.frc.club.observaciones.factibilidad.Advertencia;
import ar.edu.utn.frc.club.observaciones.reserva.EstadoReserva;
import ar.edu.utn.frc.club.observaciones.reserva.Reserva;
import ar.edu.utn.frc.club.observaciones.reserva.ReservaConsultas;
import ar.edu.utn.frc.club.observaciones.reserva.ReservaRepository;

/**
 * El cierre automático con el bean real, el 24 de reservas.yml y PostgreSQL. El test no abre ninguna transacción,
 * igual que la tarea de D: cada reserva se lee, se cierra y se guarda en la suya, y lo que se verifica se vuelve a
 * leer de la base. El "ahora" lo pasa el test, así que no depende de la hora.
 */
@SpringBootTest(properties = "reevaluacion.cron=-")
@ActiveProfiles("fake")
@Import(PostgresDePrueba.class)
class CierreAutomaticoTest {

    private static final Instant AHORA = Instant.parse("2026-11-20T12:00:00Z");

    @Autowired
    private CierreService servicio;

    @Autowired
    private CierreProperties parametros;

    @Autowired
    private ReservaRepository repositorio;

    /** Real salvo en el test de la carrera, que la usa para meter un cierre manual en el momento justo. */
    @MockitoSpyBean
    private ReservaConsultas consultas;

    @AfterEach
    void limpiar() {
        repositorio.deleteAll();
    }

    /** Un turno de 2 h que terminó hace tanto tiempo como dice el parámetro. */
    private Long guardada(EstadoReserva estado, Duration terminoHace) {
        Instant fin = AHORA.minus(terminoHace);
        FranjaHoraria turno = new FranjaHoraria(fin.minus(Duration.ofHours(2)), fin);
        return repositorio.save(CierreDePrueba.enEstado(estado, turno)).getId();
    }

    private Reserva leida(Long id) {
        return repositorio.findById(id).orElseThrow();
    }

    @Test
    void elParametroLlegaDeReservasYml() {
        assertThat(parametros.cierreAutomaticoHoras()).isEqualTo(24);
    }

    @Test
    void aLas23HorasNoActua() {
        Long id = guardada(EstadoReserva.CONFIRMADA, Duration.ofHours(23));

        servicio.cerrarAutomaticamente(AHORA);

        assertThat(leida(id).getEstado()).isEqualTo(EstadoReserva.CONFIRMADA);
    }

    /** Borde estricto (decisión 0008, punto 4): en este instante todavía se puede cerrar a mano. */
    @Test
    void aLas24HorasExactasNoActua() {
        Long id = guardada(EstadoReserva.CONFIRMADA, Duration.ofHours(24));

        servicio.cerrarAutomaticamente(AHORA);

        assertThat(leida(id).getEstado()).isEqualTo(EstadoReserva.CONFIRMADA);
    }

    @Test
    void aLas24HorasYUnSegundoActua() {
        Long id = guardada(EstadoReserva.CONFIRMADA, Duration.ofHours(24).plusSeconds(1));

        servicio.cerrarAutomaticamente(AHORA);

        assertThat(leida(id).getEstado()).isEqualTo(EstadoReserva.FINALIZADA);
    }

    /** Proceso B, paso 6: indicador, sin horas ni inasistencia. Lo demás de la reserva no se pierde al guardarla. */
    @Test
    void aLas25HorasQuedaFinalizadaConElIndicadorYSinHoras() {
        Long id = guardada(EstadoReserva.CONFIRMADA, Duration.ofHours(25));

        servicio.cerrarAutomaticamente(AHORA);

        Reserva reserva = leida(id);
        assertThat(reserva.getEstado()).isEqualTo(EstadoReserva.FINALIZADA);
        assertThat(reserva.isCierreAutomatico()).isTrue();
        assertThat(reserva.getAsistio()).isNull();
        assertThat(reserva.getHorasUso()).isNull();
        assertThat(reserva.getAdvertencias()).containsExactly(Advertencia.RIESGO_ROCIO);
    }

    @Test
    void unaCondicionalTambienSeCierra() {
        Long id = guardada(EstadoReserva.CONDICIONAL, Duration.ofHours(25));

        servicio.cerrarAutomaticamente(AHORA);

        assertThat(leida(id).getEstado()).isEqualTo(EstadoReserva.FINALIZADA);
        assertThat(leida(id).isCierreAutomatico()).isTrue();
    }

    /** REACOMODO_PENDIENTE no se cierra (§11), y una FINALIZADA a mano conserva sus datos. */
    @ParameterizedTest
    @EnumSource(value = EstadoReserva.class, names = { "REACOMODO_PENDIENTE", "CANCELADA", "FINALIZADA" })
    void lasDemasNoCambian(EstadoReserva estado) {
        Long id = guardada(estado, Duration.ofHours(25));

        servicio.cerrarAutomaticamente(AHORA);

        assertThat(leida(id).getEstado()).isEqualTo(estado);
        assertThat(leida(id).isCierreAutomatico()).isFalse();
    }

    /**
     * La carrera (decisión 0015, punto 11): alguien cierra a mano justo después de la consulta del automático, que ya
     * tiene la reserva en la lista como CONFIRMADA. Sin la relectura, la guardaría encima y borraría lo que se informó.
     */
    @Test
    void unCierreManualDespuesDeLaConsultaNoSePisaYLasDemasSeCierranIgual() {
        Long manual = guardada(EstadoReserva.CONFIRMADA, Duration.ofHours(26));
        Long otra = guardada(EstadoReserva.CONFIRMADA, Duration.ofHours(25));
        doAnswer(invocacion -> {
            List<?> pendientes = (List<?>) invocacion.callRealMethod();
            Reserva reserva = leida(manual);
            reserva.finalizar(true, 1.5);
            repositorio.save(reserva);
            return pendientes;
        }).when(consultas).pendientesDeCierre(any());

        servicio.cerrarAutomaticamente(AHORA);

        Reserva cerradaAMano = leida(manual);
        assertThat(cerradaAMano.getEstado()).isEqualTo(EstadoReserva.FINALIZADA);
        assertThat(cerradaAMano.isCierreAutomatico()).isFalse();
        assertThat(cerradaAMano.getAsistio()).isTrue();
        assertThat(cerradaAMano.getHorasUso()).isEqualTo(1.5);
        assertThat(leida(otra).isCierreAutomatico()).isTrue();
    }

    @Test
    void unaSegundaVueltaNoTocaLasYaCerradas() {
        Long id = guardada(EstadoReserva.CONFIRMADA, Duration.ofHours(25));
        servicio.cerrarAutomaticamente(AHORA);

        servicio.cerrarAutomaticamente(AHORA.plus(Duration.ofHours(1)));

        assertThat(leida(id).getEstado()).isEqualTo(EstadoReserva.FINALIZADA);
        assertThat(leida(id).isCierreAutomatico()).isTrue();
    }
}
