# 10 · Trazabilidad con traceId en el Gateway y en los tres servicios (V9)
Autora: Milagros Cerutti (B) · MR: pendiente (revisoras: las cuatro, porque toca el `pom.xml` y el `application.yml` de cada proyecto (plan 6.4); C además por `docker-compose.demo.yml` y la línea de `spring.reactor` del Gateway) · Estado: implementado, probado con tests y verificado con el stack demo · Decisiones: `docs/decisiones/0025-trazabilidad.md`; usa `0003-equipamiento.md` (aviso de eventos) y `0006-clientes-http-observaciones.md`

## 1. Objetivo funcional

Cuando una socia dice "intenté reservar y me dio error", hoy hay que mirar los logs de cuatro contenedores y adivinar qué línea de cada uno corresponde a ese pedido. Esta tarea le pone a cada pedido un número único, el **traceId**, que sigue al pedido por todos los servicios que toca: el Gateway, ms-observaciones y, desde ahí, ms-equipamiento y ms-socios. Con ese número se encuentra todo lo que pasó con un solo comando:

```bash
docker compose logs | grep <traceId>
```

Es el criterio **V9** al que nos comprometimos en el cuestionario de la cátedra del 04/11 (preguntas 6, 11, 13 y 14).

## 2. Relación con el dominio

- **Proceso A (crear una reserva):** es el recorrido que se usa para probar V9. Un pedido entra por el Gateway, ms-observaciones consulta a ms-equipamiento (equipo) y a ms-socios (elegibilidad, R1 y R3), y después evalúa el cielo.
- **Proceso B (reevaluación horaria) y proceso C, paso 5 (aviso de equipo no operativo):** arrancan desde una tarea programada, sin pedido HTTP. También tienen traceId, uno nuevo por ejecución (decisión 0025, punto 5).
- **Dominio §8 (fallas):** cuando un servicio no responde y la reserva queda en un estado definido, el traceId permite ver en qué servicio falló ese pedido en particular.
- **No hay reglas R1–R20 nuevas ni cambia ninguna.** Es una propiedad técnica transversal, y no cambia comportamiento.

## 3. Responsabilidad arquitectónica

- **Por qué B:** la tarea toca los cuatro proyectos por igual (una dependencia y una propiedad en cada uno). B es dueña de la infraestructura común (compose, `build-all.sh`) y de los dos clientes HTTP que cruzan servicios: el de ms-observaciones (`ClientesHttpConfig`, documento 05) y el aviso de eventos de ms-equipamiento (documento 04).
- **Qué toca en archivos ajenos, y por qué:** el `pom.xml` y el `application.yml` de api-gateway (C), ms-socios (A) y ms-observaciones (D), una línea cada uno. Plan 6.4: un cambio de una línea en un pom ajeno va con la dueña como revisora. Además, `docker-compose.demo.yml` (C, plan 3), por pedido de la integrante. Ninguna clase Java ajena cambia.
- **Qué no le corresponde:**
  - Cambiar los clientes HTTP de las demás: ya usan el builder de Spring Boot.
  - Agregar logs de negocio en los servicios de otras.
  - Mostrar las trazas en una herramienta gráfica (Zipkin): V9 pide correlación por logs.
  - El README (de D): lo que hay que agregar queda en la sección 17.

## 4. Decisiones de diseño

El detalle y las alternativas están en la **decisión 0025**. Acá va lo necesario para leer el cambio.

### 4.1 Verificaciones previas

| Qué había que mirar | Resultado | Consecuencia |
|---|---|---|
| Actuator en los cuatro pom | Sí, en los cuatro (healthchecks, plan 2.3) | Solo falta el bridge de tracing |
| `logging.pattern` o `logback*.xml` propios | Ninguno | El patrón por defecto de 3.5.16 ya incluye `${LOG_CORRELATION_PATTERN}`: no hay que tocarlo |
| Clientes de ms-observaciones | `ClientesHttpConfig`, `HorizonsConfig` y `OpenMeteoConfig` reciben el `RestClient.Builder` de Spring Boot | Propagan sin cambios |
| Cliente de eventos de ms-equipamiento | `ClienteObservacionesConfig.clienteObservaciones` recibe el `RestClient.Builder` de Spring Boot | Propaga sin cambios: no hubo que cambiarlo |
| Pedido de token a Keycloak | Se arma con `RestClient.builder()` (los dos servicios), sin pasar por Spring Boot | No lleva traceId. No importa: Keycloak no escribe nuestros logs |
| ¿Qué escribe cada servicio en una reserva? | **Nada** el Gateway, ms-socios ni ms-equipamiento (comprobado con el stack) | Sin una línea de log no hay traceId que buscar: hace falta una línea por pedido (4.2) |
| Número de la decisión | La 0024 la tomó A en `feature/a-noches-crear`, todavía sin fusionar | Esta es la 0025 |
| Tests antes de empezar | Gateway 12, ms-socios 378, ms-equipamiento 131 y ms-observaciones 986: todos pasan | ms-socios dio 62 errores en la primera corrida por correr dos proyectos con Testcontainers en paralelo; solo, 0 fallos (sección 13) |

