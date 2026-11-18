# 20 · README al día y pendientes resueltos de los MR !92, !93 y !96
Autora: Valentina Bolaño (D) · MR: (por abrir) · Revisora: Milagros Cerutti (B), revisora del README (plan 7.4) y en lugar de C (anillo, plan 6.5), como en los MR !70, !72, !82, !90, !92 y !96, según lo acordado en el grupo · Estado: en curso; paso 1 (el Javadoc y las líneas "Resuelto en…") · Rama: `docs/d-readme-y-resueltos` · Base: `develop` en `e68f979` (merge del MR !96) · Decisiones: no hay una decisión nueva (sección 4); la próxima libre es la 0031 · Continúa: las secciones 17 de los documentos [12](12-reservas-properties-validacion.md), [15](15-reevaluacion-pasos.md) y [16](16-pendientes-documentacion.md), mi revisión del MR !93 de A y el README (documento [13](13-readme-hito-3.md))

## 1. Objetivo funcional

Dejar la documentación al día con lo que se fusionó desde mi última actualización del README (el MR !82, 15/11/2026), y cerrar lo que quedó abierto de mis MR !92 y !96 y de mi revisión del MR !93 de A. No cambia ninguna conducta del sistema: cambia un comentario de código y la documentación.

Son dos cosas:

- **Una frase que no era exacta.** En la revisión del !93 se vio que `NochePublicaServiceImpl.quitarEquipo` (de A) no se corta en la noche que falla: sigue con las demás y lanza al final ([NochePublicaServiceImpl.java:79-93](../../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/noche/NochePublicaServiceImpl.java#L79-L93)). Mi Javadoc de `ReevaluacionService.reasignarReservasDe` y la tabla de la sección 4 de mi documento 15 decían que, cuando falla `quitarEquipo`, cambiaron "las reservas y las noches anteriores a la falla". En realidad las reservas ya se procesaron todas, y cambiaron todas las noches que no fallaron, antes o después de la que falló. Lo mismo pasa con las reservas en el bucle de B, y mi documento 12 decía "las que se reasignaron antes de la falla". Se corrige el Javadoc, y los documentos fusionados suman una línea "Resuelto en…".
- **El README atrasado.** La lista de documentos no tiene nueve documentos de A, B y míos; la tabla "Estado" sigue al 15/11/2026, con el recorrido del proceso D como pendiente aunque B ya lo escribió (MR !85), y no nombra la etapa 11 ni los MR !90, !92, !93 y !94. Se pone al día con lo que hay en `develop`.

Al final, quien abre el README encuentra todos los documentos de las cuatro y el estado real del proyecto, y el comentario del código dice lo que de verdad queda guardado cuando falla `quitarEquipo`.

## 2. Relación con el dominio

- **R20 y decisión 0028:** un equipo que deja de estar operativo se quita de sus noches programadas. Punto 11: cada noche va en su transacción, y una noche que falla no corta a las demás; por eso `quitarEquipo` lanza recién al final. Punto 8: repetir `quitarEquipo` es seguro.
- **R16 y decisión 0027:** la reasignación procesa cada reserva en su transacción. Si una falla, sigue con las demás y lanza al final ([ReasignacionServiceImpl.java:72-93](../../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/reasignacion/ReasignacionServiceImpl.java#L72-L93), de B).
- **Decisión 0029:** antes de R20, la reasignación vuelve a consultar el equipo, y llama a `quitarEquipo` recién después de recorrer todas las reservas (línea 86).
- **Dominio §8:** si un servicio no responde, se sigue con el último estado conocido. Es lo que hace la reevaluación con un equipo que no se puede consultar.
- **Plan 7.2:** cada tarea se documenta con la plantilla de 17 secciones. **Plan 7.4:** el README lo escribe D y lo revisa B; los recorridos de los procesos los escribe alguien que no programó el proceso y los revisa su autora principal (proceso A: escribe C, revisa D; proceso D: escribe B, revisa A).
- **Plan 8.2, etapas 11 y 12:** la etapa 11 pide un 400 probado por endpoint, el mismo ProblemDetail en los tres servicios y Swagger igual a la API. La etapa 12 es el despliegue limpio final, y el plan (5.1, semana 7) lo cierra con el tag `entrega-final` en `main`.

## 3. Responsabilidad arquitectónica

- **Lo que modifico, todo mío:**
  - el Javadoc de `ReevaluacionService` (`reevaluacion/`, plan 2.6);
  - el README (plan 7.4, y la tabla de dueñas de la 6.4: "Las demás escriben en `docs/integrantes/<x>/` y D enlaza");
  - una línea "Resuelto en…" en las secciones 17 de mis documentos 12, 15 y 16.
- **Lo que solo se describe, sin tocarlo:**
  - `NochePublicaServiceImpl.quitarEquipo` (A) y `ReasignacionServiceImpl.procesarEquipoNoOperativo` (B): de ahí sale lo que corrige el Javadoc;
  - los documentos de A, B y C que nombra el README: el README solo los enlaza, con el título de su primera línea.
- **No me corresponde, y no lo toco:**
  - los documentos de las demás que quedaron con datos viejos (encabezados con "Draft", "por abrir" o una revisión pendiente). Van como avisos en la sección 17 de este documento;
  - los recorridos `proceso-a.md` (C), `proceso-b.md` (A) y `proceso-d.md` (B);
  - mi documento 10: su línea 522 cita una sugerencia de B, ya resuelta en el documento 12, y queda como está.

## 4. Decisiones de diseño

**La frase de `quitarEquipo`**

| Tema | Alternativas | Elegida y por qué |
|---|---|---|
| Qué se corrige en el código | a) El Javadoc; b) el Javadoc y el WARN | **a).** El WARN dice "lo que ya se guardó queda así, y sus reservas activas y sus noches se vuelven a revisar en las pasadas siguientes". No habla de "anteriores": es cierto con lo que de verdad pasa, en las tres causas. El que no era exacto es el Javadoc, que explicaba cada causa. Los tests no cambian: ninguno mira el comentario |
| Qué dice el Javadoc nuevo | a) "Todas las noches que no fallaron"; b) además, que las reservas ya se procesaron | **b).** Son dos hechos distintos y los dos importan para leer el WARN: `quitarEquipo` corre después del bucle de las reservas (línea 86 de `ReasignacionServiceImpl`), y dentro de `quitarEquipo` cada noche va en su transacción. Con los dos, se entiende por qué "lo que ya se guardó" puede incluir noches posteriores a la que falló |
| Cómo se corrigen los documentos fusionados | a) Reescribir las frases; b) una línea "Resuelto en…" en su sección 17 | **b),** como en los MR anteriores: un documento fusionado cuenta lo que se decidió en su momento. En el 15, la frase está en la sección 4 y la línea va en la 17, que nombra la fila. En el 12, una sola línea cubre la sección 1 (línea 22, las reservas) y la sección 3 (línea 42, el WARN de A) |
| El documento 12, línea 22 (las reservas) | a) Dejarla, porque el pedido era sobre las noches; b) corregirla en la misma línea | **b).** Es el mismo error con las reservas: el bucle de B tampoco se corta en la que falla. Comprobado en el código de `develop` cuando se fusionó el MR !70 (`1e877bf`): ya seguía con las demás y lanzaba al final, así que la frase no era exacta ni en su momento |
| El documento 10, línea 522 | Corregirla también | **No.** Cita la sugerencia de B tal como llegó, y ya remite al documento 12, que ahora tiene la corrección |
| El documento 16, punto c | Solo "resuelto en el !93" | **Además,** la misma aclaración sobre "anteriores a la falla", porque el punto c usaba esa frase para describir el WARN de A |

