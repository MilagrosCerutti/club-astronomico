package ar.edu.utn.frc.club.observaciones.cliente.socios.dto;

import java.time.Instant;

import org.springframework.web.client.RestClientException;

import ar.edu.utn.frc.club.observaciones.cliente.socios.CategoriaSocio;
import ar.edu.utn.frc.club.observaciones.cliente.socios.Elegibilidad;

/**
 * ElegibilidadDTO de A.3 tal como llega de ms-socios, con tipos que admiten null (decisión 0022, punto 2). Leído
 * directo en Elegibilidad, un boolean o un int ausente quedaría en false o en 0 sin avisar: un R1, R2 o R3 que no es
 * el real. Acá se lee primero y se pasa a Elegibilidad a mano. Son obligatorios todos menos suspendidoHasta, que es
 * null cuando el socio no tiene una suspensión vigente.
 */
public record ElegibilidadRespuesta(String socioId, Boolean activo, Boolean cuotaAlDia, Instant suspendidoHasta,
                                    Boolean habilitado, CategoriaSocio categoria, Integer cupoSemanal) {

    /**
     * Un campo obligatorio que falta es una respuesta inesperada de ms-socios: se lanza la misma excepción que un JSON
     * mal formado, así se reintenta, cuenta en el circuito y termina en 503, como el resto de sus fallas (0006).
     */
    public Elegibilidad aElegibilidad() {
        return new Elegibilidad(obligatorio(socioId, "socioId"), obligatorio(activo, "activo"),
                obligatorio(cuotaAlDia, "cuotaAlDia"), suspendidoHasta, obligatorio(habilitado, "habilitado"),
                obligatorio(categoria, "categoria"), obligatorio(cupoSemanal, "cupoSemanal"));
    }

    /** El mensaje no lleva el socioId: si el que falta es justamente ese, diría "de null". */
    private static <T> T obligatorio(T valor, String campo) {
        if (valor == null) {
            throw new RestClientException("ms-socios respondió la elegibilidad sin " + campo);
        }
        return valor;
    }
}
