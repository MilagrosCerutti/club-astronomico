# 12 · Clima de las noches (R19), equipos que se rompen (R20) y fin de la noche
Autora: Trinidad Sivoff (A) · MR: !66 · Estado: implementado y probado (1351 tests de ms-observaciones en verde) · Decisiones que usa: `0015-cierre-sesion.md` (punto 10), `0017-reevaluacion-horaria.md` (puntos 2 y 4, y Pendientes), `0018-reasignacion.md` (puntos 7 y 9), `0019-noche-consultas-y-quitar-equipo-acotado.md` (puntos 2 y 4), `0020-reserva-version.md` (punto 5), `0021-socios-client-fake.md`, `0024-noches-crear.md` (punto 10), `0026-noches-inscripciones.md` (puntos 1, 2, 3, 8 y 9, y Consecuencias) y `0028-noches-r19-r20.md` (propuesta)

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
- **Qué es una noche "futura":** el proceso B, paso 7, y el proceso C, paso 6, dicen "futura", y el dominio no define la palabra. R20 y el proceso D, paso 5, no ponen ese límite. Esta tarea toma `fin > ahora` (`0019-noche-consultas-y-quitar-equipo-acotado.md`, punto 4), así que también alcanza a las noches en curso. **Eso va más allá de lo que dicen los procesos B y C,** y queda escrito en `0028-noches-r19-r20.md`, punto 10.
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
- **El sitio de observación:** las noches no llevan `sitioId` y se evalúan siempre desde `reservas.sitio-por-defecto` (Anexo A.5 y Anexo C.7). La clave y su valor están en el Anexo A.7. Se lee con `SitioNochesProperties`, un record propio que exige la clave al arrancar, porque `ReservasProperties` es de D y no es una flecha del grafo (`0028-noches-r19-r20.md`, punto 12).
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

Lo que el plan y el dominio no definen está en `0028-noches-r19-r20.md`.

### 4.1 Cómo es una pasada

| Tema | Alternativas | Elegida y por qué |
|---|---|---|
| Dónde va la revisión de equipos | Un método nuevo, como proponía `0017-reevaluacion-horaria.md` en Pendientes | **Dentro de `evaluarNochesProximas()`, antes de R19** (`0028-noches-r19-r20.md`, punto 1). No cambia el Anexo A.6 ni `ReevaluacionService`. El proceso B, paso 7, las pone juntas y en ese orden |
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
| Sitio por defecto | `@Value("${reservas.sitio-por-defecto}")`; inyectar `ReservasProperties` | **Un record propio, `SitioNochesProperties`, acordado con D** (punto 12), como `CierreProperties` de B (`0015-cierre-sesion.md`, punto 10). Con `@Validated` y `@NotNull`, si falta la clave el servicio no arranca. El `@Value` también validaba, pero repetía la clave como texto. `ReservasProperties` no es una flecha del grafo (reglas del equipo, regla 4) y no valida: sin la clave, el sitio quedaría nulo y el error aparecería recién en R19 |
| `FakeNochePublicaService` y `FakeNocheConsultas` | Borrarlos, como dice el plan (sección 2.5) | **Se mantienen** (punto 13), como en `0019-noche-consultas-y-quitar-equipo-acotado.md`, punto 2, y `0021-socios-client-fake.md`. Borrarlos obliga a cambiar `PerfilFakeTest` de D y hace correr el servicio real en los tests de B y D con perfil `fake`. Su costo es que las pruebas de R19 y R20 no pueden usar ese perfil |

## 5. Estructura de archivos

`…/` abrevia `ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/noche/`; los tests van en el mismo paquete bajo `src/test/java/`.

| Archivo | Nuevo o modificado | Responsabilidad |
|---|---|---|
| `…/NochePublicaServiceImpl.java` | Modificado | R19, R20, la revisión de equipos y el fin de la noche. Reemplaza sus tres `UnsupportedOperationException` |
| `…/NochePublica.java` | Modificado | Tres métodos para registrar el resultado del clima. `quitarEquipo` ya existía y no cambia |
| `…/Inscripcion.java` | Modificado | Agrega `volverAEspera` |
| `…/NochePublicaRepository.java` | Modificado | Agrega `idsTerminadas` y `findByEstadoAndFinAfterOrderByIdAsc`. `existeSinTerminarConEquipo` pasa a ser `idsSinTerminarConEquipo` |
| `…/InscripcionRepository.java` | Modificado | Agrega `findByNocheIdAndEstadoOrderByOrdenAsc` |
| `…/SitioNochesProperties.java` | Nuevo | El sitio de R19, leído de `reservas.yml` y obligatorio al arrancar |
| `docs/decisiones/0028-noches-r19-r20.md` | Nuevo | Lo que el plan y el dominio no definen |
| `docs/decisiones/0019-noche-consultas-y-quitar-equipo-acotado.md` | Modificado (propio; D revisa) | Una nota en el punto 5: la versión acotada ya no existe |
| `docs/decisiones/0017-reevaluacion-horaria.md` | Modificado (de D; D revisa) | Una nota en "Pendientes": la red de seguridad quedó resuelta |
| `docs/contratos/interfaces-observaciones.md` | Modificado (de D; D revisa) | Tres notas "Modificado por `0028-noches-r19-r20.md`", sin borrar texto, y la sección "Adiciones (decisión 0028)" |
| `ms-observaciones/src/main/java/…/reevaluacion/ReevaluacionService.java` | Modificado (de D; D revisa) | Solo el comentario del Javadoc de `ejecutar()`, que decía que la red de seguridad estaba pendiente |
| test: `ArranqueTest` (de D; D revisa) | Modificado | Solo el comentario que decía que R19 todavía lanzaba una excepción |
| test: `NochePublicaServiceQuitarEquipoTest`, `NochePublicaServiceQuitarEquipoFallasTest`, `NochePublicaServiceRevisarEquiposTest`, `NochePublicaServiceClimaTest`, `NochePublicaServiceClimaFallasTest`, `NochePublicaServiceFinalizarTest`, `NochePublicaServiceFinalizarFallasTest`, `NochePublicaServiceConcurrenciaTest`, `EquipoLibreEnCharlaTest`, `NochesLlamadasRemotasSinTransaccionTest`, `NochesSinTransaccionTest`, `SitioNochesPropertiesTest` | Nuevos | Sección 13 |
| test: `NochePublicaTest`, `InscripcionTest`, `NochePublicaPersistenciaTest` | Modificados | Casos nuevos (sección 13) |
| test: `NochePublicaServiceImplTest` | Borrado | Probaba la versión acotada (sección 13) |
| test: `NochesEnLaReevaluacionTest` | Modificado (propio) | El mismo caso: ahora comprueba que la pasada no lanza |
| test: `NochesDePrueba` | Modificado (propio) | Agrega `equipo`, que arma un equipo como lo informaría ms-equipamiento, y `sitioPorDefecto`, que arma el record del sitio para los tests sin Spring |
| `docs/integrantes/a/12-noches-r19-r20.md` | Nuevo | Este documento |

**Commits de la tarea,** de `git log` desde `a95eaa3`, el merge de la tarea A.2 en develop:

