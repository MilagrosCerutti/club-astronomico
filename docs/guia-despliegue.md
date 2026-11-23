# Guía de despliegue y pruebas por proceso · Club Astronómico

Al 23/11/2026 · Valentina Bolaño (D)

## Cómo usar esta guía

Todas hacen primero la **parte común** (levantar el sistema, el perfil `demo` y los tokens), y después la sección de su proceso. Cada proceso se prueba con su colección de Bruno contra el perfil `demo`, siempre por el Gateway (`localhost:8080`).

| Proceso | Qué hace | Lo programó | Líder de la colección | Recorrido escrito por |
| --- | --- | --- | --- | --- |
| A · Crear una reserva | Valida socio, equipo y cielo, y crea la reserva | D (Valentina) | D | C (María Trinidad) |
| B · Reevaluación horaria | La tarea programada que revisa las reservas cada hora | D (Valentina) | D | A (Trinidad) |
| C · Cierre y reasignación | Cierra sesiones y reubica reservas de equipos rotos | B (Milagros) | B | D (Valentina) |
| D · Noches públicas | Noches con visitantes, lista de espera, R19 y R20 | A (Trinidad) | A | B (Milagros) |

C (María Trinidad) programó la factibilidad, Horizons, Open-Meteo, WireMock y el Gateway: aparece en los cuatro procesos. Las instrucciones finas de B, C y D (los bloques de cada configuración) están en la pestaña *Docs* de cada colección en Bruno y en el documento de su líder. Esta guía dice qué se hace y qué tiene que salir.

Regla de oro: **una colección por vez**, y entre colecciones, `down -v` cuando la tabla de la parte común lo pide.

## Los códigos que aparecen en Bruno

Cada respuesta trae un **código HTTP** de tres cifras. La primera cifra dice de quién es el problema: **2xx** salió bien, **4xx** el pedido tiene algo mal (lo arregla quien lo manda) y **5xx** falló el servidor. Un 2xx no es un error: es lo que buscamos casi siempre. Ojo: no existe el 224; el que se confunde es el **422**.

| HTTP | Nombre | Qué significa en nuestro sistema | Ejemplo en las colecciones |
| --- | --- | --- | --- |
| 200 | OK | Salió bien y devuelve datos: un `GET`, una cancelación, un cierre o una reparación | Ping, cancelar una reserva (`CANCELADA`), reparar un equipo (`OPERATIVO`) |
| 201 | Created | Salió bien y **creó** algo nuevo en la base | Crear una reserva (`CONFIRMADA` o `CONDICIONAL`), una noche, una inscripción, un daño |
| 400 | Bad Request | El cuerpo o los parámetros están mal formados: falta un campo, un tipo equivocado, el inicio después del fin. Trae `errores: [{campo, mensaje}]` | `codigo` `VALIDACION` |
| 401 | Unauthorized | No hay token, venció (dura 5 minutos) o es de otro realm. Quiere decir "no sé quién sos" | `NO_AUTENTICADO`, en `04-sin-token` |
| 403 | Forbidden | El token es válido, pero tu rol no puede hacer eso, o el recurso es de otra persona. Quiere decir "sé quién sos y no podés" | `PROHIBIDO`: un socio que da de alta un equipo (V4 d) |
| 404 | Not Found | Lo que se pide no existe | `RESERVA_NO_ENCONTRADA`; en las limpiezas significa "no había nada que cancelar" y es esperado |
| 409 | Conflict | Choca con el estado actual de los datos: algo ya ocupado, repetido o en un estado que no permite esa acción | `SOLAPAMIENTO`, `TRANSICION_INVALIDA`, `INSCRIPCION_DUPLICADA`, `MODIFICACION_CONCURRENTE` |
| 422 | Unprocessable Entity | El pedido está bien escrito, pero **viola una regla del negocio** (R1 a R20). Trae `regla` | `R1_SOCIO_NO_HABILITADO`, `R2_CUPO_AGOTADO`, `R8_ALTURA_MINIMA`, `R18_NOCHE_INVALIDA` |
| 500 | Internal Server Error | Un error nuestro que nadie previó. En las pruebas **nunca** debería salir | `ERROR_INTERNO` |
| 503 | Service Unavailable | Otro servicio no responde después de los reintentos, o el circuit breaker está abierto. Lo usamos a propósito al apagar un servicio | `SERVICIO_NO_DISPONIBLE` |

**La diferencia entre 400, 409 y 422** es la pregunta que más cae: 400 es "el pedido está mal escrito", 409 es "está bien escrito pero choca con otra cosa que ya existe" y 422 es "está bien escrito pero una regla del club no lo permite".

### El cuerpo de un error

Todo error viene como **ProblemDetail**, siempre con la misma forma. Bruno controla el número HTTP y el `codigo`:

```json
{
  "type": "https://club-astronomico.local/errores/regla-negocio",
  "title": "Regla de negocio violada",
  "status": 422,
  "detail": "Marte queda por debajo de 25° entre las 04:30 y las 05:00 UTC",
  "instance": "/api/reservas",
  "codigo": "R8_ALTURA_MINIMA",
  "regla": "R8"
}
```

- `status` repite el número HTTP; `detail` explica en castellano; `codigo` es el que se compara en los tests; `regla` aparece solo en los 422.
- El catálogo completo, con cada `codigo`, quién lo responde y qué test lo prueba, está en `docs/errores.md`.

### Lo que no es un código de error

En las respuestas 200 y 201 aparecen palabras en mayúsculas que **no son errores**: son el estado de la reserva, del equipo o de la noche.

- **Estados de la reserva:** `CONFIRMADA` (cielo, clima y equipo verificados), `CONDICIONAL` (se creó, pero falta verificar algo, por ejemplo el pronóstico), `REACOMODO_PENDIENTE` (su equipo se rompió y espera otro), `CANCELADA` y `FINALIZADA` (la sesión se cerró).
- **Motivos de cancelación:** `SOCIO`, `CLIMA`, `NO_VIABLE`, `EQUIPO_NO_DISPONIBLE`.
- **Advertencias:** `RIESGO_ROCIO`, `CLIMA_DESFAVORABLE`, `CIELO_SIN_VERIFICAR`, `CLIMA_SIN_VERIFICAR`, `ESTADO_NO_CONFIRMADO`.
- **Estados del equipo:** `OPERATIVO`, `EN_MANTENIMIENTO`, `FUERA_DE_SERVICIO`.
- **Estados de la noche:** `PROGRAMADA`, `CHARLA`, `FINALIZADA`. **De la inscripción:** `CONFIRMADA`, `EN_ESPERA`, `CANCELADA`.

