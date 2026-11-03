package ar.edu.utn.frc.club.observaciones.reasignacion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.NoSuchBeanDefinitionException;

import ar.edu.utn.frc.club.commons.error.RecursoNoEncontradoException;
import ar.edu.utn.frc.club.commons.error.ServicioNoDisponibleException;
import ar.edu.utn.frc.club.commons.tiempo.FranjaHoraria;
import ar.edu.utn.frc.club.observaciones.catalogo.CatalogoService;
import ar.edu.utn.frc.club.observaciones.catalogo.CategoriaObservacion;
import ar.edu.utn.frc.club.observaciones.catalogo.ObjetoCeleste;
import ar.edu.utn.frc.club.observaciones.cliente.equipamiento.Aptitud;
import ar.edu.utn.frc.club.observaciones.cliente.equipamiento.EquipamientoClient;
import ar.edu.utn.frc.club.observaciones.cliente.equipamiento.Equipo;
import ar.edu.utn.frc.club.observaciones.cliente.equipamiento.EstadoEquipo;
import ar.edu.utn.frc.club.observaciones.cliente.equipamiento.TipoEquipo;
import ar.edu.utn.frc.club.observaciones.cliente.socios.CategoriaSocio;
import ar.edu.utn.frc.club.observaciones.cliente.socios.Elegibilidad;
import ar.edu.utn.frc.club.observaciones.cliente.socios.FakeSociosClient;
import ar.edu.utn.frc.club.observaciones.cliente.socios.SocioNoEncontradoException;
import ar.edu.utn.frc.club.observaciones.cliente.socios.SociosClient;
import ar.edu.utn.frc.club.observaciones.cliente.socios.TipoHabilitacion;
import ar.edu.utn.frc.club.observaciones.noche.NocheConsultas;
import ar.edu.utn.frc.club.observaciones.reserva.Reserva;
import ar.edu.utn.frc.club.observaciones.reserva.ReservaConsultas;

/**
 * La elección del Anexo C.4 con mocks: FakeNocheConsultas siempre dice que el equipo está libre, y
 * FakeEquipamientoClient nunca tiene un equipo roto, así que los fakes no permiten estos casos. Qué hace la reserva con
 * el resultado, o si una consulta falla, se prueba en la tarea del servicio.
 */
@ExtendWith(MockitoExtension.class)
class SelectorEquivalenteTest {

    private static final Long RESERVA = 42L;
    private static final Long OBJETO = 6L;
    private static final String SOCIO = "22222222-2222-2222-2222-222222222222";
    private static final FranjaHoraria TURNO =
            new FranjaHoraria(Instant.parse("2026-11-15T02:00:00Z"), Instant.parse("2026-11-15T04:00:00Z"));

    // Los equipos de la sección 2.8 del plan que devuelve buscarOperativos con el Dobson A (3) roto
    private static final Equipo PRINCIPAL = equipo(1L, Aptitud.AMBAS, TipoHabilitacion.AVANZADA);
    private static final Equipo DOBSON_A = equipo(3L, Aptitud.CIELO_PROFUNDO, TipoHabilitacion.BASICA);
    private static final Equipo DOBSON_B = equipo(4L, Aptitud.CIELO_PROFUNDO, TipoHabilitacion.BASICA);

    @Mock
    private EquipamientoClient equipamiento;
    @Mock
    private SociosClient socios;
    @Mock
    private NocheConsultas noches;
    @Mock
    private ReservaConsultas reservas;
    @Mock
    private CatalogoService catalogo;

    private Reserva reserva;
    private SelectorEquivalente selector;

    private static Equipo equipo(Long id, Aptitud aptitud, TipoHabilitacion habilitacion) {
        return new Equipo(id, "Equipo " + id, TipoEquipo.TELESCOPIO, EstadoEquipo.OPERATIVO, aptitud, habilitacion, 20.0, 0.0, 40.0);
    }

