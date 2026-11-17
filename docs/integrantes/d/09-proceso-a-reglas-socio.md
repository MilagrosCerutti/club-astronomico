# 09 · Colección E2E del proceso A: rechazos por el socio (R1, R3 y R2)
Autora: Valentina Bolaño (D) · MR: !52 · Revisora: C (revisión en anillo, plan 6.5) · Estado: probado (dos corridas completas en verde por el Gateway, con el perfil `demo` y Bruno 4.3.0, 08/11/2026) · Rama: `test/d-proceso-a-reglas-socio` · Decisiones: no hay una decisión nueva; usa la 0013 (puntos 2, 4 y 7) · Continúa: documento 07 (colección del proceso A)

## 1. Objetivo funcional

Mostrar, por el Gateway y con usuarios reales de Keycloak, que el club no deja reservar a quien no corresponde, y que en cada caso dice por qué:

- un socio con la cuota atrasada no puede reservar (R1);
- un socio sin la capacitación avanzada no puede usar el telescopio principal (R3);
- un socio que ya usó su cupo de la semana no puede hacer otra reserva en esa semana (R2).

Los tres casos se prometieron a la cátedra (escenario negativo de la pregunta 12 del cuestionario) y forman parte de la defensa: se tienen que poder mostrar en cualquier momento, con los mismos pasos que los cinco resultados del Hito 1 (documento 07).

## 2. Relación con el dominio

- **Proceso A, paso 4 (ms-socios):** el dominio fija el orden R1, R3 y R2, "así cada error indica la primera regla que falla". El plan lo repite en el Anexo C.2.
- **R1:** solo reservan socios activos, con la cuota al día y sin suspensión vigente. Se prueba con `socio.moroso` (PLENO, ACTIVO, cuota no al día, BASICA; plan 2.8).
- **R3:** el telescopio principal (equipo 1) requiere habilitación AVANZADA. Se prueba con `socio.pleno`, que tiene BASICA.
- **R2:** cupo semanal de reservas activas (CONFIRMADA, CONDICIONAL o REACOMODO_PENDIENTE). INICIAL tiene 1 (Anexo A.7). La semana va de lunes a domingo en hora argentina y se toma la que contiene el inicio del turno (decisión 0013, punto 7). Se prueba con `socio.inicial`.
- **Controles anteriores (Anexo C.2 y decisión 0013, punto 2):** R13 → R17 → objeto y sitio → ms-equipamiento (existe, operativo y apto, R5) → ms-socios (R1, R3, R2) → cielo y clima. **El primer control que falla define el error**, así que cada pedido tiene que pasar todos los anteriores al que se quiere probar.
- **R15:** la limpieza cancela la reserva que se crea para llenar el cupo. Solo la puede cancelar su dueño (`socio.inicial`) y, como falta mucho más de 3 h para el turno, no genera inasistencia.
- **Anexo A.4:** los tres responden 422 con ProblemDetail, `codigo` y `regla`.

## 3. Responsabilidad arquitectónica

- **La colección E2E del proceso A es mía** (plan 3, tareas compartidas, y plan 8.4; soy la líder del Hito 1). Esta tarea la amplía sin cambiar lo que ya prueba.
- **Las reglas que se prueban ya están implementadas:**
  - R1, R3 y el conteo de R2 en `ReservaService.controlarSocio`, y la semana en `SemanaCupo` (D);
  - la elegibilidad y el cupo por categoría en ms-socios (A);
  - los equipos en ms-equipamiento (B).

  Esta tarea no cambia código: solo arma los pedidos que los recorren de punta a punta.
- **No me corresponde, y no lo toco:**
  - los datos de prueba (`realm-club.json` y el `data.sql` de ms-socios, de A; el `data.sql` de ms-equipamiento, de B);
  - los fixtures de WireMock (C);
  - el README general, que actualizo en la tarea D.4.

## 4. Decisiones de diseño

