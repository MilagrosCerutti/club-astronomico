# Proceso B · Reevaluación horaria

Escribe: Trinidad Sivoff (A) · Revisa: Valentina Bolaño (D) (plan 7.4) · Código de `develop` al 17/11/2026 (`8116009`, con el MR !92 de D y el MR !93 de A, que separa los dos WARN de la revisión de equipos de las noches) · Tarea: A.6 · Cómo se escribió: `docs/integrantes/a/15-proceso-b.md`

Recorrido de punta a punta del proceso B del dominio (§6, pasos 1 a 7): la tarea que, una vez por hora, revisa las reservas y las noches públicas sin que nadie lo pida. Sigue una pasada por `ReevaluacionTarea` → `ReevaluacionService` → `ReevaluadorReserva`, en el orden de `0017-reevaluacion-horaria.md`, punto 2. Cada paso nombra la clase y el método que lo hacen, para seguirlo con el código abierto.

**La idea en una frase:** una reserva se hace hasta 30 días antes y, mientras tanto, el pronóstico cambia, un equipo se rompe o una API caída vuelve a responder. La pasada completa lo que faltaba verificar, cancela sin penalidad cuando corresponde, nunca cancela por falta de datos, y además dispara lo que no le toca hacer a ella: la reasignación y el cierre automático (B) y las noches (A).

## Piezas

Rutas: `ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/…`. La columna "Paso" es el de la pasada (0017, punto 2), que se explica en la sección siguiente.

| Pieza | Paquete | Dueña | Qué hace en el proceso B | Paso |
|---|---|---|---|---|
| [`ReevaluacionTarea`](../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/reevaluacion/ReevaluacionTarea.java) | `reevaluacion/` | D | Tiene el `@Scheduled(cron = "${reevaluacion.cron}")`. Solo llama a `ReevaluacionService.ejecutar` | Disparo |
| [`ReevaluacionConfig`](../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/reevaluacion/ReevaluacionConfig.java) | `reevaluacion/` | D | `@EnableScheduling`, fuera de la clase principal | Disparo |
| [`ReevaluacionService`](../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/reevaluacion/ReevaluacionService.java) | `reevaluacion/` | D | Orquesta la pasada, sin transacción: toma un solo `ahora`, corre los pasos protegidos con `paso(...)`, revisa los equipos, reintenta los reacomodos y deja la línea de V7 del cierre automático | 1 a 5 |
| [`ReevaluadorReserva`](../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/reevaluacion/ReevaluadorReserva.java) | `reevaluacion/` | D | Una sola reserva: R16, o cielo, clima y advertencias. La cambia en memoria y la guarda y avisa al final, en una transacción corta | 1 y 3 |
| [`ReevaluacionProperties`](../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/reevaluacion/ReevaluacionProperties.java) | `reevaluacion/` | D | `reevaluacion.cancelacion-clima-horas` (R14). Sin la clave, el servicio no arranca | 3 |
| `ReservaConsultas` y `ReservaComandos` | `reserva/` | D | Las lecturas de la pasada (`reacomodosEmpezados`, `equiposConReservasFuturas`, `futurasActivas`, `pendientesDeCierre`, `buscarPorId`) y el guardado | 1 a 4 |
| `Reserva` y los `Estado…` | `reserva/` | D | Las transiciones del State: `cancelar`, `confirmar`, `registrarEvaluacion` | 1 y 3 |
| `AvisoService` | `aviso/` | D | El aviso al socio (y la línea "Aviso al socio …" en el log) | 1 y 3 |
| [`EquipamientoClientImpl`](../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/cliente/equipamiento/EquipamientoClientImpl.java) y `EquipamientoHttp` | `cliente/equipamiento/` | B | `GET /internal/equipos/{id}`, con reintentos y circuit breaker. Lo que queda sin respuesta lo traduce a `ServicioNoDisponibleException` | 2 y 5 |
| [`TokenInterceptor`](../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/config/TokenInterceptor.java) y `ClientesHttpConfig` | `config/` | B | Eligen el token de cada llamada (en la pasada no hay persona: `club-servicio`) y ponen los timeouts de 3 s | 2 y 5 |
| [`EvaluadorFactibilidadImpl`](../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/factibilidad/EvaluadorFactibilidadImpl.java) (`EvaluadorFactibilidad`) | `factibilidad/` | C | `evaluarCielo` (Horizons y cálculo local) y `evaluarClima` (Open-Meteo). Una falla externa la convierte en un veredicto `…_SIN_VERIFICAR`, no en una excepción | 3 y 5 |
| [`ReasignacionServiceImpl`](../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/reasignacion/ReasignacionServiceImpl.java) (`ReasignacionService`) | `reasignacion/` | B | `procesarEquipoNoOperativo(equipoId)` y `reintentar(reserva)` | 2 y 3 |
| [`CierreServiceImpl`](../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/cierre/CierreServiceImpl.java) (`CierreService`) | `cierre/` | B | `cerrarAutomaticamente(ahora)` | 4 |
| [`NochePublicaServiceImpl`](../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/noche/NochePublicaServiceImpl.java) (`NochePublicaService`) | `noche/` | A | `evaluarNochesProximas()` (revisión de equipos, R20 y R19) y `finalizarNochesTerminadas()` | 5 |

**Lo que no participa:** el Gateway y Keycloak como puerta de entrada. La pasada no es un pedido HTTP: nadie la llama desde afuera, y no hay ningún JWT de persona.

## Cuándo corre y quién la dispara

