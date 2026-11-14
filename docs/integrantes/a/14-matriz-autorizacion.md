# 14 · Matriz de autorización probada (etapa 10)

Autora: Trinidad Sivoff (A) · MR: !75 · Estado: probado (colección completa en verde con el perfil `demo`, el `docker-compose.override.yml` como tercer `-f` y Bruno 4.3.0, el 14/11/2026 a las 15:14 (hora de Argentina): 28 pedidos y 57 tests) · Rama: `test/a-matriz-autorizacion` · Decisiones: no hay una decisión nueva; las de esta tarea son de cómo probar (sección 4). Usa `0011-commons-seguridad.md`, `0014-consulta-y-cancelacion-reservas.md`, `0015-cierre-sesion.md`, `0023-socios-endpoints-publicos.md`, `0024-noches-crear.md` y `0026-noches-inscripciones.md` · Modelo: la colección del proceso D (`docs/pruebas/proceso-d/`, documento 13)

## 1. Objetivo funcional

Mostrar que cada persona hace en el sistema solo lo que el club le permite según su rol, y que nadie opera sin iniciar sesión:

- para cada operación de la matriz de permisos, en cada servicio donde está: alguien con un rol permitido la hace (2xx), alguien con otro rol recibe 403 y un pedido sin token recibe 401;
- un socio no puede consultar, modificar, cancelar ni cerrar la reserva de otro, y nadie puede cancelar la inscripción de otra persona (403);
- un socio no puede hacer las acciones que solo hace el sistema (registrar una inasistencia, sumar horas, registrar el daño de un cierre o avisar que un equipo dejó de estar operativo) llamando directo a un servicio (403);
- en los tres servicios, los 401 y los 403 responden con el ProblemDetail del Anexo A.4, con `codigo` `NO_AUTENTICADO` o `PROHIBIDO`; cada pedido de 401 o 403 de la colección controla el código HTTP y también el `codigo`. Es el criterio V4 d) del cuestionario: un token de `socio.pleno` en `POST /api/equipos` recibe 403 con `codigo` `PROHIBIDO`.

Es la etapa 10 del plan (Seguridad, plan 8.2), que lidero, y la tarea compartida "Matriz de autorización probada fila por fila" (plan, sección 3), que es mía porque soy la dueña de los roles.

La mayor parte ya la prueban los tests de cada dueña. Esta tarea los ordena fila por fila, completa lo que falta y lo muestra con el sistema levantado y tokens reales de Keycloak.

## 2. Relación con el dominio

- **Dominio §9, matriz de permisos:** las 14 filas, con las columnas SOCIO, INSTRUCTOR, COMISION y VISITANTE. Cada fila corresponde a uno o más endpoints (sección 12).
- **Dominio §9, nota de la matriz:** la columna VISITANTE describe a un usuario que solo tiene ese rol. VISITANTE es el rol por defecto del realm: los demás usuarios también lo tienen, y por eso todos se pueden inscribir en una noche (fila 12).
- **Dominio §9, autorización por propiedad (R15):** el rol SOCIO no alcanza para modificar, cancelar o cerrar una reserva: el `sub` del token tiene que ser el del dueño. Lo mismo vale para cancelar una inscripción.
- **Dominio §9, llamadas entre servicios:** las acciones del sistema van por `/internal/**` con el token del cliente de servicio (rol SERVICIO). "Así un socio no puede, por ejemplo, sumarle horas a un equipo llamando a un endpoint directamente."
- **Dominio §9, dónde termina la zona de confianza:** cada servicio exige el JWT aunque el pedido no pase por el Gateway. Por eso los `/internal/**` y los 401 que faltan se prueban directo contra cada servicio (sección 4.3).
- **Plan 2.2:** los roles, VISITANTE por defecto, el mismo ProblemDetail en el 401 y el 403, `/internal/**` sin ruta en el Gateway y las acciones del sistema con `hasRole('SERVICIO')`.
- **Plan 2.8:** los usuarios de prueba.
- **Plan 8.2, etapa 10:** "Un caso por fila de la matriz del dominio v4: rol permitido 2xx, rol no permitido 403, sin token 401; reserva o inscripción ajena 403; token de SOCIO en un endpoint de sistema → 403 (se prueba directo contra 8081–8083 con el `docker-compose.override.yml`, porque el Gateway no enruta `/internal/**`)".
- **Anexo A.1** (sin ruta para `/internal/**`), **A.3** (roles de los endpoints internos), **A.4** (401 `NO_AUTENTICADO` y 403 `PROHIBIDO`) y **A.5** (roles de los endpoints públicos).
- **Decisiones que precisan la matriz:** `0014`, punto 4 (quién ve todas las reservas); `0015`, puntos 5 y 12 (quién cierra y quién indica que el socio no asistió); `0023`, punto 1 (INSTRUCTOR consulta inasistencias y suspensiones). Ver sección 4.6.
- **Qué no se prueba acá:**
  - las reglas de negocio de cada operación (los 400, 404, 409 y 422), que prueban las dueñas;
  - la validación del token en sí (vencido, con firma ajena o con otro emisor), que cubren `SeguridadEnServicioTest` en commons (A) y `GatewayIntegrationTest` (C);
  - el ProblemDetail del 401 que responde el Gateway, porque es del Gateway (C).

## 3. Responsabilidad arquitectónica

- **La matriz es mía:** es la tarea compartida de la sección 3 del plan ("A — es dueña de los roles"), y lidero la etapa 10 (plan 8.2: "A; todas").
- **Los permisos están en el código de cada dueña.** Cada servicio valida el token y controla el rol con `@PreAuthorize` en cada endpoint (dominio §9, "Microservicios"). La propiedad la controla el servicio de cada una: `ReservaService` (D), `CierreSesionService` (B) e `InscripcionService` (A).
- **Las piezas comunes son mías:** el realm (`infra/keycloak/realm-club.json`), el conversor `RolesRealmConverter` y `RespuestasSeguridad`, en `club-commons/seguridad` (documentos 01 y 02). Cada `SeguridadConfig` es de la dueña de su servicio, y el Gateway es de C.
- **Esta tarea no cambia código de producción de nadie.** Hace tres cosas:
  - referencia los tests que ya existen, con su clase y su método, en una tabla fila por fila (sección 13);
  - agrega dos tests a `SocioControllerTest`, que es mío;
  - agrega la colección `docs/pruebas/matriz/` para lo que falta.
- **No me corresponde, y no lo toco:** los tests de B, C y D, las otras colecciones, `docker-compose.yml` y `docker-compose.demo.yml` (B y C) y el README (D). El `docker-compose.override.yml` es local y no se sube.

## 4. Decisiones de diseño

Ninguna cambia el comportamiento del sistema, así que no hay una decisión nueva en `docs/decisiones/`. Son decisiones de cómo probar.

### 4.1 Qué cuenta como "una prueba por fila"

| Tema | Alternativas | Elegida y por qué |
|---|---|---|
| Unidad | Una prueba por fila en total, o una por endpoint | **Una por fila y por servicio.** La etapa 10 pide los tres servicios, y una fila puede tener endpoints en más de uno: la fila 5 está en ms-socios (habilitaciones), en ms-equipamiento (equipos) y en ms-observaciones (catálogo). Además, la sección 12 lista cada endpoint, y la 13 marca qué prueba tiene cada uno |
| Rol del 403 | Cualquiera que no esté permitido | **Un rol que en esa fila tiene "No".** "Solo los propios" no es un "No": se prueba con la reserva o la inscripción ajena (sección 4.5) |
| Fila 11 | — | **Solo 2xx y 401.** Los cuatro roles consultan las noches: no hay un rol no permitido |
| Fila 12 | — | **Con tokens reales, el 403 no se puede mostrar con una persona,** porque todas tienen VISITANTE. El único token sin VISITANTE es el de `club-servicio` (sección 4.4). El 403 lo prueba `InscripcionControllerTest` con SOCIO, INSTRUCTOR, COMISION y SERVICIO, cada uno solo |

### 4.2 Tests existentes, tests nuevos o pedidos de Bruno

