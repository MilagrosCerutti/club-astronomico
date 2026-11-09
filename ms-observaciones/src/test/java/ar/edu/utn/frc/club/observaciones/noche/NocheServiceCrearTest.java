package ar.edu.utn.frc.club.observaciones.noche;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import ar.edu.utn.frc.club.commons.error.ConflictoException;
import ar.edu.utn.frc.club.commons.error.RecursoNoEncontradoException;
import ar.edu.utn.frc.club.commons.error.ReglaNegocioException;
import ar.edu.utn.frc.club.commons.error.ServicioNoDisponibleException;
import ar.edu.utn.frc.club.commons.tiempo.FranjaHoraria;
import ar.edu.utn.frc.club.commons.tiempo.FranjaHorariaInvalidaException;
import ar.edu.utn.frc.club.observaciones.cliente.equipamiento.Aptitud;
import ar.edu.utn.frc.club.observaciones.aviso.AvisoService;
import ar.edu.utn.frc.club.observaciones.cliente.equipamiento.EquipamientoClient;
import ar.edu.utn.frc.club.observaciones.cliente.equipamiento.Equipo;
import ar.edu.utn.frc.club.observaciones.cliente.equipamiento.EstadoEquipo;
import ar.edu.utn.frc.club.observaciones.cliente.equipamiento.TipoEquipo;
import ar.edu.utn.frc.club.observaciones.cliente.socios.TipoHabilitacion;
import ar.edu.utn.frc.club.observaciones.noche.dto.EquipoNocheDTO;
import ar.edu.utn.frc.club.observaciones.noche.dto.EquipoNochePedido;
import ar.edu.utn.frc.club.observaciones.noche.dto.NocheDTO;
import ar.edu.utn.frc.club.observaciones.noche.dto.NochePedido;
import ar.edu.utn.frc.club.observaciones.reserva.ReservaConsultas;

