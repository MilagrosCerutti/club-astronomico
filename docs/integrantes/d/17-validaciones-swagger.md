# 17 · Validaciones y Swagger de los endpoints de reservas (etapa 11)
Autora: Valentina Bolaño (D) · MR: !90 · Revisora: Milagros Cerutti (B), en lugar de C (anillo, plan 6.5), como en los MR !70, !72 y !82, según lo acordado en el grupo; además, la sección 17 tiene una sugerencia para `club-commons/error/`, que es suyo, y que B rechazó el 17/11/2026 · Estado: implementado y probado (ms-observaciones: 1402 tests, 0 fallos, 0 errores, 16/11/2026; sección 13); Swagger UI revisado a mano el 16/11/2026 con la imagen reconstruida (sección 13) · Rama: `test/d-validaciones-swagger` · Base: `develop` en `4ccc14c` (merge del MR !82) · Decisiones: no hay una decisión nueva (sección 4); la próxima libre sigue siendo la 0030 · Continúa: documentos 03 y 04 (los endpoints), 13 (`docs/errores.md` y el pendiente de la etapa 11)

## 1. Objetivo funcional

La etapa 11 del plan (8.2) pide tres cosas a cada dueña: que cada endpoint tenga al menos un 400 probado, que el ProblemDetail sea igual en los tres servicios y que Swagger muestre todos los endpoints públicos y ninguno que no exista. Este MR lo cumple en mis seis endpoints de ms-observaciones:

- `GET /api/reservas/ping`
- `POST /api/reservas`
- `GET /api/reservas`
- `GET /api/reservas/{id}`
- `PUT /api/reservas/{id}`
- `POST /api/reservas/{id}/cancelacion`

Concretamente:

- **Validaciones:** cada 400 que se puede provocar en esos endpoints queda probado con el formato completo de A.4: status 400, `codigo` `VALIDACION` y `errores: [{campo, mensaje}]` con el campo que corresponde. Donde no hay 400 posible, se dice y se explica por qué.
- **Swagger:** quien abra `/swagger-ui.html` en el 8083 ve, en cada endpoint mío, qué hace, qué roles lo pueden usar y qué respuestas puede recibir, con los mismos códigos de [`docs/errores.md`](../../errores.md).

Lo que es de otra dueña no se toca: si necesita un cambio, queda anotado en la sección 17.

## 2. Relación con el dominio

- **Proceso A, paso 1** (crear y modificar): el socio es el `sub` del token, y el cuerpo es el pedido de A.5. Las validaciones de entrada son las que se controlan antes de cualquier regla: campos obligatorios, minuto exacto ([`0013-proceso-a-reservas.md`](../../decisiones/0013-proceso-a-reservas.md), punto 4) y una franja con el inicio antes del fin (plan 2.1, `FranjaHoraria` semiabierta).
- **R15** (consultar y cancelar): [`0014-consulta-y-cancelacion-reservas.md`](../../decisiones/0014-consulta-y-cancelacion-reservas.md). La cancelación no tiene cuerpo (punto 2).
- **Dominio §9 (matriz de permisos):** los roles que van en cada `@Operation` son los de A.5, que salen de esa matriz.
- **Plan, Anexo A.4:** formato del ProblemDetail y del 400. **Plan, Anexo A.5:** rutas, roles y cuerpos.
- **Decisiones [0002](../../decisiones/0002-errores-de-commons.md) y [0022](../../decisiones/0022-revision-integracion-b.md), punto 4:** cómo arma commons cada 400, y cuándo `errores` va vacío.

Ninguna regla R1–R20 cambia: los 422 siguen saliendo del servicio como hasta ahora.

## 3. Responsabilidad arquitectónica

- **Míos, y los toco en este MR:**
  - `reserva/ReservaController.java` y `reserva/PingController.java`: anotaciones de Swagger (paso 3);
  - `reserva/dto/ReservaPedido.java`: el control de inicio antes del fin (sección 4);
  - sus tests: `ReservaControllerTest`, `ReservaPedidoTest` y una clase nueva, `SwaggerReservasTest`;
  - este documento;
  - `docs/errores.md`, que mantengo yo ([documento 13](13-readme-hito-3.md)), solo en la fila que cambie.
- **Míos, y no los toco:**
  - `config/SwaggerConfig.java` ([0005](../../decisiones/0005-esqueleto-ms-observaciones.md), punto 10): no se le agrega el personalizador de roles (sección 4);
  - `application.yml`: no hace falta excluir nada (sección 4);
  - `ArranqueTest`: sus pruebas de Swagger siguen como están, y lo nuevo va en `SwaggerReservasTest`.
- **De otras dueñas, y no los toco:**
  - `cierre/CierreController` (`POST /api/reservas/{id}/cierre`, B): está en su propia clase, así que en mis controllers no hay métodos de B;
  - `reasignacion/EventoEquipoController` (`/internal/eventos/equipos-no-operativos`, B);
  - el catálogo (C), las noches y las inscripciones (A);
  - `club-commons` (`error/` es de B): el manejador que arma cada 400 es suyo.

## 4. Decisiones de diseño

