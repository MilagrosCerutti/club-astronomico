# 14 · Un 400 por endpoint, Swagger igual a la API y CierreProperties validado
Autora: Milagros Cerutti (B) · MR: !88 · Revisora: Trinidad Sivoff (A) · Estado: implementado y probado (ms-equipamiento: 147 tests; ms-observaciones: 1395 tests; 0 fallos, 15/11/2026) · Rama: `test/b-validaciones-swagger` · Tareas: KAN-33 y KAN-34 (plan 8.2, etapa 11, la parte de B) y el pendiente 17.6 del documento 09 · Base: `develop` en `c9c43a8` · Decisiones: no hace falta una nueva (sección 4); la próxima libre es la 0030 · `docs/errores.md` es de D: D lo revisa

## 1. Objetivo funcional

La etapa 11 del plan pide que la API se pueda usar sin adivinar: si un pedido viene mal, la respuesta dice qué campo está mal y por qué; y la documentación de Swagger muestra exactamente lo que existe, con quién lo puede usar y qué errores puede devolver.

La tarea tiene tres partes, sobre lo mío: ms-equipamiento entero, y el cierre y el evento de ms-observaciones.

**Parte 1 · Un 400 probado por endpoint (KAN-33).** Cada endpoint que recibe un cuerpo, un id o un parámetro tiene que tener al menos un test que mande algo inválido y compruebe el ProblemDetail completo: `codigo` `VALIDACION` y `errores: [{campo, mensaje}]`. Además, tres errores que `docs/errores.md` marca sin test:
- el 404 `EQUIPO_NO_ENCONTRADO` del evento cuando el equipo no existe (0029, punto 1);
- el 404 de `reportarDanio` en el cierre (hoy solo está probado el de `registrarHoras`);
- el 409 `MODIFICACION_CONCURRENTE` en el cierre manual (0020, punto 6).

**Parte 2 · Swagger igual a la API (KAN-34).** Cada endpoint en `/v3/api-docs`, ninguno de más, con su `@Operation`, sus roles y las respuestas de error que de verdad devuelve. Y un test que lo controle, para que no se desalinee sin que nadie lo note.

**Parte 3 · `CierreProperties` validado.** Si falta `reservas.cierre-automatico-horas`, hoy vale 0 y el cierre se comporta mal sin avisar (documento 09, 17.6). Tiene que pasar lo que ya pasa con `ReservasProperties`: el servicio no arranca, y el mensaje nombra la propiedad.

## 2. Relación con el dominio

- **Dominio §9:** los roles de cada endpoint que se muestran en Swagger (la matriz de permisos).
- **Dominio §8 y proceso C:** los errores del cierre y del evento que la parte 1 termina de probar: el 404 de un equipo que no existe y el conflicto de versión cuando dos cierres tocan la misma reserva.
- **R15:** `reservas.cierre-automatico-horas` define las dos caras del cierre: hasta cuándo se cierra a mano y desde cuándo se cierra solo.
- **Plan:**
  - 8.2, etapa 11: "Cada endpoint tiene al menos un 400 probado; el ProblemDetail es igual en los tres servicios; Swagger muestra todos los endpoints públicos y ninguno que no exista";
  - Anexo A.3 (internos de ms-equipamiento y el evento), A.4 (códigos de error), A.5 (endpoints públicos) y A.7 (`reservas.cierre-automatico-horas`);
  - 7.2 (este documento) y 6.5 (commit).
- **Decisiones:** 0002 (errores de commons), 0003 (punto 7, el 409 de ms-equipamiento), 0005 (punto 10, cómo documenta Swagger ms-observaciones), 0015 (puntos 7, 8 y 10), 0020 (punto 6), 0022 (todo 400 lleva `errores`) y 0029 (punto 1).

## 3. Responsabilidad arquitectónica

- **Por qué es mío:** ms-equipamiento es de B (plan 2.6), con su `SwaggerConfig` y su `SwaggerDocumentacionTest`. En ms-observaciones son míos `cierre/` (`CierreController`, `CierreSesionService`, `CierreProperties`) y `reasignacion/` (`EventoEquipoController`).
- **Qué toco:** controllers, DTOs y tests de esos paquetes; `docs/errores.md`, solo las filas de mis códigos; el documento 09 (17.6); este documento.
- **Qué no toco:**
  - `config/SwaggerConfig.java` de ms-observaciones, que es de D (0005, punto 10). Lo mío se documenta en mis controllers, como hacen las demás;
  - `ConcurrenciaAdvice` de ms-observaciones (D): el 409 del cierre lo traduce él, y solo agrego el test que llega hasta ahí;
  - los controllers de A, C y D, y club-commons.
- **Revisoras:** A, por el criterio de Swagger que copio de ms-socios. D, por `docs/errores.md` y porque el test del 409 pasa por su `ConcurrenciaAdvice`.

## 4. Decisiones de diseño

Ningún punto cambia un contrato del Anexo A ni el comportamiento de un endpoint, así que no lleva un archivo en `docs/decisiones/`. Si al implementar apareciera un endpoint que no valida lo que debería, lo aviso antes de cambiarlo.

