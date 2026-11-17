package ar.edu.utn.frc.club.observaciones.reevaluacion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import ar.edu.utn.frc.club.commons.tiempo.FranjaHoraria;
import ar.edu.utn.frc.club.observaciones.aviso.AvisoService;
import ar.edu.utn.frc.club.observaciones.aviso.AvisoServiceImpl;
import ar.edu.utn.frc.club.observaciones.cliente.equipamiento.Aptitud;
import ar.edu.utn.frc.club.observaciones.cliente.equipamiento.Equipo;
import ar.edu.utn.frc.club.observaciones.cliente.equipamiento.EstadoEquipo;
import ar.edu.utn.frc.club.observaciones.cliente.equipamiento.TipoEquipo;
import ar.edu.utn.frc.club.observaciones.cliente.socios.TipoHabilitacion;
import ar.edu.utn.frc.club.observaciones.factibilidad.Advertencia;
import ar.edu.utn.frc.club.observaciones.factibilidad.ContextoEvaluacion;
import ar.edu.utn.frc.club.observaciones.factibilidad.EvaluadorFactibilidad;
import ar.edu.utn.frc.club.observaciones.factibilidad.FactibilidadProperties;
import ar.edu.utn.frc.club.observaciones.factibilidad.ResultadoEvaluacion;
import ar.edu.utn.frc.club.observaciones.factibilidad.Veredicto;
import ar.edu.utn.frc.club.observaciones.reserva.EstadoReserva;
import ar.edu.utn.frc.club.observaciones.reserva.MotivoCancelacion;
import ar.edu.utn.frc.club.observaciones.reserva.Reserva;
import ar.edu.utn.frc.club.observaciones.reserva.ReservaComandos;
import ar.edu.utn.frc.club.observaciones.reserva.ReservaConsultas;
import ar.edu.utn.frc.club.observaciones.reserva.ReservasDePrueba;

/**
 * Proceso B, pasos 2 a 5, para una reserva, con Clock fijo y sin clima real: el evaluador es un mock que devuelve lo
 * mismo que EvaluadorFactibilidadImpl en cada caso. Acá no se prueba la transacción real, que necesita PostgreSQL.
 */
@ExtendWith(MockitoExtension.class)
class ReevaluadorReservaTest {

    private static final Instant AHORA = ReservasDePrueba.AHORA;
    /** Distinto de AHORA, con el que se armó la reserva: así se ve si la evaluación guardada cambió. */
    private static final Instant EVALUADO = AHORA.plusSeconds(60);
    private static final Long ID = 42L;
    private static final Long EQUIPO = 3L;
    private static final Duration LEJOS = Duration.ofDays(5);
    private static final Duration CERCA = Duration.ofHours(20);
    private static final Map<Long, Equipo> OPERATIVOS = Map.of(EQUIPO, new Equipo(EQUIPO, "Dobson 200 mm A",
            TipoEquipo.TELESCOPIO, EstadoEquipo.OPERATIVO, Aptitud.CIELO_PROFUNDO, TipoHabilitacion.BASICA, 20.0, 0.0, 40.0));

    @Mock
    private ReservaConsultas consultas;
    @Mock
    private ReservaComandos comandos;
    @Mock
    private EvaluadorFactibilidad evaluador;
    @Mock
    private PlatformTransactionManager transacciones;

    private ReevaluadorReserva reevaluador;
    /** El AvisoServiceImpl real, espiado para ver en qué orden avisa. */
    private AvisoService avisos;

    @BeforeEach
    void crearReevaluador() {
        FactibilidadProperties factibilidad = new FactibilidadProperties(25, new FactibilidadProperties.Sol(-18, -6),
                new FactibilidadProperties.Luna(50, 0), new FactibilidadProperties.Clima(40, 85), 30,
                new FactibilidadProperties.Cache(60), 16);
        avisos = spy(new AvisoServiceImpl(Clock.fixed(AHORA, ZoneOffset.UTC)));
        reevaluador = new ReevaluadorReserva(consultas, comandos, evaluador, avisos, new ReevaluacionProperties(24),
                factibilidad, new TransactionTemplate(transacciones));
        // El guardado devuelve la misma reserva: así los tests miran el objeto que preparan
        lenient().when(comandos.guardar(any())).thenAnswer(pedido -> pedido.getArgument(0));
    }

    /** Un turno de una hora, con esa anticipación respecto de AHORA. Una CONDICIONAL arranca con CIELO_SIN_VERIFICAR. */
    private Reserva existe(EstadoReserva estado, Duration anticipacion) {
        Instant inicio = AHORA.plus(anticipacion);
        Reserva reserva = ReservasDePrueba.enEstado(estado, EQUIPO,
                new FranjaHoraria(inicio, inicio.plus(Duration.ofHours(1))));
        when(consultas.buscarPorId(ID)).thenReturn(Optional.of(reserva));
        return reserva;
    }

