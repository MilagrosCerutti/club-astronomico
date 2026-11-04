# Contrato de ms-socios

Proveedora: A (ms-socios) · Consumidoras: B (cierre y reasignación, en ms-observaciones) y D (proceso A y cancelación tardía, en ms-observaciones).

Copia del **Anexo A.3** del plan v2 (endpoints internos de ms-socios), con los detalles que A.3 no fija. Tiene que coincidir con A.3: cualquier cambio de este documento es un cambio de contrato, va por MR con **B y D como revisoras obligatorias** y actualiza también el Anexo A del plan (plan 6.4). Lo que no está en A.3 está marcado como **adición**, con la decisión que lo respalda.

Los tests de proveedor (ms-socios) y de cliente (ms-observaciones) usan los ejemplos de este documento por su nombre (sección "Cómo se verifica").

---

## Formato común

- Fechas: `Instant` en ISO-8601, UTC, con `Z` (plan 2.1). Enums como texto, con los valores de A.2.
- `{sub}` es el `sub` del JWT del socio, que es su id en ms-socios (plan 2.1).
- Los usuarios de los ejemplos son los de la sección 2.8 del plan:

| Usuario | `sub` | Datos en ms-socios |
|---|---|---|
| `socio.inicial` | `11111111-1111-1111-1111-111111111111` | INICIAL, cuota al día, BASICA |
| `socio.pleno` | `22222222-2222-2222-2222-222222222222` | PLENO, cuota al día, BASICA |
| `socio.investigador` | `33333333-3333-3333-3333-333333333333` | INVESTIGADOR, cuota al día, AVANZADA |
| `socio.moroso` | `44444444-4444-4444-4444-444444444444` | PLENO, cuota no al día, BASICA |
| `socio.suspendido` | `55555555-5555-5555-5555-555555555555` | PLENO, cuota al día, BASICA, suspensión desde `now()` hasta `now() + 30 días` |
| `socio.inactivo` | `aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa` | PLENO, INACTIVO, BASICA |
| `instructor` | `66666666-6666-6666-6666-666666666666` | No es socio |

- Los errores son ProblemDetail (A.4, decisión 0002), con `type` bajo `https://club-astronomico.local/errores/`.

**Adición: qué partes del ProblemDetail son contrato.** `status`, `type`, `title`, `codigo`, `instance` y el `campo` de cada elemento de `errores`. `detail` y `mensaje` son texto para personas: pueden cambiar y los tests no los comparan. Ninguna consumidora distingue casos por el texto (decisión 0002). `instance` es la ruta del pedido, sin la query.

**Adición: el 400 (aclaración respecto de A.4).** A.4 dice que el 400 lleva `errores: [{campo, mensaje}]`. En este contrato, todo 400 tiene `codigo` `VALIDACION` y siempre lleva `errores` (club-commons 1.1.1, decisión 0022): un elemento por cada campo o parámetro que no pasa la validación o que no tiene el tipo esperado, o la lista vacía (`[]`) cuando el pedido no se puede leer (JSON mal formado, o un enum o una fecha con formato inválido en el cuerpo), porque no hay un campo que nombrar.

**Adición: orden de los controles.** Los dos endpoints controlan en este orden, que es el natural de Spring, y el primero que falla define la respuesta:

1. **401** `NO_AUTENTICADO`: sin token o con un token inválido (lo corta el filtro de seguridad).
2. **400** `VALIDACION`: un parámetro o el cuerpo no son válidos. Un 400 no revela nada sobre qué socios existen.
3. **403** `PROHIBIDO`: el rol no alcanza o, en la elegibilidad, un SOCIO pide un `sub` que no es el suyo. Se resuelve con `@PreAuthorize`, **sin consultar la base**.
4. **404** `SOCIO_NO_ENCONTRADO`: el socio no existe.

El 403 por propiedad sale antes que el 404 para que alguien con rol SOCIO no pueda averiguar qué `sub` existen: recibe el mismo 403 si el `sub` ajeno existe y si no.

