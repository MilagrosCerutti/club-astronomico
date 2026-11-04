package ar.edu.utn.frc.club.socios.socio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.PlatformTransactionManager;

import ar.edu.utn.frc.club.socios.socio.dto.CategoriaPedido;
import ar.edu.utn.frc.club.socios.socio.dto.CuotaPedido;
import ar.edu.utn.frc.club.socios.socio.dto.SocioAltaPedido;
import ar.edu.utn.frc.club.socios.socio.dto.SocioDTO;
import ar.edu.utn.frc.club.socios.socio.dto.SocioModificacionPedido;

/**
 * SocioService con el repositorio simulado (decisión 0022, puntos 4 y 5). El TransactionTemplate usa un
 * PlatformTransactionManager simulado, como InasistenciaServiceTest: acá no se prueban las transacciones (eso lo hace
 * SocioIntegracionTest contra PostgreSQL), sino qué hace el servicio con cada respuesta del repositorio.
 */
@ExtendWith(MockitoExtension.class)
class SocioServiceTest {

    private static final String PLENO = "22222222-2222-2222-2222-222222222222";
    private static final String MOROSO = "44444444-4444-4444-4444-444444444444";
    private static final String NO_SOCIO = "66666666-6666-6666-6666-666666666666";
    private static final String NUEVO = "12345678-90ab-cdef-1234-567890abcdef";

    private static final SocioAltaPedido ALTA = new SocioAltaPedido(NUEVO, "Socio Nuevo", CategoriaSocio.INICIAL, true);

    @Mock
    private SocioRepository socios;

    @Mock
    private PlatformTransactionManager administrador;

    @InjectMocks
    private SocioService servicio;

    private static Socio pleno() {
        return new Socio(PLENO, "Socio Pleno", CategoriaSocio.PLENO, EstadoSocio.ACTIVO, true);
    }

    // Consulta

    @Test
    void listarPideLosSociosOrdenadosPorIdYLosMapeaCompletos() {
        given(socios.findAll(Sort.by("id"))).willReturn(List.of(
                pleno(),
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

    // Alta (decisión 0022, punto 5)

    /** Guarda un socio nuevo (save hará persist) y ACTIVO, con los datos del pedido. */
    @Test
    void crearGuardaUnSocioNuevoYActivo() {
        given(socios.saveAndFlush(any(Socio.class))).willAnswer(pedido -> pedido.getArgument(0));

        SocioDTO creado = servicio.crear(ALTA);

        ArgumentCaptor<Socio> guardado = ArgumentCaptor.forClass(Socio.class);
        verify(socios).saveAndFlush(guardado.capture());
        assertThat(guardado.getValue().isNew()).isTrue();
        assertThat(creado).isEqualTo(
                new SocioDTO(NUEVO, "Socio Nuevo", CategoriaSocio.INICIAL, EstadoSocio.ACTIVO, true));
    }

    @Test
    void siLaClaveChocaYElSocioExisteLanza409SocioDuplicado() {
        given(socios.saveAndFlush(any(Socio.class))).willThrow(new DataIntegrityViolationException("socio_pkey"));
        given(socios.existsById(NUEVO)).willReturn(true);

        SocioDuplicadoException error = catchThrowableOfType(SocioDuplicadoException.class, () -> servicio.crear(ALTA));

        assertThat(error.getEstado()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(error.getCodigo()).isEqualTo("SOCIO_DUPLICADO");
    }

    /** El choque no era por el id: se deja pasar el mismo error (500), no se inventa un 409. */
    @Test
    void siChocaYElSocioNoExisteSeRelanzaElMismoError() {
        DataIntegrityViolationException choque = new DataIntegrityViolationException("otra restricción");
        given(socios.saveAndFlush(any(Socio.class))).willThrow(choque);
        given(socios.existsById(NUEVO)).willReturn(false);

        assertThat(catchThrowable(() -> servicio.crear(ALTA))).isSameAs(choque);
    }

    // Cambios: siempre con el bloqueo del socio

    @Test
    void modificarUsaElBloqueoYCambiaNombreYEstado() {
        given(socios.buscarParaActualizar(PLENO)).willReturn(Optional.of(pleno()));

        SocioDTO modificado = servicio.modificar(PLENO, new SocioModificacionPedido("Otro Nombre", EstadoSocio.INACTIVO));

        verify(socios).buscarParaActualizar(PLENO);
        verify(socios, never()).findById(any());
        assertThat(modificado).isEqualTo(
                new SocioDTO(PLENO, "Otro Nombre", CategoriaSocio.PLENO, EstadoSocio.INACTIVO, true));
    }

    @Test
    void cambiarCuotaUsaElBloqueoYCambiaLaCuota() {
        given(socios.buscarParaActualizar(PLENO)).willReturn(Optional.of(pleno()));

        SocioDTO modificado = servicio.cambiarCuota(PLENO, new CuotaPedido(false));

        verify(socios).buscarParaActualizar(PLENO);
        verify(socios, never()).findById(any());
        assertThat(modificado).isEqualTo(
                new SocioDTO(PLENO, "Socio Pleno", CategoriaSocio.PLENO, EstadoSocio.ACTIVO, false));
    }

    @Test
    void cambiarCategoriaUsaElBloqueoYCambiaLaCategoria() {
        given(socios.buscarParaActualizar(PLENO)).willReturn(Optional.of(pleno()));

        SocioDTO modificado = servicio.cambiarCategoria(PLENO, new CategoriaPedido(CategoriaSocio.INVESTIGADOR));

        verify(socios).buscarParaActualizar(PLENO);
        verify(socios, never()).findById(any());
        assertThat(modificado).isEqualTo(
                new SocioDTO(PLENO, "Socio Pleno", CategoriaSocio.INVESTIGADOR, EstadoSocio.ACTIVO, true));
    }

    @Test
    void cambiarUnoQueNoEsSocioLanza404() {
        given(socios.buscarParaActualizar(NO_SOCIO)).willReturn(Optional.empty());

        assertThat(catchThrowable(() -> servicio.modificar(NO_SOCIO,
                new SocioModificacionPedido("Nadie", EstadoSocio.ACTIVO)))).isInstanceOf(SocioNoEncontradoException.class);
        assertThat(catchThrowable(() -> servicio.cambiarCuota(NO_SOCIO, new CuotaPedido(true))))
                .isInstanceOf(SocioNoEncontradoException.class);
        assertThat(catchThrowable(() -> servicio.cambiarCategoria(NO_SOCIO, new CategoriaPedido(CategoriaSocio.PLENO))))
                .isInstanceOf(SocioNoEncontradoException.class);
    }
}
