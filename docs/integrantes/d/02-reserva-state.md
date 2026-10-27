# 02 · Reserva con patrón State
Autora: Valentina Bolaño (D) · MR: pendiente · Estado: en diseño (secciones 1 a 4) · Decisiones: `docs/decisiones/0008-reserva-state.md` · Contrato: `docs/contratos/interfaces-observaciones.md`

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

Las que no están en el dominio ni en el plan están en la decisión 0008, con estado "propuesta".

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

## 5. Estructura de archivos

Se completa al terminar la tarea (paso 5), con lo que realmente quedó.

## 6. Explicación del código

Se completa al terminar la tarea (paso 5).

## 7. Flujo de ejecución

Se completa al terminar la tarea (paso 5).

## 8. Interacciones

Se completa al terminar la tarea (paso 5).

## 9. Persistencia

Se completa al terminar la tarea (paso 5).

## 10. Validaciones y reglas

Se completa al terminar la tarea (paso 5).

## 11. Manejo de errores

Se completa al terminar la tarea (paso 5).

## 12. Seguridad

Se completa al terminar la tarea (paso 5).

## 13. Pruebas

Se completa al terminar la tarea (paso 5).

## 14. Configuración

Se completa al terminar la tarea (paso 5).

## 15. Integración con el resto

Se completa al terminar la tarea (paso 5).

## 16. Relación con el enunciado

Se completa al terminar la tarea (paso 5).

## 17. Limitaciones y pendientes

Se completa al terminar la tarea (paso 5).
