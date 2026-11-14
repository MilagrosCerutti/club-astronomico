package ar.edu.utn.frc.club.observaciones.factibilidad;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClientException;
import ar.edu.utn.frc.club.commons.error.RecursoNoEncontradoException;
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

/** Orquesta el muestreo, elige las Strategies por categoría y aplica la precedencia de A.6. */
@Service
@Profile("!fake")
public class EvaluadorFactibilidadImpl implements EvaluadorFactibilidad {
    private static final Logger LOG = LoggerFactory.getLogger(EvaluadorFactibilidadImpl.class);
    private static final String SOL = "10";
    private static final String LUNA = "301";
    private static final Duration HORA = Duration.ofHours(1);

    private final ObjetoCelesteRepository objetos;
    private final SitioObservacionRepository sitios;
    private final ProveedorEfemerides efemerides;
    private final OpenMeteoClient clima;
    private final CalculadoraCoordenadas calculadora;
    private final List<ReglaFactibilidad> reglas;
    private final FactibilidadProperties parametros;
    private final Clock reloj;

    public EvaluadorFactibilidadImpl(ObjetoCelesteRepository objetos, SitioObservacionRepository sitios,
            ProveedorEfemerides efemerides, OpenMeteoClient clima, CalculadoraCoordenadas calculadora,
            List<ReglaFactibilidad> reglas, FactibilidadProperties parametros, Clock reloj) {
        this.objetos = objetos;
        this.sitios = sitios;
        this.efemerides = efemerides;
        this.clima = clima;
        this.calculadora = calculadora;
        this.reglas = reglas.stream().sorted(org.springframework.core.annotation.AnnotationAwareOrderComparator.INSTANCE)
                .toList();
        this.parametros = parametros;
        this.reloj = reloj;
    }

    @Override
    public ResultadoEvaluacion evaluar(ContextoEvaluacion contexto) {
        if (contexto.objetoId() == null) {
            return evaluarClima(contexto);
        }
        return combinar(evaluarCielo(contexto), evaluarClima(contexto));
    }

    @Override
    public ResultadoEvaluacion evaluarCielo(ContextoEvaluacion contexto) {
        validar(contexto, true);
        ObjetoCeleste objeto = objetos.findById(contexto.objetoId())
                .orElseThrow(() -> new RecursoNoEncontradoException("OBJETO_NO_ENCONTRADO",
                        "No existe el objeto " + contexto.objetoId()));
        SitioObservacion sitio = buscarSitio(contexto.sitioId());
        CoordenadasSitio coordenadas = coordenadas(sitio);
        List<Instant> instantes = contexto.franja().muestras(Duration.ofMinutes(parametros.muestreoMinutos()));
        List<Posicion> posicionesObjeto = List.of();
        List<Posicion> posicionesSol = List.of();
        List<Posicion> posicionesLuna = List.of();
        EnumMap<DatoRegla, List<Posicion>> cachePorFuente = new EnumMap<>(DatoRegla.class);

        for (ReglaFactibilidad regla : reglas) {
            if (regla.tipo() != TipoRegla.CIELO || !regla.aplicaA(objeto.getCategoria())) {
                continue;
            }
            try {
                List<Posicion> datos = cachePorFuente.computeIfAbsent(regla.requiere(), fuente ->
                        posiciones(fuente, objeto, sitio, coordenadas, contexto.franja(), instantes));
                switch (regla.requiere()) {
                    case OBJETO -> posicionesObjeto = datos;
                    case SOL -> posicionesSol = datos;
                    case LUNA -> posicionesLuna = datos;
                    case CLIMA -> throw new IllegalStateException("Una regla del cielo pidió datos del clima");
                }
                ContextoRegla datosRegla = new ContextoRegla(objeto, sitio, contexto.franja(),
                        contexto.umbralVientoKmh(), posicionesObjeto, posicionesSol, posicionesLuna, List.of());
                EvaluacionRegla evaluacion = regla.evaluar(datosRegla);
                if (evaluacion.estado() == ResultadoRegla.RECHAZO) {
                    return resultado(Veredicto.NO_FACTIBLE, evaluacion.regla(), evaluacion.codigo(),
                            evaluacion.motivo(), List.of(), true, false);
                }
            } catch (RestClientException | ErrorRespuestaExterna | CallNotPermittedException error) {
                LOG.warn("No se pudo verificar Horizons; la evaluación queda CIELO_SIN_VERIFICAR", error);
                return resultado(Veredicto.CIELO_SIN_VERIFICAR, null, null, null,
                        List.of(Advertencia.CIELO_SIN_VERIFICAR), false, false);
            }
        }
        return resultado(Veredicto.FACTIBLE, null, null, null, List.of(), true, false);
    }

