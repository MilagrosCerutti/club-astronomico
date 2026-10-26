# 05 · ms-observaciones: clientes HTTP y EquipamientoClient
Autora: Milagros Cerutti (B) · MR: pendiente · Estado: en diseño (secciones 1 a 4) · Decisiones: `docs/decisiones/0003-equipamiento.md` (punto 7), `docs/decisiones/0006-clientes-http-observaciones.md` (se propone con esta tarea)

## 1. Objetivo funcional

ms-observaciones no guarda socios ni equipos. Cada vez que necesita saber si un socio puede reservar o si un telescopio está operativo, se lo pregunta a ms-socios o a ms-equipamiento; y cuando se cierra una sesión, les informa las horas de uso, el daño o la inasistencia. Esta tarea arma la base de esas llamadas para que A (cliente de socios y noches), D (reservas y reevaluación) y B (cierre y reasignación) las usen sin ocuparse de:

- **Con qué identidad se pregunta.** Si una persona está haciendo un pedido, las consultas viajan con su token; las acciones del sistema (sumar horas, registrar un daño o una inasistencia) y las tareas programadas, con el token del propio servicio.
- **Cuánto esperar.** Ninguna llamada espera más de 3 s para conectar ni más de 3 s para leer la respuesta.
- **Qué hacer si el otro servicio falla.** Reintentar unas pocas veces con espera creciente y, si sigue fallando, dejar de insistir durante un rato (circuit breaker).
- **Cómo se ve el error.** Si ms-equipamiento no responde, el club contesta 503 `SERVICIO_NO_DISPONIBLE`; si el equipo no existe, 404 `EQUIPO_NO_ENCONTRADO`, con el ProblemDetail de siempre.

Además, la tarea escribe el cliente real de ms-equipamiento (`EquipamientoClient`), que reemplaza al falso del esqueleto.

## 2. Relación con el dominio

- **Proceso A, paso 3** (dominio §6): ms-observaciones pide el equipo a ms-equipamiento para controlar R5. Lo hace D con `obtenerEquipo`, con el token de la socia.
- **Proceso B, pasos 1 y 7**: la reevaluación consulta el estado del equipo de cada reserva y de cada noche. Es una tarea programada, sin pedido HTTP: va con el token de servicio.
- **Proceso C, pasos 2, 4 y 6**: el cierre manda las horas (`registrarHoras`) y el daño (`reportarDanio`) con el token de servicio; la reasignación busca equivalentes (`buscarOperativos`, plan C.4).
- **Proceso D, paso 1**: al crear una noche, A pide el estado de cada equipo con el token del instructor.
- **Dominio §8 (fallas y resiliencia)**: "Resilience4j, con timeout, reintentos con espera creciente y circuit breaker sobre todos los clientes HTTP". Las filas de ms-equipamiento y ms-socios dicen qué hace cada llamadora cuando el otro no responde (503 al reservar, al crear una noche y en un cierre; último estado conocido en la reevaluación; REACOMODO_PENDIENTE en la reasignación). Esta tarea solo garantiza que esa falla llegue siempre como `ServicioNoDisponibleException` (plan A.6); la decisión es de cada llamadora.
- **Dominio §8, última fila**: las llamadas del cierre "son idempotentes por reserva, así que se pueden reintentar sin duplicar nada". Eso es lo que hace seguro reintentar un `POST` de horas o de daño.
- **Dominio §9, "Llamadas entre servicios"**: "las consultas en nombre del usuario reenvían su JWT; las acciones del sistema y las tareas programadas usan el token del cliente de servicio. Así un socio no puede sumarle horas a un equipo llamando a un endpoint directamente."

No implementa ninguna regla R1–R20: trae los datos con los que las otras las controlan.

## 3. Responsabilidad arquitectónica

Plan 2.6 y 3: `config/ClientesHttpConfig` y `cliente/equipamiento/` de ms-observaciones son de B, igual que `clientes.yml`. Es de B porque B es dueña de ms-equipamiento (sabe qué devuelve cada endpoint interno y cuándo responde 409) y de la infraestructura común; los clientes HTTP con tokens son la "pieza de infraestructura" de su porción vertical (plan 3).

La configuración es **una sola para los dos clientes internos**: `SociosClient` (A) y `EquipamientoClient` (B) usan los mismos timeouts, la misma forma de elegir el token y los mismos valores de Resilience4j (A.7). Si cada una armara la suya, el mismo error se resolvería de dos maneras.

En el grafo del plan 1, `EquipamientoClient` es la flecha `EQ` a la que apuntan `R` y `RE` (D), `N` (A) y `CI` (B). No depende de ningún bean de otra integrante: solo del `RestClient` que arma `ClientesHttpConfig`. Así no puede formar ciclos.

