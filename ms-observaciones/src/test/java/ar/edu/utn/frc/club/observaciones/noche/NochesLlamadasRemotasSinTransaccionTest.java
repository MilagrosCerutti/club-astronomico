package ar.edu.utn.frc.club.observaciones.noche;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.verify;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import ar.edu.utn.frc.club.commons.tiempo.FranjaHoraria;
import ar.edu.utn.frc.club.observaciones.PostgresDePrueba;
import ar.edu.utn.frc.club.observaciones.aviso.AvisoServiceImpl;
import ar.edu.utn.frc.club.observaciones.cliente.equipamiento.EquipamientoClient;
import ar.edu.utn.frc.club.observaciones.cliente.equipamiento.EstadoEquipo;
import ar.edu.utn.frc.club.observaciones.factibilidad.EvaluadorFactibilidad;
import ar.edu.utn.frc.club.observaciones.factibilidad.ResultadoEvaluacion;
import ar.edu.utn.frc.club.observaciones.factibilidad.Veredicto;

/**
 * Ninguna llamada remota con una transacción abierta (0026-noches-inscripciones.md, punto 1, y 0028-noches-r19-r20.md,
 * punto 2). Sin la transacción del test, para que solo pueda estar abierta la que abra el servicio. Lo que se guarda se
 * confirma de verdad, y por eso se borra al terminar.
 */
@DataJpaTest
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@Import({ PostgresDePrueba.class, NochePublicaServiceImpl.class, AvisoServiceImpl.class,
        NochesLlamadasRemotasSinTransaccionTest.RelojFijo.class })
class NochesLlamadasRemotasSinTransaccionTest {

    private static final Instant AHORA = Instant.parse("2026-11-20T23:00:00Z");
    private static final Long EQUIPO = 1L;
    private static final FranjaHoraria FUTURA = new FranjaHoraria(Instant.parse("2026-11-22T22:00:00Z"),
            Instant.parse("2026-11-23T01:00:00Z"));
    private static final FranjaHoraria PROXIMA = new FranjaHoraria(Instant.parse("2026-11-21T20:00:00Z"),
            Instant.parse("2026-11-21T23:00:00Z"));

    @TestConfiguration(proxyBeanMethods = false)
    @EnableConfigurationProperties({ NochesProperties.class, SitioNochesProperties.class })
    static class RelojFijo {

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
    private NochePublicaRepository noches;

    @AfterEach
    void borrarNoches() {
        noches.deleteAll();
    }

    private void guardarNoche(FranjaHoraria franja) {
        noches.save(new NochePublica(franja, List.of(new EquipoAsignado(EQUIPO, "instructor-1", "Instructor Uno")), 8));
    }

    private static boolean hayTransaccion() {
        return TransactionSynchronizationManager.isActualTransactionActive();
    }

    @Test
    void elEstadoDeLosEquiposSeConsultaSinTransaccion() {
        guardarNoche(FUTURA);
        boolean[] transaccionAbierta = new boolean[1];
        doAnswer(llamada -> {
            transaccionAbierta[0] = hayTransaccion();
            return NochesDePrueba.equipo(EQUIPO, EstadoEquipo.OPERATIVO, 20.0);
        }).when(equipamiento).obtenerEquipo(EQUIPO);

        servicio.evaluarNochesProximas();

        verify(equipamiento).obtenerEquipo(EQUIPO);
        assertThat(transaccionAbierta[0]).isFalse();
    }

    @Test
    void elClimaSeConsultaSinTransaccion() {
        guardarNoche(PROXIMA);
        doAnswer(llamada -> NochesDePrueba.equipo(EQUIPO, EstadoEquipo.OPERATIVO, 20.0)).when(equipamiento).obtenerEquipo(EQUIPO);
        boolean[] transaccionAbierta = new boolean[1];
        doAnswer(llamada -> {
            transaccionAbierta[0] = hayTransaccion();
            return new ResultadoEvaluacion(Veredicto.FACTIBLE, null, null, null, List.of(), false, true, AHORA);
        }).when(evaluador).evaluarClima(any());

        servicio.evaluarNochesProximas();

        verify(evaluador).evaluarClima(any());
        assertThat(transaccionAbierta[0]).isFalse();
    }
}