| Tema | Alternativas | Elegida y por qué |
|---|---|---|
| ¿Se oculta `/internal/**` en Swagger? | a) Dejarlo visible; b) `springdoc.paths-to-exclude` en `application.yml`; c) `OpenApiCustomizer` en `SwaggerConfig`; d) `@Hidden` en `EventoEquipoController` | **a).** El endpoint existe, así que mostrarlo no rompe "ninguno que no exista" (etapa 11). Además, queda igual que en ms-socios y ms-equipamiento: A y B muestran sus internos en una sección "Internos: …", y el `SwaggerDocumentacionTest` de cada uno comprueba que estén. El único interno de ms-observaciones es de B y ya tiene su sección, "Internos: eventos", con la aclaración de que el Gateway no lo enruta. La d) además es código de B. Como no cambia nada, no hace falta una 0030 |
| Inicio igual o posterior al fin | a) Dejar que lo rechace `FranjaHoraria` dentro del servicio; b) `@JsonIgnore @AssertTrue isInicioAnteriorAlFin()` en `ReservaPedido` | **b).** Hoy sale con `errores: []`, porque `FranjaHorariaInvalidaException` no nombra un campo (0022, punto 4). Con b), el 400 nombra el campo `inicioAnteriorAlFin` y sale al validar el cuerpo, antes que el 403 y el 404, como los demás errores del cuerpo. Es el mismo patrón que `isInstantesEnMinutoExacto`, en el mismo record, y que `SuspensionPedido.isDesdeAnteriorAHasta` de A ([documento 08 de A](../a/08-socios-publicos.md), sección 4). Como el de A, le pregunta al constructor de `FranjaHoraria` en lugar de copiar la regla. Con `inicio` o `fin` en `null` devuelve `true`, así ese caso lo informa solo `@NotNull` y no salen dos errores. `@JsonIgnore` evita que Jackson y Swagger lo tomen como un campo del cuerpo. `FranjaHoraria` sigue en el servicio como segunda defensa |
| Un cuerpo que no se puede leer: JSON mal formado, cuerpo ausente o un tipo equivocado | a) Comprobar en el test que `errores` está vacía; b) comprobar solo que `errores` existe como lista; c) cambiar commons | **b).** Commons lo responde con `errores: []` a propósito (0022, punto 4; Javadoc de `ManejadorGlobalErrores.handleExceptionInternal`). Si B algún día nombra el campo, mis tests no se rompen por un cambio de commons. La c) es código de B: va como sugerencia en la sección 17, que B rechazó el 17/11/2026 |
| Roles en Swagger | a) El `OperationCustomizer` de ms-socios y ms-equipamiento, copiado en `SwaggerConfig`; b) "Roles: …" escrito a mano en cada `@Operation` mío | **b).** El personalizador cambiaría la descripción de todas las operaciones de ms-observaciones: las del catálogo (C), las de noches e inscripciones (A) y las del cierre y el evento (B). Además, duplicaría el texto que `NocheController` ya escribe a mano ("Cualquier usuario autenticado"). Escrito a mano, cambia solo lo mío. Los textos salen de A.5: en `GET /{id}`, "SOCIO solo la propia"; en `PUT` y en la cancelación, "SOCIO dueño"; en el ping, "cualquier rol autenticado". La contra: si cambia un `@PreAuthorize`, hay que cambiar el texto a mano. `SwaggerReservasTest` controla que cada operación tenga "Roles:" |
| Qué respuestas se declaran con `@ApiResponse` | a) Solo el éxito que no es 200, como A y B; b) el éxito y los errores | **b),** siempre con el éxito declarado (201 en el `POST`, 200 en los demás). Para cada endpoint, solo los códigos que [`docs/errores.md`](../../errores.md) tiene para él. Si aparece uno que el código devuelve y la tabla no tiene, o al revés, se frena y se decide antes de seguir. Va más allá que A y B: B lo dejó como pendiente en su [documento 04](../b/04-equipamiento.md), sección 17 ("Errores no documentados en Swagger") |
| Qué errores de commons no se declaran | a) Todos los de `docs/errores.md` que pueden salir, incluidos los genéricos de commons; b) solo los de A.4 | **b).** `RUTA_NO_ENCONTRADA` (404), `METODO_NO_PERMITIDO` (405), `TIPO_NO_SOPORTADO` (415), `SOLICITUD_NO_SOPORTADA` y `ERROR_INTERNO` (500) no están en A.4 (decisión 0002) y salen igual en cualquier endpoint de los tres servicios: no describen nada propio de las reservas. Están explicados en `docs/errores.md` |
| Qué contenido muestran las respuestas de error | a) Sin `content`; b) `content` con el esquema `ProblemDetail`; c) `content` con solo el tipo `application/problem+json` | **c).** Con a), springdoc les pone el esquema del éxito: el 404 de `GET /{id}` decía que devolvía una `ReservaDTO`, y el 401 del ping, un `PingDTO` (comprobado en el `/v3/api-docs` del test, 15/11/2026). Con b), Swagger mostraba `codigo` y `errores` adentro de un campo `properties`, porque así es la clase `ProblemDetail` de Spring, y en la respuesta real van al mismo nivel que `status` (A.4). Con c) queda el tipo correcto y ningún esquema falso; el formato está en la descripción de cada respuesta y en A.4. `SwaggerReservasTest` lo controla |
| Tipo de la respuesta de éxito | a) Sin `content`; b) `content` con `application/json` y el esquema | **b).** Salió de la revisión en Swagger UI (16/11/2026): sin `content`, springdoc declara el éxito con el tipo comodín `*/*`. Ahora es `application/json` con `ReservaDTO` (una lista en `GET /api/reservas`, `PingDTO` en el ping) |
| Ejemplo del cuerpo de `POST` y `PUT` | a) El que arma springdoc; b) `@Schema(example = …)` en cada campo de `ReservaPedido`, con el pedido de A.5 | **b).** También salió de la revisión: el ejemplo de springdoc tenía el inicio igual al fin y con segundos, así que "Try it out" daba 400. El de A.5 (`equipoId` 3, `objetoId` 6, `sitioId` 1, de 02:00 a 04:00 UTC del 15/11/2026) **sirve para mostrar el formato**. Como la fecha es fija y ya pasó, si se manda tal cual, el turno no empieza entre 2 h y 30 días después: 422 `R13_ANTICIPACION`. Para probar de verdad hay que cambiar las fechas |
| `@SecurityRequirement` por método | Agregarlo en cada método | **No.** `SwaggerConfig` ya aplica el esquema `bearer-jwt` a todas las operaciones, y alcanza: todas mis rutas piden token |
| Dónde se prueba `/v3/api-docs` | a) Un `@WebMvcTest` con la autoconfiguración de springdoc importada a mano; b) `@SpringBootTest` con Testcontainers, como A y B | **b),** en una clase nueva, `SwaggerReservasTest`, sin tocar `ArranqueTest`. Es el patrón de `SwaggerDocumentacionTest` de A y de B, que ya funciona, y comparte el contexto con `ArranqueTest`. Comprueba que estén mis seis rutas, que el `POST` declare 201 y no 200, y que cada operación mía termine con su línea de roles. Suma tres tests más, que salieron después: que los errores de mis operaciones sean `application/problem+json` sin esquema, que los éxitos sean `application/json` con su esquema, y que el ejemplo de `ReservaPedido` sea el de A.5 (filas anteriores). No comprueba nada de `/internal/**`: queda como está (primera fila) |
| ¿Decisión nueva? | Una 0030 | **No.** No cambia ningún contrato, código de error ni ruta. El control nuevo de `ReservaPedido` aplica lo que ya dicen A.4 (el 400 nombra el campo) y la franja semiabierta del plan 2.1 |

### 4.1 Inventario de los 400, por endpoint

Hoy, en `develop` (`4ccc14c`). Cada fila dice qué 400 se puede provocar, qué test lo prueba (todos en `ReservaControllerTest`) y cómo responde. La columna "Falta" es lo que se hace en el paso 2.

Mensajes de commons que se repiten abajo:

| Constante de `ManejadorGlobalErrores` | Texto |
|---|---|
| `detail` de un 400 de validación | "Hay datos inválidos en el pedido" |
| `detail` de un cuerpo que no se puede leer | "El cuerpo del pedido no se puede leer" |
| Mensaje de un parámetro de tipo incorrecto | "No tiene el tipo esperado" |

**`GET /api/reservas/ping`: no aplica.** No tiene parámetros, ni de ruta ni de consulta, ni cuerpo. Lo único que puede fallar es el token, y eso es un 401 (`PingControllerTest`).

