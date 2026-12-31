import { zodResolver } from '@hookform/resolvers/zod'
import { useEffect, useMemo, useRef, useState, type FormEvent } from 'react'
import { FormProvider, useForm, type FieldErrors } from 'react-hook-form'
import { Link, useLocation, useNavigate, useSearchParams } from 'react-router-dom'
import { formatearFechaHoraMontevideo } from '../../../shared/lib/fechas'
import { aplicarErroresDelServidor } from '../../../shared/lib/erroresFormulario'
import type { Instalacion } from '../../activos/types'
import { IndicadorPasos } from '../../../shared/components/IndicadorPasos'
import { PasoDonde } from '../components/registro-incidente/PasoDonde'
import { PasoQuePaso } from '../components/registro-incidente/PasoQuePaso'
import {
  CAMPOS,
  CAMPOS_POR_PASO,
  leerPaso,
  pasoDeCampo,
  TITULO_PASO,
  TITULOS_PASOS,
  type Campo,
  type NumeroPaso,
  type PasoConCampos,
} from '../components/registro-incidente/pasos'
import { ResumenIncidente } from '../components/registro-incidente/ResumenIncidente'
import { crearEsquemaIncidente, type CamposIncidente, type ValoresIncidente } from '../esquemas'
import { mensajeErrorFotos, textoFotosAdjuntas, type FotoElegida } from '../fotos'
import {
  useCategoriasFalla,
  useRegistrarIncidente,
  useSubirFotosIncidente,
  useSubirVideoIncidente,
} from '../hooks/useIncidentes'
import type { IncidenteResponse } from '../types'
import { mensajeErrorVideo, type VideoElegido } from '../video'
import type { UbicacionMapa } from '../../activos/components/MapaInstalaciones'
import './RegistrarIncidentePage.css'

const RUTA = '/incidentes/nuevo'

const VALORES_INICIALES: CamposIncidente = {
  idInstalacion: null,
  // Sin elegir: el esquema pide elegirlos y muestra el mensaje.
  origen: undefined as unknown as CamposIncidente['origen'],
  idCategoriaFalla: '',
  prioridad: '' as CamposIncidente['prioridad'],
  descripcion: '',
  esTercero: false,
  tercero: '',
  causa: '',
}

const MENSAJE_CAMPOS_RECHAZADOS = 'Revisá los datos marcados.'

/** El resultado viaja en el estado del historial: Atrás vuelve a un registro nuevo, no a este. */
type EstadoRegistro = {
  resultado: IncidenteResponse
  fotosSubidas: number
  /** Por qué no se subieron las fotos (#71); el incidente igual quedó registrado. */
  errorFotos: string | null
  videoSubido: boolean
  /** Por qué no se subió el video (#119); el incidente igual quedó registrado. */
  errorVideo: string | null
}

/**
 * Desde el mapa (HU-11) se llega con la instalación ya elegida. Viaja en el estado del historial,
 * como el resultado: al recargar la página se pierde y hay que elegirla de nuevo.
 */
type EstadoDesdeMapa = { instalacion: Instalacion }

function esObjeto(valor: unknown): valor is Record<string, unknown> {
  return typeof valor === 'object' && valor !== null
}

function esEstadoRegistro(estado: unknown): estado is EstadoRegistro {
  return esObjeto(estado) && esObjeto(estado.resultado)
}

function esEstadoDesdeMapa(estado: unknown): estado is EstadoDesdeMapa {
  return (
    esObjeto(estado) && esObjeto(estado.instalacion) && typeof estado.instalacion.id === 'number'
  )
}

/** Lo que cambia cuando el incidente sale de un reclamo por mensajería (HU-23, CU-23 paso 11). */
export type Conversion = {
  descripcion: string
  instalacion: Instalacion | null
  /** Las del reclamo: el backend las pasa al incidente. */
  cantidadFotos: number
  /** El punto que mandó la persona, para verlo en el mapa. */
  ubicacion: UbicacionMapa | null
  registrar: (datos: ValoresIncidente) => Promise<IncidenteResponse>
}

/** Lo que no se pudo subir al registrar, para reintentarlo. */
type SinSubir = { fotos: File[]; video: File | null }

