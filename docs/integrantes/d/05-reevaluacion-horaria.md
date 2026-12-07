# 05 · Reevaluación horaria (proceso B)
Autora: Valentina Bolaño (D) · MR: !27 y !31 (reintentar fuera de la transacción) · Estado: implementado, integrado y probado de punta a punta: con el cierre automático y la reasignación reales de B, el `SociosClient` real de A (MR !38) y las noches reales de A (MR !66, `0028-noches-r19-r20.md`), y con la colección del proceso B (MR !65, documento 10) · Decisiones: `docs/decisiones/0017-reevaluacion-horaria.md` · Contrato: `docs/contratos/interfaces-observaciones.md`

> **Actualizado por la decisión 0020 (documento 06):** `reevaluar` y `cancelarReacomodoVencido` ya no tienen `@Transactional`; el evaluador corre sin transacción y la reserva se guarda y se avisa al final, en una transacción corta. Lo que sigue describe la versión de los MR !27 y !31.

## 1. Objetivo funcional

Una reserva se puede hacer hasta 30 días antes, y en ese tiempo el mundo cambia: el pronóstico mejora o empeora, un equipo se rompe, o una API que estaba caída vuelve a responder. Una vez por hora, esta tarea revisa las reservas sin que nadie tenga que pedirlo:

- **Completa lo que faltaba:** una reserva condicional queda confirmada cuando ya se pudo verificar el cielo y el clima.
- **Cancela cuando corresponde, sin penalidad:** si el cielo no permite la observación, o si faltan 24 h o menos y el pronóstico es malo. Antes de las 24 h solo advierte, porque el pronóstico todavía puede cambiar.
- **Nunca cancela por falta de datos:** si Open-Meteo no responde, la reserva sigue igual y el socio recibe una advertencia.
- **Es la red de seguridad del equipo:** si un equipo dejó de estar operativo y el aviso no llegó, igual se dispara la reasignación. Si llega el turno sin haber conseguido otro equipo, la reserva se cancela sin penalidad.
- **Avisa solo si algo cambió:** el socio no recibe el mismo aviso cada hora.
- **Dispara lo que no le toca hacer:** el cierre automático de las reservas que nadie cerró (B) y las tareas de las noches públicas (A).

## 2. Relación con el dominio

- **Dominio §6, proceso B, pasos 1 a 7:** es exactamente lo que implementa esta tarea. Los pasos 6 y 7 solo se invocan: son de B y de A.
- **Reglas:**
  - **R12:** fuera del alcance del pronóstico queda CONDICIONAL, y la falta de datos nunca cancela.
  - **R14:** a 24 h o menos, el clima cancela con motivo CLIMA; antes, solo agrega CLIMA_DESFAVORABLE.
  - **R16:** un REACOMODO_PENDIENTE cuyo turno empezó se cancela con EQUIPO_NO_DISPONIBLE.
  - **R8 a R11:** las evalúa `EvaluadorFactibilidad` (C). Esta tarea aplica el veredicto.
  - **R15:** la advertencia CLIMA_DESFAVORABLE que asigna esta tarea es la que exime de la cancelación tardía (tarea 4).
- **Dominio §8:** las filas "Open-Meteo no responde en la reevaluación" y "ms-equipamiento no responde en la reevaluación".
- **Dominio §11:** las filas CONDICIONAL → CONFIRMADA, CONDICIONAL y CONFIRMADA → CANCELADA y REACOMODO_PENDIENTE → CANCELADA, siempre con los métodos de `Reserva`.
- **Plan:** C.5 (advertencias), C.9 (ventanas de 24 h), A.6 (interfaces), A.7 (parámetros), 8.5 (perfil `demo`) y la fila "`reevaluacion` (proceso B)" de la sección 3.

## 3. Responsabilidad arquitectónica

El plan 2.6 y 3 me asignan el paquete `reevaluacion/`. La tarea vive en ms-observaciones porque las reservas son suyas, y es el único servicio que consume las APIs externas.

Orquesta y decide lo que le corresponde, sin hacer el trabajo de las demás: cielo y clima los evalúa C, la reasignación y el cierre son de B, las noches son de A, y los cambios de estado los decide el State. Solo inyecta las flechas del grafo del plan 1 (`RE --> F, CI, N, EQ, AV`) y `ReservaConsultas` y `ReservaComandos`, que son mías (la segunda, desde la decisión 0020). Así no hay ciclos entre beans.

**Qué no le corresponde a esta tarea:**
- Implementar la reasignación (B), R19, R20 y la finalización de noches (A), ni el cierre automático (B). Solo se invocan.
- La evaluación de R8 a R11 ni el manejo de las fallas de Horizons y Open-Meteo dentro del evaluador (C).
- Agregar `@Version` a `Reserva`: se hizo en un MR aparte (documento 06, decisión 0020).

## 4. Decisiones de diseño

Las que no están en el dominio ni en el plan están en la decisión 0017, aceptada con el MR !27 y corregida en el MR !31.

### 4.1 Estructura y transacciones

| Decisión | Alternativas | Elegida y por qué |
|---|---|---|
| Cuántas clases | Todo en una clase con `TransactionTemplate` | **Tres:** `ReevaluacionTarea` tiene el `@Scheduled`, `ReevaluacionService` orquesta y `ReevaluadorReserva` tiene el `@Transactional`. El proxy de Spring no actúa en una llamada dentro de la misma clase. `TransactionTemplate` funcionaría, pero el resto del servicio usa `@Transactional`. Decisión 0017, punto 1 |
| Transacción | Una sola para toda la pasada | **Una por reserva:** un error hace rollback solo de esa, y las demás siguen |
| Orquestador | Con transacción | **Sin transacción:** B necesita manejar la suya en `procesarEquipoNoOperativo`, `reintentar` y `cerrarAutomaticamente` (decisiones 0015, punto 11, y 0018, punto 6) |
| "Ahora" | Leer el `Clock` en cada paso | **Un solo instante por pasada,** para que una reserva no cambie de ventana a mitad de camino. Decisión 0017, punto 2 |
| Guardar | Llamar a `save` | **Sin `save`:** la entidad está administrada dentro de la transacción (decisión 0014, punto 12) |
| Dónde está `@EnableScheduling` | En la clase principal | **En `ReevaluacionConfig`,** para que los `@WebMvcTest` y `@DataJpaTest` no la carguen. Decisión 0017, punto 12 |