### 4.1 Lo que verifiqué en `develop` antes de empezar

| Qué | Resultado | Consecuencia |
|---|---|---|
| Tests de base, el 15/11/2026, con Docker y nada más corriendo | ms-equipamiento: 134 tests; ms-observaciones: 1385 tests (los mismos que registró D en el MR !79). Los dos con 0 fallos y 0 errores. Contados como los `<testcase>` de los XML de surefire: sumar los `.txt` deja afuera las clases `@Nested` | Es la línea de base para comparar al final |
| Validaciones de los cuerpos | Los seis cuerpos (`EquipoPedido`, `DanioPedido`, `DanioInternoPedido`, `HorasPedido`, `CierrePedido`, `EventoEquipoPedido`) tienen `@Valid` en el controller y sus restricciones con mensaje | **No falta ninguna validación:** la parte 1 agrega tests, no cambia comportamiento |
| Cómo arma commons un 400 | Cuerpo inválido: un error por campo. Id o parámetro de tipo incorrecto: `errores: [{campo: <nombre>, mensaje: "No tiene el tipo esperado"}]`. JSON ilegible: `errores: []` y "El cuerpo del pedido no se puede leer" (0022) | Un id no numérico es un 400 con campo y mensaje: sirve como el 400 de los endpoints sin cuerpo |
| Swagger de ms-equipamiento | `SwaggerConfig` ya agrega los roles de cada `@PreAuthorize` a la descripción, y `SwaggerDocumentacionTest` ya exige las 14 operaciones exactas con sus roles (documento 04) | Lo que falta es el `@Operation` y los errores (tabla 4.3) |
| Swagger de ms-socios (criterio de A, documento 08, 4.8) | Copió el customizer de roles. `@Operation` en los controllers públicos; los internos van **documentados aparte**, con el tag "Internos: socios", sin `@Hidden`. Documenta solo las respuestas de éxito (lo anota como limitación en su sección 17) | Los internos de ms-equipamiento ya siguen ese criterio (tags "Internos: equipos" y "Internos: daños") y se mantiene |
| Swagger de ms-observaciones | No tiene customizer: cada controller escribe sus roles a mano en el `@Operation` (0005, punto 10). El cierre y el evento tienen `@Operation`, pero sin los roles y sin errores | Los roles van a mano, como en las noches de A ("Roles: INSTRUCTOR") |

### 4.2 Parte 1 · Endpoint → test de 400

"Completo" quiere decir que el test compara `codigo` `VALIDACION`, el `campo` y el `mensaje` de `errores`.

| # | Endpoint | Qué puede dar 400 | Test de hoy | ¿Completo? | Qué hago |
|---|---|---|---|---|---|
| 1 | `GET /api/equipos/ping` | Nada: sin cuerpo, id ni parámetros | — | No aplica | Nada |
| 2 | `GET /api/equipos` | Nada | — | No aplica | Nada |
| 3 | `GET /api/equipos/{id}` | Id no numérico | Ninguno | — | **Test nuevo** |
| 4 | `POST /api/equipos` | Cuerpo | `EquipoControllerTest.altaInvalidaEs400ConLosCamposQueFallan` (campos, sin mensaje); `unEnumQueNoExisteEs400` (solo `codigo`) | No | **Completar:** comparar también los mensajes |
| 5 | `PUT /api/equipos/{id}` | Cuerpo, id | Ninguno | — | **Test nuevo** (cuerpo inválido) |
| 6 | `POST /api/equipos/{id}/mantenimiento/inicio` | Id | Ninguno | — | **Test nuevo** |
| 7 | `POST /api/equipos/{id}/mantenimiento/fin` | Id | Ninguno | — | **Test nuevo** |
| 8 | `POST /api/equipos/{id}/reparacion` | Id | Ninguno | — | **Test nuevo** |
| 9 | `POST /api/equipos/{id}/danios` | Cuerpo, id | `DanioControllerTest.sinDescripcionEs400` (solo el campo) | No | **Completar:** `codigo` y mensaje |
| 10 | `GET /api/equipos/{id}/danios` | Id | Ninguno | — | **Test nuevo** |
| 11 | `GET /internal/equipos/{id}` | Id | Ninguno | — | **Test nuevo** |
| 12 | `GET /internal/equipos?tipo=&aptitud=&estado=` | Un enum que no existe | `EndpointsInternosTest.unaAptitudQueNoExisteEs400` (solo `codigo`) | No | **Completar:** `errores: [{aptitud, "No tiene el tipo esperado"}]` |
| 13 | `POST /internal/equipos/{id}/horas` | Cuerpo, id | `EndpointsInternosTest.horasSinReservaOCeroEs400` (campos, sin mensaje) | No | **Completar:** los mensajes |
| 14 | `POST /internal/equipos/{id}/danios` | Cuerpo, id | `EndpointsInternosTest.unReportadoPorDeMasDe255CaracteresEs400YNoLlegaALaBase` | **Sí** | Nada |
| 15 | `POST /api/reservas/{id}/cierre` | Cuerpo, id | `CierreControllerTest.elTopeDeHorasEs400SobreHorasUsoConLosErroresPorCampo` (completo, pero lo lanza el servicio); los de `@Valid` (`sinAsistenciaEs400` y los demás, por `es400SobreElCampo`) comparan el campo sin el mensaje | Sí, por el tope | **Completar** `es400SobreElCampo` con el mensaje, para que también un 400 de `@Valid` quede completo |
| 16 | `POST /internal/eventos/equipos-no-operativos` | Cuerpo | `EventoEquipoControllerTest.siFaltaUnCampoEs400ConEseCampo` (campo, sin mensaje) | No | **Completar:** el mensaje de cada campo |