| # | Commit | Mensaje | Qué deja |
|---|---|---|---|
| 1 | `8ba2e08` | `docs(obs-noches): documento 12 con objetivo, dominio, arquitectura y decisiones` | Las secciones 1 a 4 |
| 2 | `4bb613e` | `docs(obs-noches): decisión 0027 de R19, R20 y fin de la noche` | La decisión (hoy `0028-noches-r19-r20.md`) y la nota en `0017-reevaluacion-horaria.md` |
| 3 | `9b744b2` | `feat(obs-noches): transiciones de clima y vuelta a la lista de espera` | Los métodos nuevos de `NochePublica` e `Inscripcion` |
| 4 | `4adfbd2` | `feat(obs-noches): finaliza las noches terminadas` | `finalizarNochesTerminadas` |
| 5 | `6cfe8c2` | `feat(obs-noches): aplica R20 al quitar un equipo` | `quitarEquipo` real |
| 6 | `a2798a7` | `feat(obs-noches): revisa los equipos de las noches en cada pasada` | La primera parte de `evaluarNochesProximas` |
| 7 | `c915488` | `feat(obs-noches): aplica R19 a las noches próximas` | R19, y se borra `NochePublicaServiceImplTest` |
| 8 | `76b12c1` | `test(obs-noches): prueba R20 con hilos reales y el equipo libre en CHARLA` | `NochePublicaServiceConcurrenciaTest` y `EquipoLibreEnCharlaTest` |
| 9 | `1a3afc7` | `docs(obs-noches): actualiza el contrato y los comentarios por R19 y R20` | El contrato, los dos comentarios de D y la nota en `0019-noche-consultas-y-quitar-equipo-acotado.md` |
| 10 | `21c6664` | `docs(obs-noches): completa el documento 12 con las secciones 5 a 17` | Las secciones 5 a 17 |
| 11 | `23747ae` | `docs(obs-noches): renumera la decisión de R19 y R20 a 0028` | La decisión pasa a `0028-noches-r19-r20.md`, con todas sus referencias, y los ajustes de este documento por el merge de develop |
| 12 | `16a973c` | `refactor(obs-noches): lee el sitio de R19 de un record propio validado` | `SitioNochesProperties` en lugar del `@Value`, con su test, la decisión y este documento |
| 13 | Este commit | `docs(obs-noches): documento 12 con el número de MR` | El número de MR y el total de tests después del merge de develop |

## 6. Explicación del código

**`NochePublicaServiceImpl`** (la llaman `ReevaluacionService`, de D, y `ReasignacionServiceImpl`, de B)
- **Por qué existe:** es la implementación del contrato del Anexo A.6. Junta lo que la entidad no conoce: el `Clock`, los equipos, el clima y las inscripciones.
- **Por qué no usa `@Transactional`:** una transacción en todo el método mantendría los bloqueos durante las llamadas remotas. Por eso abre una transacción corta por noche con `TransactionTemplate` (`0028-noches-r19-r20.md`, punto 2).
- **Por qué no llama a `save`:** dentro de la transacción las entidades están administradas, y JPA guarda los cambios al confirmar.
- **El constructor** recibe `SitioNochesProperties` y de ahí lee el sitio (`0028-noches-r19-r20.md`, punto 12).
- **`quitarEquipo`:** busca los ids de las noches sin terminar que usan el equipo y procesa cada una en su transacción. Si una falla, registra un WARN y sigue; al final, lanza. Así ms-equipamiento reintenta y las demás noches ya quedaron hechas (`0028-noches-r19-r20.md`, punto 11).
- **`aplicarR20`:** el primer paso es tomar el bloqueo. Después vuelve a mirar el estado, porque la noche pudo pasar a CHARLA desde la consulta. Si quedó en CHARLA al quitar el equipo, era el último y avisa a las inscriptas. Si no, devuelve a la lista a las que sobran.
- **`devolverALaListaLasQueQuedanAfuera`:** ordena las CONFIRMADA por `orden`, saltea tantas como el cupo nuevo y a las demás las devuelve y les avisa. Si no sobra nadie, no hace nada. Por eso repetirlo es seguro.
- **`avisarInscriptos`:** avisa a todas menos a las CANCELADA. La usan R19 y el último equipo.
- **`evaluarNochesProximas`:** toma un solo `ahora`, revisa los equipos y vuelve a leer las noches, para que R19 vea lo que R20 cambió. Una noche que falla registra un WARN y no corta a las demás.
- **`revisarEquipos`:** junta los equipos sin repetir y consulta cada uno una vez, sin transacción. Al que no está operativo le aplica `quitarEquipo`. Devuelve los operativos que respondieron, y ese mapa sirve también para el umbral de R19. Un equipo que no responde se saltea, sin asumir que se rompió (`0028-noches-r19-r20.md`, punto 4).
- **`faltaEvaluar`:** es la ventana de R19: sin `climaEvaluado`, `ahora < inicio` e `inicio` no posterior a `ahora` más `noches.evaluacion-clima-horas`, que vale 24 (`0028-noches-r19-r20.md`, punto 5).
- **`evaluarClima`:** si falta el dato de algún equipo, no evalúa, porque se podría aprobar un viento que ese equipo no tolera. Si están todos, toma el umbral más bajo (R11) y llama al evaluador sin objeto y sin transacción. Recién después abre la transacción.
- **`aplicarR19`:** toma el bloqueo y aplica el veredicto solo si la noche sigue PROGRAMADA, sin evaluar y con los mismos equipos. Si R20 cambió los equipos mientras se consultaba, el veredicto se hizo con un umbral viejo y se descarta (`0028-noches-r19-r20.md`, punto 7). El `default` trata como falta de datos cualquier otro veredicto: una noche nunca pasa a CHARLA sin un `NO_FACTIBLE`.
- **`avisarUnaVezQueFaltanDatos`:** mira `avisoClimaNoConfirmado` antes de avisar. Sin esa marca, se avisaría en cada pasada. No marca `climaEvaluado`, porque hay que reintentar.
- **`finalizarNochesTerminadas` y `finalizar`:** una transacción por noche. Vuelve a mirar el estado después del bloqueo, porque finalizar dos veces daría 409.

**`NochePublica`** (entidad)
- **`registrarClimaFavorable`:** marca `climaEvaluado`, y la noche sigue PROGRAMADA.
- **`registrarClimaDesfavorable`:** pasa a CHARLA y marca `climaEvaluado`. Es un método aparte de `pasarACharla`, porque el pase manual no evalúa el clima.
- **`registrarAvisoClimaNoConfirmado`:** deja constancia de que el aviso ya salió.
- **`quitarEquipo` no cambió** (`0024-noches-crear.md`, punto 10). Su control de "el equipo no está en la noche" es lo que hace segura la repetición: un segundo aviso que ya tenía el id de la noche entra, toma el bloqueo y no encuentra el equipo.

**`Inscripcion.volverAEspera`:** solo sale de CONFIRMADA y no cambia el `orden`. Como ese número es menor que el de las que ya esperaban, la inscripción queda adelante sin renumerar a nadie (Anexo C.7).

**`SitioNochesProperties`:** guarda el sitio de `reservas.yml`. Con `@Validated` y `@NotNull`, si falta la clave falla al arrancar, y no recién en R19.

**`NochePublicaRepository`** (lo que cambia)
- **`idsTerminadas` e `idsSinTerminarConEquipo`:** devuelven solo ids, porque cada noche se vuelve a leer con el bloqueo.
- **`findByEstadoAndFinAfterOrderByIdAsc`:** trae las noches con sus equipos, por `@EntityGraph`. Se lee sin transacción y los equipos son LAZY: sin eso, leerlos fallaría.
- **`buscarBloqueada`:** es el de la tarea A.2, sin cambios. La usan R19, R20 y finalizar.

