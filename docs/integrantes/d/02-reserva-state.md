# 02 · Reserva con patrón State
Autora: Valentina Bolaño (D) · MR: !13 · Estado: implementado, integrado y probado de punta a punta: usan estos métodos las tareas 3 a 5 de D (documentos 03 a 05) y el cierre y la reasignación de B (MR !24 y !28), y las colecciones de los procesos A, B y C recorren sus transiciones por el Gateway · Decisiones: `docs/decisiones/0008-reserva-state.md` · Contrato: `docs/contratos/interfaces-observaciones.md`

## 1. Objetivo funcional

Una reserva es el turno de un socio con un equipo, para observar un objeto desde un sitio. Lo que se puede hacer con ella depende de en qué situación está:

- Mientras está **confirmada** o **condicional** (todavía falta verificar el cielo o el clima), el socio la puede modificar o cancelar, la reevaluación horaria la puede confirmar o cancelar por el clima, y si el equipo se rompe pasa a esperar un reacomodo.
- Mientras **espera un reacomodo**, solo se puede reasignar a otro equipo (y vuelve a como estaba), o cancelar sin penalidad.
- **Cancelada** y **finalizada** son el final: ya no se puede hacer nada con ella.

Esta tarea construye la reserva con todos sus datos y hace que esas reglas sean imposibles de saltear: cualquier operación que no corresponda al estado actual se rechaza con un 409, y nadie puede cambiar el estado sin pasar por esas reglas. También deja las consultas que necesitan las demás (¿este equipo tiene una reserva activa en esta franja?, ¿qué reservas futuras tiene?, ¿cuáles terminaron y nadie cerró?) y el guardado que usa B.

No crea endpoints: crear, modificar, consultar y cancelar reservas son las tareas 3 y 4; la reevaluación, la tarea 5.

## 2. Relación con el dominio

- **Dominio §4, Reserva:** socio, equipo, objeto, sitio, franja, estado, estado anterior, motivo de cancelación, advertencias, última evaluación, último aviso, categoría del socio al reservar, asistencia, horas de uso e indicador de cierre automático. Más `id` y `creadaEn` del `ReservaDTO` (plan A.5).
- **Dominio §11, State:** `Reserva` delega en un objeto de estado (`EstadoReservaState`, una clase por estado); el enum `EstadoReserva` solo guarda el valor en la base y en el JSON. La **tabla de transiciones** de §11 es la especificación de esta tarea: lo que no está en la tabla da 409 `TRANSICION_INVALIDA`.
- **Procesos que usan estas transiciones** (los implementan otras tareas):
  - Proceso A (tarea 3): creación → CONFIRMADA o CONDICIONAL; modificación.
  - Proceso B (tarea 5): CONDICIONAL → CONFIRMADA, cancelación por NO_VIABLE o CLIMA, REACOMODO_PENDIENTE con turno empezado → CANCELADA, cierre automático (lo hace B con `CierreService`).
  - Proceso C (B): REACOMODO_PENDIENTE, reasignación, cancelación por EQUIPO_NO_DISPONIBLE, cierre de sesión.
  - R15 (tarea 4): cancelación por el socio, también desde REACOMODO_PENDIENTE.
- **Reglas:** R2 y R17 definen "activa" (CONFIRMADA, CONDICIONAL o REACOMODO_PENDIENTE), que usa `equipoTieneReservaActiva`. R16 define que un turno que empieza en REACOMODO_PENDIENTE se cancela, de donde sale la definición de "futura". R12: una CONDICIONAL al llegar el turno se usa y se cierra normalmente, así que se puede finalizar.
- **Dominio §8:** "nunca se confirma algo sin verificar": por eso la reserva nace CONDICIONAL (decisión 0008, punto 1).
- **Plan 2.1:** `FranjaHoraria` semiabierta `[inicio, fin)` (los turnos contiguos no se superponen), instantes en UTC y el `Clock` para "ahora".

## 3. Responsabilidad arquitectónica

El plan 2.6 y 3 me asignan el paquete `reserva/` y, en la tabla de tipos de A.6, `EstadoReserva`, `EstadoReservaState` y sus clases, y `MotivoCancelacion`. La reserva es el dato central de ms-observaciones: es de este servicio porque es donde viven las reglas de reserva (R8–R17) y ningún otro servicio la necesita completa (ms-socios y ms-equipamiento reciben solo ids).

El State vive **en la entidad** y no en un servicio: así cualquiera que tenga una `Reserva` (mi proceso A, la reevaluación, el cierre y la reasignación de B) está obligada a pasar por las mismas reglas, y no hace falta inyectar ningún bean para cambiar un estado. Por eso el plan 1 dice que las transiciones "no generan ciclos": `Reserva` no es un bean.

`ReservaConsultas` y `ReservaComandos` existen aparte de `ReservaService` por la regla anti-ciclos del plan 1: A (noches) y B (cierre, reasignación) leen y guardan reservas sin depender de mi servicio, que a su vez depende de los de ellas. Dependen solo del repositorio (y las consultas, del `Clock`).

**Qué no le corresponde a esta tarea:**
- Los controles de tiempo de R13 y R15 (anticipación, cancelar antes del inicio, ventana del cierre): necesitan el `Clock` y son del servicio que llama (tareas 3 y 4, y el cierre de B).
- Decidir con el veredicto del evaluador si se confirma o queda condicional (tarea 3), y cómo combina la reevaluación las advertencias (tarea 5).
- `ReservaDTO`, controllers y permisos: tareas 3 y 4.
- El cierre de sesión, el cierre automático y la reasignación: son de B, que usa estos métodos.
- Los tipos de C (`Veredicto`, `Advertencia`, `ResultadoEvaluacion`) y de A (`CategoriaSocio`): se usan tal como están.

## 4. Decisiones de diseño

Las que no están en el dominio ni en el plan están en la decisión 0008, aceptada en el MR !13.

### 4.1 Entidad `Reserva`

