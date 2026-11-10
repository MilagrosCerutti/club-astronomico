# 11 · Recorrido del proceso C: cierre de sesión y reasignación
Autora: Valentina Bolaño (D) · MR: se completa al abrirlo · Revisora: Milagros Cerutti (B), autora principal del proceso C (plan 7.4) · Estado: en escritura · Rama: `docs/d-proceso-c` · Decisiones: no hay una decisión nueva (sección 4). Recorre las decisiones 0015, 0018, 0020, 0027 y 0028 · Entregable: `docs/procesos/proceso-c.md`

## 1. Objetivo funcional

Cuando termina un turno de observación pasan varias cosas en tres servicios distintos:
- el club registra cuántas horas se usó el telescopio;
- si el socio no vino, se le anota la falta;
- si el equipo se rompió, se lo saca de servicio y se reacomodan las reservas futuras que lo usaban, y también las noches públicas.

Ese recorrido es el proceso C del dominio. Lo programó B, salvo las piezas de A (ms-socios y las noches) y las de D (la reserva, los avisos y la tarea horaria).

Esta tarea no agrega funcionalidad. Escribe `docs/procesos/proceso-c.md`: un recorrido de punta a punta que otra integrante pueda leer, abrir el código y explicar en el oral sin preguntarle a nadie:

- qué pasa cuando alguien cierra una sesión a mano;
- qué pasa cuando un equipo deja de estar operativo, desde el evento de ms-equipamiento hasta la reasignación y las noches;
- qué pasa cuando nadie cierra la sesión;
- qué token viaja en cada llamada;
- qué pasa si se cae cada servicio.

Todo sale de leer el código de `develop`. Si un documento dice otra cosa que el código, manda el código, y la diferencia queda anotada en la sección 17 para su dueña.

## 2. Relación con el dominio

- **Proceso C, pasos 1 a 6** (dominio §6):
  - 1: cierre manual y su ventana (R15);
  - 2: horas de uso (R6);
  - 3: inasistencia (R4);
  - 4: daño (R7);
  - 5: evento pendiente y su reintento en ms-equipamiento;
  - 6: reasignación a un equivalente (R16, R17) y quitar el equipo de las noches (R20).
- **Proceso B, paso 1:** la reevaluación horaria revisa el equipo de las reservas futuras y, si no está operativo, llama a la misma reasignación. Es la red de seguridad del evento, y es la segunda entrada del flujo 2.
- **Proceso B, paso 6:** cierre automático 24 h después del fin, sin horas ni inasistencia (flujo 3).
- **Dominio §8:**
  - "ms-equipamiento o ms-socios no responden durante un cierre": 503, y la reserva queda como estaba;
  - "ms-observaciones no responde cuando ms-equipamiento avisa": el evento queda pendiente y se reintenta;
  - "ms-socios no responde durante una reasignación": REACOMODO_PENDIENTE, nunca se reasigna sin verificar;
  - "Consistencia en el proceso C": no hay transacción distribuida, y repetir el proceso es seguro.
- **Dominio §9:** cierran el socio dueño y el instructor; los endpoints `/internal/**` piden el rol SERVICIO.
- **Dominio §11 (State):** CONFIRMADA o CONDICIONAL → FINALIZADA, → REACOMODO_PENDIENTE → CONFIRMADA, CONDICIONAL o CANCELADA.
- **Plan:**
  - A.3: evento, horas, daño, elegibilidad, inasistencias;
  - A.5: `POST /api/reservas/{id}/cierre`;
  - A.6: `CierreService`, `ReasignacionService`, `NochePublicaService`;
  - A.7: parámetros y Resilience4j;
  - C.3: orden del cierre;
  - C.4: elección del equivalente;
  - C.9: bordes de la ventana;
  - 2.2: tokens;
  - 7.4: este recorrido.

## 3. Responsabilidad arquitectónica

- **Por qué lo escribo yo:** el plan 7.4 asigna `docs/procesos/proceso-c.md` a D, con B como revisora. Los recorridos los escribe alguien que no programó el proceso, para comprobar que se entiende desde afuera, y los revisa su autora principal.
- **De quién es cada pieza que recorre:**

| Pieza | Dueña |
|---|---|
| `cierre/` y `reasignacion/` de ms-observaciones, `TokenInterceptor` y `ClientesHttpConfig`, `EquipamientoClient`, y todo ms-equipamiento | B |
| `SociosClient` y ms-socios (inasistencias, elegibilidad, R4), `NochePublicaService` y `NocheConsultas` (R17 y R20) | A |
| `Reserva` y su State, `ReservaConsultas` y `ReservaComandos`, `AvisoService`, `ReevaluacionService` (que llama al cierre automático y a la reasignación) | D |
| El Gateway | C |

- **Qué no se toca:** esta tarea no cambia código de nadie, tampoco el mío. No corrige los documentos de otras integrantes: lo que no coincide con el código va a la sección 17 como aviso para su dueña. El README se actualiza en la D.4.

## 4. Decisiones de diseño

Son decisiones sobre cómo escribir el recorrido. No cambian ningún contrato, regla ni código, así que no llevan una decisión en `docs/decisiones/`. La próxima libre es la 0029 (sección 4.1); si hiciera falta una, se para y se consulta.

### 4.1 Lo que verifiqué en `develop` antes de empezar