**`InscripcionRepository.findByNocheIdAndEstadoOrderByOrdenAsc`:** la lista de CONFIRMADA por `orden` que usa R20.

## 7. Flujo de ejecución

Una pasada de la reevaluación:

```mermaid
sequenceDiagram
  participant T as ReevaluacionTarea (D)
  participant R as ReevaluacionService (D)
  participant S as NochePublicaServiceImpl
  participant E as ms-equipamiento (B)
  participant C as EvaluadorFactibilidad (C)
  participant A as AvisoService (D)
  participant B as PostgreSQL
  T->>R: ejecutar(), según el cron
  R->>S: evaluarNochesProximas()
  S->>B: noches PROGRAMADAS sin terminar, con sus equipos
  loop una vez por cada equipo distinto
    S->>E: obtenerEquipo(id), sin transacción
    E-->>S: estado y umbral de viento
    opt el equipo no está operativo
      S->>S: quitarEquipo(id), R20
    end
  end
  S->>B: vuelve a leer las noches
  loop cada noche que falta evaluar
    S->>C: evaluarClima con el umbral más bajo, sin transacción
    C-->>S: veredicto
    S->>B: abre la transacción y bloquea la noche
    S->>S: sigue PROGRAMADA, sin evaluar y con los mismos equipos
    S->>A: avisarVisitante, si el veredicto lo pide
    S->>B: commit y libera el bloqueo
  end
  R->>S: finalizarNochesTerminadas()
```

**Por qué en ese orden:** primero van las llamadas remotas y después el bloqueo, porque ninguna transacción puede esperar a otro servicio (`0026-noches-inscripciones.md`, punto 1). R20 va antes que R19 para que el clima se evalúe con los equipos que quedan. Por eso las noches se leen dos veces.

`POST /internal/eventos/equipos-no-operativos`, con R20 en una noche de varios equipos:

```mermaid
sequenceDiagram
  participant M as ms-equipamiento (B)
  participant C as EventoEquipoController (B)
  participant RA as ReasignacionServiceImpl (B)
  participant S as NochePublicaServiceImpl
  participant N as NochePublica
  participant I as Inscripcion
  participant A as AvisoService (D)
  participant B as PostgreSQL
  M->>C: POST con token de servicio
  C->>C: hasRole('SERVICIO')
  C->>RA: procesarEquipoNoOperativo(equipoId)
  RA->>RA: procesa las reservas del equipo
  RA->>S: quitarEquipo(equipoId)
  S->>B: ids de las noches PROGRAMADAS sin terminar con ese equipo
  loop cada noche, en su transacción
    S->>B: lee la noche con FOR NO KEY UPDATE
    S->>S: sigue PROGRAMADA
    S->>N: quitarEquipo(equipoId), baja el cupo
    S->>B: CONFIRMADA por orden
    S->>I: volverAEspera() de las que pasan el cupo
    S->>A: avisarVisitante de cada una
    S->>B: commit y libera el bloqueo
  end
  S-->>RA: termina sin lanzar
  RA-->>C: termina
  C-->>M: 202 sin cuerpo
```

Si es el último equipo, `NochePublica.quitarEquipo` pasa la noche a CHARLA y, en lugar de devolver a nadie a la lista, se avisa a CONFIRMADA y EN_ESPERA. Si falla alguna noche, `quitarEquipo` termina lanzando, el evento responde 500 y ms-equipamiento lo vuelve a mandar.

Si un segundo aviso del mismo equipo llega mientras el primero tiene el bloqueo, espera. Cuando entra, ya no encuentra el equipo en la noche, y no baja el cupo ni avisa.

`finalizarNochesTerminadas`, último paso de la pasada: lee los ids de las noches PROGRAMADAS o en CHARLA con `fin <= ahora` → por cada una, abre la transacción → toma el bloqueo → si todavía no está FINALIZADA, `NochePublica.finalizar()` → commit.

## 8. Interacciones

| Con quién | Qué se pide | Token | Si falla |
|---|---|---|---|
| `EquipamientoClient.obtenerEquipo` (B) | Estado y umbral de viento de cada equipo, una vez por pasada | De servicio (`club-servicio`): la tarea programada no tiene una persona detrás | Ese equipo se saltea con un WARN, y sus noches no se evalúan en esa pasada |
| `EvaluadorFactibilidad.evaluarClima` (C) | El veredicto del clima para el sitio, la franja y el umbral | No aplica: mismo servicio. La llamada a Open-Meteo es de C | Si Open-Meteo no responde, devuelve `CLIMA_SIN_VERIFICAR` y no lanza. Si lanza otra cosa, esa noche registra un WARN |
| `AvisoService` (D) | `avisarVisitante`: registra el aviso en la inscripción y en el log | No aplica: mismo servicio | No llama a nada externo; si lanzara, se deshace la transacción de esa noche |
| PostgreSQL | Lectura de noches, fila de la noche bloqueada, `UPDATE`s | Esquema `observaciones` | Se deshace la transacción de esa noche, y las demás no cambian |

**Quién llama a esta tarea, sin cambios en su código:**

- `ReevaluacionService` (D), en cada pasada. Sus pasos están protegidos: si uno lanza, registra un WARN y sigue con el siguiente.
- `ReasignacionServiceImpl` (B), después de procesar las reservas del equipo, cuando llega el evento de ms-equipamiento o cuando la reevaluación de D encuentra un equipo con reservas futuras que no está operativo.

**Lo que no se llama:** `quitarEquipo` no hace ninguna llamada remota. Confía en la orden que recibe (sección 4.4). Los remotos los usa solo `evaluarNochesProximas`, siempre antes de abrir la transacción.

## 9. Persistencia

**No hay tablas ni columnas nuevas.** `clima_evaluado` y `aviso_clima_no_confirmado` existen desde el documento 10, y esta tarea es la primera que las escribe.

| Caso | Qué cambia |
|---|---|
| R20 con más de un equipo | `cupo` de la noche, el equipo sale de `noche_equipo`, y `estado` y aviso de las inscripciones que vuelven |
| R20 con el último equipo | `estado` de la noche, y aviso de las inscripciones no canceladas. La fila del equipo queda (Anexo C.7) |
| R19, clima favorable | `clima_evaluado` |
| R19, clima desfavorable | `estado` de la noche, `clima_evaluado`, y aviso de las inscripciones no canceladas |
| R19, sin datos | La primera vez, `aviso_clima_no_confirmado` y el aviso de las inscripciones no canceladas. Las siguientes, nada |
| Finalizar | `estado` de la noche. Las inscripciones no cambian |

**El aviso reemplaza al anterior:** cada inscripción guarda solo el último, en `aviso_mensaje` y `aviso_fecha`.

**Consultas nuevas o cambiadas:** `idsTerminadas` e `idsSinTerminarConEquipo`, en JPQL. Las demás salen del nombre del método. `idsSinTerminarConEquipo` lleva `distinct`, para no repetir una noche.

| Operación | Transacción |
|---|---|
| Leer las noches y consultar equipos y clima | Sin transacción |
| Aplicar R20, aplicar R19 y finalizar | Una corta por noche, con `TransactionTemplate`, con el bloqueo como primer paso y sin llamadas remotas |
| Quien llama (`ReevaluacionService` y `ReasignacionServiceImpl`) | No abre ninguna: si la abriera, las transacciones por noche se sumarían a ella y dejarían de ser cortas (`0028-noches-r19-r20.md`, punto 2) |

