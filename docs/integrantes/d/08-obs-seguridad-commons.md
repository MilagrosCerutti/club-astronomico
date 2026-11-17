# 08 · Seguridad de ms-observaciones con club-commons
Autora: Valentina Bolaño (D) · MR: !50 · Revisora: C (revisión en anillo, plan 6.5) · Estado: probado (969 tests de ms-observaciones en verde, ninguno salteado; sin prueba de punta a punta, sección 13) · Rama: `fix/d-obs-seguridad-commons` · Decisiones: aplica la `docs/decisiones/0011-commons-seguridad.md` (punto 5) y resuelve la `docs/decisiones/0005-esqueleto-ms-observaciones.md` (punto 2) · Menciona: 0002, 0003 (punto 6) y 0004 · No hay una decisión nueva

## 1. Objetivo funcional

Que ms-observaciones rechace a quien no presenta un token válido con el mismo mensaje de error que el resto del sistema. Hoy, un pedido sin token o con un token vencido o mal formado recibe un 401 sin cuerpo: el cliente sabe que falló, pero no recibe el `codigo` `NO_AUTENTICADO` ni el texto que dan el Gateway y ms-socios. Con esta tarea, ms-observaciones responde igual que ms-socios.

Además se borra el conversor de roles propio que ms-observaciones usaba mientras no existía el de commons. Así los tres servicios leen los roles de Keycloak con la misma clase.

## 2. Relación con el dominio

- **Dominio §9 (seguridad con Keycloak):** cada microservicio vuelve a validar el JWT (defensa en profundidad) y autoriza por rol con `@PreAuthorize`. Esta tarea no cambia qué rol puede hacer cada cosa (la matriz de §9 queda igual). Cambia cómo se leen los roles del token y qué responde el servicio cuando corta el pedido.
- **Dominio §10 (componente común):** el conversor de roles y las respuestas 401 y 403 son de commons, para que los tres servicios respondan igual.
- **Anexo A.4 del plan:** el 401 es `NO_AUTENTICADO` y el 403 es `PROHIBIDO`, los dos con ProblemDetail.
- No toca ningún proceso (A–D) ni ninguna regla R1–R20: vale para todos los endpoints de ms-observaciones por igual.

## 3. Responsabilidad arquitectónica

- **`config/SeguridadConfig` es de D** (plan 2.6) y es la única configuración de seguridad de ms-observaciones (decisión 0005, punto 10). Por eso el cambio va acá y vale también para los endpoints de A, B y C dentro del servicio, sin tocar su código.
- **`club-commons/seguridad/` es de A** (plan 2.6). `RolesRealmConverter` y `RespuestasSeguridad` se usan tal como están en commons 1.1.1, que es la versión que ya pide el `pom.xml` de ms-observaciones.
- **El manejador global de errores es de B** (`club-commons/error/`). Responde el 403 de `@PreAuthorize` y esta tarea no lo cambia.
- **`config/RolesRealmConverter` y su test son de D** (decisión 0005, punto 2): los borro yo.

**Qué no le corresponde a esta tarea:**
- cambiar commons;
- cambiar los tests de B y de C que verifican solo el estado del 401 (sección 17);
- ms-equipamiento, que tiene el mismo pendiente y es de B;
- el README, que actualizo en la tarea D.4;
- los documentos 01, 03 y 04, que dicen que el 401 sale sin ProblemDetail. Describen el estado del servicio cuando se escribieron y no se modifican: este documento deja constancia de que ese pendiente queda resuelto.

## 4. Decisiones de diseño