/**
 * Registrar un incidente (CU-1, HU-03): Operador y Jefatura. Genera la OT correctiva con su
 * vencimiento, o deja el incidente en espera si la falla es de un tercero (4b). Se carga en pasos
 * (#69): Dónde, Qué pasó y un resumen, donde se confirma. Las fotos (#71) y el video (#119) se
 * suben después de crear el incidente, cada uno en su pedido.
 */
export function RegistrarIncidentePage() {
  return (
    <section className="registrar-incidente">
      <h1>Registrar incidente</h1>
      <RegistroIncidente ruta={RUTA} />
    </section>
  )
}

/** El asistente y su resultado. Lo usan el registro y la conversión de un reclamo (HU-23). */
export function RegistroIncidente({ ruta, conversion }: { ruta: string; conversion?: Conversion }) {
  const navigate = useNavigate()
  const location = useLocation()
  const estado = esEstadoRegistro(location.state) ? location.state : null
  // Los archivos no viajan en el historial: si falló la subida, quedan acá para reintentarla.
  const [fotosSinSubir, setFotosSinSubir] = useState<File[]>([])
  const [videoSinSubir, setVideoSinSubir] = useState<File | null>(null)

  function mostrar(nuevo: EstadoRegistro) {
    navigate(ruta, { replace: true, state: nuevo })
  }

  return (
    <>
      {estado ? (
        <ResultadoRegistro
          estado={estado}
          conversion={conversion}
          fotosSinSubir={fotosSinSubir}
          videoSinSubir={videoSinSubir}
          onFotosSubidas={(cantidad) => {
            setFotosSinSubir([])
            mostrar({ ...estado, fotosSubidas: cantidad, errorFotos: null })
          }}
          onErrorFotos={(mensaje) => mostrar({ ...estado, errorFotos: mensaje })}
          onVideoSubido={() => {
            setVideoSinSubir(null)
            mostrar({ ...estado, videoSubido: true, errorVideo: null })
          }}
          onErrorVideo={(mensaje) => mostrar({ ...estado, errorVideo: mensaje })}
          onOtro={() => {
            setFotosSinSubir([])
            setVideoSinSubir(null)
            navigate(ruta)
          }}
        />
      ) : (
        <AsistenteIncidente
          conversion={conversion}
          onRegistrado={(registrado, sinSubir) => {
            setFotosSinSubir(sinSubir.fotos)
            setVideoSinSubir(sinSubir.video)
            mostrar(registrado)
          }}
        />
      )}
    </>
  )
}

