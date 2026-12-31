// Reflejan los DTOs del backend (#39); se escriben a mano hasta tener el OpenAPI.

export const MOTIVOS_PAUSA = ['TERCERO', 'MATERIALES', 'CLIMA', 'FIN_DE_JORNADA', 'OTRO'] as const

export type MotivoPausa = (typeof MOTIVOS_PAUSA)[number]

export const ETIQUETA_MOTIVO: Record<MotivoPausa, string> = {
  TERCERO: 'Falla de un tercero',
  MATERIALES: 'Falta de materiales',
  CLIMA: 'Clima',
  FIN_DE_JORNADA: 'Fin de jornada',
  OTRO: 'Otro',
}

/** Motivos con detalle obligatorio (MotivoPausa.requiereDetalle en el backend). */
export const MOTIVOS_CON_DETALLE: readonly MotivoPausa[] = ['TERCERO', 'OTRO']

/** Solo un tercero reinicia el SLA (MotivoPausa.reiniciaSla en el backend). */
export const MOTIVO_QUE_REINICIA_SLA: MotivoPausa = 'TERCERO'

export type EstadoOT =
  'PENDIENTE' | 'ASIGNADA' | 'EN_PROCESO' | 'EN_PAUSA' | 'CERRADA_TECNICA' | 'VALIDADA' | 'ANULADA'

export const ETIQUETA_ESTADO_OT: Record<EstadoOT, string> = {
  PENDIENTE: 'Pendiente',
  ASIGNADA: 'Asignada',
  EN_PROCESO: 'En proceso',
  EN_PAUSA: 'En pausa',
  CERRADA_TECNICA: 'Cerrada técnicamente',
  VALIDADA: 'Validada',
  ANULADA: 'Anulada',
}

/** Estados desde los que se puede pausar (Fig. 18). */
export const ESTADOS_PAUSABLES: readonly EstadoOT[] = ['PENDIENTE', 'ASIGNADA', 'EN_PROCESO']

export const TIPOS_OT = ['CORRECTIVA', 'PREVENTIVA'] as const

export type TipoOT = (typeof TIPOS_OT)[number]

export const ETIQUETA_TIPO_OT: Record<TipoOT, string> = {
  CORRECTIVA: 'Correctiva',
  PREVENTIVA: 'Preventiva',
}

export type PausaOT = {
  motivo: MotivoPausa
  detalle: string | null
  inicio: string
  /** null mientras está abierta. */
  fin: string | null
  idUsuarioPausa: number
  nombreUsuarioPausa: string
  idUsuarioReanudacion: number | null
  /** null mientras está abierta. */
  nombreUsuarioReanudacion: string | null
}

/** En minutos. */
export type TiemposOT = {
  totalMinutos: number
  enPausaMinutos: Partial<Record<MotivoPausa, number>>
  efectivoMinutos: number
}

/** El incidente que originó una OT correctiva; `categoria` es el nombre de la categoría de falla. */
export type IncidenteDeOT = {
  id: number
  numero: string
  origen: OrigenIncidente
  categoria: string
  prioridad: Prioridad
  descripcion: string
  tercero: string | null
  causa: string | null
}

/**
 * GET /api/v1/ordenes/{id}, y la respuesta de pausar, reanudar, anular y asignar (#57), iniciar y
 * cerrar (HU-07), y validar u observar (HU-09).
 */
