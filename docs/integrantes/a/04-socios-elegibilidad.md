# 04 · Elegibilidad de los socios
Autora: Trinidad Sivoff (A) · MR: (pendiente) · Estado: implementado y probado (74 tests y prueba de punta a punta con Docker Compose desde cero) · Decisiones que usa: 0002, 0004, 0011, 0012 (punto 5)

## 1. Objetivo funcional

Antes de confirmar una reserva, ms-observaciones tiene que saber si el socio puede reservar ese equipo. ms-socios responde esa pregunta con un solo pedido, la **elegibilidad**:

- si el socio está activo, si tiene la cuota al día y hasta cuándo está suspendido, si lo está;
- si tiene la habilitación que pide el equipo;
- cuántas reservas por semana le permite su categoría.

ms-socios informa los datos y ms-observaciones decide. La elegibilidad no responde 422.

Esta tarea es el primer MR del negocio de ms-socios. Agrega:

- las entidades `Socio`, `Habilitacion` y `Suspension`, con sus enums;
- `GET /internal/socios/{sub}/elegibilidad?habilitacion=X`, como está en `docs/contratos/socios.md`;
- el cupo semanal de cada categoría como parámetro (`socios.cupo.*`);
- el `data.sql` con los seis socios de prueba de la sección 2.8 del plan.

Las inasistencias y R4 (`POST /internal/socios/{sub}/inasistencias`) van en el MR siguiente.

## 2. Relación con el dominio

- **Proceso A, paso 4:** "ms-socios: informa si el socio está activo, con cuota al día y sin suspensión (R1), si tiene la habilitación que pide el equipo (R3)" y el cupo de su categoría (R2). Lo llama D. El token lo elige `TokenInterceptor` (B, `ms-observaciones/.../config/TokenInterceptor.java`), que `ClientesHttpConfig` engancha en el `RestClient` `clienteSocios`: en un GET, si el pedido actual tiene una persona autenticada (`JwtAuthenticationToken`), reenvía su JWT; si no, usa el token de `club-servicio` (plan 2.2). En el proceso A el pedido es del socio que reserva, así que va su token. Todavía no hay código que llame a `consultarElegibilidad`: hoy solo existe el `FakeSociosClient`, y el `SociosClient` real es otra tarea de A.
- **Proceso C, reasignación (plan C.4):** B consulta la elegibilidad del socio con la `habilitacionRequerida` de cada equipo candidato. Gana el primero con `habilitado: true`. El token lo elige el mismo `TokenInterceptor` y depende del pedido en el que corre la reasignación: si corre dentro de un pedido autenticado, el GET reenvía el token de quien hizo ese pedido; si no hay nadie autenticado, como en la reevaluación programada, usa el de `club-servicio`. ms-socios acepta SERVICIO e INSTRUCTOR, así que hoy no se rompe nada.
- **R1:** solo reservan los socios activos, con la cuota al día y sin suspensión vigente. ms-socios informa `activo`, `cuotaAlDia` y `suspendidoHasta`; ms-observaciones deduce R1 (`activo && cuotaAlDia && suspendidoHasta == null`). Un socio `INACTIVO` existe: responde 200 con `activo: false`, no 404.
- **R2:** ms-socios solo informa `cupoSemanal` según la categoría (1, 2 o 4, plan A.7). Las reservas de la semana las cuenta ms-observaciones.
- **R3:** cada equipo exige una habilitación, `BASICA` o `AVANZADA`. AVANZADA incluye a BASICA (plan A.2). Si no se pide ninguna, `habilitado` es `true` (A.3).
- **Suspensión vigente (decisión 0012, punto 5):** `desde ≤ ahora < hasta`, con el `Clock`. Si hay varias vigentes, vale la de fin más lejano; si no hay ninguna, `suspendidoHasta` es `null`.
- **Datos (dominio §4):** `Socio` (id = `sub` del JWT, nombre, categoría, estado, cuota al día), `Habilitacion` (socio, tipo, fecha) y `Suspension` (socio, desde, hasta).

## 3. Responsabilidad arquitectónica

- **Por qué A:** el plan 2.6 le da a A todo `ms-socios/`. La tabla de A en la sección 3 le asigna R1, R3, el cupo de R2 como parámetro y el endpoint interno de elegibilidad.
- **Por qué ms-socios:** es el dueño de la membresía, la cuota, la categoría, las habilitaciones y las suspensiones (dominio §3 y §4). Nadie más lee su esquema: los demás preguntan por API.
- **Por qué solo informa:** el contrato ("Qué NO hace ms-socios") deja las decisiones en ms-observaciones. ms-socios no conoce reservas ni equipos: la `habilitacion` que se pide la elige ms-observaciones con la `habilitacionRequerida` del equipo, y el 404 lo traduce ms-observaciones a 422 `R1_SOCIO_NO_HABILITADO` (A.4).
- **Lo que no le corresponde a esta tarea:**
  - `Inasistencia`, R4 y `POST /internal/socios/{sub}/inasistencias`: van en el MR siguiente;
  - los endpoints públicos de A.5 (ABM de socios, cuota, categoría, suspensiones manuales y habilitaciones);
  - el `SociosClient` real de ms-observaciones, que reemplaza al `FakeSociosClient` de D: es otra tarea de A;
  - el compose, `01-esquemas.sql` y `build-all.sh` (B), y el Gateway (C).

## 4. Decisiones de diseño

No hace falta una decisión nueva: lo que el contrato no fija lo resuelven la 0012 (punto 5, suspensión vigente), la 0011 (seguridad) y la 0004 (el manejador de errores de commons en los `@WebMvcTest`).

### 4.1 Entidades y paquetes

