# Cómo trabajamos

Acuerdos del equipo para el repositorio, resumidos de la sección 6 de `docs/plan-v2.md`. Si algo de acá contradice al plan, manda el plan.

## Ramas protegidas

- `main` y `develop` están protegidas: nadie hace push directo, tampoco la dueña del repositorio.
- Todo entra a `develop` por Merge Request revisado.
- `main` solo recibe `develop` en cada hito estable (Hito 1, 2, 3 y entrega final), con un tag (`hito-1`, `entrega-final`).
- Los MR se fusionan con *Merge commit*, **sin squash**, para conservar los commits de cada una, y borran la rama de origen.

## Configuración inicial (una vez por computadora)

```bash
# El email tiene que ser el mismo del perfil de GitLab: si no coincide, los commits no se te atribuyen.
git config --global user.name "Nombre Apellido"
git config --global user.email "su-mail@frc.utn.edu.ar"
git config --global pull.rebase false        # pull = fetch + merge
git config --global init.defaultBranch main

# Clonar por HTTPS: GitLab pide usuario y un Personal Access Token
# con permisos read_repository y write_repository.
git clone <url-del-repositorio>
cd tpi-backend-2026-club-astronomico
git switch develop
cp .env.example .env                         # y completar las contraseñas
```

## Ramas de trabajo

Formato: `<tipo>/<integrante>-<tema>`, con tipo `feature`, `fix`, `docs`, `test` o `chore`. Ejemplo: `feature/b-equipos-evento-pendiente`.

Cada rama corresponde a un MR y dura como máximo tres o cuatro días de trabajo.

## Flujo diario

```bash
# 1. Traer lo último de develop
git switch develop
git pull origin develop

# 2. Crear la rama de la tarea...
git switch -c feature/x-tema
#    ...o volver a una rama existente y traerle lo nuevo de develop
git switch feature/x-tema
git fetch origin
git merge origin/develop

# 3. Programar una funcionalidad acotada (una regla, un endpoint, un test)

# 4. Correr las pruebas del proyecto que tocaste
cd ms-socios && ./mvnw test && cd ..         # en PowerShell: .\mvnw.cmd test
./scripts/build-all.sh                       # si tocaste club-commons

# 5. Revisar antes de confirmar
git status
git diff
git add ms-socios/src                        # solo lo que corresponde, nunca "git add ." a ciegas
git diff --staged

# 6. Commit (formato abajo)
git commit -m "feat(socios): endpoint interno de elegibilidad con R1 y R3"

# 7. Subir la rama
git push -u origin feature/x-tema            # la primera vez
git push                                     # las siguientes

# 8. Abrir el MR: origen = tu rama, destino = develop. Mientras esté incompleto, como Draft.

# 9. Si hay conflictos: se resuelven en tu rama, nunca en develop
git fetch origin
git merge origin/develop
git add <archivo-resuelto>
git commit
./mvnw test                                  # probar ANTES de subir
git push

# 10. Después de que se fusiona el MR
git switch develop
git pull origin develop
git branch -d feature/x-tema
```

Para actualizar ramas se usa merge y no rebase: el rebase obliga a hacer `push --force`.

## Dueñas de archivos y conflictos

Cada archivo compartido tiene una sola dueña (plan, sección 2.6). Si necesitás cambiar algo ajeno, pedí el cambio en el MR de la dueña, o abrí un MR mínimo con la dueña como revisora.

