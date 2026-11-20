# Proceso C · Cierre de sesión y equipo que sale de servicio

Escribe: Valentina Bolaño (D) · Revisa: Milagros Cerutti (B) (plan 7.4) · Código de `develop` al 15/11/2026 (3226d39) · Cómo se escribió: `docs/integrantes/d/11-proceso-c.md`

Actualizado con la decisión 0029 (evento atrasado), el INFO del cierre automático y los seis pasos de la reevaluación (MR !79): qué cambió y por qué, en [`docs/integrantes/d/16-pendientes-documentacion.md`](../integrantes/d/16-pendientes-documentacion.md). Después, con el 503 del Gateway cuando ms-observaciones está caído (C, MR !99), en la tabla "Qué pasa si cae cada servicio": en [`docs/integrantes/d/21-readme-entrega.md`](../integrantes/d/21-readme-entrega.md).

Recorrido de punta a punta del proceso C del dominio (§6, pasos 1 a 6), con el cierre automático del proceso B, paso 6. Cada paso nombra la clase y el método que lo hacen, para seguirlo con el código abierto.

## Piezas

Rutas: `ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/…`, y lo mismo con `equipamiento` y `socios`.

| Pieza | Servicio y paquete | Dueña | Qué hace en el proceso C | Flujo |
|---|---|---|---|---|
| [`CierreController`](../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/cierre/CierreController.java) | ms-observaciones, `cierre/` | B | `POST /api/reservas/{id}/cierre`: cuerpo, rol y `esInstructor` | 1 |
| [`CierreSesionService`](../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/cierre/CierreSesionService.java) | ms-observaciones, `cierre/` | B | Cierre manual: controles, llamadas remotas y guardado | 1 |
| [`CierreServiceImpl`](../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/cierre/CierreServiceImpl.java) | ms-observaciones, `cierre/` | B | Cierre automático (`CierreService`, Anexo A.6) | 3 |
| [`EventoEquipoController`](../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/reasignacion/EventoEquipoController.java) | ms-observaciones, `reasignacion/` | B | `POST /internal/eventos/equipos-no-operativos` | 2 |
| [`ReasignacionServiceImpl`](../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/reasignacion/ReasignacionServiceImpl.java) | ms-observaciones, `reasignacion/` | B | Decide y aplica la reasignación de cada reserva; si el equipo sigue sin estar operativo, llama a `quitarEquipo` | 2 |
| [`SelectorEquivalente`](../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/reasignacion/SelectorEquivalente.java) | ms-observaciones, `reasignacion/` | B | Elige el equivalente (Anexo C.4) | 2 |
| [`EquipamientoClientImpl`](../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/cliente/equipamiento/EquipamientoClientImpl.java) y `EquipamientoHttp` | ms-observaciones, `cliente/equipamiento/` | B | Llamadas a ms-equipamiento, con reintentos y circuit breaker | 1, 2 |
| [`SociosClientImpl`](../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/cliente/socios/SociosClientImpl.java) y `SociosHttp` | ms-observaciones, `cliente/socios/` | A | Llamadas a ms-socios, con reintentos y circuit breaker | 1, 2 |
| [`TokenInterceptor`](../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/config/TokenInterceptor.java) y `ClientesHttpConfig` | ms-observaciones, `config/` | B | Eligen el token de cada llamada; timeouts de 3 s | 1, 2, 3 |
| [`Reserva`](../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/reserva/Reserva.java) y los `Estado…` | ms-observaciones, `reserva/` | D | Las transiciones del State (`finalizar`, `pasarAReacomodo`, `reasignar`, `cancelar`, `finalizarAutomaticamente`) | 1, 2, 3 |
| `ReservaConsultas` y `ReservaComandos` | ms-observaciones, `reserva/` | D | Leer y guardar reservas desde los paquetes de B (Anexo A.6) | 1, 2, 3 |
| `AvisoService` | ms-observaciones, `aviso/` | D | El aviso al socio (y la línea "Aviso al socio …" en el log) | 2 |
| [`ReevaluacionService`](../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/reevaluacion/ReevaluacionService.java) | ms-observaciones, `reevaluacion/` | D | Tarea horaria: segunda entrada de la reasignación y llamada al cierre automático | 2, 3 |
| [`NochePublicaServiceImpl`](../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/noche/NochePublicaServiceImpl.java) y `NocheConsultas` | ms-observaciones, `noche/` | A | `quitarEquipo` (R20); si un equivalente está en una noche (R17) | 2 |
| [`EquipoService`](../../ms-equipamiento/src/main/java/ar/edu/utn/frc/club/equipamiento/equipo/EquipoService.java) y `Equipo` | ms-equipamiento, `equipo/` | B | Horas de uso (R6), idempotentes por reserva | 1 |
| [`DanioService`](../../ms-equipamiento/src/main/java/ar/edu/utn/frc/club/equipamiento/danio/DanioService.java) | ms-equipamiento, `danio/` | B | Daño (R7), idempotente por reserva | 1 |
| [`EventoService`](../../ms-equipamiento/src/main/java/ar/edu/utn/frc/club/equipamiento/evento/EventoService.java), [`ReintentoEventosTarea`](../../ms-equipamiento/src/main/java/ar/edu/utn/frc/club/equipamiento/evento/ReintentoEventosTarea.java) y `ObservacionesClient` | ms-equipamiento, `evento/` | B | Evento pendiente en la misma transacción y su entrega cada minuto | 1, 2 |
| [`InasistenciaService`](../../ms-socios/src/main/java/ar/edu/utn/frc/club/socios/inasistencia/InasistenciaService.java) | ms-socios, `inasistencia/` | A | Inasistencia y suspensión (R4), idempotente por reserva | 1 |
| Gateway (`api-gateway`) | — | C | Valida el JWT y enruta `/api/**`. No tiene ruta para `/internal/**` | 1 |

## Flujo 1 · Cierre manual

Dominio: proceso C, pasos 1 a 4; R4, R6, R7 y R15. Plan: Anexo A.5 y C.3. Decisión 0015.

**Quién lo dispara:** el socio dueño de la reserva o un instructor, desde el inicio del turno hasta 24 h después del fin. Manda `POST /api/reservas/{id}/cierre` con `{ "asistio": true, "horasUso": 1.5, "danio": { "descripcion": "…" } }`. `danio` es opcional, y `horasUso` se ignora si `asistio` es `false`.

### 1.1 Gateway y seguridad

1. **Gateway.** La ruta `reservas` (`Path=/api/reservas/**`) lo manda a ms-observaciones. Antes, el Gateway valida el JWT: firma, emisor y vencimiento (`anyExchange().authenticated()`). La ruta no tiene filtros, así que el encabezado `Authorization` llega a ms-observaciones tal cual: viaja **el token de la persona**.
2. **ms-observaciones vuelve a validar el JWT** (`SeguridadConfig`, `anyRequest().authenticated()`). Sin token, 401 `NO_AUTENTICADO`.

### 1.2 `CierreController.cerrar`

1. **Cuerpo (`@Valid CierrePedido`):** `asistio` es obligatorio. Es `Boolean` y no `boolean`, para que un cuerpo sin el campo no se lea como `false`. Si asistió, `horasUso` tiene que ser mayor que 0 (`isHorasUsoValidas`, un `@AssertTrue` porque depende de dos campos). Si viene `danio`, `descripcion` tiene que tener texto y como máximo 1000 caracteres, el mismo límite de ms-equipamiento. Si falla, 400 `VALIDACION`.
2. **Rol:** `@PreAuthorize("hasAnyRole('SOCIO', 'INSTRUCTOR')")`. COMISION recibe 403.
   - El cuerpo se controla antes que el rol porque Spring valida `@Valid` al armar los argumentos del método, y `@PreAuthorize` actúa recién al invocarlo (0015, punto 5). No se filtra ningún dato: todavía no se leyó la reserva.
3. **Qué le pasa al servicio:** el `sub` del JWT y `esInstructor`, calculado con las autoridades del token. Así `CierreSesionService` no depende de Spring Security. Con SOCIO e INSTRUCTOR a la vez, cierra como instructor (0015, punto 12).

### 1.3 `CierreSesionService.cerrar`: controles en orden

El primero que falla define la respuesta (0015, punto 5):

| # | Control | Dónde | Si falla |
|---|---|---|---|
| 1 | La reserva existe | `ReservaConsultas.buscarPorId` | 404 `RESERVA_NO_ENCONTRADA` |
| 2 | Sin INSTRUCTOR, el `sub` es el dueño | `cerrar` | 403 `PROHIBIDO` |
| 3 | `asistio: false` solo con INSTRUCTOR (C.3) | `cerrar` | 403 `PROHIBIDO` |
| 4 | Si asistió, `horasUso` no supera la duración del turno, inclusive | `controlarTopeDeHoras` | 400 `VALIDACION` sobre `horasUso` |
| 5 | El estado permite cerrar | `Reserva.finalizar` (State) | 409 `TRANSICION_INVALIDA` |
| 6 | Ventana de R15: `inicio <= ahora <= fin + 24 h`, con el `Clock` | `controlarVentana` | 422 `R15_FUERA_DE_PLAZO` |

- **El tope de horas** usa `duracion().toSeconds() / 3600.0` y no `toHours()`: un turno de 1 h 30 min dura 1,5 h, no 1 h. Responde con `HorasUsoInvalidasException` (del paquete `cierre/`), y el `@ExceptionHandler` de `CierreController` la convierte en el 400 con `errores`, el mismo formato de commons, sin publicar otra versión del JAR.
- **El State:** `finalizar` le pide la transición al estado actual. Solo `EstadoConfirmada` y `EstadoCondicional` responden FINALIZADA. REACOMODO_PENDIENTE, CANCELADA y FINALIZADA heredan el `default` de `EstadoReservaState`, que lanza el 409 **sin cambiar nada**. Si pasa, la reserva queda FINALIZADA solo en memoria, con `asistio` y `horasUso`. Con `asistio: false`, `finalizar` deja `horasUso` en `null`, aunque `CierreSesionService` le pase `0`.
- **El 409 va antes que la ventana:** una reserva cancelada dice cuál es el problema real, y no que está fuera de plazo.
- **El 24** sale de `reservas.cierre-automatico-horas` (`reservas.yml`), que lee `CierreProperties`. Es el mismo número que usa el cierre automático (flujo 3), así que no hay ningún instante en que se pueda cerrar a mano y a la vez se cierre solo.

