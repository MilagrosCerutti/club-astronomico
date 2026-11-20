# 21 · README para la entrega: el 503 del Gateway, los recorridos revisados y el estado fuera del plan
Autora: Valentina Bolaño (D) · MR: por abrir · Revisoras: Milagros Cerutti (B), revisora del README y de `proceso-c.md` (plan 7.4), y Trinidad Sivoff (A) y María Trinidad Iglesias (C), porque el MR cambia el plan, que es de las cuatro · Estado: secciones 1 a 4, escritas antes de los cambios · Rama: `docs/d-readme-entrega` · Base: `develop` en `51f4a7c` (merge del MR !100) · Decisiones: no hay una decisión nueva (sección 4); la próxima libre es la 0031 · Continúa: el [documento 20](20-readme-y-resueltos.md) (su pendiente "Estado al…") y las secciones 17 de los documentos [10](10-proceso-b-e2e.md) y [13](13-readme-hito-3.md)

## 1. Objetivo funcional

Dejar la documentación al día con lo que se fusionó después de mi MR !98 (documento 20), y anotar en el plan dónde se lleva el estado del proyecto, como acordó el grupo el 20/11/2026. No cambia ninguna conducta del sistema: es solo documentación.

Son cuatro cosas:

- **El Gateway con un servicio caído.** C fusionó en el MR !99 el commit `7b59279` ("fix(gateway): traduce caidas del destino a 503"). Si el Gateway no puede conectar con el servicio de destino, ahora responde 503 `SERVICIO_NO_DISPONIBLE` con ProblemDetail. Antes respondía un 500 con su cuerpo por defecto. Mi recorrido `proceso-c.md` y la lista "Para confirmar" de `docs/errores.md` todavía hablan del 500, y mis documentos 10 y 13 lo registran como un problema abierto.
- **Los recorridos de los procesos A y D, revisados y corregidos.** C aplicó las correcciones de mi revisión del recorrido A (MR !99). A revisó el recorrido D, y B aplicó sus correcciones (MR !100). El README todavía dice "correcciones pendientes de C" y "revisión de A pendiente".
- **El "Estado al 18/11/2026" del README,** atrasado: no nombra los MR !99, !100 ni !101.
- **El plan sin estado.** La sección 10.1 del plan tiene una columna "Estado" con las 26 funcionalidades en "Pendiente", que nadie actualizó. El grupo acordó que el estado se lleve en un solo lugar, la tabla "Estado" del README, y que el plan apunte ahí.

Al final, quien lea el recorrido del proceso C o el catálogo de errores encuentra lo que de verdad responde el Gateway. El README muestra el estado real al 20/11/2026, y el plan ya no tiene una tabla de estado que contradiga al README.

## 2. Relación con el dominio

- **Dominio §8 (fallas y resiliencia):** cuando ms-socios o ms-equipamiento no responden, "se devuelve un 503 claro". La tabla del §8 no tiene una fila para el Gateway con un servicio de destino caído. El 503 de C sigue el mismo criterio: avisar que el servicio no está disponible, no mostrar un error interno.
- **Plan, Anexo A.4:** `SERVICIO_NO_DISPONIBLE` es el código del 503, y la columna "cuándo" dice "ms-socios o ms-equipamiento no responden". El Gateway usa el mismo código y el mismo HTTP para otro caso, sin cambiar el nombre (sección 4, "Lo que no se hace").
- **Decisión 0002:** el formato ProblemDetail de club-commons (`type`, `title`, `status`, `detail`, `instance`, `codigo`). El Gateway no usa club-commons, pero `FallaDestinoGlobalFilter` escribe los mismos campos, y el test los compara uno por uno.
- **Plan 7.4:** el README lo escribe D y lo revisa B. `proceso-c.md` lo escribe D y lo revisa B. Los recorridos los escribe alguien que no programó el proceso y los revisa su autora principal (proceso A: escribe C, revisa D; proceso D: escribe B, revisa A).
- **Plan 10 (checklist final):** distingue cuatro estados (Implementada, Probada, Integrada y Pendiente). La 10.1 es el seguimiento por funcionalidad, y las 10.2 a 10.6 son las listas que se tildan para la entrega.
- **Plan 8.2, etapa 12:** el despliegue limpio final. Sigue siendo lo único pendiente de la tabla "Estado".

