# 0007 · Realm de Keycloak: semilla con ids fijos y lo que el plan no define

Propone: Trinidad Sivoff (A) · Fecha: 27/10/2026 · Estado: propuesta (se acepta con el MR del realm)

> Numeración: en `docs/decisiones/` hay dos archivos 0006 (`0006-clientes-http-observaciones.md`, de B, y `0006-contrato-catalogo.md`, de C). Esta es la siguiente libre.

## Contexto

El plan v2 define el realm `club` (2.2): los cinco roles, VISITANTE en `default-roles-club`, el autorregistro, el cliente público `club-web` con Authorization Code + PKCE y sin password grant, y el cliente confidencial `club-servicio` con client credentials y SERVICIO en su service account. También define los diez usuarios de prueba con su `sub` fijo y la contraseña `club123` (2.8), y el secreto de desarrollo `club-servicio-dev-secret` (decisión 0001).

El plan también dice que `realm-club.json` "no se edita a mano": se cambia en la consola de Keycloak y se reexporta con `kc.sh export --users realm_file` (2.2 y 6.4). Para armarlo quedan problemas y huecos:

- **La consola no deja elegir el id de un usuario.** Keycloak lo genera al azar, pero el `sub` del token es ese id y tiene que ser el de 2.8, porque ms-socios lo usa como `Socio.id` (plan 2.1 y dominio §4).
- Al importar un realm desde un JSON, Keycloak crea cada usuario con los roles que dice el archivo y **no le suma los roles por defecto**. Sin VISITANTE, los usuarios de prueba no podrían inscribirse en noches públicas.
- Cuando Keycloak crea la service account de un cliente, le da `default-roles-club`, y su token llevaría también VISITANTE. Ningún documento dice si está bien.
- Ningún documento define las redirect URIs de `club-web`, y sin ellas no se puede iniciar sesión con PKCE.
- Keycloak 26 exige email, nombre y apellido a cada usuario. El plan 2.8 da solo usuario, `sub` y rol, y sin esos datos el primer inicio de sesión frena en un formulario para completarlos.
- `kc.sh export` exporta también las claves privadas con las que Keycloak firma los tokens.

## Decisión

1. **Semilla una sola vez y después solo `kc.sh export`.**
   - El primer `realm-club.json` se escribe a mano y contiene solo lo necesario, con los `id` de los usuarios de 2.8. Lo llamamos la semilla.
   - Se importa con un volumen limpio y enseguida se reexporta con el comando del plan 2.2, con la corrección del punto 8 (`--users same_file`). La exportación conserva los ids, y es la que queda en el repositorio.
   - De ahí en adelante rige el plan 6.4 sin excepciones: los cambios se hacen en la consola y se reexporta.
2. **`default-roles-club` explícito en cada usuario de la semilla.** Cada uno lleva su rol propio más `default-roles-club`, y así tiene VISITANTE. El usuario `visitante` lleva solo `default-roles-club`. Los usuarios que se crean después, por la consola o por autorregistro, reciben los roles por defecto solos, sin hacer nada.
3. **La service account de `club-servicio` tiene solo SERVICIO.** En la semilla se declara el usuario `service-account-club-servicio` con `realmRoles: ["SERVICIO"]`, sin `default-roles-club`. Es el mínimo privilegio: un token de sistema no necesita inscribirse en noches públicas. Además coincide con el token de servicio que arman los tests de ms-equipamiento (`Tokens.java`).
4. **Redirect URIs de `club-web`**, para que funcionen Postman y Bruno (plan 2.1, "Tokens para probar"):
   - `https://oauth.pstmn.io/v1/callback` (Postman de escritorio, con "Authorize using browser");
   - `https://oauth.pstmn.io/v1/browser-callback` (Postman web);
   - `https://oauth.usebruno.com/callback` (Bruno, con el navegador del sistema o con el suyo).

   Postman y Bruno, con su navegador propio, atrapan el código antes de cargar la página, así que en ese modo sirve cualquiera de las tres. `webOrigins: ["+"]` (los orígenes de esas URIs).
5. **Configuración de los dos clientes**, para que se cumpla el plan 2.2:
   - `club-web`: público; solo Authorization Code (`standardFlowEnabled`); implícito desactivado; `directAccessGrantsEnabled: false`, o sea sin password grant; `pkce.code.challenge.method: S256`, así Keycloak rechaza un pedido sin PKCE.
   - `club-servicio`: confidencial (`clientAuthenticatorType: client-secret`); `secret: club-servicio-dev-secret` (decisión 0001); solo `serviceAccountsEnabled`, sin ningún otro flujo.
6. **Datos de desarrollo de los usuarios:**
   - email `<usuario>@club.example` con `emailVerified: true` (`.example` es un dominio reservado que no existe);
   - nombre y apellido sacados del nombre de usuario: Socio Inicial, Socio Pleno, Socio Investigador, Socio Moroso, Socio Suspendido, Socio Inactivo, Instructor Uno, Instructor Dos, Comisión Directiva y Visitante Prueba;
   - contraseña `club123`, no temporal (plan 2.8);
   - `verifyEmail: false` en el realm: no hay servidor de correo, y el autorregistro no puede pedir una confirmación por mail.
