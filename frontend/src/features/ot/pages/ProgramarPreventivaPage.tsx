import { zodResolver } from '@hookform/resolvers/zod'
import { useState } from 'react'
import { useForm, useWatch } from 'react-hook-form'
import { Link } from 'react-router-dom'
import {
  obtenerProblemDetail,
  tipoProblema,
  TIPOS_PROBLEMA,
} from '../../../shared/api/problemDetail'
import { aplicarErroresDelServidor } from '../../../shared/lib/erroresFormulario'
import { formatearFechaMontevideo, hoyEnMontevideo } from '../../../shared/lib/fechas'
import { etiquetaInstalacion } from '../../activos/etiquetas'
import type { Instalacion } from '../../activos/types'
import { useCuadrillas } from '../../administracion/hooks/useCuadrillas'
import { SelectorInstalaciones } from '../components/SelectorInstalaciones'
import { esquemaPreventiva, type CamposPreventiva, type ValoresPreventiva } from '../esquemas'
import { useCargaPorCuadrilla, useProgramarPreventivas } from '../hooks/useOrden'
import { textoCuadrilla } from '../textoCuadrilla'
import {
  LARGO_MAXIMO_DESCRIPCION_OT,
  MAXIMO_INSTALACIONES_PREVENTIVA,
  type OrdenTrabajoDetalle,
} from '../types'
import './ProgramarPreventivaPage.css'

const CAMPOS = ['descripcion', 'fechaPrevista', 'idCuadrilla', 'fechaEjecucion'] as const

const VALORES_INICIALES: CamposPreventiva = {
  descripcion: '',
  fechaPrevista: '',
  asignar: false,
  idCuadrilla: '',
  fechaEjecucion: '',
}

/**
 * Programar OTs preventivas (HU-06, CU-6), solo la Jefatura: una OT por instalación elegida, sin
 * incidente ni SLA. Opcionalmente nacen asignadas, con la carga de cada cuadrilla ese día como en
 * CU-2 y el aviso de cuadrilla sin técnicos activos (#124). Todo o nada: si algo falla, no se crea
 * ninguna. Al terminar muestra cuántas se crearon y sus números.
 */
