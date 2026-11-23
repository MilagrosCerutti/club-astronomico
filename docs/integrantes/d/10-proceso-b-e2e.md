# 10 · Colección E2E del proceso B: reevaluación horaria (Hito 3a) y V7
Autora: Valentina Bolaño (D) · MR: !65 · Revisora: Milagros Cerutti (B), en lugar de C (anillo, plan 6.5), acordado en el grupo el 10/11 porque C estaba ocupada · Estado: probado (criterios 1 a 5, V7 y `03-limpieza` en verde por el Gateway, con el perfil `demo` y Bruno 4.3.0, 10/11/2026; ms-observaciones después de traer `develop`: 1259 tests, 0 fallos, 0 errores) · Rama: `test/d-proceso-b-e2e` · Decisiones: no hay una decisión nueva; las de esta tarea son de cómo probar (sección 4). Usa las decisiones 0017, 0018, 0020 y 0025 · Continúa: documentos 05 (reevaluación) y 09 (colección del proceso A)

## 1. Objetivo funcional

Mostrar, con el sistema levantado y por el Gateway, que la tarea horaria cuida las reservas sin que nadie se lo pida:

- una reserva que quedó condicional porque faltaba el pronóstico se confirma sola cuando el pronóstico llega;
- si el pronóstico empeora con más de 24 h de anticipación, la reserva sigue confirmada pero el socio queda advertido;
- si dentro de las 24 h el pronóstico sigue malo, la reserva se cancela sin penalidad;
- si Open-Meteo no responde, la reserva no se cancela nunca: queda como estaba, con una advertencia;
- si se rompe el equipo y no se puede verificar otro antes del turno, la reserva se cancela sin penalidad al llegar la hora;
- una sesión que nadie cerró se cierra sola 24 h después del turno, sin cargar horas ni inasistencias (criterio V7 del cuestionario).

Son los seis resultados de la etapa 8 del plan (Hito 3a), que lidero, y se tienen que poder mostrar en la defensa con pasos repetibles.

## 2. Relación con el dominio

- **Proceso B, pasos 1 a 6** (dominio §6): la reevaluación corre en ms-observaciones, una vez por hora (cada minuto en el perfil `demo`).
  - Paso 1: red de seguridad del equipo (reasignación; dominio §8, "ms-socios no responde" durante la reasignación).
  - Pasos 2 a 4: cielo pendiente, clima y advertencias (C.5).
  - Paso 5: REACOMODO_PENDIENTE con el turno empezado.
  - Paso 6: cierre automático (B; la reevaluación solo lo invoca).
- **R12:** sin datos de clima, la reserva queda CONDICIONAL; la falta de datos nunca cancela.
- **R14:** a 24 h o menos, el clima malo cancela con motivo CLIMA; antes, solo agrega CLIMA_DESFAVORABLE. C.9 lo hace inclusivo (decisión 0017, punto 10).
- **R16:** un REACOMODO_PENDIENTE cuyo turno empezó se cancela con EQUIPO_NO_DISPONIBLE, sin penalidad.
- **Dominio §8, "Open-Meteo no responde en la reevaluación":** se mantiene la última evaluación, se agrega ESTADO_NO_CONFIRMADO, se avisa y nunca se cancela (decisión 0017, punto 7).
- **Cierre automático:** "más de 24 h" después del fin, estricto (decisión 0008, punto 4), FINALIZADA con el indicador, sin horas ni inasistencia (decisión 0015, punto 11).
- **Dominio §11:** CONDICIONAL → CONFIRMADA, CONFIRMADA → CANCELADA (CLIMA), CONFIRMADA → REACOMODO_PENDIENTE → CANCELADA (EQUIPO_NO_DISPONIBLE), CONFIRMADA → FINALIZADA.
- **Reglas que condicionan cómo se prueba:**
  - R17: una sola reserva activa del Refractor en el turno fijo;
  - R15: la colección cancela solo a más de 3 h del turno, así no registra inasistencias;
  - R4: tres inasistencias suspenderían a `socio.pleno` y romperían R1 en las corridas siguientes;
  - R2: `socio.pleno` tiene cupo 2 por semana; la colección nunca deja más de una reserva activa en esa semana.
- **Plan:** 8.2 (etapa 8), 8.4 (variables de la colección, avisos legibles y zona horaria), 8.5 (perfil `demo`), C.5 y C.9.

## 3. Responsabilidad arquitectónica

- **La colección del proceso B es mía:** soy la líder del Hito 3a (plan 8.2, etapa 8: "D; B, C") y la autora de la reevaluación (documento 05). El plan 8.4 también me asigna las variables de la colección E2E, que los avisos se lean bien en el log y, con C, la zona horaria.
- **Esta tarea no cambia código de nadie más.** Arma pedidos y documenta cómo mover el reloj y el escenario de WireMock. Lo que recorre ya está implementado:
  - la reevaluación, el State de la reserva y los avisos (D);
  - el evaluador y los fixtures de WireMock (C);
  - la reasignación y el cierre automático (B, en ms-observaciones) y los daños y el aviso de eventos (B, en ms-equipamiento);
  - la elegibilidad del socio (A).
- **El único cambio de código es mío:** una línea de log en `ReevaluacionService` para el cierre automático (sección 4.4), en un commit propio.
- **No me corresponde, y no lo toco:** `CierreServiceImpl` y `ReasignacionServiceImpl` (B), los fixtures y el `docker-compose.demo.yml` (C y B), los datos de prueba (A y B) y la configuración compartida de logging y Jackson. El README general se actualiza en la tarea D.4.

## 4. Decisiones de diseño

Son decisiones sobre cómo probar, con el mismo criterio que el documento 09. No cambian ningún contrato, regla ni código ajeno, así que no llevan una decisión nueva. Al empezar, la próxima libre era la 0027. Después la usó B (`0027-reasignacion-concurrente.md`), y la de A se renumeró a la 0028 (sección 17).

### 4.1 Tabla de criterios

Todas las reservas son de `socio.pleno`, de Marte, con el Refractor (2), en el turno fijo del 20/10/2026 de 08:30 a 09:30 UTC (T). "Espera" es lo que hay que esperar después de reiniciar ms-observaciones: que diga `(healthy)` y, desde ahí, menos de un minuto, porque la reevaluación corre en el segundo 0 de cada minuto.

| Criterio | Reloj de ms-observaciones (desfase) | Escenarios de WireMock (Horizons: `despejado`) | Usuario | Espera | Línea del log (`N` = id de la reserva) |
|---|---|---|---|---|---|
| 1. CONDICIONAL → CONFIRMADA | T − 48 h (18/10 08:30) | Se crea con Open-Meteo `fuera-de-alcance`; se reinicia con `despejado` | `socio.pleno` | `(healthy)` + < 1 min | `Aviso al socio 2222… sobre la reserva N: Tu reserva quedó confirmada` |
| 2. CLIMA_DESFAVORABLE a más de 24 h | T − 48 h | Se crea con `despejado`; se reinicia con `nublado` | `socio.pleno` | Ídem | `… sobre la reserva N: Cambiaron las advertencias de tu reserva: [CLIMA_DESFAVORABLE]` |
| 3. Cancelación CLIMA a menos de 24 h | Se crea a T − 48 h; se reinicia a T − 20 h (19/10 12:30) | Se crea con `despejado`; se reinicia con `nublado` | `socio.pleno` | Ídem | `… sobre la reserva N: Tu reserva se canceló sin penalidad porque el pronóstico no cumple las condiciones. Podés volver a reservar` |
| 4. Open-Meteo caído | Se crea a T − 48 h; se reinicia a T − 20 h | Se crea con `despejado`; se reinicia con `http://open-meteo-caido:8080`, un host que no existe | `socio.pleno` | Ídem, y una pasada más para ver que no cambia ni vuelve a avisar | `… sobre la reserva N: Cambiaron las advertencias de tu reserva: [ESTADO_NO_CONFIRMADO]` |
| 5. REACOMODO_PENDIENTE al llegar el turno | T − 48 h; después T + 15 min (20/10 08:45) | `despejado` | `socio.pleno` crea y verifica; `instructor` rompe y repara el equipo 2 | Después del daño, hasta 2 min (la entrega del evento es cada minuto); después del reinicio, `(healthy)` + < 1 min | ms-observaciones: `La reserva N queda en REACOMODO_PENDIENTE: no se pudo verificar un equivalente` (dos por minuto mientras ms-socios esté detenido) y, después del reinicio, `… sobre la reserva N: Tu reserva se canceló sin penalidad porque no se pudo reasignar a otro equipo antes del inicio del turno`. ms-equipamiento: `Evento … sigue pendiente (intento N): … Read timed out` cada minuto, y `entregado` recién después de la cancelación (sección 13) |
| 6 / V7. Cierre automático | Se crea a T − 48 h (con la colección del proceso A); se reinicia a fin + 24 h 30 min (21/10 10:00) | `despejado` | `socio.pleno` | `(healthy)` + < 1 min | `Reserva N cerrada automáticamente, sin horas ni inasistencia` (línea nueva en `ReevaluacionService`, 4.4) |

Ningún criterio va a `02-manual` por la fecha fija de WireMock: moviendo el reloj, los seis se reproducen de punta a punta. `02-manual` queda para la verificación del traceId de la reevaluación (decisión 0025), que se hace mirando los logs.

### 4.2 Configuraciones de ms-observaciones

Cada criterio reinicia solo ms-observaciones con una de estas configuraciones. Los bloques exactos (PowerShell y Git Bash) están en la documentación de la colección y en los Docs del pedido que necesita cada una.

