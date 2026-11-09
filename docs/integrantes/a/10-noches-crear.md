# 10 · Crear y consultar noches
Autora: Trinidad Sivoff (A) · MR: pendiente · Estado: en desarrollo (secciones 1 a 4) · Decisiones que usa: `0005-esqueleto-ms-observaciones.md` (punto 5), `0006-clientes-http-observaciones.md`, `0019-noche-consultas-y-quitar-equipo-acotado.md`, `0020-reserva-version.md` y `0024-noches-crear.md` (propuesta) · Menciona: `0017-reevaluacion-horaria.md` y `0022-revision-integracion-b.md`

## 1. Objetivo funcional

El club organiza noches públicas de observación. Hasta ahora la noche existía en la base, pero nadie podía crearla.

Con esta tarea:

- un instructor crea una noche con su horario, los equipos y el instructor a cargo de cada uno;
- antes de crearla, el sistema comprueba que falten al menos 48 horas, que los equipos funcionen y estén libres, y que ningún instructor tenga otra noche en ese horario;
- cualquier usuario autenticado puede ver las noches;
- un instructor puede pasar una noche a charla en el salón antes de que empiece.

Las inscripciones (tarea A.2) y el clima, los equipos que se rompen y el cierre de la noche (tarea A.3) quedan para después.

## 2. Relación con el dominio

- **Proceso D, paso 1:** crear la noche. Queda PROGRAMADA con su cupo calculado.
- **Proceso D, paso 4 (solo la parte manual):** el instructor la pasa a CHARLA antes de que empiece.
- **R18:** 48 h de anticipación, equipos operativos y libres, un instructor por equipo, un solo equipo por instructor en cada noche y ningún instructor en dos noches superpuestas, también si una está en CHARLA. El cupo es equipos × visitantes por equipo.
- **R17:** el equipo no puede tener una reserva activa ni otra noche programada en esa franja.
- **R19 y R20:** esta tarea deja listos sus datos en la entidad (`climaEvaluado`, `avisoClimaNoConfirmado`, `quitarEquipo`), pero no aplica las reglas.
- **Fallas (dominio §8):** si ms-equipamiento no responde, no se crea la noche y se devuelve 503.
- **Permisos (dominio §9):** crear y pasar a CHARLA es de INSTRUCTOR; consultar es de todos.
- **Anexo C.7:** un instructor repetido en la noche es 422; dos noches superpuestas con el mismo instructor son 409.

## 3. Responsabilidad arquitectónica

- **Por qué A y por qué ms-observaciones:** el plan (sección 3) le da a A el paquete `noche`, con el proceso D. Las noches se cruzan con las reservas por R17, que están en este servicio.
- **Qué se pide a otros, sin tocar su código:**
  - a B, el estado de cada equipo, por `EquipamientoClient.obtenerEquipo`;
  - a D, si el equipo tiene reservas activas, por `ReservaConsultas.equipoTieneReservaActiva`.
- **Respeta el grafo del plan (sección 1):** `NocheService` usa esas dos flechas y `NocheConsultas`, que es de A. No inyecta `ReservaService` porque, como dice el plan, "un componente solo inyecta los beans ajenos que figuran como flecha en este grafo", y de noches a reservas la única flecha es la de `ReservaConsultas`.
- **Lo que no le corresponde a esta tarea:**
  - las inscripciones: `Inscripcion` sigue provisoria (`0005-esqueleto-ms-observaciones.md`, punto 5);
  - R19, R20, el sitio por defecto y la finalización automática;
  - `SeguridadConfig`, que es de D;
  - decidir si los fakes se borran.

## 4. Decisiones de diseño

Lo que el plan y el dominio no definen está en `0024-noches-crear.md`.

### 4.1 Los controles al crear

