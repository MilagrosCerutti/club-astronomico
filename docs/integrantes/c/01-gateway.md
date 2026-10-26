# 01 · Gateway y rutas

Autora: Trinidad (C) · MR: pendiente · Estado: implementado y probado localmente; integración completa pendiente

## 1. Objetivo funcional

Las personas acceden a los recursos del club por un solo punto de entrada, en el puerto 8080. El Gateway comprueba que traigan un token válido y envía cada solicitud al servicio responsable.

## 2. Relación con el dominio

Es transversal a los procesos A–D: permite entrar a socios, habilitaciones, equipos, reservas, catálogo y noches. No decide si una reserva o una inscripción cumple las reglas R1–R20; esas decisiones pertenecen a los servicios del dominio. Cumple el anexo A.1 del dominio y la etapa 2 del plan.

## 3. Responsabilidad arquitectónica

El Gateway es el punto de entrada público. Resuelve el destino según el prefijo y valida firma, emisor y vencimiento del JWT. Los servicios vuelven a validar el JWT y aplican permisos por rol y por propiedad del recurso. El Gateway no accede a la base de datos ni ejecuta lógica de negocio.

## 4. Decisiones de diseño

| Decisión | Alternativas | Elección y consecuencia |
|---|---|---|
| Motor | Implementar un proxy HTTP propio | Spring Cloud Gateway Server WebFlux, con predicados `Path` declarados en YAML. Los seis destinos se pueden leer sin recorrer código Java. |
| Versiones | Mezclar versiones de Spring | Spring Boot 3.5.16, Java 21 y Spring Cloud 2025.0.3. Se usa el starter `spring-cloud-starter-gateway-server-webflux` y el namespace actual `spring.cloud.gateway.server.webflux`. |
| Seguridad | Delegarla solo a los servicios | El Gateway valida JWT al entrar; cada servicio conserva su autorización. El Gateway no usa `club-commons` porque la configuración y los handlers son reactivos. |
| Destinos | Escribirlos directamente en el test | Variables `GATEWAY_*_URL` con valores Docker por defecto. Así el test usa servidores HTTP locales sin sustituir la lista de rutas de Spring. |
| Ruta interna | Enrutarla y negarla con un filtro | No se declara una ruta `/internal/**`: con token válido responde 404. Los servicios se llaman entre sí por la red interna de Docker. |
| Docker | Compilar dentro de la imagen | El Dockerfile copia el JAR previamente generado por Maven, conforme a `scripts/build-all.sh`. |

## 5. Estructura de archivos

| Archivo | Estado | Responsabilidad |
|---|---|---|
| `api-gateway/pom.xml` | Nuevo | Dependencias y empaquetado Maven. |
| `api-gateway/.mvn/wrapper/maven-wrapper.properties`, `mvnw`, `mvnw.cmd` | Nuevos | Maven Wrapper, igual que los otros servicios. |
| `api-gateway/src/main/java/ar/edu/utn/frc/club/gateway/GatewayApplication.java` | Nuevo | Arranque Spring Boot. |
| `api-gateway/src/main/java/ar/edu/utn/frc/club/gateway/config/SeguridadConfig.java` | Nuevo | Reglas públicas y validación JWT. |
| `api-gateway/src/main/java/ar/edu/utn/frc/club/gateway/config/RespuestasSeguridad.java` | Nuevo | Respuestas 401 y 403 en formato ProblemDetail. |
| `api-gateway/src/main/resources/application.yml` | Nuevo | Seis rutas, URLs de Keycloak y healthcheck. |
| `api-gateway/src/test/java/ar/edu/utn/frc/club/gateway/GatewayIntegrationTest.java` | Nuevo | Pruebas HTTP reales del enrutamiento y de la seguridad. |
| `api-gateway/Dockerfile` | Nuevo | Imagen Java 21 que ejecuta el JAR. |

## 6. Explicación del código

`GatewayApplication.main` inicia Spring Boot. Spring Cloud lee las rutas de `application.yml`: cada predicado `Path` reconoce un prefijo y el `uri` indica a qué contenedor entregar el pedido.

`SeguridadConfig.seguridad` crea la cadena reactiva de Spring Security. Deja público el healthcheck y las rutas de documentación; para el resto exige autenticación. `oauth2ResourceServer().jwt()` conecta la validación del token. Spring obtiene las claves por `jwk-set-uri` y comprueba el emisor indicado por `issuer-uri`.

`RespuestasSeguridad.commence` atiende los fallos de autenticación y `handle` las denegaciones de acceso. Ambos llaman a `responder`, que escribe el cuerpo JSON con `type`, `title`, `status`, `detail`, `instance` y `codigo`, igual que el contrato de errores del equipo. No hay controlador de negocio en este proyecto.

## 7. Flujo de ejecución

```text
Cliente con JWT -> Gateway :8080 -> filtro de seguridad -> predicado Path
    -> ms-socios :8081 / ms-equipamiento :8082 / ms-observaciones :8083
    -> respuesta del servicio -> cliente
```

Sin token válido, el filtro devuelve 401 antes de elegir destino. Con token válido y una ruta `/internal/**`, no hay predicado que coincida y el Gateway devuelve 404.

## 8. Interacciones

