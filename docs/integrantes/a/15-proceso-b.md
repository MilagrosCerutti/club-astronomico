# 15 · Recorrido del proceso B: reevaluación horaria

Autora: Trinidad Sivoff (A) · MR: !76, fusionado · Revisora: Valentina Bolaño (D), autora de la reevaluación (plan 7.4) · Estado: revisado por D el 15/11/2026, sobre `develop`; sus correcciones van en la rama `docs/a-proceso-b-revision` (sección 13) · Rama: `docs/a-proceso-b` · Código: `develop` al 14/11/2026 (`a444362`) en el MR !76; actualizado a `a380711` (15/11/2026, con el MR !79 de D) en la revisión · Decisiones: no hay una decisión nueva; el recorrido usa `0006-clientes-http-observaciones.md`, `0008-reserva-state.md`, `0015-cierre-sesion.md`, `0017-reevaluacion-horaria.md`, `0018-reasignacion.md`, `0020-reserva-version.md`, `0028-noches-r19-r20.md` y `0029-evento-atrasado.md` · Modelos: `docs/procesos/proceso-a.md` (C, con su documento 08) y `docs/procesos/proceso-c.md` (D)

## 1. Objetivo funcional

Tener por escrito, en un solo lugar, qué hace la tarea que revisa las reservas y las noches una vez por hora sin que nadie lo pida, para poder explicarla en el oral sin la autora:

- en qué orden corre y por qué;
- qué decide con cada reserva: confirmar, advertir, cancelar sin penalidad o no tocarla;
- con qué token habla con los otros servicios, si no hay ninguna persona detrás;
- qué pasa si se cae cada API externa o cada servicio;
- cómo llama al cierre automático (B) y a las noches (A).

El recorrido es [`docs/procesos/proceso-b.md`](../../procesos/proceso-b.md). Este documento cuenta cómo se escribió, qué se decidió al escribirlo y qué quedó pendiente.

## 2. Relación con el dominio

- **Proceso B, pasos 1 a 7** (dominio §6). El recorrido sigue el orden del código (`0017-reevaluacion-horaria.md`, punto 2), y su primera tabla traduce cada paso de la pasada a los pasos del dominio:

  | Paso de la pasada (0017, punto 2) | Dominio, proceso B |
  |---|---|
  | 1. Reacomodos vencidos | Paso 5 (R16) |
  | 2. Estado de los equipos | Paso 1 (red de seguridad) |
  | 3. Cada reserva futura | Pasos 1 a 4 |
  | 4. Cierre automático | Paso 6 |
  | 5. Noches | Paso 7 (R19 y R20) |

- **Reglas:** R12 (falta de datos, nunca cancela), R14 (clima a 24 h o menos, inclusivo), R16 (reacomodo al llegar el turno), R19 y R20 (noches). También el cierre automático "más de 24 h" después del fin, estricto (decisión 0008, punto 4).
- **Dominio §8:** las filas de la reevaluación (Open-Meteo, ms-equipamiento), de la reasignación (ms-socios) y de las noches (Open-Meteo en R19), y los dos principios: nunca confirmar sin verificar, nunca cancelar por falta de datos.
- **Dominio §11:** CONDICIONAL → CONFIRMADA, CONFIRMADA o CONDICIONAL → CANCELADA, REACOMODO_PENDIENTE → CANCELADA y CONFIRMADA o CONDICIONAL → FINALIZADA, siempre por los métodos de `Reserva`.
- **Plan:** 7.4 (quién escribe y quién revisa), 2.2 (tokens), Anexo A.1, A.3, A.6 y A.7, C.5, C.6, C.9, 8.5 (perfil `demo`) y 9.2 (preguntas de práctica).

## 3. Responsabilidad arquitectónica

- **El recorrido es mío por el plan 7.4:** "Los recorridos de procesos los escribe alguien que no programó ese proceso y los revisa la autora principal". La reevaluación es de D (documento 05), y D lo revisa.
- **Una parte sí es mía:** el paso 5, `NochePublicaServiceImpl.evaluarNochesProximas` y `finalizarNochesTerminadas` (documento 12, decisión 0028). La reasignación y el cierre automático son de B, y el evaluador, de C.
- **Este MR no cambia código ni contratos de nadie.** Agrega dos archivos de documentación. Lo que encontré que no coincide se anota (sección 17) y no se arregla: los arreglos serían de sus dueñas y en otros MR.
- **No toqué `proceso-c.md`,** que es de D: lo que tiene desactualizado se lo avisé a D (sección 17).

## 4. Decisiones de diseño

Son decisiones sobre cómo escribir el recorrido, no sobre el sistema, así que no llevan una decisión nueva.

