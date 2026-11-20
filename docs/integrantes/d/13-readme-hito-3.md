# 13 · README del Hito 3, catálogo de errores y pendientes de documentación
Autora: Valentina Bolaño (D) · MR: !72 · Revisora: Milagros Cerutti (B), en lugar de C (anillo, plan 6.5), como en los MR !65, !68 y !70, según lo acordado en el grupo. A y C confirman sus códigos de `docs/errores.md` · Estado: escrito y verificado contra `develop` (enlaces, nombres de tests y rutas de `.yml` comprobados; sin corridas nuevas de las colecciones: sección 13) · Rama: `docs/d-readme-hito-3` · Tarea: D.4 (plan 3) · Decisiones: no hay una decisión nueva (sección 4); la próxima libre es la 0030 · Continúa: documento 07 (README general, MR !37 y !49)

## 1. Objetivo funcional

Que el README vuelva a decir la verdad sobre el sistema, ahora que están las noches públicas y las colecciones de los cuatro procesos, y que alguien del equipo o de la cátedra pueda encontrar desde ahí:

- qué está hecho y qué falta, y de quién es lo que falta;
- cómo correr cada colección de punta a punta, y cómo seguir un pedido por los cuatro contenedores con su traceId (V9);
- qué significa cada `codigo` de error que puede devolver el sistema, quién lo responde y qué test o pedido lo prueba.

Además, que mis documentos anteriores no sigan anunciando como pendiente algo que ya se resolvió.

Esta tarea no verifica el Hito 3 desde un clon limpio: eso va en una tarea aparte, después de este MR.

## 2. Relación con el dominio

- **Procesos A a D:** el README resume qué prueba cada colección y enlaza el documento de su dueña.
- **V7, V8 y V9 (plan 8.2):** V7, el cierre automático, está en la colección del proceso B (documento 10). V8, la anticipación de 48 h de una noche, está en la del proceso D (documento 13 de A). V9, el mismo traceId en los cuatro contenedores, está en `docs/pruebas/proceso-a/02-manual/02-v9-traceid.yml` (decisión 0025).
- **Plan A.4 y dominio §8:** el catálogo de errores lista los códigos de A.4, los que agregaron las decisiones y los que están en el código sin figurar en A.4.
- **R19 y R20 (decisión 0028):** con la A.3 fusionada (MR !66), la reevaluación ya llega hasta las noches sin `UnsupportedOperationException`, y el README y el documento 05 dejan de decir lo contrario.

No cambia ninguna regla ni ningún comportamiento: no se toca código.

## 3. Responsabilidad arquitectónica

- **El README es mío** (plan 2.6 y 6.4). Las demás escriben en `docs/integrantes/<x>/`, y yo enlazo.
- **`docs/errores.md` es nuevo y no figura en el plan 7.4.** Lo escribo yo, como dueña del README, porque es un índice. Pero **cada fila es de la dueña del servicio que responde ese código:** A, B y C confirman las suyas en el MR o en el grupo.
- **Mis documentos (`docs/integrantes/d/`):** corrijo los encabezados de los documentos 01, 02 y 08 (números de MR), las líneas viejas de los documentos 01 y 05, y agrego "Continúa: documento 13" al 07.
- **No me corresponde, y no lo toco:**
  - el plan v2, incluida la tabla 10.1, que es de todas;
  - los documentos de las demás (el 06 de C con "MR: pendiente" y el punto 14 viejo del 08 de A);
  - `api-gateway/mvnw` sin permiso de ejecución (C);
  - los recorridos `proceso-a.md` (C), `proceso-b.md` (A) y `proceso-d.md` (B), y una colección de APIs externas caídas (C), que no existen.

  Todo eso va como aviso en la sección 15 y en la lista por dueña de la sección 17.

## 4. Decisiones de diseño

