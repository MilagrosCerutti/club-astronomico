# 03 · club-commons 1.0.0: errores y FranjaHoraria
Autora: Milagros Cerutti (B) · MR: !3, !4 y !43 · Estado: implementado y probado (sin integrar: los servicios todavía no existen) · Decisiones: `docs/decisiones/0002-errores-de-commons.md`; actualizado en 1.1.1 por `docs/decisiones/0022-revision-integracion-b.md` (todo 400 con `errores`)

## 1. Objetivo funcional

Que los tres microservicios respondan los errores exactamente igual y que todos midan los rangos de tiempo (turnos, noches, semanas, suspensiones) con las mismas reglas, sin copiar código entre proyectos.

Para quien usa la API: cualquier error, venga del servicio que venga, tiene la misma forma (un ProblemDetail con un `codigo` estable y, si se violó una regla del club, la `regla`). Si un formulario tiene varios campos mal, la respuesta dice cuáles y por qué, todos juntos.

Para el equipo: una biblioteca (`club-commons`) que se instala una vez en el `.m2` y cada servicio declara en su `pom.xml`. Esta tarea entrega el `pom.xml`, el Maven Wrapper y los paquetes `error/` y `tiempo/`. El paquete `seguridad/` es de A (plan 2.6) y no se escribe acá, pero el `pom.xml` ya trae las dependencias que A necesita.

## 2. Relación con el dominio

No implementa ninguna regla R1–R20: les da a las dueñas de las reglas las piezas para implementarlas igual.

- **Dominio v4, sección 10 (componente común):** formato de error estándar, excepciones base (regla violada, no encontrado, conflicto, servicio no disponible) y manejador global; value object `FranjaHoraria` "con la lógica de solapamiento", usado por turnos y suspensiones. También dice qué **no** va: entidades, categorías ni reglas de negocio.
- **`FranjaHoraria` la usan:**
  - R17 y R18 (superposición de un equipo o de un instructor): `seSuperpone`. Que dos turnos contiguos (20:00–21:00 y 21:00–22:00) no se superpongan sale de que el intervalo es semiabierto (plan 2.1).
  - R13 (duración entre 30 min y 6 h): `duracion`.
  - R2 (semana `[lunes 00:00, lunes siguiente 00:00)` que contiene el inicio del turno) y R4/R1 (suspensión vigente): `contiene`.
  - R8–R10 (cielo "durante todo el turno"): `muestras(Duration)`, cada 30 min con inicio y fin incluidos (plan 2.1: un turno de 90 min da 4 muestras).
- **Errores:** los códigos HTTP y `codigo` del Anexo A.4; el 503 de la sección 8 del dominio ("ms-socios no responde al reservar → 503 claro") es `ServicioNoDisponibleException`, que lanzan los clientes de A y B (Anexo A.6).
- **Matriz de permisos (dominio, sección 9):** el 403 `PROHIBIDO` cuando `@PreAuthorize` rechaza un rol o cuando una reserva o inscripción es ajena (plan 2.1).

## 3. Responsabilidad arquitectónica

`club-commons` es un JAR Maven que no se ejecuta (plan, sección 1). Su dueña es B en `pom.xml`, `error/` y `tiempo/`, y A en `seguridad/` (plan 2.6 y 3).

Por qué esto va en commons y no en cada servicio:

- El formato de error tiene que ser **idéntico** en los tres servicios (plan 2.1, fila "Errores"; etapa 11 de 8.2: "el ProblemDetail es igual en los tres servicios"). Si cada servicio escribiera su manejador, alcanzaría con que uno se olvide un campo para romper el contrato.
- `FranjaHoraria` la usan ms-observaciones (turnos, noches) y ms-socios (suspensiones, semana de R2). Una sola implementación evita que un servicio use `<=` donde otro usa `<`, que es justamente el error que hace que dos turnos contiguos choquen.

Qué **no** le corresponde a esta tarea:

- `seguridad/` (conversor de roles, constantes, `AuthenticationEntryPoint` y `AccessDeniedHandler` del 401 y del 403 en el filtro): es de A. Commons le deja lista la forma de armar el ProblemDetail para que el 401 y el 403 de A salgan iguales que los de este manejador.
- Los códigos de error propios de cada servicio (`R8_ALTURA_MINIMA`, `EQUIPO_NO_ENCONTRADO`...): los escribe cada dueña al lanzar la excepción. Commons solo fija los genéricos (`VALIDACION`, `NO_AUTENTICADO`, `PROHIBIDO`, `SERVICIO_NO_DISPONIBLE`).
- Los DTO entre servicios y los enums: cada servicio tiene los suyos (plan 2.4 y A.2).
- El Gateway: es WebFlux y no usa commons; C escribe el mismo formato a mano (plan 2.2).

## 4. Decisiones de diseño

### 4.1 El `pom.xml`: una biblioteca, no una aplicación