| Caso | Alternativas | Elegida y por qué |
|---|---|---|
| Lo que ya prueban los tests de cada dueña | Repetirlo en la colección | **Se referencia** con su clase y su método en la tabla de la sección 13. No se duplica |
| Los 401 de `PATCH /api/socios/{id}/cuota` y `PATCH /api/socios/{id}/categoria` | Un pedido de Bruno | **Dos tests en `SocioControllerTest`,** que es mío: corren con `mvnw test`, como los demás 401 de ms-socios |
| Lo que falta en los tests de B (ms-equipamiento) y de C (catálogo) | 1. Agregar tests a sus clases. 2. Una clase nueva mía en sus proyectos | **Pedidos de Bruno en `docs/pruebas/matriz/`.** La opción 1 cambia archivos ajenos, y B y C pasarían a ser revisoras. La opción 2 no lo evita: la clase quedaría en el proyecto de B o en un paquete de C (plan 2.6), y repetiría los mocks de sus servicios, así que un cambio de firma de ellas rompería un test que no es suyo. Los 401 que faltan salen todos de la misma regla de cada `SeguridadConfig` (`anyRequest().authenticated()`), que ya tiene un `@WebMvcTest` en cada servicio: lo que falta es la evidencia por fila, y la da la colección |
| Lo que la etapa 10 pide con el sistema levantado | — | **Pedidos de Bruno:** el socio en los endpoints de sistema y el V4 d) con un token real de `socio.pleno`. Un `@WebMvcTest` pone el rol a mano: no pasa por Keycloak ni por el conversor |

- **Lo que se acepta:** la colección no corre con `mvnw test` ni en CI. Hay que levantar el sistema con el override y correrla a mano.
- **Columna "E2E existente":** la tabla de la sección 13 también referencia los pedidos de las otras colecciones que ya recorren cada operación con tokens reales. Solo entran los que controlan el código HTTP en su test. No se agregan pedidos a esas colecciones.

### 4.3 Los endpoints internos, directo contra cada servicio

- **El Gateway no enruta `/internal/**`:** con cualquier token responde 404 (Anexo A.1). Por el Gateway, un socio nunca llega al `@PreAuthorize` del endpoint.
- **Por eso se llaman directo** a `localhost:8081`, `8082` y `8083`, con los puertos que publica el `docker-compose.override.yml` del README. Con el demo, el override no se carga solo: va como tercer `-f`.
- **Los 401 que faltan también van directo.** Por el Gateway, el 401 lo responde el Gateway y el pedido no llega al servicio.
- **Cuerpos válidos.** En los tres servicios el 400 sale antes que el 403: Spring valida el cuerpo (`@Valid`) antes de llamar al método que tiene el `@PreAuthorize` (en ms-socios lo fija `0023-socios-endpoints-publicos.md`, punto 9). Con un cuerpo inválido, el pedido respondería 400 y no probaría el rol.
- **Datos que no cambian nada.** Los pedidos que modifican datos apuntan a algo que no existe (un socio, un equipo, una reserva o un objeto): si la seguridad fallara, no encontrarían a quién aplicarle la acción y no cambiarían datos.
  - **Las excepciones son las tres altas:** `POST /api/equipos` (criterio V4 d), `POST /api/catalogo/objetos` y `POST /api/catalogo/sitios`. No llevan id: si la seguridad fallara, crearían algo, y el pedido daría 201 en lugar de 403 (sección 9).
  - Los `GET` no cambian datos.

### 4.4 Usuarios

| Usuario | Roles del token | Para qué |
|---|---|---|
| `socio.pleno` | SOCIO y VISITANTE | Auth de la colección: el V4 d), el catálogo, los daños de un equipo y los endpoints de sistema |
| `visitante` | Solo VISITANTE | El "usuario que solo tiene ese rol" de la nota del dominio: los 403 del catálogo |
| Sin token | — | Los 401 |

- **Todos con contraseña `club123`** y el token por PKCE contra `club-web`, como en las demás colecciones. La carpeta de otro usuario empieza con un ping que controla el `sub` (documento 13, sección 4.4).
- **`club-servicio` no se usa.** Su service account tiene solo SERVICIO, sin los roles por defecto, y es el único token sin VISITANTE. Sus 2xx en los endpoints internos ya los prueban las dueñas, y para pedirlo la colección necesitaría el secreto del `.env`.

### 4.5 Reserva e inscripción ajenas

- **Se referencian, no se repiten en la colección.** Están probadas en dos niveles:
  - el controller, con el servicio mockeado: la `ProhibidoException` sale como 403 `PROHIBIDO`;
  - el servicio: la comparación real del `sub` del token con el dueño.
- **El orden de los controles no es el mismo en todos lados, y es a propósito:**
  - en reservas e inscripciones, primero el 404 y después el 403, porque para saber de quién es hay que encontrarla (`0014-consulta-y-cancelacion-reservas.md`, punto 9; `0026-noches-inscripciones.md`, punto 5);
  - en ms-socios, el 403 de un socio que pide otro `{id}` sale antes que el 404, exista o no, porque el `@PreAuthorize` compara el `{id}` de la ruta con el `sub` sin leer la base (`0023-socios-endpoints-publicos.md`, punto 9).

### 4.6 Lo que a primera vista no coincide con la matriz

El código coincide con la matriz en las 14 filas. Estos cuatro casos parecen diferencias, pero los define el plan o una decisión aceptada. Ninguno necesita una decisión nueva.

| | Fila | Qué dice la matriz | Qué hace el sistema | Dónde se define | Test |
|---|---|---|---|---|---|
| a | 7 | SOCIO consulta socios: "Solo los propios" | Los propios, con `GET /api/socios/yo`. `GET /api/socios/{id}` con su propio id responde 403 | `0023-socios-endpoints-publicos.md`, punto 1; Anexo A.5 (`GET /api/socios/{id}`: COMISION, INSTRUCTOR) | `SocioControllerTest.yoConSocioResponde200ConElSocioDeSuToken` y `obtenerConSocioAunqueSeaElPropioResponde403` |
| b | 3 | SOCIO cierra la sesión "Sí, en su reserva (asistencia, horas y daños)" | El dueño cierra, pero solo un instructor indica que el socio no asistió: el dueño con `asistio: false` recibe 403 | `0015-cierre-sesion.md`, punto 5 (control 5) | `CierreSesionServiceTest.elSocioDuenioConAsistioFalseRecibe403` |
| c | 1, 2 y 3 | Una columna por rol | Quien tiene SOCIO y además INSTRUCTOR o COMISION ve todas las reservas; con SOCIO e INSTRUCTOR cierra cualquiera, como instructor. En el realm no hay usuarios así: solo aparece en los tests | `0014-consulta-y-cancelacion-reservas.md`, punto 4; `0015-cierre-sesion.md`, punto 12 | `ReservaControllerTest.conInstructorOComisionListaViendoTodas` y `conInstructorOComisionConsultaViendoTodas`; `CierreControllerTest.elServicioRecibeElSubDelTokenYSiEsInstructor` |
| d | 9 | VISITANTE no consulta equipos | `GET /internal/equipos/{id}` y `GET /internal/equipos` aceptan cualquier rol, también un token con solo VISITANTE | Anexo A.3 ("Token de usuaria o de servicio, cualquier rol"). El Gateway no enruta `/internal/**` (A.1): no es una operación de la API pública, y solo llega quien está en la red interna o tiene el override | `EndpointsInternosTest.obtenerRespondeElEquipoDTODeA3ConElTokenDeLaUsuariaODeServicio`, con `Tokens.visitante()` |

Tampoco son diferencias:

- **Fila 10, "asignar equipos":** no hay un endpoint aparte. Los equipos se asignan al crear la noche, y la noche no se modifica (plan, sección 3; `0024-noches-crear.md`).
- **El token SERVICIO** pasa en los endpoints que piden solo `isAuthenticated()`, como `GET /api/noches`. La matriz no tiene columna SERVICIO: las llamadas entre servicios usan ese rol (nota del dominio §9).

## 5. Estructura de archivos

Todo es nuevo, salvo `SocioControllerTest`, que suma dos tests.

| Archivo o carpeta | Pedidos | Qué tiene |
|---|---|---|
| `docs/pruebas/matriz/opencollection.yml` | — | Auth de la colección (`socio.pleno`, `tokenConfig.id: socio`) y los Docs: el stack, los usuarios por carpeta, cómo cambiar de usuario y el orden |
| `docs/pruebas/matriz/environments/demo.yml` | — | El Gateway, los tres servicios directo (`sociosDirecto`, `equipamientoDirecto`, `observacionesDirecto`) y los `sub` de `socio.pleno`, `socio.inicial` y `visitante` |
| `docs/pruebas/matriz/.gitignore` | — | Deja afuera `.env*`, `node_modules` y los archivos del sistema |
| `docs/pruebas/matriz/00-preparacion/` | 5 | El ping por el Gateway, `/internal/**` por el Gateway (404) y los tres pings directo sin token (401) |
| `docs/pruebas/matriz/01-socio-pleno/` | 14 | El V4 d), el catálogo, los daños de un equipo y los `/internal/**` de los tres servicios, con `socio.pleno` |
| `docs/pruebas/matriz/02-visitante/` | 3 | El ping que controla el `sub` y los dos 403 del catálogo, con `visitante` |
| `docs/pruebas/matriz/03-sin-token/` | 6 | Los 401 directo contra ms-equipamiento y ms-observaciones, uno por fila y por servicio |
| `ms-socios/src/test/java/.../socio/SocioControllerTest.java` | — | Dos tests nuevos: el 401 de los PATCH de cuota y de categoría |
| `docs/integrantes/a/14-matriz-autorizacion.md` | — | Este documento |

