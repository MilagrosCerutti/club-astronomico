# 07 · APIs externas caídas o con respuestas inválidas
Autora: María Trinidad Iglesias (C) · MR !73 (integrado) · Estado: implementación, pruebas automatizadas y escenarios manuales verificados

## 1. Objetivo funcional
Demostrar que Horizons y Open-Meteo funcionan cuando están disponibles y que una caída, un timeout o una respuesta no interpretable no convierten una reserva en confirmada.

## 2. Relación con el dominio
La tarea cubre R12, la etapa 6 del plan y el escenario V3 b): Horizons sin `$$SOE` permite crear la reserva `CONDICIONAL` con `CIELO_SIN_VERIFICAR`; Open-Meteo inválido o caído la deja `CONDICIONAL` con `CLIMA_SIN_VERIFICAR`.

## 3. Responsabilidad arquitectónica
C es dueña de los adaptadores externos y de sus pruebas. El demo cambia el destino con variables de entorno; el compose normal continúa apuntando a las APIs públicas y no depende de WireMock.

## 4. Decisiones de diseño
Los fallos de protocolo, parseo o falta de muestras se traducen a los resultados definidos en A.6/R12. Horizons valida que la respuesta incluya todos los instantes del turno antes de devolverla al proxy de `@Cacheable`; una respuesta incompleta lanza `ErrorRespuestaExterna` y no queda guardada. No se modifican rutas, DTO ni contratos. Las líneas DEBUG en `HorizonsHttp` y `OpenMeteoHttp` aparecen solo cuando hay un miss de caché que llega al cliente HTTP; repetir la misma evaluación permite observar que no se hace otra llamada externa.

## 5. Estructura de archivos
| Archivo | Cambio | Responsabilidad |
|---|---|---|
| `externo/horizons/HorizonsHttp.java`, `externo/openmeteo/OpenMeteoHttp.java` | Modificados | Registrar cada llamada saliente en DEBUG, sin parámetros secretos. |
| `externo/RegistroLlamadasExternas.java` | Nuevo (documento 03) | Interceptor que además registra estado y duración de cada llamada en INFO o WARN. Se agregó después, para seguir el apunte 18 de la cátedra. |
| `docker-compose.demo.yml` | Modificado | Habilitar esos dos loggers en el perfil demo. |
| `EvaluadorFactibilidadImpl.java` | Modificado | Registrar en WARN la causa concreta cuando cielo o clima quedan sin verificar. |
| `OpenMeteoParserTest.java`, `EvaluadorFactibilidadImplTest.java` | Modificados | Cubrir columnas faltantes y timeout traducido a clima sin verificar. |
| `infra/wiremock/mappings/openmeteo-*.json`, `infra/wiremock/__files/open-meteo/*.json` | Nuevos | Respuesta incompleta, valores nulos y demora mayor al timeout. |
| `docs/pruebas/proceso-a/02-manual/03-*.yml`, `04-*.yml`, `05-cache-real/` | Nuevos | Pedidos Bruno para V3 b), falla de Open-Meteo y evidencia de caché con APIs reales. |

## 6. Explicación del código
`@Cacheable` rodea a los adaptadores. En un miss se ejecuta `HorizonsHttp.consultar` u `OpenMeteoHttp.consultar`, que escribe una línea DEBUG antes de llamar a la API. En un hit, Spring retorna la entrada de Caffeine y no vuelve a ejecutar esos métodos. Horizons comprueba también la cobertura temporal completa antes de devolver posiciones, porque el evaluador necesita todos los instantes del turno y una lista parcial no debe contaminar la caché. El parser de Open-Meteo exige las cuatro series horarias con tamaños iguales y sin valores requeridos nulos; un fallo se convierte a `CLIMA_SIN_VERIFICAR` y las fallas externas quedan registradas en WARN con su causa.

## 7. Flujo de ejecución
```mermaid
sequenceDiagram
  participant Cliente
  participant Gateway
  participant Obs as ms-observaciones
  participant Cache as Caffeine
  participant API as Horizons / Open-Meteo / WireMock
  Cliente->>Gateway: POST /api/reservas con JWT
  Gateway->>Obs: reenvía la solicitud
  Obs->>Cache: buscar la clave de la consulta
  alt miss
    Cache->>Obs: no hay entrada
    Obs->>API: llamada HTTP (línea DEBUG)
    API-->>Obs: JSON/texto o error
  else hit
    Cache-->>Obs: devuelve respuesta guardada
  end
  Obs-->>Gateway: 201 CONDICIONAL si la fuente no se verificó
  Gateway-->>Cliente: respuesta
```

## 8. Interacciones
La colección usa `socio.pleno` para los dos casos fallidos. Para demostrar caché real usa dos reservas con el mismo objeto, sitio y franja; cambian solo el equipo. La carpeta emplea `socio.investigador` porque puede usar el telescopio principal y el refractor. Las reservas se crean por el Gateway, como en el proceso A.

## 9. Persistencia
No se agregan entidades ni tablas. Los pedidos manuales pueden crear reservas; antes de repetirlos hay que cancelar las reservas o reiniciar el volumen de Postgres, como indica la colección del proceso A.

