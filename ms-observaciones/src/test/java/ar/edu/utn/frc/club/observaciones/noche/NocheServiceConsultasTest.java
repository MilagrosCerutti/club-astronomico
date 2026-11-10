package ar.edu.utn.frc.club.observaciones.noche;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import ar.edu.utn.frc.club.commons.error.RecursoNoEncontradoException;
import ar.edu.utn.frc.club.commons.tiempo.FranjaHoraria;
import ar.edu.utn.frc.club.observaciones.aviso.AvisoService;
import ar.edu.utn.frc.club.observaciones.cliente.equipamiento.EquipamientoClient;
import ar.edu.utn.frc.club.observaciones.noche.dto.NocheDTO;
import ar.edu.utn.frc.club.observaciones.reserva.ReservaConsultas;

/** Las dos lecturas de NocheService, con el repositorio simulado. Que la transacción funcione lo prueba NocheFlujoTest. */
@ExtendWith(MockitoExtension.class)
class NocheServiceConsultasTest {

    private static final Instant AHORA = Instant.parse("2026-11-20T12:00:00Z");
    private static final FranjaHoraria FRANJA = new FranjaHoraria(Instant.parse("2026-11-23T00:00:00Z"),
            Instant.parse("2026-11-23T03:00:00Z"));

    @Mock
    private NochePublicaRepository repositorio;

    @Mock
    private InscripcionRepository inscripciones;

    @Mock
    private AvisoService avisos;

    @Mock
    private EquipamientoClient equipamiento;

    @Mock
    private ReservaConsultas reservas;

    @Mock
    private NocheConsultas noches;

    private NocheService servicio;

    @BeforeEach
    void crearServicio() {
        servicio = new NocheService(repositorio, inscripciones, avisos, equipamiento, reservas, noches, new NochesProperties(48, 8, 24),
                Clock.fixed(AHORA, ZoneOffset.UTC));
    }

    private static NochePublica noche(Long id) {
        NochePublica noche = new NochePublica(FRANJA, List.of(new EquipoAsignado(id, "instructor-" + id, "Instructor")), 8);
        ReflectionTestUtils.setField(noche, "id", id);
        return noche;
    }

    /** Una sola consulta de conteos, y no dos por cada noche. La noche 2 no tiene inscripciones. */
    @Test
    void listarArmaLosConteosConUnaSolaConsulta() {
        when(repositorio.findAllByOrderByIdAsc()).thenReturn(List.of(noche(1L), noche(2L)));
        when(inscripciones.contarPorNocheYEstado()).thenReturn(List.of(
                new ConteoInscripciones(1L, EstadoInscripcion.CONFIRMADA, 3L),
                new ConteoInscripciones(1L, EstadoInscripcion.EN_ESPERA, 2L),
                new ConteoInscripciones(1L, EstadoInscripcion.CANCELADA, 4L)));

        List<NocheDTO> lista = servicio.listar();

        assertThat(lista).extracting(NocheDTO::id).containsExactly(1L, 2L);
        assertThat(lista).extracting(NocheDTO::confirmadas).containsExactly(3, 0);
        assertThat(lista).extracting(NocheDTO::enEspera).containsExactly(2, 0);
        verify(inscripciones, never()).countByNocheIdAndEstado(any(), any());
    }

    @Test
    void consultarDevuelveLaNocheConSusConteos() {
        when(repositorio.findById(7L)).thenReturn(Optional.of(noche(7L)));
        when(inscripciones.countByNocheIdAndEstado(7L, EstadoInscripcion.CONFIRMADA)).thenReturn(5L);
        when(inscripciones.countByNocheIdAndEstado(7L, EstadoInscripcion.EN_ESPERA)).thenReturn(1L);

        NocheDTO consultada = servicio.consultar(7L);

        assertThat(consultada.id()).isEqualTo(7L);
        assertThat(consultada.estado()).isEqualTo(EstadoNoche.PROGRAMADA);
        assertThat(consultada.cupo()).isEqualTo(8);
        assertThat(consultada.confirmadas()).isEqualTo(5);
        assertThat(consultada.enEspera()).isEqualTo(1);
    }

    @Test
    void consultarUnaNocheInexistenteEs404() {
        when(repositorio.findById(7L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> servicio.consultar(7L))
                .isInstanceOf(RecursoNoEncontradoException.class)
                .extracting("codigo").isEqualTo("NOCHE_NO_ENCONTRADA");
    }
}