| Tema | Alternativas | Elegida y por qué |
|---|---|---|
| Cómo se conecta la seguridad de commons | a) Que commons autoconfigure las piezas como beans; b) un método de commons que arme la cadena entera | **El fragmento de la decisión 0011, punto 5, copiado tal cual en `SeguridadConfig`, igual que en ms-socios.** a) y b) las descartó la 0011: esconden qué se configura, y la configuración del servicio deja de verse completa en su archivo. Con a), además, los `@WebMvcTest` que importan `SeguridadConfig` dependen de que commons registre bien sus `.imports` (el problema de la decisión 0004) |
| Dónde se registra `RespuestasSeguridad` | Solo en `exceptionHandling` | **En `exceptionHandling` y en `oauth2ResourceServer`.** Son dos caminos distintos dentro de Spring Security: el pedido sin token lo rechaza `anyRequest().authenticated()` y responde el entry point de `exceptionHandling`. El token mal formado, vencido o con firma inválida lo corta antes el filtro del Bearer, que usa el de `oauth2ResourceServer`. Sin esa segunda línea, el 401 de un token inválido saldría sin cuerpo. Hoy la primera es redundante, porque el resource server registra su entry point como predeterminado (A lo comprobó, documento 03 de A, sección 4.5), pero se deja para no depender de ese comportamiento por defecto |
| `ObjectMapper` de `RespuestasSeguridad` | `new ObjectMapper()` | **El de Spring, recibido como parámetro del método `@Bean`.** Con uno nuevo, `codigo` saldría anidado dentro de `properties` y no en la raíz del JSON como pide A.4 |
| Conversor de roles | Conservar el temporal, que hace lo mismo | **El de commons, y borrar el temporal y su test** (decisión 0005, punto 2; 0011, consecuencias). Dos clases iguales con el mismo nombre se podrían separar sin que nadie lo note. El de commons ya tiene sus tests (`RolesRealmConverterTest` de commons) |
| Cómo se comprueba que el reemplazo quedó bien | Confiar en los tests de controller | **`ConversorConectadoTest` tiene que seguir pasando sin cambios en su código.** Los tests de controller arman el usuario con `jwt().authorities(...)` y no pasan por el conversor. Este manda un token con la forma de Keycloak por el camino real (decodificador simulado → conversor → `@PreAuthorize`). Si `SeguridadConfig` no usara el conversor de commons, el caso de SOCIO daría 403 y fallaría |
| Rutas públicas | — | **Sin cambios:** `permitAll` solo para `/actuator/health`, `/actuator/health/**`, `/v3/api-docs/**`, `/swagger-ui/**` y `/swagger-ui.html` (plan 2.2); todo lo demás exige token. CSRF desactivado, sesión `STATELESS` y `@EnableMethodSecurity`, igual que antes |
| Reglas por URL con rol | Agregar alguna para que actúe el 403 de `RespuestasSeguridad` | **Ninguna.** En ms-observaciones se autoriza solo con `@PreAuthorize` en cada endpoint (decisión 0005, punto 10). Se registra igual el `AccessDeniedHandler`, como pide la 0011: si algún día se agrega una regla por URL, su 403 ya sale con ProblemDetail |
| Pruebas del 401 y del 403 | Una clase de test nueva | **Completar los tests que ya existen** (`PingControllerTest`, `ReservaControllerTest` y `ArranqueTest`, todos de D) en lugar de duplicar casos. El ping verifica el ProblemDetail completo, igual que en ms-socios; los 401 de reservas suman `codigo`; `ArranqueTest` lo comprueba con la aplicación completa y no solo con un `@WebMvcTest` |

**Quién responde cada 403.** Esta tarea no cambia el 403 que se ve hoy en ms-observaciones, y conviene tenerlo claro:

- **403 de `@PreAuthorize`** (por ejemplo, VISITANTE en `POST /api/reservas`): la excepción ocurre dentro del controller, así que la resuelve el manejador global de B (`ManejadorGlobalErrores`, en commons). Ya salía con ProblemDetail `PROHIBIDO` antes de esta tarea (decisión 0011, punto 6).
- **403 de una regla por URL con rol:** lo corta el filtro antes del controller y lo responde `RespuestasSeguridad`. En ms-observaciones no hay ninguna regla así (decisión 0005, punto 10), por lo que este camino hoy no se usa.
- Los dos cuerpos son iguales salvo `instance`: lo prueba `SeguridadEnServicioTest` en commons.

**Consecuencias.**
- Lo único que cambia hacia afuera es el cuerpo del 401: ahora lleva el ProblemDetail `NO_AUTENTICADO` y el encabezado `WWW-Authenticate: Bearer`. El estado es el mismo, así que ningún test que verifica solo el estado deja de pasar.
- Los tests de B y de C que verifican solo el estado del 401 pueden sumar `codigo` cuando quieran (sección 17).

## 5. Estructura de archivos

