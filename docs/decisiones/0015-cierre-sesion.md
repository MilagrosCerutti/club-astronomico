# 0015 · Cierre de sesión y cierre automático: lo que el plan no define

Propone: Milagros Cerutti (B) · Fecha: 02/11/2026 · Estado: propuesta (se acepta con el MR; los puntos 1, 3 y 5 los revisa D, y el punto 4 afecta a A)

## Contexto

El dominio v4 (proceso B, paso 6; proceso C, pasos 1 a 4; R15; §8; §9; tabla de estados de §11) y el plan v2 (A.5, A.6, A.7, C.3 y C.9) definen quién cierra una sesión, la ventana, que las llamadas remotas van antes de guardar y el cierre automático. Para implementarlos quedan sin definir:

- cómo se lee una reserva por id, si `ReservaConsultas` no tiene ese método y `ReservaRepository` no es una flecha del grafo del plan 1;
- dónde va el cierre manual, si `CierreService` (A.6) solo tiene `cerrarAutomaticamente`;
- qué perfil lleva el `CierreService` real y qué pasa con su fake;
- cómo arranca el servicio sin el perfil `fake`, si `SociosClient` todavía no tiene implementación real;
- el orden de los controles;
- cómo responder el 409 antes de las llamadas remotas sin tocar la entidad de D;
- en qué orden van las llamadas remotas y qué datos lleva cada una;
- qué límites tienen los campos del pedido, y cómo responder un 400 sobre un campo desde el servicio;
- qué responde el endpoint y si se avisa al socio;
- de dónde sale el parámetro de 24 h y qué pasa si una reserva falla en el cierre automático.

## Decisión

1. **`ReservaConsultas.buscarPorId(Long id)`, que devuelve `Optional<Reserva>`.** Es un agregado a A.6, que no cambia ninguna firma, y va en "Adiciones (decisión 0015)" de `docs/contratos/interfaces-observaciones.md`. Lo escribe B en la interfaz y en la implementación de D, con D como revisora. El criterio de la decisión 0014, punto 12 (una consulta que usa solo `ReservaService` va en `ReservaRepository`) no aplica: acá la consumidora es otro paquete, y por eso va en la interfaz.

2. **Dos clases en `cierre/`.** `CierreServiceImpl` implementa `CierreService` y hace solo el cierre automático. `CierreSesionService` hace el cierre manual y lo usa solo `CierreController`, del mismo paquete. Así la interfaz de A.6 no cambia, y el cierre automático no depende de `SociosClient` ni de `EquipamientoClient`, que no usa.

3. **`CierreServiceImpl` sin `@Profile`, y se borra `FakeCierreService`.** Es el criterio de la decisión 0008, punto 2: depende solo de `ReservaConsultas`, `ReservaComandos`, un parámetro y el `TransactionTemplate` de Spring, que existen con y sin el perfil `fake`, así que siempre hay exactamente un bean. Con `@Profile("!fake")` y sin fake, con ese perfil no habría ningún bean. Es una excepción acordada a la regla general del plan 2.5.
   - Cambia una línea de `ArranqueTest.sinPerfilFakeNoHayNingunFake` y las dos de `PerfilFakeTest` que nombran al fake, con D como revisora, igual que la decisión 0006, punto 8.

4. **`@Lazy` temporal en `SociosClient`, como la decisión 0013, punto 1.** Hoy esa interfaz solo tiene fake, y el compose y `ArranqueTest` corren sin ese perfil. Si `CierreSesionService` la pidiera por constructor de la forma normal, ms-observaciones no arrancaría. Con `@Lazy`, Spring inyecta un proxy y busca el bean recién en la primera llamada.
   - **Mientras tanto:** sin el perfil `fake`, un cierre con `asistio: false` responde **500 `ERROR_INTERNO`**, y no 503, hasta que A integre su `SociosClient`. Si la reserva cumple los controles, el error sale al llamar a `registrarInasistencia`, y no se guarda nada. Un cierre con `asistio: true` funciona, porque no llama a ms-socios.
   - **A quita este `@Lazy` y su `TODO` de `CierreSesionService`,** en el mismo MR en que integra `SociosClient` real, además del de `ReservaService` (decisión 0013, punto 1), con B como revisora de este cambio. Al quitarlo vuelve el fallo al arrancar si falta el bean, que `@Lazy` esconde.
   - El endpoint `POST /internal/socios/{sub}/inasistencias` de ms-socios tampoco existe todavía: está en `docs/contratos/socios.md`, y es de A. Hasta entonces, la inasistencia solo se prueba con mocks y con el fake.

