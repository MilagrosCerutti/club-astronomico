# Plan de trabajo colaborativo — TPI Backend 2026 · Club Astronómico

Versión 2 · 23/10/2026 · Autora: Milagros · Revisión v2: correcciones técnicas, decisiones pendientes cerradas, calendario y contratos detallados.

## 0. Cómo usar este plan

El plan reparte el TPI en cuatro porciones verticales de carga similar (entre 10 y 10,25 puntos relativos cada una, sección 4) y ordena el trabajo en siete fases: primero se acuerdan contratos y un esqueleto que camina, después cada integrante desarrolla contra esos contratos, y la integración se hace por hitos, no al final.

Las integrantes figuran como A, B, C y D. Cuando decidan quién es quién, reemplacen las letras por los nombres en todo el documento y en los nombres de ramas.

**Fuentes de verdad:**

1. *TPI Backend 2026 – Club Astronómico: Dominio*, **versión 4** (23/10/2026), en `docs/dominio-v4.md` y `.pdf`: **manda en reglas, estados, procesos y permisos.**
2. Este plan (`docs/plan-v2.md`): **manda en decisiones técnicas, nombres, contratos (Anexo A) y reglas de implementación (Anexo C)**, reparto y flujo de GitLab.
3. `docs/decisiones/`: una decisión posterior, acordada por el equipo, **modifica a los dos anteriores** en lo que dice.
4. `CLAUDE.md` en la raíz: cómo trabaja cada asistente de IA dentro de estas reglas; no agrega reglas propias.

Este plan no agrega microservicios ni reglas. Si el código necesita algo que no está en ninguno de estos documentos, no se inventa: se propone en `docs/decisiones/` y se acuerda.

### Qué tipo de afirmación es cada cosa

| Etiqueta | Qué significa |
|---|---|
| **[Obligatorio]** | Lo exige el enunciado de la cátedra; no se negocia. |
| **[Decidido]** | Ya lo resolvió el equipo (dominio v4 o este plan v2). Se implementa así. |
| **[Recomendación]** | Propuesta del plan aceptada por defecto; se puede cambiar en la Fase 0 dejando la decisión en `docs/decisiones/`. |

En la versión 2 **no queda ningún [Pendiente]**: todas las decisiones técnicas abiertas se cerraron (sección 2.1). Así las cuatro, y sus asistentes de IA, implementan lo mismo.

## 1. Análisis de la arquitectura

La solución tiene ocho piezas, pero solo cinco se programan: los tres microservicios, el Gateway y el JAR. Keycloak, PostgreSQL y Docker Compose son configuración. ms-observaciones concentra cerca de la mitad de la lógica (R8–R20, los cuatro procesos y los tres patrones), así que se reparte por paquetes entre las cuatro.

| Componente | Tipo | Qué hay que construir | ¿Se programa? | Reglas |
|---|---|---|---|---|
| club-commons | JAR Maven, no se ejecuta | ProblemDetail, excepciones base, manejador global, conversor de roles, constantes de roles, FranjaHoraria | Sí, chico | — |
| api-gateway | Spring Cloud Gateway | Rutas por prefijo, validación del JWT, 401, no enrutar `/internal/**` | Sobre todo configuración | — |
| Keycloak | Contenedor oficial | Realm del club exportado a JSON: roles, dos clientes, autorregistro, usuarios de prueba | No: se configura y se importa | — |
| PostgreSQL | Contenedor oficial | Script de inicio con los tres esquemas y un usuario por esquema | No: un script SQL | — |
| ms-socios | Spring Boot | Socios, habilitaciones, inasistencias, suspensiones, consulta interna de elegibilidad | Sí | R1–R4, sanción de R15 |
| ms-equipamiento | Spring Boot | Equipos, aptitud, horas, daños, eventos pendientes y su reintento | Sí | R5–R7 |
| ms-observaciones | Spring Boot | Catálogo, reservas (State), factibilidad (Strategy), adaptadores (Adapter), reevaluación, cierre y reasignación, noches públicas | Sí, el más grande | R2 (conteo), R8–R20, propiedad de R15 |
| Docker Compose | YAML | Red interna; solo 8080 (Gateway) y 8180 (Keycloak) publicados | Configuración | — |

### Cómo se relacionan en tiempo de ejecución

1. La usuaria inicia sesión en Keycloak (Authorization Code + PKCE) y recibe un JWT.
2. Llama al Gateway (puerto 8080) con el JWT; el Security Filter valida firma, emisor y vencimiento, y enruta por prefijo.
3. El microservicio vuelve a validar el JWT (resource server) y aplica `@PreAuthorize` por rol y, cuando corresponde, por propiedad.
4. ms-observaciones llama a ms-socios y a ms-equipamiento por `/internal/**`: reenvía el JWT de la usuaria en las consultas y usa el token del cliente de servicio en las acciones del sistema y en las tareas programadas.
5. ms-equipamiento avisa a ms-observaciones que un equipo dejó de estar operativo (evento pendiente + reintento).
6. Solo ms-observaciones sale a Internet: Horizons y Open-Meteo, con caché Caffeine y Resilience4j.
7. Cada servicio lee y escribe solo su esquema de PostgreSQL.

### Quién es dueña de qué dentro de ms-observaciones

Cada flecha es una interfaz Java que se escribe en la Fase 1 (sección 2.5) con una implementación falsa. Así nadie espera a que otro paquete esté terminado.

**Regla anti-ciclos [Decidido].** Spring Boot no arranca si dos beans se inyectan mutuamente por constructor. Por eso las lecturas que otros paquetes necesitan de reservas y de noches se exponen en beans de solo consulta (`ReservaConsultas`, `NocheConsultas`) que dependen únicamente de su repositorio. Los servicios dependen de las consultas ajenas, nunca de otro servicio que a su vez los use.

```mermaid
flowchart LR
    subgraph D["Integrante D"]
      R["reserva: ReservaService + State"]
      RC["reserva: ReservaConsultas (solo repositorio)"]
      RCM["reserva: ReservaComandos (solo repositorio)"]
      RE["reevaluacion: tarea horaria"]
      AV["aviso: AvisoService (solo repositorio)"]
    end
    subgraph C["Integrante C"]
      F["factibilidad: EvaluadorFactibilidad y reglas"]
      H["externo.horizons: HorizonsAdapter"]
      O["externo.openmeteo: OpenMeteoClient"]
      AS["astro: CalculadoraCoordenadas"]
      CAT["catalogo: ObjetoCeleste, SitioObservacion"]
    end
    subgraph B["Integrante B"]
      CI["cierre + reasignacion"]
      EQ["cliente.equipamiento y config HTTP"]
    end
    subgraph A["Integrante A"]
      N["noche: NochePublicaService"]
      NC["noche: NocheConsultas (solo repositorio)"]
      SO["cliente.socios"]
    end
    R --> F
    R --> SO
    R --> EQ
    R --> NC
    R --> AV
    RE --> F
    RE --> CI
    RE --> N
    RE --> EQ
    RE --> AV
    CI --> RC
    CI --> RCM
    CI --> NC
    CI --> CAT
    CI --> SO
    CI --> EQ
    CI --> N
    CI --> AV
    N --> EQ
    N --> F
    N --> RC
    N --> AV
    F --> H
    F --> O
    F --> AS
    F --> CAT
```

`R --> NC` es R17 en el proceso A (¿el equipo está en una noche pública en esa franja?) y `N --> RC` es la inversa al crear una noche (¿tiene reservas activas en esa franja?). `CI --> RC` y `CI --> NC` son R17 en la reasignación (el equivalente tiene que estar libre de las dos cosas); `CI --> CAT` da la categoría del objeto para elegir un equipo apto, y `CI --> RCM` guarda las reservas que B cambia. Las transiciones de estado se hacen con los métodos de la entidad `Reserva` (State), que no es un bean y no genera ciclos. Un componente solo inyecta los beans ajenos que figuran como flecha en este grafo.

## 2. Acuerdos técnicos (Fase 0 y Fase 1)

Estos acuerdos se ratifican en una reunión de las cuatro antes de escribir código de negocio y cada uno queda registrado en `docs/decisiones/` (un archivo por decisión: `0001-version-spring.md`, `0002-cliente-http.md`, etc.). Casi todas las incompatibilidades típicas de un TPI de microservicios se evitan acá.

### 2.1 Decisiones de base

| Tema | Decisión | Origen | Fija |
|---|---|---|---|
| Java | 21 (LTS) en las cuatro máquinas y en las imágenes Docker (`eclipse-temurin:21-jre`). | Decidido | Todas |
| Spring Boot y Spring Cloud | **Spring Boot 3.5.x** (última patch disponible al crear el repo) y **Spring Cloud 2025.0.x** (el tren compatible). Una sola versión fija en los cinco `pom.xml`; nunca rangos ni LATEST. Por qué no 4.x: la 3.5 tiene más material de referencia y los asistentes de IA generan código más parejo para ella; su soporte libre terminó el 30/06/2026, lo que no afecta a un TPI. Si la cátedra exige 4.x, se cambia en la Fase 0 y se actualiza esta fila. | Decidido | B |
| Dependencias principales | `spring-cloud-starter-gateway-server-webflux` (Gateway; propiedades bajo `spring.cloud.gateway.server.webflux.*`), `spring-boot-starter-oauth2-resource-server`, `spring-boot-starter-oauth2-client` (solo ms-observaciones y ms-equipamiento, para el token de servicio), `resilience4j-spring-boot3` 2.3.x + `spring-boot-starter-aop`, `spring-boot-starter-cache` + `caffeine`, `springdoc-openapi-starter-webmvc-ui` 2.8.x, `spring-boot-starter-validation`, `spring-boot-starter-actuator` (healthchecks), `postgresql`, Lombok solo en entidades. Tests: JUnit 5, Mockito, AssertJ, `spring-security-test`, Testcontainers (PostgreSQL). | Decidido | Dueña de cada pom |
| Build | Cinco proyectos Maven independientes con Maven Wrapper (`mvnw`). `groupId` `ar.edu.utn.frc.club`; `artifactId` `club-commons`, `api-gateway`, `ms-socios`, `ms-equipamiento`, `ms-observaciones`. **Sin pom padre agregador**, para que en la defensa se vea el mecanismo del `.m2`. club-commons arranca en `1.0.0`. | Decidido | B |
| Paquetes | `ar.edu.utn.frc.club.<servicio>`. En cada servicio, un paquete por funcionalidad (no por capa); en ms-observaciones cada paquete tiene una dueña (sección 2.6). | Decidido | D |
| Idioma del código | Dominio en español, como en el documento v4 (`Reserva`, `EstadoReserva`, `FranjaHoraria`, `evaluar`); sufijos técnicos de Spring en inglés (`Controller`, `Repository`, `Service`). | Decidido | Todas |
| Estilo | DTOs como `record` de Java en un subpaquete `dto`; nunca se expone una entidad JPA en un controller. Mapeo a mano (métodos `desde(...)`), sin MapStruct. Inyección por constructor. Validación con Jakarta Validation y `@Valid`. Enums como `String` en la base (`@Enumerated(EnumType.STRING)`) y en JSON. | Decidido | Todas |
| Cliente HTTP | `RestClient` de Spring con timeout de conexión y de lectura de 3 s en la fábrica de requests, más `@Retry` y `@CircuitBreaker` de Resilience4j. Con un cliente síncrono el timeout se configura en el cliente, no con `TimeLimiter`. | Decidido | B |
| Persistencia | Una base `club`, esquemas `socios`, `equipamiento` y `observaciones`, un usuario por esquema con permisos solo sobre el suyo (y la base `keycloak` aparte). `ddl-auto: update` y `data.sql` idempotente (`INSERT ... ON CONFLICT DO NOTHING`) para datos de prueba. Configuración obligatoria para que funcione (sección 2.7). Sin Flyway. | Decidido | B (script), cada dueña su `data.sql` |
| Identificadores | `Socio.id` = `sub` del JWT (String). Visitante e instructor de una noche = `sub`. Demás entidades: `Long` autogenerado (`IDENTITY`). Entre servicios solo viajan ids. Entre esquemas no hay claves foráneas. | Decidido | — |
| Fechas | `Instant` en UTC en entidades y JSON (ISO-8601 con `Z`); conversión a hora argentina (`America/Argentina/Cordoba`) solo para mostrar. Un bean `java.time.Clock` en cada servicio; nadie llama a `Instant.now()` sin el `Clock`, así los tests fijan "ahora". | Decidido | D |
| FranjaHoraria | Intervalo semiabierto `[inicio, fin)`: dos turnos contiguos (20:00–21:00 y 21:00–22:00) no se superponen. Es un value object sin JPA (commons no depende de JPA): las entidades guardan `inicio` y `fin` como columnas y exponen `getFranja()`. | Decidido | B |
| Semana de R2 | Intervalo semiabierto `[lunes 00:00, lunes siguiente 00:00)` en hora argentina, el que contiene el inicio del turno (dominio v4, R2). | Decidido | A y D |
| Muestreo del cielo | Cada 30 minutos **incluyendo** inicio y fin del turno (un turno de 90 min = 4 muestras). No contradice que la franja sea semiabierta: la franja define superposiciones; el muestreo, qué instantes se evalúan, y evaluar el final es la opción conservadora. | Decidido | C |
| Errores | ProblemDetail de commons, igual en los tres servicios, con dos campos extra: `codigo` (por ejemplo `R8_ALTURA_MINIMA`) y, en los 422, `regla` (por ejemplo `R8`). Catálogo de códigos en el Anexo A.4. | Decidido | B |
| Reserva o inscripción ajena | **403** `PROHIBIDO`, igual en reservas y en inscripciones. Es más simple de explicar y de probar en la matriz de permisos. | Decidido | D |
| Swagger | springdoc en los tres servicios. Para verlo en desarrollo, un `docker-compose.override.yml` local (no se sube) que publica 8081–8083. Swagger agregado en el Gateway queda como extra. | Decidido | C |
| Tokens para probar | Postman o Bruno con OAuth 2.0 Authorization Code + PKCE contra `club-web` y client credentials contra `club-servicio`. **No** se habilita el password grant. **No** se usan archivos `.http` del REST Client de VS Code, que no soporta PKCE. | Decidido | A |
| Tests de repositorio | `@DataJpaTest` con Testcontainers PostgreSQL (las consultas usan esquemas y `ON CONFLICT`, que H2 no reproduce bien). Las cuatro ya tienen Docker. | Decidido | D, A, B |
| Imágenes Docker | Se compila en la máquina con `scripts/build-all.sh` y el Dockerfile solo copia el JAR (sección 8.3). | Decidido | B |
| CI | `.gitlab-ci.yml` que compila y testea, solo si el GitLab de la facultad tiene runners compartidos (sección 6.5). | Recomendación | C |

### 2.2 Seguridad: lo que tiene que ser igual en todos lados

- **Roles del realm:** `SOCIO`, `INSTRUCTOR`, `COMISION`, `VISITANTE`, `SERVICIO` (constantes en commons). Keycloak los pone en `realm_access.roles`; el conversor de commons los transforma en `ROLE_SOCIO`, etc., para que funcione `@PreAuthorize("hasRole('SOCIO')")`.
- **VISITANTE es el rol por defecto del realm** (se agrega a `default-roles-club`). Keycloak lo asigna a todo usuario nuevo, se autorregistre o lo dé de alta el club, así que socios, instructores y comisión también lo tienen. Es una decisión aceptada del dominio v4 (sección 9): cualquier persona con cuenta puede inscribirse en una noche pública. Los permisos se siguen controlando siempre por rol.
- **Clientes de Keycloak:** `club-web` público con Authorization Code + PKCE (personas) y `club-servicio` confidencial con client credentials y el rol `SERVICIO` en su service account (tareas programadas y acciones del sistema). Autorregistro habilitado en el realm.
- **Rutas públicas sin token:** `/actuator/health` y la documentación de Swagger (`/v3/api-docs/**`, `/swagger-ui/**`) son `permitAll` en los tres servicios y en el Gateway; todo lo demás exige JWT.
- **Respuestas 401 y 403:** como el 401 lo produce Spring Security antes de llegar a un controller, `club-commons/seguridad` (A) incluye un `AuthenticationEntryPoint` y un `AccessDeniedHandler` que escriben el mismo ProblemDetail (`NO_AUTENTICADO`, `PROHIBIDO`). El Gateway es WebFlux y no usa commons: C escribe el mismo formato con un `ServerAuthenticationEntryPoint`.
- **Qué token usa cada llamada:** se elige por método del cliente, no por contexto. `consultarElegibilidad`, `obtenerEquipo` y `buscarOperativos` reenvían el token de la usuaria si hay un pedido autenticado y, si no (tareas programadas), usan el de servicio. `registrarInasistencia`, `registrarHoras` y `reportarDanio` usan **siempre** el de servicio. Para las tareas programadas, que no tienen pedido HTTP, el token de servicio se obtiene con `AuthorizedClientServiceOAuth2AuthorizedClientManager` (el `DefaultOAuth2AuthorizedClientManager` falla fuera de un pedido).
- **Endpoints `/internal/**`:** las consultas aceptan el JWT reenviado de la usuaria o el de servicio; las acciones del sistema (sumar horas, registrar inasistencias, reportar el daño informado en un cierre, avisar eventos) exigen `hasRole('SERVICIO')`. El Gateway no enruta `/internal/**` (responde 404).
- **Emisor del token.** Postman obtiene el token en `http://localhost:8180`, pero dentro de Docker los servicios ven a Keycloak como `http://keycloak:8080`. Se fija el hostname público de Keycloak con `KC_HOSTNAME=http://localhost:8180`, y en el Gateway y en cada servicio se configuran `issuer-uri: http://localhost:8180/realms/club` (para validar `iss`) y `jwk-set-uri: http://keycloak:8080/realms/club/protocol/openid-connect/certs` (para bajar las claves por la red interna). Con `jwk-set-uri` presente, Spring no consulta a Keycloak al arrancar. El `token-uri` del cliente `club-servicio` usa la URL interna. Se verifica en la Fase 1.
- **Exportación del realm.** El realm se mantiene en `infra/keycloak/realm-club.json` y se importa al levantar (`start-dev --import-realm`). **No** se exporta desde la consola de administración: la exportación parcial no incluye usuarios y oculta los secretos. Se exporta dentro del contenedor:

```bash
docker compose exec keycloak /opt/keycloak/bin/kc.sh export \
  --realm club --users realm_file --file /tmp/realm-club.json
docker compose cp keycloak:/tmp/realm-club.json infra/keycloak/realm-club.json
```

  Antes de subirlo, A reemplaza el secreto real de `club-servicio` por el valor de desarrollo documentado en `.env.example` y revisa que no haya contraseñas reales.

### 2.3 Puertos, nombres y variables de entorno

| Contenedor | Nombre en la red | Puerto interno | Publicado al host |
|---|---|---|---|
| api-gateway | `api-gateway` | 8080 | 8080 |
| keycloak | `keycloak` | 8080 (management y health en 9000) | 8180 |
| ms-socios | `ms-socios` | 8081 | No |
| ms-equipamiento | `ms-equipamiento` | 8082 | No |
| ms-observaciones | `ms-observaciones` | 8083 | No |
| postgres | `postgres` | 5432 | No (solo en el override local) |

Variables en `.env` (no se sube) con un `.env.example` sin valores reales: contraseña de postgres, una contraseña por usuario de esquema, `KC_BOOTSTRAP_ADMIN_USERNAME` y `KC_BOOTSTRAP_ADMIN_PASSWORD` (Keycloak 26), secreto del cliente `club-servicio`, y las URLs base de Horizons y Open-Meteo (sirven para simular caídas apuntándolas a una URL inválida).

**Healthchecks [Decidido].** La imagen de Keycloak 26 no trae `curl`. Se habilita `KC_HEALTH_ENABLED=true` y el chequeo usa bash contra el puerto de management:

```yaml
healthcheck:
  test: ["CMD-SHELL", "exec 3<>/dev/tcp/localhost/9000 && echo -e 'GET /health/ready HTTP/1.1\\r\\nHost: localhost\\r\\nConnection: close\\r\\n\\r\\n' >&3 && grep -q '\"UP\"' <&3"]
  interval: 10s
  retries: 15
  start_period: 30s
```

Postgres usa `pg_isready`. Los servicios exponen `spring-boot-starter-actuator` con `/actuator/health` y su healthcheck usa `wget` o el mismo truco de bash según la imagen. Con esto `depends_on: condition: service_healthy` funciona y se cumple el criterio "todos los contenedores healthy".

Versiones de imagen fijas, nunca `latest`: `postgres:17`, `quay.io/keycloak/keycloak:26.6.4` (o la 26.x vigente al crear el repo, fijada en `docker-compose.yml`).

### 2.4 Contratos entre servicios (REST interno)

Los JSON exactos de cada contrato están en el **Anexo A**; en la Fase 1 cada proveedora los copia a `docs/contratos/<servicio>.md`. Los DTO no van en commons: cada consumidora tiene su propio `record` (commons no lleva modelo de dominio).

| Ruta interna | Dueña | La usa | Token | Respuesta |
|---|---|---|---|---|
| `GET /internal/socios/{sub}/elegibilidad?habilitacion=X` | A | D (proceso A), B (reasignación) | Usuaria o servicio | `ElegibilidadDTO`; 404 si no existe |
| `POST /internal/socios/{sub}/inasistencias` | A | B (cierre), D (cancelación tardía) | Servicio | 201, o 200 si esa reserva ya estaba registrada |
| `GET /internal/equipos/{id}` | B | D (proceso A y reevaluación), A (noches), B (reasignación) | Usuaria o servicio | `EquipoDTO` |
| `GET /internal/equipos?tipo=&aptitud=&estado=OPERATIVO` | B | B (equivalentes), A (noches) | Usuaria o servicio | Lista de `EquipoDTO` |
| `POST /internal/equipos/{id}/horas` | B | B (cierre) | Servicio | 200 con `estado` y `horasUso`; idempotente por `reservaId` |
| `POST /internal/equipos/{id}/danios` | B | B (cierre) | Servicio | 201; idempotente por `reservaId` |
| `POST /internal/eventos/equipos-no-operativos` (en ms-observaciones) | B | ms-equipamiento | Servicio | 202 después de procesar el evento; repetirlo es seguro |

### 2.5 Contratos dentro de ms-observaciones (interfaces Java)

En la Fase 1, D crea cada interfaz y su implementación falsa (`Fake...`, con datos fijos) en el paquete de la dueña; al fusionarse, ese código pasa a ser de la dueña. Las falsas llevan `@Profile("fake")` y las reales `@Profile("!fake")`, para que nunca haya dos beans de la misma interfaz. La dueña escribe la real y borra la falsa cuando la integra; quien la usa no cambia su código. Las firmas exactas están en el Anexo A.6.

| Interfaz | Dueña | La usan | Métodos mínimos |
|---|---|---|---|
| `EvaluadorFactibilidad` | C | D, A | `evaluar`, `evaluarCielo`, `evaluarClima` → `ResultadoEvaluacion` |
| `SociosClient` | A | D, B | `consultarElegibilidad`, `registrarInasistencia` |
| `EquipamientoClient` | B | D, A, B | `obtenerEquipo`, `buscarOperativos`, `registrarHoras`, `reportarDanio` |
| `ReservaConsultas` | D | A, B | `equipoTieneReservaActiva(equipoId, franja, excluirReservaId)`, `futurasActivasDeEquipo(equipoId)`, `pendientesDeCierre(limite)` |
| `ReservaComandos` | D | B | `guardar(reserva)`: persiste los cambios de estado que hace B (reasignación y cierre); solo depende del repositorio |
| `NocheConsultas` | A | D, B | `equipoComprometido(equipoId, franja)`, `instructorComprometido(sub, franja)` |
| `NochePublicaService` | A | D, B | `quitarEquipo(equipoId)` (R20), `evaluarNochesProximas()` (R19), `finalizarNochesTerminadas()` |
| `Reserva` (métodos de State) | D | B, D | `confirmar`, `dejarCondicional`, `pasarAReacomodo`, `reasignar`, `cancelar`, `finalizar`, `finalizarAutomaticamente`, `registrarEvaluacion` |
| `ReasignacionService` | B | D | `procesarEquipoNoOperativo(equipoId)`, `reintentar(reserva)` |
| `CierreService` | B | D | `cerrarAutomaticamente(Instant ahora)` (cierre automático del proceso B) |
| `AvisoService` | D | A, B, D | `avisarSocio(reserva, mensaje)`, `avisarVisitante(inscripcion, mensaje)`: guarda el aviso y lo registra en el log |

### 2.6 Estructura del repositorio y dueñas de archivos

Un solo repositorio con los cinco proyectos en carpetas hermanas. La dueña crea y aprueba los cambios de ese archivo (sección 6.4).

```
tpi-club-astronomico/
├── README.md                                  D
├── CLAUDE.md                                  D (contenido acordado entre todas)
├── CONTRIBUTING.md                            B (se redacta entre todas en la Fase 0)
├── .gitignore  .gitattributes  .env.example   B
├── docker-compose.yml                         B
├── scripts/build-all.sh                       B
├── .gitlab/merge_request_templates/Default.md B
├── .gitlab-ci.yml                             C (si hay runners)
├── infra/
│   ├── postgres/init/01-esquemas.sql          B
│   └── keycloak/realm-club.json               A
├── club-commons/                              B (pom, error/, tiempo/) · A (seguridad/)
├── api-gateway/                               C
├── ms-socios/                                 A
├── ms-equipamiento/                           B
├── ms-observaciones/                          D (pom.xml, application.yml, config/SeguridadConfig)
│   ├── src/main/resources/
│   │   ├── application.yml                    D (importa los cuatro de abajo)
│   │   ├── reservas.yml                       D
│   │   ├── factibilidad.yml                   C
│   │   ├── clientes.yml                       B
│   │   ├── noches.yml                         A
│   │   └── data-catalogo.sql                  C (catálogo y sitio; `spring.sql.init.data-locations`)
│   └── src/main/java/ar/edu/utn/frc/club/observaciones/
│       ├── reserva/ reevaluacion/ aviso/                                 D
│       ├── catalogo/ factibilidad/ astro/ externo/                       C
│       ├── cierre/ reasignacion/ cliente/equipamiento/ config/ClientesHttpConfig   B
│       └── noche/ cliente/socios/                                        A
└── docs/
    ├── dominio-v4.pdf  dominio-v4.md  plan-v2.md  C1_contexto.png  C2_contenedores.png
    ├── contratos/      socios.md (A) · equipamiento.md y eventos.md (B) · interfaces-observaciones.md (D)
    ├── decisiones/     un archivo por decisión
    ├── integrantes/    a/  b/  c/  d/
    ├── procesos/       recorridos de punta a punta (sección 7)
    └── pruebas/        colecciones de Postman o Bruno por proceso
```

Cada proyecto tiene su `Dockerfile`, cuya dueña es la del proyecto. La configuración de cachés de ms-observaciones (`CacheManager` propio, sección C.6) está en `externo/cache/` y es de C. La configuración de ms-observaciones se parte con `spring.config.import: classpath:reservas.yml,classpath:factibilidad.yml,classpath:clientes.yml,classpath:noches.yml`. Cada integrante edita solo su archivo de parámetros; así se elimina el conflicto más frecuente en un servicio compartido.

### 2.7 Configuración de persistencia que tiene que estar en los tres servicios

Con `ddl-auto: update` y `data.sql` hay dos trampas: Spring ejecuta `data.sql` **antes** de que Hibernate cree las tablas, y contra PostgreSQL (una base no embebida) directamente **no** lo ejecuta. Sin estas líneas los datos de prueba no se cargan:

```yaml
spring:
  datasource:
    url: jdbc:postgresql://postgres:5432/club?currentSchema=socios   # el esquema de cada servicio
    username: ${SOCIOS_DB_USER}
    password: ${SOCIOS_DB_PASSWORD}
  jpa:
    hibernate.ddl-auto: update
    properties.hibernate.default_schema: socios
    defer-datasource-initialization: true    # data.sql después de Hibernate
  sql:
    init.mode: always                        # ejecutar data.sql también en PostgreSQL
```

Los `data.sql` insertan ids explícitos (los de la sección 2.8). Como las columnas son `generated by default as identity`, la secuencia no avanza sola y el primer `POST` fallaría por clave duplicada: cada `data.sql` termina con `SELECT setval(pg_get_serial_sequence('<tabla>', 'id'), (SELECT MAX(id) FROM <tabla>));` por cada tabla con datos. En ms-observaciones el archivo es `data-catalogo.sql` (`spring.sql.init.data-locations: classpath:data-catalogo.sql`).

El script `01-esquemas.sql` crea cada esquema con su usuario como dueño (`CREATE SCHEMA socios AUTHORIZATION socios_user;`) y le revoca el acceso a los demás. El criterio de la etapa 4 (sección 8.2) comprueba que con el usuario de ms-socios no se puede leer el esquema `observaciones`.

### 2.8 Datos de prueba comunes

Los `sub` se fijan en `realm-club.json` y se repiten en el `data.sql` de ms-socios, así el token coincide con el socio. Contraseña de todos en desarrollo: `club123`. Todos tienen además VISITANTE por ser el rol por defecto (diez usuarios en total).

| Usuario | `sub` | Rol propio | Datos en ms-socios | Sirve para probar |
|---|---|---|---|---|
| `socio.inicial` | `11111111-1111-1111-1111-111111111111` | SOCIO | INICIAL, cuota al día, habilitación BASICA | Cupo de 1 (R2) |
| `socio.pleno` | `22222222-2222-2222-2222-222222222222` | SOCIO | PLENO, cuota al día, BASICA | Caso normal del proceso A |
| `socio.investigador` | `33333333-3333-3333-3333-333333333333` | SOCIO | INVESTIGADOR, cuota al día, AVANZADA | R3 con el telescopio principal |
| `socio.moroso` | `44444444-4444-4444-4444-444444444444` | SOCIO | PLENO, cuota no al día, BASICA | R1 (422) |
| `socio.suspendido` | `55555555-5555-5555-5555-555555555555` | SOCIO | PLENO, cuota al día, BASICA, suspensión desde `now()` hasta `now() + interval '30 days'` | R1 (422) |
| `socio.inactivo` | `aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa` | SOCIO | PLENO, estado INACTIVO, BASICA | R1 (422) |
| `instructor` | `66666666-6666-6666-6666-666666666666` | INSTRUCTOR | No es socio | Gestión, cierre, noches |
| `instructor2` | `88888888-8888-8888-8888-888888888888` | INSTRUCTOR | No es socio | Instructor superpuesto (R18) |
| `comision` | `77777777-7777-7777-7777-777777777777` | COMISION | No es socio | ABM de socios |
| `visitante` | `99999999-9999-9999-9999-999999999999` | VISITANTE | No es socio | Proceso D sin autorregistrarse en cada clon limpio |

Equipos (`data.sql` de ms-equipamiento, dueña B):

| id | Nombre | Tipo | Aptitud | Habilitación | Viento máx. | Mantenimiento cada |
|---|---|---|---|---|---|---|
| 1 | Telescopio principal 300 mm | TELESCOPIO | AMBAS | AVANZADA | 25 km/h | 40 h |
| 2 | Refractor 80 mm | TELESCOPIO | PLANETARIA | BASICA | 30 km/h | 60 h |
| 3 | Dobson 200 mm A | TELESCOPIO | CIELO_PROFUNDO | BASICA | 20 km/h | 40 h |
| 4 | Dobson 200 mm B | TELESCOPIO | CIELO_PROFUNDO | BASICA | 20 km/h | 40 h |
| 5 | Cámara de astrofotografía (montada en su telescopio) | CAMARA | CIELO_PROFUNDO | AVANZADA | 20 km/h | 80 h |

Los dos Dobson son equivalentes a propósito, para probar la reasignación (R16).

Catálogo (`data-catalogo.sql` de ms-observaciones, dueña C). Sitio id 1: el del club, con las coordenadas (latitud, longitud y altitud) de la prueba técnica; C las copia de su código en la Fase 1 y las escribe en esta fila y en `docs/contratos/interfaces-observaciones.md`, porque el fixture de 26,18° depende de ellas.

| id | Objeto | Fuente | Dato | Categoría |
|---|---|---|---|---|
| 1 | Luna | HORIZONS | `301` | BRILLANTE |
| 2 | Marte | HORIZONS | `499` | BRILLANTE |
| 3 | Júpiter | HORIZONS | `599` | BRILLANTE |
| 4 | Saturno | HORIZONS | `699` | BRILLANTE |
| 5 | M31 (Andrómeda) | CATALOGO | AR 00h42m44s, Dec +41°16′ | CIELO_PROFUNDO |
| 6 | M42 (Orión) | CATALOGO | AR 05h35m17s, Dec −05°23′ | CIELO_PROFUNDO |
| 7 | M8 (Laguna) | CATALOGO | AR 18h03m37s, Dec −24°23′ | CIELO_PROFUNDO |
| 8 | M13 (Hércules) | CATALOGO | AR 16h41m41s, Dec +36°28′ | CIELO_PROFUNDO |
| 9 | M104 (Sombrero) | CATALOGO | AR 12h39m59s, Dec −11°37′ | CIELO_PROFUNDO |

Estos ids son los que usa la colección E2E y los ejemplos del Anexo A.

## 3. División del trabajo

Cada integrante es dueña de una porción vertical: un área del dominio completa, desde su servicio o paquete hasta sus pruebas, su documentación y una pieza de la infraestructura o la seguridad. Todas programan dentro de ms-observaciones, porque ahí está la mitad de la lógica.

- **A — Identidad, socios y noches públicas.** Keycloak, la parte de seguridad de commons, ms-socios, el cliente de socios y el proceso D.
- **B — Equipamiento, base común y proceso C.** Repositorio e infraestructura, commons (errores y FranjaHoraria), ms-equipamiento, clientes HTTP con tokens, cierre de sesión (manual y automático) y reasignación.
- **C — Factibilidad astronómica y APIs externas.** Gateway, catálogo, adaptador de Horizons, Open-Meteo, cálculo local de coordenadas y reglas R8–R11 con Strategy.
- **D — Reservas.** Esqueleto de ms-observaciones, ciclo de vida con State, proceso A, propiedad y cancelación (R15) y reevaluación horaria (proceso B).

### Integrante A

