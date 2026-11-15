# 17 · El ProblemDetail del 401 y el 403, igual en los tres servicios y el Gateway

Autora: Trinidad Sivoff (A) · Tarea: KAN-35 (cierre) · MR: !86 · Revisora: Valentina Bolaño (D), por la revisión en anillo (plan 6.5) · Estado: verificado leyendo el código y con curl contra el demo; sin cambios de código · Rama: `docs/a-problemdetail-401-403` · Código: `develop` al 15/11/2026 (`c9c43a8`) · Decisiones: no hay una decisión nueva; usa la 0002 y la 0011 (puntos 4 a 6) · Continúa: documentos 02 (seguridad de commons) y 14 (matriz de autorización)

## 1. Objetivo funcional

El pendiente del cierre dice: "El ProblemDetail del 401 y el 403 es igual en los tres servicios y en el Gateway". Este documento lo comprueba de dos formas: leyendo el código de los seis caminos que pueden responder un 401 o un 403, y con curl contra el sistema levantado. **Resultado: los seis cumplen el Anexo A.4.** Las únicas diferencias son las permitidas de la sección 4.

## 2. Relación con el dominio

- **Anexo A.4:** todo error es un ProblemDetail con `type`, `title`, `status`, `detail` e `instance`, más `codigo`. El 401 lleva `NO_AUTENTICADO` y el 403 lleva `PROHIBIDO`. Las partes que son contrato son `status`, `type`, `title`, `codigo` e `instance`. El `detail` es un texto para personas (documento 14, secciones 6 y 11).
- **Plan 2.2:** el mismo ProblemDetail en el 401 y en el 403, en el Gateway y en cada servicio.
- **Dominio §9, zona de confianza:** cada servicio valida el JWT aunque el pedido no pase por el Gateway. Por eso los 401 se comprueban también directo contra 8081 a 8083.

## 3. Responsabilidad arquitectónica

| Pieza | Dueña |
|---|---|
| `club-commons/seguridad/RespuestasSeguridad` (401 y 403 del filtro de los servicios) | A |
| `club-commons/error/Problemas`, `ManejadorGlobalErrores` y `ProhibidoException` | B |
| La `SeguridadConfig` de ms-socios, ms-equipamiento y ms-observaciones | A, B y D |
| `api-gateway/config/RespuestasSeguridad` y `SeguridadConfig` | C |

Este documento no cambia ningún archivo. Lo que encontré del Gateway va como aviso para C (sección 17).

## 4. Decisiones de diseño

| Tema | Alternativas | Elegida y por qué |
|---|---|---|
| Cómo se comprueba | a) Solo leyendo el código; b) además, con el sistema levantado | **b).** El código no dice cómo quedan en la respuesta real el Content-Type, el orden de las claves ni lo que el Gateway hace con un 403 que reenvía |
| Qué token se usa para el 403 | a) Uno de `socio.pleno`, con PKCE; b) el de `club-servicio`, con client credentials | **b).** Se pide con curl, sin navegador. Su rol, SERVICIO, no está en ninguno de los tres endpoints elegidos |
| Qué endpoints se usan para el 403 | Cualquiera con `@PreAuthorize` | **`GET` sin cuerpo** (`/api/socios`, `/api/equipos/1/danios`, `/api/catalogo/sitios`). Los argumentos se resuelven antes de `@PreAuthorize`, así que un cuerpo inválido daría 400 antes que el 403 |
| Lo que se encuentra en el Gateway | a) Cambiarlo; b) avisarle a C | **b).** Es de C, y nada rompe el contrato |

**Las diferencias permitidas:**