### 4.2 Las decisiones principales

| Decisión | Elegida | Por qué |
|---|---|---|
| Biblioteca | Micrometer Tracing con el bridge de Brave, sin versión | La integra Spring Boot 3; no hay que escribir Java. Brave es una sola dependencia (punto 1) |
| Muestreo | `management.tracing.sampling.probability: 1.0` | Con el 0.1 por defecto, 9 de cada 10 pedidos no tendrían traceId y V9 fallaría al azar (punto 2) |
| Exportar | No: solo correlación por logs | V9 pide `grep`, no un gráfico. Sin contenedor nuevo ni exportador (punto 3) |
| Gateway (WebFlux) | `spring.reactor.context-propagation: auto` | Sin esto, el traceId se propaga pero las líneas del Gateway salen con `[ ]` (punto 4) |
| Tareas programadas | Nada que hacer: Spring Boot les abre una traza por ejecución | Comprobado con las dos tareas (punto 5) |
| Una línea por pedido | DEBUG de `DispatcherServlet` y `RoutePredicateHandlerMapping`, **solo en `docker-compose.demo.yml`** | Lo eligió la integrante: la base queda limpia y el demo es el entorno de las pruebas de punta a punta (punto 6) |
| Descartado: DEBUG en la base | — | Los healthchecks cada 10 s llenarían el log |
| Descartado: filtro propio | — | Java nuevo en los cuatro proyectos. Queda como mejora (sección 17) |

## 5. Estructura de archivos

| Archivo | Nuevo o modificado | Responsabilidad |
|---|---|---|
| `api-gateway/pom.xml` (C) | Modificado | `micrometer-tracing-bridge-brave` |
| `ms-socios/pom.xml` (A) | Modificado | Igual |
| `ms-equipamiento/pom.xml` (B) | Modificado | Igual |
| `ms-observaciones/pom.xml` (D) | Modificado | Igual |
| `api-gateway/src/main/resources/application.yml` (C) | Modificado | `management.tracing.sampling.probability: 1.0` y `spring.reactor.context-propagation: auto` |
| `ms-socios/src/main/resources/application.yml` (A) | Modificado | `management.tracing.sampling.probability: 1.0` |
| `ms-equipamiento/src/main/resources/application.yml` (B) | Modificado | Igual |
| `ms-observaciones/src/main/resources/application.yml` (D) | Modificado | Igual |
| `docker-compose.demo.yml` (C) | Modificado | Bloques `api-gateway`, `ms-socios` y `ms-equipamiento`, y una variable en `ms-observaciones`: los dos loggers en DEBUG |
| `ms-equipamiento/src/test/.../evento/ObservacionesClientTrazaTest.java` | Nuevo | El aviso de eventos manda `traceparent` (sección 13) |
| `docs/decisiones/0025-trazabilidad.md` | Nuevo | La decisión |
| `docs/pruebas/proceso-a/02-manual/02-v9-traceid.yml` | Nuevo | El pedido de la prueba V9, con las instrucciones en Docs |
| `docs/integrantes/b/10-trazabilidad.md` | Nuevo | Este documento |

No cambia ninguna clase de `src/main/java`.

## 6. Explicación del código

No hay clases nuevas: todo lo hace Spring Boot a partir de la dependencia. Lo que conviene saber para explicarlo:

- **Quién crea el traceId.** Al entrar un pedido, Spring abre una *observación*: una medición con nombre, inicio y fin. Con el bridge de Brave en el classpath, cada observación se convierte también en un *span*, un tramo de la traza con su propio `spanId`. Si el pedido trae el header `traceparent`, el span nuevo usa ese traceId y queda como hijo del span de quien llamó. Si no lo trae, como pasa en el Gateway, se inventa un traceId nuevo.
- **Cómo llega al log.** Mientras dura el span, Brave escribe `traceId` y `spanId` en el MDC de SLF4J, un mapa por hilo que Logback lee al formatear. El patrón por defecto de Spring Boot 3.5 los muestra como `[traceId-spanId]` después del nombre del hilo. Por eso no hubo que cambiar ningún `logging.pattern`.
- **Cómo viaja.** El `RestClient.Builder` que inyecta Spring Boot trae un `ObservationRegistry`. Cada pedido que sale abre un span hijo y agrega el header W3C `traceparent: 00-<traceId>-<spanId>-01`. **Por eso importa que los clientes usen el builder inyectado y no `RestClient.builder()`:** el armado a mano no tiene el registro y no agrega nada. `ClienteObservacionesConfig.clienteObservaciones` ya lo recibía por parámetro, y `configurar()` solo le suma URL, fábrica con timeouts e interceptor de token, sin tocar la observación.
- **El Gateway.** Spring Cloud Gateway propaga el header al servicio de destino por su cuenta, con la dependencia en el classpath. Lo que no hace solo es escribir el traceId en sus propios logs. En WebFlux el pedido salta de hilo en hilo, y el traceId vive en el contexto de Reactor, no en el hilo. `spring.reactor.context-propagation: auto` hace que Reactor lo copie al hilo (y al MDC) en cada paso.
- **Las tareas programadas.** Con actuator y tracing, Spring Boot registra `ScheduledTasksObservabilityAutoConfiguration`, que envuelve cada ejecución de un `@Scheduled` en una observación. Así `ReintentoEventosTarea` y `ReevaluacionTarea` tienen traceId sin cambios en su código.
- **`ObservacionesClientTrazaTest`.** Arma un contexto chico de Spring con las mismas autoconfiguraciones que usa el servicio (`ApplicationContextRunner`), toma de ahí el builder y le aplica `ClienteObservacionesConfig.configurar`, como `ObservacionesClientTest`. Un servidor simulado guarda el `traceparent` que recibe. No es un `@SpringBootTest` porque ahí Spring Boot apaga el tracing en los tests.

## 7. Flujo de ejecución

**Una reserva por el Gateway (lo que prueba V9):**

```mermaid
sequenceDiagram
    participant P as Postman / Bruno
    participant G as api-gateway
    participant O as ms-observaciones
    participant E as ms-equipamiento
    participant S as ms-socios
    P->>G: POST /api/reservas (sin traceparent)
    Note over G: traceId nuevo: 6af1dd81…<br/>log: [6af1dd81…-b137…] Route matched: reservas
    G->>O: POST /api/reservas<br/>traceparent: 00-6af1dd81…-…-01
    Note over O: mismo traceId, spanId propio<br/>log: [6af1dd81…-dff1…] POST "/api/reservas"
    O->>E: GET /internal/equipos/3<br/>traceparent: 00-6af1dd81…-…-01
    Note over E: log: [6af1dd81…-3b4e…] GET "/internal/equipos/3"
    O->>S: GET /internal/socios/{sub}/elegibilidad<br/>traceparent: 00-6af1dd81…-…-01
    Note over S: log: [6af1dd81…-8b43…] GET ".../elegibilidad"
    O-->>G: 422 R8_ALTURA_MINIMA
    G-->>P: 422
```

Las líneas `Route matched` y `POST "/api/reservas"` salen solo con el perfil demo (sección 4.2). Sin el demo, el traceId viaja igual y aparece en cualquier línea que escriban los servicios.

**El aviso de un equipo no operativo (tarea programada):** `ReintentoEventosTarea` corre cada minuto. Spring Boot abre una traza nueva para esa ejecución, el aviso sale con `traceparent` y ms-observaciones procesa `POST /internal/eventos/equipos-no-operativos` con el mismo traceId. Es una traza distinta de la del pedido que informó el daño: se unen por el `eventoId` (decisión 0025, punto 5).

## 8. Interacciones

