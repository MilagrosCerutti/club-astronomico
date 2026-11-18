# Proceso A · Crear una reserva

Escribe: Trinidad Iglesias (C) · Revisa: Valentina Bolaño (D) (plan 7.4) · Código de `develop` al 13/11/2026 · Tarea: C.3

Recorrido de punta a punta del proceso A del dominio (§6, pasos 1 a 7). Sigue la creación de una reserva desde que la persona obtiene el JWT hasta que recibe el resultado. El orden de controles es el de C.2 y la decisión 0013.

## Piezas

| Pieza | Servicio y responsabilidad en este recorrido |
|---|---|
| Keycloak, realm `club` | Autentica a la persona y entrega un JWT. El `sub` identifica al socio y sus roles habilitan la operación. |
| API Gateway | Valida el JWT y enruta `/api/reservas/**` a ms-observaciones; reenvía el encabezado `Authorization`. |
| [`ReservaController`](../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/reserva/ReservaController.java) | Recibe `POST /api/reservas`, valida el cuerpo, exige rol SOCIO y pasa el `sub` del JWT a `ReservaService`. |
| [`ReservaService`](../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/reserva/ReservaService.java) | Orquesta R13, R17, catálogo, equipo, socio, factibilidad y guardado. |
| `CatalogoService` | Busca el objeto y el sitio en la base de ms-observaciones; aporta la categoría para R5. |
| `EquipamientoClient` y `SociosClient` | Consultan servicios internos con reintentos y circuit breaker. En estos GET reenvían el JWT de la persona. |
| `EvaluadorFactibilidad` | Consulta cielo y clima; convierte datos o fallas externas en un veredicto conforme a A.6. |
| `Reserva` y `AvisoService` | Aplican el estado CONFIRMADA o CONDICIONAL y guardan la reserva junto con el aviso. |

## Flujo de ejecución

1. **La persona obtiene un JWT.** Inicia sesión en el realm `club` mediante el cliente `club-web`. El JWT contiene su `sub` y el rol SOCIO. Obtener el token es previo al pedido de reserva.
2. **Envía la solicitud.** El cliente hace `POST /api/reservas` al Gateway con `Authorization: Bearer <JWT>` y un JSON con `equipoId`, `objetoId`, `sitioId`, `inicio` y `fin`. Los campos `inicio` y `fin` se interpretan como `Instant` y se guardan en UTC; se aceptan con cualquier offset. Ambos deben caer en un minuto exacto (sin segundos ni fracciones de segundo), condición que valida el `@Valid` del cuerpo.
3. **El Gateway valida y enruta.** Comprueba el JWT como resource server y usa la ruta `reservas` hacia ms-observaciones. La ruta no quita ni cambia `Authorization`, por lo que el servicio recibe el mismo JWT.
4. **El controller valida rol y cuerpo.** `ReservaController.crear` exige SOCIO con `@PreAuthorize`, valida `ReservaPedido` y toma `jwt.getSubject()` como identidad. El socio no se elige en el JSON.
5. **`ReservaService` aplica los controles en orden.** El primer control que falla determina la respuesta:

   | Orden | Control | Datos y resultado si no pasa |
   |---:|---|---|
   | 1 | Validación del cuerpo y R13 | Antes de entrar al servicio, `@Valid` devuelve 400 `VALIDACION` si faltan campos, si algún instante no cae en un minuto exacto o si `inicio` no es anterior a `fin` (validación `inicioAnteriorAlFin`, que usa `FranjaHoraria`). Después, `ValidadorTurno.validar` controla anticipación y duración; si fallan, responde 422 `R13_ANTICIPACION` o `R13_DURACION`. |
   | 2 | R17, `ReservaConsultas` y `NocheConsultas` | Busca superposición con reservas activas y noches públicas. Si encuentra una: 409 `SOLAPAMIENTO`. No hace todavía llamadas a otros servicios. |
   | 3 | Catálogo | Busca objeto y sitio. Si falta uno: 404 `OBJETO_NO_ENCONTRADO` o `SITIO_NO_ENCONTRADO`. La categoría del objeto se usa para R5. |
   | 4 | ms-equipamiento y R5 | `EquipamientoClient.obtenerEquipo` llama `GET /internal/equipos/{id}`; `ReservaService` verifica que el equipo exista, esté operativo, no sea accesorio y sea apto para la categoría. Equipo inexistente: 404 `EQUIPO_NO_ENCONTRADO`; indisponibilidad: 503 `SERVICIO_NO_DISPONIBLE`; equipo no operativo: 422 `R5_EQUIPO_NO_OPERATIVO`; accesorio o equipo no apto para la categoría: 422 `R5_EQUIPO_NO_APTO`. |
   | 5 | ms-socios: R1, R3 y R2 | `SociosClient.consultarElegibilidad` llama `GET /internal/socios/{sub}/elegibilidad` con la habilitación requerida. En orden: socio activo, cuota al día y sin suspensión (R1); habilitación requerida (R3); cupo semanal disponible (R2). Un socio que no existe se traduce a 422 R1; si ms-socios no responde: 503 `SERVICIO_NO_DISPONIBLE`. |
   | 6 | Cielo y clima: R8–R11 | `EvaluadorFactibilidad.evaluar` consulta las efemérides y el pronóstico. Incumplir R8 (`R8_ALTURA_MINIMA`), R9 (`R9_SOL_ALTO`), R10 (`R10_LUNA_DESFAVORABLE`) o los límites de nubosidad/viento de R11 (`R11_CLIMA_DESFAVORABLE`) rechaza la creación con 422. La humedad en el umbral no rechaza: R11 agrega `RIESGO_ROCIO`, el resultado sigue FACTIBLE y la reserva queda CONFIRMADA. Datos externos ausentes, inválidos o fuera de alcance pueden dejarla CONDICIONAL según A.6; `CLIMA_DESFAVORABLE` como advertencia corresponde a la reevaluación, no a la creación. |

