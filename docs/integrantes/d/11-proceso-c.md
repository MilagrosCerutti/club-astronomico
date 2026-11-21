# 11 · Recorrido del proceso C: cierre de sesión y reasignación
Autora: Valentina Bolaño (D) · MR: !68 · Revisora: Milagros Cerutti (B), autora principal del proceso C (plan 7.4) · Estado: escrito y verificado contra el código de `develop` (508f300). Sin corridas nuevas: la evidencia es la ya registrada. Falta la revisión de B · Rama: `docs/d-proceso-c` · Decisiones: no hay una decisión nueva (sección 4). Recorre las decisiones 0015, 0018, 0020, 0027 y 0028 · Entregable: `docs/procesos/proceso-c.md`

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

Se anotaron acá a medida que aparecían. Están todos en la sección 17, con el resto de los avisos:

- **Aviso para B: el texto "R20 no implementada" en tests simulados de `reasignacion/`.** Corrida de ms-observaciones del 10/11/2026 con la A.3 (1351 tests, 0 fallos): ya no aparece ninguna `UnsupportedOperationException`. Pero cuatro tests de B simulan con `doThrow` una `IllegalStateException("R20 no implementada")`:
  - `EventoEquipoControllerTest` y `EventoEquipoFlujoTest`: su stack trace sale en el log de la corrida;
  - `ReasignacionPersistenciaTest` y `ReasignacionServiceImplTest`: no dejaron traza.

  Los tests siguen siendo válidos: prueban que una falla de `quitarEquipo` da 5xx, y con la A.3 `quitarEquipo` todavía puede lanzar (0028, punto 11). Lo único viejo es el texto. No se tocan.
- **Aviso para B: el documento 08 también describe a `quitarEquipo` antes de la A.3.** En la sección 13, "Lo que NO se probó", dice que romper un equipo que está en una noche PROGRAMADA "daría 5xx hasta que A implemente R20". La sección 4.7 explica que la colección lo evita a propósito. Se suma a lo del documento 07 y la 0018 (4.1).

### 4.4 Consecuencias

- El recorrido queda atado a `develop` al 10/11/2026. Si B o A cambian el cierre, la reasignación o las noches, hay que revisarlo. Las referencias por método hacen que un cambio de nombre se note al buscar.
- Lo que el recorrido no pueda respaldar con una corrida queda dicho como lectura del código. Para el oral, eso se distingue de lo probado.

## 5. Estructura de archivos

| Archivo | Nuevo o modificado | Responsabilidad |
|---|---|---|
| `docs/procesos/proceso-c.md` | Nuevo | El recorrido: piezas, los tres flujos con su diagrama, los tokens, los servicios caídos y las fuentes |
| `docs/integrantes/d/11-proceso-c.md` | Nuevo | Este documento |

No se tocó código, ni el README (D.4), ni documentos o decisiones de otras integrantes, ni mi documento 10 (D.2, MR !65 ya fusionado).

Commits de la rama, en orden:
1. documento 11, secciones 1 a 4, y esqueleto;
2. flujo 1;
3. flujo 2 (incluye el arreglo de los `;` del diagrama del flujo 1);
4. flujo 3, tokens y servicios caídos;
5. este documento completo y la relectura como B.

## 6. Explicación del código

No aplica: la tarea no tiene código. Lo que hace las veces de esta sección es cómo está armado el recorrido, para quien lo use en el oral:

| Sección de `proceso-c.md` | Qué pregunta responde |
|---|---|
| Piezas | ¿Qué clase hace cada cosa, en qué servicio está y de quién es? |
| Flujo 1 (1.1 a 1.5) | ¿Qué pasa cuando alguien cierra una sesión, en qué orden y por qué ese orden? |
| Flujo 2 (2.1 a 2.9) | ¿De dónde sale el evento, cómo se entrega, cómo se elige el equivalente, qué pasa si dos corridas coinciden, qué hace R20 y por qué repetir es seguro? |
| Flujo 3 (3.1 y 3.2) | ¿Quién cierra lo que nadie cerró, y por qué no se cruza con el cierre manual? |
| Tokens | ¿Qué token lleva cada una de las siete llamadas, y por qué la reasignación nunca corre dentro del pedido de una persona? |
| Servicios caídos | ¿Qué pasa en cada flujo si cae ms-socios, ms-equipamiento, ms-observaciones o Keycloak, y qué lo prueba? |

Cada afirmación nombra la clase y el método (sección 4.2). Cada evidencia dice de dónde sale (documento y sección) o dice "leído del código".

