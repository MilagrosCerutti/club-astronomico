package ar.edu.utn.frc.club.observaciones;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Import;
import org.springframework.core.env.Environment;
import org.springframework.scheduling.annotation.ScheduledAnnotationBeanPostProcessor;
import org.springframework.scheduling.config.CronTask;
import org.springframework.test.web.servlet.MockMvc;

import ar.edu.utn.frc.club.observaciones.aviso.AvisoService;
import ar.edu.utn.frc.club.observaciones.aviso.AvisoServiceImpl;
import ar.edu.utn.frc.club.observaciones.cierre.CierreService;
import ar.edu.utn.frc.club.observaciones.cliente.equipamiento.EquipamientoClient;
import ar.edu.utn.frc.club.observaciones.cliente.socios.SociosClient;
import ar.edu.utn.frc.club.observaciones.factibilidad.EvaluadorFactibilidad;
import ar.edu.utn.frc.club.observaciones.noche.NocheConsultas;
import ar.edu.utn.frc.club.observaciones.noche.NochePublicaService;
import ar.edu.utn.frc.club.observaciones.reasignacion.ReasignacionService;
import ar.edu.utn.frc.club.observaciones.reevaluacion.ReevaluacionProperties;
import ar.edu.utn.frc.club.observaciones.reevaluacion.ReevaluacionService;
import ar.edu.utn.frc.club.observaciones.reevaluacion.ReevaluacionTarea;
import ar.edu.utn.frc.club.observaciones.reevaluacion.ReevaluadorReserva;
import ar.edu.utn.frc.club.observaciones.reserva.ReservaComandos;
import ar.edu.utn.frc.club.observaciones.reserva.ReservaComandosImpl;
import ar.edu.utn.frc.club.observaciones.reserva.ReservaConsultas;
import ar.edu.utn.frc.club.observaciones.reserva.ReservaConsultasImpl;
import ar.edu.utn.frc.club.observaciones.reserva.ReservaService;
import ar.edu.utn.frc.club.observaciones.reserva.ReservasProperties;

