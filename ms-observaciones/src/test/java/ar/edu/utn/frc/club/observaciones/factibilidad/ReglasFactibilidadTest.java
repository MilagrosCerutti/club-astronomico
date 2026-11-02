package ar.edu.utn.frc.club.observaciones.factibilidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import ar.edu.utn.frc.club.commons.tiempo.FranjaHoraria;
import ar.edu.utn.frc.club.observaciones.catalogo.CategoriaObservacion;
import ar.edu.utn.frc.club.observaciones.catalogo.ObjetoCeleste;
import ar.edu.utn.frc.club.observaciones.externo.horizons.Posicion;
import ar.edu.utn.frc.club.observaciones.externo.openmeteo.MuestraClima;

class ReglasFactibilidadTest {
    private static final Instant INSTANTE = Instant.parse("2026-10-20T08:30:00Z");
    private static final FactibilidadProperties PARAMETROS = new FactibilidadProperties(25,
            new FactibilidadProperties.Sol(-18, -6), new FactibilidadProperties.Luna(50, 0),
            new FactibilidadProperties.Clima(40, 85), 30,
            new FactibilidadProperties.Cache(60), 16);
    private static final FranjaHoraria FRANJA = new FranjaHoraria(INSTANTE, INSTANTE.plusSeconds(3600));

    @Test
    void r8RechazaElLimiteYAceptaUnaElevacionMayor() {
        AlturaMinima regla = new AlturaMinima(PARAMETROS);
        assertThat(regla.evaluar(contexto(objeto(CategoriaObservacion.BRILLANTE),
                List.of(posicion(25, 0, 0)), List.of(), List.of(), List.of())).estado())
                .isEqualTo(ResultadoRegla.RECHAZO);
        assertThat(regla.evaluar(contexto(objeto(CategoriaObservacion.BRILLANTE),
                List.of(posicion(25.01, 0, 0)), List.of(), List.of(), List.of())).estado())
                .isEqualTo(ResultadoRegla.OK);
    }

    @Test
    void r9UsaElLimiteDeCadaCategoriaYRechazaLaIgualdad() {
        SolBajoHorizonte regla = new SolBajoHorizonte(PARAMETROS);
        assertThat(evaluarSol(regla, CategoriaObservacion.CIELO_PROFUNDO, -18).estado())
                .isEqualTo(ResultadoRegla.RECHAZO);
        assertThat(evaluarSol(regla, CategoriaObservacion.CIELO_PROFUNDO, -18.01).estado())
                .isEqualTo(ResultadoRegla.OK);
        assertThat(evaluarSol(regla, CategoriaObservacion.BRILLANTE, -18).estado())
                .isEqualTo(ResultadoRegla.OK);
        assertThat(evaluarSol(regla, CategoriaObservacion.CIELO_PROFUNDO, -6).estado())
                .isEqualTo(ResultadoRegla.RECHAZO);
        assertThat(evaluarSol(regla, CategoriaObservacion.BRILLANTE, -6).estado())
                .isEqualTo(ResultadoRegla.RECHAZO);
        assertThat(evaluarSol(regla, CategoriaObservacion.BRILLANTE, -6.01).estado())
                .isEqualTo(ResultadoRegla.OK);
    }

    @Test
    void r10RechazaSoloLunaSobreElHorizonteConMasDelCincuentaPorCiento() {
        LunaFavorable regla = new LunaFavorable(PARAMETROS);
        ObjetoCeleste profundo = objeto(CategoriaObservacion.CIELO_PROFUNDO);
        assertThat(regla.evaluar(contexto(profundo, List.of(), List.of(),
                List.of(posicion(1, 0, 51)), List.of())).estado()).isEqualTo(ResultadoRegla.RECHAZO);
        assertThat(regla.evaluar(contexto(profundo, List.of(), List.of(),
                List.of(posicion(-1, 0, 51)), List.of())).estado()).isEqualTo(ResultadoRegla.OK);
        assertThat(regla.evaluar(contexto(profundo, List.of(), List.of(),
                List.of(posicion(1, 0, 50)), List.of())).estado()).isEqualTo(ResultadoRegla.OK);
    }

    @Test
    void r11UsaPeorValorYRespetaLosLimites() {
        ClimaAceptable regla = new ClimaAceptable(PARAMETROS);
        List<MuestraClima> dentro = List.of(new MuestraClima(INSTANTE, 20, 10, 50),
                new MuestraClima(INSTANTE.plusSeconds(3600), 40, 20, 84));
        assertThat(regla.evaluar(contexto(null, List.of(), List.of(), List.of(), dentro)).estado())
                .isEqualTo(ResultadoRegla.OK);

        List<MuestraClima> rocío = List.of(new MuestraClima(INSTANTE, 20, 10, 85));
        assertThat(regla.evaluar(contexto(null, List.of(), List.of(), List.of(), rocío)).estado())
                .isEqualTo(ResultadoRegla.ADVERTENCIA);

        List<MuestraClima> nublado = List.of(new MuestraClima(INSTANTE, 40.01, 10, 50));
        assertThat(regla.evaluar(contexto(null, List.of(), List.of(), List.of(), nublado)).codigo())
                .isEqualTo("R11_CLIMA_DESFAVORABLE");

        List<MuestraClima> ventoso = List.of(new MuestraClima(INSTANTE, 20, 20.01, 50));
        assertThat(regla.evaluar(contexto(null, List.of(), List.of(), List.of(), ventoso)).estado())
                .isEqualTo(ResultadoRegla.RECHAZO);
    }

    private static EvaluacionRegla evaluarSol(SolBajoHorizonte regla, CategoriaObservacion categoria,
            double elevacion) {
        return regla.evaluar(contexto(objeto(categoria), List.of(), List.of(posicion(elevacion, 0, 0)),
                List.of(), List.of()));
    }

    private static ContextoRegla contexto(ObjetoCeleste objeto, List<Posicion> posicionesObjeto,
            List<Posicion> sol, List<Posicion> luna, List<MuestraClima> clima) {
        return new ContextoRegla(objeto, null, FRANJA, 20, posicionesObjeto, sol, luna, clima);
    }

    private static ObjetoCeleste objeto(CategoriaObservacion categoria) {
        ObjetoCeleste objeto = mock(ObjetoCeleste.class);
        when(objeto.getCategoria()).thenReturn(categoria);
        when(objeto.getNombre()).thenReturn("Marte");
        return objeto;
    }

    private static Posicion posicion(double elevacion, double azimut, double iluminacion) {
        return new Posicion(INSTANTE, elevacion, azimut, iluminacion);
    }
}
