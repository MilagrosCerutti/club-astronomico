package ar.edu.utn.frc.club.observaciones.noche;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeast;
import static org.mockito.Mockito.atMost;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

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
import java.util.stream.LongStream;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import ar.edu.utn.frc.club.commons.tiempo.FranjaHoraria;
import ar.edu.utn.frc.club.observaciones.PostgresDePrueba;
import ar.edu.utn.frc.club.observaciones.aviso.AvisoService;
import ar.edu.utn.frc.club.observaciones.aviso.AvisoServiceImpl;
import ar.edu.utn.frc.club.observaciones.cliente.equipamiento.EquipamientoClient;
import ar.edu.utn.frc.club.observaciones.factibilidad.EvaluadorFactibilidad;

/**
 * R20 con pedidos de verdad al mismo tiempo contra PostgreSQL (0026-noches-inscripciones.md, puntos 1, 2 y 8, y
 * 0028-noches-r19-r20.md, puntos 2, 8 y 9). Sin la transacción del test: cada hilo abre y confirma la suya, y una barrera
 * los suelta juntos. No usa @SpringBootTest con el perfil fake, porque ahí NochePublicaService es el fake.
 * <p>
 * Lo que se comprueba es el resultado final, que tiene que ser el mismo en cualquier orden de llegada. Lo determinístico
 * es que cada operación pide el bloqueo, y eso lo prueban NochePublicaServiceQuitarEquipoTest, InscripcionServiceInscribirTest
 * e InscripcionServiceCancelarTest.
 */
@DataJpaTest
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@Import({ PostgresDePrueba.class, NochePublicaServiceImpl.class, AvisoServiceImpl.class, InscripcionService.class,
        NochePublicaServiceConcurrenciaTest.Configuracion.class })
class NochePublicaServiceConcurrenciaTest {

    private static final int HILOS = 8;
    private static final Long ROTO = 2L;
    private static final Instant AHORA = Instant.parse("2026-11-20T12:00:00Z");
    private static final FranjaHoraria FRANJA = new FranjaHoraria(AHORA.plus(Duration.ofHours(72)),
            AHORA.plus(Duration.ofHours(75)));

    @TestConfiguration(proxyBeanMethods = false)
    @EnableConfigurationProperties({ NochesProperties.class, SitioNochesProperties.class })
    static class Configuracion {

        @Bean
        Clock reloj() {
            return Clock.fixed(AHORA, ZoneOffset.UTC);
        }
    }

    @MockitoBean
    private EquipamientoClient equipamiento;

    @MockitoBean
    private EvaluadorFactibilidad evaluador;

    @MockitoSpyBean
    private AvisoService avisos;

    @Autowired
    private NochePublicaService servicio;

    @Autowired
    private InscripcionService inscripcionService;

    @Autowired
    private NochePublicaRepository noches;

    @Autowired
    private InscripcionRepository inscripciones;

    private ExecutorService hilos;
    private Long nocheId;

    @BeforeEach
    void crearHilos() {
        hilos = Executors.newFixedThreadPool(HILOS);
    }

    /** Sin rollback automático: cada test borra lo que confirmó. */
    @AfterEach
    void limpiar() {
        hilos.shutdownNow();
        inscripciones.deleteAll(inscripciones.findByNocheIdOrderByOrdenAsc(nocheId));
        noches.deleteById(nocheId);
    }

    /** Una noche con esa cantidad de equipos, de 8 visitantes cada uno, y las confirmadas con orden de 1 en adelante. */
    private void noche(int equipos, int confirmadas, int enEspera) {
        List<EquipoAsignado> asignados = LongStream.rangeClosed(1, equipos)
                .mapToObj(id -> new EquipoAsignado(id, "instructor-" + id, "Instructor " + id)).toList();
        nocheId = noches.save(new NochePublica(FRANJA, asignados, 8)).getId();
        List<Inscripcion> iniciales = new ArrayList<>();
        IntStream.rangeClosed(1, confirmadas)
                .forEach(orden -> iniciales.add(Inscripcion.confirmada(nocheId, "visitante-" + orden, orden)));
        IntStream.rangeClosed(confirmadas + 1, confirmadas + enEspera)
                .forEach(orden -> iniciales.add(Inscripcion.enEspera(nocheId, "visitante-" + orden, orden)));
        inscripciones.saveAll(iniciales);
    }

