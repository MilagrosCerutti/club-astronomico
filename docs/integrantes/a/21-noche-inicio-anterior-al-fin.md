# 21 · Una noche con la franja invertida: 400 con el campo, al validar el cuerpo

Autora: Trinidad Sivoff (A) · MR: !94 · Revisora: Valentina Bolaño (D), por la revisión en anillo (plan 6.5) y porque es lo mismo que hizo en reservas (MR !90) · Estado: implementado y probado (sección 13) · Rama: `fix/a-noche-inicio-anterior-al-fin`, desde `develop` en `8116009` (con el MR !90 de D y el !93 de A) · Decisiones: **0030** (nueva), que modifica la 0024, punto 5; usa la 0022, punto 4 · Continúa: documento 10 (crear noches) y documento 17 de D (lo mismo en reservas)

## 1. Objetivo funcional

En `POST /api/noches`, una franja con el inicio igual o posterior al fin respondía 400 `VALIDACION` con `errores: []`. La rechazaba `FranjaHoraria` dentro de `NocheService.crear` (0024, punto 5), y ahí no hay un campo que nombrar.

Ahora la rechaza `NochePedido` al validar el cuerpo, igual que hizo D en reservas, y el 400 nombra el campo:

```json
{ "codigo": "VALIDACION", "status": 400, "instance": "/api/noches",
  "errores": [{ "campo": "inicioAnteriorAlFin", "mensaje": "El inicio tiene que ser anterior al fin" }] }
```

`FranjaHorariaInvalidaException` sigue en el servicio como segunda defensa.

## 2. Relación con el dominio

- **Plan 2.1:** la franja es semiabierta, `[inicio, fin)`. Inicio igual al fin es una franja vacía.
- **Anexo A.4:** el 400 `VALIDACION` lleva `errores: [{campo, mensaje}]`.
- **Decisión 0022, punto 4:** `errores: []` solo cuando no hay un campo que nombrar.
- **Decisión 0024, punto 5:** la franja invertida es 400 `VALIDACION`. La modifica la **0030** (sección 4).
- **Decisión 0023, punto 9:** el orden 401 → 400 → 403 → 404.

## 3. Responsabilidad arquitectónica

| Pieza | Dueña |
|---|---|
| `NochePedido`, `NocheController`, `NocheService` y sus tests | A |
| `FranjaHoraria` y `FranjaHorariaInvalidaException`, en `club-commons/tiempo/` | B: no se tocan, solo se usan |
| `ReservaPedido`, el modelo | D: no se toca |
| `docs/errores.md` | D lo mantiene; la fila de noches es de A |

## 4. Decisiones de diseño

| Tema | Alternativas | Elegida y por qué |
|---|---|---|
| ¿Decisión nueva? | a) Ninguna, como D en reservas; b) una 0030 que modifique la 0024, punto 5 | **b).** En reservas ninguna decisión decía `errores: []`. La 0024, punto 5, sí lo dice, y sin una decisión nueva quedaría escribiendo algo que ya no es cierto. La 0024 no se edita: la modifica la 0030, como pide el reglas del equipo |
| Dónde va el control | a) En el servicio, como antes; b) en el DTO | **b),** como `ReservaPedido` y `SuspensionPedido`. Así el 400 sale al validar el cuerpo y nombra un campo |
| Cómo se controla | a) Copiar la regla (`inicio.isBefore(fin)`); b) preguntarle a `FranjaHoraria` | **b).** La regla está en un solo lugar. Se atrapa solo `FranjaHorariaInvalidaException`: cualquier otra excepción sería un error nuestro y tiene que salir |
| Si falta `inicio` o `fin` | Devolver `false`; devolver `true` | **`true`:** el error sale una sola vez, por el `@NotNull`, con el campo que falta |
| La excepción en el servicio | Sacarla; dejarla | **Dejarla,** como segunda defensa: el servicio protege a la entidad aunque lo llame otro código que no pasa por el controller |
| El test que ya existía, `unFinAnteriorAlInicioEs400` | Borrarlo; dejarlo | **Dejarlo,** como test de la segunda defensa. Simula que el servicio lanza la excepción con un pedido válido, y ahora controla también `errores: []` |

## 5. Estructura de archivos

