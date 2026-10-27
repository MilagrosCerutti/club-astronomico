# 01 · Realm de Keycloak
Autora: Trinidad Sivoff (A) · MR: pendiente · Estado: implementado y probado contra Keycloak (integración con los servicios pendiente) · Decisiones: `docs/decisiones/0001-variables-de-entorno.md`, `docs/decisiones/0007-realm-semilla-y-datos-keycloak.md`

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

| Archivo | Nuevo o modificado | Responsabilidad |
|---|---|---|
| `infra/keycloak/realm-club.json` | Nuevo | El realm `club` completo, exportado con `kc.sh export` y revisado (0007, punto 8). Keycloak lo importa al arrancar con un volumen limpio |
| `docs/decisiones/0007-realm-semilla-y-datos-keycloak.md` | Nuevo | Lo que el plan no definía (0007). En el paso 4 se le agregaron las notas del comando de exportación y la aclaración sobre `default-roles-club` |
| `docs/integrantes/a/01-keycloak-realm.md` | Nuevo | Este documento |

- `infra/keycloak/.gitkeep` (de B) se deja: Keycloak importa solo archivos `.json`.
- `docker-compose.yml` y `.env.example` no cambiaron: el compose ya montaba la carpeta, y el secreto de `.env.example` es el mismo del realm.
- `.env` es la copia local de `.env.example`. Está en `.gitignore` y no se sube.

## 6. Explicación del código

No hay código Java: la tarea es un archivo de configuración. Se armó en dos commits:

1. **Semilla** (`6c1a504`): un JSON de 184 líneas escrito a mano, con lo mínimo y los `id` de 2.8 (0007, punto 1).
2. **Exportación** (`59a8d41`): Keycloak importó la semilla, se reexportó con `kc.sh export` y se quitaron los `KeyProvider`. Es el archivo que queda (unas 2400 líneas), porque desde ahora rige el plan 6.4: cambios por consola y reexportación.

Partes del archivo que hay que saber explicar:

- **Realm:** `"realm": "club"`, `enabled`, `registrationAllowed: true` (autorregistro) y `verifyEmail: false` (0007, punto 6). Lo demás son valores por defecto de Keycloak 26 que no se tocaron (0007, punto 9): `sslRequired: external`, token de acceso de 300 s y código de autorización de 60 s.
- **`roles.realm`:** los cinco roles del plan 2.2, los dos que crea Keycloak (`offline_access`, `uma_authorization`) y `default-roles-club`.
  - `default-roles-club` es un **rol compuesto**: asignarlo equivale a asignar los roles que contiene. Contiene VISITANTE, `offline_access`, `uma_authorization` y los roles `view-profile` y `manage-account` del cliente `account`.
  - `defaultRole: default-roles-club` es lo que hace que Keycloak se lo asigne solo a cada usuario nuevo, por consola o por autorregistro.
- **`clients`:** además de los dos del club están `account`, `account-console`, `admin-cli`, `broker`, `realm-management` y `security-admin-console`. Son los clientes de sistema que Keycloak crea en todo realm, y no se tocan.
  - `club-web`:
    - `publicClient: true`: no tiene secreto, porque un cliente que corre en la máquina de una persona no puede guardarlo;
    - `standardFlowEnabled: true` es el Authorization Code;
    - `implicitFlowEnabled`, `directAccessGrantsEnabled` (password grant) y `serviceAccountsEnabled` están en `false`;
    - `redirectUris` tiene las tres de la 0007 y `webOrigins` es `["+"]`;
    - `attributes."pkce.code.challenge.method": "S256"` hace obligatorio PKCE.
  - `club-servicio`:
    - `publicClient: false` y `clientAuthenticatorType: client-secret`;
    - `secret: club-servicio-dev-secret` (decisión 0001);
    - solo `serviceAccountsEnabled: true`.
  - **Client scopes:** la semilla no los declaraba, a propósito. Keycloak asignó a los dos clientes sus scopes por defecto, y de ellos salen los claims que usan los servicios:
    - `basic`, cuyo mapper `sub` pone el `sub`;
    - `roles`, cuyo mapper `realm roles` pone `realm_access.roles`;
    - además `profile`, `email`, `web-origins` y `acr`.

    Si se hubiera escrito una lista a mano sin `basic`, el token no tendría `sub`.
