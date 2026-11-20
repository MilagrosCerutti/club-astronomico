# Proceso D · Noches públicas

Escribe: Milagros Cerutti (B) · Revisa: Trinidad Sivoff (A) (plan 7.4) · Código de `develop` al 18/11/2026 (`eeafca7`, con el MR !94 de A, que valida la franja en el cuerpo, y el !99, que hace que el Gateway responda 503 cuando el servicio de destino está caído; editado por A con permiso de B) · Cómo se escribió: [`docs/integrantes/b/13-proceso-d.md`](../integrantes/b/13-proceso-d.md)

Recorrido de punta a punta del proceso D del dominio (§6, pasos 1 a 6), con el paso 7 del proceso B (la reevaluación sobre las noches) y el paso 6 del proceso C (R20 cuando un equipo se rompe). Cada paso nombra la clase y el método que lo hacen, para seguirlo con el código abierto.

**De dónde sale cada afirmación.** Al lado de cada una va su fuente:
- **una corrida registrada:** la colección `docs/pruebas/proceso-d/` (el número de pedido, como "1.14"), corrida por A el 10/11/2026 ([documento 13 de A](../integrantes/a/13-noches-e2e.md), sección 13) y por D desde un clon limpio el 15/11/2026 ([documento 14 de D](../integrantes/d/14-verificacion-hito-3.md), bloque 7); o mis recorridos 4, 8 y 9 del proceso C ([documento 09 de B](../integrantes/b/09-servicios-caidos.md), sección 13.3);
- **un test, por su nombre** (todos en `ms-observaciones/src/test/java/…/noche/`, salvo `NochePedidoTest`, en `noche/dto/`; `ReasignacionServiceImplTest` y `EventoEquipoNocheTest`, en `reasignacion/`; `EvaluadorFactibilidadImplTest`, en `factibilidad/`; `ReevaluacionServiceTest`, en `reevaluacion/`; `TokenInterceptorTest`, en `config/`; y `GatewayIntegrationTest`, en `api-gateway/src/test/java/…/gateway/`);
- **"leído del código"**, cuando ni una corrida ni un test lo muestran.

## Índice

