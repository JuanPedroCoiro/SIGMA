// Reflejan los DTOs del backend (#31); se escriben a mano hasta tener el OpenAPI.
import type { EstadoIncidente, EstadoOT, Prioridad, TipoOT } from '../ot/types'

export type Instalacion = {
  id: number
  codigo: string
  nombre: string
  rutaZona: string
  latitud: number
  longitud: number
}

/**
 * Color de la instalación en el mapa (HU-11, RF-3), con prioridad rojo > amarillo > gris > verde:
 * plazo vencido, falla en curso en plazo (o sin SLA), solo fallas en espera de un tercero, sin
 * fallas. Las preventivas no colorean.
 */
export type ColorMapa = 'ROJO' | 'AMARILLO' | 'GRIS' | 'VERDE'

/**
 * GET /api/v1/mapa/instalaciones (HU-11, CU-20, #146): las activas con su estado, sin paginar.
 * `proximoVencimiento` es la fecha límite más próxima de las que corren (puede haber pasado); null
 * si ninguna corre o ninguna tiene SLA.
 */
export type InstalacionEnMapa = Instalacion & {
  color: ColorMapa
  fallasAbiertas: number
  proximoVencimiento: string | null
}

/** Error de una fila de la planilla; `fila` es la línea del archivo, contando el encabezado. */
export type ErrorFila = {
  fila: number
  campo: string
  mensaje: string
}

/** POST /api/v1/instalaciones/importar: 200 solo si no hubo errores (y entonces se importó todo). */
export type ResultadoImportacion = {
  importadas: number
  errores: ErrorFila[]
}

/** Una OT Pendiente, Asignada, En proceso o En pausa de la instalación (HU-10). */
export type OrdenEnCursoFicha = {
  id: number
  numero: string
  tipo: TipoOT
  estado: EstadoOT
  /** null si es preventiva. */
  prioridad: Prioridad | null
  fechaLimite: string | null
  slaDefinido: boolean
  vencida: boolean
  /** null si no está asignada. */
  cuadrilla: { id: number; nombre: string } | null
  /** null si es preventiva. */
  numeroIncidente: string | null
  creadoEn: string
  /** false para un técnico si la OT no es de su cuadrilla: el detalle respondería 403. */
  puedeVerDetalle: boolean
}

/**
 * GET /api/v1/instalaciones/{id}/ficha (HU-10, CU-7), para todos los roles. `tipo` y `direccion`
 * son null mientras no se carguen (2b). Las OTs en curso vienen primero las que vencen antes.
 */
export type FichaInstalacion = Instalacion & {
  tipo: string | null
  direccion: string | null
  activa: boolean
  organismo: { id: number; nombre: string }
  ordenesEnCurso: OrdenEnCursoFicha[]
}

/**
 * Una entrada de GET /api/v1/instalaciones/{id}/historial (HU-10, CU-8): una OT terminada
 * (Cerrada técnicamente, Validada o Anulada) o un incidente sin OT. `fecha` es la de la línea de
 * tiempo: el cierre técnico, la anulación o el reporte del incidente. Lo que no corresponde a la
 * clase viene en null.
 */
export type EntradaHistorial = {
  clase: 'OT' | 'INCIDENTE'
  id: number
  numero: string
  estadoOt: EstadoOT | null
  estadoIncidente: EstadoIncidente | null
  tipoOt: TipoOT | null
  fecha: string
  reportadoEn: string
  iniciadaEn: string | null
  cerradaEn: string | null
  cuadrilla: { id: number; nombre: string } | null
  incidente: {
    id: number
    numero: string
    categoria: string
    prioridad: Prioridad
    descripcion: string
  } | null
  diagnostico: string | null
  solucion: string | null
  observaciones: string | null
  motivoAnulacion: string | null
  tercero: string | null
  causa: string | null
  /** Cuántas fotos tiene el incidente (de la OT o sin OT). Quien ve la entrada puede verlas. */
  fotosIncidente: number
  /** Cuántas fotos tienen los cierres de la OT; en los incidentes, 0. */
  fotosCierre: number
  /** Si el incidente tiene video (#119, uno como máximo); sin incidente, false. */
  tieneVideo: boolean
  /** Un técnico ve el detalle de cualquier OT terminada; en los incidentes, false. */
  puedeVerDetalle: boolean
}
