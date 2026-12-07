# 22 · Colección del proceso B: el 503 del Gateway mientras un servicio arranca
Autora: Valentina Bolaño (D) · MR: !106 · Revisora: Milagros Cerutti (B), como en el [documento 10](10-proceso-b-e2e.md), que creó la colección · Estado: escrito, con la prueba dirigida en el stack y la pista nueva vista en Bruno, el 21/11/2026 (sección 13). Cambia la colección del proceso B y documentación: no cambia código ni tests, y no se corrió ninguna suite · Rama: `test/d-proceso-b-503` · Base: `develop` en `e6f3182` (con los MR !104 y !105) · Decisiones: no hay una decisión nueva (sección 4); la próxima libre es la 0031 · Continúa: el [documento 21](21-readme-entrega.md) (su pendiente "La colección del proceso B con el 503") y las secciones 17 de los documentos [10](10-proceso-b-e2e.md) y [11](11-proceso-c.md)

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

**Lo que mostró la prueba (21/11/2026, sección 13).** El 503 con el servicio arrancando se vio en tres envíos (1.1, 1.2 y 5.5), los tres con la conexión rechazada como causa. En 5.4 el Gateway respondió, en cambio, el 500 por defecto: falló con `NoRouteToHostException` hacia `172.18.0.6`, la IP que tenía ms-observaciones antes del reinicio, cuando el contenedor nuevo ya tenía la `172.18.0.5`. `FallaDestinoGlobalFilter` no reconoce esa excepción. Es un hallazgo del Gateway: va con su evidencia en la sección 13 y como aviso a C en la sección 17. La colección lo explica solo en 5.4, donde se vio.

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

**Después de la corrida (sección 13)**

| Tema | Alternativas | Elegida y por qué |
|---|---|---|
| Las causas que se esperaban (fila "ms-socios arrancando") | — | **Se vio la conexión rechazada** (`AnnotatedConnectException`, que es una `ConnectException`) en los tres 503. `UnknownHostException` no apareció en ningún envío. Apareció una causa que no estaba en la lista, `NoRouteToHostException`, y con ella el Gateway responde 500 |
| El 500 de 5.4 | a) Parar la tarea hasta que C lo arregle; b) seguir, registrar el hallazgo y avisar a C | **b).** El código es de C (reglas del equipo, regla 3). El 503 con el servicio arrancando, que es lo que describe la colección, quedó confirmado. El 500 es otro caso: el pedido llegó cuando ms-observaciones ya había arrancado |
| Dónde va una pista para el 500 | a) En todos los pedidos que van después de un reinicio; b) solo en 5.4, más una subviñeta en `opencollection.yml` | **b).** Se vio solo en 5.4. El contenedor volvió con otra IP en el único reinicio de ms-observaciones con ms-socios detenido: en la colección eso pasa solo en el criterio 5, entre los pasos 2 y 6, y 5.4 es el único pedido de ese tramo que va después de un reinicio. Ponerla en todos diría que puede pasar en cualquier reinicio, y eso no se vio |
| Qué dice la pista del 500 | a) La causa supuesta: que el Gateway sigue usando la IP vieja; b) lo que se vio | **b).** "500 sin `codigo`, después de unos 15 s: el Gateway no llegó a ms-observaciones (`NoRouteToHost`). Se vio con el contenedor vuelto con otra IP (ms-socios detenido). Esperar unos minutos y reenviar, sin volver a correr el bloque". Que el Gateway guarde la IP vieja es una hipótesis (sección 13): no va en la pista ni en el README |

**Lo que no se hace**

| Tema | Por qué |
|---|---|
| ¿Decisión nueva? | **No.** No cambia ningún nombre del Anexo A ni de `docs/contratos/`, ni ninguna regla. Cambian textos de una colección que es mía |
| ¿Se cambia la fecha de la corrida de la colección B en el README? | **No.** Esta tarea es una prueba dirigida del 503 durante el arranque, no una corrida completa. La fila suma el documento 22 diciendo eso, y la fecha sigue en "10/11/2026 (D), en verde" |
| ¿Cambia el título "Estado al 20/11/2026" del README? | **No.** Cambian dos filas, con evidencia nueva y su fecha adentro. Cambiar la fecha del título diría que se revisaron todas las filas al 21/11/2026, con el mismo criterio con que el documento 21 no cambió la fecha del encabezado de `proceso-c.md` |
| ¿Se suma la corrida a la fila del 503 del Gateway en `docs/errores.md`? | **No me corresponde:** la fila es de C (MR !99). Va como aviso en la sección 17 |
| ¿Se corrigen los documentos de las demás? | **No** (reglas del equipo, regla 3). La línea 402 del documento 13 de A ya está avisada en el documento 21 |

## 5. Estructura de archivos