Rutas relativas a `ms-observaciones/src/` y a `ar/edu/utn/frc/club/observaciones/`.

| Archivo | Nuevo, modificado o borrado | Responsabilidad |
|---|---|---|
| `main/…/config/SeguridadConfig.java` | Modificado | Cadena de filtros del servicio, con el conversor y `RespuestasSeguridad` de commons (fragmento de la 0011, punto 5) |
| `main/…/config/RolesRealmConverter.java` | **Borrado** | Era el conversor temporal (0005, punto 2) |
| `test/…/config/RolesRealmConverterTest.java` | **Borrado** | Era el test del conversor temporal. Lo cubre el `RolesRealmConverterTest` de commons |
| `test/…/config/ConversorConectadoTest.java` | Modificado (solo el javadoc) | Prueba que el conversor de commons está conectado. Su código no cambió |
| `test/…/reserva/PingControllerTest.java` | Modificado | Los dos 401 verifican el ProblemDetail completo |
| `test/…/reserva/ReservaControllerTest.java` | Modificado | Los cinco 401 verifican `codigo`; el 403 por rol verifica `application/problem+json` |
| `test/…/ArranqueTest.java` | Modificado | El 401 del ping verifica `codigo` con la aplicación completa |
| `docs/integrantes/d/08-obs-seguridad-commons.md` | Nuevo | Este documento |
| `docs/decisiones/0005-esqueleto-ms-observaciones.md` | Modificado (una línea del encabezado) | Deja constancia de que el punto 2 quedó resuelto |

No cambian el `pom.xml` (ya pedía commons 1.1.1), el `application.yml`, commons ni ningún archivo de A, B o C.

Commits de la rama, uno por paso: `docs(obs-reserva)` secciones 1 a 4 → `fix(obs-reserva)` `SeguridadConfig` → `refactor(obs-reserva)` borrado del conversor temporal → `test(obs-reserva)` ProblemDetail del 401 y del 403 → `docs(obs-reserva)` este documento completo.

## 6. Explicación del código

**`SeguridadConfig.filtroSeguridad(HttpSecurity, ObjectMapper)`.** Spring la llama una vez al arrancar para armar la `SecurityFilterChain`, que después atiende cada pedido antes de llegar a un controller.

- **`ObjectMapper` como parámetro del `@Bean`:** Spring inyecta el suyo, el mismo que usan los controllers. `RespuestasSeguridad` lo necesita para que `codigo` quede en la raíz del JSON. Con un `new ObjectMapper()` saldría dentro de `properties`.
- **`new RespuestasSeguridad(objectMapper)`:** se crea una sola instancia y se usa en los cuatro lugares. Implementa las dos interfaces de Spring: `AuthenticationEntryPoint` (qué responder cuando falta autenticación) y `AccessDeniedHandler` (qué responder cuando el rol no alcanza).
- **`authorizeHttpRequests`:** `permitAll` para el health y Swagger; `authenticated()` para todo lo demás. No hay reglas por rol: los roles se controlan con `@PreAuthorize` en cada endpoint (0005, punto 10).
- **`exceptionHandling(...)`:** atiende las excepciones de seguridad que se producen cuando ya se pasaron los filtros de autenticación. El caso típico es un pedido sin token, que llega anónimo a `authenticated()`.
- **`oauth2ResourceServer(...)`:**
  - `jwt(...)` valida el token (firma, emisor y vencimiento) con el `JwtDecoder` que Spring arma desde `application.yml`, y lo convierte con `RolesRealmConverter`;
  - `authenticationEntryPoint` lo usa el filtro del Bearer (`BearerTokenAuthenticationFilter`) cuando el token no se puede leer o validar;
  - `accessDeniedHandler` lo usa el resource server para los 403 del filtro.

**`RolesRealmConverter` (commons, de A).** Spring lo llama por cada pedido con un token válido. Lee `realm_access.roles` y antepone `ROLE_` a cada rol, así `@PreAuthorize("hasRole('SOCIO')")` funciona. Devuelve un `JwtAuthenticationToken` cuyo nombre es el `sub`, que es lo que los controllers de reservas comparan con el dueño (R15). Hace lo mismo que el temporal que se borró (0011, punto 3).

