# 05 · Inasistencias y suspensión automática (R4)
Autora: Trinidad Sivoff (A) · MR: pendiente · Estado: implementado y probado (150 tests y prueba de punta a punta con Docker Compose desde cero) · Decisiones que usa: 0002, 0004, 0011, 0012 y 0016 · Menciona: 0006, 0007, 0013, 0014 y 0015

## 1. Objetivo funcional

Cuando un socio falta a un turno o lo cancela con menos de 3 h de anticipación, ms-observaciones se lo informa a ms-socios. ms-socios guarda la **inasistencia**, aplica R4 y responde cómo quedó el socio:

- cuántas inasistencias tiene dentro de la ventana, incluida la nueva;
- si está suspendido y hasta cuándo.

Con 3 inasistencias en 90 días, ms-socios crea una suspensión de 30 días. Desde ese momento la elegibilidad informa `suspendidoHasta` y ms-observaciones no deja reservar al socio (R1).

El pedido es idempotente por `reservaId`: si llega dos veces la misma reserva, la segunda no registra nada y responde 200. Así ms-observaciones puede reintentar sin miedo a sancionar dos veces.

Esta tarea es el segundo MR del negocio de ms-socios. Agrega:

- la entidad `Inasistencia`, con su enum `MotivoInasistencia`, y lo que necesita `Suspension` para crear la suspensión automática;
- R4, aplicada según las decisiones 0012 y 0016;
- `POST /internal/socios/{sub}/inasistencias`, como está en `docs/contratos/socios.md`;
- los parámetros de R4 en la configuración (`socios.inasistencias.*` y `socios.suspension.dias`, plan A.7).

## 2. Relación con el dominio

- **R4 (dominio §5):** "Tres inasistencias sin aviso en 90 días suspenden al socio durante 30 días. La fecha de la inasistencia es el inicio del turno". Cómo se mide la ventana, desde cuándo corre la suspensión y qué pasa con las inasistencias desordenadas está en la decisión 0012, con los puntos 1 y 2 modificados y el punto 4 completado por la 0016.
- **Las reservas futuras del socio suspendido se mantienen (dominio §5, R4):** "Las reservas futuras que ya tenía el socio suspendido se mantienen: R1 se controla al reservar". Por eso ms-socios no avisa a nadie cuando suspende: solo cambia lo que responde la elegibilidad.
- **Sanción de R15 (dominio §5):** cancelar con menos de 3 h "cuenta como inasistencia". La responsabilidad de R15 se reparte: la propiedad es de ms-observaciones y la sanción, de ms-socios. Llega con motivo `CANCELACION_TARDIA` y cuenta igual que `NO_ASISTIO` (decisión 0012, punto 6).
- **Proceso C, cierre de sesión (dominio §6; decisión 0015, de B, en develop):** cuando el instructor indica que el socio no asistió, B registra la inasistencia con motivo `NO_ASISTIO`, con el token de servicio (plan 2.2).
- **Cancelación tardía (plan C.3):** D registra la inasistencia antes de cancelar la reserva, con `fecha` = inicio del turno y motivo `CANCELACION_TARDIA`, con el token de servicio. Ya está en `develop` (MR !21 de D), por ahora contra el `FakeSociosClient`.
- **El cierre automático no registra inasistencias (dominio §6, proceso B, paso 6, y tabla de estados de §11):** "No se registran horas ni inasistencia, porque la omisión fue del cierre y no del socio". Este endpoint no tiene que distinguir nada: simplemente nadie lo llama en ese caso.
- **Fallas (dominio §8):** si ms-socios no responde durante un cierre o una cancelación tardía, ms-observaciones devuelve 503 y la reserva queda como estaba. Como las llamadas remotas van antes de guardar el cambio local (plan C.3), puede pasar que ms-socios ya haya guardado la inasistencia y la respuesta no llegue: porque respondió tarde, o porque ms-observaciones falló después de la llamada. Entonces ms-observaciones reintenta con la misma `reservaId`. Sin idempotencia, el socio tendría dos faltas por una sola reserva; con ella, el reintento responde 200 y no registra nada.
- **Datos (dominio §4):** `Inasistencia` (socio, reserva, fecha, motivo) y `Suspension` (socio, desde, hasta).

## 3. Responsabilidad arquitectónica

- **Por qué A:** el plan 2.6 le da a A todo `ms-socios/`. La tabla de A en la sección 3 le asigna R4 y el endpoint interno de inasistencias, idempotente por `reservaId`.
- **Por qué ms-socios:** es el dueño de las inasistencias y las suspensiones (dominio §3 y §4). ms-observaciones conoce las reservas pero no el historial del socio, así que informa la falta y ms-socios decide si suspende.
- **Por qué la respuesta es informativa:** `SociosClient.registrarInasistencia` devuelve `void` (A.6). B y D solo necesitan saber que respondió 2xx; los datos de la respuesta sirven para ver qué pasó.
- **Lo que no le corresponde a esta tarea:**
  - los endpoints públicos de A.5 (`GET /api/socios/{id}/inasistencias`, `GET /api/socios/{id}/suspensiones`, las suspensiones manuales de COMISION);
  - el `SociosClient` real de ms-observaciones, que lanza `SocioNoEncontradoException` ante un 404 (decisiones 0013 y 0014). La línea de `docs/contratos/socios.md` que dice que eso "se decide en la tarea del `SociosClient`" se actualiza en ese MR;
  - qué hace ms-observaciones con el 404: al reservar lo traduce a 422 R1 (0013) y al cancelar lo deja como 404 (0014).

## 4. Decisiones de diseño

Lo que el contrato no fija lo resuelven la 0012 y la 0016 (R4), la 0011 (seguridad) y la 0004 (el manejador de errores de commons en los `@WebMvcTest`). La concurrencia (4.3) no necesita una decisión nueva: no cambia ninguna regla ni ninguna respuesta.

### 4.1 Entidades y paquetes

| Tema | Alternativas | Elegida y por qué |
|---|---|---|
| Paquete | Ponerlo en `suspension/` o en `socio/` | Un paquete nuevo, `inasistencia/`, con la entidad, el enum, el repositorio, el servicio, el controller, `dto/` y `InasistenciasProperties`. Es una funcionalidad propia (plan 2.1: un paquete por funcionalidad) |
| Campos de `Inasistencia` | Solo los del dominio §4 | Los del dominio (`socio`, `reservaId`, `fecha`, `motivo`) y dos más que piden las reglas: `inasistenciasEnVentana` y `suspension`. El contrato pide devolver en un 200 el número que se guardó, y la 0012 pide saber si ya generó una suspensión |
| Cómo se marca que ya generó una suspensión | Un `boolean consumida` | Una relación `@ManyToOne` a la `Suspension` que generó, que admite `null`. Si es `null`, todavía cuenta; si no, ya está consumida. Además queda guardado qué suspensión generó cada inasistencia |
| Reserva | Una relación con la reserva | `reservaId` es un `Long` simple: la reserva está en el esquema de ms-observaciones y ms-socios no la conoce. Es solo la clave de la idempotencia (contrato, "Qué NO hace ms-socios") |
| Motivo | Un `String` | `enum MotivoInasistencia { NO_ASISTIO, CANCELACION_TARDIA }`, con los valores de A.2, guardado como texto. Un valor desconocido en el pedido da 400 |
| Crear la suspensión automática | Calcular las fechas en el servicio | Un método de fábrica, `Suspension.porInasistencias(socio, fecha, ahora, duracion)`, que arma desde `min(fecha, ahora)` hasta `fecha + 30 días` (0012, punto 3). La regla queda en la entidad, con su test, y `Suspension` no suma columnas |
| Relaciones y estilo | `@OneToMany` desde `Socio` | Igual que en el documento 04: `@ManyToOne(fetch = LAZY)` hacia `Socio`, constructor `protected` para JPA, sin setters ni Lombok. Con `open-in-view: false`, una colección lazy fallaría fuera de la transacción |