    /** Una CONDICIONAL con el cielo ya verificado, que esperaba el clima (por ejemplo, un turno a 20 días). */
    private Reserva condicionalConElCieloVerificado(Duration anticipacion) {
        Reserva reserva = existe(EstadoReserva.CONDICIONAL, anticipacion);
        reserva.registrarEvaluacion(climaFueraDeAlcance());
        return reserva;
    }

    private Reserva conAdvertencias(EstadoReserva estado, Duration anticipacion, Advertencia... advertencias) {
        Reserva reserva = existe(estado, anticipacion);
        reserva.registrarEvaluacion(ReservasDePrueba.factible(advertencias));
        return reserva;
    }

    private void reevaluar() {
        reevaluador.reevaluar(ID, OPERATIVOS, AHORA);
    }

    private void elClimaDa(ResultadoEvaluacion resultado) {
        when(evaluador.evaluarClima(any())).thenReturn(resultado);
    }

    private static ResultadoEvaluacion climaFactible(Advertencia... advertencias) {
        return new ResultadoEvaluacion(Veredicto.FACTIBLE, null, null, null, List.of(advertencias), false, true, EVALUADO);
    }

    private static ResultadoEvaluacion climaNoCumple() {
        return new ResultadoEvaluacion(Veredicto.NO_FACTIBLE, "R11", "R11_CLIMA_DESFAVORABLE", "Nubosidad de 80%",
                List.of(), false, true, EVALUADO);
    }

    private static ResultadoEvaluacion climaFueraDeAlcance() {
        return new ResultadoEvaluacion(Veredicto.CLIMA_FUERA_DE_ALCANCE, null, null, null, List.of(), false, false, EVALUADO);
    }

    private static ResultadoEvaluacion openMeteoCaido() {
        return new ResultadoEvaluacion(Veredicto.CLIMA_SIN_VERIFICAR, null, null, null,
                List.of(Advertencia.CLIMA_SIN_VERIFICAR), false, false, EVALUADO);
    }

    private static ResultadoEvaluacion cieloVerificado() {
        return new ResultadoEvaluacion(Veredicto.FACTIBLE, null, null, null, List.of(), true, false, EVALUADO);
    }

    private static ResultadoEvaluacion horizonsCaido() {
        return new ResultadoEvaluacion(Veredicto.CIELO_SIN_VERIFICAR, null, null, null,
                List.of(Advertencia.CIELO_SIN_VERIFICAR), false, false, EVALUADO);
    }

    private static ResultadoEvaluacion cieloNoCumple() {
        return new ResultadoEvaluacion(Veredicto.NO_FACTIBLE, "R8", "R8_ALTURA_MINIMA", "El objeto queda bajo",
                List.of(), true, false, EVALUADO);
    }

    // --- Proceso B, paso 1 -----------------------------------------------------------------------

    /**
     * Pasó a REACOMODO_PENDIENTE después de que ReevaluacionService la leyera: los pasos 2 a 4 no se le aplican, y el
     * reintento queda para la pasada siguiente, fuera de este reevaluador (ReevaluacionServiceTest).
     */
    @Test
    void unaReservaQuePasoAReacomodoNoSeEvalua() {
        Reserva reserva = existe(EstadoReserva.REACOMODO_PENDIENTE, LEJOS);

        reevaluar();

        assertThat(reserva.getEstado()).isEqualTo(EstadoReserva.REACOMODO_PENDIENTE);
        verifyNoInteractions(evaluador, comandos);
    }

    /** Dominio §8: sin datos del equipo no se conoce su umbral de viento, y no se asume que se rompió. */
    @ParameterizedTest
    @EnumSource(value = EstadoReserva.class, names = { "CONFIRMADA", "CONDICIONAL" })
    void siElEquipoNoFiguraOperativoLaReservaNoSeToca(EstadoReserva estado) {
        Reserva reserva = existe(estado, CERCA);
        var evaluacion = reserva.getUltimaEvaluacion();
        var advertencias = reserva.getAdvertencias();

        reevaluador.reevaluar(ID, Map.of(), AHORA);

        assertThat(reserva.getEstado()).isEqualTo(estado);
        assertThat(reserva.getUltimaEvaluacion()).isEqualTo(evaluacion);
        assertThat(reserva.getAdvertencias()).isEqualTo(advertencias);
        assertThat(reserva.getUltimoAviso()).isNull();
        verifyNoInteractions(evaluador, comandos);
    }

    /** El socio pudo cancelarla o B cerrarla después de que la pasada listó los ids. */
    @ParameterizedTest
    @EnumSource(value = EstadoReserva.class, names = { "CANCELADA", "FINALIZADA" })
    void unaReservaQueYaTerminoNoSeToca(EstadoReserva estado) {
        Reserva reserva = existe(estado, LEJOS);

        reevaluar();

        assertThat(reserva.getEstado()).isEqualTo(estado);
        verifyNoInteractions(evaluador, comandos);
    }