| Decisión | Alternativas | Elegida y por qué |
|---|---|---|
| Campos | — | `id` (`Long`, `IDENTITY`), `socioId` (`String`, el `sub`), `categoriaSocio` (`CategoriaSocio` de A), `equipoId`, `objetoId`, `sitioId` (`Long`, sin claves foráneas: plan 2.1), `inicio` y `fin` (`Instant`), `estado` y `estadoAnterior` (`EstadoReserva`), `advertencias`, `motivoCancelacion`, `cierreAutomatico` (`boolean`), `asistio` (`Boolean`) y `horasUso` (`Double`) (los dos `null` hasta el cierre), `ultimaEvaluacion`, `ultimoAviso` y `creadaEn` (`Instant`). Son los del dominio §4 y los del `ReservaDTO` de A.5 |
| Franja | Embeber `FranjaHoraria` | Columnas `inicio` y `fin` y un `getFranja()` que arma la `FranjaHoraria` de commons (plan 2.1: commons no depende de JPA). Las consultas de superposición comparan esas dos columnas |
| Enums | `ORDINAL` (por defecto en JPA) | `@Enumerated(EnumType.STRING)` en todos (plan 2.1): la base se lee sin tabla de códigos, y agregar un valor no corre los números de los que ya existen |
| Creación | Un constructor vacío público y setters | Un constructor con los datos del pedido (`socioId`, `categoriaSocio`, `equipoId`, `objetoId`, `sitioId`, `franja`, `creadaEn`) y otro `protected` sin parámetros, solo para JPA. **Sin setters**: los datos cambian solo por los métodos de A.6. `creadaEn` llega de quien crea la reserva, que la toma del `Clock` (la entidad no tiene reloj) |
| Estado inicial | Una sexta clase `EstadoNueva`, o estado `null` | **CONDICIONAL**: el proceso A llama enseguida a `confirmar` o `dejarCondicional`. Encaja con los comentarios de A.6 y, si alguien se olvida de confirmar, la reserva nunca queda confirmada sin verificar (dominio §8). Decisión 0008, punto 1 |
| Lombok | `@Getter` | **No uso Lombok**, como en la tarea 1 y como la entidad de C: los getters se escriben a mano. El plan lo permite "solo en entidades", pero no lo exige; una herramienta menos que explicar |
| Último aviso | — | `@Embedded Aviso` (decisión 0005, punto 5), sin cambiar `registrarAviso` ni `getUltimoAviso`. Columnas `aviso_mensaje` y `aviso_fecha` |
| Validación de los parámetros | Validar todo en la entidad | `Objects.requireNonNull` en los datos obligatorios del constructor, de `modificar` y en las evaluaciones y motivos que reciben los métodos: un `null` es un error de programación y falla en el lugar donde ocurre. Las reglas de negocio (anticipación, duración, plazos) no van en la entidad |

### 4.2 Advertencias y última evaluación

| Decisión | Alternativas | Elegida y por qué |
|---|---|---|
| Advertencias | a) Texto separado por comas con un `AttributeConverter`; b) array de PostgreSQL; c) `@ElementCollection` | **c)** `@ElementCollection(fetch = EAGER)` de `Advertencia` (`STRING`) en la tabla `reserva_advertencia`. Es el mapeo estándar de JPA para una colección de valores, sin código propio. a) es código que hay que mantener; b) es más difícil de explicar y de probar |
| `Set` o `List` | `List` | **`Set`**: una advertencia está o no está, y C.5 habla del "conjunto" (se avisa solo si el conjunto cambió): comparar dos `Set` es directo. El getter devuelve una copia que no se puede modificar, así nadie cambia las advertencias por fuera de los métodos |
| `EAGER` | `LAZY` (por defecto) | Son a lo sumo cinco valores y siempre van en el `ReservaDTO`. Con `open-in-view: false`, una colección `LAZY` leída fuera de la transacción (por ejemplo, al armar el DTO) falla con `LazyInitializationException` |
| Última evaluación | Embeber `ResultadoEvaluacion` | Un `record` propio `@Embeddable`, **`UltimaEvaluacion`** (`veredicto`, `regla`, `codigo`, `motivo`, `evaluadoEn`), con `desde(ResultadoEvaluacion)`. Son exactamente los campos de `ultimaEvaluacion` del `ReservaDTO` (A.5). `ResultadoEvaluacion` es de C, tiene una lista y no tiene anotaciones de JPA; no lo toco. Columnas con prefijo `evaluacion_` |
| Qué hacen las evaluaciones | Combinar advertencias de cielo y de clima | `confirmar`, `dejarCondicional` y `registrarEvaluacion` guardan la evaluación como última y **reemplazan** las advertencias por las que trae. Cómo combina la reevaluación las de cielo y las de clima (C.5) y qué pasa si Open-Meteo no responde (dominio §8) se decide en la tarea 5. Decisión 0008, punto 8 |

### 4.3 Patrón State

| Decisión | Alternativas | Elegida y por qué |
|---|---|---|
| Qué se guarda | Un campo `@Transient EstadoReservaState` que se reconstruye con `@PostLoad` | Solo `estado` (el enum) en la base. El objeto de estado se obtiene en el momento con un método privado `estadoActual()`, un `switch` sobre el enum que devuelve la clase que corresponde. Las clases de estado no guardan datos, así que no hay nada que sincronizar. Si alguien agrega un valor al enum, el `switch` deja de compilar hasta que se le asigne una clase |
| Quién cambia el estado | El objeto de estado llama a un `cambiarEstado(...)` de `Reserva` visible en el paquete | **El objeto de estado decide y la entidad guarda.** Cada método de `EstadoReservaState` devuelve el estado siguiente o lanza el 409; `Reserva` lo asigna dentro de su propio método público. La única asignación de `estado` está en código privado de `Reserva`, y no hay ningún setter, ni siquiera de paquete: `ReservaService` (tarea 3) va a estar en el mismo paquete y no podría saltearse el State |
| Nada cambia si la transición es inválida | — | Cada método de `Reserva` pide primero el estado siguiente y recién después modifica datos. Si la transición es inválida, la excepción sale antes de tocar nada: la reserva queda exactamente como estaba (C.1) |
| Transiciones inválidas | Una clase abstracta `EstadoBase`; repetir el `throw` en cada clase | Métodos `default` en la interfaz que lanzan el 409, y cada clase sobrescribe solo lo que la tabla le permite. El plan nombra una **interfaz**, y así cada clase muestra justamente sus transiciones válidas. `EstadoCancelada` y `EstadoFinalizada` no sobrescriben ninguna: son finales |
| Excepción | Una excepción propia | `ConflictoException("TRANSICION_INVALIDA", mensaje)` de commons (decisión 0002): el manejador global la convierte en 409 con ProblemDetail. El mensaje dice qué se intentó y en qué estado ("No se puede cancelar una reserva FINALIZADA") |
| Estado anterior | Calcularlo de otra forma | Columna `estadoAnterior`: `pasarAReacomodo()` guarda ahí el estado que tenía, y `reasignar(...)` vuelve a él. Solo se lee al reasignar; no forma parte del `ReservaDTO` |

Operaciones por estado (todo lo que no figura da 409 `TRANSICION_INVALIDA`):

| Operación (A.6) | CONFIRMADA | CONDICIONAL | REACOMODO_PENDIENTE | CANCELADA | FINALIZADA |
|---|---|---|---|---|---|
| `confirmar(evaluacion)` | → CONFIRMADA | → CONFIRMADA | 409 | 409 | 409 |
| `dejarCondicional(evaluacion)` | → CONDICIONAL | → CONDICIONAL | 409 | 409 | 409 |
| `modificar(equipo, objeto, sitio, franja)` | sigue igual | sigue igual | 409 | 409 | 409 |
| `registrarEvaluacion(evaluacion)` | sigue igual | sigue igual | 409 | 409 | 409 |
| `pasarAReacomodo()` | → REACOMODO_PENDIENTE (anterior: CONFIRMADA) | → REACOMODO_PENDIENTE (anterior: CONDICIONAL) | 409 | 409 | 409 |
| `reasignar(nuevoEquipoId)` | 409 | 409 | → estado anterior | 409 | 409 |
| `cancelar(motivo)` | → CANCELADA con `SOCIO` o `CLIMA` | → CANCELADA con `SOCIO`, `CLIMA` o `NO_VIABLE` | → CANCELADA con `SOCIO` o `EQUIPO_NO_DISPONIBLE` | 409 | 409 |
| `finalizar(asistio, horasUso)` | → FINALIZADA | → FINALIZADA | 409 | 409 | 409 |
| `finalizarAutomaticamente()` | → FINALIZADA con cierre automático | → FINALIZADA con cierre automático | 409 | 409 | 409 |

