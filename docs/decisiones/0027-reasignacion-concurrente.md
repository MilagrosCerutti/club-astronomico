# 0027 · Reasignación: el evento y la reevaluación sobre la misma reserva

Propone: Milagros Cerutti (B) · Fecha: 09/11/2026 · Estado: aceptada (MR !63) · Revisora: D (reevaluación y decisión 0020) · Modifica: `0018-reasignacion.md`, puntos 8 y 9

## Contexto

`ReasignacionServiceImpl.procesarEquipoNoOperativo` se llama por dos caminos: el evento de ms-equipamiento (`POST /internal/eventos/equipos-no-operativos`) y la reevaluación de D (`ReevaluacionService.revisarEquipos`, decisión 0017). `eventos.reintento.cron` es `0 */1 * * * *`, y `reevaluacion.cron` es `0 0 * * * *` (en el perfil `demo`, `0 * * * * *`). Las dos tareas arrancan en el segundo 0, así que las dos corridas pueden procesar la misma reserva al mismo tiempo. Pasó en la colección del proceso C (documento 08, sección 17):

- Las dos releen la reserva en `aplicar` antes de que la otra confirme, así que la relectura de la decisión 0018, punto 6, no ve nada. El `UPDATE … WHERE version = ?` sale recién en el commit, y `@Version` (decisión 0020) hace que gane una sola.
- La que pierde recibe `ObjectOptimisticLockingFailureException`. `procesarEquipoNoOperativo` lo trata como cualquier falla al guardar (punto 9) y, al final, lanza `IllegalStateException`:
  - **si pierde el evento**, ms-equipamiento recibe un 500 y reintenta al minuto siguiente;
  - **si pierde la reevaluación**, escribe el WARN "No se pudo revisar el equipo N: sus reservas quedan como estaban", cuando en realidad se reasignaron.
- El aviso se registra antes de guardar (punto 8), y `AvisoServiceImpl` (D) escribe su línea en el log en ese momento. La corrida que pierde deja en el log un aviso que se deshizo con su transacción.

Los datos quedan bien, pero el 500 es falso: la reserva no falló, la resolvió la otra corrida.

## Decisión

1. **Un conflicto de versión no es una falla si la reserva ya no necesita este evento. Modifica la 0018, punto 9.** Si procesar una reserva termina en `OptimisticLockingFailureException`, `procesarEquipoNoOperativo` la relee fuera de su transacción (`ReservaConsultas.buscarPorId`) y decide así:
   - **Sigue siendo una falla** (WARN y excepción al final, 5xx al evento) si la reserva sigue CONFIRMADA o CONDICIONAL, futura y en ese equipo: algo la cambió (por ejemplo, el socio) y todavía espera que se la procese.
   - **No es una falla** (INFO, sin excepción) si está en otro equipo, si no está activa (CANCELADA, FINALIZADA, etc.), si está en REACOMODO_PENDIENTE (la retoma la reevaluación, 0018, punto 10), si el turno ya empezó (es de la reevaluación, 0018, punto 11) o si ya no existe.
   - **Si la relectura falla**, no se sabe: es una falla.
   - **Cualquier otra excepción** sigue siendo una falla sin releer, como dice el punto 9.

   Se mira cómo quedó la reserva y no quién la cambió: al evento le importa si queda algo por hacer en ese equipo, y la base no guarda quién hizo el último cambio.

2. **Guardar y escribir antes de avisar. Modifica la 0018, punto 8.** En la transacción de cada reserva, el orden pasa a ser "cambiar el estado → `ReservaComandos.guardar` → `EntityManager.flush()` → `AvisoService.avisarSocio`".
   - **Por qué:** el `flush` manda el `UPDATE` en ese momento. Si la otra corrida ya confirmó, el conflicto salta ahí, antes del aviso, y no queda en el log un aviso que no se guardó. Si el `UPDATE` pasa, la fila queda bloqueada hasta el commit.
   - **El aviso se sigue guardando con el cambio.** La reserva la sigue JPA, y el aviso se registra en ella, así que se guarda en el mismo commit. Lo que pide el punto 8 se mantiene: el aviso va dentro de la transacción final, y `AvisoService` no guarda.
   - **Es el criterio de la 0020, punto 4, y de la 0026, punto 8:** primero guardar, después avisar. D no necesita el `flush` porque su `save` hace un `merge` de una copia, y Hibernate compara la versión en ese momento.
   - **El `EntityManager`** lo inyecta `ReasignacionServiceImpl`. Es de Spring, no de otra integrante: no agrega flechas al grafo del plan 1, y `ReservaComandos` no cambia.
   - **La excepción del `flush` se traduce a la de Spring** con `EntityManagerFactoryUtils.convertJpaAccessExceptionIfPossible`. El `EntityManager` compartido lanza `jakarta.persistence.OptimisticLockException`, y tanto el punto 1 como la reevaluación de D, que atrapa `OptimisticLockingFailureException` al llamar a `reintentar` (decisión 0020), esperan la de Spring.

## Alternativas

- **Tratar todo conflicto de versión como 202:** una reserva que sigue en el equipo roto quedaría sin procesar hasta la próxima reevaluación, una hora después fuera del demo. Contradice el punto 9.
- **Responder 409 con `ConcurrenciaAdvice`:** para ms-equipamiento es igual que un 500 (no es 2xx, así que reintenta). El error seguiría siendo falso.
- **Bloquear la reserva en la relectura (`SELECT … FOR UPDATE`):** la segunda corrida esperaría y vería el cambio sin conflicto. Necesita un método nuevo en `ReservaConsultas` (Anexo A.6, de D): queda como sugerencia.
- **Desfasar los crons:** el de la reevaluación es de D, y solo achicaría la probabilidad.
- **Escribir la línea del aviso después del commit:** está en `AvisoServiceImpl`, de D.
- **Avisar en otra transacción, después del commit:** el cambio y el aviso dejarían de ser atómicos.

## Consecuencias

- **Para el evento:** en la carrera responde 202. Sigue respondiendo 5xx para las fallas de verdad y para `quitarEquipo` (punto 9).
- **Para la reevaluación de D:** en la carrera, `procesarEquipoNoOperativo` ya no lanza, así que su WARN "quedan como estaban" no sale. No cambia ninguna firma ni ningún contrato. `reintentar` sigue lanzando `OptimisticLockingFailureException` ante un conflicto (ahora también si lo detecta el `flush`), y la reevaluación lo atrapa como antes. **Sugerencia para D:** cuando ese WARN sale por una falla real, el texto no es exacto, porque las reservas que sí se procesaron quedaron guardadas. **Resuelto en el MR !70 de D:** para ese caso, `revisarEquipos` escribe ahora "No se pudieron procesar todas las reservas del equipo N: se vuelve a intentar en la pasada siguiente". (**Actualizado con el MR !79 de D:** ese texto cambió otra vez, a uno que vale en las tres causas de la falla; ver el [documento 15 de D](../integrantes/d/15-reevaluacion-pasos.md), sección 4.)
- **Un `UPDATE` más por reserva reasignada o cancelada:** el del aviso, en el commit. La versión sube 2 en lugar de 1, y nadie depende del número.
- **Lo que no resuelve:** si el commit falla después del `flush` (por ejemplo, se cae la base en ese instante), la línea del aviso ya escrita queda. Es la ventana que aceptaron la 0020 y la 0026, y ya no es la del caso normal de esta carrera.
- **`docs/plan-v2.md` y el Anexo A no cambian.** Cambian solo los textos de la 0018, puntos 8 y 9, que esta decisión modifica.