### 4.2 Reglas

| Tema | Alternativas | Elegida y por qué |
|---|---|---|
| Ventana (0016, punto 1) | La 0012 literal, solo con el borde de abajo | Cuenta una inasistencia no consumida si `fechaNueva − 90 días ≤ fecha ≤ fechaNueva + 90 días`, con los dos bordes incluidos. Sin el borde de arriba, un registro muy tardío juntaría faltas que no están a 90 días entre sí |
| Dónde se calcula la ventana | Una consulta en el repositorio | Un método de la entidad, `cuentaEnVentanaDe(fechaNueva, ventana)`, y el repositorio solo trae las inasistencias del socio. Los bordes se prueban sin base, con instantes fijos, igual que la vigencia del documento 04 |
| Cuándo se suspende (0016, punto 2) | Solo con exactamente el límite | Si la nueva cuenta `limite` o más, incluida ella, se crea la suspensión, se consumen todas las que contó y se responde el número real. Así ninguna falta de esa ventana queda suelta para sancionar dos veces, y la respuesta coincide con lo que se consumió |
| Suspensión cuando ya hay otra | No crear una nueva | Se crea igual, y la vigencia toma la de fin más lejano (0012, puntos 4 y 5). Así una suspensión manual de COMISION no tapa la de R4 |
| Suspensión vigente compartida | Copiar el cálculo de la elegibilidad | Un componente, `suspension/VigenciaSuspensiones`, con `suspendidoHasta(String socioId, Instant ahora)`. Lo usan la elegibilidad y las inasistencias, así el criterio de la 0012 (punto 5) está en un solo lugar |
| Un solo "ahora" | Pedirle la hora al `Clock` en cada paso | El servicio lee el `Clock` una vez y usa ese instante para el `desde` de la suspensión y para la vigencia de la respuesta. Todo el pedido mira la misma hora, y es más fácil de seguir y de probar |
| Socio INACTIVO | Rechazarlo | Recibe inasistencias igual, como dice el contrato. El estado del socio no cambia R4 |
| Parámetros (A.7) | Constantes en el código | `InasistenciasProperties("socios.inasistencias")` con `ventanaDias` y `limite`, y `SuspensionProperties("socios.suspension")` con `dias`. En el `application.yml` se escribe 90, 3 y 30, igual que los cupos del documento 04 |
| Las `Duration` | Guardar un `int` de días y convertirlo en el servicio | `Duration` con `@DurationUnit(ChronoUnit.DAYS)`: el `90` del yml se lee como 90 × 24 h, que es lo que pide la 0012 (punto 1). Llevan `@NotNull` y `@DurationMin(days = 1)`, y `limite` lleva `@Positive`: si falta una clave o vale 0, la aplicación no arranca |

### 4.3 Concurrencia e idempotencia

| Tema | Alternativas | Elegida y por qué |
|---|---|---|
| Dos reservas distintas del mismo socio al mismo tiempo | Nada: confiar en que no pase | **Bloqueo de la fila del socio** (`SELECT … FOR UPDATE`, con `@Lock(PESSIMISTIC_WRITE)` en `SocioRepository`). Es el motivo principal: si B cierra una reserva y D cancela otra del mismo socio a la vez, sin bloqueo los dos cuentan 2 y nadie suspende, o los dos llegan a 3 y crean dos suspensiones. Con el bloqueo, el segundo pedido espera al primero y cuenta con su inasistencia ya guardada |
| Orden: socio antes que `reservaId` | Buscar primero la `reservaId` | El bloqueo es lo primero que hace el servicio. Si el socio no existe, la consulta no devuelve nada y responde 404 antes de mirar la `reservaId`, que es el orden que pide el contrato |
| El bloqueo y la elegibilidad | Bloquear también las lecturas | El `FOR UPDATE` solo hace esperar a quien quiere bloquear o modificar la misma fila del socio. Los `SELECT` comunes de la elegibilidad no piden bloqueo: PostgreSQL les muestra la última versión confirmada, así que no esperan |
| La misma `reservaId` dos veces al mismo tiempo | Una tabla aparte de pedidos procesados | El bloqueo también la resuelve. El segundo pedido espera en su `FOR UPDATE` hasta que el primero confirma. Con READ COMMITTED, el nivel por defecto de PostgreSQL, cada consulta ve lo que estaba confirmado cuando empezó, así que su búsqueda por `reservaId` encuentra la fila del primero y responde 200 |
| Red de seguridad | Solo el bloqueo | **Restricción única** `uk_inasistencia_reserva` en `reserva_id`. Cubre el caso que el bloqueo no ve: la misma `reservaId` con otro `sub` al mismo tiempo, que bloquea dos socios distintos. Además, la base garantiza que nunca haya dos filas para una reserva |
| Si salta la restricción | Dejar que responda 500 | Se responde 200 con la inasistencia guardada, como una repetición. Sin esto, el manejador de commons respondería 500 `ERROR_INTERNO` (decisión 0002). El registro va dentro de un `TransactionTemplate`, con `saveAndFlush` para que el choque salga en esa línea. El `catch` de `DataIntegrityViolationException` rodea todo el `execute`, así atrapa también un choque al confirmar. Después, otra transacción busca la `reservaId`: si la encuentra responde 200, y si no, deja pasar el error |
| Por qué el método público no es `@Transactional` | `@Transactional` en el servicio | Después del choque, la transacción y la sesión de Hibernate quedan inválidas: cualquier consulta posterior en ellas falla. Si el método público fuera `@Transactional`, la búsqueda del `catch` se uniría a esa transacción rota. Por eso el método no lo es, y cada intento abre la suya con el `TransactionTemplate`. Tampoco sirve un método `@Transactional` aparte en la misma clase: `@Transactional` funciona con el proxy de Spring, que no intercepta las llamadas dentro del mismo bean. `TransactionTemplate` es programático: abre y confirma la transacción desde el código, sin proxy, así que funciona igual. Por el mismo motivo del proxy (decisión 0006, punto 6) `EquipamientoHttp` y `EquipamientoClientImpl` son dos beans, y lo van a ser `SociosHttp` y `SociosClientImpl` (decisión 0013, punto 5) |

