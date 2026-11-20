package ar.edu.utn.frc.club.observaciones.externo.openmeteo;

import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;
import ar.edu.utn.frc.club.observaciones.externo.RegistroLlamadasExternas;
import org.springframework.http.client.SimpleClientHttpRequestFactory;

/** Cliente público de pronóstico; no reenvía tokens del club. */
@Configuration
class OpenMeteoConfig {
    @Bean("openMeteoRestClient")
    RestClient openMeteoRestClient(RestClient.Builder builder, @Value("${externo.openmeteo.url}") String url) {
        SimpleClientHttpRequestFactory fabrica = new SimpleClientHttpRequestFactory();
        fabrica.setConnectTimeout(Duration.ofSeconds(3));
        fabrica.setReadTimeout(Duration.ofSeconds(3));
        return builder.baseUrl(url).requestFactory(fabrica)
                .requestInterceptor(new RegistroLlamadasExternas("Open-Meteo")).build();
    }
}