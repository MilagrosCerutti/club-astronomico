# 08 · Endpoints públicos de ms-socios y Swagger
Autora: Trinidad Sivoff (A) · MR: !42 (fusionado hasta el commit 8) y !47 · Estado: implementado y probado (378 tests de ms-socios en verde; prueba de punta a punta por el Gateway el 04/11/2026) · Decisiones que usa: 0002, 0004, 0011, 0012, 0016, 0022 (de B: club-commons 1.1.1) y 0023 · Menciona: 0003, 0005, 0006 y 0020

## 1. Objetivo funcional

El club necesita administrar a sus socios y ver su historial sin tocar la base a mano:

- **La comisión directiva** da de alta a un socio, le cambia el nombre o lo da de baja (y lo reactiva), le marca si tiene la cuota al día, le cambia la categoría, lo suspende como sanción y levanta una suspensión.
- **El instructor** le otorga una habilitación (básica o avanzada), que es lo que lo deja usar los equipos.
- **Cada socio** ve sus datos, sus faltas, sus suspensiones y sus habilitaciones, y no los de otro.
- **El instructor y la comisión** consultan a cualquier socio.

Todo pasa por el Gateway con el token de Keycloak de cada persona, y está documentado en Swagger tal como está implementado.

## 2. Relación con el dominio

- **Matriz de permisos (§9):** "Gestionar socios (alta, modificación y baja como INACTIVO), cuotas, categorías y sanciones" es solo de COMISION; "Otorgar habilitaciones" es de INSTRUCTOR; "Consultar socios, habilitaciones, inasistencias y suspensiones" es de SOCIO (solo los propios), INSTRUCTOR y COMISION (todos). Esta última fila es la que hace sumar INSTRUCTOR a dos rutas de A.5 (decisión 0023, punto 1).
- **Datos (§4):** Socio (id = `sub`, nombre, categoría, estado, cuota al día), Habilitacion (socio, tipo, fecha) y Suspension (socio, desde, hasta). A la suspensión se le suma `levantadaEn` (0023, punto 6).
- **Lo que cambia en las reglas que aplica ms-observaciones** (a través de la elegibilidad, A.3):
  - **R1:** la baja (`INACTIVO`), la cuota y las suspensiones manuales cambian `activo`, `cuotaAlDia` y `suspendidoHasta`. Levantar una suspensión la saca de `suspendidoHasta` desde ese instante.
  - **R3:** una habilitación otorgada se ve en `habilitado` desde el pedido siguiente. AVANZADA incluye a BASICA (A.2).
  - **R2:** cambiar la categoría cambia `cupoSemanal`.
  - **R4:** las suspensiones automáticas se pueden levantar igual que las manuales; sus inasistencias siguen consumidas (0012, punto 4).
- **Las reservas futuras:** para la suspensión lo dice el dominio, en R4 (§5): "Las reservas futuras que ya tenía el socio suspendido se mantienen: R1 se controla al reservar". Para la baja (`INACTIVO`) el dominio no dice nada; como R1 también se controla al reservar, sus reservas futuras se mantienen igual. En los dos casos, ms-socios no avisa a nadie.

## 3. Responsabilidad arquitectónica

- **Por qué A y por qué ms-socios:** el plan (2.6 y 3) le da a A todo `ms-socios/`, con el "ABM de socios, cuota, categoría y sanciones por COMISION; habilitaciones por INSTRUCTOR" y Swagger. ms-socios es el dueño de esos datos (dominio §3 y §4).
- **Lo que no le corresponde:**
  - **Keycloak:** el usuario de un socio nuevo lo crea el administrador del realm aparte; ms-socios no habla con Keycloak (0023, punto 3).
  - **El Gateway:** ya enrutaba `/api/socios/**` y `/api/habilitaciones/**` (A.1). No se tocó.
  - **Las reservas:** la baja o una suspensión no cancelan reservas; ms-observaciones aplica R1 al reservar.

## 4. Decisiones de diseño

Lo que el plan no define está en la decisión 0023. Antes de este MR era la 0022: el número pasó a B (sección 17).

### 4.1 La decisión 0023

| Tema | Alternativas | Elegida y por qué |
|---|---|---|
| INSTRUCTOR en inasistencias y suspensiones | Dejar A.5 como estaba ("COMISION, o SOCIO si es él") | **Sumarlo** (punto 1): el dominio manda en los permisos (reglas del equipo, fuentes) y su matriz le da "Todos". Se corrige la fila de A.5 (commit 9) |
| Alta de un socio repetido | Reusar un 409 de A.4 | **Código nuevo `SOCIO_DUPLICADO`** (punto 5): ninguno de A.4 describe el caso |
| Suspensión de otro socio o inexistente | 404 sin código propio | **Código nuevo `SUSPENSION_NO_ENCONTRADA`** (punto 6). Se suma a A.4, como la 0003 y la 0020 sumaron los suyos |
| Cuerpos | Los decide cada controller sobre la marcha | **Fijados en una tabla** (punto 4), con nombres que siguen los de A.2 y A.3 |
| Usuario de Keycloak del socio nuevo | Que ms-socios lo cree con la API de administración | **Lo crea el administrador aparte** (punto 3): haría falta un cliente HTTP, credenciales de administrador y algo que el dominio no pide |

### 4.2 El id y el orden de los controles

| Tema | Alternativas | Elegida y por qué |
|---|---|---|
| Tipo del `{id}` | `UUID` | **`String` con `@IdSocio`** (punto 2): `#id == authentication.name` compara dos textos. Con `UUID` comparería un `UUID` con un `String` y nunca sería verdadero |
| Patrón | Exigir la versión 4 del UUID; aceptar mayúsculas | **Solo minúsculas y sin exigir la versión**: Keycloak escribe el `sub` en minúsculas, y los `sub` de prueba (plan 2.8) no son versión 4 |
| `@Pattern` repetido en cada lugar | Una constante y el `@Pattern` con su mensaje en cada ruta y cuerpo | **Una anotación compuesta, `@IdSocio`**, con `@ReportAsSingleViolation` (sin ella, el mensaje sería el genérico del `@Pattern` de adentro). El patrón está en la constante `IdSocio.PATRON` |
| `@Validated` en la clase | Ponerlo, como se hace para validar `@PathVariable` en versiones viejas de Spring | **No ponerlo:** Spring 6.1 valida los parámetros con restricciones antes de entrar al proxy del `@PreAuthorize`, así que el 400 sale antes que el 403 (0023, punto 9). Con `@Validated` habría otro proxy y el orden dependería de cuál se aplica primero |
| El cuerpo cuando la ruta tiene `@IdSocio` | — | Spring valida el `@Valid` del cuerpo junto con la ruta y lanza `HandlerMethodValidationException` en lugar de `MethodArgumentNotValidException`. commons traduce las dos con el mismo formato, y el `campo` de `errores` sale igual (lo prueban los tests de `PUT` y `PATCH`) |