**Los tres que `docs/errores.md` marca sin test:**

| Error | Dónde se prueba | Cómo |
|---|---|---|
| 404 `EQUIPO_NO_ENCONTRADO` del evento (0029, punto 1) | `EventoEquipoFlujoTest` (el servicio real, sin simular `ReasignacionService`) | `EquipamientoClient` responde que el equipo no existe en la consulta del final: el evento responde 404 con ese `codigo`, y `quitarEquipo` no se llama |
| 404 de `reportarDanio` en el cierre | `CierreSesionServiceTest`, al lado del de `registrarHoras` | `reportarDanio` lanza el 404: no se traduce, y la reserva no se guarda |
| 409 `MODIFICACION_CONCURRENTE` en el cierre manual (0020, punto 6) | `CierreFlujoTest`, con PostgreSQL y el `ConcurrenciaAdvice` real | Mientras el cierre espera a ms-equipamiento (simulado), otro cambio guarda la misma reserva y sube su versión. El guardado del cierre choca y el pedido responde 409 con ese `codigo`. Es un conflicto de verdad, no una excepción simulada |

Después se actualizan esas tres filas de `docs/errores.md` y la de `VALIDACION` de ms-equipamiento, que hoy nombra solo dos clases de test.

### 4.3 Parte 2 · Endpoint → qué le falta en Swagger

En ms-equipamiento, `SwaggerDocumentacionTest` ya controla que estén las 14 operaciones exactas y sus roles. Las respuestas de error salen de leer el código; las confirmo contra el `/v3/api-docs` al implementar.

| # | Operación | `@Operation` | Roles | Errores que devuelve, sin documentar hoy |
|---|---|---|---|---|
| 1 | `GET /api/equipos/ping` | Falta | Ok (customizer) | 401 |
| 2 | `GET /api/equipos` | Falta | Ok | 401, 403 |
| 3 | `GET /api/equipos/{id}` | Falta | Ok | 400, 401, 403, 404 |
| 4 | `POST /api/equipos` | Falta (tiene el `@ApiResponse` 201) | Ok | 400, 401, 403 |
| 5 | `PUT /api/equipos/{id}` | Falta | Ok | 400, 401, 403, 404, 409 `MODIFICACION_CONCURRENTE` |
| 6 | `POST …/mantenimiento/inicio` | Falta | Ok | 400, 401, 403, 404, 409 (`TRANSICION_INVALIDA` o `MODIFICACION_CONCURRENTE`) |
| 7 | `POST …/mantenimiento/fin` | Falta | Ok | Igual que 6 |
| 8 | `POST …/reparacion` | Falta | Ok | Igual que 6 |
| 9 | `POST /api/equipos/{id}/danios` | Falta | Ok | 400, 401, 403, 404, 409 `MODIFICACION_CONCURRENTE` |
| 10 | `GET /api/equipos/{id}/danios` | Falta | Ok | 400, 401, 403, 404 |
| 11 | `GET /internal/equipos/{id}` | Falta | Ok | 400, 401, 404 |
| 12 | `GET /internal/equipos` | Falta | Ok | 400, 401 |
| 13 | `POST /internal/equipos/{id}/horas` | Falta | Ok | 400, 401, 403, 404, 409 `MODIFICACION_CONCURRENTE` |
| 14 | `POST /internal/equipos/{id}/danios` | Falta (tiene los `@ApiResponse` 201 y 200) | Ok | 400, 401, 403, 404, 409 `MODIFICACION_CONCURRENTE` |
| 15 | `POST /api/reservas/{id}/cierre` (ms-observaciones) | Está | **Faltan:** "Roles: SOCIO, INSTRUCTOR" | 400, 401, 403, 404 (`RESERVA_NO_ENCONTRADA`, `EQUIPO_NO_ENCONTRADO`, `SOCIO_NO_ENCONTRADO`), 409 (`TRANSICION_INVALIDA`, `MODIFICACION_CONCURRENTE`), 422 `R15_FUERA_DE_PLAZO`, 503 |
| 16 | `POST /internal/eventos/equipos-no-operativos` (ms-observaciones) | Está | **Faltan:** "Roles: SERVICIO" | 400, 401, 403, 404 `EQUIPO_NO_ENCONTRADO`, 500 (falla de una reserva o de `quitarEquipo`), 503 |

