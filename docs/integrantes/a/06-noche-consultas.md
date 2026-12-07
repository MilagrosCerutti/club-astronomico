# 06 · NocheConsultas real y NochePublicaService acotado
Autora: Trinidad Sivoff (A) · MR: !32 · Estado: implementado y probado (928 tests de ms-observaciones en verde, después del merge con develop) · Decisiones que usa: 0005, 0006, 0013, 0017 y 0019 · Menciona: 0008, 0015 y 0018 (de B)

## 1. Objetivo funcional

Cuando un socio reserva un telescopio, el club tiene que controlar que ese equipo no esté asignado a una noche pública en la misma franja (R17). Hasta ahora ms-observaciones no podía hacerlo sin el perfil `fake`: no existía la implementación real de `NocheConsultas`, y un pedido que llegaba a ese control respondía 500.

Esta tarea adelanta, antes del Hito 1, las piezas de noches que necesitan las demás integrantes (decisión 0013, punto 1):

- una entidad `NochePublica` mínima, con su franja, su estado y sus equipos con el instructor de cada uno;
- `NocheConsultas` real: si un equipo o un instructor está comprometido en una noche en una franja;
- `NochePublicaService` real pero **acotado**: `quitarEquipo` avisa con una excepción si haría falta R20, y R19 y la finalización de noches todavía no están implementadas;
- sin el perfil `fake`, ms-observaciones arranca con las dos interfaces y sin `@Lazy` en ellas.

La tarea de noches completa (crear noches, inscripciones, lista de espera, R18 a R20) llega después (plan 5.4).

## 2. Relación con el dominio

- **R17 (dominio §5):** "Un equipo no puede tener, en la misma franja, dos reservas activas ni una reserva y una noche pública programada". Lo controla D en el proceso A con `equipoComprometido`. B lo usa en la reasignación, en `SelectorEquivalente` (proceso C, paso 6: el equivalente tiene que estar libre de noches programadas).
- **R18:** "un instructor no puede estar en dos noches que se superpongan", y "una noche en CHARLA también cuenta para la superposición de instructores". Es `instructorComprometido`.
- **R19:** "En CHARLA los equipos quedan libres para reservas". Por eso `equipoComprometido` cuenta solo PROGRAMADA.
- **R20:** "Si un equipo asignado a una noche deja de estar operativo, se lo quita y el cupo baja […] R20 no se aplica a una noche que ya está en CHARLA". Todavía no se aplica: `quitarEquipo` solo detecta si haría falta.
- **Proceso D, pasos 4 y 6:** la reevaluación horaria aplica R19 y marca como FINALIZADAS las noches terminadas. Todavía no están implementados.
- **Datos (dominio §4):** la noche pública tiene "franja, estado, cupo, equipos asignados y, por cada equipo, el instructor responsable (su sub y su nombre […])". Esta tarea guarda solo franja, estado, equipos y `sub` del instructor.
- **Estados (dominio §4):** PROGRAMADA, CHARLA y FINALIZADA. `EstadoNoche` ya los tenía todos y no cambió.

## 3. Responsabilidad arquitectónica

- **Por qué A:** el plan 2.6 le da a A el paquete `noche/` de ms-observaciones, y A.6 la nombra proveedora de `NocheConsultas` y `NochePublicaService`.
- **Por qué `NocheConsultas` aparte del servicio (plan 1):** reservas y noches se consultan mutuamente (R17 en los dos sentidos). Si los servicios se inyectaran entre sí, habría un ciclo y Spring Boot no arrancaría. `NocheConsultasImpl` depende solo de su repositorio, así que cualquiera puede inyectarla.
- **Lo que no le corresponde a esta tarea:**
  - crear noches, inscripciones, lista de espera, cupo y `/api/noches` (tarea de noches de A);
  - R19, R20 y la finalización de noches (tarea de noches de A);
  - el `SociosClient` real y sus `@Lazy` (otra tarea de A);
  - la reasignación, que llama a `quitarEquipo` y decide qué pasa si lanza (B, decisión 0018);
  - R20 como red de seguridad en la reevaluación (pendiente de la decisión 0017).

