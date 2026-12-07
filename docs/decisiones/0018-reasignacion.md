# 0018 · Reasignación de reservas (R16): lo que el plan no define

Propone: Milagros Cerutti (B) · Fecha: 02/11/2026 · Estado: aceptada (MR !28)

## Contexto

El dominio v4 (proceso C, pasos 5 y 6; R16; R20; §8) y el plan v2 (A.3, A.6 y C.4) definen cómo se elige el equipo equivalente, qué pasa si no hay ninguno y que el aviso de ms-equipamiento responde 202 después de procesar. Para implementarlos quedan sin definir:

- dónde va el mapeo de categoría a aptitud;
- qué perfil lleva el `ReasignacionService` real y qué pasa con su fake;
- cómo arranca el servicio si `SociosClient`, `NocheConsultas` y `NochePublicaService` solo tienen fake;
- qué consultas pueden dejar la reserva en REACOMODO_PENDIENTE, y qué pasa si falla un candidato pero queda otro;
- dónde van las consultas remotas respecto de la transacción de cada reserva;
- qué pasa si el equipo volvió a estar operativo cuando llega el evento, o si la reserva cambió mientras se consultaba;
- cuándo se avisa al socio;
- qué responde el endpoint si una reserva queda pendiente y qué pasa si falla `quitarEquipo`;
- qué hace `reintentar` si el turno ya empezó.

## Decisión

1. **El mapeo de categoría a aptitud va en `reasignacion/AptitudDeCategoria`:** BRILLANTE → PLANETARIA y CIELO_PROFUNDO → CIELO_PROFUNDO (A.2). `ReservaService` (D) tiene **uno igual, privado:** `esApto(aptitud, categoria)`. No se reusa: es privado, compara en el otro sentido (recibe la aptitud de un equipo), y usarlo pediría una flecha de `CI` a `R` que el grafo del plan 1 no tiene (reglas del equipo, regla 4). Si cambia la correspondencia de A.2, hay que cambiar los dos.

2. **`ReasignacionServiceImpl` sin `@Profile`, y se borra `FakeReasignacionService`.** Es el criterio de la decisión 0015, punto 3: con `@Profile("!fake")` y sin fake, con ese perfil no habría ningún bean, y D no podría probar la reevaluación. Cambian la línea de `ArranqueTest.sinPerfilFakeNoHayNingunFake` y las dos de `PerfilFakeTest` que nombran al fake, con D como revisora.

3. **`@Lazy` temporal en `SociosClient`,** como las decisiones 0013, punto 1, y 0015, punto 4. Hoy solo tiene fake, y sin ese perfil una dependencia normal no dejaría arrancar el servicio. **A lo quita** en el MR en que integra la implementación real, con B como revisora de este cambio. Está en `SelectorEquivalente`. Este MR también puso `@Lazy` en `NocheConsultas` (en `SelectorEquivalente`) y en `NochePublicaService` (en `ReasignacionServiceImpl`); A los quitó en el MR !32, al integrar las dos reales (decisión 0019, punto 6).

4. **Si falla una consulta, por cualquier motivo, la reserva queda en REACOMODO_PENDIENTE:** nunca se reasigna sin verificar ni se cancela por falta de datos (dominio §8).
   - **Vale para todas las consultas de la elección:** `SociosClient`, `NocheConsultas`, `EquipamientoClient`, `ReservaConsultas` y el catálogo. También si falta el bean (`NoSuchBeanDefinitionException`, punto 3), y también con `SocioNoEncontradoException`: el 404 no se traduce, porque un socio que no se encuentra no prueba que no haya equivalente.
   - **Una falla corta la búsqueda.** Si falla el candidato 1, no se prueba el 2: elegirlo rompería "el de menor id" (proceso C, paso 6), y no se sabe si el 1 servía.
   - **`SelectorEquivalente` no atrapa nada;** lo hace quien lo llama. Un `Optional` vacío significa otra cosa: se verificaron todos los candidatos y ninguno sirve. Solo eso cancela.

5. **La elección de C.4.** Candidatos: `buscarOperativos(tipo original, aptitud del objeto)`, que los devuelve por `id` e incluye a los `AMBAS` y al equipo original si volvió a estar operativo (A.3). Por cada uno: ¿tiene otra reserva activa en la franja, sin contar a la reserva misma?, ¿está en una noche programada?, y recién después, ¿el socio tiene la habilitación de **ese** candidato? Gana el primero que sirve.
   - **Solo se mira `habilitado`,** como dice C.4. Un socio suspendido o con la cuota atrasada conserva sus reservas (R4), y R2 no cambia, porque la reserva sigue en la misma semana.
   - **El viento no se revisa acá:** lo hace la reevaluación siguiente con el umbral del equipo nuevo (proceso C, paso 6).

