# 20 · README al día y pendientes resueltos de los MR !92, !93 y !96
Autora: Valentina Bolaño (D) · MR: !98 · Revisora: Milagros Cerutti (B), revisora del README (plan 7.4) y en lugar de C (anillo, plan 6.5), como en los MR !70, !72, !82, !90, !92 y !96, según lo acordado en el grupo · Estado: escrito y verificado contra el código de `develop` en `e68f979`. Solo cambia un comentario de código: ms-observaciones compila y `ReevaluacionServiceTest` da 31 tests, 0 fallos, 0 errores (18/11/2026); la suite completa no se corrió (sección 13) · Rama: `docs/d-readme-y-resueltos` · Base: `develop` en `e68f979` (merge del MR !96) · Decisiones: no hay una decisión nueva (sección 4); la próxima libre es la 0031 · Continúa: las secciones 17 de los documentos [12](12-reservas-properties-validacion.md), [15](15-reevaluacion-pasos.md), [16](16-pendientes-documentacion.md) y [19](19-proceso-a-r5.md), mi revisión del MR !93 de A y el README (documento [13](13-readme-hito-3.md))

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
  - una línea "Resuelto en…" en las secciones 17 de mis documentos 12, 15, 16 y 19.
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
| ¿Se corrigen los documentos de las demás? | **No** (reglas del equipo, regla 3). Los datos viejos que encontré van como avisos en la sección 17, para que cada una los corrija en un MR suyo |

## 5. Estructura de archivos

| Archivo | Nuevo o modificado | Responsabilidad |
|---|---|---|
| `ms-observaciones/src/main/.../reevaluacion/ReevaluacionService.java` | Modificado | Solo el Javadoc de `reasignarReservasDe`, la tercera causa (líneas 206 a 208). El código, el WARN y los tests no cambian |
| `docs/integrantes/d/12-reservas-properties-validacion.md` | Modificado | Una línea "Resuelto en…" en la sección 17, con dos subpuntos: la línea 22 (las reservas) y la línea 42 (el WARN de A) |
| `docs/integrantes/d/15-reevaluacion-pasos.md` | Modificado | Una línea "Resuelto en…" al final de la sección 17, por la fila "Falla `quitarEquipo` en una noche" de la sección 4 |
| `docs/integrantes/d/16-pendientes-documentacion.md` | Modificado | Dos líneas "Resuelto en…" en la sección 17: debajo del punto c (el WARN de A) y debajo de la tabla de avisos (la fila "C y D", mi revisión del MR !74) |
| `docs/integrantes/d/19-proceso-a-r5.md` | Modificado | Una línea "Resuelto en…" en la sección 17, debajo del pendiente "Estado al 15/11/2026" del README |
| `README.md` | Modificado | "Estado al 18/11/2026": las filas de ms-observaciones, noches públicas, recorridos y pendiente, y la fila nueva de la etapa 11. La tabla "Recorridos de los procesos" (filas A, B y D). La lista de documentos: A 17 a 21, B 13 y 14, D 18 a 20 |
| `docs/integrantes/d/20-readme-y-resueltos.md` | Nuevo | Este documento |

Commits:

| # | Commit | Mensaje | Qué lleva |
|---|---|---|---|
| 1 | `4a016bc` | `docs(obs-reevaluacion): documento 20, secciones 1 a 4, Javadoc de reasignarReservasDe y lineas Resuelto en los documentos 12, 15 y 16` | El Javadoc, las cuatro líneas "Resuelto en…" y este documento, secciones 1 a 4 |
| 2 | `bc65870` | `docs(readme): estado al 18/11/2026, fila de la etapa 11, recorridos y documentos que faltaban de A, B y D` | El README |
| 3 | — | El de este documento, secciones 5 a 17 | Este documento completo y la línea "Resuelto en…" del documento 19 |

## 6. Explicación de los cambios