**Por qué no hay deadlock:** cada transacción bloquea una sola noche, así que nunca una espera a otra teniendo ya otro bloqueo (`0026-noches-inscripciones.md`, "Costos").

## 10. Validaciones y reglas

| Control | Regla | Dónde | Si no se cumple |
|---|---|---|---|
| R20 solo en noches PROGRAMADAS con `fin > ahora`, también si ya empezaron | R20, procesos B y C y `0028-noches-r19-r20.md`, punto 10 | `idsSinTerminarConEquipo` y `findByEstadoAndFinAfterOrderByIdAsc` | La noche no se toca |
| Sigue PROGRAMADA después del bloqueo | R20 y `0028-noches-r19-r20.md`, punto 8 | `NochePublicaServiceImpl.aplicarR20` | No hace nada |
| El equipo está en la noche | `0028-noches-r19-r20.md`, punto 8 | `NochePublica.quitarEquipo` | No hace nada: el cupo no baja |
| `equipoId` no nulo | Error de quien llama | `quitarEquipo`, en el servicio y en la entidad | `NullPointerException` |
| Último equipo: CHARLA, el cupo no baja y el equipo queda registrado | R20 y Anexo C.7 | `NochePublica.quitarEquipo` | No aplica |
| Si no es el último, el cupo baja lo que aportó el equipo | `0024-noches-crear.md`, punto 10 | `NochePublica.quitarEquipo` | No aplica |
| Las CONFIRMADA que pasan el cupo nuevo vuelven, con su `orden` | R20, Anexo C.7 y `0028-noches-r19-r20.md`, punto 8 | `devolverALaListaLasQueQuedanAfuera` e `Inscripcion.volverAEspera` | Solo sale de CONFIRMADA: 409, inalcanzable desde R20 |
| R20 avisa solo a las que vuelven; con el último equipo, a las no canceladas | R20 y `0028-noches-r19-r20.md`, puntos 8 y 9 | `aplicarR20` | No aplica |
| Ventana de R19: sin `climaEvaluado`, `ahora < inicio` e `inicio - ahora <= 24 h` | Anexo C.7, Anexo C.9 y `0028-noches-r19-r20.md`, punto 5 | `NochePublicaServiceImpl.faltaEvaluar` | No se evalúa |
| Todos los equipos de la noche respondieron y están operativos | R11 y `0028-noches-r19-r20.md`, punto 4 | `NochePublicaServiceImpl.evaluarClima` | No se evalúa, no se marca y no se avisa |
| Se usa el umbral de viento más bajo | R11 | `NochePublicaServiceImpl.evaluarClima` | No aplica |
| Se evalúa sin objeto, desde el sitio por defecto | Anexo A.5, Anexo A.6, Anexo C.7 y `0028-noches-r19-r20.md`, puntos 6 y 12 | `NochePublicaServiceImpl.evaluarClima` | No aplica |
| Sigue PROGRAMADA, sin evaluar y con los mismos equipos | `0028-noches-r19-r20.md`, punto 7 | `NochePublicaServiceImpl.aplicarR19` | No hace nada, y la pasada siguiente la vuelve a evaluar |
| `FACTIBLE`: se marca y no se avisa, también con `RIESGO_ROCIO` | R19, R11 y `0028-noches-r19-r20.md`, punto 6 | `aplicarR19` y `NochePublica.registrarClimaFavorable` | No aplica |
| `NO_FACTIBLE`: CHARLA, se marca y se avisa | R19, Anexo C.7 y `0028-noches-r19-r20.md`, punto 6 | `aplicarR19` y `NochePublica.registrarClimaDesfavorable` | No aplica |
| Cualquier otro veredicto: sigue PROGRAMADA y no se marca | Dominio §8 y `0028-noches-r19-r20.md`, punto 6 | `aplicarR19` | No aplica |
| Aviso único cuando faltan datos | Dominio §8 y Anexo C.7 | `NochePublicaServiceImpl.avisarUnaVezQueFaltanDatos` | No se repite |
| Finalizan las PROGRAMADAS o en CHARLA con `fin <= ahora` | Proceso D, paso 6, y `0028-noches-r19-r20.md`, punto 10 | `idsTerminadas` y `NochePublicaServiceImpl.finalizar` | La noche no cambia |
| Las transiciones de la noche salen del estado correcto | Dominio §11 | `NochePublica.exigirProgramada` y `finalizar` | 409, inalcanzable desde este servicio: antes se relee el estado con el bloqueo |

## 11. Manejo de errores

Esta tarea no agrega códigos de error (Anexo A.4) ni endpoints. Casi todas las fallas se resuelven sin responder nada, porque no hay una persona esperando: se registran y se reintenta después.

| Caso | Qué pasa | Log | Cuándo se vuelve a intentar |
|---|---|---|---|
| Falla la consulta de un equipo, incluido un 404 | Se saltea ese equipo. No se asume que se rompió | WARN "No se pudo revisar el equipo…" | En la pasada siguiente |
| Falta el dato de un equipo de una noche | Esa noche no se evalúa, no se marca y no se avisa | WARN "La noche … no se evalúa en esta pasada…" | En la pasada siguiente, hasta que empiece |
| Open-Meteo no responde o faltan filas del pronóstico | La noche sigue PROGRAMADA y se avisa una sola vez | El INFO del aviso, si se avisa | En cada pasada, hasta que empiece |
| Falla R19 en una noche | Se deshace solo esa noche | WARN "La noche … queda como estaba en esta pasada: no se pudo evaluar el clima" | En la pasada siguiente |
| Falla R20 en una noche | Se deshace solo esa noche, siguen las demás y al final lanza `IllegalStateException` | WARN "No se pudo quitar el equipo … de la noche …" | Por el evento: responde 500 y ms-equipamiento reintenta. En la revisión: en la pasada siguiente |
| Falla finalizar en una noche | Se deshace solo esa noche | WARN "La noche … queda como estaba en esta pasada: no se pudo finalizar" | En la pasada siguiente |
| La noche cambió entre la lectura y el bloqueo | No hace nada, sin error | Ninguno | No hace falta, o en la pasada siguiente si R19 todavía corresponde |
| Falla la lectura de las noches durante la pasada | El método lanza, y `ReevaluacionService.paso` lo registra y sigue con el paso siguiente | WARN "No se pudo … en esta reevaluación" | En la pasada siguiente |

**La única respuesta HTTP que cambia es la del evento** (`0028-noches-r19-r20.md`, punto 11):

| Caso | HTTP y `codigo` | Tipo | `detail` |
|---|---|---|---|
| `quitarEquipo` falla en alguna noche | 500 `ERROR_INTERNO` | `error-interno` | "Ocurrió un error inesperado" |

```json
{
  "type": "https://club-astronomico.local/errores/error-interno",
  "title": "Error interno",
  "status": 500,
  "detail": "Ocurrió un error inesperado",
  "instance": "/internal/eventos/equipos-no-operativos",
  "codigo": "ERROR_INTERNO"
}
```

El detalle de esta falla va solo al log, y la respuesta dice el texto genérico. El ejemplo se armó leyendo `Problemas` y `ManejadorGlobalErrores`. `EventoEquipoFlujoTest.siFallaQuitarEquipoResponde500YLaReservaQuedaGuardada` comprueba el status y el `codigo` con `quitarEquipo` simulado, y no compara el JSON entero.

