# 13 · Colección E2E del proceso D: noches públicas (Hito 3b) y V8
Autora: Trinidad Sivoff (A) · MR: !69 · Estado: probado (colección completa en verde por el Gateway, con el perfil `demo` y Bruno 4.3.0, el 10/11/2026: una corrida desde cero, de 15:58 a 16:17, y una corrida completa sin `down -v`, con el paso manual y la limpieza, de 16:25 a 16:45, hora de Argentina) · Rama: `test/a-noches-e2e` · Decisiones: no hay una decisión nueva; las de esta tarea son de cómo probar (sección 4). Usa `0017-reevaluacion-horaria.md`, `0024-noches-crear.md`, `0026-noches-inscripciones.md` y `0028-noches-r19-r20.md` · Modelo: la colección del proceso B (`docs/pruebas/proceso-b/`, D)

## 1. Objetivo funcional

Mostrar, con el sistema levantado y por el Gateway, que las noches públicas funcionan de punta a punta:

- un instructor crea una noche con dos equipos, y una noche a menos de 48 h se rechaza;
- las personas se inscriben hasta llenar el cupo, la siguiente queda en espera y, cuando una confirmada cancela, la primera en espera pasa a confirmada. Un socio también se inscribe;
- si se rompe un equipo, el cupo baja y las últimas confirmadas vuelven a la lista de espera, delante de quien ya esperaba. Si se rompe el último, la noche pasa a charla;
- si a 24 h o menos el pronóstico es malo, la noche pasa a charla y su equipo queda libre para reservas;
- una persona nueva se registra sola en Keycloak y puede inscribirse;
- cuando termina la franja, la noche queda FINALIZADA.

Son los resultados de la etapa 9 del plan (Hito 3b, plan 8.2), que lidero, más el criterio V8 del cuestionario y el registro de un visitante nuevo (plan, sección 3). Se tienen que poder mostrar en la defensa con pasos repetibles.

## 2. Relación con el dominio

- **Proceso D, paso 1** (1.1 a 1.3): el instructor crea la noche. R18 pide 48 h de anticipación, equipos operativos y libres (R17) e instructores sin noches superpuestas.
- **Proceso D, paso 2** (1.4 a 1.8, 1.12, 1.20 y 2.2): una persona con el rol VISITANTE se inscribe. Con lugar queda CONFIRMADA; sin lugar, EN_ESPERA con su número de orden.
- **Proceso D, paso 3** (1.10, 1.11, 1.16 y 1.17): si una confirmada cancela, se promueve a la primera en espera y se le avisa.
- **Proceso D, paso 4** (1.21 a 1.23): a 24 h o menos, R19 pasa la noche a CHARLA si el clima no cumple, y en CHARLA los equipos quedan libres.
- **Proceso D, paso 5** (1.13 a 1.19): un equipo que deja de estar operativo aplica R20; si era el último, la noche pasa a CHARLA. El daño llega por el proceso C: R7 deja el equipo FUERA_DE_SERVICIO y ms-equipamiento avisa a ms-observaciones.
- **Proceso D, paso 6** (1.25): al terminar la franja, la noche queda FINALIZADA.
- **R18:** el cupo es la cantidad de equipos por los visitantes por equipo. En el perfil `demo` cada equipo aporta 2 (plan 8.5), así que una noche de dos equipos tiene cupo 4. La lista de espera va por orden de inscripción, y se puede inscribir también en CHARLA.
- **R19:** si el clima no cumple, CHARLA en el salón y aviso a los inscriptos. Las inscripciones no cambian.
- **R20:** se quita el equipo, baja el cupo, y las últimas confirmadas vuelven al principio de la lista de espera y se les avisa. Con el último equipo, el cupo no baja y la noche pasa a CHARLA.
- **R17:** en CHARLA el equipo queda libre para reservas. Es lo que muestran el 409 de 1.21 y el 201 de 1.23.
- **Dominio §9:** VISITANTE es el rol por defecto del realm, y por eso se inscriben socios, la comisión y la cuenta nueva del autorregistro.
- **Anexo C.7:** "los últimos" son las confirmadas de mayor `orden`, que conservan su número y quedan delante de las que ya esperaban; el último equipo queda registrado en la noche.
- **Anexo C.9:** "faltan 24 h o menos" es `inicio - ahora <= 24 h`, con el `Clock` de ms-observaciones.
- **Lo que amplía el dominio, y la colección lo muestra:** el aviso a las inscriptas cuando se quita el último equipo (`0028-noches-r19-r20.md`, punto 9; pedido 1.19.2).
- **Plan:** 8.2 (etapa 9), 8.5 (perfil `demo`) y 2.8 (usuarios de prueba).
- **Qué no se prueba acá:**
  - las fallas de Open-Meteo en R19: sin datos, la noche sigue PROGRAMADA y se avisa una sola vez. Lo cubre `NochePublicaServiceClimaTest` (documento 12, sección 13);
  - el pase a CHARLA a mano, que cubren los tests de los documentos 10 y 11.

## 3. Responsabilidad arquitectónica

- **La colección del proceso D es mía:** lidero el Hito 3b (plan 8.2, etapa 9: "A; B, C") y soy la dueña del paquete `noche` (plan, sección 3).
- **Esta tarea no cambia código de nadie, tampoco mío.** Arma pedidos y documenta cómo mover el reloj y el escenario de WireMock. Lo que recorre ya está implementado:
  - las noches, las inscripciones, R19, R20 y el fin de la noche, y el realm de Keycloak (A, documentos 01, 10, 11 y 12);
  - los daños, la reparación, el evento pendiente y su entrega, en ms-equipamiento, y la reasignación que llama a `quitarEquipo`, en ms-observaciones (B);
  - el evaluador del clima y las respuestas guardadas de WireMock (C);
  - la reevaluación horaria, los avisos y el `Clock` desplazado del demo (D).
- **No me corresponde, y no lo toco:** `docker-compose.demo.yml` y los fixtures de WireMock, `AvisoServiceImpl` y su línea de log (D), y las colecciones de los procesos A, B y C.
- **El README es de D:** la colección se enlaza ahí en la tabla "Pruebas de punta a punta" (sección 17).

## 4. Decisiones de diseño

Ninguna cambia el comportamiento del sistema, así que no hay una decisión nueva en `docs/decisiones/`. Son decisiones de cómo probar, y siguen el criterio de la colección del proceso B.

### 4.1 Las fechas y las horas en UTC