Cómo sale cada fila de la tabla de §11 del dominio, y lo que la tabla no dice:

| Decisión | Por qué |
|---|---|
| `confirmar` y `dejarCondicional` en CONFIRMADA y CONDICIONAL | Fila "CONFIRMADA o CONDICIONAL → CONFIRMADA o CONDICIONAL" (modificación) y "CONDICIONAL → CONFIRMADA" (reevaluación). La entidad no sabe si la llamada viene de una modificación: **la reevaluación nunca llama a `dejarCondicional` sobre una CONFIRMADA**; el control queda a cargo de quien llama (decisión 0008, punto 6) |
| `modificar` y `registrarEvaluacion` solo en CONFIRMADA y CONDICIONAL | No cambian el estado, pero dependen de él: A.6 dice "solo CONFIRMADA o CONDICIONAL" para modificar, y el proceso B no evalúa las que están en REACOMODO_PENDIENTE (decisión 0008, punto 6) |
| El motivo de cancelación depende del estado | La columna "Cuándo" de la tabla asocia un motivo a cada fila. Por ejemplo, `EQUIPO_NO_DISPONIBLE` solo sale de REACOMODO_PENDIENTE, y una CONFIRMADA no se cancela por `NO_VIABLE` (su cielo ya se verificó). Si no hay equivalente, B llama a `pasarAReacomodo()` y después a `cancelar(EQUIPO_NO_DISPONIBLE)` (decisión 0008, punto 5) |
| `finalizar` desde CONDICIONAL | R12: una CONDICIONAL al llegar el turno "se usa y se cierra normalmente" |
| `finalizar(false, horas)` guarda `horasUso = null` | A.5: si `asistio` es `false`, `horasUso` se ignora (decisión 0008, punto 7) |
| `finalizarAutomaticamente()` deja `asistio` y `horasUso` en `null` | Proceso B, paso 6: sin horas ni inasistencia, porque la omisión fue del cierre y no del socio |
| `reasignar` acepta el mismo equipo | C.4: el equipo original vuelve a ser candidato si está operativo otra vez |
| REACOMODO_PENDIENTE → REACOMODO_PENDIENTE es 409 | No está en la tabla. B lo tiene en cuenta para que la reasignación sea idempotente (decisión 0008, punto 9) |
| Los plazos no los controla el State | Cancelar o modificar antes del inicio y cerrar hasta 24 h después del fin (R15) necesitan el `Clock`; los controla el servicio que llama. El State responde solo "¿se puede en este estado?" |

### 4.4 Consultas y comandos

| Decisión | Alternativas | Elegida y por qué |
|---|---|---|
| Implementaciones y perfil | `@Profile("!fake")` y borrar los fakes (decisión 0005) | `ReservaConsultasImpl` y `ReservaComandosImpl` **sin `@Profile`**, y se borran `FakeReservaConsultas` y `FakeReservaComandos`. Con `!fake` y sin fakes, con el perfil `fake` no quedaría ningún bean y `ReservaService` no arrancaría. Dependen solo de PostgreSQL, que existe también con ese perfil: mismo criterio que `AvisoServiceImpl`. Siempre hay un solo bean. **Modifica la decisión 0005**: decisión 0008, punto 2 |
| Dependencias | — | Solo `ReservaRepository` (y el `Clock` en las consultas). Ningún servicio: así no hay ciclos (plan 1) |
| `equipoTieneReservaActiva` | Traer las reservas y filtrar en Java | Una consulta JPQL que cuenta en la base: mismo equipo, estado activo (CONFIRMADA, CONDICIONAL o REACOMODO_PENDIENTE), `r.inicio < :fin and :inicio < r.fin` (la misma comparación semiabierta que `FranjaHoraria.seSuperpone`: los turnos contiguos no chocan) y `(:excluir is null or r.id <> :excluir)`. Un `id <> null` en SQL nunca es verdadero, por eso el `is null` explícito: con un método derivado (`...AndIdNot`) y `null`, nunca encontraría nada |
| `futurasActivasDeEquipo` | Turnos que todavía no terminaron (`fin > ahora`) | **`inicio > ahora`**, con `ahora` del `Clock`, ordenadas por `inicio` y después por `id` (un orden fijo hace que la reasignación sea reproducible). Un turno que ya empezó no se reasigna: si estaba en REACOMODO_PENDIENTE, R16 lo cancela. Decisión 0008, punto 3 |
| `pendientesDeCierre(finAnteriorA)` | `fin <= finAnteriorA` (C.9) | CONFIRMADA o CONDICIONAL con **`fin < finAnteriorA`**, literal de A.6, y coincide con el dominio ("terminaron hace **más de** 24 h"). C.9 dice inclusivo, pero el Anexo C dice que manda el dominio. Ordenadas por `fin` y `id`. Aviso para B: decisión 0008, punto 4 |
| `guardar` | — | `repositorio.save(reserva)`. Lo usa B para guardar lo que cambia en el cierre y la reasignación |

### 4.5 Pruebas

| Decisión | Alternativas | Elegida y por qué |
|---|---|---|
| Armar una reserva en cada estado | Asignar el estado por reflexión, o un setter solo para tests | `ReservasDePrueba`, una clase de test que llega a cada estado **usando solo los métodos públicos**: nueva (CONDICIONAL) → `confirmar` → `pasarAReacomodo` → ... Así los tests no tienen una puerta trasera que el código real no tiene |
| Transiciones | Solo casos sueltos | `ReservaEstadosTest`: un test por cada transición válida de la tabla, al menos una inválida por estado (cerrar una REACOMODO_PENDIENTE, cancelar una FINALIZADA, reasignar una CONFIRMADA), la reasignación que vuelve a CONDICIONAL, el recorrido de B sin equivalente, las horas en `null` sin asistencia y que una transición inválida no cambia nada. Además, **un test parametrizado con la matriz completa** (5 estados × 9 operaciones, más los motivos de cancelación): lo que no está en la tabla tiene que dar `TRANSICION_INVALIDA`. Es el criterio de aceptación del plan 3 ("ninguna transición fuera de la tabla es posible") escrito como test |
| Base de datos | H2 | `@DataJpaTest` con Testcontainers PostgreSQL (plan 2.1), con `PostgresDePrueba` de la tarea 1. `ReservaPersistenciaTest`: guardar y volver a leer una reserva con todos sus campos (embebidos, advertencias, enums). `ReservaConsultasImplTest`: las tres consultas con bordes (turnos contiguos 20–21 y 21–22 no se superponen, `excluirReservaId`, solo cuentan las activas, `inicio == ahora` no es futura, `fin == finAnteriorA` no está pendiente) con un `Clock` fijo |

### 4.6 Lo que no está literal en el plan

Lo que agregué o decidí sin que el dominio ni el plan lo digan con esas palabras. Si afecta a otra integrante, también está en la decisión 0008.