    @Test
    void unaReservaQueYaNoExisteNoEsUnError() {
        when(consultas.buscarPorId(ID)).thenReturn(Optional.empty());

        reevaluar();

        verifyNoInteractions(evaluador);
    }

    // --- Proceso B, paso 5, y R16: reacomodo con el turno empezado ---------------------------------

    /** El equipo que se dejó de usar no cambia, y no se llama a nadie más: es sin penalidad. */
    @Test
    void unReacomodoVencidoSeCancelaPorEquipoNoDisponibleYSeAvisa() {
        Reserva reserva = existe(EstadoReserva.REACOMODO_PENDIENTE, Duration.ofMinutes(-5));

        reevaluador.cancelarReacomodoVencido(ID);

        assertThat(reserva.getEstado()).isEqualTo(EstadoReserva.CANCELADA);
        assertThat(reserva.getMotivoCancelacion()).isEqualTo(MotivoCancelacion.EQUIPO_NO_DISPONIBLE);
        assertThat(reserva.getUltimoAviso().mensaje()).isEqualTo(ReevaluadorReserva.AVISO_EQUIPO_NO_DISPONIBLE);
        verifyNoInteractions(evaluador);
    }

    /** Desde que se listó la pudo reasignar un aviso de ms-equipamiento, o cancelar el socio. */
    @ParameterizedTest
    @EnumSource(value = EstadoReserva.class, names = { "CONFIRMADA", "CONDICIONAL", "CANCELADA", "FINALIZADA" })
    void siYaNoEstaEnReacomodoNoSeCancela(EstadoReserva estado) {
        Reserva reserva = existe(estado, Duration.ofMinutes(-5));
        MotivoCancelacion motivo = reserva.getMotivoCancelacion();

        reevaluador.cancelarReacomodoVencido(ID);

        assertThat(reserva.getEstado()).isEqualTo(estado);
        assertThat(reserva.getMotivoCancelacion()).isEqualTo(motivo);
        assertThat(reserva.getUltimoAviso()).isNull();
        verifyNoInteractions(comandos);
    }

    /** Decisión 0020, punto 5: si @Version rechaza el guardado, el socio no recibe el aviso de algo que no se guardó. */
    @Test
    void unReacomodoVencidoQueChocaPorVersionNoAvisa() {
        existe(EstadoReserva.REACOMODO_PENDIENTE, Duration.ofMinutes(-5));
        when(comandos.guardar(any())).thenThrow(new ObjectOptimisticLockingFailureException(Reserva.class, ID));

        assertThatThrownBy(() -> reevaluador.cancelarReacomodoVencido(ID))
                .isInstanceOf(ObjectOptimisticLockingFailureException.class);

        verify(avisos, never()).avisarSocio(any(), any());
    }

    @Test
    void unReacomodoVencidoQueYaNoExisteNoEsUnError() {
        when(consultas.buscarPorId(ID)).thenReturn(Optional.empty());

        reevaluador.cancelarReacomodoVencido(ID);

        verifyNoInteractions(evaluador);
    }

    // --- Proceso B, paso 2: cielo pendiente ------------------------------------------------------

    @Test
    void elEvaluadorRecibeLosDatosDeLaReservaYElUmbralDelEquipo() {
        Reserva reserva = existe(EstadoReserva.CONDICIONAL, LEJOS);
        ContextoEvaluacion esperado = new ContextoEvaluacion(6L, 1L, reserva.getFranja(), 20.0);
        when(evaluador.evaluarCielo(esperado)).thenReturn(cieloVerificado());
        when(evaluador.evaluarClima(esperado)).thenReturn(climaFactible());

        reevaluar();

        verify(evaluador).evaluarCielo(esperado);
        verify(evaluador).evaluarClima(esperado);
    }

    @Test
    void siElCieloNoCumpleCancelaPorNoViableSinMirarElClima() {
        Reserva reserva = existe(EstadoReserva.CONDICIONAL, LEJOS);
        when(evaluador.evaluarCielo(any())).thenReturn(cieloNoCumple());

        reevaluar();

        assertThat(reserva.getEstado()).isEqualTo(EstadoReserva.CANCELADA);
        assertThat(reserva.getMotivoCancelacion()).isEqualTo(MotivoCancelacion.NO_VIABLE);
        assertThat(reserva.getUltimaEvaluacion().codigo()).isEqualTo("R8_ALTURA_MINIMA");
        assertThat(reserva.getUltimoAviso().mensaje()).isEqualTo(ReevaluadorReserva.AVISO_NO_VIABLE);
        verify(evaluador, never()).evaluarClima(any());
    }

