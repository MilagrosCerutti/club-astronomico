package ar.edu.utn.frc.club.observaciones.noche;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.reset;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import com.jayway.jsonpath.JsonPath;

import ar.edu.utn.frc.club.commons.error.ServicioNoDisponibleException;
import ar.edu.utn.frc.club.observaciones.PostgresDePrueba;
import ar.edu.utn.frc.club.observaciones.cliente.equipamiento.EquipamientoClient;

/**
 * Los endpoints de noches de punta a punta dentro del servicio: HTTP, seguridad, transacciones y PostgreSQL, con las
 * transacciones de verdad. Con el perfil fake, NocheConsultas siempre responde false: R17 y R18 reales los prueba
 * NocheServicePersistenciaTest. Lo que no se prueba acá: los clientes reales y el Gateway.
 */
@SpringBootTest(properties = "reevaluacion.cron=-")
@AutoConfigureMockMvc
@ActiveProfiles("fake")
@Import({ PostgresDePrueba.class, NocheFlujoTest.RelojFijo.class })
class NocheFlujoTest {

    /** 72 h antes del inicio del ejemplo del Anexo A.5. */
    private static final Instant AHORA = Instant.parse("2026-11-17T00:00:00Z");

    /** El ejemplo del Anexo A.5. */
    private static final String PEDIDO = """
            {
              "inicio": "2026-11-20T00:00:00Z",
              "fin": "2026-11-20T03:00:00Z",
              "equipos": [
                { "equipoId": 3, "instructorSub": "66666666-6666-6666-6666-666666666666", "instructorNombre": "Instructor Uno" },
                { "equipoId": 4, "instructorSub": "88888888-8888-8888-8888-888888888888", "instructorNombre": "Instructor Dos" }
              ]
            }
            """;

    @TestConfiguration(proxyBeanMethods = false)
    static class RelojFijo {

        @Bean
        @Primary
        Clock relojFijo() {
            return Clock.fixed(AHORA, ZoneOffset.UTC);
        }
    }

    @Autowired
    private MockMvc mvc;

    @Autowired
    private NochePublicaRepository repositorio;

    /** El FakeEquipamientoClient real, espiado para ver si cada llamada corre con una transacción abierta. */
    @MockitoSpyBean
    private EquipamientoClient equipamiento;

    private final List<Boolean> conTransaccion = new ArrayList<>();

    /** En un @AfterEach, para limpiar también cuando un test falla: el contexto y la base se comparten con otras clases. */
    @AfterEach
    void limpiar() {
        repositorio.deleteAll();
        reset(equipamiento);
    }

    private static JwtRequestPostProcessor conRol(String rol) {
        return jwt().jwt(j -> j.subject("66666666-6666-6666-6666-666666666666"))
                .authorities(new SimpleGrantedAuthority("ROLE_" + rol));
    }

    private ResultActions crear() throws Exception {
        return mvc.perform(post("/api/noches").with(conRol("INSTRUCTOR"))
                .contentType(MediaType.APPLICATION_JSON).content(PEDIDO));
    }

    private Long creada() throws Exception {
        String cuerpo = crear().andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        return JsonPath.<Number>read(cuerpo, "$.id").longValue();
    }