| Tema | Alternativas | Elegida y por qué |
|---|---|---|
| Franja de la noche de clima | Una noche a la noche, en hora argentina | **El 20/10/2026 de 08:30 a 09:30 UTC, es decir, de 05:30 a 06:30 en Argentina.** Las respuestas guardadas de Open-Meteo solo tienen las horas del 20/10/2026 de 08:00 a 10:00 UTC (README, "Las respuestas guardadas tienen fecha fija"). R19 necesita las horas que cubren toda la franja: si falta alguna, el veredicto es `CLIMA_FUERA_DE_ALCANCE`, la noche sigue PROGRAMADA y nunca pasa a CHARLA (`0028-noches-r19-r20.md`, punto 6) |
| De dónde sale esa fecha | — | **Es la de la prueba técnica del dominio v4, sección 14:** Marte desde las coordenadas de Buenos Aires, el 20/10/2026 a las 05:30 hora local (08:30 UTC) |
| Si se puede crear una noche a esa hora | — | **Sí: R18 no pone límite de horario.** `NocheService.crear` controla la anticipación, los equipos y los instructores, y `FranjaHoraria` solo exige que el inicio sea anterior al fin. `0024-noches-crear.md`, punto 12, tampoco pone máximos. No es un horario realista: es el que permite probar R19 con datos controlados |
| El reloj del demo | El `PT25H` por defecto | **Un desfase calculado en cada reinicio, como en la colección del proceso B.** Con `PT25H` el reloj está un día adelante de la fecha real, y el 20/10/2026 ya pasó: la noche no se podría crear (R18) y el pronóstico nunca la cubriría |
| Zona horaria de la colección | Hora argentina | **Todo en UTC (`Z`),** como el JSON de la API y el log. Los Docs de la colección lo aclaran arriba de todo |

### 4.2 Las cuatro configuraciones

Cada configuración reinicia solo ms-observaciones con un reloj y un escenario de Open-Meteo. Horizons responde siempre `despejado`.

| Configuración | Reloj de ms-observaciones | Noche de clima | Noche V8 | Open-Meteo |
|---|---|---|---|---|
| `base` | 18/10/2026 06:00 UTC | Faltan 50 h 30: se puede crear y R19 no la evalúa | Faltan 112 h | `despejado` |
| `nublado-20h` | 19/10/2026 12:30 UTC | Faltan 20 h: R19 la evalúa | Faltan 81 h 30: R19 no la evalúa | `nublado` |
| `despejado-20h` | El de `nublado-20h` | En CHARLA | Sin cambios | `despejado` |
| `cierre` | 23/10/2026 02:00 UTC | Terminada | Terminada | `despejado` |

- **Por qué 06:00 y no 08:30 en `base`:** la noche de clima se crea con 48 h o más. Desde las 06:00 quedan 2 h 30 de margen para crearla, porque el reloj avanza al ritmo real desde el reinicio y el recorrido tiene varios logins a mano.
- **Reloj nuevo o el mismo reloj.** `nublado-20h` y `cierre` adelantan el reloj un día o más, así que se calculan de nuevo. `despejado-20h` reusa el `DESFASE_SEGUNDOS` del `.env`: si lo recalculara, el reloj volvería a las 12:30 y quedaría antes del aviso de R19.
- **Cómo sabe la colección con qué se reinició:** el bloque escribe `docs/pruebas/proceso-d/.env` con `DESFASE_SEGUNDOS` y `CONFIGURACION`, que `.gitignore` deja afuera. Cada pedido controla la configuración que necesita antes de salir.
- **`--force-recreate`** crea el contenedor de nuevo aunque las variables no cambien. Así también se vacía la caché de Open-Meteo, que vive en memoria y dura una hora.

### 4.3 Las dos noches

| Noche | Franja (UTC) | Equipos e instructores | Por qué esos |
|---|---|---|---|
| De clima | 20/10/2026 de 08:30 a 09:30 | Telescopio principal (`instructor`) y Refractor (`instructor2`) | El Refractor con Marte y `socio.pleno` en esa franja es la única reserva que el demo puede confirmar. Por eso sirve para mostrar el equipo ocupado y después libre |
| V8 | 22/10/2026 22:00 a 23/10/2026 01:00 | Dobson A (`instructor`) y Dobson B (`instructor2`) | Los Dobson no se usan en ninguna reserva de la colección, así que romperlos no toca nada más. La fecha queda a más de 24 h con todas las configuraciones anteriores a `cierre`, y R19 nunca la evalúa |

- **Las dos noches usan a `instructor` e `instructor2`,** porque el realm no tiene otros instructores. Sus franjas no se superponen, así que R18 no las rechaza.
- **La noche de 47 h 59 min (1.3)** también usa a los dos instructores. Su franja dura 1 minuto y termina antes de la noche de clima, y el pedido lo controla. Así el único motivo de rechazo posible es la anticipación (sección 13, "Corregido en la revisión").

### 4.4 Usuarios y orden de inscripción

| Orden en la noche V8 | Usuario | Para qué |
|---|---|---|
| 1 | `visitante` | El visitante puro del realm. Cancela después de R20 |
| 2 | `socio.pleno` | Un socio también se inscribe. Cancela y libera el lugar (V8) |
| 3 | `socio.inicial` | Confirmada |
| 4 | `socio.investigador` | Llena el cupo. Vuelve a la lista con R20 y después es promovida |
| 5 | `comision` | Queda EN_ESPERA y es promovida (V8). Vuelve a la lista con R20 |
| 6 | `socio.moroso` | Ya espera cuando llega R20: las que vuelven tienen que quedar delante |
| 7 | Cuenta nueva del autorregistro | `02-manual` |

- **Todos se pueden inscribir** porque VISITANTE es el rol por defecto del realm. Inscribirse no consulta a ms-socios: a `socio.moroso` no le importa la cuota.
- **La orden 6 está dentro del recorrido** y no en el paso manual. Así la prueba de R20 no depende de que alguien se registre a mano.
- **`instructor` es la Auth de la colección.** Crea las noches, consulta los inscriptos y reporta los daños. `instructor2` no inicia sesión: solo figura en el cuerpo de los pedidos que crean las noches.
- **Cada otro usuario tiene su carpeta,** con su `tokenConfig.id` y su `login_hint`, y cada carpeta empieza con un ping que controla el `sub`. Una inscripción con el usuario equivocado quedaría a otro nombre y correría los números de orden.

### 4.5 Esperar a R20 y a R19

- **R20 llega por dos caminos, los dos en el segundo 0 de cada minuto:**
  - ms-equipamiento entrega el evento del daño (`eventos.reintento.cron`, `0 */1 * * * *`);
  - la reevaluación de ms-observaciones revisa los equipos de las noches (`reevaluacion.cron` del demo, `0 * * * * *`; `0028-noches-r19-r20.md`, punto 1).
- **Lo que llegue primero aplica R20,** y el otro ya no encuentra el equipo: repetirlo es seguro (`0028-noches-r19-r20.md`, punto 8).
- **R19 corre en la primera pasada** después del reinicio con `nublado-20h`, y el fin de la noche en la primera después de `cierre`.
- **Los pedidos que verifican** (1.14, 1.19.1, 1.22.1 y 1.25) dicen en el test qué hacer si todavía no llegó: esperar al segundo 0 del minuto siguiente y reenviar.

