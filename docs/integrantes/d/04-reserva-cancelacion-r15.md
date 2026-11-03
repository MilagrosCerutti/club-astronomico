# 04 · R15: consultar y cancelar reservas
Autora: Valentina Bolaño (D) · MR: !21 y !22 (punto 5 de la decisión 0014) · Estado: implementado y probado contra fakes (sin integrar: falta el `SociosClient` real de A; el endpoint de inasistencias de ms-socios ya existe, MR !25) · Decisiones: `docs/decisiones/0014-consulta-y-cancelacion-reservas.md` · Contrato: `docs/contratos/interfaces-observaciones.md`

> **Actualizado por la decisión 0020 (documento 06):** `cancelar` ya no tiene `@Transactional`: la llamada a ms-socios corre sin transacción, y la cancelación se guarda al final con un solo `save`. Lo que sigue describe la versión original de esta tarea.

## 1. Objetivo funcional

Una vez que un socio tiene un turno, necesita poder verlo y, si no va a ir, liberarlo para que otro lo use. Esta tarea agrega esas dos cosas:

- **Consultar:** el socio ve sus propias reservas, y no las de los demás. Instructores y comisión ven todas.
- **Cancelar:** el socio cancela su propia reserva, siempre que el turno no haya empezado.
- **Cancelar sobre la hora:** si faltan menos de 3 h, otro socio ya casi no puede aprovechar el turno, así que cuenta como una falta. No cuenta si el clima ya venía mal o si el equipo se rompió y todavía no se reasignó: en esos casos el socio no tiene la culpa.
- **Si ms-socios no responde cuando hay que registrar la falta,** no se cancela nada y el socio recibe un error claro. Puede volver a intentarlo sin que la falta se cuente dos veces.

Crear y modificar reservas es la tarea 3, y la reevaluación horaria, la tarea 5.

## 2. Relación con el dominio

- **R15:** un socio solo cancela sus propias reservas, y solo antes de que empiecen. Cancelar con menos de 3 h cuenta como inasistencia, salvo con la advertencia CLIMA_DESFAVORABLE o en REACOMODO_PENDIENTE.
- **R4:** la fecha de la inasistencia es el inicio del turno. La decisión 0012, punto 6, aclara que la cancelación tardía cuenta para R4 igual que una inasistencia del cierre.
- **Dominio §8:** si ms-socios no responde durante una cancelación tardía, 503 y la reserva queda como estaba. La llamada remota es idempotente por reserva, así que se puede reintentar.
- **Dominio §9:** la matriz de permisos (consultar: SOCIO las propias, INSTRUCTOR y COMISION todas; cancelar: solo SOCIO, las propias) y la autorización por propiedad: el rol SOCIO no alcanza, se compara el `sub` del token con el dueño de la reserva.
- **Dominio §11:** las filas "CONFIRMADA o CONDICIONAL → CANCELADA" y "REACOMODO_PENDIENTE → CANCELADA", cuando cancela el socio. CANCELADA y FINALIZADA son finales: 409.
- **Plan:** C.3 (cancelar antes del inicio; la llamada remota va primero), A.4 (códigos), A.5 (rutas y `ReservaDTO`), A.6 (`SociosClient`, métodos de `Reserva`), A.7 (`reservas.cancelacion-tardia-horas`), 2.1 (reserva ajena, 403) y 2.2 (`registrarInasistencia` usa siempre el token de servicio).
- **Proceso:** no es un paso de los procesos A a D. Completa la reserva que crea el proceso A.

## 3. Responsabilidad arquitectónica

El plan 2.6 y 3 me asignan el paquete `reserva/` y la fila "`reserva` (proceso A, R15)". La responsabilidad se reparte como dice el dominio §5 para R15: ms-observaciones controla la propiedad y decide si la cancelación es tardía, porque las reservas son suyas; ms-socios registra la inasistencia y aplica la sanción, porque los socios son suyos (R4). ms-observaciones no sabe cuántas faltas tiene el socio, ni ms-socios qué es una reserva: solo recibe su id.

`ReservaService` usa `SociosClient`, una flecha que ya existe en el grafo del plan 1, y los métodos de `Reserva`. El State decide si se puede cancelar en cada estado; el servicio decide el plazo y la penalidad, que necesitan el `Clock` (decisión 0008, punto 6, y documento 02, sección 10).

**Qué no le corresponde a esta tarea:**
- El `SociosClient` real y el endpoint de inasistencias de ms-socios: son de A. Esta tarea programa contra la interfaz. Lo único que toca en `cliente/socios`, el paquete de A y con su OK, es `SocioNoEncontradoException`, el `@throws` de `SociosClient` y `FakeSociosClient` (decisión 0014, punto 5).
- El cierre de sesión y la reasignación: son de B.
- Asignar la advertencia CLIMA_DESFAVORABLE: es de la tarea 5. Acá solo se lee.
- Cancelar por CLIMA, NO_VIABLE o EQUIPO_NO_DISPONIBLE: lo hacen la tarea 5 y B.
- Aplicar en `SeguridadConfig` el fragmento de commons 1.1.0 (decisión 0011): va en otro MR. Hasta entonces, el 401 de ms-observaciones sale sin ProblemDetail.

## 4. Decisiones de diseño

Las que no están en el dominio ni en el plan están en la decisión 0014, con estado "aceptada". El punto 5 lo aceptó A.

### 4.1 Orden de los controles

El primer control que falla define el error.

| # | Al cancelar | Respuesta si falla |
|---|---|---|
| 1 | Rol SOCIO (`@PreAuthorize`) | 403 `PROHIBIDO` |
| 2 | La reserva existe | 404 `RESERVA_NO_ENCONTRADA` |
| 3 | Es del socio | 403 `PROHIBIDO` |
| 4 | El estado permite cancelar por `SOCIO` | 409 `TRANSICION_INVALIDA` |
| 5 | El turno no empezó | 422 `R15_FUERA_DE_PLAZO` |
| 6 | Si es tardía y no está exenta, registrar la inasistencia | 503 `SERVICIO_NO_DISPONIBLE`, o 404 `SOCIO_NO_ENCONTRADO` |
| 7 | Cancelar y confirmar la transacción | — |

