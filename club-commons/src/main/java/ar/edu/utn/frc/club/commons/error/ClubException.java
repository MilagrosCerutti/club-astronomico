package ar.edu.utn.frc.club.commons.error;

import java.util.Objects;

import org.springframework.http.HttpStatus;

/**
 * Madre de las excepciones de negocio de los tres servicios (decisión 0002).
 * Cada hija sabe su estado HTTP y su codigo, así el manejador global las atiende con un solo método.
 * Es unchecked para que @Transactional haga rollback.
 */
public abstract class ClubException extends RuntimeException {

    private final HttpStatus estado;
    private final String codigo;

    protected ClubException(HttpStatus estado, String codigo, String mensaje, Throwable causa) {
        super(mensaje, causa);
        this.estado = Objects.requireNonNull(estado, "estado");
        this.codigo = Objects.requireNonNull(codigo, "codigo");
    }

    public HttpStatus getEstado() {
        return estado;
    }

    public String getCodigo() {
        return codigo;
    }
}