- **`users`:** los diez de 2.8 y la service account.
  - **`id`** es el `sub` del token. La semilla lo fijó y la exportación lo conserva.
  - **`credentials`:** cada usuario tiene una de tipo `password`, guardada como `secretData` (hash y salt) y `credentialData` (algoritmo e iteraciones). La contraseña nunca está en claro.
  - **`realmRoles`:** cada uno lleva su rol propio más `default-roles-club` (0007, punto 2), y `visitante` lleva solo `default-roles-club`.
  - **`service-account-club-servicio`:** se vincula al cliente por `serviceAccountClientId: club-servicio` y tiene `realmRoles: ["SERVICIO"]`, sin `default-roles-club` (0007, punto 3). Su `id` lo generó Keycloak al importar la semilla (`2569aa5e-…`) y la exportación lo conserva.
- **`components`:** quedan solo las políticas de registro de clientes (`ClientRegistrationPolicy`). Los `org.keycloak.keys.KeyProvider` (`rsa-generated`, `rsa-enc-generated`, `hmac-generated-hs512`, `aes-generated`) se quitaron en la revisión porque guardan claves privadas (0007, punto 8). Sin ellos, Keycloak genera claves nuevas en cada importación.
- **Lo demás que trae la exportación** (21 flujos de autenticación, 14 client scopes, mappers y textos) es la configuración por defecto de Keycloak 26. No se cambió nada.

## 7. Flujo de ejecución

No hay controllers ni filtros propios. Hay tres flujos.

**Arranque e importación:**

```mermaid
sequenceDiagram
  participant C as docker compose
  participant KC as keycloak
  participant PG as postgres (base keycloak)
  C->>KC: start-dev --import-realm (después de postgres healthy)
  KC->>PG: ¿existe el realm club?
  alt volumen limpio
    KC->>KC: lee /opt/keycloak/data/import/realm-club.json
    KC->>PG: crea realm, roles, clientes y usuarios con sus id
    KC->>PG: genera claves nuevas (el archivo no trae KeyProvider)
  else ya existe
    KC->>KC: ignora el archivo (IGNORE_EXISTING)
  end
  KC-->>C: healthy (/health/ready en 9000)
```

**Persona que inicia sesión (Authorization Code + PKCE contra `club-web`):**

```mermaid
sequenceDiagram
  participant H as Postman, Bruno o navegador
  participant KC as Keycloak (localhost:8180)
  H->>H: genera code_verifier y code_challenge = SHA-256(verifier)
  H->>KC: /auth?client_id=club-web&code_challenge=...&code_challenge_method=S256&redirect_uri=...
  KC->>H: pantalla de login (o "Register")
  H->>KC: usuario y contraseña
  KC-->>H: redirección a la redirect_uri con ?code=... (vale 60 s y un solo uso)
  H->>KC: /token con code + code_verifier
  KC->>KC: SHA-256(code_verifier) == code_challenge?
  KC-->>H: access_token (iss, sub, realm_access.roles)
  H->>H: lo usa como Authorization: Bearer contra el Gateway (8080)
```

**Servicio que pide su token (client credentials contra `club-servicio`):**

```mermaid
sequenceDiagram
  participant S as ms-equipamiento / ms-observaciones
  participant KC as keycloak:8080 (red interna)
  participant O as servicio destino
  S->>KC: /token grant_type=client_credentials (club-servicio + secreto por Basic)
  KC-->>S: access_token con iss = http://localhost:8180/realms/club y roles [SERVICIO]
  S->>O: pedido /internal/... con Bearer
  O->>KC: (una vez, y cuando aparece un kid nuevo) /certs por jwk-set-uri
  O->>O: valida firma, iss y vencimiento; hasRole('SERVICIO')
```

El `iss` es el de `localhost:8180` aunque el token se pida por `keycloak:8080` porque el compose de B fija `KC_HOSTNAME`. Eso permite que el mismo `issuer-uri` valide tanto los tokens de las personas como los de servicio.

## 8. Interacciones

