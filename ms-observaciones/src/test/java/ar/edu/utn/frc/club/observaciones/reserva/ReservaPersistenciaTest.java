package ar.edu.utn.frc.club.observaciones.reserva;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.context.annotation.Import;

import ar.edu.utn.frc.club.commons.tiempo.FranjaHoraria;
import ar.edu.utn.frc.club.observaciones.PostgresDePrueba;
import ar.edu.utn.frc.club.observaciones.aviso.Aviso;
import ar.edu.utn.frc.club.observaciones.cliente.socios.CategoriaSocio;
import ar.edu.utn.frc.club.observaciones.factibilidad.Advertencia;
import ar.edu.utn.frc.club.observaciones.factibilidad.ResultadoEvaluacion;
import ar.edu.utn.frc.club.observaciones.factibilidad.Veredicto;

/**
 * El mapeo JPA de Reserva contra PostgreSQL real (plan 2.1: Testcontainers, no H2). Cada test guarda,
 * vacía la caché de Hibernate (flush + clear) y vuelve a leer, así lo que se compara sale de la base.
 */
@DataJpaTest
@Import(PostgresDePrueba.class)
class ReservaPersistenciaTest {

    private static final String SOCIO_PLENO = "22222222-2222-2222-2222-222222222222";
    private static final Instant CREADA_EN = Instant.parse("2026-11-10T21:00:00Z");
    private static final FranjaHoraria FRANJA = new FranjaHoraria(Instant.parse("2026-11-15T02:00:00Z"),
            Instant.parse("2026-11-15T04:00:00Z"));

    @Autowired
    private ReservaRepository repositorio;

    @Autowired
    private TestEntityManager em;

    private Reserva guardarYReleer(Reserva reserva) {
        Long id = repositorio.save(reserva).getId();
        em.flush();
        em.clear();
        return repositorio.findById(id).orElseThrow();
    }

    @Test
    void unaReservaNuevaSeGuardaYSeLeeConTodosSusDatos() {
        Reserva leida = guardarYReleer(new Reserva(SOCIO_PLENO, CategoriaSocio.PLENO, 3L, 6L, 1L, FRANJA, CREADA_EN));

        assertThat(leida.getId()).isNotNull();
        assertThat(leida.getSocioId()).isEqualTo(SOCIO_PLENO);
        assertThat(leida.getCategoriaSocio()).isEqualTo(CategoriaSocio.PLENO);
        assertThat(leida.getEquipoId()).isEqualTo(3L);
        assertThat(leida.getObjetoId()).isEqualTo(6L);
        assertThat(leida.getSitioId()).isEqualTo(1L);
        assertThat(leida.getFranja()).isEqualTo(FRANJA);
        assertThat(leida.getEstado()).isEqualTo(EstadoReserva.CONDICIONAL);
        assertThat(leida.getEstadoAnterior()).isNull();
        assertThat(leida.getAdvertencias()).isEmpty();
        assertThat(leida.getMotivoCancelacion()).isNull();
        assertThat(leida.isCierreAutomatico()).isFalse();
        assertThat(leida.getAsistio()).isNull();
        assertThat(leida.getHorasUso()).isNull();
        assertThat(leida.getUltimaEvaluacion()).isNull();
        assertThat(leida.getUltimoAviso()).isNull();
        assertThat(leida.getCreadaEn()).isEqualTo(CREADA_EN);
    }

    @Test
    void elUltimoAvisoSeGuardaEmbebidoEnLaReserva() {
        Reserva reserva = new Reserva(SOCIO_PLENO, CategoriaSocio.PLENO, 3L, 6L, 1L, FRANJA, CREADA_EN);
        reserva.registrarAviso(new Aviso("Tu reserva quedó confirmada", CREADA_EN));

        assertThat(guardarYReleer(reserva).getUltimoAviso())
                .isEqualTo(new Aviso("Tu reserva quedó confirmada", CREADA_EN));
    }

    /** Lo que llenan las transiciones: estado anterior, advertencias (tabla reserva_advertencia) y evaluación embebida. */
    @Test
    void unaReservaEnReacomodoSeLeeConSuEstadoAnteriorSusAdvertenciasYSuEvaluacion() {
        Reserva reserva = ReservasDePrueba.nueva();
        reserva.dejarCondicional(ReservasDePrueba.cieloSinVerificar());
        reserva.registrarEvaluacion(new ResultadoEvaluacion(Veredicto.CIELO_SIN_VERIFICAR, null, null,
                "Horizons no respondió", List.of(Advertencia.CIELO_SIN_VERIFICAR, Advertencia.RIESGO_ROCIO),
                false, true, CREADA_EN));
        reserva.pasarAReacomodo();

        Reserva leida = guardarYReleer(reserva);

        assertThat(leida.getEstado()).isEqualTo(EstadoReserva.REACOMODO_PENDIENTE);
        assertThat(leida.getEstadoAnterior()).isEqualTo(EstadoReserva.CONDICIONAL);
        assertThat(leida.getAdvertencias())
                .containsExactlyInAnyOrder(Advertencia.CIELO_SIN_VERIFICAR, Advertencia.RIESGO_ROCIO);
        assertThat(leida.getUltimaEvaluacion()).isEqualTo(new UltimaEvaluacion(Veredicto.CIELO_SIN_VERIFICAR,
                null, null, "Horizons no respondió", CREADA_EN));
    }

    @Test
    void unaReservaCanceladaSeLeeConSuMotivo() {
        Reserva reserva = ReservasDePrueba.enEstado(EstadoReserva.REACOMODO_PENDIENTE);
        reserva.cancelar(MotivoCancelacion.EQUIPO_NO_DISPONIBLE);

        Reserva leida = guardarYReleer(reserva);

        assertThat(leida.getEstado()).isEqualTo(EstadoReserva.CANCELADA);
        assertThat(leida.getMotivoCancelacion()).isEqualTo(MotivoCancelacion.EQUIPO_NO_DISPONIBLE);
    }

    @Test
    void unaReservaFinalizadaSeLeeConSuCierre() {
        Reserva cerrada = ReservasDePrueba.enEstado(EstadoReserva.CONFIRMADA);
        cerrada.finalizar(true, 2.5);
        Reserva automatica = ReservasDePrueba.enEstado(EstadoReserva.CONDICIONAL);
        automatica.finalizarAutomaticamente();

        Reserva cerradaLeida = guardarYReleer(cerrada);
        Reserva automaticaLeida = guardarYReleer(automatica);

        assertThat(cerradaLeida.getEstado()).isEqualTo(EstadoReserva.FINALIZADA);
        assertThat(cerradaLeida.getAsistio()).isTrue();
        assertThat(cerradaLeida.getHorasUso()).isEqualTo(2.5);
        assertThat(cerradaLeida.isCierreAutomatico()).isFalse();
        assertThat(automaticaLeida.isCierreAutomatico()).isTrue();
        assertThat(automaticaLeida.getAsistio()).isNull();
        assertThat(automaticaLeida.getHorasUso()).isNull();
    }

    /** Plan 2.1: los enums van como texto en la base, no como número. */
    @Test
    void losEnumsSeGuardanComoTexto() {
        Long id = guardarYReleer(new Reserva(SOCIO_PLENO, CategoriaSocio.PLENO, 3L, 6L, 1L, FRANJA, CREADA_EN)).getId();

        Object[] fila = (Object[]) em.getEntityManager()
                .createNativeQuery("select estado, categoria_socio from reserva where id = :id")
                .setParameter("id", id)
                .getSingleResult();

        assertThat(fila).containsExactly("CONDICIONAL", "PLENO");
    }
}
