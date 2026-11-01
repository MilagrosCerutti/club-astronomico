# 03 · Esqueleto de ms-socios
Autora: Trinidad Sivoff (A) · MR: pendiente · Estado: implementado y probado (15 tests y prueba de punta a punta con Docker Compose desde cero) · Decisiones: las que usa: 0001, 0002, 0003 (punto 5), 0004, 0005 (punto 3), 0011

## 1. Objetivo funcional

ms-socios va a ser el servicio que sabe quién es socio del club: su categoría, si tiene la cuota al día, qué habilitaciones tiene, sus inasistencias y sus suspensiones. Cuando un socio quiera reservar, ms-observaciones le va a preguntar a ms-socios si puede hacerlo.

Esta tarea no implementa nada de eso todavía. Arma el **esqueleto que camina** (plan 8.2, etapa 2):

- el servicio arranca y se conecta a su propio esquema de PostgreSQL (`socios`);
- valida la firma, el emisor y el vencimiento del token de Keycloak como los demás servicios, pero ya con las piezas de commons 1.1.0 (el conversor de roles y las respuestas 401 y 403);
- responde un ping protegido, `GET /api/socios/ping`: con token 200, sin token 401;
- se empaqueta y levanta en Docker Compose junto con el resto, y queda *healthy*.

Sirve para comprobar que el camino funciona antes de escribir la primera regla: el pedido del ping va del Gateway a ms-socios, y el health (`/actuator/health`) confirma que el servicio llega a su esquema. El ping no consulta la base.

## 2. Relación con el dominio

- **Sección 3 (servicios) y sección 4 (datos):** ms-socios es el dueño de la membresía, la cuota, la categoría, las habilitaciones, las inasistencias y las suspensiones. Guarda sus datos en el esquema `socios` (`Socio`, `Habilitacion`, `Inasistencia`, `Suspension`), que esta tarea deja configurado pero vacío.
- **Sección 9 (seguridad):** cada microservicio vuelve a validar el JWT aunque ya lo haya validado el Gateway (defensa en profundidad), y autoriza por rol con `@PreAuthorize`.
- **R1, R3 y el cupo de R2, R4, procesos A y C:** no se implementan acá, llegan con la tarea siguiente. En el proceso A, ms-observaciones le consulta a ms-socios la elegibilidad: R1 (activo, cuota al día, sin suspensión), R3 (habilitación) y el cupo semanal de la categoría. R2 no la aplica ms-socios: solo informa el cupo, y las reservas las cuenta ms-observaciones. Las inasistencias las registra ms-socios cuando ms-observaciones le avisa (en el cierre del proceso C y en la cancelación tardía), y ahí aplica R4 (tres en 90 días suspenden 30 días).
- **Plan 8.2, etapa 2:** "ping protegido (`GET /api/socios/ping` ...): con token 200, sin token 401".

## 3. Responsabilidad arquitectónica

- **Por qué A:** el plan 2.6 le da a A todo `ms-socios/`, y la tabla de A en la sección 3 le asigna el servicio completo.
- **Por qué un servicio aparte:** los datos de los socios tienen su propio esquema y su propio usuario de base, y solo este servicio los lee y escribe (dominio §4; plan 2.7). Los demás los consultan por API.
- **No llama a nadie:** ms-socios no consulta a otros servicios ni a APIs externas. Por eso no necesita el token de servicio, ni Resilience4j, ni caché.
- **Lo que no le corresponde a esta tarea:**
  - el servicio `ms-socios` del `docker-compose.yml`, las variables de `.env.example`, el esquema y el usuario de `01-esquemas.sql` y `build-all.sh`: son de B y ya están hechos;
  - las rutas `/api/socios/**` y `/api/habilitaciones/**` del Gateway: son de C y ya están hechas;
  - el `data.sql` con los socios de la sección 2.8: es de la etapa 4 (plan 8.2) y de la tarea de A en 8.4 (que los `sub` de Keycloak existan como socios), y va con la tarea de socios;
  - las entidades, los endpoints de negocio y los `/internal/**`.

## 4. Decisiones de diseño

No hace falta una decisión nueva: lo que el plan no dice ya está decidido en la 0003 (punto 5), la 0004 (el manejador de errores de commons en los `@WebMvcTest`), la 0005 (punto 3) y la 0011 (punto 5).

### 4.1 Proyecto y dependencias

