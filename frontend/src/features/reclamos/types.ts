/** Reclamos por mensajería (HU-22 y HU-23, CU-23): lo que devuelve /api/v1/reclamos. */

export type CanalReclamo = 'TELEGRAM' | 'SIMULADO'

export type EstadoReclamo =
  'EN_CONVERSACION' | 'POR_REVISAR' | 'CONVERTIDO' | 'DESCARTADO' | 'ABANDONADO'

export type AutorMensaje = 'PERSONA' | 'SISTEMA'

export type TipoMensaje = 'TEXTO' | 'FOTO' | 'UBICACION'

export const ETIQUETA_CANAL: Record<CanalReclamo, string> = {
  TELEGRAM: 'Telegram',
  SIMULADO: 'Canal simulado',
}

/** Una fila de la bandeja. La instalación es la que indicó la persona; la categoría, la de la IA. */
export type ReclamoPorRevisar = {
  id: number
  numero: string
  canal: CanalReclamo
  confirmadoEn: string
  descripcion: string | null
  codigoInstalacion: string | null
  nombreInstalacion: string | null
  direccion: string | null
  categoriaPropuesta: string | null
  cantidadFotos: number
}

export type InstalacionReclamo = {
  id: number
  codigo: string
  nombre: string
  latitud: number
  longitud: number
}

export type MensajeReclamo = {
  autor: AutorMensaje
  tipo: TipoMensaje
  texto: string | null
  enviadoEn: string
}

/** Lo que sugirió la IA (RF-32): cualquiera puede faltar. Es una sugerencia, nunca se aplica sola. */
export type PropuestaIa = {
  categoria: { id: number; nombre: string } | null
  instalacion: InstalacionReclamo | null
  fotoEsSemaforo: boolean | null
}

/** El detalle para decidir (CU-23 paso 10). No trae el id del chat: es un dato personal. */
export type ReclamoDetalle = {
  id: number
  numero: string
  canal: CanalReclamo
  estado: EstadoReclamo
  confirmadoEn: string | null
  descripcion: string | null
  instalacion: InstalacionReclamo | null
  latitud: number | null
  longitud: number | null
  direccion: string | null
  propuesta: PropuestaIa
  mensajes: MensajeReclamo[]
  idsFotos: number[]
}

/** La imagen la sirve el backend con la sesión, como las fotos del incidente. */
export function urlFotoReclamo(idReclamo: number, idFoto: number): string {
  return `/api/v1/reclamos/${idReclamo}/fotos/${idFoto}`
}
