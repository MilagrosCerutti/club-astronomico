# 03 · Proceso A: crear y modificar reservas
Autora: Valentina Bolaño (D) · MR: !19 · Estado: implementado y probado contra fakes (sin integrar: faltan las implementaciones reales de A; decisión 0013 aceptada por A y C, B la revisa en el MR) · Decisiones: `docs/decisiones/0013-proceso-a-reservas.md` · Contrato: `docs/contratos/interfaces-observaciones.md`

> **Actualizado por la decisión 0020 (documento 06):** `crear` y `modificar` ya no tienen `@Transactional`; los controles y las llamadas remotas corren sin transacción, y la reserva se guarda y se avisa al final, en una transacción corta. Lo que sigue describe la versión original de esta tarea.

## 1. Objetivo funcional

Hoy los turnos del club se pierden porque el cielo se nubló, el objeto no estaba visible o el equipo estaba en reparación. Esta tarea hace que un socio pueda pedir un turno y que el sistema, antes de aceptarlo, verifique tres cosas: que el socio pueda reservar, que el equipo sirva y que el cielo lo permita.

- **Crear:** el socio elige equipo, objeto y horario. La respuesta es una de tres: la reserva queda **confirmada**; queda **condicional**, porque falta un dato que se va a verificar después (por ejemplo, el turno está demasiado lejos para tener pronóstico); o se **rechaza**, con la regla que no se cumple.
- **Modificar:** el socio cambia su propia reserva, siempre que falten al menos 2 h para el turno. Se vuelve a controlar todo con los datos nuevos. Si algo no pasa, conserva la reserva que tenía: nunca la pierde por intentar cambiarla.
- **Si ms-socios o ms-equipamiento no responden,** no se crea ni se cambia nada, y el socio recibe un error claro: no se puede asumir que está habilitado ni que el equipo funciona.

Consultar y cancelar reservas son la tarea 4, y la reevaluación horaria, la tarea 5.

## 2. Relación con el dominio

- **Dominio §6, proceso A, pasos 1 a 7:** es exactamente lo que implementa esta tarea, incluido el párrafo final sobre modificar.
- **Reglas:**
  - **R1:** socio activo, con la cuota al día y sin suspensión. Lo deduce ms-observaciones de la elegibilidad (A.3).
  - **R2:** cupo semanal de reservas activas. ms-socios informa el cupo y ms-observaciones cuenta. La semana va de lunes a domingo en hora argentina (plan 2.1).
  - **R3:** el socio tiene la habilitación que pide el equipo.
  - **R5:** equipo operativo y apto para la categoría del objeto. Un ACCESORIO no se reserva solo (dominio §4).
  - **R8 a R11 y R12:** las evalúa `EvaluadorFactibilidad` (C). Esta tarea solo aplica el veredicto, con la tabla de A.6.
  - **R13:** anticipación y duración; al modificar, el inicio actual y el nuevo a 2 h o más.
  - **R15:** un socio solo modifica sus propias reservas, antes de que empiecen. Acá solo la parte de modificar; cancelar es la tarea 4.
  - **R17:** un equipo no puede tener dos reservas activas en la misma franja, ni una reserva y una noche pública programada. Al modificar, ni R2 ni R17 cuentan a la reserva misma.
- **Dominio §8:** ms-socios o ms-equipamiento caídos dan 503 y no se guarda nada. Horizons u Open-Meteo caídos dejan la reserva CONDICIONAL con su advertencia.
- **Dominio §9:** rol SOCIO y autorización por propiedad (403 si la reserva es ajena).
- **Dominio §11:** las transiciones de la tabla de estados "(creación)" y "CONFIRMADA o CONDICIONAL → CONFIRMADA o CONDICIONAL", con los métodos de `Reserva` de la tarea 2.
- **Plan:** C.1 (modificar), C.2 (orden de los controles), A.4 (códigos), A.5 (endpoints y `ReservaDTO`), A.6 (interfaces y tabla de veredictos), A.7 (parámetros), 2.1 (`Clock`, franja semiabierta, semana de R2, errores).

## 3. Responsabilidad arquitectónica

El plan 2.6 y 3 me asignan el paquete `reserva/` y la fila "`reserva` (proceso A, R15)". El proceso A es de ms-observaciones porque es el que inicia la colaboración: ninguno de los otros servicios conoce reservas (ms-socios solo informa el cupo, y ms-equipamiento no sabe de franjas horarias). Cada dato se le pide a su dueño.

`ReservaService` es el que orquesta y no decide lo que no le toca: R5 lo calcula con los datos de ms-equipamiento y del catálogo, R1 y R3 con los de ms-socios, cielo y clima los decide el evaluador, y los cambios de estado los decide el State.

Depende solo de lo que figura como flecha en el grafo del plan 1 (`EvaluadorFactibilidad`, `SociosClient`, `EquipamientoClient`, `NocheConsultas`, `AvisoService`, y lo mío), más la flecha al catálogo de la decisión 0013, punto 2, que C aceptó. Programa contra las interfaces, no contra los fakes: cuando A, B y C enchufen las reales, lo único que cambia acá es quitar los `@Lazy`, y lo hace A en su MR, con D como revisora (sección 4.2).

**Qué no le corresponde a esta tarea:**
- Consultar reservas y cancelar (R15): tarea 4. La reevaluación: tarea 5.
- Las implementaciones de `SociosClient` y `NocheConsultas` (A), de `EquipamientoClient` (B) y del evaluador y el catálogo (C). No se toca ninguno de esos paquetes.
- `factibilidad.yml`, `clientes.yml` y `noches.yml`: cada una edita el suyo.
- Aplicar en `SeguridadConfig` el fragmento de commons 1.1.0 (decisión 0011). Es un pendiente mío, pero no es del proceso A: va en otro MR. Hasta entonces, el 401 de ms-observaciones sale sin ProblemDetail.

## 4. Decisiones de diseño

Las que no están en el dominio ni en el plan están en la decisión 0013, aceptada por A (puntos 1 y 5) y C (punto 2); B la revisa en el MR.

### 4.1 Orden de los controles

El primer control que falla define el error (C.2).