| # | Al consultar por id | Respuesta si falla |
|---|---|---|
| 1 | Rol SOCIO, INSTRUCTOR o COMISION (`@PreAuthorize`) | 403 `PROHIBIDO` |
| 2 | La reserva existe | 404 `RESERVA_NO_ENCONTRADA` |
| 3 | Es del socio, salvo que tenga INSTRUCTOR o COMISION | 403 `PROHIBIDO` |

### 4.2 El estado antes de llamar a ms-socios

| Decisión | Alternativas | Elegida y por qué |
|---|---|---|
| 409 antes de la llamada remota | a) Comparar el estado en el servicio; b) cancelar primero y confiar en el rollback | **`Reserva.verificarCancelable(motivo)`,** que le pregunta al State sin cambiar nada, como `verificarModificable`. Sin esto, cancelar una CANCELADA a menos de 3 h registraría una inasistencia antes del 409. a) repite una regla del State; b) deja el objeto cancelado durante la llamada, y C.3 pide que lo remoto vaya primero. Decisión 0014, punto 1 |
| 409 antes que R15 | R15 primero | **El 409 primero,** el mismo criterio que al modificar: una reserva FINALIZADA, cuyo turno ya pasó, dice cuál es el problema real, y no que está fuera de plazo |

### 4.3 Plazo y cancelación tardía

| Decisión | Alternativas | Elegida y por qué |
|---|---|---|
| Plazo | Permitir cancelar en el instante exacto del inicio | **Con `ahora >= inicio`, R15.** Desde el inicio la sesión se puede cerrar, y es el mismo borde que "futura" (`inicio > ahora`). El mínimo de 2 h vale solo para modificar. Decisión 0014, punto 7 |
| Borde de "tardía" | Inclusivo, como las ventanas de 24 h de C.9 | **Estricto: `inicio - ahora < 3 h`.** R15 dice "menos de 3 h", y C.9 habla solo de las ventanas de 24 h. A 2 h 59 min es tardía; a 3 h exactas, no. Decisión 0014, punto 8 |
| Qué exime | También otras advertencias | **Solo las dos de R15:** CLIMA_DESFAVORABLE y REACOMODO_PENDIENTE. Una CONDICIONAL, o con otra advertencia, cuenta como inasistencia. Cualquier otra excepción sería una regla propia |
| Dónde va cada cálculo | Todo en el State, o todo en el servicio | **El tiempo en `ValidadorTurno`, que ya tiene el `Clock` y el plazo de modificar; las excepciones en un método privado de `ReservaService`,** leídas antes de cancelar, porque después el estado ya cambió. El State decide transiciones, no penalidades. Decisión 0014, punto 11 |
| El parámetro | Una constante | **`reservas.cancelacion-tardia-horas`** (A.7), en `ReservasProperties`. `reservas.yml` ya lo tiene desde la tarea 1 |

### 4.4 Roles y propiedad

| Decisión | Alternativas | Elegida y por qué |
|---|---|---|
| Varios roles | Dar prioridad a SOCIO | **Con INSTRUCTOR o COMISION ve todas, aunque también tenga SOCIO.** Si no, una persona de la comisión que también es socia no vería todas. Decisión 0014, punto 4 |
| Cancelar con varios roles | Dejar que INSTRUCTOR o COMISION cancelen reservas ajenas | **Cancelar sigue siendo solo del SOCIO dueño, sin importar los otros roles** (dominio §9). `cancelar` no recibe `veTodas`, así que ningún rol puede saltearse el control del dueño |
| Dónde se decide quién ve todas | a) `SecurityContextHolder` en el servicio; b) `@PostFilter` | **`ReservaController` calcula `veTodas` con las constantes de `Roles` y se lo pasa al servicio.** a) es una dependencia oculta, y los tests tendrían que armar un contexto de seguridad; b) trae todas las reservas y filtra en memoria, y no sirve para el 403 de una sola. Decisión 0014, punto 10 |
| 404 antes que 403 al consultar | 403 primero, como en ms-socios | **404 y después 403,** igual que al modificar: el dueño está en la reserva, y para saberlo hay que leerla. Un socio puede deducir qué ids existen, sin ver sus datos. Decisión 0014, punto 9 |

### 4.5 Contrato del endpoint

| Decisión | Alternativas | Elegida y por qué |
|---|---|---|
| Respuesta de la cancelación | 204 sin cuerpo | **200 con `ReservaDTO`,** sin cuerpo en el pedido. El socio ve cómo quedó la reserva sin hacer otro pedido. Decisión 0014, punto 2 |
| Motivo | Recibirlo en el pedido | **Siempre `SOCIO`:** el cliente no puede elegir un motivo que no es suyo |
| Listado | Paginar | **Sin paginar y ordenado por `id`,** como los `GET` del catálogo. A.5 no pide paginación. Decisión 0014, punto 3 |

### 4.6 Fallas de ms-socios

| Decisión | Alternativas | Elegida y por qué |
|---|---|---|
| Orden | Guardar y después llamar | **La llamada remota primero y el cambio local después** (C.3). Si no responde, 503 y la reserva queda como estaba |
| Si responde y falla el guardado local | Compensar | **Reintentar es seguro:** la inasistencia es idempotente por `reservaId` (C.3) |
| 404 de ms-socios | Traducirlo a 422 `R1_SOCIO_NO_HABILITADO`, como al reservar | **No se traduce: 404 `SOCIO_NO_ENCONTRADO` y la reserva queda igual.** R1 controla quién puede reservar, y acá impediría cancelar. Afecta al cliente de socios de A. Decisión 0014, punto 5 |

### 4.7 Sin aviso

| Decisión | Alternativas | Elegida y por qué |
|---|---|---|
| Avisar al socio cuando cancela él | Llamar a `AvisoService` | **No se avisa.** El dominio no lo pide en R15, y el socio ve el resultado en la respuesta. Una reserva cancelada conserva su `ultimoAviso` anterior (por ejemplo, "Tu reserva quedó confirmada"): el estado que vale es el del campo `estado`. Decisión 0014, punto 6 |