1. **El `detail` de la `ProhibidoException`** cambia en cada caso, por ejemplo "Solo podés consultar tus propias reservas". El `detail` no es contrato, y `codigo`, `type` y `title` son los mismos que en los otros 403.
2. **El Gateway copia las constantes** (`BASE_TIPO`, los títulos, los códigos y los textos) en vez de usar `Problemas`. El Gateway es WebFlux y no puede usar el `RespuestasSeguridad` de commons, que es servlet (`HttpServletRequest`, `AuthenticationEntryPoint`). Hoy coinciden letra por letra.
3. **El 403 del filtro no se activa en los servicios.** Los tres tienen solo `anyRequest().authenticated()`, sin reglas de rol por URL, así que el filtro nunca rechaza a un usuario autenticado. Todos los 403 reales salen por `@PreAuthorize` o por una `ProhibidoException`. Si algún día se agrega una regla por URL, el 403 sale igual: lo prueba commons (sección 13).

## 5. Estructura de archivos

| Archivo | Nuevo o modificado | Responsabilidad |
|---|---|---|
| `docs/integrantes/a/17-problemdetail-401-403.md` | Nuevo | Este documento |

| # | Commit | Mensaje |
|---|---|---|
| 1 | `26f70e5` | `docs(seguridad): verifica el ProblemDetail del 401 y el 403 en los tres servicios y el Gateway` |
| 2 | — | `docs(seguridad): agrega el número del MR al documento 17` |

## 6. Explicación del código

No hay código nuevo. **Qué usa cada uno de verdad:**

