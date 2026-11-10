package ar.edu.utn.frc.club.observaciones.noche;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

import ar.edu.utn.frc.club.commons.error.ConflictoException;
import ar.edu.utn.frc.club.commons.error.RecursoNoEncontradoException;
import ar.edu.utn.frc.club.commons.error.ReglaNegocioException;
import ar.edu.utn.frc.club.commons.tiempo.FranjaHoraria;
import ar.edu.utn.frc.club.observaciones.PostgresDePrueba;
import ar.edu.utn.frc.club.observaciones.aviso.Aviso;
import ar.edu.utn.frc.club.observaciones.aviso.AvisoServiceImpl;
import ar.edu.utn.frc.club.observaciones.noche.dto.InscripcionDTO;
import jakarta.persistence.LockModeType;

/**
 * Inscribirse (proceso D, paso 2; R18 y decisión 0026, puntos 1, 3, 4 y 6) contra PostgreSQL real: el resultado depende
 * de las consultas de cupo, orden y duplicada, que con mocks serían valores escritos a mano. Reloj fijo; cada test hace
 * rollback al terminar. La carrera entre dos pedidos de verdad se prueba aparte.
 */
@DataJpaTest
@ExtendWith(OutputCaptureExtension.class)
@Import({ PostgresDePrueba.class, InscripcionService.class, AvisoServiceImpl.class, InscripcionServiceInscribirTest.Configuracion.class })
class InscripcionServiceInscribirTest {

    private static final Instant AHORA = Instant.parse("2026-11-20T12:00:00Z");
    private static final Instant INICIO = AHORA.plus(Duration.ofHours(72));
    private static final String VISITANTE = "99999999-9999-9999-9999-999999999999";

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

    private void confirmada(Long nocheId, String visitante, int orden) {
        inscripciones.saveAndFlush(Inscripcion.confirmada(nocheId, visitante, orden));
    }

    private void cancelada(Long nocheId, String visitante, int orden) {
        Inscripcion inscripcion = Inscripcion.confirmada(nocheId, visitante, orden);
        inscripcion.cancelar();
        inscripciones.saveAndFlush(inscripcion);
    }

    private void esNocheIniciada(Long nocheId) {
        long antes = inscripciones.count();

        assertThatThrownBy(() -> servicio.inscribir(nocheId, VISITANTE))
                .isInstanceOfSatisfying(ReglaNegocioException.class, e -> {
                    assertThat(e.getRegla()).isEqualTo("R18");
                    assertThat(e.getCodigo()).isEqualTo("R18_NOCHE_INICIADA");
                });
        assertThat(inscripciones.count()).isEqualTo(antes);
    }

    // Cupo

    @Test
    void conLugarQuedaConfirmadaConOrdenUno() {
        Long nocheId = nocheProgramada(2);

        InscripcionDTO resultado = servicio.inscribir(nocheId, VISITANTE);

        assertThat(resultado.id()).isNotNull();
        assertThat(resultado.nocheId()).isEqualTo(nocheId);
        assertThat(resultado.visitanteSub()).isEqualTo(VISITANTE);
        assertThat(resultado.estado()).isEqualTo(EstadoInscripcion.CONFIRMADA);
        assertThat(resultado.orden()).isEqualTo(1);
    }

    @Test
    void elUltimoLugarSeConfirma() {
        Long nocheId = nocheProgramada(2);
        confirmada(nocheId, "otra", 1);

        InscripcionDTO resultado = servicio.inscribir(nocheId, VISITANTE);

        assertThat(resultado.estado()).isEqualTo(EstadoInscripcion.CONFIRMADA);
        assertThat(resultado.orden()).isEqualTo(2);
    }

    @Test
    void conElCupoLlenoQuedaEnEsperaConSuOrden() {
        Long nocheId = nocheProgramada(2);
        confirmada(nocheId, "una", 1);
        confirmada(nocheId, "otra", 2);

        InscripcionDTO resultado = servicio.inscribir(nocheId, VISITANTE);

        assertThat(resultado.estado()).isEqualTo(EstadoInscripcion.EN_ESPERA);
        assertThat(resultado.orden()).isEqualTo(3);
    }

