# 06 · Bloqueo optimista en la reserva y llamadas remotas fuera de la transacción
Autora: Valentina Bolaño (D) · MR: !35 · Estado: implementado y probado (950 tests de ms-observaciones en verde) · Decisiones: `docs/decisiones/0020-reserva-version.md` (modifica la 0014, punto 12, y la 0017, punto 1; precisa la 0013, punto 9) · Menciona: 0003, 0015 y 0018 · Contrato: `docs/contratos/interfaces-observaciones.md`

## 1. Objetivo funcional

Que dos cosas que cambian la misma reserva al mismo tiempo no se pisen. Antes, si un socio cancelaba mientras la reevaluación horaria consultaba el clima, la reevaluación podía guardar encima y dejar la reserva confirmada otra vez. Ahora gana el primero que guarda, y el segundo se entera: si es una persona, recibe un 409 que dice que puede reintentar; si es la tarea, vuelve a mirar la reserva en la pasada siguiente.

Además, un pedido que espera a otro servicio o a una API externa ya no tiene tomada una conexión a la base mientras espera.

## 2. Relación con el dominio

- **Proceso A y Anexo C.1 (crear y modificar):** si algo falla, la reserva queda exactamente como estaba.
- **R15 y Anexo C.3 (cancelar):** primero la inasistencia, y el cambio local solo si ms-socios respondió.
- **Proceso B (R14 y R16):** la reevaluación no pisa una cancelación del socio. La tabla de estados del dominio §11 no tiene una transición de CANCELADA a CONFIRMADA.
- **Proceso C (cierre y reasignación de B):** usan el mismo guardado y quedan protegidos sin cambiar su código.
- **Dominio §8:** cada reserva se procesa por separado, y una falla en una no corta las demás.

## 3. Responsabilidad arquitectónica

`Reserva`, `ReservaService`, `ReservaComandos`, la reevaluación y `config/ConcurrenciaAdvice` son de D (plan 2.6). El cierre y la reasignación de B guardan por `ReservaComandos`, así que reciben la protección sin que se toque su código. No se cambia commons: el 409 se arma con `ConflictoException` y `Problemas`, como en ms-equipamiento.

**Qué no le corresponde a esta tarea:** cambiar el código de B, cambiar cuándo escribe el log `AvisoService`, y la carrera entre dos `crear` (sección 17).

## 4. Decisiones de diseño

| Tema | Alternativas | Elegida y por qué |
|---|---|---|
| Control de concurrencia | Bloqueo pesimista; nada | **`@Version`, bloqueo optimista:** no necesita una transacción abierta mientras se espera a las APIs, y es lo que ya usa `Equipo` (decisión 0003) |
| Tipo de la versión | `Long` | **`long` primitivo:** con `null`, Spring Data trataría la fila como nueva |
| Filas que ya existen | Borrar el volumen; `columnDefinition` | **`@ColumnDefault("0")`:** PostgreSQL completa con 0 las filas existentes en el `ALTER` |
| Respuesta al conflicto | Un código nuevo; `TRANSICION_INVALIDA`; 503 | **409 `MODIFICACION_CONCURRENTE`,** que ya estaba en A.4. Se amplía la fila del 409 (acordado con B) |
| Dónde se traduce | En commons; en `reserva/` | **`config/ConcurrenciaAdvice`:** vale para todo el servicio, sin tocar commons |
| Transacción durante las llamadas remotas | Mantenerla | **Leer una copia, decidir sin transacción y guardar una sola vez al final,** como el cierre de B (decisión 0015, punto 6) |
| Guardar y avisar | Avisar antes; un bean aparte | **`TransactionTemplate`, con el `save` primero y el aviso después,** sobre la entidad que devuelve el `save` |
| Conflicto en la tarea | `warn` con stack trace | **`info`, con el id y sin stack trace:** no es un error, y la pasada siguiente lo resuelve |

Las consecuencias que se aceptan (la versión que sube en cada pasada y la ventana entre el `save` y el commit) están en la sección 17 y en la 0020.

## 5. Estructura de archivos