    /** habilitado es lo único que mira C.4; lo demás, como un socio común. */
    private static Elegibilidad elegibilidad(boolean habilitado) {
        return new Elegibilidad(SOCIO, true, true, null, habilitado, CategoriaSocio.PLENO, 2);
    }

    /** Un mock, porque Reserva no tiene setter de id, y C.4 lo necesita para no contar a la reserva misma. */
    private static Reserva reservaDe(String socioId) {
        Reserva reserva = mock(Reserva.class);
        lenient().when(reserva.getId()).thenReturn(RESERVA);
        lenient().when(reserva.getObjetoId()).thenReturn(OBJETO);
        lenient().when(reserva.getSocioId()).thenReturn(socioId);
        lenient().when(reserva.getFranja()).thenReturn(TURNO);
        return reserva;
    }

    @BeforeEach
    void crearSelector() {
        reserva = reservaDe(SOCIO);
        selector = new SelectorEquivalente(equipamiento, socios, noches, reservas, catalogo);
    }

    private void elObjetoEs(CategoriaObservacion categoria) {
        ObjetoCeleste objeto = mock(ObjetoCeleste.class);
        when(objeto.getCategoria()).thenReturn(categoria);
        when(catalogo.buscarObjeto(OBJETO)).thenReturn(objeto);
    }

    private void losCandidatosSon(Equipo... candidatos) {
        elObjetoEs(CategoriaObservacion.CIELO_PROFUNDO);
        when(equipamiento.buscarOperativos(TipoEquipo.TELESCOPIO, Aptitud.CIELO_PROFUNDO)).thenReturn(List.of(candidatos));
    }

    private void elSocioPuedeUsar(Equipo equipo) {
        when(socios.consultarElegibilidad(SOCIO, equipo.habilitacionRequerida())).thenReturn(elegibilidad(true));
    }

    private Optional<Equipo> elegir() {
        return selector.elegir(reserva, TipoEquipo.TELESCOPIO);
    }

    // --- Qué candidatos se piden ------------------------------------------------------------------

    @Test
    void pideElTipoOriginalYLaAptitudDelObjeto() {
        elObjetoEs(CategoriaObservacion.BRILLANTE);
        when(equipamiento.buscarOperativos(TipoEquipo.CAMARA, Aptitud.PLANETARIA)).thenReturn(List.of());

        assertThat(selector.elegir(reserva, TipoEquipo.CAMARA)).isEmpty();

        verify(equipamiento).buscarOperativos(TipoEquipo.CAMARA, Aptitud.PLANETARIA);
    }

    // --- Quién gana -------------------------------------------------------------------------------

    /** El de menor id, sin consultar a los demás. */
    @Test
    void ganaElPrimeroQueSirve() {
        losCandidatosSon(DOBSON_A, DOBSON_B);
        elSocioPuedeUsar(DOBSON_A);

        assertThat(elegir()).contains(DOBSON_A);

        verify(reservas, never()).equipoTieneReservaActiva(DOBSON_B.id(), TURNO, RESERVA);
        verify(noches, never()).equipoComprometido(DOBSON_B.id(), TURNO);
    }

    /** Si no se excluyera a sí misma, una reserva chocaría con ella misma sobre el equipo original. */
    @Test
    void noCuentaALaReservaMismaAlMirarSiElEquipoEstaLibre() {
        losCandidatosSon(DOBSON_A);
        elSocioPuedeUsar(DOBSON_A);

        assertThat(elegir()).contains(DOBSON_A);

        verify(reservas).equipoTieneReservaActiva(DOBSON_A.id(), TURNO, RESERVA);
    }

