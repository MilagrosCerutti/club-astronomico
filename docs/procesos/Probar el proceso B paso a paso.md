# Probar el proceso B paso a paso

Club Astronómico · TPI Backend 2026 · Colección `docs/pruebas/proceso-b/`

El proceso B es la **reevaluación horaria**: una tarea `@Scheduled` de ms-observaciones que cada hora (cada minuto en el demo) revisa las reservas y las noches. Acá se prueban sus seis criterios (etapa 8 del plan) y V7.

Los comandos son para **Git Bash** y se corren **desde la carpeta del TP**. Los pedidos de Bruno se mandan **de a uno, con Send**, en el orden de la tabla.

---

## Qué se prueba

| Criterio | Qué tiene que pasar |
|---|---|
| 1 | Una reserva **CONDICIONAL** pasa a **CONFIRMADA** cuando ya hay datos |
| 2 | A **más de 24 h** con clima malo: sigue CONFIRMADA y suma la advertencia `CLIMA_DESFAVORABLE` |
| 3 | A **24 h o menos** con clima malo: se cancela con motivo **CLIMA**, sin penalidad (R14) |
| 4 | **Open-Meteo caído**: la reserva suma `ESTADO_NO_CONFIRMADO` y **nunca se cancela** |
| 5 | Una **REACOMODO_PENDIENTE** a la que le llega el turno: se cancela con **EQUIPO_NO_DISPONIBLE** (R16) |
| 6 (V7) | Una reserva **sin cerrar 24 h después del turno** pasa a **FINALIZADA** con `cierreAutomatico: true` |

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

### 7. Dejar listo el comando que mueve el reloj

El proceso B necesita cambiar el reloj y el clima varias veces. Para no repetir el bloque largo, pegá **una sola vez** esta función y las variables de los escenarios:

```bash
# Escenarios de WireMock
H_OK=http://wiremock:8080/horizons/despejado
M_OK=http://wiremock:8080/open-meteo/despejado
M_NUBLADO=http://wiremock:8080/open-meteo/nublado
M_FUERA=http://wiremock:8080/open-meteo/fuera-de-alcance
M_CAIDO=http://open-meteo-caido.invalid      # URL inválida: simula Open-Meteo caído

# reiniciar_demo <configuracion> <reloj UTC> <url Horizons> <url Open-Meteo>
reiniciar_demo() {
  local configuracion=$1 reloj=$2 horizons=$3 openmeteo=$4
  local segundos
  export DEMO_HORIZONS_URL=$horizons
  export DEMO_OPENMETEO_URL=$openmeteo
  segundos=$(( $(date -u -d "$reloj" +%s) - $(date -u +%s) ))
  export DEMO_DESFASERELOJ="PT${segundos}S"
  printf 'DESFASE_SEGUNDOS=%s\nCONFIGURACION=%s\n' "$segundos" "$configuracion" >| docs/pruebas/proceso-b/.env
  docker compose -f docker-compose.yml -f docker-compose.demo.yml up -d --no-deps --force-recreate ms-observaciones
  until docker compose -f docker-compose.yml -f docker-compose.demo.yml ps ms-observaciones | grep -q '(healthy)'; do sleep 5; done
  echo "ms-observaciones (healthy) · configuracion=$configuracion · reloj=$reloj"
}
```

Y arrancá en la configuración `base` (18/10/2026 06:00 UTC, clima despejado):

```bash
reiniciar_demo base 2026-10-18T06:00:00Z $H_OK $M_OK
```

- Esperá a que diga `ms-observaciones (healthy)`.
- **No cierres esta terminal:** la función y las variables viven en esta ventana. Si la cerrás, volvé a pegar este paso.

---

## Parte 2 · Preparar Bruno

1. Abrí Bruno → **Open Collection** → elegí la carpeta `docs/pruebas/proceso-b`.
2. Arriba a la derecha, en el selector de entorno, elegí **`demo`**.
3. Hacé clic en el nombre de la colección → pestaña **Auth** → **Get Access Token**. Se abre el login de Keycloak: entrá con **`socio.pleno`** y contraseña **`club123`**.

### Cómo funcionan los logins

- **Si Keycloak te deja fijo el usuario anterior**, tocá ↻ (*Restart login*) y escribí el correcto.
- **Fijate siempre en el ping**, el primer pedido de cada carpeta: tiene que mostrar el usuario correcto.
- **Si un pedido da 401 de golpe**, venció el token (dura 5 minutos). Pedilo de nuevo.
- **Si da 503 justo después de un reinicio**, ms-observaciones todavía está arrancando: esperá y reenviá.
- No hace falta guardar (Ctrl+S) la configuración de la colección ni de las carpetas: modifica archivos del clon.

