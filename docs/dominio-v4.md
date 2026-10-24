# TPI Backend 2026 – Club Astronómico: Dominio

Versión 4 · 23/10/2026

# 1. Contexto y alcance

El sistema coordina los turnos de observación de un club astronómico y,
antes de confirmar cada reserva, verifica tres cosas: que el socio pueda
reservar, que el equipo sirva y que el cielo lo permita.

Hoy los turnos se coordinan por mensajes y planillas, y las
observaciones se pierden porque el cielo se nubló, el objeto no estaba
visible, todavía no era de noche cerrada o el equipo estaba en
reparación. El club tiene un observatorio pequeño y telescopios, cámaras
y accesorios compartidos.

**Conceptos astronómicos mínimos:**

- **Elevación y azimut:** la elevación es qué tan alto está un objeto
  sobre el horizonte, en grados; el azimut es hacia dónde mirar. Por
  debajo de 25–30° la atmósfera degrada mucho la imagen.

- **Noche astronómica:** el Sol está más de 18° bajo el horizonte. Solo
  ahí el cielo es lo bastante oscuro para objetos débiles.

- **Objetos brillantes y de cielo profundo:** planetas, Luna y estrellas
  dobles son brillantes y la Luna no los molesta. Galaxias y nebulosas
  (cielo profundo) necesitan cielo oscuro.

- **Luna:** si está sobre el horizonte y más del 50% iluminada, arruina
  la observación de cielo profundo.

- **Objetos móviles y fijos:** planetas, Luna y cometas cambian de
  posición todo el tiempo. Las galaxias tienen coordenadas fijas
  (ascensión recta y declinación).

**Responsabilidades del backend:** gestionar socios, equipos, catálogo y
reservas por APIs REST; evaluar la factibilidad de cada reserva con
datos propios y externos; reevaluar las reservas con una tarea
programada; reasignar las reservas de un equipo que deja de estar
operativo; organizar noches públicas con cupo y lista de espera;
autenticar y autorizar; y tolerar fallas de las APIs externas y de los
otros servicios.

**Fuera de alcance:** cobro de cuotas (solo se registra si están al
día), frontend, control físico de los telescopios, seguimiento en tiempo
real de la sesión, prioridades entre categorías de socios y envío de
notificaciones por mail o mensajería.

**Alcance:** los cuatro procesos de la sección 6 (crear una reserva,
reevaluación, cierre con reasignación y noches públicas) cubren todo el
enunciado. No hay procesos opcionales.

# 2. Actores y roles

Hay cuatro actores humanos y tres sistemas externos. Los roles de
Keycloak son SOCIO, INSTRUCTOR, COMISION y VISITANTE.

| **Actor**          | **Rol Keycloak** | **Qué hace**                                                                                                                                                                                                                                           |
|--------------------|------------------|--------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| Socio              | SOCIO            | Reserva turnos, modifica o cancela **sus propias** reservas y cierra la sesión, informando si hubo daños en el equipo.                                                                                                                                 |
| Instructor         | INSTRUCTOR       | Otorga habilitaciones, gestiona equipos y mantenimiento, carga el catálogo de objetos y cierra sesiones (por ejemplo, para registrar que el socio no vino). También crea las noches públicas y les asigna equipos e instructores.                      |
| Comisión directiva | COMISION         | Administra socios, cuotas, categorías y sanciones, y consulta todas las reservas.                                                                                                                                                                      |
| Visitante          | VISITANTE        | Persona que no es socia. Crea su propia cuenta con el autorregistro de Keycloak y se inscribe en noches públicas o cancela su lugar. VISITANTE es el rol por defecto del realm, así que socios, instructores y comisión también lo tienen (sección 9). |
| JPL Horizons       | –                | Sistema externo: posición del Sol, la Luna y los planetas.                                                                                                                                                                                             |
| Open-Meteo         | –                | Sistema externo: pronóstico de nubosidad, viento y humedad.                                                                                                                                                                                            |
| Keycloak           | –                | Identity Provider: autenticación y roles (OIDC, JWT).                                                                                                                                                                                                  |

**Decisión de diseño:** la categoría del socio (inicial, pleno o
investigador) **no** es un rol de Keycloak. Es un dato de negocio de
ms-socios, porque no cambia qué puede hacer el socio sino cuántas
reservas activas puede tener por semana.

**Rol técnico:** las tareas programadas y las acciones que el sistema
hace por su cuenta (registrar una inasistencia, sumar horas de uso,
avisar que un equipo salió de servicio) no tienen un usuario detrás.
Usan un cliente de servicio de Keycloak (client credentials) con el rol
SERVICIO, que solo se usa entre microservicios y nunca se asigna a
personas.

# 3. Arquitectura

La solución son tres microservicios Spring Boot detrás de un API
Gateway, con Keycloak, PostgreSQL y un JAR común, todo levantado con un
solo Docker Compose.

## C1: diagrama de contexto

![C1: diagrama de contexto](C1_contexto.png)

> **Contenido del C1, en texto.** Personas: Socio (reserva turnos, los cancela y cierra sus sesiones), Instructor (gestiona equipos, catálogo y noches públicas), Comisión directiva (administra socios, cuotas y sanciones) y Visitante (se inscribe en noches públicas). Todas usan el *Sistema backend del club astronómico* por HTTPS con JSON y JWT. El sistema valida identidad y roles con **Keycloak** (OIDC, JWT), pide efemérides a **JPL Horizons** y el pronóstico horario a **Open-Meteo** (HTTPS, JSON).

*Contexto · C1 del sistema*

Cuatro tipos de usuarios usan un único sistema. Ese sistema depende de
Keycloak para la identidad y de dos APIs públicas (Horizons y
Open-Meteo) para datos que no puede tener propios.

## C2: diagrama de contenedores

![C2: diagrama de contenedores](C2_contenedores.png)

> **Contenido del C2, en texto.** Dentro de Docker Compose (red interna): **Keycloak** (puerto 8180 publicado), **API Gateway** (Spring Cloud Gateway, puerto 8080 publicado; valida el JWT con las claves JWKS de Keycloak y enruta `/api/socios/**` y `/api/habilitaciones/**` a ms-socios, `/api/equipos/**` a ms-equipamiento, y `/api/reservas/**`, `/api/catalogo/**` y `/api/noches/**` a ms-observaciones), **ms-socios**, **ms-equipamiento** y **ms-observaciones** (Spring Boot, sin puertos publicados), **PostgreSQL** (una base, un esquema por servicio; cada servicio lee y escribe solo el suyo por JDBC) y **club-commons** (JAR Maven, no se ejecuta; lo usan los tres servicios). Relaciones entre servicios por REST/JSON: ms-observaciones consulta equipos y registra horas en ms-equipamiento; ms-equipamiento avisa a ms-observaciones que un equipo dejó de estar operativo; ms-observaciones consulta elegibilidad y registra inasistencias en ms-socios. Solo ms-observaciones sale a Internet: JPL Horizons (efemérides) y Open-Meteo (pronóstico). Los usuarios inician sesión en Keycloak (OIDC) y llaman al Gateway con HTTPS y JWT.

*Arquitectura de contenedores · C2*

Los usuarios solo conocen el Gateway y Keycloak, que son los únicos
contenedores que publican puertos. El Gateway valida el JWT con las
claves de Keycloak y enruta por prefijo; los tres servicios lo vuelven a
validar. ms-observaciones consulta a ms-socios y a ms-equipamiento para
reservar y reasignar, y ms-equipamiento le avisa cuando un equipo deja
de estar operativo, así que la colaboración va en las dos direcciones.
Cada servicio escribe solo en su propio esquema de PostgreSQL.
club-commons es una dependencia Maven de los tres servicios, no un
contenedor, y solo ms-observaciones (resaltado) consume las APIs
externas.

