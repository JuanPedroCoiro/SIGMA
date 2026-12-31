import '../../ot/components/PlazoCierre.css'
import type { ResultadoVerificacion } from '../../ot/types'

type Props = {
  requiereVerificacion: boolean
  /** La del último cierre; null si no se verificó. */
  resultadoVerificacion: ResultadoVerificacion | null
}

/**
 * La verificación remota de una OT por validar (HU-09, CU-5 3b, #167). Una «no comunica» no llega
 * acá: esa OT volvió a la cuadrilla. Cada estado se distingue por el texto, no solo por el color.
 */
export function EstadoVerificacion({ requiereVerificacion, resultadoVerificacion }: Props) {
  if (!requiereVerificacion) {
    return <span className="pendientes-secundario">No lleva verificación</span>
  }
  if (resultadoVerificacion === 'COMUNICA') {
    return (
      <span className="plazo-cumplido">
        <span aria-hidden="true">✓ </span>Comunica
      </span>
    )
  }
  return <strong className="marca marca-aviso marca-verificacion">Sin verificar</strong>
}
