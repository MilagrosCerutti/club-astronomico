# 10 · Crear y consultar noches
Autora: Trinidad Sivoff (A) · MR: pendiente · Estado: implementado y probado (1101 tests de ms-observaciones en verde) · Decisiones que usa: `0005-esqueleto-ms-observaciones.md` (punto 5), `0006-clientes-http-observaciones.md`, `0019-noche-consultas-y-quitar-equipo-acotado.md`, `0020-reserva-version.md` y `0024-noches-crear.md` (propuesta) · Menciona: `0017-reevaluacion-horaria.md` y `0022-revision-integracion-b.md`

## 1. Objetivo funcional

El club organiza noches públicas de observación. Hasta ahora la noche existía en la base, pero nadie podía crearla.

Con esta tarea:

- un instructor crea una noche con su horario, los equipos y el instructor a cargo de cada uno;
- antes de crearla, el sistema comprueba que falten al menos 48 horas, que los equipos funcionen y estén libres, y que ningún instructor tenga otra noche en ese horario;
- cualquier usuario autenticado puede ver las noches;
- un instructor puede pasar una noche a charla en el salón antes de que empiece.

Las inscripciones (tarea A.2) y el clima, los equipos que se rompen y el cierre de la noche (tarea A.3) quedan para después.

## 2. Relación con el dominio

- **Proceso D, paso 1:** crear la noche. Queda PROGRAMADA con su cupo calculado.
- **Proceso D, paso 4 (solo la parte manual):** el instructor la pasa a CHARLA antes de que empiece.
- **R18:** 48 h de anticipación, equipos operativos y libres, un instructor por equipo, un solo equipo por instructor en cada noche y ningún instructor en dos noches superpuestas, también si una está en CHARLA. El cupo es equipos × visitantes por equipo.
- **R17:** el equipo no puede tener una reserva activa ni otra noche programada en esa franja.
- **R19 y R20:** esta tarea deja listos sus datos en la entidad (`climaEvaluado`, `avisoClimaNoConfirmado`, `quitarEquipo`), pero no aplica las reglas.
- **Fallas (dominio §8):** si ms-equipamiento no responde, no se crea la noche y se devuelve 503.
- **Permisos (dominio §9):** crear y pasar a CHARLA es de INSTRUCTOR; consultar es de todos.
- **Anexo C.7:** un instructor repetido en la noche es 422; dos noches superpuestas con el mismo instructor son 409.

## 3. Responsabilidad arquitectónica

- **Por qué A y por qué ms-observaciones:** el plan (sección 3) le da a A el paquete `noche`, con el proceso D. Las noches se cruzan con las reservas por R17, que están en este servicio.
- **Qué se pide a otros, sin tocar su código:**
  - a B, el estado de cada equipo, por `EquipamientoClient.obtenerEquipo`;
  - a D, si el equipo tiene reservas activas, por `ReservaConsultas.equipoTieneReservaActiva`.
- **Respeta el grafo del plan (sección 1):** `NocheService` usa esas dos flechas y `NocheConsultas`, que es de A. No inyecta `ReservaService` porque, como dice el plan, "un componente solo inyecta los beans ajenos que figuran como flecha en este grafo", y de noches a reservas la única flecha es la de `ReservaConsultas`.
- **Lo que no le corresponde a esta tarea:**
  - las inscripciones: `Inscripcion` sigue provisoria (`0005-esqueleto-ms-observaciones.md`, punto 5);
  - R19, R20, el sitio por defecto y la finalización automática;
  - `SeguridadConfig`, que es de D;
  - decidir si los fakes se borran.

## 4. Decisiones de diseño

Lo que el plan y el dominio no definen está en `0024-noches-crear.md`.

### 4.1 Los controles al crear

| Tema | Alternativas | Elegida y por qué |
|---|---|---|
| Cuándo se controla | Guardar y después controlar | **Todo antes de guardar.** `NocheConsultas` no puede excluir una noche, así que después de guardar se encontraría a sí misma (`0019-noche-consultas-y-quitar-equipo-acotado.md`, Consecuencias) |
| Orden | Primero lo remoto | **Franja → 48 h → lista de equipos → ms-equipamiento → R17 → instructor** (0024, punto 2). Lo que se decide con los datos del pedido va primero, para no llamar a otro servicio en vano |
| `fin` igual o anterior a `inicio` | 422 `R18_NOCHE_INVALIDA` | **400 `VALIDACION`, igual que una reserva** (0024, punto 5). `NocheService` arma la `FranjaHoraria` como primer paso, y commons responde con `errores: []` (`0022-revision-integracion-b.md`, punto 4). Es un dato mal formado, no una regla |
| Noche sin equipos | Aceptarla; 400 | **422 `R18_NOCHE_INVALIDA`** (0024, punto 3). El cupo se calcula con los equipos, y R20 nunca deja una noche sin ellos. Si el campo `equipos` falta, es 400: es un error de formato |
| Equipo repetido | 400 | **422 `R18_NOCHE_INVALIDA`** (0024, punto 4), igual que un instructor repetido (Anexo C.7). El constructor de la entidad lo sigue rechazando como última defensa |
| Equipo inexistente o ms-equipamiento caído | Traducirlo en el servicio | **Lo lanza el cliente de B y no se traduce:** 404 `EQUIPO_NO_ENCONTRADO` o 503 (`0006-clientes-http-observaciones.md`, punto 5) |
| Quién hace los controles | La entidad | **`NocheService`.** La entidad no conoce el `Clock`, ni otros servicios, ni los parámetros |

### 4.2 Sin transacción durante las llamadas remotas

Si `crear` tuviera `@Transactional`, la conexión a PostgreSQL quedaría tomada mientras se espera a ms-equipamiento, que con reintentos puede tardar varios segundos por equipo. Se sigue el criterio de `0020-reserva-version.md`, punto 3: controles y llamadas sin transacción, y un solo `save` al final. El `save` guarda la noche y sus equipos de forma atómica, así que si algo falla antes, la base no cambia.

### 4.3 La entidad

