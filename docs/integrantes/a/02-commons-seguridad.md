# 02 · Seguridad de club-commons
Autora: Trinidad Sivoff (A) · MR: !15 · Estado: implementado y probado en commons (1.1.0); integración en los servicios pendiente (B y D) · Decisiones: `docs/decisiones/0011-commons-seguridad.md` (y las que usa: 0002, 0004, 0007)

## 1. Objetivo funcional

Los servicios del club tienen que entender el "carnet" que entrega Keycloak, el token, y contestar siempre de la misma manera cuando alguien no tiene permiso:

- **Leer el rol del carnet.** Keycloak escribe los roles (SOCIO, INSTRUCTOR, COMISION, VISITANTE, SERVICIO) en un lugar del token que Spring no mira por defecto. Sin traducirlos, ningún servicio sabría si quien llama es socio o instructor.
- **Responder igual a "no te conozco" y a "no podés".** Si alguien llega sin token, o con uno vencido o falso, recibe un 401. Si tiene token pero no el rol, recibe un 403. Los dos con el mismo formato de error que el resto de la API, en los tres servicios.
- **Escribir los nombres de los roles una sola vez**, para que nadie escriba `SOSIO` en un servicio.

## 2. Relación con el dominio

No implementa reglas R1–R20, pero todas las que dependen del rol pasan por acá:

- **Sección 2 (actores y roles) y sección 9 (seguridad):** cada microservicio vuelve a validar el JWT y autoriza con `@PreAuthorize` por rol. Eso funciona solo si los roles de `realm_access.roles` se convierten en `ROLE_*`. La matriz de permisos de §9 se controla siempre por rol.
- **Sección 10 (componente común):** el JAR lleva el "conversor de roles de Keycloak" y las "constantes de los roles", porque los tres servicios los necesitan de manera idéntica.
- **Sección 12 (cumplimiento):** "Keycloak, OIDC, JWT, Spring Security y roles" y "APIs REST con errores coherentes: 401/403 seguridad... todos con ProblemDetail".
- **R15 (propiedad):** el conversor deja el `sub` como nombre de la autenticación, que es lo que comparan D (reservas) y A (inscripciones) con el dueño.
- **Procesos A a D, paso de autenticación:** el rol SOCIO (proceso A), el rol SERVICIO de las tareas programadas (procesos B y C) y el rol VISITANTE (proceso D) se leen con este conversor.

## 3. Responsabilidad arquitectónica

- **Por qué en commons:** el plan (2.2 y 3) y el dominio (§10) ponen el conversor, las constantes, el 401 y el 403 en `club-commons`, porque ms-socios, ms-equipamiento y ms-observaciones los necesitan iguales. Copiarlos en cada servicio es justo lo que ya pasó con los conversores temporales de B y D, que esta tarea viene a reemplazar.
- **Por qué A:** el plan 2.6 le da a A el paquete `seguridad/` de commons. A es la dueña de los roles: los definió en el realm (documento 01) y prueba la matriz de autorización fila por fila.
- **Por qué no en el Gateway:** el Gateway es WebFlux (reactivo) y no usa commons (plan 2.2). C ya escribió su `RespuestasSeguridad` reactiva con el mismo formato.
- **El 403 de `@PreAuthorize` no es de esta tarea:** lo responde el manejador global de B (`error/`), porque la excepción ocurre dentro del controller. Esta tarea cubre lo que el filtro de seguridad corta antes de llegar al controller.

**Lo que no le corresponde:**
- conectar el conversor y las respuestas en la `SeguridadConfig` de ms-equipamiento (B) y de ms-observaciones (D), y borrar sus conversores temporales: lo hacen ellas después de este MR (0011, Consecuencias);
- el pom de commons, `error/`, `tiempo/` y los `.imports` (B). De archivos ajenos, este MR cambia solo la versión de commons en tres `pom.xml` (0011, punto 7);
- el 401 del Gateway (C).

## 4. Decisiones de diseño

Lo que no estaba en el plan queda en la decisión 0011.

