import { z } from 'zod'
import { hoyEnMontevideo } from '../../shared/lib/fechas'
import {
  esCategoriaOtra,
  ETIQUETA_MOTIVO_ANULACION,
  LARGO_MAXIMO_DESCRIPCION_OT,
  LARGO_MAXIMO_OBSERVACION,
  MINIMO_DETALLE_OTRA,
  MOTIVOS_ANULACION,
  MOTIVOS_PAUSA,
  MOTIVOS_REPROGRAMACION,
  ORIGENES_INCIDENTE,
  type CategoriaFalla,
  type DatosIncidente,
  type MotivoPausa,
} from './types'

const MENSAJE_DETALLE: Partial<Record<MotivoPausa, string>> = {
  TERCERO: 'Indicá qué tercero causa la pausa.',
  OTRO: 'Detallá el motivo de la pausa.',
}

/** Las mismas reglas que PausarOtRequest y PausaOT: detalle obligatorio con TERCERO y OTRO. */
export const esquemaPausa = z
  .object({
    motivo: z.enum(MOTIVOS_PAUSA, { error: 'Elegí el motivo de la pausa.' }),
    detalle: z.string().trim().max(500, 'Máximo 500 caracteres.'),
  })
  .superRefine((datos, ctx) => {
    const mensaje = MENSAJE_DETALLE[datos.motivo]
    if (mensaje && !datos.detalle) {
      ctx.addIssue({ code: 'custom', path: ['detalle'], message: mensaje })
    }
  })
  .transform((datos) => ({ motivo: datos.motivo, detalle: datos.detalle || null }))

export type CamposPausa = z.input<typeof esquemaPausa>
export type ValoresPausa = z.output<typeof esquemaPausa>

/**
 * Anulación (CU-19): el backend recibe un texto. Se arma con el motivo elegido y el detalle
 * («Duplicada: misma falla que OT-0005»); con «Otro» el detalle es obligatorio.
 */
export const esquemaAnulacion = z
  .object({
    motivo: z.enum(MOTIVOS_ANULACION, { error: 'Elegí el motivo de la anulación.' }),
    detalle: z.string().trim().max(480, 'Máximo 480 caracteres.'),
  })
  .superRefine((datos, ctx) => {
    if (datos.motivo === 'OTRO' && !datos.detalle) {
      ctx.addIssue({ code: 'custom', path: ['detalle'], message: 'Detallá el motivo.' })
    }
  })
  .transform((datos) => {
    const etiqueta = ETIQUETA_MOTIVO_ANULACION[datos.motivo]
    return { motivo: datos.detalle ? `${etiqueta}: ${datos.detalle}` : etiqueta }
  })

/**
 * Asignación (HU-05): las mismas reglas que AsignarOtsRequest y AsignacionOtService. La fecha no
 * puede ser anterior a hoy en Montevideo (2a). El select entrega el id de la cuadrilla como texto.
 * {@code reprograma} dice si con esa fecha se reprograma alguna OT: solo entonces se piden y viajan
 * el motivo y el detalle (RF-10), obligatorio con «Otro».
 */
export const esquemaAsignacion = (reprograma: (fecha: string) => boolean) =>
  z
    .object({
      fechaEjecucion: z.string().min(1, 'Elegí la fecha de ejecución.'),
      idCuadrilla: z.string().min(1, 'Elegí la cuadrilla.'),
      motivo: z.enum([...MOTIVOS_REPROGRAMACION, '']),
      detalle: z.string().trim().max(500, 'Máximo 500 caracteres.'),
    })
    .superRefine((datos, ctx) => {
      if (!datos.fechaEjecucion) return
      if (datos.fechaEjecucion < hoyEnMontevideo()) {
        ctx.addIssue({
          code: 'custom',
          path: ['fechaEjecucion'],
          message: 'La fecha no puede ser anterior a hoy.',
        })
      }
      if (!reprograma(datos.fechaEjecucion)) return
      if (!datos.motivo) {
        ctx.addIssue({
          code: 'custom',
          path: ['motivo'],
          message: 'Elegí el motivo de la reprogramación.',
        })
      }
      if (datos.motivo === 'OTRO' && !datos.detalle) {
        ctx.addIssue({
          code: 'custom',
          path: ['detalle'],
          message: 'Detallá el motivo de la reprogramación.',
        })
      }
    })
    .transform(({ fechaEjecucion, idCuadrilla, motivo, detalle }) => ({
      fechaEjecucion,
      idCuadrilla: Number(idCuadrilla),
      ...(reprograma(fechaEjecucion) && motivo ? { motivo, ...(detalle ? { detalle } : {}) } : {}),
    }))

