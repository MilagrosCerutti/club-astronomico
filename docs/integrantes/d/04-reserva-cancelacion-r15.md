# 04 · R15: consultar y cancelar reservas
Autora: Valentina Bolaño (D) · MR: pendiente · Estado: borrador, sin implementar · Decisiones: `docs/decisiones/0014-consulta-y-cancelacion-reservas.md` · Contrato: `docs/contratos/interfaces-observaciones.md`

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
- El `SociosClient` real y el endpoint de inasistencias de ms-socios: son de A. Esta tarea programa contra la interfaz.
- El cierre de sesión y la reasignación: son de B.
- Asignar la advertencia CLIMA_DESFAVORABLE: es de la tarea 5. Acá solo se lee.
- Cancelar por CLIMA, NO_VIABLE o EQUIPO_NO_DISPONIBLE: lo hacen la tarea 5 y B.
- Aplicar en `SeguridadConfig` el fragmento de commons 1.1.0 (decisión 0011): va en otro MR. Hasta entonces, el 401 de ms-observaciones sale sin ProblemDetail.

## 4. Decisiones de diseño

Las que no están en el dominio ni en el plan están en la decisión 0014, con estado "propuesta". El punto 5 afecta a A.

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
