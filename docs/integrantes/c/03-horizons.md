# 03 · Adaptador de JPL Horizons
Autora: María Trinidad Iglesias · MR: pendiente · Estado: probado en la rama `feature/c-horizons-adapter`

## 1. Objetivo funcional
Obtener la posición del Sol, la Luna y los planetas para decidir si una observación es viable.

## 2. Relación con el dominio
El proceso A usa estas posiciones en R8 (altura del objeto), R9 (Sol) y R10 (Luna). Ante una respuesta inesperada, la evaluación del cielo debe quedar sin verificar, nunca confirmar una reserva a ciegas.

## 3. Responsabilidad arquitectónica
Solo `ms-observaciones` consulta JPL Horizons. El Adapter convierte su respuesta a `Posicion`, para que las reglas no dependan del formato de esa API.

## 4. Decisiones de diseño
La firma interna y sus unidades están propuestas en la decisión 0009, aprobadas por C y pendientes de revisión del equipo. `RestClient` sigue el apunte 18 y el estilo del servicio; un parser separado permite probar respuestas guardadas sin Internet. La caché de efemérides no vence porque las posiciones pedidas para un sitio e instante son determinísticas (dominio v4, §7). Un `CacheManager` separado permite que el futuro pronóstico venza a la hora.

## 5. Estructura de archivos
| Archivo | Cambio | Responsabilidad |
| --- | --- | --- |
| `externo/horizons/ProveedorEfemerides.java`, `CoordenadasSitio.java`, `Posicion.java` | Nuevos | Contrato y valores independientes de JPL. |
| `externo/horizons/HorizonsHttp.java`, `HorizonsConfig.java` | Nuevos | Pedido HTTP, URL y tiempos de espera. |
| `externo/horizons/HorizonsParser.java`, `HorizonsAdapter.java`, `ErrorRespuestaExterna.java` | Nuevos | Conversión de la respuesta, caché y error de formato. |
| `externo/cache/CacheConfig.java`, `factibilidad.yml` | Nuevo y modificado | Políticas de caché y parámetros de Horizons. |
| `src/test/.../Horizons*Test.java`, `src/test/resources/horizons/*.json` | Nuevos | Pruebas con respuestas guardadas de Marte, Sol y Luna; una respuesta sin marcas. |
| `docs/decisiones/0009-proveedor-efemerides.md` | Nuevo | Firma y unidades propuestas al equipo. |

## 6. Explicación del código
`HorizonsAdapter.posiciones` valida el pedido y busca el resultado en caché. Si falta, `HorizonsHttp.consultar` arma el GET y `HorizonsParser.leer` toma las filas entre `$$SOE` y `$$EOE`. Cada fila se convierte a `Posicion`: fecha UTC, elevación y azimut en grados, iluminación en porcentaje. `HorizonsConfig` fija 3 s para conectar y leer. El HTTP tiene `@Retry` y `@CircuitBreaker`, separados del Adapter para que Spring aplique ambos interceptores.

## 7. Flujo de ejecución
```mermaid
flowchart LR
  R[Reglas futuras R8-R10] --> P[ProveedorEfemerides]
  P --> C[Caché efemerides]
  C --> A[HorizonsAdapter]
  A --> H[HorizonsHttp]
  H --> J[JPL Horizons]
  A --> T[HorizonsParser]
  T --> R
```
Todavía no existe la llamada desde las reglas: se conectará en el trabajo de Strategy. La caché rodea al método del Adapter.

## 8. Interacciones
El único destino externo es la API pública de JPL; no necesita token de Keycloak. Se piden efemérides `OBSERVER` con centro `coord@399`, coordenadas geodésicas, paso de 30 minutos y las cantidades 4 (azimut/elevación) y 10 (iluminación). El sitio sale como longitud, latitud, altitud en km; el contrato interno recibe altitud en metros. Una caída de red no se convierte acá en una reserva: la futura regla decidirá la advertencia de R12.

