# 13 · Recorrido del proceso D (noches públicas) y correcciones de la verificación del Hito 3
Autora: Milagros Cerutti (B) · MR: !85 · Revisora: Trinidad Sivoff (A), autora principal del proceso D (plan 7.4) · Estado: escrito. Parte 1: la guarda de F21 probada en Bruno el 15/11/2026; lo demás son textos. Parte 2: verificado contra el código de `develop`, sin corridas nuevas (la evidencia es la ya registrada). Revisado por A después del merge del !85 y corregido en el !100 (merged) · Rama: `docs/b-proceso-d` · Tarea: B.3 · Base: `develop` en `4ccc14c` · Decisiones: no hay una decisión nueva (sección 4); la próxima libre es la 0030 · Entregable: `docs/procesos/proceso-d.md` · Origen de la parte 1: la verificación del Hito 3 de D ([documento 14 de D](../d/14-verificacion-hito-3.md), secciones 4.3, 13 y 17) y su arreglo de la reevaluación ([documento 15 de D](../d/15-reevaluacion-pasos.md), sección 17)

## 1. Objetivo funcional

La tarea tiene dos partes, en un solo MR.

**Parte 1 · Corregir lo mío que encontró D al verificar el Hito 3.** D siguió el README desde un clon limpio y anotó lo que no coincidía en archivos míos. Además, su arreglo de la reevaluación (MR !79) cambió un aviso del log que yo cito. Son correcciones de texto y de la colección del proceso C:
- **F14:** la primera línea de `.env.example` contradecía al README;
- **F17:** los pasos a mano de la colección del proceso C traían solo los comandos de Git Bash para el `.env`;
- **F21:** en el recorrido 9 (evento atrasado), el Runner podía crear la noche y pasarla a CHARLA, y esa franja quedaba tomada para el instructor;
- **el tiempo del 503 con un servicio detenido:** varios archivos míos daban "unos 3,5 s" como tiempo total, y eso es solo la suma de las esperas entre intentos;
- **el WARN nuevo de la reevaluación:** la 0029 y mis documentos 09 y 12 citaban el texto viejo, y "la pasada siguiente lo repite" no siempre se cumple;
- **el recorrido 10 (circuit breaker):** nadie vio el 503 rápido con ms-socios ya levantado ni el paso de HALF_OPEN a CLOSED. Faltaba explicar por qué, y los Docs prometían algo que en la práctica no se puede ver.

**Parte 2 · El recorrido del proceso D.** El club organiza noches públicas de observación: un instructor arma la noche con los equipos, los visitantes se anotan y, si no hay lugar, esperan en una lista. Si el clima no acompaña, la noche pasa a charla en el salón. Si se rompe un equipo, el cupo baja y algunos inscriptos vuelven a la lista. Cuando termina, se cierra sola.

Esta parte no agrega funcionalidad. Escribe `docs/procesos/proceso-d.md`: un recorrido de punta a punta que otra integrante pueda leer con el código abierto y explicar en el oral sin preguntarle a nadie:
- cómo se crea y se consulta una noche, con los controles de R18 en orden y sus errores;
- cómo funcionan las inscripciones, la lista de espera y la promoción;
- qué hace la reevaluación con el clima (R19) y con los equipos de las noches;
- qué pasa cuando un equipo se rompe (R20, desde el evento de ms-equipamiento);
- cómo termina una noche;
- qué token viaja en cada llamada y qué pasa si se cae cada servicio.

Lo escribo yo, que no programé el proceso, y lo revisa su autora, A (plan 7.4). Es ensayo para el oral: tengo que poder explicarlo sin ayuda. Todo sale de leer el código de `develop`. Si un documento dice otra cosa que el código, manda el código, y la diferencia va a la sección 17 para su dueña.

## 2. Relación con el dominio

**Parte 1:**
- **Dominio §8:** el 503 cuando un servicio interno no responde y el circuit breaker. Los tiempos corregidos son de la falla "ms-socios no responde al reservar".
- **Proceso C, paso 6, y R20:** la 0029 (evento atrasado) y su recorrido 9.
- **Proceso B, paso 1:** la revisión de equipos de la reevaluación, que es la que escribe el WARN del MR !79.
- **Plan:** A.7 (Resilience4j: 4 intentos, esperas de 0,5, 1 y 2 s, ventana de 10, 50 %, 30 s abierto); 2.3 (healthchecks del compose); 6.5 (commits); 8.4 (verificación por hito).

**Parte 2:**
- **Proceso D** (dominio §6), pasos 1 a 6:
  - 1: crear la noche (R17 y R18), y 503 si ms-equipamiento no responde;
  - 2: inscribirse (VISITANTE, una vez por noche, hasta el inicio);
  - 3: cancelar y promover al primero en espera;
  - 4: R19 a 24 h, o CHARLA a mano;
  - 5: R20 cuando un equipo deja de estar operativo;
  - 6: FINALIZADA al terminar la franja.
- **Proceso B, paso 7:** la reevaluación revisa los equipos de las noches PROGRAMADA (R20 como red de seguridad), aplica R19 a las que faltan 24 h o menos y finaliza las terminadas.
- **Proceso C, paso 6:** si el equipo estaba en una noche PROGRAMADA, se aplica R20.
- **Reglas:** R17 (un equipo no está en una noche y una reserva a la vez), R18, R19, R20 y R11 (el clima, que R19 reutiliza con el umbral de viento más bajo).
- **Dominio §8:** "ms-equipamiento no responde al crear una noche pública" (503) y "Open-Meteo no responde al evaluar una noche pública (R19)" (sigue PROGRAMADA, un solo aviso, se reintenta).
- **Dominio §9:** la matriz de permisos de las noches y la autorización por propiedad de la inscripción.
- **Plan:**
  - A.2: `EstadoNoche` y `EstadoInscripcion`;
  - A.4: `NOCHE_NO_ENCONTRADA`, `INSCRIPCION_NO_ENCONTRADA`, `INSCRIPCION_DUPLICADA`, `SOLAPAMIENTO`, `TRANSICION_INVALIDA`, `R18_NOCHE_INVALIDA`, `R18_NOCHE_INICIADA`;
  - A.5: los siete endpoints de noches;
  - A.6: `NocheConsultas` y `NochePublicaService`;
  - A.7: `noches.yml` (48 h, 8 visitantes por equipo, 2 en el `demo`, 24 h);
  - C.7: reglas de implementación de las noches; C.9: bordes de 24 h;
  - 2.2: tokens; 7.4: este recorrido.
