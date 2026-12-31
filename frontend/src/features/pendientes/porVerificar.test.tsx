import { act, fireEvent, screen, waitFor, within } from '@testing-library/react'
import { http } from 'msw/http'
import { describe, expect, it } from 'vitest'
import { base } from '../../mocks/datos'
import { problema } from '../../mocks/problemas'
import { servidor } from '../../mocks/servidor'
import { renderizarRuta } from '../../test/renderizarRuta'

// «Por verificar» (#167, HU-09, CU-5 3b). Datos de la API simulada (src/mocks/datos.ts):
// - OT-0004: cerrada técnicamente por Cuadrilla Norte en INST-001, de un incidente de monitoreo y
//   sin verificar: está en la lista.
// - OT-0007: cerrada técnicamente, de un reclamo: no lleva verificación y no está.
const ID_JEFATURA = 1
const ID_TECNICO_NORTE = 2
const ID_OPERADOR = 3

function orden(id: number) {
  return base.ordenes.find((o) => o.id === id)!
}

async function filasDeLaTabla() {
  const tabla = await screen.findByRole('table', { name: 'OTs por verificar' })
  return within(tabla).getAllByRole('row').slice(1)
}

describe('OTs por verificar (HU-09, CU-5 3b)', () => {
  it('operador_veSoloLaDeMonitoreoSinVerificarConSusDatos', async () => {
    base.idSesion = ID_OPERADOR
    renderizarRuta('/por-verificar')

    const filas = await filasDeLaTabla()
    expect(filas).toHaveLength(1)
    expect(filas[0]).toHaveTextContent('OT-0004')
    expect(filas[0]).toHaveTextContent(base.incidentes.find((i) => i.id === 5)!.numero)
    expect(filas[0]).toHaveTextContent('INST-001')
    expect(filas[0]).toHaveTextContent('Cuadrilla Norte')
    expect(within(filas[0]).getByRole('link', { name: 'OT-0004' })).toHaveAttribute(
      'href',
      '/ordenes/4',
    )
    expect(screen.queryByText('OT-0007')).not.toBeInTheDocument()
  })

  it('sinOts_loIndica', async () => {
    base.idSesion = ID_OPERADOR
    orden(4).verificacion = {
      resultado: 'COMUNICA',
      comentario: null,
      verificadaEn: orden(4).cierre!.cerradaEn,
    }
    renderizarRuta('/por-verificar')

    expect(await screen.findByText('No hay OTs esperando verificación.')).toBeVisible()
  })

  it('error_loIndica', async () => {
    base.idSesion = ID_OPERADOR
    servidor.use(
      http.get('/api/v1/pendientes/por-verificar', () =>
        problema(500, 'regla-negocio', 'Error interno', 'Falló la consulta.'),
      ),
    )
    renderizarRuta('/por-verificar')

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'No se pudieron cargar las OTs por verificar.',
    )
  })

  it('alMarcarComunica_laOtSaleDeLaLista', async () => {
    base.idSesion = ID_OPERADOR
    const { router } = renderizarRuta('/por-verificar')
    fireEvent.click(within((await filasDeLaTabla())[0]).getByRole('link', { name: 'OT-0004' }))

    fireEvent.click(await screen.findByRole('button', { name: 'Comunica' }))
    const dialogo = await screen.findByRole('dialog', { name: 'Comunica: OT-0004' })
    fireEvent.click(within(dialogo).getByRole('button', { name: 'Confirmar' }))
    await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument())
    expect(orden(4).verificacion?.resultado).toBe('COMUNICA')
    await act(() => router.navigate(-1))

    expect(await screen.findByText('No hay OTs esperando verificación.')).toBeVisible()
  })
})

describe('menú y ruta por rol (#167)', () => {
  it('operador_veLaOpcionDelMenu', async () => {
    base.idSesion = ID_OPERADOR
    renderizarRuta('/')

    expect(await screen.findByRole('link', { name: 'Por verificar' })).toBeVisible()
  })

  it('jefatura_noLaVeEnElMenuPeroPuedeAbrirLaRuta', async () => {
    base.idSesion = ID_JEFATURA
    renderizarRuta('/por-verificar')

    expect(await filasDeLaTabla()).toHaveLength(1)
    expect(screen.getByRole('link', { name: 'Por validar' })).toBeVisible()
    expect(screen.queryByRole('link', { name: 'Por verificar' })).not.toBeInTheDocument()
  })

  it('tecnico_noLaVeYLaRutaVuelveAlInicio', async () => {
    base.idSesion = ID_TECNICO_NORTE
    const { router } = renderizarRuta('/por-verificar')

    expect(await screen.findByRole('link', { name: 'Mis OTs' })).toBeVisible()
    expect(screen.queryByRole('link', { name: 'Por verificar' })).not.toBeInTheDocument()
    expect(router.state.location.pathname).toBe('/')
  })
})
