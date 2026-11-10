package ar.edu.utn.frc.club.observaciones.noche;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;

import ar.edu.utn.frc.club.observaciones.PostgresDePrueba;
import ar.edu.utn.frc.club.observaciones.aviso.Aviso;

/**
 * El mapeo JPA de Inscripcion contra PostgreSQL real (plan 2.1: Testcontainers, no H2). Cada test guarda, vacía la
 * caché de Hibernate (flush + clear) y vuelve a leer, así lo que se compara sale de la base.
 */
@DataJpaTest
@Import(PostgresDePrueba.class)
class InscripcionPersistenciaTest {

    private static final Long NOCHE = 7L;
    private static final Long OTRA_NOCHE = 8L;
    private static final String VISITANTE = "99999999-9999-9999-9999-999999999999";
    private static final String OTRO_VISITANTE = "aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa";

    @Autowired
    private InscripcionRepository repositorio;

    @Autowired
    private TestEntityManager em;

    private Inscripcion releida(Inscripcion inscripcion) {
        Long id = repositorio.saveAndFlush(inscripcion).getId();
        em.clear();
        return repositorio.findById(id).orElseThrow();
    }

    private static Inscripcion enEstado(EstadoInscripcion estado) {
        return switch (estado) {
            case CONFIRMADA -> Inscripcion.confirmada(NOCHE, VISITANTE, 1);
            case EN_ESPERA -> Inscripcion.enEspera(NOCHE, VISITANTE, 1);
            case CANCELADA -> {
                Inscripcion cancelada = Inscripcion.confirmada(NOCHE, VISITANTE, 1);
                cancelada.cancelar();
                yield cancelada;
            }
        };
    }

    @Test
    void guardaLaNocheElVisitanteYElOrden() {
        Inscripcion leida = releida(Inscripcion.confirmada(NOCHE, VISITANTE, 5));

        assertThat(leida.getId()).isNotNull();
        assertThat(leida.getNocheId()).isEqualTo(NOCHE);
        assertThat(leida.getVisitanteSub()).isEqualTo(VISITANTE);
        assertThat(leida.getOrden()).isEqualTo(5);
    }

    /** Hibernate crea un CHECK con los valores del enum: los tres estados del dominio tienen que entrar. */
    @ParameterizedTest
    @EnumSource(EstadoInscripcion.class)
    void guardaCadaEstadoDelDominio(EstadoInscripcion estado) {
        assertThat(releida(enEstado(estado)).getEstado()).isEqualTo(estado);
    }

    @Test
    void sinAvisoElUltimoAvisoEsNull() {
        assertThat(releida(Inscripcion.confirmada(NOCHE, VISITANTE, 1)).getUltimoAviso()).isNull();
    }

    /** Decisión 0005, punto 5: el aviso se guarda en la inscripción, y es el ultimoAviso del InscripcionDTO. */
    @Test
    void guardaElUltimoAviso() {
        Aviso aviso = new Aviso("Tu inscripción quedó confirmada", Instant.parse("2026-11-10T21:00:00Z"));
        Inscripcion inscripcion = Inscripcion.confirmada(NOCHE, VISITANTE, 1);
        inscripcion.registrarAviso(aviso);

        assertThat(releida(inscripcion).getUltimoAviso()).isEqualTo(aviso);
    }

    /** Decisión 0026, punto 3: la última defensa si dos pedidos calcularan el mismo orden. */
    @Test
    void dosInscripcionesDeLaMismaNocheNoRepitenElOrden() {
        repositorio.saveAndFlush(Inscripcion.confirmada(NOCHE, VISITANTE, 1));

        assertThatThrownBy(() -> repositorio.saveAndFlush(Inscripcion.confirmada(NOCHE, OTRO_VISITANTE, 1)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    /** Anexo C.7: el orden es por noche. */
    @Test
    void elMismoOrdenEnOtraNocheEsValido() {
        repositorio.saveAndFlush(Inscripcion.confirmada(NOCHE, VISITANTE, 1));

        assertThat(releida(Inscripcion.confirmada(OTRA_NOCHE, VISITANTE, 1)).getOrden()).isEqualTo(1);
    }

    /** Decisión 0026, punto 7: la reinscripción es otra fila; la base no impide dos filas de la misma persona. */
    @Test
    void unaPersonaPuedeTenerUnaCanceladaYUnaNuevaEnLaMismaNoche() {
        Inscripcion cancelada = Inscripcion.confirmada(NOCHE, VISITANTE, 1);
        cancelada.cancelar();
        repositorio.saveAndFlush(cancelada);

        Inscripcion nueva = releida(Inscripcion.enEspera(NOCHE, VISITANTE, 2));

        assertThat(nueva.getId()).isNotEqualTo(cancelada.getId());
        assertThat(nueva.getEstado()).isEqualTo(EstadoInscripcion.EN_ESPERA);
    }
}