| Decisión | Alternativas | Elegida y por qué |
|---|---|---|
| Versión de Spring Boot | Otra 3.5.x, rangos | `spring-boot-starter-parent` **3.5.16**, la última 3.5.x publicada (plan 2.1: "última patch disponible", "una sola versión fija en los cinco `pom.xml`"). Los otros cuatro proyectos usan la misma |
| Cómo se gestionan las versiones | a) Importar el BOM `spring-boot-dependencies` sin parent; b) escribir cada versión a mano | `spring-boot-starter-parent` como parent. Da las versiones de todas las dependencias, Java 21, UTF-8 y `-parameters` igual que en los servicios. "Sin pom padre" del plan (2.1) se refiere a no tener un pom **agregador** propio que compile los cinco juntos; el parent de Spring Boot no es eso |
| Que el JAR se pueda usar como dependencia | Declarar `spring-boot-maven-plugin` como en los servicios | **No** se declara `spring-boot-maven-plugin`. Ese plugin "reempaqueta" el JAR como ejecutable: mueve las clases a `BOOT-INF/classes/`, donde otro proyecto ya no las encuentra, y además falla porque commons no tiene `main`. Con el parent pero sin el plugin, `mvn install` deja un JAR común (`packaging jar`) en `~/.m2/repository/ar/edu/utn/frc/club/club-commons/1.0.0/` |
| Dependencias de Spring | a) Scope `compile` (se heredan); b) solo las APIs sueltas (`spring-webmvc`, `spring-security-web`...) | Los mismos starters que usan los servicios, con **scope `provided`**: `spring-boot-starter-web`, `spring-boot-starter-validation` y `spring-boot-starter-oauth2-resource-server` (este último para A: `Jwt`, `JwtAuthenticationToken`, `AuthenticationEntryPoint`, `AccessDeniedHandler`). `provided` quiere decir "está para compilar y para los tests, pero lo pone el que me usa": no es transitivo. Así commons no le impone al servicio Tomcat, Security ni versiones; los tres servicios ya los declaran (plan 2.1) |
| Dependencias de test | — | `spring-boot-starter-test` (JUnit 5, AssertJ, Mockito, MockMvc) y `spring-security-test` (para los tests de A), scope `test` |
| Sin JPA | Confiar en revisarlo a mano | No se declara nada de persistencia **y** `maven-enforcer-plugin` con `bannedDependencies` prohíbe `jakarta.persistence-api`, `hibernate-core` y `spring-boot-starter-data-jpa`. Si alguien los agrega, `mvn install` falla con un mensaje claro. Se demuestra en el oral con `./mvnw dependency:tree` y agregando la dependencia a propósito |
| Maven Wrapper | Pedir que cada una tenga Maven instalado | `mvnw`, `mvnw.cmd` y `.mvn/wrapper/maven-wrapper.properties` generados con `maven-wrapper-plugin` 3.3.4, fijando Maven 3.9.16. Es lo que llama `build-all.sh` (`cd club-commons && ./mvnw clean install`). Se genera el modo `only-script` (el que viene por defecto): no hay ningún `.jar` en el repo; el script baja Maven la primera vez. `.gitattributes` ya fuerza LF en `mvnw` (tarea 01) |
| Tests en el `install` | `-DskipTests` como los servicios | `build-all.sh` instala commons **con** tests: si `FranjaHoraria` se rompe, nada se instala y ningún servicio compila con un JAR roto |

### 4.2 Cómo llega el manejador a cada servicio

| Decisión | Alternativas | Elegida y por qué |
|---|---|---|
| Registro del `@RestControllerAdvice` | a) Que cada servicio escanee el paquete de commons (`scanBasePackages`); b) `@Import(ManejadorGlobalErrores.class)` en cada servicio | **Autoconfiguración de Spring Boot**: una clase `ErroresAutoConfiguration` listada en `META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports`. El escaneo de cada servicio empieza en su paquete (`ar.edu.utn.frc.club.socios`) y no ve `ar.edu.utn.frc.club.commons`; con la autoconfiguración, **agregar la dependencia alcanza**. Es el mismo mecanismo con el que Spring Boot configura Jackson o la base. Solo se activa en aplicaciones web servlet (`@ConditionalOnWebApplication`) |
| Si un servicio necesita su propio advice | Prohibirlo | El de commons lleva `@Order(Ordered.LOWEST_PRECEDENCE)`: si un servicio declara otro `@RestControllerAdvice` para un caso puntual, el del servicio tiene prioridad y commons queda como red |
| El archivo `AutoConfiguration.imports` | — | Lo crea B con su línea. Si A quiere autoconfigurar algo de `seguridad/`, agrega su línea en un MR con B de revisora |

### 4.3 El ProblemDetail

| Decisión | Alternativas | Elegida y por qué |
|---|---|---|
| Qué clase representa el error | Una clase propia que extienda `ProblemDetail`, con campos `codigo` y `regla` | El `org.springframework.http.ProblemDetail` de Spring (RFC 9457) con propiedades extra `codigo`, `regla` y `errores`. Spring lo serializa poniendo esas propiedades **al mismo nivel** que `type`, `title`, `status`, `detail`, `instance`, que es exactamente el JSON del Anexo A.4. Una subclase no agregaría comportamiento |
| Dónde se arma | Que el manejador y A lo armen cada uno | Una clase `Problemas` con un método estático que recibe estado, código, detalle e instancia y devuelve el `ProblemDetail` completo. La usan el manejador y el `AuthenticationEntryPoint`/`AccessDeniedHandler` de A: así el 401 y el 403 del filtro salen idénticos a los del manejador |
| `regla` | Siempre, con `null` | Solo en los 422 (A.4: "y `regla` en los 422"). En los demás la propiedad no aparece |
| `instance` | Dejar que Spring la complete | Se completa siempre con la ruta del pedido (`/api/reservas`), también en el 401 de A, que no pasa por un controller |
| Constantes de códigos genéricos | Escribir `"VALIDACION"` en cada lugar | `CodigosError` con los de A.4 (`VALIDACION`, `NO_AUTENTICADO`, `PROHIBIDO`, `SERVICIO_NO_DISPONIBLE`) y los de la decisión 0002 (`RUTA_NO_ENCONTRADA`, `METODO_NO_PERMITIDO`, `TIPO_NO_SOPORTADO`, `SOLICITUD_NO_SOPORTADA`, `ERROR_INTERNO`). Los códigos de 404, 409 y 422 son de cada servicio y no van acá |
| Detalle por campo del 400 | Un solo mensaje concatenado | `errores: [{campo, mensaje}]` (A.4) con un `record ErrorCampo(String campo, String mensaje)`, **ordenados por campo**: el validador no garantiza el orden y así la respuesta y los tests son siempre iguales |
| `type` y `title` | — | A.4 solo da el ejemplo del 422 (`https://club-astronomico.local/errores/regla-negocio`, "Regla de negocio violada"); el resto se fija en la decisión 0002, uno por categoría: `validacion` "Datos de entrada inválidos", `no-autenticado` "No autenticado", `prohibido` "Acceso prohibido", `no-encontrado` "Recurso no encontrado", `conflicto` "Conflicto con el estado actual", `regla-negocio` "Regla de negocio violada", `servicio-no-disponible` "Servicio no disponible", `error-interno` "Error interno". Las respuestas de los 404, 405 y 415 del framework usan `no-encontrado`, `metodo-no-permitido` y `tipo-no-soportado`; cualquier otro 4xx, `solicitud-no-soportada` "Solicitud no soportada", y cualquier otro 5xx, `error-interno` |

