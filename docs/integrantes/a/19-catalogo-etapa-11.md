# 19 · La etapa 11 en el catálogo: un 400 probado por endpoint y Swagger igual a la API

Autora: Trinidad Sivoff (A) · Tareas: KAN-33 y KAN-34, la parte de C (plan 8.2, etapa 11), hecha por A con el acuerdo de C · MR: !91 (Draft) · Revisoras: Valentina Bolaño (D), por la revisión en anillo (plan 6.5), y María Trinidad Iglesias (C), dueña del catálogo · Estado: 3 commits de tests y 1 de Swagger. En producción solo cambian anotaciones de Swagger: ni la validación ni las respuestas · Rama: `test/a-catalogo-etapa-11`, desde `develop` en `de2a86c` · Decisiones: no hay una decisión nueva; usa la 0006 (contrato del catálogo) y la 0022 (todo 400 lleva `errores`) · Continúa: documento 18 (la misma tarea en mis endpoints) y documento 02 de C (el catálogo)

## 1. Objetivo funcional

La etapa 11 del plan (línea 842) pide que cada endpoint tenga al menos un 400 probado (KAN-33) y que Swagger muestre todos los endpoints públicos, con sus roles, y ninguno que no exista (KAN-34). El documento 18 lo hizo con mis 24 endpoints. Este hace lo mismo con los 6 del catálogo de ms-observaciones, que son de C: los hice yo, con su acuerdo.

**KAN-33.** Antes de esta tarea:
- 2 endpoints tenían su 400 probado: los dos POST, aunque el del sitio no controlaba el campo;
- 2 no reciben ninguna entrada ("no aplica", como en el documento 18);
- 2 no tenían ningún 400 probado: `GET /api/catalogo/objetos/{id}` y `PUT /api/catalogo/objetos/{id}`.

Ahora los 4 endpoints con entrada tienen su 400 probado, y cada test controla qué campo nombra el error.

**KAN-34.** Las 6 operaciones estaban en Swagger, con las rutas de A.5, pero ninguna mostraba sus roles, y los dos POST documentaban 200 aunque responden 201. Las dos cosas se corrigieron y tienen test.

## 2. Relación con el dominio

- **Anexo A.4 y decisión 0022:** el 400 es `VALIDACION` y lleva `errores: [{campo, mensaje}]`.
- **Anexo A.5** (líneas 1207 y 1208): las seis rutas y sus roles. SOCIO, INSTRUCTOR y COMISION consultan; solo INSTRUCTOR crea y modifica.
- **Decisión 0006:**
  - los campos de los cuerpos y sus rangos: AR en [0, 360), Dec en [-90, 90], latitud en [-90, 90] y longitud en [-180, 180];
  - la regla de la fuente: HORIZONS pide `horizonsId`, y CATALOGO, las dos coordenadas;
  - que no hay `DELETE` ni `GET` de un sitio por id.

## 3. Responsabilidad arquitectónica

| Pieza | Dueña |
|---|---|
| `CatalogoController`, sus DTO y sus tests | C. Esta tarea la hizo A, con su acuerdo, y C revisa el MR |
| `SwaggerConfig` de ms-observaciones | D: no se toca |
| `ArranqueTest` | D: no se toca; solo se reusa su contexto |
| Los caminos del 400, en `club-commons/error/` | B |

## 4. Decisiones de diseño

| Tema | Alternativas | Elegida y por qué |
|---|---|---|
| Los dos listados (`GET /objetos` y `GET /sitios`) | Inventarles un 400; "no aplica" | **"No aplica",** con el mismo criterio del documento 18: no tienen ruta variable, ni query, ni cuerpo |
| Los roles en Swagger | a) Escribirlos a mano en cada `@Operation`; b) un personalizador en `SwaggerConfig` | **a),** como en `NocheController` ("Roles: …"). La b) toca un archivo de D (es el aviso D5 del documento 18). Solo se escribieron los roles, sin texto de comportamiento: esa explicación es de C (S3, sección 17) |
| El 201 de los POST | a) `@ApiResponse(responseCode = "201")`; b) `@ResponseStatus(CREATED)` | **a),** como en `NocheController:56`. El código ya arma el 201 con `ResponseEntity.created(...)` para el `Location`: solo cambia la documentación |
| Dónde va el test de Swagger | Clase nueva; sumarlo a `CatalogoPersistenciaTest`, a `ArranqueTest`, a un test de noches o a `CatalogoControllerTest` | **Clase nueva, `CatalogoSwaggerTest`,** con las mismas anotaciones que `ArranqueTest` (sección 6.3) |

