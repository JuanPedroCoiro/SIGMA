package com.ciemsa.sigma.ot.domain;

import com.ciemsa.sigma.shared.domain.ReglaNegocioException;
import java.util.List;
import java.util.Map;

/** Alguna instalación del lote no existe o está inactiva (HU-06): no se crea ninguna OT (400). */
public class InstalacionesInvalidasException extends ReglaNegocioException {

  private final List<Long> idsInstalacion;

  public InstalacionesInvalidasException(List<Long> idsInstalacion) {
    super(
        "instalacion-invalida",
        "Las instalaciones " + idsInstalacion + " no existen o están inactivas.");
    this.idsInstalacion = List.copyOf(idsInstalacion);
  }

  @Override
  public Map<String, Object> getPropiedades() {
    return Map.of("idsInstalacion", idsInstalacion);
  }
}
