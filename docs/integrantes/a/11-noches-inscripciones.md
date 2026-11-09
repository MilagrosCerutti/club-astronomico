# 11 · Inscripciones y lista de espera de las noches públicas
Autora: Trinidad Sivoff (A) · MR: pendiente · Estado: en desarrollo (secciones 1 a 4) · Decisiones que usa: `0005-esqueleto-ms-observaciones.md` (punto 5), `0013-proceso-a-reservas.md` (punto 9), `0014-consulta-y-cancelacion-reservas.md` (puntos 1 y 6), `0020-reserva-version.md`, `0024-noches-crear.md` (puntos 1, 7, 8 y 9) y `0026-noches-inscripciones.md` (propuesta)

## 1. Objetivo funcional

Las noches públicas ya se pueden crear (documento 10), pero nadie podía anotarse.

Con esta tarea:

- una persona con cuenta se inscribe en una noche, siempre a su propio nombre;
- si hay lugar, queda confirmada; si no, queda en lista de espera con su número de orden;
- cada persona puede cancelar solo su inscripción, hasta que la noche empiece;
- cuando alguien confirmado cancela, la primera persona en espera pasa a confirmada y se le avisa;
- quien cancela y se vuelve a inscribir entra al final;
- los instructores y la comisión ven los inscriptos de una noche, y cada persona ve sus propias inscripciones;
- cada noche muestra cuántas personas hay confirmadas y en espera;
- si un instructor pasa la noche a charla, se avisa a los inscriptos;
- dos personas que se inscriben al mismo tiempo no pueden pasar el cupo.

El clima de las 24 h previas (R19), los equipos que se rompen (R20) y el cierre de la noche quedan para la tarea A.3.

## 2. Relación con el dominio

- **Proceso D, paso 2:** una persona con rol VISITANTE se inscribe, una sola vez por noche y hasta que empieza. Con lugar queda CONFIRMADA; sin lugar, EN_ESPERA con su número de orden.
- **Proceso D, paso 3:** si un confirmado cancela, se promueve al primero en espera y se le avisa.
- **Proceso D, paso 4 (solo la parte manual):** el dominio dice que el instructor puede pasar la noche a CHARLA, pero no que se avise a los inscriptos. Avisarles amplía lo que dice el dominio, que lo pide solo para R19 (`0026-noches-inscripciones.md`, punto 9).
- **R18:**
  - sin lugar, el visitante queda en lista de espera por orden de inscripción;
  - al cancelar, se promueve automáticamente al primero de la lista;
  - cada persona tiene a lo sumo una inscripción no cancelada por noche;
  - se puede inscribir o cancelar hasta que la noche empieza, también en CHARLA y con el mismo cupo;
  - quien cancela y se vuelve a inscribir entra al final;
  - el orden es un número creciente por noche.
- **R19 y R20:** no se aplican en esta tarea. El `orden` ya queda como lo necesita R20: las confirmadas de mayor `orden` vuelven a la lista y quedan delante de las que ya esperaban (Anexo C.7).
- **Avisos (dominio §4):** avisar es guardar el aviso en la inscripción y registrarlo en el log. No hay mails.
- **Estados (dominio §6, proceso D, último párrafo):** la inscripción se modela con un enum y validaciones, sin el patrón State.
- **Permisos (dominio §9):** inscribirse y cancelar exigen VISITANTE, y solo sobre la inscripción propia. Socios, instructores y comisión también pueden, porque VISITANTE es el rol por defecto del realm. Consultar los inscriptos de una noche es de INSTRUCTOR y COMISION.
- **Fallas (dominio §8):** no aplica, porque esta tarea no llama a ningún otro servicio ni a APIs externas (sección 3).
- **Contratos:** rutas y `InscripcionDTO` del Anexo A.5, enum `EstadoInscripcion` del Anexo A.2 y códigos del Anexo A.4: `INSCRIPCION_DUPLICADA`, `INSCRIPCION_NO_ENCONTRADA`, `NOCHE_NO_ENCONTRADA`, `TRANSICION_INVALIDA`, `PROHIBIDO` y `R18_NOCHE_INICIADA`. Ninguno cambia.

