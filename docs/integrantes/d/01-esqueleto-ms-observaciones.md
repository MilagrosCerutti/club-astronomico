# 01 · Esqueleto de ms-observaciones y avisos
Autora: Valentina Bolaño (D) · MR: !8 · Estado: implementado, integrado y probado de punta a punta: por el Gateway de C, con tokens reales del realm de A, en las colecciones de los procesos A a D (sección 17, actualizada en el documento 13) · Decisiones: `docs/decisiones/0005-esqueleto-ms-observaciones.md` · Contrato: `docs/contratos/interfaces-observaciones.md`

## 1. Objetivo funcional

ms-observaciones es el servicio donde viven las reservas, el catálogo, la factibilidad del cielo y del clima, el cierre de sesiones y las noches públicas. Lo programamos las cuatro, cada una en sus paquetes. Esta tarea arma la base común del servicio para que A, B y C puedan empezar a trabajar en sus partes desde la Fase 1 sin esperarse entre ellas:

- El proyecto compila, arranca y se conecta a su esquema de PostgreSQL.
- Cualquier pedido necesita un token válido de Keycloak; la salud del servicio y la documentación de Swagger son públicas.
- Hay un endpoint de prueba (`GET /api/reservas/ping`) que responde con token y rechaza sin token: es la parte de ms-observaciones del "esqueleto que camina".
- El "ahora" del servicio sale de un reloj que en el perfil `demo` se puede adelantar, para probar las ventanas de 24 h sin esperar.
- Cada pieza que una integrante necesita de otra (los clientes de socios y de equipamiento, el evaluador de factibilidad, las consultas de reservas y de noches, el cierre y la reasignación) existe como interfaz con una versión falsa, así cada una programa contra el contrato.
- Avisar al socio o al visitante: como el club no manda mails, avisar es dejar el último aviso guardado en la reserva o en la inscripción (se ve al consultarla) y escribirlo en el log.

## 2. Relación con el dominio

- **Dominio §4, "Aviso al socio o al visitante":** avisar significa guardar el aviso en la reserva o en la inscripción y registrarlo en el log. Lo implementa `AvisoService` (plan 2.5). Lo usan A (noches: promoción, R19, R20), B (reasignación y cierre) y D (proceso A y reevaluación).
- **Dominio §9 (seguridad):** el servicio es resource server y vuelve a validar el JWT que ya validó el Gateway (defensa en profundidad). Los permisos finos van con `@PreAuthorize` en cada endpoint, en las tareas siguientes.
- **Dominio §10 (componente común):** usa club-commons 1.0.1 (errores y `FranjaHoraria`). El conversor de roles todavía no está en commons (sección 4.4).
- **Dominio §11 (patrones):** esta tarea no implementa ninguno, pero deja las interfaces que los separan: `EvaluadorFactibilidad` (Strategy, C) y los tipos que usará `Reserva` (State, D, tarea 2).
- **Procesos A–D:** no implementa ningún paso. Deja los contratos del Anexo A.6 que usan los cuatro procesos.
- **Reglas:** ninguna se implementa acá. Los parámetros de R13, R14, R15 y del proceso B quedan cargados en `reservas.yml` (Anexo A.7) para las tareas siguientes.
- **Plan 8.2, etapa 2 (esqueleto que camina):** ping protegido con token 200 y sin token 401. **Plan 8.5 (perfil `demo`):** reloj desplazado y cron rápido.

## 3. Responsabilidad arquitectónica

El plan 2.6 me asigna `ms-observaciones/` como proyecto: `pom.xml`, `application.yml`, `config/SeguridadConfig`, el `Dockerfile` (cada proyecto, su dueña) y los paquetes `reserva/`, `reevaluacion/` y `aviso/`. El plan 4 resume la parte transversal de D: "configuración de ms-observaciones" y "seguridad de ms-observaciones". El plan 2.5 dice que D crea en la Fase 1 cada interfaz de ms-observaciones con su implementación falsa **en el paquete de la dueña**, y que al fusionarse ese código pasa a ser de la dueña.

`AvisoService` es de D (plan 2.5) porque el aviso al socio se guarda en la `Reserva`, que es de D, y porque lo usan las cuatro: tiene que estar desde el principio y no depender de ningún otro paquete.

**Qué no le corresponde a esta tarea:**
- `club-commons/seguridad/` (conversor de roles, constantes, 401 y 403 con ProblemDetail): es de A. Mientras no exista, uso un conversor temporal propio (sección 4.4).
- El realm de Keycloak (A), el Gateway y sus rutas (C), el `docker-compose.yml` (B) y el `docker-compose.demo.yml` (C).
- El contenido de `factibilidad.yml` (C), `clientes.yml` (B), `noches.yml` (A) y `data-catalogo.sql` (C): los creo vacíos para que el servicio arranque, y cada dueña los completa.
- Las implementaciones reales de las interfaces ajenas: cada dueña escribe la suya y borra el fake.
- La entidad `Reserva` con sus campos y el patrón State (tarea 2), el proceso A y R15 (tareas 3 y 4) y la reevaluación (tarea 5).

## 4. Decisiones de diseño

Las que no están en el dominio ni en el plan están en la decisión 0005, aceptada en el MR !8.

### 4.1 Proyecto y dependencias

| Decisión | Alternativas | Elegida y por qué |
|---|---|---|
| Versión | — | Spring Boot 3.5.16 (decisión 0002), Java 21, `groupId` `ar.edu.utn.frc.club`, `artifactId` `ms-observaciones`, paquete base `ar.edu.utn.frc.club.observaciones` (plan 2.1). Sin Spring Cloud: en este servicio nada lo usa (Resilience4j no depende de él) |
| Dependencias | Agregar cada una cuando la integrante la necesite | **Todas las de 2.1 juntas ahora** (plan 6.4), porque el pom es uno solo para las cuatro: `web`, `validation`, `data-jpa`, `oauth2-resource-server`, `oauth2-client` (token de servicio, B), `resilience4j-spring-boot3` 2.3.0 (la última 2.3.x) + `aop` (B y C), `cache` + `caffeine` (C), `springdoc-openapi-starter-webmvc-ui` 2.8.17 (la misma que ms-equipamiento), `actuator` (healthcheck), `postgresql`, `club-commons` 1.0.1 (decisión 0004). Tests: `spring-boot-starter-test`, `spring-security-test`, Testcontainers PostgreSQL |
| Lombok | No declararlo, como ms-equipamiento | **Declarado** porque el plan 2.1 lo lista ("solo en entidades") y así A y C pueden usarlo en sus entidades sin pedirme un cambio en el pom. Yo no lo uso en mi código: una herramienta menos que explicar |
| Paquetes | Por capa | Por funcionalidad (plan 2.1), con las dueñas de 2.6: `reserva/`, `reevaluacion/`, `aviso/` (D); `catalogo/`, `factibilidad/`, `astro/`, `externo/` (C); `cierre/`, `reasignacion/`, `cliente/equipamiento/` (B); `noche/`, `cliente/socios/` (A); `config/` compartido (`SeguridadConfig` y lo base, D; `ClientesHttpConfig`, B) |
| Clase principal | `@EnableConfigurationProperties` con la lista de clases | `@ConfigurationPropertiesScan`: los `@ConfigurationProperties` de cada dueña se registran solos, sin que nadie toque la clase principal |
| Empaquetado e imagen | — | `spring-boot-maven-plugin` y el Dockerfile del plan 8.3 (copia `target/*.jar` sobre `eclipse-temurin:21-jre`, `EXPOSE 8083`). Maven Wrapper 3.9.16, el mismo de ms-equipamiento |

### 4.2 Configuración partida por área

| Decisión | Alternativas | Elegida y por qué |
|---|---|---|
| Archivos | Un solo `application.yml` | Plan 2.6: `spring.config.import: classpath:reservas.yml,classpath:factibilidad.yml,classpath:clientes.yml,classpath:noches.yml`. Cada una edita solo su archivo: se evita el conflicto más frecuente en un servicio compartido |
| Archivos de A, B y C que todavía no existen | a) Prefijo `optional:` en el import; b) crearlos vacíos | **b)** `factibilidad.yml`, `clientes.yml`, `noches.yml` y `data-catalogo.sql`, solo con un comentario que dice quién es la dueña y que D lo creó en el esqueleto para que ella lo complete (el `.sql` lleva además un `SELECT 1;`, sección 4.8). El `application.yml` queda literal como en 2.6 y 2.7, y si alguien borra o renombra un archivo el servicio no arranca: el error se ve enseguida. Con `optional:` un nombre mal escrito se ignoraría sin aviso. Decisión 0005, punto 1 |
| Mis parámetros | Escribirlos cuando los use | Todos los de `reservas.yml` del Anexo A.7 ya cargados, con sus valores iniciales. En esta tarea solo se lee `demo.desfase-reloj`; los demás los leen con `@ConfigurationProperties` las tareas 3 a 5 |
| Perfil `demo` | `application-demo.yml` | Un segundo documento dentro de `reservas.yml` (`spring.config.activate.on-profile: demo`) con `reevaluacion.cron: "0 * * * * *"` (A.7 y 8.5): los valores normales y los de `demo` se leen juntos |

