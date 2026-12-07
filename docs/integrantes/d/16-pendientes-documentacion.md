# 16 · Pendientes de documentación después del Hito 3
Autora: Valentina Bolaño (D) · MR: !82 · Revisoras: Trinidad Sivoff (A), porque este MR cubre los pendientes de la sección 17 de su [documento 15](../a/15-proceso-b.md), y Milagros Cerutti (B), autora principal del proceso C, que revisó [`proceso-c.md`](../../procesos/proceso-c.md) en el MR !68 · Estado: escrito y verificado contra el código de `develop` en `3226d39` (textos de log, enlaces y nombres de tests comprobados; diagramas vistos en GitLab). Sin cambios de código y sin corridas nuevas de las colecciones (sección 13) · Rama: `docs/d-pendientes-documentacion` · Base: `develop` en `3226d39` (merge del MR !78) · Decisiones: no hay una decisión nueva (sección 4); la próxima libre sigue siendo la 0030 · Continúa: documentos 11 (`proceso-c.md`), 14 (verificación del Hito 3) y 15 (MR !79)

## 1. Objetivo funcional

Después del Hito 3 quedaron textos que ya no describen lo que hace el sistema. Este MR los pone al día, sin cambiar código:

- **El recorrido del proceso C** (`proceso-c.md`) todavía cuenta como limitación el "evento atrasado", que ya está resuelto, y dice que un choque en el cierre automático sale como WARN con stack trace, cuando hoy es un INFO. También cita textos de log y un orden de pasos de la reevaluación que cambiaron en el MR !79.
- **El README** no muestra lo que se fusionó desde el MR !72: el recorrido del proceso A, los pedidos de APIs caídas, el arreglo del `mvnw`, el DER de noches y varios documentos. Además, le faltan las correcciones que salieron de la verificación desde un clon limpio (documento 14: F1, F5 y F8 a F13).
- **Los avisos al socio y al visitante** se guardan en una columna de 255 caracteres. Se mide si algún texto puede pasarse.
- **Una revisión de solo lectura:** que los avisos se lean bien en el log, y que los logs, los JSON y las comparaciones usen UTC.

Lo que necesite código no se arregla acá: queda anotado como pendiente, con su dueña (sección 17).

## 2. Relación con el dominio

- **Proceso C, pasos 5 y 6, y R20** (`proceso-c.md`, flujo 2): con [`0029-evento-atrasado.md`](../../decisiones/0029-evento-atrasado.md), R20 se aplica desde la reasignación solo si el equipo sigue sin estar operativo.
- **Proceso B, paso 6** (`proceso-c.md`, flujo 3): el cierre automático y su choque de versión con un cierre manual ([`0020-reserva-version.md`](../../decisiones/0020-reserva-version.md), punto 6).
- **Proceso B, pasos 1 a 7:** el orden de los seis pasos de la reevaluación después del MR !79 ([`0017-reevaluacion-horaria.md`](../../decisiones/0017-reevaluacion-horaria.md), punto 2).
- **Dominio §4 (avisos):** avisar es guardar el último aviso en la reserva o en la inscripción y registrarlo en el log.
- **Plan 7.4:** el README y los recorridos son documentación general. **Plan 8.4:** avisos legibles en el log.

## 3. Responsabilidad arquitectónica

- **Míos, y los cambio en este MR:** `docs/procesos/proceso-c.md` (plan 7.4: escribe D, revisa B), `README.md` (plan 6.4: dueña D) y este documento.
- **`docs/errores.md`** también es mío ([documento 13](13-readme-hito-3.md)). Se revisa y solo se toca si algo dejó de coincidir con el código (sección 4).
- **No toco:**
  - código de nadie, ni el mío: lo que necesite código queda como pendiente;
  - archivos de otras integrantes: `proceso-b.md` y el documento 15 de A, los documentos de B y C, ni el encabezado "MR: pendiente" del documento 07 de C. Lo que encuentro ahí va como aviso (sección 17);
  - mis documentos de MR ya fusionados (sección 4).
- **La medición del aviso** toca dos columnas: `inscripcion.aviso_mensaje`, de A (la entidad `Inscripcion` es suya), y `reserva.aviso_mensaje`, mía. Los textos salen de clases de A, de B y mías, y `AvisoService` es mío.

## 4. Decisiones de diseño

| Tema | Alternativas | Elegida y por qué |
|---|---|---|
| ¿Se corrigen los documentos de MR ya fusionados? | a) Reescribirlos; b) no tocarlos y anotar la corrección en el documento nuevo; c) no reescribirlos, pero sumar una línea "Resuelto en…" en su sección 17 | **c), solo si hace falta.** Ni reglas del equipo ni el plan lo prohíben: el plan 7.1 incluso pide actualizar las secciones 8, 15 y 17 en cada hito. La costumbre del equipo es no reescribir lo que se decidió en su momento (documentos 08 y 15 de D, 11 de B y 15 de A) y, como mucho, sumar una nota que remita al cambio, como hice con el documento 12 en el MR !79. **En este MR no hace falta ninguna nota:** los tres puntos vencidos de los documentos 01, 05 y 10 ya estaban corregidos en `develop` (abajo) |
| ¿Decisión nueva? | Una 0030 | **No.** No cambia ningún contrato, regla ni código. Se corrigen textos para que digan lo que ya decidieron la 0017, la 0020, la 0029 y el MR !79 |
| Qué se mide del aviso | a) La línea del log; b) el `mensaje` | **b).** La base guarda solo `Aviso.mensaje` (y la fecha), en `aviso_mensaje`. La línea del log no tiene límite. Medida en 4.1 |
| Contra qué columnas | Solo la de A; las dos | **Las dos.** El texto más largo posible sale de un aviso al socio, no al visitante |
| Encabezado de `proceso-c.md` | Dejar "10/11/2026"; cambiar la fecha | **"Código de `develop` al 15/11/2026 (3226d39)",** con una línea que remite a este documento. Así se sabe contra qué código se verificaron los textos de log |
| Qué se corrige en `proceso-c.md` | Solo los dos puntos que dejó A (2.7 y el flujo 3); todo lo vencido | **Todo lo vencido,** porque varios lugares repiten lo mismo: el diagrama y la tabla de respuestas del flujo 2, las Fuentes, la línea 210 (WARN viejo, MR !79) y la 375 ("cinco pasos"). Además, se verifica contra el código cada línea de log entre comillas, que es lo más frágil del documento (documento 11, sección 17) |
| README: la fila de `mvnw: Permission denied` | Marcarla "Resuelto"; sacarla | **Sacarla.** El README describe cómo está el sistema, y desde el MR !81 de C ya no pasa. Queda registrado en este documento |
| README: las F1, F5 y F8 a F13 del documento 14 | Dejarlas para otro MR; entrarlas ahora | **Ahora,** porque son correcciones del README que salieron de la verificación desde un clon limpio. Antes de cambiarlas, cada una se lista con lo que se va a hacer. La que necesite código o archivos de otra integrante queda afuera y se anota en la sección 17 |
| `docs/errores.md` | Actualizar la fecha de revisión aunque no cambie nada | **No tocarlo si coincide.** No cita textos de log, el MR !79 no cambió ningún código HTTP, y la 0029 ya figura en las filas de `EQUIPO_NO_ENCONTRADO` y `SERVICIO_NO_DISPONIBLE` del evento. Se verifica que existan los tests que cita de ms-observaciones |

