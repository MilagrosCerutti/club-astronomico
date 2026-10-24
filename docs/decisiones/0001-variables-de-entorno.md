# 0001 · Variables de entorno

Propone: B · Fecha: 23/10/2026 · Estado: aceptada

## Contexto

El plan v2 (2.3) lista qué variables lleva `.env`, pero no les da nombre a todas. Además, 2.1 dice que Keycloak usa una base `keycloak` aparte, y 2.3 no incluye sus credenciales.

## Decisión

Nombres fijos en `.env.example`:

| Variable | Para qué |
|---|---|
| `POSTGRES_PASSWORD` | Superusuario de PostgreSQL |
| `SOCIOS_DB_USER` / `_PASSWORD`, `EQUIPAMIENTO_DB_USER` / `_PASSWORD`, `OBSERVACIONES_DB_USER` / `_PASSWORD` | Un usuario por esquema (2.7) |
| `KEYCLOAK_DB_USER` / `KEYCLOAK_DB_PASSWORD` | **Nueva:** usuario de la base `keycloak` |
| `KC_BOOTSTRAP_ADMIN_USERNAME` / `_PASSWORD` | Administrador inicial de Keycloak 26 |
| `CLUB_SERVICIO_CLIENT_SECRET` | Secreto del cliente `club-servicio` |
| `HORIZONS_URL`, `OPENMETEO_URL` | URLs base de las APIs externas (Anexo A.7) |

- Las contraseñas van como `cambiar` en `.env.example`.
- El secreto de `club-servicio` tiene un valor explícito **solo de desarrollo**: `club-servicio-dev-secret`. Es el que A deja en `infra/keycloak/realm-club.json` al exportar el realm (2.2).
- Las URLs son las públicas reales: no son secretos, y apuntarlas a una URL inválida sirve para simular caídas.

## Alternativas

- Que Keycloak use la base `club` o su base embebida: se descarta, porque el plan 2.1 la quiere aparte.
- Dejar un marcador en el secreto: cada integrante tendría que copiarlo a mano del realm, y un secreto distinto en el realm y en `.env` hace fallar el token de servicio.

## Consecuencias

- El `docker-compose.yml` y el script de PostgreSQL (B) usan exactamente estos nombres.
- A usa `club-servicio-dev-secret` en el realm.
- Fuera de un entorno local, el secreto se regenera.
