package ar.edu.utn.frc.club.observaciones.noche;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import ar.edu.utn.frc.club.commons.error.ServicioNoDisponibleException;
import ar.edu.utn.frc.club.commons.tiempo.FranjaHoraria;
import ar.edu.utn.frc.club.observaciones.PostgresDePrueba;
import ar.edu.utn.frc.club.observaciones.aviso.AvisoService;
import ar.edu.utn.frc.club.observaciones.aviso.AvisoServiceImpl;
import ar.edu.utn.frc.club.observaciones.cliente.equipamiento.EquipamientoClient;
import ar.edu.utn.frc.club.observaciones.cliente.equipamiento.EstadoEquipo;
import ar.edu.utn.frc.club.observaciones.factibilidad.Advertencia;
import ar.edu.utn.frc.club.observaciones.factibilidad.ContextoEvaluacion;
import ar.edu.utn.frc.club.observaciones.factibilidad.EvaluadorFactibilidad;
import ar.edu.utn.frc.club.observaciones.factibilidad.ResultadoEvaluacion;
import ar.edu.utn.frc.club.observaciones.factibilidad.Veredicto;
import jakarta.persistence.LockModeType;

/**
 * R19 contra PostgreSQL real (0028-noches-r19-r20.md, puntos 3 a 7, y Anexo C.7 y C.9). El clima y ms-equipamiento son
 * mocks: los tests no dependen del clima real ni de la hora (reglas del equipo, regla 8). Lo que se compara se relee con flush y
 * clear.
 */
@DataJpaTest
@Import({ PostgresDePrueba.class, NochePublicaServiceImpl.class, AvisoServiceImpl.class,
        NochePublicaServiceClimaTest.Configuracion.class })
class NochePublicaServiceClimaTest {

    private static final Instant AHORA = Instant.parse("2026-11-20T12:00:00Z");
    private static final long UNA_HORA = 3600;
    private static final long VEINTICUATRO_HORAS = 24 * UNA_HORA;
    private static final double VIENTO = 20.0;
    private static final FranjaHoraria PROXIMA = empiezaEn(12 * UNA_HORA);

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
    private NochePublicaRepository noches;

    @Autowired
    private InscripcionRepository inscripciones;

    @Autowired
    private TestEntityManager em;

    private static FranjaHoraria empiezaEn(long segundos) {
        return new FranjaHoraria(AHORA.plusSeconds(segundos), AHORA.plusSeconds(segundos + 3 * UNA_HORA));
    }

    private static EquipoAsignado equipo(long id) {
        return new EquipoAsignado(id, "instructor-" + id, "Instructor " + id);
    }

    private Long noche(EstadoNoche estado, FranjaHoraria franja, Long... equipos) {
        List<EquipoAsignado> asignados = Arrays.stream(equipos).map(NochePublicaServiceClimaTest::equipo).toList();
        return noches.saveAndFlush(NochesDePrueba.enEstado(estado, franja, asignados, 8)).getId();
    }

    private void elEquipoEsta(Long id, EstadoEquipo estado, double viento) {
        when(equipamiento.obtenerEquipo(id)).thenReturn(NochesDePrueba.equipo(id, estado, viento));
    }

    private void elEquipoFunciona(Long id) {
        elEquipoEsta(id, EstadoEquipo.OPERATIVO, VIENTO);
    }

    private static ResultadoEvaluacion resultado(Veredicto veredicto, Advertencia... advertencias) {
        return new ResultadoEvaluacion(veredicto, null, null, null, List.of(advertencias), false, true, AHORA);
    }

    private void elClimaDa(Veredicto veredicto, Advertencia... advertencias) {
        when(evaluador.evaluarClima(any())).thenReturn(resultado(veredicto, advertencias));
    }

    private NochePublica releida(Long id) {
        em.flush();
        em.clear();
        return noches.findById(id).orElseThrow();
    }

    private Inscripcion inscripcion(Long id) {
        em.flush();
        em.clear();
        return inscripciones.findById(id).orElseThrow();
    }

