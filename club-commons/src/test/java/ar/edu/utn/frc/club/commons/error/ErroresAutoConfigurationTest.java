package ar.edu.utn.frc.club.commons.error;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.context.annotation.ImportCandidates;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

class ErroresAutoConfigurationTest {

    private final WebApplicationContextRunner web = new WebApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(ErroresAutoConfiguration.class));

    @Test
    void estaListadaEnElArchivoDeAutoconfiguraciones() {
        assertThat(ImportCandidates.load(AutoConfiguration.class, getClass().getClassLoader()))
                .contains(ErroresAutoConfiguration.class.getName());
    }

    @Test
    void enUnaAplicacionWebRegistraElManejador() {
        web.run(contexto -> assertThat(contexto).hasSingleBean(ManejadorGlobalErrores.class));
    }

    @Test
    void fueraDeUnaAplicacionWebNoRegistraNada() {
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(ErroresAutoConfiguration.class))
                .run(contexto -> assertThat(contexto).doesNotHaveBean(ManejadorGlobalErrores.class));
    }

    @Test
    void siElServicioDeclaraElSuyoNoSeCreaOtro() {
        web.withUserConfiguration(ConfiguracionDelServicio.class)
                .run(contexto -> {
                    assertThat(contexto).hasSingleBean(ManejadorGlobalErrores.class);
                    assertThat(contexto).getBean(ManejadorGlobalErrores.class)
                            .isInstanceOf(ManejadorDelServicio.class);
                });
    }

    static class ManejadorDelServicio extends ManejadorGlobalErrores {
    }

    @Configuration
    static class ConfiguracionDelServicio {

        @Bean
        ManejadorGlobalErrores manejadorDelServicio() {
            return new ManejadorDelServicio();
        }
    }
}
