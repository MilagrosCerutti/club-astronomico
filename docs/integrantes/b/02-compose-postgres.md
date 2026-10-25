# 02 · Docker Compose, PostgreSQL y build-all
Autora: Milagros Cerutti (B) · MR: pendiente · Estado: implementado (servicios pendientes de sus Dockerfiles)

## 1. Objetivo funcional

Que cualquier integrante (y la cátedra) levante todo el sistema en su máquina con un solo comando, siempre igual, sin instalar PostgreSQL ni Keycloak a mano y sin escribir contraseñas en el repositorio. Desde afuera solo se ven dos puertas: el Gateway (8080), para usar la API, y Keycloak (8180), para iniciar sesión. Todo lo demás vive en una red privada.

También deja lista la base de datos para que cada servicio guarde sus datos en su propio espacio (esquema) sin poder leer los de los otros, y un script que compila los cinco proyectos en el orden correcto.

## 2. Relación con el dominio

No toca ningún proceso (A–D) ni regla (R1–R20). Implementa la arquitectura del dominio v4:

- **Sección 3 (C2):** todos los contenedores en una red interna; solo Keycloak (8180) y el Gateway (8080) publican puertos.
- **Sección 4:** cada servicio es dueño de sus datos y vive en su propio esquema; ninguno lee las tablas de otro.
- **Sección 9:** la zona de confianza termina en la red interna de Docker.
- **Sección 12:** "Docker Compose integral" y "persistencia relacional con un esquema por servicio".

Es la base de la etapa 4 del plan (8.2): con el usuario de ms-socios no se puede leer el esquema `observaciones`.

## 3. Responsabilidad arquitectónica

El plan v2 (2.6 y 3) asigna a B el `docker-compose.yml`, el script de PostgreSQL y `scripts/build-all.sh`. Tiene sentido que estén juntos: el compose le pasa al contenedor de PostgreSQL las variables que el script necesita, y los nombres de esas variables los fijó B en la decisión 0001.

Lo que **no** le corresponde a esta tarea:

- El contenido del realm (`infra/keycloak/realm-club.json`): es de A. El compose solo monta la carpeta para que Keycloak lo importe cuando exista.
- Los `Dockerfile` y el `application.yml` de cada servicio: son de la dueña de cada proyecto. El compose escribe los bloques de los servicios y del Gateway (plan 6.4: "un bloque por servicio definido en la Fase 1"), pero hoy no se pueden levantar porque esos proyectos todavía no existen.
- El `docker-compose.demo.yml` (C) y el `docker-compose.override.yml` local, que no se sube.

## 4. Decisiones de diseño

