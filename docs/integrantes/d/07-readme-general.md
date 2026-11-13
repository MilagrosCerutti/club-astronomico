# 07 · README general, índice de la documentación y colección E2E del proceso A
Autora: Valentina Bolaño (D) · MR: !37, actualizado en el MR !49 · Estado: README e índice escritos; colección escrita y verificada: los cinco resultados los verificó A con el `SociosClient` real, sin el perfil `fake`, el 04/11/2026 (antes, CONFIRMADA y 409 con el perfil `fake`, 03/11/2026); `registrarInasistencia` y el 404 de un socio inexistente no se probaron de punta a punta · Decisiones: pasan a aceptadas la 0005 (MR !8), la 0008 (MR !13) y la 0020 (MR !35); no hay una decisión nueva · Rama: `docs/d-readme-general` · Continúa: documento 13 (README del Hito 3)

## 1. Objetivo funcional

Que cualquier persona del equipo, o de la cátedra, pueda clonar el repositorio, levantar el sistema y pedir un token sin preguntarle a nadie. Que encuentre toda la documentación desde un solo lugar. Y que el proceso más importante del club, reservar un turno, se pueda mostrar por el Gateway con sus cinco resultados, cualquier día y sin depender del clima real.

## 2. Relación con el dominio

- **Proceso A, pasos 1 a 7:** la colección recorre los cinco resultados del Hito 1 (plan 8.2, etapa 5):
  - CONFIRMADA;
  - CONDICIONAL (R12);
  - 422 por R8;
  - 409 por superposición (R17);
  - 503 con ms-socios detenido (dominio §8).
- **R13:** todos los turnos son de 1 h, empiezan en punto y caen entre 2 h y 30 días del "ahora" del servidor.
- **R15:** la limpieza cancela a más de 3 h del turno, así que no genera inasistencias.
- **§3 y §9:** el README describe la arquitectura, la zona de confianza, los dos clientes de Keycloak y los roles de los usuarios de prueba.

## 3. Responsabilidad arquitectónica

- **El README es mío** (plan 2.6 y 6.4): las demás escriben en `docs/integrantes/<x>/` y yo enlazo.
- **La colección E2E del proceso A y sus variables también** (plan 3, tareas compartidas; plan 8.4). Soy la líder del Hito 1.
- **No me corresponde, y no lo toqué:**
  - el compose y el script de PostgreSQL (B);
  - el realm (A);
  - los fixtures de WireMock y `docker-compose.demo.yml` (C);
  - `docs/procesos/proceso-a.md` (C);
  - los documentos de las demás.

  Lo que hace falta cambiar ahí quedó como aviso (sección 17).

## 4. Decisiones de diseño

