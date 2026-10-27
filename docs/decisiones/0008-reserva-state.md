# 0008 · Reserva con State: lo que el plan no define

Propone: Valentina Bolaño (D) · Fecha: 27/10/2026 · Estado: propuesta (se ratifica en equipo; los puntos 2, 4, 5 y 9 afectan a B y el punto 2 también a A)

## Contexto

El dominio v4 (§4 y tabla de estados de §11) y el plan v2 (2.5, 3, A.2, A.6 y Anexo C) definen los campos de la reserva, las transiciones y las firmas de los métodos de `Reserva`, `ReservaConsultas` y `ReservaComandos`. Para implementarlos quedan sin definir, o definidos de dos maneras:

- en qué estado queda una reserva recién construida, antes de que el proceso A decida si es CONFIRMADA o CONDICIONAL;
- qué perfil llevan `ReservaConsultas` y `ReservaComandos` reales, si con el perfil `fake` no quedaría ningún bean;
- qué es una reserva "futura" en `futurasActivasDeEquipo`;
- si el borde del cierre automático es estricto (A.6 y dominio) o inclusivo (C.9);
- si la columna "Cuándo" de la tabla de estados restringe el motivo de cancelación;
- en qué estados se aceptan las operaciones que no cambian de estado (`modificar`, `registrarEvaluacion`) y qué pasa con `dejarCondicional` sobre una CONFIRMADA;
- qué se guarda en `horasUso` si el socio no asistió;
- cómo se guardan las advertencias cuando la reevaluación evalúa solo el clima.

## Decisión

1. **Una reserva nace CONDICIONAL.** El constructor de `Reserva` la deja en CONDICIONAL, sin advertencias y sin evaluación. El proceso A llama enseguida, antes de guardarla, a `confirmar(evaluacion)` o a `dejarCondicional(evaluacion)` según el veredicto (A.6). No hay una sexta clase de estado ni un estado `null`.
   - Coincide con los comentarios de A.6: `dejarCondicional` "al crear" y `confirmar` "desde CONDICIONAL".
   - Es la opción conservadora del dominio §8 ("nunca se confirma algo cuya validación obligatoria no se pudo hacer"): si alguien se olvida de confirmar, la reserva queda CONDICIONAL, nunca CONFIRMADA sin verificar.

2. **`ReservaConsultas` y `ReservaComandos` reales sin `@Profile`, y sin fakes. Esta decisión modifica la decisión 0005** (sección "Consecuencias", punto de D, y punto 6), que decía que D las escribía con `@Profile("!fake")` y borraba `FakeReservaConsultas` y `FakeReservaComandos`.
   - **Qué cambia:** los dos fakes se borran como decía la 0005, pero `ReservaConsultasImpl` y `ReservaComandosImpl` no llevan `@Profile("!fake")`: existen con y sin el perfil `fake`.
   - **Motivo:** con `@Profile("!fake")` y sin fakes, con el perfil `fake` no quedaría **ningún** bean de esas dos interfaces, y `ReservaService` (tarea 3 de D), que usa `ReservaConsultas` para R17, no arrancaría con ese perfil. Las dos implementaciones dependen solo del repositorio (y la de consultas, del `Clock`, punto 3), es decir, de PostgreSQL, que también está con el perfil `fake`. Es el mismo criterio que `AvisoServiceImpl` (decisión 0005, punto 6): una implementación que no depende de nada externo no necesita fake. La regla de CLAUDE.md (falsas con `@Profile("fake")`, reales con `@Profile("!fake")`) existe para que nunca haya dos beans de la misma interfaz, y acá nunca hay dos: hay siempre exactamente uno.
   - **Consecuencia para A y B:** con el perfil `fake` ahora reciben la implementación **real** de `ReservaConsultas` (A en noches, B en cierre y reasignación) y de `ReservaComandos` (B). Ya no responde siempre `false` ni listas vacías: responde lo que haya en la base. Un test de A o de B que use el perfil `fake` y necesite reservas tiene que crearlas (con `ReservaComandos` o con el repositorio).

3. **"Futura" es `inicio > ahora`, con el `Clock`.** `futurasActivasDeEquipo(equipoId)` devuelve las reservas activas (CONFIRMADA, CONDICIONAL o REACOMODO_PENDIENTE, A.6) de ese equipo cuyo turno todavía no empezó, ordenadas por `inicio` y después por `id`. Un turno que ya empezó no es futuro: si estaba en REACOMODO_PENDIENTE, R16 lo cancela. `ahora` sale del bean `Clock` (plan 2.1), así que `ReservaConsultasImpl` inyecta el repositorio y el `Clock`. El `Clock` es un bean de configuración y no un servicio, así que no arma ciclos (plan 1).

4. **El cierre automático usa `<` estricto.** `pendientesDeCierre(finAnteriorA)` devuelve las CONFIRMADA o CONDICIONAL con `fin < finAnteriorA`, literal como A.6. El dominio (proceso B, paso 6) dice "terminaron hace **más de** 24 h", que también es estricto. El Anexo C.9 dice `ahora - fin >= 24 h`, que es inclusivo, pero el propio Anexo C dice que si contradice al dominio manda el dominio. Con `<` además no hay un instante en que se pueda cerrar a mano (R15: "hasta 24 h después del fin") y a la vez se cierre solo.
   - **Aviso para B:** si `CierreService.cerrarAutomaticamente(ahora)` llama con `finAnteriorA = ahora - 24 h`, una reserva que terminó exactamente hace 24 h **no** se cierra todavía; se cierra en la vuelta siguiente. El test del límite tiene que esperar eso.