| Tema | Alternativas | Elegida y por qué |
|---|---|---|
| Versiones | — | Spring Boot 3.5.16 (decisión 0002), Java 21, `groupId` `ar.edu.utn.frc.club`, `artifactId` `ms-socios`, versión `1.0.0`, paquete base `ar.edu.utn.frc.club.socios` (plan 2.1). springdoc 2.8.17 y Maven Wrapper con Maven 3.9.16, los mismos de ms-equipamiento y ms-observaciones |
| commons | — | `club-commons` 1.1.0: trae el conversor de roles y las respuestas 401/403 (decisión 0011) y el manejador global de errores (decisión 0002) |
| Dependencias | Agregar cada una cuando haga falta | Las de 2.1 que este servicio va a usar, juntas desde ahora: `web`, `validation`, `data-jpa`, `oauth2-resource-server`, `actuator` (healthcheck), `springdoc`, `postgresql`. Tests: `spring-boot-starter-test`, `spring-security-test` y Testcontainers PostgreSQL |
| Lo que no lleva | Copiar el pom de otro servicio entero | **Sin `oauth2-client`** (el plan 2.1 lo pone solo en ms-observaciones y ms-equipamiento: ms-socios no pide tokens). **Sin Resilience4j ni `aop`** (no llama a otros servicios). **Sin `cache` ni Caffeine** (nada que guardar). **Sin Spring Cloud** (solo lo usa el Gateway). **Sin Lombok**: el plan lo permite en las entidades, pero no lo obliga, y elijo no usarlo para tener una herramienta menos que explicar |
| Paquetes | Por capa (`controller/`, `service/`) | Por funcionalidad (plan 2.1): `socio/` y `config/`. El ping va en `socio/` (con su `dto/PingDTO`), el paquete principal del servicio, como en los otros dos: ms-equipamiento lo tiene en `equipo/` y ms-observaciones en `reserva/`. Los demás paquetes llegan con su tarea |
| Imagen | Compilar dentro del contenedor | El Dockerfile del plan 8.3: copia `target/*.jar` sobre `eclipse-temurin:21-jre`. El contenedor no tiene el `.m2` de la máquina; el JAR ya trae commons adentro. Agrego `EXPOSE 8081`, que el ejemplo de 8.3 no tiene, como hicieron ms-equipamiento (`EXPOSE 8082`) y ms-observaciones (`EXPOSE 8083`): no publica el puerto (el compose sigue sin publicarlo, plan 2.3), solo deja escrito en qué puerto escucha el contenedor |

### 4.2 Persistencia (plan 2.7)

| Tema | Alternativas | Elegida y por qué |
|---|---|---|
| Conexión | — | `jdbc:postgresql://postgres:5432/club?currentSchema=socios`, con `SOCIOS_DB_USER` y `SOCIOS_DB_PASSWORD` (decisión 0001; el compose ya las pasa) |
| Esquema y datos | Flyway | `ddl-auto: update`, `default_schema: socios`, `defer-datasource-initialization: true` y `sql.init.mode: always`, literal como en 2.7. Sin `data.sql` todavía: Spring lo busca como opcional, así que el servicio arranca igual. Los socios de 2.8 llegan en la etapa 4 |
| Open in view | El valor por defecto (activado) | `open-in-view: false`, como ms-equipamiento y ms-observaciones: todo acceso a la base pasa por los servicios, nunca por accidente en el controller |
| Tests de arranque | H2 | Testcontainers PostgreSQL 17 (plan 2.1), con un script que crea el esquema `socios` como `01-esquemas.sql`, y `-Duser.timezone=UTC` en surefire: con la zona de nuestras máquinas, PostgreSQL 17 rechaza la conexión (documento 04 de B, 4.1) |

### 4.3 Seguridad (plan 2.2 y decisión 0011)

| Tema | Alternativas | Elegida y por qué |
|---|---|---|
| Resource server | — | `config/SeguridadConfig` con `@EnableMethodSecurity`, sin sesión (`STATELESS`) y sin CSRF (no hay cookies). `issuer-uri: http://localhost:8180/realms/club` (para comparar el `iss`) y `jwk-set-uri: http://keycloak:8080/realms/club/protocol/openid-connect/certs` (para bajar las claves por la red interna). Con `jwk-set-uri`, Spring no llama a Keycloak al arrancar |
| Conversor y 401/403 | Copiar el conversor temporal de B y D | El fragmento de la decisión 0011, punto 5, tal cual: `new RolesRealmConverter()` de commons, y `RespuestasSeguridad` (con el `ObjectMapper` de Spring) en `exceptionHandling` **y** en `oauth2ResourceServer`. Es el primer servicio que nace con las piezas de commons, sin conversor temporal |
| Rutas públicas | — | `permitAll` solo en `/actuator/health`, `/actuator/health/**`, `/v3/api-docs/**`, `/swagger-ui/**` y `/swagger-ui.html` (plan 2.2), igual que los otros dos servicios. Todo lo demás exige token |
| Ping | `@PreAuthorize("isAuthenticated()")` | `GET /api/socios/ping` en `socio/`, **sin** `@PreAuthorize`, igual que los pings de ms-equipamiento y ms-observaciones: A.5 dice "autenticado, cualquier rol", y eso ya lo exige `anyRequest().authenticated()`; una anotación más diría lo mismo dos veces. Responde `{ "servicio": "ms-socios", "usuario": "<sub>" }`, el mismo formato que los otros dos pings (decisión 0003, punto 5; decisión 0005, punto 3) |

