# Contrato de las interfaces de ms-observaciones

Archivo de D (plan 2.6). Cada interfaz tiene su proveedora, que la implementa, y sus consumidoras, que la usan:

| Interfaz | Proveedora | Consumidoras |
|---|---|---|
| `EvaluadorFactibilidad` | C | D, A |
| `SociosClient` | A | D, B |
| `NocheConsultas` | A | D, B |
| `NochePublicaService` | A | D, B |
| `EquipamientoClient` | B | D, A, B |
| `ReasignacionService` | B | D |
| `CierreService` | B | D |
| `ReservaConsultas` | D | A, B |
| `ReservaComandos` | D | B |
| `AvisoService` | D | A, B, D |

Copia del **Anexo A.6** del plan v2. Tiene que coincidir con él: un cambio acá es un cambio del Anexo A, va por MR con las consumidoras como revisoras (plan 6.4). Lo que no está en A.6 va en "Adiciones (decisión 0005)", al final. Las interfaces, los tipos y los fakes los creó D en el esqueleto (plan 2.5); al fusionarse ese MR, cada uno es de su dueña, que lo conserva tal como está acá. `PerfilFakeTest` y `ArranqueTest` comprueban que cada interfaz tiene un solo bean.

---

## Interfaces (Anexo A.6)

```java
// C — factibilidad
public interface EvaluadorFactibilidad {
    ResultadoEvaluacion evaluar(ContextoEvaluacion contexto);        // cielo + clima
    ResultadoEvaluacion evaluarCielo(ContextoEvaluacion contexto);   // R8–R10
    ResultadoEvaluacion evaluarClima(ContextoEvaluacion contexto);   // R11 (usado por R19)
}
public record ContextoEvaluacion(Long objetoId, Long sitioId, FranjaHoraria franja,
                                 double umbralVientoKmh) {}          // objetoId null en R19
public record ResultadoEvaluacion(Veredicto veredicto, String regla, String codigo, String motivo,
                                  List<Advertencia> advertencias, boolean cieloVerificado,
                                  boolean climaVerificado, Instant evaluadoEn) {}
// regla y codigo: los de A.4 ("R8", "R8_ALTURA_MINIMA"); null si no hay rechazo.
// Cada ReglaFactibilidad devuelve un ResultadoRegla (OK, ADVERTENCIA, RECHAZO) con su motivo.
```

| Veredicto | Resultado en el proceso A |
|---|---|
| `FACTIBLE` | CONFIRMADA, con las advertencias que vengan |
| `CLIMA_FUERA_DE_ALCANCE` | CONDICIONAL |
| `CLIMA_SIN_VERIFICAR` | CONDICIONAL con CLIMA_SIN_VERIFICAR |
| `CIELO_SIN_VERIFICAR` | CONDICIONAL con CIELO_SIN_VERIFICAR |
| `NO_FACTIBLE` | 422 con la `regla` y el `codigo` del resultado |

Si se cumplen varias situaciones, el veredicto sigue esta precedencia: `NO_FACTIBLE` > `CIELO_SIN_VERIFICAR` > `CLIMA_SIN_VERIFICAR` > `CLIMA_FUERA_DE_ALCANCE` > `FACTIBLE`. La lista `advertencias` lleva todas las que correspondan, y `cieloVerificado` y `climaVerificado` dicen qué parte se pudo evaluar.

```java
// A — socios y noches
public interface SociosClient {
    Elegibilidad consultarElegibilidad(String socioId, TipoHabilitacion habilitacion);
    void registrarInasistencia(String socioId, Long reservaId, Instant fecha, MotivoInasistencia motivo);
}
public interface NocheConsultas {                     // solo repositorio
    boolean equipoComprometido(Long equipoId, FranjaHoraria franja);   // noche PROGRAMADA que usa el equipo
    boolean instructorComprometido(String instructorSub, FranjaHoraria franja);
}
public interface NochePublicaService {
    void quitarEquipo(Long equipoId);                 // R20, en noches PROGRAMADAS futuras
    void evaluarNochesProximas();                     // R19
    void finalizarNochesTerminadas();
}

// B — equipamiento, cierre y reasignación
public interface EquipamientoClient {
    Equipo obtenerEquipo(Long id);
    List<Equipo> buscarOperativos(TipoEquipo tipo, Aptitud aptitud);
    void registrarHoras(Long equipoId, Long reservaId, double horas);
    void reportarDanio(Long equipoId, Long reservaId, String reportadoPor, String descripcion);
}
public interface ReasignacionService {
    void procesarEquipoNoOperativo(Long equipoId);    // idempotente
    void reintentar(Reserva reserva);                 // REACOMODO_PENDIENTE desde la reevaluación
}
public interface CierreService {
    void cerrarAutomaticamente(Instant ahora);        // FINALIZADA con indicador, 24 h después del turno
}

// D — reservas y avisos
public interface ReservaConsultas {                   // solo repositorio; "activa" = CONFIRMADA, CONDICIONAL o REACOMODO_PENDIENTE
    boolean equipoTieneReservaActiva(Long equipoId, FranjaHoraria franja, Long excluirReservaId); // null si no hay que excluir
    List<Reserva> futurasActivasDeEquipo(Long equipoId);
    List<Reserva> pendientesDeCierre(Instant finAnteriorA);   // CONFIRMADA o CONDICIONAL con fin < finAnteriorA
}
public interface ReservaComandos {                    // solo repositorio
    Reserva guardar(Reserva reserva);
}
public interface AvisoService {
    void avisarSocio(Reserva reserva, String mensaje);
    void avisarVisitante(Inscripcion inscripcion, String mensaje);
}
```

