import { fireEvent, screen, waitFor, within } from '@testing-library/react'
import { beforeEach, describe, expect, it } from 'vitest'
import { base, type FotoCierreSimulada } from '../../mocks/datos'
import { renderizarRuta } from '../../test/renderizarRuta'
import type { MomentoFoto } from './types'

// Datos de la API simulada (src/mocks/datos.ts):
// - OT-0004: cerrada técnicamente por Cuadrilla Norte hace 70 h, en INST-001, sin SLA y sin fotos
//   del cierre. Es de un incidente de monitoreo: lleva la verificación remota.
// - OT-0007: cerrada técnicamente por Norte hace 28 h, en INST-006, sin fotos. Es de un reclamo: se
//   valida sin la verificación remota (#167).
// - OT-0001: asignada a Norte (no se puede validar).
const ID_JEFATURA = 1
const ID_TECNICO_NORTE = 2
const ID_OPERADOR = 3

function orden(id: number) {
  return base.ordenes.find((o) => o.id === id)!
}

function fotoDelCierre(momento: MomentoFoto, subidaEn = orden(4).cierre!.cerradaEn) {
  const foto: FotoCierreSimulada = {
    id: base.fotosCierre.length + 100,
    idOrdenTrabajo: 4,
    nombreOriginal: `${momento.toLowerCase()}.jpg`,
    tipo: 'image/jpeg',
    tamanioBytes: 1024,
    subidaEn,
    momento,
  }
  base.fotosCierre.push(foto)
  return foto
}

/** El Operador ya verificó que el cruce comunica (3b): validar no pide el motivo. */
function verificadaComunica() {
  orden(4).verificacion = {
    resultado: 'COMUNICA',
    comentario: null,
    verificadaEn: orden(4).cierre!.cerradaEn,
  }
}

async function abrirValidacion() {
  fireEvent.click(await screen.findByRole('button', { name: 'Validar' }))
  return screen.findByRole('dialog', { name: 'Validar OT-0004' })
}

describe('OTs por validar (HU-09, CU-5 paso 1)', () => {
  it('jefatura_veLaListaConLasCerradasYEntraAlDetalle', async () => {
    base.idSesion = ID_JEFATURA
    renderizarRuta('/por-validar')

    const tabla = await screen.findByRole('table', { name: 'OTs por validar' })
    const filas = within(tabla).getAllByRole('row').slice(1)
    expect(filas).toHaveLength(2)
    expect(filas[0]).toHaveTextContent('OT-0004')
    expect(filas[1]).toHaveTextContent('OT-0007')
    expect(filas[0]).toHaveTextContent('INST-001')
    expect(filas[0]).toHaveTextContent('Cuadrilla Norte')
    expect(filas[0]).toHaveTextContent('Sin SLA')
    expect(screen.getByRole('link', { name: 'Por validar' })).toBeVisible()

    fireEvent.click(within(filas[0]).getByRole('link', { name: 'OT-0004' }))

    expect(await screen.findByRole('heading', { name: 'Orden OT-0004' })).toBeInTheDocument()
  })

  it('cumplimiento_dentroYFueraDelPlazo', async () => {
    base.idSesion = ID_JEFATURA
    const cerrada = new Date(orden(4).cierre!.cerradaEn).getTime()
    orden(4).fechaLimite = new Date(cerrada - 60_000).toISOString()
    renderizarRuta('/por-validar')

    expect(await screen.findByText('Fuera del plazo')).toBeVisible()
  })

  it('verificacion_losTresEstados', async () => {
    base.idSesion = ID_JEFATURA
    // OT-0006 es una preventiva: la cerramos para tener una en la lista.
    orden(6).estado = 'CERRADA_TECNICA'
    orden(6).cierre = { ...orden(7).cierre!, idOperacion: 'cerrada-ot-6' }
    renderizarRuta('/por-validar')

    const tabla = await screen.findByRole('table', { name: 'OTs por validar' })
    const fila = (numero: string) =>
      within(tabla)
        .getAllByRole('row')
        .find((f) => within(f).queryByRole('link', { name: numero }))!
    expect(within(tabla).getByRole('columnheader', { name: 'Verificación' })).toBeVisible()
    expect(fila('OT-0004')).toHaveTextContent('Sin verificar')
    expect(fila('OT-0007')).toHaveTextContent('No lleva verificación')
    expect(fila('OT-0006')).toHaveTextContent('No lleva verificación')
    expect(within(fila('OT-0004')).getByText('Sin verificar').closest('td')).toHaveAttribute(
      'data-etiqueta',
      'Verificación',
    )
  })

  it('verificacion_comunica', async () => {
    base.idSesion = ID_JEFATURA
    verificadaComunica()
    renderizarRuta('/por-validar')

    const tabla = await screen.findByRole('table', { name: 'OTs por validar' })
    const celda = within(tabla).getByText('Comunica').closest('td')!
    expect(celda).toHaveAttribute('data-etiqueta', 'Verificación')
    expect(within(tabla).queryByText('Sin verificar')).not.toBeInTheDocument()
  })

  it('sinOts_loIndica', async () => {
    base.idSesion = ID_JEFATURA
    orden(4).estado = 'VALIDADA'
    orden(7).estado = 'VALIDADA'
    renderizarRuta('/por-validar')

    expect(await screen.findByText('No hay OTs esperando validación.')).toBeVisible()
  })

  it('operador_noVeLaOpcionDelMenu', async () => {
    base.idSesion = ID_OPERADOR
    renderizarRuta('/')

    expect(await screen.findByRole('link', { name: 'Pendientes' })).toBeVisible()
    expect(screen.queryByRole('link', { name: 'Por validar' })).not.toBeInTheDocument()
  })
})

