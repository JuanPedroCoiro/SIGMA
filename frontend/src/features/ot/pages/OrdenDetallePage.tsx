import { Link, useParams } from 'react-router-dom'
import { obtenerProblemDetail } from '../../../shared/api/problemDetail'
import {
  formatearFechaHoraMontevideo,
  formatearFechaMontevideo,
  formatearHoraMontevideo,
} from '../../../shared/lib/fechas'
import { AccionesPausa } from '../components/AccionesPausa'
import { AccionesValidacion } from '../components/AccionesValidacion'
import { AccionesVerificacion } from '../components/AccionesVerificacion'
import { PlazoCierre } from '../components/PlazoCierre'
import { FotosDelIncidente } from '../components/FotosIncidente'
import { VideoDelIncidente } from '../components/VideoIncidente'
import { FotosDeLaIntervencion } from '../components/FotosIntervencion'
import { formatearDuracion } from '../duracion'
import { useOrden } from '../hooks/useOrden'
import {
  ETIQUETA_ESTADO_OT,
  ETIQUETA_MOTIVO,
  ETIQUETA_ORIGEN,
  ETIQUETA_PRIORIDAD,
  ETIQUETA_RESULTADO_VERIFICACION,
  MOTIVO_QUE_REINICIA_SLA,
  MOTIVOS_PAUSA,
  type EstadoOT,
  type IncidenteDeOT,
  type OrdenTrabajoDetalle,
} from '../types'
import './OrdenDetallePage.css'

/** Mientras la OT está abierta, la observación dice qué hay que corregir (HU-09, CU-5 4a). */
const ESTADOS_EN_CORRECCION: readonly EstadoOT[] = [
  'PENDIENTE',
  'ASIGNADA',
  'EN_PROCESO',
  'EN_PAUSA',
]

function mensajeDeError(error: unknown) {
  const status = obtenerProblemDetail(error)?.status
  if (status === 404) return 'No existe la orden de trabajo.'
  if (status === 403) return 'No tenés permiso para ver esta OT.'
  return 'No se pudo cargar la OT. Volvé a intentar en unos minutos.'
}

/**
 * Detalle de una OT: estado, vencimiento, pausa en curso, tiempos e historial de pausas (#39);
 * instalación, cuadrilla, incidente y quién pausó y reanudó (#57). Un técnico ve cualquier OT, pero
 * las acciones solo aparecen si la puede operar (#112).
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

      {datos.observacion && ESTADOS_EN_CORRECCION.includes(datos.estado) && (
        <div className="alerta alerta-aviso" role="status">
          <strong>Observada por la Jefatura</strong> el{' '}
          {formatearFechaHoraMontevideo(datos.observacion.observadaEn)}: {datos.observacion.motivo}
        </div>
      )}

      {/* Además de lo que AccionesPausa filtra por estado: un técnico, solo en las de su cuadrilla. */}
      {datos.puedeOperar && <AccionesPausa orden={datos} />}

      {datos.cierre && <Cierre orden={datos} />}

      {datos.incidente && <Incidente incidente={datos.incidente} />}
      {datos.tipo === 'PREVENTIVA' && <TrabajoPreventivo orden={datos} />}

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
 * Si la Jefatura lo observó y la OT volvió a la cuadrilla, es un «Cierre observado»: se muestra
 * qué se rechazó, pero no su plazo, que ya no cuenta (#125).
 */
function Cierre({ orden }: { orden: OrdenTrabajoDetalle }) {
  const cierre = orden.cierre
  if (!cierre) return null
  const vigente = orden.estado === 'CERRADA_TECNICA' || orden.estado === 'VALIDADA'
  const duracion =
    orden.iniciadaEn &&
    (new Date(cierre.cerradaEn).getTime() - new Date(orden.iniciadaEn).getTime()) / 60_000
  return (
    <section aria-labelledby="titulo-cierre">
      <h2 id="titulo-cierre">{vigente ? 'Cierre técnico' : 'Cierre observado'}</h2>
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
        {vigente && (
          <>
            <dt>Plazo</dt>
            <dd>
              <PlazoCierre cerradaEnPlazo={orden.cerradaEnPlazo} />
            </dd>
          </>
        )}
        {orden.observacion && orden.estado === 'CERRADA_TECNICA' && (
          <Fila
            termino="Observación anterior"
            valor={`${orden.observacion.motivo} (${formatearFechaHoraMontevideo(orden.observacion.observadaEn)})`}
          />
        )}
        {vigente && orden.requiereVerificacion && (
          <Fila termino="Verificación remota" valor={textoVerificacion(orden)} />
        )}
        {orden.validadaEn && (
          <Fila termino="Validada" valor={formatearFechaHoraMontevideo(orden.validadaEn)} />
        )}
      </dl>
      <AccionesVerificacion orden={orden} />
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
      <VideoDelIncidente idIncidente={incidente.id} />
    </section>
  )
}

/** Lo que el técnico tiene que hacer en una preventiva (HU-06, #176): no tiene incidente. */
function TrabajoPreventivo({ orden }: { orden: OrdenTrabajoDetalle }) {
  return (
    <section aria-labelledby="titulo-trabajo">
      <h2 id="titulo-trabajo">Trabajo a realizar</h2>
      <dl className="orden-datos">
        <Fila termino="Trabajo" valor={orden.descripcion ?? 'Sin descripción'} />
        <Fila
          termino="Fecha prevista"
          valor={orden.fechaPrevista ? formatearFechaMontevideo(orden.fechaPrevista) : '—'}
        />
      </dl>
    </section>
  )
}

/**
 * La verificación remota del último cierre (HU-09, CU-5 3b): el resultado con su fecha y
 * comentario, o por qué se validó sin ella.
 */
function textoVerificacion(orden: OrdenTrabajoDetalle) {
  const verificacion = orden.verificacion
  if (verificacion) {
    const texto = `${ETIQUETA_RESULTADO_VERIFICACION[verificacion.resultado]} (${formatearFechaHoraMontevideo(verificacion.verificadaEn)})`
    return verificacion.comentario ? `${texto}: ${verificacion.comentario}` : texto
  }
  return orden.motivoSinVerificacion
    ? `Sin verificar. Se validó igual: ${orden.motivoSinVerificacion}`
    : 'Sin verificar'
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
