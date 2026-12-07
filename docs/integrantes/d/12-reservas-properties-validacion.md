# 12 · Validación de ReservasProperties al arrancar y el aviso de revisarEquipos
Autora: Valentina Bolaño (D) · MR: !70 · Revisora: Milagros Cerutti (B), en lugar de C (anillo, plan 6.5), como en los MR !65 y !68, según lo acordado en el grupo; además, los dos cambios salen de la sección 17 de su documento 12 (MR !63) · Estado: implementado y probado (ms-observaciones: 1364 tests, 0 fallos, 0 errores, 10/11/2026) · Rama: `fix/d-reservas-properties-validacion` · Decisiones: no hay una decisión nueva (sección 4). Sigue el criterio de `0028-noches-r19-r20.md`, punto 12, y respeta la 0017, punto 4 · Origen: el WARN, de la sección 17 de `docs/integrantes/b/12-reasignacion-concurrencia.md` (MR !63) y de la sección 17 del documento 10. La validación no estaba anotada en ninguno de los dos documentos: la 0028, punto 12, ya decía que `ReservasProperties` no valida

## 1. Objetivo funcional

Dos arreglos chicos de ms-observaciones, los dos para que el servicio no diga ni haga algo distinto de lo que realmente pasa.

**Si falta un parámetro de las reservas, el servicio no arranca y dice cuál falta.** Hoy arranca igual, y el problema aparece después, lejos de la causa. Del código de hoy se deduce lo siguiente (no se probó con el servicio levantado):

| Clave faltante | Lo que pasa hoy |
|---|---|
| `reservas.anticipacion.min-horas` | Vale 0: se aceptan reservas que empiezan ya |
| `reservas.anticipacion.max-dias` | Vale 0: se rechaza toda reserva por R13 |
| `reservas.turno.min-minutos` / `max-horas` | Valen 0: no hay mínimo, o se rechaza todo turno |
| `reservas.turno.multiplo-minutos` | Vale 0: `ValidadorTurno` divide por cero y cada `POST` responde 500 |
| `reservas.cancelacion-tardia-horas` | Vale 0: ninguna cancelación cuenta como inasistencia (R15) |
| `reservas.sitio-por-defecto` | Queda nulo: el error aparece recién en el primer pedido sin `sitioId` |
| `reevaluacion.cancelacion-clima-horas` | Vale 0: R14 deja de cancelar por clima |

Ahora, en cualquiera de esos casos, el arranque falla con un mensaje de Spring que nombra la propiedad. En el compose, el contenedor no llegaría a `(healthy)` (no se probó con el contenedor: sección 13).

**El log de la reevaluación dice la verdad cuando falla la reasignación de un equipo.** Hoy, si `procesarEquipoNoOperativo` lanza a mitad de camino, el WARN dice "sus reservas quedan como estaban", pero las que se reasignaron antes de la falla ya quedaron guardadas. Quien lee el log en el oral o en una corrida del demo tiene que poder creerle.

## 2. Relación con el dominio

- **R13 (anticipación y duración) y R15 (cancelación tardía):** sus umbrales son los parámetros de `ReservasProperties` (Anexo A.7). Con un umbral en 0 las reglas dejan de cumplirse sin que nadie se entere.
- **Anexo A.5:** un pedido sin `sitioId` usa `reservas.sitio-por-defecto`.
- **R14 (cancelación por clima a 24 h o menos) y proceso B:** su umbral es `reevaluacion.cancelacion-clima-horas`, de `ReevaluacionProperties`.
- **Proceso B, paso 1, y proceso C, paso 6 (reasignación por equipo no operativo):** el WARN es el de `ReevaluacionService.revisarEquipos`.
- **Dominio §8:** si ms-equipamiento no responde, se sigue con el último estado conocido. En ese caso el texto de hoy sí es exacto (decisión 0017, punto 4), y se conserva.

No cambia ninguna regla ni ningún valor: los de A.7 siguen siendo los mismos.

## 3. Responsabilidad arquitectónica

`ReservasProperties` (`reserva/`), `ReevaluacionProperties` y `ReevaluacionService` (`reevaluacion/`) son de D (plan 2.6), igual que `reservas.yml`. El texto del WARN es de mi código: B lo sugirió, pero no lo puede cambiar.

