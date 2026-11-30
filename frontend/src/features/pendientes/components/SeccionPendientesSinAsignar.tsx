import { useState } from 'react'
import { Paginacion } from '../../../shared/components/Paginacion'
import { usePendientesSinAsignar } from '../hooks/useMisOts'
import { TarjetaSinAsignar } from './TarjetaSinAsignar'

type Props = {
  /** El técnico no integra ninguna cuadrilla: no puede tomar. */
  sinCuadrilla: boolean
}

type Aviso = { tipo: 'exito' | 'error'; texto: string }

/**
 * «Pendientes sin asignar» de la bandeja (HU-20, CU-2 1a): las OTs que ninguna cuadrilla tiene,
 * de la más urgente a la menos. Al tomar una, pasa a «Mis OTs»; si otra cuadrilla se adelantó, se
 * avisa y la lista se recarga.
 */
export function SeccionPendientesSinAsignar({ sinCuadrilla }: Props) {
  const [pagina, setPagina] = useState(0)
  const pendientes = usePendientesSinAsignar(pagina)
  const [aviso, setAviso] = useState<Aviso | null>(null)

  return (
    <section className="mis-ots-sin-asignar" aria-labelledby="titulo-sin-asignar">
      <h2 id="titulo-sin-asignar">Pendientes sin asignar</h2>
      {aviso && (
        <p
          className={aviso.tipo === 'exito' ? 'alerta alerta-exito' : 'alerta alerta-error'}
          role={aviso.tipo === 'exito' ? 'status' : 'alert'}
        >
          {aviso.texto}
        </p>
      )}
      {sinCuadrilla ? (
        <p>
          Para tomar una OT tenés que integrar una cuadrilla: elegila con «Cambiar de cuadrilla».
        </p>
      ) : pendientes.isPending ? (
        <p>Cargando pendientes...</p>
      ) : pendientes.isError ? (
        <p className="alerta alerta-error" role="alert">
          No se pudieron cargar las pendientes sin asignar. Volvé a intentar en unos minutos.
        </p>
      ) : pendientes.data.contenido.length === 0 ? (
        <p>No hay OTs pendientes sin asignar.</p>
      ) : (
        <>
          <p className="mis-ots-ayuda">
            Ninguna cuadrilla las tiene. Si podés hacer una, tomala: queda asignada a tu cuadrilla
            para hoy.
          </p>
          <ul className="mis-ots-lista" aria-label="Pendientes sin asignar">
            {pendientes.data.contenido.map((orden) => (
              <TarjetaSinAsignar
                key={orden.id}
                orden={orden}
                onTomada={(texto) => setAviso({ tipo: 'exito', texto })}
                onError={(texto) => setAviso({ tipo: 'error', texto })}
              />
            ))}
          </ul>
          {pendientes.data.totalPaginas > 1 && (
            <Paginacion
              pagina={pendientes.data.pagina}
              totalPaginas={pendientes.data.totalPaginas}
              totalElementos={pendientes.data.totalElementos}
              onCambiar={setPagina}
            />
          )}
        </>
      )}
    </section>
  )
}
