import { useState, type ChangeEvent } from 'react'
import { useSesion } from '../../../app/sesion/useSesion'
import { useSubirVideoIncidente, useVideoIncidente } from '../hooks/useIncidentes'
import { DURACION_MAXIMA_VIDEO, mensajeErrorVideo, validarVideo } from '../video'
import '../pages/OrdenDetallePage.css'

type Props = {
  idIncidente: number
  /** Por defecto, «Video» (en el detalle de la OT, dentro de la sección del incidente). */
  titulo?: string
  /** Si Operador y Jefatura pueden agregar el video acá. En el historial (HU-10), no. */
  permitirAgregar?: boolean
}

/**
 * El video del incidente (#119), junto a sus fotos: en el detalle de la OT y en el historial de la
 * instalación (HU-10). Lo ven los mismos que ven las fotos (el backend lo controla). Se reproduce
 * con los controles del navegador; `preload="metadata"` baja solo el comienzo, y al adelantarlo el
 * navegador pide la parte que falta (Range, 206). Operador y Jefatura pueden agregarlo después del
 * registro si el incidente no tiene uno, como las fotos (#85). Quien no puede agregar, sin video,
 * no ve nada.
 */
export function VideoDelIncidente({
  idIncidente,
  titulo = 'Video',
  permitirAgregar = true,
}: Props) {
  const sesion = useSesion()
  const autenticado = sesion.estado === 'autenticado'
  const puedeSubir =
    permitirAgregar &&
    sesion.estado === 'autenticado' &&
    (sesion.usuario.rol === 'OPERADOR' || sesion.usuario.rol === 'JEFATURA')
  const video = useVideoIncidente(idIncidente, autenticado)
  const [aviso, setAviso] = useState<string | null>(null)

  if (!autenticado || video.isPending) return null
  if (video.isError) {
    return <p className="campo-ayuda">No se pudo cargar el video del incidente.</p>
  }
  if (!video.data && !puedeSubir) return null
  return (
    <>
      <h3 className="orden-fotos-titulo">{titulo}</h3>
      {video.data ? (
        <video
          className="orden-video"
          src={video.data.url}
          controls
          preload="metadata"
          aria-label={`Video del incidente: ${video.data.nombreOriginal}`}
        >
          <a href={video.data.url}>Bajar el video ({video.data.nombreOriginal})</a>
        </video>
      ) : (
        <AgregarVideo idIncidente={idIncidente} onSubido={() => setAviso('Se adjuntó el video.')} />
      )}
      {aviso && <p role="status">{aviso}</p>}
    </>
  )
}

/**
 * Agrega el video a un incidente ya registrado: se sube apenas se elige y pasa las mismas
 * validaciones que en el registro. El backend vuelve a validar y controla que sea uno solo.
 */
function AgregarVideo({ idIncidente, onSubido }: { idIncidente: number; onSubido: () => void }) {
  const subir = useSubirVideoIncidente()
  const [error, setError] = useState<string | null>(null)
  const [revisando, setRevisando] = useState(false)

  async function elegir(evento: ChangeEvent<HTMLInputElement>) {
    const archivo = evento.target.files?.[0]
    // Así se puede volver a elegir el mismo archivo si la subida falló.
    evento.target.value = ''
    if (!archivo) return
    setError(null)
    setRevisando(true)
    let resultado
    try {
      resultado = await validarVideo(archivo)
    } finally {
      setRevisando(false)
    }
    if (!resultado.video) {
      setError(resultado.error)
      return
    }
    subir.mutate(
      { idIncidente, archivo: resultado.video.archivo },
      {
        onSuccess: onSubido,
        onError: (e) => setError(`No se pudo subir el video: ${mensajeErrorVideo(e)}`),
      },
    )
  }

  return (
    <div className="campo orden-fotos-agregar">
      <label htmlFor="video-nuevo">Agregar video</label>
      <span className="campo-ayuda" id="video-nuevo-ayuda">
        Uno, MP4, MOV o WEBM de hasta {DURACION_MAXIMA_VIDEO} segundos y 50 MB.
      </span>
      <input
        id="video-nuevo"
        type="file"
        accept="video/*"
        disabled={revisando || subir.isPending}
        aria-describedby="video-nuevo-ayuda"
        onChange={(evento) => void elegir(evento)}
      />
      {revisando && <span className="campo-ayuda">Revisando el video...</span>}
      {subir.isPending && <span className="campo-ayuda">Subiendo...</span>}
      {error && (
        <p className="campo-error" role="alert">
          {error}
        </p>
      )}
    </div>
  )
}