export type CamposAsignacion = z.input<ReturnType<typeof esquemaAsignacion>>
export type ValoresAsignacion = z.output<ReturnType<typeof esquemaAsignacion>>
export type CamposAnulacion = z.input<typeof esquemaAnulacion>
export type ValoresAnulacion = z.output<typeof esquemaAnulacion>

/**
 * Programar preventivas (HU-06, CU-6): las reglas de ProgramarPreventivasRequest y
 * PreventivaOtService. Las instalaciones no son un campo del formulario: las lleva la pantalla.
 * Con «Asignar ahora», la cuadrilla y la fecha de ejecución son obligatorias y la fecha no puede
 * ser anterior a hoy (CU-2 2a); sin asignar, viajan en null.
 */
export const esquemaPreventiva = z
  .object({
    descripcion: z
      .string()
      .trim()
      .min(1, 'Describí el trabajo.')
      .max(LARGO_MAXIMO_DESCRIPCION_OT, `Máximo ${LARGO_MAXIMO_DESCRIPCION_OT} caracteres.`),
    fechaPrevista: z.string().min(1, 'Elegí la fecha prevista.'),
    asignar: z.boolean(),
    idCuadrilla: z.string(),
    fechaEjecucion: z.string(),
  })
  .superRefine((datos, ctx) => {
    const hoy = hoyEnMontevideo()
    if (datos.fechaPrevista && datos.fechaPrevista < hoy) {
      ctx.addIssue({
        code: 'custom',
        path: ['fechaPrevista'],
        message: 'La fecha prevista no puede ser anterior a hoy.',
      })
    }
    if (!datos.asignar) return
    if (!datos.idCuadrilla) {
      ctx.addIssue({ code: 'custom', path: ['idCuadrilla'], message: 'Elegí la cuadrilla.' })
    }
    if (!datos.fechaEjecucion) {
      ctx.addIssue({
        code: 'custom',
        path: ['fechaEjecucion'],
        message: 'Elegí la fecha de ejecución.',
      })
    } else if (datos.fechaEjecucion < hoy) {
      ctx.addIssue({
        code: 'custom',
        path: ['fechaEjecucion'],
        message: 'La fecha no puede ser anterior a hoy.',
      })
    }
  })
  .transform((datos) => ({
    descripcion: datos.descripcion,
    fechaPrevista: datos.fechaPrevista,
    idCuadrilla: datos.asignar ? Number(datos.idCuadrilla) : null,
    fechaEjecucion: datos.asignar ? datos.fechaEjecucion : null,
  }))

export type CamposPreventiva = z.input<typeof esquemaPreventiva>
export type ValoresPreventiva = z.output<typeof esquemaPreventiva>

/** Observación de una OT cerrada (HU-09, CU-5 4a): las reglas de ObservarOtRequest. */
export const esquemaObservacion = z.object({
  motivo: z
    .string()
    .trim()
    .min(1, 'Indicá qué hay que corregir.')
    .max(LARGO_MAXIMO_OBSERVACION, `Máximo ${LARGO_MAXIMO_OBSERVACION} caracteres.`),
})

export type ValoresObservacion = z.infer<typeof esquemaObservacion>

/**
 * Por defecto zod no corre las reglas entre campos si algún campo ya falló; así, al enviar el
 * formulario vacío, también se marcan la instalación y el tercero. Las reglas toleran campos
 * inválidos.
 */
const CON_LOS_DEMAS_ERRORES = { when: () => true }

