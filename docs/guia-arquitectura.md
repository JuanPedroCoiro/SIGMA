# Guía de arquitectura y convenciones — SIGMA

> Copia en Markdown de la guía de trabajo (versión del 18/10/2026). Si cambia una regla, se actualiza este archivo por PR.

## Propósito y principios

SIGMA es un monolito modular en capas: siete módulos de dominio, los de la Fig. 19 del anteproyecto, y dentro de cada uno cuatro capas que se comunican con reglas fijas, verificadas con tests. Esta guía es la referencia para que los dos escribamos el código igual desde el sprint 1. Detalla para el código los estándares que el anteproyecto fija en 1.13.1.6.1.

Principios:

1. **El anteproyecto manda.** Los nombres del dominio salen de la Fig. 7, los estados de la Fig. 18, los módulos de la Fig. 19 y las convenciones de 1.13.1.6.1. Si la guía choca con el anteproyecto, se corrige la guía. Si hace falta cambiar algo del anteproyecto, se registra como cambio en el capítulo 2, con su justificación.
2. **Consistencia antes que perfección.** Una forma de hacer cada cosa, aplicada en todos los módulos. Si hay dudas, se copia la estructura del ejemplo «Registrar incidente» de esta guía.
3. **Abstracción solo donde hay variación real.** Interfaces y patrones cuando resuelven un problema concreto (dos implementaciones, reglas que cambian, estados), no por costumbre.
4. **El dominio no depende de la infraestructura.** Las reglas de negocio (estados de la OT, vencimientos, stock) no conocen HTTP, JSON ni detalles de la base.
5. **Las reglas se verifican solas.** Lo que se puede chequear con una herramienta (capas, formato, migraciones) se chequea en la integración continua, no en la revisión manual.
6. **Escalable = fácil de cambiar.** Que sumar un organismo, un módulo o cambiar el almacenamiento de fotos no obligue a tocar el resto. No implica microservicios.

Capacidad de referencia: 2 integrantes × 17 h/semana (498 horas-persona en total), MVP en diciembre. Toda regla de esta guía tiene que pagar su costo en horas.

## Vista general