| Desde | Hacia | Qué se pide | Credencial | Si falla |
|---|---|---|---|---|
| Keycloak (arranque) | `/opt/keycloak/data/import` | `realm-club.json` | — | Si el JSON es inválido, Keycloak no arranca y el error queda en el log. Si el realm ya existe, ignora el archivo |
| Keycloak | `postgres:5432/keycloak` | Su base | `KEYCLOAK_DB_USER` / `_PASSWORD` | No arranca (documento 02 de B) |
| Persona (Postman, Bruno o navegador) | `localhost:8180/realms/club/protocol/openid-connect/auth` y `/token` | Login y canje del `code` | Usuario y contraseña, PKCE | Errores de la sección 11 |
| ms-equipamiento y ms-observaciones | `keycloak:8080/realms/club/protocol/openid-connect/token` | Token de servicio | `club-servicio` + `CLUB_SERVICIO_CLIENT_SECRET` | Lo maneja cada servicio: timeouts de 3 s en el pedido del token (decisiones 0003 y `0006-clientes-http-observaciones`, punto 9) |
| Gateway y servicios | `keycloak:8080/realms/club/protocol/openid-connect/certs` | Claves públicas para validar la firma | — | Sin claves, el token no se puede validar: 401 |

## 9. Persistencia

- Keycloak guarda el realm en su base `keycloak`, dentro del volumen `postgres-data` (documento 02 de B). El archivo solo se lee para la importación inicial.
- `--import-realm` saltea un realm que ya existe (`Strategy: IGNORE_EXISTING` en el log). Para aplicar una versión nueva del archivo hace falta `docker compose down -v`, que borra también los datos de los servicios.
- Lo que se crea después de importar, por ejemplo un usuario autorregistrado, vive solo en la base. No está en el archivo y desaparece con `down -v`, salvo que se reexporte.
- Las claves de firma también viven solo en la base. Como el archivo no las trae, cada `down -v` genera claves nuevas (sección 13: `kid` distinto).

## 10. Validaciones y reglas

No implementa reglas de negocio (sección 2). Las validaciones las hace Keycloak, según la configuración del archivo:

| Validación | Dónde se configura | Efecto comprobado |
|---|---|---|
| PKCE obligatorio en `club-web` | `attributes."pkce.code.challenge.method": "S256"` | Sin `code_challenge`: `invalid_request` (sección 13) |
| El `code` solo se canjea con su `code_verifier` | PKCE (RFC 7636) | Verifier equivocado: `invalid_grant` y el `code` queda invalidado |
| Sin password grant | `club-web.directAccessGrantsEnabled: false` | `unauthorized_client` |
| Redirección solo a URLs registradas | `club-web.redirectUris` | Una URL que no está en la lista da 400 y no redirige |
| Solo `club-servicio` con su secreto obtiene token de servicio | `club-servicio.clientAuthenticatorType` y `secret` | Secreto equivocado: `unauthorized_client` |
| VISITANTE para todo usuario nuevo | `defaultRole: default-roles-club` | Usuario autorregistrado con VISITANTE |
| Email, nombre y apellido obligatorios | Perfil de usuario por defecto de Keycloak 26 | El formulario de autorregistro los pide; los usuarios de prueba los traen y entran sin formulario (0007, punto 6) |
| Autorregistro sin confirmación por mail | `verifyEmail: false` | Se registra y entra directo |

## 11. Manejo de errores

Son respuestas de Keycloak (OAuth 2.0), no ProblemDetail del club:

| Caso | Qué se ve | Qué hacer |
|---|---|---|
| Secreto equivocado en `club-servicio` | `{"error":"unauthorized_client","error_description":"Invalid client or Invalid client credentials"}` | Revisar que `.env` tenga `CLUB_SERVICIO_CLIENT_SECRET=club-servicio-dev-secret` |
| Password grant contra `club-web` | `{"error":"unauthorized_client","error_description":"Client not allowed for direct access grants"}` | Es lo esperado: usar Authorization Code + PKCE |
| Pedido de autorización sin PKCE | 302 a la redirect URI con `error=invalid_request&error_description=Missing parameter: code_challenge_method` | Activar PKCE (S256) en Postman o Bruno |
| Redirect URI no registrada | HTTP 400 en la pantalla de Keycloak ("Invalid parameter: redirect_uri") | Usar una de las tres URLs de la 0007 |
| `code_verifier` equivocado | HTTP 400 `{"error":"invalid_grant","error_description":"PKCE verification failed: Code mismatch"}` | Iniciar sesión de nuevo: el `code` ya no sirve |
| `code` vencido (más de 60 s) o ya usado | HTTP 400 `{"error":"invalid_grant","error_description":"Code not valid"}` | Iniciar sesión de nuevo y canjear enseguida |
| Cambió `realm-club.json` y no se ve | Keycloak sigue con el realm viejo | `docker compose down -v` y levantar de nuevo |
| Token pedido antes de un `down -v` | 401 en el Gateway o el servicio: la firma no coincide con las claves nuevas | Pedir un token nuevo |
| `kc.sh export --file ... --users realm_file` (comando del plan 2.2) | `Property '--users' can be used only when exporting to a directory, or value set to 'same_file'...` | Usar `--users same_file` (sección 14) |
| `kc.sh export` con Keycloak en marcha | Código 1 con `Address already in use` en el puerto 9000, **después** de `Export finished successfully` | El archivo está completo: copiarlo igual (sección 14) |

## 12. Seguridad

- **Roles:** los cinco del plan 2.2 en `realm_access.roles`. VISITANTE llega a todos por `default-roles-club`. Además, en los tokens de persona aparecen `offline_access`, `uma_authorization` y `default-roles-club`, que ningún `@PreAuthorize` usa (0007, punto 7).
- **Mínimo privilegio en el token de sistema:** la service account de `club-servicio` tiene solo SERVICIO, sin VISITANTE (0007, punto 3).
- **Personas:** un cliente público sin secreto, con PKCE obligatorio:
  - quien intercepte un `code` no lo puede canjear sin el `code_verifier`;
  - el `code` vale una sola vez y por 60 s;
  - no hay password grant, así que ninguna aplicación ve la contraseña de la persona;
  - Keycloak redirige solo a las URLs registradas.
- **El repositorio no tiene nada que permita falsificar tokens:** sin claves privadas (`KeyProvider` quitados) y con contraseñas solo hasheadas. El único secreto es el de desarrollo de `club-servicio`, documentado en la decisión 0001 y en `.env.example`. Fuera de un entorno local se regenera.
- **Administración:** la consola de Keycloak usa el administrador inicial de `.env` (`KC_BOOTSTRAP_ADMIN_*`), que no se sube.
- **Emisor único:** todos los tokens llevan `iss = http://localhost:8180/realms/club`, también los que se piden por la red interna, y los servicios rechazan cualquier otro emisor.

## 13. Pruebas

Todo se probó contra Keycloak 26.6.4 con `docker compose down -v` y `docker compose up -d postgres keycloak`, es decir, desde un volumen limpio. Se hizo dos veces: con la semilla (paso 2) y con la exportación final (paso 3). Los resultados de la tabla son los de la exportación final.