5. **Orden de los controles.** El primero que falla define la respuesta:

   | # | Control | Si falla |
   |---|---|---|
   | 1 | Cuerpo del pedido (punto 8) | 400 `VALIDACION` |
   | 2 | Rol SOCIO o INSTRUCTOR | 403 `PROHIBIDO` |
   | 3 | La reserva existe | 404 `RESERVA_NO_ENCONTRADA` |
   | 4 | Sin INSTRUCTOR, el `sub` es el dueño | 403 `PROHIBIDO` |
   | 5 | `asistio: false` solo con INSTRUCTOR | 403 `PROHIBIDO` |
   | 6 | Si asistió, `horasUso` no supera la duración del turno | 400 `VALIDACION` sobre `horasUso` |
   | 7 | El estado permite cerrar | 409 `TRANSICION_INVALIDA` |
   | 8 | Ventana de C.3 | 422 `R15_FUERA_DE_PLAZO` |
   | 9 | Llamadas remotas (punto 7) | 503 `SERVICIO_NO_DISPONIBLE` |
   | 10 | Guardar | — |

   - **El cuerpo se controla antes que el rol.** El equipo había acordado el rol primero, pero Spring valida `@Valid` al armar los argumentos del controller, antes de invocar el método donde actúa `@PreAuthorize`. Es lo mismo que pasa en `ReservaController` (`ReservaControllerTest.elCuerpoInvalidoSeControlaAntesQueElRol`). Un COMISION con un cuerpo inválido recibe 400 y no 403; no ve ningún dato, porque todavía no se leyó la reserva. Sin token, sigue siendo 401 antes que todo, porque lo resuelve el filtro de seguridad.
   - **El 409 va antes que la ventana,** el mismo criterio de D al modificar y al cancelar (decisiones 0013, punto 3, y 0014, punto 1): una reserva FINALIZADA o CANCELADA dice cuál es el problema real, y no que está fuera de plazo.
   - **El tope de las horas va después de la propiedad** porque necesita leer la reserva: no se puede controlar junto con el resto del cuerpo, y así no le cuenta la duración de un turno a quien no es su dueño. Va antes del estado y de la ventana para seguir la regla general de que un 400 sale antes que un 409 o un 422.

6. **`reserva.finalizar(...)` en memoria, sin `@Transactional`.** `finalizar` pide primero el estado siguiente y lanza el 409 sin cambiar nada (decisión 0008). Si pasa, la reserva queda FINALIZADA solo en memoria: después se controla la ventana, se hacen las llamadas remotas y recién al final se guarda con `ReservaComandos.guardar`, que tiene su propia transacción. Con `open-in-view: false` y sin transacción abierta, el objeto no está administrado por JPA: si algo falla, se descarta, y en la base no cambió nada.
   - No se usa un método `verificar...` como los de la decisión 0014, punto 1: hacen falta allí porque esos métodos corren dentro de una transacción, y este no. Además, evita tocar la entidad de D.
   - Tampoco se retiene una conexión a la base durante las llamadas remotas, a diferencia de `ReservaService.cancelar`.