| Tema | Alternativas | Elegida y por qué |
|---|---|---|
| Paquetes | Todo en `socio/` | Un paquete por funcionalidad (plan 2.1): `socio/` (`Socio`, `CategoriaSocio`, `EstadoSocio`, `CupoProperties`), `habilitacion/`, `suspension/` y `elegibilidad/` (controller, servicio y `dto/`). La elegibilidad combina las otras tres, así que va en su propio paquete |
| Campos | Agregar los que van a hacer falta después (quién otorgó la habilitación, motivo de la suspensión) | Exactamente los del dominio §4: `Socio(id, nombre, categoria, estado, cuotaAlDia)`, `Habilitacion(id, socio, tipo, fecha)`, `Suspension(id, socio, desde, hasta)`. `ddl-auto: update` agrega las columnas nuevas, pero una columna `NOT NULL` sin valor por defecto falla si la tabla ya tiene filas. Por eso, lo que se sume más adelante tiene que aceptar `null` |
| Identificador del socio | `Long` autogenerado | `Socio.id` es el `sub` del JWT, un `String` (plan 2.1). Así el token y el socio se encuentran sin una tabla intermedia. `Habilitacion` y `Suspension` usan `Long` con `IDENTITY` |
| Relaciones | `@OneToMany` de `Socio` a sus habilitaciones y suspensiones | `@ManyToOne(fetch = LAZY)` de `Habilitacion` y `Suspension` hacia `Socio`, sin colecciones en `Socio`. Con `open-in-view: false`, recorrer una colección lazy fuera de una transacción falla. Con un repositorio por entidad (`findBySocioId`), el servicio pide exactamente lo que usa, y en los tests se reemplaza cada repositorio por un mock |
| Estilo | Lombok, setters | Constructor `protected` para JPA, un constructor con todos los datos y getters. Sin setters: todavía no hay endpoints que modifiquen. Igual que `Equipo` de ms-equipamiento. Sin Lombok, como en el documento 03 |
| Enums | Guardarlos como número | `CategoriaSocio` (`INICIAL`, `PLENO`, `INVESTIGADOR`), `EstadoSocio` (`ACTIVO`, `INACTIVO`) y `TipoHabilitacion` (`BASICA`, `AVANZADA`), con los valores de A.2, guardados como texto (`@Enumerated(EnumType.STRING)`, plan 2.1) |

### 4.2 Reglas

| Tema | Alternativas | Elegida y por qué |
|---|---|---|
| "AVANZADA incluye a BASICA" (A.2) | Un `if` en el servicio | `TipoHabilitacion.incluye(TipoHabilitacion pedida)`. `habilitado` es `true` si no se pide ninguna o si alguna habilitación del socio incluye la pedida. La regla queda en un solo lugar, con su propio test, y funciona aunque el socio tenga dos filas (por ejemplo, BASICA y después AVANZADA) |
| Suspensión vigente (0012, punto 5) | Una consulta en el repositorio (`desde <= :ahora and hasta > :ahora`) | `Suspension.getFranja()` devuelve la `FranjaHoraria` de commons, y `estaVigente(ahora)` es `getFranja().contiene(ahora)`. El servicio se queda con la `hasta` más lejana de las vigentes, o `null`. `FranjaHoraria` ya es el intervalo `[inicio, fin)` del plan 2.1, y el dominio §10 la pone en commons justamente para las suspensiones. El cálculo queda en Java: se prueba con un `Clock` fijo, sin base, y lo va a reusar la respuesta de las inasistencias, que según la 0012 usa el mismo criterio |
| "Ahora" | `Instant.now()` | `clock.instant()`, con el bean `Clock` del documento 03 (plan 2.1). Los tests lo fijan |
| Cupo de R2 | Una constante en el código, o un `Map` en el servicio | `@ConfigurationProperties("socios.cupo") record CupoProperties(int inicial, int pleno, int investigador)`, con `@Validated` y `@Positive` en cada valor, y un método `cupoDe(CategoriaSocio)`. Las claves y los valores son los de A.7 (1, 2, 4). Si falta una clave, la aplicación no arranca, en lugar de informar un cupo 0. Se registra con `@ConfigurationPropertiesScan`, como en ms-observaciones |

### 4.3 Endpoint

| Tema | Alternativas | Elegida y por qué |
|---|---|---|
| Ruta y parámetro | — | `GET /internal/socios/{sub}/elegibilidad`, con `@RequestParam(required = false) TipoHabilitacion habilitacion`, como dice el contrato |
| Permisos | Revisar el rol y el `sub` a mano en el controller | `@PreAuthorize("hasAnyRole('SERVICIO','INSTRUCTOR','COMISION') or (hasRole('SOCIO') and #sub == authentication.name)")`. El nombre de la autenticación es el `sub`, porque así lo arma el conversor de commons (0011, punto 3). El 403 sale antes de que el método empiece, así que no se consulta la base: un SOCIO recibe el mismo 403 si el `sub` ajeno existe y si no |
| Orden 401 → 400 → 403 → 404 | Controlar cada paso a mano | Sale del funcionamiento de Spring, sin código extra: el filtro de seguridad responde el 401; Spring convierte `habilitacion` al enum antes de llamar al método, y si no puede responde 400; `@PreAuthorize` se evalúa al llamar al método (403); el servicio busca al socio (404). Cada paso tiene su test |
| 404 | Una excepción propia de ms-socios | `RecursoNoEncontradoException("SOCIO_NO_ENCONTRADO", "No existe el socio " + sub)` de commons, con la constante en `ElegibilidadService`, igual que `EQUIPO_NO_ENCONTRADO` en `EquipoService` de B. El manejador global de commons arma el ProblemDetail |
| 400 | Un manejador propio para el texto | El de commons: el valor no se puede convertir a `TipoHabilitacion`, así que responde 400 `VALIDACION` sin `errores`, como dice el contrato. El `detail` no es contrato |
| Respuesta | Devolver la entidad | `record ElegibilidadDTO(socioId, activo, cuotaAlDia, suspendidoHasta, habilitado, categoria, cupoSemanal)`, con los campos de A.3 en ese orden. `suspendidoHasta` es un `Instant`: sale en ISO-8601 con `Z`, y como `null` cuando no hay suspensión |