- **Decisiones:** 0019 (`NocheConsultas`), 0024 (crear), 0026 (inscripciones), 0028 (R19 y R20) y 0029 (evento atrasado, mía).
- **Las de la tarea A.2 de A** (inscripciones y lista de espera), sacadas del encabezado y la sección 4 de su [documento 11](../a/11-noches-inscripciones.md):
  - **0026,** que A escribió para esa tarea. El punto 1 es el control de concurrencia del cupo: el bloqueo pesimista de la noche. También el orden de los controles (puntos 4 y 5), el `orden` (3), la reinscripción (7), los avisos (8 y 9) y las respuestas (10 y 11);
  - **0020:** por qué el pesimista, descartado para las reservas, sí sirve acá (sin llamadas remotas con el bloqueo tomado), y por qué `@Version` no alcanza;
  - **0024,** puntos 1, 7, 8 y 9: `NocheService` aparte, el orden del pase a CHARLA, las respuestas y el `GET` sin filtros;
  - **0013,** punto 9, y **0005,** punto 5: guardar antes de avisar, y `AvisoService` no guarda;
  - **0014,** puntos 1 y 6: el orden de la cancelación, igual que en reservas, y que quien cancela no recibe aviso.

## 3. Responsabilidad arquitectónica

- **Por qué lo escribo yo:** el plan 7.4 asigna `docs/procesos/proceso-d.md` a B, con A como revisora. Los recorridos los escribe alguien que no programó el proceso, para comprobar que se entiende desde afuera.
- **Por qué la parte 1 es mía:** `.env.example` y la colección del proceso C son míos (plan 2.6; documentos 01, 08 y 09). También la 0006, la 0029 y mis documentos 05, 09 y 12. D me pasó los hallazgos con dueña (documento 14 de D, sección 15).
- **De quién es cada pieza que recorre la parte 2:**

| Pieza | Dueña |
|---|---|
| Paquete `noche/` de ms-observaciones: `NocheController`, `InscripcionController`, `NocheService`, `InscripcionService`, `NochePublicaServiceImpl`, `NocheConsultasImpl`, las entidades y los repositorios; `noches.yml`; la colección `docs/pruebas/proceso-d/` | A |
| `EquipamientoClient`, `ClientesHttpConfig` y `TokenInterceptor`; `ReasignacionServiceImpl` (la entrada de R20 por el evento y la 0029); ms-equipamiento y su evento | B |
| `ReevaluacionService` (llama a R19, a la revisión de equipos y al fin de la noche), `ReservaConsultas`, `AvisoService` y `SeguridadConfig` de ms-observaciones | D |
| `EvaluadorFactibilidad.evaluarClima`, el cliente de Open-Meteo y su caché; el Gateway | C |

- **Qué no se toca:**
  - **en la parte 1:** ningún código, test de Java ni `clientes.yml`. En la colección del proceso C cambian los Docs y se agregan tres guardas `before-request` (F21), con el mismo mecanismo que las que ya existían; ningún bloque `tests` cambia;
  - **en la parte 2:** ningún código, colección ni documento de otra integrante. Lo que no coincida va a la sección 17 como aviso para su dueña;
  - **lo que encuentro y no es mío** (README de D, `proceso-c.md` de D, documentos de A): va a la sección 17.

## 4. Decisiones de diseño

Son decisiones sobre cómo corregir y cómo escribir el recorrido. No cambian ningún contrato, regla ni comportamiento, así que no llevan un archivo en `docs/decisiones/`. La próxima libre es la 0030; si hiciera falta una, se para y se consulta.

### 4.1 Lo que verifiqué en `develop` antes de empezar

