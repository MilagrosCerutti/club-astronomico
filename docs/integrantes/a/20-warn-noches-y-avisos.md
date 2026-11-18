# 20 · Dos WARN en la revisión de equipos de las noches, y el texto del aviso en `proceso-b.md`

Autora: Trinidad Sivoff (A) · MR: !93 · Revisora: Valentina Bolaño (D), por la revisión en anillo (plan 6.5) y porque el criterio es el de su MR !79 · Estado: el arreglo del WARN, con sus tests, y la corrección de `proceso-b.md` (sección 6.2) · Rama: `fix/a-warn-noches-y-avisos`, desde `develop` en `1de842d`, con `develop` traído en `a6bd836` (MR !92 de D) · Decisiones: no hay una decisión nueva; usa la 0028 (puntos 4, 8 y 11) · Continúa: documento 15, sección 17 ("Dos WARN que no decían bien qué pasó", punto 1), y documento 15 de D, sección 4

## 1. Objetivo funcional

En el documento 15, sección 17, dejé anotados dos WARN que no decían bien qué había pasado. El segundo, el de `ReevaluacionService.reasignarReservasDe`, lo resolvió D en el MR !79. **El primero, el mío, se resuelve acá.** Está en `NochePublicaServiceImpl.revisarEquipos`.

Antes, la consulta del equipo y `quitarEquipo` iban dentro del mismo `try`, y las dos fallas escribían el mismo WARN: `No se pudo revisar el equipo N: sus noches quedan como estaban en esta pasada`. Cuando la que fallaba era `quitarEquipo`, el texto era falso: las noches procesadas antes de la falla ya habían cambiado, cada una en su transacción (0028, punto 11).

**Aclaración, por la revisión de D después de fusionado:** no son solo las noches anteriores a la falla. `quitarEquipo` no se corta en la noche que falla: sigue con las demás y lanza al final (0028, punto 11), así que quedan sin el equipo todas las que no fallaron, antes o después de la que falló. Ya está corregido en el Javadoc de `revisarEquipos`, en `proceso-b.md` y en `proceso-d.md` (MR !95).

Ahora cada falla se atrapa por separado y escribe su propio WARN.

El documento 15 no se toca, porque es de un MR ya fusionado (el !76). Este documento deja escrito que ese pendiente quedó resuelto.

## 2. Relación con el dominio

- **Dominio §8:** si ms-equipamiento no responde, se sigue con el último estado conocido. No se asume que el equipo se rompió.
- **R20:** un equipo que deja de estar operativo se quita de sus noches.
- **Decisión 0028:**
  - punto 4: si falla la consulta de un equipo, se saltea en esta pasada;
  - punto 8: repetir `quitarEquipo` es seguro;
  - punto 11: cada noche va en su transacción, y una noche que falla no corta a las demás.

## 3. Responsabilidad arquitectónica

| Pieza | Dueña |
|---|---|
| `NochePublicaServiceImpl` y `NochePublicaServiceQuitarEquipoFallasTest` | A |
| `ReevaluacionService`, de donde sale el criterio | D: no se toca |
| `proceso-b.md` | A (lo escribí en el MR !76) |

## 4. Decisiones de diseño

| Tema | Alternativas | Elegida y por qué |
|---|---|---|
| Cómo separar los dos casos | a) Un solo `catch` que mire el tipo de excepción; b) dos `try`, uno para la consulta y otro para `quitarEquipo` | **b),** el mismo criterio que D en `ReevaluacionService.revisarEquipos` (documento 15 de D, sección 4). a) no sirve: las dos fallas pueden ser `IllegalStateException`. Lo que distingue los casos es *dónde* falló, no la clase de la excepción |
| El texto del primer WARN | Cambiarlo; dejarlo igual | **Igual.** Si falla la consulta, no se llama a `quitarEquipo` y ninguna noche cambia, así que el texto ahora es cierto siempre. Además, `docs/procesos/proceso-d.md:299` lo cita para el caso "no responde" y sigue siendo correcto |
| El texto del segundo WARN | Nombrar la noche que falló; decir lo que vale en cualquier punto de la falla | **Lo que vale siempre,** como el texto de D para `reasignarReservasDe`. `quitarEquipo` ya escribe su propio WARN por cada noche que falla (`No se pudo quitar el equipo N de la noche M`) |
| La causa | En el texto | **En la excepción,** último argumento del `log.warn`. Queda en el stack trace |

