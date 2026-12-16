import { useState, type FormEvent } from 'react'
import { useSesion } from '../../../app/sesion/useSesion'
import { obtenerProblemDetail } from '../../../shared/api/problemDetail'
import { Modal } from '../../../shared/components/Modal'
import { useVerificarOrden } from '../hooks/useOrden'
import {
  ETIQUETA_RESULTADO_VERIFICACION,
  LARGO_MAXIMO_COMENTARIO_VERIFICACION,
  type OrdenTrabajoDetalle,
  type ResultadoVerificacion,
} from '../types'
import './AccionesPausa.css'

type Props = {
  orden: Pick<OrdenTrabajoDetalle, 'id' | 'numero' | 'estado' | 'requiereVerificacion'>
}

/**
 * «Comunica» y «No comunica» (HU-09, CU-5 3b): el Operador, desde el centro de monitoreo, o la
 * Jefatura, con la OT cerrada técnicamente y solo si la lleva (las de incidentes de monitoreo, #167);
 * si no, no muestra nada. Cada uno pide un comentario
 * opcional. «No comunica» devuelve la OT a la misma cuadrilla, que ve el motivo en «Mis OTs».
 */
export function AccionesVerificacion({ orden }: Props) {
  const sesion = useSesion()
  const [resultado, setResultado] = useState<ResultadoVerificacion | null>(null)

  const rol = sesion.estado === 'autenticado' ? sesion.usuario.rol : null
  const puedeVerificar = rol === 'OPERADOR' || rol === 'JEFATURA'
  if (!puedeVerificar || !orden.requiereVerificacion || orden.estado !== 'CERRADA_TECNICA') {
    return null
  }

  return (
    <div className="acciones-pausa">
      <div className="modal-acciones">
        <button type="button" className="boton" onClick={() => setResultado('COMUNICA')}>
          Comunica
        </button>
        <button
          type="button"
          className="boton boton-secundario"
          onClick={() => setResultado('NO_COMUNICA')}
        >
          No comunica
        </button>
      </div>

      {resultado && (
        <DialogoVerificacion
          orden={orden}
          resultado={resultado}
          onCerrar={() => setResultado(null)}
        />
      )}
    </div>
  )
}

function DialogoVerificacion({
  orden,
  resultado,
  onCerrar,
}: Props & { resultado: ResultadoVerificacion; onCerrar: () => void }) {
  const verificar = useVerificarOrden(orden.id)
  const [comentario, setComentario] = useState('')
  const [error, setError] = useState<string | null>(null)
  const noComunica = resultado === 'NO_COMUNICA'

  async function enviar(evento: FormEvent) {
    evento.preventDefault()
    setError(null)
    try {
      await verificar.mutateAsync({ resultado, comentario: comentario.trim() || undefined })
      onCerrar()
    } catch (e) {
      setError(
        obtenerProblemDetail(e)?.detail ?? 'No se pudo guardar la verificación. Volvé a intentar.',
      )
    }
  }

  return (
    <Modal
      titulo={`${ETIQUETA_RESULTADO_VERIFICACION[resultado]}: ${orden.numero}`}
      onCerrar={onCerrar}
    >
      <form className="formulario-pausa" noValidate onSubmit={enviar}>
        <p>
          {noComunica
            ? 'La OT vuelve a la misma cuadrilla, que ve en «Mis OTs» que el cruce no comunica.'
            : 'La Jefatura ve que el cruce volvió a comunicar al validar la OT.'}
        </p>
        {error && (
          <p className="alerta alerta-error" role="alert">
            {error}
          </p>
        )}
        <div className="campo">
          <label htmlFor="verificacion-comentario">Comentario (opcional)</label>
          <textarea
            id="verificacion-comentario"
            rows={3}
            maxLength={LARGO_MAXIMO_COMENTARIO_VERIFICACION}
            value={comentario}
            onChange={(e) => setComentario(e.target.value)}
          />
        </div>
        <div className="modal-acciones">
          <button type="button" className="boton boton-secundario" onClick={onCerrar}>
            Cancelar
          </button>
          <button type="submit" className="boton" disabled={verificar.isPending}>
            {verificar.isPending ? 'Enviando...' : 'Confirmar'}
          </button>
        </div>
      </form>
    </Modal>
  )
}
