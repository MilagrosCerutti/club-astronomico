# 02 · Seguridad de club-commons
Autora: Trinidad Sivoff (A) · MR: pendiente · Estado: en diseño · Decisiones: `docs/decisiones/0009-commons-seguridad.md` (y las que usa: 0002, 0004, 0007)

## 1. Objetivo funcional

Los servicios del club tienen que entender el "carnet" que entrega Keycloak, el token, y contestar siempre de la misma manera cuando alguien no tiene permiso:

- **Leer el rol del carnet.** Keycloak escribe los roles (SOCIO, INSTRUCTOR, COMISION, VISITANTE, SERVICIO) en un lugar del token que Spring no mira por defecto. Sin traducirlos, ningún servicio sabría si quien llama es socio o instructor.
- **Responder igual a "no te conozco" y a "no podés".** Si alguien llega sin token, o con uno vencido o falso, recibe un 401. Si tiene token pero no el rol, recibe un 403. Los dos con el mismo formato de error que el resto de la API, en los tres servicios.
- **Escribir los nombres de los roles una sola vez**, para que nadie escriba `SOSIO` en un servicio.

## 2. Relación con el dominio

No implementa reglas R1–R20, pero todas las que dependen del rol pasan por acá:

- **Sección 2 (actores y roles) y sección 9 (seguridad):** cada microservicio vuelve a validar el JWT y autoriza con `@PreAuthorize` por rol. Eso funciona solo si los roles de `realm_access.roles` se convierten en `ROLE_*`. La matriz de permisos de §9 se controla siempre por rol.
- **Sección 10 (componente común):** el JAR lleva el "conversor de roles de Keycloak" y las "constantes de los roles", porque los tres servicios los necesitan de manera idéntica.
- **Sección 12 (cumplimiento):** "Keycloak, OIDC, JWT, Spring Security y roles" y "APIs REST con errores coherentes: 401/403 seguridad... todos con ProblemDetail".
- **R15 (propiedad):** el conversor deja el `sub` como nombre de la autenticación, que es lo que comparan D (reservas) y A (inscripciones) con el dueño.
- **Procesos A a D, paso de autenticación:** el rol SOCIO (proceso A), el rol SERVICIO de las tareas programadas (procesos B y C) y el rol VISITANTE (proceso D) se leen con este conversor.

## 3. Responsabilidad arquitectónica

- **Por qué en commons:** el plan (2.2 y 3) y el dominio (§10) ponen el conversor, las constantes, el 401 y el 403 en `club-commons`, porque ms-socios, ms-equipamiento y ms-observaciones los necesitan iguales. Copiarlos en cada servicio es justo lo que ya pasó con los conversores temporales de B y D, que esta tarea viene a reemplazar.
- **Por qué A:** el plan 2.6 le da a A el paquete `seguridad/` de commons. A es la dueña de los roles: los definió en el realm (documento 01) y prueba la matriz de autorización fila por fila.
- **Por qué no en el Gateway:** el Gateway es WebFlux (reactivo) y no usa commons (plan 2.2). C ya escribió su `RespuestasSeguridad` reactiva con el mismo formato.
- **El 403 de `@PreAuthorize` no es de esta tarea:** lo responde el manejador global de B (`error/`), porque la excepción ocurre dentro del controller. Esta tarea cubre lo que el filtro de seguridad corta antes de llegar al controller.

**Lo que no le corresponde:**
- conectar el conversor y las respuestas en la `SeguridadConfig` de ms-equipamiento (B) y de ms-observaciones (D), y borrar sus conversores temporales: lo hacen ellas después de este MR (0009, Consecuencias);
- el pom de commons, `error/`, `tiempo/` y los `.imports` (B). De archivos ajenos, este MR cambia solo la versión de commons en tres `pom.xml` (0009, punto 7);
- el 401 del Gateway (C).

## 4. Decisiones de diseño

Lo que no estaba en el plan queda en la decisión 0009.