| Tema | Alternativas | Elegida y por qué |
|---|---|---|
| Cupo | Calcularlo cada vez | **Se guarda.** Es un dato de la noche (dominio §4). Si cambia el parámetro, las noches ya creadas conservan su cupo |
| Cambios de estado | Setters; patrón State | **Métodos de la entidad, sin setters:** `pasarACharla()`, `finalizar()` y `quitarEquipo(equipoId)`. Sin State, porque el dominio dice que "la noche y la inscripción tienen pocos estados y transiciones simples, así que, igual que el equipo, se modelan con enums y validaciones, sin el patrón State" (§6, proceso D, último párrafo) |
| `climaEvaluado` al pasar a CHARLA a mano | Marcarlo | **No se marca:** nadie evaluó el clima, y R19 solo mira noches PROGRAMADAS |
| Cuánto baja el cupo en R20 | Pasar el parámetro al método | **`cupo / cantidad de equipos`** (0024, punto 10). Da lo que aportaba cada equipo al crear la noche, aunque el parámetro haya cambiado |
| Quitar el último equipo | Sacarlo y dejar la noche sin equipos | **El equipo queda registrado, la noche pasa a CHARLA y el cupo no baja** (R20 y Anexo C.7). En CHARLA ningún equipo cuenta para R17 |
| Columnas nuevas | `@ColumnDefault` en todas | **Default solo donde el valor es cierto:** `false` en los dos booleanos. Para `cupo` e `instructor_nombre` no hay un valor correcto, y las tablas están vacías porque hasta este MR no se podían crear noches |

### 4.4 Los endpoints

| Tema | Alternativas | Elegida y por qué |
|---|---|---|
| Dónde está la lógica | Agregar métodos a `NochePublicaService` | **Una clase nueva, `NocheService`** (0024, punto 1). `NochePublicaService` es el contrato del Anexo A.6 que usan D (reevaluación) y B (reasignación), y agrandarlo cambiaría un contrato que ellas consumen. Como consecuencia, `FakeNochePublicaService` no cambia |
| Pasar a CHARLA tarde | Controlar la hora primero | **Primero el estado (409), después la hora (422)** (0024, punto 7). Una noche FINALIZADA ya empezó: con la hora primero, nunca daría 409 |
| Quién pasa a CHARLA | Solo los instructores de la noche | **Cualquier INSTRUCTOR** (dominio §9) |
| Lista | Filtros y orden por fecha | **Sin filtros y por id,** como las demás listas del proyecto (0024, punto 9) |
| `confirmadas` y `enEspera` | Omitirlos | **0 hasta la tarea A.2:** el Anexo A.5 los pide y todavía no hay inscripciones |
| Swagger | El customizer de ms-socios | **Los roles a mano en `@Operation`,** como `ReservaController`: `SwaggerConfig` es de D |

## 5. Estructura de archivos

`…/` abrevia `ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/noche/`; los tests van en el mismo paquete bajo `src/test/java/`.

| Archivo | Nuevo o modificado | Responsabilidad |
|---|---|---|
| `…/NocheController.java` | Nuevo | Las cuatro rutas del Anexo A.5, con sus roles y Swagger |
| `…/NocheService.java` | Nuevo | Crear con los controles de R17 y R18, listar, consultar y pasar a CHARLA |
| `…/NochesProperties.java` | Nuevo | Lee los parámetros de `noches.yml` |
| `…/NochePublica.java` | Modificado | Agrega cupo, indicadores de clima y transiciones sin setters. Ya no hay un constructor que reciba el estado |
| `…/EquipoAsignado.java` | Modificado | Agrega `instructorNombre` |
| `…/NochePublicaRepository.java` | Modificado | Agrega `findAllByOrderByIdAsc` |
| `…/dto/NochePedido.java`, `EquipoNochePedido.java` | Nuevos | Cuerpo de `POST /api/noches` y su validación |
| `…/dto/NocheDTO.java`, `EquipoNocheDTO.java` | Nuevos | Respuesta del Anexo A.5 |
| `ms-observaciones/src/main/resources/noches.yml` | Modificado | Valores del Anexo A.7 y cupo chico en `demo` |
| `docs/decisiones/0024-noches-crear.md` | Nuevo | Lo que el plan y el dominio no definen |
| `docs/plan-v2.md` | Modificado | Solo la fila del 422 del Anexo A.4 (`0024-noches-crear.md`, Consecuencias) |
| test: `NocheControllerTest`, `NocheServiceCrearTest`, `NocheServiceCharlaTest`, `NocheServiceConsultasTest`, `NocheServicePersistenciaTest`, `NocheFlujoTest`, `NochePublicaTest`, `NochesPropertiesTest` | Nuevos | Sección 13 |
| test: `NochesDePrueba` | Nuevo | Arma una noche en cualquier estado pasando por las transiciones reales |
| test: `NochePublicaPersistenciaTest` | Modificado | 8 casos nuevos (de 11 a 19) |
| test: `NocheConsultasImplTest`, `NochePublicaServiceImplTest` | Modificados | Adaptados a los constructores nuevos, sin casos nuevos |
| `docs/integrantes/a/10-noches-crear.md` | Nuevo | Este documento |

## 6. Explicación del código

**`NocheController`**
- **Por qué existe:** expone las rutas del Anexo A.5. Solo controla el rol, con `@PreAuthorize`; las reglas son de `NocheService`.
- **`crear`:** valida el cuerpo con `@Valid` y responde 201 con `Location: /api/noches/{id}`.
- **Quién lo llama:** el Gateway, que enruta `/api/noches/**` (Anexo A.1).

**`NocheService`** (la llama `NocheController`)
- **Por qué existe:** junta los controles que necesitan el `Clock`, otros servicios y los parámetros, que la entidad no conoce. Va aparte de `NochePublicaService` (sección 4.4).
- **`crear`:** arma la `FranjaHoraria`, hace los controles en el orden de `0024-noches-crear.md`, punto 2, y guarda con un solo `save`. No tiene `@Transactional` (sección 4.2).
- **`controlarAnticipacion`:** calcula el límite con el `Clock` y rechaza con `isBefore`, así que 48 h exactas pasan.
- **`controlarLista`:** rechaza la lista vacía, un equipo repetido y un instructor repetido, sin llamar a nadie.
- **`controlarOperativo`, `controlarEquipoLibre` y `controlarInstructorLibre`:** cada uno recorre todos los equipos antes de pasar al siguiente. Por eso, un equipo roto se informa antes que un equipo ocupado, aunque este venga primero en la lista.
- **`listar` y `consultar`:** con `@Transactional(readOnly = true)`, y arman el DTO adentro. En `consultar` hace falta porque los equipos son LAZY y `open-in-view` está apagado. En `listar` los trae el `@EntityGraph` (sección 13, mutación 29).
- **`pasarACharla`:** con `@Transactional` y sin `save`: la entidad está administrada, y Hibernate guarda el cambio al confirmar. Mira la hora solo si la noche está PROGRAMADA (`0024-noches-crear.md`, punto 7).
- **`aDTO`:** pasa 0 en `confirmadas` y `enEspera`, que es el valor real hasta la tarea A.2.

