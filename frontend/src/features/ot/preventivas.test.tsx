import { fireEvent, screen, waitFor, within } from '@testing-library/react'
import { http } from 'msw/http'
import { beforeEach, describe, expect, it } from 'vitest'
import { base } from '../../mocks/datos'
import { problema } from '../../mocks/problemas'
import { servidor } from '../../mocks/servidor'
import { TIPOS_PROBLEMA } from '../../shared/api/problemDetail'
import { formatearFechaMontevideo, hoyEnMontevideo } from '../../shared/lib/fechas'
import { renderizarRuta } from '../../test/renderizarRuta'

// Programar OTs preventivas (#135, HU-06, CU-6). Datos de la API simulada (src/mocks/datos.ts):
// INST-001..025 activas, con las rutas repartidas en orden (Ruta 1: INST-001, 006, 011, 016 y 021);
// siete OTs, así que la primera preventiva es OT-0008; Cuadrilla Oeste (id 4) sin técnicos.
const ID_JEFATURA = 1
const ID_CUADRILLA_OESTE = 4
const ORDENES_INICIALES = 7

function orden(numero: string) {
  return base.ordenes.find((o) => o.numero === numero)
}

async function agregarPorBusqueda(codigo: string) {
  fireEvent.change(screen.getByLabelText('Buscar por código o nombre'), {
    target: { value: codigo },
  })
  // Mientras llega la búsqueda nueva siguen a la vista los resultados de la anterior: se espera el
  // botón de esta instalación, no solo la lista.
  fireEvent.click(await screen.findByRole('button', { name: new RegExp(`^${codigo} `) }))
}

function completarTrabajo(descripcion = 'Limpieza de ópticas y ajuste de tiempos') {
  fireEvent.change(screen.getByLabelText('Trabajo a realizar'), {
    target: { value: descripcion },
  })
  fireEvent.change(screen.getByLabelText('Fecha prevista'), {
    target: { value: hoyEnMontevideo() },
  })
}

