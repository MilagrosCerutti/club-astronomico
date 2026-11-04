# 0023 · ms-socios: endpoints públicos, lo que el plan no define

Propone: Trinidad Sivoff (A) · Fecha: 04/11/2026 · Estado: propuesta (se acepta con el MR de los endpoints públicos de ms-socios; B y D revisan) · Modifica: plan v2, Anexo A.5 (fila de inasistencias y suspensiones) y Anexo A.4 (filas del 404 y del 409); completa la decisión 0012, punto 5

## Contexto

El plan v2 (A.5) lista las rutas y los roles de los endpoints públicos de ms-socios, y dice que los cuerpos se documentan en Swagger. El dominio v4 (§4, §5 y §9) define los datos del socio, de la habilitación y de la suspensión, y la matriz de permisos. Para implementarlos quedan sin definir, o definidos de dos maneras:

- los roles de `GET /api/socios/{id}/inasistencias` y `GET /api/socios/{id}/suspensiones`: A.5 dice "COMISION, o SOCIO si es él", y la matriz del dominio (§9, "Consultar socios, habilitaciones, inasistencias y suspensiones") le da también a INSTRUCTOR "Todos";
- cómo se valida el id de un socio;
- quién crea el usuario de Keycloak de un socio nuevo;
- los cuerpos de los pedidos y de las respuestas;
- qué responde el alta de un socio que ya existe (A.4 no tiene un código para ese 409);
- qué hace el `DELETE` de una suspensión, si la tabla `inasistencia` apunta a la suspensión que generó (decisión 0012, punto 4), y qué responde si la suspensión no existe (A.4 no tiene un código para ese 404);
- qué pasa si se otorga una habilitación que el socio ya tiene, o a un socio INACTIVO;
- qué respuestas llevan `Location`.

## Decisión

1. **INSTRUCTOR consulta inasistencias y suspensiones.** El dominio manda en los permisos (§9). La fila de A.5 queda "INSTRUCTOR, COMISION, o SOCIO si es él", igual que la de `GET /api/socios/{id}/habilitaciones`. "SOCIO: solo los propios" se cumple con `GET /api/socios/yo` y con "si es él" en los subrecursos.

2. **El id de un socio es un `String` con formato UUID en minúsculas** (`^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$`), en el `{id}` de la ruta y en los campos `id` y `socioId` de los cuerpos. Si no cumple, 400 `VALIDACION`.
   - Es `String` y no `UUID` para que `#id == authentication.name` compare dos textos: el nombre de la autenticación es el `sub` del JWT (decisión 0011, punto 3).
   - Solo minúsculas, porque así escribe Keycloak el `sub`; con mayúsculas nunca coincidiría con un token. No se exige la versión del UUID: los `sub` de prueba (plan 2.8) no son versión 4.
   - El 400 sale antes que el 403, como en el contrato de socios (orden de los controles).
   - Los endpoints internos (A.3) no cambian: su `{sub}` no se valida.

3. **El usuario de Keycloak lo crea el administrador del realm aparte**, en la consola de Keycloak, con el rol SOCIO. ms-socios no habla con Keycloak (no tiene `oauth2-client`, plan 2.1). Dar de alta un socio son dos pasos:
   - el administrador crea el usuario en Keycloak y copia su `sub`;
   - COMISION hace `POST /api/socios` con ese `sub` como `id`.

   Si falta el primer paso, el socio existe pero nadie entra con él. Si falta el segundo, la persona entra pero `GET /api/socios/yo` responde 404 y no puede reservar (la elegibilidad responde 404, que ms-observaciones traduce a 422 `R1_SOCIO_NO_HABILITADO`, A.4).

4. **Cuerpos.**

   | Endpoint | Pedido | Respuesta |
   |---|---|---|
   | `GET /api/socios`, `GET /api/socios/{id}`, `GET /api/socios/yo` | — | `SocioDTO { id, nombre, categoria, estado, cuotaAlDia }` (lista o uno) |
   | `POST /api/socios` | `{ id, nombre, categoria, cuotaAlDia }`, todos obligatorios | 201 `SocioDTO`, con `Location: /api/socios/{id}` |
   | `PUT /api/socios/{id}` | `{ nombre, estado }`, los dos obligatorios | 200 `SocioDTO` |
   | `PATCH /api/socios/{id}/cuota` | `{ cuotaAlDia }` | 200 `SocioDTO` |
   | `PATCH /api/socios/{id}/categoria` | `{ categoria }` | 200 `SocioDTO` |
   | `GET /api/socios/{id}/inasistencias` | — | Lista de `{ id, reservaId, fecha, motivo, inasistenciasEnVentana, suspensionId }`; `suspensionId` es `null` si todavía cuenta para R4 |
   | `GET /api/socios/{id}/suspensiones` | — | Lista de `SuspensionDTO { id, desde, hasta, levantadaEn, vigente }` |
   | `POST /api/socios/{id}/suspensiones` | `{ desde, hasta }`, los dos obligatorios, `desde` anterior a `hasta` | 201 `SuspensionDTO` |
   | `DELETE /api/socios/{id}/suspensiones/{sid}` | — | 204 sin cuerpo (punto 6) |
   | `GET /api/socios/{id}/habilitaciones` | — | Lista de `HabilitacionDTO { id, socioId, tipo, fecha }` |
   | `POST /api/habilitaciones` | `{ socioId, tipo }` | 201 `HabilitacionDTO`, o 200 (punto 7) |

   - El socio nace `ACTIVO` y sin habilitaciones: las otorga INSTRUCTOR (dominio §2). Hasta que tenga BASICA no puede reservar ningún equipo (R3: "cada equipo exige una habilitación").
   - El `PUT` cambia solo `nombre` y `estado`; la cuota y la categoría cambian solo por sus `PATCH`, para que cada dato se modifique en un solo lugar (como `estado` y `horasUso` en el `PUT` de equipos, decisión 0003, punto 5). La baja es `estado: INACTIVO` (A.5), y `estado: ACTIVO` lo reactiva.
   - La `fecha` de una habilitación es el momento en que se otorga, con el `Clock`. `vigente` se calcula con el `Clock` al responder (punto 6).
   - Las listas se ordenan por `id`, sin filtros ni paginación.