    @Test
    void lasCanceladasNoOcupanLugar() {
        Long nocheId = nocheProgramada(1);
        cancelada(nocheId, "otra", 1);

        assertThat(servicio.inscribir(nocheId, VISITANTE).estado()).isEqualTo(EstadoInscripcion.CONFIRMADA);
    }

    @Test
    void lasEnEsperaNoOcupanLugar() {
        Long nocheId = nocheProgramada(1);
        inscripciones.saveAndFlush(Inscripcion.enEspera(nocheId, "otra", 1));

        assertThat(servicio.inscribir(nocheId, VISITANTE).estado()).isEqualTo(EstadoInscripcion.CONFIRMADA);
    }

    /** R18: en CHARLA se puede inscribir, con el mismo cupo. */
    @Test
    void enCharlaConLugarQuedaConfirmada() {
        Long nocheId = noche(EstadoNoche.CHARLA, INICIO, 1);

        assertThat(servicio.inscribir(nocheId, VISITANTE).estado()).isEqualTo(EstadoInscripcion.CONFIRMADA);
    }

    @Test
    void enCharlaSinLugarQuedaEnEspera() {
        Long nocheId = noche(EstadoNoche.CHARLA, INICIO, 1);
        confirmada(nocheId, "otra", 1);

        assertThat(servicio.inscribir(nocheId, VISITANTE).estado()).isEqualTo(EstadoInscripcion.EN_ESPERA);
    }

    // Orden (decisión 0026, punto 3)

    @Test
    void elOrdenCreceDentroDeCadaNoche() {
        Long nocheId = nocheProgramada(8);
        Long otraNoche = nocheProgramada(8);

        assertThat(servicio.inscribir(nocheId, "una").orden()).isEqualTo(1);
        assertThat(servicio.inscribir(nocheId, "otra").orden()).isEqualTo(2);
        assertThat(servicio.inscribir(otraNoche, "una").orden()).isEqualTo(1);
    }

    /** Si el máximo no contara la cancelada, repetiría el número 2. */
    @Test
    void quienCanceloYSeReinscribeEntraConUnOrdenNuevo() {
        Long nocheId = nocheProgramada(8);
        confirmada(nocheId, "otra", 1);
        cancelada(nocheId, VISITANTE, 2);

        assertThat(servicio.inscribir(nocheId, VISITANTE).orden()).isEqualTo(3);
    }

    // Una sola inscripción no cancelada por persona y noche

    @ParameterizedTest
    @EnumSource(value = EstadoInscripcion.class, names = { "CONFIRMADA", "EN_ESPERA" })
    void unaSegundaInscripcionDeLaMismaPersonaEs409(EstadoInscripcion estado) {
        Long nocheId = nocheProgramada(8);
        inscripciones.saveAndFlush(estado == EstadoInscripcion.CONFIRMADA
                ? Inscripcion.confirmada(nocheId, VISITANTE, 1)
                : Inscripcion.enEspera(nocheId, VISITANTE, 1));

        assertThatThrownBy(() -> servicio.inscribir(nocheId, VISITANTE))
                .isInstanceOf(ConflictoException.class)
                .extracting("codigo").isEqualTo("INSCRIPCION_DUPLICADA");
        assertThat(inscripciones.count()).isEqualTo(1);
    }

    @Test
    void laMismaPersonaSeInscribeEnOtraNoche() {
        Long nocheId = nocheProgramada(8);
        Long otraNoche = nocheProgramada(8);
        confirmada(nocheId, VISITANTE, 1);

        assertThat(servicio.inscribir(otraNoche, VISITANTE).estado()).isEqualTo(EstadoInscripcion.CONFIRMADA);
    }

    // Hasta que la noche empieza (decisión 0026, punto 6)

