package ar.edu.utn.frc.club.observaciones.reserva;

import static ar.edu.utn.frc.club.observaciones.reserva.EstadoReserva.CANCELADA;
import static ar.edu.utn.frc.club.observaciones.reserva.EstadoReserva.CONDICIONAL;
import static ar.edu.utn.frc.club.observaciones.reserva.EstadoReserva.CONFIRMADA;
import static ar.edu.utn.frc.club.observaciones.reserva.EstadoReserva.FINALIZADA;
import static ar.edu.utn.frc.club.observaciones.reserva.EstadoReserva.REACOMODO_PENDIENTE;
import static ar.edu.utn.frc.club.observaciones.reserva.MotivoCancelacion.CLIMA;
import static ar.edu.utn.frc.club.observaciones.reserva.MotivoCancelacion.EQUIPO_NO_DISPONIBLE;
import static ar.edu.utn.frc.club.observaciones.reserva.MotivoCancelacion.NO_VIABLE;
import static ar.edu.utn.frc.club.observaciones.reserva.MotivoCancelacion.SOCIO;
import static ar.edu.utn.frc.club.observaciones.reserva.ReservasDePrueba.FRANJA;
import static ar.edu.utn.frc.club.observaciones.reserva.ReservasDePrueba.cieloSinVerificar;
import static ar.edu.utn.frc.club.observaciones.reserva.ReservasDePrueba.enEstado;
import static ar.edu.utn.frc.club.observaciones.reserva.ReservasDePrueba.factible;
import static ar.edu.utn.frc.club.observaciones.reserva.ReservasDePrueba.nueva;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.Arrays;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Stream;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.http.HttpStatus;

import ar.edu.utn.frc.club.commons.error.ConflictoException;
import ar.edu.utn.frc.club.commons.tiempo.FranjaHoraria;
import ar.edu.utn.frc.club.observaciones.factibilidad.Advertencia;
import ar.edu.utn.frc.club.observaciones.factibilidad.Veredicto;

/**
 * Tabla de transiciones del dominio v4, §11 (plan 3: un test por transición válida y al menos una inválida
 * por estado). Al final, la matriz completa de estado × operación y de estado × motivo: es el criterio de
 * aceptación "ninguna transición fuera de la tabla es posible" escrito como test.
 */
class ReservaEstadosTest {

    private static final FranjaHoraria OTRA_FRANJA = new FranjaHoraria(Instant.parse("2026-11-16T02:00:00Z"),
            Instant.parse("2026-11-16T03:30:00Z"));

