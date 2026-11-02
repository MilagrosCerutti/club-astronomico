# 03 · Proceso A: crear y modificar reservas
Autora: Valentina Bolaño (D) · MR: pendiente · Estado: en desarrollo (secciones 1 a 4; el resto se completa en el último paso) · Decisiones: `docs/decisiones/0013-proceso-a-reservas.md` · Contrato: `docs/contratos/interfaces-observaciones.md`

## 1. Objetivo funcional

Hoy los turnos del club se pierden porque el cielo se nubló, el objeto no estaba visible o el equipo estaba en reparación. Esta tarea hace que un socio pueda pedir un turno y que el sistema, antes de aceptarlo, verifique tres cosas: que el socio pueda reservar, que el equipo sirva y que el cielo lo permita.

- **Crear:** el socio elige equipo, objeto y horario. La respuesta es una de tres: la reserva queda **confirmada**; queda **condicional**, porque falta un dato que se va a verificar después (por ejemplo, el turno está demasiado lejos para tener pronóstico); o se **rechaza**, con la regla que no se cumple.
- **Modificar:** el socio cambia su propia reserva, siempre que falten al menos 2 h para el turno. Se vuelve a controlar todo con los datos nuevos. Si algo no pasa, conserva la reserva que tenía: nunca la pierde por intentar cambiarla.
- **Si ms-socios o ms-equipamiento no responden,** no se crea ni se cambia nada, y el socio recibe un error claro: no se puede asumir que está habilitado ni que el equipo funciona.

Consultar y cancelar reservas son la tarea 4, y la reevaluación horaria, la tarea 5.

## 2. Relación con el dominio

- **Dominio §6, proceso A, pasos 1 a 7:** es exactamente lo que implementa esta tarea, incluido el párrafo final sobre modificar.
- **Reglas:**
  - **R1:** socio activo, con la cuota al día y sin suspensión. Lo deduce ms-observaciones de la elegibilidad (A.3).
  - **R2:** cupo semanal de reservas activas. ms-socios informa el cupo y ms-observaciones cuenta. La semana va de lunes a domingo en hora argentina (plan 2.1).
  - **R3:** el socio tiene la habilitación que pide el equipo.
  - **R5:** equipo operativo y apto para la categoría del objeto. Un ACCESORIO no se reserva solo (dominio §4).
  - **R8 a R11 y R12:** las evalúa `EvaluadorFactibilidad` (C). Esta tarea solo aplica el veredicto, con la tabla de A.6.
  - **R13:** anticipación y duración; al modificar, el inicio actual y el nuevo a 2 h o más.
  - **R15:** un socio solo modifica sus propias reservas, antes de que empiecen. Acá solo la parte de modificar; cancelar es la tarea 4.
  - **R17:** un equipo no puede tener dos reservas activas en la misma franja, ni una reserva y una noche pública programada. Al modificar, ni R2 ni R17 cuentan a la reserva misma.
- **Dominio §8:** ms-socios o ms-equipamiento caídos dan 503 y no se guarda nada. Horizons u Open-Meteo caídos dejan la reserva CONDICIONAL con su advertencia.
- **Dominio §9:** rol SOCIO y autorización por propiedad (403 si la reserva es ajena).
- **Dominio §11:** las transiciones de la tabla de estados "(creación)" y "CONFIRMADA o CONDICIONAL → CONFIRMADA o CONDICIONAL", con los métodos de `Reserva` de la tarea 2.
- **Plan:** C.1 (modificar), C.2 (orden de los controles), A.4 (códigos), A.5 (endpoints y `ReservaDTO`), A.6 (interfaces y tabla de veredictos), A.7 (parámetros), 2.1 (`Clock`, franja semiabierta, semana de R2, errores).

## 3. Responsabilidad arquitectónica

El plan 2.6 y 3 me asignan el paquete `reserva/` y la fila "`reserva` (proceso A, R15)". El proceso A es de ms-observaciones porque es el que inicia la colaboración: ninguno de los otros servicios conoce reservas (ms-socios solo informa el cupo, y ms-equipamiento no sabe de franjas horarias). Cada dato se le pide a su dueño.

`ReservaService` es el que orquesta y no decide lo que no le toca: R5 lo calcula con los datos de ms-equipamiento y del catálogo, R1 y R3 con los de ms-socios, cielo y clima los decide el evaluador, y los cambios de estado los decide el State.

Depende solo de lo que figura como flecha en el grafo del plan 1 (`EvaluadorFactibilidad`, `SociosClient`, `EquipamientoClient`, `NocheConsultas`, `AvisoService`, y lo mío), más la flecha al catálogo que propone la decisión 0013, punto 2. Programa contra las interfaces, no contra los fakes: cuando A, B y C enchufen las reales en el Hito 1, lo único que cambia acá es quitar los `@Lazy` (sección 4.2).