describe('programar preventivas (HU-06, CU-6)', () => {
  beforeEach(() => {
    base.idSesion = ID_JEFATURA
  })

  it('elegirInstalaciones_porBusquedaYPorRuta_sinRepetirYSePuedenQuitar', async () => {
    renderizarRuta('/preventivas/nueva')
    await screen.findByRole('heading', { name: 'Programar preventiva' })

    await agregarPorBusqueda('INST-006')
    expect(screen.getByRole('heading', { name: 'Elegidas (1)' })).toBeVisible()

    // INST-006 es de la Ruta 1 y ya está elegida: se agregan las otras cuatro.
    await screen.findByRole('option', { name: 'Ruta 1' })
    fireEvent.change(screen.getByLabelText('O todas las de una ruta o zona'), {
      target: { value: 'Ruta 1' },
    })
    fireEvent.click(screen.getByRole('button', { name: 'Agregar 4 instalaciones' }))

    expect(screen.getByRole('heading', { name: 'Elegidas (5)' })).toBeVisible()
    expect(screen.getByText('INST-021 — Cruce Ficticio 21')).toBeVisible()

    fireEvent.click(screen.getByRole('button', { name: 'Quitar INST-006' }))

    expect(screen.getByRole('heading', { name: 'Elegidas (4)' })).toBeVisible()
    expect(screen.queryByText('INST-006 — Cruce Ficticio 6')).not.toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Programar 4 OTs' })).toBeVisible()
  })

  it('sinInstalacionesNiDatos_muestraLosErroresYNoCreaNada', async () => {
    renderizarRuta('/preventivas/nueva')

    fireEvent.click(await screen.findByRole('button', { name: 'Programar' }))

    expect(await screen.findByText('Elegí al menos una instalación.')).toBeVisible()
    expect(screen.getByText('Describí el trabajo.')).toBeVisible()
    expect(screen.getByText('Elegí la fecha prevista.')).toBeVisible()
    expect(base.ordenes).toHaveLength(ORDENES_INICIALES)
  })

  it('sinAsignar_creaUnaPendientePorInstalacionYMuestraSusNumeros', async () => {
    renderizarRuta('/preventivas/nueva')
    await screen.findByRole('heading', { name: 'Programar preventiva' })
    await agregarPorBusqueda('INST-003')
    await agregarPorBusqueda('INST-004')
    completarTrabajo()

    fireEvent.click(screen.getByRole('button', { name: 'Programar 2 OTs' }))

    expect(await screen.findByText('Se crearon 2 OTs preventivas.')).toBeVisible()
    expect(screen.getByRole('link', { name: 'OT-0008' })).toHaveAttribute('href', '/ordenes/8')
    expect(screen.getByRole('link', { name: 'OT-0009' })).toHaveAttribute('href', '/ordenes/9')
    expect(orden('OT-0008')).toMatchObject({
      estado: 'PENDIENTE',
      idIncidente: null,
      idInstalacion: 3,
      idCuadrilla: null,
      fechaLimite: null,
      descripcion: 'Limpieza de ópticas y ajuste de tiempos',
      fechaPrevista: hoyEnMontevideo(),
    })
    expect(orden('OT-0009')?.idInstalacion).toBe(4)
  })

  it('asignarAhora_cuadrillaSinTecnicos_avisaYCreaLasOtsAsignadas', async () => {
    renderizarRuta('/preventivas/nueva')
    await screen.findByRole('heading', { name: 'Programar preventiva' })
    await agregarPorBusqueda('INST-005')
    completarTrabajo()

    fireEvent.click(screen.getByLabelText('Asignar ahora a una cuadrilla'))
    fireEvent.change(screen.getByLabelText('Fecha de ejecución'), {
      target: { value: hoyEnMontevideo() },
    })
    await screen.findByRole('option', { name: /^Cuadrilla Oeste/ })
    fireEvent.change(screen.getByLabelText('Cuadrilla'), {
      target: { value: String(ID_CUADRILLA_OESTE) },
    })

    expect(
      await screen.findByText(/Cuadrilla Oeste no tiene técnicos activos: nadie va a ver esta OT/),
    ).toBeVisible()

    fireEvent.click(screen.getByRole('button', { name: 'Programar 1 OT' }))

    expect(await screen.findByText('Se creó 1 OT preventiva.')).toBeVisible()
    expect(screen.getByText(/INST-005 — Cruce Ficticio 5, Cuadrilla Oeste el/)).toBeVisible()
    expect(orden('OT-0008')).toMatchObject({
      estado: 'ASIGNADA',
      idCuadrilla: ID_CUADRILLA_OESTE,
      fechaEjecucion: hoyEnMontevideo(),
    })
  })

  it('asignarAhora_sinCuadrilla_pideLaCuadrillaYNoCreaNada', async () => {
    renderizarRuta('/preventivas/nueva')
    await screen.findByRole('heading', { name: 'Programar preventiva' })
    await agregarPorBusqueda('INST-005')
    completarTrabajo()
    fireEvent.click(screen.getByLabelText('Asignar ahora a una cuadrilla'))

    fireEvent.click(screen.getByRole('button', { name: 'Programar 1 OT' }))

    expect(await screen.findByText('Elegí la cuadrilla.')).toBeVisible()
    expect(screen.getByText('Elegí la fecha de ejecución.')).toBeVisible()
    expect(base.ordenes).toHaveLength(ORDENES_INICIALES)
  })

  it('instalacionDesactivadaMientrasSeElegia_muestraSuCodigoYNoCreaNinguna', async () => {
    renderizarRuta('/preventivas/nueva')
    await screen.findByRole('heading', { name: 'Programar preventiva' })
    await agregarPorBusqueda('INST-003')
    await agregarPorBusqueda('INST-004')
    completarTrabajo()
    // Otro usuario la desactiva antes de confirmar: el backend rechaza el lote entero.
    base.instalaciones.find((i) => i.id === 3)!.activa = false

    fireEvent.click(screen.getByRole('button', { name: 'Programar 2 OTs' }))

    expect(
      await screen.findByText('Ya no están activas: INST-003. Quitalas y volvé a intentar.'),
    ).toBeVisible()
    expect(base.ordenes).toHaveLength(ORDENES_INICIALES)
  })

  it('instalacionInvalidaSinCodigosConocidos_muestraUnMensajeGeneral', async () => {
    // #176: si los ids del 400 no son de las elegidas, no queda «Ya no están activas: .».
    servidor.use(
      http.post('/api/v1/ordenes/preventivas', () =>
        problema(400, TIPOS_PROBLEMA.instalacionInvalida, 'Regla de negocio no cumplida', 'X.', {
          idsInstalacion: [999],
        }),
      ),
    )
    renderizarRuta('/preventivas/nueva')
    await screen.findByRole('heading', { name: 'Programar preventiva' })
    await agregarPorBusqueda('INST-003')
    completarTrabajo()

    fireEvent.click(screen.getByRole('button', { name: 'Programar 1 OT' }))

    expect(
      await screen.findByText(
        'Alguna de las instalaciones elegidas ya no está activa. Revisá la lista y volvé a intentar.',
      ),
    ).toBeVisible()
    expect(screen.queryByText(/Ya no están activas/)).not.toBeInTheDocument()
  })

  it('programarOtra_vuelveAlFormularioVacio', async () => {
    renderizarRuta('/preventivas/nueva')
    await screen.findByRole('heading', { name: 'Programar preventiva' })
    await agregarPorBusqueda('INST-003')
    completarTrabajo()
    fireEvent.click(screen.getByRole('button', { name: 'Programar 1 OT' }))
    await screen.findByText('Se creó 1 OT preventiva.')

    fireEvent.click(screen.getByRole('button', { name: 'Programar otra' }))

    expect(await screen.findByRole('heading', { name: 'Elegidas (0)' })).toBeVisible()
    expect(screen.getByLabelText('Trabajo a realizar')).toHaveValue('')
    expect(screen.getByLabelText('Fecha prevista')).toHaveValue('')
    await waitFor(() => expect(screen.getByRole('button', { name: 'Programar' })).toBeEnabled())
  })
})

