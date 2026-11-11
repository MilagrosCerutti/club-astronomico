# 07 · ms-observaciones: reasignación de reservas (R16)
Autora: Milagros Cerutti (B) · MR: !28 y !33 (revisoras: D por `ArranqueTest`, `PerfilFakeTest`, `ReevaluacionTransaccionTest`, el `@Lazy` quitado de la reevaluación y el contrato; A por los `@Lazy` y `quitarEquipo`) · Estado: implementado, probado dentro del servicio, llamado por la reevaluación de D e integrado en develop: `NocheConsultas` y `NochePublicaService` reales desde el MR !32 y `SociosClient` real desde el MR !38 de A; probado de punta a punta con la colección del proceso C (documento 08, sección 13) · Decisiones: `docs/decisiones/0018-reasignacion.md`; usa `0003-equipamiento.md`, `0005-esqueleto-ms-observaciones.md`, `0006-clientes-http-observaciones.md`, `0008-reserva-state.md`, `0013-proceso-a-reservas.md`, `0014-consulta-y-cancelacion-reservas.md` y `0015-cierre-sesion.md`; lo actualizan `0020-reserva-version.md` (MR !35) y `0021-socios-client-fake.md` (MR !38)

## 1. Objetivo funcional

Cuando un telescopio se rompe o entra en mantenimiento, los socios que lo tenían reservado para más adelante no deberían enterarse el día del turno. Esta tarea busca otro equipo equivalente para cada una de esas reservas: que sirva para lo que el socio quiere observar, que esté libre en ese horario y que el socio esté habilitado para usarlo.

- **Si lo encuentra,** la reserva pasa a ese equipo, sigue como estaba y se avisa al socio.
- **Si no hay ninguno,** se cancela sin penalidad y se avisa.
- **Si no se puede saber** (por ejemplo, ms-socios no responde), la reserva queda en REACOMODO_PENDIENTE. Nunca se reasigna sin verificar ni se cancela por falta de datos.

ms-equipamiento avisa por un endpoint interno cada vez que un equipo deja de estar operativo, y la reevaluación horaria de D retoma las que quedaron pendientes.

## 2. Relación con el dominio

- **Proceso C, paso 5:** ms-equipamiento guarda un evento pendiente y avisa a ms-observaciones (documento 04). Esta tarea hace el lado que recibe.
- **Proceso C, paso 6:** cada reserva futura pasa a REACOMODO_PENDIENTE y se busca un equivalente: operativo, apto, del mismo tipo, libre en esa franja (R17) y compatible con la habilitación del socio. El equipo original vuelve a ser candidato si está operativo. Gana el de menor id. Si lo encuentra, vuelve al estado que tenía; el viento se revisa en la reevaluación siguiente. Si no hay ninguno, se cancela con motivo EQUIPO_NO_DISPONIBLE. En los dos casos se avisa.
- **R16:** una reserva futura no puede quedar activa sobre un equipo no operativo. Si llega el inicio del turno sin reasignar, también se cancela: **eso lo hace la reevaluación de D.**
- **R20:** si el equipo estaba en una noche pública programada, se lo quita. Acá solo se llama a `quitarEquipo`, que es de A.
- **Dominio §8:** "nunca se confirma algo cuya validación obligatoria no se pudo hacer, y nunca se cancela una reserva solo por falta de datos". Si ms-socios no responde, la reserva sigue en REACOMODO_PENDIENTE y la reevaluación reintenta. "Cada reserva se reasigna en su propia transacción local", y repetir el proceso es seguro.
- **Plan A.3:** `POST /internal/eventos/equipos-no-operativos`, rol SERVICIO, 202 después de procesar; si falla, 5xx y ms-equipamiento reintenta. No se guarda `eventoId`.
- **Plan C.4:** cómo se elige el equivalente, con los ejemplos de los datos de 2.8.
- **Decisión 0008, puntos 5 y 9:** para cancelar sin equivalente hay que pasar por reacomodo en la misma transacción, y una que ya está en reacomodo no vuelve a pasar.

## 3. Responsabilidad arquitectónica

Plan 2.6 y 3: el paquete `reasignacion/` es de B, en la fila "cierre + reasignacion". B es dueña de los dos lados del aviso (A.3), así que el contrato del evento se mantiene en un solo lugar.

En el grafo del plan 1, `CI` tiene flechas a `RC`, `RCM`, `NC`, `N`, `CAT`, `SO`, `EQ` y `AV`, y esta tarea usa todas: **no hay flechas nuevas.** No inyecta `ReservaRepository` ni `ReservaService`. `RE -> CI` es la llamada de la reevaluación. `SelectorEquivalente` y `ReasignacionServiceImpl` no dependen de nada que dependa de ellos, así que no hay ciclos.

**Qué no le corresponde:**
- La reevaluación horaria, y la cancelación de una REACOMODO_PENDIENTE al llegar el turno: son de D (tarea 5).
- `SociosClient`, `NocheConsultas` y `NochePublicaService` reales, y R20: son de A.
- Generar y reintentar el evento: es de ms-equipamiento (documento 04).
- Revisar el viento con el umbral del equipo nuevo: es de la reevaluación.
- El cierre de sesión: nunca llama a la reasignación (decisión 0015, punto 13).