**Qué no le corresponde a esta tarea:**
- Consultar reservas y cancelar (R15): tarea 4. La reevaluación: tarea 5.
- Las implementaciones de `SociosClient` y `NocheConsultas` (A), de `EquipamientoClient` (B) y del evaluador y el catálogo (C). No se toca ninguno de esos paquetes.
- `factibilidad.yml`, `clientes.yml` y `noches.yml`: cada una edita el suyo.
- Aplicar en `SeguridadConfig` el fragmento de commons 1.1.0 (decisión 0011). Es un pendiente mío, pero no es del proceso A: va en otro MR. Hasta entonces, el 401 de ms-observaciones sale sin ProblemDetail.

## 4. Decisiones de diseño

Las que no están en el dominio ni en el plan están en la decisión 0013, con estado "propuesta".

### 4.1 Orden de los controles

El primer control que falla define el error (C.2).

| # | Al crear | Respuesta si falla |
|---|---|---|
| 1 | R13: anticipación y después duración | 422 `R13_ANTICIPACION`, `R13_DURACION` |
| 2 | R17: otra reserva activa; después, noche programada | 409 `SOLAPAMIENTO` |
| 3 | Objeto y sitio existen (decisión 0013, punto 2) | 404 `OBJETO_NO_ENCONTRADO`, `SITIO_NO_ENCONTRADO` |
| 4 | Equipo existe, está operativo, no es ACCESORIO y es apto | 404 `EQUIPO_NO_ENCONTRADO`; 422 `R5_EQUIPO_NO_OPERATIVO`, `R5_EQUIPO_NO_APTO` |
| 5 | R1, R3 y R2 | 422 `R1_SOCIO_NO_HABILITADO`, `R3_SIN_HABILITACION`, `R2_CUPO_AGOTADO` |
| 6 | Cielo y clima | 422 con la `regla` y el `codigo` del evaluador |

Una caída de ms-equipamiento o de ms-socios da 503 `SERVICIO_NO_DISPONIBLE`. Hasta acá no se guardó nada.

**Al modificar**, antes de eso (decisión 0013, punto 3): 404 `RESERVA_NO_ENCONTRADA`, 403 `PROHIBIDO`, 409 `TRANSICION_INVALIDA` y 422 `R15_FUERA_DE_PLAZO` si el inicio actual está a menos de 2 h. Después sigue desde el paso 1 con los datos nuevos, excluyendo la propia reserva en R17 y R2.

### 4.2 Dependencias

| Decisión | Alternativas | Elegida y por qué |
|---|---|---|
| Arranque sin el perfil `fake` | a) `@Profile("fake")` en el service; b) esperar a A; c) un fake siempre activo | **`@Lazy` temporal en `SociosClient` y `NocheConsultas`, con un `TODO` que dice que se quita en el Hito 1.** Hoy solo tienen fake, y el compose y `ArranqueTest` corren sin ese perfil: con una dependencia normal, ms-observaciones no arrancaría para ninguna de las cuatro. a) sacaría los endpoints del compose y de Swagger, y obligaría a cambiar código; c) dejaría pasar R17 sin controlar las noches. Costo: sin el perfil `fake`, un pedido que llegue ahí da 500 hasta el Hito 1. Decisión 0013, punto 1 |
| Categoría del objeto para R5 | a) Los repositorios de C; b) agregarla a un contrato de A.6 | **`CatalogoService.buscarObjeto` y `buscarSitio`.** Dependen solo de repositorios, así que no arman ciclo, y C ya previó ese uso. a) repite los 404; b) cambia contratos por un dato que el catálogo ya tiene. **C tiene que aceptar la flecha.** Decisión 0013, punto 2 |
| Dónde van los 404 de objeto y sitio | Al controlar la aptitud | **Después de R17 y antes de ms-equipamiento,** para no hacer una llamada remota en vano |
| Leer reservas | Agregar el conteo a `ReservaConsultas` | R17 por `ReservaConsultas`, como pide CLAUDE.md. El conteo de R2 por `ReservaRepository`, porque solo lo usa `ReservaService` y agregarlo a la interfaz cambiaría A.6 para nadie más |

### 4.3 R13 y parámetros

