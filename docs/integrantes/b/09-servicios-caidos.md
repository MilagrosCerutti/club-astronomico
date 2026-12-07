# 09 · Servicios internos detenidos, R20 en el proceso C y dos pendientes
Autora: Milagros Cerutti (B) · MR: !71 · Estado: implementado y probado: suite de ms-observaciones en verde (1366 tests) y colección del proceso C corrida completa contra el perfil `demo` el 10/11/2026, con los recorridos 8, 9 y 10 (sección 13) · Rama: `test/b-servicios-caidos` · Decisión nueva: `docs/decisiones/0029-evento-atrasado.md` (modifica `0018-reasignacion.md`, punto 9; resuelve lo que `0028-noches-r19-r20.md`, Consecuencias, dejó "para hablar con B") · Usa: `0006-clientes-http-observaciones.md`, `0017-reevaluacion-horaria.md`, `0018-reasignacion.md`, `0020-reserva-version.md`, `0027-reasignacion-concurrente.md` y `0028-noches-r19-r20.md` · Origen: tarea B.2 del plan (sección 3), ampliada con lo que dejaron A.3 (documento 12 de A) y D.2 (documentos 10 y 11 de D) · Correcciones posteriores: [documento 13](13-proceso-d.md), parte 1 (los tiempos del 503, el WARN del MR !79 de D y el recorrido 10)

## 1. Objetivo funcional

La tarea tiene tres partes.

**Parte 1 · Poner al día lo mío con la A.3.** Con la A.3 en `develop`, `quitarEquipo` aplica R20 completa: la noche pierde el equipo y baja el cupo, o pasa a CHARLA si era el último. Antes era una versión acotada que lanzaba "R20 no implementada". Mis documentos, un Javadoc y cuatro tests todavía hablan de la versión acotada. Además:
- ningún test llega por el evento hasta el `quitarEquipo` real (documento 12 de A, sección 17);
- la colección del proceso C esquiva a propósito el caso de R20 (documento 08, sección 4.7). Ahora se puede probar, y la protección que lo esquivaba ya no hace falta.

**Parte 2 · Servicios internos detenidos (la B.2 original).** Que se pueda mostrar, caso por caso, qué pasa cuando se detiene ms-socios, ms-equipamiento o ms-observaciones (dominio §8):
- una tabla que dice qué se detiene, qué pedido, qué se espera y con qué se verifica;
- cómo mostrar que el circuit breaker corta sin esperar y que se recupera a los 30 s;
- qué pasa con Keycloak caído;
- por qué el evento de un equipo roto no se entrega mientras ms-socios está detenido (documento 10 de D, sección 17).

**Parte 3 · Dos pendientes que me marcaron.**
- **Evento atrasado:** si el aviso de un equipo roto llega cuando el equipo ya está reparado, hoy igual se lo saca de sus noches, sin vuelta atrás (decisión 0028, Consecuencias).
- **El WARN del cierre automático:** un conflicto de versión, que no es un error, sale como WARN con stack trace (documento 06, sección 17; decisión 0020, punto 6).

## 2. Relación con el dominio

| Qué | Dominio v4 | Plan y decisiones |
|---|---|---|
| R20 desde el evento: baja el cupo, o CHARLA con el último equipo | R20; proceso C, paso 6 | A.3 (evento, 202 después de procesar), A.6 (`quitarEquipo`); decisiones 0024, punto 10, y 0028, puntos 8 a 11 |
| Nunca se confirma sin validar, nunca se cancela por falta de datos | §8 (principios) | A.7 (Resilience4j); decisión 0006 |
| Cada falla de un servicio interno | §8 (tabla) | Decisiones 0006, 0015, 0017, 0018 y 0024 |
| El evento queda pendiente y se reintenta | Proceso C, paso 5; §8 | A.3; decisión 0003, punto 2 |
| Un equipo que volvió a estar operativo no cambia nada | Proceso C, paso 6 ("el equipo original vuelve a ser candidato") | Decisión 0018, punto 7 (reservas); 0028, Consecuencias (noches) |
| El cierre automático | Proceso B, paso 6; R15 | Decisión 0015, punto 11; 0020, punto 6 |

## 3. Responsabilidad arquitectónica

- **Por qué es de B:** la reasignación (`reasignacion/`), el cierre (`cierre/`), los clientes HTTP (`config/ClientesHttpConfig`, `clientes.yml`) y ms-equipamiento son de B (plan 2.6). La B.2 está en mi lista de la sección 3. La colección del proceso C y los documentos 06, 07, 08 y la 0018 también son míos.
- **Qué toco:**
  - `ReasignacionServiceImpl` (Parte 3, evento atrasado) y `CierreServiceImpl` (Parte 3, WARN);
  - `ClientesHttpConfig`, solo para escribir en el log los cambios de estado del circuito (Parte 2, 4.6);
  - tests de `reasignacion/`, `cierre/` y `config/`;
  - la colección `docs/pruebas/proceso-c/`;
  - la 0018, los documentos 06, 07 y 08 y este; la decisión 0029.
- **Lo que no toco:**
  - `NochePublicaServiceImpl` ni nada de `noche/` (A). El test nuevo usa su `quitarEquipo` real, pero llega por el evento y mira la noche por `GET /api/noches/{id}`, que es su endpoint público;
  - `reevaluacion/`, `aviso/`, `reserva/` y `docs/procesos/proceso-c.md` (D);
  - los clientes y el Gateway de C, ni `factibilidad.yml`;
  - `clientes.yml`: ningún valor de A.7 cambia (4.7 y 4.8);
  - la colección del proceso A (D): solo se la referencia.
- **Revisoras:** A, por R20 y la decisión 0029. D, porque la 0029 agrega un caso en que `procesarEquipoNoOperativo` lanza cuando lo llama su reevaluación, y porque su recorrido `proceso-c.md` describe el WARN del cierre automático (3.2) y el evento atrasado (2.7).

## 4. Decisiones de diseño

### 4.1 Lo que verifiqué en el código de develop

| Qué | Qué hace hoy | Consecuencia para esta tarea |
|---|---|---|
| `NochePublicaServiceImpl.quitarEquipo` (A) | Recorre las noches PROGRAMADAS con ese equipo y `fin > ahora`, una transacción por noche. Con dos o más equipos baja el cupo y devuelve a la lista a las que quedan afuera; con el último pasa a CHARLA, el equipo queda registrado y el cupo no baja. Lanza al final solo si falló alguna noche | Ya no lanza "R20 no implementada". Romper un equipo que está en una noche PROGRAMADA responde 202 |
| `NochePublicaServiceImpl.evaluarNochesProximas` (A) | En cada pasada, antes de R19, consulta cada equipo de las noches y aplica R20 a los que no están operativos (0028, puntos 1 y 3) | En el demo (cada minuto), R20 puede llegar por el evento o por esa revisión, lo que llegue primero. Con un equipo ya reparado, esa revisión no hace nada |
| `ReasignacionServiceImpl.procesarEquipoNoOperativo` | Procesa las reservas y **siempre** llama a `quitarEquipo`, sin mirar el equipo | El evento atrasado de un equipo reparado lo saca de la noche (Parte 3) |
| `ReasignacionServiceImpl.decidir` | Por cada reserva, consulta el equipo: si volvió a estar operativo, una CONFIRMADA o CONDICIONAL no se toca (0018, punto 7) | El mismo criterio sirve para las noches, con una diferencia en la falla (4.10) |
| `ReintentoEventosTarea` (ms-equipamiento) | Manda los eventos pendientes cada minuto, **después** de confirmar la transacción que cambió el equipo, y los marca entregados solo con un 2xx | Cuando llega el evento, `GET /internal/equipos/{id}` ya devuelve el estado nuevo: la comprobación de 4.10 no puede ver el estado viejo |
| `ClienteObservacionesConfig.TIMEOUT` (ms-equipamiento) | 3 s de conexión y 3 s de lectura | La base del problema de 4.8 |
| `clientes.yml` | Reintento: 4 intentos, esperas 0,5 + 1 + 2 s. Circuito: ventana de 10, 50 %, 30 s abierto. Valores de A.7 | Con ms-socios detenido, las esperas entre intentos suman 3,5 s. Medido en el demo, la consulta tarda entre 7 y 13 s en fallar, porque cada intento también tarda (13.3; corregido el 15/11/2026, [documento 13](13-proceso-d.md)) |
| `@Retry` y `@CircuitBreaker` en `SociosHttp` y `EquipamientoHttp` | Con el orden por defecto de Resilience4j, el reintento envuelve al circuito: **cada intento cuenta en el circuito** | Una consulta fallida suma 4 fallas en la ventana de 10 |
| `TokenInterceptor` | El token de servicio se pide adentro de la llamada, o sea, adentro del `@CircuitBreaker` | Una falla de Keycloak cuenta como falla de ms-socios o ms-equipamiento (4.7) |
| Actuator de ms-observaciones | Expone solo `health` | El estado del circuito no se puede consultar por HTTP; hoy tampoco sale en el log (4.6) |
| `CierreServiceImpl.cerrarAutomaticamente` | `ConflictoException` → INFO; cualquier otra `RuntimeException` → WARN con stack, incluido el conflicto de versión | Parte 3, 4.11 |

### 4.2 Parte 1 · Textos que hablan de la versión acotada

Se cambian solo las frases que dejaron de ser ciertas. En las decisiones aceptadas se sigue el criterio que ya usa la 0018 con la 0027: la frase vieja queda como historia y se agrega "Actualizado con la A.3".

| Dónde | Qué dice | Cómo queda |
|---|---|---|
| 0018, punto 9, última viñeta (línea 47) | "La versión de `quitarEquipo` que integra A es acotada … lanza una excepción de 'R20 no implementada'" | "Hasta el MR !66 de A era acotada (…). **Actualizado con la A.3 (0028, punto 11):** aplica R20 y lanza solo si falla alguna noche" |
| 0018, Consecuencias (líneas 74 y 75) | "Desde el MR !32 de A, `quitarEquipo` existe: si el equipo no está en ninguna noche, no hace nada" y "Con la versión acotada de A, un equipo en una noche PROGRAMADA … da 5xx hasta que exista R20" | La primera agrega que, si está, aplica R20. La segunda queda como historia, con "Resuelto en el MR !66 de A" |
| 0018, punto 9 | Además, la 0029 lo modifica (4.10) | Viñeta "Modificado por la decisión 0029" |
| Documento 07, sección 8, fila de `quitarEquipo` | "Con la versión acotada del MR !32 …" | R20 completa; 5xx solo si falla una noche (0028, punto 11) |
| Documento 07, sección 11, fila "Falla `quitarEquipo` (incluida la 'R20 no implementada' de A)" | `UnsupportedOperationException` | "Falla `quitarEquipo` en alguna noche": la `IllegalStateException` de A, 500 |
| Documento 07, sección 17 | "da 5xx hasta que exista R20" | "Resuelto en el MR !66 de A (A.3)" |
| Documento 08, secciones 3, 4.7, 13 y 15 | "R20 completa (A.3, de A): hasta entonces … da 5xx, y la colección lo evita"; "Lo que NO se probó: … hasta que A implemente R20" | Lo que hace la colección ahora (4.4 y 4.5) |
| Javadoc de `EventoEquipoControllerTest.siFallaQuitarEquipoEs500` (línea 136) | "La versión acotada de quitarEquipo que integra A, si el equipo está en una noche programada" | "quitarEquipo lanza si falla alguna noche (decisión 0028, punto 11)" |
| `EventoEquipoControllerTest`, `EventoEquipoFlujoTest`, `ReasignacionPersistenciaTest`, `ReasignacionServiceImplTest` | `IllegalStateException("R20 no implementada")` | `IllegalStateException("falla simulada de quitarEquipo")`. Solo cambia el texto: el caso sigue valiendo, porque `quitarEquipo` puede lanzar |