| Tema | Alternativas | Elegida y por qué |
|---|---|---|
| Cómo usar otro usuario | a) Instrucciones para cambiar el token de la colección a mano; b) autenticación OAuth2 en cada carpeta, como la colección `socios-publicos` de A | **b).** Cada carpeta pide su propio token, con un `tokenConfig.id` distinto (`moroso`, `inicial`), y Bruno los guarda por separado: no hay que tocar la configuración entre una corrida y otra. Es el patrón que ya usa A, así las colecciones del equipo se manejan igual |
| Dónde van los pedidos | a) Carpetas nuevas al mismo nivel que `01-hito-1`; b) subcarpetas dentro de `01-hito-1` | **b).** La tarea pide los tres pedidos en `01-hito-1`, que es la carpeta de los resultados del proceso A. R3 usa `socio.pleno`, así que va como pedido suelto con la autenticación heredada. R1 y R2 van en subcarpetas con su propia autenticación. **Consecuencia que apareció al probar:** el Runner de Bruno 4.3.0 no entra a las subcarpetas, así que cada una se corre aparte (sección 13) |
| Orden de los pedidos | El de la tarea (R1, R3, R2) o cualquier otro | **R1, R3 y R2**, el orden del proceso A y del C.2, para que la colección se lea igual que el dominio |
| Sesión de Keycloak que reusa el usuario anterior | a) Cerrar la sesión a mano entre carpetas (lo que hace A); b) `prompt=login` y `login_hint` en la `authorizationUrl` | **b), con a) como plan B.** `prompt=login` es un parámetro estándar de OpenID Connect (OIDC Core, 3.1.2.1) que obliga a Keycloak a pedir usuario y contraseña aunque haya una sesión abierta. `login_hint` deja escrito el usuario que corresponde a la carpeta. Va también en la autenticación de la colección (`socio.pleno`), porque si no, al renovar el token Keycloak entraría con el último usuario. Depende de que Bruno 4.3 conserve los parámetros de la URL: se comprueba en la prueba con el stack. Si no los conserva, se sacan y quedan las instrucciones de A. **Resultado de la prueba:** Bruno los conserva. `prompt=login` funciona: Keycloak muestra siempre el formulario, y el plan B no hizo falta. `login_hint` solo se aplica sin sesión abierta. Con una sesión, Keycloak deja fijo el usuario anterior ("Please re-authenticate to continue") y hay que tocar ↻ ("Restart login") para escribir otro. Se deja igual: no molesta, sirve en el primer login y deja escrito en cada `folder.yml` qué usuario va |
| Detectar un token de otro usuario | Confiar en el login | **Un ping al principio de cada subcarpeta** que compara el `sub` con el del usuario esperado, como hace A. Si falla, el problema es el token y no la regla: así un 403 o un 422 equivocado no confunde |
| Turnos | a) Fijos; b) relativos al "ahora" del servidor, con el script de la colección | **b),** como los demás turnos que no son la CONFIRMADA. **Un día distinto para cada pedido:** R1 a +6 días, R3 a +7 y R2 a +9. Hoy hay turnos a +3 (R8), +4 (503) y +20 (CONDICIONAL); la CONFIRMADA fija queda a unos +2 días. Todos duran 1 h y empiezan en punto, así que no se pueden superponer y ninguno choca con R17. Todos cumplen R13: entre 2 h y 30 días, y 1 h en minuto exacto (decisión 0013, punto 4) |
| Equipo y objeto | Cualquiera que pase R5 | **Marte (BRILLANTE)**, que sale de Horizons. Con los fixtures de fecha fija queda CONDICIONAL y no da 422 por el cielo, así la primera reserva de R2 se crea siempre. R1 y R2: el Refractor (2), PLANETARIA y BASICA. R3: el telescopio principal (1), que es AMBAS (sirve para Marte) y pide AVANZADA. No se usa un objeto de catálogo (M42, M8...) porque su elevación la calcula el servicio y podría dar 422 R8 según el día |
| R2: llenar el cupo | a) Crear la primera reserva a mano; b) un pedido de la colección | **b).** Un pedido crea la primera reserva de `socio.inicial` y guarda su id. El siguiente pide el turno contiguo con el mismo equipo: la superposición es semiabierta, así que dos turnos contiguos no chocan en R17, y R2 encuentra 1 reserva activa con cupo 1. La primera queda CONDICIONAL, que R2 cuenta igual que una CONFIRMADA |
| R2: misma semana | a) Suponer que dos turnos contiguos caen en la misma semana; b) controlarlo en el script | **b).** Si la primera empieza el domingo a las 23:00 en hora argentina, la contigua caería el lunes, en otra semana, y R2 no fallaría. El script calcula la semana como `SemanaCupo` (lunes 00:00 en UTC−3, que es `America/Argentina/Cordoba` sin horario de verano). Si el turno de +1 h cae en otra semana, usa el de −1 h. Así el resultado no depende del día en que se corra |
| Cancelar la primera reserva de R2 | a) En `03-limpieza`, con el token heredado; b) una subcarpeta de `03-limpieza` con la autenticación de `socio.inicial` | **b).** R15: solo el socio dueño cancela su reserva, y el token heredado es de `socio.pleno` (daría 403). Usa el mismo `tokenConfig.id` (`inicial`) que la carpeta de R2. Si no hay id guardado, cancela la reserva 0 y acepta el 404, igual que las otras cancelaciones de la colección |
| Equipo 1 en la preparación | Confiar en el `data.sql` | **Un test más en `00-preparacion/03-equipos`:** el equipo 1 es AMBAS, AVANZADA y OPERATIVO. Si alguien lo pusiera en mantenimiento, R3 daría `R5_EQUIPO_NO_OPERATIVO`, y la preparación lo muestra antes |
| Tests de los 422 | Solo el estado | **Estado, `codigo` y `regla`**, como el pedido de R8 que ya existe |
| Documento | a) Un apartado del documento 07; b) uno nuevo | **b).** El 07 es de una tarea cerrada (MR !37 y !49). La colección del proceso B (D.2) pasa a ser el documento 10 |

