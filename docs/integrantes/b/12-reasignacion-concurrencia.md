# 12 · Reasignación: el evento y la reevaluación sobre la misma reserva
Autora: Milagros Cerutti (B) · MR: !63 · Estado: implementado y probado dentro del servicio (unitarios y PostgreSQL); de la colección del proceso C se volvió a correr solo la fase A · Rama: `fix/b-reasignacion-concurrencia` · Decisión: `docs/decisiones/0027-reasignacion-concurrente.md` (modifica `0018-reasignacion.md`, puntos 8 y 9); usa `0020-reserva-version.md` · Origen: documento 08, sección 17

## 1. Objetivo funcional

Cuando un equipo se rompe, sus reservas futuras se reasignan por dos caminos, porque el proceso C lo pide así:

- **el evento:** ms-equipamiento avisa a ms-observaciones (`POST /internal/eventos/equipos-no-operativos`);
- **la reevaluación:** D revisa cada hora (en el perfil `demo`, cada minuto) los equipos con reservas futuras y, si uno no está operativo, llama a la misma reasignación.

Las dos tareas arrancan en el segundo 0, así que a veces procesan **la misma reserva al mismo tiempo**. `@Version` hace que gane una sola, y los datos quedan bien. Pero la corrida que pierde lo informa como una falla, aunque la reserva ya quedó resuelta. Eso se vio en la colección del proceso C (documento 08, sección 17):

- **Un 500 falso:** ms-equipamiento recibe un error, deja el evento pendiente y lo vuelve a mandar un minuto después.
- **Un aviso en el log que no se guardó:** "Aviso al socio … Tu reserva se reasignó al equipo …" aparece dos veces, pero la segunda se deshizo.
- **Un WARN que no dice la verdad:** cuando pierde la reevaluación, escribe "No se pudo revisar el equipo 3: sus reservas quedan como estaban", y en realidad se reasignaron.

Esta tarea hace que la corrida que pierde distinga dos casos:
- **"la otra corrida ya resolvió esta reserva":** no es un error, y el evento responde 202;
- **"la reserva sigue esperando y no se pudo guardar":** sigue siendo un 5xx, para que ms-equipamiento reintente.

Además, la línea del aviso sale en el log solo si el cambio se pudo guardar.

## 2. Relación con el dominio

| Qué | Dominio v4 | Plan y decisiones |
|---|---|---|
| Reasignar o cancelar las reservas futuras del equipo | Proceso C, paso 6; R16; R17 | A.3 (evento, 202 después de procesar), C.4 |
| La reevaluación también revisa los equipos | Proceso B, paso 1 | Decisión 0017 (reevaluación horaria de D) |
| El aviso se reintenta hasta recibir un 2xx | §8 (consistencia del proceso C) | A.3: 5xx si el procesamiento falla; decisión 0018, punto 9 |
| Una transacción por reserva, y el aviso con ella | §8; proceso C, paso 6 | Decisión 0018, puntos 6 y 8; decisión 0008, punto 5 |
| Dos cambios a la vez sobre una reserva | — | Decisión 0020 (`@Version` en `Reserva`, de D) |

## 3. Responsabilidad arquitectónica

- **Por qué es de B:** el defecto está en `reasignacion/ReasignacionServiceImpl`, que es de B (plan 2.6). La decisión 0018 también es de B.
- **Dónde:** solo `reasignacion/ReasignacionServiceImpl.java`, sus tests, la decisión 0027 y la documentación de B (documentos 07, 08 y este).
- **Lo que no se toca:**
  - el paquete `reevaluacion/` de D: ni el cron, ni `ReevaluacionService`, ni su WARN;
  - el paquete `aviso/` de D: `AvisoServiceImpl` sigue escribiendo la línea del log como hoy;
  - `ReservaConsultas` y `ReservaComandos` (interfaces de D, Anexo A.6): no se agrega ningún método;
  - ms-equipamiento: sigue reintentando todo lo que no sea 2xx.
- **Revisora de la decisión:** D, porque cambia lo que recibe su reevaluación al llamar a `procesarEquipoNoOperativo` y porque precisa una consecuencia de su decisión 0020.