### 4.8 Persistencia

| Decisión | Alternativas | Elegida y por qué |
|---|---|---|
| Lecturas nuevas | Agregarlas a `ReservaConsultas` | **En `ReservaRepository`,** porque solo las usa `ReservaService`: agregarlas cambiaría A.6 sin ninguna otra consumidora. Es el mismo criterio que el conteo de R2. Decisión 0014, punto 12 |
| `save` al cancelar | Llamarlo igual | **Sin `save`, igual que `modificar`:** dentro de `@Transactional` la entidad está administrada, y sus cambios se escriben al confirmar la transacción |

### 4.9 Lo que no está literal en el plan

Lo que agregué o decidí sin que el dominio ni el plan lo digan con esas palabras. Se completa al implementar.

| Qué | Por qué se hizo | Alternativa | Paso |
|---|---|---|---|
| `Reserva.verificarCancelable(motivo)` | Decisión 0014, punto 1 | Comparar el estado en el servicio | 3 |
| 200 con `ReservaDTO`, sin cuerpo en el pedido | Decisión 0014, punto 2 | 204 | 4 |
| Listado sin paginar y ordenado por `id` | Decisión 0014, punto 3 | Paginar | 2 |
| Con INSTRUCTOR o COMISION ve todas, aunque tenga SOCIO | Decisión 0014, punto 4 | Dar prioridad a SOCIO | 2 |
| 404 de ms-socios sin traducir | Decisión 0014, punto 5 | 422 R1 | 3 |
| Sin aviso al cancelar | Decisión 0014, punto 6 | Avisar | 3 |
| En el inicio exacto ya no se cancela | Decisión 0014, punto 7 | Permitirlo | 3 |
| 3 h exactas no es tardía | Decisión 0014, punto 8 | Inclusivo | 3 |
| 404 antes que 403 al consultar | Decisión 0014, punto 9 | 403 primero | 2 |
| `veTodas` calculado en el controller | Decisión 0014, punto 10 | `SecurityContextHolder`, `@PostFilter` | 2 |
| El tiempo en `ValidadorTurno` y las excepciones en `ReservaService` | Decisión 0014, punto 11 | Todo en el State | 3 |
| Lecturas por `ReservaRepository` y sin `save` | Decisión 0014, punto 12 | `ReservaConsultas`; `save` explícito | 2 y 3 |

Lo que se decidió al implementar (no estaba en el borrador de esta sección):

| Qué | Por qué se hizo | Alternativa | Paso |
|---|---|---|---|
| Consultas derivadas (`findAllByOrderByIdAsc`, `findBySocioIdOrderByIdAsc`) | Son simples y siguen el mismo nombre que usa el catálogo | `@Query` en JPQL | 2 |
| El método privado `buscar(id)`, que también usa `modificar` | Los tres métodos necesitan el mismo 404 | Repetir el `findById` | 2 |
| `listar` y `consultar` con `@Transactional(readOnly = true)` | Solo leen, como `CatalogoService`, y mapean a DTO dentro de la transacción | `@Transactional` común | 2 |
| `Authentication` como parámetro de los `GET`, además del `Jwt` | Da las autoridades del token. springdoc no lo muestra como parámetro; lo verifica `ArranqueTest` | Leer los roles del JWT a mano | 2 |
| SERVICIO probado como rol no permitido | Es el otro rol del realm que no está en A.5 para estas rutas | Probar solo VISITANTE | 2 y 4 |
| El test de orden modifica una fila antes de leer | Sin `ORDER BY`, PostgreSQL suele devolverla al final, así que el orden de inserción no alcanza. La comprobación 11 de la sección 13 muestra que el test detecta que falte el orden | Confiar en el orden de inserción | 2 |
| `SociosClient` como `@MockitoSpyBean` en `ReservaServiceTransaccionTest` | Sigue siendo el fake, salvo cuando un test lo hace fallar. Los demás tests del archivo necesitan la elegibilidad del fake | `@MockitoBean`, que obliga a simular también la elegibilidad | 3 |
| `ReservaServiceConsultarTest` también cambia la línea del constructor de `ReservasProperties` | Se creó en el Paso 2 y usa el mismo constructor | — | 3 |
| Un cuerpo en el `POST` de cancelación se ignora, sin dar error | El método no declara `@RequestBody`. El motivo sigue siendo `SOCIO`, y lo prueba `cancelarIgnoraUnCuerpoConOtroMotivo` | Rechazarlo con 400 | 4 |
| `SocioNoEncontradoException` la crea D en el MR !22, con el OK de A | El pedido de A sobre el fake y el `@throws` dependen de ella, y la decisión 0013 decía que la escribía A. A la reutiliza en el cliente real. Decisión 0014, punto 5 | Esperar el cliente real de A, sin poder cumplir su pedido | 6 |
| El mensaje es `"No existe el socio " + sub` | Es el mismo de `ElegibilidadService` de ms-socios, para que el `detail` del 404 sea igual en los dos servicios | Un texto propio | 6 |
| `consultarElegibilidad` del fake también lanza la excepción nueva | A pidió que `registrarInasistencia` se comporte igual, y el fake lanzaba la clase madre. El `codigo` no cambia, y al reservar sigue dando 422 R1 | Cambiar solo `registrarInasistencia` | 6 |
| `ReservaCancelacionConFakeTest` guarda la reserva directamente | Por `crear`, un `sub` que el fake no conoce daría R1 y la reserva no existiría | Otro sub, que no probaría el 404 | 6 |
| Ese test usa `MockMvc` | El 404 se ve con su ProblemDetail, pasando por los filtros de seguridad, el controller, el servicio y PostgreSQL | Llamar al servicio directamente, que no prueba el 404 | 6 |

## 5. Estructura de archivos

Rutas de código bajo `ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/` (`…/`); los tests, en el mismo paquete bajo `src/test/java/`.

