package ar.edu.utn.frc.club.observaciones.noche;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

import ar.edu.utn.frc.club.commons.error.ConflictoException;
import ar.edu.utn.frc.club.commons.error.ProhibidoException;
import ar.edu.utn.frc.club.commons.error.RecursoNoEncontradoException;
import ar.edu.utn.frc.club.commons.error.ReglaNegocioException;
import ar.edu.utn.frc.club.commons.tiempo.FranjaHoraria;
import ar.edu.utn.frc.club.observaciones.PostgresDePrueba;
import ar.edu.utn.frc.club.observaciones.aviso.Aviso;
import ar.edu.utn.frc.club.observaciones.aviso.AvisoServiceImpl;
import ar.edu.utn.frc.club.observaciones.noche.dto.InscripcionDTO;
import jakarta.persistence.LockModeType;

/**
 * Cancelar y promover (proceso D, paso 3; R18 y decisión 0026, puntos 5, 6, 7 y 8) contra PostgreSQL real. Reloj fijo;
 * cada test hace rollback al terminar. Lo que se compara se relee de la base con flush y clear.
 */
@DataJpaTest
@Import({ PostgresDePrueba.class, InscripcionService.class, AvisoServiceImpl.class, InscripcionServiceCancelarTest.Configuracion.class })
class InscripcionServiceCancelarTest {

    private static final Instant AHORA = Instant.parse("2026-11-20T12:00:00Z");
    private static final Instant INICIO = AHORA.plus(Duration.ofHours(72));
    private static final String VISITANTE = "99999999-9999-9999-9999-999999999999";
    private static final String OTRA = "aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa";
    private static final Aviso AVISO_PROMOCION = new Aviso("Se liberó un lugar: tu inscripción quedó confirmada", AHORA);

    @TestConfiguration(proxyBeanMethods = false)
    static class Configuracion {

        @Bean
        Clock reloj() {
            return Clock.fixed(AHORA, ZoneOffset.UTC);
        }
    }

    @Autowired
    private InscripcionService servicio;

    @Autowired
    private InscripcionRepository inscripciones;

    @Autowired
    private NochePublicaRepository noches;

    @Autowired
    private TestEntityManager em;

    private Long noche(EstadoNoche estado, Instant inicio, int cupo) {
        FranjaHoraria franja = new FranjaHoraria(inicio, inicio.plus(Duration.ofHours(3)));
        return noches.saveAndFlush(NochesDePrueba.enEstado(estado, franja,
                List.of(new EquipoAsignado(1L, "instructor-1", "Instructor Uno")), cupo)).getId();
    }

    private Long nocheProgramada(int cupo) {
        return noche(EstadoNoche.PROGRAMADA, INICIO, cupo);
    }

    private Long confirmada(Long nocheId, String visitante, int orden) {
        return inscripciones.saveAndFlush(Inscripcion.confirmada(nocheId, visitante, orden)).getId();
    }

    private Long enEspera(Long nocheId, String visitante, int orden) {
        return inscripciones.saveAndFlush(Inscripcion.enEspera(nocheId, visitante, orden)).getId();
    }

    private Long cancelada(Long nocheId, String visitante, int orden) {
        Inscripcion inscripcion = Inscripcion.confirmada(nocheId, visitante, orden);
        inscripcion.cancelar();
        return inscripciones.saveAndFlush(inscripcion).getId();
    }

    /** Vacía la caché para que lo leído salga de la base. */
    private Inscripcion releida(Long id) {
        em.flush();
        em.clear();
        return inscripciones.findById(id).orElseThrow();
    }

    private void esNocheIniciada(ThrowingCallable accion) {
        assertThatThrownBy(accion).isInstanceOfSatisfying(ReglaNegocioException.class, e -> {
            assertThat(e.getRegla()).isEqualTo("R18");
            assertThat(e.getCodigo()).isEqualTo("R18_NOCHE_INICIADA");
        });
    }

    // Cancelar y promover

