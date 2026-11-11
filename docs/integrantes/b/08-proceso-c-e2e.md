# 08 · Colección E2E del proceso C (Hito 2, V5 y V6)
Autora: Milagros Cerutti (B) · MR: pendiente · Estado: colección corrida completa contra el perfil `demo` el 09 y 10/11/2026 (de `00-preparacion` a `05-limpieza`, y `02-manual`): todos los tests en verde · Rama: `test/b-proceso-c-e2e` · Decisiones que usa: `0003-equipamiento.md`, `0012-aplicacion-de-r4.md`, `0015-cierre-sesion.md`, `0016-ventana-y-limite-de-r4.md`, `0018-reasignacion.md`, `0019-noche-consultas-y-quitar-equipo-acotado.md`, `0020-reserva-version.md` y `0024-noches-crear.md` · Modelo: `docs/pruebas/proceso-a/` (D)

## 1. Objetivo funcional

El proceso C ya está probado dentro de cada servicio, con tests. Lo que falta es verlo funcionar **de punta a punta**: por el Gateway, con tokens reales de Keycloak y con los cuatro servicios hablándose de verdad. Es la etapa 7 del plan 8.2 (Hito 2), y además los criterios V5 y V6 que el equipo comprometió en el cuestionario de la cátedra.

La colección `docs/pruebas/proceso-c/` (Bruno 4.3, el mismo formato que `docs/pruebas/proceso-a/`) muestra siete recorridos:

1. **Cierre normal:** el socio cierra su sesión, y las horas de uso se suman al equipo.
2. **Inasistencia:** el instructor cierra diciendo que el socio no vino, y la falta queda registrada en ms-socios.
3. **V5, daño directo:** el instructor reporta un daño en el Dobson A sin cerrar ninguna sesión. El equipo queda fuera de servicio, y las reservas futuras pasan a otro equipo equivalente con un aviso.
4. **V5, sin equivalente, con un daño en un cierre:** con el Dobson A roto, el socio cierra una sesión en el Dobson B reportando un daño. El Dobson B queda fuera de servicio, y su reserva futura se cancela sin penalidad porque no queda ningún equivalente.
5. **Equivalente ocupado por una noche:** el Dobson B está comprometido en una noche pública, así que la reasignación no lo usa.
6. **ms-observaciones detenido (manual):** el aviso del daño queda pendiente en ms-equipamiento y se entrega cuando el servicio vuelve.
7. **V6, tres faltas:** un socio que no se presenta a tres turnos queda suspendido 30 días y ya no puede reservar.

Cada pedido controla el código HTTP y, si es un error, el `codigo` del ProblemDetail.

## 2. Relación con el dominio

| Recorrido | Dominio v4 | Plan |
|---|---|---|
| 1. Cierre normal | Proceso C, pasos 1 y 2; R15 (ventana del cierre); R6 (horas) | A.5 (cierre), A.3 (horas), C.3 y C.9 (ventana inclusiva) |
| 2. Inasistencia | Proceso C, pasos 1 y 3; R15 (solo el instructor dice que no vino); R4 | A.5, A.3 (inasistencias), C.3 |
| 3. V5, daño directo | Proceso C, pasos 4, 5 y 6; R7; R16; R17 | A.3 (daños de instructor y evento), C.4 (ejemplos con los datos de 2.8), C.8 |
| 4. V5, sin equivalente, daño en un cierre | Proceso C, pasos 1, 2, 4, 5 y 6 (cancelación EQUIPO_NO_DISPONIBLE); R7; R16 | A.5 (cierre con `danio`), A.3 (daño de un cierre), C.3, C.4; **8.2, etapa 7**: "daño en un cierre → reserva futura reasignada y avisada" |
| 5. Noche ocupa el equivalente | Proceso C, paso 6; R17 ("libre de reservas y de noches programadas"); R18 (crear la noche); R20 (`quitarEquipo`) | C.4, A.5 (noches), decisiones 0019 y 0024 |
| 6. ms-observaciones detenido | Proceso C, paso 5; §8 (el aviso se reintenta hasta un 2xx) | 8.2 etapa 7, 8.4 ("probar con cada servicio interno detenido", B) |
| 7. V6 | R4 (3 inasistencias en 90 días → 30 días); R1 (suspendido no reserva); R15 | A.7 (`ventana-dias`, `limite`, `dias`), decisiones 0012 y 0016 |

**V5 y la etapa 7 del plan 8.2.** V5, como lo escribimos en el cuestionario, tiene dos partes: el daño directo del instructor (`POST /api/equipos/3/danios`) con su reasignación (recorrido 3), y el caso sin equivalente (recorrido 4). La etapa 7 pide además que el daño llegue **desde un cierre**. Por eso el recorrido 4 rompe el Dobson B con un cierre con daño, y no con un daño directo: cubre la segunda parte de V5 y la etapa 7 a la vez. Los dos caminos terminan en el mismo evento (`DanioService.registrar`) y en la misma reasignación; cambia solo quién informa el daño:

- el instructor, por la API pública (`/api/equipos/{id}/danios`);
- el cierre, por `/internal/equipos/{id}/danios`, con token de servicio.

La reasignación con equivalente ya la muestra el recorrido 3, así que en el 4 basta con el caso sin equivalente.

## 3. Responsabilidad arquitectónica

- **Por qué es de B:** el plan (sección 3) hace a B líder del Hito 2 (proceso C), y la sección 8.4 le asigna "probar con cada servicio interno detenido" (recorrido 6). B es dueña de los dos lados del aviso (ms-equipamiento y la reasignación) y del cierre.
- **Dónde:** solo `docs/pruebas/proceso-c/` (nueva) y este documento. **No se toca código** de ningún servicio, ni el README.
- **Qué consume, sin modificarlo:**
  - de A: `GET /api/socios/{id}/inasistencias` y `/suspensiones` (ms-socios), y `POST /api/noches` y `/api/noches/{id}/charla` (noches, MR !58);
  - de D: `POST /api/reservas`, `GET /api/reservas/{id}`, la cancelación, el reloj desplazado y el cron rápido del perfil `demo`;
  - de C: el Gateway y los escenarios de WireMock;
  - de B: los daños, la reparación, `GET /api/equipos/{id}`, el cierre, la reasignación y el evento.
- **Lo que no le corresponde:**
  - R4 y la suspensión (de A): V6 los usa tal cual, y A tiene que revisar ese recorrido (va a quedar en la sección 17);
  - R20 completa (A.3, de A): hasta entonces, romper un equipo que está en una noche PROGRAMADA daba 5xx, y la colección lo evitaba (sección 4.7). **Actualizado en el documento 09:** con la A.3 en `develop`, la colección prueba R20 (recorrido 8 y el final del recorrido 4);
  - el README (de D): lo que hay que agregar (la sección del proceso C y la fila de la tabla de colecciones) va a quedar anotado en la sección 17, para que lo haga D.

## 4. Decisiones de diseño

### 4.1 Lo que verifiqué en el código de develop

