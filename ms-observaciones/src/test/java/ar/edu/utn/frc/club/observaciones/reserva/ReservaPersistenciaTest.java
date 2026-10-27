package ar.edu.utn.frc.club.observaciones.reserva;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.context.annotation.Import;

import ar.edu.utn.frc.club.commons.tiempo.FranjaHoraria;
import ar.edu.utn.frc.club.observaciones.PostgresDePrueba;
import ar.edu.utn.frc.club.observaciones.aviso.Aviso;
import ar.edu.utn.frc.club.observaciones.cliente.socios.CategoriaSocio;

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
