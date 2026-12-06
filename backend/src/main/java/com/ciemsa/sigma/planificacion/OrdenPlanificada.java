package com.ciemsa.sigma.planificacion;

import com.ciemsa.sigma.ot.domain.EstadoOT;
import com.ciemsa.sigma.ot.domain.OrdenTrabajo;
import com.ciemsa.sigma.ot.domain.Prioridad;
import com.ciemsa.sigma.ot.domain.TipoOT;
import java.time.Instant;
import java.time.LocalDate;

/**
 * Una OT en la planificación semanal (HU-06, CU-6). {@code prioridad} es null en las preventivas;
 * {@code fechaPrevista}, en las correctivas; {@code fechaEjecucion}, si está sin asignar.
 */
public record OrdenPlanificada(
    Long id,
    String numero,
    TipoOT tipo,
    EstadoOT estado,
    Prioridad prioridad,
    Instalacion instalacion,
    LocalDate fechaEjecucion,
    LocalDate fechaPrevista,
    Instant fechaLimite,
    boolean slaDefinido,
    boolean vencida) {

  public record Instalacion(Long id, String codigo, String nombre) {}

  static OrdenPlanificada de(FilaPlanificacion fila, Instant ahora) {
    return new OrdenPlanificada(
        fila.id(),
        fila.numero(),
        fila.tipo(),
        fila.estado(),
        fila.prioridad(),
        new Instalacion(fila.idInstalacion(), fila.codigoInstalacion(), fila.nombreInstalacion()),
        fila.fechaEjecucion(),
        fila.fechaPrevista(),
        fila.fechaLimite(),
        fila.fechaLimite() != null,
        OrdenTrabajo.vencida(fila.motivoPausa(), fila.fechaLimite(), ahora));
  }
}