| **Contenedor**   | **Responsabilidad**                                                                                                       | **Tecnología**       |
|------------------|---------------------------------------------------------------------------------------------------------------------------|----------------------|
| API Gateway      | Punto de entrada único, enrutamiento y Security Filter                                                                    | Spring Cloud Gateway |
| ms-socios        | Membresía, cuota, categoría, habilitaciones, inasistencias y suspensiones                                                 | Spring Boot          |
| ms-equipamiento  | Inventario, aptitud, mantenimiento por horas, daños y estado del equipo                                                   | Spring Boot          |
| ms-observaciones | Catálogo de objetos, reservas, noches públicas, factibilidad astronómica y climática, reevaluación horaria y reasignación | Spring Boot          |
| Keycloak         | Identidad, OIDC, JWT y roles                                                                                              | Keycloak             |
| PostgreSQL       | Persistencia, un esquema por servicio                                                                                     | PostgreSQL           |
| club-commons     | Componente común reutilizable (dependencia, no se ejecuta solo)                                                           | JAR Maven            |

# 4. Datos que guarda cada servicio

Cada servicio es dueño de sus datos y vive en su propio esquema de
PostgreSQL. Entre servicios se guardan solo identificadores (sin claves
foráneas entre esquemas), y ningún servicio lee las tablas de otro: se
pregunta por API.

| **Servicio**     | **Esquema**   | **Entidades principales**                                                                                                                                                                                                                                                                      | **Parámetros que le pertenecen**                                                                                                                                                                                                              |
|------------------|---------------|------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|-----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| ms-socios        | socios        | Socio (id = sub del JWT, nombre, categoría, estado, cuota al día), Habilitacion (socio, tipo, fecha), Inasistencia (socio, reserva, fecha, motivo), Suspension (socio, desde, hasta)                                                                                                           | Cupo semanal por categoría (R2), ventana de inasistencias y duración de la suspensión (R4)                                                                                                                                                    |
| ms-equipamiento  | equipamiento  | Equipo (nombre, tipo, apertura, aptitud, habilitación requerida, umbral de viento, horas de uso, horas para mantenimiento, estado), RegistroDanio, EventoPendiente (para avisar a ms-observaciones)                                                                                            | Umbral de viento y horas de mantenimiento, como atributos de cada equipo (R6, R11)                                                                                                                                                            |
| ms-observaciones | observaciones | ObjetoCeleste (nombre, fuente, categoría de observación, id de Horizons o coordenadas), SitioObservacion (latitud, longitud, altitud), Reserva, NochePublica (franja, estado, equipos asignados con su instructor), Inscripcion (noche, visitante = sub del JWT, orden de inscripción, estado) | Altura mínima, umbrales del Sol, de la Luna y del clima, anticipación, duración del turno y alcance del pronóstico (R8 a R14); visitantes por equipo y anticipación de las noches públicas (R18); horas para el cierre automático (proceso B) |

**Parámetros:** los valores de las reglas se definen en el
application.yml de cada servicio y se leen con @ConfigurationProperties.
Se pueden cambiar sin tocar el código, pero no se modifican por API. Las
cachés de las APIs externas viven en memoria (sección 7), así que no
tienen tablas.

**Campos clave del dominio:**

- **Aptitud del equipo:** PLANETARIA, CIELO_PROFUNDO o AMBAS.

- **Fuente del objeto:** HORIZONS (planetas, Luna, cometas) o CATALOGO
  (coordenadas fijas, por ejemplo catálogo Messier).

- **Categoría de observación del objeto:** BRILLANTE o CIELO_PROFUNDO.
  De este dato depende qué reglas del cielo se aplican.

- **Reserva:** socio, equipo, objeto, sitio, franja horaria, estado,
  estado anterior (para volver después de una reasignación), motivo de
  cancelación, lista de advertencias, resultado de la última evaluación,
  último aviso al socio (mensaje y fecha), categoría del socio al
  momento de reservar (copia), asistencia y horas de uso informadas en
  el cierre, e indicador de cierre automático.

- **Una reserva usa un solo equipo.** La cámara de astrofotografía se
  reserva montada en su telescopio y cuenta como un único equipo. Los
  equipos de tipo ACCESORIO no se reservan solos.

- **Noche pública:** franja, estado, cupo, equipos asignados y, por cada
  equipo, el instructor responsable (su sub y su nombre, tal como los
  carga quien crea la noche; no se validan contra Keycloak), e indicador
  de clima ya evaluado (R19). Las noches se observan siempre desde el
  sitio del club.

- **Estados de la reserva:** CONFIRMADA, CONDICIONAL,
  REACOMODO_PENDIENTE, CANCELADA y FINALIZADA (ver sección 11).

- **Advertencias:** RIESGO_ROCIO, CLIMA_DESFAVORABLE,
  CIELO_SIN_VERIFICAR, CLIMA_SIN_VERIFICAR y ESTADO_NO_CONFIRMADO. Las
  de clima (las cuatro salvo CIELO_SIN_VERIFICAR) se recalculan en cada
  evaluación del clima y las de cielo en cada evaluación del cielo: una
  advertencia que ya no corresponde se quita.

- **Estados del equipo:** OPERATIVO, EN_MANTENIMIENTO y
  FUERA_DE_SERVICIO. El fin del mantenimiento vuelve a OPERATIVO y
  reinicia las horas; la reparación de un daño vuelve a OPERATIVO sin
  reiniciarlas. Un daño sobre un equipo EN_MANTENIMIENTO lo pasa a
  FUERA_DE_SERVICIO sin un nuevo aviso, porque ya no estaba operativo.

- **Estados de la noche pública:** PROGRAMADA, CHARLA y FINALIZADA.

- **Estados de la inscripción:** CONFIRMADA, EN_ESPERA y CANCELADA.

- **Aviso al socio o al visitante:** no hay envío de mails. Avisar
  significa guardar el aviso en la reserva o en la inscripción (se ve al
  consultarla) y registrarlo en el log.

# 5. Reglas de negocio

Hay 20 reglas. Los valores numéricos son propuestas iniciales y se
guardan como parámetros configurables, no fijos en el código.

