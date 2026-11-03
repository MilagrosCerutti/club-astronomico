package ar.edu.utn.frc.club.observaciones.reserva;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import ar.edu.utn.frc.club.commons.error.ClubException;
import ar.edu.utn.frc.club.commons.error.ConflictoException;
import ar.edu.utn.frc.club.commons.error.ProhibidoException;
import ar.edu.utn.frc.club.commons.error.RecursoNoEncontradoException;
import ar.edu.utn.frc.club.commons.error.ReglaNegocioException;
import ar.edu.utn.frc.club.commons.error.ServicioNoDisponibleException;
import ar.edu.utn.frc.club.commons.tiempo.FranjaHoraria;
import ar.edu.utn.frc.club.observaciones.aviso.Aviso;
import ar.edu.utn.frc.club.observaciones.aviso.AvisoService;
import ar.edu.utn.frc.club.observaciones.aviso.AvisoServiceImpl;
import ar.edu.utn.frc.club.observaciones.catalogo.CatalogoService;
import ar.edu.utn.frc.club.observaciones.catalogo.CategoriaObservacion;
import ar.edu.utn.frc.club.observaciones.catalogo.FuenteObjeto;
import ar.edu.utn.frc.club.observaciones.catalogo.ObjetoCeleste;
import ar.edu.utn.frc.club.observaciones.catalogo.SitioObservacion;
import ar.edu.utn.frc.club.observaciones.cliente.equipamiento.Aptitud;
import ar.edu.utn.frc.club.observaciones.cliente.equipamiento.EquipamientoClient;
import ar.edu.utn.frc.club.observaciones.cliente.equipamiento.Equipo;
import ar.edu.utn.frc.club.observaciones.cliente.equipamiento.EstadoEquipo;
import ar.edu.utn.frc.club.observaciones.cliente.equipamiento.TipoEquipo;
import ar.edu.utn.frc.club.observaciones.cliente.socios.CategoriaSocio;
import ar.edu.utn.frc.club.observaciones.cliente.socios.Elegibilidad;
import ar.edu.utn.frc.club.observaciones.cliente.socios.SociosClient;
import ar.edu.utn.frc.club.observaciones.cliente.socios.TipoHabilitacion;
import ar.edu.utn.frc.club.observaciones.factibilidad.Advertencia;
import ar.edu.utn.frc.club.observaciones.factibilidad.EvaluadorFactibilidad;
import ar.edu.utn.frc.club.observaciones.factibilidad.ResultadoEvaluacion;
import ar.edu.utn.frc.club.observaciones.factibilidad.Veredicto;
import ar.edu.utn.frc.club.observaciones.noche.NocheConsultas;
import ar.edu.utn.frc.club.observaciones.reserva.dto.ReservaDTO;
import ar.edu.utn.frc.club.observaciones.reserva.dto.ReservaPedido;

/**
 * Anexo C.1 con Mockito: el orden 404, 403, 409, R15 y R13, que excluye a la propia reserva, y que si falla queda
 * igual. El orden completo de los controles lo prueba ReservaServiceCrearTest; acá se prueba que un rechazo de
 * cada uno no cambia nada. El rollback y el guardado reales están en ReservaServiceTransaccionTest.
 */
@ExtendWith(MockitoExtension.class)
class ReservaServiceModificarTest {

    private static final Instant AHORA = ReservasDePrueba.AHORA;
    private static final String SOCIO = ReservasDePrueba.SOCIO_PLENO;
    private static final String OTRO_SOCIO = "33333333-3333-3333-3333-333333333333";
    private static final Long ID = 42L;
    /** Jueves 12/11 a las 23:00 argentinas: su semana va del lunes 9 al lunes 16. */
    private static final FranjaHoraria FRANJA_NUEVA = new FranjaHoraria(Instant.parse("2026-11-13T02:00:00Z"),
            Instant.parse("2026-11-13T04:00:00Z"));
    private static final ReservaPedido PEDIDO =
            new ReservaPedido(4L, 7L, 1L, FRANJA_NUEVA.inicio(), FRANJA_NUEVA.fin());
    private static final Elegibilidad ELEGIBLE =
            new Elegibilidad(SOCIO, true, true, null, true, CategoriaSocio.PLENO, 2);
    private static final Equipo DOBSON_B = equipo(EstadoEquipo.OPERATIVO, Aptitud.CIELO_PROFUNDO);
    private static final ObjetoCeleste M8 = new ObjetoCeleste("M8 (Laguna)", FuenteObjeto.CATALOGO,
            CategoriaObservacion.CIELO_PROFUNDO, null, 270.9, -24.4);