## 4. Decisiones de diseño

Lo que el plan no define está en la decisión 0019.

### 4.1 Entidad

| Tema | Alternativas | Elegida y por qué |
|---|---|---|
| Alcance de `NochePublica` | La entidad completa del dominio §4 | **Mínima**: `inicio`, `fin`, `estado` y los equipos. Es lo único que necesitan las consultas. La tarea de noches agrega las columnas que faltan con `ddl-auto: update`. Hoy la tabla está vacía, porque no hay forma de crear noches; si para entonces tuviera filas, agregar una columna `nullable = false` puede fallar (0019, punto 7) |
| Franja | Un `@Embeddable` con la franja | `inicio` y `fin` como columnas y `getFranja()` que arma la `FranjaHoraria`, igual que `Reserva`: la de commons no es JPA (plan 2.1). El constructor recibe una `FranjaHoraria` ya armada, así un `inicio >= fin` falla antes de crear la noche |
| Equipos de la noche | Una entidad `EquipoAsignado` con id y repositorio | **`@ElementCollection` de un `record` `@Embeddable`** en la tabla `noche_equipo` (ver abajo) |
| Equipo repetido | Restricción única `(noche_id, equipo_id)` | **El constructor lo rechaza** con `IllegalArgumentException`. Es la única forma de asignar equipos, así que cubre todos los caminos; el error sale donde se crea la noche y se prueba sin base. La restricción daría el error recién al guardar (0019, alternativas) |
| Al menos un equipo | Validarlo en el constructor | **No se valida.** El dominio no lo dice en forma explícita, y A.4 no lo nombra entre los casos de `R18_NOCHE_INVALIDA`. Queda como pregunta abierta (sección 17) |
| Noches en CHARLA o FINALIZADA para los tests | Inventar ya los métodos de transición | Un constructor de paquete que recibe el estado. Las transiciones tienen reglas (por ejemplo, pasar a CHARLA antes del inicio) que son de la tarea de noches |
| Carga de los equipos | `EAGER`, como las advertencias de `Reserva` | `LAZY` (el valor por defecto): las consultas filtran por equipo en la base y no necesitan cargarlos. Con `EAGER` habría una consulta extra por noche |

**Por qué `@ElementCollection` acá y no en `Socio` (ms-socios).** `EquipoAsignado` es un **valor sin identidad propia**: no se busca por id, no tiene repositorio y no existe fuera de su noche. Dos `EquipoAsignado` con el mismo equipo y el mismo instructor son iguales (es un `record`). Por eso vive en una tabla que depende de la noche (`noche_equipo`, con la clave foránea `noche_id`) y se borra con ella. En `Socio`, `Habilitacion` y `Suspension` son **entidades**: tienen id, su propio repositorio, se consultan solas (la vigencia de las suspensiones, las inasistencias que apuntan a la suspensión que generaron) y por eso son `@Entity` con `@ManyToOne` hacia `Socio`.

### 4.2 Consultas

| Tema | Alternativas | Elegida y por qué |
|---|---|---|
| Estados que cuentan | Los mismos para equipo e instructor | Equipo: PROGRAMADA (R17, R19). Instructor: PROGRAMADA y CHARLA (R18). FINALIZADA, ninguno (0019, punto 1). Están en dos constantes con su regla: `COMPROMETEN_EQUIPO` y `COMPROMETEN_INSTRUCTOR` |
| Superposición | En JPQL, como `ReservaRepository.existeSuperpuesta` | **`FranjaHoraria.seSuperpone` de commons.** El repositorio trae las noches del equipo o del instructor en esos estados, y `NocheConsultasImpl` pregunta si alguna se superpone. La regla de qué es superponerse queda en un solo lugar. Trae algunas filas de más, pero son pocas noches por equipo |
| Filas repetidas por el `join` | Sin `distinct` | `select distinct n … join n.equipos e`: si una noche tuviera dos filas que coinciden (por ejemplo, el mismo instructor en dos equipos, que la entidad no impide), aparece una sola vez |

