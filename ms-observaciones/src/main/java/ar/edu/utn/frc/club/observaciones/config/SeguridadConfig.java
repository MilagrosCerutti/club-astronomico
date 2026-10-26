package ar.edu.utn.frc.club.observaciones.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;

/**
 * Resource server (plan 2.2): valida el JWT que ya validó el Gateway (defensa en profundidad).
 * Es la única de ms-observaciones: los permisos finos van con @PreAuthorize en cada endpoint (decisión 0005, punto 10).
 */
@Configuration
@EnableMethodSecurity
public class SeguridadConfig {

    @Bean
    public SecurityFilterChain filtroSeguridad(HttpSecurity http) throws Exception {
        http
                // API sin sesión ni cookies: el token viaja en cada pedido, no hay CSRF que proteger
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(a -> a
                        .requestMatchers("/actuator/health", "/actuator/health/**",
                                "/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html").permitAll()
                        .anyRequest().authenticated())
                // TEMPORAL: RolesRealmConverter hasta que exista el de club-commons/seguridad/ (decisión 0005, punto 2)
                .oauth2ResourceServer(o -> o.jwt(j -> j.jwtAuthenticationConverter(new RolesRealmConverter())));
        return http.build();
    }
}
