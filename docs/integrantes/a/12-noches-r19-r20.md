# 12 · Clima de las noches (R19), equipos que se rompen (R20) y fin de la noche
Autora: Trinidad Sivoff (A) · MR: pendiente · Estado: en desarrollo · Decisiones que usa: `0017-reevaluacion-horaria.md` (puntos 2 y 4, y Pendientes), `0018-reasignacion.md` (punto 9), `0019-noche-consultas-y-quitar-equipo-acotado.md` (puntos 2 y 4), `0020-reserva-version.md` (punto 5), `0021-socios-client-fake.md`, `0024-noches-crear.md` (punto 10), `0026-noches-inscripciones.md` (puntos 1, 2, 3, 8 y 9, y Consecuencias) y `0027-noches-r19-r20.md` (propuesta)

## 1. Objetivo funcional

Las noches públicas ya se pueden crear (documento 10) y las personas se pueden inscribir (documento 11), pero una noche no cambiaba sola: nadie miraba el clima, un equipo roto seguía asignado y la noche nunca terminaba.

Con esta tarea:

- cuando faltan 24 h o menos, el sistema mira el pronóstico una vez por noche. Si el clima no acompaña, la noche pasa a charla en el salón y se avisa a los inscriptos;
- si no se puede saber el clima, la noche sigue como estaba, se avisa una sola vez que el clima no está confirmado y se vuelve a intentar en cada pasada hasta que empiece;
- si un equipo deja de funcionar, sale de la noche y el cupo baja. Los últimos confirmados que quedan afuera vuelven al principio de la lista de espera, en su orden, y se les avisa;
- si el equipo que se rompe es el último de la noche, la noche pasa a charla;
- además del aviso de ms-equipamiento, cada pasada de la reevaluación revisa los equipos de las noches, por si un aviso no llegó;
- cuando termina la franja, la noche queda FINALIZADA.

## 2. Relación con el dominio

- **Proceso B, paso 7:** la reevaluación horaria revisa los equipos de las noches PROGRAMADAS futuras y aplica R20 si alguno ya no está operativo. Después aplica R19 a las que faltan 24 h o menos y todavía no tienen el clima evaluado, y pasa a FINALIZADA las que terminaron.
- **Proceso C, paso 6:** si el equipo estaba asignado a una noche pública futura en PROGRAMADA, se aplica R20.
- **Qué es una noche "futura":** el proceso B, paso 7, y el proceso C, paso 6, dicen "futura", y el dominio no define la palabra. R20 y el proceso D, paso 5, no ponen ese límite. Esta tarea toma `fin > ahora` (`0019-noche-consultas-y-quitar-equipo-acotado.md`, punto 4), así que también alcanza a las noches en curso. **Eso va más allá de lo que dicen los procesos B y C,** y queda escrito en `0027-noches-r19-r20.md`, punto 10.
- **Proceso D, pasos 4, 5 y 6:** R19 deja la noche PROGRAMADA o la pasa a CHARLA; un equipo que deja de estar operativo aplica R20; al terminar la franja, la noche queda FINALIZADA. El pase a CHARLA a mano ya está hecho (documentos 10 y 11).
- **R7:** un daño deja el equipo FUERA_DE_SERVICIO y dispara la reducción del cupo de sus noches (R20).
- **R11:** R19 la evalúa con el umbral de viento más bajo entre los equipos asignados.
- **R17:** en CHARLA los equipos quedan libres para reservas. Ya lo resuelve `NocheConsultasImpl`, que solo cuenta las noches PROGRAMADAS.
- **R18:** en CHARLA se puede seguir inscribiendo y cancelando, con el mismo cupo. Una noche en CHARLA sigue contando para la superposición de instructores.
- **R19:** si no cumple, CHARLA en el salón, sin reprogramar, y aviso a los inscriptos. Las inscripciones y la lista de espera quedan como estaban.
- **R20:** se quita el equipo y baja el cupo. Los últimos inscriptos vuelven al principio de la lista de espera, en el mismo orden, y se les avisa. Si es el último equipo, el cupo no baja y la noche pasa a CHARLA. No se aplica a una noche en CHARLA.
- **Fallas (dominio §8):**
  - Open-Meteo no responde en R19: la noche sigue PROGRAMADA, se avisa una sola vez y se reintenta hasta que empiece. Nunca pasa a charla por falta de datos;
  - ms-equipamiento no responde en la reevaluación: "se sigue con el último estado conocido". No hay ninguno guardado, así que no se toca nada (`0017-reevaluacion-horaria.md`, punto 4).
