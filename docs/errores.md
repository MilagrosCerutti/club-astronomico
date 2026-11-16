# Catálogo de códigos de error

Todos los `codigo` de ProblemDetail que pueden responder el Gateway y los tres servicios: quién responde cada uno, cuándo, y qué test o pedido de colección lo prueba. Lo mantiene D ([documento 13](integrantes/d/13-readme-hito-3.md)), pero **cada fila es de la dueña del servicio o del paquete que responde ese código**, que la confirma o la corrige.

Revisado contra `develop` en `1a8c141`, el 10/11/2026. Matriz sumada el 14/11/2026 (MR !75). Filas de reservas actualizadas el 16/11/2026 (MR !90, [documento 17 de D](integrantes/d/17-validaciones-swagger.md)): `VALIDACION`, `SOLAPAMIENTO`, R8 a R11 y R13.

## Formato

Todos los errores son ProblemDetail (`type`, `title`, `status`, `detail`, `instance`) más `codigo`, y `regla` en los 422 (plan, Anexo A.4). Un 400 suma `errores: [{campo, mensaje}]`. Los servicios los arman con `club-commons/error/` (decisión 0002), y el 401 y el 403 del filtro de seguridad, con `club-commons/seguridad/RespuestasSeguridad`. El Gateway tiene su propio `RespuestasSeguridad` para el 401 y el 403.

```json
{
  "type": "https://club-astronomico.local/errores/regla-negocio",
  "title": "Regla de negocio violada",
  "status": 422,
  "detail": "Marte queda por debajo de 25° entre las 04:30 y las 05:00 UTC",
  "instance": "/api/reservas",
  "codigo": "R8_ALTURA_MINIMA",
  "regla": "R8"
}
```

## Cómo leer la tabla

- **Una fila por código y servicio,** porque el test que lo prueba es distinto en cada uno. Excepción: los cinco códigos genéricos de commons que no están en A.4 van en una sola fila, "los tres servicios (club-commons)", porque los arma el mismo manejador y su test está en commons.
- **Servicio:** el que responde. Entre paréntesis, la dueña del paquete cuando no es la del servicio.
- **Test o pedido:** la clase de test que controla el `codigo` en la respuesta (en algunos casos, el método), y los pedidos de las colecciones de [`docs/pruebas/`](pruebas/) que lo comparan con `expect(…codigo).to.equal(…)`.
- **Marcas:**
  - **No está en A.4:** el código existe en el código, pero no en la tabla del Anexo A.4 del plan.
  - **⚠ Sin test ni pedido:** nada lo verifica.
  - **⚠ Código sin verificar:** se prueba el comportamiento, pero ningún test compara el `codigo`.

## Tabla

