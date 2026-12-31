import { createBrowserRouter, type RouteObject } from 'react-router-dom'
import { FichaInstalacionPage } from '../features/activos/pages/FichaInstalacionPage'
import { InstalacionesPage } from '../features/activos/pages/InstalacionesPage'
import { MapaPage } from '../features/activos/pages/MapaPage'
import { CuadrillasPage } from '../features/administracion/pages/CuadrillasPage'
import { EditarCuadrillaPage } from '../features/administracion/pages/EditarCuadrillaPage'
import { EditarUsuarioPage } from '../features/administracion/pages/EditarUsuarioPage'
import { NuevaCuadrillaPage } from '../features/administracion/pages/NuevaCuadrillaPage'
import { NuevoUsuarioPage } from '../features/administracion/pages/NuevoUsuarioPage'
import { UsuarioDetallePage } from '../features/administracion/pages/UsuarioDetallePage'
import { UsuariosPage } from '../features/administracion/pages/UsuariosPage'
import { InicioSesionPage } from '../features/autenticacion/pages/InicioSesionPage'
import { EstadoPage } from '../features/estado/pages/EstadoPage'
import { IntervencionPage } from '../features/ot/pages/IntervencionPage'
import { OrdenDetallePage } from '../features/ot/pages/OrdenDetallePage'
import { ProgramarPreventivaPage } from '../features/ot/pages/ProgramarPreventivaPage'
import { RegistrarIncidentePage } from '../features/ot/pages/RegistrarIncidentePage'
import { InicioPage } from './InicioPage'
import { Layout } from './layout/Layout'
import { NoEncontradaPage } from './NoEncontradaPage'
import { RutaProtegida } from './rutas/RutaProtegida'
import { MisOtsPage } from '../features/pendientes/pages/MisOtsPage'
import { PendientesPage } from '../features/pendientes/pages/PendientesPage'
import { PorVerificarPage } from '../features/pendientes/pages/PorVerificarPage'
import { PorValidarPage } from '../features/pendientes/pages/PorValidarPage'
import { PlanificacionPage } from '../features/planificacion/pages/PlanificacionPage'
import { ConvertirReclamoPage } from '../features/reclamos/pages/ConvertirReclamoPage'
import { ReclamoDetallePage } from '../features/reclamos/pages/ReclamoDetallePage'
import { ReclamosPorRevisarPage } from '../features/reclamos/pages/ReclamosPorRevisarPage'

export const rutas: RouteObject[] = [
  { path: '/iniciar-sesion', element: <InicioSesionPage /> },
  {
    element: <RutaProtegida />,
    children: [
      {
        element: <Layout />,
        children: [
          { index: true, element: <InicioPage /> },
          {
            element: <RutaProtegida roles={['JEFATURA', 'OPERADOR']} />,
            children: [
              { path: 'instalaciones', element: <InstalacionesPage /> },
              { path: 'pendientes', element: <PendientesPage /> },
              { path: 'incidentes/nuevo', element: <RegistrarIncidentePage /> },
              // Bandeja de reclamos por mensajería (HU-23, CU-23 paso 10).
              { path: 'reclamos', element: <ReclamosPorRevisarPage /> },
              { path: 'reclamos/:id', element: <ReclamoDetallePage /> },
              { path: 'reclamos/:id/convertir', element: <ConvertirReclamoPage /> },
              // Verificación remota (HU-09, CU-5 3b, #167): los mismos roles que pueden verificar.
              { path: 'por-verificar', element: <PorVerificarPage /> },
            ],
          },
          {
            // El técnico solo ve las OTs de su cuadrilla: lo verifica el backend. La ficha de la
            // instalación es para todos (HU-10); el listado de instalaciones, no. El mapa con los
            // colores (HU-11) también lo ve el técnico (decisión del 05/12, #138).
            element: <RutaProtegida roles={['JEFATURA', 'OPERADOR', 'TECNICO']} />,
            children: [
              { path: 'mapa', element: <MapaPage /> },
              { path: 'ordenes/:id', element: <OrdenDetallePage /> },
              { path: 'instalaciones/:id', element: <FichaInstalacionPage /> },
            ],
          },
          {
            // Bandeja e intervención del técnico (HU-07): solo las OTs de su cuadrilla.
            element: <RutaProtegida roles={['TECNICO']} />,
            children: [
              { path: 'mis-ots', element: <MisOtsPage /> },
              { path: 'mis-ots/:id', element: <IntervencionPage /> },
            ],
          },
          {
            element: <RutaProtegida roles={['JEFATURA']} />,
            children: [
              // Validar u observar (HU-09, CU-5): solo la Jefatura.
              { path: 'por-validar', element: <PorValidarPage /> },
              // Programar preventivas (HU-06, CU-6): solo la Jefatura.
              { path: 'preventivas/nueva', element: <ProgramarPreventivaPage /> },
              // Planificación semanal (HU-06, CU-6): solo la Jefatura.
              { path: 'planificacion', element: <PlanificacionPage /> },
              { path: 'usuarios', element: <UsuariosPage /> },
              { path: 'usuarios/nuevo', element: <NuevoUsuarioPage /> },
              { path: 'usuarios/:id', element: <UsuarioDetallePage /> },
              { path: 'usuarios/:id/editar', element: <EditarUsuarioPage /> },
              { path: 'cuadrillas', element: <CuadrillasPage /> },
              { path: 'cuadrillas/nueva', element: <NuevaCuadrillaPage /> },
              {
                path: 'cuadrillas/:id/editar',
                element: <EditarCuadrillaPage />,
              },
              { path: 'estado', element: <EstadoPage /> },
            ],
          },
        ],
      },
    ],
  },
  { path: '*', element: <NoEncontradaPage /> },
]

export const router = createBrowserRouter(rutas)