function ResultadoRegistro({
  conversion,
  estado: { resultado, fotosSubidas, errorFotos, videoSubido, errorVideo },
  fotosSinSubir,
  videoSinSubir,
  onFotosSubidas,
  onErrorFotos,
  onVideoSubido,
  onErrorVideo,
  onOtro,
}: {
  conversion?: Conversion
  estado: EstadoRegistro
  fotosSinSubir: readonly File[]
  videoSinSubir: File | null
  onFotosSubidas: (cantidad: number) => void
  onErrorFotos: (mensaje: string) => void
  onVideoSubido: () => void
  onErrorVideo: (mensaje: string) => void
  onOtro: () => void
}) {
  const subirFotos = useSubirFotosIncidente()
  const subirVideo = useSubirVideoIncidente()
  const ot = resultado.ordenTrabajo

  async function reintentar() {
    try {
      const subidas = await subirFotos.mutateAsync({
        idIncidente: resultado.id,
        archivos: fotosSinSubir,
      })
      onFotosSubidas(subidas.length)
    } catch (error) {
      onErrorFotos(mensajeErrorFotos(error))
    }
  }

  async function reintentarVideo() {
    if (!videoSinSubir) return
    try {
      await subirVideo.mutateAsync({ idIncidente: resultado.id, archivo: videoSinSubir })
      onVideoSubido()
    } catch (error) {
      onErrorVideo(mensajeErrorVideo(error))
    }
  }

  return (
    <div className="registrar-incidente-resultado">
      <p className="alerta alerta-exito" role="status">
        {ot ? (
          <>
            Se generó la {ot.numero} (incidente {resultado.numero}),{' '}
            {ot.slaDefinido && ot.fechaLimite
              ? `vence a las ${formatearFechaHoraMontevideo(ot.fechaLimite)}.`
              : 'SLA sin definir.'}
          </>
        ) : (
          <>
            El incidente {resultado.numero} quedó en espera de tercero; aparece en{' '}
            <Link to="/pendientes">Pendientes</Link>.
          </>
        )}
        {fotosSubidas > 0 && ` ${textoFotosAdjuntas(fotosSubidas)}`}
        {videoSubido && ' Se adjuntó el video.'}
        {conversion && conversion.cantidadFotos > 0 && ' Pasaron las fotos del reclamo.'}
      </p>
      {errorFotos && (
        <div className="alerta alerta-error registrar-incidente-error-fotos" role="alert">
          <p>El incidente quedó registrado, pero no se pudieron subir las fotos. {errorFotos}</p>
          {fotosSinSubir.length > 0 && (
            <button
              type="button"
              className="boton boton-secundario"
              disabled={subirFotos.isPending}
              onClick={() => void reintentar()}
            >
              {subirFotos.isPending ? 'Subiendo...' : 'Reintentar subir las fotos'}
            </button>
          )}
        </div>
      )}
      {errorVideo && (
        <div className="alerta alerta-error registrar-incidente-error-fotos" role="alert">
          <p>El incidente quedó registrado, pero no se pudo subir el video. {errorVideo}</p>
          {videoSinSubir && (
            <button
              type="button"
              className="boton boton-secundario"
              disabled={subirVideo.isPending}
              onClick={() => void reintentarVideo()}
            >
              {subirVideo.isPending ? 'Subiendo...' : 'Reintentar subir el video'}
            </button>
          )}
        </div>
      )}
      <div className="registrar-incidente-acciones">
        {ot && (
          <Link to={`/ordenes/${ot.id}`} className="boton boton-secundario">
            Ver {ot.numero}
          </Link>
        )}
        {conversion ? (
          <Link to="/reclamos" className="boton boton-primario">
            Volver a los reclamos
          </Link>
        ) : (
          <button type="button" className="boton boton-primario" onClick={onOtro}>
            Registrar otro incidente
          </button>
        )}
      </div>
    </div>
  )
}

/**
 * Un solo formulario para los tres pasos: cada paso valida sus campos antes de avanzar y los
 * valores quedan aunque el paso se desmonte. El paso va en la URL (`?paso=2`), así Atrás en el
 * navegador vuelve al paso anterior; no se puede saltar a un paso sin completar los anteriores.
 */