| Tema | Alternativas | Elegida y por qué |
|---|---|---|
| Colecciones de B, C y D en el README | a) Copiar sus instrucciones; b) Un resumen y un enlace al documento de la dueña | **b).** Qué prueba cada una, con qué perfil, qué carpetas se corren a mano y el enlace. El plan 7.4 dice que el README solo enlaza, y dos copias de las mismas instrucciones se desalinean. La del proceso A sigue con su detalle, porque es mía. La del B es mía, pero sus instrucciones ya están en el documento 10: también va resumida |
| Sección "Pruebas de punta a punta (proceso A)" | a) Dejarla así; b) Una sección general | **b).** Una tabla con las cuatro colecciones, una subsección para V9 y una por colección. Cambia el ancla, `#pruebas-de-punta-a-punta-proceso-a`, así que se ajustan los enlaces que la usan |
| Paso 4 de "Cómo correrla" (proceso A) | a) Seguir diciendo que todos heredan el token de `socio.pleno`; b) Explicar los usuarios de cada subcarpeta | **b).** Desde el MR !52, `05-r1-socio-moroso` y `07-r2-socio-inicial` usan otro usuario. Con una sesión abierta de Keycloak, `login_hint` no se aplica, y hay que tocar ↻ (*Restart login*). El *Runner* de una carpeta no entra a sus subcarpetas, y el token de la colección queda con el último usuario que inició sesión (documento 09) |
| Lo que quedó vencido por la A.3 | Dejarlo para la verificación desde un clon limpio | **Se corrige acá.** La fila de noches de "Estado", el "Cupo chico" del perfil `demo` (`noches.yml` ya lo trae) y la fila de los dos WARN con `UnsupportedOperationException` en Problemas frecuentes, que se borra |
| Fecha de "Estado al…" | La fecha UTC del último merge | **La fecha argentina del día del commit del paso 2.** El !71 se fusionó el 11/11 en UTC, cuando en Argentina todavía era 10/11 |
| Lo que falta de otras | a) No nombrarlo; b) "Pendiente (dueña)" | **b),** como ya hace el README: los tres recorridos que faltan, la colección de APIs externas caídas y el permiso de `api-gateway/mvnw` |
| Alta de un socio en dos pasos | Agregarla | **No se toca:** el README ya la explica, en "Usuarios de prueba" (decisión 0023, punto 3). El punto 14 de la sección 17 del documento 08 de A quedó viejo: se lo aviso (sección 15) |
| Dónde va el catálogo de errores | a) Una sección del README; b) `docs/errores.md` | **b).** Es una tabla larga, que consultan las cuatro y que cambia con cada código nuevo. El README la enlaza |
| Filas del catálogo | a) Una por código; b) Una por código y servicio | **b).** Un mismo código, por ejemplo `NO_AUTENTICADO`, lo responden el Gateway y los tres servicios, y el test que lo prueba es distinto en cada uno. Columnas: `codigo`, HTTP, servicio, cuándo, test o pedido. Ordenadas por HTTP y después por `codigo` |
| Códigos fuera de A.4 | Dejarlos afuera | **Entran, marcados "no está en A.4":** `ERROR_INTERNO`, `RUTA_NO_ENCONTRADA`, `METODO_NO_PERMITIDO`, `SOLICITUD_NO_SOPORTADA`, `TIPO_NO_SOPORTADO` y `EN_MANTENIMIENTO`. Las cadenas de Horizons (`START_TIME`, `STEP_SIZE`…) no son códigos: son parámetros de su API |
| Códigos sin prueba | Escribir los tests que faltan | **Se marcan, no se escriben:** son de cada dueña, y esta tarea es de documentación |
| Líneas viejas de mis documentos | a) Reescribirlas; b) Marcarlas como resueltas | **b),** con el MR o el archivo que lo prueba, y solo si hay evidencia. La tabla de la sección 4 del documento 01 es histórica: su fila queda, con "Resuelto en el MR !61 de A". Lo que no tenga evidencia clara va a la sección 17 de este documento |
| Plan 10.1 | Actualizarlo | **No se toca:** es de todas. Las filas que parecen hechas van en la lista por dueña, para que cada una marque las suyas |
| ¿Decisión nueva? | Una 0030 | **No hace falta:** no cambia ningún contrato, regla ni comportamiento. Es documentación |

