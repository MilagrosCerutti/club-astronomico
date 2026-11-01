package ar.edu.utn.frc.club.observaciones.externo.horizons;

/** Coordenadas del sitio que necesita Horizons; la altitud del club se guarda en metros. */
public record CoordenadasSitio(double latitud, double longitud, double altitudMetros) {
    public CoordenadasSitio {
        if (!Double.isFinite(latitud) || latitud < -90 || latitud > 90
                || !Double.isFinite(longitud) || longitud < -180 || longitud > 180
                || !Double.isFinite(altitudMetros)) {
            throw new IllegalArgumentException("Coordenadas del sitio inválidas");
        }
    }
}