| Componente | Responsabilidades | Depende de | Pruebas | Criterio de aceptación |
|---|---|---|---|---|
| Keycloak + `club-commons/seguridad` | Realm `club`; roles SOCIO, INSTRUCTOR, COMISION, VISITANTE, SERVICIO; VISITANTE en los roles por defecto; cliente `club-web` (PKCE) y `club-servicio` (client credentials con SERVICIO); autorregistro; los diez usuarios de la sección 2.8 con sus `sub` fijos; exportación con `kc.sh export` (2.2); constantes de roles y conversor `realm_access.roles` → `ROLE_*` | Compose de B; pom de commons (B) | Token de cada usuario con sus roles; token de servicio; registro de un visitante nuevo; test unitario del conversor con un `Jwt` armado a mano | Con `docker compose up` desde cero, cada usuario trae los roles correctos y los tres servicios autorizan con `hasRole` |
| ms-socios | Socio, Habilitacion, Inasistencia, Suspension; ABM de socios, cuota, categoría y sanciones por COMISION; habilitaciones por INSTRUCTOR; R1, R3, R4 (3 inasistencias en 90 días → 30 días), cupo por categoría de R2 como parámetro; endpoints internos de elegibilidad e inasistencias (idempotente por `reservaId`); Swagger | Commons (B); realm (A) | Unitarios de R4 (2 y 3 inasistencias; una a 91 días no cuenta), R1 y R3; `@WebMvcTest` con `jwt()` por rol; 403 si un SOCIO pide la elegibilidad de otro | La elegibilidad responde bien para los seis socios de prueba; la tercera inasistencia crea la suspensión |
| ms-observaciones `cliente/socios` | `SociosClient` con DTO propios, Resilience4j y traducción de fallas a `ServicioNoDisponibleException` (503) | `ClientesHttpConfig` (B) | `MockRestServiceServer`: 200, 404, timeout → 503 | A reemplaza el fake por el real y D no cambia `ReservaService` |
| ms-observaciones `noche` (proceso D) | NochePublica e Inscripcion; `NocheConsultas` (solo repositorio); crear noche (R18: ≥ 48 h, equipos operativos y libres de reservas y de otras noches, un instructor por equipo guardado por `sub` y nombre, instructor sin noches superpuestas, cupo = equipos × visitantes por equipo); la noche no se modifica; pasar a CHARLA a mano (INSTRUCTOR); inscribirse y cancelar (rol VISITANTE, propiedad, una por noche, hasta el inicio); lista de espera y promoción; R19 con el viento más bajo de los equipos (sin datos: sigue PROGRAMADA y avisa); CHARLA libera equipos; R20, y si se quita el último equipo pasa a CHARLA; FINALIZADA; `/api/noches` | `EquipamientoClient` (B), `evaluarClima` (C), `ReservaConsultas` y `AvisoService` (D) | Unitarios: cupo, promoción, R20 (24 confirmadas y 3 en espera → cupo 16), último equipo → CHARLA, 47 h 59 min rechaza, instructor superpuesto, segunda inscripción de la misma persona → 409; E2E en el perfil `demo` (sección 8.5) con los usuarios de prueba y un autorregistro | Recorrido E2E del proceso D por el Gateway sin errores |

### Integrante B

| Componente | Responsabilidades | Depende de | Pruebas | Criterio de aceptación |
|---|---|---|---|---|
| Repositorio e infraestructura | Crear el proyecto GitLab y la estructura; `.gitignore`, `.gitattributes`, `.env.example`, `CONTRIBUTING.md`, plantilla de MR; `docker-compose.yml` (red interna, healthchecks de 2.3, solo 8080 y 8180 publicados); script de Postgres (3 esquemas, 3 usuarios, 2.7); `scripts/build-all.sh` | Acuerdos de la Fase 0 | `docker compose up` en un clon limpio; todos los contenedores healthy | Otra integrante clona y levanta todo siguiendo solo el README |
| club-commons (pom, `error/`, `tiempo/`) | ProblemDetail, excepciones base (regla violada 422, no encontrado 404, conflicto 409, servicio no disponible 503, prohibido 403) y manejador global (400 de validación con detalle por campo; 403 de `AccessDeniedException`); `FranjaHoraria` (validación, `seSuperpone`, `duracion`, `contiene`, `muestras(Duration)` con extremos incluidos) | — | Unitarios de FranjaHoraria con bordes (contiguas, iguales, una dentro de otra, muestras de un turno de 90 min = 4); test del manejador | Los tres servicios compilan contra el JAR del `.m2`, sin código copiado |
| ms-equipamiento | Equipo, RegistroDanio, EventoPendiente; ABM y mantenimiento por INSTRUCTOR; consulta por SOCIO, INSTRUCTOR y COMISION; R5; R6 (horas → EN_MANTENIMIENTO); R7 (daño → FUERA_DE_SERVICIO); fin de mantenimiento y reparación → OPERATIVO; evento pendiente en la misma transacción y tarea que reintenta el aviso con token de servicio; endpoints internos (idempotentes donde lo dice el Anexo A) | Commons; `club-servicio` (A) | Unitarios de R6 en el límite (39,5 h no cambia; 40 h sí) y R7; si la transacción falla no queda evento; con ms-observaciones detenido el evento sigue pendiente | Al levantar ms-observaciones después de una caída, el aviso se entrega y el evento se marca entregado |
| ms-observaciones `config/ClientesHttpConfig` + `cliente/equipamiento` | `RestClient` con timeouts; interceptor que reenvía el JWT de la usuaria o pide el token de servicio (`OAuth2ClientHttpRequestInterceptor` con el registro `club-servicio`); configuración común de Resilience4j en `clientes.yml`; `EquipamientoClient` | Realm (A) | Consultas con usuaria autenticada reenvían su token; acciones del sistema y tareas programadas usan el de servicio (2.2) | A y D llaman a los clientes sin manejar tokens a mano |
| ms-observaciones `cierre` + `reasignacion` (proceso C) | Cierre de sesión (SOCIO dueño o INSTRUCTOR: asistencia, horas, daño) → FINALIZADA, horas e inasistencia con token de servicio; **cierre automático** (`CierreService.cerrarAutomaticamente`: FINALIZADA con indicador, 24 h después del turno, sin horas ni inasistencia; lo llama la tarea de D); endpoint interno de eventos (idempotente); `ReasignacionService` (equivalente operativo, apto, mismo tipo, **libre de reservas y de noches programadas**, habilitación confirmada; vuelve al estado anterior o cancela con EQUIPO_NO_DISPONIBLE; si ms-socios no responde, queda REACOMODO_PENDIENTE); llamada a `quitarEquipo` (R20); si ms-equipamiento o ms-socios no responden durante un cierre, 503 y la reserva queda como estaba (las llamadas remotas van antes de guardar el cambio local) | State, `ReservaConsultas`, `ReservaComandos` y `AvisoService` (D), `SociosClient`, `NocheConsultas` y `NochePublicaService` (A), catálogo (C) | Unitarios: hay equivalente, el equivalente está en una noche, no hay, ms-socios caído; cierre automático a 23 h no actúa y a 25 h sí; E2E: daño en un cierre → reserva futura reasignada | Las variantes del proceso C funcionan de punta a punta |

### Integrante C

| Componente | Responsabilidades | Depende de | Pruebas | Criterio de aceptación |
|---|---|---|---|---|
| api-gateway | Rutas por los seis prefijos del dominio v4 (Anexo A.1); resource server; 401 con ProblemDetail sin token, vencido o con firma inválida; `/internal/**` sin ruta; `docker-compose.demo.yml` con el servidor falso de APIs externas (8.5) | Realm (A), compose (B) | Token válido, vencido, ausente; ruta interna | Sin token → 401; con token llega al servicio; con token válido, `/internal/...` → 404 |
| ms-observaciones `catalogo` | ObjetoCeleste (fuente, categoría, id de Horizons o ascensión recta y declinación) y SitioObservacion; ABM por INSTRUCTOR, consulta por SOCIO, INSTRUCTOR y COMISION; validación según la fuente; datos de prueba de 2.8 | Esqueleto de D | 400 si un objeto HORIZONS no tiene id o uno CATALOGO no tiene coordenadas | D crea reservas sobre objetos reales del catálogo |
| `externo/horizons` (Adapter) y `externo/cache` | `CacheManager` propio con una configuración por caché (C.6); `ProveedorEfemerides` + `HorizonsAdapter`: arma la URL, parsea entre `$$SOE` y `$$EOE` a `Posicion`, lanza `ErrorRespuestaExterna`; caché sin vencimiento con clave comando, sitio, inicio, fin y paso; Resilience4j | — | Respuestas reales guardadas como fixtures (Marte, Sol, Luna) y una sin marcas | Con el fixture de la prueba técnica devuelve 26,18° de elevación y 40,06° de azimut a las 08:30 UTC del 20/10/2026 |
| `externo/openmeteo` + `astro` | Cliente de Open-Meteo con caché de 1 h; filas que se superponen con la franja y peor valor; `CalculadoraCoordenadas`: ascensión recta y declinación → elevación con latitud, longitud e instante | — | Turno que cruza la medianoche UTC; peor valor; elevación de un objeto conocido contra Horizons o Stellarium con una tolerancia de 0,5° | Las pruebas del cálculo pasan dentro de la tolerancia |
| `factibilidad` (Strategy) | `ReglaFactibilidad`; `AlturaMinima` (R8), `SolBajoHorizonte` (R9), `LunaFavorable` (R10), `ClimaAceptable` (R11); `EvaluadorFactibilidad` con lista de reglas por categoría y muestreo de 2.1; fuera de alcance o sin datos → advertencias de R12; parámetros con `@ConfigurationProperties` | Horizons, Open-Meteo, astro | Todos los valores límite del dominio v4; Sol a −18° y −6° en cada categoría; Luna al 51% sobre y bajo el horizonte | Todos los valores límite son tests que pasan |

### Integrante D

| Componente | Responsabilidades | Depende de | Pruebas | Criterio de aceptación |
|---|---|---|---|---|
| ms-observaciones base + `aviso` | Proyecto con las dependencias acordadas; `SeguridadConfig` (resource server, `@EnableMethodSecurity`, conversor de commons); bean `Clock`; `application.yml` que importa los archivos por área; interfaces y fakes de la Fase 1; `AvisoService` | Commons (B), realm (A) | Endpoint protegido por el Gateway con y sin token | Las otras tres compilan y trabajan en sus paquetes desde la Fase 1 |
| `reserva` (State) | Reserva con todos sus campos (dominio v4, sección 4); la interfaz `EstadoReservaState` con una clase por estado (`EstadoConfirmada`, `EstadoCondicional`...) y el enum `EstadoReserva` para la base y el JSON; transiciones de la tabla de la sección 11 del dominio v4, **incluidas** las de REACOMODO_PENDIENTE a CANCELADA (por el socio y al llegar el turno) y el cierre automático; transición inválida → 409; `ReservaConsultas` y `ReservaComandos` (solo repositorio) | Commons | Un test por transición válida y al menos una inválida por estado (cerrar una REACOMODO_PENDIENTE, cancelar una FINALIZADA) | Ninguna transición fuera de la tabla es posible |
| `reserva` (proceso A, R15) | Crear y modificar (pasos 1–7; reglas de modificación en C.1): R13, R17 contra reservas y noches (`NocheConsultas`), R5, R1, R3 y R2 en ese orden, conteo de R2 con la semana de 2.1, evaluador; CONFIRMADA, CONDICIONAL, 422, 409 o 503; modificar sin perder la reserva si falla. Consultar (SOCIO las propias; INSTRUCTOR y COMISION todas) y cancelar por propiedad (403 si es ajena); menos de 3 h → inasistencia salvo CLIMA_DESFAVORABLE o REACOMODO_PENDIENTE | Fakes en la Fase 2; clientes reales de A y B y evaluador de C en la Fase 3 | 1 h 59 min rechaza y 2 h pasa; superposición con reserva y con noche → 409; cupo agotado 422; ms-socios caído 503; reserva ajena 403; cancelación a 2 h 59 min con y sin advertencia | Recorrido E2E del proceso A con sus cinco resultados |
| `reevaluacion` (proceso B) | Tarea cada hora con token de servicio y cron configurable (`reevaluacion.cron`); en orden: estado del equipo y reintento de reacomodo (B), REACOMODO_PENDIENTE con turno empezado → CANCELADA EQUIPO_NO_DISPONIBLE, cielo pendiente (C) → NO_VIABLE, clima: CONFIRMADA (solo si el cielo y el clima están verificados), CLIMA_DESFAVORABLE o cancelación CLIMA (R14), ESTADO_NO_CONFIRMADO si Open-Meteo falla, aviso solo si cambian las advertencias; llamadas a `cerrarAutomaticamente` (B) y a noches (A) | `ReasignacionService`, `CierreService` y `EquipamientoClient` (B), evaluador (C), `NochePublicaService` (A) | Con `Clock` fijo: 25 h y 23 h antes del turno; Open-Meteo caído nunca cancela; CONDICIONAL que pasa a CONFIRMADA; REACOMODO_PENDIENTE al llegar el turno → CANCELADA | Con el cron cada minuto en el perfil `demo`, se ven las transiciones esperadas |

### Tareas compartidas, también con dueña

| Tarea | Responsable | Por qué ella |
|---|---|---|
| Matriz de autorización probada fila por fila (sección 9 del dominio v4) | A | Es dueña de los roles |
| Pruebas con servicios internos detenidos | B | Es dueña de los clientes HTTP y del aviso |
| Pruebas con APIs externas caídas o con respuestas inválidas | C | Es dueña de los adaptadores |
| README general, índice de la documentación y colección E2E del proceso A | D | Es la integradora del proceso más transversal |
| Mantener C1 y C2 alineados con lo desplegado | C | Su porción tiene menos dependencias y le deja margen |
| Verificación de despliegue desde un clon limpio en cada hito | Rota: A, C, D (nunca B, autora del compose) | Quien no escribió la infraestructura encuentra lo que falta en el README |
| Datos de prueba coherentes entre servicios (sección 2.8) | A (usuarios y socios), B (equipos), C (catálogo) | Cada una conoce sus ids |

## 4. Por qué la distribución es equitativa

Las cuatro porciones suman entre 10 y 10,25 puntos relativos, con una diferencia máxima de 0,25 punto (2,5%). Un punto es una funcionalidad acotada con sus pruebas y su documentación, ponderada por dificultad, cantidad de reglas, configuración, integración y riesgo de depuración. No son horas: sirven para comparar y se recalibran al final de la Fase 2.

| Integrante | Bloques (puntos) | Total | Riesgo principal | Cómo se compensa |
|---|---|---|---|---|
| A | Keycloak 1,5 · seguridad de commons 0,5 · ms-socios 3 · SociosClient 0,5 · noches públicas 4 · matriz de autorización 0,5 | 10 | Keycloak es lo que más se traba al principio y bloquea el esqueleto | Si Keycloak se demora, B y C la ayudan a depurar en la Fase 1 |
| B | Repo e infraestructura 1,5 · commons 1 · ms-equipamiento con evento pendiente 3 · clientes HTTP con tokens 1 · cierre y reasignación 3 · cierre automático 0,25 · pruebas con servicios caídos 0,5 | 10,25 | Arranca primero y todas dependen de eso | Lo que hace primero es chico y conocido; su código de negocio grande llega en la Fase 4 |
| C | Gateway 1 · catálogo 1 · Horizons 2,5 · Open-Meteo 1 · cálculo local 1,5 · Strategy 2 · pruebas de APIs caídas 0,5 · C1 y C2 0,5 | 10 | El cálculo de coordenadas y el parseo de Horizons tienen matemática y formato poco familiares | Es la porción con menos dependencias: avanza desde el primer día con fixtures |
| D | Esqueleto y avisos 1 · State 2,25 · proceso A 3 · R15 1 · reevaluación 2,5 · README y E2E del proceso A 0,5 | 10,25 | Es la que más depende de las otras tres | Programa contra fakes desde la Fase 2; lidera los hitos de integración, pero participan todas |

Cómo quedó repartido lo transversal:

- **Seguridad:** A (realm, roles, matriz), C (Security Filter del Gateway), B (token de servicio y endpoints internos con SERVICIO), D (propiedad de R15 y seguridad de ms-observaciones).
- **Configuración y despliegue:** B (compose y Postgres), A (Keycloak), C (Gateway), D (configuración de ms-observaciones); la verificación de clon limpio rota.
- **Integración:** cada hito tiene una líder distinta (sección 8).
- **Documentación:** cada una documenta lo suyo y escribe el recorrido de un proceso que no programó (sección 7).
- **Resiliencia:** B (servicios internos) y C (APIs externas).

Si al final de la Fase 2 alguien va claramente adelantada, toma un extra de esta lista en vez de "ayudar en general": Swagger agregado en el Gateway, pipeline de GitLab CI o la colección E2E de fallas.

## 5. Orden de implementación, calendario y tareas paralelas

Solo hay dos momentos en los que alguien espera de verdad: la Fase 0 (todas juntas) y el commons 1.0 de la Fase 1, que es chico. Desde la Fase 2 las cuatro programan en paralelo contra contratos y fakes, y los componentes reales se enchufan en tres hitos de integración.

**Implementar no es integrar.** D puede programar el proceso A completo en la Fase 2 usando `FakeSociosClient` y `FakeEvaluadorFactibilidad`; lo que necesita terminado no es el trabajo de A o C, sino el contrato acordado. La integración real ocurre en el Hito 1.

### 5.1 Calendario

Supone que la Fase 0 es la semana del lunes 26/10/2026 y siete semanas de trabajo. **Ajustar las fechas a la fecha de entrega de la cátedra** apenas se conozca, manteniendo el orden y comprimiendo primero F5 y F6, nunca F0 ni F1.