| Configuración | Reloj | Bloque | Turno | `DEMO_OPENMETEO_URL` | La usan |
|---|---|---|---|---|---|
| `base` | 18/10/2026 08:30 UTC | Reloj nuevo para crear; mismo reloj en 1.2 | a 48 h | `…/open-meteo/despejado` | Crear las reservas de los criterios 2 a 5; verificar el 1; liberar el turno; la limpieza |
| `fuera-de-alcance` | 18/10/2026 08:30 UTC | Reloj nuevo | a 48 h | `…/open-meteo/fuera-de-alcance` | Crear la CONDICIONAL del criterio 1 |
| `nublado-48h` | 18/10/2026 08:30 UTC | Mismo reloj | a 48 h | `…/open-meteo/nublado` | Criterio 2 |
| `nublado-20h` | 19/10/2026 12:30 UTC | Reloj nuevo | a 20 h | `…/open-meteo/nublado` | Criterio 3 |
| `caido-20h` | 19/10/2026 12:30 UTC | Reloj nuevo | a 20 h | `http://open-meteo-caido:8080` | Criterio 4 |
| `turno-empezado` | 20/10/2026 08:45 UTC | Reloj nuevo | empezó hace 15 min | `…/open-meteo/despejado` | Criterio 5, segunda parte |
| `cierre` | 21/10/2026 10:00 UTC | Reloj nuevo | terminó hace 24 h 30 min | `…/open-meteo/despejado` | V7 |

`DEMO_HORIZONS_URL` es siempre `…/horizons/despejado`.

- **Reloj nuevo:** calcula el desfase para que el servidor crea que es el instante de la tabla en el momento del reinicio.
- **Mismo reloj:** reusa el `DESFASE_SEGUNDOS` del `.env` y cambia solo el escenario de WireMock. Si el `.env` no tiene un reloj del 18/10 (`base`, `fuera-de-alcance` o `nublado-48h`), no reinicia y lo dice.
- **Por qué los reinicios a 20 h, al turno y al cierre pueden calcular un reloj nuevo:** adelantan el reloj un día o más con respecto a la creación, así que el "ahora" nuevo queda siempre después de `creadaEn`. Los que vuelven a evaluar a 48 h no: un reloj nuevo volvería al 18/10 08:30 y quedaría antes de la creación (pasó en la primera corrida del criterio 1; tabla 4.3).

### 4.3 Decisiones

| Tema | Alternativas | Elegida y por qué |
|---|---|---|
| Qué turno usan las reservas | a) Turnos relativos, como la CONDICIONAL del proceso A; b) el turno fijo de WireMock, moviendo el reloj | **b).** WireMock solo tiene datos del 20/10/2026 de 08:30 a 09:30 UTC, y el evaluador exige las muestras exactas del turno. Con un turno relativo, el clima nunca se verificaría: no se podría confirmar, advertir ni cancelar por clima. Lo que cambia de un criterio a otro es dónde queda el reloj con respecto a ese turno |
| Cómo se cambia el escenario | a) Bajar y levantar todo el demo; b) reiniciar solo ms-observaciones | **b),** con `up -d --no-deps --force-recreate ms-observaciones`. El perfil `demo` solo cambia ms-observaciones (README). `--no-deps` no toca los demás servicios: en el criterio 5, ms-socios tiene que seguir detenido. `--force-recreate` crea el contenedor de nuevo aunque las variables no cambien, así también se vacía la caché de Horizons y Open-Meteo, que vive en memoria |
| Reloj al reiniciar dentro de un criterio | a) Recalcular siempre el desfase hasta el instante de la tabla; b) reusar el del `.env` cuando solo cambia el escenario | **b).** Con a), entre la creación y la verificación pasan unos minutos reales y el reloj vuelve atrás: en la primera corrida del criterio 1 la pasada que confirmó corrió con un "ahora" 25,6 s anterior a `creadaEn`, y el test que compara las dos fechas lo detectó. Los bloques de "mismo reloj" (1.2 y 2.2) leen `DESFASE_SEGUNDOS` del `.env`, controlan que sea un reloj del 18/10 y, si no, no reinician. Van entre `& { }` en PowerShell y entre paréntesis en bash, para que un control fallido corte el bloque y no llegue al `docker compose` |
| Imagen del demo | Confiar en la imagen que ya está | **Levantar el demo con `--build` después de traer `develop` o de compilar.** El demo es otro proyecto de Docker, con sus propias imágenes (`club-astronomico-demo-*`), y `--force-recreate` no recompila. En la primera corrida del criterio 1, la imagen del demo era del 08/11, anterior al MR !54: su `app.jar` no tenía `micrometer-tracing-bridge-brave` y el log salía sin traceId. Está en "Arranque desde cero" de la colección |
| Variables de la terminal | Fijar solo la que cambia | **Cada bloque fija las tres** (`DEMO_DESFASERELOJ`, `DEMO_HORIZONS_URL`, `DEMO_OPENMETEO_URL`). Quedan guardadas en la terminal: si un bloque fijara solo el reloj, el siguiente reinicio arrastraría el Open-Meteo `nublado` del criterio anterior sin que se note |
| Cómo sabe la colección con qué se reinició | a) Confiar en que se siguió el orden; b) un `.env` que escribe el bloque | **b).** El bloque escribe `docs/pruebas/proceso-b/.env` con `DESFASE_SEGUNDOS` y `CONFIGURACION`. Cada pedido controla en su script que la configuración sea la que necesita y, si no, no sale y dice qué bloque correr. Es el mismo mecanismo que `SOCIOS_DETENIDO` en el proceso A. Así el Runner no manda un pedido de verificación antes del reinicio, y una cancelación nunca sale con el reloj cerca del turno (R15). El `.env` no se sube (`.gitignore`) |
| Qué comprueban los tests | a) Solo el estado; b) también los instantes que guarda el servidor | **b).** Además del estado y las advertencias, `ultimoAviso.fecha` (reloj del servidor en el momento del aviso) frente al inicio del turno. Así el test del criterio 2 comprueba que se advirtió a más de 24 h y el del 3 que se canceló a 24 h o menos, sin depender del `.env` |
| Orden y dependencias entre criterios | a) Encadenar los criterios sobre la misma reserva (1 → 2 → 3); b) cada criterio con su reserva | **b).** Cada criterio crea su reserva y **deja el turno libre al terminar**: cancela la suya si sigue activa, y el criterio 5 repara el equipo 2 y comprueba que ms-socios volvió a estar disponible. Así cada uno se puede mostrar solo, en cualquier orden, y una falla no arrastra a los siguientes. Cuesta algún reinicio más que encadenarlos. `03-limpieza` queda como red de seguridad para una corrida que quedó por la mitad |
| Cuándo se cancela | Cuando termina cada criterio | **Solo con el reloj a 20 h o más del turno** (configuraciones `base`, `fuera-de-alcance`, `nublado-48h`, `nublado-20h`, `caido-20h`). Con menos de 3 h sería una cancelación tardía: ms-socios registraría una inasistencia (R15) y, con tres, suspendería a `socio.pleno` (R4) |
| Criterio 5: cómo se rompe el equipo | a) Mantenimiento; b) un daño | **b),** `POST /api/equipos/2/danios` como `instructor`: deja el equipo FUERA_DE_SERVICIO y ms-equipamiento avisa a ms-observaciones con el evento (proceso C). Mantenimiento (`/mantenimiento/inicio`) también lo sacaría de servicio, pero el daño es el caso del dominio. Se repara con `POST /api/equipos/2/reparacion` |
| Criterio 5: por qué queda en REACOMODO_PENDIENTE | — | El único equivalente del Refractor para Marte es el principal (AMBAS), que pide AVANZADA. La reasignación consulta a ms-socios si el socio lo puede usar; con ms-socios detenido no lo puede verificar y deja la reserva pendiente (decisión 0018, punto 4). Con ms-socios andando, `socio.pleno` (BASICA) no lo podría usar y la reserva se cancelaría enseguida, sin pasar por REACOMODO_PENDIENTE. El pedido que rompe el equipo solo sale con `SOCIOS_DETENIDO=si` en el `.env`, como el 503 del proceso A |
| Criterio 4: cómo se simula la caída | a) Una ruta de WireMock que no existe (404); b) un host que no existe | **b),** `http://open-meteo-caido:8080`. Es "la API no responde" (dominio §8): falla la conexión, con los reintentos de Resilience4j. Un 404 es una respuesta de la API, no una caída. El evaluador da `CLIMA_SIN_VERIFICAR` en los dos casos |
| Criterio 4: a qué distancia del turno | a) A más de 24 h; b) a 20 h | **b).** A 20 h, un pronóstico malo cancelaría (criterio 3). Que con Open-Meteo caído la reserva siga CONFIRMADA justo ahí muestra que la falta de datos nunca cancela. Un segundo pedido, una pasada después, comprueba que no cambia y que no vuelve a avisar (C.5) |
| Criterio 5: a qué hora después del inicio | — | **T + 15 min,** antes del fin (09:30). Cualquier instante desde el inicio cumple R16 (`inicio <= ahora`); con 15 min hay margen para el arranque del contenedor |
| V7: qué reloj | — | **21/10/2026 10:00 UTC.** El cierre automático toma las reservas con `fin < ahora - 24 h`, estricto (decisión 0008, punto 4): hace falta un instante posterior al 21/10 09:30. Media hora de margen cubre el arranque |
| V7: qué reserva | a) Una creada por esta colección; b) la CONFIRMADA de V1, de la colección del proceso A | **b),** como pide el criterio: `proceso-a/01-hito-1/01-confirmada`, sin correr la limpieza del proceso A. Después del bloque `base`, otro bloque escribe `docs/pruebas/proceso-a/.env`: **copia** el `DESFASE_SEGUNDOS` del `.env` de esta colección (el del servidor; recalcularlo daría otro número), **reemplaza solo esa línea**, que es lo único que lee el script del proceso A, y **conserva las demás** (por ejemplo `SOCIOS_DETENIDO`). Si el archivo no existe, lo crea; si el `.env` de esta colección no dice `base`, no escribe nada |
| V7: con qué datos | a) Reusar una CONFIRMADA de V1 que ya esté en la base; b) crear una V1 nueva sin borrar nada; c) `down -v` y empezar de cero | **b), acordado con D el 10/11.** Consulta de solo lectura a la base del demo antes de V7: 11 reservas, todas CANCELADAS (las dos CONFIRMADAS de V1 de corridas del proceso A las canceló su limpieza, así que a) no se puede: una cancelada no vuelve a estar activa), 0 inasistencias, los cinco equipos OPERATIVOS, sin daños ni eventos pendientes. Las canceladas no cuentan para R17 ni para R2. c) obligaría a volver a pedir todos los tokens (Keycloak reimporta el realm con claves nuevas) y borraría las reservas de las corridas registradas en la sección 13, sin ninguna ventaja para el criterio |
| Usuarios | Uno solo | **`socio.pleno` en la colección e `instructor` en carpetas propias** (`tokenConfig.id: instructor`), solo en el criterio 5 y en la limpieza: son los únicos pedidos de rol INSTRUCTOR. Cada carpeta del instructor empieza con un ping que controla el `sub`. Las de `socio.pleno` no llevan un ping propio: el `instructor` no puede crear ni ver reservas de `socio.pleno`, así que un token equivocado da 403, y el test lo dice |
| Dónde van las instrucciones de cada criterio | a) Docs de la carpeta (`folder.yml`); b) Docs de cada pedido | **b).** Ninguna colección del equipo usa docs en un `folder.yml`, y no está comprobado cómo los muestra Bruno 4.3.0. Los Docs de un pedido sí, como el 503 del proceso A. Cada pedido dice qué configuración necesita, el bloque exacto si hay que reiniciar, cuánto esperar y qué línea buscar |
| Id de la reserva para el `grep` | Buscarla con `GET /api/reservas` | **En el nombre de un test del pedido que la crea** ("reserva 12 creada…"), que el Runner muestra. Los ids se guardan en variables de ejecución, como en el proceso A |

