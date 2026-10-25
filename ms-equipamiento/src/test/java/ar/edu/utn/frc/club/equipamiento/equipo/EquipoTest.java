package ar.edu.utn.frc.club.equipamiento.equipo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import ar.edu.utn.frc.club.commons.error.ConflictoException;

/** Reglas de la entidad sin Spring ni base: R6, R7 y las transiciones de C.8. */
class EquipoTest {

    /** Como el Dobson 200 mm A del plan 2.8: mantenimiento cada 40 h. */
    private static Equipo dobson() {
        return new Equipo("Dobson 200 mm A", TipoEquipo.TELESCOPIO, Aptitud.CIELO_PROFUNDO,
                TipoHabilitacion.BASICA, 20, 40);
    }

    private static Equipo enMantenimiento() {
        Equipo equipo = dobson();
        equipo.iniciarMantenimiento();
        return equipo;
    }

    private static Equipo fueraDeServicio() {
        Equipo equipo = dobson();
        equipo.reportarDanio();
        return equipo;
    }

    private static void assertTransicionInvalida(Runnable accion) {
        assertThatThrownBy(accion::run)
                .isInstanceOf(ConflictoException.class)
                .extracting("codigo").isEqualTo("TRANSICION_INVALIDA");
    }

    @Test
    void elAltaNaceOperativoYSinHoras() {
        Equipo equipo = dobson();

        assertThat(equipo.getEstado()).isEqualTo(EstadoEquipo.OPERATIVO);
        assertThat(equipo.getHorasUso()).isZero();
    }

    @Nested
    class R6Horas {

        @Test
        void con39ComaCincoDe40SigueOperativo() {
            Equipo equipo = dobson();

            boolean dejoDeEstarOperativo = equipo.registrarHoras(39.5);

            assertThat(dejoDeEstarOperativo).isFalse();
            assertThat(equipo.getEstado()).isEqualTo(EstadoEquipo.OPERATIVO);
            assertThat(equipo.getHorasUso()).isEqualTo(39.5);
        }

        @Test
        void alLlegarExactamenteA40PasaAMantenimiento() {
            Equipo equipo = dobson();
            equipo.registrarHoras(39.5);

            boolean dejoDeEstarOperativo = equipo.registrarHoras(0.5);

            assertThat(dejoDeEstarOperativo).isTrue();
            assertThat(equipo.getEstado()).isEqualTo(EstadoEquipo.EN_MANTENIMIENTO);
            assertThat(equipo.getHorasUso()).isEqualTo(40.0);
        }

        @Test
        void siSePasaDelLimiteTambienPasaAMantenimiento() {
            Equipo equipo = dobson();
            equipo.registrarHoras(38);

            assertThat(equipo.registrarHoras(3)).isTrue();
            assertThat(equipo.getHorasUso()).isEqualTo(41.0);
        }

        @Test
        void enMantenimientoSumaPeroNoVuelveAAvisar() {
            Equipo equipo = enMantenimiento();

            assertThat(equipo.registrarHoras(2)).isFalse();
            assertThat(equipo.getEstado()).isEqualTo(EstadoEquipo.EN_MANTENIMIENTO);
            assertThat(equipo.getHorasUso()).isEqualTo(2.0);
        }

        @Test
        void fueraDeServicioSumaYSigueFueraDeServicioAunqueCumplaLasHoras() {
            Equipo equipo = fueraDeServicio();

            assertThat(equipo.registrarHoras(45)).isFalse();
            assertThat(equipo.getEstado()).isEqualTo(EstadoEquipo.FUERA_DE_SERVICIO);
            assertThat(equipo.getHorasUso()).isEqualTo(45.0);
        }

        @Test
        void horasCeroONegativasSeRechazan() {
            Equipo equipo = dobson();

            assertThatThrownBy(() -> equipo.registrarHoras(0)).isInstanceOf(IllegalArgumentException.class);
            assertThatThrownBy(() -> equipo.registrarHoras(-1)).isInstanceOf(IllegalArgumentException.class);
            assertThat(equipo.getHorasUso()).isZero();
        }
    }

    @Nested
    class R7Danio {

        @Test
        void desdeOperativoPasaAFueraDeServicioYAvisa() {
            Equipo equipo = dobson();

            assertThat(equipo.reportarDanio()).isTrue();
            assertThat(equipo.getEstado()).isEqualTo(EstadoEquipo.FUERA_DE_SERVICIO);
        }

        @Test
        void desdeMantenimientoPasaAFueraDeServicioSinAvisar() {
            Equipo equipo = enMantenimiento();

            assertThat(equipo.reportarDanio()).isFalse();
            assertThat(equipo.getEstado()).isEqualTo(EstadoEquipo.FUERA_DE_SERVICIO);
        }

        @Test
        void unSegundoDanioNoAvisaDeNuevo() {
            Equipo equipo = fueraDeServicio();

            assertThat(equipo.reportarDanio()).isFalse();
            assertThat(equipo.getEstado()).isEqualTo(EstadoEquipo.FUERA_DE_SERVICIO);
        }

        @Test
        void noReiniciaLasHoras() {
            Equipo equipo = dobson();
            equipo.registrarHoras(12.5);

            equipo.reportarDanio();

            assertThat(equipo.getHorasUso()).isEqualTo(12.5);
        }
    }

    @Nested
    class Mantenimiento {

