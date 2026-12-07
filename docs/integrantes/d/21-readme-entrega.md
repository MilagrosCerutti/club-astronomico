# 21 · README para la entrega: el 503 del Gateway, los recorridos revisados y el estado fuera del plan
Autora: Valentina Bolaño (D) · MR: !104 · Revisoras: Milagros Cerutti (B), revisora del README y de `proceso-c.md` (plan 7.4), y Trinidad Sivoff (A) y María Trinidad Iglesias (C), porque el MR cambia el plan, que es de las cuatro · Estado: escrito y verificado contra `develop` en `452578f` (merge del MR !103, traído a la rama con `git merge origin/develop`; antes, el !102 en `3545a75`), con los cambios de la revisión de A. Solo cambia documentación: no cambia código ni tests, y no se corrió ninguna suite (sección 13) · Rama: `docs/d-readme-entrega` · Base: `develop` en `51f4a7c` (merge del MR !100) · Decisiones: no hay una decisión nueva (sección 4); la próxima libre es la 0031 · Continúa: el [documento 20](20-readme-y-resueltos.md) (su pendiente "Estado al…") y las secciones 17 de los documentos [10](10-proceso-b-e2e.md) y [13](13-readme-hito-3.md)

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
- **Lo que es de otra, a pedido de su dueña:** el [documento 13 de B](../b/13-proceso-d.md), solo el encabezado y una línea "Resuelto en…" al final de su 17.1. Lo pidió B, que revisa este MR, y habíamos quedado en que lo hacía yo. No cambia nada más del documento.
- **Lo que es de las cuatro:** `docs/plan-v2.md`. Cambio solo la sección 10, con lo que acordó el grupo, y por eso A, B y C revisan el MR.
- **Lo que solo se describe, sin tocarlo:**
  - `FallaDestinoGlobalFilter` y `GatewayIntegrationTest.destinoCaidoRespondeProblemDetail503` (C);
  - `RegistroLlamadasExternas` (C, MR !101), que el README nombra en la fila de ms-observaciones;
  - `TokenInterceptor`, `EquipamientoHttp` y `EquipamientoClientImpl` (B, MR !10, decisión 0006), que el README describe en la misma fila;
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
| La colección del proceso B (13 archivos con el 500 del Gateway) | a) Cambiarla en este MR; b) en un MR aparte, después de correrla | **b), en `test/d-proceso-b-503`.** Para cambiar las pistas hay que ver el 503 después de un reinicio de ms-observaciones. Sin correrla estaría escribiendo algo que nadie vio. Esa corrida es, además, la prueba en el stack que hoy falta. Queda anotado en la sección 17 de este documento y en la línea "Resuelto en…" del documento 10 |
| La evidencia del 503, después de la revisión de C del !104 | a) Seguir con "probado con test"; b) "probado con test y en el stack el 20/11/2026 (C)" | **b).** C levantó el demo, detuvo ms-observaciones y pidió `GET /api/reservas` por el Gateway con token de socio: respondió 503 con el ProblemDetail completo, y el Gateway escribió el WARN del filtro (sección 13). Reemplaza la elección de la primera fila de esta tabla. La corrida no está en el repositorio: C la pasó en su revisión, y se copia tal cual en la sección 13 |
| ¿La corrida de C vale para el cierre? | a) No, porque C probó un `GET` y el cierre es un `POST`; b) sí | **b).** El 503 no depende de la ruta: `FallaDestinoGlobalFilter` es un `GlobalFilter`, que el Gateway aplica a todas las rutas. Además, el cierre (`POST /api/reservas/{id}/cierre`) entra por la misma ruta `reservas` (`Path=/api/reservas/**`, en el `application.yml` del Gateway) que el `GET /api/reservas` de C |
| La colección del proceso B, después de la corrida de C | a) Ya no hace falta; b) sigue en `test/d-proceso-b-503`, por otra razón | **b).** Ya no hace falta para tener una prueba en el stack: la hizo C. Pero la colección prueba otro caso, el reinicio de ms-observaciones (el servicio arrancando), y no el servicio detenido. Y sus tests dicen 500 |

**El README**