| Tema | Alternativas | Elegida y por qué |
|---|---|---|
| Esqueleto | a) Los pasos 1 a 7 del dominio; b) los cinco pasos de la 0017, punto 2 | **b),** con una tabla que traduce cada uno al dominio. Es el orden en que corre el código, así se puede seguir con el código abierto. El dominio numera distinto: su paso 5 (R16) corre primero |
| Reasignación y cierre automático | a) Volver a contarlos; b) enlazar `proceso-c.md` | **b),** flujos 2 y 3, más una línea con lo que hace hoy el código donde `proceso-c.md` quedó viejo (0029 en el paso 2 e INFO en el paso 4). Así no hay dos versiones de lo mismo, y el recorrido no depende de lo viejo |
| Tabla de caídas | a) Una tabla con lo que pasa; b) la misma, con una fuente y una evidencia por fila | **b).** Cada fila dice de dónde sale (decisión, documento o código con línea) y qué la prueba. Lo que sale solo de leer el código lleva la marca *"leído del código, sin fuente ni prueba"* |
| Diferencias con la 0017 y el documento 05 | a) Arreglarlas; b) anotarlas | **b),** en dos lugares: una tabla corta en el recorrido, que sirve para el oral, y el detalle con lo que se podría hacer, en la sección 17 de este documento |
| Diagramas | a) Uno por paso, como `proceso-c.md`; b) uno de la pasada completa | **b).** La pasada es una sola secuencia, y los veredictos del clima quedan más claros en una tabla que en un `flowchart` |
| Evidencia | a) Volver a correr las colecciones; b) citar las corridas registradas | **b).** La tarea es documental: se citan las corridas de D (documento 10) y de A (documento 13) y los tests de los documentos 05 y 12. Lo que no tiene ninguna de las dos se dice |
| "Se renueva 60 s antes de vencer" (`proceso-c.md`) | Copiarlo | **En el MR !76 no se escribió,** porque es un valor por defecto de Spring, no está en nuestro código, y no lo verifiqué. El recorrido decía que el token se reutiliza hasta que vence, y que eso dura 300 s. **Estaba mal, y lo marcó D en la revisión:** el proveedor de client credentials de Spring (`ClientCredentialsOAuth2AuthorizedClientProvider`, de `spring-security-oauth2-client` 6.5.11) empieza con un `clockSkew` de 60 s y pide uno nuevo 60 s antes de que venza. `ClientesHttpConfig.java:83-85` no lo cambia. Ahora el recorrido dice que se reutiliza unos 4 minutos, igual que `proceso-c.md` (sección 13) |
| Cuándo se nota una caída de Keycloak | Omitirlo | **Se agregó,** marcado *"leído del código, sin prueba"*: con el cron horario se nota enseguida, y en el perfil `demo` puede tardar hasta unos 4 minutos (sección 17). El MR !76 decía 5 minutos, porque no contaba los 60 s del `clockSkew` |
| Referencias en "Para el oral" | Enlaces a las secciones | **El nombre de la sección, como texto.** Los títulos con "·" generan anclas poco confiables en GitLab |
| "Para el oral" | Dentro del commit de las diferencias | **Un commit aparte,** al final del archivo, con las cuatro preguntas del plan 9.2 sobre el proceso B |

## 5. Estructura de archivos

| Archivo | Nuevo o modificado | Responsabilidad |
|---|---|---|
| `docs/procesos/proceso-b.md` | Nuevo | El recorrido: piezas, cuándo corre, los cinco pasos, token, caídas, diagrama, evidencia, diferencias, fuentes y preguntas para el oral |
| `docs/integrantes/a/15-proceso-b.md` | Nuevo | Este documento |

Commits del MR !76, en la rama `docs/a-proceso-b`:

| # | Commit | Mensaje | Qué agrega a `proceso-b.md` |
|---|---|---|---|
| 1 | `b6e88ad` | `docs(proceso-b): agrega el recorrido con las piezas y las fuentes` | Encabezado, piezas, cuándo corre y fuentes |
| 2 | `b2b1601` | `docs(proceso-b): describe los cinco pasos de una pasada` | "Una pasada, paso por paso", el orden y las transacciones |
| 3 | `f07faf8` | `docs(proceso-b): agrega el token de cada llamada` | "Qué token viaja en cada llamada" |
| 4 | `a661b27` | `docs(proceso-b): agrega qué pasa si cae cada API o servicio` | La tabla de caídas y lo que no se probó |
| 5 | `241f351` | `docs(proceso-b): agrega el diagrama de secuencia y la evidencia de punta a punta` | El diagrama y la evidencia |
| 6 | `f5cc5af` | `docs(proceso-b): anota las diferencias con la 0017 y el documento 05` | La tabla de diferencias |
| 7 | `5663287` | `docs(proceso-b): agrega las preguntas para el oral` | "Para el oral" |
| 8 | `3f0e772` | `docs(proceso-b): corrige la respuesta sobre la CONDICIONAL reasignada` | La respuesta corta de la fila 2 de "Para el oral" (sección 13) |
| 9 | `8c612c4` | `docs(proceso-b): agrega el documento 15 de A` | Este documento |

Commits de la revisión de D, en la rama `docs/a-proceso-b-revision` (sección 13):

