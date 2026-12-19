import { fireEvent, screen, within } from '@testing-library/react'
import { describe, expect, it } from 'vitest'
import { base } from '../../mocks/datos'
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
})
