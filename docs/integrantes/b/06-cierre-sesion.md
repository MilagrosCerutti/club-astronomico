# 06 · ms-observaciones: cierre de sesión y cierre automático
Autora: Milagros Cerutti (B) · MR: !24 (revisoras: D por `ReservaConsultas`, `ArranqueTest`, `PerfilFakeTest` y el contrato; A por el `@Lazy` de `SociosClient`) · Estado: implementado, probado dentro del servicio e integrado en develop: `SociosClient` real desde el MR !38 de A y llamado por la reevaluación de D desde el MR !27; probado de punta a punta con la colección del proceso C (documento 08, sección 13) · Decisiones: `docs/decisiones/0015-cierre-sesion.md`; usa `0003-equipamiento.md`, `0005-esqueleto-ms-observaciones.md`, `0006-clientes-http-observaciones.md`, `0008-reserva-state.md`, `0013-proceso-a-reservas.md` y `0014-consulta-y-cancelacion-reservas.md`; lo actualizan `0020-reserva-version.md` (MR !35) y `0021-socios-client-fake.md` (MR !38)

## 1. Objetivo funcional

Cuando termina un turno, alguien tiene que decir qué pasó: si el socio vino, cuántas horas usó el equipo y si se rompió algo. Con eso el club lleva la cuenta de las horas de cada equipo (para mandarlo a mantenimiento a tiempo), sanciona a quien no se presenta sin avisar y saca de servicio un equipo dañado.

Esta tarea hace dos cosas:

- **Cierre de sesión** (`POST /api/reservas/{id}/cierre`). El socio dueño de la reserva o un instructor la cierran indicando asistencia, horas de uso y, si lo hubo, el daño. La reserva pasa a FINALIZADA. Solo un instructor puede decir que el socio **no** vino, porque el socio no se va a anotar una falta a sí mismo. Se acepta desde que empieza el turno hasta 24 h después de que termina.
- **Cierre automático** (`CierreService.cerrarAutomaticamente`). Si nadie cerró la reserva y ya pasaron más de 24 h desde el fin del turno, la tarea horaria de D la pasa a FINALIZADA con el indicador `cierreAutomatico`. No se registran horas ni inasistencia: la omisión fue del cierre, no del socio.

Si ms-equipamiento o ms-socios no responden durante un cierre, quien cierra recibe un 503 y la reserva queda como estaba. Puede volver a intentarlo sin que nada se cuente dos veces.

## 2. Relación con el dominio

- **Proceso C, paso 1** (dominio §6): el socio o el instructor cierra la sesión, indicando asistencia, horas de uso y si hubo un daño. La reserva pasa a FINALIZADA. Si el socio no vino, cierra el instructor; si nadie cierra, lo resuelve la reevaluación.
- **Proceso C, paso 2 y R6:** las horas van a ms-equipamiento (`registrarHoras`). Si se alcanza el límite, el equipo pasa a EN_MANTENIMIENTO. Lo decide ms-equipamiento (documento 04), no esta tarea.
- **Proceso C, paso 3 y R4:** si el socio faltó, se informa a ms-socios (`registrarInasistencia`, motivo `NO_ASISTIO`), que aplica la suspensión si corresponde. La fecha es el **inicio del turno**.
- **Proceso C, paso 4 y R7:** si hubo un daño, se reporta (`reportarDanio`) y el equipo pasa a FUERA_DE_SERVICIO. La reasignación que eso dispara (pasos 5 y 6) **no es de esta tarea**: llega por el evento de ms-equipamiento.
- **R15 y plan C.3:** la sesión se cierra desde el inicio del turno hasta 24 h después del fin, y solo el instructor puede indicar que el socio no asistió. Fuera de la ventana, 422 `R15_FUERA_DE_PLAZO`; `asistio: false` de un SOCIO, 403.
- **R12:** una reserva CONDICIONAL se cierra normalmente. **R16 y §11:** una REACOMODO_PENDIENTE no se puede cerrar (409 `TRANSICION_INVALIDA`); CANCELADA y FINALIZADA son finales.
- **Proceso B, paso 6:** las reservas CONFIRMADAS o CONDICIONALES que terminaron hace más de 24 h y nadie cerró pasan a FINALIZADA con el indicador. No se registran horas ni inasistencia.
- **Dominio §8, última fila, y plan C.3:** las llamadas remotas se hacen antes de confirmar el cambio local y son idempotentes por reserva. Si alguna no responde, 503 y la reserva queda como estaba.
- **Dominio §9:** cerrar sesión lo pueden hacer SOCIO ("sí, en su reserva") e INSTRUCTOR ("sí"); COMISION y VISITANTE, no.
- **Plan C.9 y decisión 0008, punto 4:** la ventana manual es inclusiva (`ahora - fin <= 24 h`), y el cierre automático es estricto (`fin < ahora - 24 h`). Así no hay ningún instante en que se pueda cerrar a mano y a la vez se cierre solo.

## 3. Responsabilidad arquitectónica

Plan 2.6 y 3: el paquete `cierre/` de ms-observaciones es de B, dentro de la fila "cierre + reasignacion" (proceso C). Es de B porque B es dueña de ms-equipamiento, que recibe las horas y el daño, y del cliente HTTP que los manda (documento 05).