- **Anexo C.7:** `climaEvaluado` se marca al aplicar R19, también cuando la noche pasa a CHARLA. Con Open-Meteo caído no se marca, y `avisoClimaNoConfirmado` asegura el aviso único. En R20, "los últimos" son las confirmadas de mayor `orden`. El último equipo queda registrado en la noche.
- **Anexo C.9:** "faltan 24 h o menos" es `inicio - ahora <= 24 h`, con el `Clock`.
- **Avisos (dominio §4):** avisar es guardar el aviso en la inscripción y registrarlo en el log. No hay mails.
- **Estados (dominio §6, proceso D, último párrafo):** la noche y la inscripción se modelan con enums y validaciones, sin el patrón State.
- **Permisos (dominio §9):** no aplica. Esta tarea no agrega endpoints: corre desde la reevaluación y desde el aviso de eventos, que ya tienen su seguridad.
- **Contratos:** las firmas de `NochePublicaService` (Anexo A.6), los códigos del Anexo A.4 y las claves del Anexo A.7 no cambian.

## 3. Responsabilidad arquitectónica

- **Por qué A y por qué ms-observaciones:** el plan (sección 3) le da a A el paquete `noche`, con R19, R20 y FINALIZADA. Las noches y las inscripciones están en este servicio, así que cada cambio entra en una transacción local.
- **Dónde va:** en `NochePublicaServiceImpl`, que reemplaza sus tres `UnsupportedOperationException`. Es la implementación del contrato del Anexo A.6 que llaman D y B (`0024-noches-crear.md`, punto 1).
- **Quién la llama, sin cambiar su código:**
  - `ReevaluacionService` (D), en cada pasada, a `evaluarNochesProximas` y `finalizarNochesTerminadas`;
  - `ReasignacionServiceImpl` (B), a `quitarEquipo`, después de procesar las reservas del equipo.
- **Qué se pide a otros, sin tocar su código y por flechas que ya están en el grafo del plan (sección 1):**
  - a B, el estado y el umbral de viento de cada equipo, por `EquipamientoClient.obtenerEquipo` (`N --> EQ`);
  - a C, el clima, por `EvaluadorFactibilidad.evaluarClima`, sin objeto (`N --> F`);
  - a D, avisar, por `AvisoService.avisarVisitante` (`N --> AV`), y el bean `Clock`.
- **El sitio de observación:** las noches no llevan `sitioId` y se evalúan siempre desde `reservas.sitio-por-defecto` (Anexo A.5 y Anexo C.7). La clave y su valor están en el Anexo A.7. Se lee con `@Value`, de forma **provisoria hasta que D responda** (`0027-noches-r19-r20.md`, punto 12).
- **La regla que se hereda:** ninguna llamada remota con el bloqueo de la noche tomado (`0026-noches-inscripciones.md`, punto 1). Por eso, ms-equipamiento y Open-Meteo se consultan antes de abrir la transacción.
- **Lo ajeno que cambia en este MR (D es revisora):** son solo textos que dejan de ser ciertos. No cambia código ni tests de D.
  - el comentario de `ArranqueTest` que dice que R19 todavía lanza una excepción;
  - el comentario de `ReevaluacionService` que dice que R20 como red de seguridad está pendiente;
  - `docs/contratos/interfaces-observaciones.md`, que describe a `NochePublicaService` como acotado y a la red de seguridad como pendiente;
  - una nota en la sección "Pendientes" de `0017-reevaluacion-horaria.md`, que queda resuelta.
- **B no cambia nada.** Sus tests que simulan una falla de `quitarEquipo` con un mock siguen valiendo: `quitarEquipo` puede seguir fallando.
- **Lo que no le corresponde a esta tarea:**
  - el recorrido de punta a punta del proceso D (tarea A.4);
  - decidir si un evento atrasado tiene que llegar a `quitarEquipo`, que es código de B (sección 4.4);
  - `EvaluadorFactibilidad` y las reglas del clima, que son de C.

## 4. Decisiones de diseño

Lo que el plan y el dominio no definen está en `0027-noches-r19-r20.md`.

### 4.1 Cómo es una pasada

