package com.ciemsa.sigma.ot.api;

import com.ciemsa.sigma.ot.domain.MotivoReprogramacion;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.List;

/**
 * Asignación de una o más OTs a una cuadrilla con fecha de ejecución (CU-2, HU-05). El motivo se
 * pide cuando cambia la fecha de una OT asignada (RF-10) y vale para todas las que se reprograman.
 */
public record AsignarOtsRequest(
    @NotEmpty(message = "Elegí al menos una OT.")
        @Size(max = 100, message = "Se pueden asignar hasta 100 OTs por vez.")
        List<@NotNull(message = "Hay una OT sin identificar.") Long> idsOrdenTrabajo,
    @NotNull(message = "Elegí la cuadrilla.") Long idCuadrilla,
    @NotNull(message = "Elegí la fecha de ejecución.") LocalDate fechaEjecucion,
    MotivoReprogramacion motivo,
    @Size(max = 500, message = "El detalle admite hasta 500 caracteres.") String detalle) {

  /** El largo se mide sin los espacios de los extremos, como en el dominio (#204). */
  public AsignarOtsRequest {
    detalle = detalle == null ? null : detalle.strip();
  }
}
