package com.ciemsa.sigma.pendientes;

import com.ciemsa.sigma.ot.domain.Prioridad;
import java.time.Instant;

/**
 * Una OT cerrada técnicamente que espera la verificación remota del Operador (HU-09, CU-5 3b,
 * #167). Solo las de incidentes que la llevan, así que siempre tiene incidente y prioridad.
 */
public record OrdenPorVerificar(
    Long id,
    String numero,
    String numeroIncidente,
    Prioridad prioridad,
    String codigoInstalacion,
    String nombreInstalacion,
    String nombreCuadrilla,
    Instant cerradaEn) {

  static OrdenPorVerificar de(FilaOrdenPorValidar fila) {
    return new OrdenPorVerificar(
        fila.id(),
        fila.numero(),
        fila.numeroIncidente(),
        fila.prioridad(),
        fila.codigoInstalacion(),
        fila.nombreInstalacion(),
        fila.nombreCuadrilla(),
        fila.cerradaEn());
  }
}
