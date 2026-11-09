# 11 · Seguridad de ms-equipamiento con club-commons
Autora: Milagros Cerutti (B) · MR: pendiente (revisora: A, por el anillo; se menciona a D porque se basa en su D.1 y toca dos tests de ms-observaciones) · Estado: implementado, probado con tests y verificado con el stack normal · Rama: `fix/b-equipamiento-seguridad-commons` · Decisiones: aplica la `docs/decisiones/0011-commons-seguridad.md` (punto 5) y resuelve la `docs/decisiones/0003-equipamiento.md` (punto 6) · Modelo: `docs/integrantes/d/08-obs-seguridad-commons.md` (D.1) · No hay una decisión nueva

## 1. Objetivo funcional

Que ms-equipamiento rechace a quien no presenta un token válido con el mismo mensaje de error que el resto del sistema. Hoy, un pedido sin token, o con un token vencido o mal formado, recibe un 401 sin cuerpo: el cliente sabe que falló, pero no recibe el `codigo` `NO_AUTENTICADO` ni el texto que dan el Gateway, ms-socios y ms-observaciones. Con esta tarea, ms-equipamiento responde igual que los otros dos servicios.

Además se borra el conversor de roles propio que ms-equipamiento usaba mientras no existía el de commons. Así los tres servicios leen los roles de Keycloak con la misma clase.

En el cuestionario de la cátedra (pregunta 10) dijimos que todos los 401 y 403 responden con ProblemDetail. ms-equipamiento era el único servicio que todavía no lo cumplía.

## 2. Relación con el dominio

- **Dominio §9 (seguridad con Keycloak):** cada microservicio vuelve a validar el JWT (defensa en profundidad) y autoriza por rol con `@PreAuthorize`. Esta tarea no cambia qué rol puede hacer cada cosa: la matriz de §9 y los roles de A.5 y A.3 para equipos quedan igual (INSTRUCTOR para el ABM, mantenimiento y reparación; SOCIO, INSTRUCTOR y COMISION para consultar; SERVICIO para las acciones internas). Cambia cómo se leen los roles del token y qué responde el servicio cuando corta el pedido.
- **Dominio §10 (componente común):** el conversor de roles y las respuestas 401 y 403 son de commons, para que los tres servicios respondan igual.
- **Anexo A.4 del plan:** el 401 es `NO_AUTENTICADO` y el 403 es `PROHIBIDO`, los dos con ProblemDetail.
- No toca ningún proceso (A–D) ni ninguna regla R1–R20: vale para todos los endpoints de ms-equipamiento por igual, públicos (`/api/equipos/**`) e internos (`/internal/equipos/**`).

## 3. Responsabilidad arquitectónica

- **ms-equipamiento es de B** (plan 2.6 y 3), y `config/SeguridadConfig` es su única configuración de seguridad. El cambio va ahí y vale para todos sus endpoints.
- **`club-commons/seguridad/` es de A** (plan 2.6). `RolesRealmConverter` y `RespuestasSeguridad` se usan tal como están en commons 1.1.1, la versión que ya pide el `pom.xml` de ms-equipamiento (decisión 0022).
- **El manejador global de errores es mío** (`club-commons/error/`). Responde el 403 de `@PreAuthorize`, y esta tarea no lo cambia.
- **`config/RolesRealmConverter` y su test son míos** (decisión 0003, punto 6): los borro yo.
- **Los dos tests de ms-observaciones que se tocan son míos:** `cierre/CierreControllerTest` (documento 06) y `reasignacion/EventoEquipoControllerTest` (documento 07). D los dejó anotados en la sección 17 de su documento 08.

**Qué no le corresponde a esta tarea:**
- cambiar commons ni el Gateway;
- el test de C en ms-observaciones (`CatalogoControllerTest`), que también verifica el 401 solo por el estado;
- el README y el plan, que son de D: lo que haya que cambiar queda en la sección 17;
- los documentos 04, 05, 06 y 07, que dicen que el 401 de ms-equipamiento sale sin ProblemDetail o que el conversor es temporal. Describen el servicio cuando se escribieron y no se modifican: este documento deja constancia de que el pendiente queda resuelto.

## 4. Decisiones de diseño