| Archivo | Nuevo o modificado | Responsabilidad |
|---|---|---|
| `reserva/Reserva.java` | Modificado | Campo `version` con `@Version` y `@ColumnDefault("0")` |
| `config/ConcurrenciaAdvice.java` | Nuevo | 409 `MODIFICACION_CONCURRENTE` |
| `reserva/ReservaService.java` | Modificado | Sin transacción durante las llamadas remotas; `guardarYAvisar` |
| `reserva/ReservaComandos.java` | Modificado (javadoc) | Lo usa también la reevaluación; puede fallar por versión |
| `reevaluacion/ReevaluadorReserva.java` | Modificado | Evalúa sin transacción; guarda y avisa al final |
| `reevaluacion/ReevaluacionService.java` | Modificado | El conflicto en `info` |
| test `reserva/ReservaVersionTest.java` | Nuevo | `@Version` contra PostgreSQL |
| test `config/ConcurrenciaAdviceTest.java` | Nuevo | El 409 con el controller real |
| tests `reserva/ReservaService*Test.java` (5) | Modificados | Orden, sin transacción y conflictos |
| tests `reevaluacion/*Test.java` (3) | Modificados | Orden, conflicto y log |
| `docs/decisiones/0020-reserva-version.md` | Nuevo | La decisión |
| `docs/plan-v2.md` | Modificado | Solo la fila del 409 de A.4 |

## 6. Explicación del código

- **`Reserva.version`:** la sube Hibernate en cada `UPDATE`. Cuando se guarda una copia leída antes, el `merge` la compara con la de la fila y falla si cambió. Nadie la asigna a mano.
- **`ConcurrenciaAdvice.conflictoDeVersion`:** recibe la `OptimisticLockingFailureException`, que puede salir del `save` o del commit de un `TransactionTemplate`, y responde 409 con el formato de commons.
- **`ReservaService.modificar` y `cancelar`:** leen la reserva con `findById`, que fuera de una transacción devuelve una copia. Hacen los controles y las llamadas remotas, cambian la copia en memoria y guardan al final. Si el estado no permite el cambio, el 409 sale antes de llamar a nadie (`verificarModificable` y `verificarCancelable`, decisiones 0013 y 0014).
- **`ReservaService.guardarYAvisar`:** la única escritura de `crear` y `modificar`, en un `TransactionTemplate`: `save`, y después `avisarSocio` sobre la entidad que devolvió el `save`.
- **`ReevaluadorReserva.reevaluar`:** lee, evalúa sin transacción y cambia en memoria. `evaluar` devuelve el aviso, en lugar de mandarlo. `guardarYAvisar` guarda por `ReservaComandos` y después avisa, en un `TransactionTemplate`.
- **`ReevaluadorReserva.cancelarReacomodoVencido`:** usa el mismo guardado, así el aviso va después del control de versión.
- **`ReevaluacionService.cambioMientrasSeProcesaba`:** registra el conflicto con nivel `info` y el id, sin stack trace. Lo llaman los dos recorridos de reservas.

## 7. Flujo de ejecución

```mermaid
sequenceDiagram
    participant S as Socio
    participant RS as ReservaService
    participant EQ as ms-equipamiento / ms-socios / evaluador
    participant RE as Reevaluación
    participant DB as PostgreSQL
    S->>RS: PUT /api/reservas/42
    RS->>DB: findById (copia, versión 3)
    RS->>EQ: controles y evaluación, sin transacción
    RE->>DB: guarda la reserva 42 (versión 3 → 4)
    RS->>DB: TransactionTemplate: save (merge compara 3 con 4)
    DB-->>RS: OptimisticLockingFailureException
    RS-->>S: 409 MODIFICACION_CONCURRENTE (sin aviso)
```

Sin conflicto, el `save` pasa, `avisarSocio` registra el aviso en la misma transacción, y la respuesta es 200 con la reserva modificada.

## 8. Interacciones

| Con quién | Qué cambia | Si falla |
|---|---|---|
| ms-equipamiento, ms-socios | Se llaman sin transacción abierta | Igual que antes: 503 o 404, y la reserva queda como estaba, porque no se guardó nada |
| Horizons y Open-Meteo (por el evaluador de C) | Se consultan sin transacción abierta | Igual que antes (dominio §8) |
| PostgreSQL | Una escritura corta al final de cada operación | Si choca por versión: 409 en la API, `info` en la tarea |