1. [Piezas](#piezas)
2. [Flujo 1 · Crear y consultar noches](#flujo-1--crear-y-consultar-noches): roles, los controles de R18 en orden, las consultas y el pase manual a CHARLA.
3. [Flujo 2 · Inscripciones y lista de espera](#flujo-2--inscripciones-y-lista-de-espera): inscribirse, cancelar, la promoción, la reinscripción, la concurrencia y los avisos.
4. [Flujo 3 · R19 desde la reevaluación](#flujo-3--r19-desde-la-reevaluación): la revisión previa de los equipos, el clima a 24 h o menos y Open-Meteo caído.
5. [Flujo 4 · R20 desde el evento](#flujo-4--r20-desde-el-evento): del daño a `quitarEquipo`, con la decisión 0029.
6. [Flujo 5 · Fin de la noche](#flujo-5--fin-de-la-noche)
7. [Qué token viaja en cada llamada](#qué-token-viaja-en-cada-llamada)
8. [Errores de los endpoints de noches](#errores-de-los-endpoints-de-noches)
9. [Qué pasa si cae cada servicio](#qué-pasa-si-cae-cada-servicio)
10. [Fuentes](#fuentes)

## Piezas

Rutas: `ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/…`.

| Pieza | Servicio y paquete | Dueña | Para qué sirve en el proceso D | Flujo |
|---|---|---|---|---|
| [`NocheController`](../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/noche/NocheController.java) | ms-observaciones, `noche/` | A | `GET /api/noches`, `GET /api/noches/{id}`, `POST /api/noches` y `POST /api/noches/{id}/charla`. Controla el rol y valida el cuerpo (0030) | 1 |
| [`NocheService`](../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/noche/NocheService.java) | ms-observaciones, `noche/` | A | Crear (R17 y R18), listar, consultar y pasar a CHARLA a mano. Va aparte de `NochePublicaService` para no cambiar un contrato que usan D y B (0024, punto 1) | 1 |
| [`InscripcionController`](../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/noche/InscripcionController.java) | ms-observaciones, `noche/` | A | Las cuatro rutas de inscripciones. La persona es siempre el `sub` del token | 2 |
| [`InscripcionService`](../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/noche/InscripcionService.java) | ms-observaciones, `noche/` | A | Inscribirse, cancelar, promover y las dos consultas. No inyecta ningún cliente remoto (0026, punto 1) | 2 |
| [`NochePublicaServiceImpl`](../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/noche/NochePublicaServiceImpl.java) | ms-observaciones, `noche/` | A | El contrato `NochePublicaService` (Anexo A.6): `quitarEquipo` (R20), `evaluarNochesProximas` (revisión de equipos y R19) y `finalizarNochesTerminadas` | 3, 4, 5 |
| [`NocheConsultasImpl`](../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/noche/NocheConsultasImpl.java) | ms-observaciones, `noche/` | A | `equipoComprometido` (cuenta las noches PROGRAMADA) e `instructorComprometido` (PROGRAMADA y CHARLA). Solo usa el repositorio, para que reservas y noches se consulten sin un ciclo de beans (0019) | 1 |
| [`NochePublica`](../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/noche/NochePublica.java) e [`Inscripcion`](../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/noche/Inscripcion.java) | ms-observaciones, `noche/` | A | Las entidades, con sus transiciones como métodos (enums y validaciones, sin el patrón State: dominio §6, proceso D) | 1 a 5 |
| `NochePublicaRepository` e `InscripcionRepository` | ms-observaciones, `noche/` | A | `buscarBloqueada` (bloqueo pesimista de la noche), `ultimoOrden`, la primera en espera, los conteos | 1 a 5 |
| `NochesProperties` y `SitioNochesProperties` | ms-observaciones, `noche/` | A | `noches.yml` (48 h, 8 visitantes por equipo, 2 en el `demo`, 24 h) y el sitio por defecto desde el que se evalúa el clima | 1, 3 |
| [`EquipamientoClientImpl`](../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/cliente/equipamiento/EquipamientoClientImpl.java) y `EquipamientoHttp` | ms-observaciones, `cliente/equipamiento/` | B | `obtenerEquipo`: `GET /internal/equipos/{id}`, con reintentos y circuit breaker | 1, 3, 4 |
| `TokenInterceptor` y `ClientesHttpConfig` | ms-observaciones, `config/` | B | Eligen el token de cada llamada a ms-equipamiento; timeouts de 3 s | 1, 3, 4 |
| [`ReasignacionServiceImpl`](../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/reasignacion/ReasignacionServiceImpl.java) y `EventoEquipoController` | ms-observaciones, `reasignacion/` | B | Reciben el evento de ms-equipamiento y, si el equipo sigue roto, llaman a `quitarEquipo` (decisión 0029) | 4 |
| [`ReevaluacionService`](../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/reevaluacion/ReevaluacionService.java) y `ReevaluacionTarea` | ms-observaciones, `reevaluacion/` | D | La pasada horaria (cada minuto en el `demo`): sus pasos 5 y 6 son las noches | 3, 5 |
| `AvisoService` | ms-observaciones, `aviso/` | D | `avisarVisitante`: guarda el aviso en la inscripción y escribe la línea en el log | 1 a 4 |
| `ReservaConsultas` | ms-observaciones, `reserva/` | D | `equipoTieneReservaActiva`, para R17 al crear una noche | 1 |
| [`EvaluadorFactibilidadImpl`](../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/factibilidad/EvaluadorFactibilidadImpl.java) y `OpenMeteoClient` | ms-observaciones, `factibilidad/` y `externo/openmeteo/` | C | `evaluarClima` (R11) con el pronóstico de Open-Meteo, su caché de 1 h y sus reintentos | 3 |
| ms-equipamiento: `DanioService`, `EventoService` y `ReintentoEventosTarea` | ms-equipamiento | B | El daño deja el equipo FUERA_DE_SERVICIO y guarda el evento; la tarea lo entrega cada minuto | 4 |
| Gateway (`api-gateway`) | — | C | Valida el JWT y enruta `/api/noches/**` a ms-observaciones (ruta `noches`). No tiene ruta para `/internal/**` | 1, 2 |

**El proceso D no llama a ms-socios.** Inscribirse no consulta la cuota ni la categoría: cualquiera con el rol VISITANTE se anota, y VISITANTE es el rol por defecto del realm (dominio §9). La colección lo muestra con `socio.moroso`, que se inscribe en 1.12. ms-socios aparece solo en el flujo 4, por las reservas del equipo roto, y eso es del proceso C.

## Flujo 1 · Crear y consultar noches

Dominio: proceso D, pasos 1 y 4 (el pase manual); R17 y R18. Plan: Anexo A.5 y C.7. Decisiones 0024 y 0030.

### 1.1 Gateway y seguridad

1. **Gateway.** La ruta `noches` (`Path=/api/noches/**`) manda el pedido a ms-observaciones. Antes valida el JWT (firma, emisor y vencimiento). La ruta no tiene filtros: el encabezado `Authorization` llega tal cual, así que **viaja el token de la persona**.
2. **ms-observaciones vuelve a validar el JWT** (`SeguridadConfig`, de D). Sin token, 401 `NO_AUTENTICADO`.
3. **El rol lo controla cada método** con `@PreAuthorize`. Lo comparé en tres lugares: el código, el Anexo A.5 y la matriz de A ([documento 14 de A](../integrantes/a/14-matriz-autorizacion.md), tabla de filas 10 a 14). Coinciden:

| Endpoint | Rol en el código | Fila de la matriz | Prueba del permitido y del 403 |
|---|---|---|---|
| `GET /api/noches`, `GET /api/noches/{id}` | `isAuthenticated()`: cualquier rol, también SERVICIO | 11 | `NocheControllerTest.cualquierRolPuedeListar` y `cualquierRolPuedeConsultar`. No hay 403: ningún rol tiene "No" |
| `POST /api/noches` | `hasRole('INSTRUCTOR')` | 10 | `crearResponde201ConLocationYElJsonDelAnexoA5`; `conOtroRolCrearEs403` (SOCIO, COMISION, VISITANTE) |
| `POST /api/noches/{id}/charla` | `hasRole('INSTRUCTOR')` | 13 | `charlaResponde200ConElDTO`; `conOtroRolCharlaEs403` |
| `POST /api/noches/{id}/inscripciones` y `…/{iid}/cancelacion`, `GET /api/noches/inscripciones/mias` | `hasRole('VISITANTE')`; la propiedad, en el servicio | 12 | `InscripcionControllerTest.inscribirResponde201SinLocationYConElJsonDelAnexoA5`, `unSocioConElRolVisitanteSeInscribe`; `sinElRolVisitanteInscribirEs403` (SOCIO, INSTRUCTOR, COMISION y SERVICIO, cada uno solo) |
| `GET /api/noches/{id}/inscripciones` | `hasAnyRole('INSTRUCTOR', 'COMISION')` | 14 | `losInscriptosDeUnaNocheResponden200`; `conOtroRolLosInscriptosSon403` |

- **El 403 de la fila 12 no se ve con un usuario del realm:** todas las personas tienen VISITANTE. Lo prueban los tests con un token armado a mano (documento 14 de A, sección 4.1).
- **Un cuerpo inválido da 400 antes que el 403 del rol,** porque Spring valida `@Valid` al armar los argumentos y `@PreAuthorize` actúa recién al invocar el método (`elCuerpoInvalidoSeControlaAntesQueElRol`). A lo dejó como limitación conocida ([documento 10 de A](../integrantes/a/10-noches-crear.md), sección 17).

### 1.2 `POST /api/noches`: los controles de R18 en orden

**Quién lo dispara:** un instructor. Manda la franja y, por cada equipo, el instructor a cargo, con su `sub` y su nombre tal como los escribe. No se validan contra Keycloak (dominio §4):

```json
{ "inicio": "2026-10-20T08:30:00Z", "fin": "2026-10-20T09:30:00Z",
  "equipos": [ { "equipoId": 1, "instructorSub": "66666666-6666-6666-6666-666666666666", "instructorNombre": "Instructor Uno" },
               { "equipoId": 2, "instructorSub": "88888888-8888-8888-8888-888888888888", "instructorNombre": "Instructor Dos" } ] }
```

**`NocheController.crear`:** valida el cuerpo (`@Valid NochePedido`): `inicio`, `fin` y `equipos` obligatorios; en cada equipo, `equipoId` obligatorio, e `instructorSub` e `instructorNombre` con texto y hasta 255 caracteres. Si falla, 400 `VALIDACION` con el campo (`siFaltaUnCampoEs400ConElCampo`, `unInstructorEnBlancoEs400ConElCampo`). También controla la franja: con el inicio igual o posterior al fin, 400 `VALIDACION` con el campo `inicioAnteriorAlFin` (`NochePedido.isInicioAnteriorAlFin`, que le pregunta a `FranjaHoraria`; decisión 0030, que modifica la 0024, punto 5). Como el cuerpo se valida antes de `@PreAuthorize`, quien no es INSTRUCTOR recibe ese 400 y no el 403, y si además falta otro campo salen los dos (`unaFranjaInvertidaEs400ConElCampoSinLlamarAlServicio`, `conOtroRolUnaFranjaInvertidaEs400AntesQueEl403`, `unaFranjaInvertidaSinEquiposInformaLosDosCampos`; `NochePedidoTest`). Una lista **vacía** no es 400: el pedido está bien formado y lo que no se cumple es R18 (`unaListaVaciaNoEs400`; 0024, punto 3).

**`NocheService.crear`:** el primer control que falla define la respuesta (0024, punto 2). Los que se deciden con los datos del pedido van antes de llamar a ms-equipamiento, y **todo va antes de guardar**, porque `NocheConsultas` no puede excluir una noche y se encontraría a sí misma:

| # | Control | Dónde | Si falla | Prueba |
|---|---|---|---|---|
| 1 | La franja es válida: `inicio < fin`. **Segunda defensa:** desde la decisión 0030, el cuerpo ya la controló, así que con un pedido de la API no falla acá | `new FranjaHoraria(…)` (commons) | 400 `VALIDACION`, con `errores: []` (`FranjaHorariaInvalidaException`) | `NocheServiceCrearTest.conFinIgualOAnteriorAlInicioEs400SinLlamarANadie`; `NocheControllerTest.unFinAnteriorAlInicioEs400`, con el servicio simulado |
| 2 | `inicio >= ahora + 48 h`, con el `Clock` | `controlarAnticipacion` | 422 `R18_NOCHE_INVALIDA` | `conExactamente48HorasSeCrea`, `conUnSegundoMenosDe48HorasSeRechaza`. De punta a punta: 1.3, a 47 h 59 min (V8) |
| 3 | Al menos un equipo, ninguno repetido, un instructor por equipo | `controlarLista` | 422 `R18_NOCHE_INVALIDA` | `sinEquiposEs422SinLlamarANadie`, `equipoRepetidoEs422`, `unInstructorConDosEquiposEs422` |
| 4 | Cada equipo existe y está OPERATIVO: `obtenerEquipo` | `controlarOperativo` | 404 `EQUIPO_NO_ENCONTRADO`, 422 `R18_NOCHE_INVALIDA` o 503 `SERVICIO_NO_DISPONIBLE` | `equipoInexistenteEs404YNoGuarda`, `equipoNoOperativoEs422`, `equipamientoCaidoEs503YNoGuarda`; `NocheFlujoTest.conEquipamientoCaidoNoSeCreaLaNoche` |
| 5 | R17: cada equipo sin reserva activa ni otra noche PROGRAMADA en la franja | `controlarEquipoLibre`, con `ReservaConsultas` y `NocheConsultas` | 409 `SOLAPAMIENTO` | `equipoConReservaEs409`, `equipoEnOtraNocheEs409`. De punta a punta: un 409 que salió por accidente en la verificación de D (paso 37b), que D dio por correcto: "El equipo 3 está en otra noche pública en esa franja" (documento 14 de D) |
| 6 | R18: ningún instructor en otra noche superpuesta, **también en CHARLA** | `controlarInstructorLibre` | 409 `SOLAPAMIENTO` | `instructorSuperpuestoEs409`; `NocheConsultasImplTest.unaNocheEnCharlaComprometeAlInstructor` |

- **Los controles van por regla, no por equipo:** primero se mira que todos estén operativos, después que todos estén libres y después los instructores. Un equipo ocupado se informa antes que un instructor ocupado (`elEquipoOcupadoSeInformaAntesQueElInstructor`).
- **Por qué una noche en CHARLA ocupa al instructor y no al equipo:** en CHARLA los equipos quedan libres para reservas (R19), pero la charla sigue a cargo de sus instructores (R18). Es `NocheConsultasImpl.COMPROMETEN_EQUIPO` (PROGRAMADA) frente a `COMPROMETEN_INSTRUCTOR` (PROGRAMADA y CHARLA); lo prueba `EquipoLibreEnCharlaTest`.
- **Sin transacción mientras se consulta a ms-equipamiento** (0020, punto 3): la base no cambia hasta el único `save` (`NocheFlujoTest.crearNoTieneTransaccionAbiertaDuranteLaLlamadaRemota`).

**Guardar y responder.** `new NochePublica(franja, equipos, visitantesPorEquipo)` nace PROGRAMADA con **cupo = equipos × visitantes por equipo**: 8 por equipo, y 2 en el perfil `demo` para probar la lista con pocos usuarios. Responde **201** con `Location: /api/noches/{id}` y el `NocheDTO`, con `confirmadas` y `enEspera` en 0 (`creaLaNocheProgramadaConSuCupoYDevuelveElDTO`). De punta a punta: 1.1 y 1.2, dos equipos y cupo 4.

**El tipo de equipo no se controla:** R18 pide equipos operativos y libres, sin excluir tipos (0024, punto 11).

### 1.3 `GET /api/noches` y `GET /api/noches/{id}`

- **`NocheService.listar`:** todas las noches, en cualquier estado, por id, sin filtros ni páginas (0024, punto 9). `confirmadas` y `enEspera` salen de **una sola** consulta agrupada por noche y estado (`InscripcionRepository.contarPorNocheYEstado`); las CANCELADA no cuentan. Los equipos los trae un `@EntityGraph` en la misma consulta.
- **`NocheService.consultar`:** una noche, con dos conteos. Si no existe, 404 `NOCHE_NO_ENCONTRADA`.
- Las dos son `@Transactional(readOnly = true)` y no toman el bloqueo.
- **Pruebas:** `NocheServiceConteosTest`, `NocheServiceConsultasTest`; `NocheControllerTest.listarResponde200ConElJsonDelAnexoA5`. De punta a punta: 1.9 ("4 confirmadas y 1 en espera") y `00-preparacion/03` (las franjas libres).

### 1.4 `POST /api/noches/{id}/charla`: el pase manual

Dominio: proceso D, paso 4, y R18 ("antes de que empiece"). Decisiones 0024 (puntos 6 y 7) y 0026 (puntos 1 y 9).

`NocheService.pasarACharla`, en una transacción:
1. **Toma el bloqueo de la noche** (`buscarBloqueada`). Si no existe, 404.
2. **Primero el estado, después la hora** (0024, punto 7). Si está PROGRAMADA y `ahora >= inicio`: 422 `R18_NOCHE_INICIADA`. Si no está PROGRAMADA, `NochePublica.pasarACharla` responde 409 `TRANSICION_INVALIDA`, también en una noche que ya empezó: una FINALIZADA ya empezó, y con la hora primero nunca daría 409.
3. **Pasa a CHARLA y avisa** a las inscripciones CONFIRMADA y EN_ESPERA: "La noche pasó a charla en el salón". Amplía el dominio, que pide ese aviso solo para R19 (0026, punto 9).
4. Responde 200 con el `NocheDTO`. No marca `climaEvaluado`: nadie evaluó el clima.

**Pruebas:** `NocheServiceCharlaTest` (`unMinutoAntesDelInicioPasaACharla`, `justoAlInicioEs422`, `unaNocheEnCharlaAntesDelInicioEs409`, `avisaAConfirmadasYEnEsperaPeroNoACanceladas`), `NocheServiceCharlaAvisoTest`, `NocheFlujoTest.pasarACharlaQuedaGuardadoEnLaBase`. **Sin corrida de punta a punta:** la colección no tiene este pedido (documento 13 de A, sección 13, "Lo que no se probó"). Mi recorrido 9 del proceso C lo usa como limpieza, con 200 y CHARLA (documento 09, sección 13.3).

### Diagrama: crear una noche

```mermaid
sequenceDiagram
    participant I as Instructor (Bruno)
    participant G as Gateway
    box ms-observaciones
    participant C as NocheController
    participant S as NocheService
    participant RC as ReservaConsultas (D)
    participant NC as NocheConsultas
    participant DB as PostgreSQL
    end
    participant E as ms-equipamiento
    I->>G: POST /api/noches con su JWT
    G->>C: valida el JWT y enruta (ruta noches)
    C->>C: @Valid NochePedido y hasRole INSTRUCTOR
    C->>S: crear(pedido)
    S->>S: franja valida, 48 h o mas, lista sin repetidos
    loop cada equipo
        S->>E: GET /internal/equipos/{id} (JWT del instructor)
        E-->>S: EquipoDTO OPERATIVO
    end
    loop cada equipo
        S->>RC: equipoTieneReservaActiva
        S->>NC: equipoComprometido (noches PROGRAMADA)
    end
    loop cada instructor
        S->>NC: instructorComprometido (PROGRAMADA y CHARLA)
    end
    S->>DB: save, PROGRAMADA, cupo = equipos x visitantes
    S-->>C: NocheDTO con 0 confirmadas y 0 en espera
    C-->>I: 201 con Location
```

## Flujo 2 · Inscripciones y lista de espera

Dominio: proceso D, pasos 2 y 3; R18. Plan: Anexo A.5 y C.7. Decisión 0026 (su punto 8 fija guardar antes de avisar, el mismo ajuste que la 0013, punto 9, hizo en las reservas), más las que usa la tarea A.2 de A: 0014 (puntos 1 y 6, el orden de la cancelación y que quien cancela no recibe aviso) y 0020 (por qué acá sí sirve un bloqueo pesimista).

### 2.1 Inscribirse

`POST /api/noches/{id}/inscripciones`, **sin cuerpo:** la persona es el `sub` del token (`jwt.getSubject()`). Si alguien manda un cuerpo con otra persona, se ignora (`InscripcionControllerTest.unCuerpoConOtraPersonaSeIgnora`).

`InscripcionService.inscribir`, en una transacción:

| # | Paso | Si falla |
|---|---|---|
| 1 | **Toma el bloqueo de la noche** (`buscarBloqueada`). Todo lo que se lee después ya incluye lo que guardó el pedido anterior | 404 `NOCHE_NO_ENCONTRADA` |
| 2 | La noche no empezó (`ahora < inicio`) y no está FINALIZADA (`controlarQueNoEmpezo`). En CHARLA se puede, con el mismo cupo (R18) | 422 `R18_NOCHE_INICIADA` |
| 3 | La persona no tiene otra inscripción no cancelada en esa noche | 409 `INSCRIPCION_DUPLICADA` |
| 4 | `orden = max(orden) + 1`, **contando las CANCELADA** (`ultimoOrden`) | — |
| 5 | Si las CONFIRMADA son menos que el cupo, CONFIRMADA; si no, EN_ESPERA | — |
| 6 | Guarda y **después** avisa, para que el log lleve el id (0026, punto 8): "Tu inscripción quedó confirmada" o "No hay lugar: quedaste en la lista de espera con el número N" | — |

- **Responde 201 sin `Location`:** el Anexo A.5 no tiene un `GET` de una inscripción, así que esa URL daría error (0026, punto 10).
- **La hora va antes que la duplicada** porque es una condición de la noche, igual para cualquier persona (0026, punto 4).
- **Por qué el `orden` cuenta las canceladas:** si no, quien tiene el número más alto, cancela y se vuelve a inscribir recibiría el mismo número. Una restricción única `(noche_id, orden)` queda como última defensa (0026, punto 3).
- **Pruebas:** `InscripcionServiceInscribirTest` (`conLugarQuedaConfirmadaConOrdenUno`, `conElCupoLlenoQuedaEnEsperaConSuOrden`, `lasCanceladasNoOcupanLugar`, `enCharlaSinLugarQuedaEnEspera`, `unaSegundaInscripcionDeLaMismaPersonaEs409`, `desdeElInicioEs422`, `unaNocheFinalizadaEs422`).
- **De punta a punta, en la noche V8 (cupo 4):** 1.4 a 1.7, órdenes 1 a 4 CONFIRMADA; 1.8, `comision` con la orden 5, EN_ESPERA; 1.12, `socio.moroso` con la orden 6, EN_ESPERA; y en el paso manual (`02-manual`), una cuenta del autorregistro con la orden 7, EN_ESPERA (documento 14 de D, paso 41). Un socio también se inscribe: `socio.pleno` en 1.5.

### 2.2 Cancelar y promover al primero en espera

`POST /api/noches/{id}/inscripciones/{iid}/cancelacion`. `InscripcionService.cancelar`, en una transacción, con el orden de la 0026, punto 5 (el mismo criterio que las reservas, 0014, punto 1):

| # | Control | Si falla |
|---|---|---|
| 1 | Toma el bloqueo; la noche existe | 404 `NOCHE_NO_ENCONTRADA` |
| 2 | La inscripción existe **en esa noche** (`findByIdAndNocheId`) | 404 `INSCRIPCION_NO_ENCONTRADA`, también si el `iid` es de otra noche |
| 3 | Es de quien cancela | 403 `PROHIBIDO` |
| 4 | No está cancelada (`Inscripcion.verificarCancelable`) | 409 `TRANSICION_INVALIDA` |
| 5 | La noche no empezó | 422 `R18_NOCHE_INICIADA` |

- **El estado va antes que la hora,** porque "ya está cancelada" es cierto a cualquier hora (`unaYaCanceladaDeUnaNocheEmpezadaEs409YNo422`). Lo ajeno va antes que todo lo demás: una ajena da 403 aunque esté cancelada o la noche haya empezado (`unaAjenaYaCanceladaEs403YNo409`, `unaAjenaDeUnaNocheEmpezadaEs403YNo422`).
- **La promoción:** se calcula si libera un lugar **antes** de cancelar (después el estado ya cambió). Si era CONFIRMADA, la EN_ESPERA de **menor `orden`** pasa a CONFIRMADA (`Inscripcion.promover`, sin cambiar su número) y recibe "Se liberó un lugar: tu inscripción quedó confirmada". Cancelar una EN_ESPERA no promueve a nadie.
- **La promoción no compara con el cupo.** Se apoya en una regla: si hay alguien EN_ESPERA, las CONFIRMADA son exactamente el cupo (0026, punto 8). R20 la mantiene (flujo 4).
- **Quien cancela no recibe aviso** (0014, punto 6). Su inscripción conserva el `ultimoAviso` anterior (`quienCancelaConservaSuUltimoAviso`).
- **Responde 200 con el `InscripcionDTO`** de la cancelada, como la cancelación de una reserva.
- **Pruebas:** `InscripcionServiceCancelarTest` (`alCancelarUnaConfirmadaSePromueveLaPrimeraEnEspera`, `laPrimeraEnEsperaEsLaDeMenorOrdenYNoLaDeMenorId`, `cancelarUnaEnEsperaNoPromueveANadie`, `cancelarUnaAjenaEs403YNoCambiaNada`, `desdeElInicioEs422YNoPromueve`).
- **De punta a punta:** 1.10, `socio.pleno` (orden 2) cancela; 1.11, `comision` (orden 5) queda CONFIRMADA y con el aviso (V8).

### 2.3 Volver a inscribirse: entra al final

La reinscripción es **una fila nueva** con un `orden` nuevo; la CANCELADA queda como historial (0026, punto 7). El control de duplicada mira solo las no canceladas, así que se puede. Como el `orden` cuenta las canceladas, el número nuevo es el más alto: entra al final de la lista (R18).

**Pruebas:** `InscripcionServiceInscribirTest.quienCanceloYSeReinscribeEntraConUnOrdenNuevo` e `InscripcionServiceCancelarTest.quienCancelaYSeReinscribeEntraAlFinal`. **Sin corrida de punta a punta.**

### 2.4 Dos pedidos a la vez: el bloqueo de la noche

**El problema:** dos personas leen "queda un lugar" al mismo tiempo y las dos quedan confirmadas.

**La solución (0026, punto 1): bloqueo pesimista sobre la fila de la noche.** `NochePublicaRepository.buscarBloqueada` lleva `@Lock(PESSIMISTIC_WRITE)`; en PostgreSQL sale como `FOR NO KEY UPDATE` (documento 11 de A, sección 4.2). Lo toman, como primer paso de su transacción, inscribirse, cancelar, el pase manual a CHARLA, y también R19, R20 y finalizar (0026, punto 2; 0028, punto 2). El segundo pedido espera a que el primero confirme y, con `READ COMMITTED`, ya ve lo que se guardó. El mismo bloqueo cierra el cupo, el `orden`, la duplicada y la doble cancelación, que promovería a dos personas.

- **Por qué no `@Version`:** una inscripción nueva es una fila nueva y no modifica la noche, así que no hay ningún `UPDATE` de la noche que pueda chocar.
- **Por qué acá sí sirve el pesimista y en las reservas no** (0020): en las reservas obligaba a tener la transacción abierta durante las llamadas remotas. Inscribirse, cancelar y pasar a CHARLA no llaman a nadie: usan tablas propias, el `Clock` y `AvisoService`. **Regla que queda: ninguna llamada remota con el bloqueo tomado.** `InscripcionService` no inyecta ningún cliente; R19 consulta el clima **antes** de tomar el bloqueo (flujo 3).
- **Costo:** las inscripciones de una misma noche se atienden de a una. No hay timeout de bloqueo: alcanza con que las transacciones sean cortas (0026, "Costos").
- **Pruebas, con PostgreSQL y varios hilos:** `InscripcionConcurrenciaTest` (`ochoPersonasConCupoDosNoLoPasanYNoRepitenOrden`, `laMismaPersonaOchoVecesQuedaUnaSolaVez`, `cancelarLaMismaInscripcionAlMismoTiempoPromueveAUnaSolaPersona`, `cancelarMientrasOtrasSeInscribenNoRompeElCupo`); con R20, `NochePublicaServiceConcurrenciaTest.r20MientrasOtrasSeInscribenNoPasaElCupoNuevo`. Que cada operación toma el bloqueo: `inscribirTomaElBloqueoDeLaNoche`, `cancelarTomaElBloqueoDeLaNoche`, `pasarACharlaTomaElBloqueoDeLaNoche`, `quitarEquipoTomaElBloqueoDeLaNoche`, `aplicarR19TomaElBloqueoDeLaNoche`, `finalizarTomaElBloqueoDeLaNoche`.

### 2.5 Los avisos

Avisar es guardar el aviso en la inscripción (`ultimoAviso`, que reemplaza al anterior) y escribir una línea en el log; no hay mails (dominio §4). Lo hace `AvisoServiceImpl.avisarVisitante` (D): "Aviso al visitante {sub} sobre la inscripción {id} de la noche {id}: {mensaje}". Corre dentro de la transacción de quien lo llama: si hay rollback, el aviso guardado se deshace, pero la línea del log ya se escribió (documento 11 de A, sección 17).

| Cuándo | A quién | Mensaje (leído del código) | Dónde |
|---|---|---|---|
| Se inscribe con lugar | La persona | "Tu inscripción quedó confirmada" | `InscripcionService.inscribir` |
| Se inscribe sin lugar | La persona | "No hay lugar: quedaste en la lista de espera con el número N" | `InscripcionService.inscribir` |
| Alguien cancela una CONFIRMADA | La promovida | "Se liberó un lugar: tu inscripción quedó confirmada" | `InscripcionService.promoverPrimeraEnEspera` |
| Pase manual a CHARLA | CONFIRMADA y EN_ESPERA | "La noche pasó a charla en el salón" | `NocheService.avisarInscriptos` |
| R19 no cumple | CONFIRMADA y EN_ESPERA | "El clima no acompaña: la noche pasó a charla en el salón" | `NochePublicaServiceImpl.aplicarR19` |
| R19 sin datos (una sola vez por noche) | CONFIRMADA y EN_ESPERA | "Todavía no se pudo confirmar el clima de la noche" | `avisarUnaVezQueFaltanDatos` |
| R20 baja el cupo | Solo las que vuelven a la lista | "Se quitó un equipo y bajó el cupo: volviste a la lista de espera, en los primeros lugares" | `devolverALaListaLasQueQuedanAfuera` |
| R20 quita el último equipo | CONFIRMADA y EN_ESPERA | "La noche se quedó sin equipos y pasó a charla en el salón" | `aplicarR20` |
| Cancela, o la noche termina | Nadie | — | — |

Los avisos del pase manual y del último equipo amplían el dominio (0026, punto 9; 0028, punto 9). **De punta a punta:** 1.11 (promovida), 1.15 (solo las que vuelven), 1.19.2 (todas las que no cancelaron) y 1.22.2 (R19), con la línea del log de R19 copiada en el documento 13 de A, sección 13.

### 2.6 Consultar las inscripciones

- **`GET /api/noches/{id}/inscripciones`** (INSTRUCTOR, COMISION): todas, también las CANCELADA, por `orden`. Si la noche no existe, 404. De punta a punta: 1.11 y 1.15.
- **`GET /api/noches/inscripciones/mias`** (VISITANTE): las de la persona del token, por id. No tiene colisión con `/{id}/inscripciones`: acá el segundo tramo es `mias` (0026, punto 11).
- Las dos leen sin bloqueo (`@Transactional(readOnly = true)`).

### Diagrama: cancelar con alguien en espera

```mermaid
sequenceDiagram
    participant V as Persona con VISITANTE
    participant G as Gateway
    box ms-observaciones
    participant C as InscripcionController
    participant S as InscripcionService
    participant DB as PostgreSQL
    participant A as AvisoService (D)
    end
    V->>G: POST /api/noches/{id}/inscripciones/{iid}/cancelacion
    G->>C: valida el JWT y enruta
    C->>C: hasRole VISITANTE, persona = sub del token
    C->>S: cancelar(id, iid, sub)
    S->>DB: buscarBloqueada(id): FOR NO KEY UPDATE
    S->>DB: findByIdAndNocheId(iid, id)
    S->>S: es propia, no esta cancelada, la noche no empezo
    S->>S: era CONFIRMADA: libera un lugar
    S->>DB: primera EN_ESPERA por orden
    S->>S: promover(), conserva su orden
    S->>A: avisarVisitante(promovida, Se libero un lugar)
    S->>DB: commit, libera el bloqueo
    S-->>C: InscripcionDTO de la cancelada
    C-->>V: 200
```

## Flujo 3 · R19 desde la reevaluación

Dominio: proceso D, paso 4; proceso B, paso 7; R19 y R11; §8 (Open-Meteo no responde al evaluar una noche). Plan: Anexo C.7 y C.9. Decisión 0028.

### 3.1 Quién lo llama y en qué orden

`ReevaluacionTarea` (D) corre con `reevaluacion.cron`: cada hora, y cada minuto en el perfil `demo`. Llama a `ReevaluacionService.ejecutar`, que hace seis pasos, cada uno protegido por separado: si uno falla, escribe "No se pudo {paso} en esta reevaluación" y sigue con el siguiente ([documento 15 de D](../integrantes/d/15-reevaluacion-pasos.md)):

1. cancelar los reacomodos vencidos;
2. revisar los equipos de las reservas futuras;
3. reevaluar las reservas futuras;
4. cerrar automáticamente;
5. **evaluar las noches próximas** → `NochePublicaService.evaluarNochesProximas()`;
6. **finalizar las noches terminadas** → `NochePublicaService.finalizarNochesTerminadas()` (flujo 5).

- **Sin persona y sin transacción del que llama.** Las consultas a ms-equipamiento salen con el token de `club-servicio`, y cada noche se cambia en su propia transacción corta (0028, punto 2).
- **El paso 2 también puede aplicar R20:** si un equipo roto tiene reservas futuras, la reevaluación llama a `procesarEquipoNoOperativo`, que termina en `quitarEquipo` (flujo 4). El paso 5 lo cubre aunque el equipo no tenga reservas.
- **Prueba:** `NochesEnLaReevaluacionTest.lasNochesCorrenEnLaPasadaSinLanzar`; el orden de los pasos, `ReevaluacionServiceTest.cadaPasoCorreEnOrdenYConElMismoAhora` (D).

### 3.2 Primero los equipos: la revisión previa

`evaluarNochesProximas` toma un solo `ahora` y empieza por `revisarEquipos(ahora)` (0028, puntos 1 y 3):

1. Lee las noches **PROGRAMADA con `fin > ahora`**, con sus equipos (`findByEstadoAndFinAfterOrderByIdAsc`, con `@EntityGraph`, porque se leen sin transacción y los equipos son LAZY). Son todas las que no terminaron, **no solo las de las próximas 24 h**, y también las que ya tienen el clima evaluado o están en curso (`tambienSeRevisaUnaNocheConElClimaYaEvaluado`, `seConsultanLosEquiposDeUnaNocheEnCurso`).
2. Junta los equipos distintos y consulta **una vez por equipo** (`obtenerEquipo`), sin transacción (`NochesLlamadasRemotasSinTransaccionTest.elEstadoDeLosEquiposSeConsultaSinTransaccion`; `unEquipoEnDosNochesSeConsultaUnaSolaVez`).
3. **OPERATIVO:** al mapa de operativos, con su umbral de viento.
4. **No operativo:** `quitarEquipo(equipoId)`, R20 (flujo 4.3). Es la red de seguridad del evento (`unEquipoQueNoEstaOperativoAplicaR20`, `siSeRompeElUltimoEquipoLaNochePasaACharla`).
5. **No responde:** WARN "No se pudo revisar el equipo N: sus noches quedan como estaban en esta pasada", y se sigue con el siguiente. **No se asume que se rompió** (dominio §8; `siUnEquipoNoRespondeEsaNocheNoCambiaYElSiguienteSeRevisa`).
6. **No operativo, pero `quitarEquipo` falla en alguna noche:** WARN "No se terminó de quitar el equipo N de sus noches: las que ya se guardaron quedan así, y las demás se vuelven a revisar en las pasadas siguientes", y se sigue con el siguiente. Antes de llegar a este WARN, `quitarEquipo` dejó su propio WARN por cada noche que falló, "No se pudo quitar el equipo N de la noche M", siguió con las demás y lanzó recién al final (flujo 4.3). Las noches que no fallaron, antes o después de la que falló, ya quedaron con R20 aplicada: sin el equipo, o en CHARLA si era el último, cada una en su transacción. La que falló sigue PROGRAMADA con el equipo, así que la pasada siguiente lo vuelve a encontrar y repite `quitarEquipo`, que se puede repetir (0028, puntos 8 y 11; `siFallaQuitarUnEquipoDuranteLaRevisionSeRevisaElSiguiente`).

**Cuál de los dos WARN sale** depende de dónde falló. Si falla la consulta del equipo (paso 5), no se llamó a `quitarEquipo` y ninguna noche cambió. Si falla `quitarEquipo` (paso 6), algunas noches pueden haber cambiado. Antes del MR !93 los dos casos escribían el texto del paso 5; desde ese MR se atrapan por separado ([documento 20 de A](../integrantes/a/20-warn-noches-y-avisos.md); `siNoSePuedeConsultarUnEquipoSusNochesQuedanComoEstabanYSeRevisaElSiguiente` controla el del paso 5).

Después **vuelve a leer las noches**, para que R19 vea lo que R20 acaba de cambiar (`siR20QuitaElEquipoDeVientoMasBajoUsaElQueQueda`, `siSeRompeElUltimoEquipoNoSeConsultaElClima`).

### 3.3 El clima a 24 h o menos

**Qué noches:** las PROGRAMADA sin `climaEvaluado` con `ahora < inicio` e `inicio <= ahora + 24 h` (`faltaEvaluar`). A 24 h exactas se evalúa (Anexo C.9) y a la hora del inicio ya no (0028, punto 5; `dentroDeLaVentanaSeEvalua`, `fueraDeLaVentanaNoSeEvalua`).

**`evaluarClima(noche, operativos)`**, por cada una:
1. **Si falta el dato de algún equipo** (no respondió en 3.2), la noche no se evalúa en esta pasada: WARN "La noche N no se evalúa en esta pasada: falta el dato de alguno de sus equipos". No se marca ni se avisa (0028, punto 4; `siUnEquipoNoRespondeEsaNocheNoSeEvaluaYLaOtraSi`).
2. **El umbral es el viento más bajo** entre los equipos de la noche (R19).
3. **Consulta el clima sin transacción ni bloqueo:** `EvaluadorFactibilidad.evaluarClima` (C), sin objeto, con el sitio por defecto (`SitioNochesProperties`) y la franja de la noche (`evaluaConElSitioPorDefectoSinObjetoYConElVientoMasBajo`; `NochesLlamadasRemotasSinTransaccionTest.elClimaSeConsultaSinTransaccion`).
4. **Recién después, en una transacción corta (`aplicarR19`), toma el bloqueo y relee:** el resultado se aplica solo si la noche sigue PROGRAMADA, sin `climaEvaluado` y con los mismos equipos que se leyeron. Si algo cambió mientras se consultaba el clima, no hace nada y la pasada siguiente la vuelve a evaluar (0028, punto 7; `NochePublicaServiceClimaFallasTest`, los tres tests `…MientrasSeConsultabaElClimaNoHaceNada`: `siPasoACharla…`, `siYaQuedoEvaluada…` y `siCambiaronLosEquipos…`).

**Qué hace con cada veredicto** (0028, punto 6):

| Veredicto | Estado | `climaEvaluado` | Aviso | Prueba |
|---|---|---|---|---|
| `FACTIBLE`, con o sin `RIESGO_ROCIO` | Sigue PROGRAMADA | Se marca: no se vuelve a evaluar | Ninguno | `siCumpleQuedaEvaluadaSigueProgramadaYNoAvisa` |
| `NO_FACTIBLE` | **CHARLA** | Se marca (Anexo C.7) | A CONFIRMADA y EN_ESPERA | `siNoCumplePasaACharlaQuedaEvaluadaYAvisaALasInscriptas` |
| `CLIMA_SIN_VERIFICAR`, `CLIMA_FUERA_DE_ALCANCE` o cualquier otro | Sigue PROGRAMADA | No se marca: se reintenta en cada pasada | Una sola vez por noche (`avisoClimaNoConfirmado`) | `sinDatosSigueProgramadaSinMarcarYAvisaUnaSolaVez`, `unVeredictoNoPrevistoSeTrataComoFaltaDeDatos` |

- **Una noche nunca pasa a CHARLA sin un `NO_FACTIBLE`** (dominio §8).
- **En CHARLA los equipos quedan libres para reservas,** y las inscripciones y la lista se mantienen (R19; `EquipoLibreEnCharlaTest.siElClimaNoCumpleElEquipoQuedaLibre`).
- **Si una noche falla** (por ejemplo, el sitio no existe), WARN "La noche N queda como estaba en esta pasada: no se pudo evaluar el clima" y se sigue con las demás (`siElEvaluadorFallaEnUnaNocheLaOtraSeEvaluaIgual`).

**De punta a punta** (noche de clima, 20/10/2026 de 08:30 a 09:30 UTC, con el Principal y el Refractor; documento 13 de A, secciones 10 y 13; documento 14 de D, paso 42):
- **1.21.2:** con la noche PROGRAMADA, reservar el Refractor en esa franja da 409 `SOLAPAMIENTO` (R17 desde el lado de la reserva).
- **1.22.1:** reinicio `nublado-20h` (reloj a 20 h de la noche, WireMock con nubosidad del 70 al 90 %): la primera pasada la pasa a CHARLA, con los mismos equipos y el mismo cupo. **1.22.2:** la inscripta recibió el aviso. En el log de la corrida de A: "Aviso al visitante 99999999-… sobre la inscripción 7 de la noche 1: El clima no acompaña: la noche pasó a charla en el salón", en el hilo `scheduling-1`.
- **1.23.2:** reinicio `despejado-20h`, el mismo pedido de 1.21.2 da 201 CONFIRMADA: en CHARLA el equipo quedó libre.

### 3.4 Open-Meteo caído (lo que dejó C.2)

Leído del código de C (`EvaluadorFactibilidadImpl.evaluarClima`), con los tests de C y de A:

1. **La caché va primero.** `OpenMeteoClient.pronostico` lleva `@Cacheable("pronostico")` por latitud y longitud, con vencimiento de 1 h. Si hay un pronóstico vigente del sitio, no se llama a Open-Meteo.
2. **Si hay que llamar,** `OpenMeteoHttp` tiene la instancia `openmeteo` de Resilience4j (`factibilidad.yml`): 4 intentos con esperas de 0,5, 1 y 2 s, y un circuito con ventana de 10, 50 % y 30 s abierto.
3. **Si igual falla** (`RestClientException`, una respuesta incompleta como `ErrorPronosticoExterno`, o `CallNotPermittedException` con el circuito abierto), `evaluarClima` **no lanza:** escribe "No se pudo verificar Open-Meteo; la evaluación queda CLIMA_SIN_VERIFICAR" y devuelve ese veredicto. Tests de C: `EvaluadorFactibilidadImplTest.unaFallaDelPronosticoDejaClimaSinVerificar`, `unTimeoutDeOpenMeteoDejaElClimaSinVerificar` y `circuitoAbiertoDeOpenMeteoDejaElClimaSinVerificar`.
4. **La noche sigue PROGRAMADA,** sin `climaEvaluado`, y las inscripciones reciben **un solo aviso** "Todavía no se pudo confirmar el clima de la noche" (`avisoClimaNoConfirmado` es por noche: quien se inscribe después no lo recibe). Cada pasada vuelve a intentar hasta que la noche empieza. Si después el clima se verifica y cumple, queda evaluada sin otro aviso (`sinDatosYDespuesCumpleQuedaEvaluadaSinOtroAviso`); si no cumple, pasa a CHARLA.
5. **Mientras tanto, los equipos siguen ocupados** por la noche (`EquipoLibreEnCharlaTest.sinDatosElEquipoSigueComprometido`).

**Sin corrida de punta a punta para las noches.** La colección del proceso D no prueba las fallas de Open-Meteo (documento 13 de A, sección 13, "Lo que no se probó"), y la verificación manual de C.2 fue con reservas ([documento 07 de C](../integrantes/c/07-apis-caidas.md)).

### Diagrama: una pasada sobre las noches

```mermaid
sequenceDiagram
    participant T as ReevaluacionTarea (D, cron)
    participant R as ReevaluacionService (D)
    box ms-observaciones, noche/ (A)
    participant N as NochePublicaServiceImpl
    participant DB as PostgreSQL
    end
    participant E as ms-equipamiento
    participant F as EvaluadorFactibilidad (C)
    participant O as Open-Meteo (WireMock en el demo)
    T->>R: ejecutar()
    R->>N: paso 5: evaluarNochesProximas()
    N->>DB: PROGRAMADA con fin mayor que ahora, con equipos
    loop cada equipo distinto
        N->>E: GET /internal/equipos/{id} (token de servicio)
        alt OPERATIVO
            E-->>N: al mapa de operativos
        else no operativo
            N->>N: quitarEquipo(id): R20 (flujo 4)
        else no responde
            N->>N: WARN, se saltea en esta pasada
        end
    end
    N->>DB: relee las noches PROGRAMADA
    loop cada noche a 24 h o menos sin clima evaluado
        N->>F: evaluarClima(sitio, franja, viento mas bajo)
        F->>O: pronostico (si no esta en la cache)
        O-->>F: horas de la franja, o falla
        F-->>N: FACTIBLE, NO_FACTIBLE o CLIMA_SIN_VERIFICAR
        N->>DB: transaccion: buscarBloqueada y relectura
        N->>N: marca, CHARLA y aviso, o aviso unico
    end
    R->>N: paso 6: finalizarNochesTerminadas() (flujo 5)
```

## Flujo 4 · R20 desde el evento

Dominio: proceso D, paso 5; proceso C, paso 6; R7 y R20. Plan: Anexo A.3, A.6 y C.7. Decisiones 0018 (punto 9), 0024 (punto 10), 0028 (puntos 8 a 11) y 0029.

### 4.1 De ms-equipamiento a `procesarEquipoNoOperativo`

Esta parte ya está en el recorrido del proceso C, y se enlaza en lugar de copiarse: [`proceso-c.md`](proceso-c.md), flujo 2, secciones 2.1 a 2.4. En corto:

1. Un instructor reporta un daño (`POST /api/equipos/{id}/danios`), o un cierre trae uno. ms-equipamiento deja el equipo FUERA_DE_SERVICIO y guarda un evento pendiente **en la misma transacción** (R7).
2. `ReintentoEventosTarea` lo manda cada minuto a `POST /internal/eventos/equipos-no-operativos`, con el token de `club-servicio`, hasta recibir un 2xx.
3. `EventoEquipoController` (rol SERVICIO) llama a `ReasignacionServiceImpl.procesarEquipoNoOperativo(equipoId)`. Primero procesa las reservas futuras del equipo, cada una en su transacción (proceso C). El 202 sale **después** de procesar.

Hay otras dos entradas a R20: el paso 2 de la reevaluación, por la misma `procesarEquipoNoOperativo`, y el paso 5, que llama directo a `quitarEquipo` (flujo 3.2).

### 4.2 La 0029: ¿el equipo sigue roto?

Después de las reservas y antes de tocar las noches, `procesarEquipoNoOperativo` consulta el equipo una vez más (`sigueNoOperativo` → `GET /internal/equipos/{id}`):

| El equipo está… | Qué pasa | Por qué |
|---|---|---|
| FUERA_DE_SERVICIO o EN_MANTENIMIENTO | `noches.quitarEquipo(equipoId)` | R20 |
| OPERATIVO | No se llama. INFO "El equipo N volvió a estar operativo: no se quita de sus noches". El evento responde 202 si no falló ninguna reserva; si falló alguna, sale un 5xx y ms-equipamiento lo reintenta | El evento llegó atrasado: el equipo se reparó mientras el aviso esperaba. Quitarlo de la noche **no tiene vuelta atrás**: reparar no devuelve el equipo ni el cupo |
| No se puede saber (ms-equipamiento no responde, 404) | No se llama, y la excepción sale: el evento responde 5xx y ms-equipamiento lo reintenta | Ante la duda no se quita. La revisión de la reevaluación aplica R20 por su cuenta si el equipo sigue roto |

- **Por qué la consulta va al final:** es la lectura más actual, y un equipo sin reservas no tendría ninguna otra.
- **Por qué no puede ver el estado viejo:** ms-equipamiento manda el evento desde la tarea, después de confirmar la transacción que cambió el equipo.
- **Pruebas:** `ReasignacionServiceImplTest`, bloque "Evento atrasado (decisión 0029)"; con el `quitarEquipo` real y PostgreSQL, `reasignacion/EventoEquipoNocheTest.unEventoAtrasadoDeUnEquipoReparadoNoCambiaLaNoche` y `siNoSePuedeSaberElEstadoDelEquipoLaNocheNoCambiaYElEventoNoSeEntrega`.
- **De punta a punta, recorrido 9 del proceso C** (documento 09, sección 13.3): con ms-observaciones detenido, el Dobson A se rompió y se reparó. Al volver, el evento se entregó en el intento 2 y ms-observaciones escribió "El equipo 3 volvió a estar operativo: no se quita de sus noches"; la noche siguió PROGRAMADA con el Dobson A y cupo 2.

### 4.3 `quitarEquipo`: baja el cupo o pasa a CHARLA

`NochePublicaServiceImpl.quitarEquipo(equipoId)`:
1. Busca las noches **PROGRAMADA que usan el equipo y no terminaron** (`idsSinTerminarConEquipo`, `fin > ahora`). Incluye las que ya empezaron: una noche en curso sigue usando el equipo (0028, punto 10; `unaNocheEnCursoQueNoTerminoBajaSuCupo`, `unaNocheQueTerminaJustoAhoraNoCambia`).
2. **Una transacción corta por noche** (`TransactionTemplate`), sin llamadas remotas. Adentro, `aplicarR20`: toma el bloqueo y, **si sigue PROGRAMADA**, llama a `NochePublica.quitarEquipo`. Si mientras tanto pasó a CHARLA, no hace nada (`siPasoACharlaEntreLaConsultaYElBloqueoNoLanzaNiAvisa`).
3. **`NochePublica.quitarEquipo`** (0024, punto 10):
   - si el equipo no está en la noche, no hace nada;
   - **si es el último:** la noche pasa a CHARLA, el equipo **queda registrado** y el cupo **no baja** (Anexo C.7). Se avisa a CONFIRMADA y EN_ESPERA (0028, punto 9);
   - **si no:** sale de la lista y el cupo baja lo que ese equipo aportaba (`cupo / cantidad de equipos`). Después, `devolverALaListaLasQueQuedanAfuera`: toma las CONFIRMADA por `orden` y las que pasan el cupo nuevo vuelven a EN_ESPERA (`Inscripcion.volverAEspera`), **conservando su número**, con el aviso.
4. **Por qué las que vuelven quedan adelante:** su `orden` es menor que el de las que ya esperaban, y la lista se ordena por `orden` (Anexo C.7). No hace falta renumerar. Y se mantiene la regla de la promoción: si hay alguien EN_ESPERA, las CONFIRMADA son exactamente el cupo.
5. **Si falla una noche:** WARN "No se pudo quitar el equipo N de la noche M", sigue con las demás y, al final, lanza. Desde el evento eso es un 5xx, y ms-equipamiento reintenta (0028, punto 11; `siFallaUnaNocheLaOtraSeProcesaYAlFinalLanza`).

**El ejemplo del plan** (24 confirmadas y 3 en espera, 3 equipos, se rompe uno): el cupo baja a 16 y las 8 últimas confirmadas pasan a la lista delante de las 3 que esperaban. Lo prueba `NochePublicaServiceQuitarEquipoTest.conVeinticuatroYTresElCupoBajaA16YLasOchoUltimasQuedanPrimerasEnEspera`.

**De punta a punta, noche V8** (Dobson A y Dobson B, cupo 4; documento 13 de A, sección 10; documento 14 de D, paso 40):

| Paso | Qué pasa | Confirmadas | En espera |
|---|---|---|---|
| Antes | 1 a 5 inscriptas; cancela la 2; la 5 promovida; la 6 se anota | 1, 3, 4, 5 | 6 |
| 1.13 y 1.14 | Daño en el Dobson B: cupo 4 → 2, queda un equipo | 1, 3 | **4, 5**, 6 |
| 1.15 | Solo la 4 y la 5 recibieron el aviso de que volvieron | | |
| 1.16 y 1.17 | Cancela la 1: la promovida es **la 4, no la 6** | 3, 4 | 5, 6 |
| 1.18 y 1.19 | Daño en el Dobson A, el último: CHARLA, cupo 2, el equipo sigue registrado; aviso a todas las que no cancelaron | 3, 4 | 5, 6 |
| `02-manual` | La cuenta del autorregistro se anota en la noche ya en CHARLA, con el cupo lleno (R18 lo permite) | 3, 4 | 5, 6, 7 |

D anotó que 1.14 y 1.19.1 salieron antes de que llegara R20 y pasaron al reenviarlos en el minuto siguiente: R20 llega con el segundo 0 de cada minuto, por el evento o por la revisión de la reevaluación, lo que llegue primero. **Qué camino lo aplicó en cada corrida no se sabe** (documento 13 de A, sección 13).

**De punta a punta desde el evento, en mis recorridos del proceso C** (documento 09, sección 13.3):
- **recorrido 8:** noche con el Principal y el Refractor, cupo 4. Roto el Refractor: PROGRAMADA, solo el Principal, cupo 2. Roto el Principal: CHARLA, cupo 2. Reparados los dos, la noche no cambió: **R20 no tiene vuelta atrás**. Los dos eventos, entregados en el intento 1;
- **recorrido 4:** un daño informado en un **cierre** rompe el Dobson B, único equipo de la noche del recorrido 5, y esa noche pasa sola a CHARLA.

### 4.4 Repetirlo es seguro

Si el evento se reintenta, o llegan el evento y la reevaluación en el mismo segundo, la segunda vez el equipo ya no está en la noche, o la noche ya está en CHARLA (R20 no se aplica en CHARLA). El excedente da 0 y no se repiten avisos (0028, punto 8).

**Pruebas:** `dosVecesSeguidasLaSegundaNoCambiaNada`, `elUltimoEquipoDosVecesNoRepiteLosAvisos`; con varios hilos, `NochePublicaServiceConcurrenciaTest.elMismoAvisoOchoVecesBajaElCupoUnaSolaVez` y `quitarLosDosEquiposALaVezPasaACharlaYAvisaUnaSolaVez`.

### Diagrama: del daño a R20

```mermaid
sequenceDiagram
    participant I as Instructor (Bruno)
    box ms-equipamiento (B)
    participant D as DanioService
    participant T as ReintentoEventosTarea
    end
    box ms-observaciones
    participant EC as EventoEquipoController (B)
    participant RS as ReasignacionServiceImpl (B)
    participant N as NochePublicaServiceImpl (A)
    participant DB as PostgreSQL
    participant A as AvisoService (D)
    end
    I->>D: POST /api/equipos/4/danios (por el Gateway)
    D->>D: FUERA_DE_SERVICIO y evento pendiente, misma transaccion
    T->>EC: POST /internal/eventos/equipos-no-operativos (token de servicio)
    EC->>RS: procesarEquipoNoOperativo(4)
    RS->>RS: reservas futuras del equipo (proceso C)
    RS->>D: GET /internal/equipos/4 (decision 0029)
    D-->>RS: FUERA_DE_SERVICIO
    RS->>N: quitarEquipo(4)
    loop cada noche PROGRAMADA sin terminar con el equipo
        N->>DB: transaccion: buscarBloqueada
        alt quedan otros equipos
            N->>N: sale el equipo, el cupo baja
            N->>DB: las CONFIRMADA de mayor orden vuelven a EN_ESPERA
            N->>A: aviso solo a las que vuelven
        else era el ultimo
            N->>N: CHARLA, el equipo queda registrado, el cupo no baja
            N->>A: aviso a CONFIRMADA y EN_ESPERA
        end
    end
    EC-->>T: 202, evento entregado
```

## Flujo 5 · Fin de la noche

Dominio: proceso D, paso 6; proceso B, paso 7. Decisión 0028, puntos 2, 10 y 11.

`NochePublicaServiceImpl.finalizarNochesTerminadas()`, paso 6 de la reevaluación:
1. Busca los ids de las noches **PROGRAMADA o CHARLA con `fin <= ahora`** (`idsTerminadas`). A la hora exacta del fin ya terminó (`conFinIgualOAnteriorAAhoraFinaliza`, `conFinUnSegundoDespuesDeAhoraNoFinaliza`).
2. Por cada una, una transacción corta: toma el bloqueo y, si no está FINALIZADA, `NochePublica.finalizar()`. Si otra pasada la finalizó entre la consulta y el bloqueo, no lanza (`siYaQuedoFinalizadaEntreLaConsultaYElBloqueoNoLanza`).
3. **Las inscripciones no cambian y no se avisa:** el dominio no define ningún estado de la inscripción para eso (`lasInscripcionesYSuAvisoNoCambian`).
4. **Si falla una noche:** WARN "La noche N queda como estaba en esta pasada: no se pudo finalizar", y se sigue con las demás (`siFallaUnaNocheLaOtraSeFinalizaIgual`).

**Después de FINALIZADA:** inscribirse o cancelar da 422 `R18_NOCHE_INICIADA` (`unaNocheFinalizadaEs422`), y la noche ya no ocupa equipos ni instructores. Por eso la colección se puede volver a correr sin `down -v` si la anterior llegó al reinicio `cierre` **y además se corrió `03-limpieza`**: si no, el Dobson A y el B quedan FUERA_DE_SERVICIO por los daños de 1.13 y 1.18 (R7), y la 1.2 da 422 `R18_NOCHE_INVALIDA` (antes lo avisa `00-preparacion/02`) (documento 13 de A, secciones 4.8 y 13).

**De punta a punta:** 1.25, reinicio `cierre` (23/10/2026, 02:00 UTC): las dos noches quedaron FINALIZADAS, la de clima desde CHARLA y la V8 también desde CHARLA (documento 14 de D, paso 42). A anotó que una vez 1.25 salió antes de la pasada y pasó al reenviarlo.

```mermaid
sequenceDiagram
    participant R as ReevaluacionService (D)
    participant N as NochePublicaServiceImpl (A)
    participant DB as PostgreSQL
    R->>N: paso 6: finalizarNochesTerminadas()
    N->>DB: ids PROGRAMADA o CHARLA con fin menor o igual a ahora
    loop cada noche
        N->>DB: transaccion: buscarBloqueada
        N->>N: si no esta FINALIZADA, finalizar()
        N->>DB: commit (inscripciones sin cambios, sin aviso)
    end
```

## Qué token viaja en cada llamada

El realm `club` tiene dos clientes (plan 2.2): `club-web` para las personas (Authorization Code y PKCE) y `club-servicio` para los servicios (client credentials, con el rol SERVICIO). Los tokens duran 300 s.

**Cómo elige ms-observaciones el token: `TokenInterceptor`** (B, decisión 0006). En un `GET` con una persona en el pedido actual, reenvía **el mismo JWT que llegó**; en cualquier otro caso (todo `POST`, o un `GET` sin persona, como en una tarea programada), pide el de `club-servicio`.

| # | Llamada | Flujo | Token | Por qué |
|---|---|---|---|---|
| 1 | Persona → Gateway → `/api/noches/**` | 1, 2 | El de la persona (`club-web`). El Gateway lo valida y lo reenvía; ms-observaciones lo vuelve a validar | El rol y el `sub` salen de ese token: el `sub` es la persona que se inscribe o cancela |
| 2 | `NocheService.crear` → ms-equipamiento `GET /internal/equipos/{id}` | 1 | **El JWT del instructor** que creó la noche | Es un `GET` dentro del pedido de una persona. `GET /internal/equipos/{id}` acepta a la usuaria o al servicio (plan, Anexo A.3) |
| 3 | Inscribirse, cancelar, consultar, pase manual | 1, 2 | Ninguno más | No hay llamadas remotas |
| 4 | Reevaluación → `GET /internal/equipos/{id}` (revisión de equipos) | 3 | `club-servicio`, que pide ms-observaciones | En `scheduling-1` no hay persona |
| 5 | `EvaluadorFactibilidad` → Open-Meteo | 3 | Ninguno | Open-Meteo es pública |
| 6 | ms-equipamiento → `POST /internal/eventos/equipos-no-operativos` | 4 | `club-servicio` | Lo manda una tarea, sin persona. El endpoint pide SERVICIO |
| 7 | La 0029 → `GET /internal/equipos/{id}` | 4 | El JWT que llegó con el evento, **que ya es el de `club-servicio`** | `TokenInterceptor` reenvía el del pedido en los `GET` ([`proceso-c.md`](proceso-c.md), fila 5 de su tabla de tokens) |
| 8 | `quitarEquipo`, `aplicarR19`, `finalizar` | 3, 4, 5 | Ninguno | Leen y escriben la base de ms-observaciones |

**Probado:** `TokenInterceptorTest` (B). De punta a punta, con tokens reales de Keycloak, la colección del proceso D (documento 13 de A, sección 12) y la matriz de autorización (documento 14 de A).

## Errores de los endpoints de noches

Los traduce `ManejadorGlobalErrores` (commons) a ProblemDetail con `codigo`, y en los 422, con `regla`. El 401 lo responde el filtro de seguridad (`RespuestasSeguridad`). Ejemplo, de 1.3 (V8):

```json
{ "type": "https://club-astronomico.local/errores/regla-negocio", "title": "Regla de negocio violada",
  "status": 422, "detail": "La noche se crea con al menos 48 h de anticipación",
  "instance": "/api/noches", "codigo": "R18_NOCHE_INVALIDA", "regla": "R18" }
```

| Endpoint | HTTP y `codigo` | Cuándo | Test |
|---|---|---|---|
| Todos | 401 `NO_AUTENTICADO` | Sin token, o vencido | `sinTokenCrearEs401`, `sinTokenListarEs401`, `sinTokenInscribirEs401`, … |
| Todos, salvo `GET /api/noches` y `GET /api/noches/{id}` | 403 `PROHIBIDO` | Sin el rol (sección 1.1) | `conOtroRolCrearEs403`, `sinElRolVisitanteInscribirEs403`, … |
| Los que tienen `{id}` o `{iid}` | 400 `VALIDACION` | El id no es un número | `unIdQueNoEsNumeroEs400`, `inscribirConUnIdNoNumericoEs400`, `cancelarConUnIdNoNumericoEs400`, `losInscriptosConUnIdNoNumericoSon400` |
| `POST /api/noches` | 400 `VALIDACION` | Falta un campo, un instructor en blanco o de más de 255 caracteres, JSON mal formado, fin igual o anterior al inicio (campo `inicioAnteriorAlFin`, antes que el 403; decisión 0030) | `siFaltaUnCampoEs400ConElCampo`, `unEquipoIncompletoEs400ConElCampo`, `unInstructorDeMasDe255CaracteresEs400`, `unJsonMalFormadoEs400`, `unaFranjaInvertidaEs400ConElCampoSinLlamarAlServicio`, `conOtroRolUnaFranjaInvertidaEs400AntesQueEl403`, `unaFranjaInvertidaSinEquiposInformaLosDosCampos`; la segunda defensa, `unFinAnteriorAlInicioEs400` |
| `POST /api/noches` | 422 `R18_NOCHE_INVALIDA` | Menos de 48 h, sin equipos, equipo repetido, instructor con dos equipos, equipo no operativo | `NocheServiceCrearTest` (sección 1.2); 1.3 |
| `POST /api/noches` | 404 `EQUIPO_NO_ENCONTRADO` | ms-equipamiento no conoce el equipo | `equipoInexistenteEs404` |
| `POST /api/noches` | 409 `SOLAPAMIENTO` | Equipo con reserva activa o en otra noche PROGRAMADA; instructor en otra noche PROGRAMADA o CHARLA | `solapamientoEs409`; un 409 que salió por accidente en la verificación de D (paso 37b), que D dio por correcto (documento 14 de D) |
| `POST /api/noches` | 503 `SERVICIO_NO_DISPONIBLE` | ms-equipamiento no responde, después de los reintentos, o con el circuito abierto | `equipamientoCaidoEs503` |
| `GET /api/noches/{id}`, `…/charla`, inscripciones | 404 `NOCHE_NO_ENCONTRADA` | La noche no existe | `consultarUnaNocheInexistenteEs404`, `charlaDeUnaNocheInexistenteEs404`, `inscribirEnUnaNocheInexistenteEs404`, `losInscriptosDeUnaNocheInexistenteSon404` |
| `POST …/charla` | 409 `TRANSICION_INVALIDA` | La noche no está PROGRAMADA | `charlaEnUnEstadoInvalidoEs409` |
| `POST …/charla` | 422 `R18_NOCHE_INICIADA` | Está PROGRAMADA y ya empezó | `charlaDeUnaNocheYaEmpezadaEs422` |
| `POST …/inscripciones` | 422 `R18_NOCHE_INICIADA` | Desde el inicio, o la noche está FINALIZADA | `inscribirDespuesDelInicioEs422ConLaRegla` |
| `POST …/inscripciones` | 409 `INSCRIPCION_DUPLICADA` | La persona ya tiene una no cancelada en esa noche | `unaSegundaInscripcionEs409` |
| `POST …/cancelacion` | 404 `INSCRIPCION_NO_ENCONTRADA` | No existe, o es de otra noche | `cancelarAlgoInexistenteEs404`; `InscripcionServiceCancelarTest.unaInscripcionDeOtraNocheEs404` |
| `POST …/cancelacion` | 403 `PROHIBIDO` | Es de otra persona | `cancelarUnaAjenaEs403` |
| `POST …/cancelacion` | 409 `TRANSICION_INVALIDA` | Ya está cancelada | `cancelarUnaYaCanceladaEs409` |
| `POST …/cancelacion` | 422 `R18_NOCHE_INICIADA` | La noche ya empezó o terminó | `cancelarDespuesDelInicioEs422ConLaRegla` |
| Todos | 503 `SERVICIO_NO_DISPONIBLE`, del Gateway | ms-observaciones no está levantado (sección siguiente). El ProblemDetail lo arma el Gateway (`FallaDestinoGlobalFilter`), desde el MR !99 (18/11) | `GatewayIntegrationTest.destinoCaidoRespondeProblemDetail503`. La colección del proceso D vio un 500 sin `codigo` entre un reinicio y el `(healthy)` porque la corrida del 10/11 fue antes del !99 (documento 13 de A, sección 11) |

Los tests sin clase son de `NocheControllerTest` (los de noches) o de `InscripcionControllerTest` (los de inscripciones). La lista de códigos completa está en [`docs/errores.md`](../errores.md).

## Qué pasa si cae cada servicio

"Cae" es que el contenedor está detenido o no contesta. Las llamadas de ms-observaciones a ms-equipamiento pasan por Resilience4j (`clientes.yml`, plan A.7): hasta 4 intentos con esperas de 0,5, 1 y 2 s, 3 s de timeout por intento, y un circuito que se abre con el 50 % de fallas en una ventana de 10 y queda abierto 30 s.

**Cuánto se espera.** Con el contenedor detenido, las esperas entre intentos suman 3,5 s, pero **cada intento también tarda en fallar**: con ms-socios detenido, el 503 por el Gateway tardó entre 7 y 13 s (7,5 s en el documento 09 de B, sección 13.3; en el documento 14 de D, 9,5 s en la sección 4.2, paso 21, y 12,23 s en la sección 4.3). ms-equipamiento usa la misma configuración, pero con él detenido **no se midió**. Con el circuito abierto, el 503 sale en milisegundos (61 ms medidos en el recorrido 10 del proceso C).

| Se cae | Crear una noche (flujo 1) | Inscripciones y consultas (flujo 2) | Reevaluación: R19 y fin (flujos 3 y 5) | R20 desde el evento (flujo 4) |
|---|---|---|---|---|
| **ms-equipamiento** | **503** `SERVICIO_NO_DISPONIBLE`, y no se crea la noche (dominio §8). Leído del código y `NocheServiceCrearTest.equipamientoCaidoEs503YNoGuarda`, `NocheFlujoTest.conEquipamientoCaidoNoSeCreaLaNoche` | **Funcionan:** no llaman a nadie | La revisión no puede consultar los equipos: WARN por equipo y **sus noches quedan como estaban**, sin asumir que se rompieron. R19 no evalúa esas noches (falta el dato). Finalizar funciona (`siUnEquipoNoRespondeEsaNocheNoSeEvaluaYLaOtraSi`) | **No nacen eventos:** los daños se guardan en ms-equipamiento. Si cae justo en la consulta de la 0029, no se quita el equipo, el evento responde 5xx y se reintenta |
| **Open-Meteo** | No se usa | No se usa | Sigue PROGRAMADA, **un solo aviso**, se reintenta en cada pasada hasta el inicio; nunca pasa a CHARLA por falta de datos (flujo 3.4). Solo tests | No se usa |
| **ms-observaciones** | El Gateway no tiene a quién mandarle el pedido: **503 `SERVICIO_NO_DISPONIBLE`** con ProblemDetail (`FallaDestinoGlobalFilter`, desde el MR !99). No cambia nada | Igual: 503 del Gateway | No corre: es una tarea de ms-observaciones. Al volver, la primera pasada se pone al día (R19 hasta el inicio, el fin de las terminadas) | El evento **queda pendiente** en ms-equipamiento y se reintenta cada minuto. Al volver se entrega, y la 0029 decide con el estado de ese momento (recorrido 9) |
| **ms-socios** | No se usa | No se usa: inscribirse no consulta a ms-socios | No se usa en las noches | Las reservas del equipo quedan en REACOMODO_PENDIENTE (proceso C), y cada una tarda entre 7 y 13 s en fallar. **R20 se aplica igual:** la consulta de la 0029 y `quitarEquipo` no dependen de ms-socios. Pero el evento no recibe el 202 en los 3 s que espera ms-equipamiento y se reintenta; repetirlo es seguro (flujo 4.4). Leído del código; la explicación completa está en [`proceso-c.md`](proceso-c.md), "Si cae ms-socios" |
| **Keycloak** | El token del instructor que ya se tiene sirve hasta que vence (300 s). Sin Keycloak no se piden tokens nuevos | Igual | Cuando vence el token de `club-servicio`, la consulta de los equipos falla como si ms-equipamiento no respondiera (WARN, las noches quedan como estaban), y cuenta en el circuito de ms-equipamiento (documento 09 de B, 4.7). Sin probar de punta a punta | ms-equipamiento no puede pedir su token: el evento queda pendiente |

**Evidencia de punta a punta de esta tabla:** solo la fila de ms-observaciones, con el evento pendiente del recorrido 9 (documento 09) y la respuesta del Gateway. Esa respuesta fue un 500 sin `codigo` en la corrida del 10/11, porque fue antes del MR !99 (documento 13 de A, sección 11); el 503 de ahora lo prueba `GatewayIntegrationTest.destinoCaidoRespondeProblemDetail503`, sin corrida de punta a punta. Lo demás es lectura del código y los tests que se nombran.

## Fuentes

- **Dominio v4:** §6, procesos D (pasos 1 a 6), B (paso 7) y C (paso 6); §4 (la noche, la inscripción y los avisos); §5 (R7, R11, R17, R18, R19 y R20, y los valores límite); §8 (fallas); §9 (roles y propiedad).
- **Plan v2:** 2.2 (tokens), Anexo A.2 (`EstadoNoche`, `EstadoInscripcion`), A.3 (evento y equipos), A.4 (códigos), A.5 (endpoints y `NocheDTO`), A.6 (`NocheConsultas`, `NochePublicaService`), A.7 (`noches.yml` y Resilience4j), C.7 y C.9.
- **Decisiones:** `0019-noche-consultas-y-quitar-equipo-acotado.md`, `0024-noches-crear.md`, `0026-noches-inscripciones.md`, `0028-noches-r19-r20.md`, `0029-evento-atrasado.md` y `0030-noche-franja-en-el-cuerpo.md`; las que usa la tarea A.2: `0005-esqueleto-ms-observaciones.md` (punto 5), `0013-proceso-a-reservas.md` (punto 9), `0014-consulta-y-cancelacion-reservas.md` (puntos 1 y 6) y `0020-reserva-version.md`; y `0006-clientes-http-observaciones.md` y `0017-reevaluacion-horaria.md`.
- **Documentos de A:** 06 (`NocheConsultas`), 10 (crear), 11 (inscripciones), 12 (R19 y R20), 13 (colección del proceso D), 14 (matriz de autorización), 20 (los dos WARN de la revisión de equipos) y 21 (la franja invertida en el cuerpo). **De B:** 09 (servicios caídos, recorridos 4, 8, 9 y 10, y la 0029). **De C:** 07 (APIs caídas). **De D:** 14 (verificación del Hito 3, bloque 7) y 15 (los pasos de la reevaluación); y [`proceso-c.md`](proceso-c.md).
- **Código:** `develop` al 18/11/2026 (`eeafca7`). Las clases están en la tabla de [Piezas](#piezas).
