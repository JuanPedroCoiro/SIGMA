import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { CLAVE_RESUMEN_INICIO } from '../../pendientes/hooks/useResumenInicio'
import {
  convertirReclamo,
  descartarReclamo,
  listarReclamosPorRevisar,
  obtenerReclamo,
} from '../api/reclamosApi'
import { CLAVE_INCIDENTES } from '../../ot/hooks/useIncidentes'
import { CLAVE_ORDENES } from '../../ot/hooks/useOrden'
import type { DatosIncidente } from '../../ot/types'
import type { ValoresDescarte } from '../esquemas'

/** Convertir o descartar (#187) la invalida: el reclamo sale de la bandeja. */
export const CLAVE_RECLAMOS = 'reclamos'

export function useReclamosPorRevisar(pagina: number) {
  return useQuery({
    queryKey: [CLAVE_RECLAMOS, 'por-revisar', pagina],
    queryFn: () => listarReclamosPorRevisar({ page: pagina }),
    placeholderData: keepPreviousData,
  })
}

export function useReclamo(id: number) {
  return useQuery({
    queryKey: [CLAVE_RECLAMOS, id],
    queryFn: () => obtenerReclamo(id),
  })
}

export function useDescartarReclamo(id: number) {
  const queryClient = useQueryClient()
  return useMutation({
    // Sin red falla enseguida, en lugar de quedar en cola y descartar más tarde.
    networkMode: 'always',
    mutationFn: (datos: ValoresDescarte) => descartarReclamo(id, datos),
    onSuccess: () =>
      Promise.all([
        queryClient.invalidateQueries({ queryKey: [CLAVE_RECLAMOS] }),
        queryClient.invalidateQueries({ queryKey: [CLAVE_RESUMEN_INICIO] }),
      ]),
  })
}

export function useConvertirReclamo(id: number) {
  const queryClient = useQueryClient()
  return useMutation({
    networkMode: 'always',
    mutationFn: (datos: DatosIncidente) => convertirReclamo(id, datos),
    onSuccess: () =>
      Promise.all(
        [CLAVE_RECLAMOS, CLAVE_RESUMEN_INICIO, CLAVE_INCIDENTES, CLAVE_ORDENES].map((clave) =>
          queryClient.invalidateQueries({ queryKey: [clave] }),
        ),
      ),
  })
}
