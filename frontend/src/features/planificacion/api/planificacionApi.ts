import { cliente } from '../../../shared/api/cliente'
import type { PlanificacionSemanal } from '../types'

/** HU-06 (CU-6), solo la Jefatura: la semana que empieza el lunes `desde`. */
export async function obtenerPlanificacion(desde: string): Promise<PlanificacionSemanal> {
  const res = await cliente.get<PlanificacionSemanal>('/planificacion', { params: { desde } })
  return res.data
}
