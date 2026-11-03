package ar.edu.utn.frc.club.observaciones.cierre;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import ar.edu.utn.frc.club.commons.error.ConflictoException;
import ar.edu.utn.frc.club.commons.error.ServicioNoDisponibleException;
import ar.edu.utn.frc.club.commons.tiempo.FranjaHoraria;
import ar.edu.utn.frc.club.observaciones.PostgresDePrueba;
import ar.edu.utn.frc.club.observaciones.cierre.dto.CierrePedido;
import ar.edu.utn.frc.club.observaciones.cierre.dto.DanioPedido;
import ar.edu.utn.frc.club.observaciones.cliente.equipamiento.EquipamientoClient;
import ar.edu.utn.frc.club.observaciones.cliente.socios.SocioNoEncontradoException;
import ar.edu.utn.frc.club.observaciones.factibilidad.Advertencia;
import ar.edu.utn.frc.club.observaciones.reserva.EstadoReserva;
import ar.edu.utn.frc.club.observaciones.reserva.Reserva;
import ar.edu.utn.frc.club.observaciones.reserva.ReservaRepository;
import ar.edu.utn.frc.club.observaciones.reserva.dto.ReservaDTO;

/**
 * Lo que Mockito no puede probar: que sin @Transactional, si algo falla, en la base no cambia nada (decisión 0015,
 * punto 6). El test no abre ninguna transacción, y lo que verifica lo vuelve a leer de la base. Con el perfil fake:
 * SocioNoEncontradoException la lanza FakeSociosClient, de verdad, para un sub que no es de la sección 2.8 del plan.
 */
@SpringBootTest(properties = "reevaluacion.cron=-")
@ActiveProfiles("fake")
@Import({ PostgresDePrueba.class, CierreSesionPersistenciaTest.RelojFijo.class })
class CierreSesionPersistenciaTest {

    private static final Instant INICIO = Instant.parse("2026-11-15T02:00:00Z");
    private static final FranjaHoraria TURNO = new FranjaHoraria(INICIO, INICIO.plus(Duration.ofHours(2)));
    private static final Instant AHORA = TURNO.fin().plus(Duration.ofHours(1));
    private static final String INSTRUCTOR = "66666666-6666-6666-6666-666666666666";
    private static final CierrePedido ASISTIO = new CierrePedido(true, 1.5, null);
    private static final CierrePedido NO_ASISTIO = new CierrePedido(false, null, null);
    private static final ServicioNoDisponibleException CAIDO =
            new ServicioNoDisponibleException("ms-equipamiento no está disponible", null);

    @TestConfiguration(proxyBeanMethods = false)
    static class RelojFijo {

        @Bean
        @Primary
        Clock relojFijo() {
            return Clock.fixed(AHORA, ZoneOffset.UTC);
        }
    }

    @Autowired
    private CierreSesionService servicio;

    @Autowired
    private ReservaRepository repositorio;

    @MockitoSpyBean
    private EquipamientoClient equipamiento;

    @AfterEach
    void limpiar() {
        repositorio.deleteAll();
        reset(equipamiento);
    }

    private Long guardada(String socioId) {
        return repositorio.save(CierreDePrueba.enEstado(EstadoReserva.CONFIRMADA, TURNO, socioId)).getId();
    }

    private Reserva leida(Long id) {
        return repositorio.findById(id).orElseThrow();
    }

    private void comoEstaba(Long id) {
        Reserva reserva = leida(id);
        assertThat(reserva.getEstado()).isEqualTo(EstadoReserva.CONFIRMADA);
        assertThat(reserva.getAsistio()).isNull();
        assertThat(reserva.getHorasUso()).isNull();
    }