    @Mock
    private ReservaRepository repositorio;
    @Mock
    private ReservaConsultas consultas;
    @Mock
    private CatalogoService catalogo;
    @Mock
    private EquipamientoClient equipamiento;
    @Mock
    private EvaluadorFactibilidad evaluador;
    @Mock
    private SociosClient socios;
    @Mock
    private NocheConsultas noches;
    @Mock
    private PlatformTransactionManager transacciones;

    private ReservaService servicio;
    private Reserva reserva;
    /** El AvisoServiceImpl real, espiado para ver en qué orden avisa. */
    private AvisoService avisos;

    /** Una reserva CONFIRMADA con datos en todo lo que no tiene que cambiar, y un pedido que pasa todos los controles. */
    @BeforeEach
    void todoEnOrden() {
        Clock reloj = Clock.fixed(AHORA, ZoneOffset.UTC);
        ReservasProperties parametros = new ReservasProperties(new ReservasProperties.Anticipacion(2, 30),
                new ReservasProperties.Turno(30, 6, 30), 1L, 3);
        avisos = spy(new AvisoServiceImpl(reloj));
        servicio = new ReservaService(repositorio, consultas, new ValidadorTurno(reloj, parametros), parametros,
                catalogo, equipamiento, evaluador, avisos, reloj, socios, noches, new TransactionTemplate(transacciones));

        reserva = ReservasDePrueba.nueva();
        reserva.confirmar(ReservasDePrueba.factible(Advertencia.RIESGO_ROCIO));
        reserva.registrarAviso(new Aviso("Aviso anterior", AHORA));
        existe(reserva);

        lenient().when(catalogo.buscarObjeto(7L)).thenReturn(M8);
        lenient().when(catalogo.buscarSitio(1L)).thenReturn(new SitioObservacion("Sitio del club", -34.6037, -58.3816, 0));
        lenient().when(equipamiento.obtenerEquipo(4L)).thenReturn(DOBSON_B);
        lenient().when(socios.consultarElegibilidad(SOCIO, TipoHabilitacion.BASICA)).thenReturn(ELEGIBLE);
        lenient().when(evaluador.evaluar(any())).thenReturn(ReservasDePrueba.factible());
        lenient().when(repositorio.save(any(Reserva.class))).thenAnswer(pedido -> pedido.getArgument(0));
    }

    private void existe(Reserva reserva) {
        lenient().when(repositorio.findById(ID)).thenReturn(Optional.of(reserva));
    }

    private static Equipo equipo(EstadoEquipo estado, Aptitud aptitud) {
        return new Equipo(4L, "Dobson 200 mm B", TipoEquipo.TELESCOPIO, estado, aptitud, TipoHabilitacion.BASICA,
                20.0, 0.0, 40.0);
    }

    /** Una reserva que empieza con esa anticipación respecto de AHORA, en el estado que se pida. */
    private static Reserva reservaQueEmpiezaEn(Duration anticipacion, EstadoReserva estado) {
        Instant inicio = AHORA.plus(anticipacion);
        return ReservasDePrueba.enEstado(estado, 3L, new FranjaHoraria(inicio, inicio.plus(Duration.ofHours(1))));
    }

    private void falla(String codigo) {
        assertThatThrownBy(() -> servicio.modificar(ID, SOCIO, PEDIDO))
                .isInstanceOfSatisfying(ClubException.class, e -> assertThat(e.getCodigo()).isEqualTo(codigo));
    }

    private void noLlamaANadaMas() {
        verifyNoInteractions(consultas, noches, catalogo, equipamiento, socios, evaluador);
    }

