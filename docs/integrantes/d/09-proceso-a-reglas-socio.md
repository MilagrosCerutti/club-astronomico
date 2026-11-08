# 09 · Colección E2E del proceso A: rechazos por el socio (R1, R3 y R2)
Autora: Valentina Bolaño (D) · MR: pendiente · Revisora: C (revisión en anillo, plan 6.5) · Estado: en desarrollo · Rama: `test/d-proceso-a-reglas-socio` · Decisiones: no hay una decisión nueva; usa la 0013 (puntos 2, 4 y 7) · Continúa: documento 07 (colección del proceso A)

## 1. Objetivo funcional

Mostrar, por el Gateway y con usuarios reales de Keycloak, que el club no deja reservar a quien no corresponde, y que en cada caso dice por qué:

- un socio con la cuota atrasada no puede reservar (R1);
- un socio sin la capacitación avanzada no puede usar el telescopio principal (R3);
- un socio que ya usó su cupo de la semana no puede hacer otra reserva en esa semana (R2).

Los tres casos se prometieron a la cátedra (escenario negativo de la pregunta 12 del cuestionario) y forman parte de la defensa: se tienen que poder mostrar en cualquier momento, con los mismos pasos que los cinco resultados del Hito 1 (documento 07).

## 2. Relación con el dominio

- **Proceso A, paso 4 (ms-socios):** el dominio fija el orden R1, R3 y R2, "así cada error indica la primera regla que falla". El plan lo repite en el Anexo C.2.
- **R1:** solo reservan socios activos, con la cuota al día y sin suspensión vigente. Se prueba con `socio.moroso` (PLENO, ACTIVO, cuota no al día, BASICA; plan 2.8).
- **R3:** el telescopio principal (equipo 1) requiere habilitación AVANZADA. Se prueba con `socio.pleno`, que tiene BASICA.
- **R2:** cupo semanal de reservas activas (CONFIRMADA, CONDICIONAL o REACOMODO_PENDIENTE). INICIAL tiene 1 (Anexo A.7). La semana va de lunes a domingo en hora argentina y se toma la que contiene el inicio del turno (decisión 0013, punto 7). Se prueba con `socio.inicial`.
- **Controles anteriores (Anexo C.2 y decisión 0013, punto 2):** R13 → R17 → objeto y sitio → ms-equipamiento (existe, operativo y apto, R5) → ms-socios (R1, R3, R2) → cielo y clima. **El primer control que falla define el error**, así que cada pedido tiene que pasar todos los anteriores al que se quiere probar.
- **R15:** la limpieza cancela la reserva que se crea para llenar el cupo. Solo la puede cancelar su dueño (`socio.inicial`) y, como falta mucho más de 3 h para el turno, no genera inasistencia.
- **Anexo A.4:** los tres responden 422 con ProblemDetail, `codigo` y `regla`.

## 3. Responsabilidad arquitectónica

- **La colección E2E del proceso A es mía** (plan 3, tareas compartidas, y plan 8.4; soy la líder del Hito 1). Esta tarea la amplía sin cambiar lo que ya prueba.
- **Las reglas que se prueban ya están implementadas:**
  - R1, R3 y el conteo de R2 en `ReservaService.controlarSocio`, y la semana en `SemanaCupo` (D);
  - la elegibilidad y el cupo por categoría en ms-socios (A);
  - los equipos en ms-equipamiento (B).

  Esta tarea no cambia código: solo arma los pedidos que los recorren de punta a punta.
- **No me corresponde, y no lo toco:**
  - los datos de prueba (`realm-club.json` y el `data.sql` de ms-socios, de A; el `data.sql` de ms-equipamiento, de B);
  - los fixtures de WireMock (C);
  - el README general, que actualizo en la tarea D.4.

## 4. Decisiones de diseño