### 4.4 Excepciones base

| Decisión | Alternativas | Elegida y por qué |
|---|---|---|
| Jerarquía | Una excepción suelta por caso, con un `@ExceptionHandler` cada una | Una clase abstracta `ClubException extends RuntimeException` que sabe su estado HTTP y su `codigo`, y cinco hijas. El manejador tiene **un solo** método para todas: agregar un caso no obliga a tocar el manejador |
| Unchecked | Checked (`Exception`) | `RuntimeException`: no ensucia las firmas de las interfaces del Anexo A.6 y `@Transactional` hace rollback solo con las unchecked. Un 422 en medio de una transacción la deshace, que es lo que pide C.1 ("si falla, la reserva queda exactamente como estaba") |
| Nombres y constructores | — | Solo `ServicioNoDisponibleException` está en el plan (A.6); el resto lo fija la decisión 0002: `ReglaNegocioException(regla, codigo, mensaje)` 422 (mismo orden que `ResultadoEvaluacion`); `RecursoNoEncontradoException(codigo, mensaje)` 404; `ConflictoException(codigo, mensaje)` 409; `ProhibidoException(mensaje)` 403 con código fijo `PROHIBIDO`; `ServicioNoDisponibleException(mensaje, causa)` 503 con código fijo `SERVICIO_NO_DISPONIBLE` y la causa para el log |

### 4.5 El manejador global

| Decisión | Alternativas | Elegida y por qué |
|---|---|---|
| Base | Un `@RestControllerAdvice` desde cero | Extiende `ResponseEntityExceptionHandler` de Spring MVC, que ya traduce a ProblemDetail los errores del framework (JSON mal formado, parámetro faltante, método no permitido...). Se sobrescribe para agregarles `codigo` e `instance` y no tener que conocerlos uno por uno |
| 400 de validación | Solo `MethodArgumentNotValidException` | Tres casos con el mismo formato `VALIDACION` y `errores`: `MethodArgumentNotValidException` (`@Valid @RequestBody`), `HandlerMethodValidationException` (restricciones en `@PathVariable` o `@RequestParam`, Spring 6.1+) y `ConstraintViolationException` (`@Validated`). JSON mal formado, parámetro faltante o de tipo incorrecto (por ejemplo un enum que no existe) también son 400 `VALIDACION`. `FranjaHorariaInvalidaException` (4.6) también es 400 `VALIDACION`. **Desde 1.1.1 todo 400 lleva `errores`** (A.4), vacío si no hay un campo que nombrar, y el `detail` en español: el cuerpo que no se puede leer dice "El cuerpo del pedido no se puede leer"; el parámetro faltante o de tipo incorrecto va en `errores` con su nombre (decisión 0022, punto 4) |
| 403 de `AccessDeniedException` | Dejar que lo resuelva el `AccessDeniedHandler` de A | Cuando `@PreAuthorize` rechaza, la excepción se lanza **dentro** del controller, así que pasa primero por el manejador. Si hay un caso genérico (`Exception` → 500) la atraparía y el usuario vería un 500 en vez de un 403. Por eso el manejador la atiende explícitamente: 403 `PROHIBIDO`. El `AccessDeniedHandler` de A cubre los rechazos en el filtro, antes del controller |
| Otros errores del framework | Omitir `codigo` en los que A.4 no lista | **Siempre hay `codigo`** (decisión 0002): un genérico por estado. 404 de ruta inexistente → `RUTA_NO_ENCONTRADA`, 405 → `METODO_NO_PERMITIDO`, 415 → `TIPO_NO_SOPORTADO`, otro 4xx → `SOLICITUD_NO_SOPORTADA` (`VALIDACION` queda solo para el 400 de datos), otro 5xx → `ERROR_INTERNO`. Se mantiene el estado que pone Spring. Así el cliente siempre puede decidir por `codigo` sin mirar el texto |
| Error inesperado (500) | No atraparlo (Spring responde con su JSON propio, que no es ProblemDetail) | `Exception` → 500 con `codigo` `ERROR_INTERNO` y un `detail` genérico. El mensaje y el stack trace van **solo al log**: mostrarlos en la respuesta le daría a cualquiera detalles internos (clases, consultas SQL) |

### 4.6 `FranjaHoraria`