    @Override
    public ResultadoEvaluacion evaluarClima(ContextoEvaluacion contexto) {
        validar(contexto, false);
        SitioObservacion sitio = buscarSitio(contexto.sitioId());
        CoordenadasSitio coordenadas = coordenadas(sitio);
        try {
            List<MuestraClima> pronostico = clima.pronostico(coordenadas);
            List<MuestraClima> muestras = horasQueCubren(pronostico, contexto.franja());
            if (muestras == null) {
                return resultado(Veredicto.CLIMA_FUERA_DE_ALCANCE, null, null, null,
                        List.of(), false, false);
            }
            ContextoRegla datos = new ContextoRegla(null, sitio, contexto.franja(),
                    contexto.umbralVientoKmh(), List.of(), List.of(), List.of(), muestras);
            for (ReglaFactibilidad regla : reglas) {
                if (regla.tipo() != TipoRegla.CLIMA) {
                    continue;
                }
                EvaluacionRegla evaluacion = regla.evaluar(datos);
                if (evaluacion.estado() == ResultadoRegla.RECHAZO) {
                    return resultado(Veredicto.NO_FACTIBLE, evaluacion.regla(), evaluacion.codigo(),
                            evaluacion.motivo(), List.of(), false, true);
                }
                List<Advertencia> advertencias = evaluacion.estado() == ResultadoRegla.ADVERTENCIA
                        ? List.of(Advertencia.RIESGO_ROCIO) : List.of();
                return resultado(Veredicto.FACTIBLE, null, null, null, advertencias, false, true);
            }
            throw new IllegalStateException("No hay una Strategy registrada para R11");
        } catch (RestClientException | ErrorPronosticoExterno | CallNotPermittedException error) {
            LOG.warn("No se pudo verificar Open-Meteo; la evaluación queda CLIMA_SIN_VERIFICAR", error);
            return resultado(Veredicto.CLIMA_SIN_VERIFICAR, null, null, null,
                    List.of(Advertencia.CLIMA_SIN_VERIFICAR), false, false);
        }
    }

    private List<Posicion> posiciones(DatoRegla fuente, ObjetoCeleste objeto, SitioObservacion sitio,
            CoordenadasSitio coordenadas, FranjaHoraria franja, List<Instant> instantes) {
        List<Posicion> resultado = switch (fuente) {
            case OBJETO -> posicionesObjeto(objeto, coordenadas, franja);
            case SOL -> efemerides.posiciones(SOL, coordenadas, franja.inicio(), franja.fin(), parametros.muestreoMinutos());
            case LUNA -> efemerides.posiciones(LUNA, coordenadas, franja.inicio(), franja.fin(), parametros.muestreoMinutos());
            case CLIMA -> throw new IllegalArgumentException("El cielo no consume muestras del clima");
        };
        verificarInstantes(resultado, instantes);
        return resultado;
    }

    private List<Posicion> posicionesObjeto(ObjetoCeleste objeto, CoordenadasSitio sitio, FranjaHoraria franja) {
        if (objeto.getFuente() == FuenteObjeto.HORIZONS) {
            return efemerides.posiciones(objeto.getHorizonsId(), sitio, franja.inicio(), franja.fin(),
                    parametros.muestreoMinutos());
        }
        if (objeto.getAscensionRectaGrados() == null || objeto.getDeclinacionGrados() == null) {
            throw new IllegalStateException("El objeto de catálogo no tiene ascensión recta y declinación");
        }
        // Para fuente CATALOGO solo se calcula elevación; azimut e iluminación quedan en 0 como relleno.
        return franja.muestras(Duration.ofMinutes(parametros.muestreoMinutos())).stream()
                .map(instante -> new Posicion(instante, calculadora.elevacionGrados(
                        objeto.getAscensionRectaGrados(), objeto.getDeclinacionGrados(), sitio, instante), 0, 0))
                .toList();
    }

