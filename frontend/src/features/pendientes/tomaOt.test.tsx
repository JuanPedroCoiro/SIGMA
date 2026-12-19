import { fireEvent, screen, waitFor, within } from '@testing-library/react'
import { http, HttpResponse } from 'msw/http'
import { beforeEach, describe, expect, it } from 'vitest'
import { base } from '../../mocks/datos'
import { servidor } from '../../mocks/servidor'
import { hoyEnMontevideo } from '../../shared/lib/fechas'
import { renderizarRuta } from '../../test/renderizarRuta'
import { cortarLaRed, volverLaRed } from '../../test/sinConexion'

// Datos de la API simulada (src/mocks/datos.ts): el Técnico de Prueba es de Cuadrilla Norte.
// - OT-0001: asignada a Norte para hoy (su tramo está abierto desde que se creó).
// - OT-0002: de Norte, en pausa por UTE.
// - OT-0003: pendiente sin cuadrilla, la única que se puede tomar.
const ID_JEFATURA = 1
const ID_TECNICO_NORTE = 2
const HORA = 3_600_000

function orden(id: number) {
  return base.ordenes.find((o) => o.id === id)!
}

function haceHoras(horas: number) {
  return new Date(Date.now() - horas * HORA).toISOString()
}

async function sinAsignar() {
  return screen.findByRole('list', { name: 'Pendientes sin asignar' })
}

async function bandeja() {
  return screen.findByRole('list', { name: 'OTs de tu cuadrilla' })
}

describe('tomar una OT pendiente (HU-20, CU-2 1a)', () => {
  beforeEach(() => {
    base.idSesion = ID_TECNICO_NORTE
  })

  it('sinAsignar_muestraSoloLasPendientesSinEnlaceAlDetalle', async () => {
    renderizarRuta('/mis-ots')

    const lista = await sinAsignar()
    const tarjetas = within(lista).getAllByRole('listitem')
    expect(tarjetas).toHaveLength(1)
    expect(tarjetas[0]).toHaveAccessibleName('OT-0003')
    // El técnico no puede abrir una OT que no es de su cuadrilla.
    expect(within(tarjetas[0]).queryByRole('link', { name: 'OT-0003' })).not.toBeInTheDocument()
    expect(within(lista).queryByText('OT-0001')).not.toBeInTheDocument()
  })

  it('tomar_quedaAsignadaASuCuadrillaParaHoyYPasaASusOts', async () => {
    renderizarRuta('/mis-ots')

    fireEvent.click(await screen.findByRole('button', { name: 'Tomar OT-0003' }))

    expect(
      await screen.findByText(
        'Tomaste OT-0003: quedó asignada a tu cuadrilla para hoy y ya está en tus OTs.',
      ),
    ).toBeVisible()
    expect(orden(3)).toMatchObject({
      estado: 'ASIGNADA',
      idCuadrilla: 1,
      fechaEjecucion: hoyEnMontevideo(),
    })
    expect(
      await within(await bandeja()).findByRole('listitem', { name: 'OT-0003' }),
    ).toBeInTheDocument()
    expect(await screen.findByText('No hay OTs pendientes sin asignar.')).toBeVisible()
  })

  it('tomar_otraCuadrillaSeAdelanto_avisaYSaleDeLaLista', async () => {
    renderizarRuta('/mis-ots')
    const boton = await screen.findByRole('button', { name: 'Tomar OT-0003' })
    // Entre que se cargó la lista y se toca «Tomar OT», la tomó Cuadrilla Sur.
    Object.assign(orden(3), { estado: 'ASIGNADA', idCuadrilla: 2 })

    fireEvent.click(boton)

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'OT-0003 ya no está pendiente: la tomó otra cuadrilla o la asignó la Jefatura.',
    )
    expect(await screen.findByText('No hay OTs pendientes sin asignar.')).toBeVisible()
    expect(orden(3).idCuadrilla).toBe(2)
  })

  it('navegadorSinConexion_avisaYOfreceReintentar', async () => {
    renderizarRuta('/mis-ots')
    const boton = await screen.findByRole('button', { name: 'Tomar OT-0003' })
    cortarLaRed('/api/v1/ordenes/:id/tomar')

    fireEvent.click(boton)

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'No hay conexión. Cuando tengas señal, tocá «Reintentar».',
    )
    const reintentar = screen.getByRole('button', { name: 'Reintentar tomar OT-0003' })
    expect(reintentar).toHaveTextContent('Reintentar')
    expect(orden(3).estado).toBe('PENDIENTE')

    volverLaRed()
    fireEvent.click(reintentar)

    expect(
      await screen.findByText(
        'Tomaste OT-0003: quedó asignada a tu cuadrilla para hoy y ya está en tus OTs.',
      ),
    ).toBeVisible()
    expect(orden(3)).toMatchObject({ estado: 'ASIGNADA', idCuadrilla: 1 })
  })

  it('respuestaPerdida_elReintentoLoTomaComoExito', async () => {
    // El primer pedido tomó la OT, pero la respuesta no llegó: el reintento recibe 400 ASIGNADA.
    let intentos = 0
    servidor.use(
      http.post('/api/v1/ordenes/:id/tomar', () => {
        intentos++
        if (intentos > 1) return
        Object.assign(orden(3), {
          estado: 'ASIGNADA',
          idCuadrilla: 1,
          fechaEjecucion: hoyEnMontevideo(),
        })
        return HttpResponse.error()
      }),
    )
    renderizarRuta('/mis-ots')
    fireEvent.click(await screen.findByRole('button', { name: 'Tomar OT-0003' }))

    fireEvent.click(await screen.findByRole('button', { name: 'Reintentar tomar OT-0003' }))

    expect(
      await screen.findByText(
        'Tomaste OT-0003: quedó asignada a tu cuadrilla para hoy y ya está en tus OTs.',
      ),
    ).toBeVisible()
    expect(intentos).toBe(2)
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
    expect(
      await within(await bandeja()).findByRole('listitem', { name: 'OT-0003' }),
    ).toBeInTheDocument()
  })

  it('sinCuadrilla_noPuedeTomar', async () => {
    base.usuarios.find((u) => u.id === ID_TECNICO_NORTE)!.idCuadrilla = null
    renderizarRuta('/mis-ots')

    expect(
      await screen.findByText(/Para tomar una OT tenés que integrar una cuadrilla/),
    ).toBeVisible()
    expect(screen.queryByRole('button', { name: 'Tomar OT-0003' })).not.toBeInTheDocument()
  })
})

