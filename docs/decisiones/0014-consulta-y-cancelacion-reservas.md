# 0014 · Consulta y cancelación de reservas: lo que el plan no define

Propone: Valentina Bolaño (D) · Fecha: 02/11/2026 · Estado: aceptada (MR !21; el punto 5, aceptado por A, entró en el MR !22)

## Contexto

El dominio v4 (R15, §8, §9 y la tabla de estados de §11) y el plan v2 (A.4, A.5, A.6, A.7 y C.3) definen quién consulta y quién cancela una reserva, los plazos, los códigos de error y que las llamadas remotas van antes de guardar el cambio local. Para implementarlos quedan sin definir:

- cómo responder el 409 antes de llamar a ms-socios, si el State se consulta recién al llamar a `cancelar`, y en qué orden van los demás controles;
- el estado y el cuerpo de la respuesta de `POST /api/reservas/{id}/cancelacion`;
- el orden y la paginación de `GET /api/reservas`;
- qué ve una persona que tiene SOCIO y además INSTRUCTOR o COMISION;
- qué pasa si ms-socios responde 404 al registrar la inasistencia;
- si se avisa al socio cuando cancela él mismo;
- el borde exacto del plazo y de la cancelación tardía, y qué advertencias eximen;
- en qué orden van el 404 y el 403 al consultar por id;
- dónde se decide si una persona ve todas las reservas y dónde se calcula si una cancelación es tardía;
- por dónde se leen las reservas y si hace falta `save` al cancelar.

## Decisión

1. **`Reserva.verificarCancelable(motivo)` y el orden al cancelar.** C.3 pide que la llamada a ms-socios vaya antes del cambio local, pero el estado inválido tiene que dar 409 antes de esa llamada: si no, cancelar una CANCELADA a menos de 3 h registraría una inasistencia y recién después respondería 409. `verificarCancelable(motivo)` pregunta lo mismo que `cancelar(motivo)` (`estadoActual().cancelar(motivo)`), sin cambiar ningún dato, igual que `verificarModificable` (decisión 0013, punto 3). Recibe el motivo porque lo que acepta cada estado depende de él (decisión 0008, punto 5). Es un agregado a los métodos de A.6, que no se cambian: va en "Adiciones" de `docs/contratos/interfaces-observaciones.md`.

   El orden al cancelar es: 404 `RESERVA_NO_ENCONTRADA`, 403 `PROHIBIDO`, 409 `TRANSICION_INVALIDA`, 422 `R15_FUERA_DE_PLAZO`, registrar la inasistencia si corresponde y cancelar. El 409 va antes que R15 para que una reserva FINALIZADA o CANCELADA diga cuál es el problema real, y no que está fuera de plazo.

   Si ms-socios no responde, 503 y la reserva queda como estaba. Si ms-socios respondió y después falla el guardado local, se puede reintentar: la inasistencia es idempotente por `reservaId` (C.3).

2. **Respuesta de la cancelación.** `POST /api/reservas/{id}/cancelacion` no lleva cuerpo y responde 200 con `ReservaDTO`. El motivo es siempre `SOCIO`: no se recibe en el pedido.

3. **Listado.** `GET /api/reservas` no se pagina y se ordena por `id`, como los `GET` del catálogo (decisión 0006, de C).

4. **Varios roles.** Quien tiene INSTRUCTOR o COMISION ve todas las reservas, en `GET /api/reservas` y en `GET /api/reservas/{id}`, aunque también tenga SOCIO. **Cancelar sigue siendo solo del SOCIO dueño, sin importar los otros roles:** el endpoint exige el rol SOCIO y `cancelar` compara siempre el dueño con el `sub`. Una persona con SOCIO e INSTRUCTOR recibe 403 si cancela una reserva ajena. VISITANTE no cambia nada: lo tienen todos los usuarios del realm (dominio §9).

