import type { CanalReclamo, EstadoReclamo, MensajeReclamo } from '../features/reclamos/types'
import type {
  CierreTecnico,
  EstadoIncidente,
  EstadoOT,
  MomentoFoto,
  MotivoPausa,
  Observacion,
  OrigenIncidente,
  PausaOT,
  Prioridad,
  Verificacion,
} from '../features/ot/types'
import { hoyEnMontevideo } from '../shared/lib/fechas'
import type { Rol } from '../shared/lib/roles'

// Datos FICTICIOS de la API simulada (solo `npm run dev:simulado` y los tests).
// Se guardan en sessionStorage para que una recarga del navegador no los pierda.

export const CONTRASENA_SIMULADA = 'Prueba.1234'

export type UsuarioSimulado = {
  id: number
  nombre: string
  correo: string
  rol: Rol
  idCuadrilla: number | null
  activo: boolean
  password: string
  /** Si es true, el login responde 423 (bloqueo temporal, CU-12 4c). */
  bloqueado: boolean
}

export type CuadrillaSimulada = {
  id: number
  nombre: string
  zona: string | null
  activa: boolean
}

export type InstalacionSimulada = {
  id: number
  codigo: string
  nombre: string
  rutaZona: string
  /**
   * Ficticia, para «Mis OTs» (HU-07) y la ficha (HU-10). Las importadas de una planilla no la
   * traen: sin cargar, la ficha dice «Sin datos» (2b).
   */
  direccion?: string | null
  latitud: number
  longitud: number
  /** La instalación es de un organismo sin reglas de SLA: su OT queda «SLA sin definir» (8a). */
  sinReglaSla?: boolean
  /** Se completa después de la importación (HU-10, 2b): sin cargar, la ficha dice «Sin datos». */
  tipo?: string | null
  /** Sin el campo, activa. */
  activa?: boolean
}

/** Se guardan solo los ids: los nombres se buscan al responder, como hace el backend. */
export type PausaSimulada = Omit<PausaOT, 'nombreUsuarioPausa' | 'nombreUsuarioReanudacion'>

export type OrdenSimulada = {
  id: number
  numero: string
  estado: EstadoOT
  idCuadrilla: number | null
  /** «2026-11-12»; null si no está asignada (#41). */
  fechaEjecucion: string | null
  inicioSla: string | null
  fechaLimite: string | null
  creadaEn: string
  estadoAnteriorPausa: EstadoOT | null
  pausas: PausaSimulada[]
  prioridad: Prioridad | null
  idInstalacion: number
  /** El incidente que la originó; null si es preventiva. */
  idIncidente: number | null
  /** Solo las preventivas (HU-06): el trabajo y la fecha prevista. Sin el campo, null. */
  descripcion?: string | null
  fechaPrevista?: string | null
  /** Cuándo la inició el técnico (HU-07); null si no empezó. */
  iniciadaEn: string | null
  /** El cierre técnico con su identificador de operación (R8); null si no se cerró. */
  cierre: CierreSimulado | null
  /** Qué cuadrilla la tuvo y cuándo (HU-20). Sin el campo, ninguna. */
  tramos?: TramoSimulado[]
  /** Anulación, para el historial (HU-10). En el backend la fecha es modificado_en. */
  motivoAnulacion?: string
  anuladaEn?: string
  /** La última observación de la Jefatura (HU-09); sin observar, no está o es null. */
  observacion?: Observacion | null
  /** Cuándo se validó (HU-09); sin validar, no está o es null. */
  validadaEn?: string | null
  /** La verificación remota del último cierre (CU-5 3b); sin verificar, no está o es null. */
  verificacion?: Verificacion | null
  /** Por qué se validó sin una verificación «comunica» (3b). */
  motivoSinVerificacion?: string | null
}

export type CierreSimulado = CierreTecnico & { idOperacion: string }