**Qué no le corresponde a esta tarea:**

- **`CierreProperties` (B),** que lee `reservas.cierre-automatico-horas` con un `int` y tiene el mismo hueco: sin la clave, vale 0. Es de B: queda como sugerencia en la sección 17.
- **`SitioNochesProperties` (A)** ya valida `reservas.sitio-por-defecto` con `@Validated @NotNull` (0028, punto 12). No cambia nada para A (sección 4).
- **El WARN parecido de `NochePublicaServiceImpl`** ("sus noches quedan como estaban"), que es de A.
- **El log de `AvisoServiceImpl`:** `ReasignacionPersistenciaTest.lineasDeAviso` (B) busca "sobre la reserva N:".
- **Las otras dos sugerencias del MR !63:** `buscarPorIdParaActualizar` con `SELECT … FOR UPDATE` (cambia el contrato A.6) y correr `reevaluacion.cron` en otro segundo. Son opcionales y no van en este fix.

## 4. Decisiones de diseño

| Tema | Alternativas | Elegida y por qué |
|---|---|---|
| Cuándo se detecta una clave faltante | Dejarlo como está; controlarla al usarla | **Al arrancar, con `@Validated` en el record:** el error sale una vez, con el nombre de la propiedad, y no en un pedido de un socio. Es lo que ya hace A en `SitioNochesProperties` (0028, punto 12), así que el servicio tiene un solo criterio |
| Tipo de los números | `int` con `@NotNull`; `int` con `@Positive` | **`Integer` con `@NotNull`.** Un `int` nunca es null: sin la clave, Spring le pone 0, y `@NotNull` no tiene nada que rechazar. `@Positive` detectaría el 0, pero mezcla "falta la clave" con "vale 0", y el dominio no fija rangos para los parámetros (reglas del equipo, regla 1: no inventar) |
| Records anidados (`anticipacion`, `turno`) | Solo `@Valid`; solo `@NotNull` | **`@NotNull @Valid`.** `@Valid` hace que Bean Validation entre en el record y valide sus campos. `@NotNull` cubre el bloque entero faltante: con binding por constructor, un bloque sin ninguna clave queda null |
| `sitioPorDefecto` | — | **`@NotNull`** sobre el `Long` que ya tiene. No hay ningún `String`, así que `@NotBlank` no se usa |
| `ReevaluacionProperties` | Dejarla para otra tarea | **Entra acá, con el mismo criterio:** es mía, es el mismo cambio y sin la clave R14 deja de cancelar |
| `spring-boot-starter-validation` | Agregarlo | **Ya está en el pom:** no se toca |
| Cómo se prueba | `@SpringBootTest` sin la clave | **`ApplicationContextRunner`,** como `SitioNochesPropertiesTest`: levanta solo el record, sin base ni seguridad. Un caso por cada clave faltante, y otro que lee el `reservas.yml` real y compara con A.7 (si no, un prefijo mal escrito pasaría el test de la falla) |
| El WARN de `revisarEquipos` | Un solo texto nuevo para los dos casos | **Dos `try` y dos textos.** El mismo `catch` atrapa dos fallas distintas, y un texto único sería falso en una de ellas: |
| | | • **Falla `obtenerEquipo`** (ms-equipamiento no responde): no se reasigna nada y sus reservas no se evalúan en esta pasada (0017, punto 4). El texto actual es exacto y se conserva: `No se pudo revisar el equipo N: sus reservas quedan como estaban en esta reevaluación` |
| | | • **Falla `procesarEquipoNoOperativo`:** algunas pudieron quedar reasignadas. Texto nuevo: `No se pudieron procesar todas las reservas del equipo N: se vuelve a intentar en la pasada siguiente`. "Se vuelve a intentar" es cierto porque la operación es idempotente (A.6), y en la pasada siguiente el equipo sigue sin estar operativo |
| ¿Decisión nueva? | Una 0029 | **No hace falta.** No cambia ninguna clave ni ningún valor de A.7, ni ninguna firma de A.6: los records son clases internas de D y no están en el Anexo A. El criterio ya está en la 0028, punto 12 |