### 4.3 Persistencia (plan 2.7)

| Decisión | Alternativas | Elegida y por qué |
|---|---|---|
| Conexión | — | `jdbc:postgresql://postgres:5432/club?currentSchema=observaciones`, usuario y contraseña de `OBSERVACIONES_DB_USER` y `OBSERVACIONES_DB_PASSWORD` (decisión 0001; el compose ya los pasa) |
| Esquema y datos | Flyway | `ddl-auto: update`, `default_schema: observaciones`, `defer-datasource-initialization: true`, `sql.init.mode: always` y `data-locations: classpath:data-catalogo.sql` (2.7) |
| Open in view | El valor por defecto (activado) | `open-in-view: false`, igual que ms-equipamiento: no hay consultas a la base fuera de los servicios y ninguna entidad llega al controller |
| Tests | H2 | Testcontainers PostgreSQL (plan 2.1) con un script que crea el esquema `observaciones`, y `-Duser.timezone=UTC` en surefire: B encontró que con la zona de la máquina (`America/Buenos_Aires`) PostgreSQL 17 rechaza la conexión (documento 04 de B, 4.1) |

En esta tarea no hay entidades propias: la primera es `Reserva`, en la tarea 2.

### 4.4 Seguridad (plan 2.2)

| Decisión | Alternativas | Elegida y por qué |
|---|---|---|
| Resource server | — | `SeguridadConfig` con `oauth2ResourceServer().jwt()`, `@EnableMethodSecurity`, sin sesión (`STATELESS`) y sin CSRF (no hay cookies). `issuer-uri: http://localhost:8180/realms/club` (para comparar el `iss`) y `jwk-set-uri: http://keycloak:8080/realms/club/protocol/openid-connect/certs` (para bajar las claves por la red interna). Con `jwk-set-uri`, Spring no llama a Keycloak al arrancar |
| Rutas públicas | — | `permitAll` solo en `/actuator/health`, `/actuator/health/**`, `/v3/api-docs/**`, `/swagger-ui/**` y `/swagger-ui.html`; todo lo demás `authenticated()`. Así un anónimo recibe 401 en el filtro y nunca llega al 403 del manejador de commons (documento 03 de B, sección 15) |
| Conversor de roles | a) Esperar a A; b) escribirlo en `club-commons/seguridad/` | **`club-commons/seguridad/` no existe todavía.** Sin conversor, Spring arma las autoridades con el claim `scope` y ningún `hasRole` funciona. Uso una clase **temporal** en mi paquete, `config/RolesRealmConverter`, igual a la de ms-equipamiento (decisión 0003, punto 6), que lee `realm_access.roles` y los convierte en `ROLE_*`. No toco el paquete de A. Cuando A lo publique, cambia una línea de `SeguridadConfig` y se borra la clase. Decisión 0005, punto 2 |
| 401 y 403 del filtro | Escribirlos acá | Hasta que existan el `AuthenticationEntryPoint` y el `AccessDeniedHandler` de A, el 401 y el 403 que corta el filtro salen con el estado correcto pero sin ProblemDetail. No duplico código de A |
| Ping | — | `GET /api/reservas/ping`, cualquier usuario autenticado (A.5), en `reserva/`. Responde `{ servicio, usuario }` con `usuario` = `sub` del token: A.5 no define el cuerpo y uso el mismo que ms-equipamiento (decisión 0003, punto 5) para que los tres pings sean iguales. Decisión 0005, punto 3 |
| Swagger | Sin configuración | `SwaggerConfig` mínimo: título y esquema bearer JWT, para que la interfaz muestre "Authorize" y se pueda probar con token |

### 4.5 Reloj (plan 2.1, 8.5 y A.7)

| Decisión | Alternativas | Elegida y por qué |
|---|---|---|
| Fuente del "ahora" | `Instant.now()` | Un bean `java.time.Clock` en UTC en `config/ClockConfig` (plan 2.1, fija D). Todos lo inyectan; los tests usan un `Clock` fijo |
| Reloj desplazado del perfil `demo` | Un `Clock` distinto solo con el perfil `demo` | `Clock.offset(Clock.systemUTC(), demo.desfase-reloj)`, con `PT0S` por defecto (A.7). Con desfase cero `Clock.offset` devuelve el reloj del sistema tal cual, así que fuera de `demo` no cambia nada. Se lee con `@ConfigurationProperties("demo")` (`DemoProperties`) |
| Variable de entorno del desfase | `${DEMO_DESFASE_RELOJ:PT0S}` en el yml, un nombre nuevo | El nombre que Spring deriva solo de la clave (relaxed binding): **`DEMO_DESFASERELOJ`** (puntos por `_`, sin guiones, en mayúsculas). Ejemplo: `DEMO_DESFASERELOJ=PT25H`. No se inventa ningún nombre; queda escrito en `reservas.yml` y en la decisión 0005, punto 4, para que C lo use en `docker-compose.demo.yml` |

### 4.6 Interfaces y fakes de la Fase 1 (plan 2.5 y A.6)

| Decisión | Alternativas | Elegida y por qué |
|---|---|---|
| Firmas | — | Exactamente las del Anexo A.6, sin agregar métodos |
| Dónde | Todas en un paquete `contratos/` | En el paquete de cada dueña (plan 2.5 y tabla de tipos de A.6): al fusionarse, el código pasa a ser de ella |
| Perfiles | Sin perfil | Cada fake lleva `@Profile("fake")`. La real de cada dueña llevará `@Profile("!fake")`. Nunca hay dos beans de la misma interfaz (reglas del equipo, regla 7). Hoy, sin el perfil `fake`, esas interfaces no tienen bean: nadie las inyecta todavía, así que el servicio arranca igual |
| Tipos compartidos | Que cada dueña los cree cuando los use | Todos los de la tabla de A.6, con los valores exactos de A.2, para que nadie los declare dos veces. Quedan para la tarea 2 `EstadoReservaState` y sus clases (State) |
| Dónde van los tipos de C | — | A.6 dice "`factibilidad` y `catalogo`" sin separar. Mi lectura: `Veredicto`, `Advertencia`, `ResultadoRegla`, `ResultadoEvaluacion` y `ContextoEvaluacion` en `factibilidad/`; `CategoriaObservacion` y `FuenteObjeto`, que son datos del objeto, en `catalogo/`. Decisión 0005, punto 7 |
| Tipos de Java de `Elegibilidad` y `Equipo` | — | Los mismos campos que los DTO de A.3: fechas como `Instant`, números con decimales como `double`, enteros como `int`, enums como los de A.2. `Equipo.habilitacionRequerida` usa `TipoHabilitacion`, que está en `cliente/socios` (A.6) |
| Datos de los fakes | Respuestas al azar | `FakeSociosClient` y `FakeEquipamientoClient` devuelven los socios y equipos de la sección 2.8 del plan; un `sub` o un equipo que no está ahí da `RecursoNoEncontradoException` con `SOCIO_NO_ENCONTRADO` o `EQUIPO_NO_ENCONTRADO`. `FakeEvaluadorFactibilidad` devuelve siempre FACTIBLE, sin advertencias y con cielo y clima verificados. Los demás devuelven `false` o una lista vacía, o solo escriben en el log. Decisión 0005, punto 6 |
| `Reserva` antes de la tarea 2 | Hacer ya la entidad completa | Una clase `Reserva` **provisoria**, sin `@Entity`, que tiene **solo** lo del aviso (`ultimoAviso`, `registrarAviso`, `getUltimoAviso`). Alcanza para que compilen `ReservaConsultas`, `ReservaComandos`, `ReasignacionService.reintentar(Reserva)` y `AvisoService`. La tarea 2 le agrega los campos, `@Entity` y el State; lo del aviso queda igual. Decisión 0005, punto 5 |
| `Inscripcion` (de A) | Esperar a A | Una clase `Inscripcion` provisoria en `noche/`, con solo lo del aviso. A la convierte en entidad conservando esos métodos. Decisión 0005, punto 5 |

### 4.7 Avisos (dominio §4, plan 2.5)