    private Long guardada(Inscripcion inscripcion) {
        return inscripciones.saveAndFlush(inscripcion).getId();
    }

    private void pasada() {
        servicio.evaluarNochesProximas();
        em.flush();
        em.clear();
    }

    // Ventana (0028-noches-r19-r20.md, punto 5, y Anexo C.9)

    /** A 24 h exactas, y hasta un segundo antes del inicio. */
    @ParameterizedTest
    @ValueSource(longs = { VEINTICUATRO_HORAS, UNA_HORA, 1 })
    void dentroDeLaVentanaSeEvalua(long segundosAlInicio) {
        Long id = noche(EstadoNoche.PROGRAMADA, empiezaEn(segundosAlInicio), 1L);
        elEquipoFunciona(1L);
        elClimaDa(Veredicto.FACTIBLE);

        pasada();

        assertThat(releida(id).isClimaEvaluado()).isTrue();
        verify(evaluador, times(1)).evaluarClima(any());
    }

    /** A 24 h y 1 s, a 25 h, a la hora exacta del inicio y una noche en curso. */
    @ParameterizedTest
    @ValueSource(longs = { VEINTICUATRO_HORAS + 1, 25 * UNA_HORA, 0, -UNA_HORA })
    void fueraDeLaVentanaNoSeEvalua(long segundosAlInicio) {
        Long id = noche(EstadoNoche.PROGRAMADA, empiezaEn(segundosAlInicio), 1L);
        elEquipoFunciona(1L);

        pasada();

        assertThat(releida(id).isClimaEvaluado()).isFalse();
        verify(evaluador, never()).evaluarClima(any());
    }

    @ParameterizedTest
    @EnumSource(value = EstadoNoche.class, names = { "CHARLA", "FINALIZADA" })
    void unaNocheQueNoEstaProgramadaNoSeEvalua(EstadoNoche estado) {
        noche(estado, PROXIMA, 1L);

        pasada();

        verify(evaluador, never()).evaluarClima(any());
    }

    // Veredictos (0028-noches-r19-r20.md, punto 6)

    /** R11: la humedad solo genera la advertencia, así que RIESGO_ROCIO cumple. */
    @ParameterizedTest
    @ValueSource(booleans = { false, true })
    void siCumpleQuedaEvaluadaSigueProgramadaYNoAvisa(boolean conRiesgoDeRocio) {
        Long id = noche(EstadoNoche.PROGRAMADA, PROXIMA, 1L);
        guardada(Inscripcion.confirmada(id, "una", 1));
        elEquipoFunciona(1L);
        if (conRiesgoDeRocio) {
            elClimaDa(Veredicto.FACTIBLE, Advertencia.RIESGO_ROCIO);
        } else {
            elClimaDa(Veredicto.FACTIBLE);
        }

        pasada();

        NochePublica leida = releida(id);
        assertThat(leida.getEstado()).isEqualTo(EstadoNoche.PROGRAMADA);
        assertThat(leida.isClimaEvaluado()).isTrue();
        verify(avisos, never()).avisarVisitante(any(), any());
    }