## 3. Responsabilidad arquitectónica

- **Por qué A y por qué ms-observaciones:** el plan (sección 3) le da a A el paquete `noche`, con el proceso D.
- **Por qué la inscripción vive junto a la noche:** el cupo es un dato de la noche. Con las dos en la misma base, el control del cupo y la inscripción entran en una sola transacción local, que es lo que permite cerrar la carrera (sección 4.1).
- **Qué se pide a otros, sin tocar su código:**
  - a D, avisar por `AvisoService.avisarVisitante`. Es la flecha de `noche` a `aviso` del grafo del plan (sección 1);
  - a D, el bean `Clock` y `SeguridadConfig`;
  - a commons, las excepciones y el manejador de errores.
- **La persona sale del token.** `visitanteSub` es el `sub` del JWT y nunca un campo del cuerpo. Por eso no se llama a Keycloak ni a ms-socios: una persona con el rol VISITANTE puede inscribirse sea socia o no (dominio §9).
- **Sin llamadas remotas.** Inscribirse y cancelar usan dos tablas propias, el `Clock` y `AvisoService`, que depende solo del `Clock`. No hay flechas nuevas entre integrantes en el grafo del plan.
- **Dónde va cada cosa:**
  - `InscripcionService` es una clase nueva, sin interfaz. El Anexo A.6 no pide nada de inscripciones, y `NochePublicaService` es un contrato que usan D y B, con el mismo criterio de `0024-noches-crear.md`, punto 1;
  - `NocheService` usa el repositorio de inscripciones, que también es de A, para los conteos y para avisar al pasar a CHARLA.
- **Lo único ajeno que cambia:** tres líneas de `AvisoServiceImplTest`, de D, que usan `new Inscripcion()`. La entidad real ya no tiene ese constructor público (sección 4.3). D es revisora del MR.
- **Lo que no le corresponde a esta tarea:**
  - R19, R20 y la finalización automática (tarea A.3);
  - `SeguridadConfig`, que es de D;
  - la línea del log de `AvisoServiceImpl` que todavía no dice a quién se avisa, que `0005-esqueleto-ms-observaciones.md` le asigna a D en sus Consecuencias.

## 4. Decisiones de diseño

Lo que el plan y el dominio no definen está en `0026-noches-inscripciones.md`.

### 4.1 Que dos inscripciones a la vez no pasen el cupo

El problema: dos pedidos leen "queda un lugar" al mismo tiempo, y los dos se confirman.

| Alternativa | ¿Cierra el cupo? | Por qué sí o por qué no |
|---|---|---|
| `@Version` común en `NochePublica` | No | La inscripción es una fila nueva y la noche no cambia: no hay `UPDATE` de la noche que pueda chocar |
| `OPTIMISTIC_FORCE_INCREMENT` | Sí | De varios pedidos simultáneos gana uno, y los demás reciben 409 aunque haya lugar. El choque sale al confirmar, después de avisar, así que cada perdedor deja en el log un aviso de algo que no se guardó. Además, habría que ampliar la fila del 409 del Anexo A.4 |
| **`PESSIMISTIC_WRITE` sobre la noche** (elegida) | Sí | El segundo pedido espera a que termine el primero y lee el dato ya actualizado. No hay 409 falsos ni cambios de contrato (`0026-noches-inscripciones.md`, punto 1) |
| Contador en la noche con `UPDATE` condicional | Solo el cupo | Es otro dato para mantener sincronizado, también cuando llegue R20 |
| Aislamiento `SERIALIZABLE` | Sí | La base aborta a uno de los dos y hay que reintentar: el mismo 409 falso |
| Índice único parcial | No | Solo evita los duplicados. JPA no lo puede declarar, y haría falta tocar `data-catalogo.sql` (C) o `application.yml` (D) |

**Por qué acá el pesimista sí sirve.** `0020-reserva-version.md` lo descartó para las reservas porque obligaba a tener una transacción abierta durante las llamadas remotas. Inscribirse y cancelar no tienen llamadas remotas, así que ese motivo no aplica y la transacción es corta.