## Parte común 1 · Levantar el sistema desde un clon limpio

Al terminar esta parte quedan seis contenedores `(healthy)` y el Gateway responde en `localhost:8080`. Los comandos van en PowerShell; donde cambia en Git Bash, está al lado.

### Paso 0 · Requisitos

Revisan que la máquina tenga todo; no instalan nada.

| Comando | Qué tiene que salir | Por qué importa |
| --- | --- | --- |
| `java -version` | Versión **21** | Se compila en tu máquina; los Dockerfile solo copian el JAR |
| `docker compose version` | Compose v2 (sin guion) | Docker Desktop tiene que estar abierto |
| `git --version` | Cualquier versión | Para clonar |

Además: **Bruno 4.3** (las colecciones no se abren en Postman) e Internet para la primera compilación.

### Paso 1 · Clonar y pasar a `develop`

```powershell
git clone <url-del-repositorio>
cd tpi-backend-2026-club-astronomico
git switch develop
```

Baja el repositorio y se para en la rama donde está todo lo integrado. Por HTTPS, GitLab pide tu usuario y un *Personal Access Token* con `read_repository`.

### Paso 2 · Crear el `.env`

```powershell
Copy-Item .env.example .env        # Git Bash: cp .env.example .env
```

El `.env` tiene las contraseñas de PostgreSQL y el secreto de `club-servicio`. Nunca se sube; los valores de ejemplo sirven tal cual para desarrollo. Sin él, el `up` falla con `required variable POSTGRES_PASSWORD is missing`.

### Paso 3 · Compilar

```bash
./scripts/build-all.sh             # en Git Bash
```

Instala `club-commons` en tu `.m2` (con sus tests) y empaqueta el Gateway y los tres servicios sin tests. La primera vez tarda varios minutos porque baja las dependencias. En PowerShell se usa el bloque equivalente del README, paso 3; **no** escribas `bash scripts/build-all.sh` en PowerShell, porque abre el bash de WSL, que no tiene tu Java.

### Paso 4 · Levantar

```powershell
docker compose up --build -d
```

Arma las imágenes con los JAR del paso 3 y arranca los contenedores en segundo plano (`-d`). El orden lo resuelven los healthchecks: primero `postgres`, después `keycloak` (importa el realm `club` con los diez usuarios) y al final el Gateway y los servicios.

### Paso 5 · Comprobar que todo está healthy

```powershell
docker compose ps
```

Los seis contenedores (`postgres`, `keycloak`, `api-gateway`, `ms-socios`, `ms-equipamiento`, `ms-observaciones`) tienen que decir `(healthy)`. Si uno dice `(unhealthy)` o se reinicia: `docker compose logs -f <servicio>`.

### Paso 6 · Prueba rápida por el Gateway

```powershell
curl.exe -s http://localhost:8080/actuator/health      # {"status":"UP"}
curl.exe -i http://localhost:8080/api/reservas/ping    # 401 con "codigo":"NO_AUTENTICADO"
```

El primero dice que el Gateway está vivo. El segundo **tiene** que dar 401: demuestra que el Gateway exige token. En PowerShell va `curl.exe`, porque `curl` es otro comando.

### Apagar

| Comando | Qué hace |
| --- | --- |
| `docker compose down` | Apaga y conserva la base |
| `docker compose down -v` | Apaga y **borra** el volumen: base y realm vuelven a cargarse de cero, y los tokens viejos dejan de servir |

Si trajiste cambios que tocan un `pom.xml` o `club-commons`, repetí el paso 3 antes del `up --build`: el `--build` solo copia el JAR que ya está en `target/`.

## Parte común 2 · Perfil demo, tokens y usuarios

Las colecciones no se corren contra el stack normal sino contra el **perfil `demo`**, que hace que las pruebas no dependan del clima real ni de la hora.

### Qué cambia el perfil demo

| Pieza | Qué hace | Para qué sirve |
| --- | --- | --- |
| WireMock | Un contenedor que responde como Horizons y Open-Meteo con respuestas guardadas | El cielo y el clima son siempre los mismos |
| Reloj desplazado | ms-observaciones suma `DEMO_DESFASERELOJ` a la hora real (por defecto `PT25H`) | Se puede "viajar en el tiempo" para llegar al turno de las respuestas guardadas o a las 24 h antes |
| Cron rápido | La reevaluación corre cada minuto, no cada hora | El proceso B se ve en minutos |
| Cupo chico | 2 visitantes por equipo en las noches | La lista de espera del proceso D aparece enseguida |
| Una línea por pedido | Logs en DEBUG en los cuatro contenedores | Se sigue un pedido por su traceId (V9) |

Se levanta siempre con **los dos archivos**, y todos los comandos del demo llevan los mismos dos `-f`:

```powershell
docker compose -f docker-compose.yml -f docker-compose.demo.yml up --build -d
docker compose -f docker-compose.yml -f docker-compose.demo.yml ps
docker compose -f docker-compose.yml -f docker-compose.demo.yml down -v
```

- El demo es **otro proyecto de Docker** (`club-astronomico-demo`), con su propia base. Son **siete** contenedores `(healthy)`: los seis de antes más `wiremock`.
- **No se pueden levantar los dos stacks a la vez** (los dos usan 8080 y 8180): antes, `docker compose down` del normal.
- Cada colección trae su propio bloque para levantar el demo, que calcula el desfase del reloj y escribe el `.env` de la colección. Ese bloque se corre **desde la raíz del repositorio**.
- Las respuestas guardadas son del **20/10/2026, de 08:30 a 09:30 UTC**: solo un turno en ese horario puede quedar CONFIRMADO; cualquier otro sale CONDICIONAL.

### Antes de cada colección

| Colección | Antes de empezar | Para repetirla |
| --- | --- | --- |
| Proceso A | `down -v` solo si antes se corrió otra colección | Sin `down -v`, si se corrieron las tres limpiezas |
| Proceso B | `down -v` (su "Arranque desde cero") | Desde cero |
| Proceso C | `down -v` si ya se corrió esta o la del A | Siempre con `down -v` |
| Proceso D | `down -v` (su "Arranque desde cero") | Sin `down -v`, si llegó al reinicio `cierre` y se corrió `03-limpieza` |

