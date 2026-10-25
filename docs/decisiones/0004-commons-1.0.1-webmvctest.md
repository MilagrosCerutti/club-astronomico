# 0004 · club-commons 1.0.1: el manejador de errores también en los `@WebMvcTest`

Propone: B · Fecha: 25/10/2026 · Estado: propuesta (se acepta con el MR de club-commons 1.0.1)

## Contexto

club-commons 1.0.0 registra `ErroresAutoConfiguration` en `META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports` (decisión 0002; documento 03, sección 4.2). Con eso el manejador global llega solo a cada servicio cuando la aplicación arranca.

`@WebMvcTest` no carga todas las autoconfiguraciones: carga solo la lista de su *slice*, que Spring Boot arma leyendo `META-INF/spring/org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureWebMvc.imports` en cada JAR del classpath. La de commons no estaba en esa lista. En los tests de controller de un servicio, los 400, 403 y 404 salían con el formato por defecto de Spring y no con el ProblemDetail del Anexo A.4, salvo que cada test agregara `@ImportAutoConfiguration(ErroresAutoConfiguration.class)`. Lo detectó ms-equipamiento (documento 04, sección 17).

## Decisión

- **club-commons 1.0.1** agrega el archivo `META-INF/spring/org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureWebMvc.imports` con una línea: `ar.edu.utn.frc.club.commons.error.ErroresAutoConfiguration`. Viaja dentro del JAR, así que cualquier `@WebMvcTest` de un servicio que tenga commons en el classpath recibe el manejador.
- **Versión 1.0.1 y no 1.1.0.** El plan 6.4 pide subir la versión con cada cambio y da como ejemplo 1.0.0 → 1.1.0. Este cambio no agrega ni modifica ninguna clase ni firma pública: es solo un archivo de registro que afecta a los tests. Por versionado semántico eso es un *patch* (1.0.1). Un cambio que agregue algo público (por ejemplo, `seguridad/` de A) sube a 1.1.0.
- **Comprobado desde commons** con `ManejadorEnWebMvcTest`: un `@WebMvcTest` escrito como el de un servicio, en un paquete propio y sin `@ImportAutoConfiguration`. Sin el archivo nuevo, sus cuatro tests fallan.

## Qué tienen que hacer las demás integrantes

1. **Usar `club-commons` 1.0.1 en su `pom.xml`:**

   ```xml
   <dependency>
       <groupId>ar.edu.utn.frc.club</groupId>
       <artifactId>club-commons</artifactId>
       <version>1.0.1</version>
   </dependency>
   ```

   No quedarse en 1.0.0: `build-all.sh` instala solo la versión actual de commons, así que en una máquina limpia (o en la de la revisora) un `pom.xml` que pida 1.0.0 no compila.
2. **Correr `./scripts/build-all.sh`** después de traer `develop`, para tener 1.0.1 en el `.m2` (plan 6.4: "las cuatro corren `build-all.sh`").
3. **No importar `ErroresAutoConfiguration` a mano** en sus `@WebMvcTest`: ni `@ImportAutoConfiguration(ErroresAutoConfiguration.class)` ni `@Import(ManejadorGlobalErrores.class)`. Llega sola. Importarla además no rompe nada (no se duplica: tiene `@ConditionalOnMissingBean`), pero esconde si la configuración del servicio funciona.

## Alternativas

- **Seguir importándola a mano en cada test:** cada integrante tiene que acordarse, y un test que se olvida prueba un formato de error distinto del real.
- **Una anotación propia de commons para los tests** (por ejemplo, `@ClubWebMvcTest`): obliga a cambiar los tests de las cuatro y agrega una clase pública que mantener.
- **Subir a 1.1.0:** sigue el ejemplo del plan al pie de la letra, pero anuncia un cambio de funcionalidad que no hay.

## Consecuencias

- ms-equipamiento ya usa 1.0.1 y no tiene imports manuales; sus 119 tests pasan.
- api-gateway, ms-socios y ms-observaciones todavía no tienen `pom.xml`: cuando lo creen, declaran 1.0.1 desde el principio.
- A, cuando agregue `seguridad/`, sube commons a 1.1.0 (agrega clases públicas) y avisa para que las cuatro actualicen su `pom.xml`.