### 4.2 Consultas

| Decisión | Alternativas | Elegida y por qué |
|---|---|---|
| Dónde van las lecturas | `ReservaRepository` directo | **Tres métodos nuevos en `ReservaConsultas`:** `reevaluacion/` es otro paquete, y la regla 4 de reglas del equipo pide leer por esa interfaz. La decisión 0014, punto 12, fue al repositorio porque ahí la consumidora estaba en el mismo paquete. Decisión 0017, punto 3 |
| Qué devuelven las de reservas | Entidades | **Ids:** la entidad se vuelve a leer con `buscarPorId` (de B, decisión 0015, punto 1) dentro de la transacción de cada una, y así se ve su estado actual |
| Bordes | — | `inicio > ahora` y `inicio <= ahora`: una reserva cae en una sola consulta (decisión 0008, punto 3) |

### 4.3 Equipos

| Decisión | Alternativas | Elegida y por qué |
|---|---|---|
| Cuántas consultas | Una por reserva | **Una por equipo y por pasada,** sin repetir. Con ms-equipamiento caído, cada reserva esperaría sus reintentos |
| Equipo no operativo | `pasarAReacomodo` y `reintentar` | **`procesarEquipoNoOperativo`,** fuera de toda transacción de reserva. Es el proceso C, paso 6, y también aplica R20. Decisión 0017, punto 4 |
| Reserva que sigue en REACOMODO_PENDIENTE | Reintentarla dentro de la transacción de la reserva, como hasta el MR !31 | **`reintentar`, fuera de toda transacción de D:** B abre la suya y relee la reserva para ver si cambió mientras consultaba (decisión 0018, punto 6). Dentro de la de D, la relectura le devolvería el mismo objeto que JPA ya tiene en memoria. La firma de A.6 no cambia. Decisión 0017, punto 4 |
| ms-equipamiento no responde | Evaluar sin viento, o guardar el umbral en la reserva | **La reserva no se toca.** El "último estado conocido" del dominio §8 no está guardado en ningún lado, y sin el equipo no se conoce su umbral de viento. Tampoco se asume que se rompió |

### 4.4 Cielo, clima y advertencias

| Decisión | Alternativas | Elegida y por qué |
|---|---|---|
| Qué se evalúa | `evaluar` siempre | **`evaluarCielo` solo si está pendiente, y `evaluarClima` siempre.** Con `evaluar`, una caída de Horizons dejaría CIELO_SIN_VERIFICAR en una reserva ya verificada. Decisión 0017, punto 5 |
| Cómo se combinan las advertencias | Un método nuevo en `Reserva` | **Se le pasa a `registrarEvaluacion` un resultado con el conjunto ya combinado.** No cambia ninguna firma de A.6, y cierra la decisión 0008, punto 8 |
| Veredicto con el cielo pendiente | Guardar el del clima | **`CIELO_SIN_VERIFICAR`,** por la precedencia de A.6: el DTO no puede decir `FACTIBLE` en una reserva que espera el cielo |
| Antes de cancelar | Solo cancelar | **Registrar la evaluación:** así la reserva dice por qué se canceló |
| `dejarCondicional` | — | **Nunca se llama** (decisión 0008, punto 6). Lo prueba `unaConfirmadaSigueConfirmadaConCualquierResultadoQueNoCancele` |

### 4.5 Open-Meteo caído y alcance

| Decisión | Alternativas | Elegida y por qué |
|---|---|---|
| Qué le pasa a la reserva | Dejarla exactamente igual | **El estado y la última evaluación no cambian, y se suma ESTADO_NO_CONFIRMADO.** Lo pide el dominio §8, que manda sobre el pedido original de "queda como estaba". Se conservan las demás advertencias de clima. Decisión 0017, punto 7 |
| Una CONFIRMADA | Sumarle CLIMA_SIN_VERIFICAR | **No se le suma:** el clima ya se verificó una vez |
| Si el cielo se acaba de verificar | Conservar la última evaluación | **Se guarda el resultado nuevo:** la anterior decía CIELO_SIN_VERIFICAR y ya no es cierto |
| Cómo se sabe el alcance sin filas | El último veredicto | **`factibilidad.pronostico-alcance-dias`:** la precedencia de A.6 podría esconder el veredicto anterior. Está afuera si `fin > ahora + 16 días` |
| CONFIRMADA fuera de alcance | Recalcular | **No cambia:** no hubo evaluación del clima. Decisión 0017, punto 8 |

### 4.6 Avisos y bordes

| Decisión | Alternativas | Elegida y por qué |
|---|---|---|
| Cuándo se avisa | Solo por advertencias | **Si cambia el conjunto (C.5), en cada cancelación y al pasar a CONFIRMADA.** Este último no está en el dominio: es un cambio de estado que el socio tiene que poder ver. Decisión 0017, punto 9 |
| R14 | Estricto | **Inclusivo:** a 24 h exactas ya cancela (dominio §5 y C.9). Decisión 0017, punto 10 |
| Cierre automático a 24 h exactas | `>=`, como C.9 | **Estricto, como dice la decisión 0008, punto 4:** el dominio dice "más de 24 h", y manda. Es de B: esta tarea solo le pasa `ahora` |