Después de cada `down -v` hay que **pedir de nuevo todos los tokens**: Keycloak reimporta el realm con claves nuevas.

### Tokens en Bruno

Los usuarios entran con OAuth 2.0 *Authorization Code* con PKCE, por el cliente `club-web`. Las colecciones ya traen la configuración; vos solo pedís el token.

1. *Open Collection* sobre la carpeta de la colección (por ejemplo `docs/pruebas/proceso-a/`) y elegir el entorno `demo`.
2. Clic en el nombre de la colección → pestaña *Auth* → *Get Access Token*. Se abre el login de Keycloak.
3. Entrar con el usuario que pide la colección y la contraseña `club123`.
4. Las subcarpetas con otro usuario piden su propio login cuando el *Runner* llega a ellas. Si Keycloak deja fijo el usuario anterior, tocar ↻ (*Restart login*) y escribir el nuevo.

- El token dura **5 minutos**: si un pedido da 401 de golpe, pedí otro.
- Cada subcarpeta empieza con un **ping** que controla quién es el dueño del token. Si falla el ping, el problema es el token, no la regla.
- El *Runner* de una carpeta **no entra a sus subcarpetas**: cada subcarpeta se corre aparte, en el orden que dice su colección.

### Usuarios de prueba

Contraseña de todos: `club123`. Todos tienen además el rol VISITANTE.

| Usuario | Rol | Datos en ms-socios | Sirve para |
| --- | --- | --- | --- |
| `socio.inicial` | SOCIO | INICIAL, cuota al día, BASICA | Cupo semanal de 1 (R2) |
| `socio.pleno` | SOCIO | PLENO, cuota al día, BASICA | El caso normal |
| `socio.investigador` | SOCIO | INVESTIGADOR, AVANZADA | Telescopio principal (R3) |
| `socio.moroso` | SOCIO | PLENO, cuota atrasada | R1 (422) |
| `socio.suspendido` | SOCIO | Suspendido 30 días | R1 (422) |
| `socio.inactivo` | SOCIO | INACTIVO | R1 (422) |
| `instructor` | INSTRUCTOR | No es socio | Gestión, cierre, noches, romper y reparar equipos |
| `instructor2` | INSTRUCTOR | No es socio | Instructor superpuesto (R18) |
| `comision` | COMISION | No es socio | ABM de socios |
| `visitante` | VISITANTE | No es socio | Noches públicas |

### Equipos y catálogo

| id | Equipo | Aptitud | Habilitación |
| --- | --- | --- | --- |
| 1 | Telescopio principal 300 mm | AMBAS | AVANZADA |
| 2 | Refractor 80 mm | PLANETARIA | BASICA |
| 3 | Dobson 200 mm A | CIELO\_PROFUNDO | BASICA |
| 4 | Dobson 200 mm B | CIELO\_PROFUNDO | BASICA |
| 5 | Cámara de astrofotografía | CIELO\_PROFUNDO | AVANZADA |

Objetos 1 a 4 (Horizons): Luna, Marte, Júpiter y Saturno. Objetos 5 a 9 (catálogo): M31, M42, M8, M13 y M104. Sitio 1: el del club.

## Proceso A · Crear una reserva

Colección `docs/pruebas/proceso-a/` (líder D). Prueba los cinco resultados del Hito 1 y los rechazos por el socio (R1, R2, R3) y por el equipo (R5). Usuario principal: `socio.pleno`.

**Qué pasa por dentro al crear una reserva:** el Gateway valida el token y pasa el pedido a ms-observaciones; este le pregunta a ms-socios si el socio puede reservar (R1, R2, R3) y a ms-equipamiento si el equipo sirve (R5); controla la anticipación (R13) y que no se pise con otra reserva (R17); y evalúa el cielo con Horizons (R8, R9, R10) y el clima con Open-Meteo (R11). Si todo da bien, CONFIRMADA; si algo no se pudo verificar, CONDICIONAL.

### 1 · Levantar el demo con el reloj en el 18/10/2026

El turno que confirma es el del 20/10/2026 a las 08:30 UTC. El bloque mueve el reloj de ms-observaciones al 18/10 a las 08:30, así el turno queda a 2 días. Desde la raíz del repositorio (si corriste otra colección antes, primero `down -v` del demo):

```powershell
$env:DEMO_HORIZONS_URL = $null; $env:DEMO_OPENMETEO_URL = $null
$segundos = [long]([datetimeoffset]'2026-10-18T08:30:00Z' - [datetimeoffset]::UtcNow).TotalSeconds
$env:DEMO_DESFASERELOJ = "PT${segundos}S"
Set-Content -Path docs/pruebas/proceso-a/.env -Value "DESFASE_SEGUNDOS=$segundos" -Encoding ascii
docker compose -f docker-compose.yml -f docker-compose.demo.yml up --build -d
```

- Línea 1: borra escenarios de WireMock que hayan quedado (sin ellos, WireMock usa `despejado`).
- Líneas 2 y 3: calculan cuántos segundos hay que restarle al reloj (da negativo) y se los pasan a Docker.
- Línea 4: guarda el mismo número en el `.env` de la colección, para que Bruno calcule los demás turnos.
- Línea 5: levanta el demo. Esperar los **siete** `(healthy)`.

### 2 · Token y orden de corridas

Pedir solo el token de la colección, como `socio.pleno`. Después, **ocho corridas del *Runner*, en este orden:**

1. `00-preparacion`
2. `01-hito-1`
3. `01-hito-1/05-r1-socio-moroso` (pide login de `socio.moroso`)
4. `01-hito-1/07-r2-socio-inicial` (pide login de `socio.inicial`)
5. `01-hito-1/09-r5-equipo-no-operativo` (pide login de `instructor`)
6. `03-limpieza`
7. `03-limpieza/04-socio-inicial`
8. `03-limpieza/06-instructor-repara`

### 3 · Qué tiene que salir