| Tema | Alternativas | Elegida y por qué |
|---|---|---|
| Herramienta | a) Postman; b) Bruno | **b) Bruno.** Guarda archivos de texto que se revisan bien en un MR, no pide cuenta y su callback ya estaba en el realm (decisión 0007, punto 4). A ya lo había usado |
| Formato | a) `.bru`; b) YAML (OpenCollection) | **b).** Bruno 4.3 crea las colecciones en YAML. Copié los formatos de una colección de prueba armada con la app, fuera del repositorio, y no de memoria |
| Token | a) `{{token}}` copiado a mano; b) OAuth2 a nivel de colección, heredado | **b).** El token queda en la app y nunca en un archivo, que es lo que busca el plan 6.4 con `{{token}}`, y no hay que copiarlo. Cada `folder.yml` declara `auth: inherit`: sin eso, la carpeta corta la herencia ("No Auth") |
| Turno de la CONFIRMADA | a) Turno fijo del fixture con el reloj desplazado; b) APIs reales; c) Fixtures con plantillas | **a).** Las respuestas de WireMock son del 20/10/2026, de 08:30 a 09:30 UTC, y el evaluador exige las muestras exactas del turno. b) depende del cielo real; c) es un cambio en archivos de C (pendiente) |
| Reloj del demo | `DEMO_DESFASERELOJ` negativo, calculado al levantar | El servidor cree que es el 18/10/2026 a las 08:30 UTC, y el turno fijo queda a 2 días. El mismo número va a `docs/pruebas/proceso-a/.env` como `DESFASE_SEGUNDOS`, y la colección calcula con él los demás turnos |
| R8 | a) Escenario `horizons/bajo`; b) M31 | **b).** M31 se calcula en el servicio y, desde la latitud del club, nunca pasa de unos 14°. Da 422 cualquier día, sin reiniciar con otro escenario. a) tiene fecha fija y obliga a reiniciar ms-observaciones |
| 503 | a) En el *Runner*; b) A mano, con un seguro | **b).** Hay que detener ms-socios. El seguro (`SOCIOS_DETENIDO=si` en el `.env`) evita que el *Runner* cree una reserva por error |
| Limpieza | a) `down -v`; b) Cancelar lo creado; c) `skipRequest` | **b).** Si no hay nada que cancelar, se cancela la reserva `0`, que da 404 (la ruta no valida el id). c) no se pudo comprobar en Bruno 4.3 |
| Índice | a) `docs/README.md`; b) Sección del README | **b).** El plan 7.4 pide que el README tenga los enlaces, y un archivo nuevo no tendría dueña. No copia el estado de cada decisión, para no mantenerlo en dos lugares |
| Verificación sin `SociosClient` | a) Esperar a A; b) Perfil `fake` con un archivo fuera del repositorio | **b).** `..\demo-fake.yml` nunca se carga solo ni se puede commitear. No se usa el override porque `docker compose up` lo carga solo y cambiaría el stack normal sin que nadie lo note. Desde el MR !38, el camino por defecto es el `SociosClient` real, y el perfil `fake` queda como alternativa |

Se descartó crear una decisión nueva: no cambia ningún contrato ni ninguna regla. Son decisiones sobre cómo probar y cómo documentar.

## 5. Estructura de archivos

| Archivo | Nuevo o modificado | Responsabilidad |
|---|---|---|
| `README.md` | Modificado (reemplaza la plantilla de GitLab) | Estado, arquitectura, arranque, demo, tokens, usuarios, Swagger, tests, E2E, problemas frecuentes e índice |
| `docs/pruebas/proceso-a/opencollection.yml` | Nuevo | OAuth2 con PKCE y el script que calcula los turnos |
| `docs/pruebas/proceso-a/environments/demo.yml` | Nuevo | Gateway, ids de los datos de prueba y el turno fijo, sin secretos |
| `docs/pruebas/proceso-a/.gitignore` | Nuevo | El que genera Bruno: ignora `.env*` |
| `docs/pruebas/proceso-a/<carpeta>/folder.yml` (4) | Nuevos | Nombre, orden y `auth: inherit` |
| `docs/pruebas/proceso-a/00-preparacion/*.yml` (4) | Nuevos | Token, ids y 401 |
| `docs/pruebas/proceso-a/01-hito-1/*.yml` (4) | Nuevos | CONFIRMADA, CONDICIONAL, R8 y 409 |
| `docs/pruebas/proceso-a/02-manual/01-socios-detenido-503.yml` | Nuevo | 503, a mano |
| `docs/pruebas/proceso-a/03-limpieza/*.yml` (3) | Nuevos | Cancelan lo que se creó |
| `docs/decisiones/0005`, `0008`, `0020` | Modificados | Pasan a aceptadas |
| `docs/contratos/interfaces-observaciones.md` | Modificado | Estado de sus "Adiciones" (0005, 0008, 0020) |
| `docs/integrantes/d/01`, `02`, `06` | Modificados | Estado de las decisiones |
| `docs/integrantes/d/07-readme-general.md` | Nuevo | Este documento |

## 6. Explicación del código