| Semana | Fechas | Fase | Hito al cierre de la semana |
|---|---|---|---|
| 1 | 26/10 – 01/11 | F0 Acuerdos y repo · inicio de F1 | Repo creado, cuatro commits de prueba fusionados por MR, decisiones ratificadas |
| 2 | 02/11 – 08/11 | F1 Contratos y esqueleto que camina | Esqueleto que camina (etapa 2) y contratos aprobados (etapa 3) |
| 3 | 09/11 – 15/11 | F2 Núcleo de cada dominio | Cada integrante con al menos un MR de negocio fusionado |
| 4 | 16/11 – 22/11 | F2 (cierre) · F3 Hito 1 | Hito 1: proceso A real (etapa 5) |
| 5 | 23/11 – 29/11 | F4 Procesos C, B y D | Hito 2 (proceso C) y Hito 3a (proceso B) |
| 6 | 30/11 – 06/12 | F4 (cierre) · F5 Endurecimiento | Hito 3b (proceso D), seguridad, validaciones y Swagger (etapas 9–11) |
| 7 | 07/12 – 13/12 | F5 (cierre) · F6 Ensayo de defensa | Despliegue limpio final (etapa 12), tag `entrega-final` |

### 5.2 Fases

| Fase | Objetivo | Responsables | En paralelo | Para pasar a la siguiente |
|---|---|---|---|---|
| F0 · Acuerdos y repositorio | Ratificar las decisiones de la sección 2 y crear el repo | Todas en reunión; B crea el repo | Cada una instala JDK 21, Docker Desktop y Git, clona y configura su email | Las cuatro clonaron, hicieron un commit de prueba en su rama y se fusionó por MR |
| F1 · Contratos y esqueleto que camina | Que todo levante y que los contratos estén escritos antes del código de negocio | B: compose, Postgres, commons 1.0 · A: realm y seguridad de commons · C: Gateway · D: esqueleto de ms-observaciones con interfaces y fakes · A y B: esqueleto de su servicio · Todas: `docs/contratos/` copiados del Anexo A | Todo es independiente salvo commons, que necesitan los tres servicios para compilar | Con token 200, sin token 401, `/internal` con token 404; commons 1.0 en `.m2`; contratos aprobados por proveedora y consumidora |
| F2 · Núcleo de cada dominio | Cada una construye su lógica central con pruebas unitarias | A: ms-socios · B: ms-equipamiento con evento pendiente · C: catálogo primero, luego Horizons, Open-Meteo, cálculo local y Strategy · D: State y proceso A contra fakes | Las cuatro, totalmente | Cada integrante fusionó al menos dos MR revisados; los contratos no cambiaron o se actualizaron con la consumidora |
| F3 · Hito 1: proceso A real | Reemplazar los fakes del proceso A por las piezas reales | D lidera; A (`SociosClient`), B (`ClientesHttpConfig`, `EquipamientoClient`), C (evaluador real) | C suma cachés y Resilience4j; A empieza noches; B empieza cierre y reasignación; D empieza R15 | Los cinco resultados del proceso A reproducidos desde la colección E2E |
| F4 · Procesos C, B y D | Completar los procesos que cruzan servicios | B lidera el Hito 2 (proceso C); D el Hito 3a (reevaluación); A el Hito 3b (noches) | C cubre fallas de APIs y valores límite | Recorridos E2E de los tres procesos verdes; clon limpio verificado por la integrante de turno |
| F5 · Endurecimiento | Errores, validaciones, seguridad, fallas, Swagger y despliegue | Todas, cada una sobre lo suyo; A matriz, B servicios caídos, C APIs caídas, D README | Totalmente | Despliegue desde clon limpio con las cuatro presentes, sin pasos fuera del README |
| F6 · Ensayo de defensa | Que cualquiera explique cualquier parte | Todas | Lectura cruzada y simulacros (puede empezar desde F3) | Ninguna pregunta de la sección 9 queda sin respuesta propia |

### 5.3 Qué necesita cada una para empezar su parte

| Integrante | Puede empezar apenas tiene | No necesita esperar a |
|---|---|---|
| A | F0 cerrada (realm); commons 1.0 (ms-socios); interfaces de la Fase 1 (noches) | Que ms-equipamiento o el evaluador existan: usa fakes |
| B | F0 cerrada (repo, compose, commons); el contrato de eventos | Que ms-observaciones tenga reservas reales: el cierre se prueba con reservas creadas en el test |
| C | F0 cerrada; los fixtures de la prueba técnica y el contrato de `ResultadoEvaluacion` | Nada más: su porción no depende de otros servicios |
| D | Commons 1.0; interfaces y fakes acordados; catálogo de C (o un objeto de prueba en el test) | Que ms-socios, ms-equipamiento o las APIs funcionen |

### 5.4 Dependencias

Flecha llena: tiene que estar terminado para empezar. Flecha punteada: solo hace falta para integrar; se puede programar antes contra el contrato.

```mermaid
flowchart TD
  F0["F0 Acuerdos y repo (todas)"]
  B1["B: compose y Postgres"]
  A1["A: realm Keycloak"]
  B2["B: commons 1.0 en .m2"]
  CT["Todas: contratos REST, interfaces y fakes"]
  C1["C: Gateway"]
  D1["D: esqueleto ms-observaciones"]
  WS{{"Esqueleto que camina"}}
  A3["A: ms-socios"]
  B3["B: ms-equipamiento y evento pendiente"]
  C2["C: catalogo"]
  C3["C: Horizons, Open-Meteo, calculo local, Strategy"]
  D2["D: Reserva con State"]
  D3["D: proceso A con fakes"]
  A4["A: SociosClient"]
  B4["B: clientes HTTP y EquipamientoClient"]
  H1{{"Hito 1: proceso A real"}}
  B5["B: cierre, cierre automatico y reasignacion"]
  D4["D: R15 y reevaluacion"]
  A5["A: noches publicas"]
  H2{{"Hito 2: proceso C"}}
  H3{{"Hito 3: procesos B y D"}}
  F5["F5 Endurecimiento"]
  F6["F6 Ensayo de defensa"]
  F0 --> B1
  F0 --> A1
  F0 --> B2
  F0 --> CT
  B1 --> C1
  A1 --> C1
  B2 --> D1
  B2 --> A3
  B2 --> B3
  B1 --> WS
  C1 --> WS
  D1 --> WS
  D1 --> C2
  D1 --> D2
  CT --> C3
  CT --> D3
  CT --> A4
  CT --> B4
  D2 --> D3
  C2 -.-> D3
  WS --> H1
  A3 -.-> H1
  A4 -.-> H1
  B3 -.-> H1
  B4 -.-> H1
  C3 -.-> H1
  D3 --> H1
  D2 --> B5
  H1 --> B5
  H1 --> D4
  H1 --> A5
  B3 -.-> H2
  B5 --> H2
  B5 -.-> D4
  D4 --> H3
  A5 --> H3
  H2 --> F5
  H3 --> F5
  F5 --> F6
```

La ruta crítica es F0 → commons → esqueleto → Hito 1 → cierre y reasignación → Hito 3. Si algo se atrasa, conviene que sea fuera de esa ruta.

## 6. GitLab: repositorio, ramas y flujo de trabajo

Un repositorio, dos ramas protegidas (`main` y `develop`) y ramas cortas por funcionalidad que entran a `develop` solo por Merge Request revisado. Es la estrategia más simple que permite trabajar en paralelo sin romper lo de las demás y deja un historial donde se ve quién hizo qué, que es lo que evalúa la cátedra.

### 6.1 Creación del repositorio

1. **Quién:** B, porque es dueña de la estructura, del compose y de commons.
2. Crear el proyecto en el GitLab de la facultad (dentro del grupo de la materia si la cátedra lo pide): nombre `tpi-backend-2026-club-astronomico`, visibilidad privada, con README inicial.
3. Primer commit de estructura (antes de proteger ramas): carpetas de la sección 2.6 vacías con un `.gitkeep`, `.gitignore`, `.gitattributes`, `.env.example`, `CONTRIBUTING.md`, la plantilla de MR y `docs/` con el dominio v4, este plan, los diagramas y `CLAUDE.md`.
4. Rama `develop`: Code → Branches → New branch desde `main`. En Settings → Repository → Branch defaults, `develop` como rama por defecto, así los MR apuntan ahí.
5. Proteger ramas en Settings → Repository → Protected branches: `main` y `develop` con *Allowed to merge: Maintainers* y *Allowed to push and merge: No one*. Nadie hace push directo, ni B.
6. Invitar a A, C y D en Manage → Members con rol Maintainer (la protección de ramas igual impide el push directo). Si la cátedra lo pide, sumar a los docentes como Reporter.
7. Configurar los MR en Settings → Merge requests: método *Merge commit*, *Delete source branch* activado por defecto, **squash desactivado** (así se conservan los commits de cada una). Si la instancia permite reglas de aprobación, exigir 1 aprobación; si no, es regla del equipo.

Contenido mínimo de `.gitignore` y `.gitattributes`:

```
# .gitignore
target/
*.log
.env
docker-compose.override.yml
.idea/
*.iml
.vscode/
HELP.md
```

```
# .gitattributes: evita que Windows rompa scripts que se ejecutan en Linux
* text=auto
*.sh text eol=lf
mvnw text eol=lf
*.cmd text eol=crlf
```

Cada integrante, una sola vez en su computadora:

```bash
# El email tiene que ser el mismo que figura en su perfil de GitLab:
# si no coincide, los commits no se le atribuyen.
git config --global user.name "Nombre Apellido"
git config --global user.email "su-mail@frc.utn.edu.ar"
git config --global pull.rebase false        # pull = fetch + merge
git config --global init.defaultBranch main

# Clonar por HTTPS: GitLab pide usuario y un Personal Access Token
# con permisos read_repository y write_repository.
git clone https://<gitlab-de-la-facultad>/<grupo>/tpi-backend-2026-club-astronomico.git
cd tpi-backend-2026-club-astronomico
git remote -v                  # la misma URL para las cuatro
git switch develop
git log --oneline -5           # los mismos commits que muestra GitLab
```

### 6.2 Estrategia de ramas

| Estrategia | Ventaja | Problema |
|---|---|---|
| Una rama permanente por integrante (`rama-a`) | Fácil de entender | Se aleja de `develop` durante semanas: los conflictos aparecen todos juntos al final y los MR son gigantes e imposibles de revisar |
| Todas trabajan sobre `main` | Cero ceremonia | Cualquier error rompe a las cuatro y no hay revisión |
| **`main` + `develop` + ramas cortas por funcionalidad** | MR chicos que se revisan en serio, integración continua, historial claro por persona | Hay que respetar nombres y actualizar seguido |

Se elige la tercera. Cada integrante tiene igual "su rama" en el sentido que importa: todas sus ramas llevan su nombre en el prefijo, y GitLab atribuye cada commit a su autora. `main` solo recibe `develop` en cada hito estable (Hito 1, 2, 3 y entrega final), con un tag (`hito-1`, `entrega-final`). Cada rama de funcionalidad dura como máximo tres o cuatro días de trabajo y corresponde a un MR.

Formato: `<tipo>/<integrante>-<tema>`, con tipo `feature`, `fix`, `docs`, `test` o `chore`. Reemplacen la letra por su nombre (`feature/ana-socios-elegibilidad`).

| Integrante | Ejemplos de ramas, en orden aproximado |
|---|---|
| A | `feature/a-keycloak-realm` · `feature/a-commons-conversor-roles` · `feature/a-socios-elegibilidad` · `feature/a-socios-inasistencias-r4` · `feature/a-obs-socios-client` · `feature/a-noches-lista-espera` · `feature/a-noches-charla-r19-r20` |
| B | `chore/b-estructura-inicial` · `chore/b-compose-postgres` · `feature/b-commons-errores` · `feature/b-equipos-evento-pendiente` · `feature/b-obs-clientes-http` · `feature/b-cierre-sesion` · `feature/b-reasignacion-r16` |
| C | `feature/c-gateway-rutas` · `feature/c-catalogo` · `feature/c-horizons-adapter` · `feature/c-openmeteo-clima` · `feature/c-calculo-coordenadas` · `feature/c-reglas-strategy` |
| D | `feature/d-obs-esqueleto` · `feature/d-reserva-state` · `feature/d-proceso-a-crear` · `feature/d-reserva-cancelacion-r15` · `feature/d-reevaluacion-horaria` · `docs/d-readme-general` |

### 6.3 Flujo de trabajo diario

```bash
# 1. Traer lo último de GitLab a develop (al empezar cada sesión)
git switch develop
git pull origin develop

# 2. Crear la rama de la tarea (una vez por tarea)...
git switch -c feature/a-socios-elegibilidad
#    ...o volver a una rama que ya existía y traerle lo nuevo de develop
git switch feature/a-socios-elegibilidad
git fetch origin
git merge origin/develop

# 3. Programar una funcionalidad acotada (una regla, un endpoint, un test)

# 4. Ejecutar las pruebas del proyecto que tocaron
cd ms-socios && ./mvnw test && cd ..      # en PowerShell: .\mvnw.cmd test
#    Si tocaron club-commons: instalarlo y compilar los tres servicios
./scripts/build-all.sh

# 5. Revisar los cambios antes de confirmarlos
git status
git diff
git add ms-socios/src                     # solo lo que corresponde, nunca "git add ." a ciegas
git diff --staged

# 6. Commit descriptivo (formato en 6.5)
git commit -m "feat(socios): endpoint interno de elegibilidad con R1 y R3"

# 7. Subir la rama
git push -u origin feature/a-socios-elegibilidad    # la primera vez
git push                                            # las siguientes

# 8. Crear el Merge Request (link que imprime el push, o Code -> Merge requests -> New):
#    origen = su rama, destino = develop. Mientras esté incompleto, marcarlo como Draft.

# 9. Si GitLab marca conflictos: resolverlos en su rama, nunca en develop
git fetch origin
git merge origin/develop
git add <archivo-resuelto>
git commit
./mvnw test                                         # probar ANTES de subir
git push

# 10. Después de que la revisora fusiona el MR
git switch develop
git pull origin develop
git branch -d feature/a-socios-elegibilidad
```

Se usa merge y no rebase para actualizar ramas: rebase obliga a hacer `push --force`, y para un equipo que recién empieza el riesgo no compensa.

### 6.4 Prevención de conflictos

La regla principal: **cada archivo compartido tiene una sola dueña** (sección 2.6). Las demás piden el cambio en el MR de la dueña o hacen un MR mínimo con la dueña como revisora.

| Zona | Dueña | Regla |
|---|---|---|
| `pom.xml` de cada proyecto | Dueña del proyecto (ms-observaciones: D) | Todas las dependencias de ms-observaciones (2.1) se agregan juntas en la Fase 1. Después, cambios de una línea avisados en el canal del equipo |
| club-commons | B (pom, error, tiempo) y A (seguridad) | Solo se agregan cosas; nunca se cambia una firma pública sin acuerdo. Cada cambio sube la versión (1.0.0 → 1.1.0) y las cuatro corren `build-all.sh` |
| Configuración del Gateway | C | Las seis rutas quedan definidas en la Fase 1 |
| `docker-compose.yml` | B | Un bloque por servicio definido en la Fase 1; cambios de variables por MR con B como revisora |
| `realm-club.json` | A | No se edita a mano ni se mezcla: se cambia en la consola de Keycloak y A vuelve a exportar con `kc.sh export` (2.2) |
| `application.yml` de ms-observaciones | D, y un archivo por área | Cada una edita solo su archivo (`noches.yml`, `factibilidad.yml`...) |
| Script de Postgres | B | Se escribe una vez en la Fase 1 |
| `docs/contratos/` | Proveedora del servicio | Un cambio de contrato es un MR con la consumidora como revisora obligatoria, y actualiza el Anexo A de este plan |
| `CLAUDE.md` | D | Cualquier cambio se acuerda entre las cuatro: es lo que leen todos los asistentes |
| README general | D | Las demás escriben en `docs/integrantes/<x>/` y D enlaza |
| `docs/decisiones/` | Todas | Un archivo por decisión: dos personas nunca editan el mismo |
| `.env` | Nadie lo sube | Solo `.env.example` sin valores reales |

Cuando dos ramas tocaron el mismo archivo:

1. No elegir "Accept Current" o "Accept Incoming" para todo el archivo. Leer cada bloque y entender qué quería hacer cada versión.
2. Si el bloque es de otra persona, preguntarle antes de decidir.
3. En un `pom.xml`, quedarse con las dependencias de ambos lados y revisar que no haya una repetida con dos versiones.
4. En el JSON del realm no se resuelven conflictos: se descarta y A reexporta.
5. Después de resolver, compilar y correr los tests de los proyectos afectados antes del push.

**Secretos.** Nunca se suben contraseñas, tokens, el secreto real de `club-servicio` ni archivos `.env`. Las colecciones de prueba usan variables (`{{token}}`). Si un secreto llega a subirse, borrarlo en un commit no alcanza: hay que regenerarlo y avisar al equipo.

### 6.5 Commits y Merge Requests

Formato de commit: `tipo(alcance): qué hace`, en presente. Tipos: `feat`, `fix`, `test`, `docs`, `refactor`, `chore`, `build`, `ci`. Alcances: `commons`, `gateway`, `keycloak`, `infra`, `socios`, `equipamiento`, `obs-reserva`, `obs-factibilidad`, `obs-noches`, `obs-cierre`, `obs-reevaluacion`.

