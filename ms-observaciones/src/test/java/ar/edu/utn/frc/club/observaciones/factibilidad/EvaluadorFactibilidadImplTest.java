package ar.edu.utn.frc.club.observaciones.factibilidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.ResourceAccessException;
import ar.edu.utn.frc.club.commons.tiempo.FranjaHoraria;
import ar.edu.utn.frc.club.observaciones.catalogo.CategoriaObservacion;
import ar.edu.utn.frc.club.observaciones.catalogo.FuenteObjeto;
import ar.edu.utn.frc.club.observaciones.catalogo.ObjetoCeleste;
import ar.edu.utn.frc.club.observaciones.catalogo.ObjetoCelesteRepository;
import ar.edu.utn.frc.club.observaciones.catalogo.SitioObservacion;
import ar.edu.utn.frc.club.observaciones.catalogo.SitioObservacionRepository;
import ar.edu.utn.frc.club.observaciones.externo.astro.CalculadoraCoordenadas;
import ar.edu.utn.frc.club.observaciones.externo.horizons.CoordenadasSitio;
import ar.edu.utn.frc.club.observaciones.externo.horizons.ErrorRespuestaExterna;
import ar.edu.utn.frc.club.observaciones.externo.horizons.Posicion;
import ar.edu.utn.frc.club.observaciones.externo.horizons.ProveedorEfemerides;
import ar.edu.utn.frc.club.observaciones.externo.openmeteo.ErrorPronosticoExterno;
import ar.edu.utn.frc.club.observaciones.externo.openmeteo.MuestraClima;
import ar.edu.utn.frc.club.observaciones.externo.openmeteo.OpenMeteoClient;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;

class EvaluadorFactibilidadImplTest {
    private static final Instant INICIO = Instant.parse("2026-10-20T08:30:00Z");
    private static final FactibilidadProperties PARAMETROS = new FactibilidadProperties(25,
            new FactibilidadProperties.Sol(-18, -6), new FactibilidadProperties.Luna(50, 0),
            new FactibilidadProperties.Clima(40, 85), 30,
            new FactibilidadProperties.Cache(60), 16);
    private final ObjetoCelesteRepository objetos = mock(ObjetoCelesteRepository.class);
    private final SitioObservacionRepository sitios = mock(SitioObservacionRepository.class);
    private final ProveedorEfemerides efemerides = mock(ProveedorEfemerides.class);
    private final OpenMeteoClient clima = mock(OpenMeteoClient.class);
    private final CalculadoraCoordenadas calculadora = mock(CalculadoraCoordenadas.class);
    private EvaluadorFactibilidadImpl evaluador;

    @BeforeEach
    void preparar() {
        when(sitios.findById(1L)).thenReturn(Optional.of(new SitioObservacion("Córdoba", -31.4, -64.2, 400)));
        evaluador = new EvaluadorFactibilidadImpl(objetos, sitios, efemerides, clima, calculadora,
                List.of(new AlturaMinima(PARAMETROS), new SolBajoHorizonte(PARAMETROS),
                        new LunaFavorable(PARAMETROS), new ClimaAceptable(PARAMETROS)),
                PARAMETROS, Clock.fixed(INICIO, ZoneOffset.UTC));
    }

    @Test
    void unTurnoQueCruzaMedianocheUsaLasDosFilasHorarias() {
        Instant primeraHora = Instant.parse("2026-10-20T23:00:00Z");
        Instant segundaHora = Instant.parse("2026-10-21T00:00:00Z");
        when(clima.pronostico(any())).thenReturn(List.of(new MuestraClima(primeraHora, 40, 20, 84),
                new MuestraClima(segundaHora, 30, 20, 85)));

        ResultadoEvaluacion resultado = evaluador.evaluarClima(new ContextoEvaluacion(null, 1L,
                new FranjaHoraria(Instant.parse("2026-10-20T23:30:00Z"),
                        Instant.parse("2026-10-21T00:30:00Z")), 20));

        assertThat(resultado.veredicto()).isEqualTo(Veredicto.FACTIBLE);
        assertThat(resultado.climaVerificado()).isTrue();
        assertThat(resultado.advertencias()).containsExactly(Advertencia.RIESGO_ROCIO);
    }

    @Test
    void unPronosticoSinFilasHastaElFinQuedaFueraDeAlcance() {
        when(clima.pronostico(any())).thenReturn(List.of(
                new MuestraClima(Instant.parse("2026-10-20T10:00:00Z"), 20, 10, 50)));

        ResultadoEvaluacion resultado = evaluador.evaluarClima(new ContextoEvaluacion(null, 1L,
                new FranjaHoraria(Instant.parse("2026-10-20T10:30:00Z"),
                        Instant.parse("2026-10-20T12:00:00Z")), 20));

        assertThat(resultado.veredicto()).isEqualTo(Veredicto.CLIMA_FUERA_DE_ALCANCE);
        assertThat(resultado.climaVerificado()).isFalse();
    }

    @Test
    void unaFallaDelPronosticoDejaClimaSinVerificar() {
        when(clima.pronostico(any())).thenThrow(new ErrorPronosticoExterno("API no disponible"));

        ResultadoEvaluacion resultado = evaluador.evaluarClima(new ContextoEvaluacion(null, 1L,
                new FranjaHoraria(INICIO, INICIO.plusSeconds(3600)), 20));

        assertThat(resultado.veredicto()).isEqualTo(Veredicto.CLIMA_SIN_VERIFICAR);
        assertThat(resultado.advertencias()).containsExactly(Advertencia.CLIMA_SIN_VERIFICAR);
    }

