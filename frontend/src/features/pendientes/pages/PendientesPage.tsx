import { useState } from 'react'
import { Link, useSearchParams } from 'react-router-dom'
import { Paginacion } from '../../../shared/components/Paginacion'
import { usePaginado } from '../../../shared/hooks/usePaginado'
import { formatearFechaMontevideo, formatearHoraMontevideo } from '../../../shared/lib/fechas'
import {
  ETIQUETA_ESTADO_OT,
  ETIQUETA_MOTIVO,
  ETIQUETA_PRIORIDAD,
  ETIQUETA_TIPO_OT,
  MOTIVO_QUE_REINICIA_SLA,
  puedeAsignarse,
  TIPOS_OT,
  type TipoOT,
} from '../../ot/types'
import { SeccionIncidentesEnEspera } from '../components/SeccionIncidentesEnEspera'
import { useOrdenesPendientes } from '../hooks/usePendientes'
import {
  CRITERIOS_ORDEN,
  ESTADOS_TABLERO,
  ETIQUETA_CRITERIO,
  type CriterioOrden,
  type EstadoTablero,
  type OrdenPendiente,
} from '../types'
import './PendientesPage.css'
import { useSesion } from '../../../app/sesion/useSesion'
import { AccionAnular } from '../../ot/components/AccionAnular'
import { DialogoAsignacion } from '../../ot/components/DialogoAsignacion'

/** HU-04 (CU-9): OTs abiertas por vencimiento y, aparte, los incidentes en espera de tercero. */
export function PendientesPage() {
  const { pagina, irAPagina } = usePaginado()

  // El criterio va en la URL (?orden=PRIORIDAD), como la página, para que se conserve al volver
  // de una OT (#61).
  const [parametros, setParametros] = useSearchParams()
  const orden = criterioDeUrl(parametros.get('orden'))
  // Los filtros por estado y por tipo también van en la URL: el inicio enlaza a ?estado=PENDIENTE
  // (#72).
  const estado = estadoDeUrl(parametros.get('estado'))
  const tipo = tipoDeUrl(parametros.get('tipo'))
  const ordenes = useOrdenesPendientes(orden, estado, tipo, pagina)
  const sesion = useSesion()
  // Anular y asignar son solo de la Jefatura (CU-19, HU-05): el Operador no ve esas columnas.
  const esJefatura = sesion.estado === 'autenticado' && sesion.usuario.rol === 'JEFATURA'

  // OTs marcadas para asignar, por id. Se conservan al cambiar de página, para poder juntar OTs de
  // varias; se limpian al asignar. Guardan la asignación actual para el diálogo (#87).
  const [seleccion, setSeleccion] = useState<Map<number, OrdenMarcada>>(new Map())
  const [asignando, setAsignando] = useState(false)

  /** Al cambiar el orden o el filtro se vuelve a la primera página. */
  function cambiarParametro(nombre: 'orden' | 'estado' | 'tipo', valor: string | null) {
    setParametros((actuales) => {
      const siguientes = new URLSearchParams(actuales)
      if (valor === null) siguientes.delete(nombre)
      else siguientes.set(nombre, valor)
      siguientes.delete('pagina')
      return siguientes
    })
  }

  function cambiarOrden(nuevo: CriterioOrden) {
    cambiarParametro('orden', nuevo === 'VENCIMIENTO' ? null : nuevo)
  }

  function alternarSeleccion(ot: OrdenPendiente) {
    setSeleccion((actual) => {
      const nueva = new Map(actual)
      if (nueva.has(ot.id)) nueva.delete(ot.id)
      else
        nueva.set(ot.id, {
          numero: ot.numero,
          estado: ot.estado,
          cuadrilla: ot.cuadrilla,
          fechaEjecucion: ot.fechaEjecucion,
        })
      return nueva
    })
  }

  return (
    <section className="pendientes">
      <div className="encabezado-pagina">
        <h1>Pendientes</h1>
        <div className="pendientes-filtros">
          <label className="pendientes-orden">
            Tipo{' '}
            <select
              value={tipo ?? ''}
              onChange={(e) => cambiarParametro('tipo', e.target.value || null)}
            >
              <option value="">Todos</option>
              {TIPOS_OT.map((opcion) => (
                <option key={opcion} value={opcion}>
                  {ETIQUETA_TIPO_OT[opcion]}
                </option>
              ))}
            </select>
          </label>
          <label className="pendientes-orden">
            Estado{' '}
            <select
              value={estado ?? ''}
              onChange={(e) => cambiarParametro('estado', e.target.value || null)}
            >
              <option value="">Todos</option>
              {ESTADOS_TABLERO.map((opcion) => (
                <option key={opcion} value={opcion}>
                  {ETIQUETA_ESTADO_OT[opcion]}
                </option>
              ))}
            </select>
          </label>
          <label className="pendientes-orden">
            Ordenar por{' '}
            <select value={orden} onChange={(e) => cambiarOrden(e.target.value as CriterioOrden)}>
              {CRITERIOS_ORDEN.map((criterio) => (
                <option key={criterio} value={criterio}>
                  {ETIQUETA_CRITERIO[criterio]}
                </option>
              ))}
            </select>
          </label>
        </div>
      </div>

      <h2>Órdenes de trabajo</h2>
      {ordenes.isPending && <p>Cargando órdenes...</p>}
      {ordenes.isError && (
        <p className="alerta alerta-error" role="alert">
          No se pudo cargar el tablero. Volvé a intentar en unos minutos.
        </p>
      )}
      {ordenes.data?.totalElementos === 0 && <p>{textoSinOrdenes(estado, tipo)}</p>}
      {ordenes.data && ordenes.data.totalElementos > 0 && (
        <>
          {esJefatura && (
            <div className="pendientes-seleccion">
              <button
                type="button"
                className="boton"
                disabled={seleccion.size === 0}
                onClick={() => setAsignando(true)}
              >
                {seleccion.size === 0 ? 'Asignar' : `Asignar (${seleccion.size})`}
              </button>
              {seleccion.size > 0 && (
                <button
                  type="button"
                  className="boton boton-secundario"
                  onClick={() => setSeleccion(new Map())}
                >
                  Quitar selección
                </button>
              )}
              <span className="pendientes-secundario">
                Marcá las OTs que querés asignar o reasignar a una cuadrilla.
              </span>
            </div>
          )}
          <div className="pendientes-tabla">
            <table className="tabla-pendientes">
              <thead>
                <tr>
                  {esJefatura && <th scope="col" aria-label="Seleccionar" />}
                  <th scope="col">OT</th>
                  <th scope="col">Tipo</th>
                  <th scope="col">Vencimiento</th>
                  <th scope="col">Estado</th>
                  <th scope="col">Prioridad</th>
                  <th scope="col">Instalación</th>
                  <th scope="col">Cuadrilla</th>
                  {esJefatura && <th scope="col">Acciones</th>}
                </tr>
              </thead>
              <tbody>
                {ordenes.data.contenido.map((ot) => (
                  <tr key={ot.id} className={ot.vencida ? 'fila-vencida' : undefined}>
                    {esJefatura && (
                      <td data-etiqueta="Seleccionar">
                        {puedeAsignarse(ot.estado) && (
                          <input
                            type="checkbox"
                            aria-label={`Seleccionar ${ot.numero}`}
                            checked={seleccion.has(ot.id)}
                            onChange={() => alternarSeleccion(ot)}
                          />
                        )}
                      </td>
                    )}
                    <td data-etiqueta="OT">
                      <Link to={`/ordenes/${ot.id}`} className="pendientes-numero">
                        {ot.numero}
                      </Link>
                      {ot.numeroIncidente && (
                        <span className="pendientes-secundario pendientes-numero">
                          {ot.numeroIncidente}
                        </span>
                      )}
                    </td>
                    <td data-etiqueta="Tipo">{ETIQUETA_TIPO_OT[ot.tipo]}</td>
                    <td data-etiqueta="Vencimiento">
                      <Vencimiento orden={ot} />
                    </td>
                    <td data-etiqueta="Estado">
                      {ETIQUETA_ESTADO_OT[ot.estado]}
                      {ot.pausa && (
                        <span className="pendientes-secundario">
                          {ETIQUETA_MOTIVO[ot.pausa.motivo]}
                          {ot.pausa.detalle ? `: ${ot.pausa.detalle}` : ''}
                        </span>
                      )}
                    </td>
                    <td data-etiqueta="Prioridad">
                      {ot.prioridad ? ETIQUETA_PRIORIDAD[ot.prioridad] : '—'}
                    </td>
                    <td data-etiqueta="Instalación">
                      {ot.codigoInstalacion} · {ot.nombreInstalacion}
                    </td>
                    <td data-etiqueta="Cuadrilla">{ot.cuadrilla ?? 'Sin asignar'}</td>
                    {esJefatura && (
                      <td data-etiqueta="Acciones">
                        <AccionAnular orden={ot} />
                      </td>
                    )}
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
          <Paginacion
            pagina={ordenes.data.pagina}
            totalPaginas={ordenes.data.totalPaginas}
            totalElementos={ordenes.data.totalElementos}
            onCambiar={irAPagina}
          />
        </>
      )}

      {asignando && (
        <DialogoAsignacion
          ordenes={[...seleccion].map(([id, marcada]) => ({ id, ...marcada }))}
          onCerrar={() => setAsignando(false)}
          onAsignadas={() => {
            setAsignando(false)
            setSeleccion(new Map())
          }}
        />
      )}

      <SeccionIncidentesEnEspera />
    </section>
  )
}

type OrdenMarcada = Pick<OrdenPendiente, 'numero' | 'estado' | 'cuadrilla' | 'fechaEjecucion'>

/** Fecha límite con sus marcas: vencida, detenida por un tercero o sin SLA. */
function Vencimiento({ orden }: { orden: OrdenPendiente }) {
  // Las preventivas no tienen SLA: se muestra para cuándo se programaron (#176).
  if (orden.tipo === 'PREVENTIVA') {
    return (
      <span className="pendientes-secundario">
        {orden.fechaPrevista
          ? `Prevista para el ${formatearFechaMontevideo(orden.fechaPrevista)}`
          : 'Sin SLA'}
      </span>
    )
  }
  if (!orden.fechaLimite) {
    return <span className="marca marca-aviso">SLA sin definir</span>
  }
  if (orden.pausa?.motivo === MOTIVO_QUE_REINICIA_SLA) {
    return <span className="marca marca-neutra">Detenido por un tercero</span>
  }
  return (
    <>
      {formatearHoraMontevideo(orden.fechaLimite)}
      {orden.vencida && <span className="marca marca-peligro">Vencida</span>}
    </>
  )
}

/** El criterio de la URL; si falta o no es válido, por vencimiento. */
function criterioDeUrl(valor: string | null): CriterioOrden {
  return CRITERIOS_ORDEN.find((criterio) => criterio === valor) ?? 'VENCIMIENTO'
}

/** El estado de la URL; si falta o no es uno del tablero, todos. */
function estadoDeUrl(valor: string | null): EstadoTablero | null {
  return ESTADOS_TABLERO.find((opcion) => opcion === valor) ?? null
}

/** El tipo de la URL; si falta o no es válido, todos. */
function tipoDeUrl(valor: string | null): TipoOT | null {
  return TIPOS_OT.find((opcion) => opcion === valor) ?? null
}

/** Qué decir cuando el tablero está vacío, según los filtros. */
function textoSinOrdenes(estado: EstadoTablero | null, tipo: TipoOT | null) {
  const deTipo = tipo === null ? '' : ` ${ETIQUETA_TIPO_OT[tipo].toLowerCase()}s`
  if (estado) {
    return `No hay órdenes de trabajo${deTipo} en estado «${ETIQUETA_ESTADO_OT[estado]}».`
  }
  return `No hay órdenes de trabajo${deTipo} pendientes.`
}