### 4.3 NochePublicaService acotado

| Tema | Alternativas | Elegida y por qué |
|---|---|---|
| `quitarEquipo` sin R20 | No hacer nada | Acordado con B: no hace nada si el equipo no está en ninguna noche PROGRAMADA sin terminar, y si está, lanza `UnsupportedOperationException`. Ignorarlo dejaría una noche con un equipo roto sin rastro (0019, punto 3) |
| Qué es "futura" | `inicio > ahora`, como las reservas (0008, punto 3) | **`fin > ahora`**: la reevaluación es horaria, así que una noche ya empezada puede seguir PROGRAMADA y usar el equipo. Ante la duda, lanza (0019, punto 4) |
| R19 y el proceso D, paso 6 | No hacer nada y escribir en el log, como los fakes | Lanzan `UnsupportedOperationException` con la regla que falta en el mensaje. No esconden que falta la regla, y la reevaluación los atrapa igual (0019, punto 5) |
| Excepción | Una de commons | `UnsupportedOperationException` del JDK: es la que Java usa para "esta operación no está implementada" |

### 4.4 Perfiles y `@Lazy`

| Tema | Alternativas | Elegida y por qué |
|---|---|---|
| `@Profile` y fakes | Sin `@Profile` y sin fake, como `ReservaConsultas` (0008) | **`@Profile("!fake")`, y los fakes se quedan**, como `EquipamientoClient` (0006, punto 7). Con el perfil `fake`, D y la reasignación de B los reciben, y `PerfilFakeTest` (de D) no cambia (0019, punto 2) |
| `@Lazy` en las consumidoras | Dejarlos | Se quitan todos los de las dos interfaces: los de D (0013, punto 1, y 0017, punto 11) y, después del merge con develop, los de la reasignación de B (0018, punto 3). Solo quedan los de `SociosClient` (0019, punto 6). `@Lazy` esconde que falta un bean hasta la primera llamada; sin él, si falta, el servicio no arranca y el error se ve enseguida (sección 13, mutación M5) |

### 4.5 Pruebas

| Tema | Alternativas | Elegida y por qué |
|---|---|---|
| Consultas | Con el repositorio simulado | `@DataJpaTest` contra PostgreSQL real (plan 2.1): así se prueban juntos el JPQL, el `join` y `seSuperpone` |
| Bordes de la superposición | Un test por caso | Un test parametrizado con los siete casos (contiguas antes y después, un minuto de cruce al principio y al final, contenida, que contiene, igual), para el equipo y otro igual para el instructor |
| Borde de "futura" | — | `Clock` fijo en 23:00: `fin == ahora` no cuenta y `fin` a las 23:01 sí (reglas del equipo, regla 8) |
| Que la reevaluación siga después de la excepción | Comparar el texto de los WARN | Un spy de Mockito sobre la implementación real: se verifican las dos llamadas y que `ejecutar()` no lanza. Del log, solo que aparece `UnsupportedOperationException`. El texto de los WARN es de D y puede cambiar |

## 5. Estructura de archivos

`…/` abrevia `ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/`; los tests van en el mismo paquete bajo `src/test/java/`.