| Decisión | Alternativas | Elegida y por qué |
|---|---|---|
| Cómo lee el script de PostgreSQL las contraseñas del `.env` | a) `01-esquemas.sh` que llama a `psql` con las variables; b) contraseñas fijas en el `.sql` | `01-esquemas.sql` con `\getenv` de `psql` (existe desde PostgreSQL 15). La imagen ejecuta los `.sql` de inicio con `psql`, así que el script puede leer variables de entorno sin dejar de ser SQL. Se mantiene el nombre y el tipo de archivo del plan (2.6 y 2.7), y no hay un `.sh` que pueda romperse por fines de línea o permisos. Si la prueba con Docker lo desmiente, se pasa a la alternativa a) y se registra en `docs/decisiones/0002` |
| Qué variables recibe cada contenedor | `env_file: .env` en todos | Una lista explícita en `environment:` por contenedor. PostgreSQL no necesita el secreto de `club-servicio` ni las URLs externas; ms-socios no necesita las contraseñas de los otros esquemas. Cada contenedor ve solo lo suyo |
| Variable que falta en `.env` | Que quede vacía | `${VARIABLE:?...}`: `docker compose` se niega a arrancar y dice qué variable falta. Una contraseña vacía fallaría más tarde, con un error mucho menos claro |
| Aislamiento entre esquemas | Solo esquemas, con un único usuario para los tres servicios | Cada esquema tiene como dueño a su usuario (plan 2.7). Como un usuario no puede entrar al esquema de otro si no se le da permiso, `socios_user` no puede leer `observaciones`. Además se le quita a PUBLIC el permiso de conectarse a las bases: a `club` solo entran los tres usuarios de servicio y a `keycloak` solo el suyo |
| Base de Keycloak | Que Keycloak use la base `club` | Base `keycloak` aparte, con `KEYCLOAK_DB_USER` como dueño (plan 2.1 y decisión 0001). La crea el mismo script |
| Healthcheck de PostgreSQL | `pg_isready` a secas | `pg_isready -h localhost`. Mientras corren los scripts de inicio, PostgreSQL levanta un servidor temporal que solo escucha por socket local: `pg_isready` sin `-h` lo daría por listo antes de tiempo y Keycloak intentaría conectarse a una base que todavía no existe. Por TCP recién responde cuando terminó el inicio |
| Healthcheck de Keycloak | `curl` | El del plan 2.3: bash contra el puerto de management 9000, porque la imagen no trae `curl` |
| Healthcheck de los servicios y del Gateway | `wget` o `curl` | El mismo truco de bash contra `/actuator/health`, pero con `["CMD", "bash", "-c", ...]` y no `CMD-SHELL`: `CMD-SHELL` usa `/bin/sh`, que en `eclipse-temurin:21-jre` es `dash` y no tiene `/dev/tcp` (el contenedor quedaba `unhealthy` aunque la aplicación estuviera levantada; corregido en la tarea 04). La imagen trae bash, así no dependemos de que traiga una herramienta más |
| Red | a) `internal: true`; b) dos redes (una solo para la base) | Una red propia, `club-net`, y puertos publicados solo en el Gateway y Keycloak. "Interna" significa que nada más se publica al host. `internal: true` le cortaría a ms-observaciones la salida a Horizons y Open-Meteo, y dos redes agregan complejidad sin que el plan lo pida |
| Nombre del proyecto Compose | El de la carpeta del clon | `name: club-astronomico`. Así los contenedores y el volumen se llaman igual en las cuatro máquinas, aunque cada una haya clonado en una carpeta distinta |
| Persistencia | Sin volumen (los datos se pierden con el contenedor) | Volumen nombrado `postgres-data`. Los datos sobreviven a `docker compose restart` y a `down` (etapa 4). Consecuencia importante: los scripts de inicio solo corren con el volumen vacío; si se cambia el script hay que hacer `docker compose down -v` |
| Orden de arranque (`depends_on`) | Que cada servicio dependa de los otros servicios | Los tres servicios esperan a PostgreSQL y a Keycloak healthy; el Gateway espera a Keycloak. Entre servicios no hay `depends_on`: se llaman por pedido, no al arrancar, y forzar un orden escondería justamente las fallas que hay que probar (servicio detenido → 503 o evento pendiente) |
| Bloques de servicios que todavía no existen | Agregarlos cuando estén | Se escriben ya, con `build: ./<proyecto>`. `docker compose up postgres keycloak` solo construye y levanta los que se nombran, así que no molestan |
| Versiones de imagen | `latest` | Fijas: `postgres:17` y `quay.io/keycloak/keycloak:26.6.4` (plan 2.3) |
| `build-all.sh` | Copiar literal el ejemplo del plan 8.3 | El mismo orden (commons con `install`, los cuatro con `package -DskipTests`), con tres ajustes: se ubica solo en la raíz del repo (se puede ejecutar desde cualquier carpeta); entra a cada proyecto antes de llamar a su `mvnw`, que busca su carpeta `.mvn` desde donde se ejecuta; y mientras un proyecto no tenga `pom.xml` (Fase 1) lo saltea con un aviso. Si falta commons, falla, porque sin él nada compila |

Consecuencias:

> **Importante: el script de inicio solo corre con el volumen vacío.** La imagen de PostgreSQL ejecuta `infra/postgres/init/01-esquemas.sql` únicamente la primera vez, cuando `postgres-data` no tiene datos. Si después se cambia el script o una contraseña o un usuario en `.env`, **no** se aplica solo: la base sigue con los usuarios viejos y los servicios fallan al autenticarse. Para volver a ejecutarlo hay que borrar el volumen con `docker compose down -v` y levantar de nuevo. `-v` borra **todos** los datos de la base (también los de Keycloak), que se vuelven a cargar desde los `data.sql` y el realm.