    /** "La posición de los astros no cambia": no se vuelve a pedir, y una caída de Horizons no le quita la confirmación. */
    @Test
    void unaConfirmadaNoVuelveAEvaluarElCielo() {
        existe(EstadoReserva.CONFIRMADA, LEJOS);
        elClimaDa(climaFactible());

        reevaluar();

        verify(evaluador, never()).evaluarCielo(any());
        verify(evaluador, never()).evaluar(any());
    }

    @Test
    void unaCondicionalConElCieloVerificadoNoLoVuelveAEvaluar() {
        condicionalConElCieloVerificado(LEJOS);
        elClimaDa(climaFactible());

        reevaluar();

        verify(evaluador, never()).evaluarCielo(any());
    }

    /** Nunca se confirma sin verificar, y la falta de datos nunca cancela. El clima se evalúa igual (R14). */
    @Test
    void siHorizonsSigueCaidoQuedaCondicionalConElVeredictoDelCielo() {
        Reserva reserva = existe(EstadoReserva.CONDICIONAL, LEJOS);
        when(evaluador.evaluarCielo(any())).thenReturn(horizonsCaido());
        elClimaDa(climaFactible(Advertencia.RIESGO_ROCIO));

        reevaluar();

        assertThat(reserva.getEstado()).isEqualTo(EstadoReserva.CONDICIONAL);
        assertThat(reserva.getAdvertencias())
                .containsExactlyInAnyOrder(Advertencia.CIELO_SIN_VERIFICAR, Advertencia.RIESGO_ROCIO);
        assertThat(reserva.getUltimaEvaluacion().veredicto()).isEqualTo(Veredicto.CIELO_SIN_VERIFICAR);
    }

    /** El cielo pendiente no frena a R14: el pronóstico es un dato que sí se tiene. */
    @Test
    void conElCieloPendienteYElClimaMalEnLasUltimas24HorasCancelaPorClima() {
        Reserva reserva = existe(EstadoReserva.CONDICIONAL, CERCA);
        when(evaluador.evaluarCielo(any())).thenReturn(horizonsCaido());
        elClimaDa(climaNoCumple());

        reevaluar();

        assertThat(reserva.getEstado()).isEqualTo(EstadoReserva.CANCELADA);
        assertThat(reserva.getMotivoCancelacion()).isEqualTo(MotivoCancelacion.CLIMA);
    }

    // --- Proceso B, paso 3: clima que cumple -----------------------------------------------------

    @Test
    void unaCondicionalConCieloYClimaVerificadosPasaAConfirmada() {
        Reserva reserva = existe(EstadoReserva.CONDICIONAL, LEJOS);
        when(evaluador.evaluarCielo(any())).thenReturn(cieloVerificado());
        elClimaDa(climaFactible(Advertencia.RIESGO_ROCIO));

        reevaluar();

        assertThat(reserva.getEstado()).isEqualTo(EstadoReserva.CONFIRMADA);
        assertThat(reserva.getAdvertencias()).containsExactly(Advertencia.RIESGO_ROCIO);
        assertThat(reserva.getUltimaEvaluacion().veredicto()).isEqualTo(Veredicto.FACTIBLE);
        assertThat(reserva.getUltimaEvaluacion().evaluadoEn()).isEqualTo(EVALUADO);
        assertThat(reserva.getUltimoAviso().mensaje()).isEqualTo(ReevaluadorReserva.AVISO_CONFIRMADA);
    }

    /** Una CONDICIONAL que entra en el alcance del pronóstico: el cielo ya estaba verificado. */
    @Test
    void unaCondicionalQueSoloEsperabaElClimaPasaAConfirmada() {
        Reserva reserva = condicionalConElCieloVerificado(LEJOS);
        elClimaDa(climaFactible());

        reevaluar();

        assertThat(reserva.getEstado()).isEqualTo(EstadoReserva.CONFIRMADA);
    }

    /** Decisión 0008, punto 6: la reevaluación nunca devuelve una CONFIRMADA a CONDICIONAL. */
    @Test
    void unaConfirmadaSigueConfirmadaConCualquierResultadoQueNoCancele() {
        for (ResultadoEvaluacion resultado : List.of(climaFactible(), climaNoCumple(), climaFueraDeAlcance(), openMeteoCaido())) {
            Reserva reserva = existe(EstadoReserva.CONFIRMADA, LEJOS);
            elClimaDa(resultado);

            reevaluar();

            assertThat(reserva.getEstado()).as(resultado.veredicto().name()).isEqualTo(EstadoReserva.CONFIRMADA);
        }
    }

    // --- R14 -------------------------------------------------------------------------------------