### 4.4 Línea de V7

`CierreServiceImpl` (B) no escribe ninguna línea cuando cierra una reserva, y el cierre no avisa al socio (decisión 0015, punto 9). La llamada sale de mi código, `ReevaluacionService.ejecutar`, pero `cerrarAutomaticamente(ahora)` no devuelve nada (A.6), así que ahí no se sabe qué reservas cerró.

| Alternativas | Elegida y por qué |
|---|---|
| a) Que B agregue un `log.info` en `CierreServiceImpl`; b) sin línea: verificar V7 con el `GET` y con la ausencia de pedidos a `/horas` y a `/inasistencias` en el log del demo; c) una línea en mi código, `ReevaluacionService` | **c), confirmada por D.** No toca código de B ni ningún contrato, y deja una línea positiva para V7 |

Cómo funciona:

- antes de llamar a `cerrarAutomaticamente(ahora)`, `ReevaluacionService` lee `consultas.pendientesDeCierre(ahora)`, que es mi interfaz (A.6): las CONFIRMADA o CONDICIONAL que ya terminaron;
- después, relee cada una con `buscarPorId` y escribe un `log.info` por cada una que haya quedado FINALIZADA con `cierreAutomatico`: `Reserva N cerrada automáticamente, sin horas ni inasistencia`;
- lee con `ahora`, y no con `ahora - 24 h`: así no repite el parámetro de B (`reservas.cierre-automatico-horas`). Se releen de más las que terminaron hace menos de 24 h, que no cambian y no se registran;
- lleva sus tests en `ReevaluacionServiceTest` y va en un commit propio (`feat(obs-reevaluacion)`), separado del de la colección, en el paso 4.

El `GET` sigue siendo la verificación principal (FINALIZADA, `cierreAutomatico: true`, `asistio` y `horasUso` en `null`); la línea del log es la evidencia de que la cerró la tarea.

### 4.5 Consecuencias

- Correr la colección entera pide unos doce reinicios de ms-observaciones (cada uno, un minuto y medio hasta el `(healthy)`, más la espera de la pasada) y dos usuarios. Cada criterio se puede correr solo.
- Si una corrida queda por la mitad, el turno fijo puede quedar ocupado: `00-preparacion/04-turno-fijo-libre` lo detecta y dice cómo liberarlo.
- **La hora del log es la real, no la del reloj desplazado.** `DEMO_DESFASERELOJ` solo desplaza el bean `Clock` (plan 8.5); Logback toma la hora del sistema. Las fechas del JSON (`creadaEn`, `ultimoAviso.fecha`, `ultimaEvaluacion.evaluadoEn`) son del reloj desplazado. Las dos van en UTC (revisión de la zona horaria, sección 13).
- **Cada reinicio borra el log de ms-observaciones.** `--force-recreate` crea un contenedor nuevo, y su log arranca de cero. La línea de un criterio se busca (y se copia, si hace falta como evidencia) antes de pegar el bloque del criterio siguiente.
- **En Windows PowerShell 5.1, los acentos del log se ven mal** (`ó` como `├│`): el servicio escribe UTF-8 (bytes `c3 b3`, comprobado en el log del contenedor) y la consola lo lee con su página de códigos. Los Docs indican `[Console]::OutputEncoding = [System.Text.Encoding]::UTF8`. No es un problema del servicio (revisión de los avisos, sección 13).
- Si Bruno se cierra a mitad de una corrida, los ids de las variables de ejecución se pierden. `03-limpieza` no depende de ellos: busca las reservas activas del turno fijo con `GET /api/reservas`. Lo que la API no puede deshacer (una inasistencia, una suspensión) pide `down -v`.

## 5. Estructura de archivos

Rutas de la colección relativas a `docs/pruebas/proceso-b/`. Todos los archivos de la colección son nuevos.

| Archivo | Nuevo o modificado | Responsabilidad |
|---|---|---|
| `opencollection.yml` | Nuevo | Auth de la colección (`socio.pleno`, `tokenConfig.id: socio`); script que lee el `.env` y calcula `ahoraServidor`; documentación: configuraciones y bloques, cómo leer el log, usuarios, orden de las corridas y arranque desde cero |
| `environments/demo.yml` | Nuevo | Gateway, `sub` de `socio.pleno` y de `instructor`, sitio del club, Marte, Refractor, equipo principal (el único equivalente, criterio 5) y turno fijo (20/10/2026 08:30 a 09:30 UTC) |
| `.gitignore` | Nuevo | Que el `.env` no se suba |
| `00-preparacion/` (4 pedidos) | Nuevo | Ping de `socio.pleno`, catálogo, equipos y "el turno fijo está libre" |
| `01-hito-3a/01-condicional-a-confirmada/` (1.1 a 1.3) | Nuevo | Criterio 1 |
| `01-hito-3a/02-clima-desfavorable-mas-de-24h/` (2.1 a 2.3) | Nuevo | Criterio 2 |
| `01-hito-3a/03-cancelacion-clima-menos-de-24h/` (3.1 a 3.3) | Nuevo | Criterio 3 |
| `01-hito-3a/04-open-meteo-caido/` (4.1 a 4.4) | Nuevo | Criterio 4, con una pasada más en 4.3 |
| `01-hito-3a/05-reacomodo-vencido/` (5.1, 5.3 a 5.5) | Nuevo | Criterio 5, del lado de `socio.pleno` |
| `01-hito-3a/05-reacomodo-vencido/02-instructor-rompe/` y `06-instructor-repara/` | Nuevo | Criterio 5, del lado de `instructor`: ping, daño y reparación del Refractor |
| `01-hito-3a/06-v7-cierre-automatico/` (6.1 y 6.2) | Nuevo | V7, sobre la CONFIRMADA de V1 de la colección del proceso A |
| `02-manual/01-traceid-reevaluacion.yml` | Nuevo | Cómo verificar el traceId de la reevaluación en los logs (decisión 0025) |
| `03-limpieza/` (4 pedidos) | Nuevo | Red de seguridad: ms-socios responde, busca y cancela las reservas activas del turno fijo, y controla las inasistencias |
| `03-limpieza/05-instructor-repara/` | Nuevo | Repara el Refractor si quedó roto |
| `ms-observaciones/…/reevaluacion/ReevaluacionService.java` | Modificado | Una línea de log por cada reserva que cierra el cierre automático (sección 4.4) |
| `ms-observaciones/…/reevaluacion/ReevaluacionServiceTest.java` | Modificado | 6 tests de esa línea |
| `ms-observaciones/…/reevaluacion/ReevaluacionTransaccionTest.java` | Modificado | 1 test de esa línea, con PostgreSQL y el `CierreServiceImpl` real |
| `docs/integrantes/d/10-proceso-b-e2e.md` | Nuevo | Este documento |

No se tocó código de otras integrantes, configuración compartida ni el README general (sección 17). Cada pedido tiene sus Docs: qué configuración necesita, el bloque si hay que reiniciar, cuánto esperar y qué línea buscar en el log.