## 10. Validaciones y reglas
Los pedidos manuales usan el turno fijo `20/10/2026 08:30–09:30 UTC` del perfil demo para V3 b) y para escenarios WireMock. Para las APIs reales, la primera solicitud de `05-cache-real` genera una franja dinámica cuatro días después del reloj real y la segunda reutiliza esa misma franja; así supera las dos horas mínimas aunque el reloj demo esté adelantado 25 horas. La respuesta puede ser 201 o un rechazo 422 de dominio: ambas indican que la solicitud llegó a la evaluación; los logs DEBUG son la evidencia de llamadas externas reales.

## 11. Manejo de errores
| Situación | Resultado esperado | Evidencia |
|---|---|---|
| Horizons devuelve 200 sin `$$SOE` | `CONDICIONAL`, `CIELO_SIN_VERIFICAR` | Pedido manual V3 b) y prueba del parser/evaluador. |
| Open-Meteo URL inválida | `CONDICIONAL`, `CLIMA_SIN_VERIFICAR` | Pedido manual con destino `127.0.0.1:9`. |
| Open-Meteo omite columnas | `CONDICIONAL`, `CLIMA_SIN_VERIFICAR` | Mapping WireMock y test del parser/evaluador. |
| Open-Meteo devuelve valor nulo | `CONDICIONAL`, `CLIMA_SIN_VERIFICAR` | Mapping WireMock; `OpenMeteoParserTest` ya verifica nulos. |
| Open-Meteo excede 3 s | `CONDICIONAL`, `CLIMA_SIN_VERIFICAR` | Mapping con `fixedDelayMilliseconds: 4000` y test de timeout. |
| Circuito abierto | fuente correspondiente `*_SIN_VERIFICAR` | Tests existentes de `EvaluadorFactibilidadImplTest`. |

## 12. Seguridad
WireMock solo está en el compose demo y no publica su puerto. La colección entra por el Gateway con JWT; las APIs externas no reciben ni el JWT de la persona ni el token de servicio.

## 13. Pruebas
En `ms-observaciones`, `./mvnw clean test` pasó 1.382 pruebas, con 0 fallos, 0 errores y 0 omitidas; incluye los tests de Horizons, Open-Meteo y factibilidad. `docker compose ... config --quiet` validó la configuración y el build oficial empaquetó los cuatro servicios. El stack demo se reconstruyó y sus siete contenedores quedaron healthy. Se completaron las pruebas manuales por Gateway:

- `05-cache-real`: dos solicitudes con la misma consulta (Marte, sitio y franja 17/11/2026 21:00–21:30 UTC), cambiando el equipo. Ambas devolvieron 422 `R8_ALTURA_MINIMA`, por lo que no crearon reservas. Los logs mostraron una llamada a Horizons y una a Open-Meteo en la primera solicitud, y ninguna llamada externa nueva en la segunda: se verificó la reutilización de caché.
- V3 b), Horizons sin `$$SOE`: 201 `CONDICIONAL`, con `CIELO_SIN_VERIFICAR`; la reserva de prueba se canceló con 200 (id 7).
- C.2, Open-Meteo con columnas incompletas: 201 `CONDICIONAL`, con `CLIMA_SIN_VERIFICAR`; la reserva de prueba se canceló con 200 (id 8).
- Al terminar, `ms-observaciones` volvió al estado `healthy` con la configuración demo normal.

## 14. Configuración
Desde PowerShell, en la raíz del repo, cambiar las URLs y recrear el servicio así. Para aislar la prueba de caché de la reevaluación automática del perfil demo, se puede pausar esa tarea programada solo durante la sesión manual; el valor por defecto sigue siendo cada minuto:
```powershell
$env:DEMO_HORIZONS_URL = 'https://ssd.jpl.nasa.gov/api/horizons.api'
$env:DEMO_OPENMETEO_URL = 'https://api.open-meteo.com/v1/forecast'
$env:DEMO_REEVALUACION_CRON = '0 0 0 1 1 *'
docker compose -f docker-compose.yml -f docker-compose.demo.yml up -d --force-recreate ms-observaciones
```
La carpeta `02-manual/05-cache-real` quedó verificada: la primera solicitud genera la franja cuatro días después del reloj real; la segunda la reutiliza. En los logs, las llamadas externas aparecen solo en la primera consulta. Para aislar la caché se pausó el cron durante la prueba; luego se quitaron las variables de escenario y del cron, y se recreó `ms-observaciones`, que quedó `healthy`. La colección registra el desfase del reloj en `docs/pruebas/proceso-a/.env`, archivo local ignorado por Git. Los escenarios de Horizons sin `$$SOE` y Open-Meteo con columnas incompletas se ejecutaron desde Bruno; las reservas se cancelaron con sus solicitudes de limpieza sin borrar el volumen.

## 15. Integración con el resto
No cambia el contrato `EvaluadorFactibilidad`, DTOs ni los endpoints. Los consumidores de reserva y noche siguen recibiendo los veredictos y advertencias de A.6; la tarea solo añade evidencia sobre los adaptadores y su degradación.

## 16. Relación con el enunciado
Demuestra el comportamiento del sistema frente a una API pública externa caída o que responde contenido inesperado, y permite explicar cómo se comprueba el uso de la caché durante la defensa.

## 17. Limitaciones y pendientes
No quedan escenarios manuales de C.2 pendientes para esta entrega: se verificaron la caché real, Horizons sin `$$SOE` y Open-Meteo con columnas incompletas. Los casos automatizados de WireMock y los tests son reproducibles sin depender de Internet. Resta revisar el MR en equipo e incorporar observaciones que surjan de esa revisión.
