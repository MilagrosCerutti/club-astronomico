package ar.edu.utn.frc.club.observaciones.factibilidad;

import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import ar.edu.utn.frc.club.observaciones.catalogo.CategoriaObservacion;
import ar.edu.utn.frc.club.observaciones.externo.openmeteo.MuestraClima;

/** R11: toma el peor valor horario; humedad alta advierte, nubosidad o viento excesivos rechazan. */
@Component
@Order(11)
public class ClimaAceptable implements ReglaFactibilidad {
    private final FactibilidadProperties parametros;

    public ClimaAceptable(FactibilidadProperties parametros) { this.parametros = parametros; }

    @Override public DatoRegla requiere() { return DatoRegla.CLIMA; }
    @Override public TipoRegla tipo() { return TipoRegla.CLIMA; }
    @Override public boolean aplicaA(CategoriaObservacion categoria) { return true; }

    @Override
    public EvaluacionRegla evaluar(ContextoRegla contexto) {
        MuestraClima nubosa = contexto.muestrasClima().stream()
                .max(java.util.Comparator.comparingDouble(MuestraClima::nubosidadPorcentaje))
                .orElseThrow(() -> new IllegalArgumentException("R11 necesita muestras horarias"));
        MuestraClima ventosa = contexto.muestrasClima().stream()
                .max(java.util.Comparator.comparingDouble(MuestraClima::vientoKmh)).orElseThrow();
        MuestraClima humeda = contexto.muestrasClima().stream()
                .max(java.util.Comparator.comparingDouble(MuestraClima::humedadPorcentaje)).orElseThrow();
        if (nubosa.nubosidadPorcentaje() > parametros.clima().maxNubosidadPorcentaje()) {
            return new EvaluacionRegla(ResultadoRegla.RECHAZO, "R11", "R11_CLIMA_DESFAVORABLE",
                    "La nubosidad máxima fue " + nubosa.nubosidadPorcentaje() + "% (límite "
                            + parametros.clima().maxNubosidadPorcentaje() + "%) a " + nubosa.instante());
        }
        if (ventosa.vientoKmh() > contexto.umbralVientoKmh()) {
            return new EvaluacionRegla(ResultadoRegla.RECHAZO, "R11", "R11_CLIMA_DESFAVORABLE",
                    "El viento máximo fue " + ventosa.vientoKmh() + " km/h (límite "
                            + contexto.umbralVientoKmh() + " km/h) a " + ventosa.instante());
        }
        if (humeda.humedadPorcentaje() >= parametros.clima().humedadAdvertenciaPorcentaje()) {
            return new EvaluacionRegla(ResultadoRegla.ADVERTENCIA, "R11", null,
                    "La humedad máxima fue " + humeda.humedadPorcentaje() + "% a " + humeda.instante());
        }
        return new EvaluacionRegla(ResultadoRegla.OK, "R11", null, null);
    }
}