Se sigue la tarea D.1 de D en ms-observaciones, punto por punto. No hace falta una decisión nueva: es el fragmento de la 0011, punto 5.

### 4.1 Verificaciones previas

| Qué había que mirar | Resultado | Consecuencia |
|---|---|---|
| Versión de commons en el `pom.xml` | `club-commons.version` 1.1.1, que ya trae `RolesRealmConverter` y `RespuestasSeguridad` | No cambia el pom |
| `SeguridadConfig` actual | Rutas públicas del plan 2.2, CSRF desactivado, `STATELESS`, `@EnableMethodSecurity` y el conversor temporal. Sin `exceptionHandling` ni entry point | Se agrega el fragmento de la 0011, sin tocar lo demás |
| Reglas por URL con rol | Ninguna: todos los roles van con `@PreAuthorize` en cada endpoint | Igual que en ms-observaciones: el `AccessDeniedHandler` se registra, pero hoy ningún pedido llega a él |
| ¿Quién responde hoy el 403 de `@PreAuthorize`? | El manejador global de commons (`PROHIBIDO`). `ConcurrenciaAdvice` tiene la precedencia más alta, pero solo atiende `OptimisticLockingFailureException` y `DataIntegrityViolationException` | El 403 por rol ya sale con ProblemDetail y no cambia. Los tests ya lo verifican (`EquipoControllerTest`, `DanioControllerTest` y `EndpointsInternosTest`) |
| Tests que usan el conversor temporal | Solo `config/RolesRealmConverterTest` | Se borra con la clase |
| ¿Hay un test que pruebe el conversor conectado, como `ConversorConectadoTest` en ms-observaciones? | **No.** `Tokens` arma las autoridades `ROLE_*` a mano y pasa por encima del conversor | Hay que agregarlo (punto 4.2): si no, al borrar `RolesRealmConverterTest` nada probaría que se leen los roles de Keycloak |
| Tests de 401 | `PingControllerTest`, `EquipoControllerTest`, `EndpointsInternosTest` y `ArranqueTest`: verifican solo el estado | Suman `codigo`, y el ping verifica el cuerpo completo |
| Tests antes de empezar (09/11/2026, de a un proyecto) | ms-equipamiento 134 y ms-observaciones 986, 0 fallos. commons 1.1.1 ya estaba en el `.m2` | No hizo falta `build-all.sh` |

### 4.2 Las decisiones principales

| Tema | Alternativas | Elegida y por qué |
|---|---|---|
| Cómo se conecta la seguridad de commons | Autoconfigurar las piezas como beans; un método de commons que arme la cadena | **El fragmento de la decisión 0011, punto 5, copiado tal cual en `SeguridadConfig`, igual que ms-socios y ms-observaciones.** La 0011 descartó las otras dos: esconden qué se configura, y la configuración del servicio deja de verse completa en su archivo |
| Dónde se registra `RespuestasSeguridad` | Solo en `exceptionHandling` | **En `exceptionHandling` y en `oauth2ResourceServer`.** Son dos caminos distintos: el pedido sin token lo rechaza `anyRequest().authenticated()` y responde el entry point de `exceptionHandling`; el token mal formado, vencido o con firma inválida lo corta antes el filtro del Bearer, que usa el de `oauth2ResourceServer`. Sin la segunda línea, ese 401 sale sin cuerpo |
| `ObjectMapper` de `RespuestasSeguridad` | `new ObjectMapper()` | **El de Spring, como parámetro del método `@Bean`.** Con uno nuevo, `codigo` saldría anidado dentro de `properties` y no en la raíz del JSON, como pide A.4 |
| Conversor de roles | Conservar el temporal, que hace lo mismo | **El de commons, y borrar el temporal y su test** (0003, punto 6; 0011, consecuencias). Dos clases iguales con el mismo nombre se pueden separar sin que nadie lo note. El de commons tiene sus propios tests |
| Cómo se comprueba que el conversor quedó conectado | Confiar en los tests de controller | **Un `ConversorConectadoTest` nuevo, igual al de D.** Manda un token con la forma de Keycloak por el camino real (decodificador simulado → conversor → `@PreAuthorize`). Lo corro primero con el conversor temporal, antes del cambio, y tiene que pasar igual después: es la prueba de que el reemplazo quedó bien |
| Rutas públicas | — | **Sin cambios** (plan 2.2) |
| Pruebas del 401 | Una clase nueva | **Completar los tests que ya existen.** El ping verifica el ProblemDetail completo en modo estricto, con y sin token mal formado; los demás 401 suman `codigo`; `ArranqueTest` lo comprueba con la aplicación completa |
| Pruebas del 403 por rol | Agregar tests nuevos | **Los que ya hay alcanzan para `codigo`.** Se suma `application/problem+json` en el `assertProhibido` de `EquipoControllerTest`, para que el formato quede verificado completo, como hizo D |
| Prueba inversa del token mal formado | — | **Comentar temporalmente el `authenticationEntryPoint` de `oauth2ResourceServer`** y comprobar que falla el test del token mal formado. El de sin token no sirve: el resource server registra su entry point como predeterminado, y ese test sigue en verde aunque falte la línea (documento 08 de D, sección 13) |
| Tests de ms-observaciones (pedido de D) | — | `CierreControllerTest.sinTokenEs401` y `EventoEquipoControllerTest.sinTokenEs401` suman `jsonPath("$.codigo").value("NO_AUTENTICADO")`. Sus 403 no cambian: ya tenían cuerpo por el manejador global |