## 7. Flujo de ejecución

No aplica a esta tarea: los flujos son el contenido del entregable. Los tres diagramas de secuencia están en `proceso-c.md`:
- **cierre manual:** persona → Gateway → `CierreController` → `CierreSesionService` → State → ms-equipamiento o ms-socios → `ReservaComandos`;
- **evento y reasignación:** `ReintentoEventosTarea` o `ReevaluacionService` → `EventoEquipoController` → `ReasignacionServiceImpl` → `SelectorEquivalente` → ms-equipamiento, base, noches y ms-socios → `quitarEquipo`;
- **cierre automático:** `ReevaluacionTarea` → `ReevaluacionService` → `CierreServiceImpl` → State → `ReservaComandos`.

## 8. Interacciones

En tiempo de ejecución, ninguna: la tarea no agrega llamadas. Con las demás integrantes:

| Con | Qué | Estado |
|---|---|---|
| B | Revisora del recorrido (plan 7.4). Recibe los avisos y las preguntas de la sección 17 | Pendiente de la revisión |
| A | Las piezas de A que recorre: `SociosClient`, ms-socios (R4), `NocheConsultas` y `quitarEquipo` (R20). Lo que dice el documento 12 de A coincide con el código. Un aviso para A y B: el caso de `quitarEquipo` con un evento atrasado. Limitación conocida; si se resuelve, sería en `ReasignacionServiceImpl` (B), no en R20 (sección 17) | A respondió el 10/11/2026 |
| C | El 500 del Gateway con ms-observaciones caído ya está avisado en el documento 10, sección 17. Acá solo se cita | — |

## 9. Persistencia

No aplica: no hay entidades, tablas ni consultas nuevas. El recorrido describe las transacciones que ya existen: ninguna en el cierre manual, una por reserva en la reasignación y en el cierre automático, y una por noche con bloqueo en R20.

## 10. Validaciones y reglas

Dónde está cada regla del proceso C en el código, y dónde la explica el recorrido:

| Regla | Clase y método | Sección de `proceso-c.md` |
|---|---|---|
| Cierran el dueño o un instructor (§9); `asistio: false` solo el instructor (C.3) | `CierreController.cerrar` (`@PreAuthorize`) y `CierreSesionService.cerrar` | 1.2 y 1.3 |
| R15: ventana `inicio <= ahora <= fin + 24 h` | `CierreSesionService.controlarVentana` | 1.3 |
| Tope de horas (decisión 0015) | `CierreSesionService.controlarTopeDeHoras` | 1.3 |
| Qué estados se cierran (§11) | `EstadoConfirmada`, `EstadoCondicional` y el `default` de `EstadoReservaState` | 1.3 |
| Llamadas remotas antes de guardar (C.3) | `CierreSesionService.cerrar` | 1.4 y 1.5 |
| R6 | `Equipo.registrarHoras` (ms-equipamiento) | 1.4 |
| R4 | `InasistenciaService.registrar` (ms-socios) | 1.4 |
| R7 | `Equipo.reportarDanio` y `DanioService.reportarEnCierre` (ms-equipamiento) | 1.4 |
| Evento en la misma transacción (proceso C, paso 5) | `EventoService.registrar` (`MANDATORY`) | 2.1 |
| Reintento del evento (§8) | `ReintentoEventosTarea.entregarPendientes` | 2.2 |
| No reasignar ni cancelar sin datos (§8) | `ReasignacionServiceImpl.decidir` | 2.4 |
| C.4: el equivalente | `SelectorEquivalente.elegir` | 2.5 |
| R17 | `ReservaConsultas.equipoTieneReservaActiva` y `NocheConsultas.equipoComprometido` | 2.5 |
| Un conflicto de versión ya resuelto no es una falla (0027) | `ReasignacionServiceImpl.laResolvioOtraCorrida` | 2.6 |
| R20 | `NochePublicaServiceImpl.quitarEquipo` y `NochePublica.quitarEquipo` | 2.7 |
| R16 al llegar el turno | `ReevaluadorReserva.cancelarReacomodoVencido` | 2.8 |
| Cierre automático, `fin < ahora - 24 h` (0008, punto 4) | `CierreServiceImpl.cerrarAutomaticamente` y `ReservaConsultasImpl.pendientesDeCierre` | 3.2 |

## 11. Manejo de errores

