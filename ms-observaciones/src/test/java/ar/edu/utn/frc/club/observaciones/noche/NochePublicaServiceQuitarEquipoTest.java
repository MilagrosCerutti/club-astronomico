package ar.edu.utn.frc.club.observaciones.noche;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.List;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import ar.edu.utn.frc.club.commons.tiempo.FranjaHoraria;
import ar.edu.utn.frc.club.observaciones.PostgresDePrueba;
import ar.edu.utn.frc.club.observaciones.aviso.AvisoService;
import ar.edu.utn.frc.club.observaciones.aviso.AvisoServiceImpl;
import ar.edu.utn.frc.club.observaciones.cliente.equipamiento.EquipamientoClient;
import ar.edu.utn.frc.club.observaciones.factibilidad.EvaluadorFactibilidad;
import jakarta.persistence.LockModeType;

/**
 * R20 contra PostgreSQL real (0028-noches-r19-r20.md, puntos 8, 9 y 10, y Anexo C.7). Reloj fijo (reglas del equipo, regla 8):
 * ahora es el 20/11/2026 a las 23:00 UTC. Sin save, los cambios tienen que quedar guardados igual: lo que se compara se
 * relee con flush y clear.
 */
@DataJpaTest
@Import({ PostgresDePrueba.class, NochePublicaServiceImpl.class, AvisoServiceImpl.class, InscripcionService.class,
        NochePublicaServiceQuitarEquipoTest.RelojFijo.class })
class NochePublicaServiceQuitarEquipoTest {

    private static final Instant AHORA = Instant.parse("2026-11-20T23:00:00Z");
    private static final int VISITANTES = 8;
    private static final Long ROTO = 2L;
    private static final FranjaHoraria FUTURA = new FranjaHoraria(Instant.parse("2026-11-22T22:00:00Z"),
            Instant.parse("2026-11-23T01:00:00Z"));
    private static final FranjaHoraria OTRA_FUTURA = new FranjaHoraria(Instant.parse("2026-11-24T22:00:00Z"),
            Instant.parse("2026-11-25T01:00:00Z"));

    @TestConfiguration(proxyBeanMethods = false)
    @EnableConfigurationProperties({ NochesProperties.class, SitioNochesProperties.class })
    static class RelojFijo {

        @Bean
        Clock reloj() {
            return Clock.fixed(AHORA, ZoneOffset.UTC);
        }
    }

    @Autowired
    private NochePublicaService servicio;

    @Autowired
    private InscripcionService inscripcionService;

    @Autowired
    private NochePublicaRepository noches;

    @Autowired
    private InscripcionRepository inscripciones;

    @Autowired
    private TestEntityManager em;

    @MockitoSpyBean
    private AvisoService avisos;

    @MockitoBean
    private EquipamientoClient equipamiento;

    @MockitoBean
    private EvaluadorFactibilidad evaluador;

    private static EquipoAsignado equipo(long id) {
        return new EquipoAsignado(id, "instructor-" + id, "Instructor " + id);
    }

    private Long noche(EstadoNoche estado, FranjaHoraria franja, Long... equipos) {
        List<EquipoAsignado> asignados = Arrays.stream(equipos).map(NochePublicaServiceQuitarEquipoTest::equipo).toList();
        return noches.saveAndFlush(NochesDePrueba.enEstado(estado, franja, asignados, VISITANTES)).getId();
    }

    private Long nocheDeTresEquipos() {
        return noche(EstadoNoche.PROGRAMADA, FUTURA, 1L, ROTO, 3L);
    }

    /** Con orden de 1 a confirmadas, y las que esperan a continuación. */
    private void inscribir(Long nocheId, int confirmadas, int enEspera) {
        IntStream.rangeClosed(1, confirmadas)
                .forEach(orden -> inscripciones.save(Inscripcion.confirmada(nocheId, "visitante-" + orden, orden)));
        IntStream.rangeClosed(confirmadas + 1, confirmadas + enEspera)
                .forEach(orden -> inscripciones.save(Inscripcion.enEspera(nocheId, "visitante-" + orden, orden)));
        inscripciones.flush();
    }

    private Long cancelada(Long nocheId, int orden) {
        Inscripcion inscripcion = Inscripcion.confirmada(nocheId, "visitante-" + orden, orden);
        inscripcion.cancelar();
        return inscripciones.saveAndFlush(inscripcion).getId();
    }

