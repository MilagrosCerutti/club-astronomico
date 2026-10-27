package ar.edu.utn.frc.club.observaciones.reserva;

import java.time.Instant;
import java.util.Objects;

import ar.edu.utn.frc.club.observaciones.factibilidad.ResultadoEvaluacion;
import ar.edu.utn.frc.club.observaciones.factibilidad.Veredicto;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;

/**
 * La última evaluación guardada en la reserva: exactamente el ultimaEvaluacion { veredicto, regla, codigo,
 * motivo, evaluadoEn } de ReservaDTO (Anexo A.5). No se embebe ResultadoEvaluacion porque es de C, tiene una
 * lista y no lleva anotaciones de JPA. regla, codigo y motivo son null si no hubo rechazo.
 */
@Embeddable
public record UltimaEvaluacion(@Enumerated(EnumType.STRING) Veredicto veredicto, String regla, String codigo,
                               String motivo, Instant evaluadoEn) {

    public static UltimaEvaluacion desde(ResultadoEvaluacion resultado) {
        Objects.requireNonNull(resultado, "resultado");
        return new UltimaEvaluacion(resultado.veredicto(), resultado.regla(), resultado.codigo(),
                resultado.motivo(), resultado.evaluadoEn());
    }
}
