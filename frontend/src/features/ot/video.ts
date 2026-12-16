import { obtenerProblemDetail } from '../../shared/api/problemDetail'
import { leerDuracionVideo } from './duracionVideo'

// Video del incidente (#119). Los mismos límites que VideoIncidenteService en el backend, más la
// duración, que el backend no controla (haría falta ffprobe). El tipo se controla acá por lo que
// informa el navegador; el backend vuelve a validar por el contenido.

export const TAMANIO_MAXIMO_VIDEO = 50 * 1024 * 1024
export const DURACION_MAXIMA_VIDEO = 60
export const TIPOS_VIDEO: readonly string[] = ['video/mp4', 'video/quicktime', 'video/webm']

/** Un video elegido en el registro, ya validado. */
export type VideoElegido = {
  archivo: File
  /** En segundos, o null si el navegador no la pudo leer. */
  duracion: number | null
}

/**
 * Valida el video antes de subirlo: tipo, tamaño y duración. Devuelve el video elegido o el motivo
 * del rechazo. Si el navegador no puede leer la duración (por ejemplo, un MOV en HEVC en Chrome),
 * se acepta igual: el tope de 50 MB sigue valiendo.
 */
export async function validarVideo(
  archivo: File,
): Promise<{ video: VideoElegido; error: null } | { video: null; error: string }> {
  const nombre = `«${archivo.name}»`
  const rechazo = (error: string) => ({ video: null, error }) as const
  if (!TIPOS_VIDEO.includes(archivo.type)) {
    return rechazo(`${nombre} no es un video MP4, MOV ni WEBM.`)
  }
  if (archivo.size === 0) return rechazo(`${nombre} está vacío.`)
  if (archivo.size > TAMANIO_MAXIMO_VIDEO) return rechazo(`${nombre} supera los 50 MB.`)
  const duracion = await leerDuracionVideo(archivo)
  // Se redondea: un video grabado de 60 s suele durar unas centésimas más.
  if (duracion !== null && Math.round(duracion) > DURACION_MAXIMA_VIDEO) {
    return rechazo(
      `${nombre} dura ${textoDuracion(duracion)}: el máximo es ${DURACION_MAXIMA_VIDEO} segundos.`,
    )
  }
  return { video: { archivo, duracion }, error: null }
}

/** «45 s» o «1 min 30 s». */
export function textoDuracion(segundos: number) {
  const total = Math.round(segundos)
  const minutos = Math.floor(total / 60)
  const resto = total % 60
  if (minutos === 0) return `${resto} s`
  return resto === 0 ? `${minutos} min` : `${minutos} min ${resto} s`
}

/** «12,5 MB». */
export function textoTamanio(bytes: number) {
  const megas = bytes / (1024 * 1024)
  return `${megas.toLocaleString('es-UY', { maximumFractionDigits: 1 })} MB`
}

/** El motivo de un rechazo al subir, tal como lo explica el backend. */
export function mensajeErrorVideo(error: unknown) {
  return obtenerProblemDetail(error)?.detail ?? 'Volvé a intentar en unos minutos.'
}