| Decisión | Alternativas | Elegida y por qué |
|---|---|---|
| Tipo | Clase con getters, `@Embeddable` | `record FranjaHoraria(Instant inicio, Instant fin)`: inmutable, con `equals` por valor, sin JPA (plan 2.1: las entidades guardan `inicio` y `fin` como columnas y exponen `getFranja()`) |
| Semiabierta `[inicio, fin)` | Cerrada `[inicio, fin]` | Plan 2.1. `seSuperpone(otra)` es `inicio < otra.fin && otra.inicio < fin`: 20:00–21:00 y 21:00–22:00 no se superponen. `contiene(t)` es `inicio <= t < fin`: el instante `fin` no pertenece a la franja, lo que hace que el lunes 00:00 sea de la semana nueva (R2) y que una suspensión hasta las 10:00 ya no esté vigente a las 10:00 |
| Validación | Permitir franjas vacías o invertidas | En el constructor compacto: `inicio` y `fin` no nulos y `inicio < fin` (una franja de duración cero estaría vacía y no se superpondría con nada, lo que escondería errores). Un value object nunca existe inválido |
| Qué se lanza si es inválida | `IllegalArgumentException` (terminaría en 500 si nadie valida antes) | `FranjaHorariaInvalidaException`, propia de `tiempo/`, que el manejador traduce a **400 `VALIDACION`** (decisión 0002). Si un pedido llega con `fin` antes de `inicio` y la dueña no lo controló, la persona recibe un 400 claro y nunca un 500. Extiende `IllegalArgumentException`: es un argumento inválido, y `tiempo/` no depende de `error/` |
| `muestras(Duration paso)` con extremos incluidos | Solo instantes dentro de `[inicio, fin)` | Plan 2.1: inicio, inicio + paso, ... y **siempre** el fin, aunque la duración no sea múltiplo del paso (evaluar el final es la opción conservadora). 90 min con paso de 30 → 20:00, 20:30, 21:00, 21:30 = 4. Paso nulo, cero o negativo → `IllegalArgumentException` (es un error de programación de quien llama, no un dato del usuario). No contradice la semiapertura: la franja define superposiciones y el muestreo qué instantes se evalúan |
| Lo que no se agrega | `semanaQueContiene(...)`, `contiene(FranjaHoraria)` | No los pide el plan. La semana de R2 la arman A y D con su zona horaria; si las dos la necesitan igual, se agrega en commons por MR |

Consecuencias:

- Cambiar una firma pública de commons obliga a recompilar los tres servicios: va por MR con las consumidoras como revisoras y sube la versión.
- Los servicios tienen que declarar `spring-boot-starter-web`, `spring-boot-starter-validation` y `spring-boot-starter-oauth2-resource-server`: commons los usa pero no los trae.
- El `ObjectMapper` con el que A escriba el 401 tiene que ser el que configura Spring (inyectado), no `new ObjectMapper()`: el que arma Spring es el que pone `codigo` y `regla` al mismo nivel que `status`.

## 5. Estructura de archivos

Rutas de código relativas a `club-commons/src/main/java/ar/edu/utn/frc/club/commons/` (y `src/test/java/...` para los tests).

| Archivo | Nuevo o modificado | Responsabilidad |
|---|---|---|
| `club-commons/pom.xml` | Nuevo | Biblioteca 1.0.0: parent de Spring Boot 3.5.16, starters `provided`, sin `spring-boot-maven-plugin`, regla `sin-jpa` del enforcer |
| `club-commons/mvnw`, `mvnw.cmd`, `.mvn/wrapper/maven-wrapper.properties` | Nuevo | Maven Wrapper 3.3.4 con Maven 3.9.16 (modo `only-script`) |
| `club-commons/.gitkeep` | Borrado | La carpeta ya tiene contenido |
| `tiempo/FranjaHoraria.java` | Nuevo | Intervalo semiabierto con `seSuperpone`, `duracion`, `contiene`, `muestras` |
| `tiempo/FranjaHorariaInvalidaException.java` | Nuevo | Franja sin extremos o con `inicio >= fin`; termina en 400 |
| `error/ClubException.java` | Nuevo | Madre abstracta: estado HTTP y `codigo` |
| `error/ReglaNegocioException.java`, `RecursoNoEncontradoException.java`, `ConflictoException.java`, `ProhibidoException.java`, `ServicioNoDisponibleException.java` | Nuevo | 422, 404, 409, 403 y 503 |
| `error/CodigosError.java` | Nuevo | Códigos genéricos (A.4 y decisión 0002) |
| `error/ErrorCampo.java` | Nuevo | Un elemento de `errores` en el 400 |
| `error/Problemas.java` | Nuevo | Único lugar donde se arma un ProblemDetail (`type`, `title`, `instance`, `codigo`, `regla`, `errores`) |
| `error/ManejadorGlobalErrores.java` | Nuevo | `@RestControllerAdvice`: toda excepción de un controller → ProblemDetail |
| `error/ErroresAutoConfiguration.java` | Nuevo | Registra el manejador en cada servicio servlet |
| `src/main/resources/META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports` | Nuevo | Lista de autoconfiguraciones que Spring Boot lee del JAR |
| Tests: `tiempo/FranjaHorariaTest`, `error/ExcepcionesTest`, `error/ProblemasTest`, `error/ManejadorGlobalErroresTest`, `error/ControladorPrueba`, `error/ErroresAutoConfigurationTest` | Nuevo | 63 tests (sección 13) |
| `club-commons/pom.xml` (1.0.1) | Modificado | Versión 1.0.1 (decisión 0004) |
| `src/main/resources/META-INF/spring/org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureWebMvc.imports` (1.0.1) | Nuevo | Registra `ErroresAutoConfiguration` también para los `@WebMvcTest` de los servicios (decisión 0004) |
| Tests (1.0.1): `servicioprueba/AplicacionDePrueba`, `servicioprueba/ControladorDelServicio`, `servicioprueba/ManejadorEnWebMvcTest` | Nuevo | Un "servicio" de prueba que comprueba el registro (sección 13) |
| `docs/decisiones/0002-errores-de-commons.md` | Nuevo | Versión de Spring Boot, excepciones, códigos, `type` y `title` |

## 6. Explicación del código

**`FranjaHoraria`.** Un `record` con un constructor compacto: el bloque sin paréntesis que corre antes de asignar `inicio` y `fin`. Ahí se valida, así que no existe una franja inválida. Quién la llama: las entidades de A y D en `getFranja()`, `ReservaConsultas.equipoTieneReservaActiva` y `NocheConsultas` (R17, R18), el evaluador de C (`muestras` para R8–R10) y ms-socios (suspensión vigente y semana de R2).
- `seSuperpone` usa `<` estricto en las dos comparaciones: es lo que hace que dos turnos contiguos no choquen.
- `muestras` recorre con `t.isBefore(fin)` y agrega el `fin` al final, siempre: así nunca queda repetido ni afuera. Devuelve una lista no modificable.

