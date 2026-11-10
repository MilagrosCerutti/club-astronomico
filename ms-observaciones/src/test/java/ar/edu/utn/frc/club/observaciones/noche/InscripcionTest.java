package ar.edu.utn.frc.club.observaciones.noche;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import ar.edu.utn.frc.club.commons.error.ConflictoException;
import ar.edu.utn.frc.club.observaciones.aviso.Aviso;

/** Las transiciones de la inscripción (proceso D, pasos 2 y 3, y decisión 0026), sin Spring ni base. */
class InscripcionTest {

    private static final Long NOCHE = 7L;
    private static final String VISITANTE = "visitante-1";
    private static final Instant FECHA = Instant.parse("2026-11-10T21:00:00Z");

    private static Inscripcion cancelada() {
        Inscripcion inscripcion = Inscripcion.confirmada(NOCHE, VISITANTE, 3);
        inscripcion.cancelar();
        return inscripcion;
    }

    private static void esTransicionInvalida(ThrowingCallable accion) {
        assertThatThrownBy(accion).isInstanceOf(ConflictoException.class)
                .extracting("codigo").isEqualTo("TRANSICION_INVALIDA");
    }

    // Nacimiento

    @Test
    void confirmadaNaceConSusDatosYSinAviso() {
        Inscripcion inscripcion = Inscripcion.confirmada(NOCHE, VISITANTE, 1);

        assertThat(inscripcion.getNocheId()).isEqualTo(NOCHE);
        assertThat(inscripcion.getVisitanteSub()).isEqualTo(VISITANTE);
        assertThat(inscripcion.getEstado()).isEqualTo(EstadoInscripcion.CONFIRMADA);
        assertThat(inscripcion.getOrden()).isEqualTo(1);
        assertThat(inscripcion.getUltimoAviso()).isNull();
    }

    @Test
    void enEsperaNaceEnLaLista() {
        Inscripcion inscripcion = Inscripcion.enEspera(NOCHE, VISITANTE, 9);

        assertThat(inscripcion.getEstado()).isEqualTo(EstadoInscripcion.EN_ESPERA);
        assertThat(inscripcion.getOrden()).isEqualTo(9);
    }

    /** El orden empieza en 1 (decisión 0026, punto 3): 1 pasa en confirmadaNaceConSusDatosYSinAviso. */
    @ParameterizedTest
    @ValueSource(ints = { 0, -1 })
    void rechazaUnOrdenCeroONegativo(int orden) {
        assertThatIllegalArgumentException().isThrownBy(() -> Inscripcion.confirmada(NOCHE, VISITANTE, orden));
        assertThatIllegalArgumentException().isThrownBy(() -> Inscripcion.enEspera(NOCHE, VISITANTE, orden));
    }

    @Test
    void rechazaNocheOVisitanteNulos() {
        assertThatNullPointerException().isThrownBy(() -> Inscripcion.confirmada(null, VISITANTE, 1));
        assertThatNullPointerException().isThrownBy(() -> Inscripcion.confirmada(NOCHE, null, 1));
    }

    // cancelar

    @Test
    void unaConfirmadaSeCancelaYConservaSuOrden() {
        Inscripcion inscripcion = Inscripcion.confirmada(NOCHE, VISITANTE, 4);

        inscripcion.cancelar();

        assertThat(inscripcion.getEstado()).isEqualTo(EstadoInscripcion.CANCELADA);
        assertThat(inscripcion.getOrden()).isEqualTo(4);
    }

    @Test
    void unaEnEsperaSeCancela() {
        Inscripcion inscripcion = Inscripcion.enEspera(NOCHE, VISITANTE, 9);

        inscripcion.cancelar();

        assertThat(inscripcion.getEstado()).isEqualTo(EstadoInscripcion.CANCELADA);
    }

    @Test
    void unaCanceladaNoSeVuelveACancelar() {
        Inscripcion inscripcion = cancelada();

        esTransicionInvalida(inscripcion::cancelar);
    }

    /** Decisión 0026, punto 5: el servicio pregunta antes de mirar la hora, sin cambiar nada. */
    @Test
    void verificarCancelableNoCambiaElEstado() {
        Inscripcion confirmada = Inscripcion.confirmada(NOCHE, VISITANTE, 1);
        Inscripcion enEspera = Inscripcion.enEspera(NOCHE, VISITANTE, 2);

        confirmada.verificarCancelable();
        enEspera.verificarCancelable();

        assertThat(confirmada.getEstado()).isEqualTo(EstadoInscripcion.CONFIRMADA);
        assertThat(enEspera.getEstado()).isEqualTo(EstadoInscripcion.EN_ESPERA);
    }

    @Test
    void unaCanceladaNoEsCancelable() {
        Inscripcion inscripcion = cancelada();

        esTransicionInvalida(inscripcion::verificarCancelable);
    }

    // promover

    /** Anexo C.7: el orden no cambia, y por eso R20 no necesita renumerar la lista. */
    @Test
    void unaEnEsperaSePromueveYConservaSuOrden() {
        Inscripcion inscripcion = Inscripcion.enEspera(NOCHE, VISITANTE, 9);

        inscripcion.promover();

        assertThat(inscripcion.getEstado()).isEqualTo(EstadoInscripcion.CONFIRMADA);
        assertThat(inscripcion.getOrden()).isEqualTo(9);
    }

    @Test
    void unaConfirmadaNoSePromueve() {
        Inscripcion inscripcion = Inscripcion.confirmada(NOCHE, VISITANTE, 1);

        esTransicionInvalida(inscripcion::promover);
    }

    @Test
    void unaCanceladaNoSePromueve() {
        Inscripcion inscripcion = cancelada();

        esTransicionInvalida(inscripcion::promover);
        assertThat(inscripcion.getEstado()).isEqualTo(EstadoInscripcion.CANCELADA);
    }

    // volverAEspera (R20, 0028-noches-r19-r20.md, punto 8)

    /** Anexo C.7: conserva el orden, y por eso queda delante de las que ya esperaban. */
    @Test
    void unaConfirmadaVuelveAEsperaYConservaSuOrden() {
        Inscripcion inscripcion = Inscripcion.confirmada(NOCHE, VISITANTE, 4);

        inscripcion.volverAEspera();

        assertThat(inscripcion.getEstado()).isEqualTo(EstadoInscripcion.EN_ESPERA);
        assertThat(inscripcion.getOrden()).isEqualTo(4);
    }

    @Test
    void unaEnEsperaNoVuelveAEspera() {
        Inscripcion inscripcion = Inscripcion.enEspera(NOCHE, VISITANTE, 9);

        esTransicionInvalida(inscripcion::volverAEspera);
    }

    @Test
    void unaCanceladaNoVuelveAEspera() {
        Inscripcion inscripcion = cancelada();

        esTransicionInvalida(inscripcion::volverAEspera);
        assertThat(inscripcion.getEstado()).isEqualTo(EstadoInscripcion.CANCELADA);
    }

    // Aviso (decisión 0005, punto 5)

    @Test
    void unSegundoAvisoReemplazaAlPrimero() {
        Inscripcion inscripcion = Inscripcion.confirmada(NOCHE, VISITANTE, 1);

        inscripcion.registrarAviso(new Aviso("Primero", FECHA));
        inscripcion.registrarAviso(new Aviso("Segundo", FECHA.plusSeconds(60)));

        assertThat(inscripcion.getUltimoAviso()).isEqualTo(new Aviso("Segundo", FECHA.plusSeconds(60)));
    }
}
