# 0020 · Bloqueo optimista en la reserva y llamadas remotas fuera de la transacción

Propone: Valentina Bolaño (D) · Fecha: 03/11/2026 · Estado: propuesta (se acepta con el MR; B acordó los puntos 2 y 6 el 03/11/2026 por el canal del equipo y los revisa en el MR) · Modifica: 0014, punto 12, y 0017, punto 1 · Precisa: 0013, punto 9

## Contexto

Las decisiones 0015 (recomendación a D), 0017 ("Pendientes") y 0018 (consecuencias) y los documentos 02 a 05 de D dejaron dos problemas anotados:

- **`Reserva` no tenía control de concurrencia.** Si dos pedidos cambiaban la misma reserva a la vez, ganaba el último en guardar. Con la reevaluación horaria el caso podía ocurrir de verdad: si el socio cancelaba mientras se consultaba el clima, la reevaluación podía volver a confirmarla.
- **La transacción quedaba abierta durante las llamadas remotas.** `ReservaService.crear`, `modificar` y `cancelar` y `ReevaluadorReserva.reevaluar` tenían `@Transactional` y, adentro, consultaban a ms-equipamiento, a ms-socios, a Horizons y a Open-Meteo. La conexión a PostgreSQL quedaba tomada hasta unos 33,5 s por llamada en el peor caso (decisión 0006), y la ventana del primer problema era igual de larga.

El plan no pide control de concurrencia, y el Anexo C.1 dice que, si modificar falla, la reserva queda como estaba "en la misma transacción".

## Decisión

1. **`@Version` en `Reserva`:** `@Version @ColumnDefault("0") private long version`.
   - Hibernate agrega `and version = ?` a cada `UPDATE`, y al guardar una copia leída antes compara su versión con la de la fila. Si otro pedido la cambió en el medio, falla con `OptimisticLockingFailureException` en lugar de pisarlo. Es lo mismo que `Equipo` en ms-equipamiento (decisión 0003, punto 7).
   - **Primitivo, y no `Long`:** con un `Long` en `null`, Spring Data trataría como nueva una fila que ya existe.
   - **`@ColumnDefault("0")` por las filas que ya existen:** con `ddl-auto: update`, Hibernate agrega la columna con `not null` (es un primitivo). Sin valor por defecto, PostgreSQL rechaza el `ALTER` en una tabla con filas, Hibernate solo lo registra en el log y la columna no se crea. Con el valor por defecto, la columna queda `bigint default 0 not null`, y PostgreSQL completa con 0 las filas existentes en el mismo `ALTER`. No hace falta borrar el volumen.
   - **Sin setter, y con un getter de paquete solo para los tests:** no va al `ReservaDTO`, porque A.5 no la tiene.

2. **409 `MODIFICACION_CONCURRENTE` también en ms-observaciones.** `config/ConcurrenciaAdvice` (D) traduce `OptimisticLockingFailureException` a 409 con `ConflictoException` y `Problemas.desde` de commons, con `@Order(HIGHEST_PRECEDENCE)` para ganarle al manejador de commons, que si no respondería 500. Es el mismo armado del `ConcurrenciaAdvice` de ms-equipamiento, y no cambia commons.
   - El `detail` es neutro: "Otro pedido cambió el mismo recurso mientras se procesaba este; se puede reintentar". El advice vale para todo el servicio, y otra entidad, como las noches o las inscripciones de A, podría agregar `@Version` más adelante.
   - **Amplía A.4,** que describía ese código solo para ms-equipamiento. Como en la decisión 0003, se edita solo esa fila de `docs/plan-v2.md` (acordado con B).

3. **Las llamadas remotas van sin transacción al modificar y al cancelar. Modifica la 0014, punto 12.** Es el mismo patrón que el cierre de sesión de B (decisión 0015, punto 6):
   - con `open-in-view: false`, `findById` devuelve una copia que JPA no sigue;
   - los controles y las llamadas remotas corren sin transacción, y los cambios quedan en memoria;
   - al final, un solo `save` hace `merge` en una transacción corta. Por eso `modificar` y `cancelar` ahora sí llaman a `save`: la reserva ya no está administrada.
   - **Anexo C.1:** la garantía se mantiene, porque la base no cambia hasta el único guardado, que es atómico; cambia el mecanismo, que ya no es "en la misma transacción". Si el guardado choca por versión, la reserva queda como la dejó el otro pedido, y este responde 409.
   - **Anexo C.3:** se cumple tal cual. La inasistencia se registra primero, y la cancelación se guarda solo si ms-socios respondió.