### 4.4 Reloj y Swagger

| Tema | Alternativas | Elegida y por qué |
|---|---|---|
| Fuente del "ahora" | `Instant.now()` | Un bean `Clock` en UTC en `config/ClockConfig` (plan 2.1: "un bean `Clock` en cada servicio"). Hoy nadie lo usa; R4 (90 días) y las suspensiones lo van a necesitar, y así los tests podrán fijar la hora |
| Reloj desplazado | El mismo de ms-observaciones | Sin desfase: `demo.desfase-reloj` es solo de ms-observaciones (plan 8.5 y A.7) |
| Swagger | Sin configuración | `config/SwaggerConfig` mínimo, como el de D: título y esquema bearer JWT, para que la interfaz muestre "Authorize" y se pueda probar con token. Sin el personalizador de roles de ms-equipamiento, porque todavía no hay endpoints con roles |

### 4.5 Pruebas

| Tema | Alternativas | Elegida y por qué |
|---|---|---|
| 401 | Un solo test sin token | **Dos casos, con el JSON literal de `NO_AUTENTICADO` y `WWW-Authenticate: Bearer`:** sin token y con un token mal formado. El mal formado lo corta el filtro del Bearer, que responde con el entry point de `oauth2ResourceServer`: sin esa línea sale el 401 sin cuerpo de Spring, y el test falla (comprobado sacándola). El pedido sin token lo responde el entry point de `exceptionHandling`, pero ese test no puede detectar que falte: el resource server registra su entry point como predeterminado de `exceptionHandling`, y si es el único predeterminado Spring lo usa para todos los pedidos (comprobado: sin la línea, los tests siguen en verde). La línea se deja igual, como pide la 0011: con otro configurador que registre un predeterminado (`httpBasic`, `formLogin`), Spring elegiría según el pedido y el 401 sin token podría salir distinto. Ninguno de los dos casos usa la red |
| 200 | Solo con SOCIO | SOCIO 200 con su `sub`, y también VISITANTE, el rol más chico que tiene cualquiera con cuenta (A.5: "cualquier rol") |
| ¿Se usa de verdad el conversor? | Confiar en `PingControllerTest` | **`ConversorConectadoTest`**, como el de D. `jwt().authorities(...)` le entrega a Spring los roles ya convertidos y se saltea el conversor: si `SeguridadConfig` no lo usara, los demás tests seguirían en verde. Este manda un token con la forma de Keycloak (roles en `realm_access.roles`) por el camino real (decodificador simulado → conversor → `@PreAuthorize("hasRole('SOCIO')")` en un controller que existe solo en el test). Con SOCIO 200; con solo VISITANTE 403 `PROHIBIDO`. Ese 403 no lo escribe `RespuestasSeguridad`: lo responde el manejador global de commons, porque `@PreAuthorize` falla dentro del controller. Un `@WebMvcTest` no carga toda la autoconfiguración de Spring, solo una lista corta; la decisión 0004 sumó el manejador de commons a esa lista (`AutoConfigureWebMvc.imports`). Por eso existe en el test y responde el 403 con el ProblemDetail `PROHIBIDO` |
| Aplicación completa | Solo `@WebMvcTest` | `ArranqueTest` con `@SpringBootTest` contra PostgreSQL: arranca, `Clock` en UTC, health público y `UP`, Swagger público y con el ping, ping sin token 401 |

## 5. Estructura de archivos

Todo es nuevo, salvo `ms-socios/.gitkeep`, que se borró. `…/` abrevia `src/main/java/ar/edu/utn/frc/club/socios/`; los tests van en el mismo paquete bajo `src/test/java/`.