Métodos de la entidad `Reserva` (State, dueña D). Nadie cambia el estado a mano; cada método delega en el `EstadoReserva` actual y lanza el 409 `TRANSICION_INVALIDA` si no corresponde. Implementados en la tarea 2 de D; lo que A.6 no define (estado inicial, operaciones y motivos aceptados en cada estado) está en "Adiciones (decisión 0008)", al final.

```java
void confirmar(ResultadoEvaluacion evaluacion);          // desde CONDICIONAL, o desde CONFIRMADA/CONDICIONAL al modificar
void dejarCondicional(ResultadoEvaluacion evaluacion);   // al crear, o desde CONFIRMADA/CONDICIONAL al modificar
void modificar(Long equipoId, Long objetoId, Long sitioId, FranjaHoraria franja); // solo CONFIRMADA o CONDICIONAL
void registrarEvaluacion(ResultadoEvaluacion evaluacion);   // sin cambiar estado
void pasarAReacomodo();                                     // guarda el estado anterior
void reasignar(Long nuevoEquipoId);                         // vuelve al estado anterior
void cancelar(MotivoCancelacion motivo);
void finalizar(boolean asistio, double horasUso);
void finalizarAutomaticamente();                            // cierre automático
```

Tipos compartidos dentro de ms-observaciones (para que no se declaren dos veces):

| Tipo | Paquete | Dueña |
|---|---|---|
| `Elegibilidad` (mismos campos que `ElegibilidadDTO` de A.3), `TipoHabilitacion`, `CategoriaSocio`, `MotivoInasistencia` | `cliente/socios` | A |
| `Equipo` (mismos campos que `EquipoDTO` de A.3), `TipoEquipo`, `Aptitud`, `EstadoEquipo` | `cliente/equipamiento` | B |
| `Veredicto`, `Advertencia`, `ResultadoEvaluacion`, `ContextoEvaluacion`, `ResultadoRegla`, `CategoriaObservacion`, `FuenteObjeto` | `factibilidad` y `catalogo` | C |
| `EstadoReserva`, `EstadoReservaState` y sus clases, `MotivoCancelacion` | `reserva` | D |
| `EstadoNoche`, `EstadoInscripcion` | `noche` | A |

Las clientes (`SociosClient`, `EquipamientoClient`) lanzan `ServicioNoDisponibleException` (503) si el otro servicio no responde. Cada llamadora decide según la sección 8 del dominio v4: 503 al reservar, último estado conocido en la reevaluación, REACOMODO_PENDIENTE y reintento en la reasignación.

---

## Adiciones (decisión 0005)

No forman parte de A.6. Las agregó D en el esqueleto y están registradas en `docs/decisiones/0005-esqueleto-ms-observaciones.md` (estado: aceptada, MR !8).

### Tipos que pide A.6 sin definirlos

`Elegibilidad` y `Equipo` tienen los campos de los DTO de A.3, en el mismo orden; las fechas son `Instant`, los decimales `double` y los enteros `int`:

```java
public record Elegibilidad(String socioId, boolean activo, boolean cuotaAlDia, Instant suspendidoHasta,
                           boolean habilitado, CategoriaSocio categoria, int cupoSemanal) {}
public record Equipo(Long id, String nombre, TipoEquipo tipo, EstadoEquipo estado, Aptitud aptitud,
                     TipoHabilitacion habilitacionRequerida, double umbralVientoKmh, double horasUso,
                     double horasMantenimiento) {}
```

Los tipos de C se reparten así (punto 7): `Veredicto`, `Advertencia`, `ResultadoRegla`, `ResultadoEvaluacion` y `ContextoEvaluacion` en `factibilidad`; `CategoriaObservacion` y `FuenteObjeto` en `catalogo`.

### Avisos (punto 5)

```java
@Embeddable
public record Aviso(String mensaje, Instant fecha) {}    // paquete aviso (D)

// Reserva (D) e Inscripcion (A) tienen los dos:
void registrarAviso(Aviso aviso);   // reemplaza el último aviso; rechaza null
Aviso getUltimoAviso();
```

