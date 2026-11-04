# 0022 · Revisión de integración: equipo incompleto, tiempos de los tests y club-commons 1.1.1

Propone: Milagros Cerutti (B) · Fecha: 04/11/2026 · Estado: propuesta (MR pendiente; revisoras: A y D por la versión de commons en sus `pom.xml`, y A además por los dos ejemplos de `docs/contratos/socios.md`, que actualiza ella en el mismo MR) · Precisa: 0002 (400 `VALIDACION`), 0006 (punto 5) · Aplica: 0004 (criterio de versión)

## Contexto

Una revisión del código de B encontró tres problemas:

1. **Un número ausente se leía como 0.** `EquipamientoHttp` leía el `EquipoDTO` de A.3 directo en el record `Equipo` de ms-observaciones, que tiene `double` en `umbralVientoKmh`, `horasUso` y `horasMantenimiento`. Si ms-equipamiento mandaba el JSON sin uno de esos campos, o con `null`, Jackson ponía 0. Un umbral de viento de 0 km/h haría que R11 rechazara cualquier noche con viento, y nadie se enteraría de que la respuesta estaba mal.
2. **`TimeoutTest` falló una vez por tiempo real.** Exigía que la falla tardara entre 2,5 y 4,5 s, y en una corrida tardó 5,14 s. `PedidoDeTokenTest` de ms-equipamiento tenía los mismos límites.
3. **No todos los 400 llevaban `errores`.** A.4 dice que el 400 `VALIDACION` lleva `errores: [{campo, mensaje}]`. En commons 1.1.0, el 400 de un cuerpo que no se puede leer (JSON mal formado, vacío, un enum que no existe), el de un parámetro faltante o de tipo incorrecto, y el de `FranjaHorariaInvalidaException` salían sin `errores`. Los de Spring, además, tenían el `detail` en inglés ("Failed to read request").

## Decisión

1. **Los nueve campos de `EquipoDTO` son obligatorios en la respuesta de ms-equipamiento.**
   - En ms-equipamiento todos son `NOT NULL` en la entidad, así que uno que falte nunca es un dato válido.
   - `EquipamientoHttp` lee el JSON en `cliente/equipamiento/dto/EquipoRespuesta`, un record con los mismos campos que admite `null` (`Double` en lugar de `double`), y lo pasa a mano a `Equipo` con `aEquipo()`. Se llama `EquipoRespuesta` para no confundirlo con el `EquipoDTO` de ms-equipamiento.
   - El record `Equipo` **no cambia**: sigue con `double`, y D y C lo usan sin cambios.
   - **Un campo faltante o `null` es una respuesta inesperada de ms-equipamiento,** y se trata igual que el resto de sus fallas. `aEquipo()` lanza `RestClientException`, la misma excepción que ya produce un JSON mal formado, dentro del método con `@Retry`. Así se reintenta 4 veces, cuenta para abrir el circuito y `EquipamientoClientImpl` la traduce a `ServicioNoDisponibleException` (503). La tabla del punto 5 de la 0006 suma una fila: "respuesta 2xx con un campo obligatorio ausente → 503".
   - Una respuesta 2xx sin cuerpo se trata igual.
   - En una lista de `buscarOperativos`, un solo equipo incompleto hace fallar toda la búsqueda: no se descarta en silencio, porque la reasignación elegiría entre menos equipos de los que hay.
   - Un 0 que llega escrito en el JSON (`"horasUso": 0.0`, un equipo recién dado de alta) es válido y se respeta.

2. **Criterio para A, para que lo aplique en `Elegibilidad`** (es de A: B no lo toca). `Elegibilidad` lee el JSON de A.3 con `boolean` (`activo`, `cuotaAlDia`, `habilitado`) e `int` (`cupoSemanal`). Un campo ausente quedaría en `false` o `0`, y un `cupoSemanal` de 0 rechazaría con R2 a una socia que tiene cupo. El criterio es el mismo:
   - leer en un DTO que admita `null` y pasarlo a mano;
   - son obligatorios `socioId`, `activo`, `cuotaAlDia`, `habilitado`, `categoria` y `cupoSemanal`;
   - `suspendidoHasta` es el único que puede ser `null` (A.3: "`null` si no hay suspensión vigente");
   - si falta un campo obligatorio, lanzar la misma excepción que un JSON mal formado, dentro del `@Retry`, para que termine en 503 como el resto de las fallas de ms-socios.

3. **Los tests de timeout comprueban un mínimo exacto y un máximo amplio.**
   - **Mínimo: el timeout entero** (`ClientesHttpConfig.TIMEOUT` y `ClienteObservacionesConfig.TIMEOUT`, 3 s). Un socket no corta la lectura antes del tiempo configurado, así que ese límite no depende de la máquina. Si fallara, significaría que el timeout cambió.
   - **Máximo: menos de 9 s.** Deja casi 6 s de margen para una máquina cargada y sigue por debajo de los 10 s en que el servidor de prueba se libera. Si el timeout no funcionara, la falla llegaría a los 10 s, o no llegaría, y el test fallaría igual.
   - Vale para `TimeoutTest` (ms-observaciones) y `PedidoDeTokenTest` (ms-equipamiento).