| `codigo` | HTTP | Servicio | Cuándo | Test o pedido |
|---|---|---|---|---|
| `VALIDACION` | 400 | ms-socios | Cuerpo o parámetros inválidos (`@Valid`); un id de socio que no es un UUID en minúsculas (`@IdSocio`, 0023, punto 2): el `{id}` de las rutas de socios, habilitaciones, inasistencias y suspensiones, el `id` del alta y el `socioId` de `POST /api/habilitaciones` | `SocioControllerTest`, `HabilitacionControllerTest`, `SuspensionControllerTest`, `InasistenciaControllerTest`; en los internos: `ElegibilidadInternoControllerTest` (habilitación inválida) e `InasistenciaInternoControllerTest` (cuerpo inválido) |
| `VALIDACION` | 400 | ms-equipamiento | Cuerpo o parámetros inválidos | `EquipoControllerTest`, `EndpointsInternosTest` |
| `VALIDACION` | 400 | ms-observaciones | Cuerpo o parámetros inválidos; `horasUso` mayores que el turno al cerrar (B, 0015, punto 8). Franja con el inicio igual o posterior al fin: **en reservas (D)** la rechaza la validación del cuerpo (`ReservaPedido`, campo `inicioAnteriorAlFin`), antes de buscar la reserva. Por eso, en un `PUT /api/reservas/{id}` con ese cuerpo sale 400 aunque la reserva no exista (antes 404), sea ajena (antes 403), esté en un estado que no se puede modificar (antes 409 `TRANSICION_INVALIDA`) o falten menos de 2 h para su inicio (antes 422 `R15_FUERA_DE_PLAZO`). **En noches (A)** la sigue rechazando `FranjaHorariaInvalidaException`, dentro del servicio, con `errores: []` | `ReservaControllerTest` (entre ellos `crearConInicioIgualOPosteriorAlFinEs400SinLlamarAlServicio` y `modificarConInicioIgualOPosteriorAlFinEs400SinLlamarAlServicio`), `ReservaPedidoTest`, `CierreControllerTest`, `NocheControllerTest`, `InscripcionControllerTest` |
| `NO_AUTENTICADO` | 401 | api-gateway (C) | Sin token, vencido, con firma o emisor ajenos | `GatewayIntegrationTest`; `proceso-a/00-preparacion/04-sin-token.yml`, `proceso-c/00-preparacion/03-sin-token.yml`, `socios-publicos/00-preparacion/01-ping-sin-token.yml` |
| `NO_AUTENTICADO` | 401 | ms-socios | Lo mismo, directo contra el servicio | `PingControllerTest`, `SocioControllerTest` (entre ellos `cambiarCuotaSinTokenResponde401` y `cambiarCategoriaSinTokenResponde401`), y `RespuestasSeguridadTest` en club-commons; `matriz/00-preparacion/03-socios-directo-sin-token.yml` |
| `NO_AUTENTICADO` | 401 | ms-equipamiento | Lo mismo | `PingControllerTest`, `EquipoControllerTest`; `matriz/00-preparacion/04-equipamiento-directo-sin-token.yml`, `matriz/03-sin-token/01-equipamiento-modificar-equipo.yml`, `02-equipamiento-reportar-danio.yml`, `03-equipamiento-danios-de-un-equipo.yml`, `04-equipamiento-horas.yml` |
| `NO_AUTENTICADO` | 401 | ms-observaciones | Lo mismo | `PingControllerTest.sinTokenResponde401ConProblemDetail` y `conUnTokenMalFormadoResponde401ConProblemDetail`; `matriz/00-preparacion/05-observaciones-directo-sin-token.yml`, `matriz/03-sin-token/05-catalogo-modificar-objeto.yml`, `06-catalogo-objeto-por-id.yml` |
| `PROHIBIDO` | 403 | api-gateway (C) | Acceso denegado. **No se activa:** el Gateway solo exige autenticación, y los roles se controlan en los servicios ([documento 01 de C](integrantes/c/01-gateway.md)) | **⚠ Sin test ni pedido** |
| `PROHIBIDO` | 403 | ms-socios | Rol insuficiente; datos de otro socio (0023, punto 1). En los internos: la elegibilidad de otro socio, o con un rol que no la puede pedir (VISITANTE); una inasistencia registrada sin el rol SERVICIO | `SocioControllerTest`, `InasistenciaControllerTest`, `ElegibilidadInternoControllerTest`, `InasistenciaInternoControllerTest`; `socios-publicos/03-socio/06-inasistencias-de-otro.yml`, `07-mi-socio-por-id.yml`; `matriz/01-socio-pleno/11-elegibilidad-de-otro.yml`, `12-inasistencia.yml` |
| `PROHIBIDO` | 403 | ms-equipamiento | Rol insuficiente | `EquipoControllerTest`, `DanioControllerTest`; `matriz/01-socio-pleno/01-v4d-alta-equipo.yml` (V4 d), `06-danios-de-un-equipo.yml`, `15-horas.yml`, `16-danio.yml` |
| `PROHIBIDO` | 403 | ms-observaciones | Rol insuficiente; reserva ajena (D); inscripción ajena (A); cerrar una reserva ajena, o con `asistio: false` sin ser instructor (B) | `ReservaControllerTest`, `InscripcionControllerTest`, `CierreControllerTest`, `NocheControllerTest.conOtroRolCrearEs403` y `conOtroRolCharlaEs403`; `matriz/01-socio-pleno/03-alta-objeto.yml`, `04-modificar-objeto.yml`, `05-alta-sitio.yml`, `17-evento-equipo.yml`; `matriz/02-visitante/02-objeto-por-id.yml`, `03-sitios.yml` |
| `RUTA_NO_ENCONTRADA` | 404 | Los tres servicios (club-commons, B) | La ruta no existe en el servicio. **No está en A.4** (decisión 0002) | `ManejadorGlobalErroresTest` (club-commons) |
| `EQUIPO_NO_ENCONTRADO` | 404 | ms-equipamiento | El equipo no existe | `EquipoControllerTest`, `EquipoServiceTest` |
| `EQUIPO_NO_ENCONTRADO` | 404 | ms-observaciones (B, `EquipamientoClient`) | ms-equipamiento respondió 404 al crear o modificar una reserva (D) o una noche (A), o al cerrar (B), en `registrarHoras` o `reportarDanio` (0015, punto 7). También lo responde el evento de la reasignación si el equipo no existe (0029, punto 1) | `EquipamientoClientImplTest`, `ReservaControllerTest`, `NocheControllerTest`, `CierreSesionServiceTest.el404DeEquipoNoSeTraduceYNoGuarda` (en `registrarHoras`). El del evento, sin test |
| `INSCRIPCION_NO_ENCONTRADA` | 404 | ms-observaciones (A) | La inscripción no existe, o es de otra noche (0026, punto 5) | `InscripcionControllerTest`, `InscripcionServiceCancelarTest`, incluido `unaInscripcionDeOtraNocheEs404` |
| `NOCHE_NO_ENCONTRADA` | 404 | ms-observaciones (A) | La noche no existe | `NocheControllerTest`, `InscripcionControllerTest` |
| `OBJETO_NO_ENCONTRADO` | 404 | ms-observaciones (C, catálogo) | El objeto no existe, en el catálogo o al crear o modificar una reserva | `CatalogoControllerTest.objetoInexistenteDevuelve404`, `ReservaServiceCrearTest.siElObjetoNoExisteEs404SinLlamarAEquipamiento` |
| `RESERVA_NO_ENCONTRADA` | 404 | ms-observaciones (D; B al cerrar) | La reserva no existe | `ReservaControllerTest`, `CierreControllerTest`; las limpiezas de las colecciones, por ejemplo `proceso-a/03-limpieza/03-cancelar-r8.yml` (cancelan la reserva `0` si no hay nada que limpiar) |
| `SITIO_NO_ENCONTRADO` | 404 | ms-observaciones (C, catálogo) | El `sitioId` de una reserva no existe | `ReservaServiceCrearTest.siElSitioNoExisteEs404SinLlamarAEquipamiento`, `ReservaServiceModificarTest`. Solo a nivel de servicio: ningún test de controller ni pedido |
| `SOCIO_NO_ENCONTRADO` | 404 | ms-socios | El socio no existe (públicos e internos) | `SocioControllerTest`, `ElegibilidadInternoControllerTest`, `InasistenciaInternoControllerTest` |
| `SOCIO_NO_ENCONTRADO` | 404 | ms-observaciones (A, `SociosClient`) | ms-socios respondió 404 al registrar la inasistencia, que se registra al cancelar tarde (D) o al cerrar con `asistio: false` (B). Se responde sin traducir. Al **crear** o al **modificar**, el 404 de la elegibilidad se traduce a 422 `R1_SOCIO_NO_HABILITADO` (`ReservaService.verificar`; 0013, punto 5) | `SociosClientImplTest.un404EnLaElegibilidadEsSocioNoEncontradoEnUnSoloIntento` y `un404AlRegistrarLaInasistenciaEsSocioNoEncontradoEnUnSoloIntento`, `ReservaControllerTest.siMsSociosNoConoceAlSocioCancelarEs404`, `CierreControllerTest.elSocioNoEncontradoEs404SinTraducir`; la traducción a R1: `ReservaServiceModificarTest.siMsSociosNoLoConoceQuedaIgual` |
| `SUSPENSION_NO_ENCONTRADA` | 404 | ms-socios | La suspensión no existe, o es de otro socio (0023, punto 6) | `SuspensionControllerTest`, `SuspensionServiceTest` |
| `METODO_NO_PERMITIDO` | 405 | Los tres servicios (club-commons, B) | Método HTTP no permitido en esa ruta. **No está en A.4** (decisión 0002) | `ManejadorGlobalErroresTest` (club-commons) |
| `INSCRIPCION_DUPLICADA` | 409 | ms-observaciones (A) | La persona ya tiene una inscripción no cancelada en esa noche (0026, punto 4) | `InscripcionControllerTest`, `InscripcionConcurrenciaTest` |
| `MODIFICACION_CONCURRENTE` | 409 | ms-equipamiento | Dos pedidos cambian el mismo equipo a la vez, o llegan a la vez dos registros de horas o de daño con la misma `reservaId`; se puede reintentar (0003, punto 7) | `ConcurrenciaAdviceTest`, incluido `laMismaReservaDosVecesALaVezTambienEs409` |
| `MODIFICACION_CONCURRENTE` | 409 | ms-observaciones (D; B al cerrar) | Dos pedidos cambian la misma reserva a la vez (0020, punto 2). También al cerrar, si otro cierre manual o el automático la cambió en el medio; sale después de las llamadas remotas (0020, punto 6) | `ConcurrenciaAdviceTest` (al modificar y al cancelar). Al cerrar, sin test |
| `SOCIO_DUPLICADO` | 409 | ms-socios | El alta de un socio que ya existe (0023, punto 5) | `SocioControllerTest`, `SocioIntegracionTest`; `socios-publicos/01-comision/03-alta-repetida.yml` |
| `SOLAPAMIENTO` | 409 | ms-observaciones (D en reservas, A en noches) | R17: el equipo ya tiene una reserva activa o está en otra noche PROGRAMADA en esa franja (en CHARLA queda libre), al crear o modificar una reserva (`POST` y `PUT /api/reservas/{id}`; al modificar, sin contar a la reserva misma) o al crear una noche. R18, al crear una noche: el instructor ya está en otra noche PROGRAMADA o en CHARLA superpuesta | Reservas: `ReservaControllerTest`, `ReservaServiceModificarTest`; `proceso-a/01-hito-1/04-solapamiento.yml`, `proceso-d/01-recorrido/21-socio-pleno-ocupado/02-reservar.yml`. Noches, solo tests: `NocheControllerTest`, `NocheServiceCrearTest`, `NocheServicePersistenciaTest` |
| `TRANSICION_INVALIDA` | 409 | ms-equipamiento | Cambio de estado no permitido, por ejemplo reparar un equipo que ya está OPERATIVO | `EquipoControllerTest`, `EquipoTest`; las reparaciones de las limpiezas, por ejemplo `proceso-c/05-limpieza/01-reparar-dobson-a.yml` y `proceso-d/03-limpieza/02-reparar-dobson-a.yml` |
| `TRANSICION_INVALIDA` | 409 | ms-observaciones (D en reservas, A en noches e inscripciones, B al cerrar) | La reserva, la noche o la inscripción están en un estado que no permite la operación: la reserva, según el dominio §11; la noche, según la 0024 (punto 7); la inscripción, según la 0026 (punto 5) | `ReservaControllerTest`, `ReservaEstadosTest`, `CierreControllerTest`, `NocheControllerTest`, `InscripcionControllerTest` |
| `TIPO_NO_SOPORTADO` | 415 | Los tres servicios (club-commons, B) | `Content-Type` no soportado. **No está en A.4** (decisión 0002) | `ManejadorGlobalErroresTest` (club-commons) |
| `SOLICITUD_NO_SOPORTADA` | otro 4xx | Los tres servicios (club-commons, B) | Otro error del pedido que pone Spring (406, 413…). **No está en A.4** (decisión 0002) | `ManejadorGlobalErroresTest` (club-commons) |
| `R1_SOCIO_NO_HABILITADO` | 422 | ms-observaciones (D) | Socio inactivo, moroso o suspendido, o que ms-socios no conoce, al crear o modificar una reserva | `ReservaServiceCrearTest`, `ReservaServiceModificarTest`; `proceso-a/01-hito-1/05-r1-socio-moroso/02-r1-cuota-atrasada.yml`, `proceso-c/04-cierre/05-investigador/02-reserva-nueva-r1.yml` |
| `R2_CUPO_AGOTADO` | 422 | ms-observaciones (D) | El socio ya usó su cupo semanal | `ReservaServiceCrearTest`, `ReservaServiceModificarTest`; `proceso-a/01-hito-1/07-r2-socio-inicial/03-r2-cupo-agotado.yml` |
| `R3_SIN_HABILITACION` | 422 | ms-observaciones (D) | El socio no tiene la habilitación que pide el equipo | `ReservaServiceCrearTest`, `ReservaServiceModificarTest`; `proceso-a/01-hito-1/06-r3-sin-habilitacion.yml` |
| `R5_EQUIPO_NO_APTO` | 422 | ms-observaciones (D) | El equipo no es apto para el tipo de objeto | `ReservaServiceCrearTest`, `ReservaServiceModificarTest`. Sin pedido |
| `R5_EQUIPO_NO_OPERATIVO` | 422 | ms-observaciones (D) | El equipo no está OPERATIVO | `ReservaServiceCrearTest`, `ReservaServiceModificarTest`. Sin pedido |
| `R8_ALTURA_MINIMA` | 422 | ms-observaciones (C, factibilidad) | El objeto queda por debajo de la elevación mínima en el turno, al crear o modificar una reserva (`POST` y `PUT /api/reservas/{id}`) | `ReservaServiceCrearTest`, `ReevaluadorReservaTest` (`ReglasFactibilidadTest.r8RechazaElLimiteYAceptaUnaElevacionMayor` prueba el rechazo, sin el código); `proceso-a/01-hito-1/03-r8-altura-minima.yml`, `proceso-c/06-manual-servicios-caidos/02-circuito/02-con-socios-andando-422.yml` |
| `R9_SOL_ALTO` | 422 | ms-observaciones (C, factibilidad) | El Sol está demasiado alto para la categoría del objeto, al crear o modificar una reserva (`POST` y `PUT /api/reservas/{id}`) | `ReglasFactibilidadTest.r9UsaElLimiteDeCadaCategoriaYRechazaLaIgualdad` prueba el rechazo. **⚠ Código sin verificar** |
| `R10_LUNA_DESFAVORABLE` | 422 | ms-observaciones (C, factibilidad) | Luna sobre el horizonte e iluminada más del 50 %, al crear o modificar una reserva (`POST` y `PUT /api/reservas/{id}`) | `ReglasFactibilidadTest.r10RechazaSoloLunaSobreElHorizonteConMasDelCincuentaPorCiento` prueba el rechazo. **⚠ Código sin verificar** |
| `R11_CLIMA_DESFAVORABLE` | 422 | ms-observaciones (C, factibilidad) | Nubosidad o viento fuera de los límites, al crear o modificar una reserva (`POST` y `PUT /api/reservas/{id}`). También queda como `ultimaEvaluacion.codigo` de una reserva advertida o cancelada por clima (proceso B) | `ReglasFactibilidadTest.r11UsaPeorValorYRespetaLosLimites`, `ReservaServiceCrearTest`; como evaluación: `proceso-b/01-hito-3a/02-clima-desfavorable-mas-de-24h/02-advertida.yml` |
| `R13_ANTICIPACION` | 422 | ms-observaciones (D) | El turno no empieza entre 2 h y 30 días después, al crear o modificar una reserva (`POST` y `PUT /api/reservas/{id}`; en el `PUT`, el turno nuevo) | `ValidadorTurnoTest`, `ReservaControllerTest`, `ReservaServiceCrearTest`, `ReservaServiceModificarTest.conUnInicioNuevoAMenosDeDosHorasEsR13` |
| `R13_DURACION` | 422 | ms-observaciones (D) | El turno no dura entre 30 min y 6 h, en múltiplos de 30 min, al crear o modificar una reserva (`POST` y `PUT /api/reservas/{id}`) | `ValidadorTurnoTest`, `ReservaServiceCrearTest`, `ReservaServiceModificarTest.conUnaDuracionNuevaInvalidaEsR13` |
| `R15_FUERA_DE_PLAZO` | 422 | ms-observaciones (D al modificar o cancelar, B al cerrar) | Modificar a menos de 2 h, cancelar una reserva empezada, o cerrar fuera de la ventana | `ValidadorTurnoTest`, `ReservaControllerTest`, `CierreControllerTest` |
| `R18_NOCHE_INICIADA` | 422 | ms-observaciones (A) | Inscribirse o cancelar desde la hora exacta del inicio, o con la noche FINALIZADA (0026, punto 6); pasarla a CHARLA a mano desde el inicio (0024, puntos 6 y 7) | `InscripcionControllerTest`, `InscripcionServiceInscribirTest.desdeElInicioEs422`, `InscripcionServiceCancelarTest.desdeElInicioEs422YNoPromueve`, `NocheControllerTest`, `NocheServiceCharlaTest` |
| `R18_NOCHE_INVALIDA` | 422 | ms-observaciones (A) | Menos de 48 h de anticipación, sin equipos, equipo repetido o no operativo, instructor con dos equipos (0024, puntos 3 y 4) | `NocheControllerTest`, `NocheServiceCrearTest`; `proceso-d/01-recorrido/03-v8-47h59-rechazada.yml` (V8) |
| `ERROR_INTERNO` | 500 | Los tres servicios (club-commons, B) | Excepción inesperada. En ms-observaciones, también un 4xx de otro servicio que no es 404: es un error nuestro (0006). **No está en A.4** (decisión 0002) | `ManejadorGlobalErroresTest` (club-commons); `ConcurrenciaAdviceTest` (ms-equipamiento); `EventoEquipoControllerTest` (ms-observaciones) |
| `SERVICIO_NO_DISPONIBLE` | 503 | ms-observaciones (A, `SociosClient`; B, `EquipamientoClient`) | ms-socios o ms-equipamiento no responden después de los reintentos, o el circuito está abierto. En `SociosClient`, también una elegibilidad incompleta o sin cuerpo (MR !51) y la falta del token de servicio. En `EquipamientoClient`, también un 5xx, la falta del token de servicio, una respuesta incompleta (0022) o el 409 `MODIFICACION_CONCURRENTE` de ms-equipamiento después de los 4 intentos (0006, punto 5). También lo responde el evento de la reasignación | `SociosClientImplTest`, `EquipamientoClientImplTest`, `ReservaControllerTest`, `CierreControllerTest`, `EventoEquipoControllerTest.unaExcepcionDeServicioNoDisponibleEs503`, `NocheControllerTest.equipamientoCaidoEs503` (al crear una noche); `proceso-a/02-manual/01-socios-detenido-503.yml`, `proceso-c/06-manual-servicios-caidos/02-circuito/03-con-el-circuito-abierto-503.yml` |