7. **Llamadas remotas.** Primero, según la asistencia: `registrarHoras(equipoId, reservaId, horasUso)` si asistió, o `registrarInasistencia(socioId, reservaId, inicio del turno, NO_ASISTIO)` si no (R4). Después, si el pedido trae `danio`: `reportarDanio(equipoId, reservaId, sub de quien cierra, descripcion)`.
   - **Un daño con `asistio: false` se acepta:** A.5 dice solo que `danio` es opcional, y un instructor puede encontrar el equipo dañado aunque el socio no haya venido.
   - **El token lo pone `TokenInterceptor`:** las tres son `POST`, así que usa siempre el de `club-servicio` (decisión 0006, punto 2). Lo cumple también el cliente de socios de A, si respeta ese interceptor.
   - **Los errores de los clientes no se traducen.** Un 503 queda 503, y un 404 de ms-equipamiento queda `EQUIPO_NO_ENCONTRADO`. En todos estos casos la reserva queda como estaba.
   - **El 404 de `registrarInasistencia` queda 404 `SOCIO_NO_ENCONTRADO`, y la reserva queda como estaba,** igual que en la cancelación (decisión 0014, punto 5). `CierreSesionService` deja pasar la `SocioNoEncontradoException` de `cliente/socios`, sin atraparla. La traducción a 422 `R1_SOCIO_NO_HABILITADO` (A.4; decisión 0013, punto 5) vale solo para `consultarElegibilidad`, al reservar y al modificar: acá impediría cerrar una sesión por una regla que controla quién puede reservar. Es un caso raro, porque los socios no se borran (A.5).

8. **Pedido.** `{ "asistio": true, "horasUso": 2.0, "danio": { "descripcion": "..." } }` (A.5):

   | Campo | Regla | Dónde se controla |
   |---|---|---|
   | `asistio` | Obligatorio. `Boolean`, para que un cuerpo sin el campo no se lea como `false` | `@NotNull` |
   | `horasUso` | Si `asistio` es `true`: obligatorio y mayor que 0. Si es `false`: se ignora, aunque venga inválido (A.5) | `@AssertTrue` en `CierrePedido`; en los `errores`, el `campo` es `horasUsoValidas`, igual que `instantesEnMinutoExacto` en `ReservaPedido` (decisión 0013, punto 4) |
   | `horasUso` | Si `asistio` es `true`: como máximo la duración del turno, inclusive | `CierreSesionService`, porque necesita la reserva; en los `errores`, el `campo` es `horasUso` |
   | `danio` | Opcional | — |
   | `danio.descripcion` | Si viene `danio`: obligatoria y de hasta 1000 caracteres | `@NotBlank` y `@Size`. Son los límites de ms-equipamiento (`docs/contratos/equipamiento.md`): sin el tope, ms-equipamiento respondería 400, que el cliente no traduce, y la persona recibiría 500 |

   El tope evita que un "25" escrito en lugar de "2.5" mande el equipo a mantenimiento. No está en el dominio ni en el plan: es una decisión del equipo.

   **El 400 del tope, sin tocar commons.** Commons no tiene una excepción de servicio que lleve `errores`, y una nueva obligaría a publicar otra versión para los tres servicios. `CierreSesionService` lanza `HorasUsoInvalidasException` (del paquete `cierre/`), y un `@ExceptionHandler` de `CierreController` la responde con `Problemas.validacion`, el mismo formato de todos los 400.

9. **Respuesta y aviso.** `POST /api/reservas/{id}/cierre` responde 200 con `ReservaDTO`, como la cancelación (decisión 0014, punto 2). El cierre no genera aviso al socio: el proceso C, paso 1, no lo pide. Como en la decisión 0014, punto 6, la reserva conserva su `ultimoAviso` anterior.

10. **Ventana y parámetro.** Se puede cerrar con `inicio <= ahora <= fin + reservas.cierre-automatico-horas`, inclusiva en los dos extremos (C.3 y C.9), con el `Clock`. El cierre automático toma `fin < ahora - reservas.cierre-automatico-horas`, estricto (decisión 0008, punto 4), así que no hay ningún instante en que se pueda cerrar a mano y a la vez se cierre solo.
    - El valor lo lee `CierreProperties`, un `record` de `cierre/` con `@ConfigurationProperties("reservas")` y solo esa clave (A.7; decisión 0005, punto 8). No se suma a `ReservasProperties` porque es de D, y no es una flecha del grafo. Las dos clases pueden convivir sobre el mismo prefijo.