**Commits de la tarea,** de `git log` desde `develop` (`419aebf`):

| # | Commit | Mensaje | Qué deja |
|---|---|---|---|
| 1 | `8f47ba7` | `docs(keycloak): documento 14 con objetivo, dominio, arquitectura y decisiones` | Las secciones 1 a 4 de este documento |
| 2 | `f816365` | `test(socios): 401 sin token al cambiar la cuota y la categoría` | Los dos tests de `SocioControllerTest` |
| 3 | `5c8c80b` | `test(keycloak): estructura de la colección de la matriz y su preparación` | `opencollection.yml`, el entorno, el `.gitignore`, las carpetas y `00-preparacion` |
| 4 | `e78d8d2` | `test(keycloak): socio en los internos de sistema y en el alta de equipos` | `01-socio-pleno`: el V4 d) (01) y los internos (10 a 17); `socioInicialSub` en el entorno |
| 5 | `e6b973f` | `test(keycloak): catálogo con socio y con visitante` | `01-socio-pleno` 02 a 05 y `02-visitante` |
| 6 | `67bbfaf` | `test(keycloak): 401 directo en ms-equipamiento y ms-observaciones` | `03-sin-token` |
| 7 | `a2b1bdf` | `test(keycloak): socio en los daños de un equipo` | `01-socio-pleno/06`: el 403 con `codigo` de la fila 8 |
| 8 | Este commit | `docs(keycloak): documento 14 con pruebas, mutaciones y pendientes` | Las secciones 5 a 17 y el número de MR (!75) |

Entre los commits 1 y 2 está el merge de `develop` (`1e677c9`), que no cambia archivos de esta tarea.

## 6. Explicación del código

**Los dos tests nuevos** usan las ayudas que ya tenía `SocioControllerTest`:

```java
@Test
void cambiarCuotaSinTokenResponde401() throws Exception {
    esperar401(mvc.perform(cuota(PLENO, "{ \"cuotaAlDia\": true }")), "/api/socios/" + PLENO + "/cuota");
    verifyNoInteractions(servicio);
}
```

- **El cuerpo es válido:** así el pedido no puede fallar por el 400. El 401 sale antes que el 400 (sección 4.3), pero con un cuerpo válido el único motivo de rechazo es la falta de token.
- **`esperar401`** llama a `esperarError` con 401, `no-autenticado`, `No autenticado` y `NO_AUTENTICADO`, y además controla el encabezado `WWW-Authenticate: Bearer`. `esperarError` mira el status, el tipo de contenido `application/problem+json` y las partes del ProblemDetail que son contrato (Anexo A.4): `status`, `type`, `title`, `codigo` e `instance`.
- **`verifyNoInteractions(servicio)`** comprueba que el pedido no llegó al servicio: no basta con que responda 401, tampoco se tiene que ejecutar nada.
- `cambiarCategoriaSinTokenResponde401` es igual, con `{ "categoria": "PLENO" }`.

**Cada pedido de la colección** tiene dos tests: el status y, en los 401 y 403, el `codigo`. Por ejemplo, `01-socio-pleno/05-alta-sitio.yml`:

```js
test("403 Forbidden", () => expect(res.getStatus(),
    "Si es 201, la seguridad falló y se creó un sitio: la API no tiene una ruta para borrarlo, hace falta down -v")
    .to.equal(403));
test("codigo PROHIBIDO", () => expect(res.getBody().codigo).to.equal("PROHIBIDO"));
```

- **Las altas llevan un mensaje en el test del status** (01, 03 y 05): si dan 201, dicen qué quedó creado y que hace falta `down -v`, porque equipos y objetos no se borran (Anexo A.5), y el Anexo A.5 no tiene una ruta para borrar sitios.
- **Los 200** controlan además un dato de la respuesta: `id` 2 y `nombre` Marte en el objeto, `id` 3 en el equipo, `socioId` igual a `socioPlenoSub` en la elegibilidad y una lista en `GET /internal/equipos`.
- **Los pings** (`00-preparacion/01` y `02-visitante/01`) controlan el 200, el servicio que respondió y que el `usuario` del ping sea el `sub` del usuario de la carpeta.

**La Auth, en tres niveles:**

- **La colección** pide el token de `socio.pleno` con OAuth 2.0 y PKCE contra `club-web`. La URL de autorización lleva `prompt=login&login_hint=socio.pleno`, y el token se guarda como `tokenConfig.id: socio`.
- **`02-visitante/folder.yml`** tiene su propia Auth, igual pero con `login_hint=visitante` y `tokenConfig.id: visitante`: cada usuario tiene su token guardado aparte.
- **Los pedidos con token** llevan `auth: inherit`. **Los pedidos sin token** no llevan la clave `auth`: en Bruno 4.3 salen sin el encabezado `Authorization`, aunque su carpeta herede la Auth.

**El entorno** (`environments/demo.yml`) tiene el Gateway, los tres servicios directo y tres `sub`: `socioPlenoSub` (el usuario de la colección), `socioInicialSub` (el otro socio, para la elegibilidad ajena) y `visitanteSub` (para el ping de `02-visitante`).

## 7. Flujo de ejecución

**Arranque**, desde la raíz del repositorio. Con `-f` explícitos, el override no se carga solo: va como tercer `-f` (sección 4.3).

```bash
./scripts/build-all.sh
docker compose -f docker-compose.yml -f docker-compose.demo.yml -f docker-compose.override.yml up --build -d
docker compose -f docker-compose.yml -f docker-compose.demo.yml -f docker-compose.override.yml ps
```

Hay que esperar todos los contenedores `(healthy)`. Ningún pedido depende del reloj del demo ni de WireMock. En Bruno se abre `docs/pruebas/matriz/`, se elige el entorno `demo` y se corre con el Runner, carpeta por carpeta:

| # | Carpeta | Usuario | Contra qué |
|---|---|---|---|
| 1 | `00-preparacion` | `socio.pleno` y sin token | El Gateway y los tres servicios directo |
| 2 | `01-socio-pleno` | `socio.pleno` | El Gateway (01 a 06) y los servicios directo (10 a 17) |
| 3 | `02-visitante` | `visitante` | El Gateway |
| 4 | `03-sin-token` | Sin token | ms-equipamiento y ms-observaciones directo |

En `02-visitante`, Keycloak muestra el formulario por `prompt=login`. Si hay una sesión abierta de `socio.pleno`, se toca ↻ ("Restart login") y se entra como `visitante`. El ping de la carpeta lo controla.

```mermaid
flowchart LR
  B["Bruno"] -->|"/api/** con token"| G["Gateway :8080"]
  B -->|"/internal/** con token"| G
  G -->|"404, sin ruta"| B
  G --> S["ms-socios"]
  G --> E["ms-equipamiento"]
  G --> O["ms-observaciones"]
  B -->|"/internal/** con socio.pleno<br/>y los 401 sin token"| S2["ms-socios :8081"]
  B --> E2["ms-equipamiento :8082"]
  B --> O2["ms-observaciones :8083"]
```

**El orden de los controles en cada servicio,** que define qué responde cada pedido:

```mermaid
sequenceDiagram
  participant C as Pedido
  participant F as Filtro de seguridad
  participant V as Validación (@Valid)
  participant P as @PreAuthorize
  participant S as Servicio
  C->>F: sin token
  F-->>C: 401 NO_AUTENTICADO
  C->>F: con token
  F->>V: cuerpo y parámetros
  V-->>C: 400 VALIDACION si no son válidos
  V->>P: rol del token
  P-->>C: 403 PROHIBIDO si el rol no alcanza
  P->>S: la operación
  S-->>C: 404 si no existe; 403 si es ajena
```

- **El 401 sale del filtro:** `anyRequest().authenticated()` en cada `SeguridadConfig`, antes de que el pedido llegue al controller.
- **El 400 sale antes que el 403** (sección 4.3). Por eso los cuerpos son válidos.
- **El 404 sale después del 403 de rol.** El 403 de una reserva o una inscripción ajena sale en el servicio, después de encontrarla (sección 4.5).

## 8. Interacciones