## 5. Estructura de archivos

| Archivo | Nuevo o modificado | Responsabilidad |
|---|---|---|
| `ms-observaciones/src/main/.../noche/NochePublicaServiceImpl.java` | Modificado | `revisarEquipos` con dos `try` y dos WARN; Javadoc con los dos casos |
| `ms-observaciones/src/test/.../noche/NochePublicaServiceQuitarEquipoFallasTest.java` | Modificado | Un test ajustado y uno nuevo (sección 13) |
| `docs/procesos/proceso-b.md` | Modificado | El texto del aviso de advertencias del MR !92, el `DEMO_REEVALUACION_CRON` del perfil `demo`, los dos WARN de las noches con sus enlaces corregidos, y el código del encabezado (sección 6.2) |
| `docs/integrantes/a/20-warn-noches-y-avisos.md` | Nuevo | Este documento |

| # | Commit | Mensaje |
|---|---|---|
| 1 | `b76b248` | `fix(obs-noche): un WARN para la consulta del equipo y otro para quitarEquipo` |
| 2 | `8f26d2b` | `docs(proceso-b): aviso de advertencias del MR !92, los dos WARN de las noches y DEMO_REEVALUACION_CRON` |
| 3 | — | El de este documento |

## 6. Explicación del código

### 6.1 Los dos WARN de `revisarEquipos`

En [NochePublicaServiceImpl.java](../../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/noche/NochePublicaServiceImpl.java), `revisarEquipos` recorre los equipos de las noches PROGRAMADAS sin terminar, y por cada uno:

1. **Consulta el equipo** en su propio `try`. Si falla, escribe el primer WARN y sigue con el próximo equipo (`continue`).
2. **Si el equipo está OPERATIVO,** lo guarda en el mapa `operativos` y sigue con el próximo.
3. **Si no está operativo, llama a `quitarEquipo`** en otro `try`. Si falla, escribe el segundo WARN y sigue con el próximo.

| WARN | Cuándo sale | Qué quedó en las noches |
|---|---|---|
| `No se pudo revisar el equipo N: sus noches quedan como estaban en esta pasada` | Falló la consulta del equipo a ms-equipamiento: no respondió, el circuito está abierto, respondió 404, etc. (0028, punto 4) | Nada cambió: no se llamó a `quitarEquipo` |
| `No se terminó de quitar el equipo N de sus noches: las que ya se guardaron quedan así, y las demás se vuelven a revisar en las pasadas siguientes` | El equipo no está operativo y `quitarEquipo` lanzó porque falló alguna de sus noches (0028, punto 11) | Las noches anteriores a la falla ya se guardaron sin el equipo. La que falló sigue PROGRAMADA con el equipo, así que la pasada siguiente vuelve a encontrarlo y repite `quitarEquipo`, que se puede repetir (punto 8). **Aclaración, por la revisión de D después de fusionado:** no solo las anteriores. `quitarEquipo` sigue con las demás noches y lanza al final, así que quedan sin el equipo todas las que no fallaron, antes o después de la que falló. Ya está corregido en el Javadoc, en `proceso-b.md` y en `proceso-d.md` (MR !95) |

**La fila de la línea 177 del documento 15 describe el comportamiento anterior.** Dice que `No se pudo revisar el equipo N: sus noches quedan como estaban en esta pasada` sale si *"ms-equipamiento no respondió, o falló `quitarEquipo`"*. Desde esta rama, ese texto sale solo si falló la consulta, y la falla de `quitarEquipo` tiene su propio WARN (el segundo de la tabla). No se corrige ahí porque el documento 15 es de un MR fusionado.

### 6.2 El texto del aviso en `proceso-b.md` (MR !92)

