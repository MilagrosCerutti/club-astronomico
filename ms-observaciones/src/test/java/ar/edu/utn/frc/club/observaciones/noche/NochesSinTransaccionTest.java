package ar.edu.utn.frc.club.observaciones.noche;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import ar.edu.utn.frc.club.observaciones.PostgresDePrueba;
import ar.edu.utn.frc.club.observaciones.cliente.equipamiento.EquipamientoClient;
import ar.edu.utn.frc.club.observaciones.cliente.equipamiento.Equipo;
import ar.edu.utn.frc.club.observaciones.cliente.equipamiento.EstadoEquipo;
import ar.edu.utn.frc.club.observaciones.reevaluacion.ReevaluacionService;

/**
 * 0028-noches-r19-r20.md, punto 2: "una transacción por noche" depende de que quien llama no abra ninguna. Con Spring,
 * porque sin contexto no podría haber una transacción abierta y el test pasaría siempre.
 */
@SpringBootTest(properties = "reevaluacion.cron=-")
@AutoConfigureMockMvc
@ActiveProfiles("fake")
@Import(PostgresDePrueba.class)
class NochesSinTransaccionTest {

    private static final Long EQUIPO = 3L;
    private static final String EVENTO = """
            { "eventoId": "0b6f5f6e-6a1f-4d8a-9d2a-1f6b2e7c9a10", "equipoId": 3, "estadoNuevo": "FUERA_DE_SERVICIO",
              "motivo": "DANIO", "ocurridoEn": "2026-10-30T23:40:00Z" }
            """;

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ReevaluacionService reevaluacion;

    @MockitoBean
    private NochePublicaService noches;

    @MockitoSpyBean
    private EquipamientoClient equipamiento;

    @Test
    void laPasadaLlamaALasNochesSinTransaccion() {
        boolean[] alEvaluar = new boolean[1];
        boolean[] alFinalizar = new boolean[1];
        doAnswer(llamada -> {
            alEvaluar[0] = TransactionSynchronizationManager.isActualTransactionActive();
            return null;
        }).when(noches).evaluarNochesProximas();
        doAnswer(llamada -> {
            alFinalizar[0] = TransactionSynchronizationManager.isActualTransactionActive();
            return null;
        }).when(noches).finalizarNochesTerminadas();

        reevaluacion.ejecutar();

        verify(noches).evaluarNochesProximas();
        verify(noches).finalizarNochesTerminadas();
        assertThat(alEvaluar[0]).isFalse();
        assertThat(alFinalizar[0]).isFalse();
    }

    @Test
    void quitarEquipoCorreSinTransaccionCuandoLlegaPorElEvento() throws Exception {
        // Decisión 0029: el equipo tiene que seguir roto al procesar el evento, y el falso lo da OPERATIVO
        Equipo operativo = equipamiento.obtenerEquipo(EQUIPO);
        doReturn(new Equipo(EQUIPO, operativo.nombre(), operativo.tipo(), EstadoEquipo.FUERA_DE_SERVICIO,
                operativo.aptitud(), operativo.habilitacionRequerida(), operativo.umbralVientoKmh(),
                operativo.horasUso(), operativo.horasMantenimiento())).when(equipamiento).obtenerEquipo(EQUIPO);
        boolean[] transaccionAbierta = new boolean[1];
        doAnswer(llamada -> {
            transaccionAbierta[0] = TransactionSynchronizationManager.isActualTransactionActive();
            return null;
        }).when(noches).quitarEquipo(EQUIPO);

        mvc.perform(post("/internal/eventos/equipos-no-operativos")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_SERVICIO")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(EVENTO))
                .andExpect(status().isAccepted());

        verify(noches).quitarEquipo(EQUIPO);
        assertThat(transaccionAbierta[0]).isFalse();
    }
}
