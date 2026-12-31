import { useEffect, useRef, useState } from 'react'
import { Link, useSearchParams } from 'react-router-dom'
import { hoyEnMontevideo } from '../../../shared/lib/fechas'
import { DialogoAsignacion } from '../../ot/components/DialogoAsignacion'
import { ETIQUETA_TIPO_OT, puedeAsignarse } from '../../ot/types'
import { usePlanificacion } from '../hooks/usePlanificacion'
import { esFechaValida, etiquetaDia, lunesDe, porVencer, sumarDias } from '../semana'
import type { CuadrillaSemana, OrdenPlanificada } from '../types'
import './PlanificacionPage.css'

/** Lo que necesita el diálogo de asignación (CU-2) para mover una OT. */
type OrdenAMover = Pick<OrdenPlanificada, 'id' | 'numero' | 'estado' | 'fechaEjecucion'> & {
  cuadrilla: string | null
}

/**
 * Planificación semanal (HU-06, CU-6), solo la Jefatura: cada cuadrilla activa por día, con las
 * pendientes sin asignar al costado. Mover o asignar usa el mismo diálogo que Pendientes (CU-2):
 * pide confirmar y no acepta una fecha pasada. En el celular se ve un día por vez.
 */
export function PlanificacionPage() {
  const [parametros, setParametros] = useSearchParams()
  const hoy = hoyEnMontevideo()
  const parametro = parametros.get('desde')
  const desde = lunesDe(parametro && esFechaValida(parametro) ? parametro : hoy)
  const hasta = sumarDias(desde, 6)
  const dias = Array.from({ length: 7 }, (_, i) => sumarDias(desde, i))
  const planificacion = usePlanificacion(desde)

  const [diaElegido, setDiaElegido] = useState<string | null>(null)
  const [aMover, setAMover] = useState<OrdenAMover | null>(null)
  const [aviso, setAviso] = useState<string | null>(null)

  // En el celular: el día elegido si es de esta semana; si no, hoy o el lunes.
  const diaVisible =
    diaElegido && dias.includes(diaElegido) ? diaElegido : dias.includes(hoy) ? hoy : desde

  function irASemana(lunes: string) {
    setAviso(null)
    setParametros(lunes === lunesDe(hoy) ? {} : { desde: lunes })
  }

  function mover(orden: OrdenPlanificada, cuadrilla: string | null) {
    setAviso(null)
    setAMover({ ...orden, cuadrilla })
  }

  const datos = planificacion.data
  const atrasadas = datos?.cuadrillas.filter((c) => c.atrasadas.length > 0) ?? []

  // En el celular la tira de días se desplaza: se lleva a la vista el marcado (#212).
  const botonVisible = useRef<HTMLButtonElement>(null)
  const hayDatos = datos !== undefined
  useEffect(() => {
    botonVisible.current?.scrollIntoView?.({ block: 'nearest', inline: 'center' })
  }, [diaVisible, hayDatos])

  return (
    <section className="planificacion">
      <h1>Planificación</h1>

      <nav className="planificacion-semanas" aria-label="Semanas">
        <button
          type="button"
          className="boton boton-secundario"
          onClick={() => irASemana(sumarDias(desde, -7))}
        >
          ← Semana anterior
        </button>
        <h2>
          Semana del {etiquetaDia(desde)} al {etiquetaDia(hasta)}
        </h2>
        <button
          type="button"
          className="boton boton-secundario"
          onClick={() => irASemana(sumarDias(desde, 7))}
        >
          Semana siguiente →
        </button>
        {!dias.includes(hoy) && (
          <button
            type="button"
            className="boton boton-secundario"
            onClick={() => irASemana(lunesDe(hoy))}
          >
            Esta semana
          </button>
        )}
      </nav>

      {aviso && (
        <p className="alerta alerta-exito" role="status">
          {aviso}
        </p>
      )}
      {planificacion.isPending && <p>Cargando la planificación...</p>}
      {planificacion.isPlaceholderData && <p role="status">Cargando la semana...</p>}
      {planificacion.isError && (
        <p className="alerta alerta-error" role="alert">
          No se pudo cargar la planificación. Volvé a intentar en unos minutos.
        </p>
      )}

      {datos && (
        <div className="planificacion-contenido" inert={planificacion.isPlaceholderData}>
          <div>
            <div className="planificacion-selector" role="group" aria-label="Día a mostrar">
              {dias.map((dia) => (
                <button
                  key={dia}
                  ref={dia === diaVisible ? botonVisible : undefined}
                  type="button"
                  className="boton boton-secundario"
                  aria-pressed={dia === diaVisible}
                  onClick={() => setDiaElegido(dia)}
                >
                  {etiquetaDia(dia)}
                </button>
              ))}
            </div>

            {datos.cuadrillas.length === 0 ? (
              <p>No hay cuadrillas activas.</p>
            ) : (
              <div className="planificacion-grilla">
                <table aria-label="Planificación semanal">
                  <thead>
                    <tr>
                      <th scope="col">Cuadrilla</th>
                      {dias.map((dia) => (
                        <th key={dia} scope="col" className={claseDia(dia, diaVisible, hoy)}>
                          {etiquetaDia(dia)}
                        </th>
                      ))}
                    </tr>
                  </thead>
                  <tbody>
                    {datos.cuadrillas.map((cuadrilla) => (
                      <FilaCuadrilla
                        key={cuadrilla.id}
                        cuadrilla={cuadrilla}
                        diaVisible={diaVisible}
                        hoy={hoy}
                        onMover={mover}
                      />
                    ))}
                  </tbody>
                </table>
              </div>
            )}

            {atrasadas.length > 0 && (
              <section
                aria-labelledby="titulo-atrasadas"
                className="planificacion-panel planificacion-atrasadas"
              >
                <h2 id="titulo-atrasadas">Atrasadas</h2>
                <p className="campo-ayuda">
                  Su fecha ya pasó y no se terminaron. Reprogramalas a un día de esta semana.
                </p>
                {atrasadas.map((cuadrilla) => (
                  <div key={cuadrilla.id}>
                    <h3>{cuadrilla.nombre}</h3>
                    <ListaOrdenes
                      ordenes={cuadrilla.atrasadas}
                      onMover={(orden) => mover(orden, cuadrilla.nombre)}
                    />
                  </div>
                ))}
              </section>
            )}
          </div>

          <section aria-labelledby="titulo-sin-asignar" className="planificacion-panel">
            <h2 id="titulo-sin-asignar">Pendientes sin asignar</h2>
            {datos.pendientesSinAsignar.length === 0 ? (
              <p>No hay OTs pendientes sin asignar.</p>
            ) : (
              <ListaOrdenes
                ordenes={datos.pendientesSinAsignar}
                accion="Asignar"
                onMover={(orden) => mover(orden, null)}
              />
            )}
          </section>
        </div>
      )}

      {aMover && (
        <DialogoAsignacion
          ordenes={[aMover]}
          onCerrar={() => setAMover(null)}
          onAsignadas={() => {
            setAviso(`Se asignó ${aMover.numero}.`)
            setAMover(null)
          }}
        />
      )}
    </section>
  )
}

