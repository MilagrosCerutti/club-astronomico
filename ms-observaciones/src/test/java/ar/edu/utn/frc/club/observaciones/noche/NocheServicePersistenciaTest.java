package ar.edu.utn.frc.club.observaciones.noche;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import ar.edu.utn.frc.club.commons.error.ConflictoException;
import ar.edu.utn.frc.club.commons.tiempo.FranjaHoraria;
import ar.edu.utn.frc.club.observaciones.PostgresDePrueba;
import ar.edu.utn.frc.club.observaciones.aviso.AvisoServiceImpl;
import ar.edu.utn.frc.club.observaciones.cliente.equipamiento.Aptitud;
import ar.edu.utn.frc.club.observaciones.cliente.equipamiento.EquipamientoClient;
import ar.edu.utn.frc.club.observaciones.cliente.equipamiento.Equipo;
import ar.edu.utn.frc.club.observaciones.cliente.equipamiento.EstadoEquipo;
import ar.edu.utn.frc.club.observaciones.cliente.equipamiento.TipoEquipo;
import ar.edu.utn.frc.club.observaciones.cliente.socios.TipoHabilitacion;
import ar.edu.utn.frc.club.observaciones.noche.dto.EquipoNochePedido;
import ar.edu.utn.frc.club.observaciones.noche.dto.NocheDTO;
import ar.edu.utn.frc.club.observaciones.noche.dto.NochePedido;
import ar.edu.utn.frc.club.observaciones.reserva.ReservaConsultas;

/**
 * R17 y R18 con NocheConsultasImpl real contra PostgreSQL: lo que NocheServiceCrearTest no puede probar, porque ahí la
 * consulta es un valor escrito a mano. Cada test hace rollback al terminar.
 */
@DataJpaTest
@Import({ PostgresDePrueba.class, NocheService.class, NocheConsultasImpl.class, AvisoServiceImpl.class, NocheServicePersistenciaTest.Configuracion.class })
class NocheServicePersistenciaTest {

    private static final Instant AHORA = Instant.parse("2026-11-20T12:00:00Z");
    private static final Instant INICIO = AHORA.plus(Duration.ofHours(72));
    private static final Instant FIN = INICIO.plus(Duration.ofHours(3));
    private static final FranjaHoraria FRANJA = new FranjaHoraria(INICIO, FIN);
    private static final String INSTRUCTOR = "66666666-6666-6666-6666-666666666666";
    private static final String OTRO_INSTRUCTOR = "77777777-7777-7777-7777-777777777777";
    private static final String NOMBRE = "Instructor Uno";
    private static final Long EQUIPO = 1L;
    private static final Long OTRO_EQUIPO = 2L;

    @TestConfiguration(proxyBeanMethods = false)
    @EnableConfigurationProperties(NochesProperties.class)
    static class Configuracion {

        @Bean
        Clock reloj() {
            return Clock.fixed(AHORA, ZoneOffset.UTC);
        }
    }

    @MockitoBean
    private EquipamientoClient equipamiento;

    @MockitoBean
    private ReservaConsultas reservas;

    @Autowired
    private NocheService servicio;

    @Autowired
    private NochePublicaRepository repositorio;

    @Autowired
    private TestEntityManager em;

    @BeforeEach
    void losEquiposEstanOperativos() {
        when(equipamiento.obtenerEquipo(any())).thenAnswer(llamada -> new Equipo(llamada.getArgument(0), "Equipo",
                TipoEquipo.TELESCOPIO, EstadoEquipo.OPERATIVO, Aptitud.AMBAS, TipoHabilitacion.BASICA, 30, 0, 40));
    }

    private void yaExiste(EstadoNoche estado, FranjaHoraria franja, Long equipoId, String instructorSub) {
        repositorio.saveAndFlush(NochesDePrueba.enEstado(estado, franja,
                List.of(new EquipoAsignado(equipoId, instructorSub, NOMBRE)), 8));
    }

    private static NochePedido pedido(FranjaHoraria franja) {
        return new NochePedido(franja.inicio(), franja.fin(), List.of(new EquipoNochePedido(EQUIPO, INSTRUCTOR, NOMBRE)));
    }

    private void esSolapamiento() {
        NochePedido pedido = pedido(FRANJA);

        assertThatThrownBy(() -> servicio.crear(pedido))
                .isInstanceOf(ConflictoException.class)
                .extracting("codigo").isEqualTo("SOLAPAMIENTO");
    }

    @Test
    void instructorConOtraNocheProgramadaSuperpuestaEs409() {
        yaExiste(EstadoNoche.PROGRAMADA, FRANJA, OTRO_EQUIPO, INSTRUCTOR);

        esSolapamiento();
    }

    /** R18 y Anexo C.7: una noche en CHARLA también cuenta para la superposición de instructores. */
    @Test
    void instructorConOtraNocheEnCharlaSuperpuestaEs409() {
        yaExiste(EstadoNoche.CHARLA, FRANJA, OTRO_EQUIPO, INSTRUCTOR);

        esSolapamiento();
    }

    @Test
    void instructorConUnaNocheFinalizadaSuperpuestaSeCrea() {
        yaExiste(EstadoNoche.FINALIZADA, FRANJA, OTRO_EQUIPO, INSTRUCTOR);

        assertThat(servicio.crear(pedido(FRANJA)).id()).isNotNull();
    }

    @Test
    void equipoEnOtraNocheProgramadaEs409() {
        yaExiste(EstadoNoche.PROGRAMADA, FRANJA, EQUIPO, OTRO_INSTRUCTOR);

        esSolapamiento();
    }

    /** R19: en CHARLA los equipos quedan libres. */
    @Test
    void elEquipoDeUnaNocheEnCharlaEstaLibre() {
        yaExiste(EstadoNoche.CHARLA, FRANJA, EQUIPO, OTRO_INSTRUCTOR);

        assertThat(servicio.crear(pedido(FRANJA)).id()).isNotNull();
    }

    /** FranjaHoraria es semiabierta: una noche que termina cuando empieza la otra no se superpone. */
    @Test
    void unaNocheContiguaNoChoca() {
        yaExiste(EstadoNoche.PROGRAMADA, new FranjaHoraria(INICIO.minus(Duration.ofHours(3)), INICIO), EQUIPO, INSTRUCTOR);

        assertThat(servicio.crear(pedido(FRANJA)).id()).isNotNull();
    }

    @Test
    void guardaLaNocheConElNombreDelInstructor() {
        NocheDTO creada = servicio.crear(pedido(FRANJA));
        em.flush();
        em.clear();

        NochePublica leida = repositorio.findById(creada.id()).orElseThrow();

        assertThat(leida.getEstado()).isEqualTo(EstadoNoche.PROGRAMADA);
        assertThat(leida.getCupo()).isEqualTo(8);
        assertThat(leida.getEquipos()).containsExactly(new EquipoAsignado(EQUIPO, INSTRUCTOR, NOMBRE));
    }
}