**`NochePublica`** (entidad)
- **Constructor:** nace PROGRAMADA y calcula `cupo = equipos × visitantes por equipo`. Rechaza con `IllegalArgumentException` la lista vacía, los visitantes en 0 o menos y un equipo repetido. Son una última defensa: `NocheService` ya lo controló, salvo los visitantes, que vienen de la configuración.
- **`pasarACharla()`:** solo desde PROGRAMADA. No mira la hora, porque R19 y R20 no la necesitan.
- **`finalizar()` y `quitarEquipo(equipoId)`:** todavía no las llama el código de producción. Quedan listas para la tarea A.3, y están probadas en `NochePublicaTest`.
- **`getEquipos()`:** devuelve una copia que no se puede modificar, así los equipos cambian solo por los métodos de la entidad.

**`EquipoAsignado`** (`@Embeddable`): un equipo con su instructor. Es un valor sin identidad, que solo existe dentro de su noche. Lo arma `NocheService` a partir del pedido.

**`NochesProperties`:** un record con `@ConfigurationProperties("noches")`, que registra `@ConfigurationPropertiesScan` (decisión `0005-esqueleto-ms-observaciones.md`, punto 8). Lo inyecta `NocheService`.

**`NochePedido` y `EquipoNochePedido`:** el cuerpo del `POST`. `equipos` lleva `@NotNull` y no `@NotEmpty`, porque una lista vacía está bien formada y lo que no cumple es R18. El `@Size(max = 255)` es el largo de la columna.

**`NocheDTO.desde`:** lo llama `NocheService.aDTO`. Ordena los equipos por `equipoId`, para que la respuesta sea siempre igual.

**`NochePublicaRepository.findAllByOrderByIdAsc`:** lo llama `listar`. El `@EntityGraph` trae los equipos en la misma consulta; sin él, habría una consulta más por noche.

## 7. Flujo de ejecución

`POST /api/noches` con todo en orden:

```mermaid
sequenceDiagram
  participant I as Instructor
  participant G as Gateway
  participant F as Filtro JWT
  participant C as NocheController
  participant S as NocheService
  participant E as EquipamientoClient (B)
  participant R as ReservaConsultas (D)
  participant N as NocheConsultas
  participant B as PostgreSQL
  I->>G: POST /api/noches con JWT
  G->>F: enruta a ms-observaciones
  F->>C: token válido
  C->>C: @Valid y después hasRole('INSTRUCTOR')
  C->>S: crear(pedido)
  S->>S: franja, 48 h y lista de equipos
  loop cada equipo
    S->>E: obtenerEquipo(equipoId)
    E-->>S: OPERATIVO
  end
  loop cada equipo
    S->>R: equipoTieneReservaActiva
    R-->>S: false
    S->>N: equipoComprometido
    N-->>S: false
  end
  loop cada instructor
    S->>N: instructorComprometido
    N-->>S: false
  end
  S->>B: save (noche y equipos)
  B-->>S: noche con id
  S-->>C: NocheDTO
  C-->>I: 201 con Location
```

El primer control que falla corta el flujo y responde su error (sección 11). Como el `save` es lo último, en ese caso la base no cambia.

`POST /api/noches/{id}/charla`: `hasRole('INSTRUCTOR')` → `NocheService.pasarACharla` abre la transacción → busca la noche → si está PROGRAMADA, controla que no haya empezado → `NochePublica.pasarACharla()` → al confirmar se guarda → 200 con el `NocheDTO`.

`GET /api/noches` y `GET /api/noches/{id}`: `isAuthenticated()` → `NocheService` lee en una transacción de solo lectura → 200 con el DTO.

## 8. Interacciones

| Con quién | Qué se pide | Token | Si falla |
|---|---|---|---|
| ms-equipamiento (B) | `GET /internal/equipos/{id}` por `EquipamientoClient.obtenerEquipo`, una vez por equipo | El JWT de la persona: `TokenInterceptor` lo reenvía en los GET con persona autenticada. El Anexo A.3 admite cualquier rol | 404 → `EQUIPO_NO_ENCONTRADO`. Caída o circuito abierto → 503, y no se crea la noche (dominio §8) |
| D, por `ReservaConsultas` | `equipoTieneReservaActiva(equipoId, franja, null)` | No aplica: mismo servicio | Lo que lance la consulta a la base |
| `NocheConsultas` (A) | `equipoComprometido` e `instructorComprometido` | No aplica | Lo que lance la consulta a la base |
| PostgreSQL | Un `save` al crear; lecturas y un `UPDATE` en los demás casos | Esquema `observaciones` | La noche no se crea, o el cambio no se guarda |

- **Reintentos con ms-equipamiento:** instancia `equipamiento` de `clientes.yml`: 4 intentos, esperas que suman 3,5 s, y 3 s de timeout por intento. Un 404 no se reintenta. Durante esas esperas no hay ninguna transacción abierta (sección 4.2).
- **Keycloak:** esta tarea no lo llama. El token ya llega firmado, y el `sub` y el nombre del instructor no se validan contra Keycloak (dominio §4).
- **Efecto sobre D y B desde este MR:** como ya pueden existir noches, `NocheConsultas` empieza a encontrarlas. Una reserva nueva choca con una noche PROGRAMADA (R17), y la reasignación de B descarta a un equipo candidato comprometido. Ninguna de las dos cambió su código.

## 9. Persistencia

**Tabla `noche_publica`**

| Columna | Tipo Java | Detalle |
|---|---|---|
| `id` | `Long` | Identidad generada por la base |
| `inicio`, `fin` | `Instant` | `getFranja()` arma la `FranjaHoraria`, que no es JPA (plan, sección 2.1) |
| `estado` | `EstadoNoche` | Como texto |
| `cupo` | `int` | Nueva. Se guarda (sección 4.3) |
| `clima_evaluado`, `aviso_clima_no_confirmado` | `boolean` | Nuevas, con default `false`. Sin uso hasta R19 (tarea A.3) |

**Tabla `noche_equipo`** (`@ElementCollection`, LAZY): `noche_id`, `equipo_id`, `instructor_sub` y la nueva `instructor_nombre`.

