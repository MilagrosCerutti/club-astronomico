package ar.edu.utn.frc.club.observaciones.reserva;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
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
import java.util.stream.Stream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import ar.edu.utn.frc.club.commons.error.ConflictoException;
import ar.edu.utn.frc.club.commons.error.RecursoNoEncontradoException;
import ar.edu.utn.frc.club.commons.error.ReglaNegocioException;
import ar.edu.utn.frc.club.commons.error.ServicioNoDisponibleException;
import ar.edu.utn.frc.club.commons.tiempo.FranjaHoraria;
import ar.edu.utn.frc.club.commons.tiempo.FranjaHorariaInvalidaException;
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
import ar.edu.utn.frc.club.observaciones.factibilidad.ContextoEvaluacion;
import ar.edu.utn.frc.club.observaciones.factibilidad.EvaluadorFactibilidad;
import ar.edu.utn.frc.club.observaciones.factibilidad.ResultadoEvaluacion;
import ar.edu.utn.frc.club.observaciones.factibilidad.Veredicto;
import ar.edu.utn.frc.club.observaciones.noche.NocheConsultas;
import ar.edu.utn.frc.club.observaciones.reserva.dto.ReservaDTO;
import ar.edu.utn.frc.club.observaciones.reserva.dto.ReservaPedido;

/**
 * Un test por cada resultado del orden del Anexo C.2. Las interfaces ajenas y el repositorio son mocks;
 * ValidadorTurno y AvisoServiceImpl son los reales, con reloj fijo, porque no dependen de nada externo.
 * Cada test de rechazo verifica que no se guardó nada y que no se llamó a lo que sigue en el orden.
 * R17 y R2 contra la base están en ReservaConsultasImplTest y ReservaCupoRepositoryTest.
 */
@ExtendWith(MockitoExtension.class)
class ReservaServiceCrearTest {

    private static final Instant AHORA = ReservasDePrueba.AHORA;
    private static final String SOCIO = ReservasDePrueba.SOCIO_PLENO;
    private static final FranjaHoraria FRANJA = ReservasDePrueba.FRANJA;
    private static final ReservaPedido PEDIDO = new ReservaPedido(3L, 6L, 1L, FRANJA.inicio(), FRANJA.fin());
    private static final Elegibilidad ELEGIBLE =
            new Elegibilidad(SOCIO, true, true, null, true, CategoriaSocio.PLENO, 2);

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

    /** Sin nada más, el pedido pasa todos los controles. Cada test cambia solo el paso que quiere hacer fallar. */
    @BeforeEach
    void todoEnOrden() {
        Clock reloj = Clock.fixed(AHORA, ZoneOffset.UTC);
        ReservasProperties parametros = new ReservasProperties(new ReservasProperties.Anticipacion(2, 30),
                new ReservasProperties.Turno(30, 6, 30), 1L, 3);
        servicio = new ReservaService(repositorio, consultas, new ValidadorTurno(reloj, parametros), parametros,
                catalogo, equipamiento, evaluador, new AvisoServiceImpl(reloj), reloj, socios, noches,
                new TransactionTemplate(transacciones));

        lenient().when(catalogo.buscarObjeto(6L)).thenReturn(objeto(CategoriaObservacion.CIELO_PROFUNDO));
        lenient().when(catalogo.buscarSitio(1L)).thenReturn(new SitioObservacion("Sitio del club", -34.6037, -58.3816, 0));
        lenient().when(equipamiento.obtenerEquipo(3L)).thenReturn(dobson());
        lenient().when(socios.consultarElegibilidad(SOCIO, TipoHabilitacion.BASICA)).thenReturn(ELEGIBLE);
        lenient().when(evaluador.evaluar(any())).thenReturn(ReservasDePrueba.factible());
        lenient().when(repositorio.save(any(Reserva.class))).thenAnswer(pedido -> pedido.getArgument(0));
    }

    private static ObjetoCeleste objeto(CategoriaObservacion categoria) {
        return new ObjetoCeleste("Objeto de prueba", FuenteObjeto.CATALOGO, categoria, null, 83.8, -5.4);
    }