| # | Al crear | Respuesta si falla |
|---|---|---|
| 1 | R13: anticipación y después duración | 422 `R13_ANTICIPACION`, `R13_DURACION` |
| 2 | R17: otra reserva activa; después, noche programada | 409 `SOLAPAMIENTO` |
| 3 | Objeto y sitio existen (decisión 0013, punto 2) | 404 `OBJETO_NO_ENCONTRADO`, `SITIO_NO_ENCONTRADO` |
| 4 | Equipo existe, está operativo, no es ACCESORIO y es apto | 404 `EQUIPO_NO_ENCONTRADO`; 422 `R5_EQUIPO_NO_OPERATIVO`, `R5_EQUIPO_NO_APTO` |
| 5 | R1, R3 y R2 | 422 `R1_SOCIO_NO_HABILITADO`, `R3_SIN_HABILITACION`, `R2_CUPO_AGOTADO` |
| 6 | Cielo y clima | 422 con la `regla` y el `codigo` del evaluador |

Una caída de ms-equipamiento o de ms-socios da 503 `SERVICIO_NO_DISPONIBLE`. Hasta acá no se guardó nada.

**Al modificar**, antes de eso (decisión 0013, punto 3): 404 `RESERVA_NO_ENCONTRADA`, 403 `PROHIBIDO`, 409 `TRANSICION_INVALIDA` y 422 `R15_FUERA_DE_PLAZO` si el inicio actual está a menos de 2 h. Después sigue desde el paso 1 con los datos nuevos, excluyendo la propia reserva en R17 y R2.

### 4.2 Dependencias

| Decisión | Alternativas | Elegida y por qué |
|---|---|---|
| Arranque sin el perfil `fake` | a) `@Profile("fake")` en el service; b) esperar a A; c) un fake siempre activo | **`@Lazy` temporal en `SociosClient` y `NocheConsultas`, con un `TODO`. Lo quita A en el MR en que integra cada implementación real, con D como revisora.** Hoy solo tienen fake, y el compose y `ArranqueTest` corren sin ese perfil: con una dependencia normal, ms-observaciones no arrancaría para ninguna de las cuatro. a) sacaría los endpoints del compose y de Swagger, y obligaría a cambiar código; c) dejaría pasar R17 sin controlar las noches. Costo: sin el perfil `fake`, un pedido que llegue ahí da 500 hasta que esté la implementación real. Decisión 0013, punto 1 |
| Categoría del objeto para R5 | a) Los repositorios de C; b) agregarla a un contrato de A.6 | **`CatalogoService.buscarObjeto` y `buscarSitio`.** Dependen solo de repositorios, así que no arman ciclo, y C ya previó ese uso. a) repite los 404; b) cambia contratos por un dato que el catálogo ya tiene. **C aceptó la flecha.** Decisión 0013, punto 2 |
| Dónde van los 404 de objeto y sitio | Al controlar la aptitud | **Después de R17 y antes de ms-equipamiento,** para no hacer una llamada remota en vano |
| Leer reservas | Agregar el conteo a `ReservaConsultas` | R17 por `ReservaConsultas`, como pide reglas del equipo. El conteo de R2 por `ReservaRepository`, porque solo lo usa `ReservaService` y agregarlo a la interfaz cambiaría A.6 para nadie más |

### 4.3 R13 y parámetros

| Decisión | Alternativas | Elegida y por qué |
|---|---|---|
| Dónde está R13 | Métodos privados de `ReservaService` | **`ValidadorTurno`, un bean aparte.** Lo usan crear y modificar, y se prueba con un reloj fijo sin ningún mock |
| Parámetros | `@Value` en cada clase | **`ReservasProperties`**, un `record` con `@ConfigurationProperties("reservas")`, como `FactibilidadProperties` de C. El scan lo registra solo (decisión 0005, punto 8). Solo tiene lo que usa esta tarea: las tareas 4 y 5 suman sus claves. `reservas.yml` no cambia |
| Límites de la anticipación | Exclusivos | **Inclusivos:** 2 h y 30 días exactos pasan. El dominio §5 lo dice para las 2 h, y "máximo 30 días" incluye al 30. Un inicio en el pasado da una anticipación negativa y sale como `R13_ANTICIPACION` |
| Qué es un día | Días de calendario en hora argentina | **24 h sobre el `Instant`,** el mismo criterio que la decisión 0012. Argentina no tiene cambio de hora, y así hay menos casos para probar |
| Orden dentro de R13 | Duración primero | **Anticipación y después duración,** como lo enuncia R13 |
| Orden dentro de la duración | Calcular primero el múltiplo | **Mínimo, máximo y recién después el múltiplo.** Calcular en nanosegundos una duración sin límite (un `fin` del año 9000) desborda `toNanos()` y daría 500 en lugar de `R13_DURACION` |
| `inicio >= fin` | `R13_DURACION` | **400 `VALIDACION`,** como ya hace `FranjaHoraria` (decisión 0002): no es una duración corta, es un pedido mal armado |
| Segundos en `inicio` o `fin` | a) Redondear; b) que C lo trate como cielo sin verificar | **400 `VALIDACION`,** con un `@AssertTrue` en `ReservaPedido`: `HorizonsAdapter` exige minutos exactos y, sin este control, daría 500. a) cambiaría el turno sin avisar; b) dejaría una reserva que nunca se puede verificar. Decisión 0013, punto 4 |

### 4.4 R2

| Decisión | Alternativas | Elegida y por qué |
|---|---|---|
| Qué estados cuentan | — | CONFIRMADA, CONDICIONAL y REACOMODO_PENDIENTE (dominio, R2). Se reusa `ReservaConsultasImpl.ACTIVAS`: "activa" queda escrito en un solo lugar |
| Dónde se cuenta | Traer las reservas y contar en Java | Una consulta en `ReservaRepository`, con `inicio >= lunes` e `inicio < lunes siguiente`: el intervalo semiabierto del plan 2.1 |
| De qué semana es una reserva | Por `fin`, o por superposición con la semana | **Por `inicio`** (decisión 0013, punto 7): R2 dice que se toma la semana que contiene el inicio del turno |
| Zona horaria | Un parámetro | **Constante `America/Argentina/Cordoba`** (plan 2.1): A.7 no define ninguna clave |
| Comparación | `activas > cupo` | **`activas >= cupo` rechaza:** con cupo 2 y dos activas, la tercera no entra |