- **Sin clave foránea a los equipos:** están en otro servicio (plan, sección 2.1).
- **Sin restricción única `(noche_id, equipo_id)`:** el equipo repetido se rechaza antes de guardar (`0019-noche-consultas-y-quitar-equipo-acotado.md`, Alternativas).
- **Consulta nueva:** solo `findAllByOrderByIdAsc`. Las de R17 y R18 ya existían (documento 06).
- **Columnas nuevas con `ddl-auto: update`:** los dos booleanos tienen default para que el `ALTER` funcione aunque haya filas. `cupo` e `instructor_nombre` no lo tienen, porque no hay un valor correcto: hasta este MR no se podían crear noches (sección 4.3).

| Operación | Transacción |
|---|---|
| `crear` | Ninguna durante los controles. La del `save`, corta, guarda la noche y sus equipos de forma atómica |
| `listar`, `consultar` | Solo lectura |
| `pasarACharla` | Una transacción corta, sin llamadas remotas |

## 10. Validaciones y reglas

| Control | Regla | Dónde | Si no se cumple |
|---|---|---|---|
| Campos obligatorios y largo máximo | `0024-noches-crear.md`, punto 12 | `NochePedido`, `EquipoNochePedido` | 400 |
| `fin` posterior a `inicio` | `0024-noches-crear.md`, punto 5 | `FranjaHoraria` (commons), primer paso de `NocheService.crear` | 400 |
| `inicio >= ahora + 48 h` | R18 | `NocheService.controlarAnticipacion` | 422 |
| Al menos un equipo | `0024-noches-crear.md`, punto 3 | `NocheService.controlarLista` | 422 |
| Sin equipos repetidos | `0024-noches-crear.md`, punto 4 | `NocheService.controlarLista` y el constructor de `NochePublica` | 422 |
| Un equipo por instructor en la noche | R18 y Anexo C.7 | `NocheService.controlarLista` | 422 |
| Cada equipo existe y está OPERATIVO | R18 | `NocheService.controlarOperativo` | 404, 422 o 503 |
| Sin reserva activa en la franja | R17 | `NocheService.controlarEquipoLibre` | 409 |
| Sin otra noche PROGRAMADA con ese equipo | R17 | `NocheService.controlarEquipoLibre` | 409 |
| Instructor sin otra noche superpuesta, también en CHARLA | R18 y Anexo C.7 | `NocheService.controlarInstructorLibre` | 409 |
| Cupo = equipos × visitantes por equipo | R18 | Constructor de `NochePublica` | No aplica |
| `visitantesPorEquipo > 0` | `NochesProperties` no lo valida (sección 17) | Constructor de `NochePublica` | 500 |
| Pasar a CHARLA solo desde PROGRAMADA | `0024-noches-crear.md`, punto 7 | `NochePublica.pasarACharla` | 409 |
| Pasar a CHARLA antes del inicio (`ahora < inicio`) | R18 y `0024-noches-crear.md`, puntos 6 y 7 | `NocheService.pasarACharla` | 422 |
| Roles | Dominio §9 y Anexo A.5 | `@PreAuthorize` en `NocheController` | 401 o 403 |

La superposición es la de `FranjaHoraria.seSuperpone`, semiabierta: dos franjas contiguas no chocan. R19 y R20 no se aplican todavía (sección 2).

## 11. Manejo de errores

Las excepciones las traduce `ManejadorGlobalErrores` de commons. El 401 lo responde `RespuestasSeguridad`, desde el filtro. El `type` termina en el sufijo de la columna "Tipo".

| Caso | HTTP y `codigo` | Tipo y campo extra | `detail` |
|---|---|---|---|
| Falta un campo, o está en blanco o es demasiado largo | 400 `VALIDACION` | `validacion`, `errores` con el campo | "Hay datos inválidos en el pedido" |
| `fin` igual o anterior a `inicio` | 400 `VALIDACION` | `validacion`, `errores: []` | "El inicio de la franja (…) tiene que ser anterior al fin (…)" |
| JSON mal formado | 400 `VALIDACION` | `validacion`, `errores: []` | "El cuerpo del pedido no se puede leer" |
| Sin token o token inválido | 401 `NO_AUTENTICADO` | `no-autenticado` | "Se requiere un token válido para acceder a este recurso" |
| Rol insuficiente | 403 `PROHIBIDO` | `prohibido` | "No tiene permiso para realizar esta operación" |
| Noche inexistente | 404 `NOCHE_NO_ENCONTRADA` | `no-encontrado` | "No existe la noche 99" |
| Equipo inexistente | 404 `EQUIPO_NO_ENCONTRADO` | `no-encontrado` | "No existe el equipo 3" |
| Equipo con reserva activa | 409 `SOLAPAMIENTO` | `conflicto` | "El equipo 3 tiene una reserva activa en esa franja" |
| Equipo en otra noche PROGRAMADA | 409 `SOLAPAMIENTO` | `conflicto` | "El equipo 3 está en otra noche pública en esa franja" |
| Instructor en otra noche superpuesta | 409 `SOLAPAMIENTO` | `conflicto` | "El instructor ya está en otra noche que se superpone con esa franja" |
| Pasar a CHARLA una noche que no está PROGRAMADA | 409 `TRANSICION_INVALIDA` | `conflicto` | "No se puede pasar a CHARLA: la noche está FINALIZADA" |
| Menos de 48 h | 422 `R18_NOCHE_INVALIDA` | `regla-negocio`, `regla: "R18"` | "La noche se crea con al menos 48 h de anticipación" |
| Sin equipos | 422 `R18_NOCHE_INVALIDA` | `regla-negocio`, `regla: "R18"` | "La noche necesita al menos un equipo" |
| Equipo repetido | 422 `R18_NOCHE_INVALIDA` | `regla-negocio`, `regla: "R18"` | "Un equipo no puede estar dos veces en la misma noche" |
| Instructor con dos equipos | 422 `R18_NOCHE_INVALIDA` | `regla-negocio`, `regla: "R18"` | "Un instructor tiene a cargo un solo equipo por noche" |
| Equipo no operativo | 422 `R18_NOCHE_INVALIDA` | `regla-negocio`, `regla: "R18"` | "El equipo 3 no está operativo" |
| Pasar a CHARLA después del inicio | 422 `R18_NOCHE_INICIADA` | `regla-negocio`, `regla: "R18"` | "La noche ya empezó: no se puede pasar a charla" |
| ms-equipamiento no responde | 503 `SERVICIO_NO_DISPONIBLE` | `servicio-no-disponible` | "ms-equipamiento no está disponible" |

