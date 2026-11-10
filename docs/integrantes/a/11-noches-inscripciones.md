# 11 · Inscripciones y lista de espera de las noches públicas
Autora: Trinidad Sivoff (A) · MR: pendiente · Estado: implementado y probado (1237 tests de ms-observaciones en verde) · Decisiones que usa: `0005-esqueleto-ms-observaciones.md` (punto 5), `0013-proceso-a-reservas.md` (punto 9), `0014-consulta-y-cancelacion-reservas.md` (puntos 1 y 6), `0020-reserva-version.md`, `0024-noches-crear.md` (puntos 1, 7, 8 y 9) y `0026-noches-inscripciones.md` (propuesta)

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
- **Lo ajeno que cambia en este MR (D es revisora):**
  - tres líneas de `AvisoServiceImplTest` que usaban `new Inscripcion()`. La entidad real ya no tiene ese constructor público (sección 4.3);
  - a pedido de D, la línea del log de `AvisoServiceImpl.avisarVisitante`, con su test. `0005-esqueleto-ms-observaciones.md` se la asignaba a D en sus Consecuencias;
  - a pedido de D, `docs/contratos/interfaces-observaciones.md`, que describía a `Inscripcion` como provisoria.
- **Lo que no le corresponde a esta tarea:**
  - R19, R20 y la finalización automática (tarea A.3);
  - `SeguridadConfig`, que es de D.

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
| Aislamiento `SERIALIZABLE` | Sí | La base aborta a uno de los dos y hay que reintentar: el mismo rechazo falso |
| Índice único parcial | No | Solo evita los duplicados. JPA no lo puede declarar, y haría falta tocar `data-catalogo.sql` (C) o `application.yml` (D) |

**Por qué acá el pesimista sí sirve.** `0020-reserva-version.md` lo descartó para las reservas porque obligaba a tener una transacción abierta durante las llamadas remotas. Inscribirse y cancelar no tienen llamadas remotas, así que ese motivo no aplica y la transacción es corta.

**Qué operaciones toman el bloqueo:** inscribirse, cancelar y pasar a CHARLA. Lo toman primero, y recién después leen el cupo, las inscripciones y el `orden`. Así, dos cancelaciones simultáneas de la misma inscripción no promueven a dos personas: la segunda ya la ve cancelada. Y quien se inscribe mientras la noche pasa a CHARLA recibe el aviso o llega después del cambio, sin quedar en el medio.

**`NochePublica` no necesita `@Version`** (`0026-noches-inscripciones.md`, punto 2). El bloqueo cierra el pendiente de "gana el último" de la sección 17 del documento 10 para las operaciones de esta tarea: inscribirse, cancelar y pasar a CHARLA. Para que siga cerrado, en la tarea A.3 R19, R20 (`quitarEquipo`) y finalizar tienen que tomar el mismo bloqueo, y eso también queda escrito en `0026-noches-inscripciones.md`, punto 2.

### 4.2 Si una transacción se queda con el bloqueo

Mientras una transacción tiene el bloqueo, los demás pedidos de esa noche esperan, y cada uno ocupa una conexión del pool (HikariCP, 10 por defecto; el `application.yml` no lo cambia). Si se juntan suficientes pedidos esperando, el pool se agota y también esperan las demás operaciones de ms-observaciones. El efecto no queda limitado a esa noche.

**Decisión: sin timeout de bloqueo; alcanza con que las transacciones sean cortas** (`0026-noches-inscripciones.md`, "Costos"). La transacción no llama a nada externo ni espera a una persona, así que dura lo que tardan unas pocas sentencias SQL. Si el proceso muere, PostgreSQL libera el bloqueo al cerrarse la conexión. Si la base o la JVM se cuelgan, un timeout no resuelve nada, porque todo el servicio está afectado.

| Alternativa | Por qué no |
|---|---|
| `jakarta.persistence.lock.timeout` con un valor positivo | Hibernate 6.6.53, la versión de Spring Boot 3.5.16, lo ignora en PostgreSQL: `PostgreSQLDialect.supportsWait()` devuelve `false`, y el `FOR NO KEY UPDATE` sale sin espera máxima. Parecería protegido sin estarlo |
| `NOWAIT` (timeout 0) | Falla apenas hay otro pedido en curso: es el mismo rechazo falso del optimista, y hoy saldría como 500, porque commons no lo traduce |
| `SET LOCAL lock_timeout` o `@Transactional(timeout = …)` | Acotan la espera, pero hoy ese error saldría como 500, porque commons no lo traduce. Responderlo bien exige un código nuevo en el Anexo A.4 y otro manejador, para un caso que no ocurre en el funcionamiento normal |

**Qué genera el bloqueo.** Hibernate genera `FOR NO KEY UPDATE` (visto en el log de la suite). Dos pedidos sobre la misma noche se excluyen igual que con `FOR UPDATE`; solo deja pasar el `FOR KEY SHARE` de una clave foránea que apunta a esa fila.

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

## 5. Estructura de archivos

`…/` abrevia `ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/noche/`; los tests van en el mismo paquete bajo `src/test/java/`.

