package ar.edu.utn.frc.club.observaciones.catalogo;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;

/** Lugar desde el que se calculan posiciones y clima. */
@Entity
public class SitioObservacion {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 120)
    private String nombre;

    @Column(nullable = false)
    private double latitud;

    @Column(nullable = false)
    private double longitud;

    @Column(nullable = false)
    private double altitudMetros;

    protected SitioObservacion() { }

    public SitioObservacion(String nombre, double latitud, double longitud, double altitudMetros) {
        this.nombre = nombre;
        this.latitud = latitud;
        this.longitud = longitud;
        this.altitudMetros = altitudMetros;
    }

    public Long getId() { return id; }
    public String getNombre() { return nombre; }
    public double getLatitud() { return latitud; }
    public double getLongitud() { return longitud; }
    public double getAltitudMetros() { return altitudMetros; }
}