### 4.7 Lo que no está literal en el plan

Lo que agregué o decidí sin que el dominio ni el plan lo digan con esas palabras. Lo que afecta a otras integrantes está en la decisión 0017.

| Qué | Por qué se hizo | Alternativa | Paso |
|---|---|---|---|
| Tres clases y la lista de equipos operativos en memoria | Decisión 0017, puntos 1 y 4 | Una clase; una consulta por reserva | 2 |
| Tres consultas nuevas en `ReservaConsultas` | Decisión 0017, punto 3 | `ReservaRepository` directo | 2 |
| Aviso al pasar a CONFIRMADA | Decisión 0017, punto 9 | Solo avisar al cancelar | 2 |
| El alcance por parámetro si Open-Meteo no responde | Decisión 0017, punto 7 | El último veredicto | 2 |
| `ReservasDePrueba` pública | La usan los tests de `reevaluacion/`, que es otro paquete | Repetir el armado de reservas | 2 |
| `@Lazy` temporal en `NochePublicaService` (y en `ReasignacionService` hasta el MR !28) | Decisión 0017, punto 11 | No arrancaría sin el perfil `fake` | 2 y 3 |
| `reevaluacion.cron=-` en los tests que escriben reservas | Decisión 0017, punto 12 | Una propiedad nueva que no está en A.7 | 3 |

Lo que se decidió al implementar (no estaba en el borrador de esta sección):

| Qué | Por qué se hizo | Alternativa | Paso |
|---|---|---|---|
| Los métodos de clima devuelven el aviso de estado, o `null` | Permite un `switch` como expresión: si alguien agrega un valor a `Veredicto`, no compila hasta decidir qué hace. Un cambio de estado guarda un solo aviso | Avisar dentro de cada método | 2 |
| Un método `paso(nombre, accion)` en `ReevaluacionService` | Cada paso está protegido por separado, con el mismo log | Un `try` por paso | 3 |
| `RelojQueAvanza` en `ReevaluacionTransaccionTest` | Permite varias pasadas sobre la misma reserva: de 25 h a 24 h exactas, o hasta el inicio del turno | Una reserva distinta por cada instante | 4 |
| Quitar `@Lazy` de `CierreService` | B integró la real en el MR !24, con y sin el perfil `fake` (decisión 0015, punto 3) | Dejarlo: escondería un bean faltante | Limpieza |
| Renumerar a 0017 | B tomó el 0015 y A, en su rama, el 0016 | Dos decisiones con el mismo número | Limpieza |
| `reintentar` fuera de la transacción de la reserva | La decisión 0018 de B lo pide, y dentro de la de D la relectura de B no funciona. `ReevaluacionService` lee la reserva sin transacción y, si sigue en REACOMODO_PENDIENTE, la reintenta ahí mismo; `ReevaluadorReserva` dejó de depender de `ReasignacionService` | Cambiar `reintentar` para que reciba el id, que cambia A.6 | MR !31 |

## 5. Estructura de archivos

Rutas de código bajo `ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/` (`…/`); los tests, en el mismo paquete bajo `src/test/java/`.

| Archivo | Nuevo o modificado | Responsabilidad |
|---|---|---|
| `…/reevaluacion/ReevaluacionTarea.java` | Nuevo | El `@Scheduled` con `${reevaluacion.cron}` |
| `…/reevaluacion/ReevaluacionService.java` | Nuevo | Orquesta una pasada y reintenta los reacomodos, sin transacción |
| `…/reevaluacion/ReevaluadorReserva.java` | Nuevo | Pasos 2 a 5 para una reserva, en su transacción |
| `…/reevaluacion/ReevaluacionProperties.java` | Nuevo | `reevaluacion.cancelacion-clima-horas` |
| `…/reevaluacion/ReevaluacionConfig.java` | Nuevo | `@EnableScheduling` |
| `…/reserva/ReservaConsultas.java`, `ReservaConsultasImpl.java` | Modificados | Tres consultas nuevas |
| `…/reserva/ReservaRepository.java` | Modificado | `buscarIdsFuturas`, `buscarIdsEmpezadas`, `buscarEquiposConFuturas` |
| test `reevaluacion/ReevaluadorReservaTest.java` | Nuevo | Las reglas de una reserva, con `Clock` fijo |
| test `reevaluacion/ReevaluacionServiceTest.java` | Nuevo | Orden, una consulta por equipo y aislamiento de errores |
| test `reevaluacion/ReevaluacionTareaTest.java` | Nuevo | La tarea hace una pasada |
| test `reevaluacion/ReevaluacionTransaccionTest.java` | Nuevo | Transacción real contra PostgreSQL y varias pasadas |
| test `reserva/ReservaConsultasImplTest.java` | Modificado | Las consultas nuevas con sus bordes |
| test `ArranqueTest.java`, `PerfilDemoTest.java`, `PerfilFakeTest.java` | Modificados | La tarea queda programada con el cron del perfil |
| test `reserva/ReservaServiceTransaccionTest.java`, `ReservaCancelacionConFakeTest.java` | Modificados | Solo `reevaluacion.cron=-` |
| test `reserva/ReservasDePrueba.java` | Modificado | Pública, para usarla desde otro paquete |
| `docs/integrantes/d/05-reevaluacion-horaria.md` | Nuevo | Este documento |
| `docs/decisiones/0017-reevaluacion-horaria.md` | Nuevo | Lo que el plan no define (aceptada) |
| `docs/contratos/interfaces-observaciones.md` | Modificado | "Adiciones (decisión 0017)" |

`reservas.yml` no cambia: `reevaluacion.cron` y `reevaluacion.cancelacion-clima-horas` estaban desde la tarea 1.