| Tema | Alternativas | Elegida y por qué |
|---|---|---|
| Nombres | a) `Roles`, `RolesRealmConverter`, `RespuestasSeguridad`; b) nombres nuevos, o dos clases para el 401 y el 403 | **a)** El conversor se llama igual que los temporales, así reemplazarlo es cambiar un `import`. `RespuestasSeguridad` se llama igual que la del Gateway y hace lo mismo para servlet (0011, punto 1) |
| Constantes en `@PreAuthorize` | a) Constantes con el nombre del rol y la anotación como texto; b) concatenar; c) `T(...)` en SpEL; d) una constante por expresión | **a)** Por legibilidad. b) y c) funcionan, porque las constantes son de compilación, pero son difíciles de leer, sobre todo con `hasAnyRole`; d) necesita una constante por cada combinación de roles. Las constantes se usan en el código Java y en los tests. Los errores de tipeo en las anotaciones los atrapan los tests de la matriz (0011, punto 2) |
| Mayúsculas y roles de Keycloak | a) Solo anteponer `ROLE_`; b) pasar a mayúsculas o filtrar `offline_access`, `uma_authorization` y `default-roles-club` | **a)** Lo dice la 0007 (punto 7) y es lo que hacen los temporales: el reemplazo no cambia el comportamiento (0011, punto 3) |
| `SCOPE_*` | a) Descartarlos, como los temporales; b) sumarlos | **a)** Nadie los usa, y sumarlos cambiaría el comportamiento al reemplazar (0011, punto 3) |
| Cómo llega a cada servicio | a) Autoconfiguración; b) `new` en cada `SeguridadConfig`; c) un método que configure todo | **b)** Cada servicio ve toda su seguridad en un archivo, no se tocan los `.imports` de B y no hay riesgo de romper los `@WebMvcTest` (el problema de la 0004). El fragmento exacto está en la 0011, punto 5, y el test de commons lo usa tal cual |
| 401 de token vencido o inválido | a) Registrar el entry point solo en `exceptionHandling`; b) también en `oauth2ResourceServer` | **b)** El token inválido lo corta el filtro del Bearer, que usa el entry point de `oauth2ResourceServer`. Con a), ese 401 saldría sin cuerpo (0011, punto 5) |
| `ObjectMapper` | a) `new ObjectMapper()`; b) el de Spring, por constructor | **b)** Sin la configuración de Spring, `codigo` queda anidado en `properties` (documento 03 de B, sección 15; `ProblemasTest`) |
| `detail` del 401 | a) El del Gateway; b) uno nuevo | **a)** El 401 es igual lo corte el Gateway o el servicio (0011, punto 4) |
| `detail` del 403 | a) El del manejador de B; b) el del Gateway | **a)** Dentro de un servicio, el 403 del filtro y el de `@PreAuthorize` son idénticos. Un test lo compara (0011, punto 4) |
| Encabezado del 401 | a) `WWW-Authenticate: Bearer`; b) con el detalle del error | **a)** Lo pide el estándar de Bearer (RFC 6750), igual que el Gateway |
| Versión | a) 1.1.0 solo en commons; b) 1.1.0 en commons y en los dos servicios, en un commit aparte | **b)** Así `develop` no queda sin compilar en un clon limpio. B y D revisan ese commit (0011, punto 7) |

**Consecuencias:**

- Hasta que B y D conecten las piezas nuevas, sus servicios siguen con el conversor temporal y con el 401 sin cuerpo. Compilan contra 1.1.0, pero no la usan todavía.
- Si un servicio registra `RespuestasSeguridad` solo en `exceptionHandling`, el 401 de un token vencido sale sin ProblemDetail. Por eso el fragmento de la 0011 va completo.

## 5. Estructura de archivos

| Archivo | Nuevo o modificado | Responsabilidad |
|---|---|---|
| `club-commons/src/main/java/.../commons/seguridad/Roles.java` | Nuevo | Nombres de los cinco roles del realm y el prefijo `ROLE_` |
| `club-commons/src/main/java/.../commons/seguridad/RolesRealmConverter.java` | Nuevo | Convierte el JWT de Keycloak en la autenticación de Spring: `realm_access.roles` → `ROLE_*`, nombre = `sub` |
| `club-commons/src/main/java/.../commons/seguridad/RespuestasSeguridad.java` | Nuevo | 401 `NO_AUTENTICADO` y 403 `PROHIBIDO` del filtro, con el ProblemDetail del Anexo A.4 |
| `club-commons/src/test/java/.../commons/seguridad/RolesTest.java` | Nuevo | Nombres de los roles y prefijo que espera `hasRole` |
| `club-commons/src/test/java/.../commons/seguridad/RolesRealmConverterTest.java` | Nuevo | El conversor con un `Jwt` armado a mano |
| `club-commons/src/test/java/.../commons/seguridad/RespuestasSeguridadTest.java` | Nuevo | El JSON literal del 401 y del 403, sin contexto de Spring |
| `club-commons/src/test/java/.../commons/seguridad/servicioprueba/` (`AplicacionSeguridadPrueba`, `SeguridadDePrueba`, `ControladorSeguridadPrueba`, `SeguridadEnServicioTest`) | Nuevos | Un servicio de prueba con la `SeguridadConfig` de la 0011 (punto 5), probado por el camino real del filtro |
| `club-commons/pom.xml` (de B) | Modificado, una línea | `<version>` 1.0.1 → 1.1.0 |
| `ms-equipamiento/pom.xml` (de B) y `ms-observaciones/pom.xml` (de D) | Modificados, una línea cada uno | `club-commons.version` 1.0.1 → 1.1.0 |
| `docs/decisiones/0011-commons-seguridad.md` | Nuevo | Lo que el plan no definía (0011) |
| `docs/integrantes/a/02-commons-seguridad.md` | Nuevo | Este documento |