    /** Anexo C.1: "la reserva queda exactamente como estaba". */
    private void fallaYQuedaIgual(String codigo) {
        falla(codigo);

        assertThat(reserva.getEquipoId()).isEqualTo(3L);
        assertThat(reserva.getObjetoId()).isEqualTo(6L);
        assertThat(reserva.getSitioId()).isEqualTo(1L);
        assertThat(reserva.getFranja()).isEqualTo(ReservasDePrueba.FRANJA);
        assertThat(reserva.getEstado()).isEqualTo(EstadoReserva.CONFIRMADA);
        assertThat(reserva.getAdvertencias()).containsExactly(Advertencia.RIESGO_ROCIO);
        assertThat(reserva.getUltimaEvaluacion().veredicto()).isEqualTo(Veredicto.FACTIBLE);
        assertThat(reserva.getUltimoAviso().mensaje()).isEqualTo("Aviso anterior");
        verify(repositorio, never()).save(any());
    }

    // --- Éxito ----------------------------------------------------------------------------------

    /**
     * Decisión 0020, puntos 3 y 4: primero todas las llamadas remotas; después, en una sola transacción, el save y recién
     * ahí el aviso, sobre la entidad que devuelve el save.
     */
    @Test
    void guardaYDespuesAvisaEnUnaSolaTransaccionDespuesDeLasLlamadasRemotas() {
        servicio.modificar(ID, SOCIO, PEDIDO);

        InOrder orden = inOrder(equipamiento, socios, evaluador, transacciones, repositorio, avisos);
        orden.verify(equipamiento).obtenerEquipo(4L);
        orden.verify(socios).consultarElegibilidad(SOCIO, TipoHabilitacion.BASICA);
        orden.verify(evaluador).evaluar(any());
        orden.verify(transacciones).getTransaction(any());
        orden.verify(repositorio).save(reserva);
        orden.verify(avisos).avisarSocio(reserva, "Tu reserva quedó confirmada");
        orden.verify(transacciones).commit(any());
    }

    /** Si @Version rechaza el save, no se avisa de una modificación que no se guardó, y la transacción se deshace. */
    @Test
    void siElSaveChocaPorVersionNoAvisaYHaceRollback() {
        when(repositorio.save(any(Reserva.class))).thenThrow(new ObjectOptimisticLockingFailureException(Reserva.class, ID));

        assertThatThrownBy(() -> servicio.modificar(ID, SOCIO, PEDIDO))
                .isInstanceOf(ObjectOptimisticLockingFailureException.class);

        verify(avisos, never()).avisarSocio(any(), any());
        verify(transacciones).rollback(any());
        verify(transacciones, never()).commit(any());
    }

    @Test
    void cambiaLosDatosYSigueConfirmada() {
        ReservaDTO modificada = servicio.modificar(ID, SOCIO, PEDIDO);

        assertThat(modificada.estado()).isEqualTo(EstadoReserva.CONFIRMADA);
        assertThat(modificada.equipoId()).isEqualTo(4L);
        assertThat(modificada.objetoId()).isEqualTo(7L);
        assertThat(modificada.inicio()).isEqualTo(FRANJA_NUEVA.inicio());
        assertThat(modificada.fin()).isEqualTo(FRANJA_NUEVA.fin());
        assertThat(modificada.ultimoAviso().mensaje()).isEqualTo("Tu reserva quedó confirmada");
    }

    /** Dominio §11: fila "CONFIRMADA o CONDICIONAL → CONFIRMADA o CONDICIONAL". Las advertencias son las de ahora. */
    @Test
    void unaConfirmadaPuedeQuedarCondicional() {
        when(evaluador.evaluar(any())).thenReturn(ReservasDePrueba.cieloSinVerificar());

        ReservaDTO modificada = servicio.modificar(ID, SOCIO, PEDIDO);

        assertThat(modificada.estado()).isEqualTo(EstadoReserva.CONDICIONAL);
        assertThat(modificada.advertencias()).containsExactly(Advertencia.CIELO_SIN_VERIFICAR);
        assertThat(modificada.ultimoAviso().mensaje()).contains("condicional");
    }

    @Test
    void unaCondicionalPuedeQuedarConfirmadaYPierdeSuAdvertencia() {
        existe(ReservasDePrueba.enEstado(EstadoReserva.CONDICIONAL));

        ReservaDTO modificada = servicio.modificar(ID, SOCIO, PEDIDO);

        assertThat(modificada.estado()).isEqualTo(EstadoReserva.CONFIRMADA);
        assertThat(modificada.advertencias()).isEmpty();
    }