describe('el trabajo de la preventiva en la ficha y la intervención (#176)', () => {
  const ID_TECNICO = 2
  const TRABAJO = 'Limpieza de ópticas y ajuste de tiempos'

  /** OT-0001 (Norte, asignada para hoy) pasa a ser una preventiva. */
  function hacerPreventiva() {
    Object.assign(orden('OT-0001')!, {
      idIncidente: null,
      prioridad: null,
      inicioSla: null,
      fechaLimite: null,
      descripcion: TRABAJO,
      fechaPrevista: hoyEnMontevideo(),
    })
  }

  it('ficha_muestraElTrabajoYLaFechaPrevistaEnLugarDelIncidente', async () => {
    base.idSesion = ID_JEFATURA
    hacerPreventiva()
    renderizarRuta('/ordenes/1')

    const trabajo = await screen.findByRole('region', { name: 'Trabajo a realizar' })
    expect(trabajo).toHaveTextContent(TRABAJO)
    expect(trabajo).toHaveTextContent(formatearFechaMontevideo(hoyEnMontevideo()))
    expect(screen.queryByRole('region', { name: 'Incidente' })).not.toBeInTheDocument()
  })

  it('intervencion_elTecnicoVeQueTieneQueHacer', async () => {
    base.idSesion = ID_TECNICO
    hacerPreventiva()
    renderizarRuta('/mis-ots/1')

    const trabajo = await screen.findByText('Trabajo a realizar')
    expect(within(trabajo.parentElement!).getByText(TRABAJO)).toBeVisible()
    expect(screen.getByText('Fecha prevista')).toBeVisible()
  })

  it('correctiva_noMuestraLaSeccionDelTrabajo', async () => {
    base.idSesion = ID_JEFATURA
    renderizarRuta('/ordenes/1')

    expect(await screen.findByRole('region', { name: 'Incidente' })).toBeVisible()
    expect(screen.queryByRole('region', { name: 'Trabajo a realizar' })).not.toBeInTheDocument()
  })
})