> **Importante: `--import-realm` solo importa un realm que todavía no existe.** Keycloak guarda el realm en su base (`keycloak`, dentro del mismo volumen `postgres-data`). Al arrancar, si el realm `club` ya está en la base, ignora `infra/keycloak/realm-club.json` aunque haya cambiado: así un reinicio no pisa lo que se configuró. Para aplicar una versión nueva del realm (por ejemplo, después de un `git pull` con una reexportación de A) hay que hacer `docker compose down -v` y levantar de nuevo, con la misma consecuencia de arriba: se borran también los datos de los servicios.
- Agregar una variable a un contenedor es un cambio del compose: va por MR con B como revisora (plan 6.4) y, si es nueva, se agrega a la decisión 0001 y a `.env.example`.

## 5. Estructura de archivos

| Archivo | Nuevo o modificado | Responsabilidad |
|---|---|---|
| `docker-compose.yml` | Nuevo | Los seis contenedores, la red `club-net`, el volumen `postgres-data`, los healthchecks y el orden de arranque. Publica solo 8080 y 8180 |
| `infra/postgres/init/01-esquemas.sql` | Nuevo | Tres esquemas con un usuario dueño cada uno, la base `keycloak` con su usuario y los permisos de conexión |
| `infra/postgres/init/.gitkeep` | Borrado | La carpeta ya tiene contenido |
| `scripts/build-all.sh` | Nuevo (ejecutable, `100755`) | Instala commons en el `.m2` y empaqueta el Gateway y los tres servicios |
| `scripts/.gitkeep` | Borrado | Por lo mismo |
| `docs/integrantes/b/02-compose-postgres.md` | Nuevo | Este documento |

`.env.example` no cambió: alcanzan las variables de la decisión 0001.

## 6. Explicación del código

### `infra/postgres/init/01-esquemas.sql`

- `\getenv socios_password SOCIOS_DB_PASSWORD`: comando de `psql` (no de SQL) que copia una variable de entorno en una variable de `psql`. Funciona porque la imagen ejecuta los `.sql` de inicio con `psql`.
- `:'socios_password'` y `:"socios_user"`: `psql` reemplaza la variable antes de mandarle el SQL al servidor. Con comillas simples la inserta como texto (y escapa las comillas que tenga: se probó con `o'tra`); con comillas dobles, como identificador (nombre de rol).
- `REVOKE ALL ON DATABASE club FROM PUBLIC`: por defecto todo usuario puede conectarse a toda base. Después se devuelve `CONNECT` solo a los tres usuarios de servicio.
- `CREATE SCHEMA socios AUTHORIZATION :"socios_user"`: el usuario es dueño de su esquema, así que puede crear tablas (Hibernate con `ddl-auto: update`). Los demás no tienen `USAGE` sobre él y no pueden ni mirar sus tablas.
- `CREATE DATABASE keycloak OWNER ...` y `REVOKE ALL ON DATABASE keycloak FROM PUBLIC`: la base de Keycloak es solo de `keycloak_user`.
- No hay `IF NOT EXISTS` ni bloques `DO $$`: el script corre una sola vez, y dentro de `$$` `psql` no reemplaza variables.

### `docker-compose.yml`