Tres ejemplos completos; los demás casos cambian solo los valores de la tabla:

```json
{
  "type": "https://club-astronomico.local/errores/validacion",
  "title": "Datos de entrada inválidos",
  "status": 400,
  "detail": "Hay datos inválidos en el pedido",
  "instance": "/api/noches",
  "codigo": "VALIDACION",
  "errores": [ { "campo": "equipos[0].instructorSub", "mensaje": "El instructor es obligatorio" } ]
}
```

```json
{
  "type": "https://club-astronomico.local/errores/regla-negocio",
  "title": "Regla de negocio violada",
  "status": 422,
  "detail": "La noche se crea con al menos 48 h de anticipación",
  "instance": "/api/noches",
  "codigo": "R18_NOCHE_INVALIDA",
  "regla": "R18"
}
```

```json
{
  "type": "https://club-astronomico.local/errores/conflicto",
  "title": "Conflicto con el estado actual",
  "status": 409,
  "detail": "El instructor ya está en otra noche que se superpone con esa franja",
  "instance": "/api/noches",
  "codigo": "SOLAPAMIENTO"
}
```

Los ejemplos se armaron leyendo el código (`Problemas`, `ManejadorGlobalErrores`, `NocheService` y `NochePublica`). Los tests comprueban el status, el `codigo`, la `regla` y el campo de `errores`, pero no comparan el JSON de error entero.

Los `@Size` no tienen mensaje propio, así que en `errores` sale el mensaje por defecto de Bean Validation.

## 12. Seguridad

| Ruta | Permiso | Cómo |
|---|---|---|
| `GET /api/noches`, `GET /api/noches/{id}` | Cualquier usuario autenticado | `isAuthenticated()` |
| `POST /api/noches`, `POST /api/noches/{id}/charla` | INSTRUCTOR | `hasRole('INSTRUCTOR')` |

- **Sin control de propiedad:** cualquier INSTRUCTOR pasa a CHARLA cualquier noche (dominio §9).
- **El cuerpo se valida antes que el rol.** Spring valida al armar los argumentos, antes del método donde actúa `@PreAuthorize`. Un SOCIO con un cuerpo inválido recibe 400 y no 403 (`elCuerpoInvalidoSeControlaAntesQueElRol`).
- **`instructorSub` e `instructorNombre` los carga quien crea la noche,** sin validarlos contra Keycloak (dominio §4). Salen en los GET, porque el Anexo A.5 los pide.
- **Sin endpoints internos nuevos.** `SeguridadConfig` es de D y no cambió.

## 13. Pruebas

**1101 tests de ms-observaciones, todos en verde** (`cd ms-observaciones && ./mvnw clean test`). Docker tiene que estar corriendo: los tests de persistencia levantan PostgreSQL 17 con Testcontainers.

Esta rama agrega **115 casos** respecto de develop:

| Clase | Casos | Cómo | Qué prueba |
|---|---|---|---|
| `NocheControllerTest` | 48 | `@WebMvcTest`, servicio simulado | Rutas, roles, validación, 401 y 403, JSON del Anexo A.5 y `codigo` de cada error |
| `NocheServiceCrearTest` | 21 | Mockito y `Clock` fijo | Orden de los controles, bordes de 48 h, que no se guarde si algo falla y el cupo |
| `NochePublicaTest` | 14 | Sin Spring | Transiciones, `quitarEquipo` y el cupo |
| `NochePublicaPersistenciaTest` | +8 (de 11 a 19) | `@DataJpaTest` y PostgreSQL | Cupo, indicadores de clima, visitantes en 0 o negativos y la lista por id con sus equipos |
| `NocheServiceCharlaTest` | 7 | Mockito y `Clock` fijo | Primero el estado y después la hora, un minuto antes y justo al inicio |
| `NocheServicePersistenciaTest` | 7 | `@DataJpaTest` con `NocheConsultasImpl` real | R17 y R18 contra la base: CHARLA, FINALIZADA y noches contiguas |
| `NocheFlujoTest` | 5 | `@SpringBootTest`, perfil `fake` y PostgreSQL | Transacciones reales, sin transacción durante la llamada remota, 503 y Swagger |
| `NocheServiceConsultasTest` | 3 | Mockito | Listar y consultar |
| `NochesPropertiesTest` | 2 | Lee el `noches.yml` real | Valores del Anexo A.7 y perfil `demo` |

`NocheConsultasImplTest` y `NochePublicaServiceImplTest` se adaptaron a los constructores nuevos, sin casos nuevos.

**Valores límite:** 48 h exactas pasan y un segundo menos no; a la hora exacta del inicio ya no se pasa a CHARLA y un minuto antes sí; `fin` igual a `inicio`; noches contiguas que no chocan; visitantes en 0 y en -1; más de 255 caracteres en `instructorSub` y en `instructorNombre`.

**Pruebas de mutación.** Se rompió el código a propósito, de a una mutación, sobre `dec0be9` y con 1101 tests, antes de traer develop con los MR !54 (traceId) y !55 (seguridad de ms-equipamiento), que no tocan noches. Después de traer develop, la suite siguió en verde. Cada vuelta atrás se verificó con `git diff --exit-code`, y al terminar `git status` estaba limpio. Las mutaciones de `NocheConsultasImpl` están en el documento 06.