No aplica como código. Los errores del proceso están en tres tablas de `proceso-c.md`:
- "Errores de este flujo" (flujo 1), con un caso por código HTTP y si cambió algo;
- "Qué responde" (flujo 2, 2.4), con cuándo el evento recibe 202 y cuándo 500;
- "Qué pasa si cae cada servicio".

## 12. Seguridad

No cambia nada. El recorrido explica la seguridad que ya existe, en "Qué token viaja en cada llamada":
- el Gateway y cada servicio validan el JWT;
- `TokenInterceptor` reenvía el JWT de la persona solo en los `GET` y usa el de `club-servicio` en todo lo demás;
- los `POST` de `/internal/**` piden SERVICIO;
- la reasignación no corre dentro del pedido de una persona, porque ms-socios le daría 403 a un socio que consulta a otro (decisión 0015, punto 13).

## 13. Pruebas

Es una tarea de documentación: lo que se "prueba" es que cada afirmación coincida con el código.

**Verificación contra el código** (`develop`, 508f300). Cada afirmación del recorrido se leyó en su clase antes de escribirla. Las que más pesan:
- `Reserva.finalizar`, `pasarAReacomodo`, `reasignar`, `cancelar` y `finalizarAutomaticamente`, y los `Estado…` del State;
- `ReservaComandosImpl.guardar` (un `save`) y las consultas de `ReservaConsultasImpl` y `ReservaRepository`. Lo importante: `futurasActivasDeEquipo` incluye REACOMODO_PENDIENTE, y eso es lo que hace que el reproceso la vuelva a ver;
- `TokenInterceptor`, `ClientesHttpConfig`, `clientes.yml` y `ClienteObservacionesConfig`;
- en ms-socios, `InasistenciaService`, `SocioRepository.buscarParaActualizar` (`PESSIMISTIC_WRITE`), el `@PreAuthorize` de la elegibilidad y los parámetros de R4;
- en ms-equipamiento, `EventoService`, `ReintentoEventosTarea`, `EventoPendiente` (`marcarEntregado` y `registrarFallo` suman un intento), `EquipoService` y `DanioService`;
- la ruta del Gateway y la `SeguridadConfig` de los dos;
- `accessTokenLifespan` (300 s) en el realm.

**Suite de ms-observaciones con la A.3** (10/11/2026, rama `test/d-proceso-b-e2e` llevada a 508f300, el mismo commit del que sale esta rama): **1351 tests, 0 fallos, 0 errores, 0 omitidos.** Ninguna `UnsupportedOperationException` en el log. Se corrió para responder si quedaba algún rastro de la versión acotada de `quitarEquipo` (sección 17).

**Diagramas Mermaid:** revisé a mano que no quedara ningún `;` adentro, porque en un diagrama de secuencia corta la línea (había tres en el del flujo 1, arreglados en el paso 3) y que los links internos apuntaran a títulos que existen. **No los vi dibujados:** se ven en el visor de GitLab al abrir el MR.

**Relectura como B (paso 5).** Lo que no se entendía sin preguntar, y cómo quedó:

| Marca | Dónde | Cómo quedó |
|---|---|---|
| "Hasta unos 33,5 s por llamada": de dónde sale | 1.5 | Se explica: con el contenedor detenido son unos 3,5 s, y 33,5 s es el máximo teórico con el token. Cita el documento 05 de B, que hace la cuenta (no el 06) |
| "Los dos crons en el segundo 0": ¿y fuera del demo? | 2.6 | Se agrega que fuera del demo coinciden una vez por hora, en el minuto 0 |
| El diagrama del flujo 2 parecía aplicar siempre | Diagrama 2 | La nota dice "aplicar, salvo con NO_TOCAR" |
| "`asistio` y `horasUso` quedan en `null`" en el automático: parecía que el método los borraba | 3.2 | Dice que no los toca, y que siguen en `null` porque nadie cerró |
| Con Keycloak caído, "los `GET` reenvían el JWT": ¿cómo llega un evento sin token? | Tabla de caídos | Se aclara: solo si ms-equipamiento todavía tenía un token guardado |
| "Sin el stack" | Tabla de caídos | "Dentro del servicio, sin levantar el sistema" |
| ms-socios caído: ¿los 3,5 s valen siempre? | "Si cae ms-socios", paso 2 | Se precisa: con el contenedor detenido, por reserva con un candidato libre (documento 05 de B, fila "contenedor detenido") |
| Las líneas de ms-equipamiento estaban resumidas | "Si cae ms-socios" | Se reemplazan por las completas que transcribió D, con una nota de cómo leerlas y la fuente aclarada en "Fuentes" |