| Tema | Alternativas | Elegida y por qué |
|---|---|---|
| Cuándo se controla | Guardar y después controlar | **Todo antes de guardar.** `NocheConsultas` no puede excluir una noche, así que después de guardar se encontraría a sí misma (`0019-noche-consultas-y-quitar-equipo-acotado.md`, Consecuencias) |
| Orden | Primero lo remoto | **Franja → 48 h → lista de equipos → ms-equipamiento → R17 → instructor** (0024, punto 2). Lo que se decide con los datos del pedido va primero, para no llamar a otro servicio en vano |
| `fin` igual o anterior a `inicio` | 422 `R18_NOCHE_INVALIDA` | **400 `VALIDACION`, igual que una reserva** (0024, punto 5). `NocheService` arma la `FranjaHoraria` como primer paso, y commons responde con `errores: []` (`0022-revision-integracion-b.md`, punto 4). Es un dato mal formado, no una regla |
| Noche sin equipos | Aceptarla; 400 | **422 `R18_NOCHE_INVALIDA`** (0024, punto 3). El cupo se calcula con los equipos, y R20 nunca deja una noche sin ellos. Si el campo `equipos` falta, es 400: es un error de formato |
| Equipo repetido | 400 | **422 `R18_NOCHE_INVALIDA`** (0024, punto 4), igual que un instructor repetido (Anexo C.7). El constructor de la entidad lo sigue rechazando como última defensa |
| Equipo inexistente o ms-equipamiento caído | Traducirlo en el servicio | **Lo lanza el cliente de B y no se traduce:** 404 `EQUIPO_NO_ENCONTRADO` o 503 (`0006-clientes-http-observaciones.md`, punto 5) |
| Quién hace los controles | La entidad | **`NocheService`.** La entidad no conoce el `Clock`, ni otros servicios, ni los parámetros |

### 4.2 Sin transacción durante las llamadas remotas

Si `crear` tuviera `@Transactional`, la conexión a PostgreSQL quedaría tomada mientras se espera a ms-equipamiento, que con reintentos puede tardar varios segundos por equipo. Se sigue el criterio de `0020-reserva-version.md`, punto 3: controles y llamadas sin transacción, y un solo `save` al final. El `save` guarda la noche y sus equipos de forma atómica, así que si algo falla antes, la base no cambia.

### 4.3 La entidad

| Tema | Alternativas | Elegida y por qué |
|---|---|---|
| Cupo | Calcularlo cada vez | **Se guarda.** Es un dato de la noche (dominio §4). Si cambia el parámetro, las noches ya creadas conservan su cupo |
| Cambios de estado | Setters; patrón State | **Métodos de la entidad, sin setters:** `pasarACharla()`, `finalizar()` y `quitarEquipo(equipoId)`. Sin State, porque el dominio dice que "la noche y la inscripción tienen pocos estados y transiciones simples, así que, igual que el equipo, se modelan con enums y validaciones, sin el patrón State" (§6, proceso D, último párrafo) |
| `climaEvaluado` al pasar a CHARLA a mano | Marcarlo | **No se marca:** nadie evaluó el clima, y R19 solo mira noches PROGRAMADAS |
| Cuánto baja el cupo en R20 | Pasar el parámetro al método | **`cupo / cantidad de equipos`** (0024, punto 10). Da lo que aportaba cada equipo al crear la noche, aunque el parámetro haya cambiado |
| Quitar el último equipo | Sacarlo y dejar la noche sin equipos | **El equipo queda registrado, la noche pasa a CHARLA y el cupo no baja** (R20 y Anexo C.7). En CHARLA ningún equipo cuenta para R17 |
| Columnas nuevas | `@ColumnDefault` en todas | **Default solo donde el valor es cierto:** `false` en los dos booleanos. Para `cupo` e `instructor_nombre` no hay un valor correcto, y las tablas están vacías porque hasta este MR no se podían crear noches |

### 4.4 Los endpoints

| Tema | Alternativas | Elegida y por qué |
|---|---|---|
| Dónde está la lógica | Agregar métodos a `NochePublicaService` | **Una clase nueva, `NocheService`** (0024, punto 1). `NochePublicaService` es el contrato del Anexo A.6 que usan D (reevaluación) y B (reasignación), y agrandarlo cambiaría un contrato que ellas consumen. Como consecuencia, `FakeNochePublicaService` no cambia |
| Pasar a CHARLA tarde | Controlar la hora primero | **Primero el estado (409), después la hora (422)** (0024, punto 7). Una noche FINALIZADA ya empezó: con la hora primero, nunca daría 409 |
| Quién pasa a CHARLA | Solo los instructores de la noche | **Cualquier INSTRUCTOR** (dominio §9) |
| Lista | Filtros y orden por fecha | **Sin filtros y por id,** como las demás listas del proyecto (0024, punto 9) |
| `confirmadas` y `enEspera` | Omitirlos | **0 hasta la tarea A.2:** el Anexo A.5 los pide y todavía no hay inscripciones |
| Swagger | El customizer de ms-socios | **Los roles a mano en `@Operation`,** como `ReservaController`: `SwaggerConfig` es de D |