| Qué | Por qué se hizo | Alternativa | Paso |
|---|---|---|---|
| La reserva nace CONDICIONAL | Decisión 0008, punto 1 | Sexta clase `EstadoNueva` | 2 |
| `UltimaEvaluacion` como `record` `@Embeddable` propio | El JSON de A.5 tiene esos cinco campos y `ResultadoEvaluacion` es de C | Embeber el record de C | 2 |
| Advertencias como `Set` `EAGER` en `reserva_advertencia` | Sección 4.2 | `List`, `LAZY`, texto con comas | 2 |
| Columnas con prefijo `aviso_` y `evaluacion_` | Las dos partes embebidas tienen campos parecidos (`mensaje`, `motivo`, `fecha`) y en la tabla se lee enseguida de dónde viene cada columna | Los nombres por defecto | 2 |
| El log de `AvisoServiceImpl` dice el socio y el id de la reserva | Pendiente de la tarea 1 (decisión 0005, consecuencias de D; plan 8.4: avisos legibles en el log) | Dejarlo para más adelante | 2 |
| Los estados devuelven el estado siguiente | Sección 4.3 | `cambiarEstado` de paquete | 3 |
| El motivo de cancelación depende del estado | Decisión 0008, punto 5 | Aceptar cualquier motivo | 3 |
| `modificar` y `registrarEvaluacion` solo en CONFIRMADA y CONDICIONAL | Decisión 0008, punto 6 | Aceptarlos en cualquier estado | 3 |
| `horasUso` en `null` sin asistencia | Decisión 0008, punto 7 | Guardar las horas igual | 3 |
| Consultas y comandos sin `@Profile` y sin fakes | Decisión 0008, punto 2 (modifica la 0005) | `@Profile("!fake")` | 4 |
| "Futura" es `inicio > ahora`, con el `Clock` | Decisión 0008, punto 3 | `fin > ahora`; hora de la base | 4 |
| `fin < finAnteriorA` estricto | Decisión 0008, punto 4 | `<=` como C.9 | 4 |
| Orden de los resultados (`inicio`/`fin` y después `id`) | A.6 no fija un orden; uno fijo hace que la reasignación de B y los tests sean reproducibles | Sin orden | 4 |

Lo que se decidió al implementar (no estaba en el borrador de esta sección):

| Qué | Por qué se hizo | Alternativa | Paso |
|---|---|---|---|
| `ReservaTest`, aparte de `ReservaPersistenciaTest` | Separa lo que no necesita base (cómo nace una reserva, `getFranja()`, nulos) de lo que sí: corre en milisegundos | Probarlo todo contra PostgreSQL | 2 |
| Mensaje del 409: `No se puede <operación>: la reserva está <ESTADO>` | Un solo formato para las nueve operaciones, que dice qué se intentó y en qué estado estaba. En la cancelación con un motivo que no corresponde dice el motivo (`No se puede cancelar por NO_VIABLE: la reserva está CONFIRMADA`) | Un mensaje distinto por clase | 3 |
| La fábrica del 409 es un método `static` de la interfaz | Las clases de estado la usan para el motivo que no corresponde; un método `private` de la interfaz no se puede llamar desde las clases que la implementan | Repetir el `new ConflictoException(...)` en cada clase | 3 |
| Las clases de estado son `final` y visibles solo en el paquete | Nadie fuera de `reserva/` las necesita: se usan a través de los métodos de `Reserva` | Públicas | 3 |
| Comprobación de que los tests detectan errores | Agregué a propósito una transición que no está en la tabla (cerrar una REACOMODO_PENDIENTE) y fallaron 3 tests; cambié a `<=` los dos bordes de las consultas y fallaron los 2 tests de borde. Después lo dejé como estaba (sección 13) | Confiar en que los tests prueban lo que dicen | 3 y 4 |
| `ACTIVAS` visible en el paquete | `ReservaService` (tarea 3) cuenta las activas para R2 con el mismo conjunto: así "activa" está escrito en un solo lugar | Repetir los tres estados en cada clase | 4 |
| Las consultas reciben los estados como parámetro | La lista de estados vive en Java, en `ACTIVAS` y `SIN_CERRAR`, y no repetida dentro del texto de cada consulta | Escribir los valores del enum dentro del JPQL | 4 |
| `ReservaComandosImplTest` con Mockito | `guardar` solo delega; el mapeo contra la base ya lo prueba `ReservaPersistenciaTest` | Otro `@DataJpaTest` con su propia base | 4 |

## 5. Estructura de archivos

Rutas de código bajo `ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/` (`…/`); los tests, en el mismo paquete bajo `src/test/java/`.

| Archivo | Nuevo o modificado | Responsabilidad |
|---|---|---|
| `…/reserva/Reserva.java` | Modificado (era provisoria) | Entidad con todos los campos y los nueve métodos de A.6, que delegan en el estado actual |
| `…/reserva/UltimaEvaluacion.java` | Nuevo | `record` `@Embeddable` con el `ultimaEvaluacion` de `ReservaDTO` |
| `…/reserva/EstadoReservaState.java` | Nuevo | Interfaz del patrón State: todo da 409 por defecto |
| `…/reserva/EstadoConfirmada.java`, `EstadoCondicional.java`, `EstadoReacomodoPendiente.java`, `EstadoCancelada.java`, `EstadoFinalizada.java` | Nuevos | Una clase por estado, con las filas de la tabla de §11 que le tocan |
| `…/reserva/ReservaRepository.java` | Nuevo | `JpaRepository` con las tres consultas en JPQL |
| `…/reserva/ReservaConsultasImpl.java` | Nuevo | `ReservaConsultas` real, sin `@Profile` |
| `…/reserva/ReservaComandosImpl.java` | Nuevo | `ReservaComandos` real, sin `@Profile` |
| `…/reserva/FakeReservaConsultas.java`, `FakeReservaComandos.java` | **Borrados** | Decisión 0008, punto 2 |
| `…/aviso/AvisoServiceImpl.java` | Modificado | El log dice el socio y el id de la reserva |
| `EstadoReserva.java`, `MotivoCancelacion.java`, `ReservaConsultas.java`, `ReservaComandos.java` | Sin cambios | Los valores y las firmas de A.2 y A.6 se conservan |
| test `reserva/ReservasDePrueba.java` | Nuevo | Reservas en cualquier estado, armadas solo con métodos públicos |
| test `reserva/ReservaTest.java` | Nuevo | Cómo nace una reserva |
| test `reserva/ReservaEstadosTest.java` | Nuevo | Transiciones y la matriz completa |
| test `reserva/ReservaPersistenciaTest.java` | Nuevo | Mapeo JPA contra PostgreSQL |
| test `reserva/ReservaConsultasImplTest.java` | Nuevo | Las tres consultas con sus bordes, contra PostgreSQL |
| test `reserva/ReservaComandosImplTest.java` | Nuevo | `guardar` delega en el repositorio |
| test `aviso/AvisoServiceImplTest.java` | Modificado | Usa el constructor real de `Reserva` y revisa el socio en el log |
| test `ArranqueTest.java`, `PerfilFakeTest.java` | Modificados | Las consultas y los comandos de reservas son los reales, con y sin el perfil `fake` |
| `docs/integrantes/d/02-reserva-state.md` | Nuevo | Este documento |
| `docs/decisiones/0008-reserva-state.md` | Nuevo | Lo que el plan no define (aceptada, MR !13; modifica la 0005 en los fakes de reservas) |
| `docs/contratos/interfaces-observaciones.md` | Modificado | Fakes actualizados y "Adiciones (decisión 0008)" |