| Decisión | Alternativas | Elegida y por qué |
|---|---|---|
| Qué guarda el aviso | Dos campos sueltos en cada entidad | `Aviso`, un `record` `@Embeddable` (`mensaje`, `fecha`) en `aviso/`. La reserva y la inscripción guardan el último (`ultimoAviso`), con la misma forma que el JSON de A.5 (`ultimoAviso: { mensaje, fecha }`) |
| Quién lo persiste | `AvisoService` guarda con los repositorios de reservas y de inscripciones | **`AvisoService` no guarda.** Anota el aviso en la entidad (con la fecha del `Clock`), lo escribe en el log, y quien lo llama guarda la entidad en su propia transacción. Motivos: (1) siempre que se avisa, la reserva o la inscripción ya cambió (estado, advertencias, lista de espera) y quien llama la guarda igual; (2) si la operación falla, el aviso tampoco queda guardado (C.1: "la reserva queda exactamente como estaba"); (3) no necesita el repositorio de inscripciones de A, que no es una flecha del grafo del plan 1. Depende solo del `Clock`. Contradice la palabra "repositorio" del grafo y el "guarda" de 2.5: está explicado en la decisión 0005, punto 5, que tiene que aceptar A |
| Log | — | Una línea por aviso, en INFO (plan 8.4). Hoy dice el tipo de destinatario y el mensaje (`Aviso al socio: …`); a quién y sobre qué reserva o inscripción se suma cuando las entidades tengan esos datos (sección 4.8, paso 6, y sección 17) |
| Fake | Un `FakeAvisoService` | No hace falta: la real no depende de nada externo. Hay un solo bean, con y sin el perfil `fake` |

### 4.8 Lo que no está literal en el plan

Lo que agregué o decidí sin que el dominio ni el plan lo digan con esas palabras. Si afecta a otra integrante, también está en la decisión 0005.