Commits de la rama, en orden: `test(obs-reevaluacion)` esqueleto y secciones 1 a 4 → criterios 1 y 2 → criterios 3 y 4 y traceId → `feat(obs-reevaluacion)` la línea de V7 → `test(obs-reevaluacion)` criterio 5 y V7 → `test(obs-reevaluacion)` limpieza, revisiones del plan 8.4 y este documento completo.

## 6. Explicación del código

**El `.env` de la colección y el script de `opencollection.yml`.** Cada bloque de la terminal reinicia ms-observaciones con tres variables (`DEMO_DESFASERELOJ`, `DEMO_HORIZONS_URL` y `DEMO_OPENMETEO_URL`) y escribe `docs/pruebas/proceso-b/.env` con `DESFASE_SEGUNDOS` y `CONFIGURACION`. Bruno lee ese archivo con `bru.getProcessEnv`. El script de la colección corre antes de cada pedido:

- si el `.env` falta o está incompleto, no deja salir ningún pedido y dice qué bloque correr;
- calcula `ahoraServidor` (reloj real más el desfase). Lo usa el test que compara `creadaEn` con el reloj del servidor: si no coinciden, el `.env` no corresponde al último reinicio.

**Los controles de cada pedido.** El `before-request` de cada pedido compara `CONFIGURACION` con las que acepta. Así:

- un pedido de verificación no sale antes del reinicio que lo prepara;
- una cancelación nunca sale con el reloj a menos de 20 h del turno (R15);
- el daño del criterio 5 no sale sin `SOCIOS_DETENIDO=si` (sin ms-socios no se puede verificar un equivalente, tabla 4.3).

**Las variables de ejecución de cada criterio.** `idCriterioN` (la reserva), `verificadoCriterioN` (se cumplió la verificación) e `idLiberarCriterioN` (la que cancela el último pedido). El último pedido de cada criterio solo sale después de la verificación. Si no hay reserva en la sesión, cancela la 0 y acepta el 404, como el proceso A. El criterio 5 agrega `equipoRotoCriterio5` y `sociosDisponibleCriterio5`, para que la reparación vaya después de la cancelación y de levantar ms-socios.

**Los tests que miran instantes del servidor.** Además del estado y las advertencias, comparan `ultimoAviso.fecha` con el inicio del turno: el aviso del criterio 2 tiene que ser a más de 24 h, y el del 3 a 24 h o menos. Así el test comprueba la ventana de R14 con el reloj del servidor y no depende del `.env`.

**Las carpetas del instructor.** Cada una repite el bloque OAuth2 de la colección con `tokenConfig.id: instructor` y `login_hint=instructor`, y empieza con un ping que compara el `sub`. Es el mismo mecanismo de autenticación por carpeta que el documento 09.

**`03-limpieza`.** Una red de seguridad para una corrida que quedó por la mitad. No usa los ids de la sesión:

- `01` comprueba que ms-socios responde, que el token es de `socio.pleno` y que el `.env` ya no dice `SOCIOS_DETENIDO=si`;
- `02` lista las reservas de `socio.pleno` (`GET /api/reservas`) y guarda la primera activa del turno fijo en `idLimpieza` (0 si no hay);
- `03` la cancela con el mismo control de configuración que los "liberar el turno". Si era de un criterio de la sesión, borra sus variables. Si queda otra, el test pide repetir `02` y `03`;
- `04` busca inasistencias de `socio.pleno` con la fecha del turno fijo (R4 toma como fecha el inicio del turno). Si hay una, no se puede deshacer por la API y pide `down -v`;
- `05-instructor-repara` repara el Refractor, pero solo después de que `03` dejó el turno sin reservas activas (`limpiezaSinActivas`): con una REACOMODO_PENDIENTE todavía activa, la reevaluación la devolvería a CONFIRMADA. Acepta el 409 solo si el `detail` dice que ya está OPERATIVO.

**La línea de V7 en `ReevaluacionService`.** `cerrarAutomaticamente(ahora)` envuelve la llamada a `CierreService` (B): antes lista las terminadas con `consultas.pendientesDeCierre(ahora)`, después relee cada una y registra con INFO las que quedaron FINALIZADAS con `cierreAutomatico`. Si listar o releer falla, el cierre corre igual y solo se pierde la línea. El porqué está en la sección 4.4.

## 7. Flujo de ejecución

Lo que recorre cada criterio, desde que se reinicia ms-observaciones hasta que Bruno verifica:

```mermaid
sequenceDiagram
    autonumber
    participant T as Terminal (bloque)
    participant O as ms-observaciones
    participant E as ms-equipamiento
    participant S as ms-socios
    participant W as WireMock
    participant B as Bruno
    participant G as Gateway

    T->>O: up --no-deps --force-recreate con DEMO_DESFASERELOJ, DEMO_HORIZONS_URL y DEMO_OPENMETEO_URL
    T->>T: escribe .env (DESFASE_SEGUNDOS, CONFIGURACION)
    Note over O: ReevaluacionTarea, @Scheduled cron "0 * * * * *" (perfil demo)
    O->>O: ReevaluacionService.ejecutar(), un solo "ahora" del Clock desplazado
    O->>O: 1. cancelarReacomodosVencidos: R16 (criterio 5)
    O->>E: 2. revisarEquipos: GET /internal/equipos/{id} (token de club-servicio)
    alt equipo no operativo
        O->>S: ReasignacionService (B): ¿el socio puede usar el equivalente?
    end
    O->>W: ReevaluadorReserva: Horizons y Open-Meteo (pasos 2 a 4)
    O->>O: guardarYAvisar: save con @Version y AvisoService (línea "Aviso al socio …")
    O->>O: 3. cerrarAutomaticamente: CierreService (B) y la línea de V7
    O->>O: 4. noches (A)
    B->>G: GET /api/reservas/{id} (token de socio.pleno)
    G->>O: valida el JWT y enruta
    O-->>B: ReservaDTO: estado, advertencias, motivo, ultimoAviso
```

- Cada paso de `ejecutar` está protegido por separado (`paso`): si uno falla, los demás corren igual y queda un WARN.
- La línea del aviso y la de V7 salen en el hilo `scheduling-1`, con el traceId de la pasada (decisión 0025). La consulta a ms-equipamiento lleva el mismo traceId (sección 13).
- En el criterio 5 hay un segundo camino: ms-equipamiento manda el evento (`POST /internal/eventos/equipos-no-operativos`) a `ReasignacionService`, en un hilo `nio-8083-exec`. Los dos caminos dejan la reserva en REACOMODO_PENDIENTE (sección 13).

## 8. Interacciones

| Con | Qué | Token | Si falla |
|---|---|---|---|
| Keycloak | Un token de `socio.pleno` (colección) y uno de `instructor` (carpetas del criterio 5 y de la limpieza), con PKCE contra `club-web` | — | Bruno no manda el pedido hasta tener el token |
| Gateway | `POST /api/reservas`, `GET /api/reservas` y `/{id}`, la cancelación, los pings, `POST /api/equipos/2/danios` y `/reparacion`, `GET /api/socios/{sub}/inasistencias` | El del usuario de la carpeta | 401 si venció; 500 mientras ms-observaciones arranca (sección 17) |
| Docker Compose (terminal) | Reiniciar ms-observaciones con otro reloj o escenario; detener y levantar ms-socios | — | El script de cada pedido detecta un `.env` que no corresponde |
| ms-equipamiento (desde la reevaluación) | Estado de cada equipo con reservas futuras | `club-servicio` (client credentials, `TokenInterceptor`): la tarea no tiene usuario | Se sigue con el último estado conocido (dominio §8) |
| ms-socios (desde la reasignación) | Si el socio puede usar el equivalente | `club-servicio` | Criterio 5: REACOMODO_PENDIENTE, nunca se reasigna sin verificar |
| WireMock | Horizons `despejado` y Open-Meteo `despejado`, `nublado` o `fuera-de-alcance`; `open-meteo-caido` es un host que no existe | — | Criterio 4: ESTADO_NO_CONFIRMADO, nunca se cancela |

## 9. Persistencia

No cambia ninguna entidad, tabla ni consulta. La línea de V7 usa dos métodos de `ReservaConsultas` que ya existían (`pendientesDeCierre` y `buscarPorId`).

Lo que queda en la base después de una corrida completa: una reserva por criterio, CANCELADA (criterios 1 a 5) o FINALIZADA (la V1 de V7), y el Refractor OPERATIVO. Las canceladas y finalizadas no cuentan para R17 ni para R2, así que la colección se puede volver a correr sin `down -v`. Las horas del Refractor no cambian: el cierre automático no las carga.

Fuera de la base: `docs/pruebas/proceso-b/.env` y, para V7, la línea `DESFASE_SEGUNDOS` de `docs/pruebas/proceso-a/.env`. Ninguno se sube.

## 10. Validaciones y reglas

Dónde está implementada cada regla que recorre la colección:

| Regla | Dónde | Criterio |
|---|---|---|
| R12 y C.5: sin clima, CONDICIONAL; con clima, se confirma | `ReevaluadorReserva.climaFueraDeAlcance` (no cambia nada) y `climaCumple` (`Reserva.confirmar`) | 1 |
| R14: antes de 24 h solo CLIMA_DESFAVORABLE; a 24 h o menos cancela con CLIMA, inclusivo (C.9) | `ReevaluadorReserva.climaNoCumple`, con `reevaluacion.cancelacion-clima-horas` (24) | 2 y 3 |
| Dominio §8, Open-Meteo no responde: ESTADO_NO_CONFIRMADO, nunca cancela | `ReevaluadorReserva.openMeteoNoResponde` (decisión 0017, punto 7) | 4 |
| C.5: avisar solo si cambia el conjunto de advertencias | `ReevaluadorReserva.evaluar`, que compara con las de antes | 2 y 4 (4.3 comprueba que no se repite) |
| Dominio §8: no reasignar sin verificar | `ReasignacionServiceImpl` (B): `DEJAR_PENDIENTE` si ms-socios no responde | 5 |
| R16: REACOMODO_PENDIENTE con el turno empezado se cancela con EQUIPO_NO_DISPONIBLE | `ReevaluacionService.cancelarReacomodosVencidos` → `ReevaluadorReserva.cancelarReacomodoVencido` | 5 |
| Cierre automático: `fin < ahora − 24 h`, estricto, sin horas ni inasistencia | `CierreServiceImpl.cerrarAutomaticamente` (B) | V7 |
| R15: cancelación sin inasistencia a más de 3 h; REACOMODO_PENDIENTE sin penalidad | `ReservaService.cancelar` y `cuentaComoInasistencia` (D) | Los "liberar el turno" y la limpieza |
| R17: una reserva activa del Refractor en el turno fijo | `ReservaRepository.existeSuperpuesta` | Por qué cada criterio libera el turno |

## 11. Manejo de errores

La colección no prueba errores de la API: prueba estados. Los errores aparecen en tres lugares.

**Respuestas que la colección anticipa, con un mensaje propio en el test:**

| Pedido | Respuesta | Causa probable que dice el test |
|---|---|---|
| Los que van después de un reinicio | 500 del Gateway, sin `codigo` | ms-observaciones todavía no está `(healthy)`: esperar y reenviar, sin volver a correr el bloque |
| Los que crean | 409 `SOLAPAMIENTO` | El turno fijo está ocupado: `00-preparacion/04-turno-fijo-libre` dice por cuál reserva |
| Los que crean | 503 `SERVICIO_NO_DISPONIBLE` | ms-socios quedó detenido de una corrida anterior |
| Cualquiera de `socio.pleno` | 403 | El token de la colección no es de `socio.pleno` |
| Los "liberar el turno" y `03-limpieza/03` | 404 `RESERVA_NO_ENCONTRADA` con la reserva 0 | No había nada que cancelar: se acepta |
| Las reparaciones | 409 `TRANSICION_INVALIDA` | El Refractor ya estaba OPERATIVO: se acepta. En la limpieza, solo si el `detail` lo dice |

Ejemplo del 404 que aceptan (formato de A.4, armado por `Problemas` de club-commons):

```json
{
  "type": "https://club-astronomico.local/errores/no-encontrado",
  "title": "Recurso no encontrado",
  "status": 404,
  "detail": "No existe la reserva 0",
  "instance": "/api/reservas/0/cancelacion",
  "codigo": "RESERVA_NO_ENCONTRADA"
}
```

**Pedidos que no salen:** si la configuración no es la que el pedido necesita, su `before-request` lanza un error que dice qué bloque correr. Bruno lo muestra en lugar de la respuesta.

**Fallas dentro de la reevaluación:** no llegan a Bruno; quedan en el log de ms-observaciones. Cada paso de `ejecutar` tiene su `try`: "No se pudo … en esta reevaluación". Un conflicto de versión se registra con INFO, sin stack trace: "La reserva N cambió mientras se reevaluaba" (decisión 0020, punto 5). En el criterio 5, el WARN "La reserva N queda en REACOMODO_PENDIENTE: no se pudo verificar un equivalente" es el resultado esperado.

## 12. Seguridad

- **Tokens reales de Keycloak** para dos usuarios, por Authorization Code con PKCE contra `club-web`. Ningún token queda en un archivo.
- **Roles:** `socio.pleno` (SOCIO) crea, ve y cancela solo sus reservas (R15; decisión 0014, punto 4), y ve solo sus inasistencias (decisión 0023, punto 1). El daño y la reparación piden INSTRUCTOR (Anexo A.5): por eso van en carpetas propias. Con el token equivocado, la respuesta es 403 y el test lo dice.
- **La reevaluación no tiene usuario:** sus llamadas a ms-equipamiento y a ms-socios usan el token de `club-servicio` (client credentials, plan 2.2). La colección no llama a ningún `/internal/**`: los ve solo a través del log.
- **`prompt=login`** en todas las Auth, como en el documento 09: los pings detectan si igual llega un token de otro usuario.

## 13. Pruebas

Corridas en Bruno 4.3.0 contra el perfil `demo`, por el Gateway. Ningún criterio se da por verificado sin la corrida.

**Cómo correrla:** "Arranque desde cero" y la tabla "Orden" de la documentación de `opencollection.yml`. Cada criterio se puede correr solo, empezando por el bloque de su primera configuración. El orden completo pide unos doce reinicios de ms-observaciones (4.5).

### Criterios 1 y 2 (10/11/2026, demo con `build-all` y `up --build`)

| Pedido | Resultado |
|---|---|
| 1.1 Crear la CONDICIONAL (`fuera-de-alcance`) | 7/7. Reserva 8, CONDICIONAL, `CLIMA_FUERA_DE_ALCANCE`, sin advertencias |
| 1.2 La reevaluación la confirma (`base`, mismo reloj) | 7/7, incluido "el aviso es de la reevaluación" |
| 1.3 Liberar el turno | 2/2, CANCELADA con motivo SOCIO |
| 2.1 Crear la CONFIRMADA (`base`, sin reiniciar: venía de 1.3) | 7/7. Reserva 9, CONFIRMADA, `FACTIBLE` |
| 2.2 Sigue CONFIRMADA con `CLIMA_DESFAVORABLE` (`nublado-48h`, mismo reloj) | 7/7 |
| 2.3 Liberar el turno | 2/2, CANCELADA con motivo SOCIO |

Líneas del log (PowerShell, con `[Console]::OutputEncoding` en UTF-8):

```
2026-11-10T00:54:04.773Z  INFO 1 --- [ms-observaciones] [   scheduling-1] [6af26b281f04a6804fb11fbba4a3e025-4fb11fbba4a3e025] a.e.u.f.c.o.aviso.AvisoServiceImpl : Aviso al socio 22222222-2222-2222-2222-222222222222 sobre la reserva 8: Tu reserva quedó confirmada
2026-11-10T01:01:01.236Z  INFO … [   scheduling-1] [6af26ccc9a5d73af73bf9859c1ea94b2-73bf9859c1ea94b2] … sobre la reserva 9: Cambiaron las advertencias de tu reserva: [CLIMA_DESFAVORABLE]
```

**Primera corrida del criterio 1, antes de los arreglos** (sirvió para corregir la colección):

- 1.2 falló en "el aviso es de la reevaluación": el aviso quedó 25,6 s antes de `creadaEn`. El bloque de `base` recalculaba el desfase hasta el 18/10 08:30, y entre los dos reinicios habían pasado unos 2 minutos reales: el reloj del servidor retrocedió. Se arregló con los bloques de "mismo reloj" (4.2 y 4.3).
- La línea del log salía sin traceId: la imagen del demo era del 08/11, anterior al MR !54 (4.3, "Imagen del demo").
- En PowerShell, la `ó` se veía como `├│` (4.5).
- La primera vez, 1.1 salió antes de que ms-observaciones terminara de arrancar y el Gateway respondió 500 (sección 17). Reenviado con el servicio `(healthy)`, dio 201.

### Criterios 3 y 4 (10/11/2026)

| Pedido | Resultado |
|---|---|
| 3.1 Crear la CONFIRMADA (`base`) | 6/6. Reserva 10, CONFIRMADA, `FACTIBLE` |
| 3.2 Cancelada por CLIMA (`nublado-20h`, reloj nuevo) | En verde |
| 3.3 Liberar el turno | En verde (404: la reevaluación ya la había cancelado) |
| 4.1 Crear la CONFIRMADA (`base`) | 6/6. Reserva 11, CONFIRMADA |
| 4.2 Sigue CONFIRMADA con `ESTADO_NO_CONFIRMADO` (`caido-20h`, reloj nuevo) | En verde |
| 4.3 Una pasada después | 4/4: sigue CONFIRMADA, sigue con `ESTADO_NO_CONFIRMADO`, no se volvió a avisar |
| 4.4 Liberar el turno | En verde |

Línea del log del criterio 4 (una sola línea de aviso para la reserva 11, contada con `.Count`):

```
ms-observaciones-1  | 2026-11-10T01:21:07.089Z  INFO 1 --- [ms-observaciones] [   scheduling-1] [6af2717c07309ced9f73271113ce0df1-9f73271113ce0df1] a.e.u.f.c.o.aviso.AvisoServiceImpl       : Aviso al socio 22222222-2222-2222-2222-222222222222 sobre la reserva 11: Cambiaron las advertencias de tu reserva: [ESTADO_NO_CONFIRMADO]
```

**La línea del criterio 3 no quedó registrada:** el reinicio de 4.1 creó un contenedor nuevo y el log arrancó de cero. Desde entonces, los Docs dicen que la línea de un criterio se busca antes de pegar el bloque del siguiente (4.5). El resultado de 3.2 (CANCELADA con motivo CLIMA, aviso a 24 h o menos del turno) está en la respuesta del `GET`.

### Criterio 5 (10/11/2026, demo con `build-all` y `up --build` después de la suite en verde)

