# 0006 · Clientes HTTP de ms-observaciones: lo que el plan no define

Propone: B · Fecha: 25/10/2026 · Estado: aceptada (MR !10)

## Contexto

El plan v2 define cómo tienen que ser las llamadas de ms-observaciones a ms-socios y a ms-equipamiento: `RestClient` con timeouts de 3 s (2.1), qué token lleva cada método de los clientes (2.2), los valores de Resilience4j de las instancias `socios` y `equipamiento` (A.7) y que los clientes lanzan `ServicioNoDisponibleException` si el otro servicio no responde (A.6). La decisión 0003 (punto 7) dejó pendiente reintentar el 409 `MODIFICACION_CONCURRENTE` de ms-equipamiento. Para implementarlo quedan sin definir:

- dónde están las URLs de los dos servicios y cómo recibe cada cliente su `RestClient`;
- cómo sabe el interceptor si una llamada es una consulta o una acción del sistema;
- si los 4xx cuentan como fallas en el circuit breaker, y si se reintenta con el circuito abierto;
- qué devuelve el cliente cuando el 409 de concurrencia se agota y cuando ms-equipamiento responde otro 4xx;
- cuándo se borra `FakeEquipamientoClient` y qué pasa con el test de D que exige que no haya `EquipamientoClient` sin el perfil `fake`;
- que el pedido del token a Keycloak no usa los timeouts del `RestClient`: Spring Security lo hace con su propio cliente.

## Decisión

1. **URLs y beans.**
   - Claves nuevas en `clientes.yml`, con el patrón de `clientes.observaciones.url` (decisión 0003, punto 5): `clientes.socios.url: http://ms-socios:8081` y `clientes.equipamiento.url: http://ms-equipamiento:8082` (puertos del plan 2.3).
   - `config/ClientesHttpConfig` publica dos `RestClient`: **`clienteSocios`** y **`clienteEquipamiento`**, cada uno con su URL base, los timeouts y el interceptor de token. Cada cliente lo recibe por el nombre del parámetro del constructor (`RestClient clienteSocios`).
   - El interceptor está en `config/TokenInterceptor`, de B (como `ClientesHttpConfig`, en la carpeta `config/` compartida).

2. **El token se elige por método HTTP, como forma de cumplir el plan 2.2.** El plan dice que `consultarElegibilidad`, `obtenerEquipo` y `buscarOperativos` reenvían el token de la usuaria si hay un pedido autenticado (si no, el de servicio), y que `registrarInasistencia`, `registrarHoras` y `reportarDanio` usan siempre el de servicio. En A.3 esos tres métodos de consulta son exactamente los tres `GET` internos, y las tres acciones son exactamente los tres `POST`. Por eso el interceptor aplica la regla del plan mirando el pedido:
   - **`GET` con una persona autenticada en el pedido actual** (`JwtAuthenticationToken` en el `SecurityContextHolder`): se reenvía su JWT.
   - **`GET` sin persona** (tarea programada) **y cualquier otro método:** token de `club-servicio` (client credentials, `AuthorizedClientServiceOAuth2AuthorizedClientManager`).
   - El token de servicio se guarda siempre a nombre de un **dueño fijo** (`ms-observaciones`). Por defecto Spring lo guardaría a nombre de quien esté autenticado, y como una acción (`registrarHoras` en un cierre) ocurre dentro del pedido de una socia, habría un token de servicio por persona.
   - **Regla para quien agregue un endpoint interno:** una consulta va por `GET` y una acción del sistema por `POST` (o `PUT`, `PATCH`, `DELETE`). Un endpoint de consulta por `POST` saldría con el token de servicio.
   - Lo prueba `TokenInterceptorTest`, con los seis endpoints de A.3, con persona y sin persona.

3. **Lectura de "`ignore-exceptions` con los errores 4xx" (A.7).**
   - **Reintento:** `ignore-exceptions` con `HttpClientErrorException` (todos los 4xx) y además `CallNotPermittedException`: con el circuito abierto, reintentar solo suma 3,5 s de espera para el mismo rechazo.
   - **Circuit breaker:** `ignore-exceptions` con `HttpClientErrorException` (y en `equipamiento`, también `ModificacionConcurrenteException`, punto 4). Un 4xx es una respuesta, no una caída: si contara, unos pocos pedidos de un equipo inexistente abrirían el circuito y dejarían a todas sin servicio durante 30 s.
   - Los valores de A.7 se escriben una sola vez en una configuración con nombre (`configs.clientes`), con `base-config: clientes` en las dos instancias. No se usa `configs.default`, que se aplicaría también a las instancias de C (`horizons`, `openmeteo`) definidas en otro archivo.
   - `minimum-number-of-calls` no se configura: con una ventana por cantidad de llamadas, Resilience4j lo limita al tamaño de la ventana (10). Lo prueba `ClientesHttpConfigTest` en el borde (9 fallas no lo abren; 5 de 10 sí).

