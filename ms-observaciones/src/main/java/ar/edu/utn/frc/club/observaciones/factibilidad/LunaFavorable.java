package ar.edu.utn.frc.club.observaciones.factibilidad;

import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import ar.edu.utn.frc.club.observaciones.catalogo.CategoriaObservacion;
import ar.edu.utn.frc.club.observaciones.externo.horizons.Posicion;

/** R10: para cielo profundo, una Luna sobre el horizonte e iluminada en más del 50% invalida. */
@Component
@Order(10)
public class LunaFavorable implements ReglaFactibilidad {
    private final FactibilidadProperties parametros;

    public LunaFavorable(FactibilidadProperties parametros) { this.parametros = parametros; }

    @Override public DatoRegla requiere() { return DatoRegla.LUNA; }
    @Override public TipoRegla tipo() { return TipoRegla.CIELO; }
    @Override public boolean aplicaA(CategoriaObservacion categoria) {
        return categoria == CategoriaObservacion.CIELO_PROFUNDO;
    }

    @Override
    public EvaluacionRegla evaluar(ContextoRegla contexto) {
        Posicion desfavorable = contexto.posicionesLuna().stream()
                .filter(p -> p.elevacionGrados() > parametros.luna().elevacionHorizonteGrados())
                .filter(p -> p.iluminacionPorcentaje() > parametros.luna().maxIluminacionPorcentaje())
                .findFirst().orElse(null);
        if (desfavorable != null) {
            return new EvaluacionRegla(ResultadoRegla.RECHAZO, "R10", "R10_LUNA_DESFAVORABLE",
                    "La Luna estuvo sobre el horizonte con " + desfavorable.iluminacionPorcentaje()
                            + "% de iluminación a " + desfavorable.instante());
        }
        return new EvaluacionRegla(ResultadoRegla.OK, "R10", null, null);
    }
}