## 6. Explicación del código

- **`Reserva`.** Guarda los datos de la reserva y es el único lugar donde cambia su estado. No tiene setters: el constructor carga los datos del pedido y la deja CONDICIONAL; después, todo cambio pasa por un método de A.6. Cada método sigue el mismo patrón: (1) rechaza argumentos `null`; (2) le pide al objeto de estado el estado siguiente (`estadoActual().cancelar(motivo)`), que lanza el 409 si la operación no corresponde; (3) recién entonces asigna `estado` y cambia los datos que correspondan (motivo, equipo, horas, evaluación). Si el paso 2 falla, el 3 nunca ocurre. Los llaman: `ReservaService` (tarea 3: crear, modificar; tarea 4: cancelar), la reevaluación (tarea 5: confirmar, registrar evaluación, cancelar por NO_VIABLE, CLIMA o EQUIPO_NO_DISPONIBLE) y B (reasignación: `pasarAReacomodo`, `reasignar`, `cancelar`; cierre: `finalizar`, `finalizarAutomaticamente`).
- **`estadoActual()`** (privado). Un `switch` sobre el enum `estado` que devuelve la clase de estado que corresponde. Existe para que en la base se guarde solo el enum (plan 2.1) y el comportamiento se obtenga en el momento.
- **`guardarEvaluacion(...)`** (privado). Lo usan `confirmar`, `dejarCondicional` y `registrarEvaluacion`: guarda la `UltimaEvaluacion` y reemplaza las advertencias por las de la evaluación.
- **`EstadoReservaState`.** Un método por operación que devuelve el `EstadoReserva` siguiente. Los métodos `default` lanzan `ConflictoException("TRANSICION_INVALIDA", …)`; la fábrica `transicionInvalida(operacion, estado)` arma el mensaje. Existe para que la tabla de §11 esté en el código como "lo que cada clase sobrescribe".
- **Las cinco clases de estado.** Sin campos, solo deciden. `EstadoConfirmada` y `EstadoCondicional` sobrescriben ocho operaciones (todas menos `reasignar`) y tienen un `Set` con sus motivos de cancelación. `EstadoReacomodoPendiente` sobrescribe `reasignar` (devuelve el estado anterior que le pasa `Reserva`) y `cancelar`. `EstadoCancelada` y `EstadoFinalizada` solo dicen su `valor()`.
- **`UltimaEvaluacion.desde(resultado)`.** Copia de un `ResultadoEvaluacion` (de C) los cinco campos que van al JSON. Existe para no embeber un tipo ajeno en la entidad.
- **`ReservaRepository`.** Las tres consultas de `ReservaConsultas` en JPQL. `existeSuperpuesta` cuenta en la base en lugar de traer las reservas.
- **`ReservaConsultasImpl`.** Traduce cada método de A.6 a una consulta del repositorio con el conjunto de estados que corresponde (`ACTIVAS` o `SIN_CERRAR`) y, en `futurasActivasDeEquipo`, la hora del `Clock`. La usan A (al crear una noche, R17) y B (reasignación: equivalente libre; cierre automático: pendientes); D la va a usar en el proceso A (R17).
- **`ReservaComandosImpl`.** `guardar` = `repositorio.save`. La usa B para guardar lo que cambia en el cierre y la reasignación sin depender de `ReservaService`.
- **`AvisoServiceImpl.avisarSocio`.** Ahora la línea del log es `Aviso al socio <sub> sobre la reserva <id>: <mensaje>` (plan 8.4).

## 7. Flujo de ejecución

Esta tarea no tiene endpoints: los métodos los van a llamar los servicios de las tareas 3 a 5 y los de B. Estos son los estados y las operaciones que los conectan (la tabla de §11 del dominio):

```mermaid
stateDiagram-v2
    [*] --> CONDICIONAL: new Reserva(...)
    CONDICIONAL --> CONFIRMADA: confirmar
    CONFIRMADA --> CONDICIONAL: dejarCondicional, solo al modificar
    CONFIRMADA --> CONFIRMADA: confirmar, modificar, registrarEvaluacion
    CONDICIONAL --> CONDICIONAL: dejarCondicional, modificar, registrarEvaluacion
    CONFIRMADA --> REACOMODO_PENDIENTE: pasarAReacomodo
    CONDICIONAL --> REACOMODO_PENDIENTE: pasarAReacomodo
    REACOMODO_PENDIENTE --> CONFIRMADA: reasignar, si venía de CONFIRMADA
    REACOMODO_PENDIENTE --> CONDICIONAL: reasignar, si venía de CONDICIONAL
    CONFIRMADA --> CANCELADA: cancelar con SOCIO o CLIMA
    CONDICIONAL --> CANCELADA: cancelar con SOCIO, CLIMA o NO_VIABLE
    REACOMODO_PENDIENTE --> CANCELADA: cancelar con SOCIO o EQUIPO_NO_DISPONIBLE
    CONFIRMADA --> FINALIZADA: finalizar o finalizarAutomaticamente
    CONDICIONAL --> FINALIZADA: finalizar o finalizarAutomaticamente
    CANCELADA --> [*]
    FINALIZADA --> [*]
```

Una operación inválida (por ejemplo, el socio cancela una reserva FINALIZADA, cuando exista el endpoint de la tarea 4):

```mermaid
sequenceDiagram
    participant U as Socio (por el Gateway)
    participant S as ReservaService (tarea 4)
    participant R as Reserva
    participant E as EstadoFinalizada
    participant M as Manejador global (commons)
    U->>S: POST /api/reservas/42/cancelacion
    S->>R: cancelar(SOCIO)
    R->>R: estadoActual(): FINALIZADA → new EstadoFinalizada()
    R->>E: cancelar(SOCIO)
    E-->>R: ConflictoException TRANSICION_INVALIDA (método default)
    R-->>S: la excepción sale antes de cambiar ningún dato
    S-->>M: @Transactional hace rollback y la excepción sigue
    M-->>U: 409 ProblemDetail con codigo TRANSICION_INVALIDA
```

Recorrido de B cuando no hay equipo equivalente (proceso C, paso 6; decisión 0008, punto 5), dentro de una transacción de B:

1. `consultas.futurasActivasDeEquipo(equipoId)` devuelve las reservas futuras del equipo roto.
2. Para cada una que **no** esté ya en REACOMODO_PENDIENTE (decisión 0008, punto 9): `reserva.pasarAReacomodo()` (guarda CONFIRMADA o CONDICIONAL como estado anterior).
3. Sin equivalente: `reserva.cancelar(EQUIPO_NO_DISPONIBLE)`; con equivalente: `reserva.reasignar(nuevoEquipoId)` (vuelve al estado anterior).
4. `avisos.avisarSocio(reserva, …)` y `comandos.guardar(reserva)`.

