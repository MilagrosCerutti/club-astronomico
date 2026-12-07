# 19 · Colección E2E del proceso A: equipo no apto y equipo no operativo (R5)
Autora: Valentina Bolaño (D) · MR: !96 · Revisora: Milagros Cerutti (B), en lugar de C (anillo, plan 6.5), como en los MR !70, !72, !82, !90 y !92, según lo acordado en el grupo · Estado: probado (ocho corridas del Runner, dos veces completas y en verde, y una corrida cortada, por el Gateway con el perfil `demo` y Bruno 4.3.0, 17/11/2026; sección 13). No cambia código ni tests de ningún servicio · Rama: `test/d-proceso-a-r5` · Base: `develop` en `a6bd836` (incluye los MR !90 y !92) · Decisiones: no hay una decisión nueva (sección 4); la próxima libre es la 0031 (la 0030 la usó A en el MR !94) · Continúa: las secciones 17 de los documentos [13](13-readme-hito-3.md), [17](17-validaciones-swagger.md) y [18](18-textos-y-seguridad.md)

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

**Resultado de la prueba (sección 13):**
- Bruno reconoce la auth por pedido: el 03 muestra OAuth 2.0 con `login_hint=socio.pleno`.
- El 03 usó el token de la colección sin pedir login.
- El 05 siguió viendo a `instructor`, también sin login.
- El ping de `00-preparacion` siguió viendo a `socio.pleno`.

No se cruzó ningún token en dos vueltas completas. Ayudó también otro cambio, que salió de la D.5: **pedir al principio solo el token de la colección**, y que cada subcarpeta pida su login cuando el Runner llega a ella. Pasó a las Docs de la colección y al README.

**Plan B, si la auth por pedido falla en el paso 4:** dos subcarpetas, cada una solo con auth de carpeta, el patrón ya probado:

- `01-hito-1/09-r5-rompe` (`instructor`): ping y rotura;
- `01-hito-1/10-r5-reserva` (`socio.pleno`, `tokenConfig.id: socio`): ping y 422;
- la reparación, solo en `03-limpieza/06-instructor-repara`.

Se corren en orden y después de `01-hito-1`, así que ninguna subcarpeta corre antes que su carpeta madre. El costo es una corrida más del Runner, y el Dobson B queda roto hasta la limpieza. Como ningún otro pedido de la colección lo usa, no cambia ningún resultado.

**El plan B no se usó:** la auth por pedido anduvo en el paso 4. Queda anotado por si una versión nueva de Bruno deja de compartir el token en la auth de un pedido.

**El efecto del evento**

| Tema | Lo que pasa y por qué |
|---|---|
| Cuándo llega | El daño sobre un equipo OPERATIVO guarda un evento pendiente en la misma transacción (decisión 0003, punto 2). `ReintentoEventosTarea` de ms-equipamiento lo entrega en el segundo 0 del minuto siguiente (`eventos.reintento.cron`), a `POST /internal/eventos/equipos-no-operativos` |
| Qué hace ms-observaciones | `ReasignacionServiceImpl.procesarEquipoNoOperativo(4)`. **Reservas:** `futurasActivasDeEquipo(4)` vuelve vacía, porque ningún pedido de la colección deja una reserva en el Dobson B, así que no reasigna, no cancela y no avisa. **Noches:** si el equipo sigue roto, llama a `noches.quitarEquipo(4)`; si ya se reparó, solo escribe en el log "El equipo 4 volvió a estar operativo: no se quita de sus noches" (decisión 0029) |
| Depende del `down -v` del README | **Sin noches no se quita nada.** El README pide `down -v` antes de la colección del proceso A si se corrió otra antes. La del proceso D crea noches con el Dobson B. Sin ese `down -v`, una noche PROGRAMADA de otra corrida con el Dobson B podría perder ese equipo y bajar su cupo (R20), o pasar a CHARLA si era su único equipo. Con el volumen limpio, no hay noches |
| La reevaluación horaria | Recorre reservas, no equipos. Sin reservas en el Dobson B, no lo toca |
| La reparación | No genera un evento (C.8) |
| El perfil `fake` | Si el 04 creó una reserva (la protección de arriba), el evento la encuentra, pero el `EquipamientoClient` falso dice que el equipo está OPERATIVO: no la toca y no quita nada de las noches |
| Lo que se vio (sección 13) | Los dos casos. En la corrida normal, reparado antes del evento: "El equipo 4 volvió a estar operativo: no se quita de sus noches". En la corrida cortada, todavía roto: la entrega y el `POST` del evento, sin ninguna línea de `ReasignacionServiceImpl`. En ninguno de los dos hubo avisos |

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

