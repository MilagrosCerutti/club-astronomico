# 0011 · club-commons 1.1.0: paquete `seguridad/`

Propone: Trinidad Sivoff (A) · Fecha: 31/10/2026 · Estado: propuesta (se acepta con el MR de club-commons 1.1.0; B y D revisan el punto 7 y los avisos que les tocan)

## Contexto

El plan v2 pide que `club-commons/seguridad/` (A) tenga las constantes de los roles, el conversor de `realm_access.roles` a `ROLE_*`, y un `AuthenticationEntryPoint` y un `AccessDeniedHandler` que escriban el mismo ProblemDetail (`NO_AUTENTICADO`, `PROHIBIDO`) (2.2 y tabla de A en 3; dominio v4, §10). Ya están decididos:

- el formato del error y la clase que lo arma (`Problemas`, decisión 0002);
- que se escribe con el `ObjectMapper` de Spring (documento 03 de B, sección 15);
- que el conversor solo antepone `ROLE_` (decisión 0007, punto 7);
- que commons sube a 1.1.0 al agregar `seguridad/` (decisión 0004).

Quedan sin definir:

- los nombres de las clases;
- cómo se usan las constantes en `@PreAuthorize`;
- cómo recibe cada servicio el conversor, el entry point y el handler;
- el `detail` del 401 y del 403;
- cómo se cubre el 401 de un token vencido o inválido, y no solo el de un pedido sin token;
- qué pasa con los `pom.xml` de los servicios al subir la versión.

## Decisión

1. **Nombres.** Todo va en `ar.edu.utn.frc.club.commons.seguridad`:
   - `Roles`: las constantes;
   - `RolesRealmConverter`: el conversor. Lleva el mismo nombre que los temporales de ms-equipamiento y ms-observaciones (decisiones 0003, punto 6, y 0005, punto 2), así el reemplazo es cambiar el `import` y borrar la clase temporal;
   - `RespuestasSeguridad`: implementa `AuthenticationEntryPoint` y `AccessDeniedHandler`. Es el mismo nombre y la misma forma que la clase del Gateway (C), que es la versión reactiva.

   Al publicarse, son firmas públicas de commons: cambiarlas requiere acuerdo (plan 6.4).

2. **Constantes de roles.**
   - `Roles` es una clase `final` con constructor privado, como `CodigosError`. Tiene `SOCIO`, `INSTRUCTOR`, `COMISION`, `VISITANTE` y `SERVICIO`, cada una con su nombre en Keycloak (`"SOCIO"`...), y `PREFIJO = "ROLE_"`.
   - En `@PreAuthorize` el rol se sigue escribiendo como texto: `@PreAuthorize("hasRole('SOCIO')")`. Las constantes son de compilación y se podrían concatenar (`"hasRole('" + Roles.SOCIO + "')"`) o usar desde SpEL con `T(...)`, pero las dos formas son difíciles de leer, sobre todo con `hasAnyRole` de varios roles. Una constante por expresión necesitaría una por cada combinación de roles de la matriz. Se elige el texto por legibilidad.
   - Las constantes son para el código Java que mira roles: tests (`new SimpleGrantedAuthority(Roles.PREFIJO + Roles.SOCIO)`) y controles a mano. Por ejemplo, "un SOCIO ve solo sus reservas" o "`asistio: false` solo lo envía INSTRUCTOR" (C.3).
   - Un error de tipeo en una anotación no lo detecta la constante: lo detectan los tests de la matriz de permisos (plan 3, tareas compartidas, A).

3. **Comportamiento del conversor**, el mismo que el de los temporales, para que ningún servicio cambie de comportamiento al reemplazarlo:
   - devuelve un `JwtAuthenticationToken` cuyo nombre es el `sub`;
   - a cada rol de `realm_access.roles` le antepone `ROLE_`, sin pasarlo a mayúsculas: `SOCIO` → `ROLE_SOCIO`;
   - `offline_access`, `uma_authorization` y `default-roles-club` se convierten igual (0007, punto 7). No se filtran, porque ningún `@PreAuthorize` los usa, y una lista de exclusión habría que mantenerla cada vez que Keycloak agregue un rol;
   - sin `realm_access`, o sin `roles` adentro, no hay roles;
   - no agrega las autoridades `SCOPE_*` del claim `scope`, que nadie usa.

4. **401 y 403 de `RespuestasSeguridad`.**
   - Arma el error con `Problemas.crear(...)` y `CodigosError` (B), así `type`, `title` y `codigo` son los de la decisión 0002.
   - Lo escribe con el `ObjectMapper` de Spring, recibido por constructor, y `Content-Type: application/problem+json`.
   - Textos y encabezados:

   | | `detail` | Además |
   |---|---|---|
   | 401 `NO_AUTENTICADO` | "Se requiere un token válido para acceder a este recurso" (el mismo del Gateway) | `WWW-Authenticate: Bearer` (RFC 6750, igual que el Gateway) |
   | 403 `PROHIBIDO` | "No tiene permiso para realizar esta operación" (el mismo del manejador global de B) | — |

   El texto del 403 se repite porque la constante de B es *package-private*. Un test compara el 403 del filtro con el de `@PreAuthorize`: si alguien cambia uno de los dos, falla.

