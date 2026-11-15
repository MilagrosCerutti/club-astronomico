# 09 · C2: trazabilidad entre contenedores

Autora: María Trinidad Iglesias (C) · Revisora prevista: A · MR: pendiente · Estado: documentación preparada para revisión; no cambia código ni contratos

## 1. Objetivo funcional

Actualizar la vista C2 para que muestre cómo se conserva la correlación de una solicitud entre el Gateway y los microservicios mediante `traceparent`, y dónde se consulta el `traceId`.

## 2. Relación con el dominio

Corresponde al criterio V9 y a la decisión aceptada 0025. Es una vista transversal a los procesos A–D: permite seguir una solicitud en los logs sin alterar sus resultados de negocio.

## 3. Responsabilidad arquitectónica

C mantiene `docs/arquitectura.md` y sus diagramas C1/C2. Esta actualización agrega la fuente editable del C2 y explicita las relaciones de trazabilidad con los otros contenedores.

## 4. Decisiones de diseño

Se conserva el diagrama de contenedores y se agrega una leyenda para las rutas, validación JWT, tokens de servicio y propagación de `traceparent`. La decisión 0025 establece Micrometer Tracing con Brave, el formato W3C y correlación por logs, sin exportador.

## 5. Estructura de archivos

| Archivo | Cambio | Responsabilidad |
|---|---|---|
| `docs/C2_contenedores.puml` | Nuevo | Fuente editable del diagrama C2 actualizado. |
| `docs/C2_contenedores.png` | Actualizado | Imagen renderizada de esa fuente. |
| `docs/arquitectura.md` | Actualizado | Inserta el C2 actualizado y explicita las seis rutas públicas. |
| `docs/integrantes/c/06-arquitectura.md` | Actualizado | Registra la fuente PlantUML en el inventario del entregable C1/C2. |
| `docs/decisiones/0025-trazabilidad.md` | Referencia | Decisión aceptada que define la implementación V9. |

## 6. Explicación del diagrama

El C2 representa los contenedores desplegados en `club-net`, los servicios externos y PostgreSQL. La leyenda aclara las seis rutas del Gateway, la validación JWT por JWKS, el uso de `club-servicio` para llamadas internas que lo requieren y la propagación de `traceparent` en llamadas REST. También indica que el `traceId` aparece en los logs y que no hay exportador.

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

## 8. Interacciones

El Gateway propaga el contexto de trazas a los tres servicios. `ms-observaciones` propaga el contexto al consultar `ms-socios` o `ms-equipamiento`; `ms-equipamiento` lo propaga al enviar avisos a `ms-observaciones`. Las integraciones REST usan los clientes configurados por Spring. Los servicios que lo necesitan obtienen el token de servicio con client credentials; la validación de JWT se representa aparte mediante JWKS.

## 9. Persistencia

No cambia la persistencia. Los spans y los identificadores de traza no se guardan en PostgreSQL; la correlación se observa en los logs de los contenedores.

## 10. Validaciones y reglas

No se agregan validaciones ni reglas de negocio. `traceparent` permite correlacionar llamadas, pero no determina permisos, estados ni decisiones de factibilidad.

## 11. Manejo de errores

La actualización documental no agrega manejo de errores. Los errores mantienen el HTTP y el `ProblemDetail` definidos por cada componente; sus logs pueden correlacionarse por `traceId` cuando la traza está activa.

## 12. Seguridad

`traceparent` no es una credencial y no concede permisos. El C2 conserva la validación JWT por JWKS y la separación de red y puertos; no incluye secretos ni valores de tokens.

## 13. Pruebas

No se ejecutaron pruebas de código porque este cambio es documental. Se contrastaron las relaciones dibujadas con la decisión 0025, los cuatro `application.yml`, los clientes HTTP y el compose demo. La comprobación manual V9 existente está en `docs/pruebas/proceso-a/02-manual/02-v9-traceid.yml`; su evidencia de implementación se explica en `docs/integrantes/b/10-trazabilidad.md`. El PNG fue revisado visualmente contra su fuente PlantUML.

## 14. Configuración

Los cuatro proyectos incluyen `micrometer-tracing-bridge-brave` y configuran sampling en `1.0`; el Gateway activa `spring.reactor.context-propagation: auto`. El compose demo habilita los loggers necesarios para encontrar una solicitud en los cuatro contenedores. No se agrega configuración nueva en este cambio.

## 15. Integración con el resto

La vista muestra las comunicaciones de Gateway, `ms-socios`, `ms-equipamiento` y `ms-observaciones`. La implementación y sus pruebas pertenecen a las tareas registradas por cada integrante y a la decisión 0025; C solo actualiza la representación documental.

## 16. Relación con el enunciado

Documenta V9: una solicitud debe poder correlacionarse por el mismo `traceId` en el Gateway y los tres servicios. La solución acordada usa logs y propagación W3C sin incorporar un sistema de exportación de trazas.

## 17. Limitaciones y pendientes

- No hay exportador, recolector ni interfaz gráfica de trazas; se buscan los logs por `traceId`.
- Las tareas programadas generan trazas propias por ejecución; la relación con el evento de negocio se conserva con su identificador de dominio.
- La prueba manual V9 no se volvió a ejecutar como parte de esta actualización documental.
- Falta la revisión de A antes de dar por aceptado el documento.
