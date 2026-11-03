package ar.edu.utn.frc.club.socios;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

/**
 * @ConfigurationPropertiesScan: los @ConfigurationProperties (CupoProperties, InasistenciasProperties y
 * SuspensionProperties) se registran solos, como en ms-observaciones.
 */
@SpringBootApplication
@ConfigurationPropertiesScan
public class SociosApplication {

    public static void main(String[] args) {
        SpringApplication.run(SociosApplication.class, args);
    }
}