### 4.5 Veredictos y estado

| Decisión | Alternativas | Elegida y por qué |
|---|---|---|
| Aplicar el veredicto (A.6) | a) Una cadena de `if`; b) un `switch` como sentencia | **Un `switch` como expresión sobre `Veredicto`, dentro de los controles:** `FACTIBLE` da confirmar; `CLIMA_FUERA_DE_ALCANCE`, `CLIMA_SIN_VERIFICAR` y `CIELO_SIN_VERIFICAR` dan dejar condicional; `NO_FACTIBLE` lanza el 422 antes de tocar la reserva. Solo la expresión obliga a cubrir todos los valores: si alguien agrega uno al enum, no compila hasta decidir qué hace. La sentencia b) lo dejaría pasar en silencio |
| Advertencias | Agregar una para el turno fuera de alcance | Las que trae el resultado, sin agregar nada: `confirmar` y `dejarCondicional` ya las guardan. `CLIMA_FUERA_DE_ALCANCE` queda CONDICIONAL sin advertencia, como dice A.6 |
| `registrarEvaluacion` | — | No se usa en este proceso: `confirmar` y `dejarCondicional` ya guardan la evaluación |
| 404 de ms-socios | Traducirlo en `SociosClient` | **En `ReservaService`, a 422 `R1_SOCIO_NO_HABILITADO`** (A.4), con un `catch` solo alrededor de `consultarElegibilidad`. B usa el mismo cliente con otro token, y ahí un 404 no significa lo mismo. Acordado con A: `SociosClientImpl` va a lanzar `SocioNoEncontradoException`, que hereda de `RecursoNoEncontradoException`, así que el `catch` la atrapa sin cambios. Decisión 0013, punto 5 |

### 4.6 Modificar y transacción

| Decisión | Alternativas | Elegida y por qué |
|---|---|---|
| 409 antes de las llamadas remotas | a) Comparar el estado en el servicio; b) llamar a `modificar` primero y confiar en el rollback | **`Reserva.verificarModificable()`,** que le pregunta al State sin cambiar nada. a) repite una regla del State; b) deja el objeto cambiado durante las llamadas, y las consultas harían un flush de datos sin validar. Decisión 0013, punto 3 |
| Código del inicio a menos de 2 h | Distinguir "empezada" de "faltan menos de 2 h" | **Actual: `R15_FUERA_DE_PLAZO`. Nuevo: `R13_ANTICIPACION`.** C.1 da los dos sin asignarlos. Decisión 0013, punto 6 |
| Si falla, queda igual | Restaurar los datos a mano | **`@Transactional` y todos los controles antes de tocar la entidad.** Después de `modificar` solo queda aplicar el veredicto, que ya se sabe que no es un rechazo |
| `categoriaSocio` al modificar | Actualizarla | **No cambia:** es la copia "al momento de reservar" (dominio §4), y `modificar` (A.6) no la recibe |
| `sitioId` ausente en el `PUT` | Conservar el anterior | **Sitio por defecto,** como dice A.5 para los dos métodos. Decisión 0013, punto 8 |

### 4.7 DTOs y avisos

| Decisión | Alternativas | Elegida y por qué |
|---|---|---|
| `socioId` | Un campo del cuerpo | **El `sub` del JWT.** Si el cuerpo trae `socioId`, se ignora: `ReservaPedido` no tiene ese campo |
| `ReservaDTO` | Records propios para los campos anidados | **Reusa `UltimaEvaluacion` y `Aviso`,** que ya son exactamente el JSON de A.5. La entidad nunca sale del servicio (plan 2.1) |
| Dónde se mapea | En el controller | **En `ReservaService`, dentro de la transacción,** con `ReservaDTO.desde(...)`, como `CatalogoService` |
| Orden de guardar y avisar | Avisar y después guardar (decisión 0005) | **Guardar y después avisar:** el log lleva el id de la reserva (plan 8.4). El aviso se guarda al confirmar la transacción, y si algo falla el rollback deshace los dos. Decisión 0013, punto 9 |

### 4.8 Pruebas

| Decisión | Alternativas | Elegida y por qué |
|---|---|---|
| R13 | Probarlo a través del servicio | `ValidadorTurnoTest`, unitario, con los valores límite del dominio §5 y `Clock` fijo |
| R17 | Volver a probar las consultas | Ya están probadas contra PostgreSQL en `ReservaConsultasImplTest` (contiguas, superposición, `excluirReservaId`). No se duplican: acá solo se prueba que el servicio las usa |
| R2 | H2 | `@DataJpaTest` con Testcontainers (plan 2.1), con el borde lunes 00:00 argentino, que en UTC es lunes 03:00Z: a las 02:59Z todavía es domingo en Argentina y cuenta en la semana anterior |
| `ReservaService` | Una base real en todos los casos | Mockito: un test por cada resultado del orden C.2 |
| Rollback y aviso guardado | Confiar en Mockito | **Un test con transacción real:** Mockito no puede probar que `@Transactional` deshace lo hecho, ni que el aviso llega a la base |
| Controller | Levantar toda la aplicación | `@WebMvcTest` con `jwt()`: SOCIO, otro rol, sin token y cuerpo inválido |

### 4.9 Lo que no está literal en el plan

Lo que agregué o decidí sin que el dominio ni el plan lo digan con esas palabras. Si afecta a otra integrante, también está en la decisión 0013.