### 4.6 Controles en los pedidos

| Tema | Alternativas | Elegida y por qué |
|---|---|---|
| Orden de los pedidos | Confiar en que se siga la tabla | **El script de cada pedido controla la configuración y los pasos anteriores, y no sale si falta algo.** Una inscripción fuera de orden o repetida corre los números de orden, y eso no se deshace por la API |
| Cómo se recuerda lo que pasó | Volver a consultar | **Variables de la sesión de Bruno** (sección 6). Por ejemplo, 1.16 no sale si 1.14 no confirmó que R20 llegó: una cancelación antes de R20 promovería a la orden 6 y cambiaría el resultado |
| Los bloques de reinicio | Que controlen el orden | **Advertencias en los Docs de 1.22.1 y de 1.25.** Los bloques corren en la terminal y no ven las variables de Bruno (sección 13, "Lo que encontré") |

### 4.7 El paso manual

- **El autorregistro es manual** porque el formulario de registro es una página de Keycloak, sin API.
- **Va una sola vez, entre 1.19 y 1.20.** Para ese momento la noche V8 está en CHARLA y con el cupo lleno, así que la cuenta nueva queda EN_ESPERA con la orden 7 siempre. No puede ir después del reinicio `cierre`: en una noche FINALIZADA la inscripción responde 422.
- **El script lo controla:** 2.1 y 2.2 no salen antes de 1.19.1 ni después de 1.20.
- **2.2 guarda `autorregistroHecho`,** y 1.25 pide exactamente 3 en espera en la noche V8 con el paso manual, o 2 sin él.

### 4.8 Limpieza y repetición

- **Las noches no se pueden borrar por la API.** Una noche PROGRAMADA o en CHARLA ocupa a sus instructores (R18), así que en una segunda corrida crear las mismas noches respondería 409.
- **Las FINALIZADAS no ocupan nada.** Por eso, si la corrida llegó a `cierre`, la siguiente no necesita `down -v`. `00-preparacion/03` busca solo noches PROGRAMADAS o en CHARLA en las dos franjas. Se comprobó en la corrida final (sección 13).
- **`03-limpieza` es una red de seguridad:** repara los Dobson A y B, rotos por R20, y cancela cualquier reserva activa de `socio.pleno` en la franja de la noche de clima. Si no hay nada que limpiar, sus tests pasan igual.
- **Cuándo hace falta `down -v`:** si una corrida se cortó antes de `cierre`, o si el bloque `nublado-20h` corrió antes del 409 de 1.21.2 (sección 13).

## 5. Estructura de archivos

Todo es nuevo y está en `docs/pruebas/proceso-d/`.

| Archivo o carpeta | Pedidos | Qué tiene |
|---|---|---|
| `opencollection.yml` | — | Auth de la colección (`instructor`), el script que lee el `.env` y calcula `ahoraServidor`, y los Docs: horas UTC, configuraciones con el bloque `base`, usuarios, orden, arranque desde cero y cómo volver a correrla |
| `environments/demo.yml` | — | Gateway, los `sub` de los usuarios de prueba, los cuatro equipos, el sitio, Marte y las franjas fijas en UTC |
| `.gitignore` | — | Deja afuera el `.env` |
| `00-preparacion/` | 3 | Ping, equipos operativos y franjas libres |
| `01-recorrido/` | 38 | De 1.1 a 1.25, con una subcarpeta por cada usuario que inicia sesión |
| `02-manual/` | 2 | El autorregistro y su inscripción |
| `03-limpieza/` | 6 | Estado de los equipos, reparación de los Dobson y cancelación de una reserva activa |
| `docs/integrantes/a/13-noches-e2e.md` | — | Este documento |

**Commits de la tarea,** de `git log` desde `develop` (`508f300`):

| # | Commit | Mensaje | Qué deja |
|---|---|---|---|
| 1 | `2ce8ab9` | `test(obs-noches): estructura de la colección del proceso D y su preparación` | `opencollection.yml`, el entorno y `00-preparacion` |
| 2 | `e340048` | `test(obs-noches): V8 e inscripciones en la colección del proceso D` | 1.1 a 1.12 |
| 3 | `09f297d` | `test(obs-noches): R20 y el último equipo en la colección del proceso D` | 1.13 a 1.19, y la nota de los Docs sobre el usuario equivocado |
| 4 | `88e3985` | `test(obs-noches): R19, la liberación del equipo y el cierre en la colección del proceso D` | 1.20 a 1.25, con los bloques de reinicio y sus advertencias |
| 5 | `fbe74a4` | `test(obs-noches): autorregistro y limpieza en la colección del proceso D` | `02-manual`, `03-limpieza`, 1.25 exacto y la espera del `(healthy)` en cada bloque |
| 6 | `a915523` | `docs(obs-noches): documento 13 de la colección del proceso D` | Este documento |
| 7 | Este commit | `docs(obs-noches): documento 13 con el número de MR` | El número de MR (!69) |

## 6. Explicación del código

**El script de la colección** (`opencollection.yml`, antes de cada pedido) lee `DESFASE_SEGUNDOS` y `CONFIGURACION` del `.env`. Si no están, frena con un mensaje que dice qué bloque correr. Calcula `ahoraServidor`, el "ahora" de ms-observaciones:

```js
const ahora = Date.now() + Number(textoDesfase) * 1000;
bru.setVar("ahoraServidor", new Date(ahora).toISOString().replace(".000Z", "Z"));
```

**Cada pedido** tiene tres scripts, como los de las colecciones de B y D:

- **antes (`before-request`):** controla la configuración y los pasos anteriores, y frena con un mensaje si algo falta;
- **después (`after-response`):** guarda en la sesión lo que necesitan los pedidos siguientes;
- **tests:** cada uno con una pista para el caso en que falla, por ejemplo "R20 todavía no llegó: esperá al segundo 0 del minuto siguiente y reenviá".

**Los pings** (`GET /api/reservas/ping`) devuelven el `sub` del token. Cada carpeta de usuario empieza con uno, para no inscribir ni cancelar a nombre de otra persona.

**Las variables de la sesión:**