| # | Archivo | Mutación | Resultado |
|---|---|---|---|
| 1 | `NocheService:57` | Control de 48 h antes de armar la franja | Muere. 1 falla: `NocheServiceCrearTest.conFranjaInvalidaYMenosDe48HorasEs400SinLlamarANadie` |
| 2 | `NocheService:62-63` | `controlarLista` después de ms-equipamiento | Muere. 2 fallas, `NocheServiceCrearTest`: `equipoRepetidoEs422`, `unInstructorConDosEquiposEs422` |
| 3 | `NocheService:63-64` | R17 antes de ms-equipamiento | Muere. 2 fallas: `NocheServiceCrearTest.equipoNoOperativoEs422` (2 casos) |
| 4 | `NocheService:64-65` | Instructor antes de R17 | Muere. 1 falla: `NocheServiceCrearTest.elEquipoOcupadoSeInformaAntesQueElInstructor` |
| 5 | `NocheService:64-67` | `save` antes de R17 y del instructor | Muere. 6 fallas, `NocheServiceCrearTest`: `equipoConReservaEs409`, `equipoEnOtraNocheEs409`, `instructorSuperpuestoEs409`, `elSegundoEquipoConReservaTambienRechaza`, `elSegundoInstructorSuperpuestoTambienRechaza`, `elEquipoOcupadoSeInformaAntesQueElInstructor`. 4 errores, `NocheServicePersistenciaTest`: `instructorConUnaNocheFinalizadaSuperpuestaSeCrea`, `elEquipoDeUnaNocheEnCharlaEstaLibre`, `unaNocheContiguaNoChoca`, `guardaLaNocheConElNombreDelInstructor` |
| 6 | `NocheService:57` | Si `fin` no es posterior a `inicio`, usar `inicio` + 3 h | Muere. 3 fallas, `NocheServiceCrearTest`: `conFinIgualOAnteriorAlInicioEs400SinLlamarANadie` (2 casos), `conFranjaInvalidaYMenosDe48HorasEs400SinLlamarANadie` |
| 7 | `NocheService:103` | Restar 1 segundo al límite de 48 h | Muere. 1 falla: `NocheServiceCrearTest.conUnSegundoMenosDe48HorasSeRechaza` |
| 8 | `NocheService:104` | `isBefore(limite)` → `!isAfter(limite)` | Muere. 1 error: `NocheServiceCrearTest.conExactamente48HorasSeCrea` |
| 9 | `NocheService:111` | Sin control de lista vacía | Muere. 1 falla: `NocheServiceCrearTest.sinEquiposEs422SinLlamarANadie` |
| 10 | `NocheService:114` | Sin control de equipo repetido | Muere. 1 falla: `NocheServiceCrearTest.equipoRepetidoEs422` |
| 11 | `NocheService:63` | Sin control de ms-equipamiento | Muere. 7 fallas. `NocheServiceCrearTest`: `equipoInexistenteEs404YNoGuarda`, `equipoNoOperativoEs422` (2 casos), `equipamientoCaidoEs503YNoGuarda`, `elSegundoEquipoNoOperativoTambienRechaza`. `NocheFlujoTest`: `crearNoTieneTransaccionAbiertaDuranteLaLlamadaRemota`, `conEquipamientoCaidoNoSeCreaLaNoche` |
| 12 | `NocheService:131` | R17 sin mirar reservas | Muere. 3 fallas, `NocheServiceCrearTest`: `equipoConReservaEs409`, `elSegundoEquipoConReservaTambienRechaza`, `elEquipoOcupadoSeInformaAntesQueElInstructor` |
| 13 | `NocheService:134` | R17 sin mirar otras noches | Muere. 2 fallas: `NocheServiceCrearTest.equipoEnOtraNocheEs409`, `NocheServicePersistenciaTest.equipoEnOtraNocheProgramadaEs409` |
| 14 | `NocheService:65` | Sin control del instructor | Muere. 4 fallas. `NocheServiceCrearTest`: `instructorSuperpuestoEs409`, `elSegundoInstructorSuperpuestoTambienRechaza`. `NocheServicePersistenciaTest`: `instructorConOtraNocheProgramadaSuperpuestaEs409`, `instructorConOtraNocheEnCharlaSuperpuestaEs409` |
| 15 | `NocheService:56` | Agregar `@Transactional` a `crear` | Muere. 1 falla: `NocheFlujoTest.crearNoTieneTransaccionAbiertaDuranteLaLlamadaRemota` |
| 16 | `NocheService:76` | Sin `@Transactional(readOnly = true)` en `consultar` | Muere. 1 falla: `NocheFlujoTest.crearConsultarYListarContraLaBaseReal` |
| 17 | `NochePublicaRepository:16` | Sin `@EntityGraph` | Muere. 1 falla: `NochePublicaPersistenciaTest.listarOrdenaPorIdYTraeLosEquipos` |
| 18 | `NocheService:89` | `/charla` mira la hora sin mirar el estado | Muere. 2 fallas: `NocheServiceCharlaTest.unaNocheNoProgramadaYaEmpezadaEs409` (2 casos) |
| 19 | `NocheService:89` | `!isBefore(inicio)` → `isAfter(inicio)` | Muere. 1 falla: `NocheServiceCharlaTest.justoAlInicioEs422` |
| 20 | `NochePublica:85` | `visitantesPorEquipo <= 0` → `< 0` | Muere. 1 falla: `NochePublicaPersistenciaTest.noSeCreaConVisitantesEnCeroONegativo` (caso 0) |
| 21 | `NochePublica:122` | `quitarEquipo` sin `exigirProgramada` | Muere. 1 falla: `NochePublicaTest.enCharlaConDosEquiposNoSeQuitaNingunoYElCupoNoCambia` |
| 22 | `NochePublica:123` | `quitarEquipo` sin el retorno si el equipo no está | Muere. 1 falla: `NochePublicaTest.quitarUnEquipoQueNoEstaNoHaceNada` |
| 23 | `NochePublica:126` | Último equipo: `size() == 1` → `== 0` | Muere. 1 falla: `NochePublicaTest.alQuitarElUltimoEquipoPasaACharlaYElCupoNoBaja` |
| 24 | `NochePublica:130` | `cupo -= cupo / equipos.size()` → `cupo -= 8` | Muere. 1 falla: `NochePublicaTest.elCupoBajaLoQueAportoElEquipo` |
| 25 | `NocheController:59` | `Location` sin el id | Muere. 1 falla: `NocheControllerTest.crearResponde201ConLocationYElJsonDelAnexoA5` |
| 26 | `NocheController:53 y 63` | Los dos POST con `isAuthenticated()` | Muere. 6 fallas, `NocheControllerTest`: `conOtroRolCrearEs403` (3 casos), `conOtroRolCharlaEs403` (3 casos) |
| 27 | `NocheController:38 y 46` | Sin `isAuthenticated()` en los GET | Sobrevive (esperada) |
| 28 | `NochePublica:54 y 58` | Sin los dos `@ColumnDefault` | Sobrevive (esperada) |
| 29 | `NocheService:71` | Sin `@Transactional(readOnly = true)` en `listar` | Sobrevive (esperada) |
| 30 | `NocheService:86` | Sin `@Transactional` en `pasarACharla` | Muere. 1 falla: `NocheFlujoTest.pasarACharlaQuedaGuardadoEnLaBase` |
| 31 | `EquipoNochePedido:10 y 11` | Sin `@NotBlank` en los dos campos | Muere. 6 fallas, `NocheControllerTest`: `unInstructorEnBlancoEs400ConElCampo` (4 casos), `unEquipoIncompletoEs400ConElCampo` (casos `instructorSub` e `instructorNombre`) |
| 32 | `EquipoNochePedido:11` | Sin `@Size` en `instructorNombre` | Muere. 1 falla: `NocheControllerTest.unInstructorDeMasDe255CaracteresEs400` |
| 33 | `EquipoNochePedido:10` | Sin `@Size` en `instructorSub` | Muere. 1 falla: `NocheControllerTest.unInstructorSubDeMasDe255CaracteresEs400` |
| 34 | `NochePublica:95` | Cupo inicial sin multiplicar por equipos | Muere. 12 fallas. `NochePublicaTest`: `desdeProgramadaPasaACharla`, `quitarUnEquipoBajaElCupoYLoSaca`, `quitarDosEquiposSeguidosBajaElCupoCadaVez`, `elCupoBajaLoQueAportoElEquipo`, `quitarUnEquipoQueNoEstaNoHaceNada`, `enCharlaConDosEquiposNoSeQuitaNingunoYElCupoNoCambia`. `NochePublicaPersistenciaTest`: `guardaElCupoYLosIndicadoresDeClima`, `elCupoEsEquiposPorVisitantes` (2 casos). `NocheServiceCrearTest`: `creaLaNocheProgramadaConSuCupoYDevuelveElDTO`, `usaLosVisitantesPorEquipoDelParametro`. `NocheFlujoTest`: `crearConsultarYListarContraLaBaseReal` |
| 35 | `NochePublica:104` | `pasarACharla()` marca `climaEvaluado` | Muere. 2 fallas, `NochePublicaTest`: `desdeProgramadaPasaACharla`, `alQuitarElUltimoEquipoPasaACharlaYElCupoNoBaja` |
| 36 | `NochePublica:109` | `finalizar()` permitido desde FINALIZADA | Muere. 1 falla: `NochePublicaTest.unaNocheFinalizadaNoSeVuelveAFinalizar` |
| 37 | `NochePublicaRepository:17` | Listado por id descendente | Muere. 1 falla: `NochePublicaPersistenciaTest.listarOrdenaPorIdYTraeLosEquipos` |
| 38 | `NocheController:66-68` | `/charla` responde 204 sin cuerpo | Muere. 2 fallas: `NocheControllerTest.charlaResponde200ConElDTO`, `NocheFlujoTest.pasarACharlaQuedaGuardadoEnLaBase` |
| 39 | `EquipoNochePedido:10 y 11` | `@NotBlank` → `@NotNull` en los dos campos | Muere. 4 fallas: `NocheControllerTest.unInstructorEnBlancoEs400ConElCampo` (4 casos) |