**`RespuestasSeguridad` (commons, de A).** `commence(...)` arma el 401 con `Problemas.crear(...)` y `CodigosError.NO_AUTENTICADO`, y agrega `WWW-Authenticate: Bearer`. `handle(...)` arma el 403 con `PROHIBIDO`. Escribe `application/problem+json` en UTF-8. **No copia el mensaje de la excepción en la respuesta:** ese mensaje puede decir, por ejemplo, por qué falló el token. La prueba inversa de la sección 13 muestra que, sin esta clase, Spring sí pone ese detalle en el encabezado.

## 7. Flujo de ejecución

Los pedidos entran por el Gateway, que ya rechaza un pedido sin token o con un token inválido (sección 8). Los diagramas muestran lo que hace ms-observaciones si el pedido le llega igual: por la red interna, o con los puertos del `docker-compose.override.yml`.

```mermaid
sequenceDiagram
    autonumber
    participant Cli as Cliente
    participant BF as Filtro del Bearer
    participant AZ as authorizeHttpRequests
    participant RS as RespuestasSeguridad (commons)
    participant C as ReservaController
    participant MG as ManejadorGlobalErrores (commons)

    Note over Cli,MG: a) Sin token
    Cli->>BF: GET /api/reservas (sin Authorization)
    BF->>AZ: no hay Bearer: sigue como anónimo
    AZ->>RS: authenticated() rechaza (entry point de exceptionHandling)
    RS-->>Cli: 401 NO_AUTENTICADO + WWW-Authenticate: Bearer

    Note over Cli,MG: b) Token mal formado, vencido o con firma inválida
    Cli->>BF: GET /api/reservas (Bearer basura)
    BF->>BF: JwtDecoder falla
    BF->>RS: entry point de oauth2ResourceServer
    RS-->>Cli: 401 NO_AUTENTICADO + WWW-Authenticate: Bearer

    Note over Cli,MG: c) Token válido, rol insuficiente (VISITANTE en POST /api/reservas)
    Cli->>BF: POST /api/reservas (Bearer válido)
    BF->>BF: JwtDecoder valida y RolesRealmConverter da ROLE_VISITANTE
    BF->>AZ: autenticado
    AZ->>C: authenticated() pasa
    C->>C: @PreAuthorize("hasRole('SOCIO')") lanza AccessDeniedException
    C->>MG: la excepción ocurrió dentro del controller
    MG-->>Cli: 403 PROHIBIDO (application/problem+json)
```

- En a) y b), el pedido nunca llega al controller ni a la base.
- En c), `@PreAuthorize` actúa antes de que el método se ejecute: el servicio no se llama (`verifyNoInteractions(servicio)` en `ReservaControllerTest`). Si además el cuerpo es inválido, sale antes un 400, porque Spring valida `@Valid` al armar los argumentos (0015, punto 5).
- **Un 403 de una regla por URL con rol** lo cortaría el filtro y lo respondería `RespuestasSeguridad`. En ms-observaciones no hay ninguna regla así (0005, punto 10), así que hoy ese camino no se usa.

## 8. Interacciones

| Con | Qué | Si falla |
|---|---|---|
| Keycloak | Nada nuevo. Las claves públicas se siguen pidiendo por `jwk-set-uri` (red interna) con el primer token, y `iss` se compara con la URL pública (plan 2.2) | Sin claves, los pedidos con token reciben 401, ahora con ProblemDetail |
| Gateway (C) | No cambia. El Gateway valida el JWT primero y responde su propio 401, con el mismo formato (decisión 0002) | — |
| Otros servicios | Ninguna. Los clientes HTTP de B y A (`TokenInterceptor`, token de servicio) no cambian | — |
| club-commons 1.1.1 | Se usan `RolesRealmConverter` y `RespuestasSeguridad` (A), que a su vez usan `Problemas` y `CodigosError` (B) | Si el `.m2` no tiene 1.1.1, el proyecto no compila (sección 14) |

**Por qué importa aunque el Gateway ya responda el 401.** Los servicios exigen el JWT aunque el Gateway lo haya validado: si alguien llegara a la red interna, no podría operar sin un token válido (dominio §9, zona de confianza). Con este cambio, ese rechazo tiene el mismo formato que el del Gateway.

## 9. Persistencia

