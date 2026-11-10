package ar.edu.utn.frc.club.observaciones.noche;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.stream.IntStream;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.test.context.ActiveProfiles;

import ar.edu.utn.frc.club.commons.error.ConflictoException;
import ar.edu.utn.frc.club.commons.tiempo.FranjaHoraria;
import ar.edu.utn.frc.club.observaciones.PostgresDePrueba;
import ar.edu.utn.frc.club.observaciones.noche.dto.InscripcionDTO;

/**
 * Pedidos de verdad al mismo tiempo contra PostgreSQL (decisión 0026, punto 1). Sin @Transactional en el test: cada
 * hilo abre y confirma su propia transacción, como un pedido HTTP. Una barrera suelta todos los hilos juntos.
 * <p>
 * Lo que se comprueba es el resultado final, que tiene que ser correcto en cualquier orden de llegada. Si se saca el
 * bloqueo, estos tests fallan casi siempre, pero depende de cómo se crucen los hilos: lo determinístico es que cada
 * operación pide el bloqueo, y eso lo prueban InscripcionServiceInscribirTest, InscripcionServiceCancelarTest y
 * NocheServiceCharlaAvisoTest.
 */
@SpringBootTest(properties = "reevaluacion.cron=-")
@ActiveProfiles("fake")
@Import({ PostgresDePrueba.class, InscripcionConcurrenciaTest.RelojFijo.class })
class InscripcionConcurrenciaTest {

    private static final int PEDIDOS = 8;
    private static final Instant AHORA = Instant.parse("2026-11-20T12:00:00Z");
    private static final FranjaHoraria FRANJA = new FranjaHoraria(AHORA.plus(Duration.ofHours(72)),
            AHORA.plus(Duration.ofHours(75)));

    @TestConfiguration(proxyBeanMethods = false)
    static class RelojFijo {

        @Bean
        @Primary
        Clock relojFijo() {
            return Clock.fixed(AHORA, ZoneOffset.UTC);
        }
    }

    private record Resultado(List<InscripcionDTO> exitos, List<Throwable> fallas) {
    }

    @Autowired
    private InscripcionService servicio;

    @Autowired
    private InscripcionRepository inscripciones;

    @Autowired
    private NochePublicaRepository noches;

    private ExecutorService hilos;
    private Long nocheId;

    @BeforeEach
    void crearHilos() {
        hilos = Executors.newFixedThreadPool(PEDIDOS);
    }

    /** Sin rollback automático: cada test borra lo que confirmó. */
    @AfterEach
    void limpiar() {
        hilos.shutdownNow();
        inscripciones.deleteAll(inscripciones.findByNocheIdOrderByOrdenAsc(nocheId));
        noches.deleteById(nocheId);
    }

    private void nocheConCupo(int cupo) {
        nocheId = noches.save(new NochePublica(FRANJA,
                List.of(new EquipoAsignado(1L, "instructor-1", "Instructor Uno")), cupo)).getId();
    }

    /** Si un hilo se queda colgado, invokeAll lo cancela y el get del test falla con CancellationException. */
    private Resultado alMismoTiempo(List<Callable<InscripcionDTO>> tareas) throws InterruptedException {
        CyclicBarrier largada = new CyclicBarrier(tareas.size());
        List<Callable<InscripcionDTO>> conLargada = new ArrayList<>();
        for (Callable<InscripcionDTO> tarea : tareas) {
            conLargada.add(() -> {
                largada.await(30, TimeUnit.SECONDS);
                return tarea.call();
            });
        }

        List<InscripcionDTO> exitos = new ArrayList<>();
        List<Throwable> fallas = new ArrayList<>();
        for (Future<InscripcionDTO> futuro : hilos.invokeAll(conLargada, 60, TimeUnit.SECONDS)) {
            try {
                exitos.add(futuro.get());
            } catch (ExecutionException e) {
                fallas.add(e.getCause());
            }
        }
        return new Resultado(exitos, fallas);
    }

    private List<Callable<InscripcionDTO>> inscribirPersonasDistintas(int desde, int hasta) {
        return IntStream.rangeClosed(desde, hasta)
                .mapToObj(i -> (Callable<InscripcionDTO>) () -> servicio.inscribir(nocheId, "visitante-" + i))
                .toList();
    }

    private static void sonConflictos(List<Throwable> fallas, int cantidad, String codigo) {
        assertThat(fallas).hasSize(cantidad).allSatisfy(falla -> assertThat(falla)
                .isInstanceOfSatisfying(ConflictoException.class, e -> assertThat(e.getCodigo()).isEqualTo(codigo)));
    }

