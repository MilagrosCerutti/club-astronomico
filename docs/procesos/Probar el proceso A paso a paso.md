# Probar el proceso A paso a paso

Club Astronómico · TPI Backend 2026 · Colección `docs/pruebas/proceso-a/`

El proceso A es **crear una reserva**. Esta colección prueba V1 (confirmada y condicional), V2 (los rechazos) y V3 (las fallas), y sirve también para mostrar V9 (el traceId).

> **Todo en Git Bash, en orden y en la misma ventana.** Los bloques guardan variables en la terminal: si abrís otra ventana, se pierden y el reloj del demo no se mueve. Antes de empezar, abrí Docker Desktop y esperá a que diga **"Engine running"**.

En VS Code, Git Bash se abre desde el panel de la terminal: la flecha ⌄ al lado del **+** → *Git Bash*.

---

## Qué pasa por dentro al crear una reserva

Un socio pide un turno con `POST /api/reservas`, y el pedido hace este recorrido:

1. El **Gateway** valida el token y pasa el pedido a ms-observaciones.
2. ms-observaciones controla la anticipación y la duración del turno (R13) y que el equipo no esté ocupado (R17).
3. Le pregunta a **ms-equipamiento** si el equipo está en condiciones y sirve para ese objeto (R5).
4. Le pregunta a **ms-socios** si el socio puede reservar: cuota al día (R1), habilitación (R3) y cupo semanal (R2).
5. Evalúa el **cielo** con Horizons: altura (R8), Sol (R9) y Luna (R10).
6. Evalúa el **clima** con Open-Meteo: nubes y viento (R11).
7. Si todo da bien, **CONFIRMADA**. Si algo no se pudo verificar, **CONDICIONAL** (R12).

El primer control que falla define el error.

---

## Paso 1 · Revisar lo instalado

```bash
java -version             # tiene que decir 21
docker compose version    # tiene que responder con una versión
```

Si `java -version` no dice 21, hay que configurar `JAVA_HOME` con la carpeta del JDK 21.

---

## Paso 2 · Conseguir el código

Elegí **una** de las dos opciones.

### Opción A · Clonar desde cero (como en la defensa)

```bash
cd ~/Desktop
git clone https://labsys.frc.utn.edu.ar/gitlab/backend-app/cohorte/2026/3k2/409029-cerutti/tpi-backend-2026-club-astronomico.git
cd tpi-backend-2026-club-astronomico
git switch develop
```

GitLab pide tu usuario y un token de acceso, salvo que Windows ya los tenga guardados.

### Opción B · Usar la carpeta que ya tenés

```bash
cd /c/dev/tpi-backend-2026-club-astronomico
git status
git switch develop
git fetch --prune origin
git merge --ff-only origin/develop
```

El `git status` tiene que decir "nothing to commit, working tree clean".

---

## Paso 3 · Crear el `.env`

```bash
[ -f .env ] || cp .env.example .env
```

Copia la plantilla `.env.example` como `.env`, solo si todavía no existe. Tiene las contraseñas de desarrollo y sirve tal cual. El `.env` nunca se sube a GitLab.

---

## Paso 4 · Bajar cualquier stack que esté levantado

```bash
docker compose down
docker compose -f docker-compose.yml -f docker-compose.demo.yml down -v
```

- El primero apaga el stack normal.
- El segundo apaga el demo y borra su base, para arrancar limpio.

En un clon nuevo, los dos dicen que no hay nada que apagar. Está bien.

---

## Paso 5 · Compilar

Instala club-commons en tu `.m2` y arma los JAR de los cuatro proyectos. La primera vez tarda varios minutos.

```bash
./scripts/build-all.sh
```

Tiene que terminar con `BUILD SUCCESS` en los cinco proyectos. Si aparece `BUILD FAILURE`, frená y revisá el error.

---

## Paso 6 · Levantar el demo con el reloj en el 18/10/2026 a las 08:30 UTC

Las respuestas guardadas en WireMock son del **20/10/2026, de 08:30 a 09:30 UTC**. Con el reloj de ms-observaciones en el 18/10, ese turno queda a dos días y la reserva de Marte puede salir CONFIRMADA.