## 8. Interacciones

- **Con otros servicios, Keycloak o APIs externas:** ninguna. Ninguna clase de esta tarea hace llamadas de red.
- **Con la base:** `ReservaRepository` lee y escribe las tablas `reserva` y `reserva_advertencia` del esquema `observaciones` (plan 2.7), con el usuario de ms-observaciones. Si la base no responde, la excepción de Spring Data sigue de largo y termina en 500 `ERROR_INTERNO` (decisión 0002): es una falla de infraestructura, no de negocio.
- **Con otros paquetes de ms-observaciones** (todos por interfaz, sin ciclos: plan 1):

  | Quién | Usa | Para qué |
  |---|---|---|
  | A (`noche/`) | `ReservaConsultas.equipoTieneReservaActiva` | R18 y R17: un equipo con reservas activas en la franja no puede ir a una noche |
  | B (`reasignacion/`) | `ReservaConsultas.equipoTieneReservaActiva`, `futurasActivasDeEquipo`; `Reserva.pasarAReacomodo`, `reasignar`, `cancelar`; `ReservaComandos.guardar` | Proceso C, paso 6, y C.4 |
  | B (`cierre/`) | `ReservaConsultas.pendientesDeCierre`; `Reserva.finalizar`, `finalizarAutomaticamente`; `ReservaComandos.guardar` | Cierre de sesión y cierre automático |
  | D (tareas 3 a 5) | `Reserva` y sus métodos; `ReservaRepository`; `ReservaConsultas` | Procesos A y B, R15 |

- **Beans que inyecta esta tarea:** `ReservaConsultasImpl` ← `ReservaRepository` y `Clock`; `ReservaComandosImpl` ← `ReservaRepository`. Ninguno inyecta un servicio.

## 9. Persistencia

**Tabla `reserva`** (la crea Hibernate con `ddl-auto: update`, plan 2.7):

| Columna | Tipo | Nula | De dónde sale |
|---|---|---|---|
| `id` | `bigint` identity | No | `@GeneratedValue(IDENTITY)` (plan 2.1) |
| `socio_id` | texto | No | `sub` del JWT |
| `categoria_socio` | texto (`INICIAL`, `PLENO`, `INVESTIGADOR`) | No | Copia al reservar (A.5) |
| `equipo_id`, `objeto_id`, `sitio_id` | `bigint` | No | Ids sin clave foránea (plan 2.1) |
| `inicio`, `fin` | `timestamp with time zone` | No | La `FranjaHoraria`, en UTC |
| `estado` | texto | No | `EstadoReserva` |
| `estado_anterior` | texto | Sí | Lo llena `pasarAReacomodo()` |
| `motivo_cancelacion` | texto | Sí | `MotivoCancelacion` |
| `cierre_automatico` | `boolean` | No | `finalizarAutomaticamente()` |
| `asistio` | `boolean` | Sí | `finalizar(...)` |
| `horas_uso` | `double precision` | Sí | `finalizar(true, horas)`; `null` sin asistencia |
| `evaluacion_veredicto`, `evaluacion_regla`, `evaluacion_codigo`, `evaluacion_motivo`, `evaluacion_evaluado_en` | texto y `timestamp with time zone` | Sí | `UltimaEvaluacion` embebida |
| `aviso_mensaje`, `aviso_fecha` | texto y `timestamp with time zone` | Sí | `Aviso` embebido (decisión 0005, punto 5) |
| `creada_en` | `timestamp with time zone` | No | `Clock` de quien la crea |

**Tabla `reserva_advertencia`** (`reserva_id`, `advertencia`): una fila por advertencia (`@ElementCollection`), con `advertencia` como texto. Se carga con la reserva (`EAGER`).

Todos los enums se guardan como texto (`EnumType.STRING`, plan 2.1). Lo comprueba `ReservaPersistenciaTest.losEnumsSeGuardanComoTexto` leyendo la fila con SQL directo.

**Consultas propias** (en `ReservaRepository`, JPQL):

| Método | Condición | Orden |
|---|---|---|
| `existeSuperpuesta` | `equipoId`, `estado in :estados`, `r.inicio < :fin and :inicio < r.fin`, `(:excluirReservaId is null or r.id <> :excluirReservaId)` | — (`count > 0`) |
| `buscarFuturasDeEquipo` | `equipoId`, `estado in :estados`, `r.inicio > :ahora` | `inicio`, `id` |
| `buscarTerminadasAntesDe` | `estado in :estados`, `r.fin < :finAnteriorA` | `fin`, `id` |

No hay índices propios: con el volumen de un club, las consultas recorren pocas filas.

## 10. Validaciones y reglas

| Regla | Dónde | Cómo |
|---|---|---|
| Tabla de transiciones (dominio §11) | `EstadoConfirmada`, `EstadoCondicional`, `EstadoReacomodoPendiente`, `EstadoCancelada`, `EstadoFinalizada`; métodos `default` de `EstadoReservaState` | Cada clase sobrescribe solo sus filas; lo demás da 409 |
| "Nadie cambia el estado a mano" (A.6, reglas del equipo regla 5) | `Reserva` | Sin setters; `estado` se asigna solo dentro de los métodos de A.6 |
| La reserva nace CONDICIONAL (dominio §8: nunca confirmar sin verificar) | Constructor de `Reserva` | Decisión 0008, punto 1 |
| Motivo de cancelación según el estado (tabla de §11) | `cancelar(...)` de las tres clases activas | Un `Set` de motivos por clase; decisión 0008, punto 5 |
| REACOMODO_PENDIENTE no se cierra ni se reasigna a mano; CANCELADA y FINALIZADA son finales | `EstadoReacomodoPendiente` (no sobrescribe `finalizar` ni `finalizarAutomaticamente`), `EstadoCancelada`, `EstadoFinalizada` | Quedan en el `default` |
| Reasignar vuelve al estado anterior | `Reserva.pasarAReacomodo()` guarda `estadoAnterior`; `EstadoReacomodoPendiente.reasignar(anterior)` lo devuelve | — |
| R12: una CONDICIONAL se cierra normalmente | `EstadoCondicional.finalizar()` | — |
| Cierre automático sin horas ni inasistencia (proceso B, paso 6) | `Reserva.finalizarAutomaticamente()` | Solo marca `cierreAutomatico` |
| Sin asistencia, las horas se ignoran (A.5) | `Reserva.finalizar(...)` | `horasUso = asistio ? horas : null`; decisión 0008, punto 7 |
| C.1: si falla, la reserva queda como estaba | Todos los métodos de `Reserva` | Piden el estado siguiente antes de tocar datos |
| R17: activa = CONFIRMADA, CONDICIONAL o REACOMODO_PENDIENTE; franja semiabierta | `ReservaConsultasImpl.ACTIVAS`; `ReservaRepository.existeSuperpuesta` | `r.inicio < :fin and :inicio < r.fin` |
| R17 al modificar: no cuenta la propia | `existeSuperpuesta` | `excluirReservaId` |
| R16: futura = el turno no empezó | `ReservaConsultasImpl.futurasActivasDeEquipo` | `inicio > ahora` con el `Clock`; decisión 0008, punto 3 |
| Proceso B, paso 6: "más de 24 h" | `ReservaConsultasImpl.pendientesDeCierre` | `fin < finAnteriorA`; decisión 0008, punto 4 |