**Qué no le corresponde:**
- `SociosClient` real, su traducción de errores y la pregunta del 404 de ms-socios → 422 `R1_SOCIO_NO_HABILITADO` (decisión 0005, punto 6): son de A. Esta tarea le deja lista la configuración y un patrón para copiar.
- Qué hace cada llamadora con un 503 (dominio §8): es de quien llama.
- Controlar R5 con el equipo recibido (C.2): es de D.
- Las APIs externas (Horizons, Open-Meteo) y sus instancias de Resilience4j en `factibilidad.yml`: son de C.
- La seguridad del servicio (`SeguridadConfig`) y los tests del esqueleto: son de D.

## 4. Decisiones de diseño

### 4.1 Verificaciones previas

| Qué | Resultado |
|---|---|
| `club-commons` en el pom de ms-observaciones | **1.0.1** (`<club-commons.version>1.0.1</club-commons.version>`), como pide la decisión 0004 |
| Dependencias que necesita esta tarea | Ya están en el pom de D: `spring-boot-starter-oauth2-client`, `resilience4j-spring-boot3` 2.3.0, `spring-boot-starter-aop`, `spring-boot-starter-web` (trae `RestClient`). No hay que tocar el pom |
| Interfaces y tipos de B en el esqueleto contra A.6 | Coinciden: `EquipamientoClient` con las cuatro firmas exactas; `Equipo` con los nueve campos de `EquipoDTO` (A.3) y `habilitacionRequerida` como `TipoHabilitacion` de `cliente/socios`; `TipoEquipo`, `Aptitud` y `EstadoEquipo` con los valores de A.2. También coinciden `SociosClient`, `Elegibilidad`, `ReasignacionService` y `CierreService`. `Reserva` todavía es provisoria (decisión 0005, punto 5): no afecta a esta tarea |
| `clientes.yml` | Existe, solo con un comentario (decisión 0005, punto 1) y ya importado por el `application.yml` |
| Registro de `club-servicio` | No está: la decisión 0005, punto 9, lo deja en `clientes.yml`, para B. El compose ya le pasa `CLUB_SERVICIO_CLIENT_SECRET` a ms-observaciones |
| **Choque con tests de D** | `ArranqueTest.sinPerfilFakeNoHayNingunFake` exige que, **sin** el perfil `fake`, no exista ningún `EquipamientoClient`. En cuanto exista el real con `@Profile("!fake")`, esa línea falla. Y si borro `FakeEquipamientoClient`, como dice la decisión 0005 ("Consecuencias", B), `PerfilFakeTest` deja de compilar porque lo importa. Los dos son archivos de D: no los modifico (pregunta 1, al final) |

### 4.2 Cliente HTTP y timeouts

| Decisión | Alternativas | Elegida y por qué |
|---|---|---|
| Cliente | `RestTemplate`, `WebClient`, OpenFeign | `RestClient` (plan 2.1). Es el cliente síncrono moderno de Spring 6, y la llamada se hace en el mismo hilo del pedido: así el contexto de seguridad (el token de la usuaria) está disponible sin hacer nada |
| Timeouts | `TimeLimiter` de Resilience4j | En la fábrica de pedidos (`SimpleClientHttpRequestFactory`): conexión 3 s y lectura 3 s (plan 2.1 y A.7). `TimeLimiter` sirve para llamadas asíncronas; en una síncrona, el hilo seguiría bloqueado aunque el límite venza. Es la misma fábrica que usa `ObservacionesClient` en ms-equipamiento |
| Un `RestClient` por servicio | Uno solo con la URL completa en cada llamada | Dos beans, `clienteSocios` y `clienteEquipamiento`, cada uno con su URL base, los timeouts y el interceptor de token. Quien lo usa escribe solo la ruta (`/internal/equipos/{id}`). A inyecta `RestClient clienteSocios` (el nombre del parámetro elige el bean, igual que en ms-equipamiento) |
| URLs base | Escritas en el código | Claves nuevas, con el patrón de `clientes.observaciones.url` (decisión 0003, punto 5): `clientes.socios.url: http://ms-socios:8081` y `clientes.equipamiento.url: http://ms-equipamiento:8082` (puertos de 2.3). A.7 no las define: van en la decisión 0006. Se leen con `@Value`, como en ms-equipamiento: son dos textos sueltos, no un grupo de parámetros |
| Configuración reutilizable en los tests | Repetirla en cada test | Un método estático `configurar(builder, ...)`, como en ms-equipamiento: el test aplica exactamente la misma configuración y después engancha su servidor simulado |