| Archivo | Nuevo o modificado | Responsabilidad |
|---|---|---|
| `…/noche/NochePublica.java` | Nuevo | La entidad mínima, con `getFranja()` y los equipos |
| `…/noche/EquipoAsignado.java` | Nuevo | `record` `@Embeddable`: `equipoId` e `instructorSub` |
| `…/noche/NochePublicaRepository.java` | Nuevo | `buscarConEquipo`, `buscarConInstructor` y `existeSinTerminarConEquipo` |
| `…/noche/NocheConsultasImpl.java` | Nuevo | `NocheConsultas` real |
| `…/noche/NochePublicaServiceImpl.java` | Nuevo | `NochePublicaService` acotado |
| `…/noche/FakeNocheConsultas.java`, `…/noche/FakeNochePublicaService.java` | Modificados | Solo el Javadoc: ya no dice que se borran (0019, punto 2) |
| `…/reserva/ReservaService.java` (D) | Modificado | Sin `@Lazy` en `NocheConsultas`; el TODO nombra solo a `SociosClient` |
| `…/reevaluacion/ReevaluacionService.java` (D) | Modificado | Sin ningún `@Lazy` ni TODO, y sin el import de `Lazy`: B ya había quitado el de `ReasignacionService` (resuelto en el merge con develop) |
| `…/reasignacion/SelectorEquivalente.java` (B) | Modificado | Sin `@Lazy` en `NocheConsultas`; el TODO nombra solo a `SociosClient` |
| `…/reasignacion/ReasignacionServiceImpl.java` (B) | Modificado | Sin `@Lazy` en `NochePublicaService`, sin su TODO ni el import; el Javadoc de la clase dice que ya no lleva `@Lazy` |
| `src/test/.../ArranqueTest.java` (D) | Modificado | Dos líneas: un `NocheConsultasImpl` y un `NochePublicaServiceImpl` sin el perfil `fake`; tres comentarios |
| `src/test/.../reasignacion/EventoSinBeansDeATest.java` (B) | Modificado | Espera 202 en lugar de 500 (sección 13) |
| `src/test/.../noche/NochePublicaPersistenciaTest.java` | Nuevo | El mapeo y las validaciones del constructor |
| `src/test/.../noche/NocheConsultasImplTest.java` | Nuevo | Estados y bordes de la superposición |
| `src/test/.../noche/NochePublicaServiceImplTest.java` | Nuevo | Los dos caminos de `quitarEquipo` y el borde de "futura" |
| `src/test/.../noche/NochesEnLaReevaluacionTest.java` | Nuevo | La reevaluación sigue aunque las noches lancen |
| `docs/decisiones/0019-noche-consultas-y-quitar-equipo-acotado.md` | Nuevo | La decisión de esta tarea |
| `docs/contratos/interfaces-observaciones.md` | Modificado | "Adiciones (decisión 0019)" y una nota en las de la 0017 |
| `docs/integrantes/a/06-noche-consultas.md` | Nuevo | Este documento |

Los tres archivos de D (`ReservaService`, `ReevaluacionService` y `ArranqueTest`) se tocan por la excepción acordada en las decisiones 0013 (punto 1) y 0017 (punto 11), acotada a los `@Lazy`, sus TODO y las líneas de `ArranqueTest`. D es revisora obligatoria del MR. `interfaces-observaciones.md` también es de D. Los tres de B (`SelectorEquivalente`, `ReasignacionServiceImpl` y `EventoSinBeansDeATest`) llegaron con el merge de develop y se tocan por la decisión 0018, punto 3: B también es revisora.

## 6. Explicación del código

**`NochePublica`**
- Entidad JPA con el estilo de `Reserva`: constructor `protected` para JPA, sin setters.
- `NochePublica(franja, equipos)`: nace PROGRAMADA. Copia la lista, así cambiar la original después no cambia la noche, y rechaza un equipo repetido.
- `getEquipos()` devuelve una copia que no se puede modificar.

**`NocheConsultasImpl`** (`@Component`, `@Profile("!fake")`)
- `equipoComprometido(equipoId, franja)`: `buscarConEquipo(equipoId, {PROGRAMADA})` y `anyMatch(noche.getFranja().seSuperpone(franja))`.
- `instructorComprometido(instructorSub, franja)`: lo mismo con `buscarConInstructor` y `{PROGRAMADA, CHARLA}`.
- Lo llaman `ReservaService.controlarSolapamiento` (D, R17) y `SelectorEquivalente.estaLibre` (B, R17 para el equipo equivalente).

**`NochePublicaServiceImpl`** (`@Service`, `@Profile("!fake")`)
- `quitarEquipo(equipoId)`: lee el `Clock` y pregunta `existeSinTerminarConEquipo(equipoId, PROGRAMADA, ahora)`. Si es `true`, lanza `UnsupportedOperationException`.
- `evaluarNochesProximas()` y `finalizarNochesTerminadas()`: lanzan siempre `UnsupportedOperationException`.
- Los dos últimos los llama `ReevaluacionService.ejecutar()` cada hora. `quitarEquipo` lo llama `ReasignacionServiceImpl.procesarEquipoNoOperativo` (B), después de procesar las reservas del equipo.

