package com.ciemsa.sigma.reclamos.application;

/**
 * Lo que propuso el modelo de IA (#185), con el formato validado pero sin buscar todavía en lo que
 * se le mandó; cada uno puede ser null.
 */
record PropuestaModelo(String categoria, String codigoInstalacion) {

  /** Sin los valores: pueden no ser de la lista y repetir lo que escribió la persona. */
  @Override
  public String toString() {
    return "PropuestaModelo[categoria=%s, codigoInstalacion=%s]"
        .formatted(categoria != null, codigoInstalacion != null);
  }
}
