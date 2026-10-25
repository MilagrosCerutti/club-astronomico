package ar.edu.utn.frc.club.equipamiento.config;

import java.time.Clock;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** "Ahora" sale siempre de este bean, nunca de Instant.now() (plan 2.1): los tests lo reemplazan por uno fijo. */
@Configuration
public class ClockConfig {

    @Bean
    public Clock clock() {
        return Clock.systemUTC();
    }
}
