import { describe, expect, it } from 'vitest'
import { esFechaValida, etiquetaDia, lunesDe, porVencer, sumarDias } from './semana'

const HORA = 3_600_000

describe('fechas de la semana (#137)', () => {
  it('sumarDias_cruzaElMesYElAnio', () => {
    expect(sumarDias('2026-12-30', 3)).toBe('2027-01-02')
    expect(sumarDias('2027-03-01', -1)).toBe('2027-02-28')
  })

  it('lunesDe_cualquierDiaDeLaSemana', () => {
    expect(lunesDe('2026-12-21')).toBe('2026-12-21') // lunes
    expect(lunesDe('2026-12-19')).toBe('2026-12-14') // sábado
    expect(lunesDe('2026-12-27')).toBe('2026-12-21') // domingo
    expect(lunesDe('2027-01-01')).toBe('2026-12-28') // viernes, otro año
  })

  it('etiquetaDia_nombreYFecha', () => {
    expect(etiquetaDia('2026-12-21')).toBe('lunes 21/12')
    expect(etiquetaDia('2026-12-27')).toBe('domingo 27/12')
  })

  it('porVencer_soloEnLasProximas24Horas', () => {
    const ahora = Date.now()
    const en = (horas: number) => new Date(ahora + horas * HORA).toISOString()
    expect(porVencer({ fechaLimite: en(2), vencida: false }, ahora)).toBe(true)
    expect(porVencer({ fechaLimite: en(30), vencida: false }, ahora)).toBe(false)
    expect(porVencer({ fechaLimite: en(-1), vencida: true }, ahora)).toBe(false)
    expect(porVencer({ fechaLimite: null, vencida: false }, ahora)).toBe(false)
  })

  it('esFechaValida_soloFechasQueExisten', () => {
    expect(esFechaValida('2026-12-21')).toBe(true)
    expect(esFechaValida('2026-13-45')).toBe(false)
    expect(esFechaValida('2026-02-30')).toBe(false)
    expect(esFechaValida('mañana')).toBe(false)
  })
})