**Quién responde cada 403** (igual que en ms-observaciones):
- **403 de `@PreAuthorize`** (por ejemplo, SOCIO en `POST /api/equipos`): la excepción ocurre dentro del controller y la resuelve el manejador global de commons. Ya salía con ProblemDetail `PROHIBIDO` antes de esta tarea.
- **403 de una regla por URL con rol:** lo respondería `RespuestasSeguridad`. ms-equipamiento no tiene reglas así, así que hoy ese camino no se usa.

**Consecuencias.**
- Lo único que cambia hacia afuera es el cuerpo del 401: ahora lleva el ProblemDetail `NO_AUTENTICADO` y el encabezado `WWW-Authenticate: Bearer`. El estado es el mismo.
- **Por el Gateway no se ve el cambio del 401:** el Gateway rechaza antes el pedido sin token, con su propio ProblemDetail (decisión 0002). El 401 de ms-equipamiento se ve llamándolo directo, con el puerto 8082 del `docker-compose.override.yml` local, o desde la red interna (dominio §9, defensa en profundidad).

## 5. Estructura de archivos

Rutas relativas a `src/` de cada proyecto y a `ar/edu/utn/frc/club/<servicio>/`.

| Archivo | Nuevo, modificado o borrado | Responsabilidad |
|---|---|---|
| ms-equipamiento `main/…/config/SeguridadConfig.java` | Modificado | Cadena de filtros con el conversor y `RespuestasSeguridad` de commons (fragmento de la 0011, punto 5) |
| ms-equipamiento `main/…/config/RolesRealmConverter.java` | **Borrado** | Era el conversor temporal (0003, punto 6) |
| ms-equipamiento `test/…/config/RolesRealmConverterTest.java` | **Borrado** | Era el test del temporal. Lo cubre el `RolesRealmConverterTest` de commons |
| ms-equipamiento `test/…/config/ConversorConectadoTest.java` | Nuevo | El conversor de commons está conectado: token con `realm_access.roles` por el camino real |
| ms-equipamiento `test/…/equipo/PingControllerTest.java` | Modificado | Los dos 401 (sin token y token mal formado) con el ProblemDetail completo |
| ms-equipamiento `test/…/equipo/EquipoControllerTest.java` | Modificado | El 401 verifica `codigo` y que no se llama al servicio; el 403 verifica `application/problem+json` |
| ms-equipamiento `test/…/EndpointsInternosTest.java` | Modificado | El 401 de `/internal/**` verifica `codigo` y que no se llama al servicio |
| ms-equipamiento `test/…/ArranqueTest.java` | Modificado | El 401 del ping verifica `codigo` con la aplicación completa |
| ms-observaciones `test/…/cierre/CierreControllerTest.java` | Modificado | `sinTokenEs401` verifica `codigo` |
| ms-observaciones `test/…/reasignacion/EventoEquipoControllerTest.java` | Modificado | `sinTokenEs401` verifica `codigo` |
| `docs/integrantes/b/11-equipamiento-seguridad-commons.md` | Nuevo | Este documento |

