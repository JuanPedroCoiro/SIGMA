import { useState } from 'react'
import { CAPA_POR_DEFECTO, esCapaBase, type CapaBase } from '../capasBase'

/** Clave en localStorage: una por usuario, porque el navegador puede ser compartido (#48). */
export function claveCapaPreferida(idUsuario: number) {
  return `sigma.mapa.capa.${idUsuario}`
}

// localStorage puede fallar (modo privado, cuota llena o bloqueado por el navegador): sin él,
// el mapa funciona igual, solo que no recuerda la capa.
function leer(clave: string): CapaBase {
  try {
    const valor = localStorage.getItem(clave)
    return esCapaBase(valor) ? valor : CAPA_POR_DEFECTO
  } catch {
    return CAPA_POR_DEFECTO
  }
}

function guardar(clave: string, capa: CapaBase) {
  try {
    localStorage.setItem(clave, capa)
  } catch {
    // Se pierde solo la preferencia.
  }
}

/** Capa base del mapa que eligió el usuario la última vez (HU-11, #48). */
export function useCapaPreferida(idUsuario: number) {
  const clave = claveCapaPreferida(idUsuario)
  const [capa, setCapa] = useState(() => leer(clave))

  function elegir(nueva: CapaBase) {
    setCapa(nueva)
    guardar(clave, nueva)
  }

  return [capa, elegir] as const
}
