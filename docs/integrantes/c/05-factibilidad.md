# 05 · Factibilidad astronómica y climática

## Qué hace

Antes de confirmar un turno, `EvaluadorFactibilidadImpl` reúne el objeto y el sitio del catálogo, consulta las posiciones astronómicas necesarias y obtiene el pronóstico por hora. Después aplica R8–R11 y devuelve un resultado para que reservas o noches decidan si pueden continuar. Las reglas no llaman APIs: reciben datos ya preparados.

- **Horizons (Adapter):** entrega elevación, azimut e iluminación como `Posicion`. La caché conserva las consultas astronómicas con la clave del pedido.
- **Open-Meteo:** pide nubosidad, viento y humedad en UTC y km/h. Guarda el pronóstico por coordenadas durante una hora; revisa las horas que se superponen con el turno, incluso cuando cruza medianoche.
- **Cálculo local:** convierte ascensión recta, declinación, latitud, longitud e instante en elevación, sin pedir Horizons para objetos de catálogo.
- **Strategy:** R8 rechaza una elevación de 25° o menor; R9 exige Sol estrictamente debajo de −18° para cielo profundo o −6° para objetos brillantes; R10 rechaza Luna sobre 0° con más de 50% de iluminación solo en cielo profundo; R11 rechaza nubosidad mayor a 40% o viento sobre el límite del equipo y advierte humedad de 85% o más.
- **R12:** si falla una API o falta pronóstico hasta el fin del turno, la evaluación queda sin verificar/fuera de alcance; nunca se marca como confirmada sin datos. Una reserva que llega a su turno condicional se usa normalmente según el dominio.

## Por qué se separó así

Cada regla calcula una sola condición y puede probarse con datos controlados. `ContextoRegla` contiene las muestras reunidas; `EvaluacionRegla` conserva el estado del enum acordado y agrega código y motivo. Esto evita que una regla dependa del formato de JPL o Open-Meteo y hace que el motivo pueda llegar a la respuesta de negocio. La decisión 0010 deja este contrato como propuesta para revisar con el equipo.

## Qué se validó y qué falta

La suite limpia de `ms-observaciones` pasó con 280 pruebas, 0 fallas y 0 errores; Gateway pasó 12. Los tests cubren límites R8–R11, ambas categorías solares, Luna sobre/debajo del horizonte, turnos que cruzan medianoche y R12 ante fallas o falta de filas. Se consultó Open-Meteo con las coordenadas del sitio: devolvió 384 filas UTC y viento en km/h. Horizons devolvió tres posiciones para Marte entre 08:30 y 09:30 UTC del 04/11/2026; la calculadora local dio 31,472° frente a 31,402938° (diferencia 0,069°, dentro de 0,5°). El perfil WireMock tiene escenarios por URL base y datos fijos del 20/10/2026. El E2E desde Gateway queda para cuando A termine `ms-socios` y Noches y haya horarios demo compatibles. `ArranqueTest` se actualizó para comprobar la implementación real.