### 4.3 El alta y `Persistable`

| Tema | Alternativas | Elegida y por qué |
|---|---|---|
| Detectar el socio repetido | Preguntar `existsById` antes de guardar | **`Socio implements Persistable`:** el id lo asignamos nosotros (el `sub`), así que Spring Data no puede saber por el id si es nuevo, y `save()` haría `merge`, que **pisa** al socio existente sin error. Con `isNew()` en `true` hace `persist`, un `INSERT`, y la clave primaria lo rechaza. La pregunta previa no sirve: dos altas a la vez la pasan las dos |
| Cuándo deja de ser nuevo | Un campo que se actualiza a mano | `@Transient boolean nuevo = true`, y un método con `@PostLoad` y `@PostPersist` que lo pone en `false`: lo leído de la base o recién guardado ya no es nuevo |
| Transacción del alta | `@Transactional` en `crear` | **`TransactionTemplate`, como en el documento 05 (4.3):** el `INSERT` sale en el `saveAndFlush`, dentro de `execute`. Si la clave lo rechaza, esa transacción se deshace y la sesión de Hibernate queda inutilizable; el `catch` está afuera y pregunta `existsById` en otra transacción, de solo lectura. Si existe, 409; si no, el choque no era por el id y se deja pasar (500) |

### 4.4 Bloqueos

| Tema | Alternativas | Elegida y por qué |
|---|---|---|
| `PUT` y los dos `PATCH` | `findById` y guardar | **`buscarParaActualizar`** (el `SELECT … FOR UPDATE` que ya existía para las inasistencias): Hibernate escribe todas las columnas en cada `UPDATE`, así que un `PATCH` de cuota y otro de categoría a la vez leerían el mismo socio, y el segundo volvería a escribir el valor viejo del campo que cambió el primero. Con el bloqueo, el segundo espera y lee el socio ya cambiado. La elegibilidad no espera: sus lecturas no piden el bloqueo |
| Habilitación repetida al mismo tiempo | Una restricción única sobre `(socio, tipo)` | **El mismo bloqueo del socio.** La restricción no sabe que AVANZADA incluye a BASICA: no frenaría una BASICA para un socio que ya tiene AVANZADA. Con el bloqueo, el segundo pedido espera, ve la habilitación del primero y responde 200 |
| Levantar y suspender | Bloquear al socio | **Sin bloqueo:** ni R4 ni la elegibilidad cambian una suspensión que ya existe. Dos `DELETE` a la vez: gana el último, con unos milisegundos de diferencia en `levantadaEn` (sección 17) |

### 4.5 Levantar con `levantadaEn`

| Tema | Alternativas | Elegida y por qué |
|---|---|---|
| Qué hace el `DELETE` | Borrar la fila | **Levantarla** (0023, punto 6). La clave foránea de `inasistencia` no deja borrar una suspensión de R4; desvincular sus inasistencias las haría contar de nuevo; y el `data.sql` volvería a crear la suspensión 1 al reiniciar |
| Cómo levantarla | Acortar `hasta` hasta ahora | **Una columna `levantadaEn`:** si `desde` es justo ahora (pasa con un `Clock` fijo, y con una manual que empieza en el instante del `DELETE`), acortar dejaría `desde == hasta`, y `FranjaHoraria` lo rechaza. `desde` y `hasta` no cambian, y queda cuándo se levantó |
| Vigencia | — | Completa el punto 5 de la 0012: vigente si `desde ≤ ahora < hasta` y `levantadaEn` es `null` o posterior a `ahora`. `VigenciaSuspensiones` no cambia: usa `estaVigente` |
| Casos | — | Vigente o que todavía no empezó: `levantadaEn = ahora`. Ya vencida (`ahora ≥ hasta`) o ya levantada: no cambia nada (se conserva el primer instante). Responde 204 en todos |

### 4.6 Validaciones de los cuerpos

| Tema | Alternativas | Elegida y por qué |
|---|---|---|
| `cuotaAlDia` | `boolean` | **`Boolean` con `@NotNull`:** un primitivo ausente llega como `false` sin error, y el alta quedaría "con la cuota debida" sin avisar |
| `id` y `socioId` | `@NotBlank` | **`@NotNull` y `@IdSocio`:** `@IdSocio` ya rechaza el texto vacío; con `@NotBlank`, un id vacío saldría dos veces en `errores` |
| `nombre` | Sin límite | **`@Size(max = 255)`:** Hibernate creó la columna `varchar(255)`. Sin el límite, un nombre de 256 caracteres llega a la base y responde 500. Es un límite técnico, no una regla del dominio |
| `desde` anterior a `hasta` | Que lo controle solo el servicio con `FranjaHoraria` | **`@AssertTrue isDesdeAnteriorAHasta()` en `SuspensionPedido`**, que le pregunta al constructor de `FranjaHoraria` (no copia la regla). Se valida con el cuerpo, así el 400 sale antes que el 403 y nombra el campo `desdeAnteriorAHasta`. Con `desde` o `hasta` en `null` devuelve `true`, para que el error salga una sola vez. Lleva `@JsonIgnore` para que Jackson y Swagger no lo tomen como un campo del cuerpo |
| La franja en el servicio | Sacarla, porque ya la valida el cuerpo | **Dejarla antes del `findById`, como red de seguridad:** si alguien llama al servicio sin pasar por el controller, igual da 400 y antes que el 404 |
| Suspensión manual que ya terminó | Rechazarla | **Se acepta:** queda como registro y nunca está vigente. La 0023 solo pide `desde` anterior a `hasta` |

### 4.7 `Location`

| Tema | Alternativas | Elegida y por qué |
|---|---|---|
| Cómo se arma | `ServletUriComponentsBuilder.fromCurrentRequest()` | **Relativo, `URI.create("/api/socios/" + id)`**, como ms-equipamiento (`EquipoController`) y ms-observaciones (`ReservaController`). Armado con la URL del pedido, mostraría el host con el que llegó el pedido al servicio: en el test de mutación M13 salió `http://localhost/api/socios/…`, y por el Gateway sería el host interno de ms-socios. El Gateway no tiene filtros que reescriban el `Location`, y la ruta pública es la misma que la del servicio. En el demo llegó exactamente `/api/socios/<id>` (sección 13) |
| Dónde | En todos los `POST` | **Solo en el alta** (0023, punto 8): es el único con un `GET` del recurso creado. El 201 de la inasistencia interna sigue sin `Location` (no hay un `GET` de una inasistencia sola y `SociosClient.registrarInasistencia` devuelve `void`) |

