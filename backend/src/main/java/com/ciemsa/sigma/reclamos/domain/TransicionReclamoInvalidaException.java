package com.ciemsa.sigma.reclamos.domain;

import com.ciemsa.sigma.shared.domain.ReglaNegocioException;
import java.util.Map;

/**
 * La operación no está permitida en el estado actual del reclamo (400). Usa el mismo tipo que la de
 * la OT (transicion-invalida), así el frontend la trata igual.
 */
public class TransicionReclamoInvalidaException extends ReglaNegocioException {

  private final EstadoReclamo estado;

  public TransicionReclamoInvalidaException(EstadoReclamo estado, String operacion) {
    super(
        "transicion-invalida",
        "No se puede " + operacion + " un reclamo en estado " + estado.name() + ".");
    this.estado = estado;
  }

  public EstadoReclamo getEstado() {
    return estado;
  }

  @Override
  public Map<String, Object> getPropiedades() {
    return Map.of("estadoActual", estado);
  }
}
