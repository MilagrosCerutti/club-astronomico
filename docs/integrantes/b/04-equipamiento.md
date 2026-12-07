# 04 · ms-equipamiento
Autora: Milagros Cerutti (B) · MR: !5 y !7 · Estado: implementado y probado (sin integrar: falta el realm de A y el endpoint de eventos de ms-observaciones) · Decisiones: `docs/decisiones/0003-equipamiento.md`

## 1. Objetivo funcional

El club tiene telescopios, una cámara de astrofotografía y accesorios. Este servicio lleva el inventario y el estado de cada equipo: si se puede usar, si está en mantenimiento o si está roto.

- Los instructores dan de alta y modifican equipos, inician y terminan el mantenimiento, registran reparaciones y reportan daños.
- Socios, instructores y comisión consultan los equipos; instructores y comisión, además, los daños.
- Cuando se usa un equipo, se le suman las horas de la sesión; al llegar al límite de su mantenimiento preventivo, queda en mantenimiento solo.
- Cuando un equipo deja de estar disponible (mantenimiento o daño), el servicio se lo avisa a ms-observaciones para que reacomode las reservas. Si ms-observaciones no está, el aviso no se pierde: se guarda y se reintenta hasta entregarlo.

## 2. Relación con el dominio

- **R5** (solo se reservan equipos operativos y aptos): el servicio es dueño del `estado` y de la `aptitud` de cada equipo, y la búsqueda interna devuelve también los `AMBAS` cuando se pide `PLANETARIA` o `CIELO_PROFUNDO` (plan A.2 y A.3). El control con su código de error (`R5_EQUIPO_NO_OPERATIVO`, `R5_EQUIPO_NO_APTO`) lo hace D en ms-observaciones, con estos datos (plan C.2).
- **R6** (mantenimiento por horas): al registrar horas, si `horasUso` llega a `horasMantenimiento` el equipo pasa a EN_MANTENIMIENTO. Límite del plan 3: 39,5 h no cambia; 40 h sí.
- **R7** (daño): un daño reportado deja el equipo FUERA_DE_SERVICIO.
- **Dominio, sección 4, y plan C.8:** fin de mantenimiento → OPERATIVO con `horasUso = 0`; reparación → OPERATIVO sin reiniciar horas; daño sobre un equipo EN_MANTENIMIENTO → FUERA_DE_SERVICIO sin aviso nuevo. Solo el paso de OPERATIVO a no operativo genera un aviso.
- **Proceso C, pasos 2, 4 y 5:** recibe las horas y el daño de un cierre (los manda B desde ms-observaciones con token de servicio), recibe daños reportados directamente por un instructor, y guarda el evento pendiente en la misma transacción para avisar a ms-observaciones.
- **Dominio, sección 8:** "ms-observaciones no responde cuando ms-equipamiento avisa que un equipo salió de servicio → el evento queda pendiente y una tarea programada lo reintenta".
- **Dominio, sección 9 (matriz):** consultar equipos (SOCIO, INSTRUCTOR, COMISION), gestionar equipos y reportar daños fuera de una sesión (INSTRUCTOR), consultar daños (INSTRUCTOR, COMISION). Las acciones del sistema por `/internal/**` exigen SERVICIO (plan 2.2).
- **Plan, sección 8.2:** etapa 2 (ping protegido), etapa 4 (persistencia y datos de 2.8) y etapa 7 (hito 2: evento pendiente que se entrega al volver ms-observaciones).

## 3. Responsabilidad arquitectónica

Es el servicio dueño de los datos de los equipos (dominio, sección 4: esquema `equipamiento` con Equipo, RegistroDanio y EventoPendiente). Nadie más guarda el estado de un equipo: ms-observaciones lo pregunta por `/internal/equipos` cada vez que lo necesita. Su dueña es B (plan 2.6 y 3).

Por qué el evento pendiente vive acá y no en ms-observaciones: el que sabe que el equipo cambió es ms-equipamiento, y el cambio y el aviso tienen que confirmarse juntos. Si el estado se guardara y el aviso se intentara después sin dejar registro, una caída en el medio dejaría reservas activas sobre un equipo roto (R16).

**Qué no le corresponde:**
- Reservas y noches: ms-equipamiento no las conoce (plan A.3). La disponibilidad horaria (R17) y la habilitación del socio (R3) las filtra ms-observaciones.
- El control de R5 al reservar, con su 422: es de D (C.2). Acá solo están los datos y el filtro de aptitud.
- La reasignación cuando llega el aviso: es de B, pero en ms-observaciones (`cierre/` y `reasignacion/`, otra tarea).
- El conversor de roles y el formato del 401 y del 403 en el filtro: son de A, en `club-commons/seguridad/` (sección 4.2).
- La ruta del Gateway hacia `/api/equipos/**`: es de C.

## 4. Decisiones de diseño

### 4.1 Proyecto y dependencias

| Decisión | Alternativas | Elegida y por qué |
|---|---|---|
| Versión | — | Spring Boot 3.5.16 (decisión 0002), Java 21, `groupId` `ar.edu.utn.frc.club`, `artifactId` `ms-equipamiento`, paquete base `ar.edu.utn.frc.club.equipamiento` (plan 2.1) |
| Dependencias | Copiar la lista completa del plan 2.1 | Solo las que este servicio usa: `web`, `validation`, `data-jpa`, `oauth2-resource-server`, `oauth2-client` (token de servicio para el aviso, plan 2.1), `actuator` (healthcheck, 2.3), `springdoc-openapi-starter-webmvc-ui` 2.8.17 (Swagger), `postgresql`, `club-commons` 1.0.1 (decisión 0004). Tests: `spring-boot-starter-test`, `spring-security-test`, Testcontainers PostgreSQL. **No** lleva Resilience4j ni Caffeine: no consume APIs externas, y para el aviso la tarea programada ya es el reintento (4.6) |
| Lombok | Usarlo en las entidades (el plan 2.1 lo permite solo ahí) | Sin Lombok. Las entidades no tienen setters: el estado cambia solo por métodos con reglas (4.4), y los getters escritos a mano son pocos. Una herramienta menos que explicar |
| Empaquetado | — | Con `spring-boot-maven-plugin` (es una aplicación, al revés que commons). Dockerfile de 8.3: copia `target/*.jar` sobre `eclipse-temurin:21-jre` |
| Paquetes | Por capa (`controller/`, `service/`...) | Por funcionalidad (plan 2.1): `equipo/`, `danio/`, `evento/`, `config/`, cada uno con su `dto/` |
| `Clock` | `Instant.now()` | Un bean `Clock` en UTC (plan 2.1). Lo usan la fecha del daño, `registradoEn` de las horas, `ocurridoEn` y `entregadoEn` del evento, y los tests lo fijan |
| Zona horaria de los tests | La de la máquina | `-Duser.timezone=UTC` en el surefire. El driver de PostgreSQL le pasa a la base la zona de la JVM; la de las máquinas del equipo es `America/Buenos_Aires`, un alias que PostgreSQL 17 rechaza, y Testcontainers no conectaba. En el contenedor la JVM ya corre en UTC |