**Ninguna operación de más ni de menos** en ms-equipamiento: lo controla el test que ya existe. En ms-observaciones nadie controla la lista de las operaciones de B.

### 4.4 Parte 2 · Decisiones

| Tema | Alternativas | Elegida y por qué |
|---|---|---|
| Los `/internal/**` | a) Ocultarlos con `@Hidden`; b) documentarlos aparte | **b),** como ms-socios: tag propio ("Internos: …") y la descripción "Solo entre servicios: el Gateway no enruta /internal". Ya está así en ms-equipamiento y en el evento. Con `@Hidden`, quien prueba con el override (puertos 8082 y 8083) no vería el contrato del Anexo A.3 |
| `@Operation` en los internos | a) Solo en los públicos, como ms-socios; b) en todos | **b),** como pide la tarea: un resumen de una línea en cada operación, también en las internas. El evento ya lo tiene |
| Respuestas de error | a) Solo las de éxito, como ms-socios y las noches; b) `@ApiResponse` con cada error que de verdad devuelve | **b),** como pide la tarea. **Es distinto de lo que hicieron A y D,** que documentan solo el éxito (A lo anota como limitación en su documento 08, sección 17). Cada error lleva su código HTTP, una descripción con los `codigo` posibles y el esquema ProblemDetail |
| De dónde salen los errores en ms-equipamiento | a) Todos a mano; b) 401 y 403 generados desde el `@PreAuthorize`, el resto a mano | **b).** El mismo customizer que ya escribe los roles agrega el 401 a todas las operaciones (todas exigen el token) y el 403 a las que piden un rol (`hasRole` o `hasAnyRole`). Así no pueden quedar distintos del permiso. El 400, el 404, el 409 y los demás dependen de lo que hace cada endpoint, y van a mano |
| Los errores en ms-observaciones | a) Un customizer como el de ms-equipamiento; b) a mano en mis dos controllers | **b).** `SwaggerConfig` es de D, y un customizer cambiaría la documentación de todos los controllers del servicio. Los roles también van a mano, como en las noches |
| Test de Swagger en ms-equipamiento | a) Uno nuevo; b) ampliar `SwaggerDocumentacionTest` | **b):** ya compara las operaciones y los roles. Se suman que cada operación tenga resumen y que sus códigos de respuesta sean exactamente los esperados (un mapa operación → códigos) |
| Test de Swagger en ms-observaciones | a) Comparar todo el `/v3/api-docs`; b) solo las operaciones de B | **b).** Todo el servicio es de las cuatro, y una lista completa le fallaría a cualquiera que agregue un endpoint. El test nuevo exige, entre las rutas del cierre y de `/internal/**`, exactamente las dos operaciones de B, con sus roles y sus códigos. Va en mis paquetes |

### 4.5 Parte 1 y parte 3 · Decisiones

| Tema | Alternativas | Elegida y por qué |
|---|---|---|
| El 400 de los endpoints sin cuerpo | a) No aplica; b) el id no numérico | **b).** Es un 400 real (commons nombra el campo `id` con "No tiene el tipo esperado") y es el único que pueden dar. Los dos `GET` sin parámetros (`/api/equipos` y el ping) no pueden dar 400: quedan como "no aplica" |
| Completar un test o escribir otro | — | **Completar** el que ya existe cuando prueba el mismo caso: sumar el mensaje a lo que ya compara. Un test nuevo solo donde no hay ninguno |
| El 409 del cierre | a) Simular que el guardado lanza `OptimisticLockingFailureException`; b) un conflicto real con PostgreSQL | **b).** Con a) se probaría solo el `ConcurrenciaAdvice` de D, que ya tiene su test. Lo que falta probar es que el cierre, que guarda después de las llamadas remotas (0020, punto 6), choca de verdad con otro cambio y responde 409 |
| `CierreProperties` | Copiar lo de D en `ReservasProperties` | **`@Validated` y `@NotNull Integer`,** con un test con `ApplicationContextRunner` como `ReservasPropertiesTest`: con la clave arranca, sin la clave falla y el mensaje nombra `cierreAutomaticoHoras`, y lee el 24 del `reservas.yml` real. Con `int`, una clave que falta vale 0 y `@NotNull` no tendría nada que rechazar |
| Pruebas inversas | — | Para cada cosa nueva: quitar la anotación o romper la condición y ver que el test falla, después restaurar (sección 13) |
| Commit | — | Uno solo, como pide la tarea. El alcance: `equipamiento`, porque es lo más grande |

### 4.6 Consecuencias

- Swagger de ms-equipamiento y de mis dos endpoints muestra los errores; el de A, C y D sigue mostrando solo el éxito. Queda anotado en la sección 17, por si el equipo quiere el mismo criterio en todos.
- Un endpoint nuevo en ms-equipamiento sin su `@Operation` o con códigos distintos del mapa hace fallar `SwaggerDocumentacionTest`.
- Sin `reservas.cierre-automatico-horas`, ms-observaciones deja de arrancar. Hoy la clave está en `reservas.yml`, así que no cambia nada en el arranque normal.