| Carpeta | Pedido | Resultado esperado | Por qué |
| --- | --- | --- | --- |
| `00-preparacion` | Ping, catálogo, equipos | 200 | El token es de `socio.pleno` y los ids existen |
| `00-preparacion` | Pedido sin token | 401 `NO_AUTENTICADO` | El Gateway exige token |
| `01-hito-1` | Marte con el Refractor (2) en el turno fijo | 201 **CONFIRMADA** | Cielo y clima de WireMock dan FACTIBLE |
| `01-hito-1` | Marte con el Refractor a +20 días | 201 **CONDICIONAL** | No hay pronóstico tan lejos: falta verificar el clima |
| `01-hito-1` | M31 (5) con el Dobson A (3) a +3 días | 422 `R8_ALTURA_MINIMA` | Desde Buenos Aires M31 nunca sube más de unos 14°; el mínimo es 25° |
| `01-hito-1` | Mismo turno y equipo que la CONFIRMADA | 409 `SOLAPAMIENTO` | R17: el equipo ya está reservado |
| `01-hito-1` | Telescopio principal con habilitación BASICA | 422 `R3_SIN_HABILITACION` | El equipo pide AVANZADA |
| `01-hito-1` | M31 (cielo profundo) con el Refractor (planetario) | 422 `R5_EQUIPO_NO_APTO` | El equipo no sirve para ese tipo de objeto |
| `05-r1-socio-moroso` | Reserva con la cuota atrasada | 422 `R1_SOCIO_NO_HABILITADO` | R1: no puede reservar |
| `07-r2-socio-inicial` | Primera reserva, y otra en la misma semana | 201 y después 422 `R2_CUPO_AGOTADO` | INICIAL tiene cupo de 1 por semana |
| `09-r5-equipo-no-operativo` | `instructor` rompe el Dobson B (4) | 201 `FUERA_DE_SERVICIO` | Se registra el daño |
| `09-r5-equipo-no-operativo` | `socio.pleno` reserva M31 con el Dobson B | 422 `R5_EQUIPO_NO_OPERATIVO` | El equipo está roto |
| `09-r5-equipo-no-operativo` | `instructor` lo repara | 200 `OPERATIVO` | Vuelve a servicio |
| `03-limpieza` | Cancela lo creado | 200 `CANCELADA`, o 404 `RESERVA_NO_ENCONTRADA` | El 404 es "nada que cancelar" (el 422 no creó reserva) |
| `04-socio-inicial` | Cancela la reserva de R2 | 200 `CANCELADA`, o 404 | Ídem |
| `06-instructor-repara` | Repara el Dobson B por las dudas | 409 `TRANSICION_INVALIDA` (lo normal) o 200 | 409 porque ya estaba OPERATIVO |

Si una corrida se cortó con el Dobson B roto, la siguiente frena en `00-preparacion/03-equipos`: correr `03-limpieza/06-instructor-repara` y empezar de nuevo.

### 4 · El 503, a mano

Demuestra qué pasa si ms-socios se cae: ms-observaciones reintenta cuatro veces y responde 503.

```powershell
docker compose -f docker-compose.yml -f docker-compose.demo.yml stop ms-socios
Add-Content -Path docs/pruebas/proceso-a/.env -Value "SOCIOS_DETENIDO=si" -Encoding ascii
```

- Enviar el pedido de `02-manual` → **503 `SERVICIO_NO_DISPONIBLE`**, que tarda entre 7 y 13 s por los reintentos.
- Volver a dejarlo como estaba:

```powershell
docker compose -f docker-compose.yml -f docker-compose.demo.yml start ms-socios
Set-Content -Path docs/pruebas/proceso-a/.env -Value (Get-Content docs/pruebas/proceso-a/.env | Where-Object { $_ -ne "SOCIOS_DETENIDO=si" }) -Encoding ascii
```

### 5 · V9: el mismo traceId en los cuatro contenedores

1. Enviar `02-manual/02-v9-traceid.yml` → 422 `R8_ALTURA_MINIMA` (no crea nada).
2. Buscar el traceId en el Gateway: `docker compose -f docker-compose.yml -f docker-compose.demo.yml logs api-gateway | Select-String "Route matched: reservas"`. Son los 32 caracteres entre corchetes, en la última línea.
3. Buscarlo en todos: `docker compose -f docker-compose.yml -f docker-compose.demo.yml logs | Select-String <traceId>`. Tiene que aparecer en `api-gateway`, `ms-observaciones`, `ms-equipamiento` y `ms-socios`.

## Proceso B · Reevaluación horaria

Colección `docs/pruebas/proceso-b/` (líder D). Prueba seis criterios de la tarea programada que revisa las reservas, más V7 (cierre automático). Instrucciones finas: la pestaña *Docs* de la colección y de cada pedido, y el documento 10 de D.

**Qué hace el proceso:** cada hora (en el demo, cada minuto, en el segundo 0) ms-observaciones recorre las reservas futuras. Vuelve a pedir el pronóstico: si llega y es bueno, una CONDICIONAL pasa a CONFIRMADA; si es malo a más de 24 h, solo advierte; si es malo a 24 h o menos, cancela sin penalidad (R14). Si Open-Meteo no responde, nunca cancela: marca `ESTADO_NO_CONFIRMADO`. Además cancela las `REACOMODO_PENDIENTE` cuyo turno llegó y cierra las sesiones que nadie cerró 24 h después.

### La idea de esta colección

Todas las reservas son la misma: **Marte con el Refractor (2), de `socio.pleno`, en el turno fijo del 20/10/2026 08:30 UTC**. Lo que cambia en cada criterio es dónde está el reloj de ms-observaciones y qué responde WireMock. Para eso se **reinicia solo ms-observaciones** con una "configuración":

| Configuración | Reloj de ms-observaciones | Turno | Open-Meteo responde |
| --- | --- | --- | --- |
| `base` | 18/10 08:30 UTC | a 48 h | despejado |
| `fuera-de-alcance` | 18/10 08:30 UTC | a 48 h | sin pronóstico para esa fecha |
| `nublado-48h` | 18/10 08:30 UTC | a 48 h | nublado |
| `nublado-20h` | 19/10 12:30 UTC | a 20 h | nublado |
| `caido-20h` | 19/10 12:30 UTC | a 20 h | no responde (host inexistente) |
| `turno-empezado` | 20/10 08:45 UTC | empezó hace 15 min | despejado |
| `cierre` | 21/10 10:00 UTC | terminó hace 24 h 30 min | despejado |

### 1 · Arranque desde cero

1. `docker compose -f docker-compose.yml -f docker-compose.demo.yml down -v`, compilar (parte común, paso 3) y `docker compose -f docker-compose.yml -f docker-compose.demo.yml up --build -d`. Esperar los siete `(healthy)`.
2. Correr el bloque de la configuración `base`, desde la raíz del repositorio:

```powershell
$configuracion = 'base'
$reloj = '2026-10-18T08:30:00Z'
$env:DEMO_HORIZONS_URL = 'http://wiremock:8080/horizons/despejado'
$env:DEMO_OPENMETEO_URL = 'http://wiremock:8080/open-meteo/despejado'
$segundos = [long]([datetimeoffset]$reloj - [datetimeoffset]::UtcNow).TotalSeconds
$env:DEMO_DESFASERELOJ = "PT${segundos}S"
Set-Content -Path docs/pruebas/proceso-b/.env -Value "DESFASE_SEGUNDOS=$segundos", "CONFIGURACION=$configuracion" -Encoding ascii
docker compose -f docker-compose.yml -f docker-compose.demo.yml up -d --no-deps --force-recreate ms-observaciones
```

- Fija el reloj y los dos escenarios de WireMock, y escribe el `.env` de la colección con el desfase y el nombre de la configuración.
- La última línea vuelve a crear **solo** ms-observaciones: `--no-deps` no toca los demás y `--force-recreate` lo recrea aunque nada cambie (así se vacía la caché de Open-Meteo). No recompila.
- Los bloques de las otras configuraciones están en los *Docs* del pedido que los necesita. Algunos son de **"mismo reloj"**: cambian el escenario sin mover el reloj.

3. En Bruno, *Open Collection* sobre `docs/pruebas/proceso-b/`, entorno `demo`, token de la colección como `socio.pleno`.
4. Correr `00-preparacion`.

**Después de cada reinicio:** esperar que ms-observaciones diga `(healthy)` (`docker compose -f docker-compose.yml -f docker-compose.demo.yml ps ms-observaciones`) y después un minuto para que pase la reevaluación. Un pedido antes del `(healthy)` da **503 `SERVICIO_NO_DISPONIBLE` del Gateway**: es normal; esperá y reenviá el pedido, **sin** volver a correr el bloque.

### 2 · Orden y qué tiene que salir

Cada criterio se corre **pedido por pedido con *Send***, porque en el medio hay que reiniciar ms-observaciones. Si un pedido necesita otra configuración, su script lo frena y dice cuál.

| # | Criterio | Pasos | Resultado esperado |
| --- | --- | --- | --- |
| 0 | `00-preparacion` | Ping, catálogo, equipos, turno libre | 200 en todos |
| 1 | CONDICIONAL → CONFIRMADA | 1.1 con `fuera-de-alcance` → reinicio `base` (mismo reloj) → 1.2 → 1.3 | 1.1: 201 **CONDICIONAL** (veredicto `CLIMA_FUERA_DE_ALCANCE`). 1.2: 200 **CONFIRMADA**, aviso "Tu reserva quedó confirmada". 1.3: 200 `CANCELADA` motivo `SOCIO` (libera el turno) |
| 2 | Clima malo a más de 24 h | 2.1 con `base` → reinicio `nublado-48h` (mismo reloj) → 2.2 → 2.3 | 2.1: 201 CONFIRMADA. 2.2: 200, **sigue CONFIRMADA** con advertencia `CLIMA_DESFAVORABLE` y evaluación NO\_FACTIBLE por R11. 2.3: 200 `CANCELADA` |
| 3 | Clima malo a 24 h o menos (R14) | 3.1 con `base` → reinicio `nublado-20h` (reloj nuevo) → 3.2 → 3.3 | 3.1: 201 CONFIRMADA. 3.2: 200 **CANCELADA motivo `CLIMA`**, aviso "se canceló sin penalidad". 3.3: 404 (ya estaba libre) |
| 4 | Open-Meteo caído | 4.1 con `base` → reinicio `caido-20h` → 4.2 → esperar un minuto → 4.3 → 4.4 | 4.1: 201 CONFIRMADA. 4.2: 200, **sigue CONFIRMADA** con `ESTADO_NO_CONFIRMADO` (nunca se cancela por falta de datos). 4.3: igual y **sin aviso nuevo**. 4.4: 200 `CANCELADA` |
| 5 | Reacomodo vencido | 5.1 con `base` → detener ms-socios → `02-instructor-rompe` → 5.3 → reinicio `turno-empezado` → 5.4 → levantar ms-socios → 5.5 → `06-instructor-repara` | 5.1: 201. Rotura: 201 `FUERA_DE_SERVICIO`. 5.3 (hasta 2 min): 200 **`REACOMODO_PENDIENTE`**. 5.4: 200 **CANCELADA motivo `EQUIPO_NO_DISPONIBLE`**. 5.5: 200. Reparación: 200 `OPERATIVO` |
| 6 | V7 · Cierre automático | Bloque `base` y el que escribe `proceso-a/.env` → `01-hito-1/01-confirmada` de la colección A (sin su limpieza) → 6.1 → reinicio `cierre` → 6.2 | 6.1: 200, CONFIRMADA sin cerrar. 6.2: 200 **FINALIZADA**, `cierreAutomatico: true`, sin horas ni inasistencia |
| 7 | `03-limpieza` | Cuatro pedidos sueltos y `05-instructor-repara` | 200 o 404 ("nada que cancelar"); reparar da 409 `TRANSICION_INVALIDA` si ya estaba OPERATIVO |

**Por qué se detiene ms-socios en el criterio 5:** sin ms-socios, la reasignación no puede saber si `socio.pleno` puede usar el único equivalente (el principal, que pide AVANZADA), y deja la reserva en `REACOMODO_PENDIENTE`. Con ms-socios andando se cancelaría enseguida. Para detenerlo:

```powershell
docker compose -f docker-compose.yml -f docker-compose.demo.yml stop ms-socios
Add-Content -Path docs/pruebas/proceso-b/.env -Value "SOCIOS_DETENIDO=si" -Encoding ascii
```

### 3 · Ver el resultado en el log

La reevaluación no responde a un pedido: escribe una línea de aviso en el log. Con el id que muestra el pedido que creó la reserva:

```powershell
[Console]::OutputEncoding = [System.Text.Encoding]::UTF8
$id = 7
docker compose -f docker-compose.yml -f docker-compose.demo.yml logs ms-observaciones | Select-String "sobre la reserva ${id}:"
```

