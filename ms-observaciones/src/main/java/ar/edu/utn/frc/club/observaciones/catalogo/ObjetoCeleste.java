package ar.edu.utn.frc.club.observaciones.catalogo;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;

/** Objeto que puede elegirse al reservar una observación. */
@Entity
public class ObjetoCeleste {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 120)
    private String nombre;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private FuenteObjeto fuente;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private CategoriaObservacion categoria;

    private String horizonsId;
    private Double ascensionRectaGrados;
    private Double declinacionGrados;

    protected ObjetoCeleste() { }

    public ObjetoCeleste(String nombre, FuenteObjeto fuente, CategoriaObservacion categoria,
                         String horizonsId, Double ascensionRectaGrados, Double declinacionGrados) {
        modificar(nombre, fuente, categoria, horizonsId, ascensionRectaGrados, declinacionGrados);
    }

    public void modificar(String nombre, FuenteObjeto fuente, CategoriaObservacion categoria,
                          String horizonsId, Double ascensionRectaGrados, Double declinacionGrados) {
        this.nombre = nombre;
        this.fuente = fuente;
        this.categoria = categoria;
        this.horizonsId = horizonsId;
        this.ascensionRectaGrados = ascensionRectaGrados;
        this.declinacionGrados = declinacionGrados;
    }

    public Long getId() { return id; }
    public String getNombre() { return nombre; }
    public FuenteObjeto getFuente() { return fuente; }
    public CategoriaObservacion getCategoria() { return categoria; }
    public String getHorizonsId() { return horizonsId; }
    public Double getAscensionRectaGrados() { return ascensionRectaGrados; }
    public Double getDeclinacionGrados() { return declinacionGrados; }
}