| Archivo | Nuevo o modificado | Responsabilidad |
|---|---|---|
| `…/reserva/ReservaController.java` | Modificado | `GET /api/reservas`, `GET /api/reservas/{id}` y `POST /api/reservas/{id}/cancelacion`: rol, `sub` del token y `veTodas` |
| `…/reserva/ReservaService.java` | Modificado | `listar`, `consultar`, `cancelar`, `cuentaComoInasistencia` y `buscar` |
| `…/reserva/ReservaRepository.java` | Modificado | Las dos consultas del listado |
| `…/reserva/Reserva.java` | Modificado | `verificarCancelable(motivo)` |
| `…/reserva/ValidadorTurno.java` | Modificado | `validarPlazoParaCancelar` y `esCancelacionTardia` |
| `…/reserva/ReservasProperties.java` | Modificado | `cancelacionTardiaHoras` |
| test `reserva/ReservaServiceConsultarTest.java` | Nuevo | Qué reservas ve cada una |
| test `reserva/ReservaServiceCancelarTest.java` | Nuevo | Plazo, cancelación tardía, excepciones, orden y fallas de ms-socios |
| test `reserva/ReservaListadoRepositoryTest.java` | Nuevo | Filtro por socio y orden contra PostgreSQL |
| test `reserva/ReservaControllerTest.java` | Modificado | Rutas, roles y formato de los errores de los tres endpoints |
| test `reserva/ReservaEstadosTest.java` | Modificado | `verificarCancelable` contra la matriz estado × motivo |
| test `reserva/ValidadorTurnoTest.java` | Modificado | Límites del plazo y de la cancelación tardía |
| test `reserva/ReservaServiceTransaccionTest.java` | Modificado | Cancelar y el 503 con `@Transactional` real |
| test `ArranqueTest.java` | Modificado | El parámetro nuevo y los endpoints en Swagger |
| test `reserva/ReservaServiceCrearTest.java`, `ReservaServiceModificarTest.java` | Modificados | Solo la línea del constructor de `ReservasProperties` |
| `…/cliente/socios/SocioNoEncontradoException.java` | Nuevo (paquete de A, con su OK) | El 404 de ms-socios: hereda de `RecursoNoEncontradoException` |
| `…/cliente/socios/SociosClient.java` | Modificado (paquete de A, con su OK) | `@throws` en los dos métodos, sin cambiar firmas |
| `…/cliente/socios/FakeSociosClient.java` | Modificado (paquete de A, con su OK) | Lanza la excepción en los dos métodos si el `sub` no existe |
| test `cliente/socios/FakeSociosClientTest.java` | Modificado | La excepción, su `codigo` y su mensaje |
| test `reserva/ReservaCancelacionConFakeTest.java` | Nuevo | Cancelación tardía de un `sub` inexistente: 404 y la reserva queda igual |
| `docs/integrantes/d/04-reserva-cancelacion-r15.md` | Nuevo | Este documento |
| `docs/decisiones/0014-consulta-y-cancelacion-reservas.md` | Nuevo | Lo que el plan no define (aceptada) |
| `docs/contratos/interfaces-observaciones.md` | Modificado | "Adiciones (decisión 0014)" |

`reservas.yml` no cambia: ya tenía `cancelacion-tardia-horas` desde la tarea 1.

## 6. Explicación del código

- **`ReservaController.listar` y `consultar`.** Traducen HTTP a una llamada al servicio. Controlan el rol con `@PreAuthorize`, toman el socio del `sub` y calculan `veTodas`. Los llama Spring, por el Gateway.
- **`ReservaController.veTodas`** (privado). Mira si las autoridades del token incluyen `ROLE_INSTRUCTOR` o `ROLE_COMISION`, con las constantes de `Roles`. Existe acá para que el servicio no dependa de Spring Security.
- **`ReservaController.cancelar`.** Controla el rol SOCIO y le pasa al servicio el `id` y el `sub`. No recibe `Authentication`: por eso ningún otro rol puede saltearse el control del dueño.
- **`ReservaService.listar` y `consultar`.** Eligen qué consulta usar según `veTodas`, o comparan el dueño, y mapean a `ReservaDTO`. Los llama el controller.
- **`ReservaService.cancelar`.** Es el corazón de la tarea: los controles en el orden de la sección 4.1, la llamada a ms-socios si corresponde y, recién después, `reserva.cancelar(SOCIO)`. Lo llama el controller.
- **`ReservaService.cuentaComoInasistencia`** (privado). Es R15 en una línea: tardía, sin REACOMODO_PENDIENTE y sin CLIMA_DESFAVORABLE. Se llama antes de cancelar, porque después el estado ya cambió.
- **Por qué `cancelar` no llama a `save`.** Dentro de `@Transactional`, `findById` devuelve una entidad administrada por JPA, y al confirmar la transacción Hibernate escribe lo que cambió en ella.
  Por eso alcanza con `reserva.cancelar(...)`, igual que en `modificar`; sin `@Transactional` el cambio no llegaría a la base (comprobación 10 de la sección 13).
- **`Reserva.verificarCancelable`.** Le pregunta al State lo mismo que `cancelar`, sin cambiar ningún dato. Existe para que el 409 salga antes de llamar a ms-socios: si no, cancelar una CANCELADA a menos de 3 h registraría una inasistencia.
- **`ValidadorTurno.validarPlazoParaCancelar` y `esCancelacionTardia`.** Las dos comparaciones de tiempo, con el `Clock`. Están acá para probar sus límites con un reloj fijo, sin mocks. Los llama `ReservaService`.
- **`ReservaRepository.findAllByOrderByIdAsc` y `findBySocioIdOrderByIdAsc`.** Las consultas del listado. Spring Data las arma a partir del nombre del método.
- **`ReservasProperties.cancelacionTardiaHoras`.** El parámetro de A.7, que lee `@ConfigurationProperties`.
- **`SocioNoEncontradoException`.** Dice que ms-socios no conoce ese `sub`. Hereda de `RecursoNoEncontradoException`, así que el manejador de commons responde 404 `SOCIO_NO_ENCONTRADO`, y el `catch` de `ReservaService` al reservar la traduce a R1. Hoy la lanza `FakeSociosClient`; A la va a lanzar desde `SociosClientImpl`.
- **`FakeSociosClient.buscar`** (privado). Busca el socio de prueba y lanza esa excepción si no existe. Lo usan `consultarElegibilidad` y `registrarInasistencia`, como el 404 de los dos endpoints de ms-socios (A.3).

