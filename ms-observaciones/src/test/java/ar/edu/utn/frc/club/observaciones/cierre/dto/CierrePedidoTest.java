package ar.edu.utn.frc.club.observaciones.cierre.dto;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;

/** Las reglas del cuerpo (decisión 0015, punto 8), con Bean Validation real. El tope de horas está en el servicio. */
class CierrePedidoTest {

    private static ValidatorFactory fabrica;
    private static Validator validador;

    @BeforeAll
    static void crearValidador() {
        fabrica = Validation.buildDefaultValidatorFactory();
        validador = fabrica.getValidator();
    }

    @AfterAll
    static void cerrarFabrica() {
        fabrica.close();
    }

    /** Los campos con error, como salen en "errores" del 400. */
    private static List<String> camposConError(CierrePedido pedido) {
        return validador.validate(pedido).stream().map(ConstraintViolation::getPropertyPath).map(Object::toString)
                .sorted().toList();
    }

    @Test
    void elPedidoDeA5EsValido() {
        assertThat(camposConError(new CierrePedido(true, 2.0, new DanioPedido("El enfocador quedó trabado")))).isEmpty();
    }

    @Test
    void elDanioEsOpcional() {
        assertThat(camposConError(new CierrePedido(true, 2.0, null))).isEmpty();
    }

    @Test
    void sinAsistenciaSoloInformaEseCampo() {
        assertThat(camposConError(new CierrePedido(null, null, null))).containsExactly("asistio");
    }

    @Test
    void siAsistioSinHorasNoEsValido() {
        assertThat(camposConError(new CierrePedido(true, null, null))).containsExactly("horasUsoValidas");
    }

    @ParameterizedTest
    @ValueSource(doubles = { 0, -0.5, Double.NaN })
    void siAsistioLasHorasTienenQueSerMayoresQueCero(double horas) {
        assertThat(camposConError(new CierrePedido(true, horas, null))).containsExactly("horasUsoValidas");
    }

    @Test
    void lasHorasMasChicasMayoresQueCeroSonValidas() {
        assertThat(camposConError(new CierrePedido(true, Double.MIN_VALUE, null))).isEmpty();
    }

    /** A.5: si no asistió, las horas se ignoran, aunque vengan inválidas. */
    @ParameterizedTest
    @ValueSource(doubles = { 0, -3 })
    void siNoAsistioLasHorasSeIgnoran(double horas) {
        assertThat(camposConError(new CierrePedido(false, horas, null))).isEmpty();
        assertThat(camposConError(new CierrePedido(false, null, null))).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = { "", "   " })
    void unDanioSinDescripcionNoEsValido(String descripcion) {
        assertThat(camposConError(new CierrePedido(true, 2.0, new DanioPedido(descripcion))))
                .containsExactly("danio.descripcion");
    }

    @Test
    void unDanioConDescripcionNulaNoEsValido() {
        assertThat(camposConError(new CierrePedido(true, 2.0, new DanioPedido(null))))
                .containsExactly("danio.descripcion");
    }

    /** El límite de ms-equipamiento: 1001 caracteres allá sería un 400 que acá se vería como 500. */
    @Test
    void laDescripcionAdmiteHasta1000Caracteres() {
        assertThat(camposConError(new CierrePedido(true, 2.0, new DanioPedido("x".repeat(1000))))).isEmpty();
        assertThat(camposConError(new CierrePedido(true, 2.0, new DanioPedido("x".repeat(1001)))))
                .containsExactly("danio.descripcion");
    }
}