### 4.4 Datos de prueba (`data.sql`)

| Tema | Alternativas | Elegida y por qué |
|---|---|---|
| Qué socios | Los cinco del criterio del plan 3 | Los **seis** con rol SOCIO de la sección 2.8, incluido `socio.inicial`, que el contrato usa en `elegibilidad-inicial-basica` y es el único con cupo 1. El "cinco" del criterio del plan 3 quedó desactualizado. Instructores, comisión y visitante no son socios |
| Nombres | Inventarlos | El `firstName` y el `lastName` de cada usuario del realm ("Socio Pleno", "Socio Inicial"...) |
| Sin duplicar al reiniciar | Borrar y volver a insertar | `INSERT ... ON CONFLICT (id) DO NOTHING` (plan 2.1), como el `data.sql` de B. Los socios usan su `sub` como clave. Las habilitaciones y la suspensión llevan ids explícitos, y al final un `setval(pg_get_serial_sequence(...))` por tabla, para que el primer alta no choque con esos ids (plan 2.7). Un reinicio no duplica filas y conserva las que se modificaron (plan 8.2, etapa 4). Las que se borraron, en cambio, vuelven: si se borra una fila con un id del `data.sql`, el próximo arranque la crea de nuevo (sección 17) |
| La suspensión de `socio.suspendido` | Renovar las fechas en cada arranque (`DO UPDATE`) | Desde `now()` hasta `now() + interval '30 days'` (plan 2.8), con `DO NOTHING`, como el resto. Las fechas quedan fijas desde la primera carga: si el volumen de PostgreSQL vive más de 30 días, el socio deja de estar suspendido hasta un `docker compose down -v` |
| En los tests | Que se cargue en todos, como en ms-equipamiento | **No se carga, salvo en el test que lo pide.** `src/test/resources/application.properties` tiene `spring.sql.init.mode=never`. Spring lee ese archivo y el `application.yml` de main, y si una clave está en los dos gana el `.properties`. Tiene que ser `.properties`: un `application.yml` en los tests taparía al de main entero. `DatosDePruebaTest` lo vuelve a activar con `@SpringBootTest(properties = "spring.sql.init.mode=always")`, así prueba el mismo mecanismo que usa el compose. Los demás tests arman sus propios datos y no dependen de los de prueba |

### 4.5 Pruebas

| Tema | Alternativas | Elegida y por qué |
|---|---|---|
| Valores | Probarlos por HTTP | `ElegibilidadServiceTest`, con los repositorios simulados y un `Clock` fijo: los siete ejemplos del contrato por su nombre y los bordes de la 0012 (el reloj en `desde` cuenta, en `hasta` no; varias vigentes; una futura y una vencida no cuentan) |
| Forma del JSON, códigos y orden | — | `@WebMvcTest` del controller con el servicio simulado y `jwt()` por rol (contrato, "Cómo se verifica"). Los 200 se comparan enteros; en los errores, solo las partes que son contrato (`status`, `type`, `title`, `codigo`, `instance`) |
| Repositorio | `@DataJpaTest` de cada consulta | No hay consultas propias: el repositorio solo tiene `findBySocioId`, que arma Spring Data. Lo que sí se prueba contra PostgreSQL es el `data.sql` completo, en `DatosDePruebaTest` |
| Criterio de aceptación del plan | — | `DatosDePruebaTest`: la elegibilidad de los seis socios con los datos reales del `data.sql`, por toda la aplicación |

## 5. Estructura de archivos

`…/` abrevia `ms-socios/src/main/java/ar/edu/utn/frc/club/socios/`; los tests van en el mismo paquete bajo `src/test/java/`.

| Archivo | Nuevo o modificado | Responsabilidad |
|---|---|---|
| `…/socio/CategoriaSocio.java`, `…/socio/EstadoSocio.java` | Nuevos | Enums de A.2 |
| `…/socio/Socio.java`, `…/socio/SocioRepository.java` | Nuevos | El socio (id = `sub`) y su repositorio |
| `…/socio/CupoProperties.java` | Nuevo | `socios.cupo.*` (A.7) y `cupoDe(categoria)` |
| `…/habilitacion/TipoHabilitacion.java` | Nuevo | Enum de A.2 con `incluye` (AVANZADA incluye a BASICA) |
| `…/habilitacion/Habilitacion.java`, `…/habilitacion/HabilitacionRepository.java` | Nuevos | Las habilitaciones de un socio y `findBySocioId` |
| `…/suspension/Suspension.java`, `…/suspension/SuspensionRepository.java` | Nuevos | Las suspensiones de un socio, `estaVigente` (0012, punto 5) y `findBySocioId` |
| `…/elegibilidad/ElegibilidadService.java` | Nuevo | Arma la elegibilidad; 404 `SOCIO_NO_ENCONTRADO` |
| `…/elegibilidad/ElegibilidadInternoController.java` | Nuevo | `GET /internal/socios/{sub}/elegibilidad` con su `@PreAuthorize` |
| `…/elegibilidad/dto/ElegibilidadDTO.java` | Nuevo | La respuesta de A.3 |
| `…/SociosApplication.java` | Modificado | `@ConfigurationPropertiesScan` |
| `src/main/resources/application.yml` | Modificado | Bloque `socios.cupo` y el comentario de `sql.init.mode` |
| `src/main/resources/data.sql` | Nuevo | Los seis socios de 2.8, sus habilitaciones y la suspensión de `socio.suspendido` |
| `src/test/resources/application.properties` | Nuevo | `spring.sql.init.mode=never`: el `data.sql` no corre en los tests |
| `src/test/.../Tokens.java` | Nuevo | Tokens armados a mano por rol, con los `sub` de 2.8 |
| `src/test/.../ArranqueTest.java` | Modificado | Tablas en el esquema `socios`, cupos leídos, `data.sql` sin cargar, Swagger con la elegibilidad |
| `src/test/.../DatosDePruebaTest.java` | Nuevo | La elegibilidad de los seis socios con el `data.sql` real |
| `src/test/.../socio/SocioTest.java`, `CupoPropertiesTest.java` | Nuevos | `estaActivo` y los cupos |
| `src/test/.../habilitacion/TipoHabilitacionTest.java` | Nuevo | `incluye` |
| `src/test/.../suspension/SuspensionTest.java` | Nuevo | Los bordes de `estaVigente` |
| `src/test/.../elegibilidad/ElegibilidadServiceTest.java` | Nuevo | Los valores, con `Clock` fijo |
| `src/test/.../elegibilidad/ElegibilidadInternoControllerTest.java` | Nuevo | El contrato del proveedor: JSON, códigos y orden |
| `docs/integrantes/a/04-socios-elegibilidad.md` | Nuevo | Este documento |