**Sin decisión nueva.** No cambia ningún contrato, regla ni código. Son decisiones sobre cómo probar, con el mismo criterio que el documento 07.

**Consecuencias.**
- Correr la colección completa pide iniciar sesión con tres usuarios (`socio.pleno`, `socio.moroso` y `socio.inicial`) y seis corridas del Runner, porque no entra a las subcarpetas.
- Si se vuelve a correr sin la limpieza, la primera reserva de R2 sigue activa: el pedido que la crea da 409 `SOLAPAMIENTO` (si es la misma hora) o 422 `R2_CUPO_AGOTADO`. La documentación de la colección lo explica.

## 5. Estructura de archivos

Rutas relativas a `docs/pruebas/proceso-a/`.

| Archivo | Nuevo o modificado | Responsabilidad |
|---|---|---|
| `opencollection.yml` | Modificado | `prompt=login&login_hint=socio.pleno` en la Auth de la colección; turnos de R1 (+6 días), R3 (+7) y R2 (+9 y el contiguo, con el control de la semana); documentación: usuarios y carpetas, cómo cambiar de usuario, orden de las seis corridas, qué pasa si se vuelve a correr sin limpieza |
| `environments/demo.yml` | Modificado | `socioInicialSub`, `socioMorosoSub` y `equipoPrincipal` |
| `00-preparacion/01-ping.yml` | Modificado | El test del `sub` dice qué hacer si el token de la colección es de otro usuario |
| `00-preparacion/03-equipos.yml` | Modificado | Test del equipo 1: OPERATIVO, AMBAS y AVANZADA, con un mensaje por propiedad |
| `01-hito-1/05-r1-socio-moroso/folder.yml` | Nuevo | OAuth2 de la carpeta: `tokenConfig.id: moroso`, `login_hint=socio.moroso` |
| `01-hito-1/05-r1-socio-moroso/01-ping.yml` | Nuevo | El token es de `socio.moroso` |
| `01-hito-1/05-r1-socio-moroso/02-r1-cuota-atrasada.yml` | Nuevo | 422 `R1_SOCIO_NO_HABILITADO` |
| `01-hito-1/06-r3-sin-habilitacion.yml` | Nuevo | 422 `R3_SIN_HABILITACION`, con el token de la colección |
| `01-hito-1/07-r2-socio-inicial/folder.yml` | Nuevo | OAuth2 de la carpeta: `tokenConfig.id: inicial`, `login_hint=socio.inicial` |
| `01-hito-1/07-r2-socio-inicial/01-ping.yml` | Nuevo | El token es de `socio.inicial` |
| `01-hito-1/07-r2-socio-inicial/02-primera-reserva.yml` | Nuevo | 201: la reserva que llena el cupo; guarda `idPrimeraR2` y `primeraR2Creada` |
| `01-hito-1/07-r2-socio-inicial/03-r2-cupo-agotado.yml` | Nuevo | 422 `R2_CUPO_AGOTADO`, solo si la primera se creó en esta corrida |
| `03-limpieza/04-socio-inicial/folder.yml` | Nuevo | La misma OAuth2 que la carpeta de R2 (`id: inicial`) |
| `03-limpieza/04-socio-inicial/01-cancelar-primera-r2.yml` | Nuevo | Cancela la primera reserva de R2, o 404 si no hay nada |
| `docs/integrantes/d/09-proceso-a-reglas-socio.md` | Nuevo | Este documento |

