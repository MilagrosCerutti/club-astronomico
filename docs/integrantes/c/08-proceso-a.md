# 08 · Recorrido del proceso A: crear una reserva

Autora: Trinidad Iglesias (C) · Revisa: Valentina Bolaño (D, revisión posterior pendiente) · Tarea C.3 · MR !74 (integrado) · Estado: documentación integrada; comentarios de D pendientes · Fuente: plan 7.4, dominio v4 §6 y decisión 0013.

## 1. Objetivo funcional

Documentar el recorrido de crear una reserva desde el JWT de Keycloak hasta la respuesta del Gateway, con orden de reglas, llamadas internas, token usado y los cinco resultados E2E del plan.

## 2. Relación con el dominio

Proceso A, pasos 1–7. Incluye R13, R17, R5, R1, R3, R2 y la evaluación de cielo y clima R8–R12. Los resultados son CONFIRMADA, CONDICIONAL, rechazo 422, conflicto 409 o indisponibilidad interna 503.

## 3. Responsabilidad arquitectónica

C escribe el recorrido de un proceso que no implementó; D es la autora principal del flujo y revisa el documento (plan 7.4). El texto describe componentes existentes y no cambia contratos ni código.

## 4. Decisiones de diseño

Se sigue el orden de C.2 confirmado por la decisión 0013: R13, R17, catálogo, ms-equipamiento/R5, ms-socios/R1-R3-R2 y factibilidad. El primer rechazo corta el flujo. Guardado y aviso ocurren al final, en una transacción corta.

## 5. Estructura de archivos

- `docs/procesos/proceso-a.md`: recorrido, mapa de piezas, tokens, resultados E2E y diagrama Mermaid.
- Referencias revisadas: decisión 0013; documentos D 03 y 06; implementación en `ReservaController`, `ReservaService`, `TokenInterceptor` y Gateway.

## 6. Explicación del código

El controller toma `sub` del JWT y no confía en un identificador de socio enviado en el cuerpo. `ReservaService` concentra las validaciones y llama a cada dueño de datos por su interfaz. El evaluador devuelve un veredicto; la reserva aplica el State correspondiente.

## 7. Flujo de ejecución

Keycloak entrega el JWT; el Gateway valida y enruta; el controller valida rol y pedido; el servicio ejecuta controles en orden, consulta equipo y elegibilidad, evalúa cielo y clima y recién entonces guarda y avisa.

## 8. Interacciones

La colección E2E cubre 201 CONFIRMADA, 201 CONDICIONAL, 422 R8, 409 SOLAPAMIENTO y 503 cuando ms-socios está detenido. Se indican por separado llamadas internas y externas.

## 9. Persistencia

Las reservas se guardan en PostgreSQL después de completar controles. Si una validación o llamada a un servicio interno falla antes, no se crea una fila.

## 10. Validaciones y reglas

Se documentan el cuerpo y la precisión de minuto, R13, R17, existencia de objeto/sitio, R5, R1, R3, R2 y los veredictos del evaluador según A.6.

## 11. Manejo de errores

El documento explica 400 de validación, 404 de catálogo, 409 de superposición, 422 de reglas, 503 de clientes internos y degradación externa a CONDICIONAL. Los cinco casos E2E están enlazados.

## 12. Seguridad

El JWT del socio va del cliente al Gateway y a ms-observaciones. Para los GET de equipo y elegibilidad, `TokenInterceptor` usa el JWT de la persona. Las APIs externas no reciben el bearer del club.

## 13. Pruebas

No se agregaron ni ejecutaron pruebas porque el cambio es documental. Se contrastaron las rutas y resultados contra los YAML de la colección del proceso A. Valentina (D) informó que no alcanzó a revisar el documento antes del merge !74 y que hará esa revisión después; sus comentarios quedan pendientes.

## 14. Configuración

El recorrido usa el perfil `demo` y fixtures para los casos E2E reproducibles. El 503 manual requiere detener ms-socios y restaurarlo luego, según `01-socios-detenido-503.yml`.

## 15. Integración con el resto

La documentación enlaza decisiones, componentes Java y colección existentes. No modifica código, interfaces, JSON, configuración ni decisiones compartidas.

## 16. Relación con el enunciado

Hace visible cómo cooperan el Gateway y los tres servicios en una solicitud real, y sirve para explicar el orden y las respuestas durante la defensa.

## 17. Limitaciones y pendientes

Valentina (D) revisará el recorrido después del merge !74; sus observaciones se incorporarán en un seguimiento documental si aparecen. El 503 E2E ejemplifica ms-socios detenido; ms-equipamiento también puede causar 503. Las APIs externas fallidas se describen como respuestas CONDICIONAL de A.6, no como 503.