**Las tres que sobreviven a propósito:**

- **27, sin `isAuthenticated()` en los GET.** Lo cubre `anyRequest().authenticated()` de `SeguridadConfig`: sin token sigue siendo 401. La anotación se deja porque el Anexo A.5 define ese permiso para estas rutas.
- **28, sin los `@ColumnDefault`.** Testcontainers crea la base de cero, y el default solo actúa en un `ALTER` sobre una tabla con filas, que no se probó (ver "No probado").
- **29, sin `@Transactional(readOnly = true)` en `listar`.** Sobrevive porque los equipos los trae el `@EntityGraph`, así que `listar` no depende de la transacción para leerlos. Se deja por dos razones: queda igual que `consultar`, y si se saca el `@EntityGraph`, `listar` sigue funcionando con una consulta más por noche. Además, `readOnly` evita el dirty checking frente a un `@Transactional` común.

**Notas sobre las que mueren:**

- **1, 21, 33 y 39 sobrevivían en la primera corrida** (1094 tests, sin los tests nuevos). Se agregaron los tests en `dec0be9`, y ahora mueren.
- **7:** en la lista inicial restaba 1 minuto, porque el test usaba 47 h 59 m. Antes de correrla, se cambió el test a 48 h menos 1 segundo (`conUnSegundoMenosDe48HorasSeRechaza`) y la mutación a 1 segundo.
- **30:** muere por `LazyInitializationException` al armar el DTO (confirmado en el log), no por la comprobación de que quedó guardado.
- **33 y 39:** el 500 sale del mock del servicio, que devuelve `null`, y del `NullPointerException` en `NocheController:59`, no de la base.
- **Dos corridas fallaron por Testcontainers/Ryuk (Docker)** y no se cuentan.

**Prueba manual por el Gateway (08/11/2026).** Stack levantado con el perfil `demo` y tokens obtenidos por Authorization Code + PKCE con un script fuera del repo, sobre `912ee6b`. Desde ese commit, el código de noches solo cambió en un comentario.

| Pedido | Resultado |
|---|---|
| Crear una noche como instructor | 201 con cupo 4 |
| Repetirla con los mismos equipos | 409 `SOLAPAMIENTO` por el equipo, con la consulta real |
| Crear como socio | 403 `PROHIBIDO` |
| Pasar la noche a CHARLA | 200 |
| Repetir la creación con la noche en CHARLA | 409 por el instructor: los equipos quedan libres |

Al final, 0 líneas `ERROR` en el log, y el stack se bajó con `down -v`.

**No probado:**

- **El `ALTER` sobre un volumen existente:** las tablas de noches siempre estuvieron vacías.
- **El 500 que daría en producción un `instructorSub` de más de 255 caracteres sin `@Size`.** Lo evita la validación, y el test detecta la mutación 33 por el mock, no por la base.

## 14. Configuración

| Clave (`noches.yml`) | Valor | Uso |
|---|---|---|
| `noches.anticipacion-min-horas` | 48 | R18, en `controlarAnticipacion` |
| `noches.visitantes-por-equipo` | 8 (perfil `demo`: 2) | Cupo |
| `noches.evaluacion-clima-horas` | 24 | Sin uso hasta R19 (tarea A.3) |

Son los valores del Anexo A.7. El perfil `demo` (plan, sección 8.5) achica el cupo para probar la lista de espera y R20 con los usuarios de prueba.

Sin dependencias, variables ni puertos nuevos. Usa la instancia `equipamiento` de `clientes.yml` (sección 8).

Comandos: `cd ms-observaciones && ./mvnw clean test`, y para probar por el Gateway, `docker compose -f docker-compose.yml -f docker-compose.demo.yml up -d`.

## 15. Integración con el resto