    @Test
    void unSegundoAntesDelInicioSeInscribe() {
        Long nocheId = noche(EstadoNoche.PROGRAMADA, AHORA.plusSeconds(1), 8);

        assertThat(servicio.inscribir(nocheId, VISITANTE).estado()).isEqualTo(EstadoInscripcion.CONFIRMADA);
    }

    /** 0: la hora exacta del inicio, en la que la noche ya empezó. */
    @ParameterizedTest
    @ValueSource(longs = { 0, 1, 3600 })
    void desdeElInicioEs422(long segundosDespues) {
        esNocheIniciada(noche(EstadoNoche.PROGRAMADA, AHORA.minusSeconds(segundosDespues), 8));
    }

    /** También después del inicio en CHARLA: "también en CHARLA" vale solo hasta que empieza. */
    @Test
    void unaNocheEnCharlaYaEmpezadaEs422() {
        esNocheIniciada(noche(EstadoNoche.CHARLA, AHORA.minusSeconds(1), 8));
    }

    /** El inicio es futuro a propósito: se rechaza por el estado, no por la hora. */
    @Test
    void unaNocheFinalizadaEs422() {
        esNocheIniciada(noche(EstadoNoche.FINALIZADA, INICIO, 8));
    }

    @Test
    void unaNocheInexistenteEs404() {
        assertThatThrownBy(() -> servicio.inscribir(999_999L, VISITANTE))
                .isInstanceOf(RecursoNoEncontradoException.class)
                .extracting("codigo").isEqualTo("NOCHE_NO_ENCONTRADA");
    }

    /** Decisión 0026, punto 4: la hora va antes que la duplicada. */
    @Test
    void unaNocheEmpezadaEs422AunqueLaPersonaYaEsteInscripta() {
        Long nocheId = noche(EstadoNoche.PROGRAMADA, AHORA, 8);
        confirmada(nocheId, VISITANTE, 1);

        esNocheIniciada(nocheId);
    }

    // Aviso (decisión 0026, punto 8)

    /** Se relee de la base: quien avisa guarda la inscripción, porque AvisoService no guarda. */
    @Test
    void alConfirmarQuedaElAvisoGuardado() {
        Long nocheId = nocheProgramada(2);

        InscripcionDTO resultado = servicio.inscribir(nocheId, VISITANTE);
        em.flush();
        em.clear();

        Aviso esperado = new Aviso("Tu inscripción quedó confirmada", AHORA);
        assertThat(resultado.ultimoAviso()).isEqualTo(esperado);
        assertThat(inscripciones.findById(resultado.id()).orElseThrow().getUltimoAviso()).isEqualTo(esperado);
    }

    @Test
    void alQuedarEnEsperaElAvisoDiceSuNumero() {
        Long nocheId = nocheProgramada(1);
        confirmada(nocheId, "otra", 1);

        assertThat(servicio.inscribir(nocheId, VISITANTE).ultimoAviso())
                .isEqualTo(new Aviso("No hay lugar: quedaste en la lista de espera con el número 2", AHORA));
    }

    /** Se guarda antes de avisar (decisión 0026, punto 8): con el aviso primero, el id del log saldría null. */
    @Test
    void elLogDelAvisoLlevaElIdDeLaInscripcion(CapturedOutput salida) {
        Long nocheId = nocheProgramada(2);

        InscripcionDTO resultado = servicio.inscribir(nocheId, VISITANTE);

        assertThat(salida.getOut()).contains("sobre la inscripción " + resultado.id() + " de la noche " + nocheId);
    }

    // Bloqueo (decisión 0026, punto 1). La espera real entre dos pedidos se prueba con hilos, aparte.

    @Test
    void inscribirTomaElBloqueoDeLaNoche() {
        Long nocheId = nocheProgramada(2);
        em.clear();

        servicio.inscribir(nocheId, VISITANTE);

        NochePublica cargada = em.find(NochePublica.class, nocheId);
        assertThat(em.getEntityManager().getLockMode(cargada)).isEqualTo(LockModeType.PESSIMISTIC_WRITE);
    }
}
