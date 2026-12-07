# 14 · Verificación del Hito 3 desde un clon limpio
Autora: Valentina Bolaño (D) · MR: !78 · Revisora: Milagros Cerutti (B) · Estado: verificación corrida y documentada; F2, F3, F4, F6, F7, F15 y F20 corregidos; recorrido 9 del proceso C no verificado · Rama: `docs/d-verificacion-hito-3` · Tarea: D.4, última parte (plan 3 y 8.4) · Base: `develop` en `807d61a` (merge del MR !72) · Decisiones: no hay una decisión nueva (sección 4); la próxima libre es la 0030 · Continúa: documento 13 (README del Hito 3, MR !72)

## 1. Objetivo funcional

Comprobar que alguien que no conoce el proyecto puede, **leyendo solo el README**, clonar el repositorio, levantar el sistema y correr las pruebas de punta a punta del Hito 3, y corregir el README donde no alcanza.

La verificación la hago a mano, en un clon nuevo y en otra carpeta, sin usar lo que ya tengo en mi copia de trabajo: ni los `.env` de las colecciones, ni las imágenes ya construidas, ni lo que sé del proyecto. Si un paso solo sale porque yo ya sé cómo hacerlo, el README tiene un problema.

Esta tarea no es el despliegue final en otra máquina (plan 8.2, etapa 12): esa es otra tarea, de todas.

## 2. Relación con el dominio

- **Hito 3 (plan 8.2):** etapa 8, el proceso B (Hito 3a, con V7), y etapa 9, el proceso D (Hito 3b, con V8).
- **Lo que el README promete además:** la etapa 2 (todo healthy, ping con token 200 y sin token 401), el proceso A (Hito 1, rechazos por el socio y V9), el proceso C (Hito 2, V5, V6 y servicios caídos) y la colección de socios públicos, que está fuera de los hitos. La verificación los recorre a todos, porque un README del Hito 3 que no levanta lo anterior no sirve.
- **La matriz de autorización (A, MR !75):** el criterio V4 d) y la etapa 10 (plan 8.2). Entró a `develop` después de `807d61a`, y el README la enlaza desde esta rama. Se verifica en el bloque 8b de la planilla (sección 4.4).
- **Plan 8.4:** "Verificar desde un clon limpio en cada hito" rota entre las cuatro, y el Hito 3 me toca a mí.

No cambia ninguna regla ni ningún comportamiento: la tarea no toca código.

## 3. Responsabilidad arquitectónica

- **La verificación del Hito 3 es mía** por la rotación del plan 8.4.
- **El README es mío** (plan 2.6 y 6.4): lo corrijo con lo que salga de la verificación.
- **Las colecciones de los procesos A y B son mías:** corrijo los Docs que quedaron viejos (F15 y F16, sección 4.3), en un commit aparte. (Al cerrar: se corrigieron F15 y F20; F16 queda en la sección 17.)
- **No me corresponde, y no lo toco:**
  - las colecciones de los procesos C (B), D (A) y socios públicos (A), y los documentos de sus dueñas;
  - `.env.example` (B) y `api-gateway/mvnw` (C);
  - el código de cualquier servicio;
  - el plan, incluida la fila 26 de la tabla 10.1 ("README y despliegue desde clon limpio"), que es de todas y depende de la etapa 12.

  Lo que encuentre ahí va anotado con su dueña en la sección 17 y en el mensaje al grupo.

## 4. Decisiones de diseño

| Tema | Alternativas | Elegida y por qué |
|---|---|---|
| Quién ejecuta | a) El asistente levanta el stack y corre las colecciones; b) yo, a mano | **b).** La pregunta es si una persona nueva puede seguir el README, y eso solo lo prueba una persona siguiéndolo. El asistente arma la planilla y después corrige el README con mis resultados |
| Dónde | a) Mi copia de trabajo; b) un clon nuevo en otra carpeta | **b).** En mi copia ya existen `docs/pruebas/proceso-a/.env` y `proceso-b/.env`, las imágenes del demo y el `.m2` con `club-commons`. Un clon nuevo no tiene los `.env` de las colecciones (los ignora el `.gitignore` de cada una), que es justo lo que le pasa a alguien nuevo. El `.m2` y las imágenes de Docker se comparten igual: lo anoto donde pueda influir |
| Qué se sigue | a) El README y lo que yo sé; b) solo el README y lo que el README enlaza | **b).** Cuando el README manda a los Docs de una colección o al documento de su dueña, sigo eso. Si algo no está escrito en ninguno, cuenta como un hallazgo aunque yo sepa resolverlo |
| Corregir antes de verificar | a) Arreglar ya lo que se ve flojo al leer; b) verificar con el README tal como está | **b).** Si lo corrijo antes, la verificación prueba mi corrección y no el README que leyó el equipo. Los puntos flojos van en la planilla, al lado de cada paso, para anotar si trabaron. Después se corrigen los que se confirmen y los que son objetivamente un dato incorrecto o faltante (F1, F3, F6, F8, F11 y F12) aunque no traben. (Al cerrar: se corrigieron F3 y F6 en esta tanda; F1, F8, F11 y F12 quedan en la sección 17.) |
| Orden de las colecciones | a) El del README tal cual, con V9 antes que A; b) A con V9 adentro, después B, C, D y socios públicos | **b).** V9 usa el token de la colección A y manda a "Cómo correrla, más abajo" (F8), así que va dentro de la sesión de A. Entre A, B, C y D va un `down -v` del demo, porque B, C y D lo piden en su arranque. Socios públicos no lo necesita y va al final, sobre lo que dejó D |
| Tests de los proyectos | a) Dentro de la verificación; b) opcionales, al final | **b).** El plan 8.2 pide `build-all.sh`, `docker compose up` y las colecciones; los tests no son parte del recorrido del README. Si se corren, va con el demo apagado: Testcontainers y siete contenedores juntos sobrecargan la máquina |
| Cómo llegan los resultados | Una sola corrida o por partes | **Por colección, en varias sesiones.** El documento queda con la columna "Resultado" vacía; las secciones 5 a 17 se completan con lo que pase en cada sesión, con fecha y versión de `develop` |
| Lo de otras dueñas | a) Arreglarlo; b) anotarlo | **b).** F14, F17, F18 y F19 van en el mensaje al grupo, cada uno con su dueña (reglas del equipo, regla 3) |
| ¿Decisión nueva? | Una 0030 | **No hace falta:** no cambia ningún contrato, regla ni comportamiento |

### 4.1 Cómo leer la planilla

- Todo se corre desde la raíz del clon nuevo, salvo que el paso diga otra cosa.
- "Docs" es la pestaña *Docs* de la colección en Bruno. Los bloques largos no se copian acá: se usan los del README o los de esos Docs, que son los que se están verificando.
- **README:** la sección donde está el paso. Si dice "Docs", el README solo enlaza.
- **F:** los puntos flojos de la sección 4.3 que pueden aparecer en ese paso. En "Resultado" se anota OK, o qué pasó y si el F trabó.
- **El demo** es `docker compose -f docker-compose.yml -f docker-compose.demo.yml`; en la planilla, "(demo)" quiere decir con esos dos `-f`.

### 4.2 Planilla

Fecha: 13/11/2026 (bloques R a 4) y 14 y 15/11/2026 (8b y 5 a 9) · Commit de `develop`: `807d61a` (R a 4) y `6f87ea9` (8b y 5 a 9) · Bruno: v4.3.0 · Shell: PowerShell 5.1 y Git Bash, en la terminal de VS Code

Clon: `C:\Users\Usuario\verificacion-hito-3\tpi-backend-2026-club-astronomico`. **Antes de clonar** corrí `docker compose down -v` y el `down -v` del demo en mi copia de trabajo, que borraron `club-astronomico_postgres-data` y `club-astronomico-demo_postgres-data`. Los volúmenes se llaman `club-astronomico…` y no según la carpeta, así que otro clon reusaría la base vieja si no se borra.

**R · Requisitos**

| # | Qué hacer | Qué se espera | README | F | Resultado |
|---|---|---|---|---|---|
| R1 | `java -version` | 21 | Requisitos | F2 | OK: Java 21.0.11 |
| R2 | `docker compose version`, con Docker Desktop andando | Compose v2 | Requisitos | | OK: Docker Compose v5.7.0. La planilla esperaba "Compose v2"; la 5.7 es más nueva |
| R3 | `git --version` y abrir Git Bash | Git for Windows, con Git Bash | Requisitos | | OK: Git 2.55.0.windows.4. Git Bash se abre desde la terminal de VS Code (⌄ → Git Bash) |
| R4 | Bruno → *About* | 4.3.x | Requisitos | F1 | OK: Bruno v4.3.0 |
| R5 | `curl.exe --version` en PowerShell | Existe: viene con Windows | Levantar, paso 6 | | OK: curl 8.22.0 |

**1 · Clonar y preparar**

| # | Qué hacer | Qué se espera | README | F | Resultado |
|---|---|---|---|---|---|
| 1 | `git clone <url>`, `cd tpi-backend-2026-club-astronomico`, `git switch develop`, `git log --oneline -1` | `807d61a` o posterior | Levantar, paso 1 | F2 | OK: `807d61a`. El `git clone` por HTTPS no pidió usuario ni token porque Windows ya tenía las credenciales; a alguien nuevo se los pediría (F2) |
| 2 | `Copy-Item .env.example .env` | Aparece `.env` en la raíz | Levantar, paso 2 | F14 | OK: `.env` creado con `Copy-Item` |
| 3 | `Get-ChildItem docs/pruebas -Recurse -Force -Filter .env` (control mío, no está en el README) | Nada: ninguna colección tiene su `.env` | — | F12 | OK: ningún `.env` de colección en el clon |

