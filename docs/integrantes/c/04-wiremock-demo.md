# 04 Demo local con WireMock
Autora: María Trinidad Iglesias · MR: fusionado a develop · Estado: implementado; escenarios reproducibles con fixtures fijos

## 1. Objetivo funcional
Poder probar llamadas a Horizons y Open-Meteo sin depender de Internet ni esperar que el cielo real coincida con el caso deseado.

## 2. Relación con el dominio
Los escenarios permiten observar una evaluación normal, un objeto bajo, una respuesta de Horizons mal formada, clima nublado y pronóstico fuera de alcance. La salida se relaciona con R8-R12.

## 3. Responsabilidad arquitectónica
WireMock es una herramienta de desarrollo y prueba. Se agrega solo al compose demo y no cambia el despliegue normal ni publica un puerto adicional.

## 4. Decisiones de diseño
El escenario de cielo despejado distingue el parámetro `COMMAND` de Horizons: objeto (`499`), Sol (`10`) y Luna (`301`) reciben respuestas independientes. El mismo path de WireMock se conserva, pero no se reutiliza la respuesta de Marte para los otros cuerpos. Cada fixture cubre los tres instantes muestreados.

## 5. Estructura de archivos
| Archivo | Estado | Responsabilidad |
|---|---|---|
| `docker-compose.demo.yml` | Nuevo | Agregar WireMock y configurar URLs del perfil demo. |
| `infra/wiremock/mappings/*.json` | Nuevos | Relacionar path y `COMMAND` con cada respuesta. |
| `infra/wiremock/__files/horizons/*.json` | Nuevos | Posiciones por escenario y cuerpo. |
| `infra/wiremock/__files/open-meteo/*.json` | Nuevos | Respuestas de clima. |

## 6. Explicación del código
Compose inicia WireMock en la red privada `club-net` y pasa a `ms-observaciones` las URLs elegidas por variables de entorno. WireMock compara el path y, para Horizons despejado, el parámetro `COMMAND`; luego devuelve el fixture asociado. Open-Meteo tiene mappings independientes por escenario.

## 7. Flujo de ejecución
```mermaid
flowchart LR
  P[Postman o cliente] --> G[Gateway]
  G --> O[ms-observaciones]
  O --> W[WireMock por red interna]
  W -->|fixture del comando| O
  O --> G
  G --> P
```

## 8. Interacciones
WireMock solo atiende solicitudes dentro de Docker. `DEMO_HORIZONS_URL` y `DEMO_OPENMETEO_URL` seleccionan el path. No se envía token a WireMock para las APIs públicas simuladas; la llamada de Postman al Gateway sí requiere el JWT y el rol permitido por el endpoint.

## 9. Persistencia
No aplica: los fixtures son archivos montados como solo lectura; WireMock no guarda datos de negocio.

## 10. Validaciones y reglas
Los fixtures de Horizons incluyen inicio, muestra intermedia y fin del turno. La ruta despejada devuelve para el Sol elevación menor a los límites de R9 y para la Luna elevación bajo el horizonte, aunque su iluminación sea alta. El escenario bajo conserva elevación del objeto por debajo de R8.

## 11. Manejo de errores
`sin-soe` devuelve una respuesta sin tabla; el parser la rechaza y el evaluador informa cielo sin verificar. El escenario `fuera-de-alcance` no cubre todas las horas; R12 devuelve un resultado condicional. WireMock devuelve respuestas de muestra, no simula por sí mismo errores de red.

## 12. Seguridad
No se publica el puerto de WireMock en el host. Solo los contenedores de la red del compose pueden resolver el nombre `wiremock`.

## 13. Pruebas
La sintaxis del compose se verificó el 02/11/2026. El 03/11/2026 se reconstruyó el stack demo y sus siete contenedores quedaron saludables. `ms-observaciones` usó un desfase de reloj temporal para evaluar el turno de los fixtures del 20/10/2026. El 20/11/2026 se completó el recorrido entero por el Gateway. Con el reloj demo puesto en el 20/10/2026 a las 04:30 UTC, cuatro horas antes del turno y dentro de la anticipación de R13, `socio.pleno` pidió `POST /api/reservas` con el Refractor 80 mm (equipo 2), Marte (objeto 2), el sitio 1 y el turno de 08:30 a 09:30 UTC del 20/10/2026. El token se obtuvo con Authorization Code + PKCE contra `club-web`, como fija el plan 2.8. La respuesta fue 201 con `Location: /api/reservas/1`, estado `CONFIRMADA`, `ultimaEvaluacion.veredicto` igual a `FACTIBLE`, sin advertencias y con la evaluación fechada a las 04:34:14 UTC del reloj demo. En el log de `ms-observaciones` quedaron las tres llamadas externas con su traceId: dos a Horizons, por el objeto y por el Sol, y una a Open-Meteo. La Luna no se consulta porque Marte es BRILLANTE y R10 solo mira el cielo profundo.

## 14. Configuración
En PowerShell se puede seleccionar escenario así:
```powershell
$env:DEMO_HORIZONS_URL = 'http://wiremock:8080/horizons/despejado'
$env:DEMO_OPENMETEO_URL = 'http://wiremock:8080/open-meteo/despejado'
docker compose -f docker-compose.yml -f docker-compose.demo.yml up -d --build
```
Los fixtures corresponden al 20/10/2026 y un turno entre 08:30 y 09:30 UTC. El desfase del reloj demo debe dejar la evaluación dentro de ese intervalo. Como depende del día en que se corre, conviene calcularlo; en Git Bash, el valor que deja el reloj cuatro horas antes del turno sale así:
```bash
OFF=$(( $(date -u -d '2026-10-20T04:30:00Z' +%s) - $(date -u +%s) ))
DEMO_DESFASERELOJ="PT${OFF}S" docker compose -f docker-compose.yml -f docker-compose.demo.yml up -d --build
```
El `PT25H` que el compose trae por omisión solo servía en los días previos al turno de los fixtures.

## 15. Integración con el resto
El perfil demo redirige los mismos clientes HTTP usados en producción. No reemplaza el Gateway ni los controladores; solo sustituye el origen de datos externos.

## 16. Relación con el enunciado
Aporta una forma reproducible de probar el comportamiento de las reglas y la integración de los clientes externos, sin depender de respuestas variables de Internet.

## 17. Limitaciones y pendientes
Las efemérides son estáticas y válidas para el horario indicado; el reloj demo debe alinearse con ellas. `ReservaController` y el Dockerfile de `ms-socios` ya están en `develop`, así que el flujo está disponible para probarse. El recorrido de una reserva `FACTIBLE` desde el Gateway quedó ejecutado y registrado el 20/11/2026 (sección 13). Como los fixtures tienen fecha fija, cada corrida necesita recalcular el desfase del reloj (sección 14).