    /** R19 y Anexo C.7: pasa a CHARLA y queda marcada. Las inscripciones y la lista de espera quedan como estaban. */
    @Test
    void siNoCumplePasaACharlaQuedaEvaluadaYAvisaALasInscriptas() {
        Long id = noche(EstadoNoche.PROGRAMADA, PROXIMA, 1L, 2L);
        Long confirmada = guardada(Inscripcion.confirmada(id, "una", 1));
        Long enEspera = guardada(Inscripcion.enEspera(id, "dos", 2));
        Inscripcion unaCancelada = Inscripcion.confirmada(id, "tres", 3);
        unaCancelada.cancelar();
        Long cancelada = guardada(unaCancelada);
        elEquipoFunciona(1L);
        elEquipoFunciona(2L);
        elClimaDa(Veredicto.NO_FACTIBLE);

        pasada();

        NochePublica leida = releida(id);
        assertThat(leida.getEstado()).isEqualTo(EstadoNoche.CHARLA);
        assertThat(leida.isClimaEvaluado()).isTrue();
        assertThat(leida.getCupo()).isEqualTo(16);
        assertThat(inscripcion(confirmada).getEstado()).isEqualTo(EstadoInscripcion.CONFIRMADA);
        assertThat(inscripcion(confirmada).getUltimoAviso().mensaje()).isEqualTo(NochePublicaServiceImpl.AVISO_CLIMA_DESFAVORABLE);
        assertThat(inscripcion(enEspera).getEstado()).isEqualTo(EstadoInscripcion.EN_ESPERA);
        assertThat(inscripcion(enEspera).getUltimoAviso().mensaje()).isEqualTo(NochePublicaServiceImpl.AVISO_CLIMA_DESFAVORABLE);
        assertThat(inscripcion(cancelada).getUltimoAviso()).isNull();
    }

    /** Dominio §8 y Anexo C.7: nunca pasa a CHARLA por falta de datos, se avisa una sola vez y se reintenta en cada pasada. */
    @ParameterizedTest
    @EnumSource(value = Veredicto.class, names = { "CLIMA_SIN_VERIFICAR", "CLIMA_FUERA_DE_ALCANCE" })
    void sinDatosSigueProgramadaSinMarcarYAvisaUnaSolaVez(Veredicto veredicto) {
        Long id = noche(EstadoNoche.PROGRAMADA, PROXIMA, 1L);
        Long confirmada = guardada(Inscripcion.confirmada(id, "una", 1));
        Long enEspera = guardada(Inscripcion.enEspera(id, "dos", 2));
        elEquipoFunciona(1L);
        elClimaDa(veredicto);

        pasada();
        pasada();

        NochePublica leida = releida(id);
        assertThat(leida.getEstado()).isEqualTo(EstadoNoche.PROGRAMADA);
        assertThat(leida.isClimaEvaluado()).isFalse();
        assertThat(leida.isAvisoClimaNoConfirmado()).isTrue();
        assertThat(inscripcion(confirmada).getUltimoAviso().mensaje()).isEqualTo(NochePublicaServiceImpl.AVISO_CLIMA_NO_CONFIRMADO);
        assertThat(inscripcion(enEspera).getUltimoAviso().mensaje()).isEqualTo(NochePublicaServiceImpl.AVISO_CLIMA_NO_CONFIRMADO);
        verify(evaluador, times(2)).evaluarClima(any());
        verify(avisos, times(2)).avisarVisitante(any(), eq(NochePublicaServiceImpl.AVISO_CLIMA_NO_CONFIRMADO));
    }

    @Test
    void sinDatosYDespuesCumpleQuedaEvaluadaSinOtroAviso() {
        Long id = noche(EstadoNoche.PROGRAMADA, PROXIMA, 1L);
        guardada(Inscripcion.confirmada(id, "una", 1));
        elEquipoFunciona(1L);
        elClimaDa(Veredicto.CLIMA_SIN_VERIFICAR);
        pasada();
        elClimaDa(Veredicto.FACTIBLE);

        pasada();

        assertThat(releida(id).isClimaEvaluado()).isTrue();
        verify(avisos, times(1)).avisarVisitante(any(), any());
    }

    @Test
    void unaNocheYaEvaluadaNoVuelveAConsultarElClima() {
        noche(EstadoNoche.PROGRAMADA, PROXIMA, 1L);
        elEquipoFunciona(1L);
        elClimaDa(Veredicto.FACTIBLE);

        pasada();
        pasada();

        verify(evaluador, times(1)).evaluarClima(any());
    }

    // Qué se le pide al evaluador