No se tocó ningún archivo de otra integrante.

## 6. Explicación del código

**`Socio`, `Habilitacion` y `Suspension`**
- Entidades JPA con constructor `protected` para JPA, un constructor con todos los datos y getters (sección 4.1).
- `Habilitacion` y `Suspension` apuntan a `Socio` con `@ManyToOne(fetch = LAZY, optional = false)` y `@JoinColumn(name = "socio_id")`: están en el mismo esquema, así que hay clave foránea real.
- `Socio.estaActivo()`: `estado == ACTIVO`.
- `Suspension`:
  - el constructor arma una `FranjaHoraria(desde, hasta)` de commons antes de guardar los datos, así que rechaza `desde >= hasta` o un valor `null` con `FranjaHorariaInvalidaException`, que el manejador de commons traduce a 400;
  - `estaVigente(ahora)` es `getFranja().contiene(ahora)`: `desde ≤ ahora < hasta` (0012, punto 5).

**`TipoHabilitacion.incluye(pedida)`**
- `this == AVANZADA || this == pedida`. AVANZADA alcanza para las dos; BASICA, solo para BASICA (A.2).

**`CupoProperties`**
- `record` con `@ConfigurationProperties("socios.cupo")`, `@Validated` y `@Positive` en los tres valores. Lo registra `@ConfigurationPropertiesScan`.
- `cupoDe(categoria)` es un `switch` sobre el enum: si algún día se agrega una categoría, el compilador avisa que falta su caso.
- La validación la hace Hibernate Validator, que llega con `spring-boot-starter-validation` (pom del documento 03).

**`ElegibilidadService.consultar(sub, habilitacion)`**
- `@Transactional(readOnly = true)`: con `open-in-view: false`, las tres consultas usan la misma conexión, y Hibernate no revisa cambios porque no hay nada que guardar.
- Pasos:
  1. busca al socio; si no existe, `RecursoNoEncontradoException("SOCIO_NO_ENCONTRADO", "No existe el socio " + sub)`;
  2. `suspendidoHasta`: de las suspensiones del socio, se queda con las vigentes en `clock.instant()` y devuelve la `hasta` más lejana, o `null`;
  3. `habilitado`: sin `habilitacion`, `true` y **no consulta la base**; si viene, alguna habilitación del socio tiene que cumplir `incluye(pedida)`;
  4. `activo` sale de `estaActivo()` y `cupoSemanal` de `cupos.cupoDe(categoria)`.
- No revisa permisos: cuando llega acá, el `@PreAuthorize` ya los controló.

**`ElegibilidadInternoController`**
- `GET /internal/socios/{sub}/elegibilidad`, con `@RequestParam(required = false) TipoHabilitacion habilitacion`.
- `@PreAuthorize("hasAnyRole('SERVICIO', 'INSTRUCTOR', 'COMISION') or (hasRole('SOCIO') and #sub == authentication.name)")`. `#sub` es el parámetro del método; Spring lo encuentra por nombre porque el pom padre de Spring Boot compila con `-parameters`.
- Solo delega en el servicio.

**`data.sql`**
- Tres `INSERT ... ON CONFLICT (id) DO NOTHING` (socios, habilitaciones y la suspensión) y dos `setval` (sección 9).

**`src/test/resources/application.properties`**
- Una sola línea, `spring.sql.init.mode=never`, con el comentario de por qué es `.properties` y no `.yml` (sección 4.4).

## 7. Flujo de ejecución

El Gateway no enruta `/internal/**`: el pedido llega desde ms-observaciones por la red interna.

```mermaid
sequenceDiagram
  participant O as ms-observaciones (SociosClient, con TokenInterceptor de B)
  participant F as Filtros de ms-socios
  participant C as ElegibilidadInternoController
  participant P as @PreAuthorize
  participant S as ElegibilidadService
  participant B as PostgreSQL (esquema socios)
  O->>F: GET /internal/socios/{sub}/elegibilidad?habilitacion=X (token del socio o de servicio)
  alt sin token o con token inválido
    F-->>O: 401 NO_AUTENTICADO (RespuestasSeguridad)
  else token válido
    F->>C: autenticado (nombre = sub, roles ROLE_*)
    alt habilitacion no es BASICA ni AVANZADA
      C-->>O: 400 VALIDACION (manejador de commons; Spring no pudo convertir el parámetro)
    else parámetro válido o ausente
      C->>P: llamar a consultar(sub, habilitacion)
      alt rol que no alcanza, o SOCIO con un sub ajeno
        P-->>O: 403 PROHIBIDO (manejador de commons; no se consulta la base)
      else autorizado
        P->>S: consultar(sub, habilitacion)
        S->>B: socio por id
        alt no existe
          S-->>O: 404 SOCIO_NO_ENCONTRADO (manejador de commons)
        else existe
          S->>B: suspensiones del socio (y habilitaciones, si se pidió una)
          S-->>O: 200 ElegibilidadDTO
        end
      end
    end
  end
```

