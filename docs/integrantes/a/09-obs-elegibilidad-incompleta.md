# 09 · Elegibilidad incompleta en ms-observaciones
Autora: Trinidad Sivoff (A) · MR: pendiente · Estado: implementado y probado (986 tests de ms-observaciones en verde) · Decisiones que usa: `docs/decisiones/0006-clientes-http-observaciones.md` y 0022, punto 2 (de B, en estado propuesta)

## 1. Objetivo funcional

Antes de aceptar una reserva, ms-observaciones le pregunta a ms-socios si ese socio puede reservar. Si la respuesta llegaba incompleta, el servicio no se daba cuenta: un dato que faltaba se leía como `false` o como `0`. Con un cupo semanal leído como 0, por ejemplo, el club le rechazaría la reserva a un socio que sí tiene cupo, y le daría un motivo falso.

Con esta tarea, si a la respuesta de ms-socios le falta un dato obligatorio, ms-observaciones no decide con datos inventados: lo trata como cualquier otra falla de ms-socios y termina en 503.

## 2. Relación con el dominio

- **R1:** usa `activo`, `cuotaAlDia` y `suspendidoHasta`.
- **R2:** usa `cupoSemanal`.
- **R3:** usa `habilitado`.
- **Proceso A (crear y modificar una reserva):** la elegibilidad se consulta para controlar R1, R3 y R2.
- **Proceso C, paso 6 (reasignación):** la elegibilidad confirma la habilitación del socio para el equipo candidato.
- **Fallas (dominio §8):** si ms-socios falla, cada llamadora decide: 503 al reservar, y REACOMODO_PENDIENTE en la reasignación.

Esta tarea no cambia ninguna regla. Cambia cómo se leen los datos con los que se aplican.

## 3. Responsabilidad arquitectónica

- **Por qué A:** el paquete `cliente/socios` es de A (documento 07), y la decisión 0022, punto 2, le asigna este cambio: "es de A: B no lo toca".
- **Por qué en el cliente:** el problema aparece al leer el JSON, así que se resuelve ahí. Las llamadoras siguen recibiendo una `Elegibilidad` completa.
- **Lo que no le corresponde a esta tarea:**
  - aplicar R1, R2 y R3 (`ReservaService.controlarSocio`, de D);
  - qué hace la reasignación ante una falla (B);
  - la configuración de reintentos y del circuito (`clientes.yml`, de B);
  - cambiar ms-socios o su contrato.

## 4. Decisiones de diseño

### 4.1 Por qué un campo ausente es 503 y no un valor por defecto

La decisión 0022, punto 2 (de B, en estado propuesta), fija el criterio: leer en un DTO que admita `null`, pasarlo a mano y, "si falta un campo obligatorio, lanzar la misma excepción que un JSON mal formado, dentro del `@Retry`, para que termine en 503 como el resto de las fallas de ms-socios".

La razón es simple: **no hay ningún valor por defecto correcto, porque no sabemos cuál es el dato real.**

| Si inventáramos... | Qué pasaría |
|---|---|
| `activo`, `cuotaAlDia` o `habilitado` en `false` | Se rechaza con R1 o R3 a un socio que puede reservar |
| `activo`, `cuotaAlDia` o `habilitado` en `true` | Puede reservar un socio dado de baja, moroso o sin habilitación |
| `cupoSemanal` en `0` | R2 compara `activas >= 0`, que siempre se cumple: el socio no puede reservar nunca |

Un 422 le diría al socio que no cumple una regla, y eso no lo sabemos. Un 503 dice la verdad: en este momento no se puede decidir porque ms-socios no dio la información necesaria. El 500 tampoco corresponde: `docs/decisiones/0006-clientes-http-observaciones.md`, punto 5, lo usa para los errores nuestros, y acá el que respondió mal fue el otro servicio (0022, alternativas).

### 4.2 Cómo se implementó