| Decisión | Alternativas | Elegida y por qué |
|---|---|---|
| Dónde está R13 | Métodos privados de `ReservaService` | **`ValidadorTurno`, un bean aparte.** Lo usan crear y modificar, y se prueba con un reloj fijo sin ningún mock |
| Parámetros | `@Value` en cada clase | **`ReservasProperties`**, un `record` con `@ConfigurationProperties("reservas")`, como `FactibilidadProperties` de C. El scan lo registra solo (decisión 0005, punto 8). Solo tiene lo que usa esta tarea: las tareas 4 y 5 suman sus claves. `reservas.yml` no cambia |
| Límites de la anticipación | Exclusivos | **Inclusivos:** 2 h y 30 días exactos pasan. El dominio §5 lo dice para las 2 h, y "máximo 30 días" incluye al 30. Un inicio en el pasado da una anticipación negativa y sale como `R13_ANTICIPACION` |
| Qué es un día | Días de calendario en hora argentina | **24 h sobre el `Instant`,** el mismo criterio que la decisión 0012. Argentina no tiene cambio de hora, y así hay menos casos para probar |
| Orden dentro de R13 | Duración primero | **Anticipación y después duración,** como lo enuncia R13 |
| Orden dentro de la duración | Calcular primero el múltiplo | **Mínimo, máximo y recién después el múltiplo.** Calcular en nanosegundos una duración sin límite (un `fin` del año 9000) desborda `toNanos()` y daría 500 en lugar de `R13_DURACION` |
| `inicio >= fin` | `R13_DURACION` | **400 `VALIDACION`,** como ya hace `FranjaHoraria` (decisión 0002): no es una duración corta, es un pedido mal armado |
| Segundos en `inicio` o `fin` | a) Redondear; b) que C lo trate como cielo sin verificar | **400 `VALIDACION`,** con un `@AssertTrue` en `ReservaPedido`: `HorizonsAdapter` exige minutos exactos y, sin este control, daría 500. a) cambiaría el turno sin avisar; b) dejaría una reserva que nunca se puede verificar. Decisión 0013, punto 4 |

### 4.4 R2

| Decisión | Alternativas | Elegida y por qué |
|---|---|---|
| Qué estados cuentan | — | CONFIRMADA, CONDICIONAL y REACOMODO_PENDIENTE (dominio, R2). Se reusa `ReservaConsultasImpl.ACTIVAS`: "activa" queda escrito en un solo lugar |
| Dónde se cuenta | Traer las reservas y contar en Java | Una consulta en `ReservaRepository`, con `inicio >= lunes` e `inicio < lunes siguiente`: el intervalo semiabierto del plan 2.1 |
| De qué semana es una reserva | Por `fin`, o por superposición con la semana | **Por `inicio`** (decisión 0013, punto 7): R2 dice que se toma la semana que contiene el inicio del turno |
| Zona horaria | Un parámetro | **Constante `America/Argentina/Cordoba`** (plan 2.1): A.7 no define ninguna clave |
| Comparación | `activas > cupo` | **`activas >= cupo` rechaza:** con cupo 2 y dos activas, la tercera no entra |

### 4.5 Veredictos y estado

| Decisión | Alternativas | Elegida y por qué |
|---|---|---|
| Aplicar el veredicto (A.6) | a) Una cadena de `if`; b) un `switch` como sentencia | **Un `switch` como expresión sobre `Veredicto`, dentro de los controles:** `FACTIBLE` da confirmar; `CLIMA_FUERA_DE_ALCANCE`, `CLIMA_SIN_VERIFICAR` y `CIELO_SIN_VERIFICAR` dan dejar condicional; `NO_FACTIBLE` lanza el 422 antes de tocar la reserva. Solo la expresión obliga a cubrir todos los valores: si alguien agrega uno al enum, no compila hasta decidir qué hace. La sentencia b) lo dejaría pasar en silencio |
| Advertencias | Agregar una para el turno fuera de alcance | Las que trae el resultado, sin agregar nada: `confirmar` y `dejarCondicional` ya las guardan. `CLIMA_FUERA_DE_ALCANCE` queda CONDICIONAL sin advertencia, como dice A.6 |
| `registrarEvaluacion` | — | No se usa en este proceso: `confirmar` y `dejarCondicional` ya guardan la evaluación |
| 404 de ms-socios | Traducirlo en `SociosClient` | **En `ReservaService`, a 422 `R1_SOCIO_NO_HABILITADO`** (A.4), con un `catch` solo alrededor de `consultarElegibilidad`. B usa el mismo cliente con otro token, y ahí un 404 no significa lo mismo. Decisión 0013, punto 5 |

### 4.6 Modificar y transacción

