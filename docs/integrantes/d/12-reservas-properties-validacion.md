# 12 · Validación de ReservasProperties al arrancar y el aviso de revisarEquipos
Autora: Valentina Bolaño (D) · MR: pendiente · Revisora: Milagros Cerutti (B), porque los dos cambios salen de la sección 17 de su documento 12 (MR !63) · Estado: plan (secciones 1 a 4) · Rama: `fix/d-reservas-properties-validacion` · Decisiones: no hay una decisión nueva (sección 4). Sigue el criterio de `0028-noches-r19-r20.md`, punto 12, y respeta la 0017, punto 4 · Origen: documento 10, sección 17, y `docs/integrantes/b/12-reasignacion-concurrencia.md`, sección 17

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

Ahora, en cualquiera de esos casos, el arranque falla con un mensaje de Spring que nombra la propiedad. En el compose, el contenedor no llega a `(healthy)`.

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
| Tipo de los números | `int` con `@NotNull`; `int` con `@Positive` | **`Integer` con `@NotNull`.** Un `int` nunca es null: sin la clave, Spring le pone 0, y `@NotNull` no tiene nada que rechazar. `@Positive` detectaría el 0, pero mezcla "falta la clave" con "vale 0", y el dominio no fija rangos para los parámetros (CLAUDE.md, regla 1: no inventar) |
| Records anidados (`anticipacion`, `turno`) | Solo `@Valid`; solo `@NotNull` | **`@NotNull @Valid`.** `@Valid` hace que Bean Validation entre en el record y valide sus campos. `@NotNull` cubre el bloque entero faltante: con binding por constructor, un bloque sin ninguna clave queda null |
| `sitioPorDefecto` | — | **`@NotNull`** sobre el `Long` que ya tiene. No hay ningún `String`, así que `@NotBlank` no se usa |
| `ReevaluacionProperties` | Dejarla para otra tarea | **Entra acá, con el mismo criterio:** es mía, es el mismo cambio y sin la clave R14 deja de cancelar |
| `spring-boot-starter-validation` | Agregarlo | **Ya está en el pom:** no se toca |
| Cómo se prueba | `@SpringBootTest` sin la clave | **`ApplicationContextRunner`,** como `SitioNochesPropertiesTest`: levanta solo el record, sin base ni seguridad. Un caso por cada clave faltante, y otro que lee el `reservas.yml` real y compara con A.7 (si no, un prefijo mal escrito pasaría el test de la falla) |
| El WARN de `revisarEquipos` | Un solo texto nuevo para los dos casos | **Dos `try` y dos textos.** El mismo `catch` atrapa dos fallas distintas, y un texto único sería falso en una de ellas: |
| | | • **Falla `obtenerEquipo`** (ms-equipamiento no responde): no se reasigna nada y sus reservas no se evalúan en esta pasada (0017, punto 4). El texto actual es exacto y se conserva: `No se pudo revisar el equipo N: sus reservas quedan como estaban en esta reevaluación` |
| | | • **Falla `procesarEquipoNoOperativo`:** algunas pudieron quedar reasignadas. Texto nuevo: `No se pudieron procesar todas las reservas del equipo N: se vuelve a intentar en la pasada siguiente`. "Se vuelve a intentar" es cierto porque la operación es idempotente (A.6), y en la pasada siguiente el equipo sigue sin estar operativo |
| ¿Decisión nueva? | Una 0029 | **No hace falta.** No cambia ninguna clave ni ningún valor de A.7, ni ninguna firma de A.6: los records son clases internas de D y no están en el Anexo A. El criterio ya está en la 0028, punto 12 |

**Para A:** validar `ReservasProperties` no le cambia nada. `SitioNochesProperties` ya valida la misma clave, y los dos records conviven sobre el prefijo `reservas.*`. A no tiene que inyectar `ReservasProperties`: no es una flecha del grafo (CLAUDE.md, regla 4), y la 0028, punto 12, ya descartó esa alternativa.

**Consecuencias:**

- `ValidadorTurno` y `ReservaService` no cambian: copian los valores a variables `int`, o usan el `Long`, y no comparan ningún `Integer` con `==`.
- Los tests que arman los records a mano con literales siguen compilando, por autoboxing.
- En `ReevaluacionServiceTest`, el test de la falla de la reasignación pasa a buscar el texto nuevo; el de ms-equipamiento caído no cambia.
- `docs/procesos/proceso-c.md`, línea 208, cita el WARN viejo. Se corrige en el paso 3: el MR !68 ya está en `develop`.