    @Test
    void unCierreCorrectoQuedaGuardadoYLaRespuestaLoMuestra() {
        Long id = guardada(CierreDePrueba.SOCIO_PLENO);

        ReservaDTO respuesta = servicio.cerrar(id, CierreDePrueba.SOCIO_PLENO, false, ASISTIO);

        assertThat(respuesta.id()).isEqualTo(id);
        assertThat(respuesta.estado()).isEqualTo(EstadoReserva.FINALIZADA);
        Reserva reserva = leida(id);
        assertThat(reserva.getEstado()).isEqualTo(EstadoReserva.FINALIZADA);
        assertThat(reserva.getAsistio()).isTrue();
        assertThat(reserva.getHorasUso()).isEqualTo(1.5);
        assertThat(reserva.isCierreAutomatico()).isFalse();
        assertThat(reserva.getAdvertencias()).containsExactly(Advertencia.RIESGO_ROCIO);
    }

    @Test
    void siMsEquipamientoNoRespondeLaReservaQuedaComoEstaba() {
        Long id = guardada(CierreDePrueba.SOCIO_PLENO);
        doThrow(CAIDO).when(equipamiento).registrarHoras(any(), any(), anyDouble());

        assertThatThrownBy(() -> servicio.cerrar(id, CierreDePrueba.SOCIO_PLENO, false, ASISTIO))
                .isInstanceOf(ServicioNoDisponibleException.class);

        comoEstaba(id);
    }

    /** Las horas ya se mandaron y falla el daño: acá no quedó nada, y por eso el reintento es posible (C.3). */
    @Test
    void siFallaElDanioQuedaComoEstabaYSePuedeReintentar() {
        Long id = guardada(CierreDePrueba.SOCIO_PLENO);
        CierrePedido conDanio = new CierrePedido(true, 1.5, new DanioPedido("El enfocador quedó trabado"));
        doThrow(CAIDO).when(equipamiento).reportarDanio(any(), any(), any(), any());

        assertThatThrownBy(() -> servicio.cerrar(id, CierreDePrueba.SOCIO_PLENO, false, conDanio))
                .isInstanceOf(ServicioNoDisponibleException.class);
        comoEstaba(id);

        reset(equipamiento);
        assertThat(servicio.cerrar(id, CierreDePrueba.SOCIO_PLENO, false, conDanio).estado())
                .isEqualTo(EstadoReserva.FINALIZADA);
        verify(equipamiento).reportarDanio(CierreDePrueba.EQUIPO, id, CierreDePrueba.SOCIO_PLENO, conDanio.danio().descripcion());
    }

    /** Decisión 0015, punto 7, con la excepción real y el fake real: 404 sin traducir, y la reserva como estaba. */
    @Test
    void el404RealDeSociosDejaLaReservaComoEstaba() {
        String sinSocio = "99999999-9999-9999-9999-999999999999";
        Long id = guardada(sinSocio);

        assertThatThrownBy(() -> servicio.cerrar(id, INSTRUCTOR, true, NO_ASISTIO))
                .isInstanceOf(SocioNoEncontradoException.class)
                .hasFieldOrPropertyWithValue("codigo", "SOCIO_NO_ENCONTRADO");

        comoEstaba(id);
    }

    @Test
    void siNoAsistioGuardaLaAsistenciaSinHoras() {
        Long id = guardada(CierreDePrueba.SOCIO_PLENO);

        servicio.cerrar(id, INSTRUCTOR, true, NO_ASISTIO);

        Reserva reserva = leida(id);
        assertThat(reserva.getEstado()).isEqualTo(EstadoReserva.FINALIZADA);
        assertThat(reserva.getAsistio()).isFalse();
        assertThat(reserva.getHorasUso()).isNull();
    }

    @Test
    void cerrarDosVecesEs409YConservaElPrimerCierre() {
        Long id = guardada(CierreDePrueba.SOCIO_PLENO);
        servicio.cerrar(id, CierreDePrueba.SOCIO_PLENO, false, ASISTIO);

        assertThatThrownBy(() -> servicio.cerrar(id, INSTRUCTOR, true, NO_ASISTIO))
                .isInstanceOf(ConflictoException.class);

        assertThat(leida(id).getAsistio()).isTrue();
        assertThat(leida(id).getHorasUso()).isEqualTo(1.5);
    }
}