No cambian el `pom.xml` (ya pedía commons 1.1.1), el `application.yml`, commons, el Gateway ni ningún archivo de A, C o D.

## 6. Explicación del código

**`SeguridadConfig.filtroSeguridad(HttpSecurity, ObjectMapper)`.** Spring la llama una vez al arrancar para armar la `SecurityFilterChain`, que atiende cada pedido antes de llegar a un controller. Es igual a la de ms-observaciones (documento 08 de D, sección 6):

- **`ObjectMapper` como parámetro del `@Bean`:** Spring inyecta el suyo. `RespuestasSeguridad` lo necesita para que `codigo` quede en la raíz del JSON.
- **`new RespuestasSeguridad(objectMapper)`:** una sola instancia, registrada en cuatro lugares. Implementa `AuthenticationEntryPoint` (qué responder cuando falta autenticación) y `AccessDeniedHandler` (qué responder cuando el rol no alcanza).
- **`authorizeHttpRequests`:** `permitAll` para el health y Swagger, y `authenticated()` para todo lo demás. Sin reglas por rol: los roles van con `@PreAuthorize`.
- **`exceptionHandling(...)`:** atiende las excepciones de seguridad que salen de la cadena de filtros. Su entry point responde el pedido sin token; su `AccessDeniedHandler`, un 403 que corte la cadena (hoy ninguno, sección 13).
- **`oauth2ResourceServer(...)`:** `jwt(...)` valida el token con el `JwtDecoder` de `application.yml` y lo convierte con `RolesRealmConverter`. Su `authenticationEntryPoint` lo usa el filtro del Bearer cuando el token no se puede leer o validar.

**`RolesRealmConverter` (commons, de A).** Lee `realm_access.roles`, antepone `ROLE_` y devuelve un `JwtAuthenticationToken` cuyo nombre es el `sub`. Ese nombre es el que `DanioController` guarda como `reportadoPor` cuando un INSTRUCTOR reporta un daño (C.8). `ConversorConectadoTest` lo verifica.

**`RespuestasSeguridad` (commons, de A).** `commence(...)` arma el 401 `NO_AUTENTICADO` con `WWW-Authenticate: Bearer`, y `handle(...)` el 403 `PROHIBIDO`. No copia el mensaje de la excepción en la respuesta (sección 12).

**`ConversorConectadoTest`.** Un `@WebMvcTest` con un controller que existe solo en el test (`/prueba/solo-instructor`, `hasRole('INSTRUCTOR')`) y un `JwtDecoder` simulado que devuelve tokens con la forma de Keycloak. El token pasa por el conversor real de `SeguridadConfig`, a diferencia de `Tokens`, que pone las autoridades a mano.

## 7. Flujo de ejecución

Igual que en ms-observaciones (documento 08 de D, sección 7). Los pedidos entran por el Gateway, que ya rechaza el pedido sin token. El diagrama muestra lo que hace ms-equipamiento si el pedido le llega igual: por la red interna, o por el puerto 8082 del override local.

```mermaid
sequenceDiagram
    autonumber
    participant Cli as Cliente
    participant BF as Filtro del Bearer
    participant AZ as authorizeHttpRequests
    participant RS as RespuestasSeguridad (commons)
    participant C as EquipoController
    participant MG as ManejadorGlobalErrores (commons)

    Note over Cli,MG: a) Sin token
    Cli->>BF: GET /api/equipos (sin Authorization)
    BF->>AZ: no hay Bearer: sigue como anónimo
    AZ->>RS: authenticated() rechaza (entry point de exceptionHandling)
    RS-->>Cli: 401 NO_AUTENTICADO + WWW-Authenticate: Bearer

    Note over Cli,MG: b) Token mal formado, vencido o con firma inválida
    Cli->>BF: GET /api/equipos (Bearer basura)
    BF->>BF: JwtDecoder falla
    BF->>RS: entry point de oauth2ResourceServer
    RS-->>Cli: 401 NO_AUTENTICADO + WWW-Authenticate: Bearer

    Note over Cli,MG: c) Token válido, rol insuficiente (SOCIO en POST /api/equipos)
    Cli->>BF: POST /api/equipos (Bearer válido)
    BF->>BF: JwtDecoder valida y RolesRealmConverter da ROLE_SOCIO
    BF->>AZ: autenticado
    AZ->>C: authenticated() pasa
    C->>C: @PreAuthorize("hasRole('INSTRUCTOR')") lanza AccessDeniedException
    C->>MG: la excepción ocurrió dentro del controller
    MG-->>Cli: 403 PROHIBIDO (application/problem+json)
```