### 4.3 Qué token lleva cada llamada (plan 2.2)

El plan 2.2 dice: `consultarElegibilidad`, `obtenerEquipo` y `buscarOperativos` reenvían el token de la usuaria si hay un pedido autenticado y, si no, usan el de servicio; `registrarInasistencia`, `registrarHoras` y `reportarDanio` usan **siempre** el de servicio. "Se elige por método del cliente, no por contexto."

| Decisión | Alternativas | Elegida y por qué |
|---|---|---|
| Cómo sabe el interceptor qué tipo de llamada es | a) Dos `RestClient` por servicio, uno "usuaria o servicio" y otro "siempre servicio"; b) cada método del cliente marca su pedido con un atributo; c) **el método HTTP** | **c)** En A.3 los tres métodos de consulta son exactamente los tres `GET` internos y las tres acciones son exactamente los tres `POST`. Entonces la regla del plan se lee igual desde el pedido: **`GET` = consulta, cualquier otro método = acción del sistema**. A no tiene que acordarse de marcar nada ni de elegir entre dos clientes (la configuración "le sirve sin cambios"). El costo: si algún día una consulta fuera `POST`, saldría con el token de servicio; queda escrito en la decisión 0006 (pregunta 2) |
| Consulta con una persona autenticada | Pedir siempre el token de servicio | Se reenvía el JWT que llegó en el pedido (`JwtAuthenticationToken` del `SecurityContextHolder`) como `Authorization: Bearer`. Así ms-socios aplica su propia regla (un SOCIO solo ve su elegibilidad, A.3) y queda registrado quién preguntó (dominio §9). Si el pedido lo hizo ms-equipamiento con su token de servicio (aviso de eventos), lo que se reenvía es ese token, que tiene SERVICIO |
| Consulta sin persona (tarea programada) y todas las acciones | — | Token de `club-servicio` con client credentials, con `OAuth2ClientHttpRequestInterceptor` (plan 3) |
| Gestor del token de servicio | `DefaultOAuth2AuthorizedClientManager` | `AuthorizedClientServiceOAuth2AuthorizedClientManager` (plan 2.2). El Default guarda el token en la sesión del pedido HTTP actual; en una tarea programada no hay pedido y falla. Este lo guarda en memoria (`OAuth2AuthorizedClientService`) y lo reutiliza hasta que vence. Es el mismo bean que ya funciona en ms-equipamiento |
| Para quién se guarda el token de servicio | El valor por defecto: la persona del pedido actual | **Un único "dueño" fijo para el token de servicio.** Por defecto, el interceptor de Spring guarda el token a nombre de quien esté autenticado; como en este servicio una acción (`registrarHoras` en un cierre) ocurre dentro del pedido de una socia, se pediría y guardaría un token de servicio distinto **por cada persona**. Con un dueño fijo hay uno solo para todo el servicio, que se renueva al vencer. No cambia qué token se manda: siempre es el de `club-servicio` |
| Dónde se escribe | Dentro de cada cliente | Un interceptor, `config/TokenInterceptor`, que se engancha en los dos `RestClient`. Una sola clase decide, y se prueba una vez para los dos clientes |
| Registro de `club-servicio` | En el `application.yml` | En `clientes.yml` (decisión 0005, punto 9), igual al de ms-equipamiento: `client_credentials`, `client-secret: ${CLUB_SERVICIO_CLIENT_SECRET}` y `token-uri` por la red interna (`http://keycloak:8080/...`, plan 2.2). Con `token-uri` explícito, Spring no llama a Keycloak al arrancar |

Revisé que el reenvío no produzca un 403 inesperado: la consulta de elegibilidad de **otra** persona (la reasignación de B, C.4) nunca ocurre dentro del pedido de un SOCIO. Ocurre en el endpoint de eventos (token de servicio de ms-equipamiento) o en la reevaluación (sin persona: token de servicio).

### 4.4 Resilience4j (`clientes.yml`, A.7)