| Variable | La guarda | La usa |
|---|---|---|
| `nocheClimaId`, `nocheV8Id` | 1.1 y 1.2 | Todos los pedidos de esa noche |
| `inscriptasV8` | 1.2 (en 0) y cada inscripción | Las inscripciones siguientes y 1.9 y 1.13: cada una sabe qué número le toca |
| `inscripcionVisitante`, `inscripcionSocioPleno` y las demás `inscripcion…` | Cada inscripción | Las cancelaciones |
| `canceladaV8`, `canceladaVisitante` | 1.10 y 1.16 | 1.11 y 1.17 |
| `danioDobsonB`, `danioDobsonA` | 1.13 y 1.18 | 1.14 y 1.19.1, y evitar un segundo daño |
| `r20Llego` | 1.14, solo si el cupo ya es 2 | 1.15 y 1.16 |
| `promocionVerificada`, `charlaV8` | 1.17 y 1.19.1 | 1.18 y el paso manual |
| `subAutorregistro`, `autorregistroHecho` | 2.1 y 2.2 | 2.2 y 1.25 |
| `inscriptaClima`, `ocupadoAntesDeR19`, `r19Verificado` | 1.20.2, 1.21.2 y 1.22.1 | El paso siguiente de R19 |
| `reservaLibre`, `reservaLibreCancelada` | 1.23.2 y 1.24 | 1.24 |
| `idLimpieza`, `activasLimpieza` | 3.4.2 | 3.4.3 |

Las variables viven mientras Bruno está abierto. Si se cierra a mitad de una corrida, se pierden y hay que empezar de nuevo; antes de una corrida nueva, hay que cerrar y volver a abrir Bruno para vaciarlas.

**1.3, la noche a 47 h 59 min (V8),** calcula la franja desde el "ahora" de ms-observaciones y no desde la hora real:

```js
const ahora = Date.now() + Number(bru.getProcessEnv("DESFASE_SEGUNDOS")) * 1000;
const inicio = ahora + (47 * 60 + 59) * 60 * 1000;
const fin = ahora + 48 * 60 * 60 * 1000;
```

**Los bloques de reinicio** fijan las tres variables del demo, escriben el `.env`, recrean ms-observaciones y esperan su `(healthy)` (sección 7). El de "mismo reloj" (`despejado-20h`) va entre paréntesis: si el `.env` no viene de `nublado-20h`, no reinicia y lo dice.

## 7. Flujo de ejecución

El orden de la corrida completa, con Send pedido por pedido. El Runner de una carpeta no entra a sus subcarpetas (Bruno 4.3.0), y en el medio hay reinicios y logins:

| # | Paso | Configuración | Usuario |
|---|---|---|---|
| 1 | `00-preparacion` | Cualquiera | `instructor` |
| 2 | 1.1 a 1.3: crear las dos noches y el rechazo de 47 h 59 min | `base` | `instructor` |
| 3 | 1.4 a 1.8: las cinco inscripciones (la quinta queda EN_ESPERA) | `base` | Cada uno el suyo |
| 4 | 1.9 a 1.11: consultar, cancelar y ver la promoción | `base` | `instructor` y `socio.pleno` |
| 5 | 1.12: la orden 6 | `base` | `socio.moroso` |
| 6 | 1.13 a 1.17: R20 con el daño en el Dobson B | `base` | `instructor` y `visitante` |
| 7 | 1.18 y 1.19: el último equipo pasa la noche a CHARLA | `base` | `instructor` |
| **8** | **Paso manual: `02-manual`, entre 1.19 y 1.20** | `base` | La cuenta nueva |
| 9 | 1.20 y 1.21: la inscripción en la noche de clima y el 409 antes de R19 | `base` | `visitante` y `socio.pleno` |
| 10 | Reinicio `nublado-20h`, solo con 1.21.2 en verde (409), y 1.22: R19 pasa a CHARLA | `nublado-20h` | `instructor` |
| 11 | Reinicio `despejado-20h`, 1.23 y 1.24: el 201 después de R19 | `despejado-20h` | `socio.pleno` |
| 12 | Reinicio `cierre`, solo con 1.24 en verde, y 1.25: las dos noches FINALIZADAS | `cierre` | `instructor` |
| 13 | `03-limpieza` | Cualquiera | `instructor` y `socio.pleno` |

```mermaid
flowchart LR
  B["base<br/>18/10 06:00 UTC<br/>despejado"] -->|"1.21.2 en 409"| N["nublado-20h<br/>19/10 12:30 UTC<br/>nublado"]
  N -->|"mismo reloj"| D["despejado-20h<br/>19/10 12:30 UTC<br/>despejado"]
  D -->|"1.24 en 200"| C["cierre<br/>23/10 02:00 UTC<br/>despejado"]
  C -->|"otra corrida"| B
```

**Arranque desde cero**, desde la raíz del repositorio, en Git Bash:

```bash
docker compose -f docker-compose.yml -f docker-compose.demo.yml down -v
./scripts/build-all.sh
docker compose -f docker-compose.yml -f docker-compose.demo.yml up --build -d
docker compose -f docker-compose.yml -f docker-compose.demo.yml ps
```

Hay que esperar los siete contenedores `(healthy)`. El demo tiene sus propias imágenes: después de traer `develop` o de compilar, hay que levantarlo con `--build`, porque los reinicios con `--force-recreate` no recompilan. Después se corre el bloque `base`, y en Bruno se abre `docs/pruebas/proceso-d/`, se elige el entorno `demo` y se pide el token de la colección como `instructor`.

**Los cuatro bloques de Git Bash,** copiados de los Docs de la colección. La última línea de cada uno espera hasta que ms-observaciones diga `(healthy)`; desde ahí, la primera pasada de la reevaluación llega en menos de un minuto. Los bloques de PowerShell están en los mismos Docs.

`base` (Docs de la colección):

```bash
configuracion=base
reloj=2026-10-18T06:00:00Z
export DEMO_HORIZONS_URL=http://wiremock:8080/horizons/despejado
export DEMO_OPENMETEO_URL=http://wiremock:8080/open-meteo/despejado
segundos=$(( $(date -u -d "$reloj" +%s) - $(date -u +%s) ))
export DEMO_DESFASERELOJ="PT${segundos}S"
printf 'DESFASE_SEGUNDOS=%s\nCONFIGURACION=%s\n' "$segundos" "$configuracion" >| docs/pruebas/proceso-d/.env
docker compose -f docker-compose.yml -f docker-compose.demo.yml up -d --no-deps --force-recreate ms-observaciones
until docker compose -f docker-compose.yml -f docker-compose.demo.yml ps ms-observaciones | grep -q '(healthy)'; do sleep 5; done; echo 'ms-observaciones (healthy)'
```

`nublado-20h` (Docs de 1.22.1). No se corre hasta que 1.21.2 dé 409 en verde:

```bash
configuracion=nublado-20h
reloj=2026-10-19T12:30:00Z
export DEMO_HORIZONS_URL=http://wiremock:8080/horizons/despejado
export DEMO_OPENMETEO_URL=http://wiremock:8080/open-meteo/nublado
segundos=$(( $(date -u -d "$reloj" +%s) - $(date -u +%s) ))
export DEMO_DESFASERELOJ="PT${segundos}S"
printf 'DESFASE_SEGUNDOS=%s\nCONFIGURACION=%s\n' "$segundos" "$configuracion" >| docs/pruebas/proceso-d/.env
docker compose -f docker-compose.yml -f docker-compose.demo.yml up -d --no-deps --force-recreate ms-observaciones
until docker compose -f docker-compose.yml -f docker-compose.demo.yml ps ms-observaciones | grep -q '(healthy)'; do sleep 5; done; echo 'ms-observaciones (healthy)'
```

