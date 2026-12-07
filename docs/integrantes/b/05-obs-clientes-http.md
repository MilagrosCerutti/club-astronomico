# 05 · ms-observaciones: clientes HTTP y EquipamientoClient
Autora: Milagros Cerutti (B) · MR: !10 (revisoras: A por `SociosClient`, D por `ArranqueTest`) · Estado: implementado y probado (sin integrar: falta el realm de A para el token real) · Decisiones: `docs/decisiones/0003-equipamiento.md` (punto 7), `docs/decisiones/0006-clientes-http-observaciones.md`, `docs/decisiones/0022-revision-integracion-b.md` (equipo incompleto y tiempos de `TimeoutTest`)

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
| **Choque con tests de D** | `ArranqueTest.sinPerfilFakeNoHayNingunFake` exige que, **sin** el perfil `fake`, no exista ningún `EquipamientoClient`. En cuanto exista el real con `@Profile("!fake")`, esa línea falla. Y si borro `FakeEquipamientoClient`, como dice la decisión 0005 ("Consecuencias", B), `PerfilFakeTest` deja de compilar porque lo importa. **Resuelto** (decisión 0006, puntos 7 y 8): el fake se mantiene hasta la Fase 3 y cambio una sola línea de `ArranqueTest`, con autorización mía y D como revisora del MR (sección 5) |

### 4.2 Cliente HTTP y timeouts

| Decisión | Alternativas | Elegida y por qué |
|---|---|---|
| Cliente | `RestTemplate`, `WebClient`, OpenFeign | `RestClient` (plan 2.1). Es el cliente síncrono moderno de Spring 6, y la llamada se hace en el mismo hilo del pedido: así el contexto de seguridad (el token de la usuaria) está disponible sin hacer nada |
| Timeouts | `TimeLimiter` de Resilience4j | En la fábrica de pedidos (`SimpleClientHttpRequestFactory`): conexión 3 s y lectura 3 s (plan 2.1 y A.7). `TimeLimiter` sirve para llamadas asíncronas; en una síncrona, el hilo seguiría bloqueado aunque el límite venza. Es la misma fábrica que usa `ObservacionesClient` en ms-equipamiento |
| Timeouts del pedido del token | El cliente por defecto de Spring Security | La misma fábrica de 3 s (decisión 0006, punto 9). Spring Security 6.5 pide el token de `club-servicio` con su propio cliente (`DefaultClientCredentialsTokenResponseClient`, un `RestTemplate` sin timeouts), que no pasa por la fábrica del `RestClient`. Se reemplaza por un `RestClientClientCredentialsTokenResponseClient` con un `RestClient` que usa la fábrica de 3 s y los mismos conversores y manejador de errores que arma Spring Security. Así toda salida de red del cliente tiene tope |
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
| Mínimo de llamadas del circuito | Agregar `minimum-number-of-calls: 10` | No se configura: A.7 no lo nombra. Su valor por defecto es 100, pero con una ventana por cantidad de llamadas Resilience4j lo limita al tamaño de la ventana, así que el circuito decide a partir de 10 llamadas. Lo descubrí porque un primer test que esperaba 10 en la configuración falló; lo reemplacé por uno de comportamiento en el borde (9 fallas no lo abren; 5 éxitos y 5 fallas sí) |
| Orden | — | El de Resilience4j por defecto: el reintento envuelve al circuito. Cada intento cuenta en el circuito, y cuando se abre, el reintento corta enseguida (fila anterior) |

### 4.5 `EquipamientoClient` real

