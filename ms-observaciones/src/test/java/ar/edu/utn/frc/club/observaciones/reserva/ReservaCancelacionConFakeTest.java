package ar.edu.utn.frc.club.observaciones.reserva;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import ar.edu.utn.frc.club.commons.tiempo.FranjaHoraria;
import ar.edu.utn.frc.club.observaciones.PostgresDePrueba;
import ar.edu.utn.frc.club.observaciones.cliente.socios.CategoriaSocio;

/**
 * Decisión 0014, punto 5, de punta a punta dentro del servicio: HTTP, seguridad, ReservaService, el FakeSociosClient
 * real y PostgreSQL. Sin red ni hora real: el perfil fake no crea los clientes HTTP y el reloj es fijo.
 */
@SpringBootTest(properties = "reevaluacion.cron=-")
@AutoConfigureMockMvc
@ActiveProfiles("fake")
@Import({ PostgresDePrueba.class, ReservaCancelacionConFakeTest.RelojFijo.class })
class ReservaCancelacionConFakeTest {

    private static final Instant AHORA = ReservasDePrueba.AHORA;
    /** No está en la sección 2.8 del plan: el fake no lo conoce. */
    private static final String SUB_INEXISTENTE = "00000000-0000-0000-0000-000000000000";

    @TestConfiguration(proxyBeanMethods = false)
    static class RelojFijo {

        @Bean
        @Primary
        Clock relojFijo() {
            return Clock.fixed(AHORA, ZoneOffset.UTC);
        }
    }

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ReservaRepository repositorio;

    /** Acá se confirma de verdad, como en ReservaServiceTransaccionTest. */
    @AfterEach
    void borrarReservas() {
        repositorio.deleteAll();
    }

    /** Se guarda directamente: por ReservaService.crear, ese sub daría R1 y la reserva no existiría. */
    private Reserva guardadaConfirmadaATardia() {
        Instant inicio = AHORA.plus(Duration.ofHours(2).plusMinutes(59));
        Reserva reserva = new Reserva(SUB_INEXISTENTE, CategoriaSocio.PLENO, 3L, 6L, 1L,
                new FranjaHoraria(inicio, inicio.plus(Duration.ofHours(1))), AHORA);
        reserva.confirmar(ReservasDePrueba.factible());
        return repositorio.save(reserva);
    }

    @Test
    void unaCancelacionTardiaDeUnSubInexistenteEs404YLaReservaQuedaIgual() throws Exception {
        Long id = guardadaConfirmadaATardia().getId();
        String ruta = "/api/reservas/" + id + "/cancelacion";

        mvc.perform(post(ruta).with(jwt().jwt(j -> j.subject(SUB_INEXISTENTE))
                        .authorities(new SimpleGrantedAuthority("ROLE_SOCIO"))))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.codigo").value("SOCIO_NO_ENCONTRADO"))
                .andExpect(jsonPath("$.detail").value("No existe el socio " + SUB_INEXISTENTE))
                .andExpect(jsonPath("$.instance").value(ruta));

        Reserva guardada = repositorio.findById(id).orElseThrow();
        assertThat(guardada.getEstado()).isEqualTo(EstadoReserva.CONFIRMADA);
        assertThat(guardada.getMotivoCancelacion()).isNull();
    }
}