`despejado-20h` (Docs de 1.23.2), con el mismo reloj de `nublado-20h`:

```bash
(
  configuracion=despejado-20h
  archivo=docs/pruebas/proceso-d/.env
  contenido=$(cat "$archivo" 2>/dev/null | tr -d '\r')
  segundos=$(printf '%s\n' "$contenido" | sed -n 's/^DESFASE_SEGUNDOS=\(-\{0,1\}[0-9]\{1,\}\)$/\1/p')
  previa=$(printf '%s\n' "$contenido" | sed -n 's/^CONFIGURACION=//p')
  case "$previa" in nublado-20h|despejado-20h) ;; *) segundos= ;; esac
  if [ -z "$segundos" ]; then
    echo "No se reinició: este bloque mantiene el reloj de nublado-20h, y $archivo no lo tiene (CONFIGURACION=${previa:-nada}). Correr primero el bloque de 1.22." >&2
    exit 1
  fi
  export DEMO_HORIZONS_URL=http://wiremock:8080/horizons/despejado
  export DEMO_OPENMETEO_URL=http://wiremock:8080/open-meteo/despejado
  export DEMO_DESFASERELOJ="PT${segundos}S"
  printf 'DESFASE_SEGUNDOS=%s\nCONFIGURACION=%s\n' "$segundos" "$configuracion" >| "$archivo"
  docker compose -f docker-compose.yml -f docker-compose.demo.yml up -d --no-deps --force-recreate ms-observaciones
  until docker compose -f docker-compose.yml -f docker-compose.demo.yml ps ms-observaciones | grep -q '(healthy)'; do sleep 5; done; echo 'ms-observaciones (healthy)'
)
```

`cierre` (Docs de 1.25). No se corre hasta que 1.24 dé 200 en verde:

```bash
configuracion=cierre
reloj=2026-10-23T02:00:00Z
export DEMO_HORIZONS_URL=http://wiremock:8080/horizons/despejado
export DEMO_OPENMETEO_URL=http://wiremock:8080/open-meteo/despejado
segundos=$(( $(date -u -d "$reloj" +%s) - $(date -u +%s) ))
export DEMO_DESFASERELOJ="PT${segundos}S"
printf 'DESFASE_SEGUNDOS=%s\nCONFIGURACION=%s\n' "$segundos" "$configuracion" >| docs/pruebas/proceso-d/.env
docker compose -f docker-compose.yml -f docker-compose.demo.yml up -d --no-deps --force-recreate ms-observaciones
until docker compose -f docker-compose.yml -f docker-compose.demo.yml ps ms-observaciones | grep -q '(healthy)'; do sleep 5; done; echo 'ms-observaciones (healthy)'
```

**R20 por el evento** (1.13 y 1.14):

```mermaid
sequenceDiagram
  participant I as instructor (Bruno)
  participant G as Gateway
  participant E as ms-equipamiento (B)
  participant O as ms-observaciones
  I->>G: POST /api/equipos/4/danios
  G->>E: daño del Dobson B
  E->>E: FUERA_DE_SERVICIO y evento pendiente (R7)
  E-->>I: 201
  Note over E,O: en el segundo 0 del minuto siguiente
  E->>O: POST /internal/eventos/equipos-no-operativos
  O->>O: quitarEquipo: cupo 2, las órdenes 4 y 5 vuelven a la lista
  I->>G: 1.14 GET /api/noches/{id}
  G->>O: consultar la noche
  O-->>I: cupo 2, un equipo, 2 confirmadas y 3 en espera
```

Si la reevaluación llega antes que el evento, ella aplica R20 con la revisión de equipos, y el evento ya no encuentra el equipo en la noche.

## 8. Interacciones

| Con qué | Para qué | Cómo |
|---|---|---|
| Gateway (`localhost:8080`) | Todos los pedidos | `/api/noches`, `/api/reservas`, `/api/equipos`; nunca `/internal/**` |
| Keycloak (`localhost:8180`, realm `club`) | Los tokens y el autorregistro | Authorization Code con PKCE contra `club-web`, en el navegador que abre Bruno |
| ms-observaciones | Noches, inscripciones, reservas, R19, R20 y el fin de la noche | Por el Gateway, y su reloj con el desfase del bloque |
| ms-equipamiento | Equipos, daños y reparación; el evento de un equipo no operativo | Por el Gateway; el evento lo manda solo a ms-observaciones |
| WireMock | El pronóstico de Open-Meteo y las efemérides de Horizons | Lo consulta ms-observaciones; la colección solo elige el escenario con `DEMO_OPENMETEO_URL` |
| PostgreSQL | Diagnóstico, si algo no cierra | `docker compose -f docker-compose.yml -f docker-compose.demo.yml exec -T postgres psql -U postgres -d club`, esquema `observaciones` |

- **ms-socios casi no participa:** inscribirse no consulta la elegibilidad. Solo la reserva de 1.23 la consulta, como cualquier reserva del proceso A. La de 1.21 responde 409 antes: el solapamiento es el segundo control al crear una reserva, antes de cualquier llamada a otro servicio (`ReservaService.verificar`), así que ese 409 tampoco depende del pronóstico.
- **Los logs** se leen con `docker compose … logs ms-observaciones` y un `grep` del aviso (sección 13).

## 9. Persistencia

La colección no crea tablas ni cambia el esquema. Lo que deja una corrida completa en el volumen del demo (`club-astronomico-demo_postgres-data`):

| Dónde | Qué queda | Se puede deshacer por la API |
|---|---|---|
| ms-observaciones | Las dos noches, FINALIZADAS, con sus inscripciones y sus avisos | No: las noches no se borran. Como FINALIZADAS no ocupan equipos ni instructores, no molestan a la corrida siguiente |
| ms-observaciones | La reserva de 1.23.2, CANCELADA por el socio | No hace falta: no ocupa el turno |
| ms-equipamiento | Los dos daños de los Dobson, y los dos eventos, ya entregados | Los equipos sí: `03-limpieza` los repara. Los daños quedan como historial |
| Keycloak | La cuenta nueva del autorregistro | No por la colección. En la corrida siguiente se registra otra |

- **El `.env`** (`docs/pruebas/proceso-d/.env`) queda en la máquina, no se sube y no tiene secretos: solo el desfase y el nombre de la configuración.
- **`down -v` borra todo lo de arriba,** también la cuenta del autorregistro, porque Keycloak guarda sus datos en el mismo PostgreSQL del demo (base `keycloak`).

