import type { EstadoOT, Prioridad, TipoOT } from '../ot/types'

/** Una OT en la planificación semanal (HU-06, CU-6). */
export type OrdenPlanificada = {
  id: number
  numero: string
  tipo: TipoOT
  estado: EstadoOT
  /** null en las preventivas. */
  prioridad: Prioridad | null
  instalacion: { id: number; codigo: string; nombre: string }
  /** «2026-12-22»; null si está sin asignar. */
  fechaEjecucion: string | null
  /** Solo las preventivas: el día para el que se programó. */
  fechaPrevista: string | null
  fechaLimite: string | null
  slaDefinido: boolean
  vencida: boolean
}

export type DiaPlanificado = {
  fecha: string
  ordenes: OrdenPlanificada[]
}

export type CuadrillaSemana = {
  id: number
  nombre: string
  /** Con 0, se advierte al asignarle OTs (#124). */
  tecnicosActivos: number
  /** Siempre los 7 días, de lunes a domingo. */
  dias: DiaPlanificado[]
  /** Con fecha anterior a hoy y a la semana, sin terminar (#161): para reprogramarlas. */
  atrasadas: OrdenPlanificada[]
}

export type PlanificacionSemanal = {
  desde: string
  hasta: string
  cuadrillas: CuadrillaSemana[]
  pendientesSinAsignar: OrdenPlanificada[]
}