/**
 * Los controles al crear una noche (proceso D, paso 1; decisión 0024, punto 2), con las dependencias simuladas y el
 * reloj fijo. Con mocks, instructorComprometido es un valor escrito a mano: que CHARLA cuente de verdad lo prueba
 * NocheConsultasImplTest contra PostgreSQL. Lenient porque, con dos equipos, el stub de uno convive con las
 * llamadas del otro.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class NocheServiceCrearTest {

    private static final Instant AHORA = Instant.parse("2026-11-20T12:00:00Z");
    private static final Instant INICIO = AHORA.plus(Duration.ofHours(72));
    private static final Instant FIN = INICIO.plus(Duration.ofHours(3));
    private static final FranjaHoraria FRANJA = new FranjaHoraria(INICIO, FIN);
    private static final String INSTRUCTOR_1 = "66666666-6666-6666-6666-666666666666";
    private static final String INSTRUCTOR_2 = "88888888-8888-8888-8888-888888888888";
    private static final EquipoNochePedido UNO = new EquipoNochePedido(1L, INSTRUCTOR_1, "Instructor Uno");
    private static final EquipoNochePedido DOS = new EquipoNochePedido(2L, INSTRUCTOR_2, "Instructor Dos");

    @Mock
    private NochePublicaRepository repositorio;

    @Mock
    private InscripcionRepository inscripciones;

    @Mock
    private AvisoService avisos;

    @Mock
    private EquipamientoClient equipamiento;

    @Mock
    private ReservaConsultas reservas;

    @Mock
    private NocheConsultas noches;

    private NocheService servicio;

    @BeforeEach
    void todoEnOrden() {
        servicio = servicioCon(8);
        when(repositorio.save(any())).thenAnswer(invocacion -> invocacion.getArgument(0));
        when(equipamiento.obtenerEquipo(1L)).thenReturn(equipo(1L, EstadoEquipo.OPERATIVO));
        when(equipamiento.obtenerEquipo(2L)).thenReturn(equipo(2L, EstadoEquipo.OPERATIVO));
    }

    private NocheService servicioCon(int visitantesPorEquipo) {
        return new NocheService(repositorio, inscripciones, avisos, equipamiento, reservas, noches,
                new NochesProperties(48, visitantesPorEquipo, 24), Clock.fixed(AHORA, ZoneOffset.UTC));
    }

    private static Equipo equipo(Long id, EstadoEquipo estado) {
        return new Equipo(id, "Equipo " + id, TipoEquipo.TELESCOPIO, estado, Aptitud.AMBAS, TipoHabilitacion.BASICA,
                30, 0, 40);
    }

    private static NochePedido pedido(EquipoNochePedido... equipos) {
        return new NochePedido(INICIO, FIN, List.of(equipos));
    }

    private void esNocheInvalida(NochePedido pedido) {
        assertThatThrownBy(() -> servicio.crear(pedido))
                .isInstanceOfSatisfying(ReglaNegocioException.class, e -> {
                    assertThat(e.getRegla()).isEqualTo("R18");
                    assertThat(e.getCodigo()).isEqualTo("R18_NOCHE_INVALIDA");
                });
        verify(repositorio, never()).save(any());
    }

    private void esSolapamiento(NochePedido pedido) {
        assertThatThrownBy(() -> servicio.crear(pedido))
                .isInstanceOf(ConflictoException.class)
                .extracting("codigo").isEqualTo("SOLAPAMIENTO");
        verify(repositorio, never()).save(any());
    }

    // Franja (decisión 0024, punto 5)

    @ParameterizedTest
    @ValueSource(longs = { 0, -60 })
    void conFinIgualOAnteriorAlInicioEs400SinLlamarANadie(long segundos) {
        NochePedido pedido = new NochePedido(INICIO, INICIO.plusSeconds(segundos), List.of(UNO));

        assertThatThrownBy(() -> servicio.crear(pedido)).isInstanceOf(FranjaHorariaInvalidaException.class);
        verifyNoInteractions(repositorio, equipamiento, reservas, noches);
    }

    /** Decisión 0024-noches-crear.md, punto 2: la franja va antes que las 48 h. Con el orden al revés, esto daría 422. */
    @Test
    void conFranjaInvalidaYMenosDe48HorasEs400SinLlamarANadie() {
        Instant inicio = AHORA.plus(Duration.ofHours(1));
        NochePedido pedido = new NochePedido(inicio, inicio.minusSeconds(60), List.of(UNO));

        assertThatThrownBy(() -> servicio.crear(pedido)).isInstanceOf(FranjaHorariaInvalidaException.class);
        verifyNoInteractions(repositorio, equipamiento, reservas, noches);
    }

    // Anticipación (R18): valores límite

    @Test
    void conUnSegundoMenosDe48HorasSeRechaza() {
        Instant inicio = AHORA.plus(Duration.ofHours(48)).minusSeconds(1);

        esNocheInvalida(new NochePedido(inicio, inicio.plus(Duration.ofHours(3)), List.of(UNO)));
        verifyNoInteractions(equipamiento, reservas, noches);
    }

    @Test
    void conExactamente48HorasSeCrea() {
        Instant inicio = AHORA.plus(Duration.ofHours(48));

        NocheDTO creada = servicio.crear(new NochePedido(inicio, inicio.plus(Duration.ofHours(3)), List.of(UNO)));

        assertThat(creada.inicio()).isEqualTo(inicio);
        verify(repositorio).save(any());
    }

    // Lista de equipos (decisión 0024, puntos 3 y 4; Anexo C.7)

    @Test
    void sinEquiposEs422SinLlamarANadie() {
        esNocheInvalida(pedido());
        verifyNoInteractions(equipamiento, reservas, noches);
    }

    @Test
    void equipoRepetidoEs422() {
        esNocheInvalida(pedido(UNO, new EquipoNochePedido(1L, INSTRUCTOR_2, "Instructor Dos")));
        verifyNoInteractions(equipamiento, reservas, noches);
    }

    @Test
    void unInstructorConDosEquiposEs422() {
        esNocheInvalida(pedido(UNO, new EquipoNochePedido(2L, INSTRUCTOR_1, "Instructor Uno")));
        verifyNoInteractions(equipamiento, reservas, noches);
    }

    // ms-equipamiento

    @Test
    void equipoInexistenteEs404YNoGuarda() {
        when(equipamiento.obtenerEquipo(1L)).thenThrow(new RecursoNoEncontradoException("EQUIPO_NO_ENCONTRADO", "No existe"));

        assertThatThrownBy(() -> servicio.crear(pedido(UNO)))
                .isInstanceOf(RecursoNoEncontradoException.class)
                .extracting("codigo").isEqualTo("EQUIPO_NO_ENCONTRADO");
        verify(repositorio, never()).save(any());
    }

    @ParameterizedTest
    @EnumSource(value = EstadoEquipo.class, names = { "EN_MANTENIMIENTO", "FUERA_DE_SERVICIO" })
    void equipoNoOperativoEs422(EstadoEquipo estado) {
        when(equipamiento.obtenerEquipo(1L)).thenReturn(equipo(1L, estado));

        esNocheInvalida(pedido(UNO));
        verifyNoInteractions(reservas, noches);
    }

    /** Dominio §8: si ms-equipamiento no responde, no se crea la noche. */
    @Test
    void equipamientoCaidoEs503YNoGuarda() {
        when(equipamiento.obtenerEquipo(1L))
                .thenThrow(new ServicioNoDisponibleException("ms-equipamiento no está disponible", new RuntimeException()));

        assertThatThrownBy(() -> servicio.crear(pedido(UNO)))
                .isInstanceOf(ServicioNoDisponibleException.class);
        verify(repositorio, never()).save(any());
    }

    // R17 y superposición de instructores

    /** El null es "no excluir ninguna reserva": la noche todavía no existe. */
    @Test
    void equipoConReservaEs409() {
        when(reservas.equipoTieneReservaActiva(1L, FRANJA, null)).thenReturn(true);

        esSolapamiento(pedido(UNO));
    }

    @Test
    void equipoEnOtraNocheEs409() {
        when(noches.equipoComprometido(1L, FRANJA)).thenReturn(true);

        esSolapamiento(pedido(UNO));
    }

    @Test
    void instructorSuperpuestoEs409() {
        when(noches.instructorComprometido(INSTRUCTOR_1, FRANJA)).thenReturn(true);

        esSolapamiento(pedido(UNO));
    }

    // Los controles recorren todos los equipos, no solo el primero

    @Test
    void elSegundoEquipoNoOperativoTambienRechaza() {
        when(equipamiento.obtenerEquipo(2L)).thenReturn(equipo(2L, EstadoEquipo.EN_MANTENIMIENTO));

        esNocheInvalida(pedido(UNO, DOS));
    }

    @Test
    void elSegundoEquipoConReservaTambienRechaza() {
        when(reservas.equipoTieneReservaActiva(2L, FRANJA, null)).thenReturn(true);

        esSolapamiento(pedido(UNO, DOS));
    }

    @Test
    void elSegundoInstructorSuperpuestoTambienRechaza() {
        when(noches.instructorComprometido(INSTRUCTOR_2, FRANJA)).thenReturn(true);

        esSolapamiento(pedido(UNO, DOS));
    }

    /** Decisión 0024, punto 2: R17 va antes que el instructor. */
    @Test
    void elEquipoOcupadoSeInformaAntesQueElInstructor() {
        when(reservas.equipoTieneReservaActiva(1L, FRANJA, null)).thenReturn(true);
        when(noches.instructorComprometido(INSTRUCTOR_1, FRANJA)).thenReturn(true);

        esSolapamiento(pedido(UNO));
        verify(noches, never()).instructorComprometido(any(), any());
    }

    // Lo que se crea

    /** Los equipos llegan al revés y salen por id (decisión 0024, punto 9). Sin inscripciones: 0 y 0. */
    @Test
    void creaLaNocheProgramadaConSuCupoYDevuelveElDTO() {
        NocheDTO creada = servicio.crear(pedido(DOS, UNO));

        assertThat(creada).isEqualTo(new NocheDTO(null, INICIO, FIN, EstadoNoche.PROGRAMADA, 16, 0, 0,
                List.of(new EquipoNocheDTO(1L, INSTRUCTOR_1, "Instructor Uno"),
                        new EquipoNocheDTO(2L, INSTRUCTOR_2, "Instructor Dos"))));
        verify(repositorio).save(any());
    }

    @Test
    void usaLosVisitantesPorEquipoDelParametro() {
        assertThat(servicioCon(2).crear(pedido(UNO, DOS)).cupo()).isEqualTo(4);
    }
}
