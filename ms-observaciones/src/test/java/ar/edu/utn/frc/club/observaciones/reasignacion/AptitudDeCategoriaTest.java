package ar.edu.utn.frc.club.observaciones.reasignacion;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import ar.edu.utn.frc.club.observaciones.catalogo.CategoriaObservacion;
import ar.edu.utn.frc.club.observaciones.cliente.equipamiento.Aptitud;

/** El mapeo del Anexo A.2 (decisión 0018, punto 1). */
class AptitudDeCategoriaTest {

    @Test
    void unObjetoBrillanteSeObservaConUnEquipoPlanetario() {
        assertThat(AptitudDeCategoria.de(CategoriaObservacion.BRILLANTE)).isEqualTo(Aptitud.PLANETARIA);
    }

    @Test
    void unObjetoDeCieloProfundoSeObservaConUnEquipoDeCieloProfundo() {
        assertThat(AptitudDeCategoria.de(CategoriaObservacion.CIELO_PROFUNDO)).isEqualTo(Aptitud.CIELO_PROFUNDO);
    }

    /** AMBAS no se pide nunca: A.3 ya incluye esos equipos en las otras dos. */
    @ParameterizedTest
    @EnumSource(CategoriaObservacion.class)
    void nuncaPideAmbas(CategoriaObservacion categoria) {
        assertThat(AptitudDeCategoria.de(categoria)).isNotEqualTo(Aptitud.AMBAS);
    }
}