| Qué | Qué hace hoy | Consecuencia para la colección |
|---|---|---|
| `NochePublicaServiceImpl.quitarEquipo` | Lanza `UnsupportedOperationException` **solo** si el equipo está en una noche PROGRAMADA que no terminó (`fin > ahora`). Si no, no hace nada | Romper el Dobson A (3) con una noche que tiene el Dobson B (4) responde 202. El 5xx aparecería solo si se rompe el 4 mientras la noche siga PROGRAMADA. **Desde la A.3 (MR !66)** aplica R20 y responde 202 (documento 09) |
| `POST /api/noches/{id}/charla` | INSTRUCTOR. 409 `TRANSICION_INVALIDA` si no está PROGRAMADA; 422 `R18_NOCHE_INICIADA` si `ahora >= inicio`; si no, 200 con la noche en CHARLA | La noche pasa a CHARLA **antes** de adelantar el reloj y antes de romper el 4. Una noche en CHARLA ya no compromete equipos (R17) ni dispara el 5xx de `quitarEquipo`. **Desde el documento 09** la colección ya no lo usa: la noche pasa sola a CHARLA por R20 en el recorrido 4 |
| Noche en CHARLA y R18 | `instructorComprometido` cuenta PROGRAMADA y CHARLA | Repetir la colección **en la misma hora** da 409 `SOLAPAMIENTO` al crear la noche (mismo instructor, misma franja) |
| `POST /api/noches` | INSTRUCTOR; `inicio >= ahora + 48 h`; equipos OPERATIVOS y libres; cuerpo `{ inicio, fin, equipos: [{ equipoId, instructorSub, instructorNombre }] }` | La reserva del recorrido 5 va a 4 días |
| Recorrido 5 con los datos de 2.8 | Candidatos `TELESCOPIO` aptos para cielo profundo y OPERATIVOS, por id: 1 (AMBAS, pide AVANZADA) y 4. El 1 está libre, pero socio.pleno tiene BASICA; el 4 está en la noche. El 2 es PLANETARIA y el 5 es CAMARA | **CANCELADA con `EQUIPO_NO_DISPONIBLE`.** Contrasta con el recorrido 3, donde una reserva igual va al 4 porque no hay noche |
| Recorrido 4 con los datos de 2.8 | Con el 3 y el 4 rotos, el único candidato es el 1, que pide AVANZADA | **CANCELADA con `EQUIPO_NO_DISPONIBLE`** |
| Cierre con daño (`CierreSesionService`) | Manda las horas y después el daño a `/internal`, con token de servicio, y recién después guarda la reserva FINALIZADA. ms-equipamiento crea el evento si el equipo estaba OPERATIVO | El recorrido 4 genera el mismo evento que un daño directo |
| Entrega del evento | Solo `ReintentoEventosTarea`, cada minuto (`eventos.reintento.cron`). No hay intento inmediato | Después de un daño, la reasignación tarda hasta un minuto |
| Reevaluación en el demo | Cada minuto, `revisarEquipos` llama a `procesarEquipoNoOperativo` para los equipos no operativos con reservas futuras | La reasignación puede llegar por el evento **o** por la reevaluación, lo que pase primero. El resultado es el mismo. La prueba de que el evento se entregó está en el log de ms-equipamiento (recorrido 6) |
| Reparación | `POST /api/equipos/{id}/reparacion`, INSTRUCTOR, solo desde FUERA_DE_SERVICIO; si no, 409 `TRANSICION_INVALIDA`. Nunca genera evento | En la limpieza, 409 significa "ya estaba operativo", como el 404 de proceso-a |
| Daño sobre un equipo ya roto | Se registra, pero no genera evento (C.8) | `00-preparacion` exige los equipos 1 a 4 OPERATIVOS: si no, la corrida anterior no se limpió |
| Suspensión de R4 (ms-socios) | Ver 4.2 | V6 da 422 R1 en el momento, con el reloj de ms-observaciones adelantado. Pero no funciona con el desfase fijo de proceso-a |
| Evaluación en el demo | R8 corre primero. Para un objeto de catálogo (M42) se calcula en el servicio, sin Horizons. Fuera del 20/10 08:30–09:30 UTC, Horizons y Open-Meteo devuelven muestras de otra fecha: CIELO_SIN_VERIFICAR y CLIMA_FUERA_DE_ALCANCE | Toda reserva de la colección queda **CONDICIONAL**, con cualquier escenario de WireMock. El cierre la acepta (decisión 0015), y la reasignación la devuelve CONDICIONAL. M42 tiene que estar alto en el turno, o R8 lo rechaza al crear y la reevaluación lo cancela (NO_VIABLE). Ver 4.3 |
| Visibilidad | `GET /api/reservas/{id}`: SOCIO la propia, INSTRUCTOR y COMISION todas. `GET /api/equipos/{id}`: SOCIO, INSTRUCTOR y COMISION. Inasistencias y suspensiones: INSTRUCTOR, COMISION o el propio socio | El instructor verifica las reservas reasignadas sin cambiar de token. La consulta de COMISION va aparte, como pide el recorrido |
| R2 | Cuenta CONFIRMADA, CONDICIONAL y REACOMODO_PENDIENTE; no las FINALIZADAS ni las CANCELADAS | socio.pleno (cupo 2) nunca tiene más de dos reservas activas a la vez (4.3) |

### 4.2 La suspensión de V6 con el reloj adelantado

ms-socios usa su **reloj real**; ms-observaciones, el desplazado. La inasistencia llega con `fecha` = inicio del turno (R4), que para ms-socios está en el futuro.

- **Cómo se crea** (`Suspension.porInasistencias`, decisión 0012, punto 3): `desde = min(fecha, ahora)` y `hasta = fecha + 30 días`. Como la `fecha` es futura, **`desde` es el `ahora` real de ms-socios**, el del registro, y no la fecha del turno.
- **Cómo se controla** (`Suspension.estaVigente`, decisión 0012, punto 5): vigente si `desde <= ahora < hasta`.
- **R1:** `ElegibilidadService.consultar` llama a `VigenciaSuspensiones.suspendidoHasta(sub, clock.instant())`, con el reloj real, y `ReservaService.controlarSocio` rechaza con 422 `R1_SOCIO_NO_HABILITADO` si `suspendidoHasta` no es `null`.
- **Resultado:** la suspensión está vigente desde el instante en que se registra el tercer cierre, y la reserva nueva de ese socio da 422 R1. No hace falta otra alternativa.
- **El caso que sí falla es el desfase fijo de proceso-a** (reloj en el 18/10/2026). Ahí la `fecha` queda en el pasado para ms-socios, `desde = fecha` y `hasta = fecha + 30 días`, y la suspensión vence 30 días después del turno, medidos con el reloj real. Hoy (09/11) ya estaría cerca de vencer, y en diciembre V6 daría 201 en lugar de 422. Por eso el proceso C usa un desfase no negativo (4.3).
- **Diferencia con la decisión 0012, punto 3, que dice "en un cierre, coincide con ella":** con el reloj de ms-observaciones adelantado, `desde` no coincide con la fecha del turno, sino que es el momento del registro. La colección verifica `vigente: true` y `hasta = fecha del tercer turno + 30 días`, no el `desde`.

### 4.3 El reloj y los turnos

**Desfase base `PT25H` y un solo salto hacia adelante.**

| Alternativa | Por qué no |
|---|---|
| El desfase fijo de proceso-a | V6 deja de funcionar con el paso del tiempo (4.2). Y el proceso C no necesita la fecha fija de WireMock, porque ninguna reserva tiene que quedar CONFIRMADA |
| Esperar a que llegue el turno | R13 exige 2 h de anticipación como mínimo |
| **Elegida:** `DEMO_DESFASERELOJ=PT90000S` (25 h) al levantar el demo, y un salto antes de los cierres | — |