Los `...` abrevian `ar/edu/utn/frc/club`. No cambió ningún archivo de `error/`, `tiempo/`, los `.imports`, las `SeguridadConfig` ni los conversores temporales de los servicios.

## 6. Explicación del código

**`Roles`**
- **Qué es:** una clase `final` con constructor privado (nadie la instancia ni la extiende) y seis constantes `String`: `SOCIO`, `INSTRUCTOR`, `COMISION`, `VISITANTE`, `SERVICIO` y `PREFIJO = "ROLE_"`.
- **Por qué existe:** el plan 2.2 y el dominio §10 piden los nombres de los roles en un solo lugar.
- **Quién la usa:** el conversor (`PREFIJO`) y, en los servicios, el código Java y los tests que miran roles (0011, punto 2). En `@PreAuthorize` el rol se escribe como texto, por legibilidad.

**`RolesRealmConverter`**
- **Qué es:** implementa `Converter<Jwt, AbstractAuthenticationToken>`, la interfaz que Spring Security pide para "convertir un token ya validado en una autenticación". El método `convert` arma un `JwtAuthenticationToken` con tres cosas:
  - el token completo, para que el servicio pueda leer otros claims;
  - las autoridades: cada elemento de `realm_access.roles` con `ROLE_` adelante, sin cambiarlo;
  - el nombre: `jwt.getSubject()`, el `sub`.
- **Cómo lee los roles:** `realmAccess.get("roles") instanceof Collection<?> roles` comprueba que el claim exista y sea una lista, y le pone nombre en la misma línea. Si falta, la lista de autoridades queda vacía: la persona está autenticada, pero ningún `hasRole` la deja pasar.
- **Por qué existe:** Spring, por defecto (`JwtGrantedAuthoritiesConverter`), arma las autoridades desde el claim `scope` (`SCOPE_openid`...). Keycloak pone los roles del realm en `realm_access.roles`. Sin el conversor, ningún `hasRole('SOCIO')` funciona (plan 9.2).
- **Quién la llama:** Spring, en cada pedido, después de validar la firma, el emisor y el vencimiento del token. Cada servicio la registra con `jwtAuthenticationConverter(new RolesRealmConverter())`.
- **Diferencia con los temporales de B y D:** es el mismo código. La única diferencia es que usa `Roles.PREFIJO` en lugar del texto `"ROLE_"`. Así, el reemplazo no cambia el comportamiento.

**`RespuestasSeguridad`**
- **Qué es:** implementa dos interfaces de Spring Security.
  - `commence` (de `AuthenticationEntryPoint`): Spring la llama cuando "no sabe quién sos": no hay token, o es inválido. Pone `WWW-Authenticate: Bearer` y escribe el 401 `NO_AUTENTICADO`.
  - `handle` (de `AccessDeniedHandler`): Spring la llama cuando "sabe quién sos, pero no podés". Escribe el 403 `PROHIBIDO`.
- **`escribir`:** pone el estado, el `Content-Type: application/problem+json` y los bytes que arma `objectMapper.writeValueAsBytes(problema)`. El error se arma con `Problemas.crear(...)` y `CodigosError` de B, así `type`, `title` y `codigo` salen de un solo lugar.
- **Por qué se escriben los bytes a mano:** el filtro corre antes de Spring MVC, que es el que convierte objetos en JSON en los controllers.
- **Por qué el `ObjectMapper` de Spring, recibido por constructor:** sin la configuración de Spring, `codigo` quedaría anidado en `properties` (documento 03 de B, sección 15).
- **El mensaje de la excepción no va a la respuesta.** Por ejemplo, "Jwt expired at…" es un detalle interno.
- **Los textos:** el `detail` del 401 es el del Gateway, y el del 403 es el del manejador de B (0011, punto 4). Están en constantes package-private (`DETALLE_NO_AUTENTICADO`, `DETALLE_PROHIBIDO`).
- **Quién la llama:** los filtros de Spring Security de cada servicio, que la reciben en `exceptionHandling` y en `oauth2ResourceServer` (sección 7).

