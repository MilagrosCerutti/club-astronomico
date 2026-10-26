package ar.edu.utn.frc.club.observaciones;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

/**
 * @ConfigurationPropertiesScan: los @ConfigurationProperties de cada integrante se registran solos,
 * sin que nadie tenga que agregarlos acá (decisión 0005).
 */
@SpringBootApplication
@ConfigurationPropertiesScan
public class ObservacionesApplication {

    public static void main(String[] args) {
        SpringApplication.run(ObservacionesApplication.class, args);
    }
}