El orden de las ramas es el del contrato (401 → 400 → 403 → 404) y no lo escribe ningún código propio: es el orden en que Spring hace cada cosa (sección 4.3).

## 8. Interacciones

- **ms-observaciones (consumidora):** hoy nadie llama a la elegibilidad. ms-observaciones tiene solo el `FakeSociosClient` de D, con los mismos seis socios y los mismos valores que el `data.sql`. El `SociosClient` real es otra tarea de A. El token lo va a elegir el `TokenInterceptor` de B (sección 2).
- **PostgreSQL:** se conecta como `socios_user` a la base `club`, esquema `socios`. Lee tres tablas.
- **Keycloak:** igual que en el documento 03. Baja las claves públicas por `jwk-set-uri` la primera vez que valida un token. No pide tokens.
- **Otros servicios:** ms-socios no llama a nadie.
- **Si falla la base:** la consulta lanza una excepción de acceso a datos y el manejador de commons responde 500 `ERROR_INTERNO`, con el detalle solo en el log. Ese caso no está probado (sección 13). Del lado de ms-observaciones, un 5xx de ms-socios termina en 503 `SERVICIO_NO_DISPONIBLE` (A.4), pero eso es del `SociosClient`.

## 9. Persistencia

Hibernate crea las tablas con `ddl-auto: update` en el esquema `socios` (lo comprueba `ArranqueTest`). Los nombres de las columnas salen de los campos, con guion bajo:

| Tabla | Columnas | Notas |
|---|---|---|
| `socio` | `id` (el `sub`), `nombre`, `categoria`, `estado`, `cuota_al_dia` | Enums como texto |
| `habilitacion` | `id` (identity), `socio_id`, `tipo`, `fecha` | Clave foránea a `socio` |
| `suspension` | `id` (identity), `socio_id`, `desde`, `hasta` | Clave foránea a `socio` |

- **Consultas:** solo las de Spring Data: `findById` del socio y `findBySocioId` de habilitaciones y suspensiones. La vigencia no se consulta en SQL: se calcula en Java (sección 4.2).
- **`data.sql`:**
  - seis socios, una habilitación por socio (ids 1 a 6) y la suspensión de `socio.suspendido` (id 1);
  - `ON CONFLICT (id) DO NOTHING` en los tres `INSERT`;
  - `setval(pg_get_serial_sequence(...), MAX(id))` para `habilitacion` y `suspension`. Después de la carga, las secuencias quedan en 6 y 1 (sección 13).
- **Los 30 días de la suspensión de prueba:** el `data.sql` usa `now() + interval '30 days'` (plan 2.8). La 0012 mide la suspensión como 30 × 24 h sobre los `Instant`. En PostgreSQL, sumar días depende de la zona horaria de la conexión; en UTC no hay cambios de horario, así que es lo mismo. Lo comprueban `DatosDePruebaTest` (`Duration.between(desde, hasta)` es 30 días) y la prueba de punta a punta (de `2026-11-02 02:32:00.615054+00` a `2026-12-02 02:32:00.615054+00`).

## 10. Validaciones y reglas

| Regla | Dónde | Qué hace |
|---|---|---|
| R1, "activo" | `Socio.estaActivo()` | `true` si el estado es `ACTIVO`. Un `INACTIVO` responde 200 con `activo: false` |
| R1, cuota al día | `Socio.isCuotaAlDia()` | El dato tal cual |
| R1, sin suspensión vigente | `Suspension.estaVigente` y `ElegibilidadService.suspendidoHasta` | `desde ≤ ahora < hasta`; la `hasta` más lejana de las vigentes, o `null` (0012, punto 5) |
| R2, cupo | `CupoProperties.cupoDe` | 1, 2 o 4 según la categoría. Las reservas las cuenta ms-observaciones |
| R3 | `TipoHabilitacion.incluye` y `ElegibilidadService.habilitado` | Sin habilitación pedida, `true`; si no, alguna del socio tiene que incluirla |
| Intervalo válido | Constructor de `Suspension` (con `FranjaHoraria`) | `desde` anterior a `hasta`, los dos presentes |
| Cupos configurados | `@Positive` en `CupoProperties` | Si falta una clave, la aplicación no arranca |
| `habilitacion` válida | Conversión de Spring del `@RequestParam` | Un valor que no es `BASICA` ni `AVANZADA` da 400 |
| Permisos | `@PreAuthorize` del controller | SERVICIO, INSTRUCTOR, COMISION, o SOCIO con su propio `sub` |

ms-socios no aplica R1 ni R3: informa los datos y ms-observaciones deduce la regla (A.3).

## 11. Manejo de errores

| Caso | Quién responde | HTTP y `codigo` |
|---|---|---|
| Sin token o con token inválido | `RespuestasSeguridad` (commons, 0011) | 401 `NO_AUTENTICADO` |
| `habilitacion` con un valor que no existe | Manejador global de commons (B) | 400 `VALIDACION`, sin `errores` |
| Rol que no alcanza, o SOCIO con un `sub` ajeno (exista o no) | Manejador global de commons, porque `@PreAuthorize` falla dentro del controller | 403 `PROHIBIDO` |
| `sub` que no es socio | `ElegibilidadService` lanza `RecursoNoEncontradoException`; responde el manejador de commons | 404 `SOCIO_NO_ENCONTRADO` |
| Error inesperado (por ejemplo, la base caída) | Manejador global de commons | 500 `ERROR_INTERNO` |

Los dos errores propios de este endpoint, tal como respondieron en la prueba de punta a punta (sección 13):