| Qué | Resultado | Consecuencia |
|---|---|---|
| ¿La A.3 (R19, R20) está en `develop`? | Sí: merge 508f300, del que sale esta rama. `NochePublicaServiceImpl.quitarEquipo` aplica R20 completa: bloquea cada noche, baja el cupo, devuelve a la lista de espera o pasa a CHARLA, y avisa | El recorrido describe R20 real. No hay nada "pendiente de la A.3" |
| Documentos de B sobre `quitarEquipo` | El documento 07 de B (secciones 8, 11 y 17) y la 0018, punto 9, todavía describen la versión acotada que lanzaba "R20 no implementada" | Aviso para B en la sección 17. No se tocan |
| Numeración de decisiones | La de A se renumeró a `0028-noches-r19-r20.md` (commit 23747ae). Queda una sola 0027 (`0027-reasignacion-concurrente.md`, de B), y la próxima libre es la 0029 | Sin decisión nueva. Mi documento 10, sección 17, todavía dice que hay dos 0027: pendiente para la D.4 (sección 17) |
| `Reserva.finalizar` con `asistio: false` | `CierreSesionService.cerrar` le pasa `0` como horas, y el documento 06 de B dice que `horasUso` queda en `null`. **Confirmado en el paso 2:** `finalizar` hace `horasUso = asistio ? horasUso : null`, así que el `0` se ignora | Coinciden: no va como aviso |
| Evidencia de corridas | Documento 10, sección 13 (criterio 5, ms-socios detenido; V7) y documento 08 de B (colección del proceso C) | Es la única evidencia que se cita. Lo demás se marca "leído del código, sin probar" |

### 4.2 Decisiones

| Tema | Alternativas | Elegida y por qué |
|---|---|---|
| Dónde va cada cosa | a) Todo en `proceso-c.md`; b) el recorrido en `proceso-c.md` y el cómo lo hice en este documento | **b).** El recorrido es para quien lo lee en el oral: solo el flujo y su porqué. Lo que se verificó, lo que no coincide y lo que queda pendiente va acá, en la plantilla del plan 7.2 |
| Estructura de `proceso-c.md` | a) Por servicio; b) por flujo | **b).** Cada flujo cruza los tres servicios, y en el oral se pregunta "qué pasa cuando…", no "qué hace ms-socios". Antes de los flujos va una tabla de piezas (clase, archivo, servicio y dueña); después, los tokens, la tabla de servicios caídos y las fuentes |
| Cómo se cita el código | a) Archivo y número de línea; b) `Clase.método` con un link al archivo | **b).** Los números de línea cambian con cualquier commit, y el recorrido quedaría mal sin que nadie lo note. Con el nombre del método se encuentra igual |
| Diagramas | a) Uno solo con todo; b) uno de secuencia por flujo | **b),** como pide la tarea: cierre manual, evento y reasignación, y cierre automático. Los participantes son clases, agrupadas por servicio, para que el diagrama se pueda seguir con el código abierto |
| Entradas del flujo 2 | a) Solo el evento; b) el evento y `ReevaluacionService.revisarEquipos` | **b).** Las dos llaman a `procesarEquipoNoOperativo`. Sin la segunda no se entiende la concurrencia de la 0027: las dos tareas arrancan en el segundo 0 y pueden procesar la misma reserva a la vez |
| Tabla de servicios caídos | a) Una fila por servicio con un texto; b) una fila por servicio y una columna por flujo, más la evidencia | **b).** Lo que pasa depende del flujo: ms-socios caído da 503 en un cierre y deja pendiente una reasignación. Filas: ms-socios, ms-equipamiento, ms-observaciones y Keycloak. La base que falla después de las llamadas remotas se explica dentro del flujo 1 |
| Evidencia | a) Volver a correr el demo; b) solo las corridas ya registradas | **b),** acordado con D. Las líneas del criterio 5 (documento 10, sección 13) para ms-socios caído, y la colección del proceso C de B (documento 08) para ms-observaciones caído. Lo demás dice "leído del código, sin probar" |
| Idempotencia del reproceso | a) Repetir lo que dicen los documentos; b) comprobarla en el código | **b).** Se sigue `decidir` → `aplicar` → `ReservaComandos.guardar` con la reserva ya en REACOMODO_PENDIENTE. No se afirma que el reproceso no escriba en la base sin leer `guardar` |
| Commits | Uno al final | **Uno por paso** (cinco), con el alcance `obs-cierre`, el del paquete del proceso C (plan 6.5). El plan no tiene un alcance para `docs/procesos/` |

### 4.3 Hallazgos durante la escritura

Van a la sección 17 en el paso 5. Se anotan acá a medida que aparecen, para no perderlos:

- **Aviso para B: el texto "R20 no implementada" en tests simulados de `reasignacion/`.** Corrida de ms-observaciones del 10/11/2026 con la A.3 (1351 tests, 0 fallos): ya no aparece ninguna `UnsupportedOperationException`. Pero cuatro tests de B simulan con `doThrow` una `IllegalStateException("R20 no implementada")`:
  - `EventoEquipoControllerTest` y `EventoEquipoFlujoTest`: su stack trace sale en el log de la corrida;
  - `ReasignacionPersistenciaTest` y `ReasignacionServiceImplTest`: no dejaron traza.

  Los tests siguen siendo válidos: prueban que una falla de `quitarEquipo` da 5xx, y con la A.3 `quitarEquipo` todavía puede lanzar (0028, punto 11). Lo único viejo es el texto. No se tocan.
- **Aviso para B: el documento 08 también describe a `quitarEquipo` antes de la A.3.** En la sección 13, "Lo que NO se probó", dice que romper un equipo que está en una noche PROGRAMADA "daría 5xx hasta que A implemente R20". La sección 4.7 explica que la colección lo evita a propósito. Se suma a lo del documento 07 y la 0018 (4.1).

### 4.4 Consecuencias

- El recorrido queda atado a `develop` al 10/11/2026. Si B o A cambian el cierre, la reasignación o las noches, hay que revisarlo. Las referencias por método hacen que un cambio de nombre se note al buscar.
- Lo que el recorrido no pueda respaldar con una corrida queda dicho como lectura del código. Para el oral, eso se distingue de lo probado.
