# 01 · Gateway y rutas

Autora: Trinidad (C) · MR de rutas: !9; corrección 403: integrada en !14; F19 (modo ejecutable de mvnw): pendiente de MR · Estado: implementado e integrado en develop; 13 pruebas locales aprobadas el 18/11/2026 (corridas con Temurin 25.0.4.1 y compilación `--release 21`); Gateway verificado en stack real el 08/11/2026; colección E2E completa del proceso A pendiente

## 1. Objetivo funcional

Las personas acceden a los recursos del club por un solo punto de entrada, en el puerto 8080. El Gateway comprueba que traigan un token válido y envía cada solicitud al servicio responsable.

## 2. Relación con el dominio

Es transversal a los procesos A–D: permite entrar a socios, habilitaciones, equipos, reservas, catálogo y noches. No decide si una reserva o una inscripción cumple las reglas R1–R20; esas decisiones pertenecen a los servicios del dominio. Cumple el anexo A.1 del dominio y la etapa 2 del plan.

## 3. Responsabilidad arquitectónica

El Gateway es el punto de entrada público. Resuelve el destino según el prefijo y valida firma, emisor y vencimiento del JWT. Los servicios vuelven a validar el JWT y aplican permisos por rol y por propiedad del recurso. El Gateway no accede a la base de datos ni ejecuta lógica de negocio.

## 4. Decisiones de diseño

Se conserva el Maven Wrapper y se corrige únicamente el modo Git de `api-gateway/mvnw` a `100755`, para que el script pueda invocarse directamente en sistemas Unix. El contenido del wrapper no cambia.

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
| `api-gateway/.mvn/wrapper/maven-wrapper.properties`, `mvnw`, `mvnw.cmd` | Wrapper existente; F19 cambia `mvnw` a modo Git `100755` | Permite ejecutar el wrapper directamente en entornos Unix; no cambia su contenido ni el comportamiento en Git Bash de Windows. |
| `api-gateway/src/main/java/ar/edu/utn/frc/club/gateway/GatewayApplication.java` | Nuevo | Arranque Spring Boot. |
| `api-gateway/src/main/java/ar/edu/utn/frc/club/gateway/config/SeguridadConfig.java` | Nuevo | Reglas públicas y validación JWT. |
| `api-gateway/src/main/java/ar/edu/utn/frc/club/gateway/config/RespuestasSeguridad.java` | Nuevo | Respuestas 401 y 403 en formato ProblemDetail. |
| `api-gateway/src/main/java/ar/edu/utn/frc/club/gateway/config/FallaDestinoGlobalFilter.java` | Nuevo | Traduce fallas de conexión con un destino a 503 ProblemDetail. |
| `api-gateway/src/main/resources/application.yml` | Nuevo | Seis rutas, URLs de Keycloak y healthcheck. |
| `api-gateway/src/test/java/ar/edu/utn/frc/club/gateway/GatewayIntegrationTest.java` | Nuevo | Pruebas HTTP reales del enrutamiento y de la seguridad. |
| `api-gateway/Dockerfile` | Nuevo | Imagen Java 21 que ejecuta el JAR. |

## 6. Explicación del código

`GatewayApplication.main` inicia Spring Boot. Spring Cloud lee las rutas de `application.yml`: cada predicado `Path` reconoce un prefijo y el `uri` indica a qué contenedor entregar el pedido.

`SeguridadConfig.seguridad` crea la cadena reactiva de Spring Security. Deja público el healthcheck y las rutas de documentación; para el resto exige autenticación. `oauth2ResourceServer().jwt()` conecta la validación del token. Spring obtiene las claves por `jwk-set-uri` y comprueba el emisor indicado por `issuer-uri`.

`RespuestasSeguridad.commence` atiende los fallos de autenticación y `handle` las denegaciones de acceso. Ambos llaman a `responder`, que escribe el cuerpo JSON con `type`, `title`, `status`, `detail`, `instance` y `codigo`, igual que el contrato de errores del equipo. No hay controlador de negocio en este proyecto. `FallaDestinoGlobalFilter` intercepta fallas de transporte de las rutas, registra la causa en el log y devuelve `SERVICIO_NO_DISPONIBLE` en formato ProblemDetail 503; no expone el detalle interno al cliente.