## 6. Explicación del código

- **`ReevaluacionTarea.ejecutar`.** Existe para separar "cuándo corre" de "qué hace": así el servicio se prueba sin esperar al cron. La dispara Spring, con el valor de `reevaluacion.cron`.
- **`ReevaluacionService.ejecutar`.** Toma un solo `ahora` y corre los pasos en orden, cada uno protegido por `paso(...)`. Lo llama la tarea.
- **`cancelarReacomodosVencidos` y `reevaluarReservasFuturas`** (privados). Recorren los ids. Tienen un `try` por reserva: es lo que hace que un error en una no corte las demás.
- **`reevaluarUna`** (privado). Lee la reserva sin transacción. Si sigue en REACOMODO_PENDIENTE, llama a `reintentar` ahí mismo, para que B use su propia transacción; si no, se la pasa a `ReevaluadorReserva`.
- **`revisarEquipos`** (privado). Consulta una vez cada equipo, dispara la reasignación de los que no están operativos y devuelve los que sí lo están. Va antes de listar las reservas, porque la reasignación cambia su estado.
- **`ReevaluadorReserva.reevaluar`.** Vuelve a leer la reserva dentro de la transacción y decide según su estado actual: CONFIRMADA o CONDICIONAL se evalúa si su equipo está entre los operativos; REACOMODO_PENDIENTE, CANCELADA o FINALIZADA no se tocan, porque cambiaron desde la primera lectura. Lo llama `ReevaluacionService`.
- **`cancelarReacomodoVencido`.** R16: cancela con `EQUIPO_NO_DISPONIBLE` y avisa, solo si sigue en REACOMODO_PENDIENTE.
- **`evaluar`** (privado). El corazón de la tarea. Si el cielo está pendiente, lo evalúa; si no cumple, cancela con `NO_VIABLE`. Después evalúa el clima y delega el resultado en un `switch` como expresión sobre `Veredicto`. Al final avisa: el aviso de estado si lo hubo, o el de advertencias si cambió el conjunto.
- **`climaCumple`, `climaNoCumple`, `climaFueraDeAlcance`, `openMeteoNoResponde`** (privados). Un método por veredicto, para que `evaluar` se lea como la lista del proceso B. Cada uno calcula el conjunto de advertencias y lo guarda con un método de `Reserva`.
- **`con` y `ultimaCon`** (privados). Arman el `ResultadoEvaluacion` que recibe `Reserva`, con las advertencias ya combinadas. `ultimaCon` parte de la evaluación guardada: es lo que permite "mantener la última evaluación" sin cambiar la entidad.
- **`ReservaConsultas.futurasActivas`, `reacomodosEmpezados` y `equiposConReservasFuturas`.** Las lecturas de la pasada. Reciben `ahora` para que toda la pasada use el mismo instante.

## 7. Flujo de ejecución

Una pasada:

```mermaid
sequenceDiagram
    participant T as ReevaluacionTarea
    participant S as ReevaluacionService
    participant Q as ReservaConsultas
    participant R as ReevaluadorReserva
    participant E as EquipamientoClient
    participant A as ReasignacionService
    participant C as CierreService
    participant N as NochePublicaService
    T->>S: ejecutar(), con el cron
    S->>S: ahora = reloj.instant()
    S->>Q: reacomodosEmpezados(ahora)
    loop cada reserva, en su transacción
        S->>R: cancelarReacomodoVencido(id)
    end
    S->>Q: equiposConReservasFuturas(ahora)
    loop cada equipo
        S->>E: obtenerEquipo(id)
        alt no está operativo
            S->>A: procesarEquipoNoOperativo(id), sin transacción
        end
    end
    S->>Q: futurasActivas(ahora)
    loop cada reserva
        S->>Q: buscarPorId(id), sin transacción
        alt sigue en REACOMODO_PENDIENTE
            S->>A: reintentar(reserva), sin transacción
        else
            S->>R: reevaluar(id, operativos, ahora), en su transacción
        end
    end
    S->>C: cerrarAutomaticamente(ahora), sin transacción
    S->>N: evaluarNochesProximas()
    S->>N: finalizarNochesTerminadas()
```

Si un paso falla, se registra en el log y se sigue con el siguiente. Si falla una reserva, se deshace solo esa.

Una reserva CONFIRMADA o CONDICIONAL con el equipo operativo:

```mermaid
flowchart TD
    A{CONDICIONAL con<br/>CIELO_SIN_VERIFICAR?} -->|Sí| B[evaluarCielo]
    A -->|No| D[evaluarClima]
    B -->|NO_FACTIBLE| C[Cancela con NO_VIABLE y avisa]
    B -->|FACTIBLE o sin verificar| D
    D -->|FACTIBLE| E{Falta el cielo o<br/>ya estaba CONFIRMADA?}
    E -->|Falta el cielo| F[Sigue CONDICIONAL con CIELO_SIN_VERIFICAR]
    E -->|CONFIRMADA| G[Recalcula las advertencias]
    E -->|CONDICIONAL con cielo verificado| H[Pasa a CONFIRMADA y avisa]
    D -->|NO_FACTIBLE| I{"inicio - ahora <= 24 h?"}
    I -->|Sí| J[Cancela con CLIMA y avisa]
    I -->|No| K[Suma CLIMA_DESFAVORABLE]
    D -->|Fuera de alcance| L[CONDICIONAL: sin advertencias de clima<br/>CONFIRMADA: no cambia]
    D -->|Open-Meteo caído| M[Mantiene la evaluación y suma<br/>ESTADO_NO_CONFIRMADO, salvo fuera del alcance]
```

En los casos que no cambian el estado, se avisa solo si cambió el conjunto de advertencias.

## 8. Interacciones

