# 19 · Colección E2E del proceso A: equipo no apto y equipo no operativo (R5)
Autora: Valentina Bolaño (D) · MR: pendiente · Revisora: pendiente · Estado: en curso (secciones 1 a 4; los pedidos todavía no existen) · Rama: `test/d-proceso-a-r5` · Base: `develop` en `a6bd836` (incluye los MR !90 y !92) · Decisiones: no hay una decisión nueva (sección 4); la próxima libre sigue siendo la 0030 · Continúa: las secciones 17 de los documentos [13](13-readme-hito-3.md), [17](17-validaciones-swagger.md) y [18](18-textos-y-seguridad.md)

## 1. Objetivo funcional

Mostrar por el Gateway, con usuarios reales de Keycloak, que el club no deja reservar un equipo que no sirve, y que en cada caso dice por qué:

- un equipo que no es apto para el tipo de objeto (un refractor planetario para una galaxia) responde 422 `R5_EQUIPO_NO_APTO`;
- un equipo que no está operativo (roto por un instructor un momento antes) responde 422 `R5_EQUIPO_NO_OPERATIVO`.

Hoy los dos códigos se prueban solo con tests de servicio (`ReservaServiceCrearTest` y `ReservaServiceModificarTest`), y `docs/errores.md` los marca "Sin pedido" (filas 72 y 73). El pendiente viene del documento 13 (sección 17, línea 200) y lo repiten los documentos 17 y 18. Esta tarea lo cierra con dos pedidos nuevos en la colección del proceso A, sin cambiar código.

Al final, la colección del proceso A cubre todos los 422 de las reglas de D que salen al crear una reserva: R1, R2, R3 y R5 (R13 tiene tests de servicio y de controller). El equipo roto vuelve a quedar OPERATIVO en la misma corrida, y también en la limpieza si la corrida se corta a la mitad.

## 2. Relación con el dominio