- `name: club-astronomico`: nombre fijo del proyecto, así los contenedores (`club-astronomico-postgres-1`) y el volumen se llaman igual en todas las máquinas.
- `${VARIABLE:?definir en .env}`: si falta en el `.env`, compose se niega a arrancar y dice cuál falta.
- `postgres`: `POSTGRES_DB: club` hace que la imagen cree la base `club` y ejecute el script conectada a ella. El volumen `postgres-data` guarda los datos; `./infra/postgres/init` se monta de solo lectura en `/docker-entrypoint-initdb.d`. Healthcheck: `pg_isready -h localhost` (por TCP, ver sección 4).
- `keycloak`: `start-dev --import-realm`, base `keycloak` por la red interna, `KC_HOSTNAME=http://localhost:8180` (el `iss` de los tokens), `KC_HEALTH_ENABLED` y el healthcheck de 2.3 contra el puerto 9000.
- `api-gateway` y servicios: `build: ./<proyecto>`, sus variables y nada más, `depends_on` con `condition: service_healthy` y healthcheck con bash contra `/actuator/health` de su puerto.
- El truco de bash del healthcheck: `exec 3<>/dev/tcp/localhost/8081` abre una conexión TCP como si fuera un archivo (el descriptor 3); se escribe un pedido HTTP a mano y se busca `"UP"` en la respuesta. Si no aparece, `grep -q` sale con error y el chequeo falla.

### `scripts/build-all.sh`

- `set -euo pipefail`: corta ante cualquier error, variable sin definir o falla dentro de un `|`.
- `cd "$(dirname "$0")/.."`: se ubica en la raíz del repo desde donde se lo llame.
- `(cd club-commons && ./mvnw clean install)`: los paréntesis abren un subshell, así que el `cd` no afecta al resto. `install` deja commons en `~/.m2`.
- El `for` empaqueta los otros cuatro con `-DskipTests`; si un proyecto todavía no tiene `pom.xml`, avisa y sigue. Sin commons, falla.

## 7. Flujo de ejecución

No hay pedidos HTTP propios. El flujo es el de arranque:

```mermaid
sequenceDiagram
  participant Dev as Integrante
  participant C as docker compose
  participant PG as postgres
  participant KC as keycloak
  participant S as gateway y servicios
  Dev->>C: ./scripts/build-all.sh y docker compose up --build -d
  C->>C: lee .env y reemplaza ${...} (falta una: no arranca)
  C->>PG: arranca con sus variables
  PG->>PG: volumen vacío: crea club y ejecuta 01-esquemas.sql (\getenv)
  PG-->>C: healthy (pg_isready por TCP)
  C->>KC: arranca (depends_on postgres healthy)
  KC->>PG: crea sus tablas en la base keycloak e importa el realm si no existe
  KC-->>C: healthy (/health/ready en 9000)
  C->>S: arrancan (depends_on postgres y keycloak healthy)
  S-->>C: healthy (/actuator/health)
```

Con el volumen ya inicializado, el paso de `01-esquemas.sql` no ocurre (sección 14).

## 8. Interacciones

| Desde | Hacia | Qué | Si falla |
|---|---|---|---|
| Compose | `.env` | Lee las variables | Si falta una: no arranca y nombra la variable |
| `psql` (inicio de postgres) | Variables del contenedor | `\getenv` de usuarios y contraseñas | `ON_ERROR_STOP`: el inicio se corta y postgres no queda healthy |
| Keycloak | `postgres:5432/keycloak` | Su base, con `keycloak_user` | Keycloak no arranca; por `depends_on` no intenta antes de que postgres esté listo |
| Servicios | `postgres:5432/club` | Su esquema, con su usuario (plan 2.7) | El servicio no arranca y no queda healthy |
| Servicios y Gateway | `keycloak:8080` | Claves JWKS y token de servicio (lo configuran A, C y cada dueña) | Fuera del alcance de esta tarea |
| ms-observaciones | Internet | Horizons y Open-Meteo con `HORIZONS_URL` y `OPENMETEO_URL` | La red no es `internal`, así que la salida funciona; las fallas las maneja C |

## 9. Persistencia

- Una base `club` con tres esquemas: `socios` (dueño `SOCIOS_DB_USER`), `equipamiento` (`EQUIPAMIENTO_DB_USER`) y `observaciones` (`OBSERVACIONES_DB_USER`). Las tablas las crea cada servicio con Hibernate (plan 2.7); este script no crea tablas.
- Una base `keycloak` (dueño `KEYCLOAK_DB_USER`), con las tablas que crea Keycloak.
- El esquema `public` de `club` queda vacío y nadie más que el superusuario puede crear en él (PostgreSQL 15+).
- Todo vive en el volumen nombrado `postgres-data`: sobrevive a `restart` y a `down`, y se borra con `down -v`.

