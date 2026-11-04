# 07 · SociosClient real en ms-observaciones
Autora: Trinidad Sivoff (A) · MR: (pendiente) · Estado: implementado y probado (967 tests de ms-observaciones en verde) · Decisiones que usa: 0005, 0006, 0013, 0014, 0015, 0018 y 0021 · Menciona: 0019

## 1. Objetivo funcional

ms-observaciones necesita a ms-socios en cuatro momentos: al reservar y al modificar (R1, R2 y R3), al cancelar tarde (R15, inasistencia), al cerrar una sesión sin asistencia (R4) y al buscar un equipo equivalente en la reasignación (proceso C, paso 6; plan, Anexo C.4). Hasta ahora `SociosClient` solo tenía `FakeSociosClient`: sin el perfil `fake`, como en el compose, esas llamadas fallaban por falta de bean (500).

Esta tarea:

- escribe el `SociosClient` real, que llama a los dos endpoints internos de ms-socios por HTTP, con reintentos, circuit breaker y el token que corresponde;
- traduce las fallas igual que `EquipamientoClient` de B: un 404 es "ese socio no existe", una caída es 503 y otro 4xx es un error nuestro;
- quita los tres `@Lazy` que esperaban esta implementación y los dos tests temporales que probaban su ausencia;
- deja el fake con `@Profile("fake")` (decisión 0021).

## 2. Relación con el dominio

- **R1, R2 y R3 (dominio §5):** `consultarElegibilidad` trae lo que ms-observaciones necesita para decidir: `activo`, `cuotaAlDia` y `suspendidoHasta` (R1), `cupoSemanal` (R2) y `habilitado` (R3). La decisión la toma D en `ReservaService`; ms-socios no responde 422 (`docs/contratos/socios.md`, "Qué NO hace ms-socios").
- **R4:** `registrarInasistencia` le avisa a ms-socios de una inasistencia; ms-socios cuenta la ventana y suspende (decisiones 0012 y 0016).
- **R15:** cancelar con menos de 3 h de anticipación cuenta como inasistencia, salvo que la reserva tenga CLIMA_DESFAVORABLE o esté en REACOMODO_PENDIENTE. D la registra con `CANCELACION_TARDIA`.
- **Proceso C, paso 6 (dominio), y Anexo C.4 (plan):** el equivalente tiene que ser "compatible con la habilitación del socio, que confirma ms-socios". La reasignación pide la elegibilidad con la `habilitacionRequerida` de cada candidato.
- **Fallas (dominio §8):** si ms-socios no responde, cada llamadora decide: 503 al reservar o al cerrar, REACOMODO_PENDIENTE en la reasignación.

## 3. Responsabilidad arquitectónica

- **Por qué A:** A.6 nombra a A proveedora de `SociosClient`, y el paquete `cliente/socios` es de A desde el esqueleto (decisión 0005, Consecuencias).
- **Lo que no le corresponde a esta tarea:**
  - los `RestClient`, los timeouts, el interceptor de token y `clientes.yml` (B, decisión 0006): el cliente los usa sin tocarlos;
  - qué hace cada llamadora con el 404 o con el 503 (D y B, decisiones 0013, 0014, 0015 y 0018);
  - los endpoints de ms-socios (documentos 04 y 05 de A).

## 4. Decisiones de diseño

Lo que el plan no define está en las decisiones 0006 (B), 0013 (D) y 0021.

### 4.1 Estructura

| Tema | Alternativas | Elegida y por qué |
|---|---|---|
| Una clase o dos | Una sola con `fallbackMethod` | **Dos, como B:** `SociosHttp` hace las llamadas con `@Retry` y `@CircuitBreaker`, y `SociosClientImpl` traduce. Las anotaciones funcionan con un proxy de Spring, y una llamada dentro de la misma clase no pasa por él (0006, punto 6) |
| Dónde se traduce el 404 | Adentro de `SociosHttp` | **Afuera, en `SociosClientImpl`.** `clientes.yml` ignora `HttpClientErrorException`, no `SocioNoEncontradoException`: traducida adentro, se reintentaría 4 veces y contaría para abrir el circuito (0013, punto 5; mutación M2) |
| `SocioNoEncontradoException` | Crearla en esta tarea | **Se reutiliza:** la creó D en el MR !22 con el OK de A (0014, punto 5). Hereda de `RecursoNoEncontradoException`, que es lo que atrapa `ReservaService` |
| Leer la respuesta | Un `ElegibilidadDTO` aparte y mapeo a mano | **Directo en `Elegibilidad`:** A.6 la define con los mismos campos que el `ElegibilidadDTO` de A.3. Es lo mismo que hace B con `Equipo` |
| Cuerpo del POST | Un `Map` | `record InasistenciaDTO(reservaId, fecha, motivo)` en `cliente/socios/dto`, como `HorasDTO` de B |
| Respuesta del POST | Leer `inasistenciasEnVentana` | **Se descarta** (`toBodilessEntity()`): A.6 devuelve `void` y el contrato dice que es informativa |