**2 · Compilar**

| # | Qué hacer | Qué se espera | README | F | Resultado |
|---|---|---|---|---|---|
| 4 | En Git Bash: `./scripts/build-all.sh` | `BUILD SUCCESS` en los cinco proyectos y `Listo. Siguiente paso: docker compose up --build -d`. Anotar el tiempo | Levantar, paso 3 | F2, F19 | OK: `BUILD SUCCESS` en Git Bash. Primero lo corrí sin querer en PowerShell y falló: el README dice "en Git Bash", pero no cómo abrirlo en VS Code. El tiempo no quedó anotado |
| 4b | (Opcional) El bloque de PowerShell del paso 3 | Lo mismo, sin cortar | Levantar, paso 3 | F2 | No corrido (opcional) |

**3 · Stack normal**

| # | Qué hacer | Qué se espera | README | F | Resultado |
|---|---|---|---|---|---|
| 5 | `docker compose up --build -d` | Seis contenedores creados. Anotar el tiempo | Levantar, paso 4 | | OK. Primero lo corrí por error en mi copia de trabajo; lo bajé con `down -v` y lo levanté desde el clon. El tiempo no quedó anotado |
| 6 | `docker compose ps` | Los seis `(healthy)` | Levantar, paso 5 | | OK: los seis `(healthy)`; solo publican 8080 y 8180 |
| 7 | `curl.exe -s http://localhost:8080/actuator/health` y `curl.exe -i http://localhost:8080/api/reservas/ping` | `{"status":"UP"}`, y 401 con `"codigo":"NO_AUTENTICADO"` | Levantar, paso 6 | F3 | OK: `{"status":"UP"}`, y 401 `application/problem+json` con `"codigo":"NO_AUTENTICADO"` |
| 8 | Un pedido nuevo en Bruno, configurado solo con la tabla de "Tokens": token de `socio.pleno` y `GET` a `/api/reservas/ping`, `/api/socios/ping` y `/api/equipos/ping` | 200 con el `sub` `22222222-…` | Levantar, paso 6, y Tokens | F4 | OK, con observaciones. Los tres pings dan 200 (ms-observaciones, ms-socios y ms-equipamiento), con `usuario` `22222222-2222-2222-2222-222222222222`. El README no dice cómo crear un pedido suelto en Bruno ni dónde están OAuth 2.0, Authorization Code y *Get Access Token* (F4). "Tokens" dice "tabla de abajo" sin nombrar "Usuarios de prueba" ni la contraseña. Bruno no muestra el método de PKCE (usa SHA-256 por defecto). La respuesta del ping trae `usuario`, no `sub` como dicen el README (paso 6) y esta planilla. El bloque del paso 6 está marcado `bash`, usa `curl.exe` y dice "en PowerShell" (F3) |
| 9 | Token de servicio con el `curl.exe` de "Tokens" | JSON con `access_token` | Tokens | | OK: el bloque de PowerShell de "Tokens" funcionó tal cual: `access_token`, `expires_in` 300, `token_type` Bearer, `scope` `profile email` |
| 10 | `docker compose down` | Se apaga el stack normal | Apagar; El demo es otro proyecto | F5 | OK: `docker compose down` |

**4 · Proceso A y V9**

`.env` de la colección: `docs/pruebas/proceso-a/.env`, con `DESFASE_SEGUNDOS` (lo escribe el bloque del desfase) y `SOCIOS_DETENIDO=si` solo durante el 503.

| # | Qué hacer | Qué se espera | README | F | Resultado |
|---|---|---|---|---|---|
| 11 | Bruno: *Open Collection* → `docs/pruebas/proceso-a/`, entorno `demo` | Se abre. Anotar si Bruno pregunta algo al abrirla y si los Docs mandan a una sección que no existe | Proceso A, Cómo correrla, 1 | F1, F15 | OK: *Open Collection* sobre `docs/pruebas/proceso-a/` del clon, entorno `demo`. Antes saqué de Bruno las colecciones de mi copia de trabajo |
| 12 | Bloque de PowerShell del desfase (18/10/2026 08:30 UTC), con su `up --build` | Se crea `docs/pruebas/proceso-a/.env` con `DESFASE_SEGUNDOS=-…` y se construyen las imágenes del demo | Las respuestas guardadas tienen fecha fija; Cómo correrla, 2 | F5, F6, F10, F12 | OK: el bloque de "Las respuestas guardadas tienen fecha fija", desde la raíz del clon: `DESFASE_SEGUNDOS=-2277454`. "Cómo correrla", paso 2, no tiene el comando y manda a otra sección; el bloque usa una ruta relativa y el README no dice que hay que estar en la raíz (F6) |
| 13 | `docker compose ps` (demo) | Siete `(healthy)`, con `wiremock` | Cómo correrla, 3 | | OK: siete `(healthy)`, con `wiremock`; los contenedores se llaman `club-astronomico-demo-…` |
| 14 | Los tres tokens: la colección (`socio.pleno`), `01-hito-1/05-r1-socio-moroso` (`socio.moroso`) y `01-hito-1/07-r2-socio-inicial` (`socio.inicial`), con ↻ para cambiar de usuario | Cada ping devuelve el `sub` de su usuario | Cómo correrla, 4 | F4 | OK: los tres tokens: la colección (`socio.pleno`), `05-r1-socio-moroso` (`socio.moroso`, con ↻, como dice el README) y `07-r2-socio-inicial` (no quedó registrado si hizo falta ↻). "Cómo correrla" no dice cómo se pide el token de una carpeta, ni avisa que Ctrl+S modifica archivos del clon |
| 15 | Runner (*Run*, no *Recursive Run*) sobre `00-preparacion` | Todo en verde, con el 401 sin token | Cómo correrla, 5 | | OK: 4/4 (token de `socio.pleno`; 401 `NO_AUTENTICADO` sin token) |
| 16 | Runner sobre `01-hito-1` | 201 CONFIRMADA, 201 CONDICIONAL, 422 `R8_ALTURA_MINIMA`, 409 `SOLAPAMIENTO` y 422 `R3_SIN_HABILITACION` | Cómo correrla, 5; Qué prueba | | OK: 5/5 (CONFIRMADA con FACTIBLE y el desfase coincidente, CONDICIONAL, 422 R8, 409 `SOLAPAMIENTO` y 422 R3). El Runner no entró a las subcarpetas, como dice el README; después de *Reset* muestra la colección entera |
| 17 | Runner sobre `01-hito-1/05-r1-socio-moroso` | 422 `R1_SOCIO_NO_HABILITADO` | Cómo correrla, 5 | | OK: 2/2 (422 `R1_SOCIO_NO_HABILITADO`) |
| 18 | Runner sobre `01-hito-1/07-r2-socio-inicial` | 201, y después 422 `R2_CUPO_AGOTADO` | Cómo correrla, 5 | | OK: 3/3 (201 y 422 `R2_CUPO_AGOTADO`) |
| 19 | V9: Send de `02-manual/02-v9-traceid.yml`; buscar `Route matched: reservas` en el log del Gateway y después el traceId en todos los logs (bloques de PowerShell del README) | 422 R8; el traceId aparece en `api-gateway`, `ms-observaciones`, `ms-equipamiento` y `ms-socios` | Trazabilidad (V9) | F8 | OK: 422 R8. El traceId `6af746d1f72607a8457d0af1f6c91628` aparece en `api-gateway`, `ms-socios`, `ms-observaciones` y `ms-equipamiento`. El comando del Gateway devuelve todas las líneas de la corrida (12), y la de V9 es la última |
| 20 | Runner sobre `03-limpieza` y sobre `03-limpieza/04-socio-inicial` | 200 `CANCELADA`, o 404 `RESERVA_NO_ENCONTRADA` donde no se creó nada | Cómo correrla, 5 | | OK: `03-limpieza` 3/3 y `04-socio-inicial` 1/1. El pedido de R8 dice "(solo en modo fake)", que quedó viejo (F15) |
| 21 | 503: `stop ms-socios` (demo), agregar `SOCIOS_DETENIDO=si` al `.env` de la colección, Send de `02-manual/01-socios-detenido-503.yml`, `start ms-socios` (demo) y borrar la línea | 503 `SERVICIO_NO_DISPONIBLE` | Cómo correrla, 6 | F7 | OK: 503 `SERVICIO_NO_DISPONIBLE` en 9,5 s, con ms-socios detenido y `SOCIOS_DETENIDO=si`. El README no da los comandos para agregar y borrar la línea (F7; en PowerShell funcionaron `Add-Content` y `Set-Content` con `-Encoding ascii`), ni avisa que tarda unos 10 s |

**5 · Proceso B**

Esta parte se corre sobre `develop` en `6f87ea9`, no en `807d61a`.