## 4. Decisiones de diseño

### 4.1 Lo que verifiqué en el código de develop

| Qué | Qué hace hoy | Consecuencia |
|---|---|---|
| `procesarEquipoNoOperativo` | Recorre `futurasActivasDeEquipo`. Si una reserva lanza cualquier `RuntimeException`, escribe WARN con el stack, sigue con las demás y llama a `quitarEquipo`. Al final lanza `IllegalStateException` | Un conflicto de versión se trata igual que una base caída |
| `aplicar` | En la transacción de la reserva, relee la reserva y compara estado, equipo, franja y que sea futura (`sigueIgual`). Si cambió, escribe INFO y no la toca. Si no cambió, aplica la acción, **avisa** y guarda | La relectura solo protege si la otra corrida ya confirmó **antes** de la relectura |
| El momento del conflicto | La reserva releída la sigue JPA. `guardar` no escribe nada: el `UPDATE … WHERE version = ?` sale en el `flush` del commit. Si la otra corrida confirmó entre la relectura y ese `UPDATE`, falla con `ObjectOptimisticLockingFailureException` | El aviso, y su línea en el log, ya se registraron antes del conflicto: es la línea que no se guardó |
| `AvisoServiceImpl.avisarSocio` (D) | Registra el aviso en la entidad y escribe el log en el momento | No hay forma de demorar esa línea sin tocar el paquete de D: hay que llamarlo después de que el conflicto ya no pueda pasar |
| `ConcurrenciaAdvice` (D) | Traduce `OptimisticLockingFailureException` a 409 | No actúa: lo que sale del método es `IllegalStateException`, y responde el manejador de commons con 500 |
| `ReevaluacionService.revisarEquipos` (D) | Atrapa cualquier excepción de `procesarEquipoNoOperativo` y escribe "No se pudo revisar el equipo N: sus reservas quedan como estaban" | Si `procesarEquipoNoOperativo` no lanza en el caso resuelto, ese WARN deja de salir en este caso sin tocar el código de D |
| `spring.jpa.open-in-view` | `false` | Una lectura fuera de la transacción de la reserva va a la base y no devuelve una copia en memoria |
| Cómo lo evita D en `ReservaService` | Su reserva es una copia que JPA no sigue: el `save` hace un `merge`, y Hibernate compara la versión **en ese momento**. Avisa después del `save` (decisión 0020, punto 4) | Es el mismo criterio: que el conflicto salte antes del aviso. En la reasignación hace falta un `flush`, porque la reserva sí la sigue JPA |

### 4.2 Distinguir "ya la resolvió otra corrida" de "no se pudo guardar"

**Elegida: si el guardado de una reserva falla por conflicto de versión, se la vuelve a leer, fuera de su transacción, y se decide según cómo quedó.**

| Cómo quedó la reserva al releerla | Qué significa | Qué se hace |
|---|---|---|
| Sigue en ese equipo, futura, CONFIRMADA o CONDICIONAL | Sigue esperando que este evento la procese: lo que la cambió fue otra cosa (por ejemplo, el socio la modificó) | **Falla, como hoy:** WARN y, al final, la excepción (5xx al evento). ms-equipamiento reintenta (decisión 0018, punto 9) |
| En otro equipo | La reasignó la otra corrida | **No es una falla:** INFO "la resolvió otra corrida", y se sigue |
| CANCELADA, FINALIZADA o cualquier estado no activo | La canceló la otra corrida (EQUIPO_NO_DISPONIBLE) o el socio | No es una falla |
| REACOMODO_PENDIENTE (en ese equipo) | La otra corrida no pudo verificar un equivalente y la dejó pendiente | No es una falla: la decisión 0018, punto 10, dice que una pendiente responde 202, porque la retoma la reevaluación |
| El turno ya empezó | Ya no es de la reasignación: la cancela la reevaluación (R16; decisión 0018, punto 11) | No es una falla |
| Ya no existe | No queda nada que procesar | No es una falla |
| La relectura también falla (por ejemplo, la base no responde) | No se sabe | Falla, como hoy |