| Qué | Por qué se hizo | Alternativa | Paso |
|---|---|---|---|
| Versiones exactas: `resilience4j-spring-boot3` **2.3.0**, springdoc **2.8.17**, Maven Wrapper con Maven **3.9.16**; el proyecto en versión `1.0.0` | El plan pide "2.3.x" y "2.8.x" sin fijar la última cifra, y no da la versión de Maven. 2.3.0 es la última 2.3.x publicada (existe una 2.4.0, pero el plan pide 2.3.x); springdoc y Maven son los mismos que usa ms-equipamiento, así los dos servicios se compilan igual | Otra versión dentro de 2.3.x / 2.8.x, o Maven de otra versión | 2 |
| Sin Spring Cloud en ms-observaciones | El plan 2.1 dice "Spring Cloud 2025.0.x (el tren compatible)", pero en este servicio no hay nada que lo use: el Gateway es el único con Spring Cloud, y Resilience4j se usa con su propio starter | Declarar el BOM de Spring Cloud sin usarlo | 2 |
| Lombok como procesador de anotaciones declarado en el `maven-compiler-plugin`, y excluido del JAR | Java 21 avisa que en versiones futuras deja de buscar procesadores de anotaciones por su cuenta; declararlo evita que un día deje de funcionar sin aviso. Lombok solo trabaja al compilar, así que no hace falta dentro del JAR. Es lo mismo que genera Spring Initializr | Declarar solo la dependencia | 2 |
| `spring.jpa.open-in-view: false` | Por defecto Spring deja abierta la conexión con la base durante todo el pedido, incluso mientras se arma el JSON. Apagarlo obliga a que todo acceso a la base pase dentro del servicio y no por accidente en el controller. Lo mismo hizo ms-equipamiento | Dejar el valor por defecto (`true`), que además escribe una advertencia en el log al arrancar | 2 |
| `@ConfigurationPropertiesScan` en la clase principal | Cada integrante va a leer sus parámetros con su propia clase `@ConfigurationProperties` (dominio §4, A.7). Con el escaneo, cualquier clase así dentro de `ar.edu.utn.frc.club.observaciones` se registra sola y nadie tiene que tocar la clase principal, que es mía. Afecta a las demás: decisión 0005, punto 8 | `@EnableConfigurationProperties(...)` con la lista de clases, que cada una tendría que pedirme agregar | 2 |
| `SELECT 1;` en `data-catalogo.sql` | Al correr los tests, Spring rechazó el archivo con solo comentarios (`'script' must not be null or empty`): saca los comentarios y un script sin ninguna sentencia es un error. Los `.yml` con solo comentarios no tienen ese problema. `SELECT 1` no hace nada en la base y permite dejar `data-locations` literal como en 2.7. C lo borra cuando agrega sus datos. Afecta a C: decisión 0005, punto 1 | Prefijo `optional:` y no crear el archivo, o sacar `data-locations` del `application.yml` hasta que C tenga datos (C tendría que tocar mi archivo) | 2 |
| El registro del cliente `club-servicio` (token de servicio) no está en el `application.yml` | El token de servicio es de B (plan 2.1 y 3: `ClientesHttpConfig`). En ms-equipamiento ese registro está en su `application.yml`; acá, cada área tiene su archivo, y el natural es `clientes.yml`. Sin registro, la dependencia `oauth2-client` no crea nada y el servicio arranca igual. Afecta a B: decisión 0005, punto 9 | Ponerlo yo en el `application.yml` | 2 |
| El perfil `demo` como un segundo documento dentro de `reservas.yml` | El plan 8.5 dice qué cambia en `demo`, pero no en qué archivo. Con un segundo documento (separado por `---`) que solo se activa con `demo`, el valor normal y el de `demo` quedan juntos y cada una maneja los suyos en su archivo | Un `application-demo.yml` aparte, que sería un archivo compartido por las cuatro | 2 |
| Testcontainers también para el test de arranque, con `esquema-observaciones.sql` | El plan 2.1 pide Testcontainers para los tests de repositorio; el de arranque también necesita una base porque la aplicación completa se conecta a PostgreSQL al levantar. El script crea el esquema `observaciones`, como `01-esquemas.sql` en el compose. Mismo enfoque que ms-equipamiento | H2 (descartado por el plan) o excluir la base del test, que dejaría de probar la configuración real | 2 |
| `-Duser.timezone=UTC` en los tests (surefire) | B encontró que, con la zona horaria de nuestras máquinas (`America/Buenos_Aires`), PostgreSQL 17 rechaza la conexión de Testcontainers. En UTC funciona, y es la zona del contenedor | Cambiar la zona de cada máquina | 2 |
| `PerfilDemoTest` separado de `ArranqueTest` | Cada perfil activo es un contexto de Spring distinto. Con un archivo por perfil se lee enseguida qué prueba cada uno: sin perfil, cron cada hora; con `demo`, cada minuto. Cuesta unos segundos más (otro contenedor) | Un solo archivo con los dos perfiles mezclados | 2 |
| `DemoProperties`: un `record` en `config/` con `@ConfigurationProperties("demo")` | El plan dice que los parámetros se leen con `@ConfigurationProperties` (A.7), pero no da nombre a las clases. Va en `config/` junto a `ClockConfig`, que es la única que lo usa; un `record` porque los parámetros no cambian mientras corre el servicio | `@Value("${demo.desfase-reloj}")` directo en `ClockConfig`, que el plan no usa para parámetros | 3 |
| `@DefaultValue("PT0S")` en `DemoProperties`, aunque `reservas.yml` ya diga `PT0S` | Si algún día alguien saca la clave del yml, el reloj sigue sin desplazarse en lugar de quedar en `null` y que el servicio no arranque | Sin valor por defecto: el yml sería la única fuente | 3 |
| `ApplicationContextRunner` en `ClockConfigTest` | Arma un contexto de Spring chico, solo con `ClockConfig` y `DemoProperties`, sin base ni web: prueba la configuración real (lectura de la clave y conversión a `Duration`) en milisegundos. Que en la aplicación completa también funcione lo prueba `ArranqueTest` | `@SpringBootTest`, que levanta todo y un PostgreSQL por cada variante; o crear `ClockConfig` con `new`, que no prueba la lectura de la clave | 3 |
| Los relojes se comparan con `equals` | `Clock.offset(...)` es igual a otro si tiene la misma base y el mismo desfase. Así el test no lee la hora ni necesita tolerancias, y da el mismo resultado a cualquier hora (reglas del equipo, regla 8) | Comparar `clock.instant()` con la hora actual más 25 h, con un margen de error | 3 |
| Test de la variable de entorno `DEMO_DESFASERELOJ` | Es el nombre que le pasamos a C para `docker-compose.demo.yml` (decisión 0005, punto 4). El test reemplaza las variables de entorno de su contexto por un mapa con esa variable, sin tocar las de la máquina, y comprueba que el reloj se adelanta. Si el nombre estuviera mal, el reloj no se movería y el test fallaría | Confiar en la regla de Spring sin probarla | 3 |
| Test del `Clock` en `ArranqueTest` | `ClockConfigTest` registra `DemoProperties` a mano. Este test comprueba que en la aplicación real lo registra `@ConfigurationPropertiesScan` y que el valor llega de `reservas.yml` | No probarlo en la aplicación completa | 3 |
| Conversor de roles copiado del de ms-equipamiento | El conversor de A todavía no existe (decisión 0005, punto 2). Copio el de B en lugar de escribir otro: si los dos servicios tienen el mismo, se reemplazan igual cuando llegue el de A, y los dos tests (`RolesRealmConverterTest`) prueban lo mismo | Escribir uno distinto | 4 |
| El ping no lleva `@PreAuthorize` | A.5 dice "autenticado, cualquier rol", y eso ya lo exige `SeguridadConfig` (`anyRequest().authenticated()`). Una anotación más diría lo mismo dos veces. Igual que el ping de ms-equipamiento | `@PreAuthorize("isAuthenticated()")` | 4 |
| Test de un token mal formado (`Bearer basura`) → 401 | El plan pide probar "con y sin token". Este caso agrega lo que pasa con un token que no es un JWT: Spring falla al leerlo, antes de pedir las claves a Keycloak, así que el test no usa la red | Probar solo con y sin token | 4 |
| **`ConversorConectadoTest`**: prueba que `SeguridadConfig` usa de verdad el conversor de roles | Los demás tests arman el usuario con `jwt().authorities(...)`, que entrega los roles ya convertidos y **pasa por encima del conversor**. Si `SeguridadConfig` no lo usara, todos esos tests seguirían pasando y nadie lo notaría hasta probar con un token real de Keycloak, y menos al reemplazarlo por el de A. Este test manda un token como los de Keycloak (roles en `realm_access.roles`) por el camino real: el decodificador de tokens (simulado con Mockito para no depender de Keycloak) → el conversor → `@PreAuthorize("hasRole('SOCIO')")` en un controller que existe solo en el test. Con SOCIO da 200; con solo VISITANTE, o sin `realm_access`, 403 con `codigo` `PROHIBIDO`. El controller es una clase anidada del test: Spring Boot no escanea esas clases, así que no aparece en la aplicación real ni en Swagger (lo comprueba `ArranqueTest`). Verifiqué que el test detecta el problema: saqué el conversor de `SeguridadConfig`, el caso de SOCIO dio 403 en lugar de 200 y falló; después volví a dejarlo como estaba | No probarlo hasta la tarea 3, cuando exista el primer endpoint con `hasRole`; o probarlo solo con un token real por el Gateway (etapa 2), que necesita el realm de A y el Gateway de C | 4 |
| `SwaggerConfig` sin el personalizador de roles de ms-equipamiento | ms-equipamiento agrega a cada endpoint de Swagger los roles de su `@PreAuthorize`. Acá todavía no hay endpoints con roles; solo dejo el título y el esquema bearer JWT, que hace falta para probar con token desde la interfaz. Se puede sumar cuando haya endpoints de negocio | Copiar el personalizador ahora | 4 |
| Una sola `SeguridadConfig` y un solo `SwaggerConfig` para todo ms-observaciones | Con dos `SecurityFilterChain` o dos beans `OpenAPI`, Spring tiene que elegir y el resultado depende del orden: es fácil que una regla de otra integrante tape la mía o al revés. Afecta a las demás: decisión 0005, punto 10 | Que cada integrante tenga la suya | 4 |
| `ArranqueTest` comprueba que Swagger muestra el ping y no `/prueba/solo-socio`, y que `/swagger-ui/index.html` es público | El checklist del MR pide que Swagger muestre los endpoints nuevos, y el comentario de `ConversorConectadoTest` afirma que su controller no llega a la aplicación real: las dos cosas quedan probadas. Se pide `/swagger-ui/index.html` porque `/swagger-ui.html` solo redirige ahí | Revisar Swagger a mano | 4 |
| `Reserva` provisoria **vacía** en el paso 5a | Las firmas de A.6 (`ReservaConsultas`, `ReservaComandos` y, en el 5b, `ReasignacionService`) necesitan que el tipo `Reserva` exista para compilar, pero todavía no necesitan nada de adentro. Lo del aviso se le agrega en el paso 6, junto con `AvisoService`, y los campos y el State en la tarea 2. Así cada paso agrega solo lo que usa | Crearla en el paso 6 con el aviso, lo que obliga a hacer el aviso antes que los contratos | 5a |
| `EstadoReserva` y `MotivoCancelacion` se crean ya, aunque se usan desde la tarea 2 | Están en la tabla de tipos compartidos de A.6 (dueña D), con los valores exactos de A.2. Tenerlos desde la Fase 1 evita que alguien declare los suyos (B los usa en el cierre y la reasignación). No son el patrón State: la interfaz `EstadoReservaState` y sus clases siguen siendo de la tarea 2 | Crearlos en la tarea 2 | 5a |
| Los fakes son `@Component` en `src/main` (no en `src/test`) | El plan 2.5 los pone con `@Profile("fake")` para que el servicio levantado con ese perfil los use, no solo los tests. Por eso tienen que estar en el código del servicio y ser beans que Spring encuentre solo | Clases de test, que no existirían con la aplicación corriendo | 5a |
| `FakeEvaluadorFactibilidad` devuelve lo mismo en los tres métodos | Un fake con datos fijos alcanza para programar contra el contrato (plan 2.5). Las variantes (`NO_FACTIBLE`, `CONDICIONAL`, advertencias) se prueban con Mockito en el test de quien lo usa; armar un evaluador falso configurable sería adelantar lógica de C | Un fake que responda distinto según el objeto o la franja | 5a |
| `PerfilFakeTest` usa un `Clock` fijo con `@Primary` | Para comprobar que `evaluadoEn` sale del `Clock` sin depender de la hora (reglas del equipo, regla 8). El reloj fijo existe solo en ese test: `@Primary` hace que Spring lo prefiera al de `ClockConfig` | Comparar con la hora actual con un margen | 5a |
| `ArranqueTest` comprueba que **sin** el perfil `fake` no hay ningún fake | `PerfilFakeTest` prueba que con el perfil hay uno por interfaz; este prueba el otro lado. Juntos muestran que el perfil es lo único que los activa, y que con el servicio normal no puede aparecer un fake al lado de la implementación real (reglas del equipo, regla 7) | Probar solo el perfil `fake` | 5a |
| Los tipos de C se crean tal cual A.2 y A.6, y al fusionarse son de C | Los creo yo porque el plan 2.5 lo pide en la Fase 1, pero no les agrego nada: son contrato. C los conserva con los mismos nombres, campos y valores, les agrega lo que le falte, y cualquier cambio va por MR con las consumidoras como revisoras (plan 6.4). Lo que sí hace C es poner `@Profile("!fake")` en su evaluador real y borrar el fake. Afecta a C: decisión 0005, "Consecuencias" | Dejar que C los reescriba a su manera | 5a |
| Los tipos de A y B se crean tal cual A.2, A.3 y A.6, y al fusionarse son de cada una | El mismo criterio que con C: son contrato, no les agrego nada. A y B los conservan con los mismos nombres, campos y valores; cualquier cambio va por MR con las consumidoras como revisoras (plan 6.4). Lo que sí hace cada una es poner `@Profile("!fake")` en sus implementaciones reales y borrar sus fakes. `Equipo` (B) usa `TipoHabilitacion` (A), como dice la tabla de A.6. Afecta a A y B: decisión 0005, "Consecuencias" | Que cada una los reescriba a su manera | 5b |
| `Inscripcion` provisoria **vacía** en el paso 5b | Igual que `Reserva`: existe para que compile `AvisoService.avisarVisitante` (A.6), y lo del aviso se agrega en el paso 6. A le pone sus campos y `@Entity` en su tarea de noches | Crearla en el paso 6 | 5b |
| `FakeSociosClient`: los seis socios de 2.8, con los cupos de A.7 de ms-socios | Para que D pueda programar el proceso A (R1, R2, R3) con los mismos socios que va a usar la colección E2E. Los cupos (1, 2, 4) son los valores de `socios.cupo.*` de A.7: el fake hace lo que haría ms-socios. La suspensión de `socio.suspendido` es "desde ahora hasta 30 días después" (2.8), calculada con el `Clock` para que los tests la fijen | Un fake que devuelva siempre un socio habilitado, que no permite probar R1 ni R3 | 5b |
| Regla de `habilitado` en `FakeSociosClient` | A.3 dice que sin habilitación pedida, `habilitado` es `true`; A.2 dice que AVANZADA incluye a BASICA. El fake aplica esas dos frases y nada más: el pleno pidiendo AVANZADA no está habilitado, el investigador sí, y cualquiera con BASICA | — | 5b |
| Un `sub` desconocido (o el de instructor, comisión o visitante) da `RecursoNoEncontradoException` con `SOCIO_NO_ENCONTRADO` | Es lo que contesta el endpoint de A.3 (404). Queda abierta para A la pregunta del punto 6 de la decisión 0005: quién traduce ese 404 a 422 `R1_SOCIO_NO_HABILITADO`, si el cliente o quien lo llama. Si A decide que lo hace el cliente, el fake se ajusta | Traducirlo ya a 422 en el fake, que sería decidir por A | 5b |
| `FakeEquipamientoClient`: los cinco equipos de 2.8, todos OPERATIVOS y con `horasUso` 0 | 2.8 da nombre, tipo, aptitud, habilitación, viento y horas de mantenimiento, pero no las horas de uso; 0 es el valor neutro. `buscarOperativos` aplica el filtro de A.3 (los AMBAS aparecen cuando se pide PLANETARIA o CIELO_PROFUNDO, ordenados por `id`) para que la reasignación de B y el proceso A de D vean los mismos candidatos que con el servicio real (el ejemplo de C.4 da 1 y 4 si se rompe el 3) | Una lista fija sin filtro | 5b |
| En `buscarOperativos`, un parámetro `null` no filtra | En el endpoint de A.3 los parámetros son opcionales; el fake se comporta igual. Cómo lo maneja el cliente real lo decide B | Lanzar un error con `null` | 5b |
| Las acciones (`registrarInasistencia`, `registrarHoras`, `reportarDanio`, `quitarEquipo`, `evaluarNochesProximas`, `finalizarNochesTerminadas`, `procesarEquipoNoOperativo`, `reintentar`, `cerrarAutomaticamente`) solo escriben en el log, con el prefijo `[fake]` | Un fake no tiene a quién avisar. Dejar la línea en el log permite ver, con el servicio levantado en `fake`, que la llamada ocurrió y con qué datos. El prefijo distingue esas líneas de las reales | No hacer nada | 5b |
| `FakeSociosClientTest` y `FakeEquipamientoClientTest` | Son los únicos fakes con datos y reglas. Si un dato estuviera mal (un cupo, una aptitud), D y B programarían contra un comportamiento equivocado sin saberlo. Son tests unitarios, sin Spring | Probarlos solo dentro de los tests de quien los use | 5b |
| La implementación se llama `AvisoServiceImpl` | A.6 fija el nombre de la interfaz (`AvisoService`) pero no el de la implementación. Como hay una sola y no tiene fake, `Impl` dice justamente eso: es "la" implementación de `AvisoService` | Un nombre descriptivo, como `AvisoEnEntidadService` | 6 |
| `Aviso` con `@Embeddable` aunque todavía no haya entidades | Fija desde ahora cómo se va a guardar el aviso (dos columnas, `mensaje` y `fecha`, en la tabla de la reserva y en la de la inscripción), para que D y A lo embeban igual. Mientras ninguna entidad lo use, Hibernate no crea nada en la base | Agregar `@Embeddable` en la tarea 2 | 6 |
| `registrarAviso` rechaza `null` (`Objects.requireNonNull`) | Un `null` borraría el último aviso sin que nadie lo note. Así un error de programación falla enseguida en el lugar donde ocurre | Aceptar `null` | 6 |
| La línea del log todavía no dice a quién se avisó | Por la decisión de que `Reserva` e `Inscripcion` provisorias tengan **solo** lo del aviso, no tienen `id`, `socioId` ni `visitanteSub`. La línea hoy dice qué tipo de destinatario es y el mensaje (`Aviso al socio: …`, `Aviso al visitante: …`). El plan 8.4 pide que sea legible: D le suma el socio y el id de la reserva en la tarea 2, y el visitante y el id de la inscripción cuando A agregue esos campos (los va a tener igual, porque están en `InscripcionDTO`). Queda en la sección 17 y en la decisión 0005. **Resuelto en el MR !61 de A:** la línea de `avisarVisitante` dice el visitante, la inscripción y la noche (`docs/contratos/interfaces-observaciones.md`, línea 155); la de `avisarSocio` dice el socio y la reserva desde la tarea 2 de D (MR !13) | Agregar ya esos campos a las provisorias, adelantando la tarea 2 y la de A | 6 |
| `OutputCaptureExtension` en `AvisoServiceImplTest` | El dominio dice que avisar incluye "registrarlo en el log"; para probarlo, el test captura lo que se escribe en la consola y busca la línea. Es una herramienta de Spring Boot para tests y funciona sin levantar Spring | No probar el log, o simular el logger con Mockito, que obliga a cambiar cómo se crea el logger | 6 |
| `AvisoServiceImpl` sin `@Profile` | No tiene fake, porque no depende de nada externo (solo del `Clock`), así que es el único bean de `AvisoService` con y sin el perfil `fake`. Lo prueban `PerfilFakeTest` y `ArranqueTest`. La regla de reglas del equipo (`@Profile("!fake")` en las reales) existe para que no haya dos beans; acá nunca puede haber dos | `@Profile("!fake")` más un `FakeAvisoService` que haría lo mismo | 6 |

