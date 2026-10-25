package ar.edu.utn.frc.club.observaciones.config;

import java.time.Clock;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * "Ahora" sale siempre de este bean, nunca de Instant.now() (plan 2.1): los tests lo reemplazan por uno fijo.
 * En el perfil demo se adelanta con demo.desfase-reloj para probar las ventanas de 24 h sin esperar (plan 8.5).
 */
@Configuration
public class ClockConfig {

    /** Con desfase PT0S, Clock.offset devuelve el reloj del sistema tal cual: fuera de demo no cambia nada. */
    @Bean
    public Clock clock(DemoProperties demo) {
        return Clock.offset(Clock.systemUTC(), demo.desfaseReloj());
    }
}