### 4.2 Seguridad

| Decisión | Alternativas | Elegida y por qué |
|---|---|---|
| Resource server | — | `SeguridadConfig` con `oauth2ResourceServer().jwt()`, `@EnableMethodSecurity` y sesión `STATELESS`. `issuer-uri: http://localhost:8180/realms/club` (para validar `iss`) y `jwk-set-uri: http://keycloak:8080/realms/club/protocol/openid-connect/certs` (para bajar las claves por la red interna). Con `jwk-set-uri`, Spring no llama a Keycloak al arrancar (plan 2.2), así que el servicio queda healthy aunque el realm de A todavía no esté importado |
| Rutas públicas | — | `permitAll` solo en `/actuator/health`, `/v3/api-docs/**`, `/swagger-ui/**` y `/swagger-ui.html` (plan 2.2); `anyRequest().authenticated()` en todo lo demás. Esto además evita que un anónimo llegue al 403 del manejador de commons (documento 03, sección 17) |
| Autorización | Reglas por URL en `SeguridadConfig` | `@PreAuthorize` en cada endpoint (plan 2.2 y dominio, sección 9), con los roles de A.5: un endpoint se lee y se prueba con su permiso al lado |
| Conversor de roles, si A todavía no lo publicó | a) Esperar a A; b) escribirlo en `club-commons/seguridad/` | **Hoy `club-commons/seguridad/` no existe.** Sin conversor, Spring arma las autoridades con el claim `scope` y ningún `hasRole` funciona. Decisión 0003: una clase **temporal** en mi paquete, `equipamiento/config/RolesRealmConverter`, que lee `realm_access.roles` y los convierte en `ROLE_*`, con un comentario que dice que se borra cuando llegue el de A. No toco el paquete de A (reglas del equipo, regla 3). Cuando A lo publique, el cambio es una línea en `SeguridadConfig` y borrar la clase; los tests de seguridad no cambian porque usan `jwt().authorities(...)` |
| 401 y 403 del filtro | Escribirlos acá | Hasta que A publique su `AuthenticationEntryPoint` y su `AccessDeniedHandler`, el 401 y el 403 que corta el filtro salen con el estado correcto pero con el cuerpo por defecto de Spring (sin ProblemDetail). No duplico código de A; queda como pendiente (sección 17). El 403 de `@PreAuthorize` ya sale con ProblemDetail, por el manejador de commons |
| Nombres de rol | Constantes | Texto en `@PreAuthorize` (`hasRole('INSTRUCTOR')`) hasta que existan las constantes de A |

### 4.3 Persistencia (plan 2.7)

| Decisión | Alternativas | Elegida y por qué |
|---|---|---|
| Conexión | — | `jdbc:postgresql://postgres:5432/club?currentSchema=equipamiento`, usuario y contraseña de `EQUIPAMIENTO_DB_USER` y `EQUIPAMIENTO_DB_PASSWORD` (decisión 0001, ya en el compose) |
| Esquema y datos | Flyway | `ddl-auto: update`, `default_schema: equipamiento`, `defer-datasource-initialization: true` y `sql.init.mode: always` (2.7). `data.sql` con los cinco equipos de 2.8, `INSERT ... ON CONFLICT (id) DO NOTHING` y `setval` al final, para que el primer `POST` no choque con un id existente |
| Ids | — | `Long` con `IDENTITY` (2.1). Entre esquemas no hay claves foráneas: `reservaId` es un número suelto |
| Horas | `BigDecimal` | `double`, como en el JSON de A.3. Las horas vienen de a 30 minutos (R13), así que los valores son exactos en `double` y `39.5 < 40` se compara sin errores de redondeo |
| Idempotencia de las horas | No guardar nada y sumar siempre | Decisión 0003 (no está en el dominio): una entidad `RegistroHoras` (`equipoId`, `reservaId` único, `horas`, `registradoEn`). A.3 pide que `POST /internal/equipos/{id}/horas` sea idempotente por `reservaId`; sin registrar qué reservas ya sumaron, un reintento de Resilience4j sumaría dos veces. Es el mismo mecanismo que el `reservaId` único de `RegistroDanio` |
| Dos cambios al mismo equipo a la vez | Que el último pise al primero | `@Version` en `Equipo` (bloqueo optimista, decisión 0003, punto 7). El segundo pedido falla en lugar de pisar, y `ConcurrenciaAdvice` lo responde 409 `MODIFICACION_CONCURRENTE`. El mismo 409 para dos pedidos con la misma `reservaId` a la vez, que chocan con la restricción única (reconocida por el SQLState `23505`) |
| Tests de repositorio | H2 | `@DataJpaTest` con Testcontainers PostgreSQL (plan 2.1). Docker tiene que estar corriendo |

### 4.4 El equipo y sus reglas

| Decisión | Alternativas | Elegida y por qué |
|---|---|---|
| Dónde viven R6 y R7 | En el service, con `setEstado(...)` | En métodos de la entidad `Equipo`, sin setter de `estado`: `registrarHoras(h)`, `reportarDanio()`, `modificar(...)`, `iniciarMantenimiento()`, `finalizarMantenimiento()`, `reparar()`. Los tres primeros, que **pueden** sacarlo de OPERATIVO, devuelven si lo hicieron, que es lo único que dispara un evento (C.8). `iniciarMantenimiento` siempre lo saca (el service siempre crea el evento) y los otros dos nunca (devuelven `void`). Las reglas se prueban sin base ni Spring |
| R6 | `>` | `horasUso >= horasMantenimiento` → EN_MANTENIMIENTO, solo si estaba OPERATIVO. 39,5 de 40 no cambia; 40 sí (plan 3) |
| Horas en un equipo no operativo | Rechazarlas | Se suman igual (el uso ocurrió) y el estado no cambia: no genera evento, porque ya no estaba operativo |
| R7 | — | OPERATIVO → FUERA_DE_SERVICIO con evento `DANIO`; EN_MANTENIMIENTO → FUERA_DE_SERVICIO sin evento (C.8); FUERA_DE_SERVICIO → queda igual, se registra el daño y no hay evento |
| Transiciones manuales | Permitir cualquiera | Inicio de mantenimiento solo desde OPERATIVO (con evento `MANTENIMIENTO`); fin solo desde EN_MANTENIMIENTO (`horasUso = 0`); reparación solo desde FUERA_DE_SERVICIO (sin reiniciar horas). Cualquier otra: 409 `TRANSICION_INVALIDA` (A.4) |
| Reparación con las horas ya cumplidas | Quedar OPERATIVO igual | Decisión 0003: si se repara un equipo que ya tiene `horasUso >= horasMantenimiento`, pasa a EN_MANTENIMIENTO y no a OPERATIVO. R6 dice que al alcanzar las horas pasa a mantenimiento; si no, quedaría operativo un equipo que ya debería estar en él. **No genera evento**: no estaba operativo (C.8) |
| Modificar `horasMantenimiento` hasta `horasUso` o menos | Ignorarlo hasta la próxima sesión | Decisión 0003: se aplica R6 en el `PUT`. Si el equipo está OPERATIVO y queda con las horas cumplidas, pasa a EN_MANTENIMIENTO **con evento** `MANTENIMIENTO`, porque deja de estar operativo (C.8). El `PUT` no cambia `estado` ni `horasUso` directamente: esos campos no están en el cuerpo |
| Alta | — | `POST /api/equipos` crea el equipo OPERATIVO con `horasUso = 0` |
| Errores | — | 404 `EQUIPO_NO_ENCONTRADO`, 409 `TRANSICION_INVALIDA` y 400 `VALIDACION` con las excepciones de commons (decisión 0002) |
| `apertura` | Agregarla al JSON | Queda fuera (decisión 0003). El dominio (sección 4) la lista entre los campos del equipo, pero el `EquipoDTO` del Anexo A.3, que es contrato, no la tiene, y ninguna regla la usa. Agregarla después sería un campo nuevo en un contrato que consumen A, B y D |