En el grafo del plan 1, `CI` (cierre + reasignación) puede inyectar `ReservaConsultas`, `ReservaComandos`, `SociosClient`, `EquipamientoClient` y otros que acá no hacen falta. **No** se inyecta `ReservaRepository`, aunque sea público: no es una flecha del grafo. Las transiciones se hacen con los métodos de la entidad `Reserva`, que no es un bean y no arma ciclos. `CierreService` es la flecha `RE -> CI`: lo llama la reevaluación de D. El cierre solo llama a las dos interfaces de D que dependen únicamente del repositorio, así que no puede formar un ciclo.

**Qué no le corresponde:**
- La reasignación, el endpoint `POST /internal/eventos/equipos-no-operativos` y la llamada a `quitarEquipo` (R20): son la tarea siguiente. El cierre **nunca** llama a la reasignación (decisión 0015, punto 13).
- Qué hace ms-equipamiento con las horas y el daño (R6, R7, evento pendiente): documento 04.
- Qué hace ms-socios con la inasistencia (R4, suspensión) y el `SociosClient` real: son de A.
- La tarea horaria que llama a `cerrarAutomaticamente`, y con qué `ahora`: es de D (tarea 5).
- `ReservaDTO`, la entidad `Reserva` y los demás endpoints de `/api/reservas`: son de D.
- `SeguridadConfig`: es de D. El cierre autoriza con `@PreAuthorize` en su endpoint (decisión 0005, punto 10).

## 4. Decisiones de diseño

Las decisiones nuevas están en la **decisión 0015**, que tiene el detalle y las alternativas. Acá va lo necesario para leer el código y lo que cambió durante el desarrollo.

### 4.1 Verificaciones previas

| Qué necesitaba | Resultado al empezar | Consecuencia |
|---|---|---|
| `Reserva.finalizar` y `finalizarAutomaticamente` | Reales (decisión 0008) | Se usan tal cual |
| `ReservaConsultas.pendientesDeCierre` y `ReservaComandos.guardar` | Reales, sin fake | Se usan tal cual |
| `ReservaDTO` (D) | Real desde `develop` | La respuesta del cierre es 200 con `ReservaDTO` |
| Leer una reserva por `id` | **Faltaba** | Se agregó `ReservaConsultas.buscarPorId` en la interfaz y la implementación de D (punto 1) |
| `EquipamientoClient` real | Real (documento 05) | Se usa tal cual |
| `SociosClient` real | **No existía:** solo `FakeSociosClient`. El endpoint de inasistencias de ms-socios tampoco | `@Lazy` temporal (punto 4; sección 17). **Resuelto en el MR !38 de A:** `SociosClientImpl`, sin `@Lazy` (decisión 0021) |
| `SocioNoEncontradoException` | La agregó D durante esta tarea, y la lanza `FakeSociosClient` | Se deja pasar sin traducir (punto 7) |

Al hacer esta tarea, la reevaluación de D **todavía no existía en ninguna rama**, así que nadie llamaba a `cerrarAutomaticamente` en producción. **Resuelto en el MR !27 de D:** `ReevaluacionService.ejecutar` lo llama en cada pasada, con el `ahora` de la pasada y sin transacción propia, como pide la sección 15.

### 4.2 Las decisiones principales

| Decisión | Elegida | Por qué |
|---|---|---|
| Dónde va cada cierre | Dos clases: `CierreServiceImpl` (automático) y `CierreSesionService` (manual) | La interfaz de A.6 no cambia, y el automático no depende de clientes que no usa (punto 2) |
| Perfil del automático | Sin `@Profile`, y se borra el fake | Depende solo de beans que existen con y sin `fake`. Con `@Profile("!fake")` no quedaría ningún bean con ese perfil (punto 3) |
| `SociosClient` sin real | `@Lazy`, como D en la decisión 0013 | El servicio arranca, y el endpoint existe en el compose. A lo quita al integrar el real (punto 4). **Resuelto en el MR !38 de A:** ya no está |
| Orden de los controles | 400, rol, 404, propiedad, `asistio false`, tope, estado (409), ventana (422), llamadas remotas, guardar | Sección 4.3 (punto 5) |
| Cómo responder el 409 antes de llamar afuera | `reserva.finalizar(...)` en memoria, sin `@Transactional` | Si algo falla, el objeto se descarta. Sin transacción, JPA no lo sigue y no se retiene una conexión durante las llamadas (punto 6) |
| Respuesta | 200 con `ReservaDTO`, sin aviso al socio | Igual que la cancelación (decisión 0014, puntos 2 y 6); el proceso C, paso 1, no pide aviso (punto 9) |
| Tope de `horasUso` | Como máximo la duración del turno, en el servicio | Evita que un "25" en lugar de "2.5" mande el equipo a mantenimiento. Necesita leer la reserva (punto 8) |
| El 400 del tope | Excepción del paquete y `@ExceptionHandler` en `CierreController` | Commons no tiene una excepción que lleve `errores`, y una nueva obligaría a publicar otra versión (punto 8) |
| De dónde sale el 24 | `CierreProperties`, propia | `ReservasProperties` es de D y no es una flecha del grafo. Un solo número define dónde termina el manual y dónde empieza el automático (punto 10) |
| Parte del automático | Relee cada reserva en su propia transacción, con `TransactionTemplate` | Achica la ventana en que pisaría un cierre manual; un `@Transactional` en un método de la misma clase no pasaría por el proxy (punto 11) |