Las preguntas que solo B puede contestar quedaron en la sección 17.

**Lo que NO se hizo:**
- **Ninguna corrida nueva del demo** (decisión de la sección 4.2): todo lo que no tiene una corrida registrada dice "leído del código" o "con tests dentro del servicio".
- **No se corrieron los tests de ms-equipamiento ni de ms-socios.** Se citan por nombre, de los documentos de sus dueñas.

## 14. Configuración

Sin cambios. Valores que cita el recorrido, todos leídos de su archivo:

| Valor | Archivo |
|---|---|
| `reservas.cierre-automatico-horas: 24`; `reevaluacion.cron` `0 0 * * * *`, y `0 * * * * *` en `demo` | `ms-observaciones/…/reservas.yml` |
| Reintentos (4 intentos, 0,5, 1 y 2 s) y circuito (ventana 10, 50 %, 30 s abierto) | `ms-observaciones/…/clientes.yml` |
| Timeouts de 3 s, también del pedido del token | `ClientesHttpConfig` (ms-observaciones) y `ClienteObservacionesConfig` (ms-equipamiento) |
| `eventos.reintento.cron: 0 */1 * * * *` | `ms-equipamiento/…/application.yml` |
| R4: `ventana-dias: 90`, `limite: 3`, `suspension.dias: 30` | `ms-socios/…/application.yml` |
| `accessTokenLifespan: 300` | `infra/keycloak/realm-club.json` |

## 15. Integración con el resto

- **Usa:** el dominio v4, el plan v2, las decisiones 0003, 0006, 0008, 0015, 0017, 0018, 0020, 0027 y 0028, los documentos de B (04, 05, 06, 07, 08 y 12), de A (02 y 12) y los míos (05 y 10), y el código de los tres servicios y del Gateway.
- **Ofrece:** `docs/procesos/proceso-c.md`, para que cualquiera del equipo explique el proceso C en el oral. El README lo enlaza en la D.4.
- **No le corresponde:** corregir los documentos de B ni mi documento 10, cambiar código para resolver lo que el recorrido muestra (el reenvío del evento con ms-socios caído, el caso abierto de `quitarEquipo`) ni decidir esos ajustes. Todo eso queda en la sección 17.

## 16. Relación con el enunciado

- **Documentación general del plan 7.4:** el recorrido de un proceso lo escribe alguien que no lo programó, y lo revisa su autora principal.
- **Proceso que cruza servicios:** el proceso C coordina ms-observaciones, ms-equipamiento y ms-socios, con consistencia eventual (evento pendiente y reintento) explicada paso a paso.
- **Tolerancia a fallas:** qué pasa si cae cada servicio, con evidencia o dicho como lectura del código.
- **Seguridad con Keycloak:** qué token viaja en cada llamada y por qué.
- **Patrón State:** todas las transiciones del proceso pasan por los métodos de `Reserva`.
- **Defensa:** el enunciado exige poder explicar el sistema sin ayuda. Este documento es el ensayo para el proceso C.

## 17. Limitaciones y pendientes

**Avisos para B: documentos y tests que siguen describiendo `quitarEquipo` antes de la A.3.** Con la A.3 en `develop` (508f300), `quitarEquipo` aplica R20 completa y solo lanza si falla una noche (0028, punto 11). No toqué nada:
- **documento 07:**
  - sección 8, fila de `NochePublicaService.quitarEquipo`: "versión acotada del MR !32";
  - sección 11, fila "Falla `quitarEquipo` (incluida la "R20 no implementada" de A)", con `UnsupportedOperationException`;
  - sección 17: "da 5xx hasta que exista R20";
- **0018:** el punto 9, última viñeta ("La versión de `quitarEquipo` que integra A es acotada…"), y en Consecuencias, "Con la versión acotada de A, un equipo en una noche PROGRAMADA … da 5xx hasta que exista R20";
- **documento 08:** sección 13, "Lo que NO se probó": "daría 5xx hasta que A implemente R20";
- **tests de `reasignacion/`:** `EventoEquipoControllerTest`, `EventoEquipoFlujoTest`, `ReasignacionPersistenciaTest` y `ReasignacionServiceImplTest` simulan una falla de `quitarEquipo` con `IllegalStateException("R20 no implementada")`. Los tests valen, porque `quitarEquipo` todavía puede lanzar; solo el texto quedó viejo. En la corrida del 10/11 los dos primeros dejan ese stack trace en el log.

