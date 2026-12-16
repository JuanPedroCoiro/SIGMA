package com.ciemsa.sigma.ot.api;

import com.ciemsa.sigma.ot.application.DetalleOt;
import com.ciemsa.sigma.ot.domain.CierreTecnico;
import com.ciemsa.sigma.ot.domain.EstadoOT;
import com.ciemsa.sigma.ot.domain.MomentoFoto;
import com.ciemsa.sigma.ot.domain.MotivoPausa;
import com.ciemsa.sigma.ot.domain.OrdenTrabajo;
import com.ciemsa.sigma.ot.domain.PausaOT;
import com.ciemsa.sigma.ot.domain.ResultadoVerificacion;
import com.ciemsa.sigma.ot.domain.TiemposOT;
import com.ciemsa.sigma.ot.domain.TipoOT;
import java.time.Instant;
import java.time.LocalDate;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Detalle de una OT: estado, instalación, cuadrilla, incidente, SLA, pausa en curso, tiempos e
 * historial de pausas con quién pausó y reanudó (#57). {@code cuadrilla} es null si no está
 * asignada; {@code incidente}, si es preventiva; {@code descripcion} (el trabajo) y {@code
 * fechaPrevista}, si es correctiva (HU-06); {@code tiempos}, si la OT ya no está abierta; {@code
 * iniciadaEn}, si no empezó; {@code cierre}, si nunca se cerró (HU-07). {@code tramos}: qué
 * cuadrilla tuvo la OT y cuándo, del más viejo al más nuevo (HU-20). Para validar (HU-09, CU-5):
 * {@code cerradaEnPlazo} se mide con la fecha del cierre técnico (null sin cierre o sin SLA);
 * {@code observacion}, la última de la Jefatura (null si nunca se observó); {@code validadaEn},
 * null si no se validó; {@code fotosFaltantes}, los momentos Antes y Después sin foto en el último
 * cierre, solo mientras está cerrada técnicamente; {@code requiereVerificacion}, si lleva la
 * verificación remota (CU-5 3b, solo las de incidentes de monitoreo, #167). {@code puedeOperar}
 * (#112): si el usuario actual pasa el control de cuadrilla de las acciones de ejecución (pausar,
 * reanudar, iniciar, cerrar, liberar), con la regla de AccesoOt.buscarParaModificar: un técnico,
 * solo en las de su cuadrilla; Operador y Jefatura, siempre. No dice si el estado lo permite, ni
 * cubre tomar (una pendiente no es de ninguna cuadrilla) ni las acciones de la Jefatura, que van
 * por rol.
 */
public record OrdenTrabajoDetalle(
    Long id,
    String numero,
    TipoOT tipo,
    EstadoOT estado,
    DetalleOt.Instalacion instalacion,
    DetalleOt.Cuadrilla cuadrilla,
    DetalleOt.Incidente incidente,
    String descripcion,
    LocalDate fechaPrevista,
    LocalDate fechaEjecucion,
    Instant inicioSla,
    Instant fechaLimite,
    boolean slaDefinido,
    boolean vencida,
    Pausa pausaAbierta,
    Tiempos tiempos,
    List<Pausa> pausas,
    Instant iniciadaEn,
    Cierre cierre,
    List<DetalleOt.Tramo> tramos,
    Boolean cerradaEnPlazo,
    Observacion observacion,
    boolean requiereVerificacion,
    Verificacion verificacion,
    String motivoSinVerificacion,
    Instant validadaEn,
    List<MomentoFoto> fotosFaltantes,
    boolean puedeOperar) {

  static OrdenTrabajoDetalle de(DetalleOt detalle) {
    OrdenTrabajo ot = detalle.ordenTrabajo();
    List<Pausa> pausas =
        detalle.pausas().stream().map(p -> Pausa.de(p, detalle.nombresUsuarios())).toList();
    return new OrdenTrabajoDetalle(
        ot.getId(),
        ot.getNumero(),
        ot.getTipo(),
        ot.getEstado(),
        detalle.instalacion(),
        detalle.cuadrilla(),
        detalle.incidente(),
        ot.getDescripcion(),
        ot.getFechaPrevista(),
        ot.getFechaEjecucion(),
        ot.getInicioSla(),
        ot.getFechaLimite(),
        ot.getFechaLimite() != null,
        detalle.vencida(),
        pausas.stream().filter(p -> p.fin() == null).findFirst().orElse(null),
        Tiempos.de(detalle.tiempos()),
        pausas,
        ot.getIniciadaEn(),
        Cierre.de(ot),
        detalle.tramos(),
        ot.cerradaEnPlazo(),
        Observacion.de(ot),
        OrdenTrabajo.requiereVerificacion(
            detalle.incidente() == null ? null : detalle.incidente().origen()),
        Verificacion.de(ot),
        ot.getMotivoSinVerificacion(),
        ot.getValidadaEn(),
        detalle.fotosFaltantes(),
        detalle.puedeOperar());
  }

  /**
   * La última observación de la Jefatura (HU-09, CU-5 4a): qué hay que corregir. Null si nunca se
   * observó.
   */
  public record Observacion(String motivo, Instant observadaEn) {

    static Observacion de(OrdenTrabajo ot) {
      return ot.getMotivoObservacion() == null
          ? null
          : new Observacion(ot.getMotivoObservacion(), ot.getObservadaEn());
    }
  }

  /**
   * La verificación remota del último cierre (HU-09, CU-5 3b). Null si no se verificó: la Jefatura
   * tiene que indicar el motivo para validar.
   */
  public record Verificacion(
      ResultadoVerificacion resultado, String comentario, Instant verificadaEn) {

    static Verificacion de(OrdenTrabajo ot) {
      return ot.getResultadoVerificacion() == null
          ? null
          : new Verificacion(
              ot.getResultadoVerificacion(), ot.getComentarioVerificacion(), ot.getVerificadaEn());
    }
  }

  /** El último cierre técnico (CU-3): lo lee la Jefatura para validar u observar. */
  public record Cierre(
      String diagnostico, String solucion, String observaciones, Instant cerradaEn) {

    static Cierre de(OrdenTrabajo ot) {
      CierreTecnico cierre = ot.getCierre();
      return cierre == null
          ? null
          : new Cierre(
              cierre.diagnostico(), cierre.solucion(), cierre.observaciones(), ot.getCerradaEn());
    }
  }

  /** {@code nombreUsuarioReanudacion} es null mientras la pausa sigue abierta. */
  public record Pausa(
      MotivoPausa motivo,
      String detalle,
      Instant inicio,
      Instant fin,
      Long idUsuarioPausa,
      String nombreUsuarioPausa,
      Long idUsuarioReanudacion,
      String nombreUsuarioReanudacion) {

    static Pausa de(PausaOT pausa, Map<Long, String> nombresUsuarios) {
      Long reanudo = pausa.getIdUsuarioReanudacion();
      return new Pausa(
          pausa.getMotivo(),
          pausa.getDetalle(),
          pausa.getInicio(),
          pausa.getFin(),
          pausa.getIdUsuarioPausa(),
          nombresUsuarios.get(pausa.getIdUsuarioPausa()),
          reanudo,
          reanudo == null ? null : nombresUsuarios.get(reanudo));
    }
  }

  /** En minutos enteros. */
  public record Tiempos(
      long totalMinutos, Map<MotivoPausa, Long> enPausaMinutos, long efectivoMinutos) {

    static Tiempos de(TiemposOT tiempos) {
      if (tiempos == null) {
        return null;
      }
      Map<MotivoPausa, Long> enPausa = new EnumMap<>(MotivoPausa.class);
      tiempos.enPausa().forEach((motivo, duracion) -> enPausa.put(motivo, duracion.toMinutes()));
      return new Tiempos(tiempos.total().toMinutes(), enPausa, tiempos.efectivo().toMinutes());
    }
  }
}
