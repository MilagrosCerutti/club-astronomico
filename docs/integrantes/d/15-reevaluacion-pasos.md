# 15 · Reevaluación: los equipos en su propio paso y el aviso de procesarEquipoNoOperativo
Autora: Valentina Bolaño (D) · MR: !79 · Revisora: Milagros Cerutti (B), porque el cambio toca un texto que ella cita en la 0029 y en su documento 09 · Estado: implementado y probado (ms-observaciones: 1385 tests, 0 fallos, 0 errores, 15/11/2026) · Rama: `fix/d-reevaluacion-pasos` · Decisiones: no hay una decisión nueva, y la 0017 no lleva nota (sección 4) · Origen: mi revisión del MR !76 de A (A.6: [`proceso-b.md`](../../procesos/proceso-b.md) y su [documento 15](../a/15-proceso-b.md), sección 17)

## 1. Objetivo funcional

La reevaluación horaria revisa sola las reservas una vez por hora. Este arreglo corrige dos cosas que encontré al revisar el recorrido del proceso B que escribió A:

- **Una falla al listar los equipos se llevaba puesto todo el paso de las reservas.** Si la consulta de los equipos con reservas futuras fallaba, por ejemplo por un error pasajero de la base, la pasada tampoco reintentaba las reservas que esperaban un equipo. Ahora son dos pasos, y cada uno falla solo.
- **Un aviso del log decía cosas que no siempre eran ciertas.** Cuando la reasignación de un equipo roto no terminaba bien, el WARN decía que no se habían podido procesar "todas las reservas" y que "se vuelve a intentar en la pasada siguiente". Desde la 0029 hay tres motivos para esa falla, y en dos de ellos las reservas estaban bien. En el caso más común, la pasada siguiente tampoco vuelve a llamar. Ahora el texto dice solo lo que vale en los tres casos.

Lo que no cambia: ninguna reserva ni noche termina distinta. Cambian el aislamiento de un paso y un texto del log.

## 2. Relación con el dominio

- **Proceso B, paso 1** (estado de los equipos, red de seguridad del proceso C) y **pasos 1 a 4** (cada reserva futura), en el orden de [`0017-reevaluacion-horaria.md`](../../decisiones/0017-reevaluacion-horaria.md), punto 2: "cada uno está protegido por separado".
- **Dominio §8:** nunca se cancela ni se confirma por falta de datos. Si no se pudieron listar los equipos, no se conoce el umbral de viento de ninguno, y las CONFIRMADA y CONDICIONAL quedan como estaban (0017, punto 4). Las REACOMODO_PENDIENTE se reintentan igual.
- **R16 y R20** no cambian. R16 corre en el paso anterior y no depende de los equipos. R20 lo aplican la reasignación (B, solo si el equipo sigue roto, [`0029-evento-atrasado.md`](../../decisiones/0029-evento-atrasado.md)) y la revisión de equipos de las noches (A, [`0028-noches-r19-r20.md`](../../decisiones/0028-noches-r19-r20.md), punto 1).

## 3. Responsabilidad arquitectónica

- **`ReevaluacionService` es mío** (0017, punto 1). El texto del WARN también: lo escribí en el MR !70 (documento 12).
- **La excepción que lo dispara no es mía:** sale de `ReasignacionServiceImpl` (B) o de `NochePublicaServiceImpl.quitarEquipo` (A). No cambié código de ninguna de las dos, ni ningún contrato del Anexo A.
- **Lo que entra:** los arreglos a1 (el WARN) y a2 (los dos pasos) de mi revisión del MR !76.
- **Lo que no entra:**
  - **a3,** saltear el reintento doble de una pendiente en la misma pasada: queda como limitación conocida (sección 17);
  - **a4,** un test que mire si sube `@Version` cuando la reevaluación guarda una reserva sin cambios de estado. No es parte de esta tarea;
  - **`proceso-c.md` y el README,** que son míos pero van en mi MR de documentación (sección 15);
  - **`proceso-b.md` y el documento 15 de A,** que son de A. Le aviso lo que cambia (sección 17).

## 4. Decisiones de diseño

