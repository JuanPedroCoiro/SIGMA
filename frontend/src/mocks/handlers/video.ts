import { http, HttpResponse } from 'msw/http'
import { TAMANIO_MAXIMO_VIDEO } from '../../features/ot/video'
import type { VideoIncidente } from '../../features/ot/types'
import { base, guardarBase, type VideoSimulado } from '../datos'
import { problema } from '../problemas'
import { archivosDelMultipart, noEncontrado, rechazoVerFotos } from './fotos'
import { rechazoJefaturaUOperador } from './pendientes'

// Video del incidente (#119), como VideoIncidenteController: lo suben Operador y Jefatura, uno por
// incidente; lo ven los mismos que ven las fotos, con la misma regla (rechazoVerFotos). El tipo se
// reconoce por el contenido. Los datos van en la base simulada; el contenido, solo en memoria:
// después de recargar, el contenido llega vacío. La duración no se controla, como en el backend.

const contenidos = new Map<number, { bytes: Uint8Array<ArrayBuffer>; tipo: string }>()

/** El tipo por los primeros bytes (TipoVideo.detectar en el backend), o null. */
export function detectarTipoVideo(bytes: Uint8Array): string | null {
  const texto = (desde: number, hasta: number) =>
    String.fromCharCode(...bytes.subarray(desde, hasta))
  if (bytes.length >= 12 && texto(4, 8) === 'ftyp') {
    return texto(8, 12) === 'qt  ' ? 'video/quicktime' : 'video/mp4'
  }
  if ([0x1a, 0x45, 0xdf, 0xa3].every((v, i) => bytes[i] === v)) return 'video/webm'
  return null
}

const videoInvalido = (detalle: string) =>
  problema(400, 'video-invalido', 'Regla de negocio no cumplida', detalle)

function respuesta(video: VideoSimulado): VideoIncidente {
  return {
    id: video.id,
    nombreOriginal: video.nombreOriginal,
    tipo: video.tipo,
    tamanioBytes: video.tamanioBytes,
    subidoEn: video.subidoEn,
    url: `/api/v1/incidentes/${video.idIncidente}/video/contenido`,
  }
}

function videoDe(idIncidente: number) {
  return base.videos.find((v) => v.idIncidente === idIncidente)
}

export const handlersVideo = [
  // En el orden del backend: rol, incidente, si ya tiene video, y recién después el archivo.
  http.post('/api/v1/incidentes/:id/video', async ({ params, request }) => {
    const rechazo = rechazoJefaturaUOperador()
    if (rechazo) return rechazo
    const idIncidente = Number(params.id)
    if (!base.incidentes.some((i) => i.id === idIncidente)) {
      return noEncontrado(`No existe el incidente ${idIncidente}.`)
    }
    if (videoDe(idIncidente)) {
      return problema(
        409,
        'video-ya-cargado',
        'Conflicto con el estado actual',
        'El incidente ya tiene un video. Admite uno solo.',
      )
    }
    const [archivo] = await archivosDelMultipart(request, 'video')
    if (!archivo) return videoInvalido('Elegí un video.')
    const nombre = archivo.nombre ? `«${archivo.nombre}»` : 'El video'
    const tamanio = archivo.bytes.byteLength
    if (tamanio === 0) return videoInvalido(`${nombre} está vacío.`)
    if (tamanio > TAMANIO_MAXIMO_VIDEO) return videoInvalido(`${nombre} supera los 50 MB.`)
    const tipo = detectarTipoVideo(archivo.bytes)
    if (!tipo) return videoInvalido(`${nombre} no es un video MP4, MOV ni WEBM.`)

    const video: VideoSimulado = {
      id: Math.max(0, ...base.videos.map((v) => v.id)) + 1,
      idIncidente,
      nombreOriginal: archivo.nombre || 'video',
      tipo,
      tamanioBytes: tamanio,
      subidoEn: new Date().toISOString(),
    }
    base.videos.push(video)
    contenidos.set(video.id, { bytes: archivo.bytes, tipo })
    guardarBase()
    return HttpResponse.json(respuesta(video), { status: 201 })
  }),

  http.get('/api/v1/incidentes/:id/video', ({ params }) => {
    const idIncidente = Number(params.id)
    const rechazo = rechazoVerFotos(idIncidente)
    if (rechazo) return rechazo
    const video = videoDe(idIncidente)
    if (!video) return noEncontrado('El incidente no tiene video.')
    return HttpResponse.json(respuesta(video))
  }),

  // Sin Range: devuelve el video entero (200). El backend sí responde por partes (206).
  http.get('/api/v1/incidentes/:id/video/contenido', ({ params }) => {
    const idIncidente = Number(params.id)
    const rechazo = rechazoVerFotos(idIncidente)
    if (rechazo) return rechazo
    const video = videoDe(idIncidente)
    if (!video) return noEncontrado('El incidente no tiene video.')
    const contenido = contenidos.get(video.id)
    return new HttpResponse(contenido?.bytes ?? new Uint8Array(0), {
      headers: { 'Content-Type': video.tipo },
    })
  }),
]
