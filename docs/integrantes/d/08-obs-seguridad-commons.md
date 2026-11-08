# 08 · Seguridad de ms-observaciones con club-commons
Autora: Valentina Bolaño (D) · MR: pendiente · Revisora: C (revisión en anillo, plan 6.5) · Estado: en desarrollo · Rama: `fix/d-obs-seguridad-commons` · Decisiones: aplica la `docs/decisiones/0011-commons-seguridad.md` (punto 5) y resuelve la `docs/decisiones/0005-esqueleto-ms-observaciones.md` (punto 2) · Menciona: 0002, 0003 (punto 6) y 0004 · No hay una decisión nueva

## 1. Objetivo funcional

Que ms-observaciones rechace a quien no presenta un token válido con el mismo mensaje de error que el resto del sistema. Hoy, un pedido sin token o con un token vencido o mal formado recibe un 401 sin cuerpo: el cliente sabe que falló, pero no recibe el `codigo` `NO_AUTENTICADO` ni el texto que dan el Gateway y ms-socios. Con esta tarea, ms-observaciones responde igual que ms-socios.

Además se borra el conversor de roles propio que ms-observaciones usaba mientras no existía el de commons. Así los tres servicios leen los roles de Keycloak con la misma clase.

## 2. Relación con el dominio

- **Dominio §9 (seguridad con Keycloak):** cada microservicio vuelve a validar el JWT (defensa en profundidad) y autoriza por rol con `@PreAuthorize`. Esta tarea no cambia qué rol puede hacer cada cosa (la matriz de §9 queda igual). Cambia cómo se leen los roles del token y qué responde el servicio cuando corta el pedido.
- **Dominio §10 (componente común):** el conversor de roles y las respuestas 401 y 403 son de commons, para que los tres servicios respondan igual.
- **Anexo A.4 del plan:** el 401 es `NO_AUTENTICADO` y el 403 es `PROHIBIDO`, los dos con ProblemDetail.
- No toca ningún proceso (A–D) ni ninguna regla R1–R20: vale para todos los endpoints de ms-observaciones por igual.

## 3. Responsabilidad arquitectónica

- **`config/SeguridadConfig` es de D** (plan 2.6) y es la única configuración de seguridad de ms-observaciones (decisión 0005, punto 10). Por eso el cambio va acá y vale también para los endpoints de A, B y C dentro del servicio, sin tocar su código.
- **`club-commons/seguridad/` es de A** (plan 2.6). `RolesRealmConverter` y `RespuestasSeguridad` se usan tal como están en commons 1.1.1, que es la versión que ya pide el `pom.xml` de ms-observaciones.
- **El manejador global de errores es de B** (`club-commons/error/`). Responde el 403 de `@PreAuthorize` y esta tarea no lo cambia.
- **`config/RolesRealmConverter` y su test son de D** (decisión 0005, punto 2): los borro yo.

**Qué no le corresponde a esta tarea:**
- cambiar commons;
- cambiar los tests de B y de C que verifican solo el estado del 401 (sección 17);
- ms-equipamiento, que tiene el mismo pendiente y es de B;
- el README, que actualizo en la tarea D.4;
- los documentos 01, 03 y 04, que dicen que el 401 sale sin ProblemDetail. Describen el estado del servicio cuando se escribieron y no se modifican: este documento deja constancia de que ese pendiente queda resuelto.

## 4. Decisiones de diseño