| Decisión | Alternativas | Elegida y por qué |
|---|---|---|
| Perfil | — | `@Profile("!fake")` (plan 2.5 y reglas del equipo, regla 7): nunca hay dos beans de `EquipamientoClient` |
| Dónde van `@Retry` y `@CircuitBreaker`, y dónde se traducen los errores | a) Una sola clase con `fallbackMethod`; b) **dos clases** | **b)** `EquipamientoHttp` hace solo las llamadas HTTP y lleva `@Retry(name = "equipamiento")` y `@CircuitBreaker(name = "equipamiento")`. `EquipamientoClientImpl` implementa la interfaz, llama a `EquipamientoHttp` y traduce **lo que queda después de los reintentos**. Tienen que ser dos beans porque las anotaciones funcionan con un proxy de Spring: una llamada de un método a otro dentro de la misma clase no pasa por el proxy y no se reintentaría. Con `fallbackMethod` cabría en una clase, pero el método se encuentra por nombre y firma en tiempo de ejecución (un error de tipeo aparece recién cuando falla), y harían falta cuatro, uno por método de la interfaz |
| Respuesta | a) Leer el JSON directo en `Equipo`; b) **un record propio y pasarlo a mano** | **b), desde la revisión de integración (decisión 0022, punto 1).** La primera versión leía directo en `Equipo`, pero `Equipo` tiene `double`, y un número ausente o `null` quedaba en 0 sin error. Ahora se lee en `dto/EquipoRespuesta`, con los mismos campos y tipos que admiten `null`, y `aEquipo()` exige los nueve. Si falta uno, lanza `RestClientException`, como un JSON mal formado: se reintenta y termina en 503. `Equipo` no cambia. Los cuerpos de los `POST` también son `record` propios en `cliente/equipamiento/dto` (`{reservaId, horas}` y `{reservaId, reportadoPor, descripcion}`, A.3) |
| `buscarOperativos(tipo, aptitud)` | — | `GET /internal/equipos?tipo=&aptitud=&estado=OPERATIVO` (A.3). Un parámetro `null` no se manda (en el endpoint son opcionales). La lista ya llega ordenada por `id` y con los `AMBAS` incluidos: el cliente no filtra nada |
| Respuestas de horas y daño | Devolverlas | Se descartan: la interfaz devuelve `void` (A.6). Que el equipo pase a mantenimiento o fuera de servicio llega por el evento (proceso C, paso 5) |
| 404 | — | `RecursoNoEncontradoException` con `EQUIPO_NO_ENCONTRADO` (A.4: "si ms-equipamiento responde 404 por el equipo, ms-observaciones responde 404 `EQUIPO_NO_ENCONTRADO`"). Es la misma excepción que lanza el fake, así quien llama no cambia nada |
| Timeout, conexión rechazada, 5xx, circuito abierto, falla del token | — | `ServicioNoDisponibleException` (503 `SERVICIO_NO_DISPONIBLE`, A.6), con la causa original para el log |
| 409 `MODIFICACION_CONCURRENTE` después de los 4 intentos | Devolver 409 a la usuaria | `ServicioNoDisponibleException` (503). Para quien cierra la sesión, el resultado es el mismo que una caída: la reserva queda como estaba y el cierre se puede reintentar (dominio §8, última fila). Un 409 le diría que su pedido choca con algo suyo, y no es así (pregunta 4) |
| Otros 4xx (400, 401, 403, otro 409) | a) 503; b) dejarlos pasar | **b)** Sin traducir: el manejador de commons responde 500 `ERROR_INTERNO` y la causa queda en el log. Indican un error nuestro (un cuerpo mal armado, un token sin el rol SERVICIO), no un servicio caído: un 503 diría "probá más tarde" cuando reintentar no lo arregla (pregunta 4) |
| Fake | Borrarlo en este MR, como dice la decisión 0005 | **Se mantiene hasta la Fase 3** (decisión 0006, punto 7). Con `@Profile("fake")` y la real con `@Profile("!fake")` nunca hay dos beans, y D y A siguen trabajando con el perfil `fake` sin levantar ms-equipamiento. Se borra con su test en la integración |


### Consecuencias

- **Para A:** su `SociosClient` real inyecta `RestClient clienteSocios`, lleva `@Retry(name = "socios")` y `@CircuitBreaker(name = "socios")` y no maneja tokens: la consulta de elegibilidad es `GET` (token de la persona o de servicio) y la inasistencia es `POST` (siempre de servicio). Puede copiar el par `EquipamientoHttp` + `EquipamientoClientImpl`. No toca `ClientesHttpConfig` ni `clientes.yml`.
- **Para D:** no cambia nada en su código; `obtenerEquipo` lanza las mismas excepciones que el fake. Revisa la línea cambiada de `ArranqueTest` (sección 5).
- **Para todas:** un endpoint interno de consulta va por `GET`; si fuera `POST`, saldría con el token de servicio (decisión 0006, punto 2).
- **Peor caso de espera:** ver sección 17.

### Preguntas resueltas (25/10/2026)

| Pregunta | Respuesta | Dónde quedó |
|---|---|---|
| 1. Fake y tests de D | Se mantiene el fake hasta la Fase 3; B cambia solo la línea de `ArranqueTest` que choca, con D como revisora del MR | Decisión 0006, puntos 7 y 8; sección 5 |
| 2. Token por método HTTP | Aceptado como forma de cumplir el plan 2.2, con un test de los seis endpoints de A.3 | Decisión 0006, punto 2; `TokenInterceptorTest` |
| 3. 4xx y `CallNotPermittedException` | Aceptado | Decisión 0006, punto 3 |
| 4. 409 agotado → 503; otros 4xx → 500 | Aceptado | Decisión 0006, punto 5 |
| 5. Nombres nuevos | Aceptados: `clientes.socios.url`, `clientes.equipamiento.url`, `clienteSocios`, `clienteEquipamiento` | Decisión 0006, punto 1 |

## 5. Estructura de archivos

Rutas de Java bajo `ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/` (y `src/test/...` para los tests).

