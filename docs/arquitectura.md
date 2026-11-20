# Arquitectura del backend del Club Astronómico

Este documento presenta el contexto del sistema (C1), los contenedores que lo ejecutan (C2), el límite de confianza y la estrategia de persistencia. Los diagramas se conservan junto al dominio v4; la explicación agrega los detalles necesarios para contrastarlos con `docker-compose.yml` y la configuración de los servicios.

## C1 · Contexto

![Diagrama C1: contexto del sistema](C1_contexto.png)

Socios, instructores, comisión directiva y visitantes usan el backend según sus responsabilidades. Keycloak autentica a las personas y emite los JWT; el backend valida esos tokens y aplica los permisos. Para los cálculos de observación, `ms-observaciones` consulta JPL Horizons y Open-Meteo. Es el único servicio que necesita salir a esas APIs externas.

## C2 · Contenedores

![C2: contenedores del despliegue](C2_contenedores.png)

Esta vista se completa abajo con el despliegue actual. En particular, el PostgreSQL del compose contiene la base `club` para los servicios y la base separada `keycloak` para Keycloak.

El rótulo de la flecha del Gateway a `ms-socios` nombra solo `/api/socios/**`, pero ese servicio recibe también `/api/habilitaciones/**`, como lo dice la tabla de rutas de abajo y el texto del dominio v4. El diagrama es el original del equipo y se conserva tal cual, acordado con el grupo el 20/11/2026. Su fuente editable no está en el repositorio: no se hizo con PlantUML, y el único `.puml` es el de la vista de trazabilidad, [`C2_trazabilidad.puml`](C2_trazabilidad.puml).

```mermaid
flowchart LR
  U[Usuarios] -->|OIDC| K[Keycloak: 8080 interno / 8180 host]
  K -->|JWT| U
  U -->|JWT| G[API Gateway: 8080 host]
  G -->|JWKS| K
  G -->|/api/socios/**, /api/habilitaciones/** + traceparent| S[ms-socios: 8081 interno]
  G -->|rutas + traceparent| E[ms-equipamiento: 8082 interno]
  G -->|rutas + traceparent| O[ms-observaciones: 8083 interno]
  S -->|JDBC · socios| P["PostgreSQL: club (tres esquemas) + keycloak (base separada)"]
  E -->|JDBC · equipamiento| P
  O -->|JDBC · observaciones| P
  S -. valida JWT .-> K
  E -. valida JWT .-> K
  O -. valida JWT .-> K
  O -->|REST + traceparent| S
  O -->|REST + traceparent| E
  E -->|aviso REST + traceparent| O
  O --> H[JPL Horizons]
  O --> M[Open-Meteo]
  C[club-commons JAR] -.-> S
  C -.-> E
  C -.-> O
```

| Contenedor o pieza | Responsabilidad y comunicación |
|---|---|
| API Gateway | Única entrada de las APIs del sistema. Valida el JWT y envía cada prefijo al servicio dueño. Si el destino no responde, devuelve 503 `SERVICIO_NO_DISPONIBLE`. Publica el puerto 8080 del host. |
| Keycloak | Realm `club`, autenticación OIDC, roles y emisión de tokens. Publica el puerto 8180 del host; dentro de Compose escucha en 8080. |
| `ms-socios` | Socios, cuotas, categorías, habilitaciones, inasistencias y suspensiones. Solo accesible dentro de la red Compose. |
| `ms-equipamiento` | Equipos, aptitud, horas de uso, mantenimiento y daños. Solo accesible dentro de la red Compose. |
| `ms-observaciones` | Catálogo, reservas, noches, factibilidad, reevaluación y comunicación con las APIs externas. Solo accesible dentro de la red Compose. |
| PostgreSQL | Base `club` para los tres servicios, con un esquema aislado por servicio. La base `keycloak` es aparte. No publica un puerto al host. |
| `club-commons` | JAR compartido de errores, roles y `FranjaHoraria`; lo usan los tres servicios y no se ejecuta como contenedor. |

