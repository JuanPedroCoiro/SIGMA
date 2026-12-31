import type { Rol } from '../sesion/sesion'

export type OpcionMenu = {
  ruta: string
  etiqueta: string
  /** Si se omite, la opción la ven todos los roles. */
  roles?: Rol[]
}

// Cada rol ve solo sus funciones (CU-12). Las rutas repiten la restricción en router.tsx.
export const opcionesMenu: OpcionMenu[] = [
  { ruta: '/', etiqueta: 'Inicio' },
  { ruta: '/pendientes', etiqueta: 'Pendientes', roles: ['JEFATURA', 'OPERADOR'] },
  { ruta: '/reclamos', etiqueta: 'Reclamos por revisar', roles: ['JEFATURA', 'OPERADOR'] },
  // La Jefatura también puede abrir /por-verificar, pero esas OTs ya las ve en «Por validar» (#167).
  { ruta: '/por-verificar', etiqueta: 'Por verificar', roles: ['OPERADOR'] },
  { ruta: '/por-validar', etiqueta: 'Por validar', roles: ['JEFATURA'] },
  { ruta: '/mis-ots', etiqueta: 'Mis OTs', roles: ['TECNICO'] },
  {
    ruta: '/incidentes/nuevo',
    etiqueta: 'Registrar incidente',
    roles: ['JEFATURA', 'OPERADOR'],
  },
  { ruta: '/preventivas/nueva', etiqueta: 'Programar preventiva', roles: ['JEFATURA'] },
  { ruta: '/planificacion', etiqueta: 'Planificación', roles: ['JEFATURA'] },
  { ruta: '/mapa', etiqueta: 'Mapa', roles: ['JEFATURA', 'OPERADOR', 'TECNICO'] },
  { ruta: '/instalaciones', etiqueta: 'Instalaciones', roles: ['JEFATURA', 'OPERADOR'] },
  { ruta: '/usuarios', etiqueta: 'Usuarios', roles: ['JEFATURA'] },
  { ruta: '/cuadrillas', etiqueta: 'Cuadrillas', roles: ['JEFATURA'] },
  { ruta: '/estado', etiqueta: 'Estado del sistema', roles: ['JEFATURA'] },
]

export function opcionesParaRol(rol: Rol): OpcionMenu[] {
  return opcionesMenu.filter((opcion) => !opcion.roles || opcion.roles.includes(rol))
}