    @Test
    void alCancelarUnaConfirmadaSePromueveLaPrimeraEnEspera() {
        Long nocheId = nocheProgramada(1);
        Long id = confirmada(nocheId, VISITANTE, 1);
        Long primera = enEspera(nocheId, OTRA, 2);
        Long segunda = enEspera(nocheId, "tercera", 3);

        InscripcionDTO resultado = servicio.cancelar(nocheId, id, VISITANTE);

        assertThat(resultado.id()).isEqualTo(id);
        assertThat(resultado.estado()).isEqualTo(EstadoInscripcion.CANCELADA);
        assertThat(resultado.orden()).isEqualTo(1);
        assertThat(releida(id).getEstado()).isEqualTo(EstadoInscripcion.CANCELADA);
        assertThat(releida(primera).getEstado()).isEqualTo(EstadoInscripcion.CONFIRMADA);
        assertThat(releida(segunda).getEstado()).isEqualTo(EstadoInscripcion.EN_ESPERA);
    }

    /** R18: la primera es la de menor orden, aunque se haya guardado después. */
    @Test
    void laPrimeraEnEsperaEsLaDeMenorOrdenYNoLaDeMenorId() {
        Long nocheId = nocheProgramada(1);
        Long id = confirmada(nocheId, VISITANTE, 1);
        Long ordenMayor = enEspera(nocheId, OTRA, 5);
        Long ordenMenor = enEspera(nocheId, "tercera", 3);

        servicio.cancelar(nocheId, id, VISITANTE);

        assertThat(releida(ordenMenor).getEstado()).isEqualTo(EstadoInscripcion.CONFIRMADA);
        assertThat(releida(ordenMayor).getEstado()).isEqualTo(EstadoInscripcion.EN_ESPERA);
    }

    /** Anexo C.7: la promovida conserva su número, y queda guardado el aviso (proceso D, paso 3). */
    @Test
    void laPromovidaConservaSuOrdenYRecibeElAviso() {
        Long nocheId = nocheProgramada(1);
        Long id = confirmada(nocheId, VISITANTE, 1);
        Long promovida = enEspera(nocheId, OTRA, 7);

        servicio.cancelar(nocheId, id, VISITANTE);

        Inscripcion leida = releida(promovida);
        assertThat(leida.getOrden()).isEqualTo(7);
        assertThat(leida.getUltimoAviso()).isEqualTo(AVISO_PROMOCION);
    }

    /** Decisión 0026, punto 8: quien cancela no recibe aviso, y conserva el anterior. */
    @Test
    void quienCancelaConservaSuUltimoAviso() {
        Long nocheId = nocheProgramada(1);
        Inscripcion inscripcion = Inscripcion.confirmada(nocheId, VISITANTE, 1);
        Aviso anterior = new Aviso("Tu inscripción quedó confirmada", AHORA.minusSeconds(3600));
        inscripcion.registrarAviso(anterior);
        Long id = inscripciones.saveAndFlush(inscripcion).getId();

        InscripcionDTO resultado = servicio.cancelar(nocheId, id, VISITANTE);

        assertThat(resultado.ultimoAviso()).isEqualTo(anterior);
        assertThat(releida(id).getUltimoAviso()).isEqualTo(anterior);
    }

    @Test
    void sinNadieEnEsperaSoloSeCancela() {
        Long nocheId = nocheProgramada(2);
        Long id = confirmada(nocheId, VISITANTE, 1);
        Long otra = confirmada(nocheId, OTRA, 2);

        servicio.cancelar(nocheId, id, VISITANTE);

        assertThat(releida(id).getEstado()).isEqualTo(EstadoInscripcion.CANCELADA);
        assertThat(releida(otra).getEstado()).isEqualTo(EstadoInscripcion.CONFIRMADA);
    }

    /** Proceso D, paso 3: solo una CONFIRMADA libera un lugar. */
    @Test
    void cancelarUnaEnEsperaNoPromueveANadie() {
        Long nocheId = nocheProgramada(1);
        confirmada(nocheId, "primera", 1);
        Long id = enEspera(nocheId, VISITANTE, 2);
        Long siguiente = enEspera(nocheId, OTRA, 3);

        InscripcionDTO resultado = servicio.cancelar(nocheId, id, VISITANTE);

        assertThat(resultado.estado()).isEqualTo(EstadoInscripcion.CANCELADA);
        Inscripcion leida = releida(siguiente);
        assertThat(leida.getEstado()).isEqualTo(EstadoInscripcion.EN_ESPERA);
        assertThat(leida.getOrden()).isEqualTo(3);
        assertThat(leida.getUltimoAviso()).isNull();
    }

