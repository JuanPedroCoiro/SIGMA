import { fireEvent, screen, waitFor, within } from '@testing-library/react'
import { beforeEach, describe, expect, it, onTestFinished, vi } from 'vitest'
import { base, type OrdenSimulada } from '../../mocks/datos'
import { hoyEnMontevideo } from '../../shared/lib/fechas'
import { renderizarRuta } from '../../test/renderizarRuta'
import { lunesDe, sumarDias } from './semana'
import { http } from 'msw'
import { servidor } from '../../mocks/servidor'

// Datos de la API simulada (src/mocks/datos.ts): OT-0001 asignada a Norte para hoy (vence en 46 h),
// OT-0002 en pausa por UTE (Norte, hoy) y OT-0003 pendiente sin asignar.
const ID_JEFATURA = 1
const ID_OPERADOR = 3
const HORA = 3_600_000

const orden = (id: number) => base.ordenes.find((o) => o.id === id)!

/** Una OT más para la grilla, a partir de OT-0001. */
function agregarOrden(datos: Partial<OrdenSimulada> & { id: number }) {
  base.ordenes.push({
    ...orden(1),
    numero: `OT-${String(datos.id).padStart(4, '0')}`,
    tramos: [],
    ...datos,
  })
}

async function filaDe(cuadrilla: string) {
  await screen.findByRole('table', { name: 'Planificación semanal' })
  return screen.getByRole('rowheader', { name: new RegExp(cuadrilla) }).closest('tr')!
}