describe('validar u observar desde el detalle (HU-09, CU-5)', () => {
  beforeEach(() => {
    base.idSesion = ID_JEFATURA
  })

  it('detalle_muestraElCierreYQueFaltanLasFotos', async () => {
    renderizarRuta('/ordenes/4')

    const cierre = await screen.findByRole('region', { name: 'Cierre técnico' })
    expect(cierre).toHaveTextContent('Cable de alimentación cortado')
    expect(cierre).toHaveTextContent('Se reemplazó el tramo de cable')
    expect(cierre).toHaveTextContent('Sin SLA')
    expect(cierre).toHaveTextContent('Duración de la intervención')
    expect(
      within(cierre).getByText('Al cierre le falta la foto Antes y la foto Después.'),
    ).toBeVisible()
  })

  it('validar_conLasFotos_pideConfirmarYQuedaValidada', async () => {
    verificadaComunica()
    fotoDelCierre('ANTES')
    fotoDelCierre('DESPUES')
    renderizarRuta('/ordenes/4')

    const dialogo = await abrirValidacion()
    expect(within(dialogo).queryByText(/le falta/)).not.toBeInTheDocument()
    fireEvent.click(within(dialogo).getByRole('button', { name: 'Confirmar validación' }))

    expect(await screen.findByText('Validada', { selector: 'dd' })).toBeInTheDocument()
    expect(orden(4).estado).toBe('VALIDADA')
    expect(screen.queryByRole('button', { name: 'Validar' })).not.toBeInTheDocument()
  })

  it('validar_sinFotos_advierteYValidaIgual', async () => {
    verificadaComunica()
    renderizarRuta('/ordenes/4')

    const dialogo = await abrirValidacion()
    expect(within(dialogo).getByRole('alert')).toHaveTextContent(
      'Al cierre le falta la foto Antes y la foto Después',
    )
    fireEvent.click(within(dialogo).getByRole('button', { name: 'Validar sin esas fotos' }))

    await waitFor(() => expect(orden(4).estado).toBe('VALIDADA'))
  })

  it('validar_elServidorAvisaQueFaltaUnaFoto_advierteYConfirma', async () => {
    verificadaComunica()
    fotoDelCierre('ANTES')
    const despues = fotoDelCierre('DESPUES')
    renderizarRuta('/ordenes/4')
    const dialogo = await abrirValidacion()
    // Entre que se cargó el detalle y se confirma, la foto del después ya no cuenta.
    base.fotosCierre = base.fotosCierre.filter((f) => f.id !== despues.id)

    fireEvent.click(within(dialogo).getByRole('button', { name: 'Confirmar validación' }))

    expect(await within(dialogo).findByRole('alert')).toHaveTextContent(
      'Al cierre le falta la foto Después',
    )
    expect(orden(4).estado).toBe('CERRADA_TECNICA')
    fireEvent.click(within(dialogo).getByRole('button', { name: 'Validar sin esas fotos' }))

    await waitFor(() => expect(orden(4).estado).toBe('VALIDADA'))
  })

  it('observar_sinMotivo_loPideYNoCambia', async () => {
    renderizarRuta('/ordenes/4')
    fireEvent.click(await screen.findByRole('button', { name: 'Observar' }))
    const dialogo = await screen.findByRole('dialog', { name: 'Observar OT-0004' })

    fireEvent.click(within(dialogo).getByRole('button', { name: 'Observar' }))

    expect(await within(dialogo).findByText('Indicá qué hay que corregir.')).toBeVisible()
    expect(orden(4).estado).toBe('CERRADA_TECNICA')
  })

  it('observar_conMotivo_vuelveAAsignadaYMuestraLaObservacion', async () => {
    renderizarRuta('/ordenes/4')
    fireEvent.click(await screen.findByRole('button', { name: 'Observar' }))
    const dialogo = await screen.findByRole('dialog', { name: 'Observar OT-0004' })

    fireEvent.change(within(dialogo).getByLabelText('Qué hay que corregir'), {
      target: { value: '  Falta la foto del después  ' },
    })
    fireEvent.click(within(dialogo).getByRole('button', { name: 'Observar' }))

    expect(await screen.findByText('Asignada', { selector: 'dd' })).toBeInTheDocument()
    expect(orden(4).observacion?.motivo).toBe('Falta la foto del después')
    expect(
      screen.getByText('Observada por la Jefatura').closest('[role="status"]'),
    ).toHaveTextContent('Falta la foto del después')
    expect(screen.queryByRole('button', { name: 'Validar' })).not.toBeInTheDocument()
  })

  it('observar_elDetalleMuestraElCierreObservadoSinPlazo', async () => {
    renderizarRuta('/ordenes/4')
    fireEvent.click(await screen.findByRole('button', { name: 'Observar' }))
    const dialogo = await screen.findByRole('dialog', { name: 'Observar OT-0004' })
    fireEvent.change(within(dialogo).getByLabelText('Qué hay que corregir'), {
      target: { value: 'Falta la foto del después' },
    })
    fireEvent.click(within(dialogo).getByRole('button', { name: 'Observar' }))

    // #125: el cierre rechazado se sigue viendo, pero su plazo ya no cuenta.
    const cierre = await screen.findByRole('region', { name: 'Cierre observado' })
    expect(cierre).toHaveTextContent('Cable de alimentación cortado')
    expect(within(cierre).queryByText('Plazo')).not.toBeInTheDocument()
    expect(screen.queryByRole('region', { name: 'Cierre técnico' })).not.toBeInTheDocument()
  })

  it('anuladaTrasObservar_noMuestraElAvisoDeObservacion', async () => {
    Object.assign(orden(4), {
      estado: 'ANULADA',
      observacion: { motivo: 'Falta la foto del después', observadaEn: new Date().toISOString() },
    })
    renderizarRuta('/ordenes/4')

    expect(await screen.findByRole('region', { name: 'Cierre observado' })).toBeInTheDocument()
    expect(screen.queryByText('Observada por la Jefatura')).not.toBeInTheDocument()
  })

  it('liberadaTrasObservar_sigueMostrandoElAviso', async () => {
    // #116: si la cuadrilla la libera, la observación viaja con la OT.
    Object.assign(orden(4), {
      estado: 'PENDIENTE',
      idCuadrilla: null,
      observacion: { motivo: 'Falta la foto del después', observadaEn: new Date().toISOString() },
    })
    renderizarRuta('/ordenes/4')

    expect(
      (await screen.findByText('Observada por la Jefatura')).closest('[role="status"]'),
    ).toHaveTextContent('Falta la foto del después')
  })

  it('trasUnaObservacion_lasFotosDelCierreRechazadoNoCuentan', async () => {
    fotoDelCierre('ANTES')
    fotoDelCierre('DESPUES')
    orden(4).observacion = {
      motivo: 'Las fotos no se ven',
      observadaEn: new Date(Date.now() - 3_600_000).toISOString(),
    }
    orden(4).cierre!.cerradaEn = new Date().toISOString()
    renderizarRuta('/ordenes/4')

    const cierre = await screen.findByRole('region', { name: 'Cierre técnico' })
    expect(cierre).toHaveTextContent('Observación anterior')
    expect(cierre).toHaveTextContent('Las fotos no se ven')
    expect(
      within(cierre).getByText('Al cierre le falta la foto Antes y la foto Después.'),
    ).toBeVisible()
  })

  it('operador_veElCierrePeroNoValida', async () => {
    base.idSesion = ID_OPERADOR
    renderizarRuta('/ordenes/4')

    expect(await screen.findByRole('region', { name: 'Cierre técnico' })).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Validar' })).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Observar' })).not.toBeInTheDocument()
  })
})

