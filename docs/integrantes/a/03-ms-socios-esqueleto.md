# 03 · Esqueleto de ms-socios
Autora: Trinidad Sivoff (A) · MR: pendiente · Estado: en diseño · Decisiones: las que usa: 0001, 0002, 0003 (punto 5), 0004, 0005 (punto 3), 0011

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

No hace falta una decisión nueva: lo que el plan no dice ya está decidido en la 0003 (punto 5), la 0005 (punto 3) y la 0011 (punto 5).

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
| 401 | Un solo test sin token | **Dos casos, con el JSON literal de `NO_AUTENTICADO` y `WWW-Authenticate: Bearer`:** sin token (lo responde el entry point de `exceptionHandling`) y con un token mal formado (lo responde el de `oauth2ResourceServer`). Así queda probado que `RespuestasSeguridad` está registrada en los dos lugares, que es lo que pide la 0011. Ninguno usa la red |
| 200 | Solo con SOCIO | SOCIO 200 con su `sub`, y también VISITANTE, el rol más chico que tiene cualquiera con cuenta (A.5: "cualquier rol") |
| ¿Se usa de verdad el conversor? | Confiar en `PingControllerTest` | **`ConversorConectadoTest`**, como el de D. `jwt().authorities(...)` le entrega a Spring los roles ya convertidos y se saltea el conversor: si `SeguridadConfig` no lo usara, los demás tests seguirían en verde. Este manda un token con la forma de Keycloak (roles en `realm_access.roles`) por el camino real (decodificador simulado → conversor → `@PreAuthorize("hasRole('SOCIO')")` en un controller que existe solo en el test). Con SOCIO 200; con solo VISITANTE 403 `PROHIBIDO`. Ese 403 no lo escribe `RespuestasSeguridad`: lo responde el manejador global de commons, porque `@PreAuthorize` falla dentro del controller. Un `@WebMvcTest` no carga toda la autoconfiguración de Spring, solo una lista corta; la decisión 0004 sumó el manejador de commons a esa lista (`AutoConfigureWebMvc.imports`). Por eso existe en el test y responde el 403 con el ProblemDetail `PROHIBIDO` |
| Aplicación completa | Solo `@WebMvcTest` | `ArranqueTest` con `@SpringBootTest` contra PostgreSQL: arranca, `Clock` en UTC, health público y `UP`, Swagger público y con el ping, ping sin token 401 |

## 5. Estructura de archivos

Se completa al terminar la tarea.

## 6. Explicación del código

Se completa al terminar la tarea.

## 7. Flujo de ejecución

Se completa al terminar la tarea.

## 8. Interacciones

Se completa al terminar la tarea.

## 9. Persistencia

Se completa al terminar la tarea.

## 10. Validaciones y reglas

Se completa al terminar la tarea.

## 11. Manejo de errores

Se completa al terminar la tarea.

## 12. Seguridad

Se completa al terminar la tarea.

## 13. Pruebas

Se completa al terminar la tarea.

## 14. Configuración

Se completa al terminar la tarea.

## 15. Integración con el resto

Se completa al terminar la tarea.

## 16. Relación con el enunciado

Se completa al terminar la tarea.

## 17. Limitaciones y pendientes

Se completa al terminar la tarea.