- **El script de la colección** (`opencollection.yml`, `before-request`) corre antes de cada pedido.
  - Lee `DESFASE_SEGUNDOS` con `bru.getProcessEnv` y calcula `ahoraServidor = hora real + desfase`.
  - Arma tres turnos de 1 h que empiezan en punto: CONDICIONAL a +20 días, R8 a +3 días y 503 a +4 días.
  - Si no puede leer el desfase, corta con un mensaje que dice qué hacer, y ningún pedido sale.
- **`01-confirmada`** usa el turno fijo del entorno. Su último test compara `creadaEn`, que sale del `Clock` del servidor, con `ahoraServidor`: si difieren en más de 15 minutos, el `.env` quedó desactualizado.
- **Los `after-response`** guardan el id de cada reserva creada (`idConfirmada`, `idCondicional`, `idR8`). La limpieza lo usa, y si no hay id, cancela la `0`.
- **`04-sin-token`** es el único pedido sin la clave `auth`: en Bruno 4.3, que falte la clave significa "No Auth".
- **El README** tiene las dos versiones de cada comando que cambia entre bash y PowerShell: `build-all`, el desfase, `curl.exe` y los tests.

## 7. Flujo de ejecución

```mermaid
sequenceDiagram
    participant B as Bruno
    participant K as Keycloak (8180)
    participant G as Gateway (8080)
    participant O as ms-observaciones
    participant E as ms-equipamiento
    participant S as ms-socios
    participant W as WireMock
    B->>K: Authorization Code + PKCE (club-web, socio.pleno)
    K-->>B: JWT
    B->>G: POST /api/reservas (Bearer)
    G->>O: misma ruta, mismo JWT
    O->>O: R13, R17, objeto y sitio (base)
    O->>E: GET /internal/equipos/{id}
    O->>S: GET /internal/socios/{sub}/elegibilidad
    O->>W: Horizons y Open-Meteo
    O-->>G: 201 ReservaDTO o ProblemDetail
    G-->>B: respuesta
```

Con el perfil `fake`, las flechas a ms-equipamiento, ms-socios y WireMock no salen del servicio: las responden `FakeEquipamientoClient`, `FakeSociosClient` y `FakeEvaluadorFactibilidad`. El 409 se corta en R17, antes de cualquier llamada remota.

## 8. Interacciones

- **Keycloak:** el token de persona se pide con PKCE contra `club-web`, en `localhost:8180`. Sin password grant y sin archivos `.http` (plan 2.1).
  - Si Keycloak no responde, Bruno no manda los pedidos que heredan el token, porque primero intenta pedirlo.
- **Gateway:** todos los pedidos pasan por 8080. Ninguno usa `/internal/**`.
- **ms-observaciones:**
  - lo llaman `/api/reservas`, `/api/reservas/{id}/cancelacion`, `/api/catalogo/objetos` y `/api/reservas/ping`;
  - `/api/equipos` va a ms-equipamiento.
- **ms-socios:** sin el perfil `fake`, la elegibilidad la consulta el `SociosClient` real (A, MR !38). Si ms-socios no responde, la reserva termina en 503 (`02-manual`).

## 9. Persistencia

No agrega tablas ni consultas. La colección crea y cancela reservas en la base del demo, que es un volumen aparte (`club-astronomico-demo_postgres-data`) y no toca la del stack normal.

## 10. Validaciones y reglas

| Regla | Pedido | Dónde se implementa |
|---|---|---|
| R13 | Los turnos calculados la cumplen | `ValidadorTurno.validar` |
| R17 | `04-solapamiento` → 409 `SOLAPAMIENTO` | `ReservaService.controlarSolapamiento` |
| R5 | `03-equipos` comprueba que los equipos usados están operativos y son aptos | `ReservaService.controlarEquipo` |
| R8 | `03-r8-altura-minima` → 422 `R8_ALTURA_MINIMA` | `AlturaMinima` (C) |
| R12 | `02-condicional` → CONDICIONAL | `EvaluadorFactibilidadImpl` (C) y `ReservaService.aplicar` |
| §8 | `01-socios-detenido-503` → 503 | `SociosClientImpl` (A, MR !38) |
| R15 | La limpieza cancela a más de 3 h, sin inasistencia | `ValidadorTurno.esCancelacionTardia` |