5. **Sin autoconfiguración: cada servicio crea las piezas en su `SeguridadConfig`** y registra `RespuestasSeguridad` en dos lugares:

   ```java
   @Bean
   public SecurityFilterChain filtroSeguridad(HttpSecurity http, ObjectMapper objectMapper) throws Exception {
       RespuestasSeguridad respuestas = new RespuestasSeguridad(objectMapper);
       http
               // ... lo que ya tiene cada servicio (csrf, stateless, rutas públicas) ...
               .exceptionHandling(e -> e
                       .authenticationEntryPoint(respuestas)
                       .accessDeniedHandler(respuestas))
               .oauth2ResourceServer(o -> o
                       .jwt(j -> j.jwtAuthenticationConverter(new RolesRealmConverter()))
                       .authenticationEntryPoint(respuestas)
                       .accessDeniedHandler(respuestas));
       return http.build();
   }
   ```

   - **Pedido sin token:** lo rechaza la regla `anyRequest().authenticated()`, y responde el entry point de `exceptionHandling`.
   - **Token vencido, con firma inválida o con el encabezado mal formado:** lo corta antes el filtro que lee el Bearer (`BearerTokenAuthenticationFilter`), que usa el entry point de `oauth2ResourceServer`. Si no se lo cambia, Spring responde 401 sin cuerpo.
   - Registrarlo en los dos lugares no depende de cómo Spring combina sus valores por defecto. Lo mismo vale para el 403.
   - El test integrado de commons usa este mismo fragmento y prueba cada caso por separado.

6. **Quién responde cada error dentro de un servicio.**
   - El 401 siempre lo responde `RespuestasSeguridad`.
   - El 403 de `@PreAuthorize` lo responde el manejador global de B: la excepción ocurre dentro del controller (documento 03 de B, sección 4).
   - El 403 del filtro (`RespuestasSeguridad`) aparece solo si un servicio agrega reglas por URL con rol. Hoy las `SeguridadConfig` de ms-equipamiento y ms-observaciones no tienen ninguna (en ms-observaciones, además, la decisión 0005, punto 10, pide autorizar solo con `@PreAuthorize`), pero queda cubierto con el mismo cuerpo.

7. **Versión 1.1.0 y los `pom.xml` de los servicios en el mismo MR.**
   - Commons pasa de 1.0.1 a 1.1.0, porque agrega clases públicas (0004).
   - `build-all.sh` instala solo la versión actual de commons (0004, punto 1). Si los servicios siguieran pidiendo 1.0.1, en un clon limpio no compilarían hasta que B y D los actualizaran.
   - Por eso, en un commit aparte de este MR, A cambia solo la versión: `<version>` de `club-commons/pom.xml` (B) y la propiedad `club-commons.version` de `ms-equipamiento/pom.xml` (B) y `ms-observaciones/pom.xml` (D).
   - B y D son revisoras de ese commit.
   - No se toca ninguna otra línea de sus archivos.

## Alternativas

- **Constantes con la expresión entera** (`@PreAuthorize(Roles.ES_SOCIO)`): cada combinación de roles de la matriz necesitaría su propia constante, y nadie las pidió (punto 2).
- **Un enum de roles:** no se puede usar en el valor de una anotación (punto 2).
- **Pasar los roles a mayúsculas o filtrar los de Keycloak:** cambia el comportamiento de los conversores actuales y contradice la 0007, punto 7 (punto 3).
- **Dos clases para el 401 y el 403:** más archivos para lo mismo, y distinto del Gateway (punto 1).
- **Autoconfigurar las piezas como beans:** hay que agregar líneas en los dos `.imports` de B. Si falta la de `AutoConfigureWebMvc.imports`, los `@WebMvcTest` que importan `SeguridadConfig` no arrancan (el mismo problema que resolvió la 0004). Además la configuración de cada servicio dejaría de verse completa en su archivo (punto 5).
- **Un método de commons que configure toda la cadena:** es una línea por servicio, pero esconde qué se configura, y cuesta explicarlo y modificarlo (punto 5).
- **Registrar el entry point solo en `exceptionHandling`:** el 401 de un token vencido o inválido saldría sin ProblemDetail (punto 5).
- **Subir solo commons y que B y D actualicen después:** `develop` quedaría sin compilar en un clon limpio hasta entonces (punto 7).

## Consecuencias

- **B (ms-equipamiento) y D (ms-observaciones):**
  - aplican el fragmento del punto 5 en su `SeguridadConfig`;
  - borran su `config/RolesRealmConverter` y su `RolesRealmConverterTest`;
  - pueden agregar `$.codigo == "NO_AUTENTICADO"` a sus tests de 401;
  - en ms-observaciones, `ConversorConectadoTest` tiene que seguir pasando (0005);
  - revisan el commit de versión (punto 7).
- **C (Gateway):** no cambia nada, porque el 401 ya coincide. Puede alinear el `detail` de su 403 con el del punto 4.
- **A (ms-socios):** usa commons 1.1.0 y el fragmento del punto 5 desde el principio.
- **Las cuatro:** después de fusionar, corren `./scripts/build-all.sh` (plan 6.4).