Lo ya procesado queda guardado, así que cuando ms-equipamiento repite el aviso, solo cambian las noches que habían fallado (`0028-noches-r19-r20.md`, punto 8).

## 12. Seguridad

Esta tarea no agrega endpoints, y `SeguridadConfig`, que es de D, no cambió. El código se ejecuta por dos entradas que ya tenían su seguridad:

| Entrada | Quién la dispara | Permiso | Cómo |
|---|---|---|---|
| La pasada de la reevaluación | `ReevaluacionTarea` (D), según el cron | No hay pedido ni persona | `@Scheduled` |
| `POST /internal/eventos/equipos-no-operativos` | ms-equipamiento | SERVICIO | `hasRole('SERVICIO')` en `EventoEquipoController` (B). El Gateway no enruta `/internal/**` (Anexo A.3) |

- **Token hacia ms-equipamiento.** La pasada no tiene una persona detrás, así que `TokenInterceptor` pide el token de servicio del registro `club-servicio`. Nadie maneja el token a mano.
- **Nada sale de un cuerpo escrito por una persona.** El `equipoId` llega de ms-equipamiento, en un evento con rol SERVICIO, o de las propias noches.
- **Permisos del dominio §9:** no aplica (sección 2). Esta tarea no agrega ninguna operación para las personas.

## 13. Pruebas

**1327 tests de ms-observaciones, todos en verde,** al final del commit 9 (`1a3afc7`). Después del merge de develop (`57ab766`), 1342 en verde, con 15 casos de B, y 1344 con el record del sitio. Después del merge de develop con la D.2 de D (`6474500`), 1351 en verde. Docker tiene que estar corriendo: los tests de persistencia levantan PostgreSQL 17 con Testcontainers.

Esta rama agrega **92 casos** respecto de develop al salir la rama (1237): suma 103 y quita 11.

| Clase | Casos | Cómo | Qué prueba |
|---|---|---|---|
| `NochePublicaServiceClimaTest` | 21 | `@DataJpaTest`, PostgreSQL y `Clock` fijo. Equipos y evaluador simulados, spy de avisos | Ventana de R19, cada veredicto, aviso único, umbral más bajo, sitio, R20 antes de R19 y modo de bloqueo |
| `NochePublicaServiceQuitarEquipoTest` | 18 | `@DataJpaTest`, PostgreSQL y `Clock` fijo. Spy de avisos | Cupo, quiénes vuelven a la lista y en qué orden, último equipo, cuándo no se aplica, noche en curso, repetición y modo de bloqueo |
| `NochePublicaServiceRevisarEquiposTest` | 13 | `@DataJpaTest`, PostgreSQL y `Clock` fijo. Equipos y evaluador simulados | Qué noches se revisan, una consulta por equipo, y un equipo que no responde o da 404 |
| `NochePublicaServiceFinalizarTest` | 10 | `@DataJpaTest`, PostgreSQL y `Clock` fijo | Borde de `fin`, estados, inscripciones que no cambian y modo de bloqueo |
| `NochePublicaTest` | +9 (de 14 a 23) | Sin Spring | Los tres registros del clima, y en qué estados se rechazan |
| `EquipoLibreEnCharlaTest` | 7 | `@DataJpaTest`, PostgreSQL y `NocheConsultasImpl` real | R17 y R18 después de R19 y R20 |
| `NochePublicaServiceClimaFallasTest` | 5 | Mockito, sin Spring, repositorio simulado | La noche cambia mientras se consulta el clima, un veredicto no previsto y la falla de una sola noche |
| `NochePublicaServiceConcurrenciaTest` | 5 | `@DataJpaTest` sin la transacción del test, PostgreSQL e hilos reales | R20 contra inscripciones, cancelaciones y otras R20 |
| `InscripcionTest` | +3 (de 14 a 17) | Sin Spring | `volverAEspera` y sus estados |
| `NochePublicaServiceQuitarEquipoFallasTest` | 3 | Mockito, sin Spring, repositorio simulado | La noche cambia antes del bloqueo y falla una sola noche |
| `NochePublicaServiceFinalizarFallasTest` | 2 | Mockito, sin Spring, repositorio simulado | La noche ya finalizó antes del bloqueo y falla una sola noche |
| `NochesLlamadasRemotasSinTransaccionTest` | 2 | `@DataJpaTest` sin la transacción del test | Equipos y clima se consultan sin transacción abierta |
| `NochesSinTransaccionTest` | 2 | `@SpringBootTest`, perfil `fake`, `NochePublicaService` simulado | La reevaluación y el evento llaman a las noches sin transacción. Va con Spring porque, sin contexto, pasaría siempre |
| `SitioNochesPropertiesTest` | 2 | `ApplicationContextRunner` | Sin la clave falla al arrancar, y lee el sitio del `reservas.yml` real |
| `NochePublicaPersistenciaTest` | +1 (de 19 a 20) | `@DataJpaTest` y PostgreSQL | Los dos indicadores de clima en `true` llegan a la base |
| `NochePublicaServiceImplTest` | −11 | Borrada | Abajo |

`NochesEnLaReevaluacionTest` conserva su caso, y ahora comprueba que la pasada no lanza. `ArranqueTest` cambia solo un comentario.

**`NochePublicaServiceConcurrenciaTest`.** Son hilos reales contra PostgreSQL: cada uno abre y confirma su propia transacción, y una barrera los suelta juntos. Lo que se compara es el resultado final, que tiene que ser el mismo en cualquier orden de llegada.

| Test | Escenario | Qué tiene que dar |
|---|---|---|
| `r20MientrasOtrasSeInscribenNoPasaElCupoNuevo` | 3 equipos y 20 confirmadas. 7 personas se inscriben mientras se quita un equipo | Cupo 16, confirmadas 1 a 16 y en espera 17 a 27 |
| `r20MientrasOtrasCancelanMantieneLaRegla` | 3 equipos, 24 confirmadas y 3 en espera. 7 cancelan mientras se quita un equipo | Cupo 16, canceladas 1 a 7, confirmadas 8 a 23 y en espera 24 a 27 |
| `elMismoAvisoOchoVecesBajaElCupoUnaSolaVez` | 3 equipos y 24 confirmadas. Ocho hilos quitan el mismo equipo | Cupo 16 y 8 avisos, no 64 |
| `equiposDistintosALaVezBajanElCupoCadaUno` | 4 equipos y 32 confirmadas. Se quitan tres equipos a la vez | Cupo 8, confirmadas 1 a 8 y 24 avisos |
| `quitarLosDosEquiposALaVezPasaACharlaYAvisaUnaSolaVez` | 2 equipos y 16 confirmadas. Se quitan los dos a la vez | CHARLA, cupo 8, un equipo registrado, 8 vuelven a la lista y las 16 reciben una vez el aviso de la charla |

Después del commit 8, esta clase se corrió 3 veces seguidas sin mutar, con 5 de 5 en cada una, y después la suite completa dio 1327 en verde. El orden de llegada de los hilos cambia en cada corrida, pero el resultado esperado es el mismo en cualquier orden. Lo que depende del cruce es si detectan la falta del bloqueo: en la mutación 4 lo detectaron en las 3 corridas. Lo comprueban siempre, sin depender del cruce, los tests del modo de bloqueo: `quitarEquipoTomaElBloqueoDeLaNoche`, `aplicarR19TomaElBloqueoDeLaNoche` y `finalizarTomaElBloqueoDeLaNoche`.

