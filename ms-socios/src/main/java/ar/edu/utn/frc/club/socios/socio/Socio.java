package ar.edu.utn.frc.club.socios.socio;

import java.util.Objects;

import org.springframework.data.domain.Persistable;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PostLoad;
import jakarta.persistence.PostPersist;
import jakarta.persistence.Transient;

/**
 * Un socio del club (dominio, sección 4). Cambia solo por sus métodos, que usan los endpoints de COMISION (A.5;
 * decisión 0022, punto 4). Sus habilitaciones y suspensiones apuntan a él con @ManyToOne.
 * Implementa Persistable (decisión 0022, punto 5): el id lo asignamos nosotros (el sub), así que Spring Data no puede
 * saber por el id si es nuevo, y save() haría merge, que pisa a un socio existente sin error. Con isNew() un socio
 * creado con el constructor se guarda con persist (un INSERT), y la clave primaria rechaza un id repetido.
 */
@Entity
public class Socio implements Persistable<String> {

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

    /** No es una columna. Pasa a false cuando el socio se lee de la base o se termina de guardar. */
    @Transient
    private boolean nuevo = true;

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

    /** POST /api/socios: el socio nace ACTIVO (decisión 0022, punto 4). */
    public static Socio alta(String id, String nombre, CategoriaSocio categoria, boolean cuotaAlDia) {
        return new Socio(id, nombre, categoria, EstadoSocio.ACTIVO, cuotaAlDia);
    }

    /** PUT /api/socios/{id}: solo nombre y estado. La baja es INACTIVO (A.5); ACTIVO lo reactiva. */
    public void modificar(String nombre, EstadoSocio estado) {
        this.nombre = Objects.requireNonNull(nombre, "nombre");
        this.estado = Objects.requireNonNull(estado, "estado");
    }

    public void cambiarCuota(boolean cuotaAlDia) {
        this.cuotaAlDia = cuotaAlDia;
    }

    public void cambiarCategoria(CategoriaSocio categoria) {
        this.categoria = Objects.requireNonNull(categoria, "categoria");
    }

    /** El "activo" de la elegibilidad (A.3). Un socio INACTIVO existe: responde 200 con activo false, no 404. */
    public boolean estaActivo() {
        return estado == EstadoSocio.ACTIVO;
    }

    /** Lo usa Spring Data en save(): true → persist (INSERT); false → merge. */
    @Override
    public boolean isNew() {
        return nuevo;
    }

    @PostLoad
    @PostPersist
    void marcarComoGuardado() {
        this.nuevo = false;
    }

    @Override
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