### 4.8 Swagger

| Tema | Alternativas | Elegida y por qué |
|---|---|---|
| Roles en la documentación | Escribirlos a mano en cada `@Operation`, como D | **El `OperationCustomizer` de ms-equipamiento, copiado** (documento 04 de B): lee el `@PreAuthorize` de cada método, así la documentación no puede quedar distinta del código. Una expresión compuesta ("SOCIO si es él") se muestra tal cual, para no esconder la condición |
| Dónde vive el customizer | club-commons | **Copiado en ms-socios:** commons tendría que depender de springdoc solo para esto (sección 17) |
| Comprobar que Swagger coincide con la API | Mirarlo a mano | **`SwaggerDocumentacionTest`** contra el `/v3/api-docs` real: exactamente las 16 operaciones, ninguna más, cada una con sus roles, los códigos de éxito, los esquemas y el patrón del id |
| `inasistenciasEnVentana` en la lista pública | Sin aclaración | **`@Schema`:** es el número que se calculó al registrar esa inasistencia, no un conteo de ahora |

## 5. Estructura de archivos

| Archivo | Nuevo o modificado | Responsabilidad |
|---|---|---|
| `docs/decisiones/0023-socios-endpoints-publicos.md` | Nuevo | Lo que el plan no define de los endpoints públicos |
| `docs/decisiones/0012-aplicacion-de-r4.md` | Modificado | Nota: "punto 5 completado por la 0023" |
| `docs/plan-v2.md` | Modificado | A.5 (INSTRUCTOR) y A.4 (`SUSPENSION_NO_ENCONTRADA`, `SOCIO_DUPLICADO`) |
| `docs/pruebas/socios-publicos/` (28 archivos) | Nuevo | Colección de Bruno de la prueba de punta a punta |
| `socio/IdSocio.java` | Nuevo | Validación del id de un socio |
| `socio/SocioNoEncontradoException.java`, `socio/SocioDuplicadoException.java` | Nuevos | 404 `SOCIO_NO_ENCONTRADO` y 409 `SOCIO_DUPLICADO` en un solo lugar |
| `socio/Socio.java` | Modificado | `Persistable`, `alta`, `modificar`, `cambiarCuota`, `cambiarCategoria` |
| `socio/SocioController.java`, `socio/SocioService.java` | Nuevos | Consulta, alta, `PUT` y `PATCH` |
| `socio/dto/SocioDTO.java`, `SocioAltaPedido.java`, `SocioModificacionPedido.java`, `CuotaPedido.java`, `CategoriaPedido.java` | Nuevos | Cuerpos (0023, punto 4) |
| `inasistencia/InasistenciaController.java`, `inasistencia/dto/InasistenciaDTO.java` | Nuevos | `GET /api/socios/{id}/inasistencias` |
| `inasistencia/InasistenciaService.java` | Modificado | `listarDe`; usa `SocioNoEncontradoException` |
| `inasistencia/InasistenciaRepository.java` | Modificado | `findBySocioIdOrderByIdAsc` |
| `inasistencia/InasistenciaInternoController.java` | Modificado | `@ApiResponse` 201 y 200; Javadoc del `Location` |
| `suspension/Suspension.java` | Modificado | `levantadaEn`, `levantar`, `estaVigente` |
| `suspension/SuspensionController.java`, `suspension/SuspensionService.java`, `suspension/SuspensionNoEncontradaException.java` | Nuevos | `GET`, `POST` y `DELETE` de suspensiones |
| `suspension/SuspensionRepository.java` | Modificado | `findBySocioIdOrderByIdAsc`, `findByIdAndSocioId` |
| `suspension/dto/SuspensionDTO.java`, `suspension/dto/SuspensionPedido.java` | Nuevos | Cuerpos, con `isDesdeAnteriorAHasta` |
| `habilitacion/HabilitacionController.java`, `habilitacion/HabilitacionService.java` | Nuevos | `GET` de un socio y `POST /api/habilitaciones` |
| `habilitacion/HabilitacionRepository.java` | Modificado | `findBySocioIdOrderByIdAsc` |
| `habilitacion/dto/HabilitacionDTO.java`, `habilitacion/dto/HabilitacionPedido.java` | Nuevos | Cuerpos |
| `elegibilidad/ElegibilidadService.java` | Modificado | Usa `SocioNoEncontradoException` (pendiente del documento 05) |
| `config/SwaggerConfig.java` | Modificado | Customizer de roles |
| test: `SocioControllerTest`, `SocioServiceTest`, `SocioIntegracionTest`, `ConsultasDeSocioIntegracionTest`, `InasistenciaControllerTest`, `SuspensionControllerTest`, `SuspensionServiceTest`, `LevantarSuspensionIntegracionTest`, `HabilitacionControllerTest`, `HabilitacionServiceTest`, `HabilitacionIntegracionTest`, `SwaggerDocumentacionTest`, `SwaggerConfigTest` | Nuevos | Sección 13 |
| test: `SocioTest`, `SuspensionTest`, `InasistenciaServiceTest`, `ElegibilidadServiceTest`, `ElegibilidadInternoControllerTest`, `InasistenciaInternoControllerTest` | Modificados | Sección 13 |

## 6. Explicación del código