| Integrante | Ejemplos |
|---|---|
| A | `feat(keycloak): realm con roles y cliente club-servicio` · `feat(socios): suspensión por tres inasistencias en 90 días (R4)` · `feat(obs-noches): promoción automática desde la lista de espera (R18)` |
| B | `build(commons): ProblemDetail y excepciones base` · `feat(equipamiento): evento pendiente en la misma transacción` · `feat(obs-cierre): reasignación a equipo equivalente (R16)` |
| C | `feat(gateway): rutas por prefijo y validación del JWT` · `feat(obs-factibilidad): parseo de Horizons entre $$SOE y $$EOE` · `test(obs-factibilidad): valores límite de R8 y R11` |
| D | `feat(obs-reserva): estados de la reserva con patrón State` · `feat(obs-reserva): validación de anticipación y duración (R13)` · `feat(obs-reevaluacion): cancelación por clima en las últimas 24 h (R14)` |

Para que las contribuciones sean reales y trazables:

- Cada una hace commits desde su computadora y con su email de GitLab. Nunca una commitea el trabajo de otra.
- Un commit = una idea que compila y cuyos tests pasan. No se commitea "avance" ni se parten cambios para inflar el contador.
- Si programan en pareja, quien escribe hace el commit y agrega al final la línea `Co-authored-by: Nombre <email>`.
- Si un asistente de IA ayudó, el commit lo hace igual la integrante, que tiene que poder explicarlo línea por línea. No se agregan líneas de autoría de herramientas.
- Sin squash al fusionar: el historial conserva los commits de cada integrante.
- En Analyze → Contributor analytics (o Repository → Contributors, según la versión de GitLab) se ve el reparto; la documentación individual enlaza los MR de cada una.

Plantilla de MR (`.gitlab/merge_request_templates/Default.md`):

```markdown
## Qué hace
<!-- Una o dos oraciones. Reglas (R...) y proceso (A-D) que toca. -->

## Cómo probarlo
<!-- Comandos o pedidos de la colección E2E. Usuario y rol que hay que usar. -->

## Checklist
- [ ] Compila y los tests pasan (`./mvnw test`)
- [ ] Agregué tests de la funcionalidad, incluidos los casos límite
- [ ] Actualicé mi documentación en docs/integrantes/<x>/
- [ ] Si cambié un contrato, la consumidora es revisora y actualicé el Anexo A
- [ ] Swagger muestra los endpoints nuevos
- [ ] No hay secretos ni archivos .env
```

**Revisiones en anillo:** D revisa a A, A revisa a B, B revisa a C, C revisa a D. Cada revisora consume algo de la revisada. La revisora:

1. Trae la rama y la prueba en su máquina: `git fetch origin`, `git switch feature/...`, `./mvnw test`.
2. Lee la documentación del MR y deja al menos una pregunta de "por qué": eso es ensayo para el oral.
3. Si el MR toca commons, algún `pom.xml` o el compose, corre `build-all.sh` y `docker compose up` antes de aprobar.
4. Fusiona solo si `develop` sigue compilando y los tests del proyecto pasan.

Si el GitLab tiene runners compartidos, un pipeline mínimo evita romper `develop` sin depender de la disciplina (dueña C):

```yaml
# .gitlab-ci.yml
image: maven:3.9-eclipse-temurin-21
verificar:
  script:
    - mvn -B -f club-commons/pom.xml install
    - mvn -B -f api-gateway/pom.xml verify
    - mvn -B -f ms-socios/pom.xml verify
    - mvn -B -f ms-equipamiento/pom.xml verify
    - mvn -B -f ms-observaciones/pom.xml verify
```

Los tests con Testcontainers necesitan Docker en el runner; si el runner no lo tiene, el pipeline corre con `-Dgroups='!integracion'` y esos tests se etiquetan `@Tag("integracion")`.

## 7. Documentación técnica individual

Cada tarea fusionada tiene su documento en `docs/integrantes/<x>/NN-<tarea>.md`, escrito en dos tiempos: las secciones 1 a 4 antes de programar y el resto antes de abrir el MR. Un MR sin su documento actualizado no se aprueba.

### 7.1 Cuándo se escribe

| Momento | Qué se escribe | Por qué |
|---|---|---|
| Antes de crear la rama | Secciones 1–4 en borrador | Obliga a pensar el diseño; la revisora puede objetar antes de que haya código |
| Antes de abrir el MR | Secciones 5–17 completas, con lo que realmente quedó | El código está fresco; la revisora lee el código y el documento juntos |
| En cada hito de integración | Secciones 8, 15 y 17 actualizadas | La integración suele cambiar contratos y limitaciones |
| Una vez por semana | Lectura cruzada (sección 9) | Detecta partes que solo entiende la autora |
| Cuando una decisión cambia | Un archivo nuevo en `docs/decisiones/` | Alimenta la pregunta "¿qué cambiaron durante el desarrollo?" |

### 7.2 Plantilla común

Las cuatro usan la misma estructura. Lo que no aplica se marca "No aplica" con una línea de por qué.

```markdown
# NN · <Nombre de la tarea>
Autora: <nombre> · MR: <links> · Estado: implementado / probado / integrado

## 1. Objetivo funcional          Qué necesidad del club resuelve, sin jerga.
## 2. Relación con el dominio     Proceso (A–D), paso y reglas (R...) que intervienen.
## 3. Responsabilidad arquitectónica  Por qué este servicio o paquete es dueño de esto.
## 4. Decisiones de diseño        Alternativas, la elegida y por qué; consecuencias.
## 5. Estructura de archivos      | Archivo | Nuevo o modificado | Responsabilidad |
## 6. Explicación del código      Clases y métodos clave: qué hacen, por qué existen, quién los llama.
## 7. Flujo de ejecución          Gateway -> filtro -> controller -> servicio -> clientes/repositorios -> respuesta (Mermaid si hay más de dos componentes).
## 8. Interacciones               Con otros servicios, Keycloak, base o APIs: qué se pide, con qué token y qué pasa si falla.
## 9. Persistencia                Entidades, relaciones, consultas propias.
## 10. Validaciones y reglas      Dónde se implementa cada regla (clase y método).
## 11. Manejo de errores          Excepciones, códigos HTTP y ejemplo de ProblemDetail por caso.
## 12. Seguridad                  Roles, propiedad, endpoints internos.
## 13. Pruebas                    Qué se probó, cómo ejecutarlo; lo que NO se probó, explícito.
## 14. Configuración              Dependencias, parámetros, variables, puertos, comandos.
## 15. Integración con el resto   Contratos que usa y que ofrece; qué NO le corresponde.
## 16. Relación con el enunciado  Qué requisito del TPI satisface.
## 17. Limitaciones y pendientes  Lo que falta y los riesgos conocidos.
```

### 7.3 Criterios de calidad

- La prueba de fuego: otra integrante lee el documento, abre el código y puede explicar el flujo sin preguntarle a la autora.
- Cada clase mencionada responde "¿por qué existe?" y "¿quién la llama?", no solo "¿qué hace?".
- Nada se declara probado si no hay un test o un pedido de la colección E2E que lo demuestre. "Implementado, sin probar" es una respuesta válida y honesta.
- No se pega código completo: el documento explica lo que el código no dice.
- Si una herramienta de IA ayudó, la autora igual tiene que poder explicarlo línea por línea (lo exige el enunciado).

### 7.4 Documentación general

| Documento | Contenido | Escribe | Revisa |
|---|---|---|---|
| `README.md` | Qué es el sistema, cómo levantarlo desde cero, cómo obtener tokens, enlaces a todo lo demás | D | B |
| `docs/arquitectura.md` | C1 y C2 actualizados, trusted zone, estrategia de persistencia | C | A |
| `docs/procesos/proceso-a.md` | Recorrido de punta a punta de crear una reserva | C | D |
| `docs/procesos/proceso-b.md` | Recorrido de la reevaluación horaria | A | D |
| `docs/procesos/proceso-c.md` | Recorrido del cierre y la reasignación | D | B |
| `docs/procesos/proceso-d.md` | Recorrido de las noches públicas | B | A |
| `docs/decisiones/` | Una decisión por archivo: contexto, decisión, alternativas, consecuencias | Quien la propuso | Todas |

Los recorridos de procesos los escribe alguien que no programó ese proceso y los revisa la autora principal.

## 8. Integración y pruebas del sistema completo

La integración se hace en doce etapas que acompañan a las fases, cada una con líder y criterio de aceptación verificable. Nada se integra en `develop` sin tests, y nada se da por integrado sin un pedido E2E que lo demuestre por el Gateway.

### 8.1 Niveles de prueba

| Nivel | Herramienta | Qué cubre | Quién |
|---|---|---|---|
| Unitario | JUnit 5 + Mockito | Reglas, State, Strategy, FranjaHoraria, parseo de Horizons, cálculo local | Cada dueña |
| Controlador y seguridad | `@WebMvcTest` + `spring-security-test` con `jwt()` y roles | Códigos HTTP, validaciones, 401/403, ProblemDetail | Cada dueña |
| Cliente HTTP | `MockRestServiceServer` con los JSON del Anexo A | Que la consumidora entiende la respuesta y traduce fallas | Dueña del cliente |
| Contrato del proveedor | `@WebMvcTest` que verifica los campos del JSON del Anexo A | Que la proveedora responde lo que prometió | Dueña del servicio |
| Repositorio | `@DataJpaTest` con Testcontainers PostgreSQL | Consultas propias: superposición, conteo semanal, futuras por equipo | D, A, B |
| De punta a punta | Colección de Postman o Bruno en `docs/pruebas/` contra `docker compose up` | Procesos completos por el Gateway con tokens reales | Líder de cada hito |

Para probar la reevaluación sin esperar una hora: el cron es un parámetro (`reevaluacion.cron`) y el perfil `demo` lo pone cada minuto. Para fijar "ahora" en los tests: el bean `Clock` (2.1).

### 8.2 Etapas

| # | Etapa | Líder | Criterio de aceptación |
|---|---|---|---|
| 1 | JAR común en `.m2` | B; todas ejecutan | `build-all.sh` instala commons y compila los tres servicios; `./mvnw dependency:tree` muestra `club-commons` en cada uno |
| 2 | Esqueleto que camina | Todas | En un clon limpio, `docker compose up -d` deja todo healthy; ping protegido (`GET /api/socios/ping`, `/api/equipos/ping`, `/api/reservas/ping`): con token 200, sin token 401; con token válido, `/internal/...` 404 |
| 3 | Contratos aprobados | Cada par proveedora-consumidora | Los JSON del Anexo A se usan en el test del cliente y en el del proveedor; un cambio de contrato rompe un test |
| 4 | Persistencia | A, B, D | Los datos sobreviven a `docker compose restart`; los datos de prueba de 2.8 están cargados; con el usuario de ms-socios no se puede leer el esquema `observaciones` |
| 5 | Hito 1: proceso A | D; A, B, C | En el perfil `demo` (8.5), desde la colección: reserva CONFIRMADA (planeta, turno a 2 días), CONDICIONAL (turno a 20 días), 422 por R8, 409 por superposición, 503 con ms-socios detenido |
| 6 | APIs externas | C | Una llamada real a cada API; la segunda consulta igual sale de la caché (se ve en el log); Horizons sin `$$SOE` → `ErrorRespuestaExterna` → CONDICIONAL con CIELO_SIN_VERIFICAR; Open-Meteo apuntado a una URL inválida → CLIMA_SIN_VERIFICAR |
| 7 | Hito 2: proceso C | B; A, D | Daño en un cierre → reserva futura reasignada y avisada; equivalente ocupado por una noche → no se usa; sin equivalente → cancelada con EQUIPO_NO_DISPONIBLE; ms-observaciones detenido → el evento queda pendiente y se entrega al volver; inasistencia registrada en ms-socios |
| 8 | Hito 3a: proceso B | D; B, C | En el perfil `demo`: CONDICIONAL → CONFIRMADA cuando hay datos; CLIMA_DESFAVORABLE a más de 24 h; cancelación CLIMA a menos de 24 h; Open-Meteo caído → ESTADO_NO_CONFIRMADO y nunca cancelación; REACOMODO_PENDIENTE al llegar el turno → CANCELADA; reserva sin cerrar 24 h después → FINALIZADA con cierre automático |
| 9 | Hito 3b: proceso D | A; B, C | En el perfil `demo`: visitante se inscribe, queda en espera, es promovido; R19 pasa a CHARLA y libera los equipos; R20 baja el cupo y reordena la lista; quitar el último equipo → CHARLA; un socio también puede inscribirse |
| 10 | Seguridad | A; todas | Un caso por fila de la matriz del dominio v4: rol permitido 2xx, rol no permitido 403, sin token 401; reserva o inscripción ajena 403; token de SOCIO en un endpoint de sistema → 403 (se prueba directo contra 8081–8083 con el `docker-compose.override.yml`, porque el Gateway no enruta `/internal/**`) |
| 11 | Validaciones, errores y Swagger | Cada dueña; D compila el catálogo de errores | Cada endpoint tiene al menos un 400 probado; el ProblemDetail es igual en los tres servicios; Swagger muestra todos los endpoints públicos y ninguno que no exista |
| 12 | Despliegue limpio final | Todas; ejecuta quien no escribió el compose | En una máquina distinta: clonar, copiar `.env.example` a `.env`, `build-all.sh`, `docker compose up -d`, colección E2E completa en verde; después `docker compose down -v` y otra vez desde cero |

### 8.3 Cómo llega commons a las imágenes Docker

Si el Dockerfile compila el servicio adentro del contenedor, el contenedor no tiene el `.m2` de la máquina y no encuentra `club-commons`. Por eso se compila en la máquina y el Dockerfile solo copia el JAR ya empaquetado (que adentro trae commons, porque Spring Boot empaqueta las dependencias).

```bash
# scripts/build-all.sh (dueña B)
set -e
./club-commons/mvnw -f club-commons/pom.xml clean install
for p in api-gateway ms-socios ms-equipamiento ms-observaciones; do
  ./$p/mvnw -f $p/pom.xml clean package -DskipTests
done
```

```dockerfile
# Dockerfile de cada servicio
FROM eclipse-temurin:21-jre
COPY target/*.jar app.jar
ENTRYPOINT ["java", "-jar", "/app.jar"]
```

Secuencia completa: `./scripts/build-all.sh` y después `docker compose up --build -d`.

### 8.4 Tareas de integración que suelen quedar sin dueña

| Tarea | Responsable |
|---|---|
| Que los `sub` de los usuarios de prueba de Keycloak existan como socios en el `data.sql` de ms-socios | A |
| Que los ids de equipos y objetos de los datos de prueba coincidan con los de la colección E2E | B (equipos) y C (catálogo) |
| Variables de la colección E2E (URL del Gateway, configuración OAuth por rol) | D |
| Probar con cada servicio interno detenido | B |
| Probar con cada API externa caída o devolviendo basura | C |
| Revisar la zona horaria en logs, JSON y comparaciones | C y D |
| Que el C2 siga mostrando lo que se despliega | C |
| Verificar desde un clon limpio en cada hito | Rota: Hito 1 A, Hito 2 C, Hito 3 D |
| Que los avisos (reservas e inscripciones) queden en el log de forma legible | D |

### 8.5 Perfil `demo`: pruebas de punta a punta reproducibles

Varias etapas dependen del clima real o del paso del tiempo. Para que se puedan reproducir en cualquier momento existe el perfil `demo`, que se levanta con `docker compose -f docker-compose.yml -f docker-compose.demo.yml up -d`:

| Pieza | Qué hace | Dueña |
|---|---|---|
| Servidor falso de APIs | Un contenedor WireMock con respuestas guardadas de Horizons y Open-Meteo (cielo despejado, nublado y respuesta sin `$$SOE`), elegidas por las URLs base de 2.3 | C |
| Reloj desplazado | El bean `Clock` de ms-observaciones suma `demo.desfase-reloj` (por ejemplo `PT25H`), configurable por variable de entorno; así se prueban las ventanas de 24 h, el turno ya empezado y el cierre automático sin esperar | D |
| Cron rápido | `reevaluacion.cron` cada minuto | D |
| Cupo chico | `noches.visitantes-por-equipo: 2`, para probar lista de espera y R20 con los diez usuarios de prueba | A |

El perfil `demo` nunca se usa en los tests unitarios, que fijan el `Clock` y usan fixtures.

## 9. Preparación para el examen oral

El enunciado dice que cualquier integrante tiene que poder explicar cualquier decisión, así que la preparación empieza en la Fase 3: cada una expone y depura código que no escribió.

### 9.1 Estrategia

1. **Lectura cruzada semanal.** Cada una lee la documentación de la siguiente del anillo (A lee a B, B a C, C a D, D a A) y deja tres preguntas en un MR o un issue. La autora responde por escrito y, si la respuesta no estaba en el documento, lo corrige.
2. **Exposición por una no autora.**

   | Componente | Expone | Corrige la autora |
   |---|---|---|
   | ms-equipamiento, commons, proceso C, compose | A | B |
   | Gateway, Horizons, Open-Meteo, cálculo local, Strategy | B | C |
   | Reserva con State, proceso A, R15, reevaluación | C | D |
   | Keycloak, ms-socios, noches públicas | D | A |