## 11. Manejo de errores

Cada error se comprueba por el código HTTP y por el `codigo` del ProblemDetail (A.4). El 401 de esta corrida, tal como respondió el Gateway:

```json
{"type":"https://club-astronomico.local/errores/no-autenticado","title":"No autenticado","status":401,
 "detail":"Se requiere un token válido para acceder a este recurso","instance":"/api/reservas/ping","codigo":"NO_AUTENTICADO"}
```

| Pedido | HTTP | `codigo` |
|---|---|---|
| `04-sin-token` | 401 | `NO_AUTENTICADO` |
| `03-r8-altura-minima` | 422 | `R8_ALTURA_MINIMA`, con `regla` R8 |
| `04-solapamiento` | 409 | `SOLAPAMIENTO` |
| `01-socios-detenido-503` | 503 | `SERVICIO_NO_DISPONIBLE` |
| Limpieza sin nada que cancelar | 404 | `RESERVA_NO_ENCONTRADA` |

## 12. Seguridad

- Ningún archivo del repositorio tiene un secreto:
  - el token queda en Bruno;
  - `.env` lo ignora el `.gitignore` de la colección (comprobado con `git check-ignore -v`);
  - el secreto de `club-servicio` que figura en el README es el de desarrollo, el mismo de `.env.example` (decisión 0001).
- La colección usa solo `socio.pleno`, con el rol SOCIO, y su primer pedido controla que el `sub` del token sea el suyo.
- `04-sin-token` comprueba el 401 del Gateway con el formato de commons.
- El perfil `fake` va en un archivo fuera del repositorio, para que no llegue nunca al stack normal ni a un commit.

## 13. Pruebas

**Qué se verificó de verdad el 03/11/2026, en esta máquina:**
- **`./scripts/build-all.sh` en Git Bash:** club-commons con 88 tests en verde, y los cuatro proyectos empaquetados.
- **`docker compose -f docker-compose.yml -f docker-compose.demo.yml config`:** el proyecto se llama `club-astronomico-demo`, con su red y su volumen propios.
- **El bloque de PowerShell del desfase, tal cual figura en el README:** dio `PT-1426289S` y escribió `.env` con `DESFASE_SEGUNDOS=-1426289`.
- **Demo con `..\demo-fake.yml`:**
  - los siete contenedores en `(healthy)`, `wiremock` incluido, porque su imagen trae un healthcheck;
  - el log confirma los perfiles `"demo", "fake"`;
  - `/actuator/health` respondió `UP` y `/api/reservas/ping` sin token, 401 `NO_AUTENTICADO`.
- **Bruno 4.3.0** abrió la colección sin reescribir ningún archivo (comparé las horas de modificación). `bru.getProcessEnv` leyó el `.env`.

**Resultados de la colección con `demo,fake`** (corrida con el *Runner* de Bruno):

| Pedido | Resultado | Esperado |
|---|---|---|
| `00/01-ping` | Verde: 200, `ms-observaciones`, token de `socio.pleno` | Sí |
| `00/02-catalogo` | Rojo: `read ECONNRESET`, sin código HTTP (ver abajo) | No |
| `00/03-equipos` | Verde | Sí |
| `00/04-sin-token` | Verde: 401 `NO_AUTENTICADO` | Sí |
| `01/01-confirmada` | Verde: 201, CONFIRMADA, FACTIBLE, `socio.pleno`, desfase coincidente | Sí |
| `01/02-condicional` | Rojo: 201 CONFIRMADA | Sí, a propósito: el evaluador falso siempre confirma |
| `01/03-r8-altura-minima` | Rojo: 201 en vez de 422 | Sí, a propósito |
| `01/04-solapamiento` | Verde: 409 `SOLAPAMIENTO` | Sí |
| `03/01`, `02` y `03` | Verdes: 200, CANCELADA, motivo SOCIO, incluida la de R8 | Sí |
| `02/01-socios-detenido-503` | No se corrió | — |

