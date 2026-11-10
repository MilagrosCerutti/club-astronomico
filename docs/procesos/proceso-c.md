# Proceso C · Cierre de sesión y equipo que sale de servicio

Escribe: Valentina Bolaño (D) · Revisa: Milagros Cerutti (B) (plan 7.4) · Código de `develop` al 10/11/2026 · Cómo se escribió: `docs/integrantes/d/11-proceso-c.md`

Recorrido de punta a punta del proceso C del dominio (§6, pasos 1 a 6), con el cierre automático del proceso B, paso 6. Cada paso nombra la clase y el método que lo hacen, para seguirlo con el código abierto.

## Piezas

Rutas: `ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/…`, y lo mismo con `equipamiento` y `socios`.

| Pieza | Servicio y paquete | Dueña | Qué hace en el proceso C | Flujo |
|---|---|---|---|---|
| [`CierreController`](../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/cierre/CierreController.java) | ms-observaciones, `cierre/` | B | `POST /api/reservas/{id}/cierre`: cuerpo, rol y `esInstructor` | 1 |
| [`CierreSesionService`](../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/cierre/CierreSesionService.java) | ms-observaciones, `cierre/` | B | Cierre manual: controles, llamadas remotas y guardado | 1 |
| [`CierreServiceImpl`](../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/cierre/CierreServiceImpl.java) | ms-observaciones, `cierre/` | B | Cierre automático (`CierreService`, Anexo A.6) | 3 |
| [`EventoEquipoController`](../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/reasignacion/EventoEquipoController.java) | ms-observaciones, `reasignacion/` | B | `POST /internal/eventos/equipos-no-operativos` | 2 |
| [`ReasignacionServiceImpl`](../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/reasignacion/ReasignacionServiceImpl.java) | ms-observaciones, `reasignacion/` | B | Decide y aplica la reasignación de cada reserva; llama a `quitarEquipo` | 2 |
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
- No se retiene una conexión a la base mientras se espera a otro servicio (hasta unos 33,5 s por llamada en el peor caso, documento 06 de B).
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
    Note over RC: @Version: si otro pedido la guardó en el medio, 409 MODIFICACION_CONCURRENTE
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

Dominio: proceso C, pasos 5 y 6; proceso B, paso 1 (red de seguridad); R16, R17 y R20; §8. Plan: Anexo A.3 y C.4. Decisiones 0018, 0027 y 0028.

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

- **El evento:** el endpoint no pasa por el Gateway, que no enruta `/internal/**`, pero igual exige un JWT válido. Primero valida el cuerpo: los cinco campos de A.3 son `@NotNull`, y si falta uno responde 400. Después controla el rol con `@PreAuthorize("hasRole('SERVICIO')")`: otro rol recibe 403. Usa solo `equipoId`: no guarda `eventoId` y no confía en `estadoNuevo`, porque el evento puede llegar tarde y el estado se vuelve a preguntar (0018, puntos 7 y 10). Responde **202 recién después de procesar** (`@ResponseStatus(ACCEPTED)`); si sale una excepción, commons responde 500.
- **La reevaluación:** `revisarEquipos` toma los equipos con reservas futuras CONFIRMADA o CONDICIONAL (`equiposConReservasFuturas`) y le pregunta a ms-equipamiento por cada uno. Si no está OPERATIVO, llama a `procesarEquipoNoOperativo`. Si eso lanza, escribe el WARN `No se pudo revisar el equipo N: sus reservas quedan como estaban en esta reevaluación` y sigue. Las que ya están en REACOMODO_PENDIENTE se retoman de a una con `reintentar` (2.8).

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

**Al terminar todas las reservas, `NochePublicaService.quitarEquipo(equipoId)`** (R20, 2.7). Se llama siempre, aunque la decisión haya sido `NO_TOCAR`.

**Qué responde:**

