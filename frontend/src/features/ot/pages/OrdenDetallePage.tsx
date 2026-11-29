import { useState, type ChangeEvent } from 'react'
import { Link, useParams } from 'react-router-dom'
import { useSesion } from '../../../app/sesion/useSesion'
import { obtenerProblemDetail } from '../../../shared/api/problemDetail'
import {
  formatearFechaHoraMontevideo,
  formatearFechaMontevideo,
  formatearHoraMontevideo,
} from '../../../shared/lib/fechas'
import { AccionesPausa } from '../components/AccionesPausa'
import { AccionesValidacion } from '../components/AccionesValidacion'
import { PlazoCierre } from '../components/PlazoCierre'
import { formatearDuracion } from '../duracion'
import {
  MAXIMO_FOTOS,
  TIPOS_FOTO,
  mensajeErrorFotos,
  textoCantidadFotos,
  validarFotosNuevas,
} from '../fotos'
import { useFotosIncidente, useSubirFotosIncidente } from '../hooks/useIncidentes'
import { useFotosOrden, useOrden } from '../hooks/useOrden'
import {
  ETIQUETA_ESTADO_OT,
  ETIQUETA_MOTIVO,
  ETIQUETA_ORIGEN,
  ETIQUETA_PRIORIDAD,
  MOTIVO_QUE_REINICIA_SLA,
  MOTIVOS_PAUSA,
  ETIQUETA_MOMENTO,
  MOMENTOS_FOTO,
  type IncidenteDeOT,
  type OrdenTrabajoDetalle,
} from '../types'
import './OrdenDetallePage.css'

function mensajeDeError(error: unknown) {
  const status = obtenerProblemDetail(error)?.status
  if (status === 404) return 'No existe la orden de trabajo.'
  if (status === 403) return 'No tenés permiso para ver esta OT: no está asignada a tu cuadrilla.'
  return 'No se pudo cargar la OT. Volvé a intentar en unos minutos.'
}

/**
 * Detalle de una OT: estado, vencimiento, pausa en curso, tiempos e historial de pausas (#39);
 * instalación, cuadrilla, incidente y quién pausó y reanudó (#57).
 */