| Archivo | Nuevo o modificado | Responsabilidad |
|---|---|---|
| `src/main/resources/clientes.yml` | Modificado (D lo había creado vacío) | Registro de `club-servicio`, URLs de los dos servicios e instancias `socios` y `equipamiento` de Resilience4j |
| `config/ClientesHttpConfig.java` | Nuevo | Gestor del token de servicio (con el pedido del token limitado a 3 s), timeouts y los beans `clienteSocios` y `clienteEquipamiento` |
| `config/TokenInterceptor.java` | Nuevo | Elige el token de cada llamada (decisión 0006, punto 2) |
| `cliente/equipamiento/EquipamientoHttp.java` | Nuevo | Las cuatro llamadas HTTP con `@Retry` y `@CircuitBreaker`; detecta el 409 de concurrencia |
| `cliente/equipamiento/EquipamientoClientImpl.java` | Nuevo | `EquipamientoClient` real (`@Profile("!fake")`); traduce los errores |
| `cliente/equipamiento/ModificacionConcurrenteException.java` | Nuevo | El 409 `MODIFICACION_CONCURRENTE`, reintentable |
| `cliente/equipamiento/dto/HorasDTO.java`, `DanioDTO.java` | Nuevos | Cuerpos de los `POST` de A.3 |
| `cliente/equipamiento/dto/EquipoRespuesta.java` | Nuevo (revisión de integración, 0022) | Lee el `EquipoDTO` de A.3 con tipos que admiten `null` y lo pasa a `Equipo`, exigiendo los nueve campos |
| `cliente/equipamiento/FakeEquipamientoClient.java` | Sin cambios | Se mantiene hasta la Fase 3 (decisión 0006, punto 7) |
| Tests: `config/TokenInterceptorTest`, `config/TimeoutTest`, `config/ClientesHttpConfigTest`, `cliente/equipamiento/EquipamientoClientImplTest` | Nuevos | Sección 13 |
| `ArranqueTest.java` (de D) | **Modificado, una línea** | Ver abajo |
| `docs/decisiones/0006-clientes-http-observaciones.md` | Nuevo | Lo que el plan no define (sección 4) |
| `docs/decisiones/0003-equipamiento.md`, `docs/integrantes/b/04-equipamiento.md` | Modificados | El pendiente del 409 queda resuelto |

**El cambio en `ArranqueTest` (archivo de D).** El test `sinPerfilFakeNoHayNingunFake` comprueba que sin el perfil `fake` no se cuela ningún fake, y lo hacía exigiendo que no hubiera **ningún** bean de cada interfaz: en la Fase 1 no había implementaciones reales. Con `EquipamientoClientImpl` eso deja de ser cierto para `EquipamientoClient`, y el test falla aunque no haya ningún fake. Se cambió solo esa línea:

```java
// Antes
assertThat(contexto.getBeansOfType(EquipamientoClient.class)).isEmpty();
// Después
assertThat(contexto.getBeansOfType(EquipamientoClient.class).values()).singleElement().isInstanceOf(ar.edu.utn.frc.club.observaciones.cliente.equipamiento.EquipamientoClientImpl.class);
```

Ahora exige que haya exactamente uno y que sea el real: sigue probando lo que dice su nombre (sin perfil, ningún fake) y además que el real está registrado. El nombre completo de la clase evita agregar un import, así el cambio es exactamente una línea. Lo autoricé yo (B) como dueña del cliente, va en el mismo commit que el cliente porque por separado ninguno de los dos compila o pasa, y D lo revisa en el MR (decisión 0006, punto 8). Las otras líneas del test (las de A, C y D) no se tocaron.

## 6. Explicación del código

**`clientes.yml`.** Tres bloques. El registro `club-servicio` es igual al de ms-equipamiento: `client_credentials`, el secreto de `CLUB_SERVICIO_CLIENT_SECRET` y el `token-uri` interno. `clientes.socios.url` y `clientes.equipamiento.url` son las direcciones en la red de Docker. Resilience4j tiene una configuración compartida, `clientes`, con los valores de A.7, y las dos instancias la heredan con `base-config`. La instancia `equipamiento` del circuito repite la lista de `ignore-exceptions` porque una lista de la instancia **reemplaza** a la de la base, no se suma.

**`ClientesHttpConfig`.**
- `gestorClientesServicio(...)`: arma el `AuthorizedClientServiceOAuth2AuthorizedClientManager` con el proveedor de client credentials. Guarda el token en memoria y lo reutiliza hasta 60 s antes de que venza.
- `pedidoDeToken()`: el cliente con el que ese proveedor pide el token a Keycloak. Es un `RestClientClientCredentialsTokenResponseClient` con un `RestClient` armado con la fábrica de 3 s, los conversores `FormHttpMessageConverter` (para mandar el formulario de client credentials) y `OAuth2AccessTokenResponseHttpMessageConverter` (para leer la respuesta), y el manejador `OAuth2ErrorResponseErrorHandler` (para leer los errores de OAuth2). Son los mismos que arma Spring Security por defecto; lo único nuevo es la fábrica (decisión 0006, punto 9).
- `fabricaConTimeouts()`: la `SimpleClientHttpRequestFactory` de 3 s de conexión y 3 s de lectura, que usan las llamadas y el pedido del token.
- `clienteSocios(...)` y `clienteEquipamiento(...)`: cada uno pide un `RestClient.Builder` (Spring Boot da uno nuevo por inyección, así no se pisan la URL base) y lo arma con `configurar`.
- `configurar(builder, gestor, url)`: estático y público para que los tests usen la misma configuración. Pone la URL base, la fábrica de pedidos con timeouts de 3 s y el `TokenInterceptor`.