**Para A:** validar `ReservasProperties` no le cambia nada. `SitioNochesProperties` ya valida la misma clave, y los dos records conviven sobre el prefijo `reservas.*`. A no tiene que inyectar `ReservasProperties`: no es una flecha del grafo (reglas del equipo, regla 4), y la 0028, punto 12, ya descartó esa alternativa.

**Consecuencias:**

- `ValidadorTurno` y `ReservaService` no cambian: copian los valores a variables `int`, o usan el `Long`, y no comparan ningún `Integer` con `==`.
- Los tests que arman los records a mano con literales siguen compilando, por autoboxing.
- En `ReevaluacionServiceTest`, el test de la falla de la reasignación pasa a buscar el texto nuevo; el de ms-equipamiento caído no cambia.
- `docs/procesos/proceso-c.md`, línea 208, cita el WARN viejo. Se corrige en este fix, porque el MR !68, que la agregó, ya está en `develop`.

## 5. Estructura de archivos

Todo en `ms-observaciones/`, salvo los documentos.

| Archivo | Nuevo o modificado | Responsabilidad |
|---|---|---|
| `src/main/java/.../reserva/ReservasProperties.java` | Modificado | `@Validated`; `@NotNull @Valid` en los dos records anidados; `@NotNull` en el resto; `int` → `Integer` |
| `src/main/java/.../reevaluacion/ReevaluacionProperties.java` | Modificado | `@Validated`; `@NotNull Integer cancelacionClimaHoras` |
| `src/main/java/.../reevaluacion/ReevaluacionService.java` | Modificado | `revisarEquipos` separa las dos fallas; método nuevo `reasignarReservasDe` con el WARN nuevo |
| `src/test/java/.../reserva/ReservasPropertiesTest.java` | Nuevo | Arranca con todas las claves; no arranca sin cada una ni sin cada bloque; lee el `reservas.yml` real |
| `src/test/java/.../reevaluacion/ReevaluacionPropertiesTest.java` | Nuevo | No arranca sin la clave; lee el `reservas.yml` real |
| `src/test/java/.../reevaluacion/ReevaluacionServiceTest.java` | Modificado | Los dos tests de fallas de equipo distinguen los dos textos |
| `docs/procesos/proceso-c.md` | Modificado | Línea 208: los dos WARN |
| `docs/integrantes/d/12-reservas-properties-validacion.md` | Nuevo | Este documento |
| `docs/integrantes/d/10-proceso-b-e2e.md` | Modificado | Sección 17: el pendiente del WARN queda resuelto, y la 0027 de A es ahora la 0028. Sección 4: el mismo dato de la numeración |

No cambian `reservas.yml`, el pom, ningún perfil ni ningún archivo de otra integrante.

## 6. Explicación del código

**`ReservasProperties`.** Sigue siendo el record que `@ConfigurationPropertiesScan` registra solo (decisión 0005, punto 8), y lo siguen inyectando `ReservaService` y `ValidadorTurno` por constructor. Lo nuevo:

- **`@Validated`** sobre el record. Le dice a Spring Boot que, después de enlazar las claves, valide el objeto con Bean Validation. Si hay una violación, lanza `BindValidationException` y el contexto no termina de arrancar.
- **`@NotNull` sobre cada componente.** Para que pueda fallar, el valor tiene que poder ser null. Por eso los números son `Integer`: con un `int`, Spring pone 0 cuando falta la clave.
- **`@Valid` sobre `anticipacion` y `turno`.** Bean Validation no entra solo en un objeto anidado: `@Valid` le pide que valide también los campos de `Anticipacion` y `Turno`. Sin `@Valid`, el `@NotNull` de `turno.multiploMinutos` no se miraría nunca (sección 13 lo comprueba).
- **`@NotNull` sobre los mismos dos componentes.** Si falta el bloque entero, el record anidado no se crea y queda null: `@Valid` no tiene nada que validar, y es `@NotNull` el que falla.

**`ReevaluacionProperties`.** El mismo criterio, con un solo componente. Lo inyecta `ReevaluadorReserva`, que arma `Duration.ofHours(...)` con el valor; el `Integer` se convierte solo.

