# 09 · C2: trazabilidad entre contenedores

Autora: María Trinidad Iglesias (C) · Revisora: A · MR !80 (integrado), con su revisión incorporada en el MR !105 · Estado: revisado por A el 20/11/2026; no cambia código ni contratos

## 1. Objetivo funcional

Actualizar la vista C2 para que muestre cómo se conserva la correlación de una solicitud entre el Gateway y los microservicios mediante `traceparent`, y dónde se consulta el `traceId`.

## 2. Relación con el dominio

Corresponde al criterio V9 y a la decisión aceptada 0025. Es una vista transversal a los procesos A–D: permite seguir una solicitud en los logs sin alterar sus resultados de negocio.

## 3. Responsabilidad arquitectónica

C mantiene `docs/arquitectura.md` y sus diagramas C1/C2. Esta actualización agrega la fuente editable del C2 y explicita las relaciones de trazabilidad con los otros contenedores.

## 4. Decisiones de diseño

El C2 del dominio v4 se conserva tal como estaba, porque el texto que lo acompaña lo describe pieza por pieza, incluido el resaltado de `ms-observaciones`. La vista de trazabilidad se publica aparte, en `C2_trazabilidad.png`, y la muestra `arquitectura.md`: así ninguna figura pisa a la otra. Esa vista dibuja las seis rutas, la validación del JWT por JWKS, los tokens de servicio y la propagación de `traceparent` desde el Gateway hacia los tres servicios, entre ellos y hacia las dos APIs externas. La decisión 0025 establece Micrometer Tracing con Brave, el formato W3C y correlación por logs, sin exportador.

## 5. Estructura de archivos

| Archivo | Cambio | Responsabilidad |
|---|---|---|
| `docs/C2_trazabilidad.puml` | Nuevo | Fuente editable de la vista de trazabilidad. |
| `docs/C2_trazabilidad.png` | Nuevo | Imagen renderizada de esa fuente. |
| `docs/C2_contenedores.png` | Restaurado | Vuelve a la versión que describe el dominio v4. |
| `docs/arquitectura.md` | Actualizado | Muestra las dos vistas y explicita las seis rutas públicas. |
| `docs/integrantes/c/06-arquitectura.md` | Actualizado | Registra las dos vistas en el inventario del entregable C1/C2. |
| `docs/decisiones/0025-trazabilidad.md` | Referencia | Decisión aceptada que define la implementación V9. |

## 6. Explicación del diagrama

La vista de trazabilidad representa los contenedores desplegados en `club-net`, los servicios externos y PostgreSQL. Dibuja el `traceparent` en cada flecha donde viaja: del Gateway a los tres servicios, entre los servicios y hacia Horizons y Open-Meteo. La leyenda aclara las seis rutas del Gateway, la validación JWT por JWKS y el uso de `club-servicio` para las llamadas internas que lo requieren. También indica que el `traceId` aparece en los logs y que no hay exportador.

## 7. Flujo de ejecución

```mermaid
sequenceDiagram
  participant U as Cliente
  participant G as API Gateway
  participant O as ms-observaciones
  participant S as ms-socios
  participant E as ms-equipamiento
  U->>G: Solicitud HTTP con JWT
  Note over G: Inicia una traza si la solicitud no trae traceparent
  G->>O: Ruta /api/reservas/** + traceparent
  O->>E: Consulta REST + traceparent
  O->>S: Consulta REST + traceparent
  Note over G,E: Los logs comparten el traceId
```

Los logs de los cuatro contenedores comparten el `traceId`, pero para verlos hace falta el perfil demo, que es el que sube el nivel de los loggers que imprimen una línea por pedido (decisión 0025, punto 6; el punto 7 describe el uso normal, sin demo).

## 8. Interacciones

El Gateway propaga el contexto de trazas a los tres servicios. `ms-observaciones` propaga el contexto al consultar `ms-socios` o `ms-equipamiento`; `ms-equipamiento` lo propaga al enviar avisos a `ms-observaciones`. Las integraciones REST usan los clientes configurados por Spring. `ms-observaciones` y `ms-equipamiento` obtienen el token de servicio con client credentials; la validación de JWT se representa aparte mediante JWKS. Las llamadas a Horizons y a Open-Meteo salen del mismo `RestClient.Builder`, así que también llevan el `traceparent`, aunque ninguna de las dos APIs lo use.

## 9. Persistencia

No cambia la persistencia. Los spans y los identificadores de traza no se guardan en PostgreSQL; la correlación se observa en los logs de los contenedores.

## 10. Validaciones y reglas

