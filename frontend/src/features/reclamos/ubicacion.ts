import type { UbicacionMapa } from '../activos/components/MapaInstalaciones'
import type { ReclamoDetalle } from './types'

/** El punto que mandó la persona va con id negativo: no es una instalación. */
const ID_UBICACION_PERSONA = -1

export function puntoDeLaPersona({ latitud, longitud }: ReclamoDetalle): UbicacionMapa | null {
  if (latitud === null || longitud === null) return null
  return {
    id: ID_UBICACION_PERSONA,
    codigo: 'Reclamo',
    nombre: 'ubicación que mandó la persona',
    latitud,
    longitud,
  }
}