**El criterio en una frase:** es una falla solo si la reserva **todavía aparecería en `futurasActivasDeEquipo` de ese equipo sin estar pendiente.** Es lo que este evento tendría que haber resuelto y no resolvió.

- **Se mira cómo quedó y no quién la cambió.** La base no guarda quién hizo el último cambio, y agregar un campo cambiaría la entidad de D. Además, al evento le importa una sola cosa: si queda algo por hacer en ese equipo.
- **Solo ante un conflicto de versión.** Cualquier otra excepción (la base caída, un error del State) sigue siendo una falla sin releer nada. Así no cambia ningún caso que hoy ya funciona.
- **Reconocer el conflicto:** sale como `OptimisticLockingFailureException` de Spring si lo detecta el commit, y como `jakarta.persistence.OptimisticLockException` si lo detecta el `flush` (4.3). Se aceptan las dos.

**Alternativas descartadas:**

| Alternativa | Por qué no |
|---|---|
| **Tratar todo conflicto de versión como 202** | Si lo que cambió la reserva no fue una reasignación (el socio la modificó y sigue en el equipo roto), nadie la procesaría hasta la próxima reevaluación, que fuera del demo es una hora después. Contradice la decisión 0018, punto 9 |
| **Responder 409 con `ConcurrenciaAdvice`** | Para ms-equipamiento, un 409 es igual que un 500: no es 2xx y reintenta. Solo cambia el número, y el error sigue siendo falso |
| **Bloquear la reserva al releerla (`SELECT … FOR UPDATE`)** | Haría esperar a la segunda corrida hasta que la primera confirme, y la relectura de `aplicar` vería el cambio sin ningún conflicto. Es la solución más limpia, pero necesita un método nuevo en `ReservaConsultas` (Anexo A.6, de D) y cambia el contrato. Queda como sugerencia en la sección 17 |
| **Desfasar los crons** (por ejemplo, la reevaluación en el segundo 30) | El cron de la reevaluación es de D. Además, solo achicaría la probabilidad: con una consulta lenta a ms-socios, las dos corridas se pueden seguir superponiendo |
| **Que la reevaluación no llame a `procesarEquipoNoOperativo` si hay un evento pendiente** | ms-observaciones no sabe qué eventos están pendientes en ms-equipamiento, y es código de D |

### 4.3 La línea del aviso, solo si se guardó

**Elegida: en la transacción de cada reserva, el orden pasa a ser "cambiar el estado → guardar → `flush` → avisar".** El `flush` manda el `UPDATE` en ese momento. Si la otra corrida ya confirmó, el conflicto salta ahí, antes de llamar a `avisarSocio`, y no queda ninguna línea en el log. Si el `UPDATE` pasa, la fila queda bloqueada hasta el commit, así que nadie más puede cambiarla en el medio. El aviso se registra después, sobre la misma entidad que sigue JPA, y se guarda en el mismo commit: el cambio y el aviso siguen siendo atómicos (decisión 0018, punto 8).

- **Cómo se hace el `flush`:** con el `EntityManager` de JPA, inyectado en `ReasignacionServiceImpl`. No es un bean de otra integrante sino de Spring, así que no agrega flechas al grafo del plan 1. `ReservaComandos` (de D) no tiene un "guardar y escribir ya", y no se le agrega.
- **Modifica la decisión 0018, punto 8,** que dice "antes de guardar, porque `AvisoService` no guarda". Sigue sin guardar: el aviso se registra en la entidad, y el commit lo escribe. Solo se mueve después del `flush`. Es el mismo criterio que la decisión 0020, punto 4 (D), y la 0026, punto 8 (A): primero guardar, después avisar.
- **Lo que queda:** si el commit falla **después** del `flush` (por ejemplo, se cae la base en ese instante), la línea ya escrita queda. Es la misma ventana que D y A aceptaron, y ya no es la del caso normal de esta carrera.
- **Cuesta un `UPDATE` más por reserva reasignada o cancelada:** el del aviso, en el commit. La versión sube 2 en lugar de 1. Nadie depende del número exacto de la versión.

**Alternativas descartadas:**