## 4. Decisiones de diseño

El detalle y las alternativas están en la **decisión 0018**. Acá va lo necesario para leer el código.

### 4.1 Verificaciones previas

| Qué necesitaba | Resultado | Consecuencia |
|---|---|---|
| `SociosClient` | **Solo fake** al hacer esta tarea, sin rama remota con la real. Real desde el MR !38 de A (decisión 0021) | `@Lazy` temporal (punto 3), que A quitó en ese MR |
| `NocheConsultas`, `NochePublicaService` | Solo fakes al hacer esta tarea. Reales desde el MR !32 de A (decisión 0019) | `@Lazy` temporal, que A quitó en ese MR |
| Catálogo, `ReservaConsultas`, `Reserva` (State), `AvisoService` | Reales | Se usan tal cual |
| `EquipamientoClient` | Real (documento 05) | Se usa tal cual |
| Número de la decisión | La 0016 estaba tomada por una rama de A, y la 0017 la usó la reevaluación horaria de D, que llegó antes a develop | Esta es la 0018 |

### 4.2 Las decisiones principales

| Decisión | Elegida | Por qué |
|---|---|---|
| Dónde va la elección | `SelectorEquivalente`, aparte del servicio | Se prueba sola, sin transacciones. **Un `Optional` vacío significa "no hay ninguno"; una excepción significa "no se sabe".** Solo lo primero cancela |
| Si falla una consulta | REACOMODO_PENDIENTE, por cualquier motivo, incluido que falte un bean | Dominio §8 (punto 4) |
| Si falla un candidato pero queda otro | Se corta la búsqueda | Elegir al siguiente podría romper "el de menor id" (punto 4) |
| Qué se mira del socio | Solo `habilitado` | C.4. Un socio suspendido conserva sus reservas (R4) (punto 5) |
| Transacción | Consultas afuera, y una sola transacción por reserva para todos los cambios | Cumple 0008.5 y no retiene una conexión mientras se espera a otro servicio (punto 6) |
| La reserva cambió mientras se consultaba | Relectura final: si cambió el estado, el equipo o la franja, o si el turno empezó, no se toca | Sin esto se pisa una cancelación del socio o una reasignación de otra corrida (punto 6) |
| El equipo volvió a estar operativo | Una CONFIRMADA o CONDICIONAL no se toca; una pendiente sí se reintenta | Un evento atrasado no manda un aviso falso (punto 7) |
| Avisos | Solo al reasignar o cancelar, antes de guardar | Proceso C, paso 6. `AvisoService` no guarda (punto 8) |
| Orden | Primero las reservas, y después `quitarEquipo` | Si `quitarEquipo` falla, las reservas ya quedaron resueltas (punto 9) |
| Reserva pendiente al responder el evento | 202 | No es un fallo: el §8 se la asigna a la reevaluación (punto 10) |
| Mapeo de categoría a aptitud | `AptitudDeCategoria`, propio | `ReservaService` tiene **uno igual, privado** (`esApto`), que va en el otro sentido (punto 1) |
| Perfil | Sin `@Profile`, y se borra el fake | Como la 0015.3: con `!fake` y sin fake no quedaría ningún bean (punto 2) |

## 5. Estructura de archivos

Rutas bajo `ms-observaciones/src/.../observaciones/`.

| Archivo | Nuevo o modificado | Responsabilidad |
|---|---|---|
| `reasignacion/ReasignacionServiceImpl.java` | Nuevo | Orquesta: decide, aplica en una transacción, llama a `quitarEquipo` |
| `reasignacion/SelectorEquivalente.java` | Nuevo | La elección de C.4; solo consulta |
| `reasignacion/AptitudDeCategoria.java` | Nuevo | BRILLANTE → PLANETARIA, CIELO_PROFUNDO → CIELO_PROFUNDO |
| `reasignacion/EventoEquipoController.java` | Nuevo | El endpoint interno |
| `reasignacion/dto/EventoEquipoPedido.java` | Nuevo | Cuerpo de A.3 |
| `cliente/equipamiento/MotivoEventoEquipo.java` | Nuevo | Enum de A.2 |
| `reasignacion/FakeReasignacionService.java` | **Borrado** | Lo reemplaza `ReasignacionServiceImpl` |
| Test `ArranqueTest.java` | Modificado (de D) | Una línea: hay un `ReasignacionService`, y es el real |
| Test `PerfilFakeTest.java` | Modificado (de D) | Dos líneas: el import y la clase esperada |
| `reevaluacion/ReevaluacionService.java`, `reevaluacion/ReevaluadorReserva.java` | Modificados (de D) | Sin `@Lazy` en `ReasignacionService`: ya tiene la real (decisión 0017 de D, punto 11). El de `NochePublicaService` quedó, y A lo quitó en el MR !32 |
| Test `ReevaluacionTransaccionTest.java` | Modificado (de D) | Un test le pide a `reintentar` que no haga nada: la real reasignaría al equipo que el fake informa operativo |
| Test `ArranqueTest.java`, comentario de la reevaluación | Modificado (de D) | Dice que el `@Lazy` que queda es el de `NochePublicaService`. A lo quitó en el MR !32, y hoy el comentario dice que se inyectan sin `@Lazy` |
| Tests `@SpringBootTest` de `cierre/` y `reasignacion/` | Modificados | `reevaluacion.cron=-`: la tarea horaria no toca sus reservas (decisión 0017 de D, punto 12) |
| Tests `reasignacion/` | Nuevos | Sección 13 |
| `docs/decisiones/0018-reasignacion.md` | Nuevo | Decisiones de esta tarea |
| `docs/contratos/interfaces-observaciones.md` | Modificado (de D) | "Adiciones (decisión 0018)", la fila del fake, el estado de la 0015 y, en las adiciones de la 0017, la viñeta del `@Lazy` |
| `docs/decisiones/0002`, `0003`, `0004`, `0006-clientes`, `0015` | Modificados | Pasan a `aceptada (MR !N)`; la 0015 también actualiza lo del endpoint de inasistencias |
| `docs/integrantes/b/06-cierre-sesion.md` | Modificado | Sección 17: el endpoint de inasistencias ya existe |