### 1.4 Llamadas remotas, en este orden

Recién cuando pasaron todos los controles:

1. **Según la asistencia, una de dos:**
   - **Asistió:** `EquipamientoClient.registrarHoras(equipoId, reservaId, horasUso)` → `POST /internal/equipos/{id}/horas` → `EquipoInternoController` (rol SERVICIO) → `EquipoService.registrarHoras`.
     - **Idempotente:** si la `reservaId` ya está en `RegistroHoras`, devuelve el estado actual sin sumar.
     - **R6:** `Equipo.registrarHoras` suma y, si `horasUso >= horasMantenimiento` y estaba OPERATIVO, lo pasa a EN_MANTENIMIENTO. En ese caso, `EventoService.registrar(equipo, MANTENIMIENTO)` guarda un evento pendiente en la misma transacción. Ese evento es la entrada del **flujo 2**.
   - **No asistió:** `SociosClient.registrarInasistencia(socioId, reservaId, inicio del turno, NO_ASISTIO)` → `POST /internal/socios/{sub}/inasistencias` → `InasistenciaInternoController` (rol SERVICIO) → `InasistenciaService.registrar`.
     - Bloquea al socio (`buscarParaActualizar`), así que dos inasistencias del mismo socio no se cuentan a la vez.
     - **Idempotente:** si la `reservaId` ya tiene inasistencia, responde la guardada (200 y no 201).
     - **R4:** cuenta las del socio en los últimos 90 días (`inasistencias.ventana-dias`) y, si llega a 3 (`inasistencias.limite`), crea una suspensión de 30 días (`suspension.dias`, `socios.yml`).
     - **La fecha es el inicio del turno,** no el momento del cierre: la falta ocurrió ese día.
2. **Si el pedido trae `danio`:** `EquipamientoClient.reportarDanio(equipoId, reservaId, sub de quien cierra, descripcion)` → `POST /internal/equipos/{id}/danios` → `DanioInternoController` (rol SERVICIO) → `DanioService.reportarEnCierre`.
   - **Idempotente:** un solo daño por reserva. La primera vez responde 201 y la repetición, 200 con el mismo daño.
   - **R7:** `Equipo.reportarDanio` lo deja FUERA_DE_SERVICIO y devuelve si estaba OPERATIVO. Solo en ese caso se guarda el evento `DANIO`, en la misma transacción: otra entrada del **flujo 2**.
   - **Un daño con `asistio: false` se acepta:** el instructor puede encontrar el equipo roto aunque el socio no haya venido (0015, punto 7).
   - `reportadoPor` es siempre el `sub` del token, nunca un dato del cuerpo.