Qué queda probado con esa corrida:
- **La CONFIRMADA** recorre todo el camino: token PKCE, Gateway, controller, base y DTO. **No** prueba la evaluación de factibilidad.
- **El 409** se verifica igual que sin `fake`, porque R17 consulta la base.

**El ECONNRESET.** Falló una vez `02-catalogo` y no quedó ningún rastro en los logs del Gateway ni de ms-observaciones.
- Mandé el mismo pedido 15 veces por el Gateway con el token de servicio, y 5 pings: todos respondieron (403 y 200), sin ninguna conexión cortada.
- Después, `02-catalogo` sola en Bruno, 8 veces: todas en verde.
- Se toma como pasajero, probablemente una conexión reutilizada que ya estaba cerrada. No se confirmó la causa.

**El bloqueo optimista, visto fuera de los tests.** A las 21:05:00 UTC la limpieza canceló la reserva 1 mientras la reevaluación de cada minuto la estaba evaluando. El log mostró:

> `La reserva 1 cambió mientras se reevaluaba: queda como la dejó el otro cambio y se revisa en la pasada siguiente`

Es el caso de la decisión 0020: el guardado de la reevaluación falló por versión y no pisó la cancelación.

**Los cinco resultados con el `SociosClient` real (04/11/2026).** Esta corrida no es mía: la hizo A con el demo, **sin** el perfil `fake`, con Keycloak y ms-socios reales ([documento 07 de A](../a/07-obs-socios-client.md), sección 13), y me confirmó los resultados:

| Pedido | Resultado |
|---|---|
| `01/01-confirmada` | 201, CONFIRMADA, FACTIBLE |
| `01/02-condicional` | 201, CONDICIONAL (R12) |
| `01/03-r8-altura-minima` | 422 `R8_ALTURA_MINIMA` |
| `01/04-solapamiento` | 409 `SOLAPAMIENTO` |
| `02/01-socios-detenido-503` | 503 `SERVICIO_NO_DISPONIBLE` |
| `03/03-cancelar-r8` | 404 `RESERVA_NO_ENCONTRADA`: es lo esperado, porque el 422 no crea la reserva |

Sin `fake`, la CONFIRMADA también pasa por el evaluador real con los fixtures de WireMock, así que esa corrida confirma que el turno fijo da FACTIBLE.

**Comprobaciones del README:**
- los 58 enlaces relativos existen y están en git;
- las anclas `#documentación` y `#pruebas-de-punta-a-punta-proceso-a` apuntan a títulos que existen;
- `docs/pruebas/proceso-a/.env` aparece ignorado en `git check-ignore -v`.

**No se probó:**
- **Los cinco resultados con el `SociosClient` real, en mi máquina.** Los verificó A el 04/11/2026 (ver arriba). Yo no repetí esa corrida.
- **`registrarInasistencia` y el 404 de un socio inexistente, de punta a punta.** La colección solo consulta la elegibilidad de `socio.pleno`, que existe, y sus cancelaciones están a más de 3 h del turno, así que no generan inasistencias (R15). Según A, los dos casos están cubiertos solo contra un ms-socios simulado (`SociosClientImplTest`).
- **El stack normal** (`docker compose up --build -d` sin el demo) en esta tarea.
- **El README desde un clon limpio en otra máquina:** le toca a otra integrante (plan 3: en el Hito 1, A).
- **El bloque del desfase en bash y en macOS,** y el equivalente de `build-all` en PowerShell.
- **Varios puntos del README:** que el token dure 5 minutos, cambiar de usuario en Bruno con la sesión de Keycloak abierta, las URLs de Swagger y `chmod +x` en Linux.
- **Que GitLab arme las anclas con tilde:** se ve después del push.