export function OrdenDetallePage() {
  const id = Number(useParams().id)
  const orden = useOrden(id)

  if (orden.isPending) return <p>Cargando...</p>
  if (orden.isError) {
    return (
      <p className="alerta alerta-error" role="alert">
        {mensajeDeError(orden.error)} <Link to="/">Volver al inicio</Link>
      </p>
    )
  }

  const datos = orden.data
  return (
    <section className="orden-detalle">
      <h1>Orden {datos.numero}</h1>

      <dl className="orden-datos">
        <dt>Estado</dt>
        <dd>{ETIQUETA_ESTADO_OT[datos.estado]}</dd>
        <dt>Tipo</dt>
        <dd>{datos.tipo === 'CORRECTIVA' ? 'Correctiva' : 'Preventiva'}</dd>
        <dt>Instalación</dt>
        <dd>
          {/* La ficha la ven todos los roles (HU-10): el técnico la consulta antes de intervenir. */}
          <Link to={`/instalaciones/${datos.instalacion.id}`}>
            {datos.instalacion.codigo} — {datos.instalacion.nombre}
          </Link>
        </dd>
        <dt>Cuadrilla</dt>
        <dd>{datos.cuadrilla?.nombre ?? 'Sin asignar'}</dd>
        <dt>Fecha de ejecución</dt>
        <dd>{datos.fechaEjecucion ? formatearFechaMontevideo(datos.fechaEjecucion) : '—'}</dd>
        <dt>Fecha límite</dt>
        <dd>
          <FechaLimite orden={datos} />
        </dd>
      </dl>

      {datos.pausaAbierta && (
        <div className="alerta alerta-aviso" role="status">
          <strong>En pausa: {ETIQUETA_MOTIVO[datos.pausaAbierta.motivo]}</strong>
          {datos.pausaAbierta.detalle && <> ({datos.pausaAbierta.detalle})</>} desde las{' '}
          {formatearHoraMontevideo(datos.pausaAbierta.inicio)}.
          {datos.pausaAbierta.motivo === MOTIVO_QUE_REINICIA_SLA && datos.slaDefinido && (
            <> El SLA no corre: vuelve a empezar completo al reanudar.</>
          )}
        </div>
      )}

      {datos.observacion && datos.estado !== 'CERRADA_TECNICA' && datos.estado !== 'VALIDADA' && (
        <div className="alerta alerta-aviso" role="status">
          <strong>Observada por la Jefatura</strong> el{' '}
          {formatearFechaHoraMontevideo(datos.observacion.observadaEn)}: {datos.observacion.motivo}
        </div>
      )}

      <AccionesPausa orden={datos} />

      {datos.cierre && <Cierre orden={datos} />}

      {datos.incidente && <Incidente incidente={datos.incidente} />}

      <FotosDeLaIntervencion idOrden={datos.id} />

      {datos.tiempos && (
        <section aria-labelledby="titulo-tiempos">
          <h2 id="titulo-tiempos">Tiempos</h2>
          <dl className="orden-datos">
            <dt>Total</dt>
            <dd>{formatearDuracion(datos.tiempos.totalMinutos)}</dd>
            {MOTIVOS_PAUSA.filter((m) => datos.tiempos?.enPausaMinutos[m] !== undefined).map(
              (m) => (
                <Fila
                  key={m}
                  termino={`En pausa: ${ETIQUETA_MOTIVO[m]}`}
                  valor={formatearDuracion(datos.tiempos?.enPausaMinutos[m] ?? 0)}
                />
              ),
            )}
            <dt>Efectivo</dt>
            <dd>{formatearDuracion(datos.tiempos.efectivoMinutos)}</dd>
          </dl>
        </section>
      )}

      <section aria-labelledby="titulo-pausas">
        <h2 id="titulo-pausas">Historial de pausas</h2>
        {datos.pausas.length === 0 ? (
          <p>Sin pausas.</p>
        ) : (
          <table className="orden-pausas">
            <thead>
              <tr>
                <th scope="col">Motivo</th>
                <th scope="col">Detalle</th>
                <th scope="col">Desde</th>
                <th scope="col">Hasta</th>
                <th scope="col">Pausó</th>
                <th scope="col">Reanudó</th>
              </tr>
            </thead>
            <tbody>
              {datos.pausas.map((pausa) => (
                <tr key={pausa.inicio}>
                  <td>{ETIQUETA_MOTIVO[pausa.motivo]}</td>
                  <td>{pausa.detalle ?? '—'}</td>
                  <td className="orden-pausas-fija">
                    {formatearFechaHoraMontevideo(pausa.inicio)}
                  </td>
                  <td className="orden-pausas-fija">
                    {pausa.fin ? formatearFechaHoraMontevideo(pausa.fin) : 'En curso'}
                  </td>
                  <td className="orden-pausas-fija">{pausa.nombreUsuarioPausa}</td>
                  <td className="orden-pausas-fija">{pausa.nombreUsuarioReanudacion ?? '—'}</td>
                </tr>
              ))}
            </tbody>
          </table>
        )}
      </section>

      <section aria-labelledby="titulo-tramos">
        <h2 id="titulo-tramos">Cuadrillas a cargo</h2>
        {datos.tramos.length === 0 ? (
          <p>Ninguna cuadrilla la tuvo todavía.</p>
        ) : (
          <table className="orden-pausas">
            <thead>
              <tr>
                <th scope="col">Cuadrilla</th>
                <th scope="col">Desde</th>
                <th scope="col">Hasta</th>
              </tr>
            </thead>
            <tbody>
              {datos.tramos.map((tramo) => (
                <tr key={`${tramo.idCuadrilla}-${tramo.desde}`}>
                  <td>{tramo.nombreCuadrilla}</td>
                  <td className="orden-pausas-fija">{formatearFechaHoraMontevideo(tramo.desde)}</td>
                  <td className="orden-pausas-fija">
                    {tramo.hasta ? formatearFechaHoraMontevideo(tramo.hasta) : 'A cargo'}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        )}
      </section>
    </section>
  )
}

/**
 * El último cierre técnico (HU-07) y, para validarlo (HU-09, CU-5): si fue dentro del plazo, la
 * duración de la intervención, la observación anterior si volvió observada, y validar u observar.
 */
function Cierre({ orden }: { orden: OrdenTrabajoDetalle }) {
  const cierre = orden.cierre
  if (!cierre) return null
  const duracion =
    orden.iniciadaEn &&
    (new Date(cierre.cerradaEn).getTime() - new Date(orden.iniciadaEn).getTime()) / 60_000
  return (
    <section aria-labelledby="titulo-cierre">
      <h2 id="titulo-cierre">Cierre técnico</h2>
      <dl className="orden-datos">
        <Fila termino="Diagnóstico" valor={cierre.diagnostico} />
        <Fila termino="Solución" valor={cierre.solucion} />
        {cierre.observaciones && <Fila termino="Observaciones" valor={cierre.observaciones} />}
        <Fila termino="Cerrada" valor={formatearFechaHoraMontevideo(cierre.cerradaEn)} />
        {orden.iniciadaEn && (
          <Fila
            termino="Inicio de la intervención"
            valor={formatearFechaHoraMontevideo(orden.iniciadaEn)}
          />
        )}
        {typeof duracion === 'number' && (
          <Fila termino="Duración de la intervención" valor={formatearDuracion(duracion)} />
        )}
        <dt>Plazo</dt>
        <dd>
          <PlazoCierre cerradaEnPlazo={orden.cerradaEnPlazo} />
        </dd>
        {orden.observacion && orden.estado === 'CERRADA_TECNICA' && (
          <Fila
            termino="Observación anterior"
            valor={`${orden.observacion.motivo} (${formatearFechaHoraMontevideo(orden.observacion.observadaEn)})`}
          />
        )}
        {orden.validadaEn && (
          <Fila termino="Validada" valor={formatearFechaHoraMontevideo(orden.validadaEn)} />
        )}
      </dl>
      <AccionesValidacion orden={orden} />
    </section>
  )
}

function Incidente({ incidente }: { incidente: IncidenteDeOT }) {
  return (
    <section aria-labelledby="titulo-incidente">
      <h2 id="titulo-incidente">Incidente</h2>
      <dl className="orden-datos">
        <Fila termino="Número" valor={incidente.numero} />
        <Fila termino="Origen" valor={ETIQUETA_ORIGEN[incidente.origen]} />
        <Fila termino="Categoría" valor={incidente.categoria} />
        <Fila termino="Prioridad" valor={ETIQUETA_PRIORIDAD[incidente.prioridad]} />
        <Fila termino="Descripción" valor={incidente.descripcion} />
        {incidente.tercero && <Fila termino="Tercero" valor={incidente.tercero} />}
        {incidente.causa && <Fila termino="Causa" valor={incidente.causa} />}
      </dl>
      <FotosDelIncidente idIncidente={incidente.id} />
    </section>
  )
}

/**
 * Las fotos del cierre técnico (#90), agrupadas por momento. Las ve quien puede ver la OT. Sin
 * fotos (la OT todavía no se cerró), no se muestra nada.
 */
function FotosDeLaIntervencion({ idOrden }: { idOrden: number }) {
  const fotos = useFotosOrden(idOrden)

  if (fotos.isPending) return null
  if (fotos.isError) {
    return <p className="campo-ayuda">No se pudieron cargar las fotos de la intervención.</p>
  }
  if (fotos.data.length === 0) return null
  return (
    <section aria-labelledby="titulo-fotos-intervencion">
      <h2 id="titulo-fotos-intervencion">Fotos de la intervención</h2>
      {MOMENTOS_FOTO.map((momento) => {
        const delMomento = fotos.data.filter((foto) => foto.momento === momento)
        if (delMomento.length === 0) return null
        return (
          <div key={momento}>
            <h3 className="orden-fotos-titulo">{ETIQUETA_MOMENTO[momento]}</h3>
            <ul className="orden-fotos" aria-label={`Fotos: ${ETIQUETA_MOMENTO[momento]}`}>
              {delMomento.map((foto) => (
                <li key={foto.id}>
                  <a href={foto.url} target="_blank" rel="noreferrer">
                    <img src={foto.url} alt={foto.nombreOriginal} loading="lazy" />
                  </a>
                </li>
              ))}
            </ul>
          </div>
        )
      })}
    </section>
  )
}

/**
 * Las fotos del incidente (#71, #85). Las ven Operador, Jefatura y el técnico de la cuadrilla que
 * tiene la OT (el backend controla la cuadrilla). Operador y Jefatura pueden agregar fotos después
 * del registro, hasta el máximo: por ejemplo, si falló la subida al registrar. El técnico, sin
 * fotos, no ve la sección.
 */
function FotosDelIncidente({ idIncidente }: { idIncidente: number }) {
  const sesion = useSesion()
  const autenticado = sesion.estado === 'autenticado'
  const puedeSubir =
    sesion.estado === 'autenticado' &&
    (sesion.usuario.rol === 'OPERADOR' || sesion.usuario.rol === 'JEFATURA')
  const fotos = useFotosIncidente(idIncidente, autenticado)

  if (!autenticado || fotos.isPending) return null
  if (fotos.isError) {
    return <p className="campo-ayuda">No se pudieron cargar las fotos del incidente.</p>
  }
  if (fotos.data.length === 0 && !puedeSubir) return null
  return (
    <>
      <h3 className="orden-fotos-titulo">Fotos</h3>
      {fotos.data.length > 0 ? (
        <ul className="orden-fotos" aria-label="Fotos del incidente">
          {fotos.data.map((foto) => (
            <li key={foto.id}>
              <a href={foto.url} target="_blank" rel="noreferrer">
                <img src={foto.url} alt={foto.nombreOriginal} loading="lazy" />
              </a>
            </li>
          ))}
        </ul>
      ) : (
        <p className="campo-ayuda">El incidente no tiene fotos.</p>
      )}
      {puedeSubir && <AgregarFotos idIncidente={idIncidente} cantidadActual={fotos.data.length} />}
    </>
  )
}

/**
 * Agrega fotos a un incidente ya registrado (#85): se suben apenas se eligen. Las mismas
 * validaciones que en el registro; el backend vuelve a validar y controla el máximo.
 */
function AgregarFotos({
  idIncidente,
  cantidadActual,
}: {
  idIncidente: number
  cantidadActual: number
}) {
  const subir = useSubirFotosIncidente()
  const [errores, setErrores] = useState<string[]>([])
  const [aviso, setAviso] = useState<string | null>(null)
  const completo = cantidadActual >= MAXIMO_FOTOS

  function elegir(evento: ChangeEvent<HTMLInputElement>) {
    const archivos = Array.from(evento.target.files ?? [])
    // Así se puede volver a elegir el mismo archivo si la subida falló.
    evento.target.value = ''
    const { aceptadas, errores: rechazos } = validarFotosNuevas(cantidadActual, archivos)
    setErrores(rechazos)
    setAviso(null)
    if (aceptadas.length === 0) return
    subir.mutate(
      { idIncidente, archivos: aceptadas },
      {
        onSuccess: (subidas) => setAviso(`Se adjuntaron ${textoCantidadFotos(subidas.length)}.`),
        onError: (error) =>
          setErrores([...rechazos, `No se pudieron subir las fotos: ${mensajeErrorFotos(error)}`]),
      },
    )
  }

  return (
    <div className="campo orden-fotos-agregar">
      <label htmlFor="fotos-nuevas">Agregar fotos</label>
      <span className="campo-ayuda" id="fotos-nuevas-ayuda">
        Hasta {MAXIMO_FOTOS} en total, JPG, PNG o WEBP de hasta 10 MB cada una.
      </span>
      <input
        id="fotos-nuevas"
        type="file"
        accept={TIPOS_FOTO.join(',')}
        multiple
        disabled={completo || subir.isPending}
        aria-describedby="fotos-nuevas-ayuda"
        onChange={elegir}
      />
      {subir.isPending && <span className="campo-ayuda">Subiendo...</span>}
      {completo && (
        <span className="campo-ayuda">El incidente ya tiene {MAXIMO_FOTOS} fotos, el máximo.</span>
      )}
      {aviso && <p role="status">{aviso}</p>}
      {errores.length > 0 && (
        <ul className="campo-error" role="alert">
          {errores.map((error) => (
            <li key={error}>{error}</li>
          ))}
        </ul>
      )}
    </div>
  )
}

function Fila({ termino, valor }: { termino: string; valor: string }) {
  return (
    <>
      <dt>{termino}</dt>
      <dd>{valor}</dd>
    </>
  )
}

function FechaLimite({ orden }: { orden: OrdenTrabajoDetalle }) {
  if (!orden.fechaLimite) {
    return <>{orden.tipo === 'CORRECTIVA' ? 'SLA sin definir' : '—'}</>
  }
  return (
    <>
      {formatearHoraMontevideo(orden.fechaLimite)}
      {orden.vencida && <span className="orden-vencida"> Vencida</span>}
    </>
  )
}
