package ar.edu.utn.frc.club.observaciones.config;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Parámetros del perfil demo (plan 8.5, Anexo A.7), en reservas.yml.
 * desfaseReloj = demo.desfase-reloj; se cambia con la variable de entorno DEMO_DESFASERELOJ (decisión 0005, punto 4).
 * PT0S por defecto: si la clave falta, el reloj no se desplaza.
 */
@ConfigurationProperties("demo")
public record DemoProperties(@DefaultValue("PT0S") Duration desfaseReloj) {
}
