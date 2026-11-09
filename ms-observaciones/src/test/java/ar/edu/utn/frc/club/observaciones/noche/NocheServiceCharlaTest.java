package ar.edu.utn.frc.club.observaciones.noche;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import ar.edu.utn.frc.club.commons.error.ConflictoException;
import ar.edu.utn.frc.club.commons.error.RecursoNoEncontradoException;
import ar.edu.utn.frc.club.commons.error.ReglaNegocioException;
import ar.edu.utn.frc.club.commons.tiempo.FranjaHoraria;
import ar.edu.utn.frc.club.observaciones.aviso.AvisoService;
import ar.edu.utn.frc.club.observaciones.cliente.equipamiento.EquipamientoClient;
import ar.edu.utn.frc.club.observaciones.noche.dto.NocheDTO;
import ar.edu.utn.frc.club.observaciones.reserva.ReservaConsultas;

/** Pasar una noche a CHARLA a mano (proceso D, paso 4; decisión 0024, puntos 6 y 7), con el reloj fijo en cada caso. */
@ExtendWith(MockitoExtension.class)
class NocheServiceCharlaTest {

    private static final Long ID = 7L;
    private static final Instant INICIO = Instant.parse("2026-11-23T00:00:00Z");
    private static final Instant ANTES = INICIO.minus(Duration.ofHours(5));
    private static final Instant DESPUES = INICIO.plus(Duration.ofMinutes(1));
    private static final FranjaHoraria FRANJA = new FranjaHoraria(INICIO, INICIO.plus(Duration.ofHours(3)));
    private static final String AVISO = "La noche pasó a charla en el salón";

    @Mock
    private NochePublicaRepository repositorio;

    @Mock
    private InscripcionRepository inscripciones;

    @Mock
    private AvisoService avisos;

    @Mock
    private EquipamientoClient equipamiento;

    @Mock
    private ReservaConsultas reservas;

    @Mock
    private NocheConsultas noches;

    private NocheService servicioA(Instant ahora) {
        return new NocheService(repositorio, inscripciones, avisos, equipamiento, reservas, noches, new NochesProperties(48, 8, 24),
                Clock.fixed(ahora, ZoneOffset.UTC));
    }

    private NochePublica guardada(EstadoNoche estado) {
        NochePublica noche = NochesDePrueba.enEstado(estado, FRANJA,
                List.of(new EquipoAsignado(1L, "instructor-1", "Instructor Uno")), 8);
        when(repositorio.buscarBloqueada(ID)).thenReturn(Optional.of(noche));
        return noche;
    }

    private void esNocheIniciada(NochePublica noche, Instant ahora) {
        assertThatThrownBy(() -> servicioA(ahora).pasarACharla(ID))
                .isInstanceOfSatisfying(ReglaNegocioException.class, e -> {
                    assertThat(e.getRegla()).isEqualTo("R18");
                    assertThat(e.getCodigo()).isEqualTo("R18_NOCHE_INICIADA");
                });
        assertThat(noche.getEstado()).isEqualTo(EstadoNoche.PROGRAMADA);
    }

    private void esTransicionInvalida(Instant ahora) {
        assertThatThrownBy(() -> servicioA(ahora).pasarACharla(ID))
                .isInstanceOf(ConflictoException.class)
                .extracting("codigo").isEqualTo("TRANSICION_INVALIDA");
    }

    @Test
    void unMinutoAntesDelInicioPasaACharla() {
        NochePublica noche = guardada(EstadoNoche.PROGRAMADA);

        NocheDTO resultado = servicioA(INICIO.minus(Duration.ofMinutes(1))).pasarACharla(ID);

        assertThat(noche.getEstado()).isEqualTo(EstadoNoche.CHARLA);
        assertThat(resultado.estado()).isEqualTo(EstadoNoche.CHARLA);
    }

    /** R18: "antes de que empiece". A la hora exacta ya empezó. */
    @Test
    void justoAlInicioEs422() {
        esNocheIniciada(guardada(EstadoNoche.PROGRAMADA), INICIO);
    }

    @Test
    void despuesDelInicioEs422() {
        esNocheIniciada(guardada(EstadoNoche.PROGRAMADA), DESPUES);
    }

    @Test
    void unaNocheEnCharlaAntesDelInicioEs409() {
        guardada(EstadoNoche.CHARLA);

        esTransicionInvalida(ANTES);
    }

    /** Decisión 0024, punto 7: el estado va antes que la hora. Con la hora primero, estos casos darían 422. */
    @ParameterizedTest
    @EnumSource(value = EstadoNoche.class, names = { "CHARLA", "FINALIZADA" })
    void unaNocheNoProgramadaYaEmpezadaEs409(EstadoNoche estado) {
        guardada(estado);

        esTransicionInvalida(DESPUES);
    }

    @Test
    void unaNocheInexistenteEs404() {
        when(repositorio.buscarBloqueada(ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> servicioA(ANTES).pasarACharla(ID))
                .isInstanceOf(RecursoNoEncontradoException.class)
                .extracting("codigo").isEqualTo("NOCHE_NO_ENCONTRADA");
    }

    // Aviso a los inscriptos (decisión 0026, punto 9)

    @Test
    void avisaAConfirmadasYEnEsperaPeroNoACanceladas() {
        guardada(EstadoNoche.PROGRAMADA);
        Inscripcion confirmada = Inscripcion.confirmada(ID, "una", 1);
        Inscripcion enEspera = Inscripcion.enEspera(ID, "dos", 2);
        Inscripcion cancelada = Inscripcion.confirmada(ID, "tres", 3);
        cancelada.cancelar();
        when(inscripciones.findByNocheIdOrderByOrdenAsc(ID)).thenReturn(List.of(confirmada, enEspera, cancelada));

        servicioA(ANTES).pasarACharla(ID);

        verify(avisos).avisarVisitante(confirmada, AVISO);
        verify(avisos).avisarVisitante(enEspera, AVISO);
        verify(avisos, never()).avisarVisitante(cancelada, AVISO);
    }

    /**
     * Con la lista vacía, avisar antes de los controles pasaría desapercibido. Es lenient porque el código correcto
     * corta antes de leerla: el dato solo se usa si alguien avisa antes de tiempo.
     */
    private void hayUnaInscripcionParaAvisar() {
        lenient().when(inscripciones.findByNocheIdOrderByOrdenAsc(ID)).thenReturn(List.of(Inscripcion.confirmada(ID, "una", 1)));
    }

    @Test
    void siYaEmpezoNoAvisaANadie() {
        hayUnaInscripcionParaAvisar();

        esNocheIniciada(guardada(EstadoNoche.PROGRAMADA), INICIO);

        verifyNoInteractions(avisos);
    }

    @Test
    void siNoEstaProgramadaNoAvisaANadie() {
        hayUnaInscripcionParaAvisar();
        guardada(EstadoNoche.CHARLA);

        esTransicionInvalida(ANTES);

        verifyNoInteractions(avisos);
    }
}