| Tema | Alternativas | Elegida y por qué |
|---|---|---|
| Qué MR se nombran en "Estado" | a) Solo los del pedido (!99 y !100); b) todos los fusionados desde el !98 | **b), en la fila que les corresponde,** con el mismo criterio que el documento 20. Son cuatro: el !99 (C, Gateway y recorrido A), el !100 (B, recorrido D), el !101 (C, el registro de las llamadas a Horizons y Open-Meteo) y el !102 (A, el 503 en las pistas de la colección D y una frase de `proceso-b.md`), que entró después del paso 5 y se trajo con `git merge origin/develop`. Además se nombra el !10 de B, anterior, en la frase de los clientes HTTP (fila 17 del plan, más abajo) |
| El recorrido del proceso A | a) "Revisado por D"; b) "revisado por D y corregido por C en el MR !99" | **b).** Dice las dos cosas que pide el plan 7.4: quién revisó, y que las correcciones ya están en `develop` |
| El recorrido del proceso D | a) "Revisado por A"; b) "revisado por A y corregido por B en el MR !100" | **b),** por lo mismo. El MR !100 tiene los dos commits de B sobre `proceso-d.md`, y lo fusionó A |
| club-commons en la tabla | a) Ninguna fila, como ahora; b) sumarlo a la fila de infraestructura | **b).** La fila 1 del plan 10.1 es "club-commons 1.0 instalado en `.m2` y usado por los tres servicios", y con la nueva columna del plan necesita una fila del README a la que apuntar. Lo que se escribe sale de `build-all.sh` y de los tres `pom.xml` |
| La versión de club-commons | a) "1.0", como la fila 1 del plan 10.1; b) la del código | **b): 1.1.1,** la del `pom.xml` de club-commons y de la propiedad `club-commons.version` de los tres servicios. El README dice lo que hay; la fila 1 del plan nombra la tarea como se planeó |
| Una frase debajo del título (agregada en el paso 3) | a) Nada; b) avisar que el plan apunta a los nombres de las filas | **b).** Con la columna nueva del plan, el README y el plan quedan unidos por los nombres de las filas. Quien mantenga el README tiene que saber que, si cambia un nombre, lo cambia también en el plan |
| La fila 17 del plan ("Clientes HTTP con token de usuaria o de servicio", de B) (agregada en el paso 4) | a) Apuntarla solo a "ms-observaciones: cliente real de ms-socios (`SociosClient`)"; b) sumar una frase a la fila "ms-observaciones: catálogo, …" y apuntarla a las dos | **b).** Ninguna fila del README nombraba `EquipamientoClient` ni el token por método, que son de B: la fila de `SociosClient` habla solo del cliente de A. La frase sale de `TokenInterceptor`, `EquipamientoHttp`, `EquipamientoClientImpl`, `clientes.yml` y la decisión 0006. El MR !10 sale del encabezado del documento 05 de B, y lo confirma la decisión 0006 ("aceptada (MR !10)") |
| La evidencia de las filas 2, 5, 20 y 21 del plan (pedido de A en la revisión) | a) Dejar las filas del README como estaban; b) sumar la evidencia en cada una | **b).** A vio que esas filas del plan apuntaban a filas del README que no mostraban su evidencia: el realm (A, MR !12, decisión 0007), la elegibilidad (A, MR !20) y R4 (A, MR !25), con sus pedidos por el Gateway (D, MR !52; B, MR !62), y la colección D (A, MR !69) con R20 y el último equipo. Cada número y cada fecha se comprobaron en `git log` y en los documentos, no en el comentario (sección 13) |
| Las decisiones de R4 en la fila de ms-socios | a) Solo la 0016, como pedía A; b) la 0012 y la 0016 | **b).** La 0016 modifica la 0012 (puntos 1 y 2) y completa su punto 4. El documento 05 de A usa las dos |
| El estado de cada fila (pedido de A en la revisión) | a) Texto libre, como antes; b) cada fila empieza con uno de los cuatro estados del plan 10, en negrita | **b).** El plan define cuatro estados y la tabla no los usaba. El criterio es el del plan: **Integrada** solo si un pedido de una colección E2E por el Gateway lo demuestra. Once filas son Integrada, Probada o Pendiente. La frase debajo del título del README explica los cuatro |
| Las filas dudosas | a) Bajarlas de estado; b) dejar el estado de lo principal y decir adentro de la fila lo que no llega | **b).** Infraestructura: el 503 del Gateway decía "probado con test, sin una corrida en el stack"; con la corrida de C pasó a "probado con test y en el stack el 20/11/2026 (C)" (tabla del 503, arriba), y la fila ya no es dudosa. ms-observaciones: las partes que tienen solo tests llevan "solo con tests" (la carrera de la 0027, el arranque sin parámetros, el paso propio de los equipos y el registro de llamadas externas). Verificación del Hito 3: queda sin verificar el recorrido 9 del proceso C, y no fue en una máquina distinta, que es la etapa 12 |
| Validaciones y Swagger (etapa 11) | a) Integrada; b) Probada | **b).** Los 400 y Swagger se prueban con los tests de cada servicio. Algunos 400 tienen un pedido de colección, pero no todos |
| La fila de recorridos | a) Integrada; b) Implementada, leída como "escrito"; c) "No aplica: es documentación" | **c).** Los cuatro estados del plan hablan de código. Es la única excepción, y la nota del plan la nombra |
| El MR !95 en los recorridos B y D (pedido de A) | a) "Corregido por A", como pedía A; b) "actualizado por A" | **b).** En `proceso-d.md`, el !95 trajo la 0030 y el WARN del !93, con permiso de B: no fueron correcciones de una revisión. Así lo dice también el encabezado de `proceso-d.md` ("editado por A con permiso de B") |
| El MR !103 de C | — | **En la fila de ms-observaciones:** la reserva FACTIBLE por el Gateway con WireMock, registrada el 20/11/2026. A no lo nombraba, pero entra por el mismo criterio de los demás MR |
| La fila "Pendiente" | — | **Sigue igual: la etapa 12** (despliegue limpio final y el MR de `develop` a `main` con el tag `entrega-final`) |
| La fecha del título | — | **20/11/2026,** el día de este MR. Las demás filas se revisan contra `develop` en `51f4a7c`, y otra vez en `3545a75`, después de traer el MR !102 |
| El MR !102 en la tabla de colecciones (agregado después del paso 5) | a) Cambiar también la fecha de la corrida; b) solo la columna MR | **b).** El !102 cambia las pistas y los Docs de la colección D, pero no hay registro de una corrida nueva: ni el commit `c9eefa3`, ni el documento 13 de A, ni el mensaje del merge la nombran. La corrida sigue siendo la del 10/11/2026 |

**El plan, sección 10**

