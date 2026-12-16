import { focusManager } from '@tanstack/react-query'
import { act, cleanup, fireEvent, screen, waitFor, within } from '@testing-library/react'
import { http } from 'msw/http'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { base } from '../../mocks/datos'
import { problema } from '../../mocks/problemas'
import { servidor } from '../../mocks/servidor'
import { formatearFechaHoraMontevideo } from '../../shared/lib/fechas'
import { mapaSimulado } from '../../test/reactLeafletSimulado'
import { renderizarRuta } from '../../test/renderizarRuta'
import { claveCapaPreferida } from './hooks/useCapaPreferida'
import { REFRESCO_MAPA_MS } from './hooks/useInstalaciones'

// Usuarios e instalaciones de la API simulada (src/mocks/datos.ts). Con los datos iniciales:
// - INST-001: OT-0001 asignada, vence en 46 h → amarillo, con próximo vencimiento.
// - INST-002: OT-0002 en pausa por UTE → gris (aunque su fecha límite ya pasó).
// - INST-003: OT-0003 sin SLA → amarillo, sin vencimiento corriendo.
// - INST-004: INC-0004 en espera de UTE → gris.
// - El resto (21), sin fallas → verde. Ninguna roja: los tests que la necesitan vencen OT-0001.
const ID_JEFATURA = 1
const ID_TECNICO = 2
const ID_OPERADOR = 3

const HORA = 3_600_000

/** Urls de las capas de teselas que dibuja el mapa (react-leaflet simulado). */
function teselas() {
  return screen.getAllByTestId('tesela').map((tesela) => tesela.textContent)
}

function opcion(nombre: string) {
  return screen.getByRole('radio', { name: nombre })
}

/** El marcador de la instalación: un botón con el texto de su tooltip (react-leaflet simulado). */
function marcador(codigo: string) {
  return screen.getByRole('button', { name: new RegExp(`^${codigo} — `) })
}

function marcadores() {
  return screen.getAllByRole('button', { name: /^INST-/ })
}

async function esperarMapa() {
  return screen.findByRole('button', { name: 'INST-001 — Cruce Ficticio 1: Falla en curso' })
}

function leyenda() {
  return within(screen.getByRole('group', { name: 'Leyenda del mapa' }))
}

function ficha() {
  return screen.getByRole('complementary')
}

/** OT-0001 (INST-001) con el plazo vencido hace 2 h: la instalación pasa a rojo. */
function vencerOt1() {
  base.ordenes.find((o) => o.numero === 'OT-0001')!.fechaLimite = new Date(
    Date.now() - 2 * HORA,
  ).toISOString()
}

