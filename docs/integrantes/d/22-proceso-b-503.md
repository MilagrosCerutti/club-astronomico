# 22 · Colección del proceso B: el 503 del Gateway mientras un servicio arranca
Autora: Valentina Bolaño (D) · MR: pendiente · Revisora: Milagros Cerutti (B), como en el [documento 10](10-proceso-b-e2e.md), que creó la colección · Estado: en curso (secciones 1 a 4) · Rama: `test/d-proceso-b-503` · Base: `develop` en `e6f3182` (con los MR !104 y !105) · Decisiones: no hay una decisión nueva (sección 4); la próxima libre es la 0031 · Continúa: el [documento 21](21-readme-entrega.md) (su pendiente "La colección del proceso B con el 503") y las secciones 17 de los documentos [10](10-proceso-b-e2e.md) y [11](11-proceso-c.md)

## 1. Objetivo funcional

Dejar la colección del proceso B (`docs/pruebas/proceso-b/`) de acuerdo con lo que responde hoy el Gateway cuando un servicio todavía está arrancando. No cambia ninguna conducta del sistema: son las pistas de los tests y los Docs de los pedidos.

Desde el MR !99 de C (`7b59279`, `FallaDestinoGlobalFilter`), si el Gateway no puede conectar con el servicio de destino, responde 503 `SERVICIO_NO_DISPONIBLE` con ProblemDetail y el `detail` "El servicio de destino no está disponible". Antes respondía un 500 con su cuerpo por defecto (`timestamp`, `path`, `status`, `error`, `requestId`, sin `codigo`). Eso es lo que vio la colección en su corrida del 10/11/2026, y lo que siguen diciendo 13 de sus archivos:

- **12 pedidos que van después de un reinicio de ms-observaciones,** en `01-hito-3a/`, y `opencollection.yml`. Si el pedido sale antes del `(healthy)`, el test explica el 500 y los Docs dicen que hay que esperar y reenviar;
- **`05-reacomodo-vencido/05-socios-disponible.yml`:** sus Docs dicen que, mientras ms-socios arranca, `GET /api/socios/ping` da el mismo 500.

C ya probó el 503 en el stack con ms-observaciones **detenido** (documento 21, sección 13). Lo que falta, y lo que prueba esta tarea, es otro caso: **el servicio arrancando**, después de un reinicio de ms-observaciones o de levantar ms-socios. Es el caso que describe la colección.

Son dos partes:

1. **Una prueba dirigida en el stack, con el perfil `demo`,** y no una corrida completa de la colección:
   - a) reiniciar ms-observaciones con el bloque de un pedido y mandar un pedido de `01-hito-3a` antes del `(healthy)`, a propósito;
   - b) en el criterio 5, levantar ms-socios y mandar 5.5 antes de su `(healthy)`.
2. **Con lo que se vea ahí, cambiar los 13 archivos.**

Al final, quien corra la colección y mande un pedido antes de tiempo ve una pista que coincide con lo que respondió el Gateway. En los pedidos que crean una reserva, la pista le dice también de dónde viene el 503.

## 2. Relación con el dominio

- **Dominio §8 (fallas y resiliencia):** cuando ms-socios o ms-equipamiento no responden, "se devuelve un 503 claro". La tabla del §8 no tiene una fila para el Gateway con un servicio de destino caído o arrancando. El 503 de C sigue el mismo criterio.
- **Plan, Anexo A.4:** `SERVICIO_NO_DISPONIBLE` es el código del 503. El Gateway usa el mismo código y el mismo HTTP sin cambiar el nombre (documento 21, sección 4).
- **Decisión 0002:** el formato ProblemDetail (`type`, `title`, `status`, `detail`, `instance`, `codigo`). `Problemas.desde` (club-commons) usa el mensaje de la excepción como `detail`. Por eso el 503 de ms-observaciones dice qué servicio no respondió, y el del Gateway no.
- **Decisión 0006:** los clientes HTTP de ms-observaciones traducen la falla de ms-socios o de ms-equipamiento a `ServicioNoDisponibleException`, con los mensajes "ms-socios no está disponible" (`SociosClientImpl`) y "ms-equipamiento no está disponible" (`EquipamientoClientImpl`).
- **Plan 8.2, etapa 8 (Hito 3a), y plan 8.5 (perfil `demo`):** la colección del proceso B y los reinicios de ms-observaciones con otra configuración. Mientras el servicio arranca, se espera que el Gateway no tenga a quién reenviar el pedido: es lo que confirma la prueba de esta tarea.