Se corrió el 14/11/2026, en el clon de verificación y en Git Bash. `.env`: `docs/pruebas/proceso-b/.env`, con `DESFASE_SEGUNDOS` y `CONFIGURACION`, y `SOCIOS_DETENIDO=si` durante el criterio 5. V7 reescribe además la línea `DESFASE_SEGUNDOS` de `docs/pruebas/proceso-a/.env`.

| # | Qué hacer | Qué se espera | README | F | Resultado |
|---|---|---|---|---|---|
| 22 | "Arranque desde cero" de los Docs: `down -v` (demo), `build-all` y `up --build -d` (demo) | Siete `(healthy)` | Proceso B → Docs | F9, F20 | OK: `down -v`, `./scripts/build-all.sh` y `up --build -d` del demo, en Git Bash; siete `(healthy)`. Los Docs dicen "compilar (build-all)" sin el comando completo, y no dicen en qué terminal va cada bloque |
| 23 | Bloque de la configuración `base` de los Docs | Se crea `proceso-b/.env` con `CONFIGURACION=base` | Docs, Configuraciones | F12 | OK: bloque bash de `base`; `proceso-b/.env` con `DESFASE_SEGUNDOS` y `CONFIGURACION=base`. La primera vez el bloque no llegó a correr porque lo pegué mal; al repetirlo, bien |
| 24 | Abrir la colección, entorno `demo`, token de la colección como `socio.pleno` y Runner sobre `00-preparacion` | En verde. Después del `down -v` hay que pedir el token de nuevo | Docs, Arranque desde cero | F9 | OK: 4 de 4 |
| 25 | Criterio 1, con el bloque de cada pedido, y `02-manual/01-traceid-reevaluacion` entre 1.2 y 1.3 | CONDICIONAL → CONFIRMADA, con la línea en el log | Docs, Orden | | OK. 1.1: 201 CONDICIONAL (reserva 1, `CLIMA_FUERA_DE_ALCANCE`); reinicio `base` con el mismo reloj; 1.2 en verde; 1.3 CONFIRMADA. traceId: la línea del aviso "sobre la reserva 1:" y el `GET /internal/equipos/2` de ms-equipamiento (200, 01:59:00 UTC) llevan el mismo traceId, `6af911e4a4e09e06fffc4c13b05a50dd`. Repite desde el clon limpio la comprobación del punto 5 de la decisión 0025 (documento 10, sección 13) |
| 26 | Criterio 2 | Sigue CONFIRMADA, con `CLIMA_DESFAVORABLE` | Docs, Orden | | OK. 2.1: 7/7 (reserva 2 CONFIRMADA); `nublado-48h`; 2.2: 7/7 (`CLIMA_DESFAVORABLE`, sigue CONFIRMADA, NO_FACTIBLE por R11, con aviso); 2.3: 2/2 |
| 27 | Criterio 3 | CANCELADA por clima, a 24 h o menos | Docs, Orden | | OK. `base`; 3.1: 6/6 (reserva 3); `nublado-20h`; 3.2: el primer Send fue antes de la pasada del cron (2/6), y un minuto después, 6/6 (CANCELADA con motivo CLIMA, aviso sin penalidad); 3.3: 1/1 (404, ya estaba libre) |
| 28 | Criterio 4 | `ESTADO_NO_CONFIRMADO`, sin cancelar | Docs, Orden | | OK. `base`; 4.1: 6/6 (reserva 4); `caido-20h`; 4.2: 7/7 (`ESTADO_NO_CONFIRMADO`, sigue CONFIRMADA, se mantiene la evaluación del 18/10); un minuto más; 4.3: 4/4 (no se volvió a avisar); 4.4: 2/2 |
| 29 | Criterio 5: ms-socios detenido; `instructor` rompe y repara el Refractor | REACOMODO_PENDIENTE → CANCELADA `EQUIPO_NO_DISPONIBLE` | Docs, Orden, y Docs de 5.1 | | OK. `base`; 5.1: 5/5 (reserva 5; apareció el cartel de `process.env.SOCIOS_DETENIDO`, como dicen los Docs); `stop ms-socios` y `SOCIOS_DETENIDO=si`; `02-instructor-rompe`: 2/2 (Refractor FUERA_DE_SERVICIO); 5.3: 4/4 (REACOMODO_PENDIENTE, sin aviso); `turno-empezado`, con `SOCIOS_DETENIDO=si` en el `.env`; 5.4: el primer Send fue antes de la pasada (1/4), después 4/4 (CANCELADA `EQUIPO_NO_DISPONIBLE`); `start ms-socios` y borrar la línea; 5.5: 2/2; `06-instructor-repara`: 2/2 |
| 30 | Criterio 6, V7: usa `01-hito-1/01-confirmada` de la colección del proceso A | FINALIZADA por cierre automático | Docs, Orden, y Docs de 6.1 | F11 | OK. `base` y el bloque bash que copia el desfase a `proceso-a/.env`. Tuve que sacar de Bruno la colección del proceso A de mi copia de trabajo y abrir la del clon. `01-ping`: 3/3, y `01-confirmada`: 5/5 (el desfase coincide). 6.1: 4/4 (V1 = reserva 6). Configuración `cierre`; 6.2: el primer Send fue antes de la pasada (4/6), después 6/6 (FINALIZADA, `cierreAutomatico` true, sin horas ni inasistencia, sin aviso). En el log aparece "Reserva 6 cerrada automáticamente, sin horas ni inasistencia" |
| 31 | `03-limpieza` y `03-limpieza/05-instructor-repara` | En verde. Anotar si en el log aparecen los dos WARN de las noches | Docs, Orden | F16 | OK. `base`; `03-limpieza`: 4 en verde (turno libre, el 404 esperado); `05-instructor-repara`: 2 en verde (el 409 `TRANSICION_INVALIDA` esperado, porque ya estaba OPERATIVO). **F16 confirmado: en las pasadas de 02:50 a 02:59 UTC no aparece ningún WARN de las noches.** El log empieza en el último reinicio (02:50 UTC), porque cada `--force-recreate` lo vacía; el demo siguió levantado, y el `grep WARN` de las 02:59:09 UTC muestra solo los dos de SpringDoc (02:50:32) |

- **Un pedido que espera una pasada de la reevaluación** necesita un minuto entero después del `(healthy)`. Si se manda antes, falla, y el mensaje del propio test lo dice (3.2, 5.4 y 6.2).
- **Los bloques bash de las configuraciones** usan `export`, así que tienen que correr todos en la misma terminal.

**6 · Proceso C**

Esta parte se corre sobre `develop` en `6f87ea9`, no en `807d61a`.

Se corrió el 15/11/2026, en el clon de verificación. `.env`: `docs/pruebas/proceso-c/.env`, con `DESFASE_SEGUNDOS`, y `OBSERVACIONES_DETENIDO=si` o `CIRCUITO=si` durante los pasos a mano.