| Qué | Por qué se hizo | Alternativa | Paso |
|---|---|---|---|
| `ValidadorTurno` y `ReservasProperties` | Sección 4.3 | Métodos privados y `@Value` | 1 |
| Conteo de R2 por `inicio` | Decisión 0013, punto 7 | Por `fin` o por superposición | 2 |
| `@Lazy` temporal | Decisión 0013, punto 1 | `@Profile("fake")` en el service | 3 |
| Flecha al catálogo y 404 de objeto y sitio antes de ms-equipamiento | Decisión 0013, punto 2 | Repositorios de C; buscar al controlar la aptitud | 3 |
| 400 si `inicio` o `fin` tienen segundos | Decisión 0013, punto 4 | Redondear | 3 |
| 404 de ms-socios traducido en el servicio | Decisión 0013, punto 5 | Traducirlo en el cliente | 3 |
| Guardar antes de avisar | Decisión 0013, punto 9 | Avisar antes (decisión 0005) | 3 |
| `verificarModificable()` y su lugar en el orden | Decisión 0013, punto 3 | Comparar el estado en el servicio | 4 |
| `R15_FUERA_DE_PLAZO` también en las últimas 2 h | Decisión 0013, punto 6 | Distinguir si ya empezó | 4 |
| Sin `sitioId` en el `PUT`, sitio por defecto | Decisión 0013, punto 8 | Conservar el anterior | 4 |

Lo que se decidió al implementar (no estaba en el borrador de esta sección):

| Qué | Por qué se hizo | Alternativa | Paso |
|---|---|---|---|
| `ValidadorTurno` calcula el múltiplo después del máximo | Un `fin` del año 9000 desbordaría `toNanos()` y daría 500 | Calcular el múltiplo primero | 1 |
| `SemanaCupo` devuelve una `FranjaHoraria` | Ya es el intervalo semiabierto de commons | Un `record` nuevo | 2 |
| El veredicto se resuelve con un `switch` como expresión, dentro de `verificar` | Es la forma que no compila si aparece un valor nuevo, y `NO_FACTIBLE` sale antes de tocar la reserva | Un `switch` como sentencia en otro método | 3 |
| `ValidadorTurno` y `AvisoServiceImpl` reales en los tests con Mockito | No dependen de nada externo, y así se ve el aviso en el DTO | Mockearlos | 3 |
| Un recorrido de punta a punta en `PerfilFakeTest` | Prueba que los proxies de `@Lazy` encuentran a los fakes y que el aviso llega a la base | Solo Mockito | 3 |
| Sin `save` al modificar | La entidad está administrada, igual que en `CatalogoService.modificarObjeto` | Llamarlo igual | 4 |
| `excluirReservaId` es el id del parámetro | Es el mismo valor y `Reserva` no tiene setter de id, así se verifica con Mockito sin reflexión | `reserva.getId()` | 4 |
| Los mismos mensajes de aviso al crear y al modificar | Informan cómo quedó la reserva | Mensajes propios | 4 |
| `ReservaServiceTransaccionTest` con `@SpringBootTest` | Necesita transacciones de verdad; `@DataJpaTest` abre una por test | `@DataJpaTest` sin transacción | 4 |
| Sin `@Parameter(hidden = true)` en el JWT | springdoc ya no lo muestra como parámetro; lo verifica `ArranqueTest` | Agregarlo por las dudas | 5 |

## 5. Estructura de archivos

Rutas de código bajo `ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/` (`…/`); los tests, en el mismo paquete bajo `src/test/java/`.

| Archivo | Nuevo o modificado | Responsabilidad |
|---|---|---|
| `…/reserva/ReservaController.java` | Nuevo | `POST /api/reservas` y `PUT /api/reservas/{id}`: rol, validación y `sub` del token |
| `…/reserva/ReservaService.java` | Nuevo | Orquesta el proceso A: `crear`, `modificar` y los controles en orden |
| `…/reserva/ValidadorTurno.java` | Nuevo | R13, y el plazo de R15 sobre el inicio actual |
| `…/reserva/ReservasProperties.java` | Nuevo | Parámetros de `reservas.yml` que usa el proceso A |
| `…/reserva/SemanaCupo.java` | Nuevo | La semana de R2 que contiene un instante |
| `…/reserva/dto/ReservaPedido.java` | Nuevo | Cuerpo del `POST` y del `PUT`, con sus validaciones |
| `…/reserva/dto/ReservaDTO.java` | Nuevo | Respuesta de A.5 |
| `…/reserva/ReservaRepository.java` | Modificado | Agrega `contarDeSocioEnSemana` |
| `…/reserva/Reserva.java` | Modificado | Agrega `verificarModificable()` |
| test `reserva/ReservaControllerTest.java` | Nuevo | Rutas, roles, validación y formato de los errores |
| test `reserva/ReservaServiceCrearTest.java` | Nuevo | Un test por resultado del orden C.2 |
| test `reserva/ReservaServiceModificarTest.java` | Nuevo | C.1, y que si falla queda igual |
| test `reserva/ReservaServiceTransaccionTest.java` | Nuevo | `@Transactional` real contra PostgreSQL |
| test `reserva/ValidadorTurnoTest.java` | Nuevo | Límites de R13 y de R15 |
| test `reserva/SemanaCupoTest.java` | Nuevo | Bordes de la semana |
| test `reserva/ReservaCupoRepositoryTest.java` | Nuevo | El conteo de R2 contra PostgreSQL |
| test `reserva/dto/ReservaPedidoTest.java` | Nuevo | Validaciones del pedido |
| test `reserva/ReservaEstadosTest.java` | Modificado | `verificarModificable` en los cinco estados |
| test `ArranqueTest.java` | Modificado | Parámetros desde el yml, el servicio arranca sin `fake`, Swagger |
| test `PerfilFakeTest.java` | Modificado | Crear de punta a punta contra los fakes |
| `docs/integrantes/d/03-proceso-a-crear-modificar.md` | Nuevo | Este documento |
| `docs/decisiones/0013-proceso-a-reservas.md` | Nuevo | Lo que el plan no define (aceptada por A y C; B la revisa en el MR) |
| `docs/contratos/interfaces-observaciones.md` | Modificado | "Adiciones (decisión 0013)" y la respuesta a la pregunta para A |

`reservas.yml` no cambia: ya tenía todas las claves desde la tarea 1.

## 6. Explicación del código

