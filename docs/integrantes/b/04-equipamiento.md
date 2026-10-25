# 04 · ms-equipamiento
Autora: Milagros Cerutti (B) · MR: pendiente · Estado: en desarrollo · Decisiones: `docs/decisiones/0003-equipamiento.md`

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
| Dependencias | Copiar la lista completa del plan 2.1 | Solo las que este servicio usa: `web`, `validation`, `data-jpa`, `oauth2-resource-server`, `oauth2-client` (token de servicio para el aviso, plan 2.1), `actuator` (healthcheck, 2.3), `springdoc-openapi-starter-webmvc-ui` 2.8.17 (Swagger), `postgresql`, `club-commons` 1.0.0. Tests: `spring-boot-starter-test`, `spring-security-test`, Testcontainers PostgreSQL. **No** lleva Resilience4j ni Caffeine: no consume APIs externas, y para el aviso la tarea programada ya es el reintento (4.6) |
| Lombok | Usarlo en las entidades (el plan 2.1 lo permite solo ahí) | Sin Lombok. Las entidades no tienen setters: el estado cambia solo por métodos con reglas (4.4), y los getters escritos a mano son pocos. Una herramienta menos que explicar |
| Empaquetado | — | Con `spring-boot-maven-plugin` (es una aplicación, al revés que commons). Dockerfile de 8.3: copia `target/*.jar` sobre `eclipse-temurin:21-jre` |
| Paquetes | Por capa (`controller/`, `service/`...) | Por funcionalidad (plan 2.1): `equipo/`, `danio/`, `evento/`, `config/`, cada uno con su `dto/` |
| `Clock` | `Instant.now()` | Un bean `Clock` en UTC (plan 2.1). Lo usan la fecha del daño y `ocurridoEn` del evento, y los tests lo fijan |

### 4.2 Seguridad

| Decisión | Alternativas | Elegida y por qué |
|---|---|---|
| Resource server | — | `SeguridadConfig` con `oauth2ResourceServer().jwt()`, `@EnableMethodSecurity` y sesión `STATELESS`. `issuer-uri: http://localhost:8180/realms/club` (para validar `iss`) y `jwk-set-uri: http://keycloak:8080/realms/club/protocol/openid-connect/certs` (para bajar las claves por la red interna). Con `jwk-set-uri`, Spring no llama a Keycloak al arrancar (plan 2.2), así que el servicio queda healthy aunque el realm de A todavía no esté importado |
| Rutas públicas | — | `permitAll` solo en `/actuator/health`, `/v3/api-docs/**`, `/swagger-ui/**` y `/swagger-ui.html` (plan 2.2); `anyRequest().authenticated()` en todo lo demás. Esto además evita que un anónimo llegue al 403 del manejador de commons (documento 03, sección 17) |
| Autorización | Reglas por URL en `SeguridadConfig` | `@PreAuthorize` en cada endpoint (plan 2.2 y dominio, sección 9), con los roles de A.5: un endpoint se lee y se prueba con su permiso al lado |
| Conversor de roles, si A todavía no lo publicó | a) Esperar a A; b) escribirlo en `club-commons/seguridad/` | **Hoy `club-commons/seguridad/` no existe.** Sin conversor, Spring arma las autoridades con el claim `scope` y ningún `hasRole` funciona. Decisión 0003: una clase **temporal** en mi paquete, `equipamiento/config/RolesRealmConverter`, que lee `realm_access.roles` y los convierte en `ROLE_*`, con un comentario que dice que se borra cuando llegue el de A. No toco el paquete de A (CLAUDE.md, regla 3). Cuando A lo publique, el cambio es una línea en `SeguridadConfig` y borrar la clase; los tests de seguridad no cambian porque usan `jwt().authorities(...)` |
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
| Tests de repositorio | H2 | `@DataJpaTest` con Testcontainers PostgreSQL (plan 2.1). Docker tiene que estar corriendo |

### 4.4 El equipo y sus reglas

