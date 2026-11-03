# 0017 · Reevaluación horaria: lo que el plan no define

Propone: Valentina Bolaño (D) · Fecha: 02/11/2026 · Estado: propuesta (se acepta con el MR; el punto 3 lo revisan A y B, el punto 11 afecta a A y B, y los pendientes, a A y a todo el equipo)

## Contexto

El dominio v4 (proceso B, R12, R14, R16, §8 y la tabla de estados de §11) y el plan v2 (A.6, A.7, C.5 y C.9) definen qué hace la reevaluación horaria. Para implementarla quedan sin definir, o definidos de dos maneras:

- cómo se le da una transacción propia a cada reserva dentro de una sola tarea;
- en qué orden corren los pasos y cuántas veces se consulta cada equipo;
- por dónde se leen las reservas de todos los equipos, si A.6 solo las lista por equipo;
- qué se hace con el "último estado conocido" del equipo (dominio §8), si no se guarda en ningún lado;
- cómo se combinan las advertencias de cielo y de clima (pregunta abierta de la decisión 0008, punto 8);
- qué significa exactamente que Open-Meteo no responda, si el pedido de la tarea dice que la reserva "queda como estaba" y el dominio §8 pide agregar una advertencia;
- cómo se sabe si un turno está fuera del alcance cuando no hay filas de Open-Meteo;
- cuándo se avisa, además de cuando cambian las advertencias;
- cómo arranca el servicio si `ReasignacionService` y `NochePublicaService` solo tienen fake.

## Decisión

1. **Tres clases y una transacción por reserva.** `ReevaluacionTarea` tiene el `@Scheduled`. `ReevaluacionService` orquesta la pasada, sin transacción, y atrapa los errores de cada ítem. `ReevaluadorReserva` tiene el `@Transactional` de cada reserva. Va en un bean aparte porque `@Transactional` funciona con un proxy, y una llamada dentro de la misma clase no pasa por él (el mismo motivo que `EquipamientoHttp`, decisión 0006, punto 6). Si algo falla en una reserva, el rollback la deja como estaba, la excepción llega al orquestador, se registra en el log y la pasada sigue. Sin `save`: la entidad está administrada, como en `ReservaService` (decisión 0014, punto 12).

2. **Orden de una pasada, con un solo `ahora`.** Toda la pasada usa el instante del `Clock` tomado al empezar, así una reserva no cambia de ventana a mitad de camino:
   1. reacomodos con el turno empezado: se cancelan con `EQUIPO_NO_DISPONIBLE` (proceso B, paso 5);
   2. estado de los equipos, y reasignación de los que no están operativos (paso 1);
   3. cada reserva futura: reintento de reacomodo, o cielo y clima (pasos 1 a 4);
   4. cierre automático (paso 6), con `ahora` y sin ninguna transacción abierta, como pide la decisión 0015, punto 11;
   5. noches: `evaluarNochesProximas` y `finalizarNochesTerminadas` (paso 7).

   Cada uno está protegido por separado: que falle uno no impide los demás. Los reacomodos vencidos y las reservas futuras no se cruzan: una es `inicio <= ahora` y la otra `inicio > ahora`.

3. **Tres consultas nuevas en `ReservaConsultas`.** `futurasActivas(ahora)`, `reacomodosEmpezados(ahora)` y `equiposConReservasFuturas(ahora)`. Además usa `buscarPorId(id)`, que agregó B (decisión 0015, punto 1). CLAUDE.md, regla 4, pide leer las reservas por esa interfaz, y `reevaluacion/` es otro paquete. La decisión 0014, punto 12, fue a `ReservaRepository` porque ahí la consumidora era `ReservaService`, en el mismo paquete. Son adiciones: las firmas de A.6 no cambian y A y B no tienen que tocar nada. Las dos de reservas devuelven ids, porque la entidad se vuelve a leer con `buscarPorId` dentro de la transacción de cada una. Reciben `ahora`, en lugar de leer el `Clock`, por el punto 2.

4. **Una consulta por equipo, y el "último estado conocido".** La pasada le pregunta a ms-equipamiento una vez por equipo de las futuras CONFIRMADA o CONDICIONAL, y guarda en memoria, solo durante la pasada, los que están OPERATIVOS.
   - **Equipo no operativo:** `procesarEquipoNoOperativo(equipoId)`, fuera de toda transacción de reserva, porque el dominio §8 pide que cada reserva se reasigne en la suya. Es idempotente (A.6).
   - **ms-equipamiento no responde:** no se reasigna y sus reservas no se tocan. El dominio §8 dice "se sigue con el último estado conocido", y **no hay ninguno guardado**: el equipo no se copia en la reserva. Además, sin el equipo no se conoce su umbral de viento, que `ContextoEvaluacion` necesita. No tocar la reserva es la forma de cumplirlo sin asumir que el equipo se rompió ni evaluar R11 con un umbral inventado.
   - **Una reserva recién reasignada a un equipo que no estaba en la lista:** tampoco se evalúa en esta pasada. Coincide con el proceso C, paso 6: "el viento con el umbral del nuevo equipo se revisa en la siguiente reevaluación".