- **El desfase se fija explícito,** aunque `PT25H` sea el valor por defecto. Si en la terminal quedó el `DEMO_DESFASERELOJ` negativo de proceso-a, el `up` lo usaría.
- **El bloque de comandos está en la documentación de la colección** (`opencollection.yml`): levanta el demo y escribe `docs/pruebas/proceso-c/.env` con `DESFASE_SEGUNDOS`, igual que el bloque del README para proceso-a.
- **Salto (a mano):** se recrea solo ms-observaciones con un desfase calculado para que su reloj quede en el **día +2 a las 07:30 UTC**, 30 minutos después del inicio del tercer turno de V6. El último pedido de `04-cierre/01-reservas` muestra ese instante en el nombre de un test. El bloque del salto lo usa, actualiza el `.env` y corre:
  ```bash
  docker compose -f docker-compose.yml -f docker-compose.demo.yml up -d --no-deps ms-observaciones
  ```
  Con un `DEMO_DESFASERELOJ` distinto, compose recrea solo ese contenedor, y la base se conserva. **Bruno relee el `.env` solo** cuando cambia (comprobado en la corrida: el test del reloj del primer pedido después del salto pasó sin reabrir la colección), así que las variables de ejecución, con los ids de las reservas, se conservan.
- **Controles:** el primer pedido que crea una reserva exige `DESFASE_SEGUNDOS >= 0` y compara `creadaEn` con el "ahora" calculado, como proceso-a. El primer pedido después del salto vuelve a comparar `creadaEn`.

**Turnos.** Todos de 1 h, en punto, a minuto exacto y dentro de los 30 días de R13. Los días son del reloj del servidor: "día +N" es el inicio del día UTC de "ahora", más N días.

| Para qué | Objeto y equipo | Por qué |
|---|---|---|
| Cierres de los recorridos 1, 2 y 7 | Marte con el Refractor (2) | El Refractor no participa de ninguna reasignación (es PLANETARIA). Marte es de Horizons: queda CONDICIONAL a cualquier hora |
| Reasignación (3, 5 y 6) y el cierre con daño del 4 | M42 con los Dobson, el objeto del ejemplo de C.4 | Es de catálogo y cielo profundo, así que los candidatos son el 1 y el 4, como en C.4 |

- **La hora de M42 se calcula.** El script de la colección calcula su elevación desde el club (tiempo sidéreo de Greenwich, fórmula estándar) y elige la hora del día con la elevación mínima más alta en el turno. Exige 30° o más, lejos de los 25° de R8. Una hora fija no sirve: el tránsito se adelanta 4 minutos por día, y en diciembre las 06:00 UTC ya quedan debajo de 25°. Probado con Node para cinco fechas de octubre de 2026 a marzo de 2027: nunca menos de 39°.

| Reserva | Socio | Equipo | Cuándo |
|---|---|---|---|
| Recorrido 3 | socio.pleno | Dobson A | día +3, hora de M42 (`t`) |
| Recorrido 3 | socio.investigador | Dobson A | día +3, `t + 1 h` |
| Recorrido 5 | socio.pleno | Dobson A | día +4 (≥ 48 h, por la noche), hora de M42; la noche va de 1 h antes a 2 h después, con el Dobson B |
| Recorrido 1 | socio.pleno | Refractor | día +2, 03:00 UTC |
| Recorrido 2 | socio.inicial | Refractor | día +2, 04:00 UTC |
| Recorrido 7 (tres) | socio.investigador | Refractor | día +2, 05:00, 06:00 y 07:00 UTC |
| Recorrido 4, la que se cierra con daño | socio.pleno | Dobson B | día +2, la mejor hora de M42 entre las 00:00 y las 07:00 UTC, salvo las 03:00 (empieza antes del salto). Se saltea la hora del recorrido 1: R17 es por equipo y lo permitiría, pero socio.pleno no tendría dos sesiones a la vez |
| Recorrido 4, la futura | socio.pleno | Dobson B | después del salto: día +3 del reloj nuevo, hora de M42 |
| Recorrido 6 | socio.pleno | Dobson A | día +5 del reloj de ese momento, hora de M42 |

- El salto deja el reloj en el día +2 a las 07:30. Las reservas del día +2 ya empezaron, y la primera terminó hace 3,5 h: todas están dentro de la ventana de R15 (`inicio <= ahora <= fin + 24 h`).
- **R2 de socio.pleno (cupo 2):** antes del salto tiene activas solo las dos del día +2, porque las de los recorridos 3 y 5 ya se cancelaron. La futura del recorrido 4 se crea después de cerrar la del recorrido 1: activas, la que se cierra con daño y la futura. socio.investigador llega como máximo a tres (cupo 4) y socio.inicial a una (cupo 1).

### 4.4 Usuarios y Auth por carpeta

Igual que proceso-a: OAuth 2.0 con PKCE contra `club-web`, con `prompt=login` y `login_hint` por carpeta, un `tokenConfig.id` por usuario y un ping al principio de cada carpeta que compara el `sub`.

| Dónde | Usuario | Para qué |
|---|---|---|
| Colección (`instructor`) | `instructor` | Daños, reparación, noches, cierres con `asistio: false` y la verificación de las reservas reasignadas. Es el que más pedidos hace |
| Subcarpetas `pleno` | `socio.pleno` (BASICA, cupo 2) | Crear sus reservas, el cierre normal, el cierre con daño y cancelar las suyas |
| Subcarpetas `investigador` | `socio.investigador` (AVANZADA, cupo 4) | Reserva del recorrido 3, las tres de V6, el 422 R1 y cancelar la suya |
| Subcarpeta `inicial` | `socio.inicial` (cupo 1) | La reserva del recorrido 2. No es de socio.pleno: las inasistencias no se borran, y pleno crea casi todas las reservas, así que con tres corridas quedaría suspendido y fallaría toda la colección |
| Subcarpeta `comision` | `comision` | Inasistencias y suspensiones |

### 4.5 Esperar la reasignación

El pedido que verifica una reasignación espera 90 s en su `before-request` (`bru.sleep`). Alcanza para el próximo minuto del evento o de la reevaluación, más las consultas a ms-equipamiento y ms-socios.

- **Alternativa:** reintentar con `bru.setNextRequest` hasta que cambie. Es más rápido, pero es más difícil de leer y de explicar.
- **Consecuencia:** tres esperas. Los tokens duran 5 minutos; si uno vence, Bruno abre el login al llegar a esa carpeta (proceso-a, "Tokens").

### 4.6 Recorridos

Escenario de WireMock: **los de por defecto** (`despejado` y `despejado`). Da lo mismo cuál: ningún turno cae el 20/10 entre las 08:30 y las 09:30 UTC, así que todos quedan CONDICIONALES con cualquier escenario (4.1).