En a) y b) el pedido nunca llega al controller: los tests lo verifican con `verify(servicio, never())`.

## 8. Interacciones

| Con | Qué | Si falla |
|---|---|---|
| Keycloak | Nada nuevo: las claves se piden por `jwk-set-uri` (red interna) y `iss` se compara con la URL pública (plan 2.2) | Sin claves, los pedidos con token reciben 401, ahora con ProblemDetail |
| Gateway (C) | No cambia. Valida el JWT primero y responde su propio 401, con el mismo formato (decisión 0002) | — |
| ms-observaciones | Sus llamadas a `/internal/equipos/**` siguen igual: mandan el token de la usuaria o el de servicio (documento 05). Un token vencido ahora recibe 401 con cuerpo, y `EquipamientoClient` lo trata igual que antes, porque mira el estado | — |
| Keycloak, como cliente (`club-servicio`) | El aviso de eventos (`ClienteObservacionesConfig`) no cambia: la seguridad que entra no toca al cliente que sale | — |
| club-commons 1.1.1 | `RolesRealmConverter` y `RespuestasSeguridad` (A), que usan `Problemas` y `CodigosError` (B) | Si el `.m2` no tiene 1.1.1, no compila (sección 14) |

## 9. Persistencia

No aplica: no se tocan entidades, repositorios ni el esquema.

## 10. Validaciones y reglas

No aplica a las reglas R1–R20. La única validación es la del token (firma, emisor y vencimiento), que hace Spring con `application.yml`, igual que antes. Lo que cambia es qué se responde cuando falla.

## 11. Manejo de errores

| Caso | Quién lo responde | HTTP | `codigo` |
|---|---|---|---|
| Sin token | `RespuestasSeguridad` (entry point de `exceptionHandling`) | 401 | `NO_AUTENTICADO` |
| Token mal formado, vencido o con firma inválida | `RespuestasSeguridad` (entry point de `oauth2ResourceServer`) | 401 | `NO_AUTENTICADO` |
| Rol insuficiente en un endpoint con `@PreAuthorize` (por ejemplo, SOCIO en `POST /api/equipos`) | `ManejadorGlobalErrores` de commons | 403 | `PROHIBIDO` (sin cambios) |
| Rol insuficiente en una regla por URL | `RespuestasSeguridad` (`accessDeniedHandler`) | 403 | `PROHIBIDO` (hoy no hay reglas así) |

401, lo verifica `PingControllerTest` en modo estricto:

```http
HTTP/1.1 401
WWW-Authenticate: Bearer
Content-Type: application/problem+json

{
  "type": "https://club-astronomico.local/errores/no-autenticado",
  "title": "No autenticado",
  "status": 401,
  "detail": "Se requiere un token válido para acceder a este recurso",
  "instance": "/api/equipos/ping",
  "codigo": "NO_AUTENTICADO"
}
```

403 de `@PreAuthorize`, con SOCIO en `POST /api/equipos` (`EquipoControllerTest` verifica `application/problem+json` y `codigo`):

```json
{
  "type": "https://club-astronomico.local/errores/prohibido",
  "title": "Acceso prohibido",
  "status": 403,
  "detail": "No tiene permiso para realizar esta operación",
  "instance": "/api/equipos",
  "codigo": "PROHIBIDO"
}
```

## 12. Seguridad

