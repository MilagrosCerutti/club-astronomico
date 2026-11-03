package ar.edu.utn.frc.club.observaciones.reasignacion;

import java.util.Optional;

import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Component;

import ar.edu.utn.frc.club.commons.tiempo.FranjaHoraria;
import ar.edu.utn.frc.club.observaciones.catalogo.CatalogoService;
import ar.edu.utn.frc.club.observaciones.catalogo.CategoriaObservacion;
import ar.edu.utn.frc.club.observaciones.cliente.equipamiento.Aptitud;
import ar.edu.utn.frc.club.observaciones.cliente.equipamiento.EquipamientoClient;
import ar.edu.utn.frc.club.observaciones.cliente.equipamiento.Equipo;
import ar.edu.utn.frc.club.observaciones.cliente.equipamiento.TipoEquipo;
import ar.edu.utn.frc.club.observaciones.cliente.socios.SociosClient;
import ar.edu.utn.frc.club.observaciones.noche.NocheConsultas;
import ar.edu.utn.frc.club.observaciones.reserva.Reserva;
import ar.edu.utn.frc.club.observaciones.reserva.ReservaConsultas;

/**
 * Elige el equipo equivalente (Anexo C.4). Solo consulta: no cambia ninguna reserva y no abre transacciones. No atrapa
 * nada: si una consulta falla, no se sabe qué candidato ganaría, y quien la llama deja la reserva en REACOMODO_PENDIENTE
 * (decisión 0018, punto 4). Un Optional vacío significa otra cosa: todos los candidatos se verificaron y ninguno sirve.
 */
@Component
class SelectorEquivalente {

    private final EquipamientoClient equipamiento;
    private final SociosClient socios;
    private final NocheConsultas noches;
    private final ReservaConsultas reservas;
    private final CatalogoService catalogo;

    SelectorEquivalente(EquipamientoClient equipamiento,
                        // TODO A: quitar cada @Lazy al integrar la implementación real (decisión 0018, punto 3). Hoy
                        // solo tienen fake, y sin ese perfil una dependencia normal no dejaría arrancar el servicio.
                        @Lazy SociosClient socios, @Lazy NocheConsultas noches,
                        ReservaConsultas reservas, CatalogoService catalogo) {
        this.equipamiento = equipamiento;
        this.socios = socios;
        this.noches = noches;
        this.reservas = reservas;
        this.catalogo = catalogo;
    }

    /** buscarOperativos los devuelve ordenados por id (A.3): gana el primero que sirve, el de menor id (proceso C, paso 6). */
    Optional<Equipo> elegir(Reserva reserva, TipoEquipo tipoOriginal) {
        CategoriaObservacion categoria = catalogo.buscarObjeto(reserva.getObjetoId()).getCategoria();
        Aptitud aptitud = AptitudDeCategoria.de(categoria);
        for (Equipo candidato : equipamiento.buscarOperativos(tipoOriginal, aptitud)) {
            if (estaLibre(candidato, reserva) && socioHabilitado(candidato, reserva)) {
                return Optional.of(candidato);
            }
        }
        return Optional.empty();
    }

    /** R17. Sin contar a la reserva misma, porque el equipo original también es candidato si volvió a estar operativo. */
    private boolean estaLibre(Equipo candidato, Reserva reserva) {
        FranjaHoraria franja = reserva.getFranja();
        return !reservas.equipoTieneReservaActiva(candidato.id(), franja, reserva.getId())
                && !noches.equipoComprometido(candidato.id(), franja);
    }

    /** Solo la habilitación que pide este candidato (C.4). Un socio suspendido conserva sus reservas (R4). */
    private boolean socioHabilitado(Equipo candidato, Reserva reserva) {
        return socios.consultarElegibilidad(reserva.getSocioId(), candidato.habilitacionRequerida()).habilitado();
    }
}