## 10. Validaciones y reglas

Lo que la colección comprueba de punta a punta, con el pedido que lo prueba:

| Regla | Qué se comprueba | Pedido |
|---|---|---|
| R18, anticipación | A 47 h 59 min desde el "ahora" de ms-observaciones: 422 por la anticipación (V8) | 1.3 |
| R18, cupo | 2 equipos por 2 visitantes del demo: cupo 4 | 1.1 y 1.2 |
| R18, lista de espera | Con el cupo lleno, la quinta queda EN_ESPERA con su número (V8) | 1.8 y 1.9 |
| R18, promoción | Al cancelar una CONFIRMADA, la primera en espera pasa a CONFIRMADA y se le avisa (V8) | 1.10 y 1.11 |
| R18, quién se inscribe | Un socio (`socio.pleno`), la comisión, un socio moroso y una cuenta nueva: todos con VISITANTE por defecto | 1.5, 1.8, 1.12 y 2.2 |
| R18, la persona sale del token | El `visitanteSub` de cada inscripción es el `sub` del usuario de la carpeta | Todas las inscripciones |
| R7 y R20 | Un daño deja el equipo FUERA_DE_SERVICIO; el cupo baja de 4 a 2 y queda un equipo | 1.13 y 1.14 |
| R20 y Anexo C.7 | Las confirmadas de mayor orden (4 y 5) vuelven a EN_ESPERA delante de la 6, que ya esperaba; solo ellas reciben el aviso | 1.15 |
| R18 después de R20 | Al cancelar una confirmada, la promovida es la orden 4 y no la 6 | 1.16 y 1.17 |
| R20, último equipo | CHARLA, el cupo no baja y el equipo queda registrado | 1.18 y 1.19.1 |
| `0028-noches-r19-r20.md`, punto 9 | Con el último equipo, se avisa a todas las que no cancelaron | 1.19.2 |
| R17 con la noche PROGRAMADA | El Refractor de la noche no se puede reservar en esa franja: 409 SOLAPAMIENTO | 1.21.2 |
| R19 y Anexo C.9 | A 20 h, con nubosidad del 70 al 90 % (R11 acepta hasta el 40 %): CHARLA, mismos equipos, mismo cupo y aviso | 1.22.1 y 1.22.2 |
| R17 con la noche en CHARLA | El mismo pedido de 1.21.2 ahora responde 201 CONFIRMADA | 1.23.2 |
| R15 | La reserva se cancela a 20 h del turno, sin inasistencia | 1.24 |
| Proceso D, paso 6 | Al terminar la franja, las dos noches quedan FINALIZADAS y las inscripciones no cambian | 1.25 |
| Plan, sección 3 | Una persona se registra sola y se inscribe | 02-manual |

## 11. Manejo de errores

**Errores que la colección provoca a propósito:**

| Pedido | HTTP y `codigo` | Qué distingue el test |
|---|---|---|
| 1.3 | 422 `R18_NOCHE_INVALIDA`, `regla: R18` | El `detail` completo, "La noche se crea con al menos 48 h de anticipación": el mismo código se usa para la lista de equipos y para un equipo no operativo |
| 1.21.2 | 409 `SOLAPAMIENTO` | El `detail`, "El equipo está asignado a una noche pública en esa franja": el mismo código se usa para otra reserva activa del equipo |
| 3.2 y 3.3, si el equipo ya estaba OPERATIVO | 409 `TRANSICION_INVALIDA` | Que el `detail` diga que está OPERATIVO |
| 3.4.3, si no había reserva activa | 404 `RESERVA_NO_ENCONTRADA` | El id 0 que deja 3.4.2 |

**Lo que dicen las pistas de los tests cuando algo sale mal:**

- **500 del Gateway, sin `codigo`:** ms-observaciones todavía no terminó de arrancar después de un reinicio. Se espera el `(healthy)` y se reenvía, sin volver a correr el bloque.
- **403:** el token de la carpeta es de otro usuario o no tiene el rol. Cada carpeta empieza con un ping que lo muestra.
- **409 al crear una noche:** un equipo o un instructor ya está ocupado en esa franja, por ejemplo porque la noche ya se creó en esta corrida.
- **422 al crear la noche de clima:** pasaron más de 2 h 30 desde el bloque `base`.
- **Un estado que todavía no cambió** (1.14, 1.19.1, 1.22.1 y 1.25): la pasada no llegó, y hay que esperar al segundo 0 del minuto siguiente y reenviar.

## 12. Seguridad

- **Tokens reales, por el Gateway.** Authorization Code con PKCE contra `club-web` (plan 2.1), con el login de Keycloak en el navegador. La colección no guarda secretos: las contraseñas son las de prueba del plan 2.8.
- **Los roles de cada pedido son los de la API:**
  - INSTRUCTOR crea las noches, consulta los inscriptos, reporta los daños y repara los equipos;
  - VISITANTE se inscribe y cancela, y solo la inscripción propia;
  - SOCIO reserva y cancela su reserva.
- **La persona sale siempre del token:** las inscripciones no llevan cuerpo, y los tests comparan el `visitanteSub` con el `sub` del usuario de la carpeta.
- **El autorregistro** crea una cuenta con VISITANTE, el rol por defecto del realm (plan 2.2, dominio §9), sin que nadie le asigne un rol.
- **Ningún pedido usa `/internal/**`,** que el Gateway no enruta. El evento de ms-equipamiento a ms-observaciones lo manda ms-equipamiento con su token de servicio.

## 13. Pruebas

Dos corridas en Bruno 4.3.0, el 10/11/2026, por el Gateway y con el perfil `demo`. Ningún paso se dio por verificado sin la corrida.

| Corrida | Hora (Argentina) | Qué se corrió | Resultado |
|---|---|---|---|
| Desde cero, después de `down -v` | 15:58 a 16:17 | `00-preparacion` y de 1.1 a 1.25. El paso manual y la limpieza todavía no existían | Todo en verde |
| Completa, sin `down -v` | 16:25 a 16:45 | `00-preparacion`, de 1.1 a 1.25, `02-manual` entre 1.19 y 1.20, y `03-limpieza` | Todo en verde |

La segunda empezó con las noches FINALIZADAS de la primera: así se comprobó que la colección se puede volver a correr sin `down -v` (sección 4.8).

Cantidad de tests de cada pedido, contada en los archivos. En los pedidos que dependen de la respuesta va el valor de la corrida final. En total, 184 tests.

**`00-preparacion`** (3 pedidos, 11 tests, todos en verde):

| Pedido | Tests |
|---|---|
| Ping con el token de instructor | 3 |
| Equipos que usan las noches | 5 |
| Las franjas de las noches están libres | 3 |

