package com.ciemsa.sigma.ot.domain;

import com.ciemsa.sigma.shared.domain.ConflictoException;

/**
 * La OT no lleva verificación remota (HU-09, CU-5 3b, #167) (409): solo la llevan las de incidentes
 * detectados por monitoreo. Las de reclamos y las preventivas se validan sin ella.
 */
public class VerificacionNoAplicaException extends ConflictoException {

  public VerificacionNoAplicaException() {
    super(
        "verificacion-no-aplica",
        "Esta OT no lleva verificación remota: solo las de incidentes detectados por monitoreo.");
  }
}