| Con qué | Para qué | Cómo |
|---|---|---|
| Gateway (`localhost:8080`) | Los endpoints públicos y `/internal/**` por el Gateway | `/api/socios`, `/api/equipos` y `/api/catalogo`; `/internal/**` solo para ver el 404 |
| Keycloak (`localhost:8180`, realm `club`) | Los tokens de `socio.pleno` y de `visitante` | Authorization Code con PKCE contra `club-web`, en el navegador que abre Bruno |
| ms-socios (`localhost:8081`) | El ping sin token, la elegibilidad y la inasistencia | Directo, con el puerto que publica el override |
| ms-equipamiento (`localhost:8082`) | El ping sin token, los internos y los 401 de la fila 4, 5 y 8 | Directo, con el override |
| ms-observaciones (`localhost:8083`) | El ping sin token, el evento de equipo y los 401 del catálogo | Directo, con el override |

- **Ningún pedido llama a otro servicio por detrás:** cada 403 y cada 401 sale antes de llegar al servicio, y los 200 son consultas que se resuelven en el servicio que las recibe. `GET /internal/socios/{sub}/elegibilidad` lee solo la base de ms-socios.
- **`club-servicio` no participa** (sección 4.4).

## 9. Persistencia

La colección no crea tablas, no cambia el esquema y, si cada pedido responde lo esperado, no crea ni cambia datos. Por eso se puede volver a correr sin `down -v`, y la corrida de la sección 13 se hizo sin él.

| Pedido | Si la seguridad fallara | Se deshace por la API |
|---|---|---|
| `01-socio-pleno/01` (V4 d) | Crearía un equipo (201) | No: equipos y objetos no se borran (Anexo A.5). Hace falta `down -v` |
| `01-socio-pleno/03` | Crearía un objeto (201) | No. Hace falta `down -v` |
| `01-socio-pleno/05` | Crearía un sitio (201) | No: el Anexo A.5 no tiene una ruta para borrarlo. Hace falta `down -v` |
| Los que modifican (`01-socio-pleno/04`, `12`, `15`, `16` y `17`; `03-sin-token/01`, `02`, `04` y `05`) | Responderían 404 o no harían nada, sin cambiar datos | No hace falta |
| Los `GET` | Responderían 200 con datos | No cambian nada |

- **Los que modifican apuntan a algo que no existe** (sección 4.3): el equipo y la reserva 999999, el objeto 999999 y el socio `00000000-0000-0000-0000-000000000000`. En las horas y en el daño interno, el control de idempotencia por `reservaId` corre antes de buscar el equipo, y con la reserva 999999 no encuentra nada registrado. En el evento de equipo, el equipo 999999 no está en ninguna reserva ni noche, así que no habría nada que cambiar (lo dicen los Docs de `17`, por lo que hace `ReasignacionServiceImpl`).
- **Los `GET` usan datos que existen** (el objeto 2, Marte; el equipo 3): así un 403 o un 401 no se confunden con un 404.

## 10. Validaciones y reglas

Lo que la colección comprueba con el sistema levantado y tokens reales:

| Regla | Qué se comprueba | Pedido |
|---|---|---|
| Dominio §9, fila 5, y criterio V4 d) | Un socio no da de alta un equipo: 403 `PROHIBIDO` | `01-socio-pleno/01` |
| Dominio §9, fila 5 | Un socio no carga el catálogo: 403 `PROHIBIDO` al crear o modificar un objeto y al crear un sitio | `01-socio-pleno/03`, `04` y `05` |
| Dominio §9, fila 8 | Un socio no consulta los daños de un equipo: 403 `PROHIBIDO` | `01-socio-pleno/06` |
| Dominio §9, fila 9 | Un socio consulta un objeto del catálogo (200); un usuario con solo VISITANTE no consulta objetos ni sitios (403 `PROHIBIDO`) | `01-socio-pleno/02`; `02-visitante/02` y `03` |
| Dominio §9, filas 4, 5, 8 y 9, y zona de confianza | Sin token, cada servicio responde 401 `NO_AUTENTICADO` aunque el pedido no pase por el Gateway | `00-preparacion/03` a `05`; `03-sin-token/01` a `06` |
| Dominio §9, llamadas entre servicios | Un socio no hace las acciones del sistema: 403 `PROHIBIDO` al registrar una inasistencia, sumar horas, registrar el daño de un cierre y avisar que un equipo dejó de estar operativo | `01-socio-pleno/12`, `15`, `16` y `17` |
| Dominio §9, datos propios | Un socio consulta su propia elegibilidad (200) y no la de otro (403 `PROHIBIDO`) | `01-socio-pleno/10` y `11` |
| Anexo A.3 y sección 4.6 d | `GET /internal/equipos/{id}` y `GET /internal/equipos` aceptan cualquier rol: 200 con `socio.pleno` | `01-socio-pleno/13` y `14` |
| Anexo A.1 | El Gateway no enruta `/internal/**`: 404 con un token válido | `00-preparacion/02` |
| Dominio §9, nota de la matriz | El token de `visitante` es el de un usuario con solo ese rol: el ping muestra su `sub` | `02-visitante/01` |

Las demás reglas de la matriz (filas 1 a 3, 6, 7 y 10 a 14, y la propiedad de R15) las prueban los tests de cada dueña y las otras colecciones (sección 13).

## 11. Manejo de errores

**Los errores que la colección provoca a propósito:**

| HTTP y `codigo` | Quién lo responde | Pedidos |
|---|---|---|
| 401 `NO_AUTENTICADO` | El filtro de seguridad de cada servicio, con el entry point de `RespuestasSeguridad` (club-commons, documento 02) | `00-preparacion/03` a `05`; `03-sin-token` |
| 403 `PROHIBIDO` | El `@PreAuthorize` del endpoint: lanza `AccessDeniedException` dentro de la llamada al controller, y la responde `ManejadorGlobalErrores.manejarAccesoDenegado` (club-commons), antes que el `AccessDeniedHandler` de `RespuestasSeguridad` | `01-socio-pleno` (salvo los 200) y `02-visitante/02` y `03` |
| 404 | El Gateway: `/internal/**` no tiene ruta (Anexo A.1) | `00-preparacion/02` |

- **Los dos caminos del 403 dan el mismo ProblemDetail:** `ManejadorGlobalErrores` y `RespuestasSeguridad` arman `PROHIBIDO` con el mismo `detail`, "No tiene permiso para realizar esta operación". Una reserva o una inscripción ajena llega por un tercer camino, la `ProhibidoException` del servicio, con el mismo `codigo` (sección 4.5).
- **El Gateway nunca responde 403.** Solo exige autenticación, y los roles se controlan en los servicios (`docs/errores.md`, fila `PROHIBIDO` del api-gateway, y documento 01 de C). Por eso los 403 de la matriz pasan por el Gateway pero los arma el servicio, y el `codigo` que controla la colección es el de commons.
- **El 401 del Gateway es del Gateway** (sección 2): por eso los 401 de la colección van directo contra cada servicio.

**Lo que dicen las pistas de los tests cuando algo sale mal:**

- **201 en una alta** (01, 03 y 05): la seguridad falló y quedó creado un equipo, un objeto o un sitio. Hace falta `down -v`.
- **El `sub` de un ping no coincide:** el token de esa carpeta es de otro usuario. Se borra el token en la Auth de la carpeta (o de la colección) y se pide de nuevo con ↻ (Docs de la colección).
- **Un pedido directo que no conecta:** el stack se levantó sin el override, y los puertos 8081 a 8083 no están publicados. Lo dicen los Docs de `00-preparacion/03` a `05`.

## 12. Seguridad

**Los endpoints de cada fila de la matriz,** con los roles del Anexo A.5. La sección 13 marca qué prueba tiene cada uno.