- **`ReservaController`.** Existe para traducir HTTP a una llamada al servicio. Toma el socio de `jwt.getSubject()`, nunca del cuerpo, y controla solo el rol con `@PreAuthorize("hasRole('SOCIO')")`. No captura excepciones: las traduce el manejador de commons. Lo llama Spring, por el Gateway.
- **`ReservaService.crear`.** Arma la franja y el sitio, llama a `verificar`, construye la `Reserva` con la categoría que informó ms-socios y `creadaEn` del `Clock`, aplica el resultado, guarda y avisa. Lo llama el controller.
- **`ReservaService.modificar`.** Busca la reserva y controla, en orden, que exista, que sea del socio, que el estado lo permita y el plazo de R15. Después llama a `verificar` con el id de la reserva para excluirla, y recién entonces llama a `reserva.modificar` y aplica el resultado. Lo llama el controller.
- **`verificar`** (privado). Es el corazón del proceso: los controles en el orden de la sección 4.1. No toca ninguna reserva: por eso sirve para crear y para modificar, y por eso un rechazo deja todo como estaba. Devuelve `Verificacion`, un `record` privado con la elegibilidad, la evaluación y si corresponde confirmar.
- **`controlarSolapamiento`, `controlarEquipo`, `esApto`, `consultarElegibilidad`, `controlarSocio`** (privados). Un método por control de la sección 4.1, para que `verificar` se lea como la lista de C.2. `consultarElegibilidad` existe aparte para que el `catch` del 404 de ms-socios cubra solo esa llamada.
- **`ValidadorTurno`.** `validar` hace R13 sobre el turno pedido. `validarPlazoParaModificar` controla R15 sobre el inicio actual. Sale aparte del servicio para probar los límites con un reloj fijo, sin mocks. Lo llama `ReservaService`.
- **`SemanaCupo.semanaQueContiene`.** Busca el lunes en la fecha argentina y devuelve `[lunes 00:00, lunes siguiente 00:00)`. Existe porque es el borde más delicado de R2: calcularlo en UTC daría otra semana el domingo a la noche. Lo llama `ReservaService`.
- **`ReservaRepository.contarDeSocioEnSemana`.** Cuenta en la base las reservas del socio, en los estados que recibe, con `inicio` dentro de la semana, sin contar `excluirReservaId`. Lo llama `ReservaService`.
- **`Reserva.verificarModificable`.** Le pregunta al State lo mismo que `modificar`, sin cambiar ningún dato. Existe para que el 409 salga antes de las llamadas remotas (decisión 0013, punto 3). Lo llama `ReservaService`.
- **`ReservaPedido`.** Declara qué es obligatorio y exige minuto exacto. No tiene `socioId`, así que uno en el cuerpo se ignora. **`ReservaDTO.desde`.** Mapea la entidad a A.5, dentro de la transacción.
- **`ReservasProperties`.** Los parámetros del Anexo A.7. Lo registra `@ConfigurationPropertiesScan`.

## 7. Flujo de ejecución

Crear una reserva, con todos los controles en orden. Cualquier rechazo corta el flujo ahí, sin guardar nada.

```mermaid
sequenceDiagram
    participant U as Socio
    participant G as Gateway
    participant C as ReservaController
    participant S as ReservaService
    participant B as ReservaConsultas y NocheConsultas
    participant K as CatalogoService
    participant E as EquipamientoClient
    participant O as SociosClient
    participant F as EvaluadorFactibilidad
    participant R as ReservaRepository
    participant A as AvisoService
    U->>G: POST /api/reservas con JWT
    G->>C: valida el JWT y enruta
    C->>C: JWT, @Valid y hasRole('SOCIO')
    C->>S: crear(sub, pedido)
    S->>S: R13 (ValidadorTurno)
    S->>B: R17: ¿otra reserva o una noche en la franja?
    S->>K: buscarObjeto y buscarSitio
    S->>E: obtenerEquipo: R5
    S->>O: consultarElegibilidad: R1 y R3
    S->>R: contarDeSocioEnSemana: R2
    S->>F: evaluar: cielo y clima
    S->>S: confirmar o dejarCondicional (State)
    S->>R: save
    S->>A: avisarSocio
    S-->>C: ReservaDTO; al volver, commit
    C-->>U: 201 con Location y ReservaDTO
```

Modificar una reserva cuando el turno nuevo no es factible. `reserva.modificar` nunca se llama, y la reserva queda como estaba:

```mermaid
sequenceDiagram
    participant C as ReservaController
    participant S as ReservaService
    participant R as ReservaRepository
    participant T as Reserva (State)
    participant F as EvaluadorFactibilidad
    participant M as Manejador global (commons)
    C->>S: modificar(id, sub, pedido)
    S->>R: findById: 404 si no existe
    S->>S: 403 si el socio no es el dueño
    S->>T: verificarModificable: 409 si el estado no lo permite
    S->>S: R15 sobre el inicio actual
    S->>S: controles del proceso A, excluyendo esta reserva
    S->>F: evaluar
    F-->>S: NO_FACTIBLE
    S-->>M: ReglaNegocioException; @Transactional hace rollback
    M-->>C: 422 con regla y codigo
```

## 8. Interacciones

| Con qué | Qué se pide | Token | Si falla |
|---|---|---|---|
| ms-equipamiento (`EquipamientoClient.obtenerEquipo`) | Estado, tipo, aptitud, habilitación y umbral de viento | El JWT del socio: es un `GET` (decisión 0006, punto 2) | 404 `EQUIPO_NO_ENCONTRADO`; caído, 503 sin guardar nada |
| ms-socios (`SociosClient.consultarElegibilidad`) | R1, R3, categoría y cupo, con la `habilitacionRequerida` del equipo | El JWT del socio: es un `GET` | 404, 422 `R1_SOCIO_NO_HABILITADO`; caído, 503 sin guardar nada |
| Horizons y Open-Meteo, por `EvaluadorFactibilidad` | Cielo y clima | No aplica | Lo resuelve C: la reserva queda CONDICIONAL (ver sección 17 sobre el circuito abierto) |
| `NocheConsultas` (A) | ¿El equipo está en una noche programada en la franja? | No aplica: es local | Falla de base, 500 |
| `CatalogoService` (C) | Categoría del objeto y que el sitio exista | No aplica: es local | 404 `OBJETO_NO_ENCONTRADO`, `SITIO_NO_ENCONTRADO` |
| `AvisoService` (D) | Registrar el aviso en la reserva y en el log | No aplica | Rollback de toda la operación |
| PostgreSQL | Esquema `observaciones` | Usuario del servicio | 500 `ERROR_INTERNO` |
| Keycloak | Nada directo: `SeguridadConfig` valida el JWT | — | 401 |

