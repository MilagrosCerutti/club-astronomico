# 0013 · Proceso A: lo que el plan no define

Propone: Valentina Bolaño (D) · Fecha: 01/11/2026 · Estado: aceptada por A (puntos 1 y 5) y C (punto 2); B la revisa en el MR

## Contexto

El dominio v4 (proceso A, R13, R15 y R17) y el plan v2 (A.4, A.5, A.6, C.1 y C.2) definen los controles, los códigos y los resultados de crear y modificar una reserva. Para implementarlos quedan sin definir, o definidos de dos maneras:

- cómo arranca `ReservaService` sin el perfil `fake`, si `SociosClient` y `NocheConsultas` todavía no tienen implementación real;
- de dónde sale la categoría del objeto que R5 necesita, si el grafo del plan 1 no tiene una flecha de reservas al catálogo, y en qué lugar de C.2 van los 404 de objeto y de sitio;
- cómo responder el 409 de modificar antes de las llamadas remotas, si el State se consulta recién al llamar a `modificar`;
- qué pasa con un `inicio` o un `fin` con segundos, que `HorizonsAdapter` rechaza;
- quién traduce el 404 de ms-socios a R1 (pregunta abierta de la decisión 0005, punto 6, y de `docs/contratos/socios.md`);
- qué código corresponde a cada inicio al modificar: C.1 da dos códigos sin asignarlos;
- cómo se cuenta en R2 un turno que cruza de una semana a la otra;
- qué pasa con el sitio si un `PUT` no trae `sitioId`;
- en qué orden se guarda y se avisa, si el log tiene que decir el id de una reserva nueva.

## Decisión

1. **`@Lazy` temporal en `SociosClient` y `NocheConsultas`.** Hoy esas dos interfaces solo tienen fake (`@Profile("fake")`), y el compose y `ArranqueTest` corren sin ese perfil. Si `ReservaService` las pidiera por constructor de la forma normal, ms-observaciones no arrancaría, para ninguna de las cuatro. Con `@Lazy` en esos dos parámetros, Spring inyecta un proxy y busca el bean recién en la primera llamada.
   - **Mientras tanto:** sin el perfil `fake`, un `POST` o un `PUT` que llegue a esas llamadas responde 500 `ERROR_INTERNO`. Es un error de integración pendiente, no de negocio: en esa situación no se guarda nada.
   - **Lo quita A, en el MR en que integra cada implementación real, con D como revisora.** `ReservaService` es de D: esto es una excepción acordada a la regla de dueñas (reglas del equipo, regla 3), acotada a esos `@Lazy` y su `TODO`. Acordado con A: integra las dos interfaces en MR separados y quita cada `@Lazy` en el suyo. Al quitarlos vuelve el fallo al arrancar si falta un bean, que `@Lazy` esconde.
   - **A adelanta `NocheConsultas` real para antes del Hito 1** (`equipoComprometido` e `instructorComprometido`), en un MR separado del de `SociosClient`. Acordado con A. El plan pone `SociosClient` en el Hito 1 (5.2, F3) y deja las noches para después (5.4, `H1 --> A5`): con solo `SociosClient`, sin el perfil `fake`, R17 seguiría dando 500 y el recorrido E2E del proceso A (plan 8.2, etapa 5) no pasaría. El resto del proceso D sigue llegando después.

2. **Flecha nueva en el grafo: `R --> CAT`.** R5 compara la aptitud del equipo con la categoría del objeto, y `ContextoEvaluacion` no la expone. `ReservaService` usa `CatalogoService.buscarObjeto` y `buscarSitio`:
   - `CatalogoService` depende solo de sus repositorios, así que no arma ningún ciclo (plan 1), y `CI --> CAT` ya existe por el mismo motivo;
   - el comentario de esos métodos ya prevé que los use reservas, y así los 404 `OBJETO_NO_ENCONTRADO` y `SITIO_NO_ENCONTRADO` (A.4) están escritos en un solo lugar.

   **Agrega un control a C.2.** El orden completo al crear es: R13, R17, objeto 404, sitio 404, ms-equipamiento (existe, operativo, no accesorio y apto), ms-socios (R1, R3 y R2), cielo y clima. Objeto y sitio van después de R17, que también consulta solo la base, y antes de la primera llamada remota, para no hacerla en vano. El evaluador real conserva sus propios 404 como defensa.