11. **Cierre automático.** `cerrarAutomaticamente(ahora)` usa el `ahora` que recibe (A.6): no lee el `Clock`. Por cada reserva de `pendientesDeCierre(ahora - 24 h)` abre una transacción, la **relee** con `buscarPorId`, llama a `finalizarAutomaticamente()` y a `guardar`, sin horas, inasistencia ni aviso (proceso B, paso 6).
    - **La relectura achica la ventana en que el automático pisa un cierre manual.** La lista se arma al principio de la vuelta, y una reserva puede cambiar antes de que le toque.
    - **Quien verifica el estado es el State.** Sobre la reserva releída, `finalizarAutomaticamente()` lanza el 409 sin cambiar nada si ya no está CONFIRMADA o CONDICIONAL. Comparar `getEstado()` acá repetiría la regla. Ese 409 no es un error: se registra un INFO y la reserva queda como está.
    - **Una transacción por reserva, con `TransactionTemplate`.** Un `@Transactional` en un método de la misma clase no pasaría por el proxy de Spring, y no abriría ninguna transacción. Si otro error hace fallar una reserva, se deshace solo esa, se registra un WARN y se sigue con las demás; la que falló vuelve a aparecer en la vuelta siguiente.
    - **La reevaluación de D no tiene que llamarlo dentro de una transacción propia.** `TransactionTemplate` se sumaría a ella: un fallo la marcaría para deshacerla entera, y la relectura devolvería el objeto que JPA ya tiene en memoria, sin leer la base.

12. **Varios roles.** Quien tiene SOCIO e INSTRUCTOR cierra como instructor: A.5 permite a INSTRUCTOR cerrar cualquier reserva. Es distinto de la cancelación, que es solo del dueño (decisión 0014, punto 4). `CierreController` calcula `esInstructor` con las constantes de `Roles` y se lo pasa al servicio, que así no depende de Spring Security (decisión 0014, punto 10).

13. **El cierre no llama a la reasignación.** Un daño o las horas que mandan un equipo fuera de servicio llegan a la reasignación por el evento de ms-equipamiento (proceso C, pasos 5 y 6). `ReasignacionService` corre solo desde el aviso de eventos de ms-equipamiento y desde la reevaluación, siempre con el token de servicio:
    - **En el aviso de eventos,** el token del pedido ya es el de servicio: `TokenInterceptor` reenvía ese mismo JWT en los `GET`.
    - **En la reevaluación,** no hay persona autenticada, y `TokenInterceptor` pide el de `club-servicio`.
    - **Dentro del pedido de una persona, fallaría.** `TokenInterceptor` reenvía el JWT de quien hizo el pedido en todo `GET`, y `consultarElegibilidad` es un `GET`. ms-socios acepta SERVICIO, INSTRUCTOR y COMISION, y a SOCIO solo con su propio `sub` (`docs/contratos/socios.md`). Un socio que cierra su sesión haría que la elegibilidad de las reservas futuras de otros socios del equipo diera **403**, y por eso la reasignación no se puede llamar desde el cierre, aunque con el token de un instructor esa consulta pasaría.

## Alternativas