- **R5:** "Solo se reservan equipos operativos y aptos para la categoría del objeto (planetaria o cielo profundo)". **Proceso A, paso 3:** ms-equipamiento devuelve el equipo con su estado, aptitud, habilitación requerida y umbral de viento; "debe estar operativo y ser apto para el objeto (R5)".
- **Anexo C.2 (orden de los controles):** R13 → R17 (409) → ms-equipamiento: existe (404), operativo (`R5_EQUIPO_NO_OPERATIVO`), tipo distinto de ACCESORIO y apto (`R5_EQUIPO_NO_APTO`) → ms-socios: R1, R3, R2 → cielo → clima. "El primer control que falla define el error." En el código es [ReservaService.java:211-235](../../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/reserva/ReservaService.java#L211-L235), con los 404 de objeto y sitio antes de la primera llamada remota (decisión 0013, punto 2). R5 está en `controlarEquipo` ([líneas 248-255](../../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/reserva/ReservaService.java#L248-L255)): primero el estado y después la aptitud, así que un equipo roto y además no apto responde `R5_EQUIPO_NO_OPERATIVO`.
- **Anexo A.2 (aptitud):** un equipo es apto si su aptitud coincide con la categoría del objeto (BRILLANTE con PLANETARIA, CIELO_PROFUNDO con CIELO_PROFUNDO) o si es `AMBAS`.
- **R7 y Anexo C.8:** un daño reportado deja el equipo FUERA_DE_SERVICIO desde cualquier estado. Solo el paso de OPERATIVO a no operativo genera un evento pendiente. La reparación pasa de FUERA_DE_SERVICIO a OPERATIVO sin reiniciar las horas, o a EN_MANTENIMIENTO si ya cumplió las de mantenimiento (decisión 0003), y no genera evento.
- **R16, R20 y decisión 0029:** el evento llega a ms-observaciones, que reasigna las reservas futuras del equipo y, si sigue sin estar operativo, lo saca de sus noches programadas. Con un evento atrasado (el equipo ya se reparó), no lo saca.
- **Permisos (dominio, sección 9; Anexo A.5):** reportar un daño y reparar un equipo son del rol INSTRUCTOR. Reservar es del rol SOCIO.
- **R15:** solo el dueño cancela su reserva. A más de 3 h del turno, cancelar no genera inasistencia. Se aplica a la cancelación de protección de la sección 4.
- **Anexo A.4:** los dos responden 422 con el ProblemDetail, `codigo` y `regla` `"R5"`.

## 3. Responsabilidad arquitectónica

- **La colección E2E del proceso A es mía** (plan 3 y plan 8.4; soy la líder del Hito 1). Esta tarea la amplía sin cambiar lo que ya prueba.
- **Lo que se prueba ya está implementado:**
  - R5 en `ReservaService.controlarEquipo` (D);
  - el equipo, el daño y la reparación en ms-equipamiento (B), que se usan por su API pública, `POST /api/equipos/{id}/danios` y `POST /api/equipos/{id}/reparacion`, sin tocar nada;
  - el evento del equipo no operativo, en `ReasignacionServiceImpl` (B), que esta tarea solo provoca.
- **Lo que modifico, todo mío:**
  - la colección `docs/pruebas/proceso-a/`, el README (lo mantengo desde la tarea D.4, documento 13) y `docs/errores.md` (D compila el catálogo de errores; plan 8.2, etapa 11);
  - una línea "Resuelto en…" en las secciones 17 de mis documentos 13, 17 y 18.
- **No me corresponde, y no lo toco:**
  - el `data.sql` de ms-equipamiento (B): los cinco equipos siguen OPERATIVO, y el equipo roto se repara en la misma corrida;
  - `realm-club.json` (A): el usuario `instructor` ya existe;
  - los fixtures de WireMock (C);
  - `docs/procesos/proceso-a.md`, que es de C. Si hace falta, va como aviso en el texto del MR.

## 4. Decisiones de diseño

**Los dos casos**

| Tema | Alternativas | Elegida y por qué |
|---|---|---|
| `R5_EQUIPO_NO_APTO`: equipo y objeto | a) El Dobson A (3, CIELO_PROFUNDO) con Marte (2, BRILLANTE), el caso que proponía el documento 18; b) el Refractor (2, PLANETARIA) con M31 (5, CIELO_PROFUNDO) | **b).** Los dos prueban lo mismo: una aptitud que no coincide con la categoría. Se distinguen en lo que pasa **si R5 dejara de andar**. Con b), el pedido seguiría de largo y M31 caería en R8, porque desde el club nunca sube más de unos 14° (`00-preparacion/02-catalogo`). Respondería 422 `R8_ALTURA_MINIMA`, el test fallaría por el `codigo`, y no se crearía nada. Con a), Marte pasaría el cielo y, con WireMock, quedaría 201 CONDICIONAL: **una reserva que habría que limpiar**. Además, `00-preparacion` ya comprueba las dos condiciones de b): `03-equipos` exige el Refractor PLANETARIA y OPERATIVO, y `02-catalogo` exige M31 CIELO_PROFUNDO |
| `R5_EQUIPO_NO_OPERATIVO`: cómo dejar un equipo no operativo | a) Cambiar el `data.sql` de ms-equipamiento; b) `POST /api/equipos/{id}/mantenimiento/inicio`; c) un daño con `POST /api/equipos/{id}/danios` | **c).** a) es de B y cambiaría los datos de las otras colecciones. b) también funciona, pero para volver a OPERATIVO hay que terminar el mantenimiento, que pone las horas en 0: no deja el equipo como estaba. c) es R7, el caso del dominio, y la reparación conserva las horas (C.8). Es el mismo patrón que el criterio 5 de la colección del proceso B (`02-instructor-rompe` y `06-instructor-repara`), que ya se corrió en verde |
| Qué equipo se rompe | a) Uno que la colección ya usa; b) el Dobson B (4) | **b).** Ningún pedido de la colección del proceso A usa el Dobson B. Si se rompiera el Refractor o el Dobson A, la CONFIRMADA, la CONDICIONAL, R8, R1 o R2 darían `R5_EQUIPO_NO_OPERATIVO` si la corrida se corta antes de la reparación. Lo usan las colecciones de C y D, pero el README pide `down -v` antes de la del proceso A si se corrió otra colección |
| Turnos | Fijos; relativos, con el script de la colección | **Relativos, un día distinto para cada pedido,** como los demás: `turnoR5NoApto` a +5 días y `turnoR5NoOperativo` a +8. Los días ocupados son +3 (R8), +4 (503), +6 (R1), +7 (R3), +9 (R2 y el turno de al lado) y +20 (CONDICIONAL), más el turno fijo. Los dos nuevos duran 1 h y empiezan en punto, así que cumplen R13 (entre 2 h y 30 días; decisión 0013, punto 4). **R17:** el Refractor tiene turnos a +4, +6, +9 y +20 y en el turno fijo, ninguno a +5. El Dobson B no tiene ninguno |
| Tests de los 422 | Solo el estado; estado, `codigo` y `regla` | **Estado, `codigo`, `regla` y que la respuesta no tenga `id`,** como R1, R2 y R3. El último test muestra que es el ProblemDetail y no una reserva |
| `R5_EQUIPO_NO_OPERATIVO`: objeto | a) Uno BRILLANTE (Marte); b) uno CIELO_PROFUNDO que depende del día (M42, M8, M13, M104); c) M31 | **c), M31 con el Dobson B.** Tiene que ser apto (CIELO_PROFUNDO con CIELO_PROFUNDO), así el único motivo del 422 es el estado. Con a), si R5 dejara de mirar el estado, saldría `R5_EQUIPO_NO_APTO` y taparía la falla. Con b), la elevación la calcula el servicio y el resultado dependería de la hora de la corrida. Con c), si R5 dejara de mirar el estado, el pedido caería en R8, como en el no apto: 422 `R8_ALTURA_MINIMA`, el test lo diría y no se crearía nada |
| Usuario de las reservas | Cualquier socio | **`socio.pleno`** (PLENO, ACTIVO, cuota al día, BASICA, cupo 2). Hoy R5 sale antes de ms-socios, así que el socio no cambia el resultado. Pero si R5 dejara de andar, `socio.pleno` pasa R1 y R3 con los dos equipos (BASICA), y el pedido llega a la regla que lo delata: R8 en los dos casos. En la semana de +5 y de +8 no tiene otras reservas, así que R2 tampoco frena |