## 5. Estructura de archivos

Rutas relativas a `docs/pruebas/proceso-a/`, salvo las que empiezan con `README.md` o `docs/`.

| Archivo | Nuevo o modificado | Responsabilidad |
|---|---|---|
| `opencollection.yml` | Modificado | Turnos `turnoR5NoApto` (+5 días) y `turnoR5NoOperativo` (+8). Docs: usuarios y carpetas, tokens (solo el de la colección al principio, auth por pedido comprobada), orden de las ocho corridas, la corrida cortada, "Volver a correrla" y "Perfil fake" |
| `environments/demo.yml` | Modificado | `instructorSub` y `equipoDobsonB` |
| `00-preparacion/03-equipos.yml` | Modificado | Test del Dobson B: OPERATIVO, CIELO_PROFUNDO y BASICA, con el mensaje de la corrida cortada |
| `01-hito-1/08-r5-equipo-no-apto.yml` | Nuevo | 422 `R5_EQUIPO_NO_APTO`: M31 con el Refractor, con el token de la colección |
| `01-hito-1/09-r5-equipo-no-operativo/folder.yml` | Nuevo | OAuth2 de la carpeta: `tokenConfig.id: instructor`, `login_hint=instructor` (copia de `proceso-b/.../02-instructor-rompe`) |
| `01-hito-1/09-r5-equipo-no-operativo/01-ping-instructor.yml` | Nuevo | El token es de `instructor` |
| `01-hito-1/09-r5-equipo-no-operativo/02-romper-dobson-b.yml` | Nuevo | 201 `FUERA_DE_SERVICIO`; `dobsonBRoto` |
| `01-hito-1/09-r5-equipo-no-operativo/03-ping-socio-pleno.yml` | Nuevo | Auth propia (`id: socio`): el token es de `socio.pleno` |
| `01-hito-1/09-r5-equipo-no-operativo/04-r5-equipo-no-operativo.yml` | Nuevo | Auth propia (`id: socio`): 422 `R5_EQUIPO_NO_OPERATIVO`; `idR5NoOperativo` solo con un 201 |
| `01-hito-1/09-r5-equipo-no-operativo/05-ping-instructor.yml` | Nuevo | El token de la carpeta sigue siendo de `instructor` |
| `01-hito-1/09-r5-equipo-no-operativo/06-reparar-dobson-b.yml` | Nuevo | 200 `OPERATIVO`, o 409 `TRANSICION_INVALIDA` si ya estaba |
| `03-limpieza/05-cancelar-r5-no-operativo.yml` | Nuevo | Cancela la reserva del Dobson B si existe; si no, 404 |
| `03-limpieza/06-instructor-repara/folder.yml` | Nuevo | La misma OAuth2 que la carpeta de R5 (`id: instructor`) |
| `03-limpieza/06-instructor-repara/01-ping.yml` | Nuevo | El token es de `instructor` |
| `03-limpieza/06-instructor-repara/02-reparar-dobson-b.yml` | Nuevo | El mismo test que el 06 de la subcarpeta |
| `README.md` | Modificado | "Estado al…" (colecciones E2E), la fila de la colección A, la tabla "Para repetirla", "Qué prueba", los pasos 4 y 5 de "Cómo correrla" y la corrida de R5 |
| `docs/errores.md` | Modificado | Filas de `NO_AUTENTICADO` y `PROHIBIDO` de ms-observaciones, `R2_CUPO_AGOTADO`, las dos de R5, `TRANSICION_INVALIDA` de ms-equipamiento, la línea de D en "Para confirmar" y la línea de revisión |
| `docs/integrantes/d/13`, `17` y `18` | Modificados | Una línea "Resuelto en…" en la sección 17 de cada uno, por R5 (en el 18, dos: también las filas de `docs/errores.md`). Después del merge de `develop`, una más en el 17 (`NochePedido`, MR !94 de A) y otra en el 18 (`proceso-b.md`, MR !93 de A). Nada más cambia |
| `docs/integrantes/d/19-proceso-a-r5.md` | Nuevo | Este documento |