5. **Cielo y clima por separado, y el cielo solo si está pendiente.** `evaluarCielo` se llama solo para una CONDICIONAL con `CIELO_SIN_VERIFICAR`, y `evaluarClima` para todas. No se usa `evaluar`: volvería a pedir el cielo de una CONFIRMADA ("la posición de los astros no cambia", proceso B), y si Horizons estuviera caído daría `CIELO_SIN_VERIFICAR` sobre una reserva ya verificada. La advertencia es el único rastro de que falta el cielo: `Reserva` no guarda `cieloVerificado`.

6. **Las advertencias se combinan sin cambiar `Reserva`.** Cierra la decisión 0008, punto 8. `registrarEvaluacion` y `confirmar` reemplazan el conjunto, así que se les pasa un `ResultadoEvaluacion` armado con el conjunto ya combinado. No hace falta ningún método ni columna nuevos.
   - **Veredicto guardado.** Si el clima cumple y falta el cielo, se guarda `CIELO_SIN_VERIFICAR`, por la precedencia de A.6: el `ReservaDTO` no puede decir `FACTIBLE` en una reserva CONDICIONAL que espera el cielo.
   - **Antes de cancelar se registra la evaluación,** porque `cancelar` no la guarda: así la reserva dice por qué se canceló.
   - **Nunca se llama a `dejarCondicional`,** como pide la decisión 0008, punto 6. Una CONFIRMADA solo sigue CONFIRMADA, se cancela o pasa a reacomodo.

7. **Open-Meteo no responde: manda el dominio §8.** El pedido de la tarea decía que la reserva "queda como estaba" si un servicio externo no responde. Para Open-Meteo, el dominio §8 es más preciso, y manda: "se mantiene la última evaluación, se agrega la advertencia ESTADO_NO_CONFIRMADO y se avisa al socio. Nunca se cancela por falta de datos". Con el circuito abierto es igual: desde el MR !23, el evaluador también responde `CLIMA_SIN_VERIFICAR`. Por eso:
   - el estado y la última evaluación no cambian, y las advertencias de clima que tenía se conservan, incluida `CLIMA_DESFAVORABLE`, que es una excepción de R15;
   - se suma `ESTADO_NO_CONFIRMADO`. Una CONFIRMADA no recibe `CLIMA_SIN_VERIFICAR`, porque el clima ya se verificó una vez;
   - se avisa una sola vez, porque en la vuelta siguiente el conjunto ya es el mismo (C.5);
   - **excepción:** si el cielo se acaba de verificar en esta pasada, se guarda el resultado nuevo, porque la evaluación anterior decía `CIELO_SIN_VERIFICAR` y ya no es cierto;
   - **alcance:** C.5 dice que una CONDICIONAL fuera del alcance no lleva `ESTADO_NO_CONFIRMADO`, y C.6 lo decide por las filas devueltas, pero sin respuesta no hay filas. En ese caso se usa `factibilidad.pronostico-alcance-dias`: está afuera si `fin > ahora + 16 días`.

   Para ms-equipamiento y Horizons no hay ninguna diferencia: la reserva queda como estaba, salvo que igual se evalúa el clima si solo falta Horizons.

8. **Fuera de alcance.** Una CONDICIONAL pierde las advertencias de clima y sigue CONDICIONAL (C.5). Una CONFIRMADA no cambia: no hubo evaluación del clima que permita recalcular nada. No debería pasar, porque una reserva confirmada ya estaba dentro del alcance, y el alcance solo se corre hacia adelante.

9. **Avisos.** Además de cuando cambia el conjunto de advertencias (C.5), se avisa en cada cancelación (R14 y proceso B, pasos 2 y 5) y al pasar de CONDICIONAL a CONFIRMADA. **Este último no está escrito en el dominio:** se decide porque es un cambio de estado que el socio tiene que poder ver, con el mismo texto que usa `ReservaService`. Cada reserva guarda un solo aviso por pasada, el del cambio de estado si lo hubo. El detalle de las advertencias se ve en el `ReservaDTO`.