**El servicio de prueba (`seguridad/servicioprueba/`, solo en los tests)**
- `AplicacionSeguridadPrueba` hace de aplicación de un servicio, igual que `AplicacionDePrueba` de B. Está en un paquete propio, así cada test encuentra la suya.
- `SeguridadDePrueba` es la `SeguridadConfig` de un servicio con el fragmento de la 0011 (punto 5), tal cual. Además tiene una regla por URL (`/prueba/instructor-por-url` exige INSTRUCTOR) que existe solo para poder probar el 403 del filtro.
- `ControladorSeguridadPrueba` tiene un endpoint con `@PreAuthorize("hasRole('SOCIO')")` que devuelve el nombre de la autenticación, y el endpoint de la regla por URL.

## 7. Flujo de ejecución

Un pedido a un servicio que ya conectó estas piezas (B y D lo hacen después de este MR):

```mermaid
sequenceDiagram
  participant C as Cliente (vía Gateway)
  participant B as BearerTokenAuthenticationFilter
  participant D as JwtDecoder
  participant R as RolesRealmConverter
  participant A as AuthorizationFilter
  participant M as Controller con @PreAuthorize
  participant H as ManejadorGlobalErrores (B)
  participant S as RespuestasSeguridad
  C->>B: GET /api/... (Authorization: Bearer ...)
  alt sin encabezado Authorization
    B->>A: sigue sin autenticación
    A->>S: anyRequest().authenticated() rechaza → commence (entry point de exceptionHandling)
    S-->>C: 401 NO_AUTENTICADO
  else encabezado mal formado
    B->>S: commence (entry point de oauth2ResourceServer)
    S-->>C: 401 NO_AUTENTICADO
  else con token
    B->>D: decode(token): firma, emisor, vencimiento
    alt firma inválida o vencido
      D-->>B: BadJwtException / JwtValidationException
      B->>S: commence (entry point de oauth2ResourceServer)
      S-->>C: 401 NO_AUTENTICADO
    else válido
      B->>R: convert(jwt) → ROLE_*, nombre = sub
      B->>A: autenticado
      A->>M: pasa la regla de URL
      alt hasRole no se cumple
        M->>H: AccessDeniedException dentro del controller
        H-->>C: 403 PROHIBIDO (mismo cuerpo que el del filtro)
      else se cumple
        M-->>C: 2xx
      end
    end
  end
```

### Por qué `RespuestasSeguridad` se registra en dos lugares

**En corto.** Spring puede responder 401 por dos caminos: el pedido trae un token que no sirve (lo corta el filtro del Bearer) o no trae token (lo rechaza la regla de autorización). Por eso `RespuestasSeguridad` se registra en los dos. La línea de `oauth2ResourceServer` es necesaria. La de `exceptionHandling` hoy no cambia nada, porque el resource server ya registra el mismo objeto como predeterminado, pero se deja para no depender de ese detalle interno de Spring (0011). Los 403 de `@PreAuthorize` no pasan por acá: los escribe el manejador global de commons (0004).

**Los dos lugares y qué cubre cada uno.** Hay dos caminos distintos por los que Spring Security puede responder 401, y cada uno usa su propio entry point:

| Lugar en la `SeguridadConfig` | Qué pedidos cubre | Test de commons |
|---|---|---|
| `oauth2ResourceServer(...).authenticationEntryPoint(respuestas)` | El pedido trae `Authorization: Bearer ...`, pero el token no sirve: mal formado, con firma inválida o vencido. Lo corta el filtro del Bearer, antes de la regla de autorización | `conEncabezadoMalFormadoResponde401ConProblemDetail`, `conFirmaInvalidaResponde401ConProblemDetail`, `conTokenVencidoResponde401ConProblemDetail` |
| `exceptionHandling(...).authenticationEntryPoint(respuestas)` | El pedido no trae token y la ruta exige autenticación: lo rechaza `anyRequest().authenticated()` | `sinTokenResponde401ConProblemDetail` |

**Lo que se comprobó al hacer ms-socios** (documento 03, secciones 4.5 y 13). Su `SeguridadConfig` tiene el mismo fragmento de la 0011, y ahí se sacó cada línea a propósito:

- **Sin la línea de `oauth2ResourceServer`:** el token mal formado sale con el 401 por defecto de Spring: sin cuerpo y con `error_description` en `WWW-Authenticate`, que muestra un detalle interno. El test del token mal formado falla. **Esta línea es necesaria.** La de `exceptionHandling` no puede reemplazarla: el filtro del Bearer responde el 401 por su cuenta, así que el pedido nunca llega al manejo de excepciones donde está registrado ese entry point.
- **Sin la línea de `exceptionHandling`:** no falla ningún test, y el pedido sin token sigue saliendo con el ProblemDetail. El motivo está en el código de Spring Security 6.5.11:
  - al configurarse, `OAuth2ResourceServerConfigurer` registra su entry point (el nuestro, `respuestas`) como *predeterminado* de `exceptionHandling` (`registerDefaultEntryPoint`, que llama a `defaultAuthenticationEntryPointFor`);
  - cuando nadie le dio a `exceptionHandling` un entry point explícito, `ExceptionHandlingConfigurer.createDefaultEntryPoint` usa ese predeterminado para todos los pedidos, si es el único.

  **Hoy esta línea es redundante.**