/** Un tramo de cuadrilla de la OT (HU-20): `hasta` es null mientras la cuadrilla la tiene. */
export type TramoSimulado = {
  idCuadrilla: number
  desde: string
  hasta: string | null
}

export type IncidenteSimulado = {
  id: number
  numero: string
  estado: EstadoIncidente
  origen: OrigenIncidente
  idCategoriaFalla: number
  prioridad: Prioridad
  idInstalacion: number
  descripcion: string
  tercero: string | null
  causa: string | null
  creadoEn: string
}

/** Los datos de una foto del incidente (#71). El contenido queda en memoria (handlers/fotos.ts). */
export type FotoSimulada = {
  id: number
  idIncidente: number
  nombreOriginal: string
  tipo: string
  tamanioBytes: number
  subidaEn: string
}

/** Los datos del video del incidente (#119). El contenido queda en memoria (handlers/video.ts). */
export type VideoSimulado = {
  id: number
  idIncidente: number
  nombreOriginal: string
  tipo: string
  tamanioBytes: number
  subidoEn: string
}

/** Una foto del cierre técnico (#90). Sin contenido: la imagen es un marcador. */
export type FotoCierreSimulada = Omit<FotoSimulada, 'idIncidente'> & {
  idOrdenTrabajo: number
  momento: MomentoFoto
}

/** Un reclamo por mensajería (HU-22/23). Las fotos son marcadores: solo se guardan sus ids. */
export type ReclamoSimulado = {
  id: number
  numero: string
  canal: CanalReclamo
  estado: EstadoReclamo
  confirmadoEn: string | null
  descripcion: string | null
  idInstalacion: number | null
  latitud: number | null
  longitud: number | null
  direccion: string | null
  idCategoriaPropuesta: number | null
  idInstalacionPropuesta: number | null
  fotoEsSemaforo: boolean | null
  mensajes: MensajeReclamo[]
  idsFotos: number[]
  idIncidente?: number
}

type Base = {
  usuarios: UsuarioSimulado[]
  cuadrillas: CuadrillaSimulada[]
  instalaciones: InstalacionSimulada[]
  ordenes: OrdenSimulada[]
  incidentes: IncidenteSimulado[]
  categorias: CategoriaSimulada[]
  fotos: FotoSimulada[]
  fotosCierre: FotoCierreSimulada[]
  /** Sin versión nueva de la clave: `cargar` completa las colecciones que falten (#119). */
  videos: VideoSimulado[]
  /** Sin versión nueva de la clave, como los videos: `cargar` completa la colección (#186). */
  reclamos: ReclamoSimulado[]
  /** Usuario con la sesión abierta, o null. */
  idSesion: number | null
}

// Con versión: cuando cambia la forma de los datos se sube, y la base vieja guardada en la
// pestaña se descarta en lugar de mezclarse con la nueva (#61). v3: fechaEjecucion (#41). v4:
// categorías de falla e instalación sin regla de SLA (#40). v5: detalle de OT con instalación,
// cuadrilla e incidente (#57). v6: fotos del incidente (#71). v7: inicio y cierre técnico, y
// dirección de la instalación (HU-07). v8: tipo y activa de la instalación (HU-10, #92). v9: OTs
// terminadas e incidente cerrado sin OT para el historial de la instalación (HU-10, #92). v10:
// observación y fecha de validación de la OT (HU-09, #91). v11: tramos de cuadrilla de la OT
// (HU-20, #93).
const CLAVE_ALMACEN = 'sigma.apiSimulada.v12'

const NOMBRES = ['Ana', 'Bruno', 'Carla', 'Diego', 'Elena', 'Fabián', 'Gabriela', 'Hernán']
const APELLIDOS = ['Acosta', 'Benítez', 'Cabrera', 'Duarte']

