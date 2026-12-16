import { ETIQUETA_COLOR, ORDEN_COLORES } from '../estadoMapa'
import type { ColorMapa } from '../types'

type Props = {
  /** Cuántas instalaciones hay de cada color, con el filtro de ruta o zona aplicado. */
  conteos: Record<ColorMapa, number>
  /** Los colores que se ocultaron tocando la leyenda. */
  ocultos: ReadonlySet<ColorMapa>
  onAlternar: (color: ColorMapa) => void
  /** Las rutas o zonas de las instalaciones, sin repetir y ordenadas. */
  zonas: string[]
  /** La elegida, o '' para todas. */
  zona: string
  onZona: (zona: string) => void
}

/**
 * Leyenda flotante del mapa (HU-11): los cuatro colores con cuántas instalaciones hay de cada uno.
 * Tocar un color lo muestra u oculta. Arriba, el filtro por ruta o zona.
 */
export function LeyendaMapa({ conteos, ocultos, onAlternar, zonas, zona, onZona }: Props) {
  return (
    <div className="mapa-panel-flotante mapa-leyenda" role="group" aria-label="Leyenda del mapa">
      <label className="mapa-leyenda-zona">
        <span>Ruta o zona</span>
        <select value={zona} onChange={(e) => onZona(e.target.value)}>
          <option value="">Todas</option>
          {zonas.map((z) => (
            <option key={z} value={z}>
              {z}
            </option>
          ))}
        </select>
      </label>
      <ul className="mapa-leyenda-colores">
        {ORDEN_COLORES.map((color) => {
          const visible = !ocultos.has(color)
          return (
            <li key={color}>
              <button
                type="button"
                className="mapa-leyenda-color"
                aria-pressed={visible}
                title={visible ? 'Tocá para ocultarlas' : 'Tocá para mostrarlas'}
                onClick={() => onAlternar(color)}
              >
                <span
                  className={`mapa-leyenda-muestra mapa-leyenda-muestra-${color.toLowerCase()}`}
                  aria-hidden="true"
                />
                {ETIQUETA_COLOR[color]} ({conteos[color]})
              </button>
            </li>
          )
        })}
      </ul>
    </div>
  )
}