| **Regla** | **Enunciado**                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                      | **La aplica**                                                   |
|-----------|----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|-----------------------------------------------------------------|
| R1        | Solo reservan socios activos, con la cuota al día y sin suspensión vigente.                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                        | ms-socios                                                       |
| R2        | Cada categoría tiene un cupo semanal de reservas activas (CONFIRMADA, CONDICIONAL o REACOMODO_PENDIENTE): inicial 1, pleno 2, investigador 4. La semana va de lunes a domingo en hora argentina y se toma la que contiene el inicio del turno.                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                     | ms-socios informa el cupo; ms-observaciones cuenta las reservas |
| R3        | Cada equipo exige una habilitación. El telescopio principal y la cámara de astrofotografía requieren capacitación avanzada.                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                        | ms-socios                                                       |
| R4        | Tres inasistencias sin aviso en 90 días suspenden al socio durante 30 días. La fecha de la inasistencia es el inicio del turno. Las reservas futuras que ya tenía el socio suspendido se mantienen: R1 se controla al reservar.                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                    | ms-socios                                                       |
| R5        | Solo se reservan equipos operativos y aptos para la categoría del objeto (planetaria o cielo profundo).                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                            | ms-equipamiento                                                 |
| R6        | Cada equipo necesita mantenimiento preventivo tras cierta cantidad de horas de uso (por ejemplo, colimación cada 40 h). Al alcanzarlas pasa a EN_MANTENIMIENTO.                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                    | ms-equipamiento                                                 |
| R7        | Un daño reportado deja el equipo FUERA_DE_SERVICIO y dispara la reasignación de sus reservas futuras (R16) y la reducción del cupo de sus noches públicas (R20).                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                   | ms-equipamiento                                                 |
| R8        | El objeto debe estar a más de 25° de elevación durante todo el turno.                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                              | ms-observaciones                                                |
| R9        | El Sol debe estar por debajo de −18° para cielo profundo y por debajo de −6° para objetos brillantes, durante todo el turno.                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                       | ms-observaciones                                                |
| R10       | Solo cielo profundo: se rechaza el turno si en algún momento la Luna está sobre el horizonte con más del 50% iluminada.                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                            | ms-observaciones                                                |
| R11       | Nubosidad mayor al 40% o viento por encima del umbral del equipo invalida la reserva. Humedad de 85% o más solo genera la advertencia RIESGO_ROCIO. En un turno de varias horas se toma el peor valor horario. Un viento igual al umbral pasa.                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                     | ms-observaciones                                                |
| R12       | Si el turno está fuera del alcance del pronóstico (unos 16 días: está dentro solo si Open-Meteo devuelve filas horarias hasta el fin del turno), o si una API externa no respondió y no había datos en caché, la reserva queda CONDICIONAL: nunca se confirma algo sin verificar. La reevaluación la completa cuando tiene los datos. Si llega el turno y la reserva sigue CONDICIONAL, se usa y se cierra normalmente: la falta de datos nunca la cancela.                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                        | ms-observaciones                                                |
| R13       | Una reserva se hace con un mínimo de 2 horas y un máximo de 30 días de anticipación, y el turno dura entre 30 minutos y 6 horas, en múltiplos de 30 minutos. Para modificar, el inicio actual y el nuevo tienen que estar a 2 h o más.                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                             | ms-observaciones                                                |
| R14       | El clima solo cancela dentro de las 24 h previas al turno (a 24 h o menos del inicio): si el pronóstico deja de cumplir R11, la reserva se cancela sin penalidad con motivo CLIMA y se avisa al socio, que puede volver a reservar. Antes de las 24 h, un pronóstico desfavorable solo agrega la advertencia CLIMA_DESFAVORABLE, porque todavía puede cambiar.                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                     | ms-observaciones                                                |
| R15       | Un socio solo modifica o cancela sus propias reservas. Cancelar con menos de 3 h de anticipación cuenta como inasistencia, salvo que la reserva tenga la advertencia CLIMA_DESFAVORABLE o esté en REACOMODO_PENDIENTE. Una reserva se modifica o se cancela solo antes de que empiece; la sesión se cierra desde el inicio del turno hasta 24 h después del fin, y solo el instructor puede cerrarla indicando que el socio no asistió.                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                            | ms-observaciones (propiedad); ms-socios (sanción)               |
| R16       | Una reserva futura no puede quedar activa sobre un equipo que no está operativo. Se reasigna a un equipo equivalente; si no hay ninguno, se cancela sin penalidad. Si llega el inicio del turno y todavía no se pudo reasignar, también se cancela sin penalidad.                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                  | ms-observaciones                                                |
| R17       | Un equipo no puede tener, en la misma franja, dos reservas activas ni una reserva y una noche pública programada. Son reservas activas las CONFIRMADAS, CONDICIONALES y en REACOMODO_PENDIENTE, como en R2. Se respeta el orden de llegada: lo segundo se rechaza. Al modificar una reserva, ni R2 ni R17 la cuentan a ella misma.                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                 | ms-observaciones                                                |
| R18       | Una noche pública se crea con al menos 48 h de anticipación, con equipos operativos y libres en esa franja. Cada equipo necesita un instructor asignado, y un instructor no puede estar en dos noches que se superpongan. El cupo es la cantidad de equipos por los visitantes por equipo (por ejemplo, 8). Un instructor tiene a cargo un solo equipo por noche, y una noche en CHARLA también cuenta para la superposición de instructores. Sin lugar, el visitante queda en lista de espera por orden de inscripción; cuando alguien cancela, se promueve automáticamente al primero de la lista. Cada persona tiene a lo sumo una inscripción no cancelada por noche y puede inscribirse o cancelar hasta que la noche empieza, también si está en CHARLA (con el mismo cupo); quien cancela y se vuelve a inscribir entra al final. El orden de inscripción es un número creciente por noche: la lista de espera se ordena por ese número. Una noche creada no se modifica; el instructor puede pasarla a CHARLA a mano antes de que empiece. | ms-observaciones (consulta los equipos a ms-equipamiento)       |
| R19       | 24 h antes de la noche se evalúa el clima con R11, usando el umbral de viento más bajo entre los equipos asignados. Si no cumple, la noche pasa a CHARLA en el salón, sin reprogramar, y se avisa a los inscriptos. En CHARLA los equipos quedan libres para reservas y las inscripciones y la lista de espera se mantienen como estaban.                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                          | ms-observaciones                                                |
| R20       | Si un equipo asignado a una noche deja de estar operativo, se lo quita y el cupo baja. Los últimos inscriptos que quedan afuera vuelven al principio de la lista de espera, en el mismo orden, y se les avisa. Si es el último equipo, el cupo no baja: la noche pasa a CHARLA. R20 no se aplica a una noche que ya está en CHARLA.                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                | ms-observaciones                                                |

**Valores límite (casos típicos de prueba):** elevación de exactamente
25,0° se rechaza y 25,1° pasa; el Sol a −18,0° rechaza cielo profundo y
a −6,0° rechaza objetos brillantes; la Luna al 50,0% sobre el horizonte
no rechaza y al 50,1% sí; nubosidad de 40% pasa y 41% se rechaza; viento
igual al umbral del equipo pasa; humedad de 85% ya genera advertencia y
84% no; un turno que empieza en 1 h 59 min se rechaza y en 2 h pasa; a
exactamente 24 h del inicio ya se aplica la cancelación por clima de
R14.

# 6. Procesos principales

Los procesos A, B y C cruzan servicios: en A el que inicia es
ms-observaciones y en C el que inicia es ms-equipamiento, así que la
colaboración va en las dos direcciones. El proceso D consulta a
ms-equipamiento al crear cada noche y reutiliza la evaluación del clima.

## A. Crear una reserva (inicia ms-observaciones)

1.  Se valida el JWT y el rol SOCIO. El socio es el sub del token.

2.  Se valida la franja: anticipación y duración (R13) y que no se
    superponga con otra reserva activa del mismo equipo ni con una noche
    pública programada que use ese equipo (R17). Si se superpone, se
    rechaza con 409.

3.  ms-equipamiento: devuelve el equipo con su estado, aptitud,
    habilitación requerida y umbral de viento. Debe estar operativo y
    ser apto para el objeto (R5).

4.  ms-socios: informa si el socio está activo, con cuota al día y sin
    suspensión (R1), si tiene la habilitación que pide el equipo (R3) y
    cuál es su cupo semanal. ms-observaciones cuenta las reservas
    activas de la semana y compara contra el cupo (R2).

5.  Cielo (R8, R9, R10): se obtiene la posición del objeto (Horizons
    para planetas y Luna, cálculo local para el catálogo), la altura del
    Sol y, solo para cielo profundo, la Luna. Se muestrea cada 30
    minutos, incluyendo el inicio y el fin del turno (un turno de 90
    minutos tiene 4 muestras), y la regla se cumple si se cumple en
    todas las muestras.

6.  Clima (R11, R12): si el turno entra en el alcance del pronóstico, se
    evalúa con el peor valor horario. Nubosidad o viento fuera de umbral
    rechazan; humedad de 85% o más agrega la advertencia RIESGO_ROCIO.
    Al crear o modificar, R11 rechaza dentro de todo el alcance del
    pronóstico; para una reserva que ya existe decide R14, porque el
    socio no tiene que perder un turno por un pronóstico lejano.

7.  Resultado: CONFIRMADA (con o sin advertencias); CONDICIONAL (turno
    fuera del alcance del pronóstico, o algún dato externo sin
    verificar, con la advertencia CIELO_SIN_VERIFICAR o
    CLIMA_SIN_VERIFICAR); o rechazo con error 422 que indica la regla
    violada.

Si ms-socios o ms-equipamiento no responden, no se crea la reserva y se
devuelve 503. Modificar una reserva (solo CONFIRMADA o CONDICIONAL)
repite los pasos 2 a 7 con los datos nuevos: el resultado puede ser
CONFIRMADA o CONDICIONAL; si no pasa, la reserva queda como estaba. El
orden de los controles del paso 4 es R1, R3 y R2, así cada error indica
la primera regla que falla.

## B. Reevaluación horaria (tarea @Scheduled en ms-observaciones)

