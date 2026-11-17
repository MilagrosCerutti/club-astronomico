package ar.edu.utn.frc.club.observaciones.reserva.dto;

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

/** Las validaciones de ReservaPedido, con el validador real de Jakarta. El 400 por HTTP lo prueba el controller. */
class ReservaPedidoTest {

    private static final Instant INICIO = Instant.parse("2026-11-15T02:00:00Z");
    private static final Instant FIN = Instant.parse("2026-11-15T04:00:00Z");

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

    private static List<String> camposConError(ReservaPedido pedido) {
        return validador.validate(pedido).stream()
                .map(ConstraintViolation::getPropertyPath)
                .map(Object::toString)
                .toList();
    }

    @Test
    void unPedidoCompletoEsValido() {
        assertThat(camposConError(new ReservaPedido(3L, 6L, 1L, INICIO, FIN))).isEmpty();
    }

    /** Anexo A.5: sitioId es opcional. */
    @Test
    void sinSitioTambienEsValido() {
        assertThat(camposConError(new ReservaPedido(3L, 6L, null, INICIO, FIN))).isEmpty();
    }

    /** Sin instantes, informa solo @NotNull: el control del minuto exacto no agrega un error más. */
    @Test
    void losCamposObligatoriosSeInformanUnoPorUno() {
        assertThat(camposConError(new ReservaPedido(null, null, 1L, null, null)))
                .containsExactlyInAnyOrder("equipoId", "objetoId", "inicio", "fin");
    }

    /** Decisión 0013, punto 4: HorizonsAdapter los rechazaría y el pedido terminaría en 500. */
    @Test
    void unInicioConSegundosEsInvalido() {
        assertThat(camposConError(new ReservaPedido(3L, 6L, 1L, INICIO.plusSeconds(30), FIN)))
                .containsExactly("instantesEnMinutoExacto");
    }

    @Test
    void unFinConNanosegundosEsInvalido() {
        assertThat(camposConError(new ReservaPedido(3L, 6L, 1L, INICIO, FIN.plusNanos(1))))
                .containsExactly("instantesEnMinutoExacto");
    }

    // --- Inicio anterior al fin (franja semiabierta, plan 2.1; documento 17 de D) ------------------

    @Test
    void unInicioPosteriorAlFinEsInvalido() {
        assertThat(camposConError(new ReservaPedido(3L, 6L, 1L, FIN, INICIO)))
                .containsExactly("inicioAnteriorAlFin");
    }

    /** Valor límite: con la franja semiabierta [inicio, fin), inicio igual al fin es una franja vacía. */
    @Test
    void unInicioIgualAlFinEsInvalido() {
        assertThat(camposConError(new ReservaPedido(3L, 6L, 1L, INICIO, INICIO)))
                .containsExactly("inicioAnteriorAlFin");
    }

    /** Valor límite del otro lado: un minuto de diferencia es una franja válida. La duración la controla R13 (422). */
    @Test
    void unFinUnMinutoDespuesDelInicioEsValidoParaElPedido() {
        assertThat(camposConError(new ReservaPedido(3L, 6L, 1L, INICIO, INICIO.plusSeconds(60)))).isEmpty();
    }

    /** Sin fin, informa solo @NotNull: el control de inicio y fin no agrega un error más. */
    @Test
    void sinFinSeInformaSoloElFin() {
        assertThat(camposConError(new ReservaPedido(3L, 6L, 1L, INICIO, null))).containsExactly("fin");
    }
}
