package ar.edu.utn.frc.club.commons.error;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class ExcepcionesTest {

    @Test
    void reglaNegocioEs422ConReglaYCodigo() {
        ReglaNegocioException ex = new ReglaNegocioException("R8", "R8_ALTURA_MINIMA", "Debajo de 25°");

        assertThat(ex.getEstado()).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY);
        assertThat(ex.getRegla()).isEqualTo("R8");
        assertThat(ex.getCodigo()).isEqualTo("R8_ALTURA_MINIMA");
        assertThat(ex.getMessage()).isEqualTo("Debajo de 25°");
    }

    @Test
    void recursoNoEncontradoEs404ConElCodigoQueSePasa() {
        RecursoNoEncontradoException ex = new RecursoNoEncontradoException("RESERVA_NO_ENCONTRADA", "No existe");

        assertThat(ex.getEstado()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(ex.getCodigo()).isEqualTo("RESERVA_NO_ENCONTRADA");
    }

    @Test
    void conflictoEs409ConElCodigoQueSePasa() {
        ConflictoException ex = new ConflictoException("TRANSICION_INVALIDA", "No se puede cerrar");

        assertThat(ex.getEstado()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(ex.getCodigo()).isEqualTo("TRANSICION_INVALIDA");
    }

    @Test
    void prohibidoEs403ConCodigoFijo() {
        ProhibidoException ex = new ProhibidoException("La reserva es de otro socio");

        assertThat(ex.getEstado()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(ex.getCodigo()).isEqualTo(CodigosError.PROHIBIDO);
    }

    @Test
    void servicioNoDisponibleEs503ConCodigoFijoYConservaLaCausa() {
        IOException causa = new IOException("Read timed out");
        ServicioNoDisponibleException ex = new ServicioNoDisponibleException("ms-socios no responde", causa);

        assertThat(ex.getEstado()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
        assertThat(ex.getCodigo()).isEqualTo(CodigosError.SERVICIO_NO_DISPONIBLE);
        assertThat(ex.getCause()).isSameAs(causa);
    }

    @Test
    void todasSonUncheckedParaQueTransactionalHagaRollback() {
        assertThat(new ConflictoException("SOLAPAMIENTO", "x")).isInstanceOf(RuntimeException.class);
    }

    @Test
    void sinCodigoOSinReglaFallaAlCrearla() {
        assertThatThrownBy(() -> new ConflictoException(null, "x")).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new ReglaNegocioException(null, "R8_ALTURA_MINIMA", "x"))
                .isInstanceOf(NullPointerException.class);
    }
}