**`ClubException` y sus hijas.** La madre guarda `estado` y `codigo` y rechaza un `codigo` nulo al construirse (`Objects.requireNonNull`), para que el error de programación aparezca donde se cometió y no en una respuesta rota. Cada hija solo elige su estado; `ProhibidoException` y `ServicioNoDisponibleException` fijan además su código. Quién las lanza: los servicios de las cuatro integrantes; `ServicioNoDisponibleException` la lanzan `SociosClient` (A) y `EquipamientoClient` (B).

**`Problemas`.** Métodos estáticos (no es un bean, para que A lo use desde el filtro):
- `crear(estado, codigo, detalle, instancia)` es la base. Busca `type` y `title` en un `enum` privado `Categoria` con un `switch` por número de estado; lo que no está en la tabla cae en `solicitud-no-soportada` (4xx) o `error-interno` (5xx).
- `reglaNegocio(...)` agrega `regla`; es el único que lo hace.
- `validacion(...)` agrega `errores` ordenados por campo y mensaje.
- `desde(ClubException, instancia)` decide entre `reglaNegocio` y `crear` con `instanceof`. Lo llama el manejador.

Las propiedades extra se guardan con `setProperty`; el `ObjectMapper` de Spring las escribe al mismo nivel que `status` (sección 15).

**`ManejadorGlobalErrores`.** Extiende `ResponseEntityExceptionHandler`. Dos tipos de métodos:
- Los `@ExceptionHandler` propios: `ClubException`, `FranjaHorariaInvalidaException`, `ConstraintViolationException`, `AccessDeniedException` y `Exception`. Spring elige el más específico, así que `Exception` solo atiende lo que ningún otro atiende.
- Los heredados que se sobrescriben: `handleMethodArgumentNotValid` y `handleHandlerMethodValidationException` arman `errores`; `handleExceptionInternal` es el embudo por el que pasan todas las respuestas de la clase base. Si el cuerpo todavía no tiene `codigo` (lo armó Spring), lo reemplaza por uno de `Problemas` con el código genérico del estado (`codigoGenerico`). En los 4xx conserva el `detail` de Spring (no expone nada interno); en los 5xx pone uno genérico y loguea la excepción.

Quién lo llama: el `DispatcherServlet` de cada servicio, cuando un controller lanza una excepción.

**`ErroresAutoConfiguration`.** Un `@Bean` del manejador con tres condiciones: aplicación servlet, que no haya otro `ManejadorGlobalErrores` y que se procese antes de `WebMvcAutoConfiguration`. Spring Boot la encuentra porque está en el archivo `.imports` del JAR.

## 7. Flujo de ejecución

Ejemplo: un `POST /api/reservas` que viola R8.

```mermaid
sequenceDiagram
    participant U as Usuaria
    participant G as Gateway
    participant F as Filtro de Spring Security
    participant C as ReservaController (D)
    participant S as ReservaService / evaluador
    participant M as ManejadorGlobalErrores (commons)
    U->>G: POST /api/reservas + JWT
    G->>F: reenvía el pedido
    F->>C: JWT válido, rol SOCIO
    C->>S: crear(...)
    S-->>C: throw ReglaNegocioException("R8", "R8_ALTURA_MINIMA", ...)
    C-->>M: la excepción sale del controller
    M->>M: Problemas.desde(ex, "/api/reservas")
    M-->>U: 422 application/problem+json (codigo, regla)
```

Los otros caminos:
- **Sin token o token inválido:** el filtro corta antes del controller y responde el `AuthenticationEntryPoint` de A (401), que también usa `Problemas`.
- **`@PreAuthorize` rechaza:** `AccessDeniedException` sale del controller y la atiende el manejador (403).
- **Cuerpo inválido:** `@Valid` falla antes de entrar al método del controller; `MethodArgumentNotValidException` → `handleMethodArgumentNotValid` → 400 con `errores`.

## 8. Interacciones

No aplica: commons no llama a otros servicios, a Keycloak, a la base ni a APIs externas. Solo arma la respuesta del 503 cuando el cliente de otra integrante no pudo hablar con ms-socios o ms-equipamiento.

## 9. Persistencia

No aplica, a propósito: commons no depende de JPA y el enforcer lo impide (4.1). `FranjaHoraria` no es `@Embeddable`; las entidades guardan `inicio` y `fin` como dos columnas `Instant`.

## 10. Validaciones y reglas

Commons no aplica reglas R1–R20; da las operaciones con las que las dueñas las aplican:

| Regla o validación | Dónde está en commons | Quién la aplica |
|---|---|---|
| Franja válida (`inicio < fin`, sin nulos) | `FranjaHoraria`, constructor compacto | Cualquiera que cree una franja |
| R17, R18: superposición | `FranjaHoraria.seSuperpone` | D (`ReservaConsultas`), A (`NocheConsultas`) |
| R13: duración | `FranjaHoraria.duracion` | D |
| R2: semana; R1/R4: suspensión vigente | `FranjaHoraria.contiene` | A y D |
| R8–R10: "durante todo el turno" | `FranjaHoraria.muestras(Duration)` | C |
| 400 por campo | `ManejadorGlobalErrores.handleMethodArgumentNotValid`, `handleHandlerMethodValidationException`, `manejarRestricciones` | Las anotaciones de Jakarta Validation de cada DTO |

## 11. Manejo de errores

Todos con `Content-Type: application/problem+json` y `type` bajo `https://club-astronomico.local/errores/`.