## 6. Explicación del código

- **`EventoEquipoController`.** Existe para que ms-equipamiento tenga dónde avisar. Lo llama `ReintentoEventosTarea`. Solo valida y le pasa `equipoId` al servicio: la decisión no depende del `estadoNuevo` del cuerpo, porque el evento puede llegar tarde. Si sale una excepción, responde el manejador de commons.
- **`ReasignacionServiceImpl.procesarEquipoNoOperativo(equipoId)`.** Lo llama el controller, y también la reevaluación de D, cuando ms-equipamiento informa que un equipo con reservas futuras no está operativo. Recorre `futurasActivasDeEquipo`, procesa cada una, llama a `quitarEquipo` y, si hubo una falla al guardar, lanza una excepción al final. No corta el recorrido: cada reserva es independiente (§8).
- **`ReasignacionServiceImpl.reintentar(reserva)`.** Lo llama la reevaluación para las pendientes. Si el turno ya empezó no hace nada, y nunca llama a `quitarEquipo`.
- **`decidir` (privado).** Es la parte sin transacción: pregunta el estado del equipo y le pide el equivalente al selector. El `catch` de `RuntimeException` es deliberadamente amplio: cualquier falla significa "no se sabe". Devuelve una de cuatro acciones: `REASIGNAR`, `CANCELAR`, `DEJAR_PENDIENTE` o `NO_TOCAR`.
- **`aplicar` (privado).** Corre dentro de `TransactionTemplate`. Relee la reserva y compara estado, equipo y franja con lo que se leyó al principio. Si sigue igual, pasa a reacomodo si hace falta, aplica la acción, avisa y guarda. Con `TransactionTemplate` y no `@Transactional`, porque un método de la misma clase no pasaría por el proxy.
- **`SelectorEquivalente.elegir(reserva, tipoOriginal)`.** Lo llama solo el servicio. Pide la categoría al catálogo y los candidatos a ms-equipamiento, y por cada uno mira reservas, noches y, recién al final, ms-socios: con un candidato ocupado no se hace una llamada remota en vano. **No atrapa nada,** a propósito.
- **`AptitudDeCategoria.de(categoria)`.** Un `switch` como expresión: si alguien agrega una categoría, no compila hasta decidir qué aptitud le toca.

## 7. Flujo de ejecución

**Un daño en ms-equipamiento, con equivalente:**

```mermaid
sequenceDiagram
    participant T as ReintentoEventosTarea (ms-equipamiento)
    participant C as EventoEquipoController
    participant S as ReasignacionServiceImpl
    participant E as EquipamientoClient
    participant SE as SelectorEquivalente
    participant DB as ReservaConsultas / ReservaComandos
    participant N as NochePublicaService (A)
    T->>C: POST /internal/eventos/equipos-no-operativos + token de servicio
    C->>S: procesarEquipoNoOperativo(3)
    S->>DB: futurasActivasDeEquipo(3)
    loop por cada reserva
        S->>E: obtenerEquipo(3)
        S->>SE: elegir(reserva, TELESCOPIO)
        SE-->>S: Dobson B, vacío o excepción
        Note over S,DB: una transacción por reserva
        S->>DB: buscarPorId (relectura)
        S->>S: pasarAReacomodo y reasignar, y aviso
        S->>DB: guardar
    end
    S->>N: quitarEquipo(3)
    S-->>C: sin excepción
    C-->>T: 202
```

No pasa por el Gateway: no enruta `/internal/**` (plan 2.2). Si `elegir` responde vacío, en lugar de `reasignar` va `cancelar(EQUIPO_NO_DISPONIBLE)`. Si lanza una excepción, solo se guarda el pase a reacomodo, sin aviso, y el evento responde 202 igual. Si falla `quitarEquipo`, responde 5xx.

