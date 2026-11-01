package ar.edu.utn.frc.club.observaciones.factibilidad;

import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import ar.edu.utn.frc.club.observaciones.catalogo.CategoriaObservacion;
import ar.edu.utn.frc.club.observaciones.externo.horizons.Posicion;

/** R8: la menor elevación del objeto tiene que ser estrictamente mayor a 25°. */
@Component
@Order(8)
public class AlturaMinima implements ReglaFactibilidad {
    private final FactibilidadProperties parametros;

    public AlturaMinima(FactibilidadProperties parametros) { this.parametros = parametros; }

    @Override public DatoRegla requiere() { return DatoRegla.OBJETO; }
    @Override public TipoRegla tipo() { return TipoRegla.CIELO; }
    @Override public boolean aplicaA(CategoriaObservacion categoria) { return true; }

    @Override
    public EvaluacionRegla evaluar(ContextoRegla contexto) {
        Posicion critica = contexto.posicionesObjeto().stream()
                .min(java.util.Comparator.comparingDouble(Posicion::elevacionGrados))
                .orElseThrow(() -> new IllegalArgumentException("R8 necesita muestras del objeto"));
        double limite = parametros.elevacionMinimaGrados();
        if (critica.elevacionGrados() <= limite) {
            String nombre = contexto.objeto().getNombre();
            return new EvaluacionRegla(ResultadoRegla.RECHAZO, "R8", "R8_ALTURA_MINIMA",
                    nombre + " debe superar " + limite + "° durante todo el turno; tuvo "
                            + critica.elevacionGrados() + "° a " + critica.instante());
        }
        return new EvaluacionRegla(ResultadoRegla.OK, "R8", null, null);
    }
}