El Gateway mantiene estos destinos, definidos en `api-gateway/src/main/resources/application.yml`:

| Prefijo | Servicio destino |
|---|---|
| `/api/socios/**` y `/api/habilitaciones/**` | `ms-socios` |
| `/api/equipos/**` | `ms-equipamiento` |
| `/api/reservas/**`, `/api/catalogo/**` y `/api/noches/**` | `ms-observaciones` |

## Trazabilidad de los pedidos (V9)

![Vista de trazabilidad: validación JWT, tokens de servicio y propagación de traceparent](C2_trazabilidad.png)

Esta vista no reemplaza al C2 de arriba: agrega el recorrido del `traceparent` desde el Gateway hacia los tres servicios, entre ellos y hacia las dos APIs externas, que es lo que V9 pide poder seguir. Su fuente editable es [`C2_trazabilidad.puml`](C2_trazabilidad.puml).

Los cuatro proyectos incorporan Micrometer Tracing con el bridge de Brave. Spring propaga el contexto entre pedidos HTTP usando el header estándar W3C `traceparent`, y agrega `traceId` y `spanId` a las líneas de log que se escriben. El muestreo se configura en 1.0 para que todos los pedidos tengan correlación. En el Gateway, que usa WebFlux, `spring.reactor.context-propagation: auto` permite que el contexto llegue al MDC aunque cambie el hilo. No hay Zipkin, exportador ni colector: la trazabilidad se consulta en los logs.

Las tareas programadas inician una traza propia por ejecución; no heredan el traceId de la solicitud que pudo originar el evento. Para vincular eventos relacionados se conserva su identificador de negocio. En el perfil demo se habilita DEBUG para los loggers de enrutamiento del Gateway y entrada/salida HTTP de los servicios, de modo que la prueba manual pueda encontrar el mismo traceId en los cuatro contenedores. Esa verbosidad no se activa en el compose base.

## Zona de confianza y seguridad

La zona de red interna es `club-net`, creada por Docker Compose. El compose publica solo los puertos 8080 (Gateway) y 8180 (Keycloak); los tres microservicios y PostgreSQL no publican puertos al host. Las comunicaciones internas usan los nombres de servicio de Compose. En el entorno local, las URLs publicadas usan HTTP (`localhost:8080` y `localhost:8180`); el C1 representa el límite lógico de la API, no una terminación TLS configurada por este compose.

La red interna sirve para limitar la exposición, pero no reemplaza la autenticación: el Gateway valida el JWT al recibir una llamada y cada microservicio vuelve a validarlo. Después, los servicios aplican roles y, cuando corresponde, verifican la propiedad del recurso. El Gateway no decide permisos de negocio. Tampoco enruta `/internal/**`: una llamada sin token recibe 401, porque la seguridad corre antes que el enrutamiento, y una con token válido recibe 404; los servicios usan esos endpoints entre sí por la red interna y exigen el token/rol definido para cada operación.

En los contenedores, el emisor del JWT se valida con la dirección pública configurada (`http://localhost:8180/realms/club`), mientras que las claves JWKS se descargan por la red interna desde `http://keycloak:8080`. Esa diferencia permite validar el `iss` que trae el token sin hacer que los contenedores dependan de la dirección `localhost` para comunicarse entre sí.

## Estrategia de persistencia

PostgreSQL aloja la base `club`, con los esquemas `socios`, `equipamiento` y `observaciones`. Cada microservicio usa un usuario propio, dueño de su esquema y sin permisos sobre los otros. Keycloak guarda sus datos en la base separada `keycloak`, también con usuario propio. El script `infra/postgres/init/01-esquemas.sql` crea esas bases, esquemas y permisos desde variables de entorno; las credenciales no se escriben en este documento.