**Desde la reevaluación de D, una vez por hora:** `reintentar(reserva)` hace el mismo camino de cada vuelta del `loop`, sin evento y sin `quitarEquipo`.

## 8. Interacciones

| Con | Qué se pide | Token | Si falla |
|---|---|---|---|
| ms-equipamiento → este endpoint | Aviso de equipo no operativo | Servicio | — |
| ms-equipamiento `GET /internal/equipos/{id}` | Estado y tipo del equipo original | Evento: el JWT de servicio del pedido. Reevaluación: el de `club-servicio` | REACOMODO_PENDIENTE |
| ms-equipamiento `GET /internal/equipos?tipo=&aptitud=&estado=OPERATIVO` | Candidatos (C.4) | Igual | REACOMODO_PENDIENTE |
| ms-socios `GET /internal/socios/{sub}/elegibilidad` | ¿Habilitado para ese candidato? | Igual. **Por eso no se llama dentro del pedido de un socio:** ms-socios respondería 403 para otro `sub` | REACOMODO_PENDIENTE. Hasta el MR !38 de A, sin perfil `fake`, siempre, porque no había bean. Desde ese MR, solo si ms-socios no responde |
| `NocheConsultas` (A) | ¿El candidato está en una noche? (R17) | — | REACOMODO_PENDIENTE. Desde el MR !32 de A tiene la real, que consulta la base |
| `NochePublicaService.quitarEquipo` (A) | R20 | — | 5xx, y ms-equipamiento reintenta. Desde la A.3 (MR !66, decisión 0028, punto 11), `quitarEquipo` aplica R20 y lanza solo si falla alguna noche. Hasta entonces era la versión acotada del MR !32, que lanzaba con cualquier noche PROGRAMADA sin terminar (decisión 0019). Desde la decisión 0029 se llama solo si el equipo sigue sin estar operativo (documento 09) |
| PostgreSQL | Lee y guarda por las interfaces de D | — | Se deshace esa reserva, siguen las demás, y al final 5xx |

## 9. Persistencia

No hay entidades ni columnas nuevas. Se usa `Reserva` de D (`estado`, `estadoAnterior`, `equipoId`, `motivoCancelacion`, y el último aviso). No se guarda `eventoId` (A.3): repetir el evento es seguro porque las reservas ya resueltas dejan de aparecer en `futurasActivasDeEquipo` de ese equipo.

Una transacción por reserva, con `TransactionTemplate`. Dentro de ella la entidad la sigue JPA, y por eso el aviso que registra `AvisoService` se guarda con ella.

## 10. Validaciones y reglas

| Regla | Dónde | Cómo |
|---|---|---|
| Rol SERVICIO (A.3) | `EventoEquipoController` | `@PreAuthorize` |
| Campos del evento | `EventoEquipoPedido` | `@NotNull` en los cinco |
| Mismo tipo, apto y operativo (C.4) | `SelectorEquivalente.elegir` | `buscarOperativos(tipoOriginal, aptitud)` |
| Categoría a aptitud (A.2) | `AptitudDeCategoria.de` | `switch` |
| R17: libre de reservas y noches | `SelectorEquivalente.estaLibre` | Sin contar a la reserva misma |
| Habilitación (C.4) | `SelectorEquivalente.socioHabilitado` | Con la de ese candidato |
| Menor id (proceso C, paso 6) | `SelectorEquivalente.elegir` | El primero que sirve, en el orden que garantiza A.3 |
| No se decide sin datos (§8) | `ReasignacionServiceImpl.decidir` | `catch` de `RuntimeException` → `DEJAR_PENDIENTE` |
| Transiciones (§11; 0008) | State, por `pasarAReacomodo`, `reasignar` y `cancelar` | El servicio no asigna el estado |
| No repetir el pase a reacomodo (0008.9) | `ReasignacionServiceImpl.aplicar` | Mira `getEstado()` antes |
| Solo reservas futuras (R16) | `esFutura`, con el `Clock` | `inicio > ahora`, estricto |
| Aviso (proceso C, paso 6) | `ReasignacionServiceImpl.aplicar` | Solo al reasignar o cancelar |

## 11. Manejo de errores

| Caso | Excepción | HTTP | `codigo` |
|---|---|---|---|
| Sin token o token inválido | Del filtro de seguridad | 401 | `NO_AUTENTICADO`, desde el MR !50 de D (tarea D.1; decisión 0011, punto 5). Antes salía sin cuerpo |
| Falta un campo, enum inválido, JSON mal formado | De Spring | 400 | `VALIDACION` |
| Rol que no es SERVICIO | `AccessDeniedException` | 403 | `PROHIBIDO` |
| Falla una consulta de la elección | La atrapa `decidir` | **202** | La reserva queda en REACOMODO_PENDIENTE |
| Falla `quitarEquipo` en alguna noche (decisión 0028, punto 11) | La de A (`IllegalStateException`). Hasta el MR !66, la `UnsupportedOperationException` de la versión acotada (decisión 0019, punto 3) | 500 | `ERROR_INTERNO` |
| No se puede saber el estado del equipo antes de `quitarEquipo` (decisión 0029) | La de `EquipamientoClient` (`ServicioNoDisponibleException`) | 503 | `SERVICIO_NO_DISPONIBLE` |
| Falla el guardado de una reserva, incluido un conflicto de versión (desde el MR !35 de D) si la reserva sigue esperando en ese equipo | `IllegalStateException`, al final | 500 | `ERROR_INTERNO` |
| Conflicto de versión, y la otra corrida ya resolvió la reserva (decisión 0027, documento 12) | Ninguna: se relee y se registra INFO | **202** | — |