## 5. Estructura de archivos

| Archivo | Nuevo o modificado | Responsabilidad |
|---|---|---|
| `README.md` | Modificado | Estado al 10/11/2026, nota de `build-all` al traer cambios, perfil `demo` (cupo chico y una línea por pedido), "Pruebas de punta a punta" reorganizada (V9, proceso A con R1, R3 y R2, resúmenes de B, C y D), sin la fila de `UnsupportedOperationException`, índice completo (arquitectura, decisiones 0024 a 0029, catálogo de errores, recorridos, colecciones y documentos de las cuatro) |
| `docs/errores.md` | Nuevo | Catálogo de los `codigo` de ProblemDetail: 49 filas, con los códigos fuera de A.4, los que no tienen prueba y lo que cada dueña tiene que confirmar |
| `docs/integrantes/d/01-esqueleto-ms-observaciones.md` | Modificado | Encabezado (MR !8 y estado); fila de la sección 4 marcada como resuelta; sección 17 con la evidencia de cada punto resuelto |
| `docs/integrantes/d/02-reserva-state.md` | Modificado | Encabezado: MR !13 y estado |
| `docs/integrantes/d/05-reevaluacion-horaria.md` | Modificado | Encabezado (estado); sección 17: R20, `@Lazy` y colección E2E resueltos |
| `docs/integrantes/d/07-readme-general.md` | Modificado | Encabezado: "Continúa: documento 13" |
| `docs/integrantes/d/08-obs-seguridad-commons.md` | Modificado | Encabezado: MR !50 |
| `docs/integrantes/d/13-readme-hito-3.md` | Nuevo | Este documento |

Commits, en orden: `docs(readme)` secciones 1 a 4 → `docs(readme)` estado, colecciones y V9 → `docs(obs-reevaluacion)` encabezados y pendientes de los documentos de D → `docs(errores)` catálogo → `docs(readme)` este documento completo.

## 6. Explicación del código

No aplica: no se tocó código. Lo que importa de cada archivo:

- **README, "Estado".** Cada fila dice qué está hecho, con el MR y la decisión, para que se pueda ir a la fuente. Lo que falta va en una fila "Pendiente", con la dueña.
- **README, "Pruebas de punta a punta".**
  - Una tabla con las cinco colecciones: las cuatro de los procesos y la de APIs externas caídas, pendiente.
  - V9 en su propia subsección, porque usa un pedido de la colección A pero se verifica en los logs de los cuatro contenedores.
  - El proceso A con su detalle: la tabla "Qué prueba" suma una columna con el usuario de cada carpeta, y "Cómo correrla" explica los tres tokens y las seis corridas del *Runner*.
  - B, C y D con un resumen (qué prueba, cómo, qué va a mano) y el enlace al documento de su dueña.
- **`docs/errores.md`.** La tabla tiene una fila por código y servicio, y explica cómo leerla y qué significa cada marca. Después vienen tres secciones que no entran en la tabla: las respuestas del Gateway sin `codigo` conocido, lo que parece un código y no lo es, y la comparación con A.4 y el dominio. Termina con la lista por dueña.
- **Mis documentos.** Lo viejo no se borra: se agrega un renglón "Resuelto" (o "Cambió"), con el MR, el archivo o el test que lo prueba. Así se ve qué faltaba cuando se escribió cada documento y qué lo resolvió.

## 7. Flujo de ejecución

No aplica: no hay pedidos nuevos. El flujo de V9, que el README ahora explica, está en el [documento 10 de B](../b/10-trazabilidad.md), sección 7.

## 8. Interacciones

No aplica: no cambia ninguna llamada entre servicios, a Keycloak ni a APIs externas.

## 9. Persistencia

No aplica.

## 10. Validaciones y reglas

