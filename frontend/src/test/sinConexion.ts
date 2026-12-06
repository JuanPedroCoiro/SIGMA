import { http, HttpResponse } from 'msw/http'
import { servidor } from '../mocks/servidor'

/**
 * El navegador sin red (#147): avisa `offline`, como el celular sin señal, y los pedidos a esas
 * URLs fallan sin respuesta. Con el aviso, React Query pausa las mutaciones que no usan
 * `networkMode: 'always'`: así se comprueba que las acciones de la OT avisan en vez de quedar
 * «Enviando...».
 */
export function cortarLaRed(...urls: string[]) {
  window.dispatchEvent(new Event('offline'))
  servidor.use(...urls.map((url) => http.post(url, () => HttpResponse.error())))
}

/** Vuelve la red: el aviso `online` y los handlers de la API simulada. */
export function volverLaRed() {
  window.dispatchEvent(new Event('online'))
  servidor.resetHandlers()
}