## 5. Estructura de archivos

`…eq/` abrevia `ms-equipamiento/src/{main,test}/java/ar/edu/utn/frc/club/equipamiento/`, y `…obs/`, lo mismo en ms-observaciones.

| Archivo | Nuevo o modificado | Responsabilidad |
|---|---|---|
| `…eq/config/SwaggerConfig.java` | Modificado | El esquema `ProblemDetail` de commons; el customizer `erroresDelPermiso` (401 siempre, 403 si se pide algo más que el token, y el esquema en todo error); `pideUnRol` |
| `…eq/config/ErroresDocumentados.java` | Nuevo | Las descripciones de los errores, como constantes, para que el mismo error se describa igual en todos los endpoints |
| `…eq/equipo/EquipoController.java`, `EquipoInternoController.java`, `PingController.java`, `…eq/danio/DanioController.java`, `DanioInternoController.java` | Modificados | `@Operation` en las 14 operaciones y un `@ApiResponse` por cada 400, 404 y 409 que de verdad devuelven |
| `…eq/SwaggerDocumentacionTest.java` | Modificado | Resumen en cada operación, roles al final de la descripción, los códigos exactos de cada operación, el ProblemDetail en cada error y el 403 solo donde se pide un rol (4 tests nuevos y 1 cambiado) |
| `…eq/config/SwaggerConfigTest.java` | Modificado | `pideUnRol` (1 test nuevo) |
| `…eq/equipo/EquipoControllerTest.java`, `…eq/danio/DanioControllerTest.java`, `…eq/EndpointsInternosTest.java` | Modificados | Los 400 de la tabla 4.2: tests nuevos del id no numérico y del `PUT`, y los que ya estaban completados con `codigo`, campo y mensaje |
| `…obs/cierre/CierreController.java`, `…obs/reasignacion/EventoEquipoController.java` | Modificados | Los roles en la descripción y un `@ApiResponse` por cada respuesta, con el esquema `ProblemDetail` en los errores |
| `…obs/config/ProblemaDocumentado.java` | Nuevo | Solo para Swagger: la forma del ProblemDetail de commons, con `codigo`, `regla` y `errores` |
| `…obs/cierre/CierreProperties.java` | Modificado | `@Validated` y `@NotNull Integer` |
| `…obs/SwaggerOperacionesDeBTest.java` | Nuevo (4 tests) | Las operaciones de B en el `/v3/api-docs`: cuáles, sus roles, sus códigos y el ProblemDetail |
| `…obs/cierre/CierrePropertiesTest.java` | Nuevo (3 tests) | Con la clave arranca, sin la clave no y el mensaje nombra la propiedad, y lee el 24 del `reservas.yml` real |
| `…obs/cierre/CierreFlujoTest.java` | Modificado | El 409 real del cierre manual (1 test nuevo) |
| `…obs/cierre/CierreSesionServiceTest.java` | Modificado | El 404 de `reportarDanio` (1 test nuevo) |
| `…obs/reasignacion/EventoEquipoFlujoTest.java` | Modificado | El 404 del evento (1 test nuevo) |
| `…obs/cierre/CierreControllerTest.java`, `…obs/reasignacion/EventoEquipoControllerTest.java` | Modificados | Los 400 de `@Valid` comparan también el mensaje |
| `docs/errores.md` (de D) | Modificado | Las filas de `VALIDACION` de los dos servicios, `EQUIPO_NO_ENCONTRADO` y `MODIFICACION_CONCURRENTE` de ms-observaciones |
| `docs/integrantes/b/09-servicios-caidos.md` | Modificado | 17.6: resuelto |
| `docs/integrantes/b/14-validaciones-swagger.md` | Nuevo | Este documento |

## 6. Explicación del código

**`SwaggerConfig.erroresDelPermiso` (ms-equipamiento).** Un `OperationCustomizer`, como el de los roles: springdoc lo llama una vez por operación al armar el `/v3/api-docs`.
- **Qué hace:** agrega el 401 a todas las operaciones (todas exigen el token) y el 403 a las que piden algo más que el token. Después recorre las respuestas y a cada 4xx y 5xx le pone el contenido `application/problem+json` con el esquema `ProblemDetail`.
- **Por qué así:** el 401 y el 403 dependen solo del permiso. Sacarlos del mismo `@PreAuthorize` que lo aplica hace que no puedan quedar distintos del código, que es el criterio que ya seguía el customizer de los roles.
- **`pideUnRol`:** es `false` sin `@PreAuthorize` o con `isAuthenticated()`, y `true` con cualquier otra expresión. No mira solo `hasRole`: una expresión con una condición de propiedad también puede responder 403.
- **El esquema `ProblemDetail`:** se arma en `documentacion()`, con los cinco campos del RFC más `codigo`, `regla` y `errores`. El `ProblemDetail` de Spring agrega esos tres en tiempo de ejecución, así que springdoc no los podría ver solo.