    /** Dominio §5 y C.9: a exactamente 24 h ya se aplica la cancelación. */
    @ParameterizedTest
    @ValueSource(strings = { "PT24H", "PT23H59M", "PT23H", "PT1H" })
    void conVeinticuatroHorasOMenosCancelaPorClima(Duration anticipacion) {
        Reserva reserva = existe(EstadoReserva.CONFIRMADA, anticipacion);
        elClimaDa(climaNoCumple());

        reevaluar();

        assertThat(reserva.getEstado()).isEqualTo(EstadoReserva.CANCELADA);
        assertThat(reserva.getMotivoCancelacion()).isEqualTo(MotivoCancelacion.CLIMA);
        assertThat(reserva.getUltimaEvaluacion().codigo()).isEqualTo("R11_CLIMA_DESFAVORABLE");
        assertThat(reserva.getUltimoAviso().mensaje()).isEqualTo(ReevaluadorReserva.AVISO_CLIMA);
    }

    @ParameterizedTest
    @ValueSource(strings = { "PT24H1S", "PT25H", "P3D" })
    void conMasDeVeinticuatroHorasSoloAdvierte(Duration anticipacion) {
        Reserva reserva = existe(EstadoReserva.CONFIRMADA, anticipacion);
        elClimaDa(climaNoCumple());

        reevaluar();

        assertThat(reserva.getEstado()).isEqualTo(EstadoReserva.CONFIRMADA);
        assertThat(reserva.getMotivoCancelacion()).isNull();
        assertThat(reserva.getAdvertencias()).containsExactly(Advertencia.CLIMA_DESFAVORABLE);
        assertThat(reserva.getUltimoAviso().mensaje())
                .isEqualTo("Cambiaron las advertencias de tu reserva: pronóstico desfavorable que todavía puede cambiar");
    }

    /** Tabla de §11: una CONDICIONAL también se cancela por CLIMA. */
    @Test
    void unaCondicionalTambienCancelaPorClimaEnLasUltimas24Horas() {
        Reserva reserva = condicionalConElCieloVerificado(Duration.ofHours(24));
        elClimaDa(climaNoCumple());

        reevaluar();

        assertThat(reserva.getEstado()).isEqualTo(EstadoReserva.CANCELADA);
        assertThat(reserva.getMotivoCancelacion()).isEqualTo(MotivoCancelacion.CLIMA);
    }

    /** No se confirma: el clima se verificó, pero no cumple. */
    @Test
    void unaCondicionalConElClimaMalAMasDe24HorasSigueCondicionalConLaAdvertencia() {
        Reserva reserva = condicionalConElCieloVerificado(LEJOS);
        elClimaDa(climaNoCumple());

        reevaluar();

        assertThat(reserva.getEstado()).isEqualTo(EstadoReserva.CONDICIONAL);
        assertThat(reserva.getAdvertencias()).containsExactly(Advertencia.CLIMA_DESFAVORABLE);
    }

    /** El parámetro manda, no un 24 fijo en el código. */
    @Test
    void laVentanaDeCancelacionSaleDelParametro() {
        reevaluador = new ReevaluadorReserva(consultas, comandos, evaluador, avisos,
                new ReevaluacionProperties(12), new FactibilidadProperties(25, new FactibilidadProperties.Sol(-18, -6),
                        new FactibilidadProperties.Luna(50, 0), new FactibilidadProperties.Clima(40, 85), 30,
                        new FactibilidadProperties.Cache(60), 16), new TransactionTemplate(transacciones));
        Reserva reserva = existe(EstadoReserva.CONFIRMADA, Duration.ofHours(13));
        elClimaDa(climaNoCumple());

        reevaluar();

        assertThat(reserva.getEstado()).isEqualTo(EstadoReserva.CONFIRMADA);
    }

    // --- Proceso B, paso 4 y C.5: advertencias ---------------------------------------------------

    @Test
    void siAparecenAdvertenciasLaReservaSigueIgualYSeAvisa() {
        Reserva reserva = existe(EstadoReserva.CONFIRMADA, LEJOS);
        elClimaDa(climaFactible(Advertencia.RIESGO_ROCIO));

        reevaluar();

        assertThat(reserva.getEstado()).isEqualTo(EstadoReserva.CONFIRMADA);
        assertThat(reserva.getAdvertencias()).containsExactly(Advertencia.RIESGO_ROCIO);
        assertThat(reserva.getUltimoAviso().mensaje())
                .isEqualTo("Cambiaron las advertencias de tu reserva: riesgo de rocío por la humedad");
    }

    /** C.5: se avisa solo si cambió el conjunto. La evaluación se actualiza igual. */
    @Test
    void siElConjuntoNoCambiaNoSeAvisa() {
        Reserva reserva = conAdvertencias(EstadoReserva.CONFIRMADA, LEJOS, Advertencia.RIESGO_ROCIO);
        elClimaDa(climaFactible(Advertencia.RIESGO_ROCIO));

        reevaluar();

        assertThat(reserva.getUltimoAviso()).isNull();
        assertThat(reserva.getUltimaEvaluacion().evaluadoEn()).isEqualTo(EVALUADO);
    }