```bash
unset DEMO_HORIZONS_URL DEMO_OPENMETEO_URL
segundos=$(( $(date -u -d '2026-10-18T08:30:00Z' +%s) - $(date -u +%s) ))
export DEMO_DESFASERELOJ="PT${segundos}S"
echo "DESFASE_SEGUNDOS=$segundos" >| docs/pruebas/proceso-a/.env
docker compose -f docker-compose.yml -f docker-compose.demo.yml up --build -d
```

Qué hace cada línea:

- **Línea 1:** borra los escenarios de WireMock que hayan quedado de otra colección. Sin ellos, WireMock responde con cielo y clima despejados.
- **Líneas 2 y 3:** calculan cuántos segundos hay que restarle al reloj (da un número negativo) y se los pasan a Docker.
- **Línea 4:** guarda el mismo número en el `.env` de la colección, para que Bruno calcule los turnos.
- **Línea 5:** levanta el demo.

Esperá un par de minutos y revisá:

```bash
docker compose -f docker-compose.yml -f docker-compose.demo.yml ps
```

Repetilo hasta que los **siete** digan `(healthy)`: postgres, keycloak, api-gateway, ms-socios, ms-equipamiento, ms-observaciones y wiremock.

---

## Paso 7 · Preparar Bruno

1. Abrí Bruno → **Open Collection** → elegí la carpeta `docs/pruebas/proceso-a` (si clonaste, la del clon nuevo).
2. Arriba a la derecha, en el selector de entorno, elegí **`demo`**. Sin esto, todos los pedidos fallan.
3. Hacé clic en el nombre de la colección → pestaña **Auth** → **Get Access Token**. Se abre el login de Keycloak: entrá con **`socio.pleno`** y contraseña **`club123`**.

**Pedí solo ese token.** Cada subcarpeta pide su propio login cuando el Runner llega a ella.

### Cómo funcionan los logins

- Las subcarpetas con otro usuario abren solas el login de Keycloak: `socio.moroso`, `socio.inicial` o `instructor`, según la carpeta.
- **Si Keycloak entra solo con el usuario anterior**, tocá ↻ (*Restart login*) y escribí el correcto.
- **Fijate en el ping**, el primer pedido de cada carpeta: confirma de quién es el token. Si muestra otro usuario, borrá el token en esa pestaña *Auth* y pedilo de nuevo.
- **Si un pedido da 401 de golpe**, venció el token (dura 5 minutos). Pedilo de nuevo.

### Cómo se corre una carpeta con el Runner

Clic derecho sobre la carpeta → **Run** → **Run Collection**. Al terminar, cada pedido aparece en verde o en rojo.

El Runner de una carpeta **no entra a sus subcarpetas**: cada subcarpeta se corre aparte, en el orden del paso 8.

### Usuarios

Todos con contraseña `club123`.

| Usuario | Para qué se usa |
|---|---|
| `socio.pleno` | El usuario principal: el caso normal |
| `socio.moroso` | Debe la cuota: lo rechaza R1 |
| `socio.inicial` | Categoría INICIAL, cupo de 1 reserva por semana (R2) |
| `instructor` | Rompe y repara el Dobson B |

### Equipos y objetos que aparecen

| id | Equipo | Sirve para | Habilitación |
|---|---|---|---|
| 1 | Telescopio principal 300 mm | Todo | AVANZADA |
| 2 | Refractor 80 mm | Planetas | BASICA |
| 3 | Dobson 200 mm A | Cielo profundo | BASICA |
| 4 | Dobson 200 mm B | Cielo profundo | BASICA |

Objetos: **Marte** (planeta, se consulta a Horizons) y **M31**, la galaxia de Andrómeda (cielo profundo, se calcula sin API).

---

## Paso 8 · Las ocho corridas del Runner

Corré cada carpeta **en este orden**:

| # | Carpeta | Usuario |
|---|---|---|
| 1 | `00-preparacion` | socio.pleno |
| 2 | `01-hito-1` | socio.pleno |
| 3 | `01-hito-1` › `05-r1-socio-moroso` | socio.moroso |
| 4 | `01-hito-1` › `07-r2-socio-inicial` | socio.inicial |
| 5 | `01-hito-1` › `09-r5-equipo-no-operativo` | instructor, y después socio.pleno |
| 6 | `03-limpieza` | socio.pleno |
| 7 | `03-limpieza` › `04-socio-inicial` | socio.inicial |
| 8 | `03-limpieza` › `06-instructor-repara` | instructor |