| Desde → hacia | Qué viaja | Si falta el header |
|---|---|---|
| Cliente → Gateway | Nada (Postman no manda `traceparent`) | El Gateway arranca la traza |
| Gateway → ms-socios, ms-equipamiento, ms-observaciones | `traceparent` (Spring Cloud Gateway) | El servicio arranca una traza propia: se pierde la correlación, pero el pedido funciona igual |
| ms-observaciones → ms-socios y ms-equipamiento | `traceparent` (`RestClient.Builder` de Spring Boot) | Igual |
| ms-observaciones → Horizons y Open-Meteo | `traceparent` (mismo builder) | Las APIs externas lo ignoran: es un header más |
| ms-equipamiento → ms-observaciones (eventos) | `traceparent` (mismo builder) | Igual |
| ms-observaciones y ms-equipamiento → Keycloak (token) | No viaja: ese `RestClient` se arma a mano | Sin efecto: Keycloak no escribe nuestros logs |

El header no reemplaza ni toca el `Authorization`: los tokens siguen como en el documento 05 y la decisión 0003.

## 9. Persistencia

No aplica: no se guarda nada. Sin exportador, los spans solo existen mientras dura el pedido. El traceId no se guarda en ninguna entidad (decisión 0025, punto 5).

## 10. Validaciones y reglas

No aplica como regla de negocio. Lo que se cumple, y dónde:

| Qué | Dónde | Cómo |
|---|---|---|
| Todo pedido tiene traceId | `application.yml` de los cuatro | `sampling.probability: 1.0` |
| El traceId llega al log en el Gateway | `application.yml` del Gateway | `spring.reactor.context-propagation: auto` |
| El aviso de eventos propaga | `ClienteObservacionesConfig.clienteObservaciones` | Recibe el `RestClient.Builder` de Spring Boot. Lo verifica `ObservacionesClientTrazaTest` |
| Una línea por pedido para V9 | `docker-compose.demo.yml` | Loggers en DEBUG por `SPRING_APPLICATION_JSON` |

## 11. Manejo de errores

No hay casos nuevos: ningún código HTTP ni ProblemDetail cambia. Lo que sí mejora es el diagnóstico de los existentes. Un 500 de ms-equipamiento (`ConcurrenciaAdvice`, `log.error("500 en …")`) o una advertencia de la reevaluación ahora llevan el traceId del pedido o de la ejecución que falló, en uso normal y sin el demo.

Si un servicio de la cadena no tuviera la dependencia, no falla nada: ese servicio arranca su propia traza y solo se corta la correlación.

## 12. Seguridad

- **El token no aparece en los logs.** El DEBUG de `DispatcherServlet` deja `enableLoggingRequestDetails=false`, que es el valor por defecto: no escribe headers ni parámetros de formulario. Se ve en el propio log: "request parameters and headers will be masked".
- **Sí aparecen las rutas,** incluido el `sub` de la socia en `/internal/socios/{sub}/elegibilidad`. El `sub` es un UUID y no un dato personal, pero por esto también el DEBUG queda solo en el demo.
- **`traceparent` no da permisos:** es un identificador de correlación. Un cliente podría mandar uno inventado, y lo único que lograría es elegir con qué número se loguea su pedido. Ningún endpoint lo usa para decidir nada.

## 13. Pruebas

Comandos: `cd <proyecto> && ./mvnw test` en los cuatro. Hay que correrlos de a uno: ver la nota de ms-socios abajo.

**Resultados:**

| Proyecto | Antes | Después |
|---|---|---|
| api-gateway | 12, 0 fallos | 12, 0 fallos |
| ms-socios | 378, 0 fallos | 378, 0 fallos |
| ms-equipamiento | 131, 0 fallos | **134**, 0 fallos (3 nuevos) |
| ms-observaciones | 986, 0 fallos | 986, 0 fallos |

**Nota sobre la corrida inicial de ms-socios:** la primera vez corrí los cuatro proyectos en paralelo, y ms-socios dio 62 errores con "Could not find a valid Docker environment". ms-socios y ms-equipamiento arrancaron Testcontainers en el mismo segundo y se pisaron en el named pipe de Docker en Windows. Corrido solo, sobre una copia limpia de `develop`, dio 378 tests y 0 fallos. No es un problema del código.

**Test nuevo:** `ObservacionesClientTrazaTest` (ms-equipamiento), 3 tests:

| Test | Qué prueba |
|---|---|
| `elAvisoLlevaElTraceIdDeLaEjecucionEnCurso` | Dentro de una observación como la de un `@Scheduled`, el aviso manda `traceparent` con formato W3C y **el mismo traceId** de esa ejecución |
| `sinTrazaEnCursoElAvisoArrancaUnaNueva` | Sin nada en curso, el header sale igual, con una traza nueva |
| `conUnBuilderArmadoAManoNoHayTraceparent` | Contraprueba: con `RestClient.builder()` no hay header. Muestra que lo agrega el builder de Spring Boot y que el test no pasaría con cualquier cliente |

**Verificación con el stack (V9), el 09/11/2026.** Con `docker compose -f docker-compose.yml -f docker-compose.demo.yml up --build -d`, token de `socio.pleno` con PKCE, M31 con el Dobson A a 3 días (el pedido de `02-v9-traceid.yml`), respuesta 422 R8. `docker compose logs | grep 6af1dd81dc6717a86335ae604f0bbbdd`:

```
api-gateway-1      | 14:49:39.049Z DEBUG [api-gateway] [ parallel-6] [6af1dd81dc6717a86335ae604f0bbbdd-b13749cda1f54d02] o.s.c.g.h.RoutePredicateHandlerMapping : Route matched: reservas
ms-observaciones-1 | 14:49:39.926Z DEBUG [ms-observaciones] [nio-8083-exec-2] [6af1dd81dc6717a86335ae604f0bbbdd-dff12e7cccbf8fb2] o.s.web.servlet.DispatcherServlet : POST "/api/reservas", parameters={}
ms-equipamiento-1  | 14:49:42.801Z DEBUG [ms-equipamiento] [nio-8082-exec-4] [6af1dd81dc6717a86335ae604f0bbbdd-3b4eb6866fb154da] o.s.web.servlet.DispatcherServlet : GET "/internal/equipos/3", parameters={}
ms-equipamiento-1  | 14:49:45.052Z DEBUG [ms-equipamiento] [nio-8082-exec-4] [6af1dd81dc6717a86335ae604f0bbbdd-3b4eb6866fb154da] o.s.web.servlet.DispatcherServlet : Completed 200 OK
ms-socios-1        | 14:49:47.976Z DEBUG [ms-socios] [nio-8081-exec-4] [6af1dd81dc6717a86335ae604f0bbbdd-8b43898801b575f8] o.s.web.servlet.DispatcherServlet : GET "/internal/socios/22222222-2222-2222-2222-222222222222/elegibilidad?habilitacion=BASICA"
ms-socios-1        | 14:49:49.753Z DEBUG [ms-socios] [nio-8081-exec-4] [6af1dd81dc6717a86335ae604f0bbbdd-8b43898801b575f8] o.s.web.servlet.DispatcherServlet : Completed 200 OK
ms-observaciones-1 | 14:49:50.903Z DEBUG [ms-observaciones] [nio-8083-exec-2] [6af1dd81dc6717a86335ae604f0bbbdd-dff12e7cccbf8fb2] o.s.web.servlet.DispatcherServlet : Completed 422 UNPROCESSABLE_ENTITY
```

(Recortadas: sin la fecha, el PID y una línea repetida de cada servicio, que se explica en la sección 17.) **El mismo traceId en los cuatro contenedores, con un spanId distinto en cada uno.**

**Otras comprobaciones con el stack:**

| Qué | Resultado |
|---|---|
| Sin `spring.reactor.context-propagation` en el Gateway | Sus líneas salen con `[ ]`; los servicios igual reciben el traceId |
| Con `LOGGING_LEVEL_ORG_SPRINGFRAMEWORK_WEB_SERVLET_DISPATCHERSERVLET=DEBUG` | No sale nada: Spring Boot pasa el nombre a minúsculas. Por eso se usa `SPRING_APPLICATION_JSON` |
| Reintento de eventos (mantenimiento del Dobson B, después vuelto a OPERATIVO) | `[scheduling-1] [6af1da4f…-7073…] ReintentoEventosTarea : Evento f2399a25… entregado`, y ms-observaciones recibe `POST "/internal/eventos/equipos-no-operativos"` con `[6af1da4f…-b015…]`: el mismo traceId |
| Reevaluación de D (demo, cron cada minuto) | `[scheduling-1] [6af1dd97…-c88b…] ReevaluacionService : No se pudo evaluar las noches próximas…`: la tarea tiene traceId propio |
| Sin el demo (stack normal), pedido igual | ms-socios y ms-equipamiento no escriben ninguna línea: por eso hace falta el DEBUG del demo para V9 |

