# 0026 · Noches públicas: inscripciones, lista de espera y concurrencia

Propone: Trinidad Sivoff (A) · Fecha: 09/11/2026 · Estado: aceptada (MR !61) · Amplía: dominio v4, proceso D, paso 4 (punto 9) · Modifica: `0005-esqueleto-ms-observaciones.md`, punto 5 (guardar antes de avisar)

## Contexto

El dominio v4 (R18, proceso D, pasos 2 y 3, y §9) y el plan v2 (Anexo A.4, Anexo A.5 y Anexo C.7) definen quién se inscribe, cuándo y con qué lugar. Para implementarlo quedan sin definir:

- cómo evitar que dos inscripciones simultáneas pasen el cupo o repitan el `orden`;
- en qué orden se controla al inscribirse y al cancelar, y qué pasa justo a la hora de inicio;
- si una reinscripción reutiliza la fila cancelada;
- si se avisa a los inscriptos cuando el instructor pasa la noche a CHARLA a mano, algo que el dominio dice solo para R19;
- qué responden los `POST` y qué muestran los dos `GET`.

El documento `docs/integrantes/a/10-noches-crear.md`, sección 17, dejó para esta tarea el control de concurrencia sobre la noche: `@Version` o bloqueo pesimista.

## Decisión

1. **Bloqueo pesimista sobre la fila de la noche.** Una consulta nueva de `NochePublicaRepository`, con `@Lock(PESSIMISTIC_WRITE)`, trae la noche bloqueada. No reemplaza a `findById`, así que las lecturas no bloquean.
   - **Quién lo toma:** inscribirse, cancelar y pasar a CHARLA, como primer paso de un `@Transactional`. Recién después se leen el cupo, las inscripciones y el `orden`.
   - **Por qué cierra la carrera:** el segundo pedido espera a que el primero confirme y, con el aislamiento por defecto de PostgreSQL (`READ COMMITTED`), sus lecturas siguientes ya ven lo que el primero guardó. El mismo bloqueo cierra el cupo, el `orden` (punto 3), la inscripción duplicada y la doble cancelación de una misma inscripción, que promovería a dos personas.
   - **Por qué `@Version` no alcanza:** una inscripción nueva es una fila nueva y no modifica la noche, así que no hay ningún `UPDATE` de la noche que pueda chocar.
   - **Por qué el motivo de `0020-reserva-version.md` no aplica:** esa decisión descartó el pesimista porque obligaba a tener una transacción abierta durante las llamadas remotas. Inscribirse, cancelar y pasar a CHARLA no hacen ninguna: usan tablas propias, el `Clock` y `AvisoService`, que depende solo del `Clock`. No se consulta a ms-socios ni a ms-equipamiento.
   - **Regla que queda:** ninguna llamada remota con el bloqueo tomado (ver "Costos").

2. **`NochePublica` no lleva `@Version`.** El bloqueo cierra el pendiente de "gana el último" de `docs/integrantes/a/10-noches-crear.md`, sección 17, para las operaciones de esta tarea: inscribirse, cancelar y pasar a CHARLA. Para que siga cerrado, en la tarea A.3 **R19, R20 (`quitarEquipo`) y finalizar tienen que tomar el mismo bloqueo.** R19 consulta el clima antes de tomarlo y vuelve a leer la noche una vez que lo tiene.

3. **El `orden` es `max(orden) + 1` bajo el bloqueo del punto 1.** Tiene la misma carrera que el cupo, y se cierra con el mismo bloqueo.
   - El máximo cuenta también las inscripciones CANCELADA. Si no las contara, quien tiene el número más alto y se reinscribe recibiría el mismo número.
   - Empieza en 1 en cada noche y puede tener huecos.
   - Lleva una restricción única `(noche_id, orden)` como última defensa. Con el bloqueo no debería saltar nunca; si saltara, respondería 500, porque commons no traduce ese error.
   - La promoción no cambia el `orden`. Por eso las confirmadas siempre tienen un número menor que las que esperan, que es lo que el Anexo C.7 necesita para R20. No hace falta renumerar.