3. **`Reserva.verificarModificable()` y el orden al modificar.** C.1 pide que las llamadas remotas vayan antes de modificar la entidad, y que el estado inválido dé 409 desde el State. `verificarModificable()` pregunta lo mismo que `modificar` (`estadoActual().modificar()`), sin cambiar ningún dato. Es un agregado a los métodos de A.6, que no se cambian: va en "Adiciones" de `docs/contratos/interfaces-observaciones.md`.

   El orden al modificar es: 404 `RESERVA_NO_ENCONTRADA`, 403 `PROHIBIDO`, 409 `TRANSICION_INVALIDA`, R15 sobre el inicio actual, R13 sobre el turno nuevo y, después, igual que al crear desde R17. El 409 va antes que R15 para que una reserva FINALIZADA o CANCELADA diga cuál es el problema real, y no que está fuera de plazo.

4. **`inicio` y `fin` en minuto exacto, o 400 `VALIDACION`.** `HorizonsAdapter` lanza `IllegalArgumentException` si un instante tiene segundos, y el evaluador no la captura. R13 solo mira la duración, así que un `inicio` `02:00:30Z` pasaría todos los controles y terminaría en 500. `ReservaPedido` lo rechaza con un `@AssertTrue`, como hace `ObjetoPedido`. Es una regla técnica de entrada, no una regla de negocio nueva: por eso es 400 y no 422.

5. **El 404 de ms-socios lo traduce `ReservaService` a 422 `R1_SOCIO_NO_HABILITADO`** (A.4), con un `catch` solo alrededor de `consultarElegibilidad`. A.4 ata esa traducción al `sub` de un token con rol SOCIO, y `SociosClient` también lo usa B en la reasignación, con el token de servicio, donde un 404 no significa lo mismo. Cierra la pregunta de la decisión 0005, punto 6.
   - **Qué lanza el cliente.** Ante un 404, el `SociosClient` real lanza `SocioNoEncontradoException` (paquete `cliente/socios`, de A), sin reintentar, con `codigo` `SOCIO_NO_ENCONTRADO` (A.4). Si ms-socios no responde, sigue siendo `ServicioNoDisponibleException` (503).
   - **Acordado con A: hereda de `RecursoNoEncontradoException`.** Es la clase que atrapa `ReservaService`, que así no cambia, y que también lanza el fake. Si heredara directamente de `ClubException`, el socio recibiría 404 en lugar de 422; si heredara de `RuntimeException`, 500.
   - **Acordado con A: la lanza `SociosClientImpl`, afuera de `SociosHttp`,** que es el bean con `@Retry` y `@CircuitBreaker`, como `EquipamientoClientImpl` y `EquipamientoHttp` (decisión 0006, punto 6). `clientes.yml` ignora `HttpClientErrorException`, no esta excepción: lanzada adentro, se reintentaría 4 veces y contaría para abrir el circuito.

6. **Códigos al modificar.** Si el inicio actual está a menos de 2 h: 422 `R15_FUERA_DE_PLAZO`, haya empezado o no. Si el inicio nuevo está a menos de 2 h: 422 `R13_ANTICIPACION`. A.4 describe `R15_FUERA_DE_PLAZO` como "reserva empezada"; acá cubre también las últimas 2 h antes del inicio, porque es la misma situación para el socio: ya no puede modificar esa reserva.

7. **R2 cuenta por `inicio`.** Una reserva cuenta en la semana que contiene su inicio, también si termina en la semana siguiente. Es la misma regla que R2 da para el turno nuevo ("se toma la que contiene el inicio del turno").

8. **Sin `sitioId` en un `PUT`, se usa el sitio por defecto** y no se conserva el anterior. A.5 usa el mismo pedido para `POST` y `PUT`, con la misma regla.

