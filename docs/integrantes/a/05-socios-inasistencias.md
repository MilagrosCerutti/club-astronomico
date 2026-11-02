# 05 · Inasistencias y suspensión automática (R4)
Autora: Trinidad Sivoff (A) · MR: pendiente · Estado: en diseño · Decisiones que usa: 0002, 0004, 0011, 0012 y 0016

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
- **Proceso C, cierre de sesión (dominio §6; decisión 0015, de B, en curso):** cuando el instructor indica que el socio no asistió, B registra la inasistencia con motivo `NO_ASISTIO`, con el token de servicio (plan 2.2).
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
| Por qué el método público no es `@Transactional` | `@Transactional` en el servicio | Cuando la restricción salta, PostgreSQL deja inválida esa transacción: cualquier consulta posterior falla. Si el método público fuera `@Transactional`, la búsqueda del `catch` se uniría a esa transacción rota. Por eso el método no lo es, y cada intento abre la suya con el `TransactionTemplate`. Tampoco sirve un método `@Transactional` aparte en la misma clase: `@Transactional` funciona con el proxy de Spring, que no intercepta las llamadas dentro del mismo bean. `TransactionTemplate` es programático: abre y confirma la transacción desde el código, sin proxy, así que funciona igual. Por el mismo motivo del proxy (decisión 0006, punto 6) `EquipamientoHttp` y `EquipamientoClientImpl` son dos beans, y lo van a ser `SociosHttp` y `SociosClientImpl` (decisión 0013, punto 5) |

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