| # | Qué hacer | Qué se espera | README | F | Resultado |
|---|---|---|---|---|---|
| 32 | `down -v` (demo) y el bloque "Levantar el demo" de los Docs (`PT90000S`, con `up --build`) | Se crea `proceso-c/.env`; siete `(healthy)` | Proceso C → Docs | F9, F12 | OK: siete `(healthy)`. El bloque "Levantar el demo" lo corrí primero por error en mi copia de trabajo; lo repetí en el clon después del `down -v` |
| 33 | Tokens: la colección (`instructor`) y las carpetas de `socio.pleno`, `socio.investigador`, `socio.inicial` y `comision` | Cada ping, el `sub` de su usuario | Docs, Usuarios y carpetas | F9 | OK: tokens de la colección (`instructor`) y de las carpetas `pleno`, `investigador`, `02-inicial` y `04-comision`. Cada ping dio su `usuario` (se vio en los pasos 34 y 36) |
| 34 | Orden 1 a 9 de los Docs, siempre con *Run* | Recorridos 3, 5 y 8 en verde. Cinco pedidos esperan 90 s | Docs, Orden | | OK. Orden 1: 3/3; 2: 2/2; 3: 2/2; 4: 4/4 (V5: `socio.pleno` → Dobson B, `socio.investigador` → telescopio principal); 5: 2/2; 6: 4/4 (CANCELADA `EQUIPO_NO_DISPONIBLE`, el Dobson B sigue OPERATIVO); 7: 1/1 y 1/1; 8: 8/8 (cupo 4 → 2, CHARLA, no vuelve al reparar); 9: 3/3, 2/2 y 4/4. Instante para adelantar: `2026-11-18T07:30:00Z` |
| 35 | Bloque "Adelantar el reloj", con el instante que muestra el test | Se recrea solo ms-observaciones; `(healthy)` | Docs, Adelantar el reloj | | OK: `DESFASE_SEGUNDOS=272594`; ms-observaciones recreado y `(healthy)` |
| 36 | Orden 10 a 14 | Recorridos 1, 2, 4 y 7 en verde (V6: 422 R1) | Docs, Orden | | OK. Orden 10: 7/7 (horas del Refractor +1; Dobson B FUERA_DE_SERVICIO por el cierre con daño); 11: 6/6 (la futura del Dobson B CANCELADA; los tres cierres de V6 con `asistio: false`; la noche del recorrido 5 a CHARLA por R20); 12: 4/4 (suspensión de 30 días vigente); 13: 2/2 (V6: 422 `R1_SOCIO_NO_HABILITADO`); 14: 2/2 |
| 37a | A mano, orden 15: `02-manual` | Recorrido 6, según los Docs de la carpeta | Docs, Orden | F17 | OK. Daño 201 con ms-observaciones detenido; el evento `dedc12e8-03a7-4c4a-beed-b53ce86e5cc3` "sigue pendiente", intentos 1 a 3 (03:56:02 a 03:58:02 UTC). Con ms-observaciones de vuelta, la reserva pasa al Dobson B (4/4) y el log dice "entregado … intento 4" a las 03:59:01 UTC. Limpieza: 2/2 y 2/2 |
| 37b | A mano, orden 16: `06-manual-servicios-caidos/01-evento-atrasado` | Recorrido 9, según los Docs de la carpeta | Docs, Orden | F17, F21 | **No verificado: corrí la carpeta con el Runner por error.** La noche dio 201; el daño y la reparación los frenó su script; "La noche conserva" dio 200, sin evento; la limpieza dio 200 y la noche pasó a CHARLA. Mientras el Runner esperaba los 90 s de "La noche conserva", mandé el Send de la noche y dio 409 `SOLAPAMIENTO`, "El equipo 3 está en otra noche pública en esa franja". **El 409 es correcto.** En el log de ms-observaciones, el Runner crea la noche (`POST /api/noches`, 04:03:42 UTC), el Send llega a las 04:04:13 y la limpieza la pasa a CHARLA a las 04:05:15 (`POST /api/noches/3/charla`). Cuando llegó el Send, la noche 3 (Dobson A, 26/11, de 01:00 a 04:00) seguía PROGRAMADA, y `equipoComprometido` cuenta solo las PROGRAMADA (C.7). `GET /api/noches` con `instructor` devuelve tres noches, todas en CHARLA (1: Dobson B, 20/11; 2: principal, 22/11; 3: Dobson A, la del recorrido 9): no hay otra con el equipo 3 |
| 37c | A mano, orden 17: `06-manual-servicios-caidos/02-circuito` | Recorrido 10, según los Docs de la carpeta | Docs, Orden | F17 | **Parcial.** 422 R8 en 1083 ms; ms-socios detenido; dos 503 y "CLOSED -> OPEN" a las 04:12:29 UTC; el siguiente 503, en 144 ms. **Paso 5 no visto:** pasaron más de 30 s antes de levantar ms-socios; el reintento de las 04:14:13 pasó a HALF_OPEN y no volvió a OPEN con una sola falla, y con ms-socios arriba la llamada salió (422 R8, 961 ms). Paso 6: 422 R8 en 265 ms. En el log solo están "CLOSED -> OPEN" y "OPEN -> HALF_OPEN": HALF_OPEN -> CLOSED no quedó comprobado |

**7 · Proceso D**

Esta parte se corre sobre `develop` en `6f87ea9`, no en `807d61a`.

Se corrió el 15/11/2026, en el clon de verificación. `.env`: `docs/pruebas/proceso-d/.env`, con `DESFASE_SEGUNDOS` y `CONFIGURACION`.

| # | Qué hacer | Qué se espera | README | F | Resultado |
|---|---|---|---|---|---|
| 38 | "Arranque desde cero" de los Docs: `down -v` (demo), `build-all`, `up --build -d` (demo) y el bloque `base`, que espera el `(healthy)` | Se crea `proceso-d/.env` con `CONFIGURACION=base` | Proceso D → Docs | F9, F12 | OK. El arranque (`down -v`, `build-all` y `up --build`) lo corrí primero por error en mi copia de trabajo; lo repetí en el clon. El bloque `base` (reloj en el 18/10, 06:00 UTC) terminó a la 01:35, hora de Argentina; `proceso-d/.env` con `CONFIGURACION=base` |
| 39 | Abrir la colección, token de `instructor` y `00-preparacion`. **1.1 dentro de las 2 h 30 siguientes al bloque `base`** | En verde | Docs, Arranque desde cero | F9 | OK: entorno `demo`, token de `instructor`, `00-preparacion` 3/3. El 1.1 salió unos minutos después, dentro de las 2 h 30 |
| 40 | Pasos 2 a 7 de los Docs (1.1 a 1.19) | V8: la noche a 47 h 59 min se rechaza; lista de espera y promoción; R20 baja el cupo; sin el último equipo, CHARLA | Docs, Orden | | OK. 1.1: 7/7 y 1.2: 7/7 (cupo 4); 1.3: 4/4 (V8: 422 `R18_NOCHE_INVALIDA` por la anticipación de 48 h). 1.4 a 1.8: cinco inscripciones en verde, la quinta EN_ESPERA. 1.9 a 1.11 en verde (cancelación y promoción). 1.12 (`socio.moroso`, orden 6) en verde. 1.13 a 1.17: el 1.14 lo mandé antes de que llegara R20 (3/6) y pasó al reenviarlo en el minuto siguiente. 1.18 y 1.19: el 1.19.1 también lo mandé antes de R20 (4/5) y pasó al reenviarlo; la noche quedó en CHARLA |
| 41 | Paso 8: `02-manual`, el autorregistro | El usuario nuevo queda EN_ESPERA con la orden 7 | Docs, Orden | | OK. Autorregistro en Keycloak con `visitante.e2e.1511-0152`. 2.1: 3/3 (usuario nuevo, `sub` `bfd93049-cdbe-4c3d-9e56-12b9e40e6b48`); 2.2: 5/5 (EN_ESPERA con la orden 7, con aviso). Apareció el cartel de variables sin resolver (`inscriptaClima`, `autorregistroHecho`), y es esperable |
| 42 | Pasos 9 a 12: reinicios `nublado-20h`, `despejado-20h` y `cierre` | 409 antes de R19, CHARLA por R19, 201 después, y las dos noches FINALIZADAS | Docs, Orden | | OK. 1.20 y 1.21 en verde (1.21.2: 409 antes de R19). `nublado-20h` (19/10, 12:30 UTC) y 1.22: CHARLA por R19. `despejado-20h` (mismo reloj), 1.23 y 1.24: 201 después de R19. `cierre` (23/10, 02:00 UTC) y 1.25: las dos noches FINALIZADAS |
| 43 | `03-limpieza` | En verde | Docs, Orden | | OK: `03-limpieza` en verde |

**8 · Socios públicos**

Esta parte se corre sobre `develop` en `6f87ea9`, no en `807d61a`.

Se corrió el 15/11/2026, en el clon de verificación. No usa ningún `.env` de colección. Los pasos a mano leen el secreto de `club-servicio` del `.env` de la raíz.

| # | Qué hacer | Qué se espera | README | F | Resultado |
|---|---|---|---|---|---|
| 44 | Con el demo como lo dejó D, abrir la colección y correr `00-preparacion` a `03-socio` con el Runner, cerrando la sesión de Keycloak entre carpetas | 401 sin token; alta 201 y repetida 409; habilitación 201 y después 200; `/yo` 200 y lo ajeno 403 | Tabla de colecciones → Docs | F9, F18 | OK, con el demo como lo dejó D: `00-preparacion` (401 sin token), `01-comision`, `02-instructor` y `03-socio` en verde. La primera corrida de `02-instructor` tomó el token de `comision` (`7777…` en lugar de `6666…`: Keycloak conservó la sesión) y dio 403 en el otorgamiento. La repetí con *Clear Cache*, *Get Access Token* y ↻, y pasó: habilitación 201 y después 200, con una sola fila |
| 45 | (Opcional) Pasos a mano A a E, en Git Bash | Los valores que dicen los Docs | Docs, Pasos a mano | F18 | No corrido (opcional) |

**8b · Matriz de autorización**

Esta parte se corre sobre `develop` en `6f87ea9`.

La colección entró a `develop` después de `807d61a` (MR !75), y la fila del README que la enlaza está en esta rama (`ea0ccbd`), que todavía no está en `develop`. No usa ningún `.env` de colección. El demo de esta parte lleva tres `-f`: los dos de la sección 4.1 más `docker-compose.override.yml`. Se corrió el 14/11/2026 (sección 4.4).