**Nota sobre las líneas:** el pedido dice "las líneas 45 y 73 que marcó A". En el documento 12 de A, sección 17, A marca **47 y 75**, que son las dos frases de la versión acotada. La 45 (punto 9, primera parte) y la 73 (Consecuencias, el `@Lazy` de A) siguen siendo ciertas. La 74 también habla de `quitarEquipo` y la actualizo.

### 4.3 Parte 1 · Un test por el evento con el `quitarEquipo` real

**Elegida: `reasignacion/EventoEquipoNocheTest`, nuevo, con `@SpringBootTest`, PostgreSQL de Testcontainers, MockMvc y el `NochePublicaService` real.**

- **Por qué hace falta:** los tres tests que hoy pasan por el endpoint simulan algo en el medio (documento 12 de A, sección 17). Nada prueba que el evento llegue hasta R20 y que la noche quede bien guardada.
- **Sin el perfil `fake`.** Con `fake`, el bean es `FakeNochePublicaService` (0028, punto 13). Sin ese perfil, se simulan solo los clientes HTTP (`EquipamientoClient` y `SociosClient`, con `@MockitoBean`), como hacen los tests de A con la noche real (lo verifico en `NochesSinTransaccionTest` al programar).
- **La noche se crea y se lee por la API de A:** `POST /api/noches` con un JWT de INSTRUCTOR y `GET /api/noches/{id}`. No se usa el repositorio de A: así el test depende solo de su contrato (A.5) y no de cómo guarda (reglas del equipo, regla 3).
- **Casos:**
  1. noche con dos equipos, llega el evento de uno: 202, la noche sigue PROGRAMADA, con un equipo y la mitad del cupo;
  2. noche con un solo equipo: 202, pasa a CHARLA, el equipo queda registrado y el cupo no baja (0024, punto 10);
  3. el equipo ya está OPERATIVO cuando llega el evento: 202 y la noche no cambia (Parte 3, 4.10);
  4. no se puede saber el estado del equipo: 5xx y la noche no cambia (4.10).
- **Las inscripciones y la lista de espera** no se repiten acá: son de A y las prueban sus tests (`NochePublicaServiceQuitarEquipoTest`).

### 4.4 Parte 1 · R20 en la colección: un recorrido nuevo

**Elegida: recorrido 8, "R20 desde el evento", en `01-reasignacion/03-r20-noche/`, con un solo usuario (instructor) y sin inscripciones.** Se corre después de `03-limpieza-fase-a`.

| Paso | Pedido | Se espera |
|---|---|---|
| 1 | Crear una noche el día +6 con el principal (1, a cargo de `instructor`) y el refractor (2, a cargo de `instructor2`, por `instructor2Sub` en el entorno) | 201, PROGRAMADA, dos equipos, cupo 4 (en el demo, `noches.visitantes-por-equipo: 2`) |
| 2 | Daño directo en el refractor | 201, `FUERA_DE_SERVICIO` |
| 3 | La noche, con espera de 90 s (como 4.5 del documento 08) | PROGRAMADA, solo el equipo 1, **cupo 2** |
| 4 | Daño directo en el principal | 201, `FUERA_DE_SERVICIO` |
| 5 | La noche, con espera de 90 s | **CHARLA**, cupo 2, el equipo 1 sigue en la lista |
| 6 y 7 | Reparar el refractor y el principal | 200, `OPERATIVO` (los necesita la fase B) |
| 8 | La noche otra vez | Igual que en el paso 5: reparar no devuelve el equipo ni el cupo (R20 no tiene vuelta atrás) |

- **Por qué esos equipos:** son los únicos que, después de `03-limpieza-fase-a`, no tienen reservas activas ni están en otra noche. El Dobson A sigue roto a propósito para el recorrido 4, y el Dobson B está en la noche del recorrido 5. La cámara (5) no es un telescopio.
- **Por qué después de la limpieza:** antes, la reserva de investigador del recorrido 3 está en el principal, y romperlo la reasignaría o la cancelaría, y la limpieza fallaría.
- **Por qué el día +6:** después del salto del reloj, la reserva nueva de V6 (refractor) y la futura del recorrido 4 caen en el día +5 de la fase A. Así no se cruzan nunca, aunque la noche siguiera PROGRAMADA.
- **Por qué sin inscripciones:** devolver a la lista y avisar a los inscriptos es de A, y lo cubre su recorrido del proceso D (A.4, Hito 3b del plan). Agregarlas pediría tokens de visitantes y dos carpetas más. Lo que agrega el proceso C es que **el evento** dispara R20.
- **El reordenamiento de la lista de espera por R20 lo demuestra la colección del proceso D de A:** las confirmadas que quedan afuera del cupo nuevo vuelven a EN_ESPERA conservando su número, y quedan adelante de las que ya esperaban (0028, punto 8). Este recorrido muestra solo el cupo y el estado de la noche.
- **Qué prueba que fue el evento:** en el log de ms-equipamiento, "Evento … entregado" con ese equipo. La revisión de A también podría aplicar R20 en la misma pasada; el resultado es el mismo (como dice el documento 08, 4.1, de la reevaluación).

**Alternativas descartadas:**

| Alternativa | Por qué no |
|---|---|
| Sumar R20 a la noche del recorrido 5 (agregarle un segundo equipo) | El recorrido 5 prueba otra cosa (el equivalente ocupado por una noche), y mezclarlos lo hace más difícil de explicar |
| Crear la noche en el recorrido 3, con el Dobson A | Cambia los resultados de V5, que ya están verificados |
| Inscribir visitantes para ver la lista | Lo cubre A (párrafo anterior) |

### 4.5 Parte 1 · La protección de la colección que ya no hace falta

`03-limpieza-fase-a/03-noche-a-charla` pasa a mano la noche del recorrido 5 a CHARLA antes de la fase B. Existía para que el recorrido 4, que rompe el Dobson B en un cierre, no diera 5xx con la versión acotada (documento 08, 4.7).

**Elegida: se borra ese pedido, y en `04-cierre/03-instructor` se agrega uno que verifica que la noche del recorrido 5 pasó a CHARLA por R20.**

- Con la A.3, al romperse el Dobson B la noche pierde su único equipo y pasa a CHARLA **sola**. El recorrido 4 queda como "R20 desde un cierre con daño": el otro camino del proceso C, paso 4.
- **No cambia nada más del recorrido 4:** la reserva futura del Dobson B cae el día +5 de la fase A (`turnoR4Futura` se calcula con el reloj adelantado) y la noche, el día +4, así que no se cruzan.
- **Repetir en la misma hora** sigue dando 409 `SOLAPAMIENTO` al crear la noche: una noche en CHARLA también cuenta (R18). No cambia.
- `POST /api/noches/{id}/charla` deja de usarse en esta colección. Es de A y lo cubre su recorrido.
- **Alternativa:** dejar el pedido. Funciona igual, pero la colección seguiría esquivando un caso que ahora existe y que es parte del proceso C.

Se actualiza la documentación de la colección (`opencollection.yml`, la tabla de recorridos y "Orden de ejecución") y el documento 08 (4.6, 4.7, 4.8, 13 y 15).

### 4.6 Parte 2 · Servicios internos detenidos, caso por caso

**Elegida: la tabla va en la sección 13 de este documento, con un test por nombre en cada fila y, donde tiene sentido, un pedido de colección o una línea de log.** Solo se agregan pedidos nuevos para tres casos que hoy no tienen ninguna prueba de punta a punta: el circuito (4.7), el evento atrasado (4.10) y la evidencia del evento con ms-socios detenido (4.8). El resto ya está probado con tests o con colecciones de otras integrantes.

| Se detiene | Pedido | Se espera (dominio §8) | Cómo se verifica |
|---|---|---|---|
| ms-socios | Crear una reserva | 503 `SERVICIO_NO_DISPONIBLE`, no se guarda nada | `ReservaServiceCrearTest.conMsSociosCaidoEs503YNoSeGuarda` (D); `docs/pruebas/proceso-a/02-manual/01-socios-detenido-503.yml` (D, verificado por A el 04/11) |
| ms-equipamiento | Crear una reserva | 503, no se guarda | `ReservaServiceCrearTest.conMsEquipamientoCaidoEs503YNoSeGuarda` (D) |
| ms-equipamiento | Cerrar una sesión (horas o daño) | 503, la reserva queda como estaba; el reintento no duplica | `CierreSesionServiceTest.siMsEquipamientoNoRespondeALasHorasEs503YNoGuarda`, `CierreFlujoTest.siMsEquipamientoNoRespondeEs503YQuedaComoEstaba`, `CierreSesionPersistenciaTest.siMsEquipamientoNoRespondeLaReservaQuedaComoEstaba` |
| ms-socios | Cerrar con `asistio: false` | 503, la reserva queda como estaba | `CierreSesionServiceTest.siMsSociosNoRespondeEs503YNoGuarda`, `CierreConSociosClientRealTest.conAsistioFalseYMsSociosCaidoEs503YNoGuardaNada` |
| ms-socios | Cancelación tardía | 503, queda como estaba | `ReservaServiceCancelarTest.conMsSociosCaidoEs503YQuedaIgual` (D) |
| ms-socios | Reasignación (evento o reevaluación) | La reserva queda en REACOMODO_PENDIENTE, sin aviso; el evento responde 202 si solo falló eso | `EventoEquipoFlujoTest.siMsSociosNoRespondeResponde202YLaReservaQuedaPendiente`, `ReasignacionPersistenciaTest.siMsSociosNoRespondeQuedaPendienteYReintentarLaResuelve`. De punta a punta: documento 10 de D, criterio 5 (proceso B, `05-reacomodo-vencido`). Ver 4.8 |
| ms-equipamiento | Reasignación | REACOMODO_PENDIENTE | `SelectorEquivalenteTest.siMsEquipamientoNoRespondeLaFallaSale`, `ReasignacionServiceImplTest.siNoSePuedeSaberElEstadoDelEquipoQuedaPendiente` |
| ms-equipamiento | Reevaluación horaria | Ese equipo se saltea; sus reservas no cambian; las demás siguen | `ReevaluacionServiceTest.siMsEquipamientoNoRespondePorUnEquipoNoReasignaYSigueConLosDemas`, `ReevaluacionTransaccionTest.conMsEquipamientoCaidoPorUnEquipoEsaReservaQuedaIgualYLasDemasSiguen` (D). En las noches: `NochePublicaServiceRevisarEquiposTest.siUnEquipoNoRespondeEsaNocheNoCambiaYElSiguienteSeRevisa` (A) |
| ms-equipamiento | Crear una noche | 503, no se crea | `NocheServiceCrearTest.equipamientoCaidoEs503YNoGuarda`, `NocheFlujoTest.conEquipamientoCaidoNoSeCreaLaNoche` (A) |
| ms-observaciones | Reportar un daño | 201 en ms-equipamiento; el evento queda pendiente y se entrega al volver | `ReintentoEventosTareaTest.conMsObservacionesDetenidoSiguePendienteYSeEntregaAlVolver`; `docs/pruebas/proceso-c/02-manual` (recorrido 6), línea "Evento N entregado … intento K" con K > 1 |
| ms-socios | Muchas llamadas seguidas | El circuito se abre: 503 sin esperar; se recupera a los 30 s | 4.7 |
| Keycloak | Una llamada con token de servicio | 503 | `SociosClientImplTest.sinTokenDeServicioEsServicioNoDisponible`, `EquipamientoClientImplTest.sinTokenDeServicioEsServicioNoDisponible`. Ver 4.7 |