**Hoy, con los fakes:** `SociosClient` y `NocheConsultas` no tienen implementación real, y sin el perfil `fake` un pedido que llegue a esas llamadas da 500 (sección 17).

## 9. Persistencia

Sin tablas ni columnas nuevas: usa `reserva` y `reserva_advertencia` de la tarea 2.

**Consulta nueva**, en `ReservaRepository`, JPQL:

| Método | Condición | Devuelve |
|---|---|---|
| `contarDeSocioEnSemana` | `socioId`, `estado in :estados`, `r.inicio >= :desde and r.inicio < :hasta`, `(:excluirReservaId is null or r.id <> :excluirReservaId)` | `long` |

**Cuándo se guarda cada cosa:**

- **Al crear:** `save` inserta enseguida la fila, porque el id es `IDENTITY`, y así el log lleva el id. El aviso se registra después en la entidad, y se escribe al confirmar la transacción.
- **Al modificar:** no hay `save`. `findById` dentro de la transacción devuelve una entidad administrada, y sus cambios se escriben al confirmar.
- **Si algo falla:** el rollback deshace los dos casos. Lo prueba `ReservaServiceTransaccionTest`.

## 10. Validaciones y reglas

| Regla | Dónde | Cómo |
|---|---|---|
| Campos obligatorios y minuto exacto | `ReservaPedido` | `@NotNull` y `@AssertTrue`; 400 `VALIDACION` |
| `inicio` anterior a `fin` | `FranjaHoraria` (commons) | `FranjaHorariaInvalidaException`; 400 `VALIDACION` |
| R13, al crear y al modificar | `ValidadorTurno.validar` | Anticipación y después duración, con límites inclusivos |
| R13 y C.1: inicio actual a 2 h o más | `ValidadorTurno.validarPlazoParaModificar` | `R15_FUERA_DE_PLAZO` (decisión 0013, punto 6) |
| R15: solo sus propias reservas | `ReservaService.modificar` | Compara `getSocioId()` con el `sub`; 403 |
| Solo CONFIRMADA o CONDICIONAL | `Reserva.verificarModificable` | Delega en el State; 409 |
| R17 | `ReservaService.controlarSolapamiento` | `ReservaConsultas` y `NocheConsultas`; 409 |
| R17 al modificar: no cuenta la propia | `ReservaService.verificar` | Pasa el `reservaId` como `excluirReservaId` |
| R5 | `ReservaService.controlarEquipo` y `esApto` | Operativo, no ACCESORIO y apto |
| R1 y R3 | `ReservaService.controlarSocio` | Con la elegibilidad de ms-socios |
| R2 | `ReservaService.controlarSocio`, `SemanaCupo`, `contarDeSocioEnSemana` | `activas >= cupo` rechaza |
| R8 a R12 | `EvaluadorFactibilidad` (C) | Esta tarea solo aplica el veredicto, en `verificar` |
| "El estado solo por State" | `ReservaService` | Solo llama a `confirmar`, `dejarCondicional` y `modificar` |

## 11. Manejo de errores

| Caso | Excepción | HTTP | `codigo` |
|---|---|---|---|
| Cuerpo inválido, minuto no exacto, JSON mal formado, id no numérico, franja al revés | De Spring o `FranjaHorariaInvalidaException` | 400 | `VALIDACION` |
| Sin token | De Spring Security | 401 | Sin ProblemDetail todavía (sección 17) |
| Otro rol, o reserva ajena | `AccessDeniedException` o `ProhibidoException` | 403 | `PROHIBIDO` |
| No existe | `RecursoNoEncontradoException` | 404 | `RESERVA_NO_ENCONTRADA`, `OBJETO_NO_ENCONTRADO`, `SITIO_NO_ENCONTRADO`, `EQUIPO_NO_ENCONTRADO` |
| Se superpone, o estado inválido | `ConflictoException` | 409 | `SOLAPAMIENTO`, `TRANSICION_INVALIDA` |
| Regla de negocio | `ReglaNegocioException` | 422 | `R1_SOCIO_NO_HABILITADO`, `R2_CUPO_AGOTADO`, `R3_SIN_HABILITACION`, `R5_EQUIPO_NO_OPERATIVO`, `R5_EQUIPO_NO_APTO`, `R13_ANTICIPACION`, `R13_DURACION`, `R15_FUERA_DE_PLAZO` y los del evaluador (`R8` a `R11`) |
| ms-socios o ms-equipamiento caídos | `ServicioNoDisponibleException` | 503 | `SERVICIO_NO_DISPONIBLE` |

Un 422:

```json
{
  "type": "https://club-astronomico.local/errores/regla-negocio",
  "title": "Regla de negocio violada",
  "status": 422,
  "detail": "El turno tiene que empezar con entre 2 horas y 30 días de anticipación",
  "instance": "/api/reservas",
  "codigo": "R13_ANTICIPACION",
  "regla": "R13"
}
```

Un 400 de validación:

```json
{
  "type": "https://club-astronomico.local/errores/validacion",
  "title": "Datos de entrada inválidos",
  "status": 400,
  "detail": "Hay datos inválidos en el pedido",
  "instance": "/api/reservas",
  "codigo": "VALIDACION",
  "errores": [ { "campo": "equipoId", "mensaje": "El equipo es obligatorio" } ]
}
```

No hay manejador propio: todas son las excepciones de commons (decisión 0002). Todas son unchecked, así que `@Transactional` hace rollback.

## 12. Seguridad