| Tema | Alternativas | Elegida y por qué |
|---|---|---|
| Dónde queda escrito el acuerdo del grupo | a) Una decisión 0031; b) en el mismo plan, con una nota | **b).** No cambia ningún contrato, regla ni nombre: cambia dónde se lleva el seguimiento. Si quedara solo en una decisión, el plan seguiría diciendo lo contrario |
| "Se actualiza en cada hito" (introducción de la sección 10) | a) Dejarla; b) sacarla y dejar las definiciones de los cuatro estados | **b).** La frase dice que el estado se lleva en el plan, y el acuerdo dice que no. Las definiciones quedan, porque son las palabras que usa el README |
| La columna "Estado" de la 10.1 | a) Borrarla; b) reemplazarla por "Fila del README" | **b).** Así cada funcionalidad del plan dice dónde buscar su estado. Cada nombre se copia tal cual de la tabla del README que queda después del paso 3, y se compara uno por uno antes de escribirlo |
| Cómo se escribe cada nombre de fila | a) Abreviado ("Noches públicas"); b) tal cual, entre comillas | **b).** Tal cual, para que se encuentre con una búsqueda en el README. Entre comillas, porque dos nombres tienen comas adentro y, sin comillas, dos filas seguidas se leerían como una sola lista. Un script compara cada nombre con las filas del README (sección 13) |
| El enlace al README | a) Con ancla (`#estado-al-…`); b) sin ancla | **b).** El título "Estado al…" cambia con cada fecha, y el ancla se rompería en cada actualización |
| Los estados en el plan (pedido de A en la revisión) | a) Solo en el README; b) también una frase en la nota de la 10.1 | **b).** La nota dice que cada fila del README empieza con uno de los cuatro estados de la sección 10, salvo las de documentación. Así, quien lee el plan sabe qué va a encontrar en el README |
| Las listas 10.2 a 10.6 | a) Tildar lo que ya está hecho; b) no tocarlas | **b).** Se tildan en la etapa 12, después del despliegue limpio. Queda anotado en la sección 17 |

**Lo que no se hace**

| Tema | Por qué |
|---|---|
| ¿Decisión nueva? | **No.** Ningún contrato del Anexo A ni de `docs/contratos/` cambia de nombre, ni ninguna regla ni texto que compare un test. El acuerdo sobre el estado queda en el plan |
| ¿Se corrige el Anexo A.4 por el caso nuevo del 503? | **No me corresponde, y no cambia el contrato.** El Gateway responde con el nombre (`SERVICIO_NO_DISPONIBLE`) y el HTTP (503) de A.4, tal cual: ningún cliente tiene que cambiar nada. Lo que se amplía es el "cuándo", que en A.4 dice "ms-socios o ms-equipamiento no responden". Si hay que sumar el Gateway a esa columna lo decide C, que es la dueña. Va como aviso en la sección 17 |
| ¿Se corrigen los documentos de las demás? | **No** (reglas del equipo, regla 3), salvo a pedido de su dueña, como el documento 13 de B (sección 3). Los datos viejos van como avisos en la sección 17 |

## 5. Estructura de archivos

| Archivo | Nuevo o modificado | Responsabilidad |
|---|---|---|
| `docs/procesos/proceso-c.md` | Modificado | La fila "ms-observaciones" de "Qué pasa si cae cada servicio" (línea 519), columnas "Cierre manual" y "Evidencia", y una frase en la línea "Actualizado con…" del encabezado (línea 5). Por la revisión de C: la columna "Evidencia" de esa fila suma la corrida en el stack y por qué vale para el cierre |
| `docs/errores.md` | Modificado | La línea de C en "Para confirmar" (línea 109): sale "y el 500 sale sin `codigo`" |
| `docs/integrantes/d/10-proceso-b-e2e.md` | Modificado | Una línea "Resuelto en…" en la sección 17 (línea 505), debajo de la viñeta del 500 del Gateway. Por la revisión de C, otra debajo: la prueba en el stack la hizo C el 20/11/2026, y la colección sigue pendiente por otra razón |
| `docs/integrantes/d/13-readme-hito-3.md` | Modificado | Una línea "Resuelto en…" dentro de la celda de C de la tabla de pendientes de la sección 17 (línea 209) |
| `docs/integrantes/d/20-readme-y-resueltos.md` | Modificado | Una línea "Resuelto en…" en la sección 17, debajo del pendiente "Estado al…". Otra al final de la sección 17: su sección 4 decía que A editó `proceso-d.md` en los "MR !94 y !95", y fue solo en el !95 |
| `README.md` | Modificado | "Estado al 20/11/2026" y la frase debajo del título (líneas 7 y 9); las filas de infraestructura (13), ms-observaciones (16) y recorridos (22); la fila del proceso D en la tabla de colecciones (347); la tabla de recorridos (671, 672 y 674); el documento 21 en la lista (753). Por la revisión de A: el estado al principio de las doce filas de la tabla "Estado" (líneas 13 a 24), los cuatro estados explicados en la frase debajo del título (línea 9), y la evidencia en las filas de infraestructura, ms-socios, ms-observaciones (el !103), noches, colecciones y recorridos. Por la revisión de C: la fila de infraestructura dice "probado con test y en el stack el 20/11/2026 (C)" |
| `docs/plan-v2.md` | Modificado | La introducción de la sección 10 (línea 960); la nota de la 10.1 (964) y la columna "Fila del README" (líneas 966 a 993). Por la revisión de A, una frase más en la nota: los estados de las filas del README |
| `docs/integrantes/b/13-proceso-d.md` | Modificado, a pedido de B | En el encabezado, "Falta la revisión de A" pasa a "Revisado por A después del merge del !85 y corregido en el !100 (merged)", y una línea "Resuelto en…" al final de la 17.1 con lo mismo. Sale de `git log`: el !85 tiene un solo commit (`6f48885`) y A lo fusionó 12 minutos después (`c9c43a8`, 15/11/2026), con el encabezado que ya decía "Falta la revisión de A" y las preguntas de la 17.1 sin responder; las correcciones llegaron en el !100 (`345b8a7`, 20/11/2026) |
| `docs/integrantes/d/21-readme-entrega.md` | Nuevo | Este documento |

Commits:

| # | Commit | Mensaje | Qué lleva |
|---|---|---|---|
| 1 | `8192c01` | `docs(readme): documento 21, secciones 1 a 4` | Este documento, secciones 1 a 4 |
| 2 | `86c341c` | `docs(obs-cierre): el Gateway responde 503 con un servicio caido en proceso-c, errores y lineas Resuelto en los documentos 10 y 13` | `proceso-c.md`, `errores.md` y las líneas de los documentos 10 y 13 |
| 3 | `6d71273` | `docs(readme): estado al 20/11/2026, 503 del Gateway, club-commons, recorridos A y D corregidos y documento 21` | El README |
| 4 | `281b608` | `docs(plan): la seccion 10.1 apunta a la tabla Estado del README, y el README nombra los clientes HTTP de B` | El plan y la frase de los clientes HTTP en el README |
| 5 | `dac3930` | `docs(readme): documento 21, secciones 5 a 17, avisos a A, B y C, y linea Resuelto en el documento 20` | Este documento completo y la línea "Resuelto en…" del documento 20 |
| — | `1f68184` | Merge de `origin/develop` en la rama, sin conflictos | Trae el MR !102 de A (`c9eefa3` y `6cd3eed`) |
| 6 | `2f74617` | `docs(readme): MR !102 en recorridos y colecciones, y documento 21 al dia con develop y 13 archivos de la coleccion B` | El README (líneas 22, 347 y 672) y este documento al día con `3545a75` |
| 7 | `bca7868` | `docs(readme): numero del MR !104 en el documento 21` | El número del MR en el encabezado de este documento |
| 8 | `697bf0c` | `docs(obs-noches): revision de A en el encabezado y la seccion 17 del documento 13 de B, a pedido de B` | El documento 13 de B y este documento (secciones 3, 4, 5 y 17) |
| — | `64f5e8a` | Merge de `origin/develop` en la rama | Trae el MR !103 de C (`0073ff9` y `37ee48c`) |
| 9 | — | `docs(readme): estados del plan en la tabla Estado y evidencia pedida por A en la revision del !104` | El README y la nota del plan |
| 10 | — | `docs(readme): documento 21 con la revision de A del !104 y linea Resuelto en el documento 20` | Este documento (secciones 4, 5, 13 y 17) y la línea del documento 20 |
| 11 | — | `docs(obs-cierre): el 503 del Gateway probado en el stack por C, en proceso-c, README y documentos 10 y 21` | `proceso-c.md`, el README, la línea del documento 10 y este documento (secciones 4, 5, 6, 13 y 17) |

## 6. Explicación de los cambios

**El 503 del Gateway en `proceso-c.md`** (línea 519). La fila dice qué pasa con cada flujo del proceso C cuando ms-observaciones está caído. Solo cambia la columna del cierre manual, que es el único flujo que entra por el Gateway:

| | Cierre manual con ms-observaciones caído |
|---|---|
| Antes | "responde **500** con su cuerpo por defecto, sin el ProblemDetail de A.4 (lo vio la colección del proceso B durante un reinicio; aviso para C en el documento 10, sección 17)" |
| Ahora | "responde **503** `SERVICIO_NO_DISPONIBLE` con ProblemDetail (`FallaDestinoGlobalFilter`, C, MR !99). Antes del MR !99 respondía 500 con su cuerpo por defecto, sin ProblemDetail: lo vio la colección del proceso B durante un reinicio (documento 10, sección 17)" |

En la columna "Evidencia", el 503 queda "probado con test (`GatewayIntegrationTest.destinoCaidoRespondeProblemDetail503`, con una ruta que apunta a un puerto cerrado) y en el stack el 20/11/2026 (C, con ms-observaciones detenido)", con por qué el `GET` de C vale para el cierre. Hasta la revisión de C decía "sin una corrida con ms-observaciones detenido". Las otras dos columnas no cambian: el evento y el cierre automático no pasan por el Gateway.

Sale de leer [FallaDestinoGlobalFilter.java](../../../api-gateway/src/main/java/ar/edu/utn/frc/club/gateway/config/FallaDestinoGlobalFilter.java) (C):
- es un `GlobalFilter` con `Ordered.HIGHEST_PRECEDENCE`: envuelve a todos los demás filtros de la ruta, incluido el que hace la llamada al servicio;
- si la cadena termina con un error, busca en las causas una de cinco excepciones de transporte: `WebClientRequestException`, `ConnectException`, `UnknownHostException`, `SocketTimeoutException` y `TimeoutException`. Con el contenedor detenido, el nombre del servicio no se resuelve (`UnknownHostException`); mientras arranca, nadie atiende el puerto (`ConnectException`);
- si es una de esas y la respuesta todavía no empezó a salir, escribe un WARN con la causa y responde el 503. Si no, deja pasar el error como estaba.

**Las líneas "Resuelto en…".** Todas empiezan con "**Resuelto en el [documento 21](21-readme-entrega.md)** (`docs/d-readme-entrega`)", como las de los MR anteriores, y no reescriben nada del documento:

| Documento | Dónde va la línea | Qué resuelve |
|---|---|---|
| 10 | Sección 17, línea 505 | El 500 del Gateway, también en las líneas 238, 276, 336, 474 y 492. Dice que la colección sigue pendiente |
| 13 | Sección 17, celda de C de la tabla de pendientes (línea 209) | "El 500 sin `codigo`", también en las líneas 117, 156 y 179. Va dentro de la celda, como la línea "Resuelto en el MR !90" de la fila "Todas" de la misma tabla |
| 20 | Sección 17, debajo del pendiente "Estado al…" | El README describía `develop` al 18/11/2026 y quedaba para volver a revisarlo con los MR siguientes. Ahora está al 20/11/2026, con los MR !99, !100 y !101 |