**`EquipoLibreEnCharlaTest`.** Pasa por el flujo real de R19 y R20 y mira `equipoComprometido`, que es el control de R17 que usan las reservas y la reasignación:

- con clima `NO_FACTIBLE`, o al quitar el último equipo aunque siga registrado, el equipo queda libre;
- con clima `FACTIBLE`, o sin datos, sigue comprometido;
- en CHARLA, el instructor sigue comprometido (R18).

Crear una reserva de punta a punta sobre ese equipo queda para el recorrido E2E.

**Por qué sale `NochePublicaServiceImplTest`.** Probaba la versión acotada de `0019-noche-consultas-y-quitar-equipo-acotado.md`, que solo miraba si había noches y lanzaba una excepción. Sus 10 tests (11 casos) salieron de a poco, a medida que cada método pasó a ser real:

| Test viejo | Qué pasó | Commit |
|---|---|---|
| `finalizarLasNochesTerminadasLanzaPorqueElPasoNoEstaImplementado` | Dejó de tener sentido: esa excepción ya no existe | `4adfbd2` |
| `unaNocheProgramadaFuturaLanzaPorqueR20NoEstaImplementada` | Dejó de tener sentido: esa excepción ya no existe | `6cfe8c2` |
| `evaluarLasNochesProximasLanzaPorqueR19NoEstaImplementada` | Dejó de tener sentido: esa excepción ya no existe. Con este test se borra la clase | `c915488` |
| `sinNochesNoHaceNada` | Pasó a `NochePublicaServiceQuitarEquipoTest`, con el mismo nombre | `6cfe8c2` |
| `sinEquipoEsUnErrorDeQuienLlama` | Pasó a `NochePublicaServiceQuitarEquipoTest`, con el mismo nombre | `6cfe8c2` |
| `unaNocheQueTerminaJustoAhoraNoCuenta` | Pasó a `unaNocheQueTerminaJustoAhoraNoCambia` | `6cfe8c2` |
| `unaNocheQueNoEstaProgramadaNoCuenta` (2 casos) | Pasó a `unaNocheQueNoEstaProgramadaNoCambia` (2 casos) | `6cfe8c2` |
| `unaNocheDeOtroEquipoNoCuenta` | Pasó a `unaNocheDeOtroEquipoNoCambia` | `6cfe8c2` |
| `unaNocheYaEmpezadaQueNoTerminoCuenta` | Pasó a `unaNocheEnCursoQueNoTerminoBajaSuCupo`, con el mismo borde de un minuto | `6cfe8c2` |
| `enUnaNocheDeDosEquiposSoloCuentaParaLosSuyos` | Quedó repartido entre `unEquipoEnDosNochesSeQuitaDeLasDos` y `unaNocheDeOtroEquipoNoCambia` | `6cfe8c2` |

Ningún caso quedó sin cubrir. Los nuevos comprueban más: antes solo se miraba si lanzaba o no, y ahora se miran el cupo, los equipos y las inscripciones.

**Valores límite:** a 24 h exactas se evalúa, a 24 h y 1 s no, a 1 s se evalúa, y a la hora del inicio y después ya no; una noche con `fin == ahora` finaliza y no recibe R20, con `fin` 1 s después no finaliza, y con `fin` 1 minuto después sigue recibiendo R20; con exactamente el cupo nuevo nadie vuelve a la lista, y con una confirmada de más vuelve solo la última; una cancelada no ocupa lugar.

**Pruebas de mutación.** Se rompió el código a propósito, de a una mutación, sobre `1a3afc7`.

- **Método:** para cada mutación se corrieron las clases de test relacionadas, que son las que figuran como "Clases" en la tabla. Como ninguna sobrevivió, no hizo falta la suite completa, que solo se necesita para afirmar que una mutación sobrevive.
- **Concurrencia:** en las mutaciones 2 y 4 se corrió `NochePublicaServiceConcurrenciaTest` tres veces.
- **Vuelta atrás:** después de cada reversión, `git diff --exit-code` dio 0 y `git status` quedó limpio.

**Resultado: murieron las 15, sin sobrevivientes.**