**Token:** las tres llamadas son `POST`, así que `TokenInterceptor` usa siempre el token de `club-servicio`, aunque haya una persona en el pedido. Los endpoints internos piden el rol SERVICIO, que la persona no tiene. Detalle en [Qué token viaja en cada llamada](#qué-token-viaja-en-cada-llamada).

**Reintentos:** cada llamada pasa por `EquipamientoHttp` o `SociosHttp`, con `@Retry` y `@CircuitBreaker` (`clientes.yml`): hasta 4 intentos, con esperas de 0,5, 1 y 2 s, y timeouts de 3 s (`ClientesHttpConfig`). Lo que queda sin respuesta se traduce a 503 `SERVICIO_NO_DISPONIBLE` en `EquipamientoClientImpl` y `SociosClientImpl`. Un 404 se traduce a `EQUIPO_NO_ENCONTRADO` o `SOCIO_NO_ENCONTRADO`, sin reintentar. El 409 `MODIFICACION_CONCURRENTE` de ms-equipamiento (otro pedido cambió el equipo a la vez) sí se reintenta.

### 1.5 Guardar y responder

1. `ReservaComandos.guardar(reserva)` → `ReservaRepository.save`. Es **lo último**.
2. Responde 200 con `ReservaDTO`. **No se avisa al socio:** el proceso C, paso 1, no lo pide, y la reserva conserva su último aviso.

**Por qué en este orden y sin `@Transactional`** (C.3; 0015, punto 6):
- Si una llamada remota falla, la excepción sale antes de `guardar`. La reserva FINALIZADA solo existía en memoria: con `open-in-view: false` y sin transacción abierta, JPA no la sigue, y en la base no cambió nada. Quien cierra recibe el error y puede reintentar.
- No se retiene una conexión a la base mientras se espera a otro servicio. Cuánto se puede esperar depende de cómo falle. Con el contenedor detenido, las esperas entre los cuatro intentos suman 3,5 s por llamada, pero lo medido es más: con ms-socios detenido, el 503 al crear una reserva por el Gateway, con el demo, tardó 7,5 s, 9,5 s y 12,23 s ([documento 14, sección 11](../integrantes/d/14-verificacion-hito-3.md#11-manejo-de-errores)). El máximo teórico, con conexiones que tardan casi 3 s y un token que hay que pedir, es de 33,5 s por llamada (documento 05 de B, sección 17, que hace la cuenta caso por caso).
- **Reintentar es seguro** porque las tres llamadas son idempotentes por `reservaId`: las horas no se suman dos veces, ni la inasistencia ni el daño se registran dos veces.

**Lo que este orden no resuelve:** no hay transacción distribuida.
- **Si `guardar` falla después de las llamadas** (por ejemplo, se cae la base en ese instante), las horas, la inasistencia o el daño ya quedaron registrados y la reserva sigue sin cerrar, hasta que alguien reintenta.
- **Si otro pedido guardó la reserva mientras se esperaban las llamadas** (por ejemplo, el cierre automático), `@Version` rechaza este guardado (decisión 0020). `ConcurrenciaAdvice` responde 409 `MODIFICACION_CONCURRENTE`.
- **Si se reintenta con datos distintos,** ms-equipamiento conserva las primeras horas, y la reserva guarda las segundas (0015, Consecuencias).

```mermaid
sequenceDiagram
    autonumber
    actor P as Socio o instructor
    participant G as Gateway
    participant C as CierreController
    participant S as CierreSesionService
    participant R as Reserva (State)
    participant E as ms-equipamiento
    participant SO as ms-socios
    participant RC as ReservaComandos

    P->>G: POST /api/reservas/42/cierre + JWT de la persona
    G->>C: valida el JWT y reenvía el mismo encabezado
    C->>C: @Valid (400) y @PreAuthorize SOCIO o INSTRUCTOR (403)
    C->>S: cerrar(42, sub, esInstructor, pedido)
    S->>S: buscarPorId (404), dueño (403), asistio false (403), tope de horas (400)
    S->>R: finalizar(asistio, horasUso)
    R-->>S: FINALIZADA en memoria, o 409 sin cambiar nada
    S->>S: ventana de R15 con el Clock (422)
    alt asistió
        S->>E: POST /internal/equipos/{id}/horas + token de club-servicio
        Note over E: idempotente por reservaId. R6 puede pasarlo a EN_MANTENIMIENTO y guardar un evento
    else no asistió
        S->>SO: POST /internal/socios/{sub}/inasistencias + token de club-servicio
        Note over SO: idempotente por reservaId. R4: 3 en 90 días suspenden 30 días
    end
    opt el pedido trae daño
        S->>E: POST /internal/equipos/{id}/danios + token de club-servicio
        Note over E: R7: FUERA_DE_SERVICIO, y si estaba OPERATIVO, guarda un evento (flujo 2)
    end
    Note over S,SO: si una llamada falla después de los reintentos: 503 o 404, y no se guarda nada
    S->>RC: guardar(reserva)
    Note over RC: control de versión (decisión 0020): si otro pedido la guardó en el medio, 409 MODIFICACION_CONCURRENTE
    S-->>C: ReservaDTO
    C-->>P: 200, sin aviso al socio
```

**Errores de este flujo:**

| Caso | HTTP y `codigo` | ¿Cambió algo? |
|---|---|---|
| Sin token | 401 `NO_AUTENTICADO` | No |
| Cuerpo inválido | 400 `VALIDACION` | No |
| COMISION, reserva ajena, `asistio: false` de un socio | 403 `PROHIBIDO` | No |
| La reserva no existe | 404 `RESERVA_NO_ENCONTRADA` | No |
| Horas mayores que el turno | 400 `VALIDACION`, campo `horasUso` | No |
| REACOMODO_PENDIENTE, CANCELADA o FINALIZADA | 409 `TRANSICION_INVALIDA` | No |
| Fuera de la ventana | 422 `R15_FUERA_DE_PLAZO` | No |
| ms-equipamiento o ms-socios no responden | 503 `SERVICIO_NO_DISPONIBLE` | La reserva no. Si falló el daño después de las horas, las horas quedaron registradas, y el reintento no las suma de nuevo |
| El equipo o el socio no existen en el otro servicio | 404 `EQUIPO_NO_ENCONTRADO` o `SOCIO_NO_ENCONTRADO` | La reserva no |
| Otro pedido guardó la reserva en el medio | 409 `MODIFICACION_CONCURRENTE` | Las llamadas remotas sí; la reserva queda como la dejó el otro pedido |

**Evidencia:** la colección del proceso C de B (documento 08, sección 13), por el Gateway y con tokens reales:
- el cierre normal (recorrido 1: FINALIZADA, horas del Refractor +1);
- la inasistencia (recorrido 2: `asistio` false, `horasUso` null, inasistencia con fecha = inicio del turno);
- el cierre con daño (recorrido 4: el Dobson B FUERA_DE_SERVICIO, y la reserva futura cancelada por el flujo 2);
- R4 (recorrido 7: la tercera inasistencia suspende y la reserva nueva da 422 R1).

El 503 y el 409 por versión están probados solo con tests dentro del servicio (documento 06 de B, sección 13), no con la colección.

## Flujo 2 · Equipo no operativo: evento y reasignación

Dominio: proceso C, pasos 5 y 6; proceso B, paso 1 (red de seguridad); R16, R17 y R20; §8. Plan: Anexo A.3 y C.4. Decisiones 0018, 0027, 0028 y 0029.

**La idea en una frase:** ms-equipamiento no llama a nadie en el momento en que el equipo se rompe. Guarda un evento pendiente junto con el cambio de estado, y una tarea lo entrega después. ms-observaciones reasigna cada reserva futura en su propia transacción y recién entonces responde 202. Si algo falla, el evento se vuelve a mandar, y repetirlo es seguro.

### 2.1 Dónde nace el evento (ms-equipamiento)

Cada vez que un equipo pasa de OPERATIVO a no operativo, `EventoService.registrar(equipo, motivo)` guarda un `EventoPendiente`. Lo hace con `propagation = MANDATORY`: falla si no hay una transacción abierta, así que el evento se confirma o se deshace junto con el cambio de estado. Es el patrón *transactional outbox* (documento 04 de B, 4.6). Lo llaman:

| Origen | Clase y método | Motivo |
|---|---|---|
| Daño en un cierre (flujo 1) | `DanioService.reportarEnCierre` | `DANIO` |
| Daño que reporta un instructor (`POST /api/equipos/{id}/danios`) | `DanioService.reportarPorInstructor` | `DANIO` |
| Horas de un cierre que alcanzan el límite (R6, flujo 1) | `EquipoService.registrarHoras` | `MANTENIMIENTO` |
| Inicio de mantenimiento a mano, o un `PUT` que baja `horasMantenimiento` hasta las horas usadas | `EquipoService` | `MANTENIMIENTO` |

Si el equipo ya no estaba OPERATIVO (por ejemplo, un daño sobre uno en mantenimiento), no se guarda evento: ya se avisó cuando dejó de estarlo (C.8).

### 2.2 La entrega: `ReintentoEventosTarea.entregarPendientes`

- **Cuándo:** `@Scheduled(cron = "${eventos.reintento.cron}")`, `0 */1 * * * *`: en el segundo 0 de cada minuto. Es el único que entrega: el pedido que rompió el equipo no espera a ms-observaciones (decisión 0003, punto 2).
- **Qué:** recorre `findByEntregadoFalseOrderByIdAsc` y, por cada evento, `ObservacionesClient.avisar` → `POST /internal/eventos/equipos-no-operativos` con el JSON del Anexo A.3 (`eventoId`, `equipoId`, `estadoNuevo`, `motivo`, `ocurridoEn`).
- **Token:** el de `club-servicio`, con client credentials. `ClienteObservacionesConfig` arma un `RestClient` con `OAuth2ClientHttpRequestInterceptor` y un `AuthorizedClientServiceOAuth2AuthorizedClientManager`, que funciona fuera de un pedido HTTP y reutiliza el token hasta que vence.
- **Espera:** 3 s de conexión y 3 s de lectura (`ClienteObservacionesConfig.TIMEOUT`). Sin Resilience4j: el reintento es la tarea misma.
- **Resultado:**
  - con un 2xx, `marcarEntregado` y el log `Evento … entregado: equipo N … intento K`;
  - con cualquier otra cosa (4xx, 5xx, timeout, conexión rechazada, sin token), `registrarFallo` suma un intento, guarda `ultimoError` y escribe `Evento … sigue pendiente (intento K): …`. Sigue con el siguiente: uno que falla no frena a los demás.
- **Sin `@Transactional` y sin límite de intentos:** cada evento se guarda con `save` después de su llamada, y uno pendiente se reintenta cada minuto para siempre (dominio §8).

### 2.3 Las dos entradas a la reasignación (ms-observaciones)

Las dos llegan al mismo método, `ReasignacionServiceImpl.procesarEquipoNoOperativo(equipoId)`:

| Entrada | Quién | Hilo | Cuándo |
|---|---|---|---|
| El evento | `EventoEquipoController.equipoNoOperativo`, llamado por `ReintentoEventosTarea` | `http-nio-8083-exec-*` | Hasta un minuto después del cambio |
| La red de seguridad | `ReevaluacionService.revisarEquipos`, dentro de la pasada de la reevaluación (proceso B, paso 1) | `scheduling-1` | `reevaluacion.cron`: cada hora; cada minuto en el perfil `demo` |

- **El evento:** el endpoint no pasa por el Gateway, que no enruta `/internal/**`, pero igual exige un JWT válido. Primero valida el cuerpo: los cinco campos de A.3 son `@NotNull`, y si falta uno responde 400. Después controla el rol con `@PreAuthorize("hasRole('SERVICIO')")`: otro rol recibe 403. Usa solo `equipoId`: no guarda `eventoId` y no confía en `estadoNuevo`, porque el evento puede llegar tarde y el estado se vuelve a preguntar (0018, puntos 7 y 10). Responde **202 recién después de procesar** (`@ResponseStatus(ACCEPTED)`). Si sale una excepción, responde commons:
  - 503 `SERVICIO_NO_DISPONIBLE` si ms-equipamiento no respondió a la consulta del equipo antes de R20 (0029, punto 1);
  - 404 `EQUIPO_NO_ENCONTRADO` si esa consulta dio 404;
  - 500 con cualquier otra, por ejemplo la `IllegalStateException` de una reserva o de una noche que fallaron.
- **La reevaluación:** `revisarEquipos` es el segundo de los seis pasos de la pasada (3.1). Toma los equipos con reservas futuras CONFIRMADA o CONDICIONAL (`equiposConReservasFuturas`) y le pregunta a ms-equipamiento por cada uno. Si no está OPERATIVO, llama a `procesarEquipoNoOperativo`. Las dos fallas escriben WARN distintos, y la pasada sigue con el próximo equipo (documentos D 12 y 15):
  - si ms-equipamiento no responde, no se reasigna nada: `No se pudo revisar el equipo N: sus reservas quedan como estaban en esta reevaluación`;
  - si `procesarEquipoNoOperativo` lanza: `No se terminó de procesar el equipo N: lo que ya se guardó queda así, y sus reservas activas y sus noches se vuelven a revisar en las pasadas siguientes`. Puede lanzar por tres causas: falló una reserva, falló la consulta del equipo antes de R20 (0029), o falló `quitarEquipo` en una noche. El texto es cierto en las tres, y la causa queda en el stack trace ([ReevaluacionService.java:214-221](../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/reevaluacion/ReevaluacionService.java#L214-L221)).

  Las que ya están en REACOMODO_PENDIENTE se retoman de a una con `reintentar` (2.8).

### 2.4 `procesarEquipoNoOperativo`: reserva por reserva

1. `ReservaConsultas.futurasActivasDeEquipo(equipoId)`: las del equipo con `inicio > ahora` en CONFIRMADA, CONDICIONAL **o REACOMODO_PENDIENTE**, por inicio e id.
2. Por cada una, `procesar(reserva)`, que hace dos partes.

**`decidir`, sin transacción.** Solo consulta:
- `EquipamientoClient.obtenerEquipo(equipo de la reserva)`. Si volvió a estar OPERATIVO y la reserva no está pendiente, la decisión es **`NO_TOCAR`**: un evento atrasado no manda un aviso falso (0018, punto 7).
- Si no, `SelectorEquivalente.elegir(reserva, tipo del original)`, que devuelve un equipo o un `Optional` vacío:
  - con un equipo, **`REASIGNAR`**;
  - con el `Optional` vacío, **`CANCELAR`**: se verificaron todos los candidatos y ninguno sirve.
- **Cualquier excepción**, de cualquier consulta (ms-equipamiento, ms-socios, el catálogo, las noches, la base), es **`DEJAR_PENDIENTE`**, con el WARN `La reserva N queda en REACOMODO_PENDIENTE: no se pudo verificar un equivalente`. Es el dominio §8: nunca se reasigna sin verificar ni se cancela por falta de datos.

**`aplicar`, en una transacción por reserva** (`TransactionTemplate`; `@Transactional` en un método de la misma clase no pasaría por el proxy):
1. Relee la reserva con `buscarPorId` y la compara con la leída al principio (`sigueIgual`: estado, equipo, franja y que siga siendo futura). Si cambió mientras se consultaba (el socio la canceló o la modificó, otra corrida la reasignó, o empezó el turno), escribe `La reserva N cambió mientras se buscaba un equivalente: queda como está` y no la toca.
2. Si no está en REACOMODO_PENDIENTE, `reserva.pasarAReacomodo()`. El State guarda el estado anterior en `estadoAnterior`. Una pendiente no se vuelve a pasar (0008, punto 9).
3. Según la decisión:
   - `REASIGNAR`: `reserva.reasignar(id del equivalente)` vuelve al estado anterior (CONFIRMADA o CONDICIONAL) con el equipo nuevo. Aviso: "Tu reserva se reasignó al equipo …".
   - `CANCELAR`: `reserva.cancelar(EQUIPO_NO_DISPONIBLE)`. Aviso: "Tu reserva se canceló sin penalidad: no hay un equipo equivalente disponible".
   - `DEJAR_PENDIENTE`: queda en REACOMODO_PENDIENTE, **sin aviso**. El proceso C no lo pide, y el reintento de cada minuto mandaría uno por vuelta.
4. `ReservaComandos.guardar`, **`entityManager.flush()`** y, recién entonces, `AvisoService.avisarSocio`, que registra el aviso en la entidad y escribe `Aviso al socio … sobre la reserva N: …`. El aviso se guarda en el mismo commit (0027, punto 2; 2.6).

**Al terminar todas las reservas, se vuelve a consultar el equipo y recién entonces se decide R20** (decisión 0029; `sigueNoOperativo`, [ReasignacionServiceImpl.java:85-89](../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/reasignacion/ReasignacionServiceImpl.java#L85-L89) y [100-102](../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/reasignacion/ReasignacionServiceImpl.java#L100-L102)). Es una sola llamada a `EquipamientoClient.obtenerEquipo`, después de las reservas, porque es la lectura más actual, y porque un equipo sin reservas futuras no tiene ninguna otra (0029, punto 3):
- **Sigue sin estar operativo** (FUERA_DE_SERVICIO o EN_MANTENIMIENTO): `NochePublicaService.quitarEquipo(equipoId)` (R20, 2.7).
- **Volvió a estar OPERATIVO** (un evento atrasado): no se llama a `quitarEquipo`, y queda el INFO `El equipo N volvió a estar operativo: no se quita de sus noches`.
- **No se puede saber** (ms-equipamiento no responde, 404, cualquier error): no se llama a `quitarEquipo`, y la excepción sale. Quitar un equipo de una noche no tiene vuelta atrás, así que no se hace sin el dato. Es al revés que en `decidir`, donde la falta de datos deja la reserva en REACOMODO_PENDIENTE, que sí se puede retomar (0029, punto 2).

**Qué responde:**

| Pasó | `procesarEquipoNoOperativo` | El evento recibe |
|---|---|---|
| Todo bien, incluidas reservas que quedaron en REACOMODO_PENDIENTE | Termina sin excepción | 202 |
| Una reserva falló al aplicar (por ejemplo, la base) | WARN `No se pudo procesar la reserva N del equipo M`, sigue con las demás y con la consulta del equipo (y `quitarEquipo` si sigue roto), y al final lanza `IllegalStateException`. Si el equipo volvió, no se quita, pero la excepción sale igual (0029, punto 4) | 500, y ms-equipamiento reintenta |
| Conflicto de versión, y la otra corrida ya resolvió la reserva | INFO, sin falla (2.6) | 202 |
| El equipo volvió a estar operativo (evento atrasado) | INFO `El equipo N volvió a estar operativo: no se quita de sus noches`; no llama a `quitarEquipo` | 202 |
| No se pudo consultar el equipo antes de R20 | Sale la excepción del cliente; no llama a `quitarEquipo`; las reservas ya procesadas quedan guardadas | 503 (o 404 si el equipo no existe), y ms-equipamiento reintenta |
| Falló `quitarEquipo` en alguna noche | Sale su `IllegalStateException`; las reservas ya procesadas quedan guardadas | 500, y ms-equipamiento reintenta |

Una reserva que queda en REACOMODO_PENDIENTE **no** es una falla: el dominio §8 le asigna ese reintento a la reevaluación, y si el evento respondiera 5xx, ms-equipamiento insistiría cada minuto (0018, punto 10).

### 2.5 `SelectorEquivalente.elegir`: la elección de C.4

1. La categoría del objeto (`CatalogoService.buscarObjeto`) se traduce a una aptitud con `AptitudDeCategoria.de`: BRILLANTE → PLANETARIA, CIELO_PROFUNDO → CIELO_PROFUNDO.
2. Los candidatos: `EquipamientoClient.buscarOperativos(tipo del original, aptitud)` → `GET /internal/equipos?tipo=&aptitud=&estado=OPERATIVO`. Vienen **por id** (A.3) e incluyen los de aptitud AMBAS, y también al original si volvió a estar operativo.
3. Por cada candidato, en este orden:
   1. `ReservaConsultas.equipoTieneReservaActiva(candidato, franja, sin contar a esta reserva)`: R17 con reservas;
   2. `NocheConsultas.equipoComprometido(candidato, franja)`: R17 con noches PROGRAMADAS;
   3. recién al final, `SociosClient.consultarElegibilidad(socio, habilitación del candidato)` → `GET /internal/socios/{sub}/elegibilidad`. Solo se mira `habilitado`: un socio suspendido conserva sus reservas (R4).

   Las dos consultas locales van primero, para no llamar a ms-socios por un candidato que igual está ocupado.
4. **Gana el primero que sirve**, que es el de menor id. El viento no se revisa acá: lo hace la reevaluación siguiente con el umbral del equipo nuevo.
5. **No atrapa nada.** Si una consulta falla, la excepción sale y `decidir` la convierte en `DEJAR_PENDIENTE`. No se prueba el candidato siguiente, porque no se sabe si el que falló servía, y elegir otro podría romper "el de menor id" (0018, punto 4).

### 2.6 La concurrencia de la 0027: el evento y la reevaluación sobre la misma reserva

`eventos.reintento.cron` (`0 */1 * * * *`) arranca en el segundo 0 de cada minuto. `reevaluacion.cron` también arranca en el segundo 0: en cada minuto en el perfil `demo` (`0 * * * * *`), y en el minuto 0 de cada hora fuera de él (`0 0 * * * *`). En el demo pueden coincidir cada minuto, y fuera del demo, una vez por hora. Las dos corridas pueden leer la misma reserva, decidir lo mismo y llegar a `aplicar` a la vez. La relectura de `sigueIgual` no lo ve, porque ninguna confirmó todavía.

- **Quién gana:** `Reserva` tiene `@Version` (decisión 0020). El `flush` de `aplicar` manda `UPDATE … WHERE version = ?`: la primera pasa y bloquea la fila hasta su commit. La segunda no encuentra esa versión y recibe `OptimisticLockingFailureException`, que `escribirYa` traduce a la de Spring con `EntityManagerFactoryUtils.convertJpaAccessExceptionIfPossible`.
- **El aviso va después del `flush`:** la que pierde falla antes de `avisarSocio`, así que en el log queda una sola línea "Aviso al socio…", la del cambio que se guardó (0027, punto 2).
- **La que pierde no informa una falla falsa:** en el `catch` de `procesarEquipoNoOperativo`, ante un conflicto de versión, `laResolvioOtraCorrida` relee la reserva fuera de la transacción:
  - si sigue CONFIRMADA o CONDICIONAL, futura y en ese equipo (`sigueSinResolver`), **es una falla**: algo la cambió y todavía espera este evento, así que 500 y reintento;
  - si está en otro equipo, no activa, en REACOMODO_PENDIENTE, con el turno empezado o ya no existe, **no es una falla**: INFO `La reserva N ya la resolvió otra corrida (estado …, equipo …): no es una falla`, y el evento recibe 202;
  - si la relectura misma falla, no se sabe: es una falla.
- **Desde la reevaluación:** `reintentar` deja salir el `OptimisticLockingFailureException`. `ReevaluacionService` lo atrapa y escribe INFO `La reserva N cambió mientras se reevaluaba…`.

Lo prueba `ReasignacionPersistenciaTest.dosCorridasALaVezGanaUnaYLaOtraTerminaSinFalla`, con dos corridas reales contra PostgreSQL (documento 12 de B).

### 2.7 R20: `NochePublicaServiceImpl.quitarEquipo` (A)

1. `idsSinTerminarConEquipo(equipoId, PROGRAMADA, ahora)`: las noches PROGRAMADAS con ese equipo que todavía no terminaron (`fin > ahora`). También alcanza a una noche en curso (0028, punto 10).
2. Por cada una, una transacción corta. Empieza con `buscarBloqueada` (`SELECT … FOR UPDATE`) y no tiene llamadas remotas adentro (0026 y 0028, punto 2). Si la noche ya no está PROGRAMADA, no hace nada.
3. `NochePublica.quitarEquipo(equipoId)`:
   - si el equipo no está en la noche, no hace nada;
   - si era el último, la noche **pasa a CHARLA sin bajar el cupo**, y se avisa a las inscripciones CONFIRMADA y EN_ESPERA: "La noche se quedó sin equipos y pasó a charla en el salón" (0028, punto 9, que amplía el dominio);
   - si no, sale de la noche y **el cupo baja lo que ese equipo aportaba** (`cupo -= cupo / equipos`). Las CONFIRMADA, por `orden`, que pasan el cupo nuevo vuelven a EN_ESPERA con `volverAEspera()`, conservan su número (así quedan adelante en la lista) y reciben "Se quitó un equipo y bajó el cupo: volviste a la lista de espera, en los primeros lugares" (0028, punto 8).
4. Si una noche falla, WARN `No se pudo quitar el equipo N de la noche M` y sigue con las demás. Al final lanza `IllegalStateException` si hubo alguna falla, y el evento responde 500 (0028, punto 11).

**Repetirlo es seguro:** la segunda vez, el equipo ya no está en la noche, o la noche ya está en CHARLA y no aparece en la consulta. El excedente da 0 y no se repiten avisos.

**La misma R20 corre también desde la reevaluación:** `NochePublicaServiceImpl.evaluarNochesProximas` revisa los equipos de las noches PROGRAMADAS y llama a `quitarEquipo` con los que no están operativos (proceso B, paso 7). Es la red de seguridad de las noches, como `revisarEquipos` lo es de las reservas.

**El evento atrasado: resuelto en la [decisión 0029](../decisiones/0029-evento-atrasado.md) (B, MR !71).** Un evento que llega cuando el equipo ya está reparado (por ejemplo, porque ms-observaciones estuvo detenido) ya no lo saca de sus noches.
- **El problema:** antes, `procesarEquipoNoOperativo` llamaba a `quitarEquipo` sin mirar el equipo. Con las reservas no pasaba nada (`NO_TOCAR`), pero la noche perdía el equipo y bajaba el cupo, sin vuelta atrás: reparar el equipo no lo devuelve. Lo detectó A, en la 0028 (Consecuencias, "Queda para hablar con B").
- **Dónde se resolvió:** en `ReasignacionServiceImpl` (B), no en R20 (A). `quitarEquipo` no consulta a ms-equipamiento: recibe la orden y la cumple (0028, Alternativas, "Comprobar el equipo en `quitarEquipo`"). Antes de llamarlo, `procesarEquipoNoOperativo` vuelve a consultar el equipo y, si volvió a estar OPERATIVO, no lo llama ([ReasignacionServiceImpl.java:85-89](../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/reasignacion/ReasignacionServiceImpl.java#L85-L89); 2.4). Es el mismo criterio que ya tenían las reservas (0018, punto 7).
- **Lo que no resuelve:** si una noche perdió el equipo antes de la 0029, sigue sin volver (0029, Consecuencias).
- **Desde la reevaluación casi no cambia nada:** `revisarEquipos` llama a `procesarEquipoNoOperativo` justo después de ver el equipo no operativo, así que la consulta casi siempre lo confirma. Si en ese momento falla ms-equipamiento, `procesarEquipoNoOperativo` lanza y queda el WARN de 2.3. R20 lo aplica igual la revisión de equipos de las noches (`evaluarNochesProximas`), en la primera pasada en que ms-equipamiento responda.

### 2.8 Desde la reevaluación: las pendientes y R16

- **`reintentar(reserva)`:** para cada futura en REACOMODO_PENDIENTE, `ReevaluacionService.reevaluarUna` llama a `reintentar` fuera de toda transacción propia. Hace el mismo `procesar` (`decidir` + `aplicar`). Si el turno ya empezó no hace nada, nunca llama a `quitarEquipo` y no lanza por una consulta que falla.
- **R16 al llegar el turno:** el primer paso de cada pasada, `cancelarReacomodosVencidos`, toma las REACOMODO_PENDIENTE con `inicio <= ahora` (`reacomodosEmpezados`). `ReevaluadorReserva.cancelarReacomodoVencido` las cancela con `EQUIPO_NO_DISPONIBLE` y avisa: "Tu reserva se canceló sin penalidad porque no se pudo reasignar a otro equipo antes del inicio del turno". Esa cancelación es de D, no de la reasignación (0018, punto 11).

### 2.9 Repetir el evento es seguro: qué hace el código en el reproceso

El evento no lleva un id que ms-observaciones guarde. Cada reenvío se procesa entero, así que la seguridad sale de cómo quedan los datos:

| Cómo está la reserva cuando llega el reenvío | Qué hace el código | ¿Cambia algo? |
|---|---|---|
| Ya reasignada a otro equipo, o cancelada | `futurasActivasDeEquipo` no la devuelve: es de otro equipo o ya no está activa | No. Lo prueba `ReasignacionPersistenciaTest.repetirElEventoNoVuelveAProcesarNiAAvisar` |
| En REACOMODO_PENDIENTE, y la consulta vuelve a fallar | `futurasActivasDeEquipo` sí la devuelve, porque REACOMODO_PENDIENTE es activa. `decidir` → `DEJAR_PENDIENTE`. `aplicar` la relee, no la vuelve a pasar a reacomodo (así conserva `estadoAnterior`), no avisa y llama a `guardar` | Ni el estado, ni el estado anterior, ni el equipo, ni el aviso. Lo prueba `ReasignacionServiceImplTest.unaQueYaEstabaPendienteSigueAsiSiVuelveAFallar` (con mocks). Que tampoco salga un `UPDATE` sale de leer el código: `ReservaComandosImpl.guardar` es un `save` sobre una entidad que JPA ya sigue y que no cambió, y Hibernate no escribe una entidad sin cambios, así que la versión no sube. Sin un test que lo mire |
| En REACOMODO_PENDIENTE, y ahora la consulta responde | Se reasigna o se cancela, con su aviso | Sí: es el reintento que resuelve |
| Con el turno empezado | `futurasActivasDeEquipo` no la devuelve (`inicio > ahora`) | No: la cancela la reevaluación por R16 |
| Igual que otra corrida que llega en el mismo segundo | 2.6: gana una, y la otra no informa una falla | No hay dos cambios ni dos avisos |
| Noches | 2.7: el equipo ya no está en la noche, o la noche ya no está PROGRAMADA | No |

Lo que el reproceso sí repite son las **consultas**: en cada reenvío vuelve a preguntar a ms-equipamiento y a ms-socios, con sus reintentos. Por qué eso hace que el evento no se entregue mientras ms-socios está caído se explica en [Qué pasa si cae cada servicio](#qué-pasa-si-cae-cada-servicio).

```mermaid
sequenceDiagram
    autonumber
    participant T as ReintentoEventosTarea (ms-equipamiento)
    participant RV as ReevaluacionService (cada hora)
    participant C as EventoEquipoController
    participant S as ReasignacionServiceImpl
    participant E as ms-equipamiento
    participant SE as SelectorEquivalente
    participant SO as ms-socios
    participant DB as ReservaConsultas / ReservaComandos
    participant N as Noches de A (NocheConsultas y NochePublicaServiceImpl)

    Note over T: evento pendiente guardado con el cambio de estado del equipo
    T->>C: POST /internal/eventos/equipos-no-operativos + token de club-servicio (espera 3 s)
    C->>C: @Valid (400) y @PreAuthorize SERVICIO (403)
    C->>S: procesarEquipoNoOperativo(equipoId)
    RV-->>S: o bien: revisarEquipos ve el equipo no operativo y llama al mismo método
    S->>DB: futurasActivasDeEquipo (CONFIRMADA, CONDICIONAL, REACOMODO_PENDIENTE)
    loop por cada reserva futura
        S->>E: GET /internal/equipos/{id} (decidir, sin transacción)
        alt volvió a OPERATIVO y no está pendiente
            S->>S: NO_TOCAR
        else
            S->>SE: elegir(reserva, tipo)
            SE->>E: GET /internal/equipos?tipo&aptitud&estado=OPERATIVO (por id)
            SE->>DB: ¿otra reserva activa en la franja? (R17)
            SE->>N: ¿en una noche PROGRAMADA? (NocheConsultas, R17)
            SE->>SO: GET /internal/socios/{sub}/elegibilidad (token de servicio)
            SE-->>S: equivalente → REASIGNAR, vacío → CANCELAR, excepción → DEJAR_PENDIENTE
        end
        Note over S,DB: aplicar, salvo con NO_TOCAR: una transacción por reserva
        S->>DB: buscarPorId (relectura: si cambió, no la toca)
        S->>S: pasarAReacomodo si hace falta, y reasignar o cancelar (State)
        S->>DB: guardar + flush (UPDATE ... WHERE version = ?)
        S->>S: AvisoService.avisarSocio, solo al reasignar o cancelar
    end
    S->>E: GET /internal/equipos/{id}: ¿sigue sin estar operativo? (0029)
    alt sigue no operativo
        S->>N: quitarEquipo(equipoId): R20, una transacción con bloqueo por noche
    else volvió a OPERATIVO (evento atrasado)
        S->>S: INFO, no se quita de sus noches
    end
    Note over S,E: si la consulta falla, no se llama a quitarEquipo y la excepción sale
    S-->>C: sin excepción (o una excepción → 500, 503 o 404)
    C-->>T: 202 → entregado. Otra respuesta o timeout → sigue pendiente, otra vez en 1 min
```

**Evidencia:** la colección del proceso C de B (documento 08, sección 13), con ms-equipamiento real y el token real de `club-servicio`:
- recorrido 3: daño directo, una reserva al Dobson B y otra al telescopio principal, con su aviso;
- recorrido 5: el equivalente estaba en una noche PROGRAMADA (R17), y la reserva terminó CANCELADA con `EQUIPO_NO_DISPONIBLE`;
- recorrido 4: un daño en un cierre canceló la reserva futura del equipo;
- recorrido 6: ms-observaciones detenido.

En el recorrido 3, el evento recibió 500 en el intento 1, antes del arreglo de la 0027 (documento 08, sección 17). El criterio 5 de la colección del proceso B (documento 10, sección 13) mostró la reserva en REACOMODO_PENDIENTE con ms-socios detenido.

**R20 y el evento atrasado, de punta a punta** (documento 09 de B, sección 13, corrida del 10/11/2026 con el código de la 0029):
- **recorrido 8, R20 desde el evento:** una noche con el principal y el refractor, cupo 4. Roto el refractor, siguió PROGRAMADA con un solo equipo y cupo 2; roto el principal, pasó a CHARLA. Reparados los dos, la noche no cambió;
- **recorrido 4:** el daño de un cierre pasó a CHARLA la noche del recorrido 5;
- **recorrido 9, evento atrasado:** con ms-observaciones detenido, el Dobson A se rompió y se reparó. Al volver, la noche siguió PROGRAMADA con el Dobson A, y quedó el INFO "El equipo 3 volvió a estar operativo: no se quita de sus noches". La verificación del Hito 3 de D no volvió a correr este recorrido (documento 14).

Dentro del servicio: los tests de A para `quitarEquipo` (`NochePublicaServiceQuitarEquipoTest` y `NochePublicaServiceQuitarEquipoFallasTest`, documento 12 de A, sección 5), y los de B para la 0029: `ReasignacionServiceImplTest`, bloque "Evento atrasado", y `EventoEquipoNocheTest` (`unEventoAtrasadoDeUnEquipoReparadoNoCambiaLaNoche` y `siNoSePuedeSaberElEstadoDelEquipoLaNocheNoCambiaYElEventoNoSeEntrega`), con el `quitarEquipo` real y PostgreSQL.

## Flujo 3 · Cierre automático

Dominio: proceso B, paso 6; proceso C, paso 1 ("si nadie cierra, lo resuelve la reevaluación"). Plan: Anexo A.6, A.7 y C.9. Decisiones 0008 (punto 4), 0015 (puntos 3, 10 y 11) y 0020. Documento 09 de B (el INFO del choque de versión).

**La idea:** una reserva CONFIRMADA o CONDICIONAL que terminó hace **más** de 24 h sin que nadie la cerrara pasa a FINALIZADA con `cierreAutomatico: true`. No se registran horas ni inasistencia, y no se avisa: la omisión fue del cierre, no del socio. No hay ninguna llamada remota.

### 3.1 Quién lo llama: la reevaluación (D)

1. `ReevaluacionTarea.ejecutar`, con `@Scheduled(cron = "${reevaluacion.cron}")`: `0 0 * * * *` (cada hora) en `reservas.yml`, y `0 * * * * *` (cada minuto) en el perfil `demo`. Corre en el hilo `scheduling-1`, sin persona autenticada.
2. `ReevaluacionService.ejecutar` toma **un solo `ahora`** del `Clock` para toda la pasada y corre seis pasos, cada uno protegido por `paso(...)` ([ReevaluacionService.java:68-73](../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/reevaluacion/ReevaluacionService.java#L68-L73)). Si uno falla, escribe `No se pudo … en esta reevaluación` y sigue con los demás. El cierre es el cuarto: después de cancelar los reacomodos vencidos, revisar los equipos y reevaluar las reservas futuras, y antes de los dos pasos de las noches. Desde el MR !79, revisar los equipos es un paso aparte (documento D 15).
3. El paso propio de D, `ReevaluacionService.cerrarAutomaticamente(ahora)`, envuelve la llamada a B para dejar la línea del criterio V7 (documento 10, 4.4):
   1. **antes**, `terminadasAntesDelCierre`: `ReservaConsultas.pendientesDeCierre(ahora)` lista los ids de las CONFIRMADA o CONDICIONAL que ya terminaron. Lista con `ahora` y no con `ahora - 24 h`, para no repetir el parámetro de B. Si falla, WARN y lista vacía: el cierre corre igual;
   2. **la llamada:** `CierreService.cerrarAutomaticamente(ahora)`, de B;
   3. **después**, `registrarCerradas`: relee cada id y, por cada una que quedó FINALIZADA con `cierreAutomatico`, escribe INFO `Reserva N cerrada automáticamente, sin horas ni inasistencia`. Las que terminaron hace menos de 24 h no cambiaron y no se registran. Una que cerró un instructor en el medio tampoco, porque no tiene el indicador.

   La llamada va **sin transacción propia** (0015, punto 11, y Consecuencias para D). Si hubiera una, el `TransactionTemplate` de B se sumaría a ella: un fallo la marcaría para deshacer toda la pasada, y la relectura devolvería lo que JPA ya tiene en memoria.

### 3.2 `CierreServiceImpl.cerrarAutomaticamente(ahora)` (B)

1. Usa el `ahora` que recibe, no lee el `Clock` (A.6), así que toda la pasada usa el mismo instante.
2. `finAnteriorA = ahora - reservas.cierre-automatico-horas` (24, `CierreProperties`).
3. `ReservaConsultas.pendientesDeCierre(finAnteriorA)`: CONFIRMADA o CONDICIONAL con `fin < finAnteriorA`, **estricto**, ordenadas por fin e id. REACOMODO_PENDIENTE no se cierra (§11).
4. Por cada una, **una transacción** con `TransactionTemplate.executeWithoutResult` (un `@Transactional` en un método de la misma clase no pasaría por el proxy):
   1. la **relee** con `buscarPorId`, porque la lista se armó al principio y la reserva pudo cambiar;
   2. `reserva.finalizarAutomaticamente()`: el State pasa a FINALIZADA y marca `cierreAutomatico = true`. No toca `asistio` ni `horasUso`, que siguen en `null` porque nadie cerró la reserva;
   3. `ReservaComandos.guardar`.
5. **Qué atrapa:**
   - `ConflictoException`: el State lanzó el 409 porque ya no está CONFIRMADA ni CONDICIONAL (por ejemplo, la cerraron a mano). No es un error: INFO `La reserva N ya no está pendiente de cierre`;
   - `OptimisticLockingFailureException`: otro cambio, por ejemplo un cierre manual, la guardó primero (decisión 0020, punto 6). Tampoco es un error: INFO `La reserva N cambió mientras se cerraba automáticamente: si sigue pendiente, se cierra en la vuelta siguiente`, sin stack trace ([CierreServiceImpl.java:54-57](../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/cierre/CierreServiceImpl.java#L54-L57));
   - cualquier otra `RuntimeException`: WARN `No se pudo cerrar automáticamente la reserva N`, con stack trace, y sigue con las demás. Esa reserva vuelve a aparecer en la pasada siguiente.
   - Si falla la consulta inicial, la excepción sale y el `paso` de D la registra.

**Por qué no se cruza con el cierre manual:** el manual acepta `ahora <= fin + 24 h`, inclusivo (flujo 1, 1.3), y el automático toma `fin < ahora - 24 h`, estricto. Es el mismo número a los dos lados de un borde, así que no hay ningún instante en que se pueda cerrar a mano y a la vez se cierre solo (0008, punto 4; C.9).

**Si igual coinciden** (un cierre manual que leyó la reserva antes del borde y tardó en las llamadas remotas), decide `@Version` (decisión 0020):
- si el manual se guarda entre la relectura y el commit del automático, el automático falla al confirmar con `OptimisticLockingFailureException`, lo atrapa su `catch` y escribe el INFO de arriba, y la reserva queda como la cerró el manual;
- si el automático se guarda primero, el manual recibe 409 `MODIFICACION_CONCURRENTE`. Las horas, el daño o la inasistencia ya llegaron a los otros servicios, y la reserva figura con `cierreAutomatico` y sin esos datos (documento 06 de B, sección 17).

**El conflicto de versión del automático es INFO, sin stack trace,** desde el MR !71 de B (documento 09 de B). Antes caía en el `catch` general y salía como WARN con stack trace, aunque no fuera un error (era el pendiente opcional del documento 06 de B, sección 17). Lo prueban `CierreServiceImplTest.unConflictoDeVersionAlConfirmarEsInfoSinStackYSigueConLasDemas` y `unConflictoDeVersionAlGuardarTambienEsInfo`.

```mermaid
sequenceDiagram
    autonumber
    participant T as ReevaluacionTarea (D)
    participant RV as ReevaluacionService (D)
    participant CI as CierreServiceImpl (B)
    participant RC as ReservaConsultas (D)
    participant R as Reserva (State)
    participant RG as ReservaComandos (D)

    T->>RV: ejecutar(), cada hora (cada minuto en demo)
    RV->>RV: ahora = reloj.instant(), un solo ahora para la pasada
    Note over RV: pasos 1 a 3: reacomodos vencidos, equipos y reservas futuras
    RV->>RC: pendientesDeCierre(ahora): ids de las ya terminadas, para la línea de V7
    RV->>CI: cerrarAutomaticamente(ahora), sin transacción propia
    CI->>RC: pendientesDeCierre(ahora - 24 h): fin < ahora - 24 h, estricto
    loop por cada reserva, en su propia transacción
        CI->>RC: buscarPorId (relectura)
        CI->>R: finalizarAutomaticamente()
        alt seguía CONFIRMADA o CONDICIONAL
            R-->>CI: FINALIZADA, cierreAutomatico = true
            CI->>RG: guardar
        else ya estaba cerrada o cambió
            R-->>CI: 409 sin cambiar nada
            CI->>CI: INFO, y sigue con la siguiente
        end
        Note over CI,RG: si otro cambio la guardó en el medio, choque de versión (decisión 0020): INFO sin stack trace, y sigue
    end
    CI-->>RV: sin valor de retorno (A.6)
    RV->>RC: buscarPorId de cada id listado antes
    RV->>RV: INFO "Reserva N cerrada automáticamente, sin horas ni inasistencia"
    Note over RV: pasos 5 y 6: noches próximas y noches terminadas (A)
```

**Evidencia:** V7 en la colección del proceso B (documento 10, sección 13), por el Gateway, con el reloj del demo en el 21/10/2026 a las 10:00 UTC (fin del turno + 24 h 30 min):
- la reserva 13 quedó FINALIZADA con `cierreAutomatico: true`, `asistio` y `horasUso` vacíos, y el último aviso siguió siendo el de la creación;
- la línea del log, en el hilo `scheduling-1` y con el traceId de la pasada:

  ```
  ms-observaciones-1  | 2026-11-10T03:00:01.106Z  INFO 1 --- [ms-observaciones] [   scheduling-1] [6af288b0d1d03c1dd32a8c13c61bab15-d32a8c13c61bab15] a.e.u.f.c.o.r.ReevaluacionService        : Reserva 13 cerrada automáticamente, sin horas ni inasistencia
  ```

- en los logs del demo, ningún pedido a `/horas` en ms-equipamiento ni a `/inasistencias` en ms-socios.

Los bordes (23 h, 24 h exactas, 24 h + 1 s) y la carrera con un cierre manual los prueban `CierreAutomaticoTest` y `CierreServiceImplTest` dentro del servicio (documento 06 de B, sección 13).

## Qué token viaja en cada llamada

Hay dos clientes de Keycloak en el realm `club` (plan 2.2):
- **`club-web`:** las personas, con Authorization Code y PKCE;
- **`club-servicio`:** los servicios, con client credentials. Su cuenta de servicio tiene el rol SERVICIO, que exigen los `POST` de `/internal/**`.

Los tokens duran 300 s (`accessTokenLifespan` en `infra/keycloak/realm-club.json`).

**Cómo elige el token ms-observaciones: `TokenInterceptor`** (B, decisión 0006). Va en los dos `RestClient` de `ClientesHttpConfig`, el de ms-socios y el de ms-equipamiento:
- **`GET` con una persona en el pedido actual** (`JwtAuthenticationToken` en el `SecurityContextHolder`): reenvía **el mismo JWT que llegó**;
- **cualquier otro caso** (todo `POST`, o un `GET` sin persona, como en una tarea programada): pide el de `club-servicio` con `OAuth2ClientHttpRequestInterceptor`. Lo guarda a nombre de un dueño fijo (`SERVICIO`), así hay un solo token de servicio y no uno por persona, y lo reutiliza hasta que vence.

| # | Llamada | Flujo | Token | Por qué |
|---|---|---|---|---|
| 1 | Persona → Gateway → `POST /api/reservas/{id}/cierre` | 1 | El de la persona (`club-web`). El Gateway lo valida y lo reenvía sin cambiarlo; ms-observaciones lo vuelve a validar | El rol (SOCIO o INSTRUCTOR) y el `sub` (dueño, `reportadoPor`) salen de ese token |
| 2 | ms-observaciones → ms-equipamiento `POST …/horas` y `POST …/danios` | 1 | `club-servicio` | Es `POST`. ms-equipamiento pide SERVICIO, y la persona no lo tiene |
| 3 | ms-observaciones → ms-socios `POST …/inasistencias` | 1 | `club-servicio` | Es `POST`. ms-socios pide SERVICIO |
| 4 | ms-equipamiento → ms-observaciones `POST /internal/eventos/equipos-no-operativos` | 2 | `club-servicio`, que pide `ClienteObservacionesConfig` con `AuthorizedClientServiceOAuth2AuthorizedClientManager` | Lo manda una tarea programada, sin persona. El endpoint pide SERVICIO |
| 5 | Reasignación desde el evento → `GET /internal/equipos…` y `GET /internal/socios/{sub}/elegibilidad` | 2 | El JWT que llegó con el evento, **que ya es el de `club-servicio`**: `TokenInterceptor` reenvía el del pedido en los `GET` | ms-socios acepta SERVICIO para cualquier `sub` |
| 6 | Reasignación desde la reevaluación → los mismos `GET` | 2 | `club-servicio`, que pide ms-observaciones | En `scheduling-1` no hay persona |
| 7 | `quitarEquipo`, `NocheConsultas`, el cierre automático | 2, 3 | Ninguno | No hay llamadas remotas: leen y escriben la base de ms-observaciones |

**Por qué la reasignación nunca corre dentro del pedido de una persona** (0015, punto 13): si el cierre llamara a la reasignación, la elegibilidad (un `GET`) saldría con el JWT de quien cierra. ms-socios la permite a SERVICIO, INSTRUCTOR y COMISION, pero a SOCIO solo para su propio `sub` (`ElegibilidadInternoController`, `@PreAuthorize`). Un socio que cierra su sesión haría que la consulta por las reservas de otros socios del equipo diera **403**. Por eso el daño de un cierre llega a la reasignación por el evento de ms-equipamiento, con el token de servicio.

**Los timeouts del token:** el pedido del token a Keycloak también tiene 3 s, en los dos servicios (`ClientesHttpConfig.pedidoDeToken` y `ClienteObservacionesConfig.pedidoDeToken`). Sin eso, Spring Security lo pedía con un cliente sin timeouts (decisiones 0003, punto 9, y 0006, punto 9).

**Probado:**
- `TokenInterceptorTest` (qué token lleva cada método, con y sin persona, y el dueño fijo);
- `ClientesHttpConfigTest` y `TimeoutTest` en ms-observaciones;
- `PedidoDeTokenTest` y `ObservacionesClientTest` en ms-equipamiento;
- de punta a punta, con tokens reales de Keycloak, las colecciones de los procesos B y C (documentos 08 y 10).

## Qué pasa si cae cada servicio

"Cae" es que el contenedor está detenido o no contesta. En ms-observaciones, cada llamada a ms-socios o a ms-equipamiento pasa por Resilience4j antes de rendirse (`clientes.yml`):
- hasta 4 intentos, con esperas de 0,5, 1 y 2 s;
- 3 s de timeout por intento;
- el circuito se abre con el 50 % de fallas en una ventana de 10 llamadas, y queda abierto 30 s.

Lo que queda se traduce a `ServicioNoDisponibleException` (503) en `SociosClientImpl` y `EquipamientoClientImpl`. Cada llamadora decide qué hacer con eso.

| Servicio caído | Cierre manual (flujo 1) | Evento y reasignación (flujo 2) | Cierre automático (flujo 3) | Evidencia |
|---|---|---|---|---|
| **ms-socios** | Con `asistio: false`, `registrarInasistencia` falla: **503** y la reserva queda como estaba. Si también venía un daño, no se llegó a mandar: va después. Con `asistio: true`, no se llama a ms-socios: **el cierre funciona** | La elegibilidad falla, `decidir` devuelve `DEJAR_PENDIENTE`, y la reserva queda en **REACOMODO_PENDIENTE**, sin aviso. Nunca se reasigna sin verificar. El evento **no se entrega mientras dure la caída**: ver abajo. Si llega el turno, la reevaluación la cancela por R16 | No le afecta: no llama a nadie | Criterio 5 del proceso B (documento 10, sección 13), con las líneas de abajo. El 503 del cierre: `CierreConSociosClientRealTest` (A) y `CierreSesionServiceTest`, dentro del servicio, sin levantar el sistema |
| **ms-equipamiento** | Con `asistio: true` o con daño, la llamada falla: **503** y la reserva queda como estaba. Con `asistio: false` y sin daño, no se llama a ms-equipamiento: **el cierre funciona** | **No nacen eventos:** los cambios de estado de los equipos ocurren en ms-equipamiento. Los ya guardados esperan en su base. En la reevaluación, `revisarEquipos` no puede preguntar por el equipo: WARN, y **se sigue con el último estado conocido**, sin asumir que se rompió (§8). Una REACOMODO_PENDIENTE que se reintenta no puede leer el equipo, y sigue pendiente. R16 la cancela igual al llegar el turno, porque no necesita a nadie | No le afecta | Leído del código. Con tests dentro del servicio: `CierreSesionServiceTest` (503 sin guardar) y `ReasignacionServiceImplTest.siNoSePuedeSaberElEstadoDelEquipoQuedaPendiente`. Sin corrida de punta a punta (documento 08 de B, sección 13, "Lo que NO se probó") |
| **ms-observaciones** | El Gateway no tiene a quién mandarle el pedido: responde **503** `SERVICIO_NO_DISPONIBLE` con ProblemDetail (`FallaDestinoGlobalFilter`, C, MR !99). Antes del MR !99 respondía 500 con su cuerpo por defecto, sin ProblemDetail: lo vio la colección del proceso B durante un reinicio (documento 10, sección 17). No cambia nada | El evento **queda pendiente** en ms-equipamiento: `sigue pendiente (intento K)` cada minuto, sin límite, y se entrega cuando vuelve. Las reservas se reasignan con esa entrega o con la primera pasada de la reevaluación, la que llegue primero (documento 08, 4.9). Si el equipo se reparó durante la caída, el evento llega atrasado: no toca las reservas ni lo quita de sus noches (2.7, decisión 0029). El equipo ya quedó roto en ms-equipamiento: el daño de un instructor no depende de ms-observaciones | **No corre:** la tarea es de ms-observaciones. Cuando vuelve, la primera pasada cierra todas las que tengan `fin < ahora - 24 h`, porque la consulta es por estado y no por una ventana: no se pierde ninguna | Recorrido 6 de la colección del proceso C (documento 08, sección 13): "sigue pendiente" del intento 1 al 7 y "entregado" en el 8, con la reserva reasignada al Dobson B. El evento atrasado después de la caída: recorrido 9 (documento 09 de B, sección 13). El 503 del Gateway: probado con test (`GatewayIntegrationTest.destinoCaidoRespondeProblemDetail503`, con una ruta que apunta a un puerto cerrado) y en el stack el 20/11/2026 (C, con ms-observaciones detenido: `GET /api/reservas` por el Gateway con token de socio respondió 503 `SERVICIO_NO_DISPONIBLE` con ProblemDetail, y el Gateway escribió su WARN; la corrida la pasó C en su revisión del MR !104, [documento 21](../integrantes/d/21-readme-entrega.md), sección 13). El 503 no depende de la ruta: `FallaDestinoGlobalFilter` es un filtro global, y además el cierre (`POST /api/reservas/{id}/cierre`) entra por la misma ruta `reservas` que ese `GET`, así que la corrida de C vale para el cierre. El 500 de antes del MR !99: documento 10, secciones 13 y 17. El cierre automático después de una caída: leído del código |
| **Keycloak** | El **token de la persona** que ya se tiene sigue sirviendo hasta que vence (300 s), siempre que el Gateway y ms-observaciones puedan validar la firma: qué pasa si no pueden bajar las claves de `jwk-set-uri` **no está probado** (documento 02 de A, sección 17). Sin Keycloak no se pueden pedir tokens nuevos. El **token de `club-servicio`** se reutiliza hasta 60 s antes de vencer. Después, el pedido de uno nuevo falla (`OAuth2AuthorizationException`; 3 s por pedido si Keycloak acepta la conexión y no contesta, y el `@Retry` lo intenta 4 veces), y el cliente lo traduce a **503**: la reserva queda como estaba | ms-equipamiento no puede pedir su token y el evento **queda pendiente** (el `OAuth2AuthorizationException` cuenta como fallo), hasta que vuelva. Desde la reevaluación, sin token de servicio, `decidir` falla y la reserva sigue **REACOMODO_PENDIENTE**. Si un evento igual llega, porque ms-equipamiento todavía tenía un token guardado, sus `GET` reenvían el JWT que llegó y no necesitan a Keycloak | No le afecta: no llama a nadie | Con tests dentro del servicio: `EquipamientoClientImplTest` y `SociosClientImplTest` (`sinTokenDeServicioEsServicioNoDisponible`), `TimeoutTest` (el pedido del token falla a los 3 s) y `PedidoDeTokenTest` en ms-equipamiento. Con Keycloak detenido en el stack: sin probar |

### Si cae ms-socios: por qué el evento no se entrega, y por qué igual es seguro

**Qué pasa, leído del código:**
1. `ReintentoEventosTarea` manda el evento en el segundo 0 y espera la respuesta **3 s** como máximo (`ClienteObservacionesConfig.TIMEOUT`).
2. `EventoEquipoController` responde recién después de procesar. Para cada reserva con un candidato libre, `SelectorEquivalente` llega a `SociosClient.consultarElegibilidad`. Con el contenedor de ms-socios detenido, el `@Retry` hace 4 intentos, y solo las esperas entre ellos suman 0,5 + 1 + 2 = **3,5 s** (documento 05 de B, sección 17, fila "contenedor detenido"). Lo medido es más: con ms-socios detenido, el 503 al crear una reserva por el Gateway, con el demo, tardó 7,5 s, 9,5 s y 12,23 s ([documento 14, sección 11](../integrantes/d/14-verificacion-hito-3.md#11-manejo-de-errores)). Cualquiera de esos tiempos es más que los 3 s de ms-equipamiento, y eso para una sola reserva.
3. ms-equipamiento corta con `Read timed out`, cuenta un fallo y deja el evento pendiente. **ms-observaciones no se entera del corte:** termina de procesar, deja la reserva en REACOMODO_PENDIENTE y responde un 202 que ya nadie escucha.
4. Al minuto siguiente se repite todo: el evento llega otra vez, y además la reevaluación (cada minuto en el demo) hace lo mismo con la misma reserva, por `reintentar`.

**Por qué el circuit breaker no lo acorta** (lectura de la configuración y del log, sin un test, documento 10, sección 17): el circuito se abre, pero queda abierto 30 s y después pasa a semiabierto. Las llamadas llegan en tandas en el segundo 0 de cada minuto, así que cada tanda lo encuentra semiabierto, sus llamadas pasan a ms-socios, fallan después de los reintentos y lo vuelven a abrir.

**Lo que se vio** (criterio 5 del proceso B, 10/11/2026, documento 10, sección 13): reserva 12 en el Refractor (equipo 2), ms-socios detenido y daño reportado por el instructor. El único equivalente, el telescopio principal, pide una habilitación que solo ms-socios puede confirmar.

| Hora (UTC, reloj real) | Servicio | Qué |
|---|---|---|
| 02:35:03 a 02:40:03 | ms-equipamiento | Evento `ef8c4f28-a6c3-4e45-b1e9-8debc3ed4ac5`: `sigue pendiente`, intentos 1 a 6, todos con `ResourceAccessException … Read timed out` |
| 02:35:09.393 en adelante | ms-observaciones | Cada minuto, dos WARN `La reserva 12 queda en REACOMODO_PENDIENTE: no se pudo verificar un equivalente`: uno de `scheduling-1` (la reevaluación) y otro de `nio-8083-exec` (el evento reenviado) |
| 02:41:00 | ms-equipamiento | Intento 7: `Connection refused`, porque ms-observaciones se estaba reiniciando con el reloj en el turno empezado |
| 02:42:00.978 | ms-observaciones | La reevaluación cancela por R16 (la línea de abajo) |
| 02:42:01.246 | ms-equipamiento | Intento 8: `Evento ef8c4f28-… entregado: equipo 2 FUERA_DE_SERVICIO (DANIO), intento 8` |

Las líneas de ms-equipamiento, completas (transcriptas de las capturas de D del 10/11/2026; ver [Fuentes](#fuentes)):

```
ms-equipamiento-1  | 2026-11-10T02:35:03.862Z  WARN 1 --- [ms-equipamiento] [   scheduling-1] [6af282d4aef5b46280eed50fc5a21ed4-80eed50fc5a21ed4] a.e.u.f.c.e.e.ReintentoEventosTarea      : Evento ef8c4f28-a6c3-4e45-b1e9-8debc3ed4ac5 sigue pendiente (intento 1): ResourceAccessException: I/O error on POST request for "http://ms-observaciones:8083/internal/eventos/equipos-no-operativos": Read timed out
ms-equipamiento-1  | 2026-11-10T02:36:03.134Z  WARN 1 --- [ms-equipamiento] [   scheduling-1] [6af283104fd887997c706c35b3ae5a82-7c706c35b3ae5a82] a.e.u.f.c.e.e.ReintentoEventosTarea      : Evento ef8c4f28-a6c3-4e45-b1e9-8debc3ed4ac5 sigue pendiente (intento 2): ResourceAccessException: I/O error on POST request for "http://ms-observaciones:8083/internal/eventos/equipos-no-operativos": Read timed out
ms-equipamiento-1  | 2026-11-10T02:37:03.135Z  WARN 1 --- [ms-equipamiento] [   scheduling-1] [6af2834c71b673e1634a392f6aa301e2-634a392f6aa301e2] a.e.u.f.c.e.e.ReintentoEventosTarea      : Evento ef8c4f28-a6c3-4e45-b1e9-8debc3ed4ac5 sigue pendiente (intento 3): ResourceAccessException: I/O error on POST request for "http://ms-observaciones:8083/internal/eventos/equipos-no-operativos": Read timed out
ms-equipamiento-1  | 2026-11-10T02:38:03.137Z  WARN 1 --- [ms-equipamiento] [   scheduling-1] [6af2838833b733b5fe125e3a9b961e26-fe125e3a9b961e26] a.e.u.f.c.e.e.ReintentoEventosTarea      : Evento ef8c4f28-a6c3-4e45-b1e9-8debc3ed4ac5 sigue pendiente (intento 4): ResourceAccessException: I/O error on POST request for "http://ms-observaciones:8083/internal/eventos/equipos-no-operativos": Read timed out
ms-equipamiento-1  | 2026-11-10T02:39:03.149Z  WARN 1 --- [ms-equipamiento] [   scheduling-1] [6af283c494d5208d9671276d76dc7fc6-9671276d76dc7fc6] a.e.u.f.c.e.e.ReintentoEventosTarea      : Evento ef8c4f28-a6c3-4e45-b1e9-8debc3ed4ac5 sigue pendiente (intento 5): ResourceAccessException: I/O error on POST request for "http://ms-observaciones:8083/internal/eventos/equipos-no-operativos": Read timed out
ms-equipamiento-1  | 2026-11-10T02:40:03.431Z  WARN 1 --- [ms-equipamiento] [   scheduling-1] [6af28400beeafc6909889f2ff5c6f91a-09889f2ff5c6f91a] a.e.u.f.c.e.e.ReintentoEventosTarea      : Evento ef8c4f28-a6c3-4e45-b1e9-8debc3ed4ac5 sigue pendiente (intento 6): ResourceAccessException: I/O error on POST request for "http://ms-observaciones:8083/internal/eventos/equipos-no-operativos": Read timed out
ms-equipamiento-1  | 2026-11-10T02:41:00.175Z  WARN 1 --- [ms-equipamiento] [   scheduling-1] [6af2843cf6eeeee06320bac70d8db9fe-6320bac70d8db9fe] a.e.u.f.c.e.e.ReintentoEventosTarea      : Evento ef8c4f28-a6c3-4e45-b1e9-8debc3ed4ac5 sigue pendiente (intento 7): ResourceAccessException: I/O error on POST request for "http://ms-observaciones:8083/internal/eventos/equipos-no-operativos": Connection refused (connect failed)
ms-equipamiento-1  | 2026-11-10T02:42:01.246Z  INFO 1 --- [ms-equipamiento] [   scheduling-1] [6af28478ddf7e4e73ed4e33fdc429cfd-3ed4e33fdc429cfd] a.e.u.f.c.e.e.ReintentoEventosTarea      : Evento ef8c4f28-a6c3-4e45-b1e9-8debc3ed4ac5 entregado: equipo 2 FUERA_DE_SERVICIO (DANIO), intento 8
```

- **Cómo leerlas:** las seis primeras caen unos 3 s después del segundo 0: es el timeout de lectura de `ClienteObservacionesConfig`. La séptima cae enseguida, porque no había nadie escuchando en el puerto. La octava, 0,27 s después de la línea de la cancelación. Cada vuelta de la tarea tiene su propio traceId: es otra ejecución de `@Scheduled`.

La del aviso de ms-observaciones (documento 10, sección 13):

```
2026-11-10T02:42:00.978Z INFO 1 --- [ms-observaciones] [   scheduling-1] [6af284780fad5cc784cdde94e44dd688-84cdde94e44dd688] a.e.u.f.c.o.aviso.AvisoServiceImpl : Aviso al socio 22222222-2222-2222-2222-222222222222 sobre la reserva 12: Tu reserva se canceló sin penalidad porque no se pudo reasignar a otro equipo antes del inicio del turno
```

- **Por qué el intento 8 se entregó enseguida:** la reserva ya estaba CANCELADA. `futurasActivasDeEquipo(2)` volvió vacía, no hubo ninguna consulta a ms-socios, `quitarEquipo(2)` no encontró noches, y el 202 salió en menos de 3 s. La corrida fue con el código anterior a la 0029 (MR !71). Con el de hoy, antes de `quitarEquipo` hay una consulta más a ms-equipamiento, que estaba andando y respondería el equipo FUERA_DE_SERVICIO.
- **La reserva estuvo bien todo el tiempo:** quedó en REACOMODO_PENDIENTE desde la primera entrega, aunque ms-equipamiento la contara como fallida, y se canceló por R16 al llegar el turno.

**¿El reproceso es idempotente? Sí, según el código** (flujo 2, 2.9). Mientras ms-socios sigue caído, cada reenvío vuelve a encontrar la reserva (REACOMODO_PENDIENTE es activa), `decidir` devuelve `DEJAR_PENDIENTE`, y `aplicar` la relee, no la vuelve a pasar a reacomodo, no avisa y la guarda sin cambios. Lo prueba `ReasignacionServiceImplTest.unaQueYaEstabaPendienteSigueAsiSiVuelveAFallar`. Que el `guardar` no escriba un `UPDATE` es lectura del código, sin test. En la corrida, el pedido 5.3 comprobó por el `GET`, mientras ms-socios seguía detenido, que la reserva seguía en el Refractor, sin motivo y sin un aviso nuevo (documento 10, sección 13).

Si dos reenvíos coinciden con la pasada, el `@Version` y la 0027 dejan que gane uno solo (2.6). Cuando la reserva deja de ser futura y activa en el equipo, el reenvío no hace nada.

**Lo que sí cuesta:** el trabajo repetido. Cada minuto se repiten las consultas a ms-equipamiento y a ms-socios, con sus reintentos, y el log se llena de WARN y de "sigue pendiente". El evento no lleva un id que ms-observaciones guarde (0018, punto 10), así que no distingue un reenvío de un evento nuevo. El documento 10, sección 17, deja tres ajustes posibles para que B evalúe:
- que el timeout del aviso supere el peor caso de la reasignación;
- que el endpoint responda 202 antes de consultar;
- que el circuito quede abierto más que el intervalo entre tandas.

## Fuentes

- **Dominio v4:** §6, procesos B (pasos 1, 5, 6 y 7) y C (pasos 1 a 6); §5 (R4, R6, R7, R15, R16, R17 y R20); §8 (fallas y consistencia del proceso C); §9 (roles); §11 (State).
- **Plan v2:** 2.2 (tokens), Anexo A.3 (endpoints internos y evento), A.5 (cierre), A.6 (interfaces), A.7 (parámetros y Resilience4j), C.3, C.4, C.8 y C.9.
- **Decisiones:** `0003-equipamiento.md`, `0006-clientes-http-observaciones.md`, `0008-reserva-state.md`, `0015-cierre-sesion.md`, `0017-reevaluacion-horaria.md`, `0018-reasignacion.md`, `0020-reserva-version.md`, `0027-reasignacion-concurrente.md`, `0028-noches-r19-r20.md` y `0029-evento-atrasado.md`.
- **Documentos de B:** 04 (ms-equipamiento y el evento pendiente), 05 (clientes HTTP y tokens), 06 (cierre), 07 (reasignación), 08 (colección del proceso C), 09 (servicios caídos, evento atrasado e INFO del cierre automático) y 12 (concurrencia de la reasignación). **De A:** 02 (seguridad común) y 12 (R19 y R20). **De D:** 05 (reevaluación), 10 (colección del proceso B), 12 y 15 (los WARN de `revisarEquipos` y los seis pasos de la pasada).
- **Código:** `develop` al 15/11/2026 (3226d39). Escrito sobre 508f300 (10/11/2026) y actualizado con lo que cambió desde entonces (documento D 16). Las clases están en la tabla de [Piezas](#piezas).
- **Líneas del log de ms-equipamiento del criterio 5** (sección "Si cae ms-socios"): transcriptas por D de sus capturas de la corrida del 10/11/2026. El documento 10 las tiene resumidas (sección 13), no completas. La línea del aviso de ms-observaciones y la de V7 sí están completas en el documento 10.