describe('pantalla del mapa (HU-11, CU-20)', () => {
  beforeEach(() => {
    localStorage.clear()
    base.idSesion = ID_JEFATURA
  })

  afterEach(() => {
    vi.restoreAllMocks()
    vi.useRealTimers()
  })

  describe('capas (PoC #48)', () => {
    it('mapa_jefatura_muestraLasInstalacionesSobreElPlano', async () => {
      renderizarRuta('/mapa')

      expect(await esperarMapa()).toBeVisible()
      expect(marcadores()).toHaveLength(25)
      expect(screen.getByRole('group', { name: 'Capa del mapa' })).toBeInTheDocument()
      expect(opcion('Plano')).toBeChecked()
      expect(teselas()).toEqual(['https://tile.openstreetmap.org/{z}/{x}/{y}.png'])
    })

    it('cambiarCapa_satelite_cargaLasImagenesDeEsri', async () => {
      renderizarRuta('/mapa')
      await esperarMapa()

      fireEvent.click(opcion('Satélite'))

      expect(opcion('Satélite')).toBeChecked()
      expect(teselas()).toEqual([expect.stringContaining('/World_Imagery/')])
    })

    it('cambiarCapa_hibrido_sumaCallesYNombresSobreLaImagen', async () => {
      renderizarRuta('/mapa')
      await esperarMapa()

      fireEvent.click(opcion('Satélite con calles'))

      expect(teselas()).toEqual([
        expect.stringContaining('/World_Imagery/'),
        expect.stringContaining('/Reference/World_Transportation/'),
        expect.stringContaining('/Reference/World_Boundaries_and_Places/'),
      ])
    })

    it('preferencia_alVolver_seRecuerdaPorUsuario', async () => {
      renderizarRuta('/mapa')
      await esperarMapa()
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
      await esperarMapa()
      expect(opcion('Plano')).toBeChecked()

      fireEvent.click(opcion('Satélite'))

      expect(opcion('Satélite')).toBeChecked()
    })

    it('capas_enElCelular_sePleganAUnBoton', async () => {
      renderizarRuta('/mapa')
      await esperarMapa()
      const boton = screen.getByRole('button', { name: 'Capas' })
      expect(boton).toHaveAttribute('aria-expanded', 'false')

      fireEvent.click(boton)

      expect(boton).toHaveAttribute('aria-expanded', 'true')
    })
  })

  describe('colores y leyenda', () => {
    it('colores_cadaEstado_conSuColorYSuTexto', async () => {
      vencerOt1()
      renderizarRuta('/mapa')

      expect(
        await screen.findByRole('button', { name: 'INST-001 — Cruce Ficticio 1: Plazo vencido' }),
      ).toHaveClass('mapa-marcador-rojo')
      expect(marcador('INST-003')).toHaveAccessibleName(
        'INST-003 — Cruce Ficticio 3: Falla en curso',
      )
      expect(marcador('INST-003')).toHaveClass('mapa-marcador-amarillo')
      expect(marcador('INST-002')).toHaveAccessibleName(
        'INST-002 — Cruce Ficticio 2: Espera de tercero',
      )
      expect(marcador('INST-002')).toHaveClass('mapa-marcador-gris')
      expect(marcador('INST-005')).toHaveAccessibleName('INST-005 — Cruce Ficticio 5: Sin fallas')
      expect(marcador('INST-005')).toHaveClass('mapa-marcador-verde')
    })

    it('colores_elMasGraveSeDibujaArriba', async () => {
      vencerOt1()
      renderizarRuta('/mapa')
      await screen.findByRole('button', { name: /Plazo vencido$/ })

      // El último marcador del DOM es el que Leaflet dibuja encima.
      expect(marcadores().at(-1)).toHaveClass('mapa-marcador-rojo')
      expect(marcadores()[0]).toHaveClass('mapa-marcador-verde')
    })

    it('leyenda_cuentaCuantasHayDeCadaColor', async () => {
      vencerOt1()
      renderizarRuta('/mapa')
      await screen.findByRole('button', { name: /Plazo vencido$/ })

      expect(leyenda().getByRole('button', { name: /Plazo vencido \(1\)/ })).toBeInTheDocument()
      expect(leyenda().getByRole('button', { name: /Falla en curso \(1\)/ })).toBeInTheDocument()
      expect(leyenda().getByRole('button', { name: /Espera de tercero \(2\)/ })).toBeInTheDocument()
      expect(leyenda().getByRole('button', { name: /Sin fallas \(21\)/ })).toBeInTheDocument()
    })

    it('leyenda_tocarUnColor_loOcultaYAlVolverLoMuestra', async () => {
      renderizarRuta('/mapa')
      await esperarMapa()
      const verdes = leyenda().getByRole('button', { name: /Sin fallas/ })
      expect(verdes).toHaveAttribute('aria-pressed', 'true')

      fireEvent.click(verdes)

      expect(verdes).toHaveAttribute('aria-pressed', 'false')
      expect(marcadores()).toHaveLength(4)
      expect(screen.queryByRole('button', { name: /Sin fallas$/ })).not.toBeInTheDocument()

      fireEvent.click(verdes)

      expect(marcadores()).toHaveLength(25)
    })

    it('filtroPorZona_soloLasDeEsaRuta_yLosConteosSeAjustan', async () => {
      renderizarRuta('/mapa')
      await esperarMapa()

      // Las simuladas rotan entre cinco rutas: «Ruta 1» son INST-001, 006, 011, 016 y 021.
      fireEvent.change(leyenda().getByRole('combobox', { name: 'Ruta o zona' }), {
        target: { value: 'Ruta 1' },
      })

      expect(marcadores().map((m) => m.textContent?.slice(0, 8))).toEqual([
        'INST-006',
        'INST-011',
        'INST-016',
        'INST-021',
        'INST-001',
      ])
      expect(leyenda().getByRole('button', { name: /Falla en curso \(1\)/ })).toBeInTheDocument()
      expect(leyenda().getByRole('button', { name: /Sin fallas \(4\)/ })).toBeInTheDocument()
      expect(leyenda().getByRole('button', { name: /Espera de tercero \(0\)/ })).toBeInTheDocument()
    })

    it('filtroPorZona_ofreceLasZonasDeLaRespuestaSinRepetir', async () => {
      renderizarRuta('/mapa')
      await esperarMapa()

      const opciones = within(leyenda().getByRole('combobox', { name: 'Ruta o zona' }))
        .getAllByRole('option')
        .map((o) => o.textContent)
      expect(opciones).toEqual(['Todas', 'Ruta 1', 'Ruta 5', 'Ruta 8', 'Zona Este', 'Zona Oeste'])
    })
  })

  describe('ficha flotante', () => {
    it('tocarUnMarcador_abreLaFichaConSuEstado', async () => {
      renderizarRuta('/mapa')
      fireEvent.click(await esperarMapa())

      const datos = within(ficha())
      expect(
        datos.getByRole('heading', { name: 'INST-001 — Cruce Ficticio 1' }),
      ).toBeInTheDocument()
      expect(datos.getByText('Falla en curso', { selector: 'dd' })).toBeInTheDocument()
      expect(datos.getByText('1', { selector: 'dd' })).toBeInTheDocument()
      expect(datos.getByRole('button', { name: 'Cerrar' })).toHaveFocus()
      expect(marcador('INST-001')).toHaveClass('mapa-marcador-elegido')
    })

    it('vencimientoFuturo_fechaDeMontevideoYCuantoFalta', async () => {
      renderizarRuta('/mapa')
      fireEvent.click(await esperarMapa())

      const limite = base.ordenes.find((o) => o.numero === 'OT-0001')!.fechaLimite!
      expect(
        within(ficha()).getByText(`${formatearFechaHoraMontevideo(limite)} · vence en 1 d 21 h`, {
          selector: 'dd',
          exact: false,
        }),
      ).toBeInTheDocument()
    })

    it('vencimientoPasado_diceHaceCuantoVencio', async () => {
      vencerOt1()
      renderizarRuta('/mapa')
      fireEvent.click(await screen.findByRole('button', { name: /^INST-001 .*Plazo vencido$/ }))

      expect(within(ficha()).getByText(/vencido hace (1 h 59 min|2 h)$/)).toBeInTheDocument()
      expect(within(ficha()).getByText('Plazo vencido', { selector: 'dd' })).toBeInTheDocument()
    })

    it('sinVencimientoCorriendo_loDice', async () => {
      renderizarRuta('/mapa')
      await esperarMapa()

      fireEvent.click(marcador('INST-003')) // OT-0003, sin SLA

      expect(within(ficha()).getByText('Sin vencimiento corriendo')).toBeInTheDocument()
    })

    it('verFicha_navegaALaFichaDeLaInstalacion', async () => {
      const { router } = renderizarRuta('/mapa')
      fireEvent.click(await esperarMapa())

      fireEvent.click(within(ficha()).getByRole('link', { name: 'Ver ficha' }))

      await waitFor(() => expect(router.state.location.pathname).toBe('/instalaciones/1'))
    })

    it('cerrar_conLaX', async () => {
      renderizarRuta('/mapa')
      fireEvent.click(await esperarMapa())

      fireEvent.click(within(ficha()).getByRole('button', { name: 'Cerrar' }))

      expect(screen.queryByRole('complementary')).not.toBeInTheDocument()
    })

    it('cerrar_conEscape', async () => {
      renderizarRuta('/mapa')
      fireEvent.click(await esperarMapa())

      fireEvent.keyDown(document, { key: 'Escape' })

      expect(screen.queryByRole('complementary')).not.toBeInTheDocument()
    })

    it('filtrarSuColor_cierraLaFicha', async () => {
      renderizarRuta('/mapa')
      fireEvent.click(await esperarMapa())

      fireEvent.click(leyenda().getByRole('button', { name: /Falla en curso/ }))

      expect(screen.queryByRole('complementary')).not.toBeInTheDocument()
    })

    it('registrarIncidente_llegaConLaInstalacionYaElegida', async () => {
      const { router } = renderizarRuta('/mapa')
      fireEvent.click(await esperarMapa())

      fireEvent.click(within(ficha()).getByRole('link', { name: 'Registrar incidente' }))

      await waitFor(() => expect(router.state.location.pathname).toBe('/incidentes/nuevo'))
      // Arranca en el paso 1 con la elegida: el usuario la confirma con «Siguiente».
      expect(await screen.findByText('Paso 1 de 3')).toBeInTheDocument()
      expect(
        await screen.findByText('INST-001 — Cruce Ficticio 1', { selector: 'span' }),
      ).toBeInTheDocument()
    })

    it('tecnico_veElMapaYLaFichaPeroNoRegistrarIncidente', async () => {
      base.idSesion = ID_TECNICO
      renderizarRuta('/mapa')
      fireEvent.click(await esperarMapa())

      expect(within(ficha()).getByRole('link', { name: 'Ver ficha' })).toBeInTheDocument()
      expect(
        within(ficha()).queryByRole('link', { name: 'Registrar incidente' }),
      ).not.toBeInTheDocument()
    })
  })

  describe('carga, error y refresco', () => {
    it('cargando_avisaMientrasLlegan', async () => {
      renderizarRuta('/mapa')

      expect(await screen.findByRole('status')).toHaveTextContent('Cargando instalaciones...')
      await esperarMapa()
      expect(screen.queryByText('Cargando instalaciones...')).not.toBeInTheDocument()
    })

    it('error_loAvisaYElMapaSigueALaVista', async () => {
      servidor.use(
        http.get('/api/v1/mapa/instalaciones', () =>
          problema(500, 'regla-negocio', 'Error', 'Falló.'),
        ),
      )
      renderizarRuta('/mapa')

      expect(await screen.findByRole('alert')).toHaveTextContent(
        'No se pudieron cargar las instalaciones',
      )
      expect(screen.getByRole('region', { name: 'Mapa de instalaciones' })).toBeInTheDocument()
      expect(screen.queryByRole('group', { name: 'Leyenda del mapa' })).not.toBeInTheDocument()
    })

    it('refresco_cadaMinuto_actualizaLosColoresSinMoverElMapa', async () => {
      vi.useFakeTimers({ shouldAdvanceTime: true })
      renderizarRuta('/mapa')
      fireEvent.click(await esperarMapa())
      expect(mapaSimulado.fitBounds).toHaveBeenCalledTimes(1)

      vencerOt1()
      await act(async () => {
        await vi.advanceTimersByTimeAsync(REFRESCO_MAPA_MS)
      })

      expect(
        await screen.findByRole('button', { name: 'INST-001 — Cruce Ficticio 1: Plazo vencido' }),
      ).toHaveClass('mapa-marcador-rojo')
      // La ficha abierta se actualiza y el mapa no se vuelve a encuadrar ni a centrar.
      expect(within(ficha()).getByText('Plazo vencido', { selector: 'dd' })).toBeInTheDocument()
      expect(mapaSimulado.fitBounds).toHaveBeenCalledTimes(1)
      expect(mapaSimulado.setView).not.toHaveBeenCalled()
    })

    it('refresco_alVolverALaPestana_vuelveAPedir', async () => {
      renderizarRuta('/mapa')
      await esperarMapa()

      vencerOt1()
      act(() => {
        focusManager.setFocused(false)
        focusManager.setFocused(true)
      })

      expect(
        await screen.findByRole('button', { name: 'INST-001 — Cruce Ficticio 1: Plazo vencido' }),
      ).toBeInTheDocument()
      act(() => focusManager.setFocused(undefined))
    })
  })
})