| Fila (dominio §9) | Servicio (dueña) | Método y ruta | Roles |
|---|---|---|---|
| 1 Reservar, modificar y cancelar | ms-observaciones (D) | `POST /api/reservas`; `PUT /api/reservas/{id}` y `POST /api/reservas/{id}/cancelacion` | SOCIO; SOCIO dueño |
| 2 Consultar reservas | ms-observaciones (D) | `GET /api/reservas`, `GET /api/reservas/{id}` | SOCIO las propias; INSTRUCTOR y COMISION todas |
| 3 Cerrar sesión | ms-observaciones (B) | `POST /api/reservas/{id}/cierre` | SOCIO dueño, INSTRUCTOR |
| 4 Reportar daños fuera de una sesión | ms-equipamiento (B) | `POST /api/equipos/{id}/danios` | INSTRUCTOR |
| 5 Otorgar habilitaciones | ms-socios (A) | `POST /api/habilitaciones` | INSTRUCTOR |
| 5 Gestionar equipos | ms-equipamiento (B) | `POST /api/equipos`, `PUT /api/equipos/{id}`, `POST /api/equipos/{id}/mantenimiento/inicio`, `…/mantenimiento/fin`, `…/reparacion` | INSTRUCTOR |
| 5 Cargar el catálogo | ms-observaciones (C) | `POST /api/catalogo/objetos`, `PUT /api/catalogo/objetos/{id}`, `POST /api/catalogo/sitios` | INSTRUCTOR |
| 6 Gestionar socios, cuotas, categorías y sanciones | ms-socios (A) | `POST /api/socios`, `PUT /api/socios/{id}`, `PATCH /api/socios/{id}/cuota`, `PATCH /api/socios/{id}/categoria`, `POST /api/socios/{id}/suspensiones`, `DELETE /api/socios/{id}/suspensiones/{sid}` | COMISION |
| 7 Consultar socios, habilitaciones, inasistencias y suspensiones | ms-socios (A) | `GET /api/socios`, `GET /api/socios/{id}`; `GET /api/socios/yo`; `GET /api/socios/{id}/inasistencias`, `…/suspensiones`, `…/habilitaciones` | COMISION, INSTRUCTOR; SOCIO; INSTRUCTOR, COMISION o SOCIO si es él (sección 4.6 a) |
| 8 Consultar los daños de un equipo | ms-equipamiento (B) | `GET /api/equipos/{id}/danios` | INSTRUCTOR, COMISION |
| 9 Consultar equipos | ms-equipamiento (B) | `GET /api/equipos`, `GET /api/equipos/{id}` | SOCIO, INSTRUCTOR, COMISION |
| 9 Consultar el catálogo | ms-observaciones (C) | `GET /api/catalogo/objetos`, `GET /api/catalogo/objetos/{id}`, `GET /api/catalogo/sitios` | SOCIO, INSTRUCTOR, COMISION |
| 10 Crear noches y asignar equipos | ms-observaciones (A) | `POST /api/noches` | INSTRUCTOR |
| 11 Consultar noches | ms-observaciones (A) | `GET /api/noches`, `GET /api/noches/{id}` | Autenticado, cualquier rol |
| 12 Inscribirse y cancelar la inscripción | ms-observaciones (A) | `POST /api/noches/{id}/inscripciones`, `POST /api/noches/{id}/inscripciones/{iid}/cancelacion`, `GET /api/noches/inscripciones/mias` | VISITANTE (la propia) |
| 13 Pasar una noche a CHARLA a mano | ms-observaciones (A) | `POST /api/noches/{id}/charla` | INSTRUCTOR |
| 14 Consultar los inscriptos | ms-observaciones (A) | `GET /api/noches/{id}/inscripciones` | INSTRUCTOR, COMISION |

**Los endpoints de sistema** (Anexo A.3) no son filas de la matriz: el Gateway no los enruta (A.1).

| Método y ruta | Servicio (dueña) | Roles |
|---|---|---|
| `GET /internal/socios/{sub}/elegibilidad` | ms-socios (A) | Usuaria o servicio: SERVICIO, INSTRUCTOR, COMISION, o el socio sobre sí mismo |
| `POST /internal/socios/{sub}/inasistencias` | ms-socios (A) | SERVICIO |
| `GET /internal/equipos/{id}`, `GET /internal/equipos` | ms-equipamiento (B) | Usuaria o servicio, cualquier rol (sección 4.6 d) |
| `POST /internal/equipos/{id}/horas`, `POST /internal/equipos/{id}/danios` | ms-equipamiento (B) | SERVICIO |
| `POST /internal/eventos/equipos-no-operativos` | ms-observaciones (B) | SERVICIO |

Los tres pings (`GET /api/socios/ping`, `/api/equipos/ping` y `/api/reservas/ping`) aceptan cualquier rol autenticado.

**Los usuarios del realm** (`infra/keycloak/realm-club.json`). El rol por defecto, `default-roles-club`, incluye VISITANTE, y ningún usuario está en un grupo:

| Usuario | Roles del realm | ¿Tiene VISITANTE? |
|---|---|---|
| `comision` | COMISION y `default-roles-club` | Sí |
| `instructor`, `instructor2` | INSTRUCTOR y `default-roles-club` | Sí |
| `socio.inactivo`, `socio.inicial`, `socio.investigador`, `socio.moroso`, `socio.pleno`, `socio.suspendido` | SOCIO y `default-roles-club` | Sí |
| `visitante` | `default-roles-club` | Sí, y solo ese |
| `service-account-club-servicio` | SERVICIO | No |

- **Nadie tiene SOCIO junto con INSTRUCTOR o COMISION.** Quien tuviera SOCIO y además INSTRUCTOR o COMISION vería todas las reservas, y con SOCIO e INSTRUCTOR cerraría cualquiera (`0014-consulta-y-cancelacion-reservas.md`, punto 4; `0015-cierre-sesion.md`, punto 12). En el realm no hay usuarios así: solo aparece en los tests de las filas 2 y 3 (sección 13).
- **Tokens reales:** Authorization Code con PKCE contra `club-web` (plan 2.1). La colección no guarda secretos: las contraseñas son las de prueba del plan 2.8.
- **La persona sale siempre del token.** En la elegibilidad, el `@PreAuthorize` compara el `{sub}` de la ruta con el `sub` del token (`#sub == authentication.name`, en `ElegibilidadInternoController`); por eso `11` da 403 con `socioInicialSub`.
- **Tres capas para las acciones del sistema** (plan 9.2, "¿Qué impide que un socio sume horas a un equipo?"): el servicio no publica su puerto (salvo con el override local), el Gateway no enruta `/internal/**` y el endpoint exige SERVICIO. La colección prueba la segunda (`00-preparacion/02`) y la tercera (`01-socio-pleno/12`, `15`, `16` y `17`). La primera se saltea a propósito con el override, que es justo el caso de "alguien que llega a la red interna" del dominio §9.

## 13. Pruebas

**La corrida.** La colección entera, con el Runner de Bruno 4.3.0, el 14/11/2026 a las 15:14 (hora de Argentina). El stack era el del perfil `demo` con el `docker-compose.override.yml` como tercer `-f`, levantado con `up --build` en la misma sesión, sin `down -v` antes. Resultado: 28 pedidos, 28 pasados, 0 fallidos y 0 omitidos; 57 tests, todos en verde.

Antes del pedido `01-socio-pleno/06`, el 14/11/2026 alrededor de las 14:50 (hora de Argentina), hubo una corrida de 27 pedidos y 55 tests, también en verde. La que vale es la de 28 y 57, con la colección completa.

| Carpeta | Pedidos | Tests | Resultado |
|---|---|---|---|
| `00-preparacion` | 5 | 10 (3 del ping, 1 del 404 y 2 en cada 401) | Todo en verde |
| `01-socio-pleno` | 14 | 28 (2 en cada pedido) | Todo en verde |
| `02-visitante` | 3 | 7 (3 del ping y 2 en cada 403) | Todo en verde |
| `03-sin-token` | 6 | 12 (2 en cada pedido) | Todo en verde |
| **Total** | **28** | **57** | **Todo en verde** |

**Los dos tests nuevos** corren con `(cd ms-socios && ./mvnw clean test -Dtest=SocioControllerTest)`: 61 tests, 0 fallas y 0 errores.

### La matriz fila por fila

Todos los tests están en `src/test/java` del servicio de la fila. **En negrita**, los tests nuevos de esta tarea. "Matriz" son los pedidos de `docs/pruebas/matriz/`. Entre paréntesis, los roles que prueba el test. La columna "E2E existente" tiene solo pedidos de las otras colecciones que controlan el código HTTP en su test.

