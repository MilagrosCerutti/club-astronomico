# Proceso B · Reevaluación horaria

Escribe: Trinidad Sivoff (A) · Revisa: Valentina Bolaño (D) (plan 7.4) · Código de `develop` al 14/11/2026 (`a444362`) · Tarea: A.6 · Cómo se escribió: `docs/integrantes/a/15-proceso-b.md`

Recorrido de punta a punta del proceso B del dominio (§6, pasos 1 a 7): la tarea que, una vez por hora, revisa las reservas y las noches públicas sin que nadie lo pida. Sigue una pasada por `ReevaluacionTarea` → `ReevaluacionService` → `ReevaluadorReserva`, en el orden de `0017-reevaluacion-horaria.md`, punto 2. Cada paso nombra la clase y el método que lo hacen, para seguirlo con el código abierto.

**La idea en una frase:** una reserva se hace hasta 30 días antes y, mientras tanto, el pronóstico cambia, un equipo se rompe o una API caída vuelve a responder. La pasada completa lo que faltaba verificar, cancela sin penalidad cuando corresponde, nunca cancela por falta de datos, y además dispara lo que no le toca hacer a ella: la reasignación y el cierre automático (B) y las noches (A).

## Piezas

Rutas: `ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/…`. La columna "Paso" es el de la pasada (0017, punto 2), que se explica en la sección siguiente.

| Pieza | Paquete | Dueña | Qué hace en el proceso B | Paso |
|---|---|---|---|---|
| [`ReevaluacionTarea`](../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/reevaluacion/ReevaluacionTarea.java) | `reevaluacion/` | D | Tiene el `@Scheduled(cron = "${reevaluacion.cron}")`. Solo llama a `ReevaluacionService.ejecutar` | Disparo |
| [`ReevaluacionConfig`](../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/reevaluacion/ReevaluacionConfig.java) | `reevaluacion/` | D | `@EnableScheduling`, fuera de la clase principal | Disparo |
| [`ReevaluacionService`](../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/reevaluacion/ReevaluacionService.java) | `reevaluacion/` | D | Orquesta la pasada, sin transacción: toma un solo `ahora`, corre los pasos protegidos con `paso(...)`, revisa los equipos, reintenta los reacomodos y deja la línea de V7 del cierre automático | 1 a 5 |
| [`ReevaluadorReserva`](../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/reevaluacion/ReevaluadorReserva.java) | `reevaluacion/` | D | Una sola reserva: R16, o cielo, clima y advertencias. La cambia en memoria y la guarda y avisa al final, en una transacción corta | 1 y 3 |
| [`ReevaluacionProperties`](../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/reevaluacion/ReevaluacionProperties.java) | `reevaluacion/` | D | `reevaluacion.cancelacion-clima-horas` (R14). Sin la clave, el servicio no arranca | 3 |
| `ReservaConsultas` y `ReservaComandos` | `reserva/` | D | Las lecturas de la pasada (`reacomodosEmpezados`, `equiposConReservasFuturas`, `futurasActivas`, `pendientesDeCierre`, `buscarPorId`) y el guardado | 1 a 4 |
| `Reserva` y los `Estado…` | `reserva/` | D | Las transiciones del State: `cancelar`, `confirmar`, `registrarEvaluacion` | 1 y 3 |
| `AvisoService` | `aviso/` | D | El aviso al socio (y la línea "Aviso al socio …" en el log) | 1 y 3 |
| [`EquipamientoClientImpl`](../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/cliente/equipamiento/EquipamientoClientImpl.java) y `EquipamientoHttp` | `cliente/equipamiento/` | B | `GET /internal/equipos/{id}`, con reintentos y circuit breaker. Lo que queda sin respuesta lo traduce a `ServicioNoDisponibleException` | 2 y 5 |
| [`TokenInterceptor`](../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/config/TokenInterceptor.java) y `ClientesHttpConfig` | `config/` | B | Eligen el token de cada llamada (en la pasada no hay persona: `club-servicio`) y ponen los timeouts de 3 s | 2 y 5 |
| [`EvaluadorFactibilidadImpl`](../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/factibilidad/EvaluadorFactibilidadImpl.java) (`EvaluadorFactibilidad`) | `factibilidad/` | C | `evaluarCielo` (Horizons y cálculo local) y `evaluarClima` (Open-Meteo). Una falla externa la convierte en un veredicto `…_SIN_VERIFICAR`, no en una excepción | 3 y 5 |
| [`ReasignacionServiceImpl`](../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/reasignacion/ReasignacionServiceImpl.java) (`ReasignacionService`) | `reasignacion/` | B | `procesarEquipoNoOperativo(equipoId)` y `reintentar(reserva)` | 2 y 3 |
| [`CierreServiceImpl`](../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/cierre/CierreServiceImpl.java) (`CierreService`) | `cierre/` | B | `cerrarAutomaticamente(ahora)` | 4 |
| [`NochePublicaServiceImpl`](../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/noche/NochePublicaServiceImpl.java) (`NochePublicaService`) | `noche/` | A | `evaluarNochesProximas()` (revisión de equipos, R20 y R19) y `finalizarNochesTerminadas()` | 5 |

