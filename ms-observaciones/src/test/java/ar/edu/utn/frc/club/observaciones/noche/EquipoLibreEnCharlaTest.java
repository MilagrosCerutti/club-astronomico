package ar.edu.utn.frc.club.observaciones.noche;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import ar.edu.utn.frc.club.commons.tiempo.FranjaHoraria;
import ar.edu.utn.frc.club.observaciones.PostgresDePrueba;
import ar.edu.utn.frc.club.observaciones.aviso.AvisoServiceImpl;
import ar.edu.utn.frc.club.observaciones.cliente.equipamiento.EquipamientoClient;
import ar.edu.utn.frc.club.observaciones.cliente.equipamiento.EstadoEquipo;
import ar.edu.utn.frc.club.observaciones.factibilidad.EvaluadorFactibilidad;
import ar.edu.utn.frc.club.observaciones.factibilidad.ResultadoEvaluacion;
import ar.edu.utn.frc.club.observaciones.factibilidad.Veredicto;

/**
 * R19: en CHARLA los equipos quedan libres para reservas, y R18: el instructor sigue contando. Pasa por el flujo real de
 * R19 y R20, y mira equipoComprometido, que es el control de R17 que usan ReservaService y la reasignación. Crear la
 * reserva de punta a punta queda para el recorrido E2E.
 */
@DataJpaTest
@Import({ PostgresDePrueba.class, NochePublicaServiceImpl.class, AvisoServiceImpl.class, NocheConsultasImpl.class,
        EquipoLibreEnCharlaTest.Configuracion.class })
class EquipoLibreEnCharlaTest {

    private static final Instant AHORA = Instant.parse("2026-11-20T12:00:00Z");
    private static final Long EQUIPO = 1L;
    private static final String INSTRUCTOR = "instructor-1";
    private static final FranjaHoraria PROXIMA = new FranjaHoraria(AHORA.plus(Duration.ofHours(12)),
            AHORA.plus(Duration.ofHours(15)));

    @TestConfiguration(proxyBeanMethods = false)
    @EnableConfigurationProperties({ NochesProperties.class, SitioNochesProperties.class })
    static class Configuracion {

        @Bean
        Clock reloj() {
            return Clock.fixed(AHORA, ZoneOffset.UTC);
        }
    }

    @MockitoBean
    private EquipamientoClient equipamiento;

    @MockitoBean
    private EvaluadorFactibilidad evaluador;

    @Autowired
    private NochePublicaService servicio;

    @Autowired
    private NocheConsultas consultas;

    @Autowired
    private NochePublicaRepository noches;

    @Autowired
    private TestEntityManager em;

    private Long unaNocheProgramada() {
        return noches.saveAndFlush(new NochePublica(PROXIMA, List.of(new EquipoAsignado(EQUIPO, INSTRUCTOR, "Instructor Uno")), 8))
                .getId();
    }

    private NochePublica releida(Long id) {
        return noches.findById(id).orElseThrow();
    }

    private void elEquipoEsta(EstadoEquipo estado) {
        when(equipamiento.obtenerEquipo(EQUIPO)).thenReturn(NochesDePrueba.equipo(EQUIPO, estado, 20.0));
    }

    private void elClimaDa(Veredicto veredicto) {
        when(evaluador.evaluarClima(any()))
                .thenReturn(new ResultadoEvaluacion(veredicto, null, null, null, List.of(), false, true, AHORA));
    }

    private void pasada() {
        servicio.evaluarNochesProximas();
        em.flush();
        em.clear();
    }

    @Test
    void unaNocheProgramadaComprometeAlEquipo() {
        unaNocheProgramada();

        assertThat(consultas.equipoComprometido(EQUIPO, PROXIMA)).isTrue();
    }

    @Test
    void siElClimaNoCumpleElEquipoQuedaLibre() {
        Long nocheId = unaNocheProgramada();
        elEquipoEsta(EstadoEquipo.OPERATIVO);
        elClimaDa(Veredicto.NO_FACTIBLE);

        pasada();

        assertThat(releida(nocheId).getEstado()).isEqualTo(EstadoNoche.CHARLA);
        assertThat(consultas.equipoComprometido(EQUIPO, PROXIMA)).isFalse();
    }

    @Test
    void siElClimaCumpleElEquipoSigueComprometido() {
        unaNocheProgramada();
        elEquipoEsta(EstadoEquipo.OPERATIVO);
        elClimaDa(Veredicto.FACTIBLE);

        pasada();

        assertThat(consultas.equipoComprometido(EQUIPO, PROXIMA)).isTrue();
    }

    /** 0028-noches-r19-r20.md, punto 6: sin datos nunca pasa a CHARLA, así que el equipo no se libera. */
    @ParameterizedTest
    @EnumSource(value = Veredicto.class, names = { "CLIMA_SIN_VERIFICAR", "CLIMA_FUERA_DE_ALCANCE" })
    void sinDatosElEquipoSigueComprometido(Veredicto veredicto) {
        unaNocheProgramada();
        elEquipoEsta(EstadoEquipo.OPERATIVO);
        elClimaDa(veredicto);

        pasada();

        assertThat(consultas.equipoComprometido(EQUIPO, PROXIMA)).isTrue();
    }

    /** Anexo C.7: el equipo queda registrado en la noche, pero en CHARLA no cuenta para R17. */
    @Test
    void alQuitarElUltimoEquipoQuedaLibreAunqueSigaRegistrado() {
        Long nocheId = unaNocheProgramada();

        servicio.quitarEquipo(EQUIPO);
        em.flush();
        em.clear();

        NochePublica noche = releida(nocheId);
        assertThat(noche.getEstado()).isEqualTo(EstadoNoche.CHARLA);
        assertThat(noche.getEquipos()).extracting(EquipoAsignado::equipoId).containsExactly(EQUIPO);
        assertThat(consultas.equipoComprometido(EQUIPO, PROXIMA)).isFalse();
    }

    /** R18: una noche en CHARLA también cuenta para la superposición de instructores. */
    @Test
    void enCharlaElInstructorSigueComprometido() {
        unaNocheProgramada();
        elEquipoEsta(EstadoEquipo.OPERATIVO);
        elClimaDa(Veredicto.NO_FACTIBLE);

        pasada();

        assertThat(consultas.instructorComprometido(INSTRUCTOR, PROXIMA)).isTrue();
    }
}