No se tocó código ni tests de ningún servicio.

Commits:

| # | Commit | Mensaje | Qué lleva |
|---|---|---|---|
| 1 | `a6e895b` | `docs(obs-reserva): documento 19, secciones 1 a 4, pedidos de R5 en la coleccion del proceso A` | Este documento, secciones 1 a 4 |
| 2 | `4a4c773` | `test(obs-reserva): pedido de R5_EQUIPO_NO_APTO en la coleccion del proceso A` | `08-r5-equipo-no-apto`, el turno a +5 y las Docs; en este documento, que nadie cuenta los daños |
| 3 | `fa0ef8a` | `test(obs-reserva): pedido de R5_EQUIPO_NO_OPERATIVO con rotura y reparacion del Dobson B, y su limpieza` | La subcarpeta, las dos piezas de la limpieza, el entorno, `03-equipos`, el turno a +8 y las Docs; en este documento, el objeto M31 y la razón de la protección |
| 4 | `b6fcbd0` | `docs(obs-reserva): documento 19, secciones 5 a 17, README, errores y lineas Resuelto en los documentos 13, 17 y 18` | Este documento completo, el README, `docs/errores.md`, las Docs de la colección (tokens) y las líneas "Resuelto en…" |
## 6. Explicación de los cambios

**`08-r5-equipo-no-apto`.** Es un `POST /api/reservas` suelto en `01-hito-1`, con `auth: inherit` (el token de `socio.pleno` de la colección). El cuerpo lleva `equipoRefractor`, `objetoM31`, `sitioClub` y el turno a +5 días. Los tests exigen 422, `codigo`, `regla`, el `detail` exacto y que la respuesta no tenga `id`. Todos comparten una pista: si el `codigo` es `R8_ALTURA_MINIMA`, dice "R5 dejó de controlarse"; si no, muestra el estado y el `codigo` que llegaron.

**La subcarpeta `09-r5-equipo-no-operativo`.** La auth de la carpeta es la de `instructor`, y la heredan el 01, el 02, el 05 y el 06. El 03 y el 04 declaran en `http.auth` el bloque OAuth2 completo de la colección (`tokenConfig.id: socio`, `login_hint=socio.pleno`), en lugar de `auth: inherit`. Bruno guarda un token por `tokenConfig.id`, así que esos dos pedidos usan el mismo token que la colección.

| Pedido | Qué hace | Qué exige |
|---|---|---|
| 01 | `GET /api/equipos/ping` | 200 y `usuario` = `instructorSub` |
| 02 | `POST /api/equipos/{{equipoDobsonB}}/danios` con `{"descripcion": "…"}` | 201, `equipoId` 4 y `estado` FUERA_DE_SERVICIO. Con 403, la pista dice que el token no es de instructor |
| 03 | `GET /api/reservas/ping` | 200 y `usuario` = `socioPlenoSub` |
| 04 | `POST /api/reservas`: M31 con el Dobson B a +8 días | `dobsonBRoto` = "si", 422, `R5_EQUIPO_NO_OPERATIVO`, `regla` R5, `detail` "El equipo no está operativo" y sin `id`. Pistas para `R8_ALTURA_MINIMA` (R5 dejó de mirar el estado), `R5_EQUIPO_NO_APTO` (se miró la aptitud antes) y `PROHIBIDO` (el token no es de socio), y para un 201 |
| 05 | `GET /api/equipos/ping` | 200 y `usuario` = `instructorSub`, con la pista de que el login del 03 pudo pisarlo |
| 06 | `POST /api/equipos/{{equipoDobsonB}}/reparacion`, sin cuerpo | 200 con `estado` OPERATIVO, o 409 `TRANSICION_INVALIDA` con "está OPERATIVO" en el `detail` |

**Variables de ejecución.** Bruno las conserva entre corridas de la misma sesión, así que cada una se borra antes de usarse, como `primeraR2Creada`:

| Variable | Dónde se borra | Dónde se escribe | Quién la lee |
|---|---|---|---|
| `dobsonBRoto` | before-request del 02 (`""`) | after-response del 02, solo con 201 (`"si"`) | El primer test del 04 |
| `idR5NoOperativo` | before-request del 04 (`""`), y after-response de `03-limpieza/05` con un 200 | after-response del 04, solo con 201 | `03-limpieza/05` |
| `idCancelarR5NoOperativo` | — | before-request de `03-limpieza/05`: `idR5NoOperativo` o `0` | La URL y los tests de `03-limpieza/05` |

**`03-limpieza/05-cancelar-r5-no-operativo`.** Es el patrón de `03-cancelar-r8`. Sin id guardado, `POST /api/reservas/0/cancelacion`: el `{id}` es un `Long` válido (el MR !90 no agregó `@Positive`; documento 17, línea 89), llega al servicio, y `buscar(0)` responde 404 `RESERVA_NO_ENCONTRADA` antes de mirar el dueño. Con un id, espera 200 CANCELADA con motivo SOCIO.

**`03-limpieza/06-instructor-repara`.** Un ping y la reparación, con el mismo test que el 06 de la subcarpeta, copiado de `proceso-b/03-limpieza/05-instructor-repara/02-reparar-refractor.yml`.

**`00-preparacion/03-equipos`.** Un test más, con el mismo `buscar` que los otros. Si el Dobson B no está OPERATIVO, el mensaje muestra su estado y dice que corra `03-limpieza/06-instructor-repara` y empiece de nuevo.

**El script de la colección.** Dos líneas más con la misma función `turno(dias, nombre)`, que fija `<nombre>Inicio` y `<nombre>Fin` en un turno de 1 h que empieza en punto.

## 7. Flujo de ejecución

La corrida 5 (`01-hito-1/09-r5-equipo-no-operativo`), con el reloj de la primera vuelta:

1. **01:** Bruno pide el login de `instructor` (el primero de ese usuario) y manda el ping a ms-equipamiento por el Gateway.
2. **02:** `POST /api/equipos/4/danios`. ms-equipamiento deja el Dobson B FUERA_DE_SERVICIO y guarda el registro de daño y un evento pendiente, en una transacción (20:27:02 hora local, 23:27:02 UTC).
3. **03:** con el token de la colección, el ping a ms-observaciones.
4. **04:** `POST /api/reservas`. `ReservaService.verificar`:
   1. R13, válido;
   2. R17, sin reservas ni noches del Dobson B;
   3. objeto y sitio, existen;
   4. `EquipamientoClient.obtenerEquipo(4)`, que es `GET /internal/equipos/4`;
   5. `controlarEquipo`, que encuentra FUERA_DE_SERVICIO y lanza `ReglaNegocioException("R5", "R5_EQUIPO_NO_OPERATIVO", …)`.

   El manejador de commons responde 422. No se llama a ms-socios ni al evaluador, y no se guarda nada.
5. **05:** el ping a ms-equipamiento con el token de la carpeta.
6. **06:** `POST /api/equipos/4/reparacion`. ms-equipamiento lo pasa a OPERATIVO sin tocar las horas, y no genera evento (23:27:06 UTC).
7. **Después:** en el segundo 0 del minuto siguiente, `ReintentoEventosTarea` entrega el evento a `POST /internal/eventos/equipos-no-operativos` (202). `ReasignacionServiceImpl` no encuentra reservas, consulta el equipo, lo ve OPERATIVO y escribe "El equipo 4 volvió a estar operativo: no se quita de sus noches".

El 08 recorre el mismo camino hasta el paso 4.5, con el Refractor OPERATIVO: pasa el estado y falla en la aptitud.

## 8. Interacciones

| Desde | Hacia | Para qué |
|---|---|---|
| Bruno | Keycloak (`club-web`, Authorization Code con PKCE) | Los tokens de `socio.pleno` y de `instructor` |
| Bruno | Gateway → ms-equipamiento | Ping, daño y reparación (rol INSTRUCTOR) |
| Bruno | Gateway → ms-observaciones | Ping, las dos reservas y la cancelación de protección (rol SOCIO) |
| ms-observaciones | ms-equipamiento (`GET /internal/equipos/{id}`, token de servicio) | El equipo para R5; y, con el evento, si sigue sin estar operativo |
| ms-equipamiento | ms-observaciones (`POST /internal/eventos/equipos-no-operativos`) | El evento del daño |