| Zona | Dueña | Regla |
|---|---|---|
| `pom.xml` de cada proyecto | Dueña del proyecto (ms-observaciones: D) | Después de la Fase 1, cambios de una línea avisados en el canal del equipo |
| `club-commons` | B (pom, `error/`, `tiempo/`) y A (`seguridad/`) | Solo se agregan cosas. Nunca se cambia una firma pública sin acuerdo. Cada cambio sube la versión y las cuatro corren `build-all.sh` |
| Configuración del Gateway | C | Las seis rutas quedan definidas en la Fase 1 |
| `docker-compose.yml` | B | Los cambios de variables van por MR con B como revisora |
| `realm-club.json` | A | No se edita a mano ni se mezcla: se cambia en la consola de Keycloak y A reexporta con `kc.sh export` |
| `application.yml` de ms-observaciones | D, y un archivo por área | Cada una edita solo su archivo (`reservas.yml`, `factibilidad.yml`, `clientes.yml`, `noches.yml`) |
| Script de Postgres | B | Se escribe una vez en la Fase 1 |
| `docs/contratos/` | Proveedora del servicio | Un cambio de contrato es un MR con la consumidora como revisora obligatoria y actualiza el Anexo A del plan |
| `docs/reglas-del-equipo.md` | D | Cualquier cambio se acuerda entre las cuatro |
| `README.md` | D | Las demás escriben en `docs/integrantes/<x>/` y D enlaza |
| `docs/decisiones/` | Todas | Un archivo por decisión: dos personas nunca editan el mismo |
| `.env` | Nadie lo sube | Solo `.env.example`, sin valores reales |

Cuando dos ramas tocaron el mismo archivo:

1. No elegir "Accept Current" o "Accept Incoming" para todo el archivo: leer cada bloque y entender qué quería hacer cada versión.
2. Si el bloque es de otra persona, preguntarle antes de decidir.
3. En un `pom.xml`, quedarse con las dependencias de ambos lados y revisar que no haya una repetida con dos versiones.
4. En el JSON del realm no se resuelven conflictos: se descarta y A reexporta.
5. Después de resolver, compilar y correr los tests de los proyectos afectados antes del push.

## Secretos

Nunca se suben contraseñas, tokens, el secreto real de `club-servicio` ni archivos `.env`. Las colecciones de prueba usan variables (`{{token}}`).

Si un secreto llega a subirse, borrarlo en otro commit no alcanza: hay que regenerarlo y avisar al equipo.

## Commits

Formato: `tipo(alcance): qué hace`, en español y en presente.

- **Tipos:** `feat`, `fix`, `test`, `docs`, `refactor`, `chore`, `build`, `ci`.
- **Alcances:** `commons`, `gateway`, `keycloak`, `infra`, `socios`, `equipamiento`, `obs-reserva`, `obs-factibilidad`, `obs-noches`, `obs-cierre`, `obs-reevaluacion`.

Ejemplos: `build(commons): ProblemDetail y excepciones base` · `feat(obs-reserva): validación de anticipación y duración (R13)`.

- Cada una commitea desde su computadora y con su email de GitLab. Nunca una commitea el trabajo de otra.
- Un commit es una idea que compila y cuyos tests pasan. No se commitea "avance" ni se parten cambios para inflar el contador.
- Si programan en pareja, quien escribe hace el commit y agrega al final `Co-authored-by: Nombre <email>`.
- Si un asistente de IA ayudó, el commit lo hace igual la integrante, que tiene que poder explicarlo línea por línea. No se agregan líneas de autoría de herramientas.

## Merge Requests

- El MR usa la plantilla `.gitlab/merge_request_templates/Default.md` y completa su checklist.
- Un MR sin su documento en `docs/integrantes/<x>/` actualizado no se aprueba (plan, sección 7).
- **Revisiones en anillo:** D revisa a A, A revisa a B, B revisa a C y C revisa a D.

La revisora:

1. Trae la rama y la prueba en su máquina: `git fetch origin`, `git switch feature/...`, `./mvnw test`.
2. Lee la documentación del MR y deja al menos una pregunta de "por qué", que sirve de ensayo para el oral.
3. Si el MR toca commons, algún `pom.xml` o el compose, corre `build-all.sh` y `docker compose up` antes de aprobar.
4. Fusiona solo si `develop` sigue compilando y los tests del proyecto pasan.