**`GET /api/reservas`: no aplica.** No tiene parámetros: el socio sale del token, y si ve todas o solo las propias sale del rol (0014, punto 4). Un parámetro de consulta desconocido (`?estado=xyz`) Spring lo ignora y responde 200. No se agrega un filtro solo para tener un 400: A.5 no lo pide.

**`GET /api/reservas/{id}`:**

| 400 | Test hoy | Cómo responde hoy | Falta |
|---|---|---|---|
| `{id}` que no es un número (`abc`) | `consultarConUnIdQueNoEsUnNumeroEs400` | 400, `VALIDACION`. Según el código de commons, `errores: [{campo: "id", mensaje: "No tiene el tipo esperado"}]` (`TypeMismatchException` con el nombre del parámetro; 0022, punto 4) | El test comprueba el status y el `codigo`, pero no `errores`. Se suma `errores[0].campo` = `id`, y se confirma con el test que sea así |

Un id negativo o 0 no es un 400: es un `Long` válido, llega al servicio y responde 404 `RESERVA_NO_ENCONTRADA`. A.4 no pide `@Positive`, y no se agrega.

**`POST /api/reservas`:**

| 400 | Test hoy | Cómo responde hoy | Falta |
|---|---|---|---|
| Falta un campo obligatorio | `siFaltaUnCampoEs400ConElCampo` (sin `equipoId`) | 400, `VALIDACION`, `errores: [{campo: "equipoId", mensaje: "El equipo es obligatorio"}]` | Nada: ya comprueba el campo |
| Cuerpo vacío `{}` | `elCuerpoInvalidoSeControlaAntesQueElRol`, con rol VISITANTE: prueba que el 400 sale antes que el 403 | 400, `VALIDACION`, cuatro errores ordenados por campo: `equipoId`, `fin`, `inicio`, `objetoId` | Ese test es del orden 400-403: no se toca. No hace falta otro para `{}` en el `POST`: lo cubre el de arriba (un campo) |
| Inicio o fin con segundos | `unInicioConSegundosEs400` | 400, `VALIDACION`, `errores: [{campo: "instantesEnMinutoExacto", mensaje: "El inicio y el fin tienen que estar en un minuto exacto"}]` | Nada |
| Inicio igual o posterior al fin | `unInicioPosteriorAlFinEs400`, que simula que el servicio lanza `FranjaHorariaInvalidaException` | 400, `VALIDACION`, `detail` "El inicio de la franja (…) tiene que ser anterior al fin (…)", `errores: []`. Sale desde el servicio | Un test nuevo con el cuerpo invertido de verdad, que espere `errores[0].campo` = `inicioAnteriorAlFin` (sección 4). Otro con inicio igual al fin |
| JSON mal formado | `unJsonMalFormadoEs400` | 400, `VALIDACION`, `detail` "El cuerpo del pedido no se puede leer", `errores: []` | Comprobar que `errores` existe como lista (sección 4) |
| Cuerpo ausente (con `Content-Type: application/json`) | Ninguno | Igual que el JSON mal formado | Un test nuevo |
| Un campo con el tipo equivocado (`"equipoId": "tres"`, `"inicio": "ayer"`) | Ninguno | Igual que el JSON mal formado: Jackson no puede leer el cuerpo | Un test nuevo, con `"equipoId": "tres"` |

Sin `Content-Type` no es un 400: es 415 `TIPO_NO_SOPORTADO`, de commons.

**`PUT /api/reservas/{id}`:** usa el mismo `ReservaPedido` que el `POST` (`@Valid @RequestBody ReservaPedido pedido` en [ReservaController.java](../../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/reserva/ReservaController.java)), así que tiene los mismos 400 del cuerpo, más el del `{id}`.

| 400 | Test hoy | Cómo responde hoy | Falta |
|---|---|---|---|
| Cuerpo vacío `{}` | `modificarConUnCuerpoInvalidoEs400` | 400, `VALIDACION`, los cuatro errores | El test solo comprueba que `errores` no esté vacía. Se cambia por los cuatro campos |
| `{id}` que no es un número | `unIdQueNoEsUnNumeroEs400` | Como en el `GET` | Se suma `errores[0].campo` = `id` |
| Inicio igual o posterior al fin | Ninguno | Hoy recién lo detecta el servicio, **después** de buscar la reserva y de controlar el dueño, el estado y el plazo (`ReservaService.modificar`). Así, con este cuerpo, hoy responde: con una reserva inexistente, 404 `RESERVA_NO_ENCONTRADA`; con una ajena, 403 `PROHIBIDO`; con una en un estado que no permite modificarla (`verificarModificable`), 409 `TRANSICION_INVALIDA`; a menos de 2 h de su inicio actual, 422 `R15_FUERA_DE_PLAZO` | Un test nuevo, con inicio posterior y con inicio igual al fin. Con el control en el cuerpo, **en los cuatro casos pasa a responder 400**, antes que todo lo demás, como el resto de los errores del cuerpo (un campo faltante ya salía 400 antes que el 403 o el 404). Se anota en `docs/errores.md` en el paso 5 |
| Inicio con segundos, JSON mal formado, cuerpo ausente, tipo equivocado | Ninguno | Como en el `POST` | Uno de minuto exacto, que nombra el campo. Los de cuerpo ilegible ya quedan probados en el `POST` con el mismo record y el mismo manejador: no se repiten |

**`POST /api/reservas/{id}/cancelacion`:**

| 400 | Test hoy | Cómo responde hoy | Falta |
|---|---|---|---|
| `{id}` que no es un número | `cancelarConUnIdQueNoEsUnNumeroEs400` | Como en el `GET` | Se suma `errores[0].campo` = `id` |

No tiene cuerpo (0014, punto 2): el método no declara `@RequestBody`, así que Spring no lo lee. Un cuerpo cualquiera se ignora y responde 200 (`cancelarIgnoraUnCuerpoConOtroMotivo`).

**El rol de los tests.** Los tests nuevos usan el rol que el endpoint acepta: SOCIO en `POST`, `PUT` y cancelación, SOCIO en el `GET /{id}`. Así un 401 o un 403 no pueden tapar el 400. De todos modos, Spring valida el cuerpo y convierte el `{id}` antes de llamar al método donde actúa `@PreAuthorize` ([ReservaControllerTest.java](../../../ms-observaciones/src/test/java/ar/edu/utn/frc/club/observaciones/reserva/ReservaControllerTest.java), `elCuerpoInvalidoSeControlaAntesQueElRol`).

**Qué cambia en lo que ya existe** con el control nuevo de `ReservaPedido`:

- `unInicioPosteriorAlFinEs400` **no cambia**: usa el pedido de A.5, que es válido, y simula la excepción en el servicio. Sigue probando que commons traduce `FranjaHorariaInvalidaException` a 400 si llega desde el servicio.
- Los tests de servicio que arman un `ReservaPedido` invertido (`ReservaServiceCrearTest`, línea 289) no pasan por el validador, así que siguen igual.
- Ninguna colección de [`docs/pruebas/`](../../pruebas/) compara un `VALIDACION` (grep, 15/11/2026).
- **La fila de `VALIDACION` de ms-observaciones en `docs/errores.md` cambia:** hoy dice "franja con el inicio igual o posterior al fin (`FranjaHorariaInvalidaException`)". En reservas, ahora lo rechaza la validación del cuerpo (campo `inicioAnteriorAlFin`). En noches (A) sigue siendo la excepción. Se actualiza en el paso 5.

### 4.2 Swagger hoy, en mis endpoints

| Endpoint | `@Tag` | `@Operation` | Roles en la descripción | `@ApiResponse` | `@SecurityRequirement` |
|---|---|---|---|---|---|
| `GET /api/reservas/ping` | "Ping" (en la clase) | No | No | No | No (lo aplica `SwaggerConfig` a todo) |
| `GET /api/reservas` | "Reservas" (en la clase) | "Listar reservas" | Sí, en el texto: "SOCIO ve las propias; INSTRUCTOR y COMISION, todas" | No | No (ídem) |
| `GET /api/reservas/{id}` | "Reservas" | "Consultar una reserva" | Sí, en el texto: "SOCIO solo la propia…" | No | No (ídem) |
| `POST /api/reservas` | "Reservas" | "Crear una reserva" | No | No | No (ídem) |
| `PUT /api/reservas/{id}` | "Reservas" | "Modificar una reserva propia" | No ("propia" sin el rol) | No | No (ídem) |
| `POST /api/reservas/{id}/cancelacion` | "Reservas" | "Cancelar una reserva propia" | No | No | No (ídem) |

**Qué muestra `/v3/api-docs`**, deducido del código al empezar (paso 1). Se confirmó en el `/v3/api-docs` de `SwaggerReservasTest` (paso 3) y en Swagger UI el 16/11/2026 (sección 13):

- Mis seis rutas. `ArranqueTest` ya comprueba que estén el ping, el `POST`, el `PUT`, los dos `GET` y la cancelación sin cuerpo, sin el JWT como parámetro y sin `instantesEnMinutoExacto` en el esquema de `ReservaPedido`.
- Sin `@ApiResponse`, springdoc arma la respuesta desde el tipo que devuelve el método: el `POST` aparece con **200**, aunque responde 201 con `Location`.
- Ningún código de error en mis operaciones.
- **`/internal/eventos/equipos-no-operativos` aparece,** en la sección "Internos: eventos" de B: no hay ninguna exclusión de springdoc en `application.yml` ni en `SwaggerConfig`. Queda así (sección 4).

### 4.3 Cómo lo resolvió A en ms-socios

- **`@Tag` por controller**, con nombres legibles ("Socios", "Inasistencias", "Internos: socios", "Ping"), y `@Operation` con resumen y, a veces, descripción.
- **Roles con un `OperationCustomizer`** en su `SwaggerConfig`, copiado del de B ([documento 08 de A](../a/08-socios-publicos.md), sección 4.8): lee el `@PreAuthorize` de cada método y agrega "Roles: X, Y" al final de la descripción. Acá no se copia (sección 4), pero se usa el mismo formato, "Roles: …", al final de la descripción.
- **`@ApiResponse` solo para los éxitos que no son 200:** 201 en las altas, 204 en el levantamiento de la suspensión, 201 y 200 en la inasistencia interna. Sin errores.
- **Los internos se muestran,** en la sección "Internos: socios".
- **`SwaggerDocumentacionTest`** con `@SpringBootTest` y el PostgreSQL de Testcontainers (`PostgresDePrueba`), contra el `/v3/api-docs` real: exactamente sus 16 operaciones, cada una con sus roles al final de la descripción, los códigos de éxito, el esquema `bearer-jwt` y los esquemas de los cuerpos. Lee los `responses` con un puntero JSON (`/paths/~1api~1socios/post/responses`). `SwaggerReservasTest` sigue ese mismo patrón.

## 5. Estructura de archivos

| Archivo | Nuevo o modificado | Responsabilidad |
|---|---|---|
| `docs/integrantes/d/17-validaciones-swagger.md` | Nuevo | Este documento |
| `ms-observaciones/.../reserva/dto/ReservaPedido.java` | Modificado | `isInicioAnteriorAlFin()` y los ejemplos de Swagger con el pedido de A.5 (sección 6) |
| `ms-observaciones/.../reserva/ReservaController.java` | Modificado | Roles al final de cada descripción, `@ApiResponse` del éxito y de los errores, y las constantes de esos textos |
| `ms-observaciones/.../reserva/PingController.java` | Modificado | `@Operation` con roles, y `@ApiResponse` 200 y 401 |
| test: `reserva/ReservaControllerTest.java` | Modificado | Los 400 con `errores[].campo` que faltaban (sección 13) |
| test: `reserva/dto/ReservaPedidoTest.java` | Modificado | `inicioAnteriorAlFin`, con sus dos valores límite |
| test: `SwaggerReservasTest.java` | Nuevo | El `/v3/api-docs` real, en mis seis endpoints (sección 13) |
| `docs/errores.md` | Modificado | Filas de `VALIDACION` (ms-observaciones), `SOLAPAMIENTO`, R8 a R11 y R13 (sección 11) |
| `README.md` | Modificado | Una línea en el índice de la documentación: este documento. El resto no cambia (sección 15) |
| `docs/integrantes/d/13-readme-hito-3.md` | Modificado | Una línea "Resuelto en…" en la fila 25 del plan 10.1, en su sección 17. El resto no cambia |

No cambian `SwaggerConfig`, `application.yml`, `ArranqueTest`, `club-commons` ni ningún archivo de otra integrante.

Commits:

| # | Commit | Mensaje | Qué lleva |
|---|---|---|---|
| 1 | `ac5508d` | `docs(obs-reserva): documento 17 con el inventario de los 400 y de Swagger de los endpoints de reservas` | Este documento, secciones 1 a 4 (paso 1) |
| 2 | `a937850` | `test(obs-reserva): 400 con campo en los endpoints de reservas e inicio anterior al fin en ReservaPedido` | `ReservaPedido`, sus tests y los de `ReservaControllerTest`; en este documento, los cuatro casos del `PUT` que pasan a 400 (paso 2) |
| 3 | `68b53c0` | `docs(obs-reserva): Swagger de los endpoints de reservas con roles y respuestas, y SwaggerReservasTest` | Los dos controllers y `SwaggerReservasTest`; en este documento, las filas de los errores genéricos y de `problem+json` (paso 3) |
| 4 | `0a79762` | `docs(obs-reserva): respuestas 2xx como application/json y ejemplo de A.5 en el cuerpo de las reservas` | Las dos correcciones que salieron de la revisión en Swagger UI (paso 4; secciones 4 y 13) |
| 5 | `8bffab8` | `docs(obs-reserva): documento 17 de D, secciones 5 a 17, y errores.md de reservas` | Este documento, secciones 5 a 17; `docs/errores.md`; el README y el documento 13 |
| 6 | `f9434c9` | Merge de `origin/develop` | Trae lo fusionado en `develop` desde la base: los MR de A (`test/a-etapa-11-400`, `docs/a-problemdetail-401-403` y `test/a-swagger-inscripciones`) y de B (`docs/b-proceso-d`). No cambia ningún archivo de este MR |
| 7 | `881a9ce` | `docs(obs-reserva): numero del MR !90 en los documentos 17 y 13, y en errores.md` | El número del MR en el encabezado de este documento, en la línea "Resuelto en…" del documento 13 y en la línea de fecha de `docs/errores.md`; esta tabla |
| 8 | este commit | `docs(obs-reserva): rechazo de B a la sugerencia del campo en el 400 de tipo equivocado` | El rechazo de B (17/11/2026) en la sugerencia de la sección 17, y la misma aclaración en el encabezado y en las secciones 4 y 15; esta fila |

## 6. Explicación del código