| Decisión | Alternativas | Elegida y por qué |
|---|---|---|
| Instancias | Una sola para los dos servicios | `socios` y `equipamiento` (A.7), cada una con su circuito: si ms-socios se cae, no se corta el acceso a ms-equipamiento |
| Valores | — | Exactamente A.7. Retry: `max-attempts: 4` (la primera llamada más 3 reintentos), `wait-duration: 500ms`, `enable-exponential-backoff: true`, `exponential-backoff-multiplier: 2` (esperas de 0,5 s, 1 s y 2 s). Circuit breaker: `sliding-window-size: 10`, `failure-rate-threshold: 50`, `wait-duration-in-open-state: 30s`. Un test lee las instancias cargadas y compara con estos valores |
| Repetición | Escribir los valores dos veces | Una configuración compartida (`configs.clientes`) y las dos instancias con `base-config: clientes`. No uso `configs.default`, porque se aplicaría también a las instancias de C (`horizons`, `openmeteo`) desde otro archivo |
| Qué no se reintenta | — | `ignore-exceptions: HttpClientErrorException` (todos los 4xx, A.7): un 404 o un 400 van a dar lo mismo la segunda vez. Se reintentan los 5xx, el timeout y la conexión rechazada (`ResourceAccessException`) y la falla al pedir el token (Keycloak caído) |
| **El 409 `MODIFICACION_CONCURRENTE`** (pendiente de la decisión 0003, punto 7) | a) Sacar `HttpClientErrorException` de `ignore-exceptions` y reintentar todos los 4xx; b) `retry-exceptions` con una condición sobre el cuerpo | El cliente reconoce el 409 cuyo ProblemDetail trae `codigo: MODIFICACION_CONCURRENTE` y lo convierte en una excepción propia, `ModificacionConcurrenteException`, que **no** hereda de `HttpClientErrorException`. Como no está en `ignore-exceptions`, Resilience4j la reintenta con los valores de A.7, y los demás 4xx (incluido cualquier otro 409) siguen sin reintentarse. Es seguro: horas y daño son idempotentes por `reservaId`, y el reintento vuelve a leer el equipo. No cambia ningún contrato |
| 4xx en el circuit breaker | Contarlos como fallas (valor por defecto) | `ignore-exceptions` también en el circuito, con `HttpClientErrorException` y `ModificacionConcurrenteException`. Un 404 o un 409 significan que ms-equipamiento **respondió**; si contaran como fallas, cinco socias pidiendo un equipo inexistente abrirían el circuito y dejarían a todas sin servicio 30 s. Leo así el "`ignore-exceptions` con los errores 4xx" de A.7 (pregunta 3) |
| Circuito abierto | Reintentarlo como cualquier falla | `CallNotPermittedException` en el `ignore-exceptions` del retry: con el circuito abierto, reintentar solo suma 3,5 s de espera para recibir el mismo rechazo. A.7 no lo dice; va en la decisión 0006 (pregunta 3) |
| Orden | — | El de Resilience4j por defecto: el reintento envuelve al circuito. Cada intento cuenta en el circuito, y cuando se abre, el reintento corta enseguida (fila anterior) |

### 4.5 `EquipamientoClient` real

| Decisión | Alternativas | Elegida y por qué |
|---|---|---|
| Perfil | — | `@Profile("!fake")` (plan 2.5 y CLAUDE.md, regla 7): nunca hay dos beans de `EquipamientoClient` |
| Dónde van `@Retry` y `@CircuitBreaker`, y dónde se traducen los errores | a) Una sola clase con `fallbackMethod`; b) **dos clases** | **b)** `EquipamientoHttp` hace solo las llamadas HTTP y lleva `@Retry(name = "equipamiento")` y `@CircuitBreaker(name = "equipamiento")`. `EquipamientoClientImpl` implementa la interfaz, llama a `EquipamientoHttp` y traduce **lo que queda después de los reintentos**. Tienen que ser dos beans porque las anotaciones funcionan con un proxy de Spring: una llamada de un método a otro dentro de la misma clase no pasa por el proxy y no se reintentaría. Con `fallbackMethod` cabría en una clase, pero el método se encuentra por nombre y firma en tiempo de ejecución (un error de tipeo aparece recién cuando falla), y harían falta cuatro, uno por método de la interfaz |
| Respuesta | Un `EquipoDTO` propio y mapearlo a `Equipo` | Se lee el JSON directamente en el `record` `Equipo`: A.6 lo define "con los mismos campos que `EquipoDTO`" justamente para eso. Los cuerpos de los `POST` sí son `record` propios en `cliente/equipamiento/dto` (`{reservaId, horas}` y `{reservaId, reportadoPor, descripcion}`, A.3) |
| `buscarOperativos(tipo, aptitud)` | — | `GET /internal/equipos?tipo=&aptitud=&estado=OPERATIVO` (A.3). Un parámetro `null` no se manda (en el endpoint son opcionales). La lista ya llega ordenada por `id` y con los `AMBAS` incluidos: el cliente no filtra nada |
| Respuestas de horas y daño | Devolverlas | Se descartan: la interfaz devuelve `void` (A.6). Que el equipo pase a mantenimiento o fuera de servicio llega por el evento (proceso C, paso 5) |
| 404 | — | `RecursoNoEncontradoException` con `EQUIPO_NO_ENCONTRADO` (A.4: "si ms-equipamiento responde 404 por el equipo, ms-observaciones responde 404 `EQUIPO_NO_ENCONTRADO`"). Es la misma excepción que lanza el fake, así quien llama no cambia nada |
| Timeout, conexión rechazada, 5xx, circuito abierto, falla del token | — | `ServicioNoDisponibleException` (503 `SERVICIO_NO_DISPONIBLE`, A.6), con la causa original para el log |
| 409 `MODIFICACION_CONCURRENTE` después de los 4 intentos | Devolver 409 a la usuaria | `ServicioNoDisponibleException` (503). Para quien cierra la sesión, el resultado es el mismo que una caída: la reserva queda como estaba y el cierre se puede reintentar (dominio §8, última fila). Un 409 le diría que su pedido choca con algo suyo, y no es así (pregunta 4) |
| Otros 4xx (400, 401, 403, otro 409) | a) 503; b) dejarlos pasar | **b)** Sin traducir: el manejador de commons responde 500 `ERROR_INTERNO` y la causa queda en el log. Indican un error nuestro (un cuerpo mal armado, un token sin el rol SERVICIO), no un servicio caído: un 503 diría "probá más tarde" cuando reintentar no lo arregla (pregunta 4) |
| Fake | Borrarlo en este MR, como dice la decisión 0005 | Depende de la pregunta 1 |