No aplica: la tarea no toca entidades, repositorios ni el esquema.

## 10. Validaciones y reglas

No aplica a las reglas R1–R20. La única validación es la del token (firma, emisor y vencimiento), que hace Spring con la configuración de `application.yml`, igual que antes. Lo que cambia es qué se responde cuando falla.

## 11. Manejo de errores

| Caso | Quién lo responde | HTTP | `codigo` |
|---|---|---|---|
| Sin token | `RespuestasSeguridad` (entry point de `exceptionHandling`) | 401 | `NO_AUTENTICADO` |
| Token mal formado, vencido o con firma inválida | `RespuestasSeguridad` (entry point de `oauth2ResourceServer`) | 401 | `NO_AUTENTICADO` |
| Rol insuficiente en un endpoint con `@PreAuthorize` | `ManejadorGlobalErrores` de commons (B) | 403 | `PROHIBIDO` |
| Rol insuficiente en una regla por URL | `RespuestasSeguridad` (`accessDeniedHandler`) | 403 | `PROHIBIDO` (hoy no hay reglas así) |
| Reserva ajena (R15) | El servicio lanza `ProhibidoException` y responde el manejador global | 403 | `PROHIBIDO` (sin cambios) |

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
  "instance": "/api/reservas/ping",
  "codigo": "NO_AUTENTICADO"
}
```

403 de `@PreAuthorize`, con VISITANTE en `POST /api/reservas`. `ReservaControllerTest` verifica el `Content-Type`, `codigo` e `instance`:

```json
{
  "type": "https://club-astronomico.local/errores/prohibido",
  "title": "Acceso prohibido",
  "status": 403,
  "detail": "No tiene permiso para realizar esta operación",
  "instance": "/api/reservas",
  "codigo": "PROHIBIDO"
}
```

El `detail` del 403 es el mismo, lo responda el manejador global o `RespuestasSeguridad`. Lo prueba `SeguridadEnServicioTest.el403DelFiltroEsIgualAlDePreAuthorize`, en commons.

## 12. Seguridad

- **Roles:** los de `realm_access.roles`, convertidos a `ROLE_*` por el conversor de commons. Ningún `@PreAuthorize` cambia: la matriz del dominio §9 y los roles de A.5 quedan como estaban.
- **Propiedad (R15):** sin cambios. El nombre de la autenticación sigue siendo el `sub`, que los servicios comparan con el dueño.
- **Rutas públicas:** sin cambios (plan 2.2).
- **Endpoints internos:** sin cambios. `POST /internal/eventos/equipos-no-operativos` (B) sigue exigiendo `hasRole('SERVICIO')`. Sin token, ahora responde 401 con ProblemDetail: lo da la configuración, que vale para todo el servicio, pero su test (`EventoEquipoControllerTest.sinTokenEs401`, de B) verifica solo el estado (sección 17).
- **Lo que mejora:** con la respuesta por defecto de Spring, un token mal formado devolvía en `WWW-Authenticate` el motivo interno del fallo (`error_description="An error occurred while attempting to decode the Jwt: Malformed token"`, visto en la prueba inversa). `RespuestasSeguridad` responde solo `Bearer` y un `detail` fijo.
- **Una sola `SecurityFilterChain`** en el servicio (0005, punto 10). Esta tarea no agrega otra.

## 13. Pruebas

**Cómo se corre:**

```bash
cd ms-observaciones && ./mvnw clean test        # Windows: .\mvnw.cmd clean test
```

Necesita Docker andando, porque `ArranqueTest` y los tests de persistencia usan PostgreSQL con Testcontainers, y commons 1.1.1 instalado en el `.m2` (sección 14).

**Resultado:** **969 tests, 0 fallas, 0 errores, 0 salteados** (75 clases, 08/11/2026). Antes de la tarea eran 973: los 4 de menos son los del `RolesRealmConverterTest` borrado. No se agregaron tests nuevos: se sumaron verificaciones a los que ya existían.

| Test | Qué verifica ahora |
|---|---|
| `PingControllerTest.sinTokenResponde401ConProblemDetail` | 401, `WWW-Authenticate: Bearer`, `application/problem+json` y el JSON completo de `NO_AUTENTICADO`, comparado en modo estricto (sin campos de más) |
| `PingControllerTest.conUnTokenMalFormadoResponde401ConProblemDetail` | Lo mismo, con `Bearer basura`: lo corta el filtro del Bearer. No usa la red, porque falla al leer el token, antes de pedir las claves |
| `ReservaControllerTest`: los cinco `sinToken…Es401` (crear, listar, consultar, modificar y cancelar) | 401 con `codigo` `NO_AUTENTICADO`, y el servicio no se llama |
| `ReservaControllerTest.conOtroRolCrearEs403` (INSTRUCTOR, COMISION y VISITANTE) | 403 con `application/problem+json`, `codigo` `PROHIBIDO` e `instance`. **Ya pasaba antes de esta tarea:** lo responde el manejador global de B. Se sumó el `Content-Type` para que quede verificado el formato completo |
| `ArranqueTest.pingSinTokenEs401` | 401 con `codigo` `NO_AUTENTICADO`, con la aplicación completa (`@SpringBootTest` contra PostgreSQL) y no solo con un `@WebMvcTest` |
| `ConversorConectadoTest` (3), sin cambios en su código | Token con `realm_access.roles` por el camino real: SOCIO 200, solo VISITANTE 403 `PROHIBIDO`, sin roles 403. Pasó igual con el conversor temporal y con el de commons: es la prueba de que el reemplazo quedó bien |

**Prueba inversa (comprobada a mano, 08/11/2026).** En `SeguridadConfig` comenté solo `.authenticationEntryPoint(respuestas)` dentro de `oauth2ResourceServer` y corrí `PingControllerTest`:

- **Falló `conUnTokenMalFormadoResponde401ConProblemDetail`** (1 de 4). El estado siguió siendo 401, pero la respuesta era la de Spring por defecto:
  - `Content type = null`: sin cuerpo;
  - `WWW-Authenticate: Bearer error="invalid_token", error_description="An error occurred while attempting to decode the Jwt: Malformed token", error_uri="https://tools.ietf.org/html/rfc6750#section-3.1"`, cuando el test espera solo `Bearer`.
- Los otros tres siguieron en verde, incluido el de sin token.
- Después volví a dejar la línea como estaba (`git diff` vacío en `src/main`) y corrí la suite completa.

Conclusión: el test del token mal formado detecta si falta el entry point de `oauth2ResourceServer`. Probar solo el estado, como antes, no lo habría detectado.

**Lo que no se probó, o no se puede probar:**

- **Que falte la línea de `exceptionHandling`. No se puede probar con estos tests.** Si se saca `.authenticationEntryPoint(respuestas)` de `exceptionHandling`, el pedido sin token sigue saliendo con ProblemDetail: el resource server registra su propio entry point como predeterminado de `exceptionHandling`, y cuando es el único predeterminado, Spring lo usa para todos los pedidos. A lo comprobó en ms-socios (documento 03 de A, sección 4.5), y la prueba inversa de acá lo confirma desde el otro lado: con la línea de `oauth2ResourceServer` comentada, el de sin token siguió en verde. La línea se deja igual, como pide la 0011, para no depender de ese comportamiento por defecto.
- **El 403 de `RespuestasSeguridad` en ms-observaciones.** No hay reglas por URL con rol, así que no hay ningún pedido que lo produzca. Lo prueba commons (`SeguridadEnServicioTest.unaReglaPorUrlRespondeEl403DelFiltroConProblemDetail`).
- **Token vencido o con firma inválida en ms-observaciones.** Toman el mismo camino que el mal formado (filtro del Bearer → entry point de `oauth2ResourceServer`), que sí está probado. Los dos casos por separado los prueba commons (`SeguridadEnServicioTest`).
- **De punta a punta, con el compose y un token real de Keycloak:** no se hizo. Por el Gateway no se vería nada nuevo, porque el 401 lo responde el Gateway antes (sección 8). Para verlo en ms-observaciones hay que llamarlo directo con el `docker-compose.override.yml` local, por ejemplo `curl -i http://localhost:8083/api/reservas/ping`.