### 4.5 Endpoints

| Decisión | Alternativas | Elegida y por qué |
|---|---|---|
| Rutas y roles | — | Exactamente los de A.3 y A.5. Públicos: `GET /api/equipos` y `/{id}` (SOCIO, INSTRUCTOR, COMISION); `POST` y `PUT` (INSTRUCTOR); `/mantenimiento/inicio`, `/mantenimiento/fin` y `/reparacion` (INSTRUCTOR); `POST /{id}/danios` (INSTRUCTOR, con `reportadoPor` = `sub` del token); `GET /{id}/danios` (INSTRUCTOR, COMISION); `GET /api/equipos/ping` (autenticado). Internos: `GET /internal/equipos/{id}` y `GET /internal/equipos?tipo=&aptitud=&estado=` (cualquier rol autenticado); `POST /internal/equipos/{id}/horas` y `/danios` (`hasRole('SERVICIO')`) |
| Controllers | Uno solo | Cuatro, por funcionalidad y por público: `EquipoController` y `EquipoInternoController` (en `equipo/`), `DanioController` y `DanioInternoController` (en `danio/`), más `PingController`. Los permisos de los internos son distintos y así no se mezclan con los públicos |
| DTO | Exponer la entidad | `record` en `dto/` con mapeo a mano `desde(...)` (plan 2.1). `EquipoDTO` con los nueve campos de A.3, en el mismo orden. El mismo DTO en `/api` y en `/internal` (A.3) |
| Cuerpos sin contrato en A.3 | — | El de `GET /{id}/danios` (`id`, `equipoId`, `reservaId`, `reportadoPor`, `descripcion`, `fecha`), el del `POST`/`PUT` de equipos (los campos editables de `EquipoDTO`) y el del ping (`servicio`, `usuario` = `sub`). Los define la dueña y se documentan en Swagger (A.5) |
| Idempotencia (A.3) | — | Horas: la segunda vez con la misma `reservaId` responde 200 con el estado actual y no suma. Daño: la segunda vez responde **200** con el mismo daño (la primera, 201) |
| Validación | — | `horas` positivas; `descripcion` no vacía y de hasta 1000 caracteres; `reportadoPor` (interno) de hasta 255, el largo de la columna; en el alta, `nombre` no vacío, enums no nulos, umbral de viento y horas de mantenimiento positivos |
| Contratos | — | Se copian a `docs/contratos/equipamiento.md` y `docs/contratos/eventos.md` (plan 2.6 y 2.4), y un test de proveedor verifica los campos del JSON de A.3 (plan 8.1) |

### 4.6 Evento pendiente y reintento

| Decisión | Alternativas | Elegida y por qué |
|---|---|---|
| Garantía de entrega | Llamar a ms-observaciones dentro del mismo pedido y no guardar nada | **Evento pendiente** (el patrón se llama *transactional outbox*): el cambio de estado y el `EventoPendiente` se guardan en la misma `@Transactional` (proceso C, paso 5). Si la transacción falla, no queda ni el cambio ni el evento; si se confirma, el evento existe aunque ms-observaciones esté caído |
| Quién lo entrega | a) Intentarlo enseguida, después del commit, en el mismo hilo del pedido; b) solo la tarea programada | **b): solo la tarea programada** (decisión 0003), con `eventos.reintento.cron` cada minuto (A.7). Con a), el `POST /internal/equipos/{id}/danios` de un cierre esperaría a que ms-observaciones reasigne todas las reservas (que a su vez llama a ms-equipamiento y a ms-socios). Esa cadena puede pasar los 3 s de timeout del cliente de ms-observaciones, que entonces respondería 503 al cierre aunque el daño se haya guardado. Con b) el pedido responde enseguida y el aviso llega en menos de un minuto. El costo es esa demora, que en el E2E del hito 2 se espera |
| Tarea | — | `@Scheduled(cron = "${eventos.reintento.cron}")` con `@EnableScheduling`. Recorre los no entregados por `id` (orden de ocurrencia), manda cada uno y lo marca entregado solo con 2xx (A.3). Si falla, suma un intento, guarda el último error y **sigue con los demás**, así uno rechazado siempre no frena al resto; se reintenta en la próxima vuelta. Sin `@Transactional`: no se tiene una transacción abierta durante una llamada HTTP de hasta 3 s |
| Formato de `ocurridoEn` | Confiar en el `ObjectMapper` de Spring Boot | `@JsonFormat(shape = STRING)` en el DTO. Un test mostró que con un `RestClient` armado sin Spring Boot la fecha salía como número; el formato de A.3 ahora no depende de la configuración |
| Token | — | `RestClient` con `OAuth2ClientHttpRequestInterceptor` y el registro `club-servicio` (client credentials), con `AuthorizedClientServiceOAuth2AuthorizedClientManager`, que funciona fuera de un pedido HTTP (plan 2.2). Timeouts de conexión y lectura de 3 s (plan 2.1). `token-uri` por la red interna (`http://keycloak:8080/...`) |
| Resilience4j | `@Retry` y `@CircuitBreaker` como los otros clientes | No (decisión 0003, punto 8): A.7 define instancias para `socios`, `equipamiento`, `horizons` y `openmeteo`, no para este aviso. Reintentar dentro de cada vuelta duplicaría lo que ya hace la tarea |
| JSON | — | Exactamente el de A.3: `eventoId` (UUID generado al crear el evento), `equipoId`, `estadoNuevo`, `motivo` (`DANIO` o `MANTENIMIENTO`), `ocurridoEn` |
| URL de ms-observaciones | Escrita en el código | Clave nueva (no está en A.7, decisión 0003): `clientes.observaciones.url`, con valor `http://ms-observaciones:8083` |

Consecuencias:
- Mientras A no publique `seguridad/`, ms-equipamiento tiene un conversor de roles propio y temporal, y el 401 del filtro sale sin ProblemDetail.
- Los nombres que el plan no define (`RegistroHoras`, `clientes.observaciones.url`, los cuerpos de 4.5) y los bordes de R6 están en `docs/decisiones/0003-equipamiento.md`.
- Para probar el aviso de punta a punta hace falta ms-observaciones con el endpoint de eventos (otra tarea de B) y el realm de A con el rol SERVICIO en `club-servicio`. Hasta entonces, el aviso se prueba con un servidor simulado (`MockRestServiceServer`) y queda pendiente en el compose.

