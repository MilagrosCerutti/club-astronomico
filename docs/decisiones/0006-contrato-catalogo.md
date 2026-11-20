# 0006 · Cuerpos y unidades del catálogo

Propone: C · Fecha: 25/10/2026 · Estado: acordada en el MR del catálogo fusionado a develop

## Contexto
El dominio v4 y el plan v2 fijan las rutas, permisos, fuentes y objetos iniciales, pero no los nombres de los campos JSON de alta y modificación ni las unidades de las coordenadas. Sin un formato acordado, la reserva y la factibilidad no pueden consumir el mismo catálogo de forma confiable.

## Decisión
`POST` y `PUT /api/catalogo/objetos` usan `nombre`, `fuente`, `categoria`, `horizonsId`, `ascensionRectaGrados` y `declinacionGrados`; las respuestas agregan `id`. `horizonsId` es texto (por ejemplo, `"499"` para Marte) para conservar el identificador tal como se envía a JPL Horizons. Con `HORIZONS` se exige ese id y se omiten las dos coordenadas; con `CATALOGO` se omite el id y se exigen ambas coordenadas. La ascensión recta se expresa en grados decimales en el intervalo [0, 360) y la declinación en [-90, 90]. Los valores del plan, escritos en horas/minutos/segundos y grados/minutos, se convierten a grados en el SQL inicial. La validación falla con 400 `VALIDACION` y `errores`.

`POST /api/catalogo/sitios` usa `nombre`, `latitud`, `longitud` y `altitudMetros`; la respuesta agrega `id`. Latitud y longitud son grados decimales, altitud en metros. El sitio 1 toma -34.6037, -58.3816 y 0 m de la prueba técnica `TPVS/src/main/java/ar/edu/tpi/poc/PruebaObservacion.java`. Los `GET` devuelven listas ordenadas por id. Los `POST` responden 201 con el recurso creado; `PUT` responde 200. No hay `DELETE` ni `GET` de sitio por id en el Anexo A.5.

## Alternativas
Guardar ascensión recta como texto en formato `00h42m44s` obligaría al cálculo local a parsearla en cada evaluación y abre varias formas de escribir el mismo valor. Guardar el id de Horizons como número cambiaría el formato original que se pasa a la API y no aporta operaciones aritméticas.

## Consecuencias
C ofrece un contrato consistente para D (reservas), para la factibilidad y para la interfaz. C propuso estos nombres y unidades, y el equipo los aceptó al revisar y fusionar el MR del catálogo, porque el Anexo A.5 no los fijaba. Desde entonces los consumen las reservas, la factibilidad y `docs/contratos/interfaces-observaciones.md`.