import { z } from 'zod'
import { MOTIVOS_DESCARTE } from './types'

/** Descarte (CU-23 11a): las mismas reglas que DescartarReclamoRequest y Reclamo. */
export const esquemaDescarte = z
  .object({
    motivo: z.enum(MOTIVOS_DESCARTE, { error: 'Elegí el motivo del descarte.' }),
    detalle: z.string().trim().max(500, 'Máximo 500 caracteres.'),
  })
  .superRefine((datos, ctx) => {
    if (datos.motivo === 'OTRO' && !datos.detalle) {
      ctx.addIssue({ code: 'custom', path: ['detalle'], message: 'Detallá el motivo.' })
    }
  })
  .transform(({ motivo, detalle }) => ({ motivo, ...(detalle ? { detalle } : {}) }))

export type CamposDescarte = z.input<typeof esquemaDescarte>
export type ValoresDescarte = z.output<typeof esquemaDescarte>
