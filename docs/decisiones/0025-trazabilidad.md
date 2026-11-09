# 0025 · Trazabilidad: el mismo traceId en el Gateway y en los tres servicios

Propone: Milagros Cerutti (B) · Fecha: 09/11/2026 · Estado: propuesta (MR pendiente; revisoras: las cuatro, porque toca el `pom.xml` y el `application.yml` de cada proyecto (plan 6.4), y C además por `docker-compose.demo.yml` y por la línea de `spring.reactor` del Gateway) · Agrega: plan 2.1 (dependencias principales) · Número: la 0024 la tomó A en `feature/a-noches-crear`

## Contexto

En el cuestionario de la cátedra del 04/11 nos comprometimos al criterio **V9**: el mismo traceId tiene que aparecer en los logs del Gateway y de los tres servicios (preguntas 6, 11, 13 y 14). Ni el plan ni el código lo tenían.

Lo que había al empezar:

- **Los cuatro proyectos tienen `spring-boot-starter-actuator`** (plan 2.1, para los healthchecks), pero ninguno tenía tracing.
- **Ninguno tiene `logging.pattern` propio ni `logback*.xml`.** El patrón por defecto de Spring Boot 3.5 ya trae el lugar para el traceId (`${LOG_CORRELATION_PATTERN}`), que Spring Boot completa solo cuando hay tracing en el classpath. Al arrancar se ve como `[` y espacios `]`.
- **Los clientes HTTP ya usan el `RestClient.Builder` de Spring Boot:** en ms-observaciones, `ClientesHttpConfig` (ms-socios y ms-equipamiento), `HorizonsConfig` y `OpenMeteoConfig`; en ms-equipamiento, `ClienteObservacionesConfig` (el aviso de eventos). Ese builder es el que agrega el header de propagación.
- **En una reserva, el Gateway, ms-socios y ms-equipamiento no escriben ninguna línea de log.** Sus endpoints no loguean nada cuando todo sale bien. Aunque el traceId viaje bien, `grep` no lo encuentra en esos contenedores. Comprobado con el stack levantado (documento 10, sección 13).

## Decisión

1. **Micrometer Tracing con el bridge de Brave** (`io.micrometer:micrometer-tracing-bridge-brave`) en los cuatro `pom.xml`, **sin versión**: la maneja Spring Boot 3.5.16 (BOM de Micrometer Tracing).
   - **Por qué Micrometer Tracing:** es lo que Spring Boot 3 trae integrado (reemplazó a Spring Cloud Sleuth, que no existe para Boot 3). Con la dependencia sola, Spring Boot crea el tracer, abre una observación por cada pedido HTTP que entra y por cada uno que sale con el builder, pone `traceId` y `spanId` en el MDC del log y agrega el header en los pedidos salientes. No hay que escribir Java.
   - **Por qué Brave y no OpenTelemetry:** los dos bridges hacen lo mismo para lo que necesitamos (formato W3C `traceparent`, que es el que usa Spring Boot por defecto con cualquiera de los dos). Brave es una sola dependencia y no arrastra el SDK de OpenTelemetry, que solo tiene sentido si se exporta a un colector.

2. **`management.tracing.sampling.probability: 1.0`** en los cuatro `application.yml`.
   - El valor por defecto es 0.1: solo se traza 1 de cada 10 pedidos. En los otros 9 no hay traceId, y la prueba V9 fallaría al azar.
   - Con 1.0 se traza todo. El costo es mínimo porque no se exporta nada (punto 3): solo se generan dos números y se escriben en el log.
   - La decisión de muestrear la toma el primero de la cadena (el Gateway) y viaja en el header (`-01` al final del `traceparent`). Los servicios la respetan. Igual se pone 1.0 en todos, porque las tareas programadas arrancan su propia traza (punto 5).

3. **Solo correlación por logs: sin Zipkin, sin exportador y sin colector.** El objetivo de V9 es seguir un pedido con `docker compose logs | grep <traceId>`. No se agrega un contenedor nuevo al compose ni un exportador en los pom. Sin exportador, Brave no manda los spans a ningún lado: solo viven mientras dura el pedido.

4. **`spring.reactor.context-propagation: auto` en el `application.yml` del Gateway.**
   - El Gateway es WebFlux: un pedido pasa por varios hilos, y el traceId vive en el contexto de Reactor, no en el hilo. Sin esto, la propagación al servicio funciona, pero **las líneas de log del propio Gateway salen con la correlación vacía**. Comprobado con el stack: `[ ]` sin la propiedad, `[6af1da07…-605d…]` con ella.
   - Con `auto`, Reactor copia el contexto al hilo (y por lo tanto al MDC) en cada operador. Es la configuración que recomienda Spring Boot para tracing en aplicaciones reactivas.
   - Los servicios son Spring MVC (un hilo por pedido), así que no la necesitan.