**`TokenInterceptor`.** Se ejecuta antes de cada pedido de los dos clientes. Si el pedido es `GET` y en el `SecurityContextHolder` hay un `JwtAuthenticationToken`, pone ese mismo JWT en `Authorization: Bearer`. Si no, delega en el `OAuth2ClientHttpRequestInterceptor` de Spring, configurado con el registro `club-servicio` y con un dueño fijo (`SERVICIO`, un `AnonymousAuthenticationToken` llamado `ms-observaciones`), que pide o reutiliza el token de servicio. Funciona porque `RestClient` es síncrono: la llamada corre en el mismo hilo que el pedido HTTP, donde Spring Security guardó a la persona.

**`EquipamientoHttp`.** Un método por endpoint de A.3, cada uno con `@Retry(name = "equipamiento")` y `@CircuitBreaker(name = "equipamiento")`:
- `obtenerEquipo(id)`: `GET /internal/equipos/{id}` y lee el JSON en `Equipo`.
- `buscarOperativos(tipo, aptitud)`: `GET /internal/equipos?...&estado=OPERATIVO`; `queryParamIfPresent` no agrega los parámetros nulos.
- `registrarHoras(...)` y `reportarDanio(...)`: `POST` con `HorasDTO` o `DanioDTO`, por medio de `enviar`, que descarta la respuesta y, si llega un 409, mira el `codigo` del ProblemDetail: con `MODIFICACION_CONCURRENTE` lanza `ModificacionConcurrenteException`; si no, deja pasar el 409 original.

Lo llama solo `EquipamientoClientImpl`.

**`EquipamientoClientImpl`.** Implementa `EquipamientoClient` (A.6) y es el bean que reciben D, A y B. Cada método llama a `EquipamientoHttp` dentro de `traducir(equipoId, llamada)`, que aplica la tabla de la decisión 0006, punto 5. `buscarOperativos` pasa `null` como equipo, porque un 404 en la búsqueda no sería "equipo no encontrado".

**`ModificacionConcurrenteException`.** Visible solo dentro del paquete: nunca sale de `EquipamientoClientImpl`, que la convierte en 503 si se agotan los intentos.

## 7. Flujo de ejecución

**Consulta dentro de un pedido** (proceso A, paso 3: D llama a `obtenerEquipo(3)` mientras una socia reserva):

```mermaid
sequenceDiagram
    participant R as ReservaService (D)
    participant C as EquipamientoClientImpl
    participant P as Proxy Resilience4j
    participant H as EquipamientoHttp
    participant T as TokenInterceptor
    participant E as ms-equipamiento
    R->>C: obtenerEquipo(3)
    C->>P: obtenerEquipo(3)
    P->>H: intento 1 (si el circuito está cerrado)
    H->>T: GET /internal/equipos/3
    T->>E: Authorization: Bearer <JWT de la socia>
    E-->>H: 200 EquipoDTO
    H-->>C: Equipo
    C-->>R: Equipo
```

Si `ms-equipamiento` responde 503 o no contesta en 3 s, el proxy espera 0,5 s, 1 s y 2 s entre intentos; después del cuarto, `EquipamientoClientImpl` lanza `ServicioNoDisponibleException` y la reserva responde 503 (dominio §8). Si responde 404, no hay reintento y `ReservaService` recibe `RecursoNoEncontradoException` `EQUIPO_NO_ENCONTRADO`.

**Acción dentro de un pedido** (proceso C, paso 2: B suma horas en el cierre de una socia): mismo camino, pero `TokenInterceptor` ve un `POST` y pide el token de `club-servicio` al gestor (a Keycloak la primera vez, después de memoria). Si ms-equipamiento responde 409 `MODIFICACION_CONCURRENTE`, `EquipamientoHttp` lanza `ModificacionConcurrenteException`, el proxy reintenta, y como horas es idempotente por `reservaId` el segundo intento suma una sola vez.

**Tarea programada** (proceso B, paso 1: la reevaluación de D consulta el estado del equipo): no hay persona en el contexto, así que el `GET` va con el token de servicio.

## 8. Interacciones

