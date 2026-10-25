package ar.edu.utn.frc.club.commons.error;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.autoconfigure.web.servlet.WebMvcAutoConfiguration;
import org.springframework.context.annotation.Bean;

/**
 * Registra el manejador global en cada servicio que tenga commons en el classpath, sin que el
 * servicio escanee el paquete de commons. Está listada en
 * META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports.
 * Va antes de WebMvcAutoConfiguration para que, si alguien activa spring.mvc.problemdetails.enabled,
 * el manejador propio de Spring Boot vea que ya hay uno y no se cree.
 */
@AutoConfiguration(before = WebMvcAutoConfiguration.class)
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
public class ErroresAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean(ManejadorGlobalErrores.class)
    public ManejadorGlobalErrores manejadorGlobalErrores() {
        return new ManejadorGlobalErrores();
    }
}