| Pedido | Resultado |
|---|---|
| 5.1 Crear la CONFIRMADA (`base`) | 5/5. Reserva 12, CONFIRMADA, Refractor. Bruno mostró el cartel "variables that could not be resolved: process.env.SOCIOS_DETENIDO", porque esa línea todavía no estaba en el `.env`: es esperable y quedó en los Docs. 5.1 se mandó antes de `00-preparacion`, así que su `04-turno-fijo-libre` vio el turno ocupado por la 12: tampoco es un problema |
| Paso 2: detener ms-socios | `Exited (143)` y `SOCIOS_DETENIDO=si` en el `.env` |
| 5.2.1 Ping de instructor | 2/2 |
| 5.2.2 Daño en el Refractor | 201, FUERA_DE_SERVICIO |
| 5.3 REACOMODO_PENDIENTE | 4/4: sigue con el Refractor, sin motivo, sin aviso nuevo. El token de la colección (`socio.pleno`) siguió andando aunque el último login había sido del instructor |
| 5.4 CANCELADA con EQUIPO_NO_DISPONIBLE (`turno-empezado`, reloj nuevo) | 4/4 |
| 5.5 ms-socios responde | 2/2 |
| 5.6.1 y 5.6.2 Reparar el Refractor | 2/2 y 2/2: OPERATIVO |

Línea del aviso de 5.4:

```
2026-11-10T02:42:00.978Z INFO 1 --- [ms-observaciones] [   scheduling-1] [6af284780fad5cc784cdde94e44dd688-84cdde94e44dd688] a.e.u.f.c.o.aviso.AvisoServiceImpl : Aviso al socio 22222222-2222-2222-2222-222222222222 sobre la reserva 12: Tu reserva se canceló sin penalidad porque no se pudo reasignar a otro equipo antes del inicio del turno
```

**El evento no se comportó como yo había deducido del código.** Había anticipado un `sigue pendiente` en el intento 1 y la entrega cuando se abriera el circuit breaker de ms-socios. Lo que mostró el log:

- **ms-equipamiento,** evento `ef8c4f28-a6c3-4e45-b1e9-8debc3ed4ac5`:
  - intentos 1 a 6 (02:35:03 a 02:40:03): `sigue pendiente`, todos con `ResourceAccessException … Read timed out`;
  - intento 7 (02:41:00): `Connection refused`, porque ms-observaciones se estaba reiniciando con `turno-empezado`;
  - intento 8 (02:42:01.246): `Evento ef8c4f28-… entregado: equipo 2 FUERA_DE_SERVICIO (DANIO), intento 8`. Fue un segundo después de la cancelación (02:42:00.978), cuando el equipo 2 ya no tenía reservas futuras que reasignar.
- **ms-observaciones:** cada minuto, dos WARN `La reserva 12 queda en REACOMODO_PENDIENTE: no se pudo verificar un equivalente`, uno de `scheduling-1` (la reevaluación) y otro de `nio-8083-exec` (el evento reenviado). El primero, a las 02:35:09.393.
- **Conclusión:** la reserva quedó en REACOMODO_PENDIENTE desde la primera entrega, aunque ms-equipamiento la contara como fallida. El circuit breaker nunca hizo que la reasignación respondiera en menos de 3 s, y el evento se reenvió cada minuto mientras ms-socios estuvo detenido. El criterio se cumple igual. La observación para B está en la sección 17.

### V7: cierre automático (10/11/2026, misma imagen del demo, con el `log.info` de la sección 4.4)

| Paso o pedido | Resultado |
|---|---|
| Paso 1: bloque `base` (reloj nuevo) y bloque que escribe `proceso-a/.env` | `DESFASE_SEGUNDOS=-1966938` en los dos `.env` |
| Paso 2: colección del proceso A, `00-preparacion/01-ping` y `01-hito-1/01-confirmada`, sin su limpieza | 5/5: CONFIRMADA, `FACTIBLE`, de `socio.pleno`, y "el desfase de la colección coincide con DEMO_DESFASERELOJ" en verde |
| 6.1 La V1 está CONFIRMADA y sin cerrar (`base`) | 4/4. La V1 es la reserva 13 |
| 6.2 FINALIZADA con cierre automático (`cierre`, 21/10 10:00, reloj nuevo) | 6/6: FINALIZADA, `cierreAutomatico: true`, `asistio` y `horasUso` vacíos, sin cancelar, el último aviso sigue siendo el de la creación |

Línea nueva de `ReevaluacionService`:

```
ms-observaciones-1  | 2026-11-10T03:00:01.106Z  INFO 1 --- [ms-observaciones] [   scheduling-1] [6af288b0d1d03c1dd32a8c13c61bab15-d32a8c13c61bab15] a.e.u.f.c.o.r.ReevaluacionService        : Reserva 13 cerrada automáticamente, sin horas ni inasistencia
```

- `docker compose … logs ms-equipamiento | Select-String "/horas"`: sin resultados. `docker compose … logs ms-socios | Select-String "/inasistencias"`: sin resultados. En el demo los dos servicios registran cada pedido que reciben (decisión 0025, punto 6), así que el cierre no cargó horas ni registró una inasistencia.
- La línea sale en el hilo `scheduling-1` con el traceId de la pasada, como los avisos de los criterios 1 a 5.

**Tests del `log.info`** (commit propio, antes de esta corrida): 6 nuevos en `ReevaluacionServiceTest` (28 en total) y 1 en `ReevaluacionTransaccionTest` (24), con el `CierreServiceImpl` real y PostgreSQL. ms-observaciones completo: **1108 tests, 0 fallos, 0 errores** (resumen de Maven, con el demo apagado). Tres cortes del código (no mirar `cierreAutomatico`, no registrar nunca, listar después del cierre) hicieron fallar 1, 4 y 2 tests, y el archivo quedó igual (mismo hash).

### traceId de la reevaluación (decisión 0025, punto 5; pendiente del MR !54 de B)

**Verificado** con la pasada que confirmó la reserva 8 del criterio 1. La ejecución de `ReevaluacionTarea` (hilo `scheduling-1`) y el pedido que recibió ms-equipamiento tienen el mismo traceId, `6af26b281f04a6804fb11fbba4a3e025`:

```
ms-equipamiento-1  | 2026-11-10T00:54:03.195Z DEBUG 1 --- [ms-equipamiento] [nio-8082-exec-1] [6af26b281f04a6804fb11fbba4a3e025-ce32d94a4b0107f5] o.s.web.servlet.DispatcherServlet        : GET "/internal/equipos/2", parameters={}
ms-equipamiento-1  | 2026-11-10T00:54:03.366Z DEBUG 1 --- [ms-equipamiento] [nio-8082-exec-1] [6af26b281f04a6804fb11fbba4a3e025-ce32d94a4b0107f5] o.s.web.servlet.DispatcherServlet        : Completed 200 OK
ms-observaciones-1 | 2026-11-10T00:54:04.773Z  INFO 1 --- [ms-observaciones] [   scheduling-1] [6af26b281f04a6804fb11fbba4a3e025-4fb11fbba4a3e025] a.e.u.f.c.o.aviso.AvisoServiceImpl : Aviso al socio 22222222-2222-2222-2222-222222222222 sobre la reserva 8: Tu reserva quedó confirmada
```

- El spanId de ms-observaciones es la mitad final del traceId: el span raíz que abrió la tarea programada. ms-equipamiento tiene su propio span, el del pedido que recibió.
- La consulta al equipo va antes que el aviso, como el orden de la pasada (decisión 0017, punto 2).
- La instrucción para repetirlo está en `02-manual/01-traceid-reevaluacion`. No hace falta repetirlo en el criterio 5.

### `03-limpieza`

**Corrida en Bruno (10/11/2026, después de V7 y del bloque `base`), todo en verde:**

| Pedido | Resultado |
|---|---|
| Runner sobre `03-limpieza`: `01` | 3/3: ms-socios responde, el token es de `socio.pleno`, el `.env` ya no dice `SOCIOS_DETENIDO=si` |
| `02` | 200, "el turno fijo ya está libre: no hay nada que cancelar" |
| `03` | 404 `RESERVA_NO_ENCONTRADA`, "no había ninguna activa" |
| `04` | 200, "ninguna inasistencia de `socio.pleno` en el turno fijo" |
| `05-instructor-repara`, aparte: ping | 2/2, token de `instructor` |
| Reparación | 409 `TRANSICION_INVALIDA`, "el Refractor ya estaba OPERATIVO" |

Es el caso esperado después de una corrida completa: cada criterio había liberado su turno, la V1 (reserva 13) estaba FINALIZADA y el criterio 5 había reparado el Refractor. Confirma también que ninguna corrida registró una inasistencia de `socio.pleno`.

**Los casos con algo para limpiar se probaron fuera de Bruno:** los 49 YAML de la colección se leen bien, los scripts pasan `node --check`, y un `bru` simulado recorrió cuatro casos:

| Caso | Resultado de la simulación |
|---|---|
| Todo limpio (los criterios terminaron) | `02` no encuentra nada, `03` acepta el 404 de la reserva 0, `04` no ve inasistencias del turno fijo (ignora una de otro turno), y la reparación acepta el 409 que dice OPERATIVO. Con un 409 que dice EN_MANTENIMIENTO, el test falla y dice qué hacer |
| Criterio 5 por la mitad: reserva en REACOMODO_PENDIENTE, ms-socios detenido, `.env` con `turno-empezado` | `01` falla con el comando para levantar ms-socios y pide el bloque `base` por `SOCIOS_DETENIDO`; con ms-socios caído no muestra el test del token. `03` no sale con `turno-empezado`. La reparación no sale antes de cancelar. Con `base`, cancela la 12, borra `idCriterio5` y después repara |
| Dos activas (un criterio y la V1) | Cancela la primera, el test pide repetir `02` y `03`, y la reparación no sale hasta cancelar la segunda |
| Una inasistencia de `socio.pleno` en el turno fijo | `04` falla y pide `down -v` |

### Revisión de los avisos (plan 8.4)