## 14. Configuración

- **Dependencias:** ninguna nueva. El `pom.xml` ya pedía `club-commons` 1.1.1 (decisión 0022), y `spring-boot-starter-oauth2-resource-server` ya estaba.
- **Parámetros y variables:** ninguno nuevo. `issuer-uri` y `jwk-set-uri` de `application.yml` no cambian.
- **Requisito para compilar:** commons 1.1.1 tiene que estar en el `.m2`. Si Maven dice `Could not find artifact ar.edu.utn.frc.club:club-commons:jar:1.1.1`, falta correr `./scripts/build-all.sh` (plan 6.4), o solo su primer paso: `cd club-commons && ./mvnw clean install`. Pasó en esta tarea: el `.m2` tenía solo la 1.1.0 porque no se había corrido `build-all.sh` después de fusionar la 0022.

## 15. Integración con el resto

- **Usa:** `RolesRealmConverter` y `RespuestasSeguridad` de commons (A), tal como están, y el manejador global de commons (B), que responde el 403 de `@PreAuthorize`.
- **Ofrece:** el mismo 401 y 403 para todos los endpoints de ms-observaciones, también los de A (noches), B (cierre y eventos de equipos) y C (catálogo), sin cambiar su código.
- **No cambia ningún contrato:** ni rutas, ni campos, ni códigos de error de A.4. El 401 pasa a cumplir lo que A.4 ya pedía.
- **Ahora los tres servicios responden igual:** ms-socios lo hace desde el principio (documento 03 de A) y ms-equipamiento todavía no (sección 17).
- **Qué no le corresponde:** cambiar commons, los tests de B y de C, ms-equipamiento y el README (D.4).