Al programar verifico cada nombre de test contra el código antes de escribir la sección 13.

### 4.7 Parte 2 · El circuit breaker y Keycloak

**Cómo mostrar que corta y que se recupera.** Hoy el circuito no deja rastro: no sale en el log y el actuator no lo expone (4.1). Solo se lo puede deducir por los tiempos.

**Elegida: dos cosas.**

1. **Una línea INFO en cada cambio de estado de los circuitos `socios` y `equipamiento`**, en `ClientesHttpConfig`: "Circuito socios: CLOSED → OPEN". Se engancha al `CircuitBreakerRegistry` que arma Resilience4j, solo para mis dos instancias: las de C (`horizons`, `openmeteo`) no se tocan.
   - **Por qué:** en el oral, una línea de log se muestra; un tiempo de respuesta hay que explicarlo.
   - **Alternativa:** exponer `/actuator/circuitbreakers`. Cambia `application.yml`, que es de D, y el puerto no está publicado: habría que entrar al contenedor.
   - **Test:** en `ClientesHttpConfigTest`, con `OutputCaptureExtension`: se fuerzan las fallas y la línea aparece. Prueba inversa: sin el enganche, el test falla.
2. **Un recorrido manual, `06-manual-servicios-caidos/02-circuito` (recorrido 10)**, con un pedido que nunca crea nada: una reserva de M42 en una hora en que está bajo. Con ms-socios andando responde **422 R8** (la elegibilidad se consulta antes de R8, como en V9); con ms-socios detenido o con el circuito abierto, **503**.

   | Paso | Se hace | Se espera |
   |---|---|---|
   | 1 | Mandar el pedido con todo andando | 422 R8 |
   | 2 | `stop ms-socios`. Mandarlo hasta que aparezca la línea del circuito (dos o tres veces) | 503, entre 7 y 13 s (decía "en unos 3,5 s": corregido en 13.3). En el log: "Circuito socios: CLOSED → OPEN". Con 4 fallas por pedido se abre en el segundo o en el tercero, según cuántas llamadas buenas queden en la ventana de 10 |
   | 3 | Mandarlo otra vez | 503 en milisegundos: no espera ni reintenta |
   | 4 | `start ms-socios`, esperar `(healthy)` y mandarlo enseguida (antes de los 30 s del paso 2) | **503 aunque ms-socios ya volvió**, y en el log de ms-socios no aparece el `GET …/elegibilidad` (demo, DEBUG) |
   | 5 | Esperar a que pasen 30 s desde que se abrió y mandarlo | 422 R8. En el log: "OPEN → HALF_OPEN" y, después de llamadas que salen bien, "HALF_OPEN → CLOSED" |

   - **Lo que hay que saber:** pasados los 30 s, el circuito no pasa a HALF_OPEN solo, sino con la llamada siguiente (`automatic-transition-from-open-to-half-open-enabled` no está activado). En HALF_OPEN deja pasar 10 llamadas (valor por defecto) y recién con ellas decide; con ms-socios andando, el pedido ya responde bien.
   - **Cuidado:** la reevaluación también llama a ms-socios cada minuto si hay una reserva en REACOMODO_PENDIENTE. En el momento en que se corre este recorrido no debería haber ninguna; si la hay, solo adelanta la apertura.
   - **No se prueba con un test que pasen 30 s:** Resilience4j mide ese tiempo con su propio reloj, no con nuestro `Clock`. Que la espera sea de 30 s ya lo prueba `ClientesHttpConfigTest.elCircuitoTieneLosValoresDeA7`.
   - **Corregido después de las corridas (15/11/2026, [documento 13](13-proceso-d.md)):** el paso 4 no se puede ver con `stop` y `start`, porque ms-socios tarda más de 30 s en estar `(healthy)`. Y "HALF_OPEN → CLOSED" del paso 5 necesita 10 llamadas, y el recorrido manda una. Las dos cosas están explicadas en 13.3, y los Docs de `02-circuito` ya no las prometen.

**Keycloak caído abre el circuito aunque ms-socios esté bien.** Es cierto, y lo confirmé en el código: el token de servicio se pide adentro de la llamada (`TokenInterceptor`), así que su falla es una falla más del `@CircuitBreaker`. Pasa solo con las llamadas que usan el token de servicio (tareas programadas y `POST`), y solo cuando el token guardado venció. Con el circuito abierto, también se rechazan las consultas con el token de la persona, que no necesitaban a Keycloak.

**Recomendación: limitación conocida, sin cambiar `clientes.yml`.**
- Si Keycloak no responde, nadie puede iniciar sesión, y el circuito abierto evita insistir contra Keycloak durante 30 s.
- La alternativa, agregar `OAuth2AuthorizationException` a los `ignore-exceptions` del circuito, tiene un costo: con Keycloak colgado, cada llamada esperaría sus 15,5 s (decisión 0006, Consecuencias) en lugar de cortar enseguida. Además amplía la lectura de A.7 que hizo la 0006, punto 3.
- Va en la sección 17 de este documento.

### 4.8 Parte 2 · El evento con ms-socios detenido no se entrega

**Confirmo la lectura del documento 10 de D, con un detalle.**
- ms-equipamiento espera 3 s. Con ms-socios detenido, cada reserva tarda más que eso en fallar: solo las esperas del reintento suman 3,5 s, y medido en el demo son entre 7 y 13 s (13.3). El evento nunca recibe el 202 a tiempo.
- El circuito se abre (4 fallas por consulta, ventana de 10), queda abierto 30 s y vence antes de la tanda siguiente. **El detalle:** en HALF_OPEN no decide con la primera llamada, sino con 10 (valor por defecto). Como cada consulta suma 4, una tanda con una sola reserva pendiente no alcanza para volver a abrirlo, y la siguiente tanda vuelve a esperar los reintentos.
- **El resultado es correcto:** la reserva queda en REACOMODO_PENDIENTE (dominio §8), el reproceso es idempotente (documento 10 de D, sección 17) y, cuando ms-socios vuelve, el evento se entrega. Lo que se pierde es trabajo repetido cada minuto y un WARN por vuelta.

| Ajuste del documento 10 de D | Qué cambia | Problema |
|---|---|---|
| a. Tiempo de espera del aviso mayor que el peor caso | `ClienteObservacionesConfig.TIMEOUT` de ms-equipamiento | El peor caso no tiene tope: entre 7 y 13 s por reserva con ms-socios detenido (3,5 s son solo las esperas), 15,5 s si está colgado, por cada reserva del equipo. Y A.7 fija 3 s para los `RestClient` |
| b. Responder 202 antes de procesar | `EventoEquipoController`: procesar en otro hilo | Es el único que lo resuelve para cualquier cantidad de reservas. Pero A.3 dice "202 **después** de procesar … de forma síncrona; si el procesamiento falla responde 5xx". Se pierde el 5xx como señal de reintento: quedarían solo las redes de seguridad (reevaluación de D y revisión de noches de A) |
| c. Circuito abierto más de 60 s | `wait-duration-in-open-state` en `clientes.yml` | Cambia A.7. Con ms-socios de vuelta, crear una reserva seguiría dando 503 hasta 90 s. Y no lo resuelve del todo: cada HALF_OPEN vuelve a dejar pasar llamadas lentas |

**Recomendación: no cambiar nada en esta tarea, y dejarlo como limitación conocida.**
- Los tres cambian un contrato del Anexo A (A.3 o A.7), que usan otras integrantes y que solo se cambia con un MR del equipo (reglas del equipo, regla 2).
- Lo que se gana es menos trabajo repetido; el resultado ya es el que pide el dominio.
- **Si el equipo decide arreglarlo, propongo la b,** porque es la única que no depende de cuántas reservas tenga el equipo. Iría en un MR propio, con el cambio de A.3 y la revisión de todas.
- **Evidencia:** no agrego un recorrido para esto. Ya lo registró D en el proceso B (documento 10, criterio 5, con las horas del log). En la sección 13 lo cito con sus líneas.

**¿Explica los 3,7 s del V9? No.**
- El V9 del documento 10 de B (sección 17) es un pedido de una persona, **con ms-socios andando**, y "con los servicios calientes" llegó **un solo** `GET` a ms-socios y uno a ms-equipamiento. No hubo reintentos hacia los servicios internos, y el evento no participa.
- **Hipótesis:** los 3,5 s de esperas del reintento coinciden con los de las instancias de C (`horizons` y `openmeteo`, `factibilidad.yml`, mismos valores). Un reintento contra WireMock no deja línea en ningún log.
- **Cómo se comprueba:** en la guía de Bruno agrego un paso opcional: repetir el V9 y contar, en el diario de pedidos de WireMock (`/__admin/requests`, consultado desde adentro de la red de Docker), cuántos pedidos llegaron por ese traceId. Si hay más de uno por URL, es eso, y es de C: va a la sección 17.

### 4.9 Parte 2 · Qué no se agrega

- **Pedidos de colección para los cierres con un servicio detenido.** Haría falta una reserva ya empezada (salto del reloj) y detener un contenedor en el medio de la fase B. Lo cubren seis tests con PostgreSQL (4.6). Queda en la sección 17.
- **ms-equipamiento detenido durante la reevaluación o al crear una noche:** lo prueban D y A en sus tests.

