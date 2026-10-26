package ar.edu.utn.frc.club.observaciones;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.containers.PostgreSQLContainer;

/**
 * PostgreSQL real en Docker para los tests (plan 2.1: no H2). @ServiceConnection le pasa a Spring
 * la URL, el usuario y la contraseña del contenedor en lugar de los del application.yml.
 * El script crea el esquema observaciones y lo deja como search_path, igual que currentSchema en el compose.
 */
@TestConfiguration(proxyBeanMethods = false)
public class PostgresDePrueba {

    @Bean
    @ServiceConnection
    PostgreSQLContainer<?> postgres() {
        return new PostgreSQLContainer<>("postgres:17").withInitScript("esquema-observaciones.sql");
    }
}