        @Test
        void seIniciaDesdeOperativo() {
            Equipo equipo = dobson();

            equipo.iniciarMantenimiento();

            assertThat(equipo.getEstado()).isEqualTo(EstadoEquipo.EN_MANTENIMIENTO);
        }

        @Test
        void noSeIniciaSiYaEstaEnMantenimientoOFueraDeServicio() {
            assertTransicionInvalida(() -> enMantenimiento().iniciarMantenimiento());
            assertTransicionInvalida(() -> fueraDeServicio().iniciarMantenimiento());
        }

        @Test
        void alFinalizarVuelveAOperativoYReiniciaLasHoras() {
            Equipo equipo = dobson();
            equipo.registrarHoras(40);

            equipo.finalizarMantenimiento();

            assertThat(equipo.getEstado()).isEqualTo(EstadoEquipo.OPERATIVO);
            assertThat(equipo.getHorasUso()).isZero();
        }

        @Test
        void soloSeFinalizaDesdeMantenimiento() {
            assertTransicionInvalida(() -> dobson().finalizarMantenimiento());
            assertTransicionInvalida(() -> fueraDeServicio().finalizarMantenimiento());
        }
    }

    @Nested
    class Reparacion {

        @Test
        void vuelveAOperativoSinReiniciarLasHoras() {
            Equipo equipo = dobson();
            equipo.registrarHoras(12.5);
            equipo.reportarDanio();

            equipo.reparar();

            assertThat(equipo.getEstado()).isEqualTo(EstadoEquipo.OPERATIVO);
            assertThat(equipo.getHorasUso()).isEqualTo(12.5);
        }

        /** Decisión 0003: R6 también al reparar. No avisa porque reparar no devuelve nada: no estaba operativo. */
        @Test
        void conLasHorasCumplidasPasaAMantenimientoYNoAOperativo() {
            Equipo equipo = fueraDeServicio();
            equipo.registrarHoras(40);

            equipo.reparar();

            assertThat(equipo.getEstado()).isEqualTo(EstadoEquipo.EN_MANTENIMIENTO);
            assertThat(equipo.getHorasUso()).isEqualTo(40.0);
        }

        @Test
        void soloSeReparaDesdeFueraDeServicio() {
            assertTransicionInvalida(() -> dobson().reparar());
            assertTransicionInvalida(() -> enMantenimiento().reparar());
        }
    }

    @Nested
    class Modificacion {

        @Test
        void cambiaLosDatosYNoTocaEstadoNiHoras() {
            Equipo equipo = dobson();
            equipo.registrarHoras(10);

            boolean dejoDeEstarOperativo = equipo.modificar("Dobson 200 mm A (colimado)", TipoEquipo.TELESCOPIO,
                    Aptitud.AMBAS, TipoHabilitacion.AVANZADA, 22, 50);

            assertThat(dejoDeEstarOperativo).isFalse();
            assertThat(equipo.getNombre()).isEqualTo("Dobson 200 mm A (colimado)");
            assertThat(equipo.getAptitud()).isEqualTo(Aptitud.AMBAS);
            assertThat(equipo.getHabilitacionRequerida()).isEqualTo(TipoHabilitacion.AVANZADA);
            assertThat(equipo.getUmbralVientoKmh()).isEqualTo(22.0);
            assertThat(equipo.getHorasMantenimiento()).isEqualTo(50.0);
            assertThat(equipo.getEstado()).isEqualTo(EstadoEquipo.OPERATIVO);
            assertThat(equipo.getHorasUso()).isEqualTo(10.0);
        }

        /** Decisión 0003: bajar el límite hasta las horas usadas aplica R6 y avisa (true → evento pendiente). */
        @Test
        void bajarElLimiteHastaLasHorasUsadasPasaAMantenimientoYAvisa() {
            Equipo equipo = dobson();
            equipo.registrarHoras(30);

            boolean dejoDeEstarOperativo = equipo.modificar("Dobson 200 mm A", TipoEquipo.TELESCOPIO,
                    Aptitud.CIELO_PROFUNDO, TipoHabilitacion.BASICA, 20, 30);

            assertThat(dejoDeEstarOperativo).isTrue();
            assertThat(equipo.getEstado()).isEqualTo(EstadoEquipo.EN_MANTENIMIENTO);
        }

        @Test
        void bajarElLimiteDeUnEquipoNoOperativoNoAvisa() {
            Equipo equipo = fueraDeServicio();
            equipo.registrarHoras(30);

            boolean dejoDeEstarOperativo = equipo.modificar("Dobson 200 mm A", TipoEquipo.TELESCOPIO,
                    Aptitud.CIELO_PROFUNDO, TipoHabilitacion.BASICA, 20, 30);

            assertThat(dejoDeEstarOperativo).isFalse();
            assertThat(equipo.getEstado()).isEqualTo(EstadoEquipo.FUERA_DE_SERVICIO);
        }

        @Test
        void subirElLimiteNoSacaDeMantenimiento() {
            Equipo equipo = dobson();
            equipo.registrarHoras(40);

            equipo.modificar("Dobson 200 mm A", TipoEquipo.TELESCOPIO, Aptitud.CIELO_PROFUNDO,
                    TipoHabilitacion.BASICA, 20, 80);

            assertThat(equipo.getEstado()).isEqualTo(EstadoEquipo.EN_MANTENIMIENTO);
        }
    }
}