| # | Archivo | Mutación | Resultado |
|---|---|---|---|
| 1 | `NochePublicaServiceImpl:113` | `skip(cupo - 1)` | Muere. 8 fallas, todas aserciones sobre órdenes. `NochePublicaServiceQuitarEquipoTest`: `conExactamenteElCupoNuevoNadieVuelveALaLista`, `conUnaConfirmadaDeMasVuelveSoloLaUltima`, `despuesDeR20AlCancelarUnaConfirmadaSePromueveLaPrimeraDevuelta`, `conVeinticuatroYTresElCupoBajaA16YLasOchoUltimasQuedanPrimerasEnEspera`, `dosVecesSeguidasLaSegundaNoCambiaNada`, `unaCanceladaNoOcupaLugar`. `NochePublicaServiceRevisarEquiposTest`: `unEquipoQueNoEstaOperativoAplicaR20` (2 casos). Clases: esas dos |
| 2 | `NochePublica:123-125` | Sin el control "el equipo no está en la noche" | Muere. 1 falla, aserción sobre el cupo: `NochePublicaTest.quitarUnEquipoQueNoEstaNoHaceNada`. `NochePublicaServiceConcurrenciaTest` falla 3 de 3 veces, aserción sobre el cupo (`elMismoAvisoOchoVecesBajaElCupoUnaSolaVez`). Clases: `NochePublicaTest`, `NochePublicaServiceQuitarEquipoTest`, y `NochePublicaServiceConcurrenciaTest` 3 veces |
| 3 | `NochePublica:127` | El último equipo también baja el cupo | Muere. 3 fallas, aserciones sobre el cupo: `NochePublicaTest.alQuitarElUltimoEquipoPasaACharlaYElCupoNoBaja`, `NochePublicaServiceQuitarEquipoTest.alQuitarElUltimoEquipoPasaACharlaYAvisaATodasMenosLasCanceladas`, `NochePublicaServiceConcurrenciaTest.quitarLosDosEquiposALaVezPasaACharlaYAvisaUnaSolaVez`. Clases: esas tres |
| 4 | `NochePublicaServiceImpl:98` | `findById` en `aplicarR20` | Muere. 4 fallas: aserción sobre el modo de bloqueo en `NochePublicaServiceQuitarEquipoTest.quitarEquipoTomaElBloqueoDeLaNoche`. En `NochePublicaServiceQuitarEquipoFallasTest`, 2 aserciones (`siFallaUnaNocheLaOtraSeProcesaYAlFinalLanza`, `siFallaQuitarUnEquipoDuranteLaRevisionSeRevisaElSiguiente`) y 1 `UnnecessaryStubbingException` (`siPasoACharlaEntreLaConsultaYElBloqueoNoLanzaNiAvisa`). `NochePublicaServiceConcurrenciaTest` falla 3 de 3 veces (5 tests: 4 aserciones y 1 `verify`). Clases: esas dos, y concurrencia 3 veces |
| 5 | `NochePublicaServiceImpl:91` | `if (false)`: no lanza al final | Muere. 2 fallas, aserciones sobre la excepción y el log: `NochePublicaServiceQuitarEquipoFallasTest.siFallaUnaNocheLaOtraSeProcesaYAlFinalLanza` y `siFallaQuitarUnEquipoDuranteLaRevisionSeRevisaElSiguiente`. Solo la detecta una clase con repositorio simulado. Clase: esa |
| 6 | `NochePublicaRepository:69` | `n.inicio > :ahora` | Muere. 1 falla, aserción sobre el cupo: `NochePublicaServiceQuitarEquipoTest.unaNocheEnCursoQueNoTerminoBajaSuCupo`. Clases: esa y `NochePublicaServiceRevisarEquiposTest` |
| 7 | `NochePublicaRepository:33` | `n.fin < :ahora` | Muere. 1 falla, aserción sobre el estado: `NochePublicaServiceFinalizarTest.conFinIgualOAnteriorAAhoraFinaliza` (`fin == ahora`). Clase: esa |
| 8 | `NochePublicaServiceImpl:176` | `inicio.isBefore(limite)` | Muere. 1 falla, aserción sobre `climaEvaluado`: `NochePublicaServiceClimaTest.dentroDeLaVentanaSeEvalua` (24 h exactas). Clase: esa |
| 9 | `NochePublicaServiceImpl:182 y 186` | Evalúa con el umbral de los equipos que respondieron | Muere. 1 falla, aserción sobre el estado: `NochePublicaServiceClimaTest.siUnEquipoNoRespondeEsaNocheNoSeEvaluaYLaOtraSi`. Clase: esa |
| 10 | `NochePublicaServiceImpl:211` | `if (true)`: repite el aviso sin datos | Muere. 2 fallas, `verify` de Mockito (`TooManyActualInvocations`, 4 en vez de 2): `NochePublicaServiceClimaTest.sinDatosSigueProgramadaSinMarcarYAvisaUnaSolaVez` (2 veredictos). Solo la detecta un `verify` de Mockito, dentro de una clase con base real. Clase: esa |
| 11 | `NochePublicaServiceImpl:187-189` | No marca `FACTIBLE` con `RIESGO_ROCIO` | Muere. 1 falla, aserción sobre `climaEvaluado`: `NochePublicaServiceClimaTest.siCumpleQuedaEvaluadaSigueProgramadaYNoAvisa` (con rocío). Clases: esa y `NochePublicaServiceClimaFallasTest` |
| 12 | `NochePublicaServiceImpl:195-196` | Aplica el clima sin comparar los equipos | Muere. 1 falla, aserción sobre el estado: `NochePublicaServiceClimaFallasTest.siCambiaronLosEquiposMientrasSeConsultabaElClimaNoHaceNada`. Solo la detecta una clase con repositorio simulado. Clases: esa y `NochePublicaServiceClimaTest` |
| 13 | `Inscripcion:116` | `orden += 1000` en `volverAEspera` | Muere. 8 fallas, aserciones sobre órdenes o avisos: `InscripcionTest.unaConfirmadaVuelveAEsperaYConservaSuOrden`. `NochePublicaServiceQuitarEquipoTest`: `conUnaConfirmadaDeMasVuelveSoloLaUltima`, `despuesDeR20AlCancelarUnaConfirmadaSePromueveLaPrimeraDevuelta`, `conVeinticuatroYTresElCupoBajaA16YLasOchoUltimasQuedanPrimerasEnEspera`, `dosVecesSeguidasLaSegundaNoCambiaNada`, `soloRecibenElAvisoLasQueVuelvenALaLista`. `NochePublicaServiceRevisarEquiposTest.unEquipoQueNoEstaOperativoAplicaR20` (2 casos). Clases: esas tres |
| 14 | `NocheConsultasImpl:22` | `COMPROMETEN_EQUIPO` incluye CHARLA | Muere. 3 fallas, aserciones sobre `equipoComprometido`: `NocheConsultasImplTest.unaNocheQueNoEstaProgramadaNoComprometeAlEquipo` (CHARLA), `EquipoLibreEnCharlaTest.siElClimaNoCumpleElEquipoQuedaLibre` y `alQuitarElUltimoEquipoQuedaLibreAunqueSigaRegistrado`. Clases: `NocheConsultasImplTest`, `EquipoLibreEnCharlaTest` |
| 15 | `NochePublica:142` | `registrarClimaDesfavorable` no pasa a CHARLA | Muere. 6 fallas, aserciones sobre el estado o la excepción: `NochePublicaTest.conClimaDesfavorablePasaACharlaYQuedaEvaluada`, `noSeRegistraElClimaDesfavorableSiNoEstaProgramada` (2 casos); `NochePublicaServiceClimaTest.siNoCumplePasaACharlaQuedaEvaluadaYAvisaALasInscriptas`, `siUnEquipoNoRespondeEsaNocheNoSeEvaluaYLaOtraSi`; `EquipoLibreEnCharlaTest.siElClimaNoCumpleElEquipoQuedaLibre`. Clases: esas tres y `NochePublicaServiceClimaFallasTest` |

**La mutación 4, sin el bloqueo,** la detectan los 5 tests de concurrencia en las 3 corridas. Cuatro fallan con aserciones sobre el resultado real, y el quinto con un `verify`:

| Test | Tipo | Resultado | Por qué |
|---|---|---|---|
| `r20MientrasOtrasSeInscribenNoPasaElCupoNuevo` | Aserción | Confirmadas 1–16 y 21–24 | R20 no vio las inscripciones en curso |
| `r20MientrasOtrasCancelanMantieneLaRegla` | Aserción | Confirmadas 8–16 y 25–27 | R20 trabajó con datos viejos: quedan 12 confirmadas con gente en espera |
| `equiposDistintosALaVezBajanElCupoCadaUno` | Aserción | Cupo 24 en vez de 8 | Los tres parten de 32 y se pisan |
| `quitarLosDosEquiposALaVezPasaACharlaYAvisaUnaSolaVez` | Aserción | PROGRAMADA en vez de CHARLA | Los dos ven 2 equipos y ninguno es "el último" |
| `elMismoAvisoOchoVecesBajaElCupoUnaSolaVez` | Mockito, `verify` | 64 avisos en vez de 8 | Cada hilo devuelve a las mismas 8 personas |

**La mutación 2** la detecta un solo test de concurrencia, `elMismoAvisoOchoVecesBajaElCupoUnaSolaVez`, en las 3 corridas, con una aserción sobre el cupo: esperaba 16 y dio 1. Sin el control, cada hilo que ya había leído la noche vuelve a bajar el cupo aunque el equipo ya no esté.

**Las mutaciones 5 y 12** solo las detecta una clase con repositorio simulado. Fallan aserciones, pero el escenario existe solo porque el repositorio está simulado: que falle una sola noche, y que los equipos cambien mientras se consulta el clima. Solo con datos en la base no se pueden provocar; habría que intervenir en medio de la operación.

**La mutación 10** solo la detecta un `verify` sobre el spy de avisos, dentro de `NochePublicaServiceClimaTest`, que usa PostgreSQL real. Repetir el aviso escribe el mismo mensaje y el estado final no cambia, así que lo único que se puede observar es la cantidad de avisos.

**No probado:** está en la sección 17.

## 14. Configuración