**Quien usa los valores no cambia.** `ValidadorTurno` copia cada valor a una variable `int` (la conversión es automática), `ReservaService` usa el `Long` del sitio y `ReevaluadorReserva` llama a `Duration.ofHours`. Ninguno compara dos `Integer` con `==`, que con objetos compararía referencias.

**`ReevaluacionService.revisarEquipos`.** Por cada equipo con reservas futuras:

1. Primer `try`: `obtenerEquipo` y la comparación con `OPERATIVO`. Si está operativo, se guarda en el mapa y `continue`. Si falla, sale el WARN de siempre y `continue`: no se reasigna nada.
2. Si llegó hasta acá, el equipo no está operativo: `reasignarReservasDe(equipoId)`.

`reasignarReservasDe` es un método privado nuevo, con su propio `try` alrededor de `procesarEquipoNoOperativo` y el WARN nuevo. Se separó en un método para que cada `try` tenga un solo motivo para fallar y un solo mensaje. El comportamiento no cambia: las mismas llamadas, en el mismo orden, y una falla en un equipo no corta los demás. Lo único que cambia es el texto del segundo caso.

## 7. Flujo de ejecución

**Arranque con una clave faltante** (no hay pedido HTTP):

```mermaid
sequenceDiagram
    participant SA as SpringApplication
    participant CF as reservas.yml (spring.config.import)
    participant B as Binder de @ConfigurationProperties
    participant V as Bean Validation
    SA->>CF: lee application.yml y los cuatro archivos por área
    SA->>B: crea ReservasProperties (lo pide ReservaService)
    B->>B: enlaza reservas.*; la clave faltante queda null
    B->>V: @Validated: valida el record, y por @Valid los anidados
    V-->>B: violación: el campo no debe ser nulo
    B-->>SA: BindValidationException
    SA-->>SA: el contexto no arranca; el log nombra la propiedad
```

En el compose, `/actuator/health` nunca responde, así que el contenedor no llega a `(healthy)`.

**La reevaluación, en `revisarEquipos`:**

```mermaid
flowchart TD
    A[equipo con reservas futuras] --> B{obtenerEquipo}
    B -- lanza --> W1["WARN: No se pudo revisar el equipo N:<br/>sus reservas quedan como estaban"]
    B -- OPERATIVO --> M[al mapa de operativos]
    B -- no operativo --> R{procesarEquipoNoOperativo}
    R -- lanza --> W2["WARN: No se pudieron procesar todas las reservas<br/>del equipo N: se vuelve a intentar"]
    R -- termina --> S[siguiente equipo]
    W1 --> S
    M --> S
    W2 --> S
```

## 8. Interacciones

Ninguna nueva. La validación corre al arrancar, sin llamar a nadie. `revisarEquipos` sigue llamando a ms-equipamiento por `EquipamientoClient` (B), con el token de servicio y los reintentos de `clientes.yml`, y a `ReasignacionService` (B). Las dos flechas ya estaban en el grafo del plan 1.

## 9. Persistencia

No aplica: no cambia ninguna entidad, tabla ni consulta.

## 10. Validaciones y reglas

| Qué | Dónde |
|---|---|
| Las 7 claves de `reservas.*` que usan R13, R15 y A.5 están presentes | `ReservasProperties`, con `@Validated` y `@NotNull`/`@Valid` |
| `reevaluacion.cancelacion-clima-horas` (R14) está presente | `ReevaluacionProperties`, con `@Validated` y `@NotNull` |
| `reservas.sitio-por-defecto` para las noches (A) | `SitioNochesProperties` (A), sin cambios |
| `reservas.cierre-automatico-horas` (B) | `CierreProperties` (B), **sin validar** (sección 17) |

Las reglas R13, R14 y R15 no cambian: siguen en `ValidadorTurno` y `ReevaluadorReserva`. Solo se asegura que sus umbrales existan.

## 11. Manejo de errores