## 5. Estructura de archivos

Código en `ms-equipamiento/src/main/java/ar/edu/utn/frc/club/equipamiento/` (tests en `src/test/java/...`).

| Archivo | Nuevo o modificado | Responsabilidad |
|---|---|---|
| `ms-equipamiento/pom.xml`, `mvnw`, `mvnw.cmd`, `.mvn/wrapper/...`, `Dockerfile` | Nuevo | Proyecto Spring Boot 3.5.16 con `club-commons` 1.0.1; tests en UTC; imagen de 8.3 |
| `src/main/resources/application.yml` | Nuevo | Puerto 8082, persistencia de 2.7, resource server y cliente `club-servicio` (2.2), `clientes.observaciones.url`, `eventos.reintento.cron` |
| `src/main/resources/data.sql` | Nuevo | Los cinco equipos de 2.8 |
| `EquipamientoApplication` | Nuevo | Arranque |
| `config/SeguridadConfig` | Nuevo | Resource server, rutas públicas, `@EnableMethodSecurity` |
| `config/RolesRealmConverter` | Nuevo (temporal) | `realm_access.roles` → `ROLE_*` hasta que exista el de A |
| `config/ClockConfig` | Nuevo | Bean `Clock` en UTC |
| `config/ConcurrenciaAdvice` | Nuevo | 409 `MODIFICACION_CONCURRENTE` para `@Version` y para la `reservaId` repetida |
| `config/ClienteObservacionesConfig` | Nuevo | Gestor de tokens (con el pedido del token limitado a 3 s, decisión 0003, punto 9), `RestClient` con timeouts e interceptor OAuth2, `@EnableScheduling` |
| `config/SwaggerConfig` | Nuevo | Título, esquema `bearer` JWT y los roles de cada endpoint en Swagger (etapa 11) |
| `equipo/Equipo`, `TipoEquipo`, `Aptitud`, `EstadoEquipo`, `TipoHabilitacion` | Nuevo | Entidad con R6, R7 y C.8; enums de A.2 |
| `equipo/RegistroHoras` | Nuevo | Idempotencia de las horas por `reservaId` (decisión 0003) |
| `equipo/EquipoRepository`, `RegistroHorasRepository` | Nuevo | Búsqueda de A.3; registro por reserva |
| `equipo/EquipoService` | Nuevo | Casos de uso de equipos y horas; crea eventos |
| `equipo/EquipoController`, `EquipoInternoController`, `PingController` | Nuevo | `/api/equipos`, `/internal/equipos`, ping |
| `equipo/dto/EquipoDTO`, `EquipoPedido`, `HorasPedido`, `HorasRegistradasDTO`, `PingDTO` | Nuevo | Cuerpos de A.3 y de la decisión 0003 |
| `danio/RegistroDanio`, `RegistroDanioRepository`, `DanioService`, `ResultadoDanio` | Nuevo | R7; idempotencia por `reservaId` |
| `danio/DanioController`, `DanioInternoController` y sus `dto/` | Nuevo | `/api/equipos/{id}/danios`, `/internal/equipos/{id}/danios` |
| `evento/EventoPendiente`, `MotivoEventoEquipo`, `EventoPendienteRepository`, `EventoService` | Nuevo | Evento en la misma transacción (C.8) |
| `evento/ObservacionesClient`, `ReintentoEventosTarea`, `dto/EventoEquipoDTO` | Nuevo | Aviso a ms-observaciones y su reintento |
| `docker-compose.yml` | Modificado | Healthcheck de los servicios con `bash -c` (antes fallaba con `dash`) |
| `docs/integrantes/b/02-compose-postgres.md` | Modificado | Fila del healthcheck corregida |
| `docs/decisiones/0003-equipamiento.md` | Nuevo | Decisiones que el plan no define |
| `docs/contratos/equipamiento.md`, `docs/contratos/eventos.md` | Nuevo | Copias de A.3 (plan 2.4) |
| Tests: 22 clases, 131 tests | Nuevo | Sección 13 |

## 6. Explicación del código

**`Equipo`.** La entidad no tiene setters de estado ni de horas: R6, R7 y las transiciones de C.8 son métodos (4.4). `@Version` agrega `WHERE version = ?` a cada `UPDATE`: si otro pedido lo cambió en el medio, Hibernate no encuentra la fila y Spring lanza `OptimisticLockingFailureException`. Quién lo llama: `EquipoService` y `DanioService`.

**`EquipoService`.** Busca el equipo, llama al método de la entidad, crea el evento si el método dice que dejó de estar operativo y devuelve un DTO, todo dentro de `@Transactional`. No llama a `save` después de modificar: Hibernate detecta los cambios de una entidad cargada en la transacción y los guarda al confirmar. `registrarHoras` busca primero si la `reservaId` ya está en `RegistroHoras` y, si está, devuelve el estado actual sin sumar. `buscarEquipo` es público porque `DanioService` lo usa para que el 404 salga de un solo lugar. Quién lo llama: `EquipoController`, `EquipoInternoController`, `DanioService`.

**`DanioService`.** Los dos caminos (instructor y cierre) pasan por el método privado `registrar`: equipo FUERA_DE_SERVICIO, evento si estaba OPERATIVO y registro del daño. `reportarEnCierre` devuelve `ResultadoDanio` con `nuevo` para que el controller responda 201 o 200. Quién lo llama: `DanioController`, `DanioInternoController`.

**`EventoService.registrar`.** Con `propagation = MANDATORY`: si no hay una transacción abierta, falla. Así es imposible crear un evento suelto, fuera del cambio de estado que lo origina. Quién lo llama: `EquipoService` y `DanioService`, siempre dentro de su transacción.

**`ReintentoEventosTarea`.** `@Scheduled` con `eventos.reintento.cron`. Por cada evento pendiente: llama a `ObservacionesClient.avisar`, marca entregado o registra el fallo, y guarda. Quién la llama: el planificador de Spring, cada minuto.

**`ClienteObservacionesConfig`.** Arma el `AuthorizedClientServiceOAuth2AuthorizedClientManager` (sección 8) y el `RestClient` con la URL base, timeouts de 3 s y el `OAuth2ClientHttpRequestInterceptor` que agrega el token de `club-servicio`. El método `configurar` está separado del `@Bean` para que los tests usen la misma configuración con un servidor simulado. `pedidoDeToken()` es el cliente con el que el gestor pide el token a Keycloak: un `RestClientClientCredentialsTokenResponseClient` con la misma fábrica de 3 s (`fabricaConTimeouts()`) y los conversores y el manejador de errores que arma Spring Security por defecto. Sin él, Spring Security pediría el token con un `RestTemplate` propio sin timeouts (decisión 0003, punto 9).