### 4.2 Errores

| Lo que pasó | Qué lanza | HTTP final |
|---|---|---|
| 404 en cualquiera de los dos endpoints | `SocioNoEncontradoException(socioId)` | 404, o lo que decida la llamadora (sección 11) |
| Timeout, conexión rechazada, 5xx, circuito abierto, sin token de servicio, o un 2xx con un JSON que no se puede leer | `ServicioNoDisponibleException` | 503 |
| Otro 4xx (400, 401, 403) | La `HttpClientErrorException` original | 500 `ERROR_INTERNO`: es un error nuestro, y reintentar no lo arregla (0006, punto 5) |

**El código del 404 no se mira.** Las dos rutas llevan el `sub`, así que un 404 siempre significa "ese socio no existe". B hace lo mismo con los equipos.

### 4.3 La habilitación opcional

`queryParamIfPresent`: sin habilitación, el parámetro no viaja, y la URL es la de A.3, donde `habilitacion` es opcional (ejemplo `elegibilidad-pleno`, sin parámetro). Con `queryParam` común, la URL saldría `…/elegibilidad?habilitacion`, con el parámetro vacío, que no es la del contrato. El test lo detecta porque compara la URL exacta (mutación M3). Qué respondería ms-socios no está probado: el endpoint recibe `@RequestParam(required = false) TipoHabilitacion`, ningún test de ms-socios prueba el parámetro vacío, y lo más probable es que Spring lo convierta en `null` y responda como sin parámetro.

### 4.4 Cómo viaja la fecha

`ClientesHttpConfig.clienteSocios` recibe el `RestClient.Builder` de Spring Boot, que trae los conversores de Jackson de Spring Boot. Con ellos, un `Instant` se escribe como texto ISO-8601 (`"2026-11-15T02:00:00Z"`), que es lo que pide el contrato. Con `RestClient.builder()` sin configurar, saldría como número (`1.794708E9`, mutación M9). Ningún `.yml` de ms-observaciones cambia `spring.jackson.*`.

**Por eso el test arma el cliente con el builder de Spring Boot,** y no con `RestClient.builder()` como `EquipamientoClientImplTest` (B no tiene fechas en sus cuerpos). Además, el test no declara ningún `RestClient.Builder` propio: si lo hiciera, Spring Boot no crearía el suyo (`@ConditionalOnMissingBean`), y el test usaría un builder distinto del real. El builder se configura en el constructor de la clase de prueba, y el gestor de tokens es un `@MockitoBean`.

### 4.5 Perfiles, fake y `@Lazy`

| Tema | Alternativas | Elegida y por qué |
|---|---|---|
| Fake | Borrarlo, como dice la 0005 | **Se queda con `@Profile("fake")`,** y la real lleva `@Profile("!fake")` (decisión 0021). Nueve clases de test de D y B arrancan con el perfil `fake` (mutación M10) |
| `@Lazy` en `ReservaService`, `CierreSesionService` y `SelectorEquivalente` | Dejarlos | **Se quitan los tres**, con sus `TODO` (0013, 0015 y 0018). En ms-observaciones ya no queda ningún `@Lazy`. Sin él, si falta el bean, el servicio no arranca, y el error se ve enseguida (mutaciones M7 y M8) |

## 5. Estructura de archivos

`…/` abrevia `ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/`; los tests van en el mismo paquete bajo `src/test/java/`.