| Con | Qué se pide | Token | Si falla |
|---|---|---|---|
| ms-equipamiento `GET /internal/equipos/{id}` | Un equipo (R5, reevaluación, noches, reasignación) | Persona si hay; si no, servicio | 404 → `EQUIPO_NO_ENCONTRADO`; caída → 503 tras 4 intentos |
| ms-equipamiento `GET /internal/equipos?tipo=&aptitud=&estado=OPERATIVO` | Equivalentes para la reasignación (C.4) y equipos para noches | Persona si hay; si no, servicio | Caída → 503 |
| ms-equipamiento `POST /internal/equipos/{id}/horas` | Horas de uso del cierre | Siempre servicio | 409 concurrente → se reintenta; 404 → `EQUIPO_NO_ENCONTRADO`; caída → 503 y el cierre no se guarda (C.3) |
| ms-equipamiento `POST /internal/equipos/{id}/danios` | Daño informado en el cierre | Siempre servicio | Igual que horas |
| Keycloak `token-uri` (red interna) | Token de `club-servicio` (client credentials), solo para acciones y tareas | Credenciales del cliente | Sin token → 503 |
| ms-socios (A) | Elegibilidad e inasistencias, por `clienteSocios` | Igual criterio: `GET` persona o servicio, `POST` servicio | Lo traduce el `SociosClient` de A |

## 9. Persistencia

No tiene. Ni el cliente ni la configuración guardan nada en la base. El token de servicio se guarda en memoria (`OAuth2AuthorizedClientService`) y se pierde al reiniciar: se pide uno nuevo.

## 10. Validaciones y reglas

No implementa reglas R1–R20: trae los datos con los que D, A y B las controlan. Dónde está cada regla técnica:

| Regla | Clase y método |
|---|---|
| Plan 2.1: timeouts de 3 s | `ClientesHttpConfig.fabricaConTimeouts`, usada en `configurar` (llamadas) y en `pedidoDeToken` (token de servicio) |
| Plan 2.2: token por método del cliente | `TokenInterceptor.intercept` (decisión 0006, punto 2) |
| Plan 2.2: gestor que funciona sin pedido HTTP | `ClientesHttpConfig.gestorClientesServicio` |
| A.7: reintento y circuito | `clientes.yml` + `@Retry` y `@CircuitBreaker` en `EquipamientoHttp` |
| A.6: 503 si no responde | `EquipamientoClientImpl.traducir` |
| A.4: 404 → `EQUIPO_NO_ENCONTRADO` | `EquipamientoClientImpl.traducir` |
| Decisión 0003, punto 7: reintentar el 409 de concurrencia | `EquipamientoHttp.enviar` y `esModificacionConcurrente` |

## 11. Manejo de errores

| Lo que pasó | Intentos | Excepción que sale del cliente | Respuesta si nadie la atrapa |
|---|---|---|---|
| 404 de una ruta con equipo | 1 | `RecursoNoEncontradoException` `EQUIPO_NO_ENCONTRADO` | 404 |
| Timeout o conexión rechazada | 4 | `ServicioNoDisponibleException` (causa `ResourceAccessException`) | 503 |
| 5xx | 4 | `ServicioNoDisponibleException` (causa `HttpServerErrorException`) | 503 |
| 2xx con un equipo incompleto (falta un campo, viene en `null` o no hay cuerpo), en `obtenerEquipo` o en cualquier elemento de `buscarOperativos` | 4 | `ServicioNoDisponibleException` (causa `RestClientException` con el nombre del campo) | 503 (decisión 0022, punto 1) |
| Circuito abierto | 0 (no llama) | `ServicioNoDisponibleException` (causa `CallNotPermittedException`) | 503 |
| No se pudo obtener el token de servicio | 4 | `ServicioNoDisponibleException` (causa `OAuth2AuthorizationException`) | 503 |
| 409 `MODIFICACION_CONCURRENTE` | Hasta 4 | Si alguno pasa, nada; si no, `ServicioNoDisponibleException` | 503 |
| Otro 4xx (400, 401, 403, otro 409) | 1 | La `HttpClientErrorException` original | 500 `ERROR_INTERNO` (el detalle va al log) |

Las llamadoras deciden según el dominio §8: D devuelve el 503 al reservar y sigue con el último estado conocido en la reevaluación; B deja la reserva en REACOMODO_PENDIENTE en la reasignación y devuelve 503 en un cierre.

Ejemplo de 503, como lo escribe el manejador de commons:

```json
{
  "type": "https://club-astronomico.local/errores/servicio-no-disponible",
  "title": "Servicio no disponible",
  "status": 503,
  "detail": "ms-equipamiento no está disponible",
  "instance": "/api/reservas",
  "codigo": "SERVICIO_NO_DISPONIBLE"
}
```

Ejemplo de 404:

```json
{
  "type": "https://club-astronomico.local/errores/no-encontrado",
  "title": "Recurso no encontrado",
  "status": 404,
  "detail": "No existe el equipo 99",
  "instance": "/api/reservas",
  "codigo": "EQUIPO_NO_ENCONTRADO"
}
```

## 12. Seguridad