Un solo backend desplegable con los siete módulos de dominio de la Fig. 19 del anteproyecto; cada módulo tiene las mismas cuatro capas. El frontend es una SPA que habla con el backend por REST, con la sesión en una cookie, y toma las teselas del mapa de OpenStreetMap (plano) y de Esri World Imagery (satélite, PoC #48).

Las cuatro capas completas son como queda `ot`. Los módulos livianos usan solo una parte (ver «Backend: paquetes»).

Las flechas de la izquierda marcan quién depende de quién: `api` usa `application`, `application` usa `domain` (y los repositorios de `infrastructure` de su propio módulo), e `infrastructure` implementa lo que `domain` define. Entre módulos, la comunicación es por servicio o por evento, como `IncidenteRegistrado` hacia auditoría. Seguridad, archivos, tareas programadas (que marcan las OTs vencidas) y manejo de errores son servicios transversales en `shared/`.

## Backend: paquetes y reglas de dependencia

El código se organiza primero por módulo y después por capa. Los módulos son los siete de la Fig. 19 del anteproyecto, que a su vez siguen los módulos de requerimientos de 1.8, más `reclamos`, que se sumó en el sprint 5 con RF-31 y RF-32 (Anexo I). Todos tienen las mismas cuatro capas, aunque alguna quede casi vacía.

```text
com.ciemsa.sigma
├── SigmaApplication.java
├── shared/                 # transversal, sin lógica de negocio
│   ├── api/                # GlobalExceptionHandler, PageResponse
│   ├── domain/             # BaseEntity, DomainException, eventos base
│   ├── seguridad/          # Spring Security: sesión, hash, roles, UsuarioActual
│   ├── archivos/           # AlmacenArchivos y sus adaptadores
│   └── configuracion/      # Clock, zona horaria, tareas programadas (TareasConfig)
├── ot/                     # Módulo 2 (núcleo): estructura COMPLETA
│   ├── api/                # IncidenteController, OrdenTrabajoController, DTOs
│   ├── application/        # IncidenteService, OrdenTrabajoService
│   ├── domain/             # Incidente, OrdenTrabajo, EstadoOT, ReglaSLA, eventos
│   └── infrastructure/     # repositorios Spring Data y adaptadores
├── reclamos/               # Módulo 8: reclamos por mensajería, estructura COMPLETA
│   ├── api/                # ReclamoController, CanalSimuladoController, WebhookTelegramController
│   ├── application/        # AbandonoReclamosService, RecepcionMensajesService, ProcesadorMensajes
│   ├── domain/             # Reclamo, EstadoReclamo, MensajeReclamo, FotoReclamo, eventos;
│   │                       # CanalMensajeria (puerto), MensajeEntrante, MensajeRecibido
│   └── infrastructure/     # repositorios Spring Data; telegram/ y simulado/ (adaptadores del canal)
├── inventario/             # Módulo 4: estructura LIVIANA (ejemplo)
│   ├── MaterialController.java
│   ├── MaterialService.java
│   ├── Material.java       # entidad JPA
│   ├── MaterialRepository.java
│   └── dto/                # records de request/response
├── activos/                # Módulo 1: instalaciones, equipos, ficha, mapa (liviano)
├── planificacion/          # Módulo 3: servicio + controller (sin entidades)
├── pendientes/             # Módulo 5: consultas de lectura con joins + controller
├── auditoria/              # Módulo 6: bitácora (liviano + listener de eventos)
└── administracion/         # Módulo 7: usuarios, cuadrillas (liviano) + importación
```

Cada paquete se crea cuando una historia lo necesita, no todos de entrada.

| Módulo (Fig. 19) | Paquete | Entidades propias (Fig. 7) | RF |
| --- | --- | --- | --- |
| 1 Activos | `activos` | Instalacion, Equipo | RF-1 a RF-3 |
| 2 Incidentes y OTs | `ot` | Incidente, OrdenTrabajo, Reprogramacion, Adjunto, Organismo, CategoriaFalla, ReglaSLA | RF-4 a RF-7, RF-22, RF-30 |
| 3 Planificación | `planificacion` | Ninguna: opera sobre las OTs por el servicio de `ot` | RF-8 a RF-10 |
| 4 Inventario | `inventario` | Material, MovimientoStock | RF-11 a RF-15 |
| 5 Pendientes y reportes | `pendientes` | Ninguna: consultas sobre `ot` | RF-16 a RF-19 |
| 6 Auditoría | `auditoria` | RegistroAuditoria | RF-21 |
| 7 Administración | `administracion` | Usuario, Cuadrilla | RF-23 a RF-29 (RF-20 está en shared/seguridad) |
| 8 Reclamos por mensajería | `reclamos` | Reclamo, MensajeReclamo, FotoReclamo | RF-31, RF-32 (Anexo I) |

Las pantallas de alta y edición de instalaciones y equipos (RF-24 a RF-26) están en `administracion`, como en la Fig. 19, pero las entidades son de `activos` y se modifican por su servicio. Los catálogos que usa el cálculo del vencimiento (Organismo, CategoriaFalla, ReglaSLA) quedan en `ot` porque en el MVP se cargan por script y solo los usa ese módulo.

`reclamos` tiene las cuatro capas, como `ot`, porque tiene reglas propias: estados con patrón State (`EstadoReclamo`), la conversación y la propuesta de la IA. Está separado de `ot` para aislar el canal y la IA: un reclamo no es un incidente hasta que el Operador lo convierte, y la conversión pasa por el servicio de `ot` (#187). Cada módulo programa sus propias tareas en su `application`; `TareasConfig` solo las habilita.

| Capa | Contiene | Puede usar | No puede usar |
| --- | --- | --- | --- |
| `api` | Controllers REST, DTOs de request/response, mappers | `application` del mismo módulo | `infrastructure`, entidades fuera del mapper |
| `application` | Servicios de caso de uso, `@Transactional`, permisos por rol | `domain`, repositorios, servicios `application` de otros módulos | Clases de `api` (DTOs HTTP) |
| `domain` | Entidades, value objects, enums, reglas, eventos, interfaces de puertos | Solo `domain` y `shared.domain` | Spring Web, repositorios, otros módulos salvo por id |
| `infrastructure` | Repositorios Spring Data, almacenamiento de archivos, clientes externos | `domain` | `api`, `application` |

Reglas entre módulos:

- Un módulo usa a otro **solo a través de su servicio `application`**, nunca de su repositorio ni de sus entidades.
- Las relaciones entre entidades de distintos módulos se guardan **por id** (`idInstalacion`, `idCuadrilla`), no con `@ManyToOne` a la entidad del otro módulo. En la base sí hay clave foránea. Esto vale para escribir; para leer, las pantallas que cruzan módulos (pendientes, ficha con historial, mapa) usan consultas con joins que devuelven un DTO.
- Los efectos secundarios entre módulos (bitácora, descuento de stock al cerrar) van por **eventos de dominio**, dentro de la misma transacción, como pide el anteproyecto para el registro de incidentes y el cierre (Anexo A.2).
- **`ot` y `administracion` se usan en los dos sentidos, y se acepta (#61).** `ot` le pide a `administracion` la cuadrilla del técnico y las cuadrillas activas (`UsuarioService`, `CuadrillaService`: acceso a la OT, asignar, tomar), y `administracion` le pide a `ot` cuántas OTs abiertas tiene una cuadrilla, para avisar al desactivar un técnico o al cambiarse de cuadrilla (`OrdenTrabajoConsultaService`), y los organismos al importar instalaciones (`OrganismoService`). Son llamadas entre servicios `application`, como pide la primera regla, y el ciclo es entre paquetes, no entre beans: la aplicación arranca sin referencias circulares. Cortarlo obligaría a una interfaz o un evento solo para leer un dato. Cuando se sume ArchUnit o Spring Modulith, la regla de ciclos entre módulos tiene que exceptuar este par.

**Estructura según el módulo.** La tabla de capas aplica completa solo donde hay reglas de negocio que proteger. La regla: **estructura completa donde hay reglas, mínima donde hay altas y consultas.**

| Tipo de módulo | Cuáles | Estructura |
| --- | --- | --- |
| Con reglas | `ot` (State de la OT, cálculo del SLA) | Las 4 capas, con los repositorios en `infrastructure` |
| Liviano | `activos`, `inventario`, `auditoria`, `administracion` (salvo la importación) | Controller + servicio + entidad + repositorio de Spring Data + DTO como `record` |
| Solo consultas | `pendientes`, `planificacion` | Servicio + controller, con consultas de lectura que devuelven DTO |

Un solo modelo: las entidades llevan anotaciones JPA. Separar modelo de dominio y de persistencia duplicaría clases sin beneficio a esta escala. En los módulos livianos el repositorio va junto a la entidad, sin paquete infrastructure; fuera de ot, solo los adaptadores reales (`AlmacenArchivos`, `LectorPlanilla`) son los únicos que justifican `infrastructure`.

## Cuándo usar interfaces

Se crea una interfaz cuando hay, o puede haber pronto, más de una implementación, o cuando el dominio necesita algo de la infraestructura sin depender de ella. Para un servicio con una sola implementación, no.

| Caso | ¿Interfaz? | Motivo |
| --- | --- | --- |
| Almacenamiento de fotos (`AlmacenArchivos`) | Sí | Disco local en desarrollo, almacenamiento de objetos en la nube (1.11.1). Es el «adaptador de archivos» de la Fig. 19 |
| Usuario actual (`UsuarioActual`) | Sí | Aísla Spring Security: los servicios piden el usuario y su rol sin depender del framework |
| Lector de planillas (`LectorPlanilla`) | Sí | La importación de instalaciones (RF-29) acepta XLSX y CSV con la misma salida |
| Canal de mensajería (`CanalMensajeria`) | Sí | Telegram y el simulado hoy, WhatsApp después (RNF-12): la conversación no sabe por dónde llegó el mensaje. El adaptador se elige por `CanalReclamo` |
| Modelo de IA (`ModeloIA`) | Sí | Anthropic y simulado: la conversación y la propuesta no saben cuál es ni si hay uno. Se elige por propiedad (`sigma.ia.proveedor`) |
| Fecha y hora actual | Ya existe | Se inyecta `java.time.Clock` para probar vencimientos con fechas fijas |
| Cálculo del vencimiento | No | Lo resuelve `ReglaSLA` con datos de la base (RNF-9): un organismo nuevo es una fila, no código |
| Notificaciones | No | El anteproyecto no tiene notificaciones: la OT aparece en «Mis OTs» y las alertas se ven en pantalla |
| Repositorios | Ya lo son | Spring Data genera la implementación |
| `IncidenteService`, `OrdenTrabajoService`, etc. | No | Una sola implementación; se prueban con Mockito igual |
| Mappers | No | MapStruct genera la clase |

`AlmacenArchivos` vive en `shared/archivos` y `LectorPlanilla` en `administracion`; sus implementaciones van en `infrastructure` y se eligen por perfil de Spring (`@Profile("dev")`, `@Profile("prod")`). Los adaptadores de `CanalMensajeria` van en `reclamos/infrastructure/telegram` y `/simulado`, y se prenden por propiedad, no por perfil (ver «Canales de mensajería»).

## Patrones de diseño aplicados

Se usan nueve patrones, cada uno en un lugar concreto del dominio y la mayoría vistos en Diseño de Aplicaciones (la comparación está en el capítulo 2). No hace falta usarlos todos: se aplican cuando el código los pide. Un patrón nuevo se anota en la tabla de decisiones de «Qué evitar».

| Patrón | Dónde | Qué resuelve |
| --- | --- | --- |
| **Fachada (una por módulo)** | Servicio `application` de cada módulo | Punto de entrada único a cada módulo: la API y los demás módulos solo hablan con él |
| **Experto (GRASP)** | Entidades de `domain` | Cada regla vive en la clase que tiene los datos: `OrdenTrabajo` decide qué se puede hacer con ella, `ReglaSLA` calcula el vencimiento |
| **State** | `EstadoOT`: cada estado define qué operaciones admite | Las transiciones de la Fig. 18 quedan en un único punto, como pide el Anexo A.5 |
| **Reglas como datos** | `ReglaSLA.calcularVencimiento` | Un organismo o un plazo nuevo es una fila en la base, no código (RNF-9) |
| **Repository** | `*Repository` en `infrastructure` | Acceso a datos con Spring Data; consultas complejas con `@Query` o Specifications |
| **Observer (eventos de dominio)** | `IncidenteRegistrado`, `OrdenTrabajoCerrada`... | Bitácora, descuento de stock y alertas sin acoplar módulos, en la misma transacción |
| **Operación idempotente** | Cierre técnico | Cada envío lleva un identificador de operación; un reintento no duplica el cierre ni el descuento (R8) |
| **Adapter** | `AlmacenArchivos` | El almacenamiento de fotos es reemplazable (Fig. 19) |
| **DTO + Mapper** | `api` de cada módulo, MapStruct | Las entidades nunca salen por HTTP; el contrato de la API es estable |

**State.** Es el mismo patrón que en el obligatorio de DA (una clase por estado), escrito como enum: cada constante de `EstadoOT` es un estado y sobreescribe solo las operaciones que admite; el resto lanza `TransicionInvalidaException` (400, `/errores/transicion-invalida`). Los estados son `PENDIENTE`, `ASIGNADA`, `EN_PROCESO`, `EN_PAUSA`, `CERRADA_TECNICA`, `VALIDADA` y `ANULADA`. Al ser un enum, se guarda en la base como texto (`@Enumerated(EnumType.STRING)`) sin conversiones.

| Operación | Desde | Hacia |
| --- | --- | --- |
| `asignar` (Jefatura) | Pendiente | Asignada |
| `tomar` (Técnico, para su cuadrilla y con la fecha de hoy) | Pendiente | Asignada |
| `asignar` (reasignar) | Asignada | Asignada |
| `liberar` (borra la cuadrilla y la fecha; conserva la hora de inicio) | Asignada, En proceso | Pendiente |
| `iniciar` | Asignada | En proceso |
| `pausar` | Pendiente, Asignada, En proceso | En pausa (guarda el estado anterior) |
| `reanudar` | En pausa | El estado anterior a la pausa |
| `cerrarTecnicamente` | En proceso | Cerrada técnica |
| `validar` (Jefatura; guarda `validada_en`) | Cerrada técnica | Validada |
| `observar` (Jefatura, con motivo) | Cerrada técnica | Asignada, a la misma cuadrilla |
| `anular` | Pendiente, Asignada, o En pausa si antes estaba Pendiente o Asignada | Anulada |

La pausa reemplaza a la suspensión de CU-3 3a (antes «volver a Asignada»): la OT queda En pausa con su motivo (`pausa_ot`) y al reanudar vuelve a donde estaba. Una OT que ya empezó no se anula, ni siquiera desde la pausa.

`tomar` es una operación aparte y no reutiliza `asignar`: desde Asignada, `asignar` reasigna, y un segundo técnico que toma al mismo tiempo le quitaría la OT al primero. Con la fila bloqueada, el segundo la encuentra Asignada y recibe 400. Qué cuadrilla tuvo la OT y cuándo queda en sus tramos (`tramo_cuadrilla_ot`), que se ven en el detalle.

Validar u observar (HU-09, CU-5). El cumplimiento del SLA no se guarda: `OrdenTrabajo.cerradaEnPlazo()` lo calcula con la fecha del cierre técnico (`cerrada_en`), no con la de validación, y cerrar justo en el límite cumple. Cuenta el último cierre: si la Jefatura observa una OT cerrada en plazo y la cuadrilla la vuelve a cerrar después del límite, queda fuera de plazo, porque el cierre observado no resolvió la falla (#116). Al observar, la OT vuelve a la misma cuadrilla con el motivo; la OT guarda solo la última observación (`motivo_observacion`, `observada_en`), que la cuadrilla ve en «Mis OTs», y el historial queda en la bitácora (`OBSERVACION`). Si al último cierre le falta la foto Antes o la Después (3a), validar responde 409 `/errores/fotos-faltantes` con `momentosFaltantes`: es una advertencia, y la Jefatura valida igual reenviando con `aceptarSinFotos: true`. Las fotos de un cierre anterior a la última observación no cuentan, porque ese cierre se rechazó. El detalle trae `fotosFaltantes` para advertir antes de apretar «Validar». Una OT observada se puede liberar (HU-20) como cualquier asignada: la observación sigue con la OT y la ve la cuadrilla que la tome (#116).

```java
// ot/domain/EstadoOT.java (extracto): cada estado sabe qué operaciones admite (Fig. 18)
public enum EstadoOT {
  PENDIENTE {
    @Override
    void asignar(OrdenTrabajo ot, Long idCuadrilla, LocalDate fechaEjecucion, Instant ahora) {
      ot.registrarAsignacion(idCuadrilla, fechaEjecucion); // asignar o tomar
      ot.cambiarEstado(ASIGNADA, ahora);
    }
    // ... pausar y anular
  },
  EN_PAUSA {
    @Override
    void reanudar(OrdenTrabajo ot, Instant ahora) {
      EstadoOT anterior = ot.getEstadoAnteriorPausa();
      ot.cerrarPausa();
      ot.cambiarEstado(anterior, ahora);
    }
    // ... anular solo si antes estaba Pendiente o Asignada
  },
  // ... ASIGNADA, EN_PROCESO, CERRADA_TECNICA, VALIDADA, ANULADA

  // Por defecto ninguna operación está permitida: cada estado habilita solo las suyas
  void iniciar(OrdenTrabajo ot, Instant ahora) {
    throw new TransicionInvalidaException(this, "iniciar");
  }
  // ... igual para las demás operaciones
}
```

`OrdenTrabajo` delega en su estado, y solo `EstadoOT` puede cambiarlo (los métodos `registrar...` y `cambiarEstado` son de paquete). Los servicios nunca hacen `ot.setEstado(...)`. Cada operación recibe `Instant ahora`, que el servicio saca del `Clock`: el dominio nunca llama a `now()`.

Cada cambio de estado queda como evento pendiente en la OT (`OrdenGenerada`, `EstadoOrdenCambiado` con el estado anterior y el nuevo). Después de guardar, el servicio los publica: `ot.extraerEventos().forEach(eventos::publishEvent)`. Así ningún servicio puede olvidarse de armar el evento.

```java
// ot/domain/OrdenTrabajo.java (extracto)
public void asignar(Long idCuadrilla, LocalDate fechaEjecucion, Instant ahora) {
  estado.asignar(this, idCuadrilla, fechaEjecucion, ahora);
}
public void pausar(Instant ahora) { estado.pausar(this, ahora); }
// ... liberar, iniciar, reanudar, cerrarTecnicamente, validar, observar y anular, igual

void cambiarEstado(EstadoOT nuevo, Instant ahora) {
  cambiosPendientes.add(new CambioPendiente(estado, nuevo, ahora));
  this.estado = nuevo;
}
```

Una OT nace `PENDIENTE` (desde un incidente o como preventiva) o `EN_PROCESO` (intervención no planificada, CU-21). El vencimiento no es un estado: lo calcula `estaVencida(ahora)` (tiene fecha límite, sigue abierta y ya la pasó). Las preventivas no tienen fecha límite. El incidente tiene su propio estado (`ABIERTO`, `EN_ESPERA_TERCERO`, `CON_OT`, `CERRADO_SIN_OT`); el anteproyecto define «En espera de tercero», y los otros nombres son propuestos.

```java
// ot/domain/ReglaSLA.java (extracto)
// Fecha límite de la OT. Confirmar con CIEMSA si el contrato la mide
// con las horas de resolución (supuesto actual) o con las de respuesta.
public Instant calcularVencimiento(Instant inicioSla) {
  return inicioSla.plus(Duration.ofHours(horasResolucion));
}
```

Sin regla para el organismo de la instalación y la prioridad, la OT queda con fecha límite `null` («SLA sin definir»).

La comparación con el obligatorio de Diseño de Aplicaciones (qué patrones se reutilizan y cuáles no) está en el capítulo 2 del informe, sección 2.2.3.

## Ejemplo completo: Registrar incidente

«Registrar incidente» (CU-1, HU-03, sprint 2) es la plantilla para el resto de las funcionalidades: recorre las cuatro capas, consulta otro módulo por su servicio, aplica reglas del dominio y publica un evento. Es también como nace una OT correctiva según el anteproyecto. Los nombres siguen la Fig. 7 y la Fig. 20; se ajustan cuando se cierre el modelo en el sprint 1.

`BaseEntity` es un `@MappedSuperclass` con `creadoEn`, `modificadoEn` y `version`. Cada entidad declara su propia clave con el nombre `id_<entidad>` (1.13.1.6.1).

**1. API: request, response y controller**

```java
// ot/api/RegistrarIncidenteRequest.java
public record RegistrarIncidenteRequest(
    @NotNull Long idInstalacion,
    Long idEquipo,                                // opcional
    @NotNull OrigenIncidente origen,              // RECLAMO_ORGANISMO o MONITOREO
    @NotNull Long idCategoriaFalla,
    @NotNull Prioridad prioridad,                 // la propone la categoría y el actor la confirma (RN-01)
    @NotBlank @Size(max = 2000) String descripcion,
    @Valid FallaDeTercero fallaDeTercero) {}      // solo en el flujo 4b

public record FallaDeTercero(@NotBlank String tercero, @NotBlank String causa) {}

// ot/api/IncidenteResponse.java
public record IncidenteResponse(
    String numero,                  // INC-nnnn
    EstadoIncidente estado,
    String numeroOrdenTrabajo,      // OT-nnnn; null si queda en espera de tercero
    LocalDateTime fechaLimiteSla,   // null = «SLA sin definir»
    LocalDateTime fechaReporte) {}

// ot/api/IncidenteController.java
@RestController
@RequestMapping("/api/v1/incidentes")
@RequiredArgsConstructor
class IncidenteController {
    private final IncidenteService incidenteService;
    private final IncidenteMapper mapper;

    @PostMapping
    @PreAuthorize("hasAnyRole('OPERADOR','JEFATURA')")
    ResponseEntity<IncidenteResponse> registrar(@Valid @RequestBody RegistrarIncidenteRequest req) {
        Incidente incidente = incidenteService.registrar(mapper.toCommand(req));
        return ResponseEntity
            .created(URI.create("/api/v1/incidentes/" + incidente.getId()))
            .body(mapper.toResponse(incidente));
    }
}
```

**2. Application: el caso de uso**

```java
// ot/application/IncidenteService.java
@Service
@RequiredArgsConstructor
@Transactional   // incidente, OT y bitácora en una única transacción (CU-1, paso 9)
public class IncidenteService {
    private final IncidenteRepository incidenteRepository;
    private final OrdenTrabajoRepository ordenTrabajoRepository;
    private final ReglaSlaRepository reglaSlaRepository;
    private final InstalacionService instalacionService;   // módulo activos, por su servicio
    private final UsuarioActual usuarioActual;
    private final Clock clock;
    private final ApplicationEventPublisher eventos;

    public Incidente registrar(RegistrarIncidenteCommand cmd) {
        // 3a: lanza NoEncontradoException si no existe o está inactiva
        InstalacionResumen instalacion = instalacionService.obtenerActiva(cmd.idInstalacion());
        LocalDateTime ahora = LocalDateTime.now(clock);
        // paso 7 (RF-5, Etapa 2): verificar duplicados

        Incidente incidente = Incidente.registrar(cmd.idInstalacion(), cmd.idEquipo(), cmd.origen(),
            cmd.idCategoriaFalla(), cmd.prioridad(), cmd.descripcion(), usuarioActual.id(), ahora);
        if (cmd.fallaDeTercero() != null) {                                   // 4b: sin OT ni SLA
            incidente.ponerEnEsperaDeTercero(cmd.fallaDeTercero().tercero(), cmd.fallaDeTercero().causa());
        }
        incidenteRepository.save(incidente);

        if (!incidente.estaEnEsperaDeTercero()) {
            LocalDateTime fechaLimite = reglaSlaRepository
                .findByIdOrganismoAndPrioridad(instalacion.idOrganismo(), cmd.prioridad())
                .map(regla -> regla.calcularVencimiento(ahora))
                .orElse(null);                                                  // 8a: «SLA sin definir»
            ordenTrabajoRepository.save(OrdenTrabajo.correctiva(incidente, fechaLimite));
        }

        eventos.publishEvent(new IncidenteRegistrado(incidente.getId(), usuarioActual.id(), ahora));
        return incidente;
    }
}
```

`InstalacionResumen` es un record que devuelve el servicio de `activos`: los módulos se pasan records, no entidades.

**3. Domain: la entidad protege sus reglas**

```java
// ot/domain/OrdenTrabajo.java
@Entity
@Table(name = "orden_trabajo")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class OrdenTrabajo extends BaseEntity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_orden_trabajo") private Long id;
    @Generated(event = EventType.INSERT)
    @Column(insertable = false, updatable = false) private String numero;   // OT-nnnn, lo asigna la base
    @Enumerated(EnumType.STRING) private TipoOT tipo;                       // CORRECTIVA, PREVENTIVA
    @Enumerated(EnumType.STRING) private EstadoOT estado;
    @OneToOne @JoinColumn(name = "id_incidente") private Incidente incidente;  // mismo módulo
    @Column(name = "id_instalacion") private Long idInstalacion;            // otro módulo: por id
    @Column(name = "id_cuadrilla") private Long idCuadrilla;
    private LocalDate fechaProgramada;
    private LocalDateTime fechaLimiteSla;                                   // null = «SLA sin definir»

    public static OrdenTrabajo correctiva(Incidente incidente, LocalDateTime fechaLimiteSla) {
        OrdenTrabajo ot = new OrdenTrabajo();
        ot.tipo = TipoOT.CORRECTIVA;
        ot.estado = EstadoOT.PENDIENTE;
        ot.incidente = incidente;
        ot.idInstalacion = incidente.getIdInstalacion();
        ot.fechaLimiteSla = fechaLimiteSla;
        return ot;
    }

    // Operaciones de la Fig. 7: delegan en el estado (patrón State)
    public void asignar(Long idCuadrilla, LocalDate fecha) { estado.asignar(this, idCuadrilla, fecha); }

    // Solo las usa EstadoOT
    void registrarAsignacion(Long idCuadrilla, LocalDate fecha) {
        this.idCuadrilla = idCuadrilla;
        this.fechaProgramada = fecha;
    }

    void cambiarEstado(EstadoOT nuevo) { this.estado = nuevo; }
}
```

El estado del incidente es otro enum, `EstadoIncidente`: `EN_ESPERA_TERCERO` viene del anteproyecto; `CON_OT` y `CERRADO_SIN_OT` son nombres propuestos.

**4. Infrastructure: repositorios y migración**

```java
// ot/infrastructure/OrdenTrabajoRepository.java
public interface OrdenTrabajoRepository extends JpaRepository<OrdenTrabajo, Long>,
                                                JpaSpecificationExecutor<OrdenTrabajo> {
    List<OrdenTrabajo> findByIdCuadrillaAndEstadoIn(Long idCuadrilla, Collection<EstadoOT> estados);
}

// ot/infrastructure/ReglaSlaRepository.java
public interface ReglaSlaRepository extends JpaRepository<ReglaSLA, Long> {
    Optional<ReglaSLA> findByIdOrganismoAndPrioridad(Long idOrganismo, Prioridad prioridad);
}
```

```sql
-- src/main/resources/db/migration/V6__crear_incidente_y_orden_trabajo.sql (extracto)
CREATE SEQUENCE seq_orden_trabajo_numero;

CREATE TABLE orden_trabajo (
    id_orden_trabajo      BIGINT GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY,
    numero                VARCHAR(20)  NOT NULL      -- OT-0001; desde 10000 sin recortar
                          DEFAULT formatear_numero('OT-', nextval('seq_orden_trabajo_numero')),
    tipo                  VARCHAR(20)  NOT NULL,
    estado                VARCHAR(20)  NOT NULL,
    id_incidente          BIGINT       REFERENCES incidente (id_incidente),   -- las preventivas no tienen
    id_instalacion        BIGINT       NOT NULL REFERENCES instalacion (id_instalacion),
    id_cuadrilla          BIGINT       REFERENCES cuadrilla (id_cuadrilla),
    fecha_ejecucion       DATE,
    inicio_sla            TIMESTAMPTZ,
    fecha_limite          TIMESTAMPTZ,                                        -- NULL = SLA sin definir
    estado_anterior_pausa VARCHAR(20),
    motivo_anulacion      VARCHAR(500),
    creado_en             TIMESTAMPTZ  NOT NULL DEFAULT now(),
    modificado_en         TIMESTAMPTZ  NOT NULL DEFAULT now(),
    version               INTEGER      NOT NULL DEFAULT 0,
    CONSTRAINT ck_orden_trabajo_pausa
        CHECK ((estado = 'EN_PAUSA') = (estado_anterior_pausa IS NOT NULL)),
    CONSTRAINT ck_orden_trabajo_preventiva_sin_limite
        CHECK (tipo <> 'PREVENTIVA' OR fecha_limite IS NULL)
    -- ... y los CHECK de tipo, estado, anulación y cuadrilla
);
CREATE INDEX ix_orden_trabajo_estado_fecha_limite ON orden_trabajo (estado, fecha_limite);
```

**5. Efecto secundario por evento (otro módulo)**

```java
// auditoria/BitacoraListener.java
@Component
@RequiredArgsConstructor
class BitacoraListener {
    private final AuditoriaService auditoria;

    @EventListener   // sincrónico: corre dentro de la transacción de la acción
    public void on(IncidenteRegistrado e) {
        auditoria.registrar(INCIDENTE, e.idIncidente(), REGISTRO, e.idUsuario(), e.ocurridoEn(), null, null);
    }
}
```

La bitácora (`registro_auditoria`, HU-12) se graba en la misma transacción que la acción: `AuditoriaService.registrar` es `Propagation.MANDATORY`, así que un evento publicado sin transacción falla en lugar de perderse (con `@TransactionalEventListener(BEFORE_COMMIT)`, Spring lo descartaría sin avisar). Si la acción vuelve atrás, el registro también; si el registro falla, falla la acción. **Para auditar una acción nueva:** publicar su evento con quién (`idUsuario`) y cuándo (`ocurridoEn`, del `Clock`) y mapearlo en `BitacoraListener`; si la acción es nueva, sumarla a `AccionAuditada` y al CHECK de la tabla con una migración. Nunca poner contraseñas ni hashes en los valores, ni textos libres que puedan traer datos personales, como el nombre de un archivo. Subir fotos a un incidente es acción crítica (#127): cada subida deja `FOTOS_AGREGADAS` con la cantidad y los ids de las fotos, también la que sigue al registro, porque el frontend sube las fotos en un pedido aparte. La tabla no lleva `BaseEntity` (solo se inserta) y un trigger rechaza UPDATE, DELETE y TRUNCATE.

**6. Tests mínimos de la funcionalidad**

- [ ] Unitario de dominio: `EstadoOT` rechaza las transiciones que no están en la Fig. 18 (sin Spring).
- [ ] Unitario de `ReglaSLA`: vencimiento por prioridad (RN-02).
- [ ] Unitario de `IncidenteService` con Mockito: falla de tercero sin OT (4b), OT sin fecha límite cuando no hay regla (8a), instalación inactiva (3a) y publicación de `IncidenteRegistrado`.
- [ ] Integración con `@SpringBootTest` y Testcontainers (PostgreSQL): 201 con datos válidos, 400 con datos inválidos, 403 con rol Técnico, e incidente, OT y bitácora en la misma transacción.

## Convenciones

**Idioma:** el dominio va en español, con los nombres de la Fig. 7 (`OrdenTrabajo`, `ReglaSLA`, `asignar`, `cerrarTecnicamente`); los términos técnicos quedan en inglés (`Controller`, `Service`, `Repository`, `Request`, `Response`). Sin tildes ni ñ en el código.

**Estilo:** Google Java Style Guide para Java, aplicado con Spotless y google-java-format, y Airbnb JavaScript Style Guide para React, con ESLint y Prettier, como fija 1.13.1.6.1.

**Nombres**

| Elemento | Convención | Ejemplo |
| --- | --- | --- |
| Controller | `<Entidad>Controller` | `IncidenteController`, `OrdenTrabajoController` |
| Servicio de caso de uso | `<Entidad>Service` | `IncidenteService` |
| Repositorio | `<Entidad>Repository` | `OrdenTrabajoRepository` |
| DTO de entrada | `<Accion><Entidad>Request` | `RegistrarIncidenteRequest` |
| DTO de salida | `<Entidad>Response` | `OrdenTrabajoResponse`, `OrdenTrabajoResumenResponse` |
| Comando de aplicación | `<Accion><Entidad>Command` | `CerrarOrdenTrabajoCommand` |
| Evento | Entidad + participio pasado | `IncidenteRegistrado`, `OrdenTrabajoCerrada` |
| Excepción de negocio | `<Problema>Exception` | `TransicionInvalidaException` |
| Tabla y columna | snake\_case en singular | `orden_trabajo.fecha_limite_sla` |
| Clave primaria | `id_<entidad>` | `id_orden_trabajo` |
| Clave foránea | `id_<entidad referida>` | `id_instalacion` |
| Migración Flyway | `V<n>__<verbo>_<objeto>.sql` | `V6__crear_incidente_y_orden_trabajo.sql` |
| Número visible para el usuario | `INC-nnnn`, `OT-nnnn` | `OT-0315` |

**API REST**

- Prefijo `/api/v1` y recursos en plural, como fija 1.13.1.6.1: `/incidentes`, `/ordenes`, `/instalaciones`, `/materiales`, `/movimientos-stock`.
- Las acciones de negocio que cambian el estado son subrecursos con POST: `POST /ordenes/{id}/iniciar`, `/ordenes/{id}/pausar`, `/ordenes/{id}/cerrar` (cierre técnico, con `idOperacion` para la idempotencia), `/ordenes/{id}/anular`, `/ordenes/{id}/tomar`, `/ordenes/{id}/liberar`, `/ordenes/{id}/validar` y `/ordenes/{id}/observar`. Cada grupo de acciones tiene su controller (`PausaOtController`, `TomaOtController`, `ValidacionOtController`...), y el detalle, `GET /ordenes/{id}`, el suyo: `OrdenTrabajoController` (#127). La bandeja del técnico es `GET /mis-ots`, y las pendientes que puede tomar, `GET /mis-ots/pendientes-sin-asignar`. Las OTs que esperan la validación de la Jefatura, `GET /pendientes/por-validar`. Su cuadrilla es `GET /mi-cuadrilla` (la actual, cuántas OTs dejaría de ver y las activas), y se cambia con `POST /mi-cuadrilla/cambiar` (HU-20); los recursos `mi-`/`mis-` actúan siempre sobre el usuario en sesión.
- Desactivar un usuario (`POST /usuarios/{id}/desactivar`, CU-13d) responde 200 con `{ cuadrilla, otsAbiertas, tecnicosActivos }`: si es un técnico, cuántas OTs asignadas, en proceso o en pausa tiene su cuadrilla y cuántos técnicos activos le quedan, para que la Jefatura reasigne o sume uno (3a, #61); para los demás roles, `null` y ceros. Activar un usuario y desactivar una cuadrilla responden 204.
- Códigos: 200 lectura, 201 creación con `Location`, 204 sin cuerpo, 400 validación, 401 sin sesión, 403 rol, 404 no existe, 409 conflicto de estado o de versión, o una advertencia que hay que confirmar (fotos que faltan al validar).
- **Listados paginados desde la primera pantalla** (decidido el 17/10): `?page=0&size=20&sort=fechaLimiteSla,asc`; respuesta `PageResponse<T>` con `content`, `page`, `size`, `totalElements`. Tamaño por defecto 20 y máximo 100 (`spring.data.web.pageable.max-page-size=100`). Los filtros van como parámetros (`?estado=ASIGNADA&idCuadrilla=3`).
  - **Se paginan:** OT, incidentes, instalaciones, movimientos de stock, auditoría y usuarios, es decir, todo lo que crece con el uso.
  - **No se paginan:** los catálogos chicos (organismos, categorías de falla, reglas de SLA, cuadrillas), que se devuelven como lista completa para los desplegables.
  - **El mapa no se pagina:** devuelve todas las instalaciones con solo id, coordenadas y estado, y el frontend las agrupa con Leaflet.markercluster.
  - **Por qué:** la base no tiene que leer, ni la red transferir, miles de filas que nadie mira; el tiempo de respuesta no depende de cuántas OT haya. Con 1.000 instalaciones pueden ser 2.000 a 3.000 OT por mes.
  - **Índices** en la migración de cada tabla paginada, sobre los campos de filtro y orden (por ejemplo, `orden_trabajo(estado, fecha_limite_sla)`).
  - **Frontend:** un componente de tabla con paginación y un hook `usePaginado` reutilizables, para no repetir la lógica en cada listado.
- Fechas en ISO 8601; zona `America/Montevideo` configurada en el backend.
- Sesión con cookie de Spring Security (Fig. 19) y protección CSRF en los pedidos que modifican datos.
- Documentación automática con springdoc-openapi (`/swagger-ui`). El frontend no inventa endpoints que no estén ahí.

**Errores**: un solo `GlobalExceptionHandler` (`@RestControllerAdvice`) que devuelve `ProblemDetail` (RFC 9457) con `type`, `title`, `status`, `detail` y, en validaciones, la lista de campos. Los servicios lanzan excepciones de negocio; nunca devuelven `null` ni códigos de error.

**Base de datos**: todo cambio de esquema por Flyway, nunca `ddl-auto=update`. Una migración aplicada no se edita: se agrega otra. Las tablas que se editan llevan `creado_en`, `modificado_en` y `version` (bloqueo optimista, para que dos usuarios no pisen la misma OT). Los registros maestros se desactivan, no se borran (1.13.1.6.1), y la bitácora solo admite inserciones (RF-21). Los datos ficticios de desarrollo van en `db/datos-prueba` como migraciones repetibles (`R__`), sin número de versión, y esa ubicación solo se activa con el perfil `dev` y en los tests: nunca se aplican en el servidor.

**Tests**

| Tipo | Herramienta | Qué cubre |
| --- | --- | --- |
| Unitario de dominio | JUnit 5 + AssertJ | Reglas y transiciones, sin Spring |
| Unitario de servicio | JUnit 5 + Mockito | Orquestación del caso de uso |
| Integración | `@SpringBootTest` + Testcontainers | Endpoint → base real, seguridad por rol |
| Arquitectura | ArchUnit | Reglas de capas y módulos |
| Frontend | Vitest + Testing Library | Hooks y componentes con lógica |

Nombre de test: `metodo_condicion_resultadoEsperado` (por ejemplo `cerrarTecnicamente_otNoIniciada_lanzaTransicionInvalida`).

**Git** (1.13.1.7, acordado el 18/10): todo cambio nace como issue en GitHub. `develop` es la rama de integración y `main` recibe `develop` al cierre de cada iteración (línea base, con etiqueta `v0.x`); las dos protegidas. Ramas desde `develop`: `feature/HU-01-login-basico` para historias y `<tipo>/<issue>-descripcion` para el resto (`fix/1-esqueleto`, `chore/3-claude-md`). Commits y títulos de PR con Conventional Commits, la HU o el área como ámbito y el issue al final (`feat(HU-01): implementar login (#12)`, `fix(docker): corregir volumen (#3)`). Todo entra por PR aprobado por el otro integrante: las tareas con squash y el cierre de iteración con merge commit (squash provisorio hasta que lo confirme Juan Pedro). El repositorio es público: nunca se suben datos reales de CIEMSA ni credenciales.

## Seguridad (HU-01)

Configuración de Spring Security elegida para RF-20 y RNF-3, verificada de punta a punta con el frontend en la prueba de concepto (#18, 28/10/2026). El contrato de la API está en el «Contrato del login (versión 2)».

**Decisión:** sesión de servidor con cookie, no JWT. La cookie HttpOnly, el vencimiento por inactividad y la protección CSRF los da Spring Security sin código propio, y el frontend nunca guarda tokens.

| Tema | Cómo quedó | Dónde |
| --- | --- | --- |
| Login | `formLogin` en `POST /api/v1/sesion`, formulario con `correo` y `contrasena`; éxito → 204, falla → `ProblemDetail`. Sin `httpBasic` ni página de login de Spring | `SecurityConfig` |
| Quién soy y logout | `GET /api/v1/sesion` (200 o 401) y `DELETE /api/v1/sesion` (204, invalida la sesión y borra las cookies) | `SesionController`, `SecurityConfig` |
| Contraseñas | BCrypt (`BCryptPasswordEncoder`, costo 10). Se guarda solo el hash; nunca se devuelve ni se guarda en la sesión (`eraseCredentials`) | `SecurityConfig`, `UsuarioAutenticado` |
| Cookie de sesión | `JSESSIONID`: HttpOnly, SameSite=Lax, 9 h sin actividad. `Secure` solo en el perfil del servidor | `application.properties` |
| CSRF | `csrf.spa()`: cookie `XSRF-TOKEN` legible por JavaScript y header `X-XSRF-TOKEN`. `CsrfCookieFilter` genera el token en cada pedido, porque Spring lo genera recién cuando alguien lo pide | `SecurityConfig`, `CsrfCookieFilter` |
| Session fixation | El login cambia el id de la sesión y renueva el token CSRF | `formLogin` (por defecto) |
| Roles | Authority `ROLE_<rol>`. Cada endpoint declara `@PreAuthorize("hasRole(...)")`, que se evalúa en cada pedido. Un cambio de rol rige desde el siguiente ingreso | Controllers |
| Bloqueo (CU-12 4c) | 5 intentos fallidos seguidos → 15 min (`sigma.seguridad.duracion-bloqueo`). Lo cuenta `IntentosIngresoListener` con los eventos de Spring Security; la regla está en `Usuario` | `IntentosIngresoListener`, `Usuario` |
| Orden de los chequeos | Bloqueo antes de la contraseña (423 aunque sea correcta); cuenta desactivada después (solo se revela con la contraseña correcta) | `SecurityConfig.authenticationProvider` |
| Errores 401 y 403 | Los errores de los filtros pasan por `ManejadorErroresSeguridad` al `GlobalExceptionHandler`: `sin-sesion`, `credenciales`, `cuenta-desactivada`, `usuario-bloqueado` (423), `sin-permiso` y `csrf` | `ManejadorErroresSeguridad` |
| Rutas públicas | `POST /api/v1/sesion`, `/api/v1/ping`, `/actuator/health` y el webhook de Telegram (`POST /api/v1/canales/telegram/webhook`, #183), que se autentica con su header secreto. El resto de `/api/**` y `/actuator/**` exige sesión. El frontend (`index.html` y sus assets) es público desde #96: no tiene datos, solo pide la API | `SecurityConfig` |
| Usuario actual | Los servicios usan `UsuarioActual` (`id()`, `rol()`), sin depender de Spring Security | `UsuarioActualSesion` |

Reglas para lo que venga:

- Todo endpoint nuevo exige sesión por defecto. Si además depende del rol, lleva `@PreAuthorize` en la clase o en el método, y **los métodos con `@PreAuthorize` o `@Transactional` van `public`**: con métodos de paquete, el proxy puede no aplicarlos, sin ningún aviso. Cada endpoint restringido tiene un test que verifica el 403 con otro rol.
- Ningún pedido que modifica datos se excluye del CSRF, tampoco el login. La única excepción es el webhook de Telegram (#183): no usa sesión y lo autentica el header `X-Telegram-Bot-Api-Secret-Token`. El CSRF protege los pedidos que se autentican con la cookie del navegador, y un sitio ajeno no puede hacer que un navegador mande ese header a otro origen sin un preflight de CORS, que no habilitamos. Se excluye solo `POST` en esa ruta exacta, y un test verifica que la excepción no alcanza a otras rutas ni métodos.
- El frontend llama siempre con el `cliente` compartido (envía la cookie y el token). Después del login **y del logout** vuelve a pedir `GET /api/v1/sesion`: así carga el estado real y recibe el token CSRF nuevo, que Spring renueva en los dos casos.
- La cookie `Secure` en el servidor quedó en el perfil `prod` (#96, ver «Despliegue»).
- Pendiente: cortar la sesión de un usuario en el momento en que se lo desactiva (fuera del sprint 1).

## Logs técnicos (#95)

Pedido del Taller de Deploy (27/10): en un contenedor no hay dónde entrar a mirar, así que la aplicación deja logs para diagnosticar los problemas en el servidor.

**Los logs técnicos no son la bitácora.** La bitácora (HU-12, `registro_auditoria`) es un registro de negocio: está en la base, solo admite inserciones, se graba en la misma transacción que la acción y la consulta la Jefatura. Los logs técnicos salen por la consola, la plataforma los guarda un tiempo, solo los leen los desarrolladores y no tienen valor de auditoría. Si una acción tiene que quedar registrada para el negocio, va a la bitácora; un log no la reemplaza.

| Tema | Cómo quedó | Dónde |
| --- | --- | --- |
| Salida | Consola (stdout), nunca archivos. En el perfil `prod`, JSON (ECS) para que la plataforma lo indexe; en desarrollo, texto | `application.properties`, `application-prod.properties` |
| Id de correlación | Cada pedido recibe un id (`idCorrelacion`) que va en todas sus líneas, en la cabecera `X-Request-Id` y en las respuestas 500. Si llega uno válido del proxy, se reutiliza; uno con caracteres raros se descarta para que no se pueda inyectar texto en los logs | `IdCorrelacionFilter` |
| Usuario | El id del usuario en sesión (`idUsuario`) va en todas las líneas del pedido. En el pedido de login todavía no hay sesión: el id va en el mensaje | `UsuarioEnLogFilter` (en la cadena de Spring Security) |
| Entidad | El id de la OT, del incidente o de la instalación va en el mensaje (`OT 12 generada para el incidente 14`) | Cada log |
| ERROR | Fallas. Toda excepción no controlada se loguea con su stack trace y responde un 500 genérico con el `idCorrelacion`, para buscar el log cuando alguien reporta el error | `GlobalExceptionHandler.inesperado` |
| WARN | Lo raro pero manejado: bloqueo por intentos fallidos (una vez, al bloquearse), ingreso con un correo no registrado, importación rechazada y edición concurrente | `IntentosIngresoListener`, `ImportacionInstalacionesController`, `GlobalExceptionHandler` |
| INFO | Eventos de negocio: incidente registrado o cerrado sin OT, OT generada, asignada, anulada o que cambió de estado, ingreso de un usuario e importación. Escuchan los mismos eventos que la bitácora, después del commit: solo se loguea lo que quedó guardado | `LogEventosOt`, `IntentosIngresoListener` |
| DEBUG | Solo en el perfil `dev` (`logging.level.com.ciemsa.sigma=DEBUG`) | `application-dev.properties` |
| Salud | `GET /actuator/health`, sin sesión y sin detalles. Actuator expone solo `health` | `application.properties`, `SecurityConfig` |

Reglas para lo que venga:

- **Nunca en un log:** contraseñas ni hashes, cookies de sesión, tokens CSRF, correos, nombres, teléfonos ni textos libres (descripción del incidente, motivos, observaciones, texto de un mensaje), que pueden traer datos personales (Ley 18.331). Tampoco el id del chat de un canal de mensajería, el token de Telegram ni la URL de su API, que lleva el token adentro. Solo ids, estados y cantidades.
- La base tampoco los muestra: con `logServerErrorDetail=false` en el driver de PostgreSQL, un error dice qué restricción falló, no los valores. Vale para toda la app. `ProcesadorMensajes` loguea las excepciones con `ExcepcionSinMensaje`: la clase y el stack, sin el mensaje.
- Las librerías quedan en INFO también en desarrollo: `org.springframework.web.client` en DEBUG imprimiría la URL de Telegram con el token.
- Para loguear un evento de negocio nuevo, agregar un método en `LogEventosOt` (o en un listener igual en su módulo) con `@TransactionalEventListener(fallbackExecution = true)`. No loguear dentro de la entidad ni del controller.
- Una excepción que ya maneja `GlobalExceptionHandler` no se loguea de nuevo donde se lanza: el manejador decide el nivel.
- Usar `@Slf4j` de Lombok y los parámetros de SLF4J (`log.info("OT {} asignada", id)`), nunca la concatenación de strings.
- El servidor arranca con `SPRING_PROFILES_ACTIVE=prod` (#96).

## Despliegue (#96)

Primer despliegue al ambiente de testing (08/12), a partir de lo que hay en `main`. Sigue lo pedido en el Taller de Deploy (27/10): una imagen que se arma igual en cualquier lado, sin estado adentro y configurada desde afuera.

**Decisión:** una sola imagen y un solo origen. Spring Boot sirve la API y también el frontend ya compilado. Al ser el mismo origen no hace falta CORS, y la cookie de sesión y el token CSRF funcionan igual que en desarrollo, donde el proxy de Vite logra lo mismo.

```text
navegador ──HTTPS──> proxy de la plataforma ──HTTP──> contenedor sigma (:8080) ──> PostgreSQL 18
                                                       ├── /api/v1/**  API REST
                                                       ├── /actuator/health
                                                       ├── /**         frontend (classpath:/static)
                                                       └── volumen /var/sigma/archivos (fotos)
```

| Tema | Cómo quedó | Dónde |
| --- | --- | --- |
| Imagen | `Dockerfile` en la raíz, en tres etapas: Node compila el frontend, Maven arma el jar con el frontend en `static/`, y la imagen final lleva solo el JRE y el jar. Los tags de las imágenes base son fijos, y la imagen corre con un usuario sin privilegios (`sigma`) | `Dockerfile`, `.dockerignore` |
| Rutas de React | Una ruta sin extensión que no es de `/api` ni de `/actuator` devuelve `index.html`, así que recargar en `/ordenes/4` no da 404. Un asset que no existe (`/assets/x.js`) sí da 404 | `FrontendConfig` |
| Perfil | `SPRING_PROFILES_ACTIVE=prod`, ya definido en la imagen: logs en JSON, cookie `Secure` y `forward-headers-strategy=framework`, para que Spring sepa que el proxy recibió el pedido por HTTPS | `application-prod.properties` |
| Configuración | Todo por variables de entorno de la plataforma: `SPRING_DATASOURCE_URL`, `POSTGRES_USER`, `POSTGRES_PASSWORD`, `SIGMA_JEFATURA_CORREO` y `SIGMA_JEFATURA_CONTRASENA`; para los canales de mensajería (#183), `SIGMA_TELEGRAM_HABILITADO`, `SIGMA_TELEGRAM_TOKEN`, `SIGMA_TELEGRAM_SECRETO` y `SIGMA_CANAL_SIMULADO`; para el modelo de IA (#184), `SIGMA_IA_PROVEEDOR`, `SIGMA_IA_TOPE_MENSUAL_USD`, `SIGMA_IA_PRECIO_ENTRADA`, `SIGMA_IA_PRECIO_SALIDA`, `SIGMA_IA_CLAVE` y `SIGMA_IA_MODELO`. Ninguna credencial va en la imagen ni en el repo | Plataforma; `docker/.env` en local |
| Canal simulado | `SIGMA_CANAL_SIMULADO=true` lo prende en testing, para la demo sin teléfono y el #188. Las respuestas que leyó la demo quedan en memoria y **se pierden al reiniciar**: con cero réplicas mínimas, cada vez que la plataforma apaga el contenedor | Plataforma |
| Primera Jefatura | Al arrancar, si no hay ninguna Jefatura activa y están las dos variables, se crea con la contraseña hasheada. La contraseña tiene que tener entre 10 y 72 caracteres. El log no muestra ni el correo ni la contraseña. Con una Jefatura activa no hace nada, así que se pueden dejar las variables o borrarlas después del primer arranque | `JefaturaInicial` |
| Datos de testing | `SPRING_FLYWAY_LOCATIONS=classpath:db/migration,classpath:db/datos-prueba`: esquema y catálogos de prueba. Nunca `db/datos-dev`, porque la contraseña de esos usuarios está publicada en el repo | Variables de la plataforma |
| Fotos | Volumen persistente montado en `/var/sigma/archivos` (`SIGMA_ARCHIVOS`). Sin volumen, las fotos se pierden con cada despliegue | `Dockerfile`, plataforma |
| Salud | `HEALTHCHECK` de la imagen y chequeo de la plataforma sobre `GET /actuator/health` | `Dockerfile` |
| Memoria | `-XX:MaxRAMPercentage=75`: la JVM toma el límite del contenedor | `Dockerfile` |

**Probar la imagen en local.** El servicio `app` de `docker/docker-compose.yml` está en el perfil `app`, así que un `up` sin perfil sigue levantando solo PostgreSQL. Usa su propia base, `sigma_app`. No puede usar `sigma_db`, porque esa tiene aplicada `R__datos_desarrollo`, y Flyway con el perfil `prod` se niega a arrancar sobre ella. Corre con `SIGMA_COOKIE_SEGURA=false`, porque en `http://localhost:8081` no hay HTTPS. Los comandos están en el README.

**Rama del primer despliegue.** Como excepción a «ramas desde `develop`», `chore/96-deploy-testing` sale de `main` (v0.3.0). El motivo es desplegar lo ya cerrado en la iteración, sin lo que entró a `develop` después. Entra a `main` con squash y la etiqueta `v0.3.1`, y después `main` se integra a `develop` con un merge commit.

Reglas para lo que venga:

- Una variable nueva de configuración lleva un valor por defecto para desarrollo en `application.properties` y se documenta en `docker/.env.example`, con un valor ficticio.
- Nada de estado en el contenedor: los archivos van al volumen y los datos, a la base.
- Una ruta nueva del backend va bajo `/api/v1`. Si no, `FrontendConfig` la tomaría como una ruta de React.


## Canales de mensajería (#183)

SIGMA recibe y contesta los mensajes de una persona sin saber por qué canal llegan (RF-31, RNF-12). Cada canal es un adaptador del puerto `CanalMensajeria`: hoy Telegram y el simulado, y después WhatsApp, sin tocar la conversación. El canal entrega cada mensaje, ya normalizado (`MensajeEntrante`), a `ConversacionService` (sección siguiente), que lo entiende y completa el reclamo.

```text
HILO DEL PEDIDO
  WebhookTelegramController   secreto antes de leer el cuerpo (401) · cuerpo ≤ 1 MB
    → NormalizadorTelegram    Ignorado / NoEntendido → 200 y fin
    → RecepcionMensajesService
        INSERT … ON CONFLICT DO NOTHING en mensaje_recibido (su propia transacción, con commit)
        repetido → 200 y fin
        ProcesadorMensajes.encolar · cola llena o app apagándose → borra la marca → 503
  200 vacío, sin transacción abierta

HILO canal-1 (uno solo: los mensajes salen en el orden en que llegaron)
  botón       → confirmarEleccion (answerCallbackQuery; si falla, WARN) → ConversacionService
  no admitido → «Por ahora puedo recibir texto, fotos y tu ubicación.»
  lo demás    → ConversacionService
  una excepción → ERROR en el log y sigue con el siguiente
```

| Tema | Cómo quedó | Dónde |
| --- | --- | --- |
| Puerto | `enviarTexto`, `enviarOpciones` (botones con etiqueta y valor), `pedirUbicacion`, `descargarFoto` (10 MB y tipo por los bytes, `FotoRecibida.de`) y `confirmarEleccion` | `CanalMensajeria` |
| Selección | Cada adaptador es un bean que existe solo si su canal está prendido por propiedad; `CanalesMensajeria` los toma por `CanalReclamo` | `CanalesMensajeria` |
| Proceso | Fuera del pedido, en un solo hilo: a esta escala alcanza y asegura el orden por chat. El executor no es un bean (no reemplaza al de Spring Boot). Al apagar, termina lo encolado (hasta 20 s) | `ProcesadorMensajes` |
| Transacciones | Ninguna abierta mientras se llama al canal. La conversación abre las suyas, cortas, y llama al canal después del commit | `ConversacionService` |
| Repetidos | En la base, no en memoria, porque Telegram reintenta y la app se reinicia: `(canal, id_externo)` único en `mensaje_recibido`, sin el contenido. Dos pedidos simultáneos encolan uno solo | `MensajeRecibidoRepository` |
| Retención | Las marcas se borran a los 2 días (`sigma.canales.retencion-ids`): Telegram guarda los updates no entregados hasta 24 horas. La limpieza corre a los 5 minutos de cada arranque y después cada 12 horas, porque con cero réplicas mínimas la app no está prendida a una hora fija | `LimpiezaMensajesRecibidosService` |
| Caída | Si la app muere de golpe entre el 200 y el proceso, ese mensaje se pierde: la persona no recibe respuesta y vuelve a escribir. Aceptado para el MVP; un apagado normal vacía la cola antes | `ProcesadorMensajes` |
| Telegram | `RestClient` con timeouts de conexión y de lectura, sin librerías de Telegram. Toda falla pasa a `CanalNoDisponibleException` con el método y el status, sin la excepción original, porque la URL lleva el token | `ClienteTelegram`, `CanalTelegram` |
| Configuración | `SIGMA_TELEGRAM_HABILITADO`, apagado por defecto. Prendido, la app no arranca sin `SIGMA_TELEGRAM_TOKEN` ni `SIGMA_TELEGRAM_SECRETO`, y el error nombra la variable que falta | `PropiedadesTelegram` |
| Updates | De los chats privados: texto, foto (la más grande), ubicación y botón (`callback_query`). Se ignoran grupos, canales y editados; lo demás recibe una explicación de qué se puede mandar | `NormalizadorTelegram` |
| Simulado | `POST /api/v1/canales/simulado/mensajes` (texto, ubicación o botón en JSON; foto en multipart) y `GET /api/v1/canales/simulado/chats/{idChat}/respuestas`, por el mismo camino que Telegram. Operador y Jefatura. Prendido en `dev` y en los tests; en testing, con `SIGMA_CANAL_SIMULADO`. Las respuestas se pierden al reiniciar | `CanalSimulado`, `CanalSimuladoController` |

Reglas para lo que venga:

- Un canal nuevo (WhatsApp) es un adaptador de `CanalMensajeria`, un valor de `CanalReclamo` (con su CHECK en `reclamo` y `mensaje_recibido`) y una entrada que normalice a `MensajeEntrante` y llame a `RecepcionMensajesService.aceptar`.
- Los tests asíncronos no usan `Thread.sleep`: `ProcesadorMensajes.esperarCola` espera a que se procese todo lo encolado hasta ese momento.

## Conversación guiada (#184)

Una persona deja un reclamo completo por chat: dónde es, qué pasó y, si quiere, fotos (HU-22, CU-23, RF-31). **El backend decide qué falta y qué preguntar.** El modelo de IA solo interpreta lo que la persona escribe, y sin modelo todo funciona igual con preguntas fijas.

```text
HILO canal-1 · ConversacionService.recibir
  ┌ TX 1 · TurnoConversacion.recibir
  │   conversación abierta del chat, o una nueva · guarda el mensaje
  └ COMMIT
  sin transacción   foto → canal.descargarFoto
                    texto, si falta el lugar → InterpreteMensajes
                      tapa datos → ¿queda tope? → ModeloIA (8 s) → suma el uso → valida
  ┌ TX 2 · TurnoConversacion.aplicar
  │   aplica los datos · Reclamo.avanzar · «Sí, enviar» → POR_REVISAR + ReclamoRecibido
  └ COMMIT
  sin transacción   EnvioRespuestas → canal (un reintento)
```

| Tema | Cómo quedó | Dónde |
| --- | --- | --- |
| Pasos | `Reclamo.avanzar` va al primer dato que falta: lugar, qué pasó, fotos, resumen. Por eso lo que ya se sabe se saltea solo, y «Corregir» vuelve al resumen sin código aparte | `Reclamo`, `PasoConversacion` |
| Botones | El valor lleva el reclamo, el turno y la acción. El turno sube con cada pregunta o dato nuevo: un «Sí, enviar» viejo no confirma datos que la persona no vio. Un «sí» escrito tampoco confirma | `EleccionBoton` |
| Lugar | Por código, por palabras (nombre, ruta y dirección) o por ubicación, con las instalaciones activas a menos de 2 km (`sigma.reclamos.distancia-maxima-metros`). Si no aparece, queda la dirección o la ubicación sin instalación | `InstalacionService`, `TurnoConversacion` |
| Límites | 15 mensajes por conversación y 30 minutos sin escribir: después, `ABANDONADO` | `Reclamo` |
| Concurrencia | Cada transacción se repite una vez ante un choque, sin volver a bajar la foto ni a llamar al modelo | `ConversacionService` |
| Envío | Un reintento si no hubo respuesta o con 5xx, ninguno con 4xx. Si falla, WARN con el id del reclamo: el reclamo ya está guardado, y `/start` repite la pregunta | `EnvioRespuestas` |
| Modelo | Se llama solo con un texto o una leyenda, mientras falta el lugar. Devuelve tres textos (`instalacion`, `direccion`, `quePaso`), que se buscan en la base o solo completan lo que falta. De «qué pasó» se guardan las palabras de la persona, no las del modelo | `ModeloIA`, `TurnoConversacion` |
| Falla del modelo | Sin respuesta en 8 s en total, con error (el log dice el status) o con un JSON que no cumple: WARN y se sigue con las preguntas fijas. Sin reintentos, porque hay un solo hilo. Cada llamada deja en el log la operación, si respondió, los milisegundos y los tokens, también si falla o se corta | `ClienteModelo`, `LectorRespuestaModelo` |
| Datos personales | Antes de llamar se tapan correos, teléfonos y cédulas, sin tocar los códigos de instalación. Nunca se mandan el chat, el nombre ni el teléfono. **Límite:** un nombre escrito en medio del texto no se reconoce; por eso la bienvenida pide no ponerlo | `EnmascaradorDatosPersonales` |
| Gasto | Tope mensual (5 USD por defecto, mes de Montevideo) que se controla antes de cada llamada: se puede pasar, como mucho, por una. Al llegar, un solo WARN en el mes y preguntas fijas. Una llamada que falla suma con 0 tokens | `GastoModeloService`, `uso_modelo_ia` |
| Proveedor real | Messages API de Anthropic con `RestClient`, sin SDK, y `claude-haiku-5-5`. Respuesta con un esquema JSON, razonamiento apagado y 512 tokens de salida como máximo. Las instrucciones van en `system`; el mensaje de la persona, aparte y como un campo de un JSON, porque es un dato. Una respuesta cortada o rechazada se descarta, pero sus tokens suman | `ModeloIAAnthropic`, `InstruccionesModelo` |
| Configuración | `SIGMA_IA_PROVEEDOR`: `ninguno` (por defecto), `simulado` (en `dev`) o `anthropic`. Con `anthropic`, `SIGMA_IA_CLAVE` y los dos precios mayores que 0 son obligatorios; `SIGMA_IA_MODELO` tiene un valor por defecto y tiene que aceptar el razonamiento apagado. Un valor mal escrito o que falta no deja arrancar la app, y el error nombra la variable sin mostrar la clave | `PropiedadesIa` |

Reglas para lo que venga:

- Otro proveedor es un adaptador de `ModeloIA` en `infrastructure/ia` y un valor de `PropiedadesIa.Proveedor`. Toda falla pasa a `ModeloNoDisponibleException`, sin la excepción original. Con precios en 0 el tope nunca corta: por eso un proveedor real los exige.
- La clave de Anthropic se crea asociada a un solo workspace: una de toda la organización exige otro header y da 400.
- Antes de prender un proveedor real con personas, revisar la transferencia de datos al exterior (Ley 18.331, R16). La bienvenida ya avisa que un servicio externo procesa el texto, con cualquier proveedor.
- **Antes de sumar WhatsApp, resolver cuándo sale ese aviso.** El primer mensaje va al modelo antes de que salga la bienvenida. En Telegram casi no pasa, porque el primer contacto es `/start`, que no va al modelo y ya la muestra; en WhatsApp la persona escribe directamente.
- Los textos que ve la persona van todos en `TextosConversacion`.

## Propuesta de la IA (#185)

Cuando la persona confirma, el modelo propone la categoría de falla y la instalación (RF-32), y el Operador las ve como sugerencia en la bandeja, en el detalle y al convertir. **Nunca se aplican solas** (CU-23, R16). Si no hay modelo, falla o no queda presupuesto, el reclamo queda «Sin propuesta» y todo sigue igual.

```text
HILO canal-1 · el mensaje «Sí, enviar»
  TX 2 de la conversación   POR_REVISAR + ReclamoRecibido → COMMIT
                            PropuestaReclamoListener encola la tarea de abajo
  sin transacción           sale «REC-nnnn»

HILO canal-1 · la propuesta, detrás de lo que ya estaba en la cola
  lecturas cortas           reclamo (¿sigue POR_REVISAR?) · categorías activas · candidatas
  sin transacción           tapa datos → ClienteModelo (tope, 8 s, gasto) → valida
  ┌ TX · ReclamoRepository.guardarPropuesta
  └ COMMIT
```

| Tema | Cómo quedó | Dónde |
| --- | --- | --- |
| Cuándo | Después del commit y en el hilo de los canales: la persona recibe su número sin esperar al modelo. Con la cola llena, WARN y queda sin propuesta. Si la app se cae antes, no se reintenta | `PropuestaReclamoListener` |
| Qué se manda | Descripción y dirección con los datos personales tapados, los nombres de las categorías y las candidatas (código, nombre, ruta, dirección y metros). Nunca el chat, los ids de la base ni las coordenadas de la persona | `ConsultaPropuesta` |
| Candidatas | Con dirección y ubicación, las 10 más cercanas a menos de 2 km. Solo con dirección, todas las activas si son 100 o menos. La dirección de la instalación va porque a veces el kilómetro está solo ahí | `PropuestaReclamoService`, `InstalacionCandidata` |
| Sin candidatas | Se pide solo la categoría: si la persona ya indicó la instalación, y si mandó solo la ubicación, porque entonces tocó «Ninguna de estas» o no había ninguna cerca | `PropuestaReclamoService` |
| Respuesta | El nombre de la categoría y el código de la instalación, o null ante la duda. Se aceptan solo si estaban en lo que se mandó, y el id sale de esa lista. Un valor ajeno se descarta sin perder el otro; un JSON que no cumple, entero | `LectorRespuestaModelo`, `PropuestaReclamoService` |
| Esquema | Fijo, sin la lista de valores: el proveedor compila cada esquema nuevo antes de responder (lo guarda 24 horas desde el último uso), y uno por reclamo pagaría esa demora dentro de los 8 s. La duración en el log sirve para medirla | `InstruccionesModelo` |
| Concurrencia | Un solo UPDATE con `estado = 'POR_REVISAR'`: si el Operador ya decidió, no cambia nada | `ReclamoRepository.guardarPropuesta` |
| Bitácora | Guardarla no se audita: va junto con la decisión, en `ReclamoConvertido` y `ReclamoDescartado` | `PropuestaIa` |

**La propuesta no sube `version`: es una excepción a propósito.** El Operador puede tener el reclamo leído mientras el modelo responde, y una sugerencia no puede darle un 409. Si guarda su decisión después, Hibernate escribe todas las columnas y la propuesta queda como él la leyó, igual que en la bitácora. Por eso `Reclamo` no puede llevar `@DynamicUpdate`. Dos Operadores a la vez siguen protegidos por `version`.

**Límite:** si el texto de la persona da órdenes y el modelo le hiciera caso con un valor de la lista, el backend no puede distinguirlo. El daño máximo es una sugerencia equivocada.

## Frontend React

El frontend copia la idea del backend: carpetas por funcionalidad y, dentro, tres capas (llamadas a la API, hooks con la lógica y componentes que solo muestran). Una SPA con Vite + TypeScript.

```text
src/
├── app/                   # router, providers (React Query, sesión), layout por rol
├── shared/
│   ├── api/               # cliente HTTP único (cookie de sesión, CSRF, errores ProblemDetail)
│   ├── components/        # una sola librería visual: Button, Table, Modal, EstadoBadge...
│   └── lib/               # fechas, formatos
└── features/
    ├── incidentes/
    │   ├── api/           # incidentesApi.ts: registrarIncidente...
    │   ├── hooks/         # useRegistrarIncidente (React Query)
    │   ├── components/    # IncidenteForm
    │   ├── pages/         # RegistrarIncidentePage
    │   └── types.ts       # tipos que reflejan los DTOs del backend
    ├── ordenes-trabajo/   # tablero de pendientes, asignación, validación, anulación
    ├── tecnico/           # Mis OTs (GET /mis-ots), iniciar (POST /ordenes/{id}/iniciar), pausar y cerrar con fotos (POST /ordenes/{id}/cerrar), vista móvil
    ├── planificacion/     # semana por cuadrilla y reprogramación
    ├── activos/           # ficha, historial y mapa (Leaflet)
    ├── inventario/        # stock y movimientos
    └── administracion/    # usuarios, cuadrillas, instalaciones, importación
```

Reglas:

- Un componente **nunca llama a `fetch`/axios directo**: usa un hook, que usa la función de `api/`.
- El estado que viene del servidor vive en **React Query** (caché, recarga, estados de carga). El estado global propio se limita a la sesión.
- Un feature no importa de otro feature; lo compartido se mueve a `shared/`. Se controla con la regla `import/no-restricted-paths` de ESLint.
- Formularios con React Hook Form y Zod: validan antes del envío, con las mismas reglas que el `Request` del backend, y los mensajes dicen cómo corregir (1.13.1.6.1).
- Las acciones irreversibles (anular o validar una OT, ajustar stock) piden confirmación, y los colores de estado son los del mapa: verde, amarillo, rojo y gris (1.13.1.6.1).
- Los tipos de `types.ts` se generan desde el OpenAPI (`openapi-typescript`) cuando la API esté estable; mientras tanto se escriben a mano.
- Componentes en PascalCase (`IncidenteForm.tsx`), hooks con `use` (`useRegistrarIncidente.ts`), el resto en camelCase.
- La vista del técnico se diseña primero para celular: el formulario de cierre se conserva si falla la red y el reintento usa el mismo identificador de operación.

## Cumplimiento automático

Las reglas de capas, formato y estilo se chequean en cada PR; si la CI falla, no se mergea. Así la prolijidad no depende de acordarse.

**ArchUnit** (un test en `src/test/java/com/ciemsa/sigma/ArquitecturaTest.java`):

```java
@AnalyzeClasses(packages = "com.ciemsa.sigma", importOptions = ImportOption.DoNotIncludeTests.class)
class ArquitecturaTest {

    @ArchTest
    static final ArchRule capas = layeredArchitecture().consideringOnlyDependenciesInLayers()
        .layer("api").definedBy("..api..")
        .layer("application").definedBy("..application..")
        .layer("domain").definedBy("..domain..")
        .layer("infrastructure").definedBy("..infrastructure..")
        .whereLayer("api").mayNotBeAccessedByAnyLayer()
        .whereLayer("application").mayOnlyBeAccessedByLayers("api", "application")
        .whereLayer("infrastructure").mayOnlyBeAccessedByLayers("application");

    @ArchTest
    static final ArchRule dominioSinSpringWeb = noClasses().that().resideInAPackage("..domain..")
        .should().dependOnClassesThat().resideInAnyPackage("org.springframework.web..", "..api..");

    @ArchTest
    static final ArchRule repositoriosSoloDesdeSuModulo = classes()
        .that().haveSimpleNameEndingWith("Repository")
        .should().onlyBeAccessed().byClassesThat().resideInAPackage("..application..")
        .because("un módulo usa a otro por su servicio, no por su repositorio");

    @ArchTest
    static final ArchRule controllersNoDevuelvenEntidades = methods()
        .that().areDeclaredInClassesThat().areAnnotatedWith(RestController.class)
        .should().notHaveRawReturnType(BaseEntity.class);
}
```

La regla de módulos más estricta (que `inventario.application` solo use los repositorios de `inventario`) se puede agregar con Spring Modulith (`ApplicationModules.of(...).verify()`) si en el sprint 2 aparecen cruces indebidos.

**Pipeline de CI (GitHub Actions, en cada push y PR a `develop` y `main`)**

1. Backend: `./mvnw -B spotless:check verify` (formato, tests unitarios, integración con Testcontainers y, desde el sprint 2, ArchUnit).
2. Frontend: `npm ci`, `npm run format:check`, `npm run lint`, `npm test` (Vitest) y `npm run build` (el build incluye el chequeo de tipos con `tsc -b`).
3. Cobertura reportada con JaCoCo; meta orientativa 70 % en `domain` y `application`, sin bloquear el PR.

**Checklist de revisión de PR** (lo que la CI no ve):

- [ ] El caso de uso está en un servicio `application`, no en el controller.
- [ ] Las reglas de negocio están en las entidades de `domain` (o en datos, como `ReglaSLA`).
- [ ] Los nombres coinciden con la Fig. 7 y con la tabla de convenciones.
- [ ] Hay tests de la regla nueva y del endpoint, con el rol que corresponde.
- [ ] Si se tomó una decisión de arquitectura, está en la tabla de decisiones; si cambia algo del anteproyecto, quedó registrado en el capítulo 2.

## Qué se incorpora en cada sprint

Decidido el 17/10 para que la arquitectura entre en las 498 h del plan (1,6 h/PF, R1 al 50 %). Las herramientas se suman por etapas, no todas en el sprint 1. Los patrones se aplican cuando el código los pide: para la defensa alcanza con State, Fachada, Observer, Repository y DTO bien usados.

| Cuándo | Qué |
| --- | --- |
| Esqueleto (antes del 22/10) | Repositorio, Docker Compose con PostgreSQL 18, Spring Boot, Flyway, Vite + React + TS, CI que compila y corre las pruebas, Spotless y ESLint/Prettier |
| Sprint 1 | Spring Security con cookie + CSRF (HU-01), los paquetes `shared`, `administracion` y lo mínimo de `activos` (HU-02), y paginación en el primer listado |
| Sprint 2 | ArchUnit, springdoc/Swagger, Dependabot y el componente de tabla paginada reutilizable |
| Cuando haga falta | Testcontainers solo para las pruebas clave (transiciones de la OT, SLA), CD después del Taller de Deploy (27/10) y markercluster cuando llegue el mapa (HU-11) |

Los módulos no se crean vacíos de entrada: cada paquete aparece cuando una historia lo necesita. Al cierre del sprint 1 (04/11) se mide el desvío; si pasa el 15 %, se simplifica más o se aplica el orden de recorte.

## Qué evitar y registro de decisiones

**Sobreingeniería que no hacemos** (cuesta horas y no mejora la nota ni el producto):

- Interfaz + `Impl` para servicios con una sola implementación.
- Repositorios genéricos propios sobre Spring Data.
- Arquitectura hexagonal completa con puertos y adaptadores para todo; solo los puertos de la sección de interfaces.
- Modelo de dominio separado del modelo JPA.
- Microservicios, colas de mensajes o CQRS. El executor de un solo hilo de `ProcesadorMensajes` (#183) no es una cola de mensajes: corre dentro del proceso, sin broker ni otro servicio.
- Capas "por si acaso" (`Manager`, `Helper`, `Util` con lógica de negocio).

**Atajos que tampoco hacemos** (la otra punta):

- Lógica de negocio en controllers o en componentes React.
- Entidades JPA devueltas por la API.
- `setEstado(...)` desde un servicio.
- Cambios de esquema sin migración Flyway.
- Llamadas HTTP directas desde componentes.

**Decisiones de arquitectura.** No se escriben ADR formales: las decisiones grandes ya están justificadas en el anteproyecto y los cambios van a la tabla «Cambios respecto del anteproyecto» del capítulo 2. Esta tabla solo dice dónde está cada una:

| Decisión | Justificada en |
| --- | --- |
| Monolito modular, estructura completa solo en `ot` | Anteproyecto 1.11.1 y Fig. 19; esta guía (17/10) |
| Spring Security con usuarios propios, sin Keycloak | Anteproyecto 1.11.4 |
| Una SPA React adaptable, sin app nativa | Anteproyecto 1.11.1 y 1.11.4 |
| PostgreSQL como única base, migraciones con Flyway | Anteproyecto 1.11.1 y Tabla 16 |
| Eventos de dominio para la bitácora y efectos entre módulos | Anteproyecto Anexo A.2 |
| Fotos detrás de `AlmacenArchivos` | Anteproyecto Fig. 5 y Fig. 19 |
| Java 25 | Anteproyecto V16 (Tabla 16) |
| Listados paginados | Esta guía, API REST (17/10) |
| Sesión de servidor con cookie HttpOnly + CSRF (`formLogin`, `csrf.spa()`), sin JWT | Anteproyecto 1.11.4 y Fig. 19; esta guía, «Seguridad (HU-01)», verificado en #18 |
| Lombok en el backend (`@Getter`, `@RequiredArgsConstructor`; sin `@Data` ni `@Setter` en entidades) | Esta guía (#19) |
| Logs técnicos a stdout, en JSON (ECS) en el servidor, con id de correlación y de usuario; separados de la bitácora | Taller de Deploy (27/10); esta guía, «Logs técnicos (#95)» |
| Una sola imagen Docker: Spring sirve la API y el frontend desde el mismo origen; configuración por variables de entorno | Taller de Deploy (27/10); esta guía, «Despliegue (#96)» |
| Módulo `reclamos` (RF-31, RF-32, RNF-12), separado de `ot` para aislar el canal y la IA | Anexo I; esta guía (19/12, #182) |
| `TipoImagen` en `shared/archivos`: la usan `ot` y `reclamos` | Esta guía (19/12, #182) |
| Canales de mensajería detrás de `CanalMensajeria`, procesados aparte en un solo hilo, con los repetidos controlados en la base | Esta guía, «Canales de mensajería (#183)» (21/12) |
| El backend decide los pasos de la conversación y el modelo de IA solo interpreta, detrás de `ModeloIA`, con tope de gasto y datos personales tapados | Esta guía, «Conversación guiada (#184)» (22/12) |
| La propuesta de la IA se guarda con un UPDATE condicional que no sube `version`, para no darle un 409 al Operador | Esta guía, «Propuesta de la IA (#185)» (27/12) |
| Webhook de Telegram sin sesión ni CSRF, autenticado con el header secreto | Esta guía, «Seguridad (HU-01)» y «Canales de mensajería (#183)» (21/12) |

Si aparece una decisión nueva que no esté en el anteproyecto, se agrega una fila y, si cambia algo de lo entregado, una fila en la tabla de cambios del capítulo 2.
