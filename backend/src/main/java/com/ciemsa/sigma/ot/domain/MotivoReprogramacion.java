package com.ciemsa.sigma.ot.domain;

/**
 * Motivo por el que se cambia la fecha de ejecución de una OT asignada (RF-10, CU-6 5a). El CHECK
 * ck_reprogramacion_motivo admite los mismos valores.
 */
public enum MotivoReprogramacion {
  MATERIALES,
  CLIMA,
  TERCERO,
  OTRO {
    @Override
    public boolean requiereDetalle() {
      return true;
    }
  };

  /** Si la reprogramación necesita un detalle. */
  public boolean requiereDetalle() {
    return false;
  }
}