    /** R4: un socio suspendido conserva sus reservas, y C.4 mira solo la habilitación. */
    @Test
    void unSocioSuspendidoPeroHabilitadoSeReasignaIgual() {
        losCandidatosSon(DOBSON_B);
        when(socios.consultarElegibilidad(SOCIO, TipoHabilitacion.BASICA)).thenReturn(new Elegibilidad(SOCIO, true, false,
                Instant.parse("2026-12-15T02:00:00Z"), true, CategoriaSocio.PLENO, 2));

        assertThat(elegir()).contains(DOBSON_B);
    }

    // --- Qué candidatos se descartan --------------------------------------------------------------

    @Test
    void siElCandidatoTieneOtraReservaSeDescartaSinConsultarNadaMas() {
        losCandidatosSon(DOBSON_A, DOBSON_B);
        when(reservas.equipoTieneReservaActiva(DOBSON_A.id(), TURNO, RESERVA)).thenReturn(true);
        elSocioPuedeUsar(DOBSON_B);

        assertThat(elegir()).contains(DOBSON_B);

        verify(noches, never()).equipoComprometido(DOBSON_A.id(), TURNO);
    }

    /** El caso que el fake no permite: FakeNocheConsultas responde siempre false. */
    @Test
    void siElEquivalenteEstaComprometidoEnUnaNocheSeDescarta() {
        losCandidatosSon(DOBSON_A, DOBSON_B);
        when(noches.equipoComprometido(DOBSON_A.id(), TURNO)).thenReturn(true);
        elSocioPuedeUsar(DOBSON_B);

        assertThat(elegir()).contains(DOBSON_B);
    }

    @Test
    void siElUnicoEquivalenteEstaEnUnaNocheNoHayNingunoYNoSeConsultaAlSocio() {
        losCandidatosSon(DOBSON_A);
        when(noches.equipoComprometido(DOBSON_A.id(), TURNO)).thenReturn(true);

        assertThat(elegir()).isEmpty();

        verifyNoInteractions(socios);
    }

    @Test
    void siElSocioNoTieneLaHabilitacionDelCandidatoSigueConElSiguiente() {
        losCandidatosSon(PRINCIPAL, DOBSON_B);
        when(socios.consultarElegibilidad(SOCIO, TipoHabilitacion.AVANZADA)).thenReturn(elegibilidad(false));
        when(socios.consultarElegibilidad(SOCIO, TipoHabilitacion.BASICA)).thenReturn(elegibilidad(true));

        assertThat(elegir()).contains(DOBSON_B);
    }

    @Test
    void sinCandidatosNoHayNinguno() {
        losCandidatosSon();

        assertThat(elegir()).isEmpty();
    }

    @Test
    void siNingunoSirveNoHayNinguno() {
        losCandidatosSon(PRINCIPAL, DOBSON_A, DOBSON_B);
        when(socios.consultarElegibilidad(SOCIO, TipoHabilitacion.AVANZADA)).thenReturn(elegibilidad(false));
        // lenient: se consulta por cada candidato, y solo estos dos responden true
        lenient().when(reservas.equipoTieneReservaActiva(DOBSON_A.id(), TURNO, RESERVA)).thenReturn(true);
        lenient().when(noches.equipoComprometido(DOBSON_B.id(), TURNO)).thenReturn(true);

        assertThat(elegir()).isEmpty();
    }

    /** C.4: primero lo local, y ms-socios recién con un candidato libre. */
    @Test
    void consultaReservasNochesYRecienDespuesAlSocio() {
        losCandidatosSon(DOBSON_A);
        elSocioPuedeUsar(DOBSON_A);

        elegir();

        InOrder orden = inOrder(reservas, noches, socios);
        orden.verify(reservas).equipoTieneReservaActiva(DOBSON_A.id(), TURNO, RESERVA);
        orden.verify(noches).equipoComprometido(DOBSON_A.id(), TURNO);
        orden.verify(socios).consultarElegibilidad(SOCIO, TipoHabilitacion.BASICA);
    }

    // --- Los ejemplos de C.4, con los socios reales de la sección 2.8 -------------------------------