Corre una vez por hora sobre las reservas futuras en CONFIRMADA,
CONDICIONAL o REACOMODO_PENDIENTE, sobre las reservas que ya terminaron
sin cierre y sobre las noches públicas programadas. La posición de los
astros no cambia (es determinística), así que lo que se vuelve a mirar
es el clima, el estado del equipo y lo que haya quedado sin verificar.
Una sola tarea cubre todos los casos, y la caché de 1 hora del
pronóstico evita llamar de más a Open-Meteo.

1.  Se consulta el estado del equipo a ms-equipamiento. Si no está
    operativo, o si la reserva sigue en REACOMODO_PENDIENTE, se intenta
    la reasignación del proceso C (paso 6). Es la red de seguridad por
    si el aviso de ms-equipamiento no llegó. Los pasos 2 a 4 no se
    aplican a una reserva que sigue en REACOMODO_PENDIENTE.

2.  Si a una reserva CONDICIONAL le faltaba verificar el cielo y
    Horizons ya responde, se evalúa R8 a R10. Si no cumple, se cancela
    sin penalidad con motivo NO_VIABLE.

3.  Si el turno está dentro del alcance del pronóstico, se evalúa el
    clima (R11). Si cumple y la reserva era CONDICIONAL, pasa a
    CONFIRMADA solo si el cielo ya está verificado. Si no cumple, se
    aplica R14: advertencia CLIMA_DESFAVORABLE si faltan más de 24 h, o
    cancelación sin penalidad con motivo CLIMA si faltan 24 h o menos.

4.  Si solo cambian las advertencias (por ejemplo, la humedad), la
    reserva sigue igual y se avisa al socio solo si el conjunto de
    advertencias cambió.

5.  Reservas en REACOMODO_PENDIENTE cuyo turno ya empezó: se cancelan
    sin penalidad con motivo EQUIPO_NO_DISPONIBLE (R16).

6.  Reservas CONFIRMADAS o CONDICIONALES que terminaron hace más de 24 h
    y nadie cerró: pasan a FINALIZADA con el indicador de cierre
    automático. No se registran horas ni inasistencia, porque la omisión
    fue del cierre y no del socio.

7.  Noches públicas: se revisa el estado de los equipos de las noches
    PROGRAMADAS futuras (si alguno ya no está operativo, se aplica R20,
    como red de seguridad del aviso); a las que faltan 24 h o menos y
    todavía no tienen el clima evaluado se les aplica R19. Las que ya
    terminaron, en PROGRAMADA o en CHARLA, pasan a FINALIZADA.

## C. Cierre de sesión y equipo que sale de servicio (inicia ms-equipamiento)

1.  Cierre: el socio o el instructor cierra la sesión en
    ms-observaciones, indicando asistencia, horas de uso y si hubo un
    daño. La reserva pasa a FINALIZADA. Si el socio no vino, el cierre
    lo hace el instructor; si nadie cierra, lo resuelve la reevaluación
    (proceso B). El cierre se acepta desde el inicio del turno hasta 24
    h después del fin (R15).

2.  ms-observaciones envía las horas de uso a ms-equipamiento. Si se
    alcanza el límite, el equipo pasa a EN_MANTENIMIENTO (R6).

3.  Si el socio faltó sin aviso, ms-observaciones lo informa a
    ms-socios, que registra la inasistencia y aplica la suspensión si
    corresponde (R4).

4.  Si hubo un daño (informado en el cierre, o reportado por un
    instructor directamente en ms-equipamiento), el equipo pasa a
    FUERA_DE_SERVICIO (R7).

5.  Cada vez que un equipo deja de estar operativo, ms-equipamiento
    guarda un evento pendiente en la misma transacción y avisa a
    ms-observaciones. Una tarea programada reintenta los avisos que no
    se pudieron entregar.

6.  ms-observaciones pasa cada reserva futura de ese equipo a
    REACOMODO_PENDIENTE y busca un equipo equivalente: operativo, apto,
    del mismo tipo, libre en esa franja (sin otra reserva activa ni una
    noche pública programada que lo use, R17) y compatible con la
    habilitación del socio, que confirma ms-socios. El equipo original
    vuelve a ser candidato si está operativo otra vez. Si hay varios
    candidatos, se elige el de menor id. Si lo encuentra, la reasigna y
    la reserva vuelve al estado que tenía (CONFIRMADA o CONDICIONAL); el
    viento con el umbral del nuevo equipo se revisa en la siguiente
    reevaluación. Si no hay ninguno, se cancela sin penalidad con motivo
    EQUIPO_NO_DISPONIBLE (R16). En los dos casos se avisa al socio. Si
    el equipo estaba asignado a una noche pública futura en PROGRAMADA,
    se aplica R20.

## D. Noches públicas (las crea el instructor y las usa el visitante)

1.  El instructor crea la noche con su franja, los equipos y el
    instructor de cada uno. ms-observaciones pide a ms-equipamiento el
    estado de cada equipo y verifica que estén operativos, que no tengan
    reservas activas ni otra noche programada en esa franja (R17) y que
    se cumpla R18, incluido que ningún instructor quede en dos noches
    superpuestas. Si ms-equipamiento no responde, se devuelve 503. La
    noche queda PROGRAMADA con su cupo calculado.

2.  Una persona con rol VISITANTE se inscribe, una sola vez por noche y
    hasta que empieza. Si hay lugar, la inscripción queda CONFIRMADA; si
    no, queda EN_ESPERA con su número de orden.

3.  Si un inscripto confirmado cancela, se promueve automáticamente al
    primero en espera y se le avisa (R18).

4.  24 h antes, la reevaluación horaria aplica R19: la noche sigue
    PROGRAMADA o pasa a CHARLA. El instructor también puede pasarla a
    CHARLA a mano antes de que empiece. En CHARLA los equipos quedan
    libres.

5.  Si un equipo asignado deja de estar operativo (proceso C), se aplica
    R20; si era el último, la noche pasa a CHARLA.

6.  Cuando termina la franja, la reevaluación horaria marca la noche
    como FINALIZADA.

La noche y la inscripción tienen pocos estados y transiciones simples,
así que, igual que el equipo, se modelan con enums y validaciones, sin
el patrón State.

# 7. APIs externas

La frase para la defensa es: **usamos la API externa exactamente donde
el dato no puede ser propio.** La posición de un planeta depende de
mecánica orbital y el clima cambia hora a hora, así que ninguno de los
dos puede guardarse como configuración. Solo ms-observaciones consume
APIs externas.

| **Fuente**                             | **Qué aporta**                       | **Regla**          | **Estrategia de caché**                                         |
|----------------------------------------|--------------------------------------|--------------------|-----------------------------------------------------------------|
| JPL Horizons (planetas, Luna, cometas) | Elevación, azimut e iluminación      | R8, R10            | En memoria, sin vencimiento: las efemérides son determinísticas |
| JPL Horizons (Sol)                     | Elevación del Sol                    | R9                 | En memoria, sin vencimiento                                     |
| Open-Meteo                             | Nubosidad, viento y humedad por hora | R11, R12, R14, R19 | En memoria, 1 hora: es un pronóstico y se actualiza             |
| Keycloak                               | Identidad y roles                    | R15 y autorización | No aplica                                                       |

Las cachés usan Spring Cache con Caffeine. Si el servicio se reinicia,
la caché se pierde y los datos se vuelven a pedir; no hace falta
guardarlos en la base.

**Qué se calcula localmente:** los objetos de fuente CATALOGO (galaxias
y nebulosas) tienen coordenadas fijas (ascensión recta y declinación).
Su elevación se obtiene localmente con la conversión estándar a
coordenadas horizontales, usando la latitud y longitud del sitio y el
instante. Llamar a una API para un dato estable sería innecesario.

**Horizons** (ejemplo: Marte, de 00:00 a 06:00 UTC, cada 30 minutos):

> https://ssd.jpl.nasa.gov/api/horizons.api?format=json
>
> &COMMAND='499'&EPHEM_TYPE='OBSERVER'
>
> &CENTER='coord@399'&COORD_TYPE='GEODETIC'&SITE_COORD='lon,lat,alt_km'
>
> &START_TIME='2026-11-01 00:00'&STOP_TIME='2026-11-01 06:00'
>
> &STEP_SIZE='30m'&QUANTITIES='4,10'