| Tema | Alternativas | Elegida y por qué |
|---|---|---|
| Dónde va la revisión de equipos | Un método nuevo, como proponía `0017-reevaluacion-horaria.md` en Pendientes | **Dentro de `evaluarNochesProximas()`, antes de R19** (`0027-noches-r19-r20.md`, punto 1). No cambia el Anexo A.6 ni `ReevaluacionService`. El proceso B, paso 7, las pone juntas y en ese orden |
| Cuántas consultas por equipo | Una por cada noche que lo usa | **Una por equipo y por pasada** (punto 3), igual que `0017-reevaluacion-horaria.md`, punto 4. El mismo dato sirve para la revisión y para el umbral de R19, y con ms-equipamiento caído cada consulta puede tardar varios segundos en reintentos |
| Orden | R19 primero | **Equipos → R20 → volver a leer las noches → R19** (punto 3). Si R20 cambió los equipos o pasó la noche a CHARLA, R19 ya lo ve |
| Qué noches se revisan | Solo las que están por evaluarse; solo las que no empezaron (`inicio > ahora`) | **Las PROGRAMADAS con `fin > ahora`, también las que ya tienen el clima evaluado o ya empezaron** (punto 10). El proceso B, paso 7, dice "futuras" y no las limita a las 24 h previas: un equipo se puede romper después de evaluar el clima. Incluir las noches en curso **va más allá de lo que dice ese paso** (sección 2). Se hace para usar la misma definición que `quitarEquipo` (`0019-noche-consultas-y-quitar-equipo-acotado.md`, punto 4): con dos definiciones, la revisión y el aviso de ms-equipamiento tratarían distinto a la misma noche |

### 4.2 Bloqueo y transacciones

La `0026-noches-inscripciones.md` (punto 2) obliga a que R19, R20 y finalizar tomen el mismo bloqueo que inscribirse, cancelar y pasar a CHARLA, sin llamadas remotas mientras lo tienen.

| Tema | Alternativas | Elegida y por qué |
|---|---|---|
| Alcance de la transacción | `@Transactional` en todo el método | **Una transacción corta por noche, con `TransactionTemplate`** (punto 2). Con una sola, la conexión y los bloqueos quedarían tomados durante las llamadas remotas. Además, cada transacción toma una sola noche, que es lo que descarta los deadlocks (`0026-noches-inscripciones.md`, "Costos"), y si falla una noche las demás no se deshacen |
| Cómo se abre | Un bean aparte con `@Transactional` | **`TransactionTemplate`,** como B en `ReasignacionServiceImpl` y D en `0020-reserva-version.md`, punto 5. Un `@Transactional` dentro de la misma clase no funciona, porque esa llamada no pasa por el proxy. El bean aparte también serviría, pero agrega una clase |
| Cómo se leen las noches antes de la transacción | Leer los equipos después | **La consulta trae los equipos con `@EntityGraph`.** Son LAZY, `open-in-view` está apagado y acá no hay transacción: sin eso, leerlos fallaría |
| Qué se hace después de tomar el bloqueo | Confiar en lo leído antes | **Se vuelve a mirar el estado.** Mientras se consultaba, la noche pudo pasar a CHARLA a mano. Si ya no corresponde, no se hace nada, y `NochePublica` no llega a responder el 409 de `0024-noches-crear.md`, punto 10 |

### 4.3 R19

| Tema | Alternativas | Elegida y por qué |
|---|---|---|
| Ventana | Evaluar también después del inicio | **`ahora < inicio` y `inicio - ahora <= 24 h`** (punto 5). A 24 h exactas se evalúa (Anexo C.9). El dominio §8 dice que se reintenta "hasta que empiece", y a la hora exacta del inicio ya empezó, como en `0026-noches-inscripciones.md`, punto 6 |
| Umbral si un equipo no responde | Usar el de los que respondieron; avisar como con Open-Meteo | **La noche no se evalúa en esa pasada, sin marcarla ni avisar** (punto 4). Con los que respondieron, se podría aprobar un viento que el equipo faltante no tolera. El dominio §8 pide el aviso solo cuando falla Open-Meteo |
| Si cumple con `RIESGO_ROCIO` | Avisar | **Cumple, se marca y no se avisa** (punto 6). R11 dice que la humedad "solo genera la advertencia", y la noche no guarda advertencias |
| Fuera de alcance | Sin aviso | **Igual que `CLIMA_SIN_VERIFICAR`: sin marcar, con aviso único y reintento** (punto 6). A 24 h o menos solo ocurre si faltan filas del pronóstico: tampoco hay datos, y el visitante está en la misma situación |
| Después de consultar el clima | Aplicar el resultado sin comparar | **Se aplica solo si sigue PROGRAMADA, sin `climaEvaluado` y con los mismos equipos** (punto 7), con el mismo criterio que `sigueIgual` en la reasignación de B. Con un umbral viejo, la noche podría pasar a CHARLA por error. Si cambió, la pasada siguiente la evalúa de nuevo |
| A quién se avisa | También a las CANCELADA | **A CONFIRMADA y EN_ESPERA,** como en `0026-noches-inscripciones.md`, punto 9 |
| Transiciones | Setters | **Métodos de `NochePublica`.** `pasarACharla()` sigue sin marcar `climaEvaluado`, porque el pase manual no evalúa el clima: R19 hace las dos cosas |

