# 18 · Textos de R2 y de las advertencias, y pruebas de seguridad de ms-observaciones
Autora: Valentina Bolaño (D) · MR: !92 · Revisora: Milagros Cerutti (B), en lugar de C (anillo, plan 6.5), como en los MR !70, !72, !82 y !90, según lo acordado en el grupo · Estado: implementado y probado (ms-observaciones: 1402 tests, 0 fallos, 0 errores, 17/11/2026; sección 13). Las dos colecciones de Bruno que cambian no se corrieron · Rama: `fix/d-textos-y-seguridad` · Base: `develop` en `81f946d` · Decisiones: no hay una decisión nueva (sección 4); la próxima libre sigue siendo la 0030 · Continúa: las secciones 17 de los documentos [08](08-obs-seguridad-commons.md), [09](09-proceso-a-reglas-socio.md), [10](10-proceso-b-e2e.md) y [16](16-pendientes-documentacion.md)

## 1. Objetivo funcional

Cuatro pendientes míos que quedaron anotados en las secciones 17 de mis documentos anteriores:

- **El `detail` de R2** decía "Ya usaste las 1 reservas de tu cupo para esa semana" con cupo 1 (documento 09, línea 287). Ahora dice bien el singular y el plural, y nombra el período que usa R2.
- **El aviso de advertencias** mostraba los códigos del enum: "Cambiaron las advertencias de tu reserva: [CLIMA_DESFAVORABLE]" (documento 10, línea 520; documento 16, línea 346). Ahora cada advertencia sale como una frase en castellano.
- **Ningún test de ms-observaciones comparaba el 403 con el JSON completo**, con el `detail` incluido. Se suma uno, en modo estricto, como el 401 de `PingControllerTest`.
- **La línea de `exceptionHandling` de `SeguridadConfig` no tenía un test que fallara si se borraba** (documento 08, línea 270). Se suma uno, con un escenario armado a propósito (sección 4).

El código HTTP, el `codigo` y la `regla` de cada error no cambian, y tampoco el campo `advertencias` del JSON de la reserva.

## 2. Relación con el dominio

- **R2:** "Cada categoría tiene un cupo semanal de reservas activas (CONFIRMADA, CONDICIONAL o REACOMODO_PENDIENTE): inicial 1, pleno 2, investigador 4. La semana va de lunes a domingo en hora argentina y se toma la que contiene el inicio del turno." El período del texto sale de acá y de [SemanaCupo.java](../../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/reserva/SemanaCupo.java): es la semana del turno, no la actual.
- **Dominio §4 (avisos):** avisar es guardar el último aviso en la reserva y registrarlo en el log. **Proceso B, paso 4:** si solo cambian las advertencias, se avisa cuando el conjunto cambió. **Dominio §8:** si Open-Meteo no responde en la reevaluación, se agrega ESTADO_NO_CONFIRMADO y se avisa al socio.
- **Las cinco advertencias** (dominio, sección de la reserva; Anexo A.2): RIESGO_ROCIO (R11, humedad de 85% o más), CLIMA_DESFAVORABLE (R14, pronóstico malo a más de 24 h), CIELO_SIN_VERIFICAR y CLIMA_SIN_VERIFICAR (Horizons u Open-Meteo no respondieron al reservar) y ESTADO_NO_CONFIRMADO (Open-Meteo no respondió en la reevaluación).
- **Plan 8.4:** que los avisos queden en el log de forma legible. **Plan 2.2 y Anexo A.4:** el 401 y el 403 como ProblemDetail con `codigo`; decisión 0011, punto 5, para cómo los arma cada servicio.

## 3. Responsabilidad arquitectónica

- **Míos, y los cambio:**
  - [ReservaService.java](../../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/reserva/ReservaService.java) (el `detail` de R2) y [ReevaluadorReserva.java](../../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/reevaluacion/ReevaluadorReserva.java) (el aviso de advertencias), con sus tests;
  - la colección del proceso B (`docs/pruebas/proceso-b/`, MR !65), que compara el texto del aviso en dos pedidos;
  - un test nuevo de `SeguridadConfig`, que es mía (decisión 0005, punto 10). `SeguridadConfig.java` no cambia;
  - este documento, y una línea "Resuelto en…" en las secciones 17 de los documentos 08, 09, 10 y 16.