### 4.4 Endpoint

| Tema | Alternativas | Elegida y por qué |
|---|---|---|
| Ruta y cuerpo | — | `POST /internal/socios/{sub}/inasistencias`, con `@Valid @RequestBody InasistenciaPedido(reservaId, fecha, motivo)`, como dice el contrato. Va en un controller nuevo, `InasistenciaInternoController`, con el mismo `@Tag` de Swagger que la elegibilidad |
| Validaciones | Validar a mano en el servicio | Anotaciones en el record: `reservaId` `@NotNull @Positive`, `fecha` `@NotNull`, `motivo` `@NotNull`. Los mensajes son los de los ejemplos del contrato ("El motivo es obligatorio", "El id de la reserva tiene que ser positivo"). `fecha` no tiene límite de rango. El manejador de commons arma el 400 `VALIDACION`, con `errores` si falla un campo (decisión 0002) |
| Permisos | Aceptar también al SOCIO con su `sub` | `@PreAuthorize("hasRole('SERVICIO')")`. Registrar una inasistencia es una acción del sistema (plan 2.2), así que ningún rol de persona puede hacerlo, ni siquiera el socio sobre sí mismo. Hay dos barreras: el Gateway no enruta `/internal/**` y responde 404 (plan 2.2), así que desde afuera no se llega; y si alguien llega por la red interna, igual necesita el rol SERVICIO |
| Orden 401 → 400 → 403 → 404 | Controlar cada paso a mano | Sale de Spring, igual que en la elegibilidad: el filtro de seguridad da el 401; Spring lee y valida el cuerpo antes de llamar al método (400); `@PreAuthorize` se evalúa al llamarlo (403); el servicio busca al socio (404) |
| 201 o 200 | Siempre 200 | El servicio devuelve si la inasistencia es nueva, y el controller responde 201 o 200, como pide A.3. Sin `Location`: no hay una ruta a la que apuntar, porque los `GET` públicos de A.5 no van en este MR |
| 404 | Una excepción propia | `RecursoNoEncontradoException("SOCIO_NO_ENCONTRADO", "No existe el socio " + sub)` de commons, igual que en la elegibilidad. El manejador de commons arma el ProblemDetail (decisión 0002). El mensaje es el mismo que usa `SocioNoEncontradoException` en ms-observaciones |
| Respuesta | Devolver la entidad | `record InasistenciaRespuestaDTO(inasistenciasEnVentana, suspendido, suspendidoHasta)`, en el orden del contrato. `suspendido` es `suspendidoHasta != null`, así los dos campos no pueden contradecirse |
| La misma `reservaId` con otro `sub` | Responder 409 | 200 con el número y la vigencia del socio de la inasistencia **guardada**, como dice el contrato. Es un error de quien llama, que este endpoint no corrige. Se deja un `log.warn` con los dos `sub` y la `reservaId` para poder encontrarlo; no cambia la respuesta |

### 4.5 Pruebas

| Tema | Alternativas | Elegida y por qué |
|---|---|---|
| Valores de R4 | Probarlos por HTTP | `InasistenciaServiceTest`, con los repositorios simulados y un `Clock` fijo. Hay un test por cada ejemplo con nombre del contrato, incluidos `inasistencia-mas-del-limite` e `inasistencia-registro-tardio`, más los bordes de la 0016 (90 días antes y después cuentan, 91 no) |
| Reglas de las entidades | Solo a través del servicio | `InasistenciaTest` (la ventana y sus bordes) y `SuspensionTest` (desde `min(fecha, ahora)` y hasta `fecha + 30 días`). Son los tests más simples para explicar cada regla |
| Forma del JSON, códigos y orden | — | `@WebMvcTest` del controller con el servicio simulado y `jwt()` por rol (contrato, "Cómo se verifica"): 201 y 200, los ejemplos de error, el 400 antes del 403 y 403 para cada rol que no es SERVICIO |
| Lo que solo se ve con la base | `@DataJpaTest` de la ventana | La ventana está en Java, así que no hace falta. Lo que sí necesita PostgreSQL va en `InasistenciasIntegracionTest` (`@SpringBootTest` con Testcontainers): la tercera inasistencia crea la suspensión y la elegibilidad la muestra, una `reservaId` repetida deja una sola fila, y la restricción única responde 200 |
| Cómo se prueba la restricción | Dos hilos que pidan a la vez | Un `@MockitoSpyBean` sobre el repositorio hace que la búsqueda por `reservaId` "no vea" la fila ya guardada, así el guardado choca con la restricción siempre igual. Un test con hilos puede fallar o pasar según el momento; queda anotado en la sección 17 |
| Parámetros | Solo `ArranqueTest` | Un test por cada clase de parámetros con `ApplicationContextRunner`, como `CupoPropertiesTest`: `90` se lee como 90 × 24 h, y si falta una clave o `ventana-dias` vale 0, la aplicación no arranca |
| Criterio de aceptación del plan | — | "La tercera inasistencia crea la suspensión", en `InasistenciasIntegracionTest` y en la prueba de punta a punta con Docker Compose |

## 5. Estructura de archivos

`…/` abrevia `ms-socios/src/main/java/ar/edu/utn/frc/club/socios/`; los tests van en el mismo paquete bajo `src/test/java/`.