El plan 8.4 me asigna "que los avisos (reservas e inscripciones) queden en el log de forma legible". Revisé `AvisoServiceImpl` y los cuatro lugares que avisan al socio: `ReservaService` y `ReevaluadorReserva` (D) y `ReasignacionServiceImpl` (B). Las inscripciones las cambió A en la A.2, ya en `develop`.

- **Cada línea dice a quién, sobre qué y qué pasó:** "Aviso al socio {sub} sobre la reserva {id}: {mensaje}". Son los mismos datos que el JSON de la reserva (`socioId`, `id`, `ultimoAviso.mensaje`), así que una línea del log se cruza con un `GET`. El de A tiene la misma forma: "Aviso al visitante {sub} sobre la inscripción {id} de la noche {id}: {mensaje}".
- **El id nunca sale `null`:** los cuatro llamadores avisan después de guardar, sobre la entidad que devuelve el `save`.
- **No queda en el log un aviso que no se guardó, en el caso normal:** D avisa después del `save`, que hace un `merge` de una copia y compara la versión en ese momento (decisión 0020, punto 4). B avisa después del `flush` desde el MR !63 (`0027-reasignacion-concurrente.md`, punto 2). La ventana que queda (otro commit entre el `merge` y el commit propio) es la que aceptó la 0020; B la describe en sus consecuencias.
- **Cada línea lleva el traceId** del pedido o de la pasada (decisión 0025), comprobado en las corridas.
- **Los textos se leen como frases**, salvo el de advertencias: "Cambiaron las advertencias de tu reserva: [CLIMA_DESFAVORABLE]". Son los códigos del enum, en el orden del enum (`getAdvertencias` devuelve una copia ordenada), con los corchetes de `Set.toString`. **No lo cambié:** son los mismos códigos del campo `advertencias` del JSON, lo verifican 2.2 y 4.2, y un texto amigable por código sería una decisión de producto (sección 17).
- **Los acentos** salen bien: el servicio escribe UTF-8 (4.5). Lo que se ve mal en Windows PowerShell 5.1 es la consola, y los Docs dicen cómo arreglarla.
- **Ningún cambio de código.** El prefijo "sobre la reserva N:" sigue igual, así que el test de la carrera del MR !63 (`ReasignacionPersistenciaTest.lineasDeAviso`) no se afecta.

### Revisión de la zona horaria (plan 8.4, con C)

Plan 2.1: `Instant` en UTC en entidades y JSON, ISO-8601 con `Z`, y hora argentina solo para mostrar.

- **Comparaciones:** todo es `Instant`. El `Clock` es `Clock.offset(Clock.systemUTC(), desfase)` (`ClockConfig`). La única zona que no es UTC está en `SemanaCupo` (`America/Argentina/Cordoba`), y es la que corresponde: la semana de R2 va de lunes a domingo en hora argentina (plan 2.1; dominio, R2). Los parsers de C pasan todo a UTC: Horizons (`HorizonsParser`) y Open-Meteo (`OpenMeteoParser`, que pide `timezone=GMT`).
- **JSON:** sin configuración de Jackson en ningún servicio, Spring Boot escribe los `Instant` en ISO-8601 con `Z`. Lo fija `ReservaControllerTest` (`inicio`, `fin` y `ultimoAviso.fecha`, líneas 117 a 131), y se vio en todas las corridas.
- **Logs:** el patrón por defecto de Spring Boot usa la zona de la JVM. Las imágenes `eclipse-temurin:21-jre` corren en UTC, y todas las líneas de las corridas salen con `Z` (por ejemplo `2026-11-10T00:54:04.773Z`). Fuera de Docker (`./mvnw spring-boot:run` o los tests en Windows) la hora sale en la zona de la máquina, con su desplazamiento (`-03:00`): no es ambigua, pero no es UTC. Forzarla es configuración compartida de logging o de las imágenes: **no la cambié** (sección 17, para C).
- **Hora argentina para mostrar:** ningún aviso ni mensaje de error de D muestra una hora, así que no hay nada que convertir.
- **La hora del log y la del JSON no coinciden en el demo,** porque el desfase solo mueve el `Clock` (4.5). Las dos están en UTC.

**Ningún cambio de código ni de configuración.**

### Lo que no se probó

- **`03-limpieza` con algo para limpiar:** en Bruno corrió el caso limpio; los casos con una reserva activa, ms-socios detenido o el Refractor roto se probaron solo con la simulación (arriba).
- **La línea del criterio 3 en el log:** se perdió con el reinicio siguiente; el resultado está en el `GET` (criterios 3 y 4).
- **El circuit breaker de ms-socios durante el criterio 5:** la explicación de la sección 17 es una lectura de la configuración y del log, sin un test.
- **La colección completa de un tirón:** cada criterio se corrió solo, en el orden de la tabla, con los reinicios a mano.
- **Los mensajes de los tests que solo salen ante un error** (500, 409, 503, 403): están escritos, y solo el 500 apareció en una corrida (criterios 1 y 2).
- **La reevaluación fuera del perfil `demo`** (cron cada hora): la colección depende del cron de cada minuto.

## 14. Configuración

- **Perfil `demo` (plan 8.5), sin parámetros nuevos:** `reevaluacion.cron` `0 * * * * *`, y las tres variables de cada bloque: `DEMO_DESFASERELOJ` (`PT<segundos>S`), `DEMO_HORIZONS_URL` y `DEMO_OPENMETEO_URL`. El de Open-Meteo caído es `http://open-meteo-caido:8080`, un host que no existe en la red de Docker.
- **`docs/pruebas/proceso-b/.env`** (lo escribe cada bloque, no se sube): `DESFASE_SEGUNDOS`, `CONFIGURACION` y, en el criterio 5, `SOCIOS_DETENIDO=si`. Para V7 se copia `DESFASE_SEGUNDOS` a `docs/pruebas/proceso-a/.env`.
- **Entorno `demo` de Bruno:** las variables de la sección 5. El `sub` de `instructor` sale del realm y del `data.sql` de ms-socios (plan 2.8).
- **Comandos:** reinicio de ms-observaciones con `docker compose -f docker-compose.yml -f docker-compose.demo.yml up -d --no-deps --force-recreate ms-observaciones`; `stop` y `start` de ms-socios; `logs` para las líneas. El demo se levanta con `--build` después de compilar (tabla 4.3).
- **Herramienta:** Bruno 4.3.0, colección en YAML (OpenCollection). Los bloques están para PowerShell y Git Bash.

## 15. Integración con el resto

- **Usa, sin cambiarlos:** los usuarios del realm y el `data.sql` de ms-socios (A); los equipos, los daños, la reparación y el aviso de eventos de ms-equipamiento, la reasignación y el cierre (B); los fixtures de WireMock y el evaluador (C).
- **Usa los contratos de A.4, A.5 y A.6 tal como están.** La línea de V7 usa solo `ReservaConsultas` (mía) y la firma de `CierreService.cerrarAutomaticamente` (B), sin cambiarla.
- **Comprueba la integración real de punta a punta:** la reevaluación contra ms-equipamiento y WireMock, la reasignación contra ms-socios caído, y el evento de ms-equipamiento con su reintento (criterio 5).
- **Con `develop` (10/11):** desde la base de esta rama entraron la A.2 (inscripciones), la colección del proceso C y el MR !63 de B. Ningún archivo lo tocan las dos ramas. Se trajo con merge, sin conflictos, y ms-observaciones dio 1259 tests, 0 fallos, 0 errores (1108 antes del merge). Después entró solo la 0026 aceptada (un documento de A, sin código), así que no hizo falta volver a correr los tests. La A.3 de A (`feature/a-noches-charla-r19-r20`) toca el comentario de `ejecutar()` en `ReevaluacionService`: también combina sin conflicto con `cerrarAutomaticamente`, porque los cambios están en líneas distintas.
- **Revisiones del plan 8.4:** avisos (mía) y zona horaria (con C), en la sección 13. Lo que necesitaría cambiar configuración compartida queda para C (sección 17).
- **No me corresponde:** el tiempo de espera del evento y el circuit breaker (B), el 500 del Gateway (C), la configuración de logging (C) y el README general (D.4).

## 16. Relación con el enunciado

- **Reevaluación horaria (proceso B):** los criterios 1 a 5 de la etapa 8 del plan, de punta a punta por el Gateway, con el reloj del servidor movido para no esperar días.
- **Tolerancia a fallas:** Open-Meteo caído no cancela (criterio 4), y ms-socios caído deja la reserva pendiente en lugar de reasignarla sin verificar (criterio 5). Los dos son casos del dominio §8.
- **Criterio V7 del cuestionario:** una sesión que nadie cerró se cierra sola, sin horas ni inasistencias, con una línea en el log que lo muestra.
- **Trazabilidad:** la misma pasada de la reevaluación tiene el mismo traceId en dos servicios (decisión 0025).
- **Pruebas repetibles para la defensa:** cada criterio se muestra solo, con pasos escritos en los Docs de cada pedido, y la limpieza deja todo como al principio.

## 17. Limitaciones y pendientes