- **No toco:**
  - `Advertencia`, que es de C (`factibilidad/`, Anexo A.2): la frase de cada valor vive en `ReevaluadorReserva` (sección 4);
  - `AvisoServiceImpl`: el prefijo de la línea del log ("Aviso al socio {sub} sobre la reserva {id}: …") sigue igual. Lo usa `ReasignacionPersistenciaTest.lineasDeAviso` de B, que busca "sobre la reserva N:";
  - `club-commons` (`seguridad/` de A, `error/` de B) ni el Gateway (C), donde está copiado el `detail` del 403: queda anotado (sección 17);
  - `docs/procesos/proceso-b.md`, de A, que cita el texto viejo del aviso: queda como aviso para A (sección 17);
  - los archivos de mi MR !90, que todavía no está en `develop`: `README.md`, `docs/errores.md`, los documentos 13 y 17, `ReservaController`, `ReservaPedido`, `PingController`, `ReservaControllerTest` y `SwaggerReservasTest`. Ni `docs/errores.md` ni el README citan los dos textos que cambian.

## 4. Decisiones de diseño

**El `detail` de R2**

| Tema | Alternativas | Elegida y por qué |
|---|---|---|
| La frase | a) "Ya usaste las N reservas de tu cupo para esa semana" (la de antes, con "las 1"); b) "Ya usaste tu única reserva de la semana de ese turno" y "Ya usaste las N reservas…"; c) decir el cupo | **c): "Tu cupo es de 1 reserva activa por semana y ya está completo en la semana de ese turno", y "Tu cupo es de N reservas activas por semana…" con 2 o más.** El número que se conoce es el cupo, no cuántas activas tiene el socio: pueden ser más que el cupo si su categoría bajó. "Usaste" sugiere que la reserva se gastó, y una cancelada libera el lugar: por eso "activa" y "completo". "La semana de ese turno" y no "esta semana", porque R2 toma la semana que contiene el inicio del turno |
| Dónde | Armar el texto en línea; un método | **Un método privado, `detalleCupoCompleto(int cupo)`, en `ReservaService`.** El singular y el plural se deciden en un solo lugar. Lo usan crear y modificar, porque los dos pasan por `controlarSocio` |
| Cupo 0 | Un texto aparte | **No.** El dominio no tiene categorías con cupo 0 (1, 2 y 4). Si llegara, saldría en plural ("0 reservas activas"), que se lee bien |
| Cómo se prueba | Llamar al método; pasar por `crear` | **Por `crear`**, en `ReservaServiceCrearTest`: con cupo 1 (categoría INICIAL) y con cupo 2 (PLENO), comparando el mensaje completo de la excepción, que es el `detail` del 422 |

**El aviso de advertencias**

| Tema | Alternativas | Elegida y por qué |
|---|---|---|
| Dónde viven las frases | a) Un campo en el enum `Advertencia`; b) en `AvisoServiceImpl`; c) en `ReevaluadorReserva` | **c).** a) cambia un tipo de C que es contrato (A.2). b) mezcla un texto de la reevaluación en el servicio de avisos, que usan A y B y que solo registra lo que le pasan. `ReevaluadorReserva` es el único que arma este aviso |
| Las frases | Los códigos, como antes; una frase por valor | **Una frase por valor:** RIESGO_ROCIO, "riesgo de rocío por la humedad" (30 caracteres); CLIMA_DESFAVORABLE, "pronóstico desfavorable que todavía puede cambiar" (49); CIELO_SIN_VERIFICAR, "falta verificar el cielo" (24); CLIMA_SIN_VERIFICAR, "falta verificar el clima" (24); ESTADO_NO_CONFIRMADO, "no se pudo actualizar el pronóstico" (35). Sin comas adentro, para que la unión se lea sin ambigüedad |
| Cómo se unen | Comas; ", " y " y " antes de la última | **", " y " y " antes de la última, en el orden del enum**, que es el de `getAdvertencias` (devuelve una copia ordenada). El prefijo "Cambiaron las advertencias de tu reserva: " no cambia. Por ejemplo: "Cambiaron las advertencias de tu reserva: riesgo de rocío por la humedad y no se pudo actualizar el pronóstico" |
| Lista vacía | Otro texto | **Igual que antes:** "Tu reserva ya no tiene advertencias" |
| Un valor nuevo del enum | a) `switch` exhaustivo sin `default`; b) `default` con el nombre del valor | **b), con un test que avisa.** Con a), si C agrega un valor, su build no compila por un archivo mío. Con b) compila y, en producción, el aviso sale con el nombre del valor (la red). Además, `cadaAdvertenciaTieneSuFraseYNoElNombreDelEnum` (`@EnumSource` sobre todos los valores) falla en la suite: **quien agregue un valor a `Advertencia` tiene que sumar su frase en `ReevaluadorReserva.frase`.** El `default` en sí no se puede probar, porque haría falta un valor que no existe |
| El largo | No medirlo; medirlo en el test | **En el test.** El peor caso son las cinco juntas: 213 caracteres, y `aviso_mensaje` es un `varchar(255)`, el largo por defecto de `@Column` (documento 16, sección 4.1). Antes, con los códigos, el peor caso era 140. `lasCincoAdvertenciasEnElOrdenDelEnumEntranEnLaColumna` compara el texto, el largo 213 y el máximo de 255. Si alguien alarga una frase, el test falla y obliga a medir otra vez |
| El JSON | Cambiar también `advertencias` | **No.** El campo `advertencias` de la reserva sigue con los códigos del enum (A.5), y `ReservaDTO` no cambia. Lo que cambia es `ultimoAviso.mensaje`, porque es el texto del aviso |
| Tests que comparaban el texto | Dejar el `contains` con otro texto; comparar el texto completo | **El texto completo (`isEqualTo`).** Antes buscaban el código con `contains` (`ReevaluadorReservaTest`, tres; `ReevaluacionTransaccionTest`, dos). Ahora fijan la frase y cómo se une con otra |
| La colección del proceso B | No tocarla; actualizarla | **Actualizarla:** `02-clima-desfavorable-mas-de-24h/02-advertida.yml` y `04-open-meteo-caido/02-estado-no-confirmado.yml` comparan `ultimoAviso.mensaje` y muestran la línea de log esperada en sus Docs. No se corrió en Bruno (sección 13) |
| `lineasDeAviso` de B | — | **No se afecta:** busca `"sobre la reserva " + reservaId + ":"`, el prefijo de `AvisoServiceImpl`, que no cambia, y los avisos de la reasignación no usan este texto |