## 9. Persistencia

- **Columna nueva:** `version bigint default 0 not null` en `observaciones.reserva`. Con `ddl-auto: update`, Hibernate la agrega con un `ALTER`, y PostgreSQL completa con 0 las filas existentes.
- **Cuándo sube:** cada `UPDATE` la sube en uno, también cuando solo cambian las advertencias (la colección) o el aviso.
- **La reevaluación escribe en casi todas las pasadas,** porque `evaluadoEn` cambia en cada evaluación (sección 17).
- **Copias en lugar de entidades administradas:** `modificar`, `cancelar` y la reevaluación trabajan sobre copias que JPA no sigue, y `save` hace `merge`. La colección de advertencias es `EAGER`, así que leerla fuera de una transacción no da `LazyInitializationException`.

## 10. Validaciones y reglas

| Regla | Dónde |
|---|---|
| C.1: si falla, queda como estaba | `ReservaService.modificar`: todo en memoria hasta un único `save` |
| C.3: lo remoto primero | `ReservaService.cancelar`: inasistencia y después `save` |
| No se avisa de algo que no se guardó | `guardarYAvisar` en `ReservaService` y en `ReevaluadorReserva`: el aviso va después del `save` |
| No se pisa un cambio ajeno | `@Version` en `Reserva` |

## 11. Manejo de errores

| Caso | Respuesta |
|---|---|
| Conflicto de versión en un pedido: modificar, cancelar o el cierre de B. Crear no puede chocar, porque inserta una fila nueva | 409 `MODIFICACION_CONCURRENTE` |
| Conflicto en la reevaluación | `info` con el id, sin stack trace; la reserva queda como la dejó el otro pedido |
| Conflicto en el cierre automático de B | `warn` en `CierreServiceImpl`; se reintenta en la vuelta siguiente |

```json
{
  "type": "https://club-astronomico.local/errores/conflicto",
  "title": "Conflicto con el estado actual",
  "status": 409,
  "detail": "Otro pedido cambió el mismo recurso mientras se procesaba este; se puede reintentar",
  "instance": "/api/reservas/42",
  "codigo": "MODIFICACION_CONCURRENTE"
}
```

## 12. Seguridad

No cambia. El 409 de versión solo puede salir después de los controles de 404 y 403, porque el guardado es lo último. Una persona sin permiso sobre la reserva nunca lo ve.

## 13. Pruebas

`cd ms-observaciones && ./mvnw clean test`: 950 tests en verde, 22 nuevos.

| Test | Contra | Qué prueba |
|---|---|---|
| `ReservaVersionTest` (4) | PostgreSQL | Arranca en 0 y sube en cada cambio. De dos copias, la segunda en guardar falla y no pisa a la primera. Releer y reintentar funciona. Una fila insertada sin la columna de versión se lee con 0 y se puede cambiar |
| `ConcurrenciaAdviceTest` (2) | Controller real | 409 con el formato de commons al modificar y al cancelar |
| `ReservaServiceTransaccionTest` (+5) | PostgreSQL | Ninguna llamada remota corre con transacción al crear, al modificar ni al cancelar tarde. Si el socio cancela mientras se modifica, `modificar` falla por versión, la reserva queda cancelada y sin aviso nuevo. Si otro pedido cambia la reserva mientras se registra la inasistencia, el `save` falla y el reintento cancela |
| `ReservaServiceCrearTest` (+1), `ModificarTest` (+2), `CancelarTest` (+1) | Mockito | El orden: llamadas remotas, transacción, `save`, aviso y commit. Si el `save` choca, no se avisa y hay rollback. Ningún rechazo guarda |
| `ReevaluadorReservaTest` (+3) | Mockito | El mismo orden en la reevaluación. Si el guardado choca, no se avisa, también en el reacomodo vencido |
| `ReevaluacionServiceTest` (+2) | Mockito y log | El conflicto sale con nivel `info`, con el id y sin stack trace, y la pasada sigue |
| `ReevaluacionTransaccionTest` (+2) | PostgreSQL | El evaluador corre sin transacción. Si el socio cancela mientras se evalúa el clima, la reserva queda cancelada, sin aviso de la reevaluación, y la pasada sigue con las demás |