- **Clave faltante:** no hay código HTTP, porque el servicio no llega a atender. El arranque falla con `BindValidationException`, y Spring Boot escribe en el log qué propiedad falta. Ejemplo real, sin `reservas.turno.multiplo-minutos`:

  ```
  ***************************
  APPLICATION FAILED TO START
  ***************************

  Description:

  Binding to target ar.edu.utn.frc.club.observaciones.reserva.ReservasProperties failed:

      Property: reservas.turno.multiploMinutos
      Value: "null"
      Reason: no debe ser nulo


  Action:

  Update your application's configuration
  ```

  Lo saqué con un test descartable, que no quedó en el repositorio: levanta solo el record con `SpringApplicationBuilder`, sin archivos de configuración. La línea `Reason` sale en el idioma de la JVM: en mi máquina, "no debe ser nulo"; en el contenedor, probablemente "must not be null". El resto del texto es de Spring Boot y no cambia.

- **Los dos WARN de `revisarEquipos`:** nivel WARN con stack trace, como antes. No cambian la respuesta de nada: la tarea no tiene pedido HTTP.

## 12. Seguridad

No aplica: no cambia ningún endpoint, rol ni token.

## 13. Pruebas

`cd ms-observaciones && ./mvnw test`: 1364 tests, 0 fallos, 0 errores, 0 omitidos (10/11/2026, con los tres commits de código; los mismos 1364 después del paso 2 y del paso 3). Hay 13 tests nuevos y 2 modificados.

| Test | Contra | Qué prueba |
|---|---|---|
| `ReservasPropertiesTest.conTodasLasClavesArranca` | `ApplicationContextRunner` | Con las 7 claves arranca y da los valores de A.7. Es la base: sin este caso, los de la falla podrían fallar por otro motivo |
| `ReservasPropertiesTest.sinUnaClaveFallaAlArrancar` (9) | `ApplicationContextRunner` | Sin cada una de las 7 claves, y sin el bloque `anticipacion` o `turno` entero, falla con `BindValidationException`, y el mensaje nombra el campo (por ejemplo `'turno.multiploMinutos'`) |
| `ReservasPropertiesTest.leeLosValoresDelReservasYml` | `reservas.yml` real | Llega por el `spring.config.import` y da los valores de A.7 |
| `ReevaluacionPropertiesTest` (2) | `ApplicationContextRunner` y `reservas.yml` real | Sin la clave no arranca; con el yml real da 24 |
| `ReevaluacionServiceTest` (2 modificados) | Mockito y log | ms-equipamiento caído: el texto viejo completo, y no el nuevo. Falla de la reasignación: el texto nuevo completo, y no "quedan como estaban". En los dos, la pasada sigue con el otro equipo |

`ApplicationContextRunner` levanta solo el record, sin base ni seguridad, como `SitioNochesPropertiesTest` (A). Alcanza porque la validación es del record: en la aplicación, `ReservaService` y `ValidadorTurno` lo piden en el constructor, así que si el record no se puede crear, ellos tampoco.

**Comprobé que los tests detectan lo que tienen que detectar:** saqué el `@Valid` un momento y fallaron exactamente los 5 casos de campos anidados. Los dos de bloque entero siguieron fallando por su `@NotNull`. Después lo restauré.

**Ningún perfil ni test se rompió por una clave faltante.** `ArranqueTest` (sin perfil) y `PerfilDemoTest` (perfil `demo`) arrancan con el `reservas.yml` real. El perfil `demo` solo pisa `reevaluacion.cron`, el perfil `fake` no tiene yml propio, `src/test/resources` no tiene yml, y los compose no pisan ninguna clave de `reservas.*`. Los tests que arman los records a mano con literales siguen compilando, por autoboxing.

**Lo que no se probó:**
- **El arranque del contenedor sin una clave,** con `docker compose`. El arranque real está cubierto por `ArranqueTest`, y la falla por los tests de arriba, pero no se borró una clave del yml para ver el contenedor sin llegar a `(healthy)`.
- **El WARN nuevo en una corrida del demo.** Para verlo, `procesarEquipoNoOperativo` tendría que fallar de verdad a mitad de camino, por ejemplo con la base caída entre dos reservas. Está probado con Mockito.

## 14. Configuración

- **Dependencias:** ninguna nueva. `spring-boot-starter-validation` ya estaba en el pom (es la que usan los `@Valid` de los controllers).
- **Parámetros:** las mismas claves y los mismos valores de A.7 en `reservas.yml`. Lo que cambia es que ahora son obligatorias.
- **Perfiles:** `demo` y `fake` no cambian.