---

## `GET /internal/socios/{sub}/elegibilidad?habilitacion=X`

**Quién lo llama:**
- **D**, en el proceso A (crear y modificar una reserva, controles R1, R3 y R2), con el token del socio que reserva (plan 2.2).
- **B**, en la reasignación (C.4), con la `habilitacionRequerida` de cada equipo candidato, con el token de servicio.

**Token y roles (A.3):** token de usuaria o de servicio. Autoriza SERVICIO, INSTRUCTOR o COMISION, o SOCIO si `{sub}` es el suyo (si no, 403).

**Parámetros:**
- `{sub}`: obligatorio, en la ruta.
- `habilitacion`: opcional, `BASICA` o `AVANZADA` (A.2). Un valor distinto es 400 `VALIDACION`.

**Respuesta 200 (`ElegibilidadDTO`, A.3):**

| Campo | Cómo se calcula |
|---|---|
| `socioId` | El `{sub}` del socio |
| `activo` | `true` si el estado del socio es `ACTIVO` (A.2). Un socio `INACTIVO` responde 200 con `activo: false`: el 404 es solo para un socio que no existe |
| `cuotaAlDia` | El dato del socio |
| `suspendidoHasta` | La fecha de fin más lejana entre las suspensiones vigentes (`desde ≤ ahora < hasta`, con el `Clock`), o `null` si no hay ninguna (decisión 0012, punto 5) |
| `habilitado` | Sin `habilitacion`: `true` (A.3). Con `habilitacion`: `true` si el socio la tiene; AVANZADA incluye a BASICA (A.2), así que un socio con AVANZADA está habilitado para BASICA |
| `categoria` | `INICIAL`, `PLENO` o `INVESTIGADOR` (A.2) |
| `cupoSemanal` | `socios.cupo.inicial`, `.pleno` o `.investigador` según la categoría: 1, 2 o 4 (A.7) |

ms-observaciones deduce R1 (`activo && cuotaAlDia && suspendidoHasta == null`), R3 (`habilitado`) y el cupo de R2 (A.3).

**Errores, en orden:** 401 sin token · 400 `habilitacion` inválida · 403 rol que no es SERVICIO, INSTRUCTOR, COMISION ni SOCIO · 403 SOCIO que pide un `sub` ajeno, exista o no · 404 socio inexistente.

### Ejemplos

**`elegibilidad-pleno`**: `GET /internal/socios/22222222-2222-2222-2222-222222222222/elegibilidad`, con el token de `socio.pleno`. Es el ejemplo de A.3.

```json
{
  "socioId": "22222222-2222-2222-2222-222222222222",
  "activo": true,
  "cuotaAlDia": true,
  "suspendidoHasta": null,
  "habilitado": true,
  "categoria": "PLENO",
  "cupoSemanal": 2
}
```

**`elegibilidad-pleno-avanzada`**: el mismo socio con `?habilitacion=AVANZADA`. Tiene BASICA, así que no está habilitado.

```json
{
  "socioId": "22222222-2222-2222-2222-222222222222",
  "activo": true,
  "cuotaAlDia": true,
  "suspendidoHasta": null,
  "habilitado": false,
  "categoria": "PLENO",
  "cupoSemanal": 2
}
```

**`elegibilidad-investigador-avanzada`**: `GET /internal/socios/33333333-3333-3333-3333-333333333333/elegibilidad?habilitacion=AVANZADA`, con el token de servicio.

```json
{
  "socioId": "33333333-3333-3333-3333-333333333333",
  "activo": true,
  "cuotaAlDia": true,
  "suspendidoHasta": null,
  "habilitado": true,
  "categoria": "INVESTIGADOR",
  "cupoSemanal": 4
}
```

**`elegibilidad-inicial-basica`**: `GET /internal/socios/11111111-1111-1111-1111-111111111111/elegibilidad?habilitacion=BASICA`, con el token de servicio.