- **Rol:** `@PreAuthorize("hasRole('SOCIO')")` en los dos endpoints (dominio §9). INSTRUCTOR, COMISION y VISITANTE reciben 403 con ProblemDetail, porque esa excepción ocurre dentro del controller y la atiende el manejador de commons.
- **Propiedad (R15):** el rol no alcanza. `ReservaService.modificar` compara el dueño con el `sub`, y una reserva ajena da 403.
- **Identidad:** el socio sale siempre del `sub` del token. Un `socioId` en el cuerpo se ignora, así que no se puede reservar a nombre de otro.
- **Orden:** Spring valida el cuerpo al armar los argumentos, antes del método donde actúa `@PreAuthorize`. Un VISITANTE con un cuerpo inválido recibe 400. Es el mismo orden que documenta `docs/contratos/socios.md`.
- **Llamadas a otros servicios:** las dos son `GET`, así que `TokenInterceptor` reenvía el JWT del socio (decisión 0006, punto 2). ms-socios acepta a un SOCIO si el `sub` es el suyo, y acá siempre lo es.

## 13. Pruebas

Comando (necesita Docker Desktop corriendo, por Testcontainers):

```powershell
cd ms-observaciones
.\mvnw.cmd test                                          # todo: 434 tests
.\mvnw.cmd test "-Dtest=ReservaServiceCrearTest"         # solo crear, sin base
```

Resultado al cerrar la tarea: **434 tests, 0 fallos** (eran 284 antes de la tarea). Los 150 nuevos:

| Test | Cantidad | Tipo | Qué prueba |
|---|---|---|---|
| `ValidadorTurnoTest` | 19 | Unitario, `Clock` fijo | 1 h 59 min rechaza y 2 h pasa; 30 días pasa y 30 días + 1 min no; inicio en el pasado; 29, 30, 45 y 90 min, 6 h y más de 6 h; 30 min + 1 s; un `fin` del año 9000 sin desbordar; el orden; R15 a 1 h 59 min, 0 y ya empezado, y a 2 h exactas |
| `SemanaCupoTest` | 5 | Unitario | Lunes 00:00 argentino, un segundo antes, el lunes siguiente, cruce de año |
| `ReservaCupoRepositoryTest` | 9 | `@DataJpaTest` + Testcontainers | Las tres activas cuentan y las otras no; otro socio; equipos distintos; bordes de la semana; el turno que cruza de domingo a lunes; `excluirReservaId` y `null` |
| `ReservaServiceCrearTest` | 37 | Mockito | CONFIRMADA, CONDICIONAL por cada veredicto, `NO_FACTIBLE`, R13, 409 por reserva y por noche, 404 de objeto, sitio y equipo, R5 con su matriz, R1, R3, R2, 503 con cada servicio caído. Cada rechazo verifica que no se guardó y que no se llamó a lo que sigue |
| `ReservaPedidoTest` | 5 | Validador real | Obligatorios, `sitioId` opcional, segundos y nanosegundos |
| `ReservaServiceModificarTest` | 34 | Mockito | Éxito en cada transición; lo que no cambia; 404, 403 y 409; R15 y R13; el orden; excluye la propia en R17 y R2; y que queda igual con cada rechazo |
| `ReservaServiceTransaccionTest` | 5 | `@SpringBootTest` + perfil `fake` + Testcontainers | Los cambios llegan a la base sin `save`; `NO_FACTIBLE` deja la fila igual; el rollback al modificar y al crear; no choca consigo misma ni gasta su cupo, con las consultas reales |
| `ReservaControllerTest` | 27 | `@WebMvcTest` + `jwt()` | 201 y 200 con todos los campos de A.5; el socio es el del token; otro rol 403; sin token 401; 400 con ProblemDetail; 400 antes que 403; 422, 409, 404 y 503 con el formato de A.4 |
| `ReservaEstadosTest` | 5 más | Unitario | `verificarModificable` en los cinco estados |
| `ArranqueTest` | 3 más | Aplicación completa | Parámetros desde el yml; el servicio arranca sin `fake`; Swagger muestra los dos endpoints |
| `PerfilFakeTest` | 1 más | Aplicación completa con perfil `fake` | Crear de punta a punta contra los fakes y PostgreSQL, y que el aviso quedó en la base |

Ningún test hace llamadas HTTP de verdad ni depende del clima o de la hora: con el perfil `fake` las clases que salen a la red no se crean, y los demás usan mocks y `Clock` fijo.

**Comprobé que los tests detectan errores** (y después dejé el código como estaba):

| Lo que rompí a propósito | Resultado |
|---|---|
| `@Transactional(noRollbackFor = IllegalStateException.class)` en `crear` y `modificar` | Fallan los 2 tests de rollback |
| Sacar `@Transactional` de `crear` y `modificar` | Fallan los 5 de `ReservaServiceTransaccionTest` |
| Sacar `@PreAuthorize` del controller | Fallan los 6 casos de "otro rol" |
| Sacar `@Valid` del controller | Fallan 4: los que esperan el 400 de validación |

**Lo que NO se probó:**

- **La integración real con ms-socios, ms-equipamiento, `NocheConsultas` y el evaluador.** Es del Hito 1. Se probó contra mocks y fakes, con los contratos de `docs/contratos/`. El 404 real de ms-socios, por ejemplo, solo está simulado.
- **El recorrido por el Gateway con tokens reales de Keycloak,** y los cinco resultados de la colección E2E (plan 8.2, etapa 5).
- **Que sin el perfil `fake` un pedido dé 500 y no guarde nada.** Se deduce de cómo funciona `@Lazy` y del orden del código; `ArranqueTest` solo prueba que el servicio arranca.
- **Dos pedidos simultáneos** sobre la misma reserva o el mismo equipo (sección 17).
- **El 401 con ProblemDetail:** hoy el test verifica solo el estado (sección 17).

## 14. Configuración

- **Dependencias:** ninguna nueva. El `pom.xml` no cambió y sigue en club-commons 1.1.0.
- **Parámetros que lee esta tarea** (`reservas.yml`, Anexo A.7), con `ReservasProperties`: `reservas.anticipacion.min-horas` y `.max-dias`; `reservas.turno.min-minutos`, `.max-horas` y `.multiplo-minutos`; `reservas.sitio-por-defecto`. El archivo no cambió.
- **Zona horaria de R2:** constante `America/Argentina/Cordoba` en `SemanaCupo` (plan 2.1). A.7 no define una clave.
- **Variables y puertos:** sin cambios.
- **Tests:** Docker Desktop corriendo (Testcontainers con `postgres:17`).