export type OrdenTrabajoDetalle = {
  id: number
  numero: string
  tipo: TipoOT
  estado: EstadoOT
  instalacion: { id: number; codigo: string; nombre: string }
  /** null si no está asignada. */
  cuadrilla: { id: number; nombre: string } | null
  /** null si es preventiva. */
  incidente: IncidenteDeOT | null
  /** El trabajo a hacer (HU-06); null en las correctivas, que lo tienen en el incidente. */
  descripcion: string | null
  /** Fecha prevista («2026-12-20», HU-06); null en las correctivas. */
  fechaPrevista: string | null
  /** Fecha de ejecución asignada («2026-11-12»); null si no está asignada. */
  fechaEjecucion: string | null
  inicioSla: string | null
  /** null = «SLA sin definir» (o preventiva). */
  fechaLimite: string | null
  slaDefinido: boolean
  vencida: boolean
  pausaAbierta: PausaOT | null
  /** null si la OT ya no está abierta. */
  tiempos: TiemposOT | null
  pausas: PausaOT[]
  /** Cuándo empezó la intervención (HU-07); null si todavía no empezó. */
  iniciadaEn: string | null
  /** El último cierre técnico (HU-07); null si nunca se cerró. */
  cierre: CierreTecnico | null
  /**
   * Si el último cierre fue dentro de la fecha límite (HU-09, CU-5): se mide con la fecha del cierre
   * técnico, no con la de validación. null si nunca se cerró o no tiene SLA.
   */
  cerradaEnPlazo: boolean | null
  /** La última observación de la Jefatura (HU-09, CU-5 4a); null si nunca se observó. */
  observacion: Observacion | null
  /**
   * Si lleva la verificación remota (HU-09, CU-5 3b, #167): solo las OTs de incidentes detectados por
   * monitoreo. Las de reclamos y las preventivas se validan sin ella.
   */
  requiereVerificacion: boolean
  /**
   * La verificación remota del último cierre (HU-09, CU-5 3b); null si no se verificó. Al volver a
   * cerrarse se borra.
   */
  verificacion: Verificacion | null
  /** Por qué la Jefatura validó sin una verificación «comunica» (3b); null si no hizo falta. */
  motivoSinVerificacion: string | null
  /** Cuándo la aprobó la Jefatura (HU-09); null si no se validó. */
  validadaEn: string | null
  /**
   * Solo mientras está Cerrada técnicamente: los momentos obligatorios (Antes y Después) sin foto en
   * el último cierre (CU-5 3a). Vacía en cualquier otro estado.
   */
  fotosFaltantes: MomentoFoto[]
  /** Qué cuadrilla tuvo la OT y cuándo (HU-20), del más viejo al más nuevo. */
  tramos: TramoOT[]
  /**
   * Si el usuario pasa el control de cuadrilla de las acciones sobre la OT (#112): un técnico, solo
   * en las de su cuadrilla; Operador y Jefatura, siempre. No dice si el estado lo permite.
   */
  puedeOperar: boolean
}

/** Una observación de la Jefatura al validar (HU-09, CU-5 4a): qué tiene que corregir la cuadrilla. */
export type Observacion = {
  motivo: string
  observadaEn: string
}

/** Largo máximo del motivo de una observación (OrdenTrabajo.LARGO_MAXIMO_OBSERVACION). */
export const LARGO_MAXIMO_OBSERVACION = 500

/** Lo que vio el Operador desde el centro de monitoreo (HU-09, CU-5 3b). */
export type ResultadoVerificacion = 'COMUNICA' | 'NO_COMUNICA'

export const ETIQUETA_RESULTADO_VERIFICACION: Record<ResultadoVerificacion, string> = {
  COMUNICA: 'Comunica',
  NO_COMUNICA: 'No comunica',
}

/** La verificación remota del último cierre, como OrdenTrabajoDetalle.Verificacion. */
export type Verificacion = {
  resultado: ResultadoVerificacion
  comentario: string | null
  verificadaEn: string
}

/**
 * Largo máximo del comentario de la verificación (OrdenTrabajo.LARGO_MAXIMO_COMENTARIO_VERIFICACION):
 * con «no comunica» se suma al motivo que ve la cuadrilla, que admite 500.
 */
export const LARGO_MAXIMO_COMENTARIO_VERIFICACION = 450

/** Lo que manda «Verificación remota» (VerificarOtRequest). */
export type DatosVerificacion = {
  resultado: ResultadoVerificacion
  comentario?: string
}

/** Lo que manda «Validar» (ValidarOtRequest): las confirmaciones de 3a y 3b. */
export type DatosValidacion = {
  aceptarSinFotos: boolean
  motivoSinVerificacion?: string
}

/** El cierre técnico de la OT, como lo devuelve OrdenTrabajoDetalle.Cierre. */
export type CierreTecnico = {
  diagnostico: string
  solucion: string
  observaciones: string | null
  cerradaEn: string
}

/** Un tramo de OrdenTrabajoDetalle.tramos (HU-20): `hasta` es null mientras la cuadrilla la tiene. */
export type TramoOT = {
  idCuadrilla: number
  nombreCuadrilla: string
  desde: string
  hasta: string | null
}