    /** Dominio §4: la categoría es la del momento de reservar, aunque ms-socios ahora informe otra. */
    @Test
    void noCambiaLaCategoriaNiLaFechaDeCreacion() {
        Instant creadaEn = AHORA.minus(Duration.ofDays(1));
        Reserva vieja = new Reserva(SOCIO, CategoriaSocio.PLENO, 3L, 6L, 1L, ReservasDePrueba.FRANJA, creadaEn);
        vieja.confirmar(ReservasDePrueba.factible());
        existe(vieja);
        when(socios.consultarElegibilidad(SOCIO, TipoHabilitacion.BASICA))
                .thenReturn(new Elegibilidad(SOCIO, true, true, null, true, CategoriaSocio.INVESTIGADOR, 4));

        ReservaDTO modificada = servicio.modificar(ID, SOCIO, PEDIDO);

        assertThat(modificada.categoriaSocio()).isEqualTo(CategoriaSocio.PLENO);
        assertThat(modificada.creadaEn()).isEqualTo(creadaEn);
    }

    /** Decisión 0013, punto 8: A.5 usa el mismo pedido para POST y PUT. */
    @Test
    void sinSitioPasaAlSitioPorDefectoAunqueTuvieraOtro() {
        Reserva enOtroSitio = new Reserva(SOCIO, CategoriaSocio.PLENO, 3L, 6L, 2L, ReservasDePrueba.FRANJA, AHORA);
        enOtroSitio.confirmar(ReservasDePrueba.factible());
        existe(enOtroSitio);

        ReservaDTO modificada = servicio.modificar(ID, SOCIO,
                new ReservaPedido(4L, 7L, null, FRANJA_NUEVA.inicio(), FRANJA_NUEVA.fin()));

        assertThat(modificada.sitioId()).isEqualTo(1L);
    }

    // --- Excluye la propia reserva (R17) ---------------------------------------------------------

    @Test
    void r17NoCuentaALaReservaMisma() {
        servicio.modificar(ID, SOCIO, PEDIDO);

        verify(consultas).equipoTieneReservaActiva(4L, FRANJA_NUEVA, ID);
    }

    /** Si la consulta no llevara el id, el mock devolvería 0 y el test no vería el cupo completo. */
    private void conActivasSinContarLaPropia(long activas) {
        when(repositorio.contarDeSocioEnSemana(SOCIO, ReservaConsultasImpl.ACTIVAS,
                Instant.parse("2026-11-09T03:00:00Z"), Instant.parse("2026-11-16T03:00:00Z"), ID)).thenReturn(activas);
    }

    @Test
    void r2NoCuentaALaReservaMisma() {
        conActivasSinContarLaPropia(1);

        assertThat(servicio.modificar(ID, SOCIO, PEDIDO).estado()).isEqualTo(EstadoReserva.CONFIRMADA);
    }

    // --- 404, 403 y 409 --------------------------------------------------------------------------

    @Test
    void siNoExisteEs404() {
        when(repositorio.findById(ID)).thenReturn(Optional.empty());

        falla("RESERVA_NO_ENCONTRADA");
        noLlamaANadaMas();
    }

    /** R15 y plan 2.1: una reserva ajena es 403. */
    @Test
    void siEsAjenaEs403YQuedaIgual() {
        Reserva ajena = new Reserva(OTRO_SOCIO, CategoriaSocio.INVESTIGADOR, 3L, 6L, 1L, ReservasDePrueba.FRANJA, AHORA);
        ajena.confirmar(ReservasDePrueba.factible());
        existe(ajena);

        assertThatThrownBy(() -> servicio.modificar(ID, SOCIO, PEDIDO)).isInstanceOf(ProhibidoException.class);

        assertThat(ajena.getEquipoId()).isEqualTo(3L);
        noLlamaANadaMas();
    }

    @ParameterizedTest
    @EnumSource(names = { "REACOMODO_PENDIENTE", "CANCELADA", "FINALIZADA" })
    void enOtroEstadoEs409DesdeElState(EstadoReserva estado) {
        Reserva otra = ReservasDePrueba.enEstado(estado);
        existe(otra);

        assertThatThrownBy(() -> servicio.modificar(ID, SOCIO, PEDIDO))
                .isInstanceOfSatisfying(ConflictoException.class,
                        e -> assertThat(e.getCodigo()).isEqualTo("TRANSICION_INVALIDA"));

        assertThat(otra.getEstado()).isEqualTo(estado);
        assertThat(otra.getEquipoId()).isEqualTo(3L);
        noLlamaANadaMas();
    }

