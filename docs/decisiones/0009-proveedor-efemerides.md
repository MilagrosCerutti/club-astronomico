# 0009 · Firma del proveedor de efemérides

Propone: C · Fecha: 25/10/2026 · Estado: acordada en el MR de Horizons fusionado a develop

## Contexto
El dominio v4 y el plan v2 piden un Adapter, `ProveedorEfemerides`, `Posicion` y una caché por comando, sitio, inicio, fin y paso, pero no fijan la firma Java ni las unidades de todos los campos.

## Decisión
La interfaz ofrece `List<Posicion> posiciones(String comando, CoordenadasSitio sitio, Instant inicio, Instant fin, int pasoMinutos)`. `CoordenadasSitio` contiene latitud y longitud en grados decimales y altitud en metros. `Posicion` contiene `Instant instante`, `double elevacionGrados`, `double azimutGrados` y `double iluminacionPorcentaje`. Horizons recibe la altitud en kilómetros y tiempos UTC; el Adapter convierte las unidades y el CSV antes de devolver datos al dominio. La clave automática de Spring Cache incluye los cinco argumentos. La respuesta mal formada lanza `ErrorRespuestaExterna`; una falla de red o un circuito abierto se convierten en cielo sin verificar durante la evaluación de factibilidad.

## Alternativas
Pasar a las reglas el JSON o una fila CSV de JPL las acoplaría al formato externo. Pasar solo un `sitioId` obligaría al adaptador a depender del repositorio de Catálogo. El record de coordenadas mantiene separadas ambas responsabilidades; `EvaluadorFactibilidadImpl` lo construye desde el sitio obtenido del catálogo.

## Consecuencias
Las reglas R8–R10 reciben posiciones sin saber cómo responde Horizons. La firma y sus unidades quedaron acordadas al fusionarse el MR de Horizons. La caché de efemérides no vence, como pide el dominio; al ser en memoria se pierde al reiniciar el servicio.