**La limpieza y la preparación**

| Tema | Alternativas | Elegida y por qué |
|---|---|---|
| Protección por si el pedido del Dobson B crea una reserva | a) Ninguna, porque el 422 no crea nada; b) guardar el id si hubo 201 y cancelarlo en `03-limpieza` | **b), solo para el no operativo, como `03-cancelar-r8`.** Una reserva en un equipo roto es la peor basura que puede dejar la colección: la reasignación la tocaría cuando llegue el evento. Con M31 y el stack real, si R5 dejara de mirar el estado, R8 la frena antes, así que no se crearía. La protección cubre los casos en que el pedido pasa el cielo: **con el perfil `fake`**, el `EquipamientoClient` falso dice que el Dobson B está OPERATIVO aunque el real esté roto y el evaluador falso confirma, así que queda 201; y si alguien cambia el objeto del pedido o R8. El after-response guarda `idR5NoOperativo` **solo con un 201** (el before-request la borra), y `03-limpieza/05-cancelar-r5-no-operativo` la cancela con el token de `socio.pleno` (es su dueño, R15; el turno está a +8 días, así que no hay inasistencia) y la borra con el 200. Sin id cancela la reserva 0 y acepta 404 `RESERVA_NO_ENCONTRADA`, como las otras cancelaciones. El no apto no la necesita: con `fake` también responde 422, porque R5 está en `ReservaService` y el fake tiene las mismas aptitudes |
| Reparación en la limpieza | a) Solo en la subcarpeta del 422; b) también en `03-limpieza` | **b), en `03-limpieza/06-instructor-repara`.** Si la corrida se corta entre la rotura y la reparación, el Dobson B queda FUERA_DE_SERVICIO. Copia el test de `proceso-b/03-limpieza/05-instructor-repara/02-reparar-refractor.yml`: con 200, exige `estado` OPERATIVO; con 409, exige `TRANSICION_INVALIDA` y "está OPERATIVO" en el `detail` ("Equipo 4: no se puede reparar porque está OPERATIVO (tiene que estar FUERA_DE_SERVICIO)"). Así queda en verde las dos veces: con el equipo roto lo repara, y con el equipo ya reparado (lo normal) acepta el 409. Con EN_MANTENIMIENTO en el `detail`, o en la respuesta de un 200, falla y dice que hay que terminar el mantenimiento (`POST /api/equipos/4/mantenimiento/fin`) |
| El Dobson B al empezar | a) Confiar en el `data.sql`; b) un test más en `00-preparacion/03-equipos` | **b).** Exige que el Dobson B esté OPERATIVO, CIELO_PROFUNDO y BASICA. Si falla, el mensaje dice que **quedó roto de una corrida cortada** y que primero hay que correr `03-limpieza/06-instructor-repara`. Sin esto, el 422 podría venir de una rotura vieja y no de la de esta corrida. Va también en el paso 5 de "Cómo correrla" del README |

**El cambio de usuario**