    private SelectorEquivalente conLosSociosDelPlan() {
        return new SelectorEquivalente(equipamiento, new FakeSociosClient(Clock.fixed(TURNO.inicio(), ZoneOffset.UTC)),
                noches, reservas, catalogo);
    }

    /** socio.pleno tiene BASICA: el principal pide AVANZADA, y pasa al Dobson B. */
    @Test
    void unaReservaDeM42DeSocioPlenoPasaAlDobsonB() {
        losCandidatosSon(PRINCIPAL, DOBSON_B);

        assertThat(conLosSociosDelPlan().elegir(reservaDe(SOCIO), TipoEquipo.TELESCOPIO)).contains(DOBSON_B);
    }

    @Test
    void unaReservaDeM42DeSocioInvestigadorPasaAlTelescopioPrincipal() {
        losCandidatosSon(PRINCIPAL, DOBSON_B);
        Reserva deInvestigador = reservaDe("33333333-3333-3333-3333-333333333333");

        assertThat(conLosSociosDelPlan().elegir(deInvestigador, TipoEquipo.TELESCOPIO)).contains(PRINCIPAL);
    }

    // --- Si una consulta falla, no se decide nada (punto 4) -----------------------------------------

    /** No sigue con el candidato 2: elegirlo rompería "el de menor id", y no se sabe si el 1 servía. */
    @Test
    void siMsSociosNoRespondeLaFallaSaleSinProbarElSiguiente() {
        losCandidatosSon(DOBSON_A, DOBSON_B);
        when(socios.consultarElegibilidad(any(), any()))
                .thenThrow(new ServicioNoDisponibleException("ms-socios no está disponible", null));

        assertThatThrownBy(this::elegir).isInstanceOf(ServicioNoDisponibleException.class);

        verify(reservas, never()).equipoTieneReservaActiva(DOBSON_B.id(), TURNO, RESERVA);
    }

    @Test
    void siFaltaElBeanDeSociosLaFallaSale() {
        losCandidatosSon(DOBSON_A);
        when(socios.consultarElegibilidad(any(), any())).thenThrow(new NoSuchBeanDefinitionException(SociosClient.class));

        assertThatThrownBy(this::elegir).isInstanceOf(NoSuchBeanDefinitionException.class);
    }

    @Test
    void siElSocioNoExisteLaFallaSaleSinTraducir() {
        losCandidatosSon(DOBSON_A);
        when(socios.consultarElegibilidad(any(), any())).thenThrow(new SocioNoEncontradoException(SOCIO));

        assertThatThrownBy(this::elegir).isInstanceOf(SocioNoEncontradoException.class);
    }

    @Test
    void siFaltaElBeanDeNochesLaFallaSaleSinConsultarAlSocio() {
        losCandidatosSon(DOBSON_A);
        when(noches.equipoComprometido(any(), any())).thenThrow(new NoSuchBeanDefinitionException(NocheConsultas.class));

        assertThatThrownBy(this::elegir).isInstanceOf(NoSuchBeanDefinitionException.class);

        verifyNoInteractions(socios);
    }

    @Test
    void siMsEquipamientoNoRespondeLaFallaSale() {
        elObjetoEs(CategoriaObservacion.CIELO_PROFUNDO);
        when(equipamiento.buscarOperativos(any(), any()))
                .thenThrow(new ServicioNoDisponibleException("ms-equipamiento no está disponible", null));

        assertThatThrownBy(this::elegir).isInstanceOf(ServicioNoDisponibleException.class);
    }

    @Test
    void siElObjetoNoExisteLaFallaSale() {
        when(catalogo.buscarObjeto(OBJETO)).thenThrow(new RecursoNoEncontradoException("OBJETO_NO_ENCONTRADO", "No existe"));

        assertThatThrownBy(this::elegir).isInstanceOf(RecursoNoEncontradoException.class);

        verifyNoInteractions(equipamiento);
    }
}
