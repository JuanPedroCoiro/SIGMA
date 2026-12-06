import { useEffect, useRef } from 'react'
import type { LatLngBoundsExpression, LatLngTuple } from 'leaflet'
import { CircleMarker, MapContainer, TileLayer, Tooltip, useMap } from 'react-leaflet'
import 'leaflet/dist/leaflet.css'
import { CAPA_POR_DEFECTO, MAX_ZOOM, TESELAS, type CapaBase } from '../capasBase'
import { ETIQUETA_COLOR, gravedad } from '../estadoMapa'
import { etiquetaInstalacion } from '../etiquetas'
import type { ColorMapa, Instalacion } from '../types'
import './MapaInstalaciones.css'

/** Montevideo, mientras no llegan las instalaciones. */
const CENTRO_INICIAL: LatLngTuple = [-34.88, -56.17]
const ZOOM_INICIAL = 11
/** Al elegir una instalación se acerca hasta ver el cruce y sus calles. */
const ZOOM_ELEGIDA = 16

/** Lo que el mapa necesita de cada instalación. Con `color`, el marcador muestra su estado. */
export type UbicacionMapa = Pick<
  Instalacion,
  'id' | 'codigo' | 'nombre' | 'latitud' | 'longitud'
> & {
  color?: ColorMapa
}

/**
 * - `elegir` (registro de incidentes y ficha): centra en la elegida o encuadra todas cada vez que
 *   cambia la cantidad.
 * - `explorar` (pantalla del mapa, HU-11): encuadra solo cuando llegan las primeras, y no se
 *   mueve al refrescar, al filtrar ni al tocar un marcador.
 */
export type ModoMapa = 'elegir' | 'explorar'

type Props<T extends UbicacionMapa> = {
  /** Las que tienen coordenadas: las demás no se pueden ubicar, pero sí buscar. */
  instalaciones: T[]
  elegida: T | null
  /** Sin él, el mapa solo muestra (ficha de la instalación, HU-10). */
  onElegir?: (instalacion: T) => void
  /** Plano (OSM), satélite o híbrido (#48). Por defecto, plano. */
  capa?: CapaBase
  /** Por defecto, `elegir`. */
  modo?: ModoMapa
  /** Reemplaza el tamaño y el borde del recuadro (pantalla del mapa, HU-11). */
  className?: string
}

function coordenadas(instalacion: UbicacionMapa): LatLngTuple {
  return [instalacion.latitud, instalacion.longitud]
}

/** El rectángulo que contiene a todas, sin depender de L.latLngBounds. */
function limites(instalaciones: UbicacionMapa[]): LatLngBoundsExpression {
  const latitudes = instalaciones.map((i) => i.latitud)
  const longitudes = instalaciones.map((i) => i.longitud)
  return [
    [Math.min(...latitudes), Math.min(...longitudes)],
    [Math.max(...latitudes), Math.max(...longitudes)],
  ]
}

/** Centra en la elegida o, si no hay, encuadra todas las instalaciones (según el modo). */
function Encuadre({
  instalaciones,
  elegida,
  modo,
}: {
  instalaciones: UbicacionMapa[]
  elegida: UbicacionMapa | null
  modo: ModoMapa
}) {
  const map = useMap()
  const encuadrado = useRef(false)

  // La grilla del paso cambia el tamaño del contenedor después de que Leaflet lo midió: sin
  // esto quedan zonas grises sin teselas.
  useEffect(() => {
    map.invalidateSize()
  }, [map])

  const idElegida = modo === 'elegir' ? elegida?.id : undefined
  const cantidad = instalaciones.length
  useEffect(() => {
    if (modo === 'explorar') {
      if (!encuadrado.current && cantidad > 0) {
        encuadrado.current = true
        map.fitBounds(limites(instalaciones), { padding: [24, 24], maxZoom: ZOOM_ELEGIDA })
      }
    } else if (elegida) {
      map.setView(coordenadas(elegida), ZOOM_ELEGIDA)
    } else if (cantidad > 0) {
      map.fitBounds(limites(instalaciones), { padding: [24, 24], maxZoom: ZOOM_ELEGIDA })
    }
    // Solo al cambiar la elegida o al llegar la lista, no en cada render.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [map, idElegida, cantidad, modo])

  return null
}

/** Lo que dice el tooltip: el estado en palabras, si lo hay. */
function textoMarcador(instalacion: UbicacionMapa) {
  const etiqueta = etiquetaInstalacion(instalacion)
  return instalacion.color ? `${etiqueta}: ${ETIQUETA_COLOR[instalacion.color]}` : etiqueta
}

function claseMarcador(instalacion: UbicacionMapa, esElegida: boolean) {
  return [
    'mapa-marcador',
    instalacion.color && `mapa-marcador-${instalacion.color.toLowerCase()}`,
    esElegida && 'mapa-marcador-elegido',
  ]
    .filter(Boolean)
    .join(' ')
}

/**
 * Las más graves al final, para que queden encima de las vecinas (un rojo nunca queda tapado por
 * un verde), y la elegida encima de todas. Sin colores, el orden de la lista.
 */
function ordenDeDibujo<T extends UbicacionMapa>(instalaciones: T[], elegida: T | null) {
  const peso = (i: T) => (i.id === elegida?.id ? -1 : i.color ? gravedad(i.color) : 0)
  return [...instalaciones].sort((a, b) => peso(b) - peso(a))
}

/**
 * Mapa con las instalaciones como marcadores (HU-11, #70). Clic en un marcador la elige; la elegida
 * se resalta. Con color, cada marcador muestra el estado de la instalación (RF-3).
 */
export function MapaInstalaciones<T extends UbicacionMapa>({
  instalaciones,
  elegida,
  onElegir,
  capa = CAPA_POR_DEFECTO,
  modo = 'elegir',
  className,
}: Props<T>) {
  const ordenadas = ordenDeDibujo(instalaciones, elegida)

  return (
    <div
      className={['mapa-instalaciones', `mapa-capa-${capa}`, className].filter(Boolean).join(' ')}
      role="region"
      aria-label="Mapa de instalaciones"
    >
      <MapContainer
        center={CENTRO_INICIAL}
        zoom={ZOOM_INICIAL}
        maxZoom={MAX_ZOOM}
        className="mapa-instalaciones-mapa"
      >
        {TESELAS[capa].map((teselas) => (
          // Con la capa en la clave se recrean al cambiarla: react-leaflet no actualiza la
          // atribución de una capa ya creada.
          <TileLayer
            key={`${capa}-${teselas.url}`}
            url={teselas.url}
            attribution={teselas.atribucion}
            maxNativeZoom={teselas.maxNativeZoom}
            maxZoom={MAX_ZOOM}
          />
        ))}
        {ordenadas.map((instalacion) => {
          const esElegida = instalacion.id === elegida?.id
          return (
            // Leaflet no actualiza la clase de un marcador ya creado: al cambiar de elegida o de
            // color se vuelve a crear.
            <CircleMarker
              key={`${instalacion.id}-${esElegida}-${instalacion.color ?? ''}`}
              center={coordenadas(instalacion)}
              radius={esElegida ? 10 : instalacion.color ? 8 : 6}
              pathOptions={{ className: claseMarcador(instalacion, esElegida) }}
              eventHandlers={{ click: () => onElegir?.(instalacion) }}
            >
              <Tooltip>{textoMarcador(instalacion)}</Tooltip>
            </CircleMarker>
          )
        })}
        <Encuadre instalaciones={instalaciones} elegida={elegida} modo={modo} />
      </MapContainer>
    </div>
  )
}