Ejemplo del 400:

```json
{
  "type": "https://club-astronomico.local/errores/validacion",
  "title": "Datos de entrada inválidos",
  "status": 400,
  "detail": "Hay datos inválidos en el pedido",
  "instance": "/internal/eventos/equipos-no-operativos",
  "codigo": "VALIDACION",
  "errores": [{ "campo": "equipoId", "mensaje": "El equipo es obligatorio" }]
}
```

Con el 202 no hay cuerpo. Con cualquier otra respuesta, ms-equipamiento deja el evento pendiente y lo reintenta en la vuelta siguiente, sin límite de intentos.

Un 409 del State dentro de `aplicar` no debería ocurrir, porque se relee y se mira el estado. Si pasara, se trata como una falla al guardar.

## 12. Seguridad

- **Endpoint interno:** rol SERVICIO, que tiene solo el cliente `club-servicio`. El Gateway no enruta `/internal/**`, pero igual se exige el JWT (defensa en profundidad, plan 2.2).
- **Nunca corre dentro del pedido de una persona** (decisión 0015, punto 13). `TokenInterceptor` reenvía el JWT del pedido en los `GET`: con el de un socio, ms-socios respondería 403 al consultar a otro socio.
- **En el evento,** el JWT del pedido ya es el de `club-servicio`, así que eso es lo que se reenvía. **En la reevaluación** no hay persona, y `TokenInterceptor` pide el de servicio.
- **`@Valid` se evalúa antes que el rol,** como en los demás controllers: un token sin SERVICIO con un cuerpo inválido recibe 400 y no 403. No se ve ningún dato.

## 13. Pruebas

Comando: `cd ms-observaciones && ./mvnw test` (con Docker corriendo, por Testcontainers). Resultado al cerrar la tarea: **776 tests, 0 fallos**. Eran 683 antes de esta tarea, así que son **93 nuevos**. Después de traer develop, con la reevaluación de D: **875 tests, 0 fallos**. Con develop al 09/11/2026, después de los MR !35, !38 y !58: **1101 tests, 0 fallos**.

| Test | Cantidad | Tipo | Qué prueba |
|---|---|---|---|
| `ReasignacionServiceImplTest` | 34 | Unitario, `Clock` fijo | Reasignar, cancelar y dejar pendiente desde cada estado; el aviso antes de guardar; cada falla de consulta; el equipo que volvió; la reserva que cambió mientras se consultaba; `quitarEquipo` que falla; `reintentar` en el inicio exacto y un segundo antes |
| `SelectorEquivalenteTest` | 19 | Unitario, con mocks | **El equivalente en una noche;** otra reserva; sin habilitación; orden; que no se cuente a la reserva misma; socio suspendido; los dos ejemplos de C.4, con `FakeSociosClient`; que una falla sale sin probar el siguiente |
| `EventoEquipoControllerTest` | 18 | `@WebMvcTest` | El JSON de A.3, cada rol, 401, cada campo faltante y los 5xx |
| `ReasignacionPersistenciaTest` | 10 | PostgreSQL | El pase a reacomodo y la cancelación van juntos; el aviso queda guardado; R17 con una reserva real; repetir el evento; si una falla, la otra queda guardada; una cancelación mientras se consulta no se pisa |
| `EventoEquipoFlujoTest` | 7 | HTTP y PostgreSQL | El endpoint de punta a punta dentro del servicio, con Swagger |
| `AptitudDeCategoriaTest` | 4 | Unitario | El mapeo |
| `EventoSinBeansDeATest` | 1 | Sin perfil `fake` | Temporal: 202 y la reserva en REACOMODO_PENDIENTE. Esperaba 500 hasta que A lo cambió en el MR !32. **Lo borró A en el MR !38,** con el `SociosClient` real |
| `ArranqueTest`, `PerfilFakeTest` | Cambian 3 líneas | Contexto completo | Con y sin el perfil `fake`, el único `ReasignacionService` es el real |

Los casos que los fakes no permiten se prueban con mocks: `FakeNocheConsultas` siempre dice que el equipo está libre, y `FakeEquipamientoClient` nunca tiene un equipo roto.

**Comprobación de que los tests detectan errores:** rompí el código a propósito de 31 maneras y restauré cada archivo. Todas las detectó algún test.

