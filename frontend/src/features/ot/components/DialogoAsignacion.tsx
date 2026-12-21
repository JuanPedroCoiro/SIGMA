import { zodResolver } from '@hookform/resolvers/zod'
import { useState } from 'react'
import { useForm, useWatch } from 'react-hook-form'
import { Modal } from '../../../shared/components/Modal'
import { aplicarErroresDelServidor } from '../../../shared/lib/erroresFormulario'
import { formatearFechaMontevideo, hoyEnMontevideo } from '../../../shared/lib/fechas'
import { useCuadrillas } from '../../administracion/hooks/useCuadrillas'
import { esquemaAsignacion, type CamposAsignacion, type ValoresAsignacion } from '../esquemas'
import { useAsignarOrdenes, useCargaPorCuadrilla } from '../hooks/useOrden'
import {
  esReprogramacion,
  ETIQUETA_MOTIVO_REPROGRAMACION,
  MOTIVOS_REPROGRAMACION,
  type EstadoOT,
} from '../types'
import { textoCuadrilla } from '../textoCuadrilla'

type Orden = {
  id: number
  numero: string
  estado: EstadoOT
  /** Nombre de la cuadrilla actual; null si no está asignada. */
  cuadrilla: string | null
  /** aaaa-mm-dd; null si no está asignada. */
  fechaEjecucion: string | null
}

type Props = {
  ordenes: Orden[]
  onCerrar: () => void
  /** Después de asignar: por ejemplo, para limpiar la selección del tablero. */
  onAsignadas: () => void
}

/**
 * Asignar o reasignar una o más OTs a una cuadrilla con fecha de ejecución (HU-05, CU-2). Todas o
 * ninguna. Muestra cuántas OTs ya tiene cada cuadrilla ese día (3). Si todas las OTs ya están
 * asignadas se titula «Reasignar» (CU-2 5a); si alguna lo está, muestra su asignación actual (#87).
 * Una cuadrilla sin técnicos activos se marca y, si se elige, se advierte que nadie va a ver las OTs
 * hasta sumarle uno; la Jefatura puede asignar igual (#124). Si cambia la fecha de alguna OT
 * asignada, pide el motivo de la reprogramación (RF-10).
 */