| Caso | Excepción | HTTP | `codigo` | Ejemplo de `detail` |
|---|---|---|---|---|
| Regla violada | `ReglaNegocioException` | 422 | El de la dueña, más `regla` | "Marte queda por debajo de 25° entre las 04:30 y las 05:00 UTC" |
| No existe | `RecursoNoEncontradoException` | 404 | El de la dueña | "No existe el equipo 99" |
| Conflicto | `ConflictoException` | 409 | El de la dueña | "El equipo ya está reservado en esa franja" |
| Recurso ajeno | `ProhibidoException` | 403 | `PROHIBIDO` | "La reserva es de otro socio" |
| Rol insuficiente (`@PreAuthorize`) | `AccessDeniedException` | 403 | `PROHIBIDO` | "No tiene permiso para realizar esta operación" |
| Otro servicio caído | `ServicioNoDisponibleException` | 503 | `SERVICIO_NO_DISPONIBLE` | "ms-socios no responde" (la causa, solo en el log) |
| Datos inválidos | `MethodArgumentNotValidException`, `HandlerMethodValidationException`, `ConstraintViolationException` | 400 | `VALIDACION`, con `errores` | "Hay datos inválidos en el pedido" |
| Franja inválida | `FranjaHorariaInvalidaException` | 400 | `VALIDACION`, con `errores: []` | "El inicio de la franja (...) tiene que ser anterior al fin (...)" |
| JSON mal formado, cuerpo vacío o con un tipo inválido | `HttpMessageNotReadableException` | 400 | `VALIDACION`, con `errores: []` | "El cuerpo del pedido no se puede leer" (desde 1.1.1; antes, el de Spring en inglés) |
| Parámetro faltante | `MissingServletRequestParameterException` | 400 | `VALIDACION`, con `errores: [{campo: "<parámetro>", mensaje: "Es obligatorio"}]` | "Hay datos inválidos en el pedido" |
| Parámetro de tipo incorrecto | `TypeMismatchException` | 400 | `VALIDACION`, con `errores: [{campo: "<parámetro>", mensaje: "No tiene el tipo esperado"}]` | "Hay datos inválidos en el pedido" |
| Otro 400 del framework | Excepciones de Spring | 400 | `VALIDACION`, con `errores: []` | "Hay datos inválidos en el pedido" |
| Ruta inexistente | `NoResourceFoundException` (o `NoHandlerFoundException`) | 404 | `RUTA_NO_ENCONTRADA` | El de Spring |
| Método no permitido | `HttpRequestMethodNotSupportedException` | 405 | `METODO_NO_PERMITIDO` | El de Spring; se conserva el header `Allow` |
| `Content-Type` no soportado | `HttpMediaTypeNotSupportedException` | 415 | `TIPO_NO_SOPORTADO` | El de Spring |
| Otro 4xx del framework (406, 413...) | Excepciones de Spring | El que pone Spring | `SOLICITUD_NO_SOPORTADA` | El de Spring |
| Inesperado | Cualquier otra | 500 | `ERROR_INTERNO` | "Ocurrió un error inesperado" (mensaje y stack trace, solo en el log) |

El 422 del ejemplo queda exactamente como el JSON del Anexo A.4 (lo verifica `ProblemasTest`).

## 12. Seguridad

- El 403 de `AccessDeniedException` es de esta tarea (plan 3). El 401 y el 403 que se producen en el filtro son de A (`seguridad/`), con el mismo formato (sección 15).
- El 500 no muestra mensajes ni clases internas: un error de SQL no le da a nadie el nombre de una tabla.
- `ProhibidoException` es la que lanzan los servicios cuando una reserva o inscripción es ajena (plan 2.1: 403 y no 404).

## 13. Pruebas

```bash
cd club-commons && ./mvnw clean install    # 65 tests en 1.1.1; si alguno falla, no se instala
```

| Test | Qué prueba |
|---|---|
| `FranjaHorariaTest` (25) | Validación (sin inicio, sin fin, inicio igual al fin, invertida, un minuto); superposición (contiguas en los dos sentidos, iguales, una dentro de otra, mismo inicio, un minuto en común, separadas); `contiene` en los dos bordes por un nanosegundo; `muestras`: 90 min = 4, 30 min = 2, duración no múltiplo, paso mayor que la franja, cruce de la medianoche UTC, paso inválido, lista no modificable; igualdad por valor |
| `ExcepcionesTest` (7) | Estado y `codigo` de cada excepción, causa del 503, unchecked, `codigo` y `regla` obligatorios |
| `ProblemasTest` (9) | JSON estricto contra el ejemplo del Anexo A.4; sin `regla` fuera del 422; `errores` ordenados; `type` y `title` por estado, incluido otro 4xx y otro 5xx; con `new ObjectMapper()` las propiedades quedan anidadas |
| `ManejadorGlobalErroresTest` (20) | MockMvc standalone con `ControladorPrueba`: las cinco excepciones, franja inválida → 400 con `errores` vacío, `AccessDeniedException` → 403, 500 sin el mensaje interno y con el mensaje en el log, 400 por cuerpo, por parámetro de ruta y por `ConstraintViolationException`, JSON mal formado y cuerpo vacío → `detail` en español y `errores` vacío, parámetro faltante y parámetro mal tipado → `errores` con el nombre del parámetro (desde 1.1.1), 404 de ruta, 405 con `Allow`, 415, códigos genéricos, prioridad del advice de un servicio |
| `ErroresAutoConfigurationTest` (4) | La clase está en `.imports`; se registra en una app web; no se registra fuera de la web; no se duplica si el servicio declara el suyo |
| `ManejadorEnWebMvcTest` (4, desde 1.0.1) | Un `@WebMvcTest` escrito como el de un servicio, **sin** `@ImportAutoConfiguration`: el archivo `AutoConfigureWebMvc.imports` lista la autoconfiguración (leído con `ImportCandidates`, como lo hace Spring Boot), el manejador está en el contexto del slice, una `ReglaNegocioException` sale como el 422 de A.4 y `AccessDeniedException` como 403 `PROHIBIDO`. La aplicación de prueba está en un paquete propio (`servicioprueba`) para que su escaneo no encuentre el manejador: solo puede llegar por la autoconfiguración, como en un servicio real. Comprobado al revés: sin el archivo, los cuatro fallan |

