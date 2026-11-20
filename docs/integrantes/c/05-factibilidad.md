# 05 Evaluación de factibilidad
Autora: María Trinidad Iglesias · MR: !45 · Estado: implementación integrada en `develop`; este MR agrega comprobaciones explícitas del vencimiento y la clave de caché de Open-Meteo.

## 1. Objetivo funcional
Antes de aceptar una observación, evaluar si el objeto se ve desde el sitio elegido y si el cielo y el clima son adecuados durante el turno.

## 2. Relación con el dominio
La evaluación aplica R8 (altura del objeto), R9 (Sol), R10 (Luna), R11 (clima) y R12 (datos externos incompletos). El resultado puede ser factible, condicional/sin verificar o rechazado con regla, código y motivo.

## 3. Responsabilidad arquitectónica
`ms-observaciones` coordina catálogo, fuentes externas y reglas porque ahí vive la factibilidad. La reserva o noche consume el resultado; la Strategy no cambia por sí misma el estado de esos procesos.

## 4. Decisiones de diseño
`EvaluadorFactibilidadImpl` reúne los datos una vez y los pasa a reglas pequeñas. `ContextoRegla` lleva muestras ya consultadas; `EvaluacionRegla` conserva el estado y agrega regla, código y motivo. La decisión 0010 está aceptada y fue confirmada por A y D. Las claves de configuración siguen literalmente A.7.

## 5. Estructura de archivos
| Archivo | Estado | Responsabilidad |
|---|---|---|
| `factibilidad/ReglaFactibilidad.java`, `ContextoRegla.java`, `EvaluacionRegla.java` | Nuevos | Contrato común de las Strategies y sus datos. |
| `AlturaMinima.java`, `SolBajoHorizonte.java`, `LunaFavorable.java`, `ClimaAceptable.java` | Nuevos | Reglas R8, R9, R10 y R11. |
| `EvaluadorFactibilidadImpl.java` | Nuevo | Consulta fuentes, invoca reglas y combina el resultado. |
| `FactibilidadProperties.java`, `factibilidad.yml` | Nuevos/modificados | Umbrales y parámetros del Anexo A.7. |
| `factibilidad/*Test.java` | Nuevos | Límites, errores y cobertura. |

## 6. Explicación del código
El evaluador obtiene el objeto y sitio, reúne muestras de cada fuente necesaria y aplica las reglas ordenadas. El objeto con fuente HORIZONS usa JPL; fuente CATALOGO calcula elevación local. Open-Meteo entrega filas horarias. Cada Strategy inspecciona su porción del contexto y devuelve OK, ADVERTENCIA o RECHAZO. El evaluador combina esos estados respetando la precedencia del contrato.

## 7. Flujo de ejecución
```mermaid
flowchart LR
  R[Reserva o noche] --> E[EvaluadorFactibilidadImpl]
  E --> C[Catálogo: objeto y sitio]
  E --> H[Horizons o cálculo local]
  E --> M[Open-Meteo]
  H --> X[ContextoRegla]
  M --> X
  X --> S[Strategies R8-R11]
  S --> E
  E --> R
```

## 8. Interacciones
Horizons recibe el objeto, sitio e instantes; Open-Meteo recibe coordenadas y devuelve clima por hora. Los clientes aplican timeout, retry y circuit breaker. Si el proveedor lanza `CallNotPermittedException` porque el circuito está abierto, el evaluador lo traduce igual que una falla de consulta a cielo o clima sin verificar.

## 9. Persistencia
El evaluador lee objeto y sitio desde sus repositorios. No persiste resultados de factibilidad por sí mismo; el servicio consumidor decide cómo registrar la evaluación junto con la reserva o noche.

## 10. Validaciones y reglas
- R8: la elevación debe ser estrictamente mayor a 25 grados.
- R9: cielo profundo exige Sol estrictamente debajo de -18 grados; objeto brillante, debajo de -6. Así, brillante a -18 pasa y cielo profundo a -6 rechaza.
- R10: solo cielo profundo rechaza Luna sobre 0 grados con iluminación superior a 50 por ciento. Luna bajo el horizonte al 51 por ciento no rechaza.
- R11: nubosidad superior a 40 por ciento o viento mayor al umbral del equipo rechaza; humedad desde 85 por ciento advierte riesgo de rocío.
- R12: error de proveedor o falta de filas necesarias produce resultado sin verificar/fuera de alcance, no confirmación.

## 11. Manejo de errores
Formato astronómico inválido y circuito abierto producen `CIELO_SIN_VERIFICAR`; error o circuito abierto de clima produce `CLIMA_SIN_VERIFICAR`. Si faltan horas de pronóstico hasta el fin, produce `CLIMA_FUERA_DE_ALCANCE`. Las reglas rechazan con sus códigos R8-R11 y motivo.

## 12. Seguridad
Los endpoints públicos del catálogo requieren JWT y roles definidos en el plan. El evaluador no cambia los permisos ni publica endpoints internos; recibe contextos desde sus servicios consumidores.

## 13. Pruebas
Corrida completa local de `ms-observaciones` (`mvnw.cmd clean test`, 04/11/2026): 973 pruebas, 0 fallos, 0 errores y 0 omitidas. Incluye reglas y límites, fallas de APIs, circuitos abiertos, filas horarias faltantes, turnos que cruzan medianoche, cálculo contrastado con Horizons y caché de Open-Meteo. El TTL configurado en producción es de 60 minutos; una prueba con reloj controlado verifica que la entrada deja de reutilizarse al vencer el tiempo configurado. También se comprueba que cambiar solo latitud o solo longitud produce una entrada distinta.

## 14. Configuración
`FactibilidadProperties` enlaza las claves exactas del Anexo A.7: `factibilidad.sol.max-cielo-profundo`, `.max-brillante`, `factibilidad.luna.max-iluminacion`, `factibilidad.clima.max-nubosidad`, `.humedad-advertencia` y `factibilidad.pronostico-alcance-dias`. Los umbrales de muestreo, elevación, horizonte lunar, caché y URLs externas se documentan en `factibilidad.yml`.

## 15. Integración con el resto
El evaluador ofrece `EvaluadorFactibilidad` a las consumidoras de reservas y noches. Usa los repositorios de catálogo y los contratos propios `ProveedorEfemerides` y `OpenMeteoClient`. La decisión 0010 quedó aceptada y confirmada por A y D; la 0009 sigue propuesta y se actualiza en la tarea separada de Horizons/caché.

## 16. Relación con el enunciado
Implementa la evaluación astronómica y climática de C con Strategy, Adapter, caché y manejo explícito de datos no verificados.

## 17. Limitaciones y pendientes
El perfil WireMock usa fechas fijas y requiere alinear el reloj demo con el turno del fixture. `NocheConsultas` y el endpoint de reserva ya están en `develop`, y el compose se reconstruyó saludable el 03/11/2026. La solicitud E2E autenticada se completó el 20/11/2026: `socio.pleno` creó por el Gateway una reserva de Marte con el Refractor 80 mm y el evaluador devolvió `FACTIBLE` ([documento 04](04-wiremock-demo.md), sección 13). La decisión 0010 está aceptada y confirmada por C, A y D.
