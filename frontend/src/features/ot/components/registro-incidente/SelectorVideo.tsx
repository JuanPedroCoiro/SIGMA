import { useState, type ChangeEvent } from 'react'
import {
  DURACION_MAXIMA_VIDEO,
  textoDuracion,
  textoTamanio,
  validarVideo,
  type VideoElegido,
} from '../../video'

type Props = {
  video: VideoElegido | null
  onCambio: (video: VideoElegido | null) => void
}

/**
 * Video del incidente (#119), opcional: uno solo. Se elige acá, se valida (tipo, tamaño y duración)
 * y se sube después de crear el incidente, como las fotos. Sin `capture`, como las fotos: en
 * Android impediría elegirlo de la galería; el selector igual ofrece grabarlo con la cámara.
 */
export function SelectorVideo({ video, onCambio }: Props) {
  const [error, setError] = useState<string | null>(null)
  const [revisando, setRevisando] = useState(false)

  async function elegir(evento: ChangeEvent<HTMLInputElement>) {
    const archivo = evento.target.files?.[0]
    // Así se puede volver a elegir el mismo archivo después de quitarlo.
    evento.target.value = ''
    if (!archivo) return
    setError(null)
    setRevisando(true)
    try {
      const resultado = await validarVideo(archivo)
      setError(resultado.error)
      if (resultado.video) onCambio(resultado.video)
    } finally {
      setRevisando(false)
    }
  }

  return (
    <div className="campo selector-video">
      <label htmlFor="video">
        Video <span className="campo-nota">(opcional)</span>
      </label>
      <span className="campo-ayuda" id="video-ayuda">
        Uno, MP4, MOV o WEBM de hasta {DURACION_MAXIMA_VIDEO} segundos y 50 MB. Por ejemplo, el del
        semáforo intermitente que mandó el organismo. En el celular podés grabarlo con la cámara.
      </span>
      {video ? (
        <p className="selector-video-elegido">
          <span>
            {video.archivo.name} ({textoTamanio(video.archivo.size)}
            {video.duracion !== null && `, ${textoDuracion(video.duracion)}`})
          </span>{' '}
          <button
            type="button"
            className="boton boton-secundario"
            aria-label={`Quitar ${video.archivo.name}`}
            onClick={() => {
              setError(null)
              onCambio(null)
            }}
          >
            Quitar
          </button>
        </p>
      ) : (
        <input
          id="video"
          type="file"
          accept="video/*"
          disabled={revisando}
          aria-describedby="video-ayuda"
          onChange={(evento) => void elegir(evento)}
        />
      )}
      {revisando && <span className="campo-ayuda">Revisando el video...</span>}
      {error && (
        <p className="campo-error" role="alert">
          {error}
        </p>
      )}
    </div>
  )
}
