package ar.edu.utn.frc.club.equipamiento.evento;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import ar.edu.utn.frc.club.equipamiento.PostgresDePrueba;
import ar.edu.utn.frc.club.equipamiento.Tokens;
import ar.edu.utn.frc.club.equipamiento.config.ClockConfig;
import ar.edu.utn.frc.club.equipamiento.danio.DanioService;
import ar.edu.utn.frc.club.equipamiento.danio.RegistroDanioRepository;
import ar.edu.utn.frc.club.equipamiento.equipo.EquipoRepository;
import ar.edu.utn.frc.club.equipamiento.equipo.EquipoService;
import ar.edu.utn.frc.club.equipamiento.equipo.EstadoEquipo;

/**
 * Plan 3 (fila de ms-equipamiento): "si la transacción falla no queda evento". Sin la transacción
 * del test (NOT_SUPPORTED): cada llamada al service confirma o deshace de verdad, como un pedido.
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({PostgresDePrueba.class, EquipoService.class, DanioService.class, EventoService.class, ClockConfig.class})
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class EventoEnLaMismaTransaccionTest {

    @Autowired
    private DanioService danios;

    @Autowired
    private EventoService eventoService;

    @Autowired
    private EventoPendienteRepository eventos;

    @Autowired
    private EquipoRepository equipos;

    @Autowired
    private RegistroDanioRepository registrosDanio;

    /**
     * El orden dentro de la transacción es: equipo FUERA_DE_SERVICIO, INSERT del evento, INSERT del daño.
     * Una descripción de más de 1000 caracteres (saltea la validación del DTO a propósito) hace fallar el
     * último INSERT: PostgreSQL deshace todo, también el evento que ya se había insertado.
     */
    @Test
    void siLaTransaccionFallaNoQuedaEventoNiCambioDeEstado() {
        String descripcionDemasiadoLarga = "x".repeat(1001);

        assertThatThrownBy(() -> danios.reportarPorInstructor(4L, Tokens.INSTRUCTOR, descripcionDemasiadoLarga))
                .isInstanceOf(DataIntegrityViolationException.class);

        assertThat(eventos.count()).isZero();
        assertThat(registrosDanio.count()).isZero();
        assertThat(equipos.findById(4L).orElseThrow().getEstado()).isEqualTo(EstadoEquipo.OPERATIVO);
    }

    /** MANDATORY: un evento no se puede crear fuera de la transacción que cambia el equipo. */
    @Test
    void elEventoNoSePuedeCrearSueltoFueraDeUnaTransaccion() {
        assertThatThrownBy(() -> eventoService.registrar(equipos.findById(4L).orElseThrow(),
                MotivoEventoEquipo.DANIO))
                .isInstanceOf(IllegalTransactionStateException.class);

        assertThat(eventos.count()).isZero();
    }
}