## 5. Estructura de archivos

| Archivo | Nuevo o modificado | Responsabilidad |
|---|---|---|
| `ms-observaciones/src/test/.../catalogo/CatalogoControllerTest.java` | Modificado | 2 tests nuevos de 400 (T1 y T2); campo y `verify` en uno existente (T3) |
| `ms-observaciones/src/main/.../catalogo/CatalogoController.java` | Modificado | Los roles en cada `@Operation` (S1) y el `@ApiResponse` 201 en los dos POST (S2) |
| `ms-observaciones/src/test/.../catalogo/CatalogoSwaggerTest.java` | Nuevo | Lo que muestra Swagger del catálogo (T7) |
| `docs/integrantes/a/19-catalogo-etapa-11.md` | Nuevo | Este documento |

| # | Commit | Mensaje |
|---|---|---|
| 1 | `8fff5fa` | `test(catalogo): 400 con un id no numérico y con un cuerpo inválido al consultar y modificar un objeto` |
| 2 | `7aa6242` | `test(catalogo): los 400 de coordenadas fuera de rango nombran el campo` |
| 3 | `5fe2dfe` | `fix(catalogo): Swagger muestra los roles y el 201 del catálogo` |
| 4 | `fb1b222` | `test(catalogo): Swagger muestra el catálogo con sus roles` |
| 5 | — | El de este documento |

## 6. Explicación del código

### 6.1 El 400 de los 6 endpoints (KAN-33)

Los caminos del 400 son los de commons (documento 18, sección 4): **V** (`@Valid @RequestBody`), **T** (un `Long` que no se puede convertir) y **L** (un cuerpo que no se puede leer). Los tests están en [CatalogoControllerTest.java](../../../ms-observaciones/src/test/java/ar/edu/utn/frc/club/observaciones/catalogo/CatalogoControllerTest.java); lo nuevo va marcado con **[nuevo]** y **[+campo]**.

