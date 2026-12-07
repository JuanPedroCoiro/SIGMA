# SIGMA - CMMS para CIEMSA

Sistema de Gestión de Mantenimiento (CMMS) para CIEMSA.

## Tecnologías

- **Backend:** Java 25, Spring Boot 4, Flyway, PostgreSQL 18
- **Frontend:** React 19, TypeScript, Vite
- **Base de datos:** PostgreSQL 18 (Docker)
- **CI/CD:** GitHub Actions

## Requisitos previos

- Git
- Docker Desktop (incluye Docker Compose)
- Java 25 (Temurin)
- Node.js 24.x (ver `.nvmrc`) y npm 11.x

## Instalación y ejecución

Los comandos están escritos para PowerShell (Windows). En bash, `copy` es `cp` y `.\mvnw.cmd` es `./mvnw`.

### 1. Clonar el repositorio

```powershell
git clone git@github.com:JuanPedroCoiro/SIGMA.git
cd SIGMA
git switch develop
```

Sin clave SSH configurada, usar `https://github.com/JuanPedroCoiro/SIGMA.git`.

### 2. Variables de entorno

```powershell
copy docker\.env.example docker\.env
```

`docker/.env` no se sube a Git. Los valores de `.env.example` son solo para desarrollo local y coinciden con los valores por defecto de `backend/src/main/resources/application.properties`. Si se cambia el usuario o la clave en `.env`, hay que definir las mismas variables (`POSTGRES_DB`, `POSTGRES_USER`, `POSTGRES_PASSWORD`) al correr el backend.

### 3. Levantar PostgreSQL

```powershell
docker compose -f docker/docker-compose.yml up -d
docker compose -f docker/docker-compose.yml ps
```

`sigma-db` tiene que aparecer en estado `Up`.

### 4. Backend

```powershell
cd backend
.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=dev"
```

Al arrancar, Flyway aplica las migraciones de `src/main/resources/db/migration`. Con el perfil `dev` suma además los datos ficticios de `db/datos-prueba` (catálogos) y `db/datos-dev` (usuarios, cuadrillas e instalaciones). En PowerShell, las comillas alrededor de `-Dspring-boot.run.profiles=dev` son necesarias. El backend queda en `http://localhost:8080`.

#### Datos de desarrollo (perfil `dev`)

Todos los datos son ficticios y solo se cargan en el entorno local, nunca en el servidor ni en los tests. La contraseña de todos los usuarios es `SigmaDev2026`.

| Correo                     | Rol             | Cuadrilla           |
| -------------------------- | --------------- | ------------------- |
| `jefatura.dev@sigma.test`  | Jefatura        | —                   |
| `operador.dev@sigma.test`  | Operador        | —                   |
| `operador2.dev@sigma.test` | Operador        | —                   |
| `stock.dev@sigma.test`     | Encargado stock | —                   |
| `tecnico1.dev@sigma.test`  | Técnico         | Cuadrilla Dev Norte |
| `tecnico2.dev@sigma.test`  | Técnico         | Cuadrilla Dev Sur   |
| `tecnico3.dev@sigma.test`  | Técnico         | Cuadrilla Dev Este  |
| `tecnico4.dev@sigma.test`  | Técnico         | Cuadrilla Dev Este  |
| `tecnico5.dev@sigma.test`  | Técnico         | Cuadrilla Dev Oeste |
| `tecnico6.dev@sigma.test`  | Técnico         | Cuadrilla Dev Oeste |

Instalaciones `DEV-001` a `DEV-027`, repartidas por las rutas 1, 5, 8 y 9 y la Interbalnearia. Casos especiales para las pruebas: `DEV-006` está inactiva y `DEV-007` es del «Organismo Dev sin SLA», sin reglas de SLA. Los datos de catálogo están en `db/datos-dev/R__datos_desarrollo.sql`. Si ya existe un usuario, una cuadrilla o una instalación con el mismo correo, nombre o código, se deja como está.

**Escenario de la demo.** Al arrancar, si la base no tiene incidentes, el backend genera 31 incidentes con sus OTs, todos con fechas relativas a ese arranque:

- OTs vencidas (una ya asignada), por vencer, pendientes en plazo y asignadas a las cuatro cuadrillas para hoy y mañana (una reasignada).
- Una OT con «SLA sin definir», dos en pausa (por UTE y por materiales), una reanudada tras un tercero y dos anuladas.
- Una OT en proceso (Norte) y dos cerradas técnicamente con diagnóstico y solución: una en plazo (Este) y otra fuera de plazo (Norte), para validar u observar.
- Tres incidentes en espera de un tercero (UTE, Antel y Tigo), uno cerrado sin OT y uno cuya OT se generó al resolverse la espera.