| Tema | Alternativas | Elegida y por qué |
|---|---|---|
| Dónde se detecta el campo faltante | Cambiar `Elegibilidad` a `Boolean` e `Integer` | **Un record aparte, `ElegibilidadRespuesta`.** `Elegibilidad` no cambia, y D y B la siguen usando igual. Con `Boolean`, un `null` podría romper lejos de donde llegó |
| Configurar Jackson | `FAIL_ON_NULL_FOR_PRIMITIVES` o `@JsonProperty(required = true)` | **No.** La primera opción cambia el `ObjectMapper` de todo el servicio y la segunda no cubre el `null` (0022, alternativas) |
| Dónde se convierte | En `SociosClientImpl` | **En `SociosHttp`, dentro de `@Retry` y `@CircuitBreaker`.** Así una respuesta incompleta se reintenta y cuenta para abrir el circuito (mutación M5) |
| Qué excepción se lanza | Una propia | **`RestClientException`**, la misma de un JSON mal formado. `SociosClientImpl` ya la traduce a 503, así que ese archivo no cambia |
| Campos obligatorios | Todos | **Todos menos `suspendidoHasta`**, que es `null` cuando el socio no tiene una suspensión vigente (Anexo A.3) |
| Un `cupoSemanal` en 0 que sí vino | Tratarlo como ausente | **Es un dato y se respeta.** Solo se controla el `null`. Qué hace R2 con ese valor lo decide D (mutación M4) |
| Respuesta 200 sin cuerpo | Dejar que salte un `NullPointerException` | **También es una falla de ms-socios y termina en 503,** como dice la 0022, punto 1, para los equipos |
| Mensaje de la excepción | Incluir el `socioId` | **Solo el nombre del campo.** Si el que falta es justamente el `socioId`, el mensaje diría "de null" |

No hace falta una decisión nueva: el criterio ya está en la 0022, y esta tarea lo aplica. El nombre sigue al de `EquipoRespuesta`, el equivalente de B.

## 5. Estructura de archivos

`…/` abrevia `ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/`; el test va en el mismo paquete bajo `src/test/java/`.

| Archivo | Nuevo o modificado | Responsabilidad |
|---|---|---|
| `…/cliente/socios/dto/ElegibilidadRespuesta.java` | Nuevo | Lee el JSON con tipos que admiten `null` y lo pasa a `Elegibilidad`, controlando los campos obligatorios |
| `…/cliente/socios/SociosHttp.java` | Modificado | `consultarElegibilidad` lee en `ElegibilidadRespuesta`, controla el cuerpo vacío y convierte |
| `src/test/.../cliente/socios/SociosClientImplTest.java` | Modificado | 17 casos nuevos (de 17 a 34) |
| `docs/integrantes/a/09-obs-elegibilidad-incompleta.md` | Nuevo | Este documento |

## 6. Explicación del código

**`ElegibilidadRespuesta`** (record, en `cliente/socios/dto`)
- **Por qué existe:** en un `boolean` o un `int` no se puede guardar `null`, así que Jackson deja `false` o `0` y no se puede saber si el dato vino. Con `Boolean` e `Integer`, un dato ausente queda en `null` y se puede detectar.
- **`aElegibilidad()`:** arma la `Elegibilidad` a mano. Pasa cada campo obligatorio por `obligatorio`, y `suspendidoHasta` directo. La llama `SociosHttp`.
- **`obligatorio(valor, campo)`:** si el valor es `null`, lanza `RestClientException("ms-socios respondió la elegibilidad sin <campo>")`. Si no, lo devuelve. Solo controla el `null`, por eso un `0` o un `false` que vinieron en el JSON pasan.

**`SociosHttp.consultarElegibilidad`** (la llama `SociosClientImpl`)
- Hace el mismo GET que antes, pero lee el cuerpo como `ElegibilidadRespuesta`.
- Si no hay cuerpo, lanza `RestClientException`.
- Convierte adentro del método porque `@Retry` y `@CircuitBreaker` solo ven las excepciones que salen de él.

**`SociosClientImpl`** no cambia: su `catch` de `RestClientException` ya traducía esa excepción a `ServicioNoDisponibleException`.

**`Elegibilidad`** no cambia: sigue con `boolean` e `int`, y ahora siempre llega completa.

## 7. Flujo de ejecución

Respuesta 200 sin `cupoSemanal`, al crear una reserva:

```mermaid
sequenceDiagram
  participant R as ReservaService (D)
  participant C as SociosClientImpl
  participant H as SociosHttp (proxy con Retry y CircuitBreaker)
  participant E as ElegibilidadRespuesta
  participant S as ms-socios
  R->>C: consultarElegibilidad(sub, BASICA)
  C->>H: consultarElegibilidad(sub, BASICA)
  loop 4 intentos (esperas de 0,5 s, 1 s y 2 s)
    H->>S: GET /internal/socios/{sub}/elegibilidad?habilitacion=BASICA
    S-->>H: 200 sin cupoSemanal
    H->>E: aElegibilidad()
    E-->>H: RestClientException "…sin cupoSemanal"
  end
  H-->>C: RestClientException
  C-->>R: ServicioNoDisponibleException
  R-->>R: la reserva no se crea, 503 SERVICIO_NO_DISPONIBLE
```