No se tocó código ni tests de ningún servicio, ni el README general (sección 17).

Commits de la rama, en orden: `docs(obs-reserva)` secciones 1 a 4 → `test(obs-reserva)` autenticación por carpeta y R1 → `test(obs-reserva)` R3 y el equipo 1 → `test(obs-reserva)` R2 y su limpieza → `test(obs-reserva)` cambio de usuario con Restart login y orden de las subcarpetas → `docs(obs-reserva)` este documento completo.

## 6. Explicación del código

**Autenticación por carpeta.** Cada `folder.yml` de una subcarpeta tiene el bloque OAuth2 completo de la colección, con dos diferencias: el `tokenConfig.id` y el `login_hint` de la URL. Bruno guarda un token por `id`. Los pedidos declaran `auth: inherit` y toman la autenticación de la carpeta más cercana que la defina: la de la subcarpeta si existe, si no la de la colección. Por eso R3 (`06`), que está suelto en `01-hito-1`, usa el token de `socio.pleno` sin configurar nada.

**El script de la colección** (`before-request`, corre antes de cada pedido) calcula el "ahora" del servidor y los turnos:

- `fijar(nombre, inicio)` guarda `<nombre>Inicio` y `<nombre>Fin` (1 h después) en variables de ejecución. `enPunto(ms)` redondea hacia abajo a la hora en punto: minuto exacto, como pide la decisión 0013, punto 4. `turno(dias, nombre)` combina las dos; es lo que ya usaban la CONDICIONAL, R8 y el 503, que no cambiaron.
- `lunesDe(ms)` devuelve el número de día del lunes de la semana argentina que contiene ese instante. Suma −3 h (Argentina no tiene horario de verano), toma el día de la semana con `getUTCDay()` y resta los días que pasaron desde el lunes. Es la misma cuenta que `SemanaCupo` en Java: dos instantes son de la misma semana de R2 si dan el mismo lunes.
- Los turnos de R2: la primera a +9 días en punto; la segunda, la hora siguiente, salvo que esa caiga en otra semana (cuando la primera empieza el domingo a las 23:00 en hora argentina): entonces la hora anterior.

**El ping de cada subcarpeta.** Es el primer pedido de la carpeta. Compara el `usuario` que devuelve `GET /api/reservas/ping` (el `sub` del token) con el del entorno. El mensaje de la aserción dice qué hacer si falla. Existe porque un token de otro usuario daría un resultado engañoso más adelante: un 201 en lugar de R1, o un 403 al cancelar.

**`primeraR2Creada` e `idPrimeraR2`.** Son dos variables distintas a propósito:
- `primeraR2Creada` dice si **esta** corrida creó la primera reserva. Se escribe siempre: `"si"` con un 201, vacía con cualquier otra respuesta. La mira el primer test de `03-r2-cupo-agotado`: si la primera no se creó, ese 422 no prueba R2.
- `idPrimeraR2` se pisa solo con un 201. Si una corrida anterior no se limpió, conserva ese id, que la limpieza necesita para cancelarla. Por eso no sirve para saber si la primera se creó en esta corrida.

**La limpieza de `socio.inicial`** sigue el patrón de las demás cancelaciones de la colección. Con un id guardado, espera 200 CANCELADA con motivo SOCIO. Sin id, cancela la reserva 0, que no existe, y acepta el 404 `RESERVA_NO_ENCONTRADA`. Si responde 403, el mensaje explica que el token no es de `socio.inicial`.

**Los tests de los 422** verifican estado, `codigo`, `regla` y que la respuesta no tenga `id`: es el ProblemDetail y no una `ReservaDTO`. `ReservaService.crear` guarda recién después de todos los controles, así que un 422 nunca deja una reserva.

## 7. Flujo de ejecución

El recorrido es el mismo para los tres. Lo que cambia es el control que falla.