describe('validar una OT sin verificación remota (#167)', () => {
  beforeEach(() => {
    base.idSesion = ID_JEFATURA
  })

  it('reclamo_noAvisaNiMuestraLaVerificacion', async () => {
    renderizarRuta('/ordenes/7')

    const cierre = await screen.findByRole('region', { name: 'Cierre técnico' })
    expect(within(cierre).getByRole('button', { name: 'Validar' })).toBeVisible()
    expect(within(cierre).queryByText('Verificación remota')).not.toBeInTheDocument()
    expect(
      screen.queryByText('Nadie verificó todavía que el cruce comunique.'),
    ).not.toBeInTheDocument()
  })

  it('reclamo_validarNoPideElMotivo', async () => {
    renderizarRuta('/ordenes/7')

    fireEvent.click(await screen.findByRole('button', { name: 'Validar' }))
    const dialogo = await screen.findByRole('dialog', { name: 'Validar OT-0007' })
    expect(within(dialogo).queryByRole('textbox')).not.toBeInTheDocument()
    fireEvent.click(within(dialogo).getByRole('button', { name: 'Validar sin esas fotos' }))

    await waitFor(() => expect(orden(7).estado).toBe('VALIDADA'))
    expect(orden(7).motivoSinVerificacion).toBeNull()
  })

  it('preventiva_validarNoPideElMotivo', async () => {
    Object.assign(orden(4), { idIncidente: null, inicioSla: null, prioridad: null })
    renderizarRuta('/ordenes/4')

    const cierre = await screen.findByRole('region', { name: 'Cierre técnico' })
    expect(within(cierre).queryByText('Verificación remota')).not.toBeInTheDocument()
    fireEvent.click(within(cierre).getByRole('button', { name: 'Validar' }))
    const dialogo = await screen.findByRole('dialog', { name: 'Validar OT-0004' })
    expect(within(dialogo).queryByRole('textbox')).not.toBeInTheDocument()
    fireEvent.click(within(dialogo).getByRole('button', { name: 'Validar sin esas fotos' }))

    await waitFor(() => expect(orden(4).estado).toBe('VALIDADA'))
    expect(orden(4).motivoSinVerificacion).toBeNull()
  })

  it('monitoreo_muestraLaVerificacionSinVerificar', async () => {
    renderizarRuta('/ordenes/4')

    const cierre = await screen.findByRole('region', { name: 'Cierre técnico' })
    expect(within(cierre).getByText('Verificación remota')).toBeVisible()
    expect(within(cierre).getByText('Sin verificar', { selector: 'dd' })).toBeVisible()
  })
})