```json
{
  "type": "https://club-astronomico.local/errores/no-encontrado",
  "title": "Recurso no encontrado",
  "status": 404,
  "detail": "No existe el socio 66666666-6666-6666-6666-666666666666",
  "instance": "/internal/socios/66666666-6666-6666-6666-666666666666/elegibilidad",
  "codigo": "SOCIO_NO_ENCONTRADO"
}
```

```json
{
  "type": "https://club-astronomico.local/errores/validacion",
  "title": "Datos de entrada inválidos",
  "status": 400,
  "detail": "Failed to convert 'habilitacion' with value: 'EXPERTA'",
  "instance": "/internal/socios/22222222-2222-2222-2222-222222222222/elegibilidad",
  "codigo": "VALIDACION"
}
```

En los dos, `instance` es la ruta sin la query, como pide el contrato. El `detail` del 400 es el texto de Spring, en inglés. No es contrato, pero no coincide con el del ejemplo del contrato (sección 17).

## 12. Seguridad

- **Quién puede:** SERVICIO, INSTRUCTOR y COMISION, para cualquier `sub`; SOCIO, solo para el suyo (A.3). VISITANTE solo, no.
- **Propiedad sin consultar la base:** el `@PreAuthorize` compara `#sub` con `authentication.name`, que es el `sub` del token. Un SOCIO que pide otro `sub` recibe 403 antes de que se busque nada, así que recibe la misma respuesta si ese `sub` existe y si no. No puede averiguar qué socios hay (contrato, orden de los controles).
- **Zona de confianza:** el Gateway no enruta `/internal/**` (404, comprobado en la sección 13), y el puerto 8081 no se publica al host. Aun así, ms-socios exige un JWT válido (defensa en profundidad, dominio §9).
- **Tokens:** el de servicio trae solo SERVICIO (0007, punto 3; comprobado en la sección 13, fila 1). El de un socio trae SOCIO y VISITANTE: en `realm-club.json`, cada socio de prueba tiene `"realmRoles" : [ "SOCIO", "default-roles-club" ]`, y `default-roles-club` es un rol compuesto que contiene VISITANTE (0007, punto 2). En `realm_access.roles` aparecen además `offline_access`, `uma_authorization` y `default-roles-club`, que ningún `@PreAuthorize` usa (0007, punto 7).

## 13. Pruebas

**74 tests, todos en verde.** Se corren con `cd ms-socios && ./mvnw test` (en PowerShell, `.\mvnw.cmd test`). Docker tiene que estar corriendo, porque `ArranqueTest` y `DatosDePruebaTest` levantan PostgreSQL 17 con Testcontainers.

| Clase | Casos | Qué prueba |
|---|---|---|
| `ElegibilidadServiceTest` | 17 | Con los repositorios simulados y el `Clock` en `2026-11-01T12:00:00Z`. Los siete ejemplos del contrato por su nombre, comparando el DTO entero. Bordes de la 0012: con el reloj en `hasta`, `null`; un nanosegundo antes, suspendido; una futura no cuenta; con varias vigentes, la de fin más lejano; con una vencida, una vigente y una futura que termina más tarde, gana la vigente. R3: sin parámetro `true` sin consultar las habilitaciones; BASICA y AVANZADA juntas; solo AVANZADA alcanza para BASICA; sin habilitaciones, `false`. 404 con su código y su mensaje, sin consultar nada más |
| `ElegibilidadInternoControllerTest` | 15 | `@WebMvcTest` con `SeguridadConfig` y el servicio simulado. Los siete ejemplos de 200 con el JSON literal en modo estricto (`null` presente, el `Instant` con `Z`, los enums como texto); SERVICIO, INSTRUCTOR y COMISION consultan a otro socio. Errores, comparando solo las partes que son contrato: 401 sin token, y también con `EXPERTA`; 400 con `EXPERTA` y token de solo VISITANTE, sin `errores`; 403 de VISITANTE, de un SOCIO con otro `sub` y de un SOCIO con un `sub` que no es socio; 404. En el 401, el 400 y los 403, el servicio no se llama |
| `DatosDePruebaTest` | 11 | Con el `data.sql` real y la aplicación completa: los seis socios, `pleno` y `investigador` con AVANZADA, el instructor da 404; `suspendidoHasta` es la `hasta` de la base, y la suspensión dura 30 días; hay 6 socios y 1 suspensión; volver a ejecutar el `data.sql` no cambia ninguna cantidad ni las fechas; una habilitación nueva recibe un id mayor que 6 |
| `ArranqueTest` | 10 | Los 7 del documento 03, más: las tres tablas están en `socios` y no en `public`; los cupos se leen del `application.yml`; el `data.sql` no se cargó. El test de Swagger exige también la elegibilidad |
| `SuspensionTest` | 6 | Vigente en `desde`, no en `hasta`, sí un nanosegundo antes de `hasta`, no un nanosegundo antes de `desde`; `desde == hasta` y `desde > hasta` lanzan `FranjaHorariaInvalidaException` |
| `ConversorConectadoTest` | 4 | Sin cambios (documento 03) |
| `PingControllerTest` | 4 | Sin cambios (documento 03) |
| `CupoPropertiesTest` | 3 | `cupoDe` por categoría; con las tres claves arranca; si falta `socios.cupo.pleno`, no arranca, y la causa es un `BindValidationException` de `socios.cupo` en el campo `pleno` |
| `TipoHabilitacionTest` | 2 | AVANZADA incluye a las dos; BASICA incluye a BASICA y **no** a AVANZADA |
| `SocioTest` | 2 | `estaActivo` según el estado |