5. **El motivo de cancelación depende del estado.** La tabla de §11 asocia cada fila a un motivo; cualquier otra combinación es una transición fuera de la tabla y da 409 `TRANSICION_INVALIDA`:

   | Estado | Motivos aceptados |
   |---|---|
   | CONFIRMADA | `SOCIO` (R15), `CLIMA` (R14) |
   | CONDICIONAL | `SOCIO` (R15), `CLIMA` (R14), `NO_VIABLE` (proceso B, paso 2) |
   | REACOMODO_PENDIENTE | `SOCIO` (R15, sin penalidad), `EQUIPO_NO_DISPONIBLE` (R16) |
   | CANCELADA, FINALIZADA | Ninguno: son finales |

   - **Consecuencia para B:** `EQUIPO_NO_DISPONIBLE` solo sale de REACOMODO_PENDIENTE. Si no hay equipo equivalente, B llama a `pasarAReacomodo()` y después a `cancelar(EQUIPO_NO_DISPONIBLE)`, en la misma transacción (es el recorrido del proceso C, paso 6). Lo prueba `ReservaEstadosTest`.

6. **Operaciones que no cambian de estado.**
   - `modificar` y `registrarEvaluacion` se aceptan solo en CONFIRMADA y CONDICIONAL. `modificar` lo dice A.6; `registrarEvaluacion`, el proceso B ("los pasos 2 a 4 no se aplican a una reserva que sigue en REACOMODO_PENDIENTE"). En los demás estados, 409.
   - `confirmar` y `dejarCondicional` se aceptan en CONFIRMADA y CONDICIONAL (fila "Modificación por el socio" de la tabla). La entidad no puede saber si la llamada viene de una modificación o de la reevaluación: **la reevaluación nunca llama a `dejarCondicional` sobre una CONFIRMADA** (eso vale solo al modificar), y ese control queda a cargo de quien llama.
   - Los plazos de R15 (cancelar o modificar antes del inicio, cerrar hasta 24 h después del fin) los controla el servicio que llama, con el `Clock`. El State controla solo qué se puede hacer en cada estado.

7. **Sin asistencia, `horasUso` queda en `null`.** `finalizar(false, horas)` guarda `asistio = false` y `horasUso = null`: A.5 dice que si `asistio` es `false`, `horasUso` se ignora.

8. **Advertencias y última evaluación (queda para la tarea 5).** Con las firmas de A.6, `confirmar`, `dejarCondicional` y `registrarEvaluacion` guardan la evaluación recibida como última evaluación y **reemplazan** el conjunto de advertencias por el que trae. C.5 recalcula por separado las advertencias de clima y la de cielo, y el dominio §8 pide que, si Open-Meteo no responde en la reevaluación, "se mantiene la última evaluación" y se agrega ESTADO_NO_CONFIRMADO. Cómo se combina eso se define en la tarea 5 (reevaluación); si hace falta agregar algo a `Reserva`, será un cambio de contrato con su propia decisión.

9. **Aviso para B sobre la reasignación.** `futurasActivasDeEquipo` devuelve también las reservas que ya están en REACOMODO_PENDIENTE (son activas, A.6), y `pasarAReacomodo()` sobre una de ellas da 409: la tabla no tiene la fila REACOMODO_PENDIENTE → REACOMODO_PENDIENTE. Para que `procesarEquipoNoOperativo` siga siendo idempotente (A.6), B mira `getEstado()` antes de pasarla a reacomodo.

## Alternativas

- **Una sexta clase `EstadoNueva`, o `estado` en `null` hasta confirmar** (punto 1): una clase y un caso más que explicar, y una reserva que podría guardarse sin estado.
- **Que el constructor reciba la evaluación y decida CONFIRMADA o CONDICIONAL** (punto 1): saca la decisión del State.
- **`@Profile("!fake")` como decía la 0005** (punto 2): `ReservaService` no arrancaría con el perfil `fake`.
- **Mantener los fakes hasta la Fase 3, como hizo B con `EquipamientoClient`** (punto 2): el fake responde siempre `false`, y R17 no se podría probar con el perfil `fake`.
- **Calcular "ahora" en la base (`current_timestamp`)** (punto 3): no respeta el `Clock` (plan 2.1) y los tests dependerían de la hora.
- **`<=` en `pendientesDeCierre`, como C.9** (punto 4): cambia la firma documentada en A.6 y contradice el "más de 24 h" del dominio.
- **Aceptar cualquier motivo en cualquier estado que se pueda cancelar** (punto 5): permitiría, por ejemplo, cancelar una CONFIRMADA por `NO_VIABLE`, que no está en la tabla.
- **Guardar las horas aunque no haya asistido** (punto 7): el `ReservaDTO` mostraría horas de un turno que no se usó.

## Consecuencias

- **A:** con el perfil `fake`, `ReservaConsultas` es la real (punto 2).
- **B:** con el perfil `fake`, `ReservaConsultas` y `ReservaComandos` son las reales (punto 2). Tiene en cuenta el borde estricto del cierre automático (punto 4), el recorrido `pasarAReacomodo()` → `cancelar(EQUIPO_NO_DISPONIBLE)` cuando no hay equivalente (punto 5) y que una reserva ya en REACOMODO_PENDIENTE no se vuelve a pasar a reacomodo (punto 9).
- **D:** `ArranqueTest` y `PerfilFakeTest` comprueban que las dos interfaces tienen un solo bean, el real, con y sin el perfil `fake`. En la tarea 5 define cómo la reevaluación combina advertencias (punto 8).