4. **Orden de los controles al inscribirse.** El primero que falla define el error:
   1. la noche existe: 404 `NOCHE_NO_ENCONTRADA`;
   2. la noche no empezó (punto 6): 422 `R18_NOCHE_INICIADA`;
   3. la persona no tiene otra inscripción no cancelada en esa noche: 409 `INSCRIPCION_DUPLICADA`.

   Después, si las CONFIRMADA son menos que el cupo, queda CONFIRMADA; si no, EN_ESPERA. La hora va antes que la duplicada porque es una condición de la noche, igual para cualquier persona.

5. **Orden de los controles al cancelar.** Es el criterio de las reservas (`0014-consulta-y-cancelacion-reservas.md`, punto 1):
   1. la noche existe: 404 `NOCHE_NO_ENCONTRADA`;
   2. la inscripción existe **en esa noche**: 404 `INSCRIPCION_NO_ENCONTRADA`, también si el `iid` es de otra noche;
   3. la inscripción es de quien cancela: 403 `PROHIBIDO`;
   4. no está cancelada: 409 `TRANSICION_INVALIDA`;
   5. la noche no empezó (punto 6): 422 `R18_NOCHE_INICIADA`.

   El estado va antes que la hora porque "ya está cancelada" es cierto a cualquier hora, como en `0024-noches-crear.md`, punto 7.

6. **Límite del inicio.** Inscribirse y cancelar se aceptan solo con `ahora < inicio`, medido con el `Clock`: a la hora exacta del inicio ya se rechaza, como en `0024-noches-crear.md`, punto 7. Una noche FINALIZADA es 422 `R18_NOCHE_INICIADA` aunque su inicio fuera futuro. En CHARLA se puede, con el mismo cupo (R18).

7. **La reinscripción es una fila nueva.** La fila CANCELADA queda como historial, y la nueva recibe un `orden` nuevo, así que entra al final (R18). El control de duplicada del punto 4 mira solo las inscripciones no canceladas.

8. **Promoción y avisos.**
   - Al cancelar una CONFIRMADA, la EN_ESPERA de menor `orden` pasa a CONFIRMADA y se le avisa (proceso D, paso 3). Cancelar una EN_ESPERA no promueve a nadie ni cambia los números.
   - **La promoción no compara con el cupo.** Depende de esta regla: si hay alguien EN_ESPERA, las CONFIRMADA son exactamente el cupo. Así, una CONFIRMADA que cancela siempre deja un lugar para la primera de la lista.
   - Se avisa también al inscribirse, con el resultado: confirmada o en lista de espera.
   - Quien cancela no recibe aviso, como en las reservas (`0014-consulta-y-cancelacion-reservas.md`, punto 6). Su inscripción conserva el `ultimoAviso` anterior, y el estado que vale es el del campo `estado`.
   - **Modifica `0005-esqueleto-ms-observaciones.md`, punto 5 (guardar antes de avisar).** Su sección Consecuencias, punto de A, decía que A guarda después de avisar. Primero se guarda, así el log puede llevar el id, y después se avisa sobre la entidad administrada, en la misma transacción. Es el mismo ajuste que hizo D en `0013-proceso-a-reservas.md`, punto 9. Si algo falla, el rollback deshace la inscripción y el aviso guardado; la línea del log ya escrita queda (documento 11, sección 17).

9. **Se avisa a los inscriptos al pasar a CHARLA a mano. Amplía el dominio,** que pide ese aviso solo para R19; el proceso D, paso 4, no dice nada para el pase manual.
   - **Por qué:** para quien pensaba usar un telescopio, el cambio es el mismo que en R19.
   - **A quién:** a las inscripciones CONFIRMADA y EN_ESPERA, y no a las CANCELADA.
   - **Cómo:** con `AvisoService.avisarVisitante`, en la transacción de `NocheService.pasarACharla`, después de tomar el bloqueo del punto 1. Así, quien se inscribe en ese momento recibe el aviso o ve la noche ya en CHARLA. El orden de los controles sigue siendo el de `0024-noches-crear.md`, punto 7.
   - **Alcance:** los avisos de R19 y del último equipo de R20 son de la tarea A.3.