- **El cron:** `reevaluacion.cron` vale `0 0 * * * *` en `reservas.yml`, es decir, en el segundo 0 del minuto 0 de cada hora (Anexo A.7). En el perfil `demo` vale `0 * * * * *`, cada minuto, para ver las transiciones sin esperar (plan 8.5); ese es el valor por defecto de `DEMO_REEVALUACION_CRON`, que `docker-compose.demo.yml` pasa como `REEVALUACION_CRON` y se puede cambiar antes del `up`.
- **El hilo:** Spring la corre en `scheduling-1`, sin pedido HTTP ni persona autenticada. Por eso no pasa por el Gateway ni por `SeguridadConfig`, y por eso sus llamadas a otros servicios salen con el token de servicio (sección [Qué token viaja en cada llamada](#qué-token-viaja-en-cada-llamada)).
- **Una pasada por vez:** hay un solo hilo de tareas. Si una pasada tarda más que el intervalo, la siguiente espera; no se superponen (documento 05 de D, sección 17).
- **Por qué dos clases para disparar y orquestar:** `ReevaluacionTarea` separa "cuándo corre" de "qué hace". Así `ReevaluacionService` se prueba llamando a `ejecutar()`, sin esperar al reloj (documento 05, sección 6).
- **Por qué `@EnableScheduling` está en `ReevaluacionConfig`:** los `@WebMvcTest` y `@DataJpaTest` no cargan esa configuración, así que la tarea no corre en ellos. Los `@SpringBootTest` que escriben reservas la apagan con `reevaluacion.cron=-`, el valor con el que Spring desactiva un `@Scheduled`: si no, un test que corre justo a la hora en punto podría ver cambiar sus reservas (0017, punto 12).

## Una pasada, paso por paso

`ReevaluacionService.ejecutar()` toma **un solo `ahora`** del `Clock` y corre los pasos en el orden de la 0017, punto 2. Así una reserva no cambia de ventana a mitad de la pasada.

| Paso (0017, punto 2) | Dominio, proceso B | Método de `ReevaluacionService` | Bloque `paso(...)` |
|---|---|---|---|
| 1. Reacomodos con el turno empezado | Paso 5 (R16) | `cancelarReacomodosVencidos(ahora)` | "cancelar los reacomodos vencidos" |
| 2. Estado de los equipos | Paso 1 | `revisarEquipos(ahora)`, que devuelve el mapa `operativos` | "revisar los equipos" |
| 3. Cada reserva futura | Pasos 1 a 4 | `reevaluarReservasFuturas(ahora, operativos)` → `reevaluarUna` | "reevaluar las reservas futuras" |
| 4. Cierre automático | Paso 6 | `cerrarAutomaticamente(ahora)` | "cerrar automáticamente" |
| 5. Noches | Paso 7 | `noches.evaluarNochesProximas()` y `noches.finalizarNochesTerminadas()` | Uno para cada método |

`paso(nombre, accion)` envuelve cada bloque en un `try`. Si un bloque falla (por ejemplo, porque no se puede leer la base), escribe el WARN `No se pudo <nombre> en esta reevaluación` y sigue con el siguiente. Dentro de cada bloque, además, cada reserva o cada equipo tiene su propio `try`: un error en una no corta las demás. En el código son seis bloques: los cinco pasos, con las noches en dos ([ReevaluacionService.java:64-74](../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/reevaluacion/ReevaluacionService.java#L64-L74)). El mapa `operativos` es una variable local de `ejecutar`: el bloque de los equipos lo llena y el de las reservas futuras lo recibe. Si falla el de los equipos, el mapa llega vacío: no se evalúa ninguna CONFIRMADA ni CONDICIONAL, pero las REACOMODO_PENDIENTE se reintentan igual (MR !79 de D; se retoma en la sección de diferencias, más abajo).

### Paso 1 · Reacomodos vencidos (R16)

1. `ReservaConsultas.reacomodosEmpezados(ahora)`: los ids de las REACOMODO_PENDIENTE con `inicio <= ahora`, por inicio e id.
2. Por cada uno, `ReevaluadorReserva.cancelarReacomodoVencido(id)`:
   - vuelve a leer la reserva y la toca **solo si sigue en REACOMODO_PENDIENTE**. Si mientras tanto se reasignó o la canceló el socio, no hace nada;
   - `reserva.cancelar(EQUIPO_NO_DISPONIBLE)`, por el State;
   - guarda y avisa: "Tu reserva se canceló sin penalidad porque no se pudo reasignar a otro equipo antes del inicio del turno".
3. **Sin penalidad:** no llama a ms-socios. No hay ninguna llamada remota, así que este paso funciona aunque estén caídos todos los demás servicios.

Esta cancelación es de D, no de la reasignación: `reintentar` de B no hace nada si el turno ya empezó (0018, punto 11).

### Paso 2 · Estado de los equipos (red de seguridad)

`revisarEquipos(ahora)` ([ReevaluacionService.java:181-197](../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/reevaluacion/ReevaluacionService.java#L181-L197)):

1. `ReservaConsultas.equiposConReservasFuturas(ahora)`: los equipos, sin repetir y ordenados, de las CONFIRMADA o CONDICIONAL con `inicio > ahora`. Las REACOMODO_PENDIENTE no entran: se reintentan en el paso 3.
2. Por cada equipo, **una sola consulta** a ms-equipamiento: `EquipamientoClient.obtenerEquipo(id)` → `GET /internal/equipos/{id}`. Así, con ms-equipamiento caído, cada equipo espera sus reintentos una vez y no una vez por reserva (0017, punto 4).
3. Según la respuesta:
   - **OPERATIVO:** se guarda en un mapa `operativos`, solo en memoria y solo durante esta pasada. El paso 3 lo usa para saber el umbral de viento del equipo;
   - **no operativo:** `ReasignacionService.procesarEquipoNoOperativo(equipoId)`, sin ninguna transacción abierta, porque cada reserva se reasigna en la suya (dominio §8). Si lanza, por cualquiera de sus tres causas (falla una reserva, falla la consulta final de la 0029 o falla `quitarEquipo`), WARN `No se terminó de procesar el equipo N: lo que ya se guardó queda así, y sus reservas activas y sus noches se vuelven a revisar en las pasadas siguientes` ([ReevaluacionService.java:214-221](../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/reevaluacion/ReevaluacionService.java#L214-L221)). La causa queda en el stack trace (documento 15 de D, sección 4);
   - **no responde:** WARN `No se pudo revisar el equipo N: sus reservas quedan como estaban en esta reevaluación`. No se asume que se rompió, y el equipo no entra en `operativos` (dominio §8, "se sigue con el último estado conocido"; 0017, punto 4).

**Qué hace `procesarEquipoNoOperativo`:** es la misma reasignación que dispara el evento de ms-equipamiento. Está contada en [`proceso-c.md`](proceso-c.md), flujo 2: por cada reserva futura del equipo, primero decide sin transacción y después aplica en una transacción por reserva. **Lo que hace hoy el código, después de la 0029:** al terminar con las reservas, vuelve a consultar el equipo. Si volvió a estar operativo, no llama a `quitarEquipo` y escribe `El equipo N volvió a estar operativo: no se quita de sus noches`. Solo si sigue sin estar operativo aplica R20 a sus noches ([ReasignacionServiceImpl.java:85-89](../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/reasignacion/ReasignacionServiceImpl.java#L85-L89)). El 2.7 de `proceso-c.md` todavía lo describe como una limitación.

### Paso 3 · Cada reserva futura (pasos 1 a 4 del dominio)

1. `ReservaConsultas.futurasActivas(ahora)`: los ids de las CONFIRMADA, CONDICIONAL o REACOMODO_PENDIENTE con `inicio > ahora`, por inicio e id. Se lista **después** del paso 2, porque la reasignación pudo cambiar el estado de algunas.
2. Por cada una, `reevaluarUna`, que la lee **sin transacción** con `buscarPorId`:
   - **sigue en REACOMODO_PENDIENTE:** `ReasignacionService.reintentar(reserva)`, ahí mismo y sin transacción de D. B abre la suya y relee la reserva para ver si cambió mientras consultaba (0018, punto 6; 0017, punto 4). Los pasos 2 a 4 del dominio no se le aplican;
   - **cualquier otro caso:** `ReevaluadorReserva.reevaluar(id, operativos, ahora)`.
3. `reevaluar` vuelve a leer la reserva y decide por su estado actual:
   - CONFIRMADA o CONDICIONAL **con su equipo en `operativos`**: se evalúa (abajo);
   - CONFIRMADA o CONDICIONAL con un equipo que no está en `operativos` (no respondió, o se acaba de reasignar a uno que no estaba en la lista): no se toca en esta pasada. Sin el equipo no se conoce su umbral de viento (0017, punto 4). Si se reasignó, el viento con el umbral nuevo se revisa en la pasada siguiente (proceso C, paso 6);
   - REACOMODO_PENDIENTE, CANCELADA o FINALIZADA: cambió desde que se listó, y no se toca.

**La evaluación** (`ReevaluadorReserva.evaluar`, [123-152](../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/reevaluacion/ReevaluadorReserva.java#L123-L152)) se hace en memoria, sin transacción, con un `ContextoEvaluacion` armado con el objeto, el sitio, la franja y el umbral de viento del equipo:

1. **Cielo, solo si falta (paso 2 del dominio).** Se llama a `evaluarCielo` solo para una CONDICIONAL con `CIELO_SIN_VERIFICAR`. A una CONFIRMADA no se le vuelve a pedir: la posición de los astros no cambia, y si Horizons estuviera caído quedaría `CIELO_SIN_VERIFICAR` sobre una reserva ya verificada (0017, punto 5).
   - `NO_FACTIBLE`: registra la evaluación, cancela con `NO_VIABLE` y avisa "Tu reserva se canceló sin penalidad porque el cielo no permite la observación en ese turno". No sigue con el clima.
   - `CIELO_SIN_VERIFICAR` (Horizons sigue sin responder): el cielo sigue pendiente, y se evalúa igual el clima.
   - `FACTIBLE`: el cielo queda verificado.
2. **Clima, siempre (paso 3 del dominio).** `evaluarClima`, y un `switch` sobre el veredicto. Las advertencias de clima se recalculan en cada evaluación (C.5):

   | Veredicto del clima | CONDICIONAL | CONFIRMADA |
   |---|---|---|
   | `FACTIBLE` | Si el cielo ya está verificado, **pasa a CONFIRMADA** (`confirmar`) y avisa "Tu reserva quedó confirmada". Si falta el cielo, sigue CONDICIONAL y el veredicto guardado es `CIELO_SIN_VERIFICAR`, por la precedencia de A.6 | Sigue CONFIRMADA, con las advertencias del clima de ahora (por ejemplo, `RIESGO_ROCIO`) |
   | `NO_FACTIBLE` (R11 no se cumple) | **R14.** Suma `CLIMA_DESFAVORABLE`. Si `inicio - ahora <= 24 h`, inclusivo, registra la evaluación, **cancela con `CLIMA`** y avisa. Si faltan más de 24 h, solo advierte | Igual |
   | `CLIMA_FUERA_DE_ALCANCE` | Sigue CONDICIONAL, sin advertencias de clima (C.5). Si faltaba el cielo, conserva `CIELO_SIN_VERIFICAR` | No cambia: no hubo evaluación del clima que permita recalcular nada (0017, punto 8) |
   | `CLIMA_SIN_VERIFICAR` (Open-Meteo no respondió) | **Nunca cancela.** Mantiene la última evaluación, conserva las advertencias de clima que tenía y suma `ESTADO_NO_CONFIRMADO`, salvo que el turno esté fuera del alcance (`fin > ahora + 16 días`). Si el cielo se acaba de verificar en esta pasada, guarda el resultado nuevo | Igual (dominio §8; 0017, punto 7) |

   Que `evaluarClima` devuelva `CIELO_SIN_VERIFICAR` no puede pasar: el `switch` lanza `IllegalStateException`, y esa reserva queda como estaba.
3. **Avisos (paso 4 del dominio).** Cada reserva recibe como máximo un aviso por pasada (0017, punto 9):
   - si cambió el estado (confirmada o cancelada), el aviso del cambio;
   - si no, y cambió el conjunto de advertencias, "Cambiaron las advertencias de tu reserva: …", con una frase por advertencia, unidas con comas y con "y" antes de la última, por ejemplo "Cambiaron las advertencias de tu reserva: pronóstico desfavorable que todavía puede cambiar" (MR !92 de D). Si ya no queda ninguna, "Tu reserva ya no tiene advertencias";
   - si no cambió nada, ninguno. Así el socio no recibe el mismo aviso cada hora (C.5).

   El aviso al pasar a CONFIRMADA **no está escrito en el dominio**: lo decide la 0017, punto 9, porque es un cambio de estado que el socio tiene que poder ver.
4. **Guardar siempre y avisar solo si cambió, en una transacción corta** (`guardarYAvisar`, [113-120](../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/reevaluacion/ReevaluadorReserva.java#L113-L120); 0020, punto 5). Toda reserva que se evaluó pasa por `guardarYAvisar`, haya cambiado o no. Un `TransactionTemplate` hace `ReservaComandos.guardar` y, recién si pasó y hay un aviso (punto 3), `AvisoService.avisarSocio`. Si el aviso falla, el rollback deshace el guardado.
   - **Cuándo sale el UPDATE,** *leído del código, sin prueba*: en el caso típico sale aunque no cambien ni el estado ni las advertencias, porque cada evaluación del clima trae un `evaluadoEn` nuevo ([EvaluadorFactibilidadImpl.java:257](../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/factibilidad/EvaluadorFactibilidadImpl.java#L257)), y con él sube `@Version`. No sale cuando no queda nada que escribir: una CONFIRMADA con `CLIMA_FUERA_DE_ALCANCE`, que no registra nada, y una reserva con Open-Meteo caído y las mismas advertencias, que conserva la última evaluación con su `evaluadoEn` ([ReevaluadorReserva.java:247-249](../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/reevaluacion/ReevaluadorReserva.java#L247-L249)). Ningún test mira `@Version` en este caso (documento 15 de D, sección 3).
   - **Si otro pedido cambió la reserva mientras se consultaba el clima** (por ejemplo, el socio la canceló), `@Version` rechaza el guardado antes del aviso. `ReevaluacionService` lo atrapa aparte y escribe un INFO sin stack trace: `La reserva N cambió mientras se reevaluaba: queda como la dejó el otro cambio y se revisa en la pasada siguiente`.
   - Cualquier otro error: WARN `La reserva N queda como estaba en esta reevaluación`, y sigue con la siguiente.

**Nunca se llama a `dejarCondicional`** (0008, punto 6): una CONFIRMADA solo sigue CONFIRMADA, se cancela o pasa a reacomodo.

### Paso 4 · Cierre automático

El cierre es de B. `ReevaluacionService.cerrarAutomaticamente(ahora)` ([83-110](../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/reevaluacion/ReevaluacionService.java#L83-L110)) lo envuelve para dejar una línea por reserva cerrada (criterio V7; documento 10 de D, 4.4):

1. **Antes:** `ReservaConsultas.pendientesDeCierre(ahora)` lista los ids de las CONFIRMADA o CONDICIONAL que ya terminaron. Lista con `ahora` y no con `ahora - 24 h`, para no repetir el parámetro de B. Si falla, WARN y lista vacía: el cierre corre igual.
2. **La llamada:** `CierreService.cerrarAutomaticamente(ahora)`, **sin transacción propia** (0015, punto 11). Si D abriera una, la de B se sumaría a ella: un fallo desharía toda la pasada, y la relectura de B devolvería lo que JPA ya tiene en memoria.
3. **Después:** relee cada id y, por cada una que quedó FINALIZADA con `cierreAutomatico`, escribe INFO `Reserva N cerrada automáticamente, sin horas ni inasistencia`.

**Qué hace B,** contado en [`proceso-c.md`](proceso-c.md), flujo 3: toma las CONFIRMADA o CONDICIONAL con `fin < ahora - 24 h`, estricto, y cierra cada una en su transacción. La relee, llama a `finalizarAutomaticamente()` (FINALIZADA con `cierreAutomatico: true`) y la guarda. No registra horas ni inasistencia, no avisa y no llama a ningún otro servicio: la omisión fue del cierre, no del socio (dominio, proceso B, paso 6). Una REACOMODO_PENDIENTE no se cierra. **Lo que hace hoy el código:** si la reserva ya no está pendiente, INFO `La reserva N ya no está pendiente de cierre`. Si choca por versión con otro cambio, por ejemplo un cierre manual, también es INFO (`La reserva N cambió mientras se cerraba automáticamente: …`), no WARN ([CierreServiceImpl.java:54-57](../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/cierre/CierreServiceImpl.java#L54-L57)). Solo los demás errores son WARN, y esa reserva se reintenta en la pasada siguiente. El flujo 3 de `proceso-c.md` todavía dice que el choque de versión sale como WARN.

**Por qué no se cruza con el cierre manual:** el manual acepta hasta `fin + 24 h`, inclusivo (R15), y el automático toma `fin < ahora - 24 h`, estricto. Una reserva que terminó hace exactamente 24 h se cierra en la pasada siguiente (0008, punto 4; 0017, punto 10).

### Paso 5 · Noches públicas (A)

Son dos bloques, uno por método de `NochePublicaService`. Los dos leen el `Clock` por su cuenta: sus firmas del Anexo A.6 no reciben `ahora`.

**`evaluarNochesProximas()`** ([NochePublicaServiceImpl.java:132-231](../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/noche/NochePublicaServiceImpl.java#L132-L231); 0028, puntos 1, 3 y 4):

1. **Revisión de equipos (R20 como red de seguridad).** Toma los equipos, sin repetir, de las noches PROGRAMADAS con `fin > ahora`, que incluyen las que están en curso (0028, punto 10). Consulta cada uno una vez a ms-equipamiento:
   - si no está operativo, `quitarEquipo(equipoId)`: R20, una transacción con bloqueo por noche. Si era el último equipo, la noche pasa a CHARLA sin bajar el cupo, y se avisa a las inscripciones CONFIRMADA y EN_ESPERA. Si no, baja el cupo, y las confirmadas que quedan afuera vuelven al principio de la lista de espera; se avisa solo a ellas (0028, puntos 8 y 9). Si `quitarEquipo` lanza porque falló alguna de sus noches, WARN `No se terminó de quitar el equipo N de sus noches: las que ya se guardaron quedan así, y las demás se vuelven a revisar en las pasadas siguientes` ([180-183](../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/noche/NochePublicaServiceImpl.java#L180-L183)). `quitarEquipo` no se corta en la que falla: sigue con las demás y lanza al final. Por eso todas las noches que no fallaron, antes o después de la que falló, quedan con R20 aplicada: sin el equipo, o en CHARLA si era el último, cada una en su transacción. La que falló sigue PROGRAMADA con el equipo, así que la pasada siguiente repite `quitarEquipo` (0028, puntos 8 y 11);
   - si no responde, se saltea en esta pasada, sin asumir que se rompió, con el WARN `No se pudo revisar el equipo N: sus noches quedan como estaban en esta pasada` ([170-173](../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/noche/NochePublicaServiceImpl.java#L170-L173)). No se llamó a `quitarEquipo`, así que ninguna noche cambió (0028, punto 4).

   Las dos fallas se atrapan por separado, con el mismo criterio que la revisión de equipos de las reservas (documento 15 de D, sección 4; documento 20 de A).

   Cubre también a los equipos que no tienen reservas futuras, que el paso 2 no ve (0028, punto 1).
2. **R19.** Vuelve a leer las noches, para ver lo que cambió R20. Evalúa las PROGRAMADAS sin `climaEvaluado` con `ahora < inicio` e `inicio - ahora <= noches.evaluacion-clima-horas` (24 h; 0028, punto 5):
   - si falta el dato de alguno de sus equipos, esa noche no se evalúa en esta pasada;
   - si no, `evaluarClima` sin objeto, con el sitio por defecto y el umbral de viento más bajo entre sus equipos;
   - con la noche bloqueada, y solo si sigue igual: `FACTIBLE` la marca evaluada, `NO_FACTIBLE` la pasa a CHARLA y avisa, y cualquier otro veredicto avisa una sola vez que el clima no está confirmado. Una noche nunca pasa a CHARLA sin un `NO_FACTIBLE` (0028, puntos 6 y 7).

**`finalizarNochesTerminadas()`** ([242-250](../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/noche/NochePublicaServiceImpl.java#L242-L250)): las PROGRAMADAS o en CHARLA con `fin <= ahora` pasan a FINALIZADA, una transacción por noche. No se avisa (0028, punto 10).

Una noche que falla se registra con un WARN, y se sigue con las demás (0028, punto 11).

### Por qué en este orden, y quién abre cada transacción

- **R16 va primero y no se cruza con el paso 3:** los reacomodos vencidos son `inicio <= ahora` y las futuras `inicio > ahora`, con el mismo `ahora`. Una reserva cae en una sola de las dos listas (0017, punto 2).
- **Los equipos van antes de listar las reservas:** la reasignación cambia el estado de las reservas, y la lista del paso 3 tiene que ver ese cambio. *Leído del código, sin prueba:* las REACOMODO_PENDIENTE de un equipo que el paso 2 encuentra no operativo se reintentan dos veces en la misma pasada: una dentro de `procesarEquipoNoOperativo`, que recorre todas las reservas activas del equipo, y otra en el paso 3, que las vuelve a listar. Pasa con la reserva que el paso 2 acaba de dejar pendiente y, **en cada pasada,** con las pendientes de un equipo que todavía tiene otra reserva CONFIRMADA o CONDICIONAL. El resultado no cambia: se repiten las consultas y el WARN. D lo deja como limitación conocida (documento 15 de D, sección 17).
- **El cierre va después de las reservas futuras y antes de las noches,** y sin transacción (0015, punto 11). No comparte reservas con los pasos 1 a 3: esos miran turnos que no empezaron o reacomodos, y el cierre mira turnos terminados hace más de 24 h.
- **Las noches van al final:** no dependen de nada de lo anterior.
- **"Un solo `ahora`"** vale para los pasos de D y para el cierre, que lo recibe como parámetro. La reasignación (B) y las noches (A) leen el `Clock` por su cuenta.

Las llamadas remotas (ms-equipamiento, ms-socios, Horizons y Open-Meteo) van siempre **fuera** de una transacción. Las transacciones son cortas y de una sola reserva o noche:

| Qué | Transacción | De quién |
|---|---|---|
| `ReevaluacionService` (toda la pasada) | Ninguna | D (0017, punto 1) |
| R16, o cielo y clima de una reserva | Una corta por reserva, solo para guardar y avisar (`TransactionTemplate`) | D (0020, punto 5) |
| Reasignación de una reserva | Una por reserva, en `aplicar` | B (0018, punto 6) |
| Cierre automático | Una por reserva | B (0015, punto 11) |
| R20, R19 y finalizar | Una por noche, que empieza con `buscarBloqueada` | A (0028, punto 2) |

## Qué token viaja en cada llamada

En el realm `club` hay dos clientes de Keycloak (plan 2.2): `club-web`, para las personas, y `club-servicio`, para los servicios, con client credentials. La cuenta de servicio de `club-servicio` tiene el rol SERVICIO. **En la pasada no hay ninguna persona:** no hay un JWT que reenviar.

**Quién elige el token: `TokenInterceptor`** (B, decisión 0006, punto 2). Va en los dos `RestClient` de `ClientesHttpConfig`, el de ms-socios y el de ms-equipamiento ([TokenInterceptor.java:50-55](../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/config/TokenInterceptor.java#L50-L55)):
- en un `GET` **con una persona** en el `SecurityContextHolder` (`JwtAuthenticationToken`), reenvía el JWT de esa persona. Es lo que pasa en el proceso A;
- en **cualquier otro caso**, pide el token de `club-servicio`. En `scheduling-1` el contexto de seguridad está vacío, así que **en la pasada todas las llamadas salen con el token de servicio, también los `GET`**.

**Cómo se consigue ese token** ([ClientesHttpConfig.java:78-108](../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/config/ClientesHttpConfig.java#L78-L108)):
- `AuthorizedClientServiceOAuth2AuthorizedClientManager` lo guarda en memoria y lo reutiliza hasta 60 s antes de que venza. Esos 60 s son el `clockSkew` por defecto del proveedor de client credentials de Spring (`ClientCredentialsOAuth2AuthorizedClientProvider`), que `ClientesHttpConfig` no cambia ([83-85](../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/config/ClientesHttpConfig.java#L83-L85)); `proceso-c.md`, fila Keycloak, dice lo mismo. El gestor por defecto de Spring lo guardaría en la sesión del pedido HTTP, y en una tarea programada no hay pedido: fallaría;
- se guarda a nombre de un dueño fijo, `ms-observaciones` (la constante `SERVICIO`, [TokenInterceptor.java:34](../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/config/TokenInterceptor.java#L34)): hay un solo token de servicio para todo el servicio;
- Keycloak lo emite por 300 s (`accessTokenLifespan` en `infra/keycloak/realm-club.json`), así que se reutiliza unos 4 minutos (240 s). Cuando hay que pedir uno nuevo, el pedido a Keycloak también tiene timeouts de 3 s (decisión 0006, punto 9).

| # | Llamada | Paso | Token | Por qué |
|---|---|---|---|---|
| 1 | El disparo de la tarea | — | Ninguno | No es un pedido HTTP: lo dispara el `@Scheduled` |
| 2 | ms-observaciones → ms-equipamiento `GET /internal/equipos/{id}` (`revisarEquipos`) | 2 | `club-servicio` | Es un `GET` sin persona. El endpoint pide un token válido de cualquier rol (`isAuthenticated()`, [EquipoInternoController.java:37](../../ms-equipamiento/src/main/java/ar/edu/utn/frc/club/equipamiento/equipo/EquipoInternoController.java#L37)) |
| 3 | La reasignación lanzada desde la pasada (`procesarEquipoNoOperativo` y `reintentar`): `GET /internal/equipos/{id}`, `GET /internal/equipos?tipo=&aptitud=&estado=OPERATIVO` y `GET /internal/socios/{sub}/elegibilidad?habilitacion=` | 2 y 3 | `club-servicio` | La reasignación corre solo desde el evento y desde la reevaluación, nunca dentro del pedido de una persona (0015, punto 13; 0018, punto 12). ms-socios acepta SERVICIO para cualquier `sub`, y a un SOCIO solo para el suyo ([ElegibilidadInternoController.java:38](../../ms-socios/src/main/java/ar/edu/utn/frc/club/socios/elegibilidad/ElegibilidadInternoController.java#L38)) |
| 4 | Noches: `GET /internal/equipos/{id}` en la revisión de equipos | 5 | `club-servicio` | Usa el mismo `EquipamientoClient`, en el mismo hilo sin persona |
| 5 | Horizons y Open-Meteo | 3 y 5 | Ninguno | Son APIs públicas. Sus `RestClient` (de C, en `externo/`) no tienen el interceptor ni ponen `Authorization`. No se manda el token del club a un tercero (`proceso-a.md`, "Token que viaja en cada llamada") |
| 6 | La base: las listas, guardar, los avisos, R16, el cierre automático, R20, R19 y finalizar | 1 a 5 | Ninguno: el usuario de base del esquema `observaciones` | No son llamadas HTTP: son lecturas y escrituras de ms-observaciones (documento 05 de D, sección 8) |

**El Gateway no aparece en ninguna fila.** Las llamadas a `/internal/**` van directo por la red interna de Docker (`clientes.yml`: `http://ms-equipamiento:8082` y `http://ms-socios:8081`), y el Gateway no tiene ruta para ese prefijo (Anexo A.1). Aun así, cada servicio exige un JWT válido.

**El punto para el oral:** es el mismo código y la misma llamada que en el proceso A, y el token es otro. Lo que cambia es quién está en el hilo. En la creación de una reserva, el `GET` del equipo lleva el JWT del socio. En la pasada no hay socio, y lleva el de `club-servicio`. Por eso la reasignación nunca corre dentro del pedido de una persona: con el token de un socio, la elegibilidad de las reservas de otros socios daría 403 (0015, punto 13).

## Qué pasa si cae cada API o servicio

"Cae" quiere decir que no responde: el contenedor está detenido, la conexión se rechaza, no contesta dentro del timeout o responde 5xx. Los dos principios son los del dominio §8: **nunca se confirma algo que no se pudo verificar, y nunca se cancela una reserva solo por falta de datos.**

**Antes de rendirse, cada llamada reintenta** (Anexo A.7):
- **ms-socios y ms-equipamiento** (`clientes.yml`, de B): hasta 4 intentos, con esperas de 0,5, 1 y 2 s, y 3 s de timeout por intento. El circuito se abre con el 50 % de fallas en una ventana de 10 llamadas, y queda abierto 30 s. Lo que queda, `EquipamientoClientImpl` y `SociosClientImpl` lo traducen a `ServicioNoDisponibleException`, y la pasada decide qué hacer.
- **Horizons y Open-Meteo** (`factibilidad.yml`, de C): los mismos valores. La diferencia es que el evaluador **no lanza**: atrapa la falla y devuelve `CIELO_SIN_VERIFICAR` o `CLIMA_SIN_VERIFICAR` ([EvaluadorFactibilidadImpl.java:112-116](../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/factibilidad/EvaluadorFactibilidadImpl.java#L112-L116) y [149-152](../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/factibilidad/EvaluadorFactibilidadImpl.java#L149-L152)). También con el circuito abierto.
- **Las cachés:** las efemérides de Horizons quedan en memoria sin vencimiento, y el pronóstico de Open-Meteo, 1 hora (dominio §7; `factibilidad.cache.pronostico-minutos`). Si el dato ya está en la caché, la caída no se nota.

| Cae | Qué hace la pasada | Cómo quedan las reservas y las noches | Fuente | Evidencia |
|---|---|---|---|---|
| **Open-Meteo** | `evaluarClima` devuelve `CLIMA_SIN_VERIFICAR`, y el reevaluador va a `openMeteoNoResponde` ([ReevaluadorReserva.java:201-223](../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/reevaluacion/ReevaluadorReserva.java#L201-L223)) | La reserva mantiene su estado y su última evaluación, y suma `ESTADO_NO_CONFIRMADO`, salvo que esté fuera del alcance (`fin > ahora + 16 días`). Se avisa una vez: en la pasada siguiente el conjunto es el mismo. **Nunca se cancela, ni a 24 h o menos.** La noche que tocaba R19 sigue PROGRAMADA, sin `climaEvaluado`, y se avisa una sola vez que el clima no está confirmado ([NochePublicaServiceImpl.java:220-231](../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/noche/NochePublicaServiceImpl.java#L220-L231)) | Dominio §8, filas "en la reevaluación" y "al evaluar una noche pública"; 0017, punto 7; 0028, punto 6 | Reservas: criterio 4 del proceso B, a 20 h del turno, con una pasada más que no cambia ni vuelve a avisar (documento 10 de D, sección 13). Noches: `NochePublicaServiceClimaTest` (documento 12 de A, sección 13), sin E2E |
| **Horizons** | Solo se consulta para una CONDICIONAL con `CIELO_SIN_VERIFICAR`, y `evaluarCielo` vuelve a dar `CIELO_SIN_VERIFICAR` | Esa reserva sigue CONDICIONAL con la advertencia, y el clima se evalúa igual: si está mal y faltan 24 h o menos, se cancela por R14. Una CONFIRMADA no se entera, porque no se le pide el cielo. Las noches no usan Horizons | 0017, puntos 5 y 7 (último párrafo); dominio, proceso B ("la posición de los astros no cambia") | `ReevaluacionTransaccionTest`, "Externos caídos" (documento 05 de D, sección 13). Sin E2E: la colección del proceso B usa siempre Horizons `despejado` (documento 10, 4.2) |
| **ms-equipamiento** | Paso 2: WARN `No se pudo revisar el equipo N: sus reservas quedan como estaban en esta reevaluación` ([ReevaluacionService.java:190-192](../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/reevaluacion/ReevaluacionService.java#L190-L192)), y el equipo no entra en `operativos`. Paso 5: el equipo se saltea con el WARN `No se pudo revisar el equipo N: sus noches quedan como estaban en esta pasada` ([NochePublicaServiceImpl.java:170-173](../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/noche/NochePublicaServiceImpl.java#L170-L173)) | No se reasigna nada, y las reservas de ese equipo **no se evalúan en esta pasada**: sin el equipo no se conoce su umbral de viento. No se asume que se rompió. Una REACOMODO_PENDIENTE que se reintenta sigue pendiente, y R16 la cancela igual al llegar el turno, porque no necesita a nadie. La noche con ese equipo no pasa por R19 en esta pasada | Dominio §8 ("se sigue con el último estado conocido"); 0017, punto 4; 0028, punto 4 | `ReevaluacionTransaccionTest`, "Externos caídos", y el corte 17 (documento 05); `NochePublicaServiceRevisarEquiposTest` (documento 12 de A). Sin E2E |
| **ms-equipamiento (0029)** | Si cae justo después de que el paso 2 vio el equipo no operativo, `decidir` tampoco lo puede consultar: cada reserva del equipo pasa a REACOMODO_PENDIENTE, **sin aviso**. Después falla la consulta final de `procesarEquipoNoOperativo` (0029): lanza, y queda el WARN `No se terminó de procesar el equipo N: …` | Las reservas quedan en REACOMODO_PENDIENTE y se reintentan en el paso 3, en esta pasada y en las siguientes. Si llega el turno, R16. No se quita el equipo de sus noches: "no se sabe" no quita (0029, punto 2). **La pasada siguiente no repite la reasignación** si todas sus reservas quedaron pendientes: `equiposConReservasFuturas` solo trae CONFIRMADA o CONDICIONAL. R20 llega por la revisión de equipos del paso 5 o por el evento de ms-equipamiento, el que llegue primero | 0029, punto 2; dominio §8 ("nunca se reasigna sin verificar"); documento 15 de D, sección 4 (por qué la pasada siguiente no lo repite) | `ReasignacionServiceImplTest`: `siNoSePuedeSaberElEstadoDelEquipoQuedaPendiente` (las reservas, sin aviso y sin tocar las noches) y `siNoSePuedeSaberElEstadoNoSeQuitaYLaExcepcionSale` (la noche) |
| **ms-socios** | La pasada no lo llama directo. Solo lo llama la reasignación, al verificar si el socio puede usar un equivalente (`GET /internal/socios/{sub}/elegibilidad?habilitacion=`) | `decidir` devuelve `DEJAR_PENDIENTE`: la reserva queda o sigue en REACOMODO_PENDIENTE, sin aviso. **Nunca se reasigna sin verificar ni se cancela por falta de datos;** al llegar el turno, el paso 1 la cancela por R16. Las CONFIRMADA y CONDICIONAL de equipos operativos no se enteran | Dominio §8 ("ms-socios no responde al revalidar la habilitación"); 0018, punto 4 | Criterio 5 del proceso B (documento 10, sección 13). Por qué el evento no se entrega mientras dura la caída: `proceso-c.md`, "Si cae ms-socios" |
| **Keycloak** | Mientras se reutiliza el token de servicio guardado (unos 4 minutos: los 300 s del realm menos los 60 s del `clockSkew`), nada cambia. Cuando hay que pedir uno nuevo, el pedido falla con `OAuth2AuthorizationException`, que los clientes traducen a `ServicioNoDisponibleException` ([EquipamientoClientImpl.java:76-78](../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/cliente/equipamiento/EquipamientoClientImpl.java#L76-L78)). **Cuándo se nota,** *leído del código, sin prueba*: el token se guarda en memoria y se reutiliza unos 4 minutos (`accessTokenLifespan` de 300 s del realm, menos el `clockSkew` de 60 s; [ClientesHttpConfig.java:72-87](../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/config/ClientesHttpConfig.java#L72-L87)). Con el cron horario, el de la pasada anterior ya no sirve y cada pasada pide uno nuevo, así que la caída se nota enseguida, salvo que otra llamada del servicio (por ejemplo, un cierre manual) lo haya pedido en los 4 minutos anteriores. En el perfil `demo` (cada minuto), la pasada puede reutilizar el guardado, y la caída puede tardar hasta unos 4 minutos en notarse | **Reasignación desde la pasada:** `decidir` falla, y la reserva sigue en REACOMODO_PENDIENTE (`proceso-c.md`, fila Keycloak). **Paso 2 y revisión de equipos de las noches:** el mismo efecto que con ms-equipamiento caído, *leído del código, sin fuente ni prueba*. Lo que no necesita token sigue igual: R16, el cierre automático y finalizar las noches. El cielo y el clima no se evalúan, porque si fallan todas las consultas del paso 2, `operativos` queda vacío | `proceso-c.md`, fila Keycloak, solo para la reasignación; el resto, ninguna | `EquipamientoClientImplTest` y `SociosClientImplTest`, `sinTokenDeServicioEsServicioNoDisponible`, dentro del servicio. Con Keycloak detenido en el stack: sin probar |
| **PostgreSQL** | Cada bloque falla en su primera consulta: WARN `No se pudo <paso> en esta reevaluación` ([ReevaluacionService.java:112-118](../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/reevaluacion/ReevaluacionService.java#L112-L118)) | No cambia nada: nada se llegó a guardar. Si falla al guardar una reserva, se deshace solo esa transacción corta. La pasada siguiente lo intenta otra vez | Documento 05 de D, secciones 8 y 11 | `ReevaluacionServiceTest`, un fallo por cada paso sin cortar los siguientes (documento 05, sección 13) |
| **ms-observaciones** | La tarea no corre: es de ms-observaciones | Al volver, la primera pasada se pone al día con lo que se busca por estado: el paso 1 cancela todas las REACOMODO_PENDIENTE con `inicio <= ahora`, el cierre toma todas las que tienen `fin < ahora - 24 h` (`proceso-c.md`, fila ms-observaciones) y se finalizan todas las noches con `fin <= ahora`. **No se recupera:** R14 de una reserva cuyo turno empezó durante la caída (`futurasActivas` pide `inicio > ahora`), que queda CONFIRMADA o CONDICIONAL y después se cierra, *leído del código, sin fuente ni prueba*; ni R19 de una noche ya empezada (0028, punto 5). Los eventos de ms-equipamiento quedan pendientes y se entregan cuando vuelve (dominio §8) | `proceso-c.md` (cierre); 0028, punto 5 (R19); R14, ninguna | Leído del código. El evento pendiente: recorrido 6 de la colección del proceso C (`proceso-c.md`) |
| **Otro error en una reserva** (por ejemplo, un dato inválido en el evaluador) | WARN `La reserva N queda como estaba en esta reevaluación`, y sigue con la siguiente. Un choque de versión es INFO, sin stack trace (paso 3) | Esa reserva no cambia y se vuelve a ver en la pasada siguiente | 0020, punto 5; documento 05, sección 11 | `ReevaluacionTransaccionTest`, "Externos caídos" ("un error del evaluador"), y el corte 15 (documento 05) |

**Lo que no se probó:**
- **Horizons caído en la reevaluación, por el Gateway:** la colección del proceso B usa siempre Horizons `despejado`. Solo hay tests dentro del servicio.
- **ms-equipamiento caído durante una pasada, de punta a punta.**
- **Keycloak detenido en el stack.** Lo que dice la fila para el paso 2 y las noches es *leído del código, sin fuente ni prueba*.
- **La recuperación después de una caída de ms-observaciones** (R16, el cierre y finalizar en la primera pasada). R14 después de una caída es *leído del código, sin fuente ni prueba*.
- **Open-Meteo caído en R19, por el Gateway:** solo `NochePublicaServiceClimaTest` (documento 13 de A, sección 2).
- **El circuit breaker de ms-socios durante el criterio 5:** es una lectura de la configuración y del log, sin un test (documento 10, sección 13, "Lo que no se probó").
- **Cuánto dura una pasada con todo caído:** no hay ninguna cuenta para el proceso B. La del documento 05 de B, sección 17, es por llamada.

## Diagrama de secuencia

Una pasada completa, en el caso en que todo responde, con las ramas principales. Las fallas de cada llamada están en la tabla de la sección anterior.

```mermaid
sequenceDiagram
    autonumber
    participant T as ReevaluacionTarea (D)
    participant S as ReevaluacionService (D)
    participant Q as ReservaConsultas y ReservaComandos (D)
    participant R as ReevaluadorReserva (D)
    participant E as ms-equipamiento
    participant B as ReasignacionService (B)
    participant F as EvaluadorFactibilidad (C)
    participant X as Horizons y Open-Meteo
    participant C as CierreService (B)
    participant N as NochePublicaService (A)

    T->>S: ejecutar(), con reevaluacion.cron (scheduling-1, sin persona)
    S->>S: ahora = reloj.instant(), uno para toda la pasada
    Note over S,N: cada bloque va dentro de paso(...): si falla, WARN y sigue el próximo
    Note over S,Q: 1. Reacomodos vencidos (paso 5 del dominio, R16)
    S->>Q: reacomodosEmpezados(ahora)
    loop cada id
        S->>R: cancelarReacomodoVencido(id)
        R->>Q: buscarPorId, cancelar(EQUIPO_NO_DISPONIBLE), guardar y avisar (transacción corta)
    end
    Note over S,B: 2. Equipos (paso 1 del dominio)
    S->>Q: equiposConReservasFuturas(ahora)
    loop cada equipo
        S->>E: GET /internal/equipos/{id} + token de club-servicio
        alt OPERATIVO
            S->>S: lo guarda en operativos, con su umbral de viento
        else no está operativo
            S->>B: procesarEquipoNoOperativo(id), sin transacción (proceso C, flujo 2)
        else no responde
            S->>S: WARN, sus reservas no se tocan en esta pasada
        end
    end
    Note over S,X: 3. Reservas futuras (pasos 1 a 4 del dominio)
    S->>Q: futurasActivas(ahora)
    loop cada id
        S->>Q: buscarPorId, sin transacción
        alt REACOMODO_PENDIENTE
            S->>B: reintentar(reserva), sin transacción
        else CONFIRMADA o CONDICIONAL
            S->>R: reevaluar(id, operativos, ahora)
            opt su equipo está en operativos
                opt CONDICIONAL con CIELO_SIN_VERIFICAR
                    R->>F: evaluarCielo
                    F->>X: Horizons, sin token
                end
                R->>F: evaluarClima
                F->>X: Open-Meteo, sin token
                R->>Q: guardar siempre y avisar solo si cambió (transacción corta, @Version)
            end
        end
    end
    Note over S,C: 4. Cierre automático (paso 6 del dominio)
    S->>Q: pendientesDeCierre(ahora), ids para la línea de V7
    S->>C: cerrarAutomaticamente(ahora), sin transacción
    C->>Q: las que terminaron antes de ahora - 24 h, una transacción por reserva
    S->>Q: buscarPorId de cada id, INFO "Reserva N cerrada automáticamente"
    Note over S,N: 5. Noches (paso 7 del dominio)
    S->>N: evaluarNochesProximas()
    N->>E: GET /internal/equipos/{id} + token de club-servicio
    N->>N: R20 a los no operativos, relectura y R19
    N->>F: evaluarClima de las noches a 24 h o menos
    S->>N: finalizarNochesTerminadas()
```

**Cómo leerlo:**
- Todo lo que sale de `S` corre en el mismo hilo y en este orden.
- `B`, `C` y `N` abren sus propias transacciones. `S` no abre ninguna.
- `E` es la única llamada a otro servicio del club que hace la pasada por su cuenta. Las de `B` a ms-equipamiento y a ms-socios no se dibujan: están en el flujo 2 de `proceso-c.md`.
- `X` no recibe ningún token.

## Evidencia de punta a punta

**Reservas:** la colección del proceso B de D (`docs/pruebas/proceso-b/`; documento 10, sección 13). Se corrió por el Gateway, con el perfil `demo` y Bruno 4.3.0, el 10/11/2026. Todas las reservas usan el mismo turno fijo, el 20/10/2026 de 08:30 a 09:30 UTC, y lo que cambia de un criterio a otro es dónde queda el reloj del servidor (`DEMO_DESFASERELOJ`) y qué responde WireMock.

| Criterio | Paso de la pasada | Qué se vio |
|---|---|---|
| 1. CONDICIONAL → CONFIRMADA | 3 | La reserva 8 se creó con Open-Meteo fuera de alcance. Con el pronóstico disponible, la pasada la confirmó y avisó "Tu reserva quedó confirmada" |
| 2. `CLIMA_DESFAVORABLE` a más de 24 h | 3 | La reserva 9 siguió CONFIRMADA y recibió "Cambiaron las advertencias de tu reserva: [CLIMA_DESFAVORABLE]". Desde el MR !92, el mismo aviso dice "Cambiaron las advertencias de tu reserva: pronóstico desfavorable que todavía puede cambiar", y la colección ya lo espera así |
| 3. Cancelación por `CLIMA` a 24 h o menos | 3 | La reserva 10 quedó CANCELADA con motivo `CLIMA`. Se vio en el `GET`: la línea del log se perdió con el reinicio siguiente |
| 4. Open-Meteo caído | 3 | La reserva 11 siguió CONFIRMADA, a 20 h del turno, con `ESTADO_NO_CONFIRMADO` y un solo aviso. Una pasada después, no cambió ni volvió a avisar |
| 5. REACOMODO_PENDIENTE al llegar el turno | 3 y 1 | La reserva 12 quedó en REACOMODO_PENDIENTE, sin aviso, con ms-socios detenido y el Refractor dañado, y la pasada la reintentó cada minuto (WARN de `scheduling-1`). Con el reloj en el turno empezado, el paso 1 la canceló con `EQUIPO_NO_DISPONIBLE` |
| V7. Cierre automático | 4 | La reserva 13 quedó FINALIZADA con `cierreAutomatico: true` y `asistio` y `horasUso` vacíos. No hubo pedidos a `/horas` ni a `/inasistencias`, y quedó la línea `Reserva 13 cerrada automáticamente, sin horas ni inasistencia` |

**Noches:** la colección del proceso D (documento 13 de A, sección 13), por el Gateway y con el perfil `demo`:
- R19 a 20 h de la noche la pasó a CHARLA (pedidos 1.21 a 1.23);
- la primera pasada después del reinicio `cierre` finalizó las dos noches (1.25);
- R20 llega por el evento de ms-equipamiento o por la revisión de equipos de la pasada, por el que llegue primero (documento 13, 4.5).

**Dentro del servicio:**
- los bordes que no se pueden mostrar con el reloj del demo los prueban `ReevaluadorReservaTest`, `ReevaluacionServiceTest` y `ReevaluacionTransaccionTest` (documento 05 de D, sección 13): R14 a 24 h exactas y a 24 h y 1 s, el alcance a 16 días justos y una transacción por reserva;
- las noches, los tests de `NochePublicaService…Test` (documento 12 de A, sección 13).

## Diferencias con la 0017 y el documento 05

Lo que encontré al comparar el código de `a444362` (actualizado a `a380711`, con el MR !79 de D) con `0017-reevaluacion-horaria.md` y el documento 05 de D. **Este recorrido no arregla nada: se anota.** La diferencia 1 la resolvió D en su código, en el MR !79. El detalle, con lo que se podría hacer, está en el documento 15 de A, sección 17.

| # | Qué dicen | Qué hace el código | Qué cambia |
|---|---|---|---|
| 1 | 0017, punto 2: cinco pasos, y "cada uno está protegido por separado" | **Resuelta en el MR !79 de D.** En `a444362`, los pasos 2 (equipos) y 3 (reservas futuras) compartían un solo `paso("reevaluar las reservas futuras")`. Ahora la revisión de los equipos tiene su propio bloque, "revisar los equipos", y le pasa el mapa `operativos` al paso 3 ([ReevaluacionService.java:64-74](../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/reevaluacion/ReevaluacionService.java#L64-L74)). Las noches, que la 0017 junta en el punto 5, siguen en dos bloques ([72-73](../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/reevaluacion/ReevaluacionService.java#L72-L73)) | Nada: el código coincide con la 0017. Si falla `equiposConReservasFuturas` (por ejemplo, la base), el paso 3 corre igual con el mapa vacío. No evalúa ninguna CONFIRMADA ni CONDICIONAL, pero reintenta las REACOMODO_PENDIENTE (`ReevaluacionServiceTest.siNoSePuedenListarLosEquiposIgualReintentaLasPendientes`, documento 15 de D, sección 13). Antes del MR !79, ese reintento se perdía |
| 2 | 0017, punto 2: "toda la pasada usa el instante del `Clock` tomado al empezar" | Vale para los pasos de D y para el cierre, que recibe `ahora`. La reasignación (B) y las noches (A) leen el `Clock` por su cuenta ([ReasignacionServiceImpl.java:225](../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/reasignacion/ReasignacionServiceImpl.java#L225), [ReservaConsultasImpl.java:48](../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/reserva/ReservaConsultasImpl.java#L48) y [NochePublicaServiceImpl.java:82, 133 y 243](../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/noche/NochePublicaServiceImpl.java#L82-L243)). No hay otra forma: sus firmas del Anexo A.6 no reciben `ahora` | Usan un instante unos segundos posterior. No encontré un caso en que cambie el resultado (*leído del código, sin prueba*) |
| 3 | 0017, punto 4: "la pasada le pregunta a ms-equipamiento una vez por equipo" | Vale para el paso 2. Las noches vuelven a consultar sus equipos (0028, punto 3), y la reasignación consulta en `decidir` y otra vez al final, antes de `quitarEquipo` (0029) | Con ms-equipamiento lento o caído, la misma pasada espera los reintentos más de una vez por el mismo equipo |
| 4 | Documento 05 de D, secciones 4.1, 9 y 11: `@Transactional` en `ReevaluadorReserva` y "sin `save`"; sección 11: un solo WARN por equipo; secciones 8 y 17: noches solo con fake y `@Lazy` | `TransactionTemplate` con `ReservaComandos.guardar` ([ReevaluadorReserva.java:113-120](../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/reevaluacion/ReevaluadorReserva.java#L113-L120)), dos WARN distintos ([ReevaluacionService.java:191](../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/reevaluacion/ReevaluacionService.java#L191) y [218-219](../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/reevaluacion/ReevaluacionService.java#L218-L219)) y las noches reales, sin `@Lazy` | Nada: es esperado. El documento 05 es la foto de sus MR (!27 y !31), y su encabezado ya avisa que la 0020 lo modificó. Los dos WARN son del documento 12 de D, y el segundo cambió de texto en el MR !79 (documento 15 de D). Las noches reales son del MR !66 de A. Este recorrido describe el código de hoy |
| 5 | 0017, punto 2, paso 4: el cierre automático, "con `ahora` y sin ninguna transacción abierta" | Además lista las terminadas antes del cierre y las relee después, para dejar la línea de V7 ([ReevaluacionService.java:83-110](../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/reevaluacion/ReevaluacionService.java#L83-L110)) | Nada en las reservas: es una adición del documento 10 de D, 4.4, que solo escribe en el log |

**Lo demás que encontré** está en el documento 15, sección 17:
- dos puntos de `proceso-c.md` que ya no describen el código (avisado a D);
- un WARN mío, de la revisión de equipos de las noches, que no decía bien qué pasó: resuelto en el MR !93, con dos WARN (documento 20). El de la 0029 lo resolvió D en el MR !79;
- lo que este recorrido marca como *leído del código, sin fuente ni prueba*.

## Fuentes

- **Dominio v4:** §6, proceso B (pasos 1 a 7); §5 (R12, R14, R16, R19 y R20); §7 (cachés de Horizons y Open-Meteo); §8 (fallas en la reevaluación y en la reasignación); §11 (State).
- **Plan v2:** 2.2 (tokens), Anexo A.1 (rutas del Gateway), A.3 (endpoints internos), A.6 (interfaces), A.7 (parámetros y Resilience4j), C.5 (advertencias), C.6 (alcance del pronóstico), C.9 (ventanas de 24 h), 7.4, 8.5 (perfil `demo`) y 9.2 (preguntas de práctica).
- **Decisiones:** `0006-clientes-http-observaciones.md`, `0008-reserva-state.md`, `0015-cierre-sesion.md`, `0017-reevaluacion-horaria.md`, `0018-reasignacion.md`, `0020-reserva-version.md`, `0028-noches-r19-r20.md` y `0029-evento-atrasado.md`.
- **Documentos de D:** 05 (reevaluación horaria), 10 (colección del proceso B), 12 (validación de properties y los dos WARN de la revisión de equipos) y 15 (los equipos en su propio paso y el WARN de `reasignarReservasDe`, MR !79). **De A:** 12 (R19 y R20) y 13 (colección del proceso D). **Recorridos:** `proceso-a.md` (C) y `proceso-c.md` (D).
- **Código:** `develop` al 17/11/2026 (`8116009`, con el MR !92 de D y el MR !93 de A). Las clases están en la tabla de [Piezas](#piezas).

## Para el oral

Las preguntas de práctica del plan 9.2 sobre el proceso B, y en qué parte de este recorrido está la respuesta. La respuesta corta es la orientativa del plan, completada con el código.

| Pregunta (plan 9.2) | Respuesta corta | Dónde está |
|---|---|---|
| Pronóstico malo a tres días del turno. ¿Qué le pasa a una reserva CONFIRMADA? | Sigue CONFIRMADA con `CLIMA_DESFAVORABLE`, y se le avisa porque cambió el conjunto de advertencias. Dentro de las 24 h, inclusive, si sigue malo, se cancela sin penalidad con motivo `CLIMA` (R14) | "Una pasada", paso 3: la tabla de veredictos, fila `NO_FACTIBLE`, y los avisos. "Evidencia de punta a punta", criterios 2 y 3. La otra mitad de la respuesta del plan (cancelar con menos de 3 h teniendo esa advertencia no cuenta como inasistencia) es R15: no está en este recorrido (dominio §5; documento 05 de D, sección 2) |
| Una reserva CONDICIONAL se reasigna. ¿Queda CONFIRMADA? | No: `reasignar` la vuelve a su estado anterior, CONDICIONAL. El viento con el umbral del equipo nuevo se revisa en una pasada posterior si la reasignó el evento, o si el equipo nuevo no estaba en `operativos`. Si la reasignó el paso 2 y el equipo nuevo ya estaba en `operativos` (tiene otras reservas futuras y respondió OPERATIVO), se evalúa en esa misma pasada (0017, punto 4) | "Una pasada", paso 3, punto 3 (una reserva con un equipo que no está en `operativos`). Cómo se reasigna: `proceso-c.md`, flujo 2. Lo prueba `ReevaluacionTransaccionTest`, caso "CONDICIONAL reasignada" (documento 05 de D, sección 13) |
| Una reserva está en REACOMODO_PENDIENTE porque ms-socios no responde, y llega la hora del turno. ¿Qué pasa? | Mientras ms-socios no responde, la pasada la reintenta y sigue pendiente, sin aviso: nunca se reasigna sin verificar. Cuando llega el turno, el paso 1 la cancela sin penalidad con `EQUIPO_NO_DISPONIBLE` (R16), sin llamar a nadie | "Una pasada", paso 1. "Qué pasa si cae cada API o servicio", fila ms-socios. "Evidencia de punta a punta", criterio 5 |
| El instructor se olvidó de cerrar una sesión. ¿Qué pasa? | Cuando ya pasaron **más** de 24 h desde el fin del turno, la pasada la deja FINALIZADA con `cierreAutomatico: true`, sin sumar horas, sin registrar inasistencia y sin avisar. Es estricto: a 24 h exactas se cierra en la pasada siguiente | "Una pasada", paso 4. "Evidencia de punta a punta", V7 |
