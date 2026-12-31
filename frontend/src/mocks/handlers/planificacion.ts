import { http, HttpResponse } from 'msw/http'
import type { OrdenPlanificada, PlanificacionSemanal } from '../../features/planificacion/types'
import { lunesDe, sumarDias } from '../../features/planificacion/semana'
import { hoyEnMontevideo } from '../../shared/lib/fechas'
import { base, type OrdenSimulada } from '../datos'
import { exigirJefatura, problema } from '../problemas'
import { estaVencida } from './ordenes'

// Planificación semanal (HU-06, CU-6), como PlanificacionService: solo la Jefatura. Mover una OT
// usa POST /ordenes/asignar (handlers/ordenes.ts), como en el backend.

const DE_LA_CUADRILLA = ['ASIGNADA', 'EN_PROCESO', 'EN_PAUSA']

function aPlanificada(orden: OrdenSimulada): OrdenPlanificada {
  const instalacion = base.instalaciones.find((i) => i.id === orden.idInstalacion)
  return {
    id: orden.id,
    numero: orden.numero,
    tipo: orden.idIncidente === null ? 'PREVENTIVA' : 'CORRECTIVA',
    estado: orden.estado,
    prioridad: orden.prioridad,
    instalacion: {
      id: orden.idInstalacion,
      codigo: instalacion?.codigo ?? '',
      nombre: instalacion?.nombre ?? '',
    },
    fechaEjecucion: orden.fechaEjecucion,
    fechaPrevista: orden.fechaPrevista ?? null,
    fechaLimite: orden.fechaLimite,
    slaDefinido: orden.fechaLimite !== null,
    vencida: estaVencida(orden),
  }
}

// Sin fecha límite, al final (NULLS LAST). Las fechas ISO se ordenan bien como texto.
const textoONulo = (a: string | null | undefined, b: string | null | undefined) =>
  a === b ? 0 : a == null ? 1 : b == null ? -1 : a.localeCompare(b)

const porDia = (a: OrdenSimulada, b: OrdenSimulada) =>
  textoONulo(a.fechaEjecucion, b.fechaEjecucion) ||
  textoONulo(a.fechaLimite, b.fechaLimite) ||
  a.id - b.id

const pendientes = (a: OrdenSimulada, b: OrdenSimulada) =>
  textoONulo(a.fechaLimite, b.fechaLimite) ||
  textoONulo(a.fechaPrevista, b.fechaPrevista) ||
  a.creadaEn.localeCompare(b.creadaEn) ||
  a.id - b.id

export const handlersPlanificacion = [
  http.get('/api/v1/planificacion', ({ request }) => {
    const rechazo = exigirJefatura()
    if (rechazo) return rechazo
    const parametro = new URL(request.url).searchParams.get('desde')
    if (!parametro || !/^\d{4}-\d{2}-\d{2}$/.test(parametro)) {
      return problema(400, 'validacion', 'Datos inválidos', 'Indicá la semana con «desde».')
    }
    const desde = lunesDe(parametro)
    const hasta = sumarDias(desde, 6)
    const dias = Array.from({ length: 7 }, (_, i) => sumarDias(desde, i))
    const hoy = hoyEnMontevideo()
    // Las atrasadas solo en la semana actual o una futura: antes de hoy y antes de la semana.
    const limiteAtrasadas = hasta < hoy ? null : desde < hoy ? desde : hoy

    const respuesta: PlanificacionSemanal = {
      desde,
      hasta,
      cuadrillas: base.cuadrillas
        .filter((c) => c.activa)
        .map((cuadrilla) => {
          const suyas = base.ordenes
            .filter((o) => o.idCuadrilla === cuadrilla.id && DE_LA_CUADRILLA.includes(o.estado))
            .sort(porDia)
          return {
            id: cuadrilla.id,
            nombre: cuadrilla.nombre,
            tecnicosActivos: base.usuarios.filter(
              (u) => u.rol === 'TECNICO' && u.activo && u.idCuadrilla === cuadrilla.id,
            ).length,
            dias: dias.map((fecha) => ({
              fecha,
              ordenes: suyas.filter((o) => o.fechaEjecucion === fecha).map(aPlanificada),
            })),
            atrasadas:
              limiteAtrasadas === null
                ? []
                : suyas
                    .filter((o) => o.fechaEjecucion !== null && o.fechaEjecucion < limiteAtrasadas)
                    .map(aPlanificada),
          }
        }),
      pendientesSinAsignar: base.ordenes
        .filter((o) => o.estado === 'PENDIENTE')
        .sort(pendientes)
        .map(aPlanificada),
    }
    return HttpResponse.json(respuesta)
  }),
]