### 4.3 Lo que cambió durante el desarrollo

- **Orden 409 y 422.** Primero el orden era ventana y después estado. Se cambió por el criterio de D (decisiones 0013 y 0014): una reserva FINALIZADA o CANCELADA dice cuál es el problema real, y no que está fuera de plazo.
- **Rol y 400.** El orden acordado era rol y después 400, pero Spring valida `@Valid` al armar los argumentos, antes de invocar el método donde actúa `@PreAuthorize`. Se dejó así, como en `ReservaController`: no se ve ningún dato, porque todavía no se leyó la reserva. Sacar `@Valid` para cambiarlo dejaría este endpoint distinto de los demás.
- **Relectura en el automático.** La primera versión guardaba la reserva que venía en la lista, y un cierre manual posterior a la consulta se perdía. Ahora relee cada una dentro de su transacción. Lo verifica el State: sobre la reserva releída, `finalizarAutomaticamente()` lanza el 409 si ya no está CONFIRMADA o CONDICIONAL.
- **`CierreProperties`.** Mi borrador decía que convivía con una clase futura de D; `ReservasProperties` ya existe, y las dos conviven sobre el mismo prefijo.

## 5. Estructura de archivos

Rutas bajo `ms-observaciones/src/.../observaciones/`.

| Archivo | Nuevo o modificado | Responsabilidad |
|---|---|---|
| `cierre/CierreController.java` | Nuevo | Ruta, rol, `esInstructor` y el 400 del tope |
| `cierre/CierreSesionService.java` | Nuevo | Cierre manual: los controles, las llamadas remotas y el guardado |
| `cierre/CierreServiceImpl.java` | Nuevo | Cierre automático (A.6) |
| `cierre/CierreProperties.java` | Nuevo | Lee `reservas.cierre-automatico-horas` |
| `cierre/HorasUsoInvalidasException.java` | Nuevo | 400 del tope; no sale del paquete |
| `cierre/dto/CierrePedido.java`, `DanioPedido.java` | Nuevo | Cuerpo del pedido y sus validaciones |
| `cierre/FakeCierreService.java` | **Borrado** | Lo reemplaza `CierreServiceImpl` |
| `reserva/ReservaConsultas.java`, `ReservaConsultasImpl.java` | Modificado (de D) | Solo `buscarPorId` |
| Test `ArranqueTest.java` | Modificado (de D) | Una línea: ahora hay un `CierreService`, y es el real |
| Test `PerfilFakeTest.java` | Modificado (de D) | Dos líneas: el import y la clase esperada |
| Tests `cierre/` | Nuevos | Sección 13; `CierreDePrueba` arma reservas para los tests |
| `docs/decisiones/0015-cierre-sesion.md` | Nuevo | Decisiones de esta tarea |
| `docs/contratos/interfaces-observaciones.md` | Modificado (de D) | "Adiciones (decisión 0015)" y la fila del fake |

## 6. Explicación del código

- **`CierreController`.** Existe para que la ruta y el rol estén separados de la regla de negocio. Lo llama Spring MVC. Calcula `esInstructor` con las autoridades del token y se lo pasa al servicio, que así no depende de Spring Security. Su `@ExceptionHandler` tiene prioridad sobre el manejador global de commons y arma el 400 con `errores`, usando `Problemas.validacion`.
- **`CierreSesionService.cerrar(reservaId, sub, esInstructor, pedido)`.** Lo llama solo `CierreController`. Aplica los controles en orden, llama a los otros servicios y guarda al final. **No tiene `@Transactional` a propósito:** `buscarPorId` devuelve una entidad que JPA ya no sigue, `finalizar` la cambia solo en memoria, y si algo falla antes de `guardar`, en la base no cambió nada. No lee ningún dato de seguridad: recibe `sub` y `esInstructor`, y por eso se prueba con datos simples.
- **`CierreServiceImpl.cerrarAutomaticamente(ahora)`.** Lo llama la reevaluación de D. Pide las pendientes una sola vez y, por cada una, abre una transacción, la relee, la finaliza y la guarda. Usa el `ahora` que recibe (A.6): no lee el `Clock`. Atrapa dos cosas distintas: un `ConflictoException` no es un error (la cerraron a mano o cambió de estado), y va como INFO; cualquier otra falla va como WARN, y la reserva vuelve a aparecer en la vuelta siguiente.
- **`CierreProperties`.** Un `record` con una sola clave. Lo registra `@ConfigurationPropertiesScan`.
- **`CierrePedido`.** `asistio` es `Boolean` y no `boolean`: si no, un cuerpo sin el campo se leería como `false`, y un socio recibiría un 403 sin sentido. La regla de las horas va en un `@AssertTrue` porque depende de dos campos; un `@Positive` en `horasUso` rechazaría un valor inválido con `asistio: false`, y A.5 dice que ahí se ignora.
- **`HorasUsoInvalidasException`.** Hereda de `ClubException`, con 400 y `VALIDACION`. Si algún día saliera sin pasar por el handler del controller, seguiría siendo un 400 correcto, solo que sin `errores`.
- **`ReservaConsultas.buscarPorId`.** `Optional` y no una excepción: la interfaz solo lee, y quien la llama decide que vacío significa 404.