No cambia ninguna interacción: todas existían. Lo nuevo es que la colección del proceso A provoca las dos primeras con `instructor`.

## 9. Persistencia

No cambia ninguna entidad ni consulta. Lo que deja cada corrida en la base del demo:
- **ms-equipamiento:** una fila de registro de daño del Dobson B y un evento pendiente que queda entregado. El equipo termina OPERATIVO con las mismas horas que tenía (la reparación no las reinicia).
- **ms-observaciones:** nada. Los dos 422 no guardan la reserva, y la cancelación de protección responde 404.

Nadie cuenta los registros de daño (sección 4), y el `down -v` del README entre colecciones los borra.

## 10. Validaciones y reglas

**R5, en el orden de `controlarEquipo`:**

| Caso | Resultado | Dónde se prueba |
|---|---|---|
| Equipo FUERA_DE_SERVICIO, apto | 422 `R5_EQUIPO_NO_OPERATIVO` | `ReservaServiceCrearTest.unEquipoNoOperativoSeRechazaSinLlamarASocios` (también EN_MANTENIMIENTO); `09-r5-equipo-no-operativo/04` |
| Equipo OPERATIVO, PLANETARIA, objeto CIELO_PROFUNDO | 422 `R5_EQUIPO_NO_APTO` | `ReservaServiceCrearTest.laAptitudDelEquipoTieneQueServirParaElObjeto`; `08-r5-equipo-no-apto` |
| Equipo OPERATIVO, AMBAS | Pasa | La misma tabla de aptitud; en la colección, R3 (`06`) pasa R5 con el telescopio principal |
| ACCESORIO, aunque sea apto | 422 `R5_EQUIPO_NO_APTO` | `ReservaServiceCrearTest.unAccesorioSeRechazaAunqueSeaApto`. Sin pedido: el `data.sql` no tiene accesorios |
| Al modificar | Igual que al crear | `ReservaServiceModificarTest.conUnEquipoNoOperativoQuedaIgual` y `conUnEquipoNoAptoQuedaIgual`. Sin pedido |

**Los controles anteriores** que tienen que pasar los dos pedidos: R13 (turnos de 1 h en punto, a +5 y +8 días), R17 (días sin otros turnos del mismo equipo), objeto y sitio, y que el equipo exista. Están en las Docs de cada pedido.

**R7 y C.8** en ms-equipamiento: el daño desde OPERATIVO deja FUERA_DE_SERVICIO y genera un evento; la reparación solo sale desde FUERA_DE_SERVICIO, y desde OPERATIVO responde 409 `TRANSICION_INVALIDA`. La colección prueba las dos ramas de la reparación: el 200 (en la subcarpeta, y en `03-limpieza/06` después de la corrida cortada) y el 409 (en `03-limpieza/06` después de una corrida normal).

## 11. Manejo de errores

| Respuesta | Dónde | Qué hace la colección |
|---|---|---|
| 422 `R5_EQUIPO_NO_APTO` | `08` | Es lo esperado: exige `regla` R5, el `detail` y que no haya `id` |
| 422 `R5_EQUIPO_NO_OPERATIVO` | `09/04` | Lo mismo |
| 422 `R8_ALTURA_MINIMA` | `08` o `09/04` | Falla, con la pista de que R5 dejó de controlarse |
| 201 | `09/04` | Falla (salvo con el perfil `fake`, donde es lo esperable); el after-response guarda el id y `03-limpieza/05` la cancela |
| 403 `PROHIBIDO` | `09/02`, `09/04`, `09/06` | Falla, con la pista de qué token revisar |
| 409 `TRANSICION_INVALIDA` | `09/06` y `03-limpieza/06/02` | Lo acepta si el `detail` dice "está OPERATIVO"; con otro estado, falla y dice qué hacer |
| 404 `RESERVA_NO_ENCONTRADA` | `03-limpieza/05` | Lo acepta cuando no había id: "nada que cancelar" |