| Archivo | Nuevo o modificado | Responsabilidad |
|---|---|---|
| `docs/integrantes/d/22-proceso-b-503.md` | Nuevo | Este documento |
| `docs/pruebas/proceso-b/01-hito-3a/`: `01-condicional-a-confirmada/01-crear-condicional.yml`, `02-clima-desfavorable-mas-de-24h/01-crear-confirmada.yml`, `03-cancelacion-clima-menos-de-24h/01-crear-confirmada.yml`, `04-open-meteo-caido/01-crear-confirmada.yml` y `05-reacomodo-vencido/01-crear-confirmada.yml` (1.1, 2.1, 3.1, 4.1 y 5.1) | Modificados | Los `POST /api/reservas`: la pista del 503 que distingue por el `detail`, en lugar de la del 500, y la frase de los Docs |
| `docs/pruebas/proceso-b/01-hito-3a/`: `01-condicional-a-confirmada/02-confirmada.yml`, `02-clima-desfavorable-mas-de-24h/02-advertida.yml`, `03-cancelacion-clima-menos-de-24h/02-cancelada-por-clima.yml`, `04-open-meteo-caido/02-estado-no-confirmado.yml` y `06-v7-cierre-automatico/02-finalizada-cierre-automatico.yml` (1.2, 2.2, 3.2, 4.2 y 6.2) | Modificados | Los `GET /api/reservas/{id}`: la pista corta del 503 y la frase de los Docs |
| `docs/pruebas/proceso-b/01-hito-3a/05-reacomodo-vencido/04-cancelada-equipo-no-disponible.yml` (5.4) | Modificado | La pista corta del 503 y la del 500 (`NoRouteToHost`); en los Docs, la frase del 503 y una subviñeta para el 500 |
| `docs/pruebas/proceso-b/01-hito-3a/05-reacomodo-vencido/05-socios-disponible.yml` (5.5) | Modificado | Solo los Docs (línea 51). El test no tiene mapa `pistas` |
| `docs/pruebas/proceso-b/opencollection.yml` | Modificado | La viñeta del pedido antes del `(healthy)` (línea 152) y una subviñeta que remite a 5.4 |
| `docs/integrantes/d/10-proceso-b-e2e.md` | Modificado | Una línea "Resuelto en…" en la sección 17 (línea 507), debajo de las dos que ya tenía la viñeta del 500 |
| `docs/integrantes/d/11-proceso-c.md` | Modificado | Una línea "Resuelto en…" al final de la sección 17 (línea 303), por la línea 156 |
| `docs/integrantes/d/21-readme-entrega.md` | Modificado | Una línea "Resuelto en…" en la sección 17 (línea 321), debajo del pendiente de la colección |
| `README.md` | Modificado | La fila de infraestructura (línea 13), la fila de la colección del proceso B (línea 345) y el documento 22 en la lista (línea 754) |

Commits:

| # | Commit | Mensaje | Qué lleva |
|---|---|---|---|
| 1 | `b7a3ecb` | `docs(coleccion-b): documento 22, secciones 1 a 4` | Este documento, secciones 1 a 4 |
| 2 | `ffdb1e3` | `docs(coleccion-b): prueba dirigida del 503 en el stack y hallazgo del 500 en 5.4 en el documento 22` | La sección 13, y lo que mostró la prueba en las secciones 1 y 4 |
| 3 | `e43a7da` | `docs(coleccion-b): el Gateway responde 503 mientras ms-observaciones o ms-socios arrancan, y el 500 visto en 5.4` | Los 13 archivos de la colección |
| 4 | `474c56f` | `docs(coleccion-b): documento 22 completo, lineas Resuelto en los documentos 10, 11 y 21, y README` | Este documento (secciones 4, 5 a 12, 13 y 14 a 17), las tres líneas "Resuelto en…" y el README |
| 5 | — | `docs(coleccion-b): numero del MR en el documento 22 y en el README` | El número del MR en el encabezado de este documento y en la columna MR de la fila de la colección del proceso B |

## 6. Explicación de los cambios

**Cómo funciona una pista.** Cada test de estado arma un mapa `pistas`, con el estado como clave y el texto como valor, y llama a `expect(res.getStatus(), pistas[res.getStatus()])`. Si el estado no es el esperado y tiene una clave en el mapa, Bruno muestra ese texto junto al error; si no tiene clave, muestra solo el error. Por eso, con la clave 500, el 503 de la corrida salió sin pista: "201 Created: expected 503 to equal 201" (sección 13). Cambiar la clave a 503 es lo que hace aparecer la pista.

**Las pistas** (11 archivos):

| Pedidos | Antes | Ahora |
|---|---|---|
| Los 5 `POST /api/reservas` | `500`: "500 del Gateway: ms-observaciones todavía no terminó de arrancar. Esperar el (healthy) y reenviar, sin volver a correr el bloque" | `503`: "503: si el detail es 'El servicio de destino no está disponible', es el Gateway: ms-observaciones todavía no terminó de arrancar después de un reinicio; esperar el (healthy) y reenviar, sin volver a correr el bloque. Si el detail nombra a ms-socios o a ms-equipamiento, es ese servicio el que no responde: esperar que esté (healthy) y reenviar" |
| Los 6 `GET /api/reservas/{id}` | La misma de los POST | `503`: "503 del Gateway: ms-observaciones todavía no terminó de arrancar después de un reinicio. Esperar el (healthy) y reenviar, sin volver a correr el bloque" |
| 5.4, además | — | `500`: "500 sin codigo, después de unos 15 s: el Gateway no llegó a ms-observaciones (NoRouteToHost). Se vio con el contenedor vuelto con otra IP (ms-socios detenido). Esperar unos minutos y reenviar, sin volver a correr el bloque (documento 22 de D)" |

Los textos del 503 son los de A en la colección D (`c9eefa3`), cortados con `"…" + "…"` como el resto de la colección B.

**Los Docs** (13 archivos). En cada uno cambia solo la frase del error; lo demás del párrafo queda igual:

| | Qué responde el Gateway antes del `(healthy)` |
|---|---|
| Antes | "responde 500 con su cuerpo por defecto (`timestamp`, `path`, `status`, `error`, `requestId`, sin `codigo`)" (o la versión corta, "(sin `codigo`)") |
| Ahora | "responde 503 `SERVICIO_NO_DISPONIBLE` con el `detail` "El servicio de destino no está disponible"" |