| Dónde | Cambios |
|---|---|
| `SelectorEquivalente` y el mapeo (10) | No excluir a la reserva misma; no mirar noches; no mirar reservas; ignorar `habilitado`; pedir una habilitación nula; exigir R1; cambiar el mapeo; tragar la falla y seguir; sacar cada `@Lazy` |
| `ReasignacionServiceImpl` (16) | Sin relectura; no comparar equipo, franja o turno empezado; sin transacción; una falla que cancela; no atrapar la falla; pasar siempre a reacomodo; no mirar si el equipo volvió; saltear también las pendientes; `quitarEquipo` antes; ignorar las fallas; sin aviso; guardar antes de avisar; borde del inicio inclusivo; sin `@Lazy` |
| `EventoEquipoController` (5) | Sin `@PreAuthorize`; permitir SOCIO; sin `@Valid`; responder 200; no procesar |

Las mutaciones de `@Lazy` se hicieron antes de los MR !32 y !38 de A. Hoy no queda ningún `@Lazy` en ms-observaciones.

**Un límite de esas pruebas:** sacar el `TransactionTemplate` solo lo detectan los unitarios, que cuentan las transacciones sobre un mock. Los tests contra PostgreSQL no lo distinguen, porque el `save` final también es atómico.

**Lo que NO se probó:**
- **Nada con `docker compose`:** ni ms-equipamiento real llamando a este endpoint, ni el token real de `club-servicio`, ni el JSON de punta a punta entre los dos servicios. Los dos lados usan el JSON del contrato. **Resuelto con la colección del proceso C (documento 08, sección 13):** ms-equipamiento llamó a este endpoint con el token real de `club-servicio` en cuatro eventos. Uno de ellos quedó pendiente con ms-observaciones detenido y se entregó en el intento 8, cuando el servicio volvió.
- **Etapa 7 del plan 8.2 completa:** "daño en un cierre → reserva futura reasignada y avisada" necesitaba los clientes reales de A, que ya están (MR !32 y !38). **Probada de punta a punta con la colección del proceso C (documento 08, sección 13).** La reasignación al equivalente, con su aviso, se probó con un daño directo. El daño de un cierre se probó en el caso sin equivalente: la reserva futura quedó CANCELADA con `EQUIPO_NO_DISPONIBLE`. También se probó que un equivalente que está en una noche programada no se usa. Con el perfil `fake`, `FakeEquipamientoClient` nunca tiene un equipo roto.
- **`SociosClient` real:** al cerrar la tarea no existía. **Resuelto en el MR !38 de A:** existe `SociosClientImpl`, y lo prueba A (`SociosClientImplTest`); mis tests de la reasignación siguen usando `FakeSociosClient` o mocks. `NocheConsultas` y `NochePublicaService` reales llegaron con el MR !32 de A: las prueba A, y `EventoSinBeansDeATest` pasaba con ellas hasta que A lo borró en el MR !38. En mis tests, la versión acotada de `quitarEquipo` se simula con una excepción.
- **La llamada desde la reevaluación, con mis tests:** `reintentar` se prueba llamándolo directamente. La llamada desde la reevaluación la prueba `ReevaluacionTransaccionTest` de D, con un spy sobre la real.
- **Dos corridas concurrentes de verdad.** La relectura se prueba metiendo el cambio en medio de la consulta, en un solo hilo. El caso entre la relectura y el commit sale de razonar el código; desde el MR !35 de D lo cubre `@Version`.

## 14. Configuración

- **Dependencias:** ninguna nueva. club-commons 1.1.0.
- **Parámetros, variables de entorno y puertos:** ninguno nuevo.
- **Comandos:** `cd ms-observaciones && ./mvnw test`.

## 15. Integración con el resto

**Ofrece:**

| A quién | Qué |
|---|---|
| ms-equipamiento | `POST /internal/eventos/equipos-no-operativos` (A.3; `docs/contratos/eventos.md`) |
| D | `procesarEquipoNoOperativo(equipoId)`: **lanza una excepción** si falla `quitarEquipo` o si una reserva no se pudo guardar. `reintentar(reserva)`: no lanza por una consulta que falla, y no hace nada si el turno ya empezó |

**Usa:** `ReservaConsultas`, `ReservaComandos`, `Reserva` y `AvisoService` de D; `CatalogoService` de C; `SociosClient`, `NocheConsultas` y `NochePublicaService` de A; `EquipamientoClient` de B.

**Pendiente de otras:**

| Quién | Qué |
|---|---|
| A | **Resuelto en el MR !38:** al integrar `SociosClient`, quitó su `@Lazy` y su `TODO` en `SelectorEquivalente` y borró `EventoSinBeansDeATest`. Los `@Lazy` de `NocheConsultas` y `NochePublicaService`, y la excepción de "R20 no implementada" en `quitarEquipo`, ya están en el MR !32 (decisión 0019) |
| D | Revisar las líneas de sus archivos y el contrato. La reevaluación ya llama a `reintentar` para las pendientes, atrapa la excepción de `procesarEquipoNoOperativo` y cancela por R16 las que llegan al turno. Llama a `reintentar` fuera de toda transacción desde el MR !31 (sección 17) |
| C | Nada: `buscarObjeto` ya existía |

