# 0005 · Esqueleto de ms-observaciones: lo que el plan no define

Propone: D · Fecha: 25/10/2026 · Estado: aceptada (MR !8)

Punto 6 y Consecuencias modificados por la 0006 (punto 7), la 0008 (punto 2), la 0019 y la 0021.

Punto 2 resuelto con la tarea D.1 (rama `fix/d-obs-seguridad-commons`; documento `docs/integrantes/d/08-obs-seguridad-commons.md`): ms-observaciones usa el conversor y las respuestas 401 y 403 de commons (0011, punto 5), y `config/RolesRealmConverter` ya no existe.

## Contexto

El plan v2 define la estructura de ms-observaciones (2.6), su persistencia (2.7), la seguridad (2.2), las interfaces de la Fase 1 con sus fakes (2.5 y A.6), los parámetros (A.7) y el perfil `demo` (8.5). Para armar el esqueleto quedan sin definir algunos detalles:

- qué pasa con el `spring.config.import` mientras `factibilidad.yml`, `clientes.yml` y `noches.yml` no existen, y con `data-catalogo.sql`;
- cómo autorizar por rol mientras `club-commons/seguridad/` (A) no existe;
- el cuerpo de `GET /api/reservas/ping`;
- el nombre de la variable de entorno del reloj desplazado;
- cómo cumplir la firma de `AvisoService` (A.6) si `Reserva` recién se hace en la tarea 2 de D e `Inscripcion` es de A, y qué significa "guardar el aviso";
- qué devuelven los fakes;
- en qué paquete de C va cada tipo compartido;
- cómo se registran los `@ConfigurationProperties` de cada integrante;
- dónde va el registro del cliente `club-servicio`;
- si cada integrante puede tener su propia configuración de seguridad o de Swagger.

## Decisión

1. **Archivos de otras dueñas que importa el `application.yml`.** El `application.yml` queda literal como en el plan 2.6 (`classpath:reservas.yml,classpath:factibilidad.yml,classpath:clientes.yml,classpath:noches.yml`, sin `optional:`) y 2.7 (`data-locations: classpath:data-catalogo.sql`). D crea `factibilidad.yml` (C), `clientes.yml` (B), `noches.yml` (A) y `data-catalogo.sql` (C) **solo con un comentario** que dice quién es la dueña y que D lo creó en el esqueleto para que ella lo complete. Cada dueña escribe ahí sus parámetros de A.7 (o sus datos) sin tocar el `application.yml`. Si un archivo se borra o se renombra, el servicio no arranca.

   **`data-catalogo.sql` lleva además `SELECT 1;`.** Spring rechaza un script SQL sin ninguna sentencia (`'script' must not be null or empty`: los comentarios no cuentan), y el servicio no arrancaba. `SELECT 1` no cambia nada en la base. **C lo borra** cuando agrega sus `INSERT`. Los `.yml` con solo comentarios no tienen ese problema.

2. **Conversor de roles temporal.** Mientras `club-commons/seguridad/` no exista, ms-observaciones usa `config/RolesRealmConverter`, propio, igual al de ms-equipamiento (decisión 0003, punto 6): lee `realm_access.roles` y los convierte en `ROLE_*`. Se borra cuando A publique el suyo, cambiando una línea de `SeguridadConfig`. Hasta entonces, el 401 y el 403 que corta el filtro salen sin ProblemDetail, y los roles se escriben como texto en `@PreAuthorize` (`hasRole('SOCIO')`).

3. **Respuesta del ping.** `GET /api/reservas/ping` responde `{ "servicio": "ms-observaciones", "usuario": "<sub del token>" }`, el mismo formato que `GET /api/equipos/ping` (decisión 0003, punto 5).