```json
{
  "socioId": "11111111-1111-1111-1111-111111111111",
  "activo": true,
  "cuotaAlDia": true,
  "suspendidoHasta": null,
  "habilitado": true,
  "categoria": "INICIAL",
  "cupoSemanal": 1
}
```

**`elegibilidad-moroso`**: `GET /internal/socios/44444444-4444-4444-4444-444444444444/elegibilidad`, con el token de servicio.

```json
{
  "socioId": "44444444-4444-4444-4444-444444444444",
  "activo": true,
  "cuotaAlDia": false,
  "suspendidoHasta": null,
  "habilitado": true,
  "categoria": "PLENO",
  "cupoSemanal": 2
}
```

**`elegibilidad-suspendido`**: `GET /internal/socios/55555555-5555-5555-5555-555555555555/elegibilidad`, con el token de servicio. En la sección 2.8, la suspensión va de `now()` a `now() + 30 días` al cargar los datos; el ejemplo usa una hora fija: suspensión cargada con `desde` `2026-11-01T12:00:00Z` y `hasta` `2026-12-01T12:00:00Z`, y reloj `2026-11-01T12:00:00Z`.

```json
{
  "socioId": "55555555-5555-5555-5555-555555555555",
  "activo": true,
  "cuotaAlDia": true,
  "suspendidoHasta": "2026-12-01T12:00:00Z",
  "habilitado": true,
  "categoria": "PLENO",
  "cupoSemanal": 2
}
```

**`elegibilidad-inactivo`**: `GET /internal/socios/aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa/elegibilidad`, con el token de servicio. 200, no 404.

```json
{
  "socioId": "aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa",
  "activo": false,
  "cuotaAlDia": true,
  "suspendidoHasta": null,
  "habilitado": true,
  "categoria": "PLENO",
  "cupoSemanal": 2
}
```

### Ejemplos de error

**`error-sin-token`**: cualquiera de los dos endpoints, sin token. 401, con `WWW-Authenticate: Bearer`.

```json
{
  "type": "https://club-astronomico.local/errores/no-autenticado",
  "title": "No autenticado",
  "status": 401,
  "detail": "Se requiere un token válido para acceder a este recurso",
  "instance": "/internal/socios/22222222-2222-2222-2222-222222222222/elegibilidad",
  "codigo": "NO_AUTENTICADO"
}
```

**`error-elegibilidad-habilitacion-invalida`**: `GET /internal/socios/22222222-2222-2222-2222-222222222222/elegibilidad?habilitacion=EXPERTA`, con cualquier token, también uno de solo VISITANTE: el 400 se controla antes que el rol. El valor no se puede convertir a `TipoHabilitacion`: es un parámetro de tipo incorrecto, y `errores` lo nombra.

```json
{
  "type": "https://club-astronomico.local/errores/validacion",
  "title": "Datos de entrada inválidos",
  "status": 400,
  "detail": "Hay datos inválidos en el pedido",
  "instance": "/internal/socios/22222222-2222-2222-2222-222222222222/elegibilidad",
  "codigo": "VALIDACION",
  "errores": [
    { "campo": "habilitacion", "mensaje": "No tiene el tipo esperado" }
  ]
}
```

**`error-elegibilidad-rol-visitante`**: `GET /internal/socios/22222222-2222-2222-2222-222222222222/elegibilidad`, con un token de solo VISITANTE.

```json
{
  "type": "https://club-astronomico.local/errores/prohibido",
  "title": "Acceso prohibido",
  "status": 403,
  "detail": "No tiene permiso para realizar esta operación",
  "instance": "/internal/socios/22222222-2222-2222-2222-222222222222/elegibilidad",
  "codigo": "PROHIBIDO"
}
```

**`error-elegibilidad-socio-ajeno`**: `GET /internal/socios/11111111-1111-1111-1111-111111111111/elegibilidad`, con el token de `socio.pleno`.