**Por qué `DatosDePruebaTest` y `ArranqueTest` no se pisan.** `PostgresDePrueba` crea el contenedor como un `@Bean` con `@ServiceConnection`, no como un campo `static`, así que cada contexto de Spring tiene el suyo. Los dos tests tienen configuración distinta (`DatosDePruebaTest` agrega `spring.sql.init.mode=always` y reemplaza el `Clock`), así que Spring les arma dos contextos.
- En la corrida completa, el log muestra dos veces `Container postgres:17 started`.
- Con `-Dsurefire.runOrder=reversealphabetical`, `DatosDePruebaTest` arrancó primero y cargó el `data.sql`, y `ArranqueTest` igual encontró la tabla `socio` vacía.

**El reloj de `DatosDePruebaTest` va una hora adelante** (`@TestBean`). La suspensión se carga con el `now()` de PostgreSQL, que corre en la VM de Docker. Si ese reloj fuera unos segundos adelantado respecto del de Windows, `desde` quedaría en el futuro y el test fallaría a veces. En el compose no pasa, porque los dos contenedores comparten la VM.

**Pruebas de que los tests detectan errores** (se rompió el `@PreAuthorize` a propósito, se corrió `ElegibilidadInternoControllerTest` y se volvió a dejar como estaba; `git diff` vacío):

| Qué se cambió | Qué falla |
|---|---|
| `... or (hasRole('SOCIO') and false)` | `elegibilidadPleno` y `elegibilidadPlenoAvanzada`: `Status expected:<200> but was:<403>`. El socio no puede ver ni su propio `sub` |
| `... or (hasRole('SOCIO'))`, sin comparar el `sub` | `unSocioQuePideOtroSubResponde403` y `unSocioQuePideUnSubQueNoEsSocioResponde403YNo404`: `Response status expected:<403> but was:<200>`. El socio ve los datos de otro |

En la segunda, el `sub` inexistente da 200 porque el servicio está simulado y devuelve `null`. En la aplicación real daría 404, que es justo lo que el contrato evita: revelaría qué `sub` existen.

**Prueba de punta a punta** (02/11/2026, sobre el commit del `data.sql`): `./scripts/build-all.sh` (`BUILD SUCCESS` en los cinco proyectos), `docker compose down -v` y `docker compose up --build -d --wait`. Los seis contenedores quedaron *healthy*.

| # | Pedido | Resultado |
|---|---|---|
| 1 | Token de `club-servicio` (client credentials, `localhost:8180`) | 200; `iss` `http://localhost:8180/realms/club`, `realm_access.roles` `["SERVICIO"]` |
| 2 | Dentro del contenedor, la elegibilidad de los seis socios con ese token | 200 en los seis, con los JSON de los ejemplos del contrato; `inicial?habilitacion=BASICA` con cupo 1 |
| 3 | `pleno?habilitacion=AVANZADA` / `investigador?habilitacion=AVANZADA` | `habilitado: false` / `true` |
| 4 | `socio.suspendido` | 200, `"suspendidoHasta":"2026-12-02T02:32:00.615054Z"`: la carga del `data.sql` más 30 días. Los microsegundos vienen del `now()` de PostgreSQL |
| 5 | El `sub` del instructor | 404 `SOCIO_NO_ENCONTRADO`, `application/problem+json` (sección 11) |
| 6 | `habilitacion=EXPERTA` | 400 `VALIDACION`, sin `errores`, `detail` en inglés (sección 11) |
| 7 | Por el Gateway, `http://localhost:8080/internal/socios/.../elegibilidad` con token | 404 (no enruta `/internal/**`). No es un ProblemDetail, como en el documento 03 |
| 8 | Filas, con `psql -U postgres` | `socio` 6, `habilitacion` 6, `suspension` 1; suspensión de `2026-11-02 02:32:00.615054+00` a `2026-12-02 02:32:00.615054+00`; secuencias en 6 y 1 |
| 9 | `docker compose restart ms-socios` y otra vez la fila 8 | Volvió a *healthy* sin errores en el log. Todo igual: 6, 6 y 1, las mismas fechas y las mismas secuencias. No duplica ni pisa (etapa 4) |

Las filas 2 a 6 se probaron con `docker compose exec ms-socios bash`, con el truco de `/dev/tcp` del documento 03, porque el 8081 no está publicado. Tomcat responde por partes (`Transfer-Encoding: chunked`), así que el cuerpo se lee después de la línea vacía. El compose no define `POSTGRES_USER`, así que el superusuario de `psql` es `postgres`, el de la imagen oficial.

**No probado:**
- **Un token real de SOCIO, INSTRUCTOR o COMISION contra la elegibilidad.** La prueba de punta a punta usó solo el de servicio. Los demás roles están probados con `jwt()` en el `@WebMvcTest`, y el conversor con un token con la forma de Keycloak en `ConversorConectadoTest`.
- **El `SociosClient` real de ms-observaciones** consumiendo este endpoint: todavía no existe.
- **`?habilitacion=` vacío:** Spring convierte un texto vacío en `null`, así que debería responder como si no viniera el parámetro. No hay test (sección 17).
- **`habilitacion` en minúsculas** (`basica`): la conversión de Spring distingue mayúsculas, así que debería dar 400. No hay test.
- **La base caída durante el pedido:** debería dar 500 `ERROR_INTERNO` del manejador de commons. No hay test.

## 14. Configuración

- **Dependencias:** ninguna nueva. `spring-boot-starter-validation` (Hibernate Validator) y `spring-boot-starter-data-jpa` ya estaban (documento 03).
- **Parámetros nuevos** (`application.yml`, A.7):

  ```yaml
  socios:
    cupo:
      inicial: 1
      pleno: 2
      investigador: 4
  ```

- **Variables de entorno, puerto y perfiles:** sin cambios (documento 03).
- **Datos de prueba:** `data.sql` se carga en cada arranque del compose; en los tests no, por `src/test/resources/application.properties`.
- **Comandos:**

  ```bash
  ./scripts/build-all.sh                  # empaqueta ms-socios con el data.sql
  cd ms-socios && ./mvnw test             # 74 tests (necesita Docker)
  docker compose up --build -d --wait     # carga los socios de prueba
  docker compose down -v                  # borra el volumen de PostgreSQL: los datos de TODOS los servicios y de Keycloak, no solo de ms-socios
                                          # al volver a levantar, cada data.sql se carga de nuevo (la suspensión, con fechas nuevas)
  ```

