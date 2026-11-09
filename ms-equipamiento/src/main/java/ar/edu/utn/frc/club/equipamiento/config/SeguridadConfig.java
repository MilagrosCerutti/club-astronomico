package ar.edu.utn.frc.club.equipamiento.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;

import com.fasterxml.jackson.databind.ObjectMapper;

import ar.edu.utn.frc.club.commons.seguridad.RespuestasSeguridad;
import ar.edu.utn.frc.club.commons.seguridad.RolesRealmConverter;

/**
 * Resource server (plan 2.2): valida el JWT que ya validó el Gateway (defensa en profundidad).
 * Los permisos finos van con @PreAuthorize en cada endpoint.
 * El conversor de roles y las respuestas 401 y 403 son los de commons, con el fragmento de la decisión 0011 (punto 5).
 */
@Configuration
@EnableMethodSecurity
public class SeguridadConfig {

    @Bean
    public SecurityFilterChain filtroSeguridad(HttpSecurity http, ObjectMapper objectMapper) throws Exception {
        // El ObjectMapper de Spring: con uno nuevo, codigo saldría dentro de "properties" y no en la raíz (A.4)
        RespuestasSeguridad respuestas = new RespuestasSeguridad(objectMapper);
        http
                // API sin sesión ni cookies: el token viaja en cada pedido, no hay CSRF que proteger
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(a -> a
                        .requestMatchers("/actuator/health", "/actuator/health/**",
                                "/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html").permitAll()
                        .anyRequest().authenticated())
                // Sin token: lo rechaza authenticated() y responde este entry point. Un 403 que corte la cadena de
                // filtros lo responde este handler; el de @PreAuthorize lo responde el manejador global de commons
                .exceptionHandling(e -> e
                        .authenticationEntryPoint(respuestas)
                        .accessDeniedHandler(respuestas))
                // Token vencido, con firma inválida o mal formado: lo corta antes el filtro del Bearer, que usa este
                .oauth2ResourceServer(o -> o
                        .jwt(j -> j.jwtAuthenticationConverter(new RolesRealmConverter()))
                        .authenticationEntryPoint(respuestas)
                        .accessDeniedHandler(respuestas));
        return http.build();
    }
}
