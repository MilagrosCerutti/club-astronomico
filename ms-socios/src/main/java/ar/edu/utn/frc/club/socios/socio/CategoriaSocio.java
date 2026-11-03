package ar.edu.utn.frc.club.socios.socio;

/**
 * Anexo A.2. No es un rol de Keycloak sino un dato de negocio (dominio, sección 2): no cambia qué puede
 * hacer el socio, sino cuántas reservas activas puede tener por semana (cupo de R2, socios.cupo.*).
 */
public enum CategoriaSocio {
    INICIAL,
    PLENO,
    INVESTIGADOR
}