7. **Roles por defecto como los deja Keycloak, más VISITANTE.** `default-roles-club` conserva `offline_access` y `uma_authorization`, porque el plan dice que VISITANTE "se agrega". En `realm_access.roles` aparecen esos dos roles y también el nombre del rol compuesto, `default-roles-club` (Keycloak incluye el compuesto junto con los roles que contiene; se comprobó en las pruebas del documento 01). El conversor les antepone `ROLE_` como a los demás, y ningún `@PreAuthorize` usa esos tres.
8. **Revisión de cada exportación antes de subirla** (amplía el plan 2.2):
   - el secreto de `club-servicio` tiene que ser `club-servicio-dev-secret`;
   - no puede haber contraseñas en claro (las de los usuarios salen como hash);
   - **se quitan los componentes `org.keycloak.keys.KeyProvider`**, que guardan las claves privadas con las que se firman los tokens. Sin ellos, Keycloak genera claves nuevas en cada importación.

   **Notas sobre el comando de exportación** (comprobadas con Keycloak 26.6.4 al hacer la primera exportación):
   - El comando del plan 2.2 combina `--file` con `--users realm_file`, y Keycloak lo rechaza: *"Property '--users' can be used only when exporting to a directory, or value set to 'same_file' when exporting to a file"*. Con `--file` va `--users same_file`, que también es el valor por defecto. El resultado es el que pide el plan: un único `realm-club.json` con los usuarios adentro.
     ```bash
     docker compose exec keycloak /opt/keycloak/bin/kc.sh export \
       --realm club --users same_file --file /tmp/realm-club.json
     docker compose cp keycloak:/tmp/realm-club.json infra/keycloak/realm-club.json
     ```
   - Con Keycloak en marcha, `kc.sh export` arranca un segundo proceso en el mismo contenedor. Ese proceso exporta y después falla al abrir el puerto de management, que ya usa el servidor: *"Unable to start the management interface on 0.0.0.0:9000 … Address already in use"*, con código de salida 1. Si antes apareció `KC-SERVICES0035: Export finished successfully`, el archivo está completo y se copia igual. La importación desde cero del paso siguiente lo confirma.
9. **Todo lo demás queda con los valores por defecto de Keycloak 26:** duración de los tokens, sesiones, `sslRequired: external`, política de contraseñas y tema de login. No se inventan valores que ningún documento pide.

## Alternativas

- **Escribir el JSON siempre a mano:** contradice el plan 6.4, y un JSON de Keycloak escrito a mano es fácil de romper. Se descarta.
- **Crear los usuarios por la API de administración o por `kcadm.sh`:** la API tampoco deja fijar el id, y el problema queda igual. Se descarta.
- **Aceptar ids al azar y copiarlos al `data.sql` de ms-socios:** cambiarían en cada clon limpio y en cada `docker compose down -v`, y el token dejaría de coincidir con el socio. Se descarta.
- **Dejar la service account con los roles por defecto:** es lo que hace Keycloak si no se toca nada, pero le da al token de sistema un permiso de persona que no necesita.
- **Una sola redirect URI genérica:** obliga a usar las dos herramientas solo con su navegador propio. Postman web y el navegador del sistema de Bruno no funcionarían.
- **Sacar el email y el nombre de los campos obligatorios del perfil de usuario:** son más cambios de configuración, y el formulario de autorregistro quedaría distinto del de Keycloak.
- **Quitar `offline_access` y `uma_authorization` de los roles por defecto:** es un cambio que el plan no pide y no evita ningún problema.
- **Subir las claves privadas de la exportación:** los tokens seguirían siendo válidos después de un `down -v`, pero cualquiera con acceso al repositorio podría firmar tokens que este Keycloak acepta. Se descarta.

## Consecuencias

- **A** mantiene `realm-club.json` y hace cada cambio por consola, con reexportación y la revisión del punto 8. Los `sub` de 2.8 se repiten en el `data.sql` de ms-socios (plan 8.4).
- **Todas:**
  - piden los tokens de persona con PKCE contra `club-web`, usando en su herramienta una de las URLs de callback del punto 4;
  - el token de `club-servicio` trae solo SERVICIO, y los de los usuarios de prueba traen su rol, VISITANTE, `offline_access`, `uma_authorization` y `default-roles-club`.
- **Después de cada `docker compose down -v`** Keycloak genera claves nuevas: los tokens viejos dejan de servir y hay que pedir uno nuevo. Los servicios bajan las claves nuevas solos por `jwk-set-uri`.
- **B y C** no tienen que cambiar nada: el compose ya importa la carpeta `infra/keycloak`, y el `iss`, las URLs y el nombre del cliente son los que ya usan.