Cada servicio lee y escribe sus propios datos. No se crean claves foráneas entre esquemas: cuando un servicio necesita información o una acción de otro, se comunica por la API REST interna en JSON. Esto conserva la propiedad de los datos y evita que un servicio consulte directamente las tablas de otro. En el perfil académico actual, Hibernate actualiza el esquema (`ddl-auto: update`) y los archivos SQL cargan datos de prueba de forma idempotente; el plan no incorpora Flyway.

Las cachés de efemérides y clima viven en memoria en `ms-observaciones`: no son persistencia de negocio y se pueden reconstruir consultando las APIs cuando el servicio reinicia. Las reservas, el catálogo y las noches sí se guardan en PostgreSQL.

### Esquema relacional de noches públicas

Este esquema corresponde al esquema `observaciones`. Las tablas las crea Hibernate (`ddl-auto: update`). La relación sólida representa una clave foránea; la punteada representa una relación lógica sin FK. La notación muestra la cardinalidad de la base: que cada noche tenga al menos un equipo es una regla adicional del código.

```mermaid
erDiagram
  noche_publica ||--o{ noche_equipo : "FK noche_id"
  noche_publica ||..o{ inscripcion : "noche_id, sin FK"

  noche_publica {
    bigint id PK "identity"
    timestamptz inicio "NOT NULL"
    timestamptz fin "NOT NULL"
    varchar estado "NOT NULL; CHECK: PROGRAMADA, CHARLA o FINALIZADA"
    integer cupo "NOT NULL; equipos x visitantes por equipo, se guarda al crear"
    boolean clima_evaluado "NOT NULL; DEFAULT false"
    boolean aviso_clima_no_confirmado "NOT NULL; DEFAULT false"
  }

  noche_equipo {
    bigint noche_id FK "NOT NULL; FK a noche_publica.id; sin PK"
    bigint equipo_id "NOT NULL; sin FK: id de ms-equipamiento"
    varchar instructor_sub "NOT NULL; sin FK: sub de Keycloak"
    varchar instructor_nombre "NOT NULL; se carga al crear la noche"
  }

  inscripcion {
    bigint id PK "identity"
    bigint noche_id "NOT NULL; sin FK; parte de uk_inscripcion_noche_orden"
    varchar visitante_sub "NOT NULL; sin FK: sub de Keycloak"
    varchar estado "NOT NULL; CHECK: CONFIRMADA, EN_ESPERA o CANCELADA"
    integer orden "NOT NULL; parte de uk_inscripcion_noche_orden (noche_id, orden)"
    varchar aviso_mensaje "NULL hasta el primer aviso"
    timestamptz aviso_fecha "NULL hasta el primer aviso"
  }
```

`equipo_id`, `instructor_sub` y `visitante_sub` no tienen FK porque identifican datos de `ms-equipamiento` o Keycloak. `inscripcion.noche_id` tampoco tiene FK, aunque ambas tablas estén en `observaciones` (decisión 0026, punto 12). En `noche_equipo`, `noche_id` sí tiene FK; la tabla no tiene PK porque representa una colección de valores de la noche.

Las restricciones únicas se aplican a `(noche_id, orden)`, no a `noche_id` por separado. El código también controla que una noche se cree con al menos un equipo, que un equipo no se repita en la misma noche y que una persona no tenga más de una inscripción no cancelada a esa noche. Los estados permitidos tienen restricciones `CHECK` en la base; las transiciones entre estados las controla el código.

## Referencias

- `docs/dominio-v4.md`, secciones 3 y 9: actores, contenedores, seguridad y zona de confianza.
- `docs/plan-v2.md`, secciones 2.1, 2.2, 2.7 y 7.4: persistencia, JWT, configuración de base y alcance de este documento.
- `docker-compose.yml`, `api-gateway/src/main/resources/application.yml` y `infra/postgres/init/01-esquemas.sql`: configuración ejecutable que se resume aquí.
