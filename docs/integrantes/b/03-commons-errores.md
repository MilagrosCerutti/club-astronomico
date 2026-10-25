# 03 · club-commons 1.0.0: errores y FranjaHoraria
Autora: Milagros Cerutti (B) · MR: pendiente · Estado: en desarrollo (secciones 1–4; decisiones en `docs/decisiones/0002-errores-de-commons.md`)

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
| Constantes de códigos genéricos | Escribir `"VALIDACION"` en cada lugar | `CodigosError` con `VALIDACION`, `NO_AUTENTICADO`, `PROHIBIDO`, `SERVICIO_NO_DISPONIBLE` (A.4). Los códigos de 404, 409 y 422 son de cada servicio y no van acá |
| Detalle por campo del 400 | Un solo mensaje concatenado | `errores: [{campo, mensaje}]` (A.4) con un `record ErrorCampo(String campo, String mensaje)`, **ordenados por campo**: el validador no garantiza el orden y así la respuesta y los tests son siempre iguales |
| `type` y `title` | — | A.4 solo da el ejemplo del 422 (`https://club-astronomico.local/errores/regla-negocio`, "Regla de negocio violada"); el resto se fija en la decisión 0002, uno por categoría: `validacion` "Datos de entrada inválidos", `no-autenticado` "No autenticado", `prohibido` "Acceso prohibido", `no-encontrado` "Recurso no encontrado", `conflicto` "Conflicto con el estado actual", `regla-negocio` "Regla de negocio violada", `servicio-no-disponible` "Servicio no disponible", `error-interno` "Error interno". Las respuestas de los 404, 405 y 415 del framework usan `no-encontrado`, `metodo-no-permitido` y `tipo-no-soportado` |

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
| 400 de validación | Solo `MethodArgumentNotValidException` | Tres casos con el mismo formato `VALIDACION` y `errores`: `MethodArgumentNotValidException` (`@Valid @RequestBody`), `HandlerMethodValidationException` (restricciones en `@PathVariable` o `@RequestParam`, Spring 6.1+) y `ConstraintViolationException` (`@Validated`). JSON mal formado, parámetro faltante o de tipo incorrecto (por ejemplo un enum que no existe) también son 400 `VALIDACION`, sin lista por campo. `FranjaHorariaInvalidaException` (4.6) también es 400 `VALIDACION` |
| 403 de `AccessDeniedException` | Dejar que lo resuelva el `AccessDeniedHandler` de A | Cuando `@PreAuthorize` rechaza, la excepción se lanza **dentro** del controller, así que pasa primero por el manejador. Si hay un caso genérico (`Exception` → 500) la atraparía y el usuario vería un 500 en vez de un 403. Por eso el manejador la atiende explícitamente: 403 `PROHIBIDO`. El `AccessDeniedHandler` de A cubre los rechazos en el filtro, antes del controller |
| Otros errores del framework | Omitir `codigo` en los que A.4 no lista | **Siempre hay `codigo`** (decisión 0002): un genérico por estado. 404 de ruta inexistente → `RUTA_NO_ENCONTRADA`, 405 → `METODO_NO_PERMITIDO`, 415 → `TIPO_NO_SOPORTADO`. Se mantiene el estado que pone Spring. Así el cliente siempre puede decidir por `codigo` sin mirar el texto |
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

<!-- Secciones 5 a 14: se completan antes del MR -->

## 15. Integración con el resto

### Para A (`seguridad/`): inyectar el `ObjectMapper` de Spring, nunca `new ObjectMapper()`

El `AuthenticationEntryPoint` (401 `NO_AUTENTICADO`) y el `AccessDeniedHandler` (403 `PROHIBIDO`) de `seguridad/` escriben la respuesta a mano, porque corren en el filtro de Spring Security, antes de llegar a un controller. Para que salgan idénticos a los del manejador tienen que:

1. Armar el error con `Problemas.crear(HttpStatus.UNAUTHORIZED, CodigosError.NO_AUTENTICADO, detalle, request.getRequestURI())` (o `FORBIDDEN` y `PROHIBIDO`).
2. Escribirlo con el **`ObjectMapper` que configura Spring Boot, recibido por constructor**, con `Content-Type: application/problem+json`.

**Por qué no sirve `new ObjectMapper()`.** `codigo`, `regla` y `errores` no son campos de `ProblemDetail`: se guardan en su mapa `properties`. Spring registra en su `ObjectMapper` un *mixin* de Jackson (`ProblemDetailJacksonMixin`) que vuelca ese mapa al mismo nivel que `status`, como pide el Anexo A.4. Un `ObjectMapper` creado con `new` no tiene ese mixin, y el resultado es otro JSON:

```json
{ "type": "...", "status": 401, "properties": { "codigo": "NO_AUTENTICADO" } }
```

Un cliente que lea `codigo` no lo encuentra, y la etapa 11 del plan (8.2: "el ProblemDetail es igual en los tres servicios") falla. El test `ProblemasTest.conUnObjectMapperSinConfigurarLasPropiedadesQuedanAnidadas` lo demuestra: con `new ObjectMapper()` no hay `codigo` en la raíz y aparece dentro de `properties`. Los demás tests de `ProblemasTest` usan `Jackson2ObjectMapperBuilder`, el mismo builder con el que Spring Boot arma el suyo, y comparan contra el JSON literal de A.4.
