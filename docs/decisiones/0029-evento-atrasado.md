# 0029 · Evento atrasado: R20 solo si el equipo sigue sin estar operativo

Propone: Milagros Cerutti (B) · Fecha: 10/11/2026 · Estado: aceptada (MR !71) · Revisoras: A (R20 y decisión 0028) y D (reevaluación) · Modifica: `0018-reasignacion.md`, punto 9 · Resuelve: `0028-noches-r19-r20.md`, Consecuencias ("Queda para hablar con B")

## Contexto

`ReasignacionServiceImpl.procesarEquipoNoOperativo(equipoId)` procesa las reservas futuras del equipo y después llama a `NochePublicaService.quitarEquipo` (decisión 0018, punto 9). Desde la A.3, `quitarEquipo` aplica R20 completa (decisión 0028): la noche pierde el equipo y baja el cupo, o pasa a CHARLA si era el último.

- **Las reservas ya están protegidas de un evento atrasado.** Si el equipo volvió a estar operativo, una CONFIRMADA o CONDICIONAL no se toca (0018, punto 7).
- **Las noches no.** `procesarEquipoNoOperativo` llama a `quitarEquipo` sin mirar el equipo. Un evento que llega cuando el equipo ya está reparado (por ejemplo, porque ms-observaciones estuvo detenido) lo saca igual de la noche, y **no hay vuelta atrás**: reparar el equipo no lo devuelve ni sube el cupo.
- A decidió que `quitarEquipo` no consulta a ms-equipamiento: recibe la orden y la cumple (0028, Alternativas, "Comprobar el equipo en `quitarEquipo`"). El lugar natural para filtrarlo es este método (0028, Consecuencias; documento 12 de A, secciones 4.4 y 17).
- ms-equipamiento manda el evento desde una tarea programada, después de confirmar la transacción que cambió el equipo (`ReintentoEventosTarea`, decisión 0003, punto 2). Cuando llega el evento, `GET /internal/equipos/{id}` ya devuelve el estado nuevo.

## Decisión

1. **Antes de `quitarEquipo`, se consulta el equipo** con `EquipamientoClient.obtenerEquipo`, una vez, después de procesar las reservas:
   - **no está operativo** (FUERA_DE_SERVICIO o EN_MANTENIMIENTO): se llama a `quitarEquipo`, como antes;
   - **está OPERATIVO:** no se llama, y se registra un INFO, "El equipo N volvió a estar operativo: no se quita de sus noches". Si las reservas no fallaron, el evento responde 202;
   - **no se puede saber** (ms-equipamiento no responde, 404, cualquier error): no se llama, y la excepción sale. El evento responde con error (503 si es `ServicioNoDisponibleException`) y ms-equipamiento lo reintenta.

2. **"No se sabe" no quita el equipo. Es al revés que en el punto 7 de la 0018,** donde una reserva sin dato queda en REACOMODO_PENDIENTE.
   - **Por qué:** REACOMODO_PENDIENTE se puede deshacer, porque la reevaluación la retoma. Quitar un equipo de una noche, no.
   - Ante la duda se espera el reintento. Hay dos caminos: el evento sigue pendiente en ms-equipamiento, y la revisión horaria de A (0028, punto 1) aplica R20 por su cuenta si el equipo sigue roto.

3. **La consulta va al final, no al principio.** Es la lectura más actual. Además, un equipo sin reservas futuras no tiene ninguna otra lectura, y es justo el caso de una noche sin reservas.

4. **Lo ya procesado no cambia.** Las reservas se procesan igual que antes. Si una reserva falló, la excepción del punto 9 de la 0018 sale igual, aunque el equipo haya vuelto.

## Alternativas