- **`IdSocio`.** Una anotación de validación compuesta: junta un `@Pattern` (UUID en minúsculas, constante `PATRON`) con su mensaje, "El id tiene que ser un UUID en minúsculas". `@ReportAsSingleViolation` hace que el error salga con ese mensaje y no con el del `@Pattern` de adentro. Se usa en el `{id}` de las rutas y en `id` y `socioId` de los cuerpos.
- **`Socio`.** Implementa `Persistable<String>`: `isNew()` devuelve el campo `@Transient nuevo`, que empieza en `true` y pasa a `false` en `marcarComoGuardado()` (`@PostLoad` y `@PostPersist`). `alta(...)` crea un socio `ACTIVO`. `modificar`, `cambiarCuota` y `cambiarCategoria` cambian solo su campo, con `Objects.requireNonNull`.
- **`SocioService.crear`.** Sin `@Transactional`: `transacciones.execute(...)` hace `saveAndFlush(Socio.alta(...))`. Si sale `DataIntegrityViolationException`, `lecturas.execute(...)` pregunta `existsById`: si existe, `SocioDuplicadoException` (409); si no, relanza el choque. `modificar` y los dos `PATCH` son `@Transactional`, leen con `paraActualizar(id)` (`buscarParaActualizar`) y Hibernate guarda el cambio al confirmar, sin `save()`.
- **`SocioController`.** `GET /api/socios` y `/{id}` para COMISION e INSTRUCTOR; `/yo` para SOCIO, con `jwt.getSubject()`. `/yo` es una ruta literal: Spring la prefiere antes que `/{id}`. El alta responde `ResponseEntity.created(URI.create("/api/socios/" + id))`.
- **`Suspension.levantar(ahora)`.** Si ya está levantada o `ahora` no es anterior a `hasta`, no hace nada; si no, `levantadaEn = ahora`. `estaVigente(ahora)` es `getFranja().contiene(ahora) && (levantadaEn == null || ahora.isBefore(levantadaEn))`.
- **`SuspensionService`.** `suspender` arma la `FranjaHoraria` antes del `findById` (400 antes que 404), busca al socio (404) y guarda. `levantar` comprueba que el socio exista (404 `SOCIO_NO_ENCONTRADO`), busca la suspensión con `findByIdAndSocioId` (404 `SUSPENSION_NO_ENCONTRADA`) y la levanta con el instante del `Clock`. `listarDe` toma un solo "ahora" para calcular `vigente` de todas.
- **`SuspensionPedido.isDesdeAnteriorAHasta()`.** `@JsonIgnore` y `@AssertTrue`. Construye una `FranjaHoraria` y atrapa `FranjaHorariaInvalidaException`: devuelve `false` si la franja no es válida, y `true` si `desde` o `hasta` es `null`. Bean Validation lo toma como un getter (`isX` que devuelve `boolean`), y por eso el campo en `errores` se llama `desdeAnteriorAHasta`.
- **`HabilitacionService.otorgar`.** `@Transactional`. Lee al socio con `buscarParaActualizar` (404 si no existe), busca entre sus habilitaciones en orden de `id` la primera que **incluye** la pedida (`TipoHabilitacion.incluye`) y, si la hay, devuelve `Resultado(esa, false)`; si no, guarda una nueva con la fecha del `Clock` y devuelve `Resultado(nueva, true)`. El controller responde 201 o 200 según `nueva`.
- **Los tres `listarDe`.** Si el socio no existe, `SocioNoEncontradoException` sin consultar la lista; si existe, la lista ordenada por `id` (`findBySocioIdOrderByIdAsc`) mapeada a DTO dentro de la transacción, porque las relaciones son `LAZY` y `open-in-view` está apagado. `InasistenciaService.listarDe` usa el `TransactionTemplate` de solo lectura que ya tenía, en lugar de `@Transactional`, para que la clase siga sin proxy.
- **`SwaggerConfig.describirPermiso`.** Sin `@PreAuthorize` o con `isAuthenticated()` → "Cualquier usuario autenticado". Si la expresión entera es `hasRole(...)` o `hasAnyRole(...)` → "Roles: X, Y". Cualquier otra → "Permiso: " y la expresión tal cual. El bean `rolesEnLaDescripcion` lo agrega al final de la descripción de cada operación.

## 7. Flujo de ejecución

```mermaid
sequenceDiagram
    participant C as Cliente (Bruno)
    participant G as Gateway
    participant F as Filtro de seguridad
    participant V as Validación de Spring
    participant P as @PreAuthorize
    participant S as Servicio
    participant B as PostgreSQL
    C->>G: POST /api/socios (token de comision)
    G->>F: reenvía con el token
    F-->>C: 401 si no hay token o no es válido
    F->>V: lee y valida el cuerpo
    V-->>C: 400 VALIDACION (errores por campo)
    V->>P: hasRole('COMISION')
    P-->>C: 403 PROHIBIDO, sin tocar la base
    P->>S: crear(pedido)
    S->>B: INSERT socio (saveAndFlush, en su transacción)
    B-->>S: choque con socio_pkey
    S->>B: existsById (otra transacción, solo lectura)
    S-->>C: 409 SOCIO_DUPLICADO
    Note over S,C: si no choca: 201, Location /api/socios/{id}
```

Levantar una suspensión (`DELETE /api/socios/{id}/suspensiones/{sid}`): filtro (401) → `@IdSocio` en la ruta y `sid` como número (400) → `hasRole('COMISION')` (403) → `existsById` del socio (404 `SOCIO_NO_ENCONTRADO`) → `findByIdAndSocioId` (404 `SUSPENSION_NO_ENCONTRADA`) → `levantar(clock.instant())` → 204. Desde ese instante, la elegibilidad (A.3) ya no la cuenta en `suspendidoHasta`.

## 8. Interacciones

- **Gateway:** enruta `/api/socios/**` y `/api/habilitaciones/**` a ms-socios (A.1), sin reescribir nada. `/internal/**` sigue sin ruta: con token responde 404 (sección 13).
- **Keycloak:** ms-socios no le pide nada. Valida el JWT con el emisor `http://localhost:8180/realms/club` y las claves por la red interna (plan 2.2). Los roles salen del conversor de commons, y `authentication.name` es el `sub` (0011, punto 3).
- **PostgreSQL:** esquema `socios`, usuario `socios_user`. Lee y escribe `socio`, `habilitacion` y `suspension`, y lee `inasistencia`. Bloquea filas de `socio` en los cambios y al otorgar.
- **ms-observaciones:** no consume los endpoints públicos. Lo que ve es el efecto en la elegibilidad (A.3): la baja, la cuota, la categoría (cupo), las habilitaciones y las suspensiones levantadas cambian lo que responde.
- **Si falla la base:** 500 `ERROR_INTERNO` del manejador de commons.

## 9. Persistencia

- **`suspension`:** suma la columna `levantada_en` (`timestamp`, acepta null). La agrega `ddl-auto: update`, también en un volumen que ya existía (comprobado en el demo).
- **`socio`, `habilitacion`, `inasistencia`:** sin columnas nuevas.
- **Consultas nuevas** (derivadas del nombre, Spring Data):
  - `findBySocioIdOrderByIdAsc` en los tres repositorios, para las listas;
  - `findByIdAndSocioId` en `SuspensionRepository`: una suspensión de otro socio da el mismo 404 que una que no existe;
  - `findAll(Sort.by("id"))` para la lista de socios.