/** POST /api/v1/ordenes/{id}/pausar. */
export type DatosPausa = {
  motivo: MotivoPausa
  detalle: string | null
}

export type Prioridad = 'ALTA' | 'MEDIA' | 'BAJA'

export const ETIQUETA_PRIORIDAD: Record<Prioridad, string> = {
  ALTA: 'Alta',
  MEDIA: 'Media',
  BAJA: 'Baja',
}

export type EstadoIncidente = 'ABIERTO' | 'EN_ESPERA_TERCERO' | 'CON_OT' | 'CERRADO_SIN_OT'

/** Respuesta de POST /api/v1/incidentes (#40) y de /{id}/cerrar-sin-ot y /generar-ot (#38). */
export type IncidenteResponse = {
  id: number
  numero: string
  estado: EstadoIncidente
  prioridad: Prioridad
  tercero: string | null
  causa: string | null
  /** null si no tiene OT (en espera de tercero o cerrado sin OT). */
  ordenTrabajo: {
    id: number
    numero: string
    inicioSla: string
    fechaLimite: string | null
    slaDefinido: boolean
  } | null
}

/** Un elemento de GET /api/v1/incidentes/{id}/fotos (#71). `url` devuelve la imagen. */
export type FotoIncidente = {
  id: number
  nombreOriginal: string
  tipo: string
  tamanioBytes: number
  subidaEn: string
  url: string
}

/** El video del incidente (#119), sin el contenido: `url` lo devuelve (de a partes, con Range). */
export type VideoIncidente = {
  id: number
  nombreOriginal: string
  tipo: string
  tamanioBytes: number
  subidoEn: string
  url: string
}

export const MOTIVOS_ANULACION = ['DUPLICADA', 'IMPROCEDENTE', 'OTRO'] as const

export type MotivoAnulacion = (typeof MOTIVOS_ANULACION)[number]

export const ETIQUETA_MOTIVO_ANULACION: Record<MotivoAnulacion, string> = {
  DUPLICADA: 'Duplicada',
  IMPROCEDENTE: 'Improcedente',
  OTRO: 'Otro',
}

const ESTADOS_ANULABLES: readonly EstadoOT[] = ['PENDIENTE', 'ASIGNADA']

/**
 * Si la OT se puede anular (EstadoOT.anular en el backend, CU-19): desde Pendiente o Asignada, o
 * En pausa si antes estaba en uno de esos.
 */
export function puedeAnularse(estado: EstadoOT, estadoAnteriorPausa: EstadoOT | null) {
  if (estado === 'EN_PAUSA') {
    return estadoAnteriorPausa !== null && ESTADOS_ANULABLES.includes(estadoAnteriorPausa)
  }
  return ESTADOS_ANULABLES.includes(estado)
}

/** Desde qué estados se puede asignar o reasignar (Fig. 18): lo mismo que decide EstadoOT. */
const ESTADOS_ASIGNABLES: readonly EstadoOT[] = ['PENDIENTE', 'ASIGNADA']

export function puedeAsignarse(estado: EstadoOT) {
  return ESTADOS_ASIGNABLES.includes(estado)
}

/** POST /api/v1/ordenes/asignar (HU-05). */
export type DatosAsignacion = {
  idsOrdenTrabajo: number[]
  idCuadrilla: number
  /** «2026-11-12»: fecha sin hora. */
  fechaEjecucion: string
  /** Solo al reprogramar: cambiar la fecha de una OT asignada (RF-10). */
  motivo?: MotivoReprogramacion
  detalle?: string
}

export const MOTIVOS_REPROGRAMACION = ['MATERIALES', 'CLIMA', 'TERCERO', 'OTRO'] as const

export type MotivoReprogramacion = (typeof MOTIVOS_REPROGRAMACION)[number]

export const ETIQUETA_MOTIVO_REPROGRAMACION: Record<MotivoReprogramacion, string> = {
  MATERIALES: 'Falta de materiales',
  CLIMA: 'Clima',
  TERCERO: 'Causa de un tercero',
  OTRO: 'Otro',
}