## 7. Flujo de ejecución

**Cierre manual de un socio, con daño:**

```mermaid
sequenceDiagram
    participant G as Gateway
    participant F as Filtro de seguridad
    participant C as CierreController
    participant S as CierreSesionService
    participant RC as ReservaConsultas (D)
    participant E as EquipamientoClient
    participant RG as ReservaComandos (D)
    G->>F: POST /api/reservas/42/cierre + JWT
    F->>C: JWT válido
    C->>C: @Valid (400) y @PreAuthorize (403)
    C->>S: cerrar(42, sub, false, pedido)
    S->>RC: buscarPorId(42)
    RC-->>S: Reserva (404 si no existe)
    S->>S: propiedad, asistio false, tope
    S->>S: reserva.finalizar(...) en memoria (409)
    S->>S: ventana (422)
    S->>E: registrarHoras(3, 42, 1.5)
    S->>E: reportarDanio(3, 42, sub, descripcion)
    Note over S,E: si alguna falla, 503 y no se guarda nada
    S->>RG: guardar(reserva)
    S-->>C: ReservaDTO
    C-->>G: 200
```

Con `asistio: false`, en lugar de las horas va `SociosClient.registrarInasistencia(socioId, 42, inicio del turno, NO_ASISTIO)`. El daño, si viene, va después igual.

**Cierre automático:** la tarea de D llama a `cerrarAutomaticamente(ahora)`; el servicio pide `pendientesDeCierre(ahora - 24 h)` y, por cada una, en una transacción propia: `buscarPorId`, `finalizarAutomaticamente` y `guardar`. No hay llamadas remotas.

## 8. Interacciones

| Con | Qué se pide | Token | Si falla |
|---|---|---|---|
| ms-equipamiento `POST /internal/equipos/{id}/horas` | Horas de uso, si asistió | Siempre servicio (`TokenInterceptor`: es `POST`) | Caída o 409 concurrente agotado: 503. 404: `EQUIPO_NO_ENCONTRADO`. En todos los casos no se guarda |
| ms-equipamiento `POST /internal/equipos/{id}/danios` | Daño, si el pedido lo trae. `reportadoPor` es el `sub` de quien cierra | Siempre servicio | Igual que horas. Si las horas ya se mandaron, el reintento no las suma de nuevo |
| ms-socios `POST /internal/socios/{sub}/inasistencias` | Inasistencia, si no asistió | Siempre servicio | Con el cliente real, caída: 503. 404: `SOCIO_NO_ENCONTRADO`, sin traducir. Hasta el MR !38 de A, sin perfil `fake`: 500 (sección 17). Desde ese MR, el real responde así también sin el perfil |
| PostgreSQL | Lee con `ReservaConsultas` y guarda con `ReservaComandos` | — | Un fallo al guardar el cierre manual: las llamadas remotas ya se hicieron, y el reintento es seguro porque son idempotentes |
| Keycloak | Nada directo: el token de servicio lo pide `TokenInterceptor` (documento 05) | — | Sin token: 503 |

ms-equipamiento acepta horas y daño en cualquier estado del equipo (decisión 0003; C.8), así que un equipo que dejó de estar operativo no hace fallar el cierre.

**No se llama a la reasignación:** `TokenInterceptor` reenvía el JWT de la persona en los `GET`, y un socio que cierra su sesión recibiría 403 al consultar la elegibilidad de otros socios en ms-socios. Corre solo desde el aviso de eventos y desde la reevaluación, siempre con token de servicio (decisión 0015, punto 13).

## 9. Persistencia

No hay entidades ni columnas nuevas: se usa `Reserva` de D (`estado`, `asistio`, `horasUso`, `cierreAutomatico`). La única lectura nueva es `buscarPorId`, sobre el `findById` de Spring Data. Con `asistio: false`, `horasUso` queda en `null` (decisión 0008, punto 7).

- **Cierre manual:** sin transacción propia. `guardar` usa la del `save` de Spring Data, y como la entidad ya no está seguida por JPA, hace un `merge`.
- **Cierre automático:** una transacción por reserva. Si falla, se deshace solo esa.

## 10. Validaciones y reglas