- **Consultas que ya existían:** `buscarParaActualizar` (`SELECT … FOR UPDATE`, documento 05) y `existsById`.
- **`Persistable` en `Socio`:** el alta es un `INSERT`; la clave primaria `socio_pkey` rechaza el repetido.
- **`data.sql`:** sin cambios. Como el `DELETE` no borra la fila, la suspensión 1 de `socio.suspendido`, si se levanta, sigue levantada después de un reinicio: `ON CONFLICT DO NOTHING` no la pisa. Esto cierra un pendiente del documento 04.

## 10. Validaciones y reglas

| Regla | Dónde |
|---|---|
| Id de un socio: UUID en minúsculas | `IdSocio` (rutas y cuerpos) |
| Alta: `id`, `nombre` (hasta 255), `categoria`, `cuotaAlDia` obligatorios; nace `ACTIVO` | `SocioAltaPedido`, `Socio.alta` |
| `PUT`: `nombre` y `estado`; la baja es `INACTIVO` | `SocioModificacionPedido`, `Socio.modificar` |
| `PATCH`: cuota y categoría | `CuotaPedido`, `CategoriaPedido`, `Socio.cambiarCuota`, `Socio.cambiarCategoria` |
| Un socio no se da de alta dos veces | `Socio.isNew` (`Persistable`) y la clave primaria; `SocioService.crear` |
| Suspensión manual: `desde` anterior a `hasta` | `SuspensionPedido.isDesdeAnteriorAHasta` (pregunta a `FranjaHoraria`) y, como red, `SuspensionService.suspender` |
| Vigencia de una suspensión (0012, punto 5, completado por la 0023) | `Suspension.estaVigente` |
| Levantar | `Suspension.levantar` |
| Habilitación: AVANZADA incluye a BASICA (A.2, R3) | `TipoHabilitacion.incluye`, usado en `HabilitacionService.otorgar` y en la elegibilidad |
| Una habilitación que ya está incluida no se repite | `HabilitacionService.otorgar`, con el bloqueo del socio |

## 11. Manejo de errores

Todos son el ProblemDetail de commons (decisión 0002). `detail` y `mensaje` son texto para personas y no son contrato.

| Caso | HTTP | `codigo` | Ejemplo |
|---|---|---|---|
| Sin token o token inválido | 401 | `NO_AUTENTICADO` | El de commons, con `WWW-Authenticate: Bearer` |
| Un campo o parámetro inválido | 400 | `VALIDACION` | `errores: [{ "campo": "id", "mensaje": "El id tiene que ser un UUID en minúsculas" }]` |
| `desde` no anterior a `hasta` | 400 | `VALIDACION` | `errores: [{ "campo": "desdeAnteriorAHasta", "mensaje": "El desde tiene que ser anterior al hasta" }]` |
| Cuerpo que no se puede leer (un enum desconocido, JSON roto) | 400 | `VALIDACION` | `"detail": "El cuerpo del pedido no se puede leer"`, `errores: []` |
| `sid` que no es un número | 400 | `VALIDACION` | Parámetro de tipo incorrecto |
| Rol que no alcanza, o SOCIO con un id ajeno | 403 | `PROHIBIDO` | Sale antes de consultar la base |
| El socio no existe | 404 | `SOCIO_NO_ENCONTRADO` | `"detail": "No existe el socio 6666…"` |
| La suspensión no existe o es de otro socio | 404 | `SUSPENSION_NO_ENCONTRADA` | `"detail": "El socio 2222… no tiene la suspensión 99"` |
| Alta de un socio que ya existe | 409 | `SOCIO_DUPLICADO` | `"type": ".../errores/conflicto"`, `"title": "Conflicto con el estado actual"`, `"instance": "/api/socios"` |

**Con club-commons 1.1.1 (decisión 0022 de B), todo 400 lleva `errores`.** La categoría desconocida pasó de "400 sin `errores`" (1.1.0) a "400 con `errores` vacío". Es comportamiento de commons, no de este MR. Los tests de esos casos comprueban `hasSize(0)`. Los 400 que no son de un campo (la excepción de `FranjaHoraria` en el servicio y un `sid` que no es número) no miran `errores`, así valen con las dos versiones.

## 12. Seguridad

| Endpoint | COMISION | INSTRUCTOR | SOCIO | VISITANTE | SERVICIO |
|---|---|---|---|---|---|
| `GET /api/socios`, `GET /api/socios/{id}` | Sí | Sí | No (ni su propio id: usa `/yo`) | No | No |
| `GET /api/socios/yo` | No | No | Sí | No | No |
| `POST /api/socios`, `PUT /api/socios/{id}`, los dos `PATCH` | Sí | No | No | No | No |
| `GET /api/socios/{id}/inasistencias`, `/suspensiones`, `/habilitaciones` | Sí | Sí | Solo los suyos | No | No |
| `POST` y `DELETE` de suspensiones | Sí | No | No | No | No |
| `POST /api/habilitaciones` | No | Sí | No | No | No |

- **"SOCIO si es él":** `hasRole('SOCIO') and #id == authentication.name`. Un SOCIO recibe el mismo 403 si el id ajeno existe y si no, así no puede averiguar qué socios hay (0023, punto 9).
- **Orden de los controles:** 401 → 400 → 403 → 404 → 409. El 400 sale antes que el 403, porque el `@PreAuthorize` se evalúa al entrar al método y la validación es anterior. El 403 no consulta la base.
- **Defensa en profundidad:** el Gateway valida el token, y ms-socios lo vuelve a validar (dominio §9).
- **Credenciales:** la colección de Bruno no tiene ningún secreto. El de `club-servicio` se lee del `.env` en los pasos a mano y no se imprime.

## 13. Pruebas

**378 tests de ms-socios, todos en verde** (`cd ms-socios && ./mvnw clean test`), con club-commons 1.1.1 después del merge con develop. Antes de este MR eran 150. Docker tiene que estar corriendo: los tests de persistencia levantan PostgreSQL 17 con Testcontainers.