**El Javadoc de `reasignarReservasDe`** ([ReevaluacionService.java:199-214](../../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/reevaluacion/ReevaluacionService.java#L199-L214)). Explica las tres causas por las que `procesarEquipoNoOperativo` puede lanzar, y por qué un solo WARN vale para las tres. Cambia solo la tercera:

| | Texto |
|---|---|
| Antes | "falló quitarEquipo en alguna noche: las reservas y las noches anteriores a la falla ya cambiaron (0028-noches-r19-r20.md, punto 11)." |
| Ahora | "falló quitarEquipo en alguna noche: las reservas ya se procesaron, y quitarEquipo siguió con las demás noches antes de lanzar, así que todas las que no fallaron ya cambiaron, antes o después de la que falló (0028-noches-r19-r20.md, punto 11)." |

Sale de leer dos métodos que no son míos:

- [ReasignacionServiceImpl.java:72-93](../../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/reasignacion/ReasignacionServiceImpl.java#L72-L93) (B): recorre todas las reservas, cada una en su transacción, y recién después consulta el equipo y llama a `quitarEquipo` (línea 86). Si alguna reserva falló, lanza al final (línea 91);
- [NochePublicaServiceImpl.java:79-93](../../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/noche/NochePublicaServiceImpl.java#L79-L93) (A): recorre todas las noches programadas del equipo, cada una en su transacción. Si una falla, escribe su WARN, sigue con las demás y lanza al final (línea 91).

Cuando la excepción llega a `reasignarReservasDe`, ya pasó todo lo anterior. "Anteriores a la falla" no era exacto, porque la falla de una noche no frena a las que vienen después.

**Las líneas "Resuelto en…".** Todas empiezan con "**Resuelto en el [documento 20](20-readme-y-resueltos.md)** (`docs/d-readme-y-resueltos`)", como las de los MR anteriores, y no reescriben nada del documento:

| Documento | Dónde va la línea | Qué resuelve |
|---|---|---|
| 12 | Sección 17, línea 246 | La sección 1, línea 22 ("las que se reasignaron antes de la falla"), y la sección 3, línea 42 (el WARN de A, resuelto en el MR !93) |
| 15 | Sección 17, línea 220 | La fila "Falla `quitarEquipo` en una noche" de la segunda tabla de la sección 4 |
| 16 | Sección 17, línea 344 | El punto c (el WARN de A), con la misma aclaración sobre "anteriores a la falla" |
| 16 | Sección 17, línea 358 | La fila "C y D": revisé el MR !74 después del merge, el 15/11/2026, y las correcciones son de C |
| 19 | Sección 17, línea 367 | El pendiente "Estado al 15/11/2026" del README: se agregó "y por el equipo" sin cambiar la fecha, y quedaba para la próxima revisión del estado, que es la de este MR |

**El README.** El texto de cada fila está en el README, en las líneas que nombra la tabla. De dónde sale cada una:

| Dónde | De dónde sale |
|---|---|
| Fila de ms-observaciones (línea 16) | `CierreProperties` con `@Validated` y `@NotNull Integer` ([CierreProperties.java:16-18](../../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/cierre/CierreProperties.java#L16-L18), B, MR !88); mis documentos 17 (MR !90) y 18 (MR !92) |
| Fila de noches públicas (línea 18) | El documento 20 de A (MR !93) y el campo `inicioAnteriorAlFin` de `NochePedido.isInicioAnteriorAlFin` (MR !94, decisión 0030) |
| Fila de la etapa 11 (línea 20) | La sección 1 de los documentos 17, 18 y 19 de A, 14 de B y 17 mío. No dice "etapa completa": dice qué cubrió cada dueña |
| Fila de recorridos (línea 22) y tabla de recorridos (líneas 671 a 674) | Los encabezados de los recorridos y de los documentos 08 de C y 13 de B, y mi revisión del MR !74 del 15/11/2026 |
| Fila "Pendiente" (línea 24) | Plan 8.2, etapa 12, y plan 5.1, semana 7 (`entrega-final`) |
| Lista de documentos (líneas 699 a 703, 718 y 719, 750 a 752) | El título de la primera línea de cada documento, con los nombres de código entre backticks, como el resto de la lista |

**Lo que se revisó y no cambió en el README:** la fila "Colecciones E2E" y la tabla de colecciones (ya tenían R5 y el MR !96), la tabla de decisiones (ya tenía la 0030), la fila "Verificación del Hito 3" (el recorrido 9 del proceso C sigue sin verificar), y las secciones Swagger y Tests.

## 7. Flujo de ejecución

No cambia ningún flujo. Este es el camino que describe el Javadoc corregido: una pasada de la reevaluación con un equipo que dejó de estar operativo, cuando falla una de sus noches.

```mermaid
sequenceDiagram
    participant R as ReevaluacionService
    participant B as ReasignacionServiceImpl
    participant E as ms-equipamiento
    participant N as NochePublicaServiceImpl
    R->>B: procesarEquipoNoOperativo(equipo)
    loop cada reserva futura activa del equipo
        B->>B: procesar(reserva) en su transacción
    end
    B->>E: obtenerEquipo(equipo)
    E-->>B: sigue sin estar operativo
    B->>N: quitarEquipo(equipo)
    loop cada noche programada con el equipo
        N->>N: aplicarR20(noche) en su transacción
    end
    Note over N: una noche falla, se registra y se sigue con las demás
    N-->>B: IllegalStateException al final
    B-->>R: la excepción sigue de largo
    R->>R: WARN No se terminó de procesar el equipo N
```

1. **Las reservas:** `procesarEquipoNoOperativo` las recorre todas. Las que se reasignan o cancelan quedan guardadas, cada una en su transacción.
2. **La consulta del equipo:** si sigue sin estar operativo, se aplica R20 (decisión 0029).
3. **Las noches:** `quitarEquipo` las recorre todas. La que falla escribe "No se pudo quitar el equipo N de la noche M" y queda PROGRAMADA con el equipo. Las otras, antes o después, quedan sin el equipo.
4. **La excepción:** `quitarEquipo` lanza al final. `procesarEquipoNoOperativo` no la atrapa, y llega a `reasignarReservasDe`, que escribe el WARN y sigue con el próximo equipo.
5. **La pasada siguiente:** la revisión de equipos de `evaluarNochesProximas` encuentra la noche que falló, todavía con el equipo, y vuelve a llamar a `quitarEquipo`, que se puede repetir (0028, punto 8).

## 8. Interacciones

No cambia ninguna llamada entre componentes ni entre servicios.

## 9. Persistencia

No aplica: no cambia ninguna entidad, consulta ni transacción.

## 10. Validaciones y reglas

No cambia ninguna regla. Lo que describe el Javadoc corregido:

| Regla | Qué queda guardado cuando algo falla | Dónde |
|---|---|---|
| R16 (reasignación) | Todas las reservas que no fallaron, antes o después de la que falló. La que falló sigue CONFIRMADA o CONDICIONAL | `procesarEquipoNoOperativo`, decisión 0027 |
| R20 (equipo fuera de las noches) | Todas las noches que no fallaron, antes o después de la que falló. La que falló sigue PROGRAMADA con el equipo | `quitarEquipo`, decisión 0028, punto 11 |
| 0029 (evento atrasado) | Si falla la consulta del equipo, las reservas ya se procesaron y no se llamó a `quitarEquipo` | `sigueNoOperativo` |

## 11. Manejo de errores

El WARN de `reasignarReservasDe` no cambia:

```
No se terminó de procesar el equipo N: lo que ya se guardó queda así, y sus reservas activas y sus noches se vuelven a revisar en las pasadas siguientes
```

Con la tercera causa es cierto tal como está: "lo que ya se guardó" son todas las reservas y todas las noches que no fallaron, y la noche que falló vuelve por la revisión de las noches. Lo controla `ReevaluacionServiceTest` (el texto completo del WARN, y que no aparezca "quedan como estaban"), que no cambia.

## 12. Seguridad

No aplica.

## 13. Pruebas

**Corrida del 18/11/2026, en `ms-observaciones`, después del commit 1:**

| Qué | Comando | Resultado |
|---|---|---|
| Compilar y la clase del Javadoc | `./mvnw test -Dtest=ReevaluacionServiceTest` | Compila, y 31 tests, 0 fallos, 0 errores |

**La suite completa no se corrió.** El único cambio de código es un comentario, que no se compila a nada que un test pueda ver. Además, Docker Desktop no estaba andando, y los tests de repositorio necesitan Testcontainers. La última suite completa sobre `develop` es la de mi revisión del MR !93: 1443 tests, 0 fallos, 0 errores (17/11/2026, en `c6cb3b2`). Entre ese commit y la base de este MR (`e68f979`) solo entró el MR !96, que no cambia código ni tests.

**El README, verificado así:**
- todos los enlaces a `docs/` existen (un script que recorre los `](docs/…)` del README y comprueba cada ruta);
- la lista de documentos de cada integrante coincide con los archivos de su carpeta en `docs/integrantes/`, para A, B, C y D;
- lo que dice cada fila sale de los documentos de cada MR, y lo que es código (el cierre automático y el campo de la franja) se leyó en el código.

**Lo que no se verificó:** el README completo desde un clon limpio. Es la etapa 12, y queda en la fila "Pendiente".

## 14. Configuración

No cambia ninguna dependencia, parámetro ni perfil.

## 15. Integración con el resto

- **No cambia ningún contrato:** ni el Anexo A, ni `docs/contratos/`, ni commons. Ningún test compara el Javadoc.
- **A y B:** el Javadoc describe su código (`quitarEquipo` y `procesarEquipoNoOperativo`) sin tocarlo. Si alguna de las dos cambia el orden o deja de seguir después de una falla, hay que revisar este comentario.
- **El README nombra los documentos y los MR de las cuatro.** No cambia ningún documento de las demás. Los datos viejos que encontré en los suyos van como avisos en la sección 17.
- **B** revisa este MR como revisora del README (plan 7.4).

## 16. Relación con el enunciado

- **Plan 7.2 y 7.4:** cada tarea tiene su documento, y el README enlaza todos. Ahora la lista tiene los documentos de las cuatro.
- **Plan 7.4, recorridos:** la tabla dice quién escribió y quién revisó cada recorrido, y qué falta: la revisión de A en el proceso D y las correcciones de C en el proceso A.
- **Plan 8.2, etapa 11:** el README dice qué cubrió cada dueña. **Etapa 12:** queda como lo único pendiente del estado.
- **Checklist del plan:** "El README alcanza para levantar todo desde cero". Este MR no cambia las instrucciones para levantar el sistema. Lo comprueba la etapa 12.

**Para el oral:** "¿Por qué el WARN era cierto y el comentario no?"

> Porque el WARN no dice cuáles cambiaron: dice que lo que se guardó queda así, y eso es cierto en cualquier caso. El comentario sí lo decía, y decía "las anteriores a la falla". Pero `quitarEquipo` no se corta en la noche que falla: sigue con las demás y lanza al final. Entonces cambian todas las que no fallaron, antes o después.

## 17. Limitaciones y pendientes

**Pendientes**
- **El número del MR (!98):** ya está en el encabezado de este documento, en un commit chico después de abrir el MR, como en los documentos 18 y 19.
- **La etapa 12:** el despliegue limpio final y el MR de `develop` a `main` con el tag `entrega-final`. Está en la fila "Pendiente" del README.
- **"Estado al…" del README:** describe `develop` al 18/11/2026. Hay que volver a revisarlo con los MR que se fusionen después, por lo menos antes de la etapa 12.
  - **Resuelto en el [documento 21](21-readme-entrega.md)** (`docs/d-readme-entrega`): el README pasó a "Estado al 20/11/2026", revisado fila por fila contra `develop` en `51f4a7c`, con los MR !99, !100 y !101. Antes de la etapa 12 se vuelve a revisar si entra otro MR (documento 21, sección 17).

**Riesgos conocidos**
- **El README cita números de MR, decisiones y campos de código.** Si cambia el código de la etapa 11, de las noches o de la reevaluación, hay que revisar sus filas.
- **El Javadoc describe código de A y de B** (sección 15).

**Avisos a otras dueñas, sin pedido de revisión** (van en el texto del MR)
- **A:** los encabezados de sus documentos [18](../a/18-etapa-11-400.md) ("!89 (Draft)") y [19](../a/19-catalogo-etapa-11.md) ("MR: !91 (Draft)") dicen que sus MR son Draft, pero los dos se fusionaron: el !89 el 16/11/2026 (`de2a86c`) y el !91 el 17/11/2026 (`81f946d`). El "MR: (por abrir)" de su [documento 20](../a/20-warn-noches-y-avisos.md) (es el !93) ya se lo pasé en mi revisión del !93.
- **B:** el encabezado de su [documento 13](../b/13-proceso-d.md) dice "Falta la revisión de A". El README pone lo mismo ("revisión de A pendiente"). Cuando A revise `proceso-d.md`, B lo anota en su documento y yo actualizo el README.
- **C:** su [documento 08](../c/08-proceso-a.md) dice "revisión posterior pendiente" y "comentarios de D pendientes". Revisé el MR !74 el 15/11/2026 y le pasé las correcciones por el grupo. Cuando las aplique en su MR, actualiza su documento 08 y yo el README ("correcciones pendientes de C").

**Resuelto en el [documento 21](21-readme-entrega.md)** (`docs/d-readme-entrega`), una frase de la sección 4 (fila "El recorrido del proceso D"): dice que A editó `proceso-d.md` en los "MR !94 y !95", pero según `git log` solo lo editó en el !95 (`c6cb3b2`, 17/11/2026, con los commits `8b354c3`, `04be9be` y `26b135c`). El !94 (`285173a`) no tocó `proceso-d.md`. Apareció al verificar en `git log` los pedidos de la revisión de A del MR !104.