No uses el Runner sobre toda la colección: corré cada carpeta con clic derecho → **Run**, o mandá los pedidos de a uno con Send.

### Usuarios

Todos con contraseña `club123`.

| Usuario | Para qué se usa |
|---|---|
| `socio.pleno` | Crear y consultar las reservas |
| `instructor` | Reportar el daño de un equipo (criterio 5) y cerrar sesiones |

---

## Parte 3 · El recorrido por criterios

Las reservas se hacen con **socio.pleno**, el **Refractor (equipo 2)** y **Marte**, el turno de V1 (20/10/2026, 08:30 a 09:30 UTC). Los pedidos están en las carpetas de `01-hito-3a/` de la colección; la pestaña **Docs** de cada una dice qué configuración necesita.

Después de **cada reinicio** esperá **hasta un minuto**: la reevaluación corre en el segundo 0 de cada minuto. Si el resultado no cambió, esperá al minuto siguiente y reenviá el pedido de consulta.

### Criterio 1 · CONDICIONAL pasa a CONFIRMADA

1. Reiniciá con el clima **fuera de alcance**:

   ```bash
   reiniciar_demo base 2026-10-18T06:00:00Z $H_OK $M_FUERA
   ```

2. En Bruno (socio.pleno): crear la reserva → **201 CONDICIONAL** con `CLIMA_SIN_VERIFICAR` o fuera de alcance.
3. Reiniciá con el clima **despejado**:

   ```bash
   reiniciar_demo base 2026-10-18T06:00:00Z $H_OK $M_OK
   ```

4. Esperá un minuto y consultá la reserva → **CONFIRMADA**.

### Criterio 2 · CLIMA_DESFAVORABLE a más de 24 h

1. Con una reserva CONFIRMADA (faltan unas 50 h), reiniciá con clima **nublado**, sin mover el reloj:

   ```bash
   reiniciar_demo base 2026-10-18T06:00:00Z $H_OK $M_NUBLADO
   ```

2. Esperá un minuto y consultá la reserva → sigue **CONFIRMADA** y en `advertencias` aparece `CLIMA_DESFAVORABLE`.

### Criterio 3 · Cancelación por CLIMA a 24 h o menos

1. Con la misma reserva, adelantá el reloj a 20 h antes del turno y dejá el clima **nublado**:

   ```bash
   reiniciar_demo nublado-20h 2026-10-19T12:30:00Z $H_OK $M_NUBLADO
   ```

2. Esperá un minuto y consultá la reserva → **CANCELADA**, motivo **CLIMA**, con aviso al socio y sin inasistencia.

### Criterio 4 · Open-Meteo caído: nunca se cancela

1. Creá una reserva nueva (con clima despejado) y, cuando esté CONFIRMADA, reiniciá con Open-Meteo **caído**:

   ```bash
   reiniciar_demo base 2026-10-18T06:00:00Z $H_OK $M_CAIDO
   ```

2. Esperá un minuto y consultá la reserva → sigue **CONFIRMADA** con la advertencia `ESTADO_NO_CONFIRMADO`.
3. Confirmá en el log que no se canceló:

   ```bash
   docker compose -f docker-compose.yml -f docker-compose.demo.yml logs --since 3m ms-observaciones | grep -i "Aviso al socio"
   ```

### Criterio 5 · REACOMODO_PENDIENTE y llega el turno (R16)

1. Dejá una reserva CONFIRMADA en el Refractor y **detené ms-socios**:

   ```bash
   docker compose -f docker-compose.yml -f docker-compose.demo.yml stop ms-socios
   ```

2. En Bruno, con **instructor**: reportar un daño en el equipo 2 (`POST /api/equipos/2/danios`) → **201**, el Refractor queda FUERA_DE_SERVICIO.
3. Esperá un minuto y consultá la reserva → **REACOMODO_PENDIENTE** (no se puede verificar la habilitación del equivalente sin ms-socios).
4. Adelantá el reloj hasta que el turno ya empezó (con ms-socios todavía detenido):

   ```bash
   reiniciar_demo turno-empezado 2026-10-20T08:45:00Z $H_OK $M_OK
   ```

