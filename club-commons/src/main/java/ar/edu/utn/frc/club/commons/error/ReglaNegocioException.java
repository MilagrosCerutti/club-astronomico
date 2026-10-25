package ar.edu.utn.frc.club.commons.error;

import java.util.Objects;

import org.springframework.http.HttpStatus;

/** 422: se violó una regla del dominio. Ejemplo: regla "R8", codigo "R8_ALTURA_MINIMA" (Anexo A.4). */
public class ReglaNegocioException extends ClubException {

    private final String regla;

    public ReglaNegocioException(String regla, String codigo, String mensaje) {
        super(HttpStatus.UNPROCESSABLE_ENTITY, codigo, mensaje, null);
        this.regla = Objects.requireNonNull(regla, "regla");
    }

    public String getRegla() {
        return regla;
    }
}
