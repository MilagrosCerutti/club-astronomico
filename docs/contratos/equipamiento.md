# Contrato de ms-equipamiento

Proveedora: B · Consumidoras: A (noches), B (cierre y reasignación), D (proceso A y reevaluación).

Copia del **Anexo A.3** del plan v2 (endpoints internos de ms-equipamiento). Tiene que coincidir con él: un cambio acá es un cambio del Anexo A, va por MR con las consumidoras como revisoras. Los tests de proveedor (`EndpointsInternosTest`, `EquipoControllerTest`) comparan contra estos JSON.

Fechas en ISO-8601 UTC con `Z`; enums como texto (A.2: `TipoEquipo`, `Aptitud`, `EstadoEquipo`, `TipoHabilitacion`).

## `GET /internal/equipos/{id}`

Token de usuaria o de servicio, cualquier rol. Mismo `EquipoDTO` que `GET /api/equipos/{id}`:

```json
{
  "id": 3,
  "nombre": "Dobson 200 mm A",
  "tipo": "TELESCOPIO",
  "estado": "OPERATIVO",
  "aptitud": "CIELO_PROFUNDO",
  "habilitacionRequerida": "BASICA",
  "umbralVientoKmh": 20.0,
  "horasUso": 12.5,
  "horasMantenimiento": 40.0
}
```

404 `EQUIPO_NO_ENCONTRADO`.

## `GET /internal/equipos?tipo=TELESCOPIO&aptitud=CIELO_PROFUNDO&estado=OPERATIVO`

Todos los parámetros son opcionales. `aptitud=PLANETARIA` o `aptitud=CIELO_PROFUNDO` devuelve también los equipos `AMBAS`. Lista de `EquipoDTO` ordenada por `id`; lista vacía si no hay. `tipo=ACCESORIO` nunca se usa para reservar. ms-equipamiento no conoce reservas ni noches: la disponibilidad horaria y la habilitación del socio las filtra ms-observaciones.

## `POST /internal/equipos/{id}/horas`

Token de servicio, rol SERVICIO. Idempotente por `reservaId`.

```json
{ "reservaId": 42, "horas": 2.5 }
```

200: `{ "equipoId": 3, "horasUso": 40.0, "estado": "EN_MANTENIMIENTO" }`. Si el equipo deja de estar operativo, ms-equipamiento genera el evento de `docs/contratos/eventos.md`.

## `POST /internal/equipos/{id}/danios`

Token de servicio, rol SERVICIO.

```json
{ "reservaId": 42, "reportadoPor": "22222222-2222-2222-2222-222222222222", "descripcion": "El enfocador quedó trabado" }
```

201: `{ "danioId": 9, "equipoId": 3, "estado": "FUERA_DE_SERVICIO" }`. Si llega otra vez con la misma `reservaId` responde 200 con el mismo daño (idempotente). El instructor reporta directo por `POST /api/equipos/{id}/danios` con `{ "descripcion": "..." }`: ahí `reportadoPor` es el `sub` de su token, nunca un campo del cuerpo.

## Respuestas de error que pueden recibir las consumidoras

Todas con el ProblemDetail del Anexo A.4 (decisión 0002).

| HTTP | `codigo` | Cuándo |
|---|---|---|
| 400 | `VALIDACION` | Falta `reservaId`, `horas` no es positiva, `descripcion` vacía, un enum que no existe en la URL |
| 401 | `NO_AUTENTICADO` | Sin token o token inválido |
| 403 | `PROHIBIDO` | `horas` o `danios` sin el rol SERVICIO |
| 404 | `EQUIPO_NO_ENCONTRADO` | El equipo no existe |
| 409 | `MODIFICACION_CONCURRENTE` | Otro pedido cambió el mismo equipo, o llegó la misma `reservaId`, al mismo tiempo (decisión 0003, punto 7). **Reintentar es seguro**: la operación es idempotente |
