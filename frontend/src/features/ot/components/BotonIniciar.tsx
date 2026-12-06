import { useState } from 'react'
import { useIniciarOrden } from '../hooks/useOrden'
import { mensajeErrorEjecucion, type ErrorEjecucion } from '../mensajesEjecucion'
import type { OrdenTrabajoDetalle } from '../types'
import './BotonIniciar.css'

type Props = {
  orden: Pick<OrdenTrabajoDetalle, 'id' | 'numero'>
}

/**
 * «Iniciar intervención» (CU-3 paso 2) para una OT Asignada: en la tarjeta de la bandeja y en la
 * intervención (HU-07). Si ya estaba En proceso, useIniciarOrden lo toma como éxito. Sin conexión,
 * el botón pasa a «Reintentar», como en el cierre (#147).
 */
export function BotonIniciar({ orden }: Props) {
  const iniciar = useIniciarOrden(orden.id)
  const [error, setError] = useState<ErrorEjecucion | null>(null)

  async function alIniciar() {
    setError(null)
    try {
      await iniciar.mutateAsync()
    } catch (e) {
      setError(mensajeErrorEjecucion(e, 'Cuando tengas señal, tocá «Reintentar».'))
    }
  }

  const reintentar = error?.tipo === 'sin-conexion'
  return (
    <div className="boton-iniciar">
      {error && (
        <p className="alerta alerta-error" role="alert">
          {error.mensaje}
        </p>
      )}
      <button
        type="button"
        className="boton boton-primario boton-grande"
        aria-label={
          reintentar
            ? `Reintentar el inicio de ${orden.numero}`
            : `Iniciar intervención de ${orden.numero}`
        }
        disabled={iniciar.isPending}
        onClick={alIniciar}
      >
        {iniciar.isPending ? 'Iniciando...' : reintentar ? 'Reintentar' : 'Iniciar intervención'}
      </button>
    </div>
  )
}