**Lo que NO se probó:**
- **Con un test automático, la propagación del Gateway** ni la de los clientes de ms-observaciones: solo con el stack. El Gateway no tiene tests de este tipo, y los clientes de ms-observaciones son de D y A.
- **Que el `@Bean clienteObservaciones` reciba el builder de Spring Boot** lo prueba el stack (el aviso llegó con el mismo traceId), no el test, que usa `configurar()` como `ObservacionesClientTest`. El `@Bean` arma el cliente adentro, y `MockRestServiceServer` tiene que engancharse antes del `build()`.
- **Llamadas de la reevaluación a ms-equipamiento con traceId:** en el demo no había reservas futuras, así que la reevaluación no llamó a nadie. Se sabe por el mecanismo (mismo builder), no por una línea de log.
- **Horizons y Open-Meteo:** el header sale, pero no se verificó del otro lado (son APIs externas y en el demo responde WireMock).

## 14. Configuración

- **Dependencia nueva:** `io.micrometer:micrometer-tracing-bridge-brave` en los cuatro pom, sin versión (BOM de Spring Boot 3.5.16).
- **Propiedades:**
  - `management.tracing.sampling.probability: 1.0` (los cuatro);
  - `spring.reactor.context-propagation: auto` (Gateway);
  - en `docker-compose.demo.yml`, `SPRING_APPLICATION_JSON` con `logging.level.org.springframework.web.servlet.DispatcherServlet: DEBUG` (los tres servicios) y `logging.level.org.springframework.cloud.gateway.handler.RoutePredicateHandlerMapping: DEBUG` (Gateway).
- **Variables de entorno y puertos:** ninguno nuevo.
- **Comandos:**
  - `./scripts/build-all.sh` y después `docker compose up --build -d`, porque la dependencia tiene que entrar en el JAR;
  - para V9, `docker compose -f docker-compose.yml -f docker-compose.demo.yml up --build -d` y los pasos de `02-v9-traceid.yml`.

## 15. Integración con el resto

**Ofrece:**

| A quién | Qué |
|---|---|
| Las cuatro | traceId en cada línea de log de su servicio, sin cambiar código. Para que un cliente HTTP nuevo propague, tiene que recibir el `RestClient.Builder` inyectado |
| D (README) y la defensa | La prueba V9 en `docs/pruebas/proceso-a/02-manual/02-v9-traceid.yml` |

**Usa:** el `RestClient.Builder` de Spring Boot en los clientes de B (ms-observaciones y ms-equipamiento) y de C (Horizons y Open-Meteo), sin tocarlos; las variables `turnoR8`, `equipoDobsonA`, `objetoM31` y `sitioClub` de la colección del proceso A (D), sin tocarla.

**Contratos:** no cambia ninguno. `traceparent` es un header estándar que manejan Spring y Spring Cloud Gateway en los dos extremos.

**Pendiente de otras:** cada dueña revisa sus dos líneas (pom y `application.yml`); C revisa además `spring.reactor` y `docker-compose.demo.yml`.

## 16. Relación con el enunciado

- **Criterio V9 del cuestionario de la cátedra (04/11; preguntas 6, 11, 13 y 14):** el mismo traceId en los logs del Gateway y de los tres servicios, verificado con el stack.
- **Microservicios que colaboran detrás de un API Gateway:** la traza muestra el recorrido real de un pedido entre servicios.
- **Resiliencia:** los reintentos de Resilience4j se ven como varias llamadas con el mismo traceId (sección 17).
- **Observabilidad con actuator:** usa la infraestructura de observaciones que Spring Boot ya trae con actuator.

## 17. Limitaciones y pendientes

- **La propagación funciona siempre; la línea por pedido, solo en el demo.**
  - En uso normal, sin el demo, el traceId viaja entre los cuatro servicios y aparece en cualquier línea que el servicio escriba: advertencias, errores y avisos.
  - El DEBUG de `DispatcherServlet` y `RoutePredicateHandlerMapping` está solo en `docker-compose.demo.yml`, para tener una línea por pedido y poder demostrar V9. Sin el demo, un pedido que sale bien no escribe nada en el Gateway, ms-socios ni ms-equipamiento.
