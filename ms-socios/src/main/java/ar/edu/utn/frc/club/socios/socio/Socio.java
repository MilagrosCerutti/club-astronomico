package ar.edu.utn.frc.club.socios.socio;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;

/**
 * Un socio del club (dominio, sección 4). Sin setters: todavía no hay endpoints que lo modifiquen
 * (el ABM de A.5 llega en otra tarea). Sus habilitaciones y suspensiones apuntan a él con @ManyToOne.
 */
@Entity
public class Socio {

    /** El sub del JWT (plan 2.1): el token y el socio se encuentran sin una tabla intermedia. */
    @Id
    private String id;

    @Column(nullable = false)
    private String nombre;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private CategoriaSocio categoria;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private EstadoSocio estado;

    @Column(nullable = false)
    private boolean cuotaAlDia;

    /** Para JPA. */
    protected Socio() {
    }

    public Socio(String id, String nombre, CategoriaSocio categoria, EstadoSocio estado, boolean cuotaAlDia) {
        this.id = id;
        this.nombre = nombre;
        this.categoria = categoria;
        this.estado = estado;
        this.cuotaAlDia = cuotaAlDia;
    }

    /** El "activo" de la elegibilidad (A.3). Un socio INACTIVO existe: responde 200 con activo false, no 404. */
    public boolean estaActivo() {
        return estado == EstadoSocio.ACTIVO;
    }

    public String getId() {
        return id;
    }

    public String getNombre() {
        return nombre;
    }

    public CategoriaSocio getCategoria() {
        return categoria;
    }

    public EstadoSocio getEstado() {
        return estado;
    }

    public boolean isCuotaAlDia() {
        return cuotaAlDia;
    }
}