Con la respuesta completa, `aElegibilidad()` devuelve la `Elegibilidad` y el flujo sigue igual que antes.

## 8. Interacciones

- **ms-socios:** el mismo `GET /internal/socios/{sub}/elegibilidad` del Anexo A.3, con el mismo token: el de la persona si hay una en el pedido, o el de `club-servicio` si no hay.
- **Si la respuesta llega incompleta:** cuatro intentos, con esperas que suman 3,5 s.
- **Circuito `socios`:** cada intento con una respuesta incompleta cuenta como falla. Si se abre, durante 30 s también se rechazan las inasistencias, porque comparten la instancia.
- **Quién lo usa:** `ReservaService` (D) al crear y modificar, y `SelectorEquivalente` (B) en la reasignación. Ninguno cambió.

## 9. Persistencia

No aplica: esta tarea no guarda nada. La reserva no se crea ni se modifica si la consulta falla.

## 10. Validaciones y reglas

| Control | Dónde |
|---|---|
| Cuerpo presente | `SociosHttp.consultarElegibilidad` |
| `socioId`, `activo`, `cuotaAlDia`, `habilitado`, `categoria` y `cupoSemanal` presentes | `ElegibilidadRespuesta.aElegibilidad`, con `obligatorio` |
| R1, R3 y R2, sin cambios | `ReservaService.controlarSocio` (D) |
| Habilitación del equivalente, sin cambios | `SelectorEquivalente.socioHabilitado` (B) |

El cliente solo controla que el dato esté. No controla que su valor sea razonable: un `cupoSemanal` negativo, por ejemplo, pasaría.

## 11. Manejo de errores

| Lo que pasó | Dentro de `SociosHttp` | Qué lanza el cliente | HTTP final |
|---|---|---|---|
| 200 sin un campo obligatorio, o con ese campo en `null` | `RestClientException` | `ServicioNoDisponibleException` | 503, después de 4 intentos |
| 200 sin cuerpo | `RestClientException` | `ServicioNoDisponibleException` | 503, después de 4 intentos |
| 200 sin `suspendidoHasta` | Ninguna | Devuelve la `Elegibilidad` | Sigue el proceso |
| 200 con `cupoSemanal` en 0 | Ninguna | Devuelve la `Elegibilidad` | Sigue el proceso. R2 lo decide D |

En la reasignación, la falla deja la reserva en REACOMODO_PENDIENTE (decisión 0018, punto 4).

Ejemplo de la respuesta al crear una reserva:

```json
{
  "type": "https://club-astronomico.local/errores/servicio-no-disponible",
  "title": "Servicio no disponible",
  "status": 503,
  "detail": "ms-socios no está disponible",
  "instance": "/api/reservas",
  "codigo": "SERVICIO_NO_DISPONIBLE"
}
```

El ejemplo se armó leyendo el código (`Problemas`, `ServicioNoDisponibleException`, `CodigosError` y `SociosClientImpl`), y ningún test compara el JSON entero; `ReservaControllerTest.conUnServicioCaidoEs503` comprueba solo el status y el `codigo`.

El campo que faltó no sale en la respuesta. Queda en la causa de la excepción, que `ManejadorGlobalErrores` escribe en el log junto con el 503.

## 12. Seguridad

Sin cambios: los mismos tokens, y los roles los sigue controlando ms-socios. La respuesta al usuario no dice qué campo faltó.

## 13. Pruebas

**986 tests de ms-observaciones, todos en verde** (`cd ms-observaciones && ./mvnw clean test`). Docker tiene que estar corriendo: los tests de persistencia levantan PostgreSQL 17 con Testcontainers.

Todos los casos nuevos están en `SociosClientImplTest` (34 en total): el cliente real contra un ms-socios simulado, con Resilience4j activo y la configuración de `clientes.yml`.