Además:
- **5.4** suma una subviñeta: "Si tarda unos 15 s y responde 500 sin `codigo` (`timestamp`, `path`, `status`, `error`, `requestId`), el Gateway no llegó a ms-observaciones (`NoRouteToHost`). Se vio el 21/11/2026 con el contenedor vuelto con otra IP (ms-socios detenido). Esperar unos minutos y reenviar, sin volver a correr el bloque (documento 22 de D)";
- **`opencollection.yml`** suma una subviñeta debajo de la del 503: "En el criterio 5, después del reinicio con ms-socios detenido, puede salir además un 500 sin `codigo` después de unos 15 s: ver 5.4";
- **`05-socios-disponible.yml`:** "el Gateway contesta un error (500 con su cuerpo por defecto, …)" pasa a "el Gateway contesta 503 `SERVICIO_NO_DISPONIBLE` con el `detail` …".

**Las líneas "Resuelto en…".** Todas empiezan con "Resuelto en el documento 22 (`test/d-proceso-b-503`)", y no reescriben nada del documento:

| Documento | Dónde | Qué resuelve |
|---|---|---|
| 10 | Sección 17, línea 507 | La colección que seguía pendiente en las dos líneas anteriores. Vale también para la tabla de la sección 11 (línea 276). Nombra el 500 de 5.4 |
| 11 | Sección 17, línea 303 | El 500 del Gateway con ms-observaciones caído de la sección 8 (línea 156), con los documentos 21 y 22. Dice que la línea 190 es otro 500 y no cambia |
| 21 | Sección 17, línea 321 | El pendiente de la colección, y "Lo que no se verificó" de su sección 13 (línea 283). Dice que lo que la sección 6 explica del servicio detenido (línea 149) sigue leído del código, porque `UnknownHostException` no apareció |

**El README:**

| Dónde | Qué cambia |
|---|---|
| Fila de infraestructura (línea 13) | Al lado de la corrida de C: "y con el servicio arrancando el 21/11/2026 (D); en un reinicio en que el contenedor volvió con otra IP, el Gateway respondió 500 durante unos minutos (documento 22)". El estado sigue en **Integrada**, con el criterio del documento 21: el estado de lo principal, y adentro de la fila lo que no llega |
| Fila de la colección del proceso B (línea 345) | La columna "Documento" suma el 22. La columna "Corrida" mantiene "10/11/2026 (D), en verde" y suma la prueba dirigida del 21/11/2026, "no una corrida completa", con el 503 en 1.1, 1.2 y 5.5 y el 500 de 5.4 avisado a C |
| Lista de documentos de D (línea 754) | El documento 22 |

## 7. Flujo de ejecución

No cambia ningún flujo. Estos son los dos caminos que vio la prueba con un pedido a ms-observaciones por el Gateway:

```mermaid
sequenceDiagram
    participant B as Bruno
    participant G as Gateway
    participant F as FallaDestinoGlobalFilter
    participant O as ms-observaciones
    B->>G: pedido con JWT, después de un reinicio
    G->>G: el filtro de seguridad valida el JWT
    G->>F: ruta reservas
    alt el contenedor está arrancando (1.1 y 1.2)
        F->>O: conecta al puerto 8083
        O--xF: conexión rechazada (ConnectException)
        F->>F: WARN 503 al conectar con el servicio de destino
        F-->>B: 503 SERVICIO_NO_DISPONIBLE con ProblemDetail
    else el contenedor volvió con otra IP (5.4)
        F->>F: NoRouteToHostException hacia la IP anterior, a los 15 s
        F->>G: no es una falla que reconozca: deja pasar el error
        G-->>B: 500 por defecto del Gateway, sin codigo
    end
```

1. **La seguridad va primero:** sin un token válido, el Gateway responde 401 antes de elegir la ruta.
2. **La ruta:** `/api/reservas/**` va a ms-observaciones. En 5.5 es `/api/socios/**`, que va a ms-socios, y el camino es el del primer caso.
3. **El servicio arrancando:** el contenedor ya tiene su IP, pero nadie atiende el puerto. La conexión se rechaza enseguida (474 ms y 2,31 s en la corrida), y el filtro responde el 503.
4. **El contenedor con otra IP:** el Gateway intentó la IP que tenía ms-observaciones antes del reinicio, y la conexión falló a los 15 s con `NoRouteToHostException`. El filtro no la reconoce, y el error llega al manejador por defecto del Gateway. Por qué intentó la IP anterior no está comprobado (sección 13).

## 8. Interacciones

No cambia ninguna llamada. La pista de los `POST /api/reservas` nombra a ms-socios y a ms-equipamiento porque crear una reserva los llama (`ReservaService`: `equipamiento.obtenerEquipo`, línea 220, y `socios.consultarElegibilidad`, línea 269). `GET /api/reservas/{id}` no llama a ningún servicio (`ReservaService.consultar` solo lee la base).

## 9. Persistencia

No aplica: no cambia ninguna entidad, consulta ni transacción. Un pedido que recibe el 503 o el 500 del Gateway no llega a ms-observaciones, y no cambia nada en la base.

## 10. Validaciones y reglas

No cambia ninguna regla. Lo que ahora dice la colección cuando un servicio no responde:

| Caso | Qué dice la colección | De dónde sale |
|---|---|---|
| ms-observaciones arrancando | 503 del Gateway: esperar el `(healthy)` y reenviar | `FallaDestinoGlobalFilter` (C, MR !99); visto el 21/11/2026 |
| ms-socios o ms-equipamiento sin responder al crear una reserva | 503 de ms-observaciones, con el servicio en el `detail` | Dominio §8, Anexo A.4, decisión 0006; el `detail` sale del código (sección 13, "Lo que no se verificó") |
| ms-socios arrancando, `GET /api/socios/ping` | 503 del Gateway | `FallaDestinoGlobalFilter`; visto el 21/11/2026 |
| ms-observaciones vuelto con otra IP (5.4) | 500 sin `codigo`: esperar unos minutos y reenviar | Visto el 21/11/2026; aviso a C (sección 17) |