El Gateway consulta las claves públicas de Keycloak en `http://keycloak:8080/realms/club/protocol/openid-connect/certs`. Los tokens emitidos desde fuera declaran `iss = http://localhost:8180/realms/club`; por eso ambas URLs son distintas. Las rutas conservan path, query y encabezados, incluido `Authorization`. Los tres servicios reciben el mismo JWT y verifican los permisos. Si Keycloak no está disponible al iniciar, la URL JWK explícita evita la consulta de descubrimiento inicial; la validación de un token nuevo puede fallar si todavía no hay claves en caché.

## 9. Persistencia

No aplica: el Gateway no guarda datos. PostgreSQL pertenece a los servicios y a Keycloak.

## 10. Validaciones y reglas

`SeguridadConfig.seguridad` exige un JWT para toda ruta no pública. El decodificador JWT valida firma, fecha de vencimiento y emisor. Los predicados `Path` de `application.yml` determinan los seis prefijos admitidos. Las reglas R1–R20 y los roles concretos se validan dentro de los servicios.

## 11. Manejo de errores

Sin token, token vencido o firma inválida: HTTP 401, `Content-Type: application/problem+json`, `codigo: NO_AUTENTICADO` y encabezado `WWW-Authenticate: Bearer`. Por ejemplo:

```json
{"type":"https://club-astronomico.local/errores/no-autenticado","title":"No autenticado","status":401,"detail":"Se requiere un token válido para acceder a este recurso","instance":"/api/equipos/3","codigo":"NO_AUTENTICADO"}
```

Un acceso denegado por Spring Security usa HTTP 403 y `codigo: PROHIBIDO`. Un `/internal/**` con token válido obtiene 404 porque carece de ruta. Los errores del servicio de destino se reenvían sin convertirlos en errores propios del Gateway.

## 12. Seguridad

Son públicas únicamente `/actuator/health`, `/v3/api-docs/**`, `/swagger-ui/**` y `/swagger-ui.html`. El resto exige JWT. Los roles `SOCIO`, `INSTRUCTOR`, `COMISION`, `VISITANTE` y `SERVICIO` se controlan en los servicios, donde se conoce la operación de dominio. No se expone ninguna ruta `/internal/**` por el Gateway. Desactivar CSRF es adecuado para esta API sin sesión de navegador que usa Bearer tokens.

## 13. Pruebas

Ejecutar en `api-gateway/`: `./mvnw test` (Git Bash) o `.\mvnw.cmd test` (PowerShell). Resultado local: 12 pruebas, 0 fallos, 0 errores. Se prueban los seis prefijos contra tres servidores HTTP locales distintos y se confirma que path, query y encabezado Bearer llegan intactos. Se prueban token ausente, vencido, firmado con otra clave y con emisor ajeno (401), `/internal/**` con token válido (404) y healthcheck sin token (200). El test firma JWT RSA propios y usa un decodificador con clave pública de prueba, por lo que no depende de un Keycloak real. Además, `.\mvnw.cmd -q package -DskipTests` produjo el JAR, `docker build -t club-gateway:local .` construyó la imagen y un contenedor temporal respondió `UP` en `/actuator/health`. Aún falta la colección E2E con realm y servicios reales en Docker.

## 14. Configuración

Puerto 8080. `GATEWAY_SOCIOS_URL`, `GATEWAY_EQUIPAMIENTO_URL` y `GATEWAY_OBSERVACIONES_URL` son opcionales; por defecto apuntan a los nombres y puertos de la red de Docker (`ms-socios:8081`, `ms-equipamiento:8082`, `ms-observaciones:8083`). La URL pública del issuer y la URL interna de JWK están en `application.yml`, conforme al plan del equipo. `scripts/build-all.sh` empaqueta el proyecto antes de `docker compose up --build -d`; el Dockerfile usa `eclipse-temurin:21-jre`.

## 15. Integración con el resto

Ofrece las seis rutas del anexo A.1, sin modificar sus paths: socios y habilitaciones a `ms-socios`, equipos a `ms-equipamiento`, reservas, catálogo y noches a `ms-observaciones`. Consume el realm `club` que prepara A y los nombres de servicio de Compose que mantiene B. No cambia `docker-compose.yml`, contratos de otros servicios ni autorización interna. El hecho de que un prefijo llegue al servicio correcto no implica que ese endpoint de negocio ya exista.

## 16. Relación con el enunciado

Materializa el único punto de entrada de la arquitectura de microservicios, la seguridad basada en JWT y el despliegue con contenedores del TPI. Permite mostrar en la defensa cómo una URL pública llega al servicio dueño del dato.

## 17. Limitaciones y pendientes

- La prueba E2E con tokens de Keycloak y los tres servicios levantados depende del realm de A y de los endpoints todavía en desarrollo.
- El Gateway no agrega Swagger de los tres servicios; el plan lo considera opcional. Las rutas de documentación están permitidas, pero actualmente no hay proxy ni UI agregada para ellas en este proyecto.
- El 403 del handler existe para futuras reglas de acceso en el Gateway, pero todavía no tiene un caso de integración que lo provoque: las autorizaciones por rol viven en los servicios.
- Si un destino no está disponible, no hay reintento ni fallback en el Gateway. El cliente recibe un error de proxy; las reglas de resiliencia entre servicios se implementan en sus clientes HTTP.