No cambia ningún código de error ni ningún `detail`.

## 12. Seguridad

No cambia ninguna configuración de seguridad. La colección usa los roles como están:
- **INSTRUCTOR** para `POST /api/equipos/{id}/danios` y `/reparacion` (`@PreAuthorize("hasRole('INSTRUCTOR')")` en ms-equipamiento). `reportadoPor` sale del `sub` del token, nunca del cuerpo.
- **SOCIO** para `POST /api/reservas` y la cancelación. Solo el dueño cancela (R15): por eso `03-limpieza/05` usa el token de `socio.pleno`, el mismo que creó la reserva si se creó.
- **Cada cambio de usuario tiene un ping** que compara el `sub`. Un 403 o un 422 con el token equivocado no se confunde con la regla.
- **Los tokens no se guardan en el repositorio:** Bruno los pide en cada sesión, y el `.env` de la colección sigue ignorado.

## 13. Pruebas

**Antes del paso 4:** los scripts de los pedidos nuevos y del de la colección se compilaron con Node (`new Function`), 15 en total, sin errores. No se validó el YAML con un parser (no hay uno instalado). Lo validó Bruno al abrir la colección.

**Corrida por el Gateway** (D, 17/11/2026, Bruno 4.3.0, perfil `demo` después de `down -v`, `SociosClient` real). Al principio se pidió solo el token de la colección (`socio.pleno`).

**Comprobación 0:** el pedido `09/03` muestra OAuth 2.0 (Authorization Code, PKCE, `club-web`) con `...auth?prompt=login&login_hint=socio.pleno`. Bruno reconoce la auth por pedido.

**Primera vuelta, todo en verde:**

| # | Corrida | Pedidos | Tests | Login | Resultado |
|---|---|---|---|---|---|
| 1 | `00-preparacion` | 4 | 13 | No | Dobson B OPERATIVO incluido |
| 2 | `01-hito-1` | 6 | 22 | No | El 08 en 422 `R5_EQUIPO_NO_APTO`, `regla` R5, el `detail` y sin `id`. No entró a las subcarpetas |
| 3 | `05-r1-socio-moroso` | 2 | 6 | `socio.moroso` | 422 R1 |
| 4 | `07-r2-socio-inicial` | 3 | 10 | `socio.inicial` | 201 y 422 R2 |
| 5 | `09-r5-equipo-no-operativo` | 6 | 16 | `instructor`, solo al empezar | 02: 201 FUERA_DE_SERVICIO; 04: 422 `R5_EQUIPO_NO_OPERATIVO` (`regla`, `detail`, sin `id`, "se rompió en esta corrida"); 06: 200 OPERATIVO |
| 6 | `03-limpieza` | 4 | 6 | `socio.pleno` | El 05 en 404 `RESERVA_NO_ENCONTRADA` |
| 7 | `03-limpieza/04-socio-inicial` | 1 | 2 | `socio.inicial` | 200 CANCELADA, motivo SOCIO |
| 8 | `03-limpieza/06-instructor-repara` | 2 | 3 | `instructor` | 409 `TRANSICION_INVALIDA` aceptado |

**Las comprobaciones del token:**
1. El 03 no pidió login: usó el token `socio` de la colección, pedido unos 3 o 4 minutos antes.
2. El 05 vio a `instructor` sin pedir login.
3. El *Send* de `00-preparacion/01-ping` después de la corrida 5 pidió login, porque el token ya había vencido, y dio 3 de 3 con `socio.pleno`.

**El evento en la corrida 5** (caso "reparado antes del evento"; horas en UTC):

```
23:27:02.715Z ms-equipamiento   POST /api/equipos/4/danios
23:27:06.315Z ms-equipamiento   POST /api/equipos/4/reparacion
23:28:00.785Z ms-observaciones  POST /internal/eventos/equipos-no-operativos
23:28:01.230Z ms-observaciones  ReasignacionServiceImpl: El equipo 4 volvió a estar operativo: no se quita de sus noches
23:28:01.253Z ms-equipamiento   Evento dc1c340e-... entregado: equipo 4 FUERA_DE_SERVICIO (DANIO), intento 1
```