| Con qué | Qué se pide | Token | Si falla |
|---|---|---|---|
| ms-equipamiento (`obtenerEquipo`) | Estado y umbral de viento | El de servicio: es una tarea, sin persona (decisión 0006, punto 2) | Se registra en el log; no se reasigna y sus reservas no se tocan en esta pasada |
| `EvaluadorFactibilidad` (C), con Horizons y Open-Meteo | Cielo y clima | No aplica | Horizons: sigue CIELO_SIN_VERIFICAR. Open-Meteo: ESTADO_NO_CONFIRMADO. Otro error: rollback de esa reserva |
| `ReasignacionService` (B) | `procesarEquipoNoOperativo` y `reintentar`, los dos sin transacción | El de servicio, en sus llamadas | Se registra en el log y se reintenta en la pasada siguiente |
| `CierreService` (B) | `cerrarAutomaticamente(ahora)` | No aplica | Se registra en el log, y siguen las noches |
| `NochePublicaService` (A) | `evaluarNochesProximas` y `finalizarNochesTerminadas` | No aplica | Se registra en el log, y sigue el otro |
| `AvisoService` (D) | Registrar el aviso en la reserva y en el log | No aplica | Rollback de esa reserva |
| PostgreSQL | Esquema `observaciones` | Usuario del servicio | Se registra en el log; la tarea vuelve a correr en la hora siguiente |

**Hoy:** `NochePublicaService` solo tiene fake (sección 17). La reasignación real de B entró en el MR !28.

## 9. Persistencia

Sin tablas ni columnas nuevas: usa `reserva` y `reserva_advertencia` de la tarea 2.

**Consultas nuevas**, en `ReservaRepository`, JPQL:

| Método | Condición | Devuelve |
|---|---|---|
| `buscarIdsFuturas` | `estado in :estados`, `inicio > :ahora` | Ids, por `inicio` y `id` |
| `buscarIdsEmpezadas` | `estado = :estado`, `inicio <= :ahora` | Ids, por `inicio` y `id` |
| `buscarEquiposConFuturas` | `estado in :estados`, `inicio > :ahora` | `distinct equipoId`, ordenados |

**Cuándo se guarda cada cosa:** no hay `save`. La entidad se lee dentro de la transacción de `ReevaluadorReserva`, y sus cambios, incluido el aviso, se escriben al confirmar. Si algo falla, el rollback deshace todo lo de esa reserva. Lo prueba `ReevaluacionTransaccionTest`.

Un rechazo por clima ahora sí se guarda, en `evaluacion_motivo`, que admite 255 caracteres. Los motivos de C entran hoy.

## 10. Validaciones y reglas

| Regla | Dónde | Cómo |
|---|---|---|
| Proceso B, paso 1: red de seguridad | `ReevaluacionService.revisarEquipos` y `reevaluarUna` | `procesarEquipoNoOperativo` o `reintentar`, sin transacción |
| Paso 1: REACOMODO_PENDIENTE no se evalúa | `ReevaluacionService.reevaluarUna` y `ReevaluadorReserva.reevaluar` | No pasa por el reevaluador; y si llega porque cambió, un `case` que no hace nada |
| Paso 2: cielo pendiente | `ReevaluadorReserva.evaluar` | Solo CONDICIONAL con CIELO_SIN_VERIFICAR |
| Paso 3: confirmar solo con todo verificado | `climaCumple` | Si falta el cielo, no confirma |
| R14 y C.9 | `climaNoCumple` | `inicio - ahora <= reevaluacion.cancelacion-clima-horas`, inclusivo |
| Paso 4 y C.5: avisar solo si cambió | `evaluar` | Compara el conjunto antes y después |
| C.5: fuera de alcance | `climaFueraDeAlcance` y `estaFueraDelAlcance` | Sin advertencias de clima, ni ESTADO_NO_CONFIRMADO |
| Dominio §8: Open-Meteo caído | `openMeteoNoResponde` | Mantiene la última evaluación y suma la advertencia |
| Paso 5 y R16 | `cancelarReacomodoVencido` | `inicio <= ahora`, con `EQUIPO_NO_DISPONIBLE` |
| Pasos 6 y 7 | `ReevaluacionService.ejecutar` | Solo los invoca |
| "El estado solo por State" | `ReevaluadorReserva` | `confirmar`, `registrarEvaluacion` y `cancelar`; nunca `dejarCondicional` |

## 11. Manejo de errores

No hay endpoints, así que nada responde un código HTTP: los errores se registran en el log con un WARN y la excepción.

| Caso | Qué pasa | Línea del log |
|---|---|---|
| Falla una reserva | Rollback de esa, y siguen las demás | `La reserva {id} queda como estaba en esta reevaluación` |
| Falla un equipo o su reasignación | Sus reservas no se evalúan en esta pasada, y siguen los demás | `No se pudo revisar el equipo {id}: …` |
| Falla un paso entero | Siguen los pasos siguientes | `No se pudo {paso} en esta reevaluación` |
| Una reserva cambió desde que se listó | No es un error: si ya no corresponde, no se toca | — |

Una excepción dentro de `ReevaluadorReserva` sale sin capturar a propósito: tiene que cruzar el proxy para que haya rollback, y la atrapa `ReevaluacionService`, afuera de la transacción.

## 12. Seguridad

No hay endpoints, roles ni propiedad: esta tarea no tiene un usuario detrás (dominio §2, "rol técnico"). Las consultas a ms-equipamiento van con el token de `club-servicio`, porque `TokenInterceptor` no encuentra a ninguna persona en el contexto (decisión 0006, punto 2).

## 13. Pruebas

Comando (necesita Docker Desktop corriendo, por Testcontainers):