- **Los tres servicios** importan el `RespuestasSeguridad` de commons (línea 13 de cada `SeguridadConfig`), con club-commons 1.1.1. Lo registran como entry point y como `AccessDeniedHandler` en dos lugares: `exceptionHandling` para el pedido sin token, y `oauth2ResourceServer` para el token vencido, con firma inválida o mal formado.
  - [ms-socios, `SeguridadConfig.java:37-44`](../../../ms-socios/src/main/java/ar/edu/utn/frc/club/socios/config/SeguridadConfig.java#L37-L44)
  - [ms-equipamiento, `SeguridadConfig.java:39-46`](../../../ms-equipamiento/src/main/java/ar/edu/utn/frc/club/equipamiento/config/SeguridadConfig.java#L39-L46)
  - [ms-observaciones, `SeguridadConfig.java:37-44`](../../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/config/SeguridadConfig.java#L37-L44)
- **Ningún servicio tiene un advice propio que atrape `AccessDeniedException`.** Los únicos son `ConcurrenciaAdvice`, de concurrencia, y el de `HorasUsoInvalidasException` en `CierreController`. El 403 de `@PreAuthorize` siempre lo responde commons.
- **El Gateway** registra su propio `RespuestasSeguridad` en los mismos dos lugares ([`SeguridadConfig.java:24-30`](../../../api-gateway/src/main/java/ar/edu/utn/frc/club/gateway/config/SeguridadConfig.java#L24-L30)), y solo exige autenticación (línea 23).

**Los seis caminos.** Abreviaturas:
- RS-c: [`club-commons/.../seguridad/RespuestasSeguridad.java`](../../../club-commons/src/main/java/ar/edu/utn/frc/club/commons/seguridad/RespuestasSeguridad.java);
- P: [`club-commons/.../error/Problemas.java`](../../../club-commons/src/main/java/ar/edu/utn/frc/club/commons/error/Problemas.java);
- MGE: [`club-commons/.../error/ManejadorGlobalErrores.java`](../../../club-commons/src/main/java/ar/edu/utn/frc/club/commons/error/ManejadorGlobalErrores.java);
- RS-g: [`api-gateway/.../config/RespuestasSeguridad.java`](../../../api-gateway/src/main/java/ar/edu/utn/frc/club/gateway/config/RespuestasSeguridad.java).

| Camino | status | type | title | detail | instance | codigo | Content-Type | WWW-Authenticate |
|---|---|---|---|---|---|---|---|---|
| **401 de cada servicio** (los tres, la misma clase) | 401 (RS-c:46, P:31) | `https://club-astronomico.local/errores/no-autenticado` (P:20, 32, 66) | "No autenticado" (P:33, 66) | "Se requiere un token válido para acceder a este recurso" (RS-c:31) | `request.getRequestURI()` (RS-c:47, P:35) | `NO_AUTENTICADO` (RS-c:46, P:37) | `application/problem+json` (RS-c:60) | `Bearer` (RS-c:45) |
| **403 del filtro de cada servicio** | 403 (RS-c:53) | `…/errores/prohibido` (P:32, 67) | "Acceso prohibido" (P:33, 67) | "No tiene permiso para realizar esta operación" (RS-c:33) | `request.getRequestURI()` (RS-c:54) | `PROHIBIDO` (RS-c:53, P:37) | `application/problem+json` (RS-c:60) | No lo pone (RS-c:51-55) |
| **403 de `@PreAuthorize`** | 403 (MGE:83) | `…/errores/prohibido` (P:32, 67) | "Acceso prohibido" (P:33, 67) | El mismo texto (MGE:51) | `pedido.getRequestURI()` (MGE:84) | `PROHIBIDO` (MGE:83) | Lo pone Spring MVC al devolver un `ProblemDetail` (MGE:201-203) | No lo pone |
| **403 de una `ProhibidoException`** (solo ms-observaciones) | 403 ([`ProhibidoException.java:9`](../../../club-commons/src/main/java/ar/edu/utn/frc/club/commons/error/ProhibidoException.java#L9)) | `…/errores/prohibido` (P:60 → 32) | "Acceso prohibido" (P:60 → 33) | El mensaje de la excepción: [`ReservaService.java:106, 133 y 147`](../../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/reserva/ReservaService.java#L133), [`InscripcionService.java:82`](../../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/noche/InscripcionService.java#L82), [`CierreSesionService.java:55 y 59`](../../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/cierre/CierreSesionService.java#L55) | `pedido.getRequestURI()` (MGE:59) | `PROHIBIDO` (ProhibidoException:9) | Igual que la fila anterior (MGE:59, 201-203) | No lo pone |
| **401 del Gateway** | 401 (RS-g:33, 48, 60) | `BASE_TIPO` + "no-autenticado" (RS-g:22, 33, 46) | "No autenticado" (RS-g:33, 47) | El mismo texto (RS-g:34, 49) | `exchange.getRequest().getPath().value()` (RS-g:50) | `NO_AUTENTICADO` (RS-g:34, 51) | `application/problem+json` (RS-g:61) | `Bearer` (RS-g:32) |
| **403 del Gateway** (no se activa: solo exige autenticación, `SeguridadConfig.java:23`) | 403 (RS-g:39, 48, 60) | `BASE_TIPO` + "prohibido" (RS-g:39, 46) | "Acceso prohibido" (RS-g:39, 47) | El mismo texto (RS-g:40, 49) | RS-g:50 | `PROHIBIDO` (RS-g:40, 51) | `application/problem+json` (RS-g:61) | No lo pone (RS-g:38-41) |

- **Sin campos extra:** commons arma el `ProblemDetail` solo con esas seis partes (P:31-37), y el Gateway escribe un mapa de exactamente seis claves (RS-g:45-51). No hay `timestamp` ni `traceId` en el cuerpo.
- **`instance`** es la ruta sin la query en los dos: `getRequestURI()` en servlet y `getPath().value()` en WebFlux.

## 7. Flujo de ejecución

¿Quién responde cada pedido?

- **Sin token o con un token inválido, por el Gateway:** lo corta el Gateway, y el pedido no llega al servicio (401 del Gateway).
- **Lo mismo, directo contra un servicio:** lo corta su filtro de seguridad, con el entry point de commons. Sin token lo dispara `exceptionHandling`; con un token mal formado, vencido o con firma ajena, el `BearerTokenAuthenticationFilter` (`oauth2ResourceServer`).
- **Con un token válido y el rol que no corresponde:** el Gateway deja pasar el pedido, porque no controla roles. En el servicio, `@PreAuthorize` lanza `AccessDeniedException` dentro de la llamada al controller, y la responde `ManejadorGlobalErrores.manejarAccesoDenegado`. El Gateway reenvía esa respuesta.
- **Con el rol correcto pero sobre una reserva, una inscripción o un cierre ajenos:** el servicio lanza `ProhibidoException`, y la responde `ManejadorGlobalErrores.manejarClub`.

## 8. Interacciones

No cambia ninguna. Los curl de la sección 13 piden el token de servicio a Keycloak (`club-servicio`, client credentials) y llaman al Gateway (8080) y a los tres servicios directo (8081 a 8083, publicados por el `docker-compose.override.yml`).

## 9. Persistencia

No aplica: ningún pedido de la verificación escribe en la base.

## 10. Validaciones y reglas

No cambia ninguna regla. El orden que importa para elegir los endpoints del 403 está en la sección 4: un `@RequestBody` inválido daría 400 antes que el 403 de `@PreAuthorize`.

## 11. Manejo de errores

Es el tema de este documento: los seis caminos de la sección 6. No cambia ningún código HTTP ni ningún `codigo`.

## 12. Seguridad

No cambia nada. **Lo que muestra la verificación:**

- **La zona de confianza:** cada servicio rechaza el pedido sin token aunque no venga del Gateway, con el mismo ProblemDetail que el Gateway.
- **El token mal formado** recibe el mismo 401 que el pedido sin token. El mensaje de la excepción no llega a la respuesta (RS-c:27; `RespuestasSeguridadTest.elMensajeDeLaExcepcionNoLlegaALaRespuesta`, línea 65).
- **`WWW-Authenticate: Bearer`** va solo en los 401, sin `error="invalid_token"` ni otros parámetros, igual en commons y en el Gateway (decisión 0011, punto 4).

## 13. Pruebas

No se corrió la suite: no hay cambios de código.

### Evidencia con curl

Corrida del 15/11/2026, contra el perfil `demo` con el override como tercer `-f`:

```bash
docker compose -f docker-compose.yml -f docker-compose.demo.yml -f docker-compose.override.yml up --build -d
```

Los comandos, en Git Bash, desde la raíz:

```bash
# A. 401 sin token, por el Gateway y directo
for url in http://localhost:8080/api/socios/ping http://localhost:8081/api/socios/ping \
           http://localhost:8082/api/equipos/ping http://localhost:8083/api/reservas/ping; do
  echo "===== A $url"; curl -s -i "$url"; echo
done

# B. 401 con un token mal formado
for url in http://localhost:8080/api/socios/ping http://localhost:8081/api/socios/ping \
           http://localhost:8082/api/equipos/ping http://localhost:8083/api/reservas/ping; do
  echo "===== B $url"; curl -s -i -H "Authorization: Bearer no-es-un-jwt" "$url"; echo
done

# C. 403 de @PreAuthorize con el token de club-servicio (rol SERVICIO), por el Gateway y directo
SECRETO=$(grep '^CLUB_SERVICIO_CLIENT_SECRET=' .env | cut -d= -f2- | tr -d '\r')
TOKEN=$(curl -s -u "club-servicio:$SECRETO" -d grant_type=client_credentials \
  http://localhost:8180/realms/club/protocol/openid-connect/token | sed -E 's/.*"access_token":"([^"]+)".*/\1/')
unset SECRETO
for url in http://localhost:8080/api/socios            http://localhost:8081/api/socios \
           http://localhost:8080/api/equipos/1/danios  http://localhost:8082/api/equipos/1/danios \
           http://localhost:8080/api/catalogo/sitios   http://localhost:8083/api/catalogo/sitios; do
  echo "===== C $url"; curl -s -i -H "Authorization: Bearer $TOKEN" "$url"; echo
done
unset TOKEN
```

**Los encabezados que importan.** Los demás (`Cache-Control`, `X-Frame-Options` y parecidos) son los de Spring Security y no son parte del ProblemDetail.

| Pedido | Status | Content-Type | WWW-Authenticate | Otros |
|---|---|---|---|---|
| A y B, Gateway (`8080/api/socios/ping`) | `401 Unauthorized` | `application/problem+json` | `Bearer` | `Referrer-Policy: no-referrer` (del Gateway) |
| A y B, directo (8081, 8082 y 8083) | `401` | `application/problem+json` | `Bearer` | — |
| C, Gateway (los tres endpoints) | `403 Forbidden` | `application/problem+json` | No está | `Referrer-Policy: no-referrer` (del Gateway) |
| C, directo (8081, 8082 y 8083) | `403` | `application/problem+json` | No está | — |

**Los cuerpos.** El 401 del Gateway, en A y en B:

```json
{"type":"https://club-astronomico.local/errores/no-autenticado","title":"No autenticado","status":401,"detail":"Se requiere un token válido para acceder a este recurso","instance":"/api/socios/ping","codigo":"NO_AUTENTICADO"}
```

El 401 directo, en A y en B, para cada servicio. Salvo el `instance`, es igual letra por letra al del Gateway:

```json
{"type":"https://club-astronomico.local/errores/no-autenticado","title":"No autenticado","status":401,"detail":"Se requiere un token válido para acceder a este recurso","instance":"/api/socios/ping","codigo":"NO_AUTENTICADO"}
{"type":"https://club-astronomico.local/errores/no-autenticado","title":"No autenticado","status":401,"detail":"Se requiere un token válido para acceder a este recurso","instance":"/api/equipos/ping","codigo":"NO_AUTENTICADO"}
{"type":"https://club-astronomico.local/errores/no-autenticado","title":"No autenticado","status":401,"detail":"Se requiere un token válido para acceder a este recurso","instance":"/api/reservas/ping","codigo":"NO_AUTENTICADO"}
```

El 403 de C. Por el Gateway y directo salió el mismo cuerpo, para cada endpoint:

```json
{"type":"https://club-astronomico.local/errores/prohibido","title":"Acceso prohibido","status":403,"detail":"No tiene permiso para realizar esta operación","instance":"/api/socios","codigo":"PROHIBIDO"}
{"type":"https://club-astronomico.local/errores/prohibido","title":"Acceso prohibido","status":403,"detail":"No tiene permiso para realizar esta operación","instance":"/api/equipos/1/danios","codigo":"PROHIBIDO"}
{"type":"https://club-astronomico.local/errores/prohibido","title":"Acceso prohibido","status":403,"detail":"No tiene permiso para realizar esta operación","instance":"/api/catalogo/sitios","codigo":"PROHIBIDO"}
```

**Lo que muestra:**

- **El Content-Type es exactamente `application/problem+json`, sin `charset`,** en Tomcat (servicios) y en Netty (Gateway).
- **Las seis claves salen en el mismo orden en commons y en el Gateway:** `type`, `title`, `status`, `detail`, `instance`, `codigo`. El orden no es contrato, pero así los cuerpos se pueden comparar letra por letra.
- **`WWW-Authenticate: Bearer` aparece solo en los 401.**
- **El token mal formado (B) da el mismo 401 que el pedido sin token (A),** en los cuatro puertos: cuerpos iguales y el mismo `Content-Length` (226 en `/api/socios/ping`, 227 en `/api/equipos/ping` y 228 en `/api/reservas/ping`).
- **El 401 por el Gateway lo arma el Gateway:** lleva la frase `Unauthorized` en la línea de status y `Referrer-Policy`, que los servicios no mandan.
- **El Gateway reenvía el 403 del servicio sin cambiar el cuerpo.** Solo agrega `Referrer-Policy: no-referrer`, que no es del ProblemDetail.
- **Las diferencias de la línea de status** (`401 Unauthorized` en Netty, `401` sin frase en Tomcat) son del servidor HTTP, no del ProblemDetail.

### Qué tests y pedidos cubren cada camino

| Camino | Tests | Pedidos de colección | ¿Cuerpo completo? |
|---|---|---|---|
| 401 de los servicios | `PingControllerTest` de los tres, con la `SeguridadConfig` real: [socios:50-56](../../../ms-socios/src/test/java/ar/edu/utn/frc/club/socios/socio/PingControllerTest.java#L50-L56), 84 y 93; [equipamiento:46-52](../../../ms-equipamiento/src/test/java/ar/edu/utn/frc/club/equipamiento/equipo/PingControllerTest.java#L46-L52), 71 y 81; [observaciones:50-56](../../../ms-observaciones/src/test/java/ar/edu/utn/frc/club/observaciones/reserva/PingControllerTest.java#L50-L56), 83 y 93. En commons: `RespuestasSeguridadTest:27-42` y `SeguridadEnServicioTest:94-99` y 112-136 (sin token, firma inválida, vencido, mal formado). `SocioControllerTest.esperarError:120-129` | `matriz/00-preparacion/03` a `05` y `matriz/03-sin-token/01` a `06` | **Sí**, en los tests: JSON estricto, `WWW-Authenticate: Bearer` y Content-Type exacto. `esperarError` no mira el `detail`. Los pedidos miran solo el status y el `codigo` |
| 403 del filtro | Solo commons: `RespuestasSeguridadTest:46-62` (también que no haya `WWW-Authenticate`) y `SeguridadEnServicioTest:151-163`, con una regla por URL de prueba (`SeguridadDePrueba.java:33`) | Ninguno: no se activa en los servicios | **Sí**, en commons |
| 403 de `@PreAuthorize` | `SeguridadEnServicioTest:173-184` (igual al del filtro salvo `instance`, y Content-Type exacto), `ManejadorGlobalErroresTest:93-99` (type, codigo, detail), `ManejadorEnWebMvcTest:59-63` (codigo). En los servicios: `SocioControllerTest:137` (status, type, title, codigo, instance); `EquipoControllerTest:65-67`, `ReservaControllerTest:165-169` e `InscripcionControllerTest:123-127` (Content-Type y codigo, más `instance` en los dos últimos); `ConversorConectadoTest` de socios (89-91) y de equipamiento (90-91), solo el codigo | `matriz/01-socio-pleno/*` y `matriz/02-visitante/02` y `03` | **Sí**, en commons, por la comparación con el del filtro. En los servicios, parcial. Los pedidos miran el status y el `codigo` |
| 403 de una `ProhibidoException` | `ManejadorGlobalErroresTest:66-71` (codigo, detail), `ReservaControllerTest:397-405` (type, codigo, instance), `InscripcionControllerTest:238-244` (codigo) | Ninguno que mire más que el status y el `codigo` | **No:** nadie controla el `title` ni el Content-Type en este camino. Sale del mismo `Problemas.crear` |
| 401 del Gateway | [`GatewayIntegrationTest:103-111`](../../../api-gateway/src/test/java/ar/edu/utn/frc/club/gateway/GatewayIntegrationTest.java#L103-L111): status, Content-Type compatible, `type`, `codigo` e `instance`. En 115-139 (vencido, firma ajena, emisor ajeno), solo el `codigo` | `proceso-a/00-preparacion/04-sin-token.yml:14-15`, `proceso-c/00-preparacion/03-sin-token.yml:14-15` y `socios-publicos/00-preparacion/01-ping-sin-token.yml:14-15`: status y `codigo` | **No:** nadie controla `title`, `detail`, el campo `status` ni `WWW-Authenticate`. `contentTypeCompatibleWith` acepta parámetros |
| 403 del Gateway | Ninguno (`docs/errores.md`, fila `PROHIBIDO` del api-gateway) | Ninguno | — |

Ningún pedido de 401 o 403 en `docs/pruebas/` controla `type`, `title`, `detail`, `instance` ni encabezados: todos miran solo el status y el `codigo`.

**El pendiente de B en ms-equipamiento está resuelto.** El documento 08 de D (línea 263) decía que ms-equipamiento seguía con el 401 sin ProblemDetail. Lo resolvió el commit `2fe767f`, "fix(equipamiento): 401 y 403 con el ProblemDetail de commons y conversor de roles de commons (decisión 0011)", en el MR !55 (merge `05d9133`, 09/11/2026; documento 11 de B). Hoy lo confirman [`SeguridadConfig.java:39-46`](../../../ms-equipamiento/src/main/java/ar/edu/utn/frc/club/equipamiento/config/SeguridadConfig.java#L39-L46), el cuerpo estricto de su `PingControllerTest` y los curl A y B contra 8082.

**Lo que no se probó con curl:**

- **El 403 de una `ProhibidoException`:** hace falta un token de socio (PKCE) y una reserva ajena con id conocido. Sale del mismo `ManejadorGlobalErrores` y del mismo `Problemas.crear` que el de C, salvo el `detail`.
- **El 403 del filtro de los servicios y el 403 propio del Gateway:** no se activan (sección 4). El 403 de C por el Gateway es el del servicio, reenviado.
- **El token vencido y el de firma o emisor ajenos:** los cubren los tests (`SeguridadEnServicioTest` y `GatewayIntegrationTest`), no los curl.

## 14. Configuración

No cambia. La verificación usa el perfil `demo` con el `docker-compose.override.yml` como tercer `-f`, para publicar 8081 a 8083, y la variable `CLUB_SERVICIO_CLIENT_SECRET` del `.env`.

## 15. Integración con el resto

- **No cambia ningún contrato:** ni el Anexo A.4, ni `docs/contratos/`, ni `docs/errores.md`.
- **Para C:** el aviso de la sección 17.
- **Para D (revisora):** el 403 de la reserva ajena (`ReservaService`) y su test (`ReservaControllerTest:397-405`) están en la tabla de la sección 13.

## 16. Relación con el enunciado

El enunciado pide autenticación y autorización, y robustez. Los 401 y los 403 tienen el mismo formato, entre por donde entren: por el Gateway o directo contra un servicio, sin token o con uno inválido, por falta de rol o por un recurso ajeno.

**Para el oral:** "¿Por qué el Gateway tiene su propio `RespuestasSeguridad` si commons ya tiene uno?"

> Porque el Gateway es WebFlux y los servicios son servlet. El de commons implementa `AuthenticationEntryPoint` y `AccessDeniedHandler` sobre `HttpServletRequest`, y el Gateway necesita `ServerAuthenticationEntryPoint` y `ServerAccessDeniedHandler` sobre `ServerWebExchange`. Por eso C copió las constantes. Lo comprobamos con curl: el cuerpo sale igual letra por letra, con las mismas seis claves en el mismo orden, el mismo Content-Type y `WWW-Authenticate: Bearer` solo en el 401.

## 17. Limitaciones y pendientes

**Aviso para C** (no toco sus archivos):

- **Ningún test controla el cuerpo completo del 401 del Gateway.** `GatewayIntegrationTest:103-111` mira el status, el Content-Type compatible, el `type`, el `codigo` y el `instance`. Nadie controla el `title`, el `detail`, el campo `status` ni el encabezado `WWW-Authenticate`, que sí figura en el documento 01 de C (línea 75).
- **Nada compara las constantes del Gateway con las de commons** (`BASE_TIPO`, títulos, códigos y textos de `RespuestasSeguridad.java:22, 33-34 y 39-40`). Hoy coinciden (sección 13), pero si alguien cambia un texto en commons, ningún test del Gateway falla.

**Limitaciones conocidas:**

- **El 403 propio del Gateway no tiene test ni pedido,** porque no se activa (`docs/errores.md`).
- **El 403 del filtro de los servicios solo se prueba en commons,** con una regla de prueba, porque en los servicios no se activa.
- **En el camino de la `ProhibidoException`,** ningún test controla el `title` ni el Content-Type, y no hay corrida con curl (sección 13).
- **El documento 08 de D (línea 263)** todavía dice que ms-equipamiento tiene el pendiente. Es texto de un documento ya fusionado; el pendiente está resuelto en el MR !55.