| Fila (dominio §9) | Servicio (dueña) | 2xx | 403 | 401 | E2E existente | Matriz |
|---|---|---|---|---|---|---|
| 1 Reservar, modificar y cancelar | ms-observaciones (D) | `ReservaControllerTest`: `crearResponde201ConLocationYElJsonDeA5`, `modificarResponde200ConElIdDeLaRutaYElSocioDelToken`, `cancelarResponde200ConLaReservaCancelada` | `ReservaControllerTest`: `conOtroRolCrearEs403` y `conOtroRolModificarEs403` (INSTRUCTOR, COMISION, VISITANTE), `conOtroRolCancelarEs403` (también SERVICIO). Ajena: `unaReservaAjenaEs403` y `cancelarUnaAjenaEs403`; `ReservaServiceModificarTest.siEsAjenaEs403YQuedaIgual`; `ReservaServiceCancelarTest.siEsAjenaEs403SinRegistrarNadaYQuedaIgual` | `ReservaControllerTest`: `sinTokenCrearEs401`, `sinTokenModificarEs401`, `sinTokenCancelarEs401` | `proceso-a/01-hito-1/01-confirmada.yml` (201); `proceso-d/01-recorrido/23-socio-pleno-libre/03-cancelar.yml` (200) | — |
| 2 Consultar reservas | ms-observaciones (D) | `ReservaControllerTest`: `unSocioListaConElSubDelTokenYSinVerTodas`, `unSocioConsultaSinVerTodas`, `conInstructorOComisionListaViendoTodas` y `conInstructorOComisionConsultaViendoTodas` (también con SOCIO + INSTRUCTOR y SOCIO + COMISION: sección 4.6 c) | `conOtroRolListarEs403` y `conOtroRolConsultarEs403` (VISITANTE, SERVICIO). Ajena: `consultarUnaAjenaEs403`; `ReservaServiceConsultarTest.siEsAjenaEs403` | `sinTokenListarEs401`, `sinTokenConsultarEs401` | `proceso-b/01-hito-3a/01-condicional-a-confirmada/02-confirmada.yml` (200); `proceso-d/03-limpieza/04-socio-pleno/02-reservas-activas.yml` (200) | — |
| 3 Cerrar sesión | ms-observaciones (B) | `CierreControllerTest`: `responde200ConLaReservaCerrada`, `elServicioRecibeElSubDelTokenYSiEsInstructor` (también con SOCIO + INSTRUCTOR: sección 4.6 c); `CierreSesionServiceTest`: `elSocioDuenioLaCierra`, `unInstructorCierraUnaReservaAjena` | `CierreControllerTest.conOtroRolEs403` (COMISION, VISITANTE). Ajena: `CierreControllerTest.unaReservaAjenaEs403`; `CierreSesionServiceTest.unSocioAjenoRecibe403`. Con `asistio: false`: `elSocioDuenioConAsistioFalseRecibe403` (sección 4.6 b) | `CierreControllerTest.sinTokenEs401` | `proceso-c/04-cierre/02-pleno/03-cierre-normal.yml` (200, socio dueño); `proceso-c/04-cierre/03-instructor/02-r2-cierre-sin-asistencia.yml` (200, instructor) | — |
| 4 Reportar daños fuera de una sesión | ms-equipamiento (B) | `DanioControllerTest.elInstructorReportaYElDanioQuedaASuNombre` | `DanioControllerTest.reportarDaniosFueraDeUnaSesionEsSoloDelInstructor` (SOCIO, COMISION, VISITANTE) | — | `proceso-c/01-reasignacion/01-v5-danio-directo/03-danio-directo.yml` (201); `proceso-d/01-recorrido/13-danio-dobson-b.yml` (201) | `03-sin-token/02` (401) |
| 5 Otorgar habilitaciones | ms-socios (A) | `HabilitacionControllerTest.otorgarConInstructorResponde201SinLocation` | `otorgarConOtroRolQueNoEsInstructorResponde403` (COMISION, SOCIO, VISITANTE, SERVICIO) | `otorgarSinTokenYConCuerpoInvalidoResponde401` | `socios-publicos/02-instructor/02-otorgar-basica.yml` (201) | — |
| 5 Gestionar equipos | ms-equipamiento (B) | `EquipoControllerTest`: `elInstructorDaDeAltaYRecibeLaUbicacion`, `elInstructorModificaYCambiaElEstadoAMano` | `EquipoControllerTest.gestionarEquiposEsSoloDelInstructor` (SOCIO, COMISION, VISITANTE, en las cinco rutas) | — | `proceso-c/01-reasignacion/01-v5-danio-directo/06-reparar-dobson-a.yml` (200) | `01-socio-pleno/01` (V4 d, 403); `03-sin-token/01` (401) |
| 5 Cargar el catálogo | ms-observaciones (C) | `CatalogoControllerTest.soloElInstructorPuedeCrearOModificar` | El mismo test (SOCIO, COMISION, VISITANTE). Solo mira el status | — | — | `01-socio-pleno/03`, `04` y `05` (403 con `codigo`); `03-sin-token/05` (401) |
| 6 Gestionar socios, cuotas, categorías y sanciones | ms-socios (A) | `SocioControllerTest`: `altaConComisionResponde201ConLocationRelativo`, `modificarConComisionResponde200`, `cambiarCuotaConComisionResponde200`, `cambiarCategoriaConComisionResponde200`; `SuspensionControllerTest`: `suspenderConComisionResponde201SinLocation`, `levantarConComisionResponde204SinCuerpo` | `SocioControllerTest`: `altaConOtroRolQueNoEsComisionResponde403` (INSTRUCTOR, SOCIO, VISITANTE, SERVICIO), `modificarConInstructorResponde403`, `cambiarCuotaConSocioResponde403`, `cambiarCategoriaConInstructorResponde403`; `SuspensionControllerTest`: `suspenderConOtroRolQueNoEsComisionResponde403`, `levantarConOtroRolQueNoEsComisionResponde403` (INSTRUCTOR, SOCIO, VISITANTE, SERVICIO) | `SocioControllerTest`: `altaSinTokenYConCuerpoInvalidoResponde401`, `modificarSinTokenResponde401`, **`cambiarCuotaSinTokenResponde401`**, **`cambiarCategoriaSinTokenResponde401`**; `SuspensionControllerTest`: `suspenderSinTokenYConCuerpoInvalidoResponde401`, `levantarSinTokenResponde401` | `socios-publicos/01-comision/02-alta.yml` (201), `05-suspender.yml` (201), `07-levantar.yml` (204) | — |
| 7 Consultar socios, habilitaciones, inasistencias y suspensiones | ms-socios (A) | `SocioControllerTest`: `listarConComisionResponde200ConTodos`, `listarConInstructorResponde200`, `obtenerConComisionResponde200`, `obtenerConInstructorResponde200`, `yoConSocioResponde200ConElSocioDeSuToken`. En `HabilitacionControllerTest`, `InasistenciaControllerTest` y `SuspensionControllerTest`: `conComisionResponde200ConLaLista`, `conInstructorResponde200`, `conSocioSobreSiMismoResponde200` | `SocioControllerTest`: `listarConSocioResponde403`, `listarConVisitanteResponde403`, `obtenerConVisitanteResponde403`, `obtenerConSocioAunqueSeaElPropioResponde403` (sección 4.6 a). En las tres clases: `conVisitanteResponde403` y `conServicioResponde403`. De otro socio: `conSocioSobreOtroSocioResponde403` y `conSocioSobreUnIdQueNoEsSocioResponde403YNo404` | `SocioControllerTest`: `listarSinTokenResponde401`, `obtenerSinTokenResponde401`, `yoSinTokenResponde401`. En las tres clases: `sinTokenResponde401` | `socios-publicos/03-socio/02-yo.yml`, `03-mis-inasistencias.yml`, `04-mis-suspensiones.yml`, `05-mis-habilitaciones.yml`, `01-comision/04-socio-no-se-piso.yml` y `02-instructor/04-habilitaciones.yml` (200). 403: `socios-publicos/03-socio/06-inasistencias-de-otro.yml` y `07-mi-socio-por-id.yml` | — |
| 8 Consultar los daños de un equipo | ms-equipamiento (B) | `DanioControllerTest.consultarDaniosLoPuedenInstructorYComision` | `DanioControllerTest.unSocioNoConsultaDanios`. Solo mira el status | — | — | `01-socio-pleno/06` (403 con `codigo`); `03-sin-token/03` (401) |
| 9 Consultar equipos | ms-equipamiento (B) | `EquipoControllerTest.consultarLoPuedenSocioInstructorYComision` | `unVisitanteNoConsultaEquipos` | `EquipoControllerTest.sinTokenEs401` | `proceso-a/00-preparacion/03-equipos.yml` (200); `proceso-c/01-reasignacion/02-noche-ocupa-equivalente/05-dobson-b-operativo.yml` (200). 401 del Gateway: `proceso-c/00-preparacion/03-sin-token.yml` | — |
| 9 Consultar el catálogo | ms-observaciones (C) | `CatalogoControllerTest.losTresRolesConsultanYElVisitanteNo` (objetos y sitios) | El mismo test (VISITANTE, en objetos) | El mismo test (`GET /api/catalogo/objetos`). Solo mira el status | `proceso-a/00-preparacion/02-catalogo.yml` (200) | `01-socio-pleno/02` (200); `02-visitante/02` y `03` (403); `03-sin-token/06` (401) |
| 10 Crear noches y asignar equipos | ms-observaciones (A) | `NocheControllerTest.crearResponde201ConLocationYElJsonDelAnexoA5` | `conOtroRolCrearEs403` (SOCIO, COMISION, VISITANTE) | `sinTokenCrearEs401` | `proceso-d/01-recorrido/01-crear-noche-clima.yml` y `02-crear-noche-v8.yml` (201) | — |
| 11 Consultar noches | ms-observaciones (A) | `NocheControllerTest`: `cualquierRolPuedeListar` y `cualquierRolPuedeConsultar` (los cinco roles) | No aplica (sección 4.1) | `sinTokenListarEs401`, `sinTokenConsultarEs401` | `proceso-d/00-preparacion/03-franjas-libres.yml` y `01-recorrido/09-consultar-noche.yml` (200) | — |
| 12 Inscribirse y cancelar la inscripción | ms-observaciones (A) | `InscripcionControllerTest`: `inscribirResponde201SinLocationYConElJsonDelAnexoA5`, `unSocioConElRolVisitanteSeInscribe`, `cancelarResponde200ConElDTO`, `unSocioConElRolVisitanteCancela`, `misInscripcionesResponden200ConLasDelToken` | `sinElRolVisitanteInscribirEs403`, `sinElRolVisitanteCancelarEs403`, `sinElRolVisitanteMisInscripcionesSon403` (SOCIO, INSTRUCTOR, COMISION y SERVICIO, cada uno solo; sección 4.1). Ajena: `cancelarUnaAjenaEs403`; `InscripcionServiceCancelarTest.cancelarUnaAjenaEs403YNoCambiaNada` | `sinTokenInscribirEs401`, `sinTokenCancelarEs401`, `sinTokenMisInscripcionesSon401` | `proceso-d/01-recorrido/04-visitante/02-inscribirse.yml` y `05-socio-pleno/02-inscribirse.yml` (201); `10-socio-pleno-cancela/02-cancelar.yml` (200) | — |
| 13 Pasar una noche a CHARLA a mano | ms-observaciones (A) | `NocheControllerTest.charlaResponde200ConElDTO` | `conOtroRolCharlaEs403` (SOCIO, COMISION, VISITANTE) | `sinTokenCharlaEs401` | — | — |
| 14 Consultar los inscriptos | ms-observaciones (A) | `InscripcionControllerTest.losInscriptosDeUnaNocheResponden200` (INSTRUCTOR, COMISION) | `conOtroRolLosInscriptosSon403` (SOCIO, VISITANTE, SERVICIO) | `sinTokenLosInscriptosSon401` | `proceso-d/01-recorrido/11-promocion.yml` y `15-vuelven-delante.yml` (200) | — |

