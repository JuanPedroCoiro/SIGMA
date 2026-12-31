import { zodResolver } from '@hookform/resolvers/zod'
import { useState } from 'react'
import { useForm, useWatch } from 'react-hook-form'
import { Modal } from '../../../shared/components/Modal'
import { aplicarErroresDelServidor } from '../../../shared/lib/erroresFormulario'
import { esquemaDescarte, type CamposDescarte, type ValoresDescarte } from '../esquemas'
import { useDescartarReclamo } from '../hooks/useReclamos'
import { ETIQUETA_MOTIVO_DESCARTE, MOTIVOS_DESCARTE } from '../types'

type Props = { id: number; numero: string }

/** Botón «Descartar» con el diálogo del motivo (CU-23 11a). */
export function AccionDescartar({ id, numero }: Props) {
  const [abierto, setAbierto] = useState(false)
  return (
    <>
      <button type="button" className="boton boton-peligro" onClick={() => setAbierto(true)}>
        Descartar
      </button>
      {abierto && <DialogoDescarte id={id} numero={numero} onCerrar={() => setAbierto(false)} />}
    </>
  )
}

function DialogoDescarte({ id, numero, onCerrar }: Props & { onCerrar: () => void }) {
  const descartar = useDescartarReclamo(id)
  const [errorGeneral, setErrorGeneral] = useState<string | null>(null)
  const {
    register,
    handleSubmit,
    setError,
    control,
    formState: { errors, isSubmitting },
  } = useForm<CamposDescarte, unknown, ValoresDescarte>({
    resolver: zodResolver(esquemaDescarte),
    defaultValues: { detalle: '' },
  })
  const motivo = useWatch({ control, name: 'motivo' })

  async function enviar(valores: ValoresDescarte) {
    setErrorGeneral(null)
    try {
      await descartar.mutateAsync(valores)
      onCerrar()
    } catch (error) {
      setErrorGeneral(aplicarErroresDelServidor(error, setError, ['motivo', 'detalle']))
    }
  }

  return (
    <Modal titulo={`Descartar ${numero}`} onCerrar={onCerrar}>
      <form noValidate onSubmit={handleSubmit(enviar)}>
        <p>El reclamo sale de la bandeja y no genera incidente. No se puede deshacer.</p>
        {errorGeneral && (
          <p className="alerta alerta-error" role="alert">
            {errorGeneral}
          </p>
        )}
        <div className="campo">
          <label htmlFor="descarte-motivo">Motivo</label>
          <select
            id="descarte-motivo"
            aria-invalid={errors.motivo ? true : undefined}
            aria-describedby={errors.motivo ? 'descarte-motivo-error' : undefined}
            {...register('motivo')}
          >
            <option value="">Elegí un motivo</option>
            {MOTIVOS_DESCARTE.map((m) => (
              <option key={m} value={m}>
                {ETIQUETA_MOTIVO_DESCARTE[m]}
              </option>
            ))}
          </select>
          {errors.motivo && (
            <span id="descarte-motivo-error" className="campo-error">
              {errors.motivo.message}
            </span>
          )}
        </div>
        <div className="campo">
          <label htmlFor="descarte-detalle">Detalle</label>
          <textarea
            id="descarte-detalle"
            rows={3}
            aria-required={motivo === 'OTRO'}
            aria-invalid={errors.detalle ? true : undefined}
            aria-describedby={errors.detalle ? 'descarte-detalle-error' : 'descarte-detalle-ayuda'}
            {...register('detalle')}
          />
          <span id="descarte-detalle-ayuda" className="campo-ayuda">
            {motivo === 'OTRO' ? 'Obligatorio.' : 'Opcional.'}
          </span>
          {errors.detalle && (
            <span id="descarte-detalle-error" className="campo-error">
              {errors.detalle.message}
            </span>
          )}
        </div>
        <div className="modal-acciones">
          <button type="button" className="boton boton-secundario" onClick={onCerrar}>
            Cancelar
          </button>
          <button type="submit" className="boton boton-peligro" disabled={isSubmitting}>
            {isSubmitting ? 'Descartando...' : 'Confirmar descarte'}
          </button>
        </div>
      </form>
    </Modal>
  )
}
