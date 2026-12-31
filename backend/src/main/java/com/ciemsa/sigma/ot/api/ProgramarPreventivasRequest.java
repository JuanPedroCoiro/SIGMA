package com.ciemsa.sigma.ot.api;

import com.ciemsa.sigma.ot.application.ProgramarPreventivasCommand;
import com.ciemsa.sigma.ot.domain.OrdenTrabajo;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.List;

/**
 * Programar OTs preventivas (HU-06, CU-6): una por instalación. {@code idCuadrilla} y {@code
 * fechaEjecucion} son opcionales y van juntos: con ellos, las OTs nacen asignadas (CU-2).
 */
public record ProgramarPreventivasRequest(
    @NotEmpty(message = "Elegí al menos una instalación.")
        @Size(max = 100, message = "Se pueden programar hasta 100 instalaciones por vez.")
        List<@NotNull(message = "Hay una instalación sin identificar.") Long> idsInstalacion,
    @NotBlank(message = "Describí el trabajo.")
        @Size(
            max = OrdenTrabajo.LARGO_MAXIMO_DESCRIPCION,
            message = "La descripción admite hasta 2000 caracteres.")
        String descripcion,
    @NotNull(message = "Elegí la fecha prevista.") LocalDate fechaPrevista,
    Long idCuadrilla,
    LocalDate fechaEjecucion) {

  /** El largo se mide sin los espacios de los extremos, como en el dominio (#159). */
  public ProgramarPreventivasRequest {
    descripcion = descripcion == null ? null : descripcion.strip();
  }

  ProgramarPreventivasCommand aComando() {
    return new ProgramarPreventivasCommand(
        idsInstalacion, descripcion, fechaPrevista, idCuadrilla, fechaEjecucion);
  }
}