    private static void verificarInstantes(List<Posicion> posiciones, List<Instant> esperados) {
        Set<Instant> recibidos = posiciones.stream().map(Posicion::instante).collect(Collectors.toSet());
        if (!recibidos.containsAll(esperados)) {
            throw new ErrorRespuestaExterna("La API astronómica omitió una muestra del turno");
        }
    }

    /** Cada fila horaria representa una hora; se incluyen todas las que se superponen con [inicio, fin). */
    private static List<MuestraClima> horasQueCubren(List<MuestraClima> pronostico, FranjaHoraria franja) {
        Map<Instant, MuestraClima> porHora = pronostico.stream()
                .collect(Collectors.toMap(MuestraClima::instante, muestra -> muestra, (primera, segunda) -> segunda));
        List<MuestraClima> seleccionadas = new ArrayList<>();
        for (Instant hora = franja.inicio().truncatedTo(ChronoUnit.HOURS);
                hora.isBefore(franja.fin()); hora = hora.plus(HORA)) {
            MuestraClima muestra = porHora.get(hora);
            if (muestra == null) {
                return null;
            }
            seleccionadas.add(muestra);
        }
        return List.copyOf(seleccionadas);
    }

    private ResultadoEvaluacion combinar(ResultadoEvaluacion cielo, ResultadoEvaluacion tiempo) {
        LinkedHashSet<Advertencia> advertencias = new LinkedHashSet<>();
        advertencias.addAll(cielo.advertencias());
        advertencias.addAll(tiempo.advertencias());
        if (cielo.veredicto() == Veredicto.NO_FACTIBLE) {
            return resultado(Veredicto.NO_FACTIBLE, cielo.regla(), cielo.codigo(), cielo.motivo(),
                    List.copyOf(advertencias), cielo.cieloVerificado(), tiempo.climaVerificado());
        }
        if (tiempo.veredicto() == Veredicto.NO_FACTIBLE) {
            return resultado(Veredicto.NO_FACTIBLE, tiempo.regla(), tiempo.codigo(), tiempo.motivo(),
                    List.copyOf(advertencias), cielo.cieloVerificado(), tiempo.climaVerificado());
        }
        if (cielo.veredicto() == Veredicto.CIELO_SIN_VERIFICAR) {
            return resultado(Veredicto.CIELO_SIN_VERIFICAR, null, null, null, List.copyOf(advertencias),
                    false, tiempo.climaVerificado());
        }
        if (tiempo.veredicto() == Veredicto.CLIMA_SIN_VERIFICAR) {
            return resultado(Veredicto.CLIMA_SIN_VERIFICAR, null, null, null, List.copyOf(advertencias),
                    cielo.cieloVerificado(), false);
        }
        if (tiempo.veredicto() == Veredicto.CLIMA_FUERA_DE_ALCANCE) {
            return resultado(Veredicto.CLIMA_FUERA_DE_ALCANCE, null, null, null, List.copyOf(advertencias),
                    cielo.cieloVerificado(), false);
        }
        return resultado(Veredicto.FACTIBLE, null, null, null, List.copyOf(advertencias),
                cielo.cieloVerificado(), tiempo.climaVerificado());
    }

    private SitioObservacion buscarSitio(Long sitioId) {
        if (sitioId == null) {
            throw new IllegalArgumentException("El sitio es obligatorio para evaluar factibilidad");
        }
        return sitios.findById(sitioId).orElseThrow(() -> new RecursoNoEncontradoException(
                "SITIO_NO_ENCONTRADO", "No existe el sitio " + sitioId));
    }

    private static CoordenadasSitio coordenadas(SitioObservacion sitio) {
        return new CoordenadasSitio(sitio.getLatitud(), sitio.getLongitud(), sitio.getAltitudMetros());
    }

    private static void validar(ContextoEvaluacion contexto, boolean requiereObjeto) {
        if (contexto == null || contexto.franja() == null || contexto.sitioId() == null
                || (requiereObjeto && contexto.objetoId() == null)
                || !Double.isFinite(contexto.umbralVientoKmh()) || contexto.umbralVientoKmh() < 0) {
            throw new IllegalArgumentException("Contexto de evaluación incompleto o inválido");
        }
    }

    private ResultadoEvaluacion resultado(Veredicto veredicto, String regla, String codigo, String motivo,
            List<Advertencia> advertencias, boolean cieloVerificado, boolean climaVerificado) {
        return new ResultadoEvaluacion(veredicto, regla, codigo, motivo, advertencias,
                cieloVerificado, climaVerificado, reloj.instant());
    }
}