### 4.10 Parte 3 · El evento atrasado

**Recomendación: sí, filtrarlo en `ReasignacionServiceImpl`.** Va en la decisión 0029.

- **Cómo:** en `procesarEquipoNoOperativo`, después de las reservas y antes de `quitarEquipo`, se consulta el equipo (`EquipamientoClient.obtenerEquipo`):
  - **no está operativo:** se llama a `quitarEquipo`, como hoy;
  - **volvió a estar OPERATIVO:** no se llama, y se escribe un INFO: "El equipo N volvió a estar operativo: no se quita de sus noches". El evento responde 202;
  - **no se puede saber** (ms-equipamiento no responde, 404, cualquier error): no se llama, y al final sale la excepción. El evento responde 5xx y ms-equipamiento lo reintenta al minuto siguiente.
- **Por qué sí:**
  - es el mismo criterio que ya se aplica a las reservas (0018, punto 7): un evento atrasado no tiene que cambiar nada;
  - la diferencia es que en una noche el cambio **no tiene vuelta atrás**: el cupo baja o la noche pasa a CHARLA, y reparar el equipo no lo devuelve;
  - A ya decidió que `quitarEquipo` no consulta (0028, Alternativas) y que el lugar es mi método (documento 12 de A, 4.4 y 17);
  - no cambia ningún contrato: `quitarEquipo` y `procesarEquipoNoOperativo` mantienen sus firmas, y `obtenerEquipo` ya es una flecha del grafo (`CI --> EQ`).
- **Por qué "no se sabe" no llama a `quitarEquipo`, al revés que con las reservas.** En la 0018, punto 7, una reserva sin dato queda en REACOMODO_PENDIENTE, que se puede deshacer: la reevaluación la retoma. Quitar un equipo de una noche no se deshace. Ante la duda, se espera al reintento: el evento sigue pendiente en ms-equipamiento, y la revisión horaria de A (0028, punto 1) también aplica R20 si el equipo sigue roto.
- **No puede ver el estado viejo:** ms-equipamiento manda el evento desde la tarea programada, después de confirmar el cambio del equipo (4.1).
- **Una consulta más por evento.** Con ms-equipamiento detenido no hay costo extra: si está detenido, el evento tampoco llega.
- **Desde la reevaluación de D:** D llama a `procesarEquipoNoOperativo` justo después de ver el equipo no operativo, así que la consulta casi siempre lo confirma. Si en ese momento ms-equipamiento falla, `procesarEquipoNoOperativo` lanza y D escribe su WARN; la pasada siguiente lo repite. Desde el MR !70 de D, ese WARN es "No se pudieron procesar todas las reservas del equipo N: se vuelve a intentar en la pasada siguiente". D es revisora por esto.
  - **Actualizado con el MR !79 de D ([documento 15 de D](../d/15-reevaluacion-pasos.md)):** el WARN es ahora "No se terminó de procesar el equipo N: lo que ya se guardó queda así, y sus reservas activas y sus noches se vuelven a revisar en las pasadas siguientes". "La pasada siguiente lo repite" vale solo si al equipo le queda una reserva CONFIRMADA o CONDICIONAL. Si no, las pendientes se reintentan en el paso de las reservas futuras y R20 lo aplica la revisión de equipos de las noches de A (0029, Consecuencias).
- **Lo que no resuelve:** si el equipo se rompió, se reparó y se volvió a romper, el evento viejo encuentra el equipo roto y aplica R20. Es correcto: el equipo está roto de nuevo.
- **Un test de A cambia (lo autorizó la autora el 10/11/2026; A lo revisa en el MR).**
  - `NochesSinTransaccionTest.quitarEquipoCorreSinTransaccionCuandoLlegaPorElEvento` corre con el perfil `fake`, donde el equipo 3 está OPERATIVO. Con el filtro, `quitarEquipo` ya no se llamaba y el test fallaba.
  - **Cambio mínimo:** un `@MockitoSpyBean` sobre `EquipamientoClient`, y solo en ese test, el equipo 3 FUERA_DE_SERVICIO. Lo que prueba no cambia.
  - Está anotado en la 0029 (Consecuencias) y va en la sección 17 para A.

**Alternativas descartadas:**

| Alternativa | Por qué no |
|---|---|
| Comprobarlo en `quitarEquipo` | Es de A, y A lo descartó en la 0028 |
| Reusar el estado que leyó `decidir` en la primera reserva | Si el equipo no tiene reservas futuras no hay lectura, y es justo el caso de una noche sin reservas. Además, una lectura del final es más actual |
| Con "no se sabe", llamar igual a `quitarEquipo` (como el punto 7) | Puede quitar sin vuelta atrás un equipo que ya estaba reparado |
| Comparar `ocurridoEn` del evento con la última reparación | ms-observaciones no conoce las reparaciones, y el evento no las trae (A.3) |
| Dejarlo como limitación conocida | Es la opción de la 0028 si yo no lo resolvía. El arreglo es chico y sigue un criterio que ya existe |

### 4.11 Parte 3 · El WARN del conflicto de versión en el cierre automático

**Recomendación: cambiarlo a INFO, sin stack trace.** Es la sugerencia de D en la 0020, punto 6.

- **Cómo:** en `CierreServiceImpl.cerrarAutomaticamente`, un `catch (OptimisticLockingFailureException e)` antes del de `RuntimeException`, con un INFO: "La reserva N cambió mientras se cerraba automáticamente: si sigue pendiente, se cierra en la vuelta siguiente".
- **Por qué:** no es un error. El caso real es un cierre manual que llegó primero (0020, punto 6), y la reserva quedó bien. Un WARN con stack trace en cada caso hace pensar que algo falló, y es el mismo criterio que ya se aplica a `ConflictoException` y a la reasignación (0027).
- **No se relee la reserva,** a diferencia de la 0027: si sigue pendiente, la vuelta siguiente la cierra. En la reasignación había que decidir un 202 o un 5xx; acá no hay nadie esperando la respuesta.
- **No cambia el comportamiento:** la reserva sigue igual que hoy; solo cambia el nivel del log. No hace falta una decisión nueva: la 0020 ya lo sugiere.
- **Tests:** en `CierreServiceImplTest`, el guardado lanza `ObjectOptimisticLockingFailureException`: sale el INFO, no sale el WARN y se sigue con la reserva siguiente. Prueba inversa: sin el `catch`, sale el WARN y el test falla.
- **Para D:** su recorrido (`proceso-c.md`, 3.2) dice que sale como WARN. Va en la sección 17.
- **Alternativa:** dejarlo como está. Funciona, pero en el oral hay que explicar un stack trace que no es un error.

### 4.12 La guía de Bruno y el orden

Al final, una guía paso a paso como la del proceso C, en este orden:
1. la colección del proceso C completa, con el recorrido 8 después de `03-limpieza-fase-a` y la verificación nueva en `04-cierre/03-instructor`;
2. `02-manual` (recorrido 6), como siempre;
3. `06-manual-servicios-caidos/01-evento-atrasado` (recorrido 9): con ms-observaciones detenido, romper y reparar el Dobson A, que está en una noche nueva; al volver, el evento se entrega y la noche conserva el equipo y el cupo. En el log de ms-observaciones: "El equipo 3 volvió a estar operativo: no se quita de sus noches". Su limpieza pasa esa noche a CHARLA;
4. `06-manual-servicios-caidos/02-circuito` (recorrido 10, 4.7), al final, porque detiene ms-socios;
5. opcional: el paso del V9 con WireMock (4.8).

Una cosa por vez: los tests de un proyecto, después el otro, y la colección con los tests ya terminados (memoria del equipo sobre Docker).

### 4.13 Una guarda nueva en `04-cierre/02-pleno` (agregada después de la primera corrida)

- **Qué pasó en la primera corrida (10/11/2026):**
  - `04-cierre/02-pleno` (fase B) se corrió antes que `04-cierre/01-reservas/01-pleno`. Las dos carpetas se llaman "pleno" y están dentro de `04-cierre`.
  - Su pedido 05 creó la reserva futura de M42 con el Dobson B, que es de la misma semana que la del recorrido 1.
  - Después, en `01-reservas/01-pleno`, la reserva de Marte dio 201, y la del recorrido 4 dio 422 `R2_CUPO_AGOTADO`.
- **Cómo se encontró:** solo con lecturas: la tabla `observaciones.reserva` del demo y el log de ms-observaciones con el orden de los pedidos. No es un error del código ni de esta rama: R2 contó bien dos reservas activas.
- **La guarda:**
  - en `05-reserva-futura-dobson-b.yml`, un `before-request` frena el pedido si no existe `idR4Cierre`, la reserva que crea `01-reservas/01-pleno`;
  - el mensaje dice que primero hay que correr `04-cierre/01-reservas` y el salto del reloj;
  - es el mismo mecanismo que las guardas de `06-manual-servicios-caidos`.
- **Por qué en ese pedido:** es el único de la carpeta que deja datos que no se pueden deshacer. Los cierres sin id dan 404 y no cambian nada.
- **Lo que no cubre:** no detecta un salto del reloj olvidado. Para eso ya están los tests "el reloj está adelantado" de los pedidos 03 y 06.
- **Alcance:** el archivo es de antes de esta rama (documento 08) y es mío. Lo autorizó la autora el 10/11/2026.

## 5. Estructura de archivos