## 15. Integración con el resto

**Contratos que usa,** sin cambiarlos: `EvaluadorFactibilidad`, `SociosClient`, `EquipamientoClient`, `NocheConsultas`, `AvisoService` y los métodos de `Reserva` (A.6).

**Contratos que ofrece:** `POST /api/reservas` y `PUT /api/reservas/{id}` (A.5), con el pedido y el `ReservaDTO` tal como están ahí.

**Lo que agrega** (decisión 0013, aceptada por A y C; "Adiciones (decisión 0013)" en `docs/contratos/interfaces-observaciones.md`): `Reserva.verificarModificable()` y la flecha de `ReservaService` a `CatalogoService`.

**Avisos:**

- **Con A (acordado):** `SociosClientImpl` lanza `SocioNoEncontradoException` ante un 404; hereda de `RecursoNoEncontradoException` y sale afuera de `SociosHttp`, el bean con `@Retry` y `@CircuitBreaker` (punto 5). A integra `SociosClient` y `NocheConsultas` en MR separados, `NocheConsultas` antes del Hito 1. En cada uno, con D como revisora, quita su `@Lazy` y cambia la línea de `ArranqueTest.sinPerfilFakeNoHayNingunFake` que exige que no exista (punto 1).
- **Para C:** aceptó la flecha del punto 2, así que cambiar las firmas de `buscarObjeto` y `buscarSitio` pasa a afectar a D. Su arreglo del circuito abierto tiene que entrar a `develop` (sección 17).
- **Para B:** revisa la decisión en el MR. En la reasignación recibe `SocioNoEncontradoException`, que sigue siendo una `RecursoNoEncontradoException`.

**Para D:** revisar los MR de A que quitan los `@Lazy` y su `TODO`.

**Qué NO le corresponde a esta tarea:** consultar y cancelar (tarea 4), la reevaluación (tarea 5), las implementaciones reales de A, B y C, y `SeguridadConfig` (otro MR).

## 16. Relación con el enunciado

- **Colaboración real entre servicios:** el proceso A cruza ms-observaciones, ms-socios y ms-equipamiento, y le pide cada dato a su dueño.
- **Qué pasa si algo falla:** ms-socios o ms-equipamiento caídos dan 503 sin guardar nada; las APIs externas caídas dejan la reserva CONDICIONAL (dominio §8).
- **Autorización por roles y por propiedad:** `@PreAuthorize` y el `sub` del token, con 403 para una reserva ajena.
- **APIs REST con validación y errores coherentes:** 400, 401, 403, 404, 409, 422 y 503, con el ProblemDetail de commons salvo el 401 (sección 17).
- **Documentación OpenAPI:** Swagger muestra los dos endpoints, y lo verifica `ArranqueTest`.
- **Patrones:** usa el State de la tarea 2 y el evaluador con Strategy de C, sin decidir estados ni reglas por su cuenta.

## 17. Limitaciones y pendientes

- **`@Lazy` temporal.** `ReservaService` recibe `SociosClient` y `NocheConsultas` con `@Lazy`, porque hoy solo tienen fake, y el compose y `ArranqueTest` corren sin ese perfil. Hasta que estén las reales, sin el perfil `fake`, un pedido que llegue a esas llamadas da 500. **Lo quita A,** en el MR en que integra cada implementación real, con D como revisora (acordado): el código tiene un `TODO`, y al quitarlo vuelve el fallo al arrancar si falta un bean (decisión 0013, punto 1).
- **`NocheConsultas` real, antes del Hito 1.** El plan deja las noches para después del Hito 1 (5.4, `H1 --> A5`), y con solo `SociosClient`, sin el perfil `fake`, R17 seguiría dando 500. Acordado con A: la adelanta, en un MR separado del de `SociosClient`. Hasta que entre, el recorrido E2E del proceso A no pasa (decisión 0013, punto 1).
- **`SocioNoEncontradoException` todavía no existe.** Acordado con A: hereda de `RecursoNoEncontradoException` y la lanza `SociosClientImpl`, afuera de `SociosHttp` (decisión 0013, punto 5). Mi código ya la atrapa sin cambios, pero hasta ese MR solo está probado con la clase madre. Al revisarlo, miro que siga dando 422 `R1_SOCIO_NO_HABILITADO` y que un 404 no se reintente.
- **El 401 sale sin ProblemDetail.** `SeguridadConfig` sigue con el conversor temporal: falta aplicar el fragmento de commons 1.1.0 (decisión 0011). Va en otro MR, que además suma `$.codigo` a los tests de 401.
- **Carrera en R17 y R2.** Dos pedidos simultáneos pueden pasar los dos controles, porque no hay bloqueo ni restricción en la base, y las llamadas remotas agrandan esa ventana. `@Version` no cierra esa ventana, porque son filas nuevas. Que la reevaluación y el socio se pisen sí quedó resuelto en el documento 06 (decisión 0020).
- **Conexión retenida: resuelto en el documento 06 (decisión 0020).** Las llamadas remotas corren sin transacción, y la reserva se guarda al final en una transacción corta.
- **Circuito abierto en el evaluador.** Según C, ya está resuelto en su rama, pero todavía no está en `develop`, y no lo pude revisar. Hasta que entre, `EvaluadorFactibilidadImpl` captura `RestClientException` y `ErrorRespuestaExterna`, y `CallNotPermittedException` no es ninguna de las dos: con Horizons u Open-Meteo caídos un rato, la reserva daría 500 en lugar de CONDICIONAL (dominio §8). Lo vi leyendo el código, sin ejecutarlo.
- **`Location` apunta a una ruta que todavía no existe.** `GET /api/reservas/{id}` es de la tarea 4.
- **Colección E2E del proceso A.** Es mía y queda para el Hito 1 (plan 3 y 8.2, etapa 5).
- **Textos de hasta 255 caracteres.** El `motivo` del evaluador se guarda en `evaluacion_motivo`. Un motivo más largo fallaría al guardar: hoy no pasa, porque un rechazo no se guarda.
