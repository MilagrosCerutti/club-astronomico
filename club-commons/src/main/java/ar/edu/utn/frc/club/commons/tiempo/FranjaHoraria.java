package ar.edu.utn.frc.club.commons.tiempo;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Intervalo de tiempo semiabierto [inicio, fin) en UTC (plan 2.1).
 * Value object sin JPA: las entidades guardan inicio y fin como columnas y exponen getFranja().
 */
public record FranjaHoraria(Instant inicio, Instant fin) {

    public FranjaHoraria {
        if (inicio == null || fin == null) {
            throw new FranjaHorariaInvalidaException("La franja horaria necesita inicio y fin");
        }
        if (!inicio.isBefore(fin)) {
            throw new FranjaHorariaInvalidaException(
                    "El inicio de la franja (" + inicio + ") tiene que ser anterior al fin (" + fin + ")");
        }
    }

    /** Comparten algún instante. Dos franjas contiguas (una termina cuando empieza la otra) no se superponen. */
    public boolean seSuperpone(FranjaHoraria otra) {
        return inicio.isBefore(otra.fin) && otra.inicio.isBefore(fin);
    }

    public Duration duracion() {
        return Duration.between(inicio, fin);
    }

    /** inicio <= instante < fin: el fin no pertenece a la franja. */
    public boolean contiene(Instant instante) {
        return !instante.isBefore(inicio) && instante.isBefore(fin);
    }

    /**
     * Instantes a evaluar: inicio, inicio + paso, ... y siempre el fin, aunque la duración
     * no sea múltiplo del paso (plan 2.1: 90 min cada 30 min = 4 muestras).
     */
    public List<Instant> muestras(Duration paso) {
        if (paso == null || paso.isZero() || paso.isNegative()) {
            throw new IllegalArgumentException("El paso del muestreo tiene que ser positivo");
        }
        List<Instant> muestras = new ArrayList<>();
        for (Instant t = inicio; t.isBefore(fin); t = t.plus(paso)) {
            muestras.add(t);
        }
        muestras.add(fin);
        return Collections.unmodifiableList(muestras);
    }
}