function usuario(
  id: number,
  nombre: string,
  correo: string,
  rol: Rol,
  idCuadrilla: number | null,
  extra: Partial<UsuarioSimulado> = {},
): UsuarioSimulado {
  return {
    id,
    nombre,
    correo,
    rol,
    idCuadrilla,
    activo: true,
    password: CONTRASENA_SIMULADA,
    bloqueado: false,
    ...extra,
  }
}

const RUTAS = ['Ruta 1', 'Ruta 5', 'Ruta 8', 'Zona Este', 'Zona Oeste']

/** Sin regla de SLA para su organismo: para probar «SLA sin definir» (CU-1 8a). */
export const ID_INSTALACION_SIN_SLA = 25

/** 25 cruces ficticios alrededor de Montevideo, para probar la paginación del listado. */
function crearInstalaciones(): InstalacionSimulada[] {
  return Array.from({ length: 25 }, (_, i) => {
    const numero = i + 1
    const sinReglaSla = numero === ID_INSTALACION_SIN_SLA
    return {
      id: numero,
      codigo: `INST-${String(numero).padStart(3, '0')}`,
      nombre: sinReglaSla ? 'Cruce Peñarol (sin regla de SLA)' : `Cruce Ficticio ${numero}`,
      rutaZona: RUTAS[i % RUTAS.length],
      // INST-002 sin dirección: la ficha muestra «Sin datos» (HU-10, 2b).
      direccion: numero === 2 ? null : `Calle Ficticia ${numero * 100} esq. Avenida de Prueba`,
      latitud: Number((-34.9 + i * 0.012345).toFixed(6)),
      longitud: Number((-56.2 + i * 0.023456).toFixed(6)),
      ...(sinReglaSla && { sinReglaSla }),
      // Solo la primera tiene tipo: las demás muestran «Sin datos» en la ficha.
      ...(numero === 1 && { tipo: 'Semáforo vehicular' }),
    }
  })
}

export type CategoriaSimulada = {
  id: number
  nombre: string
  prioridadSugerida: Prioridad
  activa: boolean
}

/** Las mismas de db/datos-prueba del backend, más una inactiva que no se ofrece. */
function crearCategorias(): CategoriaSimulada[] {
  const categoria = (id: number, nombre: string, prioridadSugerida: Prioridad, activa = true) => ({
    id,
    nombre,
    prioridadSugerida,
    activa,
  })
  return [
    categoria(1, 'Semáforo apagado', 'ALTA'),
    categoria(2, 'Lámpara quemada', 'MEDIA'),
    categoria(3, 'Falla de sincronización', 'MEDIA'),
    categoria(4, 'Pulsador peatonal roto', 'BAJA'),
    categoria(5, 'Daño en estructura', 'BAJA'),
    categoria(6, 'Otra', 'MEDIA'),
    categoria(7, 'Categoría dada de baja', 'BAJA', false),
  ]
}

const HORA = 3_600_000

function haceHoras(horas: number) {
  return new Date(Date.now() - horas * HORA).toISOString()
}

function pausaAbierta(motivo: MotivoPausa, detalle: string | null, horas: number): PausaSimulada {
  return {
    motivo,
    detalle,
    inicio: haceHoras(horas),
    fin: null,
    idUsuarioPausa: 3,
    idUsuarioReanudacion: null,
  }
}

/**
 * OTs correctivas ficticias (#39): una asignada a Norte para hoy, una en pausa por un tercero
 * (también de Norte, para hoy) y una pendiente sin SLA.
 */
