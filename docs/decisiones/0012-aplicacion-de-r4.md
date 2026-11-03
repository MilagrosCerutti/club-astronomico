# 0012 · Cómo se aplica R4 en ms-socios

Propone: Trinidad Sivoff (A) · Fecha: 01/11/2026 · Estado: propuesta (se acepta con el MR del contrato de socios; B y D revisan)

Puntos 1 y 2 modificados y punto 4 completado por la 0016.

## Contexto

R4 dice: "Tres inasistencias sin aviso en 90 días suspenden al socio durante 30 días. La fecha de la inasistencia es el inicio del turno. Las reservas futuras que ya tenía el socio suspendido se mantienen". El plan fija los parámetros (A.7: `socios.inasistencias.ventana-dias` 90, `socios.inasistencias.limite` 3, `socios.suspension.dias` 30) y el ejemplo de A.3 (inasistencia del `2026-11-15T02:00:00Z` → `suspendidoHasta` `2026-12-15T02:00:00Z`). No definen:

- cómo se miden los 90 y los 30 días (horas exactas o días de calendario, y en qué zona);
- qué pasa si las inasistencias llegan desordenadas: B las registra en el cierre, hasta 24 h después del fin del turno, y D en la cancelación tardía, antes de que empiece el turno, así que una inasistencia con fecha anterior puede llegar después que otra con fecha posterior;
- desde cuándo corre la suspensión, sobre todo en una cancelación tardía, cuya fecha (el inicio del turno) es hasta 3 h posterior al momento en que se registra;
- qué pasa con una cuarta inasistencia: como R4 mantiene las reservas futuras del socio suspendido, puede faltar mientras está suspendido;
- qué es una suspensión vigente, y qué pasa si hay más de una (una manual de COMISION y una automática);
- si la cancelación tardía cuenta para R4, que habla de inasistencias "sin aviso".

## Decisión

1. **Ventana.** `socios.inasistencias.ventana-dias` se lee como una `Duration` de 90 × 24 h y se aplica sobre los `Instant`, sin días de calendario ni zona horaria. Una inasistencia está en la ventana de una nueva si `fecha ≥ fechaNueva − 90 días`. Una de hace exactamente 90 días (por ejemplo, `2026-08-17T02:00:00Z` para una nueva del `2026-11-15T02:00:00Z`) cuenta; una de hace 91 (`2026-08-16T02:00:00Z`), no.

2. **Inasistencias desordenadas.** Cuentan todas las inasistencias no consumidas (punto 4) con `fecha ≥ fechaNueva − 90 días`, también las de fecha posterior a la nueva. No importa el orden en que llegaron.

3. **Inicio y fin de la suspensión automática.** `socios.suspension.dias` también se lee como una `Duration`, de 30 × 24 h sobre los `Instant`. La suspensión va desde `min(fecha, ahora)` hasta `fecha + 30 días`, donde `fecha` es la de la inasistencia que la provoca (el inicio del turno, R4) y `ahora` sale del `Clock`.
   - El fin se cuenta desde la fecha de la inasistencia, no desde el momento en que se registra: con el ejemplo de A.3, `2026-11-15T02:00:00Z` → `2026-12-15T02:00:00Z`.
   - El inicio es el menor de los dos, para que la suspensión esté vigente desde que se crea aunque el turno sea dentro de unas horas (cancelación tardía). Si la inasistencia ya pasó (cierre), el inicio es su fecha.

4. **Las inasistencias que ya generaron una suspensión no vuelven a contar para otra.** `inasistenciasEnVentana` es la cantidad de inasistencias dentro de la ventana que todavía no generaron una suspensión, incluida la nueva. Al llegar al límite (`socios.inasistencias.limite`, 3), se crea la suspensión, esas inasistencias quedan consumidas y la respuesta muestra 3. Una cuarta falta del mismo socio, en la ventana, cuenta 1. La suspensión se crea aunque el socio ya tenga otra vigente; la vigencia toma la de fin más lejana (punto 5).

5. **Suspensión vigente.** Una suspensión está vigente si `desde ≤ ahora < hasta` (intervalo semiabierto `[desde, hasta)`, comparado con el `Clock`). Si hay varias vigentes (por ejemplo, una manual de COMISION y una automática), `suspendidoHasta` es la fecha de fin más lejana; si no hay ninguna, es `null`. La elegibilidad (`GET /internal/socios/{sub}/elegibilidad`) y la respuesta de `POST /internal/socios/{sub}/inasistencias` (`suspendido` y `suspendidoHasta`) usan este mismo criterio.

6. **Los dos motivos cuentan igual.** `NO_ASISTIO` y `CANCELACION_TARDIA` cuentan para R4. R15 dice que la cancelación tardía "cuenta como inasistencia".

## Alternativas

- **Ventana móvil sin consumir inasistencias:** la cuarta falta volvería a suspender al socio en el acto con las mismas tres anteriores, o sea, dos sanciones por las mismas faltas (punto 4).
- **Días de calendario en hora argentina:** "hace 90 días" dependería de la hora del día y de la zona, y los tests de valores límite tendrían más casos para lo mismo (puntos 1 y 3).
- **Contar solo las inasistencias con fecha anterior a la nueva:** el resultado dependería del orden en que B y D las registran, y no del orden de los turnos (punto 2).
- **Suspensión desde el momento del registro:** contradice R4, que fija la fecha de la inasistencia en el inicio del turno, y el ejemplo de A.3 (punto 3).
- **Suspensión desde `fecha` aunque sea futura:** en una cancelación tardía, la suspensión no estaría vigente al crearse, y el socio podría reservar hasta que empiece el turno (punto 3).

## Consecuencias

- La entidad `Inasistencia` tiene que saber si ya generó una suspensión (si está consumida).
- `inasistenciasEnVentana` se calcula solo con las inasistencias no consumidas.
- En una suspensión automática, `desde` puede ser anterior a la fecha de la inasistencia (cancelación tardía); en un cierre, coincide con ella.
- Los tests de ms-socios cubren, como valores límite: la inasistencia de exactamente 90 días y la de 91, una inasistencia desordenada que completa el límite, una cancelación tardía que suspende antes del turno y una cuarta falta que cuenta 1. Los ejemplos están en `docs/contratos/socios.md`.
- La idempotencia de `POST /internal/socios/{sub}/inasistencias`, el orden de los errores y las partes del ProblemDetail que son contrato no están en esta decisión: son adiciones de `docs/contratos/socios.md`.
