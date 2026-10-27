# 01 · Realm de Keycloak
Autora: Trinidad Sivoff (A) · MR: pendiente · Estado: en diseño (secciones 1 a 4) · Decisiones: `docs/decisiones/0001-variables-de-entorno.md`, `docs/decisiones/0007-realm-semilla-y-datos-keycloak.md`

## 1. Objetivo funcional

Que cada persona del club pueda iniciar sesión y reciba un "carnet" digital, el token, que dice quién es y qué puede hacer: socio, instructor, comisión o visitante. Los servicios del club miran ese carnet antes de atender cada pedido.

Además:

- Una persona que no es socia puede **crear su propia cuenta** para anotarse en las noches públicas, sin que nadie del club tenga que darla de alta.
- Las tareas automáticas del sistema (reevaluar reservas, registrar horas de uso, avisar que un equipo se rompió) tienen **su propio carnet de sistema**, que no es el de ninguna persona.
- El equipo tiene **diez usuarios de prueba siempre iguales**, para que las pruebas den lo mismo en las cuatro computadoras y en cualquier clon limpio.

## 2. Relación con el dominio

No implementa ninguna regla de negocio (R1–R20), pero todas las que dependen de "quién es" o "qué rol tiene" se apoyan en este realm:

- **Sección 2 (actores y roles):** los roles SOCIO, INSTRUCTOR, COMISION y VISITANTE, y el rol técnico SERVICIO, que usan las tareas programadas y las acciones del sistema y nunca se asigna a personas.
- **Sección 9 (seguridad):**
  - Login con un cliente público y PKCE.
  - Autorregistro de visitantes.
  - VISITANTE como rol por defecto, así que socios, instructores y comisión también lo tienen: es la decisión aceptada que permite que cualquier persona con cuenta se inscriba en una noche pública.
  - Un cliente de servicio con client credentials.
  - La matriz de permisos se controla siempre por rol, y esos roles salen de acá.
- **R15 (propiedad):** para saber si una reserva o una inscripción es propia, se compara el `sub` del token con el dueño guardado. El `sub` lo pone Keycloak.
- **Proceso A, paso 1:** se valida el JWT y el rol SOCIO; el socio es el `sub`. Por eso los `sub` de los socios de prueba tienen que ser los mismos que los ids de ms-socios (dominio §4: `Socio.id` = `sub` del JWT).
- **Procesos B y C:** la reevaluación horaria, el registro de horas, la inasistencia y el aviso de equipo no operativo usan el token de `club-servicio`, con rol SERVICIO.
- **Proceso D, paso 2:** una persona con rol VISITANTE se inscribe. La crea el autorregistro.

## 3. Responsabilidad arquitectónica

El plan v2 le asigna a A el realm (`infra/keycloak/realm-club.json`, secciones 2.6 y 3) porque A es la dueña de la identidad: también escribe `club-commons/seguridad/`, ms-socios y la matriz de autorización. Así, quien define los roles es la misma persona que después los prueba fila por fila.

Keycloak no se programa: es un contenedor oficial que se configura. Por eso la tarea es un archivo JSON que Keycloak importa solo al arrancar (`start-dev --import-realm`, en el `docker-compose.yml` de B), más la forma de mantenerlo: cambios por consola y reexportación con `kc.sh export` (plan 2.2 y 6.4).

Lo consumen, sin que cambie su código:

- **api-gateway (C)**, **ms-equipamiento (B)** y **ms-observaciones (D)**: validan el token con `issuer-uri: http://localhost:8180/realms/club` y `jwk-set-uri: http://keycloak:8080/realms/club/protocol/openid-connect/certs`.
- **ms-equipamiento y ms-observaciones (B)**: piden el token de servicio con `client-id: club-servicio`, `client_credentials` y el secreto `${CLUB_SERVICIO_CLIENT_SECRET}` en `http://keycloak:8080/realms/club/protocol/openid-connect/token`.
- **Los conversores de roles** (por ahora los temporales de B y D; después el de commons, de A): leen `realm_access.roles`.

Lo que **no** le corresponde a esta tarea:

- El bloque de Keycloak del `docker-compose.yml`, `KC_HOSTNAME`, el healthcheck y las variables del `.env.example`: son de B y ya están.
- El conversor `realm_access.roles` → `ROLE_*`, las constantes de roles y el 401 y 403 con ProblemDetail: son `club-commons/seguridad/`, la próxima tarea de A, en otra rama.
- La configuración de `issuer-uri` y `jwk-set-uri` de cada servicio: es de cada dueña.
- Los socios en el `data.sql` de ms-socios: los escribe A en la tarea de ms-socios, con los mismos `sub`.

## 4. Decisiones de diseño

Las decisiones que no estaban en el plan quedan propuestas en la decisión 0007.

| Tema | Alternativas | Elegida y por qué |
|---|---|---|
| Cómo tener `sub` fijos si "el realm no se edita a mano" | a) JSON siempre a mano; b) usuarios por la API de administración; c) ids al azar copiados a ms-socios; d) semilla a mano una vez y después `kc.sh export` | **d)** La consola y la API no dejan elegir el id. La semilla se escribe una sola vez con los `id` de 2.8, se importa y se reexporta con `kc.sh`, y la exportación conserva los ids. Desde ahí rige el plan 6.4. Con c), los ids cambiarían en cada clon (0007, punto 1) |
| VISITANTE para los usuarios de prueba | a) Confiar en el rol por defecto; b) listar `default-roles-club` en cada usuario | **b)** Al importar un JSON, Keycloak no les suma los roles por defecto a los usuarios del archivo. Los que se crean después por consola o por autorregistro sí los reciben solos (0007, punto 2) |
| Roles de la service account de `club-servicio` | a) Los que pone Keycloak (`default-roles-club` + SERVICIO); b) solo SERVICIO | **b)** Mínimo privilegio: un token de sistema no se inscribe en noches. Coincide con el token de servicio de los tests de ms-equipamiento (0007, punto 3) |
| Cliente de las personas (`club-web`) | a) Password grant; b) Authorization Code + PKCE | **b)** Lo fija el plan 2.1 y 2.2. El password grant queda apagado (`directAccessGrantsEnabled: false`) y PKCE es obligatorio (`S256`): sin `code_challenge`, Keycloak rechaza el pedido |
| Redirect URIs de `club-web` | a) Una genérica; b) las de Postman y Bruno | **b)** Postman de escritorio, Postman web y Bruno, para que cada integrante use la herramienta que prefiera (0007, punto 4) |
| Cliente del sistema (`club-servicio`) | a) Público; b) confidencial con secreto | **b)** Client credentials exige un cliente confidencial. El secreto es el de desarrollo de la decisión 0001 (`club-servicio-dev-secret`), el mismo que reciben los servicios desde `.env` |
| Datos obligatorios de Keycloak 26 (email, nombre y apellido) | a) Dejarlos vacíos (el primer login frena en un formulario); b) quitarlos del perfil de usuario; c) valores de desarrollo | **c)** `<usuario>@club.example` y nombre y apellido sacados del usuario. No se toca la configuración del perfil y el login de prueba entra directo (0007, punto 6) |
| Verificación del email al autorregistrarse | a) Activada; b) desactivada | **b)** No hay servidor de correo: con la verificación activada, nadie podría terminar el registro |
| Roles que acompañan a VISITANTE en `default-roles-club` | a) Quitar `offline_access` y `uma_authorization`; b) dejarlos | **b)** El plan dice que VISITANTE "se agrega". Los otros dos no se usan en ningún `@PreAuthorize` y no molestan (0007, punto 7) |
| Claves privadas en la exportación | a) Subirlas; b) quitarlas en la revisión de cada exportación | **b)** Igual que el secreto (plan 2.2), no se suben cosas que permiten falsificar tokens. Keycloak genera claves nuevas en cada import (0007, punto 8) |
| Otros parámetros del realm (duración de tokens, SSL, política de contraseñas) | a) Ajustarlos; b) valores por defecto de Keycloak 26 | **b)** Ningún documento los pide: no se inventan |

**Consecuencias:**

- El `iss` de todos los tokens es `http://localhost:8180/realms/club`, aunque el token se pida por la red interna (`keycloak:8080`). Lo garantiza `KC_HOSTNAME`, en el compose de B, y es lo que esperan el Gateway y los servicios.
- Para aplicar una versión nueva del realm hace falta `docker compose down -v`, porque `--import-realm` no pisa un realm que ya existe. Eso borra también los datos de los servicios (documento 02 de B).
- Después de cada `down -v` los tokens viejos dejan de servir, porque las claves son nuevas.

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
