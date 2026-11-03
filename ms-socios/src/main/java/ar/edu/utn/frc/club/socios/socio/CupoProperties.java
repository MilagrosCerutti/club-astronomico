package ar.edu.utn.frc.club.socios.socio;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import jakarta.validation.constraints.Positive;

/**
 * Cupo semanal de R2 por categoría (Anexo A.7: socios.cupo.inicial / .pleno / .investigador, en application.yml).
 * ms-socios solo lo informa en la elegibilidad; las reservas de la semana las cuenta ms-observaciones.
 * Si falta una clave, el int quedaría en 0: @Positive hace que la aplicación no arranque en lugar de informar cupo 0.
 */
@Validated
@ConfigurationProperties("socios.cupo")
public record CupoProperties(@Positive int inicial, @Positive int pleno, @Positive int investigador) {

    public int cupoDe(CategoriaSocio categoria) {
        return switch (categoria) {
            case INICIAL -> inicial;
            case PLENO -> pleno;
            case INVESTIGADOR -> investigador;
        };
    }
}