| Test | Casos | Qué prueba |
|---|---|---|
| `unCampoObligatorioQueFaltaEsServicioNoDisponible` | 6 | Cada campo obligatorio ausente: 4 intentos, 503 y el mensaje con ese campo. Los casos `[1]` a `[6]` son `socioId`, `activo`, `cuotaAlDia`, `habilitado`, `categoria` y `cupoSemanal` |
| `unCampoObligatorioEnNullTambienEsServicioNoDisponible` | 6 | Lo mismo con el campo presente en `null` |
| `sinSuspendidoHastaEsUnSocioSinSuspension` | 1 | El campo opcional ausente no es un error |
| `unCupoCeroQueLlegaEnElJsonSeRespeta` | 1 | Valor límite: un 0 escrito en el JSON es un dato |
| `unaRespuestaSinCuerpoEsServicioNoDisponible` | 1 | 200 sin cuerpo: 4 intentos y 503 |
| `lasElegibilidadesIncompletasAbrenElCircuito` | 1 | Las respuestas incompletas abren el circuito `socios` |
| `unSocioMorosoLlegaConCuotaAlDiaFalse` | 1 | Ejemplo `elegibilidad-moroso` del contrato: compara el objeto entero |

**Pruebas de mutación.** Se rompió el código a propósito, de a una mutación, y se corrió la suite completa con `./mvnw clean test` (986 tests). Después de deshacer cada una, `git diff --exit-code` sobre cada archivo mutado salió sin diferencias.

| # | Mutación | Archivo | Resultado esperado | Resultado real |
|---|---|---|---|---|
| M1 | Cupo ausente = 0: `cupoSemanal == null ? 0 : cupoSemanal` | `ElegibilidadRespuesta` | 3 fallas | 3 fallas |
| M2 | `obligatorio` no controla: se borra el `if` | `ElegibilidadRespuesta` | 13 fallas | 13 fallas |
| M3 | `suspendidoHasta` pasa a ser obligatorio | `ElegibilidadRespuesta` | 13 fallas | 13 fallas |
| M4 | Un cupo 0 se trata como ausente | `ElegibilidadRespuesta` | 1 falla | 1 falla |
| M5 | La conversión sale de `SociosHttp` y pasa a `SociosClientImpl` | `SociosHttp` y `SociosClientImpl` | 13 fallas | 13 fallas |
| M6 | Cuota siempre al día: `obligatorio(cuotaAlDia, "cuotaAlDia") \|\| true` | `ElegibilidadRespuesta` | 1 falla | 1 falla |
| M7 | `activo` y `habilitado` cruzados en el constructor | `ElegibilidadRespuesta` | 2 fallas | 2 fallas |

Todas las fallas son de `SociosClientImplTest`. Qué tests fallaron:

- **M1:** los casos `[6]` (`cupoSemanal`) de los dos parametrizados y `lasElegibilidadesIncompletasAbrenElCircuito`.
- **M2:** los 12 casos parametrizados y `lasElegibilidadesIncompletasAbrenElCircuito`. Es la que demuestra que cada uno de los seis campos tiene su caso, ausente y en `null`.
- **M3:** los 7 tests con un socio sin suspensión (`sinSuspendidoHastaEsUnSocioSinSuspension`, `unCupoCeroQueLlegaEnElJsonSeRespeta`, `sinHabilitacionNoMandaElParametroYLeeLaElegibilidad`, `conHabilitacionMandaElParametroYLeeHabilitadoFalse`, `unSocioInactivoLlegaConActivoFalse`, `unSocioMorosoLlegaConCuotaAlDiaFalse` y `unaCaidaQueSeRecuperaEnElTercerIntentoNoEsError`) y los casos `[4]`, `[5]` y `[6]` de los dos parametrizados. En esos seis casos se controla antes `suspendidoHasta`, y el mensaje cambia.
- **M4:** `unCupoCeroQueLlegaEnElJsonSeRespeta`.
- **M5:** los 12 casos parametrizados, porque hubo 1 pedido en lugar de 4, y `lasElegibilidadesIncompletasAbrenElCircuito`, porque el circuito quedó cerrado. `unaRespuestaSinCuerpoEsServicioNoDisponible` no falla: ese control se queda en `SociosHttp`.
- **M6:** `unSocioMorosoLlegaConCuotaAlDiaFalse`.
- **M7:** `unSocioInactivoLlegaConActivoFalse` y `conHabilitacionMandaElParametroYLeeHabilitadoFalse`.

**M6 encontró un test que faltaba.** Con los 985 tests que había, M6 sobrevivía: ningún JSON de `SociosClientImplTest` traía `cuotaAlDia` en `false`. Antes de este MR no hacía falta, porque Jackson asignaba el campo solo, pero con el mapeo a mano un error ahí dejaría reservar a un socio moroso con la suite en verde. Por eso se agregó `unSocioMorosoLlegaConCuotaAlDiaFalse`. Con 986 tests, M6 da 1 falla. Para confirmar lo de los 985 se volvió a aplicar M6 y se corrió la suite excluyendo solo el test nuevo: 985 en verde.

