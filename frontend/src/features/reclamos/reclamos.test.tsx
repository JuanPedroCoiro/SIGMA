import { act, fireEvent, screen, waitFor, within } from '@testing-library/react'
import { http, HttpResponse } from 'msw'
import { describe, expect, it } from 'vitest'
import { base } from '../../mocks/datos'
import { servidor } from '../../mocks/servidor'
import { renderizarRuta } from '../../test/renderizarRuta'

// Datos de la API simulada (src/mocks/datos.ts): por revisar, REC-0001 (Telegram, INST-001, dos
// fotos, la IA propone «Semáforo apagado»), REC-0002 (solo una dirección, sin categoría propuesta)
// y REC-0003 (la IA no reconoce un semáforo en la foto); REC-0004 sigue en conversación.
const ID_JEFATURA = 1
const ID_TECNICO = 2
const ID_OPERADOR = 3

async function tablaDeReclamos() {
  return screen.findByRole('table', { name: 'Reclamos por revisar' })
}

describe('bandeja «Reclamos por revisar» (HU-23, #186)', () => {
  it('operador_veLosPorRevisarDelMasViejoAlMasNuevo', async () => {
    base.idSesion = ID_OPERADOR
    renderizarRuta('/reclamos')

    const filas = within(await tablaDeReclamos())
      .getAllByRole('row')
      .slice(1)
    expect(filas).toHaveLength(3)
    expect(filas[0]).toHaveTextContent('REC-0001')
    expect(filas[0]).toHaveTextContent('INST-001 — Cruce Ficticio 1')
    expect(filas[0]).toHaveTextContent('Semáforo apagado')
    expect(filas[1]).toHaveTextContent('Calle Ficticia 400 y Avenida de Prueba')
    expect(filas[1]).toHaveTextContent('Sin propuesta')
    expect(filas[2]).toHaveTextContent('REC-0003')
    expect(screen.queryByText('REC-0004')).not.toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Reclamos por revisar' })).toBeVisible()
  })

  it('sinReclamos_loIndica', async () => {
    base.idSesion = ID_JEFATURA
    base.reclamos.forEach((reclamo) => (reclamo.estado = 'DESCARTADO'))
    renderizarRuta('/reclamos')

    expect(await screen.findByText('No hay reclamos esperando revisión.')).toBeVisible()
  })

  it('detalle_conversacionFotosUbicacionYPropuesta', async () => {
    base.idSesion = ID_OPERADOR
    renderizarRuta('/reclamos')
    fireEvent.click(within(await tablaDeReclamos()).getByRole('link', { name: 'REC-0001' }))

    expect(await screen.findByRole('heading', { name: 'REC-0001' })).toBeInTheDocument()
    const propuesta = screen.getByRole('region', { name: 'Propuesta de la IA' })
    expect(propuesta).toHaveTextContent('Semáforo apagado')
    expect(propuesta).toHaveTextContent('La foto parece ser de un semáforo.')
    expect(screen.getAllByRole('img', { name: /Foto \d del reclamo/ })).toHaveLength(2)
    // El mapa simulado muestra cada punto como un botón con su texto.
    expect(
      screen.getByRole('button', { name: /ubicación que mandó la persona/ }),
    ).toBeInTheDocument()
    const conversacion = screen.getByRole('region', { name: 'Conversación' })
    expect(within(conversacion).getAllByRole('listitem')).toHaveLength(5)
  })

  it('fotoQueNoEsSemaforo_esUnAvisoNoUnError', async () => {
    base.idSesion = ID_JEFATURA
    renderizarRuta('/reclamos/3')

    const propuesta = await screen.findByRole('region', { name: 'Propuesta de la IA' })
    expect(propuesta).toHaveTextContent('La IA no reconoce un semáforo en la foto')
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
  })

  it('inexistente_loIndica', async () => {
    base.idSesion = ID_OPERADOR
    renderizarRuta('/reclamos/999')

    expect(await screen.findByRole('alert')).toHaveTextContent('No existe el reclamo.')
  })

  it('tecnico_noVeLaOpcionNiLaBandeja', async () => {
    base.idSesion = ID_TECNICO
    renderizarRuta('/reclamos')

    expect(await screen.findByRole('link', { name: 'Mis OTs' })).toBeVisible()
    expect(screen.queryByRole('link', { name: 'Reclamos por revisar' })).not.toBeInTheDocument()
    expect(screen.queryByRole('table', { name: 'Reclamos por revisar' })).not.toBeInTheDocument()
  })

  it('inicio_tarjetaConLosPorRevisar', async () => {
    base.idSesion = ID_OPERADOR
    renderizarRuta('/')

    const lista = await screen.findByRole('list', { name: 'Resumen' })
    expect(within(lista).getByRole('link', { name: '3 reclamos por revisar' })).toHaveAttribute(
      'href',
      '/reclamos',
    )
  })

  it('descartar_conMotivo_quedaDescartado', async () => {
    base.idSesion = ID_OPERADOR
    renderizarRuta('/reclamos/1')

    fireEvent.click(await screen.findByRole('button', { name: 'Descartar' }))
    const dialogo = await screen.findByRole('dialog', { name: 'Descartar REC-0001' })
    fireEvent.change(within(dialogo).getByLabelText('Motivo'), { target: { value: 'BROMA' } })
    fireEvent.click(within(dialogo).getByRole('button', { name: 'Confirmar descarte' }))

    expect(await screen.findByText('Este reclamo fue descartado.')).toBeVisible()
    expect(screen.queryByRole('button', { name: 'Descartar' })).not.toBeInTheDocument()
    expect(base.reclamos.find((r) => r.id === 1)?.estado).toBe('DESCARTADO')
  })

  it('descartar_otroSinDetalle_loPide', async () => {
    base.idSesion = ID_OPERADOR
    renderizarRuta('/reclamos/1')

    fireEvent.click(await screen.findByRole('button', { name: 'Descartar' }))
    const dialogo = await screen.findByRole('dialog', { name: 'Descartar REC-0001' })
    fireEvent.change(within(dialogo).getByLabelText('Motivo'), { target: { value: 'OTRO' } })
    fireEvent.click(within(dialogo).getByRole('button', { name: 'Confirmar descarte' }))

    expect(await within(dialogo).findByText('Detallá el motivo.')).toBeVisible()
    expect(base.reclamos.find((r) => r.id === 1)?.estado).toBe('POR_REVISAR')
  })

  it('convertir_completaElAsistenteYQuedaEnlazadoAlIncidente', async () => {
    base.idSesion = ID_OPERADOR
    renderizarRuta('/reclamos/1')

    fireEvent.click(await screen.findByRole('link', { name: 'Convertir' }))
    expect(await screen.findByRole('heading', { name: 'Convertir REC-0001' })).toBeVisible()
    expect(screen.getByText('Origen: Mensajería')).toBeVisible()
    expect(screen.getByText('INST-001 — Cruce Ficticio 1', { selector: 'span' })).toBeVisible()
    fireEvent.click(screen.getByRole('button', { name: 'Siguiente' }))

    const categoria = await screen.findByLabelText('Categoría de la falla')
    await screen.findByRole('option', { name: 'Semáforo apagado' })
    // La propuesta de la IA no se carga sola.
    expect(categoria).toHaveValue('')
    fireEvent.change(categoria, { target: { value: '1' } })
    expect(screen.getByLabelText('Descripción')).toHaveValue(
      'La luz roja no prende en ningún sentido.',
    )
    fireEvent.click(screen.getByRole('button', { name: 'Siguiente' }))
    fireEvent.click(await screen.findByRole('button', { name: 'Confirmar' }))

    expect(await screen.findByRole('status')).toHaveTextContent('Pasaron las fotos del reclamo.')
    expect(screen.getByRole('link', { name: 'Volver a los reclamos' })).toBeVisible()
    const convertido = base.reclamos.find((r) => r.id === 1)
    expect(convertido?.estado).toBe('CONVERTIDO')
    expect(base.incidentes.find((i) => i.id === convertido?.idIncidente)?.origen).toBe('MENSAJERIA')
  })

  it('convertir_unReclamoYaDecidido_loIndica', async () => {
    base.idSesion = ID_OPERADOR
    base.reclamos.find((r) => r.id === 1)!.estado = 'DESCARTADO'
    renderizarRuta('/reclamos/1/convertir')

    expect(await screen.findByRole('alert')).toHaveTextContent('ya no está por revisar')
  })

  it('convertir_siFallaUnaRecarga_noSePierdeLoCargado', async () => {
    base.idSesion = ID_OPERADOR
    const { queryClient } = renderizarRuta('/reclamos/1/convertir')
    fireEvent.click(await screen.findByRole('button', { name: 'Siguiente' }))
    fireEvent.change(await screen.findByLabelText('Descripción'), {
      target: { value: 'Texto corregido por el operador.' },
    })

    servidor.use(http.get('/api/v1/reclamos/:id', () => new HttpResponse(null, { status: 500 })))
    await act(() => queryClient.invalidateQueries({ queryKey: ['reclamos', 1] }))
    await waitFor(() => expect(queryClient.getQueryState(['reclamos', 1])?.status).toBe('error'))
    // React Query avisa a la pantalla en el tick siguiente.
    await act(() => new Promise((resolve) => setTimeout(resolve, 0)))

    expect(screen.getByLabelText('Descripción')).toHaveValue('Texto corregido por el operador.')
    expect(screen.queryByText(/No se pudo cargar el reclamo/)).not.toBeInTheDocument()
  })

  it('convertir_conSoloLaUbicacion_laMuestraEnElMapa', async () => {
    base.idSesion = ID_OPERADOR
    const reclamo = base.reclamos.find((r) => r.id === 1)!
    reclamo.idInstalacion = null
    reclamo.idInstalacionPropuesta = null
    renderizarRuta('/reclamos/1/convertir')

    const mapa = await screen.findByRole('region', { name: 'Mapa de instalaciones' })
    const punto = () => within(mapa).getByRole('button', { name: /ubicación que mandó la persona/ })
    expect(punto()).toHaveClass('mapa-marcador-elegido')
    expect(screen.getByText('Mandó su ubicación: está en el mapa.')).toBeVisible()

    // Al elegir una instalación, el punto sigue a la vista para comparar.
    fireEvent.click(await within(mapa).findByRole('button', { name: /INST-001/ }))
    expect(punto()).not.toHaveClass('mapa-marcador-elegido')
  })
})