4. **Variable de entorno del reloj desplazado: `DEMO_DESFASERELOJ`.** El plan 8.5 pide que `demo.desfase-reloj` se pueda cambiar por variable de entorno, sin darle nombre. Se usa el que Spring deriva solo de la clave (relaxed binding: los puntos pasan a `_`, se sacan los guiones y va en mayúsculas), así no se inventa ningún nombre: **`DEMO_DESFASERELOJ`**, con una duración ISO-8601. Ejemplo para `docker-compose.demo.yml` (C):

   ```yaml
   ms-observaciones:
     environment:
       DEMO_DESFASERELOJ: PT25H
   ```

   Sin la variable vale `PT0S` (A.7) y el reloj es el del sistema. El nombre queda también como comentario en `reservas.yml`, y lo prueba `ClockConfigTest.laVariableDeEntornoDemoDesfaseRelojAdelantaElReloj`: si alguien lo cambia, ese test falla.

5. **Avisos: `Aviso`, entidades provisorias y quién guarda.**
   - **`Aviso`** es un `record` `@Embeddable` (`String mensaje`, `Instant fecha`) en el paquete `aviso` (D). `Reserva` e `Inscripcion` guardan el último en un campo `ultimoAviso`, que es el `ultimoAviso: { mensaje, fecha }` de `ReservaDTO` e `InscripcionDTO` (A.5).
   - **Métodos que tienen que tener las dos entidades:** `void registrarAviso(Aviso aviso)` (reemplaza el último aviso) y `Aviso getUltimoAviso()`.
   - **`Reserva` provisoria (D):** hasta la tarea 2 es una clase sin `@Entity` en `reserva/` que tiene **solo** esos dos métodos y su campo. La tarea 2 le agrega los demás campos, `@Entity` y el patrón State, sin cambiar lo del aviso.
   - **`Inscripcion` provisoria (A):** la crea D en `noche/` con solo esos dos métodos y su campo, para que compile la firma de `AvisoService.avisarVisitante` (A.6). A la convierte en entidad en su tarea de noches y **conserva esos dos métodos**. **A tiene que aceptarlo.**
   - **`AvisoService` no guarda.** `avisarSocio` y `avisarVisitante` llaman a `registrarAviso` con la fecha del `Clock` y escriben una línea en el log (INFO, legible: plan 8.4). Mientras las dos entidades sean provisorias, la línea dice el tipo de destinatario y el mensaje (`Aviso al socio: …`, `Aviso al visitante: …`), sin identificadores; D los suma cuando existan (ver "Consecuencias"). **Quien llama guarda la entidad** en su transacción, con su propio repositorio o con `ReservaComandos`.
   - **Contradicción con el plan.** El grafo del plan 1 dice "aviso: AvisoService (solo repositorio)" y 2.5 dice que "guarda el aviso". Si `AvisoService` guardara la inscripción, necesitaría el repositorio de inscripciones de A, que no es una flecha del grafo (`AV` no apunta a ningún componente de A, y la regla del plan 1 dice que solo se inyectan los beans ajenos que figuran como flecha). Esta decisión lee "guardar el aviso" como lo dice el dominio, §4: "guardar el aviso **en la reserva o en la inscripción**", es decir, dejarlo en la entidad. Y lee "solo repositorio" como lo que el grafo quiere evitar: que `AvisoService` dependa de otro servicio y arme un ciclo. Así depende de menos todavía: solo del `Clock`. Además:
     - siempre que se avisa, la reserva o la inscripción ya cambió (estado, advertencias o lista de espera; C.5 dice que se avisa solo si cambió el conjunto de advertencias), y quien llama la guarda igual;
     - si la operación falla, el aviso tampoco queda guardado, porque está en la misma transacción (C.1: "la reserva queda exactamente como estaba").