## 7. Flujo de ejecución

```text
Cliente con JWT -> Gateway :8080 -> filtro de seguridad -> predicado Path
    -> ms-socios :8081 / ms-equipamiento :8082 / ms-observaciones :8083
    -> respuesta del servicio -> cliente
```

Si el Gateway no logra conectar con el servicio de destino, la ruta responde 503 `SERVICIO_NO_DISPONIBLE` en formato ProblemDetail.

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

Un acceso denegado usa HTTP 403 y `codigo: PROHIBIDO`. El detalle del handler del Gateway es `No tiene permiso para realizar esta operación`, alineado con los servicios (corrección integrada en !14). Un `/internal/**` con token válido obtiene 404 porque carece de ruta. Los errores del servicio de destino se reenvían sin convertirlos en errores propios del Gateway.

## 12. Seguridad

Son públicas únicamente `/actuator/health`, `/v3/api-docs/**`, `/swagger-ui/**` y `/swagger-ui.html`. El resto exige JWT. Los roles `SOCIO`, `INSTRUCTOR`, `COMISION`, `VISITANTE` y `SERVICIO` se controlan en los servicios, donde se conoce la operación de dominio. No se expone ninguna ruta `/internal/**` por el Gateway. Desactivar CSRF es adecuado para esta API sin sesión de navegador que usa Bearer tokens.

## 13. Pruebas

F19 no modifica código ejecutable: se verifica el metadato con `git diff --cached --summary`, que debe mostrar `mode change 100644 => 100755 api-gateway/mvnw`. No se requiere una prueba funcional por este cambio de modo.

Ejecutar en `api-gateway/`: `./mvnw test` (Git Bash) o `.\mvnw.cmd test` (PowerShell). Corrida local anterior, 08/11/2026 con Java 21.0.12: 12 pruebas, 0 fallos, 0 errores. Última corrida local, 18/11/2026 con Temurin 25.0.4.1 (el entorno no tiene instalado JDK 21 y el proyecto compila con `--release 21`): 13 pruebas, 0 fallos, 0 errores. Incluye el destino caído con respuesta 503 ProblemDetail y la comprobación estricta del ProblemDetail completo del 401. Se prueban los seis prefijos contra tres servidores HTTP locales distintos y se confirma que path, query y encabezado Bearer llegan intactos. Se prueban token ausente, vencido, firmado con otra clave y con emisor ajeno (401), `/internal/**` con token válido (404) y healthcheck sin token (200). El test firma JWT RSA propios y usa un decodificador con clave pública de prueba, por lo que no depende de un Keycloak real. Además, `.\mvnw.cmd -q package -DskipTests` produjo el JAR, `docker build -t club-gateway:local .` construyó la imagen y un contenedor temporal respondió `UP` en `/actuator/health`. El 08/11/2026 el compose quedó con los seis contenedores saludables. En el stack real, `GET /api/equipos/ping` sin token respondió 401 con `application/problem+json` y `NO_AUTENTICADO`; con un token `client_credentials` de `club-servicio` respondió 200 desde `ms-equipamiento`; con ese token, `POST /internal/eventos/equipos-no-operativos` respondió 404. Los casos de token vencido y firma inválida se cubren en las pruebas automatizadas.

**El 503 en el stack real (20/11/2026).** Con el compose demo levantado y `ms-observaciones` detenido (`docker compose stop ms-observaciones`), `GET /api/reservas` por el Gateway con un token de `socio.pleno` respondió `503 Service Unavailable` con `Content-Type: application/problem+json` y este cuerpo: `{"type":"https://club-astronomico.local/errores/servicio-no-disponible","title":"Servicio no disponible","status":503,"detail":"El servicio de destino no está disponible","instance":"/api/reservas","codigo":"SERVICIO_NO_DISPONIBLE"}`. El log del Gateway registró, con su `traceId`, `WARN ... FallaDestinoGlobalFilter : 503 al conectar con el servicio de destino para GET /api/reservas`. Después se volvió a levantar el servicio. Así el comportamiento que antes solo cubría el test `destinoCaidoRespondeProblemDetail503`, que apunta una ruta a un puerto cerrado, quedó comprobado también con un servicio real caído.