- `Aviso` es el `ultimoAviso: { mensaje, fecha }` de `ReservaDTO` e `InscripcionDTO` (A.5).
- `AvisoService` **registra el último aviso en la entidad y en el log, y no guarda en la base**: quien llama guarda la entidad en su propia transacción. Depende solo del `Clock` (la `fecha` es la de ese reloj).
- `Reserva` ya es la entidad completa (tarea 2 de D) y conserva estos dos métodos sin cambios; el aviso se guarda en las columnas `aviso_mensaje` y `aviso_fecha` de la tabla `reserva`. `Inscripcion` también es una entidad completa (tarea A.2 de A), con `id`, `nocheId`, `visitanteSub`, `estado`, `orden` y `ultimoAviso`, y conserva estos dos métodos sin cambios; el aviso se guarda en las columnas `aviso_mensaje` y `aviso_fecha` de la tabla `inscripcion`. Se crea con `Inscripcion.confirmada(...)` o `Inscripcion.enEspera(...)`.
- La línea del log de `avisarSocio` dice el socio y el id de la reserva: `Aviso al socio <sub> sobre la reserva <id>: <mensaje>` (el id es `null` si se avisa antes de guardar una reserva nueva). La de `avisarVisitante` dice el visitante, el id de la inscripción y la noche: `Aviso al visitante <sub> sobre la inscripción <id> de la noche <nocheId>: <mensaje>`.

### Perfiles y fakes (puntos 6 y 10)

- Cada interfaz tiene un fake con `@Profile("fake")`; la implementación real lleva `@Profile("!fake")`, y su dueña borra el fake en el mismo MR. `AvisoService` no tiene fake: su implementación (`AvisoServiceImpl`) existe con y sin el perfil.
- **Modificado por la decisión 0008, punto 2:** `ReservaConsultas` y `ReservaComandos` tampoco tienen fake. `FakeReservaConsultas` y `FakeReservaComandos` se borraron, y `ReservaConsultasImpl` y `ReservaComandosImpl` no llevan `@Profile`: existen con y sin el perfil `fake`, porque dependen solo de PostgreSQL (y la de consultas, del `Clock`). Con el perfil `fake`, A y B reciben la implementación real.
- Qué devuelve cada fake mientras exista:

| Fake | Comportamiento |
|---|---|
| `FakeEvaluadorFactibilidad` | Siempre `FACTIBLE`, sin advertencias, con cielo y clima verificados y `evaluadoEn` del `Clock` |
| `FakeSociosClient` | Los seis socios de la sección 2.8 del plan, con los cupos 1, 2 y 4 de A.7; `socio.suspendido`, suspendido hasta ahora + 30 días. `habilitado` es `true` si no se pide habilitación o si el socio la tiene (AVANZADA incluye a BASICA). Cualquier otro `sub` lanza `SocioNoEncontradoException` (`SOCIO_NO_ENCONTRADO`) en los dos métodos. `registrarInasistencia` escribe en el log solo si el socio existe |
| `FakeEquipamientoClient` | Los cinco equipos de 2.8, OPERATIVOS y con `horasUso` 0. `buscarOperativos` filtra como A.3 (PLANETARIA o CIELO_PROFUNDO también devuelven los AMBAS; ordenados por `id`; un parámetro `null` no filtra). Un equipo desconocido lanza `RecursoNoEncontradoException` (`EQUIPO_NO_ENCONTRADO`). `registrarHoras` y `reportarDanio` solo escriben en el log |
| `FakeNocheConsultas` | `false` |
| `FakeNochePublicaService` | Solo escribe en el log, con el prefijo `[fake]` |

**Pregunta para A, ya respondida** (punto 6): A.4 dice que un 404 de ms-socios para un SOCIO termina en 422 `R1_SOCIO_NO_HABILITADO`, pero no dice si lo traduce `SociosClient` o quien lo llama. El fake no lo traduce. La decisión 0013, punto 5, responde que lo traduce quien llama: ver "Adiciones (decisión 0013)".

### Ping (punto 3)

`GET /api/reservas/ping`, cualquier usuario autenticado (A.5):

```json
{ "servicio": "ms-observaciones", "usuario": "22222222-2222-2222-2222-222222222222" }
```

`usuario` es el `sub` del token. Mismo formato que `GET /api/equipos/ping` (decisión 0003, punto 5).

---

## Adiciones (decisión 0008)

No forman parte de A.6: completan cómo se comportan la entidad `Reserva` y `ReservaConsultas`. Están registradas en `docs/decisiones/0008-reserva-state.md` (estado: aceptada, MR !13). Las firmas de A.6 no cambian.

### Reserva

