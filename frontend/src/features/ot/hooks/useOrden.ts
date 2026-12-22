import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { isAxiosError } from 'axios'
import {
  obtenerProblemDetail,
  tipoProblema,
  TIPOS_PROBLEMA,
} from '../../../shared/api/problemDetail'
import { CLAVE_INSTALACIONES } from '../../activos/hooks/useInstalaciones'
import { CLAVE_RESUMEN_INICIO } from '../../pendientes/hooks/useResumenInicio'
import {
  anularOrden,
  asignarOrdenes,
  cerrarOrden,
  iniciarOrden,
  liberarOrden,
  listarFotosOrden,
  obtenerCargaPorCuadrilla,
  observarOrden,
  obtenerOrden,
  pausarOrden,
  programarPreventivas,
  reanudarOrden,
  tomarOrden,
  validarOrden,
  verificarOrden,
} from '../api/ordenesApi'
import type { FotoParaCierre } from '../fotosCierre'
import type {
  DatosAsignacion,
  DatosCierre,
  DatosPausa,
  DatosPreventivas,
  DatosValidacion,
  DatosVerificacion,
  EstadoOT,
  OrdenTrabajoDetalle,
} from '../types'

export const CLAVE_ORDENES = 'ordenes'

/**
 * Las acciones del técnico en campo (iniciar, cerrar, tomar, pausar, reanudar y liberar) se
 * envían aunque el navegador diga que no hay red (#147). Con el modo por defecto, React Query las
 * pausaba: la pantalla quedaba en «Enviando...» sin aviso ni «Reintentar», y el pedido salía solo
 * al volver la señal, quizá cuando la OT ya había cambiado. Así falla enseguida y la pantalla
 * muestra el error de red con su reintento. Las consultas siguen con el modo por defecto.
 */
const SIN_ESPERAR_LA_RED = { networkMode: 'always' } as const

export function useOrden(id: number) {
  return useQuery({ queryKey: [CLAVE_ORDENES, id], queryFn: () => obtenerOrden(id) })
}

/**
 * La respuesta trae la OT actualizada: se guarda como su detalle y se recargan las demás consultas
 * de órdenes (por ejemplo, el tablero).
 */
function useActualizarOrden(id: number) {
  const queryClient = useQueryClient()
  return (orden: OrdenTrabajoDetalle) => {
    queryClient.setQueryData([CLAVE_ORDENES, id], orden)
    return queryClient.invalidateQueries({
      queryKey: [CLAVE_ORDENES],
      predicate: (consulta) => consulta.queryKey[1] !== id,
    })
  }
}

export function usePausarOrden(id: number) {
  const actualizar = useActualizarOrden(id)
  return useMutation({
    ...SIN_ESPERAR_LA_RED,
    mutationFn: (datos: DatosPausa) => pausarOrden(id, datos),
    onSuccess: actualizar,
  })
}

export function useReanudarOrden(id: number) {
  const actualizar = useActualizarOrden(id)
  return useMutation({
    ...SIN_ESPERAR_LA_RED,
    mutationFn: () => reanudarOrden(id),
    onSuccess: actualizar,
  })
}

export function useAnularOrden(id: number) {
  const actualizar = useActualizarOrden(id)
  return useMutation({
    mutationFn: (motivo: string) => anularOrden(id, motivo),
    onSuccess: actualizar,
  })
}

/**
 * HU-09: validar. Al aprobar, la OT sale de «Por validar» (que está bajo [CLAVE_ORDENES]) y entra
 * al historial de la instalación.
 */
export function useValidarOrden(id: number) {
  const queryClient = useQueryClient()
  const actualizar = useActualizarOrden(id)
  return useMutation({
    mutationFn: (datos: DatosValidacion) => validarOrden(id, datos),
    onSuccess: (orden) =>
      Promise.all([
        actualizar(orden),
        queryClient.invalidateQueries({ queryKey: [CLAVE_INSTALACIONES] }),
      ]),
  })
}

/**
 * HU-09 (4a): observar con motivo. La OT vuelve a la bandeja de la cuadrilla y está abierta otra
 * vez: también cambia el resumen del inicio (vencidas y por vencer de la Jefatura, OTs de hoy del
 * técnico).
 */
