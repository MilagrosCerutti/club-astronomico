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
import org.springframework.scheduling.annotation.ScheduledAnnotationBeanPostProcessor;
import org.springframework.test.context.ActiveProfiles;

import ar.edu.utn.frc.club.commons.tiempo.FranjaHoraria;
import ar.edu.utn.frc.club.observaciones.aviso.AvisoService;
import ar.edu.utn.frc.club.observaciones.aviso.AvisoServiceImpl;
import ar.edu.utn.frc.club.observaciones.cierre.CierreService;
import ar.edu.utn.frc.club.observaciones.cierre.CierreServiceImpl;
import ar.edu.utn.frc.club.observaciones.cliente.equipamiento.EquipamientoClient;
import ar.edu.utn.frc.club.observaciones.cliente.equipamiento.FakeEquipamientoClient;
import ar.edu.utn.frc.club.observaciones.cliente.socios.FakeSociosClient;
import ar.edu.utn.frc.club.observaciones.cliente.socios.SociosClient;
import ar.edu.utn.frc.club.observaciones.factibilidad.ContextoEvaluacion;
import ar.edu.utn.frc.club.observaciones.factibilidad.EvaluadorFactibilidad;
import ar.edu.utn.frc.club.observaciones.factibilidad.FakeEvaluadorFactibilidad;
import ar.edu.utn.frc.club.observaciones.factibilidad.ResultadoEvaluacion;
import ar.edu.utn.frc.club.observaciones.factibilidad.Veredicto;
import ar.edu.utn.frc.club.observaciones.noche.FakeNocheConsultas;
import ar.edu.utn.frc.club.observaciones.noche.FakeNochePublicaService;
import ar.edu.utn.frc.club.observaciones.noche.NocheConsultas;
import ar.edu.utn.frc.club.observaciones.noche.NochePublicaService;
import ar.edu.utn.frc.club.observaciones.reasignacion.ReasignacionService;
import ar.edu.utn.frc.club.observaciones.reasignacion.ReasignacionServiceImpl;
import ar.edu.utn.frc.club.observaciones.reserva.EstadoReserva;
import ar.edu.utn.frc.club.observaciones.reserva.Reserva;
import ar.edu.utn.frc.club.observaciones.reserva.ReservaComandos;
import ar.edu.utn.frc.club.observaciones.reserva.ReservaComandosImpl;
import ar.edu.utn.frc.club.observaciones.reserva.ReservaConsultas;
import ar.edu.utn.frc.club.observaciones.reserva.ReservaConsultasImpl;
import ar.edu.utn.frc.club.observaciones.reserva.ReservaRepository;
import ar.edu.utn.frc.club.observaciones.reserva.ReservaService;
import ar.edu.utn.frc.club.observaciones.reserva.dto.ReservaDTO;
import ar.edu.utn.frc.club.observaciones.reserva.dto.ReservaPedido;

/**
 * Plan 2.5: con el perfil fake, cada interfaz de la Fase 1 tiene exactamente un bean, y es el falso, salvo las que
 * no tienen fake: AvisoService, ReservaConsultas y ReservaComandos, que solo dependen de la base o del Clock
 * (decisiones 0005 y 0008), y CierreService y ReasignacionService, que existen con y sin el perfil (decisiones 0015 y
 * 0018). ArranqueTest prueba lo contrario: sin el perfil, ningún fake.
 */