Ningún aviso del evento: las únicas líneas "Aviso al socio" son de las reservas 1, 2 y 3, creadas en las corridas 2 y 4. El `Completed 202` no se ve porque el patrón del `Select-String` no lo incluía.

**Segunda vuelta** (sin `down -v` y sin pedir tokens antes): las ocho corridas en verde. Hubo login en las corridas 2, 3 y 7, y no en la 1, 4, 5, 6 y 8. Bruno pidió login solo cuando ya había vencido el último token de ese usuario, y los pings confirmaron el usuario de cada corrida.

**Corrida cortada:**
1. *Send* del 01 y del 02 de la subcarpeta. El 02 dio 201 FUERA_DE_SERVICIO, a las 23:40:56Z.
2. `00-preparacion`: falló solo el test del Dobson B, con "El Dobson B no está OPERATIVO (FUERA_DE_SERVICIO): quedó roto de una corrida cortada. Primero corré 03-limpieza/06-instructor-repara, y después empezá de nuevo por 00-preparacion". El resto, en verde.
3. El log con el equipo roto (caso "todavía roto, sin noches"): 23:40:56.728Z `POST danios`, 23:41:00.125Z `POST /internal/eventos/equipos-no-operativos` y 23:41:00.595Z `Evento c4917738-... entregado`. Ninguna línea de `ReasignacionServiceImpl` y ningún aviso.
4. `03-limpieza/06-instructor-repara`: en verde, con **200 OPERATIVO**.
5. `00-preparacion`: todo en verde.
6. El log después de reparar: 23:44:46.476Z `POST /api/equipos/4/reparacion`, y ningún otro evento del equipo 4.

**Lo que no se corrió:**
- **La suite de ms-observaciones:** esta tarea no cambia código ni tests.
- **El perfil `fake`:** el 201 del no operativo con `fake` y su cancelación no se probaron. Están razonados en la sección 4.
- **El 503 de `02-manual`:** no cambió.

## 14. Configuración

- **Entorno `demo` de la colección:** `instructorSub` (`66666666-6666-6666-6666-666666666666`, el mismo valor que en las colecciones de B, C y D) y `equipoDobsonB` (`"4"`).
- **Script de la colección:** `turnoR5NoApto` y `turnoR5NoOperativo`, relativos al "ahora" del servidor como los demás.
- No cambia el `.env` de la colección (`DESFASE_SEGUNDOS`, `SOCIOS_DETENIDO`) ni ningún archivo de configuración de los servicios.

## 15. Integración con el resto

- **B (ms-equipamiento):** la colección usa sus endpoints públicos de daño y reparación tal cual, y provoca su evento. Cada corrida deja un registro de daño del Dobson B.
- **Otras colecciones:** las de C y D también usan el Dobson B. El README pide `down -v` antes de la del proceso A si se corrió otra, y antes de la de C si se corrió la del proceso A. Si una corrida de A se corta con el Dobson B roto, `00-preparacion` lo frena, y `03-limpieza/06-instructor-repara` lo arregla.
- **A (realm):** usa el usuario `instructor` que ya existe.
- **C (`docs/procesos/proceso-a.md`):** su sección "Cinco resultados de la colección E2E" lista los cinco resultados del Hito 1 y no los rechazos por el socio ni por el equipo. El texto de R5 del recorrido (paso 4 y la línea 140) sigue siendo correcto. Va como aviso en el texto del MR (sección 17).

## 16. Relación con el enunciado

- **Plan 8.2, etapa 11** (validaciones y errores): D compila el catálogo de errores, y ahora los dos códigos de R5 tienen un pedido por el Gateway además de los tests de servicio.
- **Hito 1 (plan 8.2, etapa 5) y proceso A del dominio:** el paso 3 ("debe estar operativo y ser apto para el objeto") queda demostrado de punta a punta, con usuarios reales de Keycloak.
- **Dominio, sección 9:** reportar un daño y reparar son del instructor; reservar, del socio. La colección usa cada rol para lo suyo.
- **reglas del equipo, regla 8:** los valores límite de R5 (el orden estado-aptitud, el ACCESORIO, AMBAS) siguen en los tests de servicio (sección 10). La colección prueba un caso de cada código.

## 17. Limitaciones y pendientes