```mermaid
sequenceDiagram
    autonumber
    participant B as Bruno
    participant K as Keycloak
    participant G as Gateway
    participant O as ms-observaciones (ReservaService)
    participant DB as Base (esquema observaciones)
    participant E as ms-equipamiento
    participant S as ms-socios

    B->>K: Authorization Code + PKCE (prompt=login, login_hint)
    K-->>B: JWT del usuario de la carpeta
    B->>G: POST /api/reservas (Bearer)
    G->>O: valida el JWT y enruta por /api/reservas/**
    O->>O: R13 (ValidadorTurno)
    O->>DB: R17: ¿reserva activa del equipo en la franja?
    O->>DB: objeto y sitio existen
    O->>E: GET /internal/equipos/{id} (token reenviado)
    E-->>O: OPERATIVO, aptitud y habilitación requerida (R5 pasa)
    O->>S: GET /internal/socios/{sub}/elegibilidad?habilitacion=... (token reenviado)
    S-->>O: activo, cuotaAlDia, suspendidoHasta, habilitado, cupoSemanal
    alt socio.moroso
        O-->>B: 422 R1_SOCIO_NO_HABILITADO (cuotaAlDia false)
    else socio.pleno con el equipo 1
        O-->>B: 422 R3_SIN_HABILITACION (habilitado false: BASICA no alcanza para AVANZADA)
    else socio.inicial, segunda reserva
        O->>DB: R2: reservas activas del socio en la semana argentina
        O-->>B: 422 R2_CUPO_AGOTADO (1 activa, cupo 1)
    end
```

- En los tres casos el evaluador (Horizons y Open-Meteo, WireMock en el demo) no se llama: R1, R3 y R2 van antes que el cielo y el clima.
- La primera reserva de `socio.inicial` sigue hasta el final: el evaluador da CIELO_SIN_VERIFICAR (los fixtures son de otra fecha), y la reserva se guarda CONDICIONAL.

## 8. Interacciones

| Con | Qué | Token | Si falla |
|---|---|---|---|
| Keycloak | Un token por usuario (`socio.pleno`, `socio.moroso`, `socio.inicial`), con PKCE contra `club-web` | — | Bruno no manda el pedido: primero intenta pedir el token |
| Gateway | `POST /api/reservas`, `GET /api/reservas/ping`, `GET /api/equipos`, `POST /api/reservas/{id}/cancelacion` | El del usuario de la carpeta | 401 si venció (5 minutos) |
| ms-equipamiento (desde ms-observaciones) | El equipo del pedido | El del usuario, reenviado (`obtenerEquipo`, plan 2.2) | 503 `SERVICIO_NO_DISPONIBLE`; no lo prueba esta tarea |
| ms-socios (desde ms-observaciones) | La elegibilidad del socio para la habilitación del equipo | El del usuario, reenviado. ms-socios acepta a un SOCIO solo con su propio `sub`, que es el caso | 503 (lo prueba `02-manual`, no esta tarea) |
| WireMock | Solo la primera reserva de R2 llega al evaluador | — | — |

## 9. Persistencia

No cambia ninguna entidad ni consulta. Durante la corrida:
- los tres 422 no guardan nada;
- `02-primera-reserva` crea una reserva CONDICIONAL de `socio.inicial`, y `03-limpieza/04-socio-inicial` la cancela. Queda en la base como CANCELADA, que no cuenta para R2 ni para R17. Por eso la colección se puede volver a correr sin `down -v`.

## 10. Validaciones y reglas

Dónde está implementada cada regla que recorre la colección:

| Regla | Dónde | Qué responde |
|---|---|---|
| R13 | `ValidadorTurno.validar` (ms-observaciones, D) | Los turnos de la colección la cumplen siempre |
| R17 | `ReservaConsultasImpl.equipoTieneReservaActiva` → `ReservaRepository.existeSuperpuesta` (superposición semiabierta) | Los turnos están en días distintos; los dos de R2 son contiguos |
| R5 | `ReservaService.controlarEquipo` y `esApto` | El Refractor es PLANETARIA y el principal AMBAS: los dos sirven para Marte |
| R1 | `ReservaService.controlarSocio`: `activo`, `cuotaAlDia` y `suspendidoHasta` de la elegibilidad de ms-socios (A) | 422 `R1_SOCIO_NO_HABILITADO` |
| R3 | `ReservaService.controlarSocio`: `habilitado`, que calcula ms-socios con `TipoHabilitacion.incluye` (AVANZADA incluye BASICA; BASICA solo a sí misma) | 422 `R3_SIN_HABILITACION` |
| R2 | `ReservaService.controlarSocio`: `SemanaCupo.semanaQueContiene` y `ReservaRepository.contarDeSocioEnSemana` (por `inicio`, decisión 0013, punto 7), contra `cupoSemanal` de ms-socios (`CupoProperties`: INICIAL 1) | 422 `R2_CUPO_AGOTADO` |
| R15 | `ReservaService.cancelar`: solo el socio dueño | La limpieza de `socio.inicial` va en su propia carpeta |

