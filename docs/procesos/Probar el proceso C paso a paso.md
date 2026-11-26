# Probar el proceso C paso a paso

Club Astronómico · TPI Backend 2026 · Colección `docs/pruebas/proceso-c/`

Los comandos son para **Git Bash** y se corren **desde la carpeta del TP** (la raíz del repositorio). En Bruno, cada carpeta se corre con clic derecho → **Run** (nunca *Recursive Run*), salvo en los recorridos a mano, que van pedido por pedido con **Send**.

**Qué se prueba:** el cierre de una sesión (la reserva pasa a FINALIZADA, se suman las horas al equipo y, si el socio no fue, se registra la inasistencia), la reasignación cuando se rompe un equipo (V5), la suspensión por tres inasistencias (V6), R20 en las noches y qué pasa con servicios caídos.

---

## Parte 1 · Levantar el demo desde cero

### 1. Abrir Docker Desktop

Esperá a que diga **"Engine running"**.

### 2. Ir a la carpeta del TP y traer lo último de develop

```bash
cd ~/Backend/tpi-backend-2026-club-astronomico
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

### 3. Revisar lo instalado y crear el `.env`

```bash
java -version             # tiene que decir 21
docker compose version    # tiene que responder con una versión
[ -f .env ] || cp .env.example .env
```

La última línea copia `.env.example` como `.env`, solo si todavía no existe. Sin el `.env`, Docker no levanta.

### 4. Bajar cualquier stack que esté levantado

```bash
docker compose down
docker compose -f docker-compose.yml -f docker-compose.demo.yml down -v
```

- El primero apaga el stack normal: si queda prendido, el demo falla con `port is already allocated` (los dos usan el 8080 y el 8180).
- El segundo apaga el demo y **borra su base**. El proceso C siempre arranca con la base limpia: la suspensión y las inasistencias no se pueden deshacer por la API.

### 5. Compilar

```bash
./scripts/build-all.sh
```

Tiene que terminar con `BUILD SUCCESS` en los cinco proyectos.

### 6. Levantar el demo con el reloj 25 h adelante

Pegá el bloque entero:

```bash
unset DEMO_HORIZONS_URL DEMO_OPENMETEO_URL
segundos=90000
export DEMO_DESFASERELOJ="PT${segundos}S"
echo "DESFASE_SEGUNDOS=$segundos" >| docs/pruebas/proceso-c/.env
docker compose -f docker-compose.yml -f docker-compose.demo.yml up --build -d
```

- `segundos=90000` son 25 h. El proceso C no usa la fecha fija de WireMock como el A: sus reservas quedan CONDICIONALES, y alcanza con estar más de 24 h adelante.
- El desfase se fija aunque `PT25H` sea el valor por defecto, por si en la terminal quedó el desfase de otra colección.
- La cuarta línea escribe `docs/pruebas/proceso-c/.env`, de donde Bruno lee el desfase para calcular los turnos.
- La primera línea saca los escenarios de WireMock que pudieran haber quedado de otra colección: el C usa los de por defecto.

### 7. Esperar los siete `(healthy)`

```bash
docker compose -f docker-compose.yml -f docker-compose.demo.yml ps
```

Repetilo hasta que los siete digan `(healthy)`: postgres, keycloak, api-gateway, ms-socios, ms-equipamiento, ms-observaciones y wiremock.

---

## Parte 2 · Preparar Bruno

1. Abrí Bruno → **Open Collection** → elegí la carpeta `docs/pruebas/proceso-c`.
2. Arriba a la derecha, en el selector de entorno, elegí **`demo`**.
3. Hacé clic en el nombre de la colección → pestaña **Auth** → **Get Access Token**. Se abre el login de Keycloak: entrá con **`instructor`** y contraseña **`club123`**.

### Cómo funcionan los logins

- Las subcarpetas con otro usuario (`01-pleno`, `02-investigador`, `02-inicial`, `04-comision`…) abren solas el login de Keycloak con el usuario sugerido. Entrás con ese usuario y `club123`.
- **Si Keycloak te deja fijo el usuario anterior**, tocá ↻ (*Restart login*) y escribí el correcto.
- **El primer pedido de cada subcarpeta es un ping** que controla que el token sea del usuario correcto. Si el ping falla, el problema es el token, no la regla.
- **Si un pedido da 401 de golpe**, venció el token (dura 5 minutos): pedilo de nuevo.
- **Corré todo en la misma sesión de Bruno:** los ids de las reservas y las noches quedan guardados en variables y los usan los pasos siguientes.

### Usuarios

Todos con contraseña `club123`.

| Usuario | Para qué se usa |
|---|---|
| `instructor` | Daños, reparaciones, noches, cierres con `asistio: false` y verificaciones |
| `socio.pleno` | Sus reservas, el cierre normal, el cierre con daño y el circuit breaker |
| `socio.investigador` | La reasignación al principal (tiene AVANZADA) y las tres reservas de V6 |
| `socio.inicial` | La inasistencia del recorrido 2 |
| `comision` | Consultar inasistencias y suspensiones |

### Equipos

| id | Equipo | Habilitación |
|---|---|---|
| 1 | Telescopio principal 300 mm | AVANZADA |
| 2 | Refractor 80 mm | BASICA |
| 3 | Dobson 200 mm A | BASICA |
| 4 | Dobson 200 mm B | BASICA |

El Dobson A y el B son equivalentes (CIELO_PROFUNDO, BASICA): cuando se rompe uno, las reservas pasan al otro.

---

## Parte 3 · Fase A: reasignación (pasos 1 a 8)

Cinco pedidos dicen **"(espera 90 s)"** en el nombre: tardan un minuto y medio a propósito, porque la reasignación llega con el próximo minuto del evento de ms-equipamiento o de la reevaluación. No los cortes.

| Paso | Carpeta en Bruno (clic derecho → Run) | Usuario | Qué tiene que salir |
|---|---|---|---|
| 1 | `00-preparacion` | instructor | Ping 200, los equipos 1 a 4 OPERATIVOS (200), sin token **401 NO_AUTENTICADO** |
| 2 | `01-reasignacion/01-v5-danio-directo/01-pleno` | socio.pleno | M42 con el Dobson A, día +3: 201 CONDICIONAL |
| 3 | `01-reasignacion/01-v5-danio-directo/02-investigador` | socio.investigador | M42 con el Dobson A, una hora después: 201 CONDICIONAL |
| 4 | `01-reasignacion/01-v5-danio-directo` (solo los pedidos sueltos, **Run**) | instructor | Daño en el Dobson A: 201 FUERA_DE_SERVICIO. La reserva de socio.pleno **pasa al Dobson B**; la de socio.investigador **pasa al principal** (tiene AVANZADA). Reparar el Dobson A: 200 OPERATIVO. **Esto es V5.** |
| 5 | `01-reasignacion/02-noche-ocupa-equivalente/01-pleno` | socio.pleno | M42 con el Dobson A, día +4: 201 CONDICIONAL |
| 6 | `01-reasignacion/02-noche-ocupa-equivalente` (sueltos) | instructor | Noche con el Dobson B: 201 PROGRAMADA. Daño en el Dobson A: 201. La reserva queda **CANCELADA con EQUIPO_NO_DISPONIBLE** (el único equivalente está ocupado por la noche, R16). El Dobson B sigue OPERATIVO |
| 7 | `03-limpieza-fase-a/01-pleno` y después `03-limpieza-fase-a/02-investigador` | socio.pleno, socio.investigador | Cancelan las reservas del paso 2 y 3: 200 CANCELADA (o 404) |
| 8 | `01-reasignacion/03-r20-noche` | instructor | Noche con el principal y el Refractor: 201, cupo 4. Se rompe el Refractor → la noche **sigue PROGRAMADA con cupo 2**. Se rompe el principal → **pasa a CHARLA** (R20). Reparaciones: 200. La noche **sigue en CHARLA**: no hay vuelta atrás |

- El paso 7 **no repara el Dobson A a propósito**: la fase B lo necesita roto.
- El paso 8 va **después** del 7: antes, la reserva de socio.investigador está en el principal y romperlo la cambiaría.
- En Bruno, la carpeta `02-manual` aparece entre `01-reasignacion` y `03-limpieza-fase-a`, pero **no se corre ahora**: va al final (Parte 6).

---

## Parte 4 · Fase B: cierre y V6 (pasos 9 a 14)

### 9. Crear las reservas que se van a cerrar

Corré con **Run**, en este orden:

1. `04-cierre/01-reservas/01-pleno` (socio.pleno)
2. `04-cierre/01-reservas/02-inicial` (socio.inicial)
3. `04-cierre/01-reservas/03-investigador` (socio.investigador)

Cinco reservas del día +2: todas 201 CONDICIONAL. En el resultado del **último** pedido hay un test que dice:

```
Siguiente paso: adelantar el reloj a 2026-..T07:30:00Z
```

**Copiá ese instante.**

### Adelantar el reloj

Para cerrar una sesión, la sesión tiene que haber empezado. Hay que mover el reloj de ms-observaciones al instante que copiaste. Reemplazá `<instante>` y pegá el bloque entero:

```bash
objetivo='<instante>'
segundos=$(( $(date -u -d "$objetivo" +%s) - $(date -u +%s) ))
export DEMO_DESFASERELOJ="PT${segundos}S"
echo "DESFASE_SEGUNDOS=$segundos" >| docs/pruebas/proceso-c/.env
docker compose -f docker-compose.yml -f docker-compose.demo.yml up -d --no-deps ms-observaciones
until docker compose -f docker-compose.yml -f docker-compose.demo.yml ps ms-observaciones | grep -q '(healthy)'; do sleep 5; done; echo 'ms-observaciones (healthy)'
```

- Calcula cuántos segundos faltan desde ahora hasta ese instante y los guarda en `DEMO_DESFASERELOJ` y en el `.env` de la colección.
- Compose recrea **solo** ms-observaciones (`--no-deps`), porque cambió su variable. La base se conserva.
- Esperá a que diga `ms-observaciones (healthy)`. No hace falta reabrir Bruno: relee el `.env` solo y los ids guardados se conservan.

### 10 a 14. Los cierres

| Paso | Carpeta en Bruno (Run) | Usuario | Qué tiene que salir |
|---|---|---|---|
| 10 | `04-cierre/02-pleno` | socio.pleno | Cierre con `asistio: true` y 1 h: 200 **FINALIZADA**, y las horas del Refractor **suben 1** (recorrido 1). Reserva futura con el Dobson B: 201. Cierre del Dobson B reportando un daño: 200 FINALIZADA, y el Dobson B queda **FUERA_DE_SERVICIO** |
| 11 | `04-cierre/03-instructor` | instructor | La reserva futura del Dobson B: **CANCELADA con EQUIPO_NO_DISPONIBLE** (el Dobson A sigue roto desde el paso 6). Cuatro cierres con `asistio: false`: 200 FINALIZADA, sin horas. La noche del paso 6 pasó sola a **CHARLA** por R20 |
| 12 | `04-cierre/04-comision` | comision | La inasistencia de socio.inicial (motivo `NO_ASISTIO`). Las **tres** inasistencias de socio.investigador y su **suspensión vigente de 30 días** (R4) |
| 13 | `04-cierre/05-investigador` | socio.investigador | Reserva nueva: **422 R1_SOCIO_NO_HABILITADO**, porque está suspendido. **Esto es V6.** |
| 14 | `05-limpieza` | instructor | Repara los dos Dobson: 200, o 409 TRANSICION_INVALIDA si ya estaban OPERATIVOS (las dos respuestas están bien) |

Si en el paso 10 falla el test "el reloj del servidor coincide", el `.env` de la colección no coincide con el desfase del contenedor: volvé a correr el bloque de **Adelantar el reloj**.

---

## Parte 5 · Ver lo que pasó en los logs (opcional)

```bash
docker compose -f docker-compose.yml -f docker-compose.demo.yml logs ms-equipamiento | grep "entregado"
```

Muestra los eventos de equipo FUERA_DE_SERVICIO que ms-equipamiento le entregó a ms-observaciones: uno por cada daño de la fase A y otro por el cierre con daño del paso 10. El resultado de la reasignación se ve en Bruno, en los pedidos que dicen "(espera 90 s)".

---

## Parte 6 · Recorridos a mano (servicios caídos)

Van **después del paso 14** y en este orden: 6, 9 y 10. Todo con **Send**, pedido por pedido, nunca con el Runner. Cada recorrido agrega una línea al `.env` de la colección mientras dura y la borra al final: los pedidos se frenan solos si la línea no está.

Para ver cómo está el `.env` en cualquier momento (fuera de estos recorridos tiene una sola línea, `DESFASE_SEGUNDOS=…`):

```bash
cat docs/pruebas/proceso-c/.env
```

**Importante:** para levantar un servicio detenido se usa `start`, **no** `up`. `start` conserva el desfase del reloj; un `up` en una ventana nueva lo volvería a 25 h.

### Recorrido 6 · `02-manual`: el evento queda pendiente y se entrega al volver

1. En Bruno, `02-manual/01-pleno` con **Run** (socio.pleno): "M42 con el Dobson A, día +5" → 201.
2. Detener ms-observaciones y avisarle a Bruno:

   ```bash
   docker compose -f docker-compose.yml -f docker-compose.demo.yml stop ms-observaciones
   echo "OBSERVACIONES_DETENIDO=si" >> docs/pruebas/proceso-c/.env
   ```

3. **Send** en "Daño en el Dobson A con ms-observaciones detenido" → **201**. El Gateway lo manda a ms-equipamiento, que sigue andando.
4. Ver que el evento quedó pendiente (aparece una línea por minuto, con el número de intento):

   ```bash
   docker compose -f docker-compose.yml -f docker-compose.demo.yml logs ms-equipamiento | grep "sigue pendiente"
   ```

5. Levantar ms-observaciones y borrar la línea del `.env`:

   ```bash
   docker compose -f docker-compose.yml -f docker-compose.demo.yml start ms-observaciones
   sed -i '/^OBSERVACIONES_DETENIDO=/d' docs/pruebas/proceso-c/.env
   until docker compose -f docker-compose.yml -f docker-compose.demo.yml ps ms-observaciones | grep -q '(healthy)'; do sleep 5; done; echo 'ms-observaciones (healthy)'
   ```

6. **Send** en "Con ms-observaciones de vuelta, la reserva pasa al Dobson B (espera 90 s)" → la reserva está en el **Dobson B**.
7. Ver la entrega en el log. La línea tiene "intento K" con **K > 1**: estuvo pendiente y se entregó al volver.

   ```bash
   docker compose -f docker-compose.yml -f docker-compose.demo.yml logs ms-equipamiento | grep "entregado"
   ```

8. Limpieza: **Send** en "Limpieza: reparar el Dobson A" (instructor) y, en `05-pleno-cancelar`, "Limpieza: cancelar la reserva del recorrido 6" (socio.pleno).

### Recorrido 9 · `06-manual-servicios-caidos/01-evento-atrasado`: un evento viejo no saca al equipo reparado de su noche

1. Avisarle a Bruno que empieza el recorrido (la línea queda hasta el final):

   ```bash
   echo "EVENTO_ATRASADO=si" >> docs/pruebas/proceso-c/.env
   ```

2. **Send** en "Noche del día +8 con el Dobson A" → 201 PROGRAMADA, cupo 2.
3. Detener ms-observaciones:

   ```bash
   docker compose -f docker-compose.yml -f docker-compose.demo.yml stop ms-observaciones
   echo "OBSERVACIONES_DETENIDO=si" >> docs/pruebas/proceso-c/.env
   ```

4. **Send** en "Daño en el Dobson A con ms-observaciones detenido" → 201 FUERA_DE_SERVICIO. El evento queda pendiente.
5. **Send** en "Reparar el Dobson A con ms-observaciones detenido" → 200 OPERATIVO. Reparar no genera evento.
6. Levantar ms-observaciones:

   ```bash
   docker compose -f docker-compose.yml -f docker-compose.demo.yml start ms-observaciones
   sed -i '/^OBSERVACIONES_DETENIDO=/d' docs/pruebas/proceso-c/.env
   until docker compose -f docker-compose.yml -f docker-compose.demo.yml ps ms-observaciones | grep -q '(healthy)'; do sleep 5; done; echo 'ms-observaciones (healthy)'
   ```

7. **Send** en "La noche conserva el Dobson A (espera 90 s)" → PROGRAMADA, con el Dobson A y cupo 2 (decisión 0029).
8. Ver los dos lados en los logs:

   ```bash
   docker compose -f docker-compose.yml -f docker-compose.demo.yml logs ms-equipamiento | grep "entregado"
   docker compose -f docker-compose.yml -f docker-compose.demo.yml logs ms-observaciones | grep "volvió a estar operativo"
   ```

   - ms-equipamiento: "Evento … entregado: equipo 3 FUERA_DE_SERVICIO (DANIO), intento K", con K > 1.
   - ms-observaciones: "El equipo 3 volvió a estar operativo: no se quita de sus noches".

9. Limpieza: **Send** en "Limpieza: la noche del recorrido 9 pasa a CHARLA" y después:

   ```bash
   sed -i '/^EVENTO_ATRASADO=/d' docs/pruebas/proceso-c/.env
   ```

### Recorrido 10 · `06-manual-servicios-caidos/02-circuito`: circuit breaker de ms-socios

Va **último** porque detiene ms-socios. Con el token de socio.pleno.

1. **Send** en "Ping con el token de socio.pleno" y en "Con ms-socios andando: 422 R8" → **422 R8_ALTURA_MINIMA**. Es una reserva de M42 cuando está bajo: siempre se rechaza, así que se puede repetir sin crear nada.
2. Detener ms-socios:

   ```bash
   docker compose -f docker-compose.yml -f docker-compose.demo.yml stop ms-socios
   echo "CIRCUITO=si" >> docs/pruebas/proceso-c/.env
   ```

3. **Send** en "Con ms-socios detenido o el circuito abierto: 503" **varias veces** (dos o tres). Cada uno tarda entre 7 y 13 s: son los cuatro intentos con sus esperas. Después de cada uno, mirá si se abrió el circuito:

   ```bash
   docker compose -f docker-compose.yml -f docker-compose.demo.yml logs ms-observaciones | grep "Circuito socios"
   ```

   Seguí hasta que aparezca **`Circuito socios: CLOSED -> OPEN`**.

4. **Send** en el mismo pedido otra vez → **503 en milisegundos**. Con el circuito abierto no se llama ni se reintenta: esa es la diferencia con los 7 a 13 s del paso 3.
5. Levantar ms-socios y esperar su `(healthy)`:

   ```bash
   docker compose -f docker-compose.yml -f docker-compose.demo.yml start ms-socios
   until docker compose -f docker-compose.yml -f docker-compose.demo.yml ps ms-socios | grep -q '(healthy)'; do sleep 5; done; echo 'ms-socios (healthy)'
   ```

6. Borrar la línea del `.env`:

   ```bash
   sed -i '/^CIRCUITO=/d' docs/pruebas/proceso-c/.env
   ```

7. **Send** en "Con ms-socios andando: 422 R8" → vuelve el 422. En el log aparece la recuperación:

   ```bash
   docker compose -f docker-compose.yml -f docker-compose.demo.yml logs ms-observaciones | grep "Circuito socios"
   ```

   Tiene que estar **`OPEN -> HALF_OPEN`**: pasa con la primera llamada después de los 30 s. `HALF_OPEN -> CLOSED` no aparece con este recorrido: en HALF_OPEN el circuito espera 10 llamadas de prueba antes de decidir, y este pedido hace una sola.

---

## Parte 7 · Apagar

```bash
docker compose -f docker-compose.yml -f docker-compose.demo.yml down -v
```

Para volver a correr la colección hay que empezar de nuevo desde el paso 4 de la Parte 1, **siempre con `down -v`**: la suspensión de socio.investigador, las inasistencias, el reloj adelantado y las noches en CHARLA no se pueden deshacer. Después de cada `down -v`, pedí de nuevo todos los tokens en Bruno: Keycloak reimporta el realm con claves nuevas.

---

## Para la defensa

- **Lo mínimo:** Parte 0, Parte 1, Parte 2 y los pasos **1 a 14**. Con eso se ve el cierre normal con las horas, la inasistencia, V5 (paso 4), la cancelación con EQUIPO_NO_DISPONIBLE (pasos 6 y 11), R20 (paso 8) y V6 (pasos 12 y 13). No saltees pasos: cada uno deja preparado lo que usa el siguiente (por ejemplo, el Dobson A roto del paso 6 lo necesita el paso 11).
- **Si preguntan por tolerancia a fallas:** el recorrido 6 (evento pendiente que se entrega al volver) y el 10 (circuit breaker).

## Problemas frecuentes

| Qué pasa | Por qué | Qué hacer |
|---|---|---|
| `docker-credential-desktop: executable file not found in %PATH%` | Git Bash corta el PATH antes de la carpeta de Docker | Parte 0 |
| `port is already allocated` | Están levantados el stack normal y el demo a la vez | `docker compose down` (paso 4) |
| `required variable POSTGRES_PASSWORD is missing` | Falta el `.env` del proyecto | Paso 3 |
| "No se pudo leer DESFASE_SEGUNDOS" | Falta `docs/pruebas/proceso-c/.env` | Correr el bloque del paso 6 |
| Todos los pedidos fallan con `ENOTFOUND {{gateway}}` | Falta elegir el entorno en Bruno | Elegir `demo`, arriba a la derecha |
| 401 de golpe | El token venció (5 min) o hubo un `down -v` | Pedir el token de nuevo |
| El ping muestra otro usuario | Keycloak quedó con el login anterior | Borrar el token en *Auth*, pedirlo de nuevo y usar ↻ |
| 503 justo después de recrear o levantar ms-observaciones | Todavía está arrancando | Esperar el `(healthy)` y reenviar |
| Paso 10: falla "el reloj del servidor coincide" | El `.env` de la colección no coincide con el contenedor | Volver a correr **Adelantar el reloj** |
| Un pedido de los recorridos a mano no sale y avisa que falta una línea | No se agregó (o no se borró) la línea del `.env` | `cat docs/pruebas/proceso-c/.env` y revisar el paso |
| Una reserva de socio.investigador da 422 R1 en la fase A | Quedó la suspensión de una corrida anterior | `down -v` y empezar de nuevo |

Instrucciones originales: pestaña *Docs* de la colección en Bruno, los Docs de `02-manual` y `06-manual-servicios-caidos`, y `docs/guia-despliegue.md`, sección "Proceso C".