- **Roles:** los de `realm_access.roles`, convertidos a `ROLE_*` por el conversor de commons. Ningún `@PreAuthorize` cambia.
- **Rutas públicas:** sin cambios (plan 2.2).
- **Endpoints internos:** sin cambios. `/internal/equipos/**` sigue exigiendo el JWT aunque el Gateway no lo enrute; las acciones del sistema (horas y daño en un cierre) siguen con `hasRole('SERVICIO')`. Sin token, ahora responden 401 con ProblemDetail (`EndpointsInternosTest`).
- **Lo que mejora:** con la respuesta por defecto de Spring, un token mal formado devolvía en `WWW-Authenticate` el motivo interno del fallo (`error_description="An error occurred while attempting to decode the Jwt: Malformed token"`, visto en la prueba inversa de la sección 13). `RespuestasSeguridad` responde solo `Bearer` y un `detail` fijo.
- **Una sola `SecurityFilterChain`** en el servicio.

## 13. Pruebas

**Cómo se corre:** `cd ms-equipamiento && ./mvnw test`, y lo mismo en ms-observaciones. Con Docker andando (Testcontainers) y **de a un proyecto**: en paralelo, Testcontainers falla en Windows.

**Resultados:**

| Proyecto | Antes | Después |
|---|---|---|
| ms-equipamiento | 134, 0 fallos | **134, 0 fallos**: −4 de `RolesRealmConverterTest` borrado, +3 de `ConversorConectadoTest` y +1 del token mal formado en `PingControllerTest` |
| ms-observaciones | 986, 0 fallos | **986, 0 fallos.** La misma cantidad: solo se sumó una verificación a dos tests existentes |

**Tests de ms-equipamiento que verifican la tarea:**

| Test | Qué verifica |
|---|---|
| `PingControllerTest.sinTokenResponde401ConProblemDetail` | 401, `WWW-Authenticate: Bearer`, `application/problem+json` y el JSON completo de `NO_AUTENTICADO`, en modo estricto |
| `PingControllerTest.conUnTokenMalFormadoResponde401ConProblemDetail` | Lo mismo, con `Bearer basura`: lo corta el filtro del Bearer. No usa la red |
| `EquipoControllerTest.sinTokenEs401` y `EndpointsInternosTest.sinTokenEs401AunqueSeaInterno` | 401 con `codigo`, y el servicio no se llama |
| `EquipoControllerTest`, los 403 por rol (por ejemplo, SOCIO, COMISION y VISITANTE en `POST /api/equipos`) | 403 con `application/problem+json` y `PROHIBIDO`. **Ya pasaba antes:** lo responde el manejador global. Se sumó el `Content-Type` |
| `DanioControllerTest` y `EndpointsInternosTest`, los 403 por rol | Ya verificaban `PROHIBIDO`, sin cambios |
| `ArranqueTest.pingSinTokenEs401ConProblemDetail` | 401 con `codigo`, con la aplicación completa contra PostgreSQL |
| `ConversorConectadoTest` (3) | INSTRUCTOR en `realm_access` → 200 y el nombre es el `sub`; solo VISITANTE → 403 `PROHIBIDO`; sin `realm_access` → 403 |

**`ConversorConectadoTest` antes y después.** Lo escribí y lo corrí **antes** de cambiar `SeguridadConfig`, con el conversor temporal: 3 de 3. Después del cambio, con el de commons: 3 de 3, sin tocar el test. Es la prueba de que el reemplazo quedó bien.

**Prueba inversa 1: el token mal formado (09/11/2026).** En `SeguridadConfig` comenté solo `.authenticationEntryPoint(respuestas)` dentro de `oauth2ResourceServer` y corrí `PingControllerTest`:
- **Falló `conUnTokenMalFormadoResponde401ConProblemDetail`** (1 de 3). El estado siguió en 401, pero el encabezado era el de Spring por defecto: `WWW-Authenticate: Bearer error="invalid_token", error_description="An error occurred while attempting to decode the Jwt: Malformed token", error_uri="https://tools.ietf.org/html/rfc6750#section-3.1"`, cuando el test espera solo `Bearer`. El test cortó en esa verificación, así que no llegó a mirar el cuerpo.
- Los otros dos siguieron en verde, **incluido el de sin token:** con la línea comentada, ese pedido igual sale con ProblemDetail, por el entry point de `exceptionHandling` (y por el predeterminado que registra el resource server). Por eso el de sin token no sirve para detectar este cambio, como dice el documento 08 de D.
- Volví a dejar la línea y corrí la suite completa.