| Archivo | Nuevo o modificado | Responsabilidad |
|---|---|---|
| `ms-observaciones/src/main/.../noche/dto/NochePedido.java` | Modificado | `isInicioAnteriorAlFin()` |
| `ms-observaciones/src/test/.../noche/dto/NochePedidoTest.java` | Nuevo | Las validaciones del DTO (sección 13) |
| `ms-observaciones/src/test/.../noche/NocheControllerTest.java` | Modificado | Tres tests nuevos y la segunda defensa (sección 13) |
| `ms-observaciones/src/test/.../noche/NocheFlujoTest.java` | Modificado | Swagger no muestra `inicioAnteriorAlFin` como campo |
| `docs/decisiones/0030-noche-franja-en-el-cuerpo.md` | Nuevo | La decisión |
| `docs/errores.md` | Modificado | La parte de noches de la fila `VALIDACION` de ms-observaciones, y la línea "Revisado contra develop" |
| `README.md` | Modificado | Una fila en la tabla de decisiones: la 0030 |
| `docs/procesos/proceso-d.md` | Modificado, **de B, con su permiso** | Encabezado con el código de `develop` en `8116009` más esta rama; líneas 83 (la validación del cuerpo), 89 (la franja en el servicio, como segunda defensa) y 546 (la tabla de errores, con los tests nuevos) |
| `docs/procesos/proceso-b.md` | Modificado | El encabezado y "Fuentes": `develop` en `8116009`, con el MR !93. En "Lo demás que encontré", el WARN de las noches queda resuelto en el MR !93 |
| `docs/integrantes/b/13-proceso-d.md` | Modificado, **de B, con su permiso** | Solo una línea "Resuelto en el MR !93 de A" en la pregunta 3 de la sección 17.1 (los dos WARN, documento 20). La pregunta no cambia |
| `docs/integrantes/a/21-noche-inicio-anterior-al-fin.md` | Nuevo | Este documento |

| # | Commit | Mensaje |
|---|---|---|
| 1 | `44eef99` | `fix(obs-noche): la franja invertida de una noche es 400 con el campo inicioAnteriorAlFin` |
| 2 | — | El de la 0030, el README, `errores.md` y este documento |

## 6. Explicación del código

### 6.1 `NochePedido.isInicioAnteriorAlFin()`

```java
@JsonIgnore
@AssertTrue(message = "El inicio tiene que ser anterior al fin")
public boolean isInicioAnteriorAlFin() {
    if (inicio == null || fin == null) {
        return true; // @NotNull informa el campo.
    }
    try {
        new FranjaHoraria(inicio, fin);
        return true;
    } catch (FranjaHorariaInvalidaException invalida) {
        return false;
    }
}
```

- **Por qué funciona como una validación:** Bean Validation valida los getters, y `isX()` que devuelve `boolean` es un getter. Por eso el campo del error se llama `inicioAnteriorAlFin`.
- **`@JsonIgnore`:** sin esto, Jackson lo escribiría al serializar y Swagger lo mostraría como un campo del cuerpo.

### 6.2 Cómo cambia el orden de las respuestas

Solo `POST /api/noches` recibe `NochePedido`: no hay `PUT`, y `POST /api/noches/{id}/charla` no tiene cuerpo. El 400 de `@Valid` sale al resolver los argumentos, antes de `@PreAuthorize`. Y `NocheService.crear` ya armaba la franja en su primera línea, antes de cualquier otro control. Por eso el único caso que cambia de código es el 403:

| Caso, con la franja invertida | Antes | Ahora |
|---|---|---|
| Sin token | 401 `NO_AUTENTICADO` (filtro) | Igual |
| SOCIO, COMISION o VISITANTE | **403 `PROHIBIDO`** | **400 `VALIDACION`**, campo `inicioAnteriorAlFin` |
| INSTRUCTOR, con menos de 48 h, sin equipos o con un equipo repetido (422 `R18_NOCHE_INVALIDA`) | 400, `errores: []` | 400, campo `inicioAnteriorAlFin` |
| INSTRUCTOR, con un equipo inexistente (404), no operativo (422), ocupado (409 `SOLAPAMIENTO`) o con ms-equipamiento caído (503) | 400, `errores: []`: no se llamaba a ms-equipamiento | 400, campo `inicioAnteriorAlFin` |
| Franja invertida **y** otro campo inválido (por ejemplo, sin `equipos`) | 400, solo con el otro campo | 400, con los dos campos |

## 7. Flujo de ejecución

Pedido → filtro de seguridad (401) → validación del cuerpo (400, ahora también la franja) → `@PreAuthorize` (403) → `NocheService.crear`, que vuelve a armar la `FranjaHoraria` (segunda defensa) y sigue con R18 y R17.

## 8. Interacciones

No cambia ninguna llamada entre servicios. Con la franja invertida, ahora tampoco se llega al servicio.

## 9. Persistencia

No aplica: no cambia ninguna entidad ni ninguna consulta.

## 10. Validaciones y reglas

La regla es la misma, `inicio < fin` (plan 2.1). Cambia dónde se controla primero. Los valores límite están en `NochePedidoTest`: inicio igual al fin es inválido, y un nanosegundo de diferencia ya es válido para el pedido (la anticipación de 48 h la controla R18 en el servicio).

## 11. Manejo de errores

- **El 400 nombra el campo:** `errores: [{campo: "inicioAnteriorAlFin", mensaje: "El inicio tiene que ser anterior al fin"}]`.
- **El de la segunda defensa sigue igual:** si `FranjaHorariaInvalidaException` llega al manejador, 400 con `errores: []` (0022, punto 4).
- **El 403 de quien no es INSTRUCTOR** sale solo si el cuerpo es válido.

## 12. Seguridad

No cambian los roles. Un cuerpo inválido se rechaza antes que el rol, como ya pasaba con un campo faltante (`elCuerpoInvalidoSeControlaAntesQueElRol`). La respuesta no dice nada de la noche ni de los equipos: solo que el cuerpo es inválido.

