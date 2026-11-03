package ar.edu.utn.frc.club.observaciones.reevaluacion;

import java.time.Duration;
import java.time.Instant;
import java.util.Collection;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import ar.edu.utn.frc.club.observaciones.aviso.AvisoService;
import ar.edu.utn.frc.club.observaciones.cliente.equipamiento.Equipo;
import ar.edu.utn.frc.club.observaciones.factibilidad.Advertencia;
import ar.edu.utn.frc.club.observaciones.factibilidad.ContextoEvaluacion;
import ar.edu.utn.frc.club.observaciones.factibilidad.EvaluadorFactibilidad;
import ar.edu.utn.frc.club.observaciones.factibilidad.FactibilidadProperties;
import ar.edu.utn.frc.club.observaciones.factibilidad.ResultadoEvaluacion;
import ar.edu.utn.frc.club.observaciones.factibilidad.Veredicto;
import ar.edu.utn.frc.club.observaciones.reasignacion.ReasignacionService;
import ar.edu.utn.frc.club.observaciones.reserva.EstadoReserva;
import ar.edu.utn.frc.club.observaciones.reserva.MotivoCancelacion;
import ar.edu.utn.frc.club.observaciones.reserva.Reserva;
import ar.edu.utn.frc.club.observaciones.reserva.ReservaConsultas;
import ar.edu.utn.frc.club.observaciones.reserva.UltimaEvaluacion;

/**
 * Proceso B, pasos 1 a 4, para una sola reserva y en su propia transacción: si algo falla, el rollback la deja como
 * estaba. Está aparte de ReevaluacionService porque @Transactional funciona con un proxy, y una llamada dentro de la
 * misma clase no pasa por él (decisión 0017, punto 1). Sin save: la entidad está administrada, como en ReservaService.
 */
@Component
public class ReevaluadorReserva {

    static final String AVISO_CONFIRMADA = "Tu reserva quedó confirmada";
    static final String AVISO_CLIMA =
            "Tu reserva se canceló sin penalidad porque el pronóstico no cumple las condiciones. Podés volver a reservar";
    static final String AVISO_NO_VIABLE =
            "Tu reserva se canceló sin penalidad porque el cielo no permite la observación en ese turno";
    static final String AVISO_EQUIPO_NO_DISPONIBLE =
            "Tu reserva se canceló sin penalidad porque no se pudo reasignar a otro equipo antes del inicio del turno";

    /** C.5: se recalculan en cada evaluación del clima. CIELO_SIN_VERIFICAR, en cada evaluación del cielo. */
    private static final Set<Advertencia> DE_CLIMA = EnumSet.of(Advertencia.RIESGO_ROCIO,
            Advertencia.CLIMA_DESFAVORABLE, Advertencia.CLIMA_SIN_VERIFICAR, Advertencia.ESTADO_NO_CONFIRMADO);

    private final ReservaConsultas consultas;
    private final EvaluadorFactibilidad evaluador;
    private final AvisoService avisos;
    private final ReevaluacionProperties parametros;
    private final FactibilidadProperties factibilidad;
    private final ReasignacionService reasignacion;

    public ReevaluadorReserva(ReservaConsultas consultas, EvaluadorFactibilidad evaluador, AvisoService avisos,
                              ReevaluacionProperties parametros, FactibilidadProperties factibilidad,
                              // TODO: quitar @Lazy cuando B integre la real (decisión 0017, punto 11). Hoy solo tiene
                              // fake, y sin ese perfil una dependencia normal no dejaría arrancar el servicio.
                              @Lazy ReasignacionService reasignacion) {
        this.consultas = consultas;
        this.evaluador = evaluador;
        this.avisos = avisos;
        this.parametros = parametros;
        this.factibilidad = factibilidad;
        this.reasignacion = reasignacion;
    }

    /**
     * operativos: los equipos que ms-equipamiento informó OPERATIVOS en esta pasada. Si el de la reserva no está, no se
     * toca: no se conoce su umbral de viento (decisión 0017, punto 4). El estado puede haber cambiado desde que se listó.
     */
    @Transactional
    public void reevaluar(Long reservaId, Map<Long, Equipo> operativos, Instant ahora) {
        Reserva reserva = consultas.buscarPorId(reservaId).orElse(null);
        if (reserva == null) {
            return;
        }
        switch (reserva.getEstado()) {
            // Proceso B, paso 1: los pasos 2 a 4 no se aplican a una reserva que sigue en REACOMODO_PENDIENTE
            case REACOMODO_PENDIENTE -> reasignacion.reintentar(reserva);
            case CONFIRMADA, CONDICIONAL -> {
                Equipo equipo = operativos.get(reserva.getEquipoId());
                if (equipo != null) {
                    evaluar(reserva, equipo, ahora);
                }
            }
            case CANCELADA, FINALIZADA -> {
            }
        }
    }