4. **Reintento del 409 `MODIFICACION_CONCURRENTE`** (pendiente de la decisión 0003, punto 7). En `registrarHoras` y `reportarDanio`, si ms-equipamiento responde 409 con `codigo: MODIFICACION_CONCURRENTE` en el ProblemDetail, `EquipamientoHttp` lanza `ModificacionConcurrenteException`, que **no** hereda de `HttpClientErrorException`. Como no está en el `ignore-exceptions` del reintento, Resilience4j la reintenta con los valores de A.7; tampoco cuenta para abrir el circuito. Cualquier otro 409 sigue siendo un 4xx y no se reintenta. No cambia ningún contrato.

5. **Qué lanza `EquipamientoClient` después de los reintentos.**

   | Lo que pasó | Excepción | HTTP en el manejador de commons |
   |---|---|---|
   | 404 en una ruta con equipo (`/internal/equipos/{id}`, `/horas`, `/danios`) | `RecursoNoEncontradoException` `EQUIPO_NO_ENCONTRADO` (A.4) | 404 |
   | Timeout, conexión rechazada, 5xx, circuito abierto, falla al pedir el token de servicio | `ServicioNoDisponibleException` (A.6) | 503 `SERVICIO_NO_DISPONIBLE` |
   | 409 `MODIFICACION_CONCURRENTE` en los cuatro intentos | `ServicioNoDisponibleException` | 503: para quien cierra es lo mismo que una caída (la reserva queda como estaba y el cierre se puede reintentar, dominio §8) |
   | Otro 4xx (400, 401, 403, otro 409) | La `HttpClientErrorException` original, sin traducir | 500 `ERROR_INTERNO`: es un error nuestro (un cuerpo mal armado, un token sin SERVICIO), y un 503 diría "probá más tarde" cuando reintentar no lo arregla |

   `SociosClient` (A) puede seguir el mismo criterio; el 404 de ms-socios lo resuelve A (decisión 0005, punto 6).

6. **Las anotaciones van en un bean aparte.** `@Retry` y `@CircuitBreaker` están en `EquipamientoHttp`, que hace solo las llamadas; `EquipamientoClientImpl` implementa la interfaz y traduce. Las anotaciones funcionan con un proxy de Spring, y una llamada dentro de la misma clase no pasa por él.

7. **El fake se mantiene hasta la Fase 3.** `FakeEquipamientoClient` (`@Profile("fake")`) no se borra en este MR, aunque la decisión 0005 dice que se borra en el MR en que se integra la real: así D y A siguen trabajando con el perfil `fake` sin levantar ms-equipamiento. Nunca hay dos beans, porque la real lleva `@Profile("!fake")`. Se borra, con `FakeEquipamientoClientTest`, en la integración de la Fase 3; en ese MR D quita la línea de `PerfilFakeTest` que lo usa.

8. **Cambio en `ArranqueTest` (de D), autorizado por B y revisado por D en el MR.** `sinPerfilFakeNoHayNingunFake` exigía que, sin el perfil `fake`, no hubiera ningún `EquipamientoClient`. Con el cliente real eso ya no es cierto. Se cambia **una sola línea**: ahora exige que haya exactamente uno y que sea `EquipamientoClientImpl` (con el nombre completo de la clase, para no agregar un import). El test sigue probando lo que su nombre dice: sin el perfil, no hay ningún fake.

