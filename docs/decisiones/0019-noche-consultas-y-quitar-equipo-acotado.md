# 0019 · NocheConsultas real y NochePublicaService acotado: lo que el plan no define

Propone: Trinidad Sivoff (A) · Fecha: 03/11/2026 · Estado: aceptada (MR !32) · Modifica: 0005, punto 6 (solo para NocheConsultas y NochePublicaService)

## Contexto

La decisión 0013 (punto 1) acordó que A adelanta `NocheConsultas` real para antes del Hito 1, en un MR separado del de `SociosClient`, y quita su `@Lazy` de `ReservaService`. La 0017 (punto 11) dejó con `@Lazy` a `NochePublicaService` en `ReevaluacionService` hasta que A integre la real. La tarea de noches completa (proceso D) llega después (plan 5.4, `H1 --> A5`). Para adelantar estas dos piezas quedan sin definir:

- qué estados de la noche cuentan para el equipo y para el instructor, si A.6 dice "noche PROGRAMADA" solo en `equipoComprometido`;
- si las reales llevan `@Profile` y si se borran los fakes, porque hay dos antecedentes distintos (0006 y 0008);
- qué hace `quitarEquipo` antes de que exista R20, y qué es una noche "futura";
- qué hacen `evaluarNochesProximas` y `finalizarNochesTerminadas` antes de que existan R19 y el proceso D, paso 6, si la reevaluación los llama cada hora.

## Decisión

1. **Estados que cuentan.**
   - `equipoComprometido`: solo PROGRAMADA. R17 habla de "una noche pública programada", y R19 dice que en CHARLA los equipos quedan libres.
   - `instructorComprometido`: PROGRAMADA y CHARLA. R18 dice que "una noche en CHARLA también cuenta para la superposición de instructores".
   - FINALIZADA no cuenta en ninguno de los dos.
   - La superposición es la de `FranjaHoraria.seSuperpone` (commons), semiabierta: una noche y un turno contiguos no chocan. El repositorio trae las noches del equipo o del instructor en esos estados, y `NocheConsultasImpl` decide con `seSuperpone`. Así la regla está en un solo lugar.
   - No cambia ninguna firma de A.6.

2. **`@Profile("!fake")` en las dos reales, y los fakes se quedan.** Se sigue la decisión 0006, punto 7, y no la 0008, punto 2: `NocheConsultasImpl` y `NochePublicaServiceImpl` llevan `@Profile("!fake")`, y `FakeNocheConsultas` y `FakeNochePublicaService` se mantienen con `@Profile("fake")`. Con ese perfil los recibe la reasignación de B, que existe con y sin el perfil (decisión 0018, punto 2). Nunca hay dos beans para la misma interfaz. `PerfilFakeTest` no cambia. Modifica, para estas dos interfaces, lo que dice la decisión 0005 (punto 6): que la dueña borra el fake en el mismo MR. Es la misma excepción que hizo la 0006 para `FakeEquipamientoClient`.

3. **`quitarEquipo` acotado, acordado con B.** Mientras R20 no esté implementada:
   - si el equipo no está en ninguna noche PROGRAMADA que todavía no terminó, no hace nada;
   - si está en alguna, lanza `UnsupportedOperationException` con un mensaje que dice que R20 todavía no está implementada y el id del equipo. Ignorarlo dejaría una noche con un equipo que no está operativo sin que nadie se entere.
   - Una noche en CHARLA no cuenta: R20 no se aplica a ella.
   - **Quién lo llama:** `ReasignacionServiceImpl.procesarEquipoNoOperativo` (B), después de procesar las reservas del equipo. Si `quitarEquipo` lanza, B propaga la excepción: las reservas ya procesadas quedan guardadas, el evento responde 500 `ERROR_INTERNO` y ms-equipamiento reintenta (decisión 0018, punto 9).
   - **Hoy no se puede disparar:** todavía no hay forma de crear noches (no existe `POST /api/noches` ni hay noches en los datos de prueba), así que la consulta siempre da vacío. La excepción es una red para el período entre que exista la creación de noches y R20.

4. **"Futura" es `fin > ahora` (la noche todavía no terminó), no `inicio > ahora`.** La reevaluación es horaria, así que una noche que ya empezó puede seguir en PROGRAMADA y usar el equipo. Ante la duda, `quitarEquipo` tiene que lanzar la excepción y no quedarse callado. Una noche con `fin == ahora` ya terminó y no cuenta; con `fin` un minuto después de ahora, cuenta. `ahora` sale del `Clock` (reglas del equipo, regla 6). Difiere a propósito de la "futura" de reservas (decisión 0008, punto 3, `inicio > ahora`).

5. **R19 y el proceso D, paso 6, lanzan `UnsupportedOperationException`.** `evaluarNochesProximas` y `finalizarNochesTerminadas` no hacen nada del dominio todavía. Lanzan la excepción, con un mensaje que nombra lo que falta, en lugar de no hacer nada en silencio. `ReevaluacionService.paso` atrapa toda `RuntimeException`, la registra como WARN y sigue con el paso siguiente (decisión 0017, punto 2). Antes de este MR pasaba lo mismo con la excepción de bean faltante. Resultado: sin el perfil `fake`, dos WARN por hora en el log, uno por cada paso de noches. Es esperado.
   - **Resuelto en `0028-noches-r19-r20.md`, puntos 1, 3, 8 y 10:** la versión acotada de los puntos 3 y 5 fue reemplazada y ya no se lanza `UnsupportedOperationException`. `quitarEquipo` aplica R20 (punto 8), `evaluarNochesProximas` revisa los equipos y aplica R19 (puntos 1 y 3), y `finalizarNochesTerminadas` termina las noches (punto 10).