    private static Equipo dobson() {
        return equipo(TipoEquipo.TELESCOPIO, EstadoEquipo.OPERATIVO, Aptitud.CIELO_PROFUNDO);
    }

    private static Equipo equipo(TipoEquipo tipo, EstadoEquipo estado, Aptitud aptitud) {
        return new Equipo(3L, "Dobson 200 mm A", tipo, estado, aptitud, TipoHabilitacion.BASICA, 20.0, 0.0, 40.0);
    }

    private static ResultadoEvaluacion evaluacion(Veredicto veredicto, List<Advertencia> advertencias) {
        return new ResultadoEvaluacion(veredicto, null, null, null, advertencias, false, false, AHORA);
    }

    private void rechazaPorRegla(String regla, String codigo) {
        assertThatThrownBy(() -> servicio.crear(SOCIO, PEDIDO))
                .isInstanceOfSatisfying(ReglaNegocioException.class, e -> {
                    assertThat(e.getRegla()).isEqualTo(regla);
                    assertThat(e.getCodigo()).isEqualTo(codigo);
                });
        verify(repositorio, never()).save(any());
    }

    private void rechazaPorSolapamiento() {
        assertThatThrownBy(() -> servicio.crear(SOCIO, PEDIDO))
                .isInstanceOfSatisfying(ConflictoException.class,
                        e -> assertThat(e.getCodigo()).isEqualTo("SOLAPAMIENTO"));
        verify(repositorio, never()).save(any());
    }

    private void rechazaPorNoEncontrado(String codigo) {
        assertThatThrownBy(() -> servicio.crear(SOCIO, PEDIDO))
                .isInstanceOfSatisfying(RecursoNoEncontradoException.class,
                        e -> assertThat(e.getCodigo()).isEqualTo(codigo));
        verify(repositorio, never()).save(any());
    }

    // --- CONFIRMADA -----------------------------------------------------------------------------

    @Test
    void siTodoPasaQuedaConfirmadaConLosDatosDelPedido() {
        when(evaluador.evaluar(any())).thenReturn(ReservasDePrueba.factible(Advertencia.RIESGO_ROCIO));

        ReservaDTO creada = servicio.crear(SOCIO, PEDIDO);

        assertThat(creada.estado()).isEqualTo(EstadoReserva.CONFIRMADA);
        assertThat(creada.socioId()).isEqualTo(SOCIO);
        assertThat(creada.categoriaSocio()).isEqualTo(CategoriaSocio.PLENO);
        assertThat(creada.equipoId()).isEqualTo(3L);
        assertThat(creada.objetoId()).isEqualTo(6L);
        assertThat(creada.sitioId()).isEqualTo(1L);
        assertThat(creada.inicio()).isEqualTo(FRANJA.inicio());
        assertThat(creada.fin()).isEqualTo(FRANJA.fin());
        assertThat(creada.creadaEn()).isEqualTo(AHORA);
        assertThat(creada.advertencias()).containsExactly(Advertencia.RIESGO_ROCIO);
        assertThat(creada.ultimaEvaluacion().veredicto()).isEqualTo(Veredicto.FACTIBLE);
        assertThat(creada.ultimoAviso().mensaje()).isEqualTo("Tu reserva quedó confirmada");
        assertThat(creada.ultimoAviso().fecha()).isEqualTo(AHORA);
        verify(repositorio).save(any(Reserva.class));
    }

    /** El umbral de viento es el del equipo que devolvió ms-equipamiento (R11). */
    @Test
    void alEvaluadorLePasaElObjetoElSitioLaFranjaYElVientoDelEquipo() {
        servicio.crear(SOCIO, PEDIDO);

        ArgumentCaptor<ContextoEvaluacion> contexto = ArgumentCaptor.forClass(ContextoEvaluacion.class);
        verify(evaluador).evaluar(contexto.capture());
        assertThat(contexto.getValue()).isEqualTo(new ContextoEvaluacion(6L, 1L, FRANJA, 20.0));
    }