| Archivo | Nuevo o modificado | Responsabilidad |
|---|---|---|
| `ms-observaciones/.../reasignacion/ReasignacionServiceImpl.java` | Modificado | Parte 3: antes de `quitarEquipo`, consulta el equipo (`sigueNoOperativo`) (decisión 0029) |
| `ms-observaciones/.../cierre/CierreServiceImpl.java` | Modificado | Parte 3: el conflicto de versión del cierre automático sale como INFO, sin stack trace |
| `ms-observaciones/.../config/ClientesHttpConfig.java` | Modificado | Parte 2: el bean `cambiosDeEstadoDelCircuito`, que escribe "Circuito X: A -> B" para `socios` y `equipamiento` |
| `ms-observaciones/.../reasignacion/EventoEquipoNocheTest.java` | Nuevo (4 tests) | Parte 1: del evento al `quitarEquipo` real de A, con PostgreSQL |
| `ms-observaciones/.../reasignacion/ReasignacionServiceImplTest.java` | Modificado (53 tests) | Bloque nuevo "Evento atrasado (decisión 0029)" (6 tests); un test existente cambia de expectativa; el texto "falla simulada de quitarEquipo" |
| `ms-observaciones/.../cierre/CierreServiceImplTest.java` | Modificado (11 tests) | 2 tests nuevos del conflicto de versión; el de la falla verifica además el WARN |
| `ms-observaciones/.../config/ClientesHttpConfigTest.java` | Modificado (16 tests) | 2 tests nuevos de la línea del circuito |
| `ms-observaciones/.../reasignacion/EventoEquipoControllerTest.java`, `EventoEquipoFlujoTest.java`, `ReasignacionPersistenciaTest.java` | Modificados | Solo el texto de la excepción simulada y un Javadoc (4.2) |
| `ms-observaciones/.../noche/NochesSinTransaccionTest.java` (**de A**) | Modificado | El equipo 3 FUERA_DE_SERVICIO en un solo test, por la 0029 (4.10). A lo revisa |
| `docs/decisiones/0029-evento-atrasado.md` | Nuevo | La decisión del evento atrasado |
| `docs/decisiones/0018-reasignacion.md` | Modificado | Punto 9 y Consecuencias: la versión acotada queda como historia; "Modificado por la decisión 0029" |
| `docs/integrantes/b/06-cierre-sesion.md` | Modificado | Sección 17: el pendiente del WARN queda resuelto |
| `docs/integrantes/b/07-reasignacion.md` | Modificado | Secciones 8, 11 y 17: R20 completa y el caso nuevo de la 0029 (503) |
| `docs/integrantes/b/08-proceso-c-e2e.md` | Modificado | Secciones 3, 4.6 a 4.8, 7, 13 y 15: lo que la colección hace ahora con R20, y la corrida de este documento |
| `docs/integrantes/b/09-servicios-caidos.md` | Nuevo | Este documento |
| `docs/pruebas/proceso-c/opencollection.yml` | Modificado | Turnos nuevos (`nocheR8`, `nocheR9`, `turnoCircuito`), tablas de recorridos y de orden, notas sobre R20 |
| `docs/pruebas/proceso-c/environments/demo.yml` | Modificado | `instructor2Sub`, para el refractor del recorrido 8 (R18) |
| `docs/pruebas/proceso-c/01-reasignacion/03-r20-noche/` | Nuevo (9) | Recorrido 8: R20 desde el evento |
| `docs/pruebas/proceso-c/03-limpieza-fase-a/03-noche-a-charla.yml` | Borrado | La protección que ya no hace falta (4.5) |
| `docs/pruebas/proceso-c/03-limpieza-fase-a/folder.yml`, `01-reasignacion/02-noche-ocupa-equivalente/folder.yml`, `04-cierre/03-instructor/folder.yml` | Modificados | Sus Docs, por el borrado y por el pedido nuevo |
| `docs/pruebas/proceso-c/04-cierre/03-instructor/06-r4-noche-charla-por-r20.yml` | Nuevo | La noche del recorrido 5 pasó sola a CHARLA |
| `docs/pruebas/proceso-c/04-cierre/02-pleno/05-reserva-futura-dobson-b.yml` | Modificado | La guarda de 4.13 |
| `docs/pruebas/proceso-c/06-manual-servicios-caidos/` | Nuevo (12) | Recorridos 9 (`01-evento-atrasado`) y 10 (`02-circuito`) |

`...` es `src/main/java/ar/edu/utn/frc/club/observaciones` o `src/test/java/ar/edu/utn/frc/club/observaciones`. ms-equipamiento no cambia.

## 6. Explicación del código

- **`ReasignacionServiceImpl.sigueNoOperativo(equipoId)`** (nuevo, privado).
  - **Qué hace:** `equipamiento.obtenerEquipo(equipoId).estado() != OPERATIVO`.
  - **Quién lo llama:** `procesarEquipoNoOperativo`, una vez, después del bucle de reservas y antes de `quitarEquipo`. A `procesarEquipoNoOperativo` lo llaman el evento (`EventoEquipoController`) y la reevaluación de D.
  - **Por qué no tiene `try`:** si la consulta falla, la excepción tiene que salir. El evento responde 5xx y ms-equipamiento lo reintenta (0029, punto 2). Lo ya procesado de las reservas queda guardado, porque cada reserva tiene su propia transacción.
  - **Si el equipo volvió:** no se llama a `quitarEquipo` y sale el INFO "El equipo N volvió a estar operativo: no se quita de sus noches". El `if (huboFallas)` de después sigue igual: si una reserva falló, la excepción sale aunque el equipo haya vuelto (0029, punto 4).
- **`CierreServiceImpl.cerrarAutomaticamente`.** Un `catch (OptimisticLockingFailureException e)` nuevo entre el de `ConflictoException` y el de `RuntimeException`.
  - **Por qué en ese orden:** Java elige el primer `catch` que corresponde. Si fuera después del de `RuntimeException`, nunca se usaría (y no compilaría).
  - **Por qué `OptimisticLockingFailureException` y no la de Hibernate:** es la de Spring, madre de `ObjectOptimisticLockingFailureException`, que es la que llega del `TransactionTemplate`. Es la misma que atrapa `ConcurrenciaAdvice`.
  - **Qué pasa con la reserva:** lo mismo que antes. La transacción del automático se deshace y la reserva queda como la dejó el otro cambio. Solo cambian el nivel y el texto del log.
- **`ClientesHttpConfig.cambiosDeEstadoDelCircuito()`** (bean nuevo).
  - **Qué es:** un `RegistryEventConsumer<CircuitBreaker>`. La autoconfiguración de `resilience4j-spring-boot3` busca los beans de ese tipo y los suma al `CircuitBreakerRegistry`.
  - **Cuándo corre:** el registro llama a `onEntryAddedEvent` cada vez que crea una instancia de circuito, antes de su primera llamada.
  - **Qué hace:** si el nombre está en `CIRCUITOS` (`socios` y `equipamiento`), se suscribe a `onStateTransition` y escribe "Circuito socios: CLOSED -> OPEN". Las instancias de C (`horizons`, `openmeteo`) no escriben nada.
  - **Los otros dos métodos** (`onEntryRemovedEvent`, `onEntryReplacedEvent`) quedan vacíos: la interfaz los exige, y en esta aplicación las instancias no se borran ni se reemplazan.
- **`NochesSinTransaccionTest` (de A).** Un `@MockitoSpyBean` sobre `EquipamientoClient`: es el `FakeEquipamientoClient` real, envuelto. Solo en `quitarEquipoCorreSinTransaccionCuandoLlegaPorElEvento`, `obtenerEquipo(3)` devuelve el mismo equipo con `FUERA_DE_SERVICIO`. Así el evento llega a `quitarEquipo`, que es lo que el test necesita para mirar la transacción.
- **Los scripts nuevos de la colección:**
  - `horaM42Bajo(dia)` en `opencollection.yml`: la hora del día en que M42 está más bajo, para que el pedido del recorrido 10 dé siempre 422 R8 y nunca cree una reserva;
  - las guardas (`OBSERVACIONES_DETENIDO`, `CIRCUITO`, `idR4Cierre`): un `before-request` que lanza un error antes de que el pedido salga, como la de `02-manual`;
  - las esperas de 90 s (`bru.sleep`) de los recorridos 8 y 9, como las del documento 08;
  - el nombre del test del primer 503 del recorrido 10 incluye `res.getResponseTime()`, para ver cuánto tardó.

## 7. Flujo de ejecución

El evento atrasado (recorrido 9), que es el caso nuevo de la Parte 3:

```mermaid
sequenceDiagram
    participant B as Bruno (instructor)
    participant G as Gateway
    participant E as ms-equipamiento
    participant O as ms-observaciones (detenido y después levantado)
    participant N as NochePublicaService (A)
    B->>G: POST /api/equipos/3/danios
    G->>E: mismo pedido
    E->>E: Dobson A FUERA_DE_SERVICIO y evento pendiente (misma transacción)
    E--xO: intento 1 del evento: ms-observaciones detenido, sigue pendiente
    B->>G: POST /api/equipos/3/reparacion
    G->>E: Dobson A OPERATIVO
    Note over O: docker compose start ms-observaciones
    E->>O: intento 2: POST /internal/eventos/equipos-no-operativos (token de servicio)
    O->>O: reservas del equipo 3: ninguna activa
    O->>E: GET /internal/equipos/3 (decisión 0029)
    E-->>O: OPERATIVO
    O->>O: INFO "El equipo 3 volvió a estar operativo: no se quita de sus noches"
    Note over O,N: quitarEquipo(3) no se llama
    O-->>E: 202, evento entregado
    B->>G: GET /api/noches/{id}, después de 90 s
    G->>O: mismo pedido
    O-->>B: PROGRAMADA, con el Dobson A, cupo 2
```

Con el equipo todavía roto, el camino es el mismo hasta el `GET`: ms-equipamiento responde `FUERA_DE_SERVICIO` y se llama a `quitarEquipo(3)`, que aplica R20 (recorrido 8).

## 8. Interacciones

| Con | Qué se pide | Token | Si falla |
|---|---|---|---|
| ms-equipamiento (nuevo, 0029) | `GET /internal/equipos/{id}`, una vez por evento, después de las reservas | De servicio | No se llama a `quitarEquipo`, la excepción sale: 503 si es `ServicioNoDisponibleException`, y ms-equipamiento reintenta el evento |
| `NochePublicaService` (A), por interfaz | `quitarEquipo(equipoId)`, solo si el equipo sigue no operativo | — (en el mismo servicio) | Igual que antes: lanza si falla alguna noche, y el evento responde 500 |
| Resilience4j | Suscripción a los cambios de estado de dos circuitos | — | — |
| ms-socios | Sin cambios. Solo se lo detiene en el recorrido 10 | — | — |

## 9. Persistencia

No hay entidades, columnas ni consultas nuevas.
- El filtro de la 0029 solo evita una escritura de A, las noches de `quitarEquipo`, cuando el equipo volvió.
- El INFO del cierre automático no cambia lo que se guarda: la transacción que pierde se deshace igual que antes.

Lo que deja la corrida del 10/11 en la base, comprobado en PostgreSQL al terminar:
- **`observaciones.reserva`:** 11 reservas, todas FINALIZADAS o CANCELADAS;
- **`observaciones.noche_publica`:** 3 noches, las tres en CHARLA:
  - la del recorrido 5, con el Dobson B, por R20 desde el cierre con daño;
  - la del recorrido 8, con el principal registrado y cupo 2;
  - la del recorrido 9, por su limpieza.

## 10. Validaciones y reglas