6. **Datos de los fakes.**
   - `FakeSociosClient`: la elegibilidad de los seis socios de la sección 2.8 del plan (categoría, cuota, estado, suspensión y habilitación; el cupo según A.7: 1, 2 o 4). `registrarInasistencia` solo escribe en el log. Un `sub` que no está en 2.8 lanza `RecursoNoEncontradoException` con `SOCIO_NO_ENCONTRADO`, como el 404 del endpoint de A.3. **Pregunta para A:** A.4 dice que un 404 de ms-socios para un SOCIO termina en 422 `R1_SOCIO_NO_HABILITADO`, pero no dice si lo traduce el cliente o quien lo llama. El fake no lo traduce; si A decide que lo hace el cliente, se ajusta el fake.
   - `FakeEquipamientoClient`: los cinco equipos de 2.8 (con `horasUso` 0, que 2.8 no da), con el filtro de `buscarOperativos` de A.3 (OPERATIVO, mismo tipo, y la aptitud pedida o `AMBAS`). Un equipo desconocido lanza `RecursoNoEncontradoException` con `EQUIPO_NO_ENCONTRADO`. `registrarHoras` y `reportarDanio` solo escriben en el log.
   - `FakeEvaluadorFactibilidad`: siempre `FACTIBLE`, sin advertencias, con cielo y clima verificados y `evaluadoEn` del `Clock`.
   - `FakeReservaConsultas`, `FakeNocheConsultas`: `false` y listas vacías. `FakeReservaComandos.guardar` devuelve la misma reserva. `FakeNochePublicaService`, `FakeReasignacionService`, `FakeCierreService`: solo escriben en el log.
   - Todos llevan `@Profile("fake")` (plan 2.5). `AvisoService` no tiene fake: su implementación real no depende de nada externo.

7. **Paquetes de los tipos de C.** A.6 los ubica en "`factibilidad` y `catalogo`" sin separar: `Veredicto`, `Advertencia`, `ResultadoRegla`, `ResultadoEvaluacion` y `ContextoEvaluacion` van en `factibilidad`; `CategoriaObservacion` y `FuenteObjeto`, que son datos del objeto celeste, en `catalogo`.

8. **Los `@ConfigurationProperties` se registran solos.** La clase principal (`ObservacionesApplication`, D) lleva `@ConfigurationPropertiesScan`: cualquier clase o `record` con `@ConfigurationProperties` dentro de `ar.edu.utn.frc.club.observaciones` (o un subpaquete) se registra sin agregarla en ningún lado. Cada integrante escribe la suya en su paquete y no hace falta tocar la clase principal ni usar `@EnableConfigurationProperties`.

9. **El registro del cliente `club-servicio` no está en el `application.yml`.** El token de servicio de ms-observaciones es de B (plan 2.1 y 3). El registro (`spring.security.oauth2.client.registration.club-servicio` y su `token-uri` interno, como en ms-equipamiento) va en `clientes.yml`, que es de B. Mientras no esté, la dependencia `spring-boot-starter-oauth2-client` no crea ningún bean y el servicio arranca igual. El compose ya le pasa `CLUB_SERVICIO_CLIENT_SECRET` a ms-observaciones.

10. **Una sola configuración de seguridad y una sola de Swagger.** ms-observaciones tiene una `config/SeguridadConfig` y un `config/SwaggerConfig`, los dos de D. Con dos `SecurityFilterChain` o dos beans `OpenAPI`, el resultado depende del orden en que Spring los tome, y una configuración puede tapar a la otra sin aviso. Por eso:
    - cada integrante autoriza con `@PreAuthorize` en cada endpoint (plan 2.2 y dominio §9), sin agregar reglas por URL ni otra `SecurityFilterChain`. Por ejemplo, B pone `@PreAuthorize("hasRole('SERVICIO')")` en `POST /internal/eventos/equipos-no-operativos`;
    - cada integrante documenta sus endpoints con `@Tag` y `@Operation` en sus controllers, sin crear otro bean `OpenAPI`;
    - si alguna necesita una ruta pública nueva, o un cambio en la seguridad del servicio, lo pide en el MR de D.

## Alternativas

