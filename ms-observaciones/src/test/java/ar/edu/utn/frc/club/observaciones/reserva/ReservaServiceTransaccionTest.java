package ar.edu.utn.frc.club.observaciones.reserva;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import ar.edu.utn.frc.club.commons.error.ReglaNegocioException;
import ar.edu.utn.frc.club.commons.tiempo.FranjaHoraria;
import ar.edu.utn.frc.club.observaciones.PostgresDePrueba;
import ar.edu.utn.frc.club.observaciones.aviso.AvisoService;
import ar.edu.utn.frc.club.observaciones.factibilidad.Advertencia;
import ar.edu.utn.frc.club.observaciones.factibilidad.EvaluadorFactibilidad;
import ar.edu.utn.frc.club.observaciones.factibilidad.ResultadoEvaluacion;
import ar.edu.utn.frc.club.observaciones.factibilidad.Veredicto;
import ar.edu.utn.frc.club.observaciones.reserva.dto.ReservaDTO;
import ar.edu.utn.frc.club.observaciones.reserva.dto.ReservaPedido;

/**
 * Lo que Mockito no puede probar: @Transactional de verdad contra PostgreSQL. El test no abre ninguna transacción,
 * así que cada llamada al servicio confirma o deshace la suya, y lo que se verifica se vuelve a leer de la base.
 * Sin red ni clima real: con el perfil fake, las clases que hacen HTTP ni se crean. El evaluador es un mock para
 * elegir el veredicto, y AvisoService es el real salvo cuando un test lo hace fallar.
 */
@SpringBootTest
@ActiveProfiles("fake")
@Import({ PostgresDePrueba.class, ReservaServiceTransaccionTest.RelojFijo.class })
class ReservaServiceTransaccionTest {

    private static final Instant AHORA = ReservasDePrueba.AHORA;
    private static final String SOCIO_PLENO = ReservasDePrueba.SOCIO_PLENO;
    /** Plan 2.8: cupo 1, para probar que al modificar no se cuenta a sí misma. */
    private static final String SOCIO_INICIAL = "11111111-1111-1111-1111-111111111111";
    private static final FranjaHoraria FRANJA = ReservasDePrueba.FRANJA;
    private static final ReservaPedido PEDIDO = new ReservaPedido(3L, 6L, 1L, FRANJA.inicio(), FRANJA.fin());
    private static final String CONFIRMADA = "Tu reserva quedó confirmada";

    @TestConfiguration(proxyBeanMethods = false)
    static class RelojFijo {

        @Bean
        @Primary
        Clock relojFijo() {
            return Clock.fixed(AHORA, ZoneOffset.UTC);
        }
    }

    @MockitoBean
    private EvaluadorFactibilidad evaluador;

    @MockitoSpyBean
    private AvisoService avisos;

    @Autowired
    private ReservaService servicio;

    @Autowired
    private ReservaRepository repositorio;

    @BeforeEach
    void todoEsFactible() {
        when(evaluador.evaluar(any())).thenReturn(ReservasDePrueba.factible());
    }

    /** Acá se confirma de verdad: sin esto, las reservas de un test chocarían con las del siguiente. */
    @AfterEach
    void borrarReservas() {
        repositorio.deleteAll();
    }

    private Reserva enLaBase(Long id) {
        return repositorio.findById(id).orElseThrow();
    }

    private void sigueComoAlCrearla(Long id) {
        Reserva guardada = enLaBase(id);
        assertThat(guardada.getEquipoId()).isEqualTo(3L);
        assertThat(guardada.getObjetoId()).isEqualTo(6L);
        assertThat(guardada.getFranja()).isEqualTo(FRANJA);
        assertThat(guardada.getEstado()).isEqualTo(EstadoReserva.CONFIRMADA);
        assertThat(guardada.getAdvertencias()).isEmpty();
        assertThat(guardada.getUltimaEvaluacion().veredicto()).isEqualTo(Veredicto.FACTIBLE);
        assertThat(guardada.getUltimoAviso().mensaje()).isEqualTo(CONFIRMADA);
    }