| Tema | Alternativas | Elegida y por qué |
|---|---|---|
| Dónde van los pedidos del no operativo | a) Una subcarpeta con la auth de `instructor` y auth propia en los dos pedidos de `socio.pleno`; b) dos subcarpetas, cada una con su auth de carpeta; c) romper en una subcarpeta que se corre antes del Runner de `01-hito-1`, con el 422 suelto | **a), en `01-hito-1/09-r5-equipo-no-operativo`,** con seis pedidos: 01 ping de `instructor`, 02 romper el Dobson B, 03 ping de `socio.pleno`, 04 la reserva que espera el 422, 05 ping de `instructor`, 06 reparar. **Una sola corrida del Runner**, y el equipo queda roto unos segundos. La auth de la carpeta es la de `instructor`, copiada de `proceso-b/.../02-instructor-rompe/folder.yml` (`tokenConfig.id: instructor`, `login_hint=instructor`). Los pedidos 03 y 04 tienen su propia auth, copia exacta de la de la colección (`tokenConfig.id: socio`, `login_hint=socio.pleno`). Los otros cuatro heredan la de la carpeta. b) es el plan B (abajo). c) obliga a correr una subcarpeta antes que su carpeta madre, y el equipo queda roto toda la corrida |
| El segundo ping de `instructor` (05) | Reparar directamente | **Un ping antes de reparar.** Entre 02 y 06 puede haber un login de `socio.pleno` (en el 03, si su token venció). En la D.5 un login dejó el token de otra configuración con el último usuario (sigue abajo). Si el token de la carpeta quedó con `socio.pleno`, la reparación respondería 403 y el Dobson B quedaría roto. El ping lo detecta antes y su mensaje dice qué hacer |
| El 422 depende de la rotura de esta corrida | Confiar en el orden | **Una variable de ejecución, `dobsonBRoto`,** como `primeraR2Creada` en R2. El after-response del 02 la pone en "si" solo con un 201, y en "" con cualquier otra respuesta. El primer test del 04 la exige: si la rotura no salió en esta corrida, el 422 no prueba nada |
| Los pings | Solo el ping de la carpeta | **Un ping por cada cambio de usuario** (01, 03 y 05), que compara el `sub` del token con `instructorSub` o `socioPlenoSub`. El de `instructor` va a `/api/equipos/ping`, el servicio al que van la rotura y la reparación. El de `socio.pleno` va a `/api/reservas/ping`. Si un ping falla, el problema es el token y no la regla |
| Variables nuevas del entorno | — | **`instructorSub`** (`66666666-6666-6666-6666-666666666666`, el mismo valor que en las colecciones de B, C y D) y **`equipoDobsonB`** (`"4"`) |

**Que Bruno comparta el token por `tokenConfig.id` no está garantizado.** Lo que se sabe de la D.5 ([documento 09](09-proceso-a-reglas-socio.md), secciones 13 y 17):

- **lo que anduvo:** `01-hito-1/07-r2-socio-inicial` y `03-limpieza/04-socio-inicial` comparten el `id` `inicial`, y si el token sigue vigente, la limpieza no vuelve a pedir el login;
- **lo que pasó una vez al revés:** después de pedir los tokens de `socio.pleno`, `socio.moroso` y `socio.inicial`, el ping de `00-preparacion` respondió 200 con el `sub` de `socio.inicial`. El token de la colección había quedado con el último usuario que inició sesión, aunque cada carpeta tiene su propio `tokenConfig.id`. Se arregló borrando el token en la Auth de la colección y pidiéndolo de nuevo. En la segunda corrida no pasó, y **no se identificó la causa**.

Con la auth por pedido hay un riesgo más: que el login de un pedido (03 y 04, `id: socio`) pise el token de la carpeta (`id: instructor`), o al revés. Hasta ahora solo se probaron tokens de carpeta, nunca uno de pedido. Por eso hay un ping antes de cada pedido que depende del usuario. En el paso 4 se comprueba con el stack, en este orden:

1. si el 03 reusa el token de la colección sin pedir login, o lo pide;
2. si el 05 sigue viendo a `instructor` después del login de `socio.pleno`;
3. si el ping de `00-preparacion` sigue viendo a `socio.pleno` después de la subcarpeta. Es el síntoma de la D.5.

**Plan B, si la auth por pedido falla en el paso 4:** dos subcarpetas, cada una solo con auth de carpeta, el patrón ya probado:

- `01-hito-1/09-r5-rompe` (`instructor`): ping y rotura;
- `01-hito-1/10-r5-reserva` (`socio.pleno`, `tokenConfig.id: socio`): ping y 422;
- la reparación, solo en `03-limpieza/06-instructor-repara`.

