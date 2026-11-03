# Club Astronómico · TPI Backend 2026

Backend de un club astronómico (Backend de Aplicaciones, UTN FRC). Coordina los turnos de observación y, antes de confirmar una reserva, verifica tres cosas: que el socio pueda reservar, que el equipo sirva y que el cielo lo permita. Para eso consulta datos propios y dos APIs externas: JPL Horizons (posición de los astros) y Open-Meteo (pronóstico). Una tarea horaria reevalúa las reservas, reasigna las de un equipo que sale de servicio y cierra las sesiones que nadie cerró.

Las reglas del negocio están en [`docs/dominio-v4.md`](docs/dominio-v4.md) y las decisiones técnicas en [`docs/plan-v2.md`](docs/plan-v2.md).

## Estado al 03/11/2026

Esta sección se actualiza en cada hito. La mantiene D, dueña del README.

| Parte | Estado |
|---|---|
| Infraestructura: compose, PostgreSQL, Keycloak, Gateway | Funciona; los seis contenedores quedan healthy |
| ms-equipamiento | Implementado: ABM, mantenimiento, daños, endpoints internos y aviso de eventos |
| ms-socios | Implementados el ping y los endpoints internos de elegibilidad e inasistencias. **Pendiente (A):** los endpoints públicos de socios y habilitaciones |
| ms-observaciones: catálogo, factibilidad, reservas, reevaluación, cierre y reasignación | Implementados, con sus tests |
| ms-observaciones: cliente real de ms-socios (`SociosClient`) | **Pendiente (A).** Sin él, un `POST /api/reservas` que pasa los primeros controles responde 500 (decisión 0013, punto 1). También fallan el cierre con `asistio: false` y la elección de un equipo equivalente |
| Noches públicas (proceso D) | **Pendiente (A).** Solo existen las consultas que usan las reservas (decisión 0019) |

## Arquitectura

| Componente | Qué hace | Puerto interno | Publicado |
|---|---|---|---|
| `api-gateway` | Valida el JWT y enruta por prefijo; no enruta `/internal/**` (responde 404) | 8080 | **8080** |
| `keycloak` | Realm `club`: usuarios, roles y los clientes `club-web` y `club-servicio` | 8080 | **8180** |
| `ms-socios` | Socios, habilitaciones, inasistencias y suspensiones | 8081 | No |
| `ms-equipamiento` | Equipos, horas de uso, daños y avisos de equipo no operativo | 8082 | No |
| `ms-observaciones` | Catálogo, reservas, factibilidad, reevaluación, cierre, reasignación y noches | 8083 | No |
| `postgres` | Base `club` con un esquema y un usuario por servicio, más la base `keycloak` | 5432 | No |

- **Zona de confianza:** al host solo llegan el Gateway (8080) y Keycloak (8180). Los servicios se hablan por la red interna de Docker, y solo ms-observaciones sale a Internet.
- **`club-commons`:** es un JAR, no un contenedor. Trae el formato de error (ProblemDetail con `codigo`), las excepciones base, la seguridad común y `FranjaHoraria`. Se instala en el `.m2` local y cada servicio lo lleva adentro de su JAR.

Diagramas: [C1 · contexto](docs/C1_contexto.png) y [C2 · contenedores](docs/C2_contenedores.png).

## Requisitos