| Qué | Resultado | Consecuencia |
|---|---|---|
| Base | `develop` en `4ccc14c`, con el MR !79 de D (los seis pasos de la reevaluación y el WARN nuevo) | El recorrido y la 0029 describen el código de hoy |
| El WARN de `ReevaluacionService.reasignarReservasDe` | "No se terminó de procesar el equipo N: lo que ya se guardó queda así, y sus reservas activas y sus noches se vuelven a revisar en las pasadas siguientes" | Es el texto que se cita en la 0029 y en el documento 09 (parte 1) |
| Qué noches revisa `NochePublicaServiceImpl.revisarEquipos` | Todas las PROGRAMADA con `fin > ahora`, no solo las de las próximas 24 h | R20 por la reevaluación alcanza a cualquier noche futura. Es lo que permite decir, en la 0029, que la revisión de las noches aplica R20 si nadie vuelve a llamar a `procesarEquipoNoOperativo` |
| El circuito en HALF_OPEN | `clientes.yml` no fija `permitted-number-of-calls-in-half-open-state`: vale el defecto de Resilience4j 2.3.0, 10. Ningún test nuestro lo controla | Explica por qué no aparece "HALF_OPEN -> CLOSED" con un solo pedido (parte 1, punto 6) |
| Arranque de ms-socios | Healthcheck cada 10 s con `start_period: 60s` (`docker-compose.yml`). Una medición de A: "Started SociosApplication in 19.095 seconds" ([documento 05 de A](../a/05-socios-inasistencias.md), sección 13, fila 11) | Con `stop` y `start`, ms-socios no llega a estar `(healthy)` antes de los 30 s del circuito (parte 1, punto 6) |
| Roles de los endpoints de noches | `NocheController` e `InscripcionController` usan los roles del Anexo A.5 | Se contrastan con la matriz de A (A.5, [documento 14 de A](../a/14-matriz-autorizacion.md)) al escribir el flujo 1 |
| Orden de los controles al crear | `NocheService.crear`: la franja, la anticipación, la lista de equipos, que cada uno esté operativo, que esté libre (reservas y noches) y que cada instructor esté libre. Es el orden de la 0024, punto 2 | La tabla del flujo 1 sigue ese orden |
| Errores 400 de `POST /api/noches` | Ya existen: `NochePedido` con `@NotNull`, `@NotBlank` y `@Size`, y la franja con el fin antes del inicio (`FranjaHorariaInvalidaException`, 0024, punto 5) | Van en la tabla de errores del recorrido. Si la etapa 11 agrega otros, se suman (sección 17) |
| R17 y R18 en `NocheConsultasImpl` | `COMPROMETEN_EQUIPO` = PROGRAMADA; `COMPROMETEN_INSTRUCTOR` = PROGRAMADA y CHARLA | Coincide con el Anexo C.7. Es lo que hace que una noche creada por error en el recorrido 9 deje la franja tomada para el instructor (F21) |
| Evidencia registrada | La colección del proceso D: corridas de A del 10/11/2026 ([documento 13 de A](../a/13-noches-e2e.md), sección 13) y de D desde un clon limpio, el 15/11/2026 (documento 14 de D, bloque 7). Mis recorridos 8 y 9 del proceso C ([documento 09](09-servicios-caidos.md), sección 13.3) | Es la única evidencia de punta a punta que se cita. Lo demás dice el test por nombre o "leído del código" |

### 4.2 Parte 1 · Cómo se corrige

| Tema | Alternativas | Elegida y por qué |
|---|---|---|
| Texto de `.env.example` (F14) | a) Copiar la frase del README; b) una frase corta que remita al README | **b).** El archivo es para leer en dos segundos: "Los valores sirven tal cual para desarrollo (README, paso 2)". El detalle (las contraseñas dicen `cambiar`, el secreto es el de desarrollo) ya está en el README y en la 0001 |
| Comandos de PowerShell (F17) | a) Repetir la explicación en cada carpeta; b) los dos comandos en cada paso y la explicación una sola vez | **b).** Cada comando va en su propio bloque de código (`` ```powershell `` y `` ```bash ``), con "PowerShell:" y "Git Bash:" como texto antes, igual que el README. Bruno muestra los Docs como Markdown y junta dos líneas seguidas: con los dos comandos en líneas sueltas, quedaban pegados y no se podían copiar (lo vi en Bruno en la primera versión). La razón del `-Encoding ascii` (un `echo >>` de PowerShell 5.1 puede escribir UTF-16, y Bruno no lo lee) va una vez, en una sección nueva de los Docs de la colección, "Los pasos a mano y el `.env`". Son los mismos comandos que el README, proceso A, paso 6 |
| Guarda contra el Runner en el recorrido 9 (F21) | a) Una variable de ejecución que deja el pedido anterior; b) una línea más en el `.env`, `EVENTO_ATRASADO=si`, que dura todo el recorrido | **b).** Es el mismo mecanismo que el daño y la reparación (`OBSERVACIONES_DETENIDO=si`) y que el recorrido 10 (`CIRCUITO=si`), así que se explica igual. Con a), la limpieza no se podría mandar si el recorrido quedó por la mitad. La noche y la limpieza piden `EVENTO_ATRASADO=si`; la verificación, eso y que ya no esté `OBSERVACIONES_DETENIDO=si`. Con el `.env` de siempre, el Runner no manda ninguno |
| Dónde corregir "3,5 s" | a) Reescribir las frases; b) corregir y dejar dicho qué decía | **b).** En las decisiones se sigue el criterio que ya usan la 0018 y la 0029: la frase vieja queda y se agrega "Corregido el 15/11/2026" o "Actualizado con…". En mis documentos, lo mismo cuando el texto viejo es parte de una tabla de diseño (documento 09, 4.7). En los Docs de la colección se reemplaza, porque se leen para ejecutar |
| El valor nuevo | a) "Unos 7,5 s" (mi medición); b) "entre 7 y 13 s" | **b).** Es el rango de las tres mediciones (7,5, 9,5 y 12,2 s) y el que ya dicen el README y los Docs del proceso A desde el MR de D. Un solo número haría pensar que siempre tarda eso |
| La fila "contenedor detenido" del documento 05 | a) Cambiar el número; b) separar la fila en dos | **b).** "Conexión rechazada enseguida o 5xx inmediato" sigue dando 3,5 s. "Contenedor detenido" es la que se midió: entre 7 y 13 s, con 1 a 2,2 s por intento. Con ms-equipamiento o Keycloak detenidos no se midió, y se dice |
| El WARN del MR !79 | a) Reescribir la 0029; b) una viñeta "Actualizado con el MR !79 de D" | **b),** como pide D en su tabla (documento 15, sección 17). Explica cuándo vale "la pasada siguiente lo repite" y quién aplica R20 si no. En el documento 12, que es histórico, solo una nota que remite al documento 15 de D |
| El paso del 503 rápido con ms-socios levantado | a) Dejarlo y avisar que puede no verse; b) quitarlo de los Docs y explicar por qué; c) cambiarlo a `pause` y `unpause` | **b).** Con los tiempos de arranque (4.1) no se puede ver en la práctica, y un paso que nunca sale enseña a desconfiar del recorrido. c) no se probó, y con `pause` cada intento espera el timeout completo (documento 09, 17.4). Que el circuito abierto no llama a ms-socios ya lo muestra el paso anterior: milisegundos contra 7 a 13 s |
| "HALF_OPEN -> CLOSED" | a) Agregar un paso que mande el pedido diez veces; b) explicarlo y no prometerlo | **b).** a) no se probó, y no corresponde agregar un paso sin correrlo. Los Docs y el documento 09 explican cómo decide el circuito en HALF_OPEN y por qué un pedido no alcanza. Si alguien lo quiere ver, el documento 09 dice cómo, marcado "no se probó" |

