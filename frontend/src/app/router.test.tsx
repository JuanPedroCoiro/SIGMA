import { cleanup, screen, within } from '@testing-library/react'
import { describe, expect, it } from 'vitest'
import { renderizarRuta } from '../test/renderizarRuta'
import type { Rol, Sesion } from './sesion/sesion'

function sesionDe(rol: Rol): Sesion {
  return {
    estado: 'autenticado',
    usuario: { id: 1, nombre: 'Ana Pérez', correo: 'ana@sigma.test', rol, idCuadrilla: null },
  }
}

describe('router', () => {
  it('rutaProtegida_sesionAnonima_redirigeAlInicioDeSesion', async () => {
    renderizarRuta('/', { estado: 'anonimo' })

    expect(await screen.findByRole('button', { name: 'Ingresar' })).toBeInTheDocument()
    expect(screen.queryByRole('navigation')).not.toBeInTheDocument()
  })

  it('rutaProtegida_sesionAutenticada_muestraLayoutYContenido', () => {
    renderizarRuta('/', sesionDe('JEFATURA'))

    expect(screen.getByRole('banner')).toHaveTextContent('Ana Pérez')
    expect(screen.getByRole('navigation', { name: 'Menú principal' })).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Inicio' })).toHaveClass('active')
    expect(screen.getByRole('heading', { name: 'Hola, Ana Pérez' })).toBeInTheDocument()
  })

  it('menu_jefatura_veInstalacionesUsuariosYEstado', () => {
    renderizarRuta('/', sesionDe('JEFATURA'))

    expect(screen.getByRole('link', { name: 'Instalaciones' })).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Usuarios' })).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Cuadrillas' })).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Estado del sistema' })).toBeInTheDocument()
  })

  it('menu_tecnico_soloVeInicioMisOtsYMapa', () => {
    renderizarRuta('/', sesionDe('TECNICO'))

    expect(screen.getByRole('link', { name: 'Inicio' })).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Mis OTs' })).toHaveAttribute('href', '/mis-ots')
    expect(screen.getByRole('link', { name: 'Mapa' })).toHaveAttribute('href', '/mapa')
    expect(screen.queryByRole('link', { name: 'Instalaciones' })).not.toBeInTheDocument()
    expect(screen.queryByRole('link', { name: 'Usuarios' })).not.toBeInTheDocument()
    expect(screen.queryByRole('link', { name: 'Cuadrillas' })).not.toBeInTheDocument()
    expect(screen.queryByRole('link', { name: 'Estado del sistema' })).not.toBeInTheDocument()
  })

  it('menu_operador_veInstalacionesPeroNoUsuariosNiCuadrillas', () => {
    renderizarRuta('/', sesionDe('OPERADOR'))

    expect(screen.getByRole('link', { name: 'Instalaciones' })).toBeInTheDocument()
    expect(screen.queryByRole('link', { name: 'Usuarios' })).not.toBeInTheDocument()
    expect(screen.queryByRole('link', { name: 'Cuadrillas' })).not.toBeInTheDocument()
    expect(screen.queryByRole('link', { name: 'Mis OTs' })).not.toBeInTheDocument()
  })

  it('menu_mapa_loVenJefaturaOperadorYTecnicoPeroNoElEncargadoDeStock', () => {
    const menu = () => within(screen.getByRole('navigation', { name: 'Menú principal' }))

    renderizarRuta('/', sesionDe('JEFATURA'))
    expect(menu().getByRole('link', { name: 'Mapa' })).toHaveAttribute('href', '/mapa')
    cleanup()

    renderizarRuta('/', sesionDe('OPERADOR'))
    expect(menu().getByRole('link', { name: 'Mapa' })).toBeInTheDocument()
    cleanup()

    renderizarRuta('/', sesionDe('TECNICO'))
    expect(menu().getByRole('link', { name: 'Mapa' })).toHaveAttribute('href', '/mapa')
    cleanup()

    renderizarRuta('/', sesionDe('ENCARGADO_STOCK'))
    expect(menu().queryByRole('link', { name: 'Mapa' })).not.toBeInTheDocument()
  })

  it('rutaDelMapa_tecnico_puedeAbrirla', () => {
    // Decisión del 05/12 (#138): el técnico también ve el estado de las instalaciones.
    const { router } = renderizarRuta('/mapa', sesionDe('TECNICO'))

    expect(router.state.location.pathname).toBe('/mapa')
  })

  it('rutaDelMapa_encargadoDeStock_loRedirigeAlInicio', () => {
    const { router } = renderizarRuta('/mapa', sesionDe('ENCARGADO_STOCK'))

    expect(router.state.location.pathname).toBe('/')
  })

  it('rutaDeMisOts_operador_loRedirigeAlInicio', () => {
    const { router } = renderizarRuta('/mis-ots/1', sesionDe('OPERADOR'))

    expect(router.state.location.pathname).toBe('/')
  })

  it('menu_registrarIncidente_loVenOperadorYJefaturaPeroNoElTecnico', () => {
    // Solo en el menú: el inicio también tiene el botón «Registrar incidente» (#72).
    const menu = () => within(screen.getByRole('navigation', { name: 'Menú principal' }))

    renderizarRuta('/', sesionDe('OPERADOR'))
    expect(menu().getByRole('link', { name: 'Registrar incidente' })).toBeInTheDocument()
    cleanup()

    renderizarRuta('/', sesionDe('JEFATURA'))
    expect(menu().getByRole('link', { name: 'Registrar incidente' })).toBeInTheDocument()
    cleanup()

    renderizarRuta('/', sesionDe('TECNICO'))
    expect(menu().queryByRole('link', { name: 'Registrar incidente' })).not.toBeInTheDocument()
  })

  it('rutaDeRegistrarIncidente_tecnico_loRedirigeAlInicio', () => {
    const { router } = renderizarRuta('/incidentes/nuevo', sesionDe('TECNICO'))

    expect(router.state.location.pathname).toBe('/')
  })

  it('rutaDeCuadrillas_operador_loRedirigeAlInicio', () => {
    const { router } = renderizarRuta('/cuadrillas', sesionDe('OPERADOR'))

    expect(router.state.location.pathname).toBe('/')
  })

  it('rutaDeInstalaciones_tecnico_loRedirigeAlInicio', () => {
    const { router } = renderizarRuta('/instalaciones', sesionDe('TECNICO'))

    expect(router.state.location.pathname).toBe('/')
  })

  it('rutaDeFichaDeInstalacion_tecnico_puedeAbrirla', () => {
    // El listado de instalaciones no, pero la ficha sí: la consulta antes de intervenir (HU-10).
    const { router } = renderizarRuta('/instalaciones/1', sesionDe('TECNICO'))

    expect(router.state.location.pathname).toBe('/instalaciones/1')
  })

  it('rutaDeJefatura_tecnico_loRedirigeAlInicio', () => {
    const { router } = renderizarRuta('/usuarios', sesionDe('TECNICO'))

    expect(router.state.location.pathname).toBe('/')
    expect(screen.getByRole('heading', { name: 'Hola, Ana Pérez' })).toBeInTheDocument()
  })

  it('programarPreventiva_soloLaJefatura', () => {
    // HU-06 (CU-6): en el menú y en la ruta, solo la Jefatura.
    const menu = () => within(screen.getByRole('navigation', { name: 'Menú principal' }))

    renderizarRuta('/', sesionDe('JEFATURA'))
    expect(menu().getByRole('link', { name: 'Programar preventiva' })).toHaveAttribute(
      'href',
      '/preventivas/nueva',
    )
    cleanup()

    const { router } = renderizarRuta('/preventivas/nueva', sesionDe('OPERADOR'))
    expect(menu().queryByRole('link', { name: 'Programar preventiva' })).not.toBeInTheDocument()
    expect(router.state.location.pathname).toBe('/')
  })

  it('rutaInexistente_cualquierSesion_muestraNoEncontrada', () => {
    renderizarRuta('/no-existe', sesionDe('JEFATURA'))

    expect(screen.getByRole('heading', { name: 'Página no encontrada' })).toBeInTheDocument()
  })
})