| # | Qué hacer | Qué se espera | README | F | Resultado |
|---|---|---|---|---|---|
| M1 | En el clon: `git switch develop; git pull; git log --oneline -1` | `6f87ea9` | — | | OK: `6f87ea9` |
| M2 | Apagar lo que esté levantado, el demo o el stack normal | Nada usa 8080 ni 8180 | El demo es otro proyecto | | OK: no había ningún contenedor levantado |
| M3 | En Git Bash: `./scripts/build-all.sh`. No sale del README: el clon pasó de `807d61a` a `6f87ea9`, y el Dockerfile copia `target/*.jar` | `BUILD SUCCESS` en los cinco | Levantar, paso 3 | | OK: `BUILD SUCCESS` en los cinco |
| M4 | Crear `docker-compose.override.yml` en la raíz, solo con lo que dice "Swagger", y guardarlo desde VS Code | Existe, y `git status` no lo muestra | Swagger | | OK. Lo guardé primero por error en otra carpeta y lo copié al clon con `cp`: no es un problema del README. `git status`: working tree clean |
| M5 | El `up --build -d` de la viñeta de la matriz y `ps`, los dos con los tres `-f` | Siete `(healthy)`, con 8081, 8082 y 8083 publicados | Pruebas de punta a punta, viñeta de la matriz | | OK: siete `(healthy)`, con 8081, 8082 y 8083 publicados. Sin choque con 5432 |
| M6 | Bruno: *Open Collection* → `docs/pruebas/matriz/`, entorno `demo`, y leer los Docs | Se abre, y los Docs explican el orden | Tabla de colecciones → Docs | | OK: los Docs explican el stack, los usuarios por carpeta, cómo cambiar de usuario y el orden |
| M7 | Runner sobre `00-preparacion`, como `socio.pleno` | 5 en verde: ping 200, `/internal` 404 y tres 401 `NO_AUTENTICADO` | Docs, Orden | | OK, 5 de 5. El primer *Get Access Token* dio `ERR_CONNECTION_REFUSED` en `localhost:8180`: el stack se había caído mientras la compu estuvo parada (casi tres horas entre M5 y M7). Con todo `(healthy)` de nuevo, anduvo |
| M8 | Runner sobre `01-socio-pleno` | 14 en verde; ninguna alta da 201 | Docs, Orden | | OK, 14 de 14. Ninguna alta dio 201 |
| M9 | Runner sobre `02-visitante`, entrando como `visitante` (con ↻ si hay una sesión abierta) | 3 en verde; el `usuario` del ping es `99999999-…` | Docs, Cómo se cambia de usuario | | OK, 3 de 3. No quedó registrado si hizo falta ↻ ni el `usuario` que mostró el ping |
| M10 | Runner sobre `03-sin-token` | 6 en verde, todos 401 `NO_AUTENTICADO` | Docs, Orden | | OK, 6 de 6, todos 401 `NO_AUTENTICADO` |

- **Total:** 28 de 28 pedidos en verde. Los tests no se contaron; en su corrida, A registró 57.
- **Con el README solo:** no se probó así. La prueba siguió los pasos M1 a M10 de esta planilla. La viñeta nueva tiene el comando de los tres `-f` y el enlace a "Swagger", y con eso alcanzó para crear el override y levantar.

**9 · Cierre**

Esta parte se corre sobre `develop` en `6f87ea9`, no en `807d61a`.

Se corrió el 15/11/2026, en el clon de verificación.

| # | Qué hacer | Qué se espera | README | F | Resultado |
|---|---|---|---|---|---|
| 46 | `down -v` (demo) | Se apaga y se borra el volumen | El demo es otro proyecto | | OK: se borraron los siete contenedores, la red y el volumen `club-astronomico-demo_postgres-data` |
| 47 | En GitLab, en la vista del README: los enlaces `#documentación` (línea 5, el único con tilde), `#pruebas-de-punta-a-punta` y `#trazabilidad-v9` | Cada uno lleva a su sección | — | | OK: en el README de `develop`, en GitLab, los enlaces a "Documentación", "Pruebas de punta a punta" y "Trazabilidad (V9)" llevan a su sección |
| 48 | (Opcional, **con el demo apagado**) `Push-Location <proyecto>; .\mvnw.cmd test; Pop-Location` en los cinco proyectos | Sin fallos | Tests | | No corrido (opcional) |

### 4.3 Lo que se ve flojo al leer

Salió de leer el README, los Docs de las cinco colecciones y los documentos que enlaza, antes de verificar. No se corrige nada antes de la verificación (tabla de arriba).

**Del README (D).** Se corrigen en el paso 2 los que la verificación confirme, y siempre F1, F3, F6, F8, F11 y F12, porque son un dato incorrecto o faltante. F13 va en el cierre.

| F | Qué | Dónde | Corregido |
|---|---|---|---|
| F1 | "Requisitos" dice "Bruno o Postman", pero las colecciones solo se abren en Bruno, y la versión (4.3) recién aparece en "Pruebas de punta a punta" | Requisitos | |
| F2 | Da por sabido que `JAVA_HOME` tiene que estar configurado para `mvnw`, que hace falta Internet y que la primera compilación y el primer `up` tardan. Clonar del GitLab pide usuario y token de acceso (plan 6.1), y el README no lo dice | Requisitos; Levantar, pasos 1 y 3 | `03c4374`: Requisitos suma `JAVA_HOME`, Internet y cómo abrir Git Bash en VS Code; el paso 1, el usuario y el *Personal Access Token* de GitLab; el paso 3, que la primera compilación tarda |
| F3 | El bloque del paso 6 está marcado `bash` y usa `curl.exe`, que no existe en Linux ni en Mac | Levantar, paso 6 | `03c4374`: el paso 6 tiene un bloque `powershell` con `curl.exe` y otro `bash` con `curl` |
| F4 | "Con un token (ver Tokens)" no dice cómo mandar un pedido con token fuera de las colecciones, ni dónde está *Get Access Token* en Bruno | Levantar, paso 6; Tokens | `6d53422`: "Un pedido suelto en Bruno", en Tokens; "tabla de abajo" enlaza a "Usuarios de prueba", con la contraseña; el ping responde `usuario`, no `sub`; el paso 4 de "Cómo correrla" dice dónde se pide el token de una carpeta |
| F5 | El recorrido del clon limpio termina con el stack normal levantado, y las colecciones usan el demo. Ni "Cómo correrla" ni la tabla de colecciones dicen que antes hay que hacer `docker compose down`; solo lo dice "El demo es otro proyecto". Sin eso, `port is already allocated` | Levantar; Cómo correrla, 2 | |
| F6 | El bloque del desfase escribe una ruta relativa (`docs/pruebas/proceso-a/.env`), así que tiene que correr desde la raíz, y no lo dice | Las respuestas guardadas tienen fecha fija | `193a2cc`: el bloque del desfase y el paso 2 de "Cómo correrla" dicen que va desde la raíz del repositorio; el paso 2 enlaza al bloque, sin copiarlo |
| F7 | El 503 dice "agregar `SOCIOS_DETENIDO=si`" y "borrar esa línea" sin el comando. En PowerShell 5.1, un `echo … >>` puede escribir en UTF-16, y Bruno no lo lee | Cómo correrla, 6 | `193a2cc`: los comandos para agregar y borrar la línea en PowerShell (`-Encoding ascii`) y en Git Bash, cómo ver el `.env`, y que el 503 tarda entre 7 y 13 s, también en los Docs del pedido del 503 |
| F8 | La sección V9 está antes que la del proceso A y manda a "Cómo correrla, más abajo" | Trazabilidad (V9) | |
| F9 | "Varias piden empezar con `down -v`" es vago: A, solo si antes se corrió otra colección; B y D, en su arranque desde cero; C, siempre; socios públicos, nunca. Tampoco recuerda que después de un `down -v` hay que volver a pedir todos los tokens | Pruebas de punta a punta | |
| F10 | El bloque de A fija solo `DEMO_DESFASERELOJ`. Si en la misma terminal quedó un `DEMO_OPENMETEO_URL` o un `DEMO_HORIZONS_URL` de otra colección, la CONFIRMADA falla | Las respuestas guardadas tienen fecha fija | |
| F11 | El resumen del proceso B no dice que V7 usa la colección del proceso A y escribe `proceso-a/.env` | Proceso B | |
| F12 | No dice qué `.env` necesita cada colección ni que en un clon nuevo no existen | Pruebas de punta a punta | |
| F13 | "Estado al 10/11/2026" | Estado | |

**Medición nueva para F7.** El 15/11/2026, al probar en Git Bash el paso 6 corregido, el 503 tardó 12,23 s: fue el primer pedido después de levantar el demo. Con los 7,5 s de B (documento 09, sección 13.3) y los 9,5 s del paso 21, da el rango "entre 7 y 13 s" que quedó en el README y en los Docs del pedido.

**De mis colecciones (D).** Se corrigen en el paso 2, en un commit aparte.

| F | Qué | Dónde | Corregido |
|---|---|---|---|
| F15 | Los Docs mandan al README, sección "Pruebas de punta a punta (proceso A)", que el MR !72 renombró. "Perfil fake: mientras no exista el `SociosClient` real" quedó viejo: existe desde el MR !38 | `docs/pruebas/proceso-a/opencollection.yml` | `ed2dea0`: los Docs remiten a "Proceso A: crear una reserva"; "Perfil fake" dice que el real existe desde el MR !38 y que `fake` sigue por la decisión 0021; el pedido de R8 pasa a llamarse "Cancelar la reserva de R8 (404 si R8 no creó nada)" |
| F16 | "En cada pasada aparecen dos WARN de las noches" quedó viejo desde el MR !66 (A.3) | `docs/pruebas/proceso-b/opencollection.yml` | |
| F20 | "Arranque desde cero" dice "compilar (`build-all`)", sin el comando (`./scripts/build-all.sh`) y sin decir en qué terminal va. Los bloques de las configuraciones sí traen una versión para PowerShell y otra para Git Bash. Salió en la verificación (paso 22) | `docs/pruebas/proceso-b/opencollection.yml`, "Arranque desde cero" | `ed2dea0`: "Arranque desde cero" y los Docs de `06-v7-cierre-automatico/01-v1-confirmada` dicen "compilar con `./scripts/build-all.sh` en Git Bash", o con el bloque de PowerShell del paso 3 del README |

**De otras.** No se tocan: van al mensaje para el grupo.