10. **Respuestas de los `POST`.** `POST /api/noches/{id}/inscripciones` no lleva cuerpo, porque la persona sale del `sub` del token, y responde 201 con el `InscripcionDTO`, **sin `Location`**: el Anexo A.5 no tiene un `GET` de una inscripción, así que esa URL daría error. `POST …/cancelacion` responde 200 con el `InscripcionDTO`, como la cancelación de una reserva y `0024-noches-crear.md`, punto 8.

11. **Los dos `GET` incluyen las CANCELADA,** sin filtros ni páginas, como `GET /api/noches` con todos los estados (`0024-noches-crear.md`, punto 9).
    - `GET /api/noches/{id}/inscripciones` ordena por `orden`. Si la noche no existe, 404 `NOCHE_NO_ENCONTRADA`.
    - `GET /api/noches/inscripciones/mias` ordena por id.
    - `confirmadas` y `enEspera` de `NocheDTO` no cuentan las CANCELADA.

12. **`nocheId` es un `Long`, sin `@ManyToOne` ni clave foránea.** Es el campo que pide el `InscripcionDTO`, y evita cargas LAZY y cascadas. La noche se comprueba al inscribirse (punto 4), y ningún endpoint borra noches.

## Costos

- **Las inscripciones de una misma noche se atienden de a una.** Las de otras noches no esperan, y las lecturas tampoco. No puede haber deadlock entre estas operaciones, porque cada una toma una sola noche y la toma primero.
- **Si una transacción se queda con el bloqueo,** los demás pedidos de esa noche esperan, y cada uno ocupa una conexión del pool (HikariCP, 10 por defecto; el `application.yml` no lo cambia). Si se juntan suficientes, el pool se agota y también esperan las demás operaciones de ms-observaciones: el efecto no queda limitado a esa noche.
- **Decisión: sin timeout de bloqueo; alcanza con que las transacciones sean cortas.**
  - La transacción no llama a nada externo ni espera a una persona: dura lo que tardan unas pocas sentencias SQL.
  - Si el proceso muere, PostgreSQL libera el bloqueo al cerrarse la conexión.
  - Si la base o la JVM se cuelgan, un timeout no resuelve nada, porque todo el servicio está afectado.
  - La protección es la regla del punto 1: `InscripcionService` no inyecta ningún cliente, y `NocheService.pasarACharla` no llama a ninguno.
- **Alternativas de timeout descartadas:**
  - **`jakarta.persistence.lock.timeout` con un valor positivo:** Hibernate 6.6.53, la versión de Spring Boot 3.5.16, lo ignora en PostgreSQL. Se comprobó leyendo la clase `PostgreSQLDialect`: `supportsWait()` devuelve `false`, y el `FOR NO KEY UPDATE` sale sin espera máxima. Parecería protegido sin estarlo. Hibernate genera `FOR NO KEY UPDATE` (visto en el log de la suite). Dos pedidos sobre la misma noche se excluyen igual que con `FOR UPDATE`; solo deja pasar el `FOR KEY SHARE` de una clave foránea que apunta a esa fila.
  - **`NOWAIT` (timeout 0):** falla apenas hay otro pedido en curso, con el mismo rechazo falso de `OPTIMISTIC_FORCE_INCREMENT` (ver "Alternativas").
  - **`SET LOCAL lock_timeout` o `@Transactional(timeout = …)`:** acotan la espera, pero hoy ese error saldría como 500, porque commons no lo traduce. Responderlo bien exige un código nuevo en el Anexo A.4 y otro manejador, para un caso que no ocurre en el funcionamiento normal.

## Alternativas

