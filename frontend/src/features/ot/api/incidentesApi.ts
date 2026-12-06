import { isAxiosError } from 'axios'
import { cliente } from '../../../shared/api/cliente'
import type {
  CategoriaFalla,
  DatosIncidente,
  FotoIncidente,
  IncidenteResponse,
  VideoIncidente,
} from '../types'

/** Sube fotos al incidente (#71), en el campo «fotos»: se suben todas o ninguna. */
export async function subirFotosIncidente(
  idIncidente: number,
  archivos: readonly File[],
): Promise<FotoIncidente[]> {
  const formulario = new FormData()
  archivos.forEach((archivo) => formulario.append('fotos', archivo))
  const res = await cliente.post<FotoIncidente[]>(`/incidentes/${idIncidente}/fotos`, formulario)
  return res.data
}

export async function listarFotosIncidente(idIncidente: number): Promise<FotoIncidente[]> {
  const res = await cliente.get<FotoIncidente[]>(`/incidentes/${idIncidente}/fotos`)
  return res.data
}

/** Sube el video del incidente (#119), en el campo «video». Admite uno solo. */
export async function subirVideoIncidente(
  idIncidente: number,
  archivo: File,
): Promise<VideoIncidente> {
  const formulario = new FormData()
  formulario.append('video', archivo)
  const res = await cliente.post<VideoIncidente>(`/incidentes/${idIncidente}/video`, formulario)
  return res.data
}

/** Los datos del video del incidente, o null si no tiene (el backend responde 404). */
export async function obtenerVideoIncidente(idIncidente: number): Promise<VideoIncidente | null> {
  try {
    const res = await cliente.get<VideoIncidente>(`/incidentes/${idIncidente}/video`)
    return res.data
  } catch (error) {
    if (isAxiosError(error) && error.response?.status === 404) return null
    throw error
  }
}

/** Registra un incidente (CU-1): con OT, o en espera de un tercero (4b). */
export async function registrarIncidente(datos: DatosIncidente): Promise<IncidenteResponse> {
  const res = await cliente.post<IncidenteResponse>('/incidentes', datos)
  return res.data
}

/** Categorías de falla activas, ordenadas por nombre. Catálogo chico: sin paginar. */
export async function listarCategoriasFalla(): Promise<CategoriaFalla[]> {
  const res = await cliente.get<CategoriaFalla[]>('/categorias-falla')
  return res.data
}

/** Resuelve la espera de un tercero sin OT (CU-1 4b). */
export async function cerrarIncidenteSinOt(id: number): Promise<IncidenteResponse> {
  const res = await cliente.post<IncidenteResponse>(`/incidentes/${id}/cerrar-sin-ot`)
  return res.data
}

/** Resuelve la espera de un tercero con una OT: el SLA se cuenta desde ahora (CU-1 4b). */
export async function generarOtDeIncidente(id: number): Promise<IncidenteResponse> {
  const res = await cliente.post<IncidenteResponse>(`/incidentes/${id}/generar-ot`)
  return res.data
}
