package ar.edu.utn.frc.club.equipamiento;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;

import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;

/**
 * Tokens armados a mano para los tests de controller, con los sub del plan 2.8. Ponen las autoridades
 * ROLE_* directamente, así no dependen del conversor de roles (el temporal o el de A).
 */
public final class Tokens {

    public static final String SOCIO = "22222222-2222-2222-2222-222222222222";
    public static final String INSTRUCTOR = "66666666-6666-6666-6666-666666666666";
    public static final String COMISION = "77777777-7777-7777-7777-777777777777";
    public static final String VISITANTE = "99999999-9999-9999-9999-999999999999";

    private Tokens() {
    }

    public static JwtRequestPostProcessor socio() {
        return con(SOCIO, "SOCIO");
    }

    public static JwtRequestPostProcessor instructor() {
        return con(INSTRUCTOR, "INSTRUCTOR");
    }

    public static JwtRequestPostProcessor comision() {
        return con(COMISION, "COMISION");
    }

    /** Un usuario con solo el rol por defecto del realm (plan 2.2). */
    public static JwtRequestPostProcessor visitante() {
        return con(VISITANTE, "VISITANTE");
    }

    /** Token de servicio de club-servicio (client credentials). */
    public static JwtRequestPostProcessor servicio() {
        return con("service-account-club-servicio", "SERVICIO");
    }

    public static JwtRequestPostProcessor con(String sub, String rol) {
        return jwt().jwt(j -> j.subject(sub)).authorities(new SimpleGrantedAuthority("ROLE_" + rol));
    }
}
