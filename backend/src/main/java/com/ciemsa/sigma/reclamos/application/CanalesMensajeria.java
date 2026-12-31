package com.ciemsa.sigma.reclamos.application;

import com.ciemsa.sigma.reclamos.domain.CanalMensajeria;
import com.ciemsa.sigma.reclamos.domain.CanalReclamo;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

/**
 * Los canales habilitados, por {@link CanalReclamo}. Cada adaptador es un bean que existe solo si
 * su canal está prendido por propiedad.
 */
@Component
public class CanalesMensajeria {

  private final Map<CanalReclamo, CanalMensajeria> canales = new EnumMap<>(CanalReclamo.class);

  public CanalesMensajeria(List<CanalMensajeria> adaptadores) {
    for (CanalMensajeria adaptador : adaptadores) {
      if (canales.putIfAbsent(adaptador.canal(), adaptador) != null) {
        throw new IllegalStateException("Hay dos adaptadores para el canal " + adaptador.canal());
      }
    }
  }

  /** El adaptador del canal; falla si el canal no está habilitado. */
  public CanalMensajeria de(CanalReclamo canal) {
    CanalMensajeria adaptador = canales.get(canal);
    if (adaptador == null) {
      throw new IllegalStateException("El canal " + canal + " no está habilitado.");
    }
    return adaptador;
  }

  public boolean habilitado(CanalReclamo canal) {
    return canales.containsKey(canal);
  }
}
