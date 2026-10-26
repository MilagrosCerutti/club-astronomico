package ar.edu.utn.frc.club.observaciones.factibilidad;

import java.time.Clock;
import java.util.List;

import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/**
 * FALSA (plan 2.5; decisión 0005, punto 6): todo es factible, sin advertencias y con cielo y clima verificados.
 * Se borra cuando C escriba la real con @Profile("!fake").
 */
@Component
@Profile("fake")
public class FakeEvaluadorFactibilidad implements EvaluadorFactibilidad {

    private final Clock reloj;

    public FakeEvaluadorFactibilidad(Clock reloj) {
        this.reloj = reloj;
    }

    @Override
    public ResultadoEvaluacion evaluar(ContextoEvaluacion contexto) {
        return factible();
    }

    @Override
    public ResultadoEvaluacion evaluarCielo(ContextoEvaluacion contexto) {
        return factible();
    }

    @Override
    public ResultadoEvaluacion evaluarClima(ContextoEvaluacion contexto) {
        return factible();
    }

    private ResultadoEvaluacion factible() {
        return new ResultadoEvaluacion(Veredicto.FACTIBLE, null, null, null, List.of(), true, true, reloj.instant());
    }
}
