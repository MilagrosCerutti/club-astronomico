package ar.edu.utn.frc.club.observaciones.reserva;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import ar.edu.utn.frc.club.commons.error.ProhibidoException;
import ar.edu.utn.frc.club.commons.error.RecursoNoEncontradoException;
import ar.edu.utn.frc.club.observaciones.aviso.Aviso;
import ar.edu.utn.frc.club.observaciones.aviso.AvisoServiceImpl;
import ar.edu.utn.frc.club.observaciones.catalogo.CatalogoService;
import ar.edu.utn.frc.club.observaciones.cliente.equipamiento.EquipamientoClient;
import ar.edu.utn.frc.club.observaciones.cliente.socios.CategoriaSocio;
import ar.edu.utn.frc.club.observaciones.cliente.socios.SociosClient;
import ar.edu.utn.frc.club.observaciones.factibilidad.EvaluadorFactibilidad;
import ar.edu.utn.frc.club.observaciones.noche.NocheConsultas;
import ar.edu.utn.frc.club.observaciones.reserva.dto.ReservaDTO;

/**
 * R15 y dominio §9: qué reservas ve cada una (decisión 0014, puntos 3, 4 y 9). Cómo se calcula veTodas lo prueba
 * ReservaControllerTest; el filtro y el orden contra la base, ReservaListadoRepositoryTest.
 */
@ExtendWith(MockitoExtension.class)
class ReservaServiceConsultarTest {

    private static final Instant AHORA = ReservasDePrueba.AHORA;
    private static final String SOCIO = ReservasDePrueba.SOCIO_PLENO;
    private static final String OTRO_SOCIO = "33333333-3333-3333-3333-333333333333";
    private static final Long ID = 42L;

    @Mock
    private ReservaRepository repositorio;
    @Mock
    private ReservaConsultas consultas;
    @Mock
    private CatalogoService catalogo;
    @Mock
    private EquipamientoClient equipamiento;
    @Mock
    private EvaluadorFactibilidad evaluador;
    @Mock
    private SociosClient socios;
    @Mock
    private NocheConsultas noches;

    private ReservaService servicio;

    @BeforeEach
    void crearServicio() {
        Clock reloj = Clock.fixed(AHORA, ZoneOffset.UTC);
        ReservasProperties parametros = new ReservasProperties(new ReservasProperties.Anticipacion(2, 30),
                new ReservasProperties.Turno(30, 6, 30), 1L, 3);
        servicio = new ReservaService(repositorio, consultas, new ValidadorTurno(reloj, parametros), parametros,
                catalogo, equipamiento, evaluador, new AvisoServiceImpl(reloj), reloj, socios, noches,
                new TransactionTemplate(mock(PlatformTransactionManager.class)));
    }

    private static Reserva ajena() {
        return new Reserva(OTRO_SOCIO, CategoriaSocio.INVESTIGADOR, 3L, 6L, 1L, ReservasDePrueba.FRANJA, AHORA);
    }

    private void existe(Reserva reserva) {
        when(repositorio.findById(ID)).thenReturn(Optional.of(reserva));
    }

    private void noLlamaANadieMas() {
        verifyNoInteractions(consultas, catalogo, equipamiento, evaluador, socios, noches);
    }

    // --- Listar ----------------------------------------------------------------------------------

    @Test
    void unSocioVeSoloLasPropias() {
        when(repositorio.findBySocioIdOrderByIdAsc(SOCIO)).thenReturn(List.of(ReservasDePrueba.nueva()));

        List<ReservaDTO> reservas = servicio.listar(SOCIO, false);

        assertThat(reservas).singleElement().extracting(ReservaDTO::socioId).isEqualTo(SOCIO);
        verify(repositorio, never()).findAllByOrderByIdAsc();
        noLlamaANadieMas();
    }

    @Test
    void conVeTodasLasVeTodas() {
        when(repositorio.findAllByOrderByIdAsc()).thenReturn(List.of(ReservasDePrueba.nueva(), ajena()));

        List<ReservaDTO> reservas = servicio.listar(SOCIO, true);

        assertThat(reservas).extracting(ReservaDTO::socioId).containsExactly(SOCIO, OTRO_SOCIO);
        verify(repositorio, never()).findBySocioIdOrderByIdAsc(SOCIO);
        noLlamaANadieMas();
    }

    @Test
    void unSocioSinReservasRecibeUnaListaVacia() {
        when(repositorio.findBySocioIdOrderByIdAsc(SOCIO)).thenReturn(List.of());

        assertThat(servicio.listar(SOCIO, false)).isEmpty();
    }

    // --- Consultar una -----------------------------------------------------------------------------

    @Test
    void unSocioVeLaPropia() {
        existe(ReservasDePrueba.nueva());

        ReservaDTO reserva = servicio.consultar(ID, SOCIO, false);

        assertThat(reserva.socioId()).isEqualTo(SOCIO);
        assertThat(reserva.equipoId()).isEqualTo(3L);
        noLlamaANadieMas();
    }

    /** R15 y plan 2.1: una reserva ajena es 403. */
    @Test
    void siEsAjenaEs403() {
        existe(ajena());

        assertThatThrownBy(() -> servicio.consultar(ID, SOCIO, false)).isInstanceOf(ProhibidoException.class);
        noLlamaANadieMas();
    }

    @Test
    void conVeTodasVeUnaAjena() {
        existe(ajena());

        assertThat(servicio.consultar(ID, SOCIO, true).socioId()).isEqualTo(OTRO_SOCIO);
    }

    /** Decisión 0014, punto 9: 404 antes que 403; y veTodas no cambia que no exista. */
    @ParameterizedTest
    @ValueSource(booleans = { false, true })
    void siNoExisteEs404(boolean veTodas) {
        when(repositorio.findById(ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> servicio.consultar(ID, SOCIO, veTodas))
                .isInstanceOfSatisfying(RecursoNoEncontradoException.class,
                        e -> assertThat(e.getCodigo()).isEqualTo("RESERVA_NO_ENCONTRADA"));
        noLlamaANadieMas();
    }

    /** Decisión 0014, punto 6: una reserva cancelada conserva su último aviso. */
    @Test
    void unaCanceladaSePuedeConsultarYConservaSuUltimoAviso() {
        Reserva cancelada = ReservasDePrueba.enEstado(EstadoReserva.CANCELADA);
        Aviso anterior = new Aviso("Tu reserva quedó confirmada", AHORA);
        cancelada.registrarAviso(anterior);
        existe(cancelada);

        ReservaDTO reserva = servicio.consultar(ID, SOCIO, false);

        assertThat(reserva.estado()).isEqualTo(EstadoReserva.CANCELADA);
        assertThat(reserva.motivoCancelacion()).isEqualTo(MotivoCancelacion.SOCIO);
        assertThat(reserva.ultimoAviso()).isEqualTo(anterior);
    }
}