    /** Anexo A.5: sin sitioId, reservas.sitio-por-defecto. */
    @Test
    void sinSitioUsaElSitioPorDefecto() {
        ReservaDTO creada = servicio.crear(SOCIO, new ReservaPedido(3L, 6L, null, FRANJA.inicio(), FRANJA.fin()));

        assertThat(creada.sitioId()).isEqualTo(1L);
        verify(catalogo).buscarSitio(1L);
    }

    /** Decisión 0013, punto 9: al guardar todavía no hay aviso; se guarda después, en la misma transacción corta. */
    @Test
    void primeroGuardaYDespuesAvisa() {
        when(repositorio.save(any(Reserva.class))).thenAnswer(pedido -> {
            Reserva reserva = pedido.getArgument(0);
            assertThat(reserva.getUltimoAviso()).isNull();
            return reserva;
        });

        ReservaDTO creada = servicio.crear(SOCIO, PEDIDO);

        assertThat(creada.ultimoAviso()).isNotNull();
    }

    /** Decisión 0020, punto 4: primero todas las llamadas remotas; después, guardar y avisar en una sola transacción. */
    @Test
    void guardaYAvisaEnUnaSolaTransaccionDespuesDeLasLlamadasRemotas() {
        servicio.crear(SOCIO, PEDIDO);

        InOrder orden = inOrder(equipamiento, socios, evaluador, transacciones, repositorio);
        orden.verify(equipamiento).obtenerEquipo(3L);
        orden.verify(socios).consultarElegibilidad(SOCIO, TipoHabilitacion.BASICA);
        orden.verify(evaluador).evaluar(any());
        orden.verify(transacciones).getTransaction(any());
        orden.verify(repositorio).save(any(Reserva.class));
        orden.verify(transacciones).commit(any());
    }

    // --- CONDICIONAL (tabla de veredictos de A.6) ------------------------------------------------

    static Stream<Arguments> veredictosCondicionales() {
        return Stream.of(
                Arguments.of(Veredicto.CLIMA_FUERA_DE_ALCANCE, List.of()),
                Arguments.of(Veredicto.CLIMA_SIN_VERIFICAR, List.of(Advertencia.CLIMA_SIN_VERIFICAR)),
                Arguments.of(Veredicto.CIELO_SIN_VERIFICAR, List.of(Advertencia.CIELO_SIN_VERIFICAR)));
    }

    @ParameterizedTest
    @MethodSource("veredictosCondicionales")
    void sinVerificarQuedaCondicionalConSuAdvertencia(Veredicto veredicto, List<Advertencia> advertencias) {
        when(evaluador.evaluar(any())).thenReturn(evaluacion(veredicto, advertencias));

        ReservaDTO creada = servicio.crear(SOCIO, PEDIDO);

        assertThat(creada.estado()).isEqualTo(EstadoReserva.CONDICIONAL);
        assertThat(creada.advertencias()).isEqualTo(advertencias);
        assertThat(creada.ultimaEvaluacion().veredicto()).isEqualTo(veredicto);
        assertThat(creada.ultimoAviso().mensaje()).contains("condicional");
        verify(repositorio).save(any(Reserva.class));
    }

    // --- NO_FACTIBLE -----------------------------------------------------------------------------

    @ParameterizedTest
    @CsvSource({ "R8, R8_ALTURA_MINIMA", "R11, R11_CLIMA_DESFAVORABLE" })
    void noFactibleRechazaConLaReglaYElCodigoDelResultado(String regla, String codigo) {
        when(evaluador.evaluar(any())).thenReturn(new ResultadoEvaluacion(Veredicto.NO_FACTIBLE, regla, codigo,
                "El turno no cumple", List.of(), true, true, AHORA));

        rechazaPorRegla(regla, codigo);
    }

    // --- R13 -------------------------------------------------------------------------------------

    /** Primer control: no se llega a consultar nada. */
    @Test
    void conPocaAnticipacionRechazaSinConsultarNada() {
        Instant inicio = AHORA.plus(Duration.ofMinutes(119));
        ReservaPedido pedido = new ReservaPedido(3L, 6L, 1L, inicio, inicio.plus(Duration.ofHours(1)));

        assertThatThrownBy(() -> servicio.crear(SOCIO, pedido))
                .isInstanceOfSatisfying(ReglaNegocioException.class,
                        e -> assertThat(e.getCodigo()).isEqualTo("R13_ANTICIPACION"));
        verifyNoInteractions(consultas, noches, catalogo, equipamiento, socios, evaluador, repositorio);
    }

