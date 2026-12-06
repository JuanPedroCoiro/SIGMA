import { keepPreviousData, useQuery } from '@tanstack/react-query'
import { CLAVE_ORDENES } from '../../ot/hooks/useOrden'
import { listarMisOts, listarPendientesSinAsignar } from '../api/misOtsApi'

/**
 * Bandeja «Mis OTs» (HU-07). Bajo la clave de órdenes a propósito, como el tablero: iniciar,
 * pausar, reanudar y cerrar invalidan [CLAVE_ORDENES], así que la bandeja se recarga sola.
 */
export function useMisOts(pagina: number) {
  return useQuery({
    queryKey: [CLAVE_ORDENES, 'mis-ots', pagina],
    queryFn: () => listarMisOts({ page: pagina }),
    placeholderData: keepPreviousData,
  })
}

/**
 * Las pendientes sin asignar (HU-20). También bajo [CLAVE_ORDENES]: tomar o liberar una OT las
 * recarga junto con la bandeja.
 */
export function usePendientesSinAsignar(pagina: number) {
  return useQuery({
    queryKey: [CLAVE_ORDENES, 'pendientes-sin-asignar', pagina],
    queryFn: () => listarPendientesSinAsignar({ page: pagina }),
    placeholderData: keepPreviousData,
  })
}
