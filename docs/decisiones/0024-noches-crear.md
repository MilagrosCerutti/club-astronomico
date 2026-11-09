# 0024 · Noches públicas: crear y consultar, lo que el plan no define

Propone: Trinidad Sivoff (A) · Fecha: 08/11/2026 · Estado: propuesta (MR pendiente) · Modifica: plan v2, Anexo A.4 (fila del 422)

## Contexto

El dominio v4 (R17, R18, proceso D, §8 y §9) y el plan v2 (Anexo A.4, Anexo A.5 y Anexo C.7) definen cómo se crea una noche pública y quién puede hacerlo. La decisión `0019-noche-consultas-y-quitar-equipo-acotado.md` dejó abierto si una noche exige al menos un equipo. Para implementarlo quedan sin definir:

- dónde va la lógica de los endpoints, si el Anexo A.6 solo lista lo que piden otros paquetes;
- en qué orden se controla;
- qué código corresponde a una noche sin equipos, a un equipo repetido, a una franja inválida y a pasar a CHARLA tarde;
- qué responde `POST /api/noches/{id}/charla` y cómo se lista;
- los bordes de las transiciones de la noche.

## Decisión

1. **`NocheService`, aparte de `NochePublicaService`.** `NochePublicaService` es el contrato del Anexo A.6 que usan D (reevaluación) y B (reasignación). Agregarle crear, listar, consultar y pasar a CHARLA cambiaría un contrato que ellas consumen, para algo que solo usa el controller de noches. `NocheService` es una clase sin interfaz, como `ReservaService`, en el paquete `noche`.
   - Inyecta `EquipamientoClient`, `ReservaConsultas`, `NocheConsultas`, su repositorio, el `Clock` y `NochesProperties`. Respeta el grafo del plan (sección 1): nunca inyecta `ReservaService`.
   - Consecuencia: `FakeNochePublicaService` no cambia.

2. **Orden de los controles al crear.** El primero que falla define el error:
   1. franja válida (punto 5);
   2. `inicio` a 48 h o más de ahora, con el `Clock`: `inicio >= ahora + noches.anticipacion-min-horas`. Si no, 422 `R18_NOCHE_INVALIDA`;
   3. al menos un equipo, sin equipos repetidos y sin un instructor repetido. Si no, 422 `R18_NOCHE_INVALIDA`;
   4. cada equipo existe y está OPERATIVO: 404 `EQUIPO_NO_ENCONTRADO`, 422 `R18_NOCHE_INVALIDA` o 503;
   5. R17, reservas activas y otras noches PROGRAMADAS: 409 `SOLAPAMIENTO`;
   6. ningún instructor en otra noche superpuesta, también en CHARLA: 409 `SOLAPAMIENTO`.

   Lo que se decide con los datos del pedido va antes de llamar a ms-equipamiento. Todo va antes de guardar, porque `NocheConsultas` no puede excluir una noche.

3. **Una noche exige al menos un equipo.** `equipos: []` es 422 `R18_NOCHE_INVALIDA`. El cupo se calcula con los equipos, y R20 nunca deja una noche PROGRAMADA sin ellos. Si el campo `equipos` falta o es `null`, es 400 `VALIDACION`: es un error de formato del pedido.

4. **Un equipo repetido en la noche es 422 `R18_NOCHE_INVALIDA`,** igual que un instructor repetido (Anexo C.7).

5. **`fin` igual o anterior a `inicio` es 400 `VALIDACION`, igual que en una reserva.** `NocheService` arma la `FranjaHoraria` de commons como primer paso, y `FranjaHorariaInvalidaException` se traduce a 400 con `errores: []` (`0022-revision-integracion-b.md`, punto 4). No se llama a ningún otro servicio.

6. **Pasar a CHARLA después del inicio es 422 `R18_NOCHE_INICIADA`.** El dominio lo prohíbe (R18: "antes de que empiece"), y el Anexo A.4 nombraba ese código solo para inscribirse o cancelar.