**Lo que el State no controla, y queda a cargo de quien llama:**

- **La reevaluación nunca llama a `dejarCondicional` sobre una CONFIRMADA.** Eso vale solo al modificar (fila "Modificación por el socio" de la tabla). La entidad no puede distinguir si la llamada viene de una modificación o de la reevaluación, así que acepta `dejarCondicional` en CONFIRMADA y **el control queda a cargo de quien llama** (decisión 0008, punto 6). En la reevaluación, una CONFIRMADA solo puede quedar CONFIRMADA (`registrarEvaluacion`), cancelarse (R14) o pasar a reacomodo.
- Los plazos de R13 y R15 (anticipación, cancelar o modificar antes del inicio, cerrar hasta 24 h después del fin): necesitan el `Clock` y los controlan `ReservaService` (tareas 3 y 4) y el cierre de B.
- Decidir con el veredicto si se confirma o queda condicional (A.6, tabla de veredictos): `ReservaService` (tarea 3) y la reevaluación (tarea 5).
- Que la penalidad de R15 no se aplique al cancelar una REACOMODO_PENDIENTE o una con CLIMA_DESFAVORABLE: tarea 4 (el State solo registra el motivo `SOCIO`).

## 11. Manejo de errores

| Caso | Excepción | HTTP (manejador de commons) | `codigo` |
|---|---|---|---|
| Operación que el estado actual no acepta, o motivo de cancelación que no corresponde | `ConflictoException` de commons | 409 | `TRANSICION_INVALIDA` (A.4) |
| Argumento `null` en el constructor o en un método (error de programación) | `NullPointerException` (`Objects.requireNonNull`) | 500 | `ERROR_INTERNO` |
| La base no responde | La de Spring Data | 500 | `ERROR_INTERNO` |

Ejemplo del 409, cuando exista el endpoint de cancelación de la tarea 4 (el `type` y el `title` son los de la decisión 0002):

```json
{
  "type": "https://club-astronomico.local/errores/conflicto",
  "title": "Conflicto con el estado actual",
  "status": 409,
  "detail": "No se puede cancelar: la reserva está FINALIZADA",
  "instance": "/api/reservas/42/cancelacion",
  "codigo": "TRANSICION_INVALIDA"
}
```

Con un motivo que no corresponde el `detail` lo dice: `No se puede cancelar por NO_VIABLE: la reserva está CONFIRMADA`.

La excepción es unchecked: dentro de un método `@Transactional` del servicio que llama, hace rollback, y como el estado siguiente se calcula antes de tocar datos, el objeto en memoria tampoco cambió.

## 12. Seguridad

No aplica en esta tarea: no hay endpoints. La entidad nunca sale de un controller (plan 2.1): las tareas 3 y 4 la mapean a `ReservaDTO`. La autorización por rol (`@PreAuthorize`) y por propiedad (R15: 403 si la reserva es ajena) se implementan en la tarea 4. El campo `socioId` es el `sub` del JWT que va a comparar ese control.

## 13. Pruebas

Comando (necesita Docker Desktop corriendo, por Testcontainers):

```powershell
cd ms-observaciones
.\mvnw.cmd test                                  # todo: 255 tests
.\mvnw.cmd test "-Dtest=ReservaEstadosTest"      # solo el State, sin base
```

Resultado al cerrar la tarea: **255 tests, 0 fallos** (eran 114 antes de la tarea).

| Test | Cantidad | Tipo | Qué prueba |
|---|---|---|---|
| `ReservaTest` | 5 | Unitario | Nace CONDICIONAL con los datos del pedido y sin nada de lo que llega después; `getFranja()`; advertencias no modificables por fuera; nulos rechazados |
| `ReservaEstadosTest` | 111 | Unitario | **46 casos con nombre:** cada transición válida de la tabla, por estado (`@Nested`); al menos una inválida por estado (cerrar una REACOMODO_PENDIENTE, cancelar una FINALIZADA con su mensaje, reasignar una CONFIRMADA, cancelar otra vez una CANCELADA...); CONDICIONAL reasignada sigue CONDICIONAL; reasignar al mismo equipo; recorrido de B sin equivalente (`pasarAReacomodo` → `cancelar(EQUIPO_NO_DISPONIBLE)`); horas en `null` sin asistencia; cierre automático sin asistencia ni horas; una transición inválida no cambia ningún dato. **65 de la matriz:** 5 estados × 9 operaciones y 5 estados × 4 motivos contra la tabla copiada en el test |
| `ReservaPersistenciaTest` | 6 | `@DataJpaTest` + Testcontainers | Guardar y volver a leer (con `flush` y `clear`) una reserva nueva, con aviso, en REACOMODO_PENDIENTE con advertencias y evaluación, cancelada y finalizadas; enums como texto |
| `ReservaConsultasImplTest` | 17 | `@DataJpaTest` + Testcontainers + `Clock` fijo | Contiguas 20–21 y 21–22 no chocan; superposición parcial, igual, contenida y que contiene chocan; otro equipo no; solo las activas (5 estados); `excluirReservaId`; `inicio == ahora` no es futura e `inicio == ahora + 1 s` sí; futuras incluyen REACOMODO_PENDIENTE; orden; `fin == finAnteriorA` no está pendiente y `fin == finAnteriorA − 1 s` sí; solo CONFIRMADA y CONDICIONAL; orden |
| `ReservaComandosImplTest` | 1 | Unitario (Mockito) | `guardar` delega en el repositorio |
| `AvisoServiceImplTest` | 6 (modificado) | Unitario | Además de lo de la tarea 1, que el log dice el socio |
| `ArranqueTest` | 10 (uno nuevo) | Aplicación completa | Sin perfil `fake`, un solo bean real de `ReservaConsultas` y de `ReservaComandos` |
| `PerfilFakeTest` | 11 (dos cambiados) | Aplicación completa con perfil `fake` | Con el perfil `fake`, también un solo bean y es el real |

**Comprobé que los tests detectan errores** (y después dejé el código como estaba):

- Agregué a `EstadoReacomodoPendiente` un `finalizar()` (cerrar a mano una reserva en reacomodo, prohibido por §11): fallaron `cerrarEs409`, la matriz en `REACOMODO_PENDIENTE + FINALIZAR` y `unaTransicionInvalidaNoCambiaNada`.
- Cambié a `<=` la superposición y el borde de `pendientesDeCierre` (franja cerrada, y cierre inclusivo como C.9): fallaron `losTurnosContiguosNoSeSuperponen` y `elLimiteEsEstricto`.

**Lo que NO se probó:**

- El 409 por HTTP con su ProblemDetail: no hay endpoints en esta tarea. La conversión de `ConflictoException` a 409 la prueba commons (`ManejadorGlobalErroresTest`); el recorrido por el Gateway llega con la tarea 4.
- Dos operaciones a la vez sobre la misma reserva (sección 17).
- El uso real desde `ReservaService`, la reevaluación y el cierre y la reasignación de B: todavía no existen.