## 3. Responsabilidad arquitectónica

- **Lo que modifico, todo mío:**
  - el README (plan 7.4 y 6.4);
  - `docs/procesos/proceso-c.md`, que escribí yo (plan 7.4);
  - `docs/errores.md`, solo la línea de C en "Para confirmar". El catálogo lo mantengo yo (documento 13), pero cada fila es de la dueña del código, y la fila del 503 del Gateway la escribió C en el MR !99: no la toco;
  - una línea "Resuelto en…" en las secciones 17 de mis documentos 10, 13 y 20.
- **Lo que es de las cuatro:** `docs/plan-v2.md`. Cambio solo la sección 10, con lo que acordó el grupo, y por eso A, B y C revisan el MR.
- **Lo que solo se describe, sin tocarlo:**
  - `FallaDestinoGlobalFilter` y `GatewayIntegrationTest.destinoCaidoRespondeProblemDetail503` (C);
  - los recorridos `proceso-a.md` (C) y `proceso-d.md` (B), y los documentos de A, B y C que nombra el README.
- **No me corresponde, y no lo toco:**
  - los encabezados de los documentos de las demás que quedaron con datos viejos. Van como avisos en la sección 17;
  - si el caso nuevo del 503 tiene que figurar en el Anexo A.4: es del Gateway, o sea de C.
- **Mío, pero en otro MR:** la colección del proceso B (`docs/pruebas/proceso-b/`). Sus pistas y sus Docs dicen que el Gateway responde 500 después de un reinicio. Van en el MR `test/d-proceso-b-503` (sección 4).

## 4. Decisiones de diseño

**El 503 del Gateway**

| Tema | Alternativas | Elegida y por qué |
|---|---|---|
| Qué evidencia se cita | a) "Verificado de punta a punta"; b) "probado con test" | **b).** `destinoCaidoRespondeProblemDetail503` levanta el Gateway con una ruta que apunta a un puerto cerrado y compara el ProblemDetail completo. Prueba el filtro, pero no el caso que vio la colección del proceso B: ms-observaciones reiniciándose dentro del compose. Esa corrida todavía no se hizo |
| La fila de ms-observaciones caído en `proceso-c.md` | a) Borrar la mención; b) cambiarla por el 503, con su MR y su test | **b).** La fila explica qué ve quien hace un cierre manual con ms-observaciones caído. Sigue siendo un error, pero ahora es el 503 de A.4 con ProblemDetail. En la columna "Evidencia", el 500 observado en el documento 10 pasa a ser el antecedente del arreglo |
| La fecha del encabezado de `proceso-c.md` ("Código de `develop` al 15/11/2026") | a) Ponerla al 20/11/2026; b) dejarla y sumar el MR !99 a la línea "Actualizado con…" | **b).** Cambiar la fecha diría que revisé todo el recorrido contra el código de hoy, y solo cambia una fila. La línea "Actualizado con…" ya existe para eso |
| La línea de C en "Para confirmar" (`docs/errores.md`) | a) Dejarla; b) sacar "y el 500 sale sin `codigo`" | **b).** C ya agregó su fila del 503 en el MR !99 y sacó la viñeta del 500 de "Respuestas del Gateway sin `codigo` conocido". Lo único que quedó viejo es mi lista de lo que C tenía que confirmar. Lo demás de su línea (el 403 sin test, el 404 sin el `codigo` verificado, R9 y R10) sigue igual: el 403 y el 404 los comprobé en `GatewayIntegrationTest`, y ningún test de ms-observaciones nombra un `codigo` de R9 ni de R10 |
| Mis documentos 10 y 13, que registran el 500 | a) Reescribir las frases; b) una línea "Resuelto en…" en su sección 17 | **b),** como en los MR anteriores: un documento fusionado cuenta lo que pasó en su momento. Una sola línea por documento cubre todas sus menciones: en el 10, las líneas 238, 276, 336, 474, 492 y 504; en el 13, las líneas 117, 156, 179 y 209 |
| La colección del proceso B (25 archivos con la pista del 500) | a) Cambiarla en este MR; b) en un MR aparte, después de correrla | **b), en `test/d-proceso-b-503`.** Para cambiar las pistas hay que ver el 503 después de un reinicio de ms-observaciones. Sin correrla estaría escribiendo algo que nadie vio. Esa corrida es, además, la prueba en el stack que hoy falta. Queda anotado en la sección 17 de este documento y en la línea "Resuelto en…" del documento 10 |