    /**
     * Proceso B, paso 5, y R16: el turno empezó y no se pudo reasignar. Si desde que se listó se reasignó, o la canceló
     * el socio, no se toca. Sin penalidad: no se llama a ms-socios.
     */
    @Transactional
    public void cancelarReacomodoVencido(Long reservaId) {
        consultas.buscarPorId(reservaId)
                .filter(reserva -> reserva.getEstado() == EstadoReserva.REACOMODO_PENDIENTE)
                .ifPresent(reserva -> {
                    reserva.cancelar(MotivoCancelacion.EQUIPO_NO_DISPONIBLE);
                    avisos.avisarSocio(reserva, AVISO_EQUIPO_NO_DISPONIBLE);
                });
    }

    /** Pasos 2 a 4. Nunca llama a dejarCondicional: vale solo al modificar (decisión 0008, punto 6). */
    private void evaluar(Reserva reserva, Equipo equipo, Instant ahora) {
        ContextoEvaluacion contexto = new ContextoEvaluacion(reserva.getObjetoId(), reserva.getSitioId(),
                reserva.getFranja(), equipo.umbralVientoKmh());
        Set<Advertencia> antes = reserva.getAdvertencias();

        boolean cieloSinVerificar = false;
        if (reserva.getEstado() == EstadoReserva.CONDICIONAL && antes.contains(Advertencia.CIELO_SIN_VERIFICAR)) {
            ResultadoEvaluacion cielo = evaluador.evaluarCielo(contexto);
            if (cielo.veredicto() == Veredicto.NO_FACTIBLE) {
                cancelar(reserva, cielo, MotivoCancelacion.NO_VIABLE);
                avisos.avisarSocio(reserva, AVISO_NO_VIABLE);
                return;
            }
            cieloSinVerificar = cielo.veredicto() == Veredicto.CIELO_SIN_VERIFICAR;
        }

        ResultadoEvaluacion clima = evaluador.evaluarClima(contexto);
        // Un switch como expresión: si alguien agrega un valor a Veredicto, no compila hasta decidir qué hace
        String avisoDeEstado = switch (clima.veredicto()) {
            case FACTIBLE -> climaCumple(reserva, clima, cieloSinVerificar);
            case NO_FACTIBLE -> climaNoCumple(reserva, clima, cieloSinVerificar, ahora);
            case CLIMA_FUERA_DE_ALCANCE -> climaFueraDeAlcance(reserva, clima, cieloSinVerificar);
            case CLIMA_SIN_VERIFICAR -> openMeteoNoResponde(reserva, clima, cieloSinVerificar, ahora);
            case CIELO_SIN_VERIFICAR -> throw new IllegalStateException("evaluarClima devolvió CIELO_SIN_VERIFICAR");
        };

        if (avisoDeEstado != null) {
            avisos.avisarSocio(reserva, avisoDeEstado);
        } else if (!antes.equals(reserva.getAdvertencias())) {
            avisos.avisarSocio(reserva, mensajeDeAdvertencias(reserva.getAdvertencias()));
        }
    }

    /** Devuelve el aviso si cambió el estado; null si solo pueden haber cambiado las advertencias. */
    private String climaCumple(Reserva reserva, ResultadoEvaluacion clima, boolean cieloSinVerificar) {
        Set<Advertencia> advertencias = conCielo(cieloSinVerificar, clima.advertencias());
        if (cieloSinVerificar) {
            // Precedencia de A.6: la reserva sigue CONDICIONAL porque falta el cielo, y el veredicto tiene que decirlo
            reserva.registrarEvaluacion(con(clima, Veredicto.CIELO_SIN_VERIFICAR, advertencias));
            return null;
        }
        if (reserva.getEstado() == EstadoReserva.CONDICIONAL) {
            reserva.confirmar(con(clima, clima.veredicto(), advertencias));
            return AVISO_CONFIRMADA;
        }
        reserva.registrarEvaluacion(con(clima, clima.veredicto(), advertencias));
        return null;
    }

    /** R14. C.9: "faltan 24 h o menos" es inicio - ahora <= 24 h, inclusivo. */
    private String climaNoCumple(Reserva reserva, ResultadoEvaluacion clima, boolean cieloSinVerificar, Instant ahora) {
        Set<Advertencia> advertencias = conCielo(cieloSinVerificar, clima.advertencias());
        advertencias.add(Advertencia.CLIMA_DESFAVORABLE);
        ResultadoEvaluacion evaluacion = con(clima, clima.veredicto(), advertencias);

        Duration faltan = Duration.between(ahora, reserva.getFranja().inicio());
        if (faltan.compareTo(Duration.ofHours(parametros.cancelacionClimaHoras())) <= 0) {
            cancelar(reserva, evaluacion, MotivoCancelacion.CLIMA);
            return AVISO_CLIMA;
        }
        reserva.registrarEvaluacion(evaluacion);
        return null;
    }

