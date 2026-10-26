# 0003 · ms-equipamiento: lo que el plan no define

Propone: B · Fecha: 25/10/2026 · Estado: propuesta (se acepta con el MR de ms-equipamiento)

## Contexto

El dominio v4 y el plan v2 (A.3, A.5, A.7 y C.8) definen los estados del equipo, R5–R7, las rutas y los JSON de los endpoints internos. Quedan sin definir algunos detalles que la implementación necesita, y hay una diferencia entre el dominio y el contrato en un campo del equipo.

## Decisión

1. **`apertura` queda fuera.** El dominio (sección 4) la nombra entre los datos del equipo, pero no está en el `EquipoDTO` del Anexo A.3, que es el contrato, y ninguna regla (R1–R20) la usa. No se guarda ni se expone. Agregarla después es un cambio de contrato (MR con A, B y D de revisoras).
2. **El aviso a ms-observaciones lo entrega solo la tarea programada.** El cambio de estado y el `EventoPendiente` se guardan en la misma transacción; el pedido que los provocó no llama a ms-observaciones. La tarea (`eventos.reintento.cron`, cada minuto, A.7) manda los pendientes en orden de `id` y marca entregado solo con 2xx. Motivo: si el aviso se mandara dentro del pedido, el `POST /internal/equipos/{id}/danios` de un cierre esperaría toda la reasignación y podría superar el timeout de 3 s del cliente de ms-observaciones. El aviso llega en menos de un minuto.
3. **Entidad `RegistroHoras`** (`equipoId`, `reservaId` único, `horas`, `registradoEn`), que no figura en el dominio. Hace que `POST /internal/equipos/{id}/horas` sea idempotente por `reservaId` (A.3): la segunda vez con la misma reserva responde 200 con el estado actual y no suma.
4. **R6 en los cambios que no son por horas:**
   - Un `PUT` que baja `horasMantenimiento` hasta `horasUso` o menos, con el equipo OPERATIVO, lo pasa a EN_MANTENIMIENTO **y genera el evento pendiente** (`MANTENIMIENTO`), porque deja de estar operativo (C.8).
   - Reparar un equipo FUERA_DE_SERVICIO que ya tiene `horasUso >= horasMantenimiento` lo pasa a EN_MANTENIMIENTO, no a OPERATIVO, y **no genera evento**: ya no estaba operativo.
   - Las horas registradas en un equipo no operativo se suman y no cambian el estado ni generan evento.
5. **Nombres que define la dueña:**
   - Clave `clientes.observaciones.url` (no está en A.7), con valor `http://ms-observaciones:8083`.
   - Cuerpo de `POST` y `PUT /api/equipos`: `nombre`, `tipo`, `aptitud`, `habilitacionRequerida`, `umbralVientoKmh`, `horasMantenimiento`. `estado` y `horasUso` no se editan: cambian por mantenimiento, reparación, horas y daños.
   - Respuesta de `GET /api/equipos/{id}/danios`: lista de `{ id, equipoId, reservaId, reportadoPor, descripcion, fecha }`; `reservaId` es `null` si lo reportó un instructor fuera de una sesión.
   - Respuesta de `GET /api/equipos/ping`: `{ servicio, usuario }`, con `usuario` = `sub` del token.
6. **Conversor de roles temporal.** Mientras `club-commons/seguridad/` (A) no exista, ms-equipamiento usa `config/RolesRealmConverter`, propio, que lee `realm_access.roles` y los convierte en `ROLE_*`. Se borra cuando A publique el suyo; no se modifica el paquete de A. Hasta entonces, el 401 y el 403 que corta el filtro salen sin ProblemDetail.
7. **Bloqueo optimista en `Equipo`** (`@Version`). Si dos pedidos cambian el mismo equipo a la vez (por ejemplo, dos cierres que suman horas), el segundo no pisa al primero: falla. ms-equipamiento traduce ese fallo (`OptimisticLockingFailureException`) a **409 con `ConflictoException` de commons**, en su propio advice (`config/ConcurrenciaAdvice`), no en commons. Código: **`MODIFICACION_CONCURRENTE`** (decidido; se suma a los 409 de A.4). Reintentar es seguro: horas y daños son idempotentes por `reservaId`, y el reintento vuelve a leer el equipo.
   - **El mismo pedido dos veces a la vez** (por ejemplo, un reintento de Resilience4j que sale mientras el primero sigue en curso): los dos ven que la `reservaId` no está registrada y los dos insertan. Hibernate hace los `INSERT` antes que los `UPDATE`, así que falla la restricción única de `reserva_id` y no la versión. `ConcurrenciaAdvice` la traduce al mismo 409 `MODIFICACION_CONCURRENTE`, reconociéndola por el SQLState estándar `23505` (en Hibernate 6.6 el dialecto de PostgreSQL no completa `ConstraintKind`). Cualquier otra violación de integridad no es concurrencia: 500 `ERROR_INTERNO`.
   - **A hacer en la tarea de `EquipamientoClient` (B, ms-observaciones):** con A.7 tal como está, Resilience4j no reintenta este 409 (`ignore-exceptions` con los 4xx). El cliente traduce un 409 con `codigo` `MODIFICACION_CONCURRENTE` a una excepción propia que **no** está en `ignore-exceptions`, así se reintenta sola con la configuración de A.7 (4 intentos, 500 ms con espera creciente). Los demás 4xx siguen sin reintentarse. No cambia ningún contrato.
   - **Resuelto** con los clientes HTTP de ms-observaciones (decisión 0006, punto 4; documento `docs/integrantes/b/05-obs-clientes-http.md`): `ModificacionConcurrenteException`, reintentada con los valores de A.7 y sin contar para el circuito; si se agotan los 4 intentos, 503.