| Archivo | Nuevo o modificado | Responsabilidad |
|---|---|---|
| `…/inasistencia/MotivoInasistencia.java` | Nuevo | Enum de A.2: `NO_ASISTIO`, `CANCELACION_TARDIA` |
| `…/inasistencia/Inasistencia.java`, `…/inasistencia/InasistenciaRepository.java` | Nuevos | La inasistencia, con la ventana (`cuentaEnVentanaDe`) y `consumirPor`; `findByReservaId` y `findBySocioId` |
| `…/inasistencia/InasistenciaService.java` | Nuevo | R4 y la idempotencia, con `TransactionTemplate` (sección 4.3) |
| `…/inasistencia/InasistenciaInternoController.java` | Nuevo | `POST /internal/socios/{sub}/inasistencias` con su `@PreAuthorize` |
| `…/inasistencia/dto/InasistenciaPedido.java`, `…/inasistencia/dto/InasistenciaRespuestaDTO.java` | Nuevos | El cuerpo y la respuesta de A.3 |
| `…/inasistencia/InasistenciasProperties.java`, `…/suspension/SuspensionProperties.java` | Nuevos | `socios.inasistencias.*` y `socios.suspension.dias` (A.7) |
| `…/suspension/VigenciaSuspensiones.java` | Nuevo | La suspensión vigente (0012, punto 5), compartida con la elegibilidad |
| `…/suspension/Suspension.java` | Modificado | `porInasistencias(socio, fecha, ahora, duracion)` |
| `…/socio/SocioRepository.java` | Modificado | `buscarParaActualizar`, con `@Lock(PESSIMISTIC_WRITE)` |
| `…/elegibilidad/ElegibilidadService.java` | Modificado | Usa `VigenciaSuspensiones` en lugar de su cálculo privado |
| `…/SociosApplication.java` | Modificado | Solo el Javadoc: nombra los tres `@ConfigurationProperties` |
| `src/main/resources/application.yml` | Modificado | Bloques `socios.inasistencias` y `socios.suspension` |
| `src/test/.../CausasDeArranque.java` | Nuevo | Ayuda de los tests de parámetros: busca la causa de una falla de arranque |
| `src/test/.../inasistencia/InasistenciaTest.java` | Nuevo | La ventana y `consumirPor` |
| `src/test/.../inasistencia/InasistenciasPropertiesTest.java`, `src/test/.../suspension/SuspensionPropertiesTest.java` | Nuevos | Los parámetros de R4 |
| `src/test/.../inasistencia/InasistenciaServiceTest.java` | Nuevo | Los valores de R4, con `Clock` fijo |
| `src/test/.../inasistencia/InasistenciaInternoControllerTest.java` | Nuevo | El contrato del proveedor: JSON, códigos y orden |
| `src/test/.../inasistencia/InasistenciasIntegracionTest.java` | Nuevo | Lo que solo se ve con PostgreSQL |
| `src/test/.../socio/SocioBloqueoTest.java` | Nuevo | El `FOR UPDATE` del socio |
| `src/test/.../suspension/SuspensionTest.java` | Modificado | `porInasistencias` |
| `src/test/.../socio/CupoPropertiesTest.java` | Modificado | Usa `CausasDeArranque` |
| `src/test/.../elegibilidad/ElegibilidadServiceTest.java` | Modificado | Solo el constructor, con una `VigenciaSuspensiones` real |
| `src/test/.../ArranqueTest.java` | Modificado | La tabla `inasistencia` y su restricción, los parámetros de R4 y la ruta en Swagger |
| `docs/decisiones/0016-ventana-y-limite-de-r4.md` | Nuevo | Ventana simétrica y más inasistencias que el límite |
| `docs/decisiones/0012-aplicacion-de-r4.md` | Modificado | Solo la línea de estado |
| `docs/contratos/socios.md` | Modificado | Dos ejemplos nuevos, "Cómo se aplica R4", la fila de `inasistenciasEnVentana` y "Cómo se verifica" |
| `docs/integrantes/a/05-socios-inasistencias.md` | Nuevo | Este documento |

No se tocó ningún archivo de otra integrante. `docs/contratos/socios.md` es de A, pero un cambio ahí es un cambio de contrato: B y D son revisoras obligatorias del MR.

## 6. Explicación del código

**`Inasistencia`**
- Entidad JPA con el estilo del documento 04: constructor `protected` para JPA, un constructor con los datos y getters, sin setters.
- Todas las columnas llevan `nullable = false`, salvo `suspension_id`.
- `@Table(uniqueConstraints = @UniqueConstraint(name = "uk_inasistencia_reserva", columnNames = "reserva_id"))`: una reserva tiene como mucho una inasistencia.
- `cuentaEnVentanaDe(fechaNueva, ventana)`: `true` si no está consumida y `fechaNueva − ventana ≤ fecha ≤ fechaNueva + ventana` (0016, punto 1).
- `consumirPor(suspension)` guarda la suspensión que la consumió. Si ya estaba consumida, lanza `IllegalStateException`: una inasistencia genera como mucho una suspensión.

**`Suspension.porInasistencias(socio, fecha, ahora, duracion)`**
- Arma desde `min(fecha, ahora)` hasta `fecha + duracion` (0012, punto 3) y llama al constructor, así `FranjaHoraria` sigue validando.

**`VigenciaSuspensiones.suspendidoHasta(socioId, ahora)`**
- Es el cálculo que antes era privado de `ElegibilidadService`: de las suspensiones del socio, las vigentes en `ahora`, y la `hasta` más lejana, o `null`.
- Recibe `ahora` en lugar de leer el `Clock`, así quien la llama usa un solo instante en todo el pedido. `ElegibilidadService` le pasa `clock.instant()`.

**`InasistenciasProperties` y `SuspensionProperties`**
- Records con `@ConfigurationProperties`, `@Validated`, `@DurationUnit(DAYS)`, `@NotNull` y `@DurationMin(days = 1)` en las `Duration`, y `@Positive` en `limite`. Los registra `@ConfigurationPropertiesScan`.

**`SocioRepository.buscarParaActualizar(id)`**
- `@Query("select s from Socio s where s.id = :id")` con `@Lock(PESSIMISTIC_WRITE)`: Hibernate le agrega `FOR UPDATE`. Se usa `@Query` y no un nombre derivado para que se vea exactamente qué consulta hace.

**`InasistenciaService.registrar(sub, pedido)`**
- No es `@Transactional`. Lee el `Clock` una vez y abre la transacción con un `TransactionTemplate` (sección 4.3).
- Dentro de la transacción:
  1. `buscarParaActualizar(sub)`: bloquea al socio, o 404 `SOCIO_NO_ENCONTRADO`;
  2. `findByReservaId`: si ya existe, es una repetición;
  3. de las inasistencias del socio, las que `cuentaEnVentanaDe(fecha, 90 días)`. La cuenta es esa cantidad + 1;
  4. `saveAndFlush` de la nueva, con esa cuenta;
  5. si la cuenta es `≥ limite`, guarda `Suspension.porInasistencias(...)` y la usa para consumir las que contó y la nueva. Las consumidas se guardan solas al confirmar, porque están dentro de la transacción;
  6. responde la cuenta y `vigencia.suspendidoHasta(sub, ahora)`, con `nueva = true`.
- Si el `execute` lanza `DataIntegrityViolationException`, otro `TransactionTemplate`, de solo lectura, busca la `reservaId`. Si la encuentra, es una repetición; si no, deja pasar el error.
- **Repetición:** responde el `inasistenciasEnVentana` guardado y la vigencia del socio de la inasistencia guardada, con `nueva = false`. Si ese socio no es el de la ruta, deja un `log.warn` con la `reservaId` y los dos `sub`.

**`InasistenciaInternoController`**
- `POST /internal/socios/{sub}/inasistencias` con `@PreAuthorize("hasRole('SERVICIO')")` y `@Valid @RequestBody InasistenciaPedido`.
- Responde 201 si `nueva` es `true` y 200 si no, sin `Location`.

## 7. Flujo de ejecución

El Gateway no enruta `/internal/**`: el pedido llega desde ms-observaciones por la red interna, con el token de servicio.