Se usa COMMAND='10' para el Sol y COMMAND='301' para la Luna. La
respuesta es un JSON, pero la tabla de datos llega como texto plano
dentro del campo result, entre las marcas \$\$SOE y \$\$EOE. Un
adaptador la parsea (ver sección 11).

**Open-Meteo:**

> https://api.open-meteo.com/v1/forecast?latitude=..&longitude=..
>
> &hourly=cloud_cover,wind_speed_10m,relative_humidity_2m
>
> &timezone=UTC&forecast_days=16

**Convenciones:** todo se pide y se compara en UTC y se convierte a hora
local (Argentina, UTC−3) solo para mostrarlo. La clave de caché de
Horizons es comando, sitio, inicio, fin y paso. Open-Meteo devuelve
filas por hora exacta y el turno no coincide con ellas, así que se
evalúan todas las filas que se superponen con el turno y se toma el peor
valor.

# 8. Fallas y resiliencia

Hay dos principios: **nunca se confirma algo cuya validación obligatoria
no se pudo hacer, y nunca se cancela una reserva solo por falta de
datos.** La herramienta es Resilience4j, con timeout, reintentos con
espera creciente y circuit breaker sobre todos los clientes HTTP (por
ejemplo: timeout de 3 s, 3 reintentos, circuito abierto tras 50% de
fallas; valores a ajustar).

| **Falla**                                                                                 | **Respuesta**                                                                                                                                                                                                                                           |
|-------------------------------------------------------------------------------------------|---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| Horizons no responde al reservar                                                          | Se usan datos de la caché si existen. Si no, la reserva queda CONDICIONAL con la advertencia CIELO_SIN_VERIFICAR y la reevaluación horaria la verifica.                                                                                                 |
| Horizons devuelve algo inesperado (sin \$\$SOE/\$\$EOE, vacío o con otro formato)         | El adaptador lanza una excepción propia (ErrorRespuestaExterna), se registra en el log y se trata igual que una caída.                                                                                                                                  |
| Open-Meteo no responde al reservar                                                        | Se usa la caché si sigue vigente. Si no, la reserva queda CONDICIONAL con la advertencia CLIMA_SIN_VERIFICAR y se evalúa en la reevaluación.                                                                                                            |
| Open-Meteo no responde en la reevaluación                                                 | Se mantiene la última evaluación, se agrega la advertencia ESTADO_NO_CONFIRMADO y se avisa al socio. Nunca se cancela por falta de datos.                                                                                                               |
| ms-socios no responde al reservar                                                         | No se crea la reserva y se devuelve un 503 claro. No se puede asumir que el socio está habilitado.                                                                                                                                                      |
| ms-equipamiento no responde al reservar                                                   | No se crea la reserva y se devuelve un 503. No se puede asumir que el equipo está operativo.                                                                                                                                                            |
| ms-equipamiento no responde al crear una noche pública                                    | No se crea la noche y se devuelve un 503.                                                                                                                                                                                                               |
| Open-Meteo no responde al evaluar una noche pública (R19)                                 | La noche sigue PROGRAMADA, se avisa una sola vez a los inscriptos que el clima no está confirmado y la reevaluación horaria reintenta hasta que empiece. Nunca se pasa a charla por falta de datos.                                                     |
| ms-equipamiento no responde en la reevaluación                                            | Se sigue con el último estado conocido del equipo.                                                                                                                                                                                                      |
| ms-observaciones no responde cuando ms-equipamiento avisa que un equipo salió de servicio | El evento queda pendiente en ms-equipamiento y una tarea programada lo reintenta. Además, la reevaluación horaria revisa el estado del equipo de cada reserva futura como red de seguridad.                                                             |
| ms-socios no responde al revalidar la habilitación durante una reasignación               | La reserva sigue en REACOMODO_PENDIENTE y la reevaluación horaria lo reintenta. No se reasigna sin verificar ni se cancela, salvo que llegue el inicio del turno (R16).                                                                                 |
| ms-equipamiento o ms-socios no responden durante un cierre o una cancelación tardía       | Se devuelve 503 y la reserva queda como estaba. Las llamadas remotas (horas, daño, inasistencia) se hacen antes de confirmar el cambio local y son idempotentes por reserva, así que el cierre o la cancelación se pueden reintentar sin duplicar nada. |

**Consistencia en el proceso C:** no hay transacción distribuida. Cada
servicio cambia solo sus propios datos, y cada reserva se reasigna en su
propia transacción local. Como el reintento vuelve a buscar "reservas
futuras sobre un equipo no operativo", las ya reasignadas no aparecen de
nuevo, así que repetir el proceso es seguro. La consistencia es eventual
a propósito.

# 9. Seguridad con Keycloak

Keycloak autentica y emite el JWT (OIDC), el Gateway lo valida en la
entrada y cada microservicio lo vuelve a validar (defensa en
profundidad). Solo el Gateway y Keycloak son accesibles desde fuera de
la red de Docker.

- **Keycloak:** un realm del club con los roles SOCIO, INSTRUCTOR,
  COMISION, VISITANTE y SERVICIO. Los usuarios entran con un cliente
  público (Authorization Code con PKCE). Los visitantes crean su propia
  cuenta con el autorregistro de Keycloak; a socios, instructores y
  comisión los da de alta el club. VISITANTE es el rol por defecto del
  realm, y Keycloak lo asigna a todo usuario nuevo, se autorregistre o
  no. Por eso cualquier persona con cuenta, socia o no, puede
  inscribirse en una noche pública: es una decisión aceptada, no un
  descuido. Las tareas programadas y las acciones del sistema usan un
  cliente de servicio (client credentials).

- **Gateway:** Spring Cloud Gateway como resource server. Su Security
  Filter valida firma, emisor y vencimiento del token, devuelve 401 si
  falta o es inválido, y enruta por prefijo (/api/socios/\*\*,
  /api/habilitaciones/\*\*, /api/equipos/\*\*, /api/reservas/\*\*,
  /api/catalogo/\*\*, /api/noches/\*\*). Los consumidores externos no
  conocen la topología interna.

- **Microservicios:** también son resource servers y aplican la
  autorización fina con @PreAuthorize por rol y la autorización por
  propiedad.

- **Llamadas entre servicios:** van por rutas /internal/\*\*, que el
  Gateway no enruta. Las consultas en nombre del usuario reenvían su
  JWT; las acciones del sistema y las tareas programadas usan el token
  del cliente de servicio. Así un socio no puede, por ejemplo, sumarle
  horas a un equipo llamando a un endpoint directamente.

- **Autorización por propiedad (R15):** el rol SOCIO no alcanza. Para
  modificar, cancelar o cerrar una reserva se compara el sub del token
  con el dueño de la reserva. Lo mismo vale para que un visitante
  cancele su inscripción.

**Dónde termina la zona de confianza:** la red interna de Docker es
confiable solo en el sentido de que los microservicios no publican
puertos al host y todo tráfico externo pasa por el Gateway. Aun así, los
servicios exigen el JWT: si el Gateway se salteara o alguien llegara a
la red interna, no podría operar sin un token válido.

| **Operación**                                                                              | **SOCIO**                        | **INSTRUCTOR**                   | **COMISION**                     | **VISITANTE**  |
|--------------------------------------------------------------------------------------------|----------------------------------|----------------------------------|----------------------------------|----------------|
| Reservar, modificar y cancelar reservas                                                    | Solo las propias                 | No                               | No                               | No             |
| Consultar reservas                                                                         | Solo las propias                 | Todas                            | Todas                            | No             |
| Cerrar sesión (asistencia, horas y daños)                                                  | Sí, en su reserva                | Sí                               | No                               | No             |
| Reportar daños fuera de una sesión                                                         | No                               | Sí                               | No                               | No             |
| Otorgar habilitaciones, gestionar equipos y cargar el catálogo                             | No                               | Sí                               | No                               | No             |
| Gestionar socios (alta, modificación y baja como INACTIVO), cuotas, categorías y sanciones | No                               | No                               | Sí                               | No             |
| Consultar socios, habilitaciones, inasistencias y suspensiones                             | Solo los propios                 | Todos                            | Todos                            | No             |
| Consultar los daños de un equipo                                                           | No                               | Sí                               | Sí                               | No             |
| Consultar catálogo y equipos                                                               | Sí                               | Sí                               | Sí                               | No             |
| Crear noches públicas y asignar equipos                                                    | No                               | Sí                               | No                               | No             |
| Consultar noches públicas                                                                  | Sí                               | Sí                               | Sí                               | Sí             |
| Inscribirse en una noche y cancelar la inscripción                                         | Solo la propia (tiene VISITANTE) | Solo la propia (tiene VISITANTE) | Solo la propia (tiene VISITANTE) | Solo la propia |
| Pasar una noche a CHARLA a mano                                                            | No                               | Sí                               | No                               | No             |
| Consultar los inscriptos de una noche                                                      | No                               | Sí                               | Sí                               | No             |