### Qué tiene que salir

| Carpeta | Pedido | Resultado esperado | Por qué | V |
|---|---|---|---|---|
| `00-preparacion` | Ping, catálogo y equipos | 200 | El token es de `socio.pleno` y los datos existen | |
| `00-preparacion` | Pedido sin token | **401 NO_AUTENTICADO** | El Gateway exige token | V4 |
| `01-hito-1` | Marte con el Refractor en el turno fijo | **201 CONFIRMADA** | WireMock da cielo y clima buenos | V1 |
| `01-hito-1` | Marte con el Refractor a +20 días | **201 CONDICIONAL** | No hay pronóstico tan lejos: falta verificar el clima (R12) | V1 |
| `01-hito-1` | M31 con el Dobson A a +3 días | **422 R8_ALTURA_MINIMA** | Desde el club, M31 no sube de unos 14°; el mínimo es 25° (R8) | V2 |
| `01-hito-1` | Mismo turno y equipo que la confirmada | **409 SOLAPAMIENTO** | El equipo ya está reservado en esa franja (R17) | V2 |
| `01-hito-1` | Telescopio principal con habilitación BASICA | **422 R3_SIN_HABILITACION** | Ese equipo pide la capacitación avanzada (R3) | V2 |
| `01-hito-1` | M31 con el Refractor | **422 R5_EQUIPO_NO_APTO** | El Refractor es para planetas, no para galaxias (R5) | |
| `05-r1-socio-moroso` | Reserva de un socio que debe la cuota | **422 R1_SOCIO_NO_HABILITADO** | Solo reservan socios con la cuota al día (R1) | V2 |
| `07-r2-socio-inicial` | Primera reserva, y otra en la misma semana | **201**, después **422 R2_CUPO_AGOTADO** | La categoría INICIAL tiene 1 reserva por semana (R2) | V2 |
| `09-r5-equipo-no-operativo` | `instructor` rompe el Dobson B | 201, queda FUERA_DE_SERVICIO | Se registra el daño | |
| `09-r5-equipo-no-operativo` | `socio.pleno` reserva M31 con el Dobson B | **422 R5_EQUIPO_NO_OPERATIVO** | El equipo está roto (R5) | |
| `09-r5-equipo-no-operativo` | `instructor` lo repara | 200, queda OPERATIVO | Vuelve a servicio | |
| `03-limpieza` | Cancela lo creado | 200 CANCELADA, o 404 | El 404 es "no había nada que cancelar" | |
| `04-socio-inicial` | Cancela la reserva de R2 | 200 CANCELADA, o 404 | Ídem | |
| `06-instructor-repara` | Repara el Dobson B por las dudas | 409 (lo normal) o 200 | 409 porque ya estaba OPERATIVO | |

> Si una corrida se cortó con el Dobson B roto, la siguiente frena en `00-preparacion/03-equipos`. Corré `03-limpieza` › `06-instructor-repara` y empezá de nuevo desde `00-preparacion`.

---

## Paso 9 · Demo de resiliencia: ms-socios apagado (V3 a)

Muestra qué pasa si **ms-socios se cae**: ms-observaciones reintenta cuatro veces y responde 503, sin crear nada a medias.

### 1. Apagar ms-socios y avisarle a la colección

```bash
docker compose -f docker-compose.yml -f docker-compose.demo.yml stop ms-socios
echo "SOCIOS_DETENIDO=si" >> docs/pruebas/proceso-a/.env
```

La segunda línea es una traba de seguridad: sin ella, el pedido no sale, así nadie lo manda por error con ms-socios andando.

### 2. Mandar el pedido

En Bruno: **`02-manual` › `503 · ms-socios detenido`**, con **Send**. Tiene que dar **503 SERVICIO_NO_DISPONIBLE** después de 7 a 13 segundos, por los reintentos.

### 3. Volver a dejarlo como estaba

```bash
docker compose -f docker-compose.yml -f docker-compose.demo.yml start ms-socios
sed -i '/^SOCIOS_DETENIDO=/d' docs/pruebas/proceso-a/.env
cat docs/pruebas/proceso-a/.env
```