- La primera línea arregla los acentos en PowerShell (sin ella, la `ó` se ve como `├│`).
- El hilo `scheduling-1` muestra que la escribió la tarea programada, no un pedido. La hora del log es la **real**; las fechas del JSON son las del reloj desplazado.
- **Buscá la línea antes del siguiente reinicio:** el contenedor nuevo empieza con el log vacío.
- `02-manual/01-traceid-reevaluacion` (entre 1.2 y 1.3) muestra que una pasada lleva el mismo traceId en ms-observaciones y en ms-equipamiento.

## Proceso C · Cierre y reasignación

Colección `docs/pruebas/proceso-c/` (líder B). Prueba diez recorridos: cierre de sesión, inasistencias, reasignación cuando se rompe un equipo (V5), suspensión por tres inasistencias (V6), R20 en las noches y servicios caídos. Instrucciones finas: *Docs* de la colección y documentos 08 y 09 de B.

**Qué hace el proceso:** al terminar una sesión, el socio (o el instructor) la **cierra**: la reserva pasa a FINALIZADA, las horas se suman al equipo en ms-equipamiento y, si no asistió, se registra una inasistencia en ms-socios (tres en 90 días suspenden 30 días, R4). Cuando un equipo queda FUERA\_DE\_SERVICIO, ms-equipamiento avisa a ms-observaciones con un evento, y este **reasigna** sus reservas futuras a un equipo equivalente libre que el socio pueda usar; si no hay, la cancela con `EQUIPO_NO_DISPONIBLE` (R16). Si el equipo estaba en una noche, la noche lo pierde (R20).

### 1 · Levantar el demo con el reloj 25 h adelante

Este proceso no usa la fecha fija de WireMock (las reservas quedan CONDICIONALES): usa el reloj **25 h adelante**. Con el demo apagado (`down -v` si ya se corrió esta colección o la del A), desde la raíz:

```powershell
$segundos = 90000
$env:DEMO_DESFASERELOJ = "PT${segundos}S"
Set-Content -Path docs/pruebas/proceso-c/.env -Value "DESFASE_SEGUNDOS=$segundos" -Encoding ascii
docker compose -f docker-compose.yml -f docker-compose.demo.yml up --build -d
```

Se fija explícito aunque `PT25H` sea el valor por defecto, por si quedó en la terminal el desfase negativo del proceso A. Esperar los siete `(healthy)`.

### 2 · Usuarios

El token de la colección es de **`instructor`**. Las subcarpetas piden `socio.pleno`, `socio.investigador`, `socio.inicial` o `comision`. En Bruno 4.3, al hacer clic derecho → Run, usar siempre **Run** y nunca *Recursive Run*.

### 3 · Fase A: reasignación

Varios pedidos esperan **90 s** antes de salir: la reasignación llega con el próximo minuto del evento o de la reevaluación.

| # | Carpeta | Qué tiene que salir |
| --- | --- | --- |
| 1 | `00-preparacion` | Ping 200, equipos 1 a 4 operativos 200, sin token 401 `NO_AUTENTICADO` |
| 2 | `01-v5-danio-directo/01-pleno` | M42 con el Dobson A, día +3: 201 CONDICIONAL |
| 3 | `01-v5-danio-directo/02-investigador` | M42 con el Dobson A, una hora después: 201 CONDICIONAL |
| 4 | `01-v5-danio-directo` (sueltos) | Daño en el Dobson A: 201 `FUERA_DE_SERVICIO`. La de `socio.pleno` pasa al **Dobson B** (200, sigue CONDICIONAL, con aviso). La de `socio.investigador` pasa al **principal** (tiene AVANZADA). Reparar el Dobson A: 200 `OPERATIVO` |
| 5 | `02-noche-ocupa-equivalente/01-pleno` | M42 con el Dobson A, día +4: 201 CONDICIONAL |
| 6 | `02-noche-ocupa-equivalente` (sueltos) | Noche con el Dobson B en esa franja: 201 `PROGRAMADA`. Daño en el Dobson A: 201. La reserva queda **CANCELADA con `EQUIPO_NO_DISPONIBLE`** (el único equivalente está en la noche). El Dobson B sigue `OPERATIVO` |
| 7 | `03-limpieza-fase-a/01-pleno` y `02-investigador` | Cancelan las reservas del recorrido 3: 200 `CANCELADA` o 404 |
| 8 | `01-reasignacion/03-r20-noche` | Noche con el principal y el Refractor: 201, cupo 4. Rotura del Refractor → la noche **sigue PROGRAMADA con cupo 2**. Rotura del principal → **pasa a CHARLA**. Reparaciones: 200. La noche **sigue en CHARLA** (no hay vuelta atrás) |

### 4 · Fase B: cierre y V6

| # | Carpeta | Qué tiene que salir |
| --- | --- | --- |
| 9 | `04-cierre/01-reservas/01-pleno`, `02-inicial` y `03-investigador` | Cinco reservas del día +2: 201 CONDICIONAL. El último test muestra **"Siguiente paso: adelantar el reloj a…"** con el instante a copiar |
| — | **Adelantar el reloj** | Bloque de abajo |
| 10 | `04-cierre/02-pleno` | Cierre con `asistio: true` y 1 h: 200 **FINALIZADA**; las horas del Refractor **suben 1**. Reserva futura con el Dobson B: 201. Cierre del Dobson B reportando daño: 200 FINALIZADA, y el Dobson B queda `FUERA_DE_SERVICIO` |
| 11 | `04-cierre/03-instructor` | La reserva futura del Dobson B: **CANCELADA `EQUIPO_NO_DISPONIBLE`** (el Dobson A sigue roto). Cuatro cierres con `asistio: false`: 200 FINALIZADA, sin horas. La noche del recorrido 5 pasó sola a **CHARLA** por R20 |
| 12 | `04-cierre/04-comision` | La inasistencia de `socio.inicial` (motivo `NO_ASISTIO`). Las **tres** de `socio.investigador` y su **suspensión vigente de 30 días** |
| 13 | `04-cierre/05-investigador` | Reserva nueva: **422 `R1_SOCIO_NO_HABILITADO`** (está suspendido): eso es V6 |
| 14 | `05-limpieza` | Repara los dos Dobson: 200, o 409 `TRANSICION_INVALIDA` si ya estaban OPERATIVOS |

Para adelantar el reloj, reemplazar `<instante>` por el valor que mostró el test:

```powershell
$objetivo = '<instante>'
$segundos = [long]([datetimeoffset]$objetivo - [datetimeoffset]::UtcNow).TotalSeconds
$env:DEMO_DESFASERELOJ = "PT${segundos}S"
Set-Content -Path docs/pruebas/proceso-c/.env -Value "DESFASE_SEGUNDOS=$segundos" -Encoding ascii
docker compose -f docker-compose.yml -f docker-compose.demo.yml up -d --no-deps ms-observaciones
```

Recrea solo ms-observaciones y conserva la base. Esperar su `(healthy)`. No hace falta reabrir Bruno: los ids guardados se conservan si todo se corre en la misma sesión.

### 5 · Recorridos a mano (con servicios caídos)

Cada uno agrega una línea al `.env` mientras dura y la borra al terminar; los comandos están en sus *Docs*.

| Recorrido | Qué se hace | Qué tiene que salir |
| --- | --- | --- |
| 6 · `02-manual` | Reserva en el Dobson A, se detiene ms-observaciones, se rompe el Dobson A, se levanta ms-observaciones | El daño da 201 igual. Al volver, el evento pendiente se entrega y la reserva **pasa al Dobson B** |
| 9 · `06-manual-servicios-caidos/01-evento-atrasado` | Noche con el Dobson A; con ms-observaciones detenido se rompe y se repara el Dobson A | El evento llega tarde, el equipo ya está OPERATIVO: la noche **conserva el Dobson A** y el cupo (decisión 0029) |
| 10 · `06-manual-servicios-caidos/02-circuito` (al final) | Con ms-socios andando, después detenido | Primero 422 `R8_ALTURA_MINIMA`. Con ms-socios detenido, 503 `SERVICIO_NO_DISPONIBLE`; con el circuit breaker abierto, el 503 sale **sin esperar** los reintentos; a los 30 s se recupera |

**Para repetirla, siempre `down -v`:** la suspensión, las inasistencias y el reloj adelantado no se pueden deshacer por la API.

## Proceso D · Noches públicas

Colección `docs/pruebas/proceso-d/` (líder A). Prueba crear noches, V8 (menos de 48 h se rechaza), inscripciones con lista de espera, R20 (equipos rotos), R19 (mal pronóstico) y el fin de la noche. Instrucciones finas: *Docs* de la colección y documento 13 de A.

**Qué hace el proceso:** un instructor crea una noche con al menos 48 h de anticipación y con equipos y sus instructores (R18). El cupo es 2 visitantes por equipo en el demo. Cualquier usuario (todos tienen VISITANTE) se inscribe: hasta llenar el cupo queda CONFIRMADA, después EN\_ESPERA; si una confirmada cancela, se promueve la primera en espera. Si un equipo se rompe, la noche lo pierde y baja el cupo (R20); sin el último, pasa a CHARLA. Con mal pronóstico a 24 h o menos, pasa a CHARLA (R19) y su equipo queda libre para reservas. Al terminar la franja, queda FINALIZADA.

### 1 · Las dos noches y las configuraciones

Todas las horas son UTC. La noche de clima es del 20/10/2026 de 08:30 a 09:30 UTC (05:30 en Argentina), porque son las únicas horas que tiene WireMock. Por eso el reloj de ms-observaciones se mueve **hacia atrás**.

| Noche | Franja (UTC) | Equipos (instructores) | Cupo inicial |
| --- | --- | --- | --- |
| De clima | 20/10/2026 08:30 a 09:30 | Principal (`instructor`) y Refractor (`instructor2`) | 4 |
| V8 | 22/10/2026 22:00 a 23/10/2026 01:00 | Dobson A (`instructor`) y Dobson B (`instructor2`) | 4 |

| Configuración | Reloj de ms-observaciones | Open-Meteo | Para qué |
| --- | --- | --- | --- |
| `base` | 18/10/2026 06:00 UTC | despejado | Faltan 50 h 30 para la noche de clima: se puede crear |
| `nublado-20h` | 19/10/2026 12:30 UTC | nublado | Faltan 20 h: R19 la evalúa y la pasa a CHARLA |
| `despejado-20h` | El mismo reloj | despejado | El Refractor quedó libre para una reserva |
| `cierre` | 23/10/2026 02:00 UTC | despejado | Las dos noches terminaron |

### 2 · Arranque desde cero

1. `docker compose -f docker-compose.yml -f docker-compose.demo.yml down -v`, compilar y `docker compose -f docker-compose.yml -f docker-compose.demo.yml up --build -d`. Esperar los siete `(healthy)`.
2. Bloque de la configuración `base`, desde la raíz (la última línea espera sola el `(healthy)`):

```powershell
$configuracion = 'base'
$reloj = '2026-10-18T06:00:00Z'
$env:DEMO_HORIZONS_URL = 'http://wiremock:8080/horizons/despejado'
$env:DEMO_OPENMETEO_URL = 'http://wiremock:8080/open-meteo/despejado'
$segundos = [long]([datetimeoffset]$reloj - [datetimeoffset]::UtcNow).TotalSeconds
$env:DEMO_DESFASERELOJ = "PT${segundos}S"
Set-Content -Path docs/pruebas/proceso-d/.env -Value "DESFASE_SEGUNDOS=$segundos", "CONFIGURACION=$configuracion" -Encoding ascii
docker compose -f docker-compose.yml -f docker-compose.demo.yml up -d --no-deps --force-recreate ms-observaciones
while (-not (docker compose -f docker-compose.yml -f docker-compose.demo.yml ps ms-observaciones | Select-String -SimpleMatch '(healthy)')) { Start-Sleep -Seconds 5 }; 'ms-observaciones (healthy)'
```

3. En Bruno, *Open Collection* sobre `docs/pruebas/proceso-d/`, entorno `demo`, token de la colección como **`instructor`**.
4. Correr `00-preparacion` y, enseguida, 1.1: **la noche de clima se crea en las 2 h 30 siguientes al bloque `base`**; después faltarían menos de 48 h.

Cuidado con los logins: si en una carpeta entrás con el usuario equivocado, la inscripción queda a nombre de otra persona y corre los números de orden; para repetir hace falta `down -v`. Mirá siempre el ping.

### 3 · Orden y qué tiene que salir

Se corre **pedido por pedido con *Send***, porque en el medio hay logins y reinicios.

