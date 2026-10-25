# 0002 · Errores de club-commons y versión de Spring Boot

Propone: B · Fecha: 25/10/2026 · Estado: propuesta (se acepta con el MR de club-commons 1.0.0)

## Contexto

El plan v2 fija el formato del error (Anexo A.4: ProblemDetail con `codigo` y, en los 422, `regla`), los códigos de cada servicio y una sola versión de Spring Boot 3.5.x en los cinco proyectos (2.1). No fija:

- la versión exacta de Spring Boot;
- los nombres y constructores de las excepciones base de commons (solo nombra `ServicioNoDisponibleException`, A.6);
- el `codigo` de los errores del framework que A.4 no lista (ruta inexistente, método no permitido, tipo de contenido no soportado) ni el de un error inesperado;
- el `type` y el `title` de cada categoría (A.4 solo da el ejemplo del 422);
- qué pasa si se intenta crear una `FranjaHoraria` inválida.

## Decisión

**Versión.** Los cinco proyectos (club-commons, api-gateway, ms-socios, ms-equipamiento, ms-observaciones) usan `spring-boot-starter-parent` **3.5.16** y, los que la necesitan, Spring Cloud 2025.0.x. club-commons arranca en `1.0.0`.

**Excepciones base** (`ar.edu.utn.frc.club.commons.error`). Todas son unchecked (`RuntimeException`), así `@Transactional` hace rollback.

| Excepción | Constructor | HTTP | `codigo` |
|---|---|---|---|
| `ClubException` (abstracta, madre de las de abajo) | — | — | — |
| `ReglaNegocioException` | `(String regla, String codigo, String mensaje)` | 422 | El de A.4 que se pase (`R8_ALTURA_MINIMA`), con `regla` (`R8`) |
| `RecursoNoEncontradoException` | `(String codigo, String mensaje)` | 404 | El de A.4 que se pase (`EQUIPO_NO_ENCONTRADO`) |
| `ConflictoException` | `(String codigo, String mensaje)` | 409 | El de A.4 que se pase (`SOLAPAMIENTO`) |
| `ProhibidoException` | `(String mensaje)` | 403 | `PROHIBIDO` |
| `ServicioNoDisponibleException` | `(String mensaje, Throwable causa)` | 503 | `SERVICIO_NO_DISPONIBLE` |

En `ar.edu.utn.frc.club.commons.tiempo`: `FranjaHorariaInvalidaException` (extiende `IllegalArgumentException`). La lanza `FranjaHoraria` si `inicio` o `fin` son nulos o si `inicio` no es anterior a `fin`. El manejador la traduce a **400 `VALIDACION`**, así nunca termina en 500 aunque la dueña no haya validado antes.

**Códigos genéricos** (constantes en `CodigosError`). Siempre hay `codigo`:

| HTTP | Cuándo | `codigo` | `type` (bajo `https://club-astronomico.local/errores/`) | `title` |
|---|---|---|---|---|
| 400 | Validación de campos, JSON mal formado, parámetro faltante o de tipo incorrecto, `FranjaHorariaInvalidaException` | `VALIDACION` (A.4) | `validacion` | Datos de entrada inválidos |
| 401 | Sin token o token inválido (A, en `seguridad/`) | `NO_AUTENTICADO` (A.4) | `no-autenticado` | No autenticado |
| 403 | Rol insuficiente o recurso ajeno | `PROHIBIDO` (A.4) | `prohibido` | Acceso prohibido |
| 404 | Recurso inexistente (códigos de cada servicio, A.4) | — | `no-encontrado` | Recurso no encontrado |
| 404 | Ruta que no existe en el servicio | `RUTA_NO_ENCONTRADA` | `no-encontrado` | Recurso no encontrado |
| 405 | Método HTTP no permitido en esa ruta | `METODO_NO_PERMITIDO` | `metodo-no-permitido` | Método no permitido |
| 409 | Conflicto (códigos de A.4) | — | `conflicto` | Conflicto con el estado actual |
| 415 | `Content-Type` no soportado | `TIPO_NO_SOPORTADO` | `tipo-no-soportado` | Tipo de contenido no soportado |
| 422 | Regla de negocio (códigos de A.4) | — | `regla-negocio` (A.4) | Regla de negocio violada (A.4) |
| Otro 4xx | Cualquier otro error del pedido que pone Spring (406, 413...) | `SOLICITUD_NO_SOPORTADA` | `solicitud-no-soportada` | Solicitud no soportada |
| 500 | Error inesperado | `ERROR_INTERNO` | `error-interno` | Error interno |
| Otro 5xx | Cualquier otro error del servidor que pone Spring | `ERROR_INTERNO` | `error-interno` | Error interno |
| 503 | ms-socios o ms-equipamiento no responden | `SERVICIO_NO_DISPONIBLE` (A.4) | `servicio-no-disponible` | Servicio no disponible |

`VALIDACION` queda solo para el 400 de datos. En el 500 el `detail` es un texto genérico. El mensaje y el stack trace de la excepción van **solo al log**.

## Alternativas

- Omitir `codigo` en los errores del framework: un cliente tendría que distinguir casos por el texto. Se descarta.
- `IllegalArgumentException` para una franja inválida: si la dueña no validaba antes, el pedido terminaba en 500. Se descarta.
- Mostrar el mensaje de la excepción en el 500: expone detalles internos. Se descarta.
- Una excepción suelta por caso, sin madre común: obliga a tocar el manejador por cada una. Se descarta.

## Consecuencias

- Las cuatro integrantes lanzan estas excepciones con los códigos de A.4; nadie escribe su propio manejador para estos casos.
- A arma el 401 y el 403 del filtro con la misma clase de commons (`Problemas`), así salen idénticos.
- C replica en el Gateway (WebFlux, sin commons) el formato del 401 con `type` `no-autenticado` y `title` "No autenticado".
- Un cambio de versión de Spring Boot se hace en los cinco `pom.xml` en el mismo MR.
