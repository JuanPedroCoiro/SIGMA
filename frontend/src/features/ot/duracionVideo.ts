/** Si el navegador no carga la metadata en este tiempo, no se sabe la duración. */
const ESPERA_METADATA_MS = 10_000

/**
 * La duración del video en segundos, leída de su metadata con un `<video>` que no se muestra. Es
 * null si el navegador no la puede leer: por ejemplo, un MOV en HEVC en Chrome, o un WEBM grabado
 * en el navegador sin duración en la cabecera. Aparte de video.ts para poder simularla en los tests
 * (jsdom no carga videos).
 */
export function leerDuracionVideo(archivo: File): Promise<number | null> {
  return new Promise((resolve) => {
    const video = document.createElement('video')
    const url = URL.createObjectURL(archivo)
    let terminado = false
    const terminar = (duracion: number | null) => {
      if (terminado) return
      terminado = true
      clearTimeout(espera)
      video.onloadedmetadata = null
      video.onerror = null
      URL.revokeObjectURL(url)
      resolve(duracion !== null && Number.isFinite(duracion) ? duracion : null)
    }
    const espera = setTimeout(() => terminar(null), ESPERA_METADATA_MS)
    video.preload = 'metadata'
    video.muted = true
    video.onloadedmetadata = () => terminar(video.duration)
    video.onerror = () => terminar(null)
    video.src = url
  })
}
