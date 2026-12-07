# 01 · Estructura inicial del repositorio
Autora: Milagros Cerutti (B) · MR: !1 · Estado: implementado

## 1. Objetivo funcional

Que las cuatro integrantes trabajen desde el primer día sobre un mismo repositorio, con la misma estructura de carpetas y las mismas reglas: cómo nombrar ramas y commits, quién es dueña de cada archivo, cómo se revisa un MR y qué nunca se sube. No resuelve ninguna necesidad del club todavía: prepara el terreno para que el resto se pueda construir en paralelo sin pisarse.

## 2. Relación con el dominio

No toca ningún proceso (A–D) ni regla (R1–R20). Deja preparadas las variables de entorno que después usan la seguridad (dominio v4, sección 9: el cliente de servicio) y las APIs externas (sección 7: Horizons y Open-Meteo, cuyas URLs se pueden cambiar para simular las fallas de la sección 8).

## 3. Responsabilidad arquitectónica

El plan v2 (secciones 2.6, 3 y 6.1) asigna a B el repositorio, la infraestructura, `.gitignore`, `.gitattributes`, `.env.example`, `CONTRIBUTING.md` y la plantilla de MR. B también es dueña del compose y del script de PostgreSQL, que son los que consumen las variables de `.env.example`. Por eso tiene sentido que sea ella quien fije sus nombres.

## 4. Decisiones de diseño

| Decisión | Alternativas | Elegida y por qué |
|---|---|---|
| Carpetas vacías en git | No crearlas hasta tener código | `.gitkeep` en cada carpeta de la sección 2.6. Git no versiona carpetas vacías, y así todas ven la estructura acordada desde el clon |
| Interior de los proyectos | Crear ya los paquetes de ms-observaciones | Solo la carpeta raíz de cada proyecto. El esqueleto de ms-observaciones es de D, y los demás proyectos los genera su dueña con Spring Initializr. Crear los paquetes ahora provocaría conflictos con ese trabajo |
| Fin de línea | Dejar que cada máquina decida | `.gitattributes` fuerza LF en `*.sh` y `mvnw`. Con CRLF fallan en Linux (Docker) |
| Nombres de variables de entorno | Que cada dueña elija los suyos | Fijados en `docs/decisiones/0001-variables-de-entorno.md`, porque los usan el compose, el script de Postgres y el realm |
| Base de Keycloak | Usar la base `club` | Credenciales propias (`KEYCLOAK_DB_USER` / `_PASSWORD`). El plan 2.1 la quiere aparte, y 2.3 no las listaba |
| Secreto de `club-servicio` | Marcador a completar | Valor fijo `club-servicio-dev-secret`, solo de desarrollo. Tiene que coincidir con el del realm, o el token de servicio falla |
| Contraseñas | Valores de ejemplo realistas | `cambiar`. Solo tienen que coincidir dentro de cada máquina, y así nadie confunde el ejemplo con una contraseña válida |
| URLs externas | Dejarlas vacías | Las públicas reales del Anexo A.7: no son secretas, y el `.env` funciona con solo copiarlo |
| CONTRIBUTING.md | Copiar la sección 6 completa | Un resumen práctico que remite al plan, que es el que manda. Deja afuera los pasos de configuración de GitLab, que hace B una sola vez |

Consecuencia: cambiar el nombre de una variable obliga a actualizar la decisión 0001 y avisar a las demás.

## 5. Estructura de archivos

| Archivo | Nuevo o modificado | Responsabilidad |
|---|---|---|
| `.gitignore` | Nuevo | Que no se suban compilados, logs, `.env`, el override local ni archivos de los IDE |
| `.gitattributes` | Nuevo | Normalizar los fines de línea (LF en scripts) |
| `.env.example` | Nuevo | Plantilla de variables, sin secretos reales |
| `CONTRIBUTING.md` | Nuevo | Acuerdos de trabajo de la sección 6 del plan |
| `.gitlab/merge_request_templates/Default.md` | Nuevo | Plantilla de MR con el checklist de 6.5 |
| `docs/decisiones/0001-variables-de-entorno.md` | Nuevo | Nombres de las variables y la base de Keycloak |
| `docs/integrantes/b/01-estructura-inicial.md` | Nuevo | Este documento |
| `.gitkeep` en `scripts/`, `infra/postgres/init/`, `infra/keycloak/`, los cinco proyectos y `docs/contratos/`, `integrantes/a`, `c`, `d`, `procesos/` y `pruebas/` | Nuevos | Mantener la estructura de 2.6 |
| `docs/reglas-del-equipo.md` y `docs/` (dominio, plan y diagramas) | Nuevos en git | Fuentes de verdad, que según 6.1 entran en el primer commit |