| Clase | Casos | Qué prueba |
|---|---|---|
| `SocioControllerTest` | 59 | `@WebMvcTest` con el servicio simulado. Los tres `GET` y el alta, el `PUT` y los dos `PATCH`: cada rol, el JSON entero, el `Location` relativo exacto, cada campo que falta (incluido `cuotaAlDia`, que no se toma como `false`), el patrón del id (mayúsculas, 35 y 37 caracteres, sin guiones, una letra que no es hexadecimal), nombre de 255 y 256 caracteres, categoría desconocida (400 con `errores` vacío), 404, 409, y el orden: 401 antes que 400, y 400 antes que 403 |
| `SocioServiceTest` | 11 | Orden de la lista; mapeo; 404; el alta guarda un socio nuevo y `ACTIVO`; el choque con la clave y el socio existe → 409; el choque y no existe → se relanza el mismo error; los cambios usan `buscarParaActualizar` (`verify` y `never().findById`) |
| `SocioTest` | 9 | `Persistable` (nuevo, y deja de serlo después de guardar o leer), `alta`, cada cambio toca solo su campo, `null` rechazado |
| `SocioIntegracionTest` | 6 | PostgreSQL, compartiendo contexto con `ArranqueTest`. El alta guarda `ACTIVO` con `Location` relativo; **el alta repetida da 409 y la fila conserva sus datos**; un socio guardado o leído no es nuevo; los tres cambios quedan guardados; la baja se ve en la elegibilidad (`activo: false`); 404 |
| `ConsultasDeSocioIntegracionTest` | 4 | Las tres listas salen por `id` desde PostgreSQL. A la primera fila se le hace un `UPDATE`, que en PostgreSQL deja la versión nueva al final de la tabla: sin `ORDER BY` saldría última (lo confirmó la mutación M8). `suspensionId` sale de la relación `LAZY`. Listas vacías |
| `InasistenciaControllerTest`, `SuspensionControllerTest`, `HabilitacionControllerTest` | 12, 39, 27 | Los mismos 12 casos de permisos y orden en cada `GET` (INSTRUCTOR, SOCIO propio y ajeno, el ajeno inexistente también 403, VISITANTE, SERVICIO, 404, 400, 401). Suspensiones suma `POST` y `DELETE`: 201 sin `Location`, solo COMISION, `desdeAnteriorAHasta` (también con VISITANTE: 400 y no 403), `desde` en `null` da un solo error, `{}` da dos, 204, los dos 404 y `sid=abc` 400. Habilitaciones suma el `POST`: 201 y 200, solo INSTRUCTOR, un solo error por `socioId`, tipo desconocido 400 |
| `InasistenciaServiceTest` | 23 | Los 20 de R4 (documento 05), sin cambios, y 3 de `listarDe` |
| `SuspensionServiceTest` | 14 | Vigencia en el `desde` y en el `hasta` (valores límite); con `levantadaEn`; suspender (fechas, la que ya terminó se acepta, la franja antes del 404, el 404); levantar con el instante del `Clock` y sus dos 404 |
| `SuspensionTest` | 19 | Los 11 de antes, más levantar: en el mismo instante ya no está vigente; en el `desde`; una que no empezó; en el `hasta` y vencida no cambia; dos veces conserva el primer instante |
| `LevantarSuspensionIntegracionTest` | 5 | PostgreSQL con `Clock` fijo (contexto propio): **después de levantarla, la elegibilidad devuelve `suspendidoHasta: null` en el mismo instante**; con dos vigentes (una de R4 y una manual), levantar la de `hasta` más lejano deja el `hasta` de la otra; levantar la de R4 no libera sus inasistencias y una cuarta cuenta 1; dos `DELETE`; la columna acepta null |
| `HabilitacionServiceTest` | 11 | La fecha del `Clock`; repetida → 200 sin guardar; BASICA sobre AVANZADA → la AVANZADA; AVANZADA sobre BASICA → nueva; la primera por `id`; INACTIVO; 404; usa el bloqueo |
| `HabilitacionIntegracionTest` | 6 | PostgreSQL: R3 de punta a punta en la elegibilidad; repetir deja una fila; AVANZADA y BASICA; INACTIVO; 404 |
| `SwaggerDocumentacionTest` | 12 | El `/v3/api-docs` real: exactamente las 16 operaciones; cada descripción termina con sus roles; JWT; los códigos de éxito exactos; `SuspensionPedido` solo con `desde` y `hasta`; el `@Schema` de `inasistenciasEnVentana`; `/yo` sin parámetros; el `{id}` con el patrón de `IdSocio`; título y secciones |
| `SwaggerConfigTest` | 4 | `describirPermiso`, con los mismos casos que el de ms-equipamiento |
| `ElegibilidadServiceTest`, `ElegibilidadInternoControllerTest`, `InasistenciaInternoControllerTest` | 17, 15, 24 | Sin cambios de cantidad: esperan `SocioNoEncontradoException` (commit 8) |
| Las otras 11 clases: `ArranqueTest` (12), `DatosDePruebaTest` (11), `InasistenciaTest` (11), `InasistenciasPropertiesTest` (5), `ConversorConectadoTest` (4), `PingControllerTest` (4), `SocioBloqueoTest` (3), `InasistenciasIntegracionTest` (3), `CupoPropertiesTest` (3), `SuspensionPropertiesTest` (3), `TipoHabilitacionTest` (2) | 61 | Sin cambios |

**Prueba de punta a punta (04/11/2026).** Con el perfil `demo` (`docker-compose.yml` y `docker-compose.demo.yml`), por el Gateway, con tokens reales de Keycloak y la colección `docs/pruebas/socios-publicos/` en Bruno 4.3. Las carpetas se corrieron con el Runner. Entre una y otra se cerró la sesión de Keycloak con su API de administración (credenciales del `.env`, sin imprimirlas).

| # | Paso | Resultado |
|---|---|---|
| 1 | `./scripts/build-all.sh` | BUILD SUCCESS en los 5 proyectos (club-commons 1.1.1: 90 tests) |
| 2 | `down -v` y `up --build -d --wait` | Los 7 contenedores *healthy* |
| 3 | Antes de empezar | El token de `club-servicio` pedido a `localhost:8180` desde la máquina sirve dentro del contenedor (elegibilidad de `socio.pleno`: 200). La columna `levantada_en` existe y acepta null. 0 `ERROR` en el log de ms-socios |
| 4 | `00-preparacion` | 401 `NO_AUTENTICADO` por el Gateway |
| 5 | `01-comision`, primera corrida, a mano | `05-suspender` se mandó dos veces por error: el socio quedó con dos suspensiones, porque un `POST` no es idempotente. La elegibilidad mostró el `hasta` más lejano (0012, punto 5; lo calcula `VigenciaSuspensiones`) |
| 6 | `01-comision`, entera con el Runner | Socio `c80b4b20-…`: alta 201 con `Location` exactamente `/api/socios/<id>` · alta repetida 409 `SOCIO_DUPLICADO` · el socio no se pisó · suspensión 201 sin `Location` · `DELETE` 204 · la suspensión sigue, sin vigencia y con `levantadaEn` · `/internal` por el Gateway, con token: 404 |
| 7 | Paso B (dentro del contenedor) | La elegibilidad de `c80b4b20-…` devolvió `suspendidoHasta: null`. En la base, `hasta` no cambió y `levantada_en` tiene valor |
| 8 | Paso C | `habilitado: false` con `?habilitacion=BASICA` antes de otorgar |
| 9 | `02-instructor`, con el Runner | Otorgar BASICA 201 · otra vez 200 con la misma · una sola habilitación |
| 10 | Paso D | Con BASICA, `habilitado: true`; con AVANZADA (control), `false`; una sola fila en la base |
| 11 | `03-socio` (`socio.pleno`), con el Runner | `/yo` 200 con su `sub` · sus inasistencias, suspensiones y habilitaciones 200 · las inasistencias de `socio.inicial` 403 · `GET /api/socios/{su id}` 403 |
| 12 | Paso E (Swagger, dentro del contenedor) | `/v3/api-docs` sin token: 200, las 16 operaciones con sus roles, título "ms-socios", `bearer-jwt`, `SuspensionPedido` con `desde` y `hasta` |
| 13 | Al final | 3 líneas `ERROR` en el log de ms-socios (sección 17). `down -v` |