## 11. Manejo de errores

Las tres respuestas que puede ver quien corre la colección cuando un servicio no responde:

| Respuesta | Quién la arma | `detail` | Qué hacer |
|---|---|---|---|
| 503 `SERVICIO_NO_DISPONIBLE`, `application/problem+json` | El Gateway (`FallaDestinoGlobalFilter.responder`) | "El servicio de destino no está disponible" | Esperar el `(healthy)` y reenviar |
| 503 `SERVICIO_NO_DISPONIBLE`, ProblemDetail | ms-observaciones (`Problemas.desde`, con el mensaje de `SociosClientImpl` o `EquipamientoClientImpl`) | "ms-socios no está disponible" o "ms-equipamiento no está disponible" | Esperar que ese servicio esté `(healthy)` y reenviar |
| 500, `application/json`, con `timestamp`, `path`, `status`, `error` y `requestId` | El manejador por defecto del Gateway (`AbstractErrorWebExceptionHandler`) | — (no es ProblemDetail) | En 5.4: esperar unos minutos y reenviar |

El cuerpo literal de cada una está en la sección 13. El `detail` del Gateway no dice qué servicio falló ni por qué: la causa queda en el WARN, junto con la IP y el puerto, y no se muestra al cliente.

## 12. Seguridad

No cambia. En la corrida, todos los pedidos llevaban un token válido de la colección: el 503 y el 500 salieron después de validar el JWT (sección 7, paso 1). Las IP internas aparecen solo en el log del Gateway, no en las respuestas.

## 13. Pruebas

**No se corrió ninguna suite:** la tarea no cambia código ni tests. La prueba es la corrida dirigida del 21/11/2026, en el stack con el perfil `demo` y las imágenes recompiladas (`--build`). La hice yo, por el Gateway, con Bruno. Los cuerpos se copian tal cual. Las líneas del log se copian de la salida de `docker compose logs api-gateway`, sin el prefijo `api-gateway-1 |`, con la línea de la excepción que sigue a cada una; **se omite el stack trace** que viene después.

### Los cuatro envíos

| Caso | Pedido | Momento | Estado | Tiempo | Tamaño | Causa en el log del Gateway (resumen; la línea completa, más abajo) |
|---|---|---|---|---|---|---|
| a) | 1.1 · `POST /api/reservas` | ms-observaciones arrancando, después del bloque `fuera-de-alcance` | **503**, `application/problem+json` | 2,31 s | 233 B | `AnnotatedConnectException`, conexión rechazada, `ms-observaciones/172.18.0.6:8083` |
| a), opcional | 1.2 · `GET /api/reservas/1` | ms-observaciones arrancando, después del bloque `base` con el reloj de 1.1 | **503** | 474 ms | 235 B | `AnnotatedConnectException`, conexión rechazada, `ms-observaciones/172.18.0.6:8083` |
| Hallazgo | 5.4 · `GET /api/reservas/2` | ms-observaciones ya arrancado, después del bloque `turno-empezado`, con ms-socios detenido | **500**, `application/json` | 14,89 s | 142 B | `AnnotatedNoRouteToHostException`, `ms-observaciones/172.18.0.6:8083` |
| b) | 5.5 · `GET /api/socios/ping` | ms-socios arrancando (`stop` y `start`) | **503** | 387 ms | 236 B | `AnnotatedConnectException`, conexión rechazada, `ms-socios/172.18.0.6:8081` |

En 1.2 y 5.5 no se anotó el `Content-Type`.

### a) 1.1, ms-observaciones arrancando

Respuesta:

```
HTTP 503 Service Unavailable, Content-Type: application/problem+json
{"type":"https://club-astronomico.local/errores/servicio-no-disponible",
"title":"Servicio no disponible","status":503,
"detail":"El servicio de destino no está disponible",
"instance":"/api/reservas","codigo":"SERVICIO_NO_DISPONIBLE"}
```

Log del Gateway:

```
2026-11-21T19:23:52.003Z  WARN 1 --- [api-gateway] [or-http-epoll-3] [6b01efc7973c073600bcc1a80c05e730-d5ad8e907d4bbe71] a.e.u.f.c.g.c.FallaDestinoGlobalFilter   : 503 al conectar con el servicio de destino para POST /api/reservas
io.netty.channel.AbstractChannel$AnnotatedConnectException: finishConnect(..) failed with error(-111): Connection refused: ms-observaciones/172.18.0.6:8083
```

- **El test, antes del cambio:** "201 Created: expected 503 to equal 201", sin pista, porque el mapa `pistas` tiene la clave 500.
- **El `(healthy)`:** no se midió.
- **El reenvío, después del `(healthy)`:** 201, reserva 1, CONDICIONAL, 7 de 7 tests.

El cuerpo es el que arma `FallaDestinoGlobalFilter.responder`, campo por campo, con `instance` igual a la ruta del pedido. Es el mismo que vio C con ms-observaciones detenido (documento 21, sección 13).

### a), opcional) 1.2, ms-observaciones arrancando

Respuesta: 503, el mismo cuerpo que 1.1 con `"instance":"/api/reservas/1"`.

