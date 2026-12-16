import { zodResolver } from '@hookform/resolvers/zod'
import { useState } from 'react'
import { useForm } from 'react-hook-form'
import { useSesion } from '../../../app/sesion/useSesion'
import {
  obtenerProblemDetail,
  tipoProblema,
  TIPOS_PROBLEMA,
} from '../../../shared/api/problemDetail'
import { DialogoConfirmacion } from '../../../shared/components/DialogoConfirmacion'
import { Modal } from '../../../shared/components/Modal'
import { aplicarErroresDelServidor } from '../../../shared/lib/erroresFormulario'
import { esquemaObservacion, type ValoresObservacion } from '../esquemas'
import { useObservarOrden, useValidarOrden } from '../hooks/useOrden'
import {
  ETIQUETA_MOMENTO,
  LARGO_MAXIMO_OBSERVACION,
  type MomentoFoto,
  type OrdenTrabajoDetalle,
} from '../types'
import './AccionesPausa.css'

type Props = {
  orden: Pick<
    OrdenTrabajoDetalle,
    'id' | 'numero' | 'estado' | 'fotosFaltantes' | 'requiereVerificacion' | 'verificacion'
  >
}

/** «la foto Antes y la foto Después». */
function textoFaltantes(momentos: readonly MomentoFoto[]) {
  return momentos.map((m) => `la foto ${ETIQUETA_MOMENTO[m]}`).join(' y ')
}

/**
 * «Validar» y «Observar» (HU-09, CU-5): solo la Jefatura y con la OT cerrada técnicamente; si no,
 * no muestra nada. Validar pide confirmación (es irreversible); si al cierre le falta la foto Antes
 * o la Después, la confirmación lo advierte (3a) y se valida igual. Si la OT lleva la verificación
 * remota (las de incidentes de monitoreo, #167) y el Operador no verificó que el cruce comunica, la
 * confirmación pide por qué se valida igual (3b). Observar pide el motivo,
 * que la cuadrilla ve en «Mis OTs» (4a).
 */
export function AccionesValidacion({ orden }: Props) {
  const sesion = useSesion()
  const validar = useValidarOrden(orden.id)
  const [confirmando, setConfirmando] = useState(false)
  // Lo que faltaba según el servidor, si respondió 409 (por ejemplo, si el detalle estaba viejo).
  const [faltantesDelServidor, setFaltantesDelServidor] = useState<MomentoFoto[] | null>(null)
  // El servidor dijo que falta la verificación (3b), aunque el detalle la mostraba.
  const [sinVerificacionDelServidor, setSinVerificacionDelServidor] = useState(false)
  const [motivoSinVerificacion, setMotivoSinVerificacion] = useState('')
  const [errorMotivo, setErrorMotivo] = useState<string | null>(null)
  const [observando, setObservando] = useState(false)
  const [error, setError] = useState<string | null>(null)

  const esJefatura = sesion.estado === 'autenticado' && sesion.usuario.rol === 'JEFATURA'
  if (!esJefatura || orden.estado !== 'CERRADA_TECNICA') return null

  const faltantes = faltantesDelServidor ?? orden.fotosFaltantes
  const sinVerificar = orden.requiereVerificacion && orden.verificacion?.resultado !== 'COMUNICA'
  const pideMotivo = sinVerificar || sinVerificacionDelServidor

  function cerrarConfirmacion() {
    setConfirmando(false)
    setFaltantesDelServidor(null)
    setSinVerificacionDelServidor(false)
    setMotivoSinVerificacion('')
    setErrorMotivo(null)
  }

  async function confirmarValidacion() {
    setError(null)
    const motivo = motivoSinVerificacion.trim()
    if (pideMotivo && !motivo) {
      setErrorMotivo('Indicá por qué validás sin la verificación remota.')
      return
    }
    setErrorMotivo(null)
    try {
      // Si ya se le mostró la advertencia, la confirmación vale como «validar igual» (3a y 3b).
      await validar.mutateAsync({
        aceptarSinFotos: faltantes.length > 0,
        motivoSinVerificacion: pideMotivo ? motivo : undefined,
      })
      cerrarConfirmacion()
    } catch (e) {
      const problema = obtenerProblemDetail(e)
      const tipo = tipoProblema(problema)
      if (tipo === TIPOS_PROBLEMA.fotosFaltantes) {
        setFaltantesDelServidor((problema?.momentosFaltantes as MomentoFoto[] | undefined) ?? [])
        return
      }
      if (tipo === TIPOS_PROBLEMA.verificacionFaltante) {
        setSinVerificacionDelServidor(true)
        return
      }
      cerrarConfirmacion()
      setError(problema?.detail ?? 'No se pudo validar la OT. Volvé a intentar.')
    }
  }

  return (
    <div className="acciones-pausa">
      {error && (
        <p className="alerta alerta-error" role="alert">
          {error}
        </p>
      )}
      {orden.fotosFaltantes.length > 0 && (
        <p className="alerta alerta-aviso" role="status">
          Al cierre le falta {textoFaltantes(orden.fotosFaltantes)}.
        </p>
      )}
      {sinVerificar && (
        <p className="alerta alerta-aviso" role="status">
          Nadie verificó todavía que el cruce comunique.
        </p>
      )}
      <div className="modal-acciones">
        <button type="button" className="boton" onClick={() => setConfirmando(true)}>
          Validar
        </button>
        <button
          type="button"
          className="boton boton-secundario"
          onClick={() => setObservando(true)}
        >
          Observar
        </button>
      </div>

      {confirmando && (
        <DialogoConfirmacion
          titulo={`Validar ${orden.numero}`}
          textoConfirmar={faltantes.length > 0 ? 'Validar sin esas fotos' : 'Confirmar validación'}
          onConfirmar={confirmarValidacion}
          onCancelar={cerrarConfirmacion}
          procesando={validar.isPending}
        >
          {faltantes.length > 0 && (
            <p className="alerta alerta-aviso" role="alert">
              Al cierre le falta {textoFaltantes(faltantes)}. Si validás igual, la OT queda en el
              historial de la instalación sin esas fotos.
            </p>
          )}
          {pideMotivo && (
            <div className="campo">
              <label htmlFor="motivo-sin-verificacion">
                Nadie verificó que el cruce comunique. Indicá por qué validás igual
              </label>
              <textarea
                id="motivo-sin-verificacion"
                rows={3}
                maxLength={LARGO_MAXIMO_OBSERVACION}
                aria-required
                aria-invalid={errorMotivo ? true : undefined}
                aria-describedby={errorMotivo ? 'motivo-sin-verificacion-error' : undefined}
                value={motivoSinVerificacion}
                onChange={(e) => setMotivoSinVerificacion(e.target.value)}
              />
              {errorMotivo && (
                <span id="motivo-sin-verificacion-error" className="campo-error">
                  {errorMotivo}
                </span>
              )}
            </div>
          )}
          <p>La OT queda validada y pasa al historial de la instalación. No se puede deshacer.</p>
        </DialogoConfirmacion>
      )}

      {observando && <DialogoObservacion orden={orden} onCerrar={() => setObservando(false)} />}
    </div>
  )
}