- **`@Version` común en `NochePublica`** (punto 1): no detecta la carrera, porque la noche no cambia.
- **`OPTIMISTIC_FORCE_INCREMENT`** (punto 1): cierra la carrera, pero de varios pedidos simultáneos gana uno, y los demás reciben 409 aunque haya lugar. El choque sale al confirmar, después de avisar, así que cada perdedor deja en el log un aviso de algo que no se guardó: la ventana que `0020-reserva-version.md` aceptó por mínima acá sería el caso normal. Además, habría que ampliar la fila del 409 del Anexo A.4.
- **Contador en la noche con `UPDATE` condicional** (punto 1): cierra solo el cupo, y es otro dato para mantener sincronizado, también en R20.
- **Aislamiento `SERIALIZABLE`** (punto 1): la base aborta a uno de los dos y hay que reintentar, con el mismo rechazo falso.
- **Índice único parcial sobre las no canceladas** (punto 1): solo evita los duplicados. JPA no lo puede declarar, y haría falta tocar `data-catalogo.sql` (C) o `application.yml` (D).
- **`@Version` además del bloqueo** (punto 2): con todas las operaciones serializadas por el bloqueo, no agrega protección.
- **`orden` con una secuencia o con el id** (punto 3): cerraría la carrera, pero no sería un número por noche.
- **Máximo solo sobre las no canceladas** (punto 3): quien tiene el número más alto y se reinscribe repetiría su número.
- **Renumerar la lista al promover** (punto 3): R20 ya funciona sin renumerar (Anexo C.7), y serían más escrituras.
- **Controlar la duplicada antes que la hora** (punto 4): obligaría a una consulta para rechazar algo que se decide con la noche.
- **403 para un `iid` de otra noche** (punto 5): en esa noche la inscripción no existe.
- **La hora antes que el estado al cancelar** (punto 5): una inscripción ya cancelada daría 422 después del inicio, y 409 antes.
- **Aceptar a la hora exacta del inicio** (punto 6): R18 dice "hasta que la noche empieza", y el pase a CHARLA ya usa ese mismo límite.
- **Reactivar la fila cancelada** (punto 7): se pierde el historial, y el aviso anterior quedaría en la inscripción nueva.
- **Avisar también al cancelar** (punto 8): el dominio no lo pide, y la persona ve el resultado en la respuesta.
- **No avisar al pasar a CHARLA a mano** (punto 9): es lo que dice el dominio al pie de la letra, pero el visitante solo se enteraría consultando la noche.
- **201 con `Location`** (punto 10): apuntaría a una URL que no existe.
- **204 en la cancelación** (punto 10): obligaría a un `GET` para ver cómo quedó.
- **Ocultar las CANCELADA en los `GET`** (punto 11): el `InscripcionDTO` trae el `estado`, y quien consulta las puede distinguir.
- **`@ManyToOne` a la noche** (punto 12): agrega carga LAZY y cascadas para un dato que solo se usa como identificador.

## Consecuencias

- **Anexos A.2, A.4, A.5 y A.6:** no cambian. Todos los códigos ya existen, y `ConcurrenciaAdvice` no interviene.
- **`docs/dominio-v4.md`:** no se edita. La ampliación del punto 9 queda en esta decisión.
- **A, en la tarea A.3, tiene dos obligaciones:**
  - R19, R20 y finalizar toman el bloqueo del punto 1 (punto 2), sin llamadas remotas mientras lo tienen;
  - R20 devuelve a la lista de espera a las confirmadas que queden afuera del cupo nuevo, para que se siga cumpliendo la regla del punto 8. Conservan su `orden`.
- **D revisa el MR, que cambia archivos suyos:**
  - tres líneas de `AvisoServiceImplTest`, porque `Inscripcion` ya no tiene un constructor público sin argumentos;
  - a pedido de D, la línea del log de `AvisoServiceImpl.avisarVisitante`, con su test, que `0005-esqueleto-ms-observaciones.md` (Consecuencias, punto de D) le había asignado;
  - a pedido de D, `docs/contratos/interfaces-observaciones.md`, que decía que `Inscripcion` era provisoria.
- **B y C:** nada que cambiar.
- **En el grafo del plan (sección 1) no hay flechas nuevas entre integrantes:** `N --> AV` ya existe.
