# 16 · Por qué la colección de socios públicos no tiene limpieza

Autora: Trinidad Sivoff (A) · MR: !77 (Draft) · Revisora: Valentina Bolaño (D), por la revisión en anillo (plan 6.5) · Estado: documentado (un cambio en los Docs de la colección, sin corrida nueva) · Rama: `test/a-socios-limpieza` · Decisiones: no hay una decisión nueva; usa `0023-socios-endpoints-publicos.md`, punto 6 · Continúa: documento 08 (endpoints públicos de ms-socios, MR !42)

## 1. Objetivo funcional

En la pregunta 12 del cuestionario dijimos que todas las colecciones tienen `02-manual` y `03-limpieza`. La colección `docs/pruebas/socios-publicos/`, que es mía, no tiene ninguna de las dos. El pendiente era agregar la limpieza o explicar en la colección cómo se repite. Se eligió explicarlo, porque la colección no deja nada que limpiar: una sección nueva, "Limpieza", en sus Docs.

## 2. Relación con el dominio

- **Anexo A.5:** no hay `DELETE` de socios (la baja es `PUT` con `estado: INACTIVO`), y para las habilitaciones solo existe `POST /api/habilitaciones`. Lo que la colección crea no se puede borrar por la API.
- **`0023-socios-endpoints-publicos.md`, punto 6:** levantar una suspensión no la borra, sino que le pone `levantadaEn`.
- Ninguna regla de negocio cambia.

## 3. Responsabilidad arquitectónica

La colección es mía (documento 08). El cambio son solo sus Docs: no toca código, ningún pedido ni ningún archivo de otra integrante.

## 4. Decisiones de diseño

| Tema | Alternativas | Elegida y por qué |
|---|---|---|
| Qué hacer con el pendiente | a) Agregar una carpeta `03-limpieza`; b) explicar en los Docs por qué no hace falta | **b).** La única que podría bloquear algo, la suspensión, ya se levanta en `01-comision/07`. Lo demás que queda (el socio nuevo y su habilitación) no se puede borrar por la API (A.5), así que una `03-limpieza` no tendría nada que hacer |
| Dónde va el texto | a) En la sección "Orden"; b) una sección nueva al final | **b),** "Limpieza", después de "Pasos a mano", porque se refiere a esa sección. "Orden" ya dice que no hace falta `down -v` entre corridas, y queda como estaba |
| Qué carpetas nombra | Solo `03-limpieza` | **`02-manual` y `03-limpieza`.** La colección tampoco tiene `02-manual`, y la pregunta 12 habla de las dos. Su papel lo cumple "Pasos a mano" |
| Después de `down -v` | Solo volver a pedir los tokens | **Cerrar y abrir Bruno antes de pedir los tokens,** para vaciar las variables de ejecución: si no, queda el `socioNuevo` de la corrida anterior, que después del `down -v` ya no existe |

## 5. Estructura de archivos

| Archivo | Nuevo o modificado | Responsabilidad |
|---|---|---|
| `docs/pruebas/socios-publicos/opencollection.yml` | Modificado | Sección "Limpieza" en los Docs (+19 líneas) |
| `docs/integrantes/a/16-socios-limpieza.md` | Nuevo | Este documento |

| # | Commit | Mensaje |
|---|---|---|
| 1 | `2be51b0` | `test(socios): explica por qué la colección de socios públicos no tiene limpieza` |
| 2 | — | El de este documento |

## 6. Explicación del código

No aplica: no hay código. Lo que se comprobó leyendo los 27 archivos de la colección:

- **Todos los cambios van sobre `{{socioNuevo}}`:**
  - `01-comision/02` crea ese socio con un UUID nuevo en cada corrida (`before-request`). `03` repite el alta (409) y `05` y `07` suspenden y levantan;
  - `02-instructor/02-otorgar-basica` y `03-otorgar-otra-vez` mandan `"socioId": "{{socioNuevo}}"` en el cuerpo, y el test de la 02 comprueba que la respuesta es del socio nuevo.