No se agregan validaciones ni reglas de negocio. `traceparent` permite correlacionar llamadas, pero no determina permisos, estados ni decisiones de factibilidad.

## 11. Manejo de errores

La actualización documental no agrega manejo de errores. Los errores mantienen el HTTP y el `ProblemDetail` definidos por cada componente; sus logs pueden correlacionarse por `traceId` cuando la traza está activa.

## 12. Seguridad

`traceparent` no es una credencial y no concede permisos. El C2 conserva la validación JWT por JWKS y la separación de red y puertos; no incluye secretos ni valores de tokens.

## 13. Pruebas

No se ejecutaron pruebas automáticas porque este cambio es documental. Se contrastaron las relaciones dibujadas con la decisión 0025, los cuatro `application.yml`, los clientes HTTP y el compose demo. La comprobación manual V9 existente está en `docs/pruebas/proceso-a/02-manual/02-v9-traceid.yml`; su evidencia de implementación se explica en `docs/integrantes/b/10-trazabilidad.md`. El PNG se regeneró desde su fuente y se revisó visualmente. En la leyenda, los `**` de las rutas van escapados como `~*~*`: sin eso PlantUML los toma como marca de negrita y los asteriscos desaparecen del dibujo.

**Prueba manual del WARN del Gateway (20/11/2026).** Con el compose demo levantado:

1. `docker compose -f docker-compose.yml -f docker-compose.demo.yml stop ms-observaciones`.
2. `GET /api/reservas` por el Gateway (puerto 8080) con un token de `socio.pleno`. Respondió 503 con el ProblemDetail `SERVICIO_NO_DISPONIBLE`.
3. `docker compose -f docker-compose.yml -f docker-compose.demo.yml logs api-gateway | grep "503 al conectar"`. Devolvió `WARN ... FallaDestinoGlobalFilter : 503 al conectar con el servicio de destino para GET /api/reservas`, con el `traceId` entre corchetes.
4. `docker compose ... start ms-observaciones` para dejar el stack como estaba.

Esa corrida es la evidencia de que el `traceId` llega al log del Gateway cuando el destino no responde. El detalle de la respuesta está en el [documento 01](01-gateway.md), sección 13.

## 14. Configuración

Los cuatro proyectos incluyen `micrometer-tracing-bridge-brave` y configuran sampling en `1.0`; el Gateway activa `spring.reactor.context-propagation: auto`. El compose demo habilita los loggers necesarios para encontrar una solicitud en los cuatro contenedores, incluidos `HorizonsHttp` y `OpenMeteoHttp`. Desde el MR !99 el Gateway escribe un WARN cuando el destino no responde, y desde el commit 5939c41 `ms-observaciones` escribe un INFO por cada llamada a Horizons y a Open-Meteo con su estado y su duración; las dos líneas salen con el `traceId`. Los dos se vieron en una corrida del stack demo el 20/11/2026: el INFO de Horizons y de Open-Meteo al crear una reserva FACTIBLE, y el WARN del Gateway con ms-observaciones detenido, que mostró `503 al conectar con el servicio de destino para GET /api/reservas` con su `traceId`. No se agrega configuración nueva en este cambio.

## 15. Integración con el resto

La vista muestra las comunicaciones de Gateway, `ms-socios`, `ms-equipamiento` y `ms-observaciones`. La implementación y sus pruebas pertenecen a las tareas registradas por cada integrante y a la decisión 0025; C solo actualiza la representación documental.

## 16. Relación con el enunciado

Documenta V9: una solicitud debe poder correlacionarse por el mismo `traceId` en el Gateway y los tres servicios. La solución acordada usa logs y propagación W3C sin incorporar un sistema de exportación de trazas.

## 17. Limitaciones y pendientes

- No hay exportador, recolector ni interfaz gráfica de trazas; se buscan los logs por `traceId`.
- Las tareas programadas generan trazas propias por ejecución; la relación con el evento de negocio se conserva con su identificador de dominio.
- La prueba manual V9 no se volvió a ejecutar como parte de esta actualización documental.
- A revisó el documento el 20/11/2026 y sus observaciones quedaron incorporadas.
- El C2 del dominio es el PNG original. No muestra `/api/habilitaciones/**` en la flecha a `ms-socios`, aunque el Gateway también la enruta ahí (`dominio-v4.md`, línea 103), y su fuente editable no está en el repositorio: no se hizo con PlantUML, y el único `.puml` es el de la vista de trazabilidad. El grupo acordó el 20/11/2026 conservarlo tal cual, sin tocar `dominio-v4.md`, y anotar las dos cosas en `arquitectura.md` y en este documento.
