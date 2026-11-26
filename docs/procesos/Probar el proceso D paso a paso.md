# Probar el proceso D paso a paso

Club Astronómico · TPI Backend 2026 · Colección `docs/pruebas/proceso-d/`

Los comandos son para **Git Bash** y se corren **desde la carpeta del TP**. Los pedidos de Bruno se mandan **de a uno, con Send**, en el orden de la tabla.

---

## Parte 1 · Levantar el demo desde cero

### 1. Abrir Docker Desktop

Esperá a que diga **"Engine running"**.

### 2. Ir a la carpeta del TP y traer lo último de develop

```bash
cd /c/dev/tpi-backend-2026-club-astronomico
git status
git switch develop
git fetch --prune origin
git merge --ff-only origin/develop
```

Si en vez de usar tu carpeta querés clonar desde cero:

```bash
cd ~/Desktop
git clone https://labsys.frc.utn.edu.ar/gitlab/backend-app/cohorte/2026/3k2/409029-cerutti/tpi-backend-2026-club-astronomico.git
cd tpi-backend-2026-club-astronomico
git switch develop
```

### 2 b. Revisar lo instalado y crear el `.env`

```bash
java -version             # tiene que decir 21
docker compose version    # tiene que responder con una versión
[ -f .env ] || cp .env.example .env
```

La última línea copia `.env.example` como `.env`, solo si todavía no existe. Sin el `.env`, Docker no levanta.

### 3. Bajar cualquier stack que esté levantado

```bash
docker compose down
docker compose -f docker-compose.yml -f docker-compose.demo.yml down -v
```

- El primero apaga el stack normal.
- El segundo apaga el demo y borra su base, para arrancar limpio.

### 4. Compilar

```bash
./scripts/build-all.sh
```

Tiene que terminar con `BUILD SUCCESS` en los cinco proyectos.

### 5. Levantar el demo

```bash
docker compose -f docker-compose.yml -f docker-compose.demo.yml up --build -d
```

### 6. Esperar los siete `(healthy)`

```bash
docker compose -f docker-compose.yml -f docker-compose.demo.yml ps
```

Repetilo hasta que los siete digan `(healthy)`: postgres, keycloak, api-gateway, ms-socios, ms-equipamiento, ms-observaciones y wiremock.

### 7. Mover el reloj a la configuración `base` (18/10/2026 06:00 UTC)

Pegá el bloque entero:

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

- Esperá a que diga `ms-observaciones (healthy)`.
- **No cierres esta terminal:** los otros bloques usan las mismas variables.

> ⏱ **Importante:** desde este momento tenés **2 h 30** para crear la noche de clima (el pedido 1.1). Después faltarían menos de 48 h y se rechazaría.

---

## Parte 2 · Preparar Bruno

1. Abrí Bruno → **Open Collection** → elegí la carpeta `docs/pruebas/proceso-d`.
2. Arriba a la derecha, en el selector de entorno, elegí **`demo`**.
3. Hacé clic en el nombre de la colección → pestaña **Auth** → **Get Access Token**. Se abre el login de Keycloak: entrá con **`instructor`** y contraseña **`club123`**.

### Cómo funcionan los logins

Cada subcarpeta tiene su propio usuario. Cuando mandes el primer pedido de una subcarpeta, Bruno abre solo el login de Keycloak con el usuario sugerido. Entrás con ese usuario y `club123`.

- **Si Keycloak te deja fijo el usuario anterior**, tocá ↻ (*Restart login*) y escribí el correcto.
- **Fijate siempre en el ping**, el primer pedido de cada subcarpeta: tiene que mostrar el usuario correcto. Si te equivocás de usuario, la inscripción queda a nombre de otra persona y hay que empezar de nuevo con `down -v`.
- **Si un pedido da 401 de golpe**, venció el token (dura 5 minutos). Pedilo de nuevo.
- **Si da 503 justo después de un reinicio**, ms-observaciones todavía está arrancando: esperá y reenviá.

No uses el Runner: no entra a las subcarpetas.

### Usuarios

Todos con contraseña `club123`.

| Usuario | Para qué se usa |
|---|---|
| `instructor` | Crear noches, consultar, romper y reparar equipos |
| `visitante` | Inscribirse en las noches |
| `socio.pleno`, `socio.inicial`, `socio.investigador` | Inscribirse (todos tienen el rol VISITANTE) |
| `comision` | Inscribirse; queda en lista de espera |
| `socio.moroso` | Inscribirse aunque deba la cuota |

---

## Parte 3 · El recorrido en Bruno