| # | Carpeta | Usuarios | Reloj | Qué verifica |
|---|---|---|---|---|
| 3 | `01-reasignacion/01-v5-danio-directo` | pleno e investigador crean; instructor rompe, verifica y repara | Base | Daño en el 3: 201, `FUERA_DE_SERVICIO`. La reserva de pleno pasa al equipo 4, CONDICIONAL, con el aviso "Tu reserva se reasignó al equipo Dobson 200 mm B". La de investigador pasa al 1. Después repara el 3: 200, `OPERATIVO` |
| 5 | `01-reasignacion/02-noche-ocupa-equivalente` | pleno crea; instructor crea la noche, rompe y verifica | Base | Noche: 201, PROGRAMADA, con el 4. Daño en el 3: 201. La reserva queda CANCELADA con `EQUIPO_NO_DISPONIBLE` y el aviso. El 4 sigue OPERATIVO: no se usó por la noche, no por estar roto. **El 3 queda roto a propósito,** para el recorrido 4 |
| — | `03-limpieza-fase-a` | pleno, investigador | Base | pleno cancela la del recorrido 3 (que quedó en el 4) e investigador la suya (que quedó en el 1) |
| 8 | `01-reasignacion/03-r20-noche` (documento 09) | instructor | Base | Noche del día +6 con el principal y el refractor: 201, cupo 4. Daño en el refractor: la noche sigue PROGRAMADA, solo con el principal, cupo 2. Daño en el principal: CHARLA, cupo 2, el principal registrado. Reparados los dos, la noche no cambia |
| 1, 2, 4, 7 | `04-cierre/01-reservas` | pleno, inicial, investigador | Base | Las seis reservas del día +2: 201, CONDICIONALES. El último test muestra el instante para el salto |
| — | **Salto del reloj, a mano** | — | Base → nuevo | — |
| 1 | `04-cierre/02-pleno` | pleno | Nuevo | `horasUso` del 2 antes; cierre `{ asistio: true, horasUso: 1.0 }`: 200 FINALIZADA; `horasUso` del 2 sube 1,0 |
| 4 | `04-cierre/02-pleno` | pleno | Nuevo | Crea la reserva futura en el 4 (201). Cierra la del 4 con `{ asistio: true, horasUso: 1.0, danio: {...} }`: 200 FINALIZADA. El 4 queda `FUERA_DE_SERVICIO` |
| 4 | `04-cierre/03-instructor` | instructor | Nuevo | Después de esperar: la futura del 4 queda CANCELADA con `EQUIPO_NO_DISPONIBLE` y el aviso |
| 2 | `04-cierre/03-instructor` | instructor | Nuevo | Cierra la de inicial con `asistio: false`: 200 FINALIZADA, `asistio` false, `horasUso` null |
| 7 | `04-cierre/03-instructor` | instructor | Nuevo | Las tres de investigador con `asistio: false`: 200 cada una |
| 2, 7 | `04-cierre/04-comision` | comision | Nuevo | Inasistencias de inicial: la del cierre, motivo `NO_ASISTIO`, `fecha` = inicio del turno. Inasistencias de investigador: tres, la tercera con `inasistenciasEnVentana` 3 y `suspensionId`. Suspensiones de investigador: esa, con `vigente: true` y `hasta` = inicio del tercer turno + 30 días |
| 7 | `04-cierre/05-investigador` | investigador | Nuevo | Reserva nueva (Marte con el Refractor, día +3): 422 `R1_SOCIO_NO_HABILITADO` |
| — | `05-limpieza` | instructor | Nuevo | Repara el 3 y el 4 (200, o 409 si ya estaba operativo) |
| 6 | `02-manual` | pleno, instructor | El que esté | Ver 4.9 |

### 4.7 Orden de ejecución

En Bruno 4.3, el Runner de una carpeta (clic derecho → Run) abre un diálogo con dos botones: **Run**, que corre solo los pedidos sueltos de la carpeta, y **Recursive Run**, que también corre los de sus subcarpetas. **Se usa siempre Run.** Con Recursive Run se correrían seguidas carpetas de usuarios distintos sin cambiar el token, y entrarían los pedidos de `02-manual` fuera de orden. Por eso la lista va carpeta por carpeta:

1. `00-preparacion`: ping del instructor, los equipos 1 a 4 OPERATIVOS y un pedido sin token (401).
2. `01-reasignacion/01-v5-danio-directo/01-pleno`, `02-investigador`, y después la carpeta `01-v5-danio-directo` (sus pedidos sueltos).
3. `01-reasignacion/02-noche-ocupa-equivalente/01-pleno`, y después la carpeta `02-noche-ocupa-equivalente`.
4. `03-limpieza-fase-a`, `03-limpieza-fase-a/01-pleno` y `03-limpieza-fase-a/02-investigador`.
5. `04-cierre/01-reservas/01-pleno`, `02-inicial` y `03-investigador`.
6. **Salto del reloj.**
7. `04-cierre/02-pleno`, `03-instructor`, `04-comision` y `05-investigador`.
8. `05-limpieza`.
9. `02-manual` (recorrido 6), a mano, después de la limpieza: necesita los Dobson operativos y tiene su propia limpieza.

**Actualizado en el documento 09 (A.3).** Antes, la limpieza pasaba la noche del recorrido 5 a CHARLA a mano, para que el recorrido 4 no diera 5xx al romper el Dobson B con la versión acotada de `quitarEquipo`. Con la A.3, ese pedido se borró: el recorrido 4 rompe el Dobson B, la noche pierde su único equipo y pasa sola a CHARLA por R20, y lo verifica el último pedido de `04-cierre/03-instructor`. El recorrido 8 rompe a propósito los dos equipos de su noche, después de la limpieza.

Los cierres van al final por dos razones:

- V6 suspende a socio.investigador, y él necesita crear la reserva del recorrido 3;
- las noches de los recorridos 5 y 8 se crean antes del salto: R18 pide 48 h o más, contadas con el reloj base (desde el documento 09 ya no hay un `/charla` que exija `ahora < inicio`).

### 4.8 Limpieza y repetición

- **`03-limpieza-fase-a`:** ninguna reserva activa de la fase A (desde el documento 09, la noche queda PROGRAMADA hasta el recorrido 4). **No repara el Dobson A:** el recorrido 4 lo necesita roto.
- **`05-limpieza`:** repara el 3 y el 4. Las reservas de la fase B quedan FINALIZADAS o CANCELADAS: no hay nada que cancelar.
- **Lo que no se puede deshacer:**
  - la suspensión de investigador (V6), vigente unos 30 días reales: en otra corrida, su reserva del recorrido 3 y las de V6 dan 422 R1;
  - las inasistencias (no se borran): inicial suma una por corrida, y a la tercera queda suspendido;
  - las horas de uso: una por corrida en el Refractor (límite de mantenimiento: 60 h) y otra en el Dobson B (límite: 40 h);
  - el reloj adelantado: para volver al desfase base hay que recrear ms-observaciones;
  - las noches en CHARLA: repetir en la misma hora da 409 `SOLAPAMIENTO` al crear la noche (R18).
- **Para repetir la colección hace falta `docker compose … down -v`** y levantar el demo de nuevo con el bloque de la colección. Queda escrito en la documentación de la colección y en la de `04-cierre`.

### 4.9 Recorrido 6: ms-observaciones detenido

Va en `02-manual`, con la misma protección que el 503 de proceso-a: el pedido del daño no sale si falta `OBSERVACIONES_DETENIDO=si` en el `.env`. Así el Runner no lo manda por error. Fuera de `01-pleno`, los pedidos se mandan de a uno (Send). Entre comillas, el nombre con que Bruno muestra cada pedido:

1. `01-pleno`, con Run: "M42 con el Dobson A, día +5 (socio.pleno)", con ms-observaciones andando.
2. `docker compose -f docker-compose.yml -f docker-compose.demo.yml stop ms-observaciones`, y agregar la línea al `.env` (`echo "OBSERVACIONES_DETENIDO=si" >> docs/pruebas/proceso-c/.env`).
3. "Daño en el Dobson A con ms-observaciones detenido" (instructor): 201 `FUERA_DE_SERVICIO`. El Gateway lo enruta a ms-equipamiento, que sigue andando.
4. En el log de ms-equipamiento: "Evento N sigue pendiente (intento K)" cada minuto.
5. `start ms-observaciones` (sin recrear: conserva el desfase) y borrar la línea del `.env` (`sed -i '/^OBSERVACIONES_DETENIDO=/d' docs/pruebas/proceso-c/.env`).
6. Esperar a que esté healthy y mandar "Con ms-observaciones de vuelta, la reserva pasa al Dobson B (espera 90 s)": equipo 4, CONDICIONAL, con el aviso. En el log: "Evento N entregado … intento K" con K > 1.
7. Limpieza propia: "Limpieza: reparar el Dobson A" (instructor) y, en `05-pleno-cancelar`, "Limpieza: cancelar la reserva del recorrido 6" (socio.pleno).

**Lo que hay que decir en el oral:** la reserva puede reasignarse por el evento o por la primera pasada de la reevaluación, la que llegue primero (4.1). Lo que prueba la entrega del evento pendiente es el log de ms-equipamiento: K > 1 y "entregado". La reasignación prueba que el proceso terminó bien.

## 5. Estructura de archivos

La colección y este documento son nuevos. Fuera de ellos, solo se modificaron los documentos 06 y 07: las partes que decían "sin probar con `docker compose`".

| Archivo | Nuevo o modificado | Responsabilidad |
|---|---|---|
| `docs/pruebas/proceso-c/opencollection.yml` | Nuevo | La colección: Auth del instructor, el script que calcula los turnos y la documentación (levantar el demo, adelantar el reloj, usuarios, orden, Run y Recursive Run, volver a correrla) |
| `docs/pruebas/proceso-c/environments/demo.yml` | Nuevo | Gateway, los `sub` de los cinco usuarios, el sitio, Marte, M42 y los equipos 1 a 4 |
| `docs/pruebas/proceso-c/.gitignore` | Nuevo | Ignora `.env*` (copia del de proceso-a) |
| `docs/pruebas/proceso-c/00-preparacion/` | Nuevo (4) | Ping del instructor, los equipos 1 a 4 OPERATIVOS y el 401 sin token |
| `docs/pruebas/proceso-c/01-reasignacion/` | Nuevo (24) | Recorridos 3 (`01-v5-danio-directo`) y 5 (`02-noche-ocupa-equivalente`), con sus subcarpetas `pleno` e `investigador` |
| `docs/pruebas/proceso-c/02-manual/` | Nuevo (10) | Recorrido 6, con su limpieza (`05-pleno-cancelar`) |
| `docs/pruebas/proceso-c/03-limpieza-fase-a/` | Nuevo (8) | La noche a CHARLA y las cancelaciones del recorrido 3. El pedido de la noche se borró en el documento 09 |
| `docs/pruebas/proceso-c/04-cierre/` | Nuevo (31) | Las seis reservas del día +2 (`01-reservas`), los cierres (`02-pleno`, `03-instructor`), las consultas de comisión (`04-comision`) y el 422 R1 (`05-investigador`) |
| `docs/pruebas/proceso-c/05-limpieza/` | Nuevo (3) | Repara el Dobson A y el Dobson B |
| `docs/integrantes/b/08-proceso-c-e2e.md` | Nuevo | Este documento |
| `docs/integrantes/b/06-cierre-sesion.md` | Modificado | Encabezado y secciones 13 y 17: el cierre se probó de punta a punta (sección 13 de este documento) |
| `docs/integrantes/b/07-reasignacion.md` | Modificado | Encabezado y secciones 13 y 17: la reasignación y el evento se probaron de punta a punta, y la referencia al 500 con la reevaluación (sección 17 de este documento) |

Son 81 archivos en la colección: 80 YAML y el `.gitignore`. El `.env` no se sube. Tiene `DESFASE_SEGUNDOS` y, durante el recorrido 6, `OBSERVACIONES_DETENIDO`, y lo escriben los bloques de comandos.

## 6. Explicación del código

No hay código de servicio. Lo que hay son los scripts de Bruno:

- **El `before-request` de la colección.**
  - **Cuándo corre:** antes de cada pedido.
  - **Qué hace:** lee `DESFASE_SEGUNDOS` del `.env` y calcula el "ahora" de ms-observaciones (reloj real + desfase). Con él calcula todos los turnos de 4.3 y los deja en variables de ejecución (`turnoR3PlenoInicio`, `objetivoReloj`, etc.).
  - **Si falta el `.env`:** corta con un mensaje que dice qué bloque correr.
  - **Por qué recalcula en cada pedido:** así, después del salto, los turnos de la fase B salen del reloj nuevo sin tocar nada en Bruno.
- **`horaDeM42(dia, desde, hasta, horas, excluir)`.** Elige la hora del día en que M42 está más alto durante todo el turno. Lo mide cada 30 minutos, igual que el evaluador.
  - **Por qué existe:** para un objeto de catálogo, R8 se calcula en el servicio. Con una hora fija, en algunas fechas M42 queda debajo de 25° y la reserva da 422 R8.
  - **`excluir`:** saltea una hora que el mismo socio ya usa en otro equipo (la del recorrido 1).
  - **En la corrida:** eligió las 05:00 UTC para todos los turnos de M42.
- **El ping de cada carpeta.** Compara el `sub` del token con el del entorno. Es la única defensa contra correr una carpeta con el token de otro usuario, porque Bruno no muestra con qué usuario se pidió el token.
- **Los controles del reloj.**
  - El primer pedido que crea una reserva exige `DESFASE_SEGUNDOS >= 0`.
  - Cada reserva compara `creadaEn` con el "ahora" calculado, con 15 minutos de tolerancia. Si no coinciden, el `.env` y el contenedor tienen desfases distintos.
- **`bru.sleep(90000)`.** Está en los tres pedidos que verifican una reasignación y en el de `02-manual`. Funciona en Bruno 4.3: el pedido queda "corriendo" 90 s y después sale.
- **Ids entre carpetas.** Cada reserva guarda su id con `bru.setVar`. Los pedidos que la usan después lo copian a una variable propia en su `before-request` (por ejemplo `idR4CierreCierre`), o ponen 0 si falta. Así, un id perdido da 404 y no un pedido a una URL rota.
- **La guarda de `02-manual`.** El pedido del daño lanza un error antes de salir si `OBSERVACIONES_DETENIDO` no es `si`, como el 503 de proceso-a.
- **Cada test** controla primero el código HTTP y, si es un error, el `codigo` del ProblemDetail. Si el fallo tiene una causa conocida, como el reloj sin adelantar o la noche repetida en la misma hora, el mensaje del test dice qué hacer.

## 7. Flujo de ejecución

El recorrido 4 es el que más componentes atraviesa: tiene el cierre con daño de la etapa 7 y la reasignación sin equivalente.