## 10. Validaciones y reglas

No se implementa ninguna regla de negocio. Las validaciones son de configuración:

| Validación | Dónde |
|---|---|
| Que estén todas las variables | `${VAR:?...}` en `docker-compose.yml` |
| Que el script de inicio no quede a medias | `ON_ERROR_STOP=1`, que pone la imagen al ejecutar `psql` |
| Que un servicio no arranque antes que su base o Keycloak | `depends_on` con `condition: service_healthy` |
| Que no se compile un servicio sin commons | Chequeo de `club-commons/pom.xml` en `build-all.sh` |

## 11. Manejo de errores

| Caso | Qué se ve | Qué hacer |
|---|---|---|
| Falta una variable en `.env` | `required variable X is missing a value: definir en .env` | Copiar `.env.example` a `.env` o agregar la variable |
| Se cambió una contraseña en `.env` con el volumen ya creado | El servicio o Keycloak fallan con `password authentication failed` | `docker compose down -v` (sección 14) |
| Cambió `realm-club.json` y no se ve | Keycloak sigue con el realm viejo | `docker compose down -v` |
| `docker compose up -d` completo hoy | `open Dockerfile: no such file or directory` | Esperado hasta que cada dueña agregue su Dockerfile; mientras, `docker compose up -d postgres keycloak` |
| `build-all.sh` sin commons | `ERROR: falta club-commons/pom.xml`, `exit 1` | Crear commons (B, siguiente tarea) |
| Un proyecto no compila | El script se corta en ese proyecto, `exit 1` | Corregir y volver a ejecutar |
| `Permission denied` en `./scripts/build-all.sh` (Linux o Mac) | El archivo perdió el bit de ejecución | Verificar `100755` con `git ls-files -s scripts/build-all.sh` |

## 12. Seguridad

- Solo dos puertos publicados: 8080 (Gateway) y 8180 (Keycloak). PostgreSQL (5432), el management de Keycloak (9000) y los servicios (8081–8083) solo se alcanzan dentro de `club-net` (dominio v4, sección 9: zona de confianza).
- Ninguna contraseña está en el repositorio: salen del `.env`, que está en `.gitignore`.
- Mínimo privilegio en variables: cada contenedor recibe solo las suyas.
- Mínimo privilegio en la base: cada usuario de servicio entra solo a `club` y solo a su esquema; `keycloak_user` solo a `keycloak`. Ninguno es superusuario.
- Límite conocido: las variables de entorno se ven con `docker inspect`. Lo que se protege es el repositorio, no la máquina de quien administra Docker.

## 13. Pruebas

Todo probado con `docker compose down -v` antes, es decir, desde un volumen limpio.

| Prueba | Cómo | Resultado |
|---|---|---|
| `\getenv` en `postgres:17` | Contenedor descartable con un script mínimo y una contraseña con comilla | Rol y esquema creados |
| postgres y keycloak healthy | `docker compose up -d postgres keycloak` y `docker compose ps` | Los dos `healthy` |
| Esquemas y dueños | `\dn` como `postgres` | `socios`, `equipamiento` y `observaciones`, cada uno con su usuario |
| **`socios_user` no lee `observaciones`** | `observaciones_user` crea `observaciones.prueba`; `socios_user` hace `SELECT` | `permission denied for schema observaciones` |
| Nadie crea en `public` | `CREATE TABLE public.x` como `socios_user` | `permission denied for schema public` |
| Bases separadas | `keycloak_user` a `club` y `socios_user` a `keycloak` | `no CONNECT privilege` en los dos |
| Keycloak usa su base | Conteo de tablas en `keycloak` | 90 tablas |
| Emisor del token | `.well-known/openid-configuration` desde el host y desde la red interna | `iss` = `http://localhost:8180/...` en los dos |
| Puertos | `docker compose ps` y `curl` a 8180, 9000 y 5432 desde el host | Solo responde 8180 |
| Persistencia | Tabla con un dato; `restart`, después `down` + `up`, después `down -v` + `up` | El dato sigue, sigue (y el script no se vuelve a ejecutar), desaparece |
| Variable faltante | `docker compose --env-file` con un `.env` sin `SOCIOS_DB_PASSWORD` | `required variable SOCIOS_DB_PASSWORD is missing a value` |
| Compose completo | `docker compose config -q` | Válido; publica solo 8080 y 8180; variables por contenedor revisadas |
| `build-all.sh` | Repo real sin commons; copia con `mvnw` falsos; copia con un servicio que falla | Error claro; orden y argumentos correctos con avisos por los que faltan; corte con `exit 1` |
| Fines de línea | `git check-attr eol` y conteo de `\r` | LF |