    /**
     * C.5: sin nada que confirmar todavía, no lleva advertencias de clima. Una CONFIRMADA no cambia: no hubo evaluación
     * del clima que permita recalcular sus advertencias (decisión 0017, punto 8).
     */
    private String climaFueraDeAlcance(Reserva reserva, ResultadoEvaluacion clima, boolean cieloSinVerificar) {
        if (reserva.getEstado() == EstadoReserva.CONDICIONAL) {
            Veredicto veredicto = cieloSinVerificar ? Veredicto.CIELO_SIN_VERIFICAR : clima.veredicto();
            reserva.registrarEvaluacion(con(clima, veredicto, conCielo(cieloSinVerificar, List.of())));
        }
        return null;
    }

    /**
     * Dominio §8: se mantiene la última evaluación y se agrega ESTADO_NO_CONFIRMADO; nunca se cancela. Si el cielo se
     * acaba de verificar, la última ya no vale y se guarda este resultado (decisión 0017, punto 7).
     */
    private String openMeteoNoResponde(Reserva reserva, ResultadoEvaluacion clima, boolean cieloSinVerificar, Instant ahora) {
        Set<Advertencia> antes = reserva.getAdvertencias();
        Set<Advertencia> deClima = EnumSet.noneOf(Advertencia.class);
        deClima.addAll(antes);
        deClima.retainAll(DE_CLIMA);
        if (estaFueraDelAlcance(reserva, ahora)) {
            deClima.remove(Advertencia.ESTADO_NO_CONFIRMADO);
        } else {
            deClima.add(Advertencia.ESTADO_NO_CONFIRMADO);
        }
        Set<Advertencia> advertencias = conCielo(cieloSinVerificar, deClima);

        boolean cieloSeVerifico = antes.contains(Advertencia.CIELO_SIN_VERIFICAR) && !cieloSinVerificar;
        reserva.registrarEvaluacion(cieloSeVerifico ? con(clima, clima.veredicto(), advertencias)
                : ultimaCon(reserva.getUltimaEvaluacion(), advertencias));
        return null;
    }

    /** C.6 decide el alcance por las filas de Open-Meteo, pero si no responde no hay filas: se usa el parámetro de A.7. */
    private boolean estaFueraDelAlcance(Reserva reserva, Instant ahora) {
        Instant alcance = ahora.plus(Duration.ofDays(factibilidad.clima().pronosticoAlcanceDias()));
        return reserva.getFranja().fin().isAfter(alcance);
    }

    /** Registra la evaluación antes de cancelar: cancelar no la guarda, y así la reserva dice por qué se canceló. */
    private static void cancelar(Reserva reserva, ResultadoEvaluacion evaluacion, MotivoCancelacion motivo) {
        reserva.registrarEvaluacion(evaluacion);
        reserva.cancelar(motivo);
    }

    private static Set<Advertencia> conCielo(boolean cieloSinVerificar, Collection<Advertencia> deClima) {
        Set<Advertencia> advertencias = EnumSet.noneOf(Advertencia.class);
        advertencias.addAll(deClima);
        if (cieloSinVerificar) {
            advertencias.add(Advertencia.CIELO_SIN_VERIFICAR);
        }
        return advertencias;
    }

    /** registrarEvaluacion y confirmar reemplazan las advertencias: se les pasa el conjunto ya combinado (0008, punto 8). */
    private static ResultadoEvaluacion con(ResultadoEvaluacion base, Veredicto veredicto, Set<Advertencia> advertencias) {
        return new ResultadoEvaluacion(veredicto, base.regla(), base.codigo(), base.motivo(), List.copyOf(advertencias),
                base.cieloVerificado(), base.climaVerificado(), base.evaluadoEn());
    }

    /** La evaluación guardada, con otras advertencias. Los dos booleanos no se guardan en la reserva. */
    private static ResultadoEvaluacion ultimaCon(UltimaEvaluacion ultima, Set<Advertencia> advertencias) {
        return new ResultadoEvaluacion(ultima.veredicto(), ultima.regla(), ultima.codigo(), ultima.motivo(),
                List.copyOf(advertencias), false, false, ultima.evaluadoEn());
    }

    private static String mensajeDeAdvertencias(Set<Advertencia> advertencias) {
        return advertencias.isEmpty() ? "Tu reserva ya no tiene advertencias"
                : "Cambiaron las advertencias de tu reserva: " + advertencias;
    }
}
