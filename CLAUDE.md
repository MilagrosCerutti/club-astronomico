# TPI Backend 2026 – Club Astronómico

Backend de un club astronómico hecho por un equipo de cuatro integrantes (A, B, C y D) para Backend de Aplicaciones (UTN FRC). Tres microservicios Spring Boot (ms-socios, ms-equipamiento, ms-observaciones) detrás de un API Gateway, con Keycloak, PostgreSQL y el JAR común club-commons, todo levantado con Docker Compose.

Este archivo lo leen los asistentes de IA de las cuatro integrantes. Su objetivo es que todas trabajen igual: mismas reglas, mismos nombres, mismos contratos.

## Fuentes de verdad (leer antes de escribir código)

1. `docs/dominio-v4.md` (o `docs/dominio-v4.pdf`): **manda en reglas, estados, procesos y permisos.** Reglas R1–R20, procesos A–D, fallas (sección 8), matriz de permisos (sección 9), estados de la reserva (sección 11).
2. `docs/plan-v2.md`: **manda en decisiones técnicas, nombres y contratos.** Decisiones (sección 2), reparto y dueñas de cada paquete (2.6 y 3), datos de prueba (2.8), perfil `demo` (8.5), **Anexo A con los contratos exactos** (rutas, enums, JSON internos, códigos de error, endpoints públicos, interfaces Java, tipos compartidos, parámetros) y **Anexo C con las reglas de implementación**.
3. `docs/decisiones/`: una decisión posterior, acordada por el equipo, modifica a los dos anteriores en lo que dice. `docs/contratos/` son copias del Anexo A y tienen que coincidir con él.

Este archivo no agrega reglas propias. Si encontrás una contradicción que ninguno de estos documentos resuelve, **preguntá a la integrante antes de decidir**.

## Reglas para el asistente

1. **No inventar.** Si algo no está definido en las fuentes, no se resuelve en el código: se le pregunta a la integrante y se propone un archivo en `docs/decisiones/`.
2. **Contratos intocables.** Los nombres de rutas, campos JSON, enums, códigos de error, firmas de interfaces y claves de parámetros del Anexo A se usan exactamente como están. Si hace falta cambiar uno, avisar antes de escribir código: lo usan otras integrantes, y el cambio va en un MR con la consumidora como revisora.
3. **Respetar dueñas.** Trabajar solo en los paquetes y archivos de la integrante con la que se conversa (plan, sección 2.6). Lo ajeno se consume por su interfaz o se reemplaza por un fake en los tests; nunca se modifica.
4. **Solo las dependencias del grafo.** Un componente inyecta únicamente los beans ajenos que figuran como flecha en el grafo de la sección 1 del plan. Las lecturas de reservas y de noches se hacen siempre por `ReservaConsultas` y `NocheConsultas`, y B guarda reservas por `ReservaComandos`; así no hay ciclos entre beans, que impiden que Spring Boot arranque.
5. **Estado de la reserva solo por State.** Nadie asigna `Reserva.estado` a mano: se usan los métodos de la entidad (Anexo A.6). El enum es `EstadoReserva`; la interfaz del patrón State es `EstadoReservaState`.
6. **Tiempo por `Clock`.** Nunca `Instant.now()` ni `LocalDateTime.now()` sin el bean `Clock`. Todo instante es `Instant` en UTC.
7. **Fakes con perfil.** Las implementaciones falsas llevan `@Profile("fake")` y las reales `@Profile("!fake")`. Nunca dos beans activos para la misma interfaz.
8. **Tests junto con el código**, incluidos los valores límite del dominio v4 (dominio v4, sección 5, y comparaciones del Anexo A.7). Los tests no dependen del clima real ni de la hora: usan fixtures y un `Clock` fijo.
9. **Explicar.** Cada decisión de diseño se explica en la respuesta: la integrante la tiene que poder defender en el oral sin ayuda. Si generás algo que ella no va a poder explicar, simplificalo.
10. **Commits.** Proponer mensajes con el formato tipo(alcance): qué hace, en español y en presente (plan, sección 6.5). Commits chicos que compilen. Los commits y los Merge Requests son de la integrante: no agregar líneas Co-Authored-By, “Generated with Claude Code”, URLs de sesión ni ninguna otra mención de herramientas en mensajes de commit ni en descripciones de MR. No hagas commits ni push. Cuando un paso esté terminado y los tests pasen, frená y decime qué archivos agregar y el mensaje de commit con el formato del plan (sección 6.5). El commit y el push los hago manualmente.
11. **Documentación.** Al terminar una tarea, completar o actualizar `docs/integrantes/<x>/NN-<tarea>.md` con la plantilla de 17 secciones (plan, sección 7.2).

## Stack fijo