export function useObservarOrden(id: number) {
  const queryClient = useQueryClient()
  const actualizar = useActualizarOrden(id)
  return useMutation({
    mutationFn: (motivo: string) => observarOrden(id, motivo),
    onSuccess: (orden) =>
      Promise.all([
        actualizar(orden),
        queryClient.invalidateQueries({ queryKey: CLAVE_RESUMEN_INICIO }),
      ]),
  })
}

/**
 * HU-09 (CU-5 3b): la verificación remota. Con «no comunica» la OT vuelve a la cuadrilla y está
 * abierta otra vez, como al observar: también cambia el resumen del inicio.
 */
export function useVerificarOrden(id: number) {
  const queryClient = useQueryClient()
  const actualizar = useActualizarOrden(id)
  return useMutation({
    mutationFn: (datos: DatosVerificacion) => verificarOrden(id, datos),
    onSuccess: (orden) =>
      Promise.all([
        actualizar(orden),
        queryClient.invalidateQueries({ queryKey: CLAVE_RESUMEN_INICIO }),
      ]),
  })
}

/**
 * HU-05: asignar o reasignar varias OTs. Invalida todas las consultas de órdenes: el tablero, los
 * detalles y la carga por cuadrilla.
 */
export function useAsignarOrdenes() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (datos: DatosAsignacion) => asignarOrdenes(datos),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: [CLAVE_ORDENES] }),
  })
}

/** HU-05 (3): la carga de cada cuadrilla para la fecha elegida, como referencia al asignar. */
export function useCargaPorCuadrilla(fecha: string) {
  return useQuery({
    queryKey: [CLAVE_ORDENES, 'carga-por-cuadrilla', fecha],
    queryFn: () => obtenerCargaPorCuadrilla(fecha),
    enabled: fecha !== '',
  })
}

/**
 * HU-06: programar preventivas. Invalida las órdenes (el tablero y la carga por cuadrilla), el
 * resumen del inicio (pendientes de asignar) y las instalaciones (la ficha muestra las OTs en curso).
 */
export function useProgramarPreventivas() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (datos: DatosPreventivas) => programarPreventivas(datos),
    onSuccess: () =>
      Promise.all([
        queryClient.invalidateQueries({ queryKey: [CLAVE_ORDENES] }),
        queryClient.invalidateQueries({ queryKey: CLAVE_RESUMEN_INICIO }),
        queryClient.invalidateQueries({ queryKey: [CLAVE_INSTALACIONES] }),
      ]),
  })
}

/** Si el error es una transición rechazada porque la OT ya está en `estado`. */
function yaEstaba(error: unknown, estado: EstadoOT) {
  const problema = obtenerProblemDetail(error)
  return (
    tipoProblema(problema) === TIPOS_PROBLEMA.transicionInvalida &&
    problema?.estadoActual === estado
  )
}

/** Si el pedido no tuvo respuesta: puede que haya llegado o no. */
function sinRespuesta(error: unknown) {
  return isAxiosError(error) && !error.response
}

/**
 * CU-3 paso 2: Asignada → En proceso. Si ya estaba En proceso (el primer intento llegó pero se
 * perdió la respuesta, o lo inició un compañero), es un éxito: se trae la OT como está.
 */
export function useIniciarOrden(id: number) {
  const queryClient = useQueryClient()
  const actualizar = useActualizarOrden(id)
  return useMutation({
    ...SIN_ESPERAR_LA_RED,
    mutationFn: async () => {
      try {
        return await iniciarOrden(id)
      } catch (error) {
        // El reintento de un inicio que ya se hizo (HU-07).
        if (yaEstaba(error, 'EN_PROCESO')) return obtenerOrden(id)
        throw error
      }
    },
    onSuccess: (orden) =>
      Promise.all([
        actualizar(orden),
        queryClient.invalidateQueries({ queryKey: CLAVE_RESUMEN_INICIO }),
      ]),
  })
}

/**
 * HU-20 (CU-2 1a): el técnico toma una OT pendiente para su cuadrilla. Si falla (otra cuadrilla la
 * tomó o la Jefatura la asignó al mismo tiempo), igual se recargan las listas: así deja de figurar
 * entre las pendientes sin asignar.
 *
 * Sin respuesta (#147) no se recargan: la tarjeta queda con «Reintentar». Si el primer pedido sí
 * llegó, el reintento recibe «ya está Asignada». El técnico ve cualquier OT (#112), así que lo que
 * decide es `puedeOperar`: si es de su cuadrilla, la toma se cuenta como hecha.
 */