6. **Aplica el resultado y persiste.** Con FACTIBLE, el State deja la reserva CONFIRMADA; con un resultado verificable pendiente, la deja CONDICIONAL. `ReservaService` guarda y registra el aviso en una transacción corta, después de las consultas remotas. Una llamada fallida antes de ese punto no crea la reserva.
7. **Devuelve la respuesta.** Si se creó, `ReservaController` responde 201 Created con el `ReservaDTO` y la ubicación `/api/reservas/{id}`. Si un control rechaza, el Gateway devuelve el HTTP y el ProblemDetail producidos por ms-observaciones.

## Token que viaja en cada llamada

- **Cliente → Gateway → ms-observaciones:** el JWT de la persona, en `Authorization: Bearer`. El Gateway y ms-observaciones lo validan. `sub` identifica al socio; no se acepta un `socioId` del cuerpo.
- **ms-observaciones → ms-equipamiento:** la consulta de equipo es GET. `TokenInterceptor` reenvía el JWT de la persona que inició el pedido.
- **ms-observaciones → ms-socios:** la consulta de elegibilidad también es GET y reenvía ese mismo JWT. La identidad consultada se toma del `sub`.
- **ms-observaciones → Horizons y Open-Meteo:** son llamadas a proveedores externos; no se envía el JWT del socio ni el token de `club-servicio`.
- **Catálogo y persistencia:** son lecturas y escritura locales de ms-observaciones, no llamadas HTTP entre servicios.

## Resultados representativos de la colección