## 5. Estructura de archivos

Todo es nuevo en este MR, salvo `ms-observaciones/.gitkeep`, que se borró. Rutas de código bajo `ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/` (`…/`); los tests, en el mismo paquete bajo `src/test/java/`.

**Proyecto y configuración (D)**

| Archivo | Responsabilidad |
|---|---|
| `ms-observaciones/pom.xml` | Dependencias de las cuatro (plan 2.1), Lombok como procesador, tests en UTC |
| `ms-observaciones/mvnw`, `mvnw.cmd`, `.mvn/wrapper/maven-wrapper.properties` | Maven Wrapper 3.9.16 (copia del de ms-equipamiento) |
| `ms-observaciones/Dockerfile` | Copia el JAR armado por `build-all.sh` (plan 8.3) |
| `…/ObservacionesApplication.java` | Arranque; `@ConfigurationPropertiesScan` |
| `src/main/resources/application.yml` | Puerto, imports de 2.6, persistencia de 2.7, JWT de 2.2, actuator |
| `src/main/resources/reservas.yml` | Parámetros de D (A.7) y documento del perfil `demo` |
| `…/config/ClockConfig.java`, `…/config/DemoProperties.java` | Bean `Clock` en UTC con `demo.desfase-reloj` |
| `…/config/SeguridadConfig.java` | Resource server, rutas públicas, `@EnableMethodSecurity` |
| `…/config/RolesRealmConverter.java` | Conversor **temporal** de `realm_access.roles` a `ROLE_*` |
| `…/config/SwaggerConfig.java` | Título y esquema bearer JWT de Swagger |

**Archivos de otras dueñas creados vacíos (decisión 0005, punto 1)**

| Archivo | Dueña | Responsabilidad |
|---|---|---|
| `src/main/resources/factibilidad.yml` | C | Sus parámetros de A.7 (vacío, con comentario) |
| `src/main/resources/clientes.yml` | B | Resilience4j de los clientes y registro de `club-servicio` (vacío, con comentario) |
| `src/main/resources/noches.yml` | A | Sus parámetros de A.7 (vacío, con comentario) |
| `src/main/resources/data-catalogo.sql` | C | Catálogo y sitio de 2.8 (comentario y `SELECT 1;`) |

**Paquetes de D**

| Archivo | Responsabilidad |
|---|---|
| `…/reserva/PingController.java`, `…/reserva/dto/PingDTO.java` | `GET /api/reservas/ping` |
| `…/reserva/Reserva.java` | **Provisoria**: solo el último aviso |
| `…/reserva/EstadoReserva.java`, `MotivoCancelacion.java` | Enums de A.2 |
| `…/reserva/ReservaConsultas.java`, `ReservaComandos.java` | Interfaces de A.6 |
| `…/reserva/FakeReservaConsultas.java`, `FakeReservaComandos.java` | Fakes (`@Profile("fake")`) |
| `…/aviso/Aviso.java` | `record` `@Embeddable` (`mensaje`, `fecha`) |
| `…/aviso/AvisoService.java`, `AvisoServiceImpl.java` | Interfaz de A.6 e implementación (sin fake) |

**Paquetes de las demás (contratos de la Fase 1, plan 2.5)**

