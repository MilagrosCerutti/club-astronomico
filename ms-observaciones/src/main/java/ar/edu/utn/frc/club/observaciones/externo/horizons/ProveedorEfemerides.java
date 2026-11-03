package ar.edu.utn.frc.club.observaciones.externo.horizons;

import java.time.Instant;
import java.util.List;

/** Contrato que usarán las reglas del cielo sin conocer la API de JPL (Adapter). */
public interface ProveedorEfemerides {
    List<Posicion> posiciones(String comando, CoordenadasSitio sitio,
                             Instant inicio, Instant fin, int pasoMinutos);
}