6. **Las consultas van afuera de la transacción, y los cambios, todos juntos.** Primero se consulta, sin transacción. Después, en una sola transacción por reserva: `pasarAReacomodo()` si hace falta, `reasignar` o `cancelar(EQUIPO_NO_DISPONIBLE)`, el aviso y `guardar`. Cumple la decisión 0008, punto 5, y no retiene una conexión a la base mientras se espera a otro servicio.
   - **Mientras se consulta, la reserva sigue figurando con su estado anterior.** Pasa a REACOMODO_PENDIENTE al final, aunque no haya resultado. Si el servicio se cae en el medio, no quedó nada a medias: el evento no recibió el 202 y vuelve a llegar.
   - **Relectura en la transacción final.** Si cambió el estado, el equipo o la franja (el socio canceló o modificó, o la reasignó otra corrida), o si el turno ya empezó mientras se consultaba, no se toca y se registra un INFO. Una reserva en REACOMODO_PENDIENTE no se vuelve a pasar a reacomodo (decisión 0008, punto 9).

7. **Si el equipo volvió a estar operativo cuando llega el evento,** una reserva CONFIRMADA o CONDICIONAL no se toca: así un evento atrasado no manda un aviso falso. Una que ya está en REACOMODO_PENDIENTE sí se reintenta. Si no se puede saber el estado del equipo, se trata como una falla de consulta (punto 4): el evento dijo que dejó de estar operativo.

8. **Aviso al socio solo al reasignar o al cancelar** (proceso C, paso 6), dentro de la transacción final y antes de guardar, porque `AvisoService` no guarda (decisión 0005). Mientras está pendiente no se avisa: el proceso C no lo pide, y el reintento cada minuto de ms-equipamiento mandaría uno por vuelta.
   - **Modificado por la decisión 0027, punto 2:** el aviso va después de guardar y de un `flush`, así que un conflicto de versión salta antes del aviso. Sigue dentro de la transacción final: la entidad la sigue JPA, y el commit guarda el aviso.

9. **`procesarEquipoNoOperativo(equipoId)`: primero las reservas, y después `quitarEquipo`.** Cada reserva se procesa en su propia transacción. Si `quitarEquipo` falla, las ya procesadas quedan guardadas y la excepción sale, y el endpoint responde 5xx para que ms-equipamiento reintente. Si una reserva falla por algo que no es una consulta (por ejemplo, al guardar), se sigue con las demás y con `quitarEquipo`, y al final también sale una excepción: A.3 pide 5xx si el procesamiento falla.
   - **Modificado por la decisión 0027, punto 1:** un conflicto de versión no es una falla si, al releer la reserva, la otra corrida ya la resolvió (en otro equipo, no activa, en REACOMODO_PENDIENTE, con el turno empezado o borrada). Si sigue CONFIRMADA o CONDICIONAL, futura y en ese equipo, es una falla como antes.
   - **Hasta el MR !66 de A, la versión de `quitarEquipo` era acotada:** buscaba noches PROGRAMADAS con ese equipo que todavía no terminaron (`fin > ahora`, decisión 0019, punto 4); si no había, no hacía nada, y si encontraba alguna, lanzaba una excepción de "R20 no implementada". **Actualizado con la A.3 (decisión 0028, punto 11):** aplica R20 en cada noche y lanza solo si falla alguna.
   - **Modificado por la decisión 0029:** antes de `quitarEquipo` se consulta el equipo. Si volvió a estar operativo, no se llama (un evento atrasado no lo saca de sus noches); si no se puede saber, no se llama y la excepción sale (5xx).

10. **Endpoint `POST /internal/eventos/equipos-no-operativos`** (A.3): rol SERVICIO, cuerpo con los cinco campos de A.3, todos obligatorios, y 202 sin cuerpo después de procesar. No se guarda `eventoId`. **Una reserva que queda en REACOMODO_PENDIENTE no es un fallo: responde 202.** El dominio §8 dice que ese caso lo reintenta la reevaluación horaria. El 5xx queda para `quitarEquipo` y los errores del punto 9. Como en el cierre, `@Valid` se evalúa antes que el rol (decisión 0015, punto 5).

11. **`reintentar(reserva)` no hace nada si el turno ya empezó** (`inicio <= ahora`, con el `Clock`): esa cancelación es de la reevaluación de D (R16; proceso B, paso 5). No llama a `quitarEquipo`, y no lanza una excepción si falla una consulta: la reserva sigue pendiente, y la vuelta siguiente la retoma.

12. **La reasignación corre solo desde el aviso de eventos y desde la reevaluación,** siempre con token de servicio (decisión 0015, punto 13). En el aviso de eventos, `TokenInterceptor` reenvía el JWT del pedido, que ya es el de `club-servicio`.

