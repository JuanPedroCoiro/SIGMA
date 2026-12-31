import { http, HttpResponse } from 'msw/http'
import type { Prioridad } from '../../features/ot/types'
import type {
  CriterioOrden,
  IncidenteEnEspera,
  OrdenPendiente,
  OrdenPorValidar,
  OrdenPorVerificar,
} from '../../features/pendientes/types'
import { base, type IncidenteSimulado, type OrdenSimulada } from '../datos'
import { exigirJefatura, sinPermiso, sinSesion, usuarioEnSesion } from '../problemas'
import { cumplePlazo, requiereVerificacion } from './ordenes'

// Tablero de pendientes (#43). Jefatura y Operador, como el backend.

const ABIERTAS = ['PENDIENTE', 'ASIGNADA', 'EN_PROCESO', 'EN_PAUSA']
const RANGO_PRIORIDAD: Record<Prioridad, number> = { ALTA: 0, MEDIA: 1, BAJA: 2 }
const TAMANIO_POR_DEFECTO = 20

/** 401 o 403 como el backend; null si puede seguir. También lo usan los handlers de incidentes. */
export function rechazoJefaturaUOperador() {
  const usuario = usuarioEnSesion()
  if (!usuario) return sinSesion()
  if (usuario.rol !== 'JEFATURA' && usuario.rol !== 'OPERADOR') return sinPermiso()
  return null
}

function aFila(orden: OrdenSimulada): OrdenPendiente {
  const pausa = orden.pausas.find((p) => p.fin === null) ?? null
  const instalacion = base.instalaciones.find((i) => i.id === orden.idInstalacion)
  const cuadrilla = base.cuadrillas.find((c) => c.id === orden.idCuadrilla)
  return {
    id: orden.id,
    numero: orden.numero,
    tipo: orden.idIncidente === null ? 'PREVENTIVA' : 'CORRECTIVA',
    estado: orden.estado,
    estadoAnteriorPausa: orden.estadoAnteriorPausa,
    prioridad: orden.prioridad,
    fechaLimite: orden.fechaLimite,
    slaDefinido: orden.fechaLimite !== null,
    vencida:
      pausa?.motivo !== 'TERCERO' &&
      orden.fechaLimite !== null &&
      new Date(orden.fechaLimite).getTime() < Date.now(),
    codigoInstalacion: instalacion?.codigo ?? '',
    nombreInstalacion: instalacion?.nombre ?? '',
    cuadrilla: cuadrilla?.nombre ?? null,
    fechaEjecucion: orden.fechaEjecucion,
    fechaPrevista: orden.fechaPrevista ?? null,
    numeroIncidente: base.incidentes.find((i) => i.id === orden.idIncidente)?.numero ?? null,
    pausa: pausa && { motivo: pausa.motivo, detalle: pausa.detalle, inicio: pausa.inicio },
    creadoEn: orden.creadaEn,
  }
}

// El mismo orden que PendientesService, con los mismos desempates.
const porCreacion = (a: OrdenPendiente, b: OrdenPendiente) =>
  a.creadoEn.localeCompare(b.creadoEn) || a.id - b.id
// Sin fecha límite, al final (como NULLS LAST en PostgreSQL). Las fechas ISO en UTC se ordenan
// bien como texto.
function porFechaLimite(a: OrdenPendiente, b: OrdenPendiente) {
  if (a.fechaLimite === b.fechaLimite) return 0
  if (a.fechaLimite === null) return 1
  if (b.fechaLimite === null) return -1
  return a.fechaLimite < b.fechaLimite ? -1 : 1
}
const grupoVencimiento = (fila: OrdenPendiente) =>
  fila.pausa?.motivo === 'TERCERO' ? 1 : fila.fechaLimite === null ? 2 : 0
const rangoPrioridad = (fila: OrdenPendiente) =>
  fila.prioridad ? RANGO_PRIORIDAD[fila.prioridad] : 3

const COMPARADORES: Record<CriterioOrden, (a: OrdenPendiente, b: OrdenPendiente) => number> = {
  VENCIMIENTO: (a, b) =>
    grupoVencimiento(a) - grupoVencimiento(b) || porFechaLimite(a, b) || porCreacion(a, b),
  PRIORIDAD: (a, b) =>
    rangoPrioridad(a) - rangoPrioridad(b) || porFechaLimite(a, b) || porCreacion(a, b),
  CREACION: porCreacion,
}

function aIncidente(incidente: IncidenteSimulado): IncidenteEnEspera {
  const instalacion = base.instalaciones.find((i) => i.id === incidente.idInstalacion)
  return {
    id: incidente.id,
    numero: incidente.numero,
    prioridad: incidente.prioridad,
    codigoInstalacion: instalacion?.codigo ?? '',
    nombreInstalacion: instalacion?.nombre ?? '',
    descripcion: incidente.descripcion,
    tercero: incidente.tercero ?? '',
    causa: incidente.causa,
    creadoEn: incidente.creadoEn,
  }
}