| Tema | Alternativas | Elegida y por qué |
|---|---|---|
| Cómo se conecta la seguridad de commons | a) Que commons autoconfigure las piezas como beans; b) un método de commons que arme la cadena entera | **El fragmento de la decisión 0011, punto 5, copiado tal cual en `SeguridadConfig`, igual que en ms-socios.** a) y b) las descartó la 0011: esconden qué se configura, y la configuración del servicio deja de verse completa en su archivo. Con a), además, los `@WebMvcTest` que importan `SeguridadConfig` dependen de que commons registre bien sus `.imports` (el problema de la decisión 0004) |
| Dónde se registra `RespuestasSeguridad` | Solo en `exceptionHandling` | **En `exceptionHandling` y en `oauth2ResourceServer`.** Son dos caminos distintos dentro de Spring Security: el pedido sin token lo rechaza `anyRequest().authenticated()` y responde el entry point de `exceptionHandling`. El token mal formado, vencido o con firma inválida lo corta antes el filtro del Bearer, que usa el de `oauth2ResourceServer`. Sin esa segunda línea, el 401 de un token inválido saldría sin cuerpo. Hoy la primera es redundante, porque el resource server registra su entry point como predeterminado (A lo comprobó, documento 03 de A, sección 4.5), pero se deja para no depender de ese comportamiento por defecto |
| `ObjectMapper` de `RespuestasSeguridad` | `new ObjectMapper()` | **El de Spring, recibido como parámetro del método `@Bean`.** Con uno nuevo, `codigo` saldría anidado dentro de `properties` y no en la raíz del JSON como pide A.4 |
| Conversor de roles | Conservar el temporal, que hace lo mismo | **El de commons, y borrar el temporal y su test** (decisión 0005, punto 2; 0011, consecuencias). Dos clases iguales con el mismo nombre se podrían separar sin que nadie lo note. El de commons ya tiene sus tests (`RolesRealmConverterTest` de commons) |
| Cómo se comprueba que el reemplazo quedó bien | Confiar en los tests de controller | **`ConversorConectadoTest` tiene que seguir pasando sin cambios en su código.** Los tests de controller arman el usuario con `jwt().authorities(...)` y no pasan por el conversor. Este manda un token con la forma de Keycloak por el camino real (decodificador simulado → conversor → `@PreAuthorize`). Si `SeguridadConfig` no usara el conversor de commons, el caso de SOCIO daría 403 y fallaría |
| Rutas públicas | — | **Sin cambios:** `permitAll` solo para `/actuator/health`, `/actuator/health/**`, `/v3/api-docs/**`, `/swagger-ui/**` y `/swagger-ui.html` (plan 2.2); todo lo demás exige token. CSRF desactivado, sesión `STATELESS` y `@EnableMethodSecurity`, igual que antes |
| Reglas por URL con rol | Agregar alguna para que actúe el 403 de `RespuestasSeguridad` | **Ninguna.** En ms-observaciones se autoriza solo con `@PreAuthorize` en cada endpoint (decisión 0005, punto 10). Se registra igual el `AccessDeniedHandler`, como pide la 0011: si algún día se agrega una regla por URL, su 403 ya sale con ProblemDetail |
| Pruebas del 401 y del 403 | Una clase de test nueva | **Completar los tests que ya existen** (`PingControllerTest`, `ReservaControllerTest` y `ArranqueTest`, todos de D) en lugar de duplicar casos. El ping verifica el ProblemDetail completo, igual que en ms-socios; los 401 de reservas suman `codigo`; `ArranqueTest` lo comprueba con la aplicación completa y no solo con un `@WebMvcTest` |

**Quién responde cada 403.** Esta tarea no cambia el 403 que se ve hoy en ms-observaciones, y conviene tenerlo claro:

- **403 de `@PreAuthorize`** (por ejemplo, VISITANTE en `POST /api/reservas`): la excepción ocurre dentro del controller, así que la resuelve el manejador global de B (`ManejadorGlobalErrores`, en commons). Ya salía con ProblemDetail `PROHIBIDO` antes de esta tarea (decisión 0011, punto 6).
- **403 de una regla por URL con rol:** lo corta el filtro antes del controller y lo responde `RespuestasSeguridad`. En ms-observaciones no hay ninguna regla así (decisión 0005, punto 10), por lo que este camino hoy no se usa.
- Los dos cuerpos son iguales salvo `instance`: lo prueba `SeguridadEnServicioTest` en commons.

**Consecuencias.**
- Lo único que cambia hacia afuera es el cuerpo del 401: ahora lleva el ProblemDetail `NO_AUTENTICADO` y el encabezado `WWW-Authenticate: Bearer`. El estado es el mismo, así que ningún test que verifica solo el estado deja de pasar.
- Los tests de B y de C que verifican solo el estado del 401 pueden sumar `codigo` cuando quieran (sección 17).

## 5. Estructura de archivos

Pendiente.

## 6. Explicación del código

Pendiente.

## 7. Flujo de ejecución

Pendiente.

## 8. Interacciones

Pendiente.

## 9. Persistencia

Pendiente.

## 10. Validaciones y reglas

Pendiente.

## 11. Manejo de errores

Pendiente.

## 12. Seguridad

Pendiente.

## 13. Pruebas

Pendiente.

## 14. Configuración

Pendiente.

## 15. Integración con el resto

Pendiente.

## 16. Relación con el enunciado

Pendiente.

## 17. Limitaciones y pendientes

Pendiente.
