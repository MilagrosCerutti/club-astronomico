# 18 · Textos de R2 y de las advertencias, y pruebas de seguridad de ms-observaciones
Autora: Valentina Bolaño (D) · MR: pendiente · Revisora: pendiente · Estado: en curso (paso 1 de 3: los dos textos, probados con sus tests; sección 13 al terminar) · Rama: `fix/d-textos-y-seguridad` · Base: `develop` en `81f946d` · Decisiones: no hay una decisión nueva (sección 4); la próxima libre sigue siendo la 0030 · Continúa: las secciones 17 de los documentos [08](08-obs-seguridad-commons.md), [09](09-proceso-a-reglas-socio.md), [10](10-proceso-b-e2e.md) y [16](16-pendientes-documentacion.md)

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

Las secciones 5 a 17 se completan al terminar las pruebas de seguridad y la suite completa.