/** La aplicación completa arranca contra PostgreSQL, como en el compose, con los cuatro archivos importados. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(PostgresDePrueba.class)
class ArranqueTest {

    @Autowired
    private Environment entorno;

    @Autowired
    private Clock reloj;

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ApplicationContext contexto;

    @Autowired
    private ReservasProperties parametrosDeReservas;

    /** Plan 2.6: reservas.yml llega por spring.config.import (los otros tres, vacíos, no rompen el arranque). */
    @Test
    void losParametrosDeReservasLleganPorElImport() {
        assertThat(entorno.getProperty("reservas.anticipacion.min-horas")).isEqualTo("2");
        assertThat(entorno.getProperty("demo.desfase-reloj")).isEqualTo("PT0S");
    }

    /** Los valores del Anexo A.7: los tests de R13 arman las properties a mano, un nombre mal escrito se ve acá. */
    @Test
    void losParametrosDeReservasSeLeenConConfigurationProperties() {
        assertThat(parametrosDeReservas.anticipacion().minHoras()).isEqualTo(2);
        assertThat(parametrosDeReservas.anticipacion().maxDias()).isEqualTo(30);
        assertThat(parametrosDeReservas.turno().minMinutos()).isEqualTo(30);
        assertThat(parametrosDeReservas.turno().maxHoras()).isEqualTo(6);
        assertThat(parametrosDeReservas.turno().multiploMinutos()).isEqualTo(30);
        assertThat(parametrosDeReservas.sitioPorDefecto()).isEqualTo(1L);
        assertThat(parametrosDeReservas.cancelacionTardiaHoras()).isEqualTo(3);
    }

    /** Anexo A.7: fuera del perfil demo, la reevaluación corre una vez por hora. */
    @Test
    void sinPerfilDemoLaReevaluacionEsCadaHora() {
        assertThat(entorno.getProperty("reevaluacion.cron")).isEqualTo("0 0 * * * *");
    }

    /** @ConfigurationPropertiesScan registra DemoProperties y reservas.yml trae PT0S: reloj del sistema en UTC. */
    @Test
    void elRelojDeLaAplicacionEsUtcSinDesfase() {
        assertThat(reloj).isEqualTo(Clock.systemUTC());
    }

    /** Plan 2.2 y 2.3: el healthcheck del compose entra sin token y ve la base. */
    @Test
    void healthEsPublicoYDaUpConLaBase() throws Exception {
        mvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
    }

    /** Muestra el ping y no el controller que existe solo en ConversorConectadoTest. */
    @Test
    void laDescripcionDeSwaggerEsPublicaYMuestraSoloLosEndpointsReales() throws Exception {
        mvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/api/reservas/ping']").exists())
                .andExpect(jsonPath("$.paths['/prueba/solo-socio']").doesNotExist());
    }

    /** Muestra los dos endpoints del proceso A, y no el JWT como parámetro ni lo que el pedido no acepta. */
    @Test
    void swaggerMuestraCrearYModificarReservas() throws Exception {
        mvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/api/reservas'].post").exists())
                .andExpect(jsonPath("$.paths['/api/reservas'].post.parameters").doesNotExist())
                .andExpect(jsonPath("$.paths['/api/reservas/{id}'].put").exists())
                .andExpect(jsonPath("$.paths['/api/reservas/{id}'].put.parameters.length()").value(1))
                .andExpect(jsonPath("$.paths['/api/reservas/{id}'].put.parameters[0].name").value("id"))
                .andExpect(jsonPath("$.components.schemas.ReservaPedido.properties.sitioId").exists())
                .andExpect(jsonPath("$.components.schemas.ReservaPedido.properties.socioId").doesNotExist())
                .andExpect(jsonPath("$.components.schemas.ReservaPedido.properties.instantesEnMinutoExacto").doesNotExist())
                .andExpect(jsonPath("$.components.schemas.ReservaDTO.properties.ultimaEvaluacion").exists());
    }

    @Test
    void swaggerMuestraConsultarReservas() throws Exception {
        mvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/api/reservas'].get").exists())
                .andExpect(jsonPath("$.paths['/api/reservas'].get.parameters").doesNotExist())
                .andExpect(jsonPath("$.paths['/api/reservas/{id}'].get").exists())
                .andExpect(jsonPath("$.paths['/api/reservas/{id}'].get.parameters.length()").value(1))
                .andExpect(jsonPath("$.paths['/api/reservas/{id}'].get.parameters[0].name").value("id"));
    }

    @Test
    void swaggerMuestraCancelarReservaSinCuerpo() throws Exception {
        mvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/api/reservas/{id}/cancelacion'].post").exists())
                .andExpect(jsonPath("$.paths['/api/reservas/{id}/cancelacion'].post.parameters.length()").value(1))
                .andExpect(jsonPath("$.paths['/api/reservas/{id}/cancelacion'].post.parameters[0].name").value("id"))
                .andExpect(jsonPath("$.paths['/api/reservas/{id}/cancelacion'].post.requestBody").doesNotExist());
    }

    @Test
    void laInterfazDeSwaggerEsPublica() throws Exception {
        mvc.perform(get("/swagger-ui/index.html")).andExpect(status().isOk());
    }

    /** Con la aplicación completa, no solo con un @WebMvcTest: el 401 sale con el ProblemDetail de commons (0011). */
    @Test
    void pingSinTokenEs401() throws Exception {
        mvc.perform(get("/api/reservas/ping"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.codigo").value("NO_AUTENTICADO"));
    }

    /** Plan 2.5: los fakes solo existen con el perfil fake (PerfilFakeTest prueba el otro lado). */
    @Test
    void sinPerfilFakeNoHayNingunFake() {
        assertThat(contexto.getBeansOfType(EvaluadorFactibilidad.class).values()).singleElement()
                .isInstanceOf(ar.edu.utn.frc.club.observaciones.factibilidad.EvaluadorFactibilidadImpl.class);
        assertThat(contexto.getBeansOfType(SociosClient.class).values()).singleElement().isInstanceOf(ar.edu.utn.frc.club.observaciones.cliente.socios.SociosClientImpl.class);
        assertThat(contexto.getBeansOfType(NocheConsultas.class).values()).singleElement().isInstanceOf(ar.edu.utn.frc.club.observaciones.noche.NocheConsultasImpl.class);
        assertThat(contexto.getBeansOfType(NochePublicaService.class).values()).singleElement().isInstanceOf(ar.edu.utn.frc.club.observaciones.noche.NochePublicaServiceImpl.class);
        assertThat(contexto.getBeansOfType(EquipamientoClient.class).values()).singleElement().isInstanceOf(ar.edu.utn.frc.club.observaciones.cliente.equipamiento.EquipamientoClientImpl.class);
        assertThat(contexto.getBeansOfType(ReasignacionService.class).values()).singleElement().isInstanceOf(ar.edu.utn.frc.club.observaciones.reasignacion.ReasignacionServiceImpl.class);
        assertThat(contexto.getBeansOfType(CierreService.class).values()).singleElement().isInstanceOf(ar.edu.utn.frc.club.observaciones.cierre.CierreServiceImpl.class);
    }

    /** Decisión 0008, punto 2: sin fake y sin @Profile, un solo bean real (PerfilFakeTest prueba que con fake también). */
    @Test
    void lasConsultasYLosComandosDeReservasSonLosReales() {
        assertThat(contexto.getBeansOfType(ReservaConsultas.class).values())
                .singleElement().isInstanceOf(ReservaConsultasImpl.class);
        assertThat(contexto.getBeansOfType(ReservaComandos.class).values())
                .singleElement().isInstanceOf(ReservaComandosImpl.class);
    }

    /**
     * Decisión 0013, punto 1: sin el perfil fake, ReservaService recibe SociosClientImpl y NocheConsultasImpl, los dos
     * sin @Lazy (decisiones 0019 y 0021).
     */
    @Test
    void elServicioDeReservasExisteSinPerfilFake() {
        assertThat(contexto.getBeansOfType(ReservaService.class)).hasSize(1);
    }

    /**
     * Decisión 0017, punto 11: sin el perfil fake, ReasignacionService y NochePublicaService tienen sus reales
     * (decisión 0018 de B, punto 2, y la 0019 de A) y se inyectan sin @Lazy.
     */
    @Test
    void laReevaluacionExisteSinPerfilFake() {
        assertThat(contexto.getBeansOfType(ReevaluacionTarea.class)).hasSize(1);
        assertThat(contexto.getBeansOfType(ReevaluacionService.class)).hasSize(1);
        assertThat(contexto.getBeansOfType(ReevaluadorReserva.class)).hasSize(1);
    }

    /**
     * Sin el perfil fake, NochePublicaServiceImpl aplica R19 y el proceso D, paso 6 (0028-noches-r19-r20.md, puntos 3
     * y 10). Si alguno de esos pasos falla, se registra y la pasada no se corta.
     */
    @Test
    void sinPerfilFakeUnaPasadaNoLanzaNada() {
        assertThatCode(() -> contexto.getBean(ReevaluacionService.class).ejecutar()).doesNotThrowAnyException();
    }

    /** La tarea quedó registrada de verdad, con el cron de reservas.yml y sin ningún valor fijo en el código. */
    @Test
    void laTareaQuedaProgramadaConElCronDelParametro() {
        assertThat(contexto.getBean(ScheduledAnnotationBeanPostProcessor.class).getScheduledTasks())
                .extracting(tarea -> ((CronTask) tarea.getTask()).getExpression())
                .containsExactly("0 0 * * * *");
    }

    /** Anexo A.7: los tests de R14 arman el parámetro a mano, un nombre mal escrito se ve acá. */
    @Test
    void elParametroDeR14SeLeeConConfigurationProperties() {
        assertThat(contexto.getBean(ReevaluacionProperties.class).cancelacionClimaHoras()).isEqualTo(24);
    }

    /** Una de las interfaces de la Fase 1 sin fake: existe también sin el perfil fake. */
    @Test
    void elServicioDeAvisosExisteSinPerfilFake() {
        assertThat(contexto.getBeansOfType(AvisoService.class).values())
                .singleElement().isInstanceOf(AvisoServiceImpl.class);
    }
}