No cambia ninguna. El catálogo dice dónde se responde cada código de regla (R1 a R18) y qué test lo prueba.

## 11. Manejo de errores

No cambia el comportamiento. Lo que esta tarea agrega es el inventario, `docs/errores.md`.

**Cómo se armó:**
- **Los códigos:** busqué cada `codigo` en el código de main de club-commons, el Gateway y los tres servicios. Son las constantes de `CodigosError`, los `new …Exception("CODIGO", …)` y las constantes de cada servicio.
- **Los tests:** busqué cada código en los tests de cada proyecto.
- **Los pedidos:** en las colecciones solo cuenta una aserción `expect(…codigo).to.equal(…)`. Una mención en un comentario no alcanza.
- **Los nombres:** comprobé que cada clase y cada método de test nombrados existen, y que existe cada `.yml`.

**Hallazgos:**
- todos los códigos de A.4 están en el código;
- cinco códigos genéricos de la decisión 0002 no están en A.4;
- `EN_MANTENIMIENTO` no es un código, sino un estado del equipo;
- el `PROHIBIDO` del Gateway no tiene test ni pedido;
- en R9 y R10 se prueba el rechazo, pero no el `codigo`;
- el 500 del Gateway sale sin `codigo` (observado en una corrida, documento 10), y el `codigo` del 404 no está verificado.

## 12. Seguridad

No aplica: no cambia ningún rol ni endpoint. El catálogo lista los 401 y 403 de cada servicio.

## 13. Pruebas

Al ser documentación, la prueba es que lo que dice sea cierto y que los enlaces lleven a algún lado:

- **Enlaces del README:** revisé con un script los enlaces relativos a archivos y las anclas internas, y ninguno está roto. El ancla vieja `#pruebas-de-punta-a-punta-proceso-a` ya no aparece.
- **Enlaces y nombres de `docs/errores.md`:** existen los archivos enlazados, las 20 rutas de `.yml` citadas y cada clase y método de test nombrados. Probé el control con un nombre inventado, y lo detecta.
- **Lo que dicen mis documentos y el README, contrastado con el código y los documentos:**
  - no queda ninguna `UnsupportedOperationException` ni ningún `@Lazy` en ms-observaciones, y `NochesEnLaReevaluacionTest` controla el log;
  - la línea de `avisarVisitante` tiene el formato del contrato, con test y con una línea real del demo;
  - `config/RolesRealmConverter` ya no existe;
  - todas las interfaces con fake tienen su implementación real con `@Profile("!fake")`;
  - el documento `demo` de `noches.yml` entró en el MR !58;
  - las instrucciones de "Cómo correrla" salen del documento 09, sección 13.
- **Cambios por la revisión de B (Milagros) en el MR !72.** Antes de escribir cada uno, comprobé que el test y el punto de la decisión que cita existen y dicen eso:
  - en `docs/errores.md`, `EQUIPO_NO_ENCONTRADO` de `EquipamientoClient` suma el cierre (0015, punto 7; `CierreSesionServiceTest.el404DeEquipoNoSeTraduceYNoGuarda`, que prueba `registrarHoras`) y el evento de la reasignación (0029, punto 1). No hay test del 404 en el evento, y lo dice la fila;
  - `SERVICIO_NO_DISPONIBLE` de `EquipamientoClient` suma el 5xx, la falta del token de servicio, la respuesta incompleta (0022) y el 409 `MODIFICACION_CONCURRENTE` después de los 4 intentos (tabla de la 0006, punto 5; los cuatro tienen test en `EquipamientoClientImplTest`). Suma también el evento (`EventoEquipoControllerTest.unaExcepcionDeServicioNoDisponibleEs503`);
  - `MODIFICACION_CONCURRENTE` de ms-equipamiento suma dos registros a la vez con la misma `reservaId` (0003, punto 7, por la restricción única de `reserva_id`; `ConcurrenciaAdviceTest.laMismaReservaDosVecesALaVezTambienEs409`);
  - `MODIFICACION_CONCURRENTE` de ms-observaciones suma el cierre (0020, punto 6). No hay test del 409 en el cierre manual: `CierreServiceImplTest` prueba el choque de versión en el cierre automático, que no responde 409 sino que lo registra en el log. La fila lo marca sin test;
  - en "Para confirmar", B suma el `TRANSICION_INVALIDA` y el `SERVICIO_NO_DISPONIBLE` del cierre, y el evento de la reasignación;
  - en el README, el resumen del proceso C suma el recorrido 5 (equivalente ocupado por una noche), con las palabras del documento 08 de B. Ahora son diez. La tabla de colecciones suma R20 al proceso C (recorrido 8 y final del recorrido 4, documento 09 de B).