3. **Recorridos de punta a punta con el depurador.** Con el sistema levantado y un breakpoint en el Gateway y en cada servicio, una integrante narra un pedido real del proceso A desde el token hasta la fila en la base; las demás interrumpen con "¿y si acá falla...?".
4. **Simulacro con sorteo.** Se sortea integrante y pregunta de la tabla 9.2; respuesta de dos minutos sin mirar notas.
5. **Alternativas descartadas.** Cada una explica al menos tres del anexo del dominio v4 (prioridades entre categorías, reacomodo por clima, estado PENDIENTE_VERIFICACION, reprogramación de noches) y las decisiones de `docs/decisiones/`.
6. **Ejercicios de modificación** sobre una rama de práctica que nunca se fusiona:
   - Cambiar el cupo de la categoría inicial a 2 (solo `application.yml` de ms-socios: ¿por qué no hace falta tocar código?).
   - Agregar la regla "humedad mayor al 95% rechaza": qué clase se toca, qué parámetro se agrega, qué test.
   - Hacer que la suspensión dure 45 días y que cuenten 4 inasistencias.
   - Cambiar el paso de Horizons a 15 minutos: qué pasa con la clave de caché.
   - Agregar el permiso "COMISION puede cerrar sesiones" y su test de seguridad.
7. **Ejercicio de depuración.** Una integrante introduce un error en el componente de otra en una rama de práctica (por ejemplo, `>=` en lugar de `>` en `AlturaMinima`, o un rol mal escrito en `@PreAuthorize`). Una tercera lo encuentra con tests, logs y el depurador.

### 9.2 Preguntas de práctica

Complementan las de la sección 13 del dominio v4 con preguntas más técnicas.

| Tema | Pregunta | Respuesta orientativa |
|---|---|---|
| Colaboración | ¿Qué servicio inicia el proceso A y qué le pide a cada uno? | ms-observaciones. A ms-equipamiento: estado, aptitud, habilitación requerida y umbral de viento. A ms-socios: si está activo, con cuota y sin suspensión, si tiene la habilitación y su cupo. Cuenta sus propias reservas para R2 y consulta Horizons y Open-Meteo. Cada dato se pide a su dueño |
| Colaboración | ¿Por qué R2 está partida entre dos servicios? | ms-socios conoce la categoría y su cupo; las reservas son de ms-observaciones. Si contara ms-socios, tendría que leer o duplicar reservas ajenas |
| Resiliencia | Si ms-socios no responde devuelven 503, pero si Horizons no responde la reserva queda CONDICIONAL. ¿No es inconsistente? | No. R1 y R3 son condiciones de admisión: sin verificarlas se podría admitir a un suspendido. El cielo puede verificarse después (R12) y la reserva no se confirma hasta entonces. Los dos casos cumplen "nunca confirmar sin verificar" |
| Resiliencia | ¿Por qué el evento pendiente se guarda en la misma transacción que el cambio de estado del equipo? | Si se avisara por HTTP después del commit y el servicio se cayera en el medio, el aviso se perdería; si se avisara antes, podría anunciar un cambio que después hace rollback. Así estado y aviso se confirman juntos y la tarea reintenta. La reevaluación es la segunda red |
| Resiliencia | ¿Qué pasa si el aviso de equipo fuera de servicio llega dos veces? | Nada nuevo: la reasignación busca reservas futuras activas sobre un equipo no operativo, y las ya reasignadas están sobre otro equipo. Repetir es seguro |
| Resiliencia | ¿Cómo se configura el timeout de 3 s con un cliente síncrono? | En la fábrica de requests del `RestClient` (conexión y lectura). Resilience4j agrega reintentos con espera creciente y el circuit breaker, que corta las llamadas cuando falla el 50% |
| Seguridad | El token se obtiene en `localhost:8180`, pero ms-socios habla con `keycloak:8080`. ¿Cómo valida el emisor? | El `iss` lo fija el hostname público de Keycloak. El servicio baja las claves por la URL interna (`jwk-set-uri`) y compara el `iss` con la pública (`issuer-uri`). Si comparara con la interna, rechazaría todos los tokens |
| Seguridad | ¿Qué impide que un socio sume horas a un equipo? | Tres capas: ms-equipamiento no publica puerto, el Gateway no enruta `/internal/**` y el endpoint exige el rol SERVICIO, que solo tiene el cliente de servicio |
| Seguridad | ¿Por qué `hasRole('SOCIO')` no funciona sin el conversor de commons? | Spring Security convierte por defecto el claim `scope` en autoridades `SCOPE_*`. Keycloak pone los roles del realm en `realm_access.roles`; el conversor los transforma en `ROLE_SOCIO` |
| Seguridad | ¿Por qué un socio puede inscribirse en una noche pública? | VISITANTE es el rol por defecto del realm y Keycloak lo asigna a todo usuario nuevo. Separarlo exigiría un flujo de registro propio; se aceptó, y el permiso se sigue controlando por rol |
| Seguridad | ¿Cómo se implementa R15 si el rol no alcanza? | `@PreAuthorize` filtra por rol; después el servicio compara el `sub` del JWT con el socio de la reserva y, si no coincide, responde 403. Igual para el visitante y su inscripción |
| Seguridad | En un cierre hecho por el socio, ¿con qué token se suman las horas? | Con el del cliente de servicio: sumar horas es una acción del sistema. Si se reenviara el del socio, el endpoint lo rechazaría, y está bien que así sea |
| Dominio | Turno de 22:00 a 01:00 hora argentina. ¿Qué filas de Open-Meteo se evalúan? | En UTC es de 01:00 a 04:00 del día siguiente: filas de las 01, 02 y 03 UTC, las que se superponen con el turno. Se toma la peor nubosidad, el peor viento y la peor humedad |
| Dominio | ¿Cuántas muestras de Horizons hay en un turno de 90 minutos? | Con paso de 30 minutos e incluyendo los extremos, cuatro. La elevación mínima de las cuatro tiene que superar 25° |
| Dominio | ¿Pasa un objeto a 25,0°? ¿Y nubosidad del 40%? | 25,0° no (estrictamente mayor); 25,1° sí. Nubosidad 40% sí, 41% no. Humedad 85% ya advierte. Un turno a 2 h exactas pasa |
| Dominio | Galaxia con Luna al 60% pero bajo el horizonte todo el turno. ¿Se rechaza? | No: R10 exige que esté sobre el horizonte y más del 50% iluminada en algún momento. Para un planeta, R10 ni siquiera se evalúa |
| Dominio | Pronóstico malo a tres días del turno. ¿Qué le pasa a una reserva CONFIRMADA? | Sigue CONFIRMADA con CLIMA_DESFAVORABLE. Dentro de las 24 h, si sigue malo, se cancela sin penalidad con motivo CLIMA. Si el socio cancela con menos de 3 h teniendo esa advertencia, no cuenta como inasistencia |
| Dominio | Noche con 3 equipos y 8 visitantes por equipo: 24 confirmadas y 3 en espera. Se rompe un equipo. | El cupo baja a 16. Las 8 últimas confirmadas pasan al principio de la lista, en su orden, delante de las 3 que ya esperaban, y se les avisa. Si se rompiera el último equipo, la noche pasaría a CHARLA |
| Dominio | Una reserva CONDICIONAL se reasigna. ¿Queda CONFIRMADA? | No: vuelve a su estado anterior, CONDICIONAL, porque seguía faltando verificar algo. El viento con el umbral del nuevo equipo se revisa en la siguiente reevaluación |
| Dominio | Una reserva está en REACOMODO_PENDIENTE porque ms-socios no responde, y llega la hora del turno. ¿Qué pasa? | La reevaluación la cancela sin penalidad con motivo EQUIPO_NO_DISPONIBLE: no puede usarse un equipo sin verificar la habilitación, y el socio no tiene la culpa |
| Dominio | El instructor se olvidó de cerrar una sesión. ¿Qué pasa? | 24 h después del turno, la reevaluación la pasa a FINALIZADA con cierre automático, sin sumar horas ni registrar inasistencia |
| Patrones | ¿Qué se cambia si se reemplaza Horizons por otra API? | Solo una nueva implementación de `ProveedorEfemerides`. Las reglas usan `Posicion` y no saben de dónde vino |
| Patrones | ¿Cómo agregarían "humedad mayor al 95% rechaza"? | En `ClimaAceptable` con un parámetro nuevo, o como una `ReglaFactibilidad` nueva registrada en la lista de ambas categorías. En ningún caso un `if` por categoría en el evaluador |
| Patrones | Intentan cancelar una reserva FINALIZADA. ¿Qué responde y dónde se decide? | El objeto de estado FINALIZADA no acepta cancelar y lanza la excepción de conflicto; el manejador de commons la convierte en 409 con ProblemDetail |
| Patrones | ¿Por qué FranjaHoraria está en el JAR y Reserva no? | FranjaHoraria es un value object idéntico para turnos y suspensiones. Reserva es una entidad de un solo servicio; compartirla acoplaría los servicios |
| Diseño | ¿Por qué existen `ReservaConsultas` y `NocheConsultas` aparte de los servicios? | Reservas y noches se consultan mutuamente (R17). Si los servicios se inyectaran entre sí, habría un ciclo y Spring Boot no arrancaría. Los beans de consulta solo dependen de su repositorio |
| Persistencia | ¿Qué impide que ms-socios lea la tabla de reservas? | No hay claves foráneas entre esquemas, cada servicio tiene un usuario con permisos solo sobre el suyo y no hay código que lo intente. La información se pide por API |
| Persistencia | ¿Qué se pierde si se reinicia ms-observaciones? | Las cachés en memoria; se vuelven a pedir a las APIs. Reservas, noches y catálogo están en PostgreSQL |
| Despliegue | ¿Cómo llega club-commons a la imagen si el JAR está en el `.m2` de la máquina? | `build-all.sh` instala commons en el `.m2` y empaqueta cada servicio con sus dependencias adentro; el Dockerfile copia ese JAR. Por eso el script va antes de `docker compose up` |
| Despliegue | ¿Por qué solo se publican los puertos 8080 y 8180? | Son los únicos que necesitan las usuarias: el Gateway para la API y Keycloak para iniciar sesión. Lo demás vive en la red interna; aun así, los servicios exigen JWT |

## 10. Checklist final de cumplimiento

El seguimiento distingue cuatro estados: **Implementada** (el código existe), **Probada** (tiene tests que pasan), **Integrada** (funciona por el Gateway con los demás componentes reales, en `develop`) y **Pendiente**. Nada pasa a Integrada sin un pedido de la colección E2E que lo demuestre.

### 10.1 Seguimiento por funcionalidad

**Dónde está el estado.** Por acuerdo del grupo (20/11/2026), este plan no lleva el estado de cada funcionalidad: está en la tabla "Estado al…" del [README](../README.md), que mantiene D y se actualiza en cada hito (7.4). La última columna dice en qué fila de esa tabla buscar cada una, con el nombre de la fila tal cual está en el README. Cada fila del README empieza con uno de los cuatro estados de esta sección, en negrita, salvo las de documentación, que dicen "No aplica".

| # | Funcionalidad | Responsable | Fila del README |
|---|---|---|---|
| 1 | club-commons 1.0 instalado en `.m2` y usado por los tres servicios | B | "Infraestructura: compose, PostgreSQL, Keycloak, Gateway y club-commons" |
| 2 | Realm de Keycloak que se importa solo, con los diez usuarios de prueba | A | "Infraestructura: compose, PostgreSQL, Keycloak, Gateway y club-commons" |
| 3 | Gateway con rutas y Security Filter | C | "Infraestructura: compose, PostgreSQL, Keycloak, Gateway y club-commons" |
| 4 | Docker Compose con healthchecks y PostgreSQL con tres esquemas | B | "Infraestructura: compose, PostgreSQL, Keycloak, Gateway y club-commons" |
| 5 | ms-socios: R1, R3, R4 y cupo de R2 | A | "ms-socios" |
| 6 | ms-equipamiento: R5, R6 y R7 | B | "ms-equipamiento" |
| 7 | Evento pendiente y reintento del aviso | B | "ms-equipamiento" |
| 8 | Catálogo y sitio de observación | C | "ms-observaciones: catálogo, factibilidad, reservas, reevaluación, cierre y reasignación" |
| 9 | Adaptador de Horizons con caché | C | "ms-observaciones: catálogo, factibilidad, reservas, reevaluación, cierre y reasignación" |
| 10 | Cliente de Open-Meteo con caché de 1 h | C | "ms-observaciones: catálogo, factibilidad, reservas, reevaluación, cierre y reasignación" |
| 11 | Cálculo local de coordenadas | C | "ms-observaciones: catálogo, factibilidad, reservas, reevaluación, cierre y reasignación" |
| 12 | Reglas R8–R11 con Strategy | C | "ms-observaciones: catálogo, factibilidad, reservas, reevaluación, cierre y reasignación" |
| 13 | Reserva con State, incluidas las transiciones de REACOMODO_PENDIENTE | D | "ms-observaciones: catálogo, factibilidad, reservas, reevaluación, cierre y reasignación" |
| 14 | Proceso A: crear y modificar | D | "ms-observaciones: catálogo, factibilidad, reservas, reevaluación, cierre y reasignación" |
| 15 | R15: consulta y cancelación por propiedad | D | "ms-observaciones: catálogo, factibilidad, reservas, reevaluación, cierre y reasignación" |
| 16 | Proceso B: reevaluación horaria | D | "ms-observaciones: catálogo, factibilidad, reservas, reevaluación, cierre y reasignación" |
| 17 | Clientes HTTP con token de usuaria o de servicio | B | "ms-observaciones: catálogo, factibilidad, reservas, reevaluación, cierre y reasignación" y "ms-observaciones: cliente real de ms-socios (`SociosClient`)" |
| 18 | Proceso C: cierre de sesión y cierre automático | B | "ms-observaciones: catálogo, factibilidad, reservas, reevaluación, cierre y reasignación" |
| 19 | Proceso C: reasignación (R16), respetando noches | B | "ms-observaciones: catálogo, factibilidad, reservas, reevaluación, cierre y reasignación" |
| 20 | Proceso D: noches, cupo, lista de espera y reglas de inscripción (R18) | A | "Noches públicas (proceso D)" |
| 21 | Proceso D: R19 y R20, charla y último equipo | A | "Noches públicas (proceso D)" |
| 22 | Matriz de autorización probada | A | "Colecciones E2E" |
| 23 | Resiliencia ante servicios internos caídos | B | "Colecciones E2E" y "Recorridos de los procesos" |
| 24 | Resiliencia ante APIs externas caídas o inválidas | C | "ms-observaciones: catálogo, factibilidad, reservas, reevaluación, cierre y reasignación" y "Colecciones E2E" |
| 25 | Swagger en los tres servicios | Todas | "Validaciones y Swagger (etapa 11)" |
| 26 | README y despliegue desde clon limpio | D | "Verificación del Hito 3" y "Pendiente" |

### 10.2 Requisitos obligatorios del enunciado

- [ ] Al menos dos microservicios Spring Boot con responsabilidades coherentes (son tres)
- [ ] Al menos un proceso de negocio que cruza servicios, funcionando (A y C)
- [ ] API Gateway como único punto de entrada, con Security Filter
- [ ] API pública externa necesaria, con comportamiento demostrado ante caída y ante respuesta inesperada
- [ ] Keycloak, OIDC, JWT, Spring Security y autorización por roles
- [ ] Trusted zone explicada y verificable (puertos, rutas internas, JWT en cada servicio)
- [ ] JAR común como artefacto Maven independiente, instalado en `.m2` y declarado en los `pom.xml`
- [ ] PostgreSQL con un esquema por servicio y la estrategia explicada
- [ ] APIs REST con métodos y códigos coherentes, JSON, validación y errores
- [ ] OpenAPI/Swagger que coincide con la API implementada
- [ ] Docker Compose integral y reproducible
- [ ] C1 y C2 que muestran lo que efectivamente se despliega

### 10.3 Documentación

- [ ] Un documento por tarea fusionada, con las 17 secciones (A, B, C y D)
- [ ] Recorridos de los cuatro procesos, escritos por una no autora y revisados por la autora
- [ ] `docs/contratos/` y el Anexo A coinciden con el código
- [ ] `docs/decisiones/` registra los cambios hechos durante el desarrollo
- [ ] El README alcanza para levantar todo desde cero

### 10.4 GitLab

- [ ] Las cuatro tienen commits propios en `develop`, hechos con su email de GitLab
- [ ] Todo entró por Merge Request revisado; nadie hizo push directo
- [ ] Cada integrante revisó MR de otra
- [ ] No hay secretos ni `.env` en el historial
- [ ] `main` tiene el tag de la entrega final

### 10.5 Pruebas

- [ ] Tests unitarios de todas las reglas, con los valores límite del dominio v4
- [ ] Tests de seguridad por rol en los tres servicios
- [ ] Colección E2E de los cuatro procesos en verde por el Gateway
- [ ] Pruebas con servicios internos y APIs externas caídos
- [ ] Despliegue desde clon limpio en una máquina distinta

### 10.6 Preparación para el oral

- [ ] Cada integrante expuso un componente que no programó
- [ ] Cada integrante narró un recorrido completo con el depurador
- [ ] Las cuatro respondieron la tabla 9.2 en un simulacro con sorteo
- [ ] Se hicieron los ejercicios de modificación y de depuración

---

## Anexo A. Contratos detallados

Estos JSON son la referencia para el código, los tests de cliente y de proveedor, y los `docs/contratos/`. Fechas en ISO-8601 UTC con `Z`; enums como texto.

### A.1 Rutas del Gateway