function crearOrdenes(): OrdenSimulada[] {
  return [
    {
      id: 1,
      numero: 'OT-0001',
      estado: 'ASIGNADA',
      idCuadrilla: 1,
      fechaEjecucion: hoyEnMontevideo(),
      inicioSla: haceHoras(2),
      fechaLimite: new Date(Date.now() + 46 * HORA).toISOString(),
      creadaEn: haceHoras(2),
      estadoAnteriorPausa: null,
      pausas: [],
      prioridad: 'MEDIA',
      idInstalacion: 1,
      idIncidente: 1,
      iniciadaEn: null,
      cierre: null,
      tramos: [{ idCuadrilla: 1, desde: haceHoras(2), hasta: null }],
    },
    {
      id: 2,
      numero: 'OT-0002',
      estado: 'EN_PAUSA',
      idCuadrilla: 1,
      fechaEjecucion: hoyEnMontevideo(),
      inicioSla: haceHoras(30),
      fechaLimite: haceHoras(6),
      creadaEn: haceHoras(30),
      estadoAnteriorPausa: 'ASIGNADA',
      pausas: [pausaAbierta('TERCERO', 'UTE', 10)],
      prioridad: 'ALTA',
      idInstalacion: 2,
      idIncidente: 2,
      iniciadaEn: null,
      cierre: null,
      tramos: [{ idCuadrilla: 1, desde: haceHoras(30), hasta: null }],
    },
    {
      id: 3,
      numero: 'OT-0003',
      estado: 'PENDIENTE',
      idCuadrilla: null,
      fechaEjecucion: null,
      inicioSla: haceHoras(1),
      fechaLimite: null,
      creadaEn: haceHoras(1),
      estadoAnteriorPausa: null,
      pausas: [],
      prioridad: 'MEDIA',
      idInstalacion: 3,
      idIncidente: 3,
      iniciadaEn: null,
      cierre: null,
    },
    // Historial de INST-001 (HU-10): una cerrada técnicamente, una validada y una preventiva
    // anulada, de días anteriores.
    terminada(4, 'CERRADA_TECNICA', 5, 72, {
      iniciadaEn: haceHoras(71),
      cierre: {
        cerradaEn: haceHoras(70),
        diagnostico: 'Cable de alimentación cortado',
        solucion: 'Se reemplazó el tramo de cable',
        observaciones: null,
        idOperacion: 'historial-ot-4',
      },
    }),
    terminada(5, 'VALIDADA', 6, 240, {
      iniciadaEn: haceHoras(238),
      cierre: {
        cerradaEn: haceHoras(236),
        diagnostico: 'Lámpara verde quemada',
        solucion: 'Cambio de lámpara',
        observaciones: 'Quedó funcionando',
        idOperacion: 'historial-ot-5',
      },
    }),
    terminada(6, 'ANULADA', null, 120, {
      motivoAnulacion: 'Duplicada: misma falla que OT-0004',
      anuladaEn: haceHoras(119),
    }),
    // De un reclamo, cerrada técnicamente en INST-006: se valida sin la verificación remota, que
    // solo llevan las de monitoreo como OT-0004 (#167).
    terminada(7, 'CERRADA_TECNICA', 8, 30, {
      idInstalacion: 6,
      iniciadaEn: haceHoras(29),
      cierre: {
        cerradaEn: haceHoras(28),
        diagnostico: 'Pulsador peatonal trabado',
        solucion: 'Se cambió el pulsador',
        observaciones: null,
        idOperacion: 'cerrada-ot-7',
      },
    }),
  ]
}

/**
 * Una OT terminada de la cuadrilla Norte, generada hace `horas` horas; de INST-001 salvo que `datos`
 * diga otra.
 */
function terminada(
  id: number,
  estado: EstadoOT,
  idIncidente: number | null,
  horas: number,
  datos: Partial<OrdenSimulada>,
): OrdenSimulada {
  return {
    id,
    numero: `OT-${String(id).padStart(4, '0')}`,
    estado,
    idCuadrilla: 1,
    fechaEjecucion: null,
    inicioSla: idIncidente === null ? null : haceHoras(horas),
    fechaLimite: null,
    creadaEn: haceHoras(horas),
    estadoAnteriorPausa: null,
    pausas: [],
    prioridad: idIncidente === null ? null : 'MEDIA',
    idInstalacion: 1,
    idIncidente,
    iniciadaEn: null,
    cierre: null,
    ...datos,
  }
}