9. **Primero se guarda y después se avisa. Esto ajusta la decisión 0005** (sección "Consecuencias", punto de D), que decía que D guarda después de avisar. Con una reserva nueva, `save` le asigna el id; `avisarSocio` escribe ese id en el log (plan 8.4) y registra el aviso en la entidad, que ya está administrada por JPA, así que se guarda al confirmar la transacción. Si algo falla, el rollback deshace los dos: se mantiene lo que la 0005 buscaba.
   - **Precisado por la decisión 0020, punto 4:** la transacción en la que se guarda y se avisa ahora es corta, con `TransactionTemplate`, y empieza después de las llamadas remotas. `modificar` también avisa ahí, después del `save`.

## Alternativas

- **`@Profile("fake")` en `ReservaService` y en su controller** (punto 1): los endpoints no existirían en el compose ni en Swagger, y habría que cambiar código en el Hito 1.
- **Esperar a que A integre sus piezas** (punto 1): bloquea el proceso A, que el plan 5 pide programar contra fakes.
- **Un fake de `NocheConsultas` activo también sin el perfil** (punto 1): respondería `false` y R17 pasaría sin controlar las noches, sin ningún aviso.
- **Inyectar `ObjetoCelesteRepository` y `SitioObservacionRepository`** (punto 2): repite los dos 404, y sigue haciendo falta la misma flecha.
- **Agregar la categoría a `Equipo` o a `ContextoEvaluacion`** (punto 2): cambia contratos de A.6 para un dato que el catálogo ya tiene.
- **Buscar el objeto recién al controlar la aptitud** (punto 2): haría una llamada a ms-equipamiento en vano si el objeto no existe.
- **Comparar `getEstado()` en el servicio** (punto 3): repite en el servicio una regla que ya está en el State.
- **Llamar a `modificar` primero y confiar en el rollback** (punto 3): el objeto queda cambiado durante las llamadas remotas, y las consultas de R17 y R2 harían un flush de datos sin validar.
- **Redondear los segundos** (punto 4): el socio recibiría un turno distinto del que pidió, sin enterarse.
- **Que C trate esa excepción como CIELO_SIN_VERIFICAR** (punto 4): la reserva quedaría CONDICIONAL con un cielo que nunca se podría verificar.
- **Que D quite los `@Lazy` en el Hito 1** (punto 1): A es quien sabe cuándo cada implementación queda integrada, y así el cambio llega en el mismo MR que la hace posible.
- **Traducir el 404 a R1 en `SociosClient`** (punto 5): el cliente no sabe quién lo llama.
- **Agregar `SocioNoEncontradoException` a los `ignore-exceptions` de `clientes.yml`** (punto 5): el archivo es de B y traducirla afuera del bean no lo necesita.
- **Conservar el sitio anterior en un `PUT`** (punto 8): `POST` y `PUT` tendrían reglas distintas para el mismo campo.
- **Avisar antes de guardar** (punto 9): el log diría `reserva null` en cada reserva nueva.

## Consecuencias

- **A** (acordado): escribe `SocioNoEncontradoException` como dice el punto 5 y actualiza `docs/contratos/socios.md`, que todavía deja abierto quién traduce el 404. Hace dos MR separados, uno para `SociosClient` y otro para `NocheConsultas`, este último antes del Hito 1 (punto 1). En cada uno, con D como revisora, quita su `@Lazy` y cambia la línea de `ArranqueTest.sinPerfilFakeNoHayNingunFake` que exige que no exista.
- **C:** aceptó la flecha del punto 2 y que `ReservaService` use `buscarObjeto` y `buscarSitio`; cambiar esas firmas pasa a afectar a D. No tiene que cambiar código por esta decisión.
- **B:** revisa la decisión en el MR. En la reasignación recibe `SocioNoEncontradoException`, que sigue siendo una `RecursoNoEncontradoException` (punto 5).
- **D:** revisa los MR de A que quitan los `@Lazy` y su `TODO` (punto 1). Documenta la limitación en la sección 17 del documento 03.
- En el grafo del plan 1, `ReservaService` (R) apunta a F, SO, EQ, NC, AV y ahora CAT. Sigue sin depender de `NochePublicaService` ni de ningún servicio que a su vez dependa de él.