/** Como OrdenPorValidar.de: lo que la Jefatura necesita para elegir cuál validar (HU-09). */
function aPorValidar(orden: OrdenSimulada): OrdenPorValidar {
  const instalacion = base.instalaciones.find((i) => i.id === orden.idInstalacion)
  const cuadrilla = base.cuadrillas.find((c) => c.id === orden.idCuadrilla)
  const incidente = base.incidentes.find((i) => i.id === orden.idIncidente)
  return {
    id: orden.id,
    numero: orden.numero,
    tipo: orden.idIncidente === null ? 'PREVENTIVA' : 'CORRECTIVA',
    prioridad: orden.prioridad,
    numeroIncidente: incidente?.numero ?? null,
    codigoInstalacion: instalacion?.codigo ?? '',
    nombreInstalacion: instalacion?.nombre ?? '',
    nombreCuadrilla: cuadrilla?.nombre ?? null,
    cerradaEn: orden.cierre?.cerradaEn ?? '',
    fechaLimite: orden.fechaLimite,
    cerradaEnPlazo: cumplePlazo(orden),
    yaObservada: Boolean(orden.observacion),
    requiereVerificacion: requiereVerificacion(orden),
    resultadoVerificacion: orden.verificacion?.resultado ?? null,
  }
}

/** Como OrdenPorVerificar.de (#167). */
function aPorVerificar(orden: OrdenSimulada): OrdenPorVerificar {
  const fila = aPorValidar(orden)
  return {
    id: fila.id,
    numero: fila.numero,
    numeroIncidente: fila.numeroIncidente ?? '',
    prioridad: fila.prioridad ?? 'MEDIA',
    codigoInstalacion: fila.codigoInstalacion,
    nombreInstalacion: fila.nombreInstalacion,
    nombreCuadrilla: fila.nombreCuadrilla,
    cerradaEn: fila.cerradaEn,
  }
}

/** Las cerradas técnicamente, de la que espera hace más tiempo a la más nueva. */
function cerradasPorAntiguedad() {
  return base.ordenes
    .filter((o) => o.estado === 'CERRADA_TECNICA')
    .sort(
      (a, b) => (a.cierre?.cerradaEn ?? '').localeCompare(b.cierre?.cerradaEn ?? '') || a.id - b.id,
    )
}

/** La página pedida en `?page&size`, con la forma de PageResponse. */
function paginar<T>(request: Request, filas: T[]) {
  const url = new URL(request.url)
  const pagina = Math.max(0, Number(url.searchParams.get('page') ?? 0))
  const tamanio = Number(url.searchParams.get('size') ?? TAMANIO_POR_DEFECTO) || TAMANIO_POR_DEFECTO
  return HttpResponse.json({
    contenido: filas.slice(pagina * tamanio, (pagina + 1) * tamanio),
    pagina,
    tamanio,
    totalElementos: filas.length,
    totalPaginas: Math.ceil(filas.length / tamanio),
  })
}

export const handlersPendientes = [
  // HU-09 (CU-5 3b, #167): Operador y Jefatura, como PorVerificarService: de monitoreo y sin la
  // verificación del último cierre. Con «no comunica» la OT ya no está cerrada.
  http.get('/api/v1/pendientes/por-verificar', ({ request }) => {
    const rechazo = rechazoJefaturaUOperador()
    if (rechazo) return rechazo
    return paginar(
      request,
      cerradasPorAntiguedad()
        .filter((o) => requiereVerificacion(o) && !o.verificacion)
        .map(aPorVerificar),
    )
  }),

  // HU-09 (CU-5 paso 1): solo la Jefatura; de la que espera hace más tiempo a la más nueva.
  http.get('/api/v1/pendientes/por-validar', ({ request }) => {
    const rechazo = exigirJefatura()
    if (rechazo) return rechazo
    return paginar(request, cerradasPorAntiguedad().map(aPorValidar))
  }),

  http.get('/api/v1/pendientes/ordenes', ({ request }) => {
    const rechazo = rechazoJefaturaUOperador()
    if (rechazo) return rechazo
    const url = new URL(request.url)
    const criterio = (url.searchParams.get('orden') ?? 'VENCIMIENTO') as CriterioOrden
    const estado = url.searchParams.get('estado')
    const tipo = url.searchParams.get('tipo')
    const pagina = Math.max(0, Number(url.searchParams.get('page') ?? 0))
    const tamanio =
      Number(url.searchParams.get('size') ?? TAMANIO_POR_DEFECTO) || TAMANIO_POR_DEFECTO
    const filas = base.ordenes
      .filter(
        (o) =>
          ABIERTAS.includes(o.estado) &&
          (!estado || o.estado === estado) &&
          (!tipo || (o.idIncidente === null ? 'PREVENTIVA' : 'CORRECTIVA') === tipo),
      )
      .map(aFila)
      .sort(COMPARADORES[criterio])
    return HttpResponse.json({
      contenido: filas.slice(pagina * tamanio, (pagina + 1) * tamanio),
      pagina,
      tamanio,
      totalElementos: filas.length,
      totalPaginas: Math.ceil(filas.length / tamanio),
    })
  }),

  http.get('/api/v1/pendientes/incidentes-en-espera', () => {
    const rechazo = rechazoJefaturaUOperador()
    if (rechazo) return rechazo
    return HttpResponse.json(
      base.incidentes
        .filter((i) => i.estado === 'EN_ESPERA_TERCERO')
        .sort((a, b) => a.creadoEn.localeCompare(b.creadoEn))
        .map(aIncidente),
    )
  }),
]