## 16. Relación con el enunciado

- **Proceso de negocio que cruza servicios:** ms-equipamiento avisa y ms-observaciones reasigna, consultando a ms-socios (proceso C).
- **Colaboración real entre servicios, con consistencia eventual explicada:** cada servicio cambia sus datos, y el aviso se reintenta hasta recibir un 2xx.
- **Resiliencia:** si un servicio no responde, la reserva queda en un estado definido y nunca se cancela por falta de datos.
- **Keycloak y roles:** endpoint interno solo con rol SERVICIO, y el JWT se exige aunque el Gateway no lo enrute.
- **Patrón State:** todas las transiciones van por los métodos de `Reserva`.
- **Errores coherentes y OpenAPI:** el ProblemDetail de commons, y el endpoint en Swagger, marcado como interno.

## 17. Limitaciones y pendientes

- **La reevaluación horaria de D ya retoma las reservas en REACOMODO_PENDIENTE.** El evento responde 202 y queda entregado, así que ms-equipamiento no lo vuelve a mandar. En cada pasada, D llama a `reintentar` con las pendientes futuras, y cancela por R16, con motivo EQUIPO_NO_DISPONIBLE, las que llegaron al turno sin reasignar (decisión 0017 de D, proceso B, paso 5).
- **Resuelto en el MR !31 de D: `reintentar` se llama fuera de toda transacción.** La reevaluación lee la reserva sin transacción y, si sigue en REACOMODO_PENDIENTE, llama a `reintentar` ahí mismo; B la relee por su id en su propia transacción (decisiones 0017, punto 4, y 0018, punto 6). El contrato quedó con un solo texto, y `ReevaluacionTransaccionTest` verifica que no hay transacción abierta. Antes, D la llamaba dentro de la transacción de cada reserva, y eso tenía dos problemas:
  - **La conexión a la base quedaba tomada durante las consultas remotas.** No era que se agotaran las conexiones: la reevaluación corre en un solo hilo y usa una sola a la vez. Pero `decidir` consultaba a ms-equipamiento, al catálogo y a ms-socios con la transacción de D abierta, y la conexión a PostgreSQL quedaba retenida mientras esperaba, hasta 33,5 s por llamada (documento 05). El punto 6 pone las consultas afuera de la transacción justamente para evitarlo.
  - **La relectura no protegía.** El `TransactionTemplate` de `aplicar` se sumaba a la transacción de D, y `buscarPorId` devolvía la misma instancia que JPA ya tenía en memoria. `sigueIgual` comparaba la reserva consigo misma, así que no detectaba un cambio guardado mientras se consultaba (por ejemplo, que el socio la canceló), y el guardado final lo pisaba.
- **Resuelto en el MR !38 de A: sin el perfil `fake`, las reservas ya no quedan en REACOMODO_PENDIENTE solo porque falta `SociosClient`.** `SelectorEquivalente` consulta la elegibilidad con `SociosClientImpl` (decisión 0021), así que la reasignación reasigna o cancela; una reserva queda pendiente solo si una consulta falla de verdad (dominio §8). A borró `EventoSinBeansDeATest` en ese MR. Desde el MR !32, `NocheConsultas` y `quitarEquipo` ya tenían la real. Antes del MR !38, en el compose la reasignación no reasignaba nada, y antes del MR !32 todo evento daba 5xx. **Probado de punta a punta con la colección del proceso C (documento 08, sección 13):** en el compose, la reasignación reasignó al equivalente y canceló con `EQUIPO_NO_DISPONIBLE` cuando no lo había, consultando a ms-socios de verdad.
- **Resuelto en el MR !38 de A: el `@Lazy` temporal en `SociosClient`.** `SelectorEquivalente` lo inyecta sin `@Lazy`, y `ArranqueTest` exige, sin el perfil, un solo `SociosClientImpl`. Los de `NocheConsultas` y `NochePublicaService` los quitó en el MR !32. Ya no queda ningún `@Lazy` en el código de ms-observaciones.
- **Resuelto en el MR !66 de A (A.3, decisión 0028): con la versión acotada de `quitarEquipo`, un equipo en una noche PROGRAMADA que todavía no terminó (`fin > ahora`, decisión 0019, punto 4) daba 5xx hasta que existiera R20.** Desde la A.3, el evento responde 202 y la noche pierde el equipo (documento 09, con el test `EventoEquipoNocheTest` y el recorrido 8 de la colección). Entre el MR !58 de A (crear noches) y la A.3, dañar un equipo de una noche PROGRAMADA dejaba el evento reintentándose en cada vuelta; las reservas se procesaban igual.
- **Resuelto en el MR !35 de D: `@Version` en `Reserva`.** Si la reserva cambia entre la relectura y el commit, el guardado falla por versión en lugar de pisar el otro cambio (decisión 0020, punto 6). Cuenta como una falla al guardar: con el evento, ms-equipamiento lo reintenta; desde la reevaluación, la reserva se reintenta en la pasada siguiente. El código de la reasignación no cambió. **Observado con la colección del proceso C (documento 08, sección 17): el evento recibe un 500 cuando la reevaluación procesa el mismo equipo en el mismo segundo.**
  - **Por qué coinciden:** las dos tareas arrancan en el segundo 0 de cada minuto en el perfil `demo`.
  - **Qué pasa:** gana una sola corrida. Si pierde el evento, `procesarEquipoNoOperativo` termina con `IllegalStateException`, y ms-equipamiento recibe un 500 aunque la reserva ya quedó resuelta por la otra corrida.
  - **Consecuencias:** los datos quedan bien y el reintento se entrega en el minuto siguiente. Queda un 500 falso, un minuto más de demora y, en el log, un aviso que no se guardó.
  - **Resuelto en la rama `fix/b-reasignacion-concurrencia` (decisión 0027, documento 12, revisora D):**
    - después de un conflicto de versión, la reserva se relee: si la otra corrida ya la resolvió, no es una falla y el evento responde 202;
    - el aviso va después de guardar y de un `flush`, así que el conflicto salta antes del aviso y no queda una línea de un aviso que no se guardó.
    - Lo prueba `ReasignacionPersistenciaTest.dosCorridasALaVezGanaUnaYLaOtraTerminaSinFalla`, con dos corridas reales contra PostgreSQL.
