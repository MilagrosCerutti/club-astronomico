package ar.edu.utn.frc.club.equipamiento;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;

import ar.edu.utn.frc.club.equipamiento.config.ClockConfig;
import ar.edu.utn.frc.club.equipamiento.danio.DanioService;
import ar.edu.utn.frc.club.equipamiento.danio.RegistroDanioRepository;
import ar.edu.utn.frc.club.equipamiento.danio.ResultadoDanio;
import ar.edu.utn.frc.club.equipamiento.equipo.EquipoRepository;
import ar.edu.utn.frc.club.equipamiento.equipo.EquipoService;
import ar.edu.utn.frc.club.equipamiento.equipo.EstadoEquipo;
import ar.edu.utn.frc.club.equipamiento.equipo.dto.HorasRegistradasDTO;
import ar.edu.utn.frc.club.equipamiento.evento.EventoService;

/**
 * Idempotencia por reservaId de las acciones del sistema (Anexo A.3), con los services reales contra
 * PostgreSQL y los equipos de 2.8. Un reintento de ms-observaciones no suma ni registra dos veces.
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({PostgresDePrueba.class, EquipoService.class, DanioService.class, EventoService.class, ClockConfig.class})
class IdempotenciaTest {

    @Autowired
    private EquipoService equipos;

    @Autowired
    private DanioService danios;

    @Autowired
    private EquipoRepository repositorioEquipos;

    @Autowired
    private RegistroDanioRepository repositorioDanios;

    @Test
    void lasMismasHorasDosVecesSeSumanUnaSola() {
        equipos.registrarHoras(3L, 42L, 2.5);
        HorasRegistradasDTO reintento = equipos.registrarHoras(3L, 42L, 2.5);

        assertThat(reintento.horasUso()).isEqualTo(2.5);
        assertThat(repositorioEquipos.findById(3L).orElseThrow().getHorasUso()).isEqualTo(2.5);
    }

    @Test
    void reservasDistintasSumanCadaUna() {
        equipos.registrarHoras(3L, 41L, 2);

        assertThat(equipos.registrarHoras(3L, 42L, 3).horasUso()).isEqualTo(5.0);
    }

    @Test
    void lasHorasQueLlevanAlLimitePasanElEquipoAMantenimiento() {
        equipos.registrarHoras(3L, 41L, 39.5);

        HorasRegistradasDTO respuesta = equipos.registrarHoras(3L, 42L, 0.5);

        assertThat(respuesta.estado()).isEqualTo(EstadoEquipo.EN_MANTENIMIENTO);
        assertThat(respuesta.horasUso()).isEqualTo(40.0);
    }

    @Test
    void elMismoDanioDosVecesQuedaRegistradoUnaVez() {
        ResultadoDanio primero = danios.reportarEnCierre(3L, 42L, Tokens.SOCIO, "El enfocador quedó trabado");
        ResultadoDanio reintento = danios.reportarEnCierre(3L, 42L, Tokens.SOCIO, "El enfocador quedó trabado");

        assertThat(primero.nuevo()).isTrue();
        assertThat(reintento.nuevo()).isFalse();
        assertThat(reintento.danio().danioId()).isEqualTo(primero.danio().danioId());
        assertThat(reintento.danio().estado()).isEqualTo(EstadoEquipo.FUERA_DE_SERVICIO);
        assertThat(repositorioDanios.findByEquipoIdOrderByFechaAscIdAsc(3L)).hasSize(1);
    }

    @Test
    void losDaniosDeInstructorNoChocanEntreSiAunqueNoTenganReserva() {
        danios.reportarPorInstructor(4L, Tokens.INSTRUCTOR, "Primer daño");
        danios.reportarPorInstructor(4L, Tokens.INSTRUCTOR, "Segundo daño");

        assertThat(danios.listar(4L)).extracting("descripcion").containsExactly("Primer daño", "Segundo daño");
    }
}