| Decisión | Alternativas | Elegida y por qué |
|---|---|---|
| Dónde viven R6 y R7 | En el service, con `setEstado(...)` | En métodos de la entidad `Equipo`, sin setter de `estado`: `registrarHoras(h)`, `reportarDanio()`, `iniciarMantenimiento()`, `finalizarMantenimiento()`, `reparar()`. Cada uno devuelve si el equipo **dejó de estar operativo**, que es lo único que dispara un evento (C.8). Las reglas se prueban sin base ni Spring |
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
| Controllers | Uno solo | Uno para `/api/equipos`, uno para `/internal/equipos` y uno para los daños: los permisos de los internos son distintos y así no se mezclan |
| DTO | Exponer la entidad | `record` en `dto/` con mapeo a mano `desde(...)` (plan 2.1). `EquipoDTO` con los nueve campos de A.3, en el mismo orden. El mismo DTO en `/api` y en `/internal` (A.3) |
| Cuerpos sin contrato en A.3 | — | El de `GET /{id}/danios` (`id`, `equipoId`, `reservaId`, `reportadoPor`, `descripcion`, `fecha`), el del `POST`/`PUT` de equipos (los campos editables de `EquipoDTO`) y el del ping (`servicio`, `usuario` = `sub`). Los define la dueña y se documentan en Swagger (A.5) |
| Idempotencia (A.3) | — | Horas: la segunda vez con la misma `reservaId` responde 200 con el estado actual y no suma. Daño: la segunda vez responde **200** con el mismo daño (la primera, 201) |
| Validación | — | `horas` positivas; `descripcion` no vacía; en el alta, `nombre` no vacío, enums no nulos, umbral de viento y horas de mantenimiento positivos |
| Contratos | — | Se copian a `docs/contratos/equipamiento.md` y `docs/contratos/eventos.md` (plan 2.6 y 2.4), y un test de proveedor verifica los campos del JSON de A.3 (plan 8.1) |

### 4.6 Evento pendiente y reintento

| Decisión | Alternativas | Elegida y por qué |
|---|---|---|
| Garantía de entrega | Llamar a ms-observaciones dentro del mismo pedido y no guardar nada | **Evento pendiente** (el patrón se llama *transactional outbox*): el cambio de estado y el `EventoPendiente` se guardan en la misma `@Transactional` (proceso C, paso 5). Si la transacción falla, no queda ni el cambio ni el evento; si se confirma, el evento existe aunque ms-observaciones esté caído |
| Quién lo entrega | a) Intentarlo enseguida, después del commit, en el mismo hilo del pedido; b) solo la tarea programada | **b): solo la tarea programada** (decisión 0003), con `eventos.reintento.cron` cada minuto (A.7). Con a), el `POST /internal/equipos/{id}/danios` de un cierre esperaría a que ms-observaciones reasigne todas las reservas (que a su vez llama a ms-equipamiento y a ms-socios). Esa cadena puede pasar los 3 s de timeout del cliente de ms-observaciones, que entonces respondería 503 al cierre aunque el daño se haya guardado. Con b) el pedido responde enseguida y el aviso llega en menos de un minuto. El costo es esa demora, que en el E2E del hito 2 se espera |
| Tarea | — | `@Scheduled(cron = "${eventos.reintento.cron}")` con `@EnableScheduling`. Recorre los no entregados por `id` (orden de ocurrencia), manda cada uno y lo marca entregado solo con 2xx (A.3). Si falla, suma un intento, guarda el último error y sigue en la próxima vuelta |
| Token | — | `RestClient` con `OAuth2ClientHttpRequestInterceptor` y el registro `club-servicio` (client credentials), con `AuthorizedClientServiceOAuth2AuthorizedClientManager`, que funciona fuera de un pedido HTTP (plan 2.2). Timeouts de conexión y lectura de 3 s (plan 2.1). `token-uri` por la red interna (`http://keycloak:8080/...`) |
| Resilience4j | `@Retry` y `@CircuitBreaker` como los otros clientes | No: A.7 define instancias para `socios`, `equipamiento`, `horizons` y `openmeteo`, no para este aviso. Reintentar dentro de cada vuelta duplicaría lo que ya hace la tarea |
| JSON | — | Exactamente el de A.3: `eventoId` (UUID generado al crear el evento), `equipoId`, `estadoNuevo`, `motivo` (`DANIO` o `MANTENIMIENTO`), `ocurridoEn` |
| URL de ms-observaciones | Escrita en el código | Clave nueva (no está en A.7, decisión 0003): `clientes.observaciones.url`, con valor `http://ms-observaciones:8083` |