La columna VISITANTE describe a un usuario que solo tiene ese rol. Los
permisos se controlan siempre por rol: inscribirse exige VISITANTE, y
los demás usuarios lo tienen además de su rol propio.

# 10. Componente común (JAR)

El JAR club-commons es un artefacto Maven independiente que contiene
solo lo que los tres microservicios necesitan de manera idéntica. Se
instala con mvn install en el repositorio local (.m2) y cada servicio lo
declara como dependencia en su pom.xml; no se copia código.

| **Qué va en el JAR**                                                                                                                                                              | **Por qué**                                                                            | **Quién lo usa**                                     |
|-----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|----------------------------------------------------------------------------------------|------------------------------------------------------|
| Formato de error estándar (ProblemDetail), excepciones base de negocio (regla violada, recurso no encontrado, conflicto, servicio no disponible) y el manejador global de errores | Todas las APIs responden los errores igual                                             | Los tres servicios                                   |
| Conversor de roles de Keycloak                                                                                                                                                    | Keycloak pone los roles en realm_access.roles y Spring Security no los lee por defecto | Los tres servicios                                   |
| Constantes de los roles                                                                                                                                                           | Evita escribir los nombres de rol a mano en cada servicio                              | Los tres servicios                                   |
| Value object FranjaHoraria con la lógica de solapamiento                                                                                                                          | Un turno y una suspensión son rangos de tiempo con las mismas operaciones              | ms-observaciones (turnos) y ms-socios (suspensiones) |

**Lo que deliberadamente no va en el JAR:**

- El cálculo astronómico y los clientes de Horizons y Open-Meteo: solo
  los usa ms-observaciones.

- Entidades y la categoría del socio: cada servicio mantiene su propio
  modelo; compartirlo los acoplaría y obligaría a recompilar todo ante
  un cambio.

- Reglas de negocio: pertenecen al servicio responsable de cada dato.

# 11. Patrones de diseño

Tres patrones están presentes en ms-observaciones y cada uno resuelve un
problema concreto del dominio: Adapter, Strategy y State.

## 1. Adapter (capa anticorrupción): integración con Horizons

- **Problema:** Horizons devuelve un JSON con la tabla de datos en texto
  plano, y ese formato no debe llegar al dominio.

- **Solución:** el dominio usa la interfaz ProveedorEfemerides. Su
  implementación HorizonsAdapter llama a la API, extrae el bloque entre
  \$\$SOE y \$\$EOE y lo convierte en objetos Posicion (instante,
  elevación, azimut, iluminación). Si el formato es inesperado, lanza
  ErrorRespuestaExterna.

- **Beneficio:** si cambia el formato o se reemplaza Horizons, solo
  cambia el adaptador. En los tests se sustituye por un falso.

## 2. Strategy: reglas de factibilidad

- **Problema:** qué reglas del cielo aplican depende de la categoría del
  objeto. R10 solo vale para cielo profundo y el umbral del Sol de R9
  cambia.

- **Solución:** la interfaz ReglaFactibilidad tiene el método
  evaluar(contexto), que devuelve OK, ADVERTENCIA o RECHAZO con el
  motivo. Hay una implementación por regla: AlturaMinima (R8),
  SolBajoHorizonte (R9), LunaFavorable (R10) y ClimaAceptable (R11). El
  EvaluadorFactibilidad recibe la lista de reglas según la categoría:
  CIELO_PROFUNDO usa las cuatro; BRILLANTE usa R8, R9 y R11.

- **Alternativa descartada:** un método grande con if por categoría y
  por regla, que crece con cada regla nueva.

## 3. State: ciclo de vida de la reserva

- **Problema:** lo que se puede hacer con una reserva depende de su
  estado (no se cancela una reserva finalizada ni se reasigna una
  cancelada).

- **Solución:** Reserva delega en un objeto de estado (la interfaz
  EstadoReservaState, con una clase por estado; el enum EstadoReserva
  solo guarda el valor en la base y en el JSON) y expone las operaciones
  confirmar, dejarCondicional, registrarEvaluacion, pasarAReacomodo,
  reasignar, cancelar, finalizar y finalizarAutomaticamente. Cada estado
  acepta solo sus transiciones; cualquier otra lanza la excepción de
  conflicto (409 TRANSICION_INVALIDA).

- **Por qué el equipo no lo usa:** el equipo tiene solo tres estados y
  pocas transiciones, por eso es un enum con validaciones. Aplicar el
  patrón ahí sería sobreingeniería.

Cualquier transición que no esté en esta tabla es inválida y responde
409. En particular, REACOMODO_PENDIENTE no se puede cerrar ni reasignar
a mano, y CANCELADA y FINALIZADA son estados finales.

| **Desde**                | **Hacia**                | **Cuándo**                                                                                                                 |
|--------------------------|--------------------------|----------------------------------------------------------------------------------------------------------------------------|
| (creación)               | CONFIRMADA o CONDICIONAL | Proceso A                                                                                                                  |
| CONFIRMADA o CONDICIONAL | CONFIRMADA o CONDICIONAL | Modificación por el socio (proceso A, pasos 2 a 7)                                                                         |
| CONDICIONAL              | CONFIRMADA               | La reevaluación completa la verificación del cielo y del clima y el turno cumple                                           |
| CONDICIONAL              | CANCELADA                | La reevaluación muestra que el cielo no lo permite (NO_VIABLE) o aplica R14 (CLIMA), sin penalidad                         |
| CONFIRMADA               | CANCELADA                | El clima no cumple dentro de las 24 h previas (R14), sin penalidad                                                         |
| CONFIRMADA o CONDICIONAL | REACOMODO_PENDIENTE      | El equipo deja de estar operativo (proceso C)                                                                              |
| REACOMODO_PENDIENTE      | CONFIRMADA o CONDICIONAL | Se reasigna a un equipo equivalente y vuelve al estado que tenía                                                           |
| REACOMODO_PENDIENTE      | CANCELADA                | No hay equipo equivalente, o llega el inicio del turno sin reasignar (EQUIPO_NO_DISPONIBLE, sin penalidad)                 |
| REACOMODO_PENDIENTE      | CANCELADA                | Cancela el socio, sin penalidad (R15)                                                                                      |
| CONFIRMADA o CONDICIONAL | CANCELADA                | Cancela el socio (R15)                                                                                                     |
| CONFIRMADA o CONDICIONAL | FINALIZADA               | Cierre de sesión (proceso C), o cierre automático 24 h después del turno sin cierre (proceso B), sin horas ni inasistencia |

# 12. Cumplimiento del enunciado

El dominio cubre todos los requisitos de la cátedra y suma complejidad
propia en reglas, procesos transversales y manejo de fallas.

