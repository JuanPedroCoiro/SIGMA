import { useEffect, useId, useRef } from 'react'
import { Link } from 'react-router-dom'
import { formatearFechaHoraMontevideo } from '../../../shared/lib/fechas'
import { ETIQUETA_COLOR, describirVencimiento } from '../estadoMapa'
import { etiquetaInstalacion } from '../etiquetas'
import type { InstalacionEnMapa } from '../types'

type Props = {
  instalacion: InstalacionEnMapa
  onCerrar: () => void
  /** «Registrar incidente» es solo para Jefatura y Operador (CU-1). */
  puedeRegistrar: boolean
}

/**
 * Ficha flotante de la instalación tocada en el mapa (HU-11, CU-20): estado, fallas abiertas y
 * próximo vencimiento, con accesos a la ficha completa (HU-10, que incluye el historial) y al
 * registro de incidentes con la instalación ya elegida. Se cierra con la X o con Escape. En el
 * celular es una hoja inferior.
 */
export function FichaMapa({ instalacion, onCerrar, puedeRegistrar }: Props) {
  const idTitulo = useId()
  const cerrar = useRef<HTMLButtonElement>(null)

  // Al abrirla (o al tocar otra), el foco va a la ficha, para que el teclado y el lector de
  // pantalla la encuentren.
  useEffect(() => {
    cerrar.current?.focus()
  }, [instalacion.id])

  useEffect(() => {
    function alPresionar(evento: KeyboardEvent) {
      if (evento.key === 'Escape') onCerrar()
    }
    document.addEventListener('keydown', alPresionar)
    return () => document.removeEventListener('keydown', alPresionar)
  }, [onCerrar])

  const { proximoVencimiento } = instalacion

  return (
    <aside className="mapa-panel-flotante mapa-ficha" aria-labelledby={idTitulo}>
      <div className="mapa-ficha-encabezado">
        <h2 id={idTitulo}>{etiquetaInstalacion(instalacion)}</h2>
        <button
          ref={cerrar}
          type="button"
          className="mapa-ficha-cerrar"
          aria-label="Cerrar"
          onClick={onCerrar}
        >
          ×
        </button>
      </div>
      <dl className="mapa-ficha-datos">
        <div>
          <dt>Estado</dt>
          <dd>
            <span
              className={`mapa-leyenda-muestra mapa-leyenda-muestra-${instalacion.color.toLowerCase()}`}
              aria-hidden="true"
            />
            {ETIQUETA_COLOR[instalacion.color]}
          </dd>
        </div>
        <div>
          <dt>Fallas abiertas</dt>
          <dd>{instalacion.fallasAbiertas}</dd>
        </div>
        <div>
          <dt>Próximo vencimiento</dt>
          <dd>
            {proximoVencimiento
              ? `${formatearFechaHoraMontevideo(proximoVencimiento)} · ${describirVencimiento(proximoVencimiento)}`
              : 'Sin vencimiento corriendo'}
          </dd>
        </div>
      </dl>
      <div className="mapa-ficha-acciones">
        <Link to={`/instalaciones/${instalacion.id}`}>Ver ficha</Link>
        {puedeRegistrar && (
          <Link
            to="/incidentes/nuevo"
            state={{
              instalacion: {
                id: instalacion.id,
                codigo: instalacion.codigo,
                nombre: instalacion.nombre,
                rutaZona: instalacion.rutaZona,
                latitud: instalacion.latitud,
                longitud: instalacion.longitud,
              },
            }}
          >
            Registrar incidente
          </Link>
        )}
      </div>
    </aside>
  )
}
