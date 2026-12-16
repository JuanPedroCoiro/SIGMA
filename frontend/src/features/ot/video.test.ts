import { beforeEach, describe, expect, it, vi } from 'vitest'
import { leerDuracionVideo } from './duracionVideo'
import { textoDuracion, validarVideo } from './video'

function video(nombre = 'cruce.mp4', tipo = 'video/mp4', tamanio = 1024) {
  const archivo = new File([new Uint8Array(8)], nombre, { type: tipo })
  Object.defineProperty(archivo, 'size', { value: tamanio })
  return archivo
}

describe('validar el video del incidente (#119)', () => {
  beforeEach(() => {
    vi.mocked(leerDuracionVideo).mockReset().mockResolvedValue(30)
  })

  it('mp4MovYWebm_deHasta60s_seAceptanConSuDuracion', async () => {
    for (const tipo of ['video/mp4', 'video/quicktime', 'video/webm']) {
      const resultado = await validarVideo(video('v', tipo))
      expect(resultado.error).toBeNull()
      expect(resultado.video?.duracion).toBe(30)
    }
  })

  it('otroTipo_seRechazaSinLeerLaDuracion', async () => {
    const resultado = await validarVideo(video('clip.avi', 'video/x-msvideo'))
    expect(resultado.error).toBe('«clip.avi» no es un video MP4, MOV ni WEBM.')
    expect(leerDuracionVideo).not.toHaveBeenCalled()
  })

  it('vacio_seRechaza', async () => {
    expect((await validarVideo(video('v.mp4', 'video/mp4', 0))).error).toBe('«v.mp4» está vacío.')
  })

  it('masDe50Mb_seRechaza', async () => {
    const resultado = await validarVideo(video('largo.mp4', 'video/mp4', 50 * 1024 * 1024 + 1))
    expect(resultado.error).toBe('«largo.mp4» supera los 50 MB.')
  })

  it('justo50Mb_seAcepta', async () => {
    expect((await validarVideo(video('v.mp4', 'video/mp4', 50 * 1024 * 1024))).error).toBeNull()
  })

  it('masDe60s_seRechazaConLaDuracion', async () => {
    vi.mocked(leerDuracionVideo).mockResolvedValue(95)
    expect((await validarVideo(video())).error).toBe(
      '«cruce.mp4» dura 1 min 35 s: el máximo es 60 segundos.',
    )
  })

  it('60sConCentesimas_seAcepta', async () => {
    vi.mocked(leerDuracionVideo).mockResolvedValue(60.04)
    expect((await validarVideo(video())).error).toBeNull()
  })

  it('sinDuracionLegible_seAceptaIgual', async () => {
    // Por ejemplo, un MOV en HEVC en Chrome: el tope de 50 MB sigue valiendo.
    vi.mocked(leerDuracionVideo).mockResolvedValue(null)
    const resultado = await validarVideo(video('iphone.mov', 'video/quicktime'))
    expect(resultado.error).toBeNull()
    expect(resultado.video?.duracion).toBeNull()
  })

  it('textoDuracion', () => {
    expect(textoDuracion(45.4)).toBe('45 s')
    expect(textoDuracion(60)).toBe('1 min')
    expect(textoDuracion(90)).toBe('1 min 30 s')
  })
})