- **ms-equipamiento espera la respuesta 3 s como máximo.** Con ms-socios caído, procesar tarda más: corta y reintenta aunque el procesamiento siga, y puede haber dos corridas a la vez sobre el mismo equipo. Es seguro por la relectura y, desde el MR !35 de D, también en la ventana entre la relectura y el commit, porque la segunda corrida que guarda falla por versión. Con ms-socios detenido, el evento no se entrega hasta que vuelve: es una limitación conocida, explicada en el documento 09 (4.8 y sección 17), con el ajuste propuesto.
- **Mientras se consulta, la reserva figura con su estado anterior.** Pasa a REACOMODO_PENDIENTE al final. Un socio que la mire en esos segundos no ve que está en reacomodo. Si la cancela o la modifica, la relectura lo detecta.
- **Un JSON que este endpoint rechace queda reintentándose para siempre,** porque ms-equipamiento no tiene límite de intentos. Hoy no puede pasar: el JSON sale siempre de `EventoEquipoDTO`.
- **Dos copias del mapeo de categoría a aptitud:** `AptitudDeCategoria` y `ReservaService.esApto`. Si cambia A.2, hay que cambiar las dos.
- **El aviso de reasignación nombra al equipo, pero no dice por qué cambió.** El mensaje se reemplaza en cada aviso, igual que en el resto de las reservas.
- **Un equipo que vuelve a estar operativo no revierte nada:** las reservas ya reasignadas quedan en el equipo nuevo. El dominio no pide otra cosa.
- **Resuelto en el MR !50 de D (tarea D.1) y en mi MR !55: el 401 sale con ProblemDetail.** Con D.1, `SeguridadConfig` usa las respuestas 401 y 403 de commons (decisión 0011, punto 5), y el 401 lleva `codigo` `NO_AUTENTICADO`. Mi MR !55 hizo lo mismo en ms-equipamiento, que es el otro lado del evento, y agregó a `EventoEquipoControllerTest.sinTokenEs401` la verificación del `codigo`.
- **Plan 10.1, fila 19.** Sigue como "Pendiente" en `docs/plan-v2.md`, aunque los MR !28 y !33 están fusionados y el MR !38 completó la integración con ms-socios. Falta actualizarla; no se hace acá porque esta tarea solo toca la sección 17.
- **Datos de prueba coherentes (plan 3): verificado sobre develop el 09/11/2026.** Los ids de los equipos coinciden en todas las fuentes:
  - `data.sql` de ms-equipamiento: 1 telescopio principal (AMBAS, AVANZADA), 2 refractor (PLANETARIA, BASICA), 3 Dobson A y 4 Dobson B (CIELO_PROFUNDO, BASICA), 5 cámara (CIELO_PROFUNDO, AVANZADA);
  - plan 2.8: la misma tabla, con los mismos ids y atributos;
  - Anexo C.4: Dobson A (3), Dobson B (4) y telescopio principal (1, AMBAS), los tres con el mismo id que en `data.sql`;
  - tabla de equipos del README: los mismos cinco ids y atributos, y en la sección de la colección, refractor (2) y Dobson A (3);
  - colección E2E `docs/pruebas/proceso-a/`: el entorno `demo.yml` define `equipoPrincipal` = 1, `equipoRefractor` = 2 y `equipoDobsonA` = 3, y `00-preparacion/03-equipos` comprueba aptitud, estado y habilitación de los tres contra `GET /api/equipos`; `02-manual/02-v9-traceid` espera `/internal/equipos/3`. La colección `docs/pruebas/socios-publicos/` no usa equipos.
  - Los equipos 4 y 5 no los usa ninguna colección. El 4 es el equivalente de la reasignación en el ejemplo de C.4.
