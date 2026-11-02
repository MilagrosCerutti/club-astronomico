# 0010 · Interfaz interna de Strategy para factibilidad

Propone: C · Fecha: 01/11/2026 · Estado: propuesta para revisar en el MR de factibilidad

## Contexto

El Anexo A.6 define `ResultadoRegla` como `OK`, `ADVERTENCIA` o `RECHAZO`, y pide un motivo, pero no precisa cómo reciben las reglas los datos del catálogo, Horizons y Open-Meteo. Las reglas tampoco deberían conocer los clientes HTTP ni llamar servicios externos por su cuenta.

## Decisión propuesta

`ReglaFactibilidad` declara el tipo de evaluación (`CIELO` o `CLIMA`), la fuente que necesita (`OBJETO`, `SOL`, `LUNA` o `CLIMA`), si aplica a la categoría y el método `evaluar(ContextoRegla)`. `ContextoRegla` contiene el objeto, sitio, franja, límite de viento y las muestras que ya obtuvo el evaluador. `EvaluacionRegla` conserva `ResultadoRegla` y agrega identificador de regla, código y motivo. El `EvaluadorFactibilidadImpl` busca las Strategies ordenadas por `@Order`, obtiene cada fuente una vez por evaluación y entrega a las reglas datos listos para evaluar.

Esto mantiene las reglas deterministas y fáciles de probar, evita acoplarlas a HTTP o al formato de las APIs, y da el motivo necesario para responder errores de negocio. No cambia `ResultadoRegla` ni los contratos públicos del Anexo A.6. La integrante C aprobó esta estructura; el equipo debe revisarla al aceptar el MR.

## Consecuencias

El `ContextoRegla` es un contrato interno nuevo y `EvaluacionRegla` envuelve al enum aprobado. Si el equipo prefiere agregar el motivo directamente al `ResultadoRegla`, se debe acordar y migrar las cuatro reglas y sus pruebas juntos. `evaluar` combina cielo y clima según la precedencia del Anexo A.6; R12 deja el resultado condicional cuando falta cobertura o falla una API.