**`ErroresDocumentados`.** Constantes con las descripciones. Una anotación solo acepta valores fijos, y con constantes "El equipo no existe (EQUIPO_NO_ENCONTRADO)" se escribe una vez. Cada descripción nombra el `codigo` que sale.

**Los `@ApiResponse` de los controllers.** Solo el éxito, el 400, el 404 y el 409, y solo donde el endpoint de verdad los devuelve (tabla 4.3). Lo confirmé en los servicios: `GET /api/equipos/{id}/danios` da 404 porque `DanioService.listar` busca el equipo primero; las transiciones dan `TRANSICION_INVALIDA` por `Equipo.exigirEstado`; el 409 de concurrencia lo traduce `ConcurrenciaAdvice` (0003, punto 7).

**`ProblemaDocumentado` (ms-observaciones).** Un record que ningún controller devuelve: describe la forma del ProblemDetail de commons para los `@ApiResponse` de error del cierre y del evento. Lleva `@Schema(name = "ProblemDetail")`, el mismo nombre que en ms-equipamiento. No se agrega un customizer, porque `SwaggerConfig` de ms-observaciones es de D (sección 4.4).

**`CierreProperties`.** `@Validated` hace que Spring valide el record al armarlo, y `@NotNull Integer` es lo que se valida. Con `int`, una clave que falta vale 0 y no hay nada que rechazar: lo prueba la inversa O2b (sección 13). Quien la usa no cambia: `Duration.ofHours(parametros.cierreAutomaticoHoras())` recibe el `Integer` y Java lo pasa a `long`.

**El 409 real del cierre (`CierreFlujoTest`).** El `EquipamientoClient` es un spy del fake. Cuando el cierre llama a `registrarHoras`, la respuesta simulada lee la misma reserva de PostgreSQL, le registra un aviso y la guarda: eso sube su `@Version`. Cuando el cierre guarda su copia, que tiene la versión vieja, Hibernate la rechaza con `ObjectOptimisticLockingFailureException`, y `ConcurrenciaAdvice` (D) responde 409 `MODIFICACION_CONCURRENTE`. El test comprueba además que quedó el otro cambio y no el cierre.

## 7. Flujo de ejecución

El 409 del cierre manual, que es el caso nuevo con más piezas:

```mermaid
sequenceDiagram
    participant T as CierreFlujoTest (MockMvc, socio dueño)
    participant C as CierreController
    participant S as CierreSesionService
    participant E as EquipamientoClient (spy del fake)
    participant DB as PostgreSQL
    participant A as ConcurrenciaAdvice (D)
    T->>C: POST /api/reservas/{id}/cierre (asistio true, 1,5 h)
    C->>S: cerrar(id, sub, false, pedido)
    S->>DB: lee la reserva (versión 0)
    S->>S: finalizar en memoria (R15 dentro de la ventana)
    S->>E: registrarHoras(equipo, id, 1,5)
    E->>DB: otra copia de la reserva: registrarAviso y save (versión 1)
    S->>DB: guardar su copia (versión 0)
    DB-->>S: ObjectOptimisticLockingFailureException
    S-->>A: la excepción sube
    A-->>T: 409 MODIFICACION_CONCURRENTE
    T->>DB: la reserva sigue CONFIRMADA, con el aviso del otro cambio
```

## 8. Interacciones

No cambia ninguna llamada entre servicios. En los tests nuevos, ms-equipamiento y ms-socios están simulados: el 404 del evento lo lanza el `EquipamientoClient` simulado, igual que lo traduciría el real (`EquipamientoClientImplTest`, 0006).

## 9. Persistencia

No hay entidades ni consultas nuevas. El test del 409 usa el `@Version` de `Reserva` (0020, punto 6) con PostgreSQL de Testcontainers.

## 10. Validaciones y reglas

No cambia ninguna validación: los seis cuerpos ya validaban lo que pide el Anexo A (sección 4.1). Lo nuevo es la validación de la configuración:

| Qué | Dónde | Si no se cumple |
|---|---|---|
| `reservas.cierre-automatico-horas` presente (R15, Anexo A.7) | `CierreProperties`, `@Validated` y `@NotNull` | ms-observaciones no arranca: `BindValidationException` que nombra `cierreAutomaticoHoras` |

## 11. Manejo de errores

No cambia ninguna respuesta. Lo que ahora queda probado:

| Caso | HTTP y `codigo` | Test |
|---|---|---|
| Id de ruta que no es un número | 400 `VALIDACION`, `errores: [{ "campo": "id", "mensaje": "No tiene el tipo esperado" }]` | `EquipoControllerTest.unIdQueNoEsUnNumeroEs400ConElCampoId` (5 casos), `DanioControllerTest.consultarLosDaniosConUnIdQueNoEsUnNumeroEs400`, `EndpointsInternosTest.unIdQueNoEsUnNumeroEs400ConElCampoId` |
| Un enum de parámetro que no existe | 400 `VALIDACION`, `errores: [{ "campo": "aptitud", … }]` | `EndpointsInternosTest.unaAptitudQueNoExisteEs400` |
| Cuerpo ilegible | 400 `VALIDACION`, "El cuerpo del pedido no se puede leer", `errores: []` | `EquipoControllerTest.unEnumQueNoExisteEs400` |
| El equipo del evento no existe | 404 `EQUIPO_NO_ENCONTRADO`, sin tocar las noches | `EventoEquipoFlujoTest.siElEquipoNoExisteEs404YNoSeQuitaDeSusNoches` |
| `reportarDanio` responde 404 en el cierre | El 404 sale tal cual y no se guarda | `CierreSesionServiceTest.el404DeEquipoAlReportarElDanioNoSeTraduceYNoGuarda` |
| Otro cambio guarda la reserva mientras se cierra | 409 `MODIFICACION_CONCURRENTE` | `CierreFlujoTest.siOtroCambioGuardaLaReservaMientrasSeCierraEs409YQuedaElOtroCambio` |

Ejemplo, el id no numérico:

```json
{ "type": "https://club-astronomico.local/errores/validacion", "title": "Datos de entrada inválidos", "status": 400,
  "detail": "Hay datos inválidos en el pedido", "instance": "/api/equipos/abc", "codigo": "VALIDACION",
  "errores": [ { "campo": "id", "mensaje": "No tiene el tipo esperado" } ] }
```

## 12. Seguridad

No cambia ningún rol ni endpoint. Swagger muestra los roles de cada operación: en ms-equipamiento, sacados del `@PreAuthorize` (ya estaba); en el cierre y el evento, escritos a mano ("Roles: SOCIO, INSTRUCTOR" y "Roles: SERVICIO"), y el test los compara. El 403 se documenta solo donde puede salir: `GET /internal/equipos/{id}` y la búsqueda interna aceptan cualquier token válido, así que no lo tienen.

## 13. Pruebas

**Corridas completas, el 15/11/2026, de a un proyecto, con Docker y nada más corriendo, con `./mvnw clean test`:**

| Proyecto | Antes | Después | Fallos | Errores |
|---|---|---|---|---|
| ms-equipamiento | 134 | **147** (13 nuevos) | 0 | 0 |
| ms-observaciones | 1385 | **1395** (10 nuevos) | 0 | 0 |

Los tests se contaron como los `<testcase>` de los XML de surefire (sección 4.1).

**Pruebas inversas.** Para cada cosa nueva, se rompió el código a propósito, se corrió el test que la controla y se restauró el archivo:

| # | Cambio a propósito | Archivo | Falla |
|---|---|---|---|
| M1 | Sin el `@Bean` de `erroresDelPermiso` | `SwaggerConfig` (ms-equipamiento) | 3 de `SwaggerDocumentacionTest`: códigos, ProblemDetail y 403 |
| M2 | `pideUnRol` siempre `true` | `SwaggerConfig` | `cadaOperacionDocumentaExactamenteLosCodigosQueDevuelve`, `elDe403SaleSoloDondeSePideUnRol` y `SwaggerConfigTest.pideUnRolSoloSiHayAlgoMasQueElToken` |
| M3 | Sin el 404 de la reparación | `EquipoController` | `cadaOperacionDocumentaExactamenteLosCodigosQueDevuelve` |
| M4 | Sin el `@Operation` de la consulta de daños | `DanioController` | `cadaOperacionTieneSuResumen` |
| M5 | Los errores sin el esquema | `SwaggerConfig` | `cadaErrorDocumentaElProblemDetail` |
| M6 | El `PUT` sin `@Valid` | `EquipoController` | `modificacionInvalidaEs400ConLosCamposQueFallan` (200 en lugar de 400) |
| O1 | `Reserva` sin `@Version` (archivo de D, cambiado solo durante la corrida y restaurado) | `Reserva` | `siOtroCambioGuardaLaReservaMientrasSeCierraEs409YQuedaElOtroCambio` (200 en lugar de 409): el 409 es un conflicto de versión real |
| O2a | Sin `@Validated` | `CierreProperties` | `sinLaClaveFallaAlArrancarYElMensajeNombraLaPropiedad` |
| O2b | `int` en lugar de `Integer` | `CierreProperties` | El mismo: con `int`, la clave que falta vale 0 y arranca |
| O3 | La consulta de la 0029 se traga la excepción y quita igual | `ReasignacionServiceImpl` | `siElEquipoNoExisteEs404YNoSeQuitaDeSusNoches` (202 en lugar de 404) |
| O4 | El cierre se traga la falla de `reportarDanio` | `CierreSesionService` | `el404DeEquipoAlReportarElDanioNoSeTraduceYNoGuarda` y `siFallaElDanioDespuesDeLasHorasEs503YNoGuarda` |
| O5a | Sin el 422 del cierre | `CierreController` | `cadaUnaDocumentaExactamenteLosCodigosQueDevuelve` |
| O5b | Sin "Roles: SERVICIO" | `EventoEquipoController` | `cadaUnaTieneResumenYTerminaConSusRoles` |
| O5c | Un error del cierre sin el esquema | `CierreController` | `cadaErrorDocumentaElProblemDetail` |
| O6 | Otro mensaje en `EventoEquipoPedido` | `EventoEquipoPedido` | `siFaltaUnCampoEs400ConEseCampo` |
| O7 | Otro mensaje en `CierrePedido` | `CierrePedido` | `sinAsistenciaEs400` |