5. **404 de ms-socios al registrar la inasistencia.** No se traduce: la respuesta es 404 `SOCIO_NO_ENCONTRADO` y la reserva queda como estaba. La traducción a 422 `R1_SOCIO_NO_HABILITADO` de A.4 y de la decisión 0013, punto 5, sigue valiendo solo para `consultarElegibilidad`, al reservar y al modificar: acá impediría cancelar por una regla que controla quién puede reservar. Es un caso raro, porque los socios no se borran (A.5) y uno INACTIVO recibe inasistencias igual (`docs/contratos/socios.md`).

   **Afecta al cliente de socios de A:** ante un 404, `SociosClientImpl.registrarInasistencia` también lanza `SocioNoEncontradoException`, sin reintentar y afuera de `SociosHttp`, como dice la decisión 0013, punto 5, para la elegibilidad. Si dejara pasar la `HttpClientErrorException`, la respuesta sería 500 (decisión 0006, punto 5).

   **Aceptado por A.** `SocioNoEncontradoException` finalmente se crea en el MR !22 (D, con el OK de A), y no en el MR del cliente real como decía la decisión 0013, punto 5, que en lo demás sigue vigente. A la reutiliza en `SociosClientImpl`. El mensaje es `"No existe el socio " + sub`, el mismo de ms-socios. `FakeSociosClient` ya la lanza en `consultarElegibilidad` y en `registrarInasistencia`.

6. **Sin aviso al socio.** La cancelación por el socio no llama a `AvisoService`. El dominio pide avisar en otros casos (R14, R19, R20 y proceso C, paso 6), pero no en R15, y el socio ve el resultado en la respuesta. **Consecuencia:** una reserva cancelada conserva su `ultimoAviso` anterior, por ejemplo "Tu reserva quedó confirmada". El estado que vale es el del campo `estado`. La flecha `R --> AV` del grafo sigue existiendo para crear y modificar.

7. **Plazo.** Con `ahora >= inicio`, 422 `R15_FUERA_DE_PLAZO`. Justo en el inicio ya no se cancela: R15 dice que se cancela "antes de que empiece" y que desde el inicio se puede cerrar. Es el mismo borde que "futura" (`inicio > ahora`, decisión 0008, punto 3). El mínimo de 2 h de la decisión 0013, punto 6, vale solo para modificar.

8. **Cancelación tardía.** Es tardía si `inicio - ahora < reservas.cancelacion-tardia-horas`, estricto, con el `Clock`: a 2 h 59 min sí, a 3 h exactas no. C.9 es inclusivo solo para las ventanas de 24 h. Solo eximen las dos excepciones de R15: la advertencia `CLIMA_DESFAVORABLE` y el estado REACOMODO_PENDIENTE. Una reserva CONDICIONAL, o con otra advertencia (por ejemplo `ESTADO_NO_CONFIRMADO`), cuenta como inasistencia. Se registra con `fecha` = inicio del turno y motivo `CANCELACION_TARDIA` (C.3).

9. **Consulta por id.** El orden es 404 `RESERVA_NO_ENCONTRADA` y después 403 `PROHIBIDO`, igual que al modificar (decisión 0013, punto 3): para saber de quién es la reserva hay que leerla.

10. **Dónde se decide quién ve todas.** `ReservaController` calcula `veTodas` con las constantes de `Roles` de commons (decisión 0011, punto 2) y se lo pasa al servicio, que así no depende de HTTP ni de Spring Security: `listar(socioId, veTodas)` y `consultar(reservaId, socioId, veTodas)`. `cancelar(reservaId, socioId)` no recibe ese dato: por eso no hay forma de que un rol se saltee el control del dueño (punto 4).

11. **Dónde va cada cálculo.** La comparación de tiempo va en `ValidadorTurno`, que ya tiene el `Clock` y el plazo de modificar: `validarPlazoParaCancelar(inicio)` y `esCancelacionTardia(inicio)`. Las dos excepciones van en un método privado de `ReservaService`, y se leen antes de cancelar, porque después el estado ya cambió. Leer `getEstado()` acá no repite una regla del State: el State decide si se puede cancelar, y la penalidad es de esta tarea (documento 02, sección 10).