| Archivo | Nuevo o modificado | Responsabilidad |
|---|---|---|
| `ms-socios/pom.xml` | Nuevo | Dependencias y versiones (sección 4.1); tests en UTC |
| `ms-socios/mvnw`, `mvnw.cmd`, `.mvn/wrapper/maven-wrapper.properties` | Nuevos | Maven Wrapper, copiado sin cambios de ms-equipamiento (Maven 3.9.16). `mvnw` con permiso de ejecución (100755) |
| `ms-socios/Dockerfile` | Nuevo | Copia el JAR sobre `eclipse-temurin:21-jre` (plan 8.3) |
| `src/main/resources/application.yml` | Nuevo | Puerto 8081, persistencia de 2.7, validación del token de 2.2, health expuesto |
| `…/SociosApplication.java` | Nuevo | Clase de arranque |
| `…/config/ClockConfig.java` | Nuevo | Bean `Clock` en UTC |
| `…/config/SeguridadConfig.java` | Nuevo | Resource server con el fragmento de la 0011 |
| `…/config/SwaggerConfig.java` | Nuevo | Título y esquema bearer JWT de Swagger |
| `…/socio/PingController.java`, `…/socio/dto/PingDTO.java` | Nuevos | `GET /api/socios/ping` y su respuesta |
| `src/test/.../PostgresDePrueba.java`, `src/test/resources/esquema-socios.sql` | Nuevos | PostgreSQL 17 de Testcontainers con el esquema `socios` |
| `src/test/.../ArranqueTest.java` | Nuevo | La aplicación completa contra PostgreSQL |
| `src/test/.../socio/PingControllerTest.java` | Nuevo | El ping y los dos 401 |
| `src/test/.../config/ConversorConectadoTest.java` | Nuevo | El conversor de commons por el camino real |
| `docs/integrantes/a/03-ms-socios-esqueleto.md` | Nuevo | Este documento |

No se tocó ningún archivo de otra integrante: el compose, `.env.example`, `01-esquemas.sql`, `build-all.sh` y las rutas del Gateway ya tenían lo de ms-socios.

## 6. Explicación del código

**`SeguridadConfig`**
- **Qué es:** la única configuración de seguridad del servicio. Define una `SecurityFilterChain`, la lista de filtros que Spring Security aplica a cada pedido antes de que llegue a un controller.
- **Qué arma, en orden:**
  - sin CSRF y sin sesión (`STATELESS`): es una API con token, no hay cookies;
  - `permitAll` para el health y Swagger; todo lo demás, `authenticated()`;
  - `exceptionHandling` con `RespuestasSeguridad` como entry point (401) y como manejador de acceso denegado (403);
  - `oauth2ResourceServer` con `RolesRealmConverter` de commons, y otra vez `RespuestasSeguridad` como entry point y manejador.
- **Por qué `RespuestasSeguridad` va dos veces:** es el fragmento de la 0011. El token mal formado, vencido o con firma inválida lo corta el filtro del Bearer, que usa el entry point de `oauth2ResourceServer`. El pedido sin token lo rechaza `authenticated()`, que usa el de `exceptionHandling`. Hoy, con Spring Security 6.5.11, la segunda línea es redundante (sección 4.5), pero se deja para no depender de los valores por defecto.
- **`ObjectMapper` como parámetro del método `@Bean`:** es el de Spring, con su configuración, y `RespuestasSeguridad` lo necesita para que `codigo` no quede anidado en `properties` (documento 02, sección 6).
- **`@EnableMethodSecurity`:** activa `@PreAuthorize`. Hoy ningún endpoint real lo usa; lo usa el controller de prueba de `ConversorConectadoTest` y lo van a usar los endpoints de negocio.

**`PingController` y `PingDTO`**
- `GET /api/socios/ping` recibe el token ya validado con `@AuthenticationPrincipal Jwt` y responde `PingDTO("ms-socios", jwt.getSubject())`.
- No lleva `@PreAuthorize`: "autenticado, cualquier rol" (A.5) ya lo exige `SeguridadConfig`.
- No toca la base: confirma que el pedido llega y que el token es válido. Que el servicio llega a su esquema lo confirma el health.

**`ClockConfig`**
- Un bean `Clock.systemUTC()`. Todo "ahora" va a salir de acá (plan 2.1), y los tests lo van a reemplazar por un reloj fijo.

**`SwaggerConfig`**
- Declara el esquema `bearer-jwt` (`@SecurityScheme`) y lo pide en todas las operaciones (`addSecurityItem`). Así la interfaz de Swagger muestra el botón "Authorize" y deja probar con un token.
- El título y la descripción dicen qué hace el servicio.