| # | Commit | Mensaje | Qué cambia |
|---|---|---|---|
| 1 | `a4b0e8d` | `docs(proceso-b): aplica la revisión de D en el recorrido` | `proceso-b.md`: la fila de la 0029, guardar siempre, el token, la URL de la elegibilidad, los rangos y el reintento en cada pasada |
| 2 | `b67abcf` | `docs(proceso-b): aplica la revisión de D en el documento 15` | Este documento: encabezado, secciones 4, 5, 13 y 17 |
| 3 | `c4905a5` | `docs(proceso-b): actualiza el recorrido al MR !79 de D` | `proceso-b.md`: el paso de los equipos aparte, el WARN nuevo, las líneas de `ReevaluacionService`, la diferencia 1 resuelta y el commit del código |
| 4 | — | `docs(proceso-b): actualiza el documento 15 al MR !79 y al README` | Este documento: encabezado, secciones 5, 7, 11, 13, 15 y 17 |

## 6. Explicación del código

Lo que hay que tener claro de cada clase para contar el recorrido. El detalle, con archivo y línea, está en `proceso-b.md`.

- **`ReevaluacionTarea`** (D). Solo tiene el `@Scheduled(cron = "${reevaluacion.cron}")` y llama a `ReevaluacionService.ejecutar`. Existe para separar "cuándo corre" de "qué hace": así la pasada se prueba sin esperar al reloj. La llama Spring, en el hilo `scheduling-1`.
- **`ReevaluacionConfig`** (D). Tiene `@EnableScheduling`. Está en `reevaluacion/` y no en la clase principal para que los `@WebMvcTest` y `@DataJpaTest` no activen la tarea.
- **`ReevaluacionService`** (D). El orquestador, sin transacción. Lo llama la tarea.
  - `ejecutar`: toma un solo `ahora` y corre los bloques en orden, cada uno dentro de `paso(nombre, accion)`, un `try` que registra el WARN y sigue con el siguiente;
  - `cancelarReacomodosVencidos`: el paso 1, una reserva por vez;
  - `revisarEquipos` y `reasignarReservasDe`: el paso 2. Una consulta por equipo, el mapa `operativos` y la llamada a `procesarEquipoNoOperativo`, con un WARN distinto para cada falla;
  - `reevaluarReservasFuturas` y `reevaluarUna`: el paso 3. Una REACOMODO_PENDIENTE va a `reintentar`, y las demás, a `ReevaluadorReserva`;
  - `cerrarAutomaticamente`, `terminadasAntesDelCierre` y `registrarCerradas`: el paso 4 y la línea de V7;
  - `cambioMientrasSeProcesaba`: el INFO del choque de versión.
- **`ReevaluadorReserva`** (D). Una sola reserva. Existe aparte para que esa lógica se pruebe sola (0017, punto 1, modificado por la 0020). La llama `ReevaluacionService`.
  - `cancelarReacomodoVencido`: R16;
  - `reevaluar`: relee la reserva y decide por su estado y por si su equipo está en `operativos`;
  - `evaluar`: cielo solo si falta, clima siempre, y un `switch` por veredicto (`climaCumple`, `climaNoCumple`, `climaFueraDeAlcance`, `openMeteoNoResponde`). Devuelve el aviso o `null`;
  - `guardarYAvisar`: la única escritura, en una transacción corta con `TransactionTemplate`, con el aviso después del control de versión.
- **Lo que la pasada llama de las demás:** `EquipamientoClient.obtenerEquipo` (B), `EvaluadorFactibilidad.evaluarCielo` y `evaluarClima` (C), `ReasignacionService.procesarEquipoNoOperativo` y `reintentar` (B), `CierreService.cerrarAutomaticamente` (B) y `NochePublicaService.evaluarNochesProximas` y `finalizarNochesTerminadas` (A). Todas son interfaces del Anexo A.6, y son las flechas del grafo del plan (`RE --> F, CI, N, EQ, AV`).

## 7. Flujo de ejecución

No hay Gateway ni controller: la pasada no es un pedido HTTP. El flujo es tarea → orquestador → (reevaluador, clientes, servicios de B, C y A) → base.

1. Spring dispara `ReevaluacionTarea.ejecutar` con el cron.
2. `ReevaluacionService.ejecutar` toma `ahora` y corre seis bloques: reacomodos vencidos, equipos, reservas futuras, cierre automático y las noches en dos. El mapa `operativos` pasa del bloque de los equipos al de las reservas futuras (MR !79 de D).
3. Cada cambio se guarda al final, en una transacción corta por reserva o por noche. Las llamadas remotas van siempre fuera de una transacción.

El diagrama de secuencia completo está en `proceso-b.md`, "Diagrama de secuencia". Se dibuja entero en mermaid.live y en la vista previa de GitLab del MR !76.

## 8. Interacciones

