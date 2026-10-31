package ar.edu.utn.frc.club.commons.seguridad.servicioprueba;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;

import com.fasterxml.jackson.databind.ObjectMapper;

import ar.edu.utn.frc.club.commons.seguridad.Roles;
import ar.edu.utn.frc.club.commons.seguridad.RespuestasSeguridad;
import ar.edu.utn.frc.club.commons.seguridad.RolesRealmConverter;

/**
 * La SeguridadConfig de un servicio, con el fragmento de la decisión 0009 (punto 5) tal cual.
 * Si el test pasa con esta configuración, pasa en los servicios que la copien.
 */
@Configuration
@EnableMethodSecurity
class SeguridadDePrueba {

    @Bean
    SecurityFilterChain filtroSeguridad(HttpSecurity http, ObjectMapper objectMapper) throws Exception {
        RespuestasSeguridad respuestas = new RespuestasSeguridad(objectMapper);
        http
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(a -> a
                        // Solo para probar el 403 del filtro: ningún servicio tiene reglas por URL con rol (0009, punto 6)
                        .requestMatchers("/prueba/instructor-por-url").hasRole(Roles.INSTRUCTOR)
                        .anyRequest().authenticated())
                .exceptionHandling(e -> e
                        .authenticationEntryPoint(respuestas)
                        .accessDeniedHandler(respuestas))
                .oauth2ResourceServer(o -> o
                        .jwt(j -> j.jwtAuthenticationConverter(new RolesRealmConverter()))
                        .authenticationEntryPoint(respuestas)
                        .accessDeniedHandler(respuestas));
        return http.build();
    }
}
