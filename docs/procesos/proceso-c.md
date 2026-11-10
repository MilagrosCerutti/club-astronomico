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
        Note over E: idempotente por reservaId; R6 puede pasarlo a EN_MANTENIMIENTO y guardar un evento
    else no asistió
        S->>SO: POST /internal/socios/{sub}/inasistencias + token de club-servicio
        Note over SO: idempotente por reservaId; R4: 3 en 90 días suspenden 30 días
    end
    opt el pedido trae daño
        S->>E: POST /internal/equipos/{id}/danios + token de club-servicio
        Note over E: R7: FUERA_DE_SERVICIO; si estaba OPERATIVO, guarda un evento (flujo 2)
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

_Se completa en el paso 3._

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