    private NochePublica releida(Long id) {
        em.flush();
        em.clear();
        return noches.findById(id).orElseThrow();
    }

    private List<Inscripcion> enEstado(Long nocheId, EstadoInscripcion estado) {
        em.flush();
        em.clear();
        return inscripciones.findByNocheIdAndEstadoOrderByOrdenAsc(nocheId, estado);
    }

    private List<Integer> ordenes(Long nocheId, EstadoInscripcion estado) {
        return enEstado(nocheId, estado).stream().map(Inscripcion::getOrden).toList();
    }

    private static List<Integer> deA(int desde, int hasta) {
        return IntStream.rangeClosed(desde, hasta).boxed().toList();
    }

    private static List<Long> idsDeEquipos(NochePublica noche) {
        return noche.getEquipos().stream().map(EquipoAsignado::equipoId).toList();
    }

    private void nadieRecibioAvisos() {
        verify(avisos, never()).avisarVisitante(any(), any());
    }

    // R20: baja el cupo y las últimas vuelven a la lista

    /** Plan, sección 3: 24 confirmadas y 3 en espera, se rompe un equipo de 3 con 8 por equipo. */
    @Test
    void conVeinticuatroYTresElCupoBajaA16YLasOchoUltimasQuedanPrimerasEnEspera() {
        Long nocheId = nocheDeTresEquipos();
        inscribir(nocheId, 24, 3);

        servicio.quitarEquipo(ROTO);

        NochePublica noche = releida(nocheId);
        assertThat(noche.getEstado()).isEqualTo(EstadoNoche.PROGRAMADA);
        assertThat(noche.getCupo()).isEqualTo(16);
        assertThat(idsDeEquipos(noche)).containsExactlyInAnyOrder(1L, 3L);
        assertThat(ordenes(nocheId, EstadoInscripcion.CONFIRMADA)).isEqualTo(deA(1, 16));
        assertThat(ordenes(nocheId, EstadoInscripcion.EN_ESPERA)).isEqualTo(deA(17, 27));
    }

    /** R20: se avisa solo a las que vuelven; las que ya esperaban y las que siguen confirmadas no se enteran. */
    @Test
    void soloRecibenElAvisoLasQueVuelvenALaLista() {
        Long nocheId = nocheDeTresEquipos();
        inscribir(nocheId, 24, 3);

        servicio.quitarEquipo(ROTO);

        assertThat(enEstado(nocheId, EstadoInscripcion.CONFIRMADA)).allMatch(i -> i.getUltimoAviso() == null);
        assertThat(enEstado(nocheId, EstadoInscripcion.EN_ESPERA)).allSatisfy(i -> {
            if (i.getOrden() <= 24) {
                assertThat(i.getUltimoAviso().mensaje()).isEqualTo(NochePublicaServiceImpl.AVISO_VUELVE_A_LA_LISTA);
            } else {
                assertThat(i.getUltimoAviso()).isNull();
            }
        });
    }

    @Test
    void conExactamenteElCupoNuevoNadieVuelveALaLista() {
        Long nocheId = nocheDeTresEquipos();
        inscribir(nocheId, 16, 0);

        servicio.quitarEquipo(ROTO);

        assertThat(ordenes(nocheId, EstadoInscripcion.CONFIRMADA)).isEqualTo(deA(1, 16));
        assertThat(ordenes(nocheId, EstadoInscripcion.EN_ESPERA)).isEmpty();
        nadieRecibioAvisos();
    }

    @Test
    void conUnaConfirmadaDeMasVuelveSoloLaUltima() {
        Long nocheId = nocheDeTresEquipos();
        inscribir(nocheId, 17, 0);

        servicio.quitarEquipo(ROTO);

        assertThat(ordenes(nocheId, EstadoInscripcion.CONFIRMADA)).isEqualTo(deA(1, 16));
        assertThat(ordenes(nocheId, EstadoInscripcion.EN_ESPERA)).containsExactly(17);
    }

    @Test
    void unaCanceladaNoOcupaLugar() {
        Long nocheId = nocheDeTresEquipos();
        inscribir(nocheId, 16, 0);
        Long canceladaId = cancelada(nocheId, 17);

        servicio.quitarEquipo(ROTO);

        assertThat(ordenes(nocheId, EstadoInscripcion.EN_ESPERA)).isEmpty();
        assertThat(inscripciones.findById(canceladaId).orElseThrow().getEstado()).isEqualTo(EstadoInscripcion.CANCELADA);
        nadieRecibioAvisos();
    }