- **Por qué se deja igual:** la decisión 0011 (punto 5) pide registrar `RespuestasSeguridad` en los dos lugares para no depender de cómo Spring combina sus valores por defecto. Si un servicio sumara otro configurador que registra su propio predeterminado (por ejemplo, `httpBasic()` o `formLogin()`), habría más de uno, y `createDefaultEntryPoint` armaría un `DelegatingAuthenticationEntryPoint` que elige según el pedido. Con la línea explícita, el 401 sin token no depende de eso. Este caso no está probado: es lo que muestra el código de `createDefaultEntryPoint` cuando hay más de un predeterminado.

El resource server hace lo mismo con el manejador del 403 (`registerDefaultAccessDeniedHandler`). Ningún test muestra cuál de los dos registros responde el 403 de una regla por URL. Como los dos son el mismo objeto (`respuestas`), la respuesta es la misma.

**Quién escribe cada respuesta:**

| Respuesta | Quién la escribe | Dónde se prueba |
|---|---|---|
| 401 sin token | `RespuestasSeguridad.commence`, por `exceptionHandling` | `sinTokenResponde401ConProblemDetail` |
| 401 con token mal formado, firma inválida o vencido | `RespuestasSeguridad.commence`, por `oauth2ResourceServer` | Los tres tests de 401 con token |
| 403 de una regla por URL con rol | `RespuestasSeguridad.handle`: el pedido nunca llega al controller | `unaReglaPorUrlRespondeEl403DelFiltroConProblemDetail`; en `el403DelFiltroEsIgualAlDePreAuthorize`, `getResolvedException()` es `null`, porque ningún `@ExceptionHandler` intervino |
| 403 de `@PreAuthorize` | `ManejadorGlobalErrores` (B), **no** `RespuestasSeguridad`: la `AccessDeniedException` ocurre dentro del controller y la resuelve un `@ExceptionHandler`. En los `@WebMvcTest` existe gracias a la decisión 0004 | `el403DelFiltroEsIgualAlDePreAuthorize`: comprueba que el manejador está en el contexto y que resolvió la `AccessDeniedException` |

Los dos 403 tienen el mismo cuerpo salvo `instance`, y el mismo test lo compara. El 403 del filtro aparece solo con una regla por URL con rol: hoy ninguna `SeguridadConfig` la tiene (0011, punto 6). Esa regla existe solo en `SeguridadDePrueba`.

**Un token inválido da 401 también en una ruta pública.** Se comprobó a mano en ms-socios (documento 03, sección 13, filas 7 y 8):
- `/actuator/health` sin encabezado responde 200 `UP`;
- con `Authorization: Bearer basura` responde 401 `NO_AUTENTICADO`, con `instance: /actuator/health`.

Es el comportamiento normal de Spring Security: el filtro del Bearer, el primer paso del diagrama, intenta autenticar todo pedido que trae el encabezado, antes de la regla de autorización. Si el token no sirve, responde 401 y el `permitAll` no llega a evaluarse. Un pedido sin encabezado, como el healthcheck del compose, no se ve afectado. Este caso **no tiene test automático**, ni en commons ni en ms-socios.

## 8. Interacciones

- **No hace llamadas de red.** Las clases de commons no hablan con Keycloak ni con otro servicio.
- **Keycloak, de forma indirecta:** el conversor lee los claims `sub` y `realm_access.roles`, que pone Keycloak con los scopes `basic` y `roles` (documento 01, sección 6). La firma la valida el `JwtDecoder` de cada servicio con las claves de `jwk-set-uri`. Eso es configuración de cada dueña y no cambió.
- **Con commons (B):** `RespuestasSeguridad` usa `Problemas` y `CodigosError`. El 403 de `@PreAuthorize` lo sigue respondiendo `ManejadorGlobalErrores`.
- **Con el Gateway (C):** ninguna en código: el Gateway no usa commons, y C escribe su respuesta a mano en su `RespuestasSeguridad` (`api-gateway/src/main/java/ar/edu/utn/frc/club/gateway/config/RespuestasSeguridad.java`).
  - **El 401 coincide** en `type` (`.../errores/no-autenticado`, líneas 22, 33 y 46), `title` ("No autenticado"), `status`, `detail` ("Se requiere un token válido para acceder a este recurso", línea 34), `codigo` (`NO_AUTENTICADO`), `instance` (la ruta del pedido, línea 50), `Content-Type: application/problem+json` (línea 61) y `WWW-Authenticate: Bearer` (línea 32).
  - **El 403 coincide** en `type` (`.../errores/prohibido`), `title` ("Acceso prohibido"), `status` y `codigo` (`PROHIBIDO`), pero **no en el `detail`**: "No tenés permiso para acceder a este recurso" (línea 40).

