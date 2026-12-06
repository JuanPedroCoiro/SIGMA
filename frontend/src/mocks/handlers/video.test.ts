import { describe, expect, it } from 'vitest'
import { cliente } from '../../shared/api/cliente'
import { obtenerProblemDetail, tipoProblema } from '../../shared/api/problemDetail'
import { base } from '../datos'

// La API simulada del video (#119) con las mismas reglas y errores que VideoIncidenteController.
// INC-0001 tiene la OT-0001, asignada a la cuadrilla Norte.
const ID_JEFATURA = 1
const ID_TECNICO_NORTE = 2
const ID_OPERADOR = 3
const ID_TECNICO_SUR = 11

const ID_INCIDENTE = 1

function mp4(tamanio = 32, marca = 'isom') {
  const bytes = new Uint8Array(tamanio)
  bytes.set(new TextEncoder().encode(`ftyp${marca}`), 4)
  return bytes
}

async function subir(
  bytes: Uint8Array<ArrayBuffer>,
  nombre = 'cruce.mp4',
  idIncidente = ID_INCIDENTE,
) {
  const formulario = new FormData()
  formulario.append('video', new File([bytes], nombre, { type: 'video/mp4' }))
  return cliente.post(`/incidentes/${idIncidente}/video`, formulario)
}

/** El status y el tipo del rechazo, o null si respondió bien. */
async function rechazo(pedido: Promise<unknown>) {
  try {
    await pedido
    return null
  } catch (error) {
    const problema = obtenerProblemDetail(error)
    return { status: problema?.status, tipo: tipoProblema(problema), detalle: problema?.detail }
  }
}

describe('API simulada: video del incidente (#119)', () => {
  it('operador_subeYSeVenSusDatos', async () => {
    base.idSesion = ID_OPERADOR
    const subido = await subir(mp4(), 'semaforo.mp4')
    expect(subido.status).toBe(201)
    expect(subido.data).toMatchObject({
      nombreOriginal: 'semaforo.mp4',
      tipo: 'video/mp4',
      url: `/api/v1/incidentes/${ID_INCIDENTE}/video/contenido`,
    })
    const datos = await cliente.get(`/incidentes/${ID_INCIDENTE}/video`)
    expect(datos.data).toMatchObject({ nombreOriginal: 'semaforo.mp4' })
  })

  it('movYWebm_porElContenido', async () => {
    base.idSesion = ID_JEFATURA
    expect((await subir(mp4(32, 'qt  '), 'a.mp4', 1)).data.tipo).toBe('video/quicktime')
    const webm = new Uint8Array([0x1a, 0x45, 0xdf, 0xa3, 1, 2])
    expect((await subir(webm, 'b.mp4', 2)).data.tipo).toBe('video/webm')
  })

  it('segundoVideo_409', async () => {
    base.idSesion = ID_OPERADOR
    await subir(mp4())
    expect(await rechazo(subir(mp4()))).toEqual({
      status: 409,
      tipo: 'video-ya-cargado',
      detalle: 'El incidente ya tiene un video. Admite uno solo.',
    })
  })

  it('firmaInvalida_400', async () => {
    base.idSesion = ID_OPERADOR
    const jpeg = new Uint8Array([0xff, 0xd8, 0xff, 0xe0, 0, 0, 0, 0, 0, 0, 0, 0])
    expect(await rechazo(subir(jpeg, 'trucho.mp4'))).toEqual({
      status: 400,
      tipo: 'video-invalido',
      detalle: '«trucho.mp4» no es un video MP4, MOV ni WEBM.',
    })
  })

  it('masDe50Mb_400', async () => {
    base.idSesion = ID_OPERADOR
    expect(await rechazo(subir(mp4(50 * 1024 * 1024 + 1), 'largo.mp4'))).toEqual({
      status: 400,
      tipo: 'video-invalido',
      detalle: '«largo.mp4» supera los 50 MB.',
    })
  })

  it('tecnico_403AlSubir', async () => {
    base.idSesion = ID_TECNICO_NORTE
    expect((await rechazo(subir(mp4())))?.status).toBe(403)
  })

  it('sinVideo_404', async () => {
    base.idSesion = ID_OPERADOR
    expect(await rechazo(cliente.get(`/incidentes/${ID_INCIDENTE}/video`))).toMatchObject({
      status: 404,
      tipo: 'no-encontrado',
    })
  })

  it('tecnico_mismaReglaQueLasFotos', async () => {
    base.idSesion = ID_OPERADOR
    await subir(mp4())

    // Desde #112, un técnico ve cualquier OT en solo lectura: también el video de otra cuadrilla
    for (const tecnico of [ID_TECNICO_NORTE, ID_TECNICO_SUR]) {
      base.idSesion = tecnico
      expect((await cliente.get(`/incidentes/${ID_INCIDENTE}/video`)).status).toBe(200)
      expect((await cliente.get(`/incidentes/${ID_INCIDENTE}/video/contenido`)).status).toBe(200)
    }
  })
})