**El 403 de la fila 12 con un usuario del realm.** En el realm, los diez usuarios de personas tienen `default-roles-club`, que incluye VISITANTE (`infra/keycloak/realm-club.json`, sección 12). El único token sin VISITANTE es el de la service account de `club-servicio`, que tiene solo SERVICIO y que la colección no usa (sección 4.4). El 403 lo prueba `InscripcionControllerTest` (sección 4.1).

**Los endpoints cubiertos por su fila.** Los 401 directo van uno por fila y por servicio (secciones 4.1 y 4.2). Estos endpoints no tienen un 401 propio, y los cubre el de su fila, que sale de la misma regla `anyRequest().authenticated()` de la `SeguridadConfig` de su servicio:

- **ms-equipamiento:** `GET /api/equipos/{id}` (fila 9, por `EquipoControllerTest.sinTokenEs401`); `POST /api/equipos` y las tres acciones de estado, `mantenimiento/inicio`, `mantenimiento/fin` y `reparacion` (fila 5, por `03-sin-token/01`).
- **ms-observaciones, catálogo:** `POST /api/catalogo/objetos` y `POST /api/catalogo/sitios` (fila 5, por `03-sin-token/05`); `GET /api/catalogo/sitios` y `GET /api/catalogo/objetos`, cuyo test mira el 401 sin el `codigo` (fila 9, por `03-sin-token/06`).

### Los endpoints de sistema

No son filas de la matriz. La etapa 10 pide el token de SOCIO en ellos (plan 8.2), y el 401 es un extra de la zona de confianza (dominio §9).

| Endpoint (dueña) | 2xx | 403 | 401 | Matriz |
|---|---|---|---|---|
| `GET /internal/socios/{sub}/elegibilidad` (A) | `ElegibilidadInternoControllerTest`: `elegibilidadPleno` (el socio pide la suya), `servicioInstructorYComisionPuedenConsultarCualquierSocio` | `unSocioQuePideOtroSubResponde403`, `conSoloVisitanteResponde403` | `sinTokenResponde401` | `01-socio-pleno/10` (200) y `11` (403) |
| `POST /internal/socios/{sub}/inasistencias` (A) | `InasistenciaInternoControllerTest.ejemploDelContrato` (SERVICIO) | `errorInasistenciaSinServicio` (SOCIO), `conOtroRolQueNoEsServicioResponde403` (INSTRUCTOR, COMISION, VISITANTE) | `sinTokenResponde401` | `01-socio-pleno/12` (403) |
| `GET /internal/equipos/{id}` y `GET /internal/equipos` (B) | `EndpointsInternosTest`: `obtenerRespondeElEquipoDTODeA3ConElTokenDeLaUsuariaODeServicio`, `buscarPasaLosFiltrosDeLaUrl` | No aplica (sección 4.6 d) | `sinTokenEs401AunqueSeaInterno` (solo `{id}`) | `01-socio-pleno/13` y `14` (200) |
| `POST /internal/equipos/{id}/horas` (B) | `horasRespondeElJsonDeA3` | `unSocioNoPuedeSumarleHorasAUnEquipo` (SOCIO, INSTRUCTOR) | — | `01-socio-pleno/15` (403); `03-sin-token/04` (401) |
| `POST /internal/equipos/{id}/danios` (B) | `elPrimerDanioDeUnaReservaEs201ConElJsonDeA3` | `elDanioInternoEsSoloDelServicio` (solo INSTRUCTOR; solo mira el status) | — | `01-socio-pleno/16` (SOCIO, 403 con `codigo`) |
| `POST /internal/eventos/equipos-no-operativos` (B) | `EventoEquipoControllerTest.responde202SinCuerpoDespuesDeProcesar` | `conOtroRolEs403` (SOCIO, INSTRUCTOR, COMISION, VISITANTE) | `sinTokenEs401` | `01-socio-pleno/17` (403) |
| `/internal/**` por el Gateway | — | — | — | `00-preparacion/02` (404). E2E existente: `socios-publicos/01-comision/09-interno-por-gateway.yml` (404) |

`GET /internal/equipos` y `POST /internal/equipos/{id}/danios` no tienen un 401 propio. Los cubre la misma regla de la `SeguridadConfig` de ms-equipamiento, y `03-sin-token/04` es el extra de la zona de confianza en ese servicio.

**Los pings y el 401 del Gateway** tampoco son filas:

- **Matriz:** `00-preparacion/01` (200 por el Gateway) y `03` a `05` (401 directo contra cada servicio).
- **Tests:** `PingControllerTest.sinTokenResponde401ConProblemDetail` en los tres servicios.
- **E2E existente:** `proceso-a/00-preparacion/04-sin-token.yml` y `socios-publicos/00-preparacion/01-ping-sin-token.yml` (401 del Gateway). El 401 del Gateway de `proceso-c/00-preparacion/03-sin-token.yml` está en la fila 9.

### Pruebas de mutación

Se rompió el código a propósito sobre `67bbfaf` (después del commit 6), de a una mutación, y se corrió `(cd ms-socios && ./mvnw clean test -Dtest=SocioControllerTest)`, con 61 tests. Cada vuelta atrás se verificó con `git diff --exit-code`.

| Mutación | Archivo y línea | Resultado | Tests que fallaron | Status (esperado → real) |
|---|---|---|---|---|
| M1: `permitAll()` para `/api/socios/*/cuota` y `/api/socios/*/categoria` | `SeguridadConfig.java:35` (una línea agregada antes de `.anyRequest()`) | Detectada (2 de 61) | `cambiarCuotaSinTokenResponde401`; `cambiarCategoriaSinTokenResponde401` | 401 → 403; 401 → 403 |
| M2: sin los `@PreAuthorize("hasRole('COMISION')")` de los dos PATCH | `SocioController.java:92` y `SocioController.java:99` | Detectada (2 de 61), no por los tests de 401 | `cambiarCuotaConSocioResponde403`; `cambiarCategoriaConInstructorResponde403` | 403 → 200; 403 → 200 |
| M3: M1 + M2 | Las tres líneas anteriores | Detectada (4 de 61) | `cambiarCuotaSinTokenResponde401`; `cambiarCategoriaSinTokenResponde401`; `cambiarCuotaConSocioResponde403`; `cambiarCategoriaConInstructorResponde403` | 401 → 200; 401 → 200; 403 → 200; 403 → 200 |

**Cómo leer los resultados:**