Cómo repetir la prueba central:

```bash
docker compose down -v && docker compose up -d postgres keycloak
docker compose ps        # esperar a que los dos digan (healthy)
docker compose exec -e PGPASSWORD=<OBSERVACIONES_DB_PASSWORD> postgres \
  psql -h localhost -U observaciones_user -d club -c "CREATE TABLE observaciones.prueba(id int)"
docker compose exec -e PGPASSWORD=<SOCIOS_DB_PASSWORD> postgres \
  psql -h localhost -U socios_user -d club -c "SELECT * FROM observaciones.prueba"
# ERROR:  permission denied for schema observaciones
```

En Git Bash, anteponer `MSYS_NO_PATHCONV=1` para que no convierta las rutas.

**No probado:**

- Los healthchecks y el arranque del Gateway y de los servicios: todavía no hay proyectos ni Dockerfiles.
- `build-all.sh` con Maven real: se verifica en la etapa 1 (plan 8.2), cuando exista commons.
- La importación de un realm real: se verifica cuando A suba `realm-club.json`.
- El arranque en Linux o Mac: lo cubre la verificación desde un clon limpio, que hace otra integrante (plan 3, tareas compartidas).

## 14. Configuración

### Cuándo hay que borrar el volumen (`docker compose down -v`)

Dos cosas se aplican **solo la primera vez**, cuando el volumen `postgres-data` está vacío:

| Qué | Por qué no se vuelve a aplicar | Cuándo hace falta `down -v` |
|---|---|---|
| `infra/postgres/init/01-esquemas.sql` | La imagen de PostgreSQL ejecuta `/docker-entrypoint-initdb.d` solo si el directorio de datos está vacío | Cambió el script, o un usuario o una contraseña de la base en `.env` |
| `infra/keycloak/realm-club.json` | `--import-realm` saltea un realm que ya existe en la base `keycloak` | Cambió el realm (nueva exportación de A) |

```bash
docker compose down -v      # borra contenedores, red y volumen: TODOS los datos
docker compose up -d        # vuelve a correr el script de inicio e importa el realm
```

`docker compose down` sin `-v` y `docker compose restart` conservan los datos.

### Variables por contenedor

| Contenedor | Variables del `.env` |
|---|---|
| postgres | `POSTGRES_PASSWORD`, los cuatro pares `*_DB_USER` / `*_DB_PASSWORD` (los lee el script) |
| keycloak | `KEYCLOAK_DB_USER` / `_PASSWORD`, `KC_BOOTSTRAP_ADMIN_USERNAME` / `_PASSWORD` |
| api-gateway | Ninguna |
| ms-socios | `SOCIOS_DB_USER` / `_PASSWORD` |
| ms-equipamiento | `EQUIPAMIENTO_DB_USER` / `_PASSWORD`, `CLUB_SERVICIO_CLIENT_SECRET` |
| ms-observaciones | `OBSERVACIONES_DB_USER` / `_PASSWORD`, `CLUB_SERVICIO_CLIENT_SECRET`, `HORIZONS_URL`, `OPENMETEO_URL` |

### Puertos e imágenes

| Contenedor | Imagen | Puerto interno | Publicado |
|---|---|---|---|
| postgres | `postgres:17` | 5432 | No |
| keycloak | `quay.io/keycloak/keycloak:26.6.4` | 8080 (management 9000) | 8180 |
| api-gateway | `./api-gateway` | 8080 | 8080 |
| ms-socios / ms-equipamiento / ms-observaciones | `./<proyecto>` | 8081 / 8082 / 8083 | No |