```json
{
  "type": "https://club-astronomico.local/errores/prohibido",
  "title": "Acceso prohibido",
  "status": 403,
  "detail": "No tiene permiso para realizar esta operación",
  "instance": "/internal/socios/11111111-1111-1111-1111-111111111111/elegibilidad",
  "codigo": "PROHIBIDO"
}
```

**`error-elegibilidad-socio-ajeno-inexistente`**: `GET /internal/socios/66666666-6666-6666-6666-666666666666/elegibilidad`, con el token de `socio.pleno`. Ese `sub` no es de un socio, pero la respuesta es 403, no 404: no revela si existe.

```json
{
  "type": "https://club-astronomico.local/errores/prohibido",
  "title": "Acceso prohibido",
  "status": 403,
  "detail": "No tiene permiso para realizar esta operación",
  "instance": "/internal/socios/66666666-6666-6666-6666-666666666666/elegibilidad",
  "codigo": "PROHIBIDO"
}
```

**`error-elegibilidad-no-socio`**: `GET /internal/socios/66666666-6666-6666-6666-666666666666/elegibilidad`, con el token de servicio.

```json
{
  "type": "https://club-astronomico.local/errores/no-encontrado",
  "title": "Recurso no encontrado",
  "status": 404,
  "detail": "No existe el socio 66666666-6666-6666-6666-666666666666",
  "instance": "/internal/socios/66666666-6666-6666-6666-666666666666/elegibilidad",
  "codigo": "SOCIO_NO_ENCONTRADO"
}
```

---

## `POST /internal/socios/{sub}/inasistencias`

**Quién lo llama:**
- **B**, en el cierre de una sesión del proceso C, cuando el instructor indica que el socio no asistió: `motivo` `NO_ASISTIO`.
- **D**, en la cancelación tardía (R15, menos de 3 h antes del turno): `motivo` `CANCELACION_TARDIA`.

En los dos casos, `fecha` es el inicio del turno (R4, C.3). El cierre automático no registra inasistencias.

**Token y roles (A.3):** token de servicio, rol SERVICIO.

**Cuerpo (A.3):**

```json
{ "reservaId": 42, "fecha": "2026-11-15T02:00:00Z", "motivo": "NO_ASISTIO" }
```

**Adición: validaciones del cuerpo.**
- `reservaId`: obligatorio y positivo.
- `fecha`: obligatoria, un `Instant`; sin límite de rango.
- `motivo`: obligatorio, `NO_ASISTIO` o `CANCELACION_TARDIA` (A.2).

Un socio `INACTIVO` recibe inasistencias igual que uno activo (201 o 200).

**Cómo se aplica R4:** la ventana de 90 días, las inasistencias desordenadas, el inicio y el fin de la suspensión, las inasistencias que ya generaron una suspensión, la vigencia y los motivos que cuentan están en la **decisión 0012**, con los puntos 1 y 2 modificados y el punto 4 completado por la **decisión 0016**. Este contrato no los repite: los ejemplos de abajo los muestran.

**Respuesta (A.3):** 201 si la inasistencia es nueva, 200 si esa `reservaId` ya estaba registrada.

| Campo | Cómo se calcula |
|---|---|
| `inasistenciasEnVentana` | En un 201: las inasistencias no consumidas dentro de la ventana, incluida la nueva (decisión 0012, puntos 1, 2 y 4, con los cambios de la 0016). Al llegar a 3 o más se crea la suspensión y se muestra el número contado: 3, o más si la ventana tenía más (`inasistencia-mas-del-limite`). En un 200: el número guardado con la inasistencia cuando se registró (ver idempotencia) |
| `suspendido` | `true` si el socio tiene alguna suspensión vigente en el momento de responder (decisión 0012, punto 5) |
| `suspendidoHasta` | La fecha de fin más lejana entre las suspensiones vigentes, o `null` (decisión 0012, punto 5) |

