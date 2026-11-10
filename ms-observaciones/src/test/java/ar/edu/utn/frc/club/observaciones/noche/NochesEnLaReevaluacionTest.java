package ar.edu.utn.frc.club.observaciones.noche;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.transaction.support.TransactionTemplate;

import ar.edu.utn.frc.club.observaciones.aviso.AvisoService;
import ar.edu.utn.frc.club.observaciones.cierre.CierreService;
import ar.edu.utn.frc.club.observaciones.cliente.equipamiento.EquipamientoClient;
import ar.edu.utn.frc.club.observaciones.factibilidad.EvaluadorFactibilidad;
import ar.edu.utn.frc.club.observaciones.reasignacion.ReasignacionService;
import ar.edu.utn.frc.club.observaciones.reevaluacion.ReevaluacionService;
import ar.edu.utn.frc.club.observaciones.reevaluacion.ReevaluadorReserva;
import ar.edu.utn.frc.club.observaciones.reserva.ReservaConsultas;

/**
 * La reevaluación de D con el NochePublicaServiceImpl real: la pasada llega hasta el último paso, y ya no queda ninguna
 * UnsupportedOperationException en el log. Todo lo demás es un mock vacío. No compara el texto de los WARN, que es de D:
 * verifica las llamadas con un spy.
 */
@ExtendWith(OutputCaptureExtension.class)
class NochesEnLaReevaluacionTest {

    private static final Clock RELOJ = Clock.fixed(Instant.parse("2026-11-20T23:00:00Z"), ZoneOffset.UTC);

    @Test
    void lasNochesCorrenEnLaPasadaSinLanzar(CapturedOutput salida) {
        NochePublicaService noches = spy(new NochePublicaServiceImpl(mock(NochePublicaRepository.class),
                mock(InscripcionRepository.class), mock(AvisoService.class), mock(EquipamientoClient.class),
                mock(EvaluadorFactibilidad.class), new NochesProperties(48, 8, 24), NochesDePrueba.sitioPorDefecto(),
                mock(TransactionTemplate.class), RELOJ));
        ReevaluacionService reevaluacion = new ReevaluacionService(mock(ReservaConsultas.class),
                mock(EquipamientoClient.class), mock(ReevaluadorReserva.class), RELOJ, mock(CierreService.class),
                mock(ReasignacionService.class), noches);

        assertThatCode(reevaluacion::ejecutar).doesNotThrowAnyException();

        verify(noches).evaluarNochesProximas();
        verify(noches).finalizarNochesTerminadas();
        assertThat(salida).doesNotContain(UnsupportedOperationException.class.getName());
    }
}