    @Test
    void conUnaDuracionInvalidaRechazaSinConsultarNada() {
        ReservaPedido pedido = new ReservaPedido(3L, 6L, 1L, FRANJA.inicio(), FRANJA.inicio().plus(Duration.ofMinutes(45)));

        assertThatThrownBy(() -> servicio.crear(SOCIO, pedido))
                .isInstanceOfSatisfying(ReglaNegocioException.class,
                        e -> assertThat(e.getCodigo()).isEqualTo("R13_DURACION"));
        verifyNoInteractions(consultas, noches, catalogo, equipamiento, socios, evaluador, repositorio);
    }

    /** Decisión 0002: una franja al revés es un pedido mal armado, 400 VALIDACION, y no una duración corta. */
    @Test
    void unaFranjaAlRevesEsInvalidaAntesDeCualquierControl() {
        ReservaPedido pedido = new ReservaPedido(3L, 6L, 1L, FRANJA.fin(), FRANJA.inicio());

        assertThatThrownBy(() -> servicio.crear(SOCIO, pedido)).isInstanceOf(FranjaHorariaInvalidaException.class);
        verifyNoInteractions(consultas, noches, catalogo, equipamiento, socios, evaluador, repositorio);
    }

    // --- R17 -------------------------------------------------------------------------------------

    @Test
    void conOtraReservaActivaEnLaFranjaEs409SinLlamadasRemotas() {
        when(consultas.equipoTieneReservaActiva(3L, FRANJA, null)).thenReturn(true);

        rechazaPorSolapamiento();
        verifyNoInteractions(catalogo, equipamiento, socios, evaluador);
    }

    @Test
    void conUnaNocheProgramadaEnLaFranjaEs409SinLlamadasRemotas() {
        when(noches.equipoComprometido(3L, FRANJA)).thenReturn(true);

        rechazaPorSolapamiento();
        verifyNoInteractions(catalogo, equipamiento, socios, evaluador);
    }

    // --- Objeto y sitio (decisión 0013, punto 2) -------------------------------------------------

    @Test
    void siElObjetoNoExisteEs404SinLlamarAEquipamiento() {
        when(catalogo.buscarObjeto(6L)).thenThrow(new RecursoNoEncontradoException("OBJETO_NO_ENCONTRADO", "No existe"));

        rechazaPorNoEncontrado("OBJETO_NO_ENCONTRADO");
        verifyNoInteractions(equipamiento, socios, evaluador);
    }

    @Test
    void siElSitioNoExisteEs404SinLlamarAEquipamiento() {
        when(catalogo.buscarSitio(1L)).thenThrow(new RecursoNoEncontradoException("SITIO_NO_ENCONTRADO", "No existe"));

        rechazaPorNoEncontrado("SITIO_NO_ENCONTRADO");
        verifyNoInteractions(equipamiento, socios, evaluador);
    }

    // --- Equipo (R5) -----------------------------------------------------------------------------

    @Test
    void siElEquipoNoExisteEs404SinLlamarASocios() {
        when(equipamiento.obtenerEquipo(3L)).thenThrow(new RecursoNoEncontradoException("EQUIPO_NO_ENCONTRADO", "No existe"));

        rechazaPorNoEncontrado("EQUIPO_NO_ENCONTRADO");
        verifyNoInteractions(socios, evaluador);
    }

    @ParameterizedTest
    @EnumSource(value = EstadoEquipo.class, names = { "EN_MANTENIMIENTO", "FUERA_DE_SERVICIO" })
    void unEquipoNoOperativoSeRechazaSinLlamarASocios(EstadoEquipo estado) {
        when(equipamiento.obtenerEquipo(3L)).thenReturn(equipo(TipoEquipo.TELESCOPIO, estado, Aptitud.CIELO_PROFUNDO));

        rechazaPorRegla("R5", "R5_EQUIPO_NO_OPERATIVO");
        verifyNoInteractions(socios, evaluador);
    }

