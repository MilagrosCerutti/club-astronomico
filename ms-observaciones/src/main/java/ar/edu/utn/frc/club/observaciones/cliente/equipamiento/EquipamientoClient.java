package ar.edu.utn.frc.club.observaciones.cliente.equipamiento;

import java.util.List;

/**
 * Cliente de ms-equipamiento (Anexo A.6, dueña B). Contrato creado por D en la Fase 1 (plan 2.5).
 * Lanza ServicioNoDisponibleException (503) si ms-equipamiento no responde; cada llamadora decide qué hacer
 * según la sección 8 del dominio.
 */
public interface EquipamientoClient {

    Equipo obtenerEquipo(Long id);

    List<Equipo> buscarOperativos(TipoEquipo tipo, Aptitud aptitud);

    void registrarHoras(Long equipoId, Long reservaId, double horas);

    void reportarDanio(Long equipoId, Long reservaId, String reportadoPor, String descripcion);
}