| Tema | Alternativas | Elegida y por qué |
|---|---|---|
| Nombres | a) `Roles`, `RolesRealmConverter`, `RespuestasSeguridad`; b) nombres nuevos, o dos clases para el 401 y el 403 | **a)** El conversor se llama igual que los temporales, así reemplazarlo es cambiar un `import`. `RespuestasSeguridad` se llama igual que la del Gateway y hace lo mismo para servlet (0009, punto 1) |
| Constantes en `@PreAuthorize` | a) Constantes con el nombre del rol y la anotación como texto; b) concatenar; c) `T(...)` en SpEL; d) una constante por expresión | **a)** Las anotaciones solo aceptan constantes que Java conoce al compilar; b) y c) son ilegibles, y d) necesita una constante por combinación de roles. Las constantes se usan en el código Java y en los tests. Los errores de tipeo en las anotaciones los atrapan los tests de la matriz (0009, punto 2) |
| Mayúsculas y roles de Keycloak | a) Solo anteponer `ROLE_`; b) pasar a mayúsculas o filtrar `offline_access`, `uma_authorization` y `default-roles-club` | **a)** Lo dice la 0007 (punto 7) y es lo que hacen los temporales: el reemplazo no cambia el comportamiento (0009, punto 3) |
| `SCOPE_*` | a) Descartarlos, como los temporales; b) sumarlos | **a)** Nadie los usa, y sumarlos cambiaría el comportamiento al reemplazar (0009, punto 3) |
| Cómo llega a cada servicio | a) Autoconfiguración; b) `new` en cada `SeguridadConfig`; c) un método que configure todo | **b)** Cada servicio ve toda su seguridad en un archivo, no se tocan los `.imports` de B y no hay riesgo de romper los `@WebMvcTest` (el problema de la 0004). El fragmento exacto está en la 0009, punto 5, y el test de commons lo usa tal cual |
| 401 de token vencido o inválido | a) Registrar el entry point solo en `exceptionHandling`; b) también en `oauth2ResourceServer` | **b)** El token inválido lo corta el filtro del Bearer, que usa el entry point de `oauth2ResourceServer`. Con a), ese 401 saldría sin cuerpo (0009, punto 5) |
| `ObjectMapper` | a) `new ObjectMapper()`; b) el de Spring, por constructor | **b)** Sin la configuración de Spring, `codigo` queda anidado en `properties` (documento 03 de B, sección 15; `ProblemasTest`) |
| `detail` del 401 | a) El del Gateway; b) uno nuevo | **a)** El 401 es igual lo corte el Gateway o el servicio (0009, punto 4) |
| `detail` del 403 | a) El del manejador de B; b) el del Gateway | **a)** Dentro de un servicio, el 403 del filtro y el de `@PreAuthorize` son idénticos. Un test lo compara (0009, punto 4) |
| Encabezado del 401 | a) `WWW-Authenticate: Bearer`; b) con el detalle del error | **a)** Lo pide el estándar de Bearer (RFC 6750), igual que el Gateway |
| Versión | a) 1.1.0 solo en commons; b) 1.1.0 en commons y en los dos servicios, en un commit aparte | **b)** Así `develop` no queda sin compilar en un clon limpio. B y D revisan ese commit (0009, punto 7) |

**Consecuencias:**

- Hasta que B y D conecten las piezas nuevas, sus servicios siguen con el conversor temporal y con el 401 sin cuerpo. Compilan contra 1.1.0, pero no la usan todavía.
- Si un servicio registra `RespuestasSeguridad` solo en `exceptionHandling`, el 401 de un token vencido sale sin ProblemDetail. Por eso el fragmento de la 0009 va completo.

## 5. Estructura de archivos

Se completa al terminar la tarea.

## 6. Explicación del código

Se completa al terminar la tarea.

## 7. Flujo de ejecución

Se completa al terminar la tarea.

## 8. Interacciones

Se completa al terminar la tarea.

## 9. Persistencia

Se completa al terminar la tarea.

## 10. Validaciones y reglas

Se completa al terminar la tarea.

## 11. Manejo de errores

Se completa al terminar la tarea.

## 12. Seguridad

Se completa al terminar la tarea.

## 13. Pruebas

Se completa al terminar la tarea.

## 14. Configuración

Se completa al terminar la tarea.

## 15. Integración con el resto

Se completa al terminar la tarea.

## 16. Relación con el enunciado

Se completa al terminar la tarea.

## 17. Limitaciones y pendientes

Se completa al terminar la tarea.