function AsistenteIncidente({
  conversion,
  onRegistrado,
}: {
  conversion?: Conversion
  /** `sinSubir`: las fotos y el video que no se pudieron subir, para reintentar. */
  onRegistrado: (estado: EstadoRegistro, sinSubir: SinSubir) => void
}) {
  const [parametros, setParametros] = useSearchParams()
  const location = useLocation()
  // Se lee una sola vez: al pasar de paso cambia la URL y el estado del historial se pierde, pero
  // la elegida ya quedó en el formulario.
  const [desdeMapa] = useState(() =>
    esEstadoDesdeMapa(location.state) ? location.state.instalacion : null,
  )
  const instalacionInicial = conversion ? conversion.instalacion : desdeMapa
  const fotosDelReclamo = conversion?.cantidadFotos ?? 0
  const registrar = useRegistrarIncidente()
  const subirFotos = useSubirFotosIncidente()
  const subirVideo = useSubirVideoIncidente()
  const [fotos, setFotos] = useState<FotoElegida[]>([])
  const [video, setVideo] = useState<VideoElegido | null>(null)

  // Al salir del registro se liberan las vistas previas. Se lee la lista en una ref para no
  // liberarlas cada vez que cambia: las que se quitan se liberan al quitarlas.
  const fotosActuales = useRef<FotoElegida[]>([])
  useEffect(() => {
    fotosActuales.current = fotos
  }, [fotos])
  useEffect(() => {
    const actuales = fotosActuales
    return () => actuales.current.forEach((foto) => URL.revokeObjectURL(foto.vistaPrevia))
  }, [])
  const categorias = useCategoriasFalla()
  const catalogo = useMemo(() => categorias.data ?? [], [categorias.data])
  const esquema = useMemo(() => crearEsquemaIncidente(catalogo), [catalogo])
  const formulario = useForm<CamposIncidente, unknown, ValoresIncidente>({
    resolver: zodResolver(esquema),
    defaultValues: {
      ...VALORES_INICIALES,
      idInstalacion: instalacionInicial?.id ?? null,
      ...(conversion && { origen: 'MENSAJERIA', descripcion: conversion.descripcion }),
    },
  })
  const {
    handleSubmit,
    trigger,
    setError,
    getFieldState,
    setFocus,
    subscribe,
    formState: { isSubmitting },
  } = formulario

  const [instalacion, setInstalacion] = useState<Instalacion | null>(instalacionInicial)
  /** El paso más avanzado al que se llegó con los anteriores válidos. */
  const [pasoMaximo, setPasoMaximo] = useState<NumeroPaso>(1)
  /** Si se vino desde el resumen con «Editar»: el botón principal vuelve al resumen. */
  const [editando, setEditando] = useState(false)
  /** Pasos en los que ya se intentó avanzar: desde ahí, los errores se corrigen al escribir. */
  const [intentados, setIntentados] = useState<ReadonlySet<PasoConCampos>>(() => new Set())
  const [alerta, setAlerta] = useState<{ paso: NumeroPaso; mensaje: string } | null>(null)

  const pedido = leerPaso(parametros.get('paso'))
  const paso: NumeroPaso = pedido > pasoMaximo ? pasoMaximo : pedido

  // Con una recarga o un link a un paso sin completar los anteriores, se vuelve al que falta.
  useEffect(() => {
    if (pedido > pasoMaximo) setParametros(parametrosDe(pasoMaximo), { replace: true })
  }, [pedido, pasoMaximo, setParametros])

  // Después de un intento fallido, cada cambio vuelve a validar el paso.
  useEffect(() => {
    if (paso === 3 || !intentados.has(paso)) return
    const campos: readonly string[] = CAMPOS_POR_PASO[paso]
    return subscribe({
      formState: { values: true },
      callback: ({ name }) => {
        if (name && campos.includes(name)) void trigger(CAMPOS_POR_PASO[paso])
      },
    })
  }, [paso, intentados, subscribe, trigger])

  // Al cambiar de paso, el foco va al título del paso o al campo que rechazó el backend.
  const titulo = useRef<HTMLHeadingElement>(null)
  const campoConFoco = useRef<Campo | null>(null)
  const pasoMostrado = useRef(paso)
  useEffect(() => {
    if (pasoMostrado.current === paso) return
    pasoMostrado.current = paso
    if (campoConFoco.current) {
      setFocus(campoConFoco.current)
      campoConFoco.current = null
    } else {
      titulo.current?.focus()
    }
  }, [paso, setFocus])

  function irA(destino: NumeroPaso) {
    setParametros(parametrosDe(destino))
  }

  function marcarIntentado(numero: PasoConCampos) {
    setIntentados((anteriores) => new Set(anteriores).add(numero))
  }

  async function avanzar(desde: PasoConCampos) {
    const valido = await trigger(CAMPOS_POR_PASO[desde], { shouldFocus: true })
    if (!valido) {
      marcarIntentado(desde)
      return
    }
    setAlerta(null)
    const destino: NumeroPaso = editando || desde === 2 ? 3 : 2
    if (destino === 3) setEditando(false)
    setPasoMaximo((maximo) => (destino > maximo ? destino : maximo))
    irA(destino)
  }

  function editar(numero: PasoConCampos) {
    setAlerta(null)
    setEditando(true)
    irA(numero)
  }

  /** Lleva al paso del primer campo con error (de la validación o del backend). */
  function volverAlCampo(campo: Campo, mensaje: string) {
    const destino = pasoDeCampo(campo)
    marcarIntentado(destino)
    setEditando(true)
    setAlerta({ paso: destino, mensaje })
    campoConFoco.current = campo
    irA(destino)
  }

  async function enviar(valores: ValoresIncidente) {
    setAlerta(null)
    let resultado: IncidenteResponse
    try {
      resultado = await (conversion?.registrar ?? registrar.mutateAsync)(valores)
    } catch (error) {
      const general = aplicarErroresDelServidor(error, setError, CAMPOS)
      const conError = CAMPOS.find((campo) => getFieldState(campo).error)
      if (conError) {
        volverAlCampo(conError, general ?? MENSAJE_CAMPOS_RECHAZADOS)
      } else {
        setAlerta({ paso: 3, mensaje: general ?? MENSAJE_CAMPOS_RECHAZADOS })
      }
      return
    }

    // #71, #119: si una subida falla, el incidente ya quedó creado; se avisa y se puede
    // reintentar. Las fotos y el video van en pedidos aparte: uno no depende del otro.
    const registrado: EstadoRegistro = {
      resultado,
      fotosSubidas: 0,
      errorFotos: null,
      videoSubido: false,
      errorVideo: null,
    }
    const sinSubir: SinSubir = { fotos: [], video: null }
    const archivos = fotos.map((foto) => foto.archivo)
    if (archivos.length > 0) {
      try {
        const subidas = await subirFotos.mutateAsync({ idIncidente: resultado.id, archivos })
        registrado.fotosSubidas = subidas.length
      } catch (error) {
        registrado.errorFotos = mensajeErrorFotos(error)
        sinSubir.fotos = archivos
      }
    }
    if (video) {
      try {
        await subirVideo.mutateAsync({ idIncidente: resultado.id, archivo: video.archivo })
        registrado.videoSubido = true
      } catch (error) {
        registrado.errorVideo = mensajeErrorVideo(error)
        sinSubir.video = video.archivo
      }
    }
    onRegistrado(registrado, sinSubir)
  }

  // No debería pasar, porque cada paso se validó al avanzar; por las dudas, se lleva al campo.
  function invalido(errores: FieldErrors<CamposIncidente>) {
    const conError = CAMPOS.find((campo) => errores[campo])
    if (conError) volverAlCampo(conError, MENSAJE_CAMPOS_RECHAZADOS)
  }

  function alEnviar(evento: FormEvent<HTMLFormElement>) {
    if (paso === 3) {
      void handleSubmit(enviar, invalido)(evento)
    } else {
      evento.preventDefault()
      void avanzar(paso)
    }
  }

  const etiquetaPrincipal =
    paso === 3
      ? isSubmitting
        ? subirFotos.isPending
          ? 'Subiendo fotos...'
          : subirVideo.isPending
            ? 'Subiendo video...'
            : 'Registrando...'
        : 'Confirmar'
      : editando
        ? 'Volver al resumen'
        : 'Siguiente'

  return (
    <FormProvider {...formulario}>
      <IndicadorPasos paso={paso} pasoMaximo={pasoMaximo} titulos={TITULOS_PASOS} />
      <form className="registrar-incidente-form" noValidate onSubmit={alEnviar}>
        <h2 ref={titulo} tabIndex={-1} className="registrar-incidente-titulo-paso">
          {TITULO_PASO[paso]}
        </h2>
        {alerta?.paso === paso && (
          <p className="alerta alerta-error" role="alert">
            {alerta.mensaje}
          </p>
        )}

        {paso === 1 && (
          <PasoDonde
            instalacion={instalacion}
            onInstalacion={setInstalacion}
            puntoPersona={conversion?.ubicacion}
          />
        )}
        {paso === 2 && (
          <PasoQuePaso
            catalogo={catalogo}
            cargandoCategorias={categorias.isPending}
            errorCategorias={categorias.isError}
            fotos={fotos}
            onFotos={setFotos}
            video={video}
            onVideo={setVideo}
            fotosDelReclamo={fotosDelReclamo}
          />
        )}
        {paso === 3 && (
          <ResumenIncidente
            instalacion={instalacion}
            catalogo={catalogo}
            fotos={fotos}
            video={video}
            onEditar={editar}
            fotosDelReclamo={fotosDelReclamo}
          />
        )}

        <div className="registrar-incidente-navegacion">
          {paso > 1 && (
            <button
              type="button"
              className="boton boton-secundario"
              onClick={() => irA((paso - 1) as NumeroPaso)}
            >
              Anterior
            </button>
          )}
          <button type="submit" className="boton boton-primario" disabled={isSubmitting}>
            {etiquetaPrincipal}
          </button>
        </div>
      </form>
    </FormProvider>
  )
}

function parametrosDe(paso: NumeroPaso): Record<string, string> {
  return paso === 1 ? {} : { paso: String(paso) }
}