/**
 * Registro de un incidente (CU-1, HU-03): las mismas reglas que RegistrarIncidenteRequest. Con
 * «La falla es de un tercero», el tercero es obligatorio y la causa no (4b). Con la categoría
 * «Otra», la descripción tiene que detallar la falla (4a): por eso el esquema recibe el catálogo.
 */
export function crearEsquemaIncidente(categorias: readonly CategoriaFalla[]) {
  return z
    .object({
      idInstalacion: z.number({ error: 'Elegí la instalación.' }).nullable(),
      origen: z.enum(ORIGENES_INCIDENTE, { error: 'Indicá el origen.' }),
      idCategoriaFalla: z.string().min(1, 'Elegí la categoría de la falla.'),
      prioridad: z.enum(['ALTA', 'MEDIA', 'BAJA'], { error: 'Elegí la prioridad.' }),
      descripcion: z
        .string()
        .trim()
        .min(1, 'Describí la falla.')
        .max(2000, 'La descripción admite hasta 2000 caracteres.'),
      esTercero: z.boolean(),
      tercero: z.string().trim().max(150, 'El tercero admite hasta 150 caracteres.'),
      causa: z.string().trim().max(500, 'La causa admite hasta 500 caracteres.'),
    })
    .superRefine((datos, ctx) => {
      if (datos.idInstalacion === null) {
        ctx.addIssue({ code: 'custom', path: ['idInstalacion'], message: 'Elegí la instalación.' })
      }
      if (datos.esTercero && !datos.tercero) {
        ctx.addIssue({
          code: 'custom',
          path: ['tercero'],
          message: 'Indicá el tercero responsable de la falla.',
        })
      }
      const categoria = categorias.find((c) => String(c.id) === datos.idCategoriaFalla)
      if (
        esCategoriaOtra(categoria) &&
        datos.descripcion &&
        datos.descripcion.length < MINIMO_DETALLE_OTRA
      ) {
        ctx.addIssue({
          code: 'custom',
          path: ['descripcion'],
          message: `Con la categoría «Otra», detallá la falla en la descripción (al menos ${MINIMO_DETALLE_OTRA} caracteres).`,
        })
      }
    }, CON_LOS_DEMAS_ERRORES)
    .transform((datos): DatosIncidente => ({
      idInstalacion: datos.idInstalacion!,
      origen: datos.origen,
      idCategoriaFalla: Number(datos.idCategoriaFalla),
      prioridad: datos.prioridad,
      descripcion: datos.descripcion,
      tercero: datos.esTercero ? datos.tercero : null,
      causa: datos.esTercero && datos.causa ? datos.causa : null,
    }))
}

type EsquemaIncidente = ReturnType<typeof crearEsquemaIncidente>
export type CamposIncidente = z.input<EsquemaIncidente>
export type ValoresIncidente = z.output<EsquemaIncidente>

const MAXIMO_TEXTO_CIERRE = 2000

/**
 * Cierre técnico (CU-3 pasos 6 a 10): las mismas reglas y mensajes que CerrarOtRequest. Las fotos
 * las controla el formulario (al menos una), fuera de este esquema.
 */
export const esquemaCierre = z
  .object({
    diagnostico: z
      .string()
      .trim()
      .min(1, 'Indicá el diagnóstico.')
      .max(MAXIMO_TEXTO_CIERRE, 'El diagnóstico admite hasta 2000 caracteres.'),
    solucion: z
      .string()
      .trim()
      .min(1, 'Indicá la solución.')
      .max(MAXIMO_TEXTO_CIERRE, 'La solución admite hasta 2000 caracteres.'),
    observaciones: z
      .string()
      .trim()
      .max(MAXIMO_TEXTO_CIERRE, 'Las observaciones admiten hasta 2000 caracteres.'),
  })
  .transform((datos) => ({
    diagnostico: datos.diagnostico,
    solucion: datos.solucion,
    observaciones: datos.observaciones || undefined,
  }))

export type CamposCierre = z.input<typeof esquemaCierre>
export type ValoresCierre = z.output<typeof esquemaCierre>
