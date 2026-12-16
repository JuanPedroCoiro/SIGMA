import { keepPreviousData, useQuery } from '@tanstack/react-query'
import { CLAVE_INCIDENTES } from '../../ot/hooks/useIncidentes'
import { CLAVE_ORDENES } from '../../ot/hooks/useOrden'
import type { TipoOT } from '../../ot/types'
import {
  listarIncidentesEnEspera,
  listarOrdenesPendientes,
  listarOrdenesPorValidar,
} from '../api/pendientesApi'
import type { CriterioOrden, EstadoTablero } from '../types'

/**
 * Bajo la clave de órdenes a propósito: pausar y reanudar (y después asignar y anular) invalidan
 * [CLAVE_ORDENES], así que el tablero se recarga solo.
 */
export function useOrdenesPendientes(
  orden: CriterioOrden,
  estado: EstadoTablero | null,
  tipo: TipoOT | null,
  pagina: number,
) {
  return useQuery({
    queryKey: [CLAVE_ORDENES, 'pendientes', orden, estado, tipo, pagina],
    queryFn: () => listarOrdenesPendientes(orden, estado, tipo, { page: pagina }),
    placeholderData: keepPreviousData,
  })
}

export function useIncidentesEnEspera() {
  return useQuery({
    queryKey: [CLAVE_INCIDENTES, 'en-espera'],
    queryFn: listarIncidentesEnEspera,
  })
}

/**
 * HU-09: las OTs que esperan la validación. Bajo [CLAVE_ORDENES]: validar u observar la invalida y
 * la lista se recarga sola.
 */
export function useOrdenesPorValidar(pagina: number) {
  return useQuery({
    queryKey: [CLAVE_ORDENES, 'por-validar', pagina],
    queryFn: () => listarOrdenesPorValidar({ page: pagina }),
    placeholderData: keepPreviousData,
  })
}