**El README**

| Tema | Alternativas | Elegida y por qué |
|---|---|---|
| Qué MR se nombran en "Estado" | a) Solo los del pedido (!99 y !100); b) todos los fusionados desde el !98 | **b), en la fila que les corresponde,** con el mismo criterio que el documento 20. Son tres: el !99 (C, Gateway y recorrido A), el !100 (B, recorrido D) y el !101 (C, el registro de las llamadas a Horizons y Open-Meteo) |
| El recorrido del proceso A | a) "Revisado por D"; b) "revisado por D y corregido por C en el MR !99" | **b).** Dice las dos cosas que pide el plan 7.4: quién revisó, y que las correcciones ya están en `develop` |
| El recorrido del proceso D | a) "Revisado por A"; b) "revisado por A y corregido por B en el MR !100" | **b),** por lo mismo. El MR !100 tiene los dos commits de B sobre `proceso-d.md`, y lo fusionó A |
| club-commons en la tabla | a) Ninguna fila, como ahora; b) sumarlo a la fila de infraestructura | **b).** La fila 1 del plan 10.1 es "club-commons 1.0 instalado en `.m2` y usado por los tres servicios", y con la nueva columna del plan necesita una fila del README a la que apuntar. Lo que se escribe sale de `build-all.sh` y de los tres `pom.xml` |
| La fila "Pendiente" | — | **Sigue igual: la etapa 12** (despliegue limpio final y el MR de `develop` a `main` con el tag `entrega-final`) |
| La fecha del título | — | **20/11/2026,** el día de este MR. Las demás filas se revisan contra `develop` en `51f4a7c` |

**El plan, sección 10**

| Tema | Alternativas | Elegida y por qué |
|---|---|---|
| Dónde queda escrito el acuerdo del grupo | a) Una decisión 0031; b) en el mismo plan, con una nota | **b).** No cambia ningún contrato, regla ni nombre: cambia dónde se lleva el seguimiento. Si quedara solo en una decisión, el plan seguiría diciendo lo contrario |
| "Se actualiza en cada hito" (introducción de la sección 10) | a) Dejarla; b) sacarla y dejar las definiciones de los cuatro estados | **b).** La frase dice que el estado se lleva en el plan, y el acuerdo dice que no. Las definiciones quedan, porque son las palabras que usa el README |
| La columna "Estado" de la 10.1 | a) Borrarla; b) reemplazarla por "Fila del README" | **b).** Así cada funcionalidad del plan dice dónde buscar su estado. Cada nombre se copia tal cual de la tabla del README que queda después del paso 3, y se compara uno por uno antes de escribirlo |
| El enlace al README | a) Con ancla (`#estado-al-…`); b) sin ancla | **b).** El título "Estado al…" cambia con cada fecha, y el ancla se rompería en cada actualización |
| Las listas 10.2 a 10.6 | a) Tildar lo que ya está hecho; b) no tocarlas | **b).** Se tildan en la etapa 12, después del despliegue limpio. Queda anotado en la sección 17 |

**Lo que no se hace**

| Tema | Por qué |
|---|---|
| ¿Decisión nueva? | **No.** Ningún contrato del Anexo A ni de `docs/contratos/` cambia de nombre, ni ninguna regla ni texto que compare un test. El acuerdo sobre el estado queda en el plan |
| ¿Se corrige el Anexo A.4 por el caso nuevo del 503? | **No me corresponde.** El Gateway usa el código y el HTTP de A.4 tal cual: lo que se amplía es el "cuándo", que en A.4 dice "ms-socios o ms-equipamiento no responden". Si hay que sumar el Gateway a esa columna lo decide C, que es la dueña. Va como aviso en la sección 17 |
| ¿Se corrigen los documentos de las demás? | **No** (CLAUDE.md, regla 3). Los datos viejos van como avisos en la sección 17 |
