import { Link } from 'react-router-dom'
import { Paginacion } from '../../../shared/components/Paginacion'
import { usePaginado } from '../../../shared/hooks/usePaginado'
import { formatearFechaHoraMontevideo } from '../../../shared/lib/fechas'
import { PlazoCierre } from '../../ot/components/PlazoCierre'
import { ETIQUETA_PRIORIDAD } from '../../ot/types'
import { EstadoVerificacion } from '../components/EstadoVerificacion'
import { useOrdenesPorValidar } from '../hooks/usePendientes'
import type { OrdenPorValidar } from '../types'
import './PendientesPage.css'

/**
 * HU-09 (CU-5 paso 1), solo la Jefatura: las OTs cerradas técnicamente que esperan su validación,
 * de la que espera hace más tiempo a la más nueva, con el estado de la verificación remota (#167).
 * Se validan u observan desde el detalle.
 */
export function PorValidarPage() {
  const { pagina, irAPagina } = usePaginado()
  const ordenes = useOrdenesPorValidar(pagina)

  return (
    <section className="pendientes">
      <h1>Por validar</h1>
      <p className="pendientes-secundario">
        OTs cerradas técnicamente por las cuadrillas. Abrí cada una para revisar el cierre y las
        fotos, y validarla u observarla.
      </p>

      {ordenes.isPending && <p>Cargando órdenes...</p>}
      {ordenes.isError && (
        <p className="alerta alerta-error" role="alert">
          No se pudieron cargar las OTs por validar. Volvé a intentar en unos minutos.
        </p>
      )}
      {ordenes.data?.totalElementos === 0 && <p>No hay OTs esperando validación.</p>}
      {ordenes.data && ordenes.data.totalElementos > 0 && (
        <>
          <div className="pendientes-tabla">
            <table className="tabla-pendientes" aria-label="OTs por validar">
              <thead>
                <tr>
                  <th scope="col">OT</th>
                  <th scope="col">Cerrada</th>
                  <th scope="col">Plazo</th>
                  <th scope="col">Verificación</th>
                  <th scope="col">Prioridad</th>
                  <th scope="col">Instalación</th>
                  <th scope="col">Cuadrilla</th>
                </tr>
              </thead>
              <tbody>
                {ordenes.data.contenido.map((ot) => (
                  <Fila key={ot.id} ot={ot} />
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
    </section>
  )
}

function Fila({ ot }: { ot: OrdenPorValidar }) {
  return (
    <tr>
      <th scope="row">
        <Link to={`/ordenes/${ot.id}`}>{ot.numero}</Link>
        {ot.yaObservada && <span className="pendientes-secundario"> Volvió tras observación</span>}
        {ot.numeroIncidente && <span className="pendientes-secundario"> {ot.numeroIncidente}</span>}
      </th>
      <td data-etiqueta="Cerrada">{formatearFechaHoraMontevideo(ot.cerradaEn)}</td>
      <td data-etiqueta="Plazo">
        <PlazoCierre cerradaEnPlazo={ot.cerradaEnPlazo} />
      </td>
      <td data-etiqueta="Verificación">
        <EstadoVerificacion
          requiereVerificacion={ot.requiereVerificacion}
          resultadoVerificacion={ot.resultadoVerificacion}
        />
      </td>
      <td data-etiqueta="Prioridad">
        {ot.prioridad ? ETIQUETA_PRIORIDAD[ot.prioridad] : 'Preventiva'}
      </td>
      <td data-etiqueta="Instalación">
        {ot.codigoInstalacion} — {ot.nombreInstalacion}
      </td>
      <td data-etiqueta="Cuadrilla">{ot.nombreCuadrilla ?? '—'}</td>
    </tr>
  )
}
