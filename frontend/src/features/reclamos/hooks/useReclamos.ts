import { keepPreviousData, useQuery } from '@tanstack/react-query'
import { listarReclamosPorRevisar, obtenerReclamo } from '../api/reclamosApi'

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
