# Contrato del aviso de equipos no operativos

Proveedora: B (ms-observaciones recibe) · Consumidora: B (ms-equipamiento envía). Dueña de los dos lados: B.

Copia del **Anexo A.3** del plan v2. Tiene que coincidir con él: un cambio acá es un cambio del Anexo A. `ObservacionesClientTest` (ms-equipamiento) compara el cuerpo que se envía contra este JSON.

## `POST /internal/eventos/equipos-no-operativos` (en ms-observaciones)

Token de servicio, rol SERVICIO.

```json
{
  "eventoId": "0b6f5f6e-6a1f-4d8a-9d2a-1f6b2e7c9a10",
  "equipoId": 3,
  "estadoNuevo": "FUERA_DE_SERVICIO",
  "motivo": "DANIO",
  "ocurridoEn": "2026-10-30T23:40:00Z"
}
```

202 sin cuerpo, **después** de procesar la reasignación (y R20 si corresponde) de forma síncrona; si el procesamiento falla responde 5xx y ms-equipamiento reintenta. No se guarda `eventoId`: recibir dos veces el mismo evento no rompe nada, porque la reasignación busca reservas futuras activas sobre un equipo no operativo. ms-equipamiento marca el evento como entregado solo cuando recibe 2xx.

`motivo` es `DANIO` o `MANTENIMIENTO` (A.2); `estadoNuevo` es `EN_MANTENIMIENTO` o `FUERA_DE_SERVICIO`.

## Cómo lo envía ms-equipamiento (decisión 0003, punto 2)

- El evento se guarda en la misma transacción que el cambio de estado del equipo (proceso C, paso 5). Solo el paso de OPERATIVO a no operativo genera uno (C.8).
- Lo entrega **solo** la tarea programada `ReintentoEventosTarea`, con `eventos.reintento.cron` (cada minuto, A.7), en orden de ocurrencia. El aviso llega a ms-observaciones hasta un minuto después del cambio.
- Token de `club-servicio` por client credentials, con `AuthorizedClientServiceOAuth2AuthorizedClientManager` (plan 2.2). Timeouts de conexión y lectura de 3 s.
- Sin respuesta, timeout, 4xx o 5xx: el evento sigue pendiente, se suma un intento y se guarda el error; se reintenta en la vuelta siguiente, sin límite de intentos.