- **Cambios por la revisión de A (Trinidad) en el MR !72.** Con el mismo control que en la revisión de B:
  - en `docs/errores.md`, `SOCIO_NO_ENCONTRADO` de `SociosClient` queda con dos casos de la inasistencia (cancelar tarde, D; cerrar con `asistio: false`, B) y con la traducción a R1 al crear o al modificar (`ReservaService.verificar`, que llama a `consultarElegibilidad`). Suma `SociosClientImplTest.un404EnLaElegibilidadEsSocioNoEncontradoEnUnSoloIntento`, `un404AlRegistrarLaInasistenciaEsSocioNoEncontradoEnUnSoloIntento` y `ReservaServiceModificarTest.siMsSociosNoLoConoceQuedaIgual`;
  - `PROHIBIDO` de ms-observaciones suma `NocheControllerTest.conOtroRolCrearEs403` y `conOtroRolCharlaEs403`;
  - `SOLAPAMIENTO` separa reservas (con pedidos) de noches (solo tests), y precisa el cuándo con `NocheConsultasImpl`: al equipo lo compromete solo una noche PROGRAMADA (`COMPROMETEN_EQUIPO`), y al instructor una PROGRAMADA o en CHARLA (`COMPROMETEN_INSTRUCTOR`). Además de `NocheServicePersistenciaTest`, quedan `NocheControllerTest` y `NocheServiceCrearTest`, que también prueban el código;
  - `VALIDACION` de ms-socios extiende `@IdSocio` a todos los `{id}` de las rutas públicas y al `socioId` de `POST /api/habilitaciones`. Los dos internos (`/internal/socios/{sub}/…`) no usan `@IdSocio`: sus tests prueban una habilitación inválida y un cuerpo inválido, y la fila lo dice;
  - `R18_NOCHE_INICIADA` dice "desde la hora exacta del inicio, o con la noche FINALIZADA" (0026, punto 6), con sus dos tests. El pase a CHARLA también se rechaza desde el inicio (0024, punto 7), y la fila dice lo mismo para los dos;
  - `INSCRIPCION_NO_ENCONTRADA` suma "o es de otra noche" (0026, punto 5), e `INSCRIPCION_DUPLICADA` dice "no cancelada" (0026, punto 4);
  - `SERVICIO_NO_DISPONIBLE` suma la elegibilidad incompleta o sin cuerpo (MR !51), la falta del token de servicio en `SociosClient` y `NocheControllerTest.equipamientoCaidoEs503`;
  - `PROHIBIDO` de ms-socios suma los dos internos. En la inasistencia, el 403 es por no tener el rol SERVICIO. En la elegibilidad, un SOCIO puede pedir la suya, así que el 403 es por pedir la de otro socio o por llamarla como VISITANTE;
  - `TRANSICION_INVALIDA` cita el dominio §11 para la reserva, la 0024, punto 7, para la noche y la 0026, punto 5, para la inscripción;
  - en el README quedó un solo título "Pruebas de punta a punta" (`##`). Su tabla suma las columnas Líder y MR, y la fila Socios públicos, que estaban solo en la tabla del `###` de "Documentación". Ese `###` se borró, y en su lugar queda una línea que enlaza a la sección.
