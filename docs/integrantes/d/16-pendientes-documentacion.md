# 16 · Pendientes de documentación después del Hito 3
Autora: Valentina Bolaño (D) · MR: pendiente · Revisoras: Trinidad Sivoff (A), porque este MR cubre los pendientes de la sección 17 de su [documento 15](../a/15-proceso-b.md), y Milagros Cerutti (B), autora principal del proceso C, que revisó [`proceso-c.md`](../../procesos/proceso-c.md) en el MR !68 · Estado: borrador (secciones 1 a 4) · Rama: `docs/d-pendientes-documentacion` · Base: `develop` en `3226d39` (merge del MR !78) · Decisiones: no hay una decisión nueva (sección 4); la próxima libre sigue siendo la 0030 · Continúa: documentos 11 (`proceso-c.md`), 14 (verificación del Hito 3) y 15 (MR !79)

## 1. Objetivo funcional

Después del Hito 3 quedaron textos que ya no describen lo que hace el sistema. Este MR los pone al día, sin cambiar código:

- **El recorrido del proceso C** (`proceso-c.md`) todavía cuenta como limitación el "evento atrasado", que ya está resuelto, y dice que un choque en el cierre automático sale como WARN con stack trace, cuando hoy es un INFO. También cita textos de log y un orden de pasos de la reevaluación que cambiaron en el MR !79.
- **El README** no muestra lo que se fusionó desde el MR !72: el recorrido del proceso A, los pedidos de APIs caídas, el arreglo del `mvnw`, el DER de noches y varios documentos. Además, le faltan las correcciones que salieron de la verificación desde un clon limpio (documento 14: F1, F5 y F8 a F13).
- **Los avisos al socio y al visitante** se guardan en una columna de 255 caracteres. Se mide si algún texto puede pasarse.
- **Una revisión de solo lectura:** que los avisos se lean bien en el log, y que los logs, los JSON y las comparaciones usen UTC.

Lo que necesite código no se arregla acá: queda anotado como pendiente, con su dueña (sección 17).

## 2. Relación con el dominio

- **Proceso C, pasos 5 y 6, y R20** (`proceso-c.md`, flujo 2): con [`0029-evento-atrasado.md`](../../decisiones/0029-evento-atrasado.md), R20 se aplica desde la reasignación solo si el equipo sigue sin estar operativo.
- **Proceso B, paso 6** (`proceso-c.md`, flujo 3): el cierre automático y su choque de versión con un cierre manual ([`0020-reserva-version.md`](../../decisiones/0020-reserva-version.md), punto 6).
- **Proceso B, pasos 1 a 7:** el orden de los seis pasos de la reevaluación después del MR !79 ([`0017-reevaluacion-horaria.md`](../../decisiones/0017-reevaluacion-horaria.md), punto 2).
- **Dominio §4 (avisos):** avisar es guardar el último aviso en la reserva o en la inscripción y registrarlo en el log.
- **Plan 7.4:** el README y los recorridos son documentación general. **Plan 8.4:** avisos legibles en el log.

## 3. Responsabilidad arquitectónica

- **Míos, y los cambio en este MR:** `docs/procesos/proceso-c.md` (plan 7.4: escribe D, revisa B), `README.md` (plan 6.4: dueña D) y este documento.
- **`docs/errores.md`** también es mío ([documento 13](13-readme-hito-3.md)). Se revisa y solo se toca si algo dejó de coincidir con el código (sección 4).
- **No toco:**
  - código de nadie, ni el mío: lo que necesite código queda como pendiente;
  - archivos de otras integrantes: `proceso-b.md` y el documento 15 de A, los documentos de B y C, ni el encabezado "MR: pendiente" del documento 07 de C. Lo que encuentro ahí va como aviso (sección 17);
  - mis documentos de MR ya fusionados (sección 4).
- **La medición del aviso** toca dos columnas: `inscripcion.aviso_mensaje`, de A (la entidad `Inscripcion` es suya), y `reserva.aviso_mensaje`, mía. Los textos salen de clases de A, de B y mías, y `AvisoService` es mío.

## 4. Decisiones de diseño