    /** R19: desde el sitio por defecto (Anexo A.5), sin objeto y con el umbral más bajo. */
    @Test
    void evaluaConElSitioPorDefectoSinObjetoYConElVientoMasBajo() {
        noche(EstadoNoche.PROGRAMADA, PROXIMA, 1L, 2L, 3L);
        elEquipoEsta(1L, EstadoEquipo.OPERATIVO, 30.0);
        elEquipoEsta(2L, EstadoEquipo.OPERATIVO, 20.0);
        elEquipoEsta(3L, EstadoEquipo.OPERATIVO, 25.0);
        elClimaDa(Veredicto.FACTIBLE);

        pasada();

        ArgumentCaptor<ContextoEvaluacion> contexto = ArgumentCaptor.forClass(ContextoEvaluacion.class);
        verify(evaluador).evaluarClima(contexto.capture());
        assertThat(contexto.getValue()).isEqualTo(new ContextoEvaluacion(null, 1L, PROXIMA, 20.0));
    }

    // Con la revisión de equipos (0028-noches-r19-r20.md, puntos 3 y 4)

    @Test
    void siR20QuitaElEquipoDeVientoMasBajoUsaElQueQueda() {
        noche(EstadoNoche.PROGRAMADA, PROXIMA, 1L, 2L);
        elEquipoEsta(1L, EstadoEquipo.OPERATIVO, 30.0);
        elEquipoEsta(2L, EstadoEquipo.FUERA_DE_SERVICIO, 20.0);
        elClimaDa(Veredicto.FACTIBLE);

        pasada();

        ArgumentCaptor<ContextoEvaluacion> contexto = ArgumentCaptor.forClass(ContextoEvaluacion.class);
        verify(evaluador).evaluarClima(contexto.capture());
        assertThat(contexto.getValue().umbralVientoKmh()).isEqualTo(30.0);
    }

    @Test
    void siSeRompeElUltimoEquipoNoSeConsultaElClima() {
        Long id = noche(EstadoNoche.PROGRAMADA, PROXIMA, 1L);
        elEquipoEsta(1L, EstadoEquipo.FUERA_DE_SERVICIO, VIENTO);

        pasada();

        assertThat(releida(id).getEstado()).isEqualTo(EstadoNoche.CHARLA);
        assertThat(releida(id).isClimaEvaluado()).isFalse();
        verify(evaluador, never()).evaluarClima(any());
    }

    @Test
    void siUnEquipoNoRespondeEsaNocheNoSeEvaluaYLaOtraSi() {
        Long sinDato = noche(EstadoNoche.PROGRAMADA, PROXIMA, 1L, 2L);
        Long conDato = noche(EstadoNoche.PROGRAMADA, empiezaEn(13 * UNA_HORA), 3L);
        guardada(Inscripcion.confirmada(sinDato, "una", 1));
        when(equipamiento.obtenerEquipo(1L)).thenThrow(new ServicioNoDisponibleException("ms-equipamiento no está disponible", null));
        elEquipoFunciona(2L);
        elEquipoFunciona(3L);
        elClimaDa(Veredicto.NO_FACTIBLE);

        pasada();

        NochePublica leida = releida(sinDato);
        assertThat(leida.getEstado()).isEqualTo(EstadoNoche.PROGRAMADA);
        assertThat(leida.isClimaEvaluado()).isFalse();
        assertThat(leida.isAvisoClimaNoConfirmado()).isFalse();
        assertThat(releida(conDato).getEstado()).isEqualTo(EstadoNoche.CHARLA);
        verify(evaluador, times(1)).evaluarClima(any());
    }

    // Bloqueo (0026-noches-inscripciones.md, punto 2)

    @Test
    void aplicarR19TomaElBloqueoDeLaNoche() {
        Long id = noche(EstadoNoche.PROGRAMADA, PROXIMA, 1L);
        elEquipoFunciona(1L);
        elClimaDa(Veredicto.FACTIBLE);
        em.clear();

        servicio.evaluarNochesProximas();

        NochePublica cargada = em.find(NochePublica.class, id);
        assertThat(em.getEntityManager().getLockMode(cargada)).isEqualTo(LockModeType.PESSIMISTIC_WRITE);
    }
}