| Con qué | Qué se pide | Token | Si falla |
|---|---|---|---|
| ms-equipamiento | `GET /internal/equipos/{id}`: estado y umbral de viento (paso 2 y noches) | `club-servicio` | Ese equipo no se toca en esta pasada, ni sus reservas ni sus noches |
| ms-socios | Solo desde la reasignación: `GET /internal/socios/{sub}/elegibilidad` | `club-servicio` | La reserva queda en REACOMODO_PENDIENTE; R16 la cancela al llegar el turno |
| Horizons y Open-Meteo | Cielo y clima, por el evaluador de C | Ninguno | `…_SIN_VERIFICAR`: nunca se cancela por falta de datos |
| Keycloak | El token de `club-servicio`, cuando el guardado venció | — | Igual que si cayera ms-equipamiento, *leído del código, sin fuente ni prueba* para el paso 2 y las noches |
| PostgreSQL | Las listas y los guardados | Usuario del esquema `observaciones` | El bloque falla con un WARN, y no cambia nada |

El detalle, con fuente y evidencia por fila, está en `proceso-b.md`, "Qué token viaja en cada llamada" y "Qué pasa si cae cada API o servicio".

## 9. Persistencia

No aplica en el sentido de tablas nuevas: este MR no cambia el esquema. Lo que la pasada usa de la base, para poder explicarlo:

| Consulta (`ReservaConsultas`, de D) | Qué devuelve | Paso |
|---|---|---|
| `reacomodosEmpezados(ahora)` | Ids de las REACOMODO_PENDIENTE con `inicio <= ahora` | 1 |
| `equiposConReservasFuturas(ahora)` | Equipos, sin repetir, de las CONFIRMADA o CONDICIONAL con `inicio > ahora` | 2 |
| `futurasActivas(ahora)` | Ids de las CONFIRMADA, CONDICIONAL o REACOMODO_PENDIENTE con `inicio > ahora` | 3 |
| `pendientesDeCierre(instante)` | CONFIRMADA o CONDICIONAL con `fin < instante`. D la llama con `ahora`, para la línea de V7, y B con `ahora - 24 h` | 4 |
| `buscarPorId(id)` | La reserva, para releerla antes de cambiarla | 1 a 4 |

Las escrituras van por `ReservaComandos.guardar`, con `@Version` (decisión 0020): una transacción corta por reserva. Las noches usan su propio repositorio, con una transacción por noche que empieza con `buscarBloqueada` (decisión 0028, punto 2).

## 10. Validaciones y reglas

| Regla | Clase y método | Borde |
|---|---|---|
| R16 | `ReevaluadorReserva.cancelarReacomodoVencido` | `inicio <= ahora`, solo si sigue en REACOMODO_PENDIENTE |
| Proceso B, paso 2 (cielo pendiente) | `ReevaluadorReserva.evaluar` | Solo una CONDICIONAL con `CIELO_SIN_VERIFICAR`. `NO_FACTIBLE` cancela con `NO_VIABLE` |
| Proceso B, paso 3, y R12 | `climaCumple` | Pasa a CONFIRMADA solo si el cielo ya está verificado |
| R14 | `climaNoCumple` | `inicio - ahora <= reevaluacion.cancelacion-clima-horas` (24), inclusivo |
| C.5, fuera de alcance | `climaFueraDeAlcance` | Una CONDICIONAL queda sin advertencias de clima; una CONFIRMADA no cambia |
| Dominio §8, Open-Meteo caído | `openMeteoNoResponde` y `estaFueraDelAlcance` | Suma `ESTADO_NO_CONFIRMADO`, salvo con `fin > ahora + 16 días` |
| Proceso B, paso 4, y C.5 | `evaluar` | Avisa solo si cambió el estado o el conjunto de advertencias |
| Proceso B, paso 6 | `CierreServiceImpl.cerrarAutomaticamente` (B) | `fin < ahora - 24 h`, estricto |
| R20 en la pasada | `NochePublicaServiceImpl.evaluarNochesProximas` → `quitarEquipo` (A) | Noches PROGRAMADAS con `fin > ahora`, también las que están en curso |
| R19 | `NochePublicaServiceImpl.evaluarNochesProximas` (A) | `ahora < inicio` e `inicio - ahora <= noches.evaluacion-clima-horas` (24), inclusivo |
| Fin de la noche | `NochePublicaServiceImpl.finalizarNochesTerminadas` (A) | `fin <= ahora` |
| "El estado solo por State" | `ReevaluadorReserva` | `cancelar`, `confirmar` y `registrarEvaluacion`; nunca `dejarCondicional` (0008, punto 6) |

## 11. Manejo de errores

No hay endpoints, así que nada responde un código HTTP ni un ProblemDetail: las fallas quedan en el log de ms-observaciones. Las líneas que hay que saber buscar:

| Línea | Nivel | Quién la escribe | Qué significa |
|---|---|---|---|
| `No se pudo <paso> en esta reevaluación` | WARN | `ReevaluacionService.paso` | Falló un bloque entero; los siguientes corren igual |
| `La reserva N queda como estaba en esta reevaluación` | WARN | `ReevaluacionService` | Falló una reserva; las demás siguen |
| `La reserva N cambió mientras se reevaluaba: …` | INFO | `ReevaluacionService` | Choque de versión: no es un error (0020, punto 5) |
| `No se pudo revisar el equipo N: sus reservas quedan como estaban en esta reevaluación` | WARN | `ReevaluacionService.revisarEquipos` | ms-equipamiento no respondió por ese equipo |
| `No se terminó de procesar el equipo N: lo que ya se guardó queda así, …` | WARN | `ReevaluacionService.reasignarReservasDe` | `procesarEquipoNoOperativo` lanzó, por cualquiera de sus tres causas. El texto es del MR !79 de D (sección 17) |
| `Reserva N cerrada automáticamente, sin horas ni inasistencia` | INFO | `ReevaluacionService.registrarCerradas` | Evidencia de V7 |
| `La reserva N queda en REACOMODO_PENDIENTE: no se pudo verificar un equivalente` | WARN | `ReasignacionServiceImpl` (B) | Una consulta de la reasignación falló |
| `El equipo N volvió a estar operativo: no se quita de sus noches` | INFO | `ReasignacionServiceImpl` (B) | 0029 |
| `La reserva N ya no está pendiente de cierre` y `La reserva N cambió mientras se cerraba automáticamente: …` | INFO | `CierreServiceImpl` (B) | No son errores |
| `No se pudo cerrar automáticamente la reserva N` | WARN | `CierreServiceImpl` (B) | Se reintenta en la pasada siguiente |
| `No se pudo revisar el equipo N: sus noches quedan como estaban en esta pasada` | WARN | `NochePublicaServiceImpl` (A) | ms-equipamiento no respondió, o falló `quitarEquipo` (sección 17) |
| `La noche N no se evalúa en esta pasada: falta el dato de alguno de sus equipos` | WARN | `NochePublicaServiceImpl` (A) | R19 sin el umbral completo |
| `No se pudo verificar Horizons; …` y `No se pudo verificar Open-Meteo; …` | WARN | `EvaluadorFactibilidadImpl` (C) | La API externa no respondió; el veredicto queda `…_SIN_VERIFICAR` |
| `Aviso al socio … sobre la reserva N: …` | INFO | `AvisoServiceImpl` (D) | El aviso que se guardó |

## 12. Seguridad

- **Sin endpoints, roles ni propiedad:** la pasada no tiene usuario (dominio §2, "rol técnico").
- **Token:** todas sus llamadas a ms-equipamiento y a ms-socios salen con el de `club-servicio`, también los `GET`, porque en `scheduling-1` no hay persona en el contexto de seguridad (`TokenInterceptor`; decisión 0006, punto 2). Horizons y Open-Meteo no reciben ningún token.
- **Endpoints internos:** `GET /internal/equipos/{id}` pide un token válido de cualquier rol (`isAuthenticated()`), y la elegibilidad acepta SERVICIO para cualquier `sub`. Con el token de un socio, la elegibilidad de otro daría 403. Por eso la reasignación nunca corre dentro del pedido de una persona (0015, punto 13).
- **El Gateway no participa:** las llamadas a `/internal/**` van por la red interna, y el Gateway no tiene ruta para ese prefijo (Anexo A.1). Cada servicio igual exige el JWT.

## 13. Pruebas

**No se agregaron ni se corrieron tests:** el MR es documental. Cómo se controló lo que dice el recorrido:

- **Contra el código de `a444362`, y después de `a380711`:** cada afirmación sobre el código lleva su archivo y su línea. Si el código cambia, las líneas pueden correrse: el encabezado del recorrido dice de qué commit es. En la revisión, el único archivo de código que había cambiado desde `a444362` era `ReevaluacionService.java` (MR !79), y se actualizaron sus líneas.
- **Contra las fuentes:** cada fila de la tabla de caídas dice de qué decisión o documento sale. Lo que no tiene fuente está marcado.
- **Evidencia citada, no repetida:** las corridas del 10/11/2026 de la colección del proceso B (documento 10 de D, sección 13), la colección del proceso D (documento 13 de A, sección 13) y los tests de los documentos 05 de D y 12 de A.
- **El diagrama:** se dibuja entero en mermaid.live y en la vista previa de GitLab del MR !76.