- **Comprobarlo dentro de `quitarEquipo`:** es de A, y A lo descartó en la 0028.
- **Reusar el estado que leyó `decidir` para la primera reserva:** un equipo sin reservas no tiene esa lectura, y la del final es más actual.
- **Con "no se sabe", llamar igual a `quitarEquipo`,** como el punto 7 de la 0018: puede quitar, sin vuelta atrás, un equipo que ya estaba reparado.
- **Comparar `ocurridoEn` del evento con la última reparación:** ms-observaciones no conoce las reparaciones, y el evento no las trae (A.3).
- **Dejarlo como limitación conocida:** era la salida de la 0028 si B no lo resolvía. El arreglo es chico y sigue un criterio que ya existe.

## Consecuencias

- **Anexo A:** no cambia. `procesarEquipoNoOperativo` y `quitarEquipo` mantienen sus firmas, y `obtenerEquipo` ya es una flecha del grafo del plan 1 (`CI --> EQ`).
- **Una consulta más a ms-equipamiento por evento.** Si ms-equipamiento está detenido, el evento tampoco llega, así que en ese caso no suma espera.
- **El equipo se rompe, se repara y se vuelve a romper:** el evento viejo encuentra el equipo roto y aplica R20. Es correcto, porque el equipo está roto otra vez.
- **A:** `quitarEquipo` no cambia. El caso de su documento 12, sección 17 ("Evento atrasado"), y de las Consecuencias de la 0028 queda resuelto por este camino. Si la noche ya perdió el equipo antes de esta decisión, sigue sin volver.
- **D:** la reevaluación llama a `procesarEquipoNoOperativo` justo después de ver el equipo no operativo, así que la consulta casi siempre lo confirma. **Caso nuevo:** si en ese momento ms-equipamiento falla, `procesarEquipoNoOperativo` lanza, y `ReevaluacionService.revisarEquipos` escribe su WARN; la pasada siguiente lo repite.
  - **Actualizado con el MR !79 de D ([documento 15 de D](../integrantes/d/15-reevaluacion-pasos.md), secciones 4 y 17):** el WARN dice ahora "No se terminó de procesar el equipo N: lo que ya se guardó queda así, y sus reservas activas y sus noches se vuelven a revisar en las pasadas siguientes". "La pasada siguiente lo repite" vale solo si al equipo le queda alguna reserva CONFIRMADA o CONDICIONAL, porque solo esas lo traen a la revisión (`equiposConReservasFuturas`). Si no le queda ninguna, nadie vuelve a llamar a `procesarEquipoNoOperativo` desde la reevaluación: las REACOMODO_PENDIENTE se reintentan en el paso de las reservas futuras, y R20 lo aplica la revisión de equipos de las noches (0028, punto 1), que corre en cada pasada sobre todas las noches PROGRAMADA sin terminar, o el evento, si sigue pendiente en ms-equipamiento.
  - El recorrido `docs/procesos/proceso-c.md` (2.7) describe el evento atrasado como limitación: se actualiza.
- **Tests:** `ReasignacionServiceImplTest` (bloque "Evento atrasado") y `EventoEquipoNocheTest` (con el `quitarEquipo` real y PostgreSQL). Cambia un test existente: `siNoSePuedeSaberElEstadoDelEquipoQuedaPendiente` ahora espera además la excepción.
- **Un test de A cambia (A revisa ese archivo en el MR, como `ArranqueTest` de D en la 0006, punto 8).** `NochesSinTransaccionTest.quitarEquipoCorreSinTransaccionCuandoLlegaPorElEvento` corre con el perfil `fake`, y `FakeEquipamientoClient` da el Dobson A (equipo 3) como OPERATIVO. Con esta decisión, el evento lo trata como atrasado y `quitarEquipo` no se llama, así que el `verify` fallaba.
  - **El cambio:** un `@MockitoSpyBean` sobre `EquipamientoClient`, y en ese test solo, `obtenerEquipo(3)` devuelve el mismo equipo FUERA_DE_SERVICIO. Ni `FakeEquipamientoClient` ni el otro test del archivo cambian.
  - **Lo que prueba el test no cambia:** que `quitarEquipo` corre sin transacción abierta cuando llega por el evento (0028, punto 2).
- **`docs/plan-v2.md` no se edita.**
