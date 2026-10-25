package ar.edu.utn.frc.club.equipamiento.danio;

import ar.edu.utn.frc.club.equipamiento.danio.dto.DanioRegistradoDTO;

/** El daño y si se registró ahora (201) o ya existía para esa reserva (200, Anexo A.3). */
public record ResultadoDanio(DanioRegistradoDTO danio, boolean nuevo) {
}