4. **Guardar y avisar en una transacción corta, con el aviso después del `save`. Precisa la 0013, punto 9.** En `crear` y `modificar`, un `TransactionTemplate` hace el `save` y recién después `avisarSocio`, sobre la entidad que devuelve el `save`.
   - En `modificar`, el `merge` compara la versión antes de avisar: si alguien cambió la reserva mientras se consultaban las APIs, no se avisa de una modificación que no se guardó.
   - En `crear` se mantiene "primero se guarda, así el log lleva el id" (decisión 0013, punto 9). La transacción en la que se guarda y se avisa ahora es corta y empieza después de las llamadas remotas. Si el aviso falla, el rollback deshace el guardado.
   - **`TransactionTemplate` y no `@Transactional`:** un método de la misma clase no pasaría por el proxy. Es lo que ya usa B en `CierreServiceImpl` y en `ReasignacionServiceImpl`.
   - `cancelar` no avisa (decisión 0014, punto 6): alcanza con su `save`.

5. **Reevaluación: el evaluador corre sin transacción. Modifica la 0017, punto 1.**
   - **`reevaluar`:** deja de tener `@Transactional`. Lee la reserva, la evalúa con Horizons y Open-Meteo sin ninguna transacción abierta y la cambia en memoria. `evaluar` ya no avisa: devuelve el mensaje, o `null`. Al final, en un `TransactionTemplate`, guarda por `ReservaComandos` y, si pasó el control de versión, avisa.
   - **`cancelarReacomodoVencido`:** no hace llamadas remotas, pero se guarda igual, así el aviso también va después del control de versión.
   - **`ReevaluadorReserva` sigue siendo una clase aparte,** para que la lógica de cada reserva se pruebe sola. Ya no es por el proxy.
   - **`ReservaComandos`:** pasa a usarlo también D. No agrega flechas entre integrantes en el grafo del plan 1.
   - **Si el guardado choca:** `ReevaluacionService` lo atrapa aparte y lo registra con nivel `info`, con el id de la reserva y sin stack trace. No es un error: la reserva queda como la dejó el otro pedido, y la pasada siguiente la vuelve a leer. Los demás errores siguen en `warn` con su stack trace.

6. **El código de B no cambia. Lo que cambia para B (acordado):**
   - **Cierre manual (`CierreSesionService.cerrar`):** ya leía sin transacción y guardaba al final con `ReservaComandos.guardar`. Ahora, si la reserva cambió en el medio, el guardado falla y la respuesta es 409 `MODIFICACION_CONCURRENTE` en lugar de pisar el otro cambio. Los casos reales son otro cierre manual simultáneo o el cierre automático; la reevaluación y la reasignación solo tocan reservas futuras.
     - **El 409 sale después de las llamadas remotas:** las horas y el daño ya llegaron a ms-equipamiento, o la inasistencia a ms-socios.
     - **Reintentar es seguro:** las tres llamadas son idempotentes por `reservaId`, y vale la primera que llegó (decisión 0015, "Reintentos con datos distintos"). El reintento relee la reserva: si el otro cambio fue el cierre automático, la respuesta es 409 `TRANSICION_INVALIDA`, el caso que la 0015 ya documenta.
   - **Cierre automático (`CierreServiceImpl`):** el conflicto sale al confirmar el `TransactionTemplate`, cae en su `catch (RuntimeException)`, se registra como `warn` y la reserva se reintenta en la vuelta siguiente. Funciona bien. Como sugerencia, B lo puede atrapar con nivel `info`, como hace con `ConflictoException`.
   - **Reasignación (`ReasignacionServiceImpl.aplicar`):** se cierra la ventana entre la relectura y el commit. El conflicto cuenta como falla: ms-equipamiento reintenta el evento, o la reevaluación reintenta la reserva en la pasada siguiente.

## Consecuencias aceptadas

- **La reevaluación sube la versión de cada reserva que evalúa, en cada pasada.** `EvaluadorFactibilidadImpl` pone `evaluadoEn` con el reloj en cada llamada, y `registrarEvaluacion` o `confirmar` lo guardan en `ultimaEvaluacion`, así que el `merge` escribe aunque el veredicto y las advertencias no cambien. La única excepción es una CONFIRMADA fuera del alcance del pronóstico, que no cambia.
  - **Consecuencia:** si un socio modifica o cancela una reserva y la pasada la guarda entre la lectura y el guardado de ese pedido, el socio recibe 409 `MODIFICACION_CONCURRENTE`, aunque solo haya cambiado la evaluación.
  - **Por qué es aceptable:**
    - la ventana es la de un pedido, y la pasada corre una vez por hora;
    - el 409 dice que se puede reintentar, y reintentar es seguro;
    - lo que guardó la reevaluación es información real que el socio ve al consultar: la última evaluación y las advertencias.
  - **Alternativas descartadas:**
    - **No guardar cuando solo cambia `evaluadoEn`:** se pierde cuándo se evaluó por última vez, y comparar campo por campo es frágil.
    - **Sacar `ultimaEvaluacion` y las advertencias del control con `@OptimisticLock(excluded = true)`:** el `merge` del socio copiaría esos campos desde su copia vieja y pisaría la evaluación sin avisar.
    - **Reintentar solo en el servidor:** repetiría las llamadas remotas y escondería el conflicto.