| Archivo | Nuevo o modificado | Responsabilidad |
|---|---|---|
| `…/InscripcionController.java` | Nuevo | Las cuatro rutas de inscripciones del Anexo A.5, con sus roles y Swagger |
| `…/InscripcionService.java` | Nuevo | Inscribirse, cancelar, promover y las dos consultas |
| `…/Inscripcion.java` | Modificado | Era provisoria. Ahora es la entidad completa, con sus transiciones y sin setters |
| `…/InscripcionRepository.java` | Nuevo | Controles de cupo, duplicada y orden, promoción, listas y conteo agrupado |
| `…/ConteoInscripciones.java` | Nuevo | Una fila del conteo agrupado |
| `…/dto/InscripcionDTO.java` | Nuevo | Respuesta del Anexo A.5 |
| `…/NochePublicaRepository.java` | Modificado | Agrega `buscarBloqueada` |
| `…/NocheService.java` | Modificado | Conteos reales, bloqueo y aviso a los inscriptos al pasar a CHARLA |
| `ms-observaciones/src/main/java/…/aviso/AvisoServiceImpl.java` | Modificado (de D, a su pedido) | El log de `avisarVisitante` dice la inscripción, la noche y el visitante |
| `docs/contratos/interfaces-observaciones.md` | Modificado (a pedido de D) | `Inscripcion` ya no figura como provisoria, y describe la línea del log |
| `docs/decisiones/0026-noches-inscripciones.md` | Nuevo | Lo que el plan y el dominio no definen |
| test: `InscripcionControllerTest`, `InscripcionServiceInscribirTest`, `InscripcionServiceCancelarTest`, `InscripcionServiceConsultasTest`, `InscripcionTest`, `InscripcionPersistenciaTest`, `InscripcionConcurrenciaTest`, `NocheServiceCharlaAvisoTest`, `NocheServiceConteosTest` | Nuevos | Sección 13 |
| test: `NocheServiceCharlaTest` | Modificado | 3 casos nuevos (de 7 a 10) |
| test: `NocheServiceConsultasTest` | Modificado | Los mismos 3 casos, ahora con conteos reales |
| test: `NocheServiceCrearTest`, `NocheServicePersistenciaTest` | Modificados | Adaptados al constructor nuevo de `NocheService`, sin casos nuevos |
| test: `aviso/AvisoServiceImplTest` (de D) | Modificado | Sección 3. Los mismos 6 casos; el del log comprueba la línea nueva |
| `docs/integrantes/a/11-noches-inscripciones.md` | Nuevo | Este documento |

## 6. Explicación del código

**`InscripcionController`**
- **Por qué existe:** expone las cuatro rutas de inscripciones del Anexo A.5. Solo controla el rol, con `@PreAuthorize`; las reglas y la propiedad son de `InscripcionService`.
- **Qué recibe:** los `POST` no leen el cuerpo. La persona es `jwt.getSubject()`.
- **Quién lo llama:** el Gateway, que enruta `/api/noches/**` (Anexo A.1).

**`InscripcionService`** (la llama `InscripcionController`)
- **Por qué existe:** junta lo que necesita la noche, el cupo o el `Clock`, que la entidad no conoce. Va aparte de `NochePublicaService`, que es un contrato que usan D y B (sección 3).
- **`inscribir`:** con `@Transactional`. Toma el bloqueo y hace los controles en el orden de `0026-noches-inscripciones.md`, punto 4. Calcula `orden` y si hay lugar, guarda y recién después avisa.
- **`cancelar`:** con `@Transactional`. Toma el bloqueo primero y lee la inscripción después, así la segunda de dos cancelaciones ya la ve cancelada. Hace los controles del punto 5. Calcula si libera un lugar antes de cancelar, porque después el estado ya cambió. No llama a `save`: las entidades están administradas.
- **`promoverPrimeraEnEspera`:** busca la EN_ESPERA de menor `orden`. Si no hay nadie, el lugar queda libre.
- **`listarDeNoche` y `listarPropias`:** con `@Transactional(readOnly = true)` y sin bloqueo.
- **`controlarQueNoEmpezo`:** la usan `inscribir` y `cancelar`. Rechaza una FINALIZADA y, con el `Clock`, cualquier instante que no sea anterior al inicio.
- **No inyecta ningún cliente,** y tiene que seguir así (sección 4.2).

**`Inscripcion`** (entidad)
- **Fábricas `confirmada` y `enEspera`:** una inscripción no puede nacer CANCELADA. Rechazan `nocheId` o `visitanteSub` nulos y un `orden` que no sea positivo.
- **`verificarCancelable()`:** pregunta lo mismo que `cancelar()` sin cambiar nada. La llama el servicio antes de mirar la hora, porque el estado va primero.
- **`cancelar()` y `promover()`:** las transiciones. `promover()` solo sale de EN_ESPERA y no cambia el `orden`.
- **`registrarAviso` y `getUltimoAviso`:** las usa `AvisoServiceImpl`, con la misma firma que la provisoria.

**`InscripcionRepository`** (lo usan `InscripcionService` y `NocheService`)
- **`ultimoOrden`:** `coalesce(max(orden), 0)`, contando las CANCELADA.
- **`findByIdAndNocheId`:** por los dos campos, para que un id de otra noche no se encuentre.
- **`findFirstByNocheIdAndEstadoOrderByOrdenAsc`:** la primera de la lista de espera.
- **`contarPorNocheYEstado`:** una fila por noche y estado, para `NocheService.listar`.

**`NochePublicaRepository.buscarBloqueada`:** lleva `@Lock(PESSIMISTIC_WRITE)`, y es aparte de `findById` para que las lecturas no bloqueen. No lleva `@EntityGraph`, porque PostgreSQL no admite el bloqueo sobre el lado opcional de un join. La llaman `InscripcionService` y `NocheService.pasarACharla`.

**`NocheService`** (lo que cambia)
- **`pasarACharla`:** toma el bloqueo en lugar de usar `findById` y, después de la transición, llama a `avisarInscriptos`. Los controles siguen en el orden de `0024-noches-crear.md`, punto 7.
- **`avisarInscriptos`:** avisa a todas menos a las CANCELADA.
- **`listar`:** arma los conteos con una sola consulta agrupada. Una noche sin filas da 0.
- **`aDTO`:** cuenta con dos consultas, porque es una sola noche.

**`AvisoServiceImpl.avisarVisitante`:** es el mismo método de D. Solo cambia la línea del log, que ahora dice el visitante, la inscripción y la noche. Lo llaman `InscripcionService` y `NocheService`.

**`InscripcionDTO.desde`:** lo llama `InscripcionService`. `Aviso` ya tiene la forma `{ mensaje, fecha }` del contrato.

**`ConteoInscripciones`:** un record que arma la consulta `contarPorNocheYEstado`, y que lee `NocheService.listar`.

## 7. Flujo de ejecución

`POST /api/noches/{id}/inscripciones` con todo en orden:

```mermaid
sequenceDiagram
  participant V as Visitante
  participant G as Gateway
  participant F as Filtro JWT
  participant C as InscripcionController
  participant S as InscripcionService
  participant A as AvisoService (D)
  participant B as PostgreSQL
  V->>G: POST con JWT, sin cuerpo
  G->>F: enruta a ms-observaciones
  F->>C: token válido
  C->>C: hasRole('VISITANTE')
  C->>S: inscribir(id, sub del token)
  S->>B: lee la noche con FOR NO KEY UPDATE
  B-->>S: noche bloqueada
  S->>S: la noche no empezó y no está FINALIZADA
  S->>B: duplicada, max(orden) y confirmadas
  B-->>S: no duplicada, orden y cupo
  S->>B: insert de la inscripción
  B-->>S: id generado
  S->>A: avisarVisitante(guardada, mensaje)
  A-->>S: aviso en la entidad y en el log
  S->>B: commit con el aviso, libera el bloqueo
  S-->>C: InscripcionDTO
  C-->>V: 201 sin Location
```

Si un segundo pedido llega a la misma noche mientras el primero tiene el bloqueo, espera en la primera lectura. Cuando el primero confirma, sigue y ya ve lo que se guardó: el cupo, el `orden` y si esa persona ya estaba.

`POST /api/noches/{id}/inscripciones/{iid}/cancelacion`, cancelando una CONFIRMADA con alguien en espera:

```mermaid
sequenceDiagram
  participant C as InscripcionController
  participant S as InscripcionService
  participant I as Inscripcion
  participant A as AvisoService (D)
  participant B as PostgreSQL
  C->>S: cancelar(id, iid, sub del token)
  S->>B: lee la noche con FOR NO KEY UPDATE
  S->>B: lee la inscripción de esa noche
  S->>S: es propia
  S->>I: verificarCancelable()
  S->>S: la noche no empezó, y libera un lugar
  S->>I: cancelar()
  S->>B: primera EN_ESPERA por orden
  S->>I: promover() de la primera
  S->>A: avisarVisitante(promovida, mensaje)
  S->>B: commit y libera el bloqueo
  S-->>C: InscripcionDTO de la cancelada, 200
```

`POST /api/noches/{id}/charla`: `hasRole('INSTRUCTOR')` → `NocheService.pasarACharla` abre la transacción → toma el bloqueo → si está PROGRAMADA, controla que no haya empezado → `NochePublica.pasarACharla()` → avisa a CONFIRMADA y EN_ESPERA → al confirmar se guarda todo → 200 con el `NocheDTO`.

`GET /api/noches/{id}/inscripciones` y `GET /api/noches/inscripciones/mias`: rol → `InscripcionService` lee en una transacción de solo lectura, sin bloqueo → 200 con la lista.

## 8. Interacciones

| Con quién | Qué se pide | Token | Si falla |
|---|---|---|---|
| `AvisoService` (D) | `avisarVisitante`: registra el aviso en la entidad y en el log | No aplica: mismo servicio | No llama a nada externo; si lanzara, hace rollback la transacción |
| PostgreSQL | La fila de la noche bloqueada, consultas de inscripciones, un `INSERT` o `UPDATE`s | Esquema `observaciones` | No se guarda nada: la transacción hace rollback |

- **No llama a ningún otro servicio ni a APIs externas.** Por eso no hay reintentos ni circuito, y la sección 8 del dominio no aplica.
- **Keycloak:** esta tarea no lo llama. La persona es el `sub` del token, que ya llega firmado.
- **Efecto sobre D y B desde este MR:** `AvisoService` no cambia de firma, y `NocheConsultas` y `NochePublicaService` no se tocan. Lo que D revisa está en la sección 3.

## 9. Persistencia

**Tabla `inscripcion`**, en el esquema `observaciones`:

| Columna | Tipo Java | Detalle |
|---|---|---|
| `id` | `Long` | Identidad generada por la base |
| `noche_id` | `Long` | Obligatoria. Sin relación ni clave foránea (`0026-noches-inscripciones.md`, punto 12) |
| `visitante_sub` | `String` | Obligatoria. El `sub` del token |
| `estado` | `EstadoInscripcion` | Como texto |
| `orden` | `int` | Obligatoria y positiva |
| `aviso_mensaje`, `aviso_fecha` | `Aviso` (`@Embedded`) | `null` hasta el primer aviso |

- **Restricción única `uk_inscripcion_noche_orden` sobre `(noche_id, orden)`:** es la última defensa del `orden`. Su índice empieza por `noche_id`, así que también sirve para buscar por noche.
- **No hay restricción para la duplicada:** una persona puede tener varias CANCELADA y una activa en la misma noche, y JPA no puede declarar un índice parcial (sección 4.1).
- **Consultas propias:** `ultimoOrden` y `contarPorNocheYEstado`, en JPQL. Las demás salen del nombre del método.
- **`buscarBloqueada`:** en PostgreSQL sale como `FOR NO KEY UPDATE` (sección 4.2).

| Operación | Transacción |
|---|---|
| `inscribir`, `cancelar`, `pasarACharla` | Una corta, con el bloqueo de la noche como primer paso y sin llamadas remotas |
| `listarDeNoche`, `listarPropias`, `listar`, `consultar` | Solo lectura, sin bloqueo |

## 10. Validaciones y reglas

| Control | Regla | Dónde | Si no se cumple |
|---|---|---|---|
| Rol VISITANTE para inscribirse, cancelar y ver las propias | Dominio §9 y Anexo A.5 | `@PreAuthorize` en `InscripcionController` | 401 o 403 |
| Rol INSTRUCTOR o COMISION para ver los inscriptos | Dominio §9 y Anexo A.5 | `@PreAuthorize` en `InscripcionController` | 401 o 403 |
| Ids numéricos en la ruta | Anexo A.4 | Spring, al convertir `id` e `iid` | 400 |
| La noche existe | `0026-noches-inscripciones.md`, puntos 4, 5 y 11 | `InscripcionService.buscarBloqueada` y `listarDeNoche` | 404 |
| La noche no empezó (`ahora < inicio`) y no está FINALIZADA | R18 y `0026-noches-inscripciones.md`, punto 6 | `InscripcionService.controlarQueNoEmpezo` | 422 |
| Una sola inscripción no cancelada por persona y noche | R18 y `0026-noches-inscripciones.md`, punto 4 | `InscripcionService.inscribir` | 409 |
| Con lugar, CONFIRMADA; sin lugar, EN_ESPERA | R18 y proceso D, paso 2 | `InscripcionService.inscribir` | No aplica |
| `orden` creciente por noche, contando las CANCELADA | R18, Anexo C.7 y `0026-noches-inscripciones.md`, punto 3 | `InscripcionRepository.ultimoOrden`, con el bloqueo | No aplica |
| La inscripción existe en esa noche | `0026-noches-inscripciones.md`, punto 5 | `InscripcionRepository.findByIdAndNocheId` | 404 |
| La inscripción es propia | Dominio §9 y `0026-noches-inscripciones.md`, punto 5 | `InscripcionService.cancelar` | 403 |
| No está cancelada | `0026-noches-inscripciones.md`, punto 5 | `Inscripcion.verificarCancelable` | 409 |
| Al cancelar una CONFIRMADA se promueve a la primera en espera | R18 y proceso D, paso 3 | `InscripcionService.promoverPrimeraEnEspera` e `Inscripcion.promover` | No aplica |
| Solo una EN_ESPERA se promueve | Anexo C.7 | `Inscripcion.promover` | 409, inalcanzable desde los endpoints |
| Reinscripción al final, con una fila nueva | R18 y `0026-noches-inscripciones.md`, punto 7 | `InscripcionService.inscribir` | No aplica |
| Avisos al inscribirse, al ser promovida y al pasar a CHARLA | Proceso D y `0026-noches-inscripciones.md`, puntos 8 y 9 | `InscripcionService` y `NocheService.avisarInscriptos` | No aplica |

## 11. Manejo de errores

Las excepciones las traduce `ManejadorGlobalErrores` de commons. El 401 lo responde `RespuestasSeguridad`, desde el filtro. El `type` termina en el sufijo de la columna "Tipo". El 409 de pasar a CHARLA está en el documento 10.

| Caso | HTTP y `codigo` | Tipo y campo extra | `detail` |
|---|---|---|---|
| `id` o `iid` no numérico | 400 `VALIDACION` | `validacion`, `errores` con el campo | "Hay datos inválidos en el pedido" |
| Sin token o token inválido | 401 `NO_AUTENTICADO` | `no-autenticado` | "Se requiere un token válido para acceder a este recurso" |
| Rol insuficiente | 403 `PROHIBIDO` | `prohibido` | "No tiene permiso para realizar esta operación" |
| Inscripción ajena | 403 `PROHIBIDO` | `prohibido` | "Solo podés cancelar tus propias inscripciones" |
| Noche inexistente | 404 `NOCHE_NO_ENCONTRADA` | `no-encontrado` | "No existe la noche 99" |
| Inscripción inexistente, o de otra noche | 404 `INSCRIPCION_NO_ENCONTRADA` | `no-encontrado` | "No existe la inscripción 5 en la noche 7" |
| Segunda inscripción no cancelada | 409 `INSCRIPCION_DUPLICADA` | `conflicto` | "Ya tenés una inscripción en la noche 7" |
| Cancelar una ya cancelada | 409 `TRANSICION_INVALIDA` | `conflicto` | "No se puede cancelar: la inscripción está CANCELADA" |
| La noche empezó o está FINALIZADA | 422 `R18_NOCHE_INICIADA` | `regla-negocio`, `regla: "R18"` | "La noche ya empezó: no se puede inscribir ni cancelar" |
| Salta la restricción única `(noche_id, orden)` | 500 `ERROR_INTERNO` | `error-interno` | "Ocurrió un error inesperado". Con el bloqueo no debería pasar |

Tres ejemplos completos; los demás casos cambian solo los valores de la tabla:

```json
{
  "type": "https://club-astronomico.local/errores/prohibido",
  "title": "Acceso prohibido",
  "status": 403,
  "detail": "Solo podés cancelar tus propias inscripciones",
  "instance": "/api/noches/7/inscripciones/11/cancelacion",
  "codigo": "PROHIBIDO"
}
```

```json
{
  "type": "https://club-astronomico.local/errores/conflicto",
  "title": "Conflicto con el estado actual",
  "status": 409,
  "detail": "Ya tenés una inscripción en la noche 7",
  "instance": "/api/noches/7/inscripciones",
  "codigo": "INSCRIPCION_DUPLICADA"
}
```

```json
{
  "type": "https://club-astronomico.local/errores/regla-negocio",
  "title": "Regla de negocio violada",
  "status": 422,
  "detail": "La noche ya empezó: no se puede inscribir ni cancelar",
  "instance": "/api/noches/7/inscripciones",
  "codigo": "R18_NOCHE_INICIADA",
  "regla": "R18"
}
```

Los ejemplos se armaron leyendo el código (`Problemas`, `ManejadorGlobalErrores` e `InscripcionService`). Los tests comprueban el status, el `codigo` y la `regla`, pero no comparan el JSON de error entero.

## 12. Seguridad

| Ruta | Permiso | Cómo |
|---|---|---|
| `POST /api/noches/{id}/inscripciones` | VISITANTE | `hasRole('VISITANTE')` |
| `POST /api/noches/{id}/inscripciones/{iid}/cancelacion` | VISITANTE, y solo la propia | `hasRole('VISITANTE')` y `InscripcionService.cancelar` |
| `GET /api/noches/inscripciones/mias` | VISITANTE, y solo las propias | `hasRole('VISITANTE')`, con el `sub` del token |
| `GET /api/noches/{id}/inscripciones` | INSTRUCTOR y COMISION | `hasAnyRole('INSTRUCTOR', 'COMISION')` |

- **La persona sale siempre del token.** Si el cuerpo trae otra persona, se ignora (`unCuerpoConOtraPersonaSeIgnora`).
- **VISITANTE es el rol por defecto del realm,** así que un socio también se inscribe (`unSocioConElRolVisitanteSeInscribe`).
- **La propiedad se controla en el servicio,** con 403, porque hace falta leer la inscripción. Va antes que el estado y la hora: una inscripción ajena es 403 aunque ya esté cancelada o la noche haya empezado.
- **`visitanteSub` sale en `GET /api/noches/{id}/inscripciones`,** porque el Anexo A.5 lo pide en el `InscripcionDTO`.
- **Sin endpoints internos nuevos.** `SeguridadConfig` es de D y no cambió.

## 13. Pruebas

**1237 tests de ms-observaciones, todos en verde** (`cd ms-observaciones && ./mvnw clean test`, sobre `b595793`). Docker tiene que estar corriendo: los tests de persistencia levantan PostgreSQL 17 con Testcontainers.

Esta rama agrega **136 casos** respecto de develop (1101):

| Clase | Casos | Cómo | Qué prueba |
|---|---|---|---|
| `InscripcionControllerTest` | 42 | `@WebMvcTest`, servicio simulado | Rutas, roles, 401 y 403, 400 por id no numérico, JSON del Anexo A.5 y `codigo` de cada error |
| `InscripcionServiceInscribirTest` | 24 | `@DataJpaTest`, PostgreSQL y `Clock` fijo | Cupo, orden, duplicada, bordes del inicio, avisos, log con el id y modo de bloqueo |
| `InscripcionServiceCancelarTest` | 24 | `@DataJpaTest`, PostgreSQL y `Clock` fijo | Promoción, orden de los controles, bordes del inicio, avisos y modo de bloqueo |
| `InscripcionTest` | 14 | Sin Spring | Fábricas y transiciones |
| `InscripcionPersistenciaTest` | 9 | `@DataJpaTest` y PostgreSQL | Columnas, estados, aviso y restricción única |
| `InscripcionServiceConsultasTest` | 7 | `@DataJpaTest` y PostgreSQL | Los dos GET: orden, canceladas, otra persona y otra noche |
| `NocheServiceCharlaAvisoTest` | 5 | `@DataJpaTest`, PostgreSQL y `Clock` fijo | Aviso al pasar a CHARLA, guardado sin `save`, y modo de bloqueo |
| `InscripcionConcurrenciaTest` | 4 | `@SpringBootTest`, perfil `fake`, PostgreSQL e hilos reales | 8 pedidos a la vez con cupo 2; la misma persona 8 veces; doble cancelación; cancelar mientras otras se inscriben |
| `NocheServiceConteosTest` | 4 | `@DataJpaTest` y PostgreSQL | `confirmadas` y `enEspera` reales |
| `NocheServiceCharlaTest` | +3 (de 7 a 10) | Mockito y `Clock` fijo | A quién se avisa, y que no se avise si los controles fallan |

`NocheServiceConsultasTest`, `NocheServiceCrearTest`, `NocheServicePersistenciaTest` y `AvisoServiceImplTest` se adaptaron, sin casos nuevos (sección 5).

**Valores límite:** un segundo antes del inicio se puede y a la hora exacta ya no, y también 1 y 3600 segundos después, al inscribirse y al cancelar; el último lugar se confirma y con el cupo lleno se espera; `orden` 0 y -1; una FINALIZADA con inicio futuro; CHARLA antes y después del inicio; un `iid` de otra noche.

**Pruebas de mutación.** Se rompió el código a propósito, sobre `b595793`, que no cambia nada de `src/main` respecto de `6c80f6f`. Se aplicaron de a una, con un script fuera del repo.

- **Método:** para cada mutación se corrieron solo las clases de test relacionadas (en las de controller, solo `InscripcionControllerTest`). La suite completa se usó solo para confirmar las sobrevivientes. Es distinto del documento 10, que corrió siempre la suite completa: para detectar la muerte alcanza con que falle un test relacionado, y para afirmar que sobrevive hay que descartar todos, por eso la suite completa.
- **Concurrencia:** en las mutaciones 1 a 3 se corrió además `InscripcionConcurrenciaTest` cinco veces.
- **Vuelta atrás:** cada reversión se verificó con `git diff --exit-code`, y al terminar `git status` estaba limpio.
- **Sin cambiar firmas:** las 14, 26, 41 y 42 cambian `@Query`, y la 27 usa `findAll` con filtro en el servicio.

**Resultado: murieron 52 de las 53, y sobrevivió la 46, a propósito.** Las fallas y los errores de la tabla son los de las clases relacionadas.

| # | Archivo | Mutación | Resultado |
|---|---|---|---|
| 1 | `NochePublicaRepository:24` | Sin `@Lock` | Muere. 3 fallas: `InscripcionServiceInscribirTest.inscribirTomaElBloqueoDeLaNoche`, `InscripcionServiceCancelarTest.cancelarTomaElBloqueoDeLaNoche`, `NocheServiceCharlaAvisoTest.pasarACharlaTomaElBloqueoDeLaNoche`. `InscripcionConcurrenciaTest` falla 5 de 5 veces (4 tests) |
| 2 | `InscripcionService:52` | `findById` en `inscribir` | Muere. 1 falla: `InscripcionServiceInscribirTest.inscribirTomaElBloqueoDeLaNoche`. `InscripcionConcurrenciaTest` falla 5 de 5 veces (3 tests) |
| 3 | `InscripcionService:77` | `findById` en `cancelar` | Muere. 1 falla: `InscripcionServiceCancelarTest.cancelarTomaElBloqueoDeLaNoche`. `InscripcionConcurrenciaTest` falla 5 de 5 veces (`cancelarLaMismaInscripcionAlMismoTiempoPromueveAUnaSolaPersona`) |
| 4 | `NocheService:109` | `findById` en `pasarACharla` | Muere. 8 fallas y 3 errores: `NocheServiceCharlaAvisoTest.pasarACharlaTomaElBloqueoDeLaNoche` y los 10 casos de `NocheServiceCharlaTest` |
| 5 | `InscripcionService:50` | Sin `@Transactional` en `inscribir` | Muere. 2 fallas y 2 errores: los 4 de `InscripcionConcurrenciaTest` |
| 6 | `InscripcionService:75` | Sin `@Transactional` en `cancelar` | Muere. 2 fallas, `InscripcionConcurrenciaTest`: `cancelarMientrasOtrasSeInscribenNoRompeElCupo`, `cancelarLaMismaInscripcionAlMismoTiempoPromueveAUnaSolaPersona` |
| 7 | `NocheService:107` | Sin `@Transactional` en `pasarACharla` | Muere. 1 falla: `NocheFlujoTest.pasarACharlaQuedaGuardadoEnLaBase` |
| 8 | `InscripcionService:53` | Inscribir sin control de inicio | Muere. 6 fallas, `InscripcionServiceInscribirTest`: `desdeElInicioEs422` (3 casos), `unaNocheEmpezadaEs422AunqueLaPersonaYaEsteInscripta`, `unaNocheEnCharlaYaEmpezadaEs422`, `unaNocheFinalizadaEs422` |
| 9 | `InscripcionService:129` | `!isBefore(inicio)` → `isAfter(inicio)` | Muere. 3 fallas: `InscripcionServiceInscribirTest.desdeElInicioEs422` (caso 0), `InscripcionServiceCancelarTest.desdeElInicioEs422YNoPromueve` (caso 0), `InscripcionServiceInscribirTest.unaNocheEmpezadaEs422AunqueLaPersonaYaEsteInscripta` |
| 10 | `InscripcionService:129` | Sin FINALIZADA | Muere. 2 fallas: `unaNocheFinalizadaEs422`, en `InscripcionServiceInscribirTest` y `InscripcionServiceCancelarTest` |
| 11 | `InscripcionService:53-54` | Duplicada antes que la hora | Muere. 1 falla: `InscripcionServiceInscribirTest.unaNocheEmpezadaEs422AunqueLaPersonaYaEsteInscripta` |
| 12 | `InscripcionService:54` | Sin control de duplicada | Muere. 3 fallas: `InscripcionServiceInscribirTest.unaSegundaInscripcionDeLaMismaPersonaEs409` (2 casos), `InscripcionConcurrenciaTest.laMismaPersonaOchoVecesQuedaUnaSolaVez` |
| 13 | `InscripcionService:54` | Excluir EN_ESPERA en lugar de CANCELADA | Muere. 1 falla y 2 errores: `InscripcionServiceInscribirTest.unaSegundaInscripcionDeLaMismaPersonaEs409` (caso EN_ESPERA), `InscripcionServiceInscribirTest.quienCanceloYSeReinscribeEntraConUnOrdenNuevo`, `InscripcionServiceCancelarTest.quienCancelaYSeReinscribeEntraAlFinal` |
| 14 | `InscripcionRepository:19` | Máximo sin las CANCELADA | Muere. 2 errores, `InscripcionServiceInscribirTest`: `quienCanceloYSeReinscribeEntraConUnOrdenNuevo`, `lasCanceladasNoOcupanLugar` |
| 15 | `InscripcionService:59` | `<` → `<=` | Muere. 3 fallas, `InscripcionServiceInscribirTest`: `conElCupoLlenoQuedaEnEsperaConSuOrden`, `enCharlaSinLugarQuedaEnEspera`, `alQuedarEnEsperaElAvisoDiceSuNumero` |
| 16 | `InscripcionService:59` | Contar todas las no canceladas | Muere. 1 falla: `InscripcionServiceInscribirTest.lasEnEsperaNoOcupanLugar` |
| 17 | `InscripcionService:64-66` | Sin aviso al inscribirse | Muere. 3 fallas, `InscripcionServiceInscribirTest`: `alConfirmarQuedaElAvisoGuardado`, `elLogDelAvisoLlevaElIdDeLaInscripcion`, `alQuedarEnEsperaElAvisoDiceSuNumero` |
| 18 | `InscripcionService:60-66` | Avisar antes de guardar | Muere. 1 falla: `InscripcionServiceInscribirTest.elLogDelAvisoLlevaElIdDeLaInscripcion` |
| 19 | `InscripcionService:78` | Buscar sin la noche | Muere. 1 falla: `InscripcionServiceCancelarTest.unaInscripcionDeOtraNocheEs404` |
| 20 | `InscripcionService:81-83` | Sin control de propiedad | Muere. 3 fallas, `InscripcionServiceCancelarTest`: `cancelarUnaAjenaEs403YNoCambiaNada`, `unaAjenaYaCanceladaEs403YNo409`, `unaAjenaDeUnaNocheEmpezadaEs403YNo422` |
| 21 | `InscripcionService:81-84` | Propiedad después del estado | Muere. 1 falla: `InscripcionServiceCancelarTest.unaAjenaYaCanceladaEs403YNo409` |
| 22 | `InscripcionService:84-85` | Hora antes que el estado | Muere. 1 falla: `InscripcionServiceCancelarTest.unaYaCanceladaDeUnaNocheEmpezadaEs409YNo422` |
| 23 | `InscripcionService:85` | Cancelar sin control de inicio | Muere. 5 fallas, `InscripcionServiceCancelarTest`: `desdeElInicioEs422YNoPromueve` (3 casos), `unaNocheEnCharlaYaEmpezadaEs422`, `unaNocheFinalizadaEs422` |
| 24 | `InscripcionService:87` | `liberaLugar` siempre `true` | Muere. 1 falla: `InscripcionServiceCancelarTest.cancelarUnaEnEsperaNoPromueveANadie` |
| 25 | `InscripcionService:87-88` | `liberaLugar` después de cancelar | Muere. 5 fallas, `InscripcionServiceCancelarTest`: `alCancelarUnaConfirmadaSePromueveLaPrimeraEnEspera`, `laPromovidaConservaSuOrdenYRecibeElAviso`, `quienCancelaYSeReinscribeEntraAlFinal`, `enCharlaTambienCancelaYPromueve`, `laPrimeraEnEsperaEsLaDeMenorOrdenYNoLaDeMenorId` |
| 26 | `InscripcionRepository:26` | La primera por id | Muere. 1 falla: `InscripcionServiceCancelarTest.laPrimeraEnEsperaEsLaDeMenorOrdenYNoLaDeMenorId` |
| 27 | `InscripcionService:97` | Promover sin filtrar la noche | Muere. 1 falla: `InscripcionServiceCancelarTest.noPromueveAQuienEsperaEnOtraNoche` |
| 28 | `InscripcionService:100` | Sin aviso a la promovida | Muere. 1 falla: `InscripcionServiceCancelarTest.laPromovidaConservaSuOrdenYRecibeElAviso` |
| 29 | `InscripcionService:92` | Avisar a quien cancela | Muere. 1 falla: `InscripcionServiceCancelarTest.quienCancelaConservaSuUltimoAviso` |
| 30 | `Inscripcion:65` | `orden <= 0` → `orden < 0` | Muere. 1 falla: `InscripcionTest.rechazaUnOrdenCeroONegativo` (caso 0) |
| 31 | `Inscripcion:89` | `verificarCancelable` no lanza | Muere. 4 fallas. `InscripcionTest`: `unaCanceladaNoSeVuelveACancelar`, `unaCanceladaNoEsCancelable`. `InscripcionServiceCancelarTest`: `unaYaCanceladaEs409YNoPromueve`, `unaYaCanceladaDeUnaNocheEmpezadaEs409YNo422` |
| 32 | `Inscripcion:102` | `promover` sin control | Muere. 2 fallas, `InscripcionTest`: `unaConfirmadaNoSePromueve`, `unaCanceladaNoSePromueve` |
| 33 | `Inscripcion:105` | `promover` suma 1 al `orden` | Muere. 3 fallas y 1 error: `InscripcionTest.unaEnEsperaSePromueveYConservaSuOrden`. `InscripcionServiceCancelarTest`: `alCancelarUnaConfirmadaSePromueveLaPrimeraEnEspera`, `laPromovidaConservaSuOrdenYRecibeElAviso`, `quienCancelaYSeReinscribeEntraAlFinal` |
| 34 | `Inscripcion:28` | Sin restricción única | Muere. 1 falla: `InscripcionPersistenciaTest.dosInscripcionesDeLaMismaNocheNoRepitenElOrden` |
| 35 | `InscripcionController:56 y 65` | `isAuthenticated()` en inscribir y cancelar | Muere. 8 fallas, `InscripcionControllerTest`: `sinElRolVisitanteInscribirEs403` (4 casos), `sinElRolVisitanteCancelarEs403` (4 casos) |
| 36 | `InscripcionController:37` | `isAuthenticated()` en `mias` | Muere. 4 fallas: `InscripcionControllerTest.sinElRolVisitanteMisInscripcionesSon403` (4 casos) |
| 37 | `InscripcionController:46` | Sin COMISION | Muere. 2 fallas, `InscripcionControllerTest`: `losInscriptosDeUnaNocheResponden200` (caso COMISION), `losInscriptosDeUnaNocheInexistenteSon404` |
| 38 | `InscripcionController:46` | `isAuthenticated()` en los inscriptos | Muere. 3 fallas: `InscripcionControllerTest.conOtroRolLosInscriptosSon403` (3 casos) |
| 39 | `InscripcionController:55` | Sin `@ResponseStatus` | Muere. 3 fallas, `InscripcionControllerTest`: `inscribirResponde201SinLocationYConElJsonDelAnexoA5`, `unSocioConElRolVisitanteSeInscribe`, `unCuerpoConOtraPersonaSeIgnora` |
| 40 | `InscripcionController:60` | Otra persona en lugar del `sub` | Muere. 6 fallas, `InscripcionControllerTest`: los 3 de la mutación 39, `inscribirEnUnaNocheInexistenteEs404`, `unaSegundaInscripcionEs409`, `inscribirDespuesDelInicioEs422ConLaRegla` |
| 41 | `InscripcionRepository:29` | Inscriptos por id | Muere. 1 falla: `InscripcionServiceConsultasTest.losInscriptosIncluyenLasCanceladasYVanPorOrden` |
| 42 | `InscripcionRepository:32` | Mías por `orden` | Muere. 1 falla: `InscripcionServiceConsultasTest.misInscripcionesIncluyenLasCanceladasYVanPorId` |
| 43 | `InscripcionService:107-109` | Sin comprobar la noche | Muere. 1 falla: `InscripcionServiceConsultasTest.losInscriptosDeUnaNocheInexistenteSon404` |
| 44 | `InscripcionService:110` | Inscriptos sin las CANCELADA | Muere. 1 falla: `InscripcionServiceConsultasTest.losInscriptosIncluyenLasCanceladasYVanPorOrden` |
| 45 | `InscripcionService:116` | Mías sin las CANCELADA | Muere. 1 falla: `InscripcionServiceConsultasTest.misInscripcionesIncluyenLasCanceladasYVanPorId` |
| 46 | `InscripcionService:105 y 114` | Sin `@Transactional(readOnly = true)` en las dos consultas (se quitó la anotación entera) | Sobrevive (esperada). Confirmada con la suite completa: 1237 tests, sin fallas ni errores |
| 47 | `NocheService:91-92` | Intercambiar los estados | Muere. 2 fallas: `NocheServiceConteosTest.listarCuentaCadaNocheSinMezclarlas`, `NocheServiceConsultasTest.listarArmaLosConteosConUnaSolaConsulta` |
| 48 | `NocheService:90` | `get` sin valor por defecto | Muere. 2 errores: `NocheServiceConteosTest.listarCuentaCadaNocheSinMezclarlas`, `NocheServiceConsultasTest.listarArmaLosConteosConUnaSolaConsulta` |
| 49 | `NocheService:89-93` | Dos conteos por noche | Muere. 1 falla: `NocheServiceConsultasTest.listarArmaLosConteosConUnaSolaConsulta` |
| 50 | `NocheService:114` | Sin avisar al pasar a CHARLA | Muere. 3 fallas: `NocheServiceCharlaAvisoTest.elAvisoQuedaGuardadoEnConfirmadasYEnEspera`, `NocheServiceCharlaAvisoTest.reemplazaElAvisoAnterior`, `NocheServiceCharlaTest.avisaAConfirmadasYEnEsperaPeroNoACanceladas` |
| 51 | `NocheService:121` | Sin filtrar las CANCELADA | Muere. 2 fallas: `NocheServiceCharlaTest.avisaAConfirmadasYEnEsperaPeroNoACanceladas`, `NocheServiceCharlaAvisoTest.unaCanceladaNoRecibeElAviso` |
| 52 | `NocheService:109-114` | Avisar antes de los controles | Muere. 2 fallas, `NocheServiceCharlaTest`: `siYaEmpezoNoAvisaANadie`, `siNoEstaProgramadaNoAvisaANadie` |
| 53 | `AvisoServiceImpl:38` | Log sin la noche | Muere. 2 fallas: `AvisoServiceImplTest.elAvisoAlVisitanteQuedaEnElLogConLaInscripcionLaNocheYElVisitante`, `InscripcionServiceInscribirTest.elLogDelAvisoLlevaElIdDeLaInscripcion` |

**La que sobrevive a propósito, 46.** `Inscripcion` no tiene relaciones LAZY, así que armar el DTO no depende de la transacción. La anotación se deja para que las dos consultas queden iguales que `listar` y `consultar`, y porque `readOnly` evita el dirty checking frente a un `@Transactional` común.

**Notas sobre las que mueren:**

- **18 y 52:** al armar la lista se previó que sobrevivirían. Se agregaron los tests en `b595793`, y murieron.
- **Errores, causados por la mutación y no por Docker:**
  - **4:** el mock no tiene `findById`: 2 `RecursoNoEncontradoException` y 1 `UnnecessaryStubbingException`;
  - **5:** consulta con bloqueo sin transacción (`InvalidDataAccessApiUsageException`);
  - **13:** `ConflictoException` de la duplicada, porque la persona ya tiene una CANCELADA;
  - **14 y 33:** el `orden` repetido choca con la restricción única;
  - **48:** `NullPointerException` en la noche sin inscripciones.
- **1 a 3:** hicieron fallar `InscripcionConcurrenciaTest` 5 de 5 veces. Antes de mutar, con el código correcto, pasó 5 de 5 sobre `6c80f6f`; `b595793` solo agrega tests en otras clases. Esos tests dependen de cómo se crucen los hilos. Lo determinístico son los tres tests que comprueban el modo de bloqueo.
- **17:** el script frenó una vez por un falso positivo de su detector de Ryuk: la palabra aparecía en la salida capturada que cita el mensaje de la aserción. No fue un problema de Docker. Se repitió, y murió.

**No probado:**

- **El recorrido de punta a punta por el Gateway.** No se hace en esta tarea: lo cubre la colección del proceso D (tarea A.4).
- **Un pedido HTTP real contra la base.** `InscripcionControllerTest` usa el servicio simulado, y los tests de servicio y de concurrencia llaman directo a `InscripcionService`.
- **El 500 de `NOWAIT` y el de la restricción única:** salen de leer `ManejadorGlobalErrores` y `ConcurrenciaAdvice`, no de una corrida.
- **Swagger de estas rutas:** `swaggerMuestraLasRutasConSusRoles` cubre solo las rutas del documento 10.

## 14. Configuración

| Clave (`noches.yml`) | Valor | Uso |
|---|---|---|
| `noches.visitantes-por-equipo` | 8 (perfil `demo`: 2) | Cupo de la noche, que se calcula al crearla (documento 10) |

Sin claves, dependencias, variables ni puertos nuevos. El pool de conexiones queda con el valor por defecto de HikariCP, 10 (sección 4.2).

Comandos: `cd ms-observaciones && ./mvnw clean test`, con Docker corriendo.

## 15. Integración con el resto

- **Ofrece:** las cuatro rutas de inscripciones del Anexo A.5 con el `InscripcionDTO` de ese anexo, y `confirmadas` y `enEspera` reales en `NocheDTO`.
- **Usa:**
  - `AvisoService.avisarVisitante`, el bean `Clock` y `SeguridadConfig` (D);
  - las excepciones y el manejador de errores (commons).
- **Cambia en los contratos:** los Anexos A.2, A.4, A.5 y A.6 no cambian. En `docs/contratos/interfaces-observaciones.md` cambia solo la descripción de `Inscripcion` y de su línea de log, a pedido de D.
- **Sin flechas nuevas entre integrantes** en el grafo del plan (sección 1): `N --> AV` ya existe.
- **Para la tarea A.3:** R19, R20 y finalizar tienen que tomar el mismo bloqueo, sin llamadas remotas mientras lo tienen (`0026-noches-inscripciones.md`, Consecuencias).
- **No le corresponde:** R19, R20 y la finalización automática (tarea A.3); `SeguridadConfig` (D).

## 16. Relación con el enunciado

Las frases entre comillas son de `docs/enunciado.pdf`.

- **Reglas de negocio.** El enunciado pide identificar "reglas de negocio relevantes". R18 se aplica en un orden definido, con sus valores límite probados (sección 13).
- **Autorización.** El enunciado pide "autorización de las operaciones de acuerdo con los roles definidos". La matriz del dominio §9 está en `@PreAuthorize`, y las mutaciones 35 a 38 prueban que se controla. La propiedad de la inscripción se controla aparte, en el servicio.
- **APIs REST.** El enunciado pide "utilizar códigos de respuesta HTTP coherentes" y "contemplar y comunicar adecuadamente situaciones de error". Son 201, 200, 400, 401, 403, 404, 409 y 422, en ProblemDetail (sección 11).
- **Errores.** El enunciado evalúa el "tratamiento de errores y situaciones excepcionales". Dos pedidos simultáneos no pasan el cupo ni repiten el `orden`, y eso se prueba con hilos reales (sección 13).
- **Colaboración entre microservicios.** No aplica en esta tarea: no llama a otros servicios (sección 8).
- **Documentación.** El enunciado pide "estar documentadas mediante OpenAPI / Swagger". Las cuatro rutas tienen `@Operation` con sus roles, pero solo con el código de éxito (sección 17).

## 17. Limitaciones y pendientes

- **`ddl-auto: update` sobre un volumen viejo no se probó.** La `Inscripcion` provisoria nunca fue entidad, así que no hubo tabla: Hibernate tendría que crear `inscripcion` de cero, sin cambiar columnas.
- **Queda para la tarea A.3** (`0026-noches-inscripciones.md`, punto 2 y Consecuencias):
  - R19, R20 (`quitarEquipo`) y finalizar tienen que tomar el mismo bloqueo, sin llamadas remotas mientras lo tienen. R19 consulta el clima antes de tomarlo;
  - R20 tiene que devolver a la lista de espera a las confirmadas que queden afuera del cupo nuevo. Si no, deja de valer la regla de la que depende la promoción, que no compara con el cupo.
- **"Gana el último" se cierra solo para inscribirse, cancelar y pasar a CHARLA.** Hasta la tarea A.3, las demás operaciones sobre la noche no toman el bloqueo.
- **Sin timeout de bloqueo.** Si una transacción se queda con el bloqueo, los demás pedidos esperan y pueden agotar el pool de conexiones de todo el servicio (sección 4.2).
- **La restricción única `(noche_id, orden)` respondería 500 si saltara.** Con el bloqueo no debería pasar (`0026-noches-inscripciones.md`, punto 3).
- **El log del aviso sale antes de confirmar.** Si la transacción hace rollback, los datos se deshacen, pero la línea del log queda escrita.
- **Swagger documenta solo el código de éxito,** como en el documento 10. Los errores están en la sección 11.
- **R19, R20 y la finalización automática siguen sin implementar** (tarea A.3).
- **La decisión `0026-noches-inscripciones.md` sigue en estado propuesta** hasta que se apruebe el MR.