### Comandos

```bash
cp .env.example .env                       # una vez; completar contraseñas
./scripts/build-all.sh                     # compila commons y los servicios
docker compose up --build -d               # todo (cuando existan los Dockerfiles)
docker compose up -d postgres keycloak     # solo infraestructura (hoy)
docker compose ps                          # estado y healthchecks
docker compose logs -f keycloak            # log de un contenedor
docker compose down                        # apaga, conserva los datos
docker compose down -v                     # apaga y borra los datos (ver arriba)
```

Para ver la base o un servicio desde el host (DBeaver, Swagger), cada una usa un `docker-compose.override.yml` local que publica 5432 y 8081–8083. No se sube (`.gitignore`).

## 15. Integración con el resto

**Ofrece:**

- A todas: el compose, la base con un esquema por servicio y `build-all.sh`.
- A A: la carpeta `infra/keycloak/` montada en `/opt/keycloak/data/import`. Basta con dejar ahí `realm-club.json`; Keycloak lo importa al arrancar con un volumen limpio.
- A C: el Gateway publicado en 8080 y las variables `HORIZONS_URL` y `OPENMETEO_URL` en ms-observaciones, que su `docker-compose.demo.yml` puede sobrescribir para apuntarlas al WireMock.

**Lo que cada dueña tiene que respetar para que su bloque arranque:**

- Un `Dockerfile` en la raíz de su proyecto, como el del plan 8.3.
- `server.port` del plan 2.3: Gateway 8080, ms-socios 8081, ms-equipamiento 8082, ms-observaciones 8083.
- `spring-boot-starter-actuator` con `/actuator/health` en `permitAll` (plan 2.2): el healthcheck lo consulta sin token.
- Leer las variables con los nombres de la tabla de la sección 14 (son los de la decisión 0001), y la URL de la base del plan 2.7 (`jdbc:postgresql://postgres:5432/club?currentSchema=<esquema>`).
- Una variable nueva para un contenedor es un MR sobre el compose con B como revisora (plan 6.4).

**No le corresponde:** el realm (A), los Dockerfiles y `application.yml` (cada dueña), la configuración de `issuer-uri` y `jwk-set-uri` (A, C y cada dueña, plan 2.2), el `docker-compose.demo.yml` (C) y el README (D).

## 16. Relación con el enunciado

- **Docker Compose integral** (dominio v4, sección 12): PostgreSQL, Keycloak, Gateway y los tres servicios en una red interna, con healthchecks y orden de arranque.
- **Persistencia relacional con estrategia explicada**: una base, un esquema por servicio y un usuario por esquema, con la separación comprobada (con el usuario de ms-socios no se lee `observaciones`).
- **Seguridad**: solo el Gateway y Keycloak expuestos; secretos fuera del repositorio.
- Es la base de las etapas 2, 4 y 12 del plan (8.2).

## 17. Limitaciones y pendientes

- `docker compose up -d` completo falla hasta que existan los cuatro Dockerfiles. Hasta entonces: `docker compose up -d postgres keycloak`.
- Healthchecks de los servicios y `build-all.sh` con Maven real: sin probar (sección 13).
- Avisarle a D, para el README: `cp .env.example .env`, `./scripts/build-all.sh` antes de `docker compose up --build -d`, y cuándo hace falta `docker compose down -v`.
- Avisarle a A que `infra/keycloak/` ya está montada y que, para probar una reexportación, hay que hacer `down -v`.
- Avisarle a las dueñas de cada proyecto los cuatro requisitos de la sección 15.
- Los usuarios de servicio todavía pueden conectarse a la base `postgres` que crea la imagen (vacía, sin datos del club). No afecta la separación entre esquemas; si se quisiera cerrar, se agrega un `REVOKE CONNECT ON DATABASE postgres FROM PUBLIC` al script.
- En Windows, si `docker` desde Git Bash falla con `docker-credential-desktop: executable file not found` al bajar una imagen, bajarla una vez desde PowerShell (`docker pull ...`).