**Qué operaciones toman el bloqueo:** inscribirse, cancelar y pasar a CHARLA. Lo toman primero, y recién después leen el cupo, las inscripciones y el `orden`. Así, dos cancelaciones simultáneas de la misma inscripción no promueven a dos personas: la segunda ya la ve cancelada. Y quien se inscribe mientras la noche pasa a CHARLA recibe el aviso o llega después del cambio, sin quedar en el medio.

**`NochePublica` no necesita `@Version`** (`0026-noches-inscripciones.md`, punto 2). El bloqueo cierra el pendiente de "gana el último" de la sección 17 del documento 10 para las operaciones de esta tarea: inscribirse, cancelar y pasar a CHARLA. Para que siga cerrado, en la tarea A.3 R19, R20 (`quitarEquipo`) y finalizar tienen que tomar el mismo bloqueo, y eso también queda escrito en `0026-noches-inscripciones.md`, punto 2.

### 4.2 Si una transacción se queda con el bloqueo

Mientras una transacción tiene el bloqueo, los demás pedidos de esa noche esperan, y cada uno ocupa una conexión del pool (HikariCP, 10 por defecto; el `application.yml` no lo cambia). Si se juntan suficientes pedidos esperando, el pool se agota y también esperan las demás operaciones de ms-observaciones. El efecto no queda limitado a esa noche.

**Decisión: sin timeout de bloqueo; alcanza con que las transacciones sean cortas** (`0026-noches-inscripciones.md`, "Costos"). La transacción no llama a nada externo ni espera a una persona, así que dura lo que tardan unas pocas sentencias SQL. Si el proceso muere, PostgreSQL libera el bloqueo al cerrarse la conexión. Si la base o la JVM se cuelgan, un timeout no resuelve nada, porque todo el servicio está afectado.

| Alternativa | Por qué no |
|---|---|
| `jakarta.persistence.lock.timeout` con un valor positivo | Hibernate 6.6.53, la versión de Spring Boot 3.5.16, lo ignora en PostgreSQL: `PostgreSQLDialect.supportsWait()` devuelve `false`, y el `FOR UPDATE` sale sin espera máxima. Parecería protegido sin estarlo |
| `NOWAIT` (timeout 0) | Falla apenas hay otro pedido en curso: es el mismo 409 falso del optimista |
| `SET LOCAL lock_timeout` o `@Transactional(timeout = …)` | Acotan la espera, pero hoy ese error saldría como 500, porque commons no lo traduce. Responderlo bien exige un código nuevo en el Anexo A.4 y otro manejador, para un caso que no ocurre en el funcionamiento normal |

**Consecuencia:** la seguridad depende de una regla: **ninguna llamada remota con el bloqueo tomado.** `InscripcionService` la cumple porque no inyecta ningún cliente. En la tarea A.3, R19 tiene que consultar el clima antes de tomar el bloqueo.

### 4.3 La entidad

| Tema | Alternativas | Elegida y por qué |
|---|---|---|
| Cambios de estado | Setters; patrón State | **Métodos de la entidad, sin setters.** El dominio dice que la inscripción tiene pocos estados y transiciones simples (§6, proceso D, último párrafo) |
| `orden` | Secuencia o id de la tabla; contar solo las no canceladas | **`max(orden) + 1` bajo el mismo bloqueo, contando también las CANCELADA** (`0026-noches-inscripciones.md`, punto 3). Tiene la misma carrera que el cupo, y el bloqueo cierra las dos. Si no contara las canceladas, quien tiene el número más alto y se reinscribe recibiría el mismo número. Un id no sería un número por noche |
| Restricción única `(noche_id, orden)` | Sin restricción | **Se agrega como última defensa.** Con el bloqueo no debería saltar nunca, y si saltara daría 500 |
| La promoción y el `orden` | Renumerar la lista | **La promoción no cambia el `orden`.** Las confirmadas siempre tienen un número menor que las que esperan, que es lo que necesita R20 (Anexo C.7) |
| Reinscripción | Reactivar la fila cancelada | **Fila nueva con `orden` nuevo** (`0026-noches-inscripciones.md`, punto 7). La cancelada queda como historial |
| Relación con la noche | `@ManyToOne` | **`Long nocheId`** (`0026-noches-inscripciones.md`, punto 12), como lo pide el `InscripcionDTO`. Sin carga LAZY ni cascadas |
| Último aviso | Columnas sueltas | **`@Embedded` con `Aviso`, en `aviso_mensaje` y `aviso_fecha`,** como `Reserva`. Conserva `registrarAviso` y `getUltimoAviso` (`0005-esqueleto-ms-observaciones.md`, punto 5) |
| Constructor sin argumentos | Mantenerlo público | **Protegido, solo para JPA.** Público, permitiría una inscripción sin noche, persona ni estado. Por eso cambian las tres líneas del test de D (sección 3) |