El MR !92 de D cambió el aviso de advertencias de las reservas: antes mostraba los códigos del enum entre corchetes (`[CLIMA_DESFAVORABLE]`), y ahora muestra una frase por advertencia. Lo arma `ReevaluadorReserva.mensajeDeAdvertencias` ([ReevaluadorReserva.java:256-264](../../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/reevaluacion/ReevaluadorReserva.java#L256-L264)): une las frases con comas y pone "y" antes de la última. Si no queda ninguna advertencia, sigue diciendo "Tu reserva ya no tiene advertencias". Las frases salen de `frase` ([270-279](../../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/reevaluacion/ReevaluadorReserva.java#L270-L279)):

| Advertencia | Frase |
|---|---|
| `RIESGO_ROCIO` | riesgo de rocío por la humedad |
| `CLIMA_DESFAVORABLE` | pronóstico desfavorable que todavía puede cambiar |
| `CIELO_SIN_VERIFICAR` | falta verificar el cielo |
| `CLIMA_SIN_VERIFICAR` | falta verificar el clima |
| `ESTADO_NO_CONFIRMADO` | no se pudo actualizar el pronóstico |
| Un valor nuevo sin frase | El nombre del valor (`default`) |

Lo que cambió en [`proceso-b.md`](../../procesos/proceso-b.md):

| Dónde | Antes | Ahora |
|---|---|---|
| Encabezado y "Fuentes" | Código de `develop` al 15/11/2026 (`a380711`, con el MR !79 de D) | Código de `develop` al 17/11/2026 (`a6bd836`, con el MR !92 de D) más esta rama (MR !93). Entre `a380711` y `a6bd836`, `ReevaluadorReserva` cambia solo desde la línea 252 y `NochePublicaServiceImpl` no cambia, así que sus líneas citadas siguen valiendo. Las que se corren son las de `NochePublicaServiceImpl`, por el commit 1 (abajo) |
| "Cuándo corre", el cron | El valor del perfil `demo` | Suma que ese valor es el de `DEMO_REEVALUACION_CRON` por defecto, que `docker-compose.demo.yml:30` pasa como `REEVALUACION_CRON`. C lo usa en su documento 07 para apagar la pasada. El resto coincide con `reservas.yml`: `0 0 * * * *`, y `0 * * * * *` en `demo` |
| Paso 3, avisos | "Cambiaron las advertencias de tu reserva: […]" | El texto con las frases, con un ejemplo |
| Evidencia, criterio 2 | Lo que se vio el 10/11/2026 | **Lo mismo,** porque es lo que pasó en esa corrida, más una aclaración: desde el MR !92 el aviso dice "… pronóstico desfavorable que todavía puede cambiar", y la colección ya lo espera así (`02-advertida.yml:54-55`) |

**Los dos WARN del commit 1, en el mismo MR.** `proceso-b.md` describe el código como va a quedar en `develop` cuando se fusione esta rama:

| Dónde | Antes | Ahora |
|---|---|---|
| Proceso, `evaluarNochesProximas()`, paso 1 | "si no responde, se saltea en esta pasada con un WARN", sin nombrarlo, y nada sobre la falla de `quitarEquipo` | Los dos WARN con su texto, su línea (`170-173` y `180-183`) y qué quedó en las noches en cada caso (sección 6.1), más una línea que remite al criterio de D y a este documento |
| Fallas, fila de ms-equipamiento | "Paso 5: el equipo se saltea con un WARN" | Nombra el primer WARN, con su línea |
| "Lo demás que encontré" | "un WARN mío … que no dice bien qué pasó" | Resuelto en esta rama, con dos WARN (este documento) |

El commit 1 suma 17 líneas netas a `NochePublicaServiceImpl`, todas dentro de `revisarEquipos` (desde la 146). Los enlaces que terminan después se corrigieron, verificados contra el código de esta rama:

| Enlace | Antes | Ahora | Qué marca |
|---|---|---|---|
| `evaluarNochesProximas()` | 132-214 | 132-231 | Del método hasta el final de `avisarUnaVezQueFaltanDatos` |
| Open-Meteo caído, noches | 203-214 | 220-231 | El `default` del veredicto y `avisarUnaVezQueFaltanDatos` |
| `finalizarNochesTerminadas()` | 225-233 | 242-250 | El método entero |
| Diferencias, el `Clock` de las noches | 82, 133 y 226 | 82, 133 y 243 | Las tres lecturas de `reloj.instant()` |

**Lo que se revisó y no cambió:** la línea de "una pasada por vez" sigue siendo cierta. ms-observaciones no define un `TaskScheduler` propio ni `spring.task.scheduling.pool.size`, así que Spring usa un solo hilo, y el único `@Scheduled` es `ReevaluacionTarea`. No hay otros lugares de `proceso-b.md` con el texto viejo.

**El texto viejo en archivos de otras integrantes.** No se tocan:
- `d/10-proceso-b-e2e.md` (líneas 59, 61, 328, 353, 452 y 520) y `d/16-pendientes-documentacion.md` (75, 76 y 346) son de MR fusionados. El !92 les suma una línea "Resuelto";
- las dos colecciones del proceso B (`02-advertida.yml` y `02-estado-no-confirmado.yml`) ya las actualizó el !92.

## 7. Flujo de ejecución

No cambia el orden. `evaluarNochesProximas` revisa primero los equipos y después evalúa el clima de las noches (0028, punto 1). Lo único que cambia es qué WARN se escribe cuando algo falla.

## 8. Interacciones

No cambia ninguna llamada: la misma consulta a ms-equipamiento por equipo y por pasada.

## 9. Persistencia

No aplica: no cambia ninguna entidad ni ninguna consulta.

## 10. Validaciones y reglas

No cambia ninguna regla. R20 se aplica igual que antes.

## 11. Manejo de errores

No cambia ninguna respuesta HTTP: `revisarEquipos` corre en la reevaluación horaria, no en un pedido. Las dos fallas se siguen atrapando y la pasada sigue con el próximo equipo; cambia solo el texto del WARN.

## 12. Seguridad

No aplica.

## 13. Pruebas

En [NochePublicaServiceQuitarEquipoFallasTest.java](../../../ms-observaciones/src/test/java/ar/edu/utn/frc/club/observaciones/noche/NochePublicaServiceQuitarEquipoFallasTest.java):

| Test | Qué controla |
|---|---|
| `siFallaQuitarUnEquipoDuranteLaRevisionSeRevisaElSiguiente` **[ajustado]** | El equipo 1 está FUERA_DE_SERVICIO y su noche falla al bloquearla. Sale el segundo WARN completo, **no** sale `sus noches quedan como estaban`, y se consulta el equipo 2. Antes solo controlaba `No se pudo revisar el equipo 1`. Con el código anterior fallaría, porque el texto nuevo no existía (leído del código: no se corrió contra el código anterior) |
| `siNoSePuedeConsultarUnEquipoSusNochesQuedanComoEstabanYSeRevisaElSiguiente` **[nuevo]** | La consulta del equipo 1 lanza. Sale el primer WARN completo, no sale el segundo, nunca se llama a `idsSinTerminarConEquipo` (no se tocó ninguna noche) y se consulta el equipo 2 |

**Corridas, del 17/11/2026:**

| Qué | Comando, en `ms-observaciones` | Resultado |
|---|---|---|
| La clase | `./mvnw test -Dtest=NochePublicaServiceQuitarEquipoFallasTest` | 4 tests en verde |
| Suite completa | `./mvnw test`, con Docker andando | **1418 tests en verde**, 0 fallas, 0 errores |

## 14. Configuración

No cambia ninguna dependencia, parámetro ni perfil.

## 15. Integración con el resto

- **No cambia ningún contrato:** ni el Anexo A, ni `docs/contratos/`, ni commons. Ningún contrato cita el texto de los WARN.
- **Documentos de otras integrantes que nombran el WARN viejo.** No se tocan, porque son de MR fusionados. Desde esta rama describen el comportamiento anterior:
  - [b/13-proceso-d.md:286](../b/13-proceso-d.md) (MR !85), punto 3;
  - [d/12-reservas-properties-validacion.md:42](../d/12-reservas-properties-validacion.md) (MR !70);
  - [d/16-pendientes-documentacion.md:343](../d/16-pendientes-documentacion.md) (MR !82), punto c).
- **Para B y D:** se les avisa al abrir el MR.

## 16. Relación con el enunciado

No cambia nada de lo que pide el enunciado: es un texto de log. Lo que se gana es que el log de la reevaluación dice qué pasó en cada caso, sin tener que leer el stack trace para saber si alguna noche cambió.

**Para el oral:** "¿Por qué dos `try` y no uno solo?"

> Porque las dos fallas dejan las noches distintas. Si falla la consulta, no se tocó nada. Si falla `quitarEquipo`, algunas noches ya se guardaron sin el equipo, porque cada una va en su transacción. Con un solo `try`, el `catch` no sabe en qué parte falló, y el mismo texto no puede ser cierto en los dos casos. Es el mismo criterio que usó D en la revisión de equipos de las reservas.

## 17. Limitaciones y pendientes

- **De antes:** sigue la limitación del reintento doble de una REACOMODO_PENDIENTE en la misma pasada (documento 15, sección 17). No es parte de esta tarea.
