package ar.edu.utn.frc.club.equipamiento.equipo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import java.time.Instant;

import org.hibernate.exception.ConstraintViolationException;
import org.hibernate.exception.ConstraintViolationException.ConstraintKind;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import ar.edu.utn.frc.club.equipamiento.PostgresDePrueba;

/**
 * Lo que pasa cuando dos pedidos con la misma reservaId llegan a la vez y los dos insertan: PostgreSQL
 * lo rechaza con la restricción única, y llega como DataIntegrityViolationException con SQLState 23505,
 * que es lo que ConcurrenciaAdvice traduce a 409.
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(PostgresDePrueba.class)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class ReservaRepetidaTest {

    private static final Instant AHORA = Instant.parse("2026-11-15T05:00:00Z");

    @Autowired
    private EquipoRepository equipos;

    @Autowired
    private RegistroHorasRepository registros;

    @AfterEach
    void borrarRegistros() {
        registros.deleteAll();
    }

    @Test
    void elSegundoRegistroConLaMismaReservaChocaComoUnicidad() {
        Equipo dobson = equipos.findById(3L).orElseThrow();
        registros.saveAndFlush(new RegistroHoras(dobson, 42L, 2.5, AHORA));

        Throwable error = catchThrowable(() -> registros.saveAndFlush(new RegistroHoras(dobson, 42L, 2.5, AHORA)));

        assertThat(error).isInstanceOf(DataIntegrityViolationException.class);
        assertThat(error.getCause()).isInstanceOf(ConstraintViolationException.class);
        ConstraintViolationException violacion = (ConstraintViolationException) error.getCause();
        // Lo que usa ConcurrenciaAdvice: el SQLState estándar de unicidad
        assertThat(violacion.getSQLState()).isEqualTo("23505");
        // Por qué no se usa getKind(): en Hibernate 6.6 con PostgreSQL no se completa
        assertThat(violacion.getKind()).isEqualTo(ConstraintKind.OTHER);
    }
}