/** Los incidentes de OT-0001 a OT-0003 (con OT) y uno en espera de un tercero (#38). */
function crearIncidentes(): IncidenteSimulado[] {
  return [
    {
      id: 1,
      numero: 'INC-0001',
      estado: 'CON_OT',
      origen: 'RECLAMO_ORGANISMO',
      idCategoriaFalla: 2,
      prioridad: 'MEDIA',
      idInstalacion: 1,
      descripcion: 'Lámpara roja quemada en el semáforo vehicular norte',
      tercero: null,
      causa: null,
      creadoEn: haceHoras(2),
    },
    {
      id: 2,
      numero: 'INC-0002',
      estado: 'CON_OT',
      origen: 'MONITOREO',
      idCategoriaFalla: 1,
      prioridad: 'ALTA',
      idInstalacion: 2,
      descripcion: 'El cruce dejó de reportar en el monitoreo',
      tercero: null,
      causa: null,
      creadoEn: haceHoras(30),
    },
    {
      id: 3,
      numero: 'INC-0003',
      estado: 'CON_OT',
      origen: 'RECLAMO_ORGANISMO',
      idCategoriaFalla: 3,
      prioridad: 'MEDIA',
      idInstalacion: 3,
      descripcion: 'Los semáforos del cruce no están sincronizados',
      tercero: null,
      causa: null,
      creadoEn: haceHoras(1),
    },
    {
      id: 4,
      numero: 'INC-0004',
      estado: 'EN_ESPERA_TERCERO',
      origen: 'MONITOREO',
      idCategoriaFalla: 1,
      prioridad: 'MEDIA',
      idInstalacion: 4,
      descripcion: 'Semáforo apagado',
      tercero: 'UTE',
      causa: 'Corte de energía en la zona',
      creadoEn: haceHoras(3),
    },
    // Los de las OTs terminadas OT-0004 y OT-0005, y uno de INST-004 cerrado sin OT (HU-10).
    {
      id: 5,
      numero: 'INC-0005',
      estado: 'CON_OT',
      origen: 'MONITOREO',
      idCategoriaFalla: 5,
      prioridad: 'MEDIA',
      idInstalacion: 1,
      descripcion: 'El cruce quedó sin energía',
      tercero: null,
      causa: null,
      creadoEn: haceHoras(72),
    },
    {
      id: 6,
      numero: 'INC-0006',
      estado: 'CON_OT',
      origen: 'RECLAMO_ORGANISMO',
      idCategoriaFalla: 2,
      prioridad: 'MEDIA',
      idInstalacion: 1,
      descripcion: 'Lámpara verde quemada en el semáforo peatonal',
      tercero: null,
      causa: null,
      creadoEn: haceHoras(240),
    },
    {
      id: 7,
      numero: 'INC-0007',
      estado: 'CERRADO_SIN_OT',
      origen: 'MONITOREO',
      idCategoriaFalla: 1,
      prioridad: 'ALTA',
      idInstalacion: 4,
      descripcion: 'Semáforo apagado',
      tercero: 'UTE',
      causa: 'Corte programado',
      creadoEn: haceHoras(96),
    },
    // El de OT-0007, un reclamo de INST-006 (#167).
    {
      id: 8,
      numero: 'INC-0008',
      estado: 'CON_OT',
      origen: 'RECLAMO_ORGANISMO',
      idCategoriaFalla: 2,
      prioridad: 'MEDIA',
      idInstalacion: 6,
      descripcion: 'El pulsador peatonal no responde',
      tercero: null,
      causa: null,
      creadoEn: haceHoras(30),
    },
  ]
}