| Regla o principio | Dónde se implementa | Qué se probó |
|---|---|---|
| R20 desde el evento (proceso C, paso 6) | `NochePublicaServiceImpl.quitarEquipo` (A), llamado desde `ReasignacionServiceImpl.procesarEquipoNoOperativo` | `EventoEquipoNocheTest` (4 casos) y el recorrido 8 |
| Un equipo que volvió a estar operativo no cambia nada | Reservas: `ReasignacionServiceImpl.decidir` (0018, punto 7). Noches: `sigueNoOperativo` (0029) | Bloque "Evento atrasado" y recorrido 9 |
| §8: nunca se decide sin el dato | `sigueNoOperativo` sin `try` (0029, punto 2) | `siNoSePuedeSaberElEstadoNoSeQuitaYLaExcepcionSale`, `siNoSePuedeSaberElEstadoDelEquipoLaNocheNoCambiaYElEventoNoSeEntrega` |
| §8: el aviso se reintenta hasta un 2xx | `ReintentoEventosTarea` (sin cambios) | Recorridos 6 y 9 (líneas "sigue pendiente" y "entregado") |
| A.7: circuito con ventana de 10, 50 %, 30 s | `clientes.yml` (sin cambios) | `elCircuitoTieneLosValoresDeA7` y recorrido 10 |
| Cierre automático: un conflicto no es un error (0020, punto 6) | `CierreServiceImpl.cerrarAutomaticamente` | Los dos tests nuevos de `CierreServiceImplTest` |

## 11. Manejo de errores

| Caso | Qué pasa | HTTP | Log |
|---|---|---|---|
| Evento de un equipo que volvió a estar operativo | No se llama a `quitarEquipo` | 202 (si las reservas no fallaron) | INFO "El equipo N volvió a estar operativo: no se quita de sus noches" |
| Evento, y no se puede saber el estado del equipo al final | No se llama a `quitarEquipo` y la excepción sale | 503 `SERVICIO_NO_DISPONIBLE` (`ServicioNoDisponibleException`); 404 o 500 con otras excepciones | El de `ManejadorGlobalErrores` |
| Evento, una reserva falló y el equipo volvió | No se llama a `quitarEquipo`, pero la excepción de la reserva sale | 500 | WARN de la reserva, e INFO del equipo |
| Cierre automático con conflicto de versión | La reserva queda como la dejó el otro cambio; sigue con las demás | — (tarea programada) | INFO "La reserva N cambió mientras se cerraba automáticamente: …", sin stack trace |
| Cierre automático con otra falla | Igual que antes | — | WARN "No se pudo cerrar automáticamente la reserva N", con stack trace |
| Crear una reserva con ms-socios detenido | Igual que antes | 503 `SERVICIO_NO_DISPONIBLE` | "503 en /api/reservas: ms-socios no está disponible" |
| Lo mismo con el circuito abierto | No se llama a ms-socios | 503, en milisegundos | Lo mismo, después de "Circuito socios: CLOSED -> OPEN" |

Ejemplo del 503 del evento (el mismo ProblemDetail de commons que el resto):

```json
{ "type": "https://club-astronomico.local/errores/servicio-no-disponible", "title": "Servicio no disponible",
  "status": 503, "detail": "ms-equipamiento no está disponible",
  "instance": "/internal/eventos/equipos-no-operativos", "codigo": "SERVICIO_NO_DISPONIBLE" }
```

## 12. Seguridad

Sin cambios.
- El evento sigue exigiendo `ROLE_SERVICIO` (A.3).
- La consulta nueva a ms-equipamiento usa el token de servicio, como las demás llamadas internas de la reasignación.
- La línea del circuito no escribe datos de personas, solo el nombre del circuito y los estados.

## 13. Pruebas

### 13.1 Tests

Suite completa de ms-observaciones, el 10/11/2026: **1366 tests, 0 fallas, 0 errores** (`./mvnw test`). ms-equipamiento no cambió y no se volvió a correr.

Después de mergear develop con el !70 de D: 1379 tests, 0 fallas (los 13 nuevos son del !70).

| Qué | Tests |
|---|---|
| Parte 1: del evento al `quitarEquipo` real, con PostgreSQL | `EventoEquipoNocheTest`: `conDosEquiposLaNocheSigueProgramadaConLaMitadDelCupo` (16 → 8), `conElUltimoEquipoLaNochePasaACharla`, `unEventoAtrasadoDeUnEquipoReparadoNoCambiaLaNoche`, `siNoSePuedeSaberElEstadoDelEquipoLaNocheNoCambiaYElEventoNoSeEntrega` (503) |
| Parte 3: evento atrasado | `ReasignacionServiceImplTest`, bloque "Evento atrasado (decisión 0029)": `siElEquipoSigueSinEstarOperativoSeQuitaDeSusNoches` (FUERA_DE_SERVICIO y EN_MANTENIMIENTO), `siElEquipoVolvioNoSeQuitaDeSusNochesNiLanza`, `siNoSePuedeSaberElEstadoNoSeQuitaYLaExcepcionSale`, `elEstadoSeConsultaDespuesDeLasReservasYAntesDeQuitarEquipo`, `siUnaReservaFallaYElEquipoVolvioNoSeQuitaPeroLaExcepcionSale` |
| Parte 3: WARN del cierre | `CierreServiceImplTest`: `unConflictoDeVersionAlConfirmarEsInfoSinStackYSigueConLasDemas`, `unConflictoDeVersionAlGuardarTambienEsInfo`; el test de la falla verifica el WARN |
| Parte 2: línea del circuito | `ClientesHttpConfigTest`: `cadaCambioDeEstadoDelCircuitoSaleEnElLog` (las dos instancias), `unCircuitoQueNoEsDeLosClientesNoEscribe` |
| Tests que cambiaron de expectativa | `siNoSePuedeSaberElEstadoDelEquipoQuedaPendiente` (además, la excepción), `siElEquipoVolvioUnaActivaNoSeToca` (además, ninguna llamada a las noches), y `NochesSinTransaccionTest.quitarEquipoCorreSinTransaccionCuandoLlegaPorElEvento` de A (4.10) |

**Pruebas inversas.** Se rompió el código a propósito y se comprobó que al menos un test falla; después se restauró:

| Cambio a propósito | Falla |
|---|---|
| Llamar siempre a `quitarEquipo` | Los tests del equipo que volvió (servicio y `EventoEquipoNocheTest`) |
| Si no se sabe el estado, quitar igual | Los dos de "no se puede saber" |
| Consultar el equipo antes de las reservas | `elEstadoSeConsultaDespuesDeLasReservasYAntesDeQuitarEquipo` |
| Sacar el `catch` nuevo del cierre automático | Los dos del conflicto de versión (sale el WARN) |
| No suscribirse a los cambios de estado | `cadaCambioDeEstadoDelCircuitoSaleEnElLog` |
| Escribir para cualquier circuito | `unCircuitoQueNoEsDeLosClientesNoEscribe` |
| En el test de A, el equipo 3 OPERATIVO (como antes del cambio) | `quitarEquipoCorreSinTransaccionCuandoLlegaPorElEvento` |

### 13.2 Servicios internos detenidos (dominio §8)

Todos los nombres se verificaron contra el código el 10/11/2026.

| Se detiene | Pedido | Se espera (§8) | Cómo se verifica |
|---|---|---|---|
| ms-socios | Crear una reserva | 503, no se guarda | `ReservaServiceCrearTest.conMsSociosCaidoEs503YNoSeGuarda` (D); `docs/pruebas/proceso-a/02-manual/01-socios-detenido-503.yml` (D); recorrido 10 |
| ms-equipamiento | Crear una reserva | 503, no se guarda | `ReservaServiceCrearTest.conMsEquipamientoCaidoEs503YNoSeGuarda` (D) |
| ms-equipamiento | Cerrar una sesión (horas o daño) | 503, la reserva queda como estaba | `CierreSesionServiceTest.siMsEquipamientoNoRespondeALasHorasEs503YNoGuarda`, `CierreFlujoTest.siMsEquipamientoNoRespondeEs503YQuedaComoEstaba`, `CierreSesionPersistenciaTest.siMsEquipamientoNoRespondeLaReservaQuedaComoEstaba` |
| ms-socios | Cerrar con `asistio: false` | 503, queda como estaba | `CierreSesionServiceTest.siMsSociosNoRespondeEs503YNoGuarda`, `CierreConSociosClientRealTest.conAsistioFalseYMsSociosCaidoEs503YNoGuardaNada` |
| ms-socios | Cancelación tardía | 503, queda como estaba | `ReservaServiceCancelarTest.conMsSociosCaidoEs503YQuedaIgual` (D) |
| ms-socios | Reasignación (evento o reevaluación) | REACOMODO_PENDIENTE, sin aviso | `EventoEquipoFlujoTest.siMsSociosNoRespondeResponde202YLaReservaQuedaPendiente`, `ReasignacionPersistenciaTest.siMsSociosNoRespondeQuedaPendienteYReintentarLaResuelve`; de punta a punta, documento 10 de D (criterio 5) |
| ms-equipamiento | Reasignación | REACOMODO_PENDIENTE | `SelectorEquivalenteTest.siMsEquipamientoNoRespondeLaFallaSale`, `ReasignacionServiceImplTest.siNoSePuedeSaberElEstadoDelEquipoQuedaPendiente` |
| ms-equipamiento | Evento, al final (0029) | La noche no cambia; el evento no se entrega y se reintenta | `siNoSePuedeSaberElEstadoNoSeQuitaYLaExcepcionSale`, `EventoEquipoNocheTest.siNoSePuedeSaberElEstadoDelEquipoLaNocheNoCambiaYElEventoNoSeEntrega` |
| ms-equipamiento | Reevaluación horaria | Ese equipo se saltea; las demás siguen | `ReevaluacionServiceTest.siMsEquipamientoNoRespondePorUnEquipoNoReasignaYSigueConLosDemas`, `ReevaluacionTransaccionTest.conMsEquipamientoCaidoPorUnEquipoEsaReservaQuedaIgualYLasDemasSiguen` (D); `NochePublicaServiceRevisarEquiposTest.siUnEquipoNoRespondeEsaNocheNoCambiaYElSiguienteSeRevisa` (A) |
| ms-equipamiento | Crear una noche | 503, no se crea | `NocheServiceCrearTest.equipamientoCaidoEs503YNoGuarda`, `NocheFlujoTest.conEquipamientoCaidoNoSeCreaLaNoche` (A) |
| ms-observaciones | Reportar un daño | 201; el evento queda pendiente y se entrega al volver | `ReintentoEventosTareaTest.conMsObservacionesDetenidoSiguePendienteYSeEntregaAlVolver`; recorridos 6 y 9 |
| ms-socios | Muchas llamadas seguidas | El circuito se abre: 503 sin esperar | `elCircuitoTieneLosValoresDeA7`, `cadaCambioDeEstadoDelCircuitoSaleEnElLog`; recorrido 10 |
| Keycloak | Una llamada con token de servicio | 503 | `SociosClientImplTest.sinTokenDeServicioEsServicioNoDisponible`, `EquipamientoClientImplTest.sinTokenDeServicioEsServicioNoDisponible` (limitación en la sección 17) |

### 13.3 Corrida de la colección

Corrida completa del proceso C el 10/11/2026, desde cero (`down -v`), con esta rama y el perfil `demo`: fase A, recorrido 8, bloque de reservas, salto del reloj, fase B, `02-manual` y los dos recorridos de `06-manual-servicios-caidos`. **Todos los tests en verde.** Las horas son UTC del reloj real, las de los logs.

