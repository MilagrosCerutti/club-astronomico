package ar.edu.utn.frc.club.observaciones.cierre.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * El daño de un cierre (Anexo A.5). Sin reportadoPor: es siempre el sub del JWT de quien cierra. Los límites son los de
 * ms-equipamiento: con uno mayor, respondería 400 y la persona recibiría 500 (decisión 0015, punto 8).
 */
public record DanioPedido(
        @NotBlank(message = "La descripción del daño es obligatoria")
        @Size(max = 1000, message = "La descripción del daño admite hasta 1000 caracteres")
        String descripcion) {
}