    /** Si un hilo se queda colgado, invokeAll lo cancela y el get falla con CancellationException. */
    private List<Throwable> alMismoTiempo(List<Callable<Void>> tareas) throws InterruptedException {
        CyclicBarrier largada = new CyclicBarrier(tareas.size());
        List<Callable<Void>> conLargada = new ArrayList<>();
        for (Callable<Void> tarea : tareas) {
            conLargada.add(() -> {
                largada.await(30, TimeUnit.SECONDS);
                return tarea.call();
            });
        }

        List<Throwable> fallas = new ArrayList<>();
        for (Future<Void> futuro : hilos.invokeAll(conLargada, 60, TimeUnit.SECONDS)) {
            try {
                futuro.get();
            } catch (ExecutionException e) {
                fallas.add(e.getCause());
            }
        }
        return fallas;
    }

    private Callable<Void> quitar(Long equipoId) {
        return () -> {
            servicio.quitarEquipo(equipoId);
            return null;
        };
    }

    /** Con los equipos: se lee sin transacción, igual que en la pasada. Solo trae PROGRAMADAS: si la noche cambió de estado, falla. */
    private NochePublica leida() {
        return noches.findByEstadoAndFinAfterOrderByIdAsc(EstadoNoche.PROGRAMADA, AHORA).stream()
                .filter(noche -> noche.getId().equals(nocheId)).findFirst().orElseThrow();
    }

    /** También con los equipos y sin transacción, para el caso en que la noche termina en CHARLA. */
    private NochePublica leidaEnCualquierEstado() {
        return noches.findAllByOrderByIdAsc().stream()
                .filter(noche -> noche.getId().equals(nocheId)).findFirst().orElseThrow();
    }

    private List<Integer> ordenes(EstadoInscripcion estado) {
        return inscripciones.findByNocheIdAndEstadoOrderByOrdenAsc(nocheId, estado).stream().map(Inscripcion::getOrden).toList();
    }

    private static List<Integer> deA(int desde, int hasta) {
        return IntStream.rangeClosed(desde, hasta).boxed().toList();
    }

    /**
     * No es un número fijo: depende de cuántas operaciones lleguen antes de R20. En los dos casos que lo usan, si R20 llega
     * primero o último, el excedente va de 4 a 8 (0028-noches-r19-r20.md, punto 8).
     */
    private void vuelvenALaListaDeCuatroAOcho() {
        verify(avisos, atLeast(4)).avisarVisitante(any(), eq(NochePublicaServiceImpl.AVISO_VUELVE_A_LA_LISTA));
        verify(avisos, atMost(8)).avisarVisitante(any(), eq(NochePublicaServiceImpl.AVISO_VUELVE_A_LA_LISTA));
    }

    /** Las de menor orden no vuelven a la lista ni se promueven en ningún orden de llegada, y quien cancela no recibe aviso. */
    private void lasPrimerasNoRecibenAviso(int cantidad) {
        assertThat(inscripciones.findByNocheIdOrderByOrdenAsc(nocheId).subList(0, cantidad))
                .extracting(Inscripcion::getUltimoAviso).containsOnlyNulls();
    }

    /** Llegue antes R20 o las inscripciones, quedan confirmadas las 16 de menor orden. */
    @Test
    void r20MientrasOtrasSeInscribenNoPasaElCupoNuevo() throws Exception {
        noche(3, 20, 0);
        List<Callable<Void>> tareas = new ArrayList<>(IntStream.rangeClosed(1, HILOS - 1)
                .mapToObj(i -> (Callable<Void>) () -> {
                    inscripcionService.inscribir(nocheId, "nueva-" + i);
                    return null;
                }).toList());
        tareas.add(quitar(ROTO));

        List<Throwable> fallas = alMismoTiempo(tareas);

        assertThat(fallas).isEmpty();
        assertThat(leida().getCupo()).isEqualTo(16);
        assertThat(ordenes(EstadoInscripcion.CONFIRMADA)).isEqualTo(deA(1, 16));
        assertThat(ordenes(EstadoInscripcion.EN_ESPERA)).isEqualTo(deA(17, 27));
        vuelvenALaListaDeCuatroAOcho();
        lasPrimerasNoRecibenAviso(16);
    }

    /** La regla de 0026-noches-inscripciones.md, punto 8: si hay alguien EN_ESPERA, las CONFIRMADA son exactamente el cupo. */
    @Test
    void r20MientrasOtrasCancelanMantieneLaRegla() throws Exception {
        noche(3, 24, 3);
        List<Inscripcion> aCancelar = inscripciones.findByNocheIdOrderByOrdenAsc(nocheId).subList(0, HILOS - 1);
        List<Callable<Void>> tareas = new ArrayList<>(aCancelar.stream()
                .map(inscripcion -> (Callable<Void>) () -> {
                    inscripcionService.cancelar(nocheId, inscripcion.getId(), inscripcion.getVisitanteSub());
                    return null;
                }).toList());
        tareas.add(quitar(ROTO));

        List<Throwable> fallas = alMismoTiempo(tareas);

        assertThat(fallas).isEmpty();
        assertThat(leida().getCupo()).isEqualTo(16);
        assertThat(ordenes(EstadoInscripcion.CANCELADA)).isEqualTo(deA(1, 7));
        assertThat(ordenes(EstadoInscripcion.CONFIRMADA)).isEqualTo(deA(8, 23));
        assertThat(ordenes(EstadoInscripcion.EN_ESPERA)).isEqualTo(deA(24, 27));
        vuelvenALaListaDeCuatroAOcho();
        lasPrimerasNoRecibenAviso(16);
    }

