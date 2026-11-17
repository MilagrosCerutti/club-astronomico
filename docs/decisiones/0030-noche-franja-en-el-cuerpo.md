# 0030 · Noches públicas: la franja invertida se rechaza al validar el cuerpo

Propone: Trinidad Sivoff (A) · Fecha: 17/11/2026 · Estado: propuesta (MR por abrir) · Revisora: D (lo mismo en reservas, MR !90) · Modifica: `0024-noches-crear.md`, punto 5

## Contexto

La 0024, punto 5, dice que en `POST /api/noches` un `fin` igual o anterior al `inicio` es 400 `VALIDACION`. `NocheService.crear` arma la `FranjaHoraria` de commons como primer paso, y `FranjaHorariaInvalidaException` se traduce a 400 con `errores: []` (`0022-revision-integracion-b.md`, punto 4).

- **El Anexo A.4 pide que el 400 nombre el campo:** `errores: [{campo, mensaje}]`. La 0022 deja `errores: []` solo para cuando no hay un campo que nombrar, y acá sí lo hay.
- **El control llega tarde.** `crear` corre después de `@PreAuthorize`. Por eso, con la franja invertida, quien no es INSTRUCTOR recibe 403, y el mismo cuerpo, enviado por un INSTRUCTOR, recibe 400. Va contra el orden 401 → 400 → 403 → 404 que siguen los demás endpoints (por ejemplo, `0023-socios-endpoints-publicos.md`, punto 9), donde un cuerpo inválido se rechaza antes que el rol (`NocheControllerTest.elCuerpoInvalidoSeControlaAntesQueElRol`).
- **D ya lo resolvió así en reservas** (MR !90, [documento 17 de D](../integrantes/d/17-validaciones-swagger.md)): `ReservaPedido.isInicioAnteriorAlFin()`. ms-socios hace lo mismo en `SuspensionPedido.isDesdeAnteriorAHasta()`.

## Decisión

1. **El 400 `VALIDACION` sigue igual,** y ahora nombra el campo. `NochePedido` suma un `@JsonIgnore @AssertTrue isInicioAnteriorAlFin()`, y la respuesta lleva `errores: [{ "campo": "inicioAnteriorAlFin", "mensaje": "El inicio tiene que ser anterior al fin" }]`. Así cumple A.4.
   - **No copia la regla:** le pregunta al constructor de `FranjaHoraria` y atrapa solo `FranjaHorariaInvalidaException`.
   - **Si falta `inicio` o `fin`, devuelve `true`,** para que el error salga una sola vez, por el `@NotNull`.
   - **`@JsonIgnore`:** Jackson y Swagger no lo toman como un campo del cuerpo.

2. **`FranjaHorariaInvalidaException` queda en el servicio como segunda defensa.** `NocheService.crear` sigue armando la `FranjaHoraria` como primer paso. Si una franja inválida llegara igual (por ejemplo, desde otro llamador), sale el 400 de siempre, con `errores: []`.

3. **El único cambio de código HTTP es el 403 → 400 para quien no es INSTRUCTOR.** El 400 sale al validar el cuerpo, antes de `@PreAuthorize`, con el orden 401 → 400 → 403 → 404 y como en reservas (MR !90). Para un INSTRUCTOR no cambia el código: la franja ya se controlaba primero en `crear`, antes del 404, el 409, el 422 y el 503.

   | Caso, con la franja invertida | Antes | Ahora |
   |---|---|---|
   | Sin token | 401 `NO_AUTENTICADO` | Igual |
   | Rol que no es INSTRUCTOR (SOCIO, COMISION, VISITANTE) | 403 `PROHIBIDO` | 400 `VALIDACION`, campo `inicioAnteriorAlFin` |
   | INSTRUCTOR, con cualquier otro problema que se controla en el servicio (422, 404, 409 o 503) | 400, `errores: []` | 400, campo `inicioAnteriorAlFin` |

4. **Con otro campo inválido, salen los dos.** Por ejemplo, la franja invertida y sin `equipos` da 400 con `inicioAnteriorAlFin` y `equipos`. Antes salía solo `equipos`, porque `crear` no llegaba a correr.

## Alternativas

- **Dejarlo como está:** el 400 seguiría sin nombrar el campo, y el 403 seguiría saliendo antes que el 400 del mismo cuerpo.
- **Hacerlo sin decisión, como D en reservas:** en reservas ninguna decisión decía `errores: []`. Acá la 0024, punto 5, sí lo dice, y quedaría escribiendo algo que ya no es cierto.
- **Copiar la regla en el DTO** (`inicio.isBefore(fin)`): son dos lugares que hay que mantener iguales. `FranjaHoraria` ya es la regla (plan 2.1).
- **Sacar `FranjaHorariaInvalidaException` del servicio:** el servicio dejaría de proteger a la entidad si lo llamara otro código que no pasa por el controller.

## Consecuencias

- **Anexo A:** no cambia. Ni las rutas, ni `VALIDACION`, ni el formato de `errores`: se usa el que ya pide A.4.
- **0024, punto 5:** sigue valiendo que la franja invertida es 400 `VALIDACION` y que `NocheService` arma la `FranjaHoraria` primero. Cambian dos cosas: quién la rechaza antes (el cuerpo) y que `errores` nombra el campo. La 0024 no se edita.
- **`docs/errores.md`:** la fila de `VALIDACION` de ms-observaciones dice que en noches la rechaza la validación del cuerpo, como en reservas.
- **Swagger:** no documenta ningún 400 de `POST /api/noches`, así que no cambia. `NocheFlujoTest` comprueba que `inicioAnteriorAlFin` no aparece en el esquema de `NochePedido`.
- **Tests:** `NochePedidoTest` (nuevo) y `NocheControllerTest`: la franja invertida con INSTRUCTOR y con los otros roles, y con otro campo inválido. `NocheControllerTest.unFinAnteriorAlInicioEs400` queda como test de la segunda defensa, y `NocheServiceCrearTest.conFinIgualOAnteriorAlInicioEs400SinLlamarANadie` también.
- **B:** la tabla "Errores de los endpoints de noches" de `docs/procesos/proceso-d.md`, que escribió B, nombra el caso, y su columna de tests no incluye los nuevos. Se le avisa en el MR.
- **`docs/plan-v2.md` no se edita.**