7. **Orden y borde al pasar a CHARLA.** Primero el estado y después la hora: una noche FINALIZADA o ya en CHARLA es 409 `TRANSICION_INVALIDA`. Una noche FINALIZADA ya empezó, así que con la hora primero nunca daría 409. Se acepta solo con `ahora < inicio`: a la hora exacta del inicio ya se rechaza.

8. **`POST /api/noches/{id}/charla` responde 200 con el `NocheDTO`,** como la cancelación de una reserva, que devuelve el recurso cambiado.

9. **`GET /api/noches` no tiene filtros ni páginas, y ordena por id,** como las demás listas del proyecto. Incluye todos los estados. Los `equipos` de cada noche van ordenados por `equipoId`, para que la respuesta sea siempre igual.

10. **Bordes de las transiciones de la entidad.**
    - `finalizar()` vale desde PROGRAMADA y desde CHARLA. Desde FINALIZADA es 409 `TRANSICION_INVALIDA`.
    - `quitarEquipo(equipoId)` solo vale en PROGRAMADA: en otro estado es 409 `TRANSICION_INVALIDA`. Si el equipo no está en la noche, no hace nada.
    - El cupo baja `cupo / cantidad de equipos`, lo que aportaba cada equipo al crear la noche, aunque `noches.visitantes-por-equipo` haya cambiado.
    - Con el último equipo, se cumple R20 y el Anexo C.7: el equipo queda registrado, la noche pasa a CHARLA y el cupo no baja.

11. **El tipo de equipo no se controla.** R18 pide equipos operativos y libres, y no excluye ningún tipo. Que un ACCESORIO no se reserve solo es una regla de las reservas (dominio §4).

12. **Datos del pedido y límites de la franja.** `inicio`, `fin`, `equipoId`, `instructorSub` e `instructorNombre` son obligatorios (400 `VALIDACION`). `instructorSub` e `instructorNombre` llevan `@NotBlank` y `@Size(max = 255)`, sin patrón, porque el dominio §4 dice que no se validan contra Keycloak. No hay máximo de duración ni de anticipación: R13 es de las reservas.

## Alternativas

- **Agregar los métodos a `NochePublicaService`** (punto 1): cambia un contrato que consumen D y B.
- **400 para una noche sin equipos o con un equipo repetido** (puntos 3 y 4): el pedido está bien formado; lo que no se cumple es R18.
- **Permitir una noche sin equipos** (punto 3): tendría cupo 0 y ningún equipo que evaluar en R19.
- **422 para la franja inválida** (punto 5): las reservas responden 400, y es un dato mal formado.
- **`R15_FUERA_DE_PLAZO` o 409 al pasar a CHARLA tarde** (punto 6): el primero es de las reservas, y el problema no es el estado de la noche sino la hora.
- **Controlar la hora antes que el estado** (punto 7): una noche FINALIZADA nunca daría 409.
- **204 en `/charla`** (punto 8): obligaría a un `GET` para ver cómo quedó la noche.
- **Filtros, páginas u orden por `inicio`** (punto 9): el Anexo A.5 no los pide.
- **Pasar `visitantesPorEquipo` a `quitarEquipo`** (punto 10): si el parámetro cambió, el cupo quedaría mal, y cambiaría la firma pedida.
- **Rechazar los ACCESORIO** (punto 11): sería una regla nueva que el dominio no pone en R18.

## Consecuencias

- **Anexo A.4 del plan:** se edita solo la fila del 422, como hicieron la 0020 y la 0023. Queda así: `R18_NOCHE_INVALIDA` (menos de 48 h, sin equipos, equipo repetido, equipo no operativo, instructor con dos equipos; decisión 0024, puntos 3 y 4), `R18_NOCHE_INICIADA` (inscribirse o cancelar después del inicio; pasar a CHARLA a mano después del inicio, decisión 0024, punto 6).
- **Anexo A.5 y Anexo A.6:** no cambian.
- **D y B:** no cambian su código. Desde este MR pueden existir noches PROGRAMADAS, así que `NochePublicaServiceImpl.quitarEquipo` ya se puede disparar (`0019-noche-consultas-y-quitar-equipo-acotado.md`, punto 3).
- **En el grafo del plan (sección 1) no hay flechas nuevas entre integrantes.**
