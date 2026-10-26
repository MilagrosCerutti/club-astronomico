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

Métodos de la entidad `Reserva` (State, dueña D). Nadie cambia el estado a mano; cada método delega en el `EstadoReserva` actual y lanza el 409 `TRANSICION_INVALIDA` si no corresponde. **Todavía no están implementados:** llegan con la tarea 2 de D.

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

No forman parte de A.6. Las agregó D en el esqueleto y están registradas en `docs/decisiones/0005-esqueleto-ms-observaciones.md` (estado: propuesta).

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
- `Reserva` e `Inscripcion` son **provisorias**: hoy tienen solo lo del aviso. D completa `Reserva` en la tarea 2 y A completa `Inscripcion` en su tarea de noches, las dos sin cambiar estos dos métodos.

### Perfiles y fakes (puntos 6 y 10)

- Cada interfaz tiene un fake con `@Profile("fake")`; la implementación real lleva `@Profile("!fake")`, y su dueña borra el fake en el mismo MR. `AvisoService` no tiene fake: su implementación (`AvisoServiceImpl`) existe con y sin el perfil.
- Qué devuelve cada fake mientras exista:

| Fake | Comportamiento |
|---|---|
| `FakeEvaluadorFactibilidad` | Siempre `FACTIBLE`, sin advertencias, con cielo y clima verificados y `evaluadoEn` del `Clock` |
| `FakeSociosClient` | Los seis socios de la sección 2.8 del plan, con los cupos 1, 2 y 4 de A.7; `socio.suspendido`, suspendido hasta ahora + 30 días. `habilitado` es `true` si no se pide habilitación o si el socio la tiene (AVANZADA incluye a BASICA). Cualquier otro `sub` lanza `RecursoNoEncontradoException` (`SOCIO_NO_ENCONTRADO`). `registrarInasistencia` solo escribe en el log |
| `FakeEquipamientoClient` | Los cinco equipos de 2.8, OPERATIVOS y con `horasUso` 0. `buscarOperativos` filtra como A.3 (PLANETARIA o CIELO_PROFUNDO también devuelven los AMBAS; ordenados por `id`; un parámetro `null` no filtra). Un equipo desconocido lanza `RecursoNoEncontradoException` (`EQUIPO_NO_ENCONTRADO`). `registrarHoras` y `reportarDanio` solo escriben en el log |
| `FakeReservaConsultas`, `FakeNocheConsultas` | `false` y listas vacías |
| `FakeReservaComandos` | `guardar` devuelve la misma reserva |
| `FakeNochePublicaService`, `FakeReasignacionService`, `FakeCierreService` | Solo escriben en el log, con el prefijo `[fake]` |

**Pregunta abierta para A** (punto 6): A.4 dice que un 404 de ms-socios para un SOCIO termina en 422 `R1_SOCIO_NO_HABILITADO`, pero no dice si lo traduce `SociosClient` o quien lo llama. El fake no lo traduce.

### Ping (punto 3)

`GET /api/reservas/ping`, cualquier usuario autenticado (A.5):

```json
{ "servicio": "ms-observaciones", "usuario": "22222222-2222-2222-2222-222222222222" }
```

`usuario` es el `sub` del token. Mismo formato que `GET /api/equipos/ping` (decisión 0003, punto 5).

---

## Sitio de observación (C)

El sitio 1 del club usa las coordenadas de la prueba técnica (`TPVS/src/main/java/ar/edu/tpi/poc/PruebaObservacion.java`): latitud **-34.6037°**, longitud **-58.3816°** y altitud **0 m**. Son los valores del fixture de Marte de 26,18° de elevación (plan 2.8).

## Cuerpos del catálogo (C; decisión 0006 propuesta)

`POST /api/catalogo/objetos` y `PUT /api/catalogo/objetos/{id}` reciben, por ejemplo, `{ "nombre": "Marte", "fuente": "HORIZONS", "categoria": "BRILLANTE", "horizonsId": "499" }` o `{ "nombre": "M31 (Andrómeda)", "fuente": "CATALOGO", "categoria": "CIELO_PROFUNDO", "ascensionRectaGrados": 10.68333333, "declinacionGrados": 41.26666667 }`. La respuesta agrega `id`. Cada fuente exige solo sus propios datos de posición.

`POST /api/catalogo/sitios` recibe `{ "nombre": "Sitio del club", "latitud": -34.6037, "longitud": -58.3816, "altitudMetros": 0 }`; la respuesta agrega `id`. La ascensión recta, declinación, latitud y longitud están en grados decimales; la altitud está en metros.