## 13. Pruebas

| Test | Qué controla |
|---|---|
| `NochePedidoTest` **[nuevo, 7]** | Franja válida; inicio después del fin e inicio igual al fin, con el campo `inicioAnteriorAlFin`; un nanosegundo de diferencia es válido; sin inicio o sin fin, solo el `@NotNull`; la franja invertida sin equipos da los dos campos |
| `NocheControllerTest.unaFranjaInvertidaEs400ConElCampoSinLlamarAlServicio` **[nuevo, 2 casos]** | INSTRUCTOR, con el fin igual al inicio y antes del inicio: 400, `VALIDACION`, `instance`, un solo error con su campo y su mensaje, y no se llama al servicio |
| `NocheControllerTest.conOtroRolUnaFranjaInvertidaEs400AntesQueEl403` **[nuevo, 3 casos]** | SOCIO, COMISION y VISITANTE: 400 con el campo, y no 403. Es el único cambio de código HTTP |
| `NocheControllerTest.unaFranjaInvertidaSinEquiposInformaLosDosCampos` **[nuevo]** | Dos errores: `inicioAnteriorAlFin` y `equipos` |
| `NocheControllerTest.unFinAnteriorAlInicioEs400` **[ajustado]** | La segunda defensa: el servicio simulado lanza `FranjaHorariaInvalidaException`, y sale 400 con `errores` vacío. Cambió el comentario y suma el control de `errores` |
| `NocheFlujoTest.swaggerMuestraLasRutasConSusRoles` **[ajustado]** | `inicioAnteriorAlFin` no aparece en el esquema de `NochePedido` |
| `NocheServiceCrearTest.conFinIgualOAnteriorAlInicioEs400SinLlamarANadie` | Sin cambios: la segunda defensa en el servicio |

**Corridas, del 17/11/2026:**

| Qué | Comando, en `ms-observaciones` | Resultado |
|---|---|---|
| Los tests de noches | `./mvnw test -Dtest='NochePedidoTest,NocheControllerTest,NocheFlujoTest,NocheServiceCrearTest'` | 89 tests en verde (7 + 55 + 6 + 21) |
| Suite completa | `./mvnw test`, con Docker andando | **1443 tests en verde**, 0 fallas, 0 errores |

**Lo que no se probó:** no se corrieron las colecciones de Bruno, porque ninguna crea una noche con la franja invertida.

## 14. Configuración

No cambia ninguna dependencia, parámetro ni perfil.

## 15. Integración con el resto

- **No cambia ningún contrato:** ni el Anexo A, ni `docs/contratos/`, ni commons. `VALIDACION` y el formato de `errores` son los de A.4.
- **Swagger:** no documenta ningún 400 de `POST /api/noches` (solo el 201), así que no queda nada desactualizado. `inicioAnteriorAlFin` no aparece como campo, por el `@JsonIgnore`, y lo fija `NocheFlujoTest`.
- **Documentos que describen el caso y no se tocan:**
  - de A, de MR fusionados: `a/10-noches-crear.md`, líneas 51 y 253 (MR !58);
  - de B, de un MR fusionado: `b/13-proceso-d.md:98` (MR !85). `docs/procesos/proceso-d.md`, también de B, **sí se corrigió** en este MR, con su permiso (sección 5);
  - de D, de un MR fusionado: `d/17-validaciones-swagger.md`, líneas 288, 387 y 435 (MR !90). La 435 es la observación para A que esta tarea resuelve;
  - de B: `b/03-commons-errores.md`, que describe `FranjaHorariaInvalidaException` en commons y sigue siendo cierto.
- **Las colecciones:** ningún pedido crea una noche con la franja invertida, así que ninguna espera `errores: []` en este caso.

## 16. Relación con el enunciado

- **Robustez:** el mismo cuerpo inválido recibe la misma respuesta, sea quien sea el que lo manda, y nombra el campo que hay que corregir.

**Para el oral:** "¿Por qué ahora un SOCIO recibe 400 y no 403?"

> Porque Spring valida el cuerpo cuando arma los argumentos del método, y `@PreAuthorize` actúa recién al llamarlo. Antes, la franja la controlaba el servicio, que está después del rol, así que el SOCIO no llegaba nunca a ese control y recibía 403. Ahora el control está en el DTO, junto con los `@NotNull`, y sale antes. Es el orden que ya seguían los demás errores del cuerpo: 401, 400, 403, 404.

**Para el oral:** "¿Por qué dejaste `FranjaHorariaInvalidaException` en el servicio si el DTO ya lo controla?"

> Porque el DTO protege la entrada HTTP, y el servicio protege a la entidad. Si otro código llamara a `NocheService.crear` sin pasar por el controller, la franja se seguiría controlando. Además, `FranjaHoraria` no se puede construir inválida: el DTO le pregunta a ella, no repite la regla.

## 17. Limitaciones y pendientes

- **Ninguno de esta tarea.** Lo de `proceso-d.md` se corrigió en este MR, con permiso de B (sección 5).
