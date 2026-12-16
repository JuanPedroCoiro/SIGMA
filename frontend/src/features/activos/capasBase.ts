/** Capa base del mapa de instalaciones (HU-11, PoC #48). */
export type CapaBase = 'plano' | 'satelite' | 'hibrido'

export type Teselas = {
  url: string
  atribucion: string
  /** Último zoom con teselas propias; por encima, Leaflet estira las de ese nivel. */
  maxNativeZoom: number
}

export const MAX_ZOOM = 19

export const CAPA_POR_DEFECTO: CapaBase = 'plano'

export const ETIQUETA_CAPA: Record<CapaBase, string> = {
  plano: 'Plano',
  satelite: 'Satélite',
  hibrido: 'Satélite con calles',
}

export const CAPAS: CapaBase[] = ['plano', 'satelite', 'hibrido']

// Teselas de OpenStreetMap sin subdominios, como recomienda OSM (política de uso de OSM).
const OSM: Teselas = {
  url: 'https://tile.openstreetmap.org/{z}/{x}/{y}.png',
  atribucion: '&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a>',
  maxNativeZoom: 19,
}

// Esri World Imagery (#48). Ojo: el orden es {z}/{y}/{x}. El endpoint server.arcgisonline.com es
// el legado, que no pide clave: alcanza para la PoC, pero Esri pide pasar a
// ibasemaps-api.arcgis.com con una clave de su cuenta de desarrollador (#139).
// En la Interbalnearia, con zoom 19 la mayoría de las teselas rurales son «Map data not yet
// available»; con 18 hay imagen en todo el corredor. Por eso se estira la de 18.
const ESRI = 'https://server.arcgisonline.com/ArcGIS/rest/services'
const ZOOM_NATIVO_ESRI = 18
const ATRIBUCION_ESRI =
  'Powered by <a href="https://www.esri.com">Esri</a> &mdash; Esri, Maxar, Earthstar ' +
  'Geographics, and the GIS User Community'

const IMAGENES: Teselas = {
  url: `${ESRI}/World_Imagery/MapServer/tile/{z}/{y}/{x}`,
  atribucion: ATRIBUCION_ESRI,
  maxNativeZoom: ZOOM_NATIVO_ESRI,
}

// Capas transparentes de referencia sobre la imagen: calles y nombres de lugares. Comparten la
// atribución de la imagen, así que no la repiten.
const CALLES: Teselas = {
  url: `${ESRI}/Reference/World_Transportation/MapServer/tile/{z}/{y}/{x}`,
  atribucion: '',
  maxNativeZoom: ZOOM_NATIVO_ESRI,
}
const LUGARES: Teselas = {
  url: `${ESRI}/Reference/World_Boundaries_and_Places/MapServer/tile/{z}/{y}/{x}`,
  atribucion: '',
  maxNativeZoom: ZOOM_NATIVO_ESRI,
}

/** Teselas de cada capa, de abajo hacia arriba. */
export const TESELAS: Record<CapaBase, Teselas[]> = {
  plano: [OSM],
  satelite: [IMAGENES],
  hibrido: [IMAGENES, CALLES, LUGARES],
}

export function esCapaBase(valor: unknown): valor is CapaBase {
  return typeof valor === 'string' && (CAPAS as string[]).includes(valor)
}