**`NoRouteToHostException` (21/11/2026).** La prueba dirigida del documento 22 de D vio un 500 por defecto, sin ProblemDetail, cuando ms-observaciones volvió de un reinicio con otra dirección IP: el Gateway intentó la anterior y falló a los 15 segundos con `NoRouteToHostException`. El filtro solo reconocía `ConnectException`, y `NoRouteToHostException` no es una `ConnectException`: las dos son hijas de `SocketException`. Se agregó `FallaDestinoGlobalFilterTest`, que ejecuta el filtro con cada error de red (conexión rechazada, sin ruta al destino, puerto inalcanzable, destino desconocido y los dos timeouts) y comprueba el 503 con el ProblemDetail. Antes del arreglo fallaban tres casos: `NoRouteToHostException`, la misma envuelta en otra excepción y `PortUnreachableException`. Un error que no es de red sigue saliendo como 500. Corrida del 21/11/2026: 21 pruebas, 0 fallos. El caso no se pudo reproducir en el stack local: un `restart` y un `--force-recreate` de ms-observaciones dieron 503 y el contenedor conservó su IP.

## 14. Configuración

Puerto 8080. `GATEWAY_SOCIOS_URL`, `GATEWAY_EQUIPAMIENTO_URL` y `GATEWAY_OBSERVACIONES_URL` son opcionales; por defecto apuntan a los nombres y puertos de la red de Docker (`ms-socios:8081`, `ms-equipamiento:8082`, `ms-observaciones:8083`). La URL pública del issuer y la URL interna de JWK están en `application.yml`, conforme al plan del equipo. `scripts/build-all.sh` empaqueta el proyecto antes de `docker compose up --build -d`; el Dockerfile usa `eclipse-temurin:21-jre`.

## 15. Integración con el resto

Ofrece las seis rutas del anexo A.1, sin modificar sus paths: socios y habilitaciones a `ms-socios`, equipos a `ms-equipamiento`, reservas, catálogo y noches a `ms-observaciones`. Consume el realm `club` que prepara A y los nombres de servicio de Compose que mantiene B. No cambia `docker-compose.yml`, contratos de otros servicios ni autorización interna. El hecho de que un prefijo llegue al servicio correcto no implica que ese endpoint de negocio ya exista.

## 16. Relación con el enunciado

Materializa el único punto de entrada de la arquitectura de microservicios, la seguridad basada en JWT y el despliegue con contenedores del TPI. Permite mostrar en la defensa cómo una URL pública llega al servicio dueño del dato.

## 17. Limitaciones y pendientes

- F19 queda sujeto a revisión y merge del MR correspondiente. La verificación de modo no sustituye la revisión del equipo.

- La prueba real con Keycloak usó `client_credentials` para verificar el reenvío al servicio y el 404 de `/internal/**`. Las autorizaciones por rol de usuarias se aplican y se verifican en los servicios.
- El Gateway no agrega Swagger de los tres servicios; el plan lo considera opcional. Las rutas de documentación están permitidas, pero actualmente no hay proxy ni UI agregada para ellas en este proyecto.
- El Gateway solo exige autenticación; las autorizaciones por rol viven en los servicios. Por eso, el handler 403 no se activa en las rutas actuales de integración. Su detalle quedó alineado con el de los servicios en el MR !14. La prueba de stack de la sección 13 demuestra 401, reenvío con 200 e interno 404, pero no reemplaza la colección completa del proceso A.
- El Gateway no tiene configurado un tiempo máximo de conexión. Cuando la dirección del destino ya no existe, el sistema operativo tarda unos 15 segundos en rendirse con `NoRouteToHostException`, y recién entonces el cliente recibe el 503. El arreglo hace que la respuesta sea la correcta, no que sea más rápida. Acortar la espera exigiría configurar `connect-timeout` en el cliente HTTP del Gateway, y el plan no fija ese valor.
- Si un destino no está disponible, no hay reintento ni fallback en el Gateway; el cliente recibe 503 `SERVICIO_NO_DISPONIBLE` en formato ProblemDetail. Las reglas de resiliencia entre servicios se implementan en sus clientes HTTP.