// Fotos solo en entradas del historial (HU-10): las del incidente y del cierre de OT-0005 validada
// y la de INC-0004 en espera de tercero. Sin contenido: la imagen es el marcador.
function crearFotos(): FotoSimulada[] {
  const foto = (id: number, idIncidente: number, nombreOriginal: string, horas: number) => ({
    id,
    idIncidente,
    nombreOriginal,
    tipo: 'image/jpeg',
    tamanioBytes: 180_000,
    subidaEn: haceHoras(horas),
  })
  return [
    foto(1, 6, 'semaforo-peatonal.jpg', 240),
    foto(2, 6, 'lampara-verde.jpg', 240),
    foto(3, 4, 'cruce-sin-energia.jpg', 3),
  ]
}

function crearFotosCierre(): FotoCierreSimulada[] {
  const foto = (id: number, momento: MomentoFoto, nombreOriginal: string) => ({
    id,
    idOrdenTrabajo: 5,
    momento,
    nombreOriginal,
    tipo: 'image/jpeg',
    tamanioBytes: 150_000,
    subidaEn: haceHoras(236),
  })
  return [
    foto(1, 'ANTES', 'antes.jpg'),
    foto(2, 'DURANTE', 'cambio-lampara.jpg'),
    foto(3, 'DESPUES', 'despues.jpg'),
  ]
}

/**
 * Tres reclamos por revisar y uno todavía en conversación (no aparece en la bandeja). Ubicaciones
 * ficticias, como las instalaciones.
 */
function crearReclamos(): ReclamoSimulado[] {
  const mensaje = (autor: MensajeReclamo['autor'], texto: string, horas: number) => ({
    autor,
    tipo: 'TEXTO' as const,
    texto,
    enviadoEn: haceHoras(horas),
  })
  return [
    {
      id: 1,
      numero: 'REC-0001',
      canal: 'TELEGRAM',
      estado: 'POR_REVISAR',
      confirmadoEn: haceHoras(5),
      descripcion: 'La luz roja no prende en ningún sentido.',
      idInstalacion: 1,
      latitud: -34.9003,
      longitud: -56.2008,
      direccion: null,
      idCategoriaPropuesta: 1,
      idInstalacionPropuesta: 1,
      fotoEsSemaforo: true,
      mensajes: [
        mensaje('PERSONA', 'Hola, el semáforo no anda', 5.2),
        mensaje('SISTEMA', '¿Qué está pasando con el semáforo?', 5.2),
        mensaje('PERSONA', 'La luz roja no prende en ningún sentido', 5.1),
        mensaje('SISTEMA', '¿Me confirmás que es en Cruce Ficticio 1?', 5.1),
        mensaje('PERSONA', 'Sí', 5),
      ],
      idsFotos: [1, 2],
    },
    {
      id: 2,
      numero: 'REC-0002',
      canal: 'TELEGRAM',
      estado: 'POR_REVISAR',
      confirmadoEn: haceHoras(2),
      descripcion: 'Quedó en amarillo intermitente.',
      idInstalacion: null,
      latitud: null,
      longitud: null,
      direccion: 'Calle Ficticia 400 y Avenida de Prueba',
      idCategoriaPropuesta: null,
      idInstalacionPropuesta: 4,
      fotoEsSemaforo: null,
      mensajes: [
        mensaje('PERSONA', 'Está en amarillo titilando', 2.1),
        mensaje('SISTEMA', '¿En qué esquina está?', 2.1),
        mensaje('PERSONA', 'Calle Ficticia 400 y Avenida de Prueba', 2),
      ],
      idsFotos: [],
    },
    {
      id: 3,
      numero: 'REC-0003',
      canal: 'SIMULADO',
      estado: 'POR_REVISAR',
      confirmadoEn: haceHoras(1),
      descripcion: 'Un poste caído sobre la vereda.',
      idInstalacion: 2,
      latitud: null,
      longitud: null,
      direccion: null,
      idCategoriaPropuesta: 2,
      idInstalacionPropuesta: 2,
      fotoEsSemaforo: false,
      mensajes: [mensaje('PERSONA', 'Hay un poste caído', 1.1)],
      idsFotos: [3],
    },
    {
      id: 4,
      numero: 'REC-0004',
      canal: 'TELEGRAM',
      estado: 'EN_CONVERSACION',
      confirmadoEn: null,
      descripcion: null,
      idInstalacion: null,
      latitud: null,
      longitud: null,
      direccion: null,
      idCategoriaPropuesta: null,
      idInstalacionPropuesta: null,
      fotoEsSemaforo: null,
      mensajes: [mensaje('PERSONA', 'Hola', 0.1)],
      idsFotos: [],
    },
  ]
}