- **Alternativas descartadas:**
  - **DEBUG en la configuración base:** ensucia los logs con los healthchecks, dos líneas cada 10 s por servicio.
  - **Un filtro propio por servicio:** Java nuevo en los cuatro proyectos, tres de ellos de otras integrantes. **Queda como mejora posible** si se quieren logs de acceso permanentes: una línea INFO por pedido (método, ruta, estado y duración), sin contar `/actuator`.
- **Con el demo, los healthchecks también escriben.** Cada 10 s, dos líneas DEBUG por servicio (`GET "/actuator/health"` y `Completed 200 OK`), cada una con su propio traceId. No molestan al `grep` por traceId, pero sí al mirar el log entero.
- **La traza de una tarea programada no se une con la del pedido que la originó.** El daño se informa en un pedido y el aviso sale después, desde la tarea, con otro traceId. Para unirlas está el `eventoId` en el log de ms-equipamiento.
- **El pedido de token a Keycloak no lleva traceId:** ese `RestClient` se arma a mano (documento 05 y decisión 0003, punto 9). No afecta V9.
- **Las llamadas dobles de la primera corrida eran reintentos por el arranque en frío.** En el pedido de la sección 13, el primero después de levantar el demo, hubo dos `GET "/internal/equipos/3"` y dos `GET ".../elegibilidad"`, con el mismo traceId y distinto spanId. Confirmado:
  - **Repetido con los servicios calientes** (mismo pedido, 20 minutos después, traceId `6af1e21d22b89e60e0b06ee649b26b38`, 422 en 3,7 s): **una sola línea `DispatcherServlet : GET` de cada una.**
  - **Los tiempos coinciden con el `@Retry` de `clientes.yml`** (timeout de lectura de 3 s y primera espera de 0,5 s). Cada segunda llamada llegó unos 3,5 s después de que ms-observaciones mandó la primera: en ms-socios, la primera entró tarde (servicio frío) y la segunda empezó mientras la primera seguía en curso, porque el cliente ya la había dado por vencida. Con dos llamadas seguidas del mismo hilo no se solaparían.
  - **Por qué distinto spanId:** cada intento es un pedido HTTP nuevo, con su propio span hijo dentro de la misma traza.
  - **Lo que no se ve:** ms-observaciones no escribe una línea cuando reintenta. El reintento se deduce de los dos pedidos que llegan del otro lado y de los tiempos, no de un log del cliente.
  - Es un buen ejemplo para el oral: la traza muestra los reintentos de Resilience4j sin agregar código.
- **Sin Zipkin no se ve la traza dibujada** ni cuánto tardó cada tramo. Si se quisiera, se agrega un exportador y un contenedor (decisión 0025, alternativas).
- **El formato de cada línea de log cambió:** suma `[traceId-spanId]`.
- **Las secciones 1 a 4 de este documento no se escribieron antes de programar,** como pide el plan 7.1. Primero se agregaron la dependencia y la propiedad y se midió con el stack, porque el diseño dependía de lo que se encontrara (que tres contenedores no escribían nada). Se escribieron después, con lo que se sabía en ese momento.
- **Para el README (es de D), agregar:**
  - En "Pruebas de punta a punta", una entrada para V9: "Trazabilidad (V9): con el perfil demo, correr `docs/pruebas/proceso-a/02-manual/02-v9-traceid.yml`, copiar el traceId de la línea `Route matched: reservas` del Gateway y buscarlo con `docker compose -f docker-compose.yml -f docker-compose.demo.yml logs | grep <traceId>`. Tiene que aparecer en los cuatro contenedores. Sin el demo, el traceId viaja igual, pero solo aparece en las líneas que los servicios escriben (advertencias, errores y avisos)."
  - En "Cómo levantarlo", una nota: después de traer este cambio, correr `./scripts/build-all.sh` antes de `docker compose up --build`, porque la dependencia nueva tiene que entrar en el JAR.
  - En la lista de decisiones, el enlace a la 0025.
- **Plan 10.1:** si tiene una fila para V9, pasa a "Hecho" al fusionar.