- **Reenvío del JWT (dominio §9):** una consulta en nombre de una persona lleva su propio token, así ms-socios y ms-equipamiento aplican sus permisos (por ejemplo, un SOCIO solo ve su elegibilidad, A.3).
- **Acciones solo con el token de servicio:** sumar horas, registrar un daño o una inasistencia siempre van con `club-servicio` (rol SERVICIO), nunca con el token de la persona. Del otro lado esos endpoints exigen `hasRole('SERVICIO')`, así que una socia no puede llamarlos directamente aunque llegara a la red interna.
- **Reasignación:** la consulta de elegibilidad de otra persona nunca ocurre dentro del pedido de un SOCIO (ocurre en el endpoint de eventos o en la reevaluación), así que el reenvío no produce un 403 inesperado.
- **Secreto:** `CLUB_SERVICIO_CLIENT_SECRET` por variable de entorno (decisión 0001); no está en el repositorio.
- **Dueño fijo del token de servicio:** no se guarda un token de servicio por persona (sección 4.3).

## 13. Pruebas

Comando: `cd ms-observaciones && ./mvnw test` (Docker corriendo, por los tests de D con Testcontainers). Resultado: **107 tests, 0 fallas**, 49 de ellos nuevos.

| Test | Cantidad | Qué prueba |
|---|---|---|
| `TokenInterceptorTest` | 14 | Los **seis endpoints de A.3** con una persona autenticada (los 3 `GET` llevan su token; los 3 `POST`, el de servicio) y sin persona (los seis, el de servicio); una consulta con persona no pide token de servicio; el token de servicio se pide para `club-servicio` con el dueño fijo `ms-observaciones` |
| `TimeoutTest` | 3 | Contra un servidor HTTP real: si ms-equipamiento no contesta, la llamada falla a los 3 s con `SocketTimeoutException` (al menos `ClientesHttpConfig.TIMEOUT` y menos de 9 s, decisión 0022, punto 3: antes eran entre 2,5 y 4,5 s, y una corrida lenta tardó 5,14 s); si Keycloak no contesta el pedido del token, el gestor real de `ClientesHttpConfig` falla a los 3 s con `OAuth2AuthorizationException` (causa `SocketTimeoutException`); si Keycloak contesta, el token se lee bien y el pedido lleva `grant_type=client_credentials`. Comprobado que detecta el problema: con la versión anterior de `ClientesHttpConfig`, el test del token espera 10 s y falla |
| `ClientesHttpConfigTest` | 13 | Carga `clientes.yml` como la aplicación: registro `club-servicio` con client credentials y `token-uri` interno; el gestor es el `AuthorizedClientService...`; los dos `RestClient` y sus URLs; para `socios` y `equipamiento`: 4 intentos con esperas de 500, 1000 y 2000 ms, se reintentan timeout y 5xx y no los 4xx ni el circuito abierto; ventana 10, umbral 50 %, 30 s abierto; los 4xx no cuentan; **valores límite**: 9 fallas no abren el circuito, 5 éxitos y 4 fallas tampoco, la quinta falla sí |
| `EquipamientoClientImplTest` | 24 | Con `MockRestServiceServer` y Resilience4j real (espera entre intentos acortada a 10 ms solo acá): los cuatro métodos con los JSON de A.3 en modo estricto; parámetros nulos que no viajan; **equipo incompleto** (decisión 0022): un número que falta, un número en `null`, un enum que falta y un elemento incompleto en la lista → 4 intentos y 503 con el campo en la causa, y un 0 escrito en el JSON se respeta; 404 → `EQUIPO_NO_ENCONTRADO` en un intento (en la consulta y en horas); 503 y timeout → 4 intentos y 503; caída que se recupera en el tercer intento; sin token de servicio → 503; 409 concurrente → se reintenta y pasa (horas y daño); 409 concurrente cuatro veces → 503; otro 409 y un 400 → un intento, sin traducir; circuito abierto → 503 sin llamar; diez 404 no abren el circuito; las caídas sí, y al abrirse cortan el reintento (exactamente 10 llamadas) |
| `ArranqueTest` (de D, una línea cambiada) | — | La aplicación completa arranca con `clientes.yml` y el único `EquipamientoClient` sin perfil es el real |
| `PerfilFakeTest` (de D, sin cambios) | — | Con el perfil `fake`, el único `EquipamientoClient` sigue siendo el falso |

**Lo que NO se probó:**
- **El token real de Keycloak:** en los tests el gestor es simulado. Necesita el realm de A con `club-servicio` y su rol SERVICIO.
- **Las llamadas reales a ms-equipamiento por la red de Docker:** se prueban con un servidor simulado. Queda para el E2E del hito 2 con `docker compose`.
- **El timeout de conexión:** solo se probó el de lectura. Simular una conexión que no se establece depende de la red de cada máquina; el valor está en la misma línea que el de lectura (`ClientesHttpConfig.configurar`).
- **Las esperas reales de 0,5, 1 y 2 s en una llamada:** se prueban los valores cargados (`ClientesHttpConfigTest`) y el comportamiento con esperas cortas; no se mide el tiempo real de los 4 intentos para no hacer lenta la suite.
- **`SociosClient` real:** es de A.

## 14. Configuración

- **Dependencias:** ninguna nueva; ya estaban en el pom de D (`spring-boot-starter-oauth2-client`, `resilience4j-spring-boot3` 2.3.0, `spring-boot-starter-aop`, `spring-boot-starter-web`). club-commons 1.0.1.
- **Parámetros (`clientes.yml`):**

