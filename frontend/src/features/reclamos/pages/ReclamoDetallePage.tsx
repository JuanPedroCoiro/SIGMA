import { Link, useParams } from 'react-router-dom'
import { obtenerProblemDetail } from '../../../shared/api/problemDetail'
import { formatearFechaHoraMontevideo } from '../../../shared/lib/fechas'
import { MapaInstalaciones, type UbicacionMapa } from '../../activos/components/MapaInstalaciones'
import { etiquetaInstalacion } from '../../activos/etiquetas'
import { useReclamo } from '../hooks/useReclamos'
import { AccionDescartar } from '../components/AccionDescartar'
import { ETIQUETA_CANAL, urlFotoReclamo, type MensajeReclamo, type ReclamoDetalle } from '../types'
import './ReclamoDetallePage.css'

const SIN_DATOS = 'Sin datos'

/** El punto que mandó la persona va con id negativo: no es una instalación. */
const ID_UBICACION_PERSONA = -1

function mensajeDeError(error: unknown) {
  if (obtenerProblemDetail(error)?.status === 404) return 'No existe el reclamo.'
  return 'No se pudo cargar el reclamo. Volvé a intentar en unos minutos.'
}

/** Lo que se marca en el mapa: la ubicación que mandó la persona y las instalaciones nombradas. */
function puntosDelMapa(reclamo: ReclamoDetalle): UbicacionMapa[] {
  const puntos: UbicacionMapa[] = []
  if (reclamo.latitud !== null && reclamo.longitud !== null) {
    puntos.push({
      id: ID_UBICACION_PERSONA,
      codigo: 'Reclamo',
      nombre: 'ubicación que mandó la persona',
      latitud: reclamo.latitud,
      longitud: reclamo.longitud,
    })
  }
  for (const instalacion of [reclamo.instalacion, reclamo.propuesta.instalacion]) {
    if (instalacion && !puntos.some((p) => p.id === instalacion.id)) puntos.push(instalacion)
  }
  return puntos
}

/** La validación de la foto es un aviso (CU-23, R16): nunca frena la conversión. */
function textoFoto(reclamo: ReclamoDetalle) {
  if (reclamo.idsFotos.length === 0) return 'Sin fotos'
  if (reclamo.propuesta.fotoEsSemaforo === true) return 'La foto parece ser de un semáforo.'
  if (reclamo.propuesta.fotoEsSemaforo === false) {
    return 'La IA no reconoce un semáforo en la foto: revisala antes de decidir.'
  }
  return 'Sin validar'
}

function textoMensaje(mensaje: MensajeReclamo) {
  if (mensaje.texto) return mensaje.texto
  if (mensaje.tipo === 'FOTO') return '(mandó una foto)'
  if (mensaje.tipo === 'UBICACION') return '(mandó su ubicación)'
  return ''
}

/**
 * Detalle del reclamo (HU-23, CU-23 paso 10), Operador y Jefatura: lo que dijo la persona, dónde
 * es, las fotos y la propuesta de la IA, que es solo una sugerencia. Desde acá se convierte en
 * incidente o se descarta.
 */
export function ReclamoDetallePage() {
  const id = Number(useParams().id)
  const reclamo = useReclamo(id)

  if (reclamo.isPending) return <p>Cargando...</p>
  if (reclamo.isError) {
    return (
      <p className="alerta alerta-error" role="alert">
        {mensajeDeError(reclamo.error)} <Link to="/reclamos">Volver a los reclamos</Link>
      </p>
    )
  }

  const datos = reclamo.data
  const puntos = puntosDelMapa(datos)
  const { propuesta } = datos

  return (
    <section className="reclamo-detalle">
      <p>
        <Link to="/reclamos">← Reclamos por revisar</Link>
      </p>
      <h1>{datos.numero}</h1>

      {datos.estado === 'POR_REVISAR' && (
        <div className="reclamo-acciones">
          <Link to={`/reclamos/${datos.id}/convertir`} className="boton boton-primario">
            Convertir
          </Link>
          <AccionDescartar id={datos.id} numero={datos.numero} />
        </div>
      )}
      {datos.estado === 'CONVERTIDO' && datos.incidente && (
        <p className="alerta alerta-exito" role="status">
          Este reclamo generó el incidente {datos.incidente.numero}.
        </p>
      )}
      {datos.estado === 'DESCARTADO' && (
        <p className="alerta alerta-exito" role="status">
          Este reclamo fue descartado.
        </p>
      )}

      <dl className="reclamo-datos">
        <dt>Canal</dt>
        <dd>{ETIQUETA_CANAL[datos.canal]}</dd>
        <dt>Confirmado</dt>
        <dd>{datos.confirmadoEn ? formatearFechaHoraMontevideo(datos.confirmadoEn) : SIN_DATOS}</dd>
        <dt>Qué pasó</dt>
        <dd>{datos.descripcion ?? SIN_DATOS}</dd>
        <dt>Instalación</dt>
        <dd>
          {datos.instalacion ? (
            <Link to={`/instalaciones/${datos.instalacion.id}`}>
              {etiquetaInstalacion(datos.instalacion)}
            </Link>
          ) : (
            'No la indicó'
          )}
        </dd>
        <dt>Dirección</dt>
        <dd>{datos.direccion ?? SIN_DATOS}</dd>
      </dl>

      <section aria-labelledby="titulo-propuesta" className="reclamo-propuesta">
        <h2 id="titulo-propuesta">Propuesta de la IA</h2>
        <p className="reclamo-secundario">Es una sugerencia: la decisión es tuya.</p>
        <dl className="reclamo-datos">
          <dt>Categoría</dt>
          <dd>{propuesta.categoria?.nombre ?? 'Sin propuesta'}</dd>
          <dt>Instalación</dt>
          <dd>
            {propuesta.instalacion ? etiquetaInstalacion(propuesta.instalacion) : 'Sin propuesta'}
          </dd>
          <dt>Foto</dt>
          <dd className={propuesta.fotoEsSemaforo === false ? 'reclamo-aviso' : undefined}>
            {textoFoto(datos)}
          </dd>
        </dl>
      </section>

      <section aria-labelledby="titulo-ubicacion">
        <h2 id="titulo-ubicacion">Ubicación</h2>
        {puntos.length > 0 ? (
          <MapaInstalaciones
            instalaciones={puntos}
            elegida={puntos.length === 1 ? puntos[0] : null}
          />
        ) : (
          <p>Sin ubicación en el mapa.</p>
        )}
      </section>

      <section aria-labelledby="titulo-fotos">
        <h2 id="titulo-fotos">Fotos</h2>
        {datos.idsFotos.length === 0 ? (
          <p>La persona no mandó fotos.</p>
        ) : (
          <ul className="reclamo-fotos">
            {datos.idsFotos.map((idFoto, i) => (
              <li key={idFoto}>
                <a href={urlFotoReclamo(datos.id, idFoto)} target="_blank" rel="noreferrer">
                  <img src={urlFotoReclamo(datos.id, idFoto)} alt={`Foto ${i + 1} del reclamo`} />
                </a>
              </li>
            ))}
          </ul>
        )}
      </section>

      <section aria-labelledby="titulo-conversacion">
        <h2 id="titulo-conversacion">Conversación</h2>
        <ol className="reclamo-conversacion">
          {datos.mensajes.map((mensaje, i) => (
            <li
              key={i}
              className={`reclamo-mensaje reclamo-mensaje-${mensaje.autor.toLowerCase()}`}
            >
              <span className="reclamo-secundario">
                {mensaje.autor === 'PERSONA' ? 'Persona' : 'SIGMA'} ·{' '}
                {formatearFechaHoraMontevideo(mensaje.enviadoEn)}
              </span>
              <p>{textoMensaje(mensaje)}</p>
            </li>
          ))}
        </ol>
      </section>
    </section>
  )
}
