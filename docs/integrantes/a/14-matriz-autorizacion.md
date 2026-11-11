# 14 · Matriz de autorización probada (etapa 10)

Autora: Trinidad Sivoff (A) · MR: pendiente · Estado: en curso (secciones 1 a 4) · Rama: `test/a-matriz-autorizacion` · Decisiones: no hay una decisión nueva; las de esta tarea son de cómo probar (sección 4). Usa `0011-commons-seguridad.md`, `0014-consulta-y-cancelacion-reservas.md`, `0015-cierre-sesion.md`, `0023-socios-endpoints-publicos.md`, `0024-noches-crear.md` y `0026-noches-inscripciones.md` · Modelo: la colección del proceso D (`docs/pruebas/proceso-d/`, documento 13)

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
- **Datos que no cambian nada.** Los pedidos que modifican datos apuntan a un socio o a un equipo que no existe: si la seguridad fallara, no encontrarían a quién aplicarle la acción y no cambiarían datos.
  - **La excepción es `POST /api/equipos` (criterio V4 d),** que es un alta y no lleva id. Si la seguridad fallara, crearía un equipo, y el pedido daría 201 en lugar de 403.
  - Los `GET` no cambian datos.

### 4.4 Usuarios

| Usuario | Roles del token | Para qué |
|---|---|---|
| `socio.pleno` | SOCIO y VISITANTE | Auth de la colección: el V4 d), el catálogo y los endpoints de sistema |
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
