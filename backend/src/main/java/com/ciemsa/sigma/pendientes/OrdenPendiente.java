package com.ciemsa.sigma.pendientes;

import com.ciemsa.sigma.ot.domain.EstadoOT;
import com.ciemsa.sigma.ot.domain.MotivoPausa;
import com.ciemsa.sigma.ot.domain.Prioridad;
import com.ciemsa.sigma.ot.domain.TipoOT;
import org.springframework.cglib.core.Local;

import java.time.Instant;
import java.time.LocalDate;

/**
 * Una OT del tablero de pendientes (CU-9). {@code prioridad} y {@code numeroIncidente} son null en
 * las preventivas, y {@code fechaPrevista} en las correctivas (#176); {@code cuadrilla} y
 * {@code fechaEjecucion}, si no está asignada; {@code pausa}, si no está en pausa.
 * {@code estadoAnteriorPausa} solo en EN_PAUSA: decide si se puede anular (CU-19).
 */
public record OrdenPendiente(
    Long id,
    String numero,
    TipoOT tipo,
    EstadoOT estado,
    EstadoOT estadoAnteriorPausa,
    Prioridad prioridad,
    Instant fechaLimite,
    boolean slaDefinido,
    boolean vencida,
    String codigoInstalacion,
    String nombreInstalacion,
    String cuadrilla,
    LocalDate fechaEjecucion,
    LocalDate fechaPrevista,
    String numeroIncidente,
    Pausa pausa,
    Instant creadoEn) {

  static OrdenPendiente de(FilaOrdenPendiente fila, Instant ahora) {
    Pausa pausa =
        fila.motivoPausa() == null
            ? null
            : new Pausa(fila.motivoPausa(), fila.detallePausa(), fila.inicioPausa());
    return new OrdenPendiente(
        fila.id(),
        fila.numero(),
        fila.tipo(),
        fila.estado(),
        fila.estadoAnteriorPausa(),
        fila.prioridad(),
        fila.fechaLimite(),
        fila.fechaLimite() != null,
        VencimientoSinEntidad.vencida(fila.motivoPausa(), fila.fechaLimite(), ahora),
        fila.codigoInstalacion(),
        fila.nombreInstalacion(),
        fila.cuadrilla(),
        fila.fechaEjecucion(),
        fila.fechaPrevista(),
        fila.numeroIncidente(),
        pausa,
        fila.creadoEn());
  }

  public record Pausa(MotivoPausa motivo, String detalle, Instant inicio) {}
}
