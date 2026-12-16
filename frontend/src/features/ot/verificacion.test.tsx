import { fireEvent, screen, waitFor, within } from '@testing-library/react'
import { describe, expect, it } from 'vitest'
import { base, type FotoCierreSimulada } from '../../mocks/datos'
import { cliente } from '../../shared/api/cliente'
import { obtenerProblemDetail, tipoProblema } from '../../shared/api/problemDetail'
import { renderizarRuta } from '../../test/renderizarRuta'
import type { MomentoFoto } from './types'

// Verificación remota antes de validar (#140, HU-09, CU-5 3b). Datos de la API simulada:
// - OT-0004: cerrada técnicamente por Cuadrilla Norte, sin fotos ni verificación, de un incidente de
//   monitoreo.
// - OT-0007: cerrada técnicamente, de un reclamo: no lleva verificación (#167).
// - OT-0002: en pausa, de un incidente de monitoreo (no se puede verificar todavía).
const ID_JEFATURA = 1
const ID_TECNICO_NORTE = 2
const ID_OPERADOR = 3

function orden(id: number) {
  return base.ordenes.find((o) => o.id === id)!
}

/** Las fotos Antes y Después del cierre, para que validar no advierta por las fotos (3a). */
function conLasFotos() {
  ;(['ANTES', 'DESPUES'] as MomentoFoto[]).forEach((momento, i) => {
    const foto: FotoCierreSimulada = {
      id: base.fotosCierre.length + 100 + i,
      idOrdenTrabajo: 4,
      nombreOriginal: `${momento.toLowerCase()}.jpg`,
      tipo: 'image/jpeg',
      tamanioBytes: 1024,
      subidaEn: orden(4).cierre!.cerradaEn,
      momento,
    }
    base.fotosCierre.push(foto)
  })
}

function verificadaComunica() {
  orden(4).verificacion = {
    resultado: 'COMUNICA',
    comentario: null,
    verificadaEn: orden(4).cierre!.cerradaEn,
  }
}

async function verificar(boton: 'Comunica' | 'No comunica', comentario?: string) {
  fireEvent.click(await screen.findByRole('button', { name: boton }))
  const dialogo = await screen.findByRole('dialog', { name: `${boton}: OT-0004` })
  if (comentario) {
    fireEvent.change(within(dialogo).getByLabelText('Comentario (opcional)'), {
      target: { value: comentario },
    })
  }
  fireEvent.click(within(dialogo).getByRole('button', { name: 'Confirmar' }))
  return dialogo
}

async function abrirValidacion() {
  fireEvent.click(await screen.findByRole('button', { name: 'Validar' }))
  return screen.findByRole('dialog', { name: 'Validar OT-0004' })
}

/** El status y el tipo del rechazo, o null si respondió bien. */
async function rechazo(pedido: Promise<unknown>) {
  try {
    await pedido
    return null
  } catch (error) {
    const problema = obtenerProblemDetail(error)
    return { status: problema?.status, tipo: tipoProblema(problema) }
  }
}

describe('verificación remota desde el detalle (HU-09, CU-5 3b)', () => {
  it('operador_comunicaConComentario_quedaEnElDetalleYSigueCerrada', async () => {
    base.idSesion = ID_OPERADOR
    renderizarRuta('/ordenes/4')
    const cierre = await screen.findByRole('region', { name: 'Cierre técnico' })
    expect(within(cierre).getByText('Sin verificar', { selector: 'dd' })).toBeVisible()

    await verificar('Comunica', '  Responde al ping  ')

    expect(await within(cierre).findByText(/^Comunica \(.+\): Responde al ping$/)).toBeVisible()
    expect(orden(4).estado).toBe('CERRADA_TECNICA')
    expect(orden(4).verificacion).toMatchObject({
      resultado: 'COMUNICA',
      comentario: 'Responde al ping',
    })
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
  })

  it('operador_noComunica_laOtVuelveALaCuadrillaConElMotivo', async () => {
    base.idSesion = ID_OPERADOR
    renderizarRuta('/ordenes/4')

    await verificar('No comunica')

    await waitFor(() => expect(orden(4).estado).toBe('ASIGNADA'))
    expect(orden(4).idCuadrilla).toBe(1)
    expect(orden(4).observacion?.motivo).toBe('Verificación remota: no comunica.')
    await waitFor(() =>
      expect(screen.queryByRole('button', { name: 'No comunica' })).not.toBeInTheDocument(),
    )
  })

  it('noComunicaConComentario_laCuadrillaLoVeEnElMotivo', async () => {
    base.idSesion = ID_OPERADOR
    renderizarRuta('/ordenes/4')

    await verificar('No comunica', 'Sin respuesta desde las 10')

    await waitFor(() =>
      expect(orden(4).observacion?.motivo).toBe(
        'Verificación remota: no comunica. Sin respuesta desde las 10',
      ),
    )
  })

  it('tecnico_veElCierrePeroNoVerifica', async () => {
    base.idSesion = ID_TECNICO_NORTE
    renderizarRuta('/ordenes/4')

    expect(await screen.findByRole('region', { name: 'Cierre técnico' })).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Comunica' })).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'No comunica' })).not.toBeInTheDocument()
  })

  it('jefatura_tambienPuedeVerificar', async () => {
    base.idSesion = ID_JEFATURA
    renderizarRuta('/ordenes/4')

    await verificar('Comunica')

    await waitFor(() => expect(orden(4).verificacion?.resultado).toBe('COMUNICA'))
  })

  it('otEnPausa_noMuestraLosBotones', async () => {
    base.idSesion = ID_OPERADOR
    renderizarRuta('/ordenes/2')

    expect(await screen.findByRole('heading', { name: 'Orden OT-0002' })).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Comunica' })).not.toBeInTheDocument()
  })

  it('reclamoCerrada_noMuestraLosBotones', async () => {
    base.idSesion = ID_OPERADOR
    renderizarRuta('/ordenes/7')

    expect(await screen.findByRole('region', { name: 'Cierre técnico' })).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Comunica' })).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'No comunica' })).not.toBeInTheDocument()
  })

  it('preventivaCerrada_noMuestraLosBotones', async () => {
    base.idSesion = ID_OPERADOR
    Object.assign(orden(4), { idIncidente: null, inicioSla: null, prioridad: null })
    renderizarRuta('/ordenes/4')

    expect(await screen.findByRole('region', { name: 'Cierre técnico' })).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Comunica' })).not.toBeInTheDocument()
  })
})