| Prueba | Cómo | Resultado |
|---|---|---|
| Importación | `docker compose logs keycloak` | `Realm 'club' imported` y `Import finished successfully`; los dos contenedores healthy |
| Ids = `sub` de 2.8 | `kcadm.sh get users -r club` | Los diez coinciden |
| Roles efectivos de los diez usuarios | `kcadm.sh get users/<id>/role-mappings/realm/composite` | Rol propio + VISITANTE + `offline_access` + `uma_authorization`. `visitante`: solo los roles por defecto |
| Service account | `kcadm.sh get clients/<id>/service-account-user` y sus roles | Roles directos y efectivos: solo SERVICIO |
| Revisión de la exportación (0007, punto 8) | Script de Python sobre el JSON | Secreto `club-servicio-dev-secret`; `club123` no aparece; los diez usuarios con `secretData` hasheado; sin `privateKey` ni `secret` en `components` |
| Claves nuevas en cada importación | `kid` del RS256 antes y después del `down -v` | Distinto (`k45RS4Fb…` → `QnhLF1Tq…`) |
| Token de servicio desde el host | `curl` con client credentials contra `localhost:8180` | `iss = http://localhost:8180/realms/club`, `azp = club-servicio`, `realm_access.roles = ["SERVICIO"]` |
| Token de servicio desde la red interna | `docker run --network club-astronomico_club-net curlimages/curl:8.11.1` contra `keycloak:8080` | El mismo `iss` de `localhost:8180` y los mismos roles |
| Secreto equivocado | `curl -u club-servicio:otro` | `unauthorized_client` |
| Login con PKCE | URL de autorización en el navegador con redirect `https://oauth.pstmn.io/v1/callback` y `prompt=login`, canje del `code` con `curl` | `socio.inicial` (`11111111-…`, SOCIO), `instructor` (`66666666-…`, INSTRUCTOR), `comision` (`77777777-…`, COMISION) y `visitante` (`99999999-…`, solo roles por defecto). En los cuatro, `iss` correcto, `azp = club-web` y VISITANTE |
| Autorregistro | "Register" en la misma pantalla, canje del `code` y `kcadm` | `nuevo.visitante` con `sub` al azar. Rol directo: solo `default-roles-club`; efectivos: VISITANTE, `offline_access` y `uma_authorization` |
| Sin password grant | `curl -d grant_type=password -d client_id=club-web ...` | `unauthorized_client` |
| PKCE obligatorio | `curl -i` a `/auth` sin `code_challenge` | 302 con `error=invalid_request` (`Missing parameter: code_challenge_method`) |
| `code_verifier` equivocado | Canje de un `code` válido con otro verifier de 43 caracteres | 400 `invalid_grant` (`PKCE verification failed: Code mismatch`) |
| `code` invalidado después del intento | El mismo `code` con el verifier correcto | 400 `invalid_grant` (`Code not valid`) |
| Redirect URI no registrada | `curl` a `/auth` con `redirect_uri=https://malicioso.example/cb` | 400, sin redirección |

Cómo repetir las pruebas centrales (PowerShell; en Git Bash, anteponer `MSYS_NO_PATHCONV=1` a los `docker compose exec`):

```powershell
docker compose down -v; docker compose up -d postgres keycloak
docker compose ps                                          # esperar (healthy)
docker compose logs keycloak | Select-String "Realm 'club' imported"
curl.exe -s -u club-servicio:club-servicio-dev-secret -d grant_type=client_credentials `
  http://localhost:8180/realms/club/protocol/openid-connect/token          # pegar el access_token en jwt.io
curl.exe -s -d grant_type=password -d client_id=club-web -d username=socio.inicial -d password=club123 `
  http://localhost:8180/realms/club/protocol/openid-connect/token          # unauthorized_client
```

**No probado:**

- **Que los tres servicios autoricen con `hasRole` y la etapa 2 del plan (8.2):** ver la sección 17.
- **Postman y Bruno como herramientas.** Los logins se hicieron con el navegador, la URL de callback de Postman de escritorio y `curl` para el canje. Las URLs `https://oauth.pstmn.io/v1/browser-callback` y `https://oauth.usebruno.com/callback` están registradas pero no se usaron.
- **Login con PKCE de `socio.pleno`, `socio.investigador`, `socio.moroso`, `socio.suspendido`, `socio.inactivo` e `instructor2`:** sus ids y roles se comprobaron con `kcadm`, pero no se pidió su token.
- **Refresh token, cierre de sesión y vencimiento del token de acceso** (300 s, el valor por defecto).
- **El arranque en Linux o Mac y desde un clon limpio en otra máquina:** lo cubre la verificación rotativa del plan 3.

## 14. Configuración

### Variables (`.env`, decisión 0001)