**Lo que pasó con las inversas, y por qué se corrieron dos veces.** La primera tanda restauraba cada archivo con `mv` desde una copia, y la copia conservaba una fecha anterior a la de la clase compilada con la mutación. Maven no recompilaba, y la mutación siguiente corría con la anterior todavía compilada. Lo detectó la corrida completa de ms-equipamiento, que falló en `modificacionInvalidaEs400ConLosCamposQueFallan` con el código fuente ya restaurado. Se corrigió el script (actualiza la fecha al restaurar), se limpió `target` y **las 16 se volvieron a correr de cero**: todas fallan, y cada una por su propia mutación. Las corridas completas de arriba son con `clean`.

**Lo que no se probó:**
- **La interfaz de Swagger en el navegador,** con el `docker-compose.override.yml` (puertos 8082 y 8083). Se probó el `/v3/api-docs` del que sale, en los tests.
- **Los 400 por el Gateway.** Los tests usan MockMvc; el Gateway no cambia las respuestas de los servicios.
- **El 404 del evento con ms-equipamiento real.** El 404 lo lanza el cliente simulado; la traducción del 404 real a `EQUIPO_NO_ENCONTRADO` la prueba `EquipamientoClientImplTest`.

## 14. Configuración

- **Dependencias, puertos y variables:** ninguno nuevo.
- **`reservas.cierre-automatico-horas`:** pasa a ser obligatoria. Está en `reservas.yml` (24), así que el arranque normal no cambia.
- **Para ver Swagger con el stack:** el `docker-compose.override.yml` del README publica 8082 y 8083, y la interfaz está en `/swagger-ui.html` de cada servicio.

## 15. Integración con el resto

- **No cambia ningún contrato** del Anexo A: rutas, cuerpos, códigos ni interfaces.
- **D:** `docs/errores.md` cambia en cuatro filas (D revisa). El test del 409 pasa por su `ConcurrenciaAdvice` sin cambiarlo. `SwaggerConfig` de ms-observaciones no se tocó.
- **A:** sigo su criterio para los `/internal/**` (documentados aparte, con su tag). Lo que hago distinto, documentar los errores, va en la sección 17.
- **Usa:** el manejador de errores de commons, `ConcurrenciaAdvice` de cada servicio y el `@Version` de `Reserva`.

## 16. Relación con el enunciado

- **"APIs documentadas con OpenAPI/Swagger, y la documentación representa la API efectivamente implementada":** las operaciones de B muestran cada respuesta que de verdad devuelven, y dos tests lo comparan contra el `/v3/api-docs` real. Si alguien agrega un error o un endpoint sin documentarlo, el test falla.
- **"Errores comunicados de forma coherente":** cada endpoint de B tiene un 400 probado con su `codigo` y sus `errores` por campo (etapa 11 del plan), y los tres casos que `docs/errores.md` marcaba sin test quedaron probados.
- **Robustez:** el servicio ya no arranca con un parámetro de R15 que falta, en lugar de comportarse mal sin avisar.

## 17. Limitaciones y pendientes

**Para A y D, por si quieren alinearlo en su parte de la KAN-34 (no toqué su código):**
- **ms-socios (A), las noches (A) y las reservas (D) documentan solo las respuestas de éxito.** Las operaciones de B documentan también los errores, con el esquema `ProblemDetail`. Para que todo el sistema siga un criterio:
  - en ms-socios, el customizer de ms-equipamiento ya se puede copiar entero, porque A copió el de los roles (documento 08 de A, 4.8);
  - en ms-observaciones, `ProblemaDocumentado` ya está en `config/` y lo puede nombrar cualquier `@ApiResponse`. Un customizer en `SwaggerConfig` (de D) lo haría para todos los controllers a la vez.
- **Los roles en ms-observaciones no salen solos.** Las reservas (D) los nombran dentro del texto del `@Operation`, sin el formato "Roles: …"; las noches (A) y lo de B usan ese formato, a mano.

**Limitaciones conocidas:**
- **Los errores de dominio (400, 404, 409, 422, 500 y 503) están escritos a mano.** El test compara los códigos con un mapa, también escrito a mano. Si un endpoint empezara a devolver un error nuevo, nadie lo notaría hasta revisar el mapa.
- **`SwaggerOperacionesDeBTest` controla solo el cierre y `/internal/**`.** En ms-observaciones no hay un test de todas las operaciones (sección 4.4).
- **`ProblemaDocumentado` repite la forma que arma commons.** Si commons cambiara el ProblemDetail, habría que cambiar el record y el esquema de `SwaggerConfig` de ms-equipamiento.
- **El 401 de un endpoint lo responde el filtro de seguridad, no el controller.** Swagger lo muestra en cada operación porque todas exigen el token, y así lo dice el plan 2.2.
