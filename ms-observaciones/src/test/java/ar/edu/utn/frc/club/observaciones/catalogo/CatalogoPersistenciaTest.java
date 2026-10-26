package ar.edu.utn.frc.club.observaciones.catalogo;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.annotation.Transactional;
import ar.edu.utn.frc.club.observaciones.PostgresDePrueba;
import ar.edu.utn.frc.club.observaciones.catalogo.dto.ObjetoPedido;

/** Comprueba el SQL inicial, el mapeo JPA y la secuencia de PostgreSQL real. */
@SpringBootTest
@Import(PostgresDePrueba.class)
class CatalogoPersistenciaTest {
    @Autowired CatalogoService servicio;

    @Test
    @Transactional
    void cargaLosNueveObjetosYElSitioDelFixture() {
        assertThat(servicio.listarObjetos()).hasSize(9);
        assertThat(servicio.obtenerObjeto(2L).horizonsId()).isEqualTo("499");
        assertThat(servicio.obtenerObjeto(5L).ascensionRectaGrados()).isEqualTo(10.68333333);
        assertThat(servicio.listarSitios()).singleElement().satisfies(sitio -> {
            assertThat(sitio.id()).isEqualTo(1L);
            assertThat(sitio.latitud()).isEqualTo(-34.6037);
            assertThat(sitio.longitud()).isEqualTo(-58.3816);
            assertThat(sitio.altitudMetros()).isZero();
        });
    }

    @Test
    @Transactional
    void elPrimerObjetoNuevoRecibeIdDiez() {
        var creado = servicio.crearObjeto(new ObjetoPedido("Venus", FuenteObjeto.HORIZONS,
                CategoriaObservacion.BRILLANTE, "299", null, null));
        assertThat(creado.id()).isEqualTo(10L);
    }
}