### 4.3 Parte 2 · Cómo se escribe el recorrido

| Tema | Alternativas | Elegida y por qué |
|---|---|---|
| Dónde va cada cosa | a) Todo en `proceso-d.md`; b) el recorrido en `proceso-d.md` y el cómo lo hice en este documento | **b),** como D con el proceso C. El recorrido es para leer en el oral: el flujo y su porqué. Lo que se verificó, lo que no coincide y lo pendiente va acá |
| Estructura | a) Por servicio; b) por flujo | **b),** con los cinco flujos de la tarea. En el oral se pregunta "qué pasa cuando…". Antes, una tabla de piezas; después, los tokens, los errores, los servicios caídos y las fuentes |
| Cómo se cita el código | a) Archivo y línea; b) `Clase.método` con un enlace al archivo | **b).** Los números de línea cambian con cualquier commit, y el recorrido quedaría mal sin que nadie lo note |
| De dónde sale cada afirmación | a) Lo que dicen los documentos; b) cada afirmación con su fuente | **b),** con tres fuentes posibles: una corrida registrada (la colección del proceso D, o mis recorridos 8 y 9 del proceso C), un test por nombre, o "leído del código". Los nombres de test se verifican contra el código antes de citarlos |
| Correr de nuevo el demo | a) Una corrida nueva; b) solo lo ya registrado | **b).** Las corridas de A (10/11) y de D desde un clon limpio (15/11) cubren la colección completa, y las dos están documentadas. Una corrida nueva no agrega nada que el recorrido necesite. Lo que ninguna corrida muestra se marca "leído del código" o con su test |
| Roles | a) Los del dominio §9; b) los del Anexo A.5; c) los de la matriz de A (A.5), comparados con el código | **c).** La matriz de A es la que se probó por el Gateway, y el código es lo que corre. Si alguno de los tres no coincide, va a la sección 17 |
| El flujo 4 (R20 desde el evento) y el proceso C | a) Repetir la entrega del evento y la reasignación de reservas; b) enlazar al `proceso-c.md` y contar solo el lado de las noches | **b).** Un bloque que ya está en otro recorrido se enlaza, no se copia, porque dos copias se desalinean (criterio del documento 13 de D). El flujo 4 empieza en `procesarEquipoNoOperativo`, sigue con la 0029 y termina en `aplicarR20` |
| Diagramas | a) Uno solo; b) uno de secuencia por flujo | **b),** cinco. Los participantes son clases, agrupadas por servicio, para seguirlos con el código abierto |
| Los tiempos de los servicios caídos | a) Los de la 0006 original; b) los corregidos en la parte 1 | **b):** entre 7 y 13 s con el contenedor detenido, y milisegundos con el circuito abierto |
| Commits | a) Uno por parte; b) uno solo | **b),** como pide la tarea: un commit y un MR con las dos partes |

### 4.4 Consecuencias

- El recorrido queda atado a `develop` en `4ccc14c`. Si A cambia las noches o B la reasignación, hay que revisarlo. Citar por método hace que un cambio de nombre se note al buscar.
- Lo que no tiene corrida ni test queda dicho como lectura del código. En el oral, eso se distingue de lo probado.
- **Para quien corre el recorrido 9 del proceso C:** hay un paso más al principio y otro al final (agregar y borrar `EVENTO_ATRASADO=si`). El README de D nombra las variables del `.env` de cada colección y no tiene esta (sección 17).

## 5. Estructura de archivos

| Archivo | Nuevo o modificado | Responsabilidad |
|---|---|---|
| `docs/procesos/proceso-d.md` | Nuevo | El recorrido: piezas, los cinco flujos con su diagrama, tokens, errores, servicios caídos y fuentes |
| `docs/integrantes/b/13-proceso-d.md` | Nuevo | Este documento |
| `.env.example` | Modificado | F14: la primera línea |
| `docs/pruebas/proceso-c/opencollection.yml` | Modificado | F17: la sección "Los pasos a mano y el `.env`" |
| `docs/pruebas/proceso-c/02-manual/folder.yml` | Modificado | F17: los comandos de PowerShell |
| `docs/pruebas/proceso-c/06-manual-servicios-caidos/01-evento-atrasado/folder.yml` | Modificado | F17 y F21: los pasos con `EVENTO_ATRASADO=si` y los comandos de las dos terminales |
| `…/01-evento-atrasado/01-crear-noche-dobson-a.yml`, `04-noche-conserva-dobson-a.yml`, `05-limpieza-noche-a-charla.yml` | Modificados | F21: la guarda `before-request` y una línea en sus Docs |
| `docs/pruebas/proceso-c/06-manual-servicios-caidos/02-circuito/folder.yml` | Modificado | F17, el tiempo del 503 y el recorrido 10 sin el paso que no se puede ver |
| `…/02-circuito/03-con-el-circuito-abierto-503.yml` | Modificado | El tiempo del 503 en sus Docs |
| `docs/decisiones/0006-clientes-http-observaciones.md` | Modificado | Consecuencias: "Corregido el 15/11/2026", el tiempo con el contenedor detenido |
| `docs/decisiones/0027-reasignacion-concurrente.md` | Modificado | Consecuencias, punto de D: la nota del MR !79 |
| `docs/decisiones/0029-evento-atrasado.md` | Modificado | Consecuencias, punto de D: "Actualizado con el MR !79 de D" |
| `docs/integrantes/b/05-obs-clientes-http.md` | Modificado | Sección 17: la fila "contenedor detenido", partida en dos |
| `docs/integrantes/b/09-servicios-caidos.md` | Modificado | Encabezado, 4.1, 4.7, 4.8, 4.10, 13.3 (tiempos, recorrido 10 y la prueba de F21), 13.4, 14, 17.2, 17.4 y 17.5 |
| `docs/integrantes/b/12-reasignacion-concurrencia.md` | Modificado | Sección 17: la nota del MR !79 |