**Preguntas para B, de la relectura** (no las puedo contestar leyendo el código):
1. **El reenvío del evento con ms-socios caído.** ¿Confirmás la lectura del circuit breaker (abierto 30 s, semiabierto en cada tanda del segundo 0)? ¿Querés evaluar alguno de los tres ajustes del documento 10, sección 17? El recorrido los menciona sin elegir ninguno.
2. **El conflicto de versión en el cierre automático** sigue como WARN con stack trace (pendiente opcional de tu documento 06, sección 17). El recorrido lo describe así; si lo cambiás, hay que actualizar 3.2.

**Aviso para A y B: el caso de `quitarEquipo` con un evento atrasado. A respondió el 10/11/2026: queda como limitación conocida.**
- **Qué pasa:** `ReasignacionServiceImpl.procesarEquipoNoOperativo` llama a `quitarEquipo` aunque el equipo ya haya vuelto a estar operativo. Con las reservas no pasa nada (`NO_TOCAR`), pero un evento atrasado de un equipo ya reparado lo saca de la noche, sin vuelta atrás.
- **Por qué es compartido:** lo detectó A, en su decisión 0028 (Consecuencias, "Queda para hablar con B"). R20 es de A, y el lugar para filtrarlo es de B.
- **La respuesta de A:** limitación conocida. Si se resuelve, sería en `ReasignacionServiceImpl` (B), no en R20 (0028, Alternativas, "Comprobar el equipo en `quitarEquipo`"; documento 12 de A, secciones 4.4 y 17). En la 0028, A decidió que `quitarEquipo` no consulta a ms-equipamiento: recibe la orden y la cumple. A ya se lo comentó a B.
- **Pregunta para B:** ¿lo querés filtrar en `ReasignacionServiceImpl`? Por ejemplo, comprobando el estado del equipo antes de llamar a `quitarEquipo`, como ya se hace con las reservas (0018, punto 7). Si no, queda como limitación conocida, como está en el recorrido.
- **En el recorrido** está en `proceso-c.md`, 2.7.

**Pendiente para la D.4 (mío):**
- el documento 10, sección 17, todavía dice que hay dos decisiones 0027. La de A se renumeró a `0028-noches-r19-r20.md` (commit 23747ae) y queda una sola 0027. No se corrige acá porque es de la D.2;
- el README: la fila "C · Cierre y reasignación (`proceso-c.md`)" de "Recorridos de los procesos" sigue "Pendiente". Pasa a escrito, con el link, cuando B lo apruebe.

**Lo que el recorrido dice sin evidencia de punta a punta** (lo marca en cada lugar):
- Keycloak detenido con el sistema levantado, y qué pasa si no se pueden bajar las claves de `jwk-set-uri` (documento 02 de A, sección 17);
- ms-equipamiento detenido durante un cierre o una reasignación: solo con tests dentro del servicio;
- R20 con un equipo dentro de una noche PROGRAMADA: solo con los tests de A;
- que el reproceso de una REACOMODO_PENDIENTE no escriba un `UPDATE` ni suba la versión: leído del código;
- el cierre automático que pone al día lo atrasado después de una caída de ms-observaciones: leído del código.

**Otros límites:**
- **Las líneas completas de ms-equipamiento del criterio 5** están transcriptas de mis capturas del 10/11. El documento 10 las tiene resumidas. Si en la D.4 se quiere que el documento 10 sea la fuente, hay que copiarlas ahí.
- **Atado a `develop` al 10/11/2026.** Si cambia el cierre, la reasignación, las noches o los clientes, hay que revisarlo. Lo más frágil son los textos de los logs que se citan entre comillas.
- **Los diagramas no se vieron dibujados** (sección 13): hay que mirarlos en GitLab al abrir el MR.

**El 500 del Gateway con ms-observaciones caído** (sección 8, línea 156): **resuelto en el [documento 21](21-readme-entrega.md)** (`docs/d-readme-entrega`) **y en el [documento 22](22-proceso-b-503.md)** (`test/d-proceso-b-503`). Desde el MR !99 de C, si el Gateway no puede conectar con el servicio de destino, responde 503 `SERVICIO_NO_DISPONIBLE` con ProblemDetail. Lo probó C en el stack con ms-observaciones detenido (20/11/2026), y yo con el servicio arrancando (21/11/2026). Queda un caso con 500: un reinicio en que el contenedor volvió con otra IP (documento 22, secciones 13 y 17, aviso a C). La línea 190 habla de otro 500, el del evento dentro de ms-observaciones, y no cambia.