- **Ningún pedido cambia un socio fijo del `data.sql`:** `socioPlenoSub` y `socioInicialSub`, del entorno `demo`, solo aparecen en los `GET` de `03-socio`.
- **Ningún script hace pedidos propios** (no hay `sendRequest` ni `fetch`), y los "Pasos a mano" A a E solo consultan: la elegibilidad y `/v3/api-docs`.
- **Ninguna otra colección de `docs/pruebas/` lista `GET /api/socios`,** así que los socios que se acumulan corrida tras corrida no cambian sus resultados.

## 7. Flujo de ejecución

No cambia. La colección se corre como antes: las carpetas en orden con el Runner, sin cerrar Bruno, contra el perfil `demo`.

## 8. Interacciones

No cambian: los mismos pedidos por el Gateway a ms-socios, con los tokens de `comision`, `instructor` y `socio.pleno`.

## 9. Persistencia

No hay cambios de esquema. Lo que cada corrida deja en la base de ms-socios: un socio "Socio E2E" (INICIAL, ACTIVO) con un id aleatorio, su habilitación BASICA y una suspensión levantada (con `levantadaEn`; 0023, punto 6). No se puede borrar por la API (A.5). Para volver a la base inicial está `docker compose … down -v`.

## 10. Validaciones y reglas

No aplica: no cambia ninguna regla ni validación.

## 11. Manejo de errores

No aplica: no cambian los pedidos ni sus respuestas.

## 12. Seguridad

No aplica: no cambian roles, tokens ni permisos.

## 13. Pruebas

- **No se volvió a correr la colección:** el cambio es solo texto en los Docs, y no cambia ningún pedido ni ningún test.
- **Lo de la sección 6 se comprobó leyendo** los YAML de la colección, el entorno `demo` y el Anexo A.5.
- **Para verlo:** la pestaña Docs de la colección en Bruno muestra la sección "Limpieza" al final, después de "Pasos a mano".
- **Lo que no se probó:** la secuencia completa de "volver a la base inicial" (`down -v`, cerrar y abrir Bruno y volver a pedir los tokens).

## 14. Configuración

No cambia. El comando que nombra el texto es `docker compose -f docker-compose.yml -f docker-compose.demo.yml down -v`.

## 15. Integración con el resto

No cambia ningún contrato del Anexo A ni ninguna otra colección.

## 16. Relación con el enunciado

Las pruebas de punta a punta se tienen que poder repetir para la defensa. Esta colección se repite sin limpieza y sin `down -v`, y ahora lo explica.

**Para el oral:** "¿Por qué esta colección no tiene limpieza?"

> Porque nunca toca un dato que ya existía. Trabaja sobre un socio que crea ella misma, con un id nuevo en cada corrida, y lo único que podría bloquear algo, la suspensión, lo levanta en el pedido 07 antes de terminar. Lo que queda (el socio nuevo y su habilitación BASICA) no se puede borrar, porque la API no tiene un `DELETE` de socios (Anexo A.5), y no molesta: ninguna otra colección lo usa. El papel de `02-manual` lo cumple la sección "Pasos a mano". Para volver a la base inicial está `down -v`.

## 17. Limitaciones y pendientes

- **Los socios se acumulan:** cada corrida deja un "Socio E2E" más. No cambia ningún resultado, porque ninguna colección lista los socios. Solo los saca un `down -v`.
- **El Runner tiene que empezar por `01-comision`:** si se corre `02-instructor` o `01-comision/05` solos, usan el `socioNuevo` que haya quedado en la sesión, o ninguno. La sección "Orden" ya lo dice.
- **Pregunta 12 del cuestionario:** decía que todas las colecciones tienen las dos carpetas. Si el equipo quiere que la respuesta escrita lo aclare, el cambio va en el cuestionario, que no está en el repositorio.