    private static ReservaPedido otroTurno() {
        return new ReservaPedido(4L, 7L, 1L, Instant.parse("2026-11-13T02:00:00Z"), Instant.parse("2026-11-13T04:00:00Z"));
    }

    /** Sin save en modificar: la entidad está administrada y los cambios se guardan al confirmar la transacción. */
    @Test
    void alModificarLosCambiosQuedanEnLaBase() {
        Long id = servicio.crear(SOCIO_PLENO, PEDIDO).id();
        when(evaluador.evaluar(any())).thenReturn(ReservasDePrueba.cieloSinVerificar());

        servicio.modificar(id, SOCIO_PLENO, otroTurno());

        Reserva guardada = enLaBase(id);
        assertThat(guardada.getEquipoId()).isEqualTo(4L);
        assertThat(guardada.getObjetoId()).isEqualTo(7L);
        assertThat(guardada.getFranja()).isEqualTo(new FranjaHoraria(otroTurno().inicio(), otroTurno().fin()));
        assertThat(guardada.getEstado()).isEqualTo(EstadoReserva.CONDICIONAL);
        assertThat(guardada.getAdvertencias()).containsExactly(Advertencia.CIELO_SIN_VERIFICAR);
        assertThat(guardada.getUltimaEvaluacion().veredicto()).isEqualTo(Veredicto.CIELO_SIN_VERIFICAR);
        assertThat(guardada.getUltimoAviso().mensaje()).contains("condicional");
    }

    @Test
    void siNoEsFactibleLaFilaQuedaComoEstaba() {
        Long id = servicio.crear(SOCIO_PLENO, PEDIDO).id();
        when(evaluador.evaluar(any())).thenReturn(new ResultadoEvaluacion(Veredicto.NO_FACTIBLE, "R8", "R8_ALTURA_MINIMA",
                "El objeto queda bajo", List.of(), true, true, AHORA));

        assertThatThrownBy(() -> servicio.modificar(id, SOCIO_PLENO, otroTurno()))
                .isInstanceOf(ReglaNegocioException.class);

        sigueComoAlCrearla(id);
    }

    /** El aviso falla después de reserva.modificar: la reserva ya cambió en memoria, y solo el rollback lo deshace. */
    @Test
    void siFallaDespuesDeModificarElRollbackDeshaceLosCambios() {
        Long id = servicio.crear(SOCIO_PLENO, PEDIDO).id();
        doThrow(new IllegalStateException("Falla de prueba")).when(avisos).avisarSocio(any(), any());

        assertThatThrownBy(() -> servicio.modificar(id, SOCIO_PLENO, otroTurno()))
                .isInstanceOf(IllegalStateException.class);

        sigueComoAlCrearla(id);
    }

    /** El aviso falla después del save, que con IDENTITY ya insertó la fila: el rollback la borra. */
    @Test
    void siFallaDespuesDeGuardarAlCrearNoQuedaNingunaFila() {
        doThrow(new IllegalStateException("Falla de prueba")).when(avisos).avisarSocio(any(), any());

        assertThatThrownBy(() -> servicio.crear(SOCIO_PLENO, PEDIDO)).isInstanceOf(IllegalStateException.class);

        assertThat(repositorio.count()).isZero();
    }

    /**
     * Con las consultas reales: el turno nuevo se superpone con el actual en el mismo equipo (R17) y cae en la misma
     * semana con cupo 1 (R2). Solo pasa porque las dos excluyen a la propia reserva.
     */
    @Test
    void alModificarNoChocaConsigoMismaNiGastaSuCupo() {
        Long id = servicio.crear(SOCIO_INICIAL, PEDIDO).id();
        FranjaHoraria corrida = new FranjaHoraria(FRANJA.inicio().plusSeconds(3600), FRANJA.fin().plusSeconds(3600));

        ReservaDTO modificada = servicio.modificar(id, SOCIO_INICIAL,
                new ReservaPedido(3L, 6L, 1L, corrida.inicio(), corrida.fin()));

        assertThat(modificada.estado()).isEqualTo(EstadoReserva.CONFIRMADA);
        assertThat(enLaBase(id).getFranja()).isEqualTo(corrida);
    }
}