## 9. Persistencia

No aplica: commons no tiene entidades ni base de datos (y su pom prohíbe JPA).

## 10. Validaciones y reglas

No implementa reglas R1–R20. Lo que se valida:

| Qué | Dónde | Resultado |
|---|---|---|
| Que haya token | La regla `authenticated()` de cada servicio | 401 por `RespuestasSeguridad.commence` |
| Firma, emisor y vencimiento | El `JwtDecoder` de cada servicio | 401 por `RespuestasSeguridad.commence` |
| Qué roles tiene la persona | `RolesRealmConverter.convert` | Autoridades `ROLE_*` |
| Si el rol alcanza | `@PreAuthorize` de cada endpoint (cada dueña) | 403 por el manejador de B, o por `RespuestasSeguridad.handle` si es una regla de URL |

## 11. Manejo de errores

| Caso | Quién responde | HTTP y `codigo` |
|---|---|---|
| Sin token | `RespuestasSeguridad.commence` | 401 `NO_AUTENTICADO` |
| Encabezado mal formado (`Bearer token con espacios`) | `RespuestasSeguridad.commence` | 401 `NO_AUTENTICADO` |
| Firma inválida | `RespuestasSeguridad.commence` | 401 `NO_AUTENTICADO` |
| Token vencido | `RespuestasSeguridad.commence` | 401 `NO_AUTENTICADO` |
| Rol insuficiente en `@PreAuthorize` | `ManejadorGlobalErrores` (B) | 403 `PROHIBIDO` |
| Rol insuficiente en una regla por URL | `RespuestasSeguridad.handle` | 403 `PROHIBIDO` |

El 401, con `Content-Type: application/problem+json` y `WWW-Authenticate: Bearer`:

```json
{
  "type": "https://club-astronomico.local/errores/no-autenticado",
  "title": "No autenticado",
  "status": 401,
  "detail": "Se requiere un token válido para acceder a este recurso",
  "instance": "/api/socios/ping",
  "codigo": "NO_AUTENTICADO"
}
```

El 403 (igual en los dos casos, salvo `instance`):

```json
{
  "type": "https://club-astronomico.local/errores/prohibido",
  "title": "Acceso prohibido",
  "status": 403,
  "detail": "No tiene permiso para realizar esta operación",
  "instance": "/api/socios/ping",
  "codigo": "PROHIBIDO"
}
```

## 12. Seguridad

- **Roles:** los cinco del realm se convierten en `ROLE_SOCIO`, `ROLE_INSTRUCTOR`, `ROLE_COMISION`, `ROLE_VISITANTE` y `ROLE_SERVICIO`. `offline_access`, `uma_authorization` y `default-roles-club` también reciben `ROLE_`, pero ningún `@PreAuthorize` los usa (0007, punto 7).
- **Sin `SCOPE_*`:** el conversor no las agrega, así que un permiso nunca depende del claim `scope`.
- **Propiedad (R15):** el nombre de la autenticación es el `sub`. D (reservas) y A (inscripciones) lo comparan con el dueño.
- **Token de servicio:** trae solo SERVICIO (0007, punto 3), así que con el conversor solo tiene `ROLE_SERVICIO`.
- **Sin filtrar información:** el 401 no dice por qué falló el token (vencido, firma, formato). El mensaje de la excepción no sale en la respuesta.
- **Defensa en profundidad:** el Gateway valida el token al entrar, y cada servicio lo vuelve a validar con estas mismas piezas (dominio §9).

## 13. Pruebas

Todo corre con `cd club-commons && ./mvnw test`: **88 tests, 0 fallas**. De esos, 21 son de esta tarea y 67 son los de B, que siguen pasando.