No se tocó código, ni tests de Java, ni `clientes.yml`, ni documentos o colecciones de otras integrantes.

**Commit:** uno solo, como pide la tarea: `docs(obs-noches): recorrido del proceso D y correcciones de la verificación del Hito 3`. El alcance es `obs-noches`, el del paquete que recorre la parte principal (plan 6.5). El plan no tiene un alcance para `docs/procesos/`.

## 6. Explicación del código

No aplica: la tarea no agrega código. Lo que importa de cada archivo:

- **`proceso-d.md`.** Se lee con el código abierto: cada paso nombra `Clase.método` con un enlace al archivo, y cada afirmación dice si sale de una corrida, de un test o de leer el código. Las tablas de controles van en el orden en que el código los ejecuta, porque el primero que falla define el error.
- **Las guardas de F21.** Son tres bloques `before-request` de JavaScript de Bruno, iguales a los que ya tenían el daño y la reparación: leen una variable del `.env` con `bru.getProcessEnv` y, si no está, lanzan un `Error` con el mensaje que dice qué hacer. Un error en `before-request` frena el pedido antes de que salga; el Runner sigue con el siguiente. En `04-noche-conserva-dobson-a.yml`, la guarda nueva va antes de la que ya existía y antes de la espera de 90 s, así que frena sin esperar.
- **Las correcciones de texto.** En las decisiones y en las tablas de diseño, la frase vieja queda y se agrega qué cambió y cuándo (sección 4.2). Así un revisor ve qué se pensó en su momento y qué se midió después.

## 7. Flujo de ejecución

No aplica: no hay pedidos ni componentes nuevos. La tarea se hizo así:

1. La parte 1, con los hallazgos de D (documento 14, secciones 4.3, 13 y 17; documento 15, sección 17).
2. Las secciones 1 a 4 de este documento y el índice de `proceso-d.md`, revisados por mí antes de escribir (OK el 15/11/2026).
3. La lectura del código de `develop` (`4ccc14c`): el paquete `noche/`, `ReasignacionServiceImpl`, `ReevaluacionService`, `EvaluadorFactibilidadImpl.evaluarClima`, `TokenInterceptor`, `AvisoServiceImpl.avisarVisitante` y los tests de `noche/`.
4. El recorrido, flujo por flujo, y estas secciones.

Los flujos del sistema, con sus diagramas de secuencia, están en [`proceso-d.md`](../../procesos/proceso-d.md).

## 8. Interacciones

No aplica: la tarea no cambia ninguna llamada. Las del proceso D (ms-equipamiento, Open-Meteo, el evento de ms-equipamiento, y los tokens de cada una) están en `proceso-d.md`, "Qué token viaja en cada llamada" y "Qué pasa si cae cada servicio".

## 9. Persistencia

No aplica: no hay entidades ni consultas nuevas. Lo que el recorrido explica de la base: las tablas `noche_publica`, `noche_equipo` (los equipos, como `@ElementCollection`) e `inscripcion` (con `noche_id` como `Long`, sin clave foránea, y la restricción única `(noche_id, orden)`), y el bloqueo pesimista `FOR NO KEY UPDATE` de `buscarBloqueada`.

## 10. Validaciones y reglas

No cambia ninguna regla. Dónde está cada una, según el recorrido:

| Regla | Clase y método | Sección de `proceso-d.md` |
|---|---|---|
| R18: 48 h, lista de equipos, un instructor por equipo | `NocheService.controlarAnticipacion`, `controlarLista` | Flujo 1, 1.2 |
| R18: equipos operativos | `NocheService.controlarOperativo` | 1.2 |
| R17: equipo libre de reservas y de noches PROGRAMADA | `NocheService.controlarEquipoLibre`, `NocheConsultasImpl.equipoComprometido` | 1.2 |
| R18: instructor sin otra noche, también en CHARLA | `NocheService.controlarInstructorLibre`, `NocheConsultasImpl.instructorComprometido` | 1.2 |
| R18: cupo = equipos × visitantes por equipo | Constructor de `NochePublica` | 1.2 |
| R18: pase manual antes del inicio | `NocheService.pasarACharla` | 1.4 |
| R18: inscripción única, hasta el inicio, lista de espera, promoción, reinscripción al final | `InscripcionService.inscribir`, `cancelar`, `promoverPrimeraEnEspera`; `InscripcionRepository.ultimoOrden` | Flujo 2 |
| R19 | `NochePublicaServiceImpl.evaluarNochesProximas`, `faltaEvaluar`, `evaluarClima`, `aplicarR19` | Flujo 3 |
| R20 | `NochePublicaServiceImpl.quitarEquipo`, `aplicarR20`, `devolverALaListaLasQueQuedanAfuera`; `NochePublica.quitarEquipo` | Flujo 4 |
| R20 solo si el equipo sigue roto (0029) | `ReasignacionServiceImpl.sigueNoOperativo` | 4.2 |
| Proceso D, paso 6 | `NochePublicaServiceImpl.finalizarNochesTerminadas`; `NochePublica.finalizar` | Flujo 5 |

