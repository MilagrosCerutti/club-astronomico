package ar.edu.utn.frc.club.commons.servicioprueba;

import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Hace de aplicación de un servicio para ManejadorEnWebMvcTest. Está en un paquete propio, como
 * ar.edu.utn.frc.club.equipamiento: su escaneo no llega a ar.edu.utn.frc.club.commons.error, así que
 * el manejador solo puede llegar por la autoconfiguración, igual que en un servicio real.
 */
@SpringBootApplication
class AplicacionDePrueba {
}