**Las pruebas de seguridad**

| Tema | Alternativas | Elegida y por qué |
|---|---|---|
| Dónde | `ReservaControllerTest`; una clase nueva | **Una clase nueva, `config/SeguridadConfigTest`.** `ReservaControllerTest` está en mi MR !90, todavía abierto. Las dos pruebas son sobre la configuración de seguridad del servicio, no sobre reservas |
| El 403 estricto | Un endpoint con cuerpo; uno sin cuerpo | **`GET /api/reservas/7` con el rol VISITANTE.** Sin cuerpo, la validación no puede responder 400 antes que el 403, y los roles de ese endpoint son los mismos en `develop` y en el MR !90. Compara el JSON completo en modo estricto (`type`, `title`, `status`, `detail`, `instance` y `codigo`), como el 401 de `PingControllerTest` |
| Quién responde ese 403 | — | **El manejador global de commons**, porque lo rechaza `@PreAuthorize` dentro de la llamada al controller. No es el `accessDeniedHandler` del filtro: en ms-observaciones el filtro solo pide `authenticated()`, así que no rechaza por rol |
| El test de `exceptionHandling` | a) Un pedido sin token con `SeguridadConfig` tal cual; b) un escenario armado a propósito; c) ningún test, solo anotarlo | **b).** Con a) no hay test posible: el resource server registra la misma `RespuestasSeguridad` como entry point por defecto, y si `exceptionHandling` no fija uno, Spring Security usa el único registrado (`ExceptionHandlingConfigurer.createDefaultEntryPoint`, comprobado en el bytecode de 6.5.11). Hoy borrar la línea no cambia ninguna respuesta. En b) el test **suma a propósito un segundo entry point** (`httpBasic()`) antes de armar la cadena con `SeguridadConfig`: con la línea, el 401 sale con el ProblemDetail; sin ella, Spring elige el primero registrado, que es el de Basic, y el test falla. **Prueba que la línea fija el entry point** aunque otro configurador registre el suyo. **No cubre el `accessDeniedHandler`** de esa línea, porque Basic no registra ninguno |

**Lo que no se hace**

| Tema | Por qué |
|---|---|
| ¿Decisión nueva? | **No.** Ni los textos ni los tests son contrato: A.4 fija el `codigo` y la `regla`, no el `detail`. El único texto de aviso que aparece en el plan es el ejemplo del JSON de A.5 ("Tu reserva quedó confirmada"), que no cambia |
| ¿Se corrigen los documentos de MR ya fusionados? | **No se reescriben.** Los documentos 08 (!50), 09 (!52), 10 (!65) y 16 (!82) están en `develop`: cada uno suma una línea "Resuelto en…" en su sección 17. La medición nueva del largo está acá y no en la sección 4.1 del documento 16 |

## 5. Estructura de archivos