| # | Endpoint | Entrada que se valida | 400 posibles | Tests |
|---|---|---|---|---|
| 1 | `GET /api/catalogo/objetos` | Ninguna | No aplica | — |
| 2 | `GET /api/catalogo/objetos/{id}` | `Long id` ([CatalogoController.java:44](../../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/catalogo/CatalogoController.java#L44)) | T | **[nuevo]** `consultarUnIdNoNumericoEs400` (132): `errores[0].campo = id` |
| 3 | `GET /api/catalogo/sitios` | Ninguna | No aplica | — |
| 4 | `POST /api/catalogo/objetos` | `@Valid ObjetoPedido` (CatalogoController:52): nombre, fuente, categoría, rangos de AR y Dec, y `datosSegunFuenteValidos` | V, L | `faltanDatosDeHorizonsODeCatalogoYResponde400` (98): campo `datosSegunFuenteValidos`; `coordenadasFueraDeRangoYUnSitioSinLatitudSon400` (115), con AR 361 **[+campo `ascensionRectaGrados`]** |
| 5 | `PUT /api/catalogo/objetos/{id}` | `Long id` y `@Valid ObjetoPedido` (CatalogoController:60) | T, V, L | **[nuevo]** `modificarConIdNoNumericoOCuerpoInvalidoEs400` (141): con `abc` y un cuerpo válido, el campo es `id`; con Marte sin `horizonsId`, el campo es `datosSegunFuenteValidos` |
| 6 | `POST /api/catalogo/sitios` | `@Valid SitioPedido` (CatalogoController:75): nombre, latitud, longitud y altitud | V, L | `coordenadasFueraDeRangoYUnSitioSinLatitudSon400` (115), sin latitud **[+campo `latitud`]** |

**La cuenta:** antes, 2 con su 400 probado (4 y 6), 2 que no aplican (1 y 3) y 2 que faltaban (2 y 5). Ahora los 4 endpoints con entrada tienen su 400 probado.

**Por qué `errores[0]` es seguro:** cada cuerpo de esos tests viola una sola restricción. M31 con AR 361 tiene las dos coordenadas, así que el `@AssertTrue` pasa y solo falla el `@DecimalMax`. En el PUT con `abc`, Spring convierte el `id` antes de leer el cuerpo, que además es válido.

**Todos los tests de 400 verifican que no se llamó al servicio** (`verify(servicio, never())`), como ya lo hacía el de la línea 98.

### 6.2 Swagger antes y después (KAN-34)

Se verificó con `curl -s http://localhost:8083/v3/api-docs` contra el perfil `demo` con el override, el 16/11/2026: una vez antes del commit 3 y otra después de reconstruir el contenedor de ms-observaciones. Los JSON se guardaron fuera del repo.

| Operación | Controller · Anexo | Antes: descripción y respuestas | Después |
|---|---|---|---|
| `GET /api/catalogo/objetos` | :34 · A.5:1207 | Sin descripción · 200 | "Roles: SOCIO, INSTRUCTOR, COMISION" · 200 |
| `GET /api/catalogo/objetos/{id}` | :41 · A.5:1207 | Sin descripción · 200 | "Roles: SOCIO, INSTRUCTOR, COMISION" · 200 |
| `GET /api/catalogo/sitios` | :64 · A.5:1207 | Sin descripción · 200 | "Roles: SOCIO, INSTRUCTOR, COMISION" · 200 |
| `POST /api/catalogo/objetos` | :48 · A.5:1208 | Sin descripción · **200** | "Roles: INSTRUCTOR" · **201** "Objeto creado; Location con su URL" |
| `PUT /api/catalogo/objetos/{id}` | :57 · A.5:1208 | Sin descripción · 200 | "Roles: INSTRUCTOR" · 200 |
| `POST /api/catalogo/sitios` | :71 · A.5:1208 | Sin descripción · **200** | "Roles: INSTRUCTOR" · **201** "Sitio creado; Location con su URL" |

**Lo que no cambió y está bien, en los dos curl:**
- **No sobra ningún endpoint:** 3 rutas con 6 operaciones, sin `DELETE` y sin `/api/catalogo/sitios/{id}`, como dice la 0006.
- **Los roles de Swagger** son los del `@PreAuthorize` de cada método, en el mismo orden.
- **Los cuerpos coinciden con los DTO:**
  - `ObjetoPedido` tiene sus seis campos, con `required` en nombre, fuente y categoría, y `maxLength` 120;
  - `SitioPedido` tiene sus cuatro campos, todos obligatorios, con sus rangos;
  - `datosSegunFuenteValidos` no aparece, porque tiene `@JsonIgnore`.
- **Lo único que no coincide** es que la AR muestra `maximum: 360` sin `exclusiveMaximum` (sección 17).

**Por qué los POST documentaban 200:** springdoc usa 200 por defecto, salvo que el método tenga `@ResponseStatus` o `@ApiResponse`. Que el método devuelva `ResponseEntity.created(...)` no lo ve: eso pasa recién cuando se ejecuta.

### 6.3 Dónde va `CatalogoSwaggerTest` y por qué reusa el contexto

[CatalogoSwaggerTest.java](../../../ms-observaciones/src/test/java/ar/edu/utn/frc/club/observaciones/catalogo/CatalogoSwaggerTest.java) es una clase nueva en el paquete `catalogo`. Lleva exactamente las anotaciones de `ArranqueTest`: `@SpringBootTest`, `@AutoConfigureMockMvc` e `@Import(PostgresDePrueba.class)`, sin perfil, sin `@MockitoBean` y sin `@TestConfiguration` propia.

**Por qué reusa el contexto:** Spring guarda en caché un contexto por cada configuración distinta. Si dos clases tienen la misma configuración, la segunda usa el contexto ya levantado: no arranca la aplicación de nuevo ni otro PostgreSQL. `ArranqueTest` ya levanta ese contexto y ya pide `/v3/api-docs`.

**Las otras opciones:**
- **`CatalogoPersistenciaTest`:** había que sumarle `@AutoConfigureMockMvc`, y eso le cambia las anotaciones a un test de C.
- **`ArranqueTest`:** es de D y prueba el arranque.
- **Los tests de noches:** usan el perfil `fake` y son de otra funcionalidad.
- **`CatalogoControllerTest`:** es un `@WebMvcTest`, que no carga springdoc, así que `/v3/api-docs` no responde.

**Lo que dio la corrida:** `./mvnw clean test -Dtest='ArranqueTest,CatalogoSwaggerTest'` terminó en `BUILD SUCCESS`, con 20 tests:
- en el log, el banner de Spring Boot y el `Starting ...` salen una sola vez, los de `ArranqueTest`;
- `ArranqueTest` tardó 58,7 s, porque levanta el contexto y PostgreSQL;
- `CatalogoSwaggerTest` tardó 0,31 s.

**Lo que controla `swaggerMuestraElCatalogoConSusRoles` (30),** al estilo de `NocheFlujoTest.swaggerMuestraLasRutasConSusRoles`:
- los roles de las 6 operaciones, con `containsString`;
- el `201` de los dos POST;
- que los dos POST y el PUT tengan `requestBody`;
- los campos de `ObjetoPedido` y `SitioPedido`, sin `datosSegunFuenteValidos`;
- que no existan `delete` en `/objetos/{id}` ni la ruta `/sitios/{id}`.

## 7. Flujo de ejecución

No cambia. Los 400 salen al resolver los argumentos, antes de `@PreAuthorize` y del servicio. Swagger se arma al pedir `/v3/api-docs`.

## 8. Interacciones

No aplica: no cambia ninguna llamada entre servicios.

## 9. Persistencia

No aplica: no cambia ninguna entidad ni ninguna consulta.

## 10. Validaciones y reglas

No cambia ninguna validación: los tests nuevos prueban las que ya existían, de la 0006. `@Operation` y `@ApiResponse` son solo documentación.

## 11. Manejo de errores

No cambia ningún código HTTP ni ningún `codigo`. Los POST siguen respondiendo 201: lo que cambió es que Swagger ahora lo dice.

## 12. Seguridad

No cambian roles ni tokens. Los tests de 400 usan un rol permitido (SOCIO para consultar, INSTRUCTOR para modificar), así el único motivo del rechazo es la entrada.

## 13. Pruebas

| Test | Qué controla |
|---|---|
| `CatalogoControllerTest.consultarUnIdNoNumericoEs400` **[nuevo]** | `GET /api/catalogo/objetos/abc` como SOCIO: 400, `VALIDACION`, campo `id`, y no se llama a `obtenerObjeto` |
| `CatalogoControllerTest.modificarConIdNoNumericoOCuerpoInvalidoEs400` **[nuevo]** | `PUT` con `abc` (campo `id`) y con Marte sin `horizonsId` (campo `datosSegunFuenteValidos`), y no se llama a `modificarObjeto` |
| `CatalogoControllerTest.coordenadasFueraDeRangoYUnSitioSinLatitudSon400` | Suma los campos `ascensionRectaGrados` y `latitud`, y que no se llama a `crearObjeto` ni a `crearSitio` |
| `CatalogoSwaggerTest.swaggerMuestraElCatalogoConSusRoles` **[nuevo]** | Sección 6.3 |

**Corridas, del 16/11/2026:**

| Qué | Comando, en `ms-observaciones` | Resultado |
|---|---|---|
| Commits 1, 2 y 3 | `./mvnw clean test -Dtest=CatalogoControllerTest` | 7 tests en verde, después de cada commit |
| Commit 4 | `./mvnw clean test -Dtest='ArranqueTest,CatalogoSwaggerTest'` | 19 + 1 tests en verde, con un solo contexto |
| Suite completa | `./mvnw clean test` | **1390 tests en verde**: los 1387 del documento 18 más los 3 nuevos (corrida de Trinidad) |

**Lo que no se probó:**
- `CatalogoSwaggerTest` no se corrió sin el commit 3. Que habría fallado se deduce del primer curl, donde no había descripciones y los POST tenían 200.
- No se corrieron las colecciones de Bruno: no cambia ningún pedido.

## 14. Configuración

No cambia ninguna dependencia, parámetro ni perfil. Para ver el cambio en http://localhost:8083/swagger-ui.html hay que reconstruir el contenedor de ms-observaciones.

## 15. Integración con el resto

- **No cambia ningún contrato:** ni el Anexo A, ni `docs/contratos/`, ni commons.
- **Para C:** revisa el MR como dueña, y tiene las sugerencias de la sección 17.
- **Para D:** sigue vigente el aviso D5 del documento 18. Ahora también los roles del catálogo están escritos a mano y fijados por un test contra A.5, no contra el `@PreAuthorize`.

## 16. Relación con el enunciado

- **Robustez:** los cuatro endpoints del catálogo que reciben una entrada la rechazan con el mismo ProblemDetail, nombrando el campo, antes de mirar el rol o la base.
- **"La documentación OpenAPI/Swagger represente la API efectivamente implementada":** el catálogo muestra sus 6 operaciones con sus roles y el 201 real de los POST, y no muestra ninguna que no exista.

**Para el oral:** "¿Por qué Swagger decía 200 si el POST respondía 201?"

> Porque springdoc arma la documentación mirando las anotaciones, sin ejecutar el método. El 201 lo decide `ResponseEntity.created(...)` cuando el método corre, y eso springdoc no lo ve. Por eso usa 200, que es su valor por defecto. Con `@ApiResponse(responseCode = "201")` se lo decimos explícitamente, sin cambiar lo que responde la API.

**Para el oral:** "¿Por qué el test de Swagger es una clase aparte y no está en `CatalogoControllerTest`?"

> Porque `CatalogoControllerTest` es un `@WebMvcTest`, que solo carga el controller y la seguridad; springdoc no está, y `/v3/api-docs` no existe ahí. Hacía falta la aplicación completa. Le puse las mismas anotaciones que `ArranqueTest` para que Spring reuse ese contexto: en la corrida, la aplicación arrancó una sola vez y mi test tardó 0,31 s.

## 17. Limitaciones y pendientes

**Sugerencias para C, que no se hicieron en esta tarea:**
- **T4, el camino L:** un enum desconocido, por ejemplo `fuente: "XYZ"`, responde 400 con `errores` vacío. No hay test. Iría en `CatalogoControllerTest`, como `SocioControllerTest.altaConCategoriaDesconocidaResponde400ConErroresVacio`.
- **T5, el 400 antes que el 403:** `{}` como SOCIO en `POST /api/catalogo/objetos` tendría que dar 400 y no 403, como prueba `NocheControllerTest.elCuerpoInvalidoSeControlaAntesQueElRol` en noches. No hay test.
- **T6, los valores límite de la 0006** (reglas del equipo, regla 8). Hoy solo se prueba AR 361.
  - Se aceptan: AR 0, Dec ±90, latitud ±90, longitud ±180 y un nombre de 120 caracteres.
  - Se rechazan: AR 360 (límite exclusivo) y un nombre de 121 caracteres.
- **S3, la regla de la fuente en Swagger:** que HORIZONS pide `horizonsId` y CATALOGO las dos coordenadas no aparece en ningún lado. Se podría explicar con un `@Schema(description = …)` en `ObjetoPedido`, o en la `description` de los `@Operation`, con un texto de C.
- **El `exclusiveMaximum` de la AR:** Swagger muestra `ascensionRectaGrados` con `maximum: 360`, sin `exclusiveMaximum`, pero 360 se rechaza (`@DecimalMax(value = "360.0", inclusive = false)`). swagger-core no traduce el `inclusive = false`. Se podría agregar `@Schema(exclusiveMaximum = true)` en ese campo: es solo documentación.

**De antes:** las limitaciones del documento 18 también valen acá:
- un parámetro de query desconocido se ignora;
- ninguna operación documenta sus errores (D1);
- `@NotBlank` sale como `minLength: 0` (D6).
