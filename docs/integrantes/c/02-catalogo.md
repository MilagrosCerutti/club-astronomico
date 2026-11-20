# 02 · Catálogo y sitio de observación
Autora: María Trinidad Iglesias · MR: pendiente · Estado: implementado y probado localmente

## 1. Objetivo funcional
Guardar los objetos que se pueden observar y los lugares desde los que se observa. Los socios consultan; los instructores administran.

## 2. Relación con el dominio
El proceso A necesita objeto y sitio para evaluar una reserva. La fuente indica cómo obtener la posición; la categoría determina qué reglas astronómicas usar (dominio v4, §4 y plan, §3).

## 3. Responsabilidad arquitectónica
`ms-observaciones` es dueño de estas tablas en el esquema `observaciones`. Reservas y factibilidad deben consultar este catálogo, no copiar sus datos.

## 4. Decisiones de diseño
El Anexo A.5 define rutas y roles, pero no cuerpos JSON: la decisión 0006 propone nombres y unidades aprobados por C, pendientes de revisión del equipo. La ascensión recta se guarda en grados decimales para que el cálculo local no tenga que interpretar texto en cada evaluación. `horizonsId` es texto porque se pasa como identificador a Horizons, no se calcula con él. El apunte 16 de Spring Data respalda las entidades JPA y los repositorios sin implementación manual.

## 5. Estructura de archivos
| Archivo | Cambio | Responsabilidad |
|---|---|---|
| `catalogo/ObjetoCeleste.java`, `SitioObservacion.java` | Nuevos | Entidades persistidas |
| `catalogo/*Repository.java` | Nuevos | Acceso JPA ordenado por id |
| `catalogo/CatalogoService.java` | Nuevo | Consultas, altas, modificación y 404 |
| `catalogo/CatalogoController.java` | Nuevo | Rutas, roles y Swagger |
| `catalogo/dto/*.java` | Nuevos | Cuerpos, respuestas y validación |
| `data-catalogo.sql` | Modificado | 9 objetos y sitio 1 |
| `docs/contratos/interfaces-observaciones.md`, `docs/decisiones/0006-contrato-catalogo.md` | Modificado/nuevo | Coordenadas y contrato propuesto |
| `catalogo/*Test.java` | Nuevos | Permisos, errores, datos y secuencias |

## 6. Explicación del código
`ObjetoPedido` valida que HORIZONS tenga `horizonsId` y CATALOGO tenga ambas coordenadas. `CatalogoController` recibe los pedidos y devuelve siempre un `ResponseEntity`, como recomienda el apunte 17 de la cátedra, para fijar el estado HTTP de forma explícita; `CatalogoService` busca o guarda; los repositorios JPA hacen el SQL común automáticamente. Los DTO evitan devolver entidades de persistencia como API.

## 7. Flujo de ejecución
Cliente → Gateway → filtro JWT de `ms-observaciones` → `CatalogoController` (`@PreAuthorize`) → `CatalogoService` → repositorio → PostgreSQL. La respuesta vuelve como DTO dentro de un `ResponseEntity`; commons convierte validaciones y recursos ausentes a ProblemDetail.

## 8. Interacciones
El catálogo no llama otros servicios ni APIs externas. Usa la base `observaciones`. El Gateway enruta `/api/catalogo/**`; Keycloak aporta los roles en el JWT. Si la base no responde, la solicitud no puede completarse.

## 9. Persistencia
`ObjetoCeleste` guarda nombre, fuente, categoría y un identificador de Horizons o coordenadas. `SitioObservacion` guarda nombre, latitud, longitud y altitud. `data-catalogo.sql` usa ids 1–9 y sitio 1, `ON CONFLICT DO NOTHING` para no pisar cambios en reinicios y `setval` para que las altas nuevas no choquen con esos ids.

## 10. Validaciones y reglas
Nombre, fuente y categoría obligatorios. HORIZONS exige id y coordenadas ausentes; CATALOGO exige ambas coordenadas y id ausente. Ascensión recta [0, 360), declinación [-90, 90], latitud [-90, 90], longitud [-180, 180]; altitud en metros obligatoria. `@Valid` en los cuerpos hace que un dato inválido termine en 400.

## 11. Manejo de errores
Un cuerpo inválido produce 400 `VALIDACION` con `errores`; un objeto inexistente, 404 `OBJETO_NO_ENCONTRADO`; un sitio inexistente consultado por los servicios, 404 `SITIO_NO_ENCONTRADO`. Commons arma el ProblemDetail. Sin token: 401; rol insuficiente: 403.

## 12. Seguridad
GET de objetos y sitios: SOCIO, INSTRUCTOR o COMISION. POST y PUT: INSTRUCTOR. No hay DELETE. `@PreAuthorize` sigue la decisión 0005 y reutiliza la única configuración de seguridad de D.

## 13. Pruebas
`.\mvnw.cmd -q test` desde `ms-observaciones`: 65 pruebas, 0 fallas y 0 errores en la corrida completa. Las 7 pruebas nuevas cubren roles, 401/403, 400 de cada fuente, 404, datos iniciales en PostgreSQL 17 y secuencia del id 10. Se ejecutaron con Docker Desktop para Testcontainers. Falta la prueba de punta a punta por Gateway con todos los servicios.

## 14. Configuración
No cambia el `pom.xml` ni `application.yml`: D ya había dejado JPA, PostgreSQL y `data-catalogo.sql` configurados. Para compilar desde cero primero hay que instalar `club-commons` 1.0.1 con `.\mvnw.cmd -q install` en `club-commons`.

## 15. Integración con el resto
D puede usar `CatalogoService.buscarObjeto` y `buscarSitio` al crear reservas; factibilidad los usará para elegir Horizons o el cálculo local. El JSON y las unidades están en la decisión 0006 y en el contrato. A la consumidora le corresponde revisar esa decisión en el MR.

## 16. Relación con el enunciado
Cubre la consulta y administración del catálogo de objetos y sitios que necesita la reserva astronómica, con roles, persistencia y datos reproducibles del plan.

## 17. Limitaciones y pendientes
La decisión 0006 quedó acordada al fusionarse el MR del catálogo. La integración con reservas y factibilidad y la prueba por el Gateway con el sistema completo se ejecutaron el 20/11/2026 ([documento 04](04-wiremock-demo.md), sección 13). El sitio 1 usa las coordenadas predeterminadas de la prueba técnica: -34.6037, -58.3816 y 0 m.