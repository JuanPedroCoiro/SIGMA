import { http, HttpResponse } from 'msw/http'
import type { ColorMapa, InstalacionEnMapa } from '../../features/activos/types'
import { base, type InstalacionSimulada } from '../datos'
import { sinPermiso, sinSesion, usuarioEnSesion } from '../problemas'
import { EN_CURSO } from './instalaciones'

// Estado de las instalaciones para el mapa (HU-11, CU-20), como MapaInstalacionesLectura (#146):
// Jefatura, Operador y Técnico. El color se calcula con los datos simulados en cada pedido.

type Situacion = 'VENCIDA' | 'EN_PLAZO' | 'EN_ESPERA'

type Falla = { situacion: Situacion; limite: string | null }

/**
 * Las fallas abiertas de la instalación. Una OT correctiva en curso en pausa por un tercero o un
 * incidente en espera de un tercero no vencen hasta reanudar; si no, vence si su fecha límite ya
 * pasó (estricto), y sin SLA está en plazo. Las preventivas no son fallas.
 */
function fallasDe(instalacion: InstalacionSimulada, ahora: number): Falla[] {
  const ordenes = base.ordenes
    .filter(
      (o) =>
        o.idInstalacion === instalacion.id && o.idIncidente !== null && EN_CURSO.includes(o.estado),
    )
    .map((o): Falla => {
      const enEspera = o.pausas.some((p) => p.fin === null && p.motivo === 'TERCERO')
      if (enEspera) return { situacion: 'EN_ESPERA', limite: null }
      const vencida = o.fechaLimite !== null && new Date(o.fechaLimite).getTime() < ahora
      return { situacion: vencida ? 'VENCIDA' : 'EN_PLAZO', limite: o.fechaLimite }
    })
  const incidentes = base.incidentes
    .filter((i) => i.idInstalacion === instalacion.id && i.estado === 'EN_ESPERA_TERCERO')
    .map((): Falla => ({ situacion: 'EN_ESPERA', limite: null }))
  return [...ordenes, ...incidentes]
}

/** Como ColorMapa.de: gana la más grave. */
function colorDe(fallas: Falla[]): ColorMapa {
  const hay = (situacion: Situacion) => fallas.some((f) => f.situacion === situacion)
  if (hay('VENCIDA')) return 'ROJO'
  if (hay('EN_PLAZO')) return 'AMARILLO'
  if (hay('EN_ESPERA')) return 'GRIS'
  return 'VERDE'
}

/** La fecha límite más próxima de las que corren, o null. */
function proximoVencimiento(fallas: Falla[]): string | null {
  const limites = fallas
    .map((f) => f.limite)
    .filter((l): l is string => l !== null)
    .sort((a, b) => new Date(a).getTime() - new Date(b).getTime())
  return limites[0] ?? null
}

export const handlersMapa = [
  http.get('/api/v1/mapa/instalaciones', () => {
    const usuario = usuarioEnSesion()
    if (!usuario) return sinSesion()
    if (!['JEFATURA', 'OPERADOR', 'TECNICO'].includes(usuario.rol)) return sinPermiso()
    const ahora = Date.now()
    const respuesta: InstalacionEnMapa[] = base.instalaciones
      .filter((i) => i.activa !== false)
      .sort((a, b) => a.codigo.localeCompare(b.codigo))
      .map((i) => {
        const fallas = fallasDe(i, ahora)
        return {
          id: i.id,
          codigo: i.codigo,
          nombre: i.nombre,
          rutaZona: i.rutaZona,
          latitud: i.latitud,
          longitud: i.longitud,
          color: colorDe(fallas),
          fallasAbiertas: fallas.length,
          proximoVencimiento: proximoVencimiento(fallas),
        }
      })
    return HttpResponse.json(respuesta)
  }),
]