```mermaid
sequenceDiagram
    participant B as Bruno (socio.pleno / instructor)
    participant G as Gateway
    participant O as ms-observaciones
    participant E as ms-equipamiento
    participant S as ms-socios
    B->>G: POST /api/reservas/5/cierre {asistio, horasUso, danio} + JWT de socio.pleno
    G->>O: mismo pedido, JWT validado
    O->>E: POST /internal/equipos/4/horas (token de servicio)
    O->>E: POST /internal/equipos/4/danios (token de servicio)
    E->>E: Dobson B FUERA_DE_SERVICIO y evento pendiente (misma transacción)
    O-->>B: 200 FINALIZADA
    Note over E: ReintentoEventosTarea, en el próximo minuto
    E->>O: POST /internal/eventos/equipos-no-operativos (token de servicio)
    O->>E: GET /internal/equipos/4 y candidatos (TELESCOPIO, CIELO_PROFUNDO, OPERATIVO)
    Note over O: solo queda el 1, libre
    O->>S: GET /internal/socios/{pleno}/elegibilidad
    S-->>O: no habilitado para AVANZADA (tiene BASICA)
    O->>O: reserva 10 CANCELADA EQUIPO_NO_DISPONIBLE, con aviso; quitarEquipo(4) pasa la noche del recorrido 5 a CHARLA (R20, desde el documento 09)
    O-->>E: 202, evento entregado
    B->>G: GET /api/reservas/10 (instructor, después de 90 s)
    G->>O: mismo pedido
    O-->>B: CANCELADA, EQUIPO_NO_DISPONIBLE, aviso
```

En la corrida, ese evento se entregó en el primer intento, a las 00:17:00 UTC, 16 s después del daño. La reevaluación del demo hace lo mismo cada minuto (4.1), así que la cancelación puede salir por cualquiera de los dos caminos.

## 8. Interacciones

| Con | Qué se pide | Token | Si falla |
|---|---|---|---|
| Keycloak (`club-web`) | Un token por usuario, con PKCE, `prompt=login` y `login_hint` | — | El pedido sale sin token y da 401; el ping de la carpeta lo detecta |
| Gateway → ms-observaciones | Reservas, cierres, cancelaciones, noches | El del usuario de la carpeta | El test muestra el ProblemDetail completo |
| Gateway → ms-equipamiento | Daños, reparaciones, `GET /api/equipos/{id}` | Instructor | Igual |
| Gateway → ms-socios | Inasistencias y suspensiones | Comisión | Igual |
| ms-observaciones → ms-equipamiento → ms-socios | Las llamadas internas del cierre, del evento y de la reasignación | De servicio (`club-servicio`) | Bruno no las ve: se ven en el resultado (la reserva reasignada o cancelada) y en los logs |
| Docker Compose | `up`, `stop`, `start` y `logs`, a mano | — | — |

## 9. Persistencia

No hay entidades nuevas. Esto es lo que una corrida deja en la base (comprobado en PostgreSQL al terminar):

- `observaciones.reserva`: 11 reservas, todas FINALIZADAS o CANCELADAS. Ninguna activa.
- `equipamiento.equipo`: los cinco OPERATIVOS; el Refractor y el Dobson B con 1 h de uso cada uno.
- `equipamiento.evento_pendiente`: cuatro eventos, todos entregados (intentos: 2, 1, 1 y 8).
- `socios.inasistencia`: una de socio.inicial y tres de socio.investigador.
- `socios.suspension`: la de socio.investigador, vigente 30 días reales.

Por eso hace falta `down -v` para repetirla (4.8).

## 10. Validaciones y reglas

La tabla dice qué pedido verifica cada regla. Dónde se implementa cada una está en los documentos 06 y 07 y en los de A y D.

| Regla | Pedido que la verifica | Resultado esperado |
|---|---|---|
| R15: ventana del cierre | Los cierres de `04-cierre/02-pleno` y `03-instructor` | 200 con el reloj adelantado (sin el salto, 422 `R15_FUERA_DE_PLAZO`) |
| R15: solo el instructor dice que no vino | Cierres de `03-instructor` | `asistio` false, `horasUso` null |
| R6: horas de uso | "Horas de uso del Refractor antes del cierre" y "Las horas del Refractor subieron 1" | +1,0 |
| R7: daño → FUERA_DE_SERVICIO | Los daños directos y "El Dobson B quedó FUERA_DE_SERVICIO" | 201 en el daño; FUERA_DE_SERVICIO en la consulta |
| R16 y C.4: equivalente de menor id, mismo tipo, apto, libre y habilitado | Recorrido 3 | Pleno al 4, investigador al 1 |
| R17: libre de noches programadas | Recorrido 5 | CANCELADA, el 4 sigue OPERATIVO |
| Sin equivalente → EQUIPO_NO_DISPONIBLE | Recorridos 4 y 5 | CANCELADA, con el aviso |
| §8: el aviso se reintenta hasta un 2xx | Recorrido 6 | "entregado" con K > 1 |
| R18: 48 h y franja de la noche | "Noche con el Dobson B en la franja de la reserva" | 201 PROGRAMADA |
| R4: 3 inasistencias en 90 días → 30 días | `04-comision` | Tres inasistencias, la tercera con 3, y la suspensión vigente hasta el tercer turno + 30 días |
| R1: suspendido no reserva | "V6: reserva nueva de socio.investigador → 422 R1" | 422 `R1_SOCIO_NO_HABILITADO` |
| R2: cupo | De forma indirecta: socio.pleno nunca pasa de dos reservas activas | Ningún 422 de cupo |
| Seguridad | "Sin token → 401" | 401 `NO_AUTENTICADO` |

## 11. Manejo de errores

Los errores que la colección pide a propósito o acepta:

| Caso | HTTP | `codigo` | Dónde |
|---|---|---|---|
| Sin token | 401 | `NO_AUTENTICADO` | `00-preparacion` |
| Socio suspendido reserva | 422 | `R1_SOCIO_NO_HABILITADO` | `04-cierre/05-investigador` |
| Reparar un equipo que ya está operativo | 409 | `TRANSICION_INVALIDA` | Limpiezas: se acepta como "ya estaba" |
| Pasar a CHARLA una noche que no existe | 404 | `NOCHE_NO_ENCONTRADA` | `03-limpieza-fase-a`: se acepta (no hay id) |
| Cancelar sin id guardado | 404 | — | `02-manual/05-pleno-cancelar`: se acepta |

Hay dos errores que la colección no espera, pero que explica en el mensaje del test:
- 422 `R15_FUERA_DE_PLAZO` en un cierre: "¿Adelantaste el reloj?";
- 409 `SOLAPAMIENTO` al crear la noche: se repitió la colección en la misma hora (R18).

Lo que controla el pedido del 422 R1: el código HTTP, el `codigo` `R1_SOCIO_NO_HABILITADO` y la `regla` `R1`.

El 500 que recibió ms-equipamiento en el recorrido 3 no lo ve la colección: está en la sección 17.

## 12. Seguridad

- **Tokens reales de Keycloak** por el Gateway, uno por rol: SOCIO (tres usuarios), INSTRUCTOR y COMISION. Bruno no usa el rol SERVICIO: lo usan los servicios entre sí (cierre, evento, reasignación).
- **Propiedad:**
  - cada socio cierra y cancela solo sus reservas;
  - el instructor cierra las ajenas con `asistio: false`;
  - comisión consulta las inasistencias y las suspensiones de otros socios.
- **Bruno no llama a `/internal/**`:** el Gateway no lo enruta. Lo interno se ve en el resultado y en los logs.
- **El `.env` no se sube** (`.gitignore`), aunque hoy no tiene secretos. Las contraseñas de los usuarios de prueba son las de 2.8 y no están en la colección: se escriben en el login de Keycloak.

## 13. Pruebas

**Corrida completa** del 09/11/2026 23:45 al 10/11/2026 00:40 UTC (reloj real), con Bruno 4.3 desde Git Bash y el perfil `demo`, siguiendo la documentación de la colección. Todos los tests pasaron, de `00-preparacion` a `05-limpieza`, y `02-manual` completo.