| Test | Qué prueba |
|---|---|
| `RolesTest` (2) | Los cinco nombres coinciden con el realm. `hasRole` de Spring reconoce `PREFIJO + rol` (`AuthorityAuthorizationManager`) |
| `RolesRealmConverterTest` (9) | Con un `Jwt` armado a mano: `ROLE_` sin cambiar el rol ni filtrar los de Keycloak; token de servicio con solo `ROLE_SERVICIO`; nombre = `sub`; guarda el token y queda autenticada; ignora `scope`; sin `realm_access`, sin `roles` o con la lista vacía no hay roles; con el token convertido, `hasRole('SOCIO')` pasa y `hasRole('INSTRUCTOR')` no |
| `RespuestasSeguridadTest` (3) | El JSON literal del 401 (con `WWW-Authenticate: Bearer`) y del 403 (sin ese encabezado), comparado en modo estricto. El mensaje de la excepción no llega a la respuesta |
| `SeguridadEnServicioTest` (7) | `@WebMvcTest` con el servicio de prueba, por el camino real: filtro → `JwtDecoder` simulado → conversor → `@PreAuthorize`. Los cuatro 401 (sin token, firma inválida, vencido, mal formado) con el cuerpo literal; SOCIO → 200 con el `sub`; el 403 de la regla por URL con el cuerpo literal; el 403 del filtro igual al de `@PreAuthorize` |

En el último test, para que compare dos clases distintas y no `RespuestasSeguridad` consigo misma, se comprueba además:
- que `ManejadorGlobalErrores` está en el contexto: llega al `@WebMvcTest` por la línea de B en `AutoConfigureWebMvc.imports`, decisión 0004;
- que fue él quien resolvió la excepción de `@PreAuthorize` (`getResolvedException()`), mientras que el pedido que cortó el filtro nunca llegó a Spring MVC.

**Integración con la versión 1.1.0** (paso 4 de esta tarea):

| Comando | Resultado |
|---|---|
| `./scripts/build-all.sh` | Commons 1.1.0 instalado en el `.m2`; api-gateway, ms-equipamiento y ms-observaciones empaquetados (ms-socios todavía no tenía `pom.xml` al momento del MR !15; se agregó en el MR !16, ver documento 03) |
| `cd ms-equipamiento && ./mvnw test` | 131 tests, 0 fallas |
| `cd ms-observaciones && ./mvnw test` | 255 tests, 0 fallas, incluido `ConversorConectadoTest` |
| `./mvnw dependency:tree -Dincludes=ar.edu.utn.frc.club:club-commons` | `club-commons:jar:1.1.0:compile` en los dos servicios |

**No probado:**
- **Las piezas conectadas en un servicio real.** ms-equipamiento y ms-observaciones compilan contra 1.1.0, pero siguen con su conversor temporal y su 401 sin cuerpo hasta que B y D apliquen el fragmento de la 0011.
- **Un token real de Keycloak** pasando por estas clases. Los tests usan un `Jwt` armado a mano y un `JwtDecoder` simulado. La forma del token es la que se comprobó en el documento 01, sección 13.
- **ms-socios:** todavía no existía al momento del MR !15. Se agregó en el MR !16 (ver documento 03).
- **Qué pasa si el servicio no puede bajar las claves de Keycloak** (`jwk-set-uri` caído). Ver la sección 17.

## 14. Configuración

- **Versión:** `ar.edu.utn.frc.club:club-commons:1.1.0`.
- **Dependencias:** ninguna nueva. Commons ya tenía, de B, `spring-boot-starter-oauth2-resource-server` y `spring-boot-starter-web` con scope `provided`, y `spring-security-test` para los tests. Spring Boot 3.5.16 trae Spring Security 6.5.11.
- **Sin parámetros ni variables de entorno:** commons no lee `application.yml`.
- **Sin autoconfiguración:** las clases no son beans. Cada servicio las crea en su `SeguridadConfig` con el fragmento de la 0011, punto 5 (`new RespuestasSeguridad(objectMapper)` y `new RolesRealmConverter()`).
- **Comandos:**

  ```bash
  cd club-commons && ./mvnw test   # tests de commons
  ./scripts/build-all.sh           # instala commons 1.1.0 y empaqueta los servicios
  ```

- **Después de traer `develop`** con esta versión, cada integrante corre `./scripts/build-all.sh` (o `cd club-commons && ./mvnw clean install`). Si no, los servicios no encuentran `club-commons:1.1.0` en su `.m2`.

## 15. Integración con el resto

**Ofrece (club-commons 1.1.0):**
- `Roles`, `RolesRealmConverter` y `RespuestasSeguridad`, en `ar.edu.utn.frc.club.commons.seguridad`. Son firmas públicas: cambiarlas requiere acuerdo (plan 6.4).
- El fragmento de `SeguridadConfig` de la 0011, punto 5, probado en `SeguridadEnServicioTest`.

**Consume:** `Problemas` y `CodigosError` (B, `error/`).