| **Requisito de la cátedra**                                                 | **Cómo se cumple**                                                                                                                                     | **Sección** |
|-----------------------------------------------------------------------------|--------------------------------------------------------------------------------------------------------------------------------------------------------|-------------|
| Al menos 2 microservicios con responsabilidades coherentes, no CRUD sueltos | ms-socios, ms-equipamiento y ms-observaciones, cada uno con reglas y datos propios                                                                     | 3, 4, 5     |
| Colaboración real entre servicios                                           | Proceso A (ms-observaciones consulta a ms-socios y ms-equipamiento) y proceso C (ms-equipamiento avisa a ms-observaciones)                             | 6, 8        |
| API Gateway con Security Filter                                             | Spring Cloud Gateway que valida el JWT y enruta                                                                                                        | 9           |
| API pública externa realmente necesaria                                     | JPL Horizons (posición de astros) y Open-Meteo (clima), datos que no pueden ser propios                                                                | 7           |
| Qué pasa si la API externa falla o responde algo inesperado                 | Caché, reintentos, reservas CONDICIONALES con advertencia y excepción propia del adaptador                                                             | 8           |
| Keycloak, OIDC, JWT, Spring Security y roles                                | Roles SOCIO, INSTRUCTOR, COMISION, VISITANTE y SERVICIO; autorización por rol y por propiedad                                                          | 2, 9        |
| Trusted zone justificada                                                    | Solo el Gateway y Keycloak expuestos; rutas internas sin enrutar; los servicios igual exigen el JWT                                                    | 9           |
| JAR común usado por al menos 2 servicios                                    | club-commons, instalado en .m2 y usado por los tres servicios                                                                                          | 10          |
| Persistencia relacional con estrategia explicada                            | PostgreSQL con un esquema por servicio                                                                                                                 | 4           |
| APIs REST con validación y errores coherentes                               | 400 validación, 401/403 seguridad, 404 no existe, 409 estado o conflicto, 422 regla de negocio violada, 503 dependencia caída; todos con ProblemDetail | 8, 10       |
| Documentación OpenAPI/Swagger                                               | Cada servicio documenta su API real con springdoc                                                                                                      | –           |
| Docker Compose integral                                                     | PostgreSQL, Keycloak, Gateway y los tres servicios en una red interna                                                                                  | 3           |
| C1 y C2 con C4 Model                                                        | Los diagramas muestran lo que efectivamente se despliega                                                                                               | 3, 14       |
| Nivel de desafío                                                            | 20 reglas, 4 procesos (3 que cruzan servicios), lista de espera con promoción automática, 2 tareas programadas, resiliencia y 3 patrones de diseño     | 5 a 8, 11   |

# 13. Preguntas probables de defensa

Estas son las preguntas que más conviene que cada integrante pueda
responder con sus propias palabras. Las respuestas son el hilo, no un
texto para memorizar.

| **Pregunta**                                                       | **Respuesta corta**                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                         |
|--------------------------------------------------------------------|-----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| ¿Por qué tres servicios y no dos?                                  | Cada uno tiene reglas y datos propios (membresía, ciclo de vida del equipo, reservas y factibilidad). Con tres, la colaboración se ve en ambas direcciones (procesos A y C).                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                |
| ¿Por qué necesitan una API externa?                                | La posición de los planetas y el clima cambian, así que no pueden ser configuración propia. Los objetos de catálogo tienen coordenadas fijas y se calculan localmente, porque llamar a una API sería innecesario.                                                                                                                                                                                                                                                                                                                                                                                                                                                           |
| ¿Qué pasa si Horizons se cae?                                      | Se usa la caché; si no hay, la reserva queda CONDICIONAL con la advertencia CIELO_SIN_VERIFICAR y la reevaluación la verifica. Nunca se confirma sin verificar.                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                             |
| ¿Y si Open-Meteo se cae durante la reevaluación?                   | Se mantiene la última evaluación y se avisa al socio. Nunca se cancela por falta de datos.                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                  |
| ¿Por qué la categoría del socio no es un rol de Keycloak?          | No cambia qué puede hacer el socio sino cuántas reservas activas puede tener. Es un dato de negocio de ms-socios.                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                           |
| ¿Por qué no hay prioridades entre categorías?                      | Acotamos el alcance: con prioridades, una reserva confirmada podía perderse por otra, lo que sumaba un flujo de desplazamiento y alternativas. El orden de llegada es simple de explicar y de probar, y la categoría sigue importando por el cupo.                                                                                                                                                                                                                                                                                                                                                                                                                          |
| ¿Por qué la reevaluación es cada hora?                             | Una sola tarea cubre las reservas condicionales que entran en el alcance del pronóstico, el clima de las últimas 24 h y la red de seguridad del equipo. La caché de 1 hora evita llamar de más a Open-Meteo.                                                                                                                                                                                                                                                                                                                                                                                                                                                                |
| ¿Por qué el clima solo cancela en las últimas 24 h?                | El pronóstico a varios días todavía cambia. Antes de las 24 h solo se advierte; en las últimas 24 h el pronóstico es confiable y se cancela sin penalidad.                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                  |
| ¿Por qué la noche pública pasa a charla y no se reprograma?        | Reprogramar obliga a buscar otra fecha con equipos e instructores libres y a reacomodar a todos los inscriptos. Pasar a charla resuelve el caso con una sola transición y los visitantes no pierden la visita.                                                                                                                                                                                                                                                                                                                                                                                                                                                              |
| ¿Qué pasa si se rompe un equipo asignado a una noche pública?      | El cupo baja y los últimos inscriptos vuelven al principio de la lista de espera, en el mismo orden. Si alguien cancela, son los primeros en recuperar el lugar.                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                            |
| ¿Por qué esa caché para cada API?                                  | Las efemérides son determinísticas (la posición de Marte para una fecha nunca cambia), así que no vencen. El pronóstico se actualiza, así que dura 1 hora. Las dos viven en memoria porque, si se pierden, se vuelven a pedir.                                                                                                                                                                                                                                                                                                                                                                                                                                              |
| ¿Qué compartieron en el JAR y qué no?                              | Errores estándar, conversor de roles, constantes de roles y FranjaHoraria. No el cálculo astronómico (solo lo usa ms-observaciones) ni las entidades (acoplarían los servicios).                                                                                                                                                                                                                                                                                                                                                                                                                                                                                            |
| ¿Dónde termina la zona de confianza?                               | En la red interna de Docker: solo el Gateway y Keycloak se exponen y las rutas internas no se enrutan. Aun así, los servicios vuelven a validar el JWT.                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                     |
| ¿Por qué un esquema por servicio?                                  | Ningún servicio lee las tablas de otro, se consultan por API. Separar en bases distintas más adelante solo cambiaría la configuración.                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                      |
| ¿Cómo mantienen la consistencia cuando un equipo sale de servicio? | No hay transacción distribuida. Cada reserva se reasigna en su transacción local, el aviso se reintenta y repetir el proceso es seguro. La reevaluación es la red de seguridad.                                                                                                                                                                                                                                                                                                                                                                                                                                                                                             |
| ¿Por qué estos tres patrones?                                      | Adapter aísla el formato de Horizons, Strategy aplica las reglas según la categoría del objeto y State controla qué se puede hacer con una reserva en cada estado.                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                          |
| ¿Qué cambiaron durante el desarrollo y por qué?                    | R10 se aclaró para que aplique solo a cielo profundo y se evalúa el peor valor horario del turno. En la versión 2 simplificamos el alcance (ver el anexo): sin prioridades, el clima cancela sin penalidad en lugar de ofrecer reacomodo, un estado menos, una sola reevaluación horaria y noches públicas acotadas, que pasan a charla en lugar de reprogramarse. La versión 3 completó R17 en el proceso A y la 4 cerró casos que faltaban: la reasignación también respeta las noches, una reserva sin reasignar se cancela al llegar el turno, el cierre automático, la charla libera equipos y las reglas de inscripción. Sumar los cambios que surjan al implementar. |
| ¿Por qué un socio puede inscribirse en una noche pública?          | VISITANTE es el rol por defecto del realm, y Keycloak lo asigna a todo usuario nuevo. Separarlo exigiría un flujo de registro propio; aceptamos que cualquier persona con cuenta se inscriba porque el permiso se sigue controlando por rol.                                                                                                                                                                                                                                                                                                                                                                                                                                |
| ¿Qué pasa con una reserva que nadie cierra?                        | 24 h después del turno, la reevaluación la pasa a FINALIZADA con cierre automático, sin horas ni inasistencia: no se sanciona al socio por una omisión del cierre.                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                          |

# 14. Estado de la prueba técnica