**`application.yml`**
- **Base:** `currentSchema=socios` en la URL, `default_schema: socios` para Hibernate, `ddl-auto: update`, `defer-datasource-initialization: true` y `sql.init.mode: always` (plan 2.7). El usuario y la contraseña salen de `SOCIOS_DB_USER` y `SOCIOS_DB_PASSWORD`.
- **Token:** `issuer-uri` con la URL pública de Keycloak, que es la que viene en el `iss`, y `jwk-set-uri` con la interna, para bajar las claves por la red de Docker (plan 2.2).
- **Actuator:** expone solo `health`.

**`Dockerfile`**
- No compila: copia el JAR que armó `build-all.sh`, que ya trae commons adentro, porque el contenedor no tiene el `.m2` de la máquina (plan 8.3).

## 7. Flujo de ejecución

Hay dos caminos, y en los dos se valida el token.

**Por el Gateway (el camino normal):**

```mermaid
sequenceDiagram
  participant C as Cliente (Bruno, Postman)
  participant G as api-gateway (C)
  participant F as Filtros de ms-socios
  participant K as Keycloak
  participant R as RolesRealmConverter (commons)
  participant P as PingController
  C->>G: GET /api/socios/ping
  alt sin token o con token inválido
    G-->>C: 401 NO_AUTENTICADO (lo escribe el Gateway; el pedido no llega a ms-socios)
  else con token válido
    G->>F: reenvía el pedido con el token
    F->>K: claves públicas (jwk-set-uri, la primera vez)
    F->>F: vuelve a validar firma, emisor y vencimiento
    F->>R: realm_access.roles → ROLE_*, nombre = sub
    F->>P: autenticado
    P-->>C: 200 { servicio, usuario = sub }
  end
```

**Directo a ms-socios, desde la red interna de Docker** (el 8081 no se publica al host):

```mermaid
sequenceDiagram
  participant I as Alguien en la red interna
  participant F as Filtros de ms-socios
  participant S as RespuestasSeguridad (commons)
  I->>F: GET /api/socios/ping
  alt sin token
    F->>S: authenticated() rechaza → entry point de exceptionHandling
    S-->>I: 401 NO_AUTENTICADO
  else con token inválido
    F->>S: el filtro del Bearer lo corta → entry point de oauth2ResourceServer
    S-->>I: 401 NO_AUTENTICADO
  end
```

- Por el Gateway, un pedido sin token o con un token inválido nunca llega a ms-socios: lo rechaza el Gateway.
- Si llega uno con token válido, ms-socios lo vuelve a validar antes de responder.
- Las ramas de `RespuestasSeguridad` solo aparecen en una llamada directa desde la red interna (sección 13, filas 5 y 6). Eso es la **defensa en profundidad** del dominio §9: aunque alguien se saltee el Gateway, ms-socios no atiende sin un token válido.

## 8. Interacciones

- **Keycloak:** ms-socios no lo llama al arrancar. Con `jwk-set-uri`, baja las claves públicas la primera vez que tiene que validar un token y las guarda. No pide tokens: no tiene cliente de servicio.
- **PostgreSQL:** se conecta a la base `club` como `socios_user` y trabaja en el esquema `socios`. Ese usuario no tiene permisos sobre los otros esquemas (`01-esquemas.sql`, de B).
- **Gateway (C):** le manda los pedidos de `/api/socios/**` y `/api/habilitaciones/**`. No enruta `/internal/**`.
- **Otros servicios:** ninguno. ms-socios no llama a nadie, y hoy tampoco lo llama nadie. En ms-observaciones, `SociosClient` tiene solo la implementación falsa de D, `FakeSociosClient`, con `@Profile("fake")`. El compose no activa ese perfil, así que con el compose ms-observaciones no tiene ningún bean de `SociosClient`, y ningún componente lo inyecta todavía (lo comprueba el `ArranqueTest` de ms-observaciones). El cliente real lo escribe A en otra tarea, con `@Profile("!fake")`.

## 9. Persistencia

- Sin entidades ni tablas todavía: Hibernate se conecta, pero no crea nada.
- La configuración de 2.7 ya está completa, así que la próxima tarea solo agrega entidades (`Socio`, `Habilitacion`, `Inasistencia`, `Suspension`) y el `data.sql` con los socios de 2.8.
- `ArranqueTest` comprueba que la conexión trabaja en `socios` y no en `public` (`SELECT current_schema()`).

## 10. Validaciones y reglas

No implementa reglas R1–R20. Lo que se valida en cada pedido:

| Qué | Dónde | Resultado si falla |
|---|---|---|
| Que haya token (salvo health y Swagger) | `anyRequest().authenticated()` en `SeguridadConfig` | 401 `NO_AUTENTICADO` |
| Firma, emisor (`iss`) y vencimiento del token | El `JwtDecoder` que arma Spring con `issuer-uri` y `jwk-set-uri` | 401 `NO_AUTENTICADO` |
| Qué roles tiene la persona | `RolesRealmConverter` (commons) | — (sin roles, ningún `hasRole` pasa) |
| Si el rol alcanza | `@PreAuthorize` de cada endpoint (todavía no hay en el código real) | 403 `PROHIBIDO` |

