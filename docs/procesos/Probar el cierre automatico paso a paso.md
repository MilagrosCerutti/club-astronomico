# Probar el cierre automático paso a paso

Club Astronómico · TPI Backend 2026 · Colecciones `docs/pruebas/proceso-a/` y `docs/pruebas/proceso-b/`

El **cierre automático** es el paso 6 del proceso B del dominio y el criterio **V7** del plan (sección 8.2, etapa 8): una reserva CONFIRMADA o CONDICIONAL que nadie cerró pasa a **FINALIZADA** con `cierreAutomatico: true` **24 h después del fin del turno**, sin sumar horas al equipo y sin registrar inasistencia al socio.

Todos los comandos son para **Git Bash** y se corren **desde la carpeta del TP**, en **la misma ventana** de principio a fin. Los pedidos de Bruno se mandan **de a uno, con Send**.

---

## Antes de empezar: cómo funciona

No hay un endpoint que dispare el cierre automático. Lo dispara una tarea programada:

```
ReevaluacionTarea (D)          @Scheduled(cron = "${reevaluacion.cron}")
  └─ ReevaluacionService.ejecutar() (D)        una pasada, con un solo "ahora" del Clock
       └─ paso "cerrar automáticamente"
            └─ CierreService.cerrarAutomaticamente(ahora) (B)   CierreServiceImpl
```

- En el perfil normal el cron es **cada hora** (`"0 0 * * * *"`). En el perfil **demo**, **cada minuto** (`"0 * * * * *"`), en `ms-observaciones/src/main/resources/reservas.yml`.
- `CierreServiceImpl` busca las reservas con `fin < ahora - 24 h` (`reservas.cierre-automatico-horas: 24`) y llama a `Reserva.finalizarAutomaticamente()` (State de D), con una transacción por reserva.

Para no esperar 24 h de verdad, el demo **adelanta el reloj** de ms-observaciones con la variable `DEMO_DESFASERELOJ`, que suma un desfase al bean `Clock` (plan 8.5). La prueba tiene cuatro pasos:

1. Con el reloj en el **18/10/2026 08:30 UTC**, crear una reserva CONFIRMADA para el turno fijo del **20/10/2026, de 08:30 a 09:30 UTC**.
2. **No cerrarla.**
3. Adelantar el reloj al **21/10/2026 10:00 UTC**, cuando el turno terminó hace 24 h 30 min.
4. Esperar un minuto (la próxima pasada de la tarea) y consultar: la reserva tiene que estar **FINALIZADA** con `cierreAutomatico: true`.

El turno es fijo porque las respuestas guardadas de WireMock (Horizons y Open-Meteo) son solo de ese horario.

---

## Parte 1 · Levantar el demo desde cero

### 1. Abrir Docker Desktop

Esperá a que diga **"Engine running"**. Mientras corre esta prueba, no corras tests con Testcontainers: Docker Desktop no aguanta las dos cosas a la vez.

### 2. Abrir Git Bash e ir a la carpeta del TP

```bash
cd /c/Users/trini/Backend/tpi-backend-2026-club-astronomico
git status
```

Si querés probar lo último de `develop`:

```bash
git switch develop
git fetch --prune origin
git merge --ff-only origin/develop
```

### 3. Revisar lo instalado y crear el `.env` del proyecto

```bash
java -version             # tiene que decir 21
docker compose version    # tiene que responder con una versión
[ -f .env ] || cp .env.example .env
```

La última línea copia `.env.example` como `.env` solo si todavía no existe. Sin ese archivo, Docker no levanta.

### 4. Bajar cualquier stack que esté levantado

```bash
docker compose down
docker compose -f docker-compose.yml -f docker-compose.demo.yml down -v
```

- El primero apaga el stack normal. Si queda prendido, el demo falla con `port is already allocated`.
- El segundo apaga el demo y **borra su base**, para arrancar limpio.

### 5. Compilar

```bash
./scripts/build-all.sh
```

Tiene que terminar con `BUILD SUCCESS` en los cinco proyectos.

### 6. Levantar el demo

```bash
docker compose -f docker-compose.yml -f docker-compose.demo.yml up --build -d
```

