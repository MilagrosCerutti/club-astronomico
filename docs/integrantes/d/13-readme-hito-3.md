# 13 · README del Hito 3, catálogo de errores y pendientes de documentación
Autora: Valentina Bolaño (D) · MR: pendiente · Revisora: Milagros Cerutti (B), en lugar de C (anillo, plan 6.5), como en los MR !65, !68 y !70, según lo acordado en el grupo. A y C confirman sus códigos de `docs/errores.md` · Estado: plan (secciones 1 a 4) · Rama: `docs/d-readme-hito-3` · Tarea: D.4 (plan 3) · Decisiones: no hay una decisión nueva (sección 4); la próxima libre es la 0030 · Continúa: documento 07 (README general, MR !37 y !49)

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
