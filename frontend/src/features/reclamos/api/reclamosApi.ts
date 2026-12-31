import { cliente } from '../../../shared/api/cliente'
import type { PageResponse, ParametrosPagina } from '../../../shared/api/paginacion'
import type { ReclamoDetalle, ReclamoPorRevisar } from '../types'
import type { DatosIncidente, IncidenteResponse } from '../../ot/types'
import type { ValoresDescarte } from '../esquemas'

/** HU-23 (CU-23 paso 10), Operador y Jefatura: del que espera hace más tiempo al más nuevo. */
export async function listarReclamosPorRevisar(
  parametros: ParametrosPagina,
): Promise<PageResponse<ReclamoPorRevisar>> {
  const res = await cliente.get<PageResponse<ReclamoPorRevisar>>('/reclamos', {
    params: { ...parametros, estado: 'POR_REVISAR' },
  })
  return res.data
}

export async function obtenerReclamo(id: number): Promise<ReclamoDetalle> {
  const res = await cliente.get<ReclamoDetalle>(`/reclamos/${id}`)
  return res.data
}

export async function descartarReclamo(
  id: number,
  datos: ValoresDescarte,
): Promise<ReclamoDetalle> {
  const res = await cliente.post<ReclamoDetalle>(`/reclamos/${id}/descartar`, datos)
  return res.data
}

/** CU-23 pasos 11 y 12: genera el incidente. El origen no viaja: el backend pone Mensajería. */
export async function convertirReclamo(
  id: number,
  datos: DatosIncidente,
): Promise<IncidenteResponse> {
  const res = await cliente.post<IncidenteResponse>(`/reclamos/${id}/convertir`, {
    ...datos,
    origen: undefined,
  })
  return res.data
}