`--build` hace falta: el demo tiene sus propias imágenes (`club-astronomico-demo-*`), y sin él se usaría una imagen vieja.

### 7. Esperar los siete `(healthy)`

```bash
until [ "$(docker compose -f docker-compose.yml -f docker-compose.demo.yml ps | grep -c '(healthy)')" -ge 7 ]; do sleep 5; done; echo 'Los siete (healthy)'
docker compose -f docker-compose.yml -f docker-compose.demo.yml ps
```

Los siete son: postgres, keycloak, api-gateway, ms-socios, ms-equipamiento, ms-observaciones y wiremock. Tarda un par de minutos.

### 8. Poner el reloj en el 18/10/2026 08:30 UTC (configuración `base`)

Pegá el bloque entero:

```bash
configuracion=base
reloj=2026-10-18T08:30:00Z
export DEMO_HORIZONS_URL=http://wiremock:8080/horizons/despejado
export DEMO_OPENMETEO_URL=http://wiremock:8080/open-meteo/despejado
segundos=$(( $(date -u -d "$reloj" +%s) - $(date -u +%s) ))
export DEMO_DESFASERELOJ="PT${segundos}S"
printf 'DESFASE_SEGUNDOS=%s\nCONFIGURACION=%s\n' "$segundos" "$configuracion" >| docs/pruebas/proceso-b/.env
docker compose -f docker-compose.yml -f docker-compose.demo.yml up -d --no-deps --force-recreate ms-observaciones
until docker compose -f docker-compose.yml -f docker-compose.demo.yml ps ms-observaciones | grep -q '(healthy)'; do sleep 5; done; echo 'ms-observaciones (healthy)'
```

Qué hace cada línea:

- **`DEMO_HORIZONS_URL` y `DEMO_OPENMETEO_URL`:** las APIs externas responden desde WireMock con cielo despejado.
- **`segundos`:** cuántos segundos hay entre el instante real y el 18/10/2026 08:30 UTC. Sale negativo, porque es una fecha pasada, y Java lo acepta igual (`PT-3456000S`).
- **`DEMO_DESFASERELOJ`:** el desfase que lee el bean `Clock` de ms-observaciones. Desde el reinicio, el reloj del servicio avanza al ritmo real a partir de ese instante.
- **`printf … >| docs/pruebas/proceso-b/.env`:** guarda el desfase y el nombre de la configuración para la colección de Bruno. Ese archivo no se sube (está en el `.gitignore` de la colección).
- **`--no-deps --force-recreate ms-observaciones`:** vuelve a crear solo ms-observaciones con las variables nuevas, sin tocar los demás servicios. No recompila.
- **`until … (healthy)`:** espera a que el servicio esté listo.

### 9. Copiar el desfase a la colección del proceso A

La reserva se crea con la colección del proceso A, que también necesita saber el desfase. Este bloque lo copia del `.env` del proceso B, para que las dos colecciones vean el mismo reloj:

```bash
(
  archivoB=docs/pruebas/proceso-b/.env
  archivoA=docs/pruebas/proceso-a/.env
  contenido=$(cat "$archivoB" 2>/dev/null | tr -d '\r')
  segundos=$(printf '%s\n' "$contenido" | sed -n 's/^DESFASE_SEGUNDOS=\(-\{0,1\}[0-9]\{1,\}\)$/\1/p')
  configuracion=$(printf '%s\n' "$contenido" | sed -n 's/^CONFIGURACION=//p')
  if [ -z "$segundos" ] || [ "$configuracion" != base ]; then
    echo "No se escribió $archivoA: $archivoB tiene que decir CONFIGURACION=base (dice ${configuracion:-nada}). Correr antes el paso 8." >&2
    exit 1
  fi
  otras=$(cat "$archivoA" 2>/dev/null | tr -d '\r' | grep -v '^DESFASE_SEGUNDOS=')
  { echo "DESFASE_SEGUNDOS=$segundos"; if [ -n "$otras" ]; then printf '%s\n' "$otras"; fi; } >| "$archivoA"
  echo "$archivoA:"; cat "$archivoA"
)
```

Tiene que mostrar `docs/pruebas/proceso-a/.env:` y una línea `DESFASE_SEGUNDOS=-…`.