    // --- R15 sobre el inicio actual --------------------------------------------------------------

    @ParameterizedTest
    @ValueSource(strings = { "PT1H59M", "PT-30M" })
    void aMenosDeDosHorasDelInicioActualEsR15(Duration anticipacion) {
        existe(reservaQueEmpiezaEn(anticipacion, EstadoReserva.CONFIRMADA));

        falla("R15_FUERA_DE_PLAZO");
        noLlamaANadaMas();
    }

    @Test
    void aDosHorasExactasDelInicioActualSePuedeModificar() {
        existe(reservaQueEmpiezaEn(Duration.ofHours(2), EstadoReserva.CONFIRMADA));

        assertThat(servicio.modificar(ID, SOCIO, PEDIDO).equipoId()).isEqualTo(4L);
    }

    // --- R13 sobre el turno nuevo ----------------------------------------------------------------

    @Test
    void conUnInicioNuevoAMenosDeDosHorasEsR13() {
        Instant inicio = AHORA.plus(Duration.ofMinutes(119));
        ReservaPedido pedido = new ReservaPedido(4L, 7L, 1L, inicio, inicio.plus(Duration.ofHours(1)));

        assertThatThrownBy(() -> servicio.modificar(ID, SOCIO, pedido))
                .isInstanceOfSatisfying(ReglaNegocioException.class,
                        e -> assertThat(e.getCodigo()).isEqualTo("R13_ANTICIPACION"));
        noLlamaANadaMas();
        assertThat(reserva.getFranja()).isEqualTo(ReservasDePrueba.FRANJA);
    }

    @Test
    void conUnaDuracionNuevaInvalidaEsR13() {
        Instant inicio = FRANJA_NUEVA.inicio();
        ReservaPedido pedido = new ReservaPedido(4L, 7L, 1L, inicio, inicio.plus(Duration.ofMinutes(45)));

        assertThatThrownBy(() -> servicio.modificar(ID, SOCIO, pedido))
                .isInstanceOfSatisfying(ReglaNegocioException.class,
                        e -> assertThat(e.getCodigo()).isEqualTo("R13_DURACION"));
        noLlamaANadaMas();
    }

    // --- Orden: el primero que falla define el error (decisión 0013, punto 3) -------------------

    @Test
    void siEsAjenaYEstaCanceladaEs403() {
        Reserva ajena = new Reserva(OTRO_SOCIO, CategoriaSocio.INVESTIGADOR, 3L, 6L, 1L, ReservasDePrueba.FRANJA, AHORA);
        ajena.cancelar(MotivoCancelacion.SOCIO);
        existe(ajena);

        assertThatThrownBy(() -> servicio.modificar(ID, SOCIO, PEDIDO)).isInstanceOf(ProhibidoException.class);
    }

    /** Una reserva que ya se usó dice cuál es el problema real, y no que está fuera de plazo. */
    @Test
    void siEstaFinalizadaYElTurnoYaPasoEs409YNoR15() {
        existe(reservaQueEmpiezaEn(Duration.ofDays(-1), EstadoReserva.FINALIZADA));

        falla("TRANSICION_INVALIDA");
    }

    @Test
    void siFallanR15YR13ElErrorEsR15() {
        existe(reservaQueEmpiezaEn(Duration.ofMinutes(119), EstadoReserva.CONFIRMADA));
        Instant inicio = AHORA.plus(Duration.ofMinutes(119));
        ReservaPedido pedido = new ReservaPedido(4L, 7L, 1L, inicio, inicio.plus(Duration.ofHours(1)));

        assertThatThrownBy(() -> servicio.modificar(ID, SOCIO, pedido))
                .isInstanceOfSatisfying(ReglaNegocioException.class,
                        e -> assertThat(e.getCodigo()).isEqualTo("R15_FUERA_DE_PLAZO"));
    }

    // --- Si falla, queda exactamente como estaba (Anexo C.1) -------------------------------------

    @Test
    void conOtraReservaEnLaFranjaQuedaIgual() {
        when(consultas.equipoTieneReservaActiva(4L, FRANJA_NUEVA, ID)).thenReturn(true);

        fallaYQuedaIgual("SOLAPAMIENTO");
    }