**Adición: la respuesta es informativa.** `SociosClient.registrarInasistencia` devuelve `void` (A.6): las consumidoras no dependen del cuerpo de la respuesta, solo de que sea 2xx.

**Adición: idempotencia.** La clave es `reservaId` (A.3):
- la `Inasistencia` guarda el `inasistenciasEnVentana` con el que entró;
- si la `reservaId` ya está registrada, responde **200** con ese número guardado, y con `suspendido` y `suspendidoHasta` calculados en el momento; no crea nada y no vuelve a evaluar R4;
- si llega la misma `reservaId` con otro `{sub}` o con otros datos en el cuerpo, se ignora el cuerpo y se responde igual 200, con el número y la vigencia del socio de la inasistencia **guardada**. Es un error de la que llama, que este contrato no corrige;
- si el `{sub}` de la ruta no existe, responde **404**, respetando el orden de los controles: el socio se busca antes que la `reservaId`.

**Errores, en orden:** 401 sin token · 400 cuerpo inválido · 403 sin rol SERVICIO · 404 socio inexistente.

### Ejemplos

En todos, el pedido es para `socio.pleno` (`/internal/socios/22222222-2222-2222-2222-222222222222/inasistencias`), con el token de servicio y `motivo` `NO_ASISTIO`, salvo que se indique otra cosa. "Previas" son las inasistencias ya registradas, todas sin consumir salvo que se indique otra cosa.

**`inasistencia-pedido`**: el cuerpo de A.3.

```json
{ "reservaId": 42, "fecha": "2026-11-15T02:00:00Z", "motivo": "NO_ASISTIO" }
```

**`inasistencia-primera`**: sin previas; llega `inasistencia-pedido`; reloj `2026-11-15T05:00:00Z`. 201:

```json
{ "inasistenciasEnVentana": 1, "suspendido": false, "suspendidoHasta": null }
```

**`inasistencia-repetida`**: después de `inasistencia-primera`, llega otra vez la reserva 42. 200, sin crear nada; el 1 es el número guardado:

```json
{ "inasistenciasEnVentana": 1, "suspendido": false, "suspendidoHasta": null }
```

**`inasistencia-misma-reserva-otro-socio`**: después de `inasistencia-primera`, llega la reserva 42 para `socio.inicial` (`/internal/socios/11111111-1111-1111-1111-111111111111/inasistencias`). 200, con el número y la vigencia de `socio.pleno`, el socio de la inasistencia guardada; no crea nada:

```json
{ "inasistenciasEnVentana": 1, "suspendido": false, "suspendidoHasta": null }
```

**`inasistencia-tercera`**: previas: reserva 40 (`2026-10-01T02:00:00Z`) y reserva 41 (`2026-10-20T02:00:00Z`); llega `inasistencia-pedido`; reloj `2026-11-15T05:00:00Z`. Se crea la suspensión de `2026-11-15T02:00:00Z` (el menor entre la fecha y el reloj) a `2026-12-15T02:00:00Z`, y las tres quedan consumidas. 201, igual que el ejemplo de A.3:

```json
{ "inasistenciasEnVentana": 3, "suspendido": true, "suspendidoHasta": "2026-12-15T02:00:00Z" }
```

**`inasistencia-tercera-repetida`**: después de `inasistencia-tercera`, llega otra vez la reserva 42; reloj `2026-11-15T05:05:00Z`. 200: el 3 es el número guardado, y la vigencia se calcula en el momento:

```json
{ "inasistenciasEnVentana": 3, "suspendido": true, "suspendidoHasta": "2026-12-15T02:00:00Z" }
```

**`inasistencia-tercera-cancelacion-tardia`**: previas: reservas 40 (`2026-10-01T02:00:00Z`) y 41 (`2026-10-20T02:00:00Z`); llega la reserva 42 con `"motivo": "CANCELACION_TARDIA"` y `"fecha": "2026-11-15T02:00:00Z"`; reloj `2026-11-15T00:00:00Z`, 2 h antes del turno. La suspensión va de `2026-11-15T00:00:00Z` (el reloj, que es menor que la fecha) a `2026-12-15T02:00:00Z`: está vigente desde que se crea. 201:

```json
{ "inasistenciasEnVentana": 3, "suspendido": true, "suspendidoHasta": "2026-12-15T02:00:00Z" }
```

**`inasistencia-tercera-desordenada`**: previas: reserva 40 (`2026-10-20T02:00:00Z`, `NO_ASISTIO`) y reserva 44 (`2026-11-15T06:00:00Z`, `CANCELACION_TARDIA`, registrada a las `2026-11-15T04:30:00Z`, cuando contó 2 y no suspendió). A las `2026-11-15T05:00:00Z` el instructor cierra la reserva 42, de un turno anterior, sin asistencia: llega `inasistencia-pedido`. La reserva 44 tiene fecha posterior a la nueva y cuenta igual (`fecha ≥ 2026-11-15T02:00:00Z − 90 días`). Se crea la suspensión de `2026-11-15T02:00:00Z` a `2026-12-15T02:00:00Z`. 201:

```json
{ "inasistenciasEnVentana": 3, "suspendido": true, "suspendidoHasta": "2026-12-15T02:00:00Z" }
```

**`inasistencia-cuarta`**: después de `inasistencia-tercera` (reservas 40, 41 y 42 consumidas; suspensión de `2026-11-15T02:00:00Z` a `2026-12-15T02:00:00Z`), llega la reserva 43 con `"fecha": "2026-11-22T02:00:00Z"`; reloj `2026-11-22T05:00:00Z`. Las tres anteriores ya generaron la suspensión: solo cuenta la nueva (decisión 0012, punto 4). 201:

```json
{ "inasistenciasEnVentana": 1, "suspendido": true, "suspendidoHasta": "2026-12-15T02:00:00Z" }
```

**`inasistencia-ventana-dia-90`**: previas: reserva 40 (`2026-08-17T02:00:00Z`, exactamente `2026-11-15T02:00:00Z − 90 × 24 h`) y reserva 41 (`2026-10-20T02:00:00Z`); llega `inasistencia-pedido`; reloj `2026-11-15T05:00:00Z`. La de hace 90 días cuenta. 201:

```json
{ "inasistenciasEnVentana": 3, "suspendido": true, "suspendidoHasta": "2026-12-15T02:00:00Z" }
```

**`inasistencia-ventana-dia-91`**: igual, pero la reserva 40 es del `2026-08-16T02:00:00Z` (91 días antes). No cuenta. 201:

```json
{ "inasistenciasEnVentana": 2, "suspendido": false, "suspendidoHasta": null }
```

**`inasistencia-mas-del-limite`**: para `socio.investigador` (`/internal/socios/33333333-3333-3333-3333-333333333333/inasistencias`), que tiene cupo 4 y reservó tres turnos seguidos. Previas: reserva 50 (`2026-08-17T02:00:00Z`, exactamente 90 días antes de la nueva); reserva 51 (`2026-11-15T03:00:00Z`, `CANCELACION_TARDIA`, registrada a las `2026-11-15T00:30:00Z`, cuando contó 1, porque su ventana empieza en `2026-08-17T03:00:00Z` y no llega a la 50); y reserva 52 (`2026-11-15T04:00:00Z`, `CANCELACION_TARDIA`, registrada a las `2026-11-15T01:30:00Z`, cuando contó 2). A las `2026-11-15T05:00:00Z` el instructor cierra sin asistencia la reserva 53, con `"fecha": "2026-11-15T02:00:00Z"`. Su ventana empieza en `2026-08-17T02:00:00Z` e incluye a las tres previas: cuenta 4. Se crea la suspensión de `2026-11-15T02:00:00Z` a `2026-12-15T02:00:00Z`, las cuatro quedan consumidas y la respuesta muestra el número real (decisión 0016, punto 2). 201:

```json
{ "inasistenciasEnVentana": 4, "suspendido": true, "suspendidoHasta": "2026-12-15T02:00:00Z" }
```

**`inasistencia-registro-tardio`**: previas: reserva 60 (`2026-11-09T02:00:00Z`) y reserva 61 (`2026-11-10T02:00:00Z`), que contaron 1 y 2. Con el reloj en `2026-11-12T12:00:00Z` llega, con un registro muy tardío, la reserva 62 con `"fecha": "2026-08-01T02:00:00Z"`, 100 días antes que la 60. Su ventana va de `2026-05-03T02:00:00Z` a `2026-10-30T02:00:00Z` (90 días antes y 90 días después, decisión 0016, punto 1): no incluye a las reservas 60 y 61, que siguen sin consumir. ms-observaciones no genera este caso, porque el cierre es como máximo 24 h después del fin del turno, pero el contrato no limita `fecha`. 201:

```json
{ "inasistenciasEnVentana": 1, "suspendido": false, "suspendidoHasta": null }
```

### Ejemplos de error

El 401 es `error-sin-token`, con `instance` `/internal/socios/{sub}/inasistencias`.

**`error-inasistencia-cuerpo-invalido`**: cuerpo `{ "reservaId": 42, "fecha": "2026-11-15T02:00:00Z" }`, sin `motivo`. Falla la validación de un campo, así que lleva `errores`:

```json
{
  "type": "https://club-astronomico.local/errores/validacion",
  "title": "Datos de entrada inválidos",
  "status": 400,
  "detail": "Hay datos inválidos en el pedido",
  "instance": "/internal/socios/22222222-2222-2222-2222-222222222222/inasistencias",
  "codigo": "VALIDACION",
  "errores": [
    { "campo": "motivo", "mensaje": "El motivo es obligatorio" }
  ]
}
```

**`error-inasistencia-reserva-invalida`**: cuerpo `{ "reservaId": 0, "fecha": "2026-11-15T02:00:00Z", "motivo": "NO_ASISTIO" }`. `reservaId` tiene que ser positivo:

```json
{
  "type": "https://club-astronomico.local/errores/validacion",
  "title": "Datos de entrada inválidos",
  "status": 400,
  "detail": "Hay datos inválidos en el pedido",
  "instance": "/internal/socios/22222222-2222-2222-2222-222222222222/inasistencias",
  "codigo": "VALIDACION",
  "errores": [
    { "campo": "reservaId", "mensaje": "El id de la reserva tiene que ser positivo" }
  ]
}
```

**`error-inasistencia-motivo-desconocido`**: cuerpo `{ "reservaId": 42, "fecha": "2026-11-15T02:00:00Z", "motivo": "OTRO" }`. El cuerpo no se puede leer (enum inválido), así que `errores` va vacío:

```json
{
  "type": "https://club-astronomico.local/errores/validacion",
  "title": "Datos de entrada inválidos",
  "status": 400,
  "detail": "El cuerpo del pedido no se puede leer",
  "instance": "/internal/socios/22222222-2222-2222-2222-222222222222/inasistencias",
  "codigo": "VALIDACION",
  "errores": []
}
```

**`error-inasistencia-sin-servicio`**: `inasistencia-pedido` con el token de `socio.pleno` (SOCIO, no SERVICIO), aunque el `{sub}` sea el suyo:

```json
{
  "type": "https://club-astronomico.local/errores/prohibido",
  "title": "Acceso prohibido",
  "status": 403,
  "detail": "No tiene permiso para realizar esta operación",
  "instance": "/internal/socios/22222222-2222-2222-2222-222222222222/inasistencias",
  "codigo": "PROHIBIDO"
}
```

**`error-inasistencia-no-socio`**: `inasistencia-pedido` para `/internal/socios/66666666-6666-6666-6666-666666666666/inasistencias`, con el token de servicio:

```json
{
  "type": "https://club-astronomico.local/errores/no-encontrado",
  "title": "Recurso no encontrado",
  "status": 404,
  "detail": "No existe el socio 66666666-6666-6666-6666-666666666666",
  "instance": "/internal/socios/66666666-6666-6666-6666-666666666666/inasistencias",
  "codigo": "SOCIO_NO_ENCONTRADO"
}
```

**Adición: qué hace cada consumidora ante un 404 (decisiones 0013, 0014, 0015 y 0018).** En los dos endpoints, el `SociosClient` real lanza `SocioNoEncontradoException` (`codigo` `SOCIO_NO_ENCONTRADO`), en un solo intento y sin traducir. Lo traduce, o no, quien lo llama:

| Consumidora | Endpoint | Resultado en ms-observaciones | Decisión |
|---|---|---|---|
| D, al crear o modificar una reserva | elegibilidad | 422 `R1_SOCIO_NO_HABILITADO` (A.4) | 0013, punto 5 |
| D, al cancelar con cancelación tardía | inasistencias | 404 `SOCIO_NO_ENCONTRADO`; la reserva no se cancela | 0014, punto 5 |
| B, al cerrar una sesión con `asistio: false` | inasistencias | 404 `SOCIO_NO_ENCONTRADO`; no se guarda nada | 0015, punto 7 |
| B, en la reasignación | elegibilidad | La reserva queda en REACOMODO_PENDIENTE, como ante cualquier falla de consulta | 0018, punto 4 |

La traducción a 422 vale solo al reservar y al modificar (decisiones 0014, punto 5, y 0015, punto 7).

---

## Qué NO hace ms-socios

- **No cuenta reservas para R2.** Solo informa `cupoSemanal`; las reservas activas de la semana las cuenta ms-observaciones (dominio, R2).
- **No responde 422.** Informa los datos y ms-observaciones decide: deduce R1 y R3 de la elegibilidad, y traduce el 404 según A.4 (un 404 para el `sub` de un token con rol SOCIO termina en 422 `R1_SOCIO_NO_HABILITADO`). Lo traduce quien llama, no el cliente: ver "qué hace cada consumidora ante un 404", después de `error-inasistencia-no-socio`.
- **No conoce reservas ni equipos.** `reservaId` es solo la clave de idempotencia: ms-socios no comprueba que la reserva exista ni de quién es. La `habilitacion` que se pide la elige ms-observaciones con la `habilitacionRequerida` del equipo.

---

## Cómo se verifica (plan 8.2, etapa 3)

- **Test de proveedor, en ms-socios:** `@WebMvcTest` de los dos endpoints, con el servicio simulado. Verifica la forma de cada JSON de ejemplo, los códigos HTTP y el orden de los controles (401 → 400 → 403 → 404), incluidos los 403 por `sub` ajeno. En los errores compara solo las partes que son contrato (`status`, `type`, `title`, `codigo`, `instance` y los `campo` de `errores`).
- **Tests del servicio, en ms-socios, con `Clock` fijo:** verifican los valores de los ejemplos de inasistencias (R4): `inasistencia-tercera`, `inasistencia-cuarta`, `inasistencia-tercera-desordenada`, `inasistencia-ventana-dia-90`, `inasistencia-ventana-dia-91`, `inasistencia-tercera-cancelacion-tardia`, `inasistencia-mas-del-limite`, `inasistencia-registro-tardio` y las repetidas. Si la consulta de la ventana está en el repositorio, ese test es `@DataJpaTest` con Testcontainers (plan 2.1).
- **Test de cliente, en ms-observaciones:** `MockRestServiceServer` devuelve los mismos JSON, y el test comprueba que `SociosClient` los entiende (por ejemplo, que `elegibilidad-suspendido` llega como `Elegibilidad` con `suspendidoHasta`) y cómo traduce los errores.
- Cada test dice el nombre del ejemplo que usa. Un cambio de contrato (un campo, un valor, un código) tiene que romper alguno.