| Clave | Archivo | Valor | Uso |
|---|---|---|---|
| `noches.evaluacion-clima-horas` | `noches.yml` | 24 | Ventana de R19 |
| `noches.visitantes-por-equipo` | `noches.yml` | 8 (perfil `demo`: 2) | Cupo al crear la noche. R20 no lo vuelve a leer: baja lo que aportó el equipo (`0024-noches-crear.md`, punto 10) |
| `reservas.sitio-por-defecto` | `reservas.yml` (de D) | 1 | Sitio de R19, leído con `SitioNochesProperties`. Si falta, el servicio no arranca (`0028-noches-r19-r20.md`, punto 12) |
| `reevaluacion.cron` | `reservas.yml` (de D) | Cada hora (perfil `demo`: cada minuto) | Cuándo corre la pasada |

Sin claves, dependencias, variables ni puertos nuevos: estas ya existían y esta tarea solo las usa.

Comandos: `cd ms-observaciones && ./mvnw clean test`, con Docker corriendo.

## 15. Integración con el resto

- **Ofrece:** los tres métodos de `NochePublicaService` del Anexo A.6, ahora reales: `quitarEquipo`, `evaluarNochesProximas` y `finalizarNochesTerminadas`. Las firmas no cambian, así que D y B no tocan su código.
- **Usa:**
  - `EquipamientoClient.obtenerEquipo` (B);
  - `EvaluadorFactibilidad.evaluarClima` (C);
  - `AvisoService.avisarVisitante`, el bean `Clock` y la clave `reservas.sitio-por-defecto` (D), que se lee con el record propio `SitioNochesProperties`.
- **Cambia en los contratos:** los Anexos A.2, A.4, A.5, A.6 y A.7 no cambian. En `docs/contratos/interfaces-observaciones.md` se suman notas, sin borrar texto (sección 5).
- **Sin flechas nuevas entre integrantes** en el grafo del plan (sección 1): `N --> EQ`, `N --> F` y `N --> AV` ya existen.
- **Para D, que revisa:** las tres notas y la sección nueva del contrato, los comentarios de `ArranqueTest` y `ReevaluacionService`, y las notas en `0017-reevaluacion-horaria.md` y `0019-noche-consultas-y-quitar-equipo-acotado.md`.
- **Para B:** no cambia nada de su código. Queda para hablar el evento atrasado (sección 17).
- **Para la tarea A.4:** el recorrido de punta a punta del proceso D.
- **No le corresponde:** decidir si un evento atrasado tiene que llegar a `quitarEquipo` (B), y las reglas del clima (C).

## 16. Relación con el enunciado

Las frases entre comillas son de `docs/enunciado.pdf`.

- **Reglas de negocio.** El enunciado pide identificar "reglas de negocio relevantes". R19 y R20 se aplican con sus valores límite probados (sección 13).
- **Colaboración entre componentes.** El enunciado pide "colaboración entre componentes" y evalúa especialmente "cómo se resuelven situaciones en las que otro componente no responde". R19 y R20 usan a ms-equipamiento en las dos direcciones: consulta en cada pasada y aviso por evento. Si no responde, se saltea el equipo, y si el evento falla, se reintenta (sección 11).
- **Sistemas externos.** El enunciado pide "integración con información proveniente de sistemas externos". R19 usa el pronóstico de Open-Meteo a través del evaluador de C, y nunca pasa una noche a charla por falta de datos. En la sección "Integración con una API pública externa", espera que el equipo pueda explicar "qué sucede cuando el servicio externo no se encuentra disponible o devuelve una respuesta inesperada". R19 cubre los dos casos: si Open-Meteo no responde, la noche sigue PROGRAMADA y se avisa una sola vez; y cualquier veredicto que no sea `FACTIBLE` ni `NO_FACTIBLE`, incluido `CLIMA_FUERA_DE_ALCANCE`, se trata como falta de datos (`0028-noches-r19-r20.md`, punto 6).
- **Errores.** El enunciado evalúa el "tratamiento de errores y situaciones excepcionales". Una noche que falla no frena a las demás, y repetir un aviso es seguro (secciones 11 y 13).
- **Robustez.** El enunciado evalúa la "robustez general de la solución". R20 contra inscripciones, cancelaciones y otras R20 se prueba con hilos reales y con la mutación que quita el bloqueo (sección 13).
- **Autorización y APIs REST.** No aplica en esta tarea: no agrega endpoints (sección 12).

## 17. Limitaciones y pendientes

- **Evento atrasado (para hablar con B).** Si el aviso de equipo no operativo llega cuando el equipo ya está reparado, `ReasignacionServiceImpl` igual llama a `quitarEquipo`. La noche baja el cupo, o pasa a CHARLA si era el último equipo, y no hay vuelta atrás. Las reservas sí están protegidas de ese caso (`0018-reasignacion.md`, punto 7). No se comprueba en R20 (sección 4.4): el arreglo natural está en el método de B (`0028-noches-r19-r20.md`, Consecuencias).
- **`avisoClimaNoConfirmado` es por noche.** Quien se inscribe después de ese aviso no lo recibe (`0028-noches-r19-r20.md`, punto 6).
- **Cada aviso reemplaza al anterior en `ultimoAviso`.** La inscripción muestra solo el último. Los anteriores quedan únicamente en el log.
- **Una noche que ya empezó y no terminó puede bajar el cupo.** También puede pasar a CHARLA si pierde el último equipo. Quien vuelve a la lista recibe el aviso, pero nadie se promueve (`0028-noches-r19-r20.md`, punto 10).
- **Un equipo que da 404 siempre deja sus noches sin evaluar.** `0028-noches-r19-r20.md`, punto 4, dice de su regla: "También vale para cualquier otro error al consultar un equipo, incluido un 404. ms-equipamiento no tiene baja de equipos, así que un 404 no debería ocurrir." Si ocurriera en todas las pasadas, el equipo no se quita, sus noches no se marcan ni se avisa y, como dice ese punto, "la noche queda sin evaluar y sigue PROGRAMADA" cuando la falla dura hasta el inicio. Hay un WARN en cada pasada. Que un 404 deje la noche sin cambios en la revisión lo prueba `NochePublicaServiceRevisarEquiposTest`.
- **Ningún test llega por el evento con el `quitarEquipo` real.** Los tres que pasan por `POST /internal/eventos/equipos-no-operativos` lo simulan: `EventoEquipoControllerTest` simula `ReasignacionService`, y `EventoEquipoFlujoTest` y `NochesSinTransaccionTest` simulan `NochePublicaService`.
- **Si una noche falla siempre, el evento responde 500 y ms-equipamiento lo reintenta sin tope de intentos.** Repetirlo es seguro (`0028-noches-r19-r20.md`, punto 8), pero el WARN se repite en cada vuelta. Cuando pasa el `fin` de la noche, `idsSinTerminarConEquipo` deja de traerla y el reintento puede terminar. Esto último sale de leer el código, y no tiene test.
- **El recorrido de punta a punta no se corrió.** Lo cubre la tarea A.4. Esta tarea no agrega rutas, y `/internal/**` no pasa por el Gateway.
- **Textos vencidos de otras integrantes, que no se tocaron:**
  - `README.md`, líneas 18 y 420 (de D; se le avisa al fusionar);
  - `0018-reasignacion.md`, líneas 47 y 75, `docs/integrantes/b/07-reasignacion.md` y el Javadoc de `EventoEquipoControllerTest:136` (de B; se le avisa en el MR).
- **La decisión `0028-noches-r19-r20.md` sigue en estado propuesta.** Pasa a aceptada en un MR chico aparte, desde develop. En ese MR también hay que actualizar "(estado: propuesta)" en la sección "Adiciones (decisión 0028)" del contrato.
