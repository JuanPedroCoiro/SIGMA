import { CAPAS, ETIQUETA_CAPA, type CapaBase } from '../capasBase'

type Props = {
  capa: CapaBase
  onCambiar: (capa: CapaBase) => void
}

/** Alterna la capa base del mapa: plano, satélite o satélite con calles (HU-11, #48). */
export function SelectorCapa({ capa, onCambiar }: Props) {
  return (
    <fieldset className="selector-capa">
      <legend>Capa del mapa</legend>
      {CAPAS.map((opcion) => (
        <label key={opcion}>
          <input
            type="radio"
            name="capa-mapa"
            value={opcion}
            checked={capa === opcion}
            onChange={() => onCambiar(opcion)}
          />
          {ETIQUETA_CAPA[opcion]}
        </label>
      ))}
    </fieldset>
  )
}