    @Test
    void noPromueveAQuienEsperaEnOtraNoche() {
        Long nocheId = nocheProgramada(1);
        Long otraNoche = nocheProgramada(1);
        Long id = confirmada(nocheId, VISITANTE, 1);
        Long deOtraNoche = enEspera(otraNoche, OTRA, 2);

        servicio.cancelar(nocheId, id, VISITANTE);

        assertThat(releida(deOtraNoche).getEstado()).isEqualTo(EstadoInscripcion.EN_ESPERA);
    }

    /** R18 y decisión 0026, punto 6: en CHARLA se cancela y se promueve igual. */
    @Test
    void enCharlaTambienCancelaYPromueve() {
        Long nocheId = noche(EstadoNoche.CHARLA, INICIO, 1);
        Long id = confirmada(nocheId, VISITANTE, 1);
        Long promovida = enEspera(nocheId, OTRA, 2);

        servicio.cancelar(nocheId, id, VISITANTE);

        assertThat(releida(promovida).getEstado()).isEqualTo(EstadoInscripcion.CONFIRMADA);
    }

    // Reinscripción

    /** R18: quien cancela y se reinscribe entra al final. Es una fila nueva (decisión 0026, punto 7). */
    @Test
    void quienCancelaYSeReinscribeEntraAlFinal() {
        Long nocheId = nocheProgramada(1);
        Long id = confirmada(nocheId, VISITANTE, 1);
        enEspera(nocheId, OTRA, 2);

        servicio.cancelar(nocheId, id, VISITANTE);
        InscripcionDTO nueva = servicio.inscribir(nocheId, VISITANTE);

        assertThat(nueva.id()).isNotEqualTo(id);
        assertThat(nueva.estado()).isEqualTo(EstadoInscripcion.EN_ESPERA);
        assertThat(nueva.orden()).isEqualTo(3);
        assertThat(releida(id).getEstado()).isEqualTo(EstadoInscripcion.CANCELADA);
    }

    // Propiedad y existencia (decisión 0026, punto 5)

    @Test
    void cancelarUnaAjenaEs403YNoCambiaNada() {
        Long nocheId = nocheProgramada(1);
        Long id = confirmada(nocheId, OTRA, 1);
        Long enLista = enEspera(nocheId, "tercera", 2);

        assertThatThrownBy(() -> servicio.cancelar(nocheId, id, VISITANTE))
                .isInstanceOf(ProhibidoException.class)
                .extracting("codigo").isEqualTo("PROHIBIDO");

        assertThat(releida(id).getEstado()).isEqualTo(EstadoInscripcion.CONFIRMADA);
        assertThat(releida(enLista).getEstado()).isEqualTo(EstadoInscripcion.EN_ESPERA);
    }

    @Test
    void unaNocheInexistenteEs404() {
        assertThatThrownBy(() -> servicio.cancelar(999_999L, 1L, VISITANTE))
                .isInstanceOf(RecursoNoEncontradoException.class)
                .extracting("codigo").isEqualTo("NOCHE_NO_ENCONTRADA");
    }

    @Test
    void unaInscripcionInexistenteEs404() {
        Long nocheId = nocheProgramada(1);

        assertThatThrownBy(() -> servicio.cancelar(nocheId, 999_999L, VISITANTE))
                .isInstanceOf(RecursoNoEncontradoException.class)
                .extracting("codigo").isEqualTo("INSCRIPCION_NO_ENCONTRADA");
    }

    /** El id existe, pero en esa noche no: no se cancela una inscripción de otra noche por error de URL. */
    @Test
    void unaInscripcionDeOtraNocheEs404() {
        Long nocheId = nocheProgramada(1);
        Long id = confirmada(nocheProgramada(1), VISITANTE, 1);

        assertThatThrownBy(() -> servicio.cancelar(nocheId, id, VISITANTE))
                .isInstanceOf(RecursoNoEncontradoException.class)
                .extracting("codigo").isEqualTo("INSCRIPCION_NO_ENCONTRADA");
        assertThat(releida(id).getEstado()).isEqualTo(EstadoInscripcion.CONFIRMADA);
    }

    // Estado (decisión 0026, punto 5)