**Campos cruzados.** Con tres booleanos y solo dos valores posibles, cualquier JSON tiene al menos dos booleanos iguales, así que un solo ejemplo no detecta todos los cruces. En `elegibilidad-moroso`, `activo` y `habilitado` valen `true`, y el test nuevo no ve ese cruce. M7 prueba que lo detectan otros dos tests, con los ejemplos `elegibilidad-inactivo` y `elegibilidad-pleno-avanzada`. Los otros campos no se pueden cruzar, porque cada uno tiene un tipo distinto y no compilaría.

**Quedó sin mutar:** el control de "sin cuerpo" en `SociosHttp` y el tipo de excepción de `obligatorio`. Los dos tienen test: `unaRespuestaSinCuerpoEsServicioNoDisponible` para el primero, y para el segundo los parametrizados, que exigen `ServicioNoDisponibleException` con una causa `RestClientException`.

**No probado:**
- **De punta a punta.** No se corrió la colección del compose para este cambio. La respuesta incompleta solo se prueba contra el ms-socios simulado, porque el ms-socios real manda siempre los siete campos.
- **Un 200 con un JSON que no se puede leer,** como una `categoria` desconocida o un `cupoSemanal` que no es un número. Ya estaba sin probar en el documento 07.
- **Las otras categorías a través del cliente:** todos los JSON de estos tests son de categoría PLENO.

## 14. Configuración

Sin parámetros, dependencias ni variables nuevas. Usa la instancia `socios` de `clientes.yml` (`docs/decisiones/0006-clientes-http-observaciones.md`, punto 3, con los valores del Anexo A.7).

## 15. Integración con el resto

- **No cambia el contrato con ms-socios:** ni la ruta, ni el JSON, ni los códigos del Anexo A.3. `docs/contratos/socios.md` y ms-socios no se tocan. El cliente solo deja de aceptar en silencio una respuesta que el contrato no permite.
- **Ofrece:** `SociosClient` (Anexo A.6), con la misma firma. `Elegibilidad` no cambia, y las llamadoras no tienen que modificar nada.
- **Usa:** `RestClient clienteSocios` (B), `ServicioNoDisponibleException` (commons) y el criterio de la decisión 0022, punto 2.
- **No le corresponde:** `EquipoRespuesta` y el mismo arreglo para los equipos, que son de B (0022, punto 1).

## 16. Relación con el enunciado

Las frases entre comillas son de `docs/enunciado.pdf`.

- **Colaboración entre componentes.** El enunciado pide "procesos que requieran colaboración real entre microservicios" y evalúa "qué información necesita de otros componentes" y "qué responsabilidad conserva cada servicio". Acá, ms-observaciones inicia la consulta porque necesita los datos del socio para reservar. ms-socios conserva esos datos, y ms-observaciones conserva la aplicación de R1, R2 y R3.
- **Manejo de fallas de otros servicios.** El enunciado evalúa "cómo se resuelven situaciones en las que otro componente no responde" y, en el nivel de desafío, el "tratamiento de errores y situaciones excepcionales". Una respuesta incompleta es un caso parecido: ms-socios contesta, pero sin los datos necesarios. Se resuelve igual que si no respondiera: reintentos, circuito y 503.
- **Comunicación y documentación de errores.** El enunciado pide "códigos de respuesta HTTP coherentes" y "contemplar y comunicar adecuadamente situaciones de error". La falla se comunica con un 503 en formato ProblemDetail, y no con un rechazo por una regla que no se pudo controlar. Está documentada en este archivo y, como falla de `SociosClient`, en `docs/contratos/interfaces-observaciones.md`. Esta tarea no cambia Swagger.

## 17. Limitaciones y pendientes

- **Esta tarea cierra un riesgo del documento 07.** Su sección 17 decía: "Un `cupoSemanal` ausente se lee como 0, sin error". Ahora termina en 503. El documento 07 no se modifica, porque describe lo que se entregó en su MR. Lo mismo vale para su sección 4.1, que dice que el JSON se lee directo en `Elegibilidad`.
- **La decisión 0022 sigue en estado propuesta** en su encabezado. Es de B, y esta tarea no la toca.
- **Respuestas incompletas repetidas abren el circuito `socios`,** y durante 30 s también se rechazan las inasistencias (sección 8). Es el mismo criterio que para cualquier otra falla de ms-socios.
- **El cliente no controla que los valores sean razonables** (sección 10): solo que estén.
- **Sigue sin test un 200 con un JSON que no se puede leer** (sección 13).