    @Test
    void unTimeoutDeOpenMeteoDejaElClimaSinVerificar() {
        when(clima.pronostico(any())).thenThrow(new ResourceAccessException("Read timed out"));

        ResultadoEvaluacion resultado = evaluador.evaluarClima(new ContextoEvaluacion(null, 1L,
                new FranjaHoraria(INICIO, INICIO.plusSeconds(3600)), 20));

        assertThat(resultado.veredicto()).isEqualTo(Veredicto.CLIMA_SIN_VERIFICAR);
        assertThat(resultado.advertencias()).containsExactly(Advertencia.CLIMA_SIN_VERIFICAR);
        assertThat(resultado.climaVerificado()).isFalse();
    }

    @Test
    void unaFallaDeHorizonsDejaElCieloSinVerificar() {
        when(objetos.findById(7L)).thenReturn(Optional.of(new ObjetoCeleste("Marte", FuenteObjeto.HORIZONS,
                CategoriaObservacion.BRILLANTE, "499", null, null)));
        when(efemerides.posiciones(eq("499"), any(CoordenadasSitio.class), eq(INICIO),
                eq(INICIO.plusSeconds(3600)), eq(30))).thenThrow(new ErrorRespuestaExterna("No hay $$SOE"));

        ResultadoEvaluacion resultado = evaluador.evaluarCielo(new ContextoEvaluacion(7L, 1L,
                new FranjaHoraria(INICIO, INICIO.plusSeconds(3600)), 20));

        assertThat(resultado.veredicto()).isEqualTo(Veredicto.CIELO_SIN_VERIFICAR);
        assertThat(resultado.advertencias()).containsExactly(Advertencia.CIELO_SIN_VERIFICAR);
    }

    @Test
    void circuitoAbiertoDeHorizonsDejaElCieloSinVerificar() {
        CircuitBreaker circuito = CircuitBreaker.of("horizons-abierto", CircuitBreakerConfig.ofDefaults());
        circuito.transitionToOpenState();
        when(objetos.findById(7L)).thenReturn(Optional.of(new ObjetoCeleste("Marte", FuenteObjeto.HORIZONS,
                CategoriaObservacion.BRILLANTE, "499", null, null)));
        when(efemerides.posiciones(eq("499"), any(CoordenadasSitio.class), eq(INICIO),
                eq(INICIO.plusSeconds(3600)), eq(30)))
                .thenThrow(CallNotPermittedException.createCallNotPermittedException(circuito));

        ResultadoEvaluacion resultado = evaluador.evaluarCielo(new ContextoEvaluacion(7L, 1L,
                new FranjaHoraria(INICIO, INICIO.plusSeconds(3600)), 20));

        assertThat(resultado.veredicto()).isEqualTo(Veredicto.CIELO_SIN_VERIFICAR);
        assertThat(resultado.advertencias()).containsExactly(Advertencia.CIELO_SIN_VERIFICAR);
    }

    @Test
    void circuitoAbiertoDeOpenMeteoDejaElClimaSinVerificar() {
        CircuitBreaker circuito = CircuitBreaker.of("openmeteo-abierto", CircuitBreakerConfig.ofDefaults());
        circuito.transitionToOpenState();
        when(clima.pronostico(any()))
                .thenThrow(CallNotPermittedException.createCallNotPermittedException(circuito));

        ResultadoEvaluacion resultado = evaluador.evaluarClima(new ContextoEvaluacion(null, 1L,
                new FranjaHoraria(INICIO, INICIO.plusSeconds(3600)), 20));

        assertThat(resultado.veredicto()).isEqualTo(Veredicto.CLIMA_SIN_VERIFICAR);
        assertThat(resultado.advertencias()).containsExactly(Advertencia.CLIMA_SIN_VERIFICAR);
    }

    @Test
    void verificaMuestrasDeObjetoYSolYNoConsultaLunaParaObjetoBrillante() {
        when(objetos.findById(7L)).thenReturn(Optional.of(new ObjetoCeleste("Marte", FuenteObjeto.HORIZONS,
                CategoriaObservacion.BRILLANTE, "499", null, null)));
        List<Posicion> objeto = List.of(new Posicion(INICIO, 30, 0, 50),
                new Posicion(INICIO.plusSeconds(1800), 30.5, 0, 50),
                new Posicion(INICIO.plusSeconds(3600), 31, 0, 50));
        List<Posicion> sol = List.of(new Posicion(INICIO, -10, 0, 0),
                new Posicion(INICIO.plusSeconds(1800), -10.5, 0, 0),
                new Posicion(INICIO.plusSeconds(3600), -11, 0, 0));
        when(efemerides.posiciones(eq("499"), any(CoordenadasSitio.class), eq(INICIO),
                eq(INICIO.plusSeconds(3600)), eq(30))).thenReturn(objeto);
        when(efemerides.posiciones(eq("10"), any(CoordenadasSitio.class), eq(INICIO),
                eq(INICIO.plusSeconds(3600)), eq(30))).thenReturn(sol);

        ResultadoEvaluacion resultado = evaluador.evaluarCielo(new ContextoEvaluacion(7L, 1L,
                new FranjaHoraria(INICIO, INICIO.plusSeconds(3600)), 20));

        assertThat(resultado.veredicto()).isEqualTo(Veredicto.FACTIBLE);
        assertThat(resultado.cieloVerificado()).isTrue();
        verify(efemerides).posiciones(eq("499"), any(CoordenadasSitio.class), eq(INICIO),
                eq(INICIO.plusSeconds(3600)), eq(30));
        verify(efemerides).posiciones(eq("10"), any(CoordenadasSitio.class), eq(INICIO),
                eq(INICIO.plusSeconds(3600)), eq(30));
        verify(efemerides, never()).posiciones(eq("301"), any(CoordenadasSitio.class), any(), any(), anyInt());
    }
}