function DialogoObservacion({ orden, onCerrar }: Props & { onCerrar: () => void }) {
  const observar = useObservarOrden(orden.id)
  const [errorGeneral, setErrorGeneral] = useState<string | null>(null)
  const {
    register,
    handleSubmit,
    setError,
    formState: { errors, isSubmitting },
  } = useForm<ValoresObservacion>({
    resolver: zodResolver(esquemaObservacion),
    defaultValues: { motivo: '' },
  })

  async function enviar(valores: ValoresObservacion) {
    setErrorGeneral(null)
    try {
      await observar.mutateAsync(valores.motivo)
      onCerrar()
    } catch (error) {
      setErrorGeneral(aplicarErroresDelServidor(error, setError, ['motivo']))
    }
  }

  return (
    <Modal titulo={`Observar ${orden.numero}`} onCerrar={onCerrar}>
      <form className="formulario-pausa" noValidate onSubmit={handleSubmit(enviar)}>
        <p>
          La OT vuelve a la misma cuadrilla, que ve el motivo en «Mis OTs» y la cierra de nuevo.
        </p>
        {errorGeneral && (
          <p className="alerta alerta-error" role="alert">
            {errorGeneral}
          </p>
        )}
        <div className="campo">
          <label htmlFor="observacion-motivo">Qué hay que corregir</label>
          <textarea
            id="observacion-motivo"
            rows={4}
            maxLength={LARGO_MAXIMO_OBSERVACION}
            aria-required
            aria-invalid={errors.motivo ? true : undefined}
            aria-describedby={errors.motivo ? 'observacion-motivo-error' : undefined}
            {...register('motivo')}
          />
          {errors.motivo && (
            <span id="observacion-motivo-error" className="campo-error">
              {errors.motivo.message}
            </span>
          )}
        </div>
        <div className="modal-acciones">
          <button type="button" className="boton boton-secundario" onClick={onCerrar}>
            Cancelar
          </button>
          <button type="submit" className="boton" disabled={isSubmitting}>
            {isSubmitting ? 'Enviando...' : 'Observar'}
          </button>
        </div>
      </form>
    </Modal>
  )
}
