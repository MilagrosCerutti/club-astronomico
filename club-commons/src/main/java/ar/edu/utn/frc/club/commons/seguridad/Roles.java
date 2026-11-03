package ar.edu.utn.frc.club.commons.seguridad;

/**
 * Nombres de los roles del realm club, tal como Keycloak los pone en realm_access.roles
 * (plan 2.2; decisión 0011, punto 2).
 * Son constantes de compilación y se podrían concatenar en @PreAuthorize ("hasRole('" + Roles.SOCIO + "')"),
 * pero por legibilidad el rol se escribe como texto: hasRole('SOCIO'). Estas constantes son para el código Java
 * que mira roles y para los tests.
 */
public final class Roles {

    public static final String SOCIO = "SOCIO";
    public static final String INSTRUCTOR = "INSTRUCTOR";
    public static final String COMISION = "COMISION";
    public static final String VISITANTE = "VISITANTE";
    public static final String SERVICIO = "SERVICIO";

    /** hasRole('SOCIO') busca la autoridad ROLE_SOCIO: el conversor antepone este prefijo a cada rol. */
    public static final String PREFIJO = "ROLE_";

    private Roles() {
    }
}