@SpringBootTest(properties = "reevaluacion.cron=-")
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

    /** Decisión 0008, punto 2 (modifica la 0005): sin fake; con el perfil fake, A y B reciben la real. */
    @Test
    void lasConsultasDeReservasSonLasRealesTambienConElPerfilFake() {
        assertThat(contexto.getBeansOfType(ReservaConsultas.class).values())
                .singleElement().isInstanceOf(ReservaConsultasImpl.class);
    }

    @Test
    void losComandosDeReservasSonLosRealesTambienConElPerfilFake() {
        assertThat(contexto.getBeansOfType(ReservaComandos.class).values())
                .singleElement().isInstanceOf(ReservaComandosImpl.class);
    }

    @Test
    void elClienteDeSociosEsElFalso() {
        assertThat(contexto.getBeansOfType(SociosClient.class).values())
                .singleElement().isInstanceOf(FakeSociosClient.class);
    }

    @Test
    void lasConsultasDeNochesSonLasFalsas() {
        assertThat(contexto.getBeansOfType(NocheConsultas.class).values())
                .singleElement().isInstanceOf(FakeNocheConsultas.class);
    }

    @Test
    void elServicioDeNochesEsElFalso() {
        assertThat(contexto.getBeansOfType(NochePublicaService.class).values())
                .singleElement().isInstanceOf(FakeNochePublicaService.class);
    }

    @Test
    void elClienteDeEquipamientoEsElFalso() {
        assertThat(contexto.getBeansOfType(EquipamientoClient.class).values())
                .singleElement().isInstanceOf(FakeEquipamientoClient.class);
    }

    /** Decisión 0018, punto 2: sin fake; con el perfil fake, la reevaluación recibe la real. */
    @Test
    void laReasignacionEsLaRealTambienConElPerfilFake() {
        assertThat(contexto.getBeansOfType(ReasignacionService.class).values())
                .singleElement().isInstanceOf(ReasignacionServiceImpl.class);
    }

    /** Decisión 0015, punto 3: sin fake; con el perfil fake, la reevaluación recibe el real. */
    @Test
    void elCierreEsElRealTambienConElPerfilFake() {
        assertThat(contexto.getBeansOfType(CierreService.class).values())
                .singleElement().isInstanceOf(CierreServiceImpl.class);
    }

    /** AvisoService no tiene fake: también con el perfil fake es la implementación real (decisión 0005, punto 6). */
    @Test
    void elServicioDeAvisosEsElRealTambienConElPerfilFake() {
        assertThat(contexto.getBeansOfType(AvisoService.class).values())
                .singleElement().isInstanceOf(AvisoServiceImpl.class);
    }

    /** Decisión 0017, punto 12: con este valor Spring apaga el @Scheduled, y la tarea no toca las reservas de los tests. */
    @Test
    void conElCronEnGuionNoHayNingunaTareaProgramada() {
        assertThat(contexto.getBean(ScheduledAnnotationBeanPostProcessor.class).getScheduledTasks()).isEmpty();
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

    /**
     * Proceso A de punta a punta contra los fakes, el catálogo cargado y PostgreSQL. Sin red ni clima real: con este
     * perfil, EquipamientoClient y EvaluadorFactibilidad son los falsos (los tests de arriba) y las clases que hacen
     * HTTP ni se crean. Lee de la base después de la transacción: el aviso se registra después de guardar y tiene que
     * llegar igual (decisión 0013, punto 9). También prueba que los proxies de @Lazy encuentran a los fakes.
     */
    @Test
    void conLosFakesUnSocioCreaUnaReservaYElAvisoQuedaGuardado() {
        ReservaPedido pedido = new ReservaPedido(3L, 6L, null,
                Instant.parse("2026-11-15T02:00:00Z"), Instant.parse("2026-11-15T04:00:00Z"));

        ReservaDTO creada = contexto.getBean(ReservaService.class).crear("22222222-2222-2222-2222-222222222222", pedido);

        assertThat(creada.estado()).isEqualTo(EstadoReserva.CONFIRMADA);
        assertThat(creada.sitioId()).isEqualTo(1L);
        Reserva guardada = contexto.getBean(ReservaRepository.class).findById(creada.id()).orElseThrow();
        assertThat(guardada.getEstado()).isEqualTo(EstadoReserva.CONFIRMADA);
        assertThat(guardada.getUltimoAviso().mensaje()).isEqualTo("Tu reserva quedó confirmada");
        assertThat(guardada.getUltimoAviso().fecha()).isEqualTo(AHORA);
    }
}