**`NochePublicaRepository`**
- `buscarConEquipo` y `buscarConInstructor`: `select distinct n from NochePublica n join n.equipos e where … and n.estado in :estados`.
- `existeSinTerminarConEquipo`: `select count(distinct n) > 0 … where e.equipoId = :equipoId and n.estado = :estado and n.fin > :ahora`.

## 7. Flujo de ejecución

R17 en el proceso A, sin el perfil `fake`:

```mermaid
sequenceDiagram
  participant R as ReservaService (D)
  participant C as NocheConsultasImpl
  participant B as PostgreSQL (esquema observaciones)
  R->>C: equipoComprometido(equipoId, franja)
  C->>B: noches PROGRAMADAS con ese equipo (join noche_equipo)
  B-->>C: lista de noches
  C->>C: alguna getFranja().seSuperpone(franja)
  alt alguna se superpone
    C-->>R: true → 409 SOLAPAMIENTO
  else ninguna
    C-->>R: false → sigue el proceso A
  end
```

La reevaluación horaria, en sus dos últimos pasos:

```mermaid
sequenceDiagram
  participant E as ReevaluacionService.ejecutar (D)
  participant N as NochePublicaServiceImpl
  E->>N: evaluarNochesProximas()
  N-->>E: UnsupportedOperationException (R19)
  E->>E: paso() la atrapa: WARN y sigue
  E->>N: finalizarNochesTerminadas()
  N-->>E: UnsupportedOperationException (proceso D, paso 6)
  E->>E: paso() la atrapa: WARN y termina la pasada
```

## 8. Interacciones

- **ms-observaciones, por dentro:**
  - D (`ReservaService`) usa `equipoComprometido` en R17, ahora sin `@Lazy`.
  - D (`ReevaluacionService`) llama a `evaluarNochesProximas` y `finalizarNochesTerminadas` cada hora, ahora sin `@Lazy`.
  - B (la reasignación, decisión 0018) usa `equipoComprometido` en `SelectorEquivalente` y `quitarEquipo` en `ReasignacionServiceImpl`, los dos sin `@Lazy` desde este MR.
- **PostgreSQL:** lee `noche_publica` y `noche_equipo`, en el esquema `observaciones`. No escribe: todavía no hay forma de crear noches.
- **Otros servicios, Keycloak y APIs externas:** ninguno.
- **Si falla la base:** la excepción de Spring Data sube a quien llama. En el proceso A, el manejador de commons responde 500 `ERROR_INTERNO`; en la reevaluación, `paso` la registra y sigue.

## 9. Persistencia

Hibernate crea las dos tablas con `ddl-auto: update` en el esquema `observaciones` (el DDL se ve en la salida de los tests):

| Tabla | Columnas | Notas |
|---|---|---|
| `noche_publica` | `id` (identity), `inicio`, `fin`, `estado` | Todas `not null`. `CHECK (estado in ('PROGRAMADA','CHARLA','FINALIZADA'))`: por eso `EstadoNoche` tiene que tener todos los estados del dominio desde ahora, porque `ddl-auto: update` no actualiza ese `CHECK` |
| `noche_equipo` | `noche_id`, `equipo_id`, `instructor_sub` | Todas `not null`. Clave foránea `noche_id` a `noche_publica`. Sin clave foránea a equipos: son de ms-equipamiento (plan 2.1) |

Las consultas propias están en la sección 6. No hay `data.sql` de noches.

## 10. Validaciones y reglas