```mermaid
sequenceDiagram
  participant O as ms-observaciones (B en el cierre, D en la cancelación tardía)
  participant F as Filtros de ms-socios
  participant C as InasistenciaInternoController
  participant P as @PreAuthorize
  participant S as InasistenciaService
  participant B as PostgreSQL (esquema socios)
  O->>F: POST /internal/socios/{sub}/inasistencias {reservaId, fecha, motivo}
  alt sin token o con token inválido
    F-->>O: 401 NO_AUTENTICADO (RespuestasSeguridad)
  else token válido
    F->>C: autenticado (roles ROLE_*)
    alt cuerpo inválido o que no se puede leer
      C-->>O: 400 VALIDACION (manejador de commons)
    else cuerpo válido
      C->>P: llamar a registrar(sub, pedido)
      alt sin el rol SERVICIO
        P-->>O: 403 PROHIBIDO (no se toca la base)
      else SERVICIO
        P->>S: registrar(sub, pedido)
        S->>B: SELECT socio ... FOR UPDATE
        alt no existe
          S-->>O: 404 SOCIO_NO_ENCONTRADO
        else existe (queda bloqueado hasta confirmar)
          S->>B: inasistencia por reservaId
          alt ya registrada
            S-->>O: 200 con el número guardado y la vigencia de ahora
          else nueva
            S->>B: inasistencias del socio (la ventana se calcula en Java)
            S->>B: INSERT inasistencia (saveAndFlush)
            opt cuenta ≥ límite
              S->>B: INSERT suspension, y UPDATE de las consumidas al confirmar
            end
            S-->>O: 201 con la cuenta y la vigencia de ahora
          end
        end
      end
    end
  end
```

Si el `INSERT` choca con `uk_inasistencia_reserva`, la transacción se descarta, otra transacción busca la `reservaId` y la respuesta es el 200 de una repetición (sección 4.3).

## 8. Interacciones

- **ms-observaciones (consumidora):**
  - D ya registra la cancelación tardía (MR !21), por ahora contra el `FakeSociosClient`, que acepta la llamada y la escribe en el log.
  - B ya llama a `registrarInasistencia` en el cierre de sesión (decisión 0015, en develop desde el merge `7879257`), pero `CierreSesionService` recibe el `SociosClient` con `@Lazy` y todavía no hay un bean real. Hasta que exista el `SociosClient` real, un cierre con `asistio: false` da 500 y no guarda nada: lo prueba el test de B `conAsistioFalseEs500HastaQueAIntegreSociosClientYNoGuardaNada` (`CierreSinSociosClientTest`).
  - Ninguna de las dos llega todavía a este endpoint por HTTP: falta el `SociosClient` real, que es otra tarea de A.
- **La elegibilidad:** una suspensión creada por R4 aparece en `suspendidoHasta` desde el pedido siguiente (comprobado en la sección 13). Mientras se registra una inasistencia, la elegibilidad del mismo socio no espera el bloqueo (sección 4.3, y `SocioBloqueoTest`).
- **PostgreSQL:** se conecta como `socios_user`, esquema `socios`. Escribe en `inasistencia` y `suspension`, y bloquea filas de `socio`.
- **Keycloak:** igual que en el documento 03; no pide tokens.
- **Si falla la base:** el manejador de commons responde 500 `ERROR_INTERNO`. Del lado de ms-observaciones, un 5xx termina en 503 y la reserva queda como estaba, así que el reintento es seguro gracias a la idempotencia (sección 2).

## 9. Persistencia

Hibernate crea la tabla nueva con `ddl-auto: update` en el esquema `socios` (lo comprueban `ArranqueTest` y el `\d inasistencia` de la sección 13):

| Tabla | Columnas | Notas |
|---|---|---|
| `inasistencia` | `id` (identity), `socio_id`, `reserva_id`, `fecha`, `motivo`, `inasistencias_en_ventana`, `suspension_id` | Solo `suspension_id` admite `null`. `uk_inasistencia_reserva` es `UNIQUE (reserva_id)`. Claves foráneas a `socio` y a `suspension`. Hibernate agrega además un `CHECK` con los dos valores de `motivo` (sección 17) |
| `suspension` | Sin cambios | Las automáticas de R4 se guardan igual que la manual del `data.sql` |

- **Consultas:**
  - las de Spring Data: `findByReservaId` y `findBySocioId` de las inasistencias, y `findBySocioId` de las suspensiones;
  - `buscarParaActualizar`: `SELECT ... FOR UPDATE` sobre la fila del socio;
  - la ventana y la vigencia se calculan en Java (sección 4.2).
- **`data.sql`:** sin cambios. No carga inasistencias. El `setval` de `suspension` usa el máximo id de la tabla, no un número fijo, así que después de un reinicio la secuencia queda en el id más alto, incluidas las suspensiones de R4 (comprobado en la sección 13, fila 8).

## 10. Validaciones y reglas

| Regla | Dónde | Qué hace |
|---|---|---|
| R4, ventana (0016, punto 1) | `Inasistencia.cuentaEnVentanaDe` | No consumida y entre 90 días antes y 90 días después de la nueva, con los bordes incluidos |
| R4, cuándo se suspende (0016, punto 2) | `InasistenciaService` | Con 3 o más, incluida la nueva: suspensión, todas las contadas consumidas y el número real en la respuesta |
| R4, desde y hasta (0012, punto 3) | `Suspension.porInasistencias` | Desde `min(fecha, ahora)` hasta `fecha + 30 días` |
| R4, una sola suspensión por inasistencia (0012, punto 4) | `Inasistencia.consumirPor` | Las consumidas no cuentan más; consumir dos veces lanza `IllegalStateException` |
| Suspensión vigente (0012, punto 5) | `VigenciaSuspensiones` | `desde ≤ ahora < hasta`; la de fin más lejano |
| Los dos motivos cuentan igual (0012, punto 6) | `InasistenciaService` | No mira el motivo |
| Idempotencia por `reservaId` (contrato) | `InasistenciaService`, el bloqueo y `uk_inasistencia_reserva` | Una repetición responde 200 y no crea nada |
| Socio INACTIVO (contrato) | `InasistenciaService` | Recibe inasistencias igual que uno activo |
| Cuerpo (contrato) | `InasistenciaPedido` | `reservaId` obligatorio y positivo, `fecha` y `motivo` obligatorios; `fecha` sin límite de rango |
| Parámetros (A.7) | `InasistenciasProperties`, `SuspensionProperties` | Si falta una clave o vale 0, la aplicación no arranca |
| Permisos | `@PreAuthorize` del controller | Solo SERVICIO |

## 11. Manejo de errores

| Caso | Quién responde | HTTP y `codigo` |
|---|---|---|
| Sin token o con token inválido | `RespuestasSeguridad` (commons, 0011) | 401 `NO_AUTENTICADO` |
| Falta un campo o `reservaId` no es positivo | Manejador global de commons, por `@Valid` | 400 `VALIDACION`, con `errores` |
| `motivo` desconocido o `fecha` con formato inválido | Manejador global de commons: el cuerpo no se puede leer | 400 `VALIDACION`, sin `errores` |
| Sin el rol SERVICIO | Manejador global de commons, porque `@PreAuthorize` falla dentro del controller | 403 `PROHIBIDO` |
| `sub` que no es socio | `InasistenciaService` lanza `RecursoNoEncontradoException` | 404 `SOCIO_NO_ENCONTRADO` |
| La misma `reservaId` llegó a la vez con otro `sub` | `InasistenciaService` atrapa el `DataIntegrityViolationException` | 200, como una repetición |
| Error inesperado (por ejemplo, la base caída) | Manejador global de commons | 500 `ERROR_INTERNO` |

