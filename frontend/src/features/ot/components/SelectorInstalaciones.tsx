import { useState } from 'react'
import { BuscadorInstalacion } from '../../activos/components/BuscadorInstalacion'
import { etiquetaInstalacion } from '../../activos/etiquetas'
import { useInstalacionesMapa } from '../../activos/hooks/useInstalaciones'
import type { Instalacion } from '../../activos/types'
import './SelectorInstalaciones.css'

type Props = {
  elegidas: Instalacion[]
  onCambio: (elegidas: Instalacion[]) => void
  /** El error de la lista (ninguna elegida, demasiadas o inactivas), o null. */
  error: string | null
}

/**
 * Elegir varias instalaciones activas para programar preventivas (HU-06, CU-6): de a una con el
 * buscador por código o nombre (HU-03), o todas las de una ruta o zona. Las rutas salen de las
 * instalaciones activas que ya usa el mapa, así que no hace falta otra consulta al backend.
 */
export function SelectorInstalaciones({ elegidas, onCambio, error }: Props) {
  const activas = useInstalacionesMapa()
  const [ruta, setRuta] = useState('')
  const idsElegidas = new Set(elegidas.map((i) => i.id))
  const todas = activas.data ?? []
  const rutas = [...new Set(todas.map((i) => i.rutaZona).filter(Boolean))].sort((a, b) =>
    a.localeCompare(b, 'es'),
  )
  const deLaRuta = todas.filter((i) => i.rutaZona === ruta && !idsElegidas.has(i.id))

  function agregar(nuevas: Instalacion[]) {
    const sinRepetir = nuevas.filter((i) => !idsElegidas.has(i.id))
    if (sinRepetir.length > 0) onCambio([...elegidas, ...sinRepetir])
  }

  function agregarRuta() {
    agregar(deLaRuta)
    setRuta('')
  }

  return (
    <fieldset className="selector-instalaciones">
      <legend>Instalaciones</legend>

      <div className="campo">
        <label htmlFor="preventiva-buscar">Buscar por código o nombre</label>
        <BuscadorInstalacion
          id="preventiva-buscar"
          value={null}
          onChange={(instalacion) => instalacion && agregar([instalacion])}
          invalido={error !== null}
          idError={error ? 'instalaciones-error' : undefined}
        />
      </div>

      <div className="campo">
        <label htmlFor="preventiva-ruta">O todas las de una ruta o zona</label>
        <div className="selector-instalaciones-ruta">
          <select id="preventiva-ruta" value={ruta} onChange={(e) => setRuta(e.target.value)}>
            <option value="">Elegí una ruta o zona</option>
            {rutas.map((r) => (
              <option key={r} value={r}>
                {r}
              </option>
            ))}
          </select>
          <button
            type="button"
            className="boton boton-secundario"
            disabled={deLaRuta.length === 0}
            onClick={agregarRuta}
          >
            {deLaRuta.length > 0 ? `Agregar ${textoCantidad(deLaRuta.length)}` : 'Agregar'}
          </button>
        </div>
        {ruta && deLaRuta.length === 0 && (
          <span className="campo-ayuda">Ya elegiste todas las de {ruta}.</span>
        )}
        {activas.isError && (
          <span className="campo-error">No se pudieron cargar las rutas y zonas.</span>
        )}
      </div>

      <section aria-labelledby="instalaciones-elegidas">
        <div className="selector-instalaciones-encabezado">
          <h2 id="instalaciones-elegidas">Elegidas ({elegidas.length})</h2>
          {elegidas.length > 0 && (
            <button type="button" className="boton boton-secundario" onClick={() => onCambio([])}>
              Quitar todas
            </button>
          )}
        </div>
        {elegidas.length === 0 ? (
          <p className="campo-ayuda">Todavía no elegiste ninguna.</p>
        ) : (
          <ul className="selector-instalaciones-lista">
            {elegidas.map((instalacion) => (
              <li key={instalacion.id}>
                <span>{etiquetaInstalacion(instalacion)}</span>
                <button
                  type="button"
                  className="boton boton-secundario"
                  aria-label={`Quitar ${instalacion.codigo}`}
                  onClick={() => onCambio(elegidas.filter((i) => i.id !== instalacion.id))}
                >
                  Quitar
                </button>
              </li>
            ))}
          </ul>
        )}
        {error && (
          <span id="instalaciones-error" className="campo-error">
            {error}
          </span>
        )}
      </section>
    </fieldset>
  )
}

function textoCantidad(cantidad: number) {
  return cantidad === 1 ? '1 instalación' : `${cantidad} instalaciones`
}