Antes hubo una primera corrida que se descartó, por un error de orden: se corrió la fase B antes del bloque de reservas (4.13). Por eso se agregó la guarda.

| Recorrido | Resultado | Evidencia fuera de Bruno |
|---|---|---|
| 8. R20 desde el evento | Noche con el principal y el refractor, cupo 4. Roto el refractor: PROGRAMADA, solo el 1, cupo 2. Roto el principal: CHARLA, cupo 2. Reparados los dos, la noche no cambió | ms-equipamiento: evento `dbd76a99…` (equipo 2) entregado a las 22:20:00, y `c0233d14…` (equipo 1) a las 22:22:00, los dos en el intento 1 |
| 4. Daño en un cierre, con la noche del recorrido 5 | Último pedido nuevo de `04-cierre/03-instructor`: la noche pasó sola a CHARLA, con el Dobson B y cupo 2. Ya no hace falta el pedido borrado | Evento `25c34d8d…` (equipo 4) entregado a las 22:26:00 en el intento 1 |
| 6. ms-observaciones detenido | La reserva pasó al equipo 4 | Evento `6ce24b89…`: "sigue pendiente" del intento 1 al 7 (22:36 a 22:42) y "entregado" en el 8 (22:43:01) |
| 9. Evento atrasado | Con ms-observaciones detenido, el Dobson A se rompió y se reparó. Al volver, la noche siguió **PROGRAMADA con el Dobson A**. Su limpieza la pasó a CHARLA | Evento `9c2f0554…`: "sigue pendiente (intento 1)" a las 23:00:02 y "entregado … intento 2" a las 23:01:00. ms-observaciones, 23:01:00.465: "El equipo 3 volvió a estar operativo: no se quita de sus noches" |
| 10. Circuito | Ver la tabla siguiente | "Circuito socios: CLOSED -> OPEN" a las 23:07:01.577 y "OPEN -> HALF_OPEN" a las 23:08:17.511 |

**Recorrido 10, pedido por pedido**, con los tiempos medidos dentro de ms-observaciones (del `POST "/api/reservas"` al `Completed` de `DispatcherServlet`):

| Hora | Situación | Respuesta | Tardó |
|---|---|---|---|
| 23:05:57 | Todo andando | 422 R8 | 1,6 s |
| 23:06:41 | ms-socios detenido | 503 | 7,8 s |
| 23:06:51 | ms-socios detenido | 503 | 7,5 s |
| 23:07:01 | ms-socios detenido; el circuito se abre a los 70 ms | 503 | 0,6 s |
| 23:07:04 | Circuito abierto | 503 | **61 ms** |
| 23:08:17 | ms-socios levantado, más de 30 s después de abrirse | 422 R8; el circuito pasa a HALF_OPEN | 4,6 s |

- **Lo que se vio:**
  - el circuito se abrió en el tercer pedido (4.7 decía "en el segundo o en el tercero");
  - con el circuito abierto, el 503 sale en milisegundos, sin llamar a ms-socios;
  - pasados los 30 s, la llamada siguiente lo pasa a HALF_OPEN y el pedido vuelve a responder 422.
- **Lo que no se vio:** el paso 4, el 503 rápido con ms-socios ya levantado. Cuando ms-socios estuvo `(healthy)`, los 30 s ya habían pasado: el pedido salió 422. No es una falla del circuito: es que ms-socios tarda más de 30 s en arrancar.
  - **Por qué no se puede ver con `stop` y `start`** (revisado el 15/11/2026, [documento 13](13-proceso-d.md)). Los 30 s corren desde que se abre el circuito, en el medio del tercer pedido. En ese tiempo tienen que entrar:
    - el pedido del paso 3 y escribir el `start`: unos segundos;
    - el arranque de ms-socios: Spring tardó 19 s en una medición de A ("Started SociosApplication in 19.095 seconds", con `restart`; [documento 05 de A](../a/05-socios-inasistencias.md), sección 13, fila 11), sin contar el arranque de la JVM;
    - el healthcheck: corre cada 10 s (`docker-compose.yml`, `interval: 10s` y `start_period: 60s`), así que `(healthy)` aparece hasta 10 s después de que el servicio ya responde.
  - **Resultado:** de 20 a 30 s solo desde el `start`, más lo que se tardó en llegar a él. En las dos corridas registradas pasaron más de 30 s: en esta, 76 s entre la apertura (23:07:01) y el pedido con ms-socios `(healthy)` (23:08:17); en la de D, también ([documento 14 de D](../d/14-verificacion-hito-3.md), paso 37c). Mirar el log de ms-socios en lugar de esperar `(healthy)` ahorra hasta 10 s, pero igual queda al límite y no se probó.
  - **Conclusión:** en la práctica el paso no se puede ver, y los Docs de `02-circuito` ya no lo prometen. Que el circuito abierto no llama a ms-socios lo muestra el paso 3: 61 ms contra los 7,5 s de un 503 con el circuito cerrado.
- **Diferencia con lo esperado: cada 503 con ms-socios detenido tardó unos 7,5 s, no 3,5 s.**
  - Las esperas del reintento suman 3,5 s; cada uno de los 4 intentos tardó cerca de 1 s más en fallar.
  - D midió después 9,5 y 12,2 s con el mismo pedido del proceso A ([documento 14 de D](../d/14-verificacion-hito-3.md), sección 4.3). Con las tres mediciones, el rango es **entre 7 y 13 s**, el que dicen hoy el README, la 0006 y los Docs de las colecciones.
  - **Hipótesis, sin comprobar:** con el contenedor detenido, el nombre `ms-socios` deja de existir en el DNS de Docker, y cada intento espera la resolución del nombre en vez de recibir un "conexión rechazada" inmediato.
  - **No cambia ninguna conclusión de 4.8:** si 3,5 s ya superaban los 3 s de ms-equipamiento, 7,5 s también.
- **"HALF_OPEN -> CLOSED" no apareció:** en HALF_OPEN el circuito decide con 10 llamadas (4.7), y después de ese pedido no se mandaron más.
  - **Cómo decide** (leído de `clientes.yml` y de Resilience4j 2.3.0; revisado el 15/11/2026). En HALF_OPEN deja pasar un número fijo de llamadas de prueba, `permitted-number-of-calls-in-half-open-state`. `clientes.yml` no lo fija, así que vale el defecto de Resilience4j, 10, y ningún test nuestro lo controla. Recién cuando terminan las 10 calcula la tasa de fallas: con menos del 50 % pasa a CLOSED, y si no, vuelve a OPEN.
  - **Por qué con el recorrido no alcanza:** un pedido que sale bien hace una sola llamada a ms-socios, y uno que falla hace cuatro, por los reintentos. El recorrido manda un solo pedido después de los 30 s, así que el circuito queda en HALF_OPEN esperando las otras nueve.
  - **Lo mismo explica lo que vio D** (documento 14 de D, paso 37c): en HALF_OPEN, un pedido con ms-socios todavía detenido sumó cuatro fallas, que no alcanzan para decidir, y el circuito no volvió a OPEN.
  - **Para verlo** habría que mandar "Con ms-socios andando: 422 R8" unas diez veces seguidas. No se probó.
- **Una observación de la 0027,** en el recorrido 4, a las 22:26:00.225: "La reserva 10 cambió mientras se buscaba un equivalente: queda como está". El evento y la reevaluación procesaron la misma reserva en el mismo segundo, y el evento respondió 202. Es el arreglo del documento 12 funcionando de punta a punta.
- **El paso opcional de los 3,7 s (4.8) no se hizo.**

**Cómo ejecutarlo:** la documentación de la colección (`opencollection.yml`, "Orden") y los Docs de `06-manual-servicios-caidos/01-evento-atrasado` y `02-circuito`.

**Prueba de la guarda de F21 (15/11/2026, [documento 13](13-proceso-d.md), parte 1).** En Bruno, el Runner sobre `06-manual-servicios-caidos/01-evento-atrasado`, con el `.env` de la colección de siempre (sin `EVENTO_ATRASADO` ni `OBSERVACIONES_DETENIDO`): **los cinco pedidos frenaron en su `before-request`**, cada uno con su mensaje ("Este pedido se corre a mano…"), y ninguno salió. Antes de la guarda, el Runner creaba la noche, la verificación daba verde y la limpieza la pasaba a CHARLA (documento 14 de D, paso 37b). El recorrido 9 completo, con las dos líneas nuevas del `.env`, no se volvió a correr.

### 13.4 Lo que NO se probó

- **Cierres con un servicio detenido, de punta a punta.** Solo con tests (13.2). Haría falta detener un contenedor en el medio de la fase B.
- **El paso 4 del recorrido 10:** con `stop` y `start` no se puede ver en la práctica (13.3). Tampoco "HALF_OPEN -> CLOSED": el recorrido manda una sola llamada en HALF_OPEN (13.3).
- **Keycloak caído.** Solo con tests de los clientes. Detenerlo en el demo afecta además el login de Bruno.
- **El evento con ms-socios detenido.** No se agregó recorrido: lo registró D en el documento 10 (4.8).
- **R20 con inscriptos y lista de espera desde el evento.** Lo cubre la colección del proceso D de A (4.4).
- **De dónde salen los 3,7 s del V9** (4.8): el paso opcional no se corrió.

## 14. Configuración

- **Dependencias:** ninguna nueva. `RegistryEventConsumer` es de `resilience4j-core`, que ya llega con `resilience4j-spring-boot3`.
- **Parámetros:** ninguno nuevo; `clientes.yml` no cambia.
- **Variables del `.env` de la colección** (solo para Bruno, no se sube):
  - `OBSERVACIONES_DETENIDO=si`, durante el recorrido 9, como en el 6;
  - `EVENTO_ATRASADO=si`, durante todo el recorrido 9 (agregada el 15/11/2026 por F21; [documento 13](13-proceso-d.md));
  - `CIRCUITO=si`, durante el recorrido 10.
- **Entorno de Bruno:** `instructor2Sub` (`88888888-8888-8888-8888-888888888888`, el `instructor2` del realm de A).
- **Comandos:** los bloques de los Docs de cada carpeta (`docker compose ... stop` y `start` de ms-observaciones y ms-socios). Para empezar de cero: `./scripts/build-all.sh` y `docker compose -f docker-compose.yml -f docker-compose.demo.yml down -v`.

## 15. Integración con el resto

**Ofrece:**
- la 0029: el evento no aplica R20 a un equipo que ya volvió;
- la línea del circuito en el log, para la defensa;
- la tabla de §8 (13.2), que cita tests de las cuatro;
- la colección del proceso C con R20.

**Usa, sin modificarlo:**
- `NochePublicaService.quitarEquipo` (A.6, de A), por su interfaz;
- `POST /api/noches` y `GET /api/noches/{id}` (A.5, de A);
- `EquipamientoClient.obtenerEquipo` (mío);
- el perfil `demo` (D) y WireMock (C).

