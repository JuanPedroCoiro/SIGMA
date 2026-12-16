import { afterEach, describe, expect, it, vi } from 'vitest'

// setup.ts simula este módulo para el resto de los tests; acá se prueba el real, con un <video>
// falso que dispara sus eventos al recibir el src (jsdom no carga videos).
const { leerDuracionVideo } =
  await vi.importActual<typeof import('./duracionVideo')>('./duracionVideo')

type Evento = 'loadedmetadata' | 'error'

/** Hace que el próximo <video> creado dispare `evento` con esa duración al recibir el src. */
function videoQueDispara(evento: Evento, duracion = Number.NaN) {
  const crear = document.createElement.bind(document)
  vi.spyOn(document, 'createElement').mockImplementation((etiqueta: string) => {
    const elemento = crear(etiqueta)
    if (etiqueta !== 'video') return elemento
    Object.defineProperty(elemento, 'duration', { get: () => duracion })
    Object.defineProperty(elemento, 'src', {
      set: () => {
        const video = elemento as HTMLVideoElement
        queueMicrotask(() =>
          evento === 'loadedmetadata'
            ? video.onloadedmetadata?.(new Event(evento))
            : video.onerror?.(new Event(evento)),
        )
      },
    })
    return elemento
  })
}

const archivo = new File([new Uint8Array(8)], 'cruce.mp4', { type: 'video/mp4' })

describe('leer la duración del video (#119)', () => {
  afterEach(() => {
    vi.restoreAllMocks()
  })

  it('conMetadata_devuelveLaDuracionYLiberaLaUrl', async () => {
    videoQueDispara('loadedmetadata', 42.5)
    vi.mocked(URL.revokeObjectURL).mockClear()

    expect(await leerDuracionVideo(archivo)).toBe(42.5)
    expect(URL.revokeObjectURL).toHaveBeenCalledTimes(1)
  })

  it('siElNavegadorNoLaPuedeLeer_null', async () => {
    // Por ejemplo, un MOV en HEVC en Chrome.
    videoQueDispara('error')
    expect(await leerDuracionVideo(archivo)).toBeNull()
  })

  it('duracionInfinita_null', async () => {
    // Algunos WEBM grabados en el navegador no traen la duración en la cabecera.
    videoQueDispara('loadedmetadata', Number.POSITIVE_INFINITY)
    expect(await leerDuracionVideo(archivo)).toBeNull()
  })
})