    /** 0026-noches-inscripciones.md, punto 8: la regla de la que depende la promoción sigue valiendo después de R20. */
    @Test
    void despuesDeR20AlCancelarUnaConfirmadaSePromueveLaPrimeraDevuelta() {
        Long nocheId = nocheDeTresEquipos();
        inscribir(nocheId, 24, 3);
        servicio.quitarEquipo(ROTO);
        Inscripcion primera = enEstado(nocheId, EstadoInscripcion.CONFIRMADA).get(0);

        inscripcionService.cancelar(nocheId, primera.getId(), primera.getVisitanteSub());

        assertThat(ordenes(nocheId, EstadoInscripcion.CONFIRMADA)).isEqualTo(deA(2, 17));
        assertThat(ordenes(nocheId, EstadoInscripcion.EN_ESPERA)).isEqualTo(deA(18, 27));
    }

    // R20: último equipo

    /** R20 y Anexo C.7: el equipo queda registrado y el cupo no baja. El aviso amplía el dominio (0028-noches-r19-r20.md, punto 9). */
    @Test
    void alQuitarElUltimoEquipoPasaACharlaYAvisaATodasMenosLasCanceladas() {
        Long nocheId = noche(EstadoNoche.PROGRAMADA, FUTURA, ROTO);
        inscribir(nocheId, 8, 1);
        Long canceladaId = cancelada(nocheId, 10);

        servicio.quitarEquipo(ROTO);

        NochePublica noche = releida(nocheId);
        assertThat(noche.getEstado()).isEqualTo(EstadoNoche.CHARLA);
        assertThat(noche.getCupo()).isEqualTo(8);
        assertThat(idsDeEquipos(noche)).containsExactly(ROTO);
        assertThat(ordenes(nocheId, EstadoInscripcion.CONFIRMADA)).isEqualTo(deA(1, 8));
        assertThat(ordenes(nocheId, EstadoInscripcion.EN_ESPERA)).containsExactly(9);
        assertThat(enEstado(nocheId, EstadoInscripcion.CONFIRMADA))
                .allMatch(i -> i.getUltimoAviso().mensaje().equals(NochePublicaServiceImpl.AVISO_SIN_EQUIPOS));
        assertThat(enEstado(nocheId, EstadoInscripcion.EN_ESPERA))
                .allMatch(i -> i.getUltimoAviso().mensaje().equals(NochePublicaServiceImpl.AVISO_SIN_EQUIPOS));
        assertThat(inscripciones.findById(canceladaId).orElseThrow().getUltimoAviso()).isNull();
    }

    // R20: cuándo no se aplica

    /** R20 no se aplica a una noche en CHARLA, y una FINALIZADA ya terminó. */
    @ParameterizedTest
    @EnumSource(value = EstadoNoche.class, names = { "CHARLA", "FINALIZADA" })
    void unaNocheQueNoEstaProgramadaNoCambia(EstadoNoche estado) {
        Long nocheId = noche(estado, FUTURA, 1L, ROTO);
        inscribir(nocheId, 16, 1);

        assertThatCode(() -> servicio.quitarEquipo(ROTO)).doesNotThrowAnyException();

        NochePublica noche = releida(nocheId);
        assertThat(noche.getEstado()).isEqualTo(estado);
        assertThat(noche.getCupo()).isEqualTo(16);
        assertThat(idsDeEquipos(noche)).containsExactlyInAnyOrder(1L, ROTO);
        assertThat(ordenes(nocheId, EstadoInscripcion.CONFIRMADA)).isEqualTo(deA(1, 16));
        nadieRecibioAvisos();
    }

    @Test
    void unaNocheDeOtroEquipoNoCambia() {
        Long nocheId = noche(EstadoNoche.PROGRAMADA, FUTURA, 1L, 3L);
        inscribir(nocheId, 16, 0);

        servicio.quitarEquipo(ROTO);

        NochePublica noche = releida(nocheId);
        assertThat(noche.getCupo()).isEqualTo(16);
        assertThat(idsDeEquipos(noche)).containsExactlyInAnyOrder(1L, 3L);
        nadieRecibioAvisos();
    }