| Regla | Dónde | Cómo |
|---|---|---|
| Rol SOCIO o INSTRUCTOR (§9) | `CierreController.cerrar` | `@PreAuthorize` |
| Cuerpo del pedido | `CierrePedido`, `DanioPedido` | `@NotNull`, `@AssertTrue`, `@NotBlank`, `@Size(max = 1000)` |
| Propiedad | `CierreSesionService.cerrar` | Sin INSTRUCTOR, el `sub` tiene que ser el `socioId` |
| `asistio: false` solo INSTRUCTOR (C.3) | `CierreSesionService.cerrar` | 403 |
| Tope de `horasUso` | `CierreSesionService.controlarTopeDeHoras` | `horasUso <= duración`, con la duración en segundos / 3600 para respetar las fracciones de hora |
| Qué estados se cierran (§11, R12, R16) | State, en `Reserva.finalizar` | El servicio no compara el estado |
| Ventana de R15 (C.3, C.9) | `CierreSesionService.controlarVentana` | `inicio <= ahora <= fin + 24 h`, con el `Clock` |
| R4: fecha de la inasistencia | `CierreSesionService.cerrar` | `turno.inicio()`, no el momento del cierre |
| Llamadas remotas antes del cambio local (C.3) | `CierreSesionService.cerrar` | `guardar` es lo último |
| Sin horas ni inasistencia en el automático (proceso B, paso 6) | `CierreServiceImpl` | Ni siquiera recibe los clientes |
| Borde estricto del automático (0008.4) | `ReservaConsultasImpl.pendientesDeCierre` (D) | `fin < finAnteriorA` |

`descripcion` tiene el mismo límite que ms-equipamiento (1000): con uno mayor, ms-equipamiento respondería 400, que el cliente no traduce, y la persona recibiría 500.

## 11. Manejo de errores

| Caso | Excepción | HTTP | `codigo` |
|---|---|---|---|
| Sin token o token inválido | Del filtro de seguridad | 401 | `NO_AUTENTICADO`, desde el MR !50 de D (tarea D.1; decisión 0011, punto 5). Antes salía sin cuerpo |
| Cuerpo inválido, JSON mal formado, id no numérico | De Spring | 400 | `VALIDACION` |
| Horas mayores que la duración del turno | `HorasUsoInvalidasException` | 400 | `VALIDACION`, `errores[0].campo` = `horasUso` |
| COMISION, VISITANTE, reserva ajena, `asistio: false` de un SOCIO | `AccessDeniedException`, `ProhibidoException` | 403 | `PROHIBIDO` |
| La reserva no existe | `RecursoNoEncontradoException` | 404 | `RESERVA_NO_ENCONTRADA` |
| El equipo no existe en ms-equipamiento | `RecursoNoEncontradoException` | 404 | `EQUIPO_NO_ENCONTRADO` |
| El socio no existe en ms-socios | `SocioNoEncontradoException` | 404 | `SOCIO_NO_ENCONTRADO` |
| REACOMODO_PENDIENTE, CANCELADA, FINALIZADA | `ConflictoException` (del State) | 409 | `TRANSICION_INVALIDA` |
| Fuera de la ventana | `ReglaNegocioException` | 422 | `R15_FUERA_DE_PLAZO`, `regla` = `R15` |
| Otro pedido guardó la reserva mientras se cerraba (desde el MR !35 de D) | `OptimisticLockingFailureException`, que traduce `ConcurrenciaAdvice` de D | 409 | `MODIFICACION_CONCURRENTE` |
| ms-equipamiento o ms-socios no responden | `ServicioNoDisponibleException` | 503 | `SERVICIO_NO_DISPONIBLE` |
| Sin perfil `fake`, `asistio: false` (temporal: **ya no ocurre desde el MR !38 de A**) | `NoSuchBeanDefinitionException` | 500 | `ERROR_INTERNO` |

Ejemplo del 400 del tope:

```json
{
  "type": "https://club-astronomico.local/errores/validacion",
  "title": "Datos de entrada inválidos",
  "status": 400,
  "detail": "Las horas de uso no pueden superar la duración del turno (2.0 h)",
  "instance": "/api/reservas/42/cierre",
  "codigo": "VALIDACION",
  "errores": [{ "campo": "horasUso", "mensaje": "Las horas de uso no pueden superar la duración del turno (2.0 h)" }]
}
```

Ejemplo del 422:

```json
{
  "type": "https://club-astronomico.local/errores/regla-negocio",
  "title": "Regla de negocio violada",
  "status": 422,
  "detail": "La sesión se cierra desde el inicio del turno hasta 24 h después del fin",
  "instance": "/api/reservas/42/cierre",
  "codigo": "R15_FUERA_DE_PLAZO",
  "regla": "R15"
}
```

En el cierre automático ninguna excepción sale hacia la tarea de D por una reserva puntual: se registra y sigue. Si falla la consulta inicial de pendientes, esa excepción sí sale.

## 12. Seguridad

- **Rol:** SOCIO o INSTRUCTOR; COMISION y VISITANTE reciben 403. Todos los usuarios del realm tienen VISITANTE (dominio §9), así que VISITANTE solo no alcanza, y con SOCIO no cambia nada.
- **Propiedad:** el `sub` del token contra `socioId`. Va antes del tope, el estado y la ventana, para no contarle datos de la reserva a una persona ajena. Sigue habiendo una diferencia entre 404 y 403 con la que un socio puede deducir qué ids existen, igual que en la decisión 0014, punto 9.
- **Varios roles:** con SOCIO e INSTRUCTOR cierra como instructor (A.5).
- **`reportadoPor`:** siempre el `sub` del token. Si el cuerpo lo trae, se ignora.
- **Endpoints internos:** no se agregan. Las tres llamadas remotas usan el token de servicio.

## 13. Pruebas

