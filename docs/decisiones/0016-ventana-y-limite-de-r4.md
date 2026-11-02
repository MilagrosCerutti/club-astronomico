# 0016 · R4: límite superior de la ventana y más inasistencias que el límite

Propone: Trinidad Sivoff (A) · Fecha: 02/11/2026 · Estado: propuesta (se acepta con el MR de las inasistencias; B y D revisan) · Modifica los puntos 1 y 2 y completa el punto 4 de la decisión 0012

## Contexto

La decisión 0012 define la ventana de R4 con un solo borde: una inasistencia cuenta si `fecha ≥ fechaNueva − 90 días` (punto 1), "también las de fecha posterior a la nueva" (punto 2). Lo pensó para el desorden que produce el sistema, que es de horas: B registra la inasistencia hasta 24 h después del fin del turno, y D, antes de que empiece. Pero no pone un límite superior, y el contrato acepta cualquier `fecha` ("sin límite de rango", `docs/contratos/socios.md`). Quedan dos casos sin resolver:

- **Un registro muy tardío.** El socio ya tiene registradas faltas de los días 100 y 101, y llega una del día 0. Al pie de la letra, la ventana de la nueva empieza en el día −90 y no termina: cuenta las tres, suspende y las consume, aunque no están a 90 días entre sí (abarcan 101 días) y R4 dice "en 90 días". Así se pierden las faltas de los días 100 y 101: después, una del día 120 contaría 1, cuando las de los días 100, 101 y 120 sí son tres en 90 días. Además, la suspensión iría del día 0 al día 30: quedaría vencida desde que se crea.
- **Más inasistencias que el límite.** Cada inasistencia mira su propia ventana, así que dentro de la ventana de una nueva puede haber más de `limite − 1` sin consumir. El punto 4 de la 0012 dice qué pasa "al llegar al límite" y que la respuesta muestra 3, pero no qué pasa si la nueva cuenta 4. Se puede dar con turnos seguidos: por ejemplo, un socio que cancela tarde dos turnos de una noche y falta a un tercero, con una falta vieja cerca del borde de la ventana del tercero (ejemplo `inasistencia-mas-del-limite`).

ms-observaciones no genera el primer caso: el cierre es como máximo 24 h después del fin del turno (R15). El segundo, sí.

## Decisión

1. **Ventana simétrica, con los dos bordes incluidos. Reemplaza la condición de la ventana de los puntos 1 y 2 de la 0012.** Una inasistencia no consumida está en la ventana de una nueva si `fechaNueva − 90 días ≤ fecha ≤ fechaNueva + 90 días`. Se mantiene lo demás del punto 1 de la 0012: los 90 días son una `Duration` de 90 × 24 h sobre los `Instant`, sin días de calendario ni zona horaria. Siguen contando las de fecha posterior a la nueva, pero solo hasta 90 días después.
   - El borde inferior no cambia: una inasistencia de exactamente 90 días antes cuenta, y una de 91, no.
   - El superior es igual: una de exactamente 90 días después cuenta, y una de 91, no.
   - Sigue sin importar el orden en que llegan.

2. **Con `limite` o más, se suspende, y la respuesta muestra el número real. Completa el punto 4 de la 0012.** Si la nueva cuenta `limite` o más (`≥`), incluida ella:
   - se crea la suspensión como dice el punto 3 de la 0012, con la fecha de la nueva;
   - se consumen todas las inasistencias que contó, incluida la nueva;
   - `inasistenciasEnVentana` es el número que contó (por ejemplo, 4).

   Con exactamente `limite`, es lo mismo que el punto 4 de la 0012.

Los ejemplos están en `docs/contratos/socios.md`: `inasistencia-registro-tardio` (punto 1) e `inasistencia-mas-del-limite` (punto 2).

## Alternativas

- **Dejar la 0012 como está, sin límite superior** (punto 1): suspende y consume faltas que no están a 90 días entre sí, y que todavía tenían que contar para otra suspensión.
- **"Tres que entren en 90 días"**, buscando un tramo de 90 días que contenga la nueva y `limite` inasistencias (punto 1): es la lectura más exacta de R4 y hace imposible el caso del punto 2. Pero si dos tramos distintos llegan al límite, hace falta otra regla para elegir cuál se consume, y es más difícil de explicar y de probar.
- **Contar solo las de fecha anterior a la nueva** (punto 1): ya la descartó la 0012, porque el resultado dependería del orden en que B y D registran las inasistencias.
- **Rechazar en ms-socios las fechas muy viejas** (punto 1): agrega un error nuevo al contrato (por ejemplo, un 422) para un campo que hoy no tiene límite ("`fecha`: obligatoria, un `Instant`; sin límite de rango"), y B y D tendrían que manejarlo en sus llamadas.
- **Con más del límite, consumir solo `limite`**, por ejemplo las más viejas (punto 2): la que quedara sin consumir contaría para otra suspensión por las mismas faltas, y habría que elegir cuáles quedan.
- **Con más del límite, responder igual 3** (punto 2): la respuesta no coincidiría con las inasistencias que se consumieron.

## Consecuencias

- **Límite conocido de la ventana simétrica:** con un registro muy tardío, puede sumar faltas separadas por hasta 180 días, una 90 días antes y otra 90 días después de la nueva. Hace falta una `fecha` que ms-observaciones no genera. Queda anotado en la sección 17 del documento 05 de A.
- Una suspensión creada por un registro tardío puede estar vencida al crearse. Igual consume sus inasistencias, que sí eran `limite` dentro de la ventana.
- `inasistenciasEnVentana` puede ser mayor que `limite`. La respuesta es informativa (`SociosClient.registrarInasistencia` devuelve `void`), así que B y D no cambian nada.
- Los ejemplos que ya estaban en `docs/contratos/socios.md` dan lo mismo: en todos, las fechas están a 90 días o menos de la nueva.
- Los tests de ms-socios suman, a los de la 0012: una inasistencia de exactamente 90 días después cuenta y una de 91 no, `inasistencia-registro-tardio` e `inasistencia-mas-del-limite`.
- `docs/plan-v2.md` no se edita: las claves y los valores de A.7 no cambian.