    /** C.5: la que ya no corresponde se quita, y eso también cambia el conjunto. */
    @ParameterizedTest
    @EnumSource(value = Advertencia.class, names = { "RIESGO_ROCIO", "CLIMA_DESFAVORABLE", "ESTADO_NO_CONFIRMADO" })
    void laAdvertenciaQueYaNoCorrespondeSeQuitaYSeAvisa(Advertencia advertencia) {
        Reserva reserva = conAdvertencias(EstadoReserva.CONFIRMADA, LEJOS, advertencia);
        elClimaDa(climaFactible());

        reevaluar();

        assertThat(reserva.getAdvertencias()).isEmpty();
        assertThat(reserva.getUltimoAviso().mensaje()).isEqualTo("Tu reserva ya no tiene advertencias");
    }

    @Test
    void conElClimaOtraVezMalSiLaAdvertenciaYaEstabaNoSeVuelveAAvisar() {
        Reserva reserva = conAdvertencias(EstadoReserva.CONFIRMADA, LEJOS, Advertencia.CLIMA_DESFAVORABLE);
        elClimaDa(climaNoCumple());

        reevaluar();

        assertThat(reserva.getAdvertencias()).containsExactly(Advertencia.CLIMA_DESFAVORABLE);
        assertThat(reserva.getUltimoAviso()).isNull();
    }

    // --- El texto del aviso de advertencias (documento 18) ---------------------------------------

    /**
     * Si alguien agrega un valor a Advertencia sin su frase, el aviso sale igual con el nombre (el default de frase),
     * pero este test falla para que la sume en ReevaluadorReserva.frase.
     */
    @ParameterizedTest
    @EnumSource(Advertencia.class)
    void cadaAdvertenciaTieneSuFraseYNoElNombreDelEnum(Advertencia advertencia) {
        assertThat(ReevaluadorReserva.frase(advertencia)).isNotBlank().isNotEqualTo(advertencia.name());
    }

    @Test
    void dosAdvertenciasSeUnenConY() {
        assertThat(ReevaluadorReserva.mensajeDeAdvertencias(
                EnumSet.of(Advertencia.CIELO_SIN_VERIFICAR, Advertencia.CLIMA_SIN_VERIFICAR)))
                .isEqualTo("Cambiaron las advertencias de tu reserva: falta verificar el cielo y falta verificar el clima");
    }

    /**
     * Las cinco juntas, en el orden del enum, con comas e "y" antes de la última. Es el aviso más largo posible:
     * 213 caracteres, y aviso_mensaje es un varchar(255), el largo por defecto de @Column (documento 16, sección 4.1).
     */
    @Test
    void lasCincoAdvertenciasEnElOrdenDelEnumEntranEnLaColumna() {
        String mensaje = ReevaluadorReserva.mensajeDeAdvertencias(EnumSet.allOf(Advertencia.class));

        assertThat(mensaje).isEqualTo("Cambiaron las advertencias de tu reserva: riesgo de rocío por la humedad, "
                + "pronóstico desfavorable que todavía puede cambiar, falta verificar el cielo, falta verificar el clima "
                + "y no se pudo actualizar el pronóstico");
        assertThat(mensaje).hasSize(213).hasSizeLessThanOrEqualTo(255);
    }

    @Test
    void sinAdvertenciasElAvisoDiceQueYaNoTiene() {
        assertThat(ReevaluadorReserva.mensajeDeAdvertencias(EnumSet.noneOf(Advertencia.class)))
                .isEqualTo("Tu reserva ya no tiene advertencias");
    }

    // --- Dominio §8: Open-Meteo no responde ------------------------------------------------------

    /** Nunca se cancela por falta de datos, ni a menos de 24 h. Se mantiene la última evaluación. */
    @Test
    void conOpenMeteoCaidoNoCancelaYMantieneLaUltimaEvaluacion() {
        Reserva reserva = conAdvertencias(EstadoReserva.CONFIRMADA, CERCA, Advertencia.RIESGO_ROCIO);
        var ultima = reserva.getUltimaEvaluacion();
        elClimaDa(openMeteoCaido());

        reevaluar();

        assertThat(reserva.getEstado()).isEqualTo(EstadoReserva.CONFIRMADA);
        assertThat(reserva.getUltimaEvaluacion()).isEqualTo(ultima);
        assertThat(reserva.getAdvertencias())
                .containsExactlyInAnyOrder(Advertencia.RIESGO_ROCIO, Advertencia.ESTADO_NO_CONFIRMADO);
        assertThat(reserva.getUltimoAviso().mensaje()).isEqualTo(
                "Cambiaron las advertencias de tu reserva: riesgo de rocío por la humedad y no se pudo actualizar el pronóstico");
    }

