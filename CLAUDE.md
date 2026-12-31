# SIGMA: instrucciones para Claude Code

CMMS (sistema de gestión de mantenimiento) para CIEMSA. Proyecto final de Universidad ORT (AP-ATI), equipo de dos: Juan Pedro Coiro y Rafael Ferrando.

El anteproyecto entregado es la fuente de verdad: nombres del dominio (Fig. 7), estados de la OT (Fig. 18), módulos (Fig. 19) y convenciones (1.13.1.6.1). Si algo choca con el anteproyecto o con este archivo, preguntar antes de seguir.

La guía de arquitectura (`docs/guia-arquitectura.md`) desarrolla en detalle lo que este archivo resume: capas, patrones y el ejemplo «Registrar incidente», que es la plantilla para las demás funcionalidades. Leerla antes de crear un módulo nuevo.

## Stack

- **Backend:** Java 25, Spring Boot 4, Spring Data JPA (Hibernate), Spring Security, Flyway, PostgreSQL 18. Paquete base `com.ciemsa.sigma`.
- **Frontend:** React 19, TypeScript, Vite, React Router, axios, Leaflet.
- **Tests:** JUnit + Testcontainers (`postgres:18`).
- **Entorno:** Windows + PowerShell, Docker Desktop. CI en GitHub Actions (Ubuntu).

## Comandos

En PowerShell (en el CI se usan los equivalentes de Linux):

- Base de datos: `docker compose -f docker/docker-compose.yml up -d`
- Backend: `cd backend; .\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=dev"` (el perfil `dev` suma los datos ficticios de `db/datos-prueba`)
- Formato del backend: `.\mvnw.cmd spotless:apply` (corrige) y `.\mvnw.cmd spotless:check` (verifica, como el CI)
- Tests y build del backend: `.\mvnw.cmd verify` (necesita Docker abierto por Testcontainers)
- Frontend: `cd frontend; npm ci; npm run dev`
- Formato del frontend: `npm run format` (corrige) y `npm run format:check` (verifica, como el CI)
- Lint, tests y build del frontend: `npm run lint`, `npm test` (Vitest) y `npm run build`

Antes de dar una tarea por terminada, correr lo mismo que el CI: `mvnw spotless:check verify` si se tocó el backend, y `npm run format:check` + `npm run lint` + `npm test` + `npm run build` si se tocó el frontend.

## Arquitectura del backend

Monolito modular, con un paquete por módulo bajo `com.ciemsa.sigma`:

- `activos`: Instalacion, Equipo
- `ot`: Incidente, OrdenTrabajo, Reprogramacion, Adjunto, Organismo, CategoriaFalla, ReglaSLA
- `reclamos`: Reclamo, MensajeReclamo, FotoReclamo (RF-31, RF-32); canales de mensajería (`CanalMensajeria`: Telegram y simulado) y `MensajeRecibido` (#183); conversación guiada, modelo de IA (`ModeloIA`: Anthropic y simulado) y `UsoModeloIa` (#184); propuesta de categoría e instalación (#185)
- `planificacion`
- `inventario`: Material, MovimientoStock
- `pendientes`
- `auditoria`: RegistroAuditoria
- `administracion`: Usuario, Cuadrilla, importación
- `shared`: seguridad, archivos, tareas, errores, BaseEntity

Estructura según el módulo (completa donde hay reglas, mínima donde hay altas y consultas):

- `ot` y `reclamos`: cuatro capas `api` / `application` / `domain` / `infrastructure`, con los repositorios Spring Data en `infrastructure`.
- Módulos livianos (`activos`, `inventario`, `auditoria`, `administracion`): controller + servicio + entidad JPA + repositorio + DTO (records). Sin `infrastructure`.
- Solo consultas (`pendientes`, `planificacion`): servicio + controller con consultas de lectura que devuelven DTO.
- Fuera de `ot` y `reclamos`, `infrastructure` solo para adaptadores reales (`AlmacenArchivos`, `LectorPlanilla`).
- Un solo modelo: las entidades JPA son el dominio.
- Entre módulos: llamar al servicio del otro módulo o publicar eventos de Spring en la misma transacción. Referenciar por id al escribir; joins al leer.
- Los paquetes se crean cuando una historia los necesita, no antes.

Reglas del núcleo:

- `EstadoOT` es un enum con comportamiento (patrón State): `PENDIENTE`, `ASIGNADA`, `EN_PROCESO`, `EN_PAUSA`, `CERRADA_TECNICA`, `VALIDADA`, `ANULADA`. Al reanudar, una OT en pausa vuelve al estado anterior a la pausa. Una transición inválida lanza `TransicionInvalidaException`. El vencimiento del SLA es una condición derivada, no un estado.
- `EstadoReclamo` sigue el mismo patrón: `EN_CONVERSACION`, `POR_REVISAR`, `CONVERTIDO`, `DESCARTADO`, `ABANDONADO`. Una transición inválida lanza `TransicionReclamoInvalidaException`. La recepción es la única acción de la bitácora sin usuario.
- El vencimiento se calcula con `ReglaSLA.calcularVencimiento`: las reglas son datos. No hardcodear organismos (por ejemplo, MTOP).
- Inyectar `Clock` en lugar de llamar a `LocalDateTime.now()`. Usar las interfaces `UsuarioActual`, `AlmacenArchivos` y `LectorPlanilla`.
- El cierre de una OT es idempotente.
- Bitácora (HU-12, `auditoria`): cada acción crítica publica un evento con `idUsuario` y `ocurridoEn`, y `BitacoraListener` lo mapea a un `RegistroAuditoria` en la misma transacción. Para auditar una acción nueva: publicar su evento y mapearlo en el listener. Nunca contraseñas ni hashes en los valores.
- Canales de mensajería (#183): cada canal es un adaptador de `CanalMensajeria`, elegido por `CanalReclamo`. Los mensajes se procesan fuera del pedido, en un solo hilo (`ProcesadorMensajes`), y le llegan a la conversación por `ConversacionService`. Nunca una transacción abierta mientras se llama al canal o al modelo de IA. Los repetidos se descartan por `(canal, id_externo)` en `mensaje_recibido`.
- Conversación (#184): el backend decide qué falta y qué preguntar (`Reclamo.avanzar`); el modelo de IA solo interpreta texto y completa datos que faltan. Nunca decide un paso, devuelve ids ni confirma: lo que menciona se busca en la base. Sin modelo (`sigma.ia.proveedor=ninguno`) todo funciona con preguntas fijas.
- Modelo de IA (#184): cada proveedor es un adaptador de `ModeloIA`, y se llama solo por `ClienteModelo`, que controla el tope de gasto, corta por tiempo y deja la duración en el log. Quien lo usa (`InterpreteMensajes`, `PropuestaReclamoService`) tapa antes los datos personales y valida después la respuesta. `uso_modelo_ia` guarda cantidades, nunca textos.
- Propuesta de la IA (#185): al confirmar el reclamo, después del commit y en el hilo de los canales, el modelo elige entre las categorías activas y las instalaciones candidatas; solo se acepta un valor que estaba en lo que se mandó. Es una sugerencia: nunca se aplica sola. Se guarda con `ReclamoRepository.guardarPropuesta`, solo si sigue `POR_REVISAR` y sin subir `version`, para no darle un 409 al Operador; por eso `Reclamo` no lleva `@DynamicUpdate`.
- La lógica de negocio va en servicios y entidades, nunca en los controllers.

## Frontend

- Todas las llamadas al backend usan el cliente HTTP compartido `cliente` de `frontend/src/shared/api/cliente.ts` (axios con `baseURL` `/api/v1`). No crear otras instancias de axios ni usar `fetch` directo.

## API

- REST bajo `/api/v1`, con recursos en plural y kebab-case (`/api/v1/ordenes`, `/api/v1/mis-ots/pendientes-sin-asignar`). Las acciones son subrecursos con `POST` (`/api/v1/ordenes/{id}/asignar`).
- Errores con `ProblemDetail`.
- Listados paginados con `?page&size&sort`, respuesta `PageResponse<T>`, 20 por defecto y máximo 100. Los catálogos chicos no se paginan.
- Seguridad: Spring Security con sesión por cookie + CSRF. La única ruta sin sesión ni CSRF es el webhook de Telegram (`POST /api/v1/canales/telegram/webhook`), que se autentica con el header secreto.

## Base de datos

- El esquema se maneja solo con Flyway, en `backend/src/main/resources/db/migration/V<n>__descripcion.sql`. Hibernate está en `ddl-auto=validate`: nunca crea ni modifica tablas.
- Una migración que ya está en `develop` no se edita: se agrega una nueva.
- Datos ficticios (catálogos de prueba) en `db/datos-prueba/R__*.sql`: migraciones repetibles e idempotentes que solo se aplican con el perfil `dev` y en los tests. En `db/migration` van solo datos reales (por ejemplo, el organismo MTOP).
- Tablas en snake_case, singular y en español (`orden_trabajo`). PK `id_<entidad>`. FK con el nombre de la entidad referenciada (`id_instalacion`).
- Todas las tablas llevan `creado_en`, `modificado_en` y `version` (BaseEntity). `version` es INTEGER en la base e `Integer` en Java, y se usa para el bloqueo optimista. Única excepción: `registro_auditoria` (bitácora), que solo admite inserciones (un trigger rechaza UPDATE y DELETE).
- Los maestros no se borran: se desactivan con un booleano `activo` o `activa`, concordando con el nombre de la tabla como en el MER (`usuario.activo`, `instalacion.activa`, `categoria_falla.activa`).
- Fechas: `TIMESTAMPTZ` en la base e `Instant` en Java. Nunca `TIMESTAMP` ni `LocalDateTime`: el servidor corre en UTC y las fechas (y los vencimientos de SLA) quedarían corridas 3 horas. La hora de Montevideo se aplica solo al mostrar.
- Correo: columna `correo` (es el usuario de acceso, CU-13a), siempre en minúsculas (lo exige un CHECK). Normalizar con `toLowerCase(Locale.ROOT)` antes de guardar y en el login.
- Restricciones con nombre explícito: `uq_<tabla>_<columna>`, `ck_<tabla>_<regla>`, `ix_<tabla>_<columna>`.
- Valores cerrados (rol, prioridad, estados) con un CHECK en la base y un enum en Java guardado como texto (`@Enumerated(EnumType.STRING)`).
- Los códigos visibles (`INC-nnnn`, `OT-nnnn`) se generan con secuencias.

## Estilo

- Java: Google Java Style (2 espacios). Los nombres del dominio van en español, como en el anteproyecto.
- TypeScript/React: ESLint + Prettier.
- Archivos en UTF-8 con finales LF. Nunca crear archivos con `echo ... >` en PowerShell: guarda en UTF-16.

## Git

- Ramas: `main` (línea base de cada iteración), `develop` (integración) y `<tipo>/<issue>-descripcion` para todo lo demás, con el número de issue como pide el plan de SCM (1.13.1.7.2). En las historias se agrega el código de la HU: `feature/19-hu-01-login-backend`. Tipos: `feature/` (funcionalidades), `fix/` (correcciones), `chore/` (base técnica y configuración, `chore/22-modelo-datos`) y `docs/` (documentación, `docs/15-guia-arquitectura`). Siempre se crean desde `develop` y el PR va hacia `develop`.
- Commits y títulos de PR con Conventional Commits, usando la HU o el área como ámbito y el issue al final: `feat(HU-01): implementar login (#12)`, `fix(docker): corregir volumen (#3)`.
- Merge: las tareas entran a `develop` con squash (un commit por PR). El pase de `develop` a `main` al cierre de cada iteración es con merge commit, nunca squash, y se marca con una etiqueta de versión semántica por iteración (`v0.1.0` al cierre de la iteración 1, 1.13.1.7.2).
- No hacer commit, push ni merge si no lo pide quien está trabajando.

## Qué evitar

- Agregar dependencias sin consultarlo antes.
- `ddl-auto=update` o `create`, y SQL fuera de las migraciones.
- Credenciales en el código: van en `docker/.env`, que no se sube al repo.
- Datos reales de CIEMSA en el repo (planillas de instalaciones, IPs, ubicaciones, usuarios): el repositorio es público. Solo datos de prueba.
- El token de Telegram o la URL de su API (que lleva el token) en un log o en una respuesta. En los logs, tampoco el texto de un mensaje ni el nombre, el teléfono o el id del chat de la persona.
- Keycloak u otro proveedor de identidad externo (descartado en el anteproyecto).