**El README.** El texto de cada fila está en el README, en las líneas de la sección 5. De dónde sale cada una:

| Dónde | De dónde sale |
|---|---|
| Frase debajo del título (línea 9) | La columna nueva del plan 10.1 |
| Fila de infraestructura (línea 13) | `scripts/build-all.sh` (instala club-commons con `clean install`), el `pom.xml` de club-commons (1.1.1) y la propiedad `club-commons.version` de los tres servicios. El 503: el commit `7b59279` y su test |
| Fila de ms-observaciones (línea 16), los clientes HTTP | `TokenInterceptor` (líneas 50 y 51: `GET` y `JwtAuthenticationToken`), `EquipamientoHttp` (`@Retry` y `@CircuitBreaker`, líneas 46 y 47), `clientes.yml` (`max-attempts: 4`), `EquipamientoClientImpl` (línea 78, `ServicioNoDisponibleException`), la decisión 0006 (puntos 1, 2 y 5) y el encabezado del documento 05 de B (MR !10) |
| Fila de ms-observaciones (línea 16), el registro de llamadas externas | `RegistroLlamadasExternas` (C, MR !101): INFO si la respuesta es 2xx, WARN si es otro estado o si falla, con el destino sin parámetros y la duración en milisegundos |
| Recorridos (líneas 22, 671 y 674) | Los merges `eeafca7` (MR !99, 18/11/2026) y `51f4a7c` (MR !100, 20/11/2026), y los commits de cada uno sobre `proceso-a.md` (`c5be951`) y `proceso-d.md` (`345b8a7` y `42effed`) |
| Recorrido del proceso B (líneas 22 y 672) | El merge `3545a75` (MR !102, 20/11/2026) y su commit `6cd3eed`, que cambia una frase de `proceso-b.md`: las noches que no fallaron "quedan con R20 aplicada: sin el equipo, o en CHARLA si era el último" |
| Colección del proceso D (línea 347) | El commit `c9eefa3` (MR !102): en 12 pedidos y en `opencollection.yml`, el 500 del Gateway pasa a 503 `SERVICIO_NO_DISPONIBLE`. La fecha de la corrida no cambia (sección 4) |

**Lo que se revisó y no cambió en el README:** las filas de ms-equipamiento, ms-socios, cliente real de ms-socios, noches públicas, trazabilidad, etapa 11, colecciones E2E, verificación del Hito 3 y pendiente. Ninguno de los MR !99 a !102 las toca: el !102 es solo texto de la colección D y de `proceso-b.md`, sin código, y la fila "Colecciones E2E" nunca nombró el 500. La refactorización de `CatalogoController` a `ResponseEntity` (MR !101) no cambia ninguna respuesta, y no se nombra.

**El plan.** Cambian dos cosas:
- **La introducción de la sección 10:** sale "Se actualiza en cada hito;". Quedan las definiciones de los cuatro estados y la regla "nada pasa a Integrada sin un pedido de la colección E2E que lo demuestre", que sigue valiendo, aunque el estado se escriba en el README;
- **la 10.1:** la nota "Dónde está el estado", con el acuerdo del 20/11/2026 y el enlace `../README.md`, y la columna "Fila del README" en lugar de "Estado". Las 26 filas tienen valor. Las que no tienen una fila propia en el README apuntan a dos: la 17 (los clientes HTTP), la 23 (servicios internos caídos), la 24 (APIs externas caídas) y la 26 (README y despliegue: "Verificación del Hito 3" y "Pendiente").

## 7. Flujo de ejecución

No cambia ningún flujo. Este es el camino que ahora describe la fila de `proceso-c.md`: un cierre manual por el Gateway con ms-observaciones caído.

```mermaid
sequenceDiagram
    participant I as Instructor
    participant G as Gateway
    participant F as FallaDestinoGlobalFilter
    participant O as ms-observaciones
    I->>G: POST /api/reservas/{id}/cierre con JWT
    G->>G: filtro de seguridad valida el JWT
    G->>F: ruta reservas
    F->>O: reenvía el pedido
    O--xF: no hay conexión (contenedor detenido o arrancando)
    F->>F: WARN 503 al conectar con el servicio de destino
    F-->>I: 503 SERVICIO_NO_DISPONIBLE con ProblemDetail
```

1. **La seguridad va primero:** sin un token válido, el Gateway responde 401 antes de elegir la ruta, y no llega a intentar la conexión.
2. **La ruta:** `/api/reservas/**` va a ms-observaciones.
3. **La conexión falla:** si el contenedor está detenido, el nombre `ms-observaciones` no se resuelve; si está arrancando, nadie atiende el puerto.
4. **El filtro:** reconoce la falla de transporte, escribe el WARN y responde el 503. La reserva no cambia, porque el pedido nunca llegó al servicio.

## 8. Interacciones

No cambia ninguna llamada entre componentes ni entre servicios.

## 9. Persistencia

No aplica: no cambia ninguna entidad, consulta ni transacción.

## 10. Validaciones y reglas

No cambia ninguna regla. Lo que dice ahora la documentación sobre los servicios caídos, comparado con el dominio:

| Caso | Qué pasa | De dónde sale |
|---|---|---|
| ms-socios o ms-equipamiento no responden al reservar | 503 `SERVICIO_NO_DISPONIBLE` (`SociosClient` y `EquipamientoClient`) | Dominio §8 y Anexo A.4 |
| ms-observaciones caído, pedido por el Gateway | 503 `SERVICIO_NO_DISPONIBLE` (el Gateway) | `FallaDestinoGlobalFilter` (MR !99). El dominio §8 no tiene una fila para este caso, y la columna "cuándo" de A.4 no lo nombra (sección 17, aviso a C) |

## 11. Manejo de errores

