package com.ciemsa.sigma.ot.application;

import java.time.LocalDate;
import java.util.List;

/**
 * Programar OTs preventivas (HU-06, CU-6): una por instalación. {@code idCuadrilla} y {@code
 * fechaEjecucion} son opcionales y van juntos: con ellos, las OTs nacen asignadas (CU-2).
 */
public record ProgramarPreventivasCommand(
    List<Long> idsInstalacion,
    String descripcion,
    LocalDate fechaPrevista,
    Long idCuadrilla,
    LocalDate fechaEjecucion) {

  boolean conAsignacion() {
    return idCuadrilla != null || fechaEjecucion != null;
  }
}