- **JDK 21.** Se compila en tu máquina; los Dockerfile solo copian el JAR. Maven no hace falta, porque cada proyecto trae su `mvnw`.
- **Docker** con Compose v2 (`docker compose`, no `docker-compose`).
- **Git.** En Windows, Git for Windows, que trae **Git Bash** para correr `scripts/build-all.sh`.
- Para pedir tokens: [Bruno](https://www.usebruno.com/) o Postman.

## Levantar el sistema desde un clon limpio

**1. Clonar y pasar a `develop`.**

```bash
git clone <url-del-repositorio>
cd tpi-backend-2026-club-astronomico
git switch develop
```

**2. Crear el `.env`.** Nunca se sube. Los valores de `.env.example` sirven tal cual para desarrollo: las contraseñas dicen `cambiar` y el secreto de `club-servicio` es el de desarrollo, el mismo que tiene el realm (decisión 0001).

```bash
cp .env.example .env                          # bash
```
```powershell
Copy-Item .env.example .env                   # PowerShell
```

**3. Compilar.** Instala `club-commons` en el `.m2`, con sus tests, y empaqueta el Gateway y los tres servicios sin tests.

```bash
./scripts/build-all.sh                        # bash o Git Bash
```

Desde PowerShell, el equivalente es (corta en el primer proyecto que falla):

```powershell
Push-Location club-commons; .\mvnw.cmd clean install; $codigo = $LASTEXITCODE; Pop-Location
if ($codigo -ne 0) { Write-Error "Falló club-commons" }
else {
  foreach ($p in 'api-gateway', 'ms-socios', 'ms-equipamiento', 'ms-observaciones') {
    Push-Location $p; .\mvnw.cmd clean package -DskipTests; $codigo = $LASTEXITCODE; Pop-Location
    if ($codigo -ne 0) { Write-Error "Falló $p"; break }
  }
}
```

No escribas `bash scripts/build-all.sh` en PowerShell: puede abrir el bash de WSL, que no tiene el JDK de Windows (ver "Problemas frecuentes").

**4. Levantar.**

```bash
docker compose up --build -d
```

La primera vez se bajan las imágenes y Keycloak importa el realm, así que tarda varios minutos. El orden lo resuelven los healthchecks: primero `postgres`, después `keycloak` y al final el Gateway y los servicios.

**5. Comprobar que todo está healthy.**

```bash
docker compose ps
```

Los seis contenedores tienen que decir `(healthy)` en la columna `STATUS`. Si alguno dice `(unhealthy)` o se reinicia, mirá su log con `docker compose logs -f <servicio>`. En el perfil `demo` son siete (ver más abajo).

**6. Prueba rápida por el Gateway.** En PowerShell usá `curl.exe`, no `curl`: en Windows PowerShell 5.1, `curl` es otro comando.

```bash
curl.exe -s http://localhost:8080/actuator/health        # {"status":"UP"}
curl.exe -i http://localhost:8080/api/reservas/ping      # 401 con "codigo":"NO_AUTENTICADO"
```

Con un token (ver "Tokens"), `GET /api/reservas/ping`, `/api/socios/ping` y `/api/equipos/ping` responden 200 con el `sub` del usuario.

### Apagar

```bash
docker compose down        # apaga y conserva la base
docker compose down -v     # apaga y borra el volumen: base y realm vuelven a cargarse desde cero
```

Después de un `down -v`:

- el script de PostgreSQL (`infra/postgres/init/01-esquemas.sql`) se vuelve a ejecutar, porque solo corre con el volumen vacío;
- Keycloak reimporta el realm con claves de firma nuevas, así que **los tokens que tenías dejan de servir** (decisión 0007).

Si cambiás código, volvé a correr el paso 3 y después `docker compose up --build -d`.

## Perfil `demo`

Sirve para que las pruebas de punta a punta no dependan del clima real ni de la hora (plan 8.5). Se levanta combinando los dos archivos:

```bash
docker compose -f docker-compose.yml -f docker-compose.demo.yml up --build -d
```

| Pieza | Qué cambia | Estado |
|---|---|---|
| WireMock (C) | Un contenedor `wiremock` con respuestas guardadas de Horizons y Open-Meteo. No publica puertos | Implementado |
| Reloj desplazado (D) | El `Clock` de ms-observaciones suma `DEMO_DESFASERELOJ`; en el demo vale `PT25H` por defecto | Implementado |
| Cron rápido (D) | La reevaluación corre cada minuto, no cada hora | Implementado |
| Cupo chico (A) | `noches.visitantes-por-equipo: 2` | **Pendiente (A):** `noches.yml` todavía está vacío |

El perfil `demo` solo cambia ms-observaciones. Los demás servicios usan su reloj real.

### El demo es otro proyecto de Docker

`docker-compose.demo.yml` declara `name: club-astronomico-demo`, y ese nombre reemplaza al del stack normal. Por eso:

- **Todos los comandos del demo llevan los mismos dos `-f`**, si no, actúan sobre el stack normal:
  ```bash
  docker compose -f docker-compose.yml -f docker-compose.demo.yml ps
  docker compose -f docker-compose.yml -f docker-compose.demo.yml logs -f ms-observaciones
  docker compose -f docker-compose.yml -f docker-compose.demo.yml down -v
  ```
- **Tiene su propia base.** El volumen es `club-astronomico-demo_postgres-data`, distinto del normal. Arranca con los datos de prueba (usuarios, socios, equipos y catálogo), porque se cargan en cada arranque, pero sin nada de lo que se haya creado en el stack normal.
- **Son siete contenedores:** los seis de siempre, que tienen que decir `(healthy)`, y `wiremock`, que dice solo `Up` porque no tiene healthcheck (ms-observaciones lo espera con `service_started`).
- **No se pueden levantar los dos stacks a la vez.** Los dos publican 8080 y 8180. Antes de levantar uno, apagá el otro con `down`.

### Escenarios de WireMock

Se eligen con variables de entorno **antes** del `up`:

| Variable | Valores | Por defecto |
|---|---|---|
| `DEMO_HORIZONS_URL` | `http://wiremock:8080/horizons/despejado`, `.../horizons/bajo`, `.../horizons/sin-soe` | `despejado` |
| `DEMO_OPENMETEO_URL` | `http://wiremock:8080/open-meteo/despejado`, `.../open-meteo/nublado`, `.../open-meteo/fuera-de-alcance` | `despejado` |
| `DEMO_DESFASERELOJ` | Duración ISO-8601, por ejemplo `PT25H` o `PT-1209600S` | `PT25H` |

```powershell
$env:DEMO_HORIZONS_URL = 'http://wiremock:8080/horizons/despejado'     # PowerShell
docker compose -f docker-compose.yml -f docker-compose.demo.yml up --build -d
```

### Las respuestas guardadas tienen fecha fija

Los fixtures de WireMock son del **20/10/2026, de 08:30 a 09:30 UTC**: Marte, el Sol y la Luna en Horizons, y las horas de 08:00 a 10:00 en Open-Meteo. El evaluador exige las muestras exactas de cada turno, así que **solo un turno en ese horario puede quedar CONFIRMADO**. Cualquier otra fecha sale CONDICIONAL: falta el cielo (CIELO_SIN_VERIFICAR) y el pronóstico queda fuera de alcance.

Para un turno en esa fecha, el reloj del servicio tiene que estar antes. Si `DEMO_DESFASERELOJ` se calcula para que ms-observaciones crea que es el **18/10/2026 a las 08:30 UTC**, el turno queda a 2 días:

```powershell
# PowerShell
$segundos = [long]([datetimeoffset]'2026-10-18T08:30:00Z' - [datetimeoffset]::UtcNow).TotalSeconds
$env:DEMO_DESFASERELOJ = "PT${segundos}S"
docker compose -f docker-compose.yml -f docker-compose.demo.yml up --build -d
```
```bash
# bash o Git Bash (en macOS: date -j -u -f '%Y-%m-%dT%H:%M:%SZ' 2026-10-18T08:30:00Z +%s)
export DEMO_DESFASERELOJ="PT$(( $(date -u -d '2026-10-18T08:30:00Z' +%s) - $(date -u +%s) ))S"
docker compose -f docker-compose.yml -f docker-compose.demo.yml up --build -d
```

- El desfase es negativo (por ejemplo `PT-1400000S`), y Java lo acepta en ese formato.
- Se calcula en el momento del `up`. Desde ahí, el reloj del servicio avanza al ritmo real.
- Para volver a `PT25H`, cerrá la terminal o borrá la variable (`Remove-Item Env:DEMO_DESFASERELOJ` en PowerShell, `unset DEMO_DESFASERELOJ` en bash) y repetí el `up`.

**Pendiente (C):** que los fixtures sigan la fecha del pedido, con las plantillas de respuesta de WireMock, para que cualquier fecha relativa pueda quedar CONFIRMADA sin mover el reloj.

## Tokens

El realm `club` tiene dos clientes (plan 2.2 y decisión 0007):

- **Personas: `club-web`.** Es público y usa OAuth 2.0 Authorization Code con PKCE (S256). **No** tiene password grant: un pedido con `grant_type=password` responde `unauthorized_client`.
- **Sistema: `club-servicio`.** Es confidencial y usa client credentials. Su token trae solo el rol `SERVICIO`.

Tampoco se usan archivos `.http` del REST Client de VS Code, porque no soportan PKCE (plan 2.1).

**Datos para configurar la herramienta:**

| Campo | Valor |
|---|---|
| Authorization URL | `http://localhost:8180/realms/club/protocol/openid-connect/auth` |
| Access Token URL | `http://localhost:8180/realms/club/protocol/openid-connect/token` |
| Client ID (personas) | `club-web`, sin secreto, con PKCE (SHA-256) |
| Callback URL | Bruno: `https://oauth.usebruno.com/callback` · Postman de escritorio: `https://oauth.pstmn.io/v1/callback` · Postman web: `https://oauth.pstmn.io/v1/browser-callback` |
| Scope | `openid` |

**Cómo se usa:**

- Al pedir el token se abre el login de Keycloak: ahí elegís con qué usuario entrar (tabla de abajo).
- Si querés cambiar de usuario y la herramienta entra directo con el anterior, es porque reusa la sesión de Keycloak: cerrá esa sesión o borrá las cookies de la herramienta.
- El token dura 5 minutos (el valor por defecto de Keycloak), así que hay que renovarlo seguido.

**Token de servicio desde la terminal.** Solo hace falta para probar endpoints internos directo contra un servicio. El secreto es el de desarrollo, nunca uno real:

```powershell
curl.exe -s -u club-servicio:club-servicio-dev-secret -d grant_type=client_credentials `
  http://localhost:8180/realms/club/protocol/openid-connect/token
```

El `iss` de todos los tokens es `http://localhost:8180/realms/club`. Por eso se piden en `localhost:8180`, aunque adentro de Docker los servicios ven a Keycloak como `keycloak:8080`.

## Usuarios de prueba

Contraseña de todos, **solo para desarrollo:** `club123`. Además de su rol propio, todos tienen VISITANTE, que es el rol por defecto del realm (plan 2.8 y decisión 0007).

| Usuario | `sub` | Rol propio | Datos en ms-socios | Sirve para probar |
|---|---|---|---|---|
| `socio.inicial` | `11111111-1111-1111-1111-111111111111` | SOCIO | INICIAL, cuota al día, BASICA | Cupo semanal de 1 (R2) |
| `socio.pleno` | `22222222-2222-2222-2222-222222222222` | SOCIO | PLENO, cuota al día, BASICA | Caso normal del proceso A |
| `socio.investigador` | `33333333-3333-3333-3333-333333333333` | SOCIO | INVESTIGADOR, cuota al día, AVANZADA | R3 con el telescopio principal |
| `socio.moroso` | `44444444-4444-4444-4444-444444444444` | SOCIO | PLENO, cuota atrasada, BASICA | R1 (422) |
| `socio.suspendido` | `55555555-5555-5555-5555-555555555555` | SOCIO | PLENO, suspendido 30 días desde la primera carga | R1 (422) |
| `socio.inactivo` | `aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa` | SOCIO | PLENO, INACTIVO, BASICA | R1 (422) |
| `instructor` | `66666666-6666-6666-6666-666666666666` | INSTRUCTOR | No es socio | Gestión, cierre, noches |
| `instructor2` | `88888888-8888-8888-8888-888888888888` | INSTRUCTOR | No es socio | Instructor superpuesto (R18) |
| `comision` | `77777777-7777-7777-7777-777777777777` | COMISION | No es socio | ABM de socios |
| `visitante` | `99999999-9999-9999-9999-999999999999` | VISITANTE | No es socio | Noches públicas |

**Equipos** (`ms-equipamiento`, `data.sql`):

| id | Nombre | Tipo | Aptitud | Habilitación |
|---|---|---|---|---|
| 1 | Telescopio principal 300 mm | TELESCOPIO | AMBAS | AVANZADA |
| 2 | Refractor 80 mm | TELESCOPIO | PLANETARIA | BASICA |
| 3 | Dobson 200 mm A | TELESCOPIO | CIELO_PROFUNDO | BASICA |
| 4 | Dobson 200 mm B | TELESCOPIO | CIELO_PROFUNDO | BASICA |
| 5 | Cámara de astrofotografía | CAMARA | CIELO_PROFUNDO | AVANZADA |

**Catálogo** (`ms-observaciones`, `data-catalogo.sql`):

- Sitio 1: el del club, en −34,6037; −58,3816.
- Objetos 1 a 4, de Horizons: Luna, Marte, Júpiter y Saturno.
- Objetos 5 a 9, de catálogo: M31, M42, M8, M13 y M104.

## Swagger

Los servicios no publican sus puertos. Para ver Swagger en tu máquina, agregá un `docker-compose.override.yml` en la raíz. Es local: está en `.gitignore` y no se sube.

```yaml
# docker-compose.override.yml
services:
  ms-socios:
    ports: ["8081:8081"]
  ms-equipamiento:
    ports: ["8082:8082"]
  ms-observaciones:
    ports: ["8083:8083"]
  postgres:
    ports: ["5432:5432"]   # solo si querés entrar a la base desde el host (DBeaver, psql)
```

- **Con el stack normal**, `docker compose up -d` carga el override solo. Swagger queda en http://localhost:8081/swagger-ui.html, http://localhost:8082/swagger-ui.html y http://localhost:8083/swagger-ui.html.
- **Con el demo**, el override no se carga solo, porque los `-f` explícitos lo reemplazan: hay que agregarlo como tercer `-f`.
- El Gateway no tiene un Swagger que reúna los tres servicios: es un extra que no se hizo (plan 4).

Con esos puertos publicados también se pueden probar los endpoints `/internal/**` directo contra cada servicio, con el token de servicio.

## Tests

Cada proyecto se testea por separado. Antes de testear un servicio, `club-commons` tiene que estar instalado en el `.m2` (paso 3).

```bash
cd ms-observaciones && ./mvnw test && cd ..             # bash
```
```powershell
Push-Location ms-observaciones; .\mvnw.cmd test; Pop-Location   # PowerShell
```

- **ms-socios, ms-equipamiento y ms-observaciones** usan Testcontainers para los tests de repositorio, así que **Docker tiene que estar andando**.
- **club-commons y api-gateway** no lo necesitan.
- Los tests no dependen de la hora ni del clima: usan un `Clock` fijo y respuestas guardadas.

## Problemas frecuentes

| Síntoma | Causa | Qué hacer |
|---|---|---|
| `Could not find artifact ar.edu.utn.frc.club:club-commons:jar:1.1.0` | `club-commons` no está en tu `.m2`, o cambió de versión al traer `develop` | Correr el paso 3 (`build-all.sh`) |
| `required variable POSTGRES_PASSWORD is missing a value: definir en .env` | Falta el `.env` | Paso 2 |
| `/usr/bin/env: 'bash\r'` o `$'\r': command not found` | Un `.sh` o un `mvnw` quedó con finales de línea de Windows (CRLF) | `.gitattributes` los fuerza a LF al hacer checkout. Borrá el archivo y restauralo: `rm scripts/build-all.sh && git checkout -- scripts/build-all.sh`, o en PowerShell `Remove-Item scripts/build-all.sh; git checkout -- scripts/build-all.sh`. No lo guardes con CRLF desde el editor |
| `./mvnw: Permission denied` en `api-gateway`, en Linux o Mac | `api-gateway/mvnw` está en el repositorio sin permiso de ejecución. **Pendiente (C)** | Mientras tanto, `chmod +x api-gateway/mvnw` en tu máquina, sin commitearlo. En Git Bash de Windows no pasa |
| `bash` desde PowerShell no encuentra Java, o abre Linux | Ese `bash` es el de WSL | Usar Git Bash, o el equivalente de PowerShell del paso 3 |
| Después de cambiar una contraseña del `.env`, un servicio no conecta a la base | El script de PostgreSQL solo corre con el volumen vacío | `docker compose down -v` y volver a levantar |
| 401 con un token que antes andaba | Venció (5 min) o hubo un `down -v` y Keycloak cambió las claves | Pedir un token nuevo |
| `port is already allocated` en 8080 u 8180 | Están levantados el stack normal y el demo, u otro programa usa el puerto | `down` del otro stack |
| `POST /api/reservas` responde 500 `ERROR_INTERNO` | Falta el `SociosClient` real. **Pendiente (A)** | Ver "Estado" |
| `socio.suspendido` ya no está suspendido | Su suspensión dura 30 días desde la primera carga del volumen | `docker compose down -v` |
| Dos `WARN` por hora en el log de ms-observaciones con `UnsupportedOperationException` | Las noches públicas (R19 y el cierre de noches) todavía no existen | Es esperado (decisión 0019) |
| `git diff` o `git log` no vuelve a la terminal | Abrió el paginador | Apretar `q`. Para no usarlo: `git --no-pager diff` |
