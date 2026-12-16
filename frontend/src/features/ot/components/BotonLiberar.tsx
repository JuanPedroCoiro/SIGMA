import { useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { DialogoConfirmacion } from '../../../shared/components/DialogoConfirmacion'
import { useLiberarOrden } from '../hooks/useOrden'
import { mensajeErrorEjecucion } from '../mensajesEjecucion'
import type { OrdenTrabajoDetalle } from '../types'

type Props = {
  orden: Pick<OrdenTrabajoDetalle, 'id' | 'numero' | 'estado'>
}

/**
 * «Liberar OT» (HU-20): la cuadrilla suelta una OT Asignada o En proceso y vuelve a Pendiente sin
 * asignar. Pide confirmación: después el técnico ya no la puede abrir, así que vuelve a «Mis OTs»
 * con el aviso.
 */
export function BotonLiberar({ orden }: Props) {
  const liberar = useLiberarOrden(orden.id)
  const navigate = useNavigate()
  const [confirmando, setConfirmando] = useState(false)
  const [error, setError] = useState<string | null>(null)

  async function confirmar() {
    setError(null)
    try {
      await liberar.mutateAsync()
      navigate('/mis-ots', {
        state: { mensaje: `Liberaste ${orden.numero}: volvió a las pendientes sin asignar.` },
      })
    } catch (e) {
      setConfirmando(false)
      // El diálogo se cierra: no hay «Reintentar», se vuelve a tocar «Liberar OT» (#147).
      setError(mensajeErrorEjecucion(e, 'Volvé a tocar «Liberar OT» cuando tengas señal.').mensaje)
    }
  }

  return (
    <div className="boton-liberar">
      {error && (
        <p className="alerta alerta-error" role="alert">
          {error}
        </p>
      )}
      <button
        type="button"
        className="boton boton-secundario"
        aria-label={`Liberar ${orden.numero}`}
        onClick={() => setConfirmando(true)}
      >
        Liberar OT
      </button>

      {confirmando && (
        <DialogoConfirmacion
          titulo={`Liberar ${orden.numero}`}
          textoConfirmar="Liberar"
          onConfirmar={confirmar}
          onCancelar={() => setConfirmando(false)}
          procesando={liberar.isPending}
        >
          <p>
            La OT vuelve a las pendientes sin asignar: deja de estar en tus OTs y la puede tomar
            otra cuadrilla o asignarla la Jefatura.
          </p>
          {orden.estado === 'EN_PROCESO' && (
            <p className="alerta alerta-aviso" role="alert">
              Ya la iniciaste: lo que cargaste del cierre y no enviaste se pierde.
            </p>
          )}
        </DialogoConfirmacion>
      )}
    </div>
  )
}