```java
// Nace CONDICIONAL, sin advertencias ni evaluación (punto 1). Quien la crea llama enseguida a confirmar o dejarCondicional.
public Reserva(String socioId, CategoriaSocio categoriaSocio, Long equipoId, Long objetoId, Long sitioId,
               FranjaHoraria franja, Instant creadaEn);   // creadaEn: del Clock de quien la crea

FranjaHoraria getFranja();                 // arma la FranjaHoraria con las columnas inicio y fin
EstadoReserva getEstado();                 // para consultarlo; no hay setter
Set<Advertencia> getAdvertencias();        // copia que no se puede modificar, en el orden del enum
UltimaEvaluacion getUltimaEvaluacion();    // el ultimaEvaluacion de ReservaDTO (A.5)

@Embeddable
public record UltimaEvaluacion(Veredicto veredicto, String regla, String codigo, String motivo, Instant evaluadoEn) {}
```

Además tiene un getter por cada campo del `ReservaDTO` (A.5) y `getEstadoAnterior()`. No tiene setters.

Operaciones aceptadas en cada estado. Todo lo que no figura lanza `ConflictoException` con `codigo` `TRANSICION_INVALIDA` (409) y la reserva queda como estaba:

| Operación (A.6) | CONFIRMADA | CONDICIONAL | REACOMODO_PENDIENTE | CANCELADA | FINALIZADA |
|---|---|---|---|---|---|
| `confirmar(evaluacion)` | → CONFIRMADA | → CONFIRMADA | 409 | 409 | 409 |
| `dejarCondicional(evaluacion)` | → CONDICIONAL (solo al modificar) | → CONDICIONAL | 409 | 409 | 409 |
| `modificar(...)` | sigue igual | sigue igual | 409 | 409 | 409 |
| `registrarEvaluacion(evaluacion)` | sigue igual | sigue igual | 409 | 409 | 409 |
| `pasarAReacomodo()` | → REACOMODO_PENDIENTE | → REACOMODO_PENDIENTE | 409 | 409 | 409 |
| `reasignar(nuevoEquipoId)` | 409 | 409 | → estado anterior | 409 | 409 |
| `cancelar(motivo)` | `SOCIO`, `CLIMA` | `SOCIO`, `CLIMA`, `NO_VIABLE` | `SOCIO`, `EQUIPO_NO_DISPONIBLE` | 409 | 409 |
| `finalizar(asistio, horasUso)` | → FINALIZADA | → FINALIZADA | 409 | 409 | 409 |
| `finalizarAutomaticamente()` | → FINALIZADA | → FINALIZADA | 409 | 409 | 409 |

- `confirmar`, `dejarCondicional` y `registrarEvaluacion` guardan la evaluación como última y **reemplazan** el conjunto de advertencias por el que trae (punto 8).
- La reevaluación nunca llama a `dejarCondicional` sobre una CONFIRMADA; la entidad no lo puede distinguir de una modificación, así que el control queda a cargo de quien llama (punto 6).
- `finalizar(false, horas)` guarda `horasUso = null` (punto 7). `finalizarAutomaticamente()` deja `asistio` y `horasUso` en `null` y `cierreAutomatico` en `true`.
- Sin equivalente, B llama a `pasarAReacomodo()` y después a `cancelar(EQUIPO_NO_DISPONIBLE)` en la misma transacción (punto 5). Una reserva que ya está en REACOMODO_PENDIENTE no se vuelve a pasar a reacomodo: B mira `getEstado()` antes (punto 9).
- Los plazos de R13 y R15 no los controla la entidad: los controla con el `Clock` el servicio que llama.

### ReservaConsultas

| Método | Qué devuelve |
|---|---|
| `equipoTieneReservaActiva(equipoId, franja, excluirReservaId)` | `true` si hay una reserva CONFIRMADA, CONDICIONAL o REACOMODO_PENDIENTE de ese equipo con `inicio < franja.fin` y `franja.inicio < fin` (semiabierta: los turnos contiguos no chocan), sin contar `excluirReservaId` si no es `null` |
| `futurasActivasDeEquipo(equipoId)` | Las activas de ese equipo con `inicio > ahora` (del `Clock`), incluidas las que ya están en REACOMODO_PENDIENTE, ordenadas por `inicio` y después por `id` (punto 3) |
| `pendientesDeCierre(finAnteriorA)` | Las CONFIRMADA o CONDICIONAL con `fin < finAnteriorA`, estricto, ordenadas por `fin` y después por `id`. Con `finAnteriorA = ahora - 24 h`, una que terminó exactamente hace 24 h todavía no aparece (punto 4) |

---

## Adiciones (decisión 0013)

No forman parte de A.6, y sus firmas no cambian. Están registradas en `docs/decisiones/0013-proceso-a-reservas.md` (estado: aceptada por A, puntos 1 y 5, y C, punto 2; B la revisa en el MR).

### Reserva (punto 3)

```java
void verificarModificable();   // pregunta lo mismo que modificar, sin cambiar ningún dato
```

Pasa en CONFIRMADA y CONDICIONAL. En los demás estados lanza `ConflictoException` con `codigo` `TRANSICION_INVALIDA` (409). Existe porque, al modificar, las llamadas remotas van antes de tocar la entidad y el 409 tiene que salir antes que ellas. El orden al modificar es: 404, 403, 409, R15 sobre el inicio actual, R13 sobre el turno nuevo y, después, igual que al crear desde R17.

