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
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import ar.edu.utn.frc.club.commons.tiempo.FranjaHoraria;
import ar.edu.utn.frc.club.observaciones.PostgresDePrueba;
import ar.edu.utn.frc.club.observaciones.aviso.Aviso;
import ar.edu.utn.frc.club.observaciones.aviso.AvisoServiceImpl;
import ar.edu.utn.frc.club.observaciones.cliente.equipamiento.EquipamientoClient;
import ar.edu.utn.frc.club.observaciones.reserva.ReservaConsultas;
import jakarta.persistence.LockModeType;

/**
 * El aviso a los inscriptos y el bloqueo al pasar a CHARLA a mano (decisión 0026, puntos 1 y 9) contra PostgreSQL real:
 * sin save, el aviso tiene que quedar guardado igual. Lo que se compara se relee de la base con flush y clear.
 */
@DataJpaTest
@Import({ PostgresDePrueba.class, NocheService.class, NocheConsultasImpl.class, AvisoServiceImpl.class, NocheServiceCharlaAvisoTest.Configuracion.class })
class NocheServiceCharlaAvisoTest {

    private static final Instant AHORA = Instant.parse("2026-11-20T12:00:00Z");
    private static final FranjaHoraria FRANJA = new FranjaHoraria(AHORA.plus(Duration.ofHours(72)),
            AHORA.plus(Duration.ofHours(75)));
    private static final Aviso AVISO = new Aviso("La noche pasó a charla en el salón", AHORA);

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

    @Autowired
    private TestEntityManager em;

    private Long noche() {
        return noches.saveAndFlush(new NochePublica(FRANJA,
                List.of(new EquipoAsignado(1L, "instructor-1", "Instructor Uno")), 8)).getId();
    }

    private Long guardar(Inscripcion inscripcion) {
        return inscripciones.saveAndFlush(inscripcion).getId();
    }

    private Inscripcion releida(Long id) {
        em.flush();
        em.clear();
        return inscripciones.findById(id).orElseThrow();
    }

    @Test
    void elAvisoQuedaGuardadoEnConfirmadasYEnEspera() {
        Long nocheId = noche();
        Long confirmada = guardar(Inscripcion.confirmada(nocheId, "una", 1));
        Long enEspera = guardar(Inscripcion.enEspera(nocheId, "dos", 2));

        servicio.pasarACharla(nocheId);

        assertThat(releida(confirmada).getUltimoAviso()).isEqualTo(AVISO);
        assertThat(releida(enEspera).getUltimoAviso()).isEqualTo(AVISO);
    }

    /** El aviso nuevo es el último que queda: la inscripción guarda uno solo (dominio §4). */
    @Test
    void reemplazaElAvisoAnterior() {
        Long nocheId = noche();
        Inscripcion inscripcion = Inscripcion.confirmada(nocheId, "una", 1);
        inscripcion.registrarAviso(new Aviso("Tu inscripción quedó confirmada", AHORA.minusSeconds(3600)));
        Long id = guardar(inscripcion);

        servicio.pasarACharla(nocheId);

        assertThat(releida(id).getUltimoAviso()).isEqualTo(AVISO);
    }

    @Test
    void unaCanceladaNoRecibeElAviso() {
        Long nocheId = noche();
        Inscripcion inscripcion = Inscripcion.confirmada(nocheId, "una", 1);
        inscripcion.cancelar();
        Long id = guardar(inscripcion);

        servicio.pasarACharla(nocheId);

        assertThat(releida(id).getUltimoAviso()).isNull();
    }

    @Test
    void noAvisaALosInscriptosDeOtraNoche() {
        Long nocheId = noche();
        Long deOtraNoche = guardar(Inscripcion.confirmada(noche(), "una", 1));

        servicio.pasarACharla(nocheId);

        assertThat(releida(deOtraNoche).getUltimoAviso()).isNull();
    }

    @Test
    void pasarACharlaTomaElBloqueoDeLaNoche() {
        Long nocheId = noche();
        em.clear();

        servicio.pasarACharla(nocheId);

        NochePublica cargada = em.find(NochePublica.class, nocheId);
        assertThat(em.getEntityManager().getLockMode(cargada)).isEqualTo(LockModeType.PESSIMISTIC_WRITE);
    }
}