## Respuestas del Gateway sin `codigo` conocido

- **El Gateway responde 404 a `/internal/**`** con un token válido, porque no hay ruta (documento 01 de C). **`codigo` no verificado:** `GatewayIntegrationTest.rutaInternaNoSeEnrutaConTokenValido` solo mira el 404, y falta comprobar el cuerpo.
- **El Gateway responde 500 cuando un servicio de destino todavía no atiende** (por ejemplo, durante un reinicio). **Observado, sin `codigo`:** en una corrida de la colección del proceso B, el 10/11/2026, el cuerpo fue el de error por defecto (`timestamp`, `path`, `status`, `error`, `requestId`), sin el ProblemDetail de A.4 ([documento 10 de D](integrantes/d/10-proceso-b-e2e.md), secciones 13 y 17). Tendría que ser 503 `SERVICIO_NO_DISPONIBLE`. Está anotado para C en la sección 17 de ese documento.

## Lo que parece un código y no lo es

- **`EN_MANTENIMIENTO`** es un valor del enum `EstadoEquipo` de ms-equipamiento, que aparece en el JSON de las horas de uso (`{"equipoId": 3, "horasUso": 40.0, "estado": "EN_MANTENIMIENTO"}`, Anexo A.3). No es un `codigo` de error.
- **Advertencias y motivos de la reserva** (`CIELO_SIN_VERIFICAR`, `CLIMA_SIN_VERIFICAR`, `ESTADO_NO_CONFIRMADO`, `RIESGO_ROCIO`, `EQUIPO_NO_DISPONIBLE`…) y **estados** (`REACOMODO_PENDIENTE`, `FUERA_DE_SERVICIO`…) van en el JSON de la reserva o del equipo, no en un ProblemDetail.
- **`START_TIME`, `STOP_TIME`, `STEP_SIZE`, `SITE_COORD`, `EPHEM_TYPE`…** son parámetros de la API de Horizons.