```
2026-11-21T19:29:40.016Z  WARN 1 --- [api-gateway] [or-http-epoll-1] [6b01f1237a9d72ee7e89b30549097070-4772291ffb017936] a.e.u.f.c.g.c.FallaDestinoGlobalFilter   : 503 al conectar con el servicio de destino para GET /api/reservas/1
io.netty.channel.AbstractChannel$AnnotatedConnectException: finishConnect(..) failed with error(-111): Connection refused: ms-observaciones/172.18.0.6:8083
```

- **El `(healthy)`: a los 137 s como mucho.** El bucle se corrió un rato después del envío, y cuenta desde `$inicio`. El bloque se corrió dos veces, y `$inicio` se tomó antes de la segunda.
- **El reenvío:** 200, CONFIRMADA, 7 de 7 tests. Después, 1.3: 200, CANCELADA con motivo SOCIO.

### El criterio 5 hasta 5.4

`00-preparacion`, 5.1 (201), detener ms-socios con `SOCIOS_DETENIDO=si`, `02-instructor-rompe` y 5.3 (REACOMODO_PENDIENTE): todo como se esperaba.

### El hallazgo: 5.4, un 500 del Gateway

Respuesta, el 500 por defecto del Gateway, sin ProblemDetail:

```
HTTP 500 Internal Server Error, Content-Type: application/json
{"timestamp":"2026-11-21T19:40:50.619+00:00","path":"/api/reservas/2",
"status":500,"error":"Internal Server Error","requestId":"deab620c-150"}
```

Log del Gateway:

```
2026-11-21T19:40:50.657Z ERROR 1 --- [api-gateway] [or-http-epoll-3] [6b01f3b33badcbc6d613f11bca2a8c91-d613f11bca2a8c91] a.w.r.e.AbstractErrorWebExceptionHandler : [deab620c-150]  500 Server Error for HTTP GET "/api/reservas/2"
io.netty.channel.AbstractChannel$AnnotatedNoRouteToHostException: null: ms-observaciones/172.18.0.6:8083
Caused by: java.net.NoRouteToHostException
```

**Lo que se vio (hechos):**

| Hora (UTC) | Qué |
|---|---|
| 19:39:53.759 | ms-observaciones: "Starting" |
| 19:40:11.5 | ms-observaciones: "Tomcat started on port 8083" y "Started ObservacionesApplication" |
| ≈ 19:40:36 | El pedido llega al Gateway (19:40:50.619 menos 14,89 s). El servicio ya había arrancado |
| 19:40:50.619 | El Gateway responde el 500, después de 14,89 s |
| Después del 500 | ms-observaciones tiene la IP `172.18.0.5`. El Gateway había intentado la `172.18.0.6`, la que tenía antes del reinicio |
| Antes de 19:49 | El reenvío da 200 (1,25 s, 660 B), sin hacer nada más |

- **Cuánto duró el 500 no se midió:** seguía a las 19:40:50 y ya no estaba antes de las 19:49, unos 9 minutos después del "Starting".
- **No se anotó si el bucle ya había dicho `(healthy)`** cuando salió el pedido.
- **En a), ms-observaciones volvió con la misma IP** (`172.18.0.6`) y dio 503. En 5.4, con ms-socios detenido, volvió con otra.

**Por qué el 500 y no el 503 (comprobado en el código):**
- `FallaDestinoGlobalFilter.esFallaDeDestino` recorre la cadena de causas y busca cinco clases: `WebClientRequestException`, `ConnectException`, `UnknownHostException`, `SocketTimeoutException` y `TimeoutException`;
- `java.net.NoRouteToHostException extends java.net.SocketException`, y `java.net.ConnectException extends java.net.SocketException`. Son hermanas: una `NoRouteToHostException` no es una `ConnectException`. Lo muestra `javap` sobre las clases del JDK;
- las de Netty siguen esa jerarquía: `AbstractChannel$AnnotatedNoRouteToHostException extends NoRouteToHostException`, y `AbstractChannel$AnnotatedConnectException extends ConnectException`. Lo muestra `javap` sobre `netty-transport-4.1.135.Final.jar`, la versión que está en el `.m2`;
- por eso, en los tres 503 el filtro reconoció la causa (`AnnotatedConnectException` es una `ConnectException`). En 5.4 no la reconoció, y el error siguió hasta el manejador por defecto del Gateway (`AbstractErrorWebExceptionHandler`), que respondió el 500 con `timestamp` y `requestId`;
- el Gateway no configura el resolver, el pool de conexiones ni los timeouts de Reactor Netty (nada de eso en `api-gateway/src/main` ni en su `pom.xml`): usa los valores por defecto.

**Lo que no está comprobado (hipótesis, para C):** que el Gateway siga usando durante unos minutos la IP que resolvió antes para `ms-observaciones`. Coincide con lo que se vio (intentó la IP vieja, y unos minutos después funcionó solo), pero no lo busqué en el código de Reactor Netty ni lo probé aparte. Tampoco se sabe por qué el contenedor cambió de IP: se vio con ms-socios detenido, pero no comprobé cómo asigna Docker las direcciones.

### b) 5.5, ms-socios arrancando

**Un primer intento no cuenta como prueba:** el bucle del `(healthy)` se corrió antes del envío, así que el pedido salió con ms-socios ya `(healthy)` o casi, y dio 200. Se repitió el `stop` y el `start`.

Segundo intento: 503, 387 ms, 236 B. **El cuerpo no se copió:** cuando se fue a copiar, Bruno ya mostraba el reenvío. Los 236 B coinciden con el cuerpo de 1.1 y `"instance":"/api/socios/ping"`: con ese `instance` son 236 bytes en UTF-8, y con el de 1.1, 233. También se contaron 1.2 (235) y el 500 de 5.4 (142), y coinciden con lo que mostró Bruno. El WARN es el del filtro:

```
2026-11-21T19:58:03.772Z  WARN 1 --- [api-gateway] [or-http-epoll-6] [6b01f7cba6382605aaf4bb29cb97a197-e5e0a96e02ffc17d] a.e.u.f.c.g.c.FallaDestinoGlobalFilter   : 503 al conectar con el servicio de destino para GET /api/socios/ping
io.netty.channel.AbstractChannel$AnnotatedConnectException: finishConnect(..) failed with error(-111): Connection refused: ms-socios/172.18.0.6:8081
```

- **El test, antes del cambio:** "ms-socios no responde (503): docker compose ... start ms-socios, esperar su (healthy) y reenviar: expected 503 to equal 200". Este test no tiene mapa `pistas`, y no cambia.
- **El `(healthy)`: a los 39 s,** contados desde `$inicio`, tomado antes del `start`. Es una medición: el bucle se corrió enseguida después del envío, con un margen de 2 s (lo que duerme el bucle entre consultas).
- **El reenvío:** 200, 1,52 s, `{"servicio":"ms-socios","usuario":"2222..."}`.
- **La IP de ms-socios:** `172.18.0.6` antes y después de este `stop` y `start`.
- **Después, `06-instructor-repara`:** 200, el Refractor vuelve a OPERATIVO.

### Resultado

| Caso | ¿Lo que se esperaba? |
|---|---|
| ms-observaciones arrancando (1.1 y 1.2) | **Sí:** 503 `SERVICIO_NO_DISPONIBLE` del Gateway, con el ProblemDetail completo y el WARN del filtro con su `traceId` |
| ms-socios arrancando (5.5) | **Sí,** con el cuerpo inferido por su tamaño, y el WARN del filtro con su `traceId` |
| ms-observaciones vuelto con otra IP (5.4) | **No:** 500 por defecto del Gateway, después de unos 15 s, durante unos minutos. Es el hallazgo para C (sección 17) |

### Verificado así, después de cambiar la colección (pasos 3 y 4)

| Qué | Cómo | Resultado |
|---|---|---|
| Que no quede ningún 500 viejo | Búsqueda de "500" en todos los `.yml` de `docs/pruebas/proceso-b/` | Solo quedan la pista del 500 de 5.4, su subviñeta en los Docs de 5.4 y la de `opencollection.yml` |
| Que cada pista vieja se cambie una vez | Un script que reemplaza el texto exacto de dos líneas y se detiene si no lo encuentra exactamente una vez en cada archivo | Una vez en cada uno de los 11 archivos. Lo mismo para los 13 textos de los Docs, con todo comprobado antes de escribir el primero |
| El fin de línea | `git ls-files --eol`: la copia de trabajo está en CRLF (`text=auto`) y el índice en LF. Los scripts conservan el del archivo | El diff muestra solo las líneas de contenido |
| Que los tests compilen | Un script de Node saca el bloque `tests` de los 12 pedidos y lo compila con `new Function`, que revisa la sintaxis sin ejecutarlo | Los 12 compilan |
| La sangría de los Docs | El mismo script revisa que ninguna línea del bloque `docs` quede con menos sangría que el bloque | Bien en los 13. El único aviso, en `opencollection.yml`, era la clave `type: text/markdown`, que cierra el bloque y ya estaba antes |
| Que el GET por id no llame a otros servicios | `ReservaController.consultar` y `ReservaService.consultar` | Solo lee la base: su único 503 posible es el del Gateway |
| Las líneas que citan los "Resuelto en…" | Cada número de línea contra los títulos de las secciones | Coinciden: documento 10, línea 276 en la sección 11; documento 11, línea 156 en la sección 8; documento 21, líneas 149 y 283 en las secciones 6 y 13 |
| Los enlaces nuevos del README y de las líneas "Resuelto en…" | Que exista cada ruta | Existen |

No hay un parser de YAML en la máquina. En la verificación en Bruno (abajo) se abrieron los Docs de 1.1 y se corrieron 1.1 y `03-limpieza`: los otros archivos cambiados no se abrieron uno por uno.

### Cómo repetirlo y ver las pistas nuevas en Bruno

Desde la raíz del repo, en PowerShell, con el demo levantado y la colección de esta rama abierta en Bruno (si ya estaba abierta, cerrarla y volver a abrirla, para que lea los archivos nuevos). **El orden importa: el pedido se envía apenas vuelve el prompt, y recién después se corre el bucle del `(healthy)`.** Si el bucle va antes, el envío sale tarde y da la respuesta normal.

1. **Preparación:** `00-preparacion` (01 a 04). Abrir los Docs de 1.1, de 5.4 y de la colección, y ver que se muestran con el texto nuevo.
2. **a) 1.1 con ms-observaciones arrancando:**
   - `$inicio = Get-Date`, y pegar el bloque de PowerShell de los Docs de 1.1;
   - **apenas vuelve el prompt, enviar 1.1**;
   - recién después, el bucle:
     ```powershell
     do { Start-Sleep -Seconds 2; $ps = docker compose -f docker-compose.yml -f docker-compose.demo.yml ps ms-observaciones } until ("$ps" -match '\(healthy\)'); "(healthy) a los {0:N0} s" -f ((Get-Date) - $inicio).TotalSeconds
     ```
   - el WARN del Gateway:
     ```powershell
     [Console]::OutputEncoding = [System.Text.Encoding]::UTF8
     docker compose -f docker-compose.yml -f docker-compose.demo.yml logs --since 3m api-gateway | Select-String "503 al conectar" -Context 0,2
     ```
   - **Lo esperado en Bruno:** 503, y en la pestaña Tests, "201 Created" con la pista larga del 503 antes de "expected 503 to equal 201". Después del `(healthy)`, el reenvío da 201.
   - **Si no se sigue con 1.2:** 1.3 no corre sin 1.2 (lo controla su script). El turno se libera con `03-limpieza`.