**`ConcurrenciaAdvice`.** `@RestControllerAdvice` con la mayor prioridad, para ganarle al de commons. Traduce el conflicto de versión y la violación de unicidad (`SQLState 23505`) a 409 `MODIFICACION_CONCURRENTE` con `ConflictoException` y `Problemas.desde`. Cualquier otra violación de integridad la responde como el 500 de commons: volver a lanzarla no sirve, porque Spring no le da otra oportunidad al manejador de commons.

**`SeguridadConfig` y `RolesRealmConverter`.** Sección 12.

**`SwaggerConfig`.** Configura lo que muestra `/swagger-ui.html`:
- **Título y token.** Un bean `OpenAPI` con el título "ms-equipamiento" y un `@SecurityScheme` `bearer` JWT aplicado a todas las operaciones. Por eso la interfaz muestra el botón "Authorize": se pega un token y se prueban los endpoints.
- **Roles en cada endpoint.** springdoc no lee `@PreAuthorize`, así que sin ayuda la documentación no dice quién puede usar qué. El bean `rolesEnLaDescripcion` es un `OperationCustomizer`: springdoc lo llama una vez por cada método de controller mientras arma la documentación, con la operación y el método. Lee el `@PreAuthorize` del método y le pasa el texto a `describirPermiso`, que lo traduce así:
  1. Sin `@PreAuthorize`, o con `isAuthenticated()` → "Cualquier usuario autenticado". Sin la anotación igual hace falta token, porque `SeguridadConfig` exige autenticación en todo lo que no es público.
  2. Si la expresión **entera** es `hasRole(...)` o `hasAnyRole(...)` (lo comprueba la expresión regular `has(Any)?Role\(([^()]*)\)`, que tiene que coincidir con todo el texto: `\(` y `\)` son los paréntesis literales y `([^()]*)` guarda lo que hay adentro), toma lo que está entre los paréntesis y de ahí cada texto entre comillas simples, con la expresión `'([^']+)'`. `hasAnyRole('SOCIO', 'INSTRUCTOR', 'COMISION')` → `SOCIO`, `INSTRUCTOR`, `COMISION` → "Roles: SOCIO, INSTRUCTOR, COMISION". `hasRole('INSTRUCTOR')` → "Roles: INSTRUCTOR".
  3. Cualquier otra expresión se muestra tal cual, con "Permiso: ". Por ejemplo, un rol combinado con una condición de propiedad no se reduce a "Roles: SOCIO", porque eso escondería la condición.

  El resultado se agrega a la descripción del endpoint. La ventaja de leerlo de la anotación y no escribirlo a mano: el permiso que se muestra es el mismo que Spring aplica, así que no pueden quedar distintos.
- **Secciones y códigos.** Cada controller tiene un `@Tag` con un nombre legible ("Equipos", "Daños", "Internos: equipos", "Internos: daños", "Ping"). Los dos `POST` que no responden 200 lo declaran con `@ApiResponse`: el alta de equipo, 201; el daño interno, 201 la primera vez y 200 al repetir la `reservaId`.

## 7. Flujo de ejecución

**Un instructor reporta un daño** (`POST /api/equipos/3/danios`):

```mermaid
sequenceDiagram
    participant I as Instructor
    participant G as Gateway
    participant C as DanioController
    participant S as DanioService
    participant E as Equipo
    participant EV as EventoService
    participant DB as PostgreSQL
    I->>G: POST /api/equipos/3/danios + JWT
    G->>C: valida JWT y enruta (C)
    C->>C: @PreAuthorize hasRole('INSTRUCTOR'); reportadoPor = sub
    C->>S: reportarPorInstructor(3, sub, descripcion)
    S->>DB: SELECT equipo 3
    S->>E: reportarDanio() → true (estaba OPERATIVO)
    S->>EV: registrar(equipo, DANIO)  [MANDATORY]
    EV->>DB: INSERT evento_pendiente
    S->>DB: INSERT registro_danio
    S-->>C: commit: UPDATE equipo ... WHERE version = ?
    C-->>I: 201 { danioId, equipoId, estado: FUERA_DE_SERVICIO }
```

**El aviso, hasta un minuto después** (`ReintentoEventosTarea`):

```mermaid
sequenceDiagram
    participant T as ReintentoEventosTarea
    participant DB as PostgreSQL
    participant O as ObservacionesClient
    participant K as Keycloak
    participant OBS as ms-observaciones
    T->>DB: eventos no entregados, por id
    T->>O: avisar(evento)
    O->>K: token de club-servicio (solo si no hay uno vigente)
    O->>OBS: POST /internal/eventos/equipos-no-operativos + Bearer
    alt 202
        OBS-->>O: 202 (después de reasignar)
        T->>DB: entregado = true, entregadoEn
    else caído, timeout, 4xx o 5xx
        T->>DB: intentos + 1, ultimoError (sigue pendiente)
    end
```

**Un cierre suma horas** (`POST /internal/equipos/3/horas`, token de servicio): `@PreAuthorize hasRole('SERVICIO')` → `EquipoService.registrarHoras` → si la reserva ya está registrada, 200 con el estado actual; si no, `Equipo.registrarHoras` (R6), evento si pasó a EN_MANTENIMIENTO, `INSERT registro_horas`, commit → 200 `{ equipoId, horasUso, estado }`. Si otro pedido cambió el equipo en el medio: 409 `MODIFICACION_CONCURRENTE` y ms-observaciones reintenta.

## 8. Interacciones

| Con | Qué se pide | Token | Si falla |
|---|---|---|---|
| ms-observaciones → ms-equipamiento | `GET /internal/equipos/{id}`, `GET /internal/equipos?...` | De la usuaria o de servicio | Lo decide ms-observaciones (503 al reservar; último estado conocido en la reevaluación) |
| ms-observaciones → ms-equipamiento | `POST /internal/equipos/{id}/horas` y `/danios` en un cierre | Servicio | 409 `MODIFICACION_CONCURRENTE` se reintenta (`EquipamientoClient`, decisión 0006, punto 4); cualquier otra falla → 503 del cierre y la reserva queda como estaba (C.3). Reintentar es seguro: idempotente por `reservaId` |
| ms-equipamiento → Keycloak | Token de `club-servicio` por client credentials (`http://keycloak:8080/.../token`) | `client-id` + `client-secret` | El evento sigue pendiente (`OAuth2AuthorizationException` cuenta como fallo) |
| ms-equipamiento → ms-observaciones | `POST /internal/eventos/equipos-no-operativos` | Servicio | El evento sigue pendiente; se reintenta cada minuto, sin límite (dominio, sección 8) |
| ms-equipamiento → Keycloak | Claves públicas (`jwk-set-uri`) para validar cada JWT | — | Sin claves no valida tokens: 401 |
| ms-equipamiento → PostgreSQL | Esquema `equipamiento` con `equipamiento_user` | — | Sin base el servicio no arranca y el health da DOWN |

