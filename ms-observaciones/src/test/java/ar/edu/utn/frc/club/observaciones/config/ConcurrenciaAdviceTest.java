package ar.edu.utn.frc.club.observaciones.config;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import ar.edu.utn.frc.club.observaciones.reserva.Reserva;
import ar.edu.utn.frc.club.observaciones.reserva.ReservaController;
import ar.edu.utn.frc.club.observaciones.reserva.ReservaService;
import ar.edu.utn.frc.club.observaciones.reserva.ReservasDePrueba;

/**
 * El 409 de la decisión 0020, punto 2, con el controller real y los dos manejadores, como en la aplicación: sin
 * ConcurrenciaAdvice, el de commons respondería 500. El servicio simula el conflicto que lanza Spring al guardar.
 */
@WebMvcTest(ReservaController.class)
@Import(SeguridadConfig.class)
class ConcurrenciaAdviceTest {

    private static final String PEDIDO = """
            { "equipoId": 3, "objetoId": 6, "sitioId": 1, "inicio": "2026-11-15T02:00:00Z", "fin": "2026-11-15T04:00:00Z" }
            """;

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private ReservaService servicio;

    private static JwtRequestPostProcessor socio() {
        return jwt().jwt(j -> j.subject(ReservasDePrueba.SOCIO_PLENO)).authorities(new SimpleGrantedAuthority("ROLE_SOCIO"));
    }

    @Test
    void unaModificacionQueChocaEs409ConElFormatoDeCommons() throws Exception {
        when(servicio.modificar(any(), any(), any())).thenThrow(new ObjectOptimisticLockingFailureException(Reserva.class, 42L));

        mvc.perform(put("/api/reservas/42").with(socio()).contentType(MediaType.APPLICATION_JSON).content(PEDIDO))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.type").value("https://club-astronomico.local/errores/conflicto"))
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.codigo").value("MODIFICACION_CONCURRENTE"))
                .andExpect(jsonPath("$.detail")
                        .value("Otro pedido cambió el mismo recurso mientras se procesaba este; se puede reintentar"))
                .andExpect(jsonPath("$.instance").value("/api/reservas/42"))
                .andExpect(jsonPath("$.regla").doesNotExist());
    }

    @Test
    void unaCancelacionQueChocaTambienEs409() throws Exception {
        when(servicio.cancelar(any(), any())).thenThrow(new ObjectOptimisticLockingFailureException(Reserva.class, 42L));

        mvc.perform(post("/api/reservas/42/cancelacion").with(socio()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("MODIFICACION_CONCURRENTE"));
    }
}
