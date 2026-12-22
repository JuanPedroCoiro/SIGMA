import { Link } from 'react-router-dom'
import { Paginacion } from '../../../shared/components/Paginacion'
import { usePaginado } from '../../../shared/hooks/usePaginado'
import { formatearFechaHoraMontevideo } from '../../../shared/lib/fechas'
import { ETIQUETA_PRIORIDAD } from '../../ot/types'
import { useOrdenesPorVerificar } from '../hooks/usePendientes'
import type { OrdenPorVerificar } from '../types'
import './PendientesPage.css'

/**
 * HU-09 (CU-5 3b, #167), Operador y Jefatura: las OTs cerradas técnicamente que esperan la
 * verificación remota, de la que espera hace más tiempo a la más nueva. Se verifican desde el
 * detalle, con «Comunica» o «No comunica».
 */
export function PorVerificarPage() {
  const { pagina, irAPagina } = usePaginado()
  const ordenes = useOrdenesPorVerificar(pagina)

  return (
    <section className="pendientes">
      <h1>Por verificar</h1>
      <p className="pendientes-secundario">
        OTs de incidentes de monitoreo cerradas por las cuadrillas. Abrí cada una y marcá si el
        cruce comunica desde el centro de monitoreo.
      </p>

      {ordenes.isPending && <p>Cargando órdenes...</p>}
      {ordenes.isError && (
        <p className="alerta alerta-error" role="alert">
          No se pudieron cargar las OTs por verificar. Volvé a intentar en unos minutos.
        </p>
      )}
      {ordenes.data?.totalElementos === 0 && <p>No hay OTs esperando verificación.</p>}
      {ordenes.data && ordenes.data.totalElementos > 0 && (
        <>
          <div className="pendientes-tabla">
            <table className="tabla-pendientes" aria-label="OTs por verificar">
              <thead>
                <tr>
                  <th scope="col">OT</th>
                  <th scope="col">Cerrada</th>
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

function Fila({ ot }: { ot: OrdenPorVerificar }) {
  return (
    <tr>
      <th scope="row">
        <Link to={`/ordenes/${ot.id}`}>{ot.numero}</Link>
        <span className="pendientes-secundario"> {ot.numeroIncidente}</span>
      </th>
      <td data-etiqueta="Cerrada">{formatearFechaHoraMontevideo(ot.cerradaEn)}</td>
      <td data-etiqueta="Prioridad">{ETIQUETA_PRIORIDAD[ot.prioridad]}</td>
      <td data-etiqueta="Instalación">
        {ot.codigoInstalacion} — {ot.nombreInstalacion}
      </td>
      <td data-etiqueta="Cuadrilla">{ot.nombreCuadrilla ?? '—'}</td>
    </tr>
  )
}
