# Reglas del equipo

Backend de un club astronómico hecho por un equipo de cuatro integrantes (A, B, C y D) para Backend de Aplicaciones (UTN FRC). Tres microservicios Spring Boot (ms-socios, ms-equipamiento, ms-observaciones) detrás de un API Gateway, con Keycloak, PostgreSQL y el JAR común club-commons, todo levantado con Docker Compose.

Este archivo resume cómo trabajamos las cuatro: mismas reglas, mismos nombres, mismos contratos.

## Fuentes de verdad (leer antes de escribir código)

1. `docs/dominio-v4.md` (o `docs/dominio-v4.pdf`): **manda en reglas, estados, procesos y permisos.** Reglas R1–R20, procesos A–D, fallas (sección 8), matriz de permisos (sección 9), estados de la reserva (sección 11).
2. `docs/plan-v2.md`: **manda en decisiones técnicas, nombres y contratos.** Decisiones (sección 2), reparto y dueñas de cada paquete (2.6 y 3), datos de prueba (2.8), perfil `demo` (8.5), **Anexo A con los contratos exactos** (rutas, enums, JSON internos, códigos de error, endpoints públicos, interfaces Java, tipos compartidos, parámetros) y **Anexo C con las reglas de implementación**.
3. `docs/decisiones/`: una decisión posterior, acordada por el equipo, modifica a los dos anteriores en lo que dice. `docs/contratos/` son copias del Anexo A y tienen que coincidir con él.

Este archivo no agrega reglas propias. Si aparece una contradicción que ninguno de estos documentos resuelve, se habla con el equipo antes de decidir.

## Reglas

1. **No inventar.** Si algo no está definido en las fuentes, no se resuelve en el código: se consulta con el equipo y se propone un archivo en `docs/decisiones/`.
2. **Contratos intocables.** Los nombres de rutas, campos JSON, enums, códigos de error, firmas de interfaces y claves de parámetros del Anexo A se usan exactamente como están. Si hace falta cambiar uno, se avisa antes de escribir código: lo usan otras integrantes, y el cambio va en un MR con la consumidora como revisora.
3. **Respetar dueñas.** Cada integrante trabaja solo en sus paquetes y archivos (plan, sección 2.6). Lo ajeno se consume por su interfaz o se reemplaza por un fake en los tests; nunca se modifica.
4. **Solo las dependencias del grafo.** Un componente inyecta únicamente los beans ajenos que figuran como flecha en el grafo de la sección 1 del plan. Las lecturas de reservas y de noches se hacen siempre por `ReservaConsultas` y `NocheConsultas`, y B guarda reservas por `ReservaComandos`; así no hay ciclos entre beans, que impiden que Spring Boot arranque.
5. **Estado de la reserva solo por State.** Nadie asigna `Reserva.estado` a mano: se usan los métodos de la entidad (Anexo A.6). El enum es `EstadoReserva`; la interfaz del patrón State es `EstadoReservaState`.
6. **Tiempo por `Clock`.** Nunca `Instant.now()` ni `LocalDateTime.now()` sin el bean `Clock`. Todo instante es `Instant` en UTC.
7. **Fakes con perfil.** Las implementaciones falsas llevan `@Profile("fake")` y las reales `@Profile("!fake")`. Nunca dos beans activos para la misma interfaz.
8. **Tests junto con el código**, incluidos los valores límite del dominio v4 (dominio v4, sección 5, y comparaciones del Anexo A.7). Los tests no dependen del clima real ni de la hora: usan fixtures y un `Clock` fijo.
9. **Decisiones explicables.** Cada integrante tiene que poder defender en el oral cada decisión de diseño de su parte. Si algo no se puede explicar, se simplifica.
10. **Commits.** Mensajes con el formato tipo(alcance): qué hace, en español y en presente (plan, sección 6.5). Commits chicos que compilen.
11. **Documentación.** Al terminar una tarea, se completa o actualiza `docs/integrantes/<x>/NN-<tarea>.md` con la plantilla de 17 secciones (plan, sección 7.2).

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
