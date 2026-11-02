package ar.edu.utn.frc.club.socios;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;

import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;

import ar.edu.utn.frc.club.commons.seguridad.Roles;

/**
 * Tokens armados a mano para los tests de controller, como los de ms-equipamiento, con los sub del plan 2.8.
 * Ponen las autoridades ROLE_* directamente: no pasan por el conversor (eso lo prueba ConversorConectadoTest).
 */
public final class Tokens {

    public static final String SOCIO_PLENO = "22222222-2222-2222-2222-222222222222";
    public static final String INSTRUCTOR = "66666666-6666-6666-6666-666666666666";
    public static final String COMISION = "77777777-7777-7777-7777-777777777777";
    public static final String VISITANTE = "99999999-9999-9999-9999-999999999999";
    /** El sub real de la service account lo genera Keycloak al importar el realm; acá alcanza con uno fijo. */
    public static final String SERVICIO = "service-account-club-servicio";

    private Tokens() {
    }

    public static JwtRequestPostProcessor socio(String sub) {
        return con(sub, Roles.SOCIO);
    }

    public static JwtRequestPostProcessor instructor() {
        return con(INSTRUCTOR, Roles.INSTRUCTOR);
    }

    public static JwtRequestPostProcessor comision() {
        return con(COMISION, Roles.COMISION);
    }

    /** Un usuario con solo el rol por defecto del realm (plan 2.2). */
    public static JwtRequestPostProcessor visitante() {
        return con(VISITANTE, Roles.VISITANTE);
    }

    /** Token de club-servicio (client credentials): solo SERVICIO (decisión 0007, punto 3). */
    public static JwtRequestPostProcessor servicio() {
        return con(SERVICIO, Roles.SERVICIO);
    }

    public static JwtRequestPostProcessor con(String sub, String rol) {
        return jwt().jwt(j -> j.subject(sub)).authorities(new SimpleGrantedAuthority(Roles.PREFIJO + rol));
    }
}