| Archivo | Nuevo o modificado | Responsabilidad |
|---|---|---|
| `…/cliente/socios/SociosHttp.java` | Nuevo | Las dos llamadas HTTP, con `@Retry` y `@CircuitBreaker` de la instancia `socios` |
| `…/cliente/socios/SociosClientImpl.java` | Nuevo | `SociosClient` real: traduce lo que queda después de los reintentos |
| `…/cliente/socios/dto/InasistenciaDTO.java` | Nuevo | Cuerpo del POST de inasistencias |
| `…/cliente/socios/SociosClient.java` | Modificado | Javadoc: qué hace cada llamadora ante un 404 |
| `…/cliente/socios/FakeSociosClient.java` | Modificado | Javadoc: ya no dice que se borra (0021) |
| `…/reserva/ReservaService.java` (D) | Modificado | Sin `@Lazy` ni `TODO` en `SociosClient` |
| `…/cierre/CierreSesionService.java` (B) | Modificado | Sin `@Lazy` ni `TODO` en `SociosClient` |
| `…/reasignacion/SelectorEquivalente.java` (B) | Modificado | Sin `@Lazy` ni `TODO` en `SociosClient` |
| `src/test/.../cliente/socios/SociosClientImplTest.java` | Nuevo | El cliente real contra un ms-socios simulado |
| `src/test/.../cierre/CierreConSociosClientRealTest.java` (B) | Renombrado y modificado | Antes `CierreSinSociosClientTest`: el cierre con el cliente real (sección 13) |
| `src/test/.../reasignacion/EventoSinBeansDeATest.java` (B) | Borrado | Probaba la falta de `SociosClient` (0018, punto 3) |
| `src/test/.../ArranqueTest.java` (D) | Modificado | Una línea: un `SociosClientImpl` sin el perfil `fake`; un comentario |
| `src/test/.../PerfilFakeTest.java` (D) | Modificado | Un comentario que hablaba de los proxies de `@Lazy` |
| `docs/decisiones/0021-socios-client-fake.md` | Nuevo | El fake se mantiene (propuesta) |
| `docs/decisiones/0005-esqueleto-ms-observaciones.md` (D) | Modificado | Nota: punto 6 y Consecuencias modificados por la 0006, la 0008, la 0019 y la 0021 |
| `docs/contratos/socios.md` | Modificado | Qué hace cada consumidora ante un 404 |
| `docs/contratos/interfaces-observaciones.md` (D) | Modificado | Notas "Modificado por la decisión 0021", "Adiciones (decisión 0021)" y la 0018 como aceptada (pedido de B) |
| `docs/integrantes/a/07-obs-socios-client.md` | Nuevo | Este documento |

Los archivos de D y B se tocan por lo que dicen las decisiones 0013 (punto 1), 0015 (punto 4) y 0018 (punto 3): los `@Lazy`, sus `TODO`, la línea de `ArranqueTest` y los dos tests temporales. D y B son revisoras obligatorias del MR.

## 6. Explicación del código

**`SociosHttp`** (`@Component`, `@Profile("!fake")`)
- Recibe el `RestClient clienteSocios` de `ClientesHttpConfig`, que ya trae URL base, timeouts de 3 s e interceptor de token.
- `consultarElegibilidad(socioId, habilitacion)`: `GET /internal/socios/{sub}/elegibilidad`, con `?habilitacion=` solo si no es `null`. Lee el cuerpo como `Elegibilidad`.
- `registrarInasistencia(socioId, reservaId, fecha, motivo)`: `POST /internal/socios/{sub}/inasistencias` con un `InasistenciaDTO`. Descarta la respuesta.
- Los dos llevan `@Retry(name = "socios")` y `@CircuitBreaker(name = "socios")`. Las excepciones de `RestClient` salen sin traducir.

**`SociosClientImpl`** (`@Component`, `@Profile("!fake")`)
- Cada método llama a `SociosHttp` dentro de `traducir(socioId, llamada)`.
- `traducir`: `HttpClientErrorException` con 404 → `SocioNoEncontradoException`; con otro código, la misma excepción. `RestClientException`, `CallNotPermittedException` u `OAuth2AuthorizationException` → `ServicioNoDisponibleException("ms-socios no está disponible", causa)`.
- El `catch` de `HttpClientErrorException` va primero, porque es una subclase de `RestClientException`.

## 7. Flujo de ejecución

Elegibilidad al reservar, con ms-socios caído las dos primeras veces:

```mermaid
sequenceDiagram
  participant R as ReservaService (D)
  participant C as SociosClientImpl
  participant H as SociosHttp (proxy con Retry y CircuitBreaker)
  participant T as TokenInterceptor (B)
  participant S as ms-socios
  R->>C: consultarElegibilidad(sub, BASICA)
  C->>H: consultarElegibilidad(sub, BASICA)
  loop hasta 4 intentos (esperas de 0,5 s, 1 s y 2 s)
    H->>T: GET /internal/socios/{sub}/elegibilidad?habilitacion=BASICA
    T->>S: con el JWT del socio (GET con persona)
    S-->>H: 503 en los dos primeros, 200 en el tercero
  end
  H-->>C: Elegibilidad
  C-->>R: Elegibilidad → R1, R3 y R2
```

Un 404, en cambio, no se reintenta:

```mermaid
sequenceDiagram
  participant L as Llamadora
  participant C as SociosClientImpl
  participant H as SociosHttp
  participant S as ms-socios
  L->>C: registrarInasistencia(sub, 42, inicio, NO_ASISTIO)
  C->>H: registrarInasistencia(...)
  H->>S: POST /internal/socios/{sub}/inasistencias (token de servicio)
  S-->>H: 404 SOCIO_NO_ENCONTRADO
  H-->>C: HttpClientErrorException (ignorada por el retry y el circuito)
  C-->>L: SocioNoEncontradoException
```

## 8. Interacciones

- **ms-socios:** los dos endpoints internos de A.3, por la red interna (`clientes.socios.url`, `http://ms-socios:8081`).
- **Keycloak:** solo a través del interceptor de B, para el token de `club-servicio` de los POST y de los GET sin persona.
- **ms-observaciones, por dentro:** lo usan `ReservaService` (D) para crear, modificar y cancelar; `CierreSesionService` (B) para cerrar; y `SelectorEquivalente` (B) para reasignar. Los tres, ahora sin `@Lazy`.
- **Peor caso de espera antes del 503:** el mismo que el de `EquipamientoClient`, porque usa la misma configuración: 27,5 s con el token guardado, unos 3,5 s si el contenedor está detenido (decisión 0006, Consecuencias).

## 9. Persistencia

No aplica: el cliente no guarda nada. Quien lo llama decide si guarda; en el cierre y en la cancelación, si ms-socios falla, la reserva queda como estaba.

## 10. Validaciones y reglas

El cliente no valida reglas del dominio: trae los datos y las llamadoras deciden.

| Regla | Dónde | Cuándo rechaza, tal como está en el código |
|---|---|---|
| R1 | `ReservaService.controlarSocio` (D) | `!elegibilidad.activo() \|\| !elegibilidad.cuotaAlDia() \|\| elegibilidad.suspendidoHasta() != null` → 422 `R1_SOCIO_NO_HABILITADO` |
| R3 | `ReservaService.controlarSocio` (D) | `!elegibilidad.habilitado()` → 422 `R3_SIN_HABILITACION` |
| R2 | `ReservaService.controlarSocio` (D) | `activas >= elegibilidad.cupoSemanal()`, con `activas` = las reservas activas del socio en la semana que contiene el inicio (`SemanaCupo.semanaQueContiene`), sin contar la que se modifica → 422 `R2_CUPO_AGOTADO` |
| Habilitación del equivalente (proceso C, paso 6; Anexo C.4) | `SelectorEquivalente.socioHabilitado` (B) | Sirve si `socios.consultarElegibilidad(reserva.getSocioId(), candidato.habilitacionRequerida()).habilitado()` |
| R4 | ms-socios (A) | Con las inasistencias que manda el cliente: el cierre sin asistencia (`NO_ASISTIO`) y la cancelación tardía de R15 (`CANCELACION_TARDIA`) |

El orden es R1, R3 y R2, como dice el Javadoc de `controlarSocio`: "En el orden del proceso A: R1, R3 y R2, así cada error indica la primera regla que falla".

## 11. Manejo de errores

La tabla de la sección 4.2 dice qué lanza el cliente. Qué hace cada llamadora con el 404 (`SociosClient`, Javadoc, y `docs/contratos/socios.md`):

| Llamadora | Ante el 404 | Decisión |
|---|---|---|
| `ReservaService`, al crear o modificar | 422 `R1_SOCIO_NO_HABILITADO` | 0013, punto 5 |
| `ReservaService`, al cancelar | 404; la reserva no se cancela | 0014, punto 5 |
| `CierreSesionService` | 404; no se guarda nada | 0015, punto 7 |
| `SelectorEquivalente` | La reserva queda en REACOMODO_PENDIENTE, como ante cualquier falla | 0018, punto 4 |