Verificado a mano: el JAR instalado tiene las clases en la raíz (no en `BOOT-INF/`) y el archivo `.imports`; con `spring-boot-starter-data-jpa` agregado, el build falla por la regla `sin-jpa`.

**No probado:**
- Que los tres servicios compilen contra el JAR del `.m2` y que la autoconfiguración actúe en una aplicación real: los servicios todavía no existen (etapa 1 del plan 8.2, cuando se integren).
- El 406 de punta a punta (solo el código genérico por estado, con un test unitario).
- La validación con mensajes en español: los mensajes de `errores` son los de Hibernate Validator en el idioma del pedido (`Accept-Language`) o de la JVM, salvo que el DTO defina `message`.

## 14. Configuración

- **Dependencias** (4.1): `spring-boot-starter-web`, `spring-boot-starter-validation` y `spring-boot-starter-oauth2-resource-server` como `provided`; `spring-boot-starter-test` y `spring-security-test` como `test`.
- **Versiones:** Spring Boot 3.5.16 (decisión 0002), Java 21, Maven 3.9.16 por el wrapper.
- **Parámetros, variables y puertos:** no tiene.
- **Comandos:** `cd club-commons && ./mvnw clean install` (o `./scripts/build-all.sh` desde la raíz); `./mvnw dependency:tree` para ver que no hay JPA.
- **En cada servicio:** declarar la dependencia; no hace falta nada más para el manejador, tampoco en los `@WebMvcTest` desde 1.0.1 (decisión 0004).

```xml
<dependency>
    <groupId>ar.edu.utn.frc.club</groupId>
    <artifactId>club-commons</artifactId>
    <version>1.0.1</version>
</dependency>
```

## 15. Integración con el resto

**Qué ofrece** (contratos de la decisión 0002; cambiarlos es un MR con las consumidoras como revisoras):

| Pieza | La usan |
|---|---|
| `FranjaHoraria` y `FranjaHorariaInvalidaException` | A (noches, suspensiones, semana de R2), C (muestreo), D (reservas, R13, R17) |
| `ReglaNegocioException`, `RecursoNoEncontradoException`, `ConflictoException`, `ProhibidoException` | Las cuatro, con los códigos de A.4 |
| `ServicioNoDisponibleException` | A (`SociosClient`) y B (`EquipamientoClient`), Anexo A.6 |
| `Problemas` y `CodigosError` | A en `seguridad/`; cualquiera que necesite un advice propio |
| `ManejadorGlobalErrores` | Llega solo a ms-socios, ms-equipamiento y ms-observaciones por la autoconfiguración |

**Qué usa:** nada de otras integrantes.

**Qué tiene que hacer cada servicio:**
- Declarar `club-commons` 1.0.1 (decisión 0004) y los tres starters de la sección 14 (commons los usa como `provided` y no los trae).
- Lanzar las excepciones de commons, no `ResponseStatusException`: esa recibe el código genérico del estado (sección 17).
- Exigir autenticación en todo lo que no sea público (`anyRequest().authenticated()`, plan 2.2), así el anónimo recibe 401 en el filtro y nunca llega al 403 del manejador.
- Controlar R13 antes de crear la franja, para responder 422 `R13_DURACION` en vez del 400 genérico de `FranjaHorariaInvalidaException` (D y A).

**Qué no le corresponde:** `seguridad/` (A), el Gateway (C replica el formato del 401 a mano), los DTO y enums de cada servicio.

### Para A (`seguridad/`): inyectar el `ObjectMapper` de Spring, nunca `new ObjectMapper()`

El `AuthenticationEntryPoint` (401 `NO_AUTENTICADO`) y el `AccessDeniedHandler` (403 `PROHIBIDO`) de `seguridad/` escriben la respuesta a mano, porque corren en el filtro de Spring Security, antes de llegar a un controller. Para que salgan idénticos a los del manejador tienen que:

1. Armar el error con `Problemas.crear(HttpStatus.UNAUTHORIZED, CodigosError.NO_AUTENTICADO, detalle, request.getRequestURI())` (o `FORBIDDEN` y `PROHIBIDO`).
2. Escribirlo con el **`ObjectMapper` que configura Spring Boot, recibido por constructor**, con `Content-Type: application/problem+json`.

**Por qué no sirve `new ObjectMapper()`.** `codigo`, `regla` y `errores` no son campos de `ProblemDetail`: se guardan en su mapa `properties`. Spring registra en su `ObjectMapper` un *mixin* de Jackson (`ProblemDetailJacksonMixin`) que vuelca ese mapa al mismo nivel que `status`, como pide el Anexo A.4. Un `ObjectMapper` creado con `new` no tiene ese mixin, y el resultado es otro JSON:

```json
{ "type": "...", "status": 401, "properties": { "codigo": "NO_AUTENTICADO" } }
```

Un cliente que lea `codigo` no lo encuentra, y la etapa 11 del plan (8.2: "el ProblemDetail es igual en los tres servicios") falla. El test `ProblemasTest.conUnObjectMapperSinConfigurarLasPropiedadesQuedanAnidadas` lo demuestra: con `new ObjectMapper()` no hay `codigo` en la raíz y aparece dentro de `properties`. Los demás tests de `ProblemasTest` usan `Jackson2ObjectMapperBuilder`, el mismo builder con el que Spring Boot arma el suyo, y comparan contra el JSON literal de A.4.

### Para C (Gateway): el 401 se escribe a mano con los mismos valores

El Gateway es WebFlux y no usa commons (plan 2.2), así que no tiene ni `Problemas` ni el manejador. Su `ServerAuthenticationEntryPoint` tiene que escribir el 401 a mano para que sea igual al de los servicios:

- `type`: `https://club-astronomico.local/errores/no-autenticado`
- `title`: `No autenticado`
- `status`: `401`
- `codigo`: `NO_AUTENTICADO`, **al mismo nivel que `status`**, no dentro de `properties`
- `instance`: la ruta del pedido
- `Content-Type: application/problem+json`