El 503 del Gateway, tal como lo compara `destinoCaidoRespondeProblemDetail503`, con `Content-Type: application/problem+json`:

```json
{
  "type": "https://club-astronomico.local/errores/servicio-no-disponible",
  "title": "Servicio no disponible",
  "status": 503,
  "detail": "El servicio de destino no está disponible",
  "instance": "/pruebas/destino-caido",
  "codigo": "SERVICIO_NO_DISPONIBLE"
}
```

El `detail` no dice qué servicio ni por qué: la causa queda solo en el WARN del Gateway, y así no se le muestran al cliente nombres ni puertos internos. En el sistema real, `instance` es la ruta del pedido (por ejemplo, `/api/reservas/7/cierre`).

## 12. Seguridad

No cambia. El 503 sale recién después de validar el JWT: un pedido sin token sigue recibiendo el 401 del Gateway (sección 7, paso 1).

## 13. Pruebas

**No se corrió ninguna suite.** El MR solo cambia documentación: ningún archivo que se compile ni ningún test. El 503 lo prueba el test de C, que ya corrió en su MR (documento 01 de C, sección 13: 13 tests, 0 fallos, 18/11/2026).

**Verificado así, el 20/11/2026:**

| Qué | Cómo | Resultado |
|---|---|---|
| Los nombres de la columna "Fila del README" | Un script saca los nombres entre comillas de la 10.1 y busca cada uno, como texto exacto, entre las filas de la tabla "Estado" del README | Los 11 nombres distintos coinciden; las 26 filas tienen valor. Se corrió después de los pasos 4 y 4 b (la frase de los clientes HTTP) |
| Los enlaces del README | Un script recorre los `](docs/…)` y comprueba que exista cada ruta | Todos existen |
| La lista de documentos | La lista de cada integrante del README contra los archivos de su carpeta en `docs/integrantes/` | Coinciden para A, B, C y D |
| El ancla vieja | Búsqueda de `estado-al-` en todos los `.md` del repositorio | Ningún enlace la usa |
| El 500 del Gateway | Búsqueda de "500" en `errores.md`, `proceso-c.md` y mis documentos | Solo queda el 500 `ERROR_INTERNO`, que es otra cosa, y las menciones de los documentos 10 y 13, con su línea "Resuelto en…" |
| Las líneas que citan los "Resuelto en…" | Cada número de línea contra los títulos de las secciones | Coinciden. La línea 474 del documento 10 está en la sección 13: lo había puesto en la 15 y lo corregí antes del commit |
| El MR !102, después de traer `develop` | Los dos commits de A (`c9eefa3` y `6cd3eed`), el mensaje del merge `3545a75`, el documento 13 de A y las líneas 563 y 581 de `proceso-d.md` | Cambia la fila de proceso B en los recorridos y la columna MR de la colección D. No hay registro de una corrida con el 503 (sección 4) |
| Cuántos archivos de la colección B dicen 500 | `git grep` de "500 del Gateway", "responde 500" y "da 500" en `docs/pruebas/`, en `51f4a7c` (antes del !102) y ahora; y "500" junto a "Gateway" en `docs/pruebas/proceso-b/` | Son 13 en la colección B. El "25" de la primera versión de este documento sumaba también los 13 de la colección D, que A ya cambió en el !102 |
| Los números de MR y las fechas de la revisión de A | Cada merge de `develop` con su número de MR (el "See merge request" del mensaje) y su fecha; los encabezados de las decisiones 0007, 0012, 0016 y 0028 y de los documentos 04, 05, 13 y 14 de A, 08 y 13 de B y 09 y 14 míos; `start-dev --import-realm` en el compose; los usuarios del realm | Todo lo que pedía A coincide: !12 (27/10), !20 (02/11), !25 (03/11), !52 (09/11), !62 y !69 (10/11), !75 (14/11), !95 (17/11), !97 (18/11), las corridas de la colección D del 10/11 (A) y del 15/11 (D, pasos 38 a 43 OK), y diez usuarios más la cuenta de servicio. Dos matices (la 0012 junto a la 0016, y "actualizado" para el !95) y un MR que faltaba (!103), en la sección 4 |
| El estado al principio de cada fila | Un script toma la segunda columna de cada fila de la tabla "Estado" y muestra lo que está en negrita al principio | Las doce filas empiezan con su estado: nueve Integrada, una Probada, una Pendiente y la de recorridos con "No aplica: es documentación" |
| Los nombres de fila, después de agregar los estados | El mismo script de antes, que compara la columna del plan con la primera columna del README | Los 11 nombres coinciden y las 26 filas tienen valor: el estado va en la segunda columna, así que los nombres no cambiaron |
| Lo que dice cada frase del README | Se leyó en el código: `FallaDestinoGlobalFilter`, `RegistroLlamadasExternas`, `TokenInterceptor`, `EquipamientoHttp`, `EquipamientoClientImpl`, `clientes.yml`, `build-all.sh` y los cuatro `pom.xml` | Coincide |

**La corrida de C en el stack, el 20/11/2026.** La hizo C, no yo, y la pasó en su revisión del MR !104. Se copia tal cual la pasó. C levantó el demo, detuvo ms-observaciones e hizo `GET /api/reservas` por el Gateway, con token de socio.

Respuesta:

```
HTTP/1.1 503 Service Unavailable, Content-Type: application/problem+json
{"type":"https://club-astronomico.local/errores/servicio-no-disponible",
"title":"Servicio no disponible","status":503,
"detail":"El servicio de destino no está disponible",
"instance":"/api/reservas","codigo":"SERVICIO_NO_DISPONIBLE"}
```

Log del Gateway, con traceId:

```
WARN … FallaDestinoGlobalFilter : 503 al conectar con el servicio de destino
para GET /api/reservas
```

