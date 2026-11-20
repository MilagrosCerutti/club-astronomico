# 06 · Arquitectura C1/C2 y persistencia

Autora: Trinidad (C) · Revisora: A · MR !57; actualizado en !80, !83 y !105 · Estado: revisado por A el 20/11/2026; sin cambios de código

## 1. Objetivo funcional

Explicar, con el contexto C1 y los contenedores C2, cómo se conectan las personas, los microservicios, Keycloak, PostgreSQL y las APIs astronómicas externas.

## 2. Relación con el dominio

Presenta la arquitectura de los procesos A–D del dominio v4 y el esquema relacional de las noches públicas en `observaciones`. No agrega reglas de negocio ni modifica contratos.

## 3. Responsabilidad arquitectónica

El plan asigna a C `docs/arquitectura.md`, con los diagramas C1 y C2, la zona de confianza y la estrategia de persistencia. A es la revisora prevista.

## 4. Decisiones de diseño

Se reutiliza C1 y se completa C2 con una vista actual del despliegue. El documento contrasta ambas vistas con el compose y las configuraciones actuales, distingue las bases `club` y `keycloak`, y aclara que el compose local publica HTTP aunque C1 represente la interfaz lógica de uso. También incluye el DER de noches públicas, con las claves foráneas y restricciones del esquema separadas de las reglas que valida el código. Se incorpora V9: `traceparent` y `traceId` en los logs, sin exportador.

## 5. Estructura de archivos

| Archivo | Estado | Responsabilidad |
|---|---|---|
| `docs/arquitectura.md` | Nuevo y actualizado | Contexto, contenedores, rutas, zona de confianza, persistencia y DER de noches públicas. |
| `docs/C1_contexto.png` | Referenciado | Vista de actores y sistemas externos. |
| `docs/C2_contenedores.png` | Referenciado | Vista de contenedores que describe el dominio v4. |
| `docs/C2_trazabilidad.png` | Nuevo | Vista de trazabilidad que muestra `arquitectura.md`. |
| `docs/C2_trazabilidad.puml` | Nuevo | Fuente editable de esa vista; el alcance de V9 está documentado en `09-c2-traceid.md`. |

## 6. Explicación del documento

La sección C1 presenta los actores y sistemas externos. C2 enumera los contenedores y las seis rutas públicas. Las secciones posteriores explican seguridad y persistencia con referencias a los archivos que las configuran; el DER detalla `noche_publica`, `noche_equipo` e `inscripcion`.

## 7. Flujo de ejecución

```mermaid
flowchart LR
  U[Persona] -->|OIDC login| K["Keycloak: 8080 interno / 8180 host"]
  K -->|emite JWT| U
  U -->|JWT| G["API Gateway: 8080 host"]
  G -->|JWKS| K
  G -->|rutas + traceparent| S["ms-socios: 8081 interno"]
  G -->|rutas + traceparent| E["ms-equipamiento: 8082 interno"]
  G -->|rutas + traceparent| O["ms-observaciones: 8083 interno"]
  O -->|REST + traceparent| S
  O -->|REST + traceparent| E
  E -->|aviso REST + traceparent| O
  S -->|esquema socios| DB["PostgreSQL: club (3 esquemas), keycloak (base aparte)"]
  E -->|esquema equipamiento| DB
  O -->|esquema observaciones| DB
  S -. valida JWT .-> K
  E -. valida JWT .-> K
  O -. valida JWT .-> K
  O --> H[JPL Horizons]
  O --> M[Open-Meteo]
```

## 8. Interacciones

Las personas obtienen tokens OIDC de Keycloak y llaman al Gateway. Los servicios se comunican por REST/JSON dentro de Compose; Micrometer propaga `traceparent` entre ellos. Las tareas programadas inician su propio traceId por ejecución. `ms-observaciones` consulta las APIs externas. Dentro de Docker, el `issuer-uri` público se usa para validar `iss`, y la URL JWKS interna permite obtener las claves de Keycloak.

## 9. Persistencia