**Casos que se tratan igual que en `EquipamientoClient`, revisados contra el código de B:**
- **Sin token de servicio (Keycloak caído):** la `OAuth2AuthorizationException` sale adentro de `SociosHttp`, porque el interceptor pide el token durante la llamada. Por eso se reintenta y **cuenta para abrir el circuito `socios`, aunque ms-socios esté bien**. Si se abre, durante 30 s también se rechazan los GET de elegibilidad que llevan el JWT de la persona y no necesitan a Keycloak. B tiene el mismo comportamiento en `equipamiento`, y la decisión 0006 (punto 9) lo da por bueno.
- **Un 2xx con un JSON que no se puede leer** (por ejemplo, un `categoria` desconocido): `RestClient` lo envuelve en una `RestClientException`. Se reintenta, cuenta para el circuito y termina en 503. B lo trata igual. Ni B ni este cliente lo prueban con un test.

## 12. Seguridad

- **Token por método HTTP** (`TokenInterceptor`, decisión 0006, punto 2): la elegibilidad es GET y lleva el JWT de la persona si hay una en el pedido (al reservar), o el de `club-servicio` si no hay (la reasignación desde un evento o la reevaluación). La inasistencia es POST y lleva siempre el de `club-servicio`. `SociosClientImplTest` comprueba que el POST lleva el token de servicio.
- **Los roles los controla ms-socios** (A.3): SOCIO solo puede pedir su propia elegibilidad, y las inasistencias exigen SERVICIO. Un 403 de ms-socios es un error nuestro y termina en 500.

## 13. Pruebas

**967 tests de ms-observaciones, todos en verde** (`cd ms-observaciones && ./mvnw clean test`). Docker tiene que estar corriendo: los tests de persistencia levantan PostgreSQL 17 con Testcontainers.

| Clase | Casos | Qué prueba |
|---|---|---|
| `SociosClientImplTest` | 17 | Cliente real contra un ms-socios simulado (`MockRestServiceServer`), con Resilience4j activo y la configuración de `clientes.yml`; solo se acorta la espera entre intentos. Cada test nombra el ejemplo de `docs/contratos/socios.md` que usa. Lectura: `elegibilidad-pleno` (sin parámetro), `-pleno-avanzada` (`habilitado` en false), `-suspendido` (`suspendidoHasta` como `Instant`), `-inactivo` (200 con `activo` en false). Envío: `inasistencia-pedido`, comparado en modo estricto, con la fecha ISO y el token de servicio, con 201 y con 200. 404 en un solo intento en los dos endpoints. 503 y timeout con 4 intentos; recuperación en el tercer intento; sin token de servicio, 503. 400 y 403 en un solo intento y sin traducir. Circuito abierto sin llamar; diez 404 no lo abren; las caídas sí |
| `CierreConSociosClientRealTest` (B) | 3 | Sin el perfil `fake`, con el cliente real, el controller y PostgreSQL. Se simula `SociosHttp`, así que no hay reintentos y la traducción es la real. Con `asistio: false`: 404 → 404 `SOCIO_NO_ENCONTRADO` y la reserva sigue CONFIRMADA con `asistio` en null; caída → 503 y sin cambios; en los dos se verifica la llamada. Con `asistio: true`: FINALIZADA, y `SociosHttp` no se toca. Reemplaza a `CierreSinSociosClientTest`, cuyo test del 500 ya no tenía sentido. B confirmó que `CierreSesionPersistenciaTest` prueba el mismo 404 con `FakeSociosClient` |
| `ArranqueTest` (D) | 19 | Sin cambios de cantidad. `sinPerfilFakeNoHayNingunFake` exige un `SociosClientImpl` |

**Pruebas de mutación.** Se rompió el código a propósito, de a una mutación, y se corrió la suite completa con `./mvnw clean test` (967 tests). Después de deshacer cada una, `git diff --exit-code` salió sin cambios.