## 3. Responsabilidad arquitectónica

- **Lo que modifico, todo mío:**
  - la colección del proceso B, `docs/pruebas/proceso-b/` (documento 10): 13 archivos, solo las pistas de los tests y los Docs;
  - el README (plan 7.4): el documento 22 en la lista de documentos y en la fila de la colección del proceso B, y, si la corrida confirma el 503 con el servicio arrancando, una frase corta en la fila de infraestructura;
  - una línea "Resuelto en…" en las secciones 17 de mis documentos 10, 11 y 21.
- **Lo que solo se describe, sin tocarlo:**
  - `FallaDestinoGlobalFilter` y `GatewayIntegrationTest.destinoCaidoRespondeProblemDetail503` (C, MR !99);
  - `SociosClientImpl` (A) y `EquipamientoClientImpl` (B), por los textos de su `detail`, y `Problemas.desde` (club-commons);
  - el modelo de los cambios: el MR !102 de A en la colección del proceso D (`c9eefa3`).
- **No me corresponde, y no lo toco:**
  - **la fila del 503 del Gateway en `docs/errores.md`** (línea 85). La escribió C en el MR !99 y cita solo su test. Si suma esta corrida, lo decide C: va como aviso en la sección 17. `docs/errores.md` no cambia en este MR;
  - **la línea 402 del [documento 13 de A](../a/13-noches-e2e.md),** que todavía dice "500 del Gateway". Ya está avisada en el documento 21, sección 17.

## 4. Decisiones de diseño

**La prueba**

| Tema | Alternativas | Elegida y por qué |
|---|---|---|
| Qué se corre | a) La colección completa; b) una prueba dirigida: los pedidos donde se puede abrir la ventana del arranque | **b).** Los criterios no cambian: cambia solo lo que responde el Gateway antes del `(healthy)`. Una corrida completa no agrega nada a eso, y en el README la fecha de la última corrida completa sigue siendo la del 10/11/2026 |
| Qué pedido se manda antes del `(healthy)` de ms-observaciones | a) Solo un GET; b) un POST (1.1), y un GET (1.2) si se puede | **b).** El POST es el pedido que lleva la pista larga, porque ahí el 503 puede venir de tres lados. 1.1 tiene su propio bloque de reinicio en los Docs, y el de 1.2 vuelve a reiniciar, así que los dos casos salen del criterio 1. Según los Docs de 5.1, el criterio 5 necesita solo la configuración `base`, ms-socios andando y el turno libre, así que se espera poder correrlo sin los criterios 2 a 4 |
| ms-socios arrancando | a) No probarlo; b) mandar 5.5 antes del `(healthy)` de ms-socios | **b).** Es el texto de `05-socios-disponible.yml`. Se esperan dos causas posibles, según el momento del envío: el nombre del servicio todavía no se resuelve (`UnknownHostException`), o ya se resuelve pero nadie atiende el puerto (conexión rechazada, `ConnectException`). Con `--force-recreate`, ms-observaciones también puede dar cualquiera de las dos. El filtro responde el mismo 503 con las dos, y la causa queda en el WARN del Gateway. Cuál aparece se confirma en el paso 2 (sección 13) |
| Qué se anota | a) Solo el estado; b) el estado, el `Content-Type`, el JSON completo, el WARN del Gateway con su `traceId` y su causa, y cuánto tardó el `(healthy)` | **b).** El estado solo no distingue el 503 del Gateway del de ms-observaciones: hay que ver el `detail`. Se espera que la causa del WARN diga si fue una conexión rechazada o un nombre que no se resuelve. El tiempo del `(healthy)` da una idea de cuánto dura la ventana |
| Si aparece otra cosa | a) Escribir los textos igual; b) parar antes de cambiar la colección | **b).** Si sale otro estado, otro cuerpo u otro error mientras el servicio arranca, los textos tienen que decir eso y no lo que dice el filtro. Un caso posible y que no es un error: un 201 o un 200, si el pedido llega cuando el servicio ya atiende pero el healthcheck, que corre cada 10 s, todavía no lo marcó `(healthy)` |
| El 503 con "ms-socios no está disponible" en `POST /api/reservas` | a) Provocarlo en esta corrida; b) dejarlo como no verificado | **b).** Ya está probado en el stack con ms-socios detenido: `proceso-a/02-manual/01-socios-detenido-503.yml` compara el estado y el `codigo`, y el log de B muestra el `detail` (documento 09 de B, sección 11). El JSON entero nadie lo comparó: el de A se armó leyendo el código (documento 09 de A, sección 11). Provocarlo acá pide un pedido que no está en la colección B. Queda en la sección 13 como no verificado |