## Comparación con el plan y el dominio

- **Todos los códigos del Anexo A.4 están en el código,** y todos tienen al menos un test, salvo `PROHIBIDO` en el Gateway. En R9 y R10 se prueba el rechazo, pero no el `codigo`.
- **Están en el código y no en A.4:** `RUTA_NO_ENCONTRADA`, `METODO_NO_PERMITIDO`, `TIPO_NO_SOPORTADO`, `SOLICITUD_NO_SOPORTADA` y `ERROR_INTERNO`. Los define la decisión 0002 (club-commons). `EN_MANTENIMIENTO`, que también se había pedido marcar, no es un código (sección anterior).
- **El dominio v4 nombra un solo `codigo` de error:** `TRANSICION_INVALIDA`. Los demás códigos salen del plan y de las decisiones.

## Para confirmar

Cada dueña revisa sus filas y avisa si algo está mal o falta.

- **A:** los códigos de ms-socios (`SOCIO_NO_ENCONTRADO`, `SUSPENSION_NO_ENCONTRADA`, `SOCIO_DUPLICADO`, y su 400, 401 y 403). Las noches y las inscripciones de ms-observaciones (`NOCHE_NO_ENCONTRADA`, `INSCRIPCION_NO_ENCONTRADA`, `INSCRIPCION_DUPLICADA`, `R18_NOCHE_INICIADA`, `R18_NOCHE_INVALIDA`, y el `SOLAPAMIENTO`, el `TRANSICION_INVALIDA` y el 403 de noches). El 404 y el 503 de `SociosClient`.
- **B:** los códigos genéricos de club-commons (decisión 0002), los de ms-equipamiento, los del cierre (`R15_FUERA_DE_PLAZO`, `VALIDACION` de `horasUso`, `PROHIBIDO`, `RESERVA_NO_ENCONTRADA`, `SOCIO_NO_ENCONTRADO`, `TRANSICION_INVALIDA`, `SERVICIO_NO_DISPONIBLE`), el evento de la reasignación (`/internal/eventos/equipos-no-operativos`), y el 404 y el 503 de `EquipamientoClient`.
- **C:** el 401 y el 403 del Gateway. El 403 no tiene test; el 404 del Gateway tiene el `codigo` sin verificar, y el 500 sale sin `codigo`. El catálogo (`OBJETO_NO_ENCONTRADO`, `SITIO_NO_ENCONTRADO`). R8 a R11: ningún test verifica el `codigo` de R9 ni de R10.
- **D:** las reservas (`RESERVA_NO_ENCONTRADA`, R1, R2, R3, R5, R13 y R15 al modificar o cancelar, `SOLAPAMIENTO`, `TRANSICION_INVALIDA`, `MODIFICACION_CONCURRENTE`, el 403 de una reserva ajena y el `SOCIO_NO_ENCONTRADO` al cancelar tarde). `R5_EQUIPO_NO_APTO` y `R5_EQUIPO_NO_OPERATIVO` no tienen pedido de colección.
