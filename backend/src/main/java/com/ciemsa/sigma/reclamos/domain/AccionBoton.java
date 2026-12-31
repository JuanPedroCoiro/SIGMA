package com.ciemsa.sigma.reclamos.domain;

/**
 * Lo que hace cada botón de la conversación, con la etiqueta que ve la persona. La de INSTALACION
 * es el código y el nombre de la que se ofrece, así que no tiene una fija.
 */
public enum AccionBoton {
  INSTALACION(null),
  NINGUNA("Ninguna de estas"),
  SIN_FOTO("Seguir sin foto"),
  LISTO("Listo"),
  ENVIAR("Sí, enviar"),
  CORREGIR("Corregir"),
  CORREGIR_DONDE("Dónde"),
  CORREGIR_QUE_PASO("Qué pasó"),
  CORREGIR_FOTOS("Fotos");

  private final String etiqueta;

  AccionBoton(String etiqueta) {
    this.etiqueta = etiqueta;
  }

  public String etiqueta() {
    return etiqueta;
  }
}