## 11. Manejo de errores

Los tres son 422 con el ProblemDetail de A.4 (`type` `…/errores/regla-negocio`, `title` "Regla de negocio violada"). La colección verifica estado, `codigo` y `regla`; el `detail` sale de `ReservaService` y no se verifica.

| Pedido | HTTP | `codigo` | `regla` | `detail` (del código) |
|---|---|---|---|---|
| `socio.moroso` | 422 | `R1_SOCIO_NO_HABILITADO` | R1 | "Para reservar hay que ser socio activo, con la cuota al día y sin suspensión" |
| `socio.pleno` con el equipo 1 | 422 | `R3_SIN_HABILITACION` | R3 | "No tenés la habilitación que pide el equipo" |
| `socio.inicial`, segunda reserva | 422 | `R2_CUPO_AGOTADO` | R2 | "Ya usaste las 1 reservas de tu cupo para esa semana" |

Ejemplo del de R2:

```json
{
  "type": "https://club-astronomico.local/errores/regla-negocio",
  "title": "Regla de negocio violada",
  "status": 422,
  "detail": "Ya usaste las 1 reservas de tu cupo para esa semana",
  "instance": "/api/reservas",
  "codigo": "R2_CUPO_AGOTADO",
  "regla": "R2"
}
```

Errores que la colección anticipa con un mensaje propio:

| Pedido | Respuesta inesperada | Causa probable que dice el test |
|---|---|---|
| Cualquier ping | 200 con otro `sub` | Token de otro usuario: borrarlo en la Auth de esa carpeta y pedirlo de nuevo con ↻ |
| `02-primera-reserva` | 409 o 422 | Quedó una reserva de una corrida anterior |
| `03-r2-cupo-agotado` | Cualquiera, si la primera no se creó | "La primera reserva no se creó, así que este 422 no prueba R2" |
| `04-socio-inicial/01-cancelar-primera-r2` | 403 | El token no es de `socio.inicial` (R15) |
| `00-preparacion/03-equipos` | El equipo 1 no está como se espera | Qué error daría R3 en cada caso |

## 12. Seguridad

- **Tokens reales de Keycloak** para tres socios distintos, por Authorization Code con PKCE contra `club-web` (decisión 0007). Ningún token ni contraseña queda en un archivo: Bruno los guarda en la app, y `club123` solo aparece en la documentación como contraseña de desarrollo (plan 2.8).
- **Rol y propiedad:** los tres socios tienen el rol SOCIO, que pide `POST /api/reservas`. La cancelación de la limpieza la hace el dueño de la reserva (R15); con otro token sería 403.
- **ms-socios valida el token reenviado:** un SOCIO solo puede consultar su propia elegibilidad, y en la colección cada socio consulta la suya.
- **`prompt=login`** evita que Keycloak entre sin preguntar con la sesión de otro usuario. Los pings detectan si igual llega un token equivocado.

## 13. Pruebas

**Cómo correrla** (lo mismo está en la documentación de `opencollection.yml`):

1. `docker compose -f docker-compose.yml -f docker-compose.demo.yml down -v`, compilar (`build-all`) y levantar el demo con el desfase (README, "Las respuestas guardadas tienen fecha fija"). Ese bloque también escribe `docs/pruebas/proceso-a/.env`. Esperar los siete contenedores `(healthy)`.
2. En Bruno, abrir `docs/pruebas/proceso-a/` y elegir el entorno `demo`.
3. Pedir los tokens desde la pestaña Auth: la colección como `socio.pleno`, `05-r1-socio-moroso` como `socio.moroso` y `07-r2-socio-inicial` como `socio.inicial`. Si Keycloak muestra fijo otro usuario, tocar ↻ ("Restart login").
4. Con el Runner, en este orden: `00-preparacion` → `01-hito-1` → `01-hito-1/05-r1-socio-moroso` → `01-hito-1/07-r2-socio-inicial` → `03-limpieza` → `03-limpieza/04-socio-inicial`.

**Resultado (08/11/2026, Bruno 4.3.0, demo con `down -v`, `build-all` y el desfase): dos corridas completas, todo en verde.**

