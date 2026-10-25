package ar.edu.utn.frc.club.observaciones;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.test.context.ActiveProfiles;

import ar.edu.utn.frc.club.commons.tiempo.FranjaHoraria;
import ar.edu.utn.frc.club.observaciones.factibilidad.ContextoEvaluacion;
import ar.edu.utn.frc.club.observaciones.factibilidad.EvaluadorFactibilidad;
import ar.edu.utn.frc.club.observaciones.factibilidad.FakeEvaluadorFactibilidad;
import ar.edu.utn.frc.club.observaciones.factibilidad.ResultadoEvaluacion;
import ar.edu.utn.frc.club.observaciones.factibilidad.Veredicto;
import ar.edu.utn.frc.club.observaciones.reserva.FakeReservaComandos;
import ar.edu.utn.frc.club.observaciones.reserva.FakeReservaConsultas;
import ar.edu.utn.frc.club.observaciones.reserva.ReservaComandos;
import ar.edu.utn.frc.club.observaciones.reserva.ReservaConsultas;

/**
 * Plan 2.5: con el perfil fake, cada interfaz de la Fase 1 tiene exactamente un bean, y es el falso.
 * ArranqueTest prueba lo contrario: sin el perfil, ninguno.
 */
@SpringBootTest
@ActiveProfiles("fake")
@Import({ PostgresDePrueba.class, PerfilFakeTest.RelojFijo.class })
class PerfilFakeTest {

    static final Instant AHORA = Instant.parse("2026-11-10T21:00:00Z");

    /** Reloj fijo solo para este test (CLAUDE.md, regla 8); @Primary le gana al de ClockConfig. */
    @TestConfiguration(proxyBeanMethods = false)
    static class RelojFijo {

        @Bean
        @Primary
        Clock relojFijo() {
            return Clock.fixed(AHORA, ZoneOffset.UTC);
        }
    }

    @Autowired
    private ApplicationContext contexto;

    @Test
    void elEvaluadorEsElFalso() {
        assertThat(contexto.getBeansOfType(EvaluadorFactibilidad.class).values())
                .singleElement().isInstanceOf(FakeEvaluadorFactibilidad.class);
    }

    @Test
    void lasConsultasDeReservasSonLasFalsas() {
        assertThat(contexto.getBeansOfType(ReservaConsultas.class).values())
                .singleElement().isInstanceOf(FakeReservaConsultas.class);
    }

    @Test
    void losComandosDeReservasSonLosFalsos() {
        assertThat(contexto.getBeansOfType(ReservaComandos.class).values())
                .singleElement().isInstanceOf(FakeReservaComandos.class);
    }

    /** Decisión 0005, punto 6: lo que pueden esperar del evaluador falso quienes programan contra él. */
    @Test
    void elEvaluadorFalsoDevuelveFactibleVerificadoConLaHoraDelReloj() {
        ContextoEvaluacion pedido = new ContextoEvaluacion(6L, 1L,
                new FranjaHoraria(Instant.parse("2026-11-15T02:00:00Z"), Instant.parse("2026-11-15T04:00:00Z")), 20.0);

        ResultadoEvaluacion resultado = contexto.getBean(EvaluadorFactibilidad.class).evaluar(pedido);

        assertThat(resultado.veredicto()).isEqualTo(Veredicto.FACTIBLE);
        assertThat(resultado.regla()).isNull();
        assertThat(resultado.codigo()).isNull();
        assertThat(resultado.advertencias()).isEmpty();
        assertThat(resultado.cieloVerificado()).isTrue();
        assertThat(resultado.climaVerificado()).isTrue();
        assertThat(resultado.evaluadoEn()).isEqualTo(AHORA);
    }
}
