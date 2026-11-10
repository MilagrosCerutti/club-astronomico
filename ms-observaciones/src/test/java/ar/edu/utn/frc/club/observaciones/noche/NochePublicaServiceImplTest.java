package ar.edu.utn.frc.club.observaciones.noche;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionTemplate;

import ar.edu.utn.frc.club.observaciones.aviso.AvisoService;
import ar.edu.utn.frc.club.observaciones.cliente.equipamiento.EquipamientoClient;

/** R19 todavía no tiene su regla. Los casos de R20 y de la finalización tienen su propia clase. */
class NochePublicaServiceImplTest {

    @Test
    void evaluarLasNochesProximasLanzaPorqueR19NoEstaImplementada() {
        NochePublicaService servicio = new NochePublicaServiceImpl(mock(NochePublicaRepository.class),
                mock(InscripcionRepository.class), mock(AvisoService.class), mock(EquipamientoClient.class),
                mock(TransactionTemplate.class),
                Clock.fixed(Instant.parse("2026-11-20T23:00:00Z"), ZoneOffset.UTC));

        assertThatThrownBy(servicio::evaluarNochesProximas)
                .isInstanceOf(UnsupportedOperationException.class)
                .hasMessageContaining("R19 todavía no está implementada");
    }
}