Las acciones pasan por los servicios con el usuario que corresponde (operadores, Jefatura y técnicos), así la bitácora muestra quién hizo qué. Las instalaciones `DEV-001` a `DEV-006` quedan sin incidentes, para las pruebas funcionales. Lo genera `datosdemo/GeneradorDatosDemo`.

- **Desactivarlo:** `sigma.datos-demo.habilitado=false` en `application-dev.properties`. Fuera del perfil `dev` nunca se activa.
- **Regenerarlo** (por ejemplo, porque con los días las OTs por vencer quedaron vencidas): borrar la base y volver a arrancar.

  ```powershell
  docker compose -f docker/docker-compose.yml down -v
  docker compose -f docker/docker-compose.yml up -d
  cd backend
  .\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=dev"
  ```

### 5. Frontend (en otra terminal)

```powershell
cd frontend
npm ci
npm run dev
```

`npm ci` instala exactamente las versiones de `package-lock.json`. Se corre la primera vez y cada vez que cambie el lock. El frontend queda en `http://localhost:5173`.

### Probar la imagen de despliegue (opcional)

Es la misma imagen que va al servidor: el backend y el frontend en un solo contenedor, con el perfil `prod` y los catálogos de prueba. Usa su propia base, `sigma_app`, que no es la de desarrollo. La Jefatura inicial se crea con `SIGMA_JEFATURA_CORREO` y `SIGMA_JEFATURA_CONTRASENA` de `docker/.env`. Detalles en la guía de arquitectura, «Despliegue (#96)».

```powershell
docker exec sigma-db createdb -U sigma_user sigma_app
docker compose -f docker/docker-compose.yml --profile app up -d --build
docker logs -f sigma-app
```

`createdb` se corre una sola vez, con `sigma-db` levantado. La aplicación queda en `http://localhost:8081`. Para pararla sin tocar PostgreSQL: `docker compose -f docker/docker-compose.yml --profile app stop app`.

## Respaldo y restauración

Un respaldo tiene dos partes: la base (volumen `sigma_data`) y las fotos de incidentes y cierres (volumen `sigma_archivos`, donde apunta `SIGMA_ARCHIVOS` en el servidor). En la base solo se guarda la ubicación de cada foto: una sin la otra no sirve. En desarrollo, sin el backend en Docker, las fotos están en `~/.sigma/archivos`.

Los comandos usan el usuario y la base por defecto (`sigma_user`, `sigma_db`): si `docker/.env` define otros, usar esos. En PowerShell, los archivos binarios no se pasan con `>`, `<` ni `|`, porque Windows PowerShell los corrompe. El volcado se escribe dentro del contenedor y se copia con `docker cp`.

**Respaldar**, en este orden: primero la base y después las fotos. Así cada foto que figura en el volcado ya está guardada cuando se copian los archivos. Si queda alguna foto de más, sin su fila, no molesta.

```powershell
docker exec sigma-db pg_dump -U sigma_user -d sigma_db -Fc -f /tmp/sigma.dump
docker cp sigma-db:/tmp/sigma.dump .\sigma.dump
docker exec sigma-db rm /tmp/sigma.dump
docker run --rm -v sigma_archivos:/datos:ro -v "${PWD}:/respaldo" alpine:3.22 tar czf /respaldo/sigma-archivos.tar.gz -C /datos .
```

Quedan `sigma.dump` y `sigma-archivos.tar.gz` en la carpeta actual. Hay que guardarlos fuera del servidor.

**Restaurar**, con el backend detenido (nadie conectado a la base), desde la carpeta donde están los dos archivos:

1. Recrear la base y cargar el volcado:

   ```powershell
   docker exec sigma-db dropdb -U sigma_user --if-exists sigma_db
   docker exec sigma-db createdb -U sigma_user sigma_db
   docker cp .\sigma.dump sigma-db:/tmp/sigma.dump
   docker exec sigma-db pg_restore -U sigma_user -d sigma_db --no-owner --exit-on-error /tmp/sigma.dump
   docker exec sigma-db rm /tmp/sigma.dump
   ```

2. Vaciar el volumen de fotos y extraer el respaldo:

   ```powershell
   docker run --rm -v sigma_archivos:/datos -v "${PWD}:/respaldo" alpine:3.22 sh -c "find /datos -mindepth 1 -delete && tar xzf /respaldo/sigma-archivos.tar.gz -C /datos"
   ```

3. Levantar el backend. Flyway valida el esquema restaurado y aplica las migraciones que falten si el respaldo es de una versión anterior.

## Testing

### Backend

Requiere Docker abierto: los tests levantan un PostgreSQL temporal con Testcontainers.

```powershell
cd backend
.\mvnw.cmd verify
```

### Frontend

```powershell
cd frontend
npm run lint
npm run build
```

## Estructura del proyecto

```text
SIGMA/
├── .github/workflows/   # CI (GitHub Actions)
├── backend/             # Spring Boot + Flyway
├── frontend/            # React + Vite + TypeScript
├── docker/              # PostgreSQL 18 con Docker Compose
│   ├── docker-compose.yml
│   └── .env.example
├── Dockerfile           # Imagen de despliegue (backend + frontend)
├── .dockerignore
├── .editorconfig        # Formato común para todos los editores
├── .gitattributes       # Finales de línea (LF)
├── .nvmrc               # Versión de Node.js (24)
└── README.md
```

## Ramas y flujo de trabajo

- `main`: versión estable. Recibe `develop` al cierre de cada iteración (línea base).
- `develop`: rama de integración. Todo entra por Pull Request.
- `feature/HU-xx-descripcion`: una rama por historia de usuario.
- `<tipo>/<issue>-descripcion`: el resto de las tareas, con el mismo tipo que el commit (`fix/1-esqueleto`, `chore/3-claude-md`, `ci/...`, `docs/...`, `build/...`).

Todas las ramas se crean desde `develop`, y cada tarea arranca con un issue en GitHub.

```powershell
git switch develop
git pull
git switch -c feature/HU-01-login-basico
```

Los commits siguen [Conventional Commits](https://www.conventionalcommits.org/es/): `tipo(ámbito): descripción (#issue)`. En las historias de usuario el ámbito es la HU; en el resto, la parte del proyecto que se toca:

```powershell
git add .
git commit -m "feat(HU-01): implementar login con Spring Security (#12)"
git push -u origin feature/HU-01-login-basico
```

Otros ejemplos:

```text
fix(docker): corregir volumen de PostgreSQL 18 (#3)
docs(readme): actualizar pasos de instalación (#3)
ci: agregar build del frontend (#5)
```

Después se abre un Pull Request **hacia `develop`**, con el título en el mismo formato que los commits, y lo aprueba el otro integrante antes del merge.

- **Tareas → `develop`:** se mergean con **Squash and merge**, así cada PR entra como un solo commit con el título del PR. Como los PR no van a la rama por defecto, el issue se cierra a mano después del merge.
- **Cierre de iteración (`develop` → `main`):** por Pull Request con **Create a merge commit**, nunca con squash, para que las dos ramas no se separen. Después se marca con una etiqueta (`v0.1`, `v0.2`, ...).

Tipos más usados: `feat`, `fix`, `docs`, `test`, `refactor`, `chore`, `ci`, `build`.

## Convenciones

- Archivos en UTF-8 con finales LF (lo aplican `.editorconfig` y `.gitattributes`). Crear y editar archivos desde el editor, no con `echo ... >` en PowerShell: Windows PowerShell guarda en UTF-16.
- Java: Google Java Style. TypeScript/React: ESLint + Prettier.
- El repositorio es público: nunca subir datos reales de CIEMSA (planillas de instalaciones, IPs, ubicaciones, usuarios) ni credenciales. Solo datos de prueba.
- Base de datos: el esquema se maneja solo con migraciones Flyway (`V<n>__descripcion.sql`). Una migración ya aplicada no se edita: se agrega una nueva. Tablas en snake_case singular, PK `id_<entidad>`.

## Problemas frecuentes

- **Puerto 5432 ocupado:** cambiar `5432:5432` por `5433:5432` en `docker/docker-compose.yml` y el puerto de `spring.datasource.url` en `application.properties` (sin commitear ese cambio).
- **`password authentication failed`:** PostgreSQL toma usuario y clave solo la primera vez que crea el volumen. Si se cambiaron en `.env` después, recrear la base (borra los datos locales): `docker compose -f docker/docker-compose.yml down -v` y volver a levantarla.
- **El contenedor `sigma-db` arranca y se cierra:** PostgreSQL 18 espera el volumen en `/var/lib/postgresql` (no en `/var/lib/postgresql/data`). Revisar con `docker compose -f docker/docker-compose.yml logs`.
- **`npm ci` falla con `ERESOLVE`:** hay un conflicto de versiones en `package.json`. No usar `--force` ni `--legacy-peer-deps`: corregir las versiones y regenerar `package-lock.json`.
- **Un archivo se ve con `NUL` o caracteres raros:** está guardado en UTF-16. Reabrirlo con esa codificación y guardarlo como UTF-8.
- **`Detected applied migration not resolved locally: catalogos prueba`:** la base local se levantó alguna vez con el perfil `dev` y ahora se arrancó sin él. Arrancar siempre con `"-Dspring-boot.run.profiles=dev"` en local.

## Integrantes

- Juan Pedro Coiro
- Rafael Ferrando

## Licencia

Proyecto académico - Universidad ORT Uruguay.