    /**
     * El GET /{id} es el que detecta si falta @Transactional(readOnly = true) en consultar: findById deja los equipos
     * LAZY y, sin transacción, armar el DTO falla. En listar no lo detecta: el @EntityGraph ya trae los equipos, así que
     * sin la transacción seguiría andando.
     */
    @Test
    void crearConsultarYListarContraLaBaseReal() throws Exception {
        Long id = creada();

        mvc.perform(get("/api/noches/{id}", id).with(conRol("VISITANTE")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id))
                .andExpect(jsonPath("$.estado").value("PROGRAMADA"))
                .andExpect(jsonPath("$.cupo").value(16))
                .andExpect(jsonPath("$.confirmadas").value(0))
                .andExpect(jsonPath("$.enEspera").value(0))
                .andExpect(jsonPath("$.equipos.length()").value(2))
                .andExpect(jsonPath("$.equipos[1].instructorNombre").value("Instructor Dos"));

        mvc.perform(get("/api/noches").with(conRol("VISITANTE")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(id))
                .andExpect(jsonPath("$[0].equipos.length()").value(2));
    }

    @Test
    void crearNoTieneTransaccionAbiertaDuranteLaLlamadaRemota() throws Exception {
        doAnswer(llamada -> {
            conTransaccion.add(TransactionSynchronizationManager.isActualTransactionActive());
            return llamada.callRealMethod();
        }).when(equipamiento).obtenerEquipo(any());

        crear().andExpect(status().isCreated());

        // Dos equipos: dos llamadas, ninguna con una transacción abierta (decisión 0020, punto 3)
        assertThat(conTransaccion).containsExactly(false, false);
    }

    /** Dominio §8: si ms-equipamiento no responde, no se crea la noche. */
    @Test
    void conEquipamientoCaidoNoSeCreaLaNoche() throws Exception {
        doThrow(new ServicioNoDisponibleException("ms-equipamiento no está disponible", new RuntimeException()))
                .when(equipamiento).obtenerEquipo(any());

        crear()
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.codigo").value("SERVICIO_NO_DISPONIBLE"));

        assertThat(repositorio.count()).isZero();
    }

    /** Sin save: la entidad administrada se guarda al confirmar la transacción. */
    @Test
    void pasarACharlaQuedaGuardadoEnLaBase() throws Exception {
        Long id = creada();

        mvc.perform(post("/api/noches/{id}/charla", id).with(conRol("INSTRUCTOR")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("CHARLA"));

        assertThat(repositorio.findById(id).orElseThrow().getEstado()).isEqualTo(EstadoNoche.CHARLA);
        mvc.perform(post("/api/noches/{id}/charla", id).with(conRol("INSTRUCTOR")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("TRANSICION_INVALIDA"));
    }

    @Test
    void swaggerMuestraLasRutasConSusRoles() throws Exception {
        String lista = "$.paths['/api/noches']";
        String una = "$.paths['/api/noches/{id}']";
        String charla = "$.paths['/api/noches/{id}/charla']";
        mvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath(lista + ".post.description").value(containsString("Roles: INSTRUCTOR")))
                .andExpect(jsonPath(lista + ".post.responses['201']").exists())
                .andExpect(jsonPath(lista + ".post.requestBody").exists())
                .andExpect(jsonPath(lista + ".get.description").value(containsString("Cualquier usuario autenticado")))
                .andExpect(jsonPath(una + ".get.description").value(containsString("Cualquier usuario autenticado")))
                .andExpect(jsonPath(charla + ".post.description").value(containsString("Roles: INSTRUCTOR")))
                .andExpect(jsonPath("$.components.schemas.NochePedido.properties.inicio").exists())
                .andExpect(jsonPath("$.components.schemas.NochePedido.properties.fin").exists())
                .andExpect(jsonPath("$.components.schemas.NochePedido.properties.equipos").exists())
                // Decisión 0030: el control de la franja tiene @JsonIgnore, así que no es un campo del cuerpo
                .andExpect(jsonPath("$.components.schemas.NochePedido.properties.inicioAnteriorAlFin").doesNotExist());
    }

    /** Los roles están escritos a mano en cada @Operation de InscripcionController: este test los fija a los de A.5. */
    @Test
    void swaggerMuestraLasInscripcionesConSusRoles() throws Exception {
        String mias = "$.paths['/api/noches/inscripciones/mias']";
        String deNoche = "$.paths['/api/noches/{id}/inscripciones']";
        String cancelacion = "$.paths['/api/noches/{id}/inscripciones/{iid}/cancelacion']";
        mvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath(mias + ".get.description").value(containsString("Roles: VISITANTE")))
                .andExpect(jsonPath(deNoche + ".get.description").value(containsString("Roles: INSTRUCTOR, COMISION")))
                .andExpect(jsonPath(deNoche + ".post.description").value(containsString("Roles: VISITANTE")))
                .andExpect(jsonPath(deNoche + ".post.responses['201']").exists())
                .andExpect(jsonPath(deNoche + ".post.requestBody").doesNotExist())
                .andExpect(jsonPath(cancelacion + ".post.description").value(containsString("Roles: VISITANTE")));
    }
}