| Archivo | Dueña | Responsabilidad |
|---|---|---|
| `…/factibilidad/EvaluadorFactibilidad.java`, `ContextoEvaluacion.java`, `ResultadoEvaluacion.java`, `Veredicto.java`, `Advertencia.java`, `ResultadoRegla.java` | C | Interfaz, records y enums de A.6 y A.2 |
| `…/factibilidad/FakeEvaluadorFactibilidad.java` | C | Fake |
| `…/catalogo/CategoriaObservacion.java`, `FuenteObjeto.java` | C | Enums de A.2 |
| `…/cliente/socios/SociosClient.java`, `Elegibilidad.java`, `TipoHabilitacion.java`, `CategoriaSocio.java`, `MotivoInasistencia.java` | A | Interfaz, record y enums |
| `…/cliente/socios/FakeSociosClient.java` | A | Fake con los socios de 2.8 |
| `…/noche/NocheConsultas.java`, `NochePublicaService.java`, `EstadoNoche.java`, `EstadoInscripcion.java` | A | Interfaces y enums |
| `…/noche/Inscripcion.java` | A | **Provisoria**: solo el último aviso |
| `…/noche/FakeNocheConsultas.java`, `FakeNochePublicaService.java` | A | Fakes |
| `…/cliente/equipamiento/EquipamientoClient.java`, `Equipo.java`, `TipoEquipo.java`, `Aptitud.java`, `EstadoEquipo.java` | B | Interfaz, record y enums |
| `…/cliente/equipamiento/FakeEquipamientoClient.java` | B | Fake con los equipos de 2.8 |
| `…/reasignacion/ReasignacionService.java`, `FakeReasignacionService.java` | B | Interfaz y fake |
| `…/cierre/CierreService.java`, `FakeCierreService.java` | B | Interfaz y fake |

**Tests (D)**

| Archivo | Responsabilidad |
|---|---|
| `PostgresDePrueba.java`, `src/test/resources/esquema-observaciones.sql` | PostgreSQL 17 de Testcontainers con el esquema `observaciones` |
| `ArranqueTest.java`, `PerfilDemoTest.java`, `PerfilFakeTest.java` | La aplicación completa, sin perfil, con `demo` y con `fake` |
| `config/ClockConfigTest.java`, `config/RolesRealmConverterTest.java`, `config/ConversorConectadoTest.java` | Reloj, conversor y que el conversor esté conectado |
| `reserva/PingControllerTest.java` | Ping con y sin token |
| `cliente/socios/FakeSociosClientTest.java`, `cliente/equipamiento/FakeEquipamientoClientTest.java` | Datos de los fakes |
| `aviso/AvisoServiceImplTest.java` | Avisos en la entidad y en el log |

**Documentación (D)**

| Archivo | Responsabilidad |
|---|---|
| `docs/integrantes/d/01-esqueleto-ms-observaciones.md` | Este documento |
| `docs/decisiones/0005-esqueleto-ms-observaciones.md` | Lo que el plan no define (aceptada, MR !8) |
| `docs/contratos/interfaces-observaciones.md` | Copia de A.6 y adiciones de la 0005 |

## 6. Explicación del código

- **`ObservacionesApplication`.** Arranca el servicio. `@ConfigurationPropertiesScan` registra cualquier clase con `@ConfigurationProperties` del paquete base, así cada integrante agrega las suyas sin tocar esta clase.
- **`application.yml` y los archivos por área.** El `application.yml` importa los cuatro archivos de parámetros (plan 2.6): cada integrante edita el suyo. `reservas.yml` tiene un segundo documento que solo se lee con el perfil `demo`.
- **`ClockConfig` y `DemoProperties`.** `ClockConfig.clock()` devuelve `Clock.offset(Clock.systemUTC(), desfase)`. `DemoProperties` lee el desfase de `demo.desfase-reloj` (o de la variable `DEMO_DESFASERELOJ`), con `PT0S` por defecto. Lo inyectan los fakes que necesitan "ahora" (`FakeEvaluadorFactibilidad`, `FakeSociosClient`) y `AvisoServiceImpl`; en las tareas siguientes, todos los que comparen fechas.
- **`SeguridadConfig`.** Arma la cadena de filtros de Spring Security: sin CSRF ni sesión, `permitAll` para el health y Swagger, token obligatorio para el resto, y resource server JWT con `RolesRealmConverter`. `@EnableMethodSecurity` hace que funcione el `@PreAuthorize` que cada integrante pone en sus endpoints.
- **`RolesRealmConverter`.** Spring, por defecto, arma los permisos con el claim `scope` (`SCOPE_openid`); Keycloak pone los roles en `realm_access.roles`. `convert(Jwt)` los transforma en `ROLE_SOCIO`, `ROLE_INSTRUCTOR`… y usa el `sub` como nombre. Lo llama el filtro de Spring Security por cada pedido con token. Es temporal: lo reemplaza el de A.
- **`SwaggerConfig`.** El bean `OpenAPI` con el título del servicio y el esquema bearer JWT, que hace aparecer "Authorize" en Swagger.
- **`PingController`.** `ping(@AuthenticationPrincipal Jwt jwt)` devuelve `PingDTO("ms-observaciones", sub)`. Sirve para la etapa 2 del plan: con token 200, sin token 401.
- **Interfaces de A.6.** Separan a quien usa algo de quien lo implementa: D puede programar el proceso A contra `SociosClient` sin que exista el cliente real de A. Las de solo lectura (`ReservaConsultas`, `NocheConsultas`) existen para que no haya ciclos entre beans (plan 1).
- **Fakes.** Implementaciones con datos fijos y `@Profile("fake")`: solo existen si se levanta el servicio con ese perfil. Los de socios y equipamiento usan los datos de 2.8; los demás no hacen nada o escriben en el log. Los borra su dueña cuando escribe la real.
- **`Reserva` e `Inscripcion` provisorias.** Hoy tienen solo `registrarAviso(Aviso)` y `getUltimoAviso()`: lo mínimo para que compilen las firmas de A.6 y funcione el aviso.
- **`Aviso`.** Valor inmutable (`mensaje`, `fecha`). `@Embeddable` porque se va a guardar dentro de la tabla de la reserva y de la inscripción.
- **`AvisoServiceImpl`.** `avisarSocio` y `avisarVisitante` crean un `Aviso` con la hora del `Clock`, lo dejan en la entidad con `registrarAviso` y escriben `Aviso al socio: …` o `Aviso al visitante: …` en el log. No guardan en la base: lo hace quien llama, en su transacción. La van a llamar D (proceso A, reevaluación), B (reasignación, cierre) y A (noches).

## 7. Flujo de ejecución

Ping con token (el tramo del Gateway todavía no existe; hoy se prueba directo contra el servicio):

```mermaid
sequenceDiagram
    participant U as Usuaria (Postman o Bruno)
    participant G as Gateway (C)
    participant F as Filtro de Spring Security
    participant K as Keycloak
    participant P as PingController
    U->>G: GET /api/reservas/ping + Authorization: Bearer
    G->>F: reenvía el pedido con el token
    F->>K: claves públicas (jwk-set-uri, solo la primera vez)
    F->>F: valida firma, iss y vencimiento
    F->>F: RolesRealmConverter: realm_access.roles → ROLE_*
    F->>P: pedido autenticado
    P-->>U: 200 { servicio, usuario }
```

- **Sin token o con un token inválido:** el filtro corta antes del controller y responde 401.
- **`/actuator/health`, `/v3/api-docs`, `/swagger-ui/**`:** pasan el filtro sin token (`permitAll`).
- **Endpoint con `@PreAuthorize` y rol insuficiente** (todavía no hay ninguno de negocio; lo prueba `ConversorConectadoTest`): el método lanza `AccessDeniedException` y el manejador de commons responde 403 `PROHIBIDO` con ProblemDetail.
- **Aviso:** quien llama → `AvisoServiceImpl.avisarSocio(reserva, mensaje)` → `reserva.registrarAviso(new Aviso(mensaje, reloj.instant()))` → línea en el log → quien llama guarda la reserva.

## 8. Interacciones

| Con | Qué | Cómo | Si falla |
|---|---|---|---|
| Keycloak | Validar los tokens | Claves por la red interna (`jwk-set-uri: http://keycloak:8080/...`), pedidas recién con el primer token; `iss` comparado con la URL pública (`issuer-uri: http://localhost:8180/realms/club`), plan 2.2 | Sin Keycloak el servicio arranca igual (no lo llama al arrancar); los pedidos con token fallan con 401 |
| PostgreSQL | Esquema `observaciones` con su usuario | `currentSchema=observaciones`, `OBSERVACIONES_DB_USER` y `OBSERVACIONES_DB_PASSWORD` (decisión 0001) | El servicio no arranca y el healthcheck no da `UP` |
| ms-socios, ms-equipamiento | Nada todavía | Las interfaces existen; los clientes reales los escriben A y B | — |
| Horizons, Open-Meteo | Nada todavía | Las escribe C | — |