describe('validar sin la verificación remota (HU-09, CU-5 3b)', () => {
  it('sinVerificar_avisaYPideElMotivoAntesDeValidar', async () => {
    base.idSesion = ID_JEFATURA
    conLasFotos()
    renderizarRuta('/ordenes/4')
    expect(await screen.findByText('Nadie verificó todavía que el cruce comunique.')).toBeVisible()

    const dialogo = await abrirValidacion()
    fireEvent.click(within(dialogo).getByRole('button', { name: 'Confirmar validación' }))

    expect(
      await within(dialogo).findByText('Indicá por qué validás sin la verificación remota.'),
    ).toBeVisible()
    expect(orden(4).estado).toBe('CERRADA_TECNICA')

    fireEvent.change(within(dialogo).getByLabelText(/Indicá por qué validás igual/), {
      target: { value: '  El cruce no tiene enlace  ' },
    })
    fireEvent.click(within(dialogo).getByRole('button', { name: 'Confirmar validación' }))

    await waitFor(() => expect(orden(4).estado).toBe('VALIDADA'))
    expect(orden(4).motivoSinVerificacion).toBe('El cruce no tiene enlace')
    expect(
      await screen.findByText('Sin verificar. Se validó igual: El cruce no tiene enlace'),
    ).toBeVisible()
  })

  it('verificadaComunica_noPideElMotivo', async () => {
    base.idSesion = ID_JEFATURA
    conLasFotos()
    verificadaComunica()
    renderizarRuta('/ordenes/4')

    const dialogo = await abrirValidacion()
    expect(within(dialogo).queryByRole('textbox')).not.toBeInTheDocument()
    fireEvent.click(within(dialogo).getByRole('button', { name: 'Confirmar validación' }))

    await waitFor(() => expect(orden(4).estado).toBe('VALIDADA'))
    expect(orden(4).motivoSinVerificacion).toBeNull()
  })

  it('elServidorDiceQueFaltaLaVerificacion_pideElMotivoYValida', async () => {
    base.idSesion = ID_JEFATURA
    conLasFotos()
    verificadaComunica()
    renderizarRuta('/ordenes/4')
    const dialogo = await abrirValidacion()
    // Entre que se cargó el detalle y se confirma, la verificación ya no vale (otro cierre).
    orden(4).verificacion = null

    fireEvent.click(within(dialogo).getByRole('button', { name: 'Confirmar validación' }))

    const motivo = await within(dialogo).findByLabelText(/Indicá por qué validás igual/)
    expect(orden(4).estado).toBe('CERRADA_TECNICA')
    fireEvent.change(motivo, { target: { value: 'Sin enlace' } })
    fireEvent.click(within(dialogo).getByRole('button', { name: 'Confirmar validación' }))

    await waitFor(() => expect(orden(4).estado).toBe('VALIDADA'))
  })
})

describe('API simulada: verificación (#140)', () => {
  const pedir = (cuerpo: unknown, id = 4) => cliente.post(`/ordenes/${id}/verificacion`, cuerpo)

  it('tecnico_403', async () => {
    base.idSesion = ID_TECNICO_NORTE
    expect((await rechazo(pedir({ resultado: 'COMUNICA' })))?.status).toBe(403)
    expect(orden(4).verificacion ?? null).toBeNull()
  })

  it('sinResultado_400', async () => {
    base.idSesion = ID_OPERADOR
    expect(await rechazo(pedir({ comentario: 'Hola' }))).toEqual({
      status: 400,
      tipo: 'validacion',
    })
  })

  it('otNoCerrada_400TransicionInvalida', async () => {
    base.idSesion = ID_OPERADOR
    expect(await rechazo(pedir({ resultado: 'COMUNICA' }, 2))).toEqual({
      status: 400,
      tipo: 'transicion-invalida',
    })
  })

  it('reclamo_409VerificacionNoAplica', async () => {
    base.idSesion = ID_OPERADOR
    expect(await rechazo(pedir({ resultado: 'COMUNICA' }, 7))).toEqual({
      status: 409,
      tipo: 'verificacion-no-aplica',
    })
    expect(orden(7).verificacion ?? null).toBeNull()
  })

  it('reclamo_validarSinMotivo_quedaValidada', async () => {
    base.idSesion = ID_JEFATURA
    const { data } = await cliente.post('/ordenes/7/validar', { aceptarSinFotos: true })
    expect(data).toMatchObject({
      estado: 'VALIDADA',
      requiereVerificacion: false,
      motivoSinVerificacion: null,
    })
  })

  it('validarSinVerificacionNiMotivo_409', async () => {
    base.idSesion = ID_JEFATURA
    expect(await rechazo(cliente.post('/ordenes/4/validar', { aceptarSinFotos: true }))).toEqual({
      status: 409,
      tipo: 'verificacion-faltante',
    })
  })
})