**Lo que no cubre la colección**
- **Un equipo roto y además no apto** (el orden de C.2, estado antes que aptitud) no tiene pedido, y tampoco un test de servicio que combine los dos. Lo fija el orden de `controlarEquipo`. Si se quiere fijar con un test, va en `ReservaServiceCrearTest` (es mío): un equipo FUERA_DE_SERVICIO y PLANETARIA con un objeto CIELO_PROFUNDO tiene que dar `R5_EQUIPO_NO_OPERATIVO`.
- **El ACCESORIO y R5 al modificar** solo tienen tests de servicio: el `data.sql` no tiene accesorios, y la colección no modifica reservas.
- **El perfil `fake`** no se corrió (sección 13).

**Riesgos conocidos**
- **La auth por pedido se comprobó con Bruno 4.3.0.** Si otra versión deja de compartir el token en la auth de un pedido, los pings 03 y 05 lo detectan, y el plan B está en la sección 4.
- **El momento del evento** no se controla: según el segundo en que se corra, la corrida 5 deja una línea de log u otra (sección 4). Las dos están probadas y en ninguna cambia nada, siempre que no haya noches (el `down -v` del README).
- **Cada corrida suma un registro de daño** del Dobson B. Hoy nadie los cuenta.

**Pendientes**
- **El número del MR (!96):** ya está en el encabezado de este documento y en la fila de la colección A de "Pruebas de punta a punta" del README, en un commit chico después de abrir el MR, como en el documento 18.
- **"Estado al 15/11/2026" del README:** se agregó "y por el equipo" en la fila de colecciones E2E, sin cambiar la fecha, porque el resto de la tabla no se volvió a revisar. Se actualiza en la próxima revisión del estado.
  - **Resuelto en el [documento 20](20-readme-y-resueltos.md)** (`docs/d-readme-y-resueltos`): la tabla se revisó entera contra `develop` en `e68f979`, y el título pasó a "Estado al 18/11/2026". La fila de colecciones E2E quedó como la dejó este MR.

**Avisos a otras dueñas, sin pedido de revisión** (van en el texto del MR)
- **C:** `docs/procesos/proceso-a.md`, sección "Cinco resultados de la colección E2E" (líneas 48 a 58): lista los cinco resultados del Hito 1, pero no los rechazos por el socio (R1, R3 y R2, MR !52) ni por el equipo (R5, este MR). Si quiere sumarlos, los pedidos son `01-hito-1/05-r1-socio-moroso/02-r1-cuota-atrasada`, `06-r3-sin-habilitacion`, `07-r2-socio-inicial/03-r2-cupo-agotado`, `08-r5-equipo-no-apto` y `09-r5-equipo-no-operativo/04-r5-equipo-no-operativo`.
- **A, por un posible conflicto en `docs/errores.md`:** A quedó en cambiar `NochePedido` y actualizar en su MR la fila de `VALIDACION` de ms-observaciones (línea 39). Lo hizo en el MR !94 (decisión 0030), y el documento 17 suma su línea "Resuelto en…". Este MR cambia en ese archivo:
  - la línea de revisión del encabezado (línea 5);
  - las filas 43 (`NO_AUTENTICADO`), 47 (`PROHIBIDO`), 65 (`TRANSICION_INVALIDA`), 70 (`R2_CUPO_AGOTADO`), 72 y 73 (R5);
  - la línea de D en "Para confirmar" (110).

  No toca la 39. Git marca conflicto cuando dos cambios caen en las mismas líneas o en líneas pegadas, así que si este MR se fusiona antes, al traer `develop` lo más probable es que choque solo la línea 5, si A suma ahí su propia entrada. Se resuelve dejando las dos.

  **Pasó al revés, y ya está resuelto:** el MR !94 de A se fusionó primero, y al traer `develop` a esta rama chocó solo la línea 5, como se esperaba. Quedaron las dos oraciones sin cambios, primero la del !94 y después la de D. La fila 39 quedó como la dejó el !94, y las filas de este MR, como estaban. A no tiene que hacer nada.
- **B y A:** las colecciones de los procesos C (B) y D (A) también rompen el Dobson B. No hace falta cambiar nada: el `down -v` del README las separa, y la del proceso A deja el equipo OPERATIVO al terminar.