3. **a, opcional) 1.2 con ms-observaciones arrancando:** lo mismo con el bloque de 1.2. **Lo esperado:** 503 con la pista corta. Después del `(healthy)` y menos de un minuto, el reenvío da CONFIRMADA. Después, 1.3.
4. **Hasta 5.4:** el criterio 5 normal (5.1, detener ms-socios, `02-instructor-rompe`, 5.3, el bloque de 5.4 y 5.4). **Si 5.4 da el 500 lento,** Bruno muestra la pista nueva del 500. No se puede provocar a propósito: depende de que el contenedor vuelva con otra IP.
5. **b) 5.5 con ms-socios arrancando:**
   - `$inicio = Get-Date; docker compose -f docker-compose.yml -f docker-compose.demo.yml start ms-socios`;
   - **apenas vuelve el prompt, enviar 5.5**;
   - recién después, el bucle de a) con `ms-socios` en lugar de `ms-observaciones`, y el comando del WARN;
   - **Lo esperado:** 503 y el mensaje del test "ms-socios no responde (503): …", que no cambió. Lo nuevo de 5.5 está solo en sus Docs. Después del `(healthy)`, el reenvío da 200; después, `06-instructor-repara`.

### La pista nueva en Bruno, el 21/11/2026

Con la colección cambiada (paso 3), antes del commit del paso 4. Se corrieron los pasos 1 y 2 del guion (1.1) y después `03-limpieza`:

| Qué | Resultado |
|---|---|
| Los Docs de 1.1 | Bruno muestra el texto nuevo: "Si sale antes, el Gateway responde 503 `SERVICIO_NO_DISPONIBLE` con el `detail` …" |
| 1.1, enviado antes del `(healthy)` | 503, 435 ms, 233 B |
| El test "201 Created" de 1.1 | Mostró la pista nueva: "503: si el detail es 'El servicio de destino no está disponible', es el Gateway: ms-observaciones todavía no terminó de arrancar después de un reinicio; esperar el (healthy) y reenviar, sin volver a correr el bloque. Si el detail nombra a ms-socios o a ms-equipamiento, es ese servicio el que no responde: esperar que esté (healthy) y reenviar: expected 503 to equal 201" |
| El reenvío, después del `(healthy)` | 201, reserva 3, CONDICIONAL, 7 de 7 tests |
| Liberar el turno | 1.3 no corre sin 1.2 (lo dice su script), así que se usó `03-limpieza`: 4 de 4 en verde (ms-socios responde, la reserva 3 CONDICIONAL para cancelar, CANCELADA con motivo SOCIO, sin inasistencias) |

Antes del cambio, el mismo envío mostraba "201 Created: expected 503 to equal 201", sin pista (sección 13, caso a). Los 233 B coinciden con el cuerpo del 503 de la corrida del paso 2.

### Lo que no se verificó

- **La pista del 500 de 5.4 en Bruno:** no se vio, porque no se reprodujo el cambio de IP. Tampoco se volvieron a ver en Bruno la pista corta de los GET ni los Docs de los otros archivos.
- **`UnknownHostException`:** no apareció en ningún envío. Las tres veces que dio 503, la causa fue la conexión rechazada.
- **El `detail` "ms-socios no está disponible" en `POST /api/reservas`:** fuera del alcance (sección 4).
- **Por qué el Gateway intentó la IP vieja,** cuánto dura exactamente esa ventana, y si otros reinicios de la colección cambian la IP del contenedor.
- **El cuerpo de 5.5,** que no se copió: se infiere por el tamaño.
- **El `(healthy)` de 1.1,** que no se midió.

## 14. Configuración

No cambia ninguna dependencia, parámetro ni perfil. La colección sigue usando el perfil `demo` y los mismos bloques de reinicio.

## 15. Integración con el resto

- **No cambia ningún contrato:** ni el Anexo A, ni `docs/contratos/`, ni commons. Los textos de la colección citan el `codigo` y el HTTP de A.4 tal cual.
- **Las pistas citan textos del código de tres dueñas:** el `detail` del Gateway (C, `FallaDestinoGlobalFilter`), y los mensajes de `SociosClientImpl` (A) y de `EquipamientoClientImpl` (B). Si cambia uno, hay que cambiar las pistas. Las pistas son mías.
- **Si C hace que el filtro reconozca `NoRouteToHostException`,** ese caso pasaría a dar el 503, y habría que cambiar la pista del 500 de 5.4 y la subviñeta de `opencollection.yml`. También es mío.
- **Las colecciones B y D dicen lo mismo con las mismas palabras** (modelo: el !102 de A), salvo el `detail` en los Docs y el 500 de 5.4, que son de esta colección.
- **Revisora:** B, como en el documento 10.

## 16. Relación con el enunciado

- **Plan 10.3, colecciones E2E:** la colección del proceso B dice lo que de verdad responde el sistema cuando un pedido sale antes de tiempo, con una corrida en el stack que lo respalda.
- **Dominio §8 y plan 10.2, "errores claros":** el 503 del Gateway con ProblemDetail se vio en el stack con el servicio arrancando. El 500 de 5.4 es un caso que todavía no responde así, y queda avisado a su dueña.

**Para el oral:** "¿Por qué la pista del POST es más larga que la del GET?"