| Decisión | Alternativas | Elegida y por qué |
|---|---|---|
| 409 antes de las llamadas remotas | a) Comparar el estado en el servicio; b) llamar a `modificar` primero y confiar en el rollback | **`Reserva.verificarModificable()`,** que le pregunta al State sin cambiar nada. a) repite una regla del State; b) deja el objeto cambiado durante las llamadas, y las consultas harían un flush de datos sin validar. Decisión 0013, punto 3 |
| Código del inicio a menos de 2 h | Distinguir "empezada" de "faltan menos de 2 h" | **Actual: `R15_FUERA_DE_PLAZO`. Nuevo: `R13_ANTICIPACION`.** C.1 da los dos sin asignarlos. Decisión 0013, punto 6 |
| Si falla, queda igual | Restaurar los datos a mano | **`@Transactional` y todos los controles antes de tocar la entidad.** Después de `modificar` solo queda aplicar el veredicto, que ya se sabe que no es un rechazo |
| `categoriaSocio` al modificar | Actualizarla | **No cambia:** es la copia "al momento de reservar" (dominio §4), y `modificar` (A.6) no la recibe |
| `sitioId` ausente en el `PUT` | Conservar el anterior | **Sitio por defecto,** como dice A.5 para los dos métodos. Decisión 0013, punto 8 |

### 4.7 DTOs y avisos

| Decisión | Alternativas | Elegida y por qué |
|---|---|---|
| `socioId` | Un campo del cuerpo | **El `sub` del JWT.** Si el cuerpo trae `socioId`, se ignora: `ReservaPedido` no tiene ese campo |
| `ReservaDTO` | Records propios para los campos anidados | **Reusa `UltimaEvaluacion` y `Aviso`,** que ya son exactamente el JSON de A.5. La entidad nunca sale del servicio (plan 2.1) |
| Dónde se mapea | En el controller | **En `ReservaService`, dentro de la transacción,** con `ReservaDTO.desde(...)`, como `CatalogoService` |
| Orden de guardar y avisar | Avisar y después guardar (decisión 0005) | **Guardar y después avisar:** el log lleva el id de la reserva (plan 8.4). El aviso se guarda al confirmar la transacción, y si algo falla el rollback deshace los dos. Decisión 0013, punto 9 |

### 4.8 Pruebas

| Decisión | Alternativas | Elegida y por qué |
|---|---|---|
| R13 | Probarlo a través del servicio | `ValidadorTurnoTest`, unitario, con los valores límite del dominio §5 y `Clock` fijo |
| R17 | Volver a probar las consultas | Ya están probadas contra PostgreSQL en `ReservaConsultasImplTest` (contiguas, superposición, `excluirReservaId`). No se duplican: acá solo se prueba que el servicio las usa |
| R2 | H2 | `@DataJpaTest` con Testcontainers (plan 2.1), con el borde lunes 00:00 argentino, que en UTC es lunes 03:00Z: a las 02:59Z todavía es domingo en Argentina y cuenta en la semana anterior |
| `ReservaService` | Una base real en todos los casos | Mockito: un test por cada resultado del orden C.2 |
| Rollback y aviso guardado | Confiar en Mockito | **Un test con transacción real:** Mockito no puede probar que `@Transactional` deshace lo hecho, ni que el aviso llega a la base |
| Controller | Levantar toda la aplicación | `@WebMvcTest` con `jwt()`: SOCIO, otro rol, sin token y cuerpo inválido |

### 4.9 Lo que no está literal en el plan

Lo que agregué o decidí sin que el dominio ni el plan lo digan con esas palabras. Si afecta a otra integrante, también está en la decisión 0013.

| Qué | Por qué se hizo | Alternativa | Paso |
|---|---|---|---|
| `ValidadorTurno` y `ReservasProperties` | Sección 4.3 | Métodos privados y `@Value` | 1 |
| Conteo de R2 por `inicio` | Decisión 0013, punto 7 | Por `fin` o por superposición | 2 |
| `@Lazy` temporal | Decisión 0013, punto 1 | `@Profile("fake")` en el service | 3 |
| Flecha al catálogo y 404 de objeto y sitio antes de ms-equipamiento | Decisión 0013, punto 2 | Repositorios de C; buscar al controlar la aptitud | 3 |
| 400 si `inicio` o `fin` tienen segundos | Decisión 0013, punto 4 | Redondear | 3 |
| 404 de ms-socios traducido en el servicio | Decisión 0013, punto 5 | Traducirlo en el cliente | 3 |
| Guardar antes de avisar | Decisión 0013, punto 9 | Avisar antes (decisión 0005) | 3 |
| `verificarModificable()` y su lugar en el orden | Decisión 0013, punto 3 | Comparar el estado en el servicio | 4 |
| `R15_FUERA_DE_PLAZO` también en las últimas 2 h | Decisión 0013, punto 6 | Distinguir si ya empezó | 4 |
| Sin `sitioId` en el `PUT`, sitio por defecto | Decisión 0013, punto 8 | Conservar el anterior | 4 |