    /** Dominio §4: un ACCESORIO no se reserva solo, aunque por aptitud sirva para el objeto. */
    @Test
    void unAccesorioSeRechazaAunqueSeaApto() {
        when(equipamiento.obtenerEquipo(3L)).thenReturn(equipo(TipoEquipo.ACCESORIO, EstadoEquipo.OPERATIVO, Aptitud.AMBAS));

        rechazaPorRegla("R5", "R5_EQUIPO_NO_APTO");
        verifyNoInteractions(socios, evaluador);
    }

    /** Anexo A.2: BRILLANTE se corresponde con PLANETARIA, y AMBAS sirve para todo. */
    @ParameterizedTest
    @CsvSource({
            "PLANETARIA, BRILLANTE, true",
            "PLANETARIA, CIELO_PROFUNDO, false",
            "CIELO_PROFUNDO, BRILLANTE, false",
            "CIELO_PROFUNDO, CIELO_PROFUNDO, true",
            "AMBAS, BRILLANTE, true",
            "AMBAS, CIELO_PROFUNDO, true" })
    void laAptitudDelEquipoTieneQueServirParaElObjeto(Aptitud aptitud, CategoriaObservacion categoria, boolean apto) {
        when(equipamiento.obtenerEquipo(3L)).thenReturn(equipo(TipoEquipo.TELESCOPIO, EstadoEquipo.OPERATIVO, aptitud));
        when(catalogo.buscarObjeto(6L)).thenReturn(objeto(categoria));

        if (apto) {
            assertThat(servicio.crear(SOCIO, PEDIDO).estado()).isEqualTo(EstadoReserva.CONFIRMADA);
        } else {
            rechazaPorRegla("R5", "R5_EQUIPO_NO_APTO");
        }
    }

    // --- Socio (R1, R3 y R2) ---------------------------------------------------------------------

    static Stream<Elegibilidad> sociosNoHabilitados() {
        return Stream.of(
                new Elegibilidad(SOCIO, false, true, null, true, CategoriaSocio.PLENO, 2),
                new Elegibilidad(SOCIO, true, false, null, true, CategoriaSocio.PLENO, 2),
                new Elegibilidad(SOCIO, true, true, AHORA.plus(Duration.ofDays(30)), true, CategoriaSocio.PLENO, 2));
    }

    @ParameterizedTest
    @MethodSource("sociosNoHabilitados")
    void inactivoMorosoOSuspendidoSeRechazaSinEvaluar(Elegibilidad elegibilidad) {
        when(socios.consultarElegibilidad(SOCIO, TipoHabilitacion.BASICA)).thenReturn(elegibilidad);

        rechazaPorRegla("R1", "R1_SOCIO_NO_HABILITADO");
        verifyNoInteractions(evaluador);
    }

    /** Anexo A.4: un 404 de ms-socios para un token con rol SOCIO es que no es socio activo (decisión 0013, punto 5). */
    @Test
    void siMsSociosNoLoConoceEsR1YNo404() {
        when(socios.consultarElegibilidad(SOCIO, TipoHabilitacion.BASICA))
                .thenThrow(new RecursoNoEncontradoException("SOCIO_NO_ENCONTRADO", "No existe"));

        rechazaPorRegla("R1", "R1_SOCIO_NO_HABILITADO");
        verifyNoInteractions(evaluador);
    }

    /** Si falla más de una, el orden de R1, R3 y R2 define el error. */
    @Test
    void siFallanR1YR3ElErrorEsR1() {
        when(socios.consultarElegibilidad(SOCIO, TipoHabilitacion.BASICA))
                .thenReturn(new Elegibilidad(SOCIO, true, false, null, false, CategoriaSocio.PLENO, 2));

        rechazaPorRegla("R1", "R1_SOCIO_NO_HABILITADO");
    }

