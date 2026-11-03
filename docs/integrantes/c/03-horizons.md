# 03 Adaptador de JPL Horizons
Autora: María Trinidad Iglesias · MR: en revisión en GitLab · Estado: implementado y probado; pendiente revisión del equipo

## 1. Objetivo funcional
Obtener posiciones del cielo para los instantes de un turno. El servicio externo JPL Horizons informa elevación, azimut e iluminación; el proyecto convierte esa respuesta a su propio tipo `Posicion`.

## 2. Relación con el dominio
El proveedor entrega datos que permiten evaluar R8 (altura del objeto), R9 (altura del Sol) y R10 (posición e iluminación de la Luna). Si la consulta falla o le falta una muestra, R12 exige dejar el cielo sin verificar y la operación no puede presentarse como confirmada.

## 3. Responsabilidad arquitectónica
Solo `ms-observaciones` consulta JPL. El adaptador vive en `externo.horizons` y oculta del dominio los parámetros HTTP y el formato de respuesta del proveedor.

## 4. Decisiones de diseño
`RestClient` hace la llamada síncrona y el parser procesa el formato de respuesta. `ProveedorEfemerides` entrega tipos propios para que las reglas no dependan de JPL. La firma y unidades están en la decisión 0009, que sigue propuesta para revisión del equipo. La caché de efemérides no vence porque una consulta para los mismos parámetros es determinística según el dominio.

## 5. Estructura de archivos
| Archivo | Estado | Responsabilidad |
|---|---|---|
| `externo/horizons/ProveedorEfemerides.java`, `CoordenadasSitio.java`, `Posicion.java` | Nuevos | Contrato y valores internos. |
| `HorizonsHttp.java`, `HorizonsConfig.java` | Nuevos | Armar el pedido HTTP y configurar timeout. |
| `HorizonsParser.java`, `HorizonsAdapter.java` | Nuevos | Interpretar, validar y cachear posiciones. |
| `externo/cache/CacheConfig.java`, `factibilidad.yml` | Nuevos/modificados | Cachés y parámetros del proveedor. |
| Pruebas en `src/test` y respuestas en `src/test/resources/horizons` | Nuevos | Casos válidos, incompletos y mal formados. |

## 6. Explicación del código
`HorizonsAdapter.posiciones` valida los argumentos y busca la respuesta en caché. Si debe consultar, llama a `HorizonsHttp`; `HorizonsParser` encuentra las filas entre `$$SOE` y `$$EOE` y las convierte a valores internos. La configuración HTTP fija timeout; Retry y CircuitBreaker controlan fallas repetidas.

## 7. Flujo de ejecución
```mermaid
flowchart LR
  E[Evaluador de factibilidad] --> P[ProveedorEfemerides]
  P --> A[HorizonsAdapter]
  A --> C{Caché}
  C -->|sin dato| H[HorizonsHttp]
  H --> J[JPL Horizons]
  J --> X[HorizonsParser]
  X --> A
  A --> E
```

## 8. Interacciones
El pedido incluye identificador del objeto, sitio, comienzo, fin y paso de muestreo. El servicio externo es público y no usa token de Keycloak. La altitud se convierte de metros a kilómetros al construir el pedido; la salida queda en grados, porcentaje e instantes UTC.

## 9. Persistencia
No aplica: este adaptador no crea tablas ni consulta repositorios. Caffeine guarda respuestas en memoria del proceso; se vacía al reiniciar el servicio.

## 10. Validaciones y reglas
Se rechazan coordenadas fuera de rango, rangos de tiempo invertidos, pasos no positivos y tiempos sin precisión de minutos. El parser exige JSON válido, tabla, marcas de inicio y fin, y filas numéricas. La evaluación de umbrales vive en las Strategies descritas en `05-factibilidad.md`.

## 11. Manejo de errores
Un formato inesperado produce `ErrorRespuestaExterna`; un error HTTP o de conexión sale del cliente. Si Resilience4j encuentra el circuito abierto, `CallNotPermittedException` también se convierte en `CIELO_SIN_VERIFICAR` en el evaluador. La respuesta de negocio conserva la advertencia y no declara factibilidad confirmada.

## 12. Seguridad
No expone endpoints. La consulta saliente a Horizons no lleva token de usuario ni de servicio; el JWT se usa en la comunicación de la API del club, no en esta API pública.

## 13. Pruebas
Última corrida local de `ms-observaciones` (`mvnw.cmd clean test`, 01/11/2026): 283 pruebas, 0 fallos, 0 errores. La suite cubre parser, cliente HTTP, caché, circuito abierto e integración con las reglas.

## 14. Configuración
Las URLs y políticas se declaran en `src/main/resources/factibilidad.yml`. Los nombres de propiedades deben coincidir con A.7 y se enlazan mediante `FactibilidadProperties`. El timeout HTTP es 3 segundos; Retry permite cuatro intentos en total y CircuitBreaker abre al 50% de fallas en una ventana de diez durante 30 segundos.

## 15. Integración con el resto
`EvaluadorFactibilidadImpl` obtiene el sitio del catálogo, construye `CoordenadasSitio` y pide posiciones al contrato `ProveedorEfemerides`. El objeto usa su `horizonsId`; el objeto de fuente `CATALOGO` usa el cálculo local. La decisión 0009 requiere revisión antes de considerarse acuerdo definitivo.

## 16. Relación con el enunciado
Satisface el Adapter para obtener efemérides astronómicas y permite que R8, R9 y R10 se evalúen con muestras del turno.

## 17. Limitaciones y pendientes
La caché de efemérides no vence y ocupa memoria según la cantidad de consultas distintas. Los fixtures son estáticos y tienen fecha fija; no reemplazan una prueba dinámica. El equipo debe revisar la decisión 0009. La prueba integral por Gateway depende del resto de los servicios y del horario usado en la demo.
