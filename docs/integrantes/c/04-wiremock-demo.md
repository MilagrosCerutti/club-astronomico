# 04 Demo local con WireMock
Autora: María Trinidad Iglesias · MR: en revisión en GitLab · Estado: implementado; escenarios reproducibles con fixtures fijos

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
Comprobar sintaxis con `docker compose -f docker-compose.yml -f docker-compose.demo.yml config --quiet`. Para el escenario despejado, iniciar el stack demo y consultar por el flujo del Gateway; esperar FACTIBLE solo si el objeto, sitio y franja coinciden con las fechas de los fixtures. Los tests unitarios verifican las reglas; el recorrido completo se informa aparte.

## 14. Configuración
En PowerShell se puede seleccionar escenario así:
```powershell
$env:DEMO_HORIZONS_URL = 'http://wiremock:8080/horizons/despejado'
$env:DEMO_OPENMETEO_URL = 'http://wiremock:8080/open-meteo/despejado'
docker compose -f docker-compose.yml -f docker-compose.demo.yml up -d --build
```
Los fixtures corresponden al 20/10/2026 y un turno entre 08:30 y 09:30 UTC. El desfase del reloj demo debe dejar la evaluación dentro de ese intervalo.

## 15. Integración con el resto
El perfil demo redirige los mismos clientes HTTP usados en producción. No reemplaza el Gateway ni los controladores; solo sustituye el origen de datos externos.

## 16. Relación con el enunciado
Aporta una forma reproducible de probar el comportamiento de las reglas y la integración de los clientes externos, sin depender de respuestas variables de Internet.

## 17. Limitaciones y pendientes
Las efemérides son estáticas y válidas para el horario indicado; el reloj demo debe alinearse con ellas. En esta rama todavía no hay un endpoint HTTP de reserva que dispare la evaluación (solo está `/api/reservas/ping`), y `ms-socios` no tiene Dockerfile. Por eso aquí se verificaron directamente los tres mappings de WireMock, pero queda pendiente obtener FACTIBLE a través del Gateway cuando estén integrados los endpoints y servicios del equipo.