9. **El pedido del token de `club-servicio` también tiene los timeouts de 3 s** (parte de los timeouts del plan 2.1, fila "Cliente HTTP"). Spring Security 6.5 pide el token con su propio cliente (`DefaultClientCredentialsTokenResponseClient`, con un `RestTemplate` sin timeouts), que no usa la fábrica de los `RestClient`. Un Keycloak que acepta la conexión pero no contesta dejaría la llamada esperando para siempre, sin llegar nunca al reintento ni al 503. `ClientesHttpConfig` configura el proveedor de client credentials con un `RestClientClientCredentialsTokenResponseClient` cuyo `RestClient` usa la misma fábrica de 3 s de conexión y 3 s de lectura que las llamadas (con los mismos conversores y el mismo manejador de errores que arma Spring Security por defecto). Si el token no llega a tiempo, el intento falla con `OAuth2AuthorizationException`, que Resilience4j reintenta y el cliente traduce a 503 (punto 5). Lo prueba `TimeoutTest` contra un Keycloak de prueba: si no contesta, falla a los 3 s; si contesta, el token se lee igual que antes. No cambia ningún contrato. ms-equipamiento hace lo mismo (decisión 0003, punto 9).

## Alternativas

- **Una marca explícita por llamada** (un atributo del pedido que diga "servicio") o **dos `RestClient` por servicio** (punto 2): no dependen del método HTTP, pero A tendría que acordarse de marcar cada acción o de elegir el cliente correcto, y un olvido manda el token de la persona a un endpoint que exige SERVICIO.
- **Dejar que los 4xx cuenten en el circuito** (punto 3): es el valor por defecto de Resilience4j, pero un error de la persona (un equipo que no existe) cortaría el servicio para todas.
- **Sacar `HttpClientErrorException` del reintento** para reintentar el 409 (punto 4): también reintentaría los 404 y los 400, que van a dar lo mismo.
- **Devolver 409 cuando la concurrencia se agota** (punto 5): le diría a la persona que su pedido choca con algo suyo, y no es así.
- **Traducir los otros 4xx a 503** (punto 5): escondería un error de programación detrás de un "probá más tarde".
- **`fallbackMethod`** en una sola clase (punto 6): el método se busca por nombre y firma en tiempo de ejecución, y harían falta cuatro.
- **Dejar el pedido del token con el cliente por defecto de Spring Security** (punto 9): es menos código, pero es la única salida de red del servicio sin límite de tiempo.
- **Borrar el fake ahora** (punto 7): deja sin `EquipamientoClient` el perfil `fake` hasta que estén todas las piezas reales, y obliga a D a cambiar también `PerfilFakeTest`.

## Consecuencias

- **A:** su `SociosClient` real inyecta `RestClient clienteSocios`, lleva `@Retry(name = "socios")` y `@CircuitBreaker(name = "socios")` (conviene separarlo en dos beans, como `EquipamientoHttp` + `EquipamientoClientImpl`) y no maneja tokens: la elegibilidad es `GET` (token de la persona o de servicio) y la inasistencia es `POST` (siempre de servicio). No toca `ClientesHttpConfig` ni `clientes.yml`. Si su cliente real hace fallar `ArranqueTest.sinPerfilFakeNoHayNingunFake`, le pide a D el mismo cambio de una línea.
- **D:** revisa el cambio de `ArranqueTest` en el MR. `obtenerEquipo` lanza las mismas excepciones que el fake, así que su código no cambia. En la Fase 3 quita de `PerfilFakeTest` la línea que usa `FakeEquipamientoClient`.
- **Todas:** un endpoint interno de consulta va por `GET` (punto 2).
- **Peor caso de espera antes del 503** (con el punto 9, toda salida de red tiene tope): con el token de servicio guardado, 4 intentos × (3 s de conexión + 3 s de lectura) + 0,5 + 1 + 2 s de esperas = **27,5 s**; si además el token se pide en el primer intento y llega justo antes de los 6 s, 6 + 27,5 = **33,5 s** (después queda guardado). Con ms-equipamiento o Keycloak colgados (aceptan la conexión y no contestan), 4 × 3 + 3,5 = 15,5 s; con el contenedor detenido, unos 3,5 s. **Corregido el 15/11/2026 ([documento 13 de B](../integrantes/b/13-proceso-d.md), parte 1):** 3,5 s es solo la suma de las esperas entre intentos, no el tiempo total. Con el contenedor detenido cada intento también tarda en fallar, y en el demo, con ms-socios detenido, el 503 tardó entre 7 y 13 s (7,5 s en el [documento 09 de B](../integrantes/b/09-servicios-caidos.md), sección 13.3; 9,5 y 12,2 s en el [documento 14 de D](../integrantes/d/14-verificacion-hito-3.md), sección 4.3). Bajarlo es cambiar A.7. La cuenta completa está en el documento 05, sección 17.