| Variable | Para qué la usa esta tarea |
|---|---|
| `CLUB_SERVICIO_CLIENT_SECRET` | Tiene que ser `club-servicio-dev-secret`, el mismo valor que tiene el realm. Si no coinciden, falla el token de servicio |
| `KC_BOOTSTRAP_ADMIN_USERNAME` / `_PASSWORD` | Administrador de la consola (http://localhost:8180) y de `kcadm.sh` |
| `KEYCLOAK_DB_USER` / `_PASSWORD` | Base de Keycloak (de B) |

### URLs

| Para qué | URL |
|---|---|
| Emisor (`iss`, `issuer-uri`) | `http://localhost:8180/realms/club` |
| Login (personas) | `http://localhost:8180/realms/club/protocol/openid-connect/auth` |
| Token desde el host | `http://localhost:8180/realms/club/protocol/openid-connect/token` |
| Token desde la red interna (servicios) | `http://keycloak:8080/realms/club/protocol/openid-connect/token` |
| Claves (`jwk-set-uri`) | `http://keycloak:8080/realms/club/protocol/openid-connect/certs` |

### Cómo pedir un token en Postman o Bruno

- **Persona:** OAuth 2.0, Authorization Code con PKCE (SHA-256), client ID `club-web`, sin secreto. Como callback, una de las URLs de la 0007, punto 4. Los usuarios y sus `sub` están en el plan 2.8 y la contraseña es `club123`.
- **Servicio:** OAuth 2.0, Client Credentials, client ID `club-servicio`, secreto `club-servicio-dev-secret`. El access token URL es el del host.

### Cambiar el realm y reexportarlo (plan 6.4 y 0007, punto 8)

1. Hacer el cambio en la consola de Keycloak.
2. Exportar y copiar. Con `--file` va `--users same_file`: el `realm_file` del plan 2.2 solo vale con `--dir`.

   ```powershell
   docker compose exec keycloak /opt/keycloak/bin/kc.sh export --realm club --users same_file --file /tmp/realm-club.json
   docker compose cp keycloak:/tmp/realm-club.json infra/keycloak/realm-club.json
   ```

   Con Keycloak en marcha, el export termina con `Address already in use` en el puerto 9000 y código 1. Si antes apareció `KC-SERVICES0035: Export finished successfully`, el archivo está completo: se copia igual.
3. Revisar antes de subir:
   - el `secret` de `club-servicio` es `club-servicio-dev-secret`;
   - `club123` no aparece en claro;
   - los ids de 2.8 siguen iguales.
4. Quitar `components["org.keycloak.keys.KeyProvider"]` **sin reformatear el archivo**. Volver a escribirlo con Python cambiaría el formato de Jackson, que deja los arrays cortos en una línea, y el diff no se podría revisar. Se borra solo ese bloque del texto y se comprueba que el resultado sea el original sin esa clave:

   ```bash
   python - <<'EOF'
   import json, re
   ruta = 'infra/keycloak/realm-club.json'
   raw = open(ruta, encoding='utf-8', newline='').read()
   clave = '"org.keycloak.keys.KeyProvider"'
   i = raw.index(clave)
   j = re.compile(r'\s*:\s*').match(raw, i + len(clave)).end()
   _, fin = json.JSONDecoder().raw_decode(raw, j)          # dónde termina el array
   antes = raw[:i]
   nuevo = antes[:re.search(r',\s*$', antes).start()] + raw[fin:]   # también la coma anterior
   esperado = json.loads(raw); del esperado['components']['org.keycloak.keys.KeyProvider']
   assert json.loads(nuevo) == esperado                    # si falla, no escribe nada
   open(ruta, 'w', encoding='utf-8', newline='').write(nuevo)
   EOF
   ```

   Supone que `KeyProvider` no es el primer componente, como en la exportación actual. Si lo fuera, el `re.search` falla y el archivo no se toca.
5. Probar desde cero: `docker compose down -v` y `docker compose up -d postgres keycloak`. Después, las pruebas de la sección 13.

### `kcadm.sh` sin escribir la contraseña

Se inicia sesión con las variables del propio contenedor y la configuración queda en `/tmp`:

```bash
MSYS_NO_PATHCONV=1 docker compose exec keycloak bash -c '/opt/keycloak/bin/kcadm.sh config credentials --config /tmp/kcadm.config --server http://localhost:8080 --realm master --user "$KC_BOOTSTRAP_ADMIN_USERNAME" --password "$KC_BOOTSTRAP_ADMIN_PASSWORD"'
MSYS_NO_PATHCONV=1 docker compose exec keycloak /opt/keycloak/bin/kcadm.sh get users -r club --config /tmp/kcadm.config --fields id,username
```

### Notas para Windows

- En PowerShell 5.1, `curl` es un alias de `Invoke-WebRequest`: hay que usar `curl.exe`.
- En Git Bash, `MSYS_NO_PATHCONV=1` evita que las rutas `/opt/...` se conviertan en rutas de Windows.
- Si se le pasa un script a `docker compose exec ... bash` con un pipe desde PowerShell, el script llega con un BOM y bash no lo entiende. Usar un heredoc desde Git Bash.

## 15. Integración con el resto

**Ofrece:**

- **A C (Gateway) y a todas:**
  - el emisor `http://localhost:8180/realms/club` y las claves en `jwk-set-uri`, los dos ya configurados en el Gateway, ms-equipamiento y ms-observaciones;
  - los tokens de persona se piden con PKCE contra `club-web`, usando uno de los callbacks de la 0007.
- **A B y D:** el cliente `club-servicio` con `client_credentials`, el secreto de `.env` y un token con solo SERVICIO. Coincide con el registro `club-servicio` de `application.yml` y `clientes.yml` y con el token de los tests de ms-equipamiento (`Tokens.java`).
- **A todas:** los diez usuarios de 2.8 con sus `sub` fijos y el autorregistro para probar el proceso D.

**Consume:** el bloque `keycloak` del `docker-compose.yml` (B): `--import-realm`, el montaje de `infra/keycloak`, `KC_HOSTNAME` y el healthcheck. Ninguna integrante tiene que cambiar nada.

**No le corresponde:**

- el conversor `realm_access.roles` → `ROLE_*` y las constantes de roles (`club-commons/seguridad`, próxima tarea de A);
- el `issuer-uri` y el `jwk-set-uri` de cada servicio (cada dueña);
- los socios del `data.sql` de ms-socios, que repiten los `sub` de 2.8 (tarea de ms-socios de A).

## 16. Relación con el enunciado

- **Keycloak, OIDC, JWT y roles** (dominio v4, sección 12):
  - realm con los roles SOCIO, INSTRUCTOR, COMISION, VISITANTE y SERVICIO;
  - Authorization Code + PKCE para personas y client credentials para el sistema;
  - JWT firmado con RS256 y los roles en `realm_access.roles`.
- **Seguridad del dominio v4, sección 9:** autorregistro de visitantes, VISITANTE como rol por defecto y cliente de servicio. Además, el `iss` coincide por la red interna, que es la condición para que los servicios vuelvan a validar el token dentro de la zona de confianza.
- **Datos de prueba reproducibles** (plan 2.8): los mismos usuarios y `sub` en cualquier clon limpio.

## 17. Limitaciones y pendientes

- **La etapa 2 del plan (8.2) no se verifica en esta tarea.** Su criterio incluye `docker compose up -d` completo y `GET /api/socios/ping`, y ms-socios todavía no existe (no tiene `pom.xml` ni `Dockerfile`). El criterio de A "los tres servicios autorizan con `hasRole`" necesita además el conversor de `club-commons/seguridad`. Ambos se verifican cuando estén ms-socios y el conversor de commons.
- **La decisión 0007 está "propuesta"** hasta que el equipo la acuerde con el MR del realm.
- **El comando de exportación del plan 2.2 no funciona tal cual con Keycloak 26.6.4.** La corrección está en la 0007 y en la sección 14. Si el equipo quiere, se corrige también el plan, que es un documento de todas.
- **Cada reexportación depende de una revisión manual** (sección 14). Si alguien se olvida de quitar los `KeyProvider`, el repositorio quedaría con claves privadas que permiten firmar tokens válidos para ese Keycloak.
- **Después de cada `docker compose down -v`, los tokens viejos dejan de servir** (claves nuevas) y los usuarios autorregistrados se pierden.
- **El `sub` de la service account es un id al azar** (`2569aa5e-…`). Se conserva entre importaciones porque está en el archivo, pero nadie lo usa como identidad: se autoriza por el rol SERVICIO.
- **Los usuarios autorregistrados tienen `email_verified = false`**, porque no hay verificación por mail. No impide nada, ya que ningún servicio mira ese claim.
- **Las contraseñas de prueba (`club123`) están hasheadas en el repositorio.** Son de desarrollo, y fuera de un entorno local se cambian igual que el secreto.
- **Avisos pendientes** (al abrir el MR):
  - a C: el realm está listo, el `iss` coincide y los tokens de persona se piden con PKCE contra `club-web` usando los callbacks de la 0007;
  - a B: no tiene que cambiar nada, solo recordar el `down -v` para volver a importar.