El cuerpo coincide, campo por campo, con el que compara `destinoCaidoRespondeProblemDetail503` (sección 11), salvo `instance`, que es la ruta del pedido. El WARN es el que escribe `FallaDestinoGlobalFilter.responder`. Hasta esta revisión, esta sección decía que no había registro de una corrida en el stack, tampoco en el MR !102.

**Lo que no se verificó:**
- **el 503 con ms-observaciones reiniciándose** (el servicio arrancando, todavía sin atender): la corrida de C fue con el servicio detenido, que es otro caso para el filtro. Es lo que prueba la colección del proceso B, y va en `test/d-proceso-b-503` (sección 17);
- **cómo se ven en GitLab** la tabla nueva de la 10.1 y el diagrama de la sección 7. El diagrama no tiene ninguna nota, así que no tiene el problema de las notas con "@";
- **el README completo desde un clon limpio:** es la etapa 12.

## 14. Configuración

No cambia ninguna dependencia, parámetro ni perfil.

## 15. Integración con el resto

- **No cambia ningún contrato:** ni el Anexo A, ni `docs/contratos/`, ni commons. El 503 del Gateway usa el nombre y el HTTP de A.4.
- **El README y el plan quedan unidos por los nombres de las filas.** Si alguien cambia el nombre de una fila del README, tiene que cambiarlo también en la columna del plan. Lo dice la frase debajo del título del README.
- **El README describe código de B y de C:** los clientes HTTP (B) y `RegistroLlamadasExternas` y el 503 del Gateway (C). Si cambia ese código, hay que revisar esas frases.
- **Revisoras:** B, por el README y `proceso-c.md` (plan 7.4) y porque la frase de los clientes HTTP describe su código. A y C, porque el MR cambia el plan, que es de las cuatro.

## 16. Relación con el enunciado

- **Plan 10.3, "El README alcanza para levantar todo desde cero":** este MR no cambia cómo se levanta el sistema. Lo comprueba la etapa 12.
- **Plan 10.3, recorridos:** la tabla del README dice que los cuatro están escritos por una no autora, revisados por la autora y con las correcciones en `develop`.
- **Plan 10.2, "APIs REST con … errores":** el catálogo de errores y el recorrido del proceso C dicen lo que de verdad responde el Gateway con un servicio caído.
- **Plan 10.1:** el seguimiento por funcionalidad apunta a un solo lugar, el README, y ya no hay dos tablas que digan cosas distintas.

**Para el oral:** "¿Por qué el plan ya no tiene el estado?"

> Porque había dos lugares para lo mismo: la columna "Estado" del plan, con todo en "Pendiente" desde el principio, y la tabla del README, que yo actualizo en cada hito. Dos tablas terminan diciendo cosas distintas. El grupo acordó dejar una sola, la del README, y que el plan diga en qué fila buscar cada funcionalidad. Un script comprueba que esos nombres existan tal cual.

**Para el oral:** "¿El 503 del Gateway cambia el contrato?"

> No. Usa el mismo `codigo` y el mismo HTTP del Anexo A.4, así que ningún cliente cambia nada. Lo que A.4 no dice es que también lo responde el Gateway: su columna "cuándo" nombra solo a ms-socios y ms-equipamiento. Ampliarla lo decide C, que es la dueña del Gateway.

## 17. Limitaciones y pendientes

**Pendientes**
- **El número del MR (!104):** ya está en el encabezado de este documento, en un commit chico después de abrir el MR, como en los documentos 18 a 20.
- **La colección del proceso B con el 503,** en el MR `test/d-proceso-b-503`, después de esta tarea y antes del despliegue limpio. Hay que correr la colección, reiniciar ms-observaciones, ver el 503 y recién entonces cambiar los textos. **Cambió la razón después de la revisión de C:** la prueba en el stack con ms-observaciones detenido ya la hizo C el 20/11/2026 (sección 13). Lo que falta es otro caso: la colección prueba el reinicio de ms-observaciones (el servicio arrancando), no el servicio detenido, y sus tests dicen 500.
  - **Qué hay que cambiar: 13 archivos de `docs/pruebas/proceso-b/`.** En 12, las pistas de los tests y los Docs de los pedidos que van después de un reinicio de ms-observaciones dicen que el Gateway responde 500. El otro es `05-reacomodo-vencido/05-socios-disponible.yml` (línea 51): mientras ms-socios arranca, el Gateway también responde 503, porque la ruta `/api/socios` se queda sin destino.
  - **El modelo es el MR !102 de A en la colección D** (`c9eefa3`): en el mapa `pistas` de cada test, la clave `500` pasó a `503`, y en los Docs, "da 500 del Gateway, sin `codigo`" pasó a "da 503 `SERVICIO_NO_DISPONIBLE` del Gateway". A no corrió la colección ni actualizó su documento 13.
  - **Conviene la pista que distingue por el `detail`,** como hizo A en los pedidos de crear una noche y de inscribirse, porque `POST /api/reservas` también puede dar 503 por ms-socios o por ms-equipamiento. Con "El servicio de destino no está disponible", el 503 es del Gateway. Con "ms-socios no está disponible" o "ms-equipamiento no está disponible", es de ese servicio: commons usa el mensaje de la excepción como `detail` (`Problemas.desde`), y esos son los mensajes de `SociosClientImpl` y `EquipamientoClientImpl`.
  - **Resuelto en el [documento 22](22-proceso-b-503.md)** (`test/d-proceso-b-503`): el 503 se vio en el stack el 21/11/2026 con el servicio arrancando (ms-observaciones en 1.1 y 1.2, ms-socios en 5.5), y los 13 archivos cambiaron con el modelo del !102 y la pista que distingue por el `detail`. En los tres casos la causa fue la conexión rechazada. `UnknownHostException` no apareció, así que lo que dice la sección 6 del servicio detenido (línea 149) sigue leído del código. **En 5.4 apareció una tercera causa,** `NoRouteToHostException`, que el filtro no reconoce: en un reinicio en que el contenedor volvió con otra IP, el Gateway respondió 500 sin `codigo` durante unos minutos. El aviso a C está en el documento 22, sección 17. Vale también para "Lo que no se verificó" de la sección 13 (línea 283).
  - **Resuelto en el !107 de C (`fix/c-gateway-sin-ruta-al-destino`, `d19addd`):** ahora ese caso responde 503; probado con test, no visto en el stack. Detalle en el [documento 22](22-proceso-b-503.md), sección 17.