    /** 0028-noches-r19-r20.md, puntos 8 y 11: ms-equipamiento puede repetir el aviso. El segundo ya no encuentra el equipo. */
    @Test
    void elMismoAvisoOchoVecesBajaElCupoUnaSolaVez() throws Exception {
        noche(3, 24, 0);
        List<Callable<Void>> tareas = IntStream.range(0, HILOS).mapToObj(i -> quitar(ROTO)).toList();

        List<Throwable> fallas = alMismoTiempo(tareas);

        assertThat(fallas).isEmpty();
        NochePublica noche = leida();
        assertThat(noche.getCupo()).isEqualTo(16);
        assertThat(noche.getEquipos()).extracting(EquipoAsignado::equipoId).containsExactlyInAnyOrder(1L, 3L);
        assertThat(ordenes(EstadoInscripcion.CONFIRMADA)).isEqualTo(deA(1, 16));
        assertThat(ordenes(EstadoInscripcion.EN_ESPERA)).isEqualTo(deA(17, 24));
        verify(avisos, times(8)).avisarVisitante(any(), eq(NochePublicaServiceImpl.AVISO_VUELVE_A_LA_LISTA));
    }

    /** Sin el bloqueo, dos transacciones partirían del mismo cupo y una pisaría a la otra. */
    @Test
    void equiposDistintosALaVezBajanElCupoCadaUno() throws Exception {
        noche(4, 32, 0);
        List<Callable<Void>> tareas = List.of(quitar(1L), quitar(ROTO), quitar(3L));

        List<Throwable> fallas = alMismoTiempo(tareas);

        assertThat(fallas).isEmpty();
        NochePublica noche = leida();
        assertThat(noche.getCupo()).isEqualTo(8);
        assertThat(noche.getEquipos()).extracting(EquipoAsignado::equipoId).containsExactly(4L);
        assertThat(ordenes(EstadoInscripcion.CONFIRMADA)).isEqualTo(deA(1, 8));
        assertThat(ordenes(EstadoInscripcion.EN_ESPERA)).isEqualTo(deA(9, 32));
        verify(avisos, times(24)).avisarVisitante(any(), eq(NochePublicaServiceImpl.AVISO_VUELVE_A_LA_LISTA));
    }

    /**
     * 0028-noches-r19-r20.md, puntos 8 y 9: el primero que entra baja el cupo y el segundo es el último equipo, que pasa la
     * noche a CHARLA sin bajarlo. Queda registrado el que entró segundo, así que no se pide cuál. Son 16 avisos y las 16
     * terminan con ese mensaje: cada persona lo recibió exactamente una vez.
     */
    @Test
    void quitarLosDosEquiposALaVezPasaACharlaYAvisaUnaSolaVez() throws Exception {
        noche(2, 16, 0);
        List<Callable<Void>> tareas = List.of(quitar(1L), quitar(ROTO));

        List<Throwable> fallas = alMismoTiempo(tareas);

        assertThat(fallas).isEmpty();
        NochePublica noche = leidaEnCualquierEstado();
        assertThat(noche.getEstado()).isEqualTo(EstadoNoche.CHARLA);
        assertThat(noche.getCupo()).isEqualTo(8);
        assertThat(noche.getEquipos()).extracting(EquipoAsignado::equipoId).hasSize(1).containsAnyOf(1L, ROTO);
        assertThat(ordenes(EstadoInscripcion.CONFIRMADA)).isEqualTo(deA(1, 8));
        assertThat(ordenes(EstadoInscripcion.EN_ESPERA)).isEqualTo(deA(9, 16));
        verify(avisos, times(8)).avisarVisitante(any(), eq(NochePublicaServiceImpl.AVISO_VUELVE_A_LA_LISTA));
        verify(avisos, times(16)).avisarVisitante(any(), eq(NochePublicaServiceImpl.AVISO_SIN_EQUIPOS));
        assertThat(inscripciones.findByNocheIdOrderByOrdenAsc(nocheId))
                .allMatch(i -> i.getUltimoAviso().mensaje().equals(NochePublicaServiceImpl.AVISO_SIN_EQUIPOS));
    }
}