export function ProgramarPreventivaPage() {
  const programar = useProgramarPreventivas()
  const cuadrillas = useCuadrillas()
  const [elegidas, setElegidas] = useState<Instalacion[]>([])
  const [errorInstalaciones, setErrorInstalaciones] = useState<string | null>(null)
  const [errorGeneral, setErrorGeneral] = useState<string | null>(null)
  const [creadas, setCreadas] = useState<OrdenTrabajoDetalle[] | null>(null)
  const {
    register,
    handleSubmit,
    setError,
    control,
    reset,
    formState: { errors, isSubmitting },
  } = useForm<CamposPreventiva, unknown, ValoresPreventiva>({
    resolver: zodResolver(esquemaPreventiva),
    defaultValues: VALORES_INICIALES,
  })
  const asignar = useWatch({ control, name: 'asignar' })
  const fechaEjecucion = useWatch({ control, name: 'fechaEjecucion' })
  const idCuadrilla = useWatch({ control, name: 'idCuadrilla' })
  const carga = useCargaPorCuadrilla(asignar ? fechaEjecucion : '')
  const ordenesDeCuadrilla = new Map((carga.data ?? []).map((c) => [c.idCuadrilla, c.ordenes]))
  const activas = (cuadrillas.data ?? []).filter((c) => c.activa)
  const elegida = activas.find((c) => String(c.id) === idCuadrilla)

  function cambiarElegidas(lista: Instalacion[]) {
    setElegidas(lista)
    // Si ya se mostró el error, se actualiza mientras corrige; si no, no se adelanta.
    if (errorInstalaciones) setErrorInstalaciones(errorDeLista(lista))
  }

  async function enviar(valores: ValoresPreventiva) {
    setErrorGeneral(null)
    const errorLista = errorDeLista(elegidas)
    setErrorInstalaciones(errorLista)
    if (errorLista) return
    try {
      const resultado = await programar.mutateAsync({
        idsInstalacion: elegidas.map((i) => i.id),
        ...valores,
      })
      setCreadas(resultado)
    } catch (error) {
      const problema = obtenerProblemDetail(error)
      if (tipoProblema(problema) === TIPOS_PROBLEMA.instalacionInvalida) {
        const ids = Array.isArray(problema?.idsInstalacion)
          ? (problema.idsInstalacion as number[])
          : []
        const codigos = elegidas.filter((i) => ids.includes(i.id)).map((i) => i.codigo)
        // Si el backend no dice cuáles (o no coinciden con las elegidas), un mensaje general (#176).
        setErrorInstalaciones(
          codigos.length > 0
            ? `Ya no están activas: ${codigos.join(', ')}. Quitalas y volvé a intentar.`
            : 'Alguna de las instalaciones elegidas ya no está activa. Revisá la lista y volvé a intentar.',
        )
        return
      }
      setErrorGeneral(aplicarErroresDelServidor(error, setError, CAMPOS))
    }
  }

  function programarOtra() {
    setCreadas(null)
    setElegidas([])
    setErrorInstalaciones(null)
    setErrorGeneral(null)
    reset(VALORES_INICIALES)
  }

  if (creadas) {
    return (
      <section className="programar-preventiva">
        <h1>Programar preventiva</h1>
        <p className="alerta alerta-exito" role="status">
          {creadas.length === 1
            ? 'Se creó 1 OT preventiva.'
            : `Se crearon ${creadas.length} OTs preventivas.`}
        </p>
        <ul className="programar-preventiva-creadas">
          {creadas.map((ot) => (
            <li key={ot.id}>
              <Link to={`/ordenes/${ot.id}`}>{ot.numero}</Link>
              {' — '}
              {etiquetaInstalacion(ot.instalacion)}
              {ot.cuadrilla &&
                ot.fechaEjecucion &&
                `, ${ot.cuadrilla.nombre} el ${formatearFechaMontevideo(ot.fechaEjecucion)}`}
            </li>
          ))}
        </ul>
        <div className="programar-preventiva-acciones">
          <Link to="/pendientes" className="boton boton-secundario">
            Ver Pendientes
          </Link>
          <button type="button" className="boton boton-primario" onClick={programarOtra}>
            Programar otra
          </button>
        </div>
      </section>
    )
  }

  return (
    <section className="programar-preventiva">
      <h1>Programar preventiva</h1>
      <p className="campo-ayuda">
        Se crea una OT preventiva por instalación, sin incidente ni plazo de SLA.
      </p>

      <form
        className="programar-preventiva-form"
        noValidate
        onSubmit={handleSubmit(enviar, () => setErrorInstalaciones(errorDeLista(elegidas)))}
      >
        {errorGeneral && (
          <p className="alerta alerta-error" role="alert">
            {errorGeneral}
          </p>
        )}

        <SelectorInstalaciones
          elegidas={elegidas}
          onCambio={cambiarElegidas}
          error={errorInstalaciones}
        />

        <div className="campo">
          <label htmlFor="preventiva-descripcion">Trabajo a realizar</label>
          <textarea
            id="preventiva-descripcion"
            rows={4}
            maxLength={LARGO_MAXIMO_DESCRIPCION_OT}
            aria-invalid={errors.descripcion ? true : undefined}
            aria-describedby={errors.descripcion ? 'preventiva-descripcion-error' : undefined}
            {...register('descripcion')}
          />
          {errors.descripcion && (
            <span id="preventiva-descripcion-error" className="campo-error">
              {errors.descripcion.message}
            </span>
          )}
        </div>

        <div className="campo">
          <label htmlFor="preventiva-fecha-prevista">Fecha prevista</label>
          <input
            id="preventiva-fecha-prevista"
            type="date"
            min={hoyEnMontevideo()}
            aria-invalid={errors.fechaPrevista ? true : undefined}
            aria-describedby={errors.fechaPrevista ? 'preventiva-fecha-prevista-error' : undefined}
            {...register('fechaPrevista')}
          />
          {errors.fechaPrevista && (
            <span id="preventiva-fecha-prevista-error" className="campo-error">
              {errors.fechaPrevista.message}
            </span>
          )}
        </div>

        <label className="programar-preventiva-casilla">
          <input type="checkbox" {...register('asignar')} />
          Asignar ahora a una cuadrilla
        </label>

        {asignar && (
          <fieldset className="programar-preventiva-asignacion">
            <legend>Asignación</legend>

            <div className="campo">
              <label htmlFor="preventiva-fecha-ejecucion">Fecha de ejecución</label>
              <input
                id="preventiva-fecha-ejecucion"
                type="date"
                min={hoyEnMontevideo()}
                aria-invalid={errors.fechaEjecucion ? true : undefined}
                aria-describedby={
                  errors.fechaEjecucion ? 'preventiva-fecha-ejecucion-error' : undefined
                }
                {...register('fechaEjecucion')}
              />
              {errors.fechaEjecucion && (
                <span id="preventiva-fecha-ejecucion-error" className="campo-error">
                  {errors.fechaEjecucion.message}
                </span>
              )}
            </div>

            <div className="campo">
              <label htmlFor="preventiva-cuadrilla">Cuadrilla</label>
              <select
                id="preventiva-cuadrilla"
                aria-invalid={errors.idCuadrilla ? true : undefined}
                aria-describedby={
                  errors.idCuadrilla ? 'preventiva-cuadrilla-error' : 'preventiva-cuadrilla-ayuda'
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
              <span id="preventiva-cuadrilla-ayuda" className="campo-ayuda">
                Junto a cada cuadrilla, cuántas OTs ya tiene ese día.
              </span>
              {elegida?.tecnicosActivos === 0 && (
                <p className="alerta alerta-aviso" role="status">
                  {elegida.nombre} no tiene técnicos activos: nadie va a ver{' '}
                  {elegidas.length === 1 ? 'esta OT' : 'estas OTs'} en «Mis OTs» hasta que le sumes
                  uno. Podés asignar igual.
                </p>
              )}
              {cuadrillas.isError && (
                <span className="campo-error">No se pudieron cargar las cuadrillas.</span>
              )}
              {errors.idCuadrilla && (
                <span id="preventiva-cuadrilla-error" className="campo-error">
                  {errors.idCuadrilla.message}
                </span>
              )}
            </div>
          </fieldset>
        )}

        <div className="programar-preventiva-acciones">
          <button type="submit" className="boton boton-primario" disabled={isSubmitting}>
            {isSubmitting ? 'Programando...' : textoBoton(elegidas.length)}
          </button>
        </div>
      </form>
    </section>
  )
}

function errorDeLista(lista: Instalacion[]) {
  if (lista.length === 0) return 'Elegí al menos una instalación.'
  if (lista.length > MAXIMO_INSTALACIONES_PREVENTIVA) {
    return `Se pueden programar hasta ${MAXIMO_INSTALACIONES_PREVENTIVA} instalaciones por vez: quitá ${lista.length - MAXIMO_INSTALACIONES_PREVENTIVA}.`
  }
  return null
}

function textoBoton(cantidad: number) {
  if (cantidad === 0) return 'Programar'
  return cantidad === 1 ? 'Programar 1 OT' : `Programar ${cantidad} OTs`
}