### 4.4 Las reglas

| Tema | Alternativas | Elegida y por qué |
|---|---|---|
| Orden al inscribirse | Duplicada antes que la hora | **404, 422 y 409** (`0026-noches-inscripciones.md`, punto 4). Si la noche ya empezó, la respuesta es esa para cualquier persona |
| Orden al cancelar | La hora antes que el estado | **404, 403, 409 y 422** (`0026-noches-inscripciones.md`, punto 5), igual que en reservas (`0014-consulta-y-cancelacion-reservas.md`, punto 1). Si ya está cancelada, eso es cierto a cualquier hora |
| Cancelar una inscripción de otra noche | 403 | **404 `INSCRIPCION_NO_ENCONTRADA`** (`0026-noches-inscripciones.md`, punto 5): en esa noche no existe |
| Borde del inicio | Aceptar a la hora exacta | **Solo con `ahora < inicio`** (`0026-noches-inscripciones.md`, punto 6), como en `0024-noches-crear.md`, punto 7. Una noche FINALIZADA también es 422 |
| Cuándo se promueve | También al cancelar una EN_ESPERA | **Solo al cancelar una CONFIRMADA** (proceso D, paso 3), porque es lo único que libera un lugar |
| Avisos | Avisar también al cancelar | **Al inscribirse y al ser promovido** (`0026-noches-inscripciones.md`, punto 8). Quien cancela no recibe aviso, como en reservas (`0014-consulta-y-cancelacion-reservas.md`, punto 6) |
| Guardar y avisar | Avisar antes de guardar | **Primero se guarda, así el log puede llevar el id,** en la misma transacción. Es el criterio de `0013-proceso-a-reservas.md`, punto 9, y `0005-esqueleto-ms-observaciones.md`, punto 5: `AvisoService` no guarda |
| Pasar a CHARLA a mano | No avisar y que se vea en el estado | **Se avisa a CONFIRMADA y EN_ESPERA** (`0026-noches-inscripciones.md`, punto 9). El cambio es el mismo que en R19 para quien pensaba usar un telescopio. Amplía el dominio, que solo lo pide para R19 |

### 4.5 Los endpoints

| Tema | Alternativas | Elegida y por qué |
|---|---|---|
| Dónde van | Agregarlos a `NocheController` | **`InscripcionController`,** para las cuatro rutas del Anexo A.5 con el prefijo `/api/noches` |
| Respuesta de `POST …/inscripciones` | 201 con `Location` | **201 sin `Location`** (`0026-noches-inscripciones.md`, punto 10). El Anexo A.5 no tiene un GET de una inscripción, así que esa URL daría error |
| Respuesta de `POST …/cancelacion` | 204 | **200 con el `InscripcionDTO`** (`0026-noches-inscripciones.md`, punto 10), como la cancelación de una reserva y `0024-noches-crear.md`, punto 8 |
| Qué muestran los dos GET | Ocultar las CANCELADA | **Incluyen las CANCELADA, sin filtros** (`0026-noches-inscripciones.md`, punto 11), como `GET /api/noches` con todos los estados (`0024-noches-crear.md`, punto 9). El de la noche ordena por `orden`, y `mias`, por id |
| `confirmadas` y `enEspera` en `listar` | Dos conteos por noche | **Una sola consulta agrupada** por noche y estado. Con dos conteos por noche, serían dos consultas más por cada una |