describe('la observación en «Mis OTs» (HU-09, CU-5 4a)', () => {
  it('laCuadrillaVeQueHayQueCorregir', async () => {
    base.idSesion = ID_TECNICO_NORTE
    Object.assign(orden(4), {
      estado: 'ASIGNADA',
      observacion: { motivo: 'Falta la foto del después', observadaEn: new Date().toISOString() },
    })
    renderizarRuta('/mis-ots')

    const tarjeta = await screen.findByRole('listitem', { name: 'OT-0004' })
    expect(within(tarjeta).getByRole('note')).toHaveTextContent(
      'Observada por la Jefatura: Falta la foto del después',
    )
    // Las que nunca se observaron no muestran nada.
    expect(
      within(screen.getByRole('listitem', { name: 'OT-0001' })).queryByRole('note'),
    ).not.toBeInTheDocument()
  })

  it('pendienteSinAsignar_quienVaATomarlaVeLaObservacion', async () => {
    // #116: la cuadrilla que la toma ve qué hay que corregir antes de tomarla.
    base.idSesion = ID_TECNICO_NORTE
    Object.assign(orden(4), {
      estado: 'PENDIENTE',
      idCuadrilla: null,
      observacion: { motivo: 'Falta la foto del después', observadaEn: new Date().toISOString() },
    })
    renderizarRuta('/mis-ots')

    const pendientes = await screen.findByRole('list', { name: 'Pendientes sin asignar' })
    const tarjeta = within(pendientes).getByRole('listitem', { name: 'OT-0004' })
    expect(within(tarjeta).getByRole('note')).toHaveTextContent(
      'Observada por la Jefatura: Falta la foto del después',
    )
  })
})