**Gestor de tokens (plan 2.2).** La tarea no tiene un pedido HTTP. `DefaultOAuth2AuthorizedClientManager` guarda el token en el pedido actual y falla fuera de uno; `AuthorizedClientServiceOAuth2AuthorizedClientManager` lo guarda en un `OAuth2AuthorizedClientService` en memoria y lo reutiliza hasta que vence. Así no se pide un token a Keycloak por cada evento.

## 9. Persistencia

Esquema `equipamiento`, tablas creadas por Hibernate (`ddl-auto: update`):

| Tabla | Columnas clave | Relaciones y restricciones |
|---|---|---|
| `equipo` | `id`, `nombre`, `tipo`, `aptitud`, `habilitacion_requerida`, `umbral_viento_kmh`, `horas_uso`, `horas_mantenimiento`, `estado`, `version` | Enums como texto (2.1) |
| `registro_danio` | `id`, `equipo_id`, `reserva_id`, `reportado_por`, `descripcion` (hasta 1000), `fecha` | Clave foránea a `equipo`; `reserva_id` único (admite varios `null`) |
| `registro_horas` | `id`, `equipo_id`, `reserva_id`, `horas`, `registrado_en` | Clave foránea a `equipo`; `reserva_id` único y obligatorio |
| `evento_pendiente` | `id`, `evento_id`, `equipo_id`, `estado_nuevo`, `motivo`, `ocurrido_en`, `entregado`, `entregado_en`, `intentos`, `ultimo_error` | `evento_id` único; `equipo_id` sin clave foránea (es un mensaje) |

Consultas propias: `EquipoRepository.buscar` (filtros opcionales, aptitudes como lista, orden por `id`), `findByReservaId` en horas y daños, `findByEntregadoFalseOrderByIdAsc` para la tarea. `reserva_id` es un id de otro servicio: sin clave foránea entre esquemas (2.1).

## 10. Validaciones y reglas

| Regla o validación | Dónde |
|---|---|
| R5 (datos y aptitud) | `Aptitud.compatibles()`; `EquipoRepository.buscar`; `EquipoService.buscar`. El 422 es de D (C.2) |
| R6 | `Equipo.registrarHoras` y `cumplioHorasDeMantenimiento` (`>=`); también en `Equipo.modificar` y `Equipo.reparar` (decisión 0003) |
| R7 | `Equipo.reportarDanio` |
| C.8: transiciones manuales | `Equipo.iniciarMantenimiento`, `finalizarMantenimiento`, `reparar`; si no corresponde, `exigirEstado` → 409 `TRANSICION_INVALIDA` |
| C.8: solo OPERATIVO → no operativo avisa | `boolean` de los métodos de `Equipo`; `EquipoService` y `DanioService` llaman a `EventoService.registrar` solo con `true` |
| Idempotencia por `reservaId` (A.3) | `EquipoService.registrarHoras`, `DanioService.reportarEnCierre`; respaldada por las restricciones únicas |
| Datos de entrada | `EquipoPedido`, `DanioPedido`, `HorasPedido`, `DanioInternoPedido` con Jakarta Validation y mensajes en español |
| Permisos de la matriz (dominio, sección 9) | `@PreAuthorize` en cada método de los controllers |

## 11. Manejo de errores

Todos con el ProblemDetail de commons (decisión 0002).

| Caso | HTTP | `codigo` | Ejemplo de `detail` |
|---|---|---|---|
| Datos inválidos | 400 | `VALIDACION` (con `errores`) | "Hay datos inválidos en el pedido"; `errores: [{ "campo": "horasMantenimiento", "mensaje": "es obligatorio" }]` |
| Enum inexistente en la URL o el cuerpo | 400 | `VALIDACION` | — |
| Sin token | 401 | Hoy sin ProblemDetail (sección 17) | — |
| Rol no permitido (`@PreAuthorize`) | 403 | `PROHIBIDO` | "No tiene permiso para realizar esta operación" |
| Equipo inexistente | 404 | `EQUIPO_NO_ENCONTRADO` | "No existe el equipo 99" |
| Transición fuera de C.8 | 409 | `TRANSICION_INVALIDA` | "Equipo 3: no se puede reparar porque está OPERATIVO (tiene que estar FUERA_DE_SERVICIO)" |
| Cambio concurrente | 409 | `MODIFICACION_CONCURRENTE` | "Otro pedido cambió el mismo dato mientras se procesaba este; se puede reintentar" |
| Inesperado | 500 | `ERROR_INTERNO` | "Ocurrió un error inesperado" (detalle solo en el log) |

## 12. Seguridad

- **Resource server** (plan 2.2): valida firma con `jwk-set-uri` interno y emisor con `issuer-uri` público. Sesión sin estado, CSRF desactivado (no hay cookies).
- **Rutas públicas:** solo health y Swagger. Todo lo demás exige JWT, también `/internal/**` aunque el Gateway no lo enrute (dominio, sección 9: la red interna no exime de autenticarse).
- **Roles:** `@PreAuthorize` con los de A.5. Las acciones del sistema (`horas`, `danios` internos) exigen SERVICIO: un SOCIO o un INSTRUCTOR que las llama directo recibe 403 (etapa 10 de 8.2).
- **Propiedad:** en el daño público, `reportadoPor` sale del `sub` del token, nunca del cuerpo (A.3).
- **Conversor temporal:** `RolesRealmConverter` convierte `realm_access.roles` en `ROLE_*`; si no hay roles, el usuario queda autenticado sin permisos (403 en todo lo que pide rol).
- **Token propio:** `club-servicio` con client credentials; el secreto llega por `CLUB_SERVICIO_CLIENT_SECRET` (decisión 0001), nunca escrito en el código.

## 13. Pruebas

```bash
cd ms-equipamiento && ./mvnw clean verify    # 131 tests, en cualquier orden; Docker tiene que estar corriendo (Testcontainers)
```

