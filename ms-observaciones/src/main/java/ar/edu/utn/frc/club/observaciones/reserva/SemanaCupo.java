package ar.edu.utn.frc.club.observaciones.reserva;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.TemporalAdjusters;

import ar.edu.utn.frc.club.commons.tiempo.FranjaHoraria;

/**
 * Semana de R2: el intervalo semiabierto [lunes 00:00, lunes siguiente 00:00) en hora argentina (plan 2.1).
 * Es una cuenta pura, sin Clock ni nada que inyectar: por eso es un método estático y no un bean.
 */
final class SemanaCupo {

    private static final ZoneId ZONA = ZoneId.of("America/Argentina/Cordoba");

    private SemanaCupo() {
    }

    /** El lunes se busca en la fecha argentina: el lunes a las 01:00 UTC todavía es domingo en Argentina. */
    static FranjaHoraria semanaQueContiene(Instant instante) {
        LocalDate lunes = instante.atZone(ZONA).toLocalDate()
                .with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        return new FranjaHoraria(lunes.atStartOfDay(ZONA).toInstant(),
                lunes.plusWeeks(1).atStartOfDay(ZONA).toInstant());
    }
}