    /** 409 con el código de A.4. */
    private static void assertTransicionInvalida(ThrowingCallable operacion) {
        assertThatThrownBy(operacion)
                .isInstanceOf(ConflictoException.class)
                .satisfies(e -> {
                    ConflictoException conflicto = (ConflictoException) e;
                    assertThat(conflicto.getEstado()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(conflicto.getCodigo()).isEqualTo("TRANSICION_INVALIDA");
                });
    }

    @Nested
    class Creacion {

        @Test
        void nuevaQueSeConfirmaQuedaConfirmadaConLaEvaluacionYSusAdvertencias() {
            Reserva reserva = nueva();

            reserva.confirmar(factible(Advertencia.RIESGO_ROCIO));

            assertThat(reserva.getEstado()).isEqualTo(CONFIRMADA);
            assertThat(reserva.getAdvertencias()).containsExactly(Advertencia.RIESGO_ROCIO);
            assertThat(reserva.getUltimaEvaluacion()).isEqualTo(
                    new UltimaEvaluacion(Veredicto.FACTIBLE, null, null, null, ReservasDePrueba.AHORA));
        }

        @Test
        void nuevaQueQuedaCondicionalLlevaLaAdvertenciaDeLoQueFaltaVerificar() {
            Reserva reserva = nueva();

            reserva.dejarCondicional(cieloSinVerificar());

            assertThat(reserva.getEstado()).isEqualTo(CONDICIONAL);
            assertThat(reserva.getAdvertencias()).containsExactly(Advertencia.CIELO_SIN_VERIFICAR);
            assertThat(reserva.getUltimaEvaluacion().veredicto()).isEqualTo(Veredicto.CIELO_SIN_VERIFICAR);
        }

        @Test
        void lasEvaluacionesYLosMotivosNoPuedenSerNull() {
            assertThatNullPointerException().isThrownBy(() -> nueva().confirmar(null));
            assertThatNullPointerException().isThrownBy(() -> nueva().dejarCondicional(null));
            assertThatNullPointerException().isThrownBy(() -> nueva().registrarEvaluacion(null));
            assertThatNullPointerException().isThrownBy(() -> nueva().cancelar(null));
            assertThatNullPointerException().isThrownBy(() -> nueva().verificarCancelable(null));
        }
    }

    @Nested
    class DesdeConfirmada {

        @Test
        void modificarCambiaLosDatosSinCambiarElEstado() {
            Reserva reserva = enEstado(CONFIRMADA);

            reserva.modificar(4L, 5L, 2L, OTRA_FRANJA);

            assertThat(reserva.getEstado()).isEqualTo(CONFIRMADA);
            assertThat(reserva.getEquipoId()).isEqualTo(4L);
            assertThat(reserva.getObjetoId()).isEqualTo(5L);
            assertThat(reserva.getSitioId()).isEqualTo(2L);
            assertThat(reserva.getFranja()).isEqualTo(OTRA_FRANJA);
        }

        /** Modificación: el resultado puede volver a ser CONFIRMADA (proceso A, pasos 2 a 7). */
        @Test
        void alModificarPuedeSeguirConfirmada() {
            Reserva reserva = enEstado(CONFIRMADA);

            reserva.modificar(4L, 6L, 1L, OTRA_FRANJA);
            reserva.confirmar(factible());

            assertThat(reserva.getEstado()).isEqualTo(CONFIRMADA);
        }

        /** Modificación: o quedar CONDICIONAL. La reevaluación nunca hace esto (decisión 0008, punto 6). */
        @Test
        void alModificarPuedeQuedarCondicional() {
            Reserva reserva = enEstado(CONFIRMADA);

            reserva.modificar(4L, 6L, 1L, OTRA_FRANJA);
            reserva.dejarCondicional(cieloSinVerificar());

            assertThat(reserva.getEstado()).isEqualTo(CONDICIONAL);
            assertThat(reserva.getAdvertencias()).containsExactly(Advertencia.CIELO_SIN_VERIFICAR);
        }

        /** Decisión 0008, punto 8: la evaluación nueva reemplaza las advertencias. */
        @Test
        void registrarEvaluacionReemplazaLasAdvertenciasSinCambiarElEstado() {
            Reserva reserva = nueva();
            reserva.confirmar(factible(Advertencia.RIESGO_ROCIO));

            reserva.registrarEvaluacion(factible(Advertencia.CLIMA_DESFAVORABLE));

            assertThat(reserva.getEstado()).isEqualTo(CONFIRMADA);
            assertThat(reserva.getAdvertencias()).containsExactly(Advertencia.CLIMA_DESFAVORABLE);
        }

        @Test
        void pasarAReacomodoGuardaConfirmadaComoEstadoAnterior() {
            Reserva reserva = enEstado(CONFIRMADA);

            reserva.pasarAReacomodo();

            assertThat(reserva.getEstado()).isEqualTo(REACOMODO_PENDIENTE);
            assertThat(reserva.getEstadoAnterior()).isEqualTo(CONFIRMADA);
        }

        @Test
        void cancelaElSocio() {
            Reserva reserva = enEstado(CONFIRMADA);

            reserva.cancelar(SOCIO);

            assertThat(reserva.getEstado()).isEqualTo(CANCELADA);
            assertThat(reserva.getMotivoCancelacion()).isEqualTo(SOCIO);
        }

        /** R14: el clima no cumple dentro de las 24 h previas. */
        @Test
        void seCancelaPorClima() {
            Reserva reserva = enEstado(CONFIRMADA);

            reserva.cancelar(CLIMA);

            assertThat(reserva.getEstado()).isEqualTo(CANCELADA);
            assertThat(reserva.getMotivoCancelacion()).isEqualTo(CLIMA);
        }

        @Test
        void cierreDeSesionConAsistenciaGuardaLasHoras() {
            Reserva reserva = enEstado(CONFIRMADA);

            reserva.finalizar(true, 2.0);

            assertThat(reserva.getEstado()).isEqualTo(FINALIZADA);
            assertThat(reserva.getAsistio()).isTrue();
            assertThat(reserva.getHorasUso()).isEqualTo(2.0);
            assertThat(reserva.isCierreAutomatico()).isFalse();
        }

        /** A.5: si no asistió, las horas se ignoran (decisión 0008, punto 7). */
        @Test
        void cierreDeSesionSinAsistenciaDejaLasHorasEnNull() {
            Reserva reserva = enEstado(CONFIRMADA);

            reserva.finalizar(false, 2.0);

            assertThat(reserva.getEstado()).isEqualTo(FINALIZADA);
            assertThat(reserva.getAsistio()).isFalse();
            assertThat(reserva.getHorasUso()).isNull();
        }

        /** Proceso B, paso 6: sin horas ni inasistencia. */
        @Test
        void cierreAutomaticoNoRegistraAsistenciaNiHoras() {
            Reserva reserva = enEstado(CONFIRMADA);

            reserva.finalizarAutomaticamente();

            assertThat(reserva.getEstado()).isEqualTo(FINALIZADA);
            assertThat(reserva.isCierreAutomatico()).isTrue();
            assertThat(reserva.getAsistio()).isNull();
            assertThat(reserva.getHorasUso()).isNull();
        }

        @Test
        void reasignarUnaConfirmadaEs409() {
            assertTransicionInvalida(() -> enEstado(CONFIRMADA).reasignar(4L));
        }

        /** Su cielo ya se verificó: no está en la tabla (decisión 0008, punto 5). */
        @Test
        void cancelarPorNoViableEs409() {
            assertTransicionInvalida(() -> enEstado(CONFIRMADA).cancelar(NO_VIABLE));
        }

        /** EQUIPO_NO_DISPONIBLE solo sale de REACOMODO_PENDIENTE (decisión 0008, punto 5). */
        @Test
        void cancelarPorEquipoNoDisponibleEs409() {
            assertTransicionInvalida(() -> enEstado(CONFIRMADA).cancelar(EQUIPO_NO_DISPONIBLE));
        }
    }

    @Nested
    class DesdeCondicional {

        /** La reevaluación completa la verificación del cielo y del clima y el turno cumple. */
        @Test
        void seConfirmaYSeQuitaLaAdvertenciaQueYaNoCorresponde() {
            Reserva reserva = enEstado(CONDICIONAL);

            reserva.confirmar(factible());

            assertThat(reserva.getEstado()).isEqualTo(CONFIRMADA);
            assertThat(reserva.getAdvertencias()).isEmpty();
        }

        @Test
        void alModificarPuedeSeguirCondicional() {
            Reserva reserva = enEstado(CONDICIONAL);

            reserva.modificar(4L, 6L, 1L, OTRA_FRANJA);
            reserva.dejarCondicional(cieloSinVerificar());

            assertThat(reserva.getEstado()).isEqualTo(CONDICIONAL);
            assertThat(reserva.getFranja()).isEqualTo(OTRA_FRANJA);
        }

        @Test
        void registrarEvaluacionNoCambiaElEstado() {
            Reserva reserva = enEstado(CONDICIONAL);

            reserva.registrarEvaluacion(cieloSinVerificar());

            assertThat(reserva.getEstado()).isEqualTo(CONDICIONAL);
        }

        @Test
        void pasarAReacomodoGuardaCondicionalComoEstadoAnterior() {
            Reserva reserva = enEstado(CONDICIONAL);

            reserva.pasarAReacomodo();

            assertThat(reserva.getEstado()).isEqualTo(REACOMODO_PENDIENTE);
            assertThat(reserva.getEstadoAnterior()).isEqualTo(CONDICIONAL);
        }

        @Test
        void cancelaElSocio() {
            Reserva reserva = enEstado(CONDICIONAL);

            reserva.cancelar(SOCIO);

            assertThat(reserva.getEstado()).isEqualTo(CANCELADA);
            assertThat(reserva.getMotivoCancelacion()).isEqualTo(SOCIO);
        }

        @Test
        void seCancelaPorClima() {
            Reserva reserva = enEstado(CONDICIONAL);

            reserva.cancelar(CLIMA);

            assertThat(reserva.getMotivoCancelacion()).isEqualTo(CLIMA);
        }

        /** Proceso B, paso 2: el cielo no lo permite. */
        @Test
        void seCancelaPorqueNoEsViable() {
            Reserva reserva = enEstado(CONDICIONAL);

            reserva.cancelar(NO_VIABLE);

            assertThat(reserva.getEstado()).isEqualTo(CANCELADA);
            assertThat(reserva.getMotivoCancelacion()).isEqualTo(NO_VIABLE);
        }

        /** R12: al llegar el turno se usa y se cierra normalmente. */
        @Test
        void seCierraNormalmente() {
            Reserva reserva = enEstado(CONDICIONAL);

            reserva.finalizar(true, 1.5);

            assertThat(reserva.getEstado()).isEqualTo(FINALIZADA);
            assertThat(reserva.getHorasUso()).isEqualTo(1.5);
        }

        @Test
        void cierreAutomatico() {
            Reserva reserva = enEstado(CONDICIONAL);

            reserva.finalizarAutomaticamente();

            assertThat(reserva.getEstado()).isEqualTo(FINALIZADA);
            assertThat(reserva.isCierreAutomatico()).isTrue();
        }

        @Test
        void reasignarUnaCondicionalEs409() {
            assertTransicionInvalida(() -> enEstado(CONDICIONAL).reasignar(4L));
        }

        @Test
        void cancelarPorEquipoNoDisponibleEs409() {
            assertTransicionInvalida(() -> enEstado(CONDICIONAL).cancelar(EQUIPO_NO_DISPONIBLE));
        }
    }

    @Nested
    class DesdeReacomodoPendiente {

        @Test
        void reasignarVuelveAConfirmadaConElEquipoNuevo() {
            Reserva reserva = enEstado(REACOMODO_PENDIENTE);

            reserva.reasignar(4L);

            assertThat(reserva.getEstado()).isEqualTo(CONFIRMADA);
            assertThat(reserva.getEquipoId()).isEqualTo(4L);
        }

        /** Plan 9.2: una CONDICIONAL reasignada no queda CONFIRMADA, vuelve a CONDICIONAL. */
        @Test
        void unaCondicionalReasignadaSigueCondicional() {
            Reserva reserva = enEstado(CONDICIONAL);
            reserva.pasarAReacomodo();

            reserva.reasignar(4L);

            assertThat(reserva.getEstado()).isEqualTo(CONDICIONAL);
            assertThat(reserva.getAdvertencias()).containsExactly(Advertencia.CIELO_SIN_VERIFICAR);
        }

        /** C.4: el equipo original vuelve a ser candidato si está operativo otra vez. */
        @Test
        void sePuedeReasignarAlMismoEquipo() {
            Reserva reserva = enEstado(REACOMODO_PENDIENTE);

            reserva.reasignar(3L);

            assertThat(reserva.getEstado()).isEqualTo(CONFIRMADA);
            assertThat(reserva.getEquipoId()).isEqualTo(3L);
        }

        /** R15: el socio cancela sin penalidad (la penalidad la decide la tarea 4). */
        @Test
        void cancelaElSocio() {
            Reserva reserva = enEstado(REACOMODO_PENDIENTE);

            reserva.cancelar(SOCIO);

            assertThat(reserva.getEstado()).isEqualTo(CANCELADA);
            assertThat(reserva.getMotivoCancelacion()).isEqualTo(SOCIO);
        }

        /** R16: llega el inicio del turno sin reasignar. */
        @Test
        void seCancelaPorEquipoNoDisponible() {
            Reserva reserva = enEstado(REACOMODO_PENDIENTE);

            reserva.cancelar(EQUIPO_NO_DISPONIBLE);

            assertThat(reserva.getEstado()).isEqualTo(CANCELADA);
            assertThat(reserva.getMotivoCancelacion()).isEqualTo(EQUIPO_NO_DISPONIBLE);
        }

        /** Recorrido de B sin equivalente (proceso C, paso 6; decisión 0008, punto 5). */
        @Test
        void sinEquivalenteBPasaAReacomodoYDespuesCancelaPorEquipoNoDisponible() {
            Reserva reserva = enEstado(CONFIRMADA);

            reserva.pasarAReacomodo();
            reserva.cancelar(EQUIPO_NO_DISPONIBLE);

            assertThat(reserva.getEstado()).isEqualTo(CANCELADA);
            assertThat(reserva.getMotivoCancelacion()).isEqualTo(EQUIPO_NO_DISPONIBLE);
            assertThat(reserva.getEstadoAnterior()).isEqualTo(CONFIRMADA);
        }

        /** Dominio §11: REACOMODO_PENDIENTE no se puede cerrar a mano. */
        @Test
        void cerrarEs409() {
            assertTransicionInvalida(() -> enEstado(REACOMODO_PENDIENTE).finalizar(true, 2.0));
        }

        @Test
        void cierreAutomaticoEs409() {
            assertTransicionInvalida(() -> enEstado(REACOMODO_PENDIENTE).finalizarAutomaticamente());
        }

        /** No está en la tabla: B mira el estado antes (decisión 0008, punto 9). */
        @Test
        void pasarOtraVezAReacomodoEs409() {
            assertTransicionInvalida(() -> enEstado(REACOMODO_PENDIENTE).pasarAReacomodo());
        }

        @Test
        void modificarEs409() {
            assertTransicionInvalida(() -> enEstado(REACOMODO_PENDIENTE).modificar(4L, 6L, 1L, OTRA_FRANJA));
        }

        /** Proceso B: los pasos 2 a 4 no se aplican a una REACOMODO_PENDIENTE. */
        @Test
        void registrarEvaluacionEs409() {
            assertTransicionInvalida(() -> enEstado(REACOMODO_PENDIENTE).registrarEvaluacion(factible()));
        }

        @Test
        void cancelarPorClimaEs409() {
            assertTransicionInvalida(() -> enEstado(REACOMODO_PENDIENTE).cancelar(CLIMA));
        }
    }

    @Nested
    class DesdeCancelada {

        @Test
        void cancelarOtraVezEs409() {
            assertTransicionInvalida(() -> enEstado(CANCELADA).cancelar(SOCIO));
        }

        /** No se reasigna una cancelada (dominio §11, ejemplo del patrón). */
        @Test
        void reasignarEs409() {
            assertTransicionInvalida(() -> enEstado(CANCELADA).reasignar(4L));
        }

        @Test
        void confirmarEs409() {
            assertTransicionInvalida(() -> enEstado(CANCELADA).confirmar(factible()));
        }
    }

    @Nested
    class DesdeFinalizada {

        /** Plan 9.2: el estado FINALIZADA no acepta cancelar y lanza la excepción de conflicto. */
        @Test
        void cancelarEs409ConUnMensajeQueDiceQueYEnQueEstado() {
            assertThatThrownBy(() -> enEstado(FINALIZADA).cancelar(SOCIO))
                    .isInstanceOf(ConflictoException.class)
                    .hasMessage("No se puede cancelar: la reserva está FINALIZADA");
        }

        @Test
        void cerrarOtraVezEs409() {
            assertTransicionInvalida(() -> enEstado(FINALIZADA).finalizar(true, 2.0));
        }

        @Test
        void pasarAReacomodoEs409() {
            assertTransicionInvalida(() -> enEstado(FINALIZADA).pasarAReacomodo());
        }
    }

    /** C.1: si la transición es inválida, la reserva queda exactamente como estaba. */
    @Test
    void unaTransicionInvalidaNoCambiaNada() {
        Reserva reserva = enEstado(REACOMODO_PENDIENTE);

        assertTransicionInvalida(() -> reserva.modificar(4L, 5L, 2L, OTRA_FRANJA));
        assertTransicionInvalida(() -> reserva.registrarEvaluacion(cieloSinVerificar()));
        assertTransicionInvalida(() -> reserva.cancelar(CLIMA));
        assertTransicionInvalida(() -> reserva.finalizar(false, 2.0));

        assertThat(reserva.getEstado()).isEqualTo(REACOMODO_PENDIENTE);
        assertThat(reserva.getEstadoAnterior()).isEqualTo(CONFIRMADA);
        assertThat(reserva.getEquipoId()).isEqualTo(3L);
        assertThat(reserva.getObjetoId()).isEqualTo(6L);
        assertThat(reserva.getSitioId()).isEqualTo(1L);
        assertThat(reserva.getFranja()).isEqualTo(FRANJA);
        assertThat(reserva.getAdvertencias()).isEmpty();
        assertThat(reserva.getUltimaEvaluacion().veredicto()).isEqualTo(Veredicto.FACTIBLE);
        assertThat(reserva.getMotivoCancelacion()).isNull();
        assertThat(reserva.getAsistio()).isNull();
        assertThat(reserva.getHorasUso()).isNull();
    }

    /** Decisión 0013, punto 3: acepta lo mismo que modificar, y no cambia ningún dato. */
    @ParameterizedTest
    @EnumSource(names = { "CONFIRMADA", "CONDICIONAL" })
    void verificarModificablePasaDondeSePuedeModificar(EstadoReserva estado) {
        Reserva reserva = enEstado(estado);

        assertThatCode(reserva::verificarModificable).doesNotThrowAnyException();

        assertThat(reserva.getEstado()).isEqualTo(estado);
        assertThat(reserva.getEquipoId()).isEqualTo(3L);
        assertThat(reserva.getFranja()).isEqualTo(FRANJA);
    }

    @ParameterizedTest
    @EnumSource(names = { "REACOMODO_PENDIENTE", "CANCELADA", "FINALIZADA" })
    void verificarModificableEs409EnLosDemasEstados(EstadoReserva estado) {
        Reserva reserva = enEstado(estado);

        assertTransicionInvalida(reserva::verificarModificable);

        assertThat(reserva.getEstado()).isEqualTo(estado);
    }

    // ---------------------------------------------------------------------------------------------
    // Matriz completa: la tabla de §11 copiada acá. Todo lo que no figura tiene que dar 409.
    // ---------------------------------------------------------------------------------------------

    /** Las nueve operaciones de A.6, con argumentos fijos. Cancelar usa SOCIO; los motivos van aparte. */
    enum Operacion {
        CONFIRMAR(r -> r.confirmar(factible())),
        DEJAR_CONDICIONAL(r -> r.dejarCondicional(cieloSinVerificar())),
        MODIFICAR(r -> r.modificar(4L, 6L, 1L, OTRA_FRANJA)),
        REGISTRAR_EVALUACION(r -> r.registrarEvaluacion(factible())),
        PASAR_A_REACOMODO(Reserva::pasarAReacomodo),
        REASIGNAR(r -> r.reasignar(4L)),
        CANCELAR(r -> r.cancelar(SOCIO)),
        FINALIZAR(r -> r.finalizar(true, 2.0)),
        FINALIZAR_AUTOMATICAMENTE(Reserva::finalizarAutomaticamente);

        private final Consumer<Reserva> accion;

        Operacion(Consumer<Reserva> accion) {
            this.accion = accion;
        }
    }

    /**
     * Estado de partida → operación → estado de llegada. REASIGNAR desde REACOMODO_PENDIENTE llega a
     * CONFIRMADA porque ReservasDePrueba la arma desde una CONFIRMADA.
     */
    private static final Map<EstadoReserva, Map<Operacion, EstadoReserva>> TABLA = Map.of(
            CONFIRMADA, Map.of(
                    Operacion.CONFIRMAR, CONFIRMADA,
                    Operacion.DEJAR_CONDICIONAL, CONDICIONAL,
                    Operacion.MODIFICAR, CONFIRMADA,
                    Operacion.REGISTRAR_EVALUACION, CONFIRMADA,
                    Operacion.PASAR_A_REACOMODO, REACOMODO_PENDIENTE,
                    Operacion.CANCELAR, CANCELADA,
                    Operacion.FINALIZAR, FINALIZADA,
                    Operacion.FINALIZAR_AUTOMATICAMENTE, FINALIZADA),
            CONDICIONAL, Map.of(
                    Operacion.CONFIRMAR, CONFIRMADA,
                    Operacion.DEJAR_CONDICIONAL, CONDICIONAL,
                    Operacion.MODIFICAR, CONDICIONAL,
                    Operacion.REGISTRAR_EVALUACION, CONDICIONAL,
                    Operacion.PASAR_A_REACOMODO, REACOMODO_PENDIENTE,
                    Operacion.CANCELAR, CANCELADA,
                    Operacion.FINALIZAR, FINALIZADA,
                    Operacion.FINALIZAR_AUTOMATICAMENTE, FINALIZADA),
            REACOMODO_PENDIENTE, Map.of(
                    Operacion.REASIGNAR, CONFIRMADA,
                    Operacion.CANCELAR, CANCELADA),
            CANCELADA, Map.of(),
            FINALIZADA, Map.of());

    /** Decisión 0008, punto 5. */
    private static final Map<EstadoReserva, Set<MotivoCancelacion>> MOTIVOS = Map.of(
            CONFIRMADA, Set.of(SOCIO, CLIMA),
            CONDICIONAL, Set.of(SOCIO, CLIMA, NO_VIABLE),
            REACOMODO_PENDIENTE, Set.of(SOCIO, EQUIPO_NO_DISPONIBLE),
            CANCELADA, Set.of(),
            FINALIZADA, Set.of());

    static Stream<Arguments> estadosPorOperaciones() {
        return Arrays.stream(EstadoReserva.values())
                .flatMap(estado -> Arrays.stream(Operacion.values()).map(op -> Arguments.of(estado, op)));
    }

    static Stream<Arguments> estadosPorMotivos() {
        return Arrays.stream(EstadoReserva.values())
                .flatMap(estado -> Arrays.stream(MotivoCancelacion.values()).map(m -> Arguments.of(estado, m)));
    }

    @ParameterizedTest(name = "{0} + {1}")
    @MethodSource("estadosPorOperaciones")
    void soloLasTransicionesDeLaTablaSonPosibles(EstadoReserva desde, Operacion operacion) {
        Reserva reserva = enEstado(desde);
        EstadoReserva esperado = TABLA.get(desde).get(operacion);

        if (esperado == null) {
            assertTransicionInvalida(() -> operacion.accion.accept(reserva));
            assertThat(reserva.getEstado()).isEqualTo(desde);
        } else {
            operacion.accion.accept(reserva);
            assertThat(reserva.getEstado()).isEqualTo(esperado);
        }
    }

    /** Decisión 0014, punto 1: acepta lo mismo que cancelar, y no cambia ningún dato. */
    @ParameterizedTest(name = "{0} verificada por {1}")
    @MethodSource("estadosPorMotivos")
    void verificarCancelableAceptaLoMismoQueCancelarSinCambiarNada(EstadoReserva desde, MotivoCancelacion motivo) {
        Reserva reserva = enEstado(desde);
        MotivoCancelacion motivoAnterior = reserva.getMotivoCancelacion();

        if (MOTIVOS.get(desde).contains(motivo)) {
            assertThatCode(() -> reserva.verificarCancelable(motivo)).doesNotThrowAnyException();
        } else {
            assertTransicionInvalida(() -> reserva.verificarCancelable(motivo));
        }

        assertThat(reserva.getEstado()).isEqualTo(desde);
        assertThat(reserva.getMotivoCancelacion()).isEqualTo(motivoAnterior);
    }

    @ParameterizedTest(name = "{0} cancelada por {1}")
    @MethodSource("estadosPorMotivos")
    void soloLosMotivosDeLaTablaCancelan(EstadoReserva desde, MotivoCancelacion motivo) {
        Reserva reserva = enEstado(desde);

        if (MOTIVOS.get(desde).contains(motivo)) {
            reserva.cancelar(motivo);
            assertThat(reserva.getEstado()).isEqualTo(CANCELADA);
            assertThat(reserva.getMotivoCancelacion()).isEqualTo(motivo);
        } else {
            assertTransicionInvalida(() -> reserva.cancelar(motivo));
            assertThat(reserva.getEstado()).isEqualTo(desde);
        }
    }
}
