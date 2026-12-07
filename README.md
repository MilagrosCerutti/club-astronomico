# Club Astronómico · TPI Backend 2026

Backend de un club astronómico (Backend de Aplicaciones, UTN FRC). Coordina los turnos de observación y, antes de confirmar una reserva, verifica tres cosas: que el socio pueda reservar, que el equipo sirva y que el cielo lo permita. Para eso consulta datos propios y dos APIs externas: JPL Horizons (posición de los astros) y Open-Meteo (pronóstico). Una tarea horaria reevalúa las reservas, reasigna las de un equipo que sale de servicio y cierra las sesiones que nadie cerró.

Las reglas del negocio están en [`docs/dominio-v4.md`](docs/dominio-v4.md) y las decisiones técnicas en [`docs/plan-v2.md`](docs/plan-v2.md). El índice de toda la documentación está al final, en [Documentación](#documentación).

## Estado al 20/11/2026

Esta sección se actualiza en cada hito. La mantiene D, dueña del README. El plan no lleva el estado: su sección 10.1 nombra, para cada funcionalidad, la fila de esta tabla donde buscarlo. Si cambia el nombre de una fila, hay que cambiarlo también en el plan. Cada fila empieza con uno de los cuatro estados del plan (sección 10): **Implementada** (el código existe), **Probada** (tiene tests que pasan), **Integrada** (funciona por el Gateway, con un pedido de una colección E2E que lo demuestra) o **Pendiente**. Las filas de documentación dicen "No aplica".

| Parte | Estado |
|---|---|
| Infraestructura: compose, PostgreSQL, Keycloak, Gateway y club-commons | **Integrada.** Funciona; los seis contenedores quedan healthy, y todas las colecciones corren por el Gateway con tokens reales de Keycloak. El realm `club` se importa solo al arrancar (`start-dev --import-realm`), con los diez usuarios de [Usuarios de prueba](#usuarios-de-prueba) (A, MR !12, decisión 0007). `build-all.sh` instala club-commons 1.1.1 en el `.m2`, y los tres servicios lo declaran en su `pom.xml`. Si un servicio de destino no atiende, el Gateway responde 503 `SERVICIO_NO_DISPONIBLE` con ProblemDetail (C, MR !99): probado con test y en el stack el 20/11/2026 (C), y con el servicio arrancando el 21/11/2026 (D); en un reinicio en que el contenedor volvió con otra IP, el Gateway respondió 500 durante unos minutos ([documento 22](docs/integrantes/d/22-proceso-b-503.md)), y desde el MR !107 (C) responde 503 también en ese caso: probado con test, no visto en el stack |
| ms-equipamiento | **Integrada.** ABM, mantenimiento, daños, endpoints internos y aviso de eventos. Usa la seguridad de club-commons (B, MR !55). Por el Gateway: la colección del proceso C (B, MR !62) y R5 en la del proceso A (D, MR !96) |
| ms-socios | **Integrada.** El ping, los endpoints internos de elegibilidad e inasistencias, y los públicos de socios, habilitaciones, inasistencias y suspensiones, con Swagger (A, MR !42 y !47, decisión 0023). La elegibilidad informa lo que necesitan R1, R3 y el cupo de R2 (A, MR !20), y R4 suspende 30 días a quien suma tres inasistencias en 90 días (A, MR !25, decisiones 0012 y 0016). Por el Gateway: los endpoints públicos con la colección [`docs/pruebas/socios-publicos/`](docs/pruebas/socios-publicos/) (A, 04/11/2026), R1, R3 y R2 en la colección del proceso A (D, MR !52), y R4 en el V6 de la colección del proceso C (B, MR !62) |
| ms-observaciones: catálogo, factibilidad, reservas, reevaluación, cierre y reasignación | **Integrada.** Por las colecciones de los procesos A, B y C; lo que tiene solo tests lo dice en cada caso. Usa la seguridad de club-commons (D, MR !50). Los clientes HTTP de ms-socios y de ms-equipamiento eligen el token por el método: un `GET` dentro del pedido de una persona reenvía su JWT, y un `GET` sin persona (la tarea programada) o cualquier otro método lleva el token de `club-servicio` (`TokenInterceptor`). `EquipamientoClient` hace hasta 4 intentos, con circuit breaker, y si ms-equipamiento no responde lanza `ServicioNoDisponibleException`, que es un 503 (B, MR !10, decisión 0006). La reasignación resuelve la carrera entre el evento y la reevaluación (B, MR !63, decisión 0027; solo con tests) y el evento que llega atrasado (B, MR !71, decisión 0029). Si falta un parámetro de `reservas.*` o de la reevaluación, no arranca (D, MR !70), y tampoco si falta el del cierre automático (B, MR !88): solo con tests. La reevaluación revisa los equipos en un paso propio, así una falla ahí no frena el reintento de las reservas pendientes (D, MR !79; solo con tests). Horizons y Open-Meteo caídos o con respuestas inválidas dejan la reserva CONDICIONAL, y la causa queda en el log (C, MR !73). Una reserva FACTIBLE por el Gateway, con Horizons y Open-Meteo simulados en WireMock, quedó registrada el 20/11/2026 (C, MR !103). Cada llamada a Horizons y a Open-Meteo deja en el log el destino sin parámetros, el estado y la duración: INFO si responde 2xx, WARN si responde otro estado o falla (C, MR !101; solo con tests). Los endpoints de reservas tienen un 400 probado por entrada y su Swagger con roles y respuestas (D, MR !90; ver la fila de la etapa 11). El `detail` de R2 distingue el singular del plural, el aviso de advertencias nombra cada una con una frase en castellano, y el 403 y el manejo de errores de la seguridad tienen tests propios (D, MR !92) |
| ms-observaciones: cliente real de ms-socios (`SociosClient`) | **Integrada.** Llama a los endpoints internos de ms-socios con reintentos y circuit breaker (A, MR !38). `FakeSociosClient` se mantiene para el perfil `fake` (decisión 0021). Una elegibilidad incompleta se trata como una falla de ms-socios (A, MR !51). Por el Gateway: la colección del proceso A, con R1, R3 y R2 y el 503 con ms-socios detenido |
| Noches públicas (proceso D) | **Integrada.** Crear y consultar noches (A, MR !58, decisión 0024), inscripciones y lista de espera (MR !61, decisión 0026), y R19, R20 y fin de la noche (MR !66, decisión 0028). R20 quita el equipo y baja el cupo, y si era el último, la noche pasa a CHARLA (decisión 0028, punto 9). La reevaluación horaria las evalúa en cada pasada, y su revisión de equipos escribe un WARN distinto si no pudo consultar el equipo o si falló al quitarlo de sus noches (A, MR !93, con tests sumados en el !97). Una noche con el inicio igual o posterior al fin responde 400 con el campo `inicioAnteriorAlFin`, al validar el cuerpo (A, MR !94, decisión 0030). Por el Gateway, con la colección del proceso D (A, MR !69): en verde el 10/11/2026 (A) y el 15/11/2026 (D, desde un clon limpio, [documento 14](docs/integrantes/d/14-verificacion-hito-3.md)) |
| Trazabilidad (V9) | **Integrada.** El mismo traceId en el Gateway y en los tres servicios (B, MR !54, decisión 0025), visto por el Gateway con el pedido V9 de la colección del proceso A. Ver [Trazabilidad (V9)](#trazabilidad-v9) |
| Validaciones y Swagger (etapa 11) | **Probada.** Con los tests de cada servicio; no todos los 400 tienen un pedido de colección por el Gateway. Hecha por cada dueña sobre lo suyo (plan 8.2): cada endpoint con entrada tiene al menos un 400 probado, con el campo que falla, y Swagger muestra los endpoints públicos con sus roles y ninguno que no exista. A: el ProblemDetail del 401 y el 403, comprobado igual en los tres servicios y el Gateway (MR !86), ms-socios, las noches y las inscripciones (MR !87 y !89) y el catálogo, con el acuerdo de C (MR !91). B: ms-equipamiento, el cierre y el evento (MR !88). D: las reservas (MR !90) |
| Colecciones E2E | **Integrada.** Las cuatro escritas y corridas por el Gateway con el perfil `demo`: proceso A (Hito 1, rechazos por el socio y por el equipo), B (Hito 3a y V7), C (Hito 2, V5, V6 y servicios caídos) y D (Hito 3b y V8). También está la matriz de autorización (A, MR !75), en verde el 14/11/2026, con el V4 d: corre con el perfil `demo` y llama además directo a cada servicio. Las APIs externas caídas se prueban con pedidos a mano en la colección del proceso A (C, MR !73). Ver [Pruebas de punta a punta](#pruebas-de-punta-a-punta) |
| Recorridos de los procesos | **No aplica: es documentación.** Los cuatro escritos. A · Crear una reserva: escrito por C (MR !74), revisado por D después del merge (15/11/2026) y corregido por C en el MR !99. B · Reevaluación horaria: escrito por A (MR !76), revisado por D y actualizado por A en los MR !93, !95 y !102. C · Cierre y reasignación: escrito por D (MR !68), revisado por B y actualizado con la decisión 0029. D · Noches públicas: escrito por B (MR !85, documento 13 de B), actualizado por A en el MR !95 (la 0030 y el WARN del !93), con permiso de B, y corregido por B en el !100, después de la revisión de A. Ver [Recorridos de los procesos](#recorridos-de-los-procesos) |
| Verificación del Hito 3 | **Integrada.** D la corrió por el Gateway desde un clon limpio, leyendo solo el README, y lo corrigió donde no alcanzaba (MR !78, [documento 14](docs/integrantes/d/14-verificacion-hito-3.md)). Queda sin verificar el recorrido 9 del proceso C. No fue en una máquina distinta: eso es la etapa 12 |
| Pendiente | **Pendiente.** La etapa 12: el despliegue limpio final desde un clon, en una máquina distinta (plan 8.2), y el MR de `develop` a `main` con el tag `entrega-final` (plan 5.1) |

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

- **JDK 21.** Se compila en tu máquina; los Dockerfile solo copian el JAR. Maven no hace falta, porque cada proyecto trae su `mvnw`. En la terminal donde vas a compilar, `java -version` tiene que mostrar 21. Si `mvnw` dice que no encuentra Java o `JAVA_HOME`, configurá la variable `JAVA_HOME` con la carpeta del JDK 21.
- **Docker** con Compose v2 (`docker compose`, no `docker-compose`).
- **Git.** En Windows, Git for Windows, que trae **Git Bash** para correr `scripts/build-all.sh`. En VS Code, Git Bash se abre desde el panel de la terminal: la flecha ⌄ que está al lado del **+** → *Git Bash*.
- **Internet.** La primera compilación baja las dependencias de Maven, y el primer `up`, las imágenes de Docker.
- **[Bruno](https://www.usebruno.com/) 4.3** (probado con 4.3.0). Las colecciones de `docs/pruebas/` están en su formato YAML y no se abren en Postman. Para pedir un token suelto también sirve Postman (ver [Tokens](#tokens)).

## Levantar el sistema desde un clon limpio

**1. Clonar y pasar a `develop`.**

```bash
git clone <url-del-repositorio>
cd tpi-backend-2026-club-astronomico
git switch develop
```

Por HTTPS, GitLab pide tu usuario y un *Personal Access Token*: con permiso `read_repository` alcanza para clonar, y para hacer push hace falta también `write_repository` (plan 6.1). Si Windows ya tiene guardadas tus credenciales de GitLab, no los pide.

**2. Crear el `.env`.** Nunca se sube. Los valores de `.env.example` sirven tal cual para desarrollo: las contraseñas dicen `cambiar` y el secreto de `club-servicio` es el de desarrollo, el mismo que tiene el realm (decisión 0001).

```bash
cp .env.example .env                          # bash
```
```powershell
Copy-Item .env.example .env                   # PowerShell
```

**3. Compilar.** Instala `club-commons` en el `.m2`, con sus tests, y empaqueta el Gateway y los tres servicios sin tests. La primera vez baja las dependencias de Maven, así que tarda varios minutos.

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

**6. Prueba rápida por el Gateway.** En PowerShell va `curl.exe`, no `curl`: en Windows PowerShell 5.1, `curl` es otro comando.

```powershell
curl.exe -s http://localhost:8080/actuator/health        # {"status":"UP"}
curl.exe -i http://localhost:8080/api/reservas/ping      # 401 con "codigo":"NO_AUTENTICADO"
```

En bash o Git Bash:

```bash
curl -s http://localhost:8080/actuator/health            # {"status":"UP"}
curl -i http://localhost:8080/api/reservas/ping          # 401 con "codigo":"NO_AUTENTICADO"
```

Con un token (ver "Un pedido suelto en Bruno", en [Tokens](#tokens)), `GET /api/reservas/ping`, `/api/socios/ping` y `/api/equipos/ping` responden 200 con `servicio` y `usuario`, que es el `sub` del token.

### Apagar

```bash
docker compose down        # apaga y conserva la base
docker compose down -v     # apaga y borra el volumen: base y realm vuelven a cargarse desde cero
```

Después de un `down -v`:

- el script de PostgreSQL (`infra/postgres/init/01-esquemas.sql`) se vuelve a ejecutar, porque solo corre con el volumen vacío;
- Keycloak reimporta el realm con claves de firma nuevas, así que **los tokens que tenías dejan de servir** (decisión 0007).

Si cambiás código, volvé a correr el paso 3 y después `docker compose up --build -d`.

**Después de traer cambios** (`git pull` o un merge de `develop`) que tocan algún `pom.xml` o `club-commons`, corré `./scripts/build-all.sh` en Git Bash (o el equivalente de PowerShell del paso 3) **antes** de `docker compose up --build -d`. El `--build` solo copia el JAR que ya está en `target/`: si no recompilás, la imagen nueva lleva el código viejo. Y si cambió la versión de `club-commons`, compilar un servicio sin instalarla antes falla con `Could not find artifact` (ver "Problemas frecuentes").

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
| Cupo chico (A) | `noches.visitantes-por-equipo: 2` | Implementado: lo trae el documento del perfil `demo` de `noches.yml` (MR !58) |
| Una línea por pedido (B) | `DispatcherServlet` en los tres servicios y `RoutePredicateHandlerMapping` en el Gateway, en DEBUG, para seguir un pedido por su traceId (decisión 0025) | Implementado (MR !54) |

El reloj, el cron y el cupo cambian solo en ms-observaciones: los demás servicios usan su reloj real. En el Gateway, ms-socios y ms-equipamiento el demo solo agrega la línea por pedido.

### El demo es otro proyecto de Docker

`docker-compose.demo.yml` declara `name: club-astronomico-demo`, y ese nombre reemplaza al del stack normal. Por eso:

- **Todos los comandos del demo llevan los mismos dos `-f`**, si no, actúan sobre el stack normal:
  ```bash
  docker compose -f docker-compose.yml -f docker-compose.demo.yml ps
  docker compose -f docker-compose.yml -f docker-compose.demo.yml logs -f ms-observaciones
  docker compose -f docker-compose.yml -f docker-compose.demo.yml down -v
  ```
- **Tiene su propia base.** El volumen es `club-astronomico-demo_postgres-data`, distinto del normal. Arranca con los datos de prueba (usuarios, socios, equipos y catálogo), porque se cargan en cada arranque, pero sin nada de lo que se haya creado en el stack normal.
- **Son siete contenedores, y los siete tienen que decir `(healthy)`.** El compose no le define un healthcheck a `wiremock`, pero su imagen trae uno propio.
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

Para un turno en esa fecha, el reloj del servicio tiene que estar antes. Si `DEMO_DESFASERELOJ` se calcula para que ms-observaciones crea que es el **18/10/2026 a las 08:30 UTC**, el turno queda a 2 días. Los bloques se corren **desde la raíz del repositorio**, porque escriben `docs/pruebas/proceso-a/.env` con una ruta relativa:

```powershell
# PowerShell
$env:DEMO_HORIZONS_URL = $null; $env:DEMO_OPENMETEO_URL = $null
$segundos = [long]([datetimeoffset]'2026-10-18T08:30:00Z' - [datetimeoffset]::UtcNow).TotalSeconds
$env:DEMO_DESFASERELOJ = "PT${segundos}S"
Set-Content -Path docs/pruebas/proceso-a/.env -Value "DESFASE_SEGUNDOS=$segundos" -Encoding ascii
docker compose -f docker-compose.yml -f docker-compose.demo.yml up --build -d
```
```bash
# bash o Git Bash (en macOS: date -j -u -f '%Y-%m-%dT%H:%M:%SZ' 2026-10-18T08:30:00Z +%s)
unset DEMO_HORIZONS_URL DEMO_OPENMETEO_URL
segundos=$(( $(date -u -d '2026-10-18T08:30:00Z' +%s) - $(date -u +%s) ))
export DEMO_DESFASERELOJ="PT${segundos}S"
echo "DESFASE_SEGUNDOS=$segundos" >| docs/pruebas/proceso-a/.env
docker compose -f docker-compose.yml -f docker-compose.demo.yml up --build -d
```

- **La primera línea borra los escenarios de WireMock** que hayan quedado en la terminal. Las colecciones B y D y algunos pedidos a mano del proceso A eligen `nublado`, `sin-soe` u otros; si siguen definidos, la CONFIRMADA de la colección A no sale. Sin las dos variables, WireMock usa `despejado`.
- El desfase es negativo (por ejemplo `PT-1426289S`), y Java lo acepta en ese formato.
- El mismo número de segundos queda en `docs/pruebas/proceso-a/.env` para la colección E2E (ver "Pruebas de punta a punta"). Ese archivo no se sube: lo ignora el `.gitignore` de la colección.
- El bloque de bash escribe con `>|` y no con `>`. Si la terminal tiene `noclobber` activado (`set -o noclobber`), `>` no pisa un `.env` que ya existe; `>|` lo pisa igual, con `noclobber` o sin él.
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

- Al pedir el token se abre el login de Keycloak: ahí elegís con qué usuario entrar, de la tabla de [Usuarios de prueba](#usuarios-de-prueba). La contraseña de todos es `club123`.
- Si querés cambiar de usuario y la herramienta entra directo con el anterior, es porque reusa la sesión de Keycloak: cerrá esa sesión o borrá las cookies de la herramienta.
- El token dura 5 minutos (el valor por defecto de Keycloak), así que hay que renovarlo seguido.

**Un pedido suelto en Bruno.** Sirve para probar un endpoint fuera de las colecciones, por ejemplo los pings del paso 6 de "Levantar":

1. *Create Collection*. En *Location*, fijate que la colección **no quede dentro del repositorio**, así no queda nada para subir por error. Después, en la lista de la izquierda, debajo de la colección, *+ Add request* (o Ctrl+N).
2. El método y la URL van en la barra de arriba del pedido, por ejemplo `GET http://localhost:8080/api/reservas/ping`. No la pegues en *Callback URL*: ese campo es del token.
3. Pestaña *Auth* → **OAuth 2.0** → *Grant Type* **Authorization Code**. Los campos salen de la tabla de arriba: *Callback URL* (la de Bruno), *Authorization URL*, *Access Token URL*, *Client ID* `club-web`, sin *Client Secret*, y *Scope* `openid`.
4. Activar *Use PKCE*. Bruno usa SHA-256 sin mostrarlo, y es lo que exige `club-web` (decisión 0007). *Token ID*, *Add token to* y *Refresh Token URL* se dejan como vienen.
5. *Get Access Token*: se abre el login de Keycloak. Entrar con un usuario de prueba y `club123`.
6. *Send*.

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

**Dar de alta un socio nuevo lleva dos pasos** (decisión 0023, punto 3), porque ms-socios no habla con Keycloak:

1. El administrador del realm crea el usuario en la consola de Keycloak (http://localhost:8180), con el rol SOCIO, y copia su `sub`.
2. `comision` hace `POST /api/socios` por el Gateway con ese `sub` como `id`. Tiene que ir tal cual, en minúsculas: si no tiene formato de UUID en minúsculas, responde 400 `VALIDACION` (decisión 0023, punto 2).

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

## Pruebas de punta a punta

Colecciones de [Bruno](https://www.usebruno.com/) en [`docs/pruebas/`](docs/pruebas/): una por proceso, una de los endpoints públicos de ms-socios y la matriz de autorización, con tokens reales de Keycloak (plan 8.1 y 8.2). Van por el Gateway, salvo los pedidos de la matriz que llaman directo a cada servicio. Están en el formato de Bruno 4.3 (YAML, `opencollection.yml`) y se probaron con Bruno 4.3.0. Las seis se corren contra el perfil `demo`.

| Colección | Qué prueba | Líder | MR | Documento | Corrida |
|---|---|---|---|---|---|
| [Proceso A](docs/pruebas/proceso-a/) | Hito 1: CONFIRMADA, CONDICIONAL, R8, 409 y 503. Rechazos por el socio: R1, R3 y R2. Rechazos por el equipo: R5 no apto y no operativo. V9 | D | !37, !49 y !52; V9 en el !54; R5 en el !96 | [07](docs/integrantes/d/07-readme-general.md), [09](docs/integrantes/d/09-proceso-a-reglas-socio.md) y [19](docs/integrantes/d/19-proceso-a-r5.md) de D | 04/11/2026 (A), 08/11/2026 y 17/11/2026 (D), en verde |
| [Proceso B](docs/pruebas/proceso-b/) | Hito 3a: la reevaluación horaria, y V7 (cierre automático) | D | !65; el 503 del Gateway en las pistas y en los Docs, en el !106; la pista de 5.4 con el 503 del !107, en el !108 | [10](docs/integrantes/d/10-proceso-b-e2e.md) y [22](docs/integrantes/d/22-proceso-b-503.md) de D | 10/11/2026 (D), en verde. El 21/11/2026 (D), una prueba dirigida del 503 del Gateway durante el arranque, no una corrida completa: el 503 en 1.1, 1.2 y 5.5, y un 500 del Gateway en 5.4, que C arregló en el !107 (ahora es 503) |
| [Proceso C](docs/pruebas/proceso-c/) | Hito 2: cierre, reasignación, V5 y V6. R20 y servicios internos detenidos | B | !62 y !71 | [08](docs/integrantes/b/08-proceso-c-e2e.md) y [09](docs/integrantes/b/09-servicios-caidos.md) de B | 09 y 10/11/2026 (B), en verde |
| [Proceso D](docs/pruebas/proceso-d/) | Hito 3b: noches públicas, R19, R20, y V8 | A | !69; el 503 del Gateway en los Docs y en las pistas, en el !102 | [13 de A](docs/integrantes/a/13-noches-e2e.md) | 10/11/2026 (A), en verde |
| [Socios públicos](docs/pruebas/socios-publicos/) | Fuera de los hitos: los endpoints públicos de ms-socios con los roles COMISION, INSTRUCTOR y SOCIO | A | !42 y !47 | [08 de A](docs/integrantes/a/08-socios-publicos.md), sección 13 | 04/11/2026 (A) |
| [Matriz de autorización](docs/pruebas/matriz/) | V4 d: un socio no da de alta un equipo (403 `PROHIBIDO`). La matriz de permisos del dominio §9 con tokens reales: los 403 por rol y en los endpoints de sistema, y los 401 directo contra cada servicio. Necesita el [`docker-compose.override.yml`](#swagger) como tercer `-f` | A | !75 | [14 de A](docs/integrantes/a/14-matriz-autorizacion.md) | 14/11/2026 (A), en verde |
| APIs externas caídas | V3 b: Horizons sin `$$SOE` (CONDICIONAL con `CIELO_SIN_VERIFICAR`), Open-Meteo con columnas incompletas (CONDICIONAL con `CLIMA_SIN_VERIFICAR`) y la caché con APIs reales. Son pedidos a mano en `proceso-a/02-manual` | C | !73 | [07 de C](docs/integrantes/c/07-apis-caidas.md) | C, por el Gateway (documento 07, sección 13). Open-Meteo caído también está en el criterio 4 de la colección del proceso B |

- **Si dejaste levantado el stack normal** (la guía de "Levantar el sistema" termina así), apagalo antes con `docker compose down`: los dos publican 8080 y 8180 ([El demo es otro proyecto de Docker](#el-demo-es-otro-proyecto-de-docker)).
- **Cada colección mueve el reloj de ms-observaciones a su manera** y escribe su propio `.env` en su carpeta. Los bloques para levantar el demo están en la documentación de cada colección (*Docs* en Bruno) y en su documento. Qué pide cada una antes de empezar y para repetirla:

  | Colección | Antes de empezar | Para repetirla | `.env` y variables que lee |
  |---|---|---|---|
  | Proceso A | `down -v` solo si antes se corrió otra colección | Sin `down -v`, si se corrieron `03-limpieza`, `03-limpieza/04-socio-inicial` y `03-limpieza/06-instructor-repara` | `proceso-a/.env`: `DESFASE_SEGUNDOS`, y `SOCIOS_DETENIDO` para el 503 |
  | Proceso B | `down -v`, en su "Arranque desde cero" | Desde cero. Si una corrida quedó por la mitad, `03-limpieza` cancela lo que quedó activo; una inasistencia o una suspensión piden `down -v` | `proceso-b/.env`: `DESFASE_SEGUNDOS`, `CONFIGURACION` y `SOCIOS_DETENIDO` (criterio 5). V7 escribe además `proceso-a/.env` |
  | Proceso C | `down -v` si ya se corrió esta colección o la del proceso A | Siempre con `down -v` | `proceso-c/.env`: `DESFASE_SEGUNDOS`, y `OBSERVACIONES_DETENIDO` y `CIRCUITO` en los pedidos a mano |
  | Proceso D | `down -v`, en su "Arranque desde cero" | Sin `down -v`, si llegó al reinicio `cierre` y después se corrió `03-limpieza` | `proceso-d/.env`: `DESFASE_SEGUNDOS` y `CONFIGURACION` |
  | Socios públicos | No hace falta | Sin `down -v`: cada corrida crea un socio nuevo, con id al azar, y lo deja. `down -v` solo para volver a la base inicial; después, cerrar y abrir Bruno antes de pedir los tokens | Ninguno |
  | Matriz | No hace falta (con el override) | Sin `down -v`, si cada pedido respondió lo esperado: así ninguno crea ni cambia datos | Ninguno |

  - **En un clon nuevo no existe ningún `.env` de colección:** los escribe el bloque que levanta el demo de cada una, y los pedidos a mano agregan su variable. No se suben: los ignora el `.gitignore` de cada colección.
  - **Después de un `down -v` hay que pedir de nuevo todos los tokens:** Keycloak reimporta el realm con claves de firma nuevas (ver [Apagar](#apagar)).
- **La matriz necesita además el override,** porque llama directo a 8081, 8082 y 8083. Se crea como dice [Swagger](#swagger) y va como tercer `-f`:
  ```bash
  docker compose -f docker-compose.yml -f docker-compose.demo.yml -f docker-compose.override.yml up --build -d
  ```
- **Las instrucciones de B, C y D no se copian acá:** están en el documento de cada una, y el README solo enlaza (plan 7.4).

### Proceso A: crear una reserva

Colección en [`docs/pruebas/proceso-a/`](docs/pruebas/proceso-a/), con los cinco resultados del Hito 1 (plan 8.2, etapa 5), los rechazos por el socio (D.5, MR !52) y los rechazos por el equipo (R5, [documento 19](docs/integrantes/d/19-proceso-a-r5.md)).

#### Qué prueba

| Carpeta | Usuario | Pedido | Resultado esperado |
|---|---|---|---|
| `00-preparacion` | `socio.pleno` | Ping, catálogo, equipos y un pedido sin token | El token es de `socio.pleno`, los ids del entorno existen (el telescopio principal es AMBAS, AVANZADA y OPERATIVO, para R3; el Dobson B está OPERATIVO, para R5) y el Gateway responde 401 sin token |
| `01-hito-1` | `socio.pleno` | Marte con el Refractor (2) en el turno fijo | 201 **CONFIRMADA** |
| | | Marte con el Refractor a +20 días | 201 **CONDICIONAL** |
| | | M31 (5) con el Dobson A (3) a +3 días | 422 `R8_ALTURA_MINIMA` |
| | | El mismo turno y el mismo equipo que la CONFIRMADA | 409 `SOLAPAMIENTO` |
| | | El telescopio principal (AVANZADA), con habilitación BASICA | 422 `R3_SIN_HABILITACION` |
| | | M31 (CIELO_PROFUNDO) con el Refractor (PLANETARIA) a +5 días | 422 `R5_EQUIPO_NO_APTO` |
| `01-hito-1/05-r1-socio-moroso` | `socio.moroso` | Ping y una reserva con la cuota atrasada | 422 `R1_SOCIO_NO_HABILITADO` |
| `01-hito-1/07-r2-socio-inicial` | `socio.inicial` | Ping, una primera reserva (llena su cupo de 1) y otra en la misma semana | 201, y después 422 `R2_CUPO_AGOTADO` |
| `01-hito-1/09-r5-equipo-no-operativo` | `instructor`, y `socio.pleno` en dos pedidos con auth propia | Ping, rotura del Dobson B (4), ping de `socio.pleno`, M31 con el Dobson B a +8 días, ping y reparación | 201 `FUERA_DE_SERVICIO`, 422 `R5_EQUIPO_NO_OPERATIVO` y 200 `OPERATIVO` |
| `02-manual` | `socio.pleno` | Con ms-socios detenido | 503 `SERVICIO_NO_DISPONIBLE` |
| | | `02-v9-traceid.yml` | 422 R8; lo que se verifica está en los logs (ver [Trazabilidad (V9)](#trazabilidad-v9)) |
| | | Pedidos de C para las APIs externas (MR !73): V3 b con Horizons sin `$$SOE`, Open-Meteo sin verificar, sus cancelaciones y `05-cache-real` | CONDICIONAL con `CIELO_SIN_VERIFICAR` o `CLIMA_SIN_VERIFICAR`; la caché, en los logs. Cómo se corren: [documento 07 de C](docs/integrantes/c/07-apis-caidas.md) |
| `03-limpieza` | `socio.pleno` | Cancela lo que se creó, y la reserva del Dobson B si R5 no la frenó | 200 `CANCELADA`, o 404 si no había nada que cancelar |
| `03-limpieza/04-socio-inicial` | `socio.inicial` | Cancela la primera reserva de R2 | 200 `CANCELADA`, o 404 |
| `03-limpieza/06-instructor-repara` | `instructor` | Repara el Dobson B, por si una corrida se cortó con el equipo roto | 200 `OPERATIVO`, o 409 `TRANSICION_INVALIDA` si ya estaba OPERATIVO (lo normal) |

- Cada pedido controla el código HTTP y, en los errores, el `codigo` del ProblemDetail.
- El ping de cada subcarpeta controla que el token sea del usuario esperado. Si falla, el problema es el token y no la regla.
- M31 sirve para R8 cualquier día: desde la latitud del club nunca sube más de unos 14°, y su elevación se calcula en el servicio, sin Horizons.
- La limpieza deja que la colección se pueda volver a correr. Si un pedido no creó nada, la cancelación apunta a la reserva `0`, que no existe: el 404 `RESERVA_NO_ENCONTRADA` se toma como "nada que cancelar".

#### Por qué la CONFIRMADA tiene fecha fija

Las respuestas guardadas de WireMock son del 20/10/2026, de 08:30 a 09:30 UTC (ver "Las respuestas guardadas tienen fecha fija", en "Perfil demo"). Es el único turno que el demo puede confirmar.

- Con esos datos, el evaluador da FACTIBLE:
  - Marte, entre 26,18° y 31,2° (R8);
  - el Sol, entre −25° y −27° (R9);
  - nubosidad 15 %, viento 10 km/h y humedad 60 % (R11).
- **El Sol del fixture no es real:** ese día el Sol sale en Buenos Aires cerca de las 09:10 UTC, y con datos reales R9 rechazaría el turno. El demo prueba el recorrido con datos controlados.
- El demo se levanta con el reloj de ms-observaciones en el 18/10/2026 a las 08:30 UTC, y el turno queda a 2 días.
- Los demás turnos se calculan en el script de la colección, relativos al "ahora" del servidor: `hora real + DESFASE_SEGUNDOS`.
- El primer pedido controla que el desfase de la colección coincida con el del servidor.

**Pendiente (C):** con fixtures que sigan la fecha del pedido, la CONFIRMADA también podría ser relativa.

#### Cómo correrla

1. En Bruno, *Open Collection* sobre `docs/pruebas/proceso-a/`. Elegir el entorno `demo`.
2. Compilar (paso 3 de "Levantar el sistema") y levantar el demo con el desfase calculado: el bloque de [Las respuestas guardadas tienen fecha fija](#las-respuestas-guardadas-tienen-fecha-fija), desde la raíz del repositorio. Ese bloque también escribe `docs/pruebas/proceso-a/.env` con `DESFASE_SEGUNDOS`. Si está levantado el stack normal, apagarlo antes con `docker compose down`. Si ya se corrió alguna colección, empezar con `docker compose -f docker-compose.yml -f docker-compose.demo.yml down -v`.
3. Esperar a que los siete contenedores digan `(healthy)`.
4. **Pedir solo el token de la colección,** como `socio.pleno` (contraseña `club123`): clic en el nombre de la colección → pestaña *Auth* (OAuth 2.0) → *Get Access Token*. Lo heredan todos los pedidos que no están en una subcarpeta con su propio usuario, salvo `04-sin-token`.

   **Las subcarpetas piden su login cuando el *Runner* llega a ellas:** `socio.moroso` en `05-r1-socio-moroso`, `socio.inicial` en `07-r2-socio-inicial` y `03-limpieza/04-socio-inicial`, e `instructor` en `09-r5-equipo-no-operativo` y `03-limpieza/06-instructor-repara`. Bruno guarda un token por `tokenConfig.id` y lo comparte entre las carpetas que tienen el mismo: solo vuelve a pedir el login cuando venció el último token de ese usuario (duran 5 minutos). En `09-r5-equipo-no-operativo`, los dos pedidos de `socio.pleno` tienen su propia auth con el `tokenConfig.id` de la colección, y usan su token. Así se corrió dos veces seguidas el 17/11/2026 ([documento 19](docs/integrantes/d/19-proceso-a-r5.md), sección 13).

   **No conviene pedir todos los tokens al principio.** En la corrida del 08/11/2026, después de pedir los tres juntos, el token de la colección quedó con el último usuario que inició sesión, y no se identificó la causa ([documento 09](docs/integrantes/d/09-proceso-a-reglas-socio.md), sección 13). El ping de cada carpeta lo detecta: si responde con otro `sub`, su mensaje dice qué hacer (borrar el token en esa *Auth* y pedirlo de nuevo con el usuario que corresponde).

   **Cambiar de usuario tiene un paso a mano.** Cada URL de autorización lleva `prompt=login` y un `login_hint` con el usuario, pero si hay una sesión de Keycloak abierta, `login_hint` no se aplica: Keycloak deja fijo el usuario anterior. Hay que tocar ↻ (*Restart login*) y escribir el usuario. Si el usuario fijo ya es el que corresponde, alcanza con la contraseña.

   Si Keycloak no responde, Bruno no manda los pedidos: antes intenta pedir el token.
5. **Ocho corridas del *Runner*, en este orden,** porque el *Runner* de una carpeta no entra a sus subcarpetas: `00-preparacion` → `01-hito-1` → `01-hito-1/05-r1-socio-moroso` → `01-hito-1/07-r2-socio-inicial` → `01-hito-1/09-r5-equipo-no-operativo` → `03-limpieza` → `03-limpieza/04-socio-inicial` → `03-limpieza/06-instructor-repara`.

   **Si una corrida se cortó con el Dobson B roto** (entre la rotura y la reparación de `09-r5-equipo-no-operativo`), la siguiente se frena en `00-preparacion/03-equipos` con "quedó roto de una corrida cortada". Correr `03-limpieza/06-instructor-repara` (como `instructor`), que lo deja OPERATIVO, y empezar de nuevo por `00-preparacion`. Ningún otro pedido usa el Dobson B, así que los demás resultados no cambian.
6. **El 503, a mano,** desde la raíz del repositorio. Los `docker compose` sirven igual en PowerShell y en Git Bash.
   ```bash
   docker compose -f docker-compose.yml -f docker-compose.demo.yml stop ms-socios
   ```
   - Agregar `SOCIOS_DETENIDO=si` al `.env` de la colección:
     ```powershell
     Add-Content -Path docs/pruebas/proceso-a/.env -Value "SOCIOS_DETENIDO=si" -Encoding ascii
     ```
     ```bash
     echo "SOCIOS_DETENIDO=si" >> docs/pruebas/proceso-a/.env
     ```
   - Enviar el pedido de `02-manual`. **El 503 tarda entre 7 y 13 s:** las esperas entre los cuatro intentos suman 3,5 s (decisión 0006), y en el demo cada intento tarda además en fallar. Se midieron 7,5 s ([documento 09 de B](docs/integrantes/b/09-servicios-caidos.md), sección 13.3), 9,5 s ([documento 14 de D](docs/integrantes/d/14-verificacion-hito-3.md), paso 21) y 12,2 s (D, 15/11/2026, el primer pedido después de levantar el demo).
   - Después, levantar ms-socios otra vez y borrar esa línea:
     ```bash
     docker compose -f docker-compose.yml -f docker-compose.demo.yml start ms-socios
     ```
     ```powershell
     Set-Content -Path docs/pruebas/proceso-a/.env -Value (Get-Content docs/pruebas/proceso-a/.env | Where-Object { $_ -ne "SOCIOS_DETENIDO=si" }) -Encoding ascii
     ```
     ```bash
     sed -i '/^SOCIOS_DETENIDO=/d' docs/pruebas/proceso-a/.env
     ```
   - Para ver cómo quedó: `Get-Content docs/pruebas/proceso-a/.env` en PowerShell o `cat docs/pruebas/proceso-a/.env` en bash. Con ms-socios detenido tiene dos líneas, `DESFASE_SEGUNDOS=…` y `SOCIOS_DETENIDO=si`; al terminar, solo la primera.
   - El pedido no sale si falta esa línea, así el *Runner* no lo manda por error con ms-socios andando.

#### Verificar con el `SociosClient` real

Es el camino por defecto. `docker-compose.demo.yml` activa solo el perfil `demo`, así que los pasos de "Cómo correrla" ya usan el `SociosClient` real, ms-socios y Keycloak. No hace falta ningún archivo más.

Corrida de A del 04/11/2026, sin el perfil `fake` ([documento 07 de A](docs/integrantes/a/07-obs-socios-client.md), sección 13):

| Carpeta | Resultado |
|---|---|
| `00-preparacion` | Todo en verde |
| `01-hito-1` | Los cuatro en verde: CONFIRMADA, CONDICIONAL, 422 `R8_ALTURA_MINIMA` y 409 `SOLAPAMIENTO` |
| `02-manual` | Con ms-socios detenido: 503 `SERVICIO_NO_DISPONIBLE` |
| `03-limpieza` | En verde. Cancelar la reserva de R8 da 404 `RESERVA_NO_ENCONTRADA`, que es lo esperado: el 422 no crea la reserva |

Los rechazos por el socio (R1, R3 y R2) los corrió D el 08/11/2026, dos veces completas y en verde, también con el `SociosClient` real ([documento 09](docs/integrantes/d/09-proceso-a-reglas-socio.md), sección 13).

Los rechazos por el equipo (R5) los corrió D el 17/11/2026, con las ocho corridas dos veces completas y en verde, y además una corrida cortada con el Dobson B roto ([documento 19](docs/integrantes/d/19-proceso-a-r5.md), sección 13).

La colección no prueba todo el `SociosClient` de punta a punta. Solo consulta la elegibilidad de un socio que existe, y sus cancelaciones están lejos del turno, así que no generan inasistencias (R15). `registrarInasistencia` y el 404 de un socio inexistente están cubiertos solo contra un ms-socios simulado, en los tests de ms-observaciones.

#### Verificar sin el `SociosClient` real: perfil `fake`

Sirve para probar ms-observaciones sin ms-socios ni ms-equipamiento. Hasta el MR !38 era el único camino, porque sin el `SociosClient` real todo `POST /api/reservas` terminaba en 500. El perfil `fake` se suma a ms-observaciones con un archivo **fuera del repositorio**: así nunca se carga solo ni se puede commitear por error.

```yaml
# ..\demo-fake.yml (en la carpeta que contiene el repositorio)
services:
  ms-observaciones:
    environment:
      SPRING_PROFILES_ACTIVE: demo,fake
```
```bash
docker compose -f docker-compose.yml -f docker-compose.demo.yml -f ../demo-fake.yml up --build -d
```

Los demás comandos de esa sesión (`ps`, `logs`, `down -v`) usan los mismos tres `-f`.

Con `fake` se activan `FakeSociosClient`, `FakeEquipamientoClient`, `FakeEvaluadorFactibilidad`, `FakeNocheConsultas` y `FakeNochePublicaService`. El evaluador falso responde siempre `FACTIBLE`. Por eso:

| Resultado | Con el perfil `fake` | Corrida del 03/11/2026 |
|---|---|---|
| CONFIRMADA | Verifica el recorrido completo (token PKCE, Gateway, controller, base y DTO), pero **no** la evaluación de factibilidad | Pasó |
| 409 `SOLAPAMIENTO` | Se verifica igual que sin `fake`: R17 consulta la base | Pasó |
| CONDICIONAL | Falla a propósito: queda CONFIRMADA | Falló como se esperaba |
| 422 R8 | Falla a propósito: queda CONFIRMADA, y `03-limpieza` la cancela | Falló como se esperaba |
| 503 | No se puede verificar: el cliente falso nunca falla | No se corrió |

Con el perfil `fake` se verifican solo la CONFIRMADA y el 409. Los cinco resultados se verificaron con el `SociosClient` real (ver arriba).

### Trazabilidad (V9)

Con el perfil `demo`, un pedido por el Gateway deja el mismo traceId en los cuatro contenedores (decisión 0025, [documento 10 de B](docs/integrantes/b/10-trazabilidad.md)):

1. Levantar el demo y pedir el token de la colección del proceso A como `socio.pleno` (pasos 2 a 4 de [Cómo correrla](#cómo-correrla), arriba).
2. Enviar a mano [`docs/pruebas/proceso-a/02-manual/02-v9-traceid.yml`](docs/pruebas/proceso-a/02-manual/02-v9-traceid.yml). Es M31 con el Dobson A: responde 422 `R8_ALTURA_MINIMA` y no crea nada, así que se puede repetir.
3. Copiar el traceId de la línea `Route matched: reservas` del Gateway. El comando devuelve una línea por cada pedido de la corrida, y la de V9 es la última. El traceId son los 32 caracteres antes del guion, entre corchetes, después del nombre del hilo:
   ```bash
   docker compose -f docker-compose.yml -f docker-compose.demo.yml logs api-gateway | grep "Route matched: reservas"
   ```
   ```powershell
   docker compose -f docker-compose.yml -f docker-compose.demo.yml logs api-gateway | Select-String "Route matched: reservas"
   ```
4. Buscarlo en todos los contenedores. Tiene que aparecer en `api-gateway`, `ms-observaciones`, `ms-equipamiento` y `ms-socios`:
   ```bash
   docker compose -f docker-compose.yml -f docker-compose.demo.yml logs | grep <traceId>
   ```
   ```powershell
   docker compose -f docker-compose.yml -f docker-compose.demo.yml logs | Select-String <traceId>
   ```

**Sin el demo,** el traceId viaja igual entre los cuatro servicios, pero solo aparece en las líneas que escribe cada uno (advertencias, errores, avisos). Un pedido que sale bien no escribe nada en el Gateway, ms-socios ni ms-equipamiento: por eso V9 se muestra con el demo, que agrega una línea por pedido.

### Proceso B: reevaluación horaria

Colección en [`docs/pruebas/proceso-b/`](docs/pruebas/proceso-b/) (D.2, MR !65). Instrucciones completas y corrida: [documento 10 de D](docs/integrantes/d/10-proceso-b-e2e.md).

- **Qué prueba:** seis criterios, todos con una reserva de `socio.pleno` en el turno fijo de WireMock:
  1. CONDICIONAL → CONFIRMADA cuando llega el pronóstico;
  2. `CLIMA_DESFAVORABLE` a más de 24 h: sigue confirmada, con la advertencia;
  3. cancelación por clima a 24 h o menos (R14);
  4. Open-Meteo caído: `ESTADO_NO_CONFIRMADO`, sin cancelar (dominio §8);
  5. `REACOMODO_PENDIENTE` al llegar el turno: CANCELADA con `EQUIPO_NO_DISPONIBLE`. Aquí `instructor` rompe y repara el Refractor;
  6. V7: cierre automático después de 24 h. Usa además `01-hito-1/01-confirmada` de la colección del proceso A, sin su limpieza, y un bloque que escribe `docs/pruebas/proceso-a/.env`. Abrí en Bruno la colección del proceso A del mismo clon.
- **Cómo:** cada criterio reinicia **solo ms-observaciones** con un reloj y un escenario de WireMock. Los bloques de cada configuración están en la documentación de la colección. El resultado se ve en el log de ms-observaciones y en el `GET` de la reserva.
- **A mano:** `02-manual`, el traceId de una pasada de la reevaluación en ms-observaciones y ms-equipamiento.

### Proceso C: cierre y reasignación

Colección en [`docs/pruebas/proceso-c/`](docs/pruebas/proceso-c/) (B, MR !62 y !71). Instrucciones completas y corrida: [documento 08](docs/integrantes/b/08-proceso-c-e2e.md) y [documento 09](docs/integrantes/b/09-servicios-caidos.md) de B. El recorrido del proceso está en [`docs/procesos/proceso-c.md`](docs/procesos/proceso-c.md).

- **Qué prueba:** diez recorridos:
  - cierre normal con horas de uso, e inasistencia al cerrar con `asistio: false`;
  - V5: daño de un equipo y reasignación a un equivalente, o CANCELADA con `EQUIPO_NO_DISPONIBLE` si no hay;
  - equivalente ocupado por una noche: el Dobson B está comprometido en una noche pública, así que la reasignación no lo usa;
  - V6: tres inasistencias, suspensión y 422 R1;
  - R20 desde el evento de un equipo roto: la noche pierde un equipo y, sin el último, pasa a CHARLA;
  - y tres a mano: ms-observaciones detenido (el evento queda pendiente y se entrega al volver), el evento atrasado de un equipo ya reparado (decisión 0029) y el circuit breaker de ms-socios (503 sin esperar).
- **Cómo:** el reloj de ms-observaciones va 25 h adelante (`PT90000S`), fijado explícito al levantar, y se adelanta entre la fase A y la B. Los pedidos a mano están en `02-manual` y `06-manual-servicios-caidos`.

### Proceso D: noches públicas

Colección en [`docs/pruebas/proceso-d/`](docs/pruebas/proceso-d/) (A, MR !69). Instrucciones completas y corrida: [documento 13 de A](docs/integrantes/a/13-noches-e2e.md).

- **Qué prueba:**
  - crear una noche, y V8: una noche a 47 h 59 min se rechaza;
  - inscripciones hasta llenar el cupo, la lista de espera y la promoción cuando una confirmada cancela;
  - R20: un equipo roto baja el cupo, y sin el último la noche pasa a CHARLA;
  - R19: con mal pronóstico a 24 h o menos la noche pasa a CHARLA, y su equipo queda libre para reservas;
  - el fin de la noche: queda FINALIZADA.
- **Cómo:** con el cupo chico del demo (2 visitantes por equipo). Cada configuración reinicia solo ms-observaciones con un reloj y un escenario de Open-Meteo.
- **A mano:** `02-manual`, el autorregistro de un visitante nuevo en Keycloak y su inscripción.

## Problemas frecuentes

| Síntoma | Causa | Qué hacer |
|---|---|---|
| `Could not find artifact ar.edu.utn.frc.club:club-commons:jar:1.1.1` | `club-commons` no está en tu `.m2`, o cambió de versión al traer `develop` | Correr el paso 3 (`build-all.sh`) |
| `required variable POSTGRES_PASSWORD is missing a value: definir en .env` | Falta el `.env` | Paso 2 |
| `/usr/bin/env: 'bash\r'` o `$'\r': command not found` | Un `.sh` o un `mvnw` quedó con finales de línea de Windows (CRLF) | `.gitattributes` los fuerza a LF al hacer checkout. Borrá el archivo y restauralo: `rm scripts/build-all.sh && git checkout -- scripts/build-all.sh`, o en PowerShell `Remove-Item scripts/build-all.sh; git checkout -- scripts/build-all.sh`. No lo guardes con CRLF desde el editor |
| `bash` desde PowerShell no encuentra Java, o abre Linux | Ese `bash` es el de WSL | Usar Git Bash, o el equivalente de PowerShell del paso 3 |
| Después de cambiar una contraseña del `.env`, un servicio no conecta a la base | El script de PostgreSQL solo corre con el volumen vacío | `docker compose down -v` y volver a levantar |
| 401 con un token que antes andaba | Venció (5 min) o hubo un `down -v` y Keycloak cambió las claves | Pedir un token nuevo |
| `port is already allocated` en 8080 u 8180 | Están levantados el stack normal y el demo, u otro programa usa el puerto | `down` del otro stack |
| `POST /api/reservas` responde 500 `ERROR_INTERNO` | Puede ser que la imagen de ms-observaciones sea de antes del MR !38, sin el `SociosClient` real: con esa versión, todo `POST /api/reservas` terminaba en 500. Otra causa es que ms-socios le haya respondido 400, 401 o 403 a ms-observaciones: es un error nuestro y no se reintenta ([documento 07 de A](docs/integrantes/a/07-obs-socios-client.md), 4.2) | En `docker compose logs ms-observaciones`, buscar la línea `500 en POST /api/reservas` y la excepción que sigue. Si es una `HttpClientErrorException`, la causa es la respuesta de ms-socios. Si la excepción menciona `SociosClient`, la imagen puede ser vieja: compilar otra vez (paso 3) y `docker compose up --build -d` |
| `socio.suspendido` ya no está suspendido | Su suspensión dura 30 días desde la primera carga del volumen | `docker compose down -v` |
| Bruno no manda ningún pedido: "No se pudo leer DESFASE_SEGUNDOS" | Falta `docs/pruebas/proceso-a/.env`, o se escribió a mano con otro nombre | Levantar el demo con el bloque que calcula `DEMO_DESFASERELOJ`: también escribe ese archivo |
| Falla el test "el desfase de la colección coincide con DEMO_DESFASERELOJ" | El demo se volvió a levantar con otro desfase y el `.env` quedó viejo, o al revés | Repetir el bloque del desfase completo, con el `up` |
| `cannot overwrite existing file` al correr el bloque del desfase en bash | La terminal tiene `noclobber` activado y el bloque se copió con `>`, que no pisa el `.env`. Los comandos que siguen corren igual, así que el demo se levanta con el desfase nuevo y el `.env` queda con el viejo | Usar `>|`, como en el bloque actual, y repetirlo completo, con el `up` |
| En Bruno, una URL con `?param=valor` escrita a mano desaparece al guardar | Bruno 4.3 guarda los parámetros en la tabla *Params*, no en la URL | Cargarlos en *Params*. La colección del proceso A no usa ninguno |
| `git diff` o `git log` no vuelve a la terminal | Abrió el paginador | Apretar `q`. Para no usarlo: `git --no-pager diff` |

## Documentación

### Fuentes de verdad

Si dos documentos dicen cosas distintas, manda el de más arriba, salvo una decisión posterior, que modifica a los dos primeros en lo que dice:

1. [`docs/dominio-v4.md`](docs/dominio-v4.md) (también en [PDF](docs/dominio-v4.pdf)): reglas R1–R20, procesos A–D, fallas, permisos y estados de la reserva.
2. [`docs/plan-v2.md`](docs/plan-v2.md): decisiones técnicas, reparto de tareas, nombres y contratos (Anexo A) y reglas de implementación (Anexo C).
3. [`docs/decisiones/`](docs/decisiones/): lo que el equipo resolvió después del plan (tabla de abajo).

Además:

- [`docs/reglas-del-equipo.md`](docs/reglas-del-equipo.md): reglas de trabajo del equipo. No agrega reglas propias.
- [`CONTRIBUTING.md`](CONTRIBUTING.md): ramas, commits, Merge Requests, dueñas de archivos y secretos.
- [Plantilla de Merge Request](.gitlab/merge_request_templates/Default.md).

### Guía de despliegue por proceso

[`docs/guia-despliegue.md`](docs/guia-despliegue.md): cómo levantar el sistema y el perfil `demo`, cómo correr la colección de cada proceso en Bruno, qué tiene que responder cada pedido y qué significa cada código HTTP. Sirve para preparar la presentación; las instrucciones finas siguen en los *Docs* de cada colección.

### Arquitectura

- [C1 · contexto](docs/C1_contexto.png) y [C2 · contenedores](docs/C2_contenedores.png). El C2 es el PNG original, sin fuente editable en el repositorio, y en la flecha a `ms-socios` no muestra `/api/habilitaciones/**`, aunque el Gateway también la enruta ahí (nota en [`arquitectura.md`](docs/arquitectura.md)). La vista de trazabilidad es [`C2_trazabilidad.png`](docs/C2_trazabilidad.png), y su fuente editable es [`C2_trazabilidad.puml`](docs/C2_trazabilidad.puml). Los mantiene C alineados con lo desplegado.
- [`docs/arquitectura.md`](docs/arquitectura.md) (C, MR !57, !80 y !105): C1 y C2 comentados, trazabilidad de los pedidos (V9), zona de confianza y seguridad, estrategia de persistencia y el esquema relacional de las noches públicas.

### Decisiones

Una decisión por archivo, con contexto, decisión, alternativas y consecuencias. El estado de cada una (propuesta o aceptada, y en qué MR) está en su encabezado.

| N.º | Tema | Propone |
|---|---|---|
| [0001](docs/decisiones/0001-variables-de-entorno.md) | Variables de entorno | B |
| [0002](docs/decisiones/0002-errores-de-commons.md) | Errores de club-commons y versión de Spring Boot | B |
| [0003](docs/decisiones/0003-equipamiento.md) | ms-equipamiento: lo que el plan no define | B |
| [0004](docs/decisiones/0004-commons-1.0.1-webmvctest.md) | club-commons 1.0.1: el manejador de errores en los `@WebMvcTest` | B |
| [0005](docs/decisiones/0005-esqueleto-ms-observaciones.md) | Esqueleto de ms-observaciones | D |
| [0006](docs/decisiones/0006-clientes-http-observaciones.md) | Clientes HTTP de ms-observaciones | B |
| [0006](docs/decisiones/0006-contrato-catalogo.md) | Cuerpos y unidades del catálogo | C |
| [0007](docs/decisiones/0007-realm-semilla-y-datos-keycloak.md) | Realm de Keycloak: semilla con ids fijos | A |
| [0008](docs/decisiones/0008-reserva-state.md) | Reserva con State | D |
| [0009](docs/decisiones/0009-proveedor-efemerides.md) | Firma del proveedor de efemérides | C |
| [0010](docs/decisiones/0010-strategy-factibilidad.md) | Interfaz interna de Strategy para factibilidad | C |
| [0011](docs/decisiones/0011-commons-seguridad.md) | club-commons 1.1.0: paquete `seguridad/` | A |
| [0012](docs/decisiones/0012-aplicacion-de-r4.md) | Cómo se aplica R4 en ms-socios | A |
| [0013](docs/decisiones/0013-proceso-a-reservas.md) | Proceso A: crear y modificar reservas | D |
| [0014](docs/decisiones/0014-consulta-y-cancelacion-reservas.md) | Consulta y cancelación de reservas | D |
| [0015](docs/decisiones/0015-cierre-sesion.md) | Cierre de sesión y cierre automático | B |
| [0016](docs/decisiones/0016-ventana-y-limite-de-r4.md) | R4: límite superior de la ventana | A |
| [0017](docs/decisiones/0017-reevaluacion-horaria.md) | Reevaluación horaria | D |
| [0018](docs/decisiones/0018-reasignacion.md) | Reasignación de reservas (R16) | B |
| [0019](docs/decisiones/0019-noche-consultas-y-quitar-equipo-acotado.md) | `NocheConsultas` real y `NochePublicaService` acotado | A |
| [0020](docs/decisiones/0020-reserva-version.md) | Bloqueo optimista en la reserva | D |
| [0021](docs/decisiones/0021-socios-client-fake.md) | `SociosClient` real: el fake se mantiene | A |
| [0022](docs/decisiones/0022-revision-integracion-b.md) | Revisión de integración: equipo incompleto, tiempos de los tests y club-commons 1.1.1 | B |
| [0023](docs/decisiones/0023-socios-endpoints-publicos.md) | ms-socios: endpoints públicos, lo que el plan no define | A |
| [0024](docs/decisiones/0024-noches-crear.md) | Noches públicas: crear y consultar | A |
| [0025](docs/decisiones/0025-trazabilidad.md) | Trazabilidad: el mismo traceId en el Gateway y en los tres servicios | B |
| [0026](docs/decisiones/0026-noches-inscripciones.md) | Noches públicas: inscripciones, lista de espera y concurrencia | A |
| [0027](docs/decisiones/0027-reasignacion-concurrente.md) | Reasignación: el evento y la reevaluación sobre la misma reserva | B |
| [0028](docs/decisiones/0028-noches-r19-r20.md) | Noches públicas: R19, R20 y fin de la noche | A |
| [0029](docs/decisiones/0029-evento-atrasado.md) | Evento atrasado: R20 solo si el equipo sigue sin estar operativo | B |
| [0030](docs/decisiones/0030-noche-franja-en-el-cuerpo.md) | Noches públicas: la franja invertida se rechaza al validar el cuerpo | A |

Hay dos archivos con el número 0006, uno de B y otro de C. La 0007 lo aclara y sigue con la numeración siguiente.

### Contratos

Copias del Anexo A del plan, con lo que agregaron las decisiones. Tienen que coincidir con él.

| Contrato | Proveedora | Qué define |
|---|---|---|
| [`socios.md`](docs/contratos/socios.md) | A | Endpoints internos de ms-socios: elegibilidad e inasistencias |
| [`equipamiento.md`](docs/contratos/equipamiento.md) | B | Endpoints internos de ms-equipamiento |
| [`eventos.md`](docs/contratos/eventos.md) | B | Aviso de equipos no operativos a ms-observaciones |
| [`interfaces-observaciones.md`](docs/contratos/interfaces-observaciones.md) | Cada interfaz, la suya (el archivo es de D) | Interfaces Java de ms-observaciones (A.6) y sus adiciones; también los cuerpos del catálogo (C) |

### Catálogo de errores

[`docs/errores.md`](docs/errores.md): cada `codigo` de ProblemDetail del Gateway y de los tres servicios, con su HTTP, quién lo responde, cuándo y qué test o pedido de colección lo prueba. Marca los que no están en el Anexo A.4 y los que no tienen prueba. Cada dueña confirma sus filas.

### Recorridos de los procesos

Recorridos de punta a punta en `docs/procesos/`. Cada uno lo escribe alguien que no programó ese proceso y lo revisa su autora principal (plan 7.4).

| Proceso | Escribe | Revisa | Estado |
|---|---|---|---|
| A · Crear una reserva ([`proceso-a.md`](docs/procesos/proceso-a.md)) | C | D | Escrito por C (MR !74, [documento 08 de C](docs/integrantes/c/08-proceso-a.md)), revisado por D después del merge (15/11/2026) y corregido por C en el MR !99 |
| B · Reevaluación horaria ([`proceso-b.md`](docs/procesos/proceso-b.md)) | A | D | Escrito por A (MR !76, [documento 15](docs/integrantes/a/15-proceso-b.md)) y revisado por D. Actualizado por A en los MR !93 ([documento 20 de A](docs/integrantes/a/20-warn-noches-y-avisos.md)), !95 y !102 (las noches que no fallaron quedan con R20 aplicada, también en CHARLA) |
| C · Cierre y reasignación ([`proceso-c.md`](docs/procesos/proceso-c.md)) | D | B | Escrito por D (MR !68, [documento 11](docs/integrantes/d/11-proceso-c.md)) y revisado por B. Actualizado con la decisión 0029 y los seis pasos de la reevaluación ([documento 16](docs/integrantes/d/16-pendientes-documentacion.md)) |
| D · Noches públicas ([`proceso-d.md`](docs/procesos/proceso-d.md)) | B | A | Escrito por B (MR !85, [documento 13 de B](docs/integrantes/b/13-proceso-d.md)), actualizado por A en el MR !95 (la 0030 y el WARN del !93), con permiso de B, y corregido por B en el !100, después de la revisión de A |

Las colecciones de Bruno, con su líder, sus MR y sus corridas, están en [Pruebas de punta a punta](#pruebas-de-punta-a-punta).

### Documentación de cada integrante

Un documento por tarea, con la plantilla de 17 secciones del plan (7.2). Cada una escribe en su carpeta, y el README solo enlaza.

**A · Trinidad Sivoff** (identidad, socios y noches públicas)
- [01 · Realm de Keycloak](docs/integrantes/a/01-keycloak-realm.md)
- [02 · Seguridad de club-commons](docs/integrantes/a/02-commons-seguridad.md)
- [03 · Esqueleto de ms-socios](docs/integrantes/a/03-ms-socios-esqueleto.md)
- [04 · Elegibilidad de los socios](docs/integrantes/a/04-socios-elegibilidad.md)
- [05 · Inasistencias y suspensión automática (R4)](docs/integrantes/a/05-socios-inasistencias.md)
- [06 · `NocheConsultas` real y `NochePublicaService` acotado](docs/integrantes/a/06-noche-consultas.md)
- [07 · `SociosClient` real en ms-observaciones](docs/integrantes/a/07-obs-socios-client.md)
- [08 · Endpoints públicos de ms-socios y Swagger](docs/integrantes/a/08-socios-publicos.md)
- [09 · Elegibilidad incompleta en ms-observaciones](docs/integrantes/a/09-obs-elegibilidad-incompleta.md)
- [10 · Crear y consultar noches](docs/integrantes/a/10-noches-crear.md)
- [11 · Inscripciones y lista de espera de las noches públicas](docs/integrantes/a/11-noches-inscripciones.md)
- [12 · Clima de las noches (R19), equipos que se rompen (R20) y fin de la noche](docs/integrantes/a/12-noches-r19-r20.md)
- [13 · Colección E2E del proceso D (Hito 3b y V8)](docs/integrantes/a/13-noches-e2e.md)
- [14 · Matriz de autorización probada (etapa 10)](docs/integrantes/a/14-matriz-autorizacion.md)
- [15 · Recorrido del proceso B: reevaluación horaria](docs/integrantes/a/15-proceso-b.md)
- [16 · Por qué la colección de socios públicos no tiene limpieza](docs/integrantes/a/16-socios-limpieza.md)
- [17 · El ProblemDetail del 401 y el 403, igual en los tres servicios y el Gateway](docs/integrantes/a/17-problemdetail-401-403.md)
- [18 · La etapa 11: un 400 probado por endpoint y Swagger igual a la API](docs/integrantes/a/18-etapa-11-400.md)
- [19 · La etapa 11 en el catálogo: un 400 probado por endpoint y Swagger igual a la API](docs/integrantes/a/19-catalogo-etapa-11.md)
- [20 · Dos WARN en la revisión de equipos de las noches, y el texto del aviso en `proceso-b.md`](docs/integrantes/a/20-warn-noches-y-avisos.md)
- [21 · Una noche con la franja invertida: 400 con el campo, al validar el cuerpo](docs/integrantes/a/21-noche-inicio-anterior-al-fin.md)

**B · Milagros Cerutti** (equipamiento, base común y proceso C)
- [01 · Estructura inicial del repositorio](docs/integrantes/b/01-estructura-inicial.md)
- [02 · Docker Compose, PostgreSQL y build-all](docs/integrantes/b/02-compose-postgres.md)
- [03 · club-commons 1.0.0: errores y `FranjaHoraria`](docs/integrantes/b/03-commons-errores.md)
- [04 · ms-equipamiento](docs/integrantes/b/04-equipamiento.md)
- [05 · Clientes HTTP y `EquipamientoClient`](docs/integrantes/b/05-obs-clientes-http.md)
- [06 · Cierre de sesión y cierre automático](docs/integrantes/b/06-cierre-sesion.md)
- [07 · Reasignación de reservas (R16)](docs/integrantes/b/07-reasignacion.md)
- [08 · Colección E2E del proceso C (Hito 2, V5 y V6)](docs/integrantes/b/08-proceso-c-e2e.md)
- [09 · Servicios internos detenidos, R20 en el proceso C y dos pendientes](docs/integrantes/b/09-servicios-caidos.md)
- [10 · Trazabilidad con traceId en el Gateway y en los tres servicios (V9)](docs/integrantes/b/10-trazabilidad.md)
- [11 · Seguridad de ms-equipamiento con club-commons](docs/integrantes/b/11-equipamiento-seguridad-commons.md)
- [12 · Reasignación: el evento y la reevaluación sobre la misma reserva](docs/integrantes/b/12-reasignacion-concurrencia.md)
- [13 · Recorrido del proceso D (noches públicas) y correcciones de la verificación del Hito 3](docs/integrantes/b/13-proceso-d.md)
- [14 · Un 400 por endpoint, Swagger igual a la API y `CierreProperties` validado](docs/integrantes/b/14-validaciones-swagger.md)

**C · María Trinidad Iglesias** (factibilidad astronómica, APIs externas y Gateway)
- [01 · Gateway y rutas](docs/integrantes/c/01-gateway.md)
- [02 · Catálogo y sitio de observación](docs/integrantes/c/02-catalogo.md)
- [03 · Adaptador de JPL Horizons](docs/integrantes/c/03-horizons.md)
- [04 · Demo local con WireMock](docs/integrantes/c/04-wiremock-demo.md)
- [05 · Evaluación de factibilidad](docs/integrantes/c/05-factibilidad.md)
- [06 · Arquitectura C1/C2](docs/integrantes/c/06-arquitectura.md)
- [07 · APIs externas caídas o con respuestas inválidas](docs/integrantes/c/07-apis-caidas.md)
- [08 · Recorrido del proceso A: crear una reserva](docs/integrantes/c/08-proceso-a.md)
- [09 · C2: trazabilidad entre contenedores](docs/integrantes/c/09-c2-traceid.md)

**D · Valentina Bolaño** (reservas, ciclo de vida y reevaluación)
- [01 · Esqueleto de ms-observaciones y avisos](docs/integrantes/d/01-esqueleto-ms-observaciones.md)
- [02 · Reserva con patrón State](docs/integrantes/d/02-reserva-state.md)
- [03 · Proceso A: crear y modificar reservas](docs/integrantes/d/03-proceso-a-crear-modificar.md)
- [04 · R15: consultar y cancelar reservas](docs/integrantes/d/04-reserva-cancelacion-r15.md)
- [05 · Reevaluación horaria (proceso B)](docs/integrantes/d/05-reevaluacion-horaria.md)
- [06 · Bloqueo optimista en la reserva](docs/integrantes/d/06-reserva-version.md)
- [07 · README general, índice de la documentación y colección E2E del proceso A](docs/integrantes/d/07-readme-general.md)
- [08 · Seguridad de ms-observaciones con club-commons](docs/integrantes/d/08-obs-seguridad-commons.md)
- [09 · Colección E2E del proceso A: rechazos por el socio (R1, R3 y R2)](docs/integrantes/d/09-proceso-a-reglas-socio.md)
- [10 · Colección E2E del proceso B: reevaluación horaria (Hito 3a) y V7](docs/integrantes/d/10-proceso-b-e2e.md)
- [11 · Recorrido del proceso C: cierre de sesión y reasignación](docs/integrantes/d/11-proceso-c.md)
- [12 · Validación de `ReservasProperties` al arrancar y el aviso de `revisarEquipos`](docs/integrantes/d/12-reservas-properties-validacion.md)
- [13 · README del Hito 3, catálogo de errores y pendientes de documentación](docs/integrantes/d/13-readme-hito-3.md)
- [14 · Verificación del Hito 3 desde un clon limpio](docs/integrantes/d/14-verificacion-hito-3.md)
- [15 · Reevaluación: los equipos en su propio paso y el aviso de procesarEquipoNoOperativo](docs/integrantes/d/15-reevaluacion-pasos.md)
- [16 · Pendientes de documentación después del Hito 3](docs/integrantes/d/16-pendientes-documentacion.md)
- [17 · Validaciones y Swagger de los endpoints de reservas (etapa 11)](docs/integrantes/d/17-validaciones-swagger.md)
- [18 · Textos de R2 y de las advertencias, y pruebas de seguridad de ms-observaciones](docs/integrantes/d/18-textos-y-seguridad.md)
- [19 · Colección E2E del proceso A: equipo no apto y equipo no operativo (R5)](docs/integrantes/d/19-proceso-a-r5.md)
- [20 · README al día y pendientes resueltos de los MR !92, !93 y !96](docs/integrantes/d/20-readme-y-resueltos.md)
- [21 · README para la entrega: el 503 del Gateway, los recorridos revisados y el estado fuera del plan](docs/integrantes/d/21-readme-entrega.md)
- [22 · Colección del proceso B: el 503 del Gateway mientras un servicio arranca](docs/integrantes/d/22-proceso-b-503.md)