export function useTomarOrden(id: number) {
  const queryClient = useQueryClient()
  const actualizar = useActualizarOrden(id)
  return useMutation({
    ...SIN_ESPERAR_LA_RED,
    mutationFn: async () => {
      try {
        return await tomarOrden(id)
      } catch (error) {
        // Reintento de una toma cuya respuesta se perdió (#147): si ya está Asignada a la
        // cuadrilla del técnico, fue su primer intento. Desde #112 el técnico ve cualquier OT,
        // así que si la tomó otra cuadrilla también la lee: puedeOperar dice si es suya.
        if (yaEstaba(error, 'ASIGNADA')) {
          const orden = await obtenerOrden(id).catch(() => null)
          if (orden?.estado === 'ASIGNADA' && orden.puedeOperar) return orden
        }
        throw error
      }
    },
    onSuccess: (orden) =>
      Promise.all([
        actualizar(orden),
        queryClient.invalidateQueries({ queryKey: CLAVE_RESUMEN_INICIO }),
      ]),
    onError: (error) => {
      if (!sinRespuesta(error)) return queryClient.invalidateQueries({ queryKey: [CLAVE_ORDENES] })
    },
  })
}

/**
 * HU-20: la cuadrilla suelta la OT y vuelve a Pendiente sin asignar. Después ya no es de su
 * cuadrilla: la pantalla lleva al técnico a «Mis OTs».
 *
 * Si el primer pedido llegó pero se perdió la respuesta (#153), el reintento recibe 403 (la OT ya
 * no es de la cuadrilla). Desde #112 el técnico puede leer cualquier OT: si está Pendiente y sin
 * cuadrilla, la liberó el primer intento y se cuenta como hecha, igual que el reintento de tomar.
 */
export function useLiberarOrden(id: number) {
  const queryClient = useQueryClient()
  const actualizar = useActualizarOrden(id)
  return useMutation({
    ...SIN_ESPERAR_LA_RED,
    mutationFn: async () => {
      try {
        return await liberarOrden(id)
      } catch (error) {
        if (obtenerProblemDetail(error)?.status === 403) {
          const orden = await obtenerOrden(id).catch(() => null)
          if (orden?.estado === 'PENDIENTE' && orden.cuadrilla === null) return orden
        }
        throw error
      }
    },
    onSuccess: (orden) =>
      Promise.all([
        actualizar(orden),
        queryClient.invalidateQueries({ queryKey: CLAVE_RESUMEN_INICIO }),
      ]),
  })
}

/** Lo que manda el formulario de cierre: los datos (con el idOperacion) y las fotos elegidas. */
export type EnvioCierre = {
  datos: DatosCierre
  fotos: readonly FotoParaCierre[]
}

/**
 * CU-3 pasos 6 a 10 con las fotos (HU-08). El idOperacion lo genera el formulario una vez y lo
 * repite en cada reintento. Al cerrar se recargan la OT, la bandeja, las fotos del cierre y el
 * resumen del inicio.
 */
export function useCerrarOrden(id: number) {
  const queryClient = useQueryClient()
  const actualizar = useActualizarOrden(id)
  return useMutation({
    ...SIN_ESPERAR_LA_RED,
    mutationFn: ({ datos, fotos }: EnvioCierre) => cerrarOrden(id, datos, fotos),
    onSuccess: (orden) =>
      Promise.all([
        actualizar(orden),
        queryClient.invalidateQueries({ queryKey: [CLAVE_FOTOS_ORDEN, id] }),
        queryClient.invalidateQueries({ queryKey: CLAVE_RESUMEN_INICIO }),
      ]),
  })
}

/** Clave propia: después del cierre (#89) se invalida con queryKey [CLAVE_FOTOS_ORDEN, id]. */
export const CLAVE_FOTOS_ORDEN = 'fotos-orden'

/** Las fotos del cierre técnico de la OT (#90). */
export function useFotosOrden(id: number) {
  return useQuery({ queryKey: [CLAVE_FOTOS_ORDEN, id], queryFn: () => listarFotosOrden(id) })
}
