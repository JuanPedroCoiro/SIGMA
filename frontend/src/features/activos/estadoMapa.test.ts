import { describe, expect, it } from 'vitest'
import { describirVencimiento } from './estadoMapa'

const AHORA = new Date('2026-12-05T15:00:00Z')

function a(minutos: number) {
  return new Date(AHORA.getTime() + minutos * 60_000).toISOString()
}

describe('describirVencimiento', () => {
  it('futuro_enMinutos', () => {
    expect(describirVencimiento(a(45), AHORA)).toBe('vence en 45 min')
  })

  it('futuro_enHorasYMinutos', () => {
    expect(describirVencimiento(a(3 * 60 + 20), AHORA)).toBe('vence en 3 h 20 min')
  })

  it('futuro_horasJustas_sinMinutos', () => {
    expect(describirVencimiento(a(46 * 60), AHORA)).toBe('vence en 1 d 22 h')
    expect(describirVencimiento(a(5 * 60), AHORA)).toBe('vence en 5 h')
  })

  it('futuro_diasJustos_sinHoras', () => {
    expect(describirVencimiento(a(2 * 24 * 60), AHORA)).toBe('vence en 2 d')
  })

  it('pasado_diceVencidoHace', () => {
    expect(describirVencimiento(a(-2 * 60), AHORA)).toBe('vencido hace 2 h')
  })

  it('enElInstanteExacto_todaviaNoVencio', () => {
    expect(describirVencimiento(a(0), AHORA)).toBe('vence en menos de 1 min')
  })
})