- **La ventana entre el `save` y el commit.** El `merge` compara la versión apenas se llama al `save`, así que el caso esperado choca antes de avisar. Queda una ventana mínima: que otro pedido confirme entre el `save` y el commit de la transacción corta, donde no hay llamadas remotas. En ese caso el `UPDATE` falla al confirmar y el rollback deshace el `ultimoAviso` en la base. Lo único que queda es la línea del log que escribió `avisarSocio`.
  - **Alternativa:** que `AvisoServiceImpl` escriba el log en un `afterCommit`, registrando una `TransactionSynchronization` con `TransactionSynchronizationManager.registerSynchronization`.
  - **Por qué no ahora:**
    - `AvisoService` lo usan también A (`avisarVisitante`) y B (reasignación), y cambiar cuándo escribe el log cambia lo que esperan sus tests y la decisión 0005, punto 6;
    - la ventana no tiene llamadas remotas;
    - el aviso que ve el socio, el `ultimoAviso` de la reserva (dominio §4), queda bien igual.

## Lo que no resuelve

- **Dos `crear` simultáneos (R2 y R17).** Son filas nuevas, y `@Version` no las protege: los dos pueden pasar los controles. Resolverlo necesita una restricción o un bloqueo en la base. Sigue como limitación del documento 03.
- **Cancelación tardía con conflicto.** Si ms-socios ya registró la inasistencia y el guardado choca porque la reevaluación canceló la reserva por clima (R14) en ese momento, el reintento responde 409 `TRANSICION_INVALIDA`, y la inasistencia queda registrada: ms-socios no tiene cómo deshacerla. Antes era peor: el socio pisaba el motivo CLIMA con SOCIO, y la inasistencia quedaba igual.

## Alternativas

- **Bloqueo pesimista (`SELECT … FOR UPDATE`)** (punto 1): obliga a tener una transacción abierta durante las llamadas remotas, que es justo lo que se quiere evitar.
- **Un código nuevo para el conflicto** (punto 2): no está en A.4, y `MODIFICACION_CONCURRENTE` ya describe el caso.
- **409 `TRANSICION_INVALIDA` o 503** (punto 2): el primero puede ser falso, porque el otro cambio pudo ser solo una advertencia, y el segundo no corresponde, porque no hay ninguna dependencia caída.
- **Advice en `reserva/`** (punto 2): vale para todo el servicio, así que `config/` es más honesto. Ahí ya están `SeguridadConfig`, `ClockConfig` y `SwaggerConfig`, de D.
- **Un bean aparte con `@Transactional` para guardar y avisar** (punto 4): una clase más solo para eso.
- **Avisar antes de guardar** (puntos 4 y 5): el log de `crear` saldría sin id, y con un conflicto se avisaría de algo que no se guardó.

## Consecuencias

- **A:** nada que cambiar. Lee reservas por `ReservaConsultas` como antes. Si agrega `@Version` a una entidad suya, el mismo advice le da el 409.
- **B:**
  - `ReservaComandos.guardar` puede lanzar `OptimisticLockingFailureException`; la firma de A.6 no cambia;
  - sus tests pasan sin cambios;
  - después del merge, B actualiza la 0015 ("Carrera…" y "Recomendación a D"), la 0018 (consecuencia del tiempo de espera de ms-equipamiento) y la sección 17 de sus documentos 06 y 07;
  - la sugerencia del cierre automático (punto 6) es opcional.
- **C:** nada que cambiar. El evaluador ya no recibe una transacción abierta, y no la necesita.
- **D:** escribe "Adiciones (decisión 0020)" en `docs/contratos/interfaces-observaciones.md`, marca como resueltos los dos pendientes de la 0017 y documenta el arreglo en `docs/integrantes/d/06-reserva-version.md`.
- **`docs/plan-v2.md`:** se edita solo la fila del 409 de A.4, como hizo la decisión 0003. La frase de C.1 "en la misma transacción" no se edita: el punto 3 explica cómo se cumple ahora.
- **En el grafo del plan 1 no hay flechas nuevas entre integrantes:** `ReservaComandos` es de D.