5. Esperá un minuto y consultá la reserva → **CANCELADA**, motivo **EQUIPO_NO_DISPONIBLE**.
6. **Volvé a levantar ms-socios**:

   ```bash
   docker compose -f docker-compose.yml -f docker-compose.demo.yml start ms-socios
   ```

### Criterio 6 (V7) · Cierre automático

1. Dejá una reserva CONFIRMADA **sin cerrar** (la de V1: 20/10, 08:30 a 09:30 UTC).
2. Adelantá el reloj a 24 h 30 min después del fin del turno:

   ```bash
   reiniciar_demo cierre 2026-10-21T10:00:00Z $H_OK $M_OK
   ```

3. Esperá un minuto y consultá la reserva → **FINALIZADA**, `cierreAutomatico: true`, `asistio` y `horasUso` vacíos.
4. Buscá la línea en el log:

   ```bash
   docker compose -f docker-compose.yml -f docker-compose.demo.yml logs ms-observaciones | grep "cerrada automáticamente"
   ```

   Tiene que aparecer `Reserva N cerrada automáticamente, sin horas ni inasistencia`, en el hilo `scheduling-1`.

---

## Extra · El traceId de la reevaluación

La reevaluación no tiene un pedido HTTP, así que cada pasada genera **su propio traceId**. Para ver que llega a ms-equipamiento:

```bash
docker compose -f docker-compose.yml -f docker-compose.demo.yml logs ms-observaciones | grep "scheduling-1" | tail -n 3
```

Copiá el traceId (la parte antes del guion, entre corchetes, después del nombre del hilo) y buscalo en los otros servicios:

```bash
docker compose -f docker-compose.yml -f docker-compose.demo.yml logs | grep <traceId>
```

Tiene que aparecer en ms-observaciones y en ms-equipamiento (la consulta del estado del equipo).

---

## Parte 4 · Limpieza y apagar

1. En Bruno, corré la carpeta de limpieza de la colección: cancela las reservas que hayan quedado y repara el equipo roto (`POST /api/equipos/2/reparacion`). La reparación puede dar 200, o 409 si el equipo ya estaba bien; las dos respuestas están bien.
2. Si dejaste ms-socios detenido, levantalo antes de seguir con otra prueba.
3. Para apagar todo:

```bash
docker compose -f docker-compose.yml -f docker-compose.demo.yml down -v
```

---

## Si solo querés mostrar el proceso B en la defensa

Alcanza con la **Parte 1**, la **Parte 2** y estos tres criterios, que cuentan la historia de la regla:

- **Criterio 2 → 3:** el mismo pronóstico malo solo advierte a más de 24 h y cancela a 24 h o menos (R14).
- **Criterio 4:** sin Open-Meteo nunca se cancela, solo se advierte.
- **Criterio 6 (V7):** lo que nadie cierra se cierra solo, sin sancionar al socio.

## Problemas frecuentes

| Qué pasa | Por qué | Qué hacer |
|---|---|---|
| `reiniciar_demo: command not found` | Se cerró la terminal o se usó otra ventana | Volver a pegar el paso 7 de la Parte 1 en la misma ventana |
| 401 de golpe | El token venció (dura 5 min) o hubo un `down -v` | Pedir el token de nuevo |
| 503 justo después de un reinicio | ms-observaciones todavía no está `(healthy)` | Esperar y reenviar, sin volver a correr el reinicio |
| La reserva no cambió de estado | La reevaluación corre en el segundo 0 de cada minuto | Esperar al minuto siguiente y reenviar la consulta |
| El ping muestra otro usuario | Keycloak quedó con el login anterior | Borrar el token en *Auth*, pedirlo de nuevo y usar ↻ |
| "No se pudo leer DESFASE_SEGUNDOS" | Falta el `.env` de la colección | Correr `reiniciar_demo base ...` del paso 7 |
| `port is already allocated` | Están levantados el stack normal y el demo a la vez | `docker compose down` del otro |
| Todos los pedidos fallan con `ENOTFOUND {{gateway}}` | Falta elegir el entorno en Bruno | Elegir el entorno `demo`, arriba a la derecha |
| El criterio 5 da CONFIRMADA en vez de REACOMODO_PENDIENTE | ms-socios no estaba detenido, y se reasignó al equivalente | Detener ms-socios **antes** de reportar el daño |
| `required variable POSTGRES_PASSWORD is missing` | Falta el `.env` del proyecto | Paso 2 b |

Instrucciones originales: pestaña *Docs* de la colección en Bruno y `docs/guia-despliegue.md`, sección "Proceso B".