## 15. Integración con el resto

- **Ofrece:** `GET /internal/socios/{sub}/elegibilidad?habilitacion=X`, exactamente como en `docs/contratos/socios.md` (A.3). No cambia ningún contrato: la ruta, los campos, los enums, los códigos y las claves de A.7 son los del contrato.
- **Para B y D (consumidoras):**
  - el endpoint y los seis socios de prueba ya están en el compose;
  - el `FakeSociosClient` de D tiene los mismos socios y valores que el `data.sql`, así que reemplazarlo no debería cambiar resultados;
  - después de traer `develop`, corren `./scripts/build-all.sh` y `docker compose up --build`.
- **Consume:**
  - club-commons 1.1.0: `RecursoNoEncontradoException`, el manejador global de errores y `FranjaHoraria` (B), y `RespuestasSeguridad`, `RolesRealmConverter` y `Roles` (A);
  - el `Clock` y la `SeguridadConfig` del documento 03;
  - `01-esquemas.sql` y el compose (B).
- **No le corresponde:** `Inasistencia` y R4 (MR siguiente), los endpoints públicos de A.5, el `SociosClient` real (otra tarea de A), el `TokenInterceptor` y `ClientesHttpConfig` de ms-observaciones (B) y el Gateway (C).

## 16. Relación con el enunciado

Se cita la tabla "Requisito de la cátedra" del dominio v4, §12, que resume el enunciado preliminar de la cátedra (05/10/2026, que no está en el repositorio):

- **"Al menos 2 microservicios con responsabilidades coherentes, no CRUD sueltos":** ms-socios deja de ser un esqueleto. Tiene reglas propias: la suspensión vigente de la 0012, "AVANZADA incluye a BASICA" y el cupo por categoría.
- **"Colaboración real entre servicios":** la elegibilidad es la pieza de ms-socios que usa el proceso A (ms-observaciones consulta a ms-socios) y la reasignación del proceso C.
- **"Keycloak, OIDC, JWT, Spring Security y roles ... autorización por rol y por propiedad":** el `@PreAuthorize` combina los dos: por rol (SERVICIO, INSTRUCTOR, COMISION) y por propiedad (SOCIO con su `sub`). Las dos ramas tienen pruebas de mutación (sección 13).
- **"Trusted zone justificada":** `/internal/**` no se enruta en el Gateway (404 en la sección 13), y ms-socios igual exige el JWT.
- **"JAR común usado por al menos 2 servicios":** ms-socios usa de commons `FranjaHoraria`, el manejador de errores y las piezas de seguridad.
- **"Persistencia relacional con estrategia explicada":** tres tablas en el esquema `socios`, con claves foráneas solo dentro del esquema, y datos de prueba que sobreviven a un reinicio (sección 9).
- **"APIs REST con validación y errores coherentes":** 400, 401, 403 y 404 con ProblemDetail, en el orden del contrato y con su test.
- **"Documentación OpenAPI/Swagger":** el endpoint aparece en Swagger (`ArranqueTest`).
- **Criterio de aceptación de A en el plan 3:** "La elegibilidad responde bien para los cinco socios de prueba". Se cumple con los seis (`DatosDePruebaTest` y la sección 13, filas 2 a 6). La segunda parte del criterio, "la tercera inasistencia crea la suspensión", es del MR siguiente.

## 17. Limitaciones y pendientes

- **Consultar a B sobre la reasignación (C.4).** Si se ejecutara alguna vez dentro del pedido de un SOCIO, `TokenInterceptor` reenviaría su token, y ms-socios respondería 403 por `sub` ajeno al consultar a otro socio. Hay que verificar que la reasignación solo corra desde el aviso de ms-equipamiento (token de servicio) o desde la reevaluación.
- **El `data.sql` no conserva las filas borradas.** `ON CONFLICT DO NOTHING` conserva las filas modificadas, pero no las borradas: si se borra la suspensión 1 (con el `DELETE /api/socios/{id}/suspensiones/{sid}` del MR de endpoints públicos), un reinicio la vuelve a crear con fechas nuevas.
- **Las fechas de la suspensión de prueba quedan fijas** desde la primera carga. Si el volumen de PostgreSQL vive más de 30 días, `socio.suspendido` deja de estar suspendido hasta un `docker compose down -v`.
- **El `detail` del 400 está en inglés:** "Failed to convert 'habilitacion' with value: 'EXPERTA'", y el ejemplo del contrato dice "El parámetro habilitacion tiene un valor inválido". El texto lo arma el manejador de commons a partir del de Spring, y el `detail` no es contrato. Queda como observación para B: si el equipo quiere el texto en español, va en commons, no en cada servicio.
- **`?habilitacion=` vacío** debería responder 200 con `habilitado: true`, como si no viniera. El contrato no lo menciona y no hay test. Si el equipo quiere que sea 400, es un cambio de contrato, con B y D.
- **Habilitaciones repetidas:** si un socio puede tener dos filas del mismo tipo se decide con `POST /api/habilitaciones`. La elegibilidad funciona igual en los dos casos.
- **`suspendidoHasta` es privado de `ElegibilidadService`.** La respuesta de las inasistencias usa el mismo criterio (0012, punto 5). En el MR siguiente se decide dónde va el cálculo compartido.
- **El criterio del plan 3 dice "cinco socios" y son seis.** Corregir el plan es aparte de este MR.
- **Un test nuevo con la misma configuración que `DatosDePruebaTest`** compartiría su contenedor, con el `data.sql` ya cargado (sección 13).