- **La etapa 12** (despliegue limpio final, plan 8.2):
  - las listas 10.2 a 10.6 del plan no se tocaron en este MR: se tildan después del despliegue limpio;
  - la fila "Pendiente" del README sigue con la etapa 12 y el MR de `develop` a `main` con el tag `entrega-final` (plan 5.1);
  - antes, se vuelve a revisar el "Estado al…" del README si entra otro MR.

**Resuelto en la revisión de A del MR !104** (commits 9 y 10): la evidencia de las filas 2, 5, 20 y 21 del plan en el README, el !95 en los recorridos, el estado al principio de cada fila de la tabla "Estado" y los cuatro opcionales (los Docs y las pistas del !102, la matriz en verde el 14/11, el !97 y el !103). Qué se eligió y por qué, en la sección 4.

**Resuelto en la revisión de C del MR !104** (commit 11): el 503 del Gateway queda probado con test y en el stack el 20/11/2026 (C), en `proceso-c.md`, en la fila de infraestructura del README y en la línea del documento 10. La corrida está en la sección 13, y por qué vale para el cierre, en la sección 4.

**Riesgos conocidos**
- **Los estados de la tabla "Estado" hay que mantenerlos.** Cuando una parte que hoy tiene "solo con tests" tenga un pedido de colección, o cuando entre una funcionalidad nueva, hay que revisar el estado y el texto de su fila. El criterio es el del plan: Integrada solo con un pedido de una colección E2E por el Gateway.
- **La frase de los clientes HTTP describe código de B** (`TokenInterceptor`, `EquipamientoHttp`, `EquipamientoClientImpl` y la decisión 0006). B la confirma en la revisión de este MR. Si B cambia ese código, hay que revisar la frase.
- **El README describe código de C:** el 503 del Gateway y `RegistroLlamadasExternas`.
- **Los nombres de las filas del README los usa el plan.** Si cambia uno, hay que cambiarlo en la columna de la 10.1. El script de la sección 13 sirve para comprobarlo.

**Avisos a otras dueñas, sin pedido de revisión** (van en el texto del MR)
- **C:**
  - **la línea 607 del README** (los diagramas C1 y C2) no se toca en este MR: la arregla C en su MR `docs/c-revision-c2`, que se fusiona después del !104. Sin pedido de cambio;
  - **la fila del 503 del Gateway en [`docs/errores.md`](../../errores.md)** (la escribió C en el MR !99) cita solo `GatewayIntegrationTest.destinoCaidoRespondeProblemDetail503`. Puede sumar su corrida en el stack del 20/11/2026 (sección 13) en el !105. Sin pedido de cambio;
  - **el Anexo A.4 y el 503 del Gateway:** el Gateway responde `SERVICIO_NO_DISPONIBLE` con 503 (MR !99), el mismo nombre y el mismo HTTP de A.4, así que **no cambia el contrato.** La columna "cuándo" de A.4 dice "ms-socios o ms-equipamiento no responden" y no nombra al Gateway. Si se amplía, lo decide C;
  - el encabezado de su [documento 08](../c/08-proceso-a.md) dice "MR de seguimiento pendiente": es el !99, fusionado el 18/11/2026 (`eeafca7`);
  - el encabezado de [`proceso-a.md`](../../procesos/proceso-a.md) dice "Código de `develop` al 13/11/2026", pero el recorrido se actualizó en el MR !99 (18/11/2026).
- **B:** el encabezado de su [documento 13](../b/13-proceso-d.md) decía "Falta la revisión de A". A revisó `proceso-d.md` después del merge del !85, y las correcciones de B entraron en el MR !100 (`51f4a7c`, 20/11/2026). El README ya lo dice.
  - **Resuelto en este MR, a pedido de B:** el encabezado dice "Revisado por A después del merge del !85 y corregido en el !100 (merged)", y hay una línea "Resuelto en…" al final de su 17.1 (sección 5).
  - el encabezado de su [documento 08](../b/08-proceso-c-e2e.md) dice "MR: pendiente", pero el !62 se fusionó el 10/11/2026 (`c252f16`). Apareció al verificar la evidencia de R4 que pidió A.
  - las líneas 563 y 581 de [`proceso-d.md`](../../procesos/proceso-d.md) dan como evidencia del 503 del Gateway solo el test: la 563 cita `destinoCaidoRespondeProblemDetail503`, y la 581 agrega "sin corrida de punta a punta". Desde el 20/11/2026 también está la corrida de C en el stack, con ms-observaciones detenido (sección 13). Sin pedido de cambio.
- **A:**
  - el encabezado de su [documento 19](../a/19-catalogo-etapa-11.md) dice "MR: !91 (Draft)", pero el !91 se fusionó el 17/11/2026 (`81f946d`). Ya estaba en los avisos del documento 20;
  - la línea 402 de su [documento 13](../a/13-noches-e2e.md) todavía dice "500 del Gateway, sin `codigo`", y la colección D ya espera el 503 desde su MR !102.