| Paso | Carpeta en Bruno | Usuario | Qué tiene que salir |
|---|---|---|---|
| 0 | `00-preparacion` (los 3 pedidos) | instructor | 200: los 4 equipos OPERATIVOS y las franjas libres |
| 1.1 | `01-crear-noche-clima` | instructor | 201 PROGRAMADA, cupo 4 |
| 1.2 | `02-crear-noche-v8` | instructor | 201 PROGRAMADA, cupo 4 |
| 1.3 | `03-v8-47h59-rechazada` | instructor | **422 R18_NOCHE_INVALIDA** (V8: hacen falta 48 h) |
| 1.4 | `04-visitante` | visitante | 201 CONFIRMADA, orden 1 |
| 1.5 | `05-socio-pleno` | socio.pleno | 201 CONFIRMADA, orden 2 |
| 1.6 | `06-socio-inicial` | socio.inicial | 201 CONFIRMADA, orden 3 |
| 1.7 | `07-socio-investigador` | socio.investigador | 201 CONFIRMADA, orden 4 (se llena el cupo) |
| 1.8 | `08-comision` | comision | 201 **EN_ESPERA**, orden 5 |
| 1.9 | `09-consultar-noche` | instructor | 4 confirmadas y 1 en espera |
| 1.10 | `10-socio-pleno-cancela` | socio.pleno | 200 CANCELADA |
| 1.11 | `11-promocion` | instructor | La orden 5 pasó a **CONFIRMADA** (promoción) |
| 1.12 | `12-socio-moroso` | socio.moroso | 201 EN_ESPERA, orden 6 (no importa la cuota) |
| 1.13 | `13-danio-dobson-b` | instructor | 201, el Dobson B queda FUERA_DE_SERVICIO |
| 1.14 | `14-cupo-baja` | instructor | El cupo baja de 4 a 2 (R20) |
| 1.15 | `15-vuelven-delante` | instructor | Confirmadas 1 y 3; en espera 4, 5 y 6 |
| 1.16 | `16-visitante-cancela` | visitante | 200 CANCELADA |
| 1.17 | `17-promocion-de-la-4` | instructor | Sube la orden 4, no la 6 |
| 1.18 | `18-danio-dobson-a` | instructor | 201, el Dobson A queda FUERA_DE_SERVICIO |
| 1.19 | `19-sin-equipos` | instructor | La noche pasa a **CHARLA** (era el último equipo) |
| manual | `02-manual` (carpeta aparte, fuera de `01-recorrido`) | usuario nuevo | En Keycloak tocá **Register** y creá un usuario. Ping 200 e inscripción 201 EN_ESPERA, orden 7 |
| 1.20 | `20-visitante-clima` | visitante | 201 CONFIRMADA en la noche de clima |
| 1.21 | `21-socio-pleno-ocupado` | socio.pleno | **409 SOLAPAMIENTO**: el Refractor está ocupado por la noche (R17) |

Si un pedido de estado falla (1.14 o 1.19), esperá al segundo 0 del minuto siguiente, cuando pasa la reevaluación, y reenvialo.

---

## Parte 4 · Los tres reinicios del reloj

Se corren en la **misma terminal** de la Parte 1.

### Antes de 1.22 · Reinicio `nublado-20h` (faltan 20 h y el clima es malo)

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

Esperá un minuto y mandá **`22-r19-nublado`** (los dos pedidos). La noche de clima tiene que pasar a **CHARLA** (R19). Si no, esperá al minuto siguiente y reenviá.

### Antes de 1.23 · Reinicio `despejado-20h` (mismo reloj, clima bueno)

```bash
(
  configuracion=despejado-20h
  archivo=docs/pruebas/proceso-d/.env
  contenido=$(cat "$archivo" 2>/dev/null | tr -d '\r')
  segundos=$(printf '%s\n' "$contenido" | sed -n 's/^DESFASE_SEGUNDOS=\(-\{0,1\}[0-9]\{1,\}\)$/\1/p')
  previa=$(printf '%s\n' "$contenido" | sed -n 's/^CONFIGURACION=//p')
  case "$previa" in nublado-20h|despejado-20h) ;; *) segundos= ;; esac
  if [ -z "$segundos" ]; then
    echo "No se reinició: corré primero el bloque de nublado-20h" >&2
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

Mandá **`23-socio-pleno-libre`**, con `socio.pleno`:

- la reserva del Refractor ahora sale **201 CONFIRMADA**, porque en CHARLA el equipo quedó libre;
- después mandá el pedido de cancelar de esa misma carpeta (1.24).

### Antes de 1.25 · Reinicio `cierre` (las dos noches terminaron)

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

Esperá un minuto y mandá **`25-cierre`**: las dos noches tienen que estar **FINALIZADAS**.

---

## Parte 5 · Limpieza y apagar

1. En Bruno, corré la carpeta **`03-limpieza`**: repara el Dobson A y el B y cancela la reserva que haya quedado. Las reparaciones pueden dar 200, o 409 si el equipo ya estaba bien; las dos respuestas están bien.
2. Para apagar todo:

```bash
docker compose -f docker-compose.yml -f docker-compose.demo.yml down -v
```

---

## Si solo querés mostrar V8 en la defensa

Alcanza con la **Parte 1**, la **Parte 2** y los pasos **0 a 1.11** de la Parte 3:

- **1.3** muestra que una noche a 47 h 59 min se rechaza;
- **1.4 a 1.8** muestran el cupo lleno y la lista de espera;
- **1.10 y 1.11** muestran la promoción automática.

## Problemas frecuentes

| Qué pasa | Por qué | Qué hacer |
|---|---|---|
| 401 de golpe | El token venció (dura 5 min) o hubo un `down -v` | Pedir el token de nuevo |
| 503 justo después de un reinicio | ms-observaciones todavía no está `(healthy)` | Esperar y reenviar, sin volver a correr el bloque |
| El ping muestra otro usuario | Keycloak quedó con el login anterior | Borrar el token en *Auth*, pedirlo de nuevo y usar ↻ |
| "No se pudo leer DESFASE_SEGUNDOS" | Falta el `.env` de la colección | Correr el bloque de `base` |
| `port is already allocated` | Están levantados el stack normal y el demo a la vez | `docker compose down` del otro |
| 1.1 da 422 | Pasaron más de 2 h 30 desde el bloque `base` | Volver a correr el bloque `base` |
| Todos los pedidos fallan con `ENOTFOUND {{gateway}}` | Falta elegir el entorno en Bruno | Elegir el entorno `demo`, arriba a la derecha |
| Un bloque de reinicio no cambia nada | Se corrió en otra ventana de Git Bash | Correr todos los bloques en la misma ventana |
| `required variable POSTGRES_PASSWORD is missing` | Falta el `.env` del proyecto | Paso 2 b |

Instrucciones originales: pestaña *Docs* de la colección en Bruno y `docs/guia-despliegue.md`, sección "Proceso D".