| Archivo | Nuevo o modificado | Responsabilidad |
|---|---|---|
| `ms-observaciones/.../reserva/ReservaService.java` | Modificado | `detalleCupoCompleto(int cupo)`: el `detail` de R2 en singular o en plural |
| `ms-observaciones/.../reevaluacion/ReevaluadorReserva.java` | Modificado | `frase(Advertencia)` y `mensajeDeAdvertencias`, ahora de paquete para probarlos |
| `ms-observaciones/src/test/.../reserva/ReservaServiceCrearTest.java` | Modificado | Dos tests: cupo 1 y cupo 2 |
| `ms-observaciones/src/test/.../reevaluacion/ReevaluadorReservaTest.java` | Modificado | Tres comparaciones con el texto completo y una sección nueva con el texto del aviso (sección 13) |
| `ms-observaciones/src/test/.../reevaluacion/ReevaluacionTransaccionTest.java` | Modificado | Dos comparaciones con el texto completo |
| `ms-observaciones/src/test/.../config/SeguridadConfigTest.java` | Nuevo | El 403 estricto y el test de `exceptionHandling` |
| `docs/pruebas/proceso-b/01-hito-3a/02-clima-desfavorable-mas-de-24h/02-advertida.yml` | Modificado | El texto esperado del aviso y la línea de log de sus Docs |
| `docs/pruebas/proceso-b/01-hito-3a/04-open-meteo-caido/02-estado-no-confirmado.yml` | Modificado | Lo mismo |
| `docs/integrantes/d/08`, `09`, `10` y `16` | Modificados | Una línea "Resuelto en…" en la sección 17 de cada uno. Nada más cambia |
| `docs/integrantes/d/18-textos-y-seguridad.md` | Nuevo | Este documento |
| `ms-observaciones/.../config/SeguridadConfig.java` | Sin cambios | Se borraron sus líneas 37 a 39 solo para la prueba inversa, y se restauraron (sección 13) |

Commits:

| # | Commit | Mensaje | Qué lleva |
|---|---|---|---|
| 1 | `fbe71b7` | `fix(obs-reserva): texto del cupo de R2 en singular y plural y advertencias del aviso como frases` | Los dos textos, sus tests, los dos pedidos de Bruno y este documento, secciones 1 a 4 |
| 2 | `9b4c5e7` | `test(obs-seguridad): 403 con el ProblemDetail completo y entry point fijado por exceptionHandling` | `SeguridadConfigTest` |
| 3 | — | `docs(obs-reserva): documento 18, secciones 5 a 17, y lineas Resuelto en los documentos 08, 09, 10 y 16` | Este documento y las cuatro líneas |

## 6. Explicación de los cambios

**Los textos, antes y ahora**

| Dónde | Antes | Ahora |
|---|---|---|
| `detail` de R2, cupo 1 | "Ya usaste las 1 reservas de tu cupo para esa semana" | "Tu cupo es de 1 reserva activa por semana y ya está completo en la semana de ese turno" |
| `detail` de R2, cupo 2 | "Ya usaste las 2 reservas de tu cupo para esa semana" | "Tu cupo es de 2 reservas activas por semana y ya está completo en la semana de ese turno" |
| Aviso, una advertencia | "Cambiaron las advertencias de tu reserva: [CLIMA_DESFAVORABLE]" | "Cambiaron las advertencias de tu reserva: pronóstico desfavorable que todavía puede cambiar" |
| Aviso, dos advertencias | "… [RIESGO_ROCIO, ESTADO_NO_CONFIRMADO]" | "… riesgo de rocío por la humedad y no se pudo actualizar el pronóstico" |
| Aviso, sin advertencias | "Tu reserva ya no tiene advertencias" | Igual |

**`ReservaService.detalleCupoCompleto(int cupo)`.** Privado y estático. Con `cupo == 1` arma "1 reserva activa" y, si no, "N reservas activas", y lo inserta en la frase. `controlarSocio` lo llama con `elegibilidad.cupoSemanal()`. La condición de R2 (`activas >= cupo`) no cambió.

**`ReevaluadorReserva.frase(Advertencia)`.** Un `switch` como expresión con un caso por valor y `default -> advertencia.name()`. El `default` hace que un valor nuevo compile y salga con su nombre. El test con `@EnumSource` avisa que falta la frase (sección 4).