- **El Gateway responde 500 cuando ms-observaciones todavía no atiende** (por ejemplo, durante el reinicio), con su cuerpo de error por defecto (`timestamp`, `path`, `status`, `error`, `requestId`), sin el ProblemDetail de A.4. Un servicio de destino no disponible tendría que ser 503 `SERVICIO_NO_DISPONIBLE`. **Es del Gateway (C):** se lo aviso para que lo evalúe. En la colección, los pedidos que van después de un reinicio dicen que hay que esperar el `(healthy)`, y sus tests explican el 500 si aparece.
  - **Resuelto en el [documento 21](21-readme-entrega.md)** (`docs/d-readme-entrega`), para el Gateway: C lo corrigió en el MR !99 (`7b59279`, `FallaDestinoGlobalFilter`). Si no puede conectar con el servicio de destino, el Gateway responde 503 `SERVICIO_NO_DISPONIBLE` con ProblemDetail. Está probado con test (`GatewayIntegrationTest.destinoCaidoRespondeProblemDetail503`, con una ruta que apunta a un puerto cerrado), y no se volvió a ver en el stack. Vale también para las menciones de las secciones 8, 11 y 13 (líneas 238, 276, 336 y 474) y de la sección 15 (línea 492). **Sigue pendiente la colección:** las pistas de los tests y los Docs de los pedidos que van después de un reinicio todavía dicen 500. Las cambio en el MR `test/d-proceso-b-503`, después de correr la colección y ver el 503 tras un reinicio de ms-observaciones. Esa corrida es también la prueba en el stack que falta.
  - **La prueba en el stack la hizo C el 20/11/2026** y la pasó en su revisión del MR !104 ([documento 21](21-readme-entrega.md), sección 13): con el demo levantado y ms-observaciones detenido, `GET /api/reservas` por el Gateway, con token de socio, respondió 503 `SERVICIO_NO_DISPONIBLE` con ProblemDetail. La colección sigue pendiente por otra razón: prueba el reinicio de ms-observaciones (el servicio arrancando), no el servicio detenido, y sus tests dicen 500.
  - **Resuelto en el [documento 22](22-proceso-b-503.md)** (`test/d-proceso-b-503`), para la colección: las pistas de los tests y los Docs de los pedidos que van después de un reinicio dicen ahora 503 `SERVICIO_NO_DISPONIBLE`, con el `detail` "El servicio de destino no está disponible". En los `POST /api/reservas`, la pista distingue por el `detail` si el 503 es del Gateway, de ms-socios o de ms-equipamiento. Antes de cambiarlas se vio el 503 en el stack, el 21/11/2026, con ms-observaciones arrancando (1.1 y 1.2) y con ms-socios arrancando (5.5). **En 5.4 apareció otro caso:** en un reinicio en que el contenedor de ms-observaciones volvió con otra IP (ms-socios detenido), el Gateway respondió 500 sin `codigo` durante unos minutos, con `NoRouteToHostException`, que `FallaDestinoGlobalFilter` no reconoce. 5.4 tiene una pista para ese 500, y el aviso a C está en el documento 22, sección 17. Vale también para la tabla de la sección 11 (línea 276).
  - **Resuelto en el !107 de C (`fix/c-gateway-sin-ruta-al-destino`, `d19addd`):** ahora ese caso responde 503; probado con test, no visto en el stack. Detalle en el [documento 22](22-proceso-b-503.md), sección 17.
- **Observación para B (tarea B.2, servicios caídos): el evento de un equipo no operativo no se entrega mientras ms-socios esté detenido** (criterio 5, sección 13). No cambia el resultado de la reasignación ni del criterio, y no toqué código de B. Lo que encontré:
  - **El tiempo de espera de 3 s frente a los reintentos.** ms-equipamiento espera 3 s la respuesta de `POST /internal/eventos/equipos-no-operativos` (`ClienteObservacionesConfig.TIMEOUT`). La reasignación responde recién después de procesar (`EventoEquipoController`), y con ms-socios caído el `SociosClient` reintenta 4 veces, con esperas de 0,5, 1 y 2 s (`clientes.yml`): solo las esperas ya suman 3,5 s. En el demo, el primer WARN salió a las 02:35:09, unos 9 s después del comienzo de la tanda de las 02:35:00, y ms-equipamiento ya había cortado a las 02:35:03.
  - **El circuit breaker no lo corta, por cómo caen los tiempos.** Se abre: B lo configuró con una ventana de 10 llamadas, que también es el mínimo, y lo prueba `ClientesHttpConfigTest` (decisión 0006). Pero queda abierto 30 s (`wait-duration-in-open-state`) y después pasa a semiabierto, y las llamadas llegan en tandas en el segundo 0 de cada minuto: la pasada de la reevaluación y el reenvío del evento. Cada tanda encuentra el circuito semiabierto, sus llamadas pasan a ms-socios, fallan después de los reintentos y lo vuelven a abrir, que vence antes de la tanda siguiente. Es mi lectura de la configuración y del log; no lo comprobé con un test.
  - **El mismo evento se reprocesa cada minuto,** y en cada reproceso se repiten las consultas a ms-equipamiento y a ms-socios, con sus reintentos.
  - **El reproceso es idempotente** (revisé `ReasignacionServiceImpl`, `EventoEquipoController` y `NochePublicaServiceImpl.quitarEquipo`):
    - con ms-socios caído, `decidir` atrapa la falla y devuelve `DEJAR_PENDIENTE`;
    - `aplicar` relee la reserva, no la vuelve a pasar a reacomodo (ya está), no avisa (decisión 0018, punto 8) y la guarda sin cambios;
    - `quitarEquipo` no hace nada si el equipo no está en una noche programada;
    - cuando la reserva ya no es una futura activa del equipo (se canceló, o la reasignó la reevaluación), `futurasActivasDeEquipo` no la devuelve: el reproceso no hace nada y responde enseguida, que es lo que pasó en el intento 8;
    - si un reproceso y la pasada coinciden en el mismo minuto y los dos deciden reasignar, la relectura de `aplicar` (`sigueIgual`) y el `@Version` de la reserva (decisión 0020) dejan que gane uno solo. Desde el MR !63 de B (`0027-reasignacion-concurrente.md`, en `develop`), si pierde el evento y la otra corrida ya resolvió la reserva, responde 202 en lugar de un error, y el aviso se registra después del `flush`.
  - **Lo que no está cubierto:** el reproceso no guarda el `eventoId` (decisión 0018, punto 10), así que no distingue un reenvío de un evento nuevo. Con la idempotencia de arriba no hace falta para el resultado, pero sí explica que el trabajo se repita.
  - **Posibles ajustes para que B evalúe:** que el tiempo de espera del aviso sea mayor que el peor caso de la reasignación; o que el endpoint responda 202 antes de consultar a los demás servicios (procesar en segundo plano, con la reevaluación como red de seguridad); o que la espera del circuito abierto sea mayor que el intervalo entre tandas. Cualquiera de los tres cambia el contrato de tiempos de A.3 o la configuración de B: lo decide B.
- **`03-limpieza` con algo para limpiar** se probó solo con la simulación; en Bruno corrió el caso limpio (sección 13).
- **Para C (zona horaria; avisado en el grupo el 10/11): fuera de Docker, la hora del log no sale en UTC.** Sale en la zona de la máquina, con su desplazamiento. En el demo y en el stack normal sale en UTC, porque las imágenes corren en UTC. Si el equipo quiere UTC en todos los casos, hace falta configuración compartida de logging o una variable `TZ` en las imágenes. No lo cambié: lo decide C.
- **Para C, menor:** el dominio muestra la URL de Open-Meteo con `timezone=UTC`, y `OpenMeteoHttp` pide `timezone=GMT`. Las dos zonas tienen desplazamiento cero y el parser trata las horas como UTC, así que el resultado es el mismo. Lo anoto solo porque el texto no coincide.
- **El aviso de advertencias muestra los códigos del enum** ("Cambiaron las advertencias de tu reserva: [CLIMA_DESFAVORABLE]"). Es legible para quien conoce los códigos, que son los del JSON. Un texto por código ("pronóstico desfavorable") sería una decisión de producto, que tendría que tomar el equipo. Si se decide, el cambio es mío (`ReevaluadorReserva.mensajeDeAdvertencias`) y cambia los tests de 2.2 y 4.2. El prefijo "sobre la reserva N:" que usa el test de B no cambia.
  - **Resuelto en el [documento 18](18-textos-y-seguridad.md)** (`fix/d-textos-y-seguridad`): cada advertencia sale como una frase ("Cambiaron las advertencias de tu reserva: pronóstico desfavorable que todavía puede cambiar"), y el campo `advertencias` del JSON sigue con los códigos. Los pedidos 2.2 y 4.2 de esta colección se ajustaron al texto nuevo, sin correrlos. El prefijo "sobre la reserva N:" no cambió. Lo hice como mejora mía, como la anotó el [documento 16](16-pendientes-documentacion.md) en su sección 17.
- **Sugerencia de B para D (consecuencias de `0027-reasignacion-concurrente.md`):** cuando `procesarEquipoNoOperativo` falla de verdad, el WARN de `ReevaluacionService.revisarEquipos` dice "sus reservas quedan como estaban", pero las que se procesaron antes de la falla quedaron guardadas. Es un texto de mi código; los tests solo miran el comienzo ("No se pudo revisar el equipo N"). No iba en esta tarea. **Resuelto en el [documento 12](12-reservas-properties-validacion.md)** (`fix/d-reservas-properties-validacion`): las dos fallas tienen WARN distintos, y el de la reasignación dice "No se pudieron procesar todas las reservas del equipo N". En el mismo fix, `ReservasProperties` y `ReevaluacionProperties` se validan al arrancar.
- **Numeración de las decisiones:** la 0027 es la de B (`0027-reasignacion-concurrente.md`, MR !63). La de A, que en su rama también tenía el número 0027, se renumeró a `0028-noches-r19-r20.md` antes de mergearse. Esta tarea no agrega ninguna decisión.
- **README general desactualizado** hasta la tarea D.4: la colección del proceso B figura como "Pendiente" y el índice de documentos no tiene el 10.