- **M1:** el pedido sin token pasa el filtro, pero el `@PreAuthorize` lo frena y commons lo responde como 403 `PROHIBIDO` (`ManejadorGlobalErrores`). Hay dos barreras, y el test de 401 nota cuando falta la primera, porque espera 401 y no cualquier rechazo.
- **M2:** los tests de 401 siguen pasando, y es lo correcto: el filtro corta antes de que se mire el rol, así que esos tests comprueban la autenticación y no el permiso. El rol lo cubren los tests de 403.
- **M3:** sin ninguna de las dos barreras, el pedido llega al servicio mockeado, que devuelve `null`, y la respuesta es 200 vacía.
- **En todos los casos falla primero la aserción del status** (`status().is(estado)` en `esperarError`, línea 122), antes de llegar a `verifyNoInteractions`.

### Lo que encontré, y cómo se resolvió

| Qué pasó | Por qué | Arreglo |
|---|---|---|
| Al deshacer M1, `git diff --exit-code` dio 1 | La edición inversa unió en una sola línea la del `permitAll()` de Swagger con la de `.anyRequest()` | Se corrigió, y `git diff --exit-code` quedó en 0 antes de M2 |
| La fila 8 no tenía un 403 con `codigo` | `DanioControllerTest.unSocioNoConsultaDanios` (B) solo mira el status | El pedido `01-socio-pleno/06` (commit 7) |
| SOCIO en `POST /internal/equipos/{id}/danios` no tenía test | `EndpointsInternosTest.elDanioInternoEsSoloDelServicio` (B) usa INSTRUCTOR y solo mira el status | El pedido `01-socio-pleno/16` |
| El 403 del catálogo al crear o modificar no tenía `codigo`, y `GET /api/catalogo/objetos/{id}` no tenía 2xx, 403 ni 401 | `CatalogoControllerTest` (C) prueba esa ruta solo con su 404 | Los pedidos `01-socio-pleno/02` a `05`, `02-visitante/02` y `03-sin-token/06` |
| Los PATCH de cuota y de categoría no tenían 401 | Es un hueco mío, en ms-socios | Los dos tests nuevos de `SocioControllerTest` (commit 2) |

### Lo que no se probó

- **Los 2xx de los endpoints de sistema con un token real de `club-servicio`:** los prueban las dueñas con `Tokens.servicio()`, y la colección no lo usa (sección 4.4).
- **El 403 de la fila 12 con un usuario del realm:** ver arriba.
- **La validación del token en sí y el 401 del Gateway:** son de commons y de C (sección 2).
- **El `codigo` del 404 del Gateway en `/internal/**`:** `00-preparacion/02` controla solo el status, como `GatewayIntegrationTest.rutaInternaNoSeEnrutaConTokenValido` (`docs/errores.md`).
- **Sin E2E existente,** es decir, sin un pedido de las otras colecciones que controle el código HTTP: las filas 8 y 13 y el catálogo de la fila 5, y también `PUT /api/reservas/{id}`, `PUT /api/socios/{id}` y los PATCH de cuota y categoría. La fila 8 y el catálogo de la fila 5 ya tienen pedidos en esta colección (`01-socio-pleno/03` a `06`, y `03-sin-token/03` y `05`). La fila 13 y los demás endpoints de este punto quedan cubiertos solo por los tests de la tabla.

## 14. Configuración

La colección no cambia ninguna configuración del repositorio.

| Variable o archivo | Dónde | Valor | Uso |
|---|---|---|---|
| `gateway` | `environments/demo.yml` | `http://localhost:8080` | Los endpoints públicos y `/internal/**` por el Gateway |
| `sociosDirecto`, `equipamientoDirecto`, `observacionesDirecto` | `environments/demo.yml` | `http://localhost:8081`, `8082` y `8083` | Los pedidos directo contra cada servicio |
| `socioPlenoSub`, `socioInicialSub`, `visitanteSub` | `environments/demo.yml` | Los `sub` del plan 2.8 | Las rutas de la elegibilidad y los controles de los pings |
| `docker-compose.override.yml` | Raíz del repo, local | El del README (sección Swagger) | Publica 8081 a 8083. No se sube; con el demo va como tercer `-f` |
| Auth de la colección y de `02-visitante` | `opencollection.yml` y `02-visitante/folder.yml` | `prompt=login&login_hint=…`, `tokenConfig.id` `socio` y `visitante` | Un token por usuario |

## 15. Integración con el resto

- **README (D):** la tabla "Pruebas de punta a punta" tiene que enlazar esta colección (sección 17).
- **`docs/errores.md` (lo mantiene D):** la columna "Dónde se prueba" tiene que sumar los pedidos de `matriz/` y los dos tests nuevos (sección 17). No lo toco: es su archivo.
- **Los tests de B, C y D** se referencian por clase y método en la sección 13, sin cambiarlos. Los huecos de B y de C se cubren con pedidos de la colección (sección 4.2).
- **Las otras colecciones** aparecen en la columna "E2E existente" y no se cambian.
- **Documentos 01 y 02 (A):** el realm, el conversor de roles y `RespuestasSeguridad`, que es lo que esta tarea muestra funcionando con tokens reales.
- **No hay contratos nuevos:** usa las rutas de los Anexos A.3 y A.5 y los códigos del Anexo A.4 tal como están.

## 16. Relación con el enunciado

Las frases entre comillas son de `docs/enunciado.pdf`.

- **Seguridad.** El enunciado pide "autenticación y autorización". La colección usa tokens reales de Keycloak, y cada pedido de 401 o 403 controla también el `codigo` del ProblemDetail.
- **Autorización por rol.** El enunciado pide "autorización de las operaciones de acuerdo con los roles definidos". La sección 13 muestra, fila por fila de la matriz del dominio §9, que cada rol permitido entra, que un rol no permitido recibe 403 y que sin token se recibe 401. Las mutaciones muestran que los tests detectan cuando falta cualquiera de las dos barreras.
- **Trusted zone.** El enunciado pide: "Cada equipo deberá diseñar y justificar cómo establece su trusted zone". La colección muestra las capas de la sección 12 ("Tres capas"): cada servicio exige el token aunque el pedido no pase por el Gateway (`00-preparacion/03` a `05` y `03-sin-token`), el Gateway no enruta `/internal/**` (`00-preparacion/02`) y las acciones del sistema exigen SERVICIO (`01-socio-pleno/12`, `15`, `16` y `17`).
- **Robustez.** El enunciado evalúa la "robustez general de la solución". Cada servicio exige el token aunque el pedido no pase por el Gateway, y un socio no puede hacer las acciones del sistema llamando directo a un servicio.

## 17. Limitaciones y pendientes

- **La colección no corre en CI ni con `mvnw test`.** Hay que levantar el stack con el override y correrla a mano (sección 4.2).
- **El 403 de la fila 12 no se muestra con un usuario del realm:** los diez usuarios de personas tienen VISITANTE (sección 13).
- **El 403 del Gateway no tiene test ni pedido,** porque el Gateway no lo usa (`docs/errores.md`). Es de C.
- **El `codigo` del 404 del Gateway en `/internal/**` no está verificado** (`docs/errores.md`). Es de C.
- **Tres tests ajenos miran el 403 o el 401 sin el `codigo`:** `DanioControllerTest.unSocioNoConsultaDanios` (B), `CatalogoControllerTest.soloElInstructorPuedeCrearOModificar` y el 401 de `CatalogoControllerTest.losTresRolesConsultanYElVisitanteNo` (C). La colección cubre el `codigo` de esas filas, pero los tests siguen así.
- **Los endpoints sin un 401 propio** quedan cubiertos por su fila (sección 13), no uno por uno.
- **`GET /internal/equipos/**` acepta un token con solo VISITANTE** (sección 4.6 d). Lo define el Anexo A.3, y solo llega quien está en la red interna o tiene el override.
- **Los tokens duran 5 minutos.** Si uno vence, Bruno vuelve a abrir el login cuando llega al pedido.
- **Pendiente: avisarle a Val (D)** para que enlace la colección `docs/pruebas/matriz/` en la tabla "Pruebas de punta a punta" del README.
- **Pendiente: avisarle a Val (D)** para que sume a la columna "Dónde se prueba" de `docs/errores.md` los pedidos de la colección y los dos tests nuevos: `03-sin-token/01` a `06` en `NO_AUTENTICADO` de ms-equipamiento y de ms-observaciones; los 403 de `01-socio-pleno` y `02-visitante` en `PROHIBIDO` de ms-socios, ms-equipamiento y ms-observaciones; y `cambiarCuotaSinTokenResponde401` y `cambiarCategoriaSinTokenResponde401` en `NO_AUTENTICADO` de ms-socios.