    private List<Inscripcion> enLaBase() {
        return inscripciones.findByNocheIdOrderByOrdenAsc(nocheId);
    }

    private long enEstado(EstadoInscripcion estado) {
        return enLaBase().stream().filter(i -> i.getEstado() == estado).count();
    }

    /** Ninguno recibe un error: el segundo espera, no falla. Las confirmadas son las primeras atendidas. */
    @Test
    void ochoPersonasConCupoDosNoLoPasanYNoRepitenOrden() throws Exception {
        nocheConCupo(2);

        Resultado resultado = alMismoTiempo(inscribirPersonasDistintas(1, PEDIDOS));

        assertThat(resultado.fallas()).isEmpty();
        assertThat(enLaBase()).extracting(Inscripcion::getOrden).containsExactly(1, 2, 3, 4, 5, 6, 7, 8);
        assertThat(enLaBase()).extracting(Inscripcion::getEstado).containsExactly(
                EstadoInscripcion.CONFIRMADA, EstadoInscripcion.CONFIRMADA,
                EstadoInscripcion.EN_ESPERA, EstadoInscripcion.EN_ESPERA, EstadoInscripcion.EN_ESPERA,
                EstadoInscripcion.EN_ESPERA, EstadoInscripcion.EN_ESPERA, EstadoInscripcion.EN_ESPERA);
        assertThat(enLaBase()).allSatisfy(inscripcion -> assertThat(inscripcion.getUltimoAviso()).isNotNull());
    }

    @Test
    void laMismaPersonaOchoVecesQuedaUnaSolaVez() throws Exception {
        nocheConCupo(8);
        List<Callable<InscripcionDTO>> tareas = IntStream.range(0, PEDIDOS)
                .mapToObj(i -> (Callable<InscripcionDTO>) () -> servicio.inscribir(nocheId, "visitante-1"))
                .toList();

        Resultado resultado = alMismoTiempo(tareas);

        assertThat(resultado.exitos()).hasSize(1);
        sonConflictos(resultado.fallas(), PEDIDOS - 1, "INSCRIPCION_DUPLICADA");
        assertThat(enLaBase()).hasSize(1);
    }

    /** Si la segunda cancelación no viera la primera, promovería a una segunda persona y pasaría el cupo. */
    @Test
    void cancelarLaMismaInscripcionAlMismoTiempoPromueveAUnaSolaPersona() throws Exception {
        nocheConCupo(1);
        Long id = servicio.inscribir(nocheId, "primera").id();
        servicio.inscribir(nocheId, "segunda");
        servicio.inscribir(nocheId, "tercera");
        List<Callable<InscripcionDTO>> tareas = IntStream.range(0, PEDIDOS)
                .mapToObj(i -> (Callable<InscripcionDTO>) () -> servicio.cancelar(nocheId, id, "primera"))
                .toList();

        Resultado resultado = alMismoTiempo(tareas);

        assertThat(resultado.exitos()).hasSize(1);
        sonConflictos(resultado.fallas(), PEDIDOS - 1, "TRANSICION_INVALIDA");
        assertThat(enLaBase()).extracting(Inscripcion::getEstado).containsExactly(
                EstadoInscripcion.CANCELADA, EstadoInscripcion.CONFIRMADA, EstadoInscripcion.EN_ESPERA);
    }

    /**
     * La regla de la que depende la promoción (decisión 0026, punto 8): si hay alguien EN_ESPERA, las CONFIRMADA son
     * exactamente el cupo. Vale llegue antes la cancelación o las inscripciones.
     */
    @Test
    void cancelarMientrasOtrasSeInscribenNoRompeElCupo() throws Exception {
        nocheConCupo(1);
        Long id = servicio.inscribir(nocheId, "primera").id();
        List<Callable<InscripcionDTO>> tareas = new ArrayList<>(inscribirPersonasDistintas(1, PEDIDOS - 1));
        tareas.add(() -> servicio.cancelar(nocheId, id, "primera"));

        Resultado resultado = alMismoTiempo(tareas);

        assertThat(resultado.fallas()).isEmpty();
        assertThat(enEstado(EstadoInscripcion.CANCELADA)).isEqualTo(1);
        assertThat(enEstado(EstadoInscripcion.CONFIRMADA)).isEqualTo(1);
        assertThat(enEstado(EstadoInscripcion.EN_ESPERA)).isEqualTo(PEDIDOS - 2);
        assertThat(enLaBase()).extracting(Inscripcion::getOrden).containsExactly(1, 2, 3, 4, 5, 6, 7, 8);
    }
}