    @Test
    void conUnaNocheEnLaFranjaQuedaIgual() {
        when(noches.equipoComprometido(4L, FRANJA_NUEVA)).thenReturn(true);

        fallaYQuedaIgual("SOLAPAMIENTO");
    }

    @Test
    void siElObjetoNoExisteQuedaIgual() {
        when(catalogo.buscarObjeto(7L)).thenThrow(new RecursoNoEncontradoException("OBJETO_NO_ENCONTRADO", "No existe"));

        fallaYQuedaIgual("OBJETO_NO_ENCONTRADO");
    }

    @Test
    void siElSitioNoExisteQuedaIgual() {
        when(catalogo.buscarSitio(1L)).thenThrow(new RecursoNoEncontradoException("SITIO_NO_ENCONTRADO", "No existe"));

        fallaYQuedaIgual("SITIO_NO_ENCONTRADO");
    }

    @Test
    void siElEquipoNoExisteQuedaIgual() {
        when(equipamiento.obtenerEquipo(4L)).thenThrow(new RecursoNoEncontradoException("EQUIPO_NO_ENCONTRADO", "No existe"));

        fallaYQuedaIgual("EQUIPO_NO_ENCONTRADO");
    }

    @Test
    void conUnEquipoNoOperativoQuedaIgual() {
        when(equipamiento.obtenerEquipo(4L)).thenReturn(equipo(EstadoEquipo.EN_MANTENIMIENTO, Aptitud.CIELO_PROFUNDO));

        fallaYQuedaIgual("R5_EQUIPO_NO_OPERATIVO");
    }

    @Test
    void conUnEquipoNoAptoQuedaIgual() {
        when(equipamiento.obtenerEquipo(4L)).thenReturn(equipo(EstadoEquipo.OPERATIVO, Aptitud.PLANETARIA));

        fallaYQuedaIgual("R5_EQUIPO_NO_APTO");
    }

    @Test
    void conUnSocioNoHabilitadoQuedaIgual() {
        when(socios.consultarElegibilidad(SOCIO, TipoHabilitacion.BASICA))
                .thenReturn(new Elegibilidad(SOCIO, true, false, null, true, CategoriaSocio.PLENO, 2));

        fallaYQuedaIgual("R1_SOCIO_NO_HABILITADO");
    }

    @Test
    void siMsSociosNoLoConoceQuedaIgual() {
        when(socios.consultarElegibilidad(SOCIO, TipoHabilitacion.BASICA))
                .thenThrow(new RecursoNoEncontradoException("SOCIO_NO_ENCONTRADO", "No existe"));

        fallaYQuedaIgual("R1_SOCIO_NO_HABILITADO");
    }

    @Test
    void sinLaHabilitacionQuedaIgual() {
        when(socios.consultarElegibilidad(SOCIO, TipoHabilitacion.BASICA))
                .thenReturn(new Elegibilidad(SOCIO, true, true, null, false, CategoriaSocio.PLENO, 2));

        fallaYQuedaIgual("R3_SIN_HABILITACION");
    }

    @Test
    void conElCupoCompletoQuedaIgual() {
        conActivasSinContarLaPropia(2);

        fallaYQuedaIgual("R2_CUPO_AGOTADO");
    }

    @Test
    void siNoEsFactibleQuedaIgual() {
        when(evaluador.evaluar(any())).thenReturn(new ResultadoEvaluacion(Veredicto.NO_FACTIBLE, "R8", "R8_ALTURA_MINIMA",
                "El objeto queda bajo", List.of(), true, true, AHORA));

        fallaYQuedaIgual("R8_ALTURA_MINIMA");
    }

    @Test
    void conMsEquipamientoCaidoQuedaIgual() {
        when(equipamiento.obtenerEquipo(4L))
                .thenThrow(new ServicioNoDisponibleException("ms-equipamiento no está disponible", new RuntimeException()));

        fallaYQuedaIgual("SERVICIO_NO_DISPONIBLE");
    }

    @Test
    void conMsSociosCaidoQuedaIgual() {
        when(socios.consultarElegibilidad(SOCIO, TipoHabilitacion.BASICA))
                .thenThrow(new ServicioNoDisponibleException("ms-socios no está disponible", new RuntimeException()));

        fallaYQuedaIgual("SERVICIO_NO_DISPONIBLE");
    }
}