- **Inyectar `ReservaRepository` en el cierre** (punto 1): no es una flecha del grafo (CLAUDE.md, regla 4).
- **Agregar `cerrar(...)` a `CierreService`** (punto 2): cambia una interfaz de A.6 que consume D.
- **Una sola clase con los dos cierres** (punto 2): el cierre automático dependería de clientes que no usa, y heredaría el `@Lazy`.
- **Mantener `FakeCierreService`** (punto 3): D no podría probar el cierre automático real desde la reevaluación con el perfil `fake`.
- **Esperar a que A integre `SociosClient`** (punto 4): frena el cierre manual sin una fecha cierta.
- **`@Profile("fake")` en `CierreSesionService` y su controller** (punto 4): el endpoint no existiría en el compose ni en Swagger.
- **Controlar el rol antes que el cuerpo** (punto 5): haría falta sacar el `@Valid` y validar a mano dentro del método, o declarar el rol en `SeguridadConfig`, que es de D. Un JSON mal formado seguiría dando 400 antes que el rol, y este endpoint quedaría distinto de los demás de `/api/reservas`.
- **La ventana antes que el estado** (punto 5): una reserva FINALIZADA diría que está fuera de plazo.
- **Llamar primero a los otros servicios y validar el estado después** (punto 6): el cierre de una reserva CANCELADA sumaría horas a un equipo.
- **`@Transactional` en todo el cierre** (punto 6): dejaría una conexión tomada mientras se espera a otro servicio.
- **`Reserva.verificarFinalizable()`** (punto 6): agrega un método a la entidad de D sin necesidad.
- **`@Positive` en `horasUso`** (punto 8): rechazaría un valor inválido con `asistio: false`, y A.5 dice que ahí se ignora.
- **Una `ValidacionException` en commons** (punto 8): nueva versión del JAR para una sola consumidora.
- **Una transacción para todo el cierre automático** (punto 11): una reserva que falla impediría cerrar a las demás.
- **Comparar `getEstado()` antes de finalizar** (punto 11): repite en el servicio una regla que ya está en el State, y es la misma alternativa que descartan las decisiones 0013 y 0014.
- **Un bean aparte con `@Transactional` por reserva** (punto 11): funciona, pero agrega una clase solo para que el proxy actúe.
- **Llamar a la reasignación desde el cierre** (punto 13): evitaría esperar el evento, pero la elegibilidad saldría con el token de la persona, y ms-observaciones no se enteraría de los equipos que ms-equipamiento saca de servicio por otros caminos.

## Consecuencias

- **A:** quita el `@Lazy` y el `TODO` de `CierreSesionService` cuando integra `SociosClient`, y en ese mismo MR borra el test `CierreSinSociosClientTest.conAsistioFalseEs500HastaQueAIntegreSociosClientYNoGuardaNada`, que va a dejar de pasar a propósito (punto 4). Hasta entonces, sin el perfil `fake`, un cierre con `asistio: false` da 500.
- **D:** revisa `buscarPorId`, las líneas de `ArranqueTest` y `PerfilFakeTest`, y las adiciones al contrato. Llama a `cerrarAutomaticamente` desde la reevaluación sin una transacción propia (punto 11).
- **Reintentos con datos distintos.** Las llamadas son idempotentes por `reservaId`: la primera que llegó es la que vale. Si un cierre registra las horas, falla al reportar el daño y se reintenta con otros valores, ms-equipamiento conserva las primeras horas y la reserva guarda las segundas. Si se reintenta con `asistio: false`, quedan las horas y además la inasistencia.
- **Carrera entre el cierre automático y el manual: reducida, no eliminada.** Con la relectura (punto 11), el automático ya no pisa un cierre manual que se guardó antes de releer. Quedan dos casos, porque no hay bloqueo ni `@Version` en `Reserva`:
  - Un cierre manual se guarda entre la relectura y la confirmación de la transacción del automático: se pierden `asistio` y `horasUso`, aunque las horas ya se hayan mandado a ms-equipamiento. Esa ventana ahora es la de una sola reserva.
  - Un cierre manual que leyó la reserva y tarda en las llamadas remotas se guarda después del automático: gana el manual, con sus datos, y `cierreAutomatico` vuelve a `false`. No se pierde información.
  - Lo mismo vale si dos personas cierran la misma reserva a la vez, o si coincide con la reevaluación: gana el último guardado (limitación ya señalada por D).
- **Recomendación a D: `@Version` en `Reserva`.** Es la solución completa: el segundo guardado falla en lugar de pisar al primero, en todos los casos de arriba y en los de D. Es lo que ya hace `Equipo` en ms-equipamiento (decisión 0003, punto 7). No se hace en esta tarea porque `Reserva` es de D, y porque hay que decidir qué responde cada llamadora cuando el guardado falla por versión; en ms-observaciones todavía no hay un manejador para ese error, que hoy daría 500.
- **`docs/plan-v2.md` no se edita:** estas adiciones completan A.5 y A.6 sin cambiar ningún nombre ni firma.
- En el grafo del plan 1 no hay flechas nuevas: el cierre usa `ReservaConsultas`, `ReservaComandos`, `EquipamientoClient` y `SociosClient`, que ya están.