## 14. Configuración

- **Dependencias:** ninguna nueva. `spring-boot-starter-data-jpa`, Testcontainers y Mockito ya estaban en el `pom.xml` desde la tarea 1.
- **Parámetros:** ninguno nuevo y ninguno leído en esta tarea. Los de `reservas.yml` (R13, R15, cierre automático) los usan las tareas 3 a 5 y el cierre de B; el de 24 h del cierre automático lo aplica quien calcula `finAnteriorA`.
- **Base:** las tablas `reserva` y `reserva_advertencia` las crea Hibernate al arrancar (`ddl-auto: update`, plan 2.7). No hay `data.sql` de reservas: los datos de prueba de 2.8 no incluyen reservas.
- **Tests:** Docker Desktop corriendo (Testcontainers con `postgres:17`, `PostgresDePrueba` de la tarea 1) y `-Duser.timezone=UTC` en surefire (ya configurado en la tarea 1).

## 15. Integración con el resto

**Contratos que ofrece** (A.6, más las adiciones de la decisión 0008 en `docs/contratos/interfaces-observaciones.md`):

- `ReservaConsultas` (A y B), `ReservaComandos` (B) y los nueve métodos de `Reserva` (B y D), con las firmas exactas de A.6.

**Avisos para B** (decisión 0008):

- **Borde del cierre automático (punto 4).** `pendientesDeCierre(finAnteriorA)` usa `fin < finAnteriorA`, estricto como A.6 y el dominio ("más de 24 h"), y no `>=` como C.9. Si `cerrarAutomaticamente(ahora)` pasa `finAnteriorA = ahora − 24 h`, una reserva que terminó **exactamente** hace 24 h todavía no se cierra: se cierra en la vuelta siguiente. **El test del límite del cierre automático tiene que esperar eso** (23 h no actúa y 25 h sí, como dice el plan 3, siguen valiendo).
- **Motivo de cancelación según el estado (punto 5).** `EQUIPO_NO_DISPONIBLE` solo sale de REACOMODO_PENDIENTE. **Si no hay equivalente, B llama a `pasarAReacomodo()` y después a `cancelar(EQUIPO_NO_DISPONIBLE)`, en la misma transacción.** Cancelar directamente una CONFIRMADA o una CONDICIONAL con `EQUIPO_NO_DISPONIBLE` da 409. Lo muestra `ReservaEstadosTest.DesdeReacomodoPendiente.sinEquivalenteBPasaAReacomodoYDespuesCancelaPorEquipoNoDisponible`.
- **Reasignación idempotente (punto 9).** `futurasActivasDeEquipo` devuelve también las reservas que ya están en REACOMODO_PENDIENTE, y `pasarAReacomodo()` sobre una de ellas da 409. B mira `getEstado()` antes de pasarla a reacomodo.
- **Perfil `fake` (punto 2).** Con el perfil `fake`, `ReservaConsultas` y `ReservaComandos` son las reales: responden lo que hay en la base. Un test de B con ese perfil que necesite reservas tiene que crearlas.
- Una CONDICIONAL se puede cerrar normalmente (R12), y una REACOMODO_PENDIENTE no se puede cerrar (409): el cierre manual de B tiene que contemplarlo.

**Aviso para A** (punto 2): con el perfil `fake`, `ReservaConsultas` es la real.

**Para D (tareas siguientes):** `ReservaService` crea con el constructor y llama enseguida a `confirmar` o `dejarCondicional`; reusa `ReservaConsultasImpl.ACTIVAS` para contar R2; la reevaluación respeta la sección 10 (nunca `dejarCondicional` sobre una CONFIRMADA) y define cómo combina las advertencias (decisión 0008, punto 8).

**Qué NO le corresponde a esta tarea:** los endpoints y `ReservaDTO` (tareas 3 y 4), los plazos de R13 y R15, el cierre y la reasignación (B), los tipos de C y de A (se usan sin cambios) y `EstadoNoche` / `EstadoInscripcion` (A).

## 16. Relación con el enunciado

- **Patrones de diseño:** el State es uno de los tres patrones del dominio (§11 y §12, "Nivel de desafío": "3 patrones de diseño"). Resuelve un problema concreto: qué se puede hacer con una reserva depende de su estado, y con el patrón cada estado acepta solo sus transiciones, sin un `if` por estado en cada servicio.
- **Persistencia relacional con estrategia explicada:** la entidad vive en el esquema `observaciones`, guarda solo ids de otros servicios y se prueba contra PostgreSQL real.
- **APIs REST con errores coherentes:** el 409 `TRANSICION_INVALIDA` sale con el ProblemDetail de commons, igual en los tres servicios (dominio §12: "409 estado o conflicto").
- **Pruebas:** la tabla de transiciones completa y los valores límite de las consultas (turnos contiguos, `inicio == ahora`, el borde de 24 h) están como tests (plan 10.5).

## 17. Limitaciones y pendientes

- **La reevaluación y `dejarCondicional`.** La entidad acepta `dejarCondicional` sobre una CONFIRMADA porque la necesita la modificación, y no puede saber quién la llama. **La reevaluación nunca debe llamar a `dejarCondicional` sobre una CONFIRMADA**; ese control queda a cargo de quien llama (decisión 0008, punto 6). Es un riesgo conocido: un error en la tarea 5 no lo detectaría el State. Lo tiene que cubrir un test de la reevaluación.
- **Advertencias de cielo y de clima (tarea 5).** `confirmar`, `dejarCondicional` y `registrarEvaluacion` reemplazan el conjunto de advertencias y la última evaluación. C.5 recalcula por separado las de clima y la de cielo, y el dominio §8 pide mantener la última evaluación y agregar ESTADO_NO_CONFIRMADO si Open-Meteo no responde en la reevaluación. Cómo se combina se define en la tarea 5; si hace falta un método nuevo en `Reserva`, es un cambio de contrato con su propia decisión (decisión 0008, punto 8).
- **Control de concurrencia: resuelto en el documento 06 (decisión 0020).** `Reserva` tiene `@Version`: si la reevaluación y el socio cambian la misma reserva a la vez, el segundo guardado falla en lugar de pisar al primero.
- **Decisión 0008: aceptada (MR !13).** Ya no queda pendiente de ratificar. Modifica la 0005 en los fakes de reservas.
- **El log del aviso puede decir `reserva null`.** Si se avisa antes de guardar una reserva nueva, todavía no tiene id. Quien llama decide el orden (tarea 3).
- **Textos de hasta 255 caracteres.** `evaluacion_motivo` y `aviso_mensaje` usan el largo por defecto de las columnas de texto de Hibernate (255). Un motivo más largo de C, o un aviso más largo, fallaría al guardar. Si aparece el caso, se agranda la columna.
- **Sin integrar.** Nadie llama todavía a estos métodos: `ReservaService` (tareas 3 y 4), la reevaluación (tarea 5) y el cierre y la reasignación de B. El 409 por HTTP se prueba cuando exista el primer endpoint que los use.
- **Orden de las advertencias en el JSON.** `getAdvertencias()` las devuelve en el orden del enum; el `ReservaDTO` de la tarea 3 puede usar ese orden directamente.