**`ReevaluadorReserva.mensajeDeAdvertencias(Set<Advertencia>)`.**
- Si el conjunto está vacío, devuelve "Tu reserva ya no tiene advertencias".
- Si no, pasa cada advertencia por `frase`, en el orden en que viene el conjunto. `evaluar` le pasa `reserva.getAdvertencias()`, que es una copia ordenada como el enum.
- Con una frase, la usa sola. Con más, une todas menos la última con ", " y agrega " y " con la última.
- Los dos métodos eran privados y ahora son de paquete (sin `private`), para que `ReevaluadorReservaTest`, que está en el mismo paquete, pruebe las frases sin armar una reevaluación por cada combinación.

**`SeguridadConfigTest`.** Ver la sección 12.

## 7. Flujo de ejecución

No cambia ningún flujo. Dónde se usan los textos:
- **R2:** `POST /api/reservas` o `PUT /api/reservas/{id}` → `ReservaService.crear` o `modificar` → `controlarSocio` → `ReglaNegocioException` con el `detail` nuevo → el manejador global de commons responde 422 `R2_CUPO_AGOTADO`.
- **El aviso:** la reevaluación (proceso B, paso 4) → `ReevaluadorReserva.evaluar` → si el estado no cambió y el conjunto de advertencias sí, `mensajeDeAdvertencias` → `guardarYAvisar` → `AvisoService.avisarSocio`, que guarda el aviso en la reserva y escribe la línea del log.

## 8. Interacciones

No cambia ninguna llamada entre componentes ni entre servicios.

## 9. Persistencia

No cambia ninguna entidad ni consulta. El aviso se guarda en `reserva.aviso_mensaje`, un `varchar(255)` por el largo por defecto de `@Column` (documento 16, sección 4.1). El peor caso del aviso de advertencias pasa de 140 a 213 caracteres. Lo fija `lasCincoAdvertenciasEnElOrdenDelEnumEntranEnLaColumna`. `ReevaluacionTransaccionTest` guarda avisos con el texto nuevo en un PostgreSQL de Testcontainers. El largo de la columna no se verificó en la base del compose (como en el documento 16).

## 10. Validaciones y reglas

R2 no cambió: el socio queda afuera si sus reservas activas en la semana del turno son tantas como su cupo, o más. Los valores límite:

| Caso | Resultado | Test |
|---|---|---|
| Cupo 2, 1 activa | Pasa | `conUnLugarLibreEnElCupoPasa` (ya existía) |
| Cupo 2, 2 activas | 422, `detail` en plural | `conCupoDosElDetailVaEnPlural` |
| Cupo 1 (INICIAL), 1 activa | 422, `detail` en singular | `conCupoUnoElDetailVaEnSingular` |

## 11. Manejo de errores

- **R2:** sigue siendo 422, con el mismo `codigo` (`R2_CUPO_AGOTADO`) y la misma `regla` (`R2`). Cambia solo el `detail`.
- **401 y 403:** no cambian. Los nuevos tests fijan cómo salen hoy.
- **El aviso no es un error:** si falla al guardarse, el comportamiento es el de la decisión 0020, punto 4, sin cambios.

## 12. Seguridad

`SeguridadConfig` no cambia. `SeguridadConfigTest` (`@WebMvcTest(ReservaController.class)`, `@Import(SeguridadConfig.class)`, `@MockitoBean ReservaService`) suma dos pruebas:

- **`conUnRolSinPermisoResponde403ConElProblemDetailCompleto`:**
  - `GET /api/reservas/7` con el rol VISITANTE;
  - comprueba 403, `application/problem+json`, que no haya `WWW-Authenticate` y el JSON completo en modo estricto;
  - **lo responde el manejador global de commons por `@PreAuthorize`, no el filtro:** en ms-observaciones el filtro solo pide `authenticated()`, así que su `accessDeniedHandler` no rechaza por rol.
- **`conOtroEntryPointRegistradoElDeExceptionHandlingSigueRespondiendoElSinToken`:**
  - **el escenario está armado a propósito:** el test pide un `HttpSecurity` nuevo al contexto (es un bean prototype), le suma `httpBasic()`, que registra un segundo entry point, y recién ahí llama a `new SeguridadConfig().filtroSeguridad(http, objectMapper)`. Monta MockMvc con esa cadena;
  - un pedido sin token tiene que salir 401, con `WWW-Authenticate: Bearer` y el JSON estricto;
  - **prueba que la línea de `exceptionHandling` fija el entry point:** sin ella, Spring Security elige entre los registrados, toma el primero (el de Basic) y el 401 sale sin cuerpo y con `WWW-Authenticate: Basic realm="Realm"`;
  - **no cubre el `accessDeniedHandler`** de esa línea, porque Basic no registra ninguno;
  - **por qué no con `SeguridadConfig` tal cual:** el resource server registra la misma `RespuestasSeguridad` como entry point por defecto, y si `exceptionHandling` no fija uno, `ExceptionHandlingConfigurer.createDefaultEntryPoint` usa el único registrado (bytecode de Spring Security 6.5.11). Por eso `PingControllerTest` sigue en verde sin la línea, como ya decía su Javadoc.