La colección reúne pedidos de preparación, proceso, escenarios manuales y limpieza. Sus pedidos y aserciones están en la [`colección del proceso A`](../pruebas/proceso-a/opencollection.yml); la tabla [Qué prueba del proceso A en el README](../../README.md#proceso-a-crear-una-reserva) resume la cobertura completa.

| Resultado esperado | Pedido de referencia | Qué demuestra |
|---|---|---|
| 201 `CONFIRMADA` | [`01-hito-1/01-confirmada.yml`](../pruebas/proceso-a/01-hito-1/01-confirmada.yml) | Pasan los controles y cielo y clima dan FACTIBLE con los fixtures de la franja fija. |
| 201 `CONDICIONAL` | [`01-hito-1/02-condicional.yml`](../pruebas/proceso-a/01-hito-1/02-condicional.yml) | La falta de datos verificables deja la reserva CONDICIONAL. |
| 422 `R8_ALTURA_MINIMA` | [`01-hito-1/03-r8-altura-minima.yml`](../pruebas/proceso-a/01-hito-1/03-r8-altura-minima.yml) | El objeto no supera la altura mínima; no se crea una reserva. |
| 409 `SOLAPAMIENTO` | [`01-hito-1/04-solapamiento.yml`](../pruebas/proceso-a/01-hito-1/04-solapamiento.yml) | R17 detecta el mismo equipo y franja antes de consultar otros servicios. |
| 422 `R1_SOCIO_NO_HABILITADO` | [`05-r1-socio-moroso/02-r1-cuota-atrasada.yml`](../pruebas/proceso-a/01-hito-1/05-r1-socio-moroso/02-r1-cuota-atrasada.yml) | El socio moroso falla R1. |
| 422 `R3_SIN_HABILITACION` | [`01-hito-1/06-r3-sin-habilitacion.yml`](../pruebas/proceso-a/01-hito-1/06-r3-sin-habilitacion.yml) | La habilitación del socio no alcanza para el equipo. |
| 422 `R2_CUPO_AGOTADO` | [`07-r2-socio-inicial/03-r2-cupo-agotado.yml`](../pruebas/proceso-a/01-hito-1/07-r2-socio-inicial/03-r2-cupo-agotado.yml) | La primera reserva consume el cupo semanal y la siguiente es rechazada. |
| 422 `R5_EQUIPO_NO_APTO` | [`01-hito-1/08-r5-equipo-no-apto.yml`](../pruebas/proceso-a/01-hito-1/08-r5-equipo-no-apto.yml) | El Refractor no sirve para observar M31. |
| 422 `R5_EQUIPO_NO_OPERATIVO` | [`09-r5-equipo-no-operativo/04-r5-equipo-no-operativo.yml`](../pruebas/proceso-a/01-hito-1/09-r5-equipo-no-operativo/04-r5-equipo-no-operativo.yml) | El Dobson B, previamente roto en esa carpeta, no puede reservarse. |
| 503 `SERVICIO_NO_DISPONIBLE` | [`02-manual/01-socios-detenido-503.yml`](../pruebas/proceso-a/02-manual/01-socios-detenido-503.yml) | Con ms-socios detenido, vencen los reintentos y no se guarda la reserva; se ejecuta manualmente. |
| 201 `CONDICIONAL` con `CIELO_SIN_VERIFICAR` | [`02-manual/03-horizons-sin-soe-v3b.yml`](../pruebas/proceso-a/02-manual/03-horizons-sin-soe-v3b.yml) | Horizons no entrega `$$SOE`; el pedido queda CONDICIONAL. |
| 201 `CONDICIONAL` con `CLIMA_SIN_VERIFICAR` | [`02-manual/04-openmeteo-sin-verificar.yml`](../pruebas/proceso-a/02-manual/04-openmeteo-sin-verificar.yml) | Open-Meteo no permite verificar el clima; el pedido queda CONDICIONAL. |
| 422 `R8_ALTURA_MINIMA` (V9) | [`02-manual/02-v9-traceid.yml`](../pruebas/proceso-a/02-manual/02-v9-traceid.yml) | La aserción funcional espera R8; el criterio V9 se verifica con el mismo `traceId` en los logs. |

Los escenarios de Horizons y Open-Meteo y V9 son pedidos manuales; la fila de 503 también requiere detener ms-socios. La tabla del README describe el recorrido completo, incluidos los pasos de preparación y limpieza.

## Diagrama de secuencia

```mermaid
sequenceDiagram
    autonumber
    actor Socio
    participant KC as Keycloak (club)
    participant G as API Gateway
    participant C as ReservaController
    participant S as ReservaService
    participant DB as PostgreSQL / catálogo
    participant E as ms-equipamiento
    participant A as ms-socios
    participant F as EvaluadorFactibilidad
    participant H as Horizons
    participant M as Open-Meteo

    Socio->>KC: Inicia sesión con club-web
    KC-->>Socio: JWT (sub + rol SOCIO)
    Socio->>G: POST /api/reservas + Bearer JWT
    G->>G: Valida JWT y resuelve ruta reservas
    G->>C: Reenvía POST y Authorization
    C->>C: @Valid + @PreAuthorize SOCIO, toma sub
    C->>S: crear(sub, pedido)
    S->>S: R13 (ValidadorTurno)
    S->>DB: R17: buscar reserva activa y noche comprometida
    alt R17 encuentra superposición
        S-->>C: 409 SOLAPAMIENTO
        C-->>G: ProblemDetail 409
        G-->>Socio: 409
    else R17 libre
        S->>DB: Buscar objeto y sitio (404 si faltan)
        S->>E: GET /internal/equipos/{id} + Bearer JWT
        alt ms-equipamiento no disponible
            E-->>S: Falla tras reintentos
            S-->>C: 503 SERVICIO_NO_DISPONIBLE
            C-->>G: ProblemDetail 503
            G-->>Socio: 503
        else ms-equipamiento disponible
            E-->>S: Estado, tipo, aptitud y habilitación requerida
            S->>S: R5
            S->>A: GET /internal/socios/{sub}/elegibilidad + Bearer JWT
            alt ms-socios no disponible
                A-->>S: Falla tras reintentos
                S-->>C: 503 SERVICIO_NO_DISPONIBLE
                C-->>G: ProblemDetail 503
                G-->>Socio: 503
            else ms-socios disponible
                A-->>S: Estado, habilitación y cupo
                S->>S: R1, R3 y R2
                S->>F: evaluar(objeto, sitio, franja, umbral de viento)
                F->>H: Consulta de efemérides (sin JWT del socio)
                H-->>F: Posiciones o falla externa
                F->>M: Consulta de pronóstico (sin JWT del socio)
                M-->>F: Muestras o falla externa
                F-->>S: Combina cielo y clima según A.6
                alt NO_FACTIBLE (por ejemplo, R8)
                    S-->>C: Excepción de regla 422, sin guardar
                    C-->>G: ProblemDetail 422
                    G-->>Socio: 422
                else FACTIBLE, CONFIRMADA (con RIESGO_ROCIO si la humedad llega al umbral)
                    S->>DB: Guardar CONFIRMADA
                    S->>S: Registrar aviso en la transacción
                    S-->>C: ReservaDTO
                    C-->>G: 201 Created + Location
                    G-->>Socio: 201 + ReservaDTO
                else Fuente sin verificar o fuera de alcance
                    S->>DB: Guardar CONDICIONAL según A.6
                    S->>S: Registrar aviso en la transacción
                    S-->>C: ReservaDTO
                    C-->>G: 201 Created + Location
                    G-->>Socio: 201 + ReservaDTO
                end
            end
        end
    end
```

Si la validación del cuerpo falla, el flujo termina con 400 `VALIDACION`; si falla R13, R17, catálogo, R5, R1, R3 o R2, termina en ese control. La indisponibilidad de ms-equipamiento o ms-socios termina en 503 antes de guardar. Una falla de Horizons u Open-Meteo sigue la rama condicional definida por A.6; humedad en el umbral agrega `RIESGO_ROCIO` y mantiene la reserva CONFIRMADA.

## Fuentes

- Dominio v4, §6 y §8; plan v2, anexos A.4–A.7 y C.2.
- Decisión [0013 · Proceso A](../decisiones/0013-proceso-a-reservas.md).
- Implementación de D: [`ReservaController`](../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/reserva/ReservaController.java), [`ReservaService`](../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/reserva/ReservaService.java) y [`TokenInterceptor`](../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/config/TokenInterceptor.java).
- Diseño del Gateway: [`application.yml`](../../api-gateway/src/main/resources/application.yml) y [`SeguridadConfig`](../../api-gateway/src/main/java/ar/edu/utn/frc/club/gateway/config/SeguridadConfig.java).
- Contexto de D: [`03 · Crear y modificar`](../integrantes/d/03-proceso-a-crear-modificar.md) y [`06 · Reserva y versión`](../integrantes/d/06-reserva-version.md).
- Pruebas manuales y E2E: [`colección del proceso A`](../pruebas/proceso-a/opencollection.yml).

La ruta del Gateway y la separación entre controller y servicio siguen la arquitectura explicada en los apuntes 19 (API Gateway) y 15 (Spring Boot). El apunte orienta la explicación; para reglas, orden y contratos prevalecen el dominio, el plan y la decisión 0013.



