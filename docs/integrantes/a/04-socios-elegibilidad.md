# 04 · Elegibilidad de los socios
Autora: Trinidad Sivoff (A) · MR: (pendiente) · Estado: en curso (secciones 1 a 4) · Decisiones que usa: 0002, 0004, 0011, 0012 (punto 5)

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
| Sin duplicar al reiniciar | Borrar y volver a insertar | `INSERT ... ON CONFLICT (id) DO NOTHING` (plan 2.1), como el `data.sql` de B. Los socios usan su `sub` como clave. Las habilitaciones y la suspensión llevan ids explícitos, y al final un `setval(pg_get_serial_sequence(...))` por tabla, para que el primer alta no choque con esos ids (plan 2.7). Un reinicio no pisa lo que haya cambiado (plan 8.2, etapa 4) |
| La suspensión de `socio.suspendido` | Renovar las fechas en cada arranque (`DO UPDATE`) | Desde `now()` hasta `now() + interval '30 days'` (plan 2.8), con `DO NOTHING`, como el resto. Las fechas quedan fijas desde la primera carga: si el volumen de PostgreSQL vive más de 30 días, el socio deja de estar suspendido hasta un `docker compose down -v` |
| En los tests | Que se cargue en todos, como en ms-equipamiento | **No se carga, salvo en el test que lo pide.** `src/test/resources/application.properties` tiene `spring.sql.init.mode=never`. Spring lee ese archivo y el `application.yml` de main, y si una clave está en los dos gana el `.properties`. Tiene que ser `.properties`: un `application.yml` en los tests taparía al de main entero. `DatosDePruebaTest` lo vuelve a activar con `@SpringBootTest(properties = "spring.sql.init.mode=always")`, así prueba el mismo mecanismo que usa el compose. Los demás tests arman sus propios datos y no dependen de los de prueba |

### 4.5 Pruebas

| Tema | Alternativas | Elegida y por qué |
|---|---|---|
| Valores | Probarlos por HTTP | `ElegibilidadServiceTest`, con los repositorios simulados y un `Clock` fijo: los siete ejemplos del contrato por su nombre y los bordes de la 0012 (el reloj en `desde` cuenta, en `hasta` no; varias vigentes; una futura y una vencida no cuentan) |
| Forma del JSON, códigos y orden | — | `@WebMvcTest` del controller con el servicio simulado y `jwt()` por rol (contrato, "Cómo se verifica"). Los 200 se comparan enteros; en los errores, solo las partes que son contrato (`status`, `type`, `title`, `codigo`, `instance`) |
| Repositorio | `@DataJpaTest` de cada consulta | No hay consultas propias: el repositorio solo tiene `findBySocioId`, que arma Spring Data. Lo que sí se prueba contra PostgreSQL es el `data.sql` completo, en `DatosDePruebaTest` |
| Criterio de aceptación del plan | — | `DatosDePruebaTest`: la elegibilidad de los seis socios con los datos reales del `data.sql`, por toda la aplicación |

Las secciones 5 a 17 se completan al terminar la tarea.

<!-- Pendiente para la sección 17: Consultar a B: si la reasignación (C.4) se ejecutara alguna vez dentro del pedido de un SOCIO, TokenInterceptor reenviaría su token y ms-socios respondería 403 por sub ajeno. Verificar que la reasignación solo corra desde el aviso de ms-equipamiento (token de servicio) o desde la reevaluación.
Pendiente para la sección 17: ON CONFLICT DO NOTHING conserva las filas modificadas, pero no las borradas. Si se borra la suspensión 1 (con el DELETE /api/socios/{id}/suspensiones/{sid} del MR de endpoints públicos), un reinicio la vuelve a crear con fechas nuevas. Corregir también la fila "Sin duplicar al reiniciar" de la sección 4.4 en el paso 7. -->