| Tema | Alternativas | Elegida y por qué |
|---|---|---|
| Cómo usar otro usuario | a) Instrucciones para cambiar el token de la colección a mano; b) autenticación OAuth2 en cada carpeta, como la colección `socios-publicos` de A | **b).** Cada carpeta pide su propio token, con un `tokenConfig.id` distinto (`moroso`, `inicial`), y Bruno los guarda por separado: no hay que tocar la configuración entre una corrida y otra. Es el patrón que ya usa A, así las colecciones del equipo se manejan igual |
| Dónde van los pedidos | a) Carpetas nuevas al mismo nivel que `01-hito-1`; b) subcarpetas dentro de `01-hito-1` | **b).** La tarea pide los tres pedidos en `01-hito-1`, que es la carpeta de los resultados del proceso A. R3 usa `socio.pleno`, así que va como pedido suelto con la autenticación heredada. R1 y R2 van en subcarpetas con su propia autenticación |
| Orden de los pedidos | El de la tarea (R1, R3, R2) o cualquier otro | **R1, R3 y R2**, el orden del proceso A y del C.2, para que la colección se lea igual que el dominio |
| Sesión de Keycloak que reusa el usuario anterior | a) Cerrar la sesión a mano entre carpetas (lo que hace A); b) `prompt=login` y `login_hint` en la `authorizationUrl` | **b), con a) como plan B.** `prompt=login` es un parámetro estándar de OpenID Connect (OIDC Core, 3.1.2.1) que obliga a Keycloak a pedir usuario y contraseña aunque haya una sesión abierta. `login_hint` deja escrito el usuario que corresponde a la carpeta. Va también en la autenticación de la colección (`socio.pleno`), porque si no, al renovar el token Keycloak entraría con el último usuario. Depende de que Bruno 4.3 conserve los parámetros de la URL: se comprueba en la prueba con el stack. Si no los conserva, se sacan y quedan las instrucciones de A |
| Detectar un token de otro usuario | Confiar en el login | **Un ping al principio de cada subcarpeta** que compara el `sub` con el del usuario esperado, como hace A. Si falla, el problema es el token y no la regla: así un 403 o un 422 equivocado no confunde |
| Turnos | a) Fijos; b) relativos al "ahora" del servidor, con el script de la colección | **b),** como los demás turnos que no son la CONFIRMADA. **Un día distinto para cada pedido:** R1 a +6 días, R3 a +7 y R2 a +9. Hoy hay turnos a +3 (R8), +4 (503) y +20 (CONDICIONAL); la CONFIRMADA fija queda a unos +2 días. Todos duran 1 h y empiezan en punto, así que no se pueden superponer y ninguno choca con R17. Todos cumplen R13: entre 2 h y 30 días, y 1 h en minuto exacto (decisión 0013, punto 4) |
| Equipo y objeto | Cualquiera que pase R5 | **Marte (BRILLANTE)**, que sale de Horizons. Con los fixtures de fecha fija queda CONDICIONAL y no da 422 por el cielo, así la primera reserva de R2 se crea siempre. R1 y R2: el Refractor (2), PLANETARIA y BASICA. R3: el telescopio principal (1), que es AMBAS (sirve para Marte) y pide AVANZADA. No se usa un objeto de catálogo (M42, M8...) porque su elevación la calcula el servicio y podría dar 422 R8 según el día |
| R2: llenar el cupo | a) Crear la primera reserva a mano; b) un pedido de la colección | **b).** Un pedido crea la primera reserva de `socio.inicial` y guarda su id. El siguiente pide el turno contiguo con el mismo equipo: la superposición es semiabierta, así que dos turnos contiguos no chocan en R17, y R2 encuentra 1 reserva activa con cupo 1. La primera queda CONDICIONAL, que R2 cuenta igual que una CONFIRMADA |
| R2: misma semana | a) Suponer que dos turnos contiguos caen en la misma semana; b) controlarlo en el script | **b).** Si la primera empieza el domingo a las 23:00 en hora argentina, la contigua caería el lunes, en otra semana, y R2 no fallaría. El script calcula la semana como `SemanaCupo` (lunes 00:00 en UTC−3, que es `America/Argentina/Cordoba` sin horario de verano). Si el turno de +1 h cae en otra semana, usa el de −1 h. Así el resultado no depende del día en que se corra |
| Cancelar la primera reserva de R2 | a) En `03-limpieza`, con el token heredado; b) una subcarpeta de `03-limpieza` con la autenticación de `socio.inicial` | **b).** R15: solo el socio dueño cancela su reserva, y el token heredado es de `socio.pleno` (daría 403). Usa el mismo `tokenConfig.id` (`inicial`) que la carpeta de R2. Si no hay id guardado, cancela la reserva 0 y acepta el 404, igual que las otras cancelaciones de la colección |
| Equipo 1 en la preparación | Confiar en el `data.sql` | **Un test más en `00-preparacion/03-equipos`:** el equipo 1 es AMBAS, AVANZADA y OPERATIVO. Si alguien lo pusiera en mantenimiento, R3 daría `R5_EQUIPO_NO_OPERATIVO`, y la preparación lo muestra antes |
| Tests de los 422 | Solo el estado | **Estado, `codigo` y `regla`**, como el pedido de R8 que ya existe |
| Documento | a) Un apartado del documento 07; b) uno nuevo | **b).** El 07 es de una tarea cerrada (MR !37 y !49). La colección del proceso B (D.2) pasa a ser el documento 10 |

**Sin decisión nueva.** No cambia ningún contrato, regla ni código. Son decisiones sobre cómo probar, con el mismo criterio que el documento 07.

**Consecuencias.**
- Correr la colección completa pide iniciar sesión con tres usuarios: `socio.pleno`, `socio.moroso` y `socio.inicial`.
- Si se vuelve a correr sin la limpieza, la primera reserva de R2 sigue activa: el pedido que la crea da 409 `SOLAPAMIENTO` (si es la misma hora) o 422 `R2_CUPO_AGOTADO`. La documentación de la colección lo explica.

## 5. Estructura de archivos

Pendiente.

## 6. Explicación del código

Pendiente.

## 7. Flujo de ejecución

Pendiente.

## 8. Interacciones

Pendiente.

## 9. Persistencia

Pendiente.

## 10. Validaciones y reglas

Pendiente.

## 11. Manejo de errores

Pendiente.

## 12. Seguridad

Pendiente.

## 13. Pruebas

Pendiente.

## 14. Configuración

Pendiente.

## 15. Integración con el resto

Pendiente.

## 16. Relación con el enunciado

Pendiente.

## 17. Limitaciones y pendientes

Pendiente.