| # | Mutación | Archivo | Qué falla |
|---|---|---|---|
| M1 | El 404 no se traduce (se relanza la `HttpClientErrorException`) | `SociosClientImpl` | 4: los dos tests de 404 y `diezSociosInexistentesNoAbrenElCircuito` de `SociosClientImplTest`, y `CierreConSociosClientRealTest.conAsistioFalseYSocioInexistenteEs404YNoGuardaNada` ("expected 404 but was 500") |
| M2 | El 404 se traduce adentro de `SociosHttp` | `SociosHttp` | 3 de `SociosClientImplTest`: los dos de 404 y `diezSociosInexistentes…`, con "No further requests expected" (hubo un segundo intento) |
| M3 | `queryParam` en lugar de `queryParamIfPresent` | `SociosHttp` | 8 de `SociosClientImplTest`, todos los que llaman sin habilitación: la URL sale con `?habilitacion` vacío |
| M4 | Sin `OAuth2AuthorizationException` en el `catch` | `SociosClientImpl` | 1: `sinTokenDeServicioEsServicioNoDisponible` (ver la nota) |
| M5 | Sin `@Retry` en `consultarElegibilidad` | `SociosHttp` | 3: `un503SeReintentaCuatroVeces…` (lo detecta la verificación del `@AfterEach`: "Further request(s) expected"), `unaCaidaQueSeRecuperaEnElTercerIntentoNoEsError` y `lasCaidasAbrenElCircuito` |
| M6 | Sin `@CircuitBreaker` en `consultarElegibilidad` | `SociosHttp` | 2: `conElCircuitoAbiertoEsServicioNoDisponibleSinLlamar` y `lasCaidasAbrenElCircuito` |
| M7 | Sin `@Component` en `SociosClientImpl` | `SociosClientImpl` | 27 errores en las 4 clases con contexto completo sin el perfil `fake`: `ArranqueTest` (19), `CierreConSociosClientRealTest` (3), `PerfilDemoTest` (3) y `CatalogoPersistenciaTest` (2). En el log, 30 veces "No qualifying bean of type '…SociosClient'" (2 en la corrida verde) |
| M8 | `@Lazy` otra vez en `SociosClient` | `ReservaService` (D) | Ninguno: 967 en verde (ver la nota) |
| M9 | El test arma el cliente con `RestClient.builder()` | `SociosClientImplTest` | 1: `registrarInasistenciaMandaElCuerpoDelContratoConLaFechaIso`, "Expected: 2026-11-15T02:00:00Z, got: 1.794708E9" |
| M10 | Sin `@Profile("!fake")` en `SociosClientImpl` y `SociosHttp` | los dos | 95 errores en exactamente las 9 clases que arrancan con el perfil `fake`, con "expected single matching bean but found 2: fakeSociosClient,sociosClientImpl". Sin el perfil `fake`, nada cambia |

**Notas sobre las mutaciones:**
- **M7 y M8 van juntas,** como la M4 y la M5 del documento 06. Ningún test puede detectar que alguien vuelva a poner el `@Lazy`: si el bean existe, `@Lazy` solo inyecta un proxy que lo busca en la primera llamada. Lo que se gana al quitarlo se ve en la M7: si falta el bean, el servicio no arranca.
- **M2 no la detecta `CierreConSociosClientRealTest`,** y es esperado: ese test simula `SociosHttp`, así que los reintentos no existen ahí. La protege `SociosClientImplTest`.
- **M9 es una mutación del test, no del código:** muestra por qué el test usa el builder de Spring Boot (sección 4.4).
- **En la corrida de la M4 falló además `TimeoutTest.siElServicioNoContestaLaLlamadaFallaALosTresSegundos`** (de B): tardó 5,14 s, y el test admite entre 2,5 y 4,5 s. Mide tiempo real, así que depende de la carga de la máquina. No tiene relación con la mutación. Es la misma inestabilidad que anota el documento 06.

**Prueba de punta a punta (04/11/2026).** Con el compose y el perfil `demo`, **sin** el perfil `fake`, y la colección de Bruno de D (`docs/pruebas/proceso-a/`), por el Gateway, con Keycloak y ms-socios reales:

| Carpeta | Resultado |
|---|---|
| `00-preparacion` | Todo en verde |
| `01-hito-1` | Los cuatro en verde: CONFIRMADA, CONDICIONAL (R12), 422 `R8_ALTURA_MINIMA` y 409 `SOLAPAMIENTO` |
| `02-manual` | Con ms-socios detenido: 503 `SERVICIO_NO_DISPONIBLE` |
| `03-limpieza` | En verde. La cancelación de la reserva de R8 da 404 `RESERVA_NO_ENCONTRADA`: es lo esperado sin el perfil `fake`, porque R8 no crea la reserva |

