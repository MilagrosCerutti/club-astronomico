package ar.edu.utn.frc.club.observaciones.reserva;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;

/**
 * guardar solo delega en el repositorio (el mapeo contra PostgreSQL lo prueba ReservaPersistenciaTest).
 * Unitario con Mockito: no hace falta levantar otra base para comprobar una delegación.
 */
class ReservaComandosImplTest {

    @Test
    void guardarDelegaEnElRepositorioYDevuelveLoQueGuardo() {
        ReservaRepository repositorio = mock(ReservaRepository.class);
        Reserva reserva = ReservasDePrueba.enEstado(EstadoReserva.CONFIRMADA);
        Reserva guardada = ReservasDePrueba.enEstado(EstadoReserva.CONFIRMADA);
        when(repositorio.save(reserva)).thenReturn(guardada);

        assertThat(new ReservaComandosImpl(repositorio).guardar(reserva)).isSameAs(guardada);
        verify(repositorio).save(reserva);
    }
}