### 4.6 Pruebas previstas (detalle en la sección 13 al terminar)

- **Interceptor:** `GET` con persona autenticada → su token; `GET` sin persona → token de servicio; `POST` con y sin persona → token de servicio; el token de servicio se pide siempre con el mismo dueño, sea quien sea la persona.
- **Timeouts reales:** un servidor local que tarda 5 s; la llamada falla antes de los 4 s (con `MockRestServiceServer` no se puede probar un timeout de verdad).
- **`clientes.yml`:** las instancias `socios` y `equipamiento` cargadas tienen los valores de A.7 y el registro `club-servicio` existe con `client_credentials`.
- **`EquipamientoClient`** con `MockRestServiceServer` y Resilience4j activo (esperas acortadas solo en ese test): 200 de cada método con el JSON de A.3; 404 → `EQUIPO_NO_ENCONTRADO` en un solo intento; timeout y 5xx → 4 intentos y 503; 409 `MODIFICACION_CONCURRENTE` seguido de 200 → éxito; 409 `MODIFICACION_CONCURRENTE` cuatro veces → 503; otro 409 o un 400 → un solo intento; circuito abierto → 503 sin llamar a ms-equipamiento; parámetros `null` de la búsqueda no viajan.

### Consecuencias

- **Para A:** su `SociosClient` real inyecta `RestClient clienteSocios`, lleva `@Retry(name = "socios")` y `@CircuitBreaker(name = "socios")` y no maneja tokens: la consulta de elegibilidad es `GET` (token de la persona o de servicio) y la inasistencia es `POST` (siempre de servicio). Puede copiar el par `EquipamientoHttp` + `EquipamientoClientImpl`. No toca `ClientesHttpConfig` ni `clientes.yml`.
- **Para D:** no cambia nada en su código; `obtenerEquipo` ya lanza las mismas excepciones que el fake. Sí hay que ajustar `ArranqueTest` (pregunta 1).
- **Peor caso de espera:** con A.7, una llamada que siempre vence tarda hasta 4 × 6 s de timeouts más 3,5 s de esperas ≈ 27 s antes del 503. Con el contenedor detenido la conexión se rechaza enseguida y son ≈ 3,5 s. Lo dejo como riesgo en la sección 17; cambiarlo es cambiar A.7.

### Preguntas abiertas (a resolver antes de escribir código)

1. **Fake y tests de D.** a) Mantener `FakeEquipamientoClient` hasta la integración (Fase 3), así D y A siguen trabajando con el perfil `fake` sin ms-equipamiento, y D cambia una línea de `ArranqueTest`; b) borrarlo ahora (decisión 0005), y D cambia `ArranqueTest` y `PerfilFakeTest`. En los dos casos el cambio en los tests es de D.
2. **Token por método HTTP** (`GET` = consulta) en lugar de una marca explícita por llamada.
3. **4xx y `CallNotPermittedException`** fuera del circuito y del reintento, como lectura de A.7.
4. **409 agotado → 503** y **otros 4xx → 500**.
5. **Nombres nuevos** para la decisión 0006: `clientes.socios.url`, `clientes.equipamiento.url`, beans `clienteSocios` y `clienteEquipamiento`.

## 5 a 17

Se completan al terminar la tarea.