**Qué tiene que hacer cada una:**
- **B (ms-equipamiento) y D (ms-observaciones):**
  - aplicar el fragmento de la 0011 en su `SeguridadConfig`: el `import` del `RolesRealmConverter` de commons, `ObjectMapper` como parámetro del método `@Bean`, y `RespuestasSeguridad` en `exceptionHandling` **y** en `oauth2ResourceServer`;
  - borrar su `config/RolesRealmConverter` y su `RolesRealmConverterTest`;
  - opcional: agregar `$.codigo == "NO_AUTENTICADO"` a sus tests de 401;
  - D: `ConversorConectadoTest` tiene que seguir pasando.
- **C (Gateway):** nada obligatorio. Puede alinear el `detail` de su 403 ("No tenés permiso para acceder a este recurso", `RespuestasSeguridad.java`, línea 40) con el de los servicios.
- **A (ms-socios):** usa commons 1.1.0 y el fragmento desde el principio.
- **Las cuatro:** `./scripts/build-all.sh` después de traer `develop`.

**No le corresponde:** las `SeguridadConfig` de cada servicio, borrar los conversores temporales, el `@PreAuthorize` de cada endpoint (cada dueña), la matriz de autorización fila por fila (otra tarea de A) y el Gateway.

## 16. Relación con el enunciado

Se citan el enunciado preliminar de la cátedra (2026-10-05), que no está en el repositorio, y la tabla "Requisito de la cátedra" del dominio v4, §12, que lo resume:

- **"Keycloak, OIDC, JWT, Spring Security y roles"** (enunciado, "Identidad, autenticación y autorización", pág. 6; dominio §12): el conversor hace que los roles de Keycloak funcionen con `@PreAuthorize`, y el `sub` queda disponible para la autorización por propiedad.
- **"APIs REST con validación y errores coherentes"** (enunciado, "APIs REST y documentación", pág. 7: códigos de respuesta coherentes y comunicar adecuadamente las situaciones de error; dominio §12, que dice "401/403 seguridad … todos con ProblemDetail"): el 401 y el 403 que corta el filtro salen con el mismo ProblemDetail que el resto de los errores, igual en los tres servicios. El 401 del Gateway tiene el mismo cuerpo; su 403, otro `detail` (sección 17).
- **"JAR común usado por al menos 2 servicios"** (enunciado, "Componente común reutilizable", pág. 6; dominio §12): el conversor y las constantes de roles son dos de las cuatro cosas que el dominio pone en el JAR (§10). ms-equipamiento y ms-observaciones ya compilan contra 1.1.0.
- **Pregunta de práctica del plan 9.2:** "¿Por qué `hasRole('SOCIO')` no funciona sin el conversor de commons?".

## 17. Limitaciones y pendientes

- **Integración pendiente.** El criterio de A en el plan 3 ("con `docker compose up` desde cero... los tres servicios autorizan con `hasRole`") se cumple cuando B y D conecten las piezas. Al momento del MR !15 tampoco existía ms-socios: se agregó en el MR !16 y ya responde el 401 con ProblemDetail (ver documento 03). Hasta que B y D las conecten, los 401 del filtro de ms-equipamiento y ms-observaciones siguen sin cuerpo.
- **Claves de Keycloak inaccesibles: no probado.** Si un servicio no puede bajar las claves por `jwk-set-uri`, el error no es de "token inválido" y no se sabe con certeza qué responde el servicio. El resultado depende de cómo cada servicio trate `/error`, que también pasa por la seguridad (`anyRequest().authenticated()`). Si el equipo quiere un comportamiento definido, va en una decisión aparte.
- **El texto del 403 está repetido** en `RespuestasSeguridad` y en el manejador de B, porque la constante de B es package-private. Lo protege `el403DelFiltroEsIgualAlDePreAuthorize`: si una de las dos cambia el texto, el test falla.
- **El 403 del Gateway tiene otro texto** ("No tenés permiso..."). A.4 no fija el `detail`, y en la práctica ese 403 no ocurre, porque el Gateway no tiene reglas por rol.
- **Un error de tipeo en `@PreAuthorize`** (por ejemplo, `hasRole('SOSIO')`) no lo detecta el compilador. Lo detectan los tests de la matriz de autorización, que son otra tarea de A.
- **La regla por URL de `SeguridadDePrueba`** existe solo en el test. En ms-observaciones, la decisión 0005 (punto 10) pide autorizar solo con `@PreAuthorize`. En ms-equipamiento, hoy tampoco hay reglas por URL con rol.
- **Ningún test detecta que falte la línea de `exceptionHandling`:** hoy es redundante (sección 7). Se deja por la decisión 0011, punto 5.
- **No hay pipeline de CI** (`.gitlab-ci.yml` no existe). Si C lo agrega como el ejemplo del plan 6.5, instala commons antes de compilar los servicios y funciona con 1.1.0.
- **La decisión 0011 está "propuesta"** hasta que el equipo la acepte con este MR. B y D son revisoras del commit de versión.