## 13. Pruebas

**Tests nuevos o cambiados**

| Clase | Test | Qué prueba |
|---|---|---|
| `ReservaServiceCrearTest` | `conCupoUnoElDetailVaEnSingular` | INICIAL, cupo 1 y 1 activa: el mensaje completo en singular |
| | `conCupoDosElDetailVaEnPlural` | PLENO, cupo 2 y 2 activas: el mensaje completo en plural |
| `ReevaluadorReservaTest` | `conMasDeVeinticuatroHorasSoloAdvierte`, `siAparecenAdvertenciasLaReservaSigueIgualYSeAvisa`, `conOpenMeteoCaidoNoCancelaYMantieneLaUltimaEvaluacion` | Antes buscaban el código con `contains`; ahora comparan el texto completo, con una frase o con dos unidas con "y" |
| | `cadaAdvertenciaTieneSuFraseYNoElNombreDelEnum` | `@EnumSource` sobre los cinco valores: la frase no está vacía y no es el nombre del valor. Falla si alguien agrega un valor sin su frase |
| | `dosAdvertenciasSeUnenConY` | CIELO_SIN_VERIFICAR y CLIMA_SIN_VERIFICAR |
| | `lasCincoAdvertenciasEnElOrdenDelEnumEntranEnLaColumna` | El texto con las cinco, el largo de 213 y el máximo de 255 |
| | `sinAdvertenciasElAvisoDiceQueYaNoTiene` | El conjunto vacío |
| `ReevaluacionTransaccionTest` | `soloSeAvisaCuandoCambiaElConjuntoDeAdvertencias`, `conOpenMeteoCaidoNoCancelaYCuandoVuelveSeQuitaLaAdvertencia` | El texto completo, guardado en la base |
| `SeguridadConfigTest` | Los dos de la sección 12 | El 403 estricto y la línea de `exceptionHandling` |

**Corridas** (17/11/2026, Windows 11, Java 21, sin contenedores del demo levantados):

- **Paso 1:** `./mvnw test -Dtest=ReservaServiceCrearTest,ReevaluadorReservaTest,ReevaluacionTransaccionTest`: 40, 61 y 24 tests, sin fallos, errores ni salteados.
- **Paso 2:** `SeguridadConfigTest`, 2 tests en verde.
- **Prueba inversa de `exceptionHandling`:**
  1. Con `SeguridadConfig.java` sin cambios, se borraron sus líneas 37 a 39 (`.exceptionHandling(…)` con `authenticationEntryPoint` y `accessDeniedHandler`).
  2. `./mvnw test -Dtest=SeguridadConfigTest,PingControllerTest`: **rojo**, 6 tests y 1 fallo, `conOtroEntryPointRegistrado…:120 Response header 'WWW-Authenticate' expected:<Bearer> but was:<Basic realm="Realm">`. `PingControllerTest` siguió en verde (4 de 4).
  3. `git restore` de `SeguridadConfig.java` y la misma corrida: **verde**, 6 tests sin fallos.
  4. `git diff -- …/SeguridadConfig.java`: vacío.
- **Suite completa de ms-observaciones** (`./mvnw test`, sobre `9b4c5e7`; `docker ps` sin contenedores antes de empezar): **1402 tests, 0 fallos, 0 errores, 0 salteados**, `BUILD SUCCESS` en 4 min 37 s. Por paquete, sumando las líneas "Tests run … -- in" del log de la corrida:

  | Paquete | Clases | Tests | Fallos | Errores | Salteados |
  |---|---|---|---|---|---|
  | (raíz) | 3 | 35 | 0 | 0 | 0 |
  | `aviso` | 1 | 6 | 0 | 0 | 0 |
  | `catalogo` | 3 | 10 | 0 | 0 | 0 |
  | `cierre` | 9 | 121 | 0 | 0 | 0 |
  | `cliente` | 4 | 76 | 0 | 0 | 0 |
  | `config` | 7 | 45 | 0 | 0 | 0 |
  | `externo` | 8 | 23 | 0 | 0 | 0 |
  | `factibilidad` | 3 | 13 | 0 | 0 | 0 |
  | `noche` | 32 | 392 | 0 | 0 | 0 |
  | `reasignacion` | 7 | 117 | 0 | 0 | 0 |
  | `reevaluacion` | 5 | 119 | 0 | 0 | 0 |
  | `reserva` | 26 | 445 | 0 | 0 | 0 |
  | **Total** | **108** | **1402** | **0** | **0** | **0** |

  Se tomó el log y no los XML de `target/surefire-reports`, porque esa carpeta conservaba un reporte de `SwaggerReservasTest` de otra rama (la del MR !90), y los XML de `reserva` suman 4 tests menos que el log. Este MR suma 12 tests: 2 de R2, 8 del texto del aviso (5 casos del `@EnumSource` y 3 más) y 2 de seguridad.