| Corrida del Runner | Resultado (iguales en las dos corridas) |
|---|---|
| `00-preparacion` | 4/4, incluido "equipoPrincipal es AMBAS, AVANZADA y OPERATIVO (para R3)" |
| `01-hito-1` | CONFIRMADA 201 (con el desfase coincidente), CONDICIONAL 201, 422 R8, 409 `SOLAPAMIENTO`, 422 `R3_SIN_HABILITACION` con regla R3 y sin id |
| `05-r1-socio-moroso` | Ping 200 con `socio.moroso`; 422 `R1_SOCIO_NO_HABILITADO`, regla R1, sin id |
| `07-r2-socio-inicial` | Ping 200 con `socio.inicial`; primera reserva 201 de `socio.inicial`; 422 `R2_CUPO_AGOTADO`, regla R2, sin id, y "la primera reserva se creó en esta corrida" en verde |
| `03-limpieza` | CONFIRMADA y CONDICIONAL 200 CANCELADA con motivo SOCIO; R8 404 `RESERVA_NO_ENCONTRADA` |
| `04-socio-inicial` | 200 CANCELADA con motivo SOCIO |

**Lo que se observó sobre el login y Bruno:**

- **`prompt=login` se respeta.** En cada pedido de token apareció el formulario de Keycloak, también con una sesión abierta ("Please re-authenticate to continue"). El plan B (cerrar sesiones en la consola de Keycloak) no hizo falta.
- **`login_hint` solo se aplica sin sesión abierta.** En el primer login (`socio.pleno`) el usuario apareció escrito. En los siguientes, Keycloak dejó fijo el usuario de la sesión, y para cambiarlo hubo que tocar ↻ ("Restart login") y escribirlo.
- **El token de la colección quedó una vez con otro usuario.** En la primera corrida, después de pedir los tres tokens, el ping de `00-preparacion` respondió 200 con el `sub` de `socio.inicial` en lugar del de `socio.pleno`, aunque cada carpeta tiene su propio `tokenConfig.id`. Los tokens de `05` y `07` estaban bien. Se arregló borrando el token en la Auth de la colección y pidiéndolo de nuevo (↻ → `socio.pleno`). En la segunda corrida no pasó. **No se identificó la causa.** El ping lo detectó antes de cualquier reserva, que es para lo que está.
- **El Runner de una carpeta no entra a sus subcarpetas.** `01-hito-1` corrió solo los cinco pedidos sueltos, y `05`, `07` y `03-limpieza/04-socio-inicial` se corrieron aparte. Bruno muestra las subcarpetas arriba de los pedidos en el árbol. La documentación de la colección pasó a listar las seis corridas en orden.
- **Bruno comparte el token entre carpetas con el mismo `tokenConfig.id`.** En la segunda corrida, `04-socio-inicial` no pidió login justo después de `07`.
- **Un login a mitad de la corrida no la corta.** En la segunda corrida, `05` y `07` pidieron login, porque el token había vencido o era de otro usuario. Después de entrar, la corrida siguió y terminó en verde. `01-hito-1` y `03-limpieza` (`socio.pleno`) no lo pidieron.

**Probado fuera de Bruno:** el control de la semana, con Node, en seis casos: domingo 23:00 y 22:00, lunes 00:00, miércoles y sábado en hora argentina, y un domingo de octubre. También el script completo de la colección con un `bru` simulado: los turnos que ya existían no cambiaron, y cada pedido cae en un día distinto.

**Lo que no se probó:**
- **El caso del domingo a las 23:00 de punta a punta.** Depende del día y la hora en que se corre: solo lo cubre la prueba con Node.
- **Volver a correr sin la limpieza,** y los mensajes de 409 o 422 de `02-primera-reserva` y del primer test de `03-r2-cupo-agotado`. Están escritos, pero ninguna corrida pasó por ahí: las dos se limpiaron.
- **R1 con `socio.suspendido` y `socio.inactivo`,** y el 404 de un socio inexistente que se traduce a R1 (A.4). La tarea pide solo `socio.moroso`.
- **R2 contando una CONFIRMADA:** la primera reserva queda CONDICIONAL, porque solo el turno fijo del fixture confirma. Que R2 cuente las CONFIRMADAS lo cubren los tests de `ReservaService`.
- **El `detail` de los 422:** la colección no lo verifica.
- **El perfil `fake` y el 503 de `02-manual`:** esta tarea no los toca.

## 14. Configuración

