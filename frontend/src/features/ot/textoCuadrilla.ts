import type { Cuadrilla } from '../administracion/types'

/**
 * «Cuadrilla Norte — 2 OTs» (sin la carga mientras no llega), y si no tiene técnicos activos lo
 * dice (#124). Lo usan la asignación (HU-05) y las preventivas (HU-06).
 */
export function textoCuadrilla(cuadrilla: Cuadrilla, ordenes: number | null) {
  const nombre =
    ordenes === null ? cuadrilla.nombre : `${cuadrilla.nombre} — ${textoCarga(ordenes)}`
  return cuadrilla.tecnicosActivos === 0 ? `${nombre} (sin técnicos activos)` : nombre
}

function textoCarga(ordenes: number) {
  return ordenes === 1 ? '1 OT' : `${ordenes} OTs`
}