**Lo que no se corrió**

- **Las dos colecciones de Bruno del proceso B** (`02-clima-desfavorable-mas-de-24h/02-advertida.yml` y `04-open-meteo-caido/02-estado-no-confirmado.yml`) se ajustaron al texto nuevo, pero **no se corrieron**, porque necesitan el demo levantado. Lo que cambió en cada una es el texto esperado de `ultimoAviso.mensaje` y la línea de log de ejemplo de sus Docs.
- **El 422 de R2 por el Gateway:** el pedido `proceso-a/01-hito-1/07-r2-socio-inicial/03-r2-cupo-agotado.yml` no compara el `detail`, así que no hizo falta cambiarlo, y tampoco se corrió.

## 14. Configuración

No cambia ningún parámetro ni ningún archivo de configuración.

## 15. Integración con el resto

- **Clientes de la API:** el campo `advertencias` de la reserva sigue con los códigos del enum (A.5). Cambian dos textos para leer: `ultimoAviso.mensaje` y el `detail` del 422 de R2.
- **B:** `ReasignacionPersistenciaTest.lineasDeAviso` no se afecta. Busca "sobre la reserva N:", el prefijo de `AvisoServiceImpl`, que no cambió.
- **C:** si agrega un valor a `Advertencia` (es suyo, A.2), `cadaAdvertenciaTieneSuFraseYNoElNombreDelEnum` falla hasta que se sume su frase en `ReevaluadorReserva.frase`. En producción el aviso saldría igual, con el nombre del valor.
- **A:** `docs/procesos/proceso-b.md`, líneas 107 y 308, cita el texto viejo del aviso (sección 17).

## 16. Relación con el enunciado

- **Errores como ProblemDetail con su código** (plan 2.1 y Anexo A.4): ahora el 403 de ms-observaciones tiene un test con el JSON completo, como ya lo tenía el 401.
- **Avisos al socio legibles** (dominio §4 y plan 8.4): las advertencias salen como frases.
- **Tests de lo que se agrega** (reglas del equipo, regla 8): cada cambio tiene su test, incluidos los valores límite de R2 y el largo máximo del aviso.

## 17. Limitaciones y pendientes

**Lo que no cubren los tests nuevos**
- **El `default` de `frase`** no se puede probar, porque haría falta un valor de `Advertencia` que no existe. Lo cubre el test con `@EnumSource`, que avisa cuando falta una frase.
- **El `accessDeniedHandler` de la línea de `exceptionHandling`** no tiene test. En ms-observaciones no se puede dar un 403 del filtro, porque no hay reglas de rol en la cadena.

**No se hacen en este MR** (sugerencias de B en el MR !63; siguen abiertas)
- **`buscarPorIdParaActualizar` con `SELECT … FOR UPDATE`:** la [0020](../../decisiones/0020-reserva-version.md) descarta el bloqueo pesimista para el flujo de la reserva, porque obliga a tener una transacción abierta durante las llamadas remotas. Para la relectura de la reasignación, la [0027](../../decisiones/0027-reasignacion-concurrente.md) lo deja como sugerencia: cambia `ReservaConsultas` (Anexo A.6), que es mío. Queda abierto. Con la 0027, la carrera entre el evento y la reevaluación ya no da un error falso.
- **Desfasar `reevaluacion.cron` de `eventos.reintento.cron`:** los dos corren en el segundo 0. La 0027 lo lista en Alternativas porque solo achicaría la probabilidad. Los dos valores están en el plan (Anexo A.7, líneas 1381 y 1386).

**Otros**
- **La versión "1.0.0" está escrita a mano en `SwaggerConfig`** (documento 01, sección 17). Hoy coincide con la del `pom.xml`. Si cambia una, hay que cambiar la otra.
- **No son de D, quedan anotados:**
  - el `detail` del 403 está copiado a mano en tres lugares: `RespuestasSeguridad` de commons (A), `ManejadorGlobalErrores` de commons (B) y `RespuestasSeguridad` del Gateway (C). Ningún test compara el del Gateway con el de commons;
  - ms-socios y ms-equipamiento no tienen un test del 403 con el JSON completo. ms-socios compara todo menos el `detail`; ms-equipamiento, solo el `codigo`.