**Lo que encontré al escribirlo:**
- **En "Para el oral", la respuesta corta de la fila 2** (la CONDICIONAL reasignada) decía que en esa pasada no se evalúa, porque su equipo nuevo no está en `operativos`. No siempre es así. Si la reasignó el paso 2 y el equipo nuevo ya estaba en `operativos` (tiene otras reservas futuras y respondió OPERATIVO), `reevaluar` la evalúa en esa misma pasada con el umbral nuevo ([ReevaluadorReserva.java:82-85](../../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/reevaluacion/ReevaluadorReserva.java#L82-L85); 0017, punto 4, "un equipo que no estaba en la lista"). El paso 3 del recorrido ya lo decía bien. Lo encontré al releer el paso 3 para la sección 17, después del commit 7, y se corrigió en el commit 8 (`3f0e772`).

Corregido antes de cada commit:
- En la tabla de caídas, la fila de Keycloak decía que R20 seguía funcionando sin token. No es así: en la pasada, R20 corre después de una consulta a ms-equipamiento, que necesita el token. Quedó dicho que, sin token, `operativos` queda vacío y no se evalúa ninguna reserva.
- R20 avisa a quién corresponde según el caso: a las inscripciones CONFIRMADA y EN_ESPERA si la noche pasa a CHARLA, y solo a las que vuelven a la lista si baja el cupo. La primera versión decía "en los dos casos se avisa".

**La revisión de D (plan 7.4).** D revisó el MR !76 el 15/11/2026, sobre `develop`, después de que se fusionara. Todo lo que encontró lo verifiqué contra el código antes de corregirlo, y coincidí en todo. Se corrigió en la rama `docs/a-proceso-b-revision` (commits en la sección 5):
- **La fila de la 0029, en la tabla de caídas,** no decía que las reservas del equipo pasan a REACOMODO_PENDIENTE sin aviso. Si ms-equipamiento cae, `decidir` hace la misma consulta y también falla (`ReasignacionServiceImplTest.siNoSePuedeSaberElEstadoDelEquipoQuedaPendiente`). Además decía "la pasada siguiente lo repite", y en el caso típico no es así: si todas las reservas quedaron pendientes, el equipo ya no aparece en `equiposConReservasFuturas`. R20 llega por la revisión de equipos del paso 5 o por el evento.
- **El diagrama** decía "guardar y avisar si cambió". `reevaluar` guarda siempre que el equipo está en `operativos`, y avisa solo si cambió ([ReevaluadorReserva.java:82-85](../../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/reevaluacion/ReevaluadorReserva.java#L82-L85) y [116](../../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/reevaluacion/ReevaluadorReserva.java#L116)). Lo corregí también en el paso 3, punto 4, con un matiz *leído del código, sin prueba*: en el caso típico el UPDATE sale por el `evaluadoEn` nuevo, salvo cuando no queda nada que escribir (una CONFIRMADA fuera de alcance, o Open-Meteo caído con las mismas advertencias).
- **El token de servicio** se reutiliza unos 4 minutos y no 5, por el `clockSkew` de 60 s (sección 4). Cambió en "Cómo se consigue ese token" y en la fila de Keycloak.
- **Menores:** a la URL de la elegibilidad le faltaba `?habilitacion=` (en la tabla de tokens y en la fila de ms-socios); el rango de `evaluarNochesProximas` no incluía `aplicarR19` (ahora es 132-214); el enlace de la diferencia 2 iba solo a la línea 133 (ahora cubre de la 82 a la 226).
- **El reintento doble en la misma pasada** se repite en cada pasada, no una sola vez, si el equipo tiene otra reserva CONFIRMADA o CONDICIONAL. Cambió en `proceso-b.md` ("Por qué en este orden") y en la sección 17.
- **El WARN de la 0029** también sale si falla `quitarEquipo` (sección 17).

**Lo que no se probó** (también en `proceso-b.md`, "Qué pasa si cae cada API o servicio"):
- Horizons caído en la reevaluación, por el Gateway: la colección del proceso B usa siempre Horizons `despejado`.
- ms-equipamiento caído durante una pasada, de punta a punta.
- Keycloak detenido en el stack.
- La recuperación después de una caída de ms-observaciones.
- Open-Meteo caído en R19, por el Gateway.
- El circuit breaker de ms-socios durante el criterio 5 (documento 10, sección 13).
- Cuánto dura una pasada con todo caído.
- Ninguna de las afirmaciones marcadas *"leído del código"* (sección 17).

## 14. Configuración

No hay dependencias, variables ni puertos nuevos. Los parámetros que aparecen en el recorrido:

| Clave | Valor | Archivo | Dueña | Para qué |
|---|---|---|---|---|
| `reevaluacion.cron` | `0 0 * * * *`; `0 * * * * *` en `demo` | `reservas.yml` | D | Cuándo corre la pasada |
| `reevaluacion.cancelacion-clima-horas` | 24 | `reservas.yml` | D | R14 |
| `reservas.cierre-automatico-horas` | 24 | `reservas.yml` | D (la lee `CierreProperties`, de B) | Cierre automático |
| `factibilidad.pronostico-alcance-dias` | 16 | `factibilidad.yml` | C | Alcance si Open-Meteo no responde |
| `factibilidad.cache.pronostico-minutos` | 60 | `factibilidad.yml` | C | Caché del pronóstico |
| `noches.evaluacion-clima-horas` | 24 | `noches.yml` | A | Ventana de R19 |
| `resilience4j` (`socios`, `equipamiento`) | 4 intentos, 0,5/1/2 s, circuito 50 % en 10, 30 s | `clientes.yml` | B | Reintentos hacia los servicios |
| `resilience4j` (`horizons`, `openmeteo`) | Los mismos valores | `factibilidad.yml` | C | Reintentos hacia las APIs externas |

En los tests, `reevaluacion.cron=-` apaga la tarea (0017, punto 12). En el perfil `demo`, `DEMO_DESFASERELOJ` desplaza el `Clock` (plan 8.5).

## 15. Integración con el resto

- **No cambia ningún contrato:** rutas, JSON, enums, códigos de error, interfaces ni parámetros del Anexo A. Describe los de A.6 tal como están.
- **Se apoya en los otros recorridos:** enlaza los flujos 2 y 3 de `proceso-c.md` en lugar de repetirlos, y usa `proceso-a.md` para el token de las APIs externas.
- **Qué no le corresponde:**
  - corregir `proceso-c.md`, que es de D;
  - cambiar el código de la reevaluación (D), de la reasignación y el cierre (B) o del evaluador (C);
  - actualizar el README general (D). D ya lo actualizó en `d543590`: la línea 648 dice que el recorrido lo escribió A (MR !76) y lo revisó D.

## 16. Relación con el enunciado

- **Defensa oral:** el enunciado pide que cualquier integrante pueda explicar cualquier parte. El recorrido lo escribe quien no programó la reevaluación (plan 7.4), y termina con las preguntas del plan 9.2 que tocan el proceso B.
- **Colaboración entre componentes y qué pasa cuando uno no responde:** la tabla de caídas cubre las dos APIs externas, los dos servicios, Keycloak, la base y el propio ms-observaciones.
- **Tareas programadas:** la pasada es una de las dos tareas `@Scheduled` del dominio, con ventanas de tiempo, una transacción por reserva y fallas aisladas.
- **Seguridad entre servicios:** el token de servicio en un hilo sin persona.

## 17. Limitaciones y pendientes

**Revisión de D (plan 7.4).** Hecha el 15/11/2026, sobre `develop`, con el MR !76 ya fusionado. Lo que encontró en mis dos archivos está corregido (sección 13). Dos cosas que encontré yo las arregló D en su código, en el MR !79 (`fix/d-reevaluacion-pasos`, documento 15 de D):
- **La revisión de los equipos va en su propio paso.** Antes compartía un `paso(...)` con las reservas futuras (diferencia 1, abajo). Ahora, si falla, las REACOMODO_PENDIENTE se reintentan igual.
- **El WARN de `reasignarReservasDe`** tiene un texto que vale para las tres causas por las que puede lanzar `procesarEquipoNoOperativo` (abajo, "Dos WARN").

Lo que D deja afuera del MR !79: el reintento doble en la misma pasada, que queda como limitación conocida (abajo), y un test que mire si sube `@Version` cuando la pasada guarda una reserva sin cambios.

**`proceso-c.md` (de D), avisado a D.** Dos puntos ya no describen el código. No toqué su archivo, y el recorrido del proceso B dice lo que hace hoy el código en esos dos lugares:
- **2.7:** sigue el "evento atrasado" como una limitación conocida. Lo resolvió `0029-evento-atrasado.md`: antes de `quitarEquipo` se consulta el equipo, y si volvió a estar operativo no se quita de sus noches ([ReasignacionServiceImpl.java:85-89](../../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/reasignacion/ReasignacionServiceImpl.java#L85-L89)).
- **Flujo 3:** dice que el choque de versión del cierre automático sale como WARN con stack trace. Hoy es INFO ([CierreServiceImpl.java:54-57](../../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/cierre/CierreServiceImpl.java#L54-L57)).

**Dos WARN que no decían bien qué pasó.** Este MR no toca código. El primero sigue pendiente, y el segundo lo resolvió D en el MR !79.
1. **El mío, en `NochePublicaServiceImpl.revisarEquipos`** ([162-165](../../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/noche/NochePublicaServiceImpl.java#L162-L165)). `quitarEquipo` va dentro del mismo `try` que la consulta del equipo. Si `quitarEquipo` lanza porque falló una de sus noches (0028, punto 11), el `catch` escribe `No se pudo revisar el equipo N: sus noches quedan como estaban en esta pasada`. Pero las noches que se procesaron antes de la falla ya cambiaron, cada una en su transacción. Es el mismo caso que D resolvió para las reservas en su documento 12: dos fallas distintas con dos WARN distintos. **Posible arreglo, mío y en otro MR:** atrapar aparte la falla de `quitarEquipo`, con un WARN que diga que algunas noches pudieron cambiar.
2. **El de la 0029, en `ReevaluacionService.reasignarReservasDe`** ([214-221](../../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/reevaluacion/ReevaluacionService.java#L214-L221)). Con la 0029, `procesarEquipoNoOperativo` vuelve a consultar el equipo al final, antes de `quitarEquipo` ([ReasignacionServiceImpl.java:85](../../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/reasignacion/ReasignacionServiceImpl.java#L85) y [100-102](../../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/reasignacion/ReasignacionServiceImpl.java#L100-L102)). Si esa consulta falla, la excepción sale aunque todas las reservas se hayan procesado bien, y en `a444362` D escribía `No se pudieron procesar todas las reservas del equipo N: se vuelve a intentar en la pasada siguiente`. La causa real (la consulta del equipo para R20) solo se ve en el stack trace. La 0029 lo anticipa en sus Consecuencias para D, pero no dice qué texto lleva. **El mismo WARN sale también si falla `quitarEquipo`** en alguna noche: las reservas y las noches anteriores a la falla ya cambiaron (0028, punto 11), y el texto tampoco lo dice. Lo encontró D en la revisión. **Lo resolvió D en el MR !79:** el texto nuevo, `No se terminó de procesar el equipo N: lo que ya se guardó queda así, y sus reservas activas y sus noches se vuelven a revisar en las pasadas siguientes`, vale para las tres causas, y la causa exacta queda en el stack trace (documento 15 de D, sección 4).

**Una REACOMODO_PENDIENTE de un equipo no operativo se reintenta dos veces en la misma pasada.** *Leído del código, sin prueba;* D lo confirma en su documento 15, sección 17.
- **Por qué pasa:** `procesarEquipoNoOperativo` recorre todas las reservas activas del equipo, incluidas las pendientes. Después, `futurasActivas` incluye REACOMODO_PENDIENTE y se lista después del paso 2 ([ReevaluacionService.java:137-138](../../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/reevaluacion/ReevaluacionService.java#L137-L138)). Entonces `reevaluarUna` llama a `reintentar` sobre la misma reserva.
- **Qué cuesta:** las consultas a ms-equipamiento y a ms-socios se repiten, con sus reintentos. Con ms-socios caído, quedan dos WARN `La reserva N queda en REACOMODO_PENDIENTE` de `scheduling-1` en la misma pasada.
- **Qué no cambia:** el resultado. `aplicar` relee la reserva, no la vuelve a pasar a reacomodo y no avisa (`proceso-c.md`, 2.9).
- **Cuándo pasa:** en la pasada en que el paso 2 la deja pendiente y, **en cada pasada,** si el equipo todavía tiene otra reserva CONFIRMADA o CONDICIONAL, porque esa lo trae de nuevo a `equiposConReservasFuturas`. Si no tiene otra, el equipo ya no aparece, y la pendiente se reintenta una sola vez por pasada. Por eso en el criterio 5 del proceso B se vio un solo WARN de `scheduling-1` por minuto: la reserva ya venía pendiente por el evento (documento 10, sección 13).
- **D lo deja como limitación conocida** (documento 15 de D, sección 17): la 0017, punto 4, dice que una pendiente se reintenta, y saltearla pediría una decisión, para un costo que hoy es solo tiempo y log.

**Diferencias con la 0017 y el documento 05** (tabla corta en `proceso-b.md`), con lo que se podría hacer:

| # | Diferencia | Qué se podría hacer |
|---|---|---|
| 1 | En `a444362`, los pasos 2 y 3 compartían un solo `paso(...)` | **Resuelta en el MR !79 de D,** como se proponía acá: `revisarEquipos` tiene su propio bloque y le pasa el mapa `operativos` al paso 3 (`ReevaluacionService.java:64-74`). Lo que se perdía, el reintento de las REACOMODO_PENDIENTE cuando falla la consulta de equipos, ahora lo prueba `siNoSePuedenListarLosEquiposIgualReintentaLasPendientes` (documento 15 de D, sección 13) |
| 2 | "Un solo `ahora`" no alcanza a la reasignación ni a las noches | Nada: haría falta cambiar firmas del Anexo A.6 para algo que no cambia ningún resultado conocido |
| 3 | "Una consulta por equipo" vale solo para el paso 2 | Nada en este MR. Compartir el mapa con las noches también cambiaría A.6 |
| 4 | El documento 05 describe los MR !27 y !31 | Nada: los documentos de MR fusionados no se tocan, y su encabezado ya remite a la 0020 |
| 5 | La línea de V7 no está en la 0017 | Nada: es una adición del documento 10 de D |

**Lo marcado *"leído del código, sin fuente ni prueba"*** en el recorrido, para que nadie lo presente como probado:
- **R14 después de una caída de ms-observaciones:** una reserva cuyo turno empezó durante la caída ya no se reevalúa (`futurasActivas` pide `inicio > ahora`). Queda CONFIRMADA o CONDICIONAL y después se cierra, a mano o sola.
- **Keycloak caído, en el paso 2 y en la revisión de equipos de las noches:** el mismo efecto que con ms-equipamiento caído. Solo la parte de la reasignación tiene fuente (`proceso-c.md`).
- **Cuándo se nota una caída de Keycloak:** Keycloak emite el token por 300 s, y Spring pide uno nuevo 60 s antes de que venza, así que se reutiliza unos 4 minutos. Con el cron horario, cada pasada pide uno nuevo y la caída se nota enseguida, salvo que otra llamada lo haya pedido en los 4 minutos anteriores. En `demo` puede tardar hasta unos 4 minutos.
- **Cuándo sale el UPDATE de una reserva evaluada:** en el caso típico, por el `evaluadoEn` nuevo, aunque no cambie nada más. No sale cuando no queda nada que escribir. Ningún test mira `@Version` en este caso.
- **Diferencia 2:** que el `ahora` propio de B y de A no cambie ningún resultado.
- **El reintento doble de la misma pasada** (arriba).

**README general (D):** resuelto. D lo actualizó en `d543590`, y la línea 648 dice que el recorrido lo escribió A (MR !76) y lo revisó D.
