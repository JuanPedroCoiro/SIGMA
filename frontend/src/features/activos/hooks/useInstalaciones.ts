import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import {
  buscarInstalaciones,
  importarInstalaciones,
  listarInstalaciones,
  listarEstadoMapa,
  listarHistorialInstalacion,
  listarInstalacionesMapa,
  obtenerFichaInstalacion,
} from '../api/instalacionesApi'

/** Clave de las consultas de instalaciones: validar una OT (HU-09) recarga la ficha y el historial. */
export const CLAVE_INSTALACIONES = 'instalaciones'
const CLAVE = CLAVE_INSTALACIONES
const ORDEN = 'codigo,asc'

/** Mínimo de caracteres para buscar: con menos, coincidirían casi todas. */
export const MINIMO_BUSQUEDA = 2

/** Listado paginado (HU-02). Mantiene la página anterior a la vista mientras carga la nueva. */
export function useInstalaciones(pagina: number) {
  return useQuery({
    queryKey: [CLAVE, 'lista', pagina],
    queryFn: () => listarInstalaciones({ page: pagina, sort: ORDEN }),
    placeholderData: keepPreviousData,
  })
}

/** Búsqueda por código o nombre (HU-03); no pide nada hasta tener MINIMO_BUSQUEDA caracteres. */
export function useBuscarInstalaciones(texto: string) {
  const buscar = texto.trim()
  return useQuery({
    queryKey: [CLAVE, 'busqueda', buscar],
    queryFn: () => buscarInstalaciones(buscar),
    enabled: buscar.length >= MINIMO_BUSQUEDA,
    placeholderData: keepPreviousData,
  })
}

/** Las activas para el mapa (#70). Cambian poco: se reusan 5 minutos sin volver a pedirlas. */
export function useInstalacionesMapa() {
  return useQuery({
    queryKey: [CLAVE, 'mapa'],
    queryFn: listarInstalacionesMapa,
    staleTime: 5 * 60 * 1000,
  })
}

/** Cada cuánto se vuelve a pedir el estado del mapa mientras la pantalla está abierta (HU-11). */
export const REFRESCO_MAPA_MS = 60_000

/**
 * Estado de las instalaciones para la pantalla del mapa (HU-11, CU-20). Los colores cambian con el
 * tiempo (un plazo vence aunque nadie toque nada): se vuelve a pedir cada minuto mientras la
 * pestaña está a la vista, y siempre al volver a ella.
 */
export function useEstadoMapa() {
  return useQuery({
    queryKey: [CLAVE, 'estado-mapa'],
    queryFn: listarEstadoMapa,
    staleTime: 0,
    refetchInterval: REFRESCO_MAPA_MS,
    refetchIntervalInBackground: false,
    refetchOnWindowFocus: 'always',
  })
}

/** Ficha de la instalación (HU-10): las OTs en curso cambian, así que no se reusa como el mapa. */
export function useFichaInstalacion(id: number) {
  return useQuery({
    queryKey: [CLAVE, 'ficha', id],
    queryFn: () => obtenerFichaInstalacion(id),
  })
}

/** Historial paginado (HU-10, CU-8). Mantiene la página anterior a la vista mientras carga. */
export function useHistorialInstalacion(id: number, pagina: number) {
  return useQuery({
    queryKey: [CLAVE, 'historial', id, pagina],
    queryFn: () => listarHistorialInstalacion(id, { page: pagina }),
    placeholderData: keepPreviousData,
  })
}

/** Al importar se recarga el listado (y el mapa). */
export function useImportarInstalaciones() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: importarInstalaciones,
    onSuccess: () => queryClient.invalidateQueries({ queryKey: [CLAVE] }),
  })
}