### Dependencia nueva en el grafo: reservas y catálogo (punto 2)

`ReservaService` usa `CatalogoService.buscarObjeto(id)` y `buscarSitio(id)`, de C, para la categoría que necesita R5 y para los 404 `OBJETO_NO_ENCONTRADO` y `SITIO_NO_ENCONTRADO`. Van después de R17 y antes de la llamada a ms-equipamiento. Cambiar esas dos firmas pasa a afectar a D.

### `SociosClient` y `NocheConsultas` (puntos 1 y 5)

- `ReservaService` los recibe con `@Lazy` porque hoy solo tienen fake. Sin el perfil `fake`, un pedido que llegue a esas llamadas responde 500. Acordado con A: integra `SociosClient` y `NocheConsultas` en MR separados, `NocheConsultas` antes del Hito 1, y quita cada `@Lazy` en el suyo, con D como revisora.
- El 404 de ms-socios lo traduce `ReservaService` a 422 `R1_SOCIO_NO_HABILITADO`. Acordado con A: `SociosClientImpl` lanza `SocioNoEncontradoException`, sin reintentar, con `codigo` `SOCIO_NO_ENCONTRADO`. Hereda de `RecursoNoEncontradoException`, que es lo que atrapa `ReservaService`, y se lanza afuera de `SociosHttp`, el bean con `@Retry` y `@CircuitBreaker`. Si ms-socios no responde, sigue siendo `ServicioNoDisponibleException` (503).

**Modificado por la decisión 0021:** `SociosClient` ya tiene implementación real (`SociosClientImpl`, `@Profile("!fake")`), y `ReservaService` la recibe sin `@Lazy`.

---

## Adiciones (decisión 0014)

No forman parte de A.6, y sus firmas no cambian. Están registradas en `docs/decisiones/0014-consulta-y-cancelacion-reservas.md` (estado: aceptada; el punto 5 lo aceptó A).

### Reserva (punto 1)

```java
void verificarCancelable(MotivoCancelacion motivo);   // pregunta lo mismo que cancelar, sin cambiar ningún dato
```

Pasa con los motivos que `cancelar` acepta en cada estado (tabla de "Adiciones (decisión 0008)"). En los demás casos lanza `ConflictoException` con `codigo` `TRANSICION_INVALIDA` (409). Existe porque, al cancelar, la llamada a ms-socios va antes de tocar la entidad y el 409 tiene que salir antes que ella. El orden al cancelar es: 404, 403, 409, plazo de R15, inasistencia si corresponde y cambio local.

### `SociosClient.registrarInasistencia` (punto 5)

- Ante un 404, el `SociosClient` real lanza `SocioNoEncontradoException`, sin reintentar y afuera de `SociosHttp`, igual que `consultarElegibilidad` (decisión 0013, punto 5). La excepción ya existe en `cliente/socios`, creada en el MR !22 (D, con el OK de A), y A la reutiliza en el cliente real. `FakeSociosClient` ya la lanza en los dos métodos.
- `ReservaService` no lo traduce: la respuesta es 404 `SOCIO_NO_ENCONTRADO` y la reserva queda como estaba. La traducción a 422 `R1_SOCIO_NO_HABILITADO` vale solo para `consultarElegibilidad`.
- Si ms-socios no responde, sigue siendo `ServicioNoDisponibleException` (503).

---

## Adiciones (decisión 0015)

No forman parte de A.6, y sus firmas no cambian. Están registradas en `docs/decisiones/0015-cierre-sesion.md` (estado: aceptada, MR !24).

### ReservaConsultas (punto 1)

```java
Optional<Reserva> buscarPorId(Long id);   // vacío si no existe; quien llama responde el 404 RESERVA_NO_ENCONTRADA
```

### CierreService (puntos 3 y 11)

- `FakeCierreService` se borró. `CierreServiceImpl` no lleva `@Profile`: existe con y sin el perfil `fake`, porque depende solo de `ReservaConsultas`, `ReservaComandos`, un parámetro y el `TransactionTemplate` de Spring. Con el perfil `fake`, D recibe la implementación real.
- `cerrarAutomaticamente(ahora)` usa el `ahora` que recibe, y cierra las de `pendientesDeCierre(ahora - reservas.cierre-automatico-horas)`. Hay una transacción por reserva, que la relee con `buscarPorId`: si ya no se puede cerrar, queda como está, y si falla, registra un WARN y sigue con las demás. **La reevaluación no tiene que llamarlo dentro de una transacción propia.**

### `SociosClient` en el cierre (puntos 4 y 7)

- `CierreSesionService` lo recibe con `@Lazy` porque hoy solo tiene fake. Sin el perfil `fake`, un cierre con `asistio: false` responde 500 hasta que A integre el real. **A quita este `@Lazy` y su `TODO` en ese mismo MR,** además del de `ReservaService` (decisión 0013, punto 1).
- `SocioNoEncontradoException` en `registrarInasistencia` no se traduce: la respuesta es 404 `SOCIO_NO_ENCONTRADO` y la reserva queda como estaba, igual que al cancelar (decisión 0014, punto 5).