| Recorrido | Reservas (id) | Resultado | Evidencia fuera de Bruno |
|---|---|---|---|
| 3. V5, daño directo | 1 (pleno) y 2 (investigador), M42 el 14/11 a las 05:00 y 06:00 en el Dobson A | 1 → equipo 4, 2 → equipo 1, CONDICIONALES y con su aviso | Evento `b4a9a082…`: 500 en el intento 1 y entregado en el 2 (sección 17) |
| 5. Noche ocupa el equivalente | 3, M42 el 15/11 a las 05:00 en el Dobson A; noche de 04:00 a 07:00 con el Dobson B | CANCELADA `EQUIPO_NO_DISPONIBLE`, en el 3, con el aviso; el 4 siguió OPERATIVO | Evento `86d5bb05…` entregado en el intento 1 (202: `quitarEquipo(3)` no toca la noche del 4) |
| 1. Cierre normal | 4, Marte el 13/11 a las 03:00 en el Refractor | 200 FINALIZADA, `asistio` true, horas del Refractor +1 | — |
| 4. V5 sin equivalente, daño en un cierre | 5 (13/11 a las 05:00, la que se cierra) y 10 (16/11 a las 05:00, la futura), las dos en el Dobson B | 5 FINALIZADA; el 4 FUERA_DE_SERVICIO; 10 CANCELADA `EQUIPO_NO_DISPONIBLE` | Evento `beadaf83…` (equipo 4) entregado en el intento 1, con la noche en CHARLA |
| 2. Inasistencia | 6, 13/11 a las 04:00 en el Refractor (socio.inicial) | 200 FINALIZADA, `asistio` false; inasistencia `NO_ASISTIO` con fecha = inicio | — |
| 7. V6 | 7, 8 y 9, 13/11 a las 05:00, 06:00 y 07:00 (socio.investigador) | Tres inasistencias, la tercera con 3; suspensión vigente hasta el 13/12 a las 07:00; reserva nueva → 422 R1 | En `socios.suspension`, `desde` = 10/11 00:21 real (el momento del registro, 4.2) |
| 6. ms-observaciones detenido | 11, M42 el 18/11 a las 05:00 en el Dobson A | → equipo 4, CONDICIONAL, con el aviso | Evento `c5528a1e…`: "sigue pendiente" del intento 1 al 7 y "entregado" en el 8 |

- **El salto del reloj** dejó a ms-observaciones en el 13/11 a las 07:30 UTC. Bruno releyó el `.env` solo: el test "el reloj del servidor coincide" pasó en el primer pedido después del salto, sin reabrir la colección.
- **Las tres esperas de 90 s alcanzaron.** También en el recorrido 3, donde el evento necesitó dos intentos: la reevaluación ya había reasignado las reservas.
- **Cómo ejecutarlo:** está en la documentación de la colección (`opencollection.yml`: secciones "Levantar el demo", "Orden" y "Adelantar el reloj") y en la de `02-manual`.
- **Segunda corrida completa, el 10/11/2026, con los cambios del documento 09:** todos los tests en verde.
  - **Lo que cambió:** el recorrido 8 (R20 desde el evento), el borrado de `03-noche-a-charla` y el pedido nuevo al final de `04-cierre/03-instructor`, donde la noche del recorrido 5 pasó sola a CHARLA por R20.
  - **Mismos resultados que la primera** en los recorridos 1 a 7. En el recorrido 6, el evento `6ce24b89…` se entregó otra vez en el intento 8.
  - **Detalle:** documento 09, sección 13.3.

**Lo que NO se probó:**

- **El caso con equivalente desde un cierre.** El recorrido 4 prueba el cierre con daño sin equivalente, y la etapa 7 pide "reasignada y avisada". A partir del evento, el camino que reasigna es el mismo del recorrido 3 (sección 2), pero ningún recorrido cierra con daño y reasigna.
- **Romper un equipo que está en una noche PROGRAMADA.** Daba 5xx hasta que A implementara R20 (A.3), y la colección lo evitaba (4.7). **Se prueba desde el documento 09** (recorrido 8 y final del recorrido 4).
- **ms-socios detenido durante la reasignación (REACOMODO_PENDIENTE) y ms-equipamiento detenido durante un cierre (503).** Están probados con tests dentro del servicio (documentos 06 y 07), no con la colección.
- **El cierre automático** (24 h después del turno): la colección cierra todo a mano antes.
- **Qué camino reasignó cada reserva** (el evento o la reevaluación). La colección verifica el resultado, que es el mismo por los dos caminos. Solo el recorrido 6 prueba la entrega del evento, y lo hace con el log.
- **Otras fechas.** La colección corrió en noviembre de 2026. Los turnos se calcularon para cinco fechas entre octubre de 2026 y marzo de 2027 con una simulación en Node (4.3), pero contra el stack se corrió una sola vez.

## 14. Configuración

- **Dependencias:** ninguna. Bruno 4.3 y Docker Desktop.
- **Variables:**
  - `DEMO_DESFASERELOJ`: la usa el compose del demo para ms-observaciones;
  - `DESFASE_SEGUNDOS` y `OBSERVACIONES_DETENIDO`: van en `docs/pruebas/proceso-c/.env` y son solo para Bruno.
- **Parámetros que la colección necesita:**
  - del perfil `demo` (de D, plan 8.5): `reevaluacion.cron` cada minuto y `demo.desfase-reloj`;
  - de B: `eventos.reintento.cron` cada minuto, que es el valor de siempre y no solo del demo.
- **Puertos:** Gateway 8080 y Keycloak 8180. El stack normal y el demo no pueden estar levantados a la vez.
- **Comandos:** los bloques de la documentación de la colección. Para empezar de cero: `docker compose -f docker-compose.yml -f docker-compose.demo.yml down -v`.

## 15. Integración con el resto

**Ofrece:** la prueba de punta a punta del Hito 2 (etapa 7 del plan 8.2) y de V5 y V6, para el README y para la defensa.

**Usa, sin modificarlo:**
- los endpoints listados en la sección 3 (de A, B, C y D);
- el perfil `demo` de D;
- el realm y los usuarios de 2.8, de A;
- el Gateway y WireMock, de C.

**No le corresponde:**

- R4, la suspensión y R1 (A): V6 los usa tal cual y comprueba lo que devuelven;
- R20 completa (A): la prueba el documento 09 (recorrido 8 y final del recorrido 4);
- el README (D): ver la sección 17.

## 16. Relación con el enunciado

- **Proceso de negocio que cruza servicios, probado de punta a punta:**
  - un cierre en ms-observaciones llega a ms-equipamiento (horas y daño) y a ms-socios (inasistencia);
  - el daño vuelve a ms-observaciones como evento y termina en una reasignación o en una cancelación.
- **Consistencia eventual y resiliencia, visibles:** con ms-observaciones detenido, el daño se registra igual, y el aviso se entrega cuando el servicio vuelve: en la corrida, a los siete minutos, en el intento 8 (recorrido 6).
- **Seguridad con Keycloak:** tokens reales de cinco usuarios con roles distintos, por el Gateway, y el 401 sin token.
- **Errores coherentes:** cada error se controla por su `codigo` de ProblemDetail.
- **Criterios V5 y V6 del cuestionario de la cátedra:** se pueden demostrar en la defensa con la colección.

## 17. Limitaciones y pendientes