describe('liberar una OT (HU-20)', () => {
  beforeEach(() => {
    base.idSesion = ID_TECNICO_NORTE
  })

  it('liberar_confirmaVuelveAPendienteYLlevaAMisOts', async () => {
    renderizarRuta('/mis-ots/1')

    fireEvent.click(await screen.findByRole('button', { name: 'Liberar OT-0001' }))
    const dialogo = await screen.findByRole('dialog', { name: 'Liberar OT-0001' })
    fireEvent.click(within(dialogo).getByRole('button', { name: 'Liberar' }))

    expect(await screen.findByRole('heading', { name: 'Mis OTs' })).toBeVisible()
    expect(
      screen.getByText('Liberaste OT-0001: volvió a las pendientes sin asignar.'),
    ).toBeVisible()
    expect(orden(1)).toMatchObject({ estado: 'PENDIENTE', idCuadrilla: null, fechaEjecucion: null })
    expect(orden(1).tramos?.[0].hasta).not.toBeNull()
    // Ahora la puede tomar cualquier cuadrilla, también la misma.
    expect(
      await within(await sinAsignar()).findByRole('listitem', { name: 'OT-0001' }),
    ).toBeInTheDocument()
  })

  it('liberar_enProceso_advierteQueSePierdeElCierreYCancelarNoCambiaNada', async () => {
    Object.assign(orden(1), { estado: 'EN_PROCESO', iniciadaEn: haceHoras(1) })
    renderizarRuta('/mis-ots/1')

    fireEvent.click(await screen.findByRole('button', { name: 'Liberar OT-0001' }))
    const dialogo = await screen.findByRole('dialog', { name: 'Liberar OT-0001' })
    expect(within(dialogo).getByRole('alert')).toHaveTextContent(
      'Ya la iniciaste: lo que cargaste del cierre y no enviaste se pierde.',
    )

    fireEvent.click(within(dialogo).getByRole('button', { name: 'Cancelar' }))

    await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument())
    expect(orden(1).estado).toBe('EN_PROCESO')
  })

  it('navegadorSinConexion_avisaQueVuelvaATocarLiberar', async () => {
    renderizarRuta('/mis-ots/1')
    fireEvent.click(await screen.findByRole('button', { name: 'Liberar OT-0001' }))
    const dialogo = await screen.findByRole('dialog', { name: 'Liberar OT-0001' })
    cortarLaRed('/api/v1/ordenes/:id/liberar')

    fireEvent.click(within(dialogo).getByRole('button', { name: 'Liberar' }))

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'No hay conexión. Volvé a tocar «Liberar OT» cuando tengas señal.',
    )
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
    expect(screen.getByRole('heading', { name: 'OT-0001' })).toBeVisible()
    expect(screen.getByRole('button', { name: 'Liberar OT-0001' })).toBeEnabled()
    expect(orden(1).estado).toBe('ASIGNADA')
  })

  it('enPausa_noSeOfreceLiberar', async () => {
    renderizarRuta('/mis-ots/2')

    expect(await screen.findByRole('heading', { name: 'OT-0002' })).toBeVisible()
    expect(screen.queryByRole('button', { name: 'Liberar OT-0002' })).not.toBeInTheDocument()
  })

  it('respuestaPerdida_elReintentoLoTomaComoExito', async () => {
    // #153: el primer pedido liberó la OT, pero la respuesta no llegó. El reintento recibe 403
    // (ya no es de la cuadrilla) y no tiene que decir «la reasignaron».
    let intentos = 0
    servidor.use(
      http.post('/api/v1/ordenes/:id/liberar', () => {
        intentos++
        if (intentos > 1) return
        Object.assign(orden(1), { estado: 'PENDIENTE', idCuadrilla: null, fechaEjecucion: null })
        return HttpResponse.error()
      }),
    )
    renderizarRuta('/mis-ots/1')

    fireEvent.click(await screen.findByRole('button', { name: 'Liberar OT-0001' }))
    fireEvent.click(
      within(await screen.findByRole('dialog', { name: 'Liberar OT-0001' })).getByRole('button', {
        name: 'Liberar',
      }),
    )
    expect(await screen.findByRole('alert')).toHaveTextContent('Volvé a tocar «Liberar OT»')

    fireEvent.click(screen.getByRole('button', { name: 'Liberar OT-0001' }))
    fireEvent.click(
      within(await screen.findByRole('dialog', { name: 'Liberar OT-0001' })).getByRole('button', {
        name: 'Liberar',
      }),
    )

    expect(await screen.findByRole('heading', { name: 'Mis OTs' })).toBeVisible()
    expect(
      screen.getByText('Liberaste OT-0001: volvió a las pendientes sin asignar.'),
    ).toBeVisible()
    expect(screen.queryByText(/la reasignaron/)).not.toBeInTheDocument()
  })

  it('reasignadaDeVerdad_sigueAvisando', async () => {
    // La Jefatura se la pasó a otra cuadrilla: el 403 no es un reintento y se avisa como antes.
    renderizarRuta('/mis-ots/1')
    fireEvent.click(await screen.findByRole('button', { name: 'Liberar OT-0001' }))
    orden(1).idCuadrilla = 2

    fireEvent.click(
      within(await screen.findByRole('dialog', { name: 'Liberar OT-0001' })).getByRole('button', {
        name: 'Liberar',
      }),
    )

    expect(await screen.findByRole('alert')).toHaveTextContent('la reasignaron')
  })
})

describe('cuadrillas a cargo en el detalle (HU-20)', () => {
  it('detalle_muestraQueCuadrillaTuvoLaOtYCuando', async () => {
    base.idSesion = ID_JEFATURA
    orden(1).tramos = [
      { idCuadrilla: 2, desde: haceHoras(5), hasta: haceHoras(2) },
      { idCuadrilla: 1, desde: haceHoras(2), hasta: null },
    ]
    renderizarRuta('/ordenes/1')

    const seccion = await screen.findByRole('region', { name: 'Cuadrillas a cargo' })
    const filas = within(seccion).getAllByRole('row').slice(1)
    expect(filas).toHaveLength(2)
    expect(filas[0]).toHaveTextContent('Cuadrilla Sur')
    expect(filas[0]).not.toHaveTextContent('A cargo')
    expect(filas[1]).toHaveTextContent('Cuadrilla Norte')
    expect(filas[1]).toHaveTextContent('A cargo')
  })
})