## Alternativas

- **Reusar el `esApto` de `ReservaService`** (punto 1): es privado y haría falta otra flecha del grafo.
- **Mantener `FakeReasignacionService`** (punto 2): D no podría probar la reasignación real desde la reevaluación con el perfil `fake`.
- **Esperar a que A integre sus piezas** (punto 3): frena esta tarea sin una fecha cierta.
- **Seguir con el candidato siguiente si uno falla** (punto 4): reasignaría a un equipo que quizás no era el de menor id.
- **Cancelar si ms-socios no responde** (punto 4): contradice el dominio §8.
- **Traducir el 404 del socio a "no hay equivalente"** (punto 4): cancelaría por falta de datos.
- **Una transacción alrededor de las consultas** (punto 6): retendría una conexión hasta 33,5 s por llamada (documento 05).
- **Guardar REACOMODO_PENDIENTE primero, en otra transacción** (punto 6): se vería el estado intermedio en la base, pero el pase a reacomodo y la cancelación quedarían en dos transacciones, y la decisión 0008, punto 5, pide una.
- **Reasignar siempre aunque el equipo haya vuelto** (punto 7): el socio recibiría un aviso por una reserva que no cambió.
- **Avisar también al pasar a pendiente** (punto 8): el proceso C no lo pide.
- **`quitarEquipo` antes que las reservas** (punto 9): si falla, ninguna reserva se procesaría.
- **Responder 5xx si queda alguna pendiente** (punto 10): ms-equipamiento insistiría cada minuto por algo que el dominio le asigna a la reevaluación.

## Consecuencias

- **La reevaluación horaria de D (decisión 0017) retoma las reservas en REACOMODO_PENDIENTE.** El evento se responde con 202 y queda entregado. En cada pasada, la reevaluación llama a `reintentar` con las pendientes futuras, y cancela por R16 las que llegaron al turno sin reasignar.
- **A:** quita el `@Lazy` de `SociosClient` y su `TODO` cuando integra la implementación real (punto 3), y borra `EventoSinBeansDeATest` en ese MR: prueba lo que pasa hoy, y va a dejar de pasar a propósito. Los de `NocheConsultas` y `NochePublicaService` ya los quitó en el MR !32, y en ese MR el test pasó a esperar 202 (decisión 0019, punto 6).
- **Sin el perfil `fake`, las reservas quedan en REACOMODO_PENDIENTE solo porque falta `SociosClient`.** Desde el MR !32 de A, `quitarEquipo` existe: si el equipo no está en ninguna noche, no hace nada y el evento responde 202. Antes de ese MR no había bean, y todo evento daba 5xx. Desde el MR !66 de A (A.3), si está en una noche, aplica R20 y el evento también responde 202.
- **Con la versión acotada de A, un equipo en una noche PROGRAMADA que todavía no terminó daba 5xx hasta que existiera R20.** Las reservas se procesaban igual; solo ese evento seguía pendiente. **Resuelto en el MR !66 de A (A.3, decisión 0028).**
- **D:** `reintentar` no lanza excepciones por una consulta que falla, pero `procesarEquipoNoOperativo` sí lanza si falla `quitarEquipo`: la reevaluación tiene que atraparla para seguir con lo demás. Ninguno de los dos se llama dentro de una transacción propia: `TransactionTemplate` se sumaría a ella, un fallo la deshacería entera y la relectura devolvería lo que JPA ya tiene en memoria. **Resuelto en el MR !31 de D** (decisión 0017, punto 4): la reevaluación lee la reserva sin transacción y, si sigue en REACOMODO_PENDIENTE, llama a `reintentar` afuera de la suya, así que B la relee en su propia transacción. Antes la llamaba dentro de la transacción de cada reserva. Como la reevaluación corre en un solo hilo, eso no agotaba las conexiones: el problema era que la conexión quedaba tomada durante las consultas remotas y que la relectura no protegía (documento 07, sección 17).
- **ms-equipamiento espera la respuesta 3 s como máximo** (decisión 0003). Con ms-socios caído, procesar tarda más: va a cortar y a reintentar aunque el procesamiento siga, y puede haber dos corridas a la vez sobre el mismo equipo. Es seguro por la relectura del punto 6, salvo la ventana que deja no tener `@Version` en `Reserva` (decisión 0015, recomendación a D).
- **El orden por `id` lo garantiza A.3.** El selector no vuelve a ordenar: B es dueña de los dos lados.
- **En el grafo del plan 1 no hay flechas nuevas:** `CI` ya apunta a `RC`, `RCM`, `NC`, `N`, `CAT`, `SO`, `EQ` y `AV`.
- **`docs/plan-v2.md` no se edita:** estas adiciones completan A.3 y C.4 sin cambiar ningún nombre ni firma.