Comando: `cd ms-observaciones && ./mvnw test` (con Docker corriendo, por Testcontainers). Resultado al cerrar la tarea: **680 tests, 0 fallos**. Eran 562 en `develop` antes de sumar los de esta tarea, así que son **118 nuevos**. Con develop al 09/11/2026, después de los MR !27, !35, !38 y !58: **1101 tests, 0 fallos**.

| Test | Cantidad | Tipo | Qué prueba |
|---|---|---|---|
| `CierreSesionServiceTest` | 34 | Unitario, `Clock` fijo | Quién cierra; tope exacto, 2,01 h y fracciones; cada estado; la ventana en `inicio - 1 s`, `inicio`, `fin + 24 h` y `fin + 24 h + 1 s`; el orden de los controles; datos y orden de las llamadas; 503 y 404 sin guardar, con `SocioNoEncontradoException` |
| `CierreControllerTest` | 28 | `@WebMvcTest` | Roles, varios roles, 401 (con su `codigo` desde mi MR !55), 400 por campo, y el ProblemDetail de cada error |
| `CierrePedidoTest` | 14 | Bean Validation real | Reglas del cuerpo, con 1000 y 1001 caracteres |
| `CierreAutomaticoTest` | 11 | PostgreSQL y bean real | 23 h, 24 h exactas, 24 h + 1 s y 25 h; indicador sin horas; estados que no cambian; **la carrera con un cierre manual**; el 24 de `reservas.yml` |
| `CierreFlujoTest` | 11 | HTTP, fakes y PostgreSQL | El endpoint de punta a punta dentro del servicio, incluido el 404 real de `FakeSociosClient`, el 503 y Swagger |
| `CierreServiceImplTest` | 9 | Unitario | Relectura, una transacción por reserva, y que una que falla no frena a las demás |
| `CierreSesionPersistenciaTest` | 6 | PostgreSQL | Que sin `@Transactional` la base no cambia si algo falla, y que el reintento funciona |
| `CierrePersistenciaTest` | 3 | PostgreSQL | `buscarPorId` |
| `CierreSinSociosClientTest` | 2 | Sin perfil `fake` | Temporal: `asistio: false` da 500 y no guarda; `asistio: true` funciona. **Lo borró A en el MR !38;** lo reemplaza `CierreConSociosClientRealTest` (3 tests, de A: 404 y 503 con el cliente real sin guardar nada, y `asistio: true`) |
| `ArranqueTest`, `PerfilFakeTest` | Cambian 3 líneas | Contexto completo | Con y sin el perfil `fake`, el único `CierreService` es `CierreServiceImpl` |

**Comprobación de que los tests detectan errores:** rompí el código a propósito de 16 maneras y restauré cada archivo. Todas las detectó algún test.

| Cambio | Falla |
|---|---|
| `plus` en lugar de `minus` en el límite del automático | `aLas23HorasNoActua`, `aLas24HorasExactasNoActua` y los unitarios |
| Una falla corta el recorrido del automático | `siFallaElGuardado...`, `siUnaNoSePuedeCerrar...` |
| Sin la relectura | `unCierreManualDespuesDeLaConsultaNoSePisa...` |
| Ventana antes que el estado | `elEstadoVaAntesQueLaVentana` |
| Límite o inicio de la ventana excluyente | `justoA24HorasDelFinSeCierra`, `justoEnElInicioSeCierra` |
| Guardar antes de las llamadas | Los 3 de "queda como estaba", contra PostgreSQL |
| `toHours` en el tope | `elTopeRespetaLasFraccionesDeHora` |
| Fecha de la inasistencia = ahora | Los 2 de R4 |
| Sin `@Lazy` (antes del MR !38 de A, que lo quitó) | `ArranqueTest`: la aplicación no arranca |
| Traducir el 404 a R1 | Los 2 tests del 404 |
| Controller: sin `@ExceptionHandler`, con COMISION, sin `@PreAuthorize`, `esInstructor` fijo, sin `@Valid` | `CierreControllerTest` |

**Lo que NO se probó:**
- **Nada con `docker compose`:** ni por el Gateway ni con un token real de Keycloak. El JWT lo arma `spring-security-test`. **Resuelto con la colección del proceso C (documento 08, sección 13):** el cierre normal, el cierre con `asistio: false` del instructor y el cierre con daño se probaron de punta a punta, por el Gateway y con tokens reales, con ms-equipamiento y ms-socios de verdad.
- **`SociosClient` real:** al cerrar la tarea no existía. **Resuelto en el MR !38 de A:** `CierreConSociosClientRealTest` prueba el cierre con `SociosClientImpl`, simulando solo `SociosHttp`. **Contra ms-socios de verdad, resuelto con la colección del proceso C (documento 08, sección 13):** las inasistencias de los cierres llegaron a ms-socios y, a la tercera, suspendieron al socio (R4), que después recibió 422 R1.
- **`EquipamientoClient` real dentro de un cierre:** los tests del cierre usan el fake o un mock. El cliente real tiene sus propios tests (documento 05).
- **Etapa 7 del plan 8.2 completa:** "daño en un cierre → reserva futura reasignada" necesitaba la tarea siguiente, que llegó con el MR !28. **Probada de punta a punta con la colección del proceso C (documento 08, sección 13):** el daño de un cierre generó el evento y la reasignación procesó la reserva futura del equipo. Sin equivalente disponible, terminó CANCELADA con `EQUIPO_NO_DISPONIBLE`. La reasignación con equivalente se probó con un daño directo, no desde un cierre.
- **La llamada desde la reevaluación:** al cerrar la tarea, la de D no existía, y `cerrarAutomaticamente` se prueba llamándolo directamente. **Resuelto en el MR !27 de D:** la llamada la prueban `ReevaluacionServiceTest` y `ReevaluacionTransaccionTest`, de D.
- **Los dos casos de carrera que quedaban (sección 17):** requieren dos transacciones concurrentes, y salían de razonar el código. Desde el MR !35 de D los cubre `@Version`.