Consecuencias:
- Mientras A no publique `seguridad/`, ms-equipamiento tiene un conversor de roles propio y temporal, y el 401 del filtro sale sin ProblemDetail.
- Los nombres que el plan no define (`RegistroHoras`, `clientes.observaciones.url`, los cuerpos de 4.5) y los bordes de R6 están en `docs/decisiones/0003-equipamiento.md`.
- Para probar el aviso de punta a punta hace falta ms-observaciones con el endpoint de eventos (otra tarea de B) y el realm de A con el rol SERVICIO en `club-servicio`. Hasta entonces, el aviso se prueba con un servidor simulado (`MockRestServiceServer`) y queda pendiente en el compose.

<!-- Secciones 5 a 16: se completan antes del MR -->

## 17. Limitaciones y pendientes

- **Conversor de roles temporal.** `config/RolesRealmConverter` existe solo porque `club-commons/seguridad/` (A) todavía no está publicado. Cuando A lo publique: subir la versión de commons en el `pom.xml`, usar su conversor en `SeguridadConfig` (una línea) y borrar `RolesRealmConverter` y su test (decisión 0003, punto 6).
- **401 y 403 del filtro sin ProblemDetail**, por el mismo motivo: llegan con el `AuthenticationEntryPoint` y el `AccessDeniedHandler` de A.
- **Valores de los enums fijados en la base.** Hibernate crea las columnas de enum (`tipo`, `aptitud`, `habilitacion_requerida`, `estado`) con un `check` que enumera los valores, y `ddl-auto: update` no lo modifica. Si algún día se agrega un valor a un enum, hay que recrear la base con `docker compose down -v`. No se espera que pase: los valores son contrato (A.2).
- **Autoconfiguración de errores en `@WebMvcTest` (commons 1.0.1, tarea aparte después de este MR).** `@WebMvcTest` solo carga una lista fija de autoconfiguraciones y `ErroresAutoConfiguration` no está en ella, así que sin nada más los 400, 403 y 404 de los tests salen con el formato de Spring y no con el de A.4. Mientras tanto, cada test de controller la importa a mano con `@ImportAutoConfiguration(ErroresAutoConfiguration.class)`. En 1.0.1, commons la registra también en `META-INF/spring/org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureWebMvc.imports` y los tests de las cuatro integrantes dejan de necesitar el import.
- **La misma `reservaId` en dos equipos distintos.** Las horas y los daños internos son idempotentes por `reservaId` sin mirar el equipo de la ruta: si una reserva ya registrada llegara con otro equipo, la respuesta devuelve el estado del equipo donde se registró primero, sin error. No debería pasar (una reserva usa un solo equipo y se cierra una vez), así que no se inventó un código para ese caso.
- **Pendiente para el Hito 2 (etapa 7 del plan 8.2): el aviso de punta a punta.** Con tests quedó probado el cliente (JSON de A.3, cabecera `Authorization`, token pedido para `club-servicio`), la tarea (2xx marca entregado; 5xx o ms-observaciones caído lo deja pendiente con el intento y el error; al volver se entrega) y que la aplicación arranca con el `AuthorizedClientServiceOAuth2AuthorizedClientManager`. Lo que **no** se pudo probar todavía, porque depende de piezas que no existen:
  - **El token real de Keycloak.** Necesita el realm de A (`infra/keycloak/realm-club.json`) con el cliente `club-servicio`, su service account con el rol SERVICIO y el secreto `club-servicio-dev-secret` (decisión 0001). En los tests el gestor de tokens es simulado.
  - **La entrega real a ms-observaciones.** Necesita `POST /internal/eventos/equipos-no-operativos`, que es de B en ms-observaciones (`cierre/` y `reasignacion/`, otra tarea; A.3: "dueña B de los dos lados"), no de D.
  - **El recorrido de la etapa 7:** daño en un cierre → evento → reserva futura reasignada; con ms-observaciones detenido el evento queda pendiente y se entrega al volver. Se prueba con `docker compose` cuando estén las dos piezas.
- **Sin límite de intentos.** Un evento que ms-observaciones rechaza siempre (por ejemplo, un 4xx por un error de contrato) se reintenta cada minuto para siempre y deja un `warn` en el log en cada vuelta. No se descarta para no perder un aviso; si pasa, se ve en el log y en `ultimo_error`.
