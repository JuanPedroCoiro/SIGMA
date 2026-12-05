import { useSesion } from '../../../app/sesion/useSesion'
import { MapaInstalaciones } from '../components/MapaInstalaciones'
import { SelectorCapa } from '../components/SelectorCapa'
import { useCapaPreferida } from '../hooks/useCapaPreferida'
import { useInstalacionesMapa } from '../hooks/useInstalaciones'
import './MapaPage.css'

/**
 * Mapa de instalaciones a pantalla completa (HU-11). Base de la PoC #48: capa base elegible y
 * paneles flotantes translúcidos. Los colores por estado, la agrupación y la ficha llegan con #139.
 */
export function MapaPage() {
  const sesion = useSesion()
  const idUsuario = sesion.estado === 'autenticado' ? sesion.usuario.id : 0
  const [capa, setCapa] = useCapaPreferida(idUsuario)
  const instalaciones = useInstalacionesMapa()

  return (
    <section className="mapa-pagina" aria-label="Mapa">
      <MapaInstalaciones
        instalaciones={instalaciones.data ?? []}
        elegida={null}
        capa={capa}
        className="mapa-pagina-mapa"
      />

      <div className="mapa-panel-flotante mapa-panel-capas">
        <SelectorCapa capa={capa} onCambiar={setCapa} />
      </div>

      {(instalaciones.isPending || instalaciones.isError) && (
        <p
          className="mapa-panel-flotante mapa-panel-aviso"
          role={instalaciones.isError ? 'alert' : 'status'}
        >
          {instalaciones.isError
            ? 'No se pudieron cargar las instalaciones. Volvé a intentar en unos minutos.'
            : 'Cargando instalaciones...'}
        </p>
      )}
    </section>
  )
}
