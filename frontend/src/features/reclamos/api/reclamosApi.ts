import { cliente } from '../../../shared/api/cliente'
import type { PageResponse, ParametrosPagina } from '../../../shared/api/paginacion'
import type { ReclamoDetalle, ReclamoPorRevisar } from '../types'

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