- **Cambios por la revisión de C (Trinidad) en el MR !72.** C confirmó sus filas, con una precisión en las respuestas de error sin `codigo`:
  - el 404 del Gateway en `/internal/**` pasa a "`codigo` no verificado": `GatewayIntegrationTest.rutaInternaNoSeEnrutaConTokenValido` solo hace `expectStatus().isNotFound()`, sin mirar el cuerpo;
  - el 500 del Gateway con un servicio caído queda como "observado, sin `codigo`". Sale del documento 10: la sección 13 registra el 500 en la primera corrida del criterio 1 (bloque del 10/11/2026), y la sección 17, los campos del cuerpo (`timestamp`, `path`, `status`, `error`, `requestId`), sin ProblemDetail. La fila cita el documento y la fecha;
  - con las dos filas así, la sección ya no es solo "sin `codigo`": pasa a llamarse "Respuestas del Gateway sin `codigo` conocido". Se ajustaron con las mismas palabras la línea de C en "Para confirmar" y las menciones de este documento (secciones 5, 11, 15 y 17).

**Lo que no se probó:**
- **No corrí ninguna colección ni levanté el stack** en esta tarea. Lo que el README dice de las corridas sale de los documentos de cada dueña.
- **Las anclas con tilde** (`#proceso-c-cierre-y-reasignación`, `#proceso-b-reevaluación-horaria`, `#proceso-d-noches-públicas`) las revisé con mi propia regla, que imita la de GitLab. Falta hacer clic en ellas en la vista del MR.
- **El cuerpo del 404 del Gateway** en `/internal/**`: no verifiqué si trae `codigo`, y el test de C tampoco lo mira.

## 14. Configuración

No aplica: ningún parámetro, dependencia, variable ni puerto cambia.

## 15. Integración con el resto

- **Usa:** los documentos y las colecciones de las cuatro, las decisiones 0002, 0024 a 0029 y el Anexo A.4.
- **Ofrece:** el README del Hito 3 y `docs/errores.md`, que es el catálogo que pide el plan 8.2, etapa 11 ("D compila el catálogo de errores").
- **Para A:**
  - el punto 14 de la sección 17 de su documento 08 quedó viejo: el README ya explica el alta en dos pasos, en "Usuarios de prueba" (decisión 0023, punto 3);
  - confirmar sus códigos en `docs/errores.md`.
- **Para B:** confirmar sus códigos (los genéricos de commons, ms-equipamiento, el cierre y `EquipamientoClient`).
- **Para C:**
  - el encabezado de su documento 06 dice "MR: pendiente", y se fusionó en el !57;
  - `api-gateway/mvnw` sigue sin permiso de ejecución (modo `100644`);
  - confirmar sus códigos: el 403 del Gateway no tiene test, R9 y R10 no verifican el `codigo`, el 404 del Gateway tiene el `codigo` sin verificar, y el 500 sale sin `codigo`.
- **Plan 10.1:** no se tocó. Las filas que parecen hechas van en la sección 17, para que cada una marque las suyas.

## 16. Relación con el enunciado

- **README y despliegue desde un clon limpio:** el README describe el sistema completo del Hito 3, cómo levantarlo y cómo probar los cuatro procesos. La verificación desde un clon limpio es la tarea siguiente (plan 8.2, etapa 12).
- **Errores coherentes:** el catálogo muestra el mismo formato y los mismos códigos genéricos en los tres servicios, y dónde está probado cada uno (plan 8.2, etapa 11).
- **Trazabilidad:** V9 queda explicado y reproducible desde el README.
- **Documentación técnica:** el índice enlaza los documentos de las cuatro integrantes, las decisiones de la 0001 a la 0029 y la arquitectura.

## 17. Limitaciones y pendientes

**Pasa a la verificación del Hito 3 desde un clon limpio** (tarea aparte de D, después de este MR; plan 8.2, etapa 12):