**Prueba inversa 2: el conversor (09/11/2026).** Cambié `.jwt(j -> j.jwtAuthenticationConverter(new RolesRealmConverter()))` por `.jwt(j -> { })`, que usa el conversor por defecto de Spring (solo lee `scope`). **Falló `conInstructorEnRealmAccessResponde200ConElSub`:** esperaba 200 y dio 403. Los otros dos esperan 403 y siguieron pasando, como corresponde. Volví a dejar la línea.

**¿Algún 403 de ms-equipamiento pasa por los filtros?** No. `authorizeHttpRequests` tiene solo `permitAll` y `authenticated()`, sin reglas por rol; CSRF está desactivado; todos los roles se controlan con `@PreAuthorize`. Todo 403 por rol nace dentro de un controller y lo responde el manejador global de commons. El `AccessDeniedHandler` de `RespuestasSeguridad` queda registrado para que, si algún día se agrega una regla por URL con rol, su 403 salga con el mismo ProblemDetail. Hoy ningún pedido llega a él, así que no tiene test en ms-equipamiento: lo prueba commons (`SeguridadEnServicioTest.unaReglaPorUrlRespondeEl403DelFiltroConProblemDetail` y `el403DelFiltroEsIgualAlDePreAuthorize`).

**Verificación con el stack normal (09/11/2026).** `docker compose up --build -d` (sin el demo, con el `docker-compose.override.yml` local que publica el 8082), token de `socio.pleno` con PKCE contra `club-web`:

| # | Pedido | Quién responde | Respuesta |
|---|---|---|---|
| 1 | Gateway, sin token: `GET /api/equipos` | El Gateway (no reenvía) | 401, `WWW-Authenticate: Bearer`, `application/problem+json`, `"codigo":"NO_AUTENTICADO"` |
| 2 | Gateway, token de SOCIO: `POST /api/equipos` | ms-equipamiento, a través del Gateway (`@PreAuthorize` → manejador global) | 403, `application/problem+json`, `"codigo":"PROHIBIDO"`, `"instance":"/api/equipos"` |
| 3 | Directo al 8082, sin token: `GET /api/equipos` | ms-equipamiento (`RespuestasSeguridad`) | 401, `WWW-Authenticate: Bearer`, `application/problem+json`, `"codigo":"NO_AUTENTICADO"` |
| 4 | Directo al 8082, `Bearer basura` | ms-equipamiento (entry point de `oauth2ResourceServer`) | Igual que el 3: 401 con ProblemDetail y `WWW-Authenticate: Bearer`, sin el motivo interno |
| 5 | Directo al 8082, token de SOCIO: `POST /api/equipos` | ms-equipamiento (manejador global) | 403, `"codigo":"PROHIBIDO"` |
| 6 | Directo al 8082, token de SOCIO: `GET /api/equipos/3` (control) | ms-equipamiento | 200: el conversor de commons lee `realm_access.roles` de un token real de Keycloak |

Cuerpo del 3 y del 4, tal como salió:

```json
{"type":"https://club-astronomico.local/errores/no-autenticado","title":"No autenticado","status":401,"detail":"Se requiere un token válido para acceder a este recurso","instance":"/api/equipos","codigo":"NO_AUTENTICADO"}
```

El 401 del Gateway (1) y el de ms-equipamiento (3) son idénticos, byte a byte en el cuerpo.

**Lo que no se probó, o no se puede probar:**
- **Que falte la línea de `exceptionHandling`:** no se puede detectar con estos tests. El resource server registra su entry point como predeterminado, y Spring lo usa para todos los pedidos (documento 03 de A, sección 4.5; documento 08 de D, sección 13).
- **Token vencido o con firma inválida en ms-equipamiento:** toman el mismo camino que el mal formado, que sí está probado, con un test y con el stack. Los dos casos por separado los prueba commons.

## 14. Configuración

- **Dependencias:** ninguna nueva. El `pom.xml` ya pedía `club-commons` 1.1.1 (decisión 0022) y `spring-boot-starter-oauth2-resource-server`.
- **Parámetros, variables y puertos:** ninguno nuevo.
- **Requisito para compilar:** commons 1.1.1 en el `.m2`. Si Maven dice `Could not find artifact ar.edu.utn.frc.club:club-commons:jar:1.1.1`, correr `./scripts/build-all.sh` (plan 6.4). En esta tarea ya estaba.