## 11. Manejo de errores

| Caso | Quién responde | HTTP y `codigo` |
|---|---|---|
| Sin token, directo a ms-socios | `RespuestasSeguridad` (entry point de `exceptionHandling`) | 401 `NO_AUTENTICADO` |
| Token mal formado, vencido o con firma inválida, directo a ms-socios | `RespuestasSeguridad` (entry point de `oauth2ResourceServer`) | 401 `NO_AUTENTICADO` |
| Sin token o con token inválido, por el Gateway | El Gateway (C), con el mismo cuerpo | 401 `NO_AUTENTICADO` |
| Rol insuficiente en `@PreAuthorize` | Manejador global de commons (B) | 403 `PROHIBIDO` |
| Error inesperado | Manejador global de commons (B) | 500 |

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

## 12. Seguridad

- **Rutas públicas:** `/actuator/health`, `/actuator/health/**`, `/v3/api-docs/**`, `/swagger-ui/**` y `/swagger-ui.html` (plan 2.2). Todo lo demás exige un JWT válido, también si el pedido no pasó por el Gateway (dominio §9).
- **Roles:** los de `realm_access.roles`, convertidos a `ROLE_*` por el conversor de commons. El nombre de la autenticación es el `sub`.
- **Ping:** cualquier usuario autenticado, también uno con solo VISITANTE o el token de servicio.
- **Zona de confianza:** el 8081 no se publica al host (plan 2.3), y el Gateway no enruta `/internal/**`.
- **Un token inválido da 401 aunque la ruta sea pública:** con `Bearer basura`, `/actuator/health` responde 401 (sección 13, fila 8). Spring procesa el encabezado `Authorization` antes de mirar el `permitAll`. El healthcheck del compose no manda encabezado, así que no le afecta.

## 13. Pruebas

**15 tests, todos en verde.** Se corren con `cd ms-socios && ./mvnw test` (en PowerShell, `.\mvnw.cmd test`). Docker tiene que estar corriendo, porque `ArranqueTest` levanta un PostgreSQL 17 con Testcontainers.

| Clase | Casos | Qué prueba |
|---|---|---|
| `ArranqueTest` | 7 | La aplicación completa contra PostgreSQL: trabaja en el esquema `socios`; `Clock` en UTC; health público y `UP`; Swagger público (`/v3/api-docs` y `/swagger-ui/index.html`), con el ping y sin el controller de prueba; el esquema `bearer-jwt` declarado; ping sin token 401 con `NO_AUTENTICADO` |
| `PingControllerTest` | 4 | SOCIO 200 con su `sub`; solo VISITANTE 200; sin token 401 y token mal formado 401, los dos con el JSON literal de `NO_AUTENTICADO` y `WWW-Authenticate: Bearer` |
| `ConversorConectadoTest` | 4 | Token con la forma de Keycloak por el camino real (decodificador simulado → conversor de commons): SOCIO 200 en un endpoint con `hasRole('SOCIO')`; solo VISITANTE 403 `PROHIBIDO`; sin `realm_access` 403; el ping real devuelve el `sub` |

**Pruebas de que los tests detectan errores** (se rompió algo a propósito, se corrieron los tests y se volvió a dejar como estaba):

| Qué se sacó | Resultado |
|---|---|
| `.jwtAuthenticationConverter(new RolesRealmConverter())` | Falla `conSocioEnRealmAccessResponde200`: 403 en lugar de 200 |
| `.authenticationEntryPoint(respuestas)` de `oauth2ResourceServer` | Falla `conUnTokenMalFormadoResponde401ConProblemDetail`: sale el 401 de Spring, sin cuerpo y con `error_description` en `WWW-Authenticate` |
| `.authenticationEntryPoint(respuestas)` de `exceptionHandling` | **No falla ninguno** (sección 4.5): el resource server registra el mismo entry point como predeterminado |
| `SwaggerConfig` entera | Falla solo `laDescripcionDeclaraElTokenJwt` |

**Prueba de punta a punta** (01/11/2026): `./scripts/build-all.sh`, `docker compose down -v` y `docker compose up --build -d --wait`. Los seis contenedores quedaron healthy.