6. **Se quitan todos los `@Lazy` de `NocheConsultas` y `NochePublicaService`.**
   - En archivos de D, con D como revisora: el de `NocheConsultas` en `ReservaService` (decisión 0013, punto 1) y el de `NochePublicaService` en `ReevaluacionService` (decisión 0017, punto 11).
   - En archivos de B, con B como revisora (decisión 0018, punto 3): el de `NocheConsultas` en `SelectorEquivalente` y el de `NochePublicaService` en `ReasignacionServiceImpl`. Llegaron con el merge de develop.
   - No queda ningún `@Lazy` de `ReasignacionService`: B lo quitó al integrar su real (decisión 0018, punto 2).
   - Solo quedan los de `SociosClient` (A), con su `TODO`, en `ReservaService`, `CierreSesionService` y `SelectorEquivalente`.
   - En `ArranqueTest.sinPerfilFakeNoHayNingunFake` cambian dos líneas: sin el perfil `fake` hay exactamente un `NocheConsultasImpl` y un `NochePublicaServiceImpl`.

7. **Entidad mínima.** `NochePublica` tiene solo `inicio`, `fin`, `estado` y los equipos (`EquipoAsignado`: `equipoId` e `instructorSub`, como `@ElementCollection` en la tabla `noche_equipo`). Nace PROGRAMADA. El constructor rechaza un equipo repetido, porque es la única forma de asignar equipos. Falta lo demás del dominio §4 (`instructorNombre`, cupo, indicador de clima evaluado, inscripciones), que llega con la tarea de noches y agrega esas columnas con `ddl-auto: update`. Hoy la tabla está vacía, porque no hay forma de crear noches. Si para entonces tuviera filas, agregar una columna `nullable = false` puede fallar, porque las filas existentes no tienen valor para ella.

## Alternativas

- **Que el instructor cuente solo PROGRAMADA, igual que el equipo** (punto 1): contradice R18.
- **Calcular la superposición en JPQL, como `ReservaRepository`** (punto 1): es una consulta menos, pero repite en otro lugar la regla que commons ya tiene, y un cambio en una no llegaría a la otra.
- **Sin `@Profile` y sin fake, como `ReservaConsultas` (0008)** (punto 2): las dos solo dependen de PostgreSQL. Pero con el perfil `fake` B y D trabajan con los fakes, y borrarlos obliga a cambiar `PerfilFakeTest`, que es de D. La 0006 resolvió el mismo caso dejándolos.
- **Que `quitarEquipo` no haga nada hasta tener R20** (punto 3): una noche quedaría con un equipo roto y cupo de más, sin ningún rastro.
- **"Futura" como `inicio > ahora`, igual que las reservas** (punto 4): una noche ya empezada que sigue PROGRAMADA no se detectaría.
- **Que R19 y el paso 6 no hagan nada y solo escriban en el log** (punto 5): esconde que falta la regla, y es lo que ya hacen los fakes.
- **Dejar `NochePublicaService` con `@Lazy` hasta tener R19, R20 y el paso 6** (puntos 5 y 6): `@Lazy` esconde que falta el bean, y `quitarEquipo` acotado ya tiene que existir sin el perfil `fake`.
- **Restricción única `(noche_id, equipo_id)` en la tabla** (punto 7): el error saldría recién al guardar, lejos de la causa. El constructor lo rechaza al crear la noche y se prueba sin base.

## Consecuencias

- **B:** la reasignación ya usa `NocheConsultas.equipoComprometido` (R17 para el equivalente) y `quitarEquipo` sin `@Lazy`. Con el perfil `fake` sigue recibiendo los fakes. Si `quitarEquipo` lanza, B la propaga y el evento responde 500; hoy no puede ocurrir (punto 3). En este MR, A tocó tres archivos de B, con B como revisora:
  - `SelectorEquivalente` y `ReasignacionServiceImpl`: sin los `@Lazy` de `NocheConsultas` y `NochePublicaService` (punto 6). El TODO de `SelectorEquivalente` nombra solo a `SociosClient`.
  - `EventoSinBeansDeATest`: ahora espera 202 en lugar de 500. Con las dos reales, el candidato queda libre de noches, falla `SociosClient` (la reserva queda en REACOMODO_PENDIENTE, igual que antes) y `quitarEquipo` no encuentra noches. **No se borró** porque `SociosClient` sigue sin implementación real: B escribió que A lo borra en el MR en que integra el último de los tres beans, y el último ahora es `SociosClient`.
- **D:** revisa los cambios de `ReservaService`, `ReevaluacionService` y `ArranqueTest` (punto 6). Sin el perfil `fake`, R17 contra noches ya no da 500: consulta la base. No cambia ningún test suyo, salvo dos líneas y tres comentarios de `ArranqueTest`.
- **A:** en la tarea de noches reemplaza las tres `UnsupportedOperationException` por R20, R19 y el paso 6, completa la entidad y decide si una noche exige al menos un equipo (el dominio no lo dice en forma explícita). Al crear una noche, controla R18 con `instructorComprometido` antes de guardarla: las consultas no excluyen ninguna noche, así que después la encontrarían a ella misma. R20 como red de seguridad en la reevaluación sigue pendiente (decisión 0017, "Pendientes").
- **Todas:** sin el perfil `fake`, el log del compose muestra dos WARN por hora con `UnsupportedOperationException` (punto 5). No es un error.
- En el grafo del plan 1 no hay flechas nuevas: `NocheConsultasImpl` depende solo de su repositorio, y `NochePublicaServiceImpl`, de su repositorio y del `Clock`.