- **Prefijo `optional:` en el import y en `data-locations`** (punto 1): no se crea ningún archivo ajeno, pero un archivo que falta o un nombre mal escrito se ignoran sin aviso, y la línea queda distinta de la del plan.
- **Esperar el conversor de A o escribirlo en commons** (punto 2): lo primero bloquea el esqueleto; lo segundo es el paquete de A.
- **`${DEMO_DESFASE_RELOJ:PT0S}` en el yml** (punto 4): más legible, pero agrega un nombre que no está en ningún documento.
- **Que `AvisoService` guarde** con el repositorio de reservas y el de inscripciones (punto 5): agrega una flecha de D a A en el grafo, guarda dos veces lo que quien llama ya guarda, y podría dejar guardado un aviso de una operación que falló.
- **Dos parámetros sueltos (`mensaje`, `fecha`) en lugar de `Aviso`** (punto 5): cada entidad los guardaría a su manera y los dos `ultimoAviso` del JSON podrían quedar distintos.
- **Hacer ahora solo un fake de `AvisoService`** y la implementación real en la tarea 2 (punto 5): deja afuera de la Fase 1 una pieza que el plan 3 le pide a esta tarea.
- **Hacer ya la entidad `Reserva` completa** (punto 5): adelanta la tarea 2 sin el State, que es lo que define sus transiciones.

## Consecuencias

- **A:** al hacer `Inscripcion` como entidad, conserva `registrarAviso(Aviso)` y `getUltimoAviso()` y guarda la inscripción después de avisar. Le agrega `getId()` y `getVisitanteSub()` (que va a tener igual, por los campos `id` y `visitanteSub` de `InscripcionDTO`, A.5): D los usa para que la línea del log diga a quién se avisó. Responde la pregunta del punto 6 sobre el 404. Cuando publique `club-commons/seguridad/`, ms-observaciones cambia una línea de `SeguridadConfig` y borra `RolesRealmConverter`. **`ConversorConectadoTest` tiene que seguir pasando después del cambio:** manda un token con `realm_access.roles` por el camino real (decodificador → conversor → `@PreAuthorize`), así que es la prueba de que el reemplazo quedó bien hecho. Los demás tests de seguridad no lo detectarían, porque arman los roles con `jwt().authorities(...)` y no usan el conversor.
  - **Tipos de `cliente/socios/` y `noche/`** (`SociosClient`, `Elegibilidad`, `TipoHabilitacion`, `CategoriaSocio`, `MotivoInasistencia`, `NocheConsultas`, `NochePublicaService`, `EstadoNoche`, `EstadoInscripcion` e `Inscripcion`): al fusionarse el MR del esqueleto **pasan a ser de A**, que los conserva con los mismos nombres, campos y valores de A.2, A.3 y A.6 y les agrega lo que le falte (a `Inscripcion`, sus campos y `@Entity`, conservando lo del aviso del punto 5). No los reemplaza: cambiar un nombre, un campo, un valor o una firma es un cambio de contrato y va por MR con las consumidoras como revisoras (plan 6.4; D y B usan `SociosClient` y `NocheConsultas`, D y B usan `NochePublicaService`). `TipoHabilitacion` también lo usa `Equipo` de B: un cambio ahí afecta a las dos.
  - **Lo que sí hace A:** le pone `@Profile("!fake")` a sus implementaciones reales de `SociosClient`, `NocheConsultas` y `NochePublicaService` y borra `FakeSociosClient`, `FakeNocheConsultas` y `FakeNochePublicaService` en el mismo MR en que integra cada una. Hasta entonces, el fake de socios devuelve los seis socios de 2.8 (punto 6; lo prueba `FakeSociosClientTest`).