| # | Pedido | Resultado |
|---|---|---|
| 1 | `GET http://localhost:8080/api/socios/ping`, sin token | 401 `NO_AUTENTICADO`, `WWW-Authenticate: Bearer`. Lo responde el Gateway |
| 2 | Token de `club-servicio` (client credentials) | `iss` `http://localhost:8180/realms/club`, `realm_access.roles` `["SERVICIO"]` |
| 3 | `GET http://localhost:8080/api/socios/ping`, con ese token | 200, `{"servicio":"ms-socios","usuario":"<sub de la service account>"}` |
| 4 | `GET http://localhost:8080/internal/socios/22222222-.../elegibilidad`, con token | 404: el Gateway no enruta `/internal/**` |
| 5 | `GET /api/socios/ping` dentro del contenedor (`localhost:8081`), sin token | 401 `NO_AUTENTICADO` con `instance: /api/socios/ping`. Lo escribe `RespuestasSeguridad` en ms-socios |
| 6 | Igual, con `Authorization: Bearer basura` | 401 `NO_AUTENTICADO` (entry point de `oauth2ResourceServer`) |
| 7 | `GET /actuator/health` dentro del contenedor, sin token | 200, `{"status":"UP"}` |
| 8 | Igual, con `Authorization: Bearer basura` | 401 `NO_AUTENTICADO` con `instance: /actuator/health` |
| 9 | Con Bruno: token de `socio.pleno` por Authorization Code + PKCE contra `club-web`, y `GET http://localhost:8080/api/socios/ping` | 200, `{"servicio":"ms-socios","usuario":"22222222-2222-2222-2222-222222222222"}`. El token de una persona real atraviesa el Gateway y ms-socios, y el `sub` fijo del realm (plan 2.8) llega a la respuesta |

Las filas 5 a 8 se probaron con `docker compose exec ms-socios bash`, con el mismo truco de `/dev/tcp` del healthcheck, porque el 8081 no está publicado. El `sub` de la fila 3 lo genera Keycloak al importar el realm y cambia en cada `down -v`.

**No probado:**
- **El `accessDeniedHandler` de `RespuestasSeguridad`** (el 403 del filtro): solo aparece con una regla por URL con rol, y ms-socios no tiene ninguna. Lo prueba commons (`SeguridadEnServicioTest.unaReglaPorUrlRespondeEl403DelFiltroConProblemDetail`).
- **Token vencido o con firma inválida en ms-socios:** acá solo se prueba el mal formado. Los tres usan el mismo entry point (`oauth2ResourceServer`), con el mismo fragmento de la 0011. En commons están probados en `SeguridadEnServicioTest.conTokenVencidoResponde401ConProblemDetail` y `conFirmaInvalidaResponde401ConProblemDetail`.
- **Token inválido por el Gateway:** no se probó en esta tarea. Ese 401 lo responde el Gateway (C).
- **Swagger en el navegador:** necesita el `docker-compose.override.yml` local, que no existe en esta máquina. Lo cubre `ArranqueTest`.

## 14. Configuración

- **Dependencias:** las de la sección 4.1. Versiones fijas: Spring Boot 3.5.16, club-commons 1.1.0, springdoc 2.8.17.
- **Puerto:** 8081, sin publicar al host (plan 2.3). Para ver Swagger en desarrollo: un `docker-compose.override.yml` local con `8081:8081`, y abrir `http://localhost:8081/swagger-ui.html`.
- **Variables de entorno:** `SOCIOS_DB_USER` y `SOCIOS_DB_PASSWORD` (decisión 0001). El compose ya las pasa. ms-socios no usa `CLUB_SERVICIO_CLIENT_SECRET`.
- **Perfiles:** ninguno.
- **Comandos:**

  ```bash
  cp .env.example .env                            # la primera vez
  ./scripts/build-all.sh                          # instala commons y empaqueta los servicios, ms-socios incluido
  cd ms-socios && ./mvnw test                     # 15 tests (necesita Docker)
  docker compose up --build -d --wait             # todo healthy
  ```

## 15. Integración con el resto

- **Ofrece:** `GET /api/socios/ping` (A.5), por el Gateway en `http://localhost:8080/api/socios/ping`.
- **Consume:**
  - club-commons 1.1.0: `RolesRealmConverter` y `RespuestasSeguridad` (A), y el manejador global de errores (B);
  - el realm `club` (A), para los tokens;
  - el compose, `.env.example`, `01-esquemas.sql` y `build-all.sh` (B);
  - las rutas del Gateway (C).