**Modificado por la decisión 0021:** `CierreSesionService` recibe `SociosClient` sin `@Lazy`. Sin el perfil `fake`, un cierre con `asistio: false` llama a ms-socios: 503 si no responde, 404 si el socio no existe.

---

## Adiciones (decisión 0017)

No forman parte de A.6, y sus firmas no cambian. Están registradas en `docs/decisiones/0017-reevaluacion-horaria.md` (estado: aceptada, MR !27; corrección en el MR !31).

### `ReservaConsultas` (punto 3)

Además de `buscarPorId`, de la decisión 0015:

```java
List<Long> futurasActivas(Instant ahora);
List<Long> reacomodosEmpezados(Instant ahora);
List<Long> equiposConReservasFuturas(Instant ahora);
```

| Método | Qué devuelve |
|---|---|
| `futurasActivas(ahora)` | Los ids de las CONFIRMADA, CONDICIONAL o REACOMODO_PENDIENTE con `inicio > ahora`, ordenados por `inicio` y después por `id` |
| `reacomodosEmpezados(ahora)` | Los ids de las REACOMODO_PENDIENTE con `inicio <= ahora`, ordenados por `inicio` y después por `id`. Es el borde opuesto de `futurasActivas`: una reserva cae en una sola de las dos |
| `equiposConReservasFuturas(ahora)` | Los ids de los equipos, sin repetir y ordenados, de las CONFIRMADA o CONDICIONAL con `inicio > ahora` |

Las usa la reevaluación horaria (D). A y B no tienen que cambiar nada.

### Cómo llama la reevaluación a las interfaces de A.6

- **`ReasignacionService` (B):** `procesarEquipoNoOperativo(equipoId)` y `reintentar(reserva)`, los dos sin ninguna transacción abierta. `reintentar` recibe la reserva leída fuera de una transacción, y B la vuelve a leer en la suya (decisión 0018, punto 6). La firma de A.6 no cambia (puntos 1 y 4).
- **`EvaluadorFactibilidad` (C):** `evaluarCielo` solo si la reserva es CONDICIONAL con `CIELO_SIN_VERIFICAR`, y `evaluarClima` en las CONFIRMADA y CONDICIONAL cuyo equipo está operativo. No usa `evaluar` (punto 5).
- **`Reserva` (D):** `registrarEvaluacion` y `confirmar` reciben las advertencias ya combinadas. Si Open-Meteo no responde, la última evaluación se conserva. No hay métodos nuevos (puntos 6 y 7).
- **`CierreService` (B):** `cerrarAutomaticamente(ahora)` sin ninguna transacción abierta, como pide la decisión 0015, punto 11.
- **`ReasignacionService` y `NochePublicaService`:** ya no llevan `@Lazy`. B integró la real de `ReasignacionService`, con y sin el perfil `fake` (decisión 0018, punto 2), y A la de `NochePublicaService`, con `@Profile("!fake")` (decisión 0019, punto 6).

### Pendiente con A

R20 como red de seguridad necesita un método nuevo en `NochePublicaService`, que todavía no existe ni forma parte de este contrato (sección "Pendientes" de la decisión 0017).

**Modificado por `0028-noches-r19-r20.md`, punto 1:** la revisión de los equipos de las noches va dentro de `evaluarNochesProximas()`, sin método nuevo ni cambio en A.6.

---

## Adiciones (decisión 0018)

No forman parte de A.6, y sus firmas no cambian. Están registradas en `docs/decisiones/0018-reasignacion.md` (estado: aceptada, MR !28).

### ReasignacionService (puntos 2, 9 y 11)

- `FakeReasignacionService` se borró. `ReasignacionServiceImpl` no lleva `@Profile`: existe con y sin el perfil `fake`. Con el perfil `fake`, D recibe la implementación real.
- `procesarEquipoNoOperativo(equipoId)` procesa cada reserva futura activa en su propia transacción, y después llama a `quitarEquipo`. **Lanza una excepción si falla `quitarEquipo` o si una reserva no se pudo guardar;** lo ya procesado queda guardado. Si falla solo una consulta, no lanza nada: esa reserva queda en REACOMODO_PENDIENTE. **Precisado por la decisión 0027 (aceptada, MR !63):** un conflicto de versión no cuenta como "no se pudo guardar" si la otra corrida (el evento o la reevaluación) ya resolvió la reserva; la firma no cambia.
- `reintentar(reserva)` no hace nada si el turno ya empezó (`inicio <= ahora`): **la cancelación por R16 la hace la reevaluación.** No llama a `quitarEquipo`, y no lanza nada si falla una consulta.
- **La reevaluación no tiene que llamarlos dentro de una transacción propia:** un fallo la marcaría para deshacerla entera, y la relectura devolvería lo que JPA ya tiene en memoria.