- **B:** completa `clientes.yml`, incluido el registro de `club-servicio` (punto 9). Después de avisar en la reasignación o el cierre, guarda la reserva con `ReservaComandos`.
  - **Tipos de `cliente/equipamiento/`, `reasignacion/` y `cierre/`** (`EquipamientoClient`, `Equipo`, `TipoEquipo`, `Aptitud`, `EstadoEquipo`, `ReasignacionService` y `CierreService`): al fusionarse el MR del esqueleto **pasan a ser de B**, que los conserva con los mismos nombres, campos y valores de A.2, A.3 y A.6 y les agrega lo que le falte. No los reemplaza: cambiar un nombre, un campo, un valor o una firma es un cambio de contrato y va por MR con las consumidoras como revisoras (plan 6.4; D y A usan `EquipamientoClient`, D usa `ReasignacionService` y `CierreService`). `Equipo.habilitacionRequerida` es el `TipoHabilitacion` de A, como dice la tabla de A.6.
  - **Lo que sí hace B:** le pone `@Profile("!fake")` a sus implementaciones reales de `EquipamientoClient`, `ReasignacionService` y `CierreService` y borra `FakeEquipamientoClient`, `FakeReasignacionService` y `FakeCierreService` en el mismo MR en que integra cada una. Hasta entonces, el fake de equipamiento devuelve los cinco equipos de 2.8 con el filtro de aptitud de A.3 (punto 6; lo prueba `FakeEquipamientoClientTest`).
- **C:** completa `factibilidad.yml` y `data-catalogo.sql`; en este último **borra el `SELECT 1;`** al agregar sus datos (punto 1). Usa `DEMO_DESFASERELOJ` en `docker-compose.demo.yml`.
  - **Tipos de `factibilidad/` y `catalogo/`** (`EvaluadorFactibilidad`, `ContextoEvaluacion`, `ResultadoEvaluacion`, `Veredicto`, `Advertencia`, `ResultadoRegla`, `CategoriaObservacion`, `FuenteObjeto`): al fusionarse el MR del esqueleto **pasan a ser de C**, que los conserva con los mismos nombres, campos y valores de A.2 y A.6 y les agrega lo que le falte. No los reemplaza: cambiar un nombre, un campo, un valor o una firma es un cambio de contrato y va por MR con las consumidoras como revisoras (plan 6.4; A y D usan el evaluador, B usa `CategoriaObservacion`).
  - **Lo que sí hace C:** le pone `@Profile("!fake")` a su implementación real de `EvaluadorFactibilidad` y borra `FakeEvaluadorFactibilidad` en el mismo MR. Hasta entonces, quien programe contra el fake recibe siempre `FACTIBLE`, sin advertencias, con cielo y clima verificados y `evaluadoEn` del `Clock` (punto 6; lo prueba `PerfilFakeTest`).
- **A, B y C:** sus `@ConfigurationProperties` van dentro de `ar.edu.utn.frc.club.observaciones` y se registran solos (punto 8). Autorizan con `@PreAuthorize` en sus endpoints y documentan con `@Tag` y `@Operation`, sin otra `SecurityFilterChain` ni otro bean `OpenAPI` (punto 10).
- **D:** en la tarea 2 completa `Reserva` sin cambiar lo del aviso, escribe `ReservaConsultas` y `ReservaComandos` reales con `@Profile("!fake")` y borra `FakeReservaConsultas` y `FakeReservaComandos`. `EstadoReserva` y `MotivoCancelacion` se conservan con los valores de A.2. En las tareas siguientes guarda la reserva después de avisar. Completa la línea del log de `AvisoServiceImpl`: el socio y el id de la reserva en la tarea 2, y el visitante y el id de la inscripción cuando A agregue `getId()` y `getVisitanteSub()`.
- **Las cuatro:** los tipos y las interfaces que D creó en el paquete de cada una pasan a ser de su dueña al fusionarse el MR del esqueleto, y se conservan tal como están en A.2 y A.6; cambiarlos es un cambio de contrato (plan 6.4). Cada implementación real lleva `@Profile("!fake")` y su dueña borra el fake en el mismo MR en que la integra, así nunca hay dos beans de la misma interfaz.
