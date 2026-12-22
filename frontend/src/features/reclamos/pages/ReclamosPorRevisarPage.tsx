import { Link } from 'react-router-dom'
import { Paginacion } from '../../../shared/components/Paginacion'
import { usePaginado } from '../../../shared/hooks/usePaginado'
import { formatearFechaHoraMontevideo } from '../../../shared/lib/fechas'
import '../../pendientes/pages/PendientesPage.css'
import { useReclamosPorRevisar } from '../hooks/useReclamos'
import { ETIQUETA_CANAL, type ReclamoPorRevisar } from '../types'

/**
 * HU-23 (CU-23 paso 10), Operador y Jefatura: los reclamos que la persona confirmó y esperan una
 * decisión, del que espera hace más tiempo al más nuevo. Se revisan desde el detalle.
 */
export function ReclamosPorRevisarPage() {
  const { pagina, irAPagina } = usePaginado()
  const reclamos = useReclamosPorRevisar(pagina)

  return (
    <section className="pendientes">
      <h1>Reclamos por revisar</h1>
      <p className="pendientes-secundario">
        Reclamos que llegaron por mensajería. Abrí cada uno para ver la conversación, las fotos y la
        propuesta de la IA, y decidir si se convierte en incidente.
      </p>

      {reclamos.isPending && <p>Cargando reclamos...</p>}
      {reclamos.isError && (
        <p className="alerta alerta-error" role="alert">
          No se pudieron cargar los reclamos. Volvé a intentar en unos minutos.
        </p>
      )}
      {reclamos.data?.totalElementos === 0 && <p>No hay reclamos esperando revisión.</p>}
      {reclamos.data && reclamos.data.totalElementos > 0 && (
        <>
          <div className="pendientes-tabla">
            <table className="tabla-pendientes" aria-label="Reclamos por revisar">
              <thead>
                <tr>
                  <th scope="col">Reclamo</th>
                  <th scope="col">Confirmado</th>
                  <th scope="col">Qué pasó</th>
                  <th scope="col">Dónde</th>
                  <th scope="col">Categoría propuesta</th>
                  <th scope="col">Fotos</th>
                </tr>
              </thead>
              <tbody>
                {reclamos.data.contenido.map((reclamo) => (
                  <Fila key={reclamo.id} reclamo={reclamo} />
                ))}
              </tbody>
            </table>
          </div>
          <Paginacion
            pagina={reclamos.data.pagina}
            totalPaginas={reclamos.data.totalPaginas}
            totalElementos={reclamos.data.totalElementos}
            onCambiar={irAPagina}
          />
        </>
      )}
    </section>
  )
}

/** La instalación que indicó la persona; si no, la dirección; si no, solo la ubicación. */
function donde(reclamo: ReclamoPorRevisar) {
  if (reclamo.codigoInstalacion)
    return `${reclamo.codigoInstalacion} — ${reclamo.nombreInstalacion}`
  return reclamo.direccion ?? 'Ubicación en el mapa'
}

function Fila({ reclamo }: { reclamo: ReclamoPorRevisar }) {
  return (
    <tr>
      <th scope="row">
        <Link to={`/reclamos/${reclamo.id}`}>{reclamo.numero}</Link>
        <span className="pendientes-secundario"> {ETIQUETA_CANAL[reclamo.canal]}</span>
      </th>
      <td>{formatearFechaHoraMontevideo(reclamo.confirmadoEn)}</td>
      <td>{reclamo.descripcion ?? '—'}</td>
      <td>{donde(reclamo)}</td>
      <td>{reclamo.categoriaPropuesta ?? 'Sin propuesta'}</td>
      <td>{reclamo.cantidadFotos}</td>
    </tr>
  )
}
