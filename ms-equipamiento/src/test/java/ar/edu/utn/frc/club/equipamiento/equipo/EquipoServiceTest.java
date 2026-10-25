package ar.edu.utn.frc.club.equipamiento.equipo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import ar.edu.utn.frc.club.commons.error.RecursoNoEncontradoException;
import ar.edu.utn.frc.club.equipamiento.equipo.dto.EquipoDTO;
import ar.edu.utn.frc.club.equipamiento.equipo.dto.EquipoPedido;

@ExtendWith(MockitoExtension.class)
class EquipoServiceTest {

    @Mock
    private EquipoRepository repositorio;

    @InjectMocks
    private EquipoService servicio;

    private static Equipo dobson() {
        return new Equipo("Dobson 200 mm A", TipoEquipo.TELESCOPIO, Aptitud.CIELO_PROFUNDO,
                TipoHabilitacion.BASICA, 20, 40);
    }

    @Test
    void unEquipoInexistenteEs404ConElCodigoDeA4() {
        when(repositorio.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> servicio.obtener(99L))
                .isInstanceOf(RecursoNoEncontradoException.class)
                .extracting("codigo").isEqualTo("EQUIPO_NO_ENCONTRADO");
    }

    @Test
    void elAltaGuardaUnEquipoOperativoSinHoras() {
        when(repositorio.save(any(Equipo.class))).thenAnswer(invocacion -> invocacion.getArgument(0));

        EquipoDTO creado = servicio.crear(new EquipoPedido("Refractor 102 mm", TipoEquipo.TELESCOPIO,
                Aptitud.PLANETARIA, TipoHabilitacion.BASICA, 30.0, 60.0));

        assertThat(creado.estado()).isEqualTo(EstadoEquipo.OPERATIVO);
        assertThat(creado.horasUso()).isZero();
        assertThat(creado.horasMantenimiento()).isEqualTo(60.0);
    }

    @Test
    void modificarAplicaR6SiElLimiteNuevoYaEstaCumplido() {
        Equipo equipo = dobson();
        equipo.registrarHoras(30);
        when(repositorio.findById(3L)).thenReturn(Optional.of(equipo));

        EquipoDTO modificado = servicio.modificar(3L, new EquipoPedido("Dobson 200 mm A", TipoEquipo.TELESCOPIO,
                Aptitud.CIELO_PROFUNDO, TipoHabilitacion.BASICA, 20.0, 30.0));

        assertThat(modificado.estado()).isEqualTo(EstadoEquipo.EN_MANTENIMIENTO);
    }

    @Test
    void lasTransicionesManualesSeAplicanSobreElEquipoGuardado() {
        Equipo equipo = dobson();
        when(repositorio.findById(3L)).thenReturn(Optional.of(equipo));

        assertThat(servicio.iniciarMantenimiento(3L).estado()).isEqualTo(EstadoEquipo.EN_MANTENIMIENTO);
        assertThat(servicio.finalizarMantenimiento(3L).estado()).isEqualTo(EstadoEquipo.OPERATIVO);
    }
}
