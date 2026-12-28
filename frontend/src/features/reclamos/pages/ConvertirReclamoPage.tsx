import { useState } from 'react'
import { Link, useLocation, useParams } from 'react-router-dom'
import { etiquetaInstalacion } from '../../activos/etiquetas'
import { RegistroIncidente } from '../../ot/pages/RegistrarIncidentePage'
import '../../ot/pages/RegistrarIncidentePage.css'
import { useConvertirReclamo, useReclamo } from '../hooks/useReclamos'
import type { ReclamoDetalle } from '../types'
import { puntoDeLaPersona } from '../ubicacion'
import './ReclamoDetallePage.css'

/**
 * Convertir un reclamo en incidente (HU-23, CU-23 pasos 11 y 12): el asistente de CU-1 con lo que
 * ya dijo la persona. La propuesta de la IA se muestra, pero no se carga sola.
 */
export function ConvertirReclamoPage() {
  const id = Number(useParams().id)
  const reclamo = useReclamo(id)

  if (reclamo.isPending) return <p>Cargando...</p>
  // Si falla una recarga en segundo plano quedan los datos anteriores: no se desmonta el asistente.
  if (!reclamo.data) {
    return (
      <p className="alerta alerta-error" role="alert">
        No se pudo cargar el reclamo. <Link to="/reclamos">Volver a los reclamos</Link>
      </p>
    )
  }
  return <Contenido key={id} reclamo={reclamo.data} />
}

function Contenido({ reclamo }: { reclamo: ReclamoDetalle }) {
  const location = useLocation()
  const convertir = useConvertirReclamo(reclamo.id)
  // Se mira al entrar: al convertir, el reclamo cambia de estado y el resultado tiene que quedar.
  const [disponible] = useState(() => reclamo.estado === 'POR_REVISAR' || location.state !== null)
  const volver = <Link to={`/reclamos/${reclamo.id}`}>← {reclamo.numero}</Link>

  if (!disponible) {
    return (
      <>
        <p className="alerta alerta-error" role="alert">
          Este reclamo ya no está por revisar.
        </p>
        <p>{volver}</p>
      </>
    )
  }

  const { instalacion, direccion, propuesta } = reclamo
  const ubicacion = puntoDeLaPersona(reclamo)

  return (
    <section className="registrar-incidente">
      <p>{volver}</p>
      <h1>Convertir {reclamo.numero}</h1>
      {location.state === null && (
        <dl className="reclamo-datos reclamo-propuesta">
          <dt>Dirección</dt>
          <dd>{direccion ?? (ubicacion ? 'Mandó su ubicación: está en el mapa.' : 'Sin datos')}</dd>
          <dt>Categoría propuesta por la IA</dt>
          <dd>{propuesta.categoria?.nombre ?? 'Sin propuesta'}</dd>
          <dt>Instalación propuesta por la IA</dt>
          <dd>
            {propuesta.instalacion ? etiquetaInstalacion(propuesta.instalacion) : 'Sin propuesta'}
          </dd>
        </dl>
      )}
      <RegistroIncidente
        ruta={`/reclamos/${reclamo.id}/convertir`}
        conversion={{
          descripcion: reclamo.descripcion ?? '',
          // El asistente no usa la ruta o zona, que el reclamo no trae.
          instalacion: instalacion && { ...instalacion, rutaZona: '' },
          cantidadFotos: reclamo.idsFotos.length,
          ubicacion,
          registrar: convertir.mutateAsync,
        }}
      />
    </section>
  )
}