**`ReservaPedido.isInicioAnteriorAlFin()`** ([ReservaPedido.java:47](../../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/reserva/dto/ReservaPedido.java#L47)).
- **Qué hace:** como tiene `@AssertTrue`, Jakarta Validation lo llama al validar el cuerpo (`@Valid` en el controller). Si el inicio no es anterior al fin devuelve `false`, y el 400 nombra el campo `inicioAnteriorAlFin`: el nombre del método sin el `is`.
- **Cómo decide:** arma una `FranjaHoraria` y atrapa solo `FranjaHorariaInvalidaException`. Así la regla está en un solo lugar (commons) y el record no la copia. Es el mismo patrón que `SuspensionPedido.isDesdeAnteriorAHasta` de A.
- **Con `inicio` o `fin` en `null` devuelve `true`:** ese caso lo informa `@NotNull`, y no salen dos errores por lo mismo.
- **`@JsonIgnore`:** sin él, Jackson lo trataría como un campo más y Swagger lo mostraría en el cuerpo. Lo vio la revisión en Swagger UI (sección 13).
- **Quién lo llama:** Spring, al armar el argumento `@Valid @RequestBody ReservaPedido` de `crear` y de `modificar`, **antes** de entrar al método. Por eso sale antes que el 403 de `@PreAuthorize` y antes de que `ReservaService` busque la reserva.

**Los ejemplos de `ReservaPedido`** ([ReservaPedido.java:20-24](../../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/reserva/dto/ReservaPedido.java#L20-L24)): `@Schema(example = …)` en cada componente del record, con el pedido de A.5. Solo cambian lo que muestra Swagger.

**`ReservaController`** ([ReservaController.java](../../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/reserva/ReservaController.java)).
- **Constantes de texto** (líneas 61 a 76): una anotación solo acepta valores fijos, así que los textos que se repiten en varios endpoints (el 401, el `id` inválido, el cuerpo inválido, las reglas del proceso A…) son `static final String`. `NO_AUTENTICADO` es de paquete porque también lo usa `PingController`.
- **`@Operation`:** el mismo resumen de antes. La descripción termina con `\n\nRoles: …`, con el texto de A.5, y Swagger UI lo muestra como un párrafo aparte.
- **`@ApiResponse` del éxito:** `application/json` con `ReservaDTO` (en el listado, un `@ArraySchema` de `ReservaDTO`). El `POST` declara 201 y ningún 200.
- **`@ApiResponse` de los errores:** el código HTTP, el `codigo` de A.4 y cuándo sale, con `content = @Content(mediaType = APPLICATION_PROBLEM_JSON_VALUE)`. Sin esquema, a propósito (sección 4).
- **No cambia ningún método:** ni las rutas, ni los `@PreAuthorize`, ni lo que se le pasa al servicio.

**`PingController`** ([PingController.java:28](../../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/reserva/PingController.java#L28)): `@Operation` con "Roles: cualquier rol autenticado", y el 200 (`PingDTO`) y el 401. No tiene `@PreAuthorize`: el token ya lo exige `SeguridadConfig`.

**`SwaggerReservasTest`** ([SwaggerReservasTest.java](../../../ms-observaciones/src/test/java/ar/edu/utn/frc/club/observaciones/SwaggerReservasTest.java)): lee el `/v3/api-docs` real con `MockMvc`, lo pasa a un `JsonNode` y lo recorre con punteros JSON, como el `SwaggerDocumentacionTest` de A. `ESPERADAS` (línea 36) tiene mis seis operaciones con su línea de roles. Los seis tests están en la sección 13.

## 7. Flujo de ejecución

El flujo de un pedido válido no cambia. Cambia dónde se corta un `PUT` con el inicio igual o posterior al fin: antes llegaba a `ReservaService.modificar`, que buscaba la reserva y controlaba el dueño, el estado y el plazo antes de armar la franja. Ahora se corta al validar el cuerpo.

```mermaid
sequenceDiagram
    participant C as Cliente
    participant G as Gateway
    participant F as Filtro de seguridad
    participant D as Spring MVC
    participant V as Validación del cuerpo
    participant M as ManejadorGlobalErrores (commons)
    participant S as ReservaService

    C->>G: PUT /api/reservas/42 con inicio igual o posterior al fin
    G->>F: reenvía con el JWT
    F->>D: token válido
    D->>V: arma ReservaPedido y lo valida
    V-->>D: isInicioAnteriorAlFin da false
    D->>M: MethodArgumentNotValidException
    M-->>C: 400 VALIDACION con el campo inicioAnteriorAlFin
    Note over S: no se llama, ni se consulta la base ni otro servicio
```

Con un cuerpo válido, el flujo sigue como en los documentos 03 y 04: `@PreAuthorize`, `ReservaService` (404, 403, 409, R15 y los controles del proceso A) y la respuesta.

## 8. Interacciones

No cambia ninguna llamada. Un cuerpo inválido se corta antes del servicio, así que **no se consulta a ms-socios, a ms-equipamiento, al catálogo ni a la base**. Antes, un `PUT` con la franja invertida leía la reserva de la base antes de fallar.

## 9. Persistencia

No aplica: no cambia ninguna entidad, columna ni consulta.

## 10. Validaciones y reglas

| Validación | Dónde | Endpoints |
|---|---|---|
| `equipoId`, `objetoId`, `inicio` y `fin` obligatorios | `@NotNull` en `ReservaPedido` | `POST`, `PUT` |
| Inicio y fin en un minuto exacto (0013, punto 4) | `ReservaPedido.isInstantesEnMinutoExacto` | `POST`, `PUT` |
| **Inicio anterior al fin (nuevo)** | `ReservaPedido.isInicioAnteriorAlFin`, que le pregunta a `FranjaHoraria` | `POST`, `PUT` |
| Inicio anterior al fin (segunda defensa) | `new FranjaHoraria(...)` en `ReservaService.crear` y `modificar` | Solo si el servicio se llama sin pasar por el controller (por ejemplo, en sus tests) |
| `{id}` numérico | Spring convierte la ruta a `Long`; commons lo informa (`TypeMismatchException`) | `GET /{id}`, `PUT`, cancelación |
| Cuerpo legible | Jackson; commons lo informa (`HttpMessageNotReadableException`) | `POST`, `PUT` |

**No aplica** en `GET /api/reservas` ni en el ping: no tienen parámetros ni cuerpo (sección 4.1).

Ninguna regla R1–R20 cambia. R13 (anticipación y duración) sigue en `ValidadorTurno`: un turno de un minuto es un pedido válido, que R13 rechaza con 422 (`ReservaPedidoTest.unFinUnMinutoDespuesDelInicioEsValidoParaElPedido`).

## 11. Manejo de errores

No cambia ningún código de error. Cambia **cuál sale primero** en un caso: un `PUT` con el inicio igual o posterior al fin.

| Reserva del `PUT` | Antes, con ese cuerpo | Ahora |
|---|---|---|
| No existe | 404 `RESERVA_NO_ENCONTRADA` | 400 `VALIDACION` |
| Es de otro socio | 403 `PROHIBIDO` | 400 `VALIDACION` |
| No está CONFIRMADA ni CONDICIONAL | 409 `TRANSICION_INVALIDA` | 400 `VALIDACION` |
| Faltan menos de 2 h para su inicio | 422 `R15_FUERA_DE_PLAZO` | 400 `VALIDACION` |

Es el mismo orden que ya tenían los demás errores del cuerpo (un campo faltante ya salía 400 antes que el 403 o el 404): primero se valida lo que se mandó, después se busca la reserva. En el `POST` el código no cambia: ya salía 400, y ahora nombra el campo.

Ejemplo, `PUT /api/reservas/42` con `"inicio": "2026-11-15T02:00:00Z"` y `"fin": "2026-11-15T01:00:00Z"`:

```json
{
  "type": "https://club-astronomico.local/errores/validacion",
  "title": "Datos de entrada inválidos",
  "status": 400,
  "detail": "Hay datos inválidos en el pedido",
  "instance": "/api/reservas/42",
  "codigo": "VALIDACION",
  "errores": [{ "campo": "inicioAnteriorAlFin", "mensaje": "El inicio tiene que ser anterior al fin" }]
}
```

Un `{id}` que no es un número (`GET /api/reservas/abc`) tiene el mismo `type`, `title`, `detail` y `codigo`, con `"errores": [{ "campo": "id", "mensaje": "No tiene el tipo esperado" }]`.

**`docs/errores.md`, actualizado en este MR:**
- **`VALIDACION` de ms-observaciones:** en reservas, la franja invertida la rechaza la validación del cuerpo, con el campo, y están los cuatro casos del `PUT` de la tabla de arriba. En noches (A) sigue siendo `FranjaHorariaInvalidaException`, con `errores: []`. Suma `ReservaPedidoTest` y los dos tests nuevos del controller.
- **`SOLAPAMIENTO`:** al crear **o modificar** una reserva (antes decía "al reservar"). Suma `ReservaServiceModificarTest`.
- **R8 a R11 y R13:** "al crear o modificar una reserva (`POST` y `PUT /api/reservas/{id}`)". R13 suma los dos tests de `ReservaServiceModificarTest` que lo prueban.

En Swagger, cada endpoint declara solo los errores que esa tabla tiene para él. La comparación entre el código y la tabla no encontró diferencias (paso 3):
- todas las 422 del `POST` salen también en el `PUT`, porque los dos pasan por `ReservaService.verificar`;
- en el `PUT`, R2 no cuenta a la reserva que se modifica (`contarDeSocioEnSemana` con `excluirReservaId`).

## 12. Seguridad

No cambia ningún rol, ruta ni regla de seguridad.
- **Roles en Swagger:** los de A.5, escritos al final de cada descripción. Se ven sin token, porque `/swagger-ui/**` y `/v3/api-docs/**` son públicos (plan 2.2). Para "Try it out" hace falta cargar un token con el botón "Authorize".
- **El orden 401 → 400 → 403 no cambia:** el filtro corta un pedido sin token, Spring valida el cuerpo y la ruta antes de llamar al método, y `@PreAuthorize` actúa al llamarlo. Lo prueba `elCuerpoInvalidoSeControlaAntesQueElRol`. Los tests nuevos usan el rol que el endpoint acepta (SOCIO), así un 401 o un 403 no pueden tapar el 400.
- **`/internal/**` sigue visible en Swagger** (sección 4). Sigue exigiendo token y el rol SERVICIO, y el Gateway no lo enruta.

## 13. Pruebas

**Tests nuevos y modificados.**

`ReservaControllerTest` (`@WebMvcTest` con `jwt()`):

| Test | Nuevo o modificado | Qué comprueba |
|---|---|---|
| `unCuerpoAusenteEs400` | Nuevo | `POST` sin cuerpo: 400, `VALIDACION`, y `errores` es una lista |
| `unCampoConElTipoEquivocadoEs400` | Nuevo | `POST` con `"equipoId": "tres"`: lo mismo |
| `crearConInicioIgualOPosteriorAlFinEs400SinLlamarAlServicio` (2 casos) | Nuevo | `POST` con fin a las 01:00 y a las 02:00 (inicio a las 02:00): un error, campo `inicioAnteriorAlFin` y su mensaje; el servicio no se llama |
| `modificarConInicioIgualOPosteriorAlFinEs400SinLlamarAlServicio` (2 casos) | Nuevo | Lo mismo en el `PUT` |
| `modificarConUnInicioConSegundosEs400` | Nuevo | `PUT` con segundos: campo `instantesEnMinutoExacto` |
| `consultarConUnIdQueNoEsUnNumeroEs400`, `unIdQueNoEsUnNumeroEs400`, `cancelarConUnIdQueNoEsUnNumeroEs400` | Modificados | Un error, campo `id`, mensaje "No tiene el tipo esperado" (con `esperar400DelId`) |
| `modificarConUnCuerpoInvalidoEs400` | Modificado | Los cuatro campos, en el orden en que los devuelve commons (`Problemas.POR_CAMPO`: por campo y después por mensaje) |
| `unJsonMalFormadoEs400` | Modificado | Suma que `errores` es una lista. No comprueba que esté vacía: si commons algún día nombra el campo, el test no se rompe |
| `unInicioPosteriorAlFinEs400` | Modificado (solo el comentario) | La traducción de commons cuando `FranjaHorariaInvalidaException` llega desde el servicio |

`ReservaPedidoTest` (validador real de Jakarta, sin Spring):
- `unInicioPosteriorAlFinEsInvalido`;
- `unInicioIgualAlFinEsInvalido`, el valor límite;
- `unFinUnMinutoDespuesDelInicioEsValidoParaElPedido`, el otro lado del límite;
- `sinFinSeInformaSoloElFin`, para que no salgan dos errores.

`SwaggerReservasTest` (`@SpringBootTest` con el PostgreSQL de Testcontainers):

| Test | Qué comprueba |
|---|---|
| `estanLasSeisOperacionesDeReservas` | Mis seis operaciones están en `/v3/api-docs` |
| `crearDeclara201YNo200` | El `POST` declara 201 y no 200 |
| `cadaOperacionTerminaConSusRoles` | Cada descripción termina con su línea de roles, letra por letra |
| `losExitosSonApplicationJsonConSuEsquema` | El éxito de cada una es solo `application/json` y tiene esquema; el del listado es un `array` |
| `elEjemploDelPedidoEsElDeA5` | Los cinco ejemplos de `ReservaPedido` |
| `losErroresSonProblemJsonSinElEsquemaDelExito` | Cada error es solo `application/problem+json`, sin esquema. Antes controla que esté el 401, para que el test no pase sin revisar nada si cambia la ruta |

**Cómo se corrió:**

```bash
cd ms-observaciones && ./mvnw test -Dtest=SwaggerReservasTest,ReservaControllerTest,ReservaPedidoTest && cd ..   # las tres clases
cd ms-observaciones && ./mvnw test && cd ..                                                                       # la suite
```

| Corrida | Fecha | Resultado |
|---|---|---|
| Suite completa de ms-observaciones, después del paso 3 | 15/11/2026 | 1400 tests, 0 fallos, 0 errores |
| `SwaggerReservasTest`, `ReservaControllerTest` y `ReservaPedidoTest`, después del commit 4 | 16/11/2026 | 6, 76 y 9 tests, 0 fallos, 0 errores |
| Suite completa de ms-observaciones, con el código final | 16/11/2026 | 1402 tests, 0 fallos, **7 errores**, todos de `EquipoLibreEnCharlaTest` (noches, de A). El contexto no arrancó porque Docker respondió 500 al crear el contenedor de PostgreSQL (`InternalServerErrorException` de Testcontainers). Es una falla del entorno: esa clase no depende de nada de este MR, y en la corrida del 15/11 pasó |
| `EquipoLibreEnCharlaTest` sola, enseguida después | 16/11/2026 | 7 tests, 0 fallos, 0 errores |
| **Suite completa de ms-observaciones, con el código final, de nuevo** (Valentina, con el demo abajo) | 16/11/2026 | **1402 tests, 0 fallos, 0 errores, 0 saltados.** `BUILD SUCCESS` |

Solo ms-observaciones: en Windows, Testcontainers falla si corren varios proyectos en paralelo.

**Revisión en Swagger UI, 16/11/2026.** La hizo Valentina en http://localhost:8083/swagger-ui.html, con el `docker-compose.override.yml` del README y la imagen de ms-observaciones reconstruida (`mvnw.cmd clean package -DskipTests` y `docker compose up --build -d ms-observaciones`):

| Qué se miró | Resultado |
|---|---|
| Línea de roles al final de la descripción, en los seis | Como en `ESPERADAS` |
| Éxito | 201 en el `POST` y 200 en los demás |
| Errores | Todos `application/problem+json`, sin ejemplo |
| 400 del `PUT` | Explica que con el inicio igual o posterior al fin sale 400 antes de buscar la reserva |
| Tildes y ñ | Se leen bien |
| Esquema de `ReservaPedido` | Solo `equipoId`, `objetoId`, `sitioId`, `inicio` y `fin` |
| **Encontrado y corregido en el commit 4** | Los éxitos tenían el tipo comodín `*/*`, y el ejemplo del cuerpo tenía el inicio igual al fin y con segundos (con "Try it out" daba 400). Ahora son `application/json` y el pedido de A.5 (sección 4) |

**Lo que NO se probó:**
- **Swagger UI después del commit 4:** las dos correcciones las comprueba `SwaggerReservasTest` contra el `/v3/api-docs` del test, pero la interfaz no se volvió a mirar con una imagen nueva.
- **"Try it out" con un token** después de corregir el ejemplo.
- **Los 400 contra el compose o por el Gateway:** se prueban con `MockMvc`, no con un pedido real. Ninguna colección de `docs/pruebas/` compara un `VALIDACION` (grep, 15/11/2026).
- **Los cuatro casos del `PUT` que pasan a 400, uno por uno:** el test prueba que el servicio no se llama, y de eso se sigue que ninguno de los cuatro puede salir. No hay un test por caso.

## 14. Configuración

No aplica: no cambia ninguna dependencia, parámetro, perfil ni variable. Las anotaciones `@Operation`, `@ApiResponse`, `@Content`, `@ArraySchema` y `@Schema` vienen con `springdoc-openapi-starter-webmvc-ui`, que ya estaba en el `pom.xml`.

Para mirar Swagger: la sección [Swagger](../../../README.md#swagger) del README, con el `docker-compose.override.yml`.

## 15. Integración con el resto

**B (revisora).**
- **No cambia nada de commons.** Mis tests usan su formato tal como está: en los cuerpos que no se pueden leer, solo comprueban que `errores` sea una lista.
- **Para revisar:** la sugerencia de la sección 17 sobre el tipo equivocado. **B la rechazó el 17/11/2026** (sección 17).
- **No se tocan** su `CierreController` (está en otra clase, así que en mis controllers no hay métodos de B) ni su `EventoEquipoController`, que sigue visible en Swagger en "Internos: eventos" (sección 4).

**A.**
- **Las noches no cambian:** la franja invertida sigue saliendo de `FranjaHorariaInvalidaException`, con `errores: []`. Ahora la fila de `VALIDACION` de `docs/errores.md` lo dice. Hay una observación en la sección 17.
- **La parte de noches de la fila de `SOLAPAMIENTO` no cambia:** solo se agrega "o modificar" a la parte de reservas.

**C.** Las filas de R8 a R11 de `docs/errores.md` son de C (factibilidad). Solo se agrega en qué endpoints salen ("al crear o modificar una reserva"): C lo confirma.

**README.** Cambia solo el índice: una línea para este documento. El resto queda igual:
- "Estado al" se actualiza en cada hito, y la etapa 11 no es un hito;
- la sección Swagger ya explica el override y las URL;
- el README no lista los 400 ni los códigos por endpoint: para eso enlaza `docs/errores.md`.

**Documento 13** (MR !72, ya fusionado). Su sección 17 tenía como pendiente la fila 25 del plan 10.1: "Swagger en los tres servicios: cada una confirma la de su servicio". Se le suma una línea "Resuelto en…" para los endpoints de reservas, y no se reescribe nada más. Su otro pendiente de la etapa 11, los pedidos de colección para R5, sigue abierto (sección 17).

**No cambia ningún contrato:** ni el Anexo A, ni `docs/contratos/`, ni ninguna decisión. El 400 cumple mejor A.4, porque ahora nombra el campo.

## 16. Relación con el enunciado

- **Documentación de la API con Swagger:** mis seis endpoints muestran qué hacen, quién los puede usar y qué responden, también cuando fallan.
- **Validación de los datos de entrada:** cada 400 que se puede provocar en mis endpoints está probado, con el formato del Anexo A.4.
- **Manejo de errores uniforme:** el ProblemDetail del 400 es el de commons, igual en los tres servicios (plan 8.2, etapa 11).

## 17. Limitaciones y pendientes

**Sugerencia para B: nombrar el campo cuando el tipo es equivocado** (`club-commons/error/ManejadorGlobalErrores`).
- **Hoy:** `"equipoId": "tres"` sale con `errores: []`, porque para Spring es un cuerpo que no se puede leer (`HttpMessageNotReadableException`).
- **Por qué vale la pena:** acá sí hay un campo que nombrar, y Jackson lo sabe. La causa es un `InvalidFormatException` (en general, un `MismatchedInputException`), y su `getPath()` tiene el nombre del campo.
- **Cómo podría quedar:** en `erroresDe400`, si la causa es una de esas, `[{ "campo": "equipoId", "mensaje": "No tiene el tipo esperado" }]`, el mismo mensaje que ya usa para un parámetro de tipo incorrecto.
- **Es compatible con la [0022](../../decisiones/0022-revision-integracion-b.md), punto 4:** la 0022 no nombra el campo porque "el mensaje de Jackson trae detalles internos (clases, posiciones)". Con esto se toma solo el nombre del campo, nunca el mensaje de Jackson.
- **Lo decide B,** con la versión de commons que corresponda según la 0004. Mis tests no se rompen: solo comprueban que `errores` sea una lista.
- **Rechazada por B el 17/11/2026, en la revisión del MR !90.** Motivos:
  - es a propósito, por la 0022, punto 4: no mostrar detalles internos de Jackson;
  - la respuesta ya es 400 `VALIDACION`, con el mismo ProblemDetail en los tres servicios;
  - cambiarlo ahora implicaría subir commons en los cuatro `pom.xml`, una decisión nueva y correr todas las suites en la etapa final.

  `docs/errores.md` queda como está, y el tipo equivocado sigue saliendo con `errores: []`. No queda pendiente.

**Observación, sin pendiente: JSON mal formado y cuerpo ausente salen sin campo, a propósito.** No hay un campo que nombrar. Lo decidió la 0022, punto 4, y lo dice el Javadoc de `ManejadorGlobalErrores.handleExceptionInternal` ("vacío si no hay un campo que nombrar"). La lista va vacía y no se omite, así un cliente siempre puede leer `errores`.

**Mejora posible, mía: un esquema de error en `SwaggerConfig` que coincida con la respuesta real.**
- **Hoy** los errores muestran solo el tipo `application/problem+json`, sin esquema (sección 4). Es correcto, pero no muestra los campos.
- **La mejora:** registrar en `SwaggerConfig` un esquema con `type`, `title`, `status`, `detail`, `instance`, `codigo`, `regla` y `errores: [{campo, mensaje}]`, todos al mismo nivel, como responde commons (A.4), y referenciarlo desde los `@ApiResponse` de error.
- **Por qué no se hizo:** el esquema de `ProblemDetail` de Spring no sirve (pone `codigo` y `errores` dentro de `properties`), y uno propio es una copia del formato de commons que hay que mantener igual a mano. Ninguna fuente lo pide.
- **`SwaggerConfig` es mío** (0005, punto 10). Las demás integrantes podrían usar ese esquema en sus `@ApiResponse` si quisieran.

**No aplica: el listado y el ping no tienen un 400 posible.**
- `GET /api/reservas/ping` no tiene parámetros ni cuerpo.
- `GET /api/reservas` tampoco: el socio sale del token, y si ve todas o solo las propias sale del rol. Un parámetro de consulta desconocido se ignora y responde 200.
- No se agrega un filtro solo para tener un 400, porque A.5 no lo pide. El criterio de la etapa 11 ("cada endpoint tiene al menos un 400 probado") se cumple en los cuatro que reciben un `{id}` o un cuerpo.

**Observación para A, solo como referencia:** en `POST /api/noches`, una franja invertida sale de `FranjaHorariaInvalidaException` en `NocheService.crear`, con `errores: []`. Si A quiere que nombre el campo, el patrón es el mismo de `SuspensionPedido` y `ReservaPedido`, en su `NochePedido`. Es de A, en otro MR.
  - **Resuelto en el MR !94 de A** (`fix/a-noche-inicio-anterior-al-fin`, [decisión 0030](../../decisiones/0030-noche-franja-en-el-cuerpo.md), [documento 21 de A](../a/21-noche-inicio-anterior-al-fin.md)): `NochePedido` tiene `@JsonIgnore @AssertTrue isInicioAnteriorAlFin()`, como `ReservaPedido`. Una franja invertida sale 400 `VALIDACION` con el campo `inicioAnteriorAlFin`, antes que el 403. `FranjaHoraria` queda en el servicio como segunda defensa. A actualizó la fila de `VALIDACION` de ms-observaciones en `docs/errores.md`.

**Sigue abierto, del documento 13:** los pedidos de colección para `R5_EQUIPO_NO_APTO` y `R5_EQUIPO_NO_OPERATIVO`. Este MR no toca colecciones.
  - **Resuelto en el [documento 19](19-proceso-a-r5.md)** (`test/d-proceso-a-r5`): los dos pedidos están en la colección del proceso A, en verde por el Gateway el 17/11/2026.

**Riesgos conocidos:**
- **Los roles están escritos a mano.** Si cambia un `@PreAuthorize`, hay que cambiar el texto. `SwaggerReservasTest.cadaOperacionTerminaConSusRoles` falla si el texto de `ESPERADAS` y el de la anotación no coinciden, pero no los compara con el `@PreAuthorize`: hay que acordarse de cambiar los tres.
- **Los errores declarados se mantienen a mano.** Si un endpoint empieza a responder un código nuevo, hay que sumarlo a su `@ApiResponse` y a `docs/errores.md`.
- **El ejemplo del cuerpo tiene una fecha fija** (15/11/2026). Muestra el formato, pero mandado tal cual responde 422 `R13_ANTICIPACION`, porque el turno no empieza entre 2 h y 30 días después. Para probar con "Try it out" hay que cambiar las fechas.
- **No se declaran los códigos genéricos de commons** (404 de ruta, 405, 415, 500): pueden salir en cualquier endpoint, y están en `docs/errores.md`.

**No verificado:** Swagger UI después del commit 4, "Try it out" con un token, y los 400 con un pedido real (sección 13).
