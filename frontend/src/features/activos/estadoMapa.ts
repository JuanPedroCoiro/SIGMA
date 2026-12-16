import type { ColorMapa } from './types'

/** El estado en palabras: el color no es la única señal (accesibilidad, HU-11). */
export const ETIQUETA_COLOR: Record<ColorMapa, string> = {
  ROJO: 'Plazo vencido',
  AMARILLO: 'Falla en curso',
  GRIS: 'Espera de tercero',
  VERDE: 'Sin fallas',
}

/** De más a menos grave, como la prioridad de RF-3: el orden de la leyenda. */
export const ORDEN_COLORES: ColorMapa[] = ['ROJO', 'AMARILLO', 'GRIS', 'VERDE']

/** Gravedad para ordenar: 0 es la más grave. */
export function gravedad(color: ColorMapa) {
  return ORDEN_COLORES.indexOf(color)
}

const MINUTO = 60_000
const HORA = 60 * MINUTO
const DIA = 24 * HORA

/** «45 min», «3 h 20 min», «2 d 4 h»: dos unidades como mucho, sin las que dan cero. */
function duracion(ms: number) {
  if (ms < MINUTO) return 'menos de 1 min'
  if (ms < HORA) return `${Math.floor(ms / MINUTO)} min`
  if (ms < DIA) {
    const horas = Math.floor(ms / HORA)
    const minutos = Math.floor((ms % HORA) / MINUTO)
    return minutos ? `${horas} h ${minutos} min` : `${horas} h`
  }
  const dias = Math.floor(ms / DIA)
  const horas = Math.floor((ms % DIA) / HORA)
  return horas ? `${dias} d ${horas} h` : `${dias} d`
}

/**
 * «vence en 3 h 20 min» o «vencido hace 2 h». Vence si la fecha límite ya pasó, estricto como el
 * backend: en el instante exacto todavía no venció.
 */
export function describirVencimiento(instante: string, ahora: Date = new Date()) {
  const diferencia = new Date(instante).getTime() - ahora.getTime()
  return diferencia >= 0
    ? `vence en ${duracion(diferencia)}`
    : `vencido hace ${duracion(-diferencia)}`
}