**Los textos**

Se escriben en el paso 3, después de la corrida. Lo que dice esta tabla sobre el 503 del Gateway es lo que se espera ver según el código, y se confirma, o se corrige, con lo que muestre la sección 13.

| Tema | Alternativas | Elegida y por qué |
|---|---|---|
| El modelo | a) Textos nuevos; b) el MR !102 de A en la colección D (`c9eefa3`) | **b).** Las dos colecciones dicen lo mismo con las mismas palabras: en el mapa `pistas`, la clave `500` pasa a `503`, y en los Docs, el 500 "con su cuerpo por defecto" pasa a 503 `SERVICIO_NO_DISPONIBLE` del Gateway |
| La pista de los 5 `POST /api/reservas` (1.1, 2.1, 3.1, 4.1 y 5.1) | a) La corta: "503 del Gateway"; b) la que distingue por el `detail` | **b),** como A en `23-socio-pleno-libre/02-reservar.yml`. Crear una reserva llama a ms-equipamiento (`equipamiento.obtenerEquipo`) y a ms-socios (`socios.consultarElegibilidad`) en `ReservaService`, y cada uno puede dar 503. Con "El servicio de destino no está disponible", es el Gateway: ms-observaciones todavía no terminó de arrancar. Si el `detail` nombra a ms-socios o a ms-equipamiento, es ese servicio el que no responde |
| La pista de los 6 `GET /api/reservas/{id}` (1.2, 2.2, 3.2, 4.2, 5.4 y 6.2) | a) La larga; b) la corta | **b),** como A en sus GET. `ReservaService.consultar` solo lee la base y no llama a ningún servicio, así que su único 503 posible es el del Gateway |
| El `detail` en los Docs | a) Solo "503 `SERVICIO_NO_DISPONIBLE` del Gateway", como A; b) sumar el `detail` | **b).** Los Docs de la colección B describían el cuerpo del 500 para reconocerlo en Bruno (`timestamp`, `path`…). Ahora lo que identifica al 503 del Gateway es el `detail` "El servicio de destino no está disponible" |
| `05-socios-disponible.yml` | a) La pista larga; b) 503 del Gateway, sin distinguir | **b).** `GET /api/socios/ping` va del Gateway directo a ms-socios, sin pasar por ms-observaciones: el único 503 posible es el del Gateway. Cambian solo los Docs (línea 51): el test no tiene un mapa `pistas` y ya muestra el estado que llegó |
| Cómo se cortan las pistas largas | a) En una línea, como la colección D; b) con `"…" + "…"`, como el resto de la colección B | **b).** Cada colección se mantiene igual en todos sus archivos |
| Qué más dicen los Docs | — | **Lo mismo que antes:** esperar el `(healthy)` y reenviar, sin volver a correr el bloque (otro reloj nuevo correría el reloj otra vez) |

**Lo que no se hace**

| Tema | Por qué |
|---|---|
| ¿Decisión nueva? | **No.** No cambia ningún nombre del Anexo A ni de `docs/contratos/`, ni ninguna regla. Cambian textos de una colección que es mía |
| ¿Se cambia la fecha de la corrida de la colección B en el README? | **No.** Esta tarea es una prueba dirigida del 503 durante el arranque, no una corrida completa. La fila suma el documento 22 diciendo eso, y la fecha sigue en "10/11/2026 (D), en verde" |
| ¿Se suma la corrida a la fila del 503 del Gateway en `docs/errores.md`? | **No me corresponde:** la fila es de C (MR !99). Va como aviso en la sección 17 |
| ¿Se corrigen los documentos de las demás? | **No** (CLAUDE.md, regla 3). La línea 402 del documento 13 de A ya está avisada en el documento 21 |