export function DialogoAsignacion({ ordenes, onCerrar, onAsignadas }: Props) {
  const asignar = useAsignarOrdenes()
  const cuadrillas = useCuadrillas()
  const [errorGeneral, setErrorGeneral] = useState<string | null>(null)
  const {
    register,
    handleSubmit,
    setError,
    control,
    formState: { errors, isSubmitting },
  } = useForm<CamposAsignacion, unknown, ValoresAsignacion>({
    resolver: zodResolver(
      esquemaAsignacion((fecha) => ordenes.some((o) => esReprogramacion(o, fecha))),
    ),
    defaultValues: {
      fechaEjecucion: fechaInicial(ordenes),
      idCuadrilla: '',
      motivo: '',
      detalle: '',
    },
  })
  const fecha = useWatch({ control, name: 'fechaEjecucion' })
  const idCuadrilla = useWatch({ control, name: 'idCuadrilla' })
  const motivo = useWatch({ control, name: 'motivo' })
  const reprogramadas = fecha ? ordenes.filter((o) => esReprogramacion(o, fecha)) : []
  const carga = useCargaPorCuadrilla(fecha)
  const ordenesDeCuadrilla = new Map((carga.data ?? []).map((c) => [c.idCuadrilla, c.ordenes]))
  const activas = (cuadrillas.data ?? []).filter((c) => c.activa)
  const elegida = activas.find((c) => String(c.id) === String(idCuadrilla))

  async function enviar(valores: ValoresAsignacion) {
    setErrorGeneral(null)
    try {
      await asignar.mutateAsync({ idsOrdenTrabajo: ordenes.map((o) => o.id), ...valores })
      onAsignadas()
    } catch (error) {
      setErrorGeneral(
        aplicarErroresDelServidor(error, setError, [
          'fechaEjecucion',
          'idCuadrilla',
          'motivo',
          'detalle',
        ]),
      )
    }
  }

  const asignadas = ordenes.filter((o) => o.estado === 'ASIGNADA')
  const reasigna = asignadas.length === ordenes.length
  const verbo = reasigna ? 'Reasignar' : 'Asignar'
  const titulo =
    ordenes.length === 1 ? `${verbo} ${ordenes[0].numero}` : `${verbo} ${ordenes.length} OTs`

  return (
    <Modal titulo={titulo} onCerrar={onCerrar}>
      <form noValidate onSubmit={handleSubmit(enviar)}>
        {ordenes.length > 1 && <p>{ordenes.map((o) => o.numero).join(', ')}</p>}
        {asignadas.length > 0 && (
          <section aria-labelledby="asignacion-actual">
            <h3 id="asignacion-actual" className="campo-ayuda">
              Asignación actual
            </h3>
            <ul>
              {asignadas.map((o) => (
                <li key={o.id}>{textoAsignacionActual(o)}</li>
              ))}
            </ul>
          </section>
        )}
        {errorGeneral && (
          <p className="alerta alerta-error" role="alert">
            {errorGeneral}
          </p>
        )}

        <div className="campo">
          <label htmlFor="asignacion-fecha">Fecha de ejecución</label>
          <input
            id="asignacion-fecha"
            type="date"
            min={hoyEnMontevideo()}
            aria-invalid={errors.fechaEjecucion ? true : undefined}
            aria-describedby={errors.fechaEjecucion ? 'asignacion-fecha-error' : undefined}
            {...register('fechaEjecucion')}
          />
          {errors.fechaEjecucion && (
            <span id="asignacion-fecha-error" className="campo-error">
              {errors.fechaEjecucion.message}
            </span>
          )}
        </div>

        {reprogramadas.length > 0 && (
          <>
            <div className="campo">
              <label htmlFor="asignacion-motivo">Motivo de la reprogramación</label>
              <select
                id="asignacion-motivo"
                aria-invalid={errors.motivo ? true : undefined}
                aria-describedby={
                  errors.motivo ? 'asignacion-motivo-error' : 'asignacion-motivo-ayuda'
                }
                {...register('motivo')}
              >
                <option value="">Elegí un motivo</option>
                {MOTIVOS_REPROGRAMACION.map((m) => (
                  <option key={m} value={m}>
                    {ETIQUETA_MOTIVO_REPROGRAMACION[m]}
                  </option>
                ))}
              </select>
              <span id="asignacion-motivo-ayuda" className="campo-ayuda">
                Cambia la fecha de {reprogramadas.map((o) => o.numero).join(', ')}.
              </span>
              {errors.motivo && (
                <span id="asignacion-motivo-error" className="campo-error">
                  {errors.motivo.message}
                </span>
              )}
            </div>
            <div className="campo">
              <label htmlFor="asignacion-detalle">Detalle</label>
              <textarea
                id="asignacion-detalle"
                rows={3}
                aria-required={motivo === 'OTRO'}
                aria-invalid={errors.detalle ? true : undefined}
                aria-describedby={
                  errors.detalle ? 'asignacion-detalle-error' : 'asignacion-detalle-ayuda'
                }
                {...register('detalle')}
              />
              <span id="asignacion-detalle-ayuda" className="campo-ayuda">
                {motivo === 'OTRO' ? 'Obligatorio.' : 'Opcional.'}
              </span>
              {errors.detalle && (
                <span id="asignacion-detalle-error" className="campo-error">
                  {errors.detalle.message}
                </span>
              )}
            </div>
          </>
        )}

        <div className="campo">
          <label htmlFor="asignacion-cuadrilla">Cuadrilla</label>
          <select
            id="asignacion-cuadrilla"
            aria-invalid={errors.idCuadrilla ? true : undefined}
            aria-describedby={
              errors.idCuadrilla ? 'asignacion-cuadrilla-error' : 'asignacion-cuadrilla-ayuda'
            }
            {...register('idCuadrilla')}
          >
            <option value="">Elegí una cuadrilla</option>
            {activas.map((c) => (
              <option key={c.id} value={c.id}>
                {textoCuadrilla(c, carga.data ? (ordenesDeCuadrilla.get(c.id) ?? 0) : null)}
              </option>
            ))}
          </select>
          <span id="asignacion-cuadrilla-ayuda" className="campo-ayuda">
            Junto a cada cuadrilla, cuántas OTs ya tiene ese día.
          </span>
          {elegida?.tecnicosActivos === 0 && (
            <p className="alerta alerta-aviso" role="status">
              {elegida.nombre} no tiene técnicos activos: nadie va a ver{' '}
              {ordenes.length === 1 ? 'esta OT' : 'estas OTs'} en «Mis OTs» hasta que le sumes uno.
              Podés asignar igual.
            </p>
          )}
          {cuadrillas.isError && (
            <span className="campo-error">No se pudieron cargar las cuadrillas.</span>
          )}
          {errors.idCuadrilla && (
            <span id="asignacion-cuadrilla-error" className="campo-error">
              {errors.idCuadrilla.message}
            </span>
          )}
        </div>

        <div className="modal-acciones">
          <button type="button" className="boton boton-secundario" onClick={onCerrar}>
            Cancelar
          </button>
          <button type="submit" className="boton" disabled={isSubmitting}>
            {isSubmitting ? (reasigna ? 'Reasignando...' : 'Asignando...') : verbo}
          </button>
        </div>
      </form>
    </Modal>
  )
}

/**
 * Si todas están asignadas para el mismo día y ese día no pasó, se propone ese: cambiar solo la
 * cuadrilla no las reprograma. Si no, hoy.
 */
function fechaInicial(ordenes: Orden[]) {
  const hoy = hoyEnMontevideo()
  const fecha = ordenes[0]?.fechaEjecucion
  const comun = ordenes.every((o) => o.estado === 'ASIGNADA' && o.fechaEjecucion === fecha)
  return comun && fecha && fecha >= hoy ? fecha : hoy
}

function textoAsignacionActual(orden: Orden) {
  const fecha = orden.fechaEjecucion ? formatearFechaMontevideo(orden.fechaEjecucion) : 'sin fecha'
  return `${orden.numero}: ${orden.cuadrilla ?? 'sin cuadrilla'}, ${fecha}`
}