**`01-recorrido`** (38 pedidos, 151 tests, todos en verde):

| Pedido | Tests |
|---|---|
| 1.1 · Crear la noche de clima (20/10 08:30 UTC) | 7 |
| 1.2 · Crear la noche V8 (2 equipos, 2 instructores, cupo 4) | 7 |
| 1.3 · Una noche a 47 h 59 min es rechazada (V8) | 4 |
| 1.4.1 · Ping con el token de visitante | 2 |
| 1.4.2 · visitante se inscribe (orden 1, CONFIRMADA) | 7 |
| 1.5.1 · Ping con el token de socio.pleno | 2 |
| 1.5.2 · socio.pleno se inscribe (orden 2, CONFIRMADA) | 6 |
| 1.6.1 · Ping con el token de socio.inicial | 2 |
| 1.6.2 · socio.inicial se inscribe (orden 3, CONFIRMADA) | 6 |
| 1.7.1 · Ping con el token de socio.investigador | 2 |
| 1.7.2 · socio.investigador se inscribe (orden 4, CONFIRMADA) | 6 |
| 1.8.1 · Ping con el token de comision | 2 |
| 1.8.2 · comision se inscribe (orden 5, EN_ESPERA) | 6 |
| 1.9 · La noche tiene 4 confirmadas y 1 en espera | 4 |
| 1.10.1 · Ping con el token de socio.pleno | 2 |
| 1.10.2 · socio.pleno cancela su inscripción | 4 |
| 1.11 · La primera en espera fue promovida | 6 |
| 1.12.1 · Ping con el token de socio.moroso | 2 |
| 1.12.2 · socio.moroso se inscribe (orden 6, EN_ESPERA) | 6 |
| 1.13 · Daño en el Dobson B (queda FUERA_DE_SERVICIO) | 2 |
| 1.14 · El cupo baja a 2 y queda un solo equipo | 6 |
| 1.15 · Las que vuelven quedan delante de la orden 6 | 6 |
| 1.16.1 · Ping con el token de visitante | 2 |
| 1.16.2 · visitante cancela y libera un lugar | 3 |
| 1.17 · La promovida es la orden 4 y no la 6 | 5 |
| 1.18 · Daño en el Dobson A (queda FUERA_DE_SERVICIO) | 2 |
| 1.19.1 · Sin equipos, la noche pasa a CHARLA | 5 |
| 1.19.2 · Se avisó a todas las que no cancelaron | 4 |
| 1.20.1 · Ping con el token de visitante | 2 |
| 1.20.2 · visitante se inscribe en la noche de clima | 5 |
| 1.21.1 · Ping con el token de socio.pleno | 2 |
| 1.21.2 · Reservar el Refractor de la noche PROGRAMADA da 409 | 3 |
| 1.22.1 · R19 pasa la noche de clima a CHARLA | 5 |
| 1.22.2 · Se avisó a la inscripta | 3 |
| 1.23.1 · Ping con el token de socio.pleno | 2 |
| 1.23.2 · Con la noche en CHARLA, el Refractor se reserva | 5 |
| 1.24 · Cancelar la reserva y dejar el turno libre | 2 |
| 1.25 · Al terminar la franja, las dos noches quedan FINALIZADAS | 4 |

**`02-manual`** (2 pedidos, 8 tests, todos en verde):

| Pedido | Tests |
|---|---|
| 2.1 · Registrarse en Keycloak y ping con el usuario nuevo | 3 |
| 2.2 · El usuario nuevo se inscribe en la noche V8 (orden 7, EN_ESPERA) | 5 |

**`03-limpieza`** (6 pedidos, 14 tests, todos en verde):

| Pedido | Tests |
|---|---|
| 3.1 · Estado de los equipos de la colección | 5 (1 más uno por cada uno de los 4 equipos) |
| 3.2 · Reparar el Dobson A | 2 (200; si ya estaba OPERATIVO, 1 (409)) |
| 3.3 · Reparar el Dobson B | 2 (200; si ya estaba OPERATIVO, 1 (409)) |
| 3.4.1 · Ping con el token de socio.pleno | 2 |
| 3.4.2 · Reservas activas de socio.pleno en la franja de la noche de clima | 2 |
| 3.4.3 · Cancelar la reserva activa | 1 (404, no había ninguna activa; con una activa, 3) |

### Evidencia de R19

De la corrida desde cero (15:58 a 16:17), sacada con `grep "clima no acompaña"` antes del reinicio siguiente:

```
ms-observaciones-1  | 2026-11-10T19:12:01.873Z  INFO 1 --- [ms-observaciones] [   scheduling-1] [6af36c803db4d2a9b5bc2a8ef7da28e3-b5bc2a8ef7da28e3] a.e.u.f.c.o.aviso.AvisoServiceImpl       : Aviso al visitante 99999999-9999-9999-9999-999999999999 sobre la inscripción 7 de la noche 1: El clima no acompaña: la noche pasó a charla en el salón
```

- **"inscripción 7 de":** en la copia de la terminal se perdió el espacio y quedó "7de". El formato del log de `AvisoServiceImpl` lo tiene: `"Aviso al visitante {} sobre la inscripción {} de la noche {}: {}"`.
- **La hora es la real, no la del reloj desplazado:** 19:12 UTC son las 16:12 en Argentina, dentro de la corrida. `DEMO_DESFASERELOJ` solo desplaza el `Clock` que usa el código; el log toma la hora del sistema.
- **`scheduling-1`** es el hilo de las tareas programadas: el aviso lo escribió la reevaluación, no un pedido.
- **El spanId es la mitad final del traceId:** es el span raíz, el que abrió la ejecución de la tarea programada (`0025-trazabilidad.md`, punto 5).
- **Inscripción 7 y noche 1:** en esa corrida, la noche de clima fue la primera que se creó. La inscripción 7 es la de visitante en la noche de clima (1.20), después de las seis de la noche V8.

De la corrida final no se guardó la línea.

### Lo que encontré al probarla, y cómo se resolvió