- **Mis documentos fusionados conservan el texto de entonces:** el documento 09 (líneas 185 y 194) muestra el `detail` viejo de R2, y el documento 10 (líneas 59, 328 y 452) muestra el aviso viejo. Cada uno tiene su línea "Resuelto en…".

**Pendientes para después de que se fusione el MR !90** (tocan archivos de ese MR)
- **Los pedidos de R5 en la colección del proceso A** (documento 13, sección 17). Lo que hace falta:
  - **`R5_EQUIPO_NO_APTO`:** `POST /api/reservas` con `socio.pleno`, el Dobson A (id 3, CIELO_PROFUNDO) y Marte (id 2, BRILLANTE), en un turno que cumpla R13 y en el que el equipo esté libre (si no, sale antes el 409 de R17). Espera 422, `codigo` `R5_EQUIPO_NO_APTO` y `regla` `R5`. R5 va antes del control del socio y de la evaluación ([ReservaService.java:214-224](../../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/reserva/ReservaService.java#L214-L224)), así que no llama a ms-socios, a Horizons ni a Open-Meteo. No crea la reserva, así que no necesita limpieza;
  - **`R5_EQUIPO_NO_OPERATIVO`:** en el `data.sql` de ms-equipamiento los cinco equipos están OPERATIVO. Hace falta una carpeta con el token de INSTRUCTOR que rompa un equipo que la colección no use (el Dobson B, id 4, con una variable nueva) con `POST /api/equipos/{id}/danios`, como en `proceso-b/.../02-instructor-rompe/02-romper-equipo.yml`, el pedido que espera el 422 y la reparación (`POST /api/equipos/{id}/reparacion`) en esa carpeta y en `03-limpieza`. El evento del daño llega a ms-observaciones al minuto siguiente; sin reservas ni noches en ese equipo, no cambia nada. La subcarpeta suma una corrida del Runner;
  - con eso cambian el README (la tabla de colecciones y "Proceso A: crear una reserva") y `docs/errores.md` (filas 72 y 73, hoy "Sin pedido"), y el documento 13 suma su línea "Resuelto en…".
  - **Resuelto en el [documento 19](19-proceso-a-r5.md)** (`test/d-proceso-a-r5`), con un cambio: el no apto usa M31 con el Refractor y no Marte con el Dobson A, porque si R5 dejara de andar, M31 cae en R8 y no deja una reserva (documento 19, sección 4). El no operativo es como se describe acá, con la reparación también en `03-limpieza/06-instructor-repara`. En verde por el Gateway el 17/11/2026.
- **`docs/errores.md`, además:**
  - fila 43 (`NO_AUTENTICADO`, ms-observaciones): sumar `SeguridadConfigTest.conOtroEntryPointRegistradoElDeExceptionHandlingSigueRespondiendoElSinToken`;
  - fila 47 (`PROHIBIDO`, ms-observaciones): sumar `SeguridadConfigTest.conUnRolSinPermisoResponde403ConElProblemDetailCompleto`;
  - fila 70 (`R2_CUPO_AGOTADO`): la descripción dice "El socio ya usó su cupo semanal". Es la descripción del código y no el `detail`, pero usa el "usó" que se sacó del texto. Si se cambia, podría decir "El cupo semanal de reservas activas está completo en la semana del turno".
  - **Resuelto en el [documento 19](19-proceso-a-r5.md)** (`test/d-proceso-a-r5`): las tres filas, con esos textos.

**Avisos a otras dueñas, sin pedido de revisión** (van en el texto del MR)
- **C:** `cadaAdvertenciaTieneSuFraseYNoElNombreDelEnum` falla si se agrega un valor a `Advertencia` sin su frase en `ReevaluadorReserva.frase`.
- **A:** `docs/procesos/proceso-b.md`, líneas 107 y 308, cita el texto viejo del aviso ("Cambiaron las advertencias de tu reserva: [CLIMA_DESFAVORABLE]").
  - **Resuelto en el MR !93 de A** (`fix/a-warn-noches-y-avisos`, commit `8f26d2b`): la línea 107 describe el aviso con una frase por advertencia, unidas con comas y con "y" antes de la última. La tabla de la corrida (hoy línea 310) conserva el texto que se vio entonces y agrega lo que dice el mismo aviso desde el MR !92.
