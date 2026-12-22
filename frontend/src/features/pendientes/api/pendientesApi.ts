import { cliente } from '../../../shared/api/cliente'
import type { PageResponse, ParametrosPagina } from '../../../shared/api/paginacion'
import type { TipoOT } from '../../ot/types'
import type {
  CriterioOrden,
  EstadoTablero,
  IncidenteEnEspera,
  OrdenPendiente,
  OrdenPorValidar,
  OrdenPorVerificar,
} from '../types'

/** El orden va en `orden`, no en `sort`: los criterios no son columnas. Sin estado ni tipo, todas. */
export async function listarOrdenesPendientes(
  orden: CriterioOrden,
  estado: EstadoTablero | null,
  tipo: TipoOT | null,
  parametros: ParametrosPagina,
): Promise<PageResponse<OrdenPendiente>> {
  const res = await cliente.get<PageResponse<OrdenPendiente>>('/pendientes/ordenes', {
    params: { ...parametros, orden, estado: estado ?? undefined, tipo: tipo ?? undefined },
  })
  return res.data
}

export async function listarIncidentesEnEspera(): Promise<IncidenteEnEspera[]> {
  const res = await cliente.get<IncidenteEnEspera[]>('/pendientes/incidentes-en-espera')
  return res.data
}

/** HU-09 (CU-5 paso 1), solo la Jefatura: de la que espera hace más tiempo a la más nueva. */
export async function listarOrdenesPorValidar(
  parametros: ParametrosPagina,
): Promise<PageResponse<OrdenPorValidar>> {
  const res = await cliente.get<PageResponse<OrdenPorValidar>>('/pendientes/por-validar', {
    params: parametros,
  })
  return res.data
}

/** HU-09 (CU-5 3b, #167), Operador y Jefatura: de la que espera hace más tiempo a la más nueva. */
export async function listarOrdenesPorVerificar(
  parametros: ParametrosPagina,
): Promise<PageResponse<OrdenPorVerificar>> {
  const res = await cliente.get<PageResponse<OrdenPorVerificar>>('/pendientes/por-verificar', {
    params: parametros,
  })
  return res.data
}