**Lo que ya estaba hecho en `develop` antes de este MR,** comprobado al empezar:

| Pedido | Dónde está |
|---|---|
| README: `proceso-b.md` como "Pendiente (A)" (documento 15 de A, sección 17) | Corregido en `d543590` (MR !78) |
| README, líneas 18 y 420 (documento 12 de A, sección 17) | Ya no existen así. El documento 12 de A se escribió sobre el README de `508f300`. Hoy la línea 18 describe las noches con el MR !66 y la 0028, y la fila del WARN con `UnsupportedOperationException` ya no está |
| Documento 10, sección 17: "dos decisiones 0027" | La línea 522 dice que la 0027 es de B y que la de A se renumeró a `0028-noches-r19-r20.md` |
| Documento 01, líneas 164 y 423: el log de `avisarVisitante` no dice a quién se avisa | Las dos dicen "Resuelto en el MR !61 de A", con el visitante, la inscripción y la noche (`docs/contratos/interfaces-observaciones.md`, línea 155). Coincide con [AvisoServiceImpl.java:38-39](../../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/aviso/AvisoServiceImpl.java#L38-L39) |
| Documento 05, sección 17: el stack trace de `UnsupportedOperationException` en cada pasada | Marcado como resuelto en el MR !66 de A. En `ms-observaciones/src/main` no queda ninguna `UnsupportedOperationException` (grep, 15/11/2026) |
| Diferencia 1 con la 0017 (documento 15 de A): los pasos 2 y 3 en un solo `paso(...)` | Resuelta en el MR !79: `ejecutar` tiene seis pasos ([ReevaluacionService.java:68-73](../../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/reevaluacion/ReevaluacionService.java#L68-L73)) |
| WARN de `reasignarReservasDe` cuando falla la consulta del equipo de la 0029 (documento 15 de A: "lo deciden B y D") | Resuelto en el MR !79, que revisó B: el texto nuevo ([ReevaluacionService.java:218-219](../../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/reevaluacion/ReevaluacionService.java#L218-L219)) vale para las tres causas, y la excepción de B no cambió |

**MR fusionados desde el !72**, para el README: !73 (C, APIs caídas: pedidos manuales y logs), !74 (C, `proceso-a.md`), !75 (A, matriz de autorización), !76 (A, `proceso-b.md`), !77 (A, limpieza de la colección de socios públicos), !78 (D, verificación del Hito 3), !79 (D, pasos de la reevaluación), !80 (C, DER de noches y fuente del C2) y !81 (C, permiso de ejecución del `mvnw` del Gateway).

### 4.1 Medición del aviso contra `aviso_mensaje`

**La columna.** `Reserva` e `Inscripcion` embeben `Aviso` con `@AttributeOverride(name = "mensaje", column = @Column(name = "aviso_mensaje"))`, sin `length` ni `columnDefinition` ([Reserva.java:107](../../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/reserva/Reserva.java#L107), [Inscripcion.java:54](../../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/noche/Inscripcion.java#L54)). Hibernate crea un `varchar(255)`, el largo por defecto de `@Column`. En PostgreSQL ese largo cuenta caracteres, no bytes, así que una tilde cuenta 1.

**Los textos.** Son todas las llamadas a `avisarSocio` y `avisarVisitante` en `src/main` (8 lugares: cinco de `avisarVisitante`, en `InscripcionService` 64 y 100, `NochePublicaServiceImpl` 115 y 123 y `NocheService` 122, y tres de `avisarSocio`, en `ReservaService` 169, `ReevaluadorReserva` 117 y `ReasignacionServiceImpl` 167; corregido en la revisión de A, antes decía 7). Los fijos se midieron tal cual. En los variables se tomó el valor más largo posible. Medido con `String.length` sobre los literales copiados del código (todos sus caracteres son de un solo código UTF-16):

| # | Columna | Clase (dueña) | Texto | Caracteres |
|---|---|---|---|---|
| 1 | reserva | `ReservaService` (D) | "Tu reserva quedó confirmada" | 27 |
| 2 | reserva | `ReservaService` (D) | "Tu reserva quedó condicional hasta que se pueda verificar el cielo y el clima" | 77 |
| 3 | reserva | `ReevaluadorReserva` (D) | `AVISO_CONFIRMADA`, igual que el 1 | 27 |
| 4 | reserva | `ReevaluadorReserva` (D) | `AVISO_CLIMA` | 107 |
| 5 | reserva | `ReevaluadorReserva` (D) | `AVISO_NO_VIABLE` | 90 |
| 6 | reserva | `ReevaluadorReserva` (D) | `AVISO_EQUIPO_NO_DISPONIBLE` | 104 |
| 7 | reserva | `ReevaluadorReserva` (D) | "Tu reserva ya no tiene advertencias" | 35 |
| 8 | reserva | `ReevaluadorReserva` (D) | "Cambiaron las advertencias de tu reserva: " (42) + el `EnumSet` con las cinco advertencias de A.2, `[RIESGO_ROCIO, CLIMA_DESFAVORABLE, CIELO_SIN_VERIFICAR, CLIMA_SIN_VERIFICAR, ESTADO_NO_CONFIRMADO]` (98). Es el peor caso aunque las cinco no puedan coincidir | **140** |
| 9 | reserva | `ReasignacionServiceImpl` (B) | `AVISO_CANCELADA` | 76 |
| 10 | reserva | `ReasignacionServiceImpl` (B) | "Tu reserva se reasignó al equipo " (33) + el nombre del equipo que devuelve ms-equipamiento | 33 + nombre |
| 11 | inscripción | `InscripcionService` (A) | "Tu inscripción quedó confirmada" | 31 |
| 12 | inscripción | `InscripcionService` (A) | "No hay lugar: quedaste en la lista de espera con el número " (59) + `orden`, un `int`: como mucho 10 dígitos | **69** |
| 13 | inscripción | `InscripcionService` (A) | "Se liberó un lugar: tu inscripción quedó confirmada" | 51 |
| 14 | inscripción | `NochePublicaServiceImpl` (A) | `AVISO_VUELVE_A_LA_LISTA` | **89** |
| 15 | inscripción | `NochePublicaServiceImpl` (A) | `AVISO_SIN_EQUIPOS` | 57 |
| 16 | inscripción | `NochePublicaServiceImpl` (A) | `AVISO_CLIMA_DESFAVORABLE` | 56 |
| 17 | inscripción | `NochePublicaServiceImpl` (A) | `AVISO_CLIMA_NO_CONFIRMADO` | 49 |
| 18 | inscripción | `NocheService` (A) | "La noche pasó a charla en el salón" | 34 |

**El nombre del equipo (fila 10).**

| Origen del nombre | Largo máximo | Aviso |
|---|---|---|
| El más largo de los datos de prueba de ms-equipamiento: "Cámara de astrofotografía (montada en su telescopio)" | 52 | 85 |
| `POST` o `PUT /api/equipos`: `EquipoPedido.nombre` tiene `@Size(max = 120)`, y los dos endpoints usan `@Valid` | 120 | **153** |
| La columna `equipo.nombre` de ms-equipamiento: `@Column(nullable = false)`, sin `length`, o sea `varchar(255)` | 255 | **288** |

**Resultado:**
- **`inscripcion.aviso_mensaje` (A): no hay riesgo.** El más largo es la fila 14, con 89 caracteres. A no tiene que hacer nada.
- **`reserva.aviso_mensaje` (mía): no se puede pasar por la API.** El más largo posible es la reasignación con un nombre de 120 caracteres: 153.
- **Lo único que pasaría de 255** es un equipo con un nombre de más de 222 caracteres (33 + 223 = 256). Solo se puede cargar escribiendo directo en la base de ms-equipamiento, porque la API no lo deja. En ese caso, PostgreSQL rechazaría el `flush` de `aplicar` en la reasignación. Esa reserva fallaría en cada intento, y el evento respondería 500 sin fin: es la falla del punto 9 de la 0018.
- **No queda como pendiente de código.** Queda como riesgo conocido en la sección 17. Si algún día se quisiera cerrar, habría dos caminos: recortar el nombre al armar el aviso (código de B) o darle más largo a la columna (mío).

### 4.2 La tabla de colecciones del README (F9 y F12): de dónde sale cada fila

La tabla de "Pruebas de punta a punta" resume lo que dice cada colección. Rutas relativas a `docs/pruebas/`. Las líneas son las de `develop` en `3226d39`. Las variables salen de buscar `bru.getProcessEnv(...)` y `process.env.` en los `.yml` de cada colección.

| Fila | "Antes de empezar" y "Para repetirla" | `.env` y variables |
|---|---|---|
| Proceso A | README, "Cómo correrla", paso 2; `proceso-a/opencollection.yml`, "Volver a correrla" (líneas 177-196). Verificación: pasos 10 a 12 del documento 14 | `DESFASE_SEGUNDOS`: `proceso-a/opencollection.yml:42`. `SOCIOS_DETENIDO`: `proceso-a/02-manual/01-socios-detenido-503.yml:25` |
| Proceso B | `proceso-b/opencollection.yml`: la viñeta de `03-limpieza` (líneas 247-251) y "Arranque desde cero" (253-258). Verificación: pasos 22 y 24 | `DESFASE_SEGUNDOS` y `CONFIGURACION`: `opencollection.yml:43-44` (las lee el script de la colección); `CONFIGURACION` también en `01-hito-3a/01-condicional-a-confirmada/01-crear-condicional.yml:26`. `SOCIOS_DETENIDO`: `01-hito-3a/05-reacomodo-vencido/01-crear-confirmada.yml:32`. Que V7 escribe `proceso-a/.env`: `opencollection.yml:238` (fila 7 de "Orden") y el paso 30 de la verificación |
| Proceso C | `proceso-c/opencollection.yml`: "Levantar el demo" (líneas 173-180) y "Volver a correrla" (289-291). Verificación: paso 32 | `DESFASE_SEGUNDOS`: `01-reasignacion/01-v5-danio-directo/01-pleno/02-reserva-m42-dobson-a.yml:44`. `OBSERVACIONES_DETENIDO`: `02-manual/02-danio-con-observaciones-detenido.yml:21`. `CIRCUITO`: `06-manual-servicios-caidos/02-circuito/03-con-el-circuito-abierto-503.yml:25` |
| Proceso D | `proceso-d/opencollection.yml`: "Arranque desde cero" (líneas 196-206) y "Volver a correrla" (208-213). Verificación: pasos 38 y 39 | `CONFIGURACION`: `01-recorrido/01-crear-noche-clima.yml:26`. `DESFASE_SEGUNDOS`: `01-recorrido/03-v8-47h59-rechazada.yml:32` |
| Socios públicos | `socios-publicos/opencollection.yml`: "Orden" (líneas 41-46: cada corrida crea un socio con id al azar) y "Limpieza" (73-90), que agregó A en el MR !77: no hay `03-limpieza`, cada corrida deja su socio nuevo, y `down -v` es solo para volver a la base inicial, cerrando y abriendo Bruno antes de pedir los tokens. **Comprobada otra vez después del !77:** no cambia lo que decía la fila, solo suma lo de Bruno | Ninguna |
| Matriz | `matriz/opencollection.yml`: el override como tercer `-f` (líneas 50-55) y "Orden" (81-84). **Comprobada otra vez:** "ninguno crea ni cambia datos" vale *si cada pedido responde lo esperado*, y la fila lo dice así | Ninguna |
| Las dos líneas de abajo | Clon nuevo sin `.env`: el `.gitignore` de cada colección tiene `.env*`, y el paso 3 de la verificación no encontró ninguno. Tokens después de `down -v`: README, "Apagar" (decisión 0007), y el paso 24 de la verificación | — |

**F10, probado sin Docker** (15/11/2026): las líneas que borran los escenarios de WireMock, en PowerShell 5.1 y en Git Bash, con y sin las variables definidas.
- En bash, `unset DEMO_HORIZONS_URL DEMO_OPENMETEO_URL` las borra y sale con 0 en los dos casos, también con `set -u`.
- En PowerShell iba a usar `Remove-Item Env:… -ErrorAction SilentlyContinue`, pero si la variable no existe deja `$?` en falso. Quedó `$env:DEMO_HORIZONS_URL = $null; $env:DEMO_OPENMETEO_URL = $null`, que las borra (`Test-Path Env:…` da `False`) y deja `$?` en verdadero.
- Que sin las variables WireMock usa `despejado` sale de `docker-compose.demo.yml`, líneas 31-32 (`${DEMO_HORIZONS_URL:-…/despejado}`).
- **El bloque completo, con el `up`, no se volvió a correr.**

### 4.3 Lo que encontré en archivos de otras dueñas (va a la sección 17)

**C** (Valentina se lo avisa por el grupo):
- El [documento 07](../c/07-apis-caidas.md) dice "MR: pendiente": es el !73.
- En `docs/pruebas/proceso-a/02-manual/` hay dos pedidos con el prefijo `05-`: `05-cache-real/` y `05-cancelar-horizons-sin-soe.yml`.
- El [documento 09](../c/09-c2-traceid.md) también dice "MR: pendiente": es el !80.
- El [documento 08](../c/08-proceso-a.md), sección 17, dice "Pendiente: revisión de Valentina (D)". El MR !74 lo fusionó A. Por eso el README pone `proceso-a.md` como "escrito por C", sin decir que D lo revisó.

**Resuelto por C en `c84ff4a`** (en `develop`, traído a esta rama con el merge `c96faa6`):
- los documentos 07 y 09 dicen "MR !73 (integrado)" y "MR !80 (integrado)";
- los pedidos pasaron a `06-cancelar-horizons-sin-soe.yml` y `07-cancelar-openmeteo.yml`, y `05-cache-real/` quedó solo con el `05-`;
- el documento 08 ahora dice, en su encabezado, "Revisa: Valentina Bolaño (D, revisión posterior pendiente)", y en la sección 13 que D no alcanzó a revisarlo antes del merge. **La revisión de D sigue pendiente** (sección 17).

El README no cambia por la renumeración: la fila de esos pedidos en "Qué prueba" del proceso A nombra solo `05-cache-real`, que conserva el nombre.

## 5. Estructura de archivos

| Archivo | Nuevo o modificado | Responsabilidad |
|---|---|---|
| `docs/integrantes/d/16-pendientes-documentacion.md` | Nuevo | Este documento |
| `docs/procesos/proceso-c.md` | Modificado | El recorrido del proceso C con la 0029, el INFO del cierre automático, los seis pasos de la reevaluación y la evidencia de R20 de punta a punta (sección 6) |
| `README.md` | Modificado | Estado al 15/11/2026, los MR desde el !72 y las F1, F5 y F8 a F13 de la verificación (sección 6) |
| `docs/integrantes/d/14-verificacion-hito-3.md` | Modificado | Una línea en la sección 17: las F del README, resueltas en este MR. El resto no cambia (sección 4) |
| `docs/integrantes/d/05-reevaluacion-horaria.md` | Modificado | Una línea en la sección 17: el disparo del cron cuando una pasada se pasa del intervalo (pedido de A en la revisión; sección 17 de este documento). El resto no cambia |
| `docs/errores.md` | Sin cambios | Coincide con el código (sección 13) |

Commits:

| # | Commit | Mensaje | Qué lleva |
|---|---|---|---|
| 1 | `9b0b0c5` | `docs(obs-reserva): documento 16 de D, secciones 1 a 4 y medición del aviso contra aviso_mensaje` | Este documento, secciones 1 a 4 |
| 2 | `cdbb80f` | `docs(obs-cierre): proceso-c.md con la decisión 0029, el INFO del cierre automático y los seis pasos de la reevaluación` | `proceso-c.md` |
| 3 | `6e151f5` | `docs(obs-cierre): corrige la sintaxis Mermaid de proceso-c.md` | Las dos notas con `@Version:` (sección 13) |
| 4 | `db780d4` | `docs(obs-reserva): documento 16, fuentes de la tabla de colecciones y avisos a C` | El README, la línea del documento 14 y las secciones 4.2 y 4.3 de este documento. Iban a ser dos commits, y quedaron en uno con el mensaje del segundo |
| 5 | `9cc9fdc` | `docs(obs-reserva): documento 16 de D, secciones 5 a 17` | Este documento, secciones 5 a 17 |
| 6 | `3eb9e66` | `docs(obs-cierre): proceso-c.md con el tiempo medido del 503 con ms-socios detenido` | Pedido de B en la revisión: `proceso-c.md` (1.5 y "Si cae ms-socios") y este documento (secciones 5, 6 y 15) |
| 7 | `c96faa6` | Merge de `origin/develop` | Trae la revisión de A en `proceso-b.md` y su documento 15 (`212c84b`) y la corrección de C en sus documentos y pedidos (`c84ff4a`) |
| 8 | — | `docs(obs-reserva): documento 16 con la revisión de A y el disparo del cron en el documento 05` | Las correcciones de la revisión de A en este documento, y la línea de la sección 17 del documento 05 (sección 17 de este documento) |

## 6. Explicación de los cambios

No hay código. Esta sección dice qué cambió en cada documento y por qué.

**`proceso-c.md`.** Se escribió sobre `508f300` (10/11/2026). Después cambiaron tres cosas que describe: el MR !71 de B (decisión 0029 y el INFO del cierre automático) y el MR !79 mío (los seis pasos y el WARN de `reasignarReservasDe`).

| Lugar | Antes | Ahora |
|---|---|---|
| Encabezado | "Código de `develop` al 10/11/2026" | "al 15/11/2026 (3226d39)", con una línea que remite a este documento |
| Piezas, `ReasignacionServiceImpl` | "llama a `quitarEquipo`" | "si el equipo sigue sin estar operativo, llama a `quitarEquipo`" |
| Flujo 2, encabezado y Fuentes | Decisiones 0018, 0027 y 0028 | Suma la 0029, el documento 09 de B y los documentos 12 y 15 de D |
| 2.3, el evento | "si sale una excepción, commons responde 500" | 503, 404 o 500, según la excepción (0029, punto 1) |
| 2.3, la reevaluación | El WARN viejo, "No se pudieron procesar todas las reservas… se vuelve a intentar en la pasada siguiente" | El texto del !79, con sus tres causas y el enlace a [ReevaluacionService.java:214-221](../../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/reevaluacion/ReevaluacionService.java#L214-L221) |
| 2.4, después de las reservas | "`quitarEquipo`… Se llama siempre, aunque la decisión haya sido `NO_TOCAR`" | La consulta del equipo antes de R20 y sus tres resultados (sigue roto, volvió o no se sabe), con el porqué del punto 2 de la 0029 |
| 2.4, tabla de respuestas | Cuatro filas | Seis: "volvió a estar operativo" (202) y "no se pudo consultar el equipo" (503 o 404). La fila de la reserva que falla aclara que la excepción sale aunque el equipo haya vuelto (0029, punto 4) |
| 2.7, R20 | Paso 4 sin el texto del WARN; "una limitación conocida, compartida entre A y B" | El WARN `No se pudo quitar el equipo N de la noche M`; "El evento atrasado: resuelto en la decisión 0029", con qué pasaba, dónde se resolvió y por qué ahí, lo que no resuelve y cómo queda desde la reevaluación |
| Diagrama del flujo 2 | `quitarEquipo` directo | La consulta del equipo y un `alt` (sigue roto o volvió), con una nota para la falla |
| Evidencia del flujo 2 | "R20 con un equipo que estaba en una noche PROGRAMADA no se probó de punta a punta" | Los recorridos 8, 4 y 9 de B (documento 09, sección 13, 10/11/2026), y los tests de la 0029. No estaba en la lista de pendientes: salió al verificar |
| "Qué pasa si cae", ms-observaciones | — | Un evento que llega atrasado después de la caída no toca nada (recorrido 9) |
| "Si cae ms-socios" | — | Una línea: esa corrida fue con el código anterior a la 0029 |
| 1.5 y "Si cae ms-socios", punto 2: el tiempo con ms-socios detenido (pedido de B en la revisión) | "Con el contenedor detenido, unos 3,5 s por llamada" y "cada intento falla enseguida" | Las esperas entre los cuatro intentos suman 3,5 s, pero lo medido es más: 7,5 s, 9,5 s y 12,23 s para el 503 al crear una reserva con el demo, con el enlace a la sección 11 del documento 14. "Cada intento falla enseguida" se sacó, porque lo medido no lo sostiene. No se agregó ninguna causa: el documento 14 no la explica. El dato de los 3,5 s viene del documento 05 de B (sección 17), que B corrige en su MR de correcciones |
| 3.1 | "cinco pasos", "el cierre es el tercero" | "seis pasos", "el cuarto", con el enlace a [ReevaluacionService.java:68-73](../../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/reevaluacion/ReevaluacionService.java#L68-L73) |
| 3.2, "Qué atrapa" y "Si igual coinciden" | El choque de versión caía en el WARN general | El catch de `OptimisticLockingFailureException`, con su INFO y el enlace a [CierreServiceImpl.java:54-57](../../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/cierre/CierreServiceImpl.java#L54-L57) |
| 3.2, el párrafo final | "Hoy ese conflicto… sale como WARN con stack trace" | "Es INFO, sin stack trace, desde el MR !71 de B", con sus dos tests |
| Diagrama del flujo 3 | "pasos 1 y 2", "pasos 4 y 5" | "pasos 1 a 3", "pasos 5 y 6", y una nota para el choque de versión |

**README.**
- **Estado:** al 15/11/2026. Suma el !79 y el !73 en ms-observaciones, los pedidos de APIs caídas en las colecciones y los tres recorridos escritos. "Pendiente" queda solo con el recorrido del proceso D (B).
- **F1 (Requisitos):** Bruno 4.3, y que las colecciones no se abren en Postman.
- **F5:** apagar el stack normal antes del demo, en la introducción de "Pruebas de punta a punta" y en el paso 2 de "Cómo correrla".
- **F9 y F12:** la tabla por colección y las dos líneas de abajo (sección 4.2).
- **F10:** los dos bloques del desfase borran los escenarios de WireMock que hayan quedado en la terminal.
- **F8:** la sección V9 pasa debajo de "Proceso A". Su paso 1 enlaza a "Cómo correrla", y el paso 3 explica cuál es la línea de V9.
- **F11:** V7 usa la colección del proceso A y escribe `proceso-a/.env`.
- **MR desde el !72:**
  - la fila de APIs caídas, con el !73 y el documento 07 de C;
  - una fila para esos pedidos en "Qué prueba" del proceso A;
  - el !80 en Arquitectura;
  - `proceso-a.md` escrito por C (!74);
  - `proceso-c.md` actualizado;
  - el índice con A 14 a 16, C 07 a 09 y D 14 a 16;
  - sin la fila de `mvnw`, resuelta en el !81.

## 7. Flujo de ejecución

No aplica: no cambia ningún flujo. El que se corrigió en la documentación, el del evento con la consulta antes de R20, está dibujado en el diagrama del flujo 2 de `proceso-c.md`.

## 8. Interacciones

No aplica: no cambia ninguna llamada. Lo único nuevo que describe `proceso-c.md` es la consulta `GET /internal/equipos/{id}` de la 0029, que ya existía en el código desde el MR !71: la hace `ReasignacionServiceImpl`, con el token del evento o con el de `club-servicio`, igual que la de `decidir`.

## 9. Persistencia

No cambia ninguna entidad ni consulta. Dos datos de la base que este documento usa:
- **`aviso_mensaje`**, `varchar(255)` en `reserva` y en `inscripcion`: sale del código, por el largo por defecto de `@Column` (sección 4.1). **No se verificó en la base.**
- **Las columnas de fecha.** Hibernate 6 mapea `Instant` a `timestamp with time zone`. **No se verificó en la base.** El comando para hacerlo, con el stack normal levantado:

  ```
  docker compose exec postgres psql -U postgres -d club -c "SELECT table_name, column_name, data_type, character_maximum_length FROM information_schema.columns WHERE table_schema = 'observaciones' AND table_name IN ('reserva', 'inscripcion') AND (data_type LIKE 'timestamp%' OR column_name = 'aviso_mensaje') ORDER BY table_name, column_name;"
  ```

  Con el demo, el mismo comando lleva `-f docker-compose.yml -f docker-compose.demo.yml` después de `docker compose`.

## 10. Validaciones y reglas

No cambia ninguna regla. Dónde está lo que describen los textos corregidos:

| Qué | Dónde |
|---|---|
| R20 desde la reasignación solo si el equipo sigue sin estar operativo (0029) | `ReasignacionServiceImpl.procesarEquipoNoOperativo` y `sigueNoOperativo` ([:85-89](../../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/reasignacion/ReasignacionServiceImpl.java#L85-L89) y [:100-102](../../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/reasignacion/ReasignacionServiceImpl.java#L100-L102)) |
| El choque de versión del cierre automático no es un error (0020, punto 6) | `CierreServiceImpl.cerrarAutomaticamente` ([:54-57](../../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/cierre/CierreServiceImpl.java#L54-L57)) |
| Seis pasos de la reevaluación, cada uno protegido (0017, punto 2) | `ReevaluacionService.ejecutar` ([:68-73](../../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/reevaluacion/ReevaluacionService.java#L68-L73)) |

**Revisión de la zona horaria** (plan 8.4: "Revisar la zona horaria en logs, JSON y comparaciones", C y D). Solo lectura, 15/11/2026. **Todo en UTC, salvo la semana de R2, que ya estaba decidida así:**

| Qué | Resultado | Dónde |
|---|---|---|
| "Ahora" | `Clock.systemUTC()` en los tres servicios; en ms-observaciones, con el desfase del demo. Nadie llama a `Instant.now()` ni a `LocalDate.now()` | `ClockConfig` de cada servicio; grep en `src/main` |
| Entidades y DTO | `Instant`. `LocalDateTime` y `OffsetDateTime` solo aparecen en los parsers de Horizons y Open-Meteo, que los pasan a `Instant` en UTC | grep en `src/main` |
| JSON | `Instant` en ISO-8601 con `Z`, como serializa Spring por defecto. Ningún servicio cambia el `ObjectMapper` | Plan 2.1 y Anexo A |
| Comparaciones | Entre `Instant` o con `Duration` (R13 a R16, cierre automático, R19). Los días de R4 y de la suspensión son `Duration` de 24 h en ms-socios | `ValidadorTurno`, `ReevaluadorReserva`, propiedades de ms-socios |
| Horizons y Open-Meteo (C) | `START_TIME` y `STOP_TIME` con `ZoneOffset.UTC`; Open-Meteo con `timezone=GMT`; los dos parsers leen UTC | `HorizonsHttp.java:21-22`, `HorizonsParser.java:74`, `OpenMeteoHttp.java:37`, `OpenMeteoParser.java:60-62` |
| Textos con hora | Los motivos de factibilidad (C) y el error de `FranjaHoraria` (commons) muestran el `Instant` con `Z` | `AlturaMinima`, `SolBajoHorizonte`, `LunaFavorable`, `ClimaAceptable`, `FranjaHoraria` |
| Semana de R2 | En hora argentina, como dice el plan 2.1. Devuelve dos `Instant`, así que la comparación es en UTC | `SemanaCupo.java`; documento 03 |
| Logs | Nadie configura zona ni formato. En Docker (`eclipse-temurin:21-jre`, sin `TZ`) la hora sale en UTC con `Z`, como en las líneas copiadas en `proceso-c.md` y en el documento 10. En los tests locales sale con el offset de la máquina (`-03:00`) | Dockerfiles y `application.yml` |

**Resultado para C** (se lo pasa Valentina): lo suyo da UTC. La única diferencia es de formato: el ejemplo de A.4 dice "entre las 04:30 y las 05:00 UTC", y los motivos reales muestran el `Instant` completo (`2026-10-20T08:30:00Z`). A.4 es un ejemplo, así que no es un error.

**Avisos en el log:** se leen bien, y no hace falta código.
- `Aviso al socio <sub> sobre la reserva <id>: <mensaje>` y `Aviso al visitante <sub> sobre la inscripción <id> de la noche <nocheId>: <mensaje>` dicen a quién, sobre qué y qué.
- En los 8 lugares que avisan (sección 4.1), la entidad ya tiene id, así que nunca sale `null`.
- El socio figura por su `sub`, porque ms-observaciones no conoce los nombres.

## 11. Manejo de errores

No cambia ningún código HTTP ni ningún texto de log. Lo que corrige `proceso-c.md` sobre el log y las respuestas:

| Caso | Lo que decía | Lo que hace el código |
|---|---|---|
| `procesarEquipoNoOperativo` lanza desde la reevaluación | WARN `No se pudieron procesar todas las reservas del equipo N: se vuelve a intentar en la pasada siguiente` | WARN `No se terminó de procesar el equipo N: lo que ya se guardó queda así, y sus reservas activas y sus noches se vuelven a revisar en las pasadas siguientes` (MR !79) |
| El evento llega con el equipo reparado | Se quitaba el equipo de la noche | INFO `El equipo N volvió a estar operativo: no se quita de sus noches`, y 202 |
| La consulta del equipo antes de R20 falla | — | No se llama a `quitarEquipo`; 503 `SERVICIO_NO_DISPONIBLE` (o 404 `EQUIPO_NO_ENCONTRADO`), y ms-equipamiento reintenta |
| Choque de versión en el cierre automático | WARN con stack trace | INFO `La reserva N cambió mientras se cerraba automáticamente: si sigue pendiente, se cierra en la vuelta siguiente`, sin stack trace |

`docs/errores.md` ya tenía el 503 y el 404 del evento (filas de `SERVICIO_NO_DISPONIBLE` y `EQUIPO_NO_ENCONTRADO`).

## 12. Seguridad

No aplica: no cambia ningún endpoint, rol ni token.

## 13. Pruebas

No se corrió la suite: no cambia código. Lo que se verificó, el 15/11/2026:

| Qué | Cómo | Resultado |
|---|---|---|
| Cada línea de log entre comillas de `proceso-c.md` | Contra el código de ms-observaciones (reasignación, reevaluación, cierre, avisos y noches) y de ms-equipamiento (`ReintentoEventosTarea`) | Coinciden todas, salvo las dos que se corrigieron (el WARN de la línea 210 y el "WARN" del cierre automático). Las líneas completas de las corridas del 10/11 son transcripciones con fecha y no se tocaron |
| Los tests que cita `proceso-c.md` para la 0029 y el cierre | Que existan la clase y el método | Existen: `EventoEquipoNocheTest`, el bloque "Evento atrasado" de `ReasignacionServiceImplTest` y los dos de `CierreServiceImplTest` |
| Los tests que cita `docs/errores.md` | Que exista cada clase y cada método nombrado, en ms-observaciones, ms-equipamiento y club-commons | Existen todos. El 404 del evento sigue sin test, como dice la tabla. Por eso `errores.md` no cambia |
| Los enlaces relativos | Que el archivo de cada enlace exista, en el README, `proceso-c.md` y los documentos 14 y 16 | Ninguno roto |
| Los diagramas Mermaid de `proceso-c.md` | Con Mermaid 11.13.0 local (`parse` y `render`) y en GitLab | Ver abajo |
| La medición del aviso | Sección 4.1 | Ninguno pasa de 255 por la API |
| Las líneas de la F10 | Sección 4.2 | Andan en PowerShell 5.1 y en Git Bash, con y sin las variables |

**Los diagramas Mermaid.** En GitLab (Mermaid 11.13.0), dos diagramas de `proceso-c.md` daban "Syntax error in text":
- **El del flujo 1 ya venía roto desde `develop`,** por la nota `Note over RC: @Version: si otro pedido la guardó en el medio, …`.
- **El del flujo 3 lo rompió el commit 2 de este MR,** al agregar `Note over CI,RG: si otro cambio la guardó en el medio, @Version: …`.
- **Cómo se encontró:** Mermaid 11.13.0 local dibujaba bien los tres diagramas, así que la diferencia estaba en GitLab. Lo único que tenían en común los dos rotos, y no el del flujo 2, era `@Version:` dentro de una nota. El flujo 2 tiene `@Valid` y `@PreAuthorize` en un mensaje, sin dos puntos pegados, y se dibuja.
- **El arreglo** (commit 3): las dos notas dicen "control de versión (decisión 0020)" y "choque de versión (decisión 0020)", sin la `@`. Después del push, Valentina comprobó en GitLab que los tres se dibujan.
- **Para los próximos diagramas:** no escribir `@Anotacion` en una nota, y mirarlos en GitLab. El parser local no alcanza.

**Lo que NO se probó:**
- el README corregido no se volvió a recorrer entero desde un clon limpio;
- los bloques del desfase completos, con el `up`, después de la F10;
- el tipo de las columnas en PostgreSQL (sección 9);
- el recorrido 9 del proceso C: la evidencia de `proceso-c.md` es la corrida de B (documento 09), y mi verificación del Hito 3 no lo volvió a correr (documento 14).

## 14. Configuración

No aplica: no cambia ninguna dependencia, parámetro, perfil ni variable.

## 15. Integración con el resto

**A (revisora).** Cómo quedan los pendientes de la sección 17 de su [documento 15](../a/15-proceso-b.md):

| Pendiente | Cómo queda |
|---|---|
| `proceso-c.md`, 2.7: el evento atrasado | Corregido en este MR (sección 6) |
| `proceso-c.md`, flujo 3: el WARN del cierre automático | Corregido en este MR (sección 6) |
| README: `proceso-b.md` como "Pendiente (A)" | Ya estaba hecho, en el MR !78 (sección 4) |
| WARN de `reasignarReservasDe` ("lo deciden B y D") | Resuelto en el MR !79 (sección 4) |
| Diferencia 1 con la 0017 | Resuelta en el MR !79 (sección 4) |
| El reintento doble de una REACOMODO_PENDIENTE | Limitación conocida (sección 17) |
| Su WARN de `NochePublicaServiceImpl.revisarEquipos` | Es de A; queda como referencia (sección 17) |

Lo que le toca revisar a A en este MR: la tabla de colecciones del README (sus filas del proceso D, socios públicos y matriz, sección 4.2) y la medición de sus avisos (sección 4.1: ninguno pasa de 89 caracteres).

**Revisión de A (aprobó con correcciones), aplicada en el commit 8:**
- los lugares que avisan son 8, no 7 (secciones 4.1 y 10);
- el aviso sobre `proceso-b.md` quedó resuelto en `212c84b`, y los avisos a C, en `c84ff4a` (secciones 4.3 y 17);
- el número de MR, los commits 6 a 8 (sección 5) y dos rangos de líneas de la 4.2;
- el disparo del cron en mi documento 05: A tenía razón, y quedó verificado en el código de Spring (sección 17).

**B (revisora).** `proceso-c.md`, que revisó en el MR !68, cambió en las partes de su código: la 0029, el INFO del cierre y la evidencia de sus recorridos 8, 4 y 9 (sección 6). La fila del proceso C de la tabla de colecciones sale de sus Docs (sección 4.2).
- **Pedido de B en la revisión de este MR:** `proceso-c.md` decía "unos 3,5 s" con el contenedor detenido (1.5 y "Si cae ms-socios") y que "cada intento falla enseguida". Ahora dice lo medido en el [documento 14, sección 11](14-verificacion-hito-3.md#11-manejo-de-errores): 7,5 s, 9,5 s y 12,23 s (sección 6). El dato original viene del documento 05 de B, sección 17, que ella corrige en su MR de correcciones. Ese archivo es de B y no se toca acá.

**C.** Los avisos de la sección 4.3 y el resultado de la zona horaria (sección 10). Se los pasa Valentina por el grupo.

**No cambia ningún contrato:** ni el Anexo A, ni `docs/contratos/`, ni ninguna decisión.

## 16. Relación con el enunciado

- **Documentación técnica que coincide con el código:** el recorrido del proceso C y el README describen lo que hace hoy el sistema, con enlaces a las líneas y a las pruebas.
- **Despliegue reproducible:** el README corrige lo que encontró la verificación desde un clon limpio (F1, F5 y F8 a F13).
- **Logs y fechas:** avisos legibles y todo en UTC (sección 10).

## 17. Limitaciones y pendientes

**Pendientes de código, con su dueña:**
- **a) D: el reintento doble de una REACOMODO_PENDIENTE en la misma pasada. Limitación conocida: no se arregla.** Está explicado en el [documento 15](15-reevaluacion-pasos.md), sección 17 ("a3"). Hoy está en [ReevaluacionService.java:138](../../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/reevaluacion/ReevaluacionService.java#L138) y [:166-167](../../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/reevaluacion/ReevaluacionService.java#L166-L167). **No cambia ningún resultado:** si la segunda vez vuelve a fallar, `aplicar` relee la reserva, no la vuelve a pasar a reacomodo y no avisa. Solo se repiten las consultas a ms-equipamiento y a ms-socios, y una línea de log.
- **La diferencia 1 con la 0017** (pasos 2 y 3 en un solo `paso(...)`): **resuelta en el MR !79.**
- **b) B y D: el WARN de `reasignarReservasDe`:** **resuelto en el MR !79.** El texto es de D y vale para las tres causas, así que la excepción de B no tuvo que cambiar.
- **c) A, solo como referencia: su WARN de `NochePublicaServiceImpl.revisarEquipos`** ([NochePublicaServiceImpl.java:165](../../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/noche/NochePublicaServiceImpl.java#L165)). Si falla `quitarEquipo` en una noche, el WARN dice "sus noches quedan como estaban", aunque las noches anteriores a la falla ya cambiaron. Es de A, en otro MR (su documento 15, sección 17).
  - **Resuelto en el [documento 20](20-readme-y-resueltos.md)** (`docs/d-readme-y-resueltos`): A lo resolvió en el MR !93 (`fix/a-warn-noches-y-avisos`, [documento 20 de A](../a/20-warn-noches-y-avisos.md)), con un WARN para la consulta del equipo y otro para `quitarEquipo`. Además, "las noches anteriores a la falla" no era exacto: `quitarEquipo` no se corta en la noche que falla, sigue con las demás y lanza al final, así que cambian todas las que no fallaron, antes o después de la que falló.
- **d) `aviso_mensaje`: riesgo conocido, no pendiente de código** (sección 4.1). Por la API ningún aviso pasa de 255 caracteres. Solo pasaría con un nombre de equipo de más de 222 caracteres escrito directo en la base de ms-equipamiento.

**Mejora posible, mía y sin fuente que la pida:** el aviso de advertencias muestra los nombres del enum (`Cambiaron las advertencias de tu reserva: [CLIMA_DESFAVORABLE, ESTADO_NO_CONFIRMADO]`). En el log se entiende, pero para el socio es técnico (`ReevaluadorReserva.mensajeDeAdvertencias`).
- **Resuelto en el [documento 18](18-textos-y-seguridad.md)** (`fix/d-textos-y-seguridad`): una frase por advertencia, unidas con comas e "y". El peor caso del aviso pasa de 140 a 213 caracteres, de los 255 de `aviso_mensaje`; la medición nueva está en el documento 18 y en `ReevaluadorReservaTest`, y la sección 4.1 de este documento queda como estaba.

**Avisos a otras dueñas** (se los pasa Valentina):

| Dueña | Qué |
|---|---|
| C | El resultado de la zona horaria (sección 10). Los "MR: pendiente" de los documentos 07 y 09 y los dos pedidos con el prefijo `05-`: **resueltos por C en `c84ff4a`** (sección 4.3) |
| C y D | **La revisión de D que pide el [documento 08 de C](../c/08-proceso-a.md) sigue pendiente.** El MR !74 lo fusionó A, y D no revisó nada de ese MR. Desde `c84ff4a`, el documento 08 lo dice así ("revisión posterior pendiente"). Por eso el README pone `proceso-a.md` como "escrito por C", sin "revisado por D" (plan 7.4: escribe C, revisa D) |
| A | `proceso-b.md` citaba el WARN viejo y los pasos 2 y 3 en un bloque. **Resuelto por A en `212c84b`** (merge de su revisión en `develop`): nombra "revisar los equipos" como paso propio y ya no cita el WARN viejo. Queda la línea 36 por el disparo del cron (abajo) |

- **Resuelto en el [documento 20](20-readme-y-resueltos.md)** (`docs/d-readme-y-resueltos`), la fila "C y D": D revisó el MR !74 después del merge, el 15/11/2026, y le pasó las correcciones a C por el grupo; C las hace en un MR suyo. El README dice "revisado por D después del merge (15/11/2026); correcciones pendientes de C".

**Corrección en mi documento 05, pedida por A en la revisión: cómo se dispara el cron cuando una pasada se pasa del intervalo.**
- **Lo que decía** ([documento 05](05-reevaluacion-horaria.md), sección 17): "Spring no las superpone: la siguiente espera, porque hay un solo hilo de tareas". `proceso-b.md`, línea 36, lo repite.
- **Lo que hace Spring:** la pasada siguiente no espera: **se saltea.** El próximo disparo se calcula recién cuando termina la pasada, y es la primera hora del cron posterior al fin. No queda nada en cola, y no se superponen.
- **Fuente** (15/11/2026): el bytecode de Spring Framework 6.2.19, la versión que trae Spring Boot 3.5.16 (`spring-framework.version` en `spring-boot-dependencies-3.5.16.pom`), leído con `javap -c` sobre el `spring-context-6.2.19.jar` del `.m2`:
  - `ReschedulingRunnable.run()` corre la tarea, después llama a `SimpleTriggerContext.update(...)` con el instante de fin, y recién entonces a `schedule()`;
  - `schedule()` pide `Trigger.nextExecution(...)` y programa un solo disparo;
  - `CronTrigger.nextExecution` usa `determineLatestTimestamp`, que toma `lastCompletion()` (el fin de la pasada; si fuera anterior a la hora programada, toma esa), y le aplica `CronExpression.next(...)`.
- **Hilos:** ms-observaciones no define su propio `TaskScheduler`, ni `spring.task.scheduling.*`, ni hilos virtuales, así que usa el de Spring Boot: `TaskSchedulingProperties.Pool.size` vale 1 y el prefijo es `scheduling-` (bytecode de `spring-boot-autoconfigure-3.5.16`), el `scheduling-1` de los logs. Igual, el salto no depende de los hilos: el próximo disparo de la tarea se programa después de que termina. Hay un solo `@Scheduled` en ms-observaciones (`ReevaluacionTarea`).
- **Sin prueba que lo muestre corriendo:** no hay un test ni una corrida con una pasada más larga que el intervalo.
- **Dónde quedó:** el documento 05 no se reescribe. Su sección 17 suma una línea "Corregido en el MR !82", y A corrige `proceso-b.md` en su archivo.

**No verificado:** el tipo de las columnas en PostgreSQL (sección 9), el README entero desde un clon limpio, los bloques del desfase completos con la F10, y el recorrido 9 corrido por D (sección 13).

**Riesgo conocido:** el README y `proceso-c.md` citan textos de log y líneas de código. Si cambia el código de la reasignación, la reevaluación o el cierre, hay que revisarlos. Lo más frágil son los textos entre comillas.
