# 0010 · Interfaz interna de Strategy para factibilidad

Propone: C · Fecha: 01/11/2026 · Estado: aceptada por C y D; comportamiento confirmado en la revisión de consumidoras · Consumidoras: A y D

## Contexto

El Anexo A.6 define `ResultadoRegla` como `OK`, `ADVERTENCIA` o `RECHAZO`, y pide un motivo, pero no precisa cómo reciben las reglas los datos del catálogo, Horizons y Open-Meteo. Las reglas tampoco deberían conocer los clientes HTTP ni llamar servicios externos por su cuenta.

## Decisión propuesta

`ReglaFactibilidad` declara el tipo de evaluación (`CIELO` o `CLIMA`), la fuente que necesita (`OBJETO`, `SOL`, `LUNA` o `CLIMA`), si aplica a la categoría y el método `evaluar(ContextoRegla)`. `ContextoRegla` contiene el objeto, sitio, franja, límite de viento y las muestras que ya obtuvo el evaluador; para la evaluación de clima el objeto es `null`, porque R11 no depende de un objeto celeste. `EvaluacionRegla` conserva `ResultadoRegla` y agrega identificador de regla, código y motivo. El `EvaluadorFactibilidadImpl` busca las Strategies ordenadas por `@Order`, obtiene cada fuente una vez por evaluación y entrega a las reglas datos listos para evaluar.

Esto mantiene las reglas deterministas y fáciles de probar, evita acoplarlas a HTTP o al formato de las APIs, y da el motivo necesario para responder errores de negocio. No cambia `ResultadoRegla` ni los contratos públicos del Anexo A.6. A la usa para reevaluar clima de noches (R19), y D para reservas y reevaluaciones. C y D confirmaron la interfaz y el comportamiento ante fallas; la propuesta queda aceptada.

## Resultados ante errores y validación

- Una falla de red o HTTP, una respuesta externa que no puede parsearse o validarse, o un circuito abierto de Horizons producen `CIELO_SIN_VERIFICAR`. Los casos equivalentes de Open-Meteo producen `CLIMA_SIN_VERIFICAR`.
- Si Open-Meteo responde correctamente pero no hay filas horarias que cubran el turno completo, el resultado es `CLIMA_FUERA_DE_ALCANCE`; no se interpreta como una API caída.
- Un contexto inválido lanza `IllegalArgumentException`. `evaluarCielo` requiere `objetoId`; `evaluarClima` admite `objetoId == null`, que es el uso de R19. Un `sitioId` inexistente lanza `RecursoNoEncontradoException` con código `SITIO_NO_ENCONTRADO`; un objeto inexistente en `evaluarCielo` lanza la misma excepción con código `OBJETO_NO_ENCONTRADO`.
- Cada evaluación procesa las reglas en orden y termina esa rama al primer rechazo o error externo. `evaluar` ejecuta tanto la rama del cielo como la del clima y luego aplica la precedencia definida en A.6. Para clima actualmente hay una única Strategy, R11; agregar otra requiere actualizar la acumulación de resultados y sus pruebas, porque el evaluador devuelve el resultado de la primera Strategy de clima.
- Una advertencia de la regla de clima se expone como `RIESGO_ROCIO` en `ResultadoEvaluacion`; el código de la regla no necesita conocer el enum de advertencias del resultado público.

## Falla de cielo y precedencia acordadas

La precedencia de A.6 ordena los resultados que se conocen; no obliga a seguir evaluando una rama después de que falle una fuente necesaria. Si Horizons no responde al consultar el cielo, esa rama devuelve `CIELO_SIN_VERIFICAR` y no continúa con las reglas de cielo posteriores. `evaluar` aún puede evaluar la rama independiente del clima. D confirmó que este comportamiento es suficiente; no se requiere cambiar el código para consultar otras fuentes de cielo tras la falla.

Si al crear la reserva no hay una respuesta de Horizons válida en caché, queda `CONDICIONAL` con `CIELO_SIN_VERIFICAR`. Mientras permanezca así, cuenta para el cupo semanal de R2 y ocupa el equipo según R17. Si llega el turno y el cielo sigue sin verificarse, se usa y se cierra normalmente, como establece R12. Cuando Horizons vuelve, la reevaluación vuelve a consultar el cielo; si una regla rechaza, cancela la reserva sin penalidad con `NO_VIABLE`, según el proceso B, paso 2 del dominio v4.

## Consecuencias

El `ContextoRegla` es un contrato interno nuevo y `EvaluacionRegla` envuelve al enum aprobado. Si el equipo prefiere agregar el motivo directamente al `ResultadoRegla`, se debe acordar y migrar las cuatro reglas y sus pruebas juntos. `evaluar` combina cielo y clima según la precedencia del Anexo A.6; R12 deja el resultado condicional cuando falta cobertura o falla una API. La evaluación no consulta fuentes adicionales dentro de una rama que ya falló; la reevaluación horaria permite recuperar esa verificación cuando Horizons vuelve.