| Qué pasó | Por qué | Arreglo |
|---|---|---|
| Bruno no abría 1.3: lo mostraba con un ícono de error y con el nombre del archivo | El nombre del pedido era un valor sin comillas con `: ` en el medio ("V8: una noche…"), y eso rompe el YAML | El nombre pasó a "1.3 · Una noche a 47 h 59 min es rechazada (V8)". Se revisó toda la colección, y el generador de los pedidos frena si un valor sin comillas tiene `: ` |
| 1.21.2 respondía 400 `VALIDACION`, "El cuerpo del pedido no se puede leer", en lugar del 409 | El pedido salía sin cuerpo: faltaba la reserva | Se agregó el cuerpo, igual al de 1.23.2 |
| Con el arreglo anterior, 1.21.2 dio 201 y creó la reserva | El bloque `nublado-20h` se había corrido antes de que 1.21.2 diera 409, y ms-observaciones estuvo 5 o 6 minutos con ese escenario. La explicación probable es que la primera pasada aplicó R19, la noche de clima pasó a CHARLA y el Refractor quedó libre. No se pudo confirmar: los logs de ese rato se perdieron con `--force-recreate`, y la base no se consultó antes del `down -v` | `down -v` y la corrida desde cero. Advertencias en los Docs de 1.22.1, en la fila 10 de la tabla "Orden" y en los Docs de 1.25, porque los bloques no ven las variables de Bruno. 1.22.1 ya no sale si 1.21.2 no dio 409 |
| En el paso 2 se entró a `04-visitante` como `instructor` | Bruno guarda el token de cada carpeta y no vuelve a pedir el login. Solo se había mandado el ping, así que no cambió nada | Se borró el token en la Auth de la carpeta. Llevó a la nota de los Docs de la colección: un ping con el usuario equivocado no cambia nada, pero una inscripción sí, y para repetirla hace falta `down -v` |
| 1.25 dio rojo | Se mandó antes de la primera pasada con el reloj de `cierre` | Esperar al segundo 0 y reenviarlo, como dice el propio test |

**Corregido en la revisión, antes de correr:** en 1.3, la franja de 1 hora podía superponerse con la noche de clima si el pedido salía más de 1 h 30 después del bloque `base`, porque las dos noches usan a los mismos instructores. Ahora la franja dura 1 minuto, el pedido controla que termine antes de la noche de clima, y el test compara el `detail` completo de la anticipación.

### Lo que no se probó

- **Los bloques de PowerShell:** las dos corridas usaron los de Git Bash.
- **Las fallas de Open-Meteo y el pase a CHARLA a mano:** quedan para los tests unitarios (sección 2).
- **Qué camino aplicó R20 en cada corrida:** el evento de ms-equipamiento o la revisión de la reevaluación. Los dos llegan en el segundo 0, y el resultado es el mismo (sección 4.5).

## 14. Configuración

La colección no cambia ninguna configuración del repositorio. Usa la del perfil `demo` (plan 8.5):

| Variable o clave | Dónde | Valor | Uso |
|---|---|---|---|
| `DEMO_DESFASERELOJ` | Bloque de cada configuración | Calculado, negativo | Mueve el `Clock` de ms-observaciones |
| `DEMO_OPENMETEO_URL` | Bloque de cada configuración | `…/open-meteo/despejado` o `…/open-meteo/nublado` | Escenario del pronóstico |
| `DEMO_HORIZONS_URL` | Bloque de cada configuración | `…/horizons/despejado` | Efemérides, para la reserva de 1.23.2 |
| `noches.visitantes-por-equipo` | `noches.yml`, perfil `demo` | 2 | Cupo 4 con dos equipos |
| `noches.anticipacion-min-horas` | `noches.yml` | 48 | El rechazo de 1.3 |
| `noches.evaluacion-clima-horas` | `noches.yml` | 24 | La ventana de R19 |
| `reevaluacion.cron` | `reservas.yml`, perfil `demo` | `0 * * * * *` | Una pasada por minuto: R19, la revisión de equipos y el fin de la noche |
| `eventos.reintento.cron` | `application.yml` de ms-equipamiento | `0 */1 * * * *` | La entrega del evento del daño |

Las variables de la colección están en `environments/demo.yml` (sección 5), y el `.env` lo escribe cada bloque (sección 4.2).

## 15. Integración con el resto

- **README (D):** la tabla "Pruebas de punta a punta" tiene que enlazar la colección y pasar el proceso D de "Pendiente" a escrita (sección 17).
- **Las colecciones de los procesos A y B** usan el mismo turno: Marte con el Refractor el 20/10/2026 de 08:30 a 09:30 UTC. Una reserva que quede activa ahí les ocupa el turno, y la noche de clima PROGRAMADA también. Por eso 1.24 cancela la reserva y `03-limpieza` busca cualquier reserva activa en esa franja.
- **Documento 12 (A.3):** su sección 17 dejaba el recorrido de punta a punta para esta tarea. Además, ningún test de ese documento llegaba a `quitarEquipo` real por el evento: acá R20 corre con el evento real de ms-equipamiento o con la revisión de la reevaluación.
- **No hay contratos nuevos:** usa las rutas del Anexo A.5 y los códigos del Anexo A.4 tal como están.

## 16. Relación con el enunciado

Las frases entre comillas son de `docs/enunciado.pdf`.

- **Reglas de negocio.** El enunciado pide identificar "reglas de negocio relevantes". La colección muestra R17 a R20 con el sistema levantado (sección 10).
- **Colaboración entre componentes.** El enunciado pide "colaboración entre componentes" y evalúa la "complejidad de los procesos que atraviesan diferentes componentes". R20 empieza con un daño en ms-equipamiento y termina en ms-observaciones, por un evento; R19 usa el evaluador y el pronóstico.
- **Sistemas externos.** El enunciado pide "integración con información proveniente de sistemas externos". R19 decide con el pronóstico de Open-Meteo, que en el demo responde WireMock con datos controlados.
- **Seguridad.** El enunciado pide "autenticación y autorización". La colección usa tokens reales de Keycloak, el rol de cada pedido y una cuenta que se registra sola (sección 12).
- **Robustez.** El enunciado evalúa la "robustez general de la solución". La colección se puede volver a correr sin `down -v`, y sus controles frenan los pedidos fuera de orden.

## 17. Limitaciones y pendientes

- **El paso manual:** el autorregistro se hace a mano en el navegador, una sola vez, entre 1.19 y 1.20. No se puede automatizar, porque el formulario de registro es una página de Keycloak sin API.
- **El Runner de una carpeta no entra a sus subcarpetas** (Bruno 4.3.0). La colección se corre con Send, pedido por pedido.
- **Los tokens duran 5 minutos.** Si uno vence, Bruno vuelve a abrir el login cuando llega al pedido.
- **`--force-recreate` borra los logs de ms-observaciones:** el contenedor nuevo empieza con el log vacío. La línea de R19 hay que copiarla antes del reinicio siguiente.
- **Las noches no se borran por la API.** Si una corrida se corta antes de `cierre`, o si el bloque `nublado-20h` se corre antes del 409 de 1.21.2, hace falta `down -v`.
- **Los bloques de reinicio no ven las variables de Bruno.** Por eso el orden entre los bloques y los pedidos queda en advertencias, y no en controles.
- **Las variables de la sesión se pierden si se cierra Bruno.** Una corrida cortada así se empieza de nuevo.
- **Cada corrida deja una cuenta nueva en Keycloak,** hasta el próximo `down -v`.
- **Pendiente: avisarle a D** para que enlace la colección del proceso D en la tabla "Pruebas de punta a punta" del README.
