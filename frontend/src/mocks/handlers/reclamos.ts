import { http, HttpResponse } from 'msw/http'
import type {
  InstalacionReclamo,
  MotivoDescarte,
  ReclamoDetalle,
  ReclamoPorRevisar,
} from '../../features/reclamos/types'
import { base, guardarBase, type ReclamoSimulado } from '../datos'
import type { DatosIncidente } from '../../features/ot/types'
import { MARCADOR, noEncontrado } from './fotos'
import { registrarSimulado } from './incidentes'
import { rechazoJefaturaUOperador } from './pendientes'
import { problema } from '../problemas'

// Bandeja de reclamos (#186), como ReclamoController: Operador y Jefatura. El orden es el de
// BandejaReclamosService: del que la persona confirmó hace más tiempo al más nuevo.

const TAMANIO_POR_DEFECTO = 20

function instalacion(id: number | null): InstalacionReclamo | null {
  const encontrada = base.instalaciones.find((i) => i.id === id)
  return encontrada
    ? {
        id: encontrada.id,
        codigo: encontrada.codigo,
        nombre: encontrada.nombre,
        latitud: encontrada.latitud,
        longitud: encontrada.longitud,
      }
    : null
}

function aFila(reclamo: ReclamoSimulado): ReclamoPorRevisar {
  const suya = instalacion(reclamo.idInstalacion)
  return {
    id: reclamo.id,
    numero: reclamo.numero,
    canal: reclamo.canal,
    confirmadoEn: reclamo.confirmadoEn ?? '',
    descripcion: reclamo.descripcion,
    codigoInstalacion: suya?.codigo ?? null,
    nombreInstalacion: suya?.nombre ?? null,
    direccion: reclamo.direccion,
    categoriaPropuesta:
      base.categorias.find((c) => c.id === reclamo.idCategoriaPropuesta)?.nombre ?? null,
    cantidadFotos: reclamo.idsFotos.length,
  }
}

function incidenteDe(reclamo: ReclamoSimulado) {
  const incidente = base.incidentes.find((i) => i.id === reclamo.idIncidente)
  return incidente ? { id: incidente.id, numero: incidente.numero } : null
}

function aDetalle(reclamo: ReclamoSimulado): ReclamoDetalle {
  const categoria = base.categorias.find((c) => c.id === reclamo.idCategoriaPropuesta)
  return {
    id: reclamo.id,
    numero: reclamo.numero,
    canal: reclamo.canal,
    estado: reclamo.estado,
    confirmadoEn: reclamo.confirmadoEn,
    descripcion: reclamo.descripcion,
    instalacion: instalacion(reclamo.idInstalacion),
    latitud: reclamo.latitud,
    longitud: reclamo.longitud,
    direccion: reclamo.direccion,
    propuesta: {
      categoria: categoria ? { id: categoria.id, nombre: categoria.nombre } : null,
      instalacion: instalacion(reclamo.idInstalacionPropuesta),
      fotoEsSemaforo: reclamo.fotoEsSemaforo,
    },
    mensajes: reclamo.mensajes,
    idsFotos: reclamo.idsFotos,
    incidente: incidenteDe(reclamo),
  }
}

const buscar = (id: unknown) => base.reclamos.find((r) => r.id === Number(id))

export const handlersReclamos = [
  http.get('/api/v1/reclamos', ({ request }) => {
    const rechazo = rechazoJefaturaUOperador()
    if (rechazo) return rechazo
    const url = new URL(request.url)
    const estado = url.searchParams.get('estado')
    const pagina = Math.max(0, Number(url.searchParams.get('page') ?? 0))
    const tamanio =
      Number(url.searchParams.get('size') ?? TAMANIO_POR_DEFECTO) || TAMANIO_POR_DEFECTO
    const filas = base.reclamos
      .filter((r) => r.estado === estado)
      .sort((a, b) => (a.confirmadoEn ?? '').localeCompare(b.confirmadoEn ?? '') || a.id - b.id)
      .map(aFila)
    return HttpResponse.json({
      contenido: filas.slice(pagina * tamanio, (pagina + 1) * tamanio),
      pagina,
      tamanio,
      totalElementos: filas.length,
      totalPaginas: Math.ceil(filas.length / tamanio),
    })
  }),

  http.get('/api/v1/reclamos/:id', ({ params }) => {
    const rechazo = rechazoJefaturaUOperador()
    if (rechazo) return rechazo
    const reclamo = buscar(params.id)
    if (!reclamo) return noEncontrado(`No existe el reclamo ${String(params.id)}.`)
    return HttpResponse.json(aDetalle(reclamo))
  }),

  http.get('/api/v1/reclamos/:id/fotos/:idFoto', ({ params }) => {
    const rechazo = rechazoJefaturaUOperador()
    if (rechazo) return rechazo
    const reclamo = buscar(params.id)
    if (!reclamo?.idsFotos.includes(Number(params.idFoto))) {
      return noEncontrado(`No existe la foto ${String(params.idFoto)} del reclamo.`)
    }
    return new HttpResponse(MARCADOR, { headers: { 'Content-Type': 'image/svg+xml' } })
  }),

  http.post('/api/v1/reclamos/:id/convertir', async ({ params, request }) => {
    const rechazo = rechazoJefaturaUOperador()
    if (rechazo) return rechazo
    const reclamo = buscar(params.id)
    if (!reclamo) return noEncontrado(`No existe el reclamo ${String(params.id)}.`)
    if (reclamo.estado !== 'POR_REVISAR') {
      return problema(400, 'transicion-invalida', 'Transición inválida', 'Ya se decidió.')
    }
    const datos = (await request.json()) as Partial<DatosIncidente>
    const respuesta = registrarSimulado({ ...datos, origen: 'MENSAJERIA' })
    if (respuesta.status === 201) {
      reclamo.estado = 'CONVERTIDO'
      reclamo.idIncidente = base.incidentes.at(-1)?.id
      guardarBase()
    }
    return respuesta
  }),

  http.post('/api/v1/reclamos/:id/descartar', async ({ params, request }) => {
    const rechazo = rechazoJefaturaUOperador()
    if (rechazo) return rechazo
    const reclamo = buscar(params.id)
    if (!reclamo) return noEncontrado(`No existe el reclamo ${String(params.id)}.`)
    const { motivo, detalle } = (await request.json()) as {
      motivo?: MotivoDescarte
      detalle?: string
    }
    if (!motivo) {
      return problema(400, 'validacion', 'Datos inválidos', 'Elegí el motivo del descarte.')
    }
    if (motivo === 'OTRO' && !detalle?.trim()) {
      return problema(400, 'regla-negocio', 'Regla de negocio', 'Indicá el motivo del descarte.')
    }
    if (reclamo.estado !== 'POR_REVISAR') {
      return problema(400, 'transicion-invalida', 'Transición inválida', 'Ya se decidió.')
    }
    reclamo.estado = 'DESCARTADO'
    guardarBase()
    return HttpResponse.json(aDetalle(reclamo))
  }),
]