| Alternativa | Por qué no |
|---|---|
| Mover la línea del log a después del commit | La línea está dentro de `AvisoServiceImpl`, que es de D |
| Avisar en otra transacción, después del commit | El cambio y el aviso quedarían separados: si se cae en el medio, la reserva queda reasignada sin aviso (contradice la decisión 0018, punto 8) |
| Registrar el aviso con `reserva.registrarAviso` sin pasar por `AvisoService` | Se saltea el servicio de avisos de D (decisión 0005), y la reasignación sería el único lugar que avisa sin log |

### 4.4 El WARN que no dice la verdad

- **El de la reevaluación** ("sus reservas quedan como estaban") lo escribe `ReevaluacionService`, que es de D. Con 4.2, en el caso resuelto `procesarEquipoNoOperativo` ya no lanza la excepción, así que ese WARN **deja de salir en esta carrera** sin tocar su código. Cuando sale por una falla de verdad, el texto sigue sin ser exacto: las reservas que sí se procesaron quedaron guardadas. Queda como sugerencia para D en la sección 17.
- **El de la reasignación** ("No se pudo procesar la reserva N del equipo M", con el stack) pasa a salir solo cuando hay una falla de verdad. En el caso resuelto, sale una línea INFO sin stack: "La reserva N ya la resolvió otra corrida (ahora en el equipo X, estado Y): no es una falla".
- **El mensaje de la excepción final** no cambia: sigue diciendo que no se pudieron procesar todas, y ahora siempre es cierto.

### 4.5 Qué cambia para cada camino

| Caso | Hoy | Con esta tarea |
|---|---|---|
| El evento pierde contra la reevaluación | 500, reintento al minuto, dos líneas "Aviso al socio", WARN con stack | 202, una línea "Aviso al socio" (la de la reevaluación), INFO |
| La reevaluación pierde contra el evento | WARN con stack en la reasignación y WARN "quedan como estaban" en la reevaluación | INFO en la reasignación; la reevaluación sigue sin WARN |
| Conflicto, y la reserva sigue en el equipo roto | 500 y reintento | Igual: 500 y reintento |
| Cualquier otra falla al guardar | 500 y reintento | Igual |
| Sin carrera | 202 | 202, igual (el `flush` no cambia el resultado) |

## 5. Estructura de archivos

Rutas de código bajo `ms-observaciones/src/.../observaciones/`.

| Archivo | Nuevo o modificado | Responsabilidad |
|---|---|---|
| `reasignacion/ReasignacionServiceImpl.java` | Modificado | La relectura después de un conflicto (`laResolvioOtraCorrida`, `sigueSinResolver`), el `flush` antes del aviso (`escribirYa`) y el `EntityManager` en el constructor |
| Test `reasignacion/ReasignacionServiceImplTest.java` | Modificado | 13 tests nuevos y uno que cambia: `avisaAntesDeGuardar` pasa a `guardaYEscribeAntesDeAvisar` |
| Test `reasignacion/ReasignacionPersistenciaTest.java` | Modificado | Dos tests nuevos contra PostgreSQL: la carrera real y el conflicto sin resolver, con el log capturado |
| `docs/decisiones/0027-reasignacion-concurrente.md` | Nuevo | La decisión. Modifica la 0018, puntos 8 y 9 |
| `docs/decisiones/0018-reasignacion.md` | Modificado | Una viñeta "Modificado por la decisión 0027" en los puntos 8 y 9 |
| `docs/contratos/interfaces-observaciones.md` | Modificado (de D) | Una oración en las adiciones de la 0018: qué conflicto de versión no cuenta como "no se pudo guardar". La firma no cambia |
| `docs/integrantes/b/07-reasignacion.md` | Modificado | Sección 11 (fila del 202) y sección 17 (el 500, resuelto) |
| `docs/integrantes/b/08-proceso-c-e2e.md` | Modificado | Sección 17: el 500, resuelto en esta rama |
| `docs/integrantes/b/12-reasignacion-concurrencia.md` | Nuevo | Este documento |

## 6. Explicación del código