**Lo que no participa:** el Gateway y Keycloak como puerta de entrada. La pasada no es un pedido HTTP: nadie la llama desde afuera, y no hay ningún JWT de persona.

## Cuándo corre y quién la dispara

- **El cron:** `reevaluacion.cron` vale `0 0 * * * *` en `reservas.yml`, es decir, en el segundo 0 del minuto 0 de cada hora (Anexo A.7). En el perfil `demo` vale `0 * * * * *`, cada minuto, para ver las transiciones sin esperar (plan 8.5).
- **El hilo:** Spring la corre en `scheduling-1`, sin pedido HTTP ni persona autenticada. Por eso no pasa por el Gateway ni por `SeguridadConfig`, y por eso sus llamadas a otros servicios salen con el token de servicio (sección [Qué token viaja en cada llamada](#qué-token-viaja-en-cada-llamada)).
- **Una pasada por vez:** hay un solo hilo de tareas. Si una pasada tarda más que el intervalo, la siguiente espera; no se superponen (documento 05 de D, sección 17).
- **Por qué dos clases para disparar y orquestar:** `ReevaluacionTarea` separa "cuándo corre" de "qué hace". Así `ReevaluacionService` se prueba llamando a `ejecutar()`, sin esperar al reloj (documento 05, sección 6).
- **Por qué `@EnableScheduling` está en `ReevaluacionConfig`:** los `@WebMvcTest` y `@DataJpaTest` no cargan esa configuración, así que la tarea no corre en ellos. Los `@SpringBootTest` que escriben reservas la apagan con `reevaluacion.cron=-`, el valor con el que Spring desactiva un `@Scheduled`: si no, un test que corre justo a la hora en punto podría ver cambiar sus reservas (0017, punto 12).

## Fuentes

- **Dominio v4:** §6, proceso B (pasos 1 a 7); §5 (R12, R14, R16, R19 y R20); §7 (cachés de Horizons y Open-Meteo); §8 (fallas en la reevaluación y en la reasignación); §11 (State).
- **Plan v2:** 2.2 (tokens), Anexo A.3 (endpoints internos), A.6 (interfaces), A.7 (parámetros y Resilience4j), C.5 (advertencias), C.6 (alcance del pronóstico), C.9 (ventanas de 24 h), 7.4 y 8.5 (perfil `demo`).
- **Decisiones:** `0006-clientes-http-observaciones.md`, `0008-reserva-state.md`, `0015-cierre-sesion.md`, `0017-reevaluacion-horaria.md`, `0018-reasignacion.md`, `0020-reserva-version.md`, `0028-noches-r19-r20.md` y `0029-evento-atrasado.md`.
- **Documentos de D:** 05 (reevaluación horaria), 10 (colección del proceso B) y 12 (validación de properties y los dos WARN de la revisión de equipos). **Recorridos:** `proceso-a.md` (C) y `proceso-c.md` (D).
- **Código:** `develop` al 14/11/2026 (`a444362`). Las clases están en la tabla de [Piezas](#piezas).
