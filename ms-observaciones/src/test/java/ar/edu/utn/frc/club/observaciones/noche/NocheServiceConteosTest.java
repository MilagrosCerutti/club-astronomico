package ar.edu.utn.frc.club.observaciones.noche;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import ar.edu.utn.frc.club.commons.tiempo.FranjaHoraria;
import ar.edu.utn.frc.club.observaciones.PostgresDePrueba;
import ar.edu.utn.frc.club.observaciones.aviso.AvisoServiceImpl;
import ar.edu.utn.frc.club.observaciones.cliente.equipamiento.EquipamientoClient;
import ar.edu.utn.frc.club.observaciones.noche.dto.NocheDTO;
import ar.edu.utn.frc.club.observaciones.reserva.ReservaConsultas;

/**
 * confirmadas y enEspera de NocheDTO (Anexo A.5 y decisión 0026, punto 11) con las consultas reales contra PostgreSQL:
 * lo que NocheServiceConsultasTest no puede probar, porque ahí los conteos son valores escritos a mano.
 */
@DataJpaTest
@Import({ PostgresDePrueba.class, NocheService.class, NocheConsultasImpl.class, AvisoServiceImpl.class, NocheServiceConteosTest.Configuracion.class })
class NocheServiceConteosTest {

    private static final Instant AHORA = Instant.parse("2026-11-20T12:00:00Z");
    private static final FranjaHoraria FRANJA = new FranjaHoraria(AHORA.plus(Duration.ofHours(72)),
            AHORA.plus(Duration.ofHours(75)));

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
    private NochePublicaRepository noches;

    @Autowired
    private InscripcionRepository inscripciones;

    private Long noche() {
        return noches.saveAndFlush(new NochePublica(FRANJA,
                List.of(new EquipoAsignado(1L, "instructor-1", "Instructor Uno")), 8)).getId();
    }

    /** Dos CONFIRMADA, una EN_ESPERA y una CANCELADA: la cancelada no se cuenta en ningún lado. */
    private Long nocheConInscripciones() {
        Long nocheId = noche();
        inscripciones.saveAndFlush(Inscripcion.confirmada(nocheId, "una", 1));
        inscripciones.saveAndFlush(Inscripcion.confirmada(nocheId, "dos", 2));
        inscripciones.saveAndFlush(Inscripcion.enEspera(nocheId, "tres", 3));
        Inscripcion cancelada = Inscripcion.confirmada(nocheId, "cuatro", 4);
        cancelada.cancelar();
        inscripciones.saveAndFlush(cancelada);
        return nocheId;
    }

    @Test
    void consultarCuentaConfirmadasYEnEsperaSinLasCanceladas() {
        NocheDTO consultada = servicio.consultar(nocheConInscripciones());

        assertThat(consultada.confirmadas()).isEqualTo(2);
        assertThat(consultada.enEspera()).isEqualTo(1);
    }

    @Test
    void consultarUnaNocheSinInscripcionesDaCero() {
        NocheDTO consultada = servicio.consultar(noche());

        assertThat(consultada.confirmadas()).isZero();
        assertThat(consultada.enEspera()).isZero();
    }

    /** La consulta agrupada no tiene que mezclar las noches, y una noche sin filas da 0. */
    @Test
    void listarCuentaCadaNocheSinMezclarlas() {
        Long conInscripciones = nocheConInscripciones();
        Long sinInscripciones = noche();

        List<NocheDTO> lista = servicio.listar();

        NocheDTO primera = lista.stream().filter(n -> n.id().equals(conInscripciones)).findFirst().orElseThrow();
        NocheDTO segunda = lista.stream().filter(n -> n.id().equals(sinInscripciones)).findFirst().orElseThrow();
        assertThat(primera.confirmadas()).isEqualTo(2);
        assertThat(primera.enEspera()).isEqualTo(1);
        assertThat(segunda.confirmadas()).isZero();
        assertThat(segunda.enEspera()).isZero();
    }

    @Test
    void pasarACharlaDevuelveLosConteosReales() {
        NocheDTO resultado = servicio.pasarACharla(nocheConInscripciones());

        assertThat(resultado.estado()).isEqualTo(EstadoNoche.CHARLA);
        assertThat(resultado.confirmadas()).isEqualTo(2);
        assertThat(resultado.enEspera()).isEqualTo(1);
    }
}
