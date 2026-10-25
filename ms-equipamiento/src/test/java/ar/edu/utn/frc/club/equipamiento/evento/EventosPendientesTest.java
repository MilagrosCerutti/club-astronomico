package ar.edu.utn.frc.club.equipamiento.evento;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

import ar.edu.utn.frc.club.equipamiento.PostgresDePrueba;
import ar.edu.utn.frc.club.equipamiento.Tokens;
import ar.edu.utn.frc.club.equipamiento.danio.DanioService;
import ar.edu.utn.frc.club.equipamiento.equipo.Aptitud;
import ar.edu.utn.frc.club.equipamiento.equipo.EquipoService;
import ar.edu.utn.frc.club.equipamiento.equipo.EstadoEquipo;
import ar.edu.utn.frc.club.equipamiento.equipo.TipoEquipo;
import ar.edu.utn.frc.club.equipamiento.equipo.TipoHabilitacion;
import ar.edu.utn.frc.club.equipamiento.equipo.dto.EquipoPedido;

/**
 * C.8 con los services reales contra PostgreSQL: solo el paso de OPERATIVO a no operativo deja un
 * evento pendiente. Equipos de 2.8: el Dobson A (3) tiene mantenimiento cada 40 h.
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({PostgresDePrueba.class, EquipoService.class, DanioService.class, EventoService.class,
        EventosPendientesTest.RelojFijo.class})
class EventosPendientesTest {

    static final Instant AHORA = Instant.parse("2026-10-30T23:40:00Z");

    @TestConfiguration
    static class RelojFijo {
        @Bean
        Clock clock() {
            return Clock.fixed(AHORA, ZoneOffset.UTC);
        }
    }

    @Autowired
    private EquipoService equipos;

    @Autowired
    private DanioService danios;

    @Autowired
    private EventoPendienteRepository eventos;

    private List<EventoPendiente> eventosDelDobson() {
        return eventos.findAll().stream().filter(e -> e.getEquipoId().equals(3L)).toList();
    }

    private static EquipoPedido dobsonConLimite(double horasMantenimiento) {
        return new EquipoPedido("Dobson 200 mm A", TipoEquipo.TELESCOPIO, Aptitud.CIELO_PROFUNDO,
                TipoHabilitacion.BASICA, 20.0, horasMantenimiento);
    }

    @Test
    void unDanioSobreUnEquipoOperativoDejaElEventoDeA3() {
        danios.reportarPorInstructor(3L, Tokens.INSTRUCTOR, "Espejo rayado");

        assertThat(eventosDelDobson()).singleElement().satisfies(evento -> {
            assertThat(evento.getEventoId()).isNotNull();
            assertThat(evento.getEquipoId()).isEqualTo(3L);
            assertThat(evento.getEstadoNuevo()).isEqualTo(EstadoEquipo.FUERA_DE_SERVICIO);
            assertThat(evento.getMotivo()).isEqualTo(MotivoEventoEquipo.DANIO);
            assertThat(evento.getOcurridoEn()).isEqualTo(AHORA);
            assertThat(evento.isEntregado()).isFalse();
            assertThat(evento.getIntentos()).isZero();
        });
    }

    @Test
    void elDanioInformadoEnUnCierreTambienDejaEvento() {
        danios.reportarEnCierre(3L, 42L, Tokens.SOCIO, "El enfocador quedó trabado");

        assertThat(eventosDelDobson()).extracting(EventoPendiente::getMotivo).containsExactly(MotivoEventoEquipo.DANIO);
    }

    @Test
    void unDanioSobreUnEquipoEnMantenimientoNoAvisaDeNuevo() {
        equipos.iniciarMantenimiento(3L);
        danios.reportarPorInstructor(3L, Tokens.INSTRUCTOR, "Espejo rayado");

        assertThat(eventosDelDobson()).extracting(EventoPendiente::getMotivo)
                .containsExactly(MotivoEventoEquipo.MANTENIMIENTO);
    }

    @Test
    void unSegundoDanioNoAvisaDeNuevo() {
        danios.reportarPorInstructor(3L, Tokens.INSTRUCTOR, "Espejo rayado");
        danios.reportarPorInstructor(3L, Tokens.INSTRUCTOR, "Además, el enfocador");

        assertThat(eventosDelDobson()).hasSize(1);
    }

    @Test
    void lasHorasQueLleganAlLimiteDejanUnEventoDeMantenimiento() {
        equipos.registrarHoras(3L, 41L, 39.5);
        assertThat(eventosDelDobson()).isEmpty();

        equipos.registrarHoras(3L, 42L, 0.5);

        assertThat(eventosDelDobson()).singleElement().satisfies(evento -> {
            assertThat(evento.getMotivo()).isEqualTo(MotivoEventoEquipo.MANTENIMIENTO);
            assertThat(evento.getEstadoNuevo()).isEqualTo(EstadoEquipo.EN_MANTENIMIENTO);
        });
    }

    @Test
    void repetirLasHorasDeUnaReservaNoDuplicaElEvento() {
        equipos.registrarHoras(3L, 42L, 40);
        equipos.registrarHoras(3L, 42L, 40);

        assertThat(eventosDelDobson()).hasSize(1);
    }

    @Test
    void iniciarElMantenimientoAManoDejaEvento() {
        equipos.iniciarMantenimiento(3L);

        assertThat(eventosDelDobson()).extracting(EventoPendiente::getMotivo)
                .containsExactly(MotivoEventoEquipo.MANTENIMIENTO);
    }

    /** Decisión 0003: el PUT que deja un OPERATIVO en EN_MANTENIMIENTO genera el evento. */
    @Test
    void elPutQueBajaElLimiteHastaLasHorasUsadasDejaEvento() {
        equipos.registrarHoras(3L, 42L, 30);

        equipos.modificar(3L, dobsonConLimite(30));

        assertThat(eventosDelDobson()).singleElement().satisfies(evento -> {
            assertThat(evento.getMotivo()).isEqualTo(MotivoEventoEquipo.MANTENIMIENTO);
            assertThat(evento.getEstadoNuevo()).isEqualTo(EstadoEquipo.EN_MANTENIMIENTO);
        });
    }

    /** Decisión 0003: reparar un FUERA_DE_SERVICIO que pasa a EN_MANTENIMIENTO no genera evento. */
    @Test
    void repararConLasHorasCumplidasNoDejaEventoNuevo() {
        danios.reportarPorInstructor(3L, Tokens.INSTRUCTOR, "Espejo rayado");
        equipos.registrarHoras(3L, 42L, 40);

        assertThat(equipos.reparar(3L).estado()).isEqualTo(EstadoEquipo.EN_MANTENIMIENTO);
        // Solo el del daño, que fue cuando dejó de estar operativo
        assertThat(eventosDelDobson()).extracting(EventoPendiente::getMotivo).containsExactly(MotivoEventoEquipo.DANIO);
    }

    @Test
    void volverAOperativoNoDejaEvento() {
        equipos.iniciarMantenimiento(3L);
        equipos.finalizarMantenimiento(3L);
        danios.reportarPorInstructor(4L, Tokens.INSTRUCTOR, "Espejo rayado");
        equipos.reparar(4L);

        assertThat(eventos.findAll()).extracting(EventoPendiente::getMotivo)
                .containsExactlyInAnyOrder(MotivoEventoEquipo.MANTENIMIENTO, MotivoEventoEquipo.DANIO);
    }
}