- **Resuelto en la rama `fix/b-reasignacion-concurrencia` (decisión 0027, documento 12): el evento recibía un 500 cuando la reevaluación procesaba el mismo equipo en el mismo segundo.** Ahora, después de un conflicto de versión, la reserva se relee: si la otra corrida ya la resolvió, el evento responde 202. Además, el aviso va después de guardar y de un `flush`, así que ya no queda en el log la línea de un aviso que no se guardó. Lo prueba `ReasignacionPersistenciaTest.dosCorridasALaVezGanaUnaYLaOtraTerminaSinFalla`, con dos corridas reales contra PostgreSQL. **La fase A de esta colección (de `00-preparacion` a `03-limpieza-fase-a`) se volvió a correr con el arreglo:** pasaron todos los tests, y los dos eventos de daño se entregaron en el intento 1, sin ningún 500. La fase B y el recorrido 6 no se volvieron a correr (documento 12, sección 13). Lo que sigue es el análisis original:
  - **Qué pasó:** en el recorrido 3, el daño se registró a las 00:01:13 UTC (reloj real).
    - El intento 1 del evento `b4a9a082-3b6a-461f-b951-4bbfdfd4850c` (00:02:01) recibió "ms-observaciones respondió 500". ms-observaciones estaba andando y no había ninguna noche creada.
    - Se entregó en el intento 2 (00:03:00). Para entonces, las dos reservas ya estaban reasignadas.
  - **Evidencia directa:** los logs de ms-observaciones de las 00:02 se perdieron, porque el salto del reloj recreó el contenedor a las 00:14. Pero el mismo cruce quedó registrado en el recorrido 6, a las 00:37:01:
    - el hilo del evento (`http-nio-8083-exec-7`, `POST /internal/eventos/equipos-no-operativos`) y el de la reevaluación (`scheduling-1`) procesaron la reserva 11 a la vez;
    - los dos escribieron "Aviso al socio … sobre la reserva 11: Tu reserva se reasignó al equipo Dobson 200 mm B";
    - ganó el evento (202);
    - la reevaluación perdió con `ObjectOptimisticLockingFailureException … Reserva#11` y registró "No se pudo revisar el equipo 3: sus reservas quedan como estaban en esta reevaluación".

    En el recorrido 3 ganó la reevaluación y perdió el evento: de ahí el 500.
  - **Por qué pasa (código):**
    - `ReasignacionServiceImpl.procesarEquipoNoOperativo` atrapa la falla de cada reserva y sigue con las demás. Al final lanza `IllegalStateException("No se pudieron procesar todas las reservas del equipo 3")`.
    - Esa excepción no es una `OptimisticLockingFailureException`, así que `ConcurrenciaAdvice` no la convierte en 409: responde el manejador de commons, con 500.
    - Eso es lo que piden la decisión 0018, punto 9, y la 0020, punto 6 ("con el evento, ms-equipamiento lo reintenta"), y lo que dice el documento 07, sección 11.
    - Lo que no se previó es que **la otra corrida puede ser la reevaluación, que ya hizo el mismo trabajo.** La reserva no falló: la resolvió el otro camino.
  - **Por qué coinciden:**
    - `eventos.reintento.cron` es `0 */1 * * * *`, y `reevaluacion.cron` en el demo es `0 * * * * *`: las dos tareas arrancan en el segundo 0 de cada minuto.
    - La reevaluación llama a `procesarEquipoNoOperativo` para todo equipo no operativo con reservas futuras (`ReevaluacionService.revisarEquipos`).
    - En el demo, el cruce es probable cada vez que hay un evento pendiente con reservas para reasignar.
    - Fuera del demo, la reevaluación corre con `0 0 * * * *`, así que solo puede coincidir en el minuto 0 de cada hora.
  - **Consecuencias:** los datos quedan bien:
    - `@Version` hace que gane uno solo;
    - la transacción del que pierde se deshace, y con ella su aviso, que se registra en la misma entidad;
    - el reintento es idempotente.

    Lo que queda mal:
    - un 500 falso en ms-equipamiento y un minuto más de demora en entregar el evento;
    - en ms-observaciones, una línea "Aviso al socio" de un aviso que no se guardó (el log se escribe antes del commit);
    - un WARN de la reevaluación que dice que las reservas "quedan como estaban", cuando en realidad las reasignó el evento.
  - **Quién lo resuelve:** B, porque `reasignacion/` es suya (plan 2.6). D revisa, porque llama a `procesarEquipoNoOperativo` desde la reevaluación y la decisión 0020 es suya.
    - Hace falta una decisión nueva que modifique la 0018, punto 9.
    - Una opción: si una reserva falla por versión, releerla. Si ya no está activa en ese equipo, tratarla como "cambió mientras se buscaba un equivalente" (INFO, sin falla), como hoy hace `aplicar`. Además, escribir el aviso en el log después del commit.
    - Desfasar los crons solo achicaría la probabilidad.
    - No se tocó en la rama de la colección, que no cambiaba código. Se resolvió con la decisión 0027, que siguió esta opción para la relectura. Para el log, la decisión 0027 adelanta el conflicto con un `flush` antes de avisar, porque la línea la escribe `AvisoServiceImpl`, que es de D.
- **README (de D):** falta agregar la sección de la colección del proceso C y la fila de la tabla de colecciones, `Proceso C | Hito 2 | B`. Lo hace D, con B como revisora. La sección tiene que decir tres cosas:
  - que se levanta con su propio bloque, con el desfase `PT90000S` y no el de proceso-a;
  - que tiene un salto de reloj a mano;
  - que para repetirla hace falta `down -v`.
- **Revisión de A en V6 (recorrido 7):** la colección comprueba lo que devuelven las inasistencias y la suspensión de R4. A tiene que revisar dos cosas:
  - esas verificaciones (`04-cierre/04-comision`), incluido que las tres inasistencias tengan el mismo `suspensionId`;
  - la diferencia con la decisión 0012, punto 3, que se explica en 4.2: con el reloj de ms-observaciones adelantado, `desde` es el momento del registro, no la fecha del turno.
- **Documentos 06 y 07: actualizados en este MR.** Donde decían "sin probar con `docker compose`" (encabezado y secciones 13 y 17), ahora remiten a la sección 13 de este documento. El 07 también remite, en su sección 17, al 500 del evento con la reevaluación.
- **Plan 8.2, etapa 7, y plan 10.1:** el plan no se toca en esta tarea. Si el equipo marca avances ahí, la etapa 7 queda probada con esta colección.
- **Riesgos de la colección:**
  - **Los ids viven en variables de ejecución:** si Bruno se cierra entre la fase A y la fase B, se pierden y hay que empezar de cero (`down -v`).
  - **Una sola corrida por base:** la suspensión, las inasistencias, las horas de uso y el reloj adelantado no se deshacen (4.8).
  - **Las esperas son fijas (90 s):** alcanzaron en la corrida, pero con el stack muy cargado una reasignación podría tardar más. En ese caso, hay que volver a enviar solo ese pedido, como dice el mensaje del test del recorrido 3.
  - **Tokens de 5 minutos:** en las carpetas con esperas conviene renovar el token antes de correrlas. Si venció, Bruno abre el login.
  - **El salto depende de `date -u -d`** (GNU, incluido en Git Bash). En macOS el comando es otro; está anotado en el bloque.
  - **Recursive Run** mezclaría usuarios y correría `02-manual` fuera de orden: la documentación pide usar siempre Run (4.7).