| Prefijo | Destino |
|---|---|
| `/api/socios/**`, `/api/habilitaciones/**` | `http://ms-socios:8081` |
| `/api/equipos/**` | `http://ms-equipamiento:8082` |
| `/api/reservas/**`, `/api/catalogo/**`, `/api/noches/**` | `http://ms-observaciones:8083` |

`/internal/**` no tiene ruta: el Gateway responde 404.

### A.2 Enums compartidos

Cada servicio declara los suyos (no van en commons), con exactamente estos valores:

| Enum | Valores |
|---|---|
| CategoriaSocio | `INICIAL`, `PLENO`, `INVESTIGADOR` |
| EstadoSocio | `ACTIVO`, `INACTIVO` |
| TipoHabilitacion | `BASICA`, `AVANZADA` (AVANZADA incluye a BASICA) |
| TipoEquipo | `TELESCOPIO`, `CAMARA`, `ACCESORIO` |
| Aptitud | `PLANETARIA`, `CIELO_PROFUNDO`, `AMBAS` |
| EstadoEquipo | `OPERATIVO`, `EN_MANTENIMIENTO`, `FUERA_DE_SERVICIO` |
| FuenteObjeto | `HORIZONS`, `CATALOGO` |
| CategoriaObservacion | `BRILLANTE`, `CIELO_PROFUNDO` (BRILLANTE se corresponde con la aptitud PLANETARIA) |
| EstadoReserva | `CONFIRMADA`, `CONDICIONAL`, `REACOMODO_PENDIENTE`, `CANCELADA`, `FINALIZADA` (enum para la base y el JSON; el patrón State usa la interfaz `EstadoReservaState`) |
| MotivoCancelacion | `SOCIO`, `CLIMA`, `NO_VIABLE`, `EQUIPO_NO_DISPONIBLE` |
| Advertencia | `RIESGO_ROCIO`, `CLIMA_DESFAVORABLE`, `CIELO_SIN_VERIFICAR`, `CLIMA_SIN_VERIFICAR`, `ESTADO_NO_CONFIRMADO` |
| MotivoInasistencia | `NO_ASISTIO`, `CANCELACION_TARDIA` |
| MotivoEventoEquipo | `DANIO`, `MANTENIMIENTO` |
| EstadoNoche | `PROGRAMADA`, `CHARLA`, `FINALIZADA` |
| EstadoInscripcion | `CONFIRMADA`, `EN_ESPERA`, `CANCELADA` |
| Veredicto | `FACTIBLE`, `NO_FACTIBLE`, `CLIMA_FUERA_DE_ALCANCE`, `CLIMA_SIN_VERIFICAR`, `CIELO_SIN_VERIFICAR` |
| ResultadoRegla (por regla de la Strategy) | `OK`, `ADVERTENCIA`, `RECHAZO` |

Un equipo es apto para un objeto si su aptitud coincide con la categoría del objeto (BRILLANTE ↔ PLANETARIA) o si es `AMBAS`.

### A.3 Endpoints internos

**`GET /internal/socios/{sub}/elegibilidad?habilitacion=AVANZADA`** (ms-socios, dueña A). Token de usuaria o de servicio. Autoriza SERVICIO, INSTRUCTOR o COMISION, o SOCIO si `sub` es el suyo (si no, 403). `habilitacion` es opcional; si no viene, `habilitado` es `true`.

```json
{
  "socioId": "22222222-2222-2222-2222-222222222222",
  "activo": true,
  "cuotaAlDia": true,
  "suspendidoHasta": null,
  "habilitado": true,
  "categoria": "PLENO",
  "cupoSemanal": 2
}
```

`suspendidoHasta` es `null` si no hay suspensión vigente. ms-observaciones deduce R1 (`activo && cuotaAlDia && suspendidoHasta == null`), R3 (`habilitado`) y el cupo de R2. 404 `SOCIO_NO_ENCONTRADO` si no existe.

**`POST /internal/socios/{sub}/inasistencias`** (ms-socios, dueña A). Token de servicio, rol SERVICIO.

```json
{ "reservaId": 42, "fecha": "2026-11-15T02:00:00Z", "motivo": "NO_ASISTIO" }
```

201 (o 200 si esa `reservaId` ya estaba registrada: es idempotente para que los reintentos sean seguros):

```json
{ "inasistenciasEnVentana": 3, "suspendido": true, "suspendidoHasta": "2026-12-15T02:00:00Z" }
```

**`GET /internal/equipos/{id}`** (ms-equipamiento, dueña B). Token de usuaria o de servicio, cualquier rol. Mismo `EquipoDTO` que `GET /api/equipos/{id}`:

```json
{
  "id": 3,
  "nombre": "Dobson 200 mm A",
  "tipo": "TELESCOPIO",
  "estado": "OPERATIVO",
  "aptitud": "CIELO_PROFUNDO",
  "habilitacionRequerida": "BASICA",
  "umbralVientoKmh": 20.0,
  "horasUso": 12.5,
  "horasMantenimiento": 40.0
}
```

404 `EQUIPO_NO_ENCONTRADO`.

**`GET /internal/equipos?tipo=TELESCOPIO&aptitud=CIELO_PROFUNDO&estado=OPERATIVO`** (dueña B). Todos los parámetros son opcionales. `aptitud=PLANETARIA` o `aptitud=CIELO_PROFUNDO` devuelve también los equipos `AMBAS`. Lista de `EquipoDTO` ordenada por `id`; lista vacía si no hay. `tipo=ACCESORIO` nunca se usa para reservar. ms-equipamiento no conoce reservas ni noches: la disponibilidad horaria y la habilitación del socio las filtra ms-observaciones.

**`POST /internal/equipos/{id}/horas`** (dueña B). Token de servicio, rol SERVICIO. Idempotente por `reservaId`.

```json
{ "reservaId": 42, "horas": 2.5 }
```

200: `{ "equipoId": 3, "horasUso": 40.0, "estado": "EN_MANTENIMIENTO" }`. Si el equipo deja de estar operativo, ms-equipamiento genera el evento de abajo.

**`POST /internal/equipos/{id}/danios`** (dueña B). Token de servicio, rol SERVICIO.

```json
{ "reservaId": 42, "reportadoPor": "22222222-2222-2222-2222-222222222222", "descripcion": "El enfocador quedó trabado" }
```

201: `{ "danioId": 9, "equipoId": 3, "estado": "FUERA_DE_SERVICIO" }`. Si llega otra vez con la misma `reservaId` responde 200 con el mismo daño (idempotente). El instructor reporta directo por `POST /api/equipos/{id}/danios` con `{ "descripcion": "..." }`: ahí `reportadoPor` es el `sub` de su token, nunca un campo del cuerpo.

**`POST /internal/eventos/equipos-no-operativos`** (en ms-observaciones; dueña B de los dos lados). Token de servicio, rol SERVICIO.

```json
{
  "eventoId": "0b6f5f6e-6a1f-4d8a-9d2a-1f6b2e7c9a10",
  "equipoId": 3,
  "estadoNuevo": "FUERA_DE_SERVICIO",
  "motivo": "DANIO",
  "ocurridoEn": "2026-10-30T23:40:00Z"
}
```

202 sin cuerpo, **después** de procesar la reasignación (y R20 si corresponde) de forma síncrona; si el procesamiento falla responde 5xx y ms-equipamiento reintenta. No se guarda `eventoId`: recibir dos veces el mismo evento no rompe nada, porque la reasignación busca reservas futuras activas sobre un equipo no operativo. ms-equipamiento marca el evento como entregado solo cuando recibe 2xx.

### A.4 Códigos de error

Todos los errores son ProblemDetail (`type`, `title`, `status`, `detail`, `instance`) más `codigo`, y `regla` en los 422:

```json
{
  "type": "https://club-astronomico.local/errores/regla-negocio",
  "title": "Regla de negocio violada",
  "status": 422,
  "detail": "Marte queda por debajo de 25° entre las 04:30 y las 05:00 UTC",
  "instance": "/api/reservas",
  "codigo": "R8_ALTURA_MINIMA",
  "regla": "R8"
}
```

| HTTP | Cuándo | `codigo` |
|---|---|---|
| 400 | Validación de entrada (más `errores: [{campo, mensaje}]`) | `VALIDACION` |
| 401 | Sin token o token inválido | `NO_AUTENTICADO` |
| 403 | Rol insuficiente, o reserva o inscripción ajena | `PROHIBIDO` |
| 404 | Recurso inexistente; en ms-socios, también una suspensión de otro socio (decisión 0023, punto 6) | `SOCIO_NO_ENCONTRADO`, `EQUIPO_NO_ENCONTRADO`, `RESERVA_NO_ENCONTRADA`, `OBJETO_NO_ENCONTRADO`, `SITIO_NO_ENCONTRADO`, `NOCHE_NO_ENCONTRADA`, `INSCRIPCION_NO_ENCONTRADA`, `SUSPENSION_NO_ENCONTRADA` |
| 409 | Superposición de un equipo o de un instructor (R17, R18), transición de estado inválida, inscripción repetida; dos pedidos que cambian el mismo equipo a la vez en ms-equipamiento (decisión 0003, punto 7) o la misma reserva en ms-observaciones (decisión 0020, punto 2), que se pueden reintentar; el alta de un socio que ya existe (decisión 0023, punto 5) | `SOLAPAMIENTO`, `TRANSICION_INVALIDA`, `INSCRIPCION_DUPLICADA`, `MODIFICACION_CONCURRENTE`, `SOCIO_DUPLICADO` |
| 422 | Regla de negocio | `R1_SOCIO_NO_HABILITADO`, `R2_CUPO_AGOTADO`, `R3_SIN_HABILITACION`, `R5_EQUIPO_NO_OPERATIVO`, `R5_EQUIPO_NO_APTO`, `R8_ALTURA_MINIMA`, `R9_SOL_ALTO`, `R10_LUNA_DESFAVORABLE`, `R11_CLIMA_DESFAVORABLE`, `R13_ANTICIPACION`, `R13_DURACION`, `R15_FUERA_DE_PLAZO` (cancelar o modificar una reserva empezada, cerrar fuera de la ventana), `R18_NOCHE_INVALIDA` (menos de 48 h, sin equipos, equipo repetido, equipo no operativo, instructor con dos equipos; decisión 0024, puntos 3 y 4), `R18_NOCHE_INICIADA` (inscribirse o cancelar después del inicio; pasar a CHARLA a mano después del inicio, decisión 0024, punto 6) |
| 503 | ms-socios o ms-equipamiento no responden | `SERVICIO_NO_DISPONIBLE` |

Errores que vienen de otro servicio: si ms-equipamiento responde 404 por el equipo, ms-observaciones responde 404 `EQUIPO_NO_ENCONTRADO`. Si ms-socios responde 404 para el `sub` de un token con rol SOCIO, la persona no es socia activa: 422 `R1_SOCIO_NO_HABILITADO`.

### A.5 Endpoints públicos

Se listan para que no haya rutas repetidas ni nombres distintos. Los cuerpos se documentan en Swagger. No hay `DELETE` de socios, equipos ni objetos: la baja de un socio es `PUT /api/socios/{id}` con `estado: INACTIVO`, y equipos y objetos no se borran (fuera de alcance).

| Servicio | Método y ruta | Roles | Dueña |
|---|---|---|---|
| ms-socios | `GET /api/socios`, `GET /api/socios/{id}` | COMISION, INSTRUCTOR | A |
| ms-socios | `GET /api/socios/yo` | SOCIO | A |
| ms-socios | `POST /api/socios`, `PUT /api/socios/{id}`, `PATCH /api/socios/{id}/cuota`, `PATCH /api/socios/{id}/categoria` | COMISION | A |
| ms-socios | `GET /api/socios/{id}/inasistencias`, `GET /api/socios/{id}/suspensiones` | INSTRUCTOR, COMISION, o SOCIO si es él (decisión 0023, punto 1) | A |
| ms-socios | `POST /api/socios/{id}/suspensiones`, `DELETE /api/socios/{id}/suspensiones/{sid}` | COMISION | A |
| ms-socios | `POST /api/habilitaciones` | INSTRUCTOR | A |
| ms-socios | `GET /api/socios/{id}/habilitaciones` | INSTRUCTOR, COMISION, o SOCIO si es él | A |
| ms-equipamiento | `GET /api/equipos`, `GET /api/equipos/{id}` | SOCIO, INSTRUCTOR, COMISION | B |
| ms-equipamiento | `POST /api/equipos`, `PUT /api/equipos/{id}` | INSTRUCTOR | B |
| ms-equipamiento | `POST /api/equipos/{id}/mantenimiento/inicio`, `POST /api/equipos/{id}/mantenimiento/fin` (vuelve a OPERATIVO y reinicia horas), `POST /api/equipos/{id}/reparacion` | INSTRUCTOR | B |
| ms-equipamiento | `POST /api/equipos/{id}/danios` | INSTRUCTOR | B |
| ms-equipamiento | `GET /api/equipos/{id}/danios` | INSTRUCTOR, COMISION | B |
| ms-observaciones | `GET /api/catalogo/objetos`, `GET /api/catalogo/objetos/{id}`, `GET /api/catalogo/sitios` | SOCIO, INSTRUCTOR, COMISION | C |
| ms-observaciones | `POST /api/catalogo/objetos`, `PUT /api/catalogo/objetos/{id}`, `POST /api/catalogo/sitios` | INSTRUCTOR | C |
| ms-observaciones | `POST /api/reservas` | SOCIO | D |
| ms-observaciones | `GET /api/reservas` (SOCIO las propias; INSTRUCTOR y COMISION todas), `GET /api/reservas/{id}` (SOCIO solo la propia: si no, 403) | SOCIO, INSTRUCTOR, COMISION | D |
| Los tres | `GET /api/socios/ping`, `GET /api/equipos/ping`, `GET /api/reservas/ping` (esqueleto que camina) | Autenticado, cualquier rol | A, B, D |
| ms-observaciones | `PUT /api/reservas/{id}`, `POST /api/reservas/{id}/cancelacion` | SOCIO dueño | D |
| ms-observaciones | `POST /api/reservas/{id}/cierre` | SOCIO dueño, INSTRUCTOR | B |
| ms-observaciones | `GET /api/noches`, `GET /api/noches/{id}` | Autenticado, cualquier rol (`isAuthenticated()`) | A |
| ms-observaciones | `POST /api/noches`, `POST /api/noches/{id}/charla` | INSTRUCTOR | A |
| ms-observaciones | `POST /api/noches/{id}/inscripciones`, `POST /api/noches/{id}/inscripciones/{iid}/cancelacion` | VISITANTE (propia) | A |
| ms-observaciones | `GET /api/noches/{id}/inscripciones` | INSTRUCTOR, COMISION | A |
| ms-observaciones | `GET /api/noches/inscripciones/mias` | VISITANTE | A |

Pedido de `POST /api/reservas` y `PUT /api/reservas/{id}`:

```json
{ "equipoId": 3, "objetoId": 6, "sitioId": 1, "inicio": "2026-11-15T02:00:00Z", "fin": "2026-11-15T04:00:00Z" }
```

`sitioId` es opcional (por defecto, `reservas.sitio-por-defecto`). `categoriaSocio` es una copia tomada al reservar. Respuesta (`ReservaDTO`):

```json
{
  "id": 42,
  "socioId": "22222222-2222-2222-2222-222222222222",
  "categoriaSocio": "PLENO",
  "equipoId": 3,
  "objetoId": 6,
  "sitioId": 1,
  "inicio": "2026-11-15T02:00:00Z",
  "fin": "2026-11-15T04:00:00Z",
  "estado": "CONFIRMADA",
  "advertencias": ["RIESGO_ROCIO"],
  "motivoCancelacion": null,
  "cierreAutomatico": false,
  "asistio": null,
  "horasUso": null,
  "ultimaEvaluacion": { "veredicto": "FACTIBLE", "regla": null, "codigo": null, "motivo": null, "evaluadoEn": "2026-10-22T21:15:00Z" },
  "ultimoAviso": { "mensaje": "Tu reserva quedó confirmada", "fecha": "2026-10-22T21:15:00Z" },
  "creadaEn": "2026-10-22T21:15:00Z"
}
```

Cierre (`POST /api/reservas/{id}/cierre`): `{ "asistio": true, "horasUso": 2.0, "danio": { "descripcion": "..." } }`. `danio` es opcional; si `asistio` es `false`, `horasUso` se ignora.

Crear noche (`POST /api/noches`):

```json
{
  "inicio": "2026-11-20T00:00:00Z",
  "fin": "2026-11-20T03:00:00Z",
  "equipos": [
    { "equipoId": 3, "instructorSub": "66666666-6666-6666-6666-666666666666", "instructorNombre": "Instructor Uno" },
    { "equipoId": 4, "instructorSub": "88888888-8888-8888-8888-888888888888", "instructorNombre": "Instructor Dos" }
  ]
}
```

Respuesta (`NocheDTO`): `id`, `inicio`, `fin`, `estado`, `cupo`, `confirmadas`, `enEspera`, `equipos` (con `equipoId`, `instructorSub`, `instructorNombre`). Inscripción (`InscripcionDTO`): `id`, `nocheId`, `visitanteSub`, `estado`, `orden` (número creciente por noche), `ultimoAviso` (`{mensaje, fecha}`). Las noches no llevan `sitioId`: siempre se evalúan desde `reservas.sitio-por-defecto`.

### A.6 Interfaces de ms-observaciones