## 7. Flujo de ejecución

Cancelación tardía con ms-socios caído. La reserva queda como estaba, y el socio puede reintentar:

```mermaid
sequenceDiagram
    participant U as Socio
    participant G as Gateway
    participant C as ReservaController
    participant S as ReservaService
    participant R as Reserva (State)
    participant V as ValidadorTurno
    participant O as SociosClient
    participant M as Manejador global (commons)
    U->>G: POST /api/reservas/42/cancelacion con JWT
    G->>C: valida el JWT y enruta
    C->>C: JWT y hasRole('SOCIO')
    C->>S: cancelar(42, sub)
    S->>S: findById: 404 si no existe
    S->>S: 403 si el socio no es el dueño
    S->>R: verificarCancelable(SOCIO): 409 si el estado no lo permite
    S->>V: validarPlazoParaCancelar: 422 si ya empezó
    S->>V: esCancelacionTardia: faltan menos de 3 h
    S->>S: sin CLIMA_DESFAVORABLE ni REACOMODO_PENDIENTE
    S->>O: registrarInasistencia(sub, 42, inicio, CANCELACION_TARDIA)
    O-->>S: ServicioNoDisponibleException
    S-->>M: reserva.cancelar nunca se llamó; @Transactional hace rollback
    M-->>U: 503 SERVICIO_NO_DISPONIBLE
```

Si ms-socios responde, sigue con `reserva.cancelar(SOCIO)`, y el controller responde 200 con `ReservaDTO`. Si la cancelación no es tardía o está exenta, no se llama a ms-socios.

Consulta de una reserva ajena:

```mermaid
sequenceDiagram
    participant U as Socio
    participant C as ReservaController
    participant S as ReservaService
    participant B as ReservaRepository
    participant M as Manejador global (commons)
    U->>C: GET /api/reservas/42 con JWT
    C->>C: hasAnyRole SOCIO, INSTRUCTOR o COMISION
    C->>C: veTodas es false: el token no tiene INSTRUCTOR ni COMISION
    C->>S: consultar(42, sub, false)
    S->>B: findById: 404 si no existe
    S->>S: el dueño no es el sub
    S-->>M: ProhibidoException
    M-->>U: 403 PROHIBIDO
```

Con INSTRUCTOR o COMISION, `veTodas` es `true`, no se compara el dueño y la respuesta es 200 con `ReservaDTO`.

## 8. Interacciones

| Con qué | Qué se pide | Token | Si falla |
|---|---|---|---|
| ms-socios (`SociosClient.registrarInasistencia`), solo en una cancelación tardía sin excepción | `reservaId`, `fecha` = inicio del turno y motivo `CANCELACION_TARDIA` | El de servicio, siempre: es un `POST` (plan 2.2; decisión 0006, punto 2) | No responde: 503 y la reserva queda igual. 404: 404 `SOCIO_NO_ENCONTRADO` y la reserva queda igual |
| PostgreSQL | Esquema `observaciones` | Usuario del servicio | 500 `ERROR_INTERNO` |
| Keycloak | Nada directo: `SeguridadConfig` valida el JWT | — | 401 |

La consulta no llama a ningún otro servicio. Cancelar sin penalidad tampoco.

**Hoy:** ms-socios ya tiene el endpoint de inasistencias (MR !25), pero `SociosClient` solo tiene fake, así que la cancelación tardía todavía no lo llama (sección 17).

## 9. Persistencia

Sin tablas ni columnas nuevas: usa `reserva` y `reserva_advertencia` de la tarea 2.

**Consultas nuevas**, en `ReservaRepository`, derivadas del nombre del método:

| Método | Condición | Orden |
|---|---|---|
| `findAllByOrderByIdAsc` | Ninguna | `id` |
| `findBySocioIdOrderByIdAsc` | `socioId`, en cualquier estado | `id` |

**Cuándo se guarda cada cosa:**

- **Al cancelar:** no hay `save` (sección 6). El estado y `motivoCancelacion` se escriben al confirmar la transacción.
- **Si ms-socios falla:** `reserva.cancelar` todavía no se llamó, y además el rollback deshace la transacción. Lo prueba `ReservaServiceTransaccionTest`.
- **Al consultar:** `@Transactional(readOnly = true)`, y no se escribe nada.

## 10. Validaciones y reglas

| Regla | Dónde | Cómo |
|---|---|---|
| Dominio §9: quién consulta | `@PreAuthorize` de `ReservaController.listar` y `consultar` | `hasAnyRole('SOCIO', 'INSTRUCTOR', 'COMISION')` |
| Dominio §9: quién ve todas | `ReservaController.veTodas` | INSTRUCTOR o COMISION, aunque también tenga SOCIO |
| R15: consultar solo las propias | `ReservaService.listar` y `consultar` | Filtra por socio o compara `getSocioId()` con el `sub` |
| Dominio §9: quién cancela | `@PreAuthorize` de `ReservaController.cancelar` | `hasRole('SOCIO')` |
| R15: cancelar solo las propias | `ReservaService.cancelar` | Compara `getSocioId()` con el `sub`; 403 |
| Dominio §11: estados y motivos | `Reserva.verificarCancelable` y `cancelar` | Delegan en el State; 409 |
| R15: solo antes de que empiece | `ValidadorTurno.validarPlazoParaCancelar` | `ahora >= inicio` rechaza |
| R15: menos de 3 h | `ValidadorTurno.esCancelacionTardia` | `inicio - ahora < 3 h`, estricto |
| R15: las dos excepciones | `ReservaService.cuentaComoInasistencia` | Lee el estado y las advertencias antes de cancelar |
| R4 y C.3: fecha y motivo | `ReservaService.cancelar` | `fecha` = inicio del turno; `CANCELACION_TARDIA` |
| C.3 y dominio §8: lo remoto primero | `ReservaService.cancelar` | `registrarInasistencia` antes de `reserva.cancelar` |
| "El estado solo por State" | `ReservaService` | Solo lee `getEstado()` y llama a `cancelar` |