```powershell
cd ms-observaciones
.\mvnw.cmd clean test                                                    # todo: 881 tests, después del MR !31
.\mvnw.cmd clean test "-Dtest=ReevaluadorReservaTest,ReevaluacionServiceTest"   # las reglas, sin base
.\mvnw.cmd clean test "-Dtest=ReevaluacionTransaccionTest"               # con PostgreSQL y varias pasadas
```

Resultado al cerrar la tarea (MR !27): **782 tests, 0 fallos**. `develop` tenía 683 al fusionarlo en esta rama. Los 99 nuevos (lo que cambió después está en "Corrección del MR !31", más abajo):

| Test | Cantidad | Tipo | Qué prueba |
|---|---|---|---|
| `ReevaluadorReservaTest` | 50 | Mockito + `Clock` fijo | Cada resultado de la sección 7; R14 a 24 h exactas y a 24 h y 1 s; C.5; Open-Meteo caído; el alcance a 16 días justos; reacomodo vencido; una reserva que cambió desde que se listó |
| `ReevaluacionServiceTest` | 15 | Mockito | El orden completo con un solo `ahora`; una consulta por equipo; un fallo por cada paso sin cortar los siguientes, y que quede en el log |
| `ReevaluacionTransaccionTest` | 20 | `@SpringBootTest` + perfil `fake` + Testcontainers | Ver abajo |
| `ReevaluacionTareaTest` | 1 | Mockito | La tarea hace una pasada |
| `ReservaConsultasImplTest` | 7 más | `@DataJpaTest` + Testcontainers | Las consultas nuevas con sus bordes |
| `ArranqueTest` | 4 más | Aplicación completa | Arranca sin `fake`; el cron horario queda registrado; una pasada no lanza nada aunque falten beans; el parámetro de R14 |
| `PerfilDemoTest` | 1 más | Aplicación completa con `demo` | El cron de cada minuto queda registrado |
| `PerfilFakeTest` | 1 más | Aplicación completa con `fake` | Con `reevaluacion.cron=-` no queda ninguna tarea programada |

**`ReevaluacionTransaccionTest`** corre contra PostgreSQL real, sin ninguna transacción abierta por el test, con un reloj que se puede adelantar:

| Caso | Qué se comprueba |
|---|---|
| 24 h exactas | El mismo clima malo advierte a 25 h y cancela a 24 h exactas; a 24 h y 1 s solo advierte |
| Transacción por reserva | Si una falla, solo esa hace rollback, y las demás se guardan |
| Transacciones de B | `procesarEquipoNoOperativo`, `reintentar` y `cerrarAutomaticamente` corren sin transacción (desde el MR !31; antes, `reintentar` corría dentro de la de la reserva) |
| CONDICIONAL reasignada | Vuelve a CONDICIONAL, y el umbral del equipo nuevo se usa en la pasada siguiente |
| Reacomodo al llegar el turno | Primero se reintenta, y justo en el inicio se cancela sin penalidad |
| Avisos | En tres pasadas, la segunda no cambia nada y no avisa |
| Externos caídos | ms-equipamiento, Open-Meteo, Horizons o un error del evaluador: esa reserva no pierde su estado, y las demás siguen |
| R15 con datos reales | CLIMA_DESFAVORABLE lo asigna la reevaluación, llega a la base y exime al socio de la inasistencia |
| Cierre automático real | Una reserva que terminó hace 25 h queda FINALIZADA con el indicador, sin horas ni inasistencia |

**Comprobé que los tests detectan errores.** Rompí cada cosa por separado, corrí los tests de esa parte y restauré desde una copia, verificando por hash que el archivo quedara idéntico. Los 25 cortes se detectaron. Los primeros 24 corrieron sobre el código final, y el 25 en una corrida aparte durante la limpieza, sobre el mismo código de `ReevaluacionService`.

| # | Lo que rompí | Casos que fallaron |
|---|---|---|
| 1 | R14 con `<` en lugar de `<=` | 3 |
| 2 | Sacar `@Transactional` de `reevaluar` | 13 |
| 3 | Sacar `@Transactional` de `cancelarReacomodoVencido` | 2 |
| 4 | Confirmar con el cielo sin verificar | 2 |
| 5 | No reintentar los REACOMODO_PENDIENTE | 5 |
| 6 | Avisar siempre, aunque no cambien las advertencias | 6 |
| 7 | No avisar nunca si cambian las advertencias | 10 |
| 8 | Open-Meteo caído sin ESTADO_NO_CONFIRMADO | 7 |
| 9 | Ignorar el alcance con Open-Meteo caído | 1 |
| 10 | Open-Meteo caído pisa la última evaluación | 3 |
| 11 | Cancelar sin registrar la evaluación | 5 |
| 12 | Evaluar el cielo de todas las reservas | 39 |
| 13 | Cancelar reacomodos sin mirar el estado | 4 |
| 14 | Clima malo sin CLIMA_DESFAVORABLE | 7 |
| 15 | Un error en una reserva corta el resto | 6 |
| 16 | Un paso que falla corta la pasada | 5 |
| 17 | ms-equipamiento caído corta la revisión de equipos | 3 |
| 18 | No reasignar los equipos no operativos | 5 |
| 19 | El cierre automático recibe otro instante | 9 |
| 20 | `reacomodosEmpezados` con `<` | 2 |
| 21 | Equipos sin `distinct` | 1 |
| 22 | Cron fijo en el código | 2 |
| 23 | Sacar `@EnableScheduling` | 1 |
| 24 | Sacar `@Lazy` de `NochePublicaService` | 19 |
| 25 | `@Transactional` en `ejecutar`, con lo que el cierre corre dentro de una transacción | 6 |