12. **Lecturas y guardado.** Las dos consultas nuevas van en `ReservaRepository` (`findAllByOrderByIdAsc` y `findBySocioIdOrderByIdAsc`), no en `ReservaConsultas`, porque solo las usa `ReservaService`: agregarlas cambiaría A.6 sin ninguna otra consumidora, el mismo criterio que el conteo de R2 (documento 03, sección 4.2). `cancelar` no llama a `save`, igual que `modificar`: dentro de `@Transactional`, `findById` devuelve una entidad administrada y sus cambios se escriben al confirmar la transacción.
   - **Modificado por la decisión 0020, punto 3:** `cancelar` y `modificar` ya no tienen `@Transactional`; leen una copia que JPA no sigue y guardan al final con `save`.

## Alternativas

- **Comparar `getEstado()` en el servicio** (punto 1): repite en el servicio una regla que ya está en el State.
- **Cancelar primero y confiar en el rollback** (punto 1): C.3 pide que lo remoto vaya primero, y el objeto quedaría cancelado durante la llamada a ms-socios.
- **R15 antes que el 409** (punto 1): una reserva FINALIZADA diría que está fuera de plazo, y no cuál es el problema real.
- **Responder 204** (punto 2): el socio no vería cómo quedó la reserva sin hacer otro pedido.
- **Recibir el motivo en el pedido** (punto 2): el cliente podría elegir un motivo que no es suyo.
- **Paginar** (punto 3): A.5 no lo pide, y agregaría parámetros que nadie definió.
- **Dar prioridad a SOCIO** (punto 4): una persona de la comisión que también es socia no vería todas las reservas.
- **Traducir el 404 a 422 R1** (punto 5): impediría cancelar por una regla pensada para reservar.
- **Avisar al socio** (punto 6): sería una regla que el dominio no tiene.
- **Permitir cancelar en el instante exacto del inicio** (punto 7): ya no es "antes de que empiece", y coincidiría con el momento en que se puede cerrar.
- **Eximir otras advertencias** (punto 8): sería una regla propia; R15 nombra solo una.
- **403 antes que 404, como en ms-socios** (punto 9): allá se resuelve comparando el `sub` de la ruta, sin consultar la base; acá el dueño está en la reserva.
- **`SecurityContextHolder` en el servicio** (punto 10): es una dependencia oculta, y los tests tendrían que armar un contexto de seguridad.
- **`@PostFilter`** (punto 10): trae todas las reservas y filtra en memoria, y no sirve para el 403 de una sola reserva.
- **Poner las excepciones en el State** (punto 11): el State decide transiciones, no penalidades, y no conoce el tiempo.
- **Agregar las consultas a `ReservaConsultas`** (punto 12): cambia un contrato de A.6 sin ninguna otra consumidora.
- **Llamar a `save` al cancelar** (punto 12): no cambia nada y sería distinto de `modificar`.

## Consecuencias

- **A:** en el cliente real, `registrarInasistencia` lanza `SocioNoEncontradoException` ante un 404, sin reintentar y afuera de `SociosHttp`, y reutiliza la excepción que ya está en `cliente/socios` (punto 5). Actualiza `docs/contratos/socios.md` en su propio MR.
- **D:** actualiza `docs/contratos/interfaces-observaciones.md` junto con `verificarCancelable`. La tarea 5 es la que asigna `CLIMA_DESFAVORABLE`: hasta entonces, esa excepción de R15 se prueba solo con reservas armadas en los tests.
- **Un socio puede deducir qué ids de reserva existen,** porque recibe 404 o 403 según el caso (punto 9). No expone datos de la reserva.
- **`docs/plan-v2.md` no se edita,** como en la decisión 0013: estas adiciones completan A.5 y A.6 sin cambiar ningún nombre ni firma.
- En el grafo del plan 1 no hay flechas nuevas: `cancelar` usa `SociosClient`, y `ReservaService` ya depende de esa interfaz.