- **`procesarEquipoNoOperativo` (modificado).** Lo llaman el controller del evento y la reevaluación de D. En el `catch` de cada reserva, si la excepción es `OptimisticLockingFailureException`, le pregunta a `laResolvioOtraCorrida`. Si contesta que sí, sigue con la siguiente reserva sin marcar falla. Cualquier otra excepción, o un conflicto con la reserva sin resolver, va al WARN de siempre y, al final, a la `IllegalStateException`.
- **`laResolvioOtraCorrida(reservaId, equipoId)` (nuevo, privado).** Relee la reserva con `buscarPorId`, fuera de la transacción de la reserva, que ya se deshizo. Con `open-in-view: false`, la lectura va a la base.
  - Si la reserva ya no existe, o si `sigueSinResolver` da falso, registra INFO con el estado y el equipo actuales y devuelve verdadero.
  - Si la relectura falla, registra WARN y devuelve falso: no se sabe.
- **`sigueSinResolver(reserva, equipoId)` (nuevo, privado).** CONFIRMADA o CONDICIONAL, en ese equipo y futura (con el `Clock`). Es "lo que este evento todavía tendría que resolver". Las REACOMODO_PENDIENTE quedan afuera a propósito (decisión 0018, punto 10).
- **`aplicar` (modificado).** El `switch` ahora es una expresión que cambia el estado y devuelve el mensaje del aviso (o `null`). Después: `comandos.guardar`, `escribirYa` y, si hay mensaje, `avisarSocio`. El aviso se registra sobre la misma entidad, que sigue JPA, así que el commit lo guarda.
- **`escribirYa` (nuevo, privado).** Hace `entityManager.flush()`. Si falla, traduce la excepción con `EntityManagerFactoryUtils.convertJpaAccessExceptionIfPossible`. El `EntityManager` compartido lanza las de JPA (`jakarta.persistence.OptimisticLockException`), y las demás piezas esperan las de Spring: el `catch` de `procesarEquipoNoOperativo` y el de la reevaluación de D cuando llama a `reintentar`.
- **El constructor** recibe el `EntityManager`. Spring Data JPA registra uno compartido que se puede inyectar por constructor. Es de Spring, no de otra integrante (reglas del equipo, regla 4).

## 7. Flujo de ejecución

La carrera, con el evento perdiendo (el caso del 500 del documento 08):

```mermaid
sequenceDiagram
    participant R as Reevaluación (scheduling-1)
    participant E as Evento (http-nio)
    participant S as ReasignacionServiceImpl
    participant DB as PostgreSQL
    R->>S: procesarEquipoNoOperativo(3)
    E->>S: procesarEquipoNoOperativo(3)
    Note over R,E: las dos consultan a ms-equipamiento y a ms-socios
    S->>DB: (R) relectura, versión v
    S->>DB: (E) relectura, versión v
    S->>DB: (R) guardar + flush: UPDATE … WHERE version = v
    S->>S: (R) avisarSocio: una línea en el log
    S->>DB: (R) commit (versión v+2)
    S->>DB: (E) guardar + flush: UPDATE … WHERE version = v → 0 filas
    Note over S: (E) OptimisticLockingFailureException, antes del aviso; se deshace
    S->>DB: (E) buscarPorId: ahora en el equipo 4
    S->>S: (E) INFO "ya la resolvió otra corrida"
    S-->>E: sin excepción → 202
```

Si la carrera es más ajustada, el `UPDATE` de la que pierde espera el bloqueo de la fila hasta que la otra confirma, y después no encuentra la versión: el resultado es el mismo. Si la que pierde es la reevaluación, `procesarEquipoNoOperativo` tampoco lanza, y su WARN "quedan como estaban" no sale.

## 8. Interacciones

No cambia ninguna. Se usa una lectura más de `ReservaConsultas.buscarPorId` (D), solo después de un conflicto de versión. ms-equipamiento recibe 202 donde antes recibía 500.

## 9. Persistencia