| F | Dueña | Qué |
|---|---|---|
| F14 | B | La primera línea de `.env.example` dice "completar las contraseñas", y el README dice que sus valores sirven tal cual |
| F17 | B | Los pasos a mano de la colección del proceso C solo traen los comandos de Git Bash (`echo >>` y `sed -i`) para el `.env` |
| F18 | A | La colección de socios públicos pide cerrar la sesión de Keycloak entre carpetas sin decir cómo hacerlo en Bruno; sus carpetas no usan `prompt=login` ni `login_hint` como las demás, y los pasos a mano solo traen Git Bash |
| F19 | C | `api-gateway/mvnw` sigue sin permiso de ejecución (modo `100644`). En Git Bash de Windows no afecta |
| F21 | B | En `docs/pruebas/proceso-c/06-manual-servicios-caidos/01-evento-atrasado/`, el control contra el Runner está solo en `02-danio…` y `03-reparar…`, que frenan si falta `OBSERVACIONES_DETENIDO=si`. `01-crear-noche-dobson-a` y `05-limpieza-noche-a-charla` no tienen control, y `04-noche-conserva…` pasa con ms-observaciones andando. Con el Runner queda una noche en CHARLA con el mismo instructor, y R18 cuenta las noches en CHARLA (`NocheConsultasImpl.COMPROMETEN_INSTRUCTOR`): el recorrido no se puede repetir en esa franja sin `down -v`. Salió en la verificación (paso 37b) |

### 4.4 Lo que pidieron otras dueñas durante la verificación

Después del MR !75, A me pasó dos pendientes, que están en la sección 17 de su documento 14 ([`14-matriz-autorizacion.md`](../a/14-matriz-autorizacion.md)). Los dos están hechos:

| Pendiente (A) | Qué se hizo | Commit | Prueba |
|---|---|---|---|
| Enlazar `docs/pruebas/matriz/` en la tabla "Pruebas de punta a punta" del README | Una fila nueva en la tabla y una viñeta con el comando de los tres `-f`, que enlaza a "Swagger". La matriz también quedó nombrada en el párrafo de la sección y en la fila "Colecciones E2E" de "Estado" | `ea0ccbd` | Bloque 8b de la planilla (sección 4.2): 28 de 28 pedidos en verde |
| Sumar a `docs/errores.md` los pedidos de la colección y los dos tests nuevos | En la columna "Test o pedido" (la que A llama "Dónde se prueba"): `cambiarCuotaSinTokenResponde401` y `cambiarCategoriaSinTokenResponde401` en `NO_AUTENTICADO` de ms-socios; `03-sin-token/01` a `04` en ms-equipamiento y `05` y `06` en ms-observaciones; los 403 de `01-socio-pleno` y `02-visitante` en `PROHIBIDO`, separados por servicio. Además, `00-preparacion/03` a `05` en `NO_AUTENTICADO`, uno por servicio: A no los nombró, pero también controlan el `codigo` (se le avisa en el MR) | `72f8aab` | No corre nada: son referencias, comprobadas contra los archivos de la colección y contra `SocioControllerTest` |

**En la revisión del MR !78, B pidió corregir la fila "Pendiente" de la tabla "Estado" del README:** todavía nombraba el recorrido del proceso B, ya escrito en el MR !76, y esta verificación. Se sumaron las filas "Recorridos de los procesos" (C y B) y "Verificación del Hito 3", "Pendiente" quedó con lo que falta, y la fila B de la tabla "Recorridos de los procesos" pasó a escrita por A, con enlace a `proceso-b.md`.

## 5. Estructura de archivos

| Archivo | Nuevo o modificado | Responsabilidad |
|---|---|---|
| `docs/integrantes/d/14-verificacion-hito-3.md` | Nuevo | Este documento: el plan, la planilla con los resultados (4.2), los puntos flojos con la columna "Corregido" (4.3) y lo que pidieron otras dueñas (4.4) |
| `README.md` | Modificado | La matriz de autorización en "Estado" y en "Pruebas de punta a punta", con la viñeta del override (4.4). F2, F3, F4, F6 y F7 (4.3, columna "Corregido") |
| `docs/errores.md` | Modificado | Los dos tests nuevos de A y los pedidos de la matriz en `NO_AUTENTICADO` y `PROHIBIDO` (4.4) |
| `docs/pruebas/proceso-a/opencollection.yml` | Modificado | F15: la sección del README a la que remite y "Perfil fake" |
| `docs/pruebas/proceso-a/03-limpieza/03-cancelar-r8.yml` | Modificado | F15: el nombre del pedido |
| `docs/pruebas/proceso-a/02-manual/01-socios-detenido-503.yml` | Modificado | F7: el tiempo del 503 en los Docs |
| `docs/pruebas/proceso-b/opencollection.yml` | Modificado | F20: "Arranque desde cero" |
| `docs/pruebas/proceso-b/01-hito-3a/06-v7-cierre-automatico/01-v1-confirmada.yml` | Modificado | F20: el mismo texto sobre cómo compilar |

**Commits, en orden** (sin los de otras que entraron con el merge de `develop`):

| # | Commit | Mensaje |
|---|---|---|
| 1 | `a5414a8` | `docs(readme): plan de la verificación del Hito 3 desde un clon limpio` |
| — | `bb3b7cd` | Merge de `develop` (14/11/2026), que trae la matriz de A (MR !75) |
| 2 | `ea0ccbd` | `docs(readme): enlaza la colección de la matriz de autorización` |
| 3 | `72f8aab` | `docs(errores): referencia los tests y la matriz en NO_AUTENTICADO y PROHIBIDO` |
| 4 | `d02c0c4` | `docs(d): cierra los pendientes de la matriz en el documento 14` |
| 5 | `cedbc54` | `docs(d): registra la corrida del proceso B en el documento 14` |
| 6 | `1408e3c` | `docs(d): registra la corrida del proceso C en el documento 14` |
| 7 | `5af07fe` | `docs(d): registra la corrida del proceso D en el documento 14` |
| 8 | `b3d339d` | `docs(d): registra la corrida de los requisitos, el proceso A, socios públicos y el cierre en el documento 14` |
| 9 | `03c4374` | `docs(readme): completa requisitos, clonado y prueba rápida en las dos terminales` (F2 y F3) |
| 10 | `6d53422` | `docs(readme): explica el pedido suelto con token en Bruno` (F4) |
| 11 | `193a2cc` | `docs(readme): aclara el desfase y da los comandos del 503` (F6 y F7) |
| 12 | `ed2dea0` | `docs(pruebas): actualiza los Docs de las colecciones de los procesos A y B` (F15 y F20) |
| 13 | `1531b12` | `docs(d): registra los F corregidos en el documento 14` |

## 6. Explicación del código

No aplica: no se tocó código. Lo que importa de cada archivo:

- **README.** Las correcciones siguen dos criterios que ya existían:
  - cada comando que cambia entre bash y PowerShell va en las dos versiones ([documento 07](07-readme-general.md)). Por eso el paso 6 de "Levantar" y el 503 de "Cómo correrla" traen un bloque para cada terminal;
  - un bloque que ya está en otra sección se enlaza, no se copia, porque dos copias se desalinean ([documento 13](13-readme-hito-3.md), sección 4). Por eso el paso 2 de "Cómo correrla" enlaza al bloque del desfase.
- **Colecciones A y B.** Solo cambia el texto de `docs` y un `name`, sin tocar scripts, tests ni `settings`. El archivo del pedido de R8 no cambia de nombre, así que las rutas que citan otros documentos siguen sirviendo.
- **Este documento.**
  - La planilla 4.2 registra lo que pasó, con los F de la 4.3 al lado de cada paso, y no se corrige después.
  - La columna "Corregido" de la 4.3 guarda el hash y una frase de qué cambió. Si el MR se fusiona con squash, los hashes dejan de existir en `develop`, y la frase alcanza para encontrar el cambio.
  - Las notas "(Al cerrar: …)" de las secciones 3 y 4 muestran qué se planeó y qué se hizo, sin reescribir el plan.

## 7. Flujo de ejecución

No aplica: no hay pedidos ni componentes nuevos. La verificación se hizo en tres sesiones, más una de pruebas de las correcciones:

- **13/11/2026,** `develop` en `807d61a`: bloques R a 4.
- **14/11/2026,** `develop` en `6f87ea9`: bloques 8b y 5.
- **15/11/2026,** `develop` en `6f87ea9`: bloques 6 a 9.
- **15/11/2026,** en la carpeta de trabajo (esta rama): las pruebas de las correcciones de los F (sección 13).

El orden entre colecciones y los `down -v` entre ellas están en la sección 4 ("Orden de las colecciones").

## 8. Interacciones

No aplica: la tarea no cambia ninguna llamada entre servicios, a Keycloak, a la base ni a las APIs externas.

## 9. Persistencia

No aplica: no hay entidades ni consultas nuevas. Lo que se vio de los volúmenes del demo va en la sección 17.

## 10. Validaciones y reglas

No cambia ninguna regla. Lo que la verificación vio funcionar de punta a punta, por el Gateway y con tokens reales:

| Regla o criterio | Paso de la planilla |
|---|---|
| Hito 1: CONFIRMADA y CONDICIONAL | 16 |
| R1 | 17 (proceso A) y 36 (V6, proceso C) |
| R2 | 18 |
| R3 | 16 |
| R8 | 16, 19 y 37c |
| R11 | 26 (NO_FACTIBLE, con la reserva todavía CONFIRMADA) |
| R14 | 27 |
| R17: equipo ya comprometido (409 `SOLAPAMIENTO`) | 16 (reserva) y 37b (noche) |
| R19 | 42 |
| R20 | 34 (recorrido 8), 36 (la noche del recorrido 5) y 40 |
| V4 d | 8b, M8 |
| V5 | 34 (orden 4) |
| V6 | 36 (orden 11 a 13) |
| V7 | 30 |
| V8 (R18, anticipación de 48 h) | 40 |
| V9 | 19, y en la reevaluación, 25 |

## 11. Manejo de errores

No cambia el comportamiento. Lo que se observó:

- **401 `NO_AUTENTICADO`:** del Gateway sin token (pasos 7 y 15) y directo contra cada servicio (8b, M7 y M10).
- **503 `SERVICIO_NO_DISPONIBLE` con ms-socios detenido:** 9,5 s en el paso 21 y 12,23 s después de corregir F7 ("Medición nueva para F7", sección 4.3).
  - La decisión 0006 (Consecuencias, línea 73) dice "con el contenedor detenido, unos 3,5 s": es solo la suma de las esperas entre los cuatro intentos. B midió 7,5 s ([documento 09 de B](../b/09-servicios-caidos.md), sección 13.3).
  - El README y los Docs del pedido dicen ahora "entre 7 y 13 s" (F7). La diferencia con la 0006 y con los "unos 3,5 s" como tiempo total en archivos de otras se avisó el 15/11/2026 (sección 15).
- **409 `SOLAPAMIENTO` al crear la noche del recorrido 9 (37b): correcto.** Llegó mientras la noche anterior seguía PROGRAMADA, y `equipoComprometido` cuenta solo las PROGRAMADA (C.7).
- **403 `PROHIBIDO` al otorgar la habilitación (44):** el token era de `comision`, porque Keycloak conservó la sesión. Con el token de `instructor`, 201. No es un error del sistema.

## 12. Seguridad

No cambia ningún rol ni endpoint. Lo que se vio:

- **V4 d y la matriz (bloque 8b):** `socio.pleno` en `POST /api/equipos` recibe 403 `PROHIBIDO`, y la colección completa dio 28 de 28 pedidos en verde. Los tests no se contaron.
- **Los puertos:** el stack normal publica solo 8080 y 8180 (paso 6). Los tres servicios se alcanzan directo solo con el `docker-compose.override.yml` (8b, M5).
- **El cambio de usuario en Keycloak:** con una sesión abierta, Keycloak puede entrar con el usuario anterior. Se resolvió con ↻ en el paso 14, y con *Clear Cache*, *Get Access Token* y ↻ en el 44.

## 13. Pruebas

La prueba de esta tarea es la verificación misma: seguir el README desde un clon limpio. El resultado de cada paso está en la planilla (sección 4.2). Acá van el resumen por bloque, los dos recorridos del proceso C que no salieron completos, cómo se comprobó cada corrección y lo que no se probó.

### La corrida, bloque por bloque

| Bloque | Fecha | `develop` | Resultado | Lo que hay que saber |
|---|---|---|---|---|
| R · Requisitos | 13/11/2026 | `807d61a` | OK, R1 a R5 | Docker Compose v5.7.0; la planilla esperaba "Compose v2" |
| 1 a 3 · Clonar, compilar y stack normal | 13/11/2026 | `807d61a` | OK, pasos 1 a 10; el 4b no se corrió | Aparecieron F2 (1), F3 y F4 (8). Dos comandos se corrieron primero por error: `build-all.sh` en PowerShell (4) y el `up` en la copia de trabajo (5) |
| 4 · Proceso A y V9 | 13/11/2026 | `807d61a` | OK, pasos 11 a 21 | Aparecieron F6 (12), F15 (20) y F7 (21). El 503 tardó 9,5 s |
| 8b · Matriz de autorización | 14/11/2026 | `6f87ea9` | 28 de 28 pedidos en verde | Los tests no se contaron. Se siguió la planilla, no solo el README |
| 5 · Proceso B | 14/11/2026 | `6f87ea9` | OK, pasos 22 a 31 | Apareció F20 (22). F16 quedó confirmado (31). El traceId de la reevaluación repite la comprobación del [documento 10](10-proceso-b-e2e.md), sección 13 (25). Tres pedidos salieron antes de la pasada y pasaron al reenviarlos (3.2, 5.4 y 6.2) |
| 6 · Proceso C | 15/11/2026 | `6f87ea9` | OK, pasos 32 a 36 y 37a; **37b no verificado; 37c parcial** | Ver "Proceso C: recorridos 9 y 10" |
| 7 · Proceso D | 15/11/2026 | `6f87ea9` | OK, pasos 38 a 43 | Dos pedidos salieron antes de R20 y pasaron al reenviarlos (1.14 y 1.19.1) |
| 8 · Socios públicos | 15/11/2026 | `6f87ea9` | OK, paso 44; el 45 no se corrió | La primera corrida de `02-instructor` tomó el token de `comision` |
| 9 · Cierre | 15/11/2026 | `6f87ea9` | OK, pasos 46 y 47; el 48 no se corrió | — |

### Proceso C: recorridos 9 y 10

**Recorrido 9, el evento atrasado: no verificado, y no se repite** (paso 37b).

- **Qué pasó:** corrí la carpeta `06-manual-servicios-caidos/01-evento-atrasado` con el Runner por error. El daño y la reparación los frenó su script, y la noche quedó en CHARLA por la limpieza.
- **El 409 del Send fue el esperado.** Llegó mientras el Runner esperaba los 90 s de "La noche conserva", con la noche 3 todavía PROGRAMADA (sección 11).
- **Lo que faltaba en la colección:** el control contra el Runner en la creación de la noche y en la limpieza. Es F21, de B, avisado el 15/11/2026.
- **Dónde está verificado:** lo verificó B en el MR !71.
  - En el [documento 09 de B](../b/09-servicios-caidos.md), sección 13.3, fila 9, la noche siguió PROGRAMADA con el Dobson A, y ms-observaciones escribió "El equipo 3 volvió a estar operativo: no se quita de sus noches".
  - La regla es la [decisión 0029](../../decisiones/0029-evento-atrasado.md).
  - La prueban `ReasignacionServiceImplTest` (bloque "Evento atrasado (decisión 0029)") y `EventoEquipoNocheTest.unEventoAtrasadoDeUnEquipoReparadoNoCambiaLaNoche`, con PostgreSQL.

**Recorrido 10, el circuit breaker de ms-socios: parcial** (paso 37c).

- **Lo que se vio:**
  - 422 R8 con todo andando (1083 ms);
  - con ms-socios detenido, dos 503 y "CLOSED -> OPEN" a las 04:12:29 UTC;
  - el 503 siguiente, en 144 ms, sin reintentos;
  - "OPEN -> HALF_OPEN", con la llamada de las 04:14:13;
  - en el paso 6 de los Docs, 422 R8 en 265 ms.
- **Lo que no se vio:**
  - **El paso 5 de los Docs:** el 503 rápido con ms-socios ya levantado. En la tabla 4.7 de B es el paso 4. Pasaron más de 30 s antes de levantar ms-socios: la llamada de las 04:14:13 pasó el circuito a HALF_OPEN, y con ms-socios arriba salió 422 R8 (961 ms).
  - **"HALF_OPEN -> CLOSED".**
- **Dónde está la verificación de su dueña:** el documento 09 de B, sección 13.3 ("Recorrido 10, pedido por pedido").
  - **B tampoco vio** el paso 5 de los Docs ni "HALF_OPEN -> CLOSED", y lo dice ("Lo que no se vio", 13.3, y 13.4). Ese paso no lo vio nadie: va en la sección 17, como pendiente de B.
  - Los valores del circuito (A.7) y la línea del log los prueban `ClientesHttpConfigTest.elCircuitoTieneLosValoresDeA7` y `cadaCambioDeEstadoDelCircuitoSaleEnElLog`.

### Cómo se comprobó cada corrección

Las cuatro pruebas fueron el **15/11/2026, entre las 03:00 y las 04:20**, en la carpeta de trabajo (rama `docs/d-verificacion-hito-3`), no en el clon. Usé Bruno 4.3.0, con las colecciones A y B de esa carpeta.

| F | Commit | Qué se hizo | Resultado |
|---|---|---|---|
| F2 y F3 | `03c4374` | El bloque de bash del paso 6 de "Levantar", en Git Bash, con el stack normal | `{"status":"UP"}`, y 401 con `"codigo":"NO_AUTENTICADO"`. La parte de F2 sobre Git Bash en VS Code la respalda el paso R3 de la planilla (13/11/2026: se abre desde la terminal de VS Code, con ⌄ → Git Bash) |
| F4 | `6d53422` | "Un pedido suelto en Bruno", al pie de la letra, en una colección nueva fuera del repositorio. Los nombres de los campos, comparados con Bruno. El camino clic derecho → *Settings* → *Auth* en una carpeta | Ping 200 con `"servicio":"ms-observaciones"` y el `usuario` de `socio.pleno`. Los nombres coinciden (*Refresh Token URL* está en *Advanced Settings*). Salieron dos ajustes, que entraron en el mismo commit: *+ Add request* (o Ctrl+N) en lugar de *New Request*, y que Bruno no deja elegir la carpeta al crear la colección (la guarda en `Documentos\bruno`) |
| F6 y F7 | `193a2cc` | Con el demo levantado con el bloque del desfase: el `echo >>` y el `sed -i` en Git Bash, con `cat -A` después de cada uno; los Docs del pedido del 503; el 503 | Dos líneas separadas, y después solo `DESFASE_SEGUNDOS`. Los Docs muestran el texto nuevo. 503 `SERVICIO_NO_DISPONIBLE` en 12,23 s ("Medición nueva para F7", sección 4.3) |
| F15 y F20 | `ed2dea0` | Los Docs de las dos colecciones, el nombre del pedido de R8 y el Runner sobre `03-limpieza` del proceso A | El texto nuevo en los Docs y el nombre nuevo del pedido. `03-limpieza`, 3 de 3 en verde (404 `RESERVA_NO_ENCONTRADA`, porque no se había creado nada) |

