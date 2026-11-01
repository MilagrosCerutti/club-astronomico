package ar.edu.utn.frc.club.observaciones.factibilidad;

import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import ar.edu.utn.frc.club.observaciones.catalogo.CategoriaObservacion;
import ar.edu.utn.frc.club.observaciones.externo.horizons.Posicion;

/** R9: el Sol queda debajo del límite de la categoría durante todo el turno. */
@Component
@Order(9)
public class SolBajoHorizonte implements ReglaFactibilidad {
    private final FactibilidadProperties parametros;

    public SolBajoHorizonte(FactibilidadProperties parametros) { this.parametros = parametros; }

    @Override public DatoRegla requiere() { return DatoRegla.SOL; }
    @Override public TipoRegla tipo() { return TipoRegla.CIELO; }
    @Override public boolean aplicaA(CategoriaObservacion categoria) { return true; }

    @Override
    public EvaluacionRegla evaluar(ContextoRegla contexto) {
        double limite = contexto.objeto().getCategoria() == CategoriaObservacion.CIELO_PROFUNDO
                ? parametros.sol().maxCieloProfundoGrados() : parametros.sol().maxBrillanteGrados();
        Posicion critica = contexto.posicionesSol().stream()
                .filter(p -> p.elevacionGrados() >= limite)
                .findFirst().orElse(null);
        if (critica != null) {
            return new EvaluacionRegla(ResultadoRegla.RECHAZO, "R9", "R9_SOL_ALTO",
                    "El Sol debe estar por debajo de " + limite + "° durante todo el turno; tuvo "
                            + critica.elevacionGrados() + "° a " + critica.instante());
        }
        return new EvaluacionRegla(ResultadoRegla.OK, "R9", null, null);
    }
}