Los dos errores propios de este endpoint, tal como respondieron en la prueba de punta a punta (sección 13):

```json
{
  "type": "https://club-astronomico.local/errores/no-encontrado",
  "title": "Recurso no encontrado",
  "status": 404,
  "detail": "No existe el socio 66666666-6666-6666-6666-666666666666",
  "instance": "/internal/socios/66666666-6666-6666-6666-666666666666/inasistencias",
  "codigo": "SOCIO_NO_ENCONTRADO"
}
```

```json
{
  "type": "https://club-astronomico.local/errores/validacion",
  "title": "Datos de entrada inválidos",
  "status": 400,
  "detail": "Hay datos inválidos en el pedido",
  "instance": "/internal/socios/22222222-2222-2222-2222-222222222222/inasistencias",
  "codigo": "VALIDACION",
  "errores": [ { "campo": "motivo", "mensaje": "El motivo es obligatorio" } ]
}
```

Los dos coinciden con los ejemplos `error-inasistencia-no-socio` y `error-inasistencia-cuerpo-invalido` del contrato, incluido el `detail`, que no es contrato.

## 12. Seguridad

- **Quién puede:** solo SERVICIO (A.3; plan 2.2). Ni el SOCIO sobre sí mismo, ni INSTRUCTOR, COMISION o VISITANTE.
- **Dos barreras:** el Gateway no enruta `/internal/**` (404, comprobado en la sección 13), y ms-socios exige el JWT con el rol SERVICIO (defensa en profundidad, dominio §9).
- **El token de servicio** trae solo SERVICIO (0007, punto 3; comprobado en la sección 13, fila 4).
- **El 403 no toca la base:** `@PreAuthorize` se evalúa antes de que empiece el método, así que un rol que no alcanza no bloquea al socio ni consulta nada.
- **El `log.warn` de una `reservaId` con otro `sub`** escribe dos `sub` y un número de reserva. Son identificadores técnicos: no aparecen el nombre ni el email del socio.

## 13. Pruebas

**150 tests, todos en verde.** Se corren con `cd ms-socios && ./mvnw test` (en PowerShell, `.\mvnw.cmd test`). Docker tiene que estar corriendo: `ArranqueTest`, `DatosDePruebaTest`, `SocioBloqueoTest` e `InasistenciasIntegracionTest` levantan PostgreSQL 17 con Testcontainers.

| Clase | Casos | Qué prueba |
|---|---|---|
| `InasistenciaInternoControllerTest` | 24 | `@WebMvcTest` con `SeguridadConfig` y el servicio simulado. Los 12 ejemplos con nombre del contrato en un test parametrizado: código, JSON entero en modo estricto, sin `Location`, y que el servicio recibe el `sub` de la ruta y el pedido convertido. Errores, comparando solo las partes que son contrato: 401 (también con un cuerpo inválido), 400 con `errores` (falta `motivo`; `reservaId` 0), 400 sin `errores` (motivo `OTRO`; fecha `ayer`), 400 antes del 403 con un token de solo VISITANTE, 403 para SOCIO, INSTRUCTOR, COMISION y VISITANTE con un cuerpo válido, y 404 |
| `InasistenciaServiceTest` | 20 | Con repositorios simulados que guardan en listas y el `Clock` fijo. Los 12 ejemplos por su nombre, comprobando la respuesta y lo que quedó guardado: si se creó una suspensión, con su desde y su hasta, y qué inasistencias consumió. Además: los dos motivos (parametrizado), el socio INACTIVO, la suspensión manual más larga que gana en la respuesta, el 404 sin tocar nada, el 404 antes de la `reservaId`, y la red de la restricción (200 con `nueva = false`, o el mismo error si no la encuentra). El `WARN` de la `reservaId` con otro `sub` se verifica con `OutputCaptureExtension` |
| `ElegibilidadServiceTest` | 17 | Sin cambios de comportamiento: solo el constructor, con una `VigenciaSuspensiones` real |
| `ElegibilidadInternoControllerTest` | 15 | Sin cambios (documento 04) |
| `ArranqueTest` | 12 | Los 10 del documento 04, más 2 nuevos: la restricción `uk_inasistencia_reserva` existe sobre `reserva_id`, y los parámetros de R4 se leen del `application.yml`. Además, dos tests que ya existían comprueban algo más: el de las tablas, que `inasistencia` está en `socios`; y el de Swagger, que muestra la ruta nueva |
| `DatosDePruebaTest` | 11 | Sin cambios (documento 04) |
| `InasistenciaTest` | 11 | La ventana: −90 días y +90 días cuentan, un nanosegundo afuera de cada borde no, −91 y +91 días no, el mismo instante y 4 horas después cuentan; una consumida no cuenta; `consumirPor` la marca; consumir dos veces lanza `IllegalStateException` |
| `SuspensionTest` | 11 | Los 6 del documento 04, más `porInasistencias`: en un cierre empieza en la fecha, en una cancelación tardía empieza ahora y está vigente al crearse, con la fecha igual a ahora empieza en la fecha, el fin es fecha + 30 × 24 h, y con duración 0 lo rechaza `FranjaHoraria` |
| `InasistenciasPropertiesTest` | 5 | `90` se lee como 90 × 24 h; no arranca si falta la ventana o el límite, ni si alguno vale 0, y la causa es la validación de esa clave |
| `ConversorConectadoTest` | 4 | Sin cambios (documento 03) |
| `PingControllerTest` | 4 | Sin cambios (documento 03) |
| `CupoPropertiesTest` | 3 | Sin cambios de comportamiento: usa `CausasDeArranque` |
| `SocioBloqueoTest` | 3 | Sin hilos. Mientras una transacción tiene al socio bloqueado, otra conexión JDBC prueba: `FOR UPDATE NOWAIT` falla con `55P03`, y un `SELECT` común responde (con `setQueryTimeout(2)`, si esperara el bloqueo fallaría). El tercero es de control: sin la transacción, el `NOWAIT` funciona |
| `SuspensionPropertiesTest` | 3 | `30` se lee como 30 × 24 h; no arranca si falta la clave ni si vale 0 |
| `InasistenciasIntegracionTest` | 3 | La aplicación entera contra PostgreSQL, sin `@Transactional`. **Criterio de aceptación:** tres `POST` dan 1, 2 y 3; la tercera crea la suspensión, y el `GET` de la elegibilidad la muestra. Ese `GET` va con un token de servicio (rol SERVICIO), como el que usa B en la reasignación (C.4). Con SQL: una suspensión con sus fechas, que consumió las tres. Repetir la reserva deja una fila. La restricción única de verdad: la reserva 42 con otro `sub` da 200 con los datos de `socio.pleno`, y `socio.inicial` queda sin inasistencias ni suspensiones |
| `SocioTest`, `TipoHabilitacionTest` | 2 y 2 | Sin cambios (documento 04) |

**Pruebas de mutación.** Se rompió el código a propósito, de a una mutación, se corrió solo el test indicado y se restauró. Después de cada una, `git diff` salió vacío. El controller todavía no estaba commiteado, así que ahí se comparó con una copia, con `git diff --no-index` y el sha256.

| Mutación | Test | Qué falla |
|---|---|---|
| `@PreAuthorize("hasRole('SERVICIO') and false")` | `InasistenciaInternoControllerTest` | 13 de 24: los 12 ejemplos (201 o 200 → 403) y el 404 (404 → 403) |
| `@PreAuthorize("true")` | `InasistenciaInternoControllerTest` | 4 de 24: el 403 de SOCIO y los de INSTRUCTOR, COMISION y VISITANTE (403 → 500, porque el servicio simulado devuelve `null`; en la aplicación real registraría y respondería 201) |
| Sin `@Valid` | `InasistenciaInternoControllerTest` | 3 de 24: falta `motivo` y `reservaId` 0 (400 → 500), y el 400 antes del 403 (400 → 403). Los 400 de motivo desconocido y fecha inválida siguen pasando, porque salen al leer el JSON |
| `@Transactional` en `InasistenciaService.registrar` | `InasistenciasIntegracionTest` | 1 de 3: la restricción única (200 → 500). En el log, primero `duplicate key value violates unique constraint "uk_inasistencia_reserva"` y después `org.hibernate.AssertionFailure` (HHH000099): la búsqueda del `catch` usó la transacción y la sesión inválidas (sección 4.3) |
| Sin `@Lock` en `SocioRepository.buscarParaActualizar` | `SocioBloqueoTest` | 1 de 3: el `FOR UPDATE NOWAIT` de la otra conexión ya no falla ("Expecting code to raise a throwable") |

**Notas sobre los tests:**
- **Las mutaciones se corren con `mvnw clean test`.** Sin `clean`, el compilador del IDE puede dejar en `target/` un `.class` propio, y aparece un "Unresolved compilation problem" que no es de Maven. Pasó en la primera corrida de la primera mutación, y se repitió con `clean`.
- **`doCallRealMethod()` no sirve con un repositorio de Spring Data.** El repositorio es un proxy de una interfaz, así que no hay "método real" que llamar: Mockito responde "Cannot call abstract real method". `InasistenciasIntegracionTest` usa la respuesta por defecto del `@MockitoSpyBean`, que delega en el repositorio verdadero.
- **`SocioBloqueoTest` levanta su propio contenedor** (unos 18 segundos más en la suite). No comparte contexto con `ArranqueTest`, porque no tiene `@AutoConfigureMockMvc`; se comprobó en el log, con dos `Container postgres:17 started`. Igual borra el socio que crea. `InasistenciasIntegracionTest` también tiene su contexto, por el `@TestBean Clock` y el espía.
- **El manejador de errores llega solo a los `@WebMvcTest`.** club-commons registra `ErroresAutoConfiguration` en dos archivos de `META-INF/spring/`: `AutoConfiguration.imports`, desde la 1.0.0, para la aplicación completa; y `AutoConfigureWebMvc.imports`, desde la 1.0.1 (decisión 0004), para los `@WebMvcTest`. Los dos están en el JAR 1.1.0 que usa ms-socios. Por eso `InasistenciaInternoControllerTest` no lo importa (0004, punto 3), y sus 400, 403 y 404 salen con el ProblemDetail de commons.

**Prueba de punta a punta** (02/11/2026, sobre `d03b6d4`): `./scripts/build-all.sh` (`BUILD SUCCESS` en los cinco proyectos), `docker compose down -v` y `docker compose up --build -d --wait`. Los seis contenedores quedaron *healthy*.

| # | Pedido | Resultado |
|---|---|---|
| 1 | Token de `club-servicio` (client credentials, `localhost:8180`) | 200; `iss` `http://localhost:8180/realms/club`, `realm_access.roles` `["SERVICIO"]` |
| 2 | Reservas 40 (`2026-10-01T02:00Z`) y 41 (`2026-10-20T02:00Z`) de `socio.pleno` | 201 `{1, false, null}` y 201 `{2, false, null}` |
| 3 | Reserva 42 (`2026-11-15T02:00Z`), con el reloj real en `2026-11-02T23:55Z` | 201 `{3, true, "2026-12-15T02:00:00Z"}` |
| 4 | Reserva 42 otra vez | 200, igual |
| 5 | Elegibilidad de `socio.pleno` | 200, `"suspendidoHasta":"2026-12-15T02:00:00Z"` |
| 6 | El `sub` del instructor, con la reserva 42 | 404 `SOCIO_NO_ENCONTRADO`, `application/problem+json` (sección 11). La reserva 42 ya existe: el socio se busca antes que la `reservaId` |
| 7 | Sin `motivo` | 400 `VALIDACION`, `errores: [{campo: "motivo"}]` (sección 11) |
| 8 | Sin token | 401 `NO_AUTENTICADO` |
| 9 | Por el Gateway, `http://localhost:8080/internal/socios/.../inasistencias`, con token | 404 (no enruta `/internal/**`). No es un ProblemDetail, como en los documentos 03 y 04. La reserva 44 de ese pedido no llegó a la base |
| 10 | Filas, con `psql -U postgres` | Las reservas 40, 41 y 42 con cuenta 1, 2 y 3, y las tres con `suspension_id` 2. La suspensión 2 va de `2026-11-02 23:55:30.019185+00` a `2026-12-15 02:00:00+00`; la 1 es la del `data.sql`. `\d inasistencia`: solo `suspension_id` admite `null`; `uk_inasistencia_reserva` es `UNIQUE (reserva_id)`; el `CHECK` del motivo; las dos claves foráneas |
| 11 | `docker compose restart ms-socios` y otra vez la fila 10 | Volvió a *healthy* sin errores ("Started SociosApplication in 19.095 seconds"). Todo igual: 3 inasistencias y 2 suspensiones. La secuencia de `suspension` quedó en `last_value` 2 (`is_called` true), mayor o igual que `max(id)` 2. La reserva 42 sigue respondiendo 200: la idempotencia sobrevive al reinicio |
| 12 | `docker compose down -v` | La prueba deja a `socio.pleno` suspendido en el volumen; bajarlo con `-v` lo borra, para no afectar la demo de nadie |

**La fecha futura de la reserva 42 es a propósito.** Con el reloj real del 2 de noviembre y una fecha del 15, la suspensión tenía que empezar ahora y no el 15. La fila 10 lo muestra: desde `2026-11-02 23:55:30`, `min(fecha, ahora)` (0012, punto 3). ms-observaciones no generaría esta inasistencia: un `NO_ASISTIO` es siempre de un turno que ya empezó, y una `CANCELACION_TARDIA` es de un turno que empieza en menos de 3 h.

Las filas 2 a 8 se probaron dentro del contenedor (`docker compose exec ms-socios curl ...`), porque el 8081 no está publicado. A diferencia del documento 04, la imagen tiene `curl`, así que no hizo falta el truco de `/dev/tcp`.

**No probado:**
- **Un token real de SOCIO, INSTRUCTOR o COMISION.** `club-web` solo acepta Authorization Code con PKCE (`directAccessGrantsEnabled: false`), así que no se puede pedir ese token desde una línea de comando. Los roles de persona están probados con `jwt()` en el `@WebMvcTest`.
- **El `SociosClient` real** registrando una inasistencia: todavía no existe.
- **Dos pedidos reales al mismo tiempo** (sección 17).
- **La base caída durante el pedido:** debería dar 500 `ERROR_INTERNO`. No hay test.

## 14. Configuración

- **Dependencias:** ninguna nueva. `@DurationMin` es de Hibernate Validator, que llega con `spring-boot-starter-validation`.
- **Parámetros nuevos** (`application.yml`, A.7):

  ```yaml
  socios:
    inasistencias:
      ventana-dias: 90
      limite: 3
    suspension:
      dias: 30
  ```

  `ventana-dias` y `dias` se leen como `Duration` de N × 24 h (`@DurationUnit(DAYS)`). Si falta una clave o vale 0, la aplicación no arranca.
- **Variables de entorno, puerto, perfiles y `data.sql`:** sin cambios.
- **Comandos:**

  ```bash
  ./scripts/build-all.sh                  # empaqueta ms-socios
  cd ms-socios && ./mvnw test             # 150 tests (necesita Docker)
  cd ms-socios && ./mvnw clean test       # para las pruebas de mutación (sección 13)
  docker compose up --build -d --wait
  docker compose down -v                  # después de probar inasistencias a mano: borra las suspensiones creadas
  ```

## 15. Integración con el resto

- **Ofrece:** `POST /internal/socios/{sub}/inasistencias`, como en `docs/contratos/socios.md` (A.3). La ruta, los campos, los enums, los códigos y las claves de A.7 son los del contrato.
- **Cambia el contrato:** suma dos ejemplos (`inasistencia-mas-del-limite` e `inasistencia-registro-tardio`), y la regla de R4 pasa a estar en la 0012 con la 0016. B y D son revisoras obligatorias del MR.
- **Para B y D (consumidoras):**
  - la respuesta es informativa: `registrarInasistencia` devuelve `void`, así que la 0016 no les cambia nada;
  - el `FakeSociosClient` no cambia; el real va a lanzar `SocioNoEncontradoException` ante un 404 (decisiones 0013 y 0014);
  - después de traer `develop`, corren `./scripts/build-all.sh` y `docker compose up --build`.
- **Consume:**
  - club-commons 1.1.0: `RecursoNoEncontradoException`, el manejador de errores y `FranjaHoraria` (B), y `RespuestasSeguridad`, `RolesRealmConverter` y `Roles` (A);
  - el `Clock` y la `SeguridadConfig` del documento 03; `Socio` y `Suspension` del documento 04.
- **Queda resuelto del documento 04:** el cálculo de la suspensión vigente ya no es privado de `ElegibilidadService`: está en `VigenciaSuspensiones`.
- **No le corresponde:** los endpoints públicos de A.5, el `SociosClient` real (otra tarea de A), el cierre de B y la cancelación tardía de D.

## 16. Relación con el enunciado

Se cita la tabla "Requisito de la cátedra" del dominio v4, §12:

- **"Al menos 2 microservicios con responsabilidades coherentes, no CRUD sueltos":** ms-socios aplica una regla con estado (R4): cuenta faltas en una ventana, crea suspensiones y no vuelve a contar las que ya sancionó.
- **"Colaboración real entre servicios":** ms-observaciones informa las faltas y ms-socios decide la sanción. La suspensión se ve en la elegibilidad, que usa el proceso A.
- **"Keycloak, OIDC, JWT, Spring Security y roles":** el endpoint exige el rol SERVICIO, con pruebas de mutación (sección 13).
- **"Trusted zone justificada":** `/internal/**` no se enruta en el Gateway (404 en la sección 13), y ms-socios igual exige el JWT.
- **"Manejo de fallas"** (no es una fila de la tabla: la introducción del §12 lo nombra como complejidad propia del dominio, y lo detalla el §8): la idempotencia por `reservaId` hace seguro el reintento de ms-observaciones después de un 503, incluso si ms-socios ya había guardado la falta (sección 2).
- **"Persistencia relacional con estrategia explicada":** una restricción única para la idempotencia, un bloqueo de fila para la concurrencia y claves foráneas dentro del esquema (secciones 4.3 y 9).
- **"APIs REST con validación y errores coherentes":** 400, 401, 403 y 404 con ProblemDetail, en el orden del contrato y con su test.
- **"Documentación OpenAPI/Swagger":** el endpoint aparece en Swagger (`ArranqueTest`).
- **Criterio de aceptación de A en el plan 3:** "la tercera inasistencia crea la suspensión". Se cumple en `InasistenciasIntegracionTest` y en la prueba de punta a punta (sección 13, filas 2, 3 y 5).

## 17. Limitaciones y pendientes

1. **El código `SOCIO_NO_ENCONTRADO` está repetido** en `ElegibilidadService` y en `InasistenciaService`, cada uno con su constante. Se centraliza en el MR 3, cuando lo use un tercer lugar.
2. **El límite de la ventana simétrica** (0016, consecuencias): con un registro muy tardío, puede sumar faltas separadas por hasta 180 días, una 90 días antes y otra 90 días después de la nueva. Hace falta una `fecha` que ms-observaciones no genera, porque el cierre es como máximo 24 h después del fin del turno.
3. **No hay un test con hilos concurrentes.** La restricción única se prueba con `@MockitoSpyBean` y el bloqueo con `FOR UPDATE NOWAIT` en otra conexión. Que dos pedidos reales lleguen exactamente a la vez no está probado.
4. **Una suspensión creada por un registro tardío puede estar vencida al crearse,** y consume igual sus inasistencias, que sí llegaban al límite dentro de la ventana (0016, consecuencias).
5. **Pendiente del MR 3:** ver si el 201 lleva `Location` cuando existan los `GET` públicos de A.5.
6. **El `CHECK` del motivo.** Hibernate crea `inasistencia_motivo_check` con los valores de `MotivoInasistencia` (sección 13, fila 10). `ddl-auto: update` no lo actualiza: si se agrega un valor al enum, la base lo rechaza hasta que se cambie el `CHECK` a mano o se recree el volumen.
