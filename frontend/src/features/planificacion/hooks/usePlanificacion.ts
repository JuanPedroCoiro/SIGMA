import { keepPreviousData, useQuery } from '@tanstack/react-query'
import { CLAVE_ORDENES } from '../../ot/hooks/useOrden'
import { obtenerPlanificacion } from '../api/planificacionApi'

/**
 * Cuelga de la clave de las órdenes: asignar o mover una OT (useAsignarOrdenes) invalida
 * [CLAVE_ORDENES] y la grilla se vuelve a pedir sola.
 */
export function usePlanificacion(desde: string) {
  return useQuery({
    queryKey: [CLAVE_ORDENES, 'planificacion', desde],
    queryFn: () => obtenerPlanificacion(desde),
    placeholderData: keepPreviousData,
  })
}