describe('planificación semanal (HU-06, CU-6, #137)', () => {
  beforeEach(() => {
    base.idSesion = ID_JEFATURA
  })

  it('jefatura_grillaPorCuadrillaYPendientesSinAsignar', async () => {
    renderizarRuta('/planificacion')

    const norte = await filaDe('Cuadrilla Norte')
    expect(norte).toHaveTextContent('2 OTs')
    expect(within(norte).getByRole('link', { name: 'OT-0001' })).toBeInTheDocument()
    expect(within(norte).getByRole('button', { name: 'Mover a… OT-0001' })).toBeInTheDocument()
    // En pausa: se ve, pero no se mueve desde acá (CU-2 solo asigna Pendientes y Asignadas).
    expect(within(norte).getByText('En pausa')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Mover a… OT-0002' })).not.toBeInTheDocument()

    const sinAsignar = screen.getByRole('region', { name: 'Pendientes sin asignar' })
    expect(within(sinAsignar).getByRole('link', { name: 'OT-0003' })).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Planificación' })).toBeVisible()
  })

  it('marcas_preventivaVencidaYPorVencer', async () => {
    orden(1).fechaLimite = new Date(Date.now() + 2 * HORA).toISOString()
    agregarOrden({ id: 20, idCuadrilla: 2, idIncidente: null, prioridad: null, fechaLimite: null })
    agregarOrden({ id: 21, idCuadrilla: 2, fechaLimite: new Date(Date.now() - HORA).toISOString() })
    renderizarRuta('/planificacion')

    const norte = await filaDe('Cuadrilla Norte')
    expect(within(norte).getByText('OT-0001').closest('li')).toHaveTextContent('Por vencer')
    const sur = await filaDe('Cuadrilla Sur')
    expect(within(sur).getByText('OT-0020').closest('li')).toHaveTextContent('Preventiva')
    const vencida = within(sur).getByText('OT-0021').closest('li')
    expect(vencida).toHaveTextContent('Vencida')
    expect(vencida).toHaveClass('planificacion-vencida')
  })

  it('asignarPendiente_pasaALaCeldaElegida', async () => {
    renderizarRuta('/planificacion')
    const sinAsignar = await screen.findByRole('region', { name: 'Pendientes sin asignar' })

    fireEvent.click(within(sinAsignar).getByRole('button', { name: 'Asignar OT-0003' }))
    const dialogo = await screen.findByRole('dialog', { name: 'Asignar OT-0003' })
    // Sin esto, elegir una cuadrilla antes de que lleguen las opciones no tiene efecto.
    await within(dialogo).findByRole('option', { name: /Cuadrilla Sur/ })
    fireEvent.change(within(dialogo).getByLabelText('Cuadrilla'), { target: { value: '2' } })
    fireEvent.click(within(dialogo).getByRole('button', { name: 'Asignar' }))

    expect(await screen.findByRole('status')).toHaveTextContent('Se asignó OT-0003.')
    expect(await screen.findByText('No hay OTs pendientes sin asignar.')).toBeVisible()
    const sur = await filaDe('Cuadrilla Sur')
    expect(within(sur).getByRole('link', { name: 'OT-0003' })).toBeInTheDocument()
  })

  it('semanaSiguiente_cambiaLaDireccionYLasOts', async () => {
    const { router } = renderizarRuta('/planificacion')
    await filaDe('Cuadrilla Norte')

    fireEvent.click(screen.getByRole('button', { name: 'Semana siguiente →' }))

    const siguiente = sumarDias(lunesDe(hoyEnMontevideo()), 7)
    expect(router.state.location.search).toBe(`?desde=${siguiente}`)
    expect(await screen.findByRole('button', { name: 'Esta semana' })).toBeVisible()
    await screen.findByText(/^Semana del /)
    expect(screen.queryByRole('link', { name: 'OT-0001' })).not.toBeInTheDocument()
  })

  it('fechaInvalidaEnLaDireccion_muestraLaSemanaActual', async () => {
    renderizarRuta('/planificacion?desde=2026-13-45')

    const norte = await filaDe('Cuadrilla Norte')
    expect(within(norte).getByRole('link', { name: 'OT-0001' })).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Esta semana' })).not.toBeInTheDocument()
  })

  it('cambiarDeSemana_marcaLaGrillaComoCargando', async () => {
    renderizarRuta('/planificacion')
    await filaDe('Cuadrilla Norte')
    // La semana siguiente no llega hasta soltarla: queda a la vista el estado intermedio.
    let soltar = () => {}
    const espera = new Promise<void>((resolver) => {
      soltar = resolver
    })
    servidor.use(
      // Al no devolver nada, después de esperar responde la API simulada de siempre.
      http.get('/api/v1/planificacion', async () => {
        await espera
      }),
    )

    fireEvent.click(screen.getByRole('button', { name: 'Semana siguiente →' }))

    expect(await screen.findByText('Cargando la semana...')).toBeVisible()
    const contenido = screen
      .getByRole('table', { name: 'Planificación semanal' })
      .closest('.planificacion-contenido')
    expect(contenido).toHaveAttribute('inert')

    soltar()
    await waitFor(() => expect(contenido).not.toHaveAttribute('inert'))
  })

  it('atrasada_apareceParaReprogramarla', async () => {
    orden(1).fechaEjecucion = sumarDias(lunesDe(hoyEnMontevideo()), -3)
    renderizarRuta('/planificacion')

    const atrasadas = await screen.findByRole('region', { name: 'Atrasadas' })
    expect(atrasadas).toHaveTextContent('Cuadrilla Norte')
    expect(atrasadas).toHaveClass('planificacion-atrasadas')
    expect(within(atrasadas).getByRole('button', { name: 'Mover a… OT-0001' })).toBeVisible()
  })

  it('celular_llevaElDiaMarcadoALaVista', async () => {
    // jsdom no tiene scrollIntoView: se simula y se anota sobre qué elemento se llamó.
    const desplazar = vi.fn()
    Element.prototype.scrollIntoView = desplazar
    onTestFinished(() => {
      delete (Element.prototype as Partial<Element>).scrollIntoView
    })
    renderizarRuta('/planificacion')
    await filaDe('Cuadrilla Norte')

    const selector = within(screen.getByRole('group', { name: 'Día a mostrar' }))
    expect(desplazar.mock.contexts.at(-1)).toBe(selector.getByRole('button', { pressed: true }))

    const domingo = selector.getAllByRole('button')[6]
    fireEvent.click(domingo)
    expect(desplazar.mock.contexts.at(-1)).toBe(domingo)
  })

  it('operador_noVeLaOpcionNiLaGrilla', async () => {
    base.idSesion = ID_OPERADOR
    renderizarRuta('/planificacion')

    expect(await screen.findByRole('link', { name: 'Pendientes' })).toBeVisible()
    expect(screen.queryByRole('link', { name: 'Planificación' })).not.toBeInTheDocument()
    expect(screen.queryByRole('table', { name: 'Planificación semanal' })).not.toBeInTheDocument()
  })
})