```java
// C — factibilidad
public interface EvaluadorFactibilidad {
    ResultadoEvaluacion evaluar(ContextoEvaluacion contexto);        // cielo + clima
    ResultadoEvaluacion evaluarCielo(ContextoEvaluacion contexto);   // R8–R10
    ResultadoEvaluacion evaluarClima(ContextoEvaluacion contexto);   // R11 (usado por R19)
}
public record ContextoEvaluacion(Long objetoId, Long sitioId, FranjaHoraria franja,
                                 double umbralVientoKmh) {}          // objetoId null en R19
public record ResultadoEvaluacion(Veredicto veredicto, String regla, String codigo, String motivo,
                                  List<Advertencia> advertencias, boolean cieloVerificado,
                                  boolean climaVerificado, Instant evaluadoEn) {}
// regla y codigo: los de A.4 ("R8", "R8_ALTURA_MINIMA"); null si no hay rechazo.
// Cada ReglaFactibilidad devuelve un ResultadoRegla (OK, ADVERTENCIA, RECHAZO) con su motivo.
```

| Veredicto | Resultado en el proceso A |
|---|---|
| `FACTIBLE` | CONFIRMADA, con las advertencias que vengan |
| `CLIMA_FUERA_DE_ALCANCE` | CONDICIONAL |
| `CLIMA_SIN_VERIFICAR` | CONDICIONAL con CLIMA_SIN_VERIFICAR |
| `CIELO_SIN_VERIFICAR` | CONDICIONAL con CIELO_SIN_VERIFICAR |
| `NO_FACTIBLE` | 422 con la `regla` y el `codigo` del resultado |

Si se cumplen varias situaciones, el veredicto sigue esta precedencia: `NO_FACTIBLE` > `CIELO_SIN_VERIFICAR` > `CLIMA_SIN_VERIFICAR` > `CLIMA_FUERA_DE_ALCANCE` > `FACTIBLE`. La lista `advertencias` lleva todas las que correspondan, y `cieloVerificado` y `climaVerificado` dicen qué parte se pudo evaluar.

```java
// A — socios y noches
public interface SociosClient {
    Elegibilidad consultarElegibilidad(String socioId, TipoHabilitacion habilitacion);
    void registrarInasistencia(String socioId, Long reservaId, Instant fecha, MotivoInasistencia motivo);
}
public interface NocheConsultas {                     // solo repositorio
    boolean equipoComprometido(Long equipoId, FranjaHoraria franja);   // noche PROGRAMADA que usa el equipo
    boolean instructorComprometido(String instructorSub, FranjaHoraria franja);
}
public interface NochePublicaService {
    void quitarEquipo(Long equipoId);                 // R20, en noches PROGRAMADAS futuras
    void evaluarNochesProximas();                     // R19
    void finalizarNochesTerminadas();
}

// B — equipamiento, cierre y reasignación
public interface EquipamientoClient {
    Equipo obtenerEquipo(Long id);
    List<Equipo> buscarOperativos(TipoEquipo tipo, Aptitud aptitud);
    void registrarHoras(Long equipoId, Long reservaId, double horas);
    void reportarDanio(Long equipoId, Long reservaId, String reportadoPor, String descripcion);
}
public interface ReasignacionService {
    void procesarEquipoNoOperativo(Long equipoId);    // idempotente
    void reintentar(Reserva reserva);                 // REACOMODO_PENDIENTE desde la reevaluación
}
public interface CierreService {
    void cerrarAutomaticamente(Instant ahora);        // FINALIZADA con indicador, 24 h después del turno
}

// D — reservas y avisos
public interface ReservaConsultas {                   // solo repositorio; "activa" = CONFIRMADA, CONDICIONAL o REACOMODO_PENDIENTE
    boolean equipoTieneReservaActiva(Long equipoId, FranjaHoraria franja, Long excluirReservaId); // null si no hay que excluir
    List<Reserva> futurasActivasDeEquipo(Long equipoId);
    List<Reserva> pendientesDeCierre(Instant finAnteriorA);   // CONFIRMADA o CONDICIONAL con fin < finAnteriorA
}
public interface ReservaComandos {                    // solo repositorio
    Reserva guardar(Reserva reserva);
}
public interface AvisoService {
    void avisarSocio(Reserva reserva, String mensaje);
    void avisarVisitante(Inscripcion inscripcion, String mensaje);
}
```

Métodos de la entidad `Reserva` (State, dueña D). Nadie cambia el estado a mano; cada método delega en el `EstadoReserva` actual y lanza el 409 `TRANSICION_INVALIDA` si no corresponde:

```java
void confirmar(ResultadoEvaluacion evaluacion);          // desde CONDICIONAL, o desde CONFIRMADA/CONDICIONAL al modificar
void dejarCondicional(ResultadoEvaluacion evaluacion);   // al crear, o desde CONFIRMADA/CONDICIONAL al modificar
void modificar(Long equipoId, Long objetoId, Long sitioId, FranjaHoraria franja); // solo CONFIRMADA o CONDICIONAL
void registrarEvaluacion(ResultadoEvaluacion evaluacion);   // sin cambiar estado
void pasarAReacomodo();                                     // guarda el estado anterior
void reasignar(Long nuevoEquipoId);                         // vuelve al estado anterior
void cancelar(MotivoCancelacion motivo);
void finalizar(boolean asistio, double horasUso);
void finalizarAutomaticamente();                            // cierre automático
```

Tipos compartidos dentro de ms-observaciones (para que no se declaren dos veces):

| Tipo | Paquete | Dueña |
|---|---|---|
| `Elegibilidad` (mismos campos que `ElegibilidadDTO` de A.3), `TipoHabilitacion`, `CategoriaSocio`, `MotivoInasistencia` | `cliente/socios` | A |
| `Equipo` (mismos campos que `EquipoDTO` de A.3), `TipoEquipo`, `Aptitud`, `EstadoEquipo` | `cliente/equipamiento` | B |
| `Veredicto`, `Advertencia`, `ResultadoEvaluacion`, `ContextoEvaluacion`, `ResultadoRegla`, `CategoriaObservacion`, `FuenteObjeto` | `factibilidad` y `catalogo` | C |
| `EstadoReserva`, `EstadoReservaState` y sus clases, `MotivoCancelacion` | `reserva` | D |
| `EstadoNoche`, `EstadoInscripcion` | `noche` | A |

Las clientes (`SociosClient`, `EquipamientoClient`) lanzan `ServicioNoDisponibleException` (503) si el otro servicio no responde. Cada llamadora decide según la sección 8 del dominio v4: 503 al reservar, último estado conocido en la reevaluación, REACOMODO_PENDIENTE y reintento en la reasignación.

### A.7 Parámetros

Se leen con `@ConfigurationProperties`. Valores iniciales:

| Archivo | Clave | Valor |
|---|---|---|
| ms-socios `application.yml` | `socios.cupo.inicial` / `.pleno` / `.investigador` | 1 / 2 / 4 |
| ms-socios | `socios.inasistencias.ventana-dias` / `.limite` · `socios.suspension.dias` | 90 / 3 · 30 |
| ms-observaciones `factibilidad.yml` | `factibilidad.elevacion-minima-grados` | 25 |
| `factibilidad.yml` | `factibilidad.sol.max-cielo-profundo` / `.max-brillante` | −18 / −6 |
| `factibilidad.yml` | `factibilidad.luna.max-iluminacion` · `factibilidad.muestreo-minutos` | 50 · 30 |
| `factibilidad.yml` | `factibilidad.clima.max-nubosidad` / `.humedad-advertencia` · `factibilidad.pronostico-alcance-dias` | 40 / 85 · 16 |
| `reservas.yml` | `reservas.anticipacion.min-horas` / `.max-dias` | 2 / 30 |
| `reservas.yml` | `reservas.turno.min-minutos` / `.max-horas` / `.multiplo-minutos` | 30 / 6 / 30 |
| `reservas.yml` | `reservas.cancelacion-tardia-horas` · `reservas.cierre-automatico-horas` · `reevaluacion.cron` | 3 · 24 · `0 0 * * * *` (perfil `demo`: `0 * * * * *`) |
| `factibilidad.yml` | `factibilidad.luna.elevacion-horizonte-grados` · `factibilidad.cache.pronostico-minutos` | 0 · 60 |
| `factibilidad.yml` | `externo.horizons.url` · `externo.openmeteo.url` | `https://ssd.jpl.nasa.gov/api/horizons.api` · `https://api.open-meteo.com/v1/forecast` |
| `reservas.yml` | `reservas.sitio-por-defecto` · `reevaluacion.cancelacion-clima-horas` · `demo.desfase-reloj` | 1 · 24 · `PT0S` |
| `noches.yml` | `noches.anticipacion-min-horas` · `noches.visitantes-por-equipo` (perfil `demo`: 2) · `noches.evaluacion-clima-horas` | 48 · 8 · 24 |
| ms-equipamiento `application.yml` | `eventos.reintento.cron` | `0 */1 * * * *` (cada minuto) |
| ms-equipamiento `application.yml` | `clientes.observaciones.url` (decisión 0003, punto 5) | `http://ms-observaciones:8083` |
| `clientes.yml` | Instancias de Resilience4j `socios`, `equipamiento` (y en `factibilidad.yml`, `horizons`, `openmeteo`): `retry.max-attempts: 4` (la primera llamada más 3 reintentos), `wait-duration: 500ms`, `enable-exponential-backoff: true`, `exponential-backoff-multiplier: 2`, `ignore-exceptions` con los errores 4xx; `circuitbreaker.sliding-window-size: 10`, `failure-rate-threshold: 50`, `wait-duration-in-open-state: 30s`. Timeouts de `RestClient`: conexión y lectura 3 s | — |

Los umbrales se comparan exactamente como dice el dominio: elevación estrictamente mayor que `elevacion-minima-grados`; Sol estrictamente menor que `max-cielo-profundo` o `max-brillante`; Luna rechaza con iluminación estrictamente mayor que `max-iluminacion` y elevación mayor que `elevacion-horizonte-grados`; nubosidad rechaza si es mayor que `max-nubosidad`; viento rechaza si es mayor que el umbral del equipo; humedad advierte si es mayor o igual que `humedad-advertencia`.

El umbral de viento y las horas de mantenimiento son atributos de cada equipo, no parámetros globales.

## Anexo B. Cambios respecto de la versión 1 del plan

| Tema | Versión 1 | Versión 2 |
|---|---|---|
| Documento de dominio | v3 | v4 (cierra casos sin resolver y fija la semana de R2 y el muestreo) |
| Decisiones pendientes | Siete temas [Pendiente] | Todos [Decidido] (sección 2.1) |
| Ciclo entre reservas y noches | `ReservaService` ↔ `NochePublicaService` (Spring no arranca) | Beans de solo consulta `ReservaConsultas` y `NocheConsultas` |
| Exportación del realm | Desde la consola | `kc.sh export --users realm_file` (la consola pierde usuarios y secretos) |
| `data.sql` con PostgreSQL | Sin configuración | `defer-datasource-initialization`, `sql.init.mode: always`, `currentSchema` (2.7) |
| Healthcheck de Keycloak | No especificado | `KC_HEALTH_ENABLED` y chequeo por bash al puerto 9000 (2.3) |
| Colección E2E | `.http` o Postman/Bruno | Solo Postman o Bruno (`.http` no soporta PKCE) |
| Usuarios de prueba | Cuatro | Diez, con `sub` fijos (2.8) |
| Rol VISITANTE | Rol por defecto, sin aclarar el efecto | Lo tienen todos; decisión documentada |
| Calendario | Sin fechas | Siete semanas (5.1) |
| Tareas nuevas del dominio v4 | — | A: charla, último equipo, reglas de inscripción · B: cierre automático y reasignación que respeta noches · D: transiciones de REACOMODO_PENDIENTE |
| Contratos | Resumidos | JSON, enums, códigos de error, endpoints públicos, interfaces, tipos compartidos y parámetros (Anexo A) |
| Revisión independiente | — | 45 observaciones aplicadas: orden de fuentes, nombres de State, modificación de reservas, tokens por método, `ReservaComandos`, fakes con perfil, ids y secuencias, perfil `demo`, actuator, 401 con ProblemDetail, parámetros y códigos que faltaban, reglas de implementación (Anexo C) |

## Anexo C. Reglas de implementación

Detalles que el dominio v4 define en sus reglas y procesos, reunidos acá para que las cuatro los implementen igual. Si algo de esta lista contradice al dominio, manda el dominio y se corrige este anexo.

**C.1 Modificar una reserva** (`PUT /api/reservas/{id}`, dueña D). Solo CONFIRMADA o CONDICIONAL, solo el socio dueño, con el inicio actual y el nuevo a 2 h o más (si no, 422 `R15_FUERA_DE_PLAZO` o `R13_ANTICIPACION`). Se repiten los pasos 2 a 7 del proceso A; R2 y R17 excluyen la propia reserva (`excluirReservaId`). El resultado puede ser CONFIRMADA o CONDICIONAL (`confirmar` o `dejarCondicional`); si falla, la reserva queda exactamente como estaba, en la misma transacción.

**C.2 Orden de los controles del proceso A.** R13 (anticipación y duración) → R17 (409) → ms-equipamiento: existe (404), operativo (`R5_EQUIPO_NO_OPERATIVO`), tipo distinto de ACCESORIO y apto (`R5_EQUIPO_NO_APTO`) → ms-socios: R1, R3, R2 → cielo → clima. El primer control que falla define el error.

**C.3 Cancelar y cerrar.** Cancelar o modificar solo antes del inicio del turno (si no, 422 `R15_FUERA_DE_PLAZO`). La cancelación tardía registra la inasistencia con `fecha` = inicio del turno y motivo `CANCELACION_TARDIA`. Cerrar desde el inicio del turno hasta `fin + reservas.cierre-automatico-horas`; `asistio: false` solo lo puede enviar INSTRUCTOR (un SOCIO que lo envía recibe 403). En el cierre y en la cancelación tardía, las llamadas remotas van primero y el cambio local se guarda solo si todas respondieron; si alguna no responde, 503 y la reserva queda como estaba (las llamadas son idempotentes por `reservaId`, así que reintentar es seguro).

**C.4 Elegir un equipo equivalente** (dueña B). Candidatos: `GET /internal/equipos?tipo=<tipo original>&aptitud=<la del objeto>&estado=OPERATIVO`, que incluye al equipo original si volvió a estar operativo. Se descartan los que tienen reserva activa o noche programada en la franja (`ReservaConsultas`, `NocheConsultas`). Se recorren en orden de `id` y, para cada uno, se consulta la elegibilidad del socio con la `habilitacionRequerida` del candidato; gana el primero con `habilitado: true`. Si ms-socios no responde, la reserva queda en REACOMODO_PENDIENTE. Con los datos de 2.8: si se rompe el Dobson A (3), una reserva de M42 de `socio.pleno` pasa al Dobson B (4); para `socio.investigador` el primer candidato es el telescopio principal (1, AMBAS).

**C.5 Advertencias.** RIESGO_ROCIO, CLIMA_DESFAVORABLE, CLIMA_SIN_VERIFICAR y ESTADO_NO_CONFIRMADO se recalculan en cada evaluación del clima; CIELO_SIN_VERIFICAR, en cada evaluación del cielo. La que ya no corresponde se quita. Una reserva CONDICIONAL fuera del alcance del pronóstico no lleva ESTADO_NO_CONFIRMADO (no hay nada que confirmar todavía). Se avisa al socio solo si el conjunto de advertencias cambió.

**C.6 Cachés** (dueña C). `CacheManager` propio con una configuración por caché, porque `spring.cache.caffeine.spec` aplica la misma a todas: `efemerides` sin vencimiento (clave: comando, sitio, inicio, fin y paso) y `pronostico` con vencimiento de `factibilidad.cache.pronostico-minutos` (clave: latitud y longitud del sitio). El alcance del pronóstico (R12) se decide por las filas devueltas: el turno está dentro si hay filas horarias hasta su fin.

**C.7 Noches públicas** (dueña A). Se evalúan desde el sitio por defecto. `climaEvaluado` se marca al aplicar R19 (también cuando la noche pasa a CHARLA); si Open-Meteo no responde, no se marca, se avisa una sola vez a los inscriptos (otro booleano, `avisoClimaNoConfirmado`) y se reintenta cada hora. `orden` es un número creciente por noche; la lista de espera se ordena por `orden`, y en R20 "los últimos" son las confirmadas de mayor `orden`, que pasan a EN_ESPERA; como su `orden` es menor que el de las que ya esperaban, quedan naturalmente delante. Al quitar el último equipo la noche pasa a CHARLA y el equipo queda registrado en la noche, pero en CHARLA ningún equipo cuenta para R17. Un instructor tiene un solo equipo por noche (si se repite, 422 `R18_NOCHE_INVALIDA`); dos noches superpuestas con el mismo instructor dan 409 `SOLAPAMIENTO`, también si una está en CHARLA.

**C.8 Equipos** (dueña B). Fin de mantenimiento: EN_MANTENIMIENTO → OPERATIVO y `horasUso = 0`. Reparación: FUERA_DE_SERVICIO → OPERATIVO sin reiniciar horas. Daño sobre un equipo EN_MANTENIMIENTO: pasa a FUERA_DE_SERVICIO sin un evento nuevo (ya no estaba operativo). Solo el paso de OPERATIVO a no operativo genera un `EventoPendiente`.

**C.9 Ventanas de 24 h.** Todas se evalúan con `Clock` y son inclusivas: "faltan 24 h o menos" es `inicio - ahora <= 24 h`; "24 h después del fin" es `ahora - fin >= 24 h`.