## 14. Configuración

| Qué | Dónde | Valor |
|---|---|---|
| `DEMO_DESFASERELOJ` | Variable de la terminal, antes del `up` del demo | Segundos hasta el 18/10/2026 08:30 UTC, por ejemplo `PT-1426289S` |
| `DESFASE_SEGUNDOS` | `docs/pruebas/proceso-a/.env` (no se sube) | El mismo número, por ejemplo `-1426289` |
| `SOCIOS_DETENIDO` | El mismo `.env`, solo para el 503 | `si` |
| Perfil `fake` | `..\demo-fake.yml`, fuera del repositorio | `SPRING_PROFILES_ACTIVE: demo,fake` en ms-observaciones |
| Bruno | La app | 4.3.0, entorno `demo` |

Comandos: los del README ("Perfil demo" y "Pruebas de punta a punta"). No agrega dependencias ni parámetros.

## 15. Integración con el resto

- **Usa:**
  - los endpoints públicos de A.5 (`POST /api/reservas`, la cancelación, el catálogo de C, los equipos de B y el ping);
  - los datos de prueba de 2.8 (`data.sql` de B, `data-catalogo.sql` de C y el realm de A);
  - los fixtures y `docker-compose.demo.yml` de C.
- **Ofrece:**
  - el README y el índice para todo el equipo;
  - la colección como modelo para las de los procesos B, C y D: el formato de Bruno 4.3, la auth heredada por carpeta y las fechas relativas al reloj del servidor.
- **No le corresponde:**
  - el `SociosClient` real (A);
  - los fixtures con plantillas y `proceso-a.md` (C);
  - cambios en el compose (B);
  - mantener los documentos de las demás, que el índice solo enlaza.

## 16. Relación con el enunciado

- **Despliegue reproducible:** levantar desde un clon limpio con Docker Compose, con todos los contenedores healthy.
- **Seguridad con Keycloak:** tokens por Authorization Code con PKCE y client credentials, documentados para que cualquiera los pida.
- **Pruebas de punta a punta por el Gateway:** el Hito 1 del plan (8.2, etapa 5).
- **Documentación:** README e índice de la documentación general (plan 7.4).

## 17. Limitaciones y pendientes

- **Los cinco resultados con el `SociosClient` real: resuelto.** A integró el cliente en el MR !38 y verificó los cinco el 04/11/2026, sin el perfil `fake` (sección 13). "Estado" y "Pruebas de punta a punta" del README ya lo dicen.
- **`registrarInasistencia` y el 404 de un socio inexistente no se prueban de punta a punta:** la colección del proceso A no llega a esos casos (sección 13). Solo los cubre `SociosClientImplTest`, contra un ms-socios simulado.
- **Fixtures con plantillas (C):** que las respuestas de WireMock sigan la fecha del pedido, así la CONFIRMADA no necesita el turno fijo ni el desfase negativo.
- **El Sol del fixture no es real (C):** marca entre −25° y −27°, pero el 20/10/2026 el Sol sale en Buenos Aires cerca de las 09:10 UTC (cálculo aproximado, no de Horizons). Con datos reales, R9 rechazaría el turno fijo. El demo prueba el recorrido, no que el turno sea observable.
- **`docs/procesos/proceso-c.md`:** me toca a mí (plan 7.4: lo escribe D y lo revisa B).
- **La colección del proceso B (Hito 3a):** también es mía, como líder de ese hito.
- **`config/RolesRealmConverter` temporal en ms-observaciones:**
  - commons 1.1.0 ya tiene el suyo (decisión 0011);
  - falta cambiar la línea de `SeguridadConfig`, borrar la clase y su test, y comprobar que `ConversorConectadoTest` sigue pasando.
- **Verificación desde un clon limpio:** la hace otra integrante (plan 3; en el Hito 1, A).
- **Las anclas con tilde en GitLab:** se revisan en el MR !37.
- **La sección "Estado" del README:** se actualiza en cada hito.