**Un archivo de otra integrante cambia:** `NochesSinTransaccionTest` (A), autorizado por la autora y anotado en la 0029. A lo revisa en el MR.

**No le corresponde:**
- R20 en sí, la lista de espera y la revisión de noches (A);
- la reevaluación y `docs/procesos/proceso-c.md` (D);
- los clientes de C y sus reintentos contra WireMock (C).

## 16. Relación con el enunciado

- **Resiliencia demostrable:**
  - el circuit breaker se ve en el log, corta en milisegundos y se recupera solo;
  - con un servicio detenido, la respuesta es 503 coherente y no se guarda nada a medias;
  - el aviso de un equipo roto se reintenta hasta que llega.
- **Consistencia eventual sin efectos falsos:** un aviso que llega tarde no saca de una noche a un equipo que ya está reparado.
- **Dominio §8, caso por caso:** la tabla 13.2 dice qué prueba cada fila.
- **R20 de punta a punta:** desde un daño directo (recorrido 8) y desde un cierre con daño (recorrido 4).

## 17. Limitaciones y pendientes

### 17.1 Para A (Trinidad Sivoff)

- **Revisar el cambio en `NochesSinTransaccionTest`** (4.10 y 0029, Consecuencias): un `@MockitoSpyBean` y el equipo 3 FUERA_DE_SERVICIO en un solo test. Lo que prueba no cambia. Si A prefiere otra forma, se cambia en este MR.
- **La 0028 y su documento 12:**
  - lo que la 0028, Consecuencias, dejó "para hablar con B" (el evento atrasado) queda resuelto por la 0029;
  - del documento 12, sección 17, quedan resueltos el "Evento atrasado" y "ningún test llega por el evento hasta el `quitarEquipo` real" (`EventoEquipoNocheTest`);
  - si A lo quiere anotar en sus documentos, es en un MR suyo: no los toqué.
- **Revisar la 0029** como revisora, por R20.

### 17.2 Para D

- **`docs/procesos/proceso-c.md`** (de D, B revisa) describe dos cosas que cambian:
  - **2.4, el párrafo que empieza "Al terminar todas las reservas, `NochePublicaService.quitarEquipo(equipoId)`"**, que termina con "Se llama siempre, aunque la decisión haya sido `NO_TOCAR`": desde la 0029, `quitarEquipo` se llama solo si el equipo sigue no operativo. Si no se puede saber, la excepción sale y el evento responde 5xx;
  - **2.7, el párrafo "Una limitación conocida, compartida entre A y B"** (`procesarEquipoNoOperativo` llama a `quitarEquipo` aunque el equipo haya vuelto): queda resuelta por la 0029;
  - **3.2, la viñeta "si el manual se guarda entre la relectura y el commit del automático…"**, que dice "lo atrapa su `catch` (WARN)", **y el párrafo "Hoy ese conflicto de versión en el automático sale como WARN con stack trace…"**: ahora sale como INFO, sin stack trace: "La reserva N cambió mientras se cerraba automáticamente: …".
  - Revisado contra la versión de `proceso-c.md` del MR !70 de D, que cambió la viñeta de la reevaluación en 2.3. Esa viñeta no hay que cambiarla por la 0029: el caso nuevo ya entra en su segundo WARN (siguiente punto).
- **Un caso nuevo en la reevaluación** (0029, Consecuencias): si ms-equipamiento falla justo en la consulta del final, `procesarEquipoNoOperativo` lanza. Desde el MR !70, `revisarEquipos` escribe para ese caso el WARN "No se pudieron procesar todas las reservas del equipo N: se vuelve a intentar en la pasada siguiente". La pasada siguiente lo repite. D revisa la 0029 por esto.
  - **Actualizado con el MR !79 de D ([documento 15 de D](../d/15-reevaluacion-pasos.md)):** el WARN nuevo es "No se terminó de procesar el equipo N: lo que ya se guardó queda así, y sus reservas activas y sus noches se vuelven a revisar en las pasadas siguientes", porque el viejo no valía en dos de sus tres causas. La pasada siguiente vuelve a llamar a `procesarEquipoNoOperativo` solo si al equipo le queda una reserva CONFIRMADA o CONDICIONAL; si no, R20 llega por la revisión de equipos de las noches o por el evento (0029, Consecuencias).
- **Resuelto en el MR !70 de D: el texto del WARN de la reevaluación** (sugerencia de la 0027 y del documento 12, sección 17). Ahora `revisarEquipos` separa las dos fallas, con un WARN para cada una.
- **README (de D):** al agregar la sección de la colección del proceso C (documento 08, sección 17), sumar el recorrido 8 y la carpeta manual `06-manual-servicios-caidos`, que detiene ms-observaciones y ms-socios.

### 17.3 Para C

- **Los 3,7 s del V9:** el paso opcional no se hizo, así que la hipótesis (reintentos de `horizons` y `openmeteo` contra WireMock, 4.8) **sigue sin confirmar.** No se le pasa nada a C hasta comprobarlo.

### 17.4 Limitaciones conocidas

- **Keycloak caído abre el circuito de ms-socios o ms-equipamiento** (4.7).
  - **Qué pasa:** el token de servicio se pide adentro del `@CircuitBreaker` (`TokenInterceptor`). Si Keycloak no responde y el token guardado venció, cada falla cuenta como falla del servicio. Con el circuito abierto, también se rechazan las consultas con el token de la persona.
  - **Por qué no se cambió:** sin Keycloak nadie puede iniciar sesión, y cortar rápido evita insistir. Ignorar esa excepción en el circuito haría esperar 15,5 s por llamada con Keycloak colgado, y amplía la lectura de A.7 de la 0006.
- **El evento de un equipo roto no se entrega mientras ms-socios está detenido** (4.8). Explicado para el oral:
  - **En ms-equipamiento:** la tarea manda el evento cada minuto y espera 3 s. No llega el 202 a tiempo, así que lo deja pendiente ("sigue pendiente, intento K") y lo vuelve a mandar al minuto siguiente.
  - **En ms-observaciones:** el evento sí se procesa. Por cada reserva, la consulta a ms-socios falla después de los reintentos: 3,5 s solo de esperas, y entre 7 y 13 s medidos en el demo (13.3). La reserva queda en REACOMODO_PENDIENTE, sin aviso, y el evento respondería 202, pero tarde: ms-equipamiento ya cortó.
  - **Por qué el resultado final es correcto:** es lo que pide el dominio §8. No se confirma sin validar y no se cancela por falta de datos: la reserva queda pendiente. Cuando ms-socios vuelve, el evento se entrega y la reasignación termina. Mientras tanto, la reevaluación de D retoma las pendientes.
  - **Por qué repetirlo es seguro:** el reproceso es idempotente. Las reservas ya reasignadas no están más en ese equipo y las canceladas no son activas. Una pendiente se vuelve a intentar. Las noches tampoco cambian dos veces: el equipo ya no está o la noche ya no está PROGRAMADA. Y desde la 0029, si el equipo volvió, no se toca la noche.
  - **Por qué no se cambió:** los tres ajustes posibles (4.8) cambian un contrato del Anexo A, el A.3 o el A.7, y eso va en un MR del equipo con las consumidoras como revisoras (reglas del equipo, regla 2). Lo que se gana es menos trabajo repetido y menos WARN; el resultado ya es el correcto.
  - **Propuesta para el equipo: el ajuste b.** Que el evento responda 202 al recibirlo y procese en otro hilo. Es el único que sirve para cualquier cantidad de reservas.
    - **Costo:** cambia A.3 ("202 después de procesar") y se pierde el 5xx como señal de reintento. Quedarían solo la reevaluación de D y la revisión de noches de A como red de seguridad.
    - Iría en un MR propio, con la revisión de las cuatro.
- **Cada 503 con ms-socios detenido tardó unos 7,5 s en el demo** (13.3), y entre 9,5 y 12,2 s en las mediciones de D: entre 7 y 13 s. La hipótesis del DNS de Docker no se comprobó. No cambia el comportamiento, solo el tiempo.
- **El paso 4 del recorrido 10 depende de que ms-socios arranque en menos de 30 s,** y con `stop` y `start` eso no pasa en la práctica (13.3). Se podría ver deteniendo ms-socios con `pause` en vez de `stop`, pero entonces las llamadas esperan el tiempo de espera completo y no fallan enseguida. No lo cambié ni lo probé.
- **Cierres con un servicio detenido:** probados solo con tests (13.4).

### 17.6 Resuelto: `CierreProperties` sin validar

- **Lo marcó D en el MR !70** (documento 12 de D, sección 17).
- **El hueco:** `CierreProperties` lee `reservas.cierre-automatico-horas` con un `int`, sin `@Validated`. Si falta la clave, vale 0.
- **La consecuencia:** una reserva se podría cerrar a mano solo hasta su fin, y se cerraría sola apenas termina (decisión 0015, punto 10). Hoy no pasa, porque la clave está en `reservas.yml` (24); el problema aparece si alguien la borra o la escribe mal.
- **El arreglo propuesto:** el mismo que hizo D con `ReservasProperties` (`@Validated` y `@NotNull Integer`), con su test.
- **No se arregló en esta rama:** queda para una tarea mía aparte.
- **Resuelto en el [documento 14](14-validaciones-swagger.md) (KAN-33 y KAN-34):** `@Validated` y `@NotNull Integer`. Sin la clave, ms-observaciones no arranca y el mensaje nombra `cierreAutomaticoHoras` (`CierrePropertiesTest`).

### 17.5 Riesgos de la colección

- **Los recorridos 9 y 10 son manuales y detienen contenedores:** si se corren con Run, las guardas los frenan.
  - **Corregido el 15/11/2026 (F21 del documento 14 de D; [documento 13](13-proceso-d.md), parte 1):** en el recorrido 9 no era cierto. Solo el daño y la reparación tenían guarda: el Runner creaba la noche, la verificación daba verde sin daño ni reparación y la limpieza pasaba la noche a CHARLA, que deja la franja tomada para el instructor (R18). Ahora la noche, la verificación y la limpieza piden además `EVENTO_ATRASADO=si` en el `.env`, que se agrega a mano al empezar el recorrido y se borra al terminar. En el recorrido 10, los dos pedidos sin guarda solo consultan: con ms-socios andando dan 422 R8 y no crean nada.
- **El recorrido 10 tiene que ir al final:** deja el circuito en HALF_OPEN y ms-socios recién arrancado.
- **La guarda de 4.13 cubre un solo error de orden.** Correr una carpeta de la fase B antes de tiempo sigue siendo posible en las demás, pero esas no crean datos que llenen un cupo.
- **Siguen valiendo los riesgos del documento 08, sección 17:**
  - los ids viven en variables de ejecución;
  - se puede correr una sola vez por base;
  - las esperas son fijas, de 90 s.