## 11. Manejo de errores

No cambia ningún error. La tabla completa de los endpoints de noches, con el código, cuándo sale y el test que lo prueba, está en `proceso-d.md`, "Errores de los endpoints de noches", con un ProblemDetail de ejemplo (el 422 de 1.3).

Ese ejemplo lo armé con lo que dice `Problemas` de commons (`type` y `title` de una regla de negocio) y con el `detail` que compara el test de 1.3 (documento 13 de A, sección 11). No es una respuesta copiada de una corrida: lo anoto en la sección 17 para que A lo confirme.

## 12. Seguridad

No cambia ningún rol ni endpoint. Para el recorrido comparé tres fuentes de los roles de las noches: el `@PreAuthorize` de `NocheController` e `InscripcionController`, el Anexo A.5 y la matriz de A (documento 14 de A, filas 10 a 14). **Coinciden en los siete endpoints** (`proceso-d.md`, 1.1). La única diferencia de forma es que el dominio §9 no tiene columna SERVICIO, y `isAuthenticated()` también deja pasar a SERVICIO en los `GET` de noches. A ya lo explica (documento 14 de A, sección 4).

## 13. Pruebas

### Parte 1

| Qué | Cómo se comprobó | Resultado |
|---|---|---|
| F21: la guarda contra el Runner | Probado por mí en Bruno, el 15/11/2026: el Runner sobre `06-manual-servicios-caidos/01-evento-atrasado`, con el `.env` de siempre | Los cinco pedidos frenaron en su `before-request`, cada uno con su mensaje ("Este pedido se corre a mano…"), y ninguno salió. Registrado en el documento 09, sección 13.3 |
| Los YAML editados de la colección del proceso C | Revisión del diff con los espacios a la vista, y un control de la sangría de cada bloque `docs` y de los fines de línea (CRLF). No había un parser de YAML instalado | En Bruno, el 15/11/2026, cargaron `01-evento-atrasado` (con el Runner), `02-manual` y `02-circuito`, con sus pedidos y sus Docs. En esa prueba los comandos de las dos terminales se veían pegados en una línea, y se pasaron a bloques de código. **Después de ese cambio no se volvieron a abrir en Bruno** |
| Los tiempos corregidos | No se midió nada nuevo: son las tres mediciones ya registradas (7,5, 9,5 y 12,2 s) | — |
| Que el paso del 503 rápido no se puede ver | Los tiempos de arranque de ms-socios (la medición de A y el healthcheck) y las dos corridas registradas | Documento 09, sección 13.3 |

**Lo que no se probó en la parte 1:** el recorrido 9 completo con las líneas nuevas del `.env`; los comandos de PowerShell nuevos de la colección del proceso C (son los del README, que D probó con `-Encoding ascii`; documento 14 de D, F7); mandar el pedido del recorrido 10 diez veces para ver "HALF_OPEN -> CLOSED".

### Parte 2

No hay corridas nuevas (sección 4.3). La evidencia del recorrido es:
- **la colección del proceso D:** las dos corridas de A del 10/11/2026 y la de D desde un clon limpio del 15/11/2026;
- **mis recorridos 4, 8 y 9 del proceso C;**
- **los tests por nombre.** Cada nombre lo saqué del código de `develop` (los métodos `void` de cada clase de test), no de los documentos. Están en las clases de `ms-observaciones/src/test/java/…/noche/`, más `EventoEquipoNocheTest` y `ReasignacionServiceImplTest` (`reasignacion/`), `ReevaluacionServiceTest` (`reevaluacion/`), `EvaluadorFactibilidadImplTest` (`factibilidad/`) y `TokenInterceptorTest` (`config/`).

**Lo que el recorrido dice que no tiene corrida de punta a punta:** el pase manual a CHARLA, la reinscripción, Open-Meteo caído en una noche, cualquier servicio caído en las noches salvo ms-observaciones, y qué camino aplicó R20 en cada corrida de la colección.

### Relectura como si fuera el oral

Preguntas que me pueden hacer sobre el proceso D, con la respuesta corta y dónde está en `proceso-d.md`. Es la lista para ensayar: contestar sin mirar y después comparar con esa sección.