- **Ofrece:** las cuatro rutas del Anexo A.5 con el `NocheDTO` de ese anexo. `NochePublicaService` y `NocheConsultas` (Anexo A.6) no cambian de firma.
- **Usa:**
  - `EquipamientoClient.obtenerEquipo` (B), con el `GET /internal/equipos/{id}` del Anexo A.3;
  - `ReservaConsultas.equipoTieneReservaActiva` (D);
  - `FranjaHoraria`, las excepciones y el manejador de errores (commons);
  - el bean `Clock` y `SeguridadConfig` (D).
- **Cambia en los contratos:** solo la fila del 422 del Anexo A.4, con la decisión `0024-noches-crear.md`. Los Anexos A.5 y A.6 no cambian, y `docs/contratos/` no menciona las noches ni los códigos R18, así que no hay copia que actualizar.
- **Sin flechas nuevas entre integrantes** en el grafo del plan (sección 1).
- **`FakeNochePublicaService` no cambia.**
- **D y B no cambian su código.** Desde este MR, `NocheConsultas` encuentra noches reales, y `quitarEquipo` se puede disparar (sección 17).
- **No le corresponde:** inscripciones (tarea A.2); R19, R20, el sitio por defecto y la finalización automática (tarea A.3); `SeguridadConfig` (D); `EquipamientoClient` y la reasignación (B).

## 16. Relación con el enunciado

Las frases entre comillas son de `docs/enunciado.pdf`.

- **Reglas de negocio.** El enunciado pide identificar "reglas de negocio relevantes". R17 y R18 se aplican en un orden definido, con sus valores límite probados (sección 13).
- **Colaboración entre componentes.** El enunciado pide "procesos que requieran colaboración real entre microservicios" y evalúa "qué información necesita de otros componentes" y "qué responsabilidad conserva cada servicio". ms-observaciones inicia la consulta porque necesita saber si cada equipo funciona. ms-equipamiento conserva ese dato, y ms-observaciones conserva la decisión de crear la noche.
- **Fallas de otros servicios.** El enunciado evalúa "cómo se resuelven situaciones en las que otro componente no responde" y el "tratamiento de errores y situaciones excepcionales". Si ms-equipamiento no responde, hay reintentos y circuito, y después 503 sin crear la noche ni dejar una transacción abierta.
- **Autorización.** El enunciado pide "autorización de las operaciones de acuerdo con los roles definidos". La matriz del dominio §9 está en `@PreAuthorize`, y la mutación 26 prueba que se controla.
- **APIs REST.** El enunciado pide "utilizar códigos de respuesta HTTP coherentes", "validar los datos recibidos" y "contemplar y comunicar adecuadamente situaciones de error". Son 201 con `Location`, 200, 400, 401, 403, 404, 409, 422 y 503, en ProblemDetail (sección 11).
- **Documentación.** El enunciado pide "estar documentadas mediante OpenAPI / Swagger". Las cuatro rutas están en Swagger con sus roles, pero solo con el código de éxito (sección 17).

## 17. Limitaciones y pendientes

- **Carrera de dos creaciones simultáneas.** Dos pedidos a la vez pueden pasar R17 y R18 y crear dos noches con el mismo equipo o instructor. Lo mismo vale para una reserva creada en ese instante sobre el mismo equipo. No hay bloqueo ni restricción en la base, y las llamadas a ms-equipamiento agrandan la ventana. Es la limitación que `docs/integrantes/d/03-proceso-a-crear-modificar.md`, sección 17 ("Carrera en R17 y R2"), describe para las reservas. `@Version` no la cierra, porque son filas nuevas (`0020-reserva-version.md`, "Lo que no resuelve"). No hay tests con dos pedidos reales al mismo tiempo.
- **`NochesProperties` no valida sus valores,** igual que el resto de ms-observaciones. Si una clave falta, o está en 0 o en negativo, el servicio arranca igual:
  - con `visitantes-por-equipo` en 0, cada creación pasa todos los controles y responde 500 en el constructor de `NochePublica`;
  - con `anticipacion-min-horas` en 0, el control de las 48 h deja de actuar, sin ningún error.

  Que arranque igual y estas dos consecuencias salen de leer el código (sin `@Validated`): no se comprobaron con una corrida.
- **Swagger documenta solo el código de éxito,** como ms-socios (`docs/integrantes/a/08-socios-publicos.md`, sección 17, punto 3). Los errores están en la sección 11.
- **Un equipo roto en una noche PROGRAMADA hasta la tarea A.3.** `NochePublicaServiceImpl.quitarEquipo` sigue acotado y lanza `UnsupportedOperationException` si la noche todavía no terminó (`0019-noche-consultas-y-quitar-equipo-acotado.md`, punto 3). Desde este MR ya pueden existir esas noches, así que se puede disparar por dos caminos:
  - por el evento de ms-equipamiento, `ReasignacionServiceImpl:73` propaga la excepción y el endpoint responde 500. Las reservas ya procesadas quedan guardadas, y ms-equipamiento reintenta;
  - por la reevaluación horaria, `ReevaluacionService:140` la atrapa y registra un WARN por pasada, si el equipo tiene reservas futuras.
- **R19 y la finalización automática siguen sin implementar** (`0019-noche-consultas-y-quitar-equipo-acotado.md`, punto 5). Hasta la tarea A.3, una noche no pasa sola a FINALIZADA.
- **Queda para la tarea A.2:**
  - control de concurrencia sobre la noche, con `@Version` o con bloqueo pesimista. `0020-reserva-version.md` descartó el pesimista para las reservas por las llamadas remotas: A.2 tiene que ver si ese motivo le aplica. `@Version` serviría para los cambios sobre una noche existente, no para la carrera de creación. Hasta entonces, si dos pedidos cambian la misma noche a la vez, gana el último;
  - `confirmadas` y `enEspera` reales, que hoy valen 0, e `Inscripcion`, que sigue provisoria;
  - el aviso a los inscriptos al pasar a CHARLA a mano.
- **El tipo de equipo no se controla:** un ACCESORIO se puede asignar a una noche (`0024-noches-crear.md`, punto 11).
- **Un usuario sin el rol que manda un cuerpo inválido recibe 400 antes que 403,** porque `@PreAuthorize` actúa después de validar los argumentos (sección 12). Para invertirlo haría falta una regla por URL en `SeguridadConfig`, que es de D. No se cambia en este MR.
- **La decisión `0024-noches-crear.md` sigue en estado propuesta** hasta que se apruebe el MR.