    /** Si el clima venía mal, la excepción de R15 se conserva: "se mantiene la última evaluación". */
    @Test
    void conOpenMeteoCaidoConservaClimaDesfavorable() {
        Reserva reserva = conAdvertencias(EstadoReserva.CONFIRMADA, CERCA, Advertencia.CLIMA_DESFAVORABLE);
        elClimaDa(openMeteoCaido());

        reevaluar();

        assertThat(reserva.getAdvertencias())
                .containsExactlyInAnyOrder(Advertencia.CLIMA_DESFAVORABLE, Advertencia.ESTADO_NO_CONFIRMADO);
    }

    /** Se avisa una vez: en la vuelta siguiente el conjunto ya es el mismo. */
    @Test
    void conOpenMeteoCaidoDosVecesSeguidasNoVuelveAAvisar() {
        Reserva reserva = conAdvertencias(EstadoReserva.CONFIRMADA, LEJOS, Advertencia.ESTADO_NO_CONFIRMADO);
        elClimaDa(openMeteoCaido());

        reevaluar();

        assertThat(reserva.getAdvertencias()).containsExactly(Advertencia.ESTADO_NO_CONFIRMADO);
        assertThat(reserva.getUltimoAviso()).isNull();
    }

    /** Una CONFIRMADA ya se verificó una vez: lo que corresponde es ESTADO_NO_CONFIRMADO. */
    @Test
    void conOpenMeteoCaidoUnaConfirmadaNoLlevaClimaSinVerificar() {
        Reserva reserva = existe(EstadoReserva.CONFIRMADA, LEJOS);
        elClimaDa(openMeteoCaido());

        reevaluar();

        assertThat(reserva.getAdvertencias()).doesNotContain(Advertencia.CLIMA_SIN_VERIFICAR);
    }

    @Test
    void conOpenMeteoCaidoUnaCondicionalDentroDelAlcanceSumaLaAdvertenciaYConservaLaSuya() {
        Reserva reserva = conAdvertencias(EstadoReserva.CONDICIONAL, LEJOS, Advertencia.CLIMA_SIN_VERIFICAR);
        elClimaDa(openMeteoCaido());

        reevaluar();

        assertThat(reserva.getEstado()).isEqualTo(EstadoReserva.CONDICIONAL);
        assertThat(reserva.getAdvertencias())
                .containsExactlyInAnyOrder(Advertencia.CLIMA_SIN_VERIFICAR, Advertencia.ESTADO_NO_CONFIRMADO);
    }

    /** C.5: fuera del alcance no hay nada que confirmar. El fin a 16 días justos todavía está dentro. */
    @Test
    void conOpenMeteoCaidoUnTurnoFueraDelAlcanceNoLlevaEstadoNoConfirmado() {
        Reserva reserva = condicionalConElCieloVerificado(Duration.ofDays(16));
        elClimaDa(openMeteoCaido());

        reevaluar();

        assertThat(reserva.getAdvertencias()).isEmpty();
        assertThat(reserva.getUltimoAviso()).isNull();
    }

    @Test
    void conOpenMeteoCaidoElTurnoQueTerminaJustoEnElAlcanceLlevaEstadoNoConfirmado() {
        Reserva reserva = condicionalConElCieloVerificado(Duration.ofDays(16).minusHours(1));
        elClimaDa(openMeteoCaido());

        reevaluar();

        assertThat(reserva.getAdvertencias()).containsExactly(Advertencia.ESTADO_NO_CONFIRMADO);
    }

    /** La evaluación guardada decía CIELO_SIN_VERIFICAR, que ya no es cierto: se reemplaza. */
    @Test
    void siElCieloSeVerificaConOpenMeteoCaidoLaEvaluacionLoDice() {
        Reserva reserva = existe(EstadoReserva.CONDICIONAL, LEJOS);
        when(evaluador.evaluarCielo(any())).thenReturn(cieloVerificado());
        elClimaDa(openMeteoCaido());

        reevaluar();

        assertThat(reserva.getEstado()).isEqualTo(EstadoReserva.CONDICIONAL);
        assertThat(reserva.getAdvertencias()).containsExactly(Advertencia.ESTADO_NO_CONFIRMADO);
        assertThat(reserva.getUltimaEvaluacion().veredicto()).isEqualTo(Veredicto.CLIMA_SIN_VERIFICAR);
    }