| Tema | Alternativas | Elegida y por qué |
|---|---|---|
| Cómo pasa el mapa de operativos de un paso al otro | a) Un atributo del servicio; b) que el paso de las reservas vuelva a revisar los equipos; c) una variable local de `ejecutar` | **c),** un `HashMap` local que el primer paso llena con `putAll` y el segundo recibe por parámetro. a) no: el servicio es un singleton, y el estado de una pasada quedaría mezclado con la siguiente. b) no: repetiría las consultas a ms-equipamiento, contra "una consulta por equipo" (0017, punto 4). La lambda puede usar el mapa porque no reasigna la variable, solo lo llena |
| Si falla la revisión de los equipos | a) Cortar también el paso de las reservas, como antes; b) seguir con el mapa vacío | **b).** Es lo que pide la 0017, punto 2. Con el mapa vacío, `ReevaluadorReserva.reevaluar` no toca ninguna CONFIRMADA ni CONDICIONAL (0017, punto 4), así que no se evalúa nada con un dato que falta. Lo que se gana es el reintento de las REACOMODO_PENDIENTE |
| Nombre del paso | — | **"revisar los equipos",** que da `No se pudo revisar los equipos en esta reevaluación`. Usa la misma forma que los otros pasos ("No se pudo cancelar los reacomodos vencidos") |
| Texto del WARN de `reasignarReservasDe` | a) Un texto por tipo de excepción; b) pedirle a B una excepción distinta para cada caso; c) un texto que valga en los tres casos | **c).** a) no funciona: la falla de una reserva (B) y la de `quitarEquipo` (A) lanzan las dos `IllegalStateException`, y separarlas obligaría a leer el mensaje de la excepción de otra integrante. b) cambia código de B para algo que se resuelve con el texto. El texto elegido, y por qué es cierto en cada caso, está abajo |
| La causa | Escribirla en el texto | **En la excepción,** que sigue como último argumento del `log.warn`: la causa exacta queda en el stack trace |
| Cuántos casos en el test | Dos (el de antes y la 0029) | **Tres,** porque también está la falla de `quitarEquipo`. Es el caso que hace falsa la palabra "reservas" sin ser el de la 0029 |
| a3 | Hacerlo en este MR | **No.** La 0017, punto 4, dice que una pendiente se reintenta. Saltearla cambiaría esa conducta, y hoy el costo es solo tiempo y log (sección 17) |
| ¿Decisión nueva o nota en la 0017? | Una 0030; "Modificado por…" en la 0017 | **Ninguna de las dos.** a2 hace que el código cumpla la 0017, punto 2, en lugar de cambiarla. a1 cambia un texto que la 0017 no cita. Que las noches vayan en dos bloques, y la 0017 las cuente como un paso, es de antes y no cambia acá. Ningún contrato del Anexo A ni de `docs/contratos/` cita el WARN ni los nombres de los pasos |

**El texto nuevo, y por qué vale en los tres casos:**

```
No se terminó de procesar el equipo N: lo que ya se guardó queda así, y sus reservas activas y sus noches se vuelven a revisar en las pasadas siguientes
```

| Caso | "Lo que ya se guardó queda así" | "Sus reservas activas se vuelven a revisar" | "Sus noches se vuelven a revisar" |
|---|---|---|---|
| Falla una reserva (`huboFallas`; 0027) | Las demás se guardaron, cada una en su transacción | La que falló sigue CONFIRMADA o CONDICIONAL, así que el equipo vuelve a la revisión de equipos | La revisión de equipos de `evaluarNochesProximas` corre en cada pasada |
| Falla la consulta del equipo al final (0029) | Las reservas ya se procesaron: pendientes, reasignadas o canceladas | Las pendientes se reintentan en el paso de las reservas futuras | No se llamó a `quitarEquipo`. La revisión de las noches aplica R20 cuando ms-equipamiento responda |
| Falla `quitarEquipo` en una noche (0028, punto 11) | Las reservas y las noches anteriores a la falla quedaron guardadas | Las pendientes, en el paso de las reservas futuras | La revisión de las noches vuelve a llamar a `quitarEquipo`, que se puede repetir (0028, punto 8) |

**Por qué el texto viejo no valía.** El documento 12 justificaba "se vuelve a intentar" así: "la operación es idempotente (A.6), y en la pasada siguiente el equipo sigue sin estar operativo". Que el equipo siga roto no alcanza. `equiposConReservasFuturas` solo devuelve equipos con alguna reserva CONFIRMADA o CONDICIONAL. Si todas quedaron pendientes, reasignadas o canceladas, el equipo ya no aparece, y nadie vuelve a llamar a `procesarEquipoNoOperativo`. R20 no se pierde, porque lo aplica la revisión de las noches, pero no por el camino que decía el aviso.