    @Test
    void unaYaCanceladaEs409YNoPromueve() {
        Long nocheId = nocheProgramada(1);
        Long id = cancelada(nocheId, VISITANTE, 1);
        Long enLista = enEspera(nocheId, OTRA, 2);

        assertThatThrownBy(() -> servicio.cancelar(nocheId, id, VISITANTE))
                .isInstanceOf(ConflictoException.class)
                .extracting("codigo").isEqualTo("TRANSICION_INVALIDA");
        assertThat(releida(enLista).getEstado()).isEqualTo(EstadoInscripcion.EN_ESPERA);
    }

    // Hasta que la noche empieza (decisión 0026, punto 6)

    @Test
    void unSegundoAntesDelInicioSeCancela() {
        Long nocheId = noche(EstadoNoche.PROGRAMADA, AHORA.plusSeconds(1), 1);
        Long id = confirmada(nocheId, VISITANTE, 1);

        assertThat(servicio.cancelar(nocheId, id, VISITANTE).estado()).isEqualTo(EstadoInscripcion.CANCELADA);
    }

    /** 0: la hora exacta del inicio, en la que la noche ya empezó. */
    @ParameterizedTest
    @ValueSource(longs = { 0, 1, 3600 })
    void desdeElInicioEs422YNoPromueve(long segundosDespues) {
        Long nocheId = noche(EstadoNoche.PROGRAMADA, AHORA.minusSeconds(segundosDespues), 1);
        Long id = confirmada(nocheId, VISITANTE, 1);
        Long enLista = enEspera(nocheId, OTRA, 2);

        esNocheIniciada(() -> servicio.cancelar(nocheId, id, VISITANTE));

        assertThat(releida(id).getEstado()).isEqualTo(EstadoInscripcion.CONFIRMADA);
        assertThat(releida(enLista).getEstado()).isEqualTo(EstadoInscripcion.EN_ESPERA);
    }

    @Test
    void unaNocheEnCharlaYaEmpezadaEs422() {
        Long nocheId = noche(EstadoNoche.CHARLA, AHORA.minusSeconds(1), 1);
        Long id = confirmada(nocheId, VISITANTE, 1);

        esNocheIniciada(() -> servicio.cancelar(nocheId, id, VISITANTE));
    }

    /** El inicio es futuro a propósito: se rechaza por el estado, no por la hora. */
    @Test
    void unaNocheFinalizadaEs422() {
        Long nocheId = noche(EstadoNoche.FINALIZADA, INICIO, 1);
        Long id = confirmada(nocheId, VISITANTE, 1);

        esNocheIniciada(() -> servicio.cancelar(nocheId, id, VISITANTE));
    }

    // Orden de los controles (decisión 0026, punto 5)

    @Test
    void unaAjenaDeUnaNocheEmpezadaEs403YNo422() {
        Long nocheId = noche(EstadoNoche.PROGRAMADA, AHORA, 1);
        Long id = confirmada(nocheId, OTRA, 1);

        assertThatThrownBy(() -> servicio.cancelar(nocheId, id, VISITANTE)).isInstanceOf(ProhibidoException.class);
    }

    @Test
    void unaAjenaYaCanceladaEs403YNo409() {
        Long nocheId = nocheProgramada(1);
        Long id = cancelada(nocheId, OTRA, 1);

        assertThatThrownBy(() -> servicio.cancelar(nocheId, id, VISITANTE)).isInstanceOf(ProhibidoException.class);
    }

    /** "Ya está cancelada" es cierto a cualquier hora: el estado va antes que la hora. */
    @Test
    void unaYaCanceladaDeUnaNocheEmpezadaEs409YNo422() {
        Long nocheId = noche(EstadoNoche.PROGRAMADA, AHORA, 1);
        Long id = cancelada(nocheId, VISITANTE, 1);

        assertThatThrownBy(() -> servicio.cancelar(nocheId, id, VISITANTE))
                .isInstanceOf(ConflictoException.class)
                .extracting("codigo").isEqualTo("TRANSICION_INVALIDA");
    }

    // Bloqueo (decisión 0026, punto 1). La espera real entre dos pedidos se prueba con hilos, aparte.

    @Test
    void cancelarTomaElBloqueoDeLaNoche() {
        Long nocheId = nocheProgramada(1);
        Long id = confirmada(nocheId, VISITANTE, 1);
        em.clear();

        servicio.cancelar(nocheId, id, VISITANTE);

        NochePublica cargada = em.find(NochePublica.class, nocheId);
        assertThat(em.getEntityManager().getLockMode(cargada)).isEqualTo(LockModeType.PESSIMISTIC_WRITE);
    }
}