## 6. Explicación del código

No aplica: no hay código, solo archivos de configuración de git y documentación.

Las reglas de configuración que conviene saber explicar:

- **`.gitignore`:** `.env` ignora solo el archivo con ese nombre exacto, así que `.env.example` se sube. `docker-compose.override.yml` se ignora porque cada una lo usa para publicar puertos en su máquina (plan 2.1, Swagger).
- **`.gitattributes`:** `* text=auto` hace que git normalice los fines de línea. Las líneas siguientes fuerzan LF en los scripts que se ejecutan en Linux y CRLF en `mvnw.cmd`, que se ejecuta en Windows.

## 7. Flujo de ejecución

No aplica: no hay pedidos HTTP. El flujo de trabajo con git (rama → commit → MR → revisión → merge) está en `CONTRIBUTING.md`.

## 8. Interacciones

No aplica en tiempo de ejecución. Cuando se escriban, `.env.example` lo van a leer el `docker-compose.yml` (B), el script de PostgreSQL (B) y el realm de Keycloak (A, para el secreto).

## 9. Persistencia

No aplica. Las variables de los usuarios por esquema y de la base de Keycloak se usan en la tarea del compose y del script de PostgreSQL.

## 10. Validaciones y reglas

No aplica: no se implementa ninguna regla de negocio.

## 11. Manejo de errores

No aplica.

## 12. Seguridad

- `.env` está en `.gitignore`: los secretos reales nunca se suben.
- `.env.example` solo tiene marcadores, salvo el secreto de desarrollo de `club-servicio`, que está marcado como tal.
- La plantilla de MR incluye el ítem "No hay secretos ni archivos .env".
- `CONTRIBUTING.md` explica qué hacer si un secreto llega a subirse: regenerarlo, porque borrarlo en otro commit no alcanza.

## 13. Pruebas

- Probado: un `git add -n .` (en seco) lista los 27 archivos esperados, y `git check-ignore` confirma que `.env.example` no queda ignorado.
- No probado: que `.gitattributes` convierta bien los fines de línea, porque todavía no hay scripts `.sh` ni `mvnw`. Se va a verificar con `build-all.sh`.
- No probado: que la plantilla de MR aparezca en GitLab. Se verifica al abrir el primer MR.

## 14. Configuración

Variables de `.env.example`: `POSTGRES_PASSWORD`; `SOCIOS_DB_USER` / `_PASSWORD`, `EQUIPAMIENTO_DB_USER` / `_PASSWORD`, `OBSERVACIONES_DB_USER` / `_PASSWORD`; `KEYCLOAK_DB_USER` / `_PASSWORD`; `KC_BOOTSTRAP_ADMIN_USERNAME` / `_PASSWORD`; `CLUB_SERVICIO_CLIENT_SECRET`; `HORIZONS_URL` y `OPENMETEO_URL`. Para usarlas: `cp .env.example .env` y completar las contraseñas.

## 15. Integración con el resto

- **Ofrece:** la estructura de carpetas, los nombres de las variables (decisión 0001) y las reglas de trabajo.
- **Lo usan:** A (secreto de `club-servicio` en `realm-club.json`), C (`HORIZONS_URL` y `OPENMETEO_URL` en `factibilidad.yml` y en el perfil `demo`) y todas (ramas, commits y MR).
- **No le corresponde:** el README (D), el contenido de los proyectos (cada dueña) ni la configuración de ramas protegidas en GitLab, que se hace en la interfaz web (plan 6.1, pasos 4 a 7).

## 16. Relación con el enunciado

Prepara el trabajo colaborativo trazable por GitLab y la gestión de secretos fuera del repositorio. Es la base para el Docker Compose integral y reproducible (dominio v4, sección 12).

## 17. Limitaciones y pendientes

- Falta avisarle a A el valor del secreto de `club-servicio`.
- Siguen el `docker-compose.yml` con sus healthchecks, `infra/postgres/init/01-esquemas.sql` y `scripts/build-all.sh`.
- Hasta que no haya scripts, la regla de LF de `.gitattributes` no se puede comprobar.