10. **Bordes de 24 h.**
    - **R14 es inclusivo:** cancela con `inicio - ahora <= reevaluacion.cancelacion-clima-horas` (dominio §5 y C.9). A 24 h exactas, cancela; a 24 h y 1 s, advierte.
    - **El cierre automático sigue siendo estricto, como dice la decisión 0008, punto 4.** El pedido de la tarea citaba C.9 (`ahora - fin >= 24 h`), pero el dominio dice "más de 24 h" y el Anexo C dice que manda el dominio. La reevaluación solo le pasa `ahora` a `CierreService`, y la comparación es de B, con `pendientesDeCierre`. Una reserva que terminó hace exactamente 24 h se cierra en la vuelta siguiente.

11. **`@Lazy` temporal en `ReasignacionService` y `NochePublicaService`.** Es lo mismo que la decisión 0013, punto 1: hoy solo tienen fake, y el compose y `ArranqueTest` corren sin ese perfil. Sin `@Lazy`, ms-observaciones no arrancaría, para ninguna de las cuatro. `CierreService` no lo necesita: B integró la implementación real en el MR !24, con y sin el perfil `fake` (decisión 0015, punto 3).
    - **Mientras tanto:** sin el perfil `fake`, esos pasos fallan al llegar a la llamada, se registran en el log y la pasada sigue. Cancelar un reacomodo vencido, el cielo y el clima no dependen de ellos.
    - **Lo quitan B y A, en el MR en que integra cada implementación real, con D como revisora.** Las clases son de D: es una excepción acordada a la regla de dueñas (CLAUDE.md, regla 3), acotada a esos `@Lazy` y su `TODO`. Al quitarlos vuelve el fallo al arrancar si falta un bean, que `@Lazy` esconde. D lo habla con A y B.

12. **La tarea no corre sola en los tests.** `@EnableScheduling` va en una configuración de `reevaluacion/`, no en la clase principal, así los `@WebMvcTest` y `@DataJpaTest` no la cargan. Los `@SpringBootTest` que escriben reservas usan `reevaluacion.cron=-`, el valor con el que Spring apaga un `@Scheduled`: si no, un test que corre justo a la hora en punto podría ver cambiar sus reservas (CLAUDE.md, regla 8). `ArranqueTest` y `PerfilDemoTest` conservan el cron real, porque lo verifican, y no escriben reservas.

## Pendientes

- **R20 como red de seguridad (A).** `NochePublicaService` no tiene ningún método para revisar los equipos de las noches, la reevaluación no sabe cuáles son (A.6 no tiene esa lectura) y `NocheConsultas` no es una flecha del grafo para ella. D le pide a A un método nuevo, por ejemplo `revisarEquiposDeNochesProgramadas()`; A ya tiene la flecha `N --> EQ`. Es un cambio de contrato de A.6, así que va por MR con las consumidoras como revisoras. **Hasta entonces,** solo quedan cubiertos los equipos que además tienen reservas futuras, si la reasignación real de B llama a `quitarEquipo` como pide el plan. El aviso de ms-equipamiento sigue siendo el camino principal.
- **`@Version` en `Reserva` (pendiente del equipo).** La transacción de cada reserva sigue abierta durante las llamadas a Horizons y Open-Meteo. Si el socio cancela o modifica en ese momento, la reevaluación puede pisar su cambio al confirmar: gana el último, y una reserva cancelada podría volver a quedar activa. Ya estaba anotado como limitación en los documentos 02, 03 y 04, y con esta tarea el caso puede ocurrir de verdad. B también recomienda resolverlo (decisión 0015, "Consecuencias").
  - **No va en esta tarea.** Lo hace D, en un MR aparte después de este (rama `fix/d-reserva-version`), con su propia decisión y el acuerdo del equipo: toca una entidad que usan todas y cambia qué responde un conflicto.
  - **Qué tiene que resolver ese MR:** el campo `@Version private long version`, primitivo como en `Equipo`, porque Spring Data trataría como nueva una fila con `Long` en `null`; cómo se agrega la columna con filas existentes, que con `NOT NULL` y `ddl-auto: update` falla; un manejador en ms-observaciones, porque hoy el conflicto daría 500, que responda 409 `MODIFICACION_CONCURRENTE`, ampliando A.4, que hoy lo describe solo para ms-equipamiento; y un test de concurrencia real contra PostgreSQL.
  - **La reevaluación no tendría que cambiar:** el conflicto llegaría al `catch` de cada reserva, y se reintentaría en la pasada siguiente.

## Alternativas

