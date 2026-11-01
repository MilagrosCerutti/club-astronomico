# 0009 · Firma del proveedor de efemérides

Propone: C · Fecha: 25/10/2026 · Estado: propuesta para revisar en el MR de Horizons

## Contexto
El dominio v4 y el plan v2 piden un Adapter, `ProveedorEfemerides`, `Posicion` y una caché por comando, sitio, inicio, fin y paso, pero no fijan la firma Java ni las unidades de todos los campos.

## Decisión propuesta
La interfaz ofrece `List<Posicion> posiciones(String comando, CoordenadasSitio sitio, Instant inicio, Instant fin, int pasoMinutos)`. `CoordenadasSitio` contiene latitud y longitud en grados decimales y altitud en metros. `Posicion` contiene `Instant instante`, `double elevacionGrados`, `double azimutGrados` y `double iluminacionPorcentaje`. Horizons recibe la altitud en kilómetros y tiempos UTC; el Adapter convierte las unidades y el CSV antes de devolver datos al dominio. La clave automática de Spring Cache incluye los cinco argumentos. La respuesta mal formada lanza `ErrorRespuestaExterna`; una falla de red sale como error del cliente HTTP para que la futura regla de factibilidad la trate como CIELO_SIN_VERIFICAR.

## Alternativas
Pasar a las reglas el JSON o una fila CSV de JPL las acoplaría al formato externo. Pasar solo un `sitioId` obligaría al adaptador a depender del repositorio de Catálogo, que aún está en un MR separado. El record de coordenadas permite desarrollar y probar ambas tareas de forma independiente; al integrarlas, se construye desde `SitioObservacion`.

## Consecuencias
Las reglas R8–R10 podrán recibir posiciones sin saber cómo responde Horizons. La integrante C aprobó esta firma en la conversación; el equipo debe revisarla al aceptar el MR porque el plan no la define. La caché de efemérides no vence, como pide el dominio; al ser en memoria se pierde al reiniciar el servicio.