    /** La habilitación que se pregunta es la que pide el equipo. */
    @Test
    void sinLaHabilitacionQuePideElEquipoEsR3() {
        when(equipamiento.obtenerEquipo(3L)).thenReturn(new Equipo(3L, "Telescopio principal 300 mm", TipoEquipo.TELESCOPIO,
                EstadoEquipo.OPERATIVO, Aptitud.AMBAS, TipoHabilitacion.AVANZADA, 25.0, 0.0, 40.0));
        when(socios.consultarElegibilidad(SOCIO, TipoHabilitacion.AVANZADA))
                .thenReturn(new Elegibilidad(SOCIO, true, true, null, false, CategoriaSocio.PLENO, 2));

        rechazaPorRegla("R3", "R3_SIN_HABILITACION");
        verifyNoInteractions(evaluador);
    }

    @Test
    void siFallanR3YR2ElErrorEsR3() {
        when(socios.consultarElegibilidad(SOCIO, TipoHabilitacion.BASICA))
                .thenReturn(new Elegibilidad(SOCIO, true, true, null, false, CategoriaSocio.PLENO, 0));

        rechazaPorRegla("R3", "R3_SIN_HABILITACION");
    }

    /**
     * El inicio de FRANJA es sábado 14/11 a las 23:00 argentinas: su semana va del lunes 9 al lunes 16. Si la
     * consulta llevara otros argumentos, el mock devolvería 0 y el test fallaría.
     */
    private void conActivasEnLaSemana(long activas) {
        when(repositorio.contarDeSocioEnSemana(SOCIO, ReservaConsultasImpl.ACTIVAS,
                Instant.parse("2026-11-09T03:00:00Z"), Instant.parse("2026-11-16T03:00:00Z"), null)).thenReturn(activas);
    }

    @Test
    void conElCupoCompletoEsR2SinEvaluar() {
        conActivasEnLaSemana(2);

        rechazaPorRegla("R2", "R2_CUPO_AGOTADO");
        verifyNoInteractions(evaluador);
    }

    /** Con cupo 1, el detail va en singular (documento 18). A.4 fija codigo y regla; el texto es de D. */
    @Test
    void conCupoUnoElDetailVaEnSingular() {
        when(socios.consultarElegibilidad(SOCIO, TipoHabilitacion.BASICA))
                .thenReturn(new Elegibilidad(SOCIO, true, true, null, true, CategoriaSocio.INICIAL, 1));
        conActivasEnLaSemana(1);

        assertThatThrownBy(() -> servicio.crear(SOCIO, PEDIDO)).isInstanceOf(ReglaNegocioException.class)
                .hasMessage("Tu cupo es de 1 reserva activa por semana y ya está completo en la semana de ese turno");
    }

    @Test
    void conCupoDosElDetailVaEnPlural() {
        conActivasEnLaSemana(2);

        assertThatThrownBy(() -> servicio.crear(SOCIO, PEDIDO)).isInstanceOf(ReglaNegocioException.class)
                .hasMessage("Tu cupo es de 2 reservas activas por semana y ya está completo en la semana de ese turno");
    }

    @Test
    void conUnLugarLibreEnElCupoPasa() {
        conActivasEnLaSemana(1);

        assertThat(servicio.crear(SOCIO, PEDIDO).estado()).isEqualTo(EstadoReserva.CONFIRMADA);
    }

    // --- 503 (dominio §8) ------------------------------------------------------------------------

    @Test
    void conMsEquipamientoCaidoEs503YNoSeGuarda() {
        when(equipamiento.obtenerEquipo(3L))
                .thenThrow(new ServicioNoDisponibleException("ms-equipamiento no está disponible", new RuntimeException()));

        assertThatThrownBy(() -> servicio.crear(SOCIO, PEDIDO)).isInstanceOf(ServicioNoDisponibleException.class);
        verify(repositorio, never()).save(any());
        verifyNoInteractions(socios, evaluador);
    }

    @Test
    void conMsSociosCaidoEs503YNoSeGuarda() {
        when(socios.consultarElegibilidad(SOCIO, TipoHabilitacion.BASICA))
                .thenThrow(new ServicioNoDisponibleException("ms-socios no está disponible", new RuntimeException()));

        assertThatThrownBy(() -> servicio.crear(SOCIO, PEDIDO)).isInstanceOf(ServicioNoDisponibleException.class);
        verify(repositorio, never()).save(any());
        verifyNoInteractions(evaluador);
    }
}
