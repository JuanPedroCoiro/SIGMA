import { cliente } from '../../../shared/api/cliente'
import type {
  CargaCuadrilla,
  DatosAsignacion,
  DatosCierre,
  DatosPausa,
  DatosPreventivas,
  DatosValidacion,
  DatosVerificacion,
  FotoCierre,
  MomentoFoto,
  OrdenTrabajoDetalle,
} from '../types'

export async function obtenerOrden(id: number): Promise<OrdenTrabajoDetalle> {
  const res = await cliente.get<OrdenTrabajoDetalle>(`/ordenes/${id}`)
  return res.data
}

export async function pausarOrden(id: number, datos: DatosPausa): Promise<OrdenTrabajoDetalle> {
  const res = await cliente.post<OrdenTrabajoDetalle>(`/ordenes/${id}/pausar`, datos)
  return res.data
}

export async function reanudarOrden(id: number): Promise<OrdenTrabajoDetalle> {
  const res = await cliente.post<OrdenTrabajoDetalle>(`/ordenes/${id}/reanudar`)
  return res.data
}

/** CU-3 paso 2, solo un técnico de la cuadrilla de la OT: Asignada → En proceso. */
export async function iniciarOrden(id: number): Promise<OrdenTrabajoDetalle> {
  const res = await cliente.post<OrdenTrabajoDetalle>(`/ordenes/${id}/iniciar`)
  return res.data
}

/** CU-19, solo la Jefatura. Responde el detalle de la OT ya anulada. */
export async function anularOrden(id: number, motivo: string): Promise<OrdenTrabajoDetalle> {
  const res = await cliente.post<OrdenTrabajoDetalle>(`/ordenes/${id}/anular`, { motivo })
  return res.data
}

/**
 * HU-09 (CU-5), solo la Jefatura: Cerrada técnica → Validada. Si al último cierre le falta la foto
 * Antes o la Después, 409 fotos-faltantes con `momentosFaltantes`; con `aceptarSinFotos` se valida
 * igual (3a).
 */
export async function validarOrden(
  id: number,
  datos: DatosValidacion,
): Promise<OrdenTrabajoDetalle> {
  const res = await cliente.post<OrdenTrabajoDetalle>(`/ordenes/${id}/validar`, datos)
  return res.data
}

/**
 * HU-09 (CU-5 3b), Operador o Jefatura: si el cruce volvió a comunicar. «No comunica» devuelve la
 * OT a Asignada, a la misma cuadrilla.
 */
export async function verificarOrden(
  id: number,
  datos: DatosVerificacion,
): Promise<OrdenTrabajoDetalle> {
  const res = await cliente.post<OrdenTrabajoDetalle>(`/ordenes/${id}/verificacion`, datos)
  return res.data
}

/** HU-09 (CU-5 4a), solo la Jefatura: vuelve a Asignada, a la misma cuadrilla, con el motivo. */
export async function observarOrden(id: number, motivo: string): Promise<OrdenTrabajoDetalle> {
  const res = await cliente.post<OrdenTrabajoDetalle>(`/ordenes/${id}/observar`, { motivo })
  return res.data
}

/** HU-05, solo la Jefatura. Todas o ninguna; responde las OTs actualizadas. */
export async function asignarOrdenes(datos: DatosAsignacion): Promise<OrdenTrabajoDetalle[]> {
  const res = await cliente.post<OrdenTrabajoDetalle[]>('/ordenes/asignar', datos)
  return res.data
}

/** HU-05 (3): cuántas OTs tiene cada cuadrilla para esa fecha. */
export async function obtenerCargaPorCuadrilla(fecha: string): Promise<CargaCuadrilla[]> {
  const res = await cliente.get<CargaCuadrilla[]>('/ordenes/carga-por-cuadrilla', {
    params: { fecha },
  })
  return res.data
}

/**
 * HU-06 (CU-6), solo la Jefatura: una OT preventiva por instalación. Todo o nada: con una
 * instalación inexistente o inactiva, 400 instalacion-invalida con `idsInstalacion`; con
 * asignación, los mismos errores que asignar (fecha-anterior). Responde las OTs creadas.
 */
export async function programarPreventivas(
  datos: DatosPreventivas,
): Promise<OrdenTrabajoDetalle[]> {
  const res = await cliente.post<OrdenTrabajoDetalle[]>('/ordenes/preventivas', datos)
  return res.data
}

/**
 * Cierre técnico (CU-3, HU-07 y HU-08) en un solo envío multipart: «datos» con el JSON del cierre
 * y las fotos ya comprimidas, cada una con su momento en «momentos» (en el mismo orden). Un
 * reintento repite el mismo idOperacion: el backend no cierra ni guarda las fotos de nuevo.
 */
export async function cerrarOrden(
  id: number,
  datos: DatosCierre,
  fotos: readonly { archivo: File; momento: MomentoFoto }[],
): Promise<OrdenTrabajoDetalle> {
  const formulario = new FormData()
  formulario.append('datos', new Blob([JSON.stringify(datos)], { type: 'application/json' }))
  fotos.forEach((foto) => {
    formulario.append('fotos', foto.archivo)
    formulario.append('momentos', foto.momento)
  })
  const res = await cliente.post<OrdenTrabajoDetalle>(`/ordenes/${id}/cerrar`, formulario)
  return res.data
}

/** Las fotos del cierre técnico (#90), en el orden en que se subieron. */
export async function listarFotosOrden(id: number): Promise<FotoCierre[]> {
  const res = await cliente.get<FotoCierre[]>(`/ordenes/${id}/fotos`)
  return res.data
}

/** HU-20 (CU-2 1a), solo el Técnico: Pendiente → Asignada a su cuadrilla, con la fecha de hoy. */
export async function tomarOrden(id: number): Promise<OrdenTrabajoDetalle> {
  const res = await cliente.post<OrdenTrabajoDetalle>(`/ordenes/${id}/tomar`)
  return res.data
}

/** HU-20, solo la cuadrilla que la tiene: Asignada o En proceso → Pendiente sin asignar. */
export async function liberarOrden(id: number): Promise<OrdenTrabajoDetalle> {
  const res = await cliente.post<OrdenTrabajoDetalle>(`/ordenes/${id}/liberar`)
  return res.data
}