| Regla | Dónde | Qué hace |
|---|---|---|
| R17 contra noches | `NocheConsultasImpl.equipoComprometido` | Noche PROGRAMADA que usa el equipo y se superpone |
| R18, superposición de instructores | `NocheConsultasImpl.instructorComprometido` | Noche PROGRAMADA o en CHARLA del instructor que se superpone |
| R19, CHARLA libera los equipos | `NocheConsultasImpl.COMPROMETEN_EQUIPO` | CHARLA no cuenta para el equipo |
| Superposición semiabierta | `FranjaHoraria.seSuperpone` (commons) | Los contiguos no chocan |
| R20 (acotada) | `NochePublicaServiceImpl.quitarEquipo` | Lanza si haría falta aplicarla |
| Franja válida | `FranjaHoraria` (commons) | `inicio` anterior a `fin`, los dos obligatorios |
| Equipo sin repetir en una noche | Constructor de `NochePublica` | `IllegalArgumentException` |

## 11. Manejo de errores

| Caso | Quién lo lanza | Qué pasa |
|---|---|---|
| `quitarEquipo` con una noche PROGRAMADA sin terminar | `NochePublicaServiceImpl` | `UnsupportedOperationException`. Hoy no se puede dar (sección 17). La reasignación de B la propaga: las reservas ya procesadas quedan guardadas, el evento responde 500 `ERROR_INTERNO` y ms-equipamiento reintenta (decisión 0018, punto 9) |
| R19 y el proceso D, paso 6 | `NochePublicaServiceImpl` | `UnsupportedOperationException`, siempre. `ReevaluacionService.paso` la atrapa (atrapa toda `RuntimeException`), escribe un WARN y sigue |
| Un parámetro `null` | `Objects.requireNonNull` en cada método | `NullPointerException`: es un error de programación de quien llama |
| Noche con un equipo repetido | Constructor de `NochePublica` | `IllegalArgumentException` |

**Dos WARN por hora en el compose, y es esperado.** Sin el perfil `fake`, cada pasada de la reevaluación escribe un WARN por cada paso de noches ("No se pudo evaluar las noches próximas…" y "No se pudo finalizar las noches terminadas…"), con la `UnsupportedOperationException` y su mensaje. Antes de esta tarea también había dos WARN, por el bean faltante. Desaparecen cuando la tarea de noches implemente R19 y el paso 6.

## 12. Seguridad

No aplica: no hay endpoints nuevos. `NocheConsultas` y `NochePublicaService` son beans internos de ms-observaciones; los endpoints que los usan (`POST` y `PUT` de `/api/reservas`) mantienen su seguridad.

## 13. Pruebas

**928 tests de ms-observaciones, todos en verde, después del merge con develop** (`cd ms-observaciones && ./mvnw clean test`). Antes del merge eran 829; la diferencia son los tests de la reasignación de B. Docker tiene que estar corriendo: los tests de persistencia levantan PostgreSQL 17 con Testcontainers.

| Clase | Casos | Qué prueba |
|---|---|---|
| `NocheConsultasImplTest` | 24 | `@DataJpaTest`. Los siete bordes de la superposición, para el equipo y para el instructor; CHARLA y FINALIZADA no comprometen al equipo; CHARLA sí compromete al instructor y FINALIZADA no; otro equipo u otro instructor; noche de dos equipos donde solo uno coincide (y su instructor); dos noches del mismo equipo, una lejos y otra superpuesta; sin noches |
| `NochePublicaPersistenciaTest` | 11 | Guarda y relee franja, estado y equipos; cada estado del dominio entra en el `CHECK`; la lista original y `getEquipos()` no cambian la noche; franja inválida (`inicio == fin`, `inicio > fin`) o `null`; equipos `null`; equipo repetido; `EquipoAsignado` sin equipo o sin instructor |
| `NochePublicaServiceImplTest` | 11 | `@DataJpaTest` con `Clock` fijo en 23:00. Sin noches; `fin == ahora` no cuenta; CHARLA y FINALIZADA no cuentan; otro equipo; PROGRAMADA del día siguiente lanza con "R20" y el id; `fin` a las 23:01 (ya empezada) lanza; noche de dos equipos; `null`; R19 y el paso 6 lanzan con su mensaje |
| `NochesEnLaReevaluacionTest` | 1 | `ReevaluacionService` con todo simulado salvo un spy de `NochePublicaServiceImpl`: `ejecutar()` no lanza, se llamaron los dos métodos (el segundo, después de la excepción del primero) y el log tiene `UnsupportedOperationException` |
| `ArranqueTest` (D) | 19 | Sin cambios de cantidad. `sinPerfilFakeNoHayNingunFake` exige un `NocheConsultasImpl` y un `NochePublicaServiceImpl`; `sinPerfilFakeUnaPasadaNoLanzaNada` ahora pasa por la implementación real |
| `EventoSinBeansDeATest` (B) | 1 | Ajustado después del merge: sin el perfil `fake`, un evento de equipo roto deja la reserva en REACOMODO_PENDIENTE (falta `SociosClient`) y responde **202**, porque `NocheConsultas` responde y `quitarEquipo` no encuentra noches. Antes esperaba 500, por la falta de `NochePublicaService`. Se borra cuando A integre `SociosClient` |

