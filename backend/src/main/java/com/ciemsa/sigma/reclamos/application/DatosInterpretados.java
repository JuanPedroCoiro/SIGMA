package com.ciemsa.sigma.reclamos.application;

/**
 * Lo que el modelo de IA entendió del texto, ya validado (#184); cada uno puede ser null. {@code
 * quePaso} solo dice que la persona lo contó: se guardan sus palabras, no estas.
 */
record DatosInterpretados(String instalacion, String direccion, String quePaso) {

  /** Si no hay modelo o no sirvió: la conversación sigue con las preguntas fijas. */
  static final DatosInterpretados NADA = new DatosInterpretados(null, null, null);

  /** Sin los textos, por si alguien lo loguea. */
  @Override
  public String toString() {
    return "DatosInterpretados[instalacion=%s, direccion=%s, quePaso=%s]"
        .formatted(instalacion != null, direccion != null, quePaso != null);
  }
}