Los conflictos se prueban sin hilos ni esperas: el evaluador o el cliente falso, dentro de su propia llamada, hace el cambio concurrente. Lo que se confirma ahí es lo mismo que haría otro pedido en ese momento.

**Lo que no se probó con tests:**
- **El `ALTER` sobre un volumen que ya tiene reservas.** El test inserta una fila sin la columna en una tabla creada con ella, así que prueba el valor por defecto, pero no el `ALTER` que hace Hibernate. Se prueba a mano. PostgreSQL no publica su puerto, así que la consulta se hace adentro del contenedor, por el socket local, donde no se pide contraseña. El usuario es el de `OBSERVACIONES_DB_USER` en `.env` (`observaciones_user` en `.env.example`), y la base es `club` (`POSTGRES_DB` del compose).
  1. En `develop`: `./scripts/build-all.sh`, después `docker compose up --build -d`, y crear una reserva con socio.pleno (contraseña `club123`).
  2. `git switch fix/d-reserva-version`, después `./scripts/build-all.sh` y `docker compose up --build -d ms-observaciones`, sin `down -v`.
  3. En el log no tiene que aparecer un error del `ALTER`. Ninguno de los dos comandos tiene que mostrar nada:
     ```bash
     docker compose logs ms-observaciones | grep -i "Error executing DDL"
     ```
     ```powershell
     docker compose logs ms-observaciones | Select-String -Pattern "Error executing DDL"
     ```
  4. La reserva vieja tiene que tener versión 0:
     ```bash
     docker compose exec postgres psql -U observaciones_user -d club -c "select id, estado, version from observaciones.reserva order by id;"
     ```
  5. Cancelarla (`POST /api/reservas/{id}/cancelacion`): 200, y la misma consulta tiene que dar versión 1.
- **La ventana entre el `save` y el commit** (sección 17): reproducirla necesitaría intercalar dos transacciones dentro del flush de Hibernate.
- **El 409 del cierre de B de punta a punta con un conflicto real:** el advice está probado, y el código de B no cambió.
- **Las colecciones E2E,** que siguen pendientes (documento 05).

## 14. Configuración

No hay parámetros ni dependencias nuevas. `TransactionTemplate` lo crea Spring Boot, y es el mismo bean que usa B. La columna la agrega `ddl-auto: update`.

## 15. Integración con el resto

- **Usa:** `ConflictoException` y `Problemas` de commons (B), y `EvaluadorFactibilidad` (C), sin cambios.
- **Ofrece:**
  - `ReservaComandos.guardar`, que ahora puede fallar por versión;
  - el 409 `MODIFICACION_CONCURRENTE` para todo ms-observaciones;
  - la fila del 409 de A.4, ampliada.
- **B:** no cambia código. Después del merge actualiza la 0015, la 0018 y sus documentos 06 y 07 (decisión 0020, "Consecuencias").
- **A y C:** nada.

## 16. Relación con el enunciado

- **Persistencia con estrategia explicada:** bloqueo optimista y una columna agregada sin perder datos.
- **Errores coherentes:** el 409 con ProblemDetail, el mismo código en los dos servicios que lo usan.
- **Resiliencia:** una API externa lenta ya no tiene tomada una conexión a la base.

## 17. Limitaciones y pendientes

- **La reevaluación sube la versión en cada pasada.** Un socio que modifica o cancela justo cuando la pasada guarda su reserva recibe 409, aunque solo haya cambiado la evaluación. Reintentar es seguro. Las alternativas descartadas están en la 0020.
- **La ventana entre el `save` y el commit.** Si otro pedido confirma justo ahí, el aviso no queda guardado, pero su línea de log ya se escribió. La alternativa sería escribir el log en un `afterCommit`; no se hizo porque cambia `AvisoService`, que usan A y B (0020).
- **Dos `crear` simultáneos (R2 y R17):** `@Version` no protege filas nuevas. Sigue como en el documento 03.
- **Cancelación tardía con conflicto:** la inasistencia puede quedar registrada si la reevaluación canceló por clima en ese momento (0020).
- **El estado de la 0020:** pasa a "aceptada (MR !35)" después del merge, en un commit de documentación, como las anteriores.