| Test | Tipo | Qué prueba |
|---|---|---|
| `EquipoTest` (22) | Unitario | R6 (39,5 no cambia; 40 sí; más de 40; en mantenimiento o fuera de servicio suma sin avisar), R7 desde cada estado, cada transición válida e inválida, `modificar` y `reparar` con R6 (0003) |
| `AptitudTest` (3) | Unitario | `compatibles()` |
| `EquipoServiceTest` (10), `DanioServiceTest` (3) | Mockito | 404, alta, R6 en el `PUT`, eventos pedidos o no según el caso (los dos de la 0003), fecha del daño con `Clock` fijo |
| `EquipoRepositoryTest` (10) | `@DataJpaTest` + PostgreSQL | Datos de 2.8, búsqueda de C.4 (M42 → 1, 3, 4), `setval` (el alta recibe un id mayor que 5: no se exige 6 porque otros tests comparten la base y el orden de ejecución cambia según la máquina), `data.sql` repetido no duplica ni pisa |
| `EquipoVersionTest` (2), `ReservaRepetidaTest` (1) | PostgreSQL | `@Version` rechaza al segundo y el reintento suma bien; la `reservaId` repetida da SQLState `23505` (y `ConstraintKind` llega `OTHER`) |
| `IdempotenciaTest` (5) | Services + PostgreSQL | Horas y daños repetidos con la misma reserva no duplican; 39,5 + 0,5 → EN_MANTENIMIENTO |
| `EventosPendientesTest` (10) | Services + PostgreSQL | Cada fila de C.8: daño desde cada estado, horas al límite, inicio de mantenimiento, `PUT` (con evento), reparación con horas cumplidas (sin evento), vuelta a OPERATIVO (sin evento) |
| `EventoEnLaMismaTransaccionTest` (2) | PostgreSQL, sin transacción del test | Si la transacción falla no queda evento, ni daño, ni cambio de estado; `MANDATORY` impide un evento suelto |
| `EquipoControllerTest` (11), `DanioControllerTest` (5), `EndpointsInternosTest` (13), `PingControllerTest` (2) | `@WebMvcTest` con la seguridad real y el manejador de commons, que llega solo desde 1.0.1 | Matriz de permisos fila por fila (2xx y 403), 401, 400, 404, 409; JSON de A.3 en modo estricto (contrato del proveedor); `reportadoPor` del token; 201 y 200 del daño interno |
| `ConcurrenciaAdviceTest` (3) | MockMvc | Versión → 409, unicidad → 409, otra violación → 500 con ProblemDetail |
| `ObservacionesClientTest` (3) | `MockRestServiceServer` | JSON de A.3, `Authorization: Bearer`, token pedido para `club-servicio`, 503 como excepción |
| `PedidoDeTokenTest` (2) | Servidor HTTP real que hace de Keycloak | Con el gestor real de `ClienteObservacionesConfig`: si Keycloak no contesta, el pedido del token falla a los 3 s (`OAuth2AuthorizationException`, causa `SocketTimeoutException`); si contesta, el token se lee bien y el pedido lleva `grant_type=client_credentials`. Comprobado que detecta el problema: con la versión anterior de la configuración, espera 10 s y falla |
| `ReintentoEventosTareaTest` (5) | Mockito + cliente real | 2xx entrega; 5xx deja pendiente; uno que falla no frena a los demás; **ms-observaciones detenido** (puerto cerrado): pendiente con intentos y entregado al volver |
| `RolesRealmConverterTest` (4) | Unitario | Roles con prefijo, `sub` como nombre, sin roles |
| `ArranqueTest` (5) | `@SpringBootTest` + PostgreSQL | Arranca con el `application.yml` real; health y Swagger públicos; ping sin token 401; gestor de tokens y registro `club-servicio` |
| `SwaggerDocumentacionTest` (6) | `@SpringBootTest` + PostgreSQL | Etapa 11, contra el `/v3/api-docs` real: están exactamente las 14 operaciones de A.5 y A.3, ninguna más; cada una con los roles de la matriz; esquema `bearer` JWT aplicado a todo; 201 en el alta de equipo; 201 y 200 en el daño interno; título y secciones |
| `SwaggerConfigTest` (4) | Unitario | `describirPermiso`: `hasRole`, `hasAnyRole` en orden, `isAuthenticated()` y sin anotación, y una expresión compuesta que se muestra tal cual |

**Verificado a mano en el compose:** `postgres`, `keycloak` y `ms-equipamiento` healthy; health 200 y ping sin token 401 desde la red interna; los cinco equipos cargados con `equipamiento_user`; tablas con sus claves foráneas, restricciones únicas y `version`.

**No probado** (sección 17): el 200 del ping con un token real, el token real de `club-servicio`, la entrega real del aviso y el recorrido de la etapa 7, porque falta el realm de A y el endpoint de eventos de ms-observaciones.

**Swagger revisado en el compose (etapa 11).** Con un `docker-compose.override.yml` local que publica el 8082: `/swagger-ui.html` responde 200 y `/v3/api-docs` muestra las 14 operaciones (las 10 públicas de A.5, ping incluido, y las 4 internas de A.3), cada una con sus roles, el botón "Authorize" y ninguna ruta que no exista. Los textos con tilde y "ñ" llegan en UTF-8.

## 14. Configuración

- **Dependencias:** sección 4.1.
- **Parámetros (`application.yml`):**

| Clave | Valor | Origen |
|---|---|---|
| `server.port` | 8082 | Plan 2.3 |
| `spring.datasource.url` | `jdbc:postgresql://postgres:5432/club?currentSchema=equipamiento` | Plan 2.7 |
| `spring.security.oauth2.resourceserver.jwt.issuer-uri` / `jwk-set-uri` | `http://localhost:8180/realms/club` / `http://keycloak:8080/.../certs` | Plan 2.2 |
| `spring.security.oauth2.client.registration.club-servicio` | client credentials, `client-id: club-servicio` | Plan 2.2 |
| `spring.security.oauth2.client.provider.keycloak.token-uri` | `http://keycloak:8080/realms/club/protocol/openid-connect/token` | Plan 2.2 |
| `clientes.observaciones.url` | `http://ms-observaciones:8083` | Decisión 0003 |
| `eventos.reintento.cron` | `0 */1 * * * *` | Anexo A.7 |

- **Variables de entorno** (decisión 0001, ya en el compose): `EQUIPAMIENTO_DB_USER`, `EQUIPAMIENTO_DB_PASSWORD`, `CLUB_SERVICIO_CLIENT_SECRET`.
- **Puerto:** 8082, sin publicar al host. Para Swagger en desarrollo, publicarlo en un `docker-compose.override.yml` local (no se sube) y abrir `http://localhost:8082/swagger-ui.html`.
- **Comandos:** `./scripts/build-all.sh` y `docker compose up --build -d postgres keycloak ms-equipamiento`. En Windows, desde PowerShell: Git Bash no encuentra `docker-credential-desktop` al construir la imagen. Para pasar de una base vieja a esta versión (columna `version`), `docker compose down -v`.

## 15. Integración con el resto

**Ofrece** (contratos en `docs/contratos/equipamiento.md` y `eventos.md`):

| A quién | Qué |
|---|---|
| D (proceso A, reevaluación), A (noches), B (reasignación) | `GET /internal/equipos/{id}` y la búsqueda; para R5 cada una compara `estado` y `aptitud` |
| B (cierre, en ms-observaciones) | Horas y daños idempotentes por `reservaId`; 409 `MODIFICACION_CONCURRENTE` reintentable |
| B (reasignación, en ms-observaciones) | El aviso de equipo no operativo, hasta un minuto después del cambio |
| Socios, instructores y comisión por el Gateway | `/api/equipos/**` |

**Usa:** `club-commons` 1.0.1 (excepciones, `Problemas`, manejador); el realm y el cliente `club-servicio` de A; el endpoint de eventos de ms-observaciones (B); la ruta `/api/equipos/**` del Gateway (C).

**Para B en `EquipamientoClient`:** traducir el 409 `MODIFICACION_CONCURRENTE` a una excepción que Resilience4j reintente (decisión 0003, punto 7). Hecho: documento 05 y decisión 0006, punto 4.