Los dos pendientes de A (sección 4.4): la fila del README se probó con el bloque 8b. `docs/errores.md` no corre nada: sus referencias se comprobaron contra los archivos de la colección y contra `SocioControllerTest`.

### Lo que no se probó

- **El README corregido, entero, desde un clon limpio.** Cada corrección se probó por separado, en la carpeta de trabajo (tabla de arriba).
- **El texto nuevo de F2** (`JAVA_HOME`, Internet y el *Personal Access Token* de GitLab) no se puso a prueba con alguien que no lo tuviera configurado. En el paso 1, Windows ya tenía guardadas las credenciales.
- **El recorrido 9** del proceso C (37b). Del recorrido 10, **el paso 5 de los Docs y "HALF_OPEN -> CLOSED"** (37c).
- **Los pasos opcionales:** 4b (el `build-all` de PowerShell), 45 (los pasos a mano de socios públicos) y 48 (los tests de los cinco proyectos).
- **En el bloque 8b:** la cantidad de tests, y si en M9 hizo falta ↻ y qué `usuario` mostró el ping. Tampoco se siguió solo el README.
- **En el paso 14:** si hizo falta ↻ para `socio.inicial`.
- **Los tiempos** de la primera compilación y del primer `up` (pasos 4 y 5): no quedaron anotados.
- **La colección de APIs externas caídas:** no existe todavía (C; README, "Pruebas de punta a punta").

## 14. Configuración

No aplica: la tarea no cambia dependencias, parámetros, variables ni puertos.

**El entorno de la verificación** (planilla, R1 a R5 y la línea "Fecha"):

| Pieza | Versión o valor |
|---|---|
| Sistema | Windows |
| JDK | Java 21.0.11 |
| Docker Compose | v5.7.0 |
| Git | 2.55.0.windows.4, con Git Bash |
| Bruno | v4.3.0 |
| curl | 8.22.0 |
| Terminales | PowerShell 5.1 y Git Bash, en la terminal de VS Code |
| Clon | `C:\Users\Usuario\verificacion-hito-3\tpi-backend-2026-club-astronomico` |

**Archivos que la verificación crea en el clon y no se suben:**
- el `.env` de la raíz, copiado de `.env.example` (paso 2);
- el `.env` de cada colección de proceso: `proceso-a` (12), `proceso-b` (23), `proceso-c` (32) y `proceso-d` (38);
- `docker-compose.override.yml`, para la matriz (8b, M4).

## 15. Integración con el resto

- **Usa:**
  - el README;
  - las colecciones de las cuatro: los procesos A y B (míos), C (B), D, socios públicos y la matriz (A);
  - los documentos de sus dueñas, donde el README los enlaza;
  - las decisiones 0006, 0007, 0021, 0025 y 0029;
  - el plan 6.1 (el clonado por HTTPS) y 8.4 (la verificación por hito).
- **Ofrece:**
  - el README con F2, F3, F4, F6 y F7 corregidos y con la matriz de autorización;
  - `docs/errores.md` con los pedidos de la matriz;
  - las colecciones de los procesos A y B con los Docs al día (F15 y F20);
  - la evidencia de la verificación del Hito 3 (plan 8.4): la planilla 4.2 y la sección 13.
- **Los dos pendientes de A** (sección 4.4) están hechos.
- **Para otras, avisado el 15/11/2026, sin respuesta todavía:**

  | Dueña | Qué |
  |---|---|
  | B | F14, F17 y F21 (sección 4.3). Los "unos 3,5 s" como tiempo total del 503: la decisión 0006 (Consecuencias, línea 73), `docs/pruebas/proceso-c/06-manual-servicios-caidos/02-circuito/folder.yml:39` y su documento 09 (líneas 62 y 179). El paso 5 del recorrido 10, que no vio nadie (sección 13) |
  | A | F18 (sección 4.3). Los "unos 3,5 s" como tiempo total en su documento 07, línea 156 |
  | C | F19 (sección 4.3) |

- **No le corresponde** (sección 3): el código, las colecciones de otras, `.env.example`, `api-gateway/mvnw` y el plan 10.1.

## 16. Relación con el enunciado

- **README y despliegue desde un clon limpio:** la tarea comprueba que el README alcanza para levantar el sistema y correr las pruebas del Hito 3 desde un clon nuevo, y lo corrige donde no alcanzaba (F2, F3, F4, F6 y F7). No es el despliegue final en otra máquina (plan 8.2, etapa 12; sección 1).
- **Robustez:** la verificación vuelve a mostrar los servicios caídos con el sistema levantado: el 503 con ms-socios detenido (21), el evento que queda pendiente y se entrega al volver ms-observaciones (37a) y el circuito de ms-socios (37c). Lo que no se vio queda dicho (sección 13).
- **Seguridad:** V4 d y la matriz de autorización, con tokens reales de Keycloak (8b).
- **Trazabilidad:** V9 se sigue desde el README (19), y el traceId de una pasada de la reevaluación también (25).
- **Documentación técnica:** el documento deja la evidencia paso por paso y lo que quedó pendiente, con su dueña.

## 17. Limitaciones y pendientes

**Lo que pidieron otras dueñas durante la verificación:** los dos pendientes de A están hechos, y el pedido de B en la revisión del MR !78 (la fila "Pendiente" de la tabla "Estado" del README) también (sección 4.4).

**Los F que no entraron en esta tanda** (sección 4.3):

- **Del README:** F1, F5, F8, F9, F10, F11, F12 y F13.
  - La sección 4 planeaba corregir siempre F1, F8, F11 y F12, porque son un dato incorrecto o faltante (ver la nota "Al cerrar" de esa fila).
  - F13 es "Estado al 10/11/2026".
  - **Con F8 va cómo leer el traceId de V9:** el comando del Gateway devuelve todas las líneas de la corrida, una por reserva, y la de V9 es la última. El traceId es la parte antes del guion, entre corchetes, después del nombre del hilo (paso 19).
  - **Resuelto en el MR de `docs/d-pendientes-documentacion` ([documento 16](16-pendientes-documentacion.md)):** F1, F5, F8, F9, F10, F11, F12 y F13.
- **De mi colección:** F16 ("en cada pasada aparecen dos WARN de las noches"). La verificación lo confirmó (paso 31).

**Lo que no tiene F:**

- **Ctrl+S en la configuración de una colección o de una carpeta** modifica archivos del clon. No hace falta guardar.
- **Después de *Reset*, el Runner muestra la colección entera** ("Run 20 Requests"). Para correr una carpeta hay que usar clic derecho en la carpeta → *Run*.
- **Los volúmenes se llaman `club-astronomico…` sin importar la carpeta.** Otro clon reusa la base vieja si antes no se hace `down -v` (sección 4.2, "Antes de clonar").

**Avisos a otras dueñas, sin respuesta** (avisado el 15/11/2026; detalle en la sección 15):

| Dueña | Qué |
|---|---|
| B | F14, F17 y F21. Los "unos 3,5 s" como tiempo total del 503 en la 0006, en la colección del proceso C y en su documento 09. El paso 5 del recorrido 10, que no vio nadie (sección 13) |
| A | F18. Los "unos 3,5 s" de su documento 07 |
| C | F19 |

**Lo que el documento 13 dejó para esta verificación** (su sección 17):

- **Seguir "Levantar el sistema desde un clon limpio" tal como está escrito:** hecho, con los bloques 1 a 3.
- **Comprobar en GitLab las anclas con tilde:** hecho. Hoy el README tiene una sola, `#documentación`, y llevó a su sección (paso 47). Las otras tres que nombraba el documento 13 ya no existen como enlaces.
- **Correr las colecciones y comparar con el resumen del README:** hecho (sección 13).
- **Actualizar "Estado al…" y la fila 26 del plan 10.1:** pendiente. "Estado al…" es F13. La fila 26 es de todas y depende de la etapa 12 (sección 3).

**Riesgos conocidos:**

- **El README corregido no se volvió a recorrer entero desde un clon limpio.** Cada corrección se probó por separado (sección 13).
- **La verificación corrió sobre dos versiones de `develop`:** `807d61a` para los bloques R a 4, y `6f87ea9` para 8b y 5 a 9. El encabezado sigue diciendo `807d61a`, porque es la base del plan.
- **El recorrido 9 del proceso C no se verificó acá,** y el paso 5 del recorrido 10 no lo vio nadie. Lo que los respalda es lo de B (sección 13).