Sin entidades ni columnas nuevas.
- **Un `UPDATE` más por reserva reasignada o cancelada:** el primero, en el `flush`, con el cambio de estado; el segundo, en el commit, con el aviso. La versión sube 2 por cada reasignación, y nadie depende del número exacto.
- **El bloqueo de la fila** se toma en el `flush` y dura hasta el commit, que viene enseguida: no hay llamadas remotas en el medio (decisión 0018, punto 6).

## 10. Validaciones y reglas

| Regla | Dónde | Cómo |
|---|---|---|
| 5xx si el procesamiento falla (A.3; 0018, punto 9, modificado por la 0027, punto 1) | `procesarEquipoNoOperativo` | La falla cuenta salvo un conflicto de versión con la reserva ya resuelta |
| Una pendiente no es una falla (0018, punto 10) | `sigueSinResolver` | REACOMODO_PENDIENTE no cuenta como sin resolver |
| Solo reservas futuras (R16; 0018, punto 11) | `sigueSinResolver`, con el `Clock` | `inicio > ahora`, estricto, igual que `esFutura` |
| Aviso dentro de la transacción y solo si se guarda (0018, punto 8, modificado por la 0027, punto 2) | `aplicar`, `escribirYa` | Guardar, `flush` y recién después avisar |
| Transiciones por el State (0008) | `aplicar` | Sin cambios: `pasarAReacomodo`, `reasignar` y `cancelar` |

## 11. Manejo de errores

| Caso | Antes | Ahora |
|---|---|---|
| Conflicto de versión; la reserva quedó en otro equipo, no activa, pendiente, con el turno empezado o borrada | 500 `ERROR_INTERNO` | **202**, INFO sin stack |
| Conflicto de versión; la reserva sigue CONFIRMADA o CONDICIONAL, futura y en el equipo | 500 | 500, igual |
| Conflicto de versión y la relectura falla | 500 | 500 (WARN de la relectura y WARN de la reserva) |
| Otra falla al guardar | 500 | 500, igual, sin releer |
| Conflicto en `reintentar` (desde la reevaluación) | `OptimisticLockingFailureException` del commit | La misma excepción de Spring, desde el `flush` o desde el commit: la reevaluación de D la atrapa como antes |

El 500 sigue saliendo con el ProblemDetail del manejador de commons (`ERROR_INTERNO`). Con el 202 no hay cuerpo.

## 12. Seguridad

No cambia. El endpoint sigue exigiendo el rol SERVICIO, y la reasignación sigue corriendo solo desde el evento y desde la reevaluación (decisión 0018, punto 12).

## 13. Pruebas

Comando: `cd ms-observaciones && ./mvnw test` (con Docker, por Testcontainers, y sin nada más usando Docker). Antes de empezar: **1101 tests, 0 fallos**. Al terminar: **1116 tests, 0 fallos**: son 15 nuevos.

| Test | Tipo | Qué prueba |
|---|---|---|
| `guardaYEscribeAntesDeAvisar` | Unitario | El orden: `guardar`, `flush` y `avisarSocio` |
| `siElFlushChocaNoSeAvisa` | Unitario | Si el `flush` lanza el conflicto, `avisarSocio` no se llama y la transacción se deshace |
| `siLaOtraCorridaYaLaReasignoNoEsUnaFalla` | Unitario | Conflicto y, al releer, en el Dobson B: sin excepción, y `quitarEquipo` se llama igual |
| `siLaOtraCorridaLaDejoEnUnEstadoQueNoNecesitaElEventoNoEsUnaFalla` (3) | Unitario | CANCELADA, FINALIZADA y REACOMODO_PENDIENTE |
| `siElTurnoYaEmpezoNoEsUnaFalla`, `siYaNoExisteNoEsUnaFalla` | Unitario | Los otros dos casos resueltos |
| `siSigueEnElEquipoSinResolverSigueSiendoUnaFalla` (2) | Unitario | CONFIRMADA y CONDICIONAL en el equipo roto: 5xx, como hoy, y sin aviso |
| `siLaRelecturaFallaSigueSiendoUnaFalla` | Unitario | Sin relectura no se sabe: 5xx |
| `otraFallaAlGuardarNoRelee` | Unitario | Una falla que no es de versión no relee |
| `elConflictoQueDetectaElCommitTambienSeRelee` | Unitario | El conflicto que llega desde el commit, con la excepción de Spring, se trata igual |
| `elConflictoDelFlushSaleComoElDeSpring` | Unitario | `reintentar` lanza `OptimisticLockingFailureException`: la que atrapa la reevaluación de D |
| `dosCorridasALaVezGanaUnaYLaOtraTerminaSinFalla` | PostgreSQL | **La carrera real:** dos `procesarEquipoNoOperativo` sobre la misma reserva, cada uno en su hilo y con su transacción. La segunda confirma entre la relectura y el `flush` de la primera. La primera termina sin excepción (el evento respondería 202), la reserva queda en el Dobson B con su aviso, y en el log hay **una sola** línea "Aviso al socio" y un INFO "ya la resolvió otra corrida" |
| `siOtroCambioLaDejaEnElEquipoRotoSigueSiendoUnaFallaYNoQuedaLineaDeAviso` | PostgreSQL | Otra transacción cambia la reserva sin resolverla (le registra otro aviso). Sale la excepción, la reserva sigue en el equipo 3, y **no hay ninguna línea de aviso** de la reasignación en el log |

