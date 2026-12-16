import { fireEvent, screen, within } from '@testing-library/react'
import { http } from 'msw/http'
import { beforeEach, describe, expect, it } from 'vitest'
import { base } from '../../mocks/datos'
import { problema } from '../../mocks/problemas'
import { servidor } from '../../mocks/servidor'
import { cliente } from '../../shared/api/cliente'
import { obtenerProblemDetail } from '../../shared/api/problemDetail'
import { renderizarRuta } from '../../test/renderizarRuta'

// Datos de la API simulada (src/mocks/datos.ts):
// - INST-001: OT-0001 en curso (Norte); en el historial, OT-0006 (preventiva anulada, hace 119 h),
//   OT-0004 (cerrada técnicamente por Norte, hace 70 h) y OT-0005 (validada, hace 236 h).
// - INST-004: INC-0004 en espera de UTE (hace 3 h) e INC-0007 cerrado sin OT (hace 96 h).
// - INST-005: sin historia.
const ID_JEFATURA = 1
const ID_TECNICO_SUR = 11 // usuario de relleno: técnico activo de la cuadrilla 2
const HORA = 3_600_000

function historial() {
  return within(screen.getByRole('region', { name: 'Historial' }))
}

function entrada(numero: string) {
  return within(historial().getByText(numero).closest('li')!)
}

/** Más fotos del incidente: solo sus datos; la imagen es el marcador de la API simulada. */
function fotosDelIncidente(idIncidente: number, ...nombres: string[]) {
  for (const nombre of nombres) {
    base.fotos.push({
      id: base.fotos.length + 1,
      idIncidente,
      nombreOriginal: nombre,
      tipo: 'image/jpeg',
      tamanioBytes: 100,
      subidaEn: new Date().toISOString(),
    })
  }
}

/** El video del incidente (#119): solo sus datos; el contenido no importa acá. */
function videoDelIncidente(idIncidente: number, nombre = 'semaforo.mp4') {
  base.videos.push({
    id: base.videos.length + 1,
    idIncidente,
    nombreOriginal: nombre,
    tipo: 'video/mp4',
    tamanioBytes: 100,
    subidoEn: new Date().toISOString(),
  })
}

/** El status del rechazo de la API simulada, o null si respondió bien. */
async function statusDe(url: string) {
  try {
    await cliente.get(url)
    return null
  } catch (error) {
    return obtenerProblemDetail(error)?.status ?? null
  }
}

function numeros() {
  return historial()
    .getAllByRole('listitem')
    .map((li) => li.querySelector('.historial-numero')?.textContent)
}