4. **Todo 400 lleva `errores` y el `detail` en español.** En `ManejadorGlobalErrores`:

   | 400 | `detail` | `errores` |
   |---|---|---|
   | Cuerpo que no se puede leer (`HttpMessageNotReadableException`: JSON mal formado, vacío, un tipo o enum inválido) | "El cuerpo del pedido no se puede leer" | `[]` |
   | Parámetro faltante (`MissingServletRequestParameterException`) | "Hay datos inválidos en el pedido" | `[{ "campo": "<parámetro>", "mensaje": "Es obligatorio" }]` |
   | Parámetro de tipo incorrecto (`TypeMismatchException`, por ejemplo `?numero=abc`) | "Hay datos inválidos en el pedido" | `[{ "campo": "<parámetro>", "mensaje": "No tiene el tipo esperado" }]` |
   | Cualquier otro 400 del framework | "Hay datos inválidos en el pedido" | `[]` |
   | `FranjaHorariaInvalidaException` | El de la excepción (ya está en español) | `[]` |
   | `@Valid`, `@Validated` y restricciones de parámetros | Sin cambios | Sin cambios: uno por campo |

   - El `type`, el `title` y el `codigo` (`VALIDACION`) no cambian.
   - Cuando no hay un campo que nombrar, la lista va vacía y no se omite: así un cliente siempre puede leer `errores` sin preguntar antes si existe.
   - El cuerpo que no se puede leer no nombra el campo: el mensaje de Jackson trae detalles internos (clases, posiciones), y el `detail` de Spring no se pasa porque está en inglés.

5. **club-commons 1.1.1.** Con el criterio de la 0004: el cambio no agrega ni modifica ninguna clase ni firma pública (las constantes nuevas de `ManejadorGlobalErrores` son *package-private*). Solo corrige el cuerpo de una respuesta para que cumpla A.4, así que es un *patch*: 1.1.0 → 1.1.1.
   - Como en la 0011, punto 7, en el mismo MR se actualiza solo la propiedad `club-commons.version` de los tres servicios: `ms-equipamiento/pom.xml` (B), `ms-socios/pom.xml` (A) y `ms-observaciones/pom.xml` (D).
   - **A y D son revisoras de esa línea.** No se toca ninguna otra línea de sus archivos.
   - El Gateway (C) no depende de commons.

## Alternativas

- **Cambiar `Equipo` a `Double`** (punto 1): obligaría a D y a C a revisar cada uso de `umbralVientoKmh()` y de las horas (un `null` desempaquetado lanza `NullPointerException` lejos de donde llegó). El problema está en la lectura, y se resuelve ahí.
- **Activar `FAIL_ON_NULL_FOR_PRIMITIVES` o anotar `Equipo` con `@JsonProperty(required = true)`** (punto 1): depende de la configuración de Jackson (la primera opción cambia el `ObjectMapper` de todo el servicio, y la segunda solo cubre el campo ausente, no el `null`), y el CLAUDE.md pide mapear a mano.
- **Traducir el campo faltante a 500** (punto 1): la 0006 deja el 500 para los errores nuestros, y acá el que respondió mal fue el otro servicio.
- **Descartar el equipo incompleto en `buscarOperativos`** (punto 1): esconde el problema y cambia el resultado de la reasignación.
- **Subir el máximo y dejar el mínimo en 2,5 s** (punto 3): un mínimo menor que el timeout no comprueba que se esperó el tiempo configurado.
- **Medir con un reloj simulado** (punto 3): el timeout lo mide el socket del sistema operativo, no el `Clock` del servicio. El test tiene que medir tiempo real.
- **Pasar el `detail` de Spring o el mensaje de Jackson** (punto 4): están en inglés y pueden exponer nombres de clases.
- **Omitir `errores` cuando está vacío** (punto 4): A.4 lo pide en el 400.
- **Subir a 1.2.0** (punto 5): anunciaría algo público nuevo que no hay (0004).

## Consecuencias

- **A (ms-socios y `SociosClient`):**
  - revisa la línea de `club-commons.version` en `ms-socios/pom.xml`;
  - aplica el punto 2 en `Elegibilidad` cuando le parezca, en un MR suyo;
  - **en este mismo MR**, actualiza los dos ejemplos de `docs/contratos/socios.md` que cambian (ver el último punto) y sus tests en ms-socios: `ElegibilidadInternoControllerTest.habilitacionInvalidaResponde400AntesQueElRol`, `InasistenciaInternoControllerTest.errorInasistenciaMotivoDesconocido` e `InasistenciaInternoControllerTest.unaFechaConFormatoInvalidoResponde400SinErrores`, que hoy exigen que no haya `errores`. B no toca esos archivos.
- **D (ms-observaciones):**
  - revisa la línea de `club-commons.version` en `ms-observaciones/pom.xml`;
  - `obtenerEquipo` y `buscarOperativos` siguen lanzando las mismas excepciones, ahora también por una respuesta incompleta; su código no cambia.
- **C:** no cambia nada. Si replica el 400 en el Gateway, usa la misma forma.
- **Las cuatro:** después de fusionar, corren `./scripts/build-all.sh` (plan 6.4) para tener 1.1.1 en el `.m2`.
- **A.4 no cambia:** el 400 pasa a cumplir lo que A.4 ya decía.
- **Sí cambian dos ejemplos de `docs/contratos/socios.md`**, que decían que el 400 "no lleva `errores`" y que ahora pasan a llevarla:

  | Ejemplo | Antes | Con 1.1.1 |
  |---|---|---|
  | `error-elegibilidad-habilitacion-invalida` (`?habilitacion=EXPERTA`) | Sin `errores` | `errores: [{ "campo": "habilitacion", "mensaje": "No tiene el tipo esperado" }]` (parámetro de tipo incorrecto, punto 4) |
  | `error-inasistencia-motivo-desconocido` (`"motivo": "OTRO"`) | Sin `errores` | `errores: []` (cuerpo que no se puede leer, punto 4) |

  En el primero cambia una parte que el contrato de socios declara como contrato: el `campo` de cada elemento de `errores`. Estos cambios y sus tests los hace A, la dueña del contrato y de ms-socios, en este mismo MR (ver las consecuencias para A), así `develop` no queda con ms-socios en rojo.
