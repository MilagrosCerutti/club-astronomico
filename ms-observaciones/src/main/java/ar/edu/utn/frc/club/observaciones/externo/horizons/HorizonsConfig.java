package ar.edu.utn.frc.club.observaciones.externo.horizons;

import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import ar.edu.utn.frc.club.observaciones.externo.RegistroLlamadasExternas;

/** Cliente público de JPL; no lleva el token del club. */
@Configuration
class HorizonsConfig {
    @Bean("horizonsRestClient")
    RestClient horizonsRestClient(RestClient.Builder builder, @Value("${externo.horizons.url}") String url) {
        SimpleClientHttpRequestFactory fabrica = new SimpleClientHttpRequestFactory();
        fabrica.setConnectTimeout(Duration.ofSeconds(3));
        fabrica.setReadTimeout(Duration.ofSeconds(3));
        return builder.baseUrl(url).requestFactory(fabrica)
                .requestInterceptor(new RegistroLlamadasExternas("Horizons")).build();
    }
}