| Pasó | `procesarEquipoNoOperativo` | El evento recibe |
|---|---|---|
| Todo bien, incluidas reservas que quedaron en REACOMODO_PENDIENTE | Termina sin excepción | 202 |
| Una reserva falló al aplicar (por ejemplo, la base) | WARN `No se pudo procesar la reserva N del equipo M`, sigue con las demás y con `quitarEquipo`, y al final lanza `IllegalStateException` | 500, y ms-equipamiento reintenta |
| Conflicto de versión, y la otra corrida ya resolvió la reserva | INFO, sin falla (2.6) | 202 |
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

`eventos.reintento.cron` y `reevaluacion.cron` (en el demo) arrancan los dos en el segundo 0. Las dos corridas pueden leer la misma reserva, decidir lo mismo y llegar a `aplicar` a la vez. La relectura de `sigueIgual` no lo ve, porque ninguna confirmó todavía.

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
4. Si una noche falla, WARN y sigue con las demás. Al final lanza `IllegalStateException` si hubo alguna falla, y el evento responde 500 (0028, punto 11).

**Repetirlo es seguro:** la segunda vez, el equipo ya no está en la noche, o la noche ya está en CHARLA y no aparece en la consulta. El excedente da 0 y no se repiten avisos.

**La misma R20 corre también desde la reevaluación:** `NochePublicaServiceImpl.evaluarNochesProximas` revisa los equipos de las noches PROGRAMADAS y llama a `quitarEquipo` con los que no están operativos (proceso B, paso 7). Es la red de seguridad de las noches, como `revisarEquipos` lo es de las reservas.

**Un caso abierto (0028, Consecuencias, "Queda para hablar con B"):** `procesarEquipoNoOperativo` llama a `quitarEquipo` aunque el equipo ya haya vuelto a estar operativo. Con las reservas no pasa nada (`NO_TOCAR`), pero un evento atrasado de un equipo ya reparado lo saca de la noche, y no hay vuelta atrás.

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
        Note over S,DB: aplicar: una transacción por reserva
        S->>DB: buscarPorId (relectura: si cambió, no la toca)
        S->>S: pasarAReacomodo si hace falta, y reasignar o cancelar (State)
        S->>DB: guardar + flush (UPDATE ... WHERE version = ?)
        S->>S: AvisoService.avisarSocio, solo al reasignar o cancelar
    end
    S->>N: quitarEquipo(equipoId): R20, una transacción con bloqueo por noche
    S-->>C: sin excepción (o IllegalStateException → 500)
    C-->>T: 202 → entregado. Otra respuesta o timeout → sigue pendiente, otra vez en 1 min
```

**Evidencia:** la colección del proceso C de B (documento 08, sección 13), con ms-equipamiento real y el token real de `club-servicio`:
- recorrido 3: daño directo, una reserva al Dobson B y otra al telescopio principal, con su aviso;
- recorrido 5: el equivalente estaba en una noche PROGRAMADA (R17), y la reserva terminó CANCELADA con `EQUIPO_NO_DISPONIBLE`;
- recorrido 4: un daño en un cierre canceló la reserva futura del equipo;
- recorrido 6: ms-observaciones detenido.

En el recorrido 3, el evento recibió 500 en el intento 1, antes del arreglo de la 0027 (documento 08, sección 17). El criterio 5 de la colección del proceso B (documento 10, sección 13) mostró la reserva en REACOMODO_PENDIENTE con ms-socios detenido.

**R20 con un equipo que estaba en una noche PROGRAMADA no se probó de punta a punta:** la colección del proceso C lo evita a propósito (documento 08, 4.7). Lo prueban los tests de A dentro del servicio (`NochePublicaServiceQuitarEquipoTest` y `NochePublicaServiceQuitarEquipoFallasTest`, documento 12 de A, sección 5). En este recorrido es leído del código.

## Flujo 3 · Cierre automático

_Se completa en el paso 4._

## Qué token viaja en cada llamada

_Se completa en el paso 4._

## Qué pasa si cae cada servicio

| Servicio caído | Cierre manual (flujo 1) | Evento y reasignación (flujo 2) | Cierre automático (flujo 3) | Evidencia |
|---|---|---|---|---|
| ms-socios | | | | |
| ms-equipamiento | | | | |
| ms-observaciones | | | | |
| Keycloak | | | | |

## Fuentes

_Se completa en el paso 4._
