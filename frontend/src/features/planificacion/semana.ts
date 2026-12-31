const DIA_MS = 86_400_000
const NOMBRES_DIA = ['lunes', 'martes', 'miércoles', 'jueves', 'viernes', 'sábado', 'domingo']
const POR_VENCER_MS = 24 * 3_600_000

function aFecha(fecha: string) {
  return new Date(`${fecha}T00:00:00Z`)
}

/** Si es una fecha «AAAA-MM-DD» que existe: la de la URL la puede escribir cualquiera. */
export function esFechaValida(fecha: string): boolean {
  if (!/^\d{4}-\d{2}-\d{2}$/.test(fecha)) return false
  const dia = aFecha(fecha)
  // «2026-13-45» no se puede leer y «2026-02-30» se corre a marzo.
  return !Number.isNaN(dia.getTime()) && dia.toISOString().slice(0, 10) === fecha
}

/** Suma (o resta) días a una fecha «AAAA-MM-DD». */
export function sumarDias(fecha: string, dias: number): string {
  return new Date(aFecha(fecha).getTime() + dias * DIA_MS).toISOString().slice(0, 10)
}

/** El lunes de la semana de esa fecha, como el backend. */
export function lunesDe(fecha: string): string {
  const diaSemana = (aFecha(fecha).getUTCDay() + 6) % 7 // lunes = 0
  return sumarDias(fecha, -diaSemana)
}

/** «lunes 22/12». */
export function etiquetaDia(fecha: string): string {
  const dia = aFecha(fecha)
  const nombre = NOMBRES_DIA[(dia.getUTCDay() + 6) % 7]
  return `${nombre} ${fecha.slice(8, 10)}/${fecha.slice(5, 7)}`
}

/** Vence en las próximas 24 h, como la tarjeta del inicio. Las vencidas no cuentan. */
export function porVencer(
  orden: { fechaLimite: string | null; vencida: boolean },
  ahora = Date.now(),
): boolean {
  if (orden.vencida || orden.fechaLimite === null) return false
  const limite = new Date(orden.fechaLimite).getTime()
  return limite >= ahora && limite < ahora + POR_VENCER_MS
}