## 15. Integración con el resto

- **Ofrece:** que ms-observaciones no arranque con un parámetro de reservas o de la reevaluación faltante. Los dos records siguen siendo internos de D: no están en el Anexo A, y ninguna firma de A.6 cambia.
- **A:** validar `ReservasProperties` no le cambia nada. `SitioNochesProperties` ya valida la misma clave, `reservas.sitio-por-defecto`, y los dos records conviven sobre el prefijo `reservas.*`. **No tiene que inyectar `ReservasProperties`:** no es una flecha del grafo (reglas del equipo, regla 4), y la 0028, punto 12, ya descartó esa alternativa. Hay un WARN parecido en `NochePublicaServiceImpl` ("sus noches quedan como estaban"); no lo revisé, porque es de A.
- **B:**
  - el WARN que sugirió en el MR !63 queda corregido, y solo en el caso que ella describió;
  - `ReasignacionPersistenciaTest.lineasDeAviso` no se afecta, porque el log de `AvisoServiceImpl` no cambia;
  - la línea 208 de `docs/procesos/proceso-c.md`, que revisó en el MR !68, ahora explica los dos WARN;
  - `CierreProperties` tiene el mismo hueco (sección 17).
- **C:** nada.

## 16. Relación con el enunciado

- **Parametrización:** los umbrales de las reglas siguen en archivos de configuración (Anexo A.7), y ahora un parámetro faltante se detecta al arrancar en lugar de convertirse en un 0 silencioso.
- **Logs legibles y verdaderos (plan 8.4):** el WARN de la reevaluación dice qué equipo falló y no afirma algo que puede no ser cierto.

## 17. Limitaciones y pendientes

- **Sugerencia para B: `CierreProperties`.** Lee `reservas.cierre-automatico-horas` con un `int`, sin `@Validated`. Si falta la clave, vale 0: una reserva se podría cerrar a mano solo hasta su fin, y se cerraría sola apenas termina (decisión 0015, punto 10). El arreglo es el mismo que acá: `@Validated` y `@NotNull Integer`, con su test. Es de B, así que no lo toqué.
- **Solo se valida que la clave exista, no su rango.** Un `reservas.turno.multiplo-minutos: 0` escrito a mano sigue arrancando y rompe `ValidadorTurno`. El dominio no fija rangos para los parámetros, y agregarlos sería inventar (reglas del equipo, regla 1). Si el equipo lo quiere, es una decisión nueva.
- **Fuera de alcance, del MR !63:** `buscarPorIdParaActualizar` con `SELECT … FOR UPDATE` (cambia el contrato de A.6) y correr `reevaluacion.cron` en otro segundo. Siguen como sugerencias de B, sin decidir.
- **Un `Integer` puede ser null si alguien arma el record a mano** (por ejemplo, en un test) sin pasar por Spring. La validación solo corre al enlazar las claves. Hoy los tests que lo arman usan literales.
- **El texto del WARN cambió en el [documento 15](15-reevaluacion-pasos.md)** (`fix/d-reevaluacion-pasos`): "No se pudieron procesar todas las reservas del equipo N: se vuelve a intentar en la pasada siguiente" no era cierto en todos los casos.
- **Resuelto en el [documento 20](20-readme-y-resueltos.md)** (`docs/d-readme-y-resueltos`), dos cosas de este documento:
  - **la sección 1 (línea 22)** dice que, si `procesarEquipoNoOperativo` lanza a mitad de camino, quedaron guardadas "las que se reasignaron antes de la falla". El bucle de B no se corta en la reserva que falla: sigue con las demás y lanza al final, así que quedan guardadas todas las que no fallaron, antes o después de la que falló. Ya era así en el código de este MR;
  - **el WARN parecido de A** en `NochePublicaServiceImpl` (sección 3, línea 42) lo resolvió A en el MR !93 (`fix/a-warn-noches-y-avisos`, [documento 20 de A](../a/20-warn-noches-y-avisos.md)), con un WARN para la consulta del equipo y otro para `quitarEquipo`.