**Pruebas de mutación.** Se rompió el código a propósito, de a una mutación, y se corrió la suite completa con `./mvnw clean test` (829 tests, antes del merge con develop). Después de deshacer cada una, `git diff --exit-code` sobre el archivo mutado salió sin cambios.

| # | Mutación | Archivo | Qué falla |
|---|---|---|---|
| M1 | `COMPROMETEN_EQUIPO` con PROGRAMADA y CHARLA | `NocheConsultasImpl` | 1: `unaNocheQueNoEstaProgramadaNoComprometeAlEquipo[1]` (CHARLA), "Expecting value to be false but was true" |
| M2 | `anyMatch(noche -> true)` en lugar de `seSuperpone` | `NocheConsultasImpl` | 5 de `NocheConsultasImplTest`: los casos `[1]` y `[2]` (las dos franjas contiguas) del parametrizado del equipo y del instructor, y `alcanzaConQueUnaDeSusNochesSeSuperponga` |
| M3 | `n.inicio > :ahora` en lugar de `n.fin > :ahora` | `NochePublicaRepository` | 1: `NochePublicaServiceImplTest.unaNocheYaEmpezadaQueNoTerminoCuenta` |
| M4 | `@Lazy` otra vez en `NocheConsultas` | `ReservaService` (D) | Ninguno: 829 en verde (ver la nota) |
| M5 | Sin `@Component` en `NocheConsultasImpl`, sin `@Lazy` | `NocheConsultasImpl` | 26 errores en las 4 clases con contexto completo sin el perfil `fake`: `ArranqueTest` (19 de 19), `PerfilDemoTest` (3), `CatalogoPersistenciaTest` (2) y `CierreSinSociosClientTest` (2). En el log, 28 veces `No qualifying bean of type '…noche.NocheConsultas'`. `NocheConsultasImplTest` pasa, porque importa la clase con `@Import` |
| M6 | `COMPROMETEN_INSTRUCTOR` sin CHARLA | `NocheConsultasImpl` | 1: `unaNocheEnCharlaComprometeAlInstructor` |
| M7 | `quitarEquipo` sin el `if` (nunca lanza) | `NochePublicaServiceImpl` | 3: `unaNocheProgramadaFuturaLanzaPorqueR20NoEstaImplementada`, `unaNocheYaEmpezadaQueNoTerminoCuenta` y `enUnaNocheDeDosEquiposSoloCuentaParaLosSuyos` |

**Notas sobre las mutaciones:**
- **M4 y M5 van juntas.** Ningún test puede detectar que alguien vuelva a poner el `@Lazy`: si el bean existe, `@Lazy` solo inyecta un proxy que lo busca en la primera llamada, y el comportamiento es el mismo. Lo que se gana al quitarlo se ve en la M5: si falta el bean, el servicio no arranca, y el error aparece al levantarlo. Con `@Lazy`, el mismo error habría salido recién en el primer pedido, como un 500, que es lo que pasaba antes de esta tarea (decisión 0013, punto 1).
- **En la corrida de la M2 falló además `TimeoutTest.siElServicioNoContestaLaLlamadaFallaALosTresSegundos`** (de B, cliente de equipamiento): tardó 6,76 s y el test admite entre 2,5 y 4,5 s. Mide tiempo real, así que depende de la carga de la máquina. No tiene relación con la mutación: también falló una vez con el código sin mutar (paso 1, 5,01 s) y pasó en las otras corridas. Conviene que B lo sepa, porque puede fallar en un runner lento.