La base `club` contiene los esquemas `socios`, `equipamiento` y `observaciones`, con un usuario propietario por esquema. Keycloak usa la base separada `keycloak`. No hay claves foráneas entre esquemas; cada servicio consulta los datos ajenos por API. En las noches, `noche_equipo.noche_id` sí tiene FK a `noche_publica`; `inscripcion.noche_id` es una referencia lógica sin FK y solo forma una restricción única compuesta con `orden`.

## 10. Validaciones y reglas

El documento no implementa reglas. Resume que el Gateway autentica y enruta, mientras que cada servicio aplica autorización por rol y, cuando corresponde, por propiedad.

## 11. Manejo de errores

No agrega manejo de errores. El Gateway no enruta `/internal/**`: sin token responde 401, porque la seguridad corre antes que el enrutamiento, y con un token válido responde 404 (`GatewayIntegrationTest.rutaInternaNoSeEnrutaConTokenValido`). Desde el MR !99, si el destino no responde, devuelve 503 `SERVICIO_NO_DISPONIBLE` como ProblemDetail y escribe un WARN. Las demás respuestas de autenticación y las reglas de negocio se resuelven en los componentes responsables descritos por el plan.

## 12. Seguridad

Solo el Gateway y Keycloak publican puertos en el compose. Los microservicios vuelven a validar el JWT y autorizan cada operación. La red interna limita la exposición, pero no sustituye la autenticación. El C1 ubica a Keycloak como sistema externo y el C2 lo muestra dentro del compose, y no es una contradicción: el C1 es la vista lógica, donde la identidad es un proveedor que el club consume, y el C2 es la de despliegue, donde ese proveedor corre como un contenedor más de `club-net`.

## 13. Pruebas

No se ejecutaron pruebas de código porque el cambio es documental. Se contrastaron rutas, puertos, URLs de Keycloak, esquemas y tracing con las configuraciones actuales. La colección manual V9 está en `docs/pruebas/proceso-a/02-manual/02-v9-traceid.yml`; la verificación del stack demo está registrada por B en `docs/integrantes/b/10-trazabilidad.md`, no se repitió en esta tarea.

## 14. Configuración

El compose publica 8080 para el Gateway y 8180 para Keycloak. PostgreSQL escucha dentro de la red; los microservicios y la base no publican puertos al host. La configuración usa PostgreSQL 17, `ddl-auto: update` y carga SQL idempotente. Los poms de los cuatro proyectos incluyen `micrometer-tracing-bridge-brave`; todos configuran `management.tracing.sampling.probability: 1.0`, y el Gateway además `spring.reactor.context-propagation: auto`. El DEBUG de enrutamiento y DispatcherServlet solo está en `docker-compose.demo.yml`, que además sube a DEBUG `HorizonsHttp` y `OpenMeteoHttp` de ms-observaciones. Para ver Swagger en desarrollo, un `docker-compose.override.yml` local publica 8081, 8082 y 8083; no se sube al repositorio.

## 15. Integración con el resto

El documento ofrece una vista compartida para las cuatro integrantes. Resume componentes de A, B y D sin cambiar su código; A, dueña de noches e inscripciones, confirmó el DER el 20/11/2026 contra `NochePublica`, `EquipoAsignado` e `Inscripcion`. V9 usa el header estándar `traceparent` y no cambia contratos ni lógica de negocio.

## 16. Relación con el enunciado

Cubre el entregable `docs/arquitectura.md` del plan, sección 7.4: C1 y C2, zona de confianza y estrategia de persistencia. También ayuda a explicar el modelo C4 pedido por la cátedra.

## 17. Limitaciones y pendientes

- A revisó el documento y confirmó las restricciones del DER contra el esquema de la base el 20/11/2026.
- El compose local usa HTTP; no configura terminación TLS.
- No hay exportador de spans; V9 se consulta en logs. El DEBUG que muestra cada pedido solo se activa con el compose demo.
- No se verificó desde un clon limpio en esta tarea; esa comprobación corresponde a la integración del equipo.
