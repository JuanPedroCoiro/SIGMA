import './PlazoCierre.css'

/**
 * Si el cierre técnico fue dentro de la fecha límite (HU-09, CU-5). Se mide con la fecha del cierre,
 * no con la de validación. Sin SLA (o preventiva) no hay plazo.
 */
export function PlazoCierre({ cerradaEnPlazo }: { cerradaEnPlazo: boolean | null }) {
  if (cerradaEnPlazo === null) return <>Sin SLA</>
  return cerradaEnPlazo ? (
    <span className="plazo-cumplido">Dentro del plazo</span>
  ) : (
    <strong className="plazo-vencido">Fuera del plazo</strong>
  )
}