## 15. Integración con el resto

- **Usa:** `RolesRealmConverter` y `RespuestasSeguridad` de commons (A), tal como están, y el manejador global de commons (B) para el 403 de `@PreAuthorize`.
- **Ofrece:** el mismo 401 y 403 en todos los endpoints de ms-equipamiento, públicos e internos.
- **No cambia ningún contrato:** ni rutas, ni campos, ni códigos de A.4. El 401 pasa a cumplir lo que A.4 ya pedía.
- **Ahora los tres servicios responden igual:** ms-socios desde el principio (documento 03 de A), ms-observaciones desde D.1 (documento 08 de D) y ms-equipamiento con esta tarea. El Gateway, con su propio entry point (decisión 0002).
- **Qué no le corresponde:** commons, el Gateway, el test de C en ms-observaciones y el README y el plan (D).

## 16. Relación con el enunciado

- **Seguridad con Keycloak y defensa en profundidad:** cada microservicio vuelve a validar el JWT y autoriza por rol con `@PreAuthorize` (dominio §9).
- **Componente común (JAR):** el conversor de roles y las respuestas 401 y 403 salen de club-commons, como pide el dominio §10, y no de una copia en cada servicio.
- **APIs REST con errores coherentes:** el 401 de ms-equipamiento también tiene el ProblemDetail de A.4. Es lo que dijimos en la pregunta 10 del cuestionario de la cátedra.

## 17. Limitaciones y pendientes

- **Con esta tarea queda cubierta la parte de B del criterio "ProblemDetail del 401/403 igual en los tres servicios y el Gateway".** ms-equipamiento era el único servicio que respondía el 401 sin cuerpo.
- **Docker Desktop se colgó una vez durante la tarea.** Lancé `docker compose up --build` mientras Testcontainers corría los tests de ms-observaciones. Esa corrida se descartó: sus errores eran de Docker, no del código. Con Docker reiniciado, la suite de ms-observaciones se corrió sola (986, 0 fallos) y recién después se levantó el stack. **Nunca correr tests con Testcontainers y `docker compose` al mismo tiempo**, ni dos proyectos con Testcontainers en paralelo.
- **Documentos 04, 05, 06 y 07: no se tocan.** Dicen que el 401 de ms-equipamiento sale sin ProblemDetail o que el conversor es temporal. Describen el servicio cuando se escribieron; este documento deja constancia de que el pendiente queda resuelto. La decisión 0003 (punto 6) queda resuelta por esta tarea.
- **Test de C en ms-observaciones:** `catalogo/CatalogoControllerTest.losTresRolesConsultanYElVisitanteNo` verifica el 401 solo por el estado. Puede sumar la misma línea (documento 08 de D, sección 17).
- **La línea de `exceptionHandling` no tiene un test que la proteja** (sección 13). Si alguien la borra, todo sigue en verde mientras el resource server sea el único configurador con entry point.
- **El `AccessDeniedHandler` de `RespuestasSeguridad` hoy no atiende ningún pedido** en ms-equipamiento (sección 13). Queda registrado para que una futura regla por URL responda igual.
- **Para el README (es de D): no hay nada desactualizado.** Revisé el README de `develop` (09/11/2026): no dice en ningún lado que el 401 de ms-equipamiento salga sin ProblemDetail ni menciona el conversor temporal. Si D quiere, puede sumar en la sección donde está `curl.exe -i http://localhost:8080/api/reservas/ping` una línea para ver el 401 del propio servicio, con el override local: `curl.exe -i http://localhost:8082/api/equipos/ping  # 401 de ms-equipamiento, con "codigo":"NO_AUTENTICADO"`.
- **Para el plan (es de D): no hay nada que cambiar.** La sección 2.2 ya describe esta configuración ("Respuestas 401 y 403"), y la 10.1 no tiene una fila propia para este criterio. Si el equipo lleva el criterio en otro lado, la parte de ms-equipamiento queda hecha al fusionar.
