package ar.edu.utn.frc.club.observaciones.externo.cache;

import java.time.Duration;
import java.util.List;
import com.github.benmanes.caffeine.cache.Caffeine;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.caffeine.CaffeineCache;
import org.springframework.cache.support.SimpleCacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Cada fuente tiene una política propia: efemérides estables y pronóstico de una hora. */
@Configuration
@EnableCaching
public class CacheConfig {
    @Bean
    CacheManager cacheManager(@Value("${factibilidad.cache.pronostico-minutos}") long minutosPronostico) {
        SimpleCacheManager gestor = new SimpleCacheManager();
        gestor.setCaches(List.of(
                new CaffeineCache("efemerides", Caffeine.newBuilder().recordStats().build()),
                new CaffeineCache("pronostico", Caffeine.newBuilder()
                        .expireAfterWrite(Duration.ofMinutes(minutosPronostico)).recordStats().build())));
        return gestor;
    }
}