Se corren en orden y después de `01-hito-1`, así que ninguna subcarpeta corre antes que su carpeta madre. El costo es una corrida más del Runner, y el Dobson B queda roto hasta la limpieza. Como ningún otro pedido de la colección lo usa, no cambia ningún resultado.

**El efecto del evento**

| Tema | Lo que pasa y por qué |
|---|---|
| Cuándo llega | El daño sobre un equipo OPERATIVO guarda un evento pendiente en la misma transacción (decisión 0003, punto 2). `ReintentoEventosTarea` de ms-equipamiento lo entrega en el segundo 0 del minuto siguiente (`eventos.reintento.cron`), a `POST /internal/eventos/equipos-no-operativos` |
| Qué hace ms-observaciones | `ReasignacionServiceImpl.procesarEquipoNoOperativo(4)`. **Reservas:** `futurasActivasDeEquipo(4)` vuelve vacía, porque ningún pedido de la colección deja una reserva en el Dobson B, así que no reasigna, no cancela y no avisa. **Noches:** si el equipo sigue roto, llama a `noches.quitarEquipo(4)`; si ya se reparó, solo escribe en el log "El equipo 4 volvió a estar operativo: no se quita de sus noches" (decisión 0029) |
| Depende del `down -v` del README | **Sin noches no se quita nada.** El README pide `down -v` antes de la colección del proceso A si se corrió otra antes. La del proceso D crea noches con el Dobson B. Sin ese `down -v`, una noche PROGRAMADA de otra corrida con el Dobson B podría perder ese equipo y bajar su cupo (R20), o pasar a CHARLA si era su único equipo. Con el volumen limpio, no hay noches |
| La reevaluación horaria | Recorre reservas, no equipos. Sin reservas en el Dobson B, no lo toca |
| La reparación | No genera un evento (C.8) |
| El perfil `fake` | Si el 04 creó una reserva (la protección de arriba), el evento la encuentra, pero el `EquipamientoClient` falso dice que el equipo está OPERATIVO: no la toca y no quita nada de las noches |

**Lo que no se hace**

| Tema | Por qué |
|---|---|
| ¿Decisión nueva? | **No.** No cambia ningún contrato: los dos códigos, `danios` y `reparacion` ya están en el Anexo A, y el realm ya tiene a `instructor`. Son decisiones sobre cómo probar, con el mismo criterio que los documentos 07 y 09. La auth por pedido es nueva en la colección, pero no es contrato: si el paso 4 la descarta, queda el plan B |
| ¿Se reescriben los documentos 13, 17 y 18? | **No.** Están fusionados (MR !72, !90 y !92): cada uno suma una línea "Resuelto en…" en su sección 17 |
| ¿Se renumeran los pedidos para seguir el orden de C.2 (R5 antes que R1)? | **No.** Habría que renombrar archivos de un MR fusionado y las referencias del README y de `docs/errores.md`. Los nuevos van al final de `01-hito-1`: `08-r5-equipo-no-apto.yml` y la subcarpeta `09-r5-equipo-no-operativo` |

**Consecuencias.**
- Correr la colección completa pide cuatro usuarios (`socio.pleno`, `socio.moroso`, `socio.inicial` e `instructor`) y **ocho corridas del Runner** en lugar de seis: se suman `01-hito-1/09-r5-equipo-no-operativo` y `03-limpieza/06-instructor-repara`. Con el plan B, nueve.
- Cada corrida deja un registro de daño del Dobson B en ms-equipamiento (`GET /api/equipos/4/danios`). La reparación no lo borra. No cambia ninguna regla, porque el estado es lo que cuenta. **Nadie cuenta los daños** (revisado el 17/11/2026):
  - los únicos `GET .../danios` de las colecciones son de la matriz (`01-socio-pleno/06-danios-de-un-equipo` y `03-sin-token/03-equipamiento-danios-de-un-equipo`), sobre el equipo 3, y esperan 403 y 401 sin leer la lista;
  - los pedidos que crean daños en las colecciones de B, C y D miran el 201 y el estado, no el `danioId` ni cuántos hay;
  - los tests de ms-equipamiento usan Testcontainers, con una base propia, y no ven la del demo.

  Igual, el `down -v` del README entre colecciones también limpia estos registros.
- Si una corrida se corta con el Dobson B roto, la siguiente se frena en `00-preparacion/03-equipos`, que dice que hay que correr `03-limpieza/06-instructor-repara`.