**Para las demás, `SwaggerConfig` se puede copiar** en ms-socios y ms-observaciones (A, D) cambiando solo el título y la descripción del bean `OpenAPI`. El esquema `bearer` JWT y el customizer de roles no dependen de ms-equipamiento: leen el `@PreAuthorize` de cualquier controller. Un cuidado al copiarlo: la traducción de roles solo **resume** las expresiones que son enteramente `hasRole(...)` o `hasAnyRole(...)` ("Roles: X, Y"). Las compuestas, como las de propiedad (por ejemplo, `hasRole('SOCIO') and #id == authentication.name`), se muestran **completas**, con "Permiso: ", para no esconder la condición (sección 6). No hay que "mejorar" la traducción para que las resuma: el permiso real incluye la condición.

**No le corresponde:** reservas, noches, R3, R17, el 422 de R5 (ms-observaciones), el conversor de roles definitivo (A).

## 16. Relación con el enunciado

Con la sección 12 del dominio v4:

- **Microservicio con responsabilidad coherente:** es dueño de los equipos y de R5–R7, no un CRUD suelto.
- **Colaboración real entre servicios:** responde a ms-observaciones en el proceso A y le avisa en el proceso C (evento pendiente).
- **Fallas:** si ms-observaciones no responde, el aviso no se pierde (dominio, sección 8).
- **Keycloak, JWT y roles:** resource server, autorización por rol y token de servicio con client credentials.
- **Persistencia relacional con estrategia explicada:** esquema `equipamiento` propio, usuario propio, `@Version` y restricciones únicas para la idempotencia.
- **APIs REST con validación y errores coherentes:** 400, 403, 404, 409 con el ProblemDetail de commons.
- **JAR común:** usa `club-commons` desde el `.m2`, sin copiar código.
- **Swagger** con springdoc y **Docker Compose** con healthcheck.

## 17. Limitaciones y pendientes

- **Conversor de roles temporal.** `config/RolesRealmConverter` existe solo porque `club-commons/seguridad/` (A) todavía no está publicado. Cuando A lo publique: subir la versión de commons en el `pom.xml`, usar su conversor en `SeguridadConfig` (una línea) y borrar `RolesRealmConverter` y su test (decisión 0003, punto 6).
- **401 y 403 del filtro sin ProblemDetail**, por el mismo motivo: llegan con el `AuthenticationEntryPoint` y el `AccessDeniedHandler` de A.
- **Valores de los enums fijados en la base.** Hibernate crea las columnas de enum (`tipo`, `aptitud`, `habilitacion_requerida`, `estado`) con un `check` que enumera los valores, y `ddl-auto: update` no lo modifica. Si algún día se agrega un valor a un enum, hay que recrear la base con `docker compose down -v`. No se espera que pase: los valores son contrato (A.2).
- **Resuelto: autoconfiguración de errores en `@WebMvcTest`.** Con commons 1.0.0, `@WebMvcTest` no cargaba `ErroresAutoConfiguration` y cada test de controller la importaba a mano. Desde commons 1.0.1 (decisión 0004) llega sola: el pom usa 1.0.1, se sacaron los `@ImportAutoConfiguration` de `EquipoControllerTest`, `DanioControllerTest` y `EndpointsInternosTest`, y los 119 tests siguen pasando.
- **La misma `reservaId` en dos equipos distintos.** Las horas y los daños internos son idempotentes por `reservaId` sin mirar el equipo de la ruta: si una reserva ya registrada llegara con otro equipo, la respuesta devuelve el estado del equipo donde se registró primero, sin error. No debería pasar (una reserva usa un solo equipo y se cierra una vez), así que no se inventó un código para ese caso.
- **Pendiente para el Hito 2 (etapa 7 del plan 8.2): el aviso de punta a punta.** Con tests quedó probado el cliente (JSON de A.3, cabecera `Authorization`, token pedido para `club-servicio`), la tarea (2xx marca entregado; 5xx o ms-observaciones caído lo deja pendiente con el intento y el error; al volver se entrega) y que la aplicación arranca con el `AuthorizedClientServiceOAuth2AuthorizedClientManager`. Lo que **no** se pudo probar todavía, porque depende de piezas que no existen:
  - **El token real de Keycloak.** Necesita el realm de A (`infra/keycloak/realm-club.json`) con el cliente `club-servicio`, su service account con el rol SERVICIO y el secreto `club-servicio-dev-secret` (decisión 0001). En los tests el gestor de tokens es simulado.
  - **La entrega real a ms-observaciones.** Necesita `POST /internal/eventos/equipos-no-operativos`, que es de B en ms-observaciones (`cierre/` y `reasignacion/`, otra tarea; A.3: "dueña B de los dos lados"), no de D.
  - **El recorrido de la etapa 7:** daño en un cierre → evento → reserva futura reasignada; con ms-observaciones detenido el evento queda pendiente y se entrega al volver. Se prueba con `docker compose` cuando estén las dos piezas.
- **Resuelto: el pedido del token no tenía timeout.** Spring Security 6.5 pide el token de `club-servicio` con su propio cliente (`DefaultClientCredentialsTokenResponseClient`, con un `RestTemplate` sin timeouts), que no usaba la fábrica de 3 s del `RestClient`. Un Keycloak que aceptara la conexión pero no contestara dejaba la tarea de eventos esperando para siempre, y con ella el hilo de las tareas programadas. Ahora `ClienteObservacionesConfig.pedidoDeToken()` usa la misma fábrica de 3 s (decisión 0003, punto 9; lo prueba `PedidoDeTokenTest`). Peor caso de una vuelta por evento: hasta 6 s para el token, solo cuando no está guardado (se reutiliza hasta 60 s antes de vencer), más 6 s para el aviso, o sea 12 s. Con ms-observaciones o Keycloak detenidos falla enseguida. Lo encontré revisando la misma configuración en ms-observaciones (documento 05, sección 17).
- **Sin límite de intentos.** Un evento que ms-observaciones rechaza siempre (por ejemplo, un 4xx por un error de contrato) se reintenta cada minuto para siempre y deja un `warn` en el log en cada vuelta. No se descarta para no perder un aviso; si pasa, se ve en el log y en `ultimo_error`.
- **Resuelto: reintento del 409 `MODIFICACION_CONCURRENTE` en el cliente.** `EquipamientoClient` de ms-observaciones lo convierte en `ModificacionConcurrenteException`, que Resilience4j reintenta con los valores de A.7 mientras los demás 4xx siguen sin reintentarse; si se agotan los intentos, el cierre recibe 503 (documento 05; decisión 0006, punto 4).
- **Errores no documentados en Swagger.** Las operaciones muestran sus respuestas correctas (200 o 201) pero no los errores que pueden dar (400, 401, 403, 404, 409). La etapa 11 no lo exige; documentarlo es agregar `@ApiResponse` por cada error posible en las 14 operaciones. Mientras tanto, los errores están en la sección 11 y en `docs/contratos/equipamiento.md`.
- **Versión fija en el título de Swagger.** `SwaggerConfig` dice "1.0.0" escrito a mano; si cambia la versión del `pom.xml`, hay que cambiarlo también.