### `SociosClient`, `NocheConsultas` y `NochePublicaService` en la reasignación (punto 3)

- `SelectorEquivalente` recibe los dos primeros, y `ReasignacionServiceImpl` el tercero, con `@Lazy`, porque hoy solo tienen fake. **A quita cada `@Lazy` y su `TODO` en el MR en que integra esa implementación.**
- Sin el perfil `fake`, las reservas de un equipo roto quedan en REACOMODO_PENDIENTE, y el evento responde 5xx hasta que exista `quitarEquipo`.

**Modificado por la decisión 0019, punto 6:** `NocheConsultas` y `NochePublicaService` ya tienen implementación real, y `SelectorEquivalente` y `ReasignacionServiceImpl` los reciben sin `@Lazy`. Solo `SociosClient` sigue con `@Lazy`. Sin el perfil `fake`, las reservas de un equipo roto siguen quedando en REACOMODO_PENDIENTE mientras falte `SociosClient`, pero el evento responde 202: `quitarEquipo` existe y no encuentra noches.

**Modificado por la decisión 0021:** `SelectorEquivalente` también recibe `SociosClient` sin `@Lazy`. En ms-observaciones ya no queda ningún `@Lazy`.

**Modificado por `0028-noches-r19-r20.md`, punto 11:** `quitarEquipo` aplica R20, y `POST /internal/eventos/equipos-no-operativos` responde según lo que pase:

| Qué pasa en `quitarEquipo` | Respuesta |
|---|---|
| No encuentra noches, o las procesa todas | 202 sin cuerpo, si además ninguna reserva falló al guardarse (decisión 0018, punto 9) |
| Falla alguna noche: sigue con las demás y lanza una excepción al final | 500 `ERROR_INTERNO`. Lo ya procesado queda guardado, ms-equipamiento reintenta, y repetirlo es seguro (punto 8) |

Una reserva que queda en REACOMODO_PENDIENTE no cambia la respuesta (decisión 0018, punto 10).

---

## Adiciones (decisión 0019)

No forman parte de A.6, y sus firmas no cambian. Están registradas en `docs/decisiones/0019-noche-consultas-y-quitar-equipo-acotado.md` (estado: aceptada, MR !32).

### NocheConsultas (punto 1)

| Método | Qué devuelve |
|---|---|
| `equipoComprometido(equipoId, franja)` | `true` si hay una noche **PROGRAMADA** que usa el equipo y cuya franja se superpone con `franja` según `FranjaHoraria.seSuperpone` (semiabierta: los contiguos no chocan). CHARLA y FINALIZADA no cuentan |
| `instructorComprometido(instructorSub, franja)` | Lo mismo para el instructor de alguno de los equipos, contando **PROGRAMADA y CHARLA** (R18). FINALIZADA no cuenta |

No excluyen ninguna noche: a diferencia de `equipoTieneReservaActiva`, no tienen un parámetro para no contarse a sí mismas. Una noche no se modifica (R18), así que no hace falta; al crear una, se controla antes de guardarla.

### Perfiles y fakes (punto 2)

`NocheConsultasImpl` y `NochePublicaServiceImpl` llevan `@Profile("!fake")`. `FakeNocheConsultas` y `FakeNochePublicaService` **no se borran**: siguen con `@Profile("fake")`, como `FakeEquipamientoClient` (decisión 0006, punto 7). Modifica, para estas dos interfaces, el "su dueña borra el fake en el mismo MR" de "Adiciones (decisión 0005)".

### NochePublicaService, acotado (puntos 3 a 5)

| Método | Qué hace hasta la tarea de noches |
|---|---|
| `quitarEquipo(equipoId)` | Nada si el equipo no está en ninguna noche PROGRAMADA con `fin > ahora` (del `Clock`). Si está en alguna, lanza `UnsupportedOperationException` ("R20 todavía no está implementada: …"). Hoy no se puede disparar: no hay forma de crear noches |
| `evaluarNochesProximas()` | Lanza siempre `UnsupportedOperationException` ("R19 todavía no está implementada: …") |
| `finalizarNochesTerminadas()` | Lanza siempre `UnsupportedOperationException` ("El proceso D, paso 6, todavía no está implementado: …") |

La reevaluación atrapa las dos últimas en su `paso` y sigue: sin el perfil `fake`, dos WARN por hora en el log.

**Modificado por `0028-noches-r19-r20.md`, puntos 1, 3, 8 y 10:** la versión acotada ya no existe. Lo que hace hoy está en "Adiciones (decisión 0028)".

---

## Adiciones (decisión 0020)

No cambian ninguna firma de A.6. Están registradas en `docs/decisiones/0020-reserva-version.md` (estado: aceptada, MR !35).

### `Reserva` (punto 1)