describe('historial de la instalación (HU-10)', () => {
  beforeEach(() => {
    base.idSesion = ID_JEFATURA
  })

  it('otsTerminadas_deLaMasNuevaALaMasViejaYSinLasEnCurso', async () => {
    renderizarRuta('/instalaciones/1')

    await screen.findByText('OT-0004')
    expect(numeros()).toEqual(['OT-0004', 'OT-0006', 'OT-0005'])
    expect(historial().queryByText('OT-0001')).not.toBeInTheDocument()
  })

  it('cadaEntrada_muestraSuMarcaYSusDatos', async () => {
    renderizarRuta('/instalaciones/1')

    await screen.findByText('OT-0004')
    const cerrada = entrada('OT-0004')
    expect(cerrada.getByText('Cerrada técnicamente, falta validar')).toBeInTheDocument()
    expect(cerrada.getByText('Correctiva (INC-0005)')).toBeInTheDocument()
    expect(cerrada.getByText('Cable de alimentación cortado')).toBeInTheDocument()
    expect(cerrada.getByText('Se reemplazó el tramo de cable')).toBeInTheDocument()
    expect(cerrada.getByText('Cuadrilla Norte')).toBeInTheDocument()
    expect(cerrada.getByText(/^Cerrada el /)).toBeInTheDocument()

    const validada = entrada('OT-0005')
    expect(validada.getByText('Validada')).toBeInTheDocument()
    expect(validada.getByText('Quedó funcionando')).toBeInTheDocument()

    const anulada = entrada('OT-0006')
    expect(anulada.getByText('Anulada')).toBeInTheDocument()
    expect(anulada.getByText('Preventiva')).toBeInTheDocument()
    expect(anulada.getByText('Duplicada: misma falla que OT-0004')).toBeInTheDocument()
    expect(anulada.getByText(/^Anulada el /)).toBeInTheDocument()
  })

  it('incidentesSinOt_muestranElTerceroYLaFechaDeReporte', async () => {
    renderizarRuta('/instalaciones/4')

    await screen.findByText('INC-0007')
    expect(numeros()).toEqual(['INC-0004', 'INC-0007'])
    const enEspera = entrada('INC-0004')
    expect(enEspera.getByText('En espera de tercero')).toBeInTheDocument()
    expect(enEspera.getByText('UTE')).toBeInTheDocument()
    expect(enEspera.getByText('Corte de energía en la zona')).toBeInTheDocument()
    expect(enEspera.getByText(/^Reportado el /)).toBeInTheDocument()
    expect(enEspera.queryByRole('link')).not.toBeInTheDocument()
    expect(entrada('INC-0007').getByText('Cerrado sin OT')).toBeInTheDocument()
  })

  it('otTerminada_llevaAlDetalle', async () => {
    const { router } = renderizarRuta('/instalaciones/1')

    fireEvent.click(await screen.findByRole('link', { name: 'OT-0004' }))

    expect(await screen.findByRole('heading', { name: 'Orden OT-0004' })).toBeInTheDocument()
    expect(router.state.location.pathname).toBe('/ordenes/4')
  })

  it('tecnicoDeOtraCuadrilla_veElDetalleDeTodas', async () => {
    base.idSesion = ID_TECNICO_SUR
    renderizarRuta('/instalaciones/1')

    expect(await screen.findByRole('link', { name: 'OT-0004' })).toBeInTheDocument()
    expect(historial().getByRole('link', { name: 'OT-0005' })).toBeInTheDocument()
    // #112: también la en curso de Norte, en la ficha.
    expect(screen.getByRole('link', { name: 'OT-0001' })).toBeInTheDocument()
  })

  it('anularUnaEnCurso_pasaAlHistorialConSuMotivo', async () => {
    const orden = base.ordenes.find((o) => o.id === 1)!
    orden.estado = 'ANULADA'
    orden.motivoAnulacion = 'Reclamo repetido'
    orden.anuladaEn = new Date(Date.now() - HORA).toISOString()
    renderizarRuta('/instalaciones/1')

    await screen.findByText('OT-0001')
    expect(numeros()[0]).toBe('OT-0001')
    expect(entrada('OT-0001').getByText('Reclamo repetido')).toBeInTheDocument()
    expect(screen.getByText('No hay OTs en curso en esta instalación.')).toBeInTheDocument()
  })

  it('sinIntervenciones_loInforma', async () => {
    renderizarRuta('/instalaciones/5')

    expect(
      await screen.findByText('Esta instalación no tiene intervenciones registradas.'),
    ).toBeInTheDocument()
  })

  it('variasPaginas_pasaALaSiguiente', async () => {
    for (let i = 0; i < 20; i++) {
      base.incidentes.push({
        ...base.incidentes[6],
        id: 100 + i,
        numero: `INC-${100 + i}`,
        creadoEn: new Date(Date.now() - (200 + i) * HORA).toISOString(),
      })
    }
    const { router } = renderizarRuta('/instalaciones/4')

    expect(await screen.findByText('Página 1 de 2 (22 en total)')).toBeInTheDocument()
    fireEvent.click(screen.getByRole('button', { name: 'Siguiente' }))

    expect(await screen.findByText('Página 2 de 2 (22 en total)')).toBeInTheDocument()
    expect(numeros()).toEqual(['INC-118', 'INC-119'])
    expect(router.state.location.search).toBe('?pagina=2')
  })

  describe('fotos (CU-8)', () => {
    // Semilla: INC-0006 (el incidente de OT-0005 validada) con 2 fotos, el cierre de OT-0005 con
    // 3 (Antes, Durante y Después) e INC-0004 (en espera de UTE) con 1.

    it('entradaConFotos_muestraLasCantidadesYLasDespliegaAlPedirlas', async () => {
      renderizarRuta('/instalaciones/1')

      await screen.findByText('OT-0005')
      const validada = entrada('OT-0005')
      expect(
        validada.getByText('Fotos: 2 fotos del incidente · 3 fotos del cierre'),
      ).toBeInTheDocument()
      expect(validada.queryByRole('img')).not.toBeInTheDocument()

      const boton = validada.getByRole('button', { name: 'Ver fotos de OT-0005' })
      expect(boton).toHaveAttribute('aria-expanded', 'false')
      fireEvent.click(boton)

      expect(
        await validada.findByRole('img', { name: 'semaforo-peatonal.jpg' }),
      ).toBeInTheDocument()
      expect(validada.getByRole('img', { name: 'lampara-verde.jpg' })).toBeInTheDocument()
      expect(
        await validada.findByRole('heading', { name: 'Fotos de la intervención' }),
      ).toBeInTheDocument()
      expect(
        within(validada.getByRole('list', { name: 'Fotos: Durante' })).getAllByRole('img'),
      ).toHaveLength(1)
      expect(validada.getByRole('button', { name: 'Ocultar fotos de OT-0005' })).toHaveAttribute(
        'aria-expanded',
        'true',
      )
      // Jefatura puede agregar fotos en el detalle, no en el historial.
      expect(validada.queryByLabelText('Agregar fotos')).not.toBeInTheDocument()
    })

    it('entradaSinFotos_noMuestraNiLaCantidadNiElBoton', async () => {
      renderizarRuta('/instalaciones/1')

      await screen.findByText('OT-0004')
      expect(entrada('OT-0004').queryByText(/^Fotos:/)).not.toBeInTheDocument()
      expect(entrada('OT-0004').queryByRole('button')).not.toBeInTheDocument()
    })

    it('soloDelIncidente_noNombraLasDelCierre', async () => {
      renderizarRuta('/instalaciones/4')

      await screen.findByText('INC-0004')
      expect(entrada('INC-0004').getByText('Fotos: 1 foto del incidente')).toBeInTheDocument()
    })

    it('tecnicoDeOtraCuadrilla_veLasFotosDeUnaOtValidada', async () => {
      base.idSesion = ID_TECNICO_SUR
      renderizarRuta('/instalaciones/1')

      fireEvent.click(await screen.findByRole('button', { name: 'Ver fotos de OT-0005' }))

      const validada = entrada('OT-0005')
      expect(
        await validada.findByRole('img', { name: 'semaforo-peatonal.jpg' }),
      ).toBeInTheDocument()
      expect(await validada.findByRole('img', { name: 'antes.jpg' })).toBeInTheDocument()
      expect(validada.queryByText(/No se pudieron cargar/)).not.toBeInTheDocument()
    })

    it('tecnicoDeOtraCuadrilla_veLasFotosDeUnIncidenteEnEsperaDeTercero', async () => {
      base.idSesion = ID_TECNICO_SUR
      renderizarRuta('/instalaciones/4')

      fireEvent.click(await screen.findByRole('button', { name: 'Ver fotos de INC-0004' }))

      expect(
        await entrada('INC-0004').findByRole('img', { name: 'cruce-sin-energia.jpg' }),
      ).toBeInTheDocument()
    })

    it('tecnicoDeOtraCuadrilla_enElDetalleDeLaValidada_veLasFotosDelIncidente', async () => {
      base.idSesion = ID_TECNICO_SUR
      renderizarRuta('/instalaciones/1')

      fireEvent.click(await screen.findByRole('link', { name: 'OT-0005' }))

      const fotos = await screen.findByRole('list', { name: 'Fotos del incidente' })
      expect(within(fotos).getAllByRole('img')).toHaveLength(2)
      expect(
        screen.queryByText('No se pudieron cargar las fotos del incidente.'),
      ).not.toBeInTheDocument()
    })

    it('apiSimulada_comoElBackend_otEnCursoDeOtraCuadrillaVisibleY404', async () => {
      base.idSesion = ID_TECNICO_SUR
      // INC-0001 tiene OT-0001, asignada a Norte y en curso.
      fotosDelIncidente(1, 'en-curso.jpg')
      const idFoto = base.fotos.length

      // #112: el técnico ve cualquier OT, y las fotos del incidente siguen a su OT.
      expect(await statusDe('/incidentes/1/fotos')).toBeNull()
      expect(await statusDe(`/incidentes/1/fotos/${idFoto}`)).toBeNull()
      expect(await statusDe('/incidentes/999/fotos')).toBe(404)
      expect(await statusDe('/incidentes/999/fotos/1')).toBe(404)
      expect(await statusDe('/incidentes/6/fotos')).toBeNull()
    })
  })

  describe('video del incidente (#119)', () => {
    // La semilla no trae videos: cada caso agrega el suyo. INC-0006 es el incidente de OT-0005
    // (validada, con fotos); INC-0007 (cerrado sin OT, en INST-004) no tiene fotos.

    it('conVideo_seReproduceDentroDelPanelDeLasFotos', async () => {
      videoDelIncidente(6)
      renderizarRuta('/instalaciones/1')

      await screen.findByText('OT-0005')
      const validada = entrada('OT-0005')
      expect(
        validada.getByText(
          'Fotos y video: 2 fotos del incidente · 3 fotos del cierre · 1 video del incidente',
        ),
      ).toBeInTheDocument()
      // Se pide recién al abrir el panel, como las fotos.
      expect(validada.queryByLabelText(/^Video del incidente/)).not.toBeInTheDocument()
      fireEvent.click(validada.getByRole('button', { name: 'Ver fotos y video de OT-0005' }))

      const video = await validada.findByLabelText('Video del incidente: semaforo.mp4')
      expect(video).toHaveAttribute('src', '/api/v1/incidentes/6/video/contenido')
      expect(video).toHaveAttribute('preload', 'metadata')
      expect(video).toHaveAttribute('controls')
      expect(validada.getByRole('heading', { name: 'Video del incidente' })).toBeInTheDocument()
      // Jefatura puede agregar el video en el detalle, no en el historial.
      expect(validada.queryByLabelText('Agregar video')).not.toBeInTheDocument()
    })

    it('conVideoYSinFotos_muestraElPanelYLoReproduce', async () => {
      videoDelIncidente(7, 'cruce-apagado.mp4')
      renderizarRuta('/instalaciones/4')

      await screen.findByText('INC-0007')
      const cerrado = entrada('INC-0007')
      expect(cerrado.getByText('Video: 1 video del incidente')).toBeInTheDocument()
      const boton = cerrado.getByRole('button', { name: 'Ver video de INC-0007' })
      expect(boton).toHaveTextContent('Ver video')
      fireEvent.click(boton)

      const video = await cerrado.findByLabelText('Video del incidente: cruce-apagado.mp4')
      expect(video).toHaveAttribute('src', '/api/v1/incidentes/7/video/contenido')
      expect(cerrado.queryByRole('heading', { name: 'Fotos del incidente' })).toBeNull()
      expect(cerrado.queryByRole('img')).not.toBeInTheDocument()
      expect(cerrado.getByRole('button', { name: 'Ocultar video de INC-0007' })).toHaveAttribute(
        'aria-expanded',
        'true',
      )
    })

    it('sinVideo_noMuestraNada', async () => {
      renderizarRuta('/instalaciones/1')

      fireEvent.click(await screen.findByRole('button', { name: 'Ver fotos de OT-0005' }))

      const validada = entrada('OT-0005')
      await validada.findByRole('img', { name: 'semaforo-peatonal.jpg' })
      expect(validada.queryByRole('heading', { name: 'Video del incidente' })).toBeNull()
      expect(validada.queryByLabelText('Agregar video')).not.toBeInTheDocument()
    })

    it('tecnicoDeOtraCuadrilla_loVeComoLasFotos', async () => {
      base.idSesion = ID_TECNICO_SUR
      videoDelIncidente(4, 'cruce.webm')
      renderizarRuta('/instalaciones/4')

      fireEvent.click(await screen.findByRole('button', { name: 'Ver fotos y video de INC-0004' }))

      expect(
        await entrada('INC-0004').findByLabelText('Video del incidente: cruce.webm'),
      ).toBeInTheDocument()
    })
  })

  it('errorDelHistorial_laFichaSigueALaVista', async () => {
    servidor.use(
      http.get('/api/v1/instalaciones/:id/historial', () =>
        problema(500, 'regla-negocio', 'Error', 'Falló.'),
      ),
    )
    renderizarRuta('/instalaciones/1')

    expect(await historialAlerta()).toHaveTextContent('No se pudo cargar el historial')
    expect(screen.getByRole('heading', { name: 'INST-001 — Cruce Ficticio 1' })).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'OT-0001' })).toBeInTheDocument()
  })
})

async function historialAlerta() {
  await screen.findByRole('region', { name: 'Historial' })
  return historial().findByRole('alert')
}