**No cierres esta terminal.** Las variables `DEMO_…` viven en esta ventana. Si la cerrás, volvé a pegar el paso 8 (y el 9) antes de seguir.

---

## Parte 2 · Crear la reserva con la colección del proceso A

### 10. Abrir la colección del proceso A en Bruno

1. Abrí Bruno.
2. **Open Collection** (o *Collections → Open Collection*) → elegí la carpeta `docs/pruebas/proceso-a` dentro del TP.
3. En la barra lateral aparece **"Proceso A · Crear una reserva (Hito 1)"**.
4. Arriba a la derecha, en el selector de entorno (dice *No Environment*), elegí **`demo`**.

### 11. Pedir el token de `socio.pleno`

1. Hacé clic en el **nombre de la colección**, en la barra lateral. Se abre la configuración de la colección.
2. Pestaña **Auth**. Ya está configurada: OAuth 2.0, Authorization Code con PKCE, cliente `club-web`.
3. Bajá hasta el final y tocá **Get Access Token**.
4. Se abre el login de Keycloak. Entrá con usuario **`socio.pleno`** y contraseña **`club123`**.
   - Si Keycloak muestra fijo otro usuario ("Please re-authenticate to continue"), tocá **↻ (Restart login)** al lado del nombre y escribí `socio.pleno`.
5. No hace falta guardar (Ctrl+S) la configuración de la colección.

El token dura **5 minutos**. Si un pedido da 401 de golpe, volvé a este paso.

### 12. Mandar estos dos pedidos, con Send

| # | Dónde está en la barra lateral | Qué tiene que pasar |
|---|---|---|
| 1 | `00-preparacion` → **Ping** (`01-ping`) | 200, y el test "el token es de socio.pleno" en verde |
| 2 | `01-hito-1` → **CONFIRMADA · Marte en el turno fijo del fixture** (`01-confirmada`) | **201**, `estado: CONFIRMADA`, veredicto FACTIBLE, y el test "el desfase de la colección coincide con DEMO_DESFASERELOJ" en verde |

Los resultados de los tests se ven en la pestaña **Tests** de la respuesta, a la derecha.

En la respuesta del segundo pedido, **anotá el `id`** de la reserva. Lo vas a usar en el log (paso 17).

**No corras nada más de esta colección.** En particular, **no** corras su `03-limpieza`: cancelaría la reserva y no habría nada para cerrar.

---

## Parte 3 · Comprobar que la reserva sigue sin cerrar (colección del proceso B)

### 13. Abrir la colección del proceso B

1. **Open Collection** → carpeta `docs/pruebas/proceso-b`.
2. En la barra lateral aparece **"Proceso B · Reevaluación horaria (Hito 3a)"**.
3. Entorno **`demo`**, arriba a la derecha (cada colección tiene el suyo).
4. Clic en el nombre de la colección → **Auth** → **Get Access Token** → **`socio.pleno`** / **`club123`** (con ↻ si Keycloak muestra otro usuario).

### 14. Mandar el ping y el pedido 6.1

| # | Dónde está | Qué tiene que pasar |
|---|---|---|
| 1 | `00-preparacion` → **Ping con el token de socio.pleno** | 200, y "el token es de socio.pleno" en verde |
| 2 | `01-hito-3a` → `06-v7-cierre-automatico` → **6.1 · La reserva de V1 está CONFIRMADA y sin cerrar** | 200, y todos los tests en verde |

El 6.1 hace `GET /api/reservas`, busca la CONFIRMADA de `socio.pleno` en el turno fijo con el Refractor, **guarda su id** en la variable `idV1` (para el pedido 6.2) y comprueba que todavía tiene `cierreAutomatico: false`, y `asistio` y `horasUso` vacíos. Un test muestra el id en su nombre: "reserva N (V1)…".

Si dice que la configuración no es `base`, volvé a correr el paso 8 de la terminal (y después el 9).

---

## Parte 4 · Adelantar el reloj y ver el cierre automático

### 15. Mover el reloj al 21/10/2026 10:00 UTC (configuración `cierre`)

Volvé a la **misma terminal** de Git Bash y pegá el bloque entero:

```bash
configuracion=cierre
reloj=2026-10-21T10:00:00Z
export DEMO_HORIZONS_URL=http://wiremock:8080/horizons/despejado
export DEMO_OPENMETEO_URL=http://wiremock:8080/open-meteo/despejado
segundos=$(( $(date -u -d "$reloj" +%s) - $(date -u +%s) ))
export DEMO_DESFASERELOJ="PT${segundos}S"
printf 'DESFASE_SEGUNDOS=%s\nCONFIGURACION=%s\n' "$segundos" "$configuracion" >| docs/pruebas/proceso-b/.env
docker compose -f docker-compose.yml -f docker-compose.demo.yml up -d --no-deps --force-recreate ms-observaciones
until docker compose -f docker-compose.yml -f docker-compose.demo.yml ps ms-observaciones | grep -q '(healthy)'; do sleep 5; done; echo 'ms-observaciones (healthy)'
```

**Por qué 10:00 y no 09:30:** el turno terminó el 20/10 a las 09:30. El cierre toma las reservas con `fin < ahora - 24 h`, una comparación estricta, así que hace falta un instante **posterior** al 21/10 09:30. La media hora de margen cubre lo que tarda en arrancar el servicio.

### 16. Esperar un minuto

Después de `ms-observaciones (healthy)`, la tarea corre en el **segundo 0 del minuto siguiente**. Esperá un minuto.

### 17. Ver el cierre en el log

Reemplazá `13` por el id que anotaste en el paso 12:

```bash
id=13
docker compose -f docker-compose.yml -f docker-compose.demo.yml logs ms-observaciones | grep "Reserva ${id} cerrada"
docker compose -f docker-compose.yml -f docker-compose.demo.yml logs ms-equipamiento | grep "/horas"
docker compose -f docker-compose.yml -f docker-compose.demo.yml logs ms-socios | grep "/inasistencias"
```

Resultado esperado:

- **ms-observaciones: una línea**, parecida a esta:
  ```
  … INFO 1 --- [ms-observaciones] [   scheduling-1] [<traceId>-<spanId>] a.e.u.f.c.o.r.ReevaluacionService : Reserva 13 cerrada automáticamente, sin horas ni inasistencia
  ```
  - **`scheduling-1`** es el hilo de las tareas `@Scheduled`: el cierre no lo disparó ningún pedido HTTP.
  - **La hora de la línea es la real**, no la del reloj adelantado: `DEMO_DESFASERELOJ` desplaza solo el bean `Clock`, no la hora de los logs.
  - La línea la escribe la reevaluación (D), porque `cerrarAutomaticamente` no devuelve qué reservas cerró (Anexo A.6).
- **ms-equipamiento y ms-socios: ninguna línea.** En el demo registran cada pedido que reciben. Si el cierre automático hubiera sumado horas o registrado una inasistencia, aparecería `POST "/internal/equipos/2/horas"` o `POST "/internal/socios/…/inasistencias"`.

Si la primera línea no aparece, esperá otro minuto y repetí el comando. Buscala **antes** de correr otro bloque de reloj: el reinicio crea un contenedor nuevo y borra el log de ms-observaciones.

### 18. Consultar la reserva en Bruno: pedido 6.2

En la colección del proceso B: `01-hito-3a` → `06-v7-cierre-automatico` → **6.2 · 24 h después del turno, FINALIZADA con cierre automático** → **Send**.

Hace `GET /api/reservas/{{idV1}}` y comprueba:

| Test | Qué demuestra |
|---|---|
| 200 OK | El servicio responde con el reloj nuevo |
| estado FINALIZADA | El cierre automático pasó la reserva a FINALIZADA (State, `finalizarAutomaticamente`) |
| `cierreAutomatico: true` | Quedó marcado que la cerró el sistema y no una persona |
| `asistio` y `horasUso` vacíos | No se cargaron horas ni asistencia: la falta fue de quien tenía que cerrar, no del socio |
| no se canceló | Sin `motivoCancelacion` |
| el último aviso sigue siendo el de la creación | El cierre no avisa al socio (decisión 0015, punto 9) |

**Con todos en verde, el cierre automático está probado.**

---

## Extra para el oral · El límite de 24 h

Para mostrar que a menos de 24 h **no** cierra, hay que repetir la prueba con una reserva nueva:

1. Bajá todo con `down -v` (Parte 5) y repetí los pasos 6 a 14.
2. En el paso 15, usá `reloj=2026-10-21T09:00:00Z` en vez de 10:00. El turno terminó hace 23 h 30 min. Dejá `configuracion=cierre` igual, para que el pedido 6.2 se pueda mandar.
3. Esperá un minuto y mandá el 6.2: el test "estado FINALIZADA" **falla a propósito** y dice "Sigue CONFIRMADA". El comando `grep "Reserva ${id} cerrada"` no muestra nada.
4. Ahora corré el paso 15 con `reloj=2026-10-21T10:00:00Z`, esperá un minuto y mandá el 6.2: todo en verde.

**Qué explicar:** el cierre manual (`POST /api/reservas/{id}/cierre`) acepta hasta `fin + 24 h` inclusive (R15), y el cierre automático toma lo que terminó **antes** de `ahora - 24 h`. Los dos leen el mismo número (`reservas.cierre-automatico-horas`, en `CierreProperties`), así que nunca hay un momento en que una reserva se pueda cerrar a mano y a la vez se cierre sola. Lo mismo, sin Docker, lo prueban los tests de 23 h y 25 h de `CierreAutomaticoTest`.

---

## Parte 5 · Apagar

```bash
docker compose -f docker-compose.yml -f docker-compose.demo.yml down -v
```

La reserva queda FINALIZADA, así que no ocupa el turno ni hace falta cancelarla. **No corras la limpieza del proceso A** después de esta prueba: `01-cancelar-confirmada` responde 409 `TRANSICION_INVALIDA`, porque una reserva FINALIZADA no se cancela.

---

## Problemas frecuentes

| Qué pasa | Por qué | Qué hacer |
|---|---|---|
| `port is already allocated` al levantar | Están el stack normal y el demo a la vez | `docker compose down` (paso 4) |
| `required variable POSTGRES_PASSWORD is missing` | Falta el `.env` del proyecto | Paso 3 |
| Todos los pedidos fallan con `ENOTFOUND {{gateway}}` | Falta elegir el entorno en Bruno | Elegir `demo`, arriba a la derecha, en **cada** colección |
| "No se pudo leer DESFASE_SEGUNDOS…" | Falta el `.env` de la colección | Proceso A: paso 9. Proceso B: paso 8 |
| 401 de golpe | El token venció (dura 5 min) | Get Access Token de nuevo (paso 11 o 13) |
| El ping dice que el token no es de `socio.pleno` | Keycloak quedó con otro login | Auth de la colección → borrar el token → Get Access Token → ↻ → `socio.pleno` |
| `01-confirmada` da 409 `SOLAPAMIENTO` | Ya hay una reserva activa en el turno fijo | Empezar de cero: Parte 5 y desde el paso 6 |
| Falla "el desfase de la colección coincide…" | El `.env` del proceso A quedó viejo | Correr el paso 8 y el 9 de nuevo, y reenviar |
| El 6.1 dice que la configuración no es `base` | Ya se corrió el bloque `cierre` | Si la reserva ya quedó FINALIZADA, no se puede volver atrás: Parte 5 y empezar desde el paso 6 |
| El 6.2 dice "No hay id de la V1" | No se mandó el 6.1 en esta sesión de Bruno (o se cerró Bruno) | Lo mismo: la reserva ya no está CONFIRMADA para que el 6.1 la encuentre. Parte 5 y desde el paso 6 |
| 503 `SERVICIO_NO_DISPONIBLE` justo después del bloque | ms-observaciones todavía está arrancando | Esperar el `(healthy)` y reenviar, **sin** volver a correr el bloque |
| El 6.2 da "Sigue CONFIRMADA" | Todavía no pasó la tarea del minuto | Esperar al minuto siguiente y reenviar |
| No aparece la línea "cerrada automáticamente" pero el 6.2 está en verde | La imagen del demo es anterior a ese log | Recompilar y levantar con `--build` (pasos 5 y 6). El criterio se cumple igual |

Más detalle: Docs del pedido 6.1 y 6.2 en Bruno, [proceso-b.md](proceso-b.md) y [proceso-c.md](proceso-c.md) (flujo 3).