    @Test
    void conAmbasApisCaidasMantieneElVeredictoDelCieloYConservaSuAdvertencia() {
        Reserva reserva = existe(EstadoReserva.CONDICIONAL, LEJOS);
        when(evaluador.evaluarCielo(any())).thenReturn(horizonsCaido());
        elClimaDa(openMeteoCaido());

        reevaluar();

        assertThat(reserva.getEstado()).isEqualTo(EstadoReserva.CONDICIONAL);
        assertThat(reserva.getAdvertencias())
                .containsExactlyInAnyOrder(Advertencia.CIELO_SIN_VERIFICAR, Advertencia.ESTADO_NO_CONFIRMADO);
        assertThat(reserva.getUltimaEvaluacion().veredicto()).isEqualTo(Veredicto.CIELO_SIN_VERIFICAR);
    }

    // --- Fuera del alcance del pronóstico (R12) --------------------------------------------------

    @Test
    void fueraDelAlcanceUnaCondicionalSigueCondicionalSinAdvertenciasDeClima() {
        Reserva reserva = conAdvertencias(EstadoReserva.CONDICIONAL, LEJOS, Advertencia.CLIMA_SIN_VERIFICAR);
        elClimaDa(climaFueraDeAlcance());

        reevaluar();

        assertThat(reserva.getEstado()).isEqualTo(EstadoReserva.CONDICIONAL);
        assertThat(reserva.getAdvertencias()).isEmpty();
        assertThat(reserva.getUltimaEvaluacion().veredicto()).isEqualTo(Veredicto.CLIMA_FUERA_DE_ALCANCE);
    }

    @Test
    void fueraDelAlcanceConElCieloPendienteElVeredictoEsElDelCielo() {
        Reserva reserva = existe(EstadoReserva.CONDICIONAL, LEJOS);
        when(evaluador.evaluarCielo(any())).thenReturn(horizonsCaido());
        elClimaDa(climaFueraDeAlcance());

        reevaluar();

        assertThat(reserva.getAdvertencias()).containsExactly(Advertencia.CIELO_SIN_VERIFICAR);
        assertThat(reserva.getUltimaEvaluacion().veredicto()).isEqualTo(Veredicto.CIELO_SIN_VERIFICAR);
    }

    /** No hubo evaluación del clima: no se recalcula nada (decisión 0017, punto 8). */
    @Test
    void fueraDelAlcanceUnaConfirmadaNoCambia() {
        Reserva reserva = conAdvertencias(EstadoReserva.CONFIRMADA, LEJOS, Advertencia.RIESGO_ROCIO);
        var ultima = reserva.getUltimaEvaluacion();
        elClimaDa(climaFueraDeAlcance());

        reevaluar();

        assertThat(reserva.getAdvertencias()).containsExactly(Advertencia.RIESGO_ROCIO);
        assertThat(reserva.getUltimaEvaluacion()).isEqualTo(ultima);
        assertThat(reserva.getUltimoAviso()).isNull();
    }

    // --- Errores ---------------------------------------------------------------------------------

    /** La atrapa ReevaluacionService. Acá tiene que salir antes del guardado, así la base no cambia. */
    @Test
    void unErrorDelEvaluadorSaleSinTocarLaReserva() {
        Reserva reserva = existe(EstadoReserva.CONFIRMADA, CERCA);
        when(evaluador.evaluarClima(any())).thenThrow(new IllegalStateException("Falla de prueba"));

        assertThatThrownBy(this::reevaluar).isInstanceOf(IllegalStateException.class);

        assertThat(reserva.getEstado()).isEqualTo(EstadoReserva.CONFIRMADA);
        assertThat(reserva.getUltimoAviso()).isNull();
        verifyNoInteractions(comandos);
    }

    // --- Guardado (decisión 0020, punto 5) ---------------------------------------------------------

    /** Primero el evaluador, sin transacción; después, en una sola, el save y recién ahí el aviso. */
    @Test
    void evaluaPrimeroYDespuesGuardaYAvisaEnUnaSolaTransaccion() {
        Reserva reserva = condicionalConElCieloVerificado(LEJOS);
        elClimaDa(climaFactible());

        reevaluar();

        InOrder orden = inOrder(evaluador, transacciones, comandos, avisos);
        orden.verify(evaluador).evaluarClima(any());
        orden.verify(transacciones).getTransaction(any());
        orden.verify(comandos).guardar(reserva);
        orden.verify(avisos).avisarSocio(reserva, ReevaluadorReserva.AVISO_CONFIRMADA);
        orden.verify(transacciones).commit(any());
    }

    /** Si @Version rechaza el guardado, el socio no recibe el aviso de algo que no se guardó, y la excepción sale. */
    @Test
    void siElGuardadoChocaPorVersionNoAvisaYSale() {
        condicionalConElCieloVerificado(LEJOS);
        elClimaDa(climaFactible());
        when(comandos.guardar(any())).thenThrow(new ObjectOptimisticLockingFailureException(Reserva.class, ID));

        assertThatThrownBy(this::reevaluar).isInstanceOf(ObjectOptimisticLockingFailureException.class);

        verify(avisos, never()).avisarSocio(any(), any());
        verify(transacciones).rollback(any());
    }
}