## 9. Persistencia

No hay entidades todavía: la primera es `Reserva`, en la tarea 2. Está configurado lo de 2.7 (esquema `observaciones`, `ddl-auto: update`, `defer-datasource-initialization`, `sql.init.mode: always`, `data-catalogo.sql`) y `open-in-view: false`. `data-catalogo.sql` hoy solo ejecuta `SELECT 1`, que no cambia nada.

`Aviso` es `@Embeddable`: cuando `Reserva` e `Inscripcion` sean entidades, `ultimoAviso` va a ser dos columnas (`mensaje`, `fecha`) en la tabla de cada una, sin tabla propia.

## 10. Validaciones y reglas

Esta tarea no implementa ninguna regla de R1–R20. Deja cargados en `reservas.yml` los parámetros de A.7 que las van a usar:

| Parámetro | Regla | Tarea que lo lee |
|---|---|---|
| `reservas.anticipacion.*`, `reservas.turno.*` | R13 | Proceso A (D) |
| `reservas.cancelacion-tardia-horas` | R15 | Cancelación (D) |
| `reservas.cierre-automatico-horas` | R15, proceso B | Cierre (B) |
| `reservas.sitio-por-defecto` | A.5 | Proceso A (D), noches (A) |
| `reevaluacion.cron`, `reevaluacion.cancelacion-clima-horas` | Proceso B, R14 | Reevaluación (D) |
| `demo.desfase-reloj` | — | `ClockConfig` (esta tarea) |

Las únicas validaciones de esta tarea son de programación: `registrarAviso` rechaza `null`.

## 11. Manejo de errores

| Caso | HTTP | Cuerpo | Quién |
|---|---|---|---|
| Sin token, token mal formado o inválido | 401 | El de Spring, **sin** ProblemDetail (hasta que A publique `seguridad/`) | Filtro de Spring Security |
| Rol insuficiente en un `@PreAuthorize` | 403 | ProblemDetail `PROHIBIDO` | Manejador de commons |
| Ruta que no existe (con token) | 404 | ProblemDetail `RUTA_NO_ENCONTRADA` | Manejador de commons (decisión 0002; probado en commons, no en este servicio) |
| `FakeSociosClient` con un `sub` desconocido | — | `RecursoNoEncontradoException` `SOCIO_NO_ENCONTRADO` (404 si llega al manejador) | Fake (A decide la real) |
| `FakeEquipamientoClient` con un equipo desconocido | — | `RecursoNoEncontradoException` `EQUIPO_NO_ENCONTRADO` (404 si llega al manejador) | Fake (B decide la real) |

Ejemplo del 403 (lo comprueba `ConversorConectadoTest` con un token de solo VISITANTE):

```json
{
  "type": "https://club-astronomico.local/errores/prohibido",
  "title": "Acceso prohibido",
  "status": 403,
  "detail": "...",
  "instance": "/prueba/solo-socio",
  "codigo": "PROHIBIDO"
}
```

## 12. Seguridad

- **Rutas públicas:** `/actuator/health`, `/actuator/health/**`, `/v3/api-docs/**`, `/swagger-ui/**` y `/swagger-ui.html` (plan 2.2). Todo lo demás exige un JWT válido, también si el pedido no pasó por el Gateway (dominio §9, zona de confianza).
- **Roles:** los de `realm_access.roles`, convertidos a `ROLE_*` por el conversor temporal. Cada endpoint de negocio va a llevar su `@PreAuthorize` con los roles de A.5.
- **Ping:** cualquier usuario autenticado, también uno con solo VISITANTE.
- **Propiedad (R15), endpoints internos y `SERVICIO`:** no hay todavía; llegan con la tarea 4 (D) y con el endpoint de eventos (B).
- **Una sola configuración:** ms-observaciones tiene una `SeguridadConfig`; las demás autorizan con `@PreAuthorize` (decisión 0005, punto 10).

## 13. Pruebas

58 tests, todos en verde. Se corren con `cd ms-observaciones && ./mvnw test` (en PowerShell, `.\mvnw.cmd test`). Docker tiene que estar corriendo: los tests de la aplicación completa levantan un PostgreSQL 17 con Testcontainers.

| Clase | Casos | Qué prueba |
|---|---|---|
| `ArranqueTest` | 9 | La aplicación completa contra PostgreSQL: parámetros importados, cron horario, `Clock` UTC sin desfase, health público y `UP`, Swagger público con solo los endpoints reales, ping sin token 401, ningún fake sin el perfil, `AvisoService` presente |
| `PerfilDemoTest` | 2 | Con `demo`, cron cada minuto; los demás parámetros no cambian |
| `PerfilFakeTest` | 11 | Con `fake`, un solo bean por interfaz y es el falso (nueve interfaces); `AvisoService` es el real; el evaluador falso devuelve `FACTIBLE` con la hora del reloj |
| `ClockConfigTest` | 5 | Sin desfase, `PT0S`, `PT25H`, zona UTC, variable `DEMO_DESFASERELOJ` |
| `RolesRealmConverterTest` | 4 | Roles a `ROLE_*`, nombre = `sub`, sin `realm_access`, sin `roles` |
| `ConversorConectadoTest` | 3 | Token con `realm_access.roles` por el camino real: SOCIO 200, solo VISITANTE 403 `PROHIBIDO`, sin roles 403 |
| `PingControllerTest` | 4 | SOCIO 200 con su `sub`, solo VISITANTE 200, sin token 401, token mal formado 401 |
| `FakeSociosClientTest` | 9 | Los seis socios de 2.8, la regla de `habilitado` y los `sub` que no son socios |
| `FakeEquipamientoClientTest` | 5 | El Dobson A, un equipo inexistente y el filtro de aptitud con AMBAS |
| `AvisoServiceImplTest` | 6 | Aviso en la reserva y en la inscripción con la hora del reloj, reemplazo del anterior, línea en el log, `null` rechazado |

**Verificación manual hecha:** se sacó el conversor de `SeguridadConfig` y `ConversorConectadoTest` falló (SOCIO recibió 403); después se volvió a dejar como estaba.

**No probado:**
- **Con `docker compose`.** No se levantó el contenedor de ms-observaciones: no hay `.env` en la máquina de la autora, y el Gateway y ms-socios todavía no tienen Dockerfile. La imagen se arma (el JAR empaqueta y trae commons adentro), pero no se comprobó que el contenedor quede healthy.
- **Por el Gateway, con un token real de Keycloak.** Faltan el Gateway (C) y el realm (A): queda para la etapa 2 del plan 8.2.
- **El 401 con ProblemDetail.** Depende de `club-commons/seguridad/` (A).

## 14. Configuración

- **Dependencias:** las de la sección 4.1. Versiones fijas: Spring Boot 3.5.16, club-commons 1.0.1, Resilience4j 2.3.0, springdoc 2.8.17.
- **Puerto:** 8083, sin publicar al host (plan 2.3). Para ver Swagger en desarrollo: `docker-compose.override.yml` local con `8083:8083`, en `http://localhost:8083/swagger-ui.html`.
- **Perfiles:** `fake` (activa los fakes de la Fase 1) y `demo` (cron cada minuto; reloj desplazado con la variable de abajo).
- **Variables de entorno:**

| Variable | Para qué | Hoy |
|---|---|---|
| `OBSERVACIONES_DB_USER`, `OBSERVACIONES_DB_PASSWORD` | Usuario del esquema `observaciones` (decisión 0001) | En uso |
| `CLUB_SERVICIO_CLIENT_SECRET` | Token de servicio (B) | El compose la pasa; se usa cuando B registre el cliente en `clientes.yml` |
| `HORIZONS_URL`, `OPENMETEO_URL` | APIs externas (C) | El compose las pasa; se usan cuando C escriba sus clientes |
| `DEMO_DESFASERELOJ` | Desfase del reloj en el perfil `demo` (ejemplo `PT25H`) | Opcional; sin ella vale `PT0S` |

- **Comandos:**

```bash
./scripts/build-all.sh                 # instala commons y empaqueta los servicios
cd ms-observaciones && ./mvnw test     # 58 tests (necesita Docker)
docker compose up --build -d           # cuando estén el .env y los demás servicios (no probado)
```

## 15. Integración con el resto

**Qué ofrece:**