En la 12, muchas fallas son `NullPointerException`, porque el mock del evaluador no tenía preparado `evaluarCielo`: prueba que el corte se nota, no que cada test verifique esa regla. La que sí la verifica es `unaConfirmadaNoVuelveAEvaluarElCielo`. En la 24 fallan todos porque el servicio no arranca, que es lo que `@Lazy` evita hoy. Esta tabla es del código del MR !27: los cortes que cambiaron con el MR !31 están abajo.

**Corrección del MR !31: `reintentar` fuera de la transacción.** Resultado: **881 tests, 0 fallos**. Son 6 más que los 875 de `develop` con el MR !28 de B:

| Test | Cambio | Qué prueba |
|---|---|---|
| `ReevaluacionServiceTest` | 5 más (20) | Una reserva en reacomodo se reintenta sin pasar por el reevaluador; una CONFIRMADA o CONDICIONAL va al reevaluador y no se reintenta; una que ya no existe va al reevaluador; si el reintento falla, la pasada sigue |
| `ReevaluacionTransaccionTest` | 1 más (21) | El test que exigía que `reintentar` corriera dentro de la transacción se dividió en `procesarEquipoNoOperativoCorreSinTransaccion` y `reintentarCorreSinTransaccion`. Los dos de reasignación hacen lo mismo que B: releen la reserva por id, la reasignan y la guardan |
| `ReevaluadorReservaTest` | Igual (50) | El test de reintento pasó a ser `unaReservaQuePasoAReacomodoNoSeEvalua` |
| `PerfilFakeTest` | Igual (13) | `laReasignacionEsLaFalsa` pasó a `laReasignacionEsLaRealTambienConElPerfilFake` |

Cortes, con el mismo método de arriba. Los cuatro se detectaron, y cada archivo quedó con el mismo hash:

| Lo que rompí | Casos que fallaron |
|---|---|
| `@Transactional` en `ejecutar`, con lo que `reintentar` queda dentro de una transacción | 6, entre ellos `reintentarCorreSinTransaccion` |
| No llamar a `reintentar` (reemplaza el corte 5) | 6 |
| Mandar las reservas en reacomodo al reevaluador | 6 |
| Sacar `@Transactional` de `reevaluar` (reemplaza el corte 2) | 11 |

Ningún test hace llamadas HTTP de verdad ni depende de la hora o del clima: usan mocks, fakes y relojes controlados.

**Lo que NO se probó:**

- **Las noches reales.** No existen todavía: se usa el fake. El cierre automático y la reasignación son los reales de B, pero en los tests de la reevaluación la reasignación casi siempre se simula, para no depender de qué equipo elegiría.
- **Horizons y Open-Meteo reales.** En estos tests el evaluador es un mock. Lo que responde el evaluador real ante cada falla lo prueba C.
- **El disparo real del cron.** Se verifica que la tarea quede registrada con su expresión, pero ningún test espera a que el reloj la dispare.
- **El recorrido E2E con el perfil `demo`** (plan 8.2, etapa 8). Sin el perfil `fake` no se pueden crear reservas por la API, porque `SociosClient` y `NocheConsultas` solo tienen fake (decisión 0013, punto 1).
- **El token de servicio en esta tarea.** Lo prueba `TokenInterceptorTest` (B) para una llamada sin persona, pero no se ejecutó contra Keycloak desde la tarea.
- **Dos cambios simultáneos sobre la misma reserva** (sección 17).

**Cómo probarlo a mano, cuando esté todo integrado** (no probado todavía): levantar `docker compose -f docker-compose.yml -f docker-compose.demo.yml up -d`, que pone el cron cada minuto y adelanta el reloj con `DEMO_DESFASERELOJ`, crear una reserva por el Gateway, y seguir su estado con `GET /api/reservas/{id}` y las líneas `Aviso al socio` del log.

## 14. Configuración

- **Dependencias:** ninguna nueva. El `pom.xml` no cambió.
- **Parámetros** (`reservas.yml`, Anexo A.7; el archivo no cambió):
  - `reevaluacion.cron`: `0 0 * * * *`, y `0 * * * * *` en el perfil `demo`. Lo lee el `@Scheduled`.
  - `reevaluacion.cancelacion-clima-horas`: 24, con `ReevaluacionProperties`.
- **Parámetro de C que se usa:** `factibilidad.pronostico-alcance-dias`, 16, con `FactibilidadProperties`.
- **Apagar la tarea:** `reevaluacion.cron=-`, el valor con el que Spring apaga un `@Scheduled`. Los `@SpringBootTest` que escriben reservas lo usan (decisión 0017, punto 12).
- **Variables y puertos:** sin cambios.
- **Tests:** Docker Desktop corriendo (Testcontainers con `postgres:17`).
- **Si `clean` falla al borrar `target`:** en la máquina de la autora, con VS Code abierto, `clean` falló una vez, sin ejecutar ningún test, y pasó al reintentar. Lo más probable es la extensión de Java de VS Code, sin confirmar.

## 15. Integración con el resto

**Contratos que usa,** sin cambiarlos: `EvaluadorFactibilidad`, `EquipamientoClient`, `ReasignacionService`, `CierreService`, `NochePublicaService`, `AvisoService` y los métodos de `Reserva` (A.6), más `buscarPorId` (decisión 0015).

**Lo que agrega** ("Adiciones (decisión 0017)" en `docs/contratos/interfaces-observaciones.md`): `futurasActivas`, `reacomodosEmpezados` y `equiposConReservasFuturas` en `ReservaConsultas`. A y B no tienen que cambiar nada.

**Avisos:**