| Clave | Valor | Origen |
|---|---|---|
| `spring.security.oauth2.client.registration.club-servicio.*` | `client_credentials`, `client-id: club-servicio`, secreto de `CLUB_SERVICIO_CLIENT_SECRET` | Plan 2.2, decisión 0005 punto 9 |
| `spring.security.oauth2.client.provider.keycloak.token-uri` | `http://keycloak:8080/realms/club/protocol/openid-connect/token` | Plan 2.2 |
| `clientes.socios.url` · `clientes.equipamiento.url` | `http://ms-socios:8081` · `http://ms-equipamiento:8082` | Decisión 0006 |
| `resilience4j.retry.configs.clientes.*` | 4 intentos, 500 ms, exponencial ×2, ignora 4xx y circuito abierto | A.7, decisión 0006 |
| `resilience4j.circuitbreaker.configs.clientes.*` | Ventana 10, umbral 50, 30 s abierto, ignora 4xx (y el 409 concurrente en `equipamiento`) | A.7, decisión 0006 |
| Timeouts | Conexión y lectura 3 s, en código (`ClientesHttpConfig.TIMEOUT`), para las llamadas y para el pedido del token | Plan 2.1, A.7, decisión 0006 punto 9 |

- **Variable de entorno:** `CLUB_SERVICIO_CLIENT_SECRET`; el compose ya se la pasa a ms-observaciones. Sin compose (tests), el valor queda sin resolver y no rompe el arranque: Spring solo lo usa al pedir un token.
- **Puertos:** ninguno nuevo; se llama por la red interna de Docker.

## 15. Integración con el resto

**Ofrece:**

| A quién | Qué |
|---|---|
| D (proceso A, reevaluación), A (noches), B (reasignación y cierre) | `EquipamientoClient` real: mismas firmas (A.6) y mismas excepciones que el fake |
| A (`SociosClient`) | `RestClient clienteSocios` con timeouts y token; instancia `socios` de Resilience4j. No maneja tokens ni toca la configuración |
| ms-equipamiento | El reintento del 409 `MODIFICACION_CONCURRENTE` que pedía la decisión 0003, punto 7 |

**Usa:** el registro `club-servicio` del realm de A; los endpoints internos de ms-equipamiento (`docs/contratos/equipamiento.md`); el `RestClient.Builder` de Spring Boot; las excepciones de club-commons 1.0.1.

**No le corresponde:** `SociosClient` real y la traducción del 404 de ms-socios (A); qué hace cada llamadora con un 503 (dominio §8); R5 (D); las instancias `horizons` y `openmeteo` (C); `SeguridadConfig` (D).

## 16. Relación con el enunciado

- **Comunicación entre microservicios por REST** con `RestClient`.
- **Seguridad con Keycloak y OAuth2:** propagación del JWT de la persona y client credentials para las acciones del sistema y las tareas programadas.
- **Resiliencia:** timeouts, reintentos con espera creciente y circuit breaker con Resilience4j (dominio §8), con valores probados en sus límites.
- **Manejo de errores coherente:** las fallas de otro servicio llegan al cliente HTTP del club como el ProblemDetail de commons (503 o 404).

## 17. Limitaciones y pendientes