**Pruebas de mutación.** Se rompió el código a propósito, de a una mutación, y se corrió la suite completa con `./mvnw clean test` (378 tests). Antes de cada una se guardó una copia del archivo; después se restauró, y `git diff --exit-code` sobre el archivo mutado salió sin cambios. Al final, `git status` quedó limpio. Ninguna mutación dejó todos los tests en verde.

| # | Mutación | Archivo | Qué falla |
|---|---|---|---|
| M1 | Sin `and #id == authentication.name` | `InasistenciaController` | 3: los dos 403 de SOCIO ajeno (llega 200) y `SwaggerDocumentacionTest` (roles) |
| M2 | Sin INSTRUCTOR en el `GET` | `SuspensionController` | 3: `ConsultasDeSocioIntegracionTest.lasSuspensionesSalenPorId…` (403), `conInstructorResponde200` y `SwaggerDocumentacionTest` |
| M3 | `isNew()` siempre `false` | `Socio` | 4: **`SocioIntegracionTest.unAltaRepetidaResponde409YNoPisa…` (409 → 201: la segunda alta pisa al socio)**, `SocioServiceTest.crearGuardaUnSocioNuevoYActivo` y dos de `SocioTest` |
| M4 | Sin `@Valid` en el alta | `SocioController` | 10 de `SocioControllerTest`: los 400 del alta llegan como 500, y el de VISITANTE como 403 |
| M5 | `levantar` sin el caso vencido | `Suspension` | 2 de `SuspensionTest`: en el `hasta` y vencida |
| M6 | Sin el `@Bean` del customizer | `SwaggerConfig` | 1: `SwaggerDocumentacionTest.cadaOperacionMuestraSusRoles…`. `SwaggerConfigTest` pasa, porque prueba el método estático |
| M7 | Sin `@PreAuthorize` en el `DELETE` | `SuspensionController` | 5: `levantarConOtroRolQueNoEsComision…` (4 casos, 403 → 204) y `SwaggerDocumentacionTest` |
| M8 | `@Query` sin `ORDER BY` sobre `findBySocioIdOrderByIdAsc` | `InasistenciaRepository` | 1: `ConsultasDeSocioIntegracionTest.lasInasistenciasSalenPorId…` (`$[0].id` 2 en lugar de 1) |
| M9 | Sin `@PostLoad` | `Socio` | 1 falla y 2 errores: `SocioIntegracionTest.unSocioGuardadoOLeidoDeLaBaseNoEsNuevo`, y `SocioBloqueoTest.guardarSocio` dos veces (`duplicate key … socio_pkey`) |
| M10 | `findById` en lugar de `buscarParaActualizar` | `HabilitacionService.otorgar` | 8 errores, todos en `HabilitacionServiceTest` |
| M11 | Sin `@JsonIgnore` | `SuspensionPedido` | 1: `SwaggerDocumentacionTest.elCuerpoDeLaSuspensionTieneSoloDesdeYHasta` |
| M12 | Sin `@AssertTrue` | `SuspensionPedido` | 3 de `SuspensionControllerTest`: los dos de `desdeAnteriorAHasta` y el de VISITANTE (400 → 403) |
| M13 | `Location` con `fromCurrentRequest()` | `SocioController` | 2: el del `@WebMvcTest` y el de `SocioIntegracionTest` (llega `http://localhost/api/socios/…`) |
| M14 | `estaVigente` sin `levantadaEn` | `Suspension` | 7: las tres de elegibilidad de `LevantarSuspensionIntegracionTest`, `SuspensionServiceTest.listarDeMapeaCada…` y tres de `SuspensionTest` |

**Notas sobre las mutaciones:**

- **M8 confirma el truco del `UPDATE`:** sin `ORDER BY`, PostgreSQL devolvió primero la fila que no se había tocado. Se mutó la consulta y no el nombre del método, para que el test con el repositorio simulado no se enterara.
- **M9 se detecta de dos maneras:** directamente, por el test de `isNew`, y de rebote, por `SocioBloqueoTest`. `deleteById` ignora una entidad que parece nueva, así que el socio no se borra y el alta del test siguiente choca con la clave primaria.
- **M10 la detectan solo los tests unitarios:** el simulado responde vacío a `findById`. `HabilitacionIntegracionTest` sigue pasando, porque ningún test manda dos pedidos al mismo tiempo (sección 17).

**Lo que no se probó:**

- **Dos pedidos reales al mismo tiempo:** los bloqueos de los `PATCH` y de `otorgar`, y dos altas del mismo socio a la vez.
- **La interfaz de Swagger en el navegador.** Se probó el `/v3/api-docs` de donde sale.
- **El `PUT` y los dos `PATCH` por el Gateway.** Los cubren `SocioIntegracionTest` y `SocioControllerTest`.
- **La base caída durante un pedido** (debería dar 500).

## 14. Configuración

- **Dependencias:** ninguna nueva. club-commons 1.1.1 llegó por develop (MR de B, decisión 0022).
- **Parámetros, variables de entorno, puertos y perfiles:** sin cambios.
- **Base:** una columna nueva, `suspension.levantada_en`, que crea `ddl-auto: update`.
- **Swagger en desarrollo:** `docker-compose.override.yml` local que publica el `8081`, y `http://localhost:8081/swagger-ui.html`. Sin el override: `docker compose … exec -T ms-socios curl -s http://localhost:8081/v3/api-docs`.
- **Comandos:**