8. **`ObservacionesClient` no usa Resilience4j** (desvío del plan 2.1, fila "Cliente HTTP", que pide `@Retry` y `@CircuitBreaker` en los clientes). Mantiene lo demás de esa fila: `RestClient` con timeouts de conexión y lectura de 3 s. Motivos:
   - **El reintento ya existe y es más fuerte.** El evento queda guardado y `ReintentoEventosTarea` lo vuelve a mandar cada minuto, sin límite, también después de un reinicio de ms-equipamiento. Un `@Retry` dentro de cada vuelta solo agregaría intentos seguidos en unos segundos, cuando ms-observaciones probablemente sigue caído.
   - **El circuit breaker no protege nada acá.** Sirve para que un pedido de una usuaria no espere a un servicio que se sabe caído. Esta llamada la hace solo la tarea programada, un evento por vez y una vuelta por minuto: no hay nadie esperando la respuesta.
   - **A.7 no define una instancia para este cliente.** Define `socios`, `equipamiento`, `horizons` y `openmeteo`; crear una nueva sería agregar parámetros que el plan no tiene.
   - Si ms-observaciones está caído, cada evento pendiente tarda en fallar como máximo los timeouts (3 s para conectar más 3 s para leer; con el contenedor detenido, la conexión se rechaza enseguida), y la vuelta siguiente vuelve a intentar. Si además hay que pedir el token, se suman como máximo otros 6 s (punto 9).
9. **El pedido del token de `club-servicio` también tiene los timeouts de 3 s** (parte de los timeouts del plan 2.1, fila "Cliente HTTP"). Spring Security 6.5 pide el token con su propio cliente (`DefaultClientCredentialsTokenResponseClient`, con un `RestTemplate` sin timeouts), que no usa la fábrica del `RestClient`. Un Keycloak que acepta la conexión pero no contesta dejaría la tarea de eventos esperando para siempre, y con ella el hilo de las tareas programadas. `ClienteObservacionesConfig` configura el proveedor de client credentials con un `RestClientClientCredentialsTokenResponseClient` cuyo `RestClient` usa la misma fábrica de 3 s de conexión y 3 s de lectura (con los mismos conversores y el mismo manejador de errores que arma Spring Security por defecto). Peor caso de una vuelta por evento: hasta 6 s para el token, solo cuando no está guardado, más 6 s para el aviso. Lo prueba `PedidoDeTokenTest` contra un Keycloak de prueba: si no contesta, falla a los 3 s; si contesta, el token se lee igual que antes. No cambia ningún contrato. ms-observaciones hace lo mismo (decisión 0006, punto 9).

## Alternativas

- Incluir `apertura` en el DTO: cambia un contrato que consumen otras tres integrantes, sin una regla que lo justifique.
- Intentar el aviso enseguida después del commit: más rápido, pero ata la respuesta del cierre a la reasignación completa (punto 2).
- No guardar las horas por reserva: un reintento de Resilience4j las sumaría dos veces.
- No aplicar R6 en el `PUT` ni en la reparación: quedaría OPERATIVO un equipo con las horas de mantenimiento cumplidas.
- Escribir el conversor en `club-commons/seguridad/`: es el paquete de A.
- `@Retry` y `@CircuitBreaker` en `ObservacionesClient`, como dice el plan 2.1: duplican el reintento de la tarea y protegen una espera que no tiene nadie del otro lado (punto 8).
- Dejar el pedido del token con el cliente por defecto de Spring Security (punto 9): es una línea menos, pero es la única salida de red del servicio sin límite de tiempo.

## Consecuencias

- B (ms-observaciones, reasignación) tiene que tolerar recibir el aviso hasta un minuto después del daño; el E2E del hito 2 lo espera.
- Cuando A publique `seguridad/`, ms-equipamiento cambia una línea de `SeguridadConfig` y borra `RolesRealmConverter`.