## 14. Configuración

- **Dependencias:** ninguna nueva. club-commons 1.1.0.
- **Parámetros:** `reservas.cierre-automatico-horas` (24, A.7), que ya estaba en `reservas.yml`. No se modificó el archivo.
- **Variables de entorno y puertos:** ninguno nuevo.
- **Comandos:** `./scripts/build-all.sh` si falta commons 1.1.0 en `.m2`; `cd ms-observaciones && ./mvnw test`.

## 15. Integración con el resto

**Ofrece:**

| A quién | Qué |
|---|---|
| D | `CierreService.cerrarAutomaticamente(ahora)`, real con y sin el perfil `fake`. **No hay que llamarlo dentro de una transacción propia:** un fallo la marcaría para deshacerla entera, y la relectura devolvería lo que JPA ya tiene en memoria |
| Quien use la API | `POST /api/reservas/{id}/cierre` (A.5), con `{ "asistio": true, "horasUso": 2.0, "danio": { "descripcion": "..." } }` y respuesta 200 con `ReservaDTO` |

**Usa:** `ReservaConsultas` (`pendientesDeCierre`, `buscarPorId`) y `ReservaComandos` de D; `Reserva.finalizar`, `finalizarAutomaticamente` y `ReservaDTO.desde` de D; `SociosClient` y `SocioNoEncontradoException`; `EquipamientoClient` de B; `Problemas`, `ErrorCampo`, `Roles`, las excepciones y `FranjaHoraria` de commons.

**Pendiente de otras:**

| Quién | Qué |
|---|---|
| A | **Resuelto en el MR !38:** quitó el `@Lazy` y el `TODO` de `CierreSesionService`, y borró `CierreSinSociosClientTest` |
| D | **Resuelto:** revisó `buscarPorId`, las líneas de sus tests y el contrato en el MR !24; agregó `@Version` a `Reserva` en el MR !35 (decisión 0020); llama a `cerrarAutomaticamente` sin una transacción propia desde el MR !27 |

## 16. Relación con el enunciado

- **Proceso de negocio que cruza servicios:** el cierre coordina ms-observaciones, ms-equipamiento y ms-socios (proceso C).
- **Autorización por rol y por propiedad:** rol con `@PreAuthorize`, y dueño contra `sub` del JWT.
- **APIs REST con validación y errores coherentes:** 400, 401, 403, 404, 409, 422 y 503, todos con el ProblemDetail de commons.
- **Resiliencia:** si otro servicio cae, 503 y sin estado a medias.
- **Patrón State:** el cierre usa las transiciones de D, sin repetir la tabla de estados.
- **OpenAPI/Swagger:** el endpoint aparece con su cuerpo y sin los parámetros de seguridad.

## 17. Limitaciones y pendientes

- **Resuelto en el MR !38 de A: el `@Lazy` temporal y el 500.** Sin el perfil `fake`, `SociosClient` es `SociosClientImpl`, con `@Profile("!fake")`, y `CierreSesionService` lo inyecta sin `@Lazy` (decisión 0021). Un cierre con `asistio: false` responde ahora 503 `SERVICIO_NO_DISPONIBLE` si ms-socios no responde y 404 `SOCIO_NO_ENCONTRADO` si el socio no existe; en los dos casos la reserva queda como estaba. A borró `CierreSinSociosClientTest` y agregó `CierreConSociosClientRealTest`, que prueba el cierre con el cliente real ante un 404 y ante una caída de ms-socios. `ArranqueTest` exige, sin el perfil, un solo `SociosClientImpl`. `FakeSociosClient` se mantiene para el perfil `fake` (decisión 0021). Antes de ese MR, sin el perfil `fake`, ese cierre respondía 500 `ERROR_INTERNO`, porque no había ningún bean real.
- **Resuelto en el MR !38 de A: el cierre llega al endpoint de inasistencias.** El endpoint de ms-socios existía desde el MR !25; faltaba el cliente real que lo llamara. `CierreConSociosClientRealTest` simula la red (`SociosHttp`). **Probado de punta a punta con la colección del proceso C (documento 08, sección 13):** los cierres con `asistio: false` registraron las inasistencias en ms-socios, y la tercera suspendió al socio 30 días (R4).
- **Resuelto en el MR !35 de D: la carrera entre el cierre automático y el manual.** `Reserva` tiene `@Version` (decisión 0020), y el segundo guardado falla en lugar de pisar al primero. Los dos casos que quedaban:
  - si el manual se guarda entre la relectura y el commit del automático, el automático falla al confirmar, lo atrapa su `catch` y la reserva queda como la cerró el manual, con `asistio` y `horasUso`;
  - si el automático se guarda mientras el manual espera las llamadas remotas, el manual recibe **409 `MODIFICACION_CONCURRENTE`**; al reintentar relee la reserva y recibe 409 `TRANSICION_INVALIDA`.
  - **Lo que queda:** en el segundo caso, las horas, el daño o la inasistencia ya llegaron a ms-equipamiento o a ms-socios, y la reserva figura con `cierreAutomatico` y sin esos datos. Es el mismo caso de "Falla el guardado después de las llamadas remotas", más abajo.