## 5. Estructura de archivos

| Archivo | Nuevo o modificado | Responsabilidad |
|---|---|---|
| `ms-observaciones/src/main/java/.../reevaluacion/ReevaluacionService.java` | Modificado | `ejecutar` con seis pasos; `reevaluarReservasFuturas` recibe el mapa; el WARN y el javadoc de `reasignarReservasDe` |
| `ms-observaciones/src/test/java/.../reevaluacion/ReevaluacionServiceTest.java` | Modificado | Un test nuevo para la revisión que falla; el de la reasignación, parametrizado con tres casos; el `doesNotContain` del de ms-equipamiento caído |
| `docs/integrantes/d/15-reevaluacion-pasos.md` | Nuevo | Este documento |
| `docs/integrantes/d/12-reservas-properties-validacion.md` | Modificado | Sección 17: una línea que remite a este documento por el texto nuevo del WARN. Nada más (sección 17) |

Commits:

| # | Commit | Mensaje |
|---|---|---|
| 1 | `a762926` | `fix(obs-reevaluacion): separa la revisión de los equipos de las reservas futuras` |
| 2 | `918ca64` | `fix(obs-reevaluacion): el aviso de procesarEquipoNoOperativo dice lo que vale en sus tres fallas` |
| 3 | — | `docs(obs-reevaluacion): documento 15 de D` |

## 6. Explicación del código