El último comando tiene que mostrar una sola línea: `DESFASE_SEGUNDOS=...`.

Esperá a que ms-socios vuelva a `(healthy)`:

```bash
docker compose -f docker-compose.yml -f docker-compose.demo.yml ps ms-socios
```

---

## Paso 10 · Demo de APIs externas: Horizons sin `$$SOE` (V3 b)

Muestra qué pasa si la **API de astronomía responde algo que no se puede leer**: la reserva igual se crea, pero queda CONDICIONAL con la advertencia CIELO_SIN_VERIFICAR.

Hay que **recrear ms-observaciones** para que lea el escenario nuevo y vacíe su caché. Sin recrearlo, usa la posición de Marte que ya tenía guardada y la reserva sale CONFIRMADA.

### 1. Recrear ms-observaciones con Horizons "roto"

```bash
export DEMO_HORIZONS_URL=http://wiremock:8080/horizons/sin-soe
export DEMO_OPENMETEO_URL=http://wiremock:8080/open-meteo/despejado
segundos=$(( $(date -u -d '2026-10-18T08:30:00Z' +%s) - $(date -u +%s) ))
export DEMO_DESFASERELOJ="PT${segundos}S"
echo "DESFASE_SEGUNDOS=$segundos" >| docs/pruebas/proceso-a/.env
docker compose -f docker-compose.yml -f docker-compose.demo.yml up -d --no-deps --force-recreate ms-observaciones
until docker compose -f docker-compose.yml -f docker-compose.demo.yml ps ms-observaciones | grep -q '(healthy)'; do sleep 5; done; echo 'ms-observaciones (healthy)'
```

Las líneas 3 a 5 vuelven a fijar el reloj en el 18/10, por si cerraste la ventana. La última espera sola el `(healthy)`.

### 2. Mandar los pedidos

1. **`02-manual` › `V3 b · Horizons sin $$SOE`**, con Send → **201 CONDICIONAL**, con veredicto CIELO_SIN_VERIFICAR.
2. **`02-manual` › `Cancelar reserva de C.2 · Horizons sin SOE`** → 200 CANCELADA.

**Cancelala antes de seguir:** el paso 11 usa el mismo equipo y turno, y si no da 409 SOLAPAMIENTO.

---

## Paso 11 · Demo de APIs externas: Open-Meteo sin verificar (V3 c)

Muestra qué pasa si la **API del clima responde datos vacíos**: la reserva igual se crea, pero queda CONDICIONAL con la advertencia CLIMA_SIN_VERIFICAR. El sistema nunca confirma algo que no pudo verificar (R12).

### 1. Recrear ms-observaciones con Open-Meteo "roto"

```bash
export DEMO_HORIZONS_URL=http://wiremock:8080/horizons/despejado
export DEMO_OPENMETEO_URL=http://wiremock:8080/open-meteo/valores-nulos
segundos=$(( $(date -u -d '2026-10-18T08:30:00Z' +%s) - $(date -u +%s) ))
export DEMO_DESFASERELOJ="PT${segundos}S"
echo "DESFASE_SEGUNDOS=$segundos" >| docs/pruebas/proceso-a/.env
docker compose -f docker-compose.yml -f docker-compose.demo.yml up -d --no-deps --force-recreate ms-observaciones
until docker compose -f docker-compose.yml -f docker-compose.demo.yml ps ms-observaciones | grep -q '(healthy)'; do sleep 5; done; echo 'ms-observaciones (healthy)'
```

### 2. Mandar los pedidos

1. **`02-manual` › `C.2 · Open-Meteo sin verificar`**, con Send → **201 CONDICIONAL**, con CLIMA_SIN_VERIFICAR.
2. **`02-manual` › `Cancelar reserva de C.2 · Open-Meteo sin verificar`** → 200 CANCELADA.

---

## Paso 12 · Volver a la normalidad

Saca los escenarios "rotos" y deja WireMock despejado otra vez:

```bash
unset DEMO_HORIZONS_URL DEMO_OPENMETEO_URL
segundos=$(( $(date -u -d '2026-10-18T08:30:00Z' +%s) - $(date -u +%s) ))
export DEMO_DESFASERELOJ="PT${segundos}S"
echo "DESFASE_SEGUNDOS=$segundos" >| docs/pruebas/proceso-a/.env
docker compose -f docker-compose.yml -f docker-compose.demo.yml up -d --no-deps --force-recreate ms-observaciones
until docker compose -f docker-compose.yml -f docker-compose.demo.yml ps ms-observaciones | grep -q '(healthy)'; do sleep 5; done; echo 'ms-observaciones (healthy)'
```

---

## Paso 13 · V9: el mismo traceId en los cuatro contenedores

### 1. Mandar el pedido

En Bruno: **`02-manual` › `V9 · el mismo traceId en los cuatro servicios`**, con Send → **422 R8_ALTURA_MINIMA**. Es M31 con el Dobson A: antes de rechazarla, ms-observaciones ya le preguntó a ms-equipamiento y a ms-socios, así que el pedido pasó por los cuatro contenedores. No crea nada, así que se puede repetir.

### 2. Buscar el traceId en el Gateway

```bash
docker compose -f docker-compose.yml -f docker-compose.demo.yml logs api-gateway | grep "Route matched: reservas"
```

Mirá la **última línea**. El traceId son los 32 caracteres entre corchetes, antes del guion.

### 3. Buscarlo en todos los contenedores

Cambiá `<traceId>` por el que copiaste:

```bash
docker compose -f docker-compose.yml -f docker-compose.demo.yml logs | grep <traceId>
```

Tiene que aparecer en `api-gateway`, `ms-observaciones`, `ms-equipamiento` y `ms-socios`.

---

## Paso 14 · Apagar

Al terminar la presentación:

```bash
docker compose -f docker-compose.yml -f docker-compose.demo.yml down -v
```

El `-v` borra la base del demo. Para repetir la colección **sin** `down -v`, alcanza con haber corrido las tres limpiezas.

---

## Si solo querés mostrar lo principal en la defensa

Con los pasos **1 a 7** y las corridas **1 y 2** del paso 8 ya se ven:

- **V1:** la CONFIRMADA y la CONDICIONAL;
- **V2:** el 422 por altura, el 409 por solapamiento y el 422 por habilitación;
- **V4:** el 401 sin token.

Después corré `03-limpieza` para dejarlo limpio.

## Si algo sale raro

| Qué pasa | Por qué | Qué hacer |
|---|---|---|
| Todos los pedidos fallan con `ENOTFOUND {{gateway}}` | Falta elegir el entorno en Bruno | Elegir el entorno `demo`, arriba a la derecha |
| 401 de golpe | El token venció (dura 5 min) o hubo un `down -v` | Pedir el token de nuevo |
| 503 justo después de recrear ms-observaciones | Todavía está arrancando | Esperar el `(healthy)` y mandar el pedido de nuevo |
| La reserva de Marte sale CONDICIONAL en vez de CONFIRMADA | Quedó un escenario de WireMock de otra colección o de los pasos 10 y 11 | Correr el bloque del paso 12 (o el del paso 6) |
| La reserva de Marte da 422 R13 | El reloj no se movió: el bloque se corrió en otra ventana | Correr de nuevo el bloque del paso 6 en la misma ventana |
| El ping dice otro usuario | Keycloak recordó la sesión anterior | Borrar el token en esa *Auth*, pedirlo de nuevo y tocar ↻ |
| 409 en la CONFIRMADA | Quedó la reserva de una corrida anterior | Correr `03-limpieza` y empezar de nuevo |
| `00-preparacion/03-equipos` falla | El Dobson B quedó roto de una corrida cortada | Correr `03-limpieza` › `06-instructor-repara` |
| "No se pudo leer DESFASE_SEGUNDOS" | Falta el `.env` de la colección | Correr el bloque del paso 6 |
| `required variable POSTGRES_PASSWORD is missing` | Falta el `.env` del proyecto | Paso 3 |
| `Could not find artifact ...club-commons...` | club-commons no está en tu `.m2` | Paso 5 |
| `port is already allocated` | Están levantados el stack normal y el demo a la vez | Paso 4 |

Instrucciones originales: `README.md` ("Pruebas de punta a punta", "Proceso A") y `docs/guia-despliegue.md`, sección "Proceso A".
