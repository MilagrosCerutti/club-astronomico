package ar.edu.utn.frc.club.observaciones.noche.dto;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;

/**
 * Las validaciones de NochePedido, con el validador real de Jakarta. El 400 por HTTP lo prueba NocheControllerTest.
 * Inicio anterior al fin: franja semiabierta (plan 2.1) y decisión 0030, que modifica la 0024, punto 5.
 */
class NochePedidoTest {

    private static final Instant INICIO = Instant.parse("2026-11-20T00:00:00Z");
    private static final Instant FIN = Instant.parse("2026-11-20T03:00:00Z");
    private static final List<EquipoNochePedido> EQUIPOS = List.of(
            new EquipoNochePedido(3L, "66666666-6666-6666-6666-666666666666", "Instructor Uno"));

    private static ValidatorFactory fabrica;
    private static Validator validador;

    @BeforeAll
    static void crearValidador() {
        fabrica = Validation.buildDefaultValidatorFactory();
        validador = fabrica.getValidator();
    }

    @AfterAll
    static void cerrarValidador() {
        fabrica.close();
    }

    private static List<String> camposConError(NochePedido pedido) {
        return validador.validate(pedido).stream()
                .map(ConstraintViolation::getPropertyPath)
                .map(Object::toString)
                .toList();
    }

    @Test
    void unPedidoConLaFranjaValidaEsValido() {
        assertThat(camposConError(new NochePedido(INICIO, FIN, EQUIPOS))).isEmpty();
    }

    @Test
    void unInicioPosteriorAlFinEsInvalido() {
        assertThat(camposConError(new NochePedido(FIN, INICIO, EQUIPOS))).containsExactly("inicioAnteriorAlFin");
    }

    /** Valor límite: con la franja semiabierta [inicio, fin), inicio igual al fin es una franja vacía. */
    @Test
    void unInicioIgualAlFinEsInvalido() {
        assertThat(camposConError(new NochePedido(INICIO, INICIO, EQUIPOS))).containsExactly("inicioAnteriorAlFin");
    }

    /**
     * Valor límite del otro lado: un nanosegundo de diferencia ya es una franja válida para el pedido. La anticipación
     * de 48 h la controla R18 en el servicio (422).
     */
    @Test
    void unFinUnNanosegundoDespuesDelInicioEsValidoParaElPedido() {
        assertThat(camposConError(new NochePedido(INICIO, INICIO.plusNanos(1), EQUIPOS))).isEmpty();
    }

    /** Sin inicio, informa solo @NotNull: el control de inicio y fin no agrega un error más. */
    @Test
    void sinInicioSeInformaSoloElInicio() {
        assertThat(camposConError(new NochePedido(null, FIN, EQUIPOS))).containsExactly("inicio");
    }

    @Test
    void sinFinSeInformaSoloElFin() {
        assertThat(camposConError(new NochePedido(INICIO, null, EQUIPOS))).containsExactly("fin");
    }

    /** Decisión 0030: con la franja invertida y otro campo inválido, salen los dos. */
    @Test
    void conLaFranjaInvertidaYSinEquiposSalenLosDos() {
        assertThat(camposConError(new NochePedido(FIN, INICIO, null)))
                .containsExactlyInAnyOrder("inicioAnteriorAlFin", "equipos");
    }
}