- **Resuelto en el MR !35 de D: la recomendación de `@Version` en `Reserva`.** D lo agregó con `config/ConcurrenciaAdvice`, que traduce el conflicto a 409 `MODIFICACION_CONCURRENTE` en lugar del 500 que preocupaba (decisión 0020, puntos 1 y 2). El código del cierre no cambió.
- **Resuelto en el documento 09 (rama `test/b-servicios-caidos`): el conflicto de versión en el cierre automático sale como INFO, sin stack trace** ("La reserva N cambió mientras se cerraba automáticamente: si sigue pendiente, se cierra en la vuelta siguiente"). Lo prueban `CierreServiceImplTest.unConflictoDeVersionAlConfirmarEsInfoSinStackYSigueConLasDemas` y `unConflictoDeVersionAlGuardarTambienEsInfo`. Antes caía en el `catch (RuntimeException)` como WARN con stack (decisión 0020, punto 6, sugerencia de D).
- **Reintentos con datos distintos.** Las llamadas son idempotentes por `reservaId`: vale lo primero que llegó. Si un cierre registra las horas, falla el daño y se reintenta con otros valores, ms-equipamiento conserva las primeras horas y la reserva guarda las segundas. Si se reintenta con `asistio: false`, quedan las horas y además la inasistencia. ms-equipamiento guarda un solo daño por reserva.
- **Falla el guardado después de las llamadas remotas.** No hay transacción distribuida: las horas o la inasistencia quedan registradas y la reserva, sin cerrar. El reintento es seguro, pero hasta entonces los datos no coinciden. Desde el MR !35 de D, un guardado que choca por versión es uno de estos casos: responde 409 `MODIFICACION_CONCURRENTE` (decisión 0020, punto 6).
- **Tiempo de espera.** Cada llamada puede tardar hasta 33,5 s en el peor caso antes del 503 (documento 05). Un cierre con daño hace dos llamadas, así que el máximo teórico es de unos 67 s. No se retiene una conexión a la base durante ese tiempo. Desde el MR !38 de A vale también para la inasistencia: `SociosClientImpl` usa la misma configuración de reintentos y circuito (`clientes.yml`).
- **El tope de horas no cubre un error dentro del rango.** Un "1" en lugar de "2" en un turno de 2 h pasa. Y después de cerrar no se puede corregir: la API no tiene un endpoint para eso.
- **Sin aviso al cerrar.** La reserva conserva su `ultimoAviso` anterior, por ejemplo "Tu reserva quedó confirmada". El estado que vale es el del campo `estado`.
- **Resuelto en el MR !50 de D (tarea D.1) y en mi MR !55: el 401 sale con ProblemDetail.** Con D.1, `SeguridadConfig` usa el conversor de roles y las respuestas 401 y 403 de commons (`RespuestasSeguridad`; decisión 0011, punto 5), y el 401 lleva `codigo` `NO_AUTENTICADO`. Mi MR !55 hizo lo mismo en ms-equipamiento y agregó a `CierreControllerTest.sinTokenEs401` la verificación del `codigo`. **Resuelto en este MR (rama `docs/b-pendientes-17`): el comentario de la clase `CierreControllerTest`.** Decía que el 401 se verificaba solo por el estado; ahora dice que se verifica con el estado y el `codigo` `NO_AUTENTICADO`. Es el único cambio de código del MR.
- **Ids deducibles.** Un socio puede saber qué ids de reserva existen, por la diferencia entre 404 y 403 (decisión 0014, punto 9).
- **Campo `horasUsoValidas` en los `errores`.** Si faltan las horas o no son positivas, el `campo` del 400 es `horasUsoValidas`, igual que `instantesEnMinutoExacto` en `ReservaPedido`. El tope sí responde `horasUso`.
- **Resuelto en el MR !28: la tarea siguiente.** La reasignación y `POST /internal/eventos/equipos-no-operativos` están en develop (documento 07). Un equipo que queda fuera de servicio por un daño en un cierre genera el evento en ms-equipamiento, y ms-observaciones lo recibe y reasigna las reservas futuras. La etapa 7 del plan 8.2 ("daño en un cierre → reserva futura reasignada") se probó de punta a punta con la colección del proceso C (documento 08, sección 13), en el caso sin equivalente.
- **Plan 10.1, fila 18.** Sigue como "Pendiente" en `docs/plan-v2.md`, aunque el MR !24 está fusionado y el MR !38 completó la integración con ms-socios. Falta actualizarla; no se hace acá porque esta tarea solo toca la sección 17.