Es la primera corrida con CONDICIONAL, 422 R8 y 503 en verde: con el perfil `fake` no se podían verificar (README, "Verificar sin el `SociosClient` real").

**No probado:**
- **`registrarInasistencia` y el 404 de punta a punta.** La colección solo consulta la elegibilidad de socios que existen, y sus cancelaciones no generan inasistencia porque los turnos están lejos (`03-limpieza`, R15). Los dos casos se prueban contra el ms-socios simulado; el contrato lo comparten este test de cliente y el de proveedor de ms-socios (documentos 04 y 05), con los mismos ejemplos.
- **Un 2xx con un JSON que no se puede leer** (sección 11).
- **Qué responde ms-socios a `?habilitacion` vacío** (sección 4.3).

## 14. Configuración

Sin parámetros, dependencias ni variables nuevas. Usa lo que dejó B en `clientes.yml` (decisión 0006): `clientes.socios.url` y las instancias `socios` de reintento y circuit breaker, con los valores de A.7.

## 15. Integración con el resto

- **Ofrece:** `SociosClient` (A.6), con el comportamiento de "Adiciones (decisión 0021)" en `docs/contratos/interfaces-observaciones.md` y la tabla del 404 en `docs/contratos/socios.md`.
- **Usa:** `RestClient clienteSocios` y `TokenInterceptor` (B), `ServicioNoDisponibleException` (commons), `SocioNoEncontradoException` (creada por D en `cliente/socios`).
- **Perfil `fake`:** sigue igual. D y B reciben `FakeSociosClient`.
- **No le corresponde:** qué hace cada llamadora con el 404 o con el 503.

## 16. Relación con el enunciado

- Comunicación entre microservicios por HTTP con `RestClient` y token propagado o de servicio (plan 2.1 y 2.2).
- Resiliencia con Resilience4j: reintentos con espera exponencial y circuit breaker, con los 4xx fuera de los dos (A.7).
- Contratos compartidos entre proveedora y consumidora, probados de los dos lados con los mismos ejemplos.
- Fakes por perfil para que las integrantes trabajen en paralelo (plan 2.5).

## 17. Limitaciones y pendientes

- **La decisión 0021 está propuesta:** se acepta con el MR, con B y D como revisoras.
- **El README general y el documento 07 de D (`docs/integrantes/d/07-readme-general.md`) quedan desactualizados con este MR.** Dicen que, sin el `SociosClient` real, `POST /api/reservas` responde 500, y que el 503 de la colección E2E está pendiente de este cliente, junto con la CONDICIONAL y el 422 R8. **Los cinco resultados (CONFIRMADA, CONDICIONAL, 422 R8, 409 y 503) ya se verificaron con el `SociosClient` real el 04/11/2026, sin el perfil `fake` (sección 13)**, así que D puede actualizar las tablas "Estado" y "Verificar sin el `SociosClient` real" del README. También quedó vieja la nota "Pendiente: necesita el SociosClient real de A. Hoy da 500" en `02-manual/01-socios-detenido-503.yml`. Quién los actualiza se acuerda con D (pregunta en el MR !37).
- **Keycloak caído abre el circuito `socios`** aunque ms-socios esté bien (sección 11). Igual en `equipamiento`. Cambiarlo es cambiar `clientes.yml` o la decisión 0006, de B.
- **Un `cupoSemanal` ausente se lee como 0, sin error.** Es un `int`, y Spring Boot no falla cuando falta un primitivo. Con cupo 0, R2 rechazaría todas las reservas de ese socio. Hoy ms-socios lo manda siempre (documento 04). Con B pasa lo mismo con los `double` de `Equipo`.
- **El 404 no mira el `codigo` del ProblemDetail.** Si ms-socios respondiera 404 por otro motivo (una ruta mal escrita), se leería como socio inexistente. Igual en B.
- **`content().json(String, boolean)` está deprecado desde Spring 6.2:** lo usan `SociosClientImplTest` y `EquipamientoClientImplTest`. Funciona; se puede cambiar por `JsonCompareMode.STRICT` en las dos en otra tarea.
- **Cuándo se borra `FakeSociosClient`:** la decisión 0021 no lo fija.