/** Cambiar la fecha de ejecución de una OT asignada es reprogramarla: lo mismo que OrdenTrabajo. */
export function esReprogramacion(
  orden: { estado: EstadoOT; fechaEjecucion: string | null },
  fecha: string,
) {
  return (
    orden.estado === 'ASIGNADA' && orden.fechaEjecucion !== null && orden.fechaEjecucion !== fecha
  )
}

/** Largo máximo de la descripción de una preventiva (OrdenTrabajo.LARGO_MAXIMO_DESCRIPCION). */
export const LARGO_MAXIMO_DESCRIPCION_OT = 2000

/** Cuántas instalaciones se pueden programar por vez (ProgramarPreventivasRequest). */
export const MAXIMO_INSTALACIONES_PREVENTIVA = 100

/**
 * POST /api/v1/ordenes/preventivas (HU-06, CU-6): una OT por instalación. `idCuadrilla` y
 * `fechaEjecucion` van juntos o no van: con ellos, las OTs nacen asignadas (CU-2).
 */
export type DatosPreventivas = {
  idsInstalacion: number[]
  descripcion: string
  /** «2026-12-20»: fecha sin hora. */
  fechaPrevista: string
  idCuadrilla: number | null
  fechaEjecucion: string | null
}

/** Un elemento de GET /api/v1/ordenes/carga-por-cuadrilla. Las que no vienen tienen 0. */
export type CargaCuadrilla = {
  idCuadrilla: number
  ordenes: number
}

/** Un elemento de GET /api/v1/categorias-falla (HU-03): solo las activas. */
export type CategoriaFalla = {
  id: number
  nombre: string
  prioridadSugerida: Prioridad
}

/** La categoría genérica (CategoriaFalla.OTRA en el backend): el detalle va en la descripción. */
export const CATEGORIA_OTRA = 'Otra'

/** Mínimo de la descripción con «Otra» (CategoriaFalla.MINIMO_DETALLE_OTRA en el backend). */
export const MINIMO_DETALLE_OTRA = 10

export function esCategoriaOtra(categoria: CategoriaFalla | undefined) {
  return categoria?.nombre.toLowerCase() === CATEGORIA_OTRA.toLowerCase()
}

/** Los que se eligen al registrar a mano. */
export const ORIGENES_MANUALES = ['RECLAMO_ORGANISMO', 'MONITOREO'] as const

/** Con MENSAJERIA, que solo sale de convertir un reclamo (HU-23). */
export const ORIGENES_INCIDENTE = [...ORIGENES_MANUALES, 'MENSAJERIA'] as const

export type OrigenIncidente = (typeof ORIGENES_INCIDENTE)[number]

export const ETIQUETA_ORIGEN: Record<OrigenIncidente, string> = {
  RECLAMO_ORGANISMO: 'Reclamo de un organismo',
  MONITOREO: 'Detección en el monitoreo',
  MENSAJERIA: 'Mensajería',
}

export const PRIORIDADES: readonly Prioridad[] = ['ALTA', 'MEDIA', 'BAJA']

/** POST /api/v1/incidentes (CU-1). Con `tercero`, queda en espera sin OT (4b). */
export type DatosIncidente = {
  idInstalacion: number
  origen: OrigenIncidente
  idCategoriaFalla: number
  prioridad: Prioridad
  descripcion: string
  tercero: string | null
  causa: string | null
}

/** Momento de una foto del cierre técnico (#90, HU-08). */
export type MomentoFoto = 'ANTES' | 'DURANTE' | 'DESPUES'

export const MOMENTOS_FOTO: readonly MomentoFoto[] = ['ANTES', 'DURANTE', 'DESPUES']

export const ETIQUETA_MOMENTO: Record<MomentoFoto, string> = {
  ANTES: 'Antes',
  DURANTE: 'Durante',
  DESPUES: 'Después',
}

/** Una foto del cierre técnico, de GET /api/v1/ordenes/{id}/fotos (#90). */
export type FotoCierre = FotoIncidente & { momento: MomentoFoto }

/** Lo que envía el técnico al cerrar (CU-3, pasos 6 a 10), además de las fotos. */
export type DatosCierre = {
  idOperacion: string
  diagnostico: string
  solucion: string
  observaciones?: string
}