## 11. Manejo de errores

| Caso | Excepción | HTTP | `codigo` |
|---|---|---|---|
| `id` que no es un número | De Spring | 400 | `VALIDACION` |
| Sin token | De Spring Security | 401 | Sin ProblemDetail todavía (sección 17) |
| Otro rol, o reserva ajena | `AccessDeniedException` o `ProhibidoException` | 403 | `PROHIBIDO` |
| La reserva no existe | `RecursoNoEncontradoException` | 404 | `RESERVA_NO_ENCONTRADA` |
| ms-socios no conoce al socio | `SocioNoEncontradoException`, sin traducir | 404 | `SOCIO_NO_ENCONTRADO` |
| Estado inválido | `ConflictoException`, desde el State | 409 | `TRANSICION_INVALIDA` |
| El turno ya empezó | `ReglaNegocioException` | 422 | `R15_FUERA_DE_PLAZO` |
| ms-socios no responde | `ServicioNoDisponibleException` | 503 | `SERVICIO_NO_DISPONIBLE` |

Un 422:

```json
{
  "type": "https://club-astronomico.local/errores/regla-negocio",
  "title": "Regla de negocio violada",
  "status": 422,
  "detail": "Una reserva se puede cancelar solo antes de que empiece",
  "instance": "/api/reservas/42/cancelacion",
  "codigo": "R15_FUERA_DE_PLAZO",
  "regla": "R15"
}
```

Un 409:

```json
{
  "type": "https://club-astronomico.local/errores/conflicto",
  "title": "Conflicto con el estado actual",
  "status": 409,
  "detail": "No se puede cancelar: la reserva está FINALIZADA",
  "instance": "/api/reservas/42/cancelacion",
  "codigo": "TRANSICION_INVALIDA"
}
```

No hay manejador propio: todas son las excepciones de commons (decisión 0002), y todas son unchecked, así que `@Transactional` hace rollback.

## 12. Seguridad

- **Rol:** `hasAnyRole('SOCIO', 'INSTRUCTOR', 'COMISION')` para consultar y `hasRole('SOCIO')` para cancelar (dominio §9). VISITANTE y SERVICIO reciben 403 con ProblemDetail, porque esa excepción ocurre dentro del controller y la atiende el manejador de commons.
- **Propiedad (R15):** el rol no alcanza. `ReservaService` compara el dueño con el `sub`, y una reserva ajena da 403.
- **Varios roles:** con INSTRUCTOR o COMISION se ven todas las reservas, aunque también tenga SOCIO. Cancelar sigue siendo solo del SOCIO dueño: `cancelar` no recibe `veTodas`, así que no hay forma de que otro rol se saltee el control.
- **Identidad:** el socio sale siempre del `sub` del token, nunca del pedido.
- **Orden:** el 404 sale antes que el 403, porque el dueño está en la reserva. Un socio puede deducir qué ids existen, sin ver sus datos (decisión 0014, punto 9).
- **Inasistencia:** es un `POST`, así que `TokenInterceptor` usa siempre el token de servicio. Si se reenviara el del socio, ms-socios lo rechazaría, y está bien que así sea (plan 2.2).

## 13. Pruebas

Comando (necesita Docker Desktop corriendo, por Testcontainers; sobre `clean`, ver la sección 14):

```powershell
cd ms-observaciones
.\mvnw.cmd clean test                                       # todo: 562 tests
.\mvnw.cmd clean test "-Dtest=ReservaServiceCancelarTest"   # solo cancelar, sin base
```

Resultado al cerrar la tarea: **562 tests, 0 fallos** (eran 434 antes de la tarea). Los 128 nuevos:

| Test | Cantidad | Tipo | Qué prueba |
|---|---|---|---|
| `ReservaServiceCancelarTest` | 30 | Mockito + `Clock` fijo | A 2 h 59 min registra la inasistencia con su fecha y motivo; CONDICIONAL y otras advertencias también; a 3 h exactas y más, no; con CLIMA_DESFAVORABLE y en REACOMODO_PENDIENTE, no; plazo en el inicio exacto; 409 sin llamar a ms-socios; 403 y 404; el orden; el 503 y el 404 de ms-socios dejan la reserva igual; el último aviso no cambia |
| `ReservaServiceConsultarTest` | 9 | Mockito | Propias o todas según `veTodas`; lista vacía; ajena 403; inexistente 404; una CANCELADA se puede consultar |
| `ReservaListadoRepositoryTest` | 5 | `@DataJpaTest` + Testcontainers | Filtro por socio, todos los estados y orden por `id` |
| `ReservaControllerTest` | 42 más | `@WebMvcTest` + `jwt()` | Los tres endpoints: cada rol y combinación de roles, sin token 401, 400, y 403, 404, 409, 422 y 503 con el formato de A.4 |
| `ReservaEstadosTest` | 20 más | Unitario | `verificarCancelable` contra la matriz de 5 estados × 4 motivos, sin cambiar ningún dato |
| `ValidadorTurnoTest` | 12 más | Unitario, `Clock` fijo | Los límites del plazo y de la cancelación tardía |
| `ReservaServiceTransaccionTest` | 3 más | `@SpringBootTest` + perfil `fake` + Testcontainers | La cancelación llega a la base sin `save`; el 503 deja la fila igual; reintentar después del 503 cancela y manda los mismos datos |
| `FakeSociosClientTest` | 4 más | Unitario | El fake lanza `SocioNoEncontradoException` en los dos métodos si el `sub` no existe, con su `codigo` y su mensaje; con un socio que existe, `registrarInasistencia` no lanza nada |
| `ReservaCancelacionConFakeTest` | 1 | `@SpringBootTest` + `MockMvc` + perfil `fake` + Testcontainers | Cancelación tardía de un `sub` que el fake no conoce: 404 `SOCIO_NO_ENCONTRADO`, y la fila sigue CONFIRMADA y sin motivo |
| `ArranqueTest` | 2 más | Aplicación completa | Swagger muestra los tres endpoints, sin el JWT ni `Authentication` como parámetros, y la cancelación sin cuerpo. También suma `cancelacionTardiaHoras` a un test que ya existía |

