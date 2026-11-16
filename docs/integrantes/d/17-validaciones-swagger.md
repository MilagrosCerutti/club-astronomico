# 17 · Validaciones y Swagger de los endpoints de reservas (etapa 11)
Autora: Valentina Bolaño (D) · MR: pendiente · Revisora: pendiente · Estado: secciones 1 a 4 (paso 1: inventario, sin cambios de código) · Rama: `test/d-validaciones-swagger` · Base: `develop` en `4ccc14c` (merge del MR !82) · Decisiones: no hay una decisión nueva (sección 4); la próxima libre sigue siendo la 0030 · Continúa: documentos 03 y 04 (los endpoints), 13 (`docs/errores.md`)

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
| Un cuerpo que no se puede leer: JSON mal formado, cuerpo ausente o un tipo equivocado | a) Comprobar en el test que `errores` está vacía; b) comprobar solo que `errores` existe como lista; c) cambiar commons | **b).** Commons lo responde con `errores: []` a propósito (0022, punto 4; Javadoc de `ManejadorGlobalErrores.handleExceptionInternal`). Si B algún día nombra el campo, mis tests no se rompen por un cambio de commons. La c) es código de B: va como sugerencia en la sección 17 |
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

**Qué muestra `/v3/api-docs`**, deducido del código (se confirma a mano en el paso 4):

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