| Pregunta | Respuesta corta | Dónde está |
|---|---|---|
| ¿Qué controla `POST /api/noches` y en qué orden? | Franja, 48 h, lista de equipos (vacía, repetido, instructor con dos), que cada equipo esté operativo (acá llama a ms-equipamiento), que cada equipo esté libre (reservas y noches PROGRAMADA) y que cada instructor esté libre (también en CHARLA). Lo que se decide con el pedido va antes de la llamada remota, y todo antes de guardar | Flujo 1, 1.2 |
| ¿Por qué una noche en CHARLA libera el equipo pero no el instructor? | En CHARLA no se usan los telescopios, pero la charla la dan sus instructores: `COMPROMETEN_EQUIPO` es solo PROGRAMADA y `COMPROMETEN_INSTRUCTOR`, PROGRAMADA y CHARLA | 1.2 |
| ¿Cómo evitan que dos inscripciones a la vez pasen el cupo? | Bloqueo pesimista de la fila de la noche como primer paso de la transacción: el segundo pedido espera y lee lo que guardó el primero. `@Version` no sirve porque la noche no cambia: se inserta una inscripción | Flujo 2, 2.4 |
| ¿Por qué el pesimista acá sí y en las reservas no? | En las reservas había llamadas remotas con la transacción abierta. Acá no hay ninguna: la regla es "nunca una llamada remota con el bloqueo tomado", y R19 consulta el clima antes de bloquear | 2.4 y 3.3 |
| ¿Por qué el `orden` cuenta las canceladas? | Para que quien tenía el número más alto, cancela y se reinscribe, no reciba el mismo número. Así entra al final | 2.1 y 2.3 |
| Se rompe un equipo de una noche con lista de espera: ¿quién vuelve a la lista y dónde queda? | Las confirmadas de mayor `orden` que pasan el cupo nuevo. Conservan su número, menor que el de las que esperaban, así que quedan adelante sin renumerar. Solo ellas reciben el aviso | Flujo 4, 4.3 |
| ¿Y si era el último equipo? | Pasa a CHARLA, el equipo queda registrado, el cupo no baja y se avisa a todas las que no cancelaron | 4.3 |
| ¿Qué pasa si el aviso de un equipo roto llega cuando ya lo repararon? | La 0029: antes de `quitarEquipo` se consulta el equipo. Si está OPERATIVO no se toca la noche, porque R20 no tiene vuelta atrás. Si no se puede saber, no se toca y el evento se reintenta | 4.2 |
| ¿Cuántos caminos llevan a R20? | Tres: el evento, el paso 2 de la reevaluación (por las reservas del equipo) y la revisión de equipos de las noches en el paso 5. Repetirlo es seguro | 3.1, 3.2 y 4.1 |
| ¿Qué hace R19 si Open-Meteo no responde? | C devuelve CLIMA_SIN_VERIFICAR después de la caché y los reintentos. La noche sigue PROGRAMADA, se avisa una sola vez y se reintenta en cada pasada hasta el inicio. Nunca pasa a CHARLA sin un NO_FACTIBLE | 3.4 |
| ¿Por qué R19 relee la noche con el bloqueo? | Porque consultó el clima sin bloqueo. Si mientras tanto pasó a CHARLA, se evaluó o cambiaron sus equipos, no aplica nada y la pasada siguiente la vuelve a ver | 3.3 |
| ¿Qué token usa crear una noche para consultar ms-equipamiento? ¿Y la consulta de la 0029? | Crear: el del instructor, porque es un `GET` dentro de su pedido y `TokenInterceptor` lo reenvía. La 0029: también reenvía el del pedido, que es el token de servicio que trajo el evento. La reevaluación pide el de servicio | "Qué token viaja", filas 2, 4 y 7 |
| ¿Qué pasa con las noches si se cae ms-equipamiento? | No se pueden crear (503). Inscribirse sigue andando. La reevaluación saltea esos equipos sin asumir que se rompieron, y R19 no evalúa esas noches | "Qué pasa si cae cada servicio" |
| ¿Un socio moroso se puede inscribir? | Sí: inscribirse solo pide VISITANTE, que tienen todos por defecto, y no consulta a ms-socios. La colección lo muestra en 1.12 | "Piezas", último párrafo, y 2.1 |

Las dos respuestas que dependen de piezas de otras dueñas son las más fáciles de olvidar: la tercera entrada a R20 (el paso 2 de la reevaluación, de D) y el token de la consulta de la 0029 (el que trae el evento).

## 14. Configuración

- **Dependencias, parámetros y puertos:** ninguno nuevo.
- **Variable nueva del `.env` de la colección del proceso C:** `EVENTO_ATRASADO=si`, durante todo el recorrido 9 (F21). Solo la lee Bruno, y el `.gitignore` de la colección ignora el `.env`.
- **Lo que el recorrido cita de la configuración:** `noches.yml` (48, 8 y 2 en el `demo`, 24), `reevaluacion.cron` (cada hora, cada minuto en el `demo`), `clientes.yml` (ms-equipamiento) y `factibilidad.yml` (Open-Meteo).

## 15. Integración con el resto

- **Usa:** el código del paquete `noche/` (A), `reasignacion/` y los clientes HTTP (B), `reevaluacion/` y `aviso/` (D), `factibilidad/` y `externo/openmeteo/` (C); la colección del proceso D (A); los documentos 10 a 14 de A, 07 de C, 14 y 15 de D, y `proceso-c.md` (D).
- **Ofrece:** `docs/procesos/proceso-d.md` (plan 7.4), y los textos y la colección del proceso C corregidos con lo que encontró D.
- **Para D:** las correcciones que salieron de su verificación (F14, F17, F21, los "3,5 s", el WARN del MR !79 y el recorrido 10) están hechas. Lo que queda en archivos suyos va en la sección 17.
- **No le corresponde:** el código de nadie; las colecciones y los documentos de A, C y D; el README.

## 16. Relación con el enunciado

- **Documentación de los procesos:** el plan 7.4 pide un recorrido por proceso, escrito por alguien que no lo programó. Este cubre el proceso D de punta a punta, con diagramas de secuencia y la fuente de cada afirmación.
- **Reglas de negocio y colaboración entre componentes:** el recorrido muestra R17 a R20 cruzando ms-observaciones, ms-equipamiento y una API externa, y la consistencia eventual del evento con la 0029.
- **Robustez:** qué pasa con las noches si se cae cada servicio, con los tiempos corregidos en la parte 1, y lo que se puede y no se puede ver del circuit breaker.

## 17. Limitaciones y pendientes

### 17.1 Preguntas para A (Trinidad Sivoff), como revisora