- Tiene `@Version`: si se guarda una copia leída antes de que otro pedido la cambiara, el guardado falla con `OptimisticLockingFailureException` en lugar de pisar ese cambio. La versión no tiene setter y no va al `ReservaDTO`.

### `ReservaComandos` (puntos 5 y 6)

- `guardar(reserva)` puede lanzar `OptimisticLockingFailureException`. La usan B, en el cierre y la reasignación, y D, en la reevaluación.

### Respuesta de la API ante el conflicto (punto 2)

- 409 `MODIFICACION_CONCURRENTE`, con el mismo ProblemDetail que en ms-equipamiento, para cualquier endpoint de ms-observaciones, incluido el cierre de sesión de B. Reintentar es seguro: el reintento relee la reserva.

### Cómo llama la reevaluación al evaluador (punto 5)

- `evaluarCielo` y `evaluarClima` se llaman sin ninguna transacción abierta. Cambia lo que decía "Cómo llama la reevaluación a las interfaces de A.6", que daba por hecho la transacción de la reserva.

---

## Adiciones (decisión 0021)

No cambian ninguna firma de A.6. Están registradas en `docs/decisiones/0021-socios-client-fake.md` (estado: aceptada, MR !38).

### SociosClient (punto 1)

`SociosClientImpl` lleva `@Profile("!fake")`. `FakeSociosClient` **no se borra**: sigue con `@Profile("fake")`, como `FakeEquipamientoClient` (decisión 0006, punto 7) y los dos fakes de noches (decisión 0019, punto 2). Modifica, para esta interfaz, el "su dueña borra el fake en el mismo MR" de "Adiciones (decisión 0005)".

Ante un 404 de ms-socios lanza `SocioNoEncontradoException`, y cada llamadora decide qué hacer: la tabla está en `docs/contratos/socios.md`.

---

## Adiciones (decisión 0028)

No cambian ninguna firma de A.6 (punto 1). Están registradas en `docs/decisiones/0028-noches-r19-r20.md` (estado: aceptada, MR !66).

### NochePublicaService

| Método | Qué hace |
|---|---|
| `quitarEquipo(equipoId)` | Aplica R20 en cada noche PROGRAMADA con ese equipo y `fin > ahora`, también si ya empezó (punto 10). Si es el último equipo, la noche pasa a CHARLA, el cupo no baja y se avisa a CONFIRMADA y EN_ESPERA (punto 9). Si no, baja el cupo, y las CONFIRMADA que pasan el cupo nuevo vuelven a EN_ESPERA con su `orden`; solo a ellas se les avisa (punto 8). Repetirlo es seguro (punto 8). Si falla una noche, sigue con las demás y lanza una excepción al final (punto 11) |
| `evaluarNochesProximas()` | Con un solo `ahora`, consulta una vez cada equipo de las PROGRAMADAS con `fin > ahora`, aplica R20 a los que no están operativos, vuelve a leer las noches y aplica R19 a las que corresponde (puntos 1, 3 y 5). Cada veredicto hace lo que dice el punto 6. Si un equipo no responde, se saltea en esa pasada y sus noches no se evalúan (punto 4). Una noche que falla se registra con un WARN y se sigue (punto 11) |
| `finalizarNochesTerminadas()` | Pasa a FINALIZADA las PROGRAMADAS o en CHARLA con `fin <= ahora`. Las inscripciones no cambian y no se avisa (punto 10). Una noche que falla se registra con un WARN y se sigue (punto 11) |

Cada noche se cambia en una transacción corta, con la noche bloqueada y sin llamadas remotas. `ReevaluacionService` y `ReasignacionServiceImpl` no abren ninguna transacción al llamarlos (punto 2). Ya no salen los dos WARN por hora de la versión acotada.

---

## Sitio de observación (C)

El sitio 1 del club usa las coordenadas de la prueba técnica (`TPVS/src/main/java/ar/edu/tpi/poc/PruebaObservacion.java`): latitud **-34.6037°**, longitud **-58.3816°** y altitud **0 m**. Son los valores del fixture de Marte de 26,18° de elevación (plan 2.8).

## Cuerpos del catálogo (C; decisión 0006 propuesta)

`POST /api/catalogo/objetos` y `PUT /api/catalogo/objetos/{id}` reciben, por ejemplo, `{ "nombre": "Marte", "fuente": "HORIZONS", "categoria": "BRILLANTE", "horizonsId": "499" }` o `{ "nombre": "M31 (Andrómeda)", "fuente": "CATALOGO", "categoria": "CIELO_PROFUNDO", "ascensionRectaGrados": 10.68333333, "declinacionGrados": 41.26666667 }`. La respuesta agrega `id`. Cada fuente exige solo sus propios datos de posición.

`POST /api/catalogo/sitios` recibe `{ "nombre": "Sitio del club", "latitud": -34.6037, "longitud": -58.3816, "altitudMetros": 0 }`; la respuesta agrega `id`. La ascensión recta, declinación, latitud y longitud están en grados decimales; la altitud está en metros.