**No probado:**
- **El compose de punta a punta.** No se levantó con Docker Compose: no hay endpoint que use las noches de forma distinta y no hay forma de crear noches. Los dos WARN por hora de la sección 11 salen del comportamiento probado en `NochesEnLaReevaluacionTest` y `ArranqueTest`, no de haberlos visto en el log del compose.
- **R17 con una noche real por HTTP:** los tests de `ReservaService` (D) simulan `NocheConsultas`. Que el 409 salga de una noche guardada se vería en la prueba de punta a punta de la tarea de noches, cuando se puedan crear.
- **`quitarEquipo` lanzando en un flujo real:** hoy no se puede disparar.

## 14. Configuración

Sin parámetros, dependencias ni variables nuevas. `noches.yml` sigue vacío: los parámetros de R18 (visitantes por equipo, anticipación) llegan con la tarea de noches. Las tablas las crea Hibernate con el `ddl-auto: update` que ya tenía el servicio.

## 15. Integración con el resto

- **Ofrece:** `NocheConsultas` y `NochePublicaService` (A.6), con el comportamiento de "Adiciones (decisión 0019)" en `docs/contratos/interfaces-observaciones.md`.
- **Usa:** `FranjaHoraria` (commons) y el bean `Clock`.
- **Perfil `fake`:** sigue igual. D y B reciben `FakeNocheConsultas` (siempre `false`) y `FakeNochePublicaService` (solo log).
- **No le corresponde:** qué hace la reasignación con las reservas y con la excepción de `quitarEquipo` (B, decisión 0018), ni el texto de los WARN de la reevaluación (D).

## 16. Relación con el enunciado

- Las reglas de solapamiento entre reservas y noches públicas (R17), con los bordes de la superposición probados.
- Arquitectura sin ciclos entre beans: `NocheConsultas` solo depende del repositorio (plan 1).
- Persistencia con JPA contra PostgreSQL y tests con Testcontainers (plan 2.1).
- Fakes por perfil para que las integrantes trabajen en paralelo (plan 2.5).

## 17. Limitaciones y pendientes

- **R19, R20 y el proceso D, paso 6, no están implementados.** Lanzan `UnsupportedOperationException` (sección 11).
- **`quitarEquipo` hoy no se puede disparar:** no existe `POST /api/noches` y no hay noches en los datos de prueba, así que la consulta siempre da vacío.
- **Entidad mínima:** faltan `instructorNombre`, el cupo, el indicador de clima evaluado y las inscripciones.
- **R20 como red de seguridad en la reevaluación:** sigue pendiente (decisión 0017, "Pendientes").
- **`EventoSinBeansDeATest` (B) es temporal:** se borra en el MR en que A integre `SociosClient`, que es el último de los tres beans que le faltaban a la reasignación (decisión 0018, punto 3).
- **Preguntas abiertas para la tarea de noches:**
  - **¿Una noche exige al menos un equipo?** R18 dice "con equipos" y "cupo = equipos × visitantes", y R20 pasa la noche a CHARLA al quitar el último. Se puede deducir, pero no está escrito como regla, y A.4 no lo nombra en `R18_NOCHE_INVALIDA`.
  - **El orden al crear una noche.** R18 dice que "una noche creada no se modifica", así que no hay edición. Pero `instructorComprometido` (y `equipoComprometido`) no tienen un parámetro para excluir una noche, a diferencia de `equipoTieneReservaActiva`. Por eso, al crear una noche, R18 se tiene que controlar **antes de guardarla**: si se controla después, la consulta encuentra a la noche misma y da siempre `true`.
- **Un mismo instructor en dos equipos de una noche:** la entidad no lo impide. Es R18 ("un instructor tiene a cargo un solo equipo por noche"), con 422 `R18_NOCHE_INVALIDA`, y lo controla el servicio que crea la noche.