| Pedido | Usuario | Qué tiene que salir | Qué demuestra |
| --- | --- | --- | --- |
| `00-preparacion` | `instructor` | 200: los cuatro equipos OPERATIVOS y las franjas libres | Punto de partida limpio |
| 1.1 Crear la noche de clima | `instructor` | 201 `PROGRAMADA`, cupo 4 | Crear una noche |
| 1.2 Crear la noche V8 | `instructor` | 201 `PROGRAMADA`, cupo 4 | Ídem, con 2 equipos y 2 instructores |
| 1.3 Noche a 47 h 59 min | `instructor` | **422 `R18_NOCHE_INVALIDA`** | **V8**: hacen falta 48 h |
| 1.4 a 1.7 Inscripciones | `visitante`, `socio.pleno`, `socio.inicial`, `socio.investigador` | 201 **CONFIRMADA**, órdenes 1 a 4 | Se llena el cupo |
| 1.8 Inscripción | `comision` | 201 **EN\_ESPERA**, orden 5 | Lista de espera |
| 1.9 Consultar la noche | `instructor` | 200: 4 confirmadas y 1 en espera |  |
| 1.10 Cancelar | `socio.pleno` | 200 `CANCELADA`, conserva el orden 2 |  |
| 1.11 Promoción | `instructor` | La orden 5 pasó a **CONFIRMADA** y recibió aviso | Promoción de la lista |
| 1.12 Inscripción | `socio.moroso` | 201 EN\_ESPERA, orden 6 | Inscribirse no depende de la cuota |
| 1.13 Daño en el Dobson B | `instructor` | 201 `FUERA_DE_SERVICIO` |  |
| 1.14 La noche | `instructor` | Cupo **4 → 2**, solo el Dobson A, sigue PROGRAMADA | **R20** |
| 1.15 Inscripciones | `instructor` | Confirmadas 1 y 3; en espera 4, 5 y 6 | Las que vuelven a la lista quedan delante de la 6 |
| 1.16 Cancelar | `visitante` | 200 `CANCELADA` |  |
| 1.17 Promoción | `instructor` | Se promueve la **orden 4**, no la 6 |  |
| 1.18 Daño en el Dobson A | `instructor` | 201 `FUERA_DE_SERVICIO` |  |
| 1.19 La noche | `instructor` | **CHARLA**; el cupo no baja; aviso a las 3, 4, 5 y 6 | R20 con el último equipo |
| **Paso manual `02-manual`** | Usuario nuevo | Registrarse en Keycloak: ping 200 con un `sub` nuevo; inscripción 201 EN\_ESPERA, orden 7 | Autorregistro. Va **solo acá**, entre 1.19 y 1.20 |
| 1.20 Inscripción en la noche de clima | `visitante` | 201 CONFIRMADA, orden 1 |  |
| 1.21 Reservar el Refractor en esa franja | `socio.pleno` | **409 `SOLAPAMIENTO`** | R17: lo ocupa la noche |
| Reinicio `nublado-20h` y 1.22 | `instructor` | La noche de clima pasa a **CHARLA**, con aviso a la inscripta | **R19** |
| Reinicio `despejado-20h` y 1.23 | `socio.pleno` | 201 **CONFIRMADA** con el Refractor | En CHARLA el equipo queda libre |
| 1.24 Cancelar esa reserva | `socio.pleno` | 200 `CANCELADA` | Deja el turno libre |
| Reinicio `cierre` y 1.25 | `instructor` | Las dos noches **FINALIZADAS** | Fin de la noche |
| `03-limpieza` | `instructor`, `socio.pleno` | Reparaciones 200 (o 409 si ya estaban OPERATIVOS); cancelación 200 o 404 | Deja todo para repetir |

Los bloques de `nublado-20h`, `despejado-20h` y `cierre` están en los *Docs* del pedido que los necesita. Un pedido antes del `(healthy)` da 503 del Gateway: reenviarlo sin volver a correr el bloque.

**Para repetirla** no hace falta `down -v` si se llegó al reinicio `cierre` y después se corrió `03-limpieza`.

## Problemas frecuentes

| Síntoma | Causa | Qué hacer |
| --- | --- | --- |
| `Could not find artifact ...club-commons...` | `club-commons` no está en tu `.m2` o cambió de versión | Parte común, paso 3 |
| `required variable POSTGRES_PASSWORD is missing` | Falta el `.env` | Parte común, paso 2 |
| `/usr/bin/env: 'bash\r'` | Un `.sh` quedó con finales de línea de Windows | `Remove-Item scripts/build-all.sh; git checkout -- scripts/build-all.sh` |
| `bash` desde PowerShell no encuentra Java | Es el bash de WSL | Usar Git Bash o el bloque de PowerShell del README |
| `port is already allocated` en 8080 u 8180 | Están levantados el stack normal y el demo a la vez | `down` del otro |
| 401 con un token que antes andaba | Venció (5 min) o hubo un `down -v` | Pedir otro token |
| 503 justo después de reiniciar ms-observaciones | Todavía no está `(healthy)` | Esperar y reenviar el pedido, sin volver a correr el bloque |
| 500 `ERROR_INTERNO` en `POST /api/reservas` | Imagen vieja, o ms-socios le respondió 400, 401 o 403 | Ver el log de ms-observaciones; recompilar y `up --build` |
| El ping responde con otro `sub` | El token quedó con el último usuario que inició sesión | Borrar el token en esa *Auth*, pedirlo de nuevo y usar ↻ para cambiar de usuario |
| "No se pudo leer DESFASE\_SEGUNDOS" | Falta el `.env` de la colección | Correr el bloque que levanta el demo o reinicia ms-observaciones |
| Falla "el reloj del servidor coincide con el .env" | El demo se levantó con otro desfase | Repetir el bloque completo, con el `up` |
| La CONFIRMADA del proceso A sale CONDICIONAL | Quedaron variables de WireMock de otra colección | Usar el bloque del proceso A, que las borra en su primera línea |
| `socio.suspendido` ya no está suspendido | La suspensión dura 30 días desde la primera carga | `down -v` |
| Acentos raros (`├│`) en el log | La consola de PowerShell no lee UTF-8 | `[Console]::OutputEncoding = [System.Text.Encoding]::UTF8` |
| `git diff` no vuelve a la terminal | Abrió el paginador | Apretar `q` |

El detalle de cada colección está en la pestaña *Docs* de Bruno y en `docs/integrantes/`; el catálogo de códigos, en `docs/errores.md`; las reglas, en `docs/dominio-v4.md`.