El total es la línea `Tests run` de Maven. El atributo `tests` del XML de surefire da 4 menos en `ReservaEstadosTest` (132 en lugar de sus 136 casos), y no hay que usarlo para contar.

**Comprobé que los tests detectan errores.** Rompí cada cosa por separado, corrí los tests de esa parte y restauré desde una copia, verificando por hash que el archivo quedara idéntico. Las 16 fueron detectadas:

| # | Lo que rompí | Tests que fallaron |
|---|---|---|
| 1 | Sacar `@PreAuthorize` de los `GET` | 4: `conOtroRolListarEs403` y `conOtroRolConsultarEs403` |
| 2 | `veTodas` siempre `false` | 9: `conInstructorOComisionListaViendoTodas` y `conInstructorOComisionConsultaViendoTodas` |
| 3 | Sacar el control del dueño en `consultar` | 1: `siEsAjenaEs403` |
| 4 | Sacar `verificarCancelable` | 5: `unEstadoFinalEs409SinRegistrarInasistencia`, `conElTurnoYaPasadoEs409YNoR15` y `cancelarDosVecesRegistraUnaSolaInasistencia` |
| 5 | `<` por `<=` en la cancelación tardía | 2: los de 3 h exactas, en el servicio y en el validador |
| 6 | Permitir cancelar en el inicio exacto | 2: los del inicio exacto, en el servicio y en el validador |
| 7 | Sacar la excepción de CLIMA_DESFAVORABLE | 2: `conClimaDesfavorableNoRegistraInasistencia` |
| 8 | Sacar la excepción de REACOMODO_PENDIENTE | 1: `enReacomodoPendienteNoRegistraInasistenciaYCancelaPorSocio` |
| 9 | Cancelar antes de llamar a ms-socios | 3: `cuandoSeLlamaAMsSociosLaReservaTodaviaNoEstaCancelada`, `conMsSociosCaidoEs503YQuedaIgual` y `siMsSociosNoLoConoceEs404SinTraducirYQuedaIgual` |
| 10 | Sacar `@Transactional` de `cancelar` | 2: `alCancelarElCambioQuedaEnLaBase` y `despuesDeUn503ReintentarCancela` |
| 11 | Quitar el orden de las consultas del listado | 2: `conSocioOrdenaPorId` y `sinSocioTraeLasDeTodosOrdenadasPorId` |
| 12 | Sacar `@PreAuthorize` de `cancelar` | 4: `conOtroRolCancelarEs403` |
| 13 | Cambiar el rol de `cancelar` a SOCIO o INSTRUCTOR | 1: `conOtroRolCancelarEs403`, con INSTRUCTOR |
| 14 | Socio fijo en lugar del `sub` del token | 12: los que simulan `cancelar(42, sub)` |
| 15 | El fake no lanza la excepción en `registrarInasistencia` | 3: `registrarLaInasistenciaDeUnSubQueNoEsSocioLanzaSocioNoEncontrado` (2 casos) y `unaCancelacionTardiaDeUnSubInexistenteEs404YLaReservaQuedaIgual` |
| 16 | Otro texto en el mensaje de `SocioNoEncontradoException` | 4: los 3 anteriores y `laElegibilidadDeUnSubQueNoEsSocioLanzaSocioNoEncontrado` |

En la 9, el test contra PostgreSQL no lo detecta, porque ahí el rollback igual deshace el cambio: el orden "primero lo remoto" lo cuidan los tests con Mockito.

Ningún test hace llamadas HTTP de verdad ni depende de la hora: usan mocks, fakes y `Clock` fijo. `MockMvc` simula el pedido, sin un servidor ni red real.

**Lo que NO se probó:**

- **ms-socios real.** El endpoint de inasistencias ya existe (MR !25), pero no el `SociosClient` real que lo llama. El 503 y el 404 de ms-socios están simulados, y el token de servicio de esa llamada no se ejecutó.
- **Que un reintento no duplique la falta.** Lo garantiza el contrato de ms-socios, que es idempotente por `reservaId`. Acá solo se prueba que el reintento manda los mismos datos.
- **Si ms-socios responde y después falla el guardado local.** Está razonado (sección 17), sin un test que lo provoque.
- **Las excepciones de R15 con datos reales.** Nadie asigna todavía CLIMA_DESFAVORABLE (tarea 5), ni existe la reasignación real (B). Se prueban con reservas armadas en los tests.
- **El 401 con ProblemDetail.** Los tests verifican solo el estado (sección 17).
- **El camino completo de HTTP a PostgreSQL, salvo un caso.** `ReservaControllerTest` simula el servicio, y `ReservaServiceTransaccionTest` llama al servicio sin pasar por HTTP. Solo `ReservaCancelacionConFakeTest` recorre todo, y cubre un único caso, la cancelación tardía de un `sub` inexistente, con `MockMvc` y sin un servidor real. El caso que sale bien sigue sin recorrido completo.
- **El recorrido por el Gateway con tokens reales de Keycloak,** y la colección E2E. Los tests de roles usan `jwt().authorities(...)`, que no pasa por el conversor: ese camino lo cubre `ConversorConectadoTest`.
- **Dos pedidos simultáneos** sobre la misma reserva (sección 17).

## 14. Configuración