### 4.4 R20

| Tema | Alternativas | Elegida y por qué |
|---|---|---|
| Quiénes vuelven a la lista | Renumerar la lista | **Las CONFIRMADA ordenadas por `orden`: las que pasan el cupo nuevo van a EN_ESPERA y conservan su número** (punto 8). Su `orden` es menor que el de las que ya esperaban, así que quedan adelante (Anexo C.7). Se sigue cumpliendo la regla de la que depende la promoción: si hay alguien EN_ESPERA, las CONFIRMADA son exactamente el cupo (`0026-noches-inscripciones.md`, punto 8) |
| Idempotencia | Guardar el id del evento | **La da el propio cálculo** (punto 8). La segunda vez, el equipo ya no está o la noche ya está en CHARLA, y el excedente da 0. Así no se repiten avisos. El contrato del evento ya descarta guardar su id |
| Último equipo | No avisar, como dice R20 al pie de la letra | **Se avisa a CONFIRMADA y EN_ESPERA** (punto 9). **Amplía el dominio,** con el mismo motivo que `0026-noches-inscripciones.md`, punto 9. El cupo no baja y nadie vuelve a la lista |
| Noche en curso | `inicio > ahora` | **Se aplica mientras `fin > ahora`** (punto 10), como `0019-noche-consultas-y-quitar-equipo-acotado.md`, punto 4. Va más allá de los procesos B y C, que dicen "futura" (sección 2). Con `inicio > ahora`, una noche en curso quedaría con un equipo roto sin ningún rastro. Consecuencia: una noche ya empezada puede bajar su cupo o pasar a CHARLA |
| Comprobar el equipo en `quitarEquipo` | Consultar a ms-equipamiento antes de quitarlo | **No se comprueba.** El contrato es la orden de quitarlo, y el aviso acaba de llegar de ms-equipamiento. Un evento atrasado de un equipo ya reparado también lo quitaría (sección 17). El arreglo natural está en `ReasignacionServiceImpl`, que es de B |

### 4.5 Fin de la noche

| Tema | Alternativas | Elegida y por qué |
|---|---|---|
| Borde | Esperar a que `fin < ahora` | **`fin <= ahora`** (punto 10). `FranjaHoraria` es semiabierta: una noche que termina justo ahora ya terminó, igual que en `0019-noche-consultas-y-quitar-equipo-acotado.md`, punto 4 |
| Estados | Solo PROGRAMADA | **PROGRAMADA y CHARLA** (proceso B, paso 7, y `0024-noches-crear.md`, punto 10) |
| Inscripciones al finalizar | Cerrarlas | **No cambian.** El dominio no define ningún estado para eso |

### 4.6 Si algo falla

| Tema | Alternativas | Elegida y por qué |
|---|---|---|
| Falla una noche en `quitarEquipo` | Cortar en la primera | **Se procesan todas y se lanza al final** (punto 11), como `procesarEquipoNoOperativo` de B. El evento responde 5xx, ms-equipamiento reintenta (`0018-reasignacion.md`, punto 9) y repetirlo es seguro |
| Falla una noche en R19 o al finalizar | Lanzar | **Se registra un WARN y se sigue con las demás** (punto 11). La pasada siguiente la vuelve a ver, igual que las reservas en la reevaluación |
| ms-equipamiento no responde en la revisión | Asumir que el equipo se rompió | **No se toca nada** (punto 4), como `0017-reevaluacion-horaria.md`, punto 4 |

### 4.7 Sitio y fakes

| Tema | Alternativas | Elegida y por qué |
|---|---|---|
| Sitio por defecto | Inyectar `ReservasProperties` | **`@Value("${reservas.sitio-por-defecto}")`, provisorio hasta que D responda** (punto 12). La clave es un contrato del Anexo A.7, no agrega una flecha al grafo (CLAUDE.md, regla 4) y si falta el servicio no arranca. Su costo es repetir el nombre de la clave como texto. Si D prefiere inyectar el record, cambia un solo parámetro del constructor |
| `FakeNochePublicaService` y `FakeNocheConsultas` | Borrarlos, como dice el plan (sección 2.5) | **Se mantienen** (punto 13), como en `0019-noche-consultas-y-quitar-equipo-acotado.md`, punto 2, y `0021-socios-client-fake.md`. Borrarlos obliga a cambiar `PerfilFakeTest` de D y hace correr el servicio real en los tests de B y D con perfil `fake`. Su costo es que las pruebas de R19 y R20 no pueden usar ese perfil |