| Pieza | La usan |
|---|---|
| Proyecto, `pom.xml` con las dependencias de las cuatro, `application.yml` con los imports | A, B, C |
| `factibilidad.yml`, `clientes.yml`, `noches.yml`, `data-catalogo.sql` vacíos | C, B, A, C |
| Bean `Clock` (con desfase en `demo`) | Las cuatro |
| `SeguridadConfig` (única) y `SwaggerConfig` (único) | Las cuatro: solo agregan `@PreAuthorize`, `@Tag` y `@Operation` |
| Interfaces y tipos de A.6 con sus fakes, en el paquete de cada dueña | Las cuatro (`docs/contratos/interfaces-observaciones.md`) |
| `AvisoService` y `Aviso` | A, B, D |
| `ReservaConsultas` y `ReservaComandos` (hoy fakes) | A, B |

**Qué usa:** club-commons 1.0.1 (errores, manejador global, `FranjaHoraria`).

**Qué no le corresponde:** el conversor y el 401 y 403 de commons (A), el realm (A), el Gateway (C), el compose y `build-all.sh` (B), `docker-compose.demo.yml` (C), las implementaciones reales de las interfaces ajenas y el contenido de los archivos de parámetros de las demás.

## 16. Relación con el enunciado

- **Microservicio Spring Boot con responsabilidad propia:** ms-observaciones, con su esquema de PostgreSQL (dominio §3 y §4).
- **Seguridad con Keycloak, JWT y Spring Security:** resource server que vuelve a validar el token detrás del Gateway, y autorización por rol con `@PreAuthorize` (dominio §9).
- **JAR común en el `.m2`:** declara club-commons 1.0.1 y usa su manejador de errores (dominio §10).
- **OpenAPI/Swagger:** springdoc con el esquema JWT; muestra solo los endpoints que existen.
- **Docker:** `Dockerfile` del plan 8.3 para el compose integral.
- **Patrones:** deja preparadas las interfaces sobre las que C arma Strategy y D arma State (dominio §11).

## 17. Limitaciones y pendientes

Los puntos marcados **Resuelto** se dejan con su texto original, para que se vea qué faltaba cuando se escribió este documento (actualizado en el documento 13).

- **Recorrido por el Gateway con un token real de Keycloak, sin probar.** El plan 3 pide probar el endpoint protegido por el Gateway, con y sin token. Necesita el Gateway (C) y el realm (A), que todavía no existen. Mientras tanto lo cubren `PingControllerTest` (con `jwt()`) y `ConversorConectadoTest` (con un token como los de Keycloak y el decodificador simulado). Queda para la etapa 2 del plan 8.2.
  - **Resuelto:** `docs/pruebas/proceso-a/00-preparacion/01-ping.yml` llama a `/api/reservas/ping` por el Gateway con un token PKCE real, y `04-sin-token.yml` controla el 401 sin token. Corridas en verde el 04/11/2026 (documento 07 de A, sección 13) y el 08/11/2026 (documento 09, sección 13).
- **401 y 403 del filtro sin ProblemDetail.** Cuando Spring Security corta el pedido antes del controller (sin token, token inválido), la respuesta tiene el estado correcto pero el cuerpo por defecto de Spring. Llegan con el `AuthenticationEntryPoint` y el `AccessDeniedHandler` de A en `club-commons/seguridad/`. El 403 de `@PreAuthorize` sí sale con ProblemDetail (`codigo` `PROHIBIDO`), por el manejador de commons.
  - **Resuelto en el MR !50 (documento 08):** `SeguridadConfig` registra `RespuestasSeguridad` de commons. Lo prueban `PingControllerTest.sinTokenResponde401ConProblemDetail` y `conUnTokenMalFormadoResponde401ConProblemDetail`.
- **Conversor de roles temporal.** `config/RolesRealmConverter` se borra cuando A publique el suyo (decisión 0005, punto 2). `ConversorConectadoTest` tiene que seguir pasando después del reemplazo.
  - **Resuelto en el MR !50 (documento 08):** `config/RolesRealmConverter` ya no existe, `SeguridadConfig` usa el de `club-commons/seguridad/`, y `ConversorConectadoTest` sigue en `config/`.
- **La línea del log de los avisos no dice a quién se avisó.** `Reserva` e `Inscripcion` provisorias tienen solo lo del aviso, sin `id`, `socioId` ni `visitanteSub`. Hoy el log dice `Aviso al socio: <mensaje>` o `Aviso al visitante: <mensaje>`. D le suma el socio y el id de la reserva en la tarea 2, y el visitante y el id de la inscripción cuando A agregue esos campos (plan 8.4: avisos legibles en el log). Los dos lugares están marcados con `PENDIENTE` en `AvisoServiceImpl`.
  - **Resuelto:** el socio y la reserva en la tarea 2 de D (MR !13, documento 02); el visitante, la inscripción y la noche en el MR !61 de A (`docs/contratos/interfaces-observaciones.md`, línea 155). Lo prueba `AvisoServiceImplTest`, y hay una línea real del demo en el documento 13 de A, sección 13.
- **No probado con `docker compose`.** No hay `.env` en la máquina de la autora, y el compose completo tampoco levanta todavía porque el Gateway y ms-socios no tienen Dockerfile. El JAR se empaqueta con commons adentro, pero no se comprobó que el contenedor de ms-observaciones quede healthy. Se prueba con `cp .env.example .env`, `./scripts/build-all.sh` y `docker compose up -d --build postgres keycloak ms-observaciones`, o en la etapa 2 con todo el sistema.
  - **Resuelto:** las colecciones de los procesos A, B, C y D se corrieron con el compose y el perfil `demo`, que piden esperar los siete contenedores `(healthy)` antes de empezar. Las corridas están en la sección 13 de los documentos 09 y 10 de D, 08 de B y 13 de A.
- **Pregunta abierta para A** (decisión 0005, punto 6): quién traduce el 404 de ms-socios a 422 `R1_SOCIO_NO_HABILITADO`, si `SociosClient` o quien lo llama. `FakeSociosClient` no lo traduce; se ajusta según lo que decida A.
  - **Resuelto en la decisión 0013, punto 5:** lo traduce `ReservaService`, solo alrededor de `consultarElegibilidad`. Lo prueba `ReservaServiceCrearTest.siMsSociosNoLoConoceEsR1YNo404`.
- **El servicio con fakes en el compose.** Hoy nadie inyecta las interfaces de la Fase 1, así que el servicio arranca sin el perfil `fake`. Cuando D escriba `ReservaService` (tarea 3) y lo inyecte, el servicio va a necesitar el perfil `fake` hasta que estén los clientes reales (Hito 1), o no va a arrancar. Activarlo en el compose (`SPRING_PROFILES_ACTIVE`) es un cambio en el archivo de B: se le avisa y se acuerda antes de esa tarea.
  - **Resuelto: no hizo falta.** Todas las interfaces tienen su implementación real con `@Profile("!fake")`. `docker-compose.yml` no activa ningún perfil y `docker-compose.demo.yml` activa solo `demo`. Lo prueban `ArranqueTest.sinPerfilFakeNoHayNingunFake` y `sinPerfilFakeUnaPasadaNoLanzaNada`.
- **Archivos de las demás vacíos.** `factibilidad.yml`, `clientes.yml` y `noches.yml` solo tienen un comentario, y `data-catalogo.sql` un `SELECT 1;` que C tiene que borrar cuando agregue sus datos (decisión 0005, punto 1).
  - **Resuelto:** los tres archivos tienen los parámetros de A.7 de su dueña, y `data-catalogo.sql` tiene el sitio y los objetos de C (MR !11), sin el `SELECT 1;`.
- **Fakes con datos fijos.** El evaluador falso siempre dice `FACTIBLE`: los casos `NO_FACTIBLE`, `CONDICIONAL` y con advertencias se prueban con Mockito en los tests de quien lo use. Los fakes se borran cuando cada dueña integre su implementación real.
  - **Cambió:** los fakes no se borraron. Se mantienen con `@Profile("fake")` para probar ms-observaciones sin los demás servicios (decisiones 0021 y 0019, punto 2, y `0028-noches-r19-r20.md`, punto 13). Lo de `FACTIBLE` sigue igual.
- **commons 1.1.0.** Cuando A publique `seguridad/`, commons sube a 1.1.0 (decisión 0004): hay que cambiar `club-commons.version` en el `pom.xml`, usar su conversor en `SeguridadConfig` y borrar `RolesRealmConverter` y su test. `ConversorConectadoTest` tiene que seguir pasando.
  - **Resuelto en el MR !50 (documento 08):** el `pom.xml` pide club-commons 1.1.1, y el resto, como en el punto del conversor.
- **Versión fija en el título de Swagger.** `SwaggerConfig` dice "1.0.0" escrito a mano; si cambia la versión del `pom.xml`, hay que cambiarlo también.