**Cómo se arma la carrera con la base real:** el `@MockitoSpyBean` de `ReservaComandos` intercepta el primer `guardar`. En ese momento, la primera corrida ya releyó la reserva en su transacción y todavía no mandó el `UPDATE`. Ahí lanza la otra corrida en un hilo aparte, con su propia transacción, y espera a que confirme. La primera no tiene ningún bloqueo tomado (solo leyó), así que la otra no se traba. Después, el `guardar` real y el `flush` de la primera chocan con la versión nueva. El log se lee con `OutputCaptureExtension`, y `AvisoServiceImpl` es el real.

**Pruebas inversas (código roto a propósito y restaurado):**

| Cambio | Tests que fallan |
|---|---|
| Sin la relectura (`if (false && laResolvioOtraCorrida(…))`) | 8 unitarios: todos los "no es una falla" y `siElFlushChocaNoSeAvisa`, que no espera la excepción. Y **`dosCorridasALaVezGanaUnaYLaOtraTerminaSinFalla`** con la base real |
| Sin el `flush` (`escribirYa` comentado) | **`guardaYEscribeAntesDeAvisar` y `siElFlushChocaNoSeAvisa`**. También los dos de PostgreSQL: en la carrera quedan dos líneas de aviso, y en el conflicto sin resolver queda una línea de un aviso que no se guardó. Los demás unitarios del conflicto fallan porque lo inyectan en el `flush` |

**La colección del proceso C, fase A, con el arreglo:** se volvió a correr con esta rama, de `00-preparacion` a `03-limpieza-fase-a`, en el perfil `demo`. Pasaron todos los tests. Los dos eventos de daño (recorridos 3 y 5) se entregaron en el intento 1, sin ningún 500. Muestra que el arreglo no rompe la reasignación de punta a punta (recorridos 3 y 5). No prueba que la carrera esté resuelta: que se cruce depende del segundo en que cae el evento, y esta vez la entrega no coincidió con la reevaluación. La carrera la prueba el test de PostgreSQL.

**Lo que NO se probó:**
- **La fase B de la colección (los cierres) y el recorrido 6 con el arreglo.** Solo se volvió a correr la fase A. El arreglo toca la reasignación, que en la fase B corre en el recorrido 4 y en el recorrido 6.
- **El 202 por HTTP en la carrera.** El test llama al servicio. Que "sin excepción" sea 202 ya lo prueban `EventoEquipoControllerTest` y `EventoEquipoFlujoTest`.
- **El caso en que pierde la reevaluación, con su código real.** El WARN de D deja de salir porque `procesarEquipoNoOperativo` no lanza, y eso es lo que prueban los tests de arriba. No hay un test que corra `ReevaluacionService` en la carrera: es de D.
- **Un commit que falla después del `flush`:** queda la línea del aviso (sección 17).

## 14. Configuración

- **Dependencias:** ninguna nueva. `EntityManagerFactoryUtils` es de spring-orm, que ya está con Spring Data JPA.
- **Parámetros, variables y puertos:** ninguno nuevo. No se toca ningún cron.
- **Comandos:** `cd ms-observaciones && ./mvnw test`.