- **Destraba la etapa 2 para todas:** antes de esta tarea, el compose no podía construir ms-socios, porque la carpeta no tenía Dockerfile. Cuando se fusione esta tarea, `docker compose up --build` levanta los seis contenedores.
- **Lo que sigue (tarea de socios, A):** entidades, `data.sql` con los socios de 2.8, endpoints de A.5 y los internos de A.3. ms-observaciones va a usar el `SociosClient` real cuando A lo escriba.
- **No le corresponde:** los archivos de B y C nombrados arriba, y el `SociosClient` de ms-observaciones, que es otra tarea de A.

## 16. Relación con el enunciado

Se citan el enunciado preliminar de la cátedra (05/10/2026), que no está en el repositorio, y la tabla "Requisito de la cátedra" del dominio v4, §12, que lo resume:

- **Microservicios funcionales, con responsabilidad identificable y su propia información** (enunciado, p. 4; dominio §12, "al menos 2 microservicios con responsabilidades coherentes"): ms-socios es uno de los tres, dueño de los datos de los socios en su propio esquema.
- **API Gateway como punto de entrada, sin que el consumidor conozca la topología interna** (enunciado, p. 5): el ping se pide en `http://localhost:8080`; el 8081 de ms-socios no se publica (sección 13, filas 3 y 9).
- **Keycloak, OIDC, JWT, Spring Security, roles y trusted zone a justificar** (enunciado, p. 6; dominio §12): ms-socios valida el JWT de Keycloak y convierte los roles con el conversor de commons, así que `@PreAuthorize` va a funcionar en los endpoints de negocio. La zona de confianza: el puerto no se publica, `/internal/**` no se enruta, y el servicio igual exige el JWT (sección 13, filas 4 a 6).
- **Componente común como JAR Maven instalado en el `.m2` y usado por al menos dos microservicios** (enunciado, p. 6; dominio §12): `build-all.sh` instala club-commons 1.1.0 en el `.m2`, y ms-socios es el tercer servicio que lo usa (`dependency:tree` muestra `club-commons:jar:1.1.0`), y el primero que nace con su paquete `seguridad/`.
- **Persistencia con esquemas diferentes dentro de un mismo DBMS** (enunciado, p. 7; dominio §12): el esquema `socios` dentro de la base `club`, con su propio usuario. `ArranqueTest` comprueba que la conexión trabaja en `socios`.
- **APIs REST con códigos coherentes, errores comunicados y OpenAPI/Swagger que represente la API implementada** (enunciado, p. 7; dominio §12): el 401 sale con el mismo ProblemDetail que el Gateway y que define commons; Swagger muestra el ping y no el controller que existe solo en un test (`ArranqueTest`).
- **Docker Compose para desplegar la solución integral de forma reproducible, sin configuraciones manuales** (enunciado, pp. 7–8; dominio §12): desde cero (`down -v`), `build-all.sh` y `docker compose up --build -d --wait` dejan los seis contenedores healthy. Lo único manual es copiar `.env.example` a `.env` la primera vez.
- **Plan 8.2, etapa 2 ("esqueleto que camina"):** cumplida para ms-socios (sección 13, filas 1 a 9).

## 17. Limitaciones y pendientes

- **El `accessDeniedHandler` de `RespuestasSeguridad` no lo prueba ningún test de ms-socios.** El 403 del filtro solo aparece con reglas por URL con rol, que el servicio no tiene. Si alguna vez se agrega una, hay que sumar el test.
- **El caso del ping con el conversor real** (`ConversorConectadoTest`) prueba que `@AuthenticationPrincipal Jwt` recibe el token que arma el conversor de commons, pero no detecta que falte el conversor: el de Spring también usa el `sub` como nombre. Eso lo detecta `conSocioEnRealmAccessResponde200`.
- **La línea de `exceptionHandling` hoy es redundante** (sección 4.5) y ningún test puede detectar que falte. Se deja por la 0011.
- **Un token inválido da 401 también en `/actuator/health`** (sección 12). Es el comportamiento normal de Spring Security, y el healthcheck no se ve afectado.
- **ms-equipamiento y ms-observaciones todavía usan su conversor temporal y no registran `RespuestasSeguridad`:** llamados directo, su 401 sale sin cuerpo. Adoptar commons 1.1.0 con el fragmento de la 0011 (punto 5) es tarea de B y de D; por el Gateway no se nota, porque el 401 lo escribe el Gateway.
- **El 404 del Gateway para `/internal/**` no es ProblemDetail:** sale el error por defecto de Spring (`timestamp`, `path`, `status`, `error`, `requestId`). El plan solo pide 404, y el Gateway es de C: pendiente de comentarle a C.
- **Todavía sin negocio:** entidades, `data.sql`, endpoints de A.5 y los internos de A.3 llegan con la tarea siguiente.
