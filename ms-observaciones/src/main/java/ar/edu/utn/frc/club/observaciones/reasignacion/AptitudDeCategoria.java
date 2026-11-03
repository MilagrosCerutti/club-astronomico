package ar.edu.utn.frc.club.observaciones.reasignacion;

import ar.edu.utn.frc.club.observaciones.catalogo.CategoriaObservacion;
import ar.edu.utn.frc.club.observaciones.cliente.equipamiento.Aptitud;

/**
 * Qué aptitud pedirle a ms-equipamiento para observar un objeto (Anexo A.2 y C.4). AMBAS no hace falta: el endpoint
 * ya los incluye en PLANETARIA y en CIELO_PROFUNDO (A.3). ReservaService tiene un método privado que compara lo mismo
 * en el otro sentido, y no se puede reusar (decisión 0018, punto 1).
 */
final class AptitudDeCategoria {

    private AptitudDeCategoria() {
    }

    /** Un switch como expresión: si alguien agrega una categoría, no compila hasta decidir qué aptitud le toca. */
    static Aptitud de(CategoriaObservacion categoria) {
        return switch (categoria) {
            case BRILLANTE -> Aptitud.PLANETARIA;
            case CIELO_PROFUNDO -> Aptitud.CIELO_PROFUNDO;
        };
    }
}