**El README**

| Tema | Alternativas | Elegida y por qué |
|---|---|---|
| Qué documentos se suman a la lista | a) Solo los míos; b) todos los que faltan, comparados con `docs/integrantes/` en `develop` | **b).** El README es el índice de todas, y yo soy la que enlaza (plan 6.4). Faltan A 17 a 21, B 13 y 14, y D 18 y 19; C está completa. El título es el de la primera línea de cada documento |
| Los MR que se nombran en "Estado" | a) Solo los cinco del pedido (!90, !92, !93, !94 y !96); b) todos los fusionados desde el !82 | **b), en la fila que les corresponde.** Del !83 al !96 hay MR de las cuatro. Una tabla "Estado" que nombra unos y no otros parecería que los demás no existen |
| La etapa 11 | a) Sumar cada MR a la fila de su servicio; b) una fila "Validaciones y Swagger (etapa 11)" | **b).** La etapa 11 es transversal (plan 8.2): son seis MR de tres integrantes (!86, !87, !89 y !91 de A, !88 de B y !90 mío). Repartidos entre las filas, no se vería que la etapa está hecha |
| El recorrido del proceso A | a) "Escrito por C", como ahora; b) "revisado por D" | **Ninguna de las dos:** "revisado por D después del merge (15/11/2026); correcciones pendientes de C". Revisé el MR !74 después del merge y le pasé las correcciones a C por el grupo, pero el recorrido todavía no las tiene. Decir solo "revisado" daría a entender que ya está como lo pide la revisión |
| El recorrido del proceso D | a) "Escrito por B y revisado por A"; b) "revisión de A pendiente" | **b).** El documento 13 de B dice "Falta la revisión de A", y el README no tiene otra fuente. Que A haya editado `proceso-d.md` después (MR !94 y !95, con permiso de B) no es la revisión del plan 7.4 |
| La fila "Pendiente" | a) Sacarla; b) lo que sigue abierto | **b): la etapa 12.** El despliegue limpio final desde un clon (plan 8.2) y el MR de `develop` a `main` con el tag `entrega-final` (plan 5.1, semana 7). El recorrido del proceso D sale de esta fila, porque ya está escrito |
| La fecha del título | — | **18/11/2026,** el día de este MR |
| Los encabezados de mis documentos 17, 18 y 19 | Corregirlos | **No hace falta:** ya tienen su MR (!90, !92 y !96), y ninguno dice "pendiente" ni "por abrir" |

**Lo que no se hace**

| Tema | Por qué |
|---|---|
| ¿Decisión nueva? | **No.** No cambia ningún contrato del Anexo A ni de `docs/contratos/`, ninguna regla ni ningún texto que un test compare. Es un comentario y documentación |
| ¿Se corrigen los documentos de las demás? | **No** (CLAUDE.md, regla 3). Los datos viejos que encontré van como avisos en la sección 17, para que cada una los corrija en un MR suyo |