5. **Alta de un socio que ya existe: 409 `SOCIO_DUPLICADO`** (código nuevo; se suma a los 409 de A.4). `Socio` implementa `Persistable`, así el alta es siempre un `INSERT` y nunca pisa a un socio que ya existe. La clave primaria frena también dos altas simultáneas del mismo id.

6. **El `DELETE` de una suspensión la levanta, no la borra.** La suspensión guarda `levantadaEn` (opcional).
   - Si está vigente o todavía no empezó, `levantadaEn` pasa a ser ahora (con el `Clock`).
   - Si ya venció o ya estaba levantada, no cambia nada.
   - En todos los casos responde 204.

   La decisión 0012, punto 5, queda completada así: una suspensión está vigente si `desde ≤ ahora < hasta` y, además, `levantadaEn` está vacía o es posterior a `ahora`. Una suspensión levantada deja de estar vigente desde ese instante, también en la elegibilidad. Las inasistencias que la generaron siguen consumidas (0012, punto 4): el club perdona la sanción, no las faltas. Si la suspensión no existe o es de otro socio: 404 `SUSPENSION_NO_ENCONTRADA` (código nuevo; se suma a los 404 de A.4), después del 404 `SOCIO_NO_ENCONTRADO`.

7. **Habilitación que el socio ya tiene: 200 con la existente.** Si alguna de sus habilitaciones incluye la pedida (A.2: AVANZADA incluye a BASICA), responde 200 con esa y no crea otra. Si no, 201 con la nueva. Pedir BASICA para un socio con AVANZADA responde 200 con la AVANZADA; pedir AVANZADA para uno con BASICA crea la AVANZADA y la BASICA queda. A un socio INACTIVO también se le otorgan: el dominio no lo restringe, y R1 se controla al reservar.

8. **`Location` solo en `POST /api/socios`**, el único con un `GET` del recurso creado. Las suspensiones y las habilitaciones solo se consultan en lista. El 201 de `POST /internal/socios/{sub}/inasistencias` sigue sin `Location` (A.3 no cambia): no hay un `GET` de una inasistencia, y `SociosClient.registrarInasistencia` devuelve `void`.

9. **Orden de los controles**, como en el contrato de socios: 401 → 400 → 403 → 404 → 409. El 403 de un SOCIO que pide un `{id}` ajeno sale antes que el 404, exista o no.

10. **Cambios en el plan v2.** Se editan solo estas filas de `docs/plan-v2.md`, como en las decisiones 0003 y 0020:
    - A.5, fila de inasistencias y suspensiones: "INSTRUCTOR, COMISION, o SOCIO si es él";
    - A.4, fila del 404: se suma `SUSPENSION_NO_ENCONTRADA`;
    - A.4, fila del 409: se suma `SOCIO_DUPLICADO`.

## Alternativas

- Dejar a INSTRUCTOR afuera, como dice A.5: contradice la matriz del dominio, que manda en los permisos.
- Recibir el id como `UUID`: `#id == authentication.name` compararía un `UUID` con un `String` y nunca sería verdadero.
- No validar el id: un `{id}` mal formado respondería 404 en lugar de 400.
- Que ms-socios cree el usuario en Keycloak: necesita la API de administración, credenciales de administrador y un cliente HTTP nuevo, para algo que el dominio no pide.
- Un `PUT` con todos los campos: la cuota y la categoría se podrían cambiar por dos caminos.
- Preguntar `existsById` antes de `save`: dos altas simultáneas pasan las dos la pregunta, y la segunda pisa a la primera, porque con un id asignado `save` hace `merge`.
- Borrar la fila de la suspensión: la clave foránea de `inasistencia` no lo permite si la generó R4. Desvincular sus inasistencias las haría contar de nuevo, y el `data.sql` volvería a crear la suspensión 1 al reiniciar.
- Acortar `hasta` hasta ahora: si `desde` es justo ahora, `FranjaHoraria` rechaza `desde == hasta` y el `DELETE` respondería 400.
- 409 para una habilitación repetida: necesita otro código nuevo, y el pedido repetido no es un error.
- Crear la habilitación repetida: deja dos filas iguales que no cambian nada.
- `Location` en todos los `POST`: apuntaría a rutas que no tienen `GET`.

## Consecuencias

- ms-observaciones no cambia: no llama a los endpoints públicos, y los dos códigos nuevos solo salen de ellos.
- La tabla `suspension` suma la columna `levantada_en`, que acepta null. `ddl-auto: update` la agrega también en un volumen existente.
- Una suspensión levantada sigue levantada después de reiniciar: el `data.sql` usa `ON CONFLICT DO NOTHING` y no pisa la fila.
- `VigenciaSuspensiones` no cambia: usa `estaVigente`, que ahora mira también `levantadaEn`.
- Dar de alta un socio pide dos pasos, uno en Keycloak y otro en ms-socios (punto 3); el README lo tiene que explicar.