## 16. Relación con el enunciado

- **Seguridad con Keycloak y defensa en profundidad:** cada microservicio vuelve a validar el JWT y autoriza por rol con `@PreAuthorize` (dominio §9).
- **Componente común (JAR):** el conversor de roles y las respuestas 401 y 403 salen de club-commons, como pide el dominio §10, y no de una copia en cada servicio.
- **APIs REST con errores coherentes:** con esta tarea, el 401 de ms-observaciones también tiene el ProblemDetail de A.4. Los documentos 03 y 04 decían "con el ProblemDetail de commons salvo el 401".

## 17. Limitaciones y pendientes

- **Documentos 01, 03 y 04: no se tocan.** Dicen que el 401 sale sin ProblemDetail y que el conversor es temporal. Describen el servicio cuando se escribieron: ese pendiente queda resuelto con esta tarea. La decisión 0005 suma en su encabezado una línea que dice que el punto 2 quedó resuelto.
- **README:** lo actualizo en la tarea D.4.
- **ms-equipamiento tiene el mismo pendiente (B).** Sigue con su `config/RolesRealmConverter` temporal y el 401 sin ProblemDetail. Le toca aplicar el mismo fragmento de la 0011, borrar la clase y su test (decisión 0003, punto 6), en su rama `fix/b-equipamiento-seguridad-commons`. La prueba inversa de la sección 13 sirve para comprobar el suyo.
- **Tests de B en ms-observaciones que pueden verificar ahora el cuerpo del 401** (no los toqué; hoy verifican solo el estado, como dicen los documentos 06 y 07 de B):
  - `cierre/CierreControllerTest.sinTokenEs401`;
  - `reasignacion/EventoEquipoControllerTest.sinTokenEs401`.

  Les alcanza con sumar `.andExpect(jsonPath("$.codigo").value("NO_AUTENTICADO"))`. Sus tests de 403 ya tenían cuerpo antes de esta tarea, porque los responde el manejador global.
- **Test de C en ms-observaciones:** `catalogo/CatalogoControllerTest.losTresRolesConsultanYElVisitanteNo` verifica el 401 sin token solo por el estado. Puede sumar la misma línea.
- **La línea de `exceptionHandling` no tiene un test que la proteja** (sección 13). Si alguien la borra, todo sigue en verde mientras el resource server sea el único configurador con entry point.
  - **Resuelto en el [documento 18](18-textos-y-seguridad.md)** (`fix/d-textos-y-seguridad`): `SeguridadConfigTest` suma a propósito un segundo entry point (`httpBasic()`) antes de armar la cadena con `SeguridadConfig`, y falla si se borra la línea. No cubre su `accessDeniedHandler`. El mismo test compara el 403 con el JSON completo.
- **Sin prueba de punta a punta** con el compose y un token real (sección 13).