5. **Tareas programadas: sí llevan traceId, uno nuevo por ejecución.** La reevaluación horaria de ms-observaciones (`ReevaluacionTarea`) y el reintento de eventos de ms-equipamiento (`ReintentoEventosTarea`) arrancan sin pedido HTTP. Spring Boot 3.5, con actuator y tracing, registra `ScheduledTasksObservabilityAutoConfiguration`, que envuelve cada ejecución de un `@Scheduled` en una observación. Esa observación abre una traza nueva.
   - **Reintento de eventos:** comprobado con el stack. La línea "Evento … entregado" sale con traceId en el hilo `scheduling-1`, y ms-observaciones recibe el `POST /internal/eventos/equipos-no-operativos` con el mismo traceId (documento 10, sección 13).
   - **Reevaluación:** comprobado con el perfil demo (cron cada minuto). Sus advertencias salen con traceId en el hilo `scheduling-1`. Las llamadas que haga a ms-equipamiento van con el mismo builder, así que llevan el header como cualquier otra.
   - **Cada ejecución es una traza distinta,** que no se relaciona con el pedido que originó el evento. El daño se informa en un pedido (traza 1), y el aviso a ms-observaciones sale un minuto después desde la tarea (traza 2). Para unirlas está el `eventoId`, que figura en el log de ms-equipamiento. Unirlas guardando el traceId en `EventoPendiente` cambiaría una entidad y el contrato A.3: no se hace (punto 8).

6. **Una línea por pedido, solo en el perfil demo.** Para que el V9 encuentre el traceId en los cuatro contenedores, `docker-compose.demo.yml` sube a DEBUG dos loggers de Spring:
   - en ms-socios, ms-equipamiento y ms-observaciones, `org.springframework.web.servlet.DispatcherServlet`: escribe `POST "/api/reservas", parameters={}` al entrar y `Completed 422 UNPROCESSABLE_ENTITY` al salir. No muestra headers ni cuerpos (`enableLoggingRequestDetails=false` por defecto), así que el token no aparece en el log;
   - en el Gateway, `org.springframework.cloud.gateway.handler.RoutePredicateHandlerMapping`: escribe `Route matched: reservas` y a qué servicio se manda.

   Va por `SPRING_APPLICATION_JSON` y no por `LOGGING_LEVEL_...`: en una variable de entorno, Spring Boot pasa el nombre del logger a minúsculas y solo sirve para paquetes, no para una clase (comprobado: con la variable, no salía nada).

7. **En uso normal (sin demo), la propagación funciona igual y el traceId aparece en cualquier línea que el servicio escriba:** advertencias, errores y avisos. Por ejemplo, el "Aviso al socio …" de `AvisoServiceImpl`, el `log.error("500 en …")` de `ConcurrenciaAdvice` o las advertencias de la reevaluación. Lo que no hay en uso normal es una línea por cada pedido que sale bien.

8. **Nada de esto cambia contratos.** El header `traceparent` es estándar (W3C Trace Context), lo agrega y lo lee Spring en los dos extremos, y los controllers no lo ven. A.3, A.5 y los JSON no cambian.

## Alternativas

- **DEBUG en la configuración base** (punto 6): habría una línea por pedido siempre, pero el healthcheck del compose llama a `/actuator/health` cada 10 s en cada servicio, y cada llamada suma dos líneas DEBUG. El log normal quedaría lleno de healthchecks.
- **Un filtro propio por servicio** que escriba una línea INFO por pedido, sin contar `/actuator` (punto 6): los logs quedan más limpios, pero es Java nuevo en los cuatro proyectos, tres de ellos de otras integrantes (ms-socios de A, Gateway de C, ms-observaciones de D), con tests en cada uno. **Queda como mejora posible** si se quieren logs de acceso permanentes.
- **El DEBUG como variable en la instrucción de la prueba** (punto 6): no queda en ningún archivo y depende de que quien prueba copie bien el comando. Se eligió `docker-compose.demo.yml`, que ya es el entorno de las pruebas de punta a punta (plan 8.5).
- **Un `logging.pattern` propio con `%X{traceId}`:** el patrón por defecto de 3.5 ya lo muestra. Uno propio habría que mantenerlo igual en los cuatro.
- **OpenTelemetry en lugar de Brave** (punto 1): más dependencias, para lo mismo si no se exporta.
- **Zipkin en el compose** (punto 3): mostraría la traza dibujada, pero suma un contenedor, un exportador en cada pom y algo más que explicar. V9 pide correlación por logs.
- **Guardar el traceId del pedido en `EventoPendiente`** (punto 5): uniría la traza del daño con la del aviso, pero cambia una entidad y el contrato A.3.
- **`RestTemplate` o un cliente armado con `RestClient.builder()`** en el aviso de eventos: no propagan. El test `ObservacionesClientTrazaTest` lo muestra con una contraprueba.

## Consecuencias

- **Las cuatro:** revisan la dependencia nueva en su `pom.xml` y las cuatro líneas de `management.tracing` en su `application.yml`. Después de fusionar, corren `./scripts/build-all.sh` (plan 6.4) y levantan el compose de nuevo: la dependencia entra en el JAR.
- **C:** revisa también `spring.reactor.context-propagation` en el `application.yml` del Gateway y los bloques nuevos de `docker-compose.demo.yml` (`api-gateway`, `ms-socios`, `ms-equipamiento` y la variable agregada a `ms-observaciones`).
- **El formato del log cambia:** cada línea suma una columna `[traceId-spanId]` después del nombre del hilo. Si alguna integrante tiene un script que parsea los logs, revisarlo.
- **Tests:** `@SpringBootTest` apaga el tracing en los tests, así que los tests existentes no cambian. El test nuevo arma un contexto chico con las autoconfiguraciones de tracing.
- **Plan 2.1:** este archivo agrega `micrometer-tracing-bridge-brave` a la fila "Dependencias principales". El plan no se edita en este MR: como las demás decisiones, esta lo modifica en lo que dice (CLAUDE.md, "Fuentes de verdad").
- **Prueba V9:** `docs/pruebas/proceso-a/02-manual/02-v9-traceid.yml`, contra el perfil demo.