1. **¿El recorrido dice lo que hace tu código?** En especial: el orden de los controles (1.2), el ejemplo de los avisos (2.5) y la tabla de la noche V8 (4.3), que armé con las secciones 10 y 13 de tu documento 13.
2. **El ProblemDetail de ejemplo** ("Errores de los endpoints de noches") lo armé con `Problemas` de commons y el `detail` de tu test de 1.3. ¿Coincide con lo que respondió tu corrida?
3. **El WARN de `revisarEquipos` cuando falla `quitarEquipo`.** `NochePublicaServiceImpl.revisarEquipos` llama a `quitarEquipo` dentro de su `try`. Si falla una noche, el WARN dice "No se pudo revisar el equipo N: sus noches quedan como estaban en esta pasada", pero las noches procesadas antes de la falla sí cambiaron (`quitarEquipo` usa una transacción por noche). Es el mismo tipo de texto que D corrigió en el MR !79. No cambia ninguna noche ni ninguna regla: es el texto del log. ¿Lo querés ajustar? Lo prueba `NochePublicaServiceQuitarEquipoFallasTest.siFallaQuitarUnEquipoDuranteLaRevisionSeRevisaElSiguiente`, que mira solo "No se pudo revisar el equipo 1".
   - **Resuelto en el MR !93 de A** (`fix/a-warn-noches-y-avisos`, [documento 20 de A](../a/20-warn-noches-y-avisos.md)): la consulta del equipo y `quitarEquipo` se atrapan por separado, con dos WARN. Si falla la consulta, "No se pudo revisar el equipo N: sus noches quedan como estaban en esta pasada"; si falla `quitarEquipo`, "No se terminó de quitar el equipo N de sus noches: las que ya se guardaron quedan así, y las demás se vuelven a revisar en las pasadas siguientes". `NochePublicaServiceQuitarEquipoFallasTest` controla los dos textos completos.
4. **`NochesProperties` sin `@Validated`.** Ya está en la sección 17 de tu documento 10. ¿Sigue pendiente? Es el mismo hueco que tengo yo con `CierreProperties` (documento 09, 17.6).
5. **Los Docs de la colección del proceso D, "Arranque desde cero",** dicen "compilar (`build-all`)" sin el comando ni la terminal. Es lo mismo que D corrigió en la colección del proceso B (F20 del documento 14 de D).
6. **Tu documento 12, sección 17,** todavía tiene abiertos el "Evento atrasado (para hablar con B)" y "Ningún test llega por el evento con el `quitarEquipo` real". Los resolvieron la 0029 y `EventoEquipoNocheTest` (documento 09 de B, 17.1). Si querés, una nota "Resuelto en el MR !71 de B".

**Resuelto en el MR !104 de D** (`docs/d-readme-entrega`, [documento 21 de D](../d/21-readme-entrega.md)), a pedido de B: revisado por A después del merge del !85 y corregido en el !100 (merged).

### 17.2 Lo que no coincide entre código, dominio y documentos de A

**Entre el código y el dominio no encontré una contradicción.** Lo que el código hace distinto de una lectura literal del dominio está decidido en una decisión aceptada:

| Dominio | Código | Dónde se decidió |
|---|---|---|
| R20 avisa "a los que quedan afuera" | Con el último equipo, avisa también a todas las CONFIRMADA y EN_ESPERA | 0028, punto 9 (amplía) |
| El pase manual a CHARLA no dice que se avise | Avisa a CONFIRMADA y EN_ESPERA | 0026, punto 9 (amplía) |
| "Noches futuras" (procesos B y C), sin definir | `fin > ahora`: incluye las que ya empezaron, que pueden bajar el cupo o pasar a CHARLA | 0028, punto 10 (amplía) |
| R18: "cuando alguien cancela, se promueve al primero de la lista" | Solo promueve si cancela una CONFIRMADA | Proceso D, paso 3 ("si un inscripto confirmado cancela") y 0026, punto 8 |
| §8: Open-Meteo "no responde" | También `CLIMA_FUERA_DE_ALCANCE` y cualquier otro veredicto se tratan como falta de datos | 0028, punto 6 (amplía) |

**Entre el código y los documentos de A:** las secciones 17 de los documentos 10 y 11 describen el estado antes de la A.3 (`quitarEquipo` acotado, R19 sin implementar). Son documentos de MR fusionados que cuentan su momento, así que no es un error. Lo único que sigue abierto sin estarlo es lo de la pregunta 6.

### 17.3 Avisos a otras dueñas

| Dueña | Archivo | Qué |
|---|---|---|
| D | `README.md`, línea 358 | La lista de variables del `.env` del proceso C no tiene `EVENTO_ATRASADO` (F21). Va con `OBSERVACIONES_DETENIDO` y `CIRCUITO` |
| A | `docs/integrantes/a/07-obs-socios-client.md`, línea 156 | "Unos 3,5 s si el contenedor está detenido": entre 7 y 13 s medidos; 3,5 s son solo las esperas. D ya se lo avisó (documento 14 de D, sección 15) |
| A | Ver 17.1, preguntas 3 a 6 | — |

### 17.4 Revisar con la etapa 11

**Si se agregan errores 400 a los endpoints de noches, sumarlos a la tabla "Errores de los endpoints de noches" de `proceso-d.md`.** Hoy la tabla tiene los 400 que ya existen: el id no numérico en los endpoints con `{id}` o `{iid}`, y el cuerpo de `POST /api/noches` (campos faltantes, instructor en blanco o largo, JSON mal formado, franja invertida). La etapa 11 pide al menos un 400 probado por endpoint (plan 8.2). `GET /api/noches` y `GET /api/noches/inscripciones/mias` no tienen parámetros ni cuerpo, así que hoy no pueden dar 400.

### 17.5 Limitaciones conocidas

- **El recorrido queda atado a `develop` en `4ccc14c`.** Si A cambia las noches, B la reasignación o D la reevaluación, hay que revisarlo.
- **Varias filas del recorrido no tienen corrida de punta a punta** (sección 13). Están marcadas con su test o "leído del código".
- **El recorrido 9 del proceso C no se volvió a correr completo** con `EVENTO_ATRASADO`. La guarda está probada con el Runner (sección 13).
- **El paso del 503 rápido con ms-socios levantado y "HALF_OPEN -> CLOSED"** siguen sin verse. Quedó explicado por qué, y los Docs ya no los prometen (documento 09, 13.3). Las dos formas de verlos (`pause` y `unpause`, o mandar diez pedidos) no se probaron.