    @Test
    void sinNochesNoHaceNada() {
        assertThatCode(() -> servicio.quitarEquipo(ROTO)).doesNotThrowAnyException();
    }

    @Test
    void sinEquipoEsUnErrorDeQuienLlama() {
        assertThatThrownBy(() -> servicio.quitarEquipo(null)).isInstanceOf(NullPointerException.class);
    }

    @Test
    void unEquipoEnDosNochesSeQuitaDeLasDos() {
        Long una = noche(EstadoNoche.PROGRAMADA, FUTURA, 1L, ROTO);
        Long otra = noche(EstadoNoche.PROGRAMADA, OTRA_FUTURA, ROTO, 3L);

        servicio.quitarEquipo(ROTO);

        assertThat(idsDeEquipos(releida(una))).containsExactly(1L);
        assertThat(idsDeEquipos(releida(otra))).containsExactly(3L);
        assertThat(releida(una).getCupo()).isEqualTo(8);
        assertThat(releida(otra).getCupo()).isEqualTo(8);
    }

    // "Futura" es fin > ahora (0028-noches-r19-r20.md, punto 10)

    /** Borde: una noche que termina justo ahora ya terminó. */
    @Test
    void unaNocheQueTerminaJustoAhoraNoCambia() {
        FranjaHoraria termina = new FranjaHoraria(AHORA.minusSeconds(3 * 3600), AHORA);
        Long nocheId = noche(EstadoNoche.PROGRAMADA, termina, 1L, ROTO);

        servicio.quitarEquipo(ROTO);

        assertThat(releida(nocheId).getCupo()).isEqualTo(16);
    }

    /** Borde: ya empezó y termina un minuto después de ahora. Sigue PROGRAMADA y usa el equipo. */
    @Test
    void unaNocheEnCursoQueNoTerminoBajaSuCupo() {
        FranjaHoraria enCurso = new FranjaHoraria(AHORA.minusSeconds(3 * 3600), AHORA.plusSeconds(60));
        Long nocheId = noche(EstadoNoche.PROGRAMADA, enCurso, 1L, ROTO);

        servicio.quitarEquipo(ROTO);

        assertThat(releida(nocheId).getCupo()).isEqualTo(8);
    }

    // Idempotencia (0028-noches-r19-r20.md, punto 8)

    @Test
    void dosVecesSeguidasLaSegundaNoCambiaNada() {
        Long nocheId = nocheDeTresEquipos();
        inscribir(nocheId, 24, 3);

        servicio.quitarEquipo(ROTO);
        em.flush();
        em.clear();
        servicio.quitarEquipo(ROTO);

        NochePublica noche = releida(nocheId);
        assertThat(noche.getCupo()).isEqualTo(16);
        assertThat(idsDeEquipos(noche)).containsExactlyInAnyOrder(1L, 3L);
        assertThat(ordenes(nocheId, EstadoInscripcion.CONFIRMADA)).isEqualTo(deA(1, 16));
        assertThat(ordenes(nocheId, EstadoInscripcion.EN_ESPERA)).isEqualTo(deA(17, 27));
        verify(avisos, times(8)).avisarVisitante(any(), eq(NochePublicaServiceImpl.AVISO_VUELVE_A_LA_LISTA));
    }

    @Test
    void elUltimoEquipoDosVecesNoRepiteLosAvisos() {
        Long nocheId = noche(EstadoNoche.PROGRAMADA, FUTURA, ROTO);
        inscribir(nocheId, 2, 0);

        servicio.quitarEquipo(ROTO);
        em.flush();
        em.clear();
        servicio.quitarEquipo(ROTO);

        assertThat(releida(nocheId).getEstado()).isEqualTo(EstadoNoche.CHARLA);
        verify(avisos, times(2)).avisarVisitante(any(), eq(NochePublicaServiceImpl.AVISO_SIN_EQUIPOS));
    }

    // Bloqueo (0026-noches-inscripciones.md, punto 2)

    @Test
    void quitarEquipoTomaElBloqueoDeLaNoche() {
        Long nocheId = nocheDeTresEquipos();
        em.clear();

        servicio.quitarEquipo(ROTO);

        NochePublica cargada = em.find(NochePublica.class, nocheId);
        assertThat(em.getEntityManager().getLockMode(cargada)).isEqualTo(LockModeType.PESSIMISTIC_WRITE);
    }
}