- **Peor caso de espera antes del 503: 27,5 s con el token guardado y 33,5 s si hay que pedirlo.** Historia de este número: la primera versión de este documento decía "unos 27 s" sin contar el token; al revisarlo apareció que el pedido del token a Keycloak no tenía timeout (Spring Security lo hacía con un `RestTemplate` propio), y eso se corrigió (decisión 0006, punto 9). Ahora toda salida de red tiene tope. La cuenta, con el circuito cerrado:

  **Cada intento** tiene hasta tres partes:

  | Parte | Cuánto puede tardar | Por qué |
  |---|---|---|
  | Token de servicio (solo en `POST`, o en `GET` sin persona) | **0 s** si está guardado; si hay que pedirlo, hasta **3 s** de conexión + **3 s** de lectura = **6 s** | El gestor lo reutiliza hasta 60 s antes de que venza (`clockSkew` de Spring Security), así que casi siempre está guardado. Cuando hay que pedirlo, `pedidoDeToken()` usa la misma fábrica de 3 s. Un `GET` con persona no pide token: reenvía el suyo |
  | Conexión con ms-equipamiento | hasta **3 s** | `setConnectTimeout(3 s)` |
  | Lectura de la respuesta | hasta **3 s** | `setReadTimeout(3 s)`. Es el tiempo máximo **sin recibir datos**, no el total de la respuesta: un servidor que manda un byte cada 2 s no lo dispara. No es el caso de ms-equipamiento ni de Keycloak, que responden de una vez |
  | **Máximo por intento** | **6 s** con el token guardado; **12 s** si hay que pedirlo | 3 + 3, más 3 + 3 del token |

  El token se pide como mucho en **un** intento: si llega, queda guardado y los siguientes no lo piden; si no llega, ese intento falla sin llamar a ms-equipamiento (`OAuth2AuthorizationException`, que se reintenta).

  **Esperas entre intentos** (`wait-duration: 500ms`, multiplicador 2): después del 1.º, 0,5 s; después del 2.º, 1 s; después del 3.º, 2 s. Después del 4.º no hay espera: se lanza el 503. Total: **0,5 + 1 + 2 = 3,5 s**.

  **Total según la falla** (4 intentos más 3,5 s de esperas):

  | Situación | Cada intento | Cuenta | Total |
  |---|---|---|---|
  | Máximo teórico con el token guardado: la conexión tarda casi 3 s y después no llega la respuesta | 3 + 3 = 6 s | 4 × 6 + 3,5 | **27,5 s** |
  | Máximo teórico absoluto: en el 1.º intento el token llega justo antes de los 6 s, y ms-equipamiento se comporta como en la fila anterior | 1.º: 6 + 6 = 12 s; los otros tres: 6 s | 12 + 3 × 6 + 3,5 | **33,5 s** |
  | ms-equipamiento acepta la conexión pero no contesta (colgado) | 0 + 3 = 3 s | 4 × 3 + 3,5 | **15,5 s** |
  | La conexión no se establece (red que descarta paquetes) | 3 s y falla | 4 × 3 + 3,5 | **15,5 s** |
  | Keycloak acepta la conexión pero no contesta cuando hay que pedir el token | 0 + 3 = 3 s y falla | 4 × 3 + 3,5 | **15,5 s** (antes del arreglo: **sin tope**) |
  | Keycloak con la conexión que no se establece cuando hay que pedir el token | 3 + 3 = 6 s y falla | 4 × 6 + 3,5 | **27,5 s** |
  | La conexión se rechaza enseguida o 5xx inmediato | ≈ 0 s | 4 × 0 + 3,5 | **≈ 3,5 s** |
  | Contenedor detenido (el nombre no resuelve). **Corregido el 15/11/2026 ([documento 13](13-proceso-d.md), parte 1):** esta fila decía "≈ 0 s" por intento y "≈ 3,5 s" en total, como si cada intento fallara enseguida | Medido con ms-socios detenido en el demo: entre 1 y 2,2 s | 4 × (1 a 2,2) + 3,5 | **entre 7 y 13 s** medidos: 7,5 s ([documento 09](09-servicios-caidos.md), sección 13.3), 9,5 y 12,2 s ([documento 14 de D](../d/14-verificacion-hito-3.md), sección 4.3). Con ms-equipamiento o Keycloak detenidos no se midió |

  **El circuito acorta las fallas que se repiten.** Cada intento cuenta en la ventana de 10. Con ms-equipamiento colgado, la décima falla llega durante el tercer pedido y el circuito se abre: el resto de ese pedido y los de los próximos 30 s fallan enseguida (`CallNotPermittedException`, que no se reintenta). Los números de la tabla son lo que espera cada uno de los primeros pedidos.

  **Qué se puede cambiar.** Bajar los 27,5 s o los 33,5 s es cambiar A.7 (cantidad de intentos y esperas) o los timeouts del plan 2.1: no lo hago sin el equipo.
- **El token real todavía no se probó.** El pedido con su tope de 3 s y la lectura de la respuesta se probaron contra un Keycloak de prueba (`TimeoutTest`); contra el Keycloak real falta el realm de A (`club-servicio` con SERVICIO). Se prueba en el E2E del hito 2 con `docker compose`.
- **Fake hasta la Fase 3.** `FakeEquipamientoClient` y su test se borran en la integración; en ese MR, D quita de `PerfilFakeTest` la línea que lo usa (decisión 0006, punto 7).
- **Consultas por `GET`.** La elección del token depende de que todo endpoint interno de consulta sea `GET`. Hoy se cumple en A.3; un endpoint nuevo que no lo cumpla tiene que revisarse contra la decisión 0006, punto 2.
- **`ArranqueTest` y el cliente de A.** Cuando A integre su `SociosClient` real, la línea de `SociosClient` de `sinPerfilFakeNoHayNingunFake` va a fallar igual que la de equipamiento; necesita el mismo cambio, revisado por D.
- **Swagger:** no aplica; esta tarea no agrega endpoints.
- **Resuelto en la revisión de integración (decisión 0022):** un número que faltaba en el `EquipoDTO` se leía como 0 (ahora es 503, sección 4.5), y `TimeoutTest` dependía de la velocidad de la máquina (ahora el máximo es 9 s). Queda para A aplicar el mismo criterio en `Elegibilidad` (0022, punto 2): hasta entonces, un `cupoSemanal` que falte se lee como 0.
- **Reintentar una respuesta incompleta:** si ms-equipamiento responde mal por un error de programación, los cuatro intentos van a dar lo mismo y se esperan 3,5 s de más. Se aceptó para tratarla igual que un JSON mal formado, que ya se reintentaba.