- **`TransactionTemplate` en una sola clase** (punto 1): evita la segunda clase, pero el código no se parece a nada del servicio, que usa `@Transactional` en todos lados.
- **Una sola transacción para toda la pasada** (punto 1): un error en una reserva desharía a todas, y B no podría reasignar en transacciones separadas.
- **Poner las consultas en `ReservaRepository`** (punto 3): repite en otro paquete qué estados son "activos", y va contra la regla 4 de CLAUDE.md.
- **Consultar el equipo por cada reserva** (punto 4): más llamadas remotas para el mismo dato, y con ms-equipamiento caído cada reserva esperaría sus reintentos.
- **Llamar a `procesarEquipoNoOperativo` dentro de la transacción de la reserva** (punto 4): uniría las reasignaciones de todas las reservas del equipo en una sola transacción, contra el dominio §8.
- **`pasarAReacomodo` + `reintentar` en lugar de `procesarEquipoNoOperativo`** (punto 4): no aplicaría R20, que es parte del proceso C, paso 6.
- **Guardar el umbral de viento o el último estado en la reserva** (punto 4): columnas nuevas para un dato que es de ms-equipamiento (dominio §4).
- **Evaluar R11 sin el viento si ms-equipamiento no responde** (punto 4): podría confirmar una reserva sin una parte de la regla, contra "nunca se confirma sin verificar".
- **Usar `evaluar` siempre** (punto 5): el motivo está en el punto.
- **Un método nuevo en `Reserva` para cambiar solo las advertencias** (punto 6): cambia un contrato de A.6 para algo que se resuelve con las firmas que hay.
- **Dejar la reserva exactamente igual con Open-Meteo caído** (punto 7): contradice el dominio §8, y el socio no se enteraría.
- **Reconocer el alcance por el último veredicto** (punto 7): la precedencia de A.6 lo puede esconder detrás de `CIELO_SIN_VERIFICAR`.
- **No avisar al confirmar** (punto 9): el socio solo se enteraría consultando, y al crearla sí se le avisa.
- **`>=` en el cierre automático, como C.9** (punto 10): contradice el dominio y la decisión 0008, punto 4.
- **Una propiedad nueva para apagar la tarea en los tests** (punto 12): un parámetro que no está en A.7, y Spring ya tiene un valor para eso.

## Consecuencias

- **A:** quita `@Lazy` de `NochePublicaService` al integrar la real (punto 11) y agrega el método de R20 (pendientes). Usa `evaluarNochesProximas` y `finalizarNochesTerminadas` tal como están: la reevaluación solo los invoca.
- **B:** quita `@Lazy` de `ReasignacionService` al integrar la real (punto 11). `reintentar(reserva)` recibe una entidad administrada dentro de una transacción de D, y lo que falle ahí hace rollback de esa reserva. `procesarEquipoNoOperativo` y `cerrarAutomaticamente` se llaman sin transacción abierta, así que B maneja la de cada reserva. Lo prueba `ReevaluacionTransaccionTest`. `CierreAutomaticoTest`, `CierreFlujoTest`, `CierreSesionPersistenciaTest` y `CierreSinSociosClientTest` escriben reservas con `@SpringBootTest`, así que también tienen que llevar `reevaluacion.cron=-` (punto 12). Son de B: D lo acuerda con B.
- **C:** `evaluarClima` y `evaluarCielo` no se cambian. Si R11 rechaza, hoy no informa `RIESGO_ROCIO`, así que esa advertencia se quita aunque la humedad siga alta; es coherente con cómo evalúa C, y no se corrige en esta tarea. Un rechazo ahora sí se guarda: `evaluacion_motivo` admite 255 caracteres, y los motivos de hoy entran.
- **D:** escribe las adiciones en `docs/contratos/interfaces-observaciones.md`. Sus tests que escriben reservas con `@SpringBootTest` llevan `reevaluacion.cron=-`. La conexión a la base queda retenida durante las llamadas externas, como en `modificar` y `cancelar`; acá es una sola a la vez, porque la tarea corre en un hilo.
- En el grafo del plan 1 no hay flechas nuevas hacia otras integrantes: la reevaluación usa `EvaluadorFactibilidad` y `FactibilidadProperties` (F), `ReasignacionService` y `CierreService` (CI), `NochePublicaService` (N), `EquipamientoClient` (EQ) y `AvisoService` (AV), más `ReservaConsultas`, que es de D.
- `docs/plan-v2.md` no se edita, como en las decisiones 0013 y 0014: estas adiciones completan A.6 sin cambiar ningún nombre ni firma.