function crearBaseInicial(): Base {
  const cuadrillas: CuadrillaSimulada[] = [
    { id: 1, nombre: 'Cuadrilla Norte', zona: 'Zona Norte', activa: true },
    { id: 2, nombre: 'Cuadrilla Sur', zona: 'Zona Sur', activa: true },
    { id: 3, nombre: 'Cuadrilla Este', zona: 'Zona Este', activa: true },
    // Sin técnicos, para poder desactivarla.
    { id: 4, nombre: 'Cuadrilla Oeste', zona: 'Zona Oeste', activa: true },
    { id: 5, nombre: 'Cuadrilla Centro', zona: 'Zona Centro', activa: false },
  ]
  const usuarios: UsuarioSimulado[] = [
    usuario(1, 'Jefa de Prueba', 'jefatura@sigma.test', 'JEFATURA', null),
    usuario(2, 'Técnico de Prueba', 'tecnico@sigma.test', 'TECNICO', 1),
    usuario(3, 'Operador de Prueba', 'operador@sigma.test', 'OPERADOR', null),
    usuario(4, 'Encargado de Prueba', 'stock@sigma.test', 'ENCARGADO_STOCK', null),
    usuario(5, 'Usuario Bloqueado', 'bloqueado@sigma.test', 'OPERADOR', null, { bloqueado: true }),
    usuario(6, 'Usuario Desactivado', 'desactivado@sigma.test', 'OPERADOR', null, {
      activo: false,
    }),
  ]
  // Relleno para probar la paginación del listado.
  for (let i = 0; i < 26; i++) {
    const id = usuarios.length + 1
    const nombre = `${NOMBRES[i % NOMBRES.length]} ${APELLIDOS[i % APELLIDOS.length]}`
    const esTecnico = i % 2 === 0
    usuarios.push(
      usuario(
        id,
        nombre,
        `usuario${id}@sigma.test`,
        esTecnico ? 'TECNICO' : 'OPERADOR',
        esTecnico ? (i % 3) + 1 : null,
        { activo: i % 7 !== 0 },
      ),
    )
  }
  return {
    usuarios,
    cuadrillas,
    instalaciones: crearInstalaciones(),
    ordenes: crearOrdenes(),
    incidentes: crearIncidentes(),
    categorias: crearCategorias(),
    fotos: crearFotos(),
    fotosCierre: crearFotosCierre(),
    videos: [],
    reclamos: crearReclamos(),
    idSesion: null,
  }
}

function cargar(): Base {
  try {
    const guardada = sessionStorage.getItem(CLAVE_ALMACEN)
    // Con los datos iniciales de base, por si lo guardado es de antes de sumar una colección.
    if (guardada) return { ...crearBaseInicial(), ...(JSON.parse(guardada) as Partial<Base>) }
  } catch {
    // Sin sessionStorage (o con datos corruptos) se arranca de cero.
  }
  return crearBaseInicial()
}

export let base: Base = cargar()

export function guardarBase() {
  try {
    sessionStorage.setItem(CLAVE_ALMACEN, JSON.stringify(base))
  } catch {
    // La simulación sigue funcionando en memoria.
  }
}

/** Vuelve a los datos iniciales (los tests lo llaman entre casos). */
export function reiniciarBaseSimulada() {
  base = crearBaseInicial()
  guardarBase()
}

/** Simula que la sesión del backend venció: el próximo pedido responde 401. */
export function expirarSesionSimulada() {
  base.idSesion = null
  guardarBase()
}