## 15. Integración con el resto

**Ofrece:** el mismo `ReasignacionService`, con las mismas firmas (Anexo A.6). Lo que cambia es el comportamiento ante un conflicto de versión ya resuelto: no lanza.

**Usa:** lo mismo que antes, más el `EntityManager` de Spring.

**Para D (revisora de la decisión 0027):**
- `procesarEquipoNoOperativo` lanza menos: en la carrera ya no llega su WARN "quedan como estaban".
- `reintentar` sigue lanzando `OptimisticLockingFailureException` ante un conflicto, y su `catch` (`cambioMientrasSeProcesaba`) sigue funcionando.
- La oración agregada en `docs/contratos/interfaces-observaciones.md`, en las adiciones de la 0018.

**No le corresponde:** el cron de la reevaluación, `ReevaluacionService` y `AvisoServiceImpl` (D). `ReservaConsultas` y `ReservaComandos` no cambian.

## 16. Relación con el enunciado

- **Consistencia eventual entre servicios, sin falsos errores:** el evento se entrega en el primer intento aunque la reevaluación haya hecho el trabajo, y ms-equipamiento solo reintenta cuando de verdad queda algo por hacer.
- **Concurrencia con bloqueo optimista:** `@Version` decide quién gana, y la que pierde reconoce que la reserva ya quedó resuelta en lugar de informar una falla.
- **Logs que se pueden usar como evidencia:** cada aviso que figura en el log se guardó (salvo la ventana de la sección 17), y los WARN con stack quedan para las fallas de verdad.

## 17. Limitaciones y pendientes

- **Si el commit falla después del `flush`** (por ejemplo, se cae la base en ese instante), la línea del aviso ya escrita queda. Es la misma ventana que aceptaron D (decisión 0020) y A (decisión 0026). Ya no es la de esta carrera.
- **Sugerencia para D: bloquear la reserva en la relectura.** Con un `buscarPorIdParaActualizar` (`SELECT … FOR UPDATE`) en `ReservaConsultas`, la segunda corrida esperaría a la primera, y la relectura de `aplicar` vería el cambio sin ningún conflicto: no harían falta ni el `flush` ni la relectura después del choque. Cambia el contrato de D (Anexo A.6), así que no se hizo acá.
- **Resuelto en el MR !70 de D:** `revisarEquipos` ahora separa las dos fallas. Si `procesarEquipoNoOperativo` lanza, escribe "No se pudieron procesar todas las reservas del equipo N: se vuelve a intentar en la pasada siguiente". (**Actualizado con el MR !79 de D:** ese texto cambió otra vez, a uno que vale en las tres causas de la falla; ver el [documento 15 de D](../d/15-reevaluacion-pasos.md), sección 4.) Lo que sigue es la sugerencia original. **Sugerencia para D: el texto del WARN de la reevaluación.** Cuando `procesarEquipoNoOperativo` lanza por una falla real, "sus reservas quedan como estaban" no es exacto: las que se pudieron procesar quedaron guardadas. Algo como "No se pudieron procesar todas las reservas del equipo N" diría la verdad.
- **Sugerencia para D: los crons.** `eventos.reintento.cron` y `reevaluacion.cron` arrancan en el segundo 0. Con este arreglo la coincidencia ya no da errores. Si D quiere menos trabajo repetido, puede correr la reevaluación en otro segundo; no es necesario.
- **De la colección del proceso C se volvió a correr solo la fase A** (sección 13). La fase B y el recorrido 6 no. El arreglo está probado con dos corridas reales contra PostgreSQL (sección 13). Volver a correr la colección no garantiza reproducir la carrera, porque depende del segundo en que cae el evento.
- **La versión sube 2 por reasignación.** No afecta a nadie hoy. Si algún día se expone la versión (por ejemplo, para un `If-Match`), hay que tenerlo en cuenta.
- **Resuelto: la decisión 0027 en estado "propuesta"** quedó aceptada con el MR !63, con D como revisora.
