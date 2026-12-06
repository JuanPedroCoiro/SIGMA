import { cleanup, fireEvent, screen } from '@testing-library/react'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { base } from '../../mocks/datos'
import { renderizarRuta } from '../../test/renderizarRuta'
import { claveCapaPreferida } from './hooks/useCapaPreferida'

// Usuarios e instalaciones de la API simulada (src/mocks/datos.ts).
const ID_JEFATURA = 1
const ID_OPERADOR = 3

/** Urls de las capas de teselas que dibuja el mapa (react-leaflet simulado). */
function teselas() {
  return screen.getAllByTestId('tesela').map((tesela) => tesela.textContent)
}

function opcion(nombre: string) {
  return screen.getByRole('radio', { name: nombre })
}

describe('pantalla del mapa (HU-11, PoC #48)', () => {
  beforeEach(() => {
    localStorage.clear()
    base.idSesion = ID_JEFATURA
  })

  afterEach(() => {
    vi.restoreAllMocks()
  })

  it('mapa_jefatura_muestraLasInstalacionesSobreElPlano', async () => {
    renderizarRuta('/mapa')

    expect(await screen.findByRole('button', { name: 'INST-001 — Cruce Ficticio 1' })).toBeVisible()
    expect(screen.getAllByRole('button', { name: /^INST-/ })).toHaveLength(25)
    expect(screen.getByRole('group', { name: 'Capa del mapa' })).toBeInTheDocument()
    expect(opcion('Plano')).toBeChecked()
    expect(teselas()).toEqual(['https://tile.openstreetmap.org/{z}/{x}/{y}.png'])
  })

  it('cambiarCapa_satelite_cargaLasImagenesDeEsri', async () => {
    renderizarRuta('/mapa')
    await screen.findByRole('button', { name: 'INST-001 — Cruce Ficticio 1' })

    fireEvent.click(opcion('Satélite'))

    expect(opcion('Satélite')).toBeChecked()
    expect(teselas()).toEqual([expect.stringContaining('/World_Imagery/')])
  })

  it('cambiarCapa_hibrido_sumaCallesYNombresSobreLaImagen', async () => {
    renderizarRuta('/mapa')
    await screen.findByRole('button', { name: 'INST-001 — Cruce Ficticio 1' })

    fireEvent.click(opcion('Satélite con calles'))

    expect(teselas()).toEqual([
      expect.stringContaining('/World_Imagery/'),
      expect.stringContaining('/Reference/World_Transportation/'),
      expect.stringContaining('/Reference/World_Boundaries_and_Places/'),
    ])
  })

  it('preferencia_alVolver_seRecuerdaPorUsuario', async () => {
    renderizarRuta('/mapa')
    await screen.findByRole('button', { name: 'INST-001 — Cruce Ficticio 1' })
    fireEvent.click(opcion('Satélite'))
    cleanup()

    renderizarRuta('/mapa')
    expect(await screen.findByRole('radio', { name: 'Satélite' })).toBeChecked()
    expect(localStorage.getItem(claveCapaPreferida(ID_JEFATURA))).toBe('satelite')
    cleanup()

    // Otro usuario en el mismo navegador arranca con su propia preferencia.
    base.idSesion = ID_OPERADOR
    renderizarRuta('/mapa')
    expect(await screen.findByRole('radio', { name: 'Plano' })).toBeChecked()
  })

  it('preferencia_valorInvalido_arrancaEnPlano', async () => {
    localStorage.setItem(claveCapaPreferida(ID_JEFATURA), 'nocturno')

    renderizarRuta('/mapa')

    expect(await screen.findByRole('radio', { name: 'Plano' })).toBeChecked()
  })

  it('preferencia_sinLocalStorage_elMapaFuncionaIgual', async () => {
    vi.spyOn(Storage.prototype, 'getItem').mockImplementation(() => {
      throw new DOMException('Bloqueado', 'SecurityError')
    })
    vi.spyOn(Storage.prototype, 'setItem').mockImplementation(() => {
      throw new DOMException('Cuota llena', 'QuotaExceededError')
    })

    renderizarRuta('/mapa')
    await screen.findByRole('button', { name: 'INST-001 — Cruce Ficticio 1' })
    expect(opcion('Plano')).toBeChecked()

    fireEvent.click(opcion('Satélite'))

    expect(opcion('Satélite')).toBeChecked()
  })
})
