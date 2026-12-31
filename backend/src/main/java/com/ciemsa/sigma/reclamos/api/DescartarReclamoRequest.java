package com.ciemsa.sigma.reclamos.api;

import com.ciemsa.sigma.reclamos.domain.MotivoDescarte;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Descartar un reclamo (CU-23 11a). El detalle es obligatorio con OTRO: lo valida el reclamo. */
public record DescartarReclamoRequest(
    @NotNull(message = "Elegí el motivo del descarte.") MotivoDescarte motivo,
    @Size(max = 500, message = "El detalle admite hasta 500 caracteres.") String detalle) {

  /** El largo se mide sin los espacios de los extremos, como en el dominio. */
  public DescartarReclamoRequest {
    detalle = detalle == null ? null : detalle.strip();
  }
}
