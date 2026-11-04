package ar.edu.utn.frc.club.socios.socio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;

import ar.edu.utn.frc.club.socios.socio.dto.SocioDTO;

/** SocioService con el repositorio simulado (decisión 0022, punto 4). */
@ExtendWith(MockitoExtension.class)
class SocioServiceTest {

    private static final String PLENO = "22222222-2222-2222-2222-222222222222";
    private static final String MOROSO = "44444444-4444-4444-4444-444444444444";
    private static final String NO_SOCIO = "66666666-6666-6666-6666-666666666666";

    @Mock
    private SocioRepository socios;

    @InjectMocks
    private SocioService servicio;

    @Test
    void listarPideLosSociosOrdenadosPorIdYLosMapeaCompletos() {
        given(socios.findAll(Sort.by("id"))).willReturn(List.of(
                new Socio(PLENO, "Socio Pleno", CategoriaSocio.PLENO, EstadoSocio.ACTIVO, true),
                new Socio(MOROSO, "Socio Moroso", CategoriaSocio.PLENO, EstadoSocio.ACTIVO, false)));

        List<SocioDTO> lista = servicio.listar();

        ArgumentCaptor<Sort> orden = ArgumentCaptor.forClass(Sort.class);
        verify(socios).findAll(orden.capture());
        assertThat(orden.getValue()).isEqualTo(Sort.by(Sort.Direction.ASC, "id"));
        assertThat(lista).containsExactly(
                new SocioDTO(PLENO, "Socio Pleno", CategoriaSocio.PLENO, EstadoSocio.ACTIVO, true),
                new SocioDTO(MOROSO, "Socio Moroso", CategoriaSocio.PLENO, EstadoSocio.ACTIVO, false));
    }

    @Test
    void listarSinSociosDevuelveUnaListaVacia() {
        given(socios.findAll(Sort.by("id"))).willReturn(List.of());

        assertThat(servicio.listar()).isEmpty();
    }

    /** Un INACTIVO existe: se devuelve con su estado, no es un 404. */
    @Test
    void obtenerDevuelveElSocioConTodosSusCampos() {
        String inactivo = "aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa";
        given(socios.findById(inactivo)).willReturn(Optional.of(
                new Socio(inactivo, "Socio Inactivo", CategoriaSocio.INVESTIGADOR, EstadoSocio.INACTIVO, false)));

        assertThat(servicio.obtener(inactivo)).isEqualTo(
                new SocioDTO(inactivo, "Socio Inactivo", CategoriaSocio.INVESTIGADOR, EstadoSocio.INACTIVO, false));
    }

    @Test
    void obtenerUnoQueNoEsSocioLanza404SocioNoEncontrado() {
        given(socios.findById(NO_SOCIO)).willReturn(Optional.empty());

        SocioNoEncontradoException error =
                catchThrowableOfType(SocioNoEncontradoException.class, () -> servicio.obtener(NO_SOCIO));

        assertThat(error.getEstado()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(error.getCodigo()).isEqualTo("SOCIO_NO_ENCONTRADO");
        assertThat(error.getMessage()).isEqualTo("No existe el socio " + NO_SOCIO);
    }
}