- **Entorno `demo`:** `socioInicialSub` (`11111111-…`), `socioMorosoSub` (`44444444-…`) y `equipoPrincipal` (`1`), sacados del plan 2.8 y de los `data.sql` de ms-socios y ms-equipamiento.
- **Sin parámetros nuevos de ningún servicio.** El demo se levanta igual que antes: con `DEMO_DESFASERELOJ` calculado para el 18/10/2026 a las 08:30 UTC y el mismo número en `docs/pruebas/proceso-a/.env` (`DESFASE_SEGUNDOS`), que no se sube.
- **Herramienta:** Bruno 4.3.0, colección en YAML (OpenCollection).
- **URL de autorización de cada Auth:** `http://localhost:8180/realms/club/protocol/openid-connect/auth?prompt=login&login_hint=<usuario>`.

## 15. Integración con el resto

- **Usa los datos de prueba de las demás, sin cambiarlos:** los usuarios del realm y el `data.sql` de ms-socios (A), los equipos de ms-equipamiento (B), y el catálogo y los fixtures de WireMock (C).
- **Usa los contratos de A.4 y A.5 tal como están:** `POST /api/reservas`, la cancelación, el ping, `GET /api/equipos` y los códigos de error. No cambia ningún contrato.
- **Comprueba de punta a punta la integración real:** el `SociosClient` de ms-observaciones contra ms-socios (A), con el token del usuario reenviado, para tres socios con datos distintos.
- **El README general queda desactualizado:** la tabla "Qué prueba" y el paso 4 de "Cómo correrla" dicen que todos los pedidos heredan el token de `socio.pleno`. Lo actualizo en la tarea D.4 (sección 17).
- **Modelo para las próximas colecciones:** la colección del proceso B (D.2, documento 10) puede usar la misma autenticación por carpeta, los pings y el orden explícito de las subcarpetas.

## 16. Relación con el enunciado

- **Reglas de negocio validadas de punta a punta:** R1, R3 y R2 por el Gateway, con usuarios reales, y el orden del proceso A (cada error indica la primera regla que falla).
- **Seguridad con Keycloak:** varios usuarios con el mismo rol y datos distintos, y la autorización por propiedad en la limpieza (R15).
- **APIs REST con errores coherentes:** los tres 422 con el ProblemDetail, `codigo` y `regla` de A.4.
- **Pruebas:** completa el escenario negativo que se le presentó a la cátedra (pregunta 12 del cuestionario) para la defensa.

## 17. Limitaciones y pendientes

- **Cambiar de usuario necesita un paso a mano:** con una sesión de Keycloak abierta, `login_hint` no se aplica y hay que tocar ↻ ("Restart login") y escribir el usuario. Está documentado en la colección.
- **El token de la colección quedó una vez con el `sub` de `socio.inicial`,** sin causa identificada (sección 13). Lo detecta el ping de `00-preparacion`, y su mensaje dice cómo arreglarlo.
- **Seis corridas del Runner,** porque no entra a las subcarpetas (Bruno 4.3.0). Si una versión futura de Bruno las recorre, alcanzaría con tres, pero el orden de la documentación sigue sirviendo.
- **Volver a correr sin la limpieza** da 409 o 422 en la primera reserva de R2 (documentado, no probado: sección 13). Si Bruno se cierra antes de la limpieza, los ids se pierden y hay que cancelar a mano o hacer `down -v`.
- **README general desactualizado** hasta la tarea D.4: "Qué prueba" no tiene R1, R3 ni R2, y "Cómo correrla" dice que hay un solo token y tres corridas.
- **Fuera de alcance:** R1 con `socio.suspendido` y `socio.inactivo`, el 404 de un socio inexistente traducido a R1, y R3 con `socio.investigador` (AVANZADA) para mostrar el caso que pasa.
- **Detalle menor del código (D, otra tarea):** el `detail` de R2 dice "Ya usaste las 1 reservas" con cupo 1. No es parte de esta tarea ni de ningún contrato (A.4 fija `codigo` y `regla`, no el texto).
  - **Resuelto en el [documento 18](18-textos-y-seguridad.md)** (`fix/d-textos-y-seguridad`): ahora dice "Tu cupo es de 1 reserva activa por semana y ya está completo en la semana de ese turno", y "N reservas activas" con cupo 2 o más. Las líneas 185 y 194 de este documento muestran el texto de entonces.
- **El documento de la colección del proceso B (D.2) es el 10,** porque este ocupa el 09 (lo avisó D en el grupo).