- seguir "Levantar el sistema desde un clon limpio" tal como está escrito, incluida la nota nueva de `build-all.sh` al traer cambios;
- comprobar en GitLab las anclas con tilde del README (sección 13);
- correr las colecciones con las instrucciones de cada documento y confirmar que el resumen del README coincide con lo que pasa;
- actualizar "Estado al…" con lo que resulte, y la fila 26 del plan 10.1 si la verificación sale bien.

**Pendiente mío para la etapa 11** (plan 8.2, "Validaciones, errores y Swagger"):

- pedidos de colección para `R5_EQUIPO_NO_APTO` y `R5_EQUIPO_NO_OPERATIVO`, en la colección del proceso A. Hoy los prueban `ReservaServiceCrearTest` y `ReservaServiceModificarTest`, sin un pedido por el Gateway.
  - **Resuelto en el [documento 19](19-proceso-a-r5.md)** (`test/d-proceso-a-r5`): `01-hito-1/08-r5-equipo-no-apto` (M31 con el Refractor) y la subcarpeta `01-hito-1/09-r5-equipo-no-operativo` (el instructor rompe el Dobson B, `socio.pleno` recibe el 422 y el instructor lo repara), con su limpieza. En verde por el Gateway el 17/11/2026. `docs/errores.md` y el README ya los nombran.

**Pendiente de otras**, para el mensaje al grupo:

| Dueña | Qué |
|---|---|
| A | Confirmar sus códigos en `docs/errores.md`. El punto 14 de la sección 17 de su documento 08 quedó viejo. Recorrido `proceso-b.md`. Plan 10.1: parecen hechas las filas 2, 5, 20 y 21; la 22 (matriz de autorización) no tiene una evidencia que yo haya visto |
| B | Confirmar sus códigos en `docs/errores.md`. Recorrido `proceso-d.md`. Plan 10.1: parecen hechas las filas 1, 4, 6, 7, 17, 18, 19 y 23 |
| C | Confirmar sus códigos en `docs/errores.md`: el 403 del Gateway sin test, R9 y R10 sin el `codigo` verificado, el 404 del Gateway con el `codigo` sin verificar, y el 500 sin `codigo`. El encabezado de su documento 06 dice "MR: pendiente" (es el !57). `api-gateway/mvnw` sin permiso de ejecución. La colección de APIs externas caídas y el recorrido `proceso-a.md`. Plan 10.1: parecen hechas las filas 3 y 8 a 12; la 24 queda hasta que esté la colección de APIs caídas. **Resuelto en el [documento 21](21-readme-entrega.md)** (`docs/d-readme-entrega`), **el 500 sin `codigo`,** también en las secciones 11, 13 y 15 (líneas 117, 156 y 179): C lo corrigió en el MR !99 (`FallaDestinoGlobalFilter`). Con un servicio de destino caído, el Gateway responde 503 `SERVICIO_NO_DISPONIBLE` con ProblemDetail, probado con `GatewayIntegrationTest.destinoCaidoRespondeProblemDetail503`. C agregó su fila en `docs/errores.md` |
| D (yo) | Plan 10.1: parecen hechas las filas 13 a 16. La 26 (README y despliegue desde un clon limpio) queda para la verificación de la etapa 12 |
| Todas | Plan 10.1, fila 25 (Swagger en los tres servicios): parece hecha; cada una confirma la de su servicio. **Resuelto en el MR !90 ([documento 17](17-validaciones-swagger.md)), para los endpoints de reservas de D:** roles y respuestas en Swagger, `SwaggerReservasTest` y revisión en Swagger UI el 16/11/2026. El pendiente de los pedidos de R5 (arriba) sigue abierto |

"Parecen hechas" quiere decir que lo que figura en esa fila está fusionado en `develop`. No lo verifiqué fila por fila, y cada dueña tiene que marcarla con su evidencia.

**Riesgo conocido:** el README resume las colecciones de otras. Si una dueña cambia la suya, el resumen puede quedar viejo. Por eso tiene poco detalle y enlaza el documento de cada una.