La prueba técnica de las APIs está completada como prueba de concepto
(aplicación de consola independiente, compiló y ejecutó con BUILD
SUCCESS). Lo que sigue es integrarla en ms-observaciones y avanzar con
el esqueleto de infraestructura.

| **Dato de la prueba (Marte, 20/10/2026, 05:30 hora local = 08:30 UTC)**   | **Resultado**                                                                                                                                       |
|---------------------------------------------------------------------------|-----------------------------------------------------------------------------------------------------------------------------------------------------|
| JPL Horizons, Marte (499) desde las coordenadas de prueba de Buenos Aires | Azimut 40,06°, elevación 26,18°, iluminación 89,75%                                                                                                 |
| Open-Meteo, mismo horario                                                 | Nubosidad 1%, viento 9,9 km/h, humedad 87%                                                                                                          |
| Lectura con las reglas                                                    | R8 se cumple (más de 25°). La humedad de 87% es mayor a 85%, así que genera la advertencia RIESGO_ROCIO y no invalida. Falta verificar R9 (el Sol). |

**Pendiente de la prueba:**

- Integrar la consulta y el adaptador de Horizons en ms-observaciones.

- Repetir la consulta sobre un turno completo con muestras cada 30
  minutos y tomar la elevación mínima. Los 26,18° dejan solo 1,18° de
  margen sobre R8.

- Consultar el Sol (R9) y la Luna (R10) con las mismas llamadas.

- Probar una respuesta de Horizons sin \$\$SOE/\$\$EOE para validar el
  manejo de errores.

El orden de trabajo, el reparto entre las cuatro integrantes, los
contratos y el calendario están en el **Plan de trabajo colaborativo
(versión 2)**. Cuando haya cambios en el diseño durante la
implementación, actualizar el C2 para que muestre lo que realmente se
despliega y registrar la decisión en docs/decisiones/.

# Anexo: historial de cambios

## De la versión 1 a la 2

La versión 2 reduce el alcance sin dejar afuera ningún requisito de la
cátedra. Las reglas se renumeraron para que no queden huecos.

| **Versión 1**                                                                            | **Versión 2**                                                                                                                                                 | **Por qué**                                                    |
|------------------------------------------------------------------------------------------|---------------------------------------------------------------------------------------------------------------------------------------------------------------|----------------------------------------------------------------|
| Proceso D: un socio de mayor categoría desplaza a uno de menor (R15)                     | Se eliminó. Rige el orden de llegada (R17 nueva) y la letra D pasa a las noches públicas                                                                      | Era opcional y sumaba desplazamientos y alternativas           |
| Reacomodo por clima: se ofrecen alternativas y el socio acepta o rechaza (R14)           | El clima cancela sin penalidad en las últimas 24 h; antes solo advierte (R14 nueva)                                                                           | Elimina el cálculo de alternativas y su flujo de aceptación    |
| Estado PENDIENTE_VERIFICACION y su tarea de reintento                                    | Se unificó con CONDICIONAL más una advertencia                                                                                                                | Un estado y una tarea menos, con el mismo principio            |
| Reevaluación a las 24 h y a las 3 h                                                      | Una reevaluación por hora                                                                                                                                     | Una sola tarea cubre todos los casos                           |
| Cachés de efemérides y pronóstico en tablas                                              | Cachés en memoria (Spring Cache + Caffeine)                                                                                                                   | Menos tablas y código de acceso a datos                        |
| Parámetros del club definidos por la comisión                                            | Parámetros en application.yml                                                                                                                                 | Siguen siendo configurables, sin endpoints extra               |
| Noches públicas como extensión opcional, con reprogramación si el clima falla (R18, R19) | Proceso D dentro del alcance y acotado: si el clima falla pasa a charla; si se cae un equipo, los últimos inscriptos vuelven a la lista de espera (R18 a R20) | Suma un actor y la lista de espera sin el costo de reprogramar |
| Daño reportado aparte por el socio                                                       | El socio lo informa al cerrar la sesión                                                                                                                       | Un endpoint menos                                              |
| R16 y R17 (propiedad y equipo no operativo)                                              | Pasan a ser R15 y R16                                                                                                                                         | Renumeración                                                   |

## De la versión 2 a la 3

Corrige una omisión del proceso A. No cambia ninguna regla ni el
alcance.

| **Versión 2**                                                                                                | **Versión 3**                                                                                                      | **Por qué**                                                                            |
|--------------------------------------------------------------------------------------------------------------|--------------------------------------------------------------------------------------------------------------------|----------------------------------------------------------------------------------------|
| Proceso A, paso 2: solo se controlaba que el turno no se superponga con otra reserva activa del mismo equipo | También se controla que no se superponga con una noche pública programada que use ese equipo; si se superpone, 409 | R17 ya prohibía ese caso, pero el paso no lo mencionaba y podía quedar sin implementar |

## De la versión 3 a la 4

Cierra casos que el documento no resolvía y fija las decisiones que el
plan de trabajo tenía pendientes. No cambia el alcance ni la numeración
de las reglas.

| **Versión 3**                                                                                                                              | **Versión 4**                                                                                                                                              | **Por qué**                                           |
|--------------------------------------------------------------------------------------------------------------------------------------------|------------------------------------------------------------------------------------------------------------------------------------------------------------|-------------------------------------------------------|
| Proceso C, paso 6: el equipo equivalente debía estar libre de reservas                                                                     | También libre de noches públicas programadas (R17)                                                                                                         | La misma omisión que la v3 corrigió en el proceso A   |
| REACOMODO_PENDIENTE solo salía por reasignación o por falta de equivalente                                                                 | También se cancela sin penalidad si cancela el socio o si llega el turno sin reasignar (R15, R16)                                                          | Una reserva podía quedar trabada para siempre         |
| Si nadie cerraba la sesión, la reserva quedaba CONFIRMADA                                                                                  | Cierre automático 24 h después del turno, sin horas ni inasistencia (proceso B)                                                                            | Sin esto no había forma de terminar la reserva        |
| Una reserva CONDICIONAL al llegar el turno no estaba definida                                                                              | Se usa y se cierra normalmente (R12)                                                                                                                       | Evita que alguien la cancele por falta de datos       |
| La charla no decía qué pasaba con los equipos; quitar el último equipo dejaba cupo 0                                                       | En CHARLA los equipos quedan libres; quitar el último equipo pasa la noche a CHARLA (R19, R20)                                                             | Casos sin resolver                                    |
| Inscripción e instructores sin reglas de detalle                                                                                           | Una inscripción por noche, hasta el inicio; la noche no se modifica y el instructor puede pasarla a CHARLA; el instructor se guarda por sub y nombre (R18) | Cada integrante lo habría resuelto distinto           |
| Solo el visitante figuraba con rol VISITANTE                                                                                               | VISITANTE es el rol por defecto del realm y lo tienen todos (sección 9)                                                                                    | Así funciona Keycloak; se documenta como decisión     |
| La semana de R2 y el muestreo no estaban definidos                                                                                         | Semana de lunes a domingo en hora argentina; muestras cada 30 min con inicio y fin incluidos                                                               | Eran pendientes del plan                              |
| La cámara figuraba como equipo reservable sin aclarar                                                                                      | Se reserva montada en su telescopio y cuenta como un equipo                                                                                                | Evita reservas sin sentido físico                     |
| La sección 14 repetía el orden de trabajo                                                                                                  | Remite al plan de trabajo                                                                                                                                  | Una sola fuente para el orden y el reparto            |
| Modificación, ventanas de cierre y cancelación, fallas durante un cierre, recálculo de advertencias y elección del equivalente sin definir | Definidos en R13, R15, R17, procesos A a C, sección 8 y tabla de estados                                                                                   | Cada integrante lo habría resuelto distinto           |
| Una reserva CONDICIONAL podía confirmarse con el cielo sin verificar                                                                       | Solo pasa a CONFIRMADA si el cielo y el clima están verificados (proceso B)                                                                                | Respeta el principio de nunca confirmar sin verificar |
| Valores límite solo para elevación, nubosidad, humedad y anticipación                                                                      | También Sol, Luna, viento y la ventana de 24 h                                                                                                             | Tests iguales en las cuatro máquinas                  |