```bash
cd ms-socios && ./mvnw clean test                                     # la suite (378)
docker compose -f docker-compose.yml -f docker-compose.demo.yml up --build -d --wait   # el demo
# después, la colección docs/pruebas/socios-publicos/ en Bruno (entorno demo); al final:
docker compose -f docker-compose.yml -f docker-compose.demo.yml down -v
```

## 15. Integración con el resto

- **Ofrece:** los endpoints públicos de ms-socios de A.5, con los cuerpos y códigos de la decisión 0023.
- **Cambia el contrato:** A.5 (INSTRUCTOR) y A.4 (`SUSPENSION_NO_ENCONTRADA`, `SOCIO_DUPLICADO`) en `docs/plan-v2.md`, y la nota del punto 5 en la 0012. Ningún servicio consume estos endpoints, así que no cambia el código de nadie.
- **Revisoras:** B y D, como dice la 0023. GitLab gratuito admite una sola revisora por MR: una es la asignada, la otra está mencionada con @, y el MR se fusiona con la aprobación de las dos.
- **En el MR de B (decisión 0022), commit de A (`96a6bf7`):** los tres tests de ms-socios y los dos ejemplos de `docs/contratos/socios.md` que cambiaron con commons 1.1.1. En este MR, los dos tests de categoría desconocida (`hasSize(0)`).
- **Para ms-observaciones:** la elegibilidad (A.3) no cambia de forma, pero ahora refleja la baja, la cuota, la categoría, las habilitaciones otorgadas y las suspensiones levantadas.
- **Usa:** `FranjaHoraria` y el manejador de errores de commons, y el bean `Clock`.
- **Para D (README):** las líneas 15 y 17 siguen diciendo que faltan los endpoints públicos y el `SociosClient`. El README tendría que explicar que dar de alta un socio lleva dos pasos (Keycloak y `POST /api/socios`) y nombrar la colección `docs/pruebas/socios-publicos/`.
- **No le corresponde:** crear usuarios en Keycloak, el Gateway, cancelar reservas por una baja o una suspensión.

## 16. Relación con el enunciado

- **"APIs documentadas con OpenAPI/Swagger, y la documentación representa la API efectivamente implementada":** `SwaggerDocumentacionTest` exige exactamente las 16 operaciones, sus roles (sacados del mismo `@PreAuthorize` que aplica el permiso) y sus códigos de éxito. Se comprobó también en el demo (sección 13).
- **"Keycloak, OIDC, JWT, Spring Security y roles":** la matriz de §9 implementada con `@PreAuthorize`, la propiedad "SOCIO si es él", y las mutaciones que la prueban.
- **"APIs REST con códigos coherentes y errores comunicados":** 201 con `Location`, 200, 204, 400, 401, 403, 404 y 409, con el ProblemDetail de commons y en el orden de la 0023.
- **"Persistencia relacional con estrategia explicada":** `Persistable` para un id asignado, el bloqueo de fila contra la pérdida de cambios, una columna en lugar de borrar, consultas ordenadas y claves foráneas dentro del esquema.
- **Criterio de A en el plan 3 ("ABM de socios, cuota, categoría y sanciones por COMISION; habilitaciones por INSTRUCTOR; Swagger"):** cumplido, con la prueba de punta a punta por el Gateway.

## 17. Limitaciones y pendientes

1. **La tercera línea `ERROR` del log no se confirmó.** Al final de la prueba de punta a punta, el log de ms-socios tenía 3 líneas `ERROR` (al empezar tenía 0). Se contaron, pero no se leyeron antes del `down -v`, y se perdieron con los contenedores. Dos se explican: en el log de los tests se ve que cada alta repetida deja una línea `ERROR` de Hibernate (`SqlExceptionHelper: duplicate key value violates unique constraint "socio_pkey"`), aunque la respuesta sea el 409 correcto, y hubo dos corridas de `03-alta-repetida`. **La tercera no se confirmó.** De todos modos, un 409 esperado deja ruido de nivel `ERROR` en el log. No se bajó el nivel de log de `SqlExceptionHelper`, porque también escondería los errores reales de la base, que son los que hay que ver.
2. **El customizer de Swagger está copiado de ms-equipamiento y no en commons:** commons tendría que depender de springdoc solo para esto, y ms-observaciones lo resolvió a mano con `@Operation`. Queda como candidato para commons.
3. **Los errores no están documentados en Swagger:** cada operación muestra sus códigos de éxito, no los 400, 401, 403, 404 y 409. Es la misma limitación que ms-equipamiento; los errores están en la sección 11.
4. **No hay tests con dos pedidos reales al mismo tiempo.** Los bloqueos se prueban con `verify` (M10 la detectan solo los tests unitarios) y con `SocioBloqueoTest` (documento 05).
5. **Dos `DELETE` de la misma suspensión a la vez:** gana el último, con unos milisegundos de diferencia en `levantadaEn`.
6. **La baja no cancela las reservas futuras:** el dominio no lo pide; R1 se controla al reservar, igual que con las suspensiones (R4).
7. **Se acepta una suspensión manual que ya terminó:** queda como registro y nunca está vigente (no cambia la 0023).
8. **Una habilitación repetida responde la primera por `id`** entre las que la incluyen.
9. **Los mensajes de dos commits ya pusheados dicen "0022":** `c3016bf` ("decisión 0022 de los endpoints públicos de ms-socios") y `f347e01` ("decisión 0022"). Se refieren a la que ahora es la **0023**; no se reescriben, porque ya están en el remoto.
10. **Con un enum desconocido en el cuerpo, `errores` va vacío** aunque se sabe qué campo falló. El nombre se podría sacar de `InvalidFormatException.getPath()` sin exponer detalles internos: es una sugerencia para B (commons).
11. **El título de Swagger dice "1.0.0" escrito a mano**, como en ms-equipamiento: si cambia la versión del `pom.xml`, hay que cambiarlo también.
12. **`HabilitacionIntegracionTest` solo comprueba que la fecha exista:** usa el reloj real, para compartir el contexto de `ArranqueTest`. El valor exacto lo prueba `HabilitacionServiceTest` con un `Clock` fijo.
13. **Un `POST` de suspensión no es idempotente:** mandarlo dos veces crea dos suspensiones (pasó en la prueba de punta a punta, por error). Es lo esperado según la 0023, pero COMISION tiene que revisar la lista antes de repetir un pedido.
14. **El alta lleva dos pasos** (Keycloak y ms-socios), y el README todavía no lo explica (sección 15, para D).
