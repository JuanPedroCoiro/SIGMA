import { isAxiosError } from 'axios'
import { useState } from 'react'
import {
  obtenerProblemDetail,
  tipoProblema,
  TIPOS_PROBLEMA,
} from '../../../shared/api/problemDetail'
import { useTomarOrden } from '../../ot/hooks/useOrden'
import { ETIQUETA_PRIORIDAD } from '../../ot/types'
import { enlaceComoLlegar } from '../enlaceMapa'
import type { OrdenDeMiCuadrilla } from '../types'
import { Vencimiento } from './TarjetaMiOt'

type Props = {
  orden: OrdenDeMiCuadrilla
  onTomada: (mensaje: string) => void
  onError: (mensaje: string) => void
}

/**
 * Qué pasó al tomar: si ya no estaba pendiente (otra cuadrilla la tomó o la Jefatura la asignó al
 * mismo tiempo), el backend responde 400 con estadoActual, o 409 si chocó con otra versión de la OT.
 */
function sinConexion(error: unknown) {
  return isAxiosError(error) && !error.response
}

function mensajeErrorToma(error: unknown, numero: string) {
  if (sinConexion(error)) return 'No hay conexión. Cuando tengas señal, tocá «Reintentar».'
  const problema = obtenerProblemDetail(error)
  if (tipoProblema(problema) === TIPOS_PROBLEMA.transicionInvalida || problema?.status === 409) {
    return `${numero} ya no está pendiente: la tomó otra cuadrilla o la asignó la Jefatura.`
  }
  // Por ejemplo, si el técnico no integra ninguna cuadrilla.
  if (problema?.status === 400 && problema.detail) return problema.detail
  return `No se pudo tomar ${numero}. Volvé a intentar en unos minutos.`
}

/**
 * Una OT pendiente sin asignar (HU-20, CU-2 1a), con lo necesario para decidir si tomarla: qué
 * falla, dónde y para cuándo. Sin enlace al detalle: el técnico solo abre las de su cuadrilla.
 */
export function TarjetaSinAsignar({ orden, onTomada, onError }: Props) {
  const tomar = useTomarOrden(orden.id)
  const { instalacion } = orden
  const comoLlegar = enlaceComoLlegar(instalacion.latitud, instalacion.longitud)
  const titulo = `titulo-sin-asignar-${orden.id}`
  /** Sin conexión, el botón pasa a «Reintentar», como en el cierre (#147). */
  const [reintentar, setReintentar] = useState(false)

  async function alTomar() {
    setReintentar(false)
    try {
      await tomar.mutateAsync()
      onTomada(
        `Tomaste ${orden.numero}: quedó asignada a tu cuadrilla para hoy y ya está en tus OTs.`,
      )
    } catch (e) {
      setReintentar(sinConexion(e))
      onError(mensajeErrorToma(e, orden.numero))
    }
  }

  return (
    <li
      className={orden.vencida ? 'tarjeta-mi-ot tarjeta-mi-ot-vencida' : 'tarjeta-mi-ot'}
      aria-labelledby={titulo}
    >
      <div className="tarjeta-mi-ot-encabezado">
        <h3 id={titulo}>{orden.numero}</h3>
        {orden.tipo === 'PREVENTIVA' && <span className="estado estado-ot">Preventiva</span>}
        {orden.prioridad && (
          <span className={`prioridad prioridad-${orden.prioridad.toLowerCase()}`}>
            Prioridad {ETIQUETA_PRIORIDAD[orden.prioridad].toLowerCase()}
          </span>
        )}
      </div>

      {orden.categoria && <p className="tarjeta-mi-ot-categoria">{orden.categoria}</p>}
      {orden.descripcion && <p className="tarjeta-mi-ot-categoria">{orden.descripcion}</p>}

      <p className="tarjeta-mi-ot-instalacion">
        <strong>
          {instalacion.codigo} — {instalacion.nombre}
        </strong>
        {instalacion.direccion && <span>{instalacion.direccion}</span>}
        {instalacion.rutaZona && <span>{instalacion.rutaZona}</span>}
      </p>

      <dl className="tarjeta-mi-ot-datos">
        <dt>Vencimiento</dt>
        <dd>
          <Vencimiento orden={orden} />
        </dd>
      </dl>

      {orden.observacion && (
        <p className="alerta alerta-aviso" role="note">
          <strong>Observada por la Jefatura:</strong> {orden.observacion.motivo}
        </p>
      )}

      <div className="tarjeta-mi-ot-acciones">
        <button
          type="button"
          className="boton boton-primario boton-grande"
          aria-label={reintentar ? `Reintentar tomar ${orden.numero}` : `Tomar ${orden.numero}`}
          disabled={tomar.isPending}
          onClick={alTomar}
        >
          {tomar.isPending ? 'Tomando...' : reintentar ? 'Reintentar' : 'Tomar OT'}
        </button>
        {comoLlegar && (
          <a
            className="boton boton-secundario boton-grande"
            href={comoLlegar}
            target="_blank"
            rel="noreferrer"
            aria-label={`Cómo llegar a ${instalacion.codigo}`}
          >
            Cómo llegar
          </a>
        )}
      </div>
    </li>
  )
}