| Tema | Alternativas | Elegida y por qué |
|---|---|---|
| ¿Se corrigen los documentos de MR ya fusionados? | a) Reescribirlos; b) no tocarlos y anotar la corrección en el documento nuevo; c) no reescribirlos, pero sumar una línea "Resuelto en…" en su sección 17 | **c), solo si hace falta.** Ni CLAUDE.md ni el plan lo prohíben: el plan 7.1 incluso pide actualizar las secciones 8, 15 y 17 en cada hito. La costumbre del equipo es no reescribir lo que se decidió en su momento (documentos 08 y 15 de D, 11 de B y 15 de A) y, como mucho, sumar una nota que remita al cambio, como hice con el documento 12 en el MR !79. **En este MR no hace falta ninguna nota:** los tres puntos vencidos de los documentos 01, 05 y 10 ya estaban corregidos en `develop` (abajo) |
| ¿Decisión nueva? | Una 0030 | **No.** No cambia ningún contrato, regla ni código. Se corrigen textos para que digan lo que ya decidieron la 0017, la 0020, la 0029 y el MR !79 |
| Qué se mide del aviso | a) La línea del log; b) el `mensaje` | **b).** La base guarda solo `Aviso.mensaje` (y la fecha), en `aviso_mensaje`. La línea del log no tiene límite. Medida en 4.1 |
| Contra qué columnas | Solo la de A; las dos | **Las dos.** El texto más largo posible sale de un aviso al socio, no al visitante |
| Encabezado de `proceso-c.md` | Dejar "10/11/2026"; cambiar la fecha | **"Código de `develop` al 15/11/2026 (3226d39)",** con una línea que remite a este documento. Así se sabe contra qué código se verificaron los textos de log |
| Qué se corrige en `proceso-c.md` | Solo los dos puntos que dejó A (2.7 y el flujo 3); todo lo vencido | **Todo lo vencido,** porque varios lugares repiten lo mismo: el diagrama y la tabla de respuestas del flujo 2, las Fuentes, la línea 210 (WARN viejo, MR !79) y la 375 ("cinco pasos"). Además, se verifica contra el código cada línea de log entre comillas, que es lo más frágil del documento (documento 11, sección 17) |
| README: la fila de `mvnw: Permission denied` | Marcarla "Resuelto"; sacarla | **Sacarla.** El README describe cómo está el sistema, y desde el MR !81 de C ya no pasa. Queda registrado en este documento |
| README: las F1, F5 y F8 a F13 del documento 14 | Dejarlas para otro MR; entrarlas ahora | **Ahora,** porque son correcciones del README que salieron de la verificación desde un clon limpio. Antes de cambiarlas, cada una se lista con lo que se va a hacer. La que necesite código o archivos de otra integrante queda afuera y se anota en la sección 17 |
| `docs/errores.md` | Actualizar la fecha de revisión aunque no cambie nada | **No tocarlo si coincide.** No cita textos de log, el MR !79 no cambió ningún código HTTP, y la 0029 ya figura en las filas de `EQUIPO_NO_ENCONTRADO` y `SERVICIO_NO_DISPONIBLE` del evento. Se verifica que existan los tests que cita de ms-observaciones |

**Lo que ya estaba hecho en `develop` antes de este MR,** comprobado al empezar:

| Pedido | Dónde está |
|---|---|
| README: `proceso-b.md` como "Pendiente (A)" (documento 15 de A, sección 17) | Corregido en `d543590` (MR !78) |
| README, líneas 18 y 420 (documento 12 de A, sección 17) | Ya no existen así. El documento 12 de A se escribió sobre el README de `508f300`. Hoy la línea 18 describe las noches con el MR !66 y la 0028, y la fila del WARN con `UnsupportedOperationException` ya no está |
| Documento 10, sección 17: "dos decisiones 0027" | La línea 522 dice que la 0027 es de B y que la de A se renumeró a `0028-noches-r19-r20.md` |
| Documento 01, líneas 164 y 423: el log de `avisarVisitante` no dice a quién se avisa | Las dos dicen "Resuelto en el MR !61 de A", con el visitante, la inscripción y la noche (`docs/contratos/interfaces-observaciones.md`, línea 155). Coincide con [AvisoServiceImpl.java:38-39](../../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/aviso/AvisoServiceImpl.java#L38-L39) |
| Documento 05, sección 17: el stack trace de `UnsupportedOperationException` en cada pasada | Marcado como resuelto en el MR !66 de A. En `ms-observaciones/src/main` no queda ninguna `UnsupportedOperationException` (grep, 15/11/2026) |
| Diferencia 1 con la 0017 (documento 15 de A): los pasos 2 y 3 en un solo `paso(...)` | Resuelta en el MR !79: `ejecutar` tiene seis pasos ([ReevaluacionService.java:68-73](../../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/reevaluacion/ReevaluacionService.java#L68-L73)) |
| WARN de `reasignarReservasDe` cuando falla la consulta del equipo de la 0029 (documento 15 de A: "lo deciden B y D") | Resuelto en el MR !79, que revisó B: el texto nuevo ([ReevaluacionService.java:218-219](../../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/reevaluacion/ReevaluacionService.java#L218-L219)) vale para las tres causas, y la excepción de B no cambió |

**MR fusionados desde el !72**, para el README: !73 (C, APIs caídas: pedidos manuales y logs), !74 (C, `proceso-a.md`), !75 (A, matriz de autorización), !76 (A, `proceso-b.md`), !77 (A, limpieza de la colección de socios públicos), !78 (D, verificación del Hito 3), !79 (D, pasos de la reevaluación), !80 (C, DER de noches y fuente del C2) y !81 (C, permiso de ejecución del `mvnw` del Gateway).

### 4.1 Medición del aviso contra `aviso_mensaje`

**La columna.** `Reserva` e `Inscripcion` embeben `Aviso` con `@AttributeOverride(name = "mensaje", column = @Column(name = "aviso_mensaje"))`, sin `length` ni `columnDefinition` ([Reserva.java:107](../../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/reserva/Reserva.java#L107), [Inscripcion.java:54](../../../ms-observaciones/src/main/java/ar/edu/utn/frc/club/observaciones/noche/Inscripcion.java#L54)). Hibernate crea un `varchar(255)`, el largo por defecto de `@Column`. En PostgreSQL ese largo cuenta caracteres, no bytes, así que una tilde cuenta 1.

**Los textos.** Son todas las llamadas a `avisarSocio` y `avisarVisitante` en `src/main` (7 lugares). Los fijos se midieron tal cual. En los variables se tomó el valor más largo posible. Medido con `String.length` sobre los literales copiados del código (todos sus caracteres son de un solo código UTF-16):

| # | Columna | Clase (dueña) | Texto | Caracteres |
|---|---|---|---|---|
| 1 | reserva | `ReservaService` (D) | "Tu reserva quedó confirmada" | 27 |
| 2 | reserva | `ReservaService` (D) | "Tu reserva quedó condicional hasta que se pueda verificar el cielo y el clima" | 77 |
| 3 | reserva | `ReevaluadorReserva` (D) | `AVISO_CONFIRMADA`, igual que el 1 | 27 |
| 4 | reserva | `ReevaluadorReserva` (D) | `AVISO_CLIMA` | 107 |
| 5 | reserva | `ReevaluadorReserva` (D) | `AVISO_NO_VIABLE` | 90 |
| 6 | reserva | `ReevaluadorReserva` (D) | `AVISO_EQUIPO_NO_DISPONIBLE` | 104 |
| 7 | reserva | `ReevaluadorReserva` (D) | "Tu reserva ya no tiene advertencias" | 35 |
| 8 | reserva | `ReevaluadorReserva` (D) | "Cambiaron las advertencias de tu reserva: " (42) + el `EnumSet` con las cinco advertencias de A.2, `[RIESGO_ROCIO, CLIMA_DESFAVORABLE, CIELO_SIN_VERIFICAR, CLIMA_SIN_VERIFICAR, ESTADO_NO_CONFIRMADO]` (98). Es el peor caso aunque las cinco no puedan coincidir | **140** |
| 9 | reserva | `ReasignacionServiceImpl` (B) | `AVISO_CANCELADA` | 76 |
| 10 | reserva | `ReasignacionServiceImpl` (B) | "Tu reserva se reasignó al equipo " (33) + el nombre del equipo que devuelve ms-equipamiento | 33 + nombre |
| 11 | inscripción | `InscripcionService` (A) | "Tu inscripción quedó confirmada" | 31 |
| 12 | inscripción | `InscripcionService` (A) | "No hay lugar: quedaste en la lista de espera con el número " (59) + `orden`, un `int`: como mucho 10 dígitos | **69** |
| 13 | inscripción | `InscripcionService` (A) | "Se liberó un lugar: tu inscripción quedó confirmada" | 51 |
| 14 | inscripción | `NochePublicaServiceImpl` (A) | `AVISO_VUELVE_A_LA_LISTA` | **89** |
| 15 | inscripción | `NochePublicaServiceImpl` (A) | `AVISO_SIN_EQUIPOS` | 57 |
| 16 | inscripción | `NochePublicaServiceImpl` (A) | `AVISO_CLIMA_DESFAVORABLE` | 56 |
| 17 | inscripción | `NochePublicaServiceImpl` (A) | `AVISO_CLIMA_NO_CONFIRMADO` | 49 |
| 18 | inscripción | `NocheService` (A) | "La noche pasó a charla en el salón" | 34 |

**El nombre del equipo (fila 10).**

| Origen del nombre | Largo máximo | Aviso |
|---|---|---|
| El más largo de los datos de prueba de ms-equipamiento: "Cámara de astrofotografía (montada en su telescopio)" | 52 | 85 |
| `POST` o `PUT /api/equipos`: `EquipoPedido.nombre` tiene `@Size(max = 120)`, y los dos endpoints usan `@Valid` | 120 | **153** |
| La columna `equipo.nombre` de ms-equipamiento: `@Column(nullable = false)`, sin `length`, o sea `varchar(255)` | 255 | **288** |

**Resultado:**
- **`inscripcion.aviso_mensaje` (A): no hay riesgo.** El más largo es la fila 14, con 89 caracteres. A no tiene que hacer nada.
- **`reserva.aviso_mensaje` (mía): no se puede pasar por la API.** El más largo posible es la reasignación con un nombre de 120 caracteres: 153.
- **Lo único que pasaría de 255** es un equipo con un nombre de más de 222 caracteres (33 + 223 = 256). Solo se puede cargar escribiendo directo en la base de ms-equipamiento, porque la API no lo deja. En ese caso, PostgreSQL rechazaría el `flush` de `aplicar` en la reasignación. Esa reserva fallaría en cada intento, y el evento respondería 500 sin fin: es la falla del punto 9 de la 0018.
- **No queda como pendiente de código.** Queda como riesgo conocido en la sección 17. Si algún día se quisiera cerrar, habría dos caminos: recortar el nombre al armar el aviso (código de B) o darle más largo a la columna (mío).