- **Dependencias:** ninguna nueva. El `pom.xml` no cambió.
- **Parámetro que suma esta tarea** (`reservas.yml`, Anexo A.7), con `ReservasProperties`: `reservas.cancelacion-tardia-horas`, que vale 3. El archivo no cambió.
- **Commons:** `Roles` viene de club-commons 1.1.0. Es el primer código de ms-observaciones que usa `commons.seguridad`.
- **Variables y puertos:** sin cambios.
- **Tests:** Docker Desktop corriendo (Testcontainers con `postgres:17`).
- **Por qué `clean test`:** en la máquina de la autora, el compilador de VS Code dejó en `target/classes` un `ReservaController.class` con errores, porque no resolvía `Roles`. Maven lo vio más nuevo que el código y no lo recompiló, y fallaron 86 tests. Con `clean`, compila Maven desde cero, y los tests pasan. El JAR de commons trae `Roles`; no se comprobó por qué VS Code no lo resolvía.

## 15. Integración con el resto

**Contratos que usa,** sin cambiarlos: `SociosClient.registrarInasistencia` y los métodos de `Reserva` (A.6), y `Roles` de commons.

**Contratos que ofrece:** `GET /api/reservas`, `GET /api/reservas/{id}` y `POST /api/reservas/{id}/cancelacion` (A.5). La decisión 0014 completa lo que A.5 no define: la respuesta de la cancelación y el orden del listado.

**Lo que agrega** ("Adiciones (decisión 0014)" en `docs/contratos/interfaces-observaciones.md`): `Reserva.verificarCancelable(motivo)` y `SocioNoEncontradoException`.

**Avisos:**

- **Con A (decisión 0014, punto 5; aceptado):** ante un 404, `SociosClientImpl.registrarInasistencia` también lanza `SocioNoEncontradoException`, sin reintentar y afuera de `SociosHttp`. Si dejara pasar la `HttpClientErrorException`, la respuesta sería 500. La excepción ya está en `cliente/socios` desde el MR !22, y A la reutiliza en el cliente real. `docs/contratos/socios.md` lo actualiza A en su propio MR.
- **Para D (tarea 5):** la reevaluación es la que asigna CLIMA_DESFAVORABLE. Tiene que quedar en `advertencias`, porque es lo que `cuentaComoInasistencia` lee.

**Lo que resuelve de la tarea 3:** el `Location` de `POST /api/reservas` ya apunta a una ruta que existe, `GET /api/reservas/{id}`. El documento 03 lo tenía como limitación.

**Qué NO le corresponde a esta tarea:** el `SociosClient` real y el endpoint de inasistencias (A), el cierre y la reasignación (B), la reevaluación (tarea 5) y `SeguridadConfig` (otro MR).

## 16. Relación con el enunciado

- **Autorización por roles y por propiedad:** `@PreAuthorize` y el `sub` del token, con 403 para una reserva ajena.
- **Colaboración real entre servicios:** la cancelación tardía registra la inasistencia en ms-socios, que aplica la sanción (R4).
- **Qué pasa si algo falla:** ms-socios caído da 503, y la reserva queda como estaba (dominio §8). Se puede reintentar sin duplicar la falta.
- **APIs REST con validación y errores coherentes:** 400, 401, 403, 404, 409, 422 y 503, con el ProblemDetail de commons salvo el 401 (sección 17).
- **Documentación OpenAPI:** Swagger muestra los tres endpoints, y lo verifica `ArranqueTest`.
- **Patrones:** usa el State de la tarea 2. El 409 de una reserva FINALIZADA lo decide su objeto de estado, sin un `if` en el servicio.

## 17. Limitaciones y pendientes

- **ms-socios registra la inasistencia y falla el guardado local.** No hay transacción distribuida: la falta queda registrada en ms-socios y la reserva, sin cancelar. Al reintentar no se duplica la falta, porque el endpoint es idempotente por `reservaId`. Hasta que el socio reintente, tiene una falta por una reserva que sigue activa.
- **Sin el perfil `fake`, una cancelación tardía da 500 en lugar de 503.** `SociosClient` solo tiene fake, y el `@Lazy` de `ReservaService` no encuentra ningún bean hasta que A integre el real (decisión 0013, punto 1). Una cancelación sin penalidad funciona, porque no llama a ms-socios.
- **Falta el `SociosClient` real de A.** El endpoint de inasistencias de ms-socios ya existe (MR !25) y coincide con lo que manda la cancelación tardía (`docs/contratos/socios.md`), pero hasta que A integre el cliente real, la llamada va al fake.
- **Hoy solo el fake lanza `SocioNoEncontradoException`.** El cliente real todavía no existe: falta que `SociosClientImpl` la lance afuera de `SociosHttp`.
- **El `detail` del 404 se compara contra un texto escrito en los tests, no contra ms-socios.** Hoy los dos dicen `"No existe el socio " + sub`, pero si A cambia su mensaje, estos tests no lo detectan.
- **Las excepciones de R15 no se pueden dar con datos reales todavía.** CLIMA_DESFAVORABLE la asigna la tarea 5, y REACOMODO_PENDIENTE depende de la reasignación de B.
- **El 401 sale sin ProblemDetail.** `SeguridadConfig` sigue con el conversor temporal: falta aplicar el fragmento de commons 1.1.0 (decisión 0011). Va en otro MR, que además suma `$.codigo` a los tests de 401.
- **Conexión retenida: resuelto en el documento 06 (decisión 0020).** Las llamadas remotas corren sin transacción, y la reserva se guarda al final en una transacción corta.
- **`@Version`: resuelto en el documento 06 (decisión 0020).** Si el socio y la reevaluación cambian la misma reserva a la vez, el segundo guardado falla.
- **Listado sin paginar.** Además, por las advertencias `EAGER`, hace una consulta extra por cada reserva. Con el volumen de un club no es un problema (decisión 0014, punto 3).
- **Ids deducibles.** Un socio puede saber qué ids de reserva existen, por la diferencia entre 404 y 403 (decisión 0014, punto 9).
- **`ultimoAviso` después de cancelar.** Una reserva cancelada conserva el anterior, por ejemplo "Tu reserva quedó confirmada". El estado que vale es el del campo `estado` (decisión 0014, punto 6).
- **Colección E2E.** Los recorridos por el Gateway quedan para el Hito 1 (plan 8.2).