function claseDia(dia: string, diaVisible: string, hoy: string) {
  return [
    'planificacion-dia',
    dia === diaVisible ? 'planificacion-dia-visible' : '',
    dia === hoy ? 'planificacion-hoy' : '',
  ]
    .filter(Boolean)
    .join(' ')
}

function FilaCuadrilla({
  cuadrilla,
  diaVisible,
  hoy,
  onMover,
}: {
  cuadrilla: CuadrillaSemana
  diaVisible: string
  hoy: string
  onMover: (orden: OrdenPlanificada, cuadrilla: string) => void
}) {
  return (
    <tr>
      <th scope="row">
        {cuadrilla.nombre}
        {cuadrilla.tecnicosActivos === 0 && (
          <span className="planificacion-marca planificacion-marca-aviso">Sin técnicos</span>
        )}
      </th>
      {cuadrilla.dias.map((dia) => (
        <td key={dia.fecha} className={claseDia(dia.fecha, diaVisible, hoy)}>
          <span className="planificacion-cantidad">
            {dia.ordenes.length === 1 ? '1 OT' : `${dia.ordenes.length} OTs`}
          </span>
          <ListaOrdenes
            ordenes={dia.ordenes}
            onMover={(orden) => onMover(orden, cuadrilla.nombre)}
          />
        </td>
      ))}
    </tr>
  )
}

/** La lista resumida: número, instalación y marcas; «Mover a…» si se puede asignar (CU-2). */
function ListaOrdenes({
  ordenes,
  accion = 'Mover a…',
  onMover,
}: {
  ordenes: OrdenPlanificada[]
  accion?: string
  onMover: (orden: OrdenPlanificada) => void
}) {
  if (ordenes.length === 0) return null
  return (
    <ul className="planificacion-ordenes">
      {ordenes.map((orden) => (
        <li key={orden.id} className={claseOrden(orden)}>
          <Link to={`/ordenes/${orden.id}`}>{orden.numero}</Link>{' '}
          <span className="campo-ayuda">{orden.instalacion.codigo}</span>
          <Marcas orden={orden} />
          {puedeAsignarse(orden.estado) && (
            <button
              type="button"
              className="planificacion-mover"
              aria-label={`${accion} ${orden.numero}`}
              onClick={() => onMover(orden)}
            >
              {accion}
            </button>
          )}
        </li>
      ))}
    </ul>
  )
}

function claseOrden(orden: OrdenPlanificada) {
  if (orden.vencida) return 'planificacion-orden planificacion-vencida'
  if (porVencer(orden)) return 'planificacion-orden planificacion-por-vencer'
  return 'planificacion-orden'
}

function Marcas({ orden }: { orden: OrdenPlanificada }) {
  return (
    <>
      {orden.tipo === 'PREVENTIVA' && (
        <span className="planificacion-marca">{ETIQUETA_TIPO_OT.PREVENTIVA}</span>
      )}
      {orden.vencida && (
        <span className="planificacion-marca planificacion-marca-error">Vencida</span>
      )}
      {!orden.vencida && porVencer(orden) && (
        <span className="planificacion-marca planificacion-marca-aviso">Por vencer</span>
      )}
      {orden.estado === 'EN_PROCESO' && <span className="planificacion-marca">En proceso</span>}
      {orden.estado === 'EN_PAUSA' && <span className="planificacion-marca">En pausa</span>}
    </>
  )
}