> Porque en un `POST /api/reservas` el 503 puede venir de tres lados. Si el `detail` es "El servicio de destino no está disponible", lo respondió el Gateway, porque ms-observaciones todavía no atiende. Si el `detail` nombra a ms-socios o a ms-equipamiento, lo respondió ms-observaciones, porque crear una reserva llama a esos dos servicios y uno no contestó: commons pone el mensaje de la excepción como `detail`. Un `GET /api/reservas/{id}` solo lee la base, así que su único 503 posible es el del Gateway.

**Para el oral:** "Si C arregló el 503, ¿por qué apareció un 500?"

> Porque el filtro de C reconoce cinco excepciones de transporte, y en 5.4 salió otra. Con el servicio arrancando, la conexión se rechaza (`ConnectException`), y eso da el 503: lo vimos tres veces. En 5.4, ms-observaciones ya había arrancado pero con otra IP, y el Gateway intentó la anterior: falló con `NoRouteToHostException`. Esa excepción es hermana de `ConnectException`, no hija, así que el filtro no la ataja y responde el manejador por defecto. El código es de C: lo registré con la evidencia, dejé una pista en 5.4 y se lo avisé.

## 17. Limitaciones y pendientes

**Pendientes**
- **El número del MR (!106):** ya está en el encabezado de este documento y en la columna MR de la fila de la colección del proceso B del README ("!65; el 503 del Gateway en las pistas y en los Docs, en el !106"), en un commit chico después de abrir el MR, como en los documentos 18 a 21.

**Avisos a C, sin pedido de revisión** (van en el texto del MR)
- **Confirmado: `FallaDestinoGlobalFilter` no reconoce `NoRouteToHostException`,** y con ella el Gateway responde el 500 por defecto, sin ProblemDetail. Se vio en 5.4 el 21/11/2026, con su `traceId`, y la jerarquía está comprobada con `javap` (sección 13). `NoRouteToHostException` y `ConnectException` son hijas de `SocketException`. Sumar la primera, o reconocer `SocketException`, lo decide C. Si cambia, aviso para actualizar la pista del 500 de 5.4 y la subviñeta de `opencollection.yml` (sección 15).
  - **Resuelto en el !107 de C (`fix/c-gateway-sin-ruta-al-destino`, `d19addd`):** C eligió reconocer `SocketException`, la clase madre, así que `FallaDestinoGlobalFilter` responde 503 `SERVICIO_NO_DISPONIBLE` con ProblemDetail también con `NoRouteToHostException` y `PortUnreachableException`. Lo prueba `FallaDestinoGlobalFilterTest` (21/11/2026, 21 pruebas, 0 fallos; antes del arreglo fallaban tres casos). No se volvió a ver en el stack: C no pudo reproducir el cambio de IP ([documento 01 de C](../c/01-gateway.md), sección 13). La espera de unos 15 s sigue, porque el Gateway no tiene `connect-timeout` (documento 01 de C, sección 17). La pista de 5.4 y la subviñeta de `opencollection.yml` cambian en `docs/d-resueltos-doc-22`. Vale también para las menciones del 500 de las secciones 1, 4, 7, 10, 11, 13 y 15 (líneas 24, 79-82, 180-189, 208, 218, 236 y 422).
- **Hipótesis, no comprobada: el Gateway sigue intentando la IP anterior de un servicio durante unos minutos después de un reinicio.** Lo que se vio: falló hacia `172.18.0.6` cuando el contenedor ya tenía la `172.18.0.5`, y unos minutos después funcionó sin hacer nada. No lo busqué en Reactor Netty ni lo probé aparte. El Gateway no configura el resolver ni el pool (sección 13).
- **`docs/errores.md`, fila del 503 del Gateway (línea 85):** cita solo `GatewayIntegrationTest.destinoCaidoRespondeProblemDetail503`. Puede sumar su corrida con el servicio detenido (20/11/2026) y esta con el servicio arrancando (21/11/2026). Y "Respuestas del Gateway sin `codigo` conocido" (línea 87) no nombra este 500. `docs/errores.md` no cambia en este MR.

**Limitaciones**
- **La pista del 500 está solo en 5.4.** Si en otro reinicio el contenedor vuelve con otra IP, otro pedido puede dar ese 500 sin pista: Bruno muestra solo "expected 500 to equal …". La subviñeta de `opencollection.yml` remite a 5.4, que lo explica.
  - **Resuelto en parte en el !107 de C (`fix/c-gateway-sin-ruta-al-destino`, `d19addd`):** ese caso ahora es un 503, y los 12 pedidos que van después de un reinicio tienen pista para el 503. Esa pista dice que hay que esperar el `(healthy)`; el caso de 5.4 sale con el servicio ya `(healthy)` y tarda unos 15 s, y eso lo explica solo 5.4.
- **Lo que no se verificó en la corrida** está al final de la sección 13: `UnknownHostException`, el `detail` de ms-socios en un POST, el cuerpo de 5.5 (inferido por el tamaño), el `(healthy)` de 1.1 y por qué el Gateway intentó la IP anterior.
- **El diagrama de la sección 7 no se vio dibujado en GitLab.** No tiene ninguna nota, así que no tiene el problema de las notas con "@".

**Riesgos conocidos**
- **Los textos de las pistas dependen del código de C, A y B** (sección 15).
- **La fila de infraestructura del README nombra el 500 de 5.4.** Si C lo corrige, hay que cambiar esa frase y la de la fila de la colección del proceso B.
  - **Resuelto en el !107 de C:** el riesgo se cumplió. Las dos frases del README (fila de infraestructura y fila de la colección B) se actualizan en `docs/d-resueltos-doc-22`.