## 9. Persistencia
No crea tablas ni usa repositorios. Caffeine mantiene las respuestas en memoria del proceso; reiniciar el contenedor vacía ambas cachés.

## 10. Validaciones y reglas
`CoordenadasSitio` rechaza latitud/longitud fuera de rango o valores no finitos. `HorizonsAdapter.posiciones` exige comando, sitio, rango creciente, paso positivo e instantes alineados al minuto. `HorizonsParser` exige JSON con `result`, ambas marcas, filas completas y valores numéricos. Todavía no calcula umbrales de R8–R10: solo provee los datos para esas reglas.

## 11. Manejo de errores
Una tabla ausente, vacía o mal formada produce `ErrorRespuestaExterna`; 4xx/5xx y fallas de conexión quedan como errores de `RestClient` tras la política de reintentos. No hay endpoint ni `ProblemDetail` nuevo en este MR. La futura evaluación de factibilidad deberá traducir la falta de efemérides a `CIELO_SIN_VERIFICAR` y estado CONDICIONAL, según R12.

## 12. Seguridad
No expone rutas. El cliente de Horizons es público y no reutiliza el cliente interno que adjunta tokens de personas o de `club-servicio`. Solo `ms-observaciones` hace esta salida a Internet.

## 13. Pruebas
Ejecutar desde `ms-observaciones`: `./mvnw test` (en PowerShell, `.\mvnw.cmd test`). La suite limpia actual pasó con 280 pruebas, 0 fallas y 0 errores. Horizons usa fixtures de Marte, Sol y Luna; Marte a las 08:30 UTC del 20/10/2026 da 26,177192° de elevación y 40,060658° de azimut. Se prueban las respuestas mal formadas, los límites R8–R11, R12 ante fallas y falta de cobertura, el cruce de medianoche y la caché. La consulta real a Open-Meteo devolvió 384 filas UTC con viento en km/h. Horizons devolvió tres muestras para Marte el 04/11/2026 08:30–09:30 UTC; el cálculo local difirió 0,069°, dentro de la tolerancia de 0,5°.
## 14. Configuración
`factibilidad.yml` define los umbrales R8–R11, muestreo cada 30 min, 16 días de pronóstico y vencimiento de caché de 60 min. `HORIZONS_URL` y `OPENMETEO_URL` permiten cambiar los destinos. Horizons tiene cuatro intentos, esperas de 0,5/1/2 s y circuito que abre al 50 % en ventana de diez durante 30 s; se ignoran 4xx en el reintento. `CacheConfig` conserva `efemerides` sin vencimiento y `pronostico` durante una hora.
## 15. Integración con el resto
El Adapter ofrece `ProveedorEfemerides.posiciones(comando, sitio, inicio, fin, pasoMinutos)`. `EvaluadorFactibilidadImpl` arma `CoordenadasSitio` desde Catálogo, obtiene las posiciones de objeto/Sol/Luna que cada Strategy necesita y aplica las reglas. El objeto `HORIZONS` toma su id de Catálogo; el objeto `CATALOGO` usa el cálculo local.
## 16. Relación con el enunciado
Cumple Gateway, catálogo, proveedor Horizons, Open-Meteo, cálculo local y reglas R8–R11 con Strategy del rol C. El resultado y la explicación de cada pieza están en [05-factibilidad.md](05-factibilidad.md). La prueba integral por Gateway necesita los endpoints que A aún no terminó y fixtures astronómicos compatibles con horarios actuales.
## 17. Limitaciones y pendientes
Open-Meteo, cálculo local y Strategy R8–R12 están implementados y explicados en [05-factibilidad.md](05-factibilidad.md). El WireMock demo está explicado en [04-wiremock-demo.md](04-wiremock-demo.md). La caché de efemérides no vence y consume memoria proporcional a combinaciones distintas; el plan pide esa política. El parser usa las cantidades 4 y 10 de Horizons: si JPL cambia las columnas, devolverá `ErrorRespuestaExterna` y habrá que actualizarlo junto con los fixtures.