- **Para A:** al integrar `NochePublicaService`, quita su `@Lazy` y su `TODO` de `ReevaluacionService`, con D como revisora. D le pide un método nuevo para R20 como red de seguridad (sección 17).
- **Para B:** `procesarEquipoNoOperativo`, `reintentar` y `cerrarAutomaticamente` se llaman sin transacción, y `reintentar` recibe una reserva leída fuera de una transacción (MR !31). B ya quitó el `@Lazy` de `ReasignacionService` y puso `reevaluacion.cron=-` en sus tests (MR !28). Falta que actualice la consecuencia de su 0018 que dice "falta acordarlo con D".
- **Para las cuatro:** un `@SpringBootTest` nuevo que escriba reservas lleva `reevaluacion.cron=-`.

**Lo que resuelve de la tarea 4:** las excepciones de R15 ya se pueden dar con datos reales en el caso de CLIMA_DESFAVORABLE. El documento 04 lo tenía como limitación.

**Lo que resuelve de la tarea 2:** cómo se combinan las advertencias (decisión 0008, punto 8).

**Qué NO le corresponde a esta tarea:** la reasignación y el cierre (B), R19, R20 y la finalización de noches (A), y las reglas de factibilidad (C).

## 16. Relación con el enunciado

- **Colaboración real entre servicios:** la tarea consulta a ms-equipamiento y es la red de seguridad del aviso que manda ese servicio (proceso C).
- **Qué pasa si una API externa falla:** Open-Meteo caído agrega una advertencia y nunca cancela; Horizons caído mantiene la reserva condicional (dominio §8).
- **Nivel de desafío:** una de las dos tareas programadas del dominio, con ventanas de tiempo, una transacción por reserva y aislamiento de errores.
- **Patrones:** usa el State de la tarea 2: todos los cambios de estado pasan por los métodos de `Reserva`.
- **Parámetros configurables:** el cron y la ventana de 24 h se cambian sin tocar el código.

## 17. Limitaciones y pendientes

- **R20 como red de seguridad, pendiente con A.** `NochePublicaService` no tiene ningún método para revisar los equipos de las noches. Hasta que A agregue uno, solo quedan cubiertos los equipos que además tienen reservas futuras, si la reasignación real de B llama a `quitarEquipo` como pide el plan. El aviso de ms-equipamiento sigue siendo el camino principal.
  - **Resuelto en `0028-noches-r19-r20.md`, punto 1 (MR !66 de A):** la revisión de los equipos de las noches va dentro de `evaluarNochesProximas()`, que la reevaluación ya llama en cada pasada, sin método nuevo ni cambio en el Anexo A.6.
- **`@Version` en `Reserva`: resuelto en el documento 06 (decisión 0020).** Si la reserva cambió mientras se evaluaba, el guardado falla, la reserva queda como la dejó el socio y se revisa en la pasada siguiente.
- **`@Lazy` temporal.** Sin el perfil `fake`, las noches no tienen bean, así que esos pasos registran un error con stack trace en cada pasada: cada minuto en el perfil `demo`. La pasada sigue. Lo quita A al integrar su implementación (decisión 0017, punto 11). El de la reasignación ya no está (MR !28).
  - **Resuelto en el MR !66 de A:** `ReevaluacionService` ya no tiene `@Lazy` ni su `TODO`, y en el código de ms-observaciones no queda ninguna `UnsupportedOperationException`. Lo prueban `NochesEnLaReevaluacionTest`, que corre una pasada con el `NochePublicaServiceImpl` real y controla que el log no tenga esa excepción, y `ArranqueTest.sinPerfilFakeUnaPasadaNoLanzaNada`.
- **Tests de B con el cron activo: resuelto.** B puso `reevaluacion.cron=-` en `CierreAutomaticoTest`, `CierreFlujoTest`, `CierreSesionPersistenciaTest` y `CierreSinSociosClientTest` (MR !28).
- **Cierre automático: 24 h exactas.** Una reserva que terminó hace exactamente 24 h se cierra en la vuelta siguiente, como dice la decisión 0008, punto 4. El pedido original citaba C.9, que es inclusivo.
- **`RIESGO_ROCIO` cuando R11 rechaza.** El evaluador no la informa en un rechazo, así que se quita aunque la humedad siga alta. Es coherente con cómo evalúa C, y no se corrige en esta tarea.
- **Conexión retenida durante Horizons y Open-Meteo: resuelto en el documento 06 (decisión 0020).** El evaluador corre sin transacción, y la reserva se guarda al final en una transacción corta. El reintento de la reasignación ya no retenía ninguna desde el MR !31.
- **Una pasada lenta atrasa la siguiente.** Si las APIs tardan, la pasada puede durar más que el intervalo, sobre todo en `demo`. Spring no las superpone: la siguiente espera, porque hay un solo hilo de tareas.
  - **Corregido en el MR !82 ([documento 16](16-pendientes-documentacion.md), sección 17):** la siguiente no espera: se saltea. Spring calcula el próximo disparo recién cuando termina la pasada, y elige la primera hora del cron posterior al fin. Por ejemplo, en el demo: si una pasada empieza a las 10:00:00 y termina a las 10:01:20, la próxima corre a las 10:02:00, y la de las 10:01:00 no corre ni queda en cola. Tampoco se superponen, y no depende de cuántos hilos haya: el próximo disparo se programa después de terminar.
- **Una reserva queda sin evaluar si su equipo no figura operativo.** Si ms-equipamiento está caído mucho tiempo, R14 no se aplica a esas reservas hasta que vuelva. Nunca se cancela por eso.
- **Colección E2E.** Los recorridos del Hito 3a quedan para cuando estén las implementaciones reales de A y B (plan 8.2, etapa 8).
  - **Resuelto en el MR !65 ([documento 10](10-proceso-b-e2e.md)):** la colección `docs/pruebas/proceso-b/` recorre los seis criterios, incluido V7, por el Gateway y con el perfil `demo`, en verde el 10/11/2026.
- **Plan 10.1, fila 16.** Sigue como "Pendiente": se actualiza en el hito.
