import { useCallback, useMemo, useState } from 'react'
import { useSesion } from '../../../app/sesion/useSesion'
import { FichaMapa } from '../components/FichaMapa'
import { LeyendaMapa } from '../components/LeyendaMapa'
import { MapaInstalaciones } from '../components/MapaInstalaciones'
import { SelectorCapa } from '../components/SelectorCapa'
import { useCapaPreferida } from '../hooks/useCapaPreferida'
import { useEstadoMapa } from '../hooks/useInstalaciones'
import type { ColorMapa, InstalacionEnMapa } from '../types'
import './MapaPage.css'

const SIN_DATOS: InstalacionEnMapa[] = []

function visible(instalacion: InstalacionEnMapa, zona: string, ocultos: ReadonlySet<ColorMapa>) {
  return (!zona || instalacion.rutaZona === zona) && !ocultos.has(instalacion.color)
}

/**
 * Mapa de instalaciones a pantalla completa (HU-11, CU-20), para Jefatura, Operador y Técnico.
 * Cada marcador tiene el color de su estado (RF-3); la leyenda cuenta y filtra por color y por
 * ruta o zona, y tocar un marcador abre su ficha flotante. Se refresca solo sin mover el mapa.
 * Paneles translúcidos de la PoC #48.
 */
export function MapaPage() {
  const sesion = useSesion()
  const usuario = sesion.estado === 'autenticado' ? sesion.usuario : null
  const [capa, setCapa] = useCapaPreferida(usuario?.id ?? 0)
  const estado = useEstadoMapa()
  const instalaciones = estado.data ?? SIN_DATOS

  const [zona, setZona] = useState('')
  const [ocultos, setOcultos] = useState<ReadonlySet<ColorMapa>>(() => new Set())
  const [idElegida, setIdElegida] = useState<number | null>(null)
  const [capasAbiertas, setCapasAbiertas] = useState(false)

  const zonas = useMemo(
    () => [...new Set(instalaciones.map((i) => i.rutaZona))].sort((a, b) => a.localeCompare(b)),
    [instalaciones],
  )
  const conteos = useMemo(() => {
    const cuenta: Record<ColorMapa, number> = { ROJO: 0, AMARILLO: 0, GRIS: 0, VERDE: 0 }
    for (const i of instalaciones) if (!zona || i.rutaZona === zona) cuenta[i.color]++
    return cuenta
  }, [instalaciones, zona])
  const visibles = useMemo(
    () => instalaciones.filter((i) => visible(i, zona, ocultos)),
    [instalaciones, zona, ocultos],
  )
  // Sale siempre de la última respuesta: el refresco actualiza la ficha abierta. Si el filtro la
  // oculta o deja de venir, se cierra.
  const elegida = visibles.find((i) => i.id === idElegida) ?? null

  /** Cierra la ficha si con los filtros nuevos la elegida deja de verse. */
  function filtrar(nuevaZona: string, nuevosOcultos: ReadonlySet<ColorMapa>) {
    setZona(nuevaZona)
    setOcultos(nuevosOcultos)
    if (elegida && !visible(elegida, nuevaZona, nuevosOcultos)) setIdElegida(null)
  }

  function alternar(color: ColorMapa) {
    const nuevos = new Set(ocultos)
    if (!nuevos.delete(color)) nuevos.add(color)
    filtrar(zona, nuevos)
  }

  const cerrarFicha = useCallback(() => setIdElegida(null), [])
  const puedeRegistrar = usuario?.rol === 'JEFATURA' || usuario?.rol === 'OPERADOR'

  return (
    <section className="mapa-pagina" aria-label="Mapa">
      <MapaInstalaciones
        instalaciones={visibles}
        elegida={elegida}
        onElegir={(instalacion) => setIdElegida(instalacion.id)}
        capa={capa}
        modo="explorar"
        className="mapa-pagina-mapa"
      />

      <div
        className={[
          'mapa-panel-flotante',
          'mapa-panel-capas',
          capasAbiertas && 'mapa-panel-capas-abierto',
        ]
          .filter(Boolean)
          .join(' ')}
      >
        {/* En el celular el selector se pliega a este botón; en la computadora se ve siempre. */}
        <button
          type="button"
          className="mapa-capas-alternar"
          aria-expanded={capasAbiertas}
          aria-controls="mapa-selector-capa"
          onClick={() => setCapasAbiertas((abiertas) => !abiertas)}
        >
          Capas
        </button>
        <div id="mapa-selector-capa" className="mapa-capas-contenido">
          <SelectorCapa capa={capa} onCambiar={setCapa} />
        </div>
      </div>

      {/* Con datos, aunque falle un refresco: el mapa sigue mostrando la última respuesta. */}
      {estado.data && (
        <LeyendaMapa
          conteos={conteos}
          ocultos={ocultos}
          onAlternar={alternar}
          zonas={zonas}
          zona={zona}
          onZona={(nueva) => filtrar(nueva, ocultos)}
        />
      )}

      {elegida && (
        <FichaMapa instalacion={elegida} onCerrar={cerrarFicha} puedeRegistrar={puedeRegistrar} />
      )}

      {(estado.isPending || estado.isError) && (
        <p
          className="mapa-panel-flotante mapa-panel-aviso"
          role={estado.isError ? 'alert' : 'status'}
        >
          {estado.isError
            ? 'No se pudieron cargar las instalaciones. Volvé a intentar en unos minutos.'
            : 'Cargando instalaciones...'}
        </p>
      )}
    </section>
  )
}