Java 21 · Spring Boot 3.5.x · Spring Cloud 2025.0.x (`spring-cloud-starter-gateway-server-webflux`) · PostgreSQL 17 · Keycloak 26.x · Resilience4j (`resilience4j-spring-boot3`) · Caffeine · springdoc 2.8.x · JUnit 5, Mockito, AssertJ, `spring-security-test`, Testcontainers. Cinco proyectos Maven independientes, sin pom padre; `groupId` `ar.edu.utn.frc.club`; paquete base `ar.edu.utn.frc.club.<servicio>`, un paquete por funcionalidad. Código del dominio en español, sufijos técnicos de Spring en inglés. DTOs como `record`, mapeo a mano, inyección por constructor.

## Comandos

```bash
./scripts/build-all.sh          # instala club-commons en .m2 y empaqueta los cuatro proyectos
docker compose up --build -d    # levanta postgres, keycloak, gateway y los tres servicios
cd <proyecto> && ./mvnw test    # tests de un proyecto
```

- Gateway: http://localhost:8080 · Keycloak: http://localhost:8180 (realm `club`)
- Swagger de cada servicio: con `docker-compose.override.yml` local, en http://localhost:8081, 8082 y 8083 `/swagger-ui.html`
- Pruebas de punta a punta reproducibles: `docker compose -f docker-compose.yml -f docker-compose.demo.yml up -d` (perfil `demo`, plan 8.5).
- Usuarios de prueba: plan, sección 2.8 (contraseña `club123`). Tokens con Postman o Bruno (Authorization Code + PKCE contra `club-web`; client credentials contra `club-servicio`).

## Mensaje inicial para cada integrante

Cada integrante abre su conversación con el asistente, adjunta (o tiene en el repo) `docs/dominio-v4.md`, `docs/plan-v2.md` y este `CLAUDE.md`, y empieza con su mensaje. Cambiar solo la letra, el nombre y la primera tarea.

> **Integrante A:** Soy la integrante A del TPI de Backend (identidad, socios y noches públicas). Te adjunto el dominio v4, el plan v2 y el CLAUDE.md del repo. Seguí las reglas del CLAUDE.md: usá los contratos del Anexo A del plan exactamente como están, trabajá solo en mis paquetes (plan, sección 2.6) y explicame cada decisión porque la tengo que defender en el oral. Mis tareas están en la sección 3 del plan. Empecemos por el realm de Keycloak (`infra/keycloak/realm-club.json`) con los roles, los dos clientes y los usuarios de la sección 2.8.

> **Integrante B:** Soy la integrante B del TPI de Backend (equipamiento, base común y proceso C). Te adjunto el dominio v4, el plan v2 y el CLAUDE.md del repo. Seguí las reglas del CLAUDE.md: usá los contratos del Anexo A del plan exactamente como están, trabajá solo en mis paquetes (plan, sección 2.6) y explicame cada decisión porque la tengo que defender en el oral. Mis tareas están en la sección 3 del plan. Empecemos por la estructura del repositorio, el `docker-compose.yml` con sus healthchecks y el script de PostgreSQL (secciones 2.3, 2.6 y 2.7).

> **Integrante C:** Soy la integrante C del TPI de Backend (factibilidad astronómica, APIs externas y Gateway). Te adjunto el dominio v4, el plan v2 y el CLAUDE.md del repo. Seguí las reglas del CLAUDE.md: usá los contratos del Anexo A del plan exactamente como están, trabajá solo en mis paquetes (plan, sección 2.6) y explicame cada decisión porque la tengo que defender en el oral. Mis tareas están en la sección 3 del plan. Empecemos por el Gateway con las rutas del Anexo A.1 y la validación del JWT (sección 2.2).

> **Integrante D:** Soy la integrante D del TPI de Backend (reservas, ciclo de vida y reevaluación). Te adjunto el dominio v4, el plan v2 y el CLAUDE.md del repo. Seguí las reglas del CLAUDE.md: usá los contratos del Anexo A del plan exactamente como están, trabajá solo en mis paquetes (plan, sección 2.6) y explicame cada decisión porque la tengo que defender en el oral. Mis tareas están en la sección 3 del plan. Empecemos por el esqueleto de ms-observaciones: dependencias, `SeguridadConfig`, el bean `Clock`, el `application.yml` que importa los cuatro archivos por área y las interfaces del Anexo A.6 con sus fakes.

Buenas prácticas al trabajar con el asistente:

- Pedir una tarea de la sección 3 por vez y commitear cuando funciona.
- Pedir los tests junto con el código, no al final.
- Antes de abrir cada MR, pedirle que revise el diff contra el CLAUDE.md, el Anexo A y el checklist de la plantilla de MR.
- Si el asistente propone cambiar un contrato o una decisión, no aceptarlo sin hablarlo con el equipo.