**`ReevaluacionService.ejecutar`** ([ReevaluacionService.java:64-74](../../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/reevaluacion/ReevaluacionService.java#L64-L74)). La llama `ReevaluacionTarea`, con el cron. Toma un solo `ahora`, crea el mapa `operativos` y corre seis pasos, cada uno dentro de `paso(nombre, accion)`, el `try` que escribe `No se pudo <nombre> en esta reevaluación` y sigue:

| # | Paso | Proceso B | Antes |
|---|---|---|---|
| 1 | "cancelar los reacomodos vencidos" | Paso 5 (R16) | Igual |
| 2 | **"revisar los equipos"** | Paso 1 | Iba dentro del 3 |
| 3 | "reevaluar las reservas futuras" | Pasos 1 a 4 | Llamaba a `revisarEquipos` |
| 4 | "cerrar automáticamente" | Paso 6 | Igual (era el 3) |
| 5 | "evaluar las noches próximas" | Paso 7 | Igual |
| 6 | "finalizar las noches terminadas" | Paso 7 | Igual |

**`reevaluarReservasFuturas(ahora, operativos)`** ([:137](../../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/reevaluacion/ReevaluacionService.java#L137)). Ya no revisa los equipos: recibe el mapa. Lo demás es igual: lista `futurasActivas` recién ahora, para ver lo que cambió la reasignación, y manda cada reserva a `reintentar` o a `ReevaluadorReserva.reevaluar`.

**`revisarEquipos`** ([:181](../../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/reevaluacion/ReevaluacionService.java#L181)) no cambia: una consulta por equipo, el mapa de operativos y los dos WARN del documento 12.

**`reasignarReservasDe`** ([:214-221](../../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/reevaluacion/ReevaluacionService.java#L214-L221)). La llama `revisarEquipos` con un equipo que no está operativo. Cambian el texto del WARN y su javadoc, que nombra las tres causas y dice cuándo se vuelve a llamar a `procesarEquipoNoOperativo` (solo si al equipo le queda una reserva CONFIRMADA o CONDICIONAL) y quién se ocupa si no.

## 7. Flujo de ejecución

Sin Gateway ni controller: la pasada la dispara el `@Scheduled`.

```mermaid
flowchart TD
    T[ReevaluacionTarea, cron] --> S["ejecutar(): ahora y operativos vacío"]
    S --> P1["1. cancelar los reacomodos vencidos"]
    P1 --> P2{"2. revisar los equipos"}
    P2 -- equiposConReservasFuturas falla --> W1["WARN: No se pudo revisar los equipos<br/>operativos queda vacío"]
    P2 -- por equipo --> E{obtenerEquipo}
    E -- OPERATIVO --> M[al mapa de operativos]
    E -- no responde --> W2["WARN: No se pudo revisar el equipo N:<br/>sus reservas quedan como estaban"]
    E -- no operativo --> R{procesarEquipoNoOperativo}
    R -- lanza --> W3["WARN: No se terminó de procesar el equipo N: ..."]
    W1 --> P3
    M --> P3
    W2 --> P3
    W3 --> P3
    R -- termina --> P3["3. reevaluar las reservas futuras (recibe operativos)"]
    P3 --> D{estado de cada reserva}
    D -- REACOMODO_PENDIENTE --> RI[reintentar]
    D -- CONFIRMADA o CONDICIONAL --> RE["reevaluar: solo si su equipo está en operativos"]
    P3 --> P4["4. cerrar automáticamente"] --> P5["5 y 6. noches"]
```

## 8. Interacciones

Ninguna nueva. La revisión sigue llamando a ms-equipamiento por `EquipamientoClient` (B), con el token de `club-servicio` y los reintentos de `clientes.yml`, y a `ReasignacionService` (B). Si falla la consulta de los equipos, ahora no hay ninguna llamada a ms-equipamiento en ese paso, y el paso siguiente solo llama a la reasignación para las pendientes.

## 9. Persistencia

No aplica: no cambia ninguna entidad ni consulta. `equiposConReservasFuturas` y `futurasActivas` son las mismas.

## 10. Validaciones y reglas

| Qué | Dónde |
|---|---|
| Cada paso protegido por separado (0017, punto 2) | `ReevaluacionService.ejecutar`, seis llamadas a `paso` |
| Sin el equipo no se evalúa la reserva (0017, punto 4) | `ReevaluadorReserva.reevaluar`, sin cambios: con el mapa vacío, no la toca |
| Las pendientes se reintentan aunque falle la revisión (0017, punto 4; dominio §8) | `ReevaluacionService.reevaluarUna`, sin cambios |

## 11. Manejo de errores

No hay códigos HTTP: la tarea no tiene pedido. Lo que cambia en el log de ms-observaciones (`scheduling-1`):

| Cuándo | Antes | Ahora |
|---|---|---|
| Falla `equiposConReservasFuturas` | WARN `No se pudo reevaluar las reservas futuras en esta reevaluación`, y no se reintentaba ninguna pendiente | WARN `No se pudo revisar los equipos en esta reevaluación`, y el paso de las reservas corre igual |
| Falla `futurasActivas` | WARN `No se pudo reevaluar las reservas futuras en esta reevaluación` | Igual |
| Lanza `procesarEquipoNoOperativo` | WARN `No se pudieron procesar todas las reservas del equipo N: se vuelve a intentar en la pasada siguiente` | WARN `No se terminó de procesar el equipo N: lo que ya se guardó queda así, y sus reservas activas y sus noches se vuelven a revisar en las pasadas siguientes` |
| ms-equipamiento no responde por un equipo | WARN `No se pudo revisar el equipo N: sus reservas quedan como estaban en esta reevaluación` | Igual |

Los WARN siguen con el stack trace: la causa de cada uno se lee ahí.

## 12. Seguridad

No aplica: no cambia ningún endpoint, rol ni token.

## 13. Pruebas

`cd ms-observaciones && ./mvnw test`: **1383 tests después del paso 1 y 1385 después del paso 2, 0 fallos, 0 errores, 0 omitidos** (15/11/2026, con el demo bajado y Docker corriendo para Testcontainers). Los dos de diferencia son los casos nuevos del test parametrizado.

| Test (`ReevaluacionServiceTest`) | Nuevo o modificado | Qué prueba |
|---|---|---|
| `siNoSePuedenListarLosEquiposIgualReintentaLasPendientes` | Nuevo (paso 1) | Con `equiposConReservasFuturas` lanzando: se lista `futurasActivas`, se llama a `reintentar` para la pendiente, la CONFIRMADA llega a `reevaluar` con el mapa vacío, no hay llamadas a ms-equipamiento ni a `procesarEquipoNoOperativo`, corren el cierre y las noches, y queda el WARN del paso nuevo y no el de las reservas futuras |
| `unaFallaDeLaReasignacionNoCortaLaPasada` (3) | Parametrizado (paso 2) | Un caso por causa: falla una reserva, falla la consulta final de la 0029 (`ServicioNoDisponibleException`) y falla `quitarEquipo`. En los tres, la pasada sigue con el otro equipo y con el cierre y las noches, la línea es de nivel WARN con el texto nuevo completo, el mensaje de la causa está en el log, y no aparecen ni "quedan como estaban" ni "se vuelve a intentar en la pasada siguiente" |
| `siMsEquipamientoNoRespondePorUnEquipoNoReasignaYSigueConLosDemas` | Modificado (paso 2) | El `doesNotContain` mira el texto nuevo. Con el viejo, seguía pasando sin probar nada |

**Que una CONFIRMADA con el mapa vacío no se evalúa** lo prueba `ReevaluadorReservaTest.siElEquipoNoFiguraOperativoLaReservaNoSeToca`, sin cambios: en `ReevaluacionServiceTest` el reevaluador es un mock, así que ahí solo se ve que le llega el mapa vacío.

**Siguen pasando sin cambios** los tests de orden (`cadaPasoCorreEnOrdenYConElMismoAhora` y `primeroLaReasignacionYDespuesLasReservas`) y `siNoSePuedenListarLasReservasIgualCierraYRevisaLasNoches`.

**Lo que no se probó:**
- **Que el test nuevo falle con el código anterior.** No lo corrí contra `6f87ea9`. Se deduce de leer ese código: la excepción de `equiposConReservasFuturas` cortaba el paso entero antes de `futurasActivas`, y el `verify` de `reintentar` no se cumpliría.
- **Las tres causas de verdad, de punta a punta.** En `ReevaluacionServiceTest`, `procesarEquipoNoOperativo` es un mock que lanza. Que cada causa ocurra está probado del lado de sus dueñas: `ReasignacionServiceImplTest` (B; la reserva que falla y `siNoSePuedeSaberElEstadoNoSeQuitaYLaExcepcionSale` de la 0029) y los tests de `quitarEquipo` de A (documento 12 de A).
- **El WARN nuevo en una corrida del demo.**

## 14. Configuración

Nada cambia: ninguna dependencia, parámetro, perfil ni variable.

## 15. Integración con el resto

- **No cambia ningún contrato:** ni firmas de A.6, ni parámetros de A.7, ni nada de `docs/contratos/`.
- **B:** no cambia su código. `ReasignacionServiceImplTest` no se afecta. Cambia un texto que ella cita (sección 17), y por eso es la revisora.
- **A:** no cambia su código. Cambian cosas que describe su recorrido del proceso B (sección 17).
- **C:** nada.
- **Lo mío que queda para el MR de documentación,** porque no es parte de este arreglo:
  - [`proceso-c.md`](../../procesos/proceso-c.md), línea 210: el texto nuevo del WARN, sin "se vuelve a intentar en la pasada siguiente";
  - [`proceso-c.md`](../../procesos/proceso-c.md), línea 375: "seis pasos", y el cierre pasa a ser el cuarto;
  - lo demás de la lista b) de la revisión (la 0029 y el INFO del cierre automático en `proceso-c.md`, y el README).

## 16. Relación con el enunciado

- **Tolerancia a fallas:** una falla en un paso de la tarea programada no corta los siguientes, y nunca se confirma ni se cancela por falta de datos (dominio §8).
- **Logs que se pueden defender:** el aviso dice qué equipo falló y solo afirma lo que es cierto. La causa queda en el stack trace, para quien tenga que investigar.

## 17. Limitaciones y pendientes

**a3: el reintento doble de una pendiente en la misma pasada (limitación conocida).**
- **Qué pasa:** la revisión de equipos llama a `procesarEquipoNoOperativo`, que recorre `futurasActivasDeEquipo`, y esa lista incluye las REACOMODO_PENDIENTE. Después, el paso de las reservas futuras vuelve a listar esas mismas pendientes y llama a `reintentar` otra vez. Pasa con una reserva que la revisión acaba de dejar pendiente, y en cada pasada con las pendientes de un equipo que todavía tiene otra reserva CONFIRMADA o CONDICIONAL.
- **Qué cuesta:** las consultas a ms-equipamiento y a ms-socios se repiten, con sus reintentos si el circuito no se abrió, y quedan dos WARN `La reserva N queda en REACOMODO_PENDIENTE…` en la misma pasada.
- **Qué no cambia:** el resultado. Si vuelve a fallar, `aplicar` relee la reserva, no la vuelve a pasar a reacomodo y no avisa. Si la segunda vez anda, se reasigna o se cancela con su aviso, que es lo que el dominio §8 le pide a la reevaluación.
- **Por qué no se hizo:** la 0017, punto 4, dice que una reserva que sigue en REACOMODO_PENDIENTE se reintenta. Saltearla cambiaría esa conducta y pediría una decisión, para un costo que hoy es solo tiempo y log. Además, si fallara la consulta inicial de `procesarEquipoNoOperativo`, esas pendientes esperarían una pasada más.
- **Si se retoma:** un conjunto con los equipos que pasaron por `reasignarReservasDe` en esta pasada, y saltear en el paso de las reservas las pendientes de esos equipos. Funciona porque `pasarAReacomodo` no cambia el equipo de la reserva.

**Mis documentos 10 y 12 no se reescriben, pero el 12 lleva una nota.** Un documento de un MR fusionado cuenta lo que se decidió en su momento, así que no se reescribe. Sí lleva una nota que remite al cambio, como hice con el documento 10 en el MR !70 (su sección 17 dice "Resuelto en el documento 12").
- **Documento 12 (MR !70):** propuso el texto viejo y lo justificó con el razonamiento que corrige la sección 4 de este documento. Su sección 17 suma una línea que remite acá. Nada más del documento cambia.
- **Documento 10 (MR !65):** no se toca. Su línea 521 ya remite al documento 12, y desde ahí se llega a este.

**Dónde aparece "se vuelve a intentar en la pasada siguiente" o la misma idea,** para avisar a cada dueña:

| Dueña | Archivo:línea | Qué dice | Qué hace falta |
|---|---|---|---|
| **B** (avisarle a Milagros) | [`0029-evento-atrasado.md:43`](../../decisiones/0029-evento-atrasado.md) | "la pasada siguiente lo repite" | Solo es cierto si al equipo le queda una reserva CONFIRMADA o CONDICIONAL. Una nota "Modificado por…" o una aclaración, si ella quiere |
| **B** | [`09-servicios-caidos.md:240`](../b/09-servicios-caidos.md) | "la pasada siguiente lo repite" y el texto viejo del WARN | El texto nuevo y la misma aclaración |
| **B** | [`09-servicios-caidos.md:596`](../b/09-servicios-caidos.md) | El texto viejo del WARN y "La pasada siguiente lo repite" | Igual |
| **B** | [`12-reasignacion-concurrencia.md:277`](../b/12-reasignacion-concurrencia.md) | Cita el texto viejo del WARN ("Resuelto en el MR !70") | Es histórico: a lo sumo una nota que remita a este documento |
| **A** (avisarle a Trinidad) | [`proceso-b.md:73`](../../procesos/proceso-b.md) | Cita el WARN viejo | El texto nuevo |
| **A** | [`proceso-b.md:207`](../../procesos/proceso-b.md) | "La pasada siguiente lo repite" (fila de la 0029) | R20 llega por la revisión de las noches o por el evento. Además, las reservas del equipo pasan a REACOMODO_PENDIENTE sin aviso, y la fila no lo dice |
| **A** | [`proceso-b.md:44-52`](../../procesos/proceso-b.md) y la diferencia 1 (línea 328) | Los pasos 2 y 3 comparten un bloque | Ya no: son dos pasos. La diferencia 1 queda resuelta |
| **A** | [documento 15 de A, :162 y :249](../a/15-proceso-b.md) | Cita el WARN viejo; el 249 lo describe como pendiente entre B y D | El texto nuevo; resuelto en este MR |
| **D** (mío) | [`proceso-c.md:210`](../../procesos/proceso-c.md) | Cita el WARN viejo | En mi MR de documentación (sección 15) |
| **D** (mío) | [documento 12, :59 y :138](12-reservas-properties-validacion.md); [documento 10, :521](10-proceso-b-e2e.md) | El texto viejo y su justificación | No se reescriben. El 12 lleva la nota en su sección 17; el 10 remite al 12 (arriba) |
| **D** (mío) | `ReevaluacionService.java` y `ReevaluacionServiceTest.java` | El WARN, el javadoc y el test | Corregidos en este MR |

- **Resuelto en el [documento 20](20-readme-y-resueltos.md)** (`docs/d-readme-y-resueltos`): la fila "Falla `quitarEquipo` en una noche" de la segunda tabla de la sección 4 dice "las reservas y las noches anteriores a la falla quedaron guardadas", y no es exacto. `procesarEquipoNoOperativo` llama a `quitarEquipo` recién después de recorrer todas las reservas, y `quitarEquipo` no se corta en la noche que falla: sigue con las demás y lanza al final. Así que las reservas ya se procesaron todas, y quedan sin el equipo todas las noches que no fallaron, antes o después de la que falló. El WARN no cambia, porque "lo que ya se guardó queda así" ya era cierto; se corrige el Javadoc de `ReevaluacionService.reasignarReservasDe`, que decía lo mismo que la fila.