```json
{
  "type": "https://club-astronomico.local/errores/no-autenticado",
  "title": "No autenticado",
  "status": 401,
  "detail": "...",
  "instance": "/api/reservas",
  "codigo": "NO_AUTENTICADO"
}
```

Dónde están esos valores en `docs/decisiones/0002-errores-de-commons.md`:
- La base del `type` (`https://club-astronomico.local/errores/`) está en el encabezado de la columna `type` de la tabla **"Códigos genéricos"**.
- La fila **401** de esa tabla da el `codigo`, el `type` y el `title`.
- La sección **"Consecuencias"** dice que C replica este formato en el Gateway.

Si C arma el cuerpo con el `ProblemDetail` de Spring en vez de escribirlo como texto, vale lo mismo que para A: tiene que serializarlo con el `ObjectMapper` de Spring, no con `new ObjectMapper()`.

## 16. Relación con el enunciado

- **"JAR común usado por al menos 2 servicios"** (dominio v4, sección 12): club-commons se instala en el `.m2` con `mvn install` y los tres servicios lo declaran como dependencia, sin copiar código (dominio, sección 10).
- **"APIs REST con validación y errores coherentes"** (dominio, sección 12): 400, 403, 404, 409, 422 y 503 con el mismo ProblemDetail en los tres servicios; el 401 lo completa A con la misma clase.

## 17. Limitaciones y pendientes

- **Sin integrar.** Falta comprobar que ms-socios, ms-equipamiento y ms-observaciones compilan contra el JAR del `.m2` y que la autoconfiguración actúa (etapa 1 del plan 8.2: `./mvnw dependency:tree` muestra `club-commons` en cada uno).
- **403 a un anónimo.** Si un pedido sin token llegara hasta `@PreAuthorize`, el manejador respondería 403 y no 401. No pasa mientras la `SeguridadConfig` de cada servicio exija autenticación para todo lo no público (sección 15).
- **`ResponseStatusException`.** Si un servicio la lanza a mano, recibe el código genérico del estado (por ejemplo, un 404 queda como `RUTA_NO_ENCONTRADA`). Hay que usar las excepciones de commons.
- **503 del framework.** Un 503 que pone Spring (por ejemplo, un timeout de un pedido asíncrono) sale con `codigo` `ERROR_INTERNO` y `type` `servicio-no-disponible`. No hay pedidos asíncronos en el TPI.
- **Mensajes de validación.** Los de `errores` salen del idioma del pedido o de la JVM; para tenerlos siempre en español, cada DTO define `message` en sus anotaciones.
- **Dependencia de los starters.** Si un servicio no declarara `spring-boot-starter-oauth2-resource-server`, el manejador no cargaría (usa `AccessDeniedException`). Los tres lo declaran por el plan 2.1.
- **Versión.** Cualquier cambio en una firma pública obliga a subir la versión de commons (1.0.0 → 1.1.0) y a actualizar los tres `pom.xml`.
- **Resuelto en 1.0.1: el manejador no llegaba a los `@WebMvcTest`.** En 1.0.0, `ErroresAutoConfiguration` estaba registrada solo en `AutoConfiguration.imports`. `@WebMvcTest` no carga todas las autoconfiguraciones sino una lista fija, y la de commons no estaba en ella: en los tests de controller de los servicios, los 400, 403 y 404 salían con el formato de Spring y no con el de A.4, y cada test tenía que importarla a mano con `@ImportAutoConfiguration`. Desde 1.0.1 commons también la registra en `AutoConfigureWebMvc.imports` y llega sola (decisión 0004; prueba: `ManejadorEnWebMvcTest`).
- **Resuelto en 1.1.1: había 400 sin `errores`.** Lo encontró una revisión de integración. El 400 de un cuerpo que no se puede leer, el de un parámetro faltante o mal tipado y el de una franja inválida salían sin `errores`, y los de Spring tenían el `detail` en inglés. A.4 pide `errores` en el 400. Ahora `handleExceptionInternal` arma todo 400 del framework con `Problemas.validacion` (decisión 0022, punto 4; prueba: `ManejadorGlobalErroresTest`). Es un *patch* porque no cambia ninguna firma pública (0004).
- **Los otros 4xx del framework** (404 de ruta, 405, 415) siguen con el `detail` de Spring, en inglés. No lo pide ninguna fuente; queda anotado por si el equipo lo quiere uniforme.
- **Mejora propuesta por A: nombrar el campo de un cuerpo con un valor inválido.** Hoy un enum desconocido en el cuerpo (`"motivo": "OTRO"`) o una fecha que no se puede leer sale con `errores: []` (0022, punto 4). Se podría nombrar el campo sin exponer clases internas: si la causa de la `HttpMessageNotReadableException` es una `InvalidFormatException` de Jackson, su `getPath()` da los nombres de los campos (por ejemplo `motivo`), y se usaría el mensaje "No tiene el tipo esperado", como en el parámetro mal tipado. El código son unas pocas líneas en `erroresDe400`, pero no entró en la revisión de integración porque no queda dentro de commons:
  - cambia un ejemplo del contrato de A: `error-inasistencia-motivo-desconocido` de `docs/contratos/socios.md`, que con 1.1.1 dice `errores: []`;
  - deja en rojo dos tests de ms-socios, de A: `InasistenciaInternoControllerTest.errorInasistenciaMotivoDesconocido` y `unaFechaConFormatoInvalidoResponde400SinErrores`, que exigen la lista vacía;
  - revierte una parte que la 0022 decidió a propósito ("el cuerpo que no se puede leer no nombra el campo").
  
  Si el equipo lo acepta, va en un MR propio con una decisión nueva que precise la 0022, club-commons 1.1.2 (*patch*: no cambia ninguna firma pública, 0004) y A como revisora y autora de los cambios en su contrato